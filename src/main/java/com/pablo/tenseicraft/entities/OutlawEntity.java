package com.pablo.tenseicraft.entities;

import com.pablo.tenseicraft.data.ThreatRanked;

import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.entities.ai.RpgCombatDuelist;
import com.pablo.tenseicraft.entities.ai.RpgDuelCombatGoal;
import com.pablo.tenseicraft.init.ModParticles;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.network.SpawnLodestoneVfxPayload;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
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
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Forajido (Outlaw): combatiente solitario de élite Rango A o Hazard.
 * Porta su propio Grimorio flotante con elemento y hechizos aleatorios de ISB,
 * Manto de Caballero Mágico y una Espada Espiritual despertada (Primera Liberación activa).
 */
public class OutlawEntity extends Monster implements RpgCombatDuelist, GrimoireBearer, ThreatRanked {

    private static final EntityDataAccessor<Integer> DATA_SKIN_VARIANT =
            SynchedEntityData.defineId(OutlawEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> DATA_ELEMENT_ID =
            SynchedEntityData.defineId(OutlawEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> DATA_IS_HAZARD =
            SynchedEntityData.defineId(OutlawEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_COMBAT_COMBO =
            SynchedEntityData.defineId(OutlawEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_IS_PARRYING =
            SynchedEntityData.defineId(OutlawEntity.class, EntityDataSerializers.BOOLEAN);

    private long lastAttackGameTime = 0L;
    private int parryTicks = 0;
    private int spellCooldown = 45;
    private int dashCooldown = 70;
    private boolean surgeTriggered = false;
    private List<AbstractSpell> spellPool = List.of();

    public OutlawEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 140;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 240.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.35D)
                .add(Attributes.ATTACK_DAMAGE, 18.0D)
                .add(Attributes.ARMOR, 14.0D)
                .add(Attributes.ARMOR_TOUGHNESS, 8.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.55D)
                .add(Attributes.FOLLOW_RANGE, 36.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_SKIN_VARIANT, 0);
        builder.define(DATA_ELEMENT_ID, SpiritualSwordItem.BladeElement.UMBRA.getId());
        builder.define(DATA_IS_HAZARD, false);
        builder.define(DATA_COMBAT_COMBO, 0);
        builder.define(DATA_IS_PARRYING, false);
    }

    @Override
    public int getSkinVariant() {
        return this.entityData.get(DATA_SKIN_VARIANT);
    }

    public void setSkinVariant(int variant) {
        this.entityData.set(DATA_SKIN_VARIANT, Math.floorMod(variant, 10));
    }

    @Override
    public SpiritualSwordItem.BladeElement getGrimoireElement() {
        SpiritualSwordItem.BladeElement parsed = SpiritualSwordItem.BladeElement.byId(this.entityData.get(DATA_ELEMENT_ID));
        return (parsed != null && parsed != SpiritualSwordItem.BladeElement.NONE)
                ? parsed : SpiritualSwordItem.BladeElement.UMBRA;
    }

    public void setGrimoireElement(SpiritualSwordItem.BladeElement elem) {
        SpiritualSwordItem.BladeElement safe = (elem != null && elem != SpiritualSwordItem.BladeElement.NONE)
                ? elem : SpiritualSwordItem.BladeElement.UMBRA;
        this.entityData.set(DATA_ELEMENT_ID, safe.getId());
    }

    public boolean isHazardTier() {
        return this.entityData.get(DATA_IS_HAZARD);
    }

    public void setHazardTier(boolean hazard) {
        this.entityData.set(DATA_IS_HAZARD, hazard);
        applyTierStats(hazard);
    }

    private void applyTierStats(boolean hazard) {
        double maxHp = hazard ? 380.0D : 240.0D;
        double dmg = hazard ? 24.0D : 18.0D;
        double spd = hazard ? 0.37D : 0.35D;
        double armor = hazard ? 18.0D : 14.0D;
        double tough = hazard ? 12.0D : 8.0D;
        double kb = hazard ? 0.75D : 0.55D;

        AttributeInstance hpAttr = this.getAttribute(Attributes.MAX_HEALTH);
        if (hpAttr != null) hpAttr.setBaseValue(maxHp);
        AttributeInstance dmgAttr = this.getAttribute(Attributes.ATTACK_DAMAGE);
        if (dmgAttr != null) dmgAttr.setBaseValue(dmg);
        AttributeInstance spdAttr = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (spdAttr != null) spdAttr.setBaseValue(spd);
        AttributeInstance armAttr = this.getAttribute(Attributes.ARMOR);
        if (armAttr != null) armAttr.setBaseValue(armor);
        AttributeInstance tghAttr = this.getAttribute(Attributes.ARMOR_TOUGHNESS);
        if (tghAttr != null) tghAttr.setBaseValue(tough);
        AttributeInstance kbAttr = this.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (kbAttr != null) kbAttr.setBaseValue(kb);

        this.xpReward = hazard ? 260 : 140;
        this.setHealth((float) maxHp);
    }

    @Override
    public boolean isGrimoireFloatingActive() {
        return this.isAlive();
    }

    @Override
    public int getCombatCombo() {
        return this.entityData.get(DATA_COMBAT_COMBO);
    }

    @Override
    public void setCombatCombo(int combo) {
        this.entityData.set(DATA_COMBAT_COMBO, combo);
    }

    @Override
    public boolean isBlockingOrParrying() {
        return this.entityData.get(DATA_IS_PARRYING);
    }

    @Override
    public void setBlockingOrParrying(boolean parrying) {
        this.entityData.set(DATA_IS_PARRYING, parrying);
        if (parrying) this.parryTicks = 10;
    }

    @Override
    public long getLastAttackGameTime() {
        return lastAttackGameTime;
    }

    @Override
    public void setLastAttackGameTime(long time) {
        this.lastAttackGameTime = time;
    }

    @Override
    public PathfinderMob getDuelistMob() {
        return this;
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new RpgDuelCombatGoal<>(this, 1.35D));
        this.goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, 0.95D));
        this.goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 10.0F));
        this.goalSelector.addGoal(5, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, AdventurerNpcEntity.class, true));
        this.targetSelector.addGoal(4, new NearestAttackableTargetGoal<>(this, CourtMageEntity.class, true));
        this.targetSelector.addGoal(5, new NearestAttackableTargetGoal<>(this, SpiritualReaperEntity.class, true));
    }

    @Override
    protected void populateDefaultEquipmentSlots(RandomSource random, DifficultyInstance difficulty) {
        SpiritualSwordItem.BladeElement elem = getGrimoireElement();
        // Espada Espiritual despertada (Primera Liberación activa)
        this.setItemSlot(EquipmentSlot.MAINHAND,
                NpcSpellCasterHelper.createSpiritualSwordStack(elem, random, true, "Outlaw"));
        this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);

        this.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(ModItems.COURT_GRIMOIRE.get()));
        this.setDropChance(EquipmentSlot.OFFHAND, 0.0F);

        this.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModItems.MAGIC_KNIGHT_MANTLE.get()));
        this.setDropChance(EquipmentSlot.CHEST, 0.04F);

        if (random.nextFloat() < 0.55F) {
            ItemStack hat = NpcSpellCasterHelper.pickWizardHatForElement(elem, random, true);
            if (!hat.isEmpty()) {
                this.setItemSlot(EquipmentSlot.HEAD, hat);
                this.setDropChance(EquipmentSlot.HEAD, 0.05F);
            }
        }
    }

    private void refreshCustomName() {
        boolean hazard = isHazardTier();
        ThreatLevel threat = hazard ? ThreatLevel.HAZARD : ThreatLevel.A;
        String key = hazard ? "tenseicraft.entity.outlaw.name.hazard" : "tenseicraft.entity.outlaw.name.rank_a";
        this.setCustomName(Component.translatable(key,
                        threat.getShortBadge(),
                        Component.translatable(getGrimoireElement().getTranslationKey()))
                .withStyle(hazard ? ChatFormatting.GOLD : ChatFormatting.RED, ChatFormatting.BOLD));
        this.setCustomNameVisible(true);
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        MobSpawnType reason, @Nullable SpawnGroupData spawnData) {
        RandomSource rand = level.getRandom();
        setSkinVariant(rand.nextInt(10));
        SpiritualSwordItem.BladeElement elem = NpcSpellCasterHelper.pickRandomElement(rand);
        setGrimoireElement(elem);
        boolean hazard = rand.nextFloat() < 0.30F;
        setHazardTier(hazard);
        this.spellPool = NpcSpellCasterHelper.buildSpellPoolForElement(elem, rand, hazard ? 4 : 3);
        this.populateDefaultEquipmentSlots(rand, difficulty);
        refreshCustomName();
        return super.finalizeSpawn(level, difficulty, reason, spawnData);
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide() && this.level() instanceof ServerLevel sl) {
            if (this.parryTicks > 0 && --this.parryTicks <= 0) {
                setBlockingOrParrying(false);
            }
            if (this.spellCooldown > 0) this.spellCooldown--;
            if (this.dashCooldown > 0) this.dashCooldown--;

            SpiritualSwordItem.BladeElement elem = getGrimoireElement();

            // Aura continua de espada despertada renderizada vía LodestoneAuraVfx en cliente

            if (this.tickCount % 40 == 0) {
                ensureFloatingGrimoire(sl);
            }

            // Oleada de Fase 2 al bajar del 50% de vida
            if (!this.surgeTriggered && this.getHealth() < this.getMaxHealth() * 0.5F) {
                this.surgeTriggered = true;
                triggerSpiritualReleaseSurge(sl, elem);
            }

            LivingEntity target = this.getTarget();
            if (target != null && target.isAlive()) {
                double distSq = this.distanceToSqr(target);

                // Embestida veloz para cerrar distancia (cooldown largo y probabilidad controlada)
                if (this.dashCooldown <= 0 && this.onGround() && distSq >= 36.0D && distSq <= 324.0D && this.hasLineOfSight(target)) {
                    if (this.random.nextFloat() < 0.40F) {
                        Vec3 dir = target.position().subtract(this.position()).normalize();
                        this.setDeltaMovement(dir.x * 1.15, 0.28, dir.z * 1.15);
                        this.hurtMarked = true;
                        this.dashCooldown = isHazardTier() ? 180 : 220;
                        int rgb = ModParticles.getElementColorRgb(elem);
                        SpawnLodestoneVfxPayload.send(
                                sl, SpawnLodestoneVfxPayload.TYPE_BEAM_TRAIL,
                                this.getX(), this.getY() + 1.0, this.getZ(),
                                this.getX() + dir.x * 3.5, this.getY() + 1.0, this.getZ() + dir.z * 3.5,
                                rgb, 1.1F, 12);
                        sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                                SoundEvents.ENDER_DRAGON_FLAP, SoundSource.HOSTILE, 0.8F, 1.5F);
                    } else {
                        this.dashCooldown = 60;
                    }
                }

                // Hechizo aleatorio del Grimorio
                if (this.spellCooldown <= 0 && distSq >= 16.0D && distSq <= 484.0D && this.hasLineOfSight(target)) {
                    List<AbstractSpell> pool = getOrInitSpells();
                    AbstractSpell chosen = pool.isEmpty() ? null : pool.get(this.getRandom().nextInt(pool.size()));
                    int spellLvl = isHazardTier() ? 5 : 3;
                    float fallbackDmg = isHazardTier() ? 15.0F : 11.0F;
                    NpcSpellCasterHelper.castSpellAtTarget(sl, this, target, chosen, spellLvl, elem, fallbackDmg);
                    this.spellCooldown = isHazardTier() ? (48 + this.getRandom().nextInt(24)) : (65 + this.getRandom().nextInt(30));
                    this.setLastAttackGameTime(sl.getGameTime());
                }
            }
        }
    }

    private void triggerSpiritualReleaseSurge(ServerLevel sl, SpiritualSwordItem.BladeElement elem) {
        this.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 300, 1));
        this.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 300, 0));
        sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 0.85F, 1.35F);
        int rgb = ModParticles.getElementColorRgb(elem);
        SpawnLodestoneVfxPayload.send(
                sl, SpawnLodestoneVfxPayload.TYPE_EXPLOSION_BLAST,
                this.getX(), this.getY() + 0.8, this.getZ(),
                0.0, 1.0, 0.0, rgb, 2.2F, 28);
        for (LivingEntity near : sl.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(5.5D))) {
            if (near == this || near instanceof OutlawEntity) continue;
            Vec3 push = near.position().subtract(this.position()).normalize().scale(1.1);
            near.setDeltaMovement(push.x, 0.45, push.z);
            near.hurtMarked = true;
            near.hurt(this.damageSources().mobAttack(this), isHazardTier() ? 14.0F : 10.0F);
            NpcSpellCasterHelper.applyElementalHitEffect(sl, this, near, elem, isHazardTier() ? 2 : 1);
        }
    }

    private void ensureFloatingGrimoire(ServerLevel sl) {
        AABB search = this.getBoundingBox().inflate(5.0D);
        List<GrimoireEntity> nearby = sl.getEntitiesOfClass(GrimoireEntity.class, search,
                g -> this.getUUID().equals(g.getOwnerUUID()));
        if (nearby.isEmpty()) {
            sl.addFreshEntity(new GrimoireEntity(sl, this, getGrimoireElement()));
        }
    }

    private List<AbstractSpell> getOrInitSpells() {
        if (this.spellPool == null || this.spellPool.isEmpty()) {
            this.spellPool = NpcSpellCasterHelper.buildSpellPoolForElement(
                    getGrimoireElement(), this.getRandom(), isHazardTier() ? 4 : 3);
        }
        return this.spellPool;
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean hit = super.doHurtTarget(target);
        if (hit && !this.level().isClientSide() && this.level() instanceof ServerLevel sl
                && target instanceof LivingEntity livingTarget) {
            NpcSpellCasterHelper.applyElementalHitEffect(sl, this, livingTarget, getGrimoireElement(), isHazardTier() ? 2 : 1);
        }
        return hit;
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource damageSource, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, damageSource, recentlyHit);
        boolean hazard = isHazardTier();
        this.spawnAtLocation(new ItemStack(ModItems.RADIANT_SOUL_GEM.get(), hazard ? 2 : 1));
        this.spawnAtLocation(new ItemStack(ModItems.RESONANT_SOUL_CRYSTAL.get(), 1 + this.getRandom().nextInt(3)));
        this.spawnAtLocation(new ItemStack(ModItems.TENC.get(), 6 + this.getRandom().nextInt(hazard ? 10 : 6)));
    }

    @Override
    public void die(DamageSource damageSource) {
        super.die(damageSource);
        if (!this.level().isClientSide() && damageSource.getEntity() instanceof ServerPlayer player) {
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null) {
                data.addReputation(isHazardTier() ? 25 : 15);
            }
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.VINDICATOR_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.VINDICATOR_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.VINDICATOR_DEATH;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("SkinVariant", getSkinVariant());
        tag.putString("ElementId", getGrimoireElement().getId());
        tag.putBoolean("IsHazardTier", isHazardTier());
        tag.putBoolean("SurgeTriggered", surgeTriggered);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("SkinVariant")) setSkinVariant(tag.getInt("SkinVariant"));
        if (tag.contains("ElementId")) setGrimoireElement(SpiritualSwordItem.BladeElement.byId(tag.getString("ElementId")));
        if (tag.contains("IsHazardTier")) {
            this.entityData.set(DATA_IS_HAZARD, tag.getBoolean("IsHazardTier"));
        }
        this.surgeTriggered = tag.getBoolean("SurgeTriggered");
    }

    public static boolean checkOutlawSpawnRules(EntityType<OutlawEntity> type, ServerLevelAccessor level,
                                                MobSpawnType spawnType, BlockPos pos, RandomSource random) {
        if (!Monster.checkMonsterSpawnRules(type, level, spawnType, pos, random)) {
            return false;
        }
        // Nunca aparecer dentro de la Capital Real inicial ni cerca de sus puertas
        double dx = pos.getX() - 8.0;
        double dz = pos.getZ() - 8.0;
        if ((dx * dx + dz * dz) < 220.0 * 220.0) {
            return false;
        }
        // Combatiente estrictamente solitario: máximo 1 cada 128 bloques
        AABB area = new AABB(pos).inflate(128.0D);
        return level.getEntitiesOfClass(OutlawEntity.class, area).isEmpty();
    }

    /** Rango de Amenaza declarado: el mismo que muestra su nombre (ver ThreatRanked). */
    @Override
    public ThreatLevel getThreatRank() {
        return isHazardTier() ? ThreatLevel.HAZARD : ThreatLevel.A;
    }
}
