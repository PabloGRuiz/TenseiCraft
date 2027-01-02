package com.pablo.tenseicraft.client.gui.dialogue;

import com.pablo.tenseicraft.client.gui.AdventurerCardScreen;
import com.pablo.tenseicraft.client.gui.CompanionNamingScreen;
import com.pablo.tenseicraft.client.gui.RpgQuestsScreen;
import com.pablo.tenseicraft.client.gui.dialogue.NpcOptions.Group;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.entities.AdventurerNpcEntity;
import com.pablo.tenseicraft.entities.TownswomanNpcEntity;
import com.pablo.tenseicraft.items.WantedPosterItem;
import com.pablo.tenseicraft.network.NpcDialogueActionPayload;
import com.pablo.tenseicraft.worker.WorkerOficio;
import com.pablo.tenseicraft.worker.WorkerProgress;
import com.pablo.tenseicraft.worker.WorkerTrait;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Locale;

/** Opciones de aventureros, trabajadores y el Maestro del Gremio. */
final class GuildNpcOptions {

    private GuildNpcOptions() {
    }

    // ------------------------------------------------------------------ Aventureros y camaradas

    static void adventurer(NpcOptions o) {
        if (o.npc.isEternalComrade()) {
            stance(o, 0, "follow", NpcDialogueActionPayload.ACTION_STANCE_FOLLOW);
            stance(o, 1, "base", NpcDialogueActionPayload.ACTION_STANCE_BASE);
            stance(o, 2, "guard", NpcDialogueActionPayload.ACTION_STANCE_GUARD);
            backpack(o);
            card(o, "tenseicraft.social.btn.card", "tenseicraft.social.btn.card.tooltip_short");
            o.openScreen(Group.BOND, "tenseicraft.social.btn.rename", "tenseicraft.social.btn.rename.tooltip",
                    () -> new CompanionNamingScreen(o.npc.entityId(), o.npc.npcName(), o.screen));
        } else if (!o.npc.isHired()) {
            AdventurerRank rank = AdventurerRank.fromIndex(o.npc.rankIndex());
            int cost = o.entity instanceof AdventurerNpcEntity adv
                    ? AdventurerNpcEntity.hireCostFor(rank, adv.getGuildTier()) : rank.getHireCost();
            o.add(Group.SERVICES, Component.translatable("tenseicraft.social.btn.hire_cost", cost),
                    Component.translatable(cost == 1 ? "tenseicraft.social.btn.hire_cost.tooltip_one"
                            : "tenseicraft.social.btn.hire_cost.tooltip_many", cost),
                    true, false, o.sender(NpcDialogueActionPayload.ACTION_HIRE));
            card(o, "tenseicraft.social.btn.view_card", "tenseicraft.social.btn.card.tooltip_full");
        } else if (o.npc.isHiredByPlayer()) {
            String time = o.hireTimeLeft();
            boolean staying = o.npc.isStaying();
            o.add(Group.SERVICES, Component.translatable(staying ? "tenseicraft.social.follow" : "tenseicraft.social.guard"),
                    Component.translatable(staying ? "tenseicraft.social.hire.stay_tooltip"
                            : "tenseicraft.social.hire.guard_tooltip", time),
                    true, false, o.sender(NpcDialogueActionPayload.ACTION_TOGGLE_STAY));
            backpack(o);
            card(o, "tenseicraft.social.btn.card", "tenseicraft.social.btn.card.tooltip_full");
            o.add(Group.BOND, Component.translatable("tenseicraft.social.dismiss"),
                    Component.translatable("tenseicraft.social.hire.dismiss_tooltip", time),
                    true, false, o.sender(NpcDialogueActionPayload.ACTION_DISMISS));
        }
    }

    private static void stance(NpcOptions o, int index, String id, int action) {
        String key = "tenseicraft.social.stance." + id;
        o.send(Group.SERVICES, o.npc.stance() == index ? key + ".active" : key, key + ".tooltip", action);
    }

    private static void backpack(NpcOptions o) {
        o.send(Group.SERVICES, "tenseicraft.social.btn.backpack", NpcDialogueActionPayload.ACTION_OPEN_COMPANION_INVENTORY);
    }

