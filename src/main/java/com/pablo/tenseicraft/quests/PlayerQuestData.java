package com.pablo.tenseicraft.quests;

import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.FactionType;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.economy.TencEconomyHelper;
import com.pablo.tenseicraft.events.QuestEvents;
import com.pablo.tenseicraft.items.GuildMedalItem;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.items.RoyalTencItem;
import com.pablo.tenseicraft.items.WantedPosterItem;
import com.pablo.tenseicraft.magic.GrimoireElementHelper;
import com.pablo.tenseicraft.network.ModNetworking;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.INBTSerializable;

import java.util.*;

public class PlayerQuestData implements INBTSerializable<CompoundTag> {

    public static final int QUESTS_PER_GUILD_RANK_UP = 15;

    private final Map<String, Integer> activeQuests = new LinkedHashMap<>();
    private final Set<String> claimedQuests = new HashSet<>();
    private final Map<String, net.minecraft.core.BlockPos> questTargetPositions = new LinkedHashMap<>();
    /** Mundo de cada objetivo; los que no aparecen aquí están en la superficie (overworld). */
    private final Map<String, String> questTargetDimensions = new java.util.HashMap<>();
    private int guildQuestsCompletedInRank = 0;
    private long guildBoardStartMs = 0L;
    private long guildBoardCycle = 0L;
    private String pinnedQuestId = "";
    // Tablón del Gremio: las 5 misiones elegidas para el ciclo actual
    private final List<String> boardOffer = new ArrayList<>();
    // Camino del Aventurero: contadores de hitos (portales despejados, rezos, duelos...)
    private final Map<String, Integer> pathCounters = new LinkedHashMap<>();
    private long boardOfferCycle = -1L;
    private int boardOfferRank = -1;
    // Tablón de la Corte (mismo ritmo horario, ciclo propio)
    private long courtBoardStartMs = 0L;
    private long courtBoardCycle = 0L;
    private final List<String> courtBoardOffer = new ArrayList<>();
    private long courtBoardOfferCycle = -1L;
    private int courtBoardOfferRank = -1;
    // Estado de los Contratos de Campo del Gremio (recompensas, escoltas, investigaciones, Gran Encargo)
    private final Map<String, CompoundTag> fieldOps = new LinkedHashMap<>();

    public PlayerQuestData() {
    }

    public Map<String, CompoundTag> getFieldOps() {
        return fieldOps;
    }

    public CompoundTag getFieldOp(String questId) {
        return fieldOps.get(questId);
    }

    public void putFieldOp(String questId, CompoundTag state) {
        if (questId != null && state != null) {
            fieldOps.put(questId, state);
        }
    }

    public void removeFieldOp(String questId) {
        if (questId != null) {
            fieldOps.remove(questId);
        }
    }

    public int getPathCounter(String key) {
        return pathCounters.getOrDefault(key, 0);
    }

    public void addPathCounter(String key, int amount) {
        if (key != null && amount != 0) pathCounters.merge(key, amount, Integer::sum);
    }

    /** Reinicia el Camino del Aventurero (pasos y contadores). Solo para pruebas. */
    public void resetPath() {
        activeQuests.keySet().removeIf(AdventurerPath::isPathQuest);
        claimedQuests.removeIf(AdventurerPath::isPathQuest);
        pathCounters.clear();
        if (AdventurerPath.isPathQuest(pinnedQuestId)) pinnedQuestId = "";
    }

    /** Solo para pruebas y migraciones: olvida que una misión se entregó. */
    public void unclaimQuest(String questId) {
        if (questId != null) claimedQuests.remove(questId);
    }

    /** Marca una misión como cumplida y reclamada sin pasar por el flujo de entrega a un NPC. */
    public void markClaimed(String questId) {
        if (questId == null) return;
        activeQuests.remove(questId);
        claimedQuests.add(questId);
        if (questId.equals(this.pinnedQuestId)) this.pinnedQuestId = "";
    }

    /** Olvida una misión por completo, como si nunca se hubiera aceptado. Solo para pruebas. */
    public void forget(String questId) {
        failQuest(questId);
        claimedQuests.remove(questId);
    }

    public List<String> getBoardOffer() {
        return Collections.unmodifiableList(boardOffer);
    }

    public long getBoardOfferCycle() {
        return boardOfferCycle;
    }

    public int getBoardOfferRank() {
        return boardOfferRank;
    }

    public void setBoardOffer(long cycle, int rank, List<String> ids) {
        this.boardOffer.clear();
        this.boardOffer.addAll(ids);
        this.boardOfferCycle = cycle;
        this.boardOfferRank = rank;
    }

    public List<String> getCourtBoardOffer() {
        return Collections.unmodifiableList(courtBoardOffer);
    }

