package com.pablo.tenseicraft.quests;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.FactionType;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.economy.TencEconomyHelper;
import com.pablo.tenseicraft.events.DivineHeraldManager;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.network.ModNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Camino del Aventurero: guía de progresión por capítulos (uno por Rango de Poder).
 * Cada paso señala un sistema del mod, se completa solo al cumplirse y da su recompensa al instante.
 * Además mantiene las "misiones de estado" de los Heraldos para que aparezcan en la pestaña de Facciones.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class AdventurerPath {

    public static final String PREFIX = "path_";

    @FunctionalInterface
    public interface Progress {
        int of(ServerPlayer player, PlayerRpgData rpg, PlayerQuestData quests);
    }

    public record Step(String id, AdventurerRank chapter, int target, Progress progress, Quest quest) {}

    private static final List<Step> STEPS = new ArrayList<>();

    private static final int[] XP = {150, 500, 1200, 2500, 4500, 8000};
    private static final int[] TENC = {20, 50, 120, 250, 500, 1000};

    // Misiones de estado de los Heraldos (se activan y retiran solas)
    public static final String HERALD_ERRAND = "herald_errand";
    public static final String HERALD_OFFERING = "herald_offering";
    public static final String HERALD_TRIAL = "herald_trial";

    private static boolean built = false;

    /** Construye los pasos la primera vez que se usan (después de que existan los registros de ítems). */
    public static synchronized void init() {
        if (built) return;
        built = true;
        build();
    }

    private static void build() {
        AdventurerRank F = AdventurerRank.F, E = AdventurerRank.E, D = AdventurerRank.D,
                C = AdventurerRank.C, B = AdventurerRank.B, A = AdventurerRank.A;

        // ---- Capítulo F: primeros pasos
        step("f_traveler", F, 1, (p, r, q) -> r.hasMetWorldTraveler() ? 1 : 0);
        step("f_guild", F, 1, (p, r, q) -> r.isGuildRegistered() ? 1 : 0);
        step("f_first_kill", F, 1, (p, r, q) -> r.hasKilledFirstMonster() ? 1 : 0);
        step("f_blessing", F, 1, (p, r, q) -> r.hasDivineBlessingUnlocked() ? 1 : 0);
        step("f_stats", F, 3, (p, r, q) -> r.getAllocatedPointsCount());
        step("f_board", F, 2, (p, r, q) -> q.getPathCounter("board_quests"));
        step("f_level", F, 8, (p, r, q) -> r.hasDivineBlessingUnlocked() ? r.getRpgLevel() : 0);
        step("f_ascend", F, 1, (p, r, q) -> r.getRank().getIndex() >= 1 ? 1 : 0);

        // ---- Capítulo E: aventurero de verdad
        step("e_field", E, 1, (p, r, q) -> q.getPathCounter("field_contracts"));
        step("e_patron", E, 1, (p, r, q) -> r.hasDivineGodBlessingUnlocked() ? 1 : 0);
        step("e_herald", E, 1, (p, r, q) -> q.getPathCounter("herald_errands"));
        step("e_shrine", E, 1, (p, r, q) -> q.getPathCounter("shrine_prayers"));
        step("e_megu", E, 1, (p, r, q) -> r.getMeguReforgeCount());
        step("e_gate", E, 1, (p, r, q) -> q.getPathCounter("gates_cleared"));
        step("e_board", E, 8, (p, r, q) -> q.getPathCounter("board_quests"));
        step("e_ascend", E, 1, (p, r, q) -> r.getRank().getIndex() >= 2 ? 1 : 0);

        // ---- Capítulo D: el camino se divide
        step("d_faction", D, 1, (p, r, q) -> (r.hasReceivedSpiritualSword() || r.hasCourtGrimoire()) ? 1 : 0);
        step("d_standing", D, 50, (p, r, q) -> Math.max(r.getFactionStanding(FactionType.SPIRITUAL_REAPERS),
                r.getFactionStanding(FactionType.COURT_MAGES)));
        step("d_void", D, 1, (p, r, q) -> r.getVoidInvasionsCleared());
        step("d_gates", D, 3, (p, r, q) -> q.getPathCounter("gates_cleared"));
        step("d_stones", D, 5, (p, r, q) -> q.getPathCounter("stones_sold"));
        step("d_affinity", D, 100, (p, r, q) -> r.getDivineAffinity());
        step("d_duel", D, 1, (p, r, q) -> q.getPathCounter("rival_wins"));
        step("d_ascend", D, 1, (p, r, q) -> r.getRank().getIndex() >= 3 ? 1 : 0);

        // ---- Capítulo C: despertar
        step("c_awaken", C, 1, (p, r, q) -> (r.isFirstReleaseUnlocked() || r.hasManaZoneUnlocked()
                || r.isPrimordialFuryTrained()) ? 1 : 0);
        step("c_grand", C, 1, (p, r, q) -> q.getPathCounter("grand_commissions"));
        step("c_red_gate", C, 1, (p, r, q) -> q.getPathCounter("red_gates"));
        step("c_reforge", C, 5, (p, r, q) -> r.getMeguReforgeCount());
        step("c_affinity", C, 200, (p, r, q) -> r.getDivineAffinity());
        step("c_level", C, 50, (p, r, q) -> r.getRpgLevel());
        step("c_ascend", C, 1, (p, r, q) -> r.getRank().getIndex() >= 4 ? 1 : 0);

        // ---- Capítulo B: leyenda en ciernes
        step("b_relic", B, 1, (p, r, q) -> r.hasDivineRelic() ? 1 : 0);
        step("b_gates", B, 10, (p, r, q) -> q.getPathCounter("gates_cleared"));
        step("b_duels", B, 5, (p, r, q) -> q.getPathCounter("rival_wins"));
        step("b_standing", B, 150, (p, r, q) -> Math.max(r.getFactionStanding(FactionType.SPIRITUAL_REAPERS),
                r.getFactionStanding(FactionType.COURT_MAGES)));
        step("b_level", B, 70, (p, r, q) -> r.getRpgLevel());
        step("b_ascend", B, 1, (p, r, q) -> r.getRank().getIndex() >= 5 ? 1 : 0);

        // ---- Capítulo A: la cima
        step("a_level", A, 90, (p, r, q) -> r.getRpgLevel());
        step("a_avatar", A, 1, (p, r, q) -> r.isDivineAvatar() ? 1 : 0);
        step("a_red_gate", A, 1, (p, r, q) -> q.getPathCounter("red_gate_a"));
        step("a_gates", A, 25, (p, r, q) -> q.getPathCounter("gates_cleared"));
        step("a_dominion", A, 10, (p, r, q) -> r.getDominion());

        // ---- Misiones de estado de los Heraldos (pestaña Facciones)
        statusQuest(HERALD_ERRAND);
        statusQuest(HERALD_OFFERING);
        statusQuest(HERALD_TRIAL);
    }

    private AdventurerPath() {}

    private static void step(String key, AdventurerRank chapter, int target, Progress progress) {
        String id = PREFIX + key;
        int c = chapter.getIndex();
        Quest q = new Quest(id, "tenseicraft.path." + key + ".title", "tenseicraft.path." + key + ".desc", null,
                chapter, QuestType.MAIN_MILESTONE, target, 0, XP[c], ModItems.TENC.get(), TENC[c], 0, null,
                false, false, null, FactionType.ADVENTURERS_GUILD, 0, null, false);
        QuestRegistry.register(q);
        STEPS.add(new Step(id, chapter, target, progress, q));
    }

    private static void statusQuest(String id) {
        QuestRegistry.register(new Quest(id, "tenseicraft.quest." + id + ".title", "tenseicraft.quest." + id + ".desc", null,
                AdventurerRank.F, QuestType.MAIN_MILESTONE, 1, 0, 0, null, 0, 0, null,
                false, false, null, FactionType.HERALDS_OF_GODS, 0, null, true));
    }

    public static boolean isPathQuest(String id) {
        return id != null && id.startsWith(PREFIX);
    }

    public static boolean isHeraldStatusQuest(String id) {
        return HERALD_ERRAND.equals(id) || HERALD_OFFERING.equals(id) || HERALD_TRIAL.equals(id);
    }

    public static List<Step> steps() {
        init();
        return STEPS;
    }

    /** Capítulo actual: el de menor rango con pasos sin completar (y desbloqueado). */
    public static AdventurerRank currentChapter(PlayerQuestData qd, AdventurerRank rank) {
        init();
        for (AdventurerRank c : AdventurerRank.values()) {
            if (c.getIndex() > rank.getIndex()) break;
            for (Step s : STEPS) {
                if (s.chapter() == c && (qd == null || !qd.isQuestClaimed(s.id()))) return c;
            }
        }
        return rank;
    }

    /** Pasos para la pestaña: pendientes de los capítulos desbloqueados primero, luego los ya cumplidos del capítulo actual. */
    public static List<Quest> visibleQuests(PlayerQuestData qd, AdventurerRank rank) {
        init();
        AdventurerRank current = currentChapter(qd, rank);
        List<Quest> pending = new ArrayList<>();
        List<Quest> done = new ArrayList<>();
        for (Step s : STEPS) {
            if (s.chapter().getIndex() > rank.getIndex()) continue;
            boolean claimed = qd != null && qd.isQuestClaimed(s.id());
            if (!claimed) pending.add(s.quest());
            else if (s.chapter() == current) done.add(s.quest());
        }
        pending.addAll(done);
        return pending;
    }

    public static int[] chapterProgress(PlayerQuestData qd, AdventurerRank chapter) {
        init();
        int total = 0, claimed = 0;
        for (Step s : STEPS) {
            if (s.chapter() != chapter) continue;
            total++;
            if (qd != null && qd.isQuestClaimed(s.id())) claimed++;
        }
        return new int[]{claimed, total};
    }

    // =====================================================================================
    // Contadores (los otros sistemas avisan aquí)
    // =====================================================================================

    public static void count(ServerPlayer player, String key) {
        count(player, key, 1);
    }

    public static void count(ServerPlayer player, String key, int amount) {
        if (player == null || amount <= 0) return;
        PlayerQuestData qd = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (qd != null) qd.addPathCounter(key, amount);
    }

    // =====================================================================================
    // Sincronización
    // =====================================================================================

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if ((player.tickCount + player.getId()) % 40 != 7) return;
        PlayerRpgData rpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
        PlayerQuestData qd = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (rpg == null || qd == null) return;
        init();
        boolean changed = syncPath(player, rpg, qd);
        changed |= syncHeraldStatus(player, rpg, qd);
        if (changed) ModNetworking.syncQuestsToPlayer(player);
    }

    private static boolean syncPath(ServerPlayer player, PlayerRpgData rpg, PlayerQuestData qd) {
        boolean changed = false;
        AdventurerRank rank = rpg.getRank();
        List<Step> completed = new ArrayList<>();

        for (Step s : STEPS) {
            if (s.chapter().getIndex() > rank.getIndex()) continue;
            if (qd.isQuestClaimed(s.id())) continue;
            if (!qd.isQuestActive(s.id())) {
                qd.acceptQuest(s.id());
                changed = true;
            }
            int prog = Math.max(0, Math.min(s.target(), s.progress().of(player, rpg, qd)));
            if (prog >= s.target()) {
                qd.markClaimed(s.id());
                completed.add(s);
                changed = true;
            } else if (prog != qd.getProgress(s.id())) {
                qd.setProgress(s.id(), prog);
                changed = true;
            }
        }

        // Primera vez: lo que el jugador ya tenía hecho se marca sin recompensa (evita una lluvia de XP retroactiva)
        if (qd.getPathCounter("path_init") == 0) {
            qd.addPathCounter("path_init", 1);
            for (AdventurerRank c : AdventurerRank.values()) {
                if (c.getIndex() > rank.getIndex()) break;
                qd.addPathCounter("chapter_seen_" + c.getIndex(), 1);
                int[] cp = chapterProgress(qd, c);
                if (cp[1] > 0 && cp[0] >= cp[1]) qd.addPathCounter("chapter_done_" + c.getIndex(), 1);
            }
            player.sendSystemMessage(Component.translatable("tenseicraft.path.intro", completed.size(),
                    Component.translatable("tenseicraft.path.chapter." + currentChapter(qd, rank).getIndex()))
                    .withStyle(ChatFormatting.GOLD));
            return true;
        }

        if (!completed.isEmpty()) {
            int xp = 0;
            long tencs = 0;
            for (Step s : completed) {
                xp += s.quest().rewardXp();
                tencs += s.quest().rewardItemCount();
            }
            if (rpg.hasDivineBlessingUnlocked()) rpg.addRpgXp(player, xp);
            TencEconomyHelper.deposit(player, tencs);
            if (completed.size() <= 3) {
                for (Step s : completed) {
                    player.sendSystemMessage(Component.translatable("tenseicraft.path.step_done", s.quest().getTitle(),
                            s.quest().rewardXp(), s.quest().rewardItemCount()).withStyle(ChatFormatting.AQUA));
                    ModNetworking.sendQuestToast(player, s.quest().titleKey(), "tenseicraft.quest.toast.completed", true);
                }
            } else {
                player.sendSystemMessage(Component.translatable("tenseicraft.path.steps_done_bulk", completed.size(), xp, tencs)
                        .withStyle(ChatFormatting.AQUA));
            }
            player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.8F, 1.2F);
            ModNetworking.syncToPlayer(player);
        }

        // Capítulos: aviso al desbloquear y bonus al completarlos
        for (AdventurerRank c : AdventurerRank.values()) {
            if (c.getIndex() > rank.getIndex()) break;
            String seen = "chapter_seen_" + c.getIndex();
            if (qd.getPathCounter(seen) == 0) {
                qd.addPathCounter(seen, 1);
                player.sendSystemMessage(Component.translatable("tenseicraft.path.chapter_unlocked",
                        Component.translatable("tenseicraft.path.chapter." + c.getIndex())).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
                changed = true;
            }
            int[] prog = chapterProgress(qd, c);
            String doneKey = "chapter_done_" + c.getIndex();
            if (prog[1] > 0 && prog[0] >= prog[1] && qd.getPathCounter(doneKey) == 0) {
                qd.addPathCounter(doneKey, 1);
                long bonus = TENC[c.getIndex()] * 3L;
                TencEconomyHelper.deposit(player, bonus);
                player.sendSystemMessage(Component.translatable("tenseicraft.path.chapter_done",
                        Component.translatable("tenseicraft.path.chapter." + c.getIndex()), bonus).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
                player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.1F);
                changed = true;
            }
        }
        return changed;
    }

    /** Refleja en la pestaña de Facciones lo que los Heraldos tienen en curso para el jugador. */
    private static boolean syncHeraldStatus(ServerPlayer player, PlayerRpgData rpg, PlayerQuestData qd) {
        boolean changed = setStatus(qd, HERALD_ERRAND, DivineHeraldManager.isBusyWithGod(player.getUUID()));
        changed |= setStatus(qd, HERALD_OFFERING, rpg.hasDivineOffering());
        changed |= setStatus(qd, HERALD_TRIAL, rpg.getPendingDivineTrial() > 0);
        return changed;
    }

    private static boolean setStatus(PlayerQuestData qd, String id, boolean on) {
        boolean active = qd.isQuestActive(id);
        if (on && !active) return qd.acceptQuest(id);
        if (!on && active) return qd.failQuest(id);
        return false;
    }
}
