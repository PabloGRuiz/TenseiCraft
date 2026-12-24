package com.pablo.tenseicraft.entities;

import com.pablo.tenseicraft.data.ThreatRanked;

import com.pablo.tenseicraft.court.EclipseInvasionManager;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.entities.ai.RpgCombatDuelist;
import com.pablo.tenseicraft.entities.ai.RpgDuelCombatGoal;
import com.pablo.tenseicraft.entities.ai.TelegraphedAttack;
import com.pablo.tenseicraft.guild.GuildScaling;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import com.pablo.tenseicraft.world.dimension.ModDimensions;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Jefes de la Orden del Eclipse. Una clase, dos tipos de entidad:
 * <ul>
 *   <li><b>Noctis</b>, Comandante del Eclipse (rango A): espadachín de sombras. Acorralado, lanza el
 *       Hechizo Inverso y arrastra al grupo al Abismo, donde se libra el resto del duelo.</li>
 *   <li><b>Vesperion</b>, Sumo Sacerdote (Hazard): el líder. Sol Negro, Corona del Eclipse y, a media vida,
 *       llama a sus hechiceros.</li>
 * </ul>
 * El {@link EclipseInvasionManager} los crea, fija su vida y decide qué pasa cuando caen.
 */
public class EclipseBossEntity extends Monster implements RpgCombatDuelist, GrimoireBearer, ThreatRanked {

    public static final double NOCTIS_HP = 1500.0D;
    public static final double NOCTIS_DMG = 18.0D;
    public static final double VESPERION_HP = 3600.0D;
    public static final double VESPERION_DMG = 24.0D;
    /** Vida a la que Noctis, en la ciudad, se ve acorralado y abre el Abismo. */
    private static final float CORNERED_FRACTION = 0.35F;
    private static final int INVERSE_CAST_TICKS = 60;
    private static final double STEP_RADIUS = 2.6D;
    private static final double SUN_RADIUS = 4.0D;
    private static final double CORONA_RADIUS = 7.0D;

    private ServerBossEvent bossEvent;
    private RpgDuelCombatGoal<EclipseBossEntity> meleeGoal;
    private final TelegraphedAttack telegraph = new TelegraphedAttack(this);
    private List<AbstractSpell> spellPool = List.of();

    private int combo;
    private boolean parrying;
    private long lastAttackGameTime;
    private int dashCooldown = 80;
    private int stepCooldown = 120;
    private int spellCooldown = 70;
    private int sunCooldown = 140;
    private int coronaCooldown = 260;
    private boolean inverseUsed;
    private boolean castingInverse;
    private boolean enraged;

