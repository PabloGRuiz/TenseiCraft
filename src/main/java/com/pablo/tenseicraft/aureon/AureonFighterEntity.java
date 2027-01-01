package com.pablo.tenseicraft.aureon;

import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.data.ThreatRanked;
import com.pablo.tenseicraft.entities.AdventurerNpcEntity;
import com.pablo.tenseicraft.entities.CourtMageEntity;
import com.pablo.tenseicraft.entities.SpiritualReaperEntity;
import com.pablo.tenseicraft.entities.ai.RpgCombatDuelist;
import com.pablo.tenseicraft.entities.ai.TelegraphedAttack;
import com.pablo.tenseicraft.guild.GuildScaling;
import com.pablo.tenseicraft.mobs.MobRankHandler;
import com.pablo.tenseicraft.network.CombatFeedbackPayload;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import com.pablo.tenseicraft.superform.SuperForm;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Base de las tropas del Sacro Imperio de Aureon: duelo cuerpo a cuerpo, ataques con aviso y, para quien pueda,
 * la iluminación. Un Iluminado pasa a rango Hazard y pelea bajo un {@link AureonHalo}, que tiene su propia barra.
 */
public abstract class AureonFighterEntity extends Monster implements RpgCombatDuelist, ThreatRanked {

    private static final EntityDataAccessor<Boolean> DATA_ILLUMINATED =
            SynchedEntityData.defineId(AureonFighterEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_GUARDING =
            SynchedEntityData.defineId(AureonFighterEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_COMBO =
            SynchedEntityData.defineId(AureonFighterEntity.class, EntityDataSerializers.INT);

    /** Invulnerable mientras se transforma. */
    private static final int TRANSFORM_TICKS = 50;

    protected final TelegraphedAttack telegraph = new TelegraphedAttack(this);
    protected final AureonHalo halo = new AureonHalo();

    private ServerBossEvent healthBar;
    private ServerBossEvent haloBar;
    private long lastAttackGameTime;
    private int guardTicks;
    private int stunTicks;
    private int transformTicks;
    private int lanceCooldown = 60;
    private int judgementCooldown = 130;
    private int dashCooldown = 80;

    protected AureonFighterEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        // Su equipo y sus números están diseñados a mano: la reforja automática no debe subirlos
        this.getPersistentData().putBoolean(MobRankHandler.TAG_GEAR_DONE, true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ILLUMINATED, false);
        builder.define(DATA_GUARDING, false);
        builder.define(DATA_COMBO, 0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.9D));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this, AureonFighterEntity.class));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, AdventurerNpcEntity.class, true));
        this.targetSelector.addGoal(4, new NearestAttackableTargetGoal<>(this, CourtMageEntity.class, true));
        this.targetSelector.addGoal(4, new NearestAttackableTargetGoal<>(this, SpiritualReaperEntity.class, true));
        this.targetSelector.addGoal(5, new NearestAttackableTargetGoal<>(this, IronGolem.class, true));
    }

    // --- Iluminación ---

    public boolean isIlluminated() {
        return this.entityData.get(DATA_ILLUMINATED);
    }

    public boolean isTransforming() {
        return transformTicks > 0;
    }

    public AureonHalo getHalo() {
        return halo;
    }

    /** Se transforma en Humano Iluminado. Las subclases ajustan vida y daño en {@link #onIlluminated}. */
    public void illuminate() {
        if (isIlluminated() || !(this.level() instanceof ServerLevel sl)) return;
        this.entityData.set(DATA_ILLUMINATED, true);
        transformTicks = TRANSFORM_TICKS;
        stunTicks = 0;
        telegraph.cancel();
        halo.light(AureonHalo.MAX);
        this.removeAllEffects();
        onIlluminated();
        ThreatLevel.fixThreat(this, ThreatLevel.HAZARD);
        SuperForm.sendHalo(this, 40);

        SpawnVfx3dPayload.sendPillar(sl, getX(), getY(), getZ(), AureonForces.HOLY, 3.0F, TRANSFORM_TICKS);
        SpawnVfx3dPayload.sendMagicCircle(sl, getX(), getY() + 0.05D, getZ(), 0.0F, 90.0F, AureonForces.HOLY, 5.0F, TRANSFORM_TICKS);
        SpawnVfx3dPayload.sendShockwave(sl, getX(), getY() + 0.1D, getZ(), AureonForces.HOLY, 9.0F, 26);
        sl.playSound(null, blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 2.0F, 0.8F);
        sl.playSound(null, blockPosition(), SoundEvents.TOTEM_USE, SoundSource.HOSTILE, 1.0F, 0.7F);
        for (ServerPlayer p : sl.getEntitiesOfClass(ServerPlayer.class, this.getBoundingBox().inflate(48.0D))) {
            p.sendSystemMessage(Component.translatable("tenseicraft.aureon.illuminated", this.getDisplayName())
                    .withStyle(ChatFormatting.GOLD));
            p.sendSystemMessage(Component.translatable("tenseicraft.aureon.halo_hint")
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            CombatFeedbackPayload.sendCameraShake(p, 0.6F, 20);
        }
    }

    protected abstract void onIlluminated();

    /** Un clérigo devuelve la luz al portador, aunque su Halo ya estuviera roto. */
    public boolean canReceiveHalo() {
        return isIlluminated() && this.isAlive() && !isTransforming() && stunTicks <= 0 && halo.getIntegrity() <= 60.0F;
    }

    public void restoreHalo(float amount) {
        halo.light(amount);
        SuperForm.sendHalo(this, 40);
        if (this.level() instanceof ServerLevel sl) {
            SpawnVfx3dPayload.sendHealAura(sl, getX(), getY(), getZ(), AureonForces.HOLY, 2.0F, 24);
            sl.playSound(null, blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 1.0F, 1.6F);
        }
    }

    /** Una parada perfecta del jugador agrieta el Halo. */
    public void onPerfectlyParried() {
        if (halo.isLit() && !isTransforming() && halo.damage(AureonHalo.PARRY_DAMAGE)) breakHalo();
        telegraph.cancel();
    }

    /** Daño final tras el Halo (se llama al final del cálculo del golpe). */
    float absorb(DamageSource source, float damage) {
        if (!halo.isLit()) return damage;
        boolean broken = halo.damage(AureonHalo.fromHit(source, damage, this.getMaxHealth()));
        if (broken) breakHalo();
        else if (this.level() instanceof ServerLevel sl) {
            sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_HIT, SoundSource.HOSTILE, 0.9F,
                    0.8F + halo.getIntegrity() * 0.006F);
        }
        return damage * AureonHalo.DAMAGE_TAKEN;
    }

    private void breakHalo() {
        halo.extinguish();
        SuperForm.sendHalo(this, 0);
        stun(AureonHalo.STUN_TICKS);
        if (!(this.level() instanceof ServerLevel sl)) return;
        SpawnVfx3dPayload.sendShockwave(sl, getX(), getY() + 1.6D, getZ(), 0xFFFFFF, 4.0F, 16);
        sl.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 2.0D, getZ(), 40, 0.4D, 0.2D, 0.4D, 0.25D);
        sl.playSound(null, blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 1.6F, 0.6F);
        sl.playSound(null, blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 1.4F, 1.2F);
        for (ServerPlayer p : sl.getEntitiesOfClass(ServerPlayer.class, this.getBoundingBox().inflate(32.0D))) {
            p.displayClientMessage(Component.translatable("tenseicraft.aureon.halo_broken")
                    .withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD), true);
        }
    }

    public void stun(int ticks) {
        stunTicks = Math.max(stunTicks, ticks);
        telegraph.cancel();
        setBlockingOrParrying(false);
        this.getNavigation().stop();
    }

    public boolean isStunned() {
        return stunTicks > 0;
    }

    // --- Ciclo ---

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel sl)) return;
        if (!this.isAlive()) return;
        if (guardTicks > 0 && --guardTicks <= 0) setBlockingOrParrying(false);
        tickBars();

        if (transformTicks > 0) {
            transformTicks--;
            holdStill();
            return;
        }
        if (isIlluminated()) {
            if (halo.isLit()) {
                if (this.getTarget() != null && halo.decay()) breakHalo();
                else if (this.tickCount % 20 == 0) SuperForm.sendHalo(this, 40);
            }
        }
        if (stunTicks > 0) {
            stunTicks--;
            holdStill();
            if (this.tickCount % 6 == 0) {
                sl.sendParticles(ParticleTypes.CRIT, getX(), getY() + 2.1D, getZ(), 4, 0.3D, 0.05D, 0.3D, 0.02D);
            }
            if (stunTicks == 0) onStunEnd();
            return;
        }
        if (this.isNoAi()) { // congelado por una escena
            telegraph.cancel();
            return;
        }
        if (telegraph.tick()) return;
        if (com.pablo.tenseicraft.magic.AntiMagic.isSilenced(this)) return;
        LivingEntity target = this.getTarget();
        if (target != null && target.isAlive()) fight(sl, target);
    }

    protected void onStunEnd() {
    }

    private void holdStill() {
        this.getNavigation().stop();
        this.setDeltaMovement(0.0D, Math.min(0.0D, this.getDeltaMovement().y), 0.0D);
    }

    /** Técnicas propias, una vez por tick y sin ningún ataque cargándose. */
    protected abstract void fight(ServerLevel sl, LivingEntity target);

    /** Embestida con aviso, común al capitán y a Diego. */
    protected boolean tryDash(ServerLevel sl, LivingEntity target, int cooldown) {
        double dist = this.distanceTo(target);
        if (--dashCooldown > 0 || dist < 5.0D || dist > 16.0D) return false;
        dashCooldown = cooldown + this.getRandom().nextInt(40);
        Vec3 dir = TelegraphedAttack.flatDirection(this.position(), target.position());
        TelegraphedAttack.line(sl, this.position(), dir, TelegraphedAttack.DANGER, TelegraphedAttack.dashReach(1.5D), 16);
        telegraph.start(16, true, () -> {
            this.setDeltaMovement(dir.x * 1.5D, 0.25D, dir.z * 1.5D);
            this.hasImpulse = true;
            SpawnVfx3dPayload.sendDashBurst(sl, getX(), getY() + 0.95D, getZ(), this.getYRot(), 0.0F, AureonForces.HOLY, 1.4F, 10);
            sl.playSound(null, blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.1F, 1.1F);
        });
        return true;
    }

    /** Lanza de luz con aviso de línea. */
    protected boolean tryLance(ServerLevel sl, LivingEntity target, int cooldown, float damage) {
        double dist = this.distanceTo(target);
        if (--lanceCooldown > 0 || dist < 3.0D || dist > 18.0D || !this.hasLineOfSight(target)) return false;
        lanceCooldown = cooldown + this.getRandom().nextInt(30);
        Vec3 from = this.position();
        Vec3 dir = target.getEyePosition().subtract(0.0D, 0.5D, 0.0D).subtract(from.add(0.0D, 1.1D, 0.0D)).normalize();
        TelegraphedAttack.line(sl, from, TelegraphedAttack.flatDirection(from, target.position()), AureonForces.HOLY, 18.0D, 20);
        SpawnVfx3dPayload.sendCastSeal(sl, getX(), getEyeY() - 0.2D, getZ(), this.getYRot(), this.getXRot(), AureonForces.HOLY, 1.1F, 20);
        telegraph.start(20, true, () -> AureonForces.lance(sl, this, from, dir, 18.0D, 1.5D, damage));
        return true;
    }

    /** Juicio: un círculo bajo cada uno de hasta {@code targets} jugadores cercanos. */
    protected boolean tryJudgement(ServerLevel sl, LivingEntity target, int cooldown, int targets, float damage) {
        if (--judgementCooldown > 0 || this.distanceTo(target) > 24.0D) return false;
        judgementCooldown = cooldown + this.getRandom().nextInt(50);
        java.util.List<Vec3> spots = new java.util.ArrayList<>();
        spots.add(target.position());
        for (Player p : sl.getEntitiesOfClass(Player.class, this.getBoundingBox().inflate(20.0D),
                e -> e != target && e.isAlive() && !e.isCreative() && !e.isSpectator())) {
            if (spots.size() >= targets) break;
            spots.add(p.position());
        }
        for (Vec3 spot : spots) TelegraphedAttack.target(sl, spot, AureonForces.HOLY, 4.0D, 28);
        telegraph.start(28, true, () -> {
            for (Vec3 spot : spots) AureonForces.judgement(sl, this, spot, 4.0D, damage);
        });
        return true;
    }

    protected float attackPower() {
        return (float) this.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
    }

    protected void setStats(double hp, double damage) {
        GuildScaling.setTrueMaxHealth(this, hp);
        GuildScaling.setTrueAttackDamage(this, damage);
    }

    // --- Daño y bandos ---

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (isTransforming() && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        return super.hurt(source, amount);
    }

    @Override
    public boolean isAlliedTo(Entity other) {
        return AureonForces.isAureon(other) || super.isAlliedTo(other);
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return !AureonForces.isAureon(target) && super.canAttack(target);
    }

    // --- Barras: vida y Halo ---

    /** Solo los que pueden iluminarse llevan barra propia. */
    protected boolean hasBossBar() {
        return isIlluminated();
    }

    private void tickBars() {
        if (!hasBossBar()) return;
        if (healthBar == null) {
            healthBar = new ServerBossEvent(this.getDisplayName(), BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.NOTCHED_10);
            haloBar = new ServerBossEvent(Component.translatable("tenseicraft.aureon.halo_bar"),
                    BossEvent.BossBarColor.WHITE, BossEvent.BossBarOverlay.PROGRESS);
        }
        healthBar.setProgress(this.getHealth() / this.getMaxHealth());
        haloBar.setProgress(halo.getIntegrity() / AureonHalo.MAX);
        haloBar.setVisible(halo.isLit());
        if (this.tickCount % 20 != 0 || !(this.level() instanceof ServerLevel sl)) return;
        healthBar.setName(this.getDisplayName());
        for (ServerPlayer p : sl.players()) {
            if (p.distanceToSqr(this) <= 48.0D * 48.0D) {
                healthBar.addPlayer(p);
                haloBar.addPlayer(p);
            } else {
                healthBar.removePlayer(p);
                haloBar.removePlayer(p);
            }
        }
    }

    private void clearBars() {
        if (healthBar == null) return;
        healthBar.removeAllPlayers();
        haloBar.removeAllPlayers();
        healthBar = null;
        haloBar = null;
    }

    @Override
    public void remove(RemovalReason reason) {
        clearBars();
        super.remove(reason);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (this.dead) {
            clearBars();
            if (!this.level().isClientSide()) SuperForm.sendHalo(this, 0);
        }
    }

    // --- RpgCombatDuelist ---

    @Override public int getCombatCombo() { return this.entityData.get(DATA_COMBO); }
    @Override public void setCombatCombo(int combo) { this.entityData.set(DATA_COMBO, combo); }
    @Override public boolean isBlockingOrParrying() { return this.entityData.get(DATA_GUARDING); }
    @Override public long getLastAttackGameTime() { return lastAttackGameTime; }
    @Override public void setLastAttackGameTime(long time) { this.lastAttackGameTime = time; }
    @Override public PathfinderMob getDuelistMob() { return this; }

    @Override
    public void setBlockingOrParrying(boolean parrying) {
        guard(parrying ? 8 : 0);
    }

    protected void guard(int ticks) {
        this.guardTicks = ticks;
        this.entityData.set(DATA_GUARDING, ticks > 0);
    }

    @Override
    public boolean isCombatSuspended() {
        return telegraph.isRooted() || isStunned() || isTransforming();
    }

    @Override
    public ThreatLevel getThreatRank() {
        return isIlluminated() ? ThreatLevel.HAZARD : ThreatLevel.A;
    }

    // --- Varios ---

    protected void arm(EquipmentSlot slot, net.minecraft.world.item.ItemStack stack) {
        this.setItemSlot(slot, stack);
        this.setDropChance(slot, 0.0F);
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return halo.isLit() ? SoundEvents.AMETHYST_BLOCK_HIT : SoundEvents.PLAYER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.PLAYER_DEATH;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Illuminated", isIlluminated());
        tag.putFloat("Halo", halo.getIntegrity());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.entityData.set(DATA_ILLUMINATED, tag.getBoolean("Illuminated"));
        halo.extinguish();
        halo.light(tag.getFloat("Halo"));
    }
}