    public long getCourtBoardOfferCycle() {
        return courtBoardOfferCycle;
    }

    public int getCourtBoardOfferRank() {
        return courtBoardOfferRank;
    }

    public void setCourtBoardOffer(long cycle, int rank, List<String> ids) {
        this.courtBoardOffer.clear();
        this.courtBoardOffer.addAll(ids);
        this.courtBoardOfferCycle = cycle;
        this.courtBoardOfferRank = rank;
    }

    public long getCourtBoardCycle() {
        if (this.courtBoardCycle <= 0L) {
            long now = System.currentTimeMillis();
            this.courtBoardStartMs = now;
            this.courtBoardCycle = Math.max(1L, now / GuildContractManager.CONTRACT_DURATION_MS);
        }
        return this.courtBoardCycle;
    }

    public long getCourtBoardRemainingMs(long nowMs) {
        if (this.courtBoardStartMs <= 0L) return GuildContractManager.CONTRACT_DURATION_MS;
        return Math.max(0L, GuildContractManager.CONTRACT_DURATION_MS - Math.max(0L, nowMs - this.courtBoardStartMs));
    }

    /** Pasada 1 hora real, descarta el lote de la Corte (el Ritual semanal se conserva) y rota al siguiente. */
    public boolean checkCourtBoardExpiry(long nowMs) {
        if (this.courtBoardStartMs <= 0L || this.courtBoardCycle <= 0L) {
            this.courtBoardStartMs = nowMs;
            this.courtBoardCycle = Math.max(1L, nowMs / GuildContractManager.CONTRACT_DURATION_MS);
            return true;
        }
        if (nowMs - this.courtBoardStartMs >= GuildContractManager.CONTRACT_DURATION_MS) {
            rotateCourtBoard(nowMs);
            return true;
        }
        return false;
    }

    /** Solo para pruebas: trae un lote nuevo de la Corte al instante. */
    public void forceRotateCourtBoard() {
        getCourtBoardCycle();
        rotateCourtBoard(System.currentTimeMillis());
    }

    private void rotateCourtBoard(long nowMs) {
        this.activeQuests.keySet().removeIf(CourtContractManager::isHourlyCourtId);
        this.claimedQuests.removeIf(CourtContractManager::isHourlyCourtId);
        this.fieldOps.keySet().removeIf(CourtContractManager::isHourlyCourtId);
        if (CourtContractManager.isHourlyCourtId(this.pinnedQuestId)) this.pinnedQuestId = "";
        this.courtBoardCycle++;
        this.courtBoardStartMs = nowMs;
        this.courtBoardOffer.clear();
    }

    public long getGuildBoardStartMs() {
        return guildBoardStartMs;
    }

    public long getGuildBoardCycle() {
        if (this.guildBoardCycle <= 0L) {
            long now = System.currentTimeMillis();
            this.guildBoardStartMs = now;
            this.guildBoardCycle = Math.max(1L, now / GuildContractManager.CONTRACT_DURATION_MS);
        }
        return this.guildBoardCycle;
    }

    public long getGuildBoardRemainingMs(long nowMs) {
        if (this.guildBoardStartMs <= 0L) {
            return GuildContractManager.CONTRACT_DURATION_MS;
        }
        long elapsed = Math.max(0L, nowMs - this.guildBoardStartMs);
        return Math.max(0L, GuildContractManager.CONTRACT_DURATION_MS - elapsed);
    }

    /**
     * Verifica si pasó 1 hora real desde el inicio del tablón del Gremio actual.
     * Si expiró, limpia los contratos anteriores y rota al siguiente ciclo de 1 hora.
     */
    public boolean checkGuildBoardExpiry(long nowMs) {
        boolean courtRotated = checkCourtBoardExpiry(nowMs);
        return checkGuildOnlyExpiry(nowMs) || courtRotated;
    }

    private boolean checkGuildOnlyExpiry(long nowMs) {
        if (this.guildBoardStartMs <= 0L || this.guildBoardCycle <= 0L) {
            this.guildBoardStartMs = nowMs;
            this.guildBoardCycle = Math.max(1L, nowMs / GuildContractManager.CONTRACT_DURATION_MS);
            return true;
        }
        if (nowMs - this.guildBoardStartMs >= GuildContractManager.CONTRACT_DURATION_MS) {
            this.activeQuests.keySet().removeIf(GuildContractManager::isHourlyResetGuildQuest);
            this.claimedQuests.removeIf(GuildContractManager::isHourlyResetGuildQuest);
            if (GuildContractManager.isHourlyResetGuildQuest(this.pinnedQuestId)) {
                this.pinnedQuestId = "";
            }
            this.guildBoardCycle++;
            this.guildBoardStartMs = nowMs;
            return true;
        }
        return false;
    }

