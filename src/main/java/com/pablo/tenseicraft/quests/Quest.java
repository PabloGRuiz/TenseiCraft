package com.pablo.tenseicraft.quests;

import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.FactionType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

public record Quest(
        String id,
        String titleKey,
        String descKey,
        @Nullable String objectiveKey,
        AdventurerRank requiredRank,
        QuestType type,
        int targetCount,
        int targetRankIndex,
        int rewardXp,
        @Nullable Item rewardItem,
        int rewardItemCount,
        int rewardReputation,
        @Nullable Item requiredItem,
        boolean isBoardContract,
        boolean isMain,
        @Nullable String prerequisiteId,
        @Nullable FactionType faction,
        int rewardFactionStanding,
        @Nullable String targetMobId,
        boolean repeatable) {
    // Atajo para contratos del tablón rotativo y misiones secundarias del Gremio
    public Quest(String id, String titleKey, String descKey, AdventurerRank requiredRank,
            QuestType type, int targetCount, int targetRankIndex, int rewardXp,
            @Nullable Item rewardItem, int rewardItemCount, int rewardReputation,
            @Nullable Item requiredItem, boolean isBoardContract) {
        this(id, titleKey, descKey, null, requiredRank, type, targetCount, targetRankIndex,
                rewardXp, rewardItem, rewardItemCount, rewardReputation, requiredItem, isBoardContract, false, null,
                FactionType.ADVENTURERS_GUILD, Math.max(15, rewardReputation), null, false);
    }

    // Atajo para misiones estáticas del Gremio (sin requisitos de objeto)
    public Quest(String id, String titleKey, String descKey, AdventurerRank requiredRank,
            QuestType type, int targetCount, int targetRankIndex, int rewardXp,
            @Nullable Item rewardItem, int rewardItemCount) {
        this(id, titleKey, descKey, null, requiredRank, type, targetCount, targetRankIndex,
                rewardXp, rewardItem, rewardItemCount, 15, null, false, false, null,
                FactionType.ADVENTURERS_GUILD, 15, null, false);
    }

    public static Quest mainQuest(String id, String titleKey, String descKey, String objectiveKey,
            int targetCount, @Nullable String prerequisiteId) {
        return new Quest(id, titleKey, descKey, objectiveKey, AdventurerRank.F, QuestType.MAIN_MILESTONE,
                targetCount, 0, 0, null, 0, 0, null,
                false, true, prerequisiteId,
                FactionType.ADVENTURERS_GUILD, 0, null, false);
    }

    public static Quest factionQuest(String id, String title, String desc, FactionType faction,
            AdventurerRank requiredRank, QuestType type, int targetCount, @Nullable String targetMobId,
            int rewardXp, @Nullable Item rewardItem, int rewardItemCount,
            int rewardFactionStanding, boolean repeatable) {
        return new Quest(id, title, desc, null, requiredRank, type, targetCount, 0,
                rewardXp, rewardItem, rewardItemCount,
                faction == FactionType.ADVENTURERS_GUILD ? rewardFactionStanding : 0,
                null, false, false, null,
                faction, rewardFactionStanding, targetMobId, repeatable);
    }

    public Component getTitle() {
        if (titleKey != null && (titleKey.startsWith("tenseicraft.") || titleKey.startsWith("quest."))) {
            return Component.translatable(titleKey);
        }
        return Component.literal(titleKey != null ? titleKey : id);
    }

    public Component getDescription() {
        if (descKey != null && (descKey.startsWith("tenseicraft.") || descKey.startsWith("quest."))) {
            return Component.translatable(descKey);
        }
        return Component.literal(descKey != null ? descKey : "");
    }

    public Component getObjective() {
        if (objectiveKey != null && !objectiveKey.isEmpty()) {
            if (objectiveKey.startsWith("tenseicraft.") || objectiveKey.startsWith("quest.")) {
                return Component.translatable(objectiveKey);
            }
            return Component.literal(objectiveKey);
        }
        return getDescription();
    }

    public ItemStack createRewardItemStack() {
        if (rewardItem != null && rewardItem != Items.AIR && rewardItemCount > 0) {
            return new ItemStack(rewardItem, rewardItemCount);
        }
        return ItemStack.EMPTY;
    }
}
