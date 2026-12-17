package com.pablo.tenseicraft.entities;

import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.ReputationTier;
import com.pablo.tenseicraft.economy.FactionShopCatalog;
import com.pablo.tenseicraft.entities.ai.RpgCombatDuelist;
import com.pablo.tenseicraft.entities.ai.RpgDuelCombatGoal;
import com.pablo.tenseicraft.init.ModParticles;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.network.OpenFactionShopPayload;
import com.pablo.tenseicraft.network.SpawnLodestoneVfxPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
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
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/**
 * Segador Espiritual errante: recicla las 10 skins de jugador, empuña una Espada Espiritual elemental,
 * caza monstruos, bandidos y forajidos con estilo agresivo y embestidas espirituales.
 */
public class SpiritualReaperEntity extends PathfinderMob implements RpgCombatDuelist {

    private static final EntityDataAccessor<Integer> DATA_SKIN_VARIANT =
            SynchedEntityData.defineId(SpiritualReaperEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> DATA_ELEMENT_ID =
            SynchedEntityData.defineId(SpiritualReaperEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> DATA_COMBAT_COMBO =
            SynchedEntityData.defineId(SpiritualReaperEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_IS_PARRYING =
            SynchedEntityData.defineId(SpiritualReaperEntity.class, EntityDataSerializers.BOOLEAN);

    private long lastAttackGameTime = 0L;
    private int parryTicks = 0;
    private int dashCooldown = 50;

    public SpiritualReaperEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 95.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.34D)
                .add(Attributes.ATTACK_DAMAGE, 10.0D)
                .add(Attributes.ARMOR, 6.0D)
                .add(Attributes.FOLLOW_RANGE, 30.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_SKIN_VARIANT, 0);
        builder.define(DATA_ELEMENT_ID, SpiritualSwordItem.BladeElement.IGNIS.getId());
        builder.define(DATA_COMBAT_COMBO, 0);
        builder.define(DATA_IS_PARRYING, false);
    }

    public int getSkinVariant() {
        return this.entityData.get(DATA_SKIN_VARIANT);
    }

    public void setSkinVariant(int variant) {
        this.entityData.set(DATA_SKIN_VARIANT, Math.floorMod(variant, 10));
    }

    public SpiritualSwordItem.BladeElement getSwordElement() {
        SpiritualSwordItem.BladeElement parsed = SpiritualSwordItem.BladeElement.byId(this.entityData.get(DATA_ELEMENT_ID));
        return (parsed != null && parsed != SpiritualSwordItem.BladeElement.NONE)
                ? parsed : SpiritualSwordItem.BladeElement.IGNIS;
    }

    public void setSwordElement(SpiritualSwordItem.BladeElement elem) {
        SpiritualSwordItem.BladeElement safe = (elem != null && elem != SpiritualSwordItem.BladeElement.NONE)
                ? elem : SpiritualSwordItem.BladeElement.IGNIS;
        this.entityData.set(DATA_ELEMENT_ID, safe.getId());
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
        if (parrying) this.parryTicks = 8;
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
        this.goalSelector.addGoal(1, new RpgDuelCombatGoal<>(this, 1.32D));
        this.goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, 1.0D));
        this.goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(5, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, OutlawEntity.class, true));
        this.targetSelector.addGoal(4, new NearestAttackableTargetGoal<>(this, BanditEntity.class, true));
        this.targetSelector.addGoal(5, new NearestAttackableTargetGoal<>(this, Monster.class, true));
        this.targetSelector.addGoal(6, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
                player -> {
                    PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
                    return data != null && ReputationTier.fromScore(data.getReputationScore()) == ReputationTier.PUBLIC_ENEMY;
                }));
    }

    @Override
    protected void populateDefaultEquipmentSlots(RandomSource random, DifficultyInstance difficulty) {
        ItemStack sword = NpcSpellCasterHelper.createSpiritualSwordStack(getSwordElement(), random, false, "Reaper");
        this.setItemSlot(EquipmentSlot.MAINHAND, sword);
        this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);

        this.setItemSlot(EquipmentSlot.LEGS, new ItemStack(random.nextBoolean() ? Items.IRON_LEGGINGS : Items.CHAINMAIL_LEGGINGS));
        this.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
        this.setDropChance(EquipmentSlot.LEGS, 0.03F);
        this.setDropChance(EquipmentSlot.FEET, 0.03F);
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        MobSpawnType reason, @Nullable SpawnGroupData spawnData) {
        RandomSource rand = level.getRandom();
        setSkinVariant(rand.nextInt(10));
        SpiritualSwordItem.BladeElement elem = NpcSpellCasterHelper.pickRandomElement(rand);
        setSwordElement(elem);
        this.populateDefaultEquipmentSlots(rand, difficulty);
        this.setCustomName(Component.translatable("tenseicraft.entity.spiritual_reaper.name",
                Component.translatable(elem.getTranslationKey())).withStyle(ChatFormatting.DARK_PURPLE));
        this.setCustomNameVisible(true);
        return super.finalizeSpawn(level, difficulty, reason, spawnData);
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide() && this.level() instanceof ServerLevel sl) {
            if (this.parryTicks > 0 && --this.parryTicks <= 0) {
                setBlockingOrParrying(false);
            }
            if (this.dashCooldown > 0) {
                this.dashCooldown--;
            }

            LivingEntity target = this.getTarget();
            if (target != null && target.isAlive() && this.dashCooldown <= 0 && this.onGround()) {
                double distSq = this.distanceToSqr(target);
                if (distSq >= 25.0D && distSq <= 210.0D && this.hasLineOfSight(target)) {
                    if (this.random.nextFloat() < 0.35F) {
                        Vec3 dir = target.position().subtract(this.position()).normalize();
                        this.setDeltaMovement(dir.x * 0.95, 0.24, dir.z * 0.95);
                        this.hurtMarked = true;
                        this.dashCooldown = 180; // 9s cooldown
                        int rgb = ModParticles.getElementColorRgb(getSwordElement());
                        SpawnLodestoneVfxPayload.send(
                                sl, SpawnLodestoneVfxPayload.TYPE_BEAM_TRAIL,
                                this.getX(), this.getY() + 0.9, this.getZ(),
                                this.getX() + dir.x * 3.0, this.getY() + 0.9, this.getZ() + dir.z * 3.0,
                                rgb, 0.95F, 10);
                        sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.NEUTRAL, 0.85F, 1.35F);
                    } else {
                        this.dashCooldown = 50;
                    }
                }
            }
        }
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean hit = super.doHurtTarget(target);
        if (hit && !this.level().isClientSide() && this.level() instanceof ServerLevel sl
                && target instanceof LivingEntity livingTarget) {
            NpcSpellCasterHelper.applyElementalHitEffect(sl, this, livingTarget, getSwordElement(), 1);
        }
        return hit;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("SkinVariant", getSkinVariant());
        tag.putString("ElementId", getSwordElement().getId());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("SkinVariant")) setSkinVariant(tag.getInt("SkinVariant"));
        if (tag.contains("ElementId")) setSwordElement(SpiritualSwordItem.BladeElement.byId(tag.getString("ElementId")));
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (!this.level().isClientSide() && player instanceof ServerPlayer serverPlayer) {
            if (this.getTarget() == serverPlayer) {
                return InteractionResult.PASS;
            }
            PlayerRpgData data = serverPlayer.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null && ReputationTier.fromScore(data.getReputationScore()) == ReputationTier.PUBLIC_ENEMY) {
                serverPlayer.sendSystemMessage(Component.translatable("tenseicraft.faction_shop.refused_criminal"));
                return InteractionResult.sidedSuccess(false);
            }
            ModNetworking.syncReputationAndBounty(serverPlayer);
            PacketDistributor.sendToPlayer(serverPlayer,
                    new OpenFactionShopPayload(
                            this.getId(),
                            FactionShopCatalog.SHOP_SPIRITUAL_REAPERS,
                            this.getDisplayName().getString()));
        }
        return InteractionResult.sidedSuccess(this.level().isClientSide());
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return !this.isPersistenceRequired();
    }

    public static boolean checkReaperSpawnRules(EntityType<SpiritualReaperEntity> type, ServerLevelAccessor level,
                                                MobSpawnType spawnType, BlockPos pos, RandomSource random) {
        return TownswomanNpcEntity.checkTownswomanSpawnRules(
                (EntityType) type, level, spawnType, pos, random);
    }
}