    public String getPinnedQuestId() {
        return pinnedQuestId;
    }

    public void setPinnedQuestId(String questId) {
        this.pinnedQuestId = (questId == null) ? "" : questId;
    }

    public boolean isPinned(String questId) {
        return questId != null && !questId.isEmpty() && questId.equals(this.pinnedQuestId);
    }

    public Map<String, Integer> getActiveQuests() {
        return Collections.unmodifiableMap(activeQuests);
    }

    public Set<String> getClaimedQuests() {
        return Collections.unmodifiableSet(claimedQuests);
    }

    public boolean isQuestActive(String questId) {
        return activeQuests.containsKey(questId);
    }

    public boolean isQuestClaimed(String questId) {
        return claimedQuests.contains(questId);
    }

    public int getProgress(String questId) {
        return activeQuests.getOrDefault(questId, 0);
    }

    public Map<String, net.minecraft.core.BlockPos> getQuestTargetPositions() {
        return Collections.unmodifiableMap(questTargetPositions);
    }

    public void setQuestTargetPos(String questId, net.minecraft.core.BlockPos pos) {
        if (questId != null && pos != null) {
            questTargetPositions.put(questId, pos.immutable());
            questTargetDimensions.remove(questId);
        }
    }

    /** Objetivo en un mundo concreto: fuera de él no se dibuja en el mapa. */
    public void setQuestTargetPos(String questId, net.minecraft.core.BlockPos pos,
                                  net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
        setQuestTargetPos(questId, pos);
        if (questId != null && pos != null && dimension != net.minecraft.world.level.Level.OVERWORLD) {
            questTargetDimensions.put(questId, dimension.location().toString());
        }
    }

    public String getQuestTargetDimension(String questId) {
        return questTargetDimensions.getOrDefault(questId, "minecraft:overworld");
    }

    public boolean isQuestTargetIn(String questId, net.minecraft.world.level.Level level) {
        return level.dimension().location().toString().equals(getQuestTargetDimension(questId));
    }

    public net.minecraft.core.BlockPos getQuestTargetPos(String questId) {
        return questTargetPositions.get(questId);
    }

    public void clearQuestTargetPos(String questId) {
        if (questId != null) {
            questTargetPositions.remove(questId);
        }
    }

    public int getGuildQuestsCompletedInRank() {
        return guildQuestsCompletedInRank;
    }

    public void resetAllQuests() {
        this.activeQuests.clear();
        this.claimedQuests.clear();
        this.questTargetPositions.clear();
        this.guildQuestsCompletedInRank = 0;
        this.pinnedQuestId = "";
        this.pathCounters.clear();
        this.boardOffer.clear();
        this.boardOfferCycle = -1L;
        this.courtBoardOffer.clear();
        this.courtBoardOfferCycle = -1L;
    }

    public boolean acceptQuest(String questId) {
        Quest quest = QuestRegistry.getQuest(questId);
        if (quest == null) {
            return false;
        }
        if (isQuestActive(questId)) {
            return false;
        }
        if (!quest.repeatable() && isQuestClaimed(questId)) {
            return false;
        }
        activeQuests.put(questId, 0);
        return true;
    }

    public boolean failQuest(String questId) {
        if (questId != null && questId.equals(this.pinnedQuestId)) {
            this.pinnedQuestId = "";
        }
        if (questId != null) {
            this.questTargetPositions.remove(questId);
        }
        return this.activeQuests.remove(questId) != null;
    }

    public boolean addProgress(String questId, int amount) {
        if (!isQuestActive(questId)) {
            return false;
        }
        Quest quest = QuestRegistry.getQuest(questId);
        if (quest == null) {
            return false;
        }

        int current = getProgress(questId);
        if (current >= quest.targetCount()) {
            return false;
        }

        int updated = Math.min(quest.targetCount(), current + amount);
        activeQuests.put(questId, updated);
        return true;
    }

    public void setProgress(String questId, int progress) {
        if (isQuestActive(questId)) {
            Quest quest = QuestRegistry.getQuest(questId);
            int max = (quest != null) ? quest.targetCount() : progress;
            activeQuests.put(questId, Math.min(max, Math.max(0, progress)));
        }
    }

    public boolean isCompleted(String questId) {
        return isCompleted(questId, null);
    }

    public boolean isCompleted(String questId, net.minecraft.world.entity.player.Player player) {
        Quest quest = QuestRegistry.getQuest(questId);
        if (quest == null || !isQuestActive(questId)) {
            return false;
        }
        if (quest.type() == QuestType.COLLECT_ITEMS && quest.requiredItem() != null) {
            if (player != null) {
                return player.getInventory().countItem(quest.requiredItem()) >= quest.targetCount();
            }
            return false;
        }
        return getProgress(questId) >= quest.targetCount();
    }

