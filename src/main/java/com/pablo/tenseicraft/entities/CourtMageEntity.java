package com.pablo.tenseicraft.entities;

import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.ReputationTier;
import com.pablo.tenseicraft.economy.FactionShopCatalog;
import com.pablo.tenseicraft.entities.ai.RpgCombatDuelist;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.network.OpenFactionShopPayload;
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
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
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
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;

/**
 * Mago de la Corte errante: recicla las 10 skins de jugador, viste el Manto de Caballero Mágico,
 * porta un Grimorio flotante de su elemento espiritual y tiene probabilidad de llevar sombrero de mago de ISB.
 */
public class CourtMageEntity extends PathfinderMob implements RpgCombatDuelist, GrimoireBearer {

    private static final EntityDataAccessor<Integer> DATA_SKIN_VARIANT =
            SynchedEntityData.defineId(CourtMageEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> DATA_ELEMENT_ID =
            SynchedEntityData.defineId(CourtMageEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> DATA_COMBAT_COMBO =
            SynchedEntityData.defineId(CourtMageEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_IS_PARRYING =
            SynchedEntityData.defineId(CourtMageEntity.class, EntityDataSerializers.BOOLEAN);

    private long lastAttackGameTime = 0L;
    private int parryTicks = 0;
    private List<AbstractSpell> spellPool = List.of();
    private int spellCooldown = 40;
    private float spellDamage = 8.0F;

    public CourtMageEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 80.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.30D)
                .add(Attributes.ATTACK_DAMAGE, 6.0D)
                .add(Attributes.ARMOR, 6.0D)
                .add(Attributes.FOLLOW_RANGE, 28.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_SKIN_VARIANT, 0);
        builder.define(DATA_ELEMENT_ID, SpiritualSwordItem.BladeElement.IGNIS.getId());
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
                ? parsed
                : SpiritualSwordItem.BladeElement.IGNIS;
    }

    public void setGrimoireElement(SpiritualSwordItem.BladeElement element) {
        SpiritualSwordItem.BladeElement safe = (element != null && element != SpiritualSwordItem.BladeElement.NONE)
                ? element : SpiritualSwordItem.BladeElement.IGNIS;
        this.entityData.set(DATA_ELEMENT_ID, safe.getId());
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
        // Quieto al hablarle, saludo al acercarte y puesto de trabajo
        com.pablo.tenseicraft.entities.ai.NpcSocial.install(this, this.goalSelector);
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new CourtMageSpellGoal(this));
        this.goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, 0.95D));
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
        SpiritualSwordItem.BladeElement elem = getGrimoireElement();
        this.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModItems.MAGIC_KNIGHT_MANTLE.get()));
        this.setDropChance(EquipmentSlot.CHEST, 0.02F);

        this.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(ModItems.COURT_GRIMOIRE.get()));
        this.setDropChance(EquipmentSlot.OFFHAND, 0.0F);

        if (random.nextFloat() < 0.55F) {
            ItemStack hat = NpcSpellCasterHelper.pickWizardHatForElement(elem, random, false);
            if (!hat.isEmpty()) {
                this.setItemSlot(EquipmentSlot.HEAD, hat);
                this.setDropChance(EquipmentSlot.HEAD, 0.05F);
            }
        }
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        MobSpawnType reason, @Nullable SpawnGroupData spawnData) {
        RandomSource rand = level.getRandom();
        setSkinVariant(rand.nextInt(10));
        SpiritualSwordItem.BladeElement elem = NpcSpellCasterHelper.pickRandomElement(rand);
        setGrimoireElement(elem);
        this.spellPool = NpcSpellCasterHelper.buildSpellPoolForElement(elem, rand, 3);
        this.populateDefaultEquipmentSlots(rand, difficulty);
        this.setCustomName(Component.translatable("tenseicraft.entity.court_mage.name",
                Component.translatable(elem.getTranslationKey())).withStyle(ChatFormatting.AQUA));
        this.setCustomNameVisible(true);
        return super.finalizeSpawn(level, difficulty, reason, spawnData);
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide()) {
            if (this.parryTicks > 0 && --this.parryTicks <= 0) {
                setBlockingOrParrying(false);
            }
            if (this.spellCooldown > 0) {
                this.spellCooldown--;
            }
            if (this.tickCount % 40 == 0 && this.level() instanceof ServerLevel sl) {
                ensureFloatingGrimoire(sl);
            }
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

    public void setSpellDamage(float damage) {
        this.spellDamage = damage;
    }

    private List<AbstractSpell> getOrInitSpells() {
        if (this.spellPool == null || this.spellPool.isEmpty()) {
            this.spellPool = NpcSpellCasterHelper.buildSpellPoolForElement(getGrimoireElement(), this.getRandom(), 3);
        }
        return this.spellPool;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("SkinVariant", getSkinVariant());
        tag.putString("ElementId", getGrimoireElement().getId());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("SkinVariant")) setSkinVariant(tag.getInt("SkinVariant"));
        if (tag.contains("ElementId")) setGrimoireElement(SpiritualSwordItem.BladeElement.byId(tag.getString("ElementId")));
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
                            FactionShopCatalog.SHOP_COURT_MAGES,
                            this.getDisplayName().getString()));
        }
        return InteractionResult.sidedSuccess(this.level().isClientSide());
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return !this.isPersistenceRequired();
    }

    public static boolean checkCourtMageSpawnRules(EntityType<CourtMageEntity> type, ServerLevelAccessor level,
                                                   MobSpawnType spawnType, BlockPos pos, RandomSource random) {
        return TownswomanNpcEntity.checkTownswomanSpawnRules(
                (EntityType) type, level, spawnType, pos, random);
    }

    private static class CourtMageSpellGoal extends Goal {
        private final CourtMageEntity mage;
        private int strafeDir = 1;
        private int strafeTimer = 0;

        CourtMageSpellGoal(CourtMageEntity mage) {
            this.mage = mage;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = mage.getTarget();
            return t != null && t.isAlive();
        }

        @Override
        public void tick() {
            LivingEntity target = mage.getTarget();
            if (target == null || !target.isAlive()) return;
            mage.getLookControl().setLookAt(target, 30.0F, 30.0F);
            double distSq = mage.distanceToSqr(target);

            if (++strafeTimer >= 35) {
                strafeTimer = 0;
                if (mage.getRandom().nextFloat() < 0.45F) strafeDir = -strafeDir;
            }

            if (distSq < 42.0D) {
                Vec3 away = mage.position().subtract(target.position()).normalize().scale(5.0D);
                mage.getNavigation().moveTo(mage.getX() + away.x, mage.getY(), mage.getZ() + away.z, 1.15D);
            } else if (distSq > 225.0D || !mage.hasLineOfSight(target)) {
                mage.getNavigation().moveTo(target, 1.15D);
            } else {
                mage.getNavigation().stop();
                mage.getMoveControl().strafe(0.0F, strafeDir * 0.45F);
            }

            if (mage.spellCooldown <= 0 && distSq <= 484.0D && mage.hasLineOfSight(target)
                    && mage.level() instanceof ServerLevel sl) {
                List<AbstractSpell> pool = mage.getOrInitSpells();
                AbstractSpell chosen = pool.isEmpty() ? null : pool.get(mage.getRandom().nextInt(pool.size()));
                int level = 2 + mage.getRandom().nextInt(2);
                NpcSpellCasterHelper.castSpellAtTarget(sl, mage, target, chosen, level, mage.getGrimoireElement(), mage.spellDamage);
                mage.spellCooldown = 48 + mage.getRandom().nextInt(26);
                mage.setLastAttackGameTime(sl.getGameTime());
            }
        }
    }
}
