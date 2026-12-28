package com.pablo.tenseicraft.entities;

import com.pablo.tenseicraft.data.ThreatRanked;

import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.world.city.CapitalCityManager;
import com.pablo.tenseicraft.world.dimension.ModDimensions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attribute;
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
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Voidborn Leech (Sanguijuela del Vacío):
 * - Criatura más común del Abismo y único Voidborn capaz de filtrarse al Overworld.
 * - Aparece en enjambres peligrosos de Rango C o Rango B (~65% Rango C / ~35% Rango B).
 * - Comportamiento de enjambre estilo Silverfish: alerta a toda la manada y ataca
 *   agresivamente tanto a jugadores como a cualquier otra criatura cercana (aldeanos, golems, etc.).
 * - Capacidad aleatoria de sobrecargarse y explotar como un Creeper con bajo daño a entidades
 *   pero destruyendo bloques/estructuras para abrir paso al resto del enjambre.
 */
public class VoidbornLeechEntity extends Monster implements ThreatRanked {

    public static final int BREACH_FUSE_TICKS = 30;

    private static final EntityDataAccessor<Integer> DATA_BITE_TICKS =
            SynchedEntityData.defineId(VoidbornLeechEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_IS_RANK_B =
            SynchedEntityData.defineId(VoidbornLeechEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_SWELL_TICKS =
            SynchedEntityData.defineId(VoidbornLeechEntity.class, EntityDataSerializers.INT);

    private int prevSwellTicks = 0;
    private int breachCheckCooldown = 20;
    private int stalledAgainstTargetTicks = 0;

    public VoidbornLeechEntity(EntityType<? extends Monster> entityType, Level level) {
        super(entityType, level);
        this.xpReward = 35;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_BITE_TICKS, 0);
        builder.define(DATA_IS_RANK_B, false);
        builder.define(DATA_SWELL_TICKS, 0);
    }

    public int getBiteTicks() {
        return this.entityData.get(DATA_BITE_TICKS);
    }

    public void setBiteTicks(int ticks) {
        this.entityData.set(DATA_BITE_TICKS, ticks);
    }

    public boolean isRankB() {
        return this.entityData.get(DATA_IS_RANK_B);
    }

    public void setRankB(boolean rankB) {
        this.entityData.set(DATA_IS_RANK_B, rankB);
    }

    public int getSwellTicks() {
        return this.entityData.get(DATA_SWELL_TICKS);
    }

    public void setSwellTicks(int ticks) {
        this.entityData.set(DATA_SWELL_TICKS, ticks);
    }

    public float getSwelling(float partialTick) {
        return Mth.lerp(partialTick, (float) this.prevSwellTicks, (float) getSwellTicks()) / (float) BREACH_FUSE_TICKS;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 60.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.29D)
                .add(Attributes.ATTACK_DAMAGE, 9.5D)
                .add(Attributes.ARMOR, 4.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.15D)
                .add(Attributes.FOLLOW_RANGE, 24.0D)
                .add(Attributes.STEP_HEIGHT, 1.0D)
                .add(Attributes.SCALE, 1.0D);
    }

