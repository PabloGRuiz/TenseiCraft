package com.pablo.tenseicraft.client.gui.dialogue;

import com.pablo.tenseicraft.client.gui.AliceTechniquesShopScreen;
import com.pablo.tenseicraft.client.gui.RpgQuestsScreen;
import com.pablo.tenseicraft.client.gui.dialogue.NpcOptions.Group;
import com.pablo.tenseicraft.court.CourtProgress;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.entities.MiraiCaptainNpcEntity;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.magic.SpecialGrimoireHelper;
import com.pablo.tenseicraft.network.NpcDialogueActionPayload;
import com.pablo.tenseicraft.quests.PatronFavorQuests;
import com.pablo.tenseicraft.story.ReaperInitiation;
import net.minecraft.network.chat.Component;

/** Opciones de los NPCs de historia y de facción: Alice, Mirai, Redfox, Rufus, Erika, Kaelen, los patronos y tiendas. */
final class StoryNpcOptions {

    private static final String ALICE = "tenseicraft.social.alice.";
    private static final String COURT = "tenseicraft.social.elder_wizard.";
    private static final String MIRAI = "tenseicraft.social.mirai.";

    private StoryNpcOptions() {
    }

    // ------------------------------------------------------------------ Segadores

    static void alice(NpcOptions o) {
        ReaperInitiation.Stage stage = ReaperInitiation.stageOf(o.player);
        switch (stage) {
            case RANK_LOCKED -> o.locked(Group.QUESTS, ALICE + "rank_d_locked");
            case RECEIVE_SWORD -> o.sendAlert(Group.QUESTS, ALICE + "claim_sword", NpcDialogueActionPayload.ACTION_ALICE_CLAIM_REWARD);
            case FIND_NAME -> o.locked(Group.QUESTS, ALICE + "find_name");
            case REDFOX -> o.add(Group.QUESTS, Component.translatable(ALICE + "trial2_duel"),
                    Component.translatable(ALICE + "trial2_duel.tooltip"), true, true, () -> {
                        o.sender(NpcDialogueActionPayload.ACTION_ALICE_START_REDFOX_TRIAL).run();
                        o.screen.onClose();
                    });
            case AWAKEN -> o.locked(Group.QUESTS, ALICE + "awaken");
            case CLAIM_EMBLEM -> o.sendAlert(Group.QUESTS, ALICE + "claim_emblem", NpcDialogueActionPayload.ACTION_ALICE_CLAIM_EMBLEM);
            default -> { }
        }
        if (stage == ReaperInitiation.Stage.RANK_LOCKED || stage == ReaperInitiation.Stage.RECEIVE_SWORD
                || !o.data.hasReceivedSpiritualSword()) return;

        if (o.rankAtLeast(AdventurerRank.D)) {
            o.openScreen(Group.QUESTS, ALICE + "abyss_contracts", ALICE + "abyss_contracts.tooltip", () -> new RpgQuestsScreen(o.screen));
        } else {
            o.locked(Group.QUESTS, ALICE + "abyss_contracts_locked");
        }
        o.openScreen(Group.SERVICES, ALICE + "shop", ALICE + "shop.tooltip", () -> new AliceTechniquesShopScreen(o.screen));
        if (o.spiritualSword() == null) {
            o.send(Group.SERVICES, ALICE + "replace_sword", NpcDialogueActionPayload.ACTION_ALICE_BUY_REPLACEMENT_SWORD);
        }
        if (!o.npc.isDevoted() && o.npc.affinity() < 50) {
            o.locked(Group.SERVICES, ALICE + "support_locked");
        } else if (o.npc.isHiredByPlayer()) {
            String time = o.hireTimeLeft();
            o.locked(Group.SERVICES, Component.translatable(ALICE + "support_active_time", time),
                    Component.translatable(ALICE + "support_active.tooltip", time));
        } else {
            o.send(Group.SERVICES, ALICE + "support_hire_time", ALICE + "support_hire.tooltip",
                    NpcDialogueActionPayload.ACTION_ALICE_HIRE_SUPPORT);
        }
        o.send(Group.SERVICES, ALICE + "reroll", NpcDialogueActionPayload.ACTION_ALICE_REROLL_SOUL_BLADE);
        if (stage == ReaperInitiation.Stage.DONE) {
            if (o.carries(ModItems.REAPER_EMBLEM.get())) {
                o.locked(Group.SERVICES, ALICE + "emblem_owned");
            } else {
                o.send(Group.SERVICES, ALICE + "buy_emblem", NpcDialogueActionPayload.ACTION_ALICE_BUY_EMBLEM);
            }
        }
    }

