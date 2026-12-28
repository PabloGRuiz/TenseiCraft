package com.pablo.tenseicraft.entities;

import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.StatType;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.data.ThreatRanked;
import com.pablo.tenseicraft.party.PartyManager;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.EnumSet;
import java.util.Optional;
import java.util.UUID;

/**
 * Invocación Sombría (Elemento Extra: Sombra). Una sola entidad con cuatro formas ({@link SummonKind}):
 * el renderizador elige el modelo con {@link #getSummonKind()} y el submenú de mascotas de la Party muestra el
 * tiempo con {@link #getRemainingTicks()} / {@link #getMaxDurationTicks()}.
 * <p>
 * Es aliada de su dueño y de su Party ({@link PartyManager#isAllied}): ni recibe ni hace daño a aliados.
 * Se disuelve al agotar su tiempo, si su dueño muere o se desconecta, o si se aleja a otra dimensión.
 */
public class ShadowSummonEntity extends PathfinderMob implements ThreatRanked {

    public enum SummonKind {
        /** Lobo Sombrío: rápido, cuerpo a cuerpo. */
        WOLF(0.7F, 0.85F, 0.80D, 0.80D, 0.38D),
        /** Sanguijuela Sombría: pequeña, frágil; roba vida para su dueño. */
        LEECH(0.75F, 0.45F, 0.45D, 0.50D, 0.33D),
        /** Centinela Sombrío: arquero de sombra que dispara virotes a distancia. */
        SENTINEL(0.6F, 1.9F, 0.85D, 0.75D, 0.27D),
        /** Sapo Abismal: tanque que provoca a los enemigos y aplasta en área. */
        TOAD(1.4F, 1.25F, 1.90D, 0.95D, 0.26D);

        private final float width;
        private final float height;
        final double hpMult;
        final double dmgMult;
        final double speed;

        SummonKind(float width, float height, double hpMult, double dmgMult, double speed) {
            this.width = width;
            this.height = height;
            this.hpMult = hpMult;
            this.dmgMult = dmgMult;
            this.speed = speed;
        }

        public String getId() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        public String translationKey() {
            return "tenseicraft.entity.shadow_summon." + getId();
        }

        public static SummonKind byOrdinal(int ordinal) {
            SummonKind[] v = values();
            return v[Math.max(0, Math.min(v.length - 1, ordinal))];
        }
    }

