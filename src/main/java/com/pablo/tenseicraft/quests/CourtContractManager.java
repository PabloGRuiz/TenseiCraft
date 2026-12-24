package com.pablo.tenseicraft.quests;

import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.FactionType;
import com.pablo.tenseicraft.items.ModItems;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * Tablón rotativo de contratos de los Magos de la Corte (en el Mago Anciano). Mismo ritmo que el del Gremio:
 * un lote nuevo cada hora real (o al cobrar los {@value #BOARD_SIZE} del lote), escalado al Rango del jugador.
 * <p>
 * Tipos: Caza de Fugitivo, Célula del Eclipse, Anomalía de Maná, Reactivos Arcanos, Escolta de Aprendiz,
 * Prueba del Grimorio y, desde Rango C, el Ritual de Sellado semanal. Los de campo viven en
 * {@link com.pablo.tenseicraft.court.CourtFieldOps}.
 */
public final class CourtContractManager {

    public static final int BOARD_SIZE = 5;
    public static final String PREFIX = "court_c_";
    private static final String RITUAL_PREFIX = "court_c_ritual_";

    private static final int[] XP = {600, 1000, 1700, 2900, 4800, 8200};
    private static final int[] TENC = {35, 70, 140, 280, 560, 1100};

    /** Magos de Iron's que pueden ser fugitivos, por Rango mínimo. */
    private static final String[] FUGITIVES_LOW = {"pyromancer", "cryomancer", "apothecarist", "necromancer", "archevoker"};
    private static final String[] FUGITIVES_HIGH = {"pyromancer", "cryomancer", "archevoker", "necromancer", "cultist", "citadel_keeper"};

    private record Reagent(String key, Item item, int count) {}

    private static final List<Reagent> LOW_REAGENTS = List.of(
            new Reagent("amethyst", Items.AMETHYST_SHARD, 8),
            new Reagent("lapis", Items.LAPIS_LAZULI, 12),
            new Reagent("glowstone", Items.GLOWSTONE_DUST, 12),
            new Reagent("redstone", Items.REDSTONE, 24),
            new Reagent("spider_eye", Items.SPIDER_EYE, 6)
    );
    private static final List<Reagent> HIGH_REAGENTS = List.of(
            new Reagent("blaze", Items.BLAZE_POWDER, 6),
            new Reagent("ender_pearl", Items.ENDER_PEARL, 4),
            new Reagent("ghast_tear", Items.GHAST_TEAR, 2),
            new Reagent("phantom", Items.PHANTOM_MEMBRANE, 4),
            new Reagent("amethyst", Items.AMETHYST_SHARD, 16)
    );

    private CourtContractManager() {}

    // ------------------------------------------------------------------ Ids

    public static boolean isCourtContractId(@Nullable String id) {
        return id != null && id.startsWith(PREFIX);
    }

    public static boolean isRitualId(@Nullable String id) {
        return id != null && id.startsWith(RITUAL_PREFIX);
    }

    /** Contratos del lote horario (el Ritual semanal queda fuera: dura toda la semana). */
    public static boolean isHourlyCourtId(@Nullable String id) {
        return isCourtContractId(id) && !isRitualId(id);
    }

    private static String ritualId(long week) {
        return RITUAL_PREFIX + week;
    }

    // ------------------------------------------------------------------ Generación

    /** Registra (en este lado, cliente o servidor) los contratos del lote actual del jugador. */
    public static List<Quest> getHourlyCourtQuests(@Nullable PlayerQuestData data, @Nullable AdventurerRank rank) {
        long cycle = data != null ? data.getCourtBoardCycle()
                : Math.max(1L, System.currentTimeMillis() / GuildContractManager.CONTRACT_DURATION_MS);
        return getHourlyCourtQuests(cycle, rank);
    }

    public static List<Quest> getHourlyCourtQuests(long cycle, @Nullable AdventurerRank rank) {
        AdventurerRank r = rank != null ? rank : AdventurerRank.F;
        List<Quest> list = new ArrayList<>();
        list.add(fugitive(cycle, r));
        list.add(field(PREFIX + "cell_" + cycle, "cell", QuestType.COURT_ECLIPSE_CELL, r, 1.0F, 1.0F, 1));
        list.add(field(PREFIX + "anomaly_" + cycle, "anomaly", QuestType.COURT_MANA_ANOMALY, r, 1.1F, 1.0F, 1));
        list.add(reagents(cycle, r));
        list.add(field(PREFIX + "escort_" + cycle, "escort", QuestType.FIELD_ESCORT, r, 1.0F, 1.1F, 1));
        list.add(field(PREFIX + "trial_" + cycle, "trial", QuestType.COURT_GRIMOIRE_TRIAL, r, 0.8F, 0.8F, 6 + r.getIndex()));
        if (r.getIndex() >= AdventurerRank.C.getIndex()) {
            list.add(ritual(GuildContractManager.currentWeek(), r));
        }
        for (Quest q : list) QuestRegistry.register(q);
        return list;
    }

    /** Vuelve a registrar un contrato tras un reinicio (el registro vive en memoria). */
    public static void ensureRegistered(String id, @Nullable AdventurerRank rank) {
        if (!isCourtContractId(id) || QuestRegistry.getQuest(id) != null) return;
        try {
            long n = Long.parseLong(id.substring(id.lastIndexOf('_') + 1));
            if (isRitualId(id)) {
                QuestRegistry.register(ritual(n, rank != null ? rank : AdventurerRank.C));
            } else {
                getHourlyCourtQuests(n, rank);
            }
        } catch (NumberFormatException ignored) {
            // formato inesperado: se ignora
        }
    }

    private static Quest make(String id, String key, QuestType type, AdventurerRank rank, int target,
                              int xp, int tenc, @Nullable Item requiredItem, @Nullable String targetMobId) {
        String base = "tenseicraft.quest.court." + key;
        return new Quest(id, base + ".title", base + ".desc", null, rank, type, target, 0,
                xp, ModItems.TENC.get(), tenc, 0, requiredItem,
                false, false, null, FactionType.COURT_MAGES, 0, targetMobId, false);
    }

    private static Quest field(String id, String key, QuestType type, AdventurerRank rank,
                               float xpMult, float tencMult, int target) {
        int i = rank.getIndex();
        return make(id, key, type, rank, target, Math.round(XP[i] * xpMult), Math.round(TENC[i] * tencMult), null, null);
    }

    private static Quest fugitive(long cycle, AdventurerRank rank) {
        String[] pool = rank.getIndex() >= AdventurerRank.B.getIndex() ? FUGITIVES_HIGH : FUGITIVES_LOW;
        String mage = pool[(int) Math.floorMod(cycle * 5 + rank.getIndex(), (long) pool.length)];
        int i = rank.getIndex();
        return make(PREFIX + "fugitive_" + cycle, "fugitive." + mage, QuestType.COURT_FUGITIVE, rank, 1,
                Math.round(XP[i] * 1.2F), Math.round(TENC[i] * 1.2F), null, mage);
    }

    private static Quest reagents(long cycle, AdventurerRank rank) {
        List<Reagent> pool = rank.getIndex() >= AdventurerRank.C.getIndex() ? HIGH_REAGENTS : LOW_REAGENTS;
        Reagent r = pool.get((int) Math.floorMod(cycle * 3 + rank.getIndex(), (long) pool.size()));
        int i = rank.getIndex();
        return make(PREFIX + "reagents_" + cycle, "reagents." + r.key(), QuestType.COLLECT_ITEMS, rank, r.count(),
                Math.round(XP[i] * 0.6F), Math.round(TENC[i] * 0.8F), r.item(), null);
    }

    private static Quest ritual(long week, AdventurerRank rank) {
        int i = rank.getIndex();
        return make(ritualId(week), "ritual", QuestType.COURT_RITUAL, rank, 1, XP[i] * 4, TENC[i] * 5, null, null);
    }

    // ------------------------------------------------------------------ Tablón

    /**
     * Los {@value #BOARD_SIZE} contratos que ofrece el Mago Anciano en este lote. La elección se guarda por ciclo
     * para que no cambie al reabrir el tablón; el Ritual semanal, si está disponible, ocupa siempre un lugar.
     */
    public static List<Quest> getBoardOffer(@Nullable PlayerQuestData data, @Nullable AdventurerRank rank) {
        AdventurerRank r = rank != null ? rank : AdventurerRank.F;
        List<Quest> hourly = getHourlyCourtQuests(data, r);
        long cycle = data != null ? data.getCourtBoardCycle()
                : Math.max(1L, System.currentTimeMillis() / GuildContractManager.CONTRACT_DURATION_MS);

        if (data != null && data.getCourtBoardOfferCycle() == cycle && data.getCourtBoardOfferRank() == r.getIndex()
                && !data.getCourtBoardOffer().isEmpty()) {
            List<Quest> stored = new ArrayList<>();
            for (String id : data.getCourtBoardOffer()) {
                ensureRegistered(id, r);
                Quest q = QuestRegistry.getQuest(id);
                if (q != null) stored.add(q);
            }
            if (!stored.isEmpty()) return stored;
        }

        Quest ritual = null;
        List<Quest> pool = new ArrayList<>();
        for (Quest q : hourly) {
            if (isRitualId(q.id())) ritual = q;
            else pool.add(q);
        }
        pool.sort(Comparator.comparing(Quest::id));
        Collections.shuffle(pool, new Random(cycle * 977L + r.getIndex() * 131L));

        List<Quest> chosen = new ArrayList<>();
        if (ritual != null && (data == null || !data.isQuestClaimed(ritual.id()))) chosen.add(ritual);
        for (Quest q : pool) {
            if (chosen.size() >= BOARD_SIZE) break;
            chosen.add(q);
        }
        if (data != null) {
            List<String> ids = new ArrayList<>();
            for (Quest q : chosen) ids.add(q.id());
            data.setCourtBoardOffer(cycle, r.getIndex(), ids);
        }
        return chosen;
    }

    /** Bonus por cobrar todo el lote: 1,6 veces el Tenc de un contrato de campo de tu Rango. */
    public static long streakBonusTenc(AdventurerRank rank) {
        return Math.round(TENC[(rank != null ? rank : AdventurerRank.F).getIndex()] * 1.6F);
    }
}
