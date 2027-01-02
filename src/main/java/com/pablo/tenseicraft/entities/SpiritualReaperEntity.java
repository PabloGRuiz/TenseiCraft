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
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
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

import java.util.EnumSet;
import java.util.UUID;

/**
 * Segador Espiritual errante: recicla las 10 skins de jugador, empuña una Espada Espiritual elemental,
 * caza monstruos, bandidos y forajidos con estilo agresivo y embestidas espirituales.
 * <p>
 * Desde Sub-Teniente del escuadrón de Mirai, el jugador puede reclutar uno gratis (agachado + clic):
 * le sigue para siempre, hasta que lo despide o muere, y ocupa una plaza en su grupo.
 * Clic normal sobre el propio recluta: esperar aquí / seguirme. Agachado + clic dos veces: despedirlo.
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

    /** Marca en el jugador con el UUID de su segador reclutado (máximo uno). */
    public static final String TAG_PLAYER_RECRUIT = "TenseiRecruitedReaper";
    @Nullable private UUID recruiterUuid;
    private boolean waiting;
    private long dismissConfirmUntil;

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

    // --- Reclutamiento ---

    public boolean isRecruited() {
        return recruiterUuid != null;
    }

    @Nullable
    public UUID getRecruiterUUID() {
        return recruiterUuid;
    }

    @Nullable
    public ServerPlayer getRecruiter() {
        if (recruiterUuid == null || this.level().getServer() == null) return null;
        return this.level().getServer().getPlayerList().getPlayer(recruiterUuid);
    }

    public boolean isWaiting() {
        return waiting;
    }

    private void recruit(ServerPlayer player) {
        this.recruiterUuid = player.getUUID();
        this.waiting = false;
        this.setPersistenceRequired();
        this.setTarget(null);
        player.getPersistentData().putUUID(TAG_PLAYER_RECRUIT, this.getUUID());
    }

    private void release() {
        ServerPlayer owner = getRecruiter();
        if (owner != null && owner.getPersistentData().hasUUID(TAG_PLAYER_RECRUIT)
                && this.getUUID().equals(owner.getPersistentData().getUUID(TAG_PLAYER_RECRUIT))) {
            owner.getPersistentData().remove(TAG_PLAYER_RECRUIT);
        }
        this.recruiterUuid = null;
        this.waiting = false;
        this.getNavigation().stop();
        if (this.level().getServer() != null) {
            com.pablo.tenseicraft.party.PartyManager.removeCompanion(this.getUUID(), this.level().getServer());
        }
    }

    /** ¿El segador reclutado por este jugador sigue en pie y cargado? */
    @Nullable
    private static SpiritualReaperEntity currentRecruitOf(ServerPlayer player) {
        if (!player.getPersistentData().hasUUID(TAG_PLAYER_RECRUIT)) return null;
        UUID id = player.getPersistentData().getUUID(TAG_PLAYER_RECRUIT);
        for (ServerLevel level : player.server.getAllLevels()) {
            if (level.getEntity(id) instanceof SpiritualReaperEntity reaper && reaper.isAlive()
                    && player.getUUID().equals(reaper.getRecruiterUUID())) {
                return reaper;
            }
        }
        return null;
    }

    private InteractionResult handleRecruitInteraction(ServerPlayer player) {
        if (player.getUUID().equals(recruiterUuid)) {
            if (player.isShiftKeyDown()) {
                long now = this.level().getGameTime();
                if (now <= dismissConfirmUntil) {
                    release();
                    player.sendSystemMessage(Component.translatable("tenseicraft.reaper_recruit.dismissed", this.getDisplayName()));
                    this.playSound(SoundEvents.VILLAGER_NO, 0.8F, 1.0F);
                } else {
                    dismissConfirmUntil = now + 100L;
                    player.displayClientMessage(Component.translatable("tenseicraft.reaper_recruit.dismiss_confirm"), true);
                }
            } else {
                waiting = !waiting;
                this.getNavigation().stop();
                player.displayClientMessage(Component.translatable(waiting
                        ? "tenseicraft.reaper_recruit.wait" : "tenseicraft.reaper_recruit.follow", this.getDisplayName()), true);
                this.playSound(SoundEvents.ARMOR_EQUIP_IRON.value(), 0.7F, 1.2F);
            }
            return InteractionResult.SUCCESS;
        }
        if (!player.isShiftKeyDown()) return InteractionResult.PASS;
        if (isRecruited()) {
            player.displayClientMessage(Component.translatable("tenseicraft.reaper_recruit.taken"), true);
            return InteractionResult.SUCCESS;
        }
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || !data.hasReceivedSpiritualSword()) {
            return InteractionResult.PASS; // A quien no es Segador le abre la tienda, como siempre
        }
        if (!data.isMiraiSubLieutenant()) {
            player.sendSystemMessage(Component.translatable("tenseicraft.reaper_recruit.need_rank"));
            return InteractionResult.SUCCESS;
        }
        SpiritualReaperEntity current = currentRecruitOf(player);
        if (current != null) {
            player.sendSystemMessage(Component.translatable("tenseicraft.reaper_recruit.already", current.getDisplayName()));
            return InteractionResult.SUCCESS;
        }
        if (!com.pablo.tenseicraft.party.PartyManager.hasRoomForCompanion(player, false)) {
            player.sendSystemMessage(Component.translatable("tenseicraft.party.companion_full",
                    com.pablo.tenseicraft.party.Party.MAX_MEMBERS));
            return InteractionResult.SUCCESS;
        }
        recruit(player);
        com.pablo.tenseicraft.party.PartyManager.addCompanion(player, this, false);
        player.sendSystemMessage(Component.translatable("tenseicraft.reaper_recruit.joined", this.getDisplayName()));
        player.sendSystemMessage(Component.translatable("tenseicraft.reaper_recruit.hint"));
        if (this.level() instanceof ServerLevel sl) {
            sl.sendParticles(net.minecraft.core.particles.ParticleTypes.SOUL_FIRE_FLAME,
                    this.getX(), this.getY() + 1.0, this.getZ(), 25, 0.4, 0.6, 0.4, 0.05);
        }
        this.playSound(SoundEvents.PLAYER_LEVELUP, 0.7F, 1.3F);
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void registerGoals() {
        // Quieto al hablarle, saludo al acercarte y puesto de trabajo
        com.pablo.tenseicraft.entities.ai.NpcSocial.install(this, this.goalSelector);
        this.goalSelector.addGoal(0, new FloatGoal(this));
        // Recluta: retirada táctica con poca vida
        this.goalSelector.addGoal(0, new com.pablo.tenseicraft.entities.ai.CompanionRetreatGoal(this));
        this.goalSelector.addGoal(1, new RpgDuelCombatGoal<>(this, 1.32D));
        this.goalSelector.addGoal(2, new FollowRecruiterGoal(this));
        this.goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, 1.0D) {
            @Override
            public boolean canUse() {
                return !isRecruited() && super.canUse();
            }
        });
        this.goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(5, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(0, new com.pablo.tenseicraft.entities.ai.CompanionTacticalTargetGoal(this));
        this.targetSelector.addGoal(0, new DefendRecruiterGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, OutlawEntity.class, true));
        this.targetSelector.addGoal(4, new NearestAttackableTargetGoal<>(this, BanditEntity.class, true));
        this.targetSelector.addGoal(5, new NearestAttackableTargetGoal<>(this, Monster.class, true));
        this.targetSelector.addGoal(6, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
                player -> {
                    if (player.getUUID().equals(recruiterUuid)) return false;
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

            if (isRecruited()) {
                tickRecruit(sl);
                com.pablo.tenseicraft.entities.ai.CompanionTactics.tickCompanion(this);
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

    private void tickRecruit(ServerLevel sl) {
        LivingEntity target = this.getTarget();
        if (target != null && com.pablo.tenseicraft.party.PartyManager.isAllied(this, target)) {
            this.setTarget(null); // Nunca contra su compañero ni contra el grupo
        }
        if (this.tickCount % 100 != 0) return;
        ServerPlayer owner = getRecruiter();
        if (owner == null) return;
        // Si el jugador reclutó a otro (este no respondía), este vuelve a ser libre
        if (!owner.getPersistentData().hasUUID(TAG_PLAYER_RECRUIT)
                || !this.getUUID().equals(owner.getPersistentData().getUUID(TAG_PLAYER_RECRUIT))) {
            release();
            return;
        }
        if (this.getHealth() < this.getMaxHealth() && target == null) {
            this.heal(2.0F);
        }
    }

    @Override
    public void die(net.minecraft.world.damagesource.DamageSource source) {
        if (!this.level().isClientSide() && isRecruited()) {
            ServerPlayer owner = getRecruiter();
            if (owner != null) {
                owner.sendSystemMessage(Component.translatable("tenseicraft.reaper_recruit.fallen", this.getDisplayName()));
            }
            release();
        }
        super.die(source);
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
        if (recruiterUuid != null) tag.putUUID("RecruiterUUID", recruiterUuid);
        tag.putBoolean("RecruitWaiting", waiting);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("SkinVariant")) setSkinVariant(tag.getInt("SkinVariant"));
        if (tag.contains("ElementId")) setSwordElement(SpiritualSwordItem.BladeElement.byId(tag.getString("ElementId")));
        this.recruiterUuid = tag.hasUUID("RecruiterUUID") ? tag.getUUID("RecruiterUUID") : null;
        this.waiting = tag.getBoolean("RecruitWaiting");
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
            InteractionResult recruitResult = handleRecruitInteraction(serverPlayer);
            if (recruitResult != InteractionResult.PASS) {
                return recruitResult;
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
        return !this.isPersistenceRequired() && !isRecruited();
    }

    /** Sigue a quien lo reclutó; si se queda muy atrás en la misma dimensión, aparece a su lado. */
    private static final class FollowRecruiterGoal extends Goal {
        private final SpiritualReaperEntity reaper;
        private int repath;

        FollowRecruiterGoal(SpiritualReaperEntity reaper) {
            this.reaper = reaper;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Nullable
        private ServerPlayer owner() {
            ServerPlayer owner = reaper.getRecruiter();
            return owner != null && owner.isAlive() && !owner.isSpectator() && com.pablo.tenseicraft.party.CompanionTravel.canFollow(reaper, owner) ? owner : null;
        }

        @Override
        public boolean canUse() {
            if (!reaper.isRecruited() || reaper.isWaiting()) return false;
            ServerPlayer owner = owner();
            if (owner == null) return false;
            double d = reaper.distanceToSqr(owner);
            // En combate solo vuelve si se aleja demasiado del jugador
            return reaper.getTarget() == null ? d > 16.0D : d > 400.0D;
        }

        @Override
        public boolean canContinueToUse() {
            ServerPlayer owner = owner();
            return owner != null && !reaper.isWaiting() && reaper.distanceToSqr(owner) > 9.0D;
        }

        @Override
        public void start() {
            repath = 0;
        }

        @Override
        public void stop() {
            reaper.getNavigation().stop();
        }

        @Override
        public void tick() {
            ServerPlayer owner = owner();
            if (owner == null) return;
            reaper.getLookControl().setLookAt(owner, 10.0F, reaper.getMaxHeadXRot());
            if (reaper.distanceToSqr(owner) > 784.0D) {
                BlockPos at = owner.blockPosition().offset(reaper.getRandom().nextInt(5) - 2, 0, reaper.getRandom().nextInt(5) - 2);
                if (reaper.level().getBlockState(at).isAir() && reaper.level().getBlockState(at.above()).isAir()
                        && !reaper.level().getBlockState(at.below()).isAir()) {
                    reaper.getNavigation().stop();
                    reaper.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, reaper.getYRot(), reaper.getXRot());
                    reaper.setTarget(null);
                }
                return;
            }
            if (--repath <= 0) {
                repath = 10;
                reaper.getNavigation().moveTo(owner, 1.25D);
            }
        }
    }

    /** Ataca a lo que hiere a su compañero o a lo que su compañero ataca. */
    private static final class DefendRecruiterGoal extends TargetGoal {
        private final SpiritualReaperEntity reaper;
        @Nullable private LivingEntity candidate;
        private int lastHurtByStamp;
        private int lastHurtStamp;

        DefendRecruiterGoal(SpiritualReaperEntity reaper) {
            super(reaper, false);
            this.reaper = reaper;
            this.setFlags(EnumSet.of(Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            ServerPlayer owner = reaper.getRecruiter();
            if (owner == null || owner.level() != reaper.level()) return false;
            LivingEntity byMob = owner.getLastHurtByMob();
            if (byMob != null && owner.getLastHurtByMobTimestamp() != lastHurtByStamp
                    && this.canAttack(byMob, TargetingConditions.DEFAULT)
                    && !com.pablo.tenseicraft.party.PartyManager.isAllied(reaper, byMob)) {
                candidate = byMob;
                lastHurtByStamp = owner.getLastHurtByMobTimestamp();
                return true;
            }
            LivingEntity hurt = owner.getLastHurtMob();
            if (hurt != null && owner.getLastHurtMobTimestamp() != lastHurtStamp
                    && this.canAttack(hurt, TargetingConditions.DEFAULT)
                    && !com.pablo.tenseicraft.party.PartyManager.isAllied(reaper, hurt)) {
                candidate = hurt;
                lastHurtStamp = owner.getLastHurtMobTimestamp();
                return true;
            }
            return false;
        }

        @Override
        public void start() {
            this.mob.setTarget(candidate);
            super.start();
        }
    }

    public static boolean checkReaperSpawnRules(EntityType<SpiritualReaperEntity> type, ServerLevelAccessor level,
                                                MobSpawnType spawnType, BlockPos pos, RandomSource random) {
        return TownswomanNpcEntity.checkTownswomanSpawnRules(
                (EntityType) type, level, spawnType, pos, random);
    }
}
