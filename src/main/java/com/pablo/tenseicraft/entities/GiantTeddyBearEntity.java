package com.pablo.tenseicraft.entities;

import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.data.ThreatRanked;
import com.pablo.tenseicraft.entities.ai.TelegraphedAttack;
import com.pablo.tenseicraft.init.ModSounds;
import com.pablo.tenseicraft.mobs.tactics.TacticsHelper;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import com.pablo.tenseicraft.world.arena.PatronArenaManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Teddy Bear gigante: la invocación con la que Tomper pone a prueba a quien quiere su magia.
 * Pelea en el Taller de Hilos (dimensión propia), solo contra su retador.
 * <ul>
 *     <li>Manotazos cuerpo a cuerpo (con la animación de puñetazos del osito).</li>
 *     <li>Pisotón Acolchado: marca un círculo a su alrededor y lo aplasta todo con una onda de choque.</li>
 *     <li>Rodada de Peluche: marca una línea y rueda hacia adelante arrollando a quien siga en ella.</li>
 *     <li>Fase 2 (menos del 50%): Lluvia de Agujas sobre el retador y ataques más rápidos.</li>
 * </ul>
 */
public class GiantTeddyBearEntity extends Monster implements ThreatRanked, TeddyAnimated {

    private static final EntityDataAccessor<Integer> DATA_RANK =
            SynchedEntityData.defineId(GiantTeddyBearEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_FLAILING =
            SynchedEntityData.defineId(GiantTeddyBearEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_CHEER =
            SynchedEntityData.defineId(GiantTeddyBearEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_PUNCH_TICKS =
            SynchedEntityData.defineId(GiantTeddyBearEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_PUNCH_HAND =
            SynchedEntityData.defineId(GiantTeddyBearEntity.class, EntityDataSerializers.INT);

    private static final int PINK = 0xF4A8D4;

    private final ServerBossEvent bossEvent = (ServerBossEvent) new ServerBossEvent(
            Component.translatable("tenseicraft.boss.giant_teddy.bar", ThreatLevel.D.getShortBadge()),
            BossEvent.BossBarColor.PINK, BossEvent.BossBarOverlay.NOTCHED_10);

    private final TelegraphedAttack telegraph = new TelegraphedAttack(this);
    @Nullable
    private UUID challengerUuid;
    @Nullable
    private BlockPos home;
    private double baseDamage = 8.0D;
    private boolean phase2 = false;

    private int slamCooldown = 80;
    private int rollCooldown = 140;
    private int needleCooldown = 0;
    private int rollTicks = 0;
    @Nullable
    private Vec3 rollDir;

    public GiantTeddyBearEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 400;
        this.setPersistenceRequired();
        this.addTag(TacticsHelper.BOSS_TAG);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 160.0D)
                .add(Attributes.ATTACK_DAMAGE, 8.0D)
                .add(Attributes.ARMOR, 6.0D)
                .add(Attributes.ARMOR_TOUGHNESS, 2.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.9D)
                .add(Attributes.MOVEMENT_SPEED, 0.27D)
                .add(Attributes.FOLLOW_RANGE, 48.0D)
                .add(Attributes.STEP_HEIGHT, 1.5D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_RANK, ThreatLevel.D.ordinal());
        builder.define(DATA_FLAILING, false);
        builder.define(DATA_CHEER, false);
        builder.define(DATA_PUNCH_TICKS, 0);
        builder.define(DATA_PUNCH_HAND, 0);
    }

    // ------------------------------------------------------------------ animación (modelo del osito)

    @Override
    public boolean isFlailing() {
        return this.entityData.get(DATA_FLAILING);
    }

    @Override
    public boolean isBuffing() {
        return this.entityData.get(DATA_CHEER);
    }

    @Override
    public int getPunchTicks() {
        return this.entityData.get(DATA_PUNCH_TICKS);
    }

    @Override
    public int getPunchHand() {
        return this.entityData.get(DATA_PUNCH_HAND);
    }

    public ThreatLevel getTeddyThreatLevel() {
        ThreatLevel[] v = ThreatLevel.values();
        return v[Math.max(0, Math.min(v.length - 1, this.entityData.get(DATA_RANK)))];
    }

    @Nullable
    public UUID getChallengerUuid() {
        return challengerUuid;
    }

    /** Ajusta vida, daño y rango al retador (uno por encima de su rango, mínimo E); {@code home} es el centro de la arena. */
    public void configureForChallenger(ServerPlayer challenger, BlockPos home) {
        this.challengerUuid = challenger.getUUID();
        this.home = home.immutable();
        PlayerRpgData rpg = challenger.getData(ModAttachments.PLAYER_RPG_DATA);
        AdventurerRank rank = rpg != null ? rpg.getRank() : AdventurerRank.F;
        int idx = Math.max(ThreatLevel.E.ordinal(), Math.min(ThreatLevel.HAZARD.ordinal(), rank.getIndex() + 1));
        ThreatLevel threat = ThreatLevel.values()[idx];
        this.entityData.set(DATA_RANK, threat.ordinal());

        this.baseDamage = Math.max(6.0D, threat.getTargetDamage());
        setBase(Attributes.MAX_HEALTH, threat.getTargetHp() * 2.2D);
        setBase(Attributes.ATTACK_DAMAGE, baseDamage);
        setBase(Attributes.ARMOR, Math.max(4.0D, threat.getTargetArmor() + 1.0D));
        setBase(Attributes.ARMOR_TOUGHNESS, Math.max(1.0D, threat.getTargetToughness() + 1.0D));
        setBase(Attributes.MOVEMENT_SPEED, Math.min(0.34D, 0.26D + threat.getTargetSpeedBonus() * 0.3D));
        this.setHealth(this.getMaxHealth());

        Component title = Component.translatable("tenseicraft.boss.giant_teddy.bar", threat.getShortBadge());
        this.setCustomName(title);
        this.setCustomNameVisible(true);
        this.bossEvent.setName(title);
    }

    private void setBase(net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attr, double v) {
        AttributeInstance inst = this.getAttribute(attr);
        if (inst != null) inst.setBaseValue(v);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.1D, true) {
            @Override
            public boolean canUse() {
                return !busy() && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return !busy() && super.canContinueToUse();
            }
        });
        this.goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 32.0F));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true,
                e -> e instanceof Player p && p.isAlive() && !p.isCreative() && !p.isSpectator()));
    }

    private boolean busy() {
        return telegraph.isRooted() || rollTicks > 0;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        this.bossEvent.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        this.bossEvent.removePlayer(player);
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean hit = super.doHurtTarget(target);
        if (hit) {
            this.entityData.set(DATA_PUNCH_TICKS, 10);
            this.entityData.set(DATA_PUNCH_HAND, this.random.nextInt(2));
            this.swing(InteractionHand.MAIN_HAND);
            if (this.level() instanceof ServerLevel sl) {
                sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.WOOL_PLACE, SoundSource.HOSTILE, 1.6F, 0.5F);
            }
        }
        return hit;
    }

    // =====================================================================
    // Combate
    // =====================================================================

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        this.bossEvent.setProgress(this.getHealth() / Math.max(1.0F, this.getMaxHealth()));
        if (!(this.level() instanceof ServerLevel sl)) return;

        int punch = this.entityData.get(DATA_PUNCH_TICKS);
        if (punch > 0) this.entityData.set(DATA_PUNCH_TICKS, punch - 1);

        if (this.tickCount % 6 == 0) {
            sl.sendParticles(ParticleTypes.CHERRY_LEAVES, this.getX(), this.getY() + 2.0D, this.getZ(), 1, 1.2D, 1.0D, 1.2D, 0.0D);
        }

        Player target = findTarget(sl);
        if (target != null && (this.getTarget() == null || !this.getTarget().isAlive())) this.setTarget(target);
        this.entityData.set(DATA_FLAILING, target != null && rollTicks == 0);

        if (home != null && this.distanceToSqr(Vec3.atBottomCenterOf(home)) > 30.0D * 30.0D && rollTicks == 0) {
            this.teleportTo(home.getX() + 0.5D, home.getY(), home.getZ() + 0.5D);
            this.getNavigation().stop();
        }

        if (!phase2 && this.getHealth() <= this.getMaxHealth() * 0.5F) enterPhase2(sl);

        if (rollTicks > 0) {
            tickRoll(sl);
            return;
        }
        if (this.telegraph.tick()) return;
        this.entityData.set(DATA_CHEER, false);

        if (slamCooldown > 0) slamCooldown--;
        if (rollCooldown > 0) rollCooldown--;
        if (needleCooldown > 0) needleCooldown--;
        if (target == null || !target.isAlive()) return;

        if (phase2 && needleCooldown <= 0) {
            needleCooldown = 220;
            needleRain(sl, target);
            return;
        }

        double distSq = this.distanceToSqr(target);
        if (slamCooldown <= 0 && distSq <= 7.0D * 7.0D) {
            slamCooldown = phase2 ? 100 : 150;
            startSlam(sl);
            return;
        }
        if (rollCooldown <= 0 && distSq >= 8.0D * 8.0D && distSq <= 20.0D * 20.0D && this.hasLineOfSight(target)) {
            rollCooldown = phase2 ? 110 : 170;
            startRoll(sl, target);
        }
    }

    @Nullable
    private Player findTarget(ServerLevel sl) {
        if (challengerUuid != null) {
            Player p = sl.getPlayerByUUID(challengerUuid);
            if (p != null && p.isAlive() && !p.isSpectator() && !p.isCreative()) return p;
        }
        Player nearest = sl.getNearestPlayer(this, 48.0D);
        return nearest != null && !nearest.isCreative() && !nearest.isSpectator() ? nearest : null;
    }

    private double slamRadius() {
        return phase2 ? 6.5D : 5.5D;
    }

    private void startSlam(ServerLevel sl) {
        int windup = phase2 ? 18 : 26;
        TelegraphedAttack.circle(sl, this.position(), TelegraphedAttack.DANGER, slamRadius(), windup + 6);
        this.entityData.set(DATA_CHEER, true);
        sl.playSound(null, this.getX(), this.getY(), this.getZ(), ModSounds.TOMPER_BEAR_CHEER.get(), SoundSource.HOSTILE, 1.6F, 0.5F);
        this.telegraph.start(windup, true, () -> slam(sl));
    }

    private void slam(ServerLevel sl) {
        this.entityData.set(DATA_CHEER, false);
        double r = slamRadius();
        float dmg = (float) (baseDamage * (phase2 ? 1.5D : 1.25D));
        for (Player p : sl.getEntitiesOfClass(Player.class, this.getBoundingBox().inflate(r, 3.0D, r), LivingEntity::isAlive)) {
            if (p.isCreative() || p.isSpectator() || !TelegraphedAttack.isInside(p, this.position(), r)) continue;
            p.hurt(sl.damageSources().mobAttack(this), dmg);
            Vec3 away = p.position().subtract(this.position()).multiply(1, 0, 1);
            if (away.lengthSqr() < 1.0E-4D) away = new Vec3(0, 0, 1);
            p.setDeltaMovement(away.normalize().scale(1.0D).add(0.0D, 0.6D, 0.0D));
            p.hurtMarked = true;
        }
        SpawnVfx3dPayload.sendShockwave(sl, this.getX(), this.getY() + 0.08D, this.getZ(), PINK, (float) r + 0.5F, 18);
        sl.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 0.2D, this.getZ(), 40, r * 0.5D, 0.2D, r * 0.5D, 0.05D);
        sl.sendParticles(ParticleTypes.CHERRY_LEAVES, this.getX(), this.getY() + 0.5D, this.getZ(), 30, r * 0.5D, 0.5D, r * 0.5D, 0.05D);
        sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 0.8F, 0.7F);
        sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.WOOL_BREAK, SoundSource.HOSTILE, 2.0F, 0.4F);
        for (ServerPlayer sp : sl.getPlayers(p -> p.distanceToSqr(this) <= 16.0D * 16.0D)) {
            com.pablo.tenseicraft.network.CombatFeedbackPayload.sendCameraShake(sp, 0.8F, 12);
        }
    }

    private static final double ROLL_LENGTH = 16.0D;

    private void startRoll(ServerLevel sl, Player target) {
        Vec3 dir = TelegraphedAttack.flatDirection(this.position(), target.position());
        int windup = phase2 ? 14 : 20;
        TelegraphedAttack.line(sl, this.position(), dir, TelegraphedAttack.DANGER, ROLL_LENGTH, windup + 12);
        sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 0.9F, 1.6F);
        this.telegraph.start(windup, true, () -> {
            this.rollDir = dir;
            this.rollTicks = 1;
        });
    }

    private void tickRoll(ServerLevel sl) {
        rollTicks++;
        Vec3 dir = rollDir != null ? rollDir : this.getLookAngle().multiply(1, 0, 1).normalize();
        double speed = phase2 ? 1.25D : 1.0D;
        this.setDeltaMovement(dir.x * speed, this.getDeltaMovement().y, dir.z * speed);
        this.hurtMarked = true;
        this.setYRot((float) (Math.toDegrees(Math.atan2(-dir.x, dir.z))));
        this.yBodyRot = this.getYRot();
        sl.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 0.3D, this.getZ(), 2, 0.6D, 0.1D, 0.6D, 0.01D);

        float dmg = (float) (baseDamage * (phase2 ? 1.2D : 1.0D));
        for (Player p : sl.getEntitiesOfClass(Player.class, this.getBoundingBox().inflate(0.8D), LivingEntity::isAlive)) {
            if (p.isCreative() || p.isSpectator() || p.invulnerableTime > 0) continue;
            p.hurt(sl.damageSources().mobAttack(this), dmg);
            p.setDeltaMovement(dir.x * 1.2D, 0.55D, dir.z * 1.2D);
            p.hurtMarked = true;
        }
        if (rollTicks > (int) (ROLL_LENGTH / speed) || this.horizontalCollision) {
            rollTicks = 0;
            rollDir = null;
            this.setDeltaMovement(Vec3.ZERO);
            if (this.horizontalCollision) {
                // Se choca y queda aturdido un momento: ventana para castigarlo
                this.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 5, false, false));
                sl.sendParticles(ParticleTypes.CRIT, this.getX(), this.getY() + 3.0D, this.getZ(), 12, 0.6D, 0.3D, 0.6D, 0.1D);
                sl.playSound(null, this.getX(), this.getY(), this.getZ(), ModSounds.TOMPER_BEAR_HURT.get(), SoundSource.HOSTILE, 1.4F, 0.5F);
            }
        }
    }

    /** Una lluvia de agujas cae sobre el círculo marcado alrededor del retador. */
    private void needleRain(ServerLevel sl, Player target) {
        Vec3 center = target.position();
        int windup = 24;
        double radius = 4.5D;
        TelegraphedAttack.circle(sl, center, TelegraphedAttack.DANGER, radius, windup + 10);
        this.entityData.set(DATA_CHEER, true);
        sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.TRIDENT_RIPTIDE_1.value(), SoundSource.HOSTILE, 1.2F, 1.4F);
        this.telegraph.start(windup, false, () -> {
            int n = 18;
            for (int i = 0; i < n; i++) {
                double a = this.random.nextDouble() * Math.PI * 2.0D;
                double d = Math.sqrt(this.random.nextDouble()) * radius;
                double x = center.x + Math.cos(a) * d;
                double z = center.z + Math.sin(a) * d;
                ThrownNeedleEntity needle = new ThrownNeedleEntity(sl, this);
                needle.setPos(x, center.y + 9.0D + this.random.nextDouble() * 3.0D, z);
                needle.setBaseDamage(baseDamage * 0.35D);
                needle.shoot(0.0D, -1.0D, 0.0D, 1.6F, 0.4F);
                sl.addFreshEntity(needle);
            }
            sl.playSound(null, center.x, center.y, center.z, SoundEvents.TRIDENT_THROW.value(), SoundSource.HOSTILE, 1.4F, 1.6F);
        });
    }

    private void enterPhase2(ServerLevel sl) {
        phase2 = true;
        this.bossEvent.setColor(BossEvent.BossBarColor.RED);
        this.telegraph.cancel();
        rollTicks = 0;
        AttributeInstance spd = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (spd != null) spd.setBaseValue(Math.min(0.40D, spd.getBaseValue() * 1.2D));
        setBase(Attributes.ATTACK_DAMAGE, baseDamage * 1.25D);
        needleCooldown = 30;
        broadcast(sl, Component.translatable("tenseicraft.boss.giant_teddy.phase2").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
        SpawnVfx3dPayload.sendPillar(sl, this.getX(), this.getY(), this.getZ(), PINK, 2.6F, 36);
        sl.playSound(null, this.getX(), this.getY(), this.getZ(), ModSounds.TOMPER_BEAR_CHEER.get(), SoundSource.HOSTILE, 2.0F, 0.4F);
    }

    private void broadcast(ServerLevel sl, Component msg) {
        for (ServerPlayer sp : sl.players()) {
            if (sp.distanceToSqr(this) <= 64.0D * 64.0D) sp.sendSystemMessage(msg);
        }
    }

    @Override
    public void die(DamageSource source) {
        if (this.level() instanceof ServerLevel sl) {
            broadcast(sl, Component.translatable("tenseicraft.boss.giant_teddy.defeated").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
            sl.sendParticles(ParticleTypes.CHERRY_LEAVES, this.getX(), this.getY() + 1.5D, this.getZ(), 80, 1.4D, 1.2D, 1.4D, 0.06D);
            sl.sendParticles(ParticleTypes.HEART, this.getX(), this.getY() + 2.0D, this.getZ(), 20, 1.0D, 1.0D, 1.0D, 0.05D);
            PatronArenaManager.onTrialBossDefeated(sl, challengerUuid, PatronArenaManager.Patron.TOMPER);
        }
        super.die(source);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (challengerUuid != null) tag.putUUID("ChallengerUuid", challengerUuid);
        if (home != null) tag.put("Home", NbtUtils.writeBlockPos(home));
        tag.putBoolean("Phase2", phase2);
        tag.putDouble("BaseDamage", baseDamage);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("ChallengerUuid")) this.challengerUuid = tag.getUUID("ChallengerUuid");
        NbtUtils.readBlockPos(tag, "Home").ifPresent(p -> this.home = p);
        this.phase2 = tag.getBoolean("Phase2");
        if (tag.contains("BaseDamage")) this.baseDamage = tag.getDouble("BaseDamage");
        if (this.hasCustomName()) this.bossEvent.setName(this.getCustomName());
    }

    @Override
    public ThreatLevel getThreatRank() {
        return getTeddyThreatLevel();
    }

    /** Hitbox grande: el modelo del osito escalado. */
    public static final float SCALE = 3.2F;
}