    private static void card(NpcOptions o, String label, String help) {
        if (o.entity == null) return;
        o.openScreen(Group.BOND, label, help, () -> new AdventurerCardScreen(o.entity, o.screen));
    }

    // ------------------------------------------------------------------ Trabajadores

    static void worker(NpcOptions o) {
        int status = o.npc.workerStatus();
        if (!o.npc.isHired() && status == 0) {
            o.send(Group.SERVICES, "tenseicraft.worker.hire_btn", "tenseicraft.worker.hire_tooltip",
                    NpcDialogueActionPayload.ACTION_HIRE_WORKER);
            return;
        }
        if (!o.npc.isHiredByPlayer()) return;
        if (status == 1) {
            // De camino a la base
            o.send(Group.SERVICES, "tenseicraft.worker.arrive_base_btn", "tenseicraft.worker.arrive_base_tooltip",
                    NpcDialogueActionPayload.ACTION_ARRIVE_BASE);
        } else {
            o.send(Group.SERVICES, "tenseicraft.worker.edit_work_btn", "tenseicraft.worker.edit_work_tooltip",
                    NpcDialogueActionPayload.ACTION_EDIT_WORK);
            o.send(Group.SERVICES, "tenseicraft.worker.inventory_btn", "tenseicraft.worker.inventory_tooltip",
                    NpcDialogueActionPayload.ACTION_OPEN_WORKER_INVENTORY);
            if (o.entity instanceof TownswomanNpcEntity w) {
                o.add(Group.SERVICES, Component.translatable("tenseicraft.worker.sheet_btn"), workerSheet(w), true, false,
                        () -> o.screen.showText(workerSheet(w)));
                if (w.isReadyToPromote()) promotion(o, w);
            }
            if (o.npc.isDevoted()) {
                o.send(Group.BOND, "tenseicraft.worker.baptism_btn", "tenseicraft.worker.baptism_tooltip",
                        NpcDialogueActionPayload.ACTION_MANA_BAPTISM);
            } else if (o.npc.affinity() >= 100) {
                o.add(Group.BOND, Component.translatable("tenseicraft.worker.devotion_btn"),
                        Component.translatable("tenseicraft.worker.devotion_tooltip"), true, true,
                        o.sender(NpcDialogueActionPayload.ACTION_DEVOTION_PACT));
            }
        }
        o.send(Group.BOND, "tenseicraft.worker.dismiss_btn", "tenseicraft.worker.dismiss_tooltip",
                NpcDialogueActionPayload.ACTION_DISMISS_WORKER);
    }

    private static void promotion(NpcOptions o, TownswomanNpcEntity w) {
        int rank = w.getWorkerRank();
        ItemStack material = new ItemStack(WorkerProgress.promotionItem(rank));
        o.add(Group.BOND, Component.translatable("tenseicraft.worker.promote_btn", WorkerProgress.rankName(rank + 1)),
                Component.translatable("tenseicraft.worker.promote_tooltip", WorkerProgress.rankName(rank + 1),
                        WantedPosterItem.formatTencs(WorkerProgress.promotionTencs(rank)),
                        WorkerProgress.promotionItemCount(rank), material.getHoverName(), WorkerProgress.levelCap(rank + 1)),
                true, true, o.sender(NpcDialogueActionPayload.ACTION_WORKER_PROMOTE));
    }

    private static String clock(long ticks) {
        long t = Math.floorMod(ticks, 24000L);
        return String.format(Locale.ROOT, "%02d:%02d", (t / 1000L + 6L) % 24L, (t % 1000L) * 60L / 1000L);
    }

