package com.pablo.tenseicraft.story;

import com.pablo.tenseicraft.advancements.ModAdvancements;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.entities.MiraiCaptainNpcEntity;
import com.pablo.tenseicraft.events.AmuletXpEvents;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.quests.PlayerQuestData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Iniciación de los Segadores Espirituales: Alice entrega la espada, el jugador descubre su nombre, vence a
 * Redfox (ya es Segador oficial), despierta la espada y recibe el emblema para ver a la Capitana Mirai.
 * <p>
 * El paso actual se deduce siempre de los datos guardados, así que sirve igual en cliente y servidor.
 */
public final class ReaperInitiation {

    public static final String Q_SWORD_NAME = "reaper_sword_name";
    public static final String Q_AWAKEN = "reaper_awaken_sword";
    /** Misión antigua de escuadrón: quien ya la cumplió puede cobrar el emblema. */
    private static final String LEGACY_SQUAD = "reaper_squad_voidborns";
    private static final String LEGACY_TRIAL = "alice_spiritual_trial";

    /** Afinidad con la que una hoja sin nombre pide que la llamen. */
    public static final int AFFINITY_TO_NAME = 50;
    /** Energía que pedía el sistema anterior (200 XP = lista para nombrar). */
    private static final int LEGACY_XP_TO_NAME = 200;

    public enum Stage { RANK_LOCKED, RECEIVE_SWORD, FIND_NAME, REDFOX, AWAKEN, CLAIM_EMBLEM, DONE }

    private ReaperInitiation() {}

    public static Stage stageOf(Player player) {
        PlayerRpgData rpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (rpg.isReaperEmblemUnlocked()) return Stage.DONE;
        if (!rpg.hasReceivedSpiritualSword()) {
            return rpg.getRank().getIndex() < AdventurerRank.D.getIndex() ? Stage.RANK_LOCKED : Stage.RECEIVE_SWORD;
        }
        if (!rpg.isReaperOfficial()) return rpg.isSwordNameSpoken() ? Stage.REDFOX : Stage.FIND_NAME;
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        boolean squadDone = quests.isCompleted(LEGACY_SQUAD) || quests.isQuestClaimed(LEGACY_SQUAD);
        return squadDone || MiraiCaptainNpcEntity.hasAwakenedSwordOrPrimordial(player, rpg)
                ? Stage.CLAIM_EMBLEM : Stage.AWAKEN;
    }

    /** Alice no se marcha mientras alguien cercano depende de ella para seguir. */
    public static boolean isWaitingForAlice(Player player) {
        return switch (stageOf(player)) {
            case FIND_NAME, REDFOX, CLAIM_EMBLEM -> true;
            default -> false;
        };
    }

    /** Alice entrega la primera espada, todavía sin nombre. */
    public static void giveSword(ServerPlayer player) {
        PlayerRpgData rpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
        rpg.unlockSkill("magic_affinity");
        rpg.setReceivedSpiritualSword(true);
        rpg.setReaperOfficial(false);
        rpg.setSwordNameSpoken(false);
        ItemStack sword = new ItemStack(ModItems.SPIRITUAL_SWORD.get());
        if (!player.addItem(sword)) player.drop(sword, false);
        ModAdvancements.award(player, ModAdvancements.OBTAIN_SPIRITUAL_SWORD);
        accept(player, Q_SWORD_NAME);
        ModNetworking.syncToPlayer(player);
    }

    /** Redfox reconoce al aspirante: desde aquí es Segador oficial. */
    public static void becomeOfficial(ServerPlayer player) {
        PlayerRpgData rpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        quests.claimReward(Q_SWORD_NAME, player);
        rpg.setRedfoxCombatTrialCompleted(true);
        rpg.setReaperOfficial(true);
        ModNetworking.syncToPlayer(player);
        ModNetworking.syncQuestsToPlayer(player);
    }

    /** Avanza lo que corresponda al hablar con Alice y devuelve la clave de lo que dice; null si ya terminó. */
    public static String talkToAlice(ServerPlayer player) {
        PlayerRpgData rpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        return switch (stageOf(player)) {
            case RANK_LOCKED -> "tenseicraft.npc.alice.dialogue.rank_d_required";
            case RECEIVE_SWORD -> "tenseicraft.npc.alice.dialogue.offer_sword";
            case FIND_NAME -> "tenseicraft.npc.alice.dialogue.find_name";
            case REDFOX -> {
                if (quests.claimReward(Q_SWORD_NAME, player)) {
                    ModNetworking.syncQuestsToPlayer(player);
                    ModNetworking.syncToPlayer(player);
                }
                yield rpg.hasPrimordialDestiny()
                        ? "tenseicraft.npc.alice.dialogue.redfox_nameless" : "tenseicraft.npc.alice.dialogue.redfox";
            }
            case AWAKEN -> accept(player, Q_AWAKEN)
                    ? "tenseicraft.npc.alice.dialogue.awaken_intro" : "tenseicraft.npc.alice.dialogue.awaken_progress";
            case CLAIM_EMBLEM -> "tenseicraft.npc.alice.dialogue.emblem_ready";
            case DONE -> null;
        };
    }

