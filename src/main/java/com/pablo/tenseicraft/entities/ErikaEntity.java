package com.pablo.tenseicraft.entities;

import com.pablo.tenseicraft.court.CourtProgress;
import com.pablo.tenseicraft.court.CourtProgress.DuelKind;
import com.pablo.tenseicraft.court.ErikaDuelManager;
import com.pablo.tenseicraft.court.ErikaWorldData;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.entities.ai.RpgCombatDuelist;
import com.pablo.tenseicraft.entities.ai.TelegraphedAttack;
import com.pablo.tenseicraft.guild.GuildScaling;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.network.OpenNpcDialoguePayload;
import com.pablo.tenseicraft.network.NpcDialogueActionPayload;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import com.pablo.tenseicraft.party.PartyManager;
import com.pablo.tenseicraft.quests.PlayerQuestData;
import net.minecraft.world.entity.Pose;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.HashMap;
import java.util.Map;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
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
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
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
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/**
 * Erika, Caballera Mágica de la Corte: noble, orgullosa y rival del jugador. Pasea por Ciudad Vega, ignora a quien no
 * pertenece a la Corte y desafía a duelo en momentos concretos de la trama (ver {@link CourtProgress.DuelKind}).
 * <p>
 * Sus duelos no se pueden perder ni ganar a muerte: quien caería queda a 1 de vida y el duelo termina. Fuera de un
 * duelo no se la puede herir. Hay una sola Erika por mundo; su elemento y su rango los guarda {@link ErikaWorldData}.
 */
public class ErikaEntity extends PathfinderMob implements RpgCombatDuelist, GrimoireBearer, StoryCompanion {

    public static final int STATE_IDLE = 0;
    public static final int STATE_CHALLENGE = 1;
    public static final int STATE_FIGHT = 2;
    public static final int STATE_RECOVER = 3;
    /** Despertar antimagia: su último hechizo se deshace y aparece el grimorio del rival (cinemática). */
    public static final int STATE_AWAKEN = 4;

    /** Duración de la cinemática del despertar antes del diálogo. */
    public static final int AWAKEN_TICKS = 130;
    /** Ticks restantes en que las partículas negras anulan su hechizo. */
    public static final int AWAKEN_NULLIFY_TICK = 88;
    /** Ticks restantes en que la cámara pasa a mirar de frente al jugador (hasta {@link #AWAKEN_BACK_TICK}). */
    public static final int AWAKEN_FRONT_TICK = 76;
    /** Ticks restantes en que se invoca el grimorio antimagia. */
    public static final int AWAKEN_BOOK_TICK = 64;
    /** Ticks restantes en que la cámara vuelve a Erika, sorprendida. */
    public static final int AWAKEN_BACK_TICK = 30;
    /** Vida (fracción) a la que cualquiera de los dos dispara el despertar en el primer duelo. */
    private static final float AWAKEN_HEALTH_FRACTION = 0.4F;

    public static final int CHALLENGE_TICKS = 120;
    /** Momento de la cinemática en que libera su grimorio (ticks restantes). */
    public static final int GRIMOIRE_RELEASE_TICK = 45;
    private static final int FIGHT_TIMEOUT_TICKS = 20 * 60 * 5;
    private static final double MAX_DUEL_DISTANCE = 40.0D;
    private static final int HOME_RADIUS = 36;