    public boolean claimReward(String questId, ServerPlayer player) {
        // Encargos de la Ranita Errante: solo se entregan hablando con ella (ShadowFrogQuests)
        if (ShadowFrogQuests.isFrogQuest(questId)) {
            return false;
        }
        if (!isCompleted(questId, player) || isQuestClaimed(questId)) {
            return false;
        }

        Quest quest = QuestRegistry.getQuest(questId);
        if (quest == null) {
            return false;
        }

        // Si es misión de recolección/entrega de ítems, consumir del inventario
        if (quest.type() == QuestType.COLLECT_ITEMS && quest.requiredItem() != null) {
            if (player.getInventory().countItem(quest.requiredItem()) < quest.targetCount()) {
                return false;
            }
            int remaining = quest.targetCount();
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                ItemStack itemStack = player.getInventory().getItem(i);
                if (!itemStack.isEmpty() && itemStack.getItem() == quest.requiredItem()) {
                    int toTake = Math.min(remaining, itemStack.getCount());
                    itemStack.shrink(toTake);
                    remaining -= toTake;
                    if (remaining <= 0)
                        break;
                }
            }
        }

        // Move to claimed (las misiones repetibles quedan disponibles nuevamente tras entregar)
        activeQuests.remove(questId);
        questTargetPositions.remove(questId);
        if (questId.equals(this.pinnedQuestId)) {
            this.pinnedQuestId = "";
        }
        if (!quest.repeatable()) {
            claimedQuests.add(questId);
        }

        PlayerRpgData preRpgData = player
                .getData(ModAttachments.PLAYER_RPG_DATA);
        boolean isGuildQuest = !quest.isMain()
                && (quest.faction() == null || quest.faction() == FactionType.ADVENTURERS_GUILD);
        float guildRewardMult = (isGuildQuest && preRpgData != null)
                ? FactionType.getGuildRewardMultiplier(
                        preRpgData.getFactionStanding(FactionType.ADVENTURERS_GUILD))
                : 1.0f;

        // Give XP (both vanilla XP and RPG XP if blessed by a God; escalado por rango mineral del Gremio)
        int scaledRewardXp = Math.round(quest.rewardXp() * guildRewardMult);
        if (scaledRewardXp > 0) {
            player.giveExperiencePoints(scaledRewardXp);
            if (preRpgData != null && preRpgData.hasDivineBlessingUnlocked()) {
                boolean isFactionBounty = quest.faction() == FactionType.SPIRITUAL_REAPERS
                        || quest.faction() == FactionType.COURT_MAGES;
                int rpgXpGain = isFactionBounty
                        ? Math.max(120, scaledRewardXp / 2)
                        : Math.max(40, scaledRewardXp / 3);
                preRpgData.addRpgXp(player, rpgXpGain);
                net.minecraft.network.chat.Component sourceComp = quest.isMain()
                        ? net.minecraft.network.chat.Component.translatable("tenseicraft.quest.source.main")
                        : (isFactionBounty && quest.faction() != null
                                ? net.minecraft.network.chat.Component.translatable("tenseicraft.quest.source.faction", quest.faction().getDisplayNameComponent())
                                : net.minecraft.network.chat.Component.translatable("tenseicraft.quest.source.guild"));
                player.sendSystemMessage(net.minecraft.network.chat.Component.translatable(
                        "tenseicraft.quest.claimed.rpg_xp", rpgXpGain, scaledRewardXp, sourceComp));
            }
        }

        // Give items (Tencs / Tencs Reales van directamente a la bolsa virtual de Tencs, escalados por jerarquía del Gremio)
        ItemStack rewardStack = quest.createRewardItemStack();
        if (!rewardStack.isEmpty()) {
            if (rewardStack.is(ModItems.TENC.get())
                    || rewardStack.is(ModItems.ROYAL_TENC.get())) {
                long unit = rewardStack.is(ModItems.ROYAL_TENC.get())
                        ? RoyalTencItem.TENC_VALUE
                        : 1L;
                long tencReward = Math.max(1L, Math.round((double) rewardStack.getCount() * unit * guildRewardMult));
                TencEconomyHelper.deposit(player, tencReward);
                player.sendSystemMessage(net.minecraft.network.chat.Component.translatable(
                        "tenseicraft.quest.claimed.tencs",
                        WantedPosterItem.formatTencs(tencReward)));
            } else {
                boolean added = player.getInventory().add(rewardStack);
                if (!added && !rewardStack.isEmpty()) {
                    ItemEntity itemEntity = new ItemEntity(player.level(), player.getX(), player.getY() + 0.5,
                            player.getZ(), rewardStack);
                    player.level().addFreshEntity(itemEntity);
                }
            }
        }

