package com.pablo.tenseicraft.entities;

import com.pablo.tenseicraft.data.ThreatRanked;

import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.party.PartyManager;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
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
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Clon de Sombra invocado mediante la Técnica Espiritual Nro. 15: Invocar Clon de Sombra.
 * - Modelo bípedo con apariencia completamente negra y equipado con Espada Espiritual.
 * - Posee un rango inferior al del invocador (con stats y daño equivalentes a dicho rango).
 * - Puede ser invocado por un jugador (aliado) o por Alice Jefe (aliado de Alice contra el jugador).
 */
public class ShadowCloneEntity extends PathfinderMob implements ThreatRanked {

    @Nullable
    private UUID ownerUuid = null;
    private boolean hostileToPlayers = false;
    private int lifespanTicks = 900; // 45s por defecto
    private int rankOrdinal = ThreatLevel.F.ordinal();

    public ShadowCloneEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
        this.xpReward = 0;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 28.0D)
                .add(Attributes.ATTACK_DAMAGE, 5.5D)
                .add(Attributes.ARMOR, 4.0D)
                .add(Attributes.ARMOR_TOUGHNESS, 1.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.34D)
                .add(Attributes.FOLLOW_RANGE, 36.0D);
    }

    public void configureForSummoner(@Nullable LivingEntity owner, ThreatLevel cloneRank,
                                     boolean hostileToPlayers, int lifespanTicks) {
        this.ownerUuid = (owner != null) ? owner.getUUID() : null;
        this.hostileToPlayers = hostileToPlayers;
        this.lifespanTicks = Math.max(100, lifespanTicks);
        ThreatLevel safeRank = (cloneRank != null) ? cloneRank : ThreatLevel.F;
        this.rankOrdinal = safeRank.ordinal();

        AttributeInstance hpAttr = this.getAttribute(Attributes.MAX_HEALTH);
        if (hpAttr != null) {
            hpAttr.setBaseValue(Math.max(18.0D, safeRank.getTargetHp()));
            this.setHealth(this.getMaxHealth());
        }
        AttributeInstance dmgAttr = this.getAttribute(Attributes.ATTACK_DAMAGE);
        if (dmgAttr != null) {
            // La espada espiritual añade daño adicional; ajustamos la base para igualar el daño del rango objetivo
            dmgAttr.setBaseValue(Math.max(2.5D, safeRank.getTargetDamage() * 0.72D));
        }
        AttributeInstance armorAttr = this.getAttribute(Attributes.ARMOR);
        if (armorAttr != null) {
            armorAttr.setBaseValue(Math.max(2.0D, safeRank.getTargetArmor()));
        }
        AttributeInstance toughAttr = this.getAttribute(Attributes.ARMOR_TOUGHNESS);
        if (toughAttr != null) {
            toughAttr.setBaseValue(Math.max(0.0D, safeRank.getTargetToughness()));
        }
        AttributeInstance spdAttr = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (spdAttr != null) {
            spdAttr.setBaseValue(Math.min(0.42D, 0.32D + safeRank.getTargetSpeedBonus() * 0.4D));
        }

        this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.SPIRITUAL_SWORD.get()));
        this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
        this.setCustomName(Component.translatable("tenseicraft.entity.shadow_clone.name", safeRank.getShortBadge()));
        this.setCustomNameVisible(true);
    }

    @Nullable
    public UUID getOwnerUuid() {
        return ownerUuid;
    }

    public boolean isHostileToPlayers() {
        return hostileToPlayers;
    }

    public ThreatLevel getCloneThreatLevel() {
        ThreatLevel[] vals = ThreatLevel.values();
        return vals[Math.max(0, Math.min(vals.length - 1, rankOrdinal))];
    }

    @Nullable
    public LivingEntity getOwnerEntity() {
        if (ownerUuid == null || !(this.level() instanceof ServerLevel sl)) {
            return null;
        }
        Entity e = sl.getEntity(ownerUuid);
        return (e instanceof LivingEntity le) ? le : null;
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.25D, true));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.85D));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this) {
            @Override
            public boolean canUse() {
                LivingEntity attacker = ShadowCloneEntity.this.getLastHurtByMob();
                if (attacker == null || isAlliedWith(attacker)) return false;
                return super.canUse();
            }
        });
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true,
                e -> this.hostileToPlayers && e instanceof Player pl && pl.isAlive() && !pl.isCreative() && !pl.isSpectator()));
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Monster.class, true,
                m -> !this.hostileToPlayers && m.isAlive() && !isAlliedWith(m)));
    }

    public boolean isAlliedWith(@Nullable Entity other) {
        if (other == null) return false;
        if (other == this) return true;
        if (ownerUuid != null && ownerUuid.equals(other.getUUID())) return true;
        if (other instanceof ShadowCloneEntity otherClone) {
            if (this.ownerUuid != null && this.ownerUuid.equals(otherClone.ownerUuid)) return true;
            if (this.hostileToPlayers && otherClone.hostileToPlayers) return true;
        }
        if (this.hostileToPlayers && other instanceof AliceBossEntity) return true;
        if (!this.hostileToPlayers && other instanceof Player p) {
            LivingEntity owner = getOwnerEntity();
            if (owner instanceof ServerPlayer sp
                    && p instanceof ServerPlayer otherSp) {
                var party = PartyManager.getParty(sp.getUUID());
                return party != null && party == PartyManager.getParty(otherSp.getUUID());
            }
            return owner == p;
        }
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.getEntity() != null && isAlliedWith(source.getEntity())) {
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        if (isAlliedWith(target)) return false;
        boolean hit = super.doHurtTarget(target);
        if (hit && this.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.SQUID_INK, target.getX(), target.getY() + 1.0, target.getZ(), 8, 0.25, 0.35, 0.25, 0.04);
        }
        return hit;
    }

    @Override
    public void aiStep() {
        super.aiStep();

        if (this.level().isClientSide()) {
            if (this.tickCount % 4 == 0) {
                this.level().addParticle(ParticleTypes.SMOKE,
                        this.getRandomX(0.4), this.getRandomY(), this.getRandomZ(0.4),
                        0.0, 0.02, 0.0);
            }
            return;
        }

        // Expiración del clon de sombra
        if (lifespanTicks > 0) {
            lifespanTicks--;
            if (lifespanTicks <= 0) {
                dissolveIntoShadow();
                return;
            }
        }

        // Si pertenece a un jugador aliado, seguirlo si se aleja demasiado o ayudarle contra su objetivo
        if (!hostileToPlayers && ownerUuid != null) {
            LivingEntity owner = getOwnerEntity();
            if (owner == null || !owner.isAlive()) {
                dissolveIntoShadow();
                return;
            }
            if (this.getTarget() == null || !this.getTarget().isAlive() || isAlliedWith(this.getTarget())) {
                LivingEntity ownerTarget = owner.getLastHurtMob();
                if (ownerTarget == null || !ownerTarget.isAlive() || isAlliedWith(ownerTarget)) {
                    ownerTarget = owner.getLastHurtByMob();
                }
                if (ownerTarget != null && ownerTarget.isAlive() && !isAlliedWith(ownerTarget)
                        && ownerTarget.distanceToSqr(this) <= 625.0D) {
                    this.setTarget(ownerTarget);
                }
            }
            double distSq = this.distanceToSqr(owner);
            if (distSq > 784.0D) { // > 28 bloques
                this.teleportTo(owner.getX(), owner.getY(), owner.getZ());
            } else if (distSq > 144.0D && this.getTarget() == null) {
                this.getNavigation().moveTo(owner, 1.2D);
            }
        } else if (hostileToPlayers && ownerUuid != null) {
            LivingEntity owner = getOwnerEntity();
            if (owner == null || !owner.isAlive()) {
                dissolveIntoShadow();
                return;
            }
        }
    }

    public void dissolveIntoShadow() {
        if (this.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.SQUID_INK, this.getX(), this.getY() + 1.0, this.getZ(), 20, 0.35, 0.55, 0.35, 0.06);
            sl.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 1.0, this.getZ(), 12, 0.3, 0.5, 0.3, 0.03);
            sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.PHANTOM_FLAP, SoundSource.HOSTILE, 0.8F, 0.65F);
        }
        this.discard();
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        MobSpawnType spawnType, @Nullable SpawnGroupData spawnGroupData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, spawnType, spawnGroupData);
        if (this.getMainHandItem().isEmpty()) {
            this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.SPIRITUAL_SWORD.get()));
            this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
        }
        return data;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (ownerUuid != null) tag.putUUID("OwnerUuid", ownerUuid);
        tag.putBoolean("HostileToPlayers", hostileToPlayers);
        tag.putInt("LifespanTicks", lifespanTicks);
        tag.putInt("RankOrdinal", rankOrdinal);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("OwnerUuid")) this.ownerUuid = tag.getUUID("OwnerUuid");
        this.hostileToPlayers = tag.getBoolean("HostileToPlayers");
        if (tag.contains("LifespanTicks")) this.lifespanTicks = tag.getInt("LifespanTicks");
        if (tag.contains("RankOrdinal")) this.rankOrdinal = tag.getInt("RankOrdinal");
    }

    /** Rango de Amenaza declarado: el mismo que muestra su nombre (ver ThreatRanked). */
    @Override
    public ThreatLevel getThreatRank() {
        return getCloneThreatLevel();
    }
}