    private static final EntityDataAccessor<String> DATA_ELEMENT_ID =
            SynchedEntityData.defineId(ErikaEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> DATA_STATE =
            SynchedEntityData.defineId(ErikaEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_CINE_TICKS =
            SynchedEntityData.defineId(ErikaEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_DUEL_TARGET_ID =
            SynchedEntityData.defineId(ErikaEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_DUEL_KIND =
            SynchedEntityData.defineId(ErikaEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_MANA_ZONE =
            SynchedEntityData.defineId(ErikaEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_COMBAT_COMBO =
            SynchedEntityData.defineId(ErikaEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_IS_PARRYING =
            SynchedEntityData.defineId(ErikaEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_DOWNED =
            SynchedEntityData.defineId(ErikaEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_REVIVE_TICKS =
            SynchedEntityData.defineId(ErikaEntity.class, EntityDataSerializers.INT);

    // Afinidad y compañero de historia
    private final Map<UUID, Integer> affinityMap = new HashMap<>();
    private final Map<UUID, Long> lastChatTickMap = new HashMap<>();
    @Nullable
    private UUID companionOwnerUuid;
    private int downedCount = 0;
    private int multiplayerTicksRemaining = RECRUIT_MULTIPLAYER_TICKS;

    private final ServerBossEvent bossEvent = (ServerBossEvent) new ServerBossEvent(
            Component.literal("Erika"), BossEvent.BossBarColor.WHITE, BossEvent.BossBarOverlay.NOTCHED_10
    ).setDarkenScreen(false);

    private final TelegraphedAttack telegraph = new TelegraphedAttack(this);
    @Nullable
    private UUID duelTarget;
    private DuelKind duelKind = DuelKind.NONE;
    private ThreatLevel duelTier = ThreatLevel.C;
    private int fightTicks;
    private int recoverTicks;
    private int challengeCooldown = 100;
    private int spellCooldown = 40;
    private int meleeCooldown = 0;
    private int dashCooldown = 100;
    private long lastAttackGameTime;
    private int parryTicks;
    private List<AbstractSpell> spellPool = List.of();
    @Nullable
    private BlockPos home;

    public ErikaEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        this.xpReward = 0;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 320.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.31D)
                .add(Attributes.ATTACK_DAMAGE, 9.0D)
                .add(Attributes.ARMOR, 8.0D)
                .add(Attributes.ARMOR_TOUGHNESS, 3.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.5D)
                .add(Attributes.FOLLOW_RANGE, 48.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ELEMENT_ID, SpiritualSwordItem.BladeElement.IGNIS.getId());
        builder.define(DATA_STATE, STATE_IDLE);
        builder.define(DATA_CINE_TICKS, 0);
        builder.define(DATA_DUEL_TARGET_ID, -1);
        builder.define(DATA_DUEL_KIND, 0);
        builder.define(DATA_MANA_ZONE, false);
        builder.define(DATA_COMBAT_COMBO, 0);
        builder.define(DATA_IS_PARRYING, false);
        builder.define(DATA_DOWNED, false);
        builder.define(DATA_REVIVE_TICKS, 0);
    }

    // =========================================================================
    // StoryCompanion (afinidad, reclutamiento, estado caído y reanimación)
    // =========================================================================

    @Override
    public int getAffinity(Player player) {
        return player == null ? 0 : affinityMap.getOrDefault(player.getUUID(), 0);
    }

    @Override
    public void addAffinity(Player player, int delta) {
        if (player == null) return;
        int cur = affinityMap.getOrDefault(player.getUUID(), 0);
        affinityMap.put(player.getUUID(), Math.max(0, Math.min(100, cur + delta)));
    }

    @Override
    public boolean canChatDaily(Player player) {
        if (player == null) return false;
        long now = this.level().getGameTime();
        long last = lastChatTickMap.getOrDefault(player.getUUID(), -CHAT_COOLDOWN_TICKS);
        return (now - last) >= CHAT_COOLDOWN_TICKS;
    }

    @Override
    public void recordChatDaily(Player player) {
        if (player != null) {
            lastChatTickMap.put(player.getUUID(), this.level().getGameTime());
        }
    }

    @Nullable
    @Override
    public UUID getCompanionOwnerUuid() {
        return companionOwnerUuid;
    }

    @Override
    public boolean isDowned() {
        return this.entityData.get(DATA_DOWNED);
    }

    @Override
    public void setDowned(boolean downed) {
        this.entityData.set(DATA_DOWNED, downed);
    }

    @Override
    public int getReviveProgressTicks() {
        return this.entityData.get(DATA_REVIVE_TICKS);
    }

    @Override
    public void setReviveProgressTicks(int ticks) {
        this.entityData.set(DATA_REVIVE_TICKS, Math.max(0, Math.min(REVIVE_DURATION_TICKS, ticks)));
    }

    @Override
    public int getDownedCount() {
        return this.downedCount;
    }

    @Override
    public void setDownedCount(int count) {
        this.downedCount = Math.max(0, count);
    }

    @Override
    public int getMultiplayerTicksRemaining() {
        return this.multiplayerTicksRemaining;
    }

    @Override
    public void setMultiplayerTicksRemaining(int ticks) {
        this.multiplayerTicksRemaining = Math.max(0, ticks);
    }

    @Override
    public AdventurerRank getStoryRank() {
        if (this.level() instanceof ServerLevel sl) {
            int stage = ErikaWorldData.get(sl).getStage();
            return stage >= ErikaWorldData.STAGE_INTERMEDIATE ? AdventurerRank.A : AdventurerRank.C;
        }
        return AdventurerRank.C;
    }

    @Override
    public boolean recruitCompanion(ServerPlayer player) {
        if (isDueling()) return false;
        if (getAffinity(player) < RECRUIT_AFFINITY_THRESHOLD) return false;
        if (isRecruitedCompanion() && !isRecruitedBy(player)) return false;
        if (!isRecruitedBy(player) && !PartyManager.hasRoomForCompanion(player, false)) return false;

        this.companionOwnerUuid = player.getUUID();
        this.downedCount = 0;
        this.multiplayerTicksRemaining = RECRUIT_MULTIPLAYER_TICKS;
        this.clearRestriction();
        this.setDowned(false);
        this.setReviveProgressTicks(0);
        this.setHealth(this.getMaxHealth());
        PartyManager.addCompanion(player, this, false);
        return true;
    }

    @Override
    public void dismissCompanion(@Nullable ServerPlayer player) {
        if (this.companionOwnerUuid != null && this.level().getServer() != null) {
            PartyManager.removeCompanion(this.getUUID(), this.level().getServer());
        }
        this.companionOwnerUuid = null;
        this.setTarget(null);
        this.setDowned(false);
        this.setReviveProgressTicks(0);
        this.setPose(Pose.STANDING);
    }

    public void openDialogue(ServerPlayer sp, @Nullable String overrideDialogue) {
        PlayerRpgData rpg = sp.getData(ModAttachments.PLAYER_RPG_DATA);
        PlayerQuestData qd = sp.getData(ModAttachments.PLAYER_QUEST_DATA);
        String dialogue = overrideDialogue;
        if (dialogue == null || dialogue.isEmpty()) {
            dialogue = ErikaDuelManager.idleLine(sp, rpg, qd).getString();
        }
        PacketDistributor.sendToPlayer(sp, new OpenNpcDialoguePayload(
                this.getId(),
                "Erika",
                "erika",
                0,
                getStoryRank().getIndex(),
                getAffinity(sp),
                isRecruitedCompanion(),
                isRecruitedBy(sp),
                0L,
                false,
                0,
                false,
                0,
                false,
                0,
                false,
                dialogue
        ));
    }

    // =========================================================================
    // Estado sincronizado (la cinemática del cliente lo lee)
    // =========================================================================

    public int getState() {
        return this.entityData.get(DATA_STATE);
    }

    private void setState(int state) {
        this.entityData.set(DATA_STATE, state);
    }

    public boolean isInChallengeCinematic() {
        return getState() == STATE_CHALLENGE;
    }

    public int getCinematicTicks() {
        return this.entityData.get(DATA_CINE_TICKS);
    }

    public int getDuelTargetEntityId() {
        return this.entityData.get(DATA_DUEL_TARGET_ID);
    }

    public DuelKind getDuelKind() {
        return DuelKind.byOrdinal(this.entityData.get(DATA_DUEL_KIND));
    }

    public boolean isManaZoneActive() {
        return this.entityData.get(DATA_MANA_ZONE);
    }

    public boolean isDueling() {
        int s = getState();
        return s == STATE_CHALLENGE || s == STATE_FIGHT || s == STATE_AWAKEN;
    }

    public boolean isInAwakeningCinematic() {
        return getState() == STATE_AWAKEN;
    }

    public boolean isDuelingWith(Player player) {
        return isDueling() && duelTarget != null && duelTarget.equals(player.getUUID());
    }

    @Override
    public SpiritualSwordItem.BladeElement getGrimoireElement() {
        SpiritualSwordItem.BladeElement parsed = SpiritualSwordItem.BladeElement.byId(this.entityData.get(DATA_ELEMENT_ID));
        return (parsed != null && parsed != SpiritualSwordItem.BladeElement.NONE) ? parsed : SpiritualSwordItem.BladeElement.IGNIS;
    }

    private void applyElement(SpiritualSwordItem.BladeElement element) {
        if (element == null || element == SpiritualSwordItem.BladeElement.NONE) return;
        boolean changed = !element.getId().equals(this.entityData.get(DATA_ELEMENT_ID));
        this.entityData.set(DATA_ELEMENT_ID, element.getId());
        if (changed || this.getMainHandItem().isEmpty()) {
            this.setItemSlot(EquipmentSlot.MAINHAND,
                    NpcSpellCasterHelper.createSpiritualSwordStack(element, this.getRandom(), false, "Erika"));
            this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
            this.spellPool = List.of();
        }
    }

    /** Su grimorio solo flota cuando lo libera para combatir. */
    @Override
    public boolean isGrimoireFloatingActive() {
        int s = getState();
        return this.isAlive() && (s == STATE_FIGHT || s == STATE_AWAKEN
                || (s == STATE_CHALLENGE && getCinematicTicks() <= GRIMOIRE_RELEASE_TICK));
    }

    @Override
    public int getSkinVariant() {
        return 0;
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
    public boolean isCombatSuspended() {
        return getState() != STATE_FIGHT;
    }

    public void setHome(BlockPos pos) {
        this.home = pos.immutable();
        this.restrictTo(this.home, HOME_RADIUS);
    }

    // =========================================================================
    // IA
    // =========================================================================

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new HoldStillGoal(this));
        this.goalSelector.addGoal(2, new DuelGoal(this));
        this.goalSelector.addGoal(4, new WaterAvoidingRandomStrollGoal(this, 0.75D) {
            @Override
            public boolean canUse() {
                return ErikaEntity.this.getState() == STATE_IDLE && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return ErikaEntity.this.getState() == STATE_IDLE && super.canContinueToUse();
            }
        });
        this.goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 10.0F));
        this.goalSelector.addGoal(6, new RandomLookAroundGoal(this));
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        MobSpawnType reason, @Nullable SpawnGroupData spawnData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, spawnData);
        this.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModItems.NOBLE_MAGIC_KNIGHT_MANTLE.get()));
        this.setDropChance(EquipmentSlot.CHEST, 0.0F);
        this.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(ModItems.COURT_GRIMOIRE.get()));
        this.setDropChance(EquipmentSlot.OFFHAND, 0.0F);
        if (level instanceof ServerLevel sl) {
            syncWithWorld(sl);
        } else if (level.getLevel() instanceof ServerLevel sl) {
            syncWithWorld(sl);
        }
        if (this.home == null) setHome(this.blockPosition());
        return data;
    }