        // Otorgar Reputación / Relación de Facción (y Medalla Mineral del Gremio al subir de jerarquía)
        PlayerRpgData rpgData = preRpgData;
        if (rpgData != null) {
            boolean changed = false;
            FactionType targetFaction = quest.faction() != null
                    ? quest.faction()
                    : FactionType.ADVENTURERS_GUILD;

            if (targetFaction == FactionType.ADVENTURERS_GUILD && !quest.isMain()) {
                // Progresión exacta del Gremio: cada 15 misiones de tu rango actual (o superior) subís al siguiente rango jerárquico
                int playerRankIdx = rpgData.getRank().getIndex();
                boolean countsForRankUp = quest.requiredRank().getIndex() >= playerRankIdx
                        || GuildContractManager.isTimedGuildContractId(questId)
                        || questId.startsWith("capital_errand_");
                int prevStanding = rpgData.getFactionStanding(targetFaction);
                int prevTier = targetFaction.getHierarchyTier(prevStanding);

                if (countsForRankUp && prevTier < 7) {
                    this.guildQuestsCompletedInRank++;
                    int[] tierThresholds = {0, 40, 100, 180, 280, 400, 550, 750};
                    if (this.guildQuestsCompletedInRank >= QUESTS_PER_GUILD_RANK_UP) {
                        this.guildQuestsCompletedInRank = 0;
                        int nextTier = Math.min(7, prevTier + 1);
                        int targetStanding = tierThresholds[nextTier];
                        if (targetStanding > prevStanding) {
                            rpgData.addFactionStanding(targetFaction, targetStanding - prevStanding);
                        }
                        net.minecraft.network.chat.Component newTierComp = targetFaction.getRelationTitleComponent(targetStanding);
                        player.sendSystemMessage(net.minecraft.network.chat.Component.translatable(
                                "tenseicraft.quest.claimed.faction_tier_up", targetFaction.getDisplayNameComponent(), newTierComp));

                        ItemStack medal = GuildMedalItem.createMedalForTier(nextTier);
                        if (!medal.isEmpty()) {
                            if (!player.addItem(medal.copy())) {
                                player.drop(medal.copy(), false);
                            }
                            player.sendSystemMessage(net.minecraft.network.chat.Component.translatable(
                                    "tenseicraft.medal.awarded", medal.getHoverName()));
                        }
                    } else {
                        // Mantener el standing proporcional dentro del tier actual sin adelantar el ascenso antes de las 15 misiones
                        int curBase = tierThresholds[prevTier];
                        int nextThresh = tierThresholds[Math.min(7, prevTier + 1)];
                        int span = Math.max(1, nextThresh - curBase - 1);
                        int desiredStanding = curBase + (span * this.guildQuestsCompletedInRank) / QUESTS_PER_GUILD_RANK_UP;
                        if (desiredStanding > prevStanding) {
                            rpgData.addFactionStanding(targetFaction, desiredStanding - prevStanding);
                        }
                        player.sendSystemMessage(net.minecraft.network.chat.Component.translatable(
                                "tenseicraft.quest.guild_rank_progress",
                                this.guildQuestsCompletedInRank, QUESTS_PER_GUILD_RANK_UP));
                    }
                    changed = true;
                }
            } else if (quest.rewardFactionStanding() > 0
                    && targetFaction != FactionType.SPIRITUAL_REAPERS
                    && targetFaction != FactionType.COURT_MAGES) {
                int prevStanding = rpgData.getFactionStanding(targetFaction);
                String prevTierKey = targetFaction.getRelationTierKey(prevStanding);
                int newStanding = rpgData.addFactionStanding(targetFaction, quest.rewardFactionStanding());
                String newTierKey = targetFaction.getRelationTierKey(newStanding);
                net.minecraft.network.chat.Component newTierComp = targetFaction.getRelationTitleComponent(newStanding);
                player.sendSystemMessage(net.minecraft.network.chat.Component.empty()
                        .append(targetFaction.getBadge())
                        .append(" ")
                        .append(net.minecraft.network.chat.Component.translatable(
                                "tenseicraft.quest.claimed.faction_standing",
                                quest.rewardFactionStanding(), newStanding, targetFaction.getMaxStanding(), newTierComp)));
                if (!prevTierKey.equals(newTierKey)) {
                    player.sendSystemMessage(net.minecraft.network.chat.Component.translatable(
                            "tenseicraft.quest.claimed.faction_tier_up", targetFaction.getDisplayNameComponent(), newTierComp));
                }
                changed = true;
            }

            if (targetFaction == FactionType.ADVENTURERS_GUILD && quest.rewardReputation() > 0) {
                rpgData.addReputation(quest.rewardReputation());
                player.sendSystemMessage(net.minecraft.network.chat.Component
                        .translatable("tenseicraft.quest.claimed.reputation", quest.rewardReputation())
                        .withStyle(net.minecraft.ChatFormatting.GOLD, net.minecraft.ChatFormatting.BOLD));
                changed = true;
            }

            if (changed) {
                ModNetworking.syncToPlayer(player);
            }

            if (targetFaction == FactionType.COURT_MAGES && !rpgData.hasManaZoneUnlocked()) {
                GrimoireElementHelper.grantManaZone(player, rpgData);
            }
        }