    private static final EntityDataAccessor<Integer> DATA_KIND =
            SynchedEntityData.defineId(ShadowSummonEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Optional<UUID>> DATA_OWNER =
            SynchedEntityData.defineId(ShadowSummonEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Integer> DATA_REMAINING =
            SynchedEntityData.defineId(ShadowSummonEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_MAX_DURATION =
            SynchedEntityData.defineId(ShadowSummonEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_RANK =
            SynchedEntityData.defineId(ShadowSummonEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_HOSTILE =
            SynchedEntityData.defineId(ShadowSummonEntity.class, EntityDataSerializers.BOOLEAN);

    private static final DustParticleOptions SHADOW_DUST = new DustParticleOptions(new Vector3f(0.30F, 0.08F, 0.48F), 1.1F);

    private int specialCooldown = 40;

    public ShadowSummonEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.xpReward = 0;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 20.0D)
                .add(Attributes.ATTACK_DAMAGE, 4.0D)
                .add(Attributes.ARMOR, 2.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.34D)
                .add(Attributes.FOLLOW_RANGE, 32.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_KIND, SummonKind.WOLF.ordinal());
        builder.define(DATA_OWNER, Optional.empty());
        builder.define(DATA_REMAINING, 0);
        builder.define(DATA_MAX_DURATION, 1);
        builder.define(DATA_RANK, ThreatLevel.F.ordinal());
        builder.define(DATA_HOSTILE, false);
    }

    // =====================================================================
    // Contrato público (renderizador y submenú de mascotas de la Party)
    // =====================================================================

    public SummonKind getSummonKind() {
        return SummonKind.byOrdinal(this.entityData.get(DATA_KIND));
    }

    @Nullable
    public UUID getOwnerUUID() {
        return this.entityData.get(DATA_OWNER).orElse(null);
    }

    public int getRemainingTicks() {
        return this.entityData.get(DATA_REMAINING);
    }

    public int getMaxDurationTicks() {
        return Math.max(1, this.entityData.get(DATA_MAX_DURATION));
    }

    /** true si es una sombra menor de la Rana Sombría (enemiga de los jugadores), no una invocación del jugador. */
    public boolean isHostileShadow() {
        return this.entityData.get(DATA_HOSTILE);
    }

    public ThreatLevel getSummonThreatLevel() {
        ThreatLevel[] v = ThreatLevel.values();
        return v[Math.max(0, Math.min(v.length - 1, this.entityData.get(DATA_RANK)))];
    }

    // =====================================================================
    // Configuración al invocar
    // =====================================================================

    /**
     * Prepara la invocación. El rango es uno por debajo del dueño (mínimo F) y el Espíritu suma hasta +50% de
     * vida y daño; la duración la decide el hechizo.
     */
    public void configure(ServerPlayer owner, SummonKind kind, int durationTicks) {
        this.entityData.set(DATA_KIND, kind.ordinal());
        this.entityData.set(DATA_OWNER, Optional.of(owner.getUUID()));
        this.entityData.set(DATA_MAX_DURATION, Math.max(20, durationTicks));
        this.entityData.set(DATA_REMAINING, Math.max(20, durationTicks));
        refreshDimensions();

        PlayerRpgData data = owner.getData(ModAttachments.PLAYER_RPG_DATA);
        int rankIdx = data != null ? data.getRank().getIndex() : 0;
        ThreatLevel rank = ThreatLevel.values()[Math.max(0, Math.min(ThreatLevel.A.ordinal(), rankIdx - 1))];
        this.entityData.set(DATA_RANK, rank.ordinal());
        double power = 1.0D + ownerSpiritBonus(owner, data);

        setBase(Attributes.MAX_HEALTH, Math.max(8.0D, rank.getTargetHp() * kind.hpMult * power));
        setBase(Attributes.ATTACK_DAMAGE, Math.max(2.0D, rank.getTargetDamage() * kind.dmgMult * power));
        setBase(Attributes.ARMOR, Math.max(1.0D, rank.getTargetArmor() * (kind == SummonKind.TOAD ? 1.3D : 0.7D)));
        setBase(Attributes.ARMOR_TOUGHNESS, Math.max(0.0D, rank.getTargetToughness() * 0.6D));
        setBase(Attributes.MOVEMENT_SPEED, kind.speed);
        setBase(Attributes.KNOCKBACK_RESISTANCE, kind == SummonKind.TOAD ? 0.8D : 0.2D);
        this.setHealth(this.getMaxHealth());

        this.setCustomName(Component.translatable(kind.translationKey()).append(" ").append(rank.getShortBadge()));
        this.setCustomNameVisible(false);
    }

    /** Sombra menor enemiga: pertenece a un jefe (la Rana Sombría) y ataca a los jugadores. */
    public void configureHostile(LivingEntity master, SummonKind kind, int durationTicks, ThreatLevel rank) {
        this.entityData.set(DATA_HOSTILE, true);
        this.entityData.set(DATA_KIND, kind.ordinal());
        this.entityData.set(DATA_OWNER, Optional.of(master.getUUID()));
        this.entityData.set(DATA_MAX_DURATION, Math.max(20, durationTicks));
        this.entityData.set(DATA_REMAINING, Math.max(20, durationTicks));
        this.entityData.set(DATA_RANK, rank.ordinal());
        refreshDimensions();
        setBase(Attributes.MAX_HEALTH, Math.max(8.0D, rank.getTargetHp() * kind.hpMult * 0.6D));
        setBase(Attributes.ATTACK_DAMAGE, Math.max(2.0D, rank.getTargetDamage() * kind.dmgMult * 0.6D));
        setBase(Attributes.ARMOR, Math.max(1.0D, rank.getTargetArmor() * 0.5D));
        setBase(Attributes.MOVEMENT_SPEED, kind.speed);
        this.setHealth(this.getMaxHealth());
        this.setCustomName(Component.translatable("tenseicraft.entity.shadow_summon.hostile",
                Component.translatable(kind.translationKey())).append(" ").append(rank.getShortBadge()));
        this.setCustomNameVisible(false);
    }

    /** Hasta +50% según el Espíritu total del dueño (1% por punto). */
    private static double ownerSpiritBonus(ServerPlayer owner, @Nullable PlayerRpgData data) {
        if (data == null) return 0.0D;
        int spirit = data.getTotalStatPoints(owner, StatType.SPIRIT);
        return Math.min(0.5D, Math.max(0, spirit) * 0.01D);
    }

    private void setBase(net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attr, double value) {
        AttributeInstance inst = this.getAttribute(attr);
        if (inst != null) inst.setBaseValue(value);
    }

    @Override
    public EntityDimensions getDefaultDimensions(Pose pose) {
        SummonKind kind = getSummonKind();
        return EntityDimensions.scalable(kind.width, kind.height);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_KIND.equals(key)) refreshDimensions();
    }

    // =====================================================================
    // Alianzas
    // =====================================================================

    @Nullable
    public ServerPlayer getOwnerPlayer() {
        UUID id = getOwnerUUID();
        if (id == null || isHostileShadow() || !(this.level() instanceof ServerLevel sl)) return null;
        return sl.getServer().getPlayerList().getPlayer(id);
    }

    /** Dueño vivo: el jugador que invocó o, en las sombras menores, el jefe que las llamó. */
    @Nullable
    public LivingEntity getOwnerEntity() {
        if (!isHostileShadow()) return getOwnerPlayer();
        UUID id = getOwnerUUID();
        if (id == null || !(this.level() instanceof ServerLevel sl)) return null;
        return sl.getEntity(id) instanceof LivingEntity le ? le : null;
    }

    public boolean isAlliedWith(@Nullable Entity other) {
        if (other == null) return false;
        if (other == this) return true;
        UUID owner = getOwnerUUID();
        if (owner == null) return false;
        if (owner.equals(other.getUUID())) return true;
        if (other instanceof ShadowSummonEntity s && owner.equals(s.getOwnerUUID())) return true;
        if (isHostileShadow()) return false;
        return PartyManager.isAllied(this, other);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        Entity attacker = source.getEntity();
        if (attacker != null && isAlliedWith(attacker)) return false;
        return super.hurt(source, amount);
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        if (isAlliedWith(target)) return false;
        boolean hit = super.doHurtTarget(target);
        if (hit && this.level() instanceof ServerLevel sl && target instanceof LivingEntity victim) {
            sl.sendParticles(ParticleTypes.SQUID_INK, target.getX(), target.getY() + target.getBbHeight() * 0.5D, target.getZ(),
                    6, 0.2D, 0.3D, 0.2D, 0.03D);
            if (getSummonKind() == SummonKind.LEECH) {
                ServerPlayer owner = getOwnerPlayer();
                float drain = (float) (this.getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.25D);
                if (owner != null && owner.isAlive() && owner.distanceToSqr(this) <= 24.0D * 24.0D) owner.heal(drain);
                this.heal(drain);
                victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 0, false, true));
            } else if (getSummonKind() == SummonKind.WOLF) {
                victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40, 0, false, true));
            }
        }
        return hit;
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return !isAlliedWith(target) && super.canAttack(target);
    }

    // =====================================================================
    // IA
    // =====================================================================

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new SentinelVolleyGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.25D, true) {
            @Override
            public boolean canUse() {
                return getSummonKind() != SummonKind.SENTINEL && super.canUse();
            }
        });
        this.goalSelector.addGoal(3, new FollowOwnerGoal(this));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 10.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this) {
            @Override
            public boolean canUse() {
                LivingEntity attacker = ShadowSummonEntity.this.getLastHurtByMob();
                return attacker != null && !isAlliedWith(attacker) && super.canUse();
            }
        });
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Mob.class, 10, true, false,
                m -> !isHostileShadow() && m instanceof Enemy && m.isAlive() && !isAlliedWith(m)));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
                e -> isHostileShadow() && e instanceof Player pl && pl.isAlive() && !pl.isCreative() && !pl.isSpectator()));
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (this.level().isClientSide()) {
            if (this.tickCount % 3 == 0) {
                this.level().addParticle(SHADOW_DUST, this.getRandomX(0.5D), this.getRandomY(), this.getRandomZ(0.5D),
                        0.0D, 0.02D, 0.0D);
            }
            return;
        }

        int remaining = getRemainingTicks() - 1;
        this.entityData.set(DATA_REMAINING, Math.max(0, remaining));
        if (remaining <= 0) {
            dissolve();
            return;
        }

        if (isHostileShadow()) {
            LivingEntity master = getOwnerEntity();
            if (master == null || !master.isAlive()) dissolve();
            return;
        }

        ServerPlayer owner = getOwnerPlayer();
        if (owner == null || !owner.isAlive() || owner.level() != this.level()) {
            dissolve();
            return;
        }

        // Ayudar al dueño contra lo que ataca o lo que lo ataca
        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive() || isAlliedWith(target)) {
            LivingEntity wanted = owner.getLastHurtMob();
            if (wanted == null || !wanted.isAlive() || isAlliedWith(wanted)) wanted = owner.getLastHurtByMob();
            if (wanted != null && wanted.isAlive() && !isAlliedWith(wanted) && wanted.distanceToSqr(this) <= 24.0D * 24.0D) {
                this.setTarget(wanted);
            } else if (target != null && isAlliedWith(target)) {
                this.setTarget(null);
            }
        }

        if (this.distanceToSqr(owner) > 30.0D * 30.0D) {
            this.teleportTo(owner.getX(), owner.getY(), owner.getZ());
            this.getNavigation().stop();
        }

        if (specialCooldown > 0) specialCooldown--;
        if (getSummonKind() == SummonKind.TOAD && specialCooldown <= 0 && this.level() instanceof ServerLevel sl) {
            specialCooldown = 100;
            toadTauntAndSlam(sl, owner);
        }
    }

    /** Sapo Abismal: atrae a los enemigos que acosan a su dueño y aplasta lo que tiene pegado. */
    private void toadTauntAndSlam(ServerLevel sl, ServerPlayer owner) {
        boolean any = false;
        for (Mob m : sl.getEntitiesOfClass(Mob.class, this.getBoundingBox().inflate(10.0D),
                m -> m instanceof Enemy && m.isAlive() && !isAlliedWith(m))) {
            if (m.getTarget() == owner || m.getTarget() == null || PartyManager.isAllied(owner, m.getTarget())) {
                if (!com.pablo.tenseicraft.mobs.BossScalingHandler.isBoss(m)) m.setTarget(this);
            }
            if (m.distanceToSqr(this) <= 9.0D) {
                m.hurt(this.damageSources().mobAttack(this), (float) (this.getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.7D));
                Vec3 push = m.position().subtract(this.position()).multiply(1, 0, 1);
                if (push.lengthSqr() > 1.0E-4D) push = push.normalize();
                m.push(push.x * 0.6D, 0.25D, push.z * 0.6D);
            }
            any = true;
        }
        if (any) {
            sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.FROG_LONG_JUMP, SoundSource.NEUTRAL, 1.2F, 0.5F);
            sl.sendParticles(ParticleTypes.SQUID_INK, this.getX(), this.getY() + 0.2D, this.getZ(), 24, 1.6D, 0.1D, 1.6D, 0.02D);
        }
    }

    /** Disparo del Centinela: virote de sombra instantáneo (no atraviesa aliados ni existe como proyectil). */
    void fireShadowBolt(ServerLevel sl, LivingEntity target) {
        if (isAlliedWith(target)) return;
        Vec3 from = this.getEyePosition();
        Vec3 to = target.position().add(0.0D, target.getBbHeight() * 0.6D, 0.0D);
        Vec3 step = to.subtract(from);
        int n = (int) Math.max(4, step.length() * 2.5D);
        for (int i = 0; i <= n; i++) {
            Vec3 p = from.add(step.scale(i / (double) n));
            sl.sendParticles(SHADOW_DUST, p.x, p.y, p.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        }
        sl.sendParticles(ParticleTypes.SQUID_INK, to.x, to.y, to.z, 6, 0.15D, 0.15D, 0.15D, 0.03D);
        sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ARROW_SHOOT, SoundSource.NEUTRAL, 0.8F, 0.6F);
        target.hurt(this.damageSources().mobAttack(this), (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE));
        this.setLastHurtMob(target);
    }

    public void dissolve() {
        if (this.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.SQUID_INK, this.getX(), this.getY() + this.getBbHeight() * 0.5D, this.getZ(),
                    18, 0.3D, 0.4D, 0.3D, 0.05D);
            sl.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 0.5D, this.getZ(), 8, 0.3D, 0.3D, 0.3D, 0.02D);
            sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.PHANTOM_FLAP, SoundSource.NEUTRAL, 0.6F, 0.6F);
        }
        this.discard();
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    protected boolean shouldDropLoot() {
        return false;
    }

    @Override
    public boolean isPushedByFluid() {
        return getSummonKind() != SummonKind.TOAD;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("SummonKind", this.entityData.get(DATA_KIND));
        UUID owner = getOwnerUUID();
        if (owner != null) tag.putUUID("SummonOwner", owner);
        tag.putInt("RemainingTicks", getRemainingTicks());
        tag.putInt("MaxDurationTicks", getMaxDurationTicks());
        tag.putInt("SummonRank", this.entityData.get(DATA_RANK));
        tag.putBoolean("HostileShadow", isHostileShadow());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.entityData.set(DATA_KIND, tag.getInt("SummonKind"));
        this.entityData.set(DATA_OWNER, tag.hasUUID("SummonOwner") ? Optional.of(tag.getUUID("SummonOwner")) : Optional.empty());
        this.entityData.set(DATA_REMAINING, tag.getInt("RemainingTicks"));
        this.entityData.set(DATA_MAX_DURATION, Math.max(1, tag.getInt("MaxDurationTicks")));
        this.entityData.set(DATA_RANK, tag.getInt("SummonRank"));
        this.entityData.set(DATA_HOSTILE, tag.getBoolean("HostileShadow"));
        refreshDimensions();
    }

    @Override
    public ThreatLevel getThreatRank() {
        return getSummonThreatLevel();
    }

    // =====================================================================
    // Objetivos
    // =====================================================================

    /** Sigue al dueño cuando no hay pelea. */
    static final class FollowOwnerGoal extends Goal {
        private final ShadowSummonEntity mob;
        private int recalc;

        FollowOwnerGoal(ShadowSummonEntity mob) {
            this.mob = mob;
            this.setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            ServerPlayer owner = mob.getOwnerPlayer();
            return owner != null && mob.getTarget() == null && mob.distanceToSqr(owner) > 16.0D;
        }

        @Override
        public boolean canContinueToUse() {
            ServerPlayer owner = mob.getOwnerPlayer();
            return owner != null && mob.getTarget() == null && mob.distanceToSqr(owner) > 6.0D;
        }

        @Override
        public void tick() {
            ServerPlayer owner = mob.getOwnerPlayer();
            if (owner == null) return;
            mob.getLookControl().setLookAt(owner, 10.0F, mob.getMaxHeadXRot());
            if (--recalc <= 0) {
                recalc = 10;
                mob.getNavigation().moveTo(owner, 1.2D);
            }
        }

        @Override
        public void stop() {
            mob.getNavigation().stop();
        }
    }

    /** Centinela: mantiene distancia y dispara cada 1,5 s con línea de visión. */
    static final class SentinelVolleyGoal extends Goal {
        private final ShadowSummonEntity mob;
        private int shotCooldown = 20;

        SentinelVolleyGoal(ShadowSummonEntity mob) {
            this.mob = mob;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = mob.getTarget();
            return mob.getSummonKind() == SummonKind.SENTINEL && t != null && t.isAlive();
        }

        @Override
        public void tick() {
            LivingEntity t = mob.getTarget();
            if (t == null) return;
            mob.getLookControl().setLookAt(t, 30.0F, 30.0F);
            double distSq = mob.distanceToSqr(t);
            boolean sees = mob.getSensing().hasLineOfSight(t);
            if (distSq > 16.0D * 16.0D || !sees) {
                mob.getNavigation().moveTo(t, 1.1D);
            } else if (distSq < 5.0D * 5.0D) {
                Vec3 away = mob.position().subtract(t.position()).multiply(1, 0, 1);
                if (away.lengthSqr() > 1.0E-4D) {
                    Vec3 dest = mob.position().add(away.normalize().scale(4.0D));
                    mob.getNavigation().moveTo(dest.x, dest.y, dest.z, 1.2D);
                }
            } else {
                mob.getNavigation().stop();
            }
            if (--shotCooldown <= 0 && sees && distSq <= 18.0D * 18.0D && mob.level() instanceof ServerLevel sl) {
                shotCooldown = 30;
                mob.fireShadowBolt(sl, t);
            }
        }
    }
}