    /** Toma el elemento y el rango que Erika tiene en este mundo. */
    private void syncWithWorld(ServerLevel sl) {
        ErikaWorldData world = ErikaWorldData.get(sl);
        applyElement(world.getElement(sl));
        if (!isDueling()) {
            applyStageIdentity(world.getStage());
        }
    }

    private void applyStageIdentity(int stage) {
        ThreatLevel threat = stage >= ErikaWorldData.STAGE_INTERMEDIATE ? ThreatLevel.A : ThreatLevel.C;
        ThreatLevel.fixThreat(this, threat);
        Component title = Component.translatable(stage >= ErikaWorldData.STAGE_INTERMEDIATE
                ? "tenseicraft.erika.title.intermediate" : "tenseicraft.erika.title.inferior");
        this.setCustomName(Component.literal("Erika ").withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD)
                .append(Component.literal("· ").withStyle(ChatFormatting.DARK_GRAY))
                .append(title.copy().withStyle(ChatFormatting.GRAY)));
        this.setCustomNameVisible(true);
    }

    // =========================================================================
    // Duelo
    // =========================================================================

    /** Erika corta el paso al jugador y lo reta. */
    public void beginChallenge(ServerPlayer player, DuelKind kind) {
        if (isDueling() || kind == DuelKind.NONE || !(this.level() instanceof ServerLevel sl)) return;
        ErikaWorldData world = ErikaWorldData.get(sl);
        // El primer duelo de un rechazado es contra la Erika que hay en el mundo: si ya es Intermedia, es mucho más dura
        this.duelTier = (kind == DuelKind.ASCENSION
                || (kind != DuelKind.COURT && world.getStage() >= ErikaWorldData.STAGE_INTERMEDIATE))
                ? ThreatLevel.A : ThreatLevel.C;
        this.duelTarget = player.getUUID();
        this.duelKind = kind;
        this.fightTicks = 0;
        this.entityData.set(DATA_DUEL_TARGET_ID, player.getId());
        this.entityData.set(DATA_DUEL_KIND, kind.ordinal());
        this.entityData.set(DATA_MANA_ZONE, false);
        this.entityData.set(DATA_CINE_TICKS, CHALLENGE_TICKS);
        setState(STATE_CHALLENGE);
        this.getNavigation().stop();
        this.setTarget(null);
        configureDuelStats();
        ErikaDuelManager.markDueling(player, true);

        this.getLookControl().setLookAt(player, 60.0F, 60.0F);
        sl.playSound(null, this.blockPosition(), SoundEvents.ARMOR_EQUIP_NETHERITE.value(), SoundSource.NEUTRAL, 1.0F, 1.1F);
        String introKey = switch (kind) {
            case ENTRY -> {
                PlayerRpgData r = player.getData(ModAttachments.PLAYER_RPG_DATA);
                yield (r != null && !r.isAntiMagicMage() && r.hasSpecialGrimoire())
                        ? "tenseicraft.erika.challenge.entry_special" : "tenseicraft.erika.challenge.entry";
            }
            case ASCENSION -> "tenseicraft.erika.challenge.ascension";
            case COURT -> "tenseicraft.erika.challenge.court";
            default -> "tenseicraft.erika.challenge.entry";
        };
        player.sendSystemMessage(Component.translatable(introKey, player.getName()));
    }

    private void configureDuelStats() {
        double hp;
        double dmg;
        double armor;
        if (duelTier == ThreatLevel.A) {
            hp = 1100.0D; dmg = 19.0D; armor = 16.0D;
        } else {
            hp = 320.0D; dmg = 9.0D; armor = 8.0D;
        }
        GuildScaling.setTrueMaxHealth(this, hp);
        GuildScaling.setTrueAttackDamage(this, dmg);
        var armorInst = this.getAttribute(Attributes.ARMOR);
        if (armorInst != null) armorInst.setBaseValue(armor);
        ThreatLevel.fixThreat(this, duelTier);
        this.setHealth(this.getMaxHealth());

        Component bar = Component.literal("Erika ").withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD)
                .append(duelTier.getBadge());
        this.bossEvent.setName(bar);
        this.bossEvent.setColor(duelTier == ThreatLevel.A ? BossEvent.BossBarColor.PINK : BossEvent.BossBarColor.WHITE);
        this.bossEvent.setProgress(1.0F);
    }

    private float spellDamage() {
        float base = duelTier == ThreatLevel.A ? 20.0F : 10.5F;
        return isManaZoneActive() ? base * 1.3F : base;
    }

    @Nullable
    private ServerPlayer duelPlayer() {
        if (duelTarget == null || !(this.level() instanceof ServerLevel sl)) return null;
        return sl.getServer().getPlayerList().getPlayer(duelTarget);
    }

    private void releaseGrimoire(ServerLevel sl) {
        int rgb = elementRgb();
        SpawnVfx3dPayload.sendMagicCircle(sl, getX(), getY() + 0.05, getZ(), 0.0F, 90.0F, rgb, 3.2F, 50);
        SpawnVfx3dPayload.sendShockwave(sl, getX(), getY() + 0.2, getZ(), rgb, 4.0F, 24);
        sl.sendParticles(ParticleTypes.ENCHANT, getX(), getY() + 1.4, getZ(), 70, 0.6, 0.8, 0.6, 0.5);
        sl.playSound(null, this.blockPosition(), SoundEvents.EVOKER_PREPARE_ATTACK, SoundSource.HOSTILE, 1.2F, 1.3F);
        sl.playSound(null, this.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.HOSTILE, 1.5F, 0.7F);
        ensureFloatingGrimoire(sl);
    }

    private void startFight(ServerPlayer player) {
        setState(STATE_FIGHT);
        this.entityData.set(DATA_CINE_TICKS, 0);
        this.setTarget(player);
        this.bossEvent.addPlayer(player);
        this.spellCooldown = 30;
        this.meleeCooldown = 10;
        player.sendSystemMessage(Component.translatable("tenseicraft.erika.duel.start"));
    }

    private void activateManaZone(ServerLevel sl, @Nullable ServerPlayer player) {
        this.entityData.set(DATA_MANA_ZONE, true);
        int rgb = elementRgb();
        SpawnVfx3dPayload.sendDomainDome(sl, getX(), getY(), getZ(), rgb, 5.0F, 60);
        SpawnVfx3dPayload.sendShockwave(sl, getX(), getY() + 0.2, getZ(), rgb, 6.0F, 30);
        sl.playSound(null, this.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 1.4F, 1.4F);
        this.heal(this.getMaxHealth() * 0.05F);
        if (player != null) {
            player.sendSystemMessage(Component.translatable("tenseicraft.erika.duel.mana_zone"));
        }
    }

    /** Fin del duelo: quien iba a caer queda a 1 de vida. */
    public void finishDuel(boolean playerWon) {
        if (!isDueling()) return;
        ServerPlayer player = duelPlayer();
        DuelKind kind = this.duelKind;
        endDuelState();
        setState(STATE_RECOVER);
        this.recoverTicks = 80;
        if (player != null) {
            player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 160, 1));
            ErikaDuelManager.onDuelFinished(player, this, kind, playerWon);
        }
    }

    /** El duelo se interrumpe sin resultado (huida, desconexión, muerte por otra causa...). Sigue pendiente. */
    public void cancelDuel(boolean notify) {
        if (!isDueling()) return;
        ServerPlayer player = duelPlayer();
        boolean courtTrial = this.duelKind == DuelKind.COURT;
        endDuelState();
        setState(STATE_IDLE);
        this.setHealth(this.getMaxHealth());
        this.challengeCooldown = 600;
        if (player != null && notify) {
            player.sendSystemMessage(Component.translatable(courtTrial
                    ? "tenseicraft.court.knight_duel.interrupted" : "tenseicraft.erika.duel.interrupted"));
        }
    }

    private void endDuelState() {
        ServerPlayer player = duelPlayer();
        if (player != null) ErikaDuelManager.markDueling(player, false);
        this.bossEvent.removeAllPlayers();
        this.telegraph.cancel();
        this.setTarget(null);
        this.getNavigation().stop();
        this.duelTarget = null;
        this.duelKind = DuelKind.NONE;
        this.entityData.set(DATA_DUEL_TARGET_ID, -1);
        this.entityData.set(DATA_DUEL_KIND, 0);
        this.entityData.set(DATA_CINE_TICKS, 0);
        this.entityData.set(DATA_MANA_ZONE, false);
    }

    public boolean canChallengeNow() {
        return getState() == STATE_IDLE && challengeCooldown <= 0 && this.isAlive();
    }

    // =========================================================================
    // Tick
    // =========================================================================

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel sl)) return;

        if (this.tickCount == 1 || this.tickCount % 200 == 0) {
            syncWithWorld(sl);
            if (!isRecruitedCompanion() && this.home != null && !this.hasRestriction()) {
                this.restrictTo(this.home, HOME_RADIUS);
            }
        }
        if (this.parryTicks > 0 && --this.parryTicks <= 0) setBlockingOrParrying(false);
        if (this.challengeCooldown > 0) this.challengeCooldown--;

        if (getState() == STATE_IDLE) {
            if (isDowned()) {
                StoryCompanion.tickDownedRevive(this, this, this::setReviveProgressTicks, () -> this.setDowned(false));
                return;
            }
            if (isRecruitedCompanion()) {
                StoryCompanion.tickMultiplayerDuration(this, this);
                if (!isRecruitedCompanion()) return;
                StoryCompanion.tickCompanionFollowAndTarget(this, this);
                this.telegraph.tick();
                if (this.spellCooldown > 0) this.spellCooldown--;
                if (this.meleeCooldown > 0) this.meleeCooldown--;
                if (this.dashCooldown > 0) this.dashCooldown--;
                if (this.tickCount % 40 == 0) ensureFloatingGrimoire(sl);
                return;
            }
        }

        switch (getState()) {
            case STATE_CHALLENGE -> tickChallenge(sl);
            case STATE_FIGHT -> tickFight(sl);
            case STATE_AWAKEN -> tickAwaken(sl);
            case STATE_RECOVER -> {
                this.getNavigation().stop();
                if (--this.recoverTicks <= 0) {
                    this.setHealth(this.getMaxHealth());
                    setState(STATE_IDLE);
                    this.challengeCooldown = 400;
                    syncWithWorld(sl);
                }
            }
            default -> {
            }
        }
    }

    private void tickChallenge(ServerLevel sl) {
        ServerPlayer player = duelPlayer();
        if (!isValidOpponent(player)) {
            cancelDuel(player != null);
            return;
        }
        this.getNavigation().stop();
        this.getLookControl().setLookAt(player, 60.0F, 60.0F);
        int ticks = getCinematicTicks() - 1;
        this.entityData.set(DATA_CINE_TICKS, Math.max(0, ticks));
        if (ticks == GRIMOIRE_RELEASE_TICK) {
            releaseGrimoire(sl);
        } else if (ticks < GRIMOIRE_RELEASE_TICK && ticks % 6 == 0) {
            sl.sendParticles(ParticleTypes.ENCHANT, getX(), getY() + 1.2, getZ(), 6, 0.4, 0.5, 0.4, 0.3);
        }
        if (ticks <= 0) {
            startFight(player);
        }
    }

    private void tickFight(ServerLevel sl) {
        ServerPlayer player = duelPlayer();
        if (!isValidOpponent(player) || ++this.fightTicks > FIGHT_TIMEOUT_TICKS) {
            cancelDuel(player != null);
            return;
        }
        if (this.getTarget() != player) this.setTarget(player);
        this.bossEvent.setProgress(this.getHealth() / Math.max(1.0F, this.getMaxHealth()));
        this.telegraph.tick();
        if (this.spellCooldown > 0) this.spellCooldown--;
        if (this.meleeCooldown > 0) this.meleeCooldown--;
        if (this.dashCooldown > 0) this.dashCooldown--;

        if (shouldAwaken(player)) {
            startAwakening(sl, player);
            return;
        }
        if (!isManaZoneActive() && this.getHealth() < this.getMaxHealth() * 0.5F) {
            activateManaZone(sl, player);
        }
        if (isManaZoneActive() && this.tickCount % 8 == 0) {
            sl.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 1.0, getZ(), 3, 0.6, 0.8, 0.6, 0.02);
        }
        if (this.tickCount % 40 == 0) ensureFloatingGrimoire(sl);
    }

    // =========================================================================
    // Despertar antimagia (primer duelo de un rechazado)
    // =========================================================================

    /** ¿El duelo de entrada de un antimagia llegó a su clímax? */
    public boolean shouldAwaken(@Nullable ServerPlayer player) {
        if (player == null || getState() != STATE_FIGHT || this.duelKind != DuelKind.ENTRY) return false;
        PlayerRpgData rpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (rpg == null || !rpg.isAntiMagicMage() || rpg.hasCourtGrimoire()) return false;
        return this.getHealth() <= this.getMaxHealth() * AWAKEN_HEALTH_FRACTION
                || player.getHealth() <= player.getMaxHealth() * AWAKEN_HEALTH_FRACTION;
    }

    /** Detiene el combate y arranca la cinemática: Erika lanza un último hechizo que nunca llega. */
    public void startAwakening(ServerLevel sl, ServerPlayer player) {
        if (getState() != STATE_FIGHT) return;
        setState(STATE_AWAKEN);
        this.entityData.set(DATA_CINE_TICKS, AWAKEN_TICKS);
        this.telegraph.cancel();
        this.setTarget(null);
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        this.bossEvent.removeAllPlayers();
        // Que ninguno de los dos quede al borde: la escena no se puede perder
        if (player.getHealth() < 2.0F) player.setHealth(2.0F);
        player.setDeltaMovement(Vec3.ZERO);
        player.hurtMarked = true;
        // Separación mínima para que el hechizo tenga recorrido y la cámara encuadre bien
        Vec3 away = this.position().subtract(player.position()).multiply(1, 0, 1);
        if (away.lengthSqr() < 25.0D && away.lengthSqr() > 1.0E-4) {
            Vec3 spot = player.position().add(away.normalize().scale(5.5D));
            if (sl.noCollision(this, this.getBoundingBox().move(spot.subtract(this.position())))) {
                this.teleportTo(spot.x, this.getY(), spot.z);
            }
        }
        this.getLookControl().setLookAt(player, 90.0F, 90.0F);
    }

    private void tickAwaken(ServerLevel sl) {
        ServerPlayer player = duelPlayer();
        if (player == null || !player.isAlive() || player.level() != this.level()) {
            cancelDuel(false);
            return;
        }
        this.getNavigation().stop();
        this.getLookControl().setLookAt(player, 90.0F, 90.0F);
        this.lookAt(player, 90.0F, 90.0F);
        int ticks = getCinematicTicks();
        if (ticks <= 0) return; // esperando a que el jugador cierre el diálogo
        ticks--;
        this.entityData.set(DATA_CINE_TICKS, ticks);
        int rgb = elementRgb();

        if (ticks == AWAKEN_TICKS - 1 || ticks == AWAKEN_TICKS - 21) {
            // El último hechizo: círculo tras la espalda y sello frente a ella
            SpawnVfx3dPayload.sendMagicCircle(sl, getX(), getY() + 0.08D, getZ(), getYRot(), 0.0F, rgb, 2.8F, 26);
            SpawnVfx3dPayload.sendCastSeal(sl, getX(), getEyeY() - 0.12D, getZ(), getYRot(), 0.0F, rgb, 1.3F, 24);
            this.swing(InteractionHand.OFF_HAND, true);
            sl.playSound(null, this.blockPosition(), SoundEvents.EVOKER_PREPARE_ATTACK, SoundSource.HOSTILE, 1.2F, 1.2F);
        } else if (ticks > AWAKEN_NULLIFY_TICK && ticks % 3 == 0) {
            sl.sendParticles(ParticleTypes.ENCHANT, getX(), getY() + 1.3, getZ(), 8, 0.6, 0.7, 0.6, 0.6);
        }
        if (ticks > AWAKEN_NULLIFY_TICK && ticks <= AWAKEN_NULLIFY_TICK + 12) {
            // Las partículas negras brotan del jugador y avanzan hacia el hechizo
            Vec3 from = player.position().add(0, 1.1D, 0);
            Vec3 to = this.position().add(0, 1.3D, 0);
            float k = 1.0F - (ticks - AWAKEN_NULLIFY_TICK) / 12.0F;
            Vec3 at = from.lerp(to, k);
            sl.sendParticles(ParticleTypes.SQUID_INK, at.x, at.y, at.z, 10, 0.25, 0.25, 0.25, 0.02);
            sl.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, 4, 0.2, 0.2, 0.2, 0.01);
        }
        if (ticks == AWAKEN_NULLIFY_TICK) {
            SpawnVfx3dPayload.sendSpellNullify(sl, getX(), getY() + 1.2D, getZ(), 2.6F, 30);
            sl.sendParticles(ParticleTypes.SQUID_INK, getX(), getY() + 1.2, getZ(), 60, 0.8, 0.9, 0.8, 0.08);
            sl.playSound(null, this.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 1.4F, 0.6F);
            sl.playSound(null, this.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 0.45F, 1.7F);
        }
        if (ticks == AWAKEN_BOOK_TICK) {
            // El grimorio sin magia aparece frente al jugador
            PlayerRpgData rpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (rpg != null && !rpg.hasCourtGrimoire()) {
                NpcDialogueActionPayload.grantAntiMagicGrimoire(player, rpg, null, false);
            }
            com.pablo.tenseicraft.network.SummonGrimoirePayload.summon(player);
            sl.sendParticles(ParticleTypes.SQUID_INK, player.getX(), player.getY() + 1.0, player.getZ(), 50, 0.6, 0.8, 0.6, 0.05);
            SpawnVfx3dPayload.sendShockwave(sl, player.getX(), player.getY() + 0.1D, player.getZ(), 0x111114, 4.0F, 24);
        }
        if (ticks == 0) {
            ErikaDuelManager.openAwakeningDialogue(player, this);
        }
    }

    /** Tras el diálogo: Erika reconoce el talento del rival y se retira. */
    public void finishAwakening() {
        if (getState() != STATE_AWAKEN) return;
        ServerPlayer player = duelPlayer();
        endDuelState();
        setState(STATE_RECOVER);
        this.recoverTicks = 40;
        if (player != null) {
            player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 160, 1));
            ErikaDuelManager.onAwakeningFinished(player, this);
        }
        if (this.home != null) {
            this.getNavigation().moveTo(this.home.getX() + 0.5, this.home.getY(), this.home.getZ() + 0.5, 1.0D);
        }
    }

    private boolean isValidOpponent(@Nullable ServerPlayer player) {
        return player != null && player.isAlive() && !player.isSpectator()
                && player.level() == this.level()
                && player.distanceToSqr(this) <= MAX_DUEL_DISTANCE * MAX_DUEL_DISTANCE;
    }

    private int elementRgb() {
        Integer c = getGrimoireElement().getColor().getColor();
        return c != null ? c : 0xFFFFFF;
    }

    private void ensureFloatingGrimoire(ServerLevel sl) {
        AABB search = this.getBoundingBox().inflate(5.0D);
        List<GrimoireEntity> nearby = sl.getEntitiesOfClass(GrimoireEntity.class, search,
                g -> this.getUUID().equals(g.getOwnerUUID()));
        if (nearby.isEmpty()) {
            sl.addFreshEntity(new GrimoireEntity(sl, this, getGrimoireElement()));
        }
    }

    private List<AbstractSpell> spells() {
        if (this.spellPool == null || this.spellPool.isEmpty()) {
            this.spellPool = NpcSpellCasterHelper.buildSpellPoolForElement(getGrimoireElement(), this.getRandom(), 4);
        }
        return this.spellPool;
    }

    // =========================================================================
    // Daño e interacción
    // =========================================================================

    /** Fuera de un duelo es intocable salvo si acompaña como StoryCompanion (cae a 1 HP al borde de morir). */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.level().isClientSide() || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurt(source, amount);
        }
        if (isDowned()) return false;
        if (getState() == STATE_FIGHT) {
            Entity attacker = source.getEntity();
            if (attacker == null || duelTarget == null || !duelTarget.equals(attacker.getUUID())) return false;
            return super.hurt(source, amount);
        }
        if (isRecruitedCompanion()) {
            if (source.getEntity() != null && PartyManager.isAllied(this, source.getEntity())) return false;
            if (this.getHealth() - amount <= 1.0F) {
                StoryCompanion.enterDownedState(this, this, () -> setDowned(true));
                return false;
            }
            return super.hurt(source, amount);
        }
        return false;
    }

    @Override
    public boolean isPushable() {
        return (getState() == STATE_FIGHT || isRecruitedCompanion()) && !isDowned() && super.isPushable();
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (isDowned()) return InteractionResult.PASS;
        if (!this.level().isClientSide() && player instanceof ServerPlayer sp && getState() == STATE_IDLE) {
            PlayerRpgData rpg = sp.getData(ModAttachments.PLAYER_RPG_DATA);
            PlayerQuestData qd = sp.getData(ModAttachments.PLAYER_QUEST_DATA);
            DuelKind pending = CourtProgress.pendingDuel(rpg, qd);
            if (!isRecruitedCompanion() && pending != DuelKind.NONE && !ErikaDuelManager.isDueling(sp)) {
                beginChallenge(sp, pending);
            } else {
                boolean canTalk = isRecruitedBy(sp)
                        || getAffinity(sp) > 0
                        || (rpg != null && rpg.hasCourtGrimoire())
                        || (qd != null && (qd.isQuestActive(CourtProgress.Q_ERIKA_TRIAL)
                            || qd.isQuestActive(CourtProgress.Q_ERIKA_SPECIAL_TRIAL)));
                if (!canTalk) {
                    sp.sendSystemMessage(Component.translatable("tenseicraft.story_companion.ignoring", "Erika")
                            .withStyle(ChatFormatting.GRAY));
                    return InteractionResult.SUCCESS;
                }
                sp.serverLevel().playSound(null, this.getX(), this.getY(), this.getZ(),
                        SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 0.8F, 1.15F);
                openDialogue(sp, null);
            }
        }
        return InteractionResult.sidedSuccess(this.level().isClientSide());
    }

    @Override
    public void die(DamageSource damageSource) {
        // Erika no muere en un duelo: el manejador la deja a 1 de vida antes de llegar aquí
        this.bossEvent.removeAllPlayers();
        super.die(damageSource);
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        if (getState() == STATE_FIGHT && duelTarget != null && duelTarget.equals(player.getUUID())) {
            this.bossEvent.addPlayer(player);
        }
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        this.bossEvent.removePlayer(player);
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.PLAYER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.PLAYER_DEATH;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("ElementId", getGrimoireElement().getId());
        if (this.home != null) tag.put("ErikaHome", NbtUtils.writeBlockPos(this.home));
        tag.putBoolean("StoryDowned", isDowned());
        tag.putInt("StoryReviveTicks", getReviveProgressTicks());
        tag.putInt("StoryDownedCount", this.downedCount);
        tag.putInt("StoryMpTicks", this.multiplayerTicksRemaining);
        if (this.companionOwnerUuid != null) tag.putUUID("StoryOwner", this.companionOwnerUuid);
        CompoundTag affTag = new CompoundTag();
        affinityMap.forEach((k, v) -> affTag.putInt(k.toString(), v));
        tag.put("StoryAffinity", affTag);
        CompoundTag chatTag = new CompoundTag();
        lastChatTickMap.forEach((k, v) -> chatTag.putLong(k.toString(), v));
        tag.put("StoryChatTicks", chatTag);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("ElementId")) {
            SpiritualSwordItem.BladeElement e = SpiritualSwordItem.BladeElement.byId(tag.getString("ElementId"));
            if (e != null && e != SpiritualSwordItem.BladeElement.NONE) this.entityData.set(DATA_ELEMENT_ID, e.getId());
        }
        NbtUtils.readBlockPos(tag, "ErikaHome").ifPresent(this::setHome);
        setDowned(tag.getBoolean("StoryDowned"));
        setReviveProgressTicks(tag.getInt("StoryReviveTicks"));
        this.downedCount = tag.getInt("StoryDownedCount");
        this.multiplayerTicksRemaining = tag.contains("StoryMpTicks")
                ? tag.getInt("StoryMpTicks") : RECRUIT_MULTIPLAYER_TICKS;
        this.companionOwnerUuid = tag.hasUUID("StoryOwner") ? tag.getUUID("StoryOwner") : null;
        affinityMap.clear();
        if (tag.contains("StoryAffinity")) {
            CompoundTag affTag = tag.getCompound("StoryAffinity");
            for (String key : affTag.getAllKeys()) {
                try { affinityMap.put(UUID.fromString(key), affTag.getInt(key)); } catch (Exception ignored) {}
            }
        }
        lastChatTickMap.clear();
        if (tag.contains("StoryChatTicks")) {
            CompoundTag chatTag = tag.getCompound("StoryChatTicks");
            for (String key : chatTag.getAllKeys()) {
                try { lastChatTickMap.put(UUID.fromString(key), chatTag.getLong(key)); } catch (Exception ignored) {}
            }
        }
        // Un duelo nunca sobrevive a un reinicio: vuelve a pasear
        setState(STATE_IDLE);
    }

    // =========================================================================
    // Goals
    // =========================================================================

    /** Durante la cinemática y tras el duelo se queda quieta mirando al rival. */
    private static class HoldStillGoal extends Goal {
        private final ErikaEntity erika;

        HoldStillGoal(ErikaEntity erika) {
            this.erika = erika;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            int s = erika.getState();
            return s == STATE_CHALLENGE || s == STATE_RECOVER || s == STATE_AWAKEN;
        }

        @Override
        public void tick() {
            erika.getNavigation().stop();
        }
    }

    /** Caballera mágica: espada espiritual de cerca, hechizos con aviso a distancia y acometidas. */
    private static class DuelGoal extends Goal {
        private final ErikaEntity erika;
        private int strafeDir = 1;
        private int strafeTimer = 0;

        DuelGoal(ErikaEntity erika) {
            this.erika = erika;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = erika.getTarget();
            return (erika.getState() == STATE_FIGHT || (erika.isRecruitedCompanion() && !erika.isDowned()))
                    && t != null && t.isAlive();
        }

        @Override
        public void tick() {
            if (erika.telegraph.isCharging()) return;
            LivingEntity target = erika.getTarget();
            if (target == null || !(erika.level() instanceof ServerLevel sl)) return;
            erika.getLookControl().setLookAt(target, 40.0F, 40.0F);
            double distSq = erika.distanceToSqr(target);
            boolean zone = erika.isManaZoneActive();
            boolean tierA = erika.duelTier == ThreatLevel.A;

            if (++strafeTimer >= 30) {
                strafeTimer = 0;
                if (erika.getRandom().nextFloat() < 0.5F) strafeDir = -strafeDir;
            }

            // Cuerpo a cuerpo con la espada espiritual
            if (distSq <= 9.0D) {
                erika.getNavigation().stop();
                if (erika.meleeCooldown <= 0) {
                    erika.swing(InteractionHand.MAIN_HAND);
                    erika.doHurtTarget(target);
                    erika.setCombatCombo((erika.getCombatCombo() + 1) % 3);
                    erika.setLastAttackGameTime(sl.getGameTime());
                    SpawnVfx3dPayload.sendSlash(sl, erika.getX(), erika.getY() + 1.1, erika.getZ(),
                            erika.getYRot(), 0.0F, erika.getCombatCombo() == 1 ? 35.0F : -35.0F,
                            erika.elementRgb(), 1.3F, 8);
                    erika.meleeCooldown = (tierA ? 16 : 22) - (zone ? 5 : 0);
                }
            } else if (distSq <= 100.0D && erika.dashCooldown <= 0 && erika.getRandom().nextFloat() < 0.08F) {
                // Acometida: cierra distancia de golpe
                Vec3 dir = target.position().subtract(erika.position()).normalize();
                erika.setDeltaMovement(dir.x * 1.1D, 0.18D, dir.z * 1.1D);
                erika.hurtMarked = true;
                erika.dashCooldown = zone ? 70 : 110;
                SpawnVfx3dPayload.sendDashBurst(sl, erika.getX(), erika.getY() + 0.9, erika.getZ(),
                        erika.getYRot(), 0.0F, erika.elementRgb(), 1.2F, 10);
                sl.playSound(null, erika.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.0F, 1.2F);
            } else if (distSq > 196.0D || !erika.hasLineOfSight(target)) {
                erika.getNavigation().moveTo(target, 1.2D);
            } else {
                // Media distancia: se mueve en círculo buscando un hueco para el hechizo
                erika.getNavigation().moveTo(target, 1.05D);
                erika.getMoveControl().strafe(0.3F, strafeDir * 0.5F);
            }

            if (erika.spellCooldown <= 0 && distSq > 6.0D && distSq <= 576.0D && erika.hasLineOfSight(target)) {
                List<AbstractSpell> pool = erika.spells();
                AbstractSpell chosen = pool.isEmpty() ? null : pool.get(erika.getRandom().nextInt(pool.size()));
                int level = (tierA ? 4 : 2) + (zone ? 1 : 0) + erika.getRandom().nextInt(2);
                int windup = (tierA ? 14 : 20) - (zone ? 4 : 0);
                Vec3 spot = target.position();
                TelegraphedAttack.target(sl, spot, TelegraphedAttack.DANGER, 1.8D, windup);
                float dmg = erika.spellDamage();
                erika.telegraph.start(windup, true, () -> NpcSpellCasterHelper.castSpellAtTarget(
                        sl, erika, target, chosen, level, erika.getGrimoireElement(), dmg, spot));
                int base = tierA ? 46 : 64;
                erika.spellCooldown = Math.round((base + erika.getRandom().nextInt(20)) * (zone ? 0.55F : 1.0F));
                erika.setLastAttackGameTime(sl.getGameTime());
            }
        }
    }
}