        // Árbol de habilidades: los contratos del tablón (Gremio o Corte) cuentan para la hazaña de Rastreo
        if (quest.isBoardContract() || CourtContractManager.isCourtContractId(questId)) {
            com.pablo.tenseicraft.skills.SkillTree.addDeed(player, "contracts", 1);
        }

        // Primeras misiones como Caballero Mágico: cada contrato de la Corte entregado cuenta para el ascenso
        if (quest.faction() == FactionType.COURT_MAGES
                && (quest.repeatable() || CourtContractManager.isCourtContractId(questId)) && !QuestLine.isStoryline(quest)
                && addProgress(com.pablo.tenseicraft.court.CourtProgress.Q_FIRST_MISSIONS, 1)) {
            Quest first = QuestRegistry.getQuest(com.pablo.tenseicraft.court.CourtProgress.Q_FIRST_MISSIONS);
            int cur = getProgress(com.pablo.tenseicraft.court.CourtProgress.Q_FIRST_MISSIONS);
            ModNetworking.sendQuestToast(player, "tenseicraft.quest.court_first_missions.title",
                    cur + "/" + (first != null ? first.targetCount() : cur), first != null && cur >= first.targetCount());
        }

        // Tablón de la Corte: cobrar todos los contratos horarios del lote da bonus y trae un lote nuevo al instante
        if (CourtContractManager.isCourtContractId(questId)) {
            PlayerRpgData streakRpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
            AdventurerRank streakRank = streakRpg != null ? streakRpg.getRank() : AdventurerRank.F;
            if (this.courtBoardOffer.isEmpty()) {
                CourtContractManager.getBoardOffer(this, streakRank);
            }
            if (this.courtBoardOffer.contains(questId)) {
                boolean hasHourly = false;
                boolean allHourlyClaimed = true;
                for (String cid : this.courtBoardOffer) {
                    if (CourtContractManager.isHourlyCourtId(cid)) {
                        hasHourly = true;
                        if (!this.claimedQuests.contains(cid)) {
                            allHourlyClaimed = false;
                            break;
                        }
                    }
                }
                if (hasHourly && allHourlyClaimed) {
                    long bonus = CourtContractManager.streakBonusTenc(streakRank);
                    TencEconomyHelper.deposit(player, bonus);
                    player.sendSystemMessage(net.minecraft.network.chat.Component.translatable(
                            "tenseicraft.quest.court_board.streak", WantedPosterItem.formatTencs(bonus)));
                    player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8F, 1.3F);
                    rotateCourtBoard(System.currentTimeMillis());
                    CourtContractManager.getBoardOffer(this, streakRank);
                }
            }
        }

        // Camino del Aventurero: cuenta las misiones del Gremio entregadas
        if (!quest.isMain() && !AdventurerPath.isPathQuest(questId)
                && (quest.faction() == null || quest.faction() == FactionType.ADVENTURERS_GUILD)) {
            addPathCounter("board_quests", 1);
        }

        // Si el jugador completó las 5 misiones del tablón del Gremio, reiniciar inmediatamente con un lote nuevo
        if (GuildContractManager.isHourlyResetGuildQuest(questId) || this.boardOffer.contains(questId)) {
            long currentCycle = getGuildBoardCycle();
            AdventurerRank r = (rpgData != null)
                    ? rpgData.getRank()
                    : AdventurerRank.F;
            List<String> cycleIds = new ArrayList<>(this.boardOffer);
            if (cycleIds.isEmpty()) {
                cycleIds.addAll(GuildContractManager.getCycleQuestIds(currentCycle));
            }
            boolean allClaimed = true;
            for (String cid : cycleIds) {
                if (!this.claimedQuests.contains(cid)) {
                    allClaimed = false;
                    break;
                }
            }
            if (allClaimed) {
                this.claimedQuests.removeIf(GuildContractManager::isHourlyResetGuildQuest);
                this.guildBoardCycle = currentCycle + 1L;
                this.guildBoardStartMs = System.currentTimeMillis();
                this.boardOffer.clear();
                GuildContractManager.getHourlyGuildQuests(this, r);
                player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("tenseicraft.quest.guild_board.all_completed_reset"));
            }
        }

        // Sonido de misión cumplida (a un tercio: el sonido original es muy fuerte)
        player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.33F, 1.0F);

        if (quest.isMain()) {
            QuestEvents.syncMainQuests(player, true);
        }
        return true;
    }

    public boolean completeMainQuestAuto(String questId, ServerPlayer player) {
        if (isQuestClaimed(questId)) {
            return false;
        }
        Quest quest = QuestRegistry.getQuest(questId);
        if (quest == null || !quest.isMain()) {
            return false;
        }

        activeQuests.remove(questId);
        if (questId.equals(this.pinnedQuestId)) {
            this.pinnedQuestId = "";
        }
        claimedQuests.add(questId);

        PlayerRpgData rpgData = player
                .getData(ModAttachments.PLAYER_RPG_DATA);
        AdventurerRank rank = (rpgData != null)
                ? rpgData.getRank()
                : AdventurerRank.F;
        int lvl = (rpgData != null) ? rpgData.getRpgLevel() : 1;

        int vanillaXp = QuestRegistry.computeMainQuestVanillaXp(rank);
        int rpgXp = QuestRegistry.computeMainQuestRpgXp(rank, lvl);

        player.giveExperiencePoints(vanillaXp);
        player.sendSystemMessage(net.minecraft.network.chat.Component.translatable(
                "tenseicraft.quest.main_completed.header", quest.getTitle()));

        if (rpgData != null && rpgData.hasDivineBlessingUnlocked()) {
            if (rpgData.isLevelCapped()) {
                // En el tope de nivel la recompensa se convierte en XP de Maestría
                rpgData.addRpgXp(player, rpgXp);
                player.sendSystemMessage(net.minecraft.network.chat.Component.translatable(
                        "tenseicraft.quest.main_completed.cap", vanillaXp, rpgXp));
            } else {
                rpgData.addRpgXp(player, rpgXp);
                player.sendSystemMessage(net.minecraft.network.chat.Component.translatable(
                        "tenseicraft.quest.main_completed.rpg_xp", rpgXp, rank.getName(), vanillaXp));
            }
        } else {
            player.sendSystemMessage(net.minecraft.network.chat.Component.translatable(
                    "tenseicraft.quest.main_completed.vanilla_only", vanillaXp));
        }

        player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.0F);
        ModNetworking.sendQuestToast(player, quest.titleKey(), "tenseicraft.quest.toast.completed", true);
        return true;
    }

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        CompoundTag tag = new CompoundTag();
        tag.putLong("GuildBoardStartMs", guildBoardStartMs);
        tag.putLong("GuildBoardCycle", guildBoardCycle);
        tag.putString("PinnedQuestId", pinnedQuestId);
        ListTag offerList = new ListTag();
        for (String id : boardOffer) offerList.add(StringTag.valueOf(id));
        tag.put("GuildBoardOffer", offerList);
        tag.putLong("GuildBoardOfferCycle", boardOfferCycle);
        tag.putInt("GuildBoardOfferRank", boardOfferRank);
        tag.putLong("CourtBoardStartMs", courtBoardStartMs);
        tag.putLong("CourtBoardCycle", courtBoardCycle);
        ListTag courtOfferList = new ListTag();
        for (String id : courtBoardOffer) courtOfferList.add(StringTag.valueOf(id));
        tag.put("CourtBoardOffer", courtOfferList);
        tag.putLong("CourtBoardOfferCycle", courtBoardOfferCycle);
        tag.putInt("CourtBoardOfferRank", courtBoardOfferRank);
        CompoundTag countersTag = new CompoundTag();
        for (Map.Entry<String, Integer> e : pathCounters.entrySet()) countersTag.putInt(e.getKey(), e.getValue());
        tag.put("PathCounters", countersTag);
        tag.putInt("GuildQuestsInRank", guildQuestsCompletedInRank);

        ListTag activeList = new ListTag();
        for (Map.Entry<String, Integer> entry : activeQuests.entrySet()) {
            CompoundTag entryTag = new CompoundTag();
            entryTag.putString("Id", entry.getKey());
            entryTag.putInt("Progress", entry.getValue());
            activeList.add(entryTag);
        }
        tag.put("ActiveQuests", activeList);

        ListTag claimedList = new ListTag();
        for (String id : claimedQuests) {
            claimedList.add(StringTag.valueOf(id));
        }
        tag.put("ClaimedQuests", claimedList);

        ListTag targetPosList = new ListTag();
        for (Map.Entry<String, net.minecraft.core.BlockPos> entry : questTargetPositions.entrySet()) {
            CompoundTag pTag = new CompoundTag();
            pTag.putString("Id", entry.getKey());
            pTag.putInt("X", entry.getValue().getX());
            pTag.putInt("Y", entry.getValue().getY());
            pTag.putInt("Z", entry.getValue().getZ());
            String targetDim = questTargetDimensions.get(entry.getKey());
            if (targetDim != null) pTag.putString("Dim", targetDim);
            targetPosList.add(pTag);
        }
        tag.put("QuestTargetPositions", targetPosList);

        CompoundTag opsTag = new CompoundTag();
        for (Map.Entry<String, CompoundTag> entry : fieldOps.entrySet()) {
            opsTag.put(entry.getKey(), entry.getValue().copy());
        }
        tag.put("GuildFieldOps", opsTag);

        return tag;
    }

    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag tag) {
        activeQuests.clear();
        claimedQuests.clear();
        questTargetPositions.clear();
        fieldOps.clear();
        if (tag.contains("GuildFieldOps", Tag.TAG_COMPOUND)) {
            CompoundTag opsTag = tag.getCompound("GuildFieldOps");
            for (String key : opsTag.getAllKeys()) {
                fieldOps.put(key, opsTag.getCompound(key).copy());
            }
        }
        this.pinnedQuestId = tag.contains("PinnedQuestId", Tag.TAG_STRING) ? tag.getString("PinnedQuestId") : "";
        this.boardOffer.clear();
        ListTag offerList = tag.getList("GuildBoardOffer", Tag.TAG_STRING);
        for (int i = 0; i < offerList.size(); i++) this.boardOffer.add(offerList.getString(i));
        this.boardOfferCycle = tag.contains("GuildBoardOfferCycle", Tag.TAG_LONG) ? tag.getLong("GuildBoardOfferCycle") : -1L;
        this.boardOfferRank = tag.contains("GuildBoardOfferRank", Tag.TAG_INT) ? tag.getInt("GuildBoardOfferRank") : -1;
        this.courtBoardStartMs = tag.getLong("CourtBoardStartMs");
        this.courtBoardCycle = tag.getLong("CourtBoardCycle");
        this.courtBoardOffer.clear();
        ListTag courtOfferList = tag.getList("CourtBoardOffer", Tag.TAG_STRING);
        for (int i = 0; i < courtOfferList.size(); i++) this.courtBoardOffer.add(courtOfferList.getString(i));
        this.courtBoardOfferCycle = tag.contains("CourtBoardOfferCycle", Tag.TAG_LONG) ? tag.getLong("CourtBoardOfferCycle") : -1L;
        this.courtBoardOfferRank = tag.contains("CourtBoardOfferRank", Tag.TAG_INT) ? tag.getInt("CourtBoardOfferRank") : -1;
        this.pathCounters.clear();
        CompoundTag countersTag = tag.getCompound("PathCounters");
        for (String k : countersTag.getAllKeys()) this.pathCounters.put(k, countersTag.getInt(k));
        this.guildQuestsCompletedInRank = tag.contains("GuildQuestsInRank", Tag.TAG_INT) ? tag.getInt("GuildQuestsInRank") : 0;

        if (tag.contains("GuildBoardStartMs", Tag.TAG_LONG)) {
            this.guildBoardStartMs = tag.getLong("GuildBoardStartMs");
        }
        if (tag.contains("GuildBoardCycle", Tag.TAG_LONG)) {
            this.guildBoardCycle = tag.getLong("GuildBoardCycle");
        }

        if (tag.contains("ActiveQuests", Tag.TAG_LIST)) {
            ListTag activeList = tag.getList("ActiveQuests", Tag.TAG_COMPOUND);
            for (int i = 0; i < activeList.size(); i++) {
                CompoundTag entryTag = activeList.getCompound(i);
                String id = entryTag.getString("Id");
                int progress = entryTag.getInt("Progress");
                activeQuests.put(id, progress);
            }
        }

        if (tag.contains("ClaimedQuests", Tag.TAG_LIST)) {
            ListTag claimedList = tag.getList("ClaimedQuests", Tag.TAG_STRING);
            for (int i = 0; i < claimedList.size(); i++) {
                claimedQuests.add(claimedList.getString(i));
            }
        }

        if (tag.contains("QuestTargetPositions", Tag.TAG_LIST)) {
            ListTag targetPosList = tag.getList("QuestTargetPositions", Tag.TAG_COMPOUND);
            for (int i = 0; i < targetPosList.size(); i++) {
                CompoundTag pTag = targetPosList.getCompound(i);
                String id = pTag.getString("Id");
                questTargetPositions.put(id, new net.minecraft.core.BlockPos(
                        pTag.getInt("X"), pTag.getInt("Y"), pTag.getInt("Z")));
                if (pTag.contains("Dim")) questTargetDimensions.put(id, pTag.getString("Dim"));
                else questTargetDimensions.remove(id);
            }
        }
    }
}
