package com.pablo.tenseicraft.story;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.entities.WindMasterBossEntity;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.quests.PlayerQuestData;
import com.pablo.tenseicraft.quests.Quest;
import com.pablo.tenseicraft.quests.QuestRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Main story by chapters and acts. Today: Chapter 1 · Act 1 "Awakening (Part 1)".
 * <p>
 * The quest is given automatically when the player joins the world (and pinned in the tracker if nothing else is
 * pinned), and advances by itself through 5 milestones, always in order:
 * <ol>
 *     <li>Talk to Jake in Ciudad Vega</li>
 *     <li>Register at the Adventurers' Guild</li>
 *     <li>Reach RPG Level 10</li>
 *     <li>Defeat Kaelen and learn Dash</li>
 *     <li>Ascend to Rank E: completes the quest and, a few seconds later, announces Act 2 with a title</li>
 * </ol>
 * Progress is always computed from the player's real state, so players of existing worlds are synced at once and
 * never get stuck.
 * <p>
 * Also keeps the Vega NPCs out of Kaelen's duels (see {@link WindMasterBossEntity#isDuelParticipant}).
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class MainStoryEvents {

    public static final String ACT1_QUEST_ID = "story_ch1_act1_awakening";
    public static final int ACT1_STEPS = 6;
    /** Jake already sent the player to find Kaelen (level 10 step). */
    public static final String TAG_KAELEN_BRIEFED = "TenseiStoryKaelenBriefed";
    public static final int ACT1_LEVEL_TARGET = 10;

    public static final String ACT2_AWAKENING_ID = "story_ch1_act2_awakening";
    public static final String ACT2_CATACOMBS_ID = "story_ch1_act2_catacombs";
    public static final int ACT2_CATACOMBS_STEPS = 2;
    public static final String ACT2_CASTLE_ID = "story_ch1_act2_cultist_castle";
    public static final int ACT2_CASTLE_STEPS = 2;
    public static final String ACT3_ABYSS_ID = "story_ch1_act3_abyss_route";
    public static final int ACT3_STEPS = 3;
    public static final String CH2_ACT1_ID = "story_ch2_act1_abyss_mysteries";
    /** Tencs que da Jake al recibir la Nota Cifrada. */
    public static final int CIPHER_TENC_REWARD = 250;

    /** Re-offers the divine audience (closed without finishing, or already Rank A) at most every 5 min. */
    private static final int ABYSS_TALK_RETRY_TICKS = 6000;
    /** When the audience was last sent to each player; Finish is only accepted from someone in this map. */
    private static final java.util.Map<java.util.UUID, Long> ABYSS_TALK_OFFERED = new java.util.concurrent.ConcurrentHashMap<>();
    /** Game tick at which the "CHAPTER II — THE ABYSS" title must be shown (0 = none pending). */
    private static final String TAG_CH2_TITLE_AT = "TenseiStoryCh2TitleAt";

    /** The Story Red Gate fires on every touched tick: 2 s of cooldown per player. */
    private static final int RED_GATE_COOLDOWN_TICKS = 40;
    private static final java.util.Map<java.util.UUID, Long> RED_GATE_LAST = new java.util.concurrent.ConcurrentHashMap<>();

    /** Game tick at which the "Act 2" title must be shown (0 = none pending). */
    private static final String TAG_ACT_TITLE_AT = "TenseiStoryActTitleAt";
    /** Waits until the ascension title, the World Voice and the Unique Skill messages are over. */
    private static final int ACT_TITLE_DELAY = 300;

    private MainStoryEvents() {}

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            syncAct1(player);
            syncAct2(player);
            syncAct3(player);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        RED_GATE_LAST.remove(event.getEntity().getUUID());
        ABYSS_TALK_OFFERED.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if ((player.tickCount + player.getId()) % 40 != 7) return;
        syncAct1(player);
        syncAct2(player);
        syncAct3(player);
        tickPendingActTitle(player);
        tickPendingCh2Title(player);
    }

    // =====================================================================
    // Chapter 1 · Act 1
    // =====================================================================

    /** Milestones reached, counted in order: a later milestone never counts before the earlier ones. */
    public static int computeAct1Progress(ServerPlayer player, PlayerRpgData rpg) {
        if (!rpg.hasMetWorldTraveler()) return 0;
        if (!rpg.isGuildRegistered()) return 1;
        if (rpg.getRpgLevel() < ACT1_LEVEL_TARGET) return 2;
        boolean dash = rpg.hasSkill("agility_dash");
        if (!dash && !player.getPersistentData().getBoolean(TAG_KAELEN_BRIEFED)) return 3;
        if (!dash) return 4;
        if (rpg.getRank().getIndex() < AdventurerRank.E.getIndex()) return 5;
        return 6;
    }

    /**
     * Called by Jake's dialogue. On the "talk to Jake" step (level 10) Jake sends the player to Kaelen, in Altair
     * (or in Vega on worlds without Altair), and the step is done. While the duel is pending he reminds it.
     * Returns the line key, or null when it does not apply.
     */
    public static String onTalkToJakeAboutKaelen(ServerPlayer player) {
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        PlayerRpgData rpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (quests == null || rpg == null || !quests.isQuestActive(ACT1_QUEST_ID)) return null;
        int progress = computeAct1Progress(player, rpg);
        boolean altair = com.pablo.tenseicraft.world.altair.AltairCity.getCenter(player.serverLevel()) != null;
        if (progress == 3) {
            player.getPersistentData().putBoolean(TAG_KAELEN_BRIEFED, true);
            syncAct1(player);
            return altair ? "tenseicraft.story.jake.kaelen_briefing" : "tenseicraft.story.jake.kaelen_briefing_vega";
        }
        if (progress == 4) {
            return altair ? "tenseicraft.story.jake.kaelen_reminder" : "tenseicraft.story.jake.kaelen_reminder_vega";
        }
        return null;
    }

    public static void syncAct1(ServerPlayer player) {
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        PlayerRpgData rpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
        Quest quest = QuestRegistry.getQuest(ACT1_QUEST_ID);
        if (quests == null || rpg == null || quest == null) return;
        if (quests.isQuestClaimed(ACT1_QUEST_ID)) return;

        boolean changed = false;
        boolean justAssigned = false;
        if (!quests.isQuestActive(ACT1_QUEST_ID)) {
            quests.acceptQuest(ACT1_QUEST_ID);
            justAssigned = true;
            changed = true;
            pinIfFree(quests, ACT1_QUEST_ID);
        }

        int previous = quests.getProgress(ACT1_QUEST_ID);
        int computed = Math.min(ACT1_STEPS, computeAct1Progress(player, rpg));

        if (justAssigned && computed < ACT1_STEPS) {
            player.sendSystemMessage(Component.translatable("tenseicraft.quest.new_main.title", quest.getTitle()));
            player.sendSystemMessage(Component.translatable("tenseicraft.quest.new_main.objective",
                    Component.translatable(stepKey(computed))));
            ModNetworking.sendQuestToast(player, quest.titleKey(), computed + "/" + ACT1_STEPS, false);
        }

        if (computed >= ACT1_STEPS) {
            quests.setProgress(ACT1_QUEST_ID, ACT1_STEPS);
            if (quests.completeMainQuestAuto(ACT1_QUEST_ID, player)) {
                changed = true;
                ModNetworking.sendQuestToast(player, quest.titleKey(), ACT1_STEPS + "/" + ACT1_STEPS, true);
                player.getPersistentData().putLong(TAG_ACT_TITLE_AT, player.serverLevel().getGameTime() + ACT_TITLE_DELAY);
                // Act 2 starts right away: go and see Jake
                startQuest(player, quests, ACT2_AWAKENING_ID,
                        Component.translatable("tenseicraft.quest.story_ch1_act2_awakening.objective"));
            }
        } else if (computed != previous) {
            // Normally goes up; it only goes down if a milestone was undone (e.g. a test command)
            quests.setProgress(ACT1_QUEST_ID, computed);
            changed = true;
            if (computed > previous && !justAssigned) {
                ModNetworking.sendQuestToast(player, quest.titleKey(), computed + "/" + ACT1_STEPS, false);
                player.sendSystemMessage(Component.translatable("tenseicraft.quest.story_ch1_act1_awakening.step_done",
                        Component.translatable(stepKey(computed - 1))).withStyle(ChatFormatting.GOLD));
                player.sendSystemMessage(Component.translatable("tenseicraft.quest.story_ch1_act1_awakening.next",
                        Component.translatable(stepKey(computed))).withStyle(ChatFormatting.YELLOW));
                player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.6F, 1.2F);
            }
        }

        if (changed) {
            ModNetworking.syncQuestsToPlayer(player);
        }
    }

    /** Pins the quest in the tracker unless another active main quest is already pinned. */
    private static void pinIfFree(PlayerQuestData quests, String questId) {
        String pinned = quests.getPinnedQuestId();
        Quest pinnedQuest = (pinned == null || pinned.isEmpty()) ? null : QuestRegistry.getQuest(pinned);
        if (pinnedQuest == null || !pinnedQuest.isMain() || !quests.isQuestActive(pinned)) {
            quests.setPinnedQuestId(questId);
        }
    }

    /** Gives a story quest (if not given yet), pins it and announces it. Returns true if it was given now. */
    static boolean startQuest(ServerPlayer player, PlayerQuestData quests, String questId, Component objective) {
        Quest quest = QuestRegistry.getQuest(questId);
        if (quest == null || quests.isQuestActive(questId) || quests.isQuestClaimed(questId)) return false;
        quests.acceptQuest(questId);
        pinIfFree(quests, questId);
        player.sendSystemMessage(Component.translatable("tenseicraft.quest.new_main.title", quest.getTitle()));
        player.sendSystemMessage(Component.translatable("tenseicraft.quest.new_main.objective", objective));
        ModNetworking.sendQuestToast(player, quest.titleKey(), "tenseicraft.quest.objective_toast", false);
        return true;
    }

    // =====================================================================
    // Chapter 1 · Act 2
    // =====================================================================

    /**
     * Catch-up for existing worlds: Act 1 done (or the player is already Rank E+) but Act 2 never started. Gives the
     * "talk to Jake" quest so nobody gets stuck.
     */
    public static void syncAct2(ServerPlayer player) {
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (quests == null || !quests.isQuestClaimed(ACT1_QUEST_ID)) return;
        if (quests.isQuestActive(ACT2_AWAKENING_ID) || quests.isQuestClaimed(ACT2_AWAKENING_ID)) return;
        if (quests.isQuestActive(ACT2_CATACOMBS_ID) || quests.isQuestClaimed(ACT2_CATACOMBS_ID)) return;
        if (startQuest(player, quests, ACT2_AWAKENING_ID,
                Component.translatable("tenseicraft.quest.story_ch1_act2_awakening.objective"))) {
            ModNetworking.syncQuestsToPlayer(player);
        }
    }

    /**
     * Called by Jake's dialogue. If Act 2 (Part 2) is running, or the player is Rank E+ and never got the Catacombs
     * quest, completes the talk and gives (and pins) "Clear the Catacombs". Returns false when it does not apply.
     */
    public static boolean onTalkToJakeAct2(ServerPlayer player) {
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        PlayerRpgData rpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (quests == null || rpg == null) return false;
        boolean active = quests.isQuestActive(ACT2_AWAKENING_ID);
        boolean catacombsKnown = quests.isQuestActive(ACT2_CATACOMBS_ID) || quests.isQuestClaimed(ACT2_CATACOMBS_ID);
        boolean lateStart = rpg.getRank().getIndex() >= AdventurerRank.E.getIndex() && !catacombsKnown;
        if (!active && !lateStart) return false;

        if (!quests.isQuestClaimed(ACT2_AWAKENING_ID)) {
            if (!quests.isQuestActive(ACT2_AWAKENING_ID)) quests.acceptQuest(ACT2_AWAKENING_ID);
            quests.setProgress(ACT2_AWAKENING_ID, 1);
            Quest awakening = QuestRegistry.getQuest(ACT2_AWAKENING_ID);
            if (quests.completeMainQuestAuto(ACT2_AWAKENING_ID, player) && awakening != null) {
                ModNetworking.sendQuestToast(player, awakening.titleKey(), "1/1", true);
            }
        }
        if (!catacombsKnown) {
            startQuest(player, quests, ACT2_CATACOMBS_ID,
                    Component.translatable("tenseicraft.quest.story_ch1_act2_catacombs.step1"));
        }
        ModNetworking.syncQuestsToPlayer(player);
        return true;
    }

    /** The Ossuary Sovereign fell with the player on Floor 3: step 1/2 of "Clear the Catacombs". */
    public static void onCatacombsBossDefeated(ServerPlayer player) {
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (quests == null || !quests.isQuestActive(ACT2_CATACOMBS_ID)) return;
        if (quests.getProgress(ACT2_CATACOMBS_ID) >= 1) return;
        quests.setProgress(ACT2_CATACOMBS_ID, 1);
        Quest quest = QuestRegistry.getQuest(ACT2_CATACOMBS_ID);
        if (quest != null) {
            ModNetworking.sendQuestToast(player, quest.titleKey(), "1/" + ACT2_CATACOMBS_STEPS, false);
        }
        player.sendSystemMessage(Component.translatable("tenseicraft.quest.story_ch1_act2_catacombs.step_done",
                Component.translatable("tenseicraft.quest.story_ch1_act2_catacombs.step1")).withStyle(ChatFormatting.GOLD));
        player.sendSystemMessage(Component.translatable("tenseicraft.quest.story_ch1_act1_awakening.next",
                Component.translatable("tenseicraft.quest.story_ch1_act2_catacombs.step2")).withStyle(ChatFormatting.YELLOW));
        ModNetworking.syncQuestsToPlayer(player);
    }

    /**
     * The player stepped into a Story Red Gate.
     * <ul>
     *   <li>In the Ossuary (Catacombs): completes "Clear the Catacombs" (2/2), gives and pins "The Cultist Castle"
     *       and takes the player (and their nearby Party) into the Castle.</li>
     *   <li>Behind the Castle throne (return portal): back to Vega City in front of the Crypt.</li>
     * </ul>
     */
    public static void onStoryRedGateEntered(ServerPlayer player) {
        long now = player.serverLevel().getGameTime();
        Long last = RED_GATE_LAST.get(player.getUUID());
        if (last != null && now - last >= 0 && now - last < RED_GATE_COOLDOWN_TICKS) return;
        RED_GATE_LAST.put(player.getUUID(), now);

        // Portal de retorno del Castillo de los Cultistas
        if (com.pablo.tenseicraft.world.cultist.CultistCastleManager.isInCastle(player)) {
            com.pablo.tenseicraft.world.catacombs.CatacombsManager.returnToOverworld(player);
            RED_GATE_LAST.put(player.getUUID(), player.serverLevel().getGameTime());
            player.sendSystemMessage(Component.translatable("tenseicraft.cultist_castle.returned")
                    .withStyle(ChatFormatting.GOLD));
            return;
        }

        if (!com.pablo.tenseicraft.world.dimension.ModDimensions.isCatacombs(player.level())) return;

        PlayerRpgData gateRpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (gateRpg == null || gateRpg.getRank().getIndex() < AdventurerRank.B.getIndex()) {
            player.displayClientMessage(Component.translatable("tenseicraft.catacombs.red_gate_rank_locked")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }

        // Quien cruza y su Party cercana en el Osario avanzan juntos en la historia
        advanceIntoCastle(player);
        for (ServerPlayer m : com.pablo.tenseicraft.party.PartyManager.getOnlinePartyMembers(player)) {
            if (m != player && m.isAlive() && m.level() == player.level() && m.distanceToSqr(player) <= 32.0 * 32.0) {
                advanceIntoCastle(m);
            }
        }

        player.playNotifySound(SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, 0.5F, 0.7F);
        com.pablo.tenseicraft.world.cultist.CultistCastleManager.enterCastle(player);
        RED_GATE_LAST.put(player.getUUID(), player.serverLevel().getGameTime());
    }

    /** Completes "Clear the Catacombs" (2/2) if running and gives (and pins) "The Cultist Castle". */
    private static void advanceIntoCastle(ServerPlayer player) {
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (quests != null) {
            if (quests.isQuestActive(ACT2_CATACOMBS_ID)) {
                quests.setProgress(ACT2_CATACOMBS_ID, ACT2_CATACOMBS_STEPS);
                Quest quest = QuestRegistry.getQuest(ACT2_CATACOMBS_ID);
                if (quests.completeMainQuestAuto(ACT2_CATACOMBS_ID, player) && quest != null) {
                    ModNetworking.sendQuestToast(player, quest.titleKey(),
                            ACT2_CATACOMBS_STEPS + "/" + ACT2_CATACOMBS_STEPS, true);
                }
            }
            if (quests.isQuestClaimed(ACT2_CATACOMBS_ID)) {
                startQuest(player, quests, ACT2_CASTLE_ID,
                        Component.translatable("tenseicraft.quest.story_ch1_act2_cultist_castle.step1"));
            }
            ModNetworking.syncQuestsToPlayer(player);
        }

    }

    // =====================================================================
    // Chapter 1 · Act 2 → Act 3: the Cultist Castle and the Encrypted Note
    // =====================================================================

    /** The Grimoire Cultist Leader fell with the player in the Throne Room: step 1/2 of "The Cultist Castle". */
    public static void onCultistCastleBossDefeated(ServerPlayer player) {
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (quests == null || !quests.isQuestActive(ACT2_CASTLE_ID)) return;
        if (quests.getProgress(ACT2_CASTLE_ID) >= 1) return;
        quests.setProgress(ACT2_CASTLE_ID, 1);
        Quest quest = QuestRegistry.getQuest(ACT2_CASTLE_ID);
        if (quest != null) {
            ModNetworking.sendQuestToast(player, quest.titleKey(), "1/" + ACT2_CASTLE_STEPS, false);
        }
        player.sendSystemMessage(Component.translatable("tenseicraft.quest.story_ch1_act2_cultist_castle.step_done",
                Component.translatable("tenseicraft.quest.story_ch1_act2_cultist_castle.step1")).withStyle(ChatFormatting.GOLD));
        player.sendSystemMessage(Component.translatable("tenseicraft.quest.story_ch1_act1_awakening.next",
                Component.translatable("tenseicraft.quest.story_ch1_act2_cultist_castle.step2")).withStyle(ChatFormatting.YELLOW));
        ModNetworking.syncQuestsToPlayer(player);
    }

    /**
     * Called by Jake's dialogue. If the player carries an Encrypted Cult Note: takes one, gives RPG XP (main quest
     * reward) + 250 Tencs, completes "The Cultist Castle" (2/2), gives and pins "Act 3: Road to the Abyss" and shows
     * the "CHAPTER 1 · ACT 3" title. Returns false if the player has no note.
     */
    public static boolean onDeliverCultCipherToJake(ServerPlayer player) {
        net.minecraft.world.item.Item noteItem = com.pablo.tenseicraft.items.ModItems.CULT_CIPHER_NOTE.get();
        var inv = player.getInventory();
        int slot = -1;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).is(noteItem)) {
                slot = i;
                break;
            }
        }
        if (slot < 0) return false;

        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (quests == null) return false;
        inv.getItem(slot).shrink(1);
        inv.setChanged();

        // Nota extra (repetir el Castillo): Jake la guarda, sin volver a pagar
        if (quests.isQuestClaimed(ACT2_CASTLE_ID)) {
            player.sendSystemMessage(Component.translatable("tenseicraft.story.jake.cipher_extra")
                    .withStyle(ChatFormatting.YELLOW));
            return true;
        }

        if (!quests.isQuestActive(ACT2_CASTLE_ID)) quests.acceptQuest(ACT2_CASTLE_ID);
        quests.setProgress(ACT2_CASTLE_ID, ACT2_CASTLE_STEPS);
        Quest castle = QuestRegistry.getQuest(ACT2_CASTLE_ID);
        if (quests.completeMainQuestAuto(ACT2_CASTLE_ID, player) && castle != null) {
            ModNetworking.sendQuestToast(player, castle.titleKey(), ACT2_CASTLE_STEPS + "/" + ACT2_CASTLE_STEPS, true);
        }
        com.pablo.tenseicraft.economy.TencEconomyHelper.deposit(player, CIPHER_TENC_REWARD);
        player.sendSystemMessage(Component.translatable("tenseicraft.story.jake.cipher_reward", CIPHER_TENC_REWARD)
                .withStyle(ChatFormatting.GOLD));

        startQuest(player, quests, ACT3_ABYSS_ID,
                Component.translatable("tenseicraft.quest.story_ch1_act3_abyss_route.step1"));
        ModNetworking.syncQuestsToPlayer(player);
        ModNetworking.syncToPlayer(player);

        player.connection.send(new ClientboundSetTitlesAnimationPacket(20, 100, 30));
        player.connection.send(new ClientboundSetTitleTextPacket(
                Component.translatable("tenseicraft.story.ch1.act3.title").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD)));
        player.connection.send(new ClientboundSetSubtitleTextPacket(
                Component.translatable("tenseicraft.story.ch1.act3.subtitle").withStyle(ChatFormatting.LIGHT_PURPLE)));
        player.sendSystemMessage(Component.translatable("tenseicraft.story.ch1.act3.chat")
                .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
        player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.6F, 0.8F);
        player.playNotifySound(SoundEvents.WITHER_AMBIENT, SoundSource.PLAYERS, 0.3F, 0.6F);
        return true;
    }

    // =====================================================================
    // Chapter 1 · Act 3 "Awakening (Part 3)" → Chapter 2 · Act 1 "The Abyss"
    // =====================================================================

    /**
     * Slow sync of Act 3 and Chapter 2: remembers Abyss visits, skips Act 3 for whoever already reached the Abyss
     * through their faction, re-offers the divine audience when it is due, starts Chapter 2 if it was missed and
     * completes "Mysteries of the Abyss" once the player holds Voidsteel.
     */
    public static void syncAct3(ServerPlayer player) {
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        PlayerRpgData rpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (quests == null || rpg == null || player.getServer() == null) return;
        AbyssStoryData story = AbyssStoryData.get(player.getServer());
        if (com.pablo.tenseicraft.world.dimension.ModDimensions.isAbyssRift(player.level())) {
            story.markVisited(player.getUUID());
        }

        if (quests.isQuestActive(ACT3_ABYSS_ID)) {
            if (hasFactionAbyssAccess(player, rpg, story)) {
                // Already reached the Abyss through a faction: the whole act is skipped
                story.grantGrace(player.getUUID());
                completeAct3(player, quests);
                player.sendSystemMessage(Component.translatable("tenseicraft.story.ch1.act3.skipped")
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
                startChapter2(player, quests, 160);
                ModNetworking.syncQuestsToPlayer(player);
                return;
            }
            if (quests.getProgress(ACT3_ABYSS_ID) >= 2 && rpg.getRank() == AdventurerRank.A
                    && !story.hasGrace(player.getUUID())) {
                offerDivineAbyssTalkFallback(player, rpg);
            }
        } else if (quests.isQuestClaimed(ACT3_ABYSS_ID)
                && !quests.isQuestActive(CH2_ACT1_ID) && !quests.isQuestClaimed(CH2_ACT1_ID)) {
            startChapter2(player, quests, 40);
            ModNetworking.syncQuestsToPlayer(player);
        }

        if (quests.isQuestActive(CH2_ACT1_ID) && hasVoidsteel(player)) {
            completeChapter2Act1(player, quests);
        }
    }

    /** Connect Realities (Cultist hunt) or an Abyss visit already open the way: Act 3 is not needed. */
    private static boolean hasFactionAbyssAccess(ServerPlayer player, PlayerRpgData rpg, AbyssStoryData story) {
        return rpg.hasSkill("connect_realities") || story.hasVisited(player.getUUID());
    }

    /**
     * Called by Jake's dialogue. Returns Jake's Act 3 line, or null if Act 3 is not running. Step 1 → 1/3: Jake knows
     * nothing about the Abyss and sends the player to Alice or Rufus.
     */
    public static String onTalkToJakeAct3(ServerPlayer player) {
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (quests == null || !quests.isQuestActive(ACT3_ABYSS_ID)) return null;
        int progress = quests.getProgress(ACT3_ABYSS_ID);
        if (progress <= 0) {
            advanceAct3(player, quests, 1);
            return "tenseicraft.story.jake.abyss_unknown";
        }
        return progress == 1 ? "tenseicraft.story.jake.abyss_reminder" : "tenseicraft.story.jake.abyss_pray";
    }

    /**
     * Called by Alice (Spiritual Reapers) and Rufus (Court Mages). Only on step 2 of Act 3: answers that it is secret
     * (not a member) or that the player must climb the hierarchy (member), and advances to 2/3 either way. Returns the
     * dialogue key, or null when it does not apply.
     */
    public static String onAskAboutAbyss(ServerPlayer player, com.pablo.tenseicraft.data.FactionType faction) {
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        PlayerRpgData rpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (quests == null || rpg == null || !quests.isQuestActive(ACT3_ABYSS_ID)) return null;
        if (quests.getProgress(ACT3_ABYSS_ID) != 1) return null;

        boolean court = faction == com.pablo.tenseicraft.data.FactionType.COURT_MAGES;
        boolean member = court
                ? rpg.hasCourtGrimoire() || rpg.getFactionStanding(faction) > 0
                : rpg.hasReceivedSpiritualSword() || rpg.getFactionStanding(faction) > 0;
        advanceAct3(player, quests, 2);
        return "tenseicraft.story.abyss." + (court ? "rufus" : "alice") + (member ? ".member" : ".secret");
    }

    /** Sets Act 3 progress, announces the finished step and the next one. */
    private static void advanceAct3(ServerPlayer player, PlayerQuestData quests, int progress) {
        quests.setProgress(ACT3_ABYSS_ID, progress);
        Quest quest = QuestRegistry.getQuest(ACT3_ABYSS_ID);
        if (quest != null) {
            ModNetworking.sendQuestToast(player, quest.titleKey(), progress + "/" + ACT3_STEPS, false);
        }
        String base = "tenseicraft.quest." + ACT3_ABYSS_ID;
        player.sendSystemMessage(Component.translatable(base + ".step_done",
                Component.translatable(base + ".step" + progress)).withStyle(ChatFormatting.GOLD));
        if (progress < ACT3_STEPS) {
            player.sendSystemMessage(Component.translatable("tenseicraft.quest.story_ch1_act1_awakening.next",
                    Component.translatable(base + ".step" + (progress + 1))).withStyle(ChatFormatting.YELLOW));
        }
        player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.6F, 1.2F);
        ModNetworking.syncQuestsToPlayer(player);
    }

    private static void completeAct3(ServerPlayer player, PlayerQuestData quests) {
        if (!quests.isQuestActive(ACT3_ABYSS_ID)) return;
        quests.setProgress(ACT3_ABYSS_ID, ACT3_STEPS);
        Quest quest = QuestRegistry.getQuest(ACT3_ABYSS_ID);
        if (quests.completeMainQuestAuto(ACT3_ABYSS_ID, player) && quest != null) {
            ModNetworking.sendQuestToast(player, quest.titleKey(), ACT3_STEPS + "/" + ACT3_STEPS, true);
        }
    }

    /** True while the player is on step 3 of Act 3 and has not had the audience with their God yet. */
    public static boolean isAwaitingDivineAbyssTalk(ServerPlayer player) {
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (quests == null || player.getServer() == null) return false;
        return quests.isQuestActive(ACT3_ABYSS_ID) && quests.getProgress(ACT3_ABYSS_ID) >= 2
                && !AbyssStoryData.get(player.getServer()).hasGrace(player.getUUID());
    }

    /** Opens the divine audience (DivineLoreDialogueScreen) on the client and remembers that it was offered. */
    public static void sendDivineAbyssTalk(ServerPlayer player, com.pablo.tenseicraft.data.GreekGod god) {
        if (god == null) return;
        ABYSS_TALK_OFFERED.put(player.getUUID(), player.serverLevel().getGameTime());
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,
                new com.pablo.tenseicraft.network.OpenDivineAbyssTalkPayload(god.getId()));
    }

    /** For Rank A players who reached step 3 already ascended, or who closed the audience without finishing it. */
    private static void offerDivineAbyssTalkFallback(ServerPlayer player, PlayerRpgData rpg) {
        if (player.tickCount < 200) return; // let the world finish loading after login
        if (com.pablo.tenseicraft.world.trial.WarGodTrialManager.isInTrial(player.getUUID())) return;
        if (com.pablo.tenseicraft.world.dimension.ModDimensions.isAstral(player.serverLevel())) return;
        long now = player.serverLevel().getGameTime();
        Long last = ABYSS_TALK_OFFERED.get(player.getUUID());
        if (last != null && now - last >= 0 && now - last < ABYSS_TALK_RETRY_TICKS) return;
        sendDivineAbyssTalk(player, com.pablo.tenseicraft.data.GreekGod.fromId(rpg.getPatronGodId()));
    }

    /**
     * Called by FinishDivineAbyssTalkPayload when the player picks "Receive the Portal Grace". Grants the Prayer
     * Grace (persistent, by UUID), completes Act 3, shows "CHAPTER II — THE ABYSS" and gives (and pins)
     * "Mysteries of the Abyss". Ignored if the audience was never offered to this player.
     */
    public static void onDivineAbyssTalkFinished(ServerPlayer player) {
        if (player.getServer() == null) return;
        if (ABYSS_TALK_OFFERED.remove(player.getUUID()) == null) return;
        boolean first = AbyssStoryData.get(player.getServer()).grantGrace(player.getUUID());
        com.pablo.tenseicraft.world.trial.WarGodTrialManager.onDivineAbyssTalkFinished(player);

        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (quests != null) {
            completeAct3(player, quests);
            if (quests.isQuestClaimed(ACT3_ABYSS_ID)) {
                startChapter2(player, quests, 60);
            }
            ModNetworking.syncQuestsToPlayer(player);
        }
        if (first) {
            player.sendSystemMessage(Component.translatable("tenseicraft.story.abyss.grace_received")
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
            player.playNotifySound(SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.8F, 0.7F);
        }
    }

    /** True if the player already received the Prayer Grace to open a crying obsidian frame into the Abyss. */
    public static boolean canPrayOpenAbyssPortal(ServerPlayer player) {
        return player.getServer() != null && AbyssStoryData.get(player.getServer()).hasGrace(player.getUUID());
    }

    /** Gives (and pins) Chapter 2 · Act 1 and schedules its title (shown once the player is out of the Astral Plane). */
    private static void startChapter2(ServerPlayer player, PlayerQuestData quests, int titleDelay) {
        if (startQuest(player, quests, CH2_ACT1_ID,
                Component.translatable("tenseicraft.quest.story_ch2_act1_abyss_mysteries.step1"))) {
            player.getPersistentData().putLong(TAG_CH2_TITLE_AT, player.serverLevel().getGameTime() + titleDelay);
        }
    }

    private static void tickPendingCh2Title(ServerPlayer player) {
        long at = player.getPersistentData().getLong(TAG_CH2_TITLE_AT);
        if (at <= 0L || player.serverLevel().getGameTime() < at) return;
        if (com.pablo.tenseicraft.world.dimension.ModDimensions.isAstral(player.serverLevel())) return;
        player.getPersistentData().remove(TAG_CH2_TITLE_AT);

        player.connection.send(new ClientboundSetTitlesAnimationPacket(20, 100, 30));
        player.connection.send(new ClientboundSetTitleTextPacket(
                Component.translatable("tenseicraft.story.ch2.act1.title").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD)));
        player.connection.send(new ClientboundSetSubtitleTextPacket(
                Component.translatable("tenseicraft.story.ch2.act1.subtitle").withStyle(ChatFormatting.LIGHT_PURPLE)));
        player.sendSystemMessage(Component.translatable("tenseicraft.story.ch2.act1.chat")
                .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
        player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.6F, 0.7F);
        player.playNotifySound(SoundEvents.PORTAL_AMBIENT, SoundSource.PLAYERS, 0.4F, 0.6F);
    }

    private static boolean hasVoidsteel(ServerPlayer player) {
        net.minecraft.world.item.Item raw = com.pablo.tenseicraft.items.ModItems.RAW_VOIDSTEEL.get();
        net.minecraft.world.item.Item ingot = com.pablo.tenseicraft.items.ModItems.VOIDSTEEL_INGOT.get();
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            var stack = inv.getItem(i);
            if (stack.is(raw) || stack.is(ingot)) return true;
        }
        return false;
    }

    private static void completeChapter2Act1(ServerPlayer player, PlayerQuestData quests) {
        quests.setProgress(CH2_ACT1_ID, 1);
        Quest quest = QuestRegistry.getQuest(CH2_ACT1_ID);
        if (quests.completeMainQuestAuto(CH2_ACT1_ID, player) && quest != null) {
            ModNetworking.sendQuestToast(player, quest.titleKey(), "1/1", true);
            player.sendSystemMessage(Component.translatable("tenseicraft.quest.story_ch2_act1_abyss_mysteries.done")
                    .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC));
            player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.6F, 1.0F);
        }
        // Cap. 2 · Acto 2: Jake tiene noticias del ejército
        Chapter2Story.onAct1Completed(player, quests);
        ModNetworking.syncQuestsToPlayer(player);
    }

    /**
     * Persistent Abyss story state in the Overworld, by player UUID (survives deaths and restarts without touching
     * PlayerRpgData): who received the Prayer Grace and who has already set foot in the Abyss.
     */
    public static final class AbyssStoryData extends net.minecraft.world.level.saveddata.SavedData {
        private final java.util.Set<java.util.UUID> graced = new java.util.HashSet<>();
        private final java.util.Set<java.util.UUID> visited = new java.util.HashSet<>();
        /** Alguien de este mundo derrotó al Coloso del Abismo: desde entonces hay Colosos en las invasiones. */
        private boolean colossusDefeated;

        public static AbyssStoryData get(net.minecraft.server.MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(
                    new net.minecraft.world.level.saveddata.SavedData.Factory<>(AbyssStoryData::new, AbyssStoryData::load),
                    "tenseicraft_abyss_story");
        }

        public static AbyssStoryData load(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider provider) {
            AbyssStoryData d = new AbyssStoryData();
            readUuids(tag, "Graced", d.graced);
            readUuids(tag, "Visited", d.visited);
            d.colossusDefeated = tag.getBoolean("ColossusDefeated");
            return d;
        }

        @Override
        public net.minecraft.nbt.CompoundTag save(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider provider) {
            writeUuids(tag, "Graced", graced);
            writeUuids(tag, "Visited", visited);
            tag.putBoolean("ColossusDefeated", colossusDefeated);
            return tag;
        }

        private static void readUuids(net.minecraft.nbt.CompoundTag tag, String key, java.util.Set<java.util.UUID> out) {
            net.minecraft.nbt.ListTag list = tag.getList(key, net.minecraft.nbt.Tag.TAG_INT_ARRAY);
            for (int i = 0; i < list.size(); i++) {
                out.add(net.minecraft.nbt.NbtUtils.loadUUID(list.get(i)));
            }
        }

        private static void writeUuids(net.minecraft.nbt.CompoundTag tag, String key, java.util.Set<java.util.UUID> in) {
            net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
            for (java.util.UUID id : in) list.add(net.minecraft.nbt.NbtUtils.createUUID(id));
            tag.put(key, list);
        }

        public boolean hasGrace(java.util.UUID id) {
            return graced.contains(id);
        }

        /** @return true if the grace is new for this player. */
        public boolean grantGrace(java.util.UUID id) {
            boolean added = graced.add(id);
            if (added) setDirty();
            return added;
        }

        public boolean hasVisited(java.util.UUID id) {
            return visited.contains(id);
        }

        public void markVisited(java.util.UUID id) {
            if (visited.add(id)) setDirty();
        }

        public boolean isColossusDefeated() {
            return colossusDefeated;
        }

        /** @return true si es la primera vez en este mundo. */
        public boolean markColossusDefeated() {
            if (colossusDefeated) return false;
            colossusDefeated = true;
            setDirty();
            return true;
        }
    }

    /** Text of milestone {@code index} (0..5). */
    public static String stepKey(int index) {
        int clamped = Math.max(0, Math.min(ACT1_STEPS - 1, index));
        return "tenseicraft.quest.story_ch1_act1_awakening.step" + (clamped + 1);
    }

    private static void tickPendingActTitle(ServerPlayer player) {
        long at = player.getPersistentData().getLong(TAG_ACT_TITLE_AT);
        if (at <= 0L || player.serverLevel().getGameTime() < at) return;
        if (com.pablo.tenseicraft.world.dimension.ModDimensions.isAstral(player.serverLevel())) return; // wait to wake up
        player.getPersistentData().remove(TAG_ACT_TITLE_AT);

        player.connection.send(new ClientboundSetTitlesAnimationPacket(15, 80, 25));
        player.connection.send(new ClientboundSetTitleTextPacket(
                Component.translatable("tenseicraft.story.ch1.act2.title").withStyle(ChatFormatting.GOLD)));
        player.connection.send(new ClientboundSetSubtitleTextPacket(
                Component.translatable("tenseicraft.story.ch1.act2.subtitle").withStyle(ChatFormatting.YELLOW)));
        player.sendSystemMessage(Component.translatable("tenseicraft.story.ch1.act2.chat")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC));
        player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.4F, 0.8F);
    }

    // =====================================================================
    // Kaelen's duel: Vega NPCs (guards, adventurers, golems) stay out
    // =====================================================================

    @SubscribeEvent
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        if (event.getNewAboutToBeSetTarget() instanceof WindMasterBossEntity boss
                && !(event.getEntity() instanceof WindMasterBossEntity)
                && !boss.isDuelParticipant(event.getEntity())) {
            event.setCanceled(true);
        }
    }
}