    public static boolean checkLeechSpawnRules(
            EntityType<? extends Monster> type,
            ServerLevelAccessor level,
            MobSpawnType spawnType,
            BlockPos pos,
            RandomSource random
    ) {
        if (level.getDifficulty() == Difficulty.PEACEFUL) {
            return false;
        }
        if (ModDimensions.isAbyssRift(level.getLevel())) {
            return checkAnyLightMonsterSpawnRules(type, level, spawnType, pos, random);
        }
        // Nunca aparecer dentro de la Capital Real inicial para no destruir los NPCs del hub principal
        if (CapitalCityManager.isInsideInitialCapital(pos)) {
            return false;
        }
        return checkMonsterSpawnRules(type, level, spawnType, pos, random);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.22D, false));
        this.goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, 0.95D));
        this.goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(5, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(
                this,
                VoidbornLeechEntity.class,
                VoidbornEntity.class,
                HornlessVoidbornEntity.class,
                HornedVoidbornEntity.class,
                ColossalVoidbornEntity.class,
                VoidbornExecutorEntity.class
        ).setAlertOthers(VoidbornLeechEntity.class));

        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(
                this,
                Player.class,
                true
        ));

        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(
                this,
                LivingEntity.class,
                8,
                true,
                false,
                VoidbornLeechEntity::isValidSwarmPrey
        ));
    }

    private static boolean isValidSwarmPrey(@Nullable LivingEntity target) {
        if (target == null || !target.isAlive() || target.isInvulnerable()) {
            return false;
        }
        if (target instanceof ArmorStand) {
            return false;
        }
        if (isSameVoidFaction(target)) {
            return false;
        }
        // Proteger únicamente NPCs únicos nombrados de historia si existieran cerca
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

    public static boolean isSameVoidFaction(@Nullable Entity entity) {
        return entity instanceof VoidbornLeechEntity
                || entity instanceof VoidbornStalkerEntity
                || entity instanceof VoidbornEntity
                || entity instanceof HornlessVoidbornEntity
                || entity instanceof HornedVoidbornEntity
                || entity instanceof ColossalVoidbornEntity
                || entity instanceof VoidbornExecutorEntity
                || entity instanceof CultistBossEntity;
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType spawnType, @Nullable SpawnGroupData spawnGroupData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, spawnType, spawnGroupData);

        // ~35% nacen como Rango B (variante alfa más grande y letal), ~65% como Rango C
        if (this.random.nextFloat() < 0.35F) {
            applyRankBTraits();
        } else {
            applyRankCTraits();
        }

        this.setHealth(this.getMaxHealth());
        updateNameAndThreatTitle();
        return data;
    }

    public void applyRankCTraits() {
        setRankB(false);
        setAttrBase(Attributes.MAX_HEALTH, 56.0D + this.random.nextDouble() * 14.0D);   // 56 - 70 HP
        setAttrBase(Attributes.ATTACK_DAMAGE, 9.0D + this.random.nextDouble() * 2.0D); // 9 - 11 daño
        setAttrBase(Attributes.MOVEMENT_SPEED, 0.29D + this.random.nextDouble() * 0.02D);
        setAttrBase(Attributes.ARMOR, 4.0D);
        setAttrBase(Attributes.KNOCKBACK_RESISTANCE, 0.15D);
        setAttrBase(Attributes.SCALE, 1.0D);
        this.xpReward = 35;
    }

    public void applyRankBTraits() {
        setRankB(true);
        setAttrBase(Attributes.MAX_HEALTH, 86.0D + this.random.nextDouble() * 16.0D);   // 86 - 102 HP
        setAttrBase(Attributes.ATTACK_DAMAGE, 12.5D + this.random.nextDouble() * 2.5D); // 12.5 - 15 daño
        setAttrBase(Attributes.MOVEMENT_SPEED, 0.31D + this.random.nextDouble() * 0.02D);
        setAttrBase(Attributes.ARMOR, 6.0D);
        setAttrBase(Attributes.KNOCKBACK_RESISTANCE, 0.28D);
        setAttrBase(Attributes.SCALE, 1.14D);
        this.xpReward = 55;
    }

    private void setAttrBase(Holder<Attribute> attr, double value) {
        AttributeInstance inst = this.getAttribute(attr);
        if (inst != null) {
            inst.setBaseValue(value);
        }
    }

    public void updateNameAndThreatTitle() {
        ThreatLevel threat = isRankB() ? ThreatLevel.B : ThreatLevel.C;
        this.setData(ModAttachments.MOB_RANK, threat.getRankIndex());

        MutableComponent name = Component.translatable("tenseicraft.entity.voidborn_leech.name", threat.getBadge());
        this.setCustomName(name);
        this.setCustomNameVisible(true);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("IsRankB", isRankB());
        tag.putInt("SwellTicks", getSwellTicks());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("IsRankB")) {
            setRankB(tag.getBoolean("IsRankB"));
        }
        if (tag.contains("SwellTicks")) {
            setSwellTicks(tag.getInt("SwellTicks"));
        }
        updateNameAndThreatTitle();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !this.level().isClientSide() && source.getEntity() instanceof LivingEntity attacker && isValidSwarmPrey(attacker)) {
            alertSwarm(attacker, 16.0D);
        }
        return hurt;
    }

    /** Guardia anti-reentrada para evitar recursión infinita al alertar al enjambre. */
    private static boolean alertingSwarm = false;

    @Override
    public void setTarget(@Nullable LivingEntity target) {
        LivingEntity previous = this.getTarget();
        super.setTarget(target);
        if (!alertingSwarm && !this.level().isClientSide() && target != null
                && target != previous && this.getTarget() == target && isValidSwarmPrey(target)) {
            alertSwarm(target, 12.0D);
        }
    }

    /**
     * Comportamiento tipo Silverfish: al detectar amenaza o ser golpeado, despierta a las sanguijuelas cercanas.
     */
    private void alertSwarm(LivingEntity attacker, double radius) {
        if (alertingSwarm) return;
        alertingSwarm = true;
        try {
            AABB box = this.getBoundingBox().inflate(radius, 6.0D, radius);
            List<VoidbornLeechEntity> nearby = this.level().getEntitiesOfClass(VoidbornLeechEntity.class, box);
            for (VoidbornLeechEntity ally : nearby) {
                if (ally != this && ally.isAlive() && ally.getTarget() == null) {
                    ally.setTarget(attacker);
                }
            }
        } finally {
            alertingSwarm = false;
        }
    }

    @Override
    public void tick() {
        this.prevSwellTicks = getSwellTicks();
        super.tick();

        if (this.level().isClientSide()) {
            int swell = getSwellTicks();
            if (swell > 0) {
                this.level().addParticle(ParticleTypes.SMOKE,
                        this.getX() + (this.random.nextDouble() - 0.5D) * 0.6D,
                        this.getY() + 0.35D,
                        this.getZ() + (this.random.nextDouble() - 0.5D) * 0.6D,
                        0.0D, 0.04D, 0.0D);
            }
            return;
        }

        int bite = getBiteTicks();
        if (bite > 0) {
            setBiteTicks(bite - 1);
        }

        handleBreachExplosionTick();

        // Partículas sutiles del Vacío de vez en cuando
        if (this.tickCount % 20 == 0 && this.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 0.25D, this.getZ(), 1, 0.25D, 0.1D, 0.25D, 0.02D);
        }
    }

    private void handleBreachExplosionTick() {
        int swell = getSwellTicks();
        LivingEntity target = this.getTarget();

        if (swell > 0) {
            // Si el objetivo murió o huyó muy lejos al inicio de la mecha, abortar; una vez avanzado, revienta igual para abrir brecha
            if (swell < 15 && (target == null || !target.isAlive() || this.distanceToSqr(target) > 81.0D)) {
                setSwellTicks(0);
                this.breachCheckCooldown = 25;
                return;
            }

            swell++;
            setSwellTicks(swell);
            if (this.getNavigation() != null && this.distanceToSqr(target != null ? target : this) < 7.5D) {
                this.getNavigation().stop();
            }

            if (this.level() instanceof ServerLevel sl && swell % 4 == 0) {
                sl.sendParticles(ParticleTypes.WITCH, this.getX(), this.getY() + 0.35D, this.getZ(),
                        3, 0.25D, 0.2D, 0.25D, 0.03D);
            }

            if (swell >= BREACH_FUSE_TICKS) {
                detonateBreachExplosion();
            }
            return;
        }

        if (target == null || !target.isAlive() || this.tickCount < 40) {
            this.stalledAgainstTargetTicks = 0;
            return;
        }

        double distSqr = this.distanceToSqr(target);
        boolean blockedOrHidden = !this.getSensing().hasLineOfSight(target)
                || this.getDeltaMovement().horizontalDistanceSqr() < 0.0025D;
        if (distSqr <= 36.0D && blockedOrHidden) {
            this.stalledAgainstTargetTicks++;
        } else {
            this.stalledAgainstTargetTicks = 0;
        }

        if (this.breachCheckCooldown > 0) {
            this.breachCheckCooldown--;
            return;
        }

        // Revisar cada ~15 ticks si una leecha decide volarse como breacher del grupo
        this.breachCheckCooldown = 15 + this.random.nextInt(10);
        if (distSqr > 30.25D) { // > 5.5 bloques
            return;
        }

        // Evitar que todo el grupo detone simultáneamente: solo 1 breacher activo a la vez cada ~5 bloques
        List<VoidbornLeechEntity> near = this.level().getEntitiesOfClass(
                VoidbornLeechEntity.class, this.getBoundingBox().inflate(5.5D));
        for (VoidbornLeechEntity ally : near) {
            if (ally != this && ally.getSwellTicks() > 0) {
                return;
            }
        }

        // Más probable si está bloqueada tras una puerta/muro (rompe estructuras), o probabilidad aleatoria en combate cercano
        float chance;
        if (this.stalledAgainstTargetTicks >= 16) {
            chance = 0.40F;
        } else if (distSqr <= 10.24D) { // <= 3.2 bloques
            chance = 0.14F;
        } else {
            return;
        }

        if (this.random.nextFloat() < chance) {
            startBreachFuse();
        }
    }

    private void startBreachFuse() {
        setSwellTicks(1);
        if (this.level() instanceof ServerLevel sl) {
            sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.CREEPER_PRIMED, SoundSource.HOSTILE, 0.9F, 0.72F);
        }
    }

    private void detonateBreachExplosion() {
        if (!(this.level() instanceof ServerLevel sl) || this.isRemoved()) {
            return;
        }

        boolean insideCapital = CapitalCityManager.isInsideInitialCapital(this.blockPosition());
        Level.ExplosionInteraction interaction = insideCapital
                ? Level.ExplosionInteraction.NONE
                : Level.ExplosionInteraction.MOB;

        ExplosionDamageCalculator breachCalculator = new ExplosionDamageCalculator() {
            @Override
            public boolean shouldDamageEntity(Explosion explosion, Entity entity) {
                return !isSameVoidFaction(entity);
            }

            @Override
            public float getEntityDamageAmount(Explosion explosion, Entity entity) {
                // Explosión rompe-estructuras: daño bajo a entidades (~2 - 5.5 HP) para abrir brecha al enjambre
                float base = super.getEntityDamageAmount(explosion, entity);
                return Mth.clamp(base * 0.22F, 1.5F, 5.5F);
            }
        };

        sl.explode(
                this,
                this.damageSources().explosion(this, this),
                breachCalculator,
                this.getX(),
                this.getY() + 0.35D,
                this.getZ(),
                3.0F,
                false,
                interaction
        );

        sl.sendParticles(ParticleTypes.EXPLOSION, this.getX(), this.getY() + 0.4D, this.getZ(), 2, 0.3D, 0.2D, 0.3D, 0.0D);
        sl.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 0.4D, this.getZ(), 24, 0.8D, 0.5D, 0.8D, 0.18D);
        this.discard();
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean hit = super.doHurtTarget(target);
        if (hit) {
            setBiteTicks(10);
            this.heal(2.0F);
            if (this.level() instanceof ServerLevel sl) {
                sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                        SoundEvents.SILVERFISH_HURT, SoundSource.HOSTILE, 0.75F, 0.75F);
                sl.sendParticles(ParticleTypes.WITCH, target.getX(), target.getY() + 0.5, target.getZ(), 4, 0.2, 0.2, 0.2, 0.03);
            }
        }
        return hit;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.SILVERFISH_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.SILVERFISH_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.SILVERFISH_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return 0.65F + (this.random.nextFloat() - 0.5F) * 0.15F;
    }

    /** Rango de Amenaza declarado: el mismo que muestra su nombre (ver ThreatRanked). */
    @Override
    public ThreatLevel getThreatRank() {
        return isRankB() ? ThreatLevel.B : ThreatLevel.C;
    }
}