    /** Ficha completa del trabajador. Se calcula en el cliente con los datos sincronizados. */
    private static Component workerSheet(TownswomanNpcEntity w) {
        int level = w.getWorkerLevel();
        int rank = w.getWorkerRank();
        WorkerTrait trait = w.getTrait();
        WorkerOficio oficio = w.getOficio();
        Boolean own = w.isWorkingOwnOficio();
        int toolPct = w.getToolBonusPercent();
        double eff = WorkerProgress.efficiency(level, trait, own, Math.max(0, toolPct) / 100.0D);
        double prod = WorkerProgress.productivity(level, trait, own != null && own);
        int cap = WorkerProgress.levelCap(rank);
        String xp = level >= cap ? "—" : (w.getWorkerXp() + "/" + WorkerProgress.xpToNext(level));
        String ownKey = own == null ? "own_none" : (own ? "own_yes" : "own_no");
        Component tool = toolPct == -1 ? sheet("tool_none") : toolPct == -2 ? sheet("tool_worn") : sheet("tool_bonus", toolPct);

        MutableComponent c = sheet("title", w.getDisplayName());
        List<Component> lines = new java.util.ArrayList<>(List.of(
                sheet("rank", WorkerProgress.rankName(rank).copy().withColor(WorkerProgress.rankColor(rank)), level, cap, xp),
                sheet("oficio", oficio.displayName().copy().withColor(oficio.color()), sheet(ownKey)),
                sheet("trait", trait.displayName(), trait.description()),
                sheet("efficiency", String.format(Locale.ROOT, "%.2f", eff)),
                sheet("productivity", Math.round(prod * 100.0D)),
                sheet("resistance", Math.round(w.getMaxHealth()), String.format(Locale.ROOT, "%.1f", w.getArmorValue() * 1.0D)),
                sheet("hunger", WorkerProgress.itemsPerMeal(level, trait)),
                sheet("shift", clock(WorkerProgress.workStart(level)), clock(WorkerProgress.workEnd(level, trait)),
                        clock(WorkerProgress.sleepStart(level, trait)), clock(WorkerProgress.SLEEP_END)),
                sheet("tool", tool)));
        if (w.isReadyToPromote()) lines.add(sheet("ready"));
        for (Component line : lines) c.append("\n").append(line);
        return c;
    }

    private static MutableComponent sheet(String id, Object... args) {
        return Component.translatable("tenseicraft.worker.sheet." + id, args);
    }

    // ------------------------------------------------------------------ Maestro del Gremio

    static void guildMaster(NpcOptions o) {
        if (!o.data.isGuildRegistered()) {
            // Con mala reputación el gremio no admite a nadie: queda solo la charla
            if (o.data.getReputationScore() >= 0) {
                o.sendAlert(Group.QUESTS, "tenseicraft.social.guild.register", NpcDialogueActionPayload.ACTION_REGISTER_GUILD);
            }
            return;
        }
        o.openScreen(Group.QUESTS, "tenseicraft.social.guild.quest_board", "tenseicraft.social.guild.quest_board.tooltip",
                () -> new RpgQuestsScreen(o.screen));
        if (!o.data.getRank().isMaxRank()) {
            AdventurerRank next = o.data.getRank().getNextRank();
            int level = o.data.getCurrentMilestoneCap();
            boolean exam = o.data.needsGuildExam();
            Component label = exam ? Component.translatable("tenseicraft.social.guild.take_exam")
                    : o.data.isAtMilestoneCap() ? Component.translatable("tenseicraft.social.guild.milestone_reached")
                    : Component.translatable("tenseicraft.social.guild.milestone_level", level);
            Component help = exam ? Component.translatable("tenseicraft.social.guild.take_exam.tooltip", next.getBadge())
                    : Component.translatable("tenseicraft.social.guild.ascend.tooltip", next.getBadge(), level, o.data.getRpgLevel());
            o.add(Group.QUESTS, label, help, true, exam, () -> {
                o.sender(NpcDialogueActionPayload.ACTION_GUILD_ASCEND).run();
                if (exam) o.screen.onClose();
            });
        }
        if (o.npc.companionReadyToAscend()) {
            o.sendAlert(Group.QUESTS, "tenseicraft.social.guild.ascend_companion",
                    NpcDialogueActionPayload.ACTION_GUILD_ASCEND_COMPANION);
        }
        o.send(Group.SERVICES, "tenseicraft.social.guild.shop", NpcDialogueActionPayload.ACTION_GUILD_SHOP);
        o.send(Group.SERVICES, "tenseicraft.social.guild.ranking", NpcDialogueActionPayload.ACTION_GUILD_RANKING);
    }
}
