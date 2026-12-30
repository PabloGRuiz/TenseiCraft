package com.pablo.tenseicraft.skills;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.court.CourtProgress;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.entities.MiraiCaptainNpcEntity;
import com.pablo.tenseicraft.quests.CultistHuntManager;
import com.pablo.tenseicraft.quests.CultistSiegeManager;
import com.pablo.tenseicraft.quests.PlayerQuestData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * La Voz del Mundo avisa de los hitos importantes que el jugador ya puede atender, al estilo del narrador de Tensura.
 *
 * Reglas para no molestar:
 * - Se revisa a cada jugador cada {@link #CHECK_INTERVAL} ticks, escalonado entre jugadores (nunca por tick).
 * - Cada hito se anuncia una vez apenas se cumple ("Aviso: ...").
 * - Si sigue pendiente, como mucho UN recordatorio (el de mayor prioridad) cada {@link #REMINDER_INTERVAL} ticks.
 * - Nunca en combate reciente, recién conectado, ni mientras la Voz está diciendo otra cosa.
 * Lo ya anunciado se guarda en los datos persistentes del jugador (no en PlayerRpgData) y sobrevive a la muerte.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class WorldVoiceMilestoneNotifier {

    private static final String TAG_ROOT = "TenseiVoiceMilestones";
    private static final String TAG_ANNOUNCED = "Announced";
    private static final String TAG_LAST_NOTICE = "LastNotice";

    /** Cada cuánto se revisa a un mismo jugador (8 s). */
    private static final int CHECK_INTERVAL = 160;
    /** Recordatorio de un hito pendiente: como mucho uno cada 10 minutos. */
    private static final long REMINDER_INTERVAL = 12_000L;
    /** Espera mínima entre dos avisos cualesquiera (dos hitos nuevos a la vez salen separados). */
    private static final long MIN_GAP = 600L;
    /** Sin avisos durante el primer minuto tras conectarse o reaparecer (intro, cinemáticas). */
    private static final int LOGIN_GRACE = 1_200;
    /** Golpe dado o recibido hace menos de esto (10 s) = en combate. */
    private static final int COMBAT_WINDOW = 200;

    private static final String VOICE = "aviso";

    private static long tick;

    private WorldVoiceMilestoneNotifier() {}

    /** Un hito pendiente: id único (para recordar si ya se anunció) y la línea que dice la Voz. */
    private record Milestone(String id, Component text) {}

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        tick++;
        if (tick % 20 != 0) return;
        long slot = (tick / 20) % (CHECK_INTERVAL / 20);
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            // Cada jugador cae en una de las 8 ranuras: los chequeos quedan repartidos
            if (Math.floorMod(player.getUUID().hashCode(), CHECK_INTERVAL / 20) != slot) continue;
            check(player);
        }
    }

    /** Lo ya anunciado se conserva al morir (los datos persistentes del jugador no se copian solos). */
    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        CompoundTag old = event.getOriginal().getPersistentData();
        if (old.contains(TAG_ROOT)) {
            event.getEntity().getPersistentData().put(TAG_ROOT, old.getCompound(TAG_ROOT).copy());
        }
    }

    private static void check(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || player.tickCount < LOGIN_GRACE) return;
        if (inCombat(player) || WorldVoice.isBusy(player)) return;

        PlayerRpgData rpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (rpg == null || quests == null) return;

        List<Milestone> pending = pendingMilestones(player, rpg, quests);
        if (pending.isEmpty()) return;

        CompoundTag root = player.getPersistentData().getCompound(TAG_ROOT);
        CompoundTag announced = root.getCompound(TAG_ANNOUNCED);
        long now = player.serverLevel().getGameTime();
        long last = root.getLong(TAG_LAST_NOTICE);
        if (last > now) last = 0L; // el tiempo del mundo se reinició
        long since = now - last;
        if (since < MIN_GAP) return;

        // 1) Hito nuevo: se anuncia apenas se cumple, el de mayor prioridad primero
        for (Milestone m : pending) {
            if (!announced.getBoolean(m.id())) {
                announced.putBoolean(m.id(), true);
                say(player, root, announced, now, Component.translatable("tenseicraft.voz.hito.notice", m.text()));
                return;
            }
        }

        // 2) Recordatorio: solo el más prioritario y como mucho cada 10 minutos
        if (since >= REMINDER_INTERVAL) {
            Milestone top = pending.get(0);
            say(player, root, announced, now,
                    Component.translatable("tenseicraft.voz.hito.reminder", top.text()));
        }
    }

    private static void say(ServerPlayer player, CompoundTag root, CompoundTag announced, long now, Component text) {
        root.put(TAG_ANNOUNCED, announced);
        root.putLong(TAG_LAST_NOTICE, now);
        player.getPersistentData().put(TAG_ROOT, root);
        WorldVoice.announce(player, VOICE, text);
    }

    private static boolean inCombat(ServerPlayer player) {
        int t = player.tickCount;
        int hurtBy = player.getLastHurtByMobTimestamp();
        int hurtMob = player.getLastHurtMobTimestamp();
        return (hurtBy > 0 && t - hurtBy < COMBAT_WINDOW) || (hurtMob > 0 && t - hurtMob < COMBAT_WINDOW);
    }

    /** Hitos que el jugador puede atender ahora mismo, de mayor a menor prioridad. */
    private static List<Milestone> pendingMilestones(ServerPlayer player, PlayerRpgData rpg, PlayerQuestData quests) {
        List<Milestone> list = new ArrayList<>();
        AdventurerRank rank = rpg.getRank();
        int rankIdx = rank.getIndex();

        // 2. Ascenso de rango (lo más importante: sin esto el nivel queda congelado)
        if (rpg.isGuildRegistered() && rpg.isAtMilestoneCap()) {
            Component next = rank.getNextRank().getBadge();
            if (rpg.needsGuildExam()) {
                list.add(new Milestone("rank_exam_" + rankIdx,
                        Component.translatable("tenseicraft.voz.hito.rank_exam", next)));
            } else if (rpg.hasDivineBlessingUnlocked()) {
                list.add(new Milestone("rank_ascend_" + rankIdx,
                        Component.translatable("tenseicraft.voz.hito.rank_ascend", next)));
            }
        }

        // 6. Eventos mayores de facción
        if (rpg.isMiraiRecruited()) {
            if (!rpg.isMiraiSubLieutenant() && MiraiCaptainNpcEntity.hasAwakenedSwordOrPrimordial(player, rpg)) {
                list.add(new Milestone("reaper_sublieutenant",
                        Component.translatable("tenseicraft.voz.hito.reaper_sublieutenant")));
            }
            if (CultistSiegeManager.meetsRequirements(rpg) && untouched(quests, CultistHuntManager.QUEST_ID)) {
                list.add(new Milestone("reaper_cultist",
                        Component.translatable("tenseicraft.voz.hito.reaper_cultist")));
            }
        }
        if (rpg.hasCourtGrimoire()) {
            if (CourtProgress.antiMagicMantleReady(rpg, quests)) {
                list.add(new Milestone("court_antimagic_mantle",
                        Component.translatable("tenseicraft.voz.hito.court_mantle")));
            } else if (!rpg.isCourtMantleAwarded() && !rpg.isAntiMagicMage()) {
                if (quests.isCompleted(CourtProgress.Q_ROGUE_HUNT)) {
                    list.add(new Milestone("court_mantle",
                            Component.translatable("tenseicraft.voz.hito.court_mantle")));
                } else if (!quests.isQuestActive(CourtProgress.Q_ROGUE_HUNT)
                        && !quests.isQuestClaimed(CourtProgress.Q_ROGUE_HUNT)) {
                    list.add(new Milestone("court_rogue_hunt",
                            Component.translatable("tenseicraft.voz.hito.court_rogue_hunt")));
                }
            }
            if (CourtProgress.eclipseReady(rpg, quests) && !CourtProgress.eclipseDone(quests)
                    && !quests.isQuestActive(CourtProgress.Q_ECLIPSE_LETTER)
                    && !quests.isQuestActive(CourtProgress.Q_ECLIPSE_INVASION)) {
                list.add(new Milestone("court_eclipse",
                        Component.translatable("tenseicraft.voz.hito.court_eclipse")));
            }
        }

        // 3. Elegir Senda
        if (rpg.getSkillTree().isAwakened() && rpg.hasMetWorldTraveler() && SkillTree.senda(rpg) == null) {
            list.add(new Milestone("senda", Component.translatable("tenseicraft.voz.hito.senda")));
        }

        // 4. Rama de la Habilidad Única (Rango C)
        if (SkillTree.unique(rpg) != null && rankIdx >= UniqueSkill.TIER_BRANCH
                && rpg.getSkillTree().getUniqueBranch().isEmpty()) {
            // El id lleva la Única: tras una Ofrenda la rama se vuelve a elegir y merece aviso nuevo
            list.add(new Milestone("unique_branch_" + SkillTree.unique(rpg).name(),
                    Component.translatable("tenseicraft.voz.hito.unique_branch")));
        }

        // 5. Unirse a una facción (Rango D+)
        if (rankIdx >= AdventurerRank.D.getIndex() && !rpg.hasReceivedSpiritualSword() && !rpg.isMiraiRecruited()
                && !rpg.hasCourtGrimoire() && !courtTrialActive(quests)) {
            list.add(new Milestone("faction", Component.translatable("tenseicraft.voz.hito.faction")));
        }

        // 1. Inicio: Jake y luego el Gremio
        if (!rpg.hasMetWorldTraveler()) {
            list.add(new Milestone("start_jake", Component.translatable("tenseicraft.voz.hito.start_jake")));
        } else if (!rpg.isGuildRegistered()) {
            list.add(new Milestone("start_guild", Component.translatable("tenseicraft.voz.hito.start_guild")));
        }
        return list;
    }

    private static boolean untouched(PlayerQuestData quests, String id) {
        return !quests.isQuestActive(id) && !quests.isCompleted(id) && !quests.isQuestClaimed(id);
    }

    private static boolean courtTrialActive(PlayerQuestData quests) {
        return quests.isQuestActive(CourtProgress.Q_INITIATION) || quests.isQuestActive(CourtProgress.Q_ERIKA_TRIAL)
                || quests.isQuestActive(CourtProgress.Q_ERIKA_SPECIAL_TRIAL)
                || quests.isQuestActive(CourtProgress.Q_LEGACY_OUTCAST_TRIAL)
                || quests.isQuestActive(CourtProgress.Q_LEGACY_OUTCAST_GRIMOIRE);
    }
}