    static void mirai(NpcOptions o) {
        boolean recruited = o.data.isMiraiRecruited();
        if (!recruited) {
            o.sendAlert(Group.QUESTS, MIRAI + "recruit", NpcDialogueActionPayload.ACTION_MIRAI_RECRUIT);
        } else if (o.data.isMiraiSubLieutenant()) {
            o.locked(Group.QUESTS, MIRAI + "sub_lt_done");
        } else if (o.npc.isDevoted() || MiraiCaptainNpcEntity.hasAwakenedSwordOrPrimordial(o.player, o.data)) {
            o.sendAlert(Group.QUESTS, MIRAI + "promote_sub_lt", NpcDialogueActionPayload.ACTION_MIRAI_PROMOTE_SUB_LT);
        } else {
            o.locked(Group.QUESTS, MIRAI + "sub_lt_locked");
        }
        // Misión de rango B: el asedio del Cultista a Ciudad Vega
        if (recruited && !o.quests.isQuestClaimed("alice_cultist_hunt") && !o.data.hasDefeatedCultistBoss()) {
            if (!o.rankAtLeast(AdventurerRank.B)) {
                o.locked(Group.QUESTS, MIRAI + "cultist_locked");
            } else {
                o.send(Group.QUESTS, MIRAI + (o.quests.isQuestActive("alice_cultist_hunt") ? "cultist_active" : "cultist"),
                        NpcDialogueActionPayload.ACTION_MIRAI_CULTIST);
            }
        }
        int reports = Math.max(o.npc.vassalRank(), o.data.getPendingInvasionReports());
        if (reports > 0) {
            o.add(Group.QUESTS, Component.translatable(MIRAI + "claim_invasions", reports),
                    Component.translatable(MIRAI + "claim_invasions.tooltip", reports), true, true,
                    o.sender(NpcDialogueActionPayload.ACTION_MIRAI_CLAIM_INVASIONS));
        }
        o.sendAndClose(Group.SERVICES, MIRAI + "return", NpcDialogueActionPayload.ACTION_MIRAI_RETURN_WORLD);
    }

    static void redfox(NpcOptions o) {
        if (!o.data.isAliceSentToRedfox()) return;
        if (o.data.isPrimordialFuryTrained()) {
            o.locked(Group.QUESTS, "tenseicraft.social.redfox.mastered");
        } else {
            o.sendAlert(Group.QUESTS, "tenseicraft.social.redfox.train", NpcDialogueActionPayload.ACTION_REDFOX_TRAIN_PRIMORDIAL_FURY);
        }
    }

    // ------------------------------------------------------------------ Corte de Magos

    static void elderWizard(NpcOptions o) {
        boolean inCourt = o.npc.isDevoted() || o.data.hasCourtGrimoire();
        boolean rankD = o.npc.rankIndex() >= AdventurerRank.D.getIndex() || o.rankAtLeast(AdventurerRank.D);
        if (inCourt) {
            knightPath(o);
        } else if (rankD) {
            initiation(o);
        } else {
            o.locked(Group.QUESTS, COURT + "grimoire_locked");
        }

        // Orden del Eclipse: la carta urgente del Hechicero (Caballero Intermedio, aliado de Erika)
        if (inCourt && CourtProgress.isIntermediate(o.quests) && CourtProgress.isErikaAlly(o.quests)
                && !CourtProgress.eclipseDone(o.quests)) {
            boolean ready = CourtProgress.eclipseReady(o.data, o.quests);
            boolean carrying = o.quests.isQuestActive(CourtProgress.Q_ECLIPSE_LETTER)
                    || o.quests.isQuestActive(CourtProgress.Q_ECLIPSE_INVASION);
            String key = COURT + (!ready ? "eclipse_locked" : carrying ? "eclipse_active" : "eclipse");
            o.add(Group.QUESTS, Component.translatable(key),
                    Component.translatable(key + ".tooltip", CourtProgress.ECLIPSE_RANK.getName()), ready, !carrying,
                    o.sender(NpcDialogueActionPayload.ACTION_ELDER_WIZARD_VOID_BREACH));
        }
        if (rankD) {
            o.openScreen(Group.QUESTS, COURT + "fugitives", COURT + "fugitives.tooltip", () -> new RpgQuestsScreen(o.screen));
        } else {
            o.locked(Group.QUESTS, COURT + "fugitives_locked");
        }
    }