    /** Cierra la iniciación. Devuelve false si todavía no corresponde. */
    public static boolean claimEmblem(ServerPlayer player) {
        if (stageOf(player) != Stage.CLAIM_EMBLEM) return false;
        PlayerRpgData rpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (quests.isCompleted(LEGACY_SQUAD)) quests.claimReward(LEGACY_SQUAD, player);
        if (quests.isQuestClaimed(LEGACY_SQUAD)) {
            quests.markClaimed(Q_AWAKEN); // Ya cobró la recompensa equivalente
        } else {
            quests.acceptQuest(Q_AWAKEN);
            quests.setProgress(Q_AWAKEN, 1);
            quests.claimReward(Q_AWAKEN, player);
        }
        rpg.setReaperEmblemUnlocked(true);
        ItemStack emblem = new ItemStack(ModItems.REAPER_EMBLEM.get());
        if (!player.addItem(emblem)) player.drop(emblem, false);
        ModNetworking.syncQuestsToPlayer(player);
        ModNetworking.syncToPlayer(player);
        return true;
    }

    /** Revisión periódica en el servidor: espadas, misiones y partidas anteriores a esta iniciación. */
    public static void refresh(ServerPlayer player) {
        PlayerRpgData rpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        boolean boundSword = false;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!(stack.getItem() instanceof SpiritualSwordItem)) continue;
            if (SpiritualSwordItem.isSoulBound(stack)) {
                boundSword |= player.getStringUUID().equals(SpiritualSwordItem.getOwnerUUID(stack));
            } else {
                refreshUnboundSword(player, stack);
            }
        }

        boolean rpgChanged = false;
        boolean questsChanged = false;
        if (boundSword && rpg.hasReceivedSpiritualSword() && !rpg.isSwordNameSpoken()) {
            rpg.setSwordNameSpoken(true);
            rpgChanged = true;
        }
        // La purga y la caza de escuadrón ya no existen: se retiran si quedaron a medias
        if (rpg.isAliceQuestActive() && !rpg.hasReceivedSpiritualSword()) {
            rpg.setAliceQuestActive(false);
            rpgChanged = true;
        }
        if (quests.isQuestActive(LEGACY_TRIAL)) questsChanged |= quests.failQuest(LEGACY_TRIAL);

        Stage stage = stageOf(player);
        if (quests.isQuestActive(LEGACY_SQUAD) && !quests.isCompleted(LEGACY_SQUAD)) {
            questsChanged |= quests.failQuest(LEGACY_SQUAD);
            if (stage == Stage.AWAKEN) accept(player, Q_AWAKEN);
        }
        if (rpg.isReaperOfficial() && !quests.isQuestClaimed(Q_SWORD_NAME)) {
            quests.markClaimed(Q_SWORD_NAME);
            questsChanged = true;
        }
        if (stage == Stage.DONE && !quests.isQuestClaimed(Q_AWAKEN)) {
            quests.markClaimed(Q_AWAKEN);
            questsChanged = true;
        }
        if (stage == Stage.FIND_NAME && !quests.isQuestActive(Q_SWORD_NAME)) accept(player, Q_SWORD_NAME);
        if (rpg.isSwordNameSpoken()) questsChanged |= complete(player, quests, Q_SWORD_NAME);
        if (stage == Stage.CLAIM_EMBLEM) questsChanged |= complete(player, quests, Q_AWAKEN);

        if (rpgChanged) ModNetworking.syncToPlayer(player);
        if (questsChanged) ModNetworking.syncQuestsToPlayer(player);
    }

    /** Convierte la energía del sistema anterior en afinidad y avisa cuando la hoja quiere ser nombrada. */
    public static void refreshUnboundSword(ServerPlayer player, ItemStack sword) {
        int stored = SpiritualSwordItem.getStoredXp(sword);
        if (stored > 0) {
            int converted = Math.min(AFFINITY_TO_NAME, stored * AFFINITY_TO_NAME / LEGACY_XP_TO_NAME);
            if (SpiritualSwordItem.getAffinity(sword) < converted) SpiritualSwordItem.setAffinity(sword, converted);
            SpiritualSwordItem.setStoredXp(sword, 0);
        }
        if (!SpiritualSwordItem.isReadyToName(sword) && SpiritualSwordItem.getAffinity(sword) >= AFFINITY_TO_NAME) {
            SpiritualSwordItem.setReadyToName(sword, true);
            AmuletXpEvents.notifySwordReadyToName(player);
        }
    }

    private static boolean accept(ServerPlayer player, String questId) {
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (!quests.acceptQuest(questId)) return false;
        ModNetworking.sendQuestToast(player, "tenseicraft.quest." + questId + ".title", "0/1", false);
        ModNetworking.syncQuestsToPlayer(player);
        return true;
    }

    private static boolean complete(ServerPlayer player, PlayerQuestData quests, String questId) {
        if (!quests.isQuestActive(questId) || quests.isCompleted(questId)) return false;
        quests.setProgress(questId, 1);
        ModNetworking.sendQuestToast(player, "tenseicraft.quest." + questId + ".title", "1/1", true);
        return true;
    }
}