    public EclipseBossEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 400;
        this.setPersistenceRequired();
        if (this.meleeGoal == null) this.meleeGoal = new RpgDuelCombatGoal<>(this, 1.3D);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 500.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.32D)
                .add(Attributes.ATTACK_DAMAGE, 14.0D)
                .add(Attributes.ARMOR, 14.0D)
                .add(Attributes.ARMOR_TOUGHNESS, 6.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.85D)
                .add(Attributes.FOLLOW_RANGE, 48.0D);
    }

    public boolean isVesperion() {
        return this.getType() == ModEntities.VESPERION.get();
    }

    public ThreatLevel threat() {
        return isVesperion() ? ThreatLevel.HAZARD : ThreatLevel.A;
    }

    private Component bossName() {
        return Component.translatable(isVesperion() ? "entity.tenseicraft.vesperion" : "entity.tenseicraft.noctis")
                .append(" ").append(threat().getBadge());
    }

    private ServerBossEvent bar() {
        if (bossEvent == null) {
            bossEvent = (ServerBossEvent) new ServerBossEvent(bossName(),
                    isVesperion() ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.PURPLE,
                    BossEvent.BossBarOverlay.NOTCHED_10).setDarkenScreen(true);
        }
        return bossEvent;
    }

    /**
     * Equipa al jefe y fija su vida real. Llamar justo después de añadirlo al mundo.
     * @param healthFraction vida con la que aparece (Noctis llega al Abismo ya herido)
     */
    public void configure(float healthFraction) {
        boolean v = isVesperion();
        this.setItemSlot(EquipmentSlot.MAINHAND, NpcSpellCasterHelper.createSpiritualSwordStack(
                SpiritualSwordItem.BladeElement.UMBRA, this.getRandom(), v, v ? "Vesperion" : "Noctis"));
        this.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(ModItems.COURT_GRIMOIRE.get()));
        this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
        this.setDropChance(EquipmentSlot.OFFHAND, 0.0F);
        GuildScaling.setTrueMaxHealth(this, v ? VESPERION_HP : NOCTIS_HP);
        GuildScaling.setTrueAttackDamage(this, v ? VESPERION_DMG : NOCTIS_DMG);
        ThreatLevel.fixThreat(this, threat());
        this.setHealth(Math.max(1.0F, this.getMaxHealth() * healthFraction));
        this.setCustomName(bossName().copy().withStyle(v ? ChatFormatting.GOLD : ChatFormatting.DARK_PURPLE));
        this.setCustomNameVisible(true);
    }

    /** Noctis ya usó el Hechizo Inverso: en el Abismo pelea hasta el final. */
    public void markInverseUsed() {
        this.inverseUsed = true;
    }

    // --- RpgCombatDuelist / GrimoireBearer ---

    @Override public int getCombatCombo() { return combo; }
    @Override public void setCombatCombo(int combo) { this.combo = combo; }
    @Override public boolean isBlockingOrParrying() { return parrying; }
    @Override public void setBlockingOrParrying(boolean parrying) { this.parrying = parrying; }
    @Override public long getLastAttackGameTime() { return lastAttackGameTime; }
    @Override public void setLastAttackGameTime(long time) { this.lastAttackGameTime = time; }
    @Override public PathfinderMob getDuelistMob() { return this; }
    @Override public boolean isCombatSuspended() { return this.telegraph.isRooted() || castingInverse; }

    @Override public SpiritualSwordItem.BladeElement getGrimoireElement() { return SpiritualSwordItem.BladeElement.UMBRA; }
    @Override public boolean isGrimoireFloatingActive() { return this.isAlive(); }
    @Override public int getSkinVariant() { return isVesperion() ? 1 : 0; }

    @Override
    protected void registerGoals() {
        if (this.meleeGoal == null) this.meleeGoal = new RpgDuelCombatGoal<>(this, 1.3D);
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, this.meleeGoal);
        this.goalSelector.addGoal(4, new WaterAvoidingRandomStrollGoal(this, 0.8D));
        this.goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 16.0F));
        this.goalSelector.addGoal(6, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, CourtMageEntity.class, true));
        this.targetSelector.addGoal(4, new NearestAttackableTargetGoal<>(this, IronGolem.class, true));
    }

    // --- Daño: Noctis no puede caer en la ciudad antes de abrir el Abismo ---

    private boolean canOpenAbyss() {
        return !isVesperion() && !inverseUsed && !ModDimensions.isAbyssRift(this.level())
                && EclipseInvasionManager.isNoctisPhase();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (castingInverse) amount *= 0.25F;
        if (!this.level().isClientSide() && canOpenAbyss()) {
            float floor = this.getMaxHealth() * 0.10F;
            if (this.getHealth() - amount < floor) amount = Math.max(0.0F, this.getHealth() - floor);
        }
        return super.hurt(source, amount);
    }

    // --- Ciclo ---

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel sl)) return;
        bar().setProgress(this.getHealth() / this.getMaxHealth());

        if (this.tickCount % 10 == 0) {
            sl.sendParticles(isVesperion() ? ParticleTypes.SMALL_FLAME : ParticleTypes.SQUID_INK,
                    getX(), getY() + 1.1, getZ(), 3, 0.3, 0.6, 0.3, 0.01);
        }
        if (this.tickCount % 40 == 0) {
            AABB search = this.getBoundingBox().inflate(5.0D);
            if (sl.getEntitiesOfClass(GrimoireEntity.class, search, g -> this.getUUID().equals(g.getOwnerUUID())).isEmpty()) {
                sl.addFreshEntity(new GrimoireEntity(sl, this, getGrimoireElement()));
            }
        }

        if (canOpenAbyss() && !castingInverse && this.getHealth() <= this.getMaxHealth() * CORNERED_FRACTION) {
            startInverseSpell(sl);
        }
        if (isVesperion() && !enraged && this.getHealth() <= this.getMaxHealth() * 0.5F) {
            enrage(sl);
        }

        if (this.telegraph.tick()) return;
        if (castingInverse) return;
        if (com.pablo.tenseicraft.magic.AntiMagic.isSilenced(this)) return;

        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive()) return;
        double dist = Math.sqrt(this.distanceToSqr(target));
        int speedUp = enraged ? 2 : 1;

        if ((dashCooldown -= speedUp) <= 0 && dist >= 4.0D && dist <= 16.0D) {
            dashCooldown = 90 + this.getRandom().nextInt(40);
            Vec3 dir = TelegraphedAttack.flatDirection(this.position(), target.position());
            TelegraphedAttack.line(sl, this.position(), dir, TelegraphedAttack.ABYSS, TelegraphedAttack.dashReach(1.5D), 16);
            this.telegraph.start(16, true, () -> dash(sl, dir));
            return;
        }
        if (isVesperion()) {
            if ((coronaCooldown -= speedUp) <= 0 && dist <= CORONA_RADIUS) {
                coronaCooldown = 300 + this.getRandom().nextInt(80);
                Vec3 center = this.position();
                TelegraphedAttack.circle(sl, center, TelegraphedAttack.DANGER, CORONA_RADIUS, 40);
                SpawnVfx3dPayload.sendMagicCircle(sl, getX(), getY() + 0.05, getZ(), 0.0F, 90.0F, 0xFFAA22, (float) CORONA_RADIUS, 40);
                say(sl, "tenseicraft.eclipse.vesperion.corona");
                this.telegraph.start(40, true, () -> corona(sl, center));
                return;
            }
            if ((sunCooldown -= speedUp) <= 0 && dist <= 24.0D) {
                sunCooldown = 160 + this.getRandom().nextInt(60);
                Vec3 spot = target.position();
                TelegraphedAttack.target(sl, spot, TelegraphedAttack.DANGER, SUN_RADIUS, 30);
                this.telegraph.start(30, true, () -> blackSun(sl, spot));
                return;
            }
        } else if ((stepCooldown -= speedUp) <= 0 && dist <= 20.0D) {
            stepCooldown = 110 + this.getRandom().nextInt(50);
            LivingEntity victim = target;
            Vec3 spot = target.position();
            TelegraphedAttack.circle(sl, spot, TelegraphedAttack.ABYSS, STEP_RADIUS, 16);
            this.telegraph.start(16, true, () -> shadowStep(sl, victim, spot));
            return;
        }
        if ((spellCooldown -= speedUp) <= 0 && dist > 7.0D && dist <= 24.0D && this.hasLineOfSight(target)) {
            spellCooldown = 70 + this.getRandom().nextInt(40);
            AbstractSpell chosen = pickSpell();
            Vec3 spot = target.position();
            TelegraphedAttack.target(sl, spot, TelegraphedAttack.ABYSS, 2.0D, 18);
            float dmg = (float) (isVesperion() ? VESPERION_DMG * 0.7D : NOCTIS_DMG * 0.7D);
            this.telegraph.start(18, false, () -> NpcSpellCasterHelper.castSpellAtTarget(
                    sl, this, target, chosen, 5, getGrimoireElement(), dmg, spot));
        }
    }

    private AbstractSpell pickSpell() {
        if (spellPool == null || spellPool.isEmpty()) {
            spellPool = NpcSpellCasterHelper.buildSpellPoolForElement(getGrimoireElement(), this.getRandom(), 4);
        }
        return spellPool.isEmpty() ? null : spellPool.get(this.getRandom().nextInt(spellPool.size()));
    }

    // --- Técnicas ---

    private void dash(ServerLevel sl, Vec3 dir) {
        this.setDeltaMovement(dir.x * 1.5D, 0.3D, dir.z * 1.5D);
        this.hasImpulse = true;
        sl.playSound(null, getX(), getY(), getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.2F, 0.9F);
        SpawnVfx3dPayload.sendDashBurst(sl, getX(), getY() + 0.95D, getZ(), this.getYRot(), 0.0F,
                isVesperion() ? 0xFFAA22 : 0x8822CC, 1.5F, 10);
    }

    private void shadowStep(ServerLevel sl, LivingEntity target, Vec3 spot) {
        Vec3 behind = spot.subtract(target.getLookAngle().multiply(1.0D, 0.0D, 1.0D).normalize().scale(1.8D));
        sl.sendParticles(ParticleTypes.PORTAL, getX(), getY() + 1.0, getZ(), 30, 0.4, 0.6, 0.4, 0.2);
        this.teleportTo(behind.x, spot.y, behind.z);
        this.lookAt(target, 360.0F, 360.0F);
        sl.playSound(null, getX(), getY(), getZ(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.2F, 0.8F);
        sl.sendParticles(ParticleTypes.PORTAL, getX(), getY() + 1.0, getZ(), 30, 0.4, 0.6, 0.4, 0.2);
        this.swing(InteractionHand.MAIN_HAND);
        if (target.isAlive() && TelegraphedAttack.isInside(target, spot, STEP_RADIUS)) {
            this.doHurtTarget(target);
        }
    }

    private void blackSun(ServerLevel sl, Vec3 spot) {
        SpawnVfx3dPayload.sendPillar(sl, spot.x, spot.y, spot.z, 0x221100, (float) SUN_RADIUS, 30);
        SpawnVfx3dPayload.sendShockwave(sl, spot.x, spot.y + 0.1D, spot.z, 0xFFAA22, (float) SUN_RADIUS, 18);
        sl.playSound(null, spot.x, spot.y, spot.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.0F, 0.6F);
        float dmg = (float) VESPERION_DMG * 1.1F;
        for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, new AABB(spot, spot).inflate(SUN_RADIUS, 3.0D, SUN_RADIUS),
                e -> e != this && e.isAlive() && !(e instanceof EclipseCultistEntity) && !(e instanceof EclipseBossEntity))) {
            if (TelegraphedAttack.isInside(hit, spot, SUN_RADIUS)) {
                hit.hurt(this.damageSources().indirectMagic(this, this), dmg);
            }
        }
    }

    private void corona(ServerLevel sl, Vec3 center) {
        SpawnVfx3dPayload.sendShockwave(sl, center.x, center.y + 0.1D, center.z, 0xFFCC33, (float) CORONA_RADIUS, 24);
        SpawnVfx3dPayload.sendDomainDome(sl, center.x, center.y, center.z, 0x332200, (float) CORONA_RADIUS, 20);
        sl.playSound(null, center.x, center.y, center.z, SoundEvents.WITHER_BREAK_BLOCK, SoundSource.HOSTILE, 1.2F, 0.7F);
        float dmg = (float) VESPERION_DMG * 0.9F;
        for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(CORONA_RADIUS, 3.0D, CORONA_RADIUS),
                e -> e != this && e.isAlive() && !(e instanceof EclipseCultistEntity) && !(e instanceof EclipseBossEntity))) {
            if (TelegraphedAttack.isInside(hit, center, CORONA_RADIUS)) {
                hit.hurt(this.damageSources().indirectMagic(this, this), dmg);
                Vec3 push = hit.position().subtract(center).normalize().scale(1.2D);
                hit.push(push.x, 0.4D, push.z);
                hit.hurtMarked = true;
            }
        }
    }

    private void enrage(ServerLevel sl) {
        enraged = true;
        this.telegraph.cancel();
        bar().setColor(BossEvent.BossBarColor.RED);
        say(sl, "tenseicraft.eclipse.vesperion.enrage");
        sl.playSound(null, getX(), getY(), getZ(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.0F, 1.2F);
        SpawnVfx3dPayload.sendPillar(sl, getX(), getY(), getZ(), 0xFFAA22, 2.6F, 40);
        EclipseInvasionManager.summonGuard(sl, this, 3);
    }

    private void startInverseSpell(ServerLevel sl) {
        castingInverse = true;
        this.telegraph.cancel();
        this.getNavigation().stop();
        say(sl, "tenseicraft.eclipse.noctis.inverse");
        sl.playSound(null, getX(), getY(), getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 1.5F, 0.5F);
        SpawnVfx3dPayload.sendMagicCircle(sl, getX(), getY() + 0.05, getZ(), 0.0F, 90.0F, 0x6611AA, 9.0F, INVERSE_CAST_TICKS);
        TelegraphedAttack.circle(sl, this.position(), TelegraphedAttack.ABYSS, 9.0D, INVERSE_CAST_TICKS);
        this.telegraph.start(INVERSE_CAST_TICKS, true, () -> {
            castingInverse = false;
            inverseUsed = true;
            EclipseInvasionManager.onNoctisInverseSpell(sl, this);
        });
    }

    private void say(ServerLevel sl, String key) {
        Component line = Component.translatable(key).withStyle(isVesperion() ? ChatFormatting.GOLD : ChatFormatting.DARK_PURPLE);
        for (Player p : sl.getEntitiesOfClass(Player.class, this.getBoundingBox().inflate(64.0D))) {
            p.sendSystemMessage(line);
        }
    }

    // --- Barra, muerte, guardado ---

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        bar().addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bar().removePlayer(player);
    }

    @Override
    public void die(DamageSource source) {
        bar().removeAllPlayers();
        super.die(source);
        if (this.dead && this.level() instanceof ServerLevel sl) {
            EclipseInvasionManager.onBossDefeated(sl, this);
        }
    }

    @Override
    public boolean isAlwaysExperienceDropper() {
        return true;
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        this.spawnAtLocation(new ItemStack(ModItems.TENC.get(), isVesperion() ? 40 + this.getRandom().nextInt(20) : 20 + this.getRandom().nextInt(10)));
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.EVOKER_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.WITHER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.WITHER_DEATH;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("InverseUsed", inverseUsed);
        tag.putBoolean("Enraged", enraged);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        inverseUsed = tag.getBoolean("InverseUsed");
        enraged = tag.getBoolean("Enraged");
    }

    /** Rango de Amenaza declarado: el mismo que muestra su nombre (ver ThreatRanked). */
    @Override
    public ThreatLevel getThreatRank() {
        return threat();
    }
}