    /** Prueba de ingreso: la de siempre, o el duelo con Erika para quien trae un grimorio especial. */
    private static void initiation(NpcOptions o) {
        if (o.quests.isQuestActive(CourtProgress.Q_ERIKA_TRIAL)) {
            o.locked(Group.QUESTS, COURT + "rejected");
        } else if (finished(o, CourtProgress.Q_ERIKA_SPECIAL_TRIAL)) {
            o.sendAlert(Group.QUESTS, COURT + "join_special", NpcDialogueActionPayload.ACTION_ELDER_WIZARD_RECEIVE_GRIMOIRE);
        } else if (o.quests.isQuestActive(CourtProgress.Q_ERIKA_SPECIAL_TRIAL)) {
            o.locked(Group.QUESTS, COURT + "special_trial");
        } else if (finished(o, "court_magic_initiation")) {
            o.sendAlert(Group.QUESTS, COURT + "receive_grimoire", NpcDialogueActionPayload.ACTION_ELDER_WIZARD_RECEIVE_GRIMOIRE);
        } else if (o.quests.isQuestActive("court_magic_initiation")) {
            o.locked(Group.QUESTS, COURT + "trial_in_progress");
        } else {
            o.sendAlert(Group.QUESTS, COURT + (SpecialGrimoireHelper.hasSpecialGrimoire(o.player) ? "start_special" : "start_trial"),
                    NpcDialogueActionPayload.ACTION_ELDER_WIZARD_START_INITIATION);
        }
    }

    private static boolean finished(NpcOptions o, String quest) {
        return o.quests.isCompleted(quest) || o.quests.isQuestClaimed(quest);
    }

    /** Ya dentro de la Corte: segunda prueba, manto y ascenso. */
    private static void knightPath(NpcOptions o) {
        if (!o.data.isCourtMantleAwarded()) {
            if (CourtProgress.secondTrialDone(o.quests) || CourtProgress.antiMagicMantleReady(o.data, o.quests)) {
                o.sendAlert(Group.QUESTS, COURT + "claim_mantle", NpcDialogueActionPayload.ACTION_ELDER_WIZARD_CLAIM_MANTLE);
                return;
            }
            boolean again = o.quests.isQuestActive(CourtProgress.Q_KNIGHT_DUEL);
            o.add(Group.QUESTS, Component.translatable(COURT + (again ? "knight_duel_again" : "knight_duel")),
                    Component.translatable(COURT + "knight_duel.tooltip"), true, true, () -> {
                        o.sender(NpcDialogueActionPayload.ACTION_ELDER_WIZARD_KNIGHT_DUEL).run();
                        o.screen.onClose();
                    });
        } else if (o.quests.isQuestActive(CourtProgress.Q_FIRST_MISSIONS)) {
            if (o.quests.isCompleted(CourtProgress.Q_FIRST_MISSIONS)) {
                o.sendAlert(Group.QUESTS, COURT + "ascend", NpcDialogueActionPayload.ACTION_ELDER_WIZARD_ASCEND);
            } else {
                o.locked(Group.QUESTS, Component.translatable(COURT + "first_missions",
                                o.quests.getProgress(CourtProgress.Q_FIRST_MISSIONS), CourtProgress.CONTRACTS_FOR_ASCENSION),
                        Component.translatable(COURT + "first_missions.tooltip"));
            }
        } else if (o.quests.isQuestActive(CourtProgress.Q_ERIKA_REMATCH)) {
            o.locked(Group.QUESTS, Component.translatable(COURT + "rematch"),
                    Component.translatable(COURT + "rematch.tooltip", CourtProgress.RIVAL_DUEL_RANK.getName()));
        } else {
            o.locked(Group.QUESTS, COURT + (CourtProgress.isIntermediate(o.quests) ? "knight_intermediate" : "knight_official"));
        }
    }

    // ------------------------------------------------------------------ Compañeros de historia

    /** Erika y Kaelen: invitarlos al grupo (50 de afinidad) o despedirlos. */
    static void storyCompanion(NpcOptions o) {
        if (o.npc.isHiredByPlayer()) {
            o.send(Group.BOND, "tenseicraft.story_companion.btn_dismiss", NpcDialogueActionPayload.ACTION_STORY_DISMISS);
        } else if (!o.npc.isHired()) {
            if (o.npc.affinity() >= 50) {
                o.send(Group.BOND, "tenseicraft.story_companion.btn_recruit", NpcDialogueActionPayload.ACTION_STORY_RECRUIT);
            } else {
                o.locked(Group.BOND, Component.translatable("tenseicraft.story_companion.btn_recruit"),
                        Component.translatable("tenseicraft.story_companion.btn_recruit_locked.tooltip"));
            }
        }
    }

