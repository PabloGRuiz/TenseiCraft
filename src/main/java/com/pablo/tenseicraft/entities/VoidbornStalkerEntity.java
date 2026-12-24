package com.pablo.tenseicraft.entities;

import com.pablo.tenseicraft.data.ThreatRanked;

import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.events.VoidbornStalkerHorrorEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Voidborn Stalker (Acechador del Vacío):
 * - Voidborn encorvado que aparece de noche en el mundo humano (especialmente en biomas boscosos).
 * - Inicia en Rango C (más débil que los Voidborns mayores), pero se alimenta del miedo y de sus víctimas:
 *   cuantas más entidades mata (incluyendo neutrales), más fuerte se vuelve y sube de rango (C -> B -> A -> S).
 * - Puede aparecer en modo Acecho/Susto (teletransportarse frente al jugador gritando con tonos graves de Ghast/Dragona
 *   y desvanecerse en partículas) o en modo Cazador, además de imitar sonidos terroríficos (explosión/mecha de Creeper,
 *   gruñidos graves de Dragona, etc.).
 */
public class VoidbornStalkerEntity extends Monster implements ThreatRanked {

    private static final EntityDataAccessor<Integer> DATA_SCREAM_TICKS =
            SynchedEntityData.defineId(VoidbornStalkerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_LURKING =
            SynchedEntityData.defineId(VoidbornStalkerEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_KILL_COUNT =
            SynchedEntityData.defineId(VoidbornStalkerEntity.class, EntityDataSerializers.INT);

    private boolean scareOnlyMode = false;
    private boolean hasJumpscared = false;
    private int vanishCountdownTicks = -1;
    private int soundPrankCooldown = 220;
    private int teleportAmbushCooldown = 160;
    private int chaseGrowlCooldown = 180;

    public VoidbornStalkerEntity(EntityType<? extends Monster> entityType, Level level) {
        super(entityType, level);
        this.xpReward = 45;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_SCREAM_TICKS, 0);
        builder.define(DATA_LURKING, true);
        builder.define(DATA_KILL_COUNT, 0);
    }

    public int getScreamTicks() {
        return this.entityData.get(DATA_SCREAM_TICKS);
    }

    public void setScreamTicks(int ticks) {
        this.entityData.set(DATA_SCREAM_TICKS, ticks);
    }

    public boolean isLurking() {
        return this.entityData.get(DATA_LURKING);
    }

    public void setLurking(boolean lurking) {
        this.entityData.set(DATA_LURKING, lurking);
    }

    public int getKillCount() {
        return this.entityData.get(DATA_KILL_COUNT);
    }

    public void setKillCount(int kills) {
        this.entityData.set(DATA_KILL_COUNT, Math.max(0, kills));
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 52.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.28D)
                .add(Attributes.ATTACK_DAMAGE, 7.0D)
                .add(Attributes.ARMOR, 3.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.20D)
                .add(Attributes.FOLLOW_RANGE, 32.0D)
                .add(Attributes.STEP_HEIGHT, 1.0D)
                .add(Attributes.SCALE, 1.0D);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.25D, false) {
            @Override
            public boolean canUse() {
                return !VoidbornStalkerEntity.this.scareOnlyMode && !VoidbornStalkerEntity.this.isLurking() && super.canUse();
            }
        });
        this.goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, 0.85D) {
            @Override
            public boolean canUse() {
                return !VoidbornStalkerEntity.this.isLurking() && super.canUse();
            }
        });
        this.goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 24.0F));
        this.goalSelector.addGoal(5, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(
                this,
                VoidbornStalkerEntity.class,
                VoidbornLeechEntity.class,
                VoidbornEntity.class,
                HornlessVoidbornEntity.class,
                HornedVoidbornEntity.class,
                ColossalVoidbornEntity.class,
                VoidbornExecutorEntity.class
        ));

        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(
                this,
                Player.class,
                true,
                target -> !this.scareOnlyMode && !this.isLurking()
        ));

        // Al igual que la pulga, ataca a todas las entidades cercanas (incluyendo neutrales) cuando caza
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(
                this,
                LivingEntity.class,
                10,
                true,
                false,
                target -> !this.scareOnlyMode && !this.isLurking() && isValidPrey(target)
        ));
    }

    private static boolean isValidPrey(@Nullable LivingEntity target) {
        if (target == null || !target.isAlive() || target.isInvulnerable()) return false;
        if (target instanceof ArmorStand) return false;
        if (target instanceof VoidbornStalkerEntity || VoidbornLeechEntity.isSameVoidFaction(target)) return false;
        if (target instanceof GuildMasterNpcEntity
                || target instanceof ElderWizardNpcEntity
                || target instanceof AliceNpcEntity
                || target instanceof MeguNpcEntity
                || target instanceof WindMasterNpcEntity
                || target instanceof ReimuNpcEntity) {
            return false;
        }
        return true;
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType spawnType, @Nullable SpawnGroupData spawnGroupData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, spawnType, spawnGroupData);
        // 38% de probabilidad de aparecer en modo "solo susto" al generarse naturalmente
        if (spawnType == MobSpawnType.NATURAL || spawnType == MobSpawnType.EVENT) {
            this.scareOnlyMode = this.random.nextFloat() < 0.38F;
            this.setLurking(true);
        } else {
            this.scareOnlyMode = false;
            this.setLurking(false);
        }
        applyRankStatsAndTitle(false);
        if (level instanceof ServerLevel sl) {
            spawnApparitionParticles(sl, this.position());
        }
        return data;
    }

    public ThreatLevel getCurrentThreatLevel() {
        int kills = getKillCount();
        if (kills >= 10) return ThreatLevel.HAZARD;
        if (kills >= 6) return ThreatLevel.A;
        if (kills >= 3) return ThreatLevel.B;
        return ThreatLevel.C;
    }

    public void applyRankStatsAndTitle(boolean announceRankUp) {
        ThreatLevel threat = getCurrentThreatLevel();
        int kills = getKillCount();
        this.setData(ModAttachments.MOB_RANK, threat.getRankIndex());

        double maxHp;
        double dmg;
        double armor;
        double scale;
        switch (threat) {
            case HAZARD -> { maxHp = 190.0D; dmg = 20.0D; armor = 10.0D; scale = 1.22D; this.xpReward = 220; }
            case A -> { maxHp = 130.0D; dmg = 15.0D; armor = 7.0D; scale = 1.14D; this.xpReward = 130; }
            case B -> { maxHp = 85.0D; dmg = 10.5D; armor = 5.0D; scale = 1.07D; this.xpReward = 80; }
            default -> { maxHp = 52.0D + kills * 6.0D; dmg = 7.0D + kills * 0.8D; armor = 3.0D; scale = 1.0D; this.xpReward = 45; }
        }

        AttributeInstance hpAttr = this.getAttribute(Attributes.MAX_HEALTH);
        if (hpAttr != null) {
            double prevMax = hpAttr.getBaseValue();
            hpAttr.setBaseValue(maxHp);
            if (maxHp > prevMax) {
                this.heal((float) (maxHp - prevMax));
            }
        }
        AttributeInstance dmgAttr = this.getAttribute(Attributes.ATTACK_DAMAGE);
        if (dmgAttr != null) dmgAttr.setBaseValue(dmg);
        AttributeInstance armorAttr = this.getAttribute(Attributes.ARMOR);
        if (armorAttr != null) armorAttr.setBaseValue(armor);
        AttributeInstance scaleAttr = this.getAttribute(Attributes.SCALE);
        if (scaleAttr != null) scaleAttr.setBaseValue(scale);

        MutableComponent name = Component.empty()
                .append(threat.getBadge())
                .append(" §5Voidborn Stalker");
        this.setCustomName(name);
        this.setCustomNameVisible(true);

        if (announceRankUp && this.level() instanceof ServerLevel sl) {
            sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 1.4F, 0.42F);
            sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 1.5, this.getZ(), 35, 0.6, 1.0, 0.6, 0.08);
            sl.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 1.2, this.getZ(), 25, 0.6, 0.9, 0.6, 0.05);
        }
    }

    @Override
    public boolean killedEntity(ServerLevel level, LivingEntity victim) {
        boolean result = super.killedEntity(level, victim);
        ThreatLevel before = getCurrentThreatLevel();
        setKillCount(getKillCount() + 1);
        ThreatLevel after = getCurrentThreatLevel();

        this.heal(8.0F);
        setScreamTicks(20);
        level.sendParticles(ParticleTypes.SOUL, this.getX(), this.getY() + 1.6, this.getZ(), 14, 0.5, 0.6, 0.5, 0.06);

        applyRankStatsAndTitle(after != before);
        return result;
    }

    /**
     * Stalker de una Invasión del Vacío: nunca entra en modo "solo susto" ni se queda acechando;
     * caza desde el primer momento. Si se desvaneciera, la invasión quedaría sin poder despejarse.
     */
    public void makeInvasionHunter() {
        this.scareOnlyMode = false;
        this.vanishCountdownTicks = -1;
        this.setLurking(false);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        // Si lo golpean mientras acecha o en modo susto, despierta agresivo
        if (this.isLurking()) {
            this.setLurking(false);
        }
        if (this.scareOnlyMode && source.getEntity() instanceof LivingEntity) {
            this.scareOnlyMode = false;
            this.vanishCountdownTicks = -1;
        }
        return super.hurt(source, amount);
    }

    @Override
    public void customServerAiStep() {
        super.customServerAiStep();
        if (!this.isAlive() || !(this.level() instanceof ServerLevel sl)) return;

        int scream = getScreamTicks();
        if (scream > 0) setScreamTicks(scream - 1);

        // Si está programado para desvanecerse tras asustar
        if (this.vanishCountdownTicks > 0) {
            this.vanishCountdownTicks--;
            this.getNavigation().stop();
            Player near = sl.getNearestPlayer(this, 16.0D);
            if (near != null) {
                this.getLookControl().setLookAt(near, 40.0F, 40.0F);
            }
            if (this.vanishCountdownTicks == 0) {
                if (com.pablo.tenseicraft.mobs.VoidInvasionManager.isTrackedInvader(this)) {
                    // Un invasor no puede esfumarse: vuelve a la caza en lugar de desaparecer
                    makeInvasionHunter();
                    if (near != null) this.setTarget(near);
                    return;
                }
                spawnApparitionParticles(sl, this.position());
                sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                        SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.0F, 0.45F);
                this.discard();
                return;
            }
            return;
        }

        // Partículas oscuras constantes (como si emergiera del vacío)
        if (this.tickCount % 5 == 0) {
            sl.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 1.4, this.getZ(), 2, 0.35, 0.8, 0.35, 0.01);
            sl.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 1.2, this.getZ(), 2, 0.4, 0.9, 0.4, 0.08);
        }

        Player nearestPlayer = sl.getNearestPlayer(this, 28.0D);
        if (nearestPlayer != null && !nearestPlayer.isSpectator()) {
            double distSq = this.distanceToSqr(nearestPlayer);

            // 1. Estado de ACECHO: quieto entre partículas observando hasta que te acercás o lo mirás
            if (this.isLurking()) {
                this.getNavigation().stop();
                this.getLookControl().setLookAt(nearestPlayer, 30.0F, 30.0F);

                boolean playerLooking = isPlayerLookingAtMe(nearestPlayer);
                if (distSq <= 100.0D || (distSq <= 324.0D && playerLooking)) {
                    triggerJumpscareAmbush(sl, nearestPlayer);
                } else if (this.soundPrankCooldown > 0) {
                    this.soundPrankCooldown--;
                } else if (distSq <= 484.0D && nearestPlayer instanceof ServerPlayer sp) {
                    // Cuando está oculto/lejos sin aparecer aún: sonido de Creeper para volverte loco
                    this.soundPrankCooldown = 280 + this.random.nextInt(180); // cada 14–23s
                    playCreeperScareSound(sl, sp);
                }
            }

            // 2. Teletransporte repentino en frente del jugador si está persiguiéndolo desde lejos
            if (!this.isLurking() && !this.scareOnlyMode) {
                if (this.teleportAmbushCooldown > 0) {
                    this.teleportAmbushCooldown--;
                } else if (distSq > 81.0D && distSq < 484.0D && this.getTarget() == nearestPlayer) {
                    this.teleportAmbushCooldown = 220 + this.random.nextInt(140);
                    triggerJumpscareAmbush(sl, nearestPlayer);
                }
            }
        }
    }

    /**
     * Se teletransporta súbitamente frente al jugador entre humo negro y abre sus fauces:
     * - Si viene solo a asustar: grito terrorífico grave de Ghast y desaparece.
     * - Si viene a atacar: rugido grave de Dragona y comienza la caza.
     */
    public void triggerJumpscareAmbush(ServerLevel sl, Player player) {
        Vec3 look = player.getLookAngle();
        Vec3 flatLook = new Vec3(look.x, 0.0D, look.z);
        if (flatLook.lengthSqr() < 1.0E-4) flatLook = new Vec3(1.0D, 0.0D, 0.0D);
        flatLook = flatLook.normalize();

        double targetX = player.getX() + flatLook.x * 3.4D;
        double targetZ = player.getZ() + flatLook.z * 3.4D;
        double targetY = player.getY();

        // Buscar suelo seguro cerca de la posición frente al jugador
        BlockPos checkPos = BlockPos.containing(targetX, targetY, targetZ);
        for (int dy = 2; dy >= -3; dy--) {
            BlockPos p = checkPos.offset(0, dy, 0);
            if (!sl.getBlockState(p.below()).isAir() && sl.getBlockState(p).isAir() && sl.getBlockState(p.above()).isAir()) {
                targetY = p.getY();
                break;
            }
        }

        spawnApparitionParticles(sl, this.position());
        this.teleportTo(targetX, targetY, targetZ);
        this.setYRot((float) (Math.atan2(player.getZ() - targetZ, player.getX() - targetX) * (180.0 / Math.PI)) - 90.0F);
        this.setYHeadRot(this.getYRot());
        spawnApparitionParticles(sl, this.position());

        this.setLurking(false);
        this.hasJumpscared = true;
        this.setScreamTicks(34);

        // Sonido claro según intención (sin mezclar todo a la vez):
        if (this.scareOnlyMode) {
            // Aparece solo para asustar -> Grito grave y terrorífico estilo Ghast
            sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.GHAST_SCREAM, SoundSource.HOSTILE, 1.35F, 0.46F);
        } else {
            // Aparece para atacar -> Rugido grave y aterrador de Dragona
            sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 1.35F, 0.43F);
            this.chaseGrowlCooldown = 180;
        }

        // Breve oscuridad de susto y registro del susto en el jugador
        player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0, false, false, false));
        if (player instanceof ServerPlayer sp) {
            VoidbornStalkerHorrorEvents.onPlayerScared(sp);
        }

        // Si era solo para asustar, quedarse mirándolo un instante gritando y desaparecer en humo
        if (this.scareOnlyMode) {
            this.vanishCountdownTicks = 32; // ~1.6 segundos de susto y desaparece
            this.setTarget(null);
        } else {
            this.setTarget(player);
        }
    }

    /**
     * Cuando no aparece frente al jugador pero quiere asustarlo: sonido de mecha de Creeper a punto de explotar.
     */
    private void playCreeperScareSound(ServerLevel sl, ServerPlayer sp) {
        Vec3 back = sp.getLookAngle().scale(-2.2D);
        double sx = sp.getX() + back.x;
        double sy = sp.getY() + 1.0D;
        double sz = sp.getZ() + back.z;

        // Solo el siseo de Creeper a punto de explotar justo detrás del jugador
        sl.playSound(null, sx, sy, sz, SoundEvents.CREEPER_PRIMED, SoundSource.HOSTILE, 1.0F, 0.92F);
        VoidbornStalkerHorrorEvents.onPlayerScared(sp);
    }

    private boolean isPlayerLookingAtMe(Player player) {
        Vec3 look = player.getViewVector(1.0F).normalize();
        Vec3 toMe = new Vec3(this.getX() - player.getX(),
                (this.getEyeY() - player.getEyeY()),
                this.getZ() - player.getZ()).normalize();
        return look.dot(toMe) > 0.88D && player.hasLineOfSight(this);
    }

    public static void spawnApparitionParticles(ServerLevel sl, Vec3 pos) {
        sl.sendParticles(ParticleTypes.LARGE_SMOKE, pos.x, pos.y + 1.4, pos.z, 32, 0.55, 1.1, 0.55, 0.04);
        sl.sendParticles(ParticleTypes.PORTAL, pos.x, pos.y + 1.3, pos.z, 40, 0.55, 1.2, 0.55, 0.25);
        sl.sendParticles(ParticleTypes.SQUID_INK, pos.x, pos.y + 1.5, pos.z, 18, 0.45, 0.9, 0.45, 0.05);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("StalkerKillCount", getKillCount());
        tag.putBoolean("ScareOnlyMode", this.scareOnlyMode);
        tag.putBoolean("HasJumpscared", this.hasJumpscared);
        tag.putBoolean("IsLurking", isLurking());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("StalkerKillCount")) setKillCount(tag.getInt("StalkerKillCount"));
        this.scareOnlyMode = tag.getBoolean("ScareOnlyMode");
        this.hasJumpscared = tag.getBoolean("HasJumpscared");
        setLurking(tag.getBoolean("IsLurking"));
        applyRankStatsAndTitle(false);
    }

    @Override
    public void die(DamageSource cause) {
        super.die(cause);
        if (this.level() instanceof ServerLevel sl) {
            // Al morir: un único grito desgarrador y se esfuma en humo negro
            sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.GHAST_DEATH, SoundSource.HOSTILE, 1.25F, 0.42F);
            spawnApparitionParticles(sl, this.position());
        }
    }

    @Override
    protected void tickDeath() {
        // En lugar de caer de costado como un mob común, desaparece al instante en partículas oscuras
        this.deathTime++;
        if (this.deathTime >= 3 && !this.level().isClientSide() && !this.isRemoved()) {
            if (this.level() instanceof ServerLevel sl) {
                spawnApparitionParticles(sl, this.position());
            }
            this.remove(Entity.RemovalReason.KILLED);
        }
    }

    @Nullable
    @Override
    protected SoundEvent getAmbientSound() {
        // Silencioso por defecto para que sus sonidos dirigidos (Creeper/Grito/Dragona) impacten más
        return null;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.GHAST_HURT;
    }

    @Nullable
    @Override
    protected SoundEvent getDeathSound() {
        // Sin sonido de muerte vanilla (se reproduce únicamente el grito desgarrador en die())
        return null;
    }

    @Override
    public float getVoicePitch() {
        return 0.48F + (this.random.nextFloat() - 0.5F) * 0.12F;
    }

    /** Rango de Amenaza declarado: el mismo que muestra su nombre (ver ThreatRanked). */
    @Override
    public ThreatLevel getThreatRank() {
        return getCurrentThreatLevel();
    }
}