    /** Kaelen reutiliza dos campos del paquete: {@code isStaying} = ya tienes el Dash y {@code workerStatus} 1 = lo venciste. */
    static void kaelen(NpcOptions o) {
        boolean hasDash = o.npc.isStaying();
        if (!hasDash && o.npc.workerStatus() == 1) {
            o.sendAlert(Group.QUESTS, "tenseicraft.social.kaelen.btn_learn_dash", NpcDialogueActionPayload.ACTION_KAELEN_LEARN_DASH);
        } else {
            o.sendAndClose(Group.QUESTS, hasDash ? "tenseicraft.social.kaelen.btn_rematch" : "tenseicraft.social.kaelen.btn_duel",
                    NpcDialogueActionPayload.ACTION_KAELEN_DUEL);
        }
        commission(o);
        storyCompanion(o);
    }

    private static void commission(NpcOptions o) {
        o.send(Group.SERVICES, "tenseicraft.social.master.btn_commission", NpcDialogueActionPayload.ACTION_MASTER_COMMISSION);
    }

    // ------------------------------------------------------------------ Patronos de magia (Croaky y Tomper)

    /** El paso del favor llega en {@code skinVariant}. */
    static void patron(NpcOptions o) {
        boolean tomper = "tomper".equals(o.npc.npcType());
        int state = o.npc.skinVariant();
        o.add(Group.TALK, Component.translatable(tomper ? "tenseicraft.social.tomper.btn_chat" : "tenseicraft.social.frog.btn_chat"),
                null, true, false, o.sender(tomper ? NpcDialogueActionPayload.ACTION_TOMPER_CHAT
                        : NpcDialogueActionPayload.ACTION_FROG_CHAT));
        if (state == PatronFavorQuests.STATE_DONE || state == PatronFavorQuests.STATE_BLOCKED) {
            if (tomper) {
                o.send(Group.SERVICES, "tenseicraft.social.tomper.btn_heal", NpcDialogueActionPayload.ACTION_TOMPER_HEAL);
            } else {
                o.locked(Group.QUESTS, Component.translatable(state == PatronFavorQuests.STATE_DONE
                        ? "tenseicraft.social.frog.btn_done" : "tenseicraft.social.patron.btn.blocked"), null);
            }
        } else {
            String step = switch (state) {
                case PatronFavorQuests.STATE_GATHER -> "gather";
                case PatronFavorQuests.STATE_GATHER_READY -> "gather_ready";
                case PatronFavorQuests.STATE_TRIAL -> "trial";
                case PatronFavorQuests.STATE_RETURN -> "return";
                default -> "offer";
            };
            boolean arena = state == PatronFavorQuests.STATE_TRIAL;
            int action = arena
                    ? (tomper ? NpcDialogueActionPayload.ACTION_TOMPER_START_TRIAL : NpcDialogueActionPayload.ACTION_FROG_START_TRIAL)
                    : (tomper ? NpcDialogueActionPayload.ACTION_TOMPER_TRIAL : NpcDialogueActionPayload.ACTION_FROG_INTERACT);
            String key = "tenseicraft.social.patron.btn." + step;
            o.add(Group.QUESTS, Component.translatable(key), Component.translatable(key + (tomper ? ".tomper" : ".croaky")),
                    true, true, () -> {
                        o.sender(action).run();
                        if (arena) o.screen.onClose();
                    });
        }
        commission(o);
    }

    // ------------------------------------------------------------------ Otros

    static void megu(NpcOptions o) {
        o.send(Group.SERVICES, "tenseicraft.social.megu.reforge", NpcDialogueActionPayload.ACTION_MEGU_REFORGE);
        o.send(Group.SERVICES, "tenseicraft.social.megu.shop", NpcDialogueActionPayload.ACTION_MEGU_OPEN_SHOP);
        if (o.npc.isDevoted() || o.data.isMeguAnvilUnlocked()) {
            o.send(Group.SERVICES, "tenseicraft.social.megu.buy_anvil", NpcDialogueActionPayload.ACTION_MEGU_BUY_MAGIC_ANVIL);
        } else {
            o.locked(Group.SERVICES, Component.translatable("tenseicraft.social.megu.anvil_locked"),
                    Component.translatable("tenseicraft.social.megu.anvil_locked.tooltip_max"));
        }
    }

    static void reimu(NpcOptions o) {
        o.sendAndClose(Group.QUESTS, "tenseicraft.social.reimu.rematch", NpcDialogueActionPayload.ACTION_REIMU_CHALLENGE);
    }

    static void alchemist(NpcOptions o) {
        o.add(Group.SERVICES, Component.translatable("tenseicraft.social.alchemist.shop_btn"),
                Component.translatable("tenseicraft.social.alchemist.shop_tooltip"), true, false, () -> {
                    o.sender(NpcDialogueActionPayload.ACTION_ALCHEMIST_SHOP).run();
                    o.screen.onClose();
                });
    }
}
