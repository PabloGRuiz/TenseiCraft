package com.pablo.tenseicraft.quests;

import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.FactionType;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.items.ModItems;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * Genera el tablón rotativo de contratos del Gremio de Aventureros.
 * Ya no existen misiones diarias: todos los contratos del tablón duran 1 hora de la vida real
 * y se reinician automáticamente si el jugador completa los 5 contratos del ciclo actual.
 */
public class GuildContractManager {

    public static final long CONTRACT_DURATION_MS = 3_600_000L; // 1 hora real
    public static final long WEEK_MS = 7L * 24L * CONTRACT_DURATION_MS; // Gran Encargo semanal

    public static long currentWeek() {
        return System.currentTimeMillis() / WEEK_MS;
    }

    public static String grandCommissionId(long week) {
        return "guild_grand_" + week;
    }

    public static boolean isGrandCommissionId(String questId) {
        return questId != null && questId.startsWith("guild_grand_");
    }

    /** Vuelve a registrar un contrato de campo/Gran Encargo tras un reinicio del servidor (el registro vive en memoria). */
    public static void ensureRegistered(String questId, AdventurerRank rank) {
        if (questId == null || QuestRegistry.getQuest(questId) != null) return;
        if (CourtContractManager.isCourtContractId(questId)) {
            CourtContractManager.ensureRegistered(questId, rank);
            return;
        }
        AdventurerRank safeRank = rank != null ? rank : AdventurerRank.F;
        try {
            if (isGrandCommissionId(questId)) {
                QuestRegistry.register(generateGrandCommission(Long.parseLong(questId.substring("guild_grand_".length())), safeRank));
            } else if (questId.startsWith("guild_field_")) {
                getHourlyGuildQuests(Long.parseLong(questId.substring(questId.lastIndexOf('_') + 1)), safeRank);
            }
        } catch (NumberFormatException ignored) {
            // id con formato inesperado: se ignora
        }
    }

    public static boolean isFieldContractId(String questId) {
        return questId != null && (questId.startsWith("guild_field_") || isGrandCommissionId(questId));
    }

    public static List<Quest> getHourlyGuildQuests(PlayerQuestData questData, AdventurerRank rank) {
        long cycle = (questData != null && questData.getGuildBoardCycle() > 0L)
                ? questData.getGuildBoardCycle()
                : Math.max(1L, System.currentTimeMillis() / CONTRACT_DURATION_MS);
        return getHourlyGuildQuests(cycle, rank);
    }

    public static List<String> getCycleQuestIds(long cycle) {
        return List.of(
                "guild_hunt_" + cycle,
                "guild_soul_" + cycle,
                "guild_supply_" + cycle,
                "guild_bandit_" + cycle,
                "guild_patrol_" + cycle,
                "guild_field_a_" + cycle,
                "guild_field_b_" + cycle,
                "guild_gate_" + cycle
        );
    }

    public static List<String> getAllCapitalErrandIds(AdventurerRank rank) {
        List<String> ids = new ArrayList<>(List.of(
                "capital_errand_timber",
                "capital_errand_torches",
                "capital_errand_provisions",
                "capital_errand_masonry",
                "capital_errand_perimeter",
                "capital_errand_letter",
                "capital_errand_arcane_seal",
                "capital_errand_forge_order",
                "capital_errand_guard_dispatch",
                "capital_errand_remedy_parcel"
        ));
        if (rank != null && rank.getIndex() >= AdventurerRank.E.getIndex()) {
            ids.add("capital_errand_route_ledger");
        }
        return ids;
    }

    public static boolean isCapitalErrandId(String questId) {
        return questId != null && questId.startsWith("capital_errand_");
    }

    public static boolean isHourlyResetGuildQuest(String questId) {
        return isTimedGuildContractId(questId) || isCapitalErrandId(questId);
    }

    public static boolean isTimedGuildContractId(String questId) {
        if (questId == null) return false;
        return questId.startsWith("guild_hunt_")
                || questId.startsWith("guild_soul_")
                || questId.startsWith("guild_supply_")
                || questId.startsWith("guild_bandit_")
                || questId.startsWith("guild_patrol_")
                || questId.startsWith("guild_field_")
                || questId.startsWith("guild_gate_")
                || questId.startsWith("daily_");
    }

    /**
     * Genera los 5 contratos rotativos del Gremio para el ciclo horario y Rango de Poder dado.
     */
    public static List<Quest> getHourlyGuildQuests(long cycle, AdventurerRank rank) {
        AdventurerRank safeRank = (rank != null) ? rank : AdventurerRank.F;
        List<Quest> contracts = new ArrayList<>();

        contracts.add(generateHuntContract(cycle, safeRank));
        contracts.add(generateSoulContract(cycle, safeRank));
        contracts.add(generateSupplyContract(cycle, safeRank));
        contracts.add(generateBanditContract(cycle, safeRank));
        contracts.add(generatePatrolContract(cycle, safeRank));

        // Contratos de Campo: dos por ciclo, rotando entre Recompensa, Escolta e Investigación
        int firstKind = (int) Math.floorMod(cycle + safeRank.getIndex(), 3L);
        contracts.add(generateFieldContract("guild_field_a_" + cycle, firstKind, safeRank));
        contracts.add(generateFieldContract("guild_field_b_" + cycle, (firstKind + 1) % 3, safeRank));

        // Contrato de Portal: al aceptarlo se abre una mazmorra cerca (si otro la cierra antes, falla)
        contracts.add(generateGateContract(cycle, safeRank));

        // Gran Encargo semanal (mini-raid) desde Rango E
        if (safeRank.getIndex() >= AdventurerRank.E.getIndex()) {
            contracts.add(generateGrandCommission(currentWeek(), safeRank));
        }

        for (Quest q : contracts) {
            QuestRegistry.register(q);
        }

        return contracts;
    }

    private static Quest makeGuildContract(String id, String titleKey, String descKey, AdventurerRank rank,
                                           QuestType type, int targetCount, int targetRankIndex, int rewardXp,
                                           Item rewardItem, int rewardItemCount,
                                           int rewardRep, Item requiredItem) {
        return new Quest(
                id, titleKey, descKey, null, rank, type, targetCount, targetRankIndex,
                rewardXp, rewardItem, rewardItemCount, rewardRep, requiredItem,
                false, false, null, FactionType.ADVENTURERS_GUILD, Math.max(10, rewardRep), null, false
        );
    }

    private static Quest generateHuntContract(long cycle, AdventurerRank rank) {
        String id = "guild_hunt_" + cycle;
        return switch (rank) {
            case F -> makeGuildContract(id, "tenseicraft.quest.daily_hunt_f.title", "tenseicraft.quest.daily_hunt_f.desc",
                    rank, QuestType.KILL_MOBS_BY_RANK, 6, ThreatLevel.F.ordinal(), 250, ModItems.TENC.get(), 15, 15, null);
            case E -> makeGuildContract(id, "tenseicraft.quest.daily_hunt_e.title", "tenseicraft.quest.daily_hunt_e.desc",
                    rank, QuestType.KILL_MOBS_BY_RANK, 5, ThreatLevel.E.ordinal(), 450, ModItems.TENC.get(), 30, 20, null);
            case D -> makeGuildContract(id, "tenseicraft.quest.daily_hunt_d.title", "tenseicraft.quest.daily_hunt_d.desc",
                    rank, QuestType.KILL_MOBS_BY_RANK, 5, ThreatLevel.D.ordinal(), 750, ModItems.TENC.get(), 60, 25, null);
            case C -> makeGuildContract(id, "tenseicraft.quest.daily_hunt_c.title", "tenseicraft.quest.daily_hunt_c.desc",
                    rank, QuestType.KILL_MOBS_BY_RANK, 4, ThreatLevel.C.ordinal(), 1300, ModItems.TENC.get(), 120, 30, null);
            case B -> makeGuildContract(id, "tenseicraft.quest.daily_hunt_b.title", "tenseicraft.quest.daily_hunt_b.desc",
                    rank, QuestType.KILL_MOBS_BY_RANK, 3, ThreatLevel.B.ordinal(), 2200, ModItems.TENC.get(), 250, 40, null);
            case A -> makeGuildContract(id, "tenseicraft.quest.daily_hunt_a.title", "tenseicraft.quest.daily_hunt_a.desc",
                    rank, QuestType.KILL_MOBS_BY_RANK, 2, ThreatLevel.A.ordinal(), 3800, ModItems.TENC.get(), 500, 50, null);
        };
    }

    private static Quest generateSoulContract(long cycle, AdventurerRank rank) {
        String id = "guild_soul_" + cycle;
        if (rank.getIndex() >= AdventurerRank.B.getIndex()) {
            return makeGuildContract(id, "tenseicraft.quest.daily_soul_high.title", "tenseicraft.quest.daily_soul_high.desc",
                    rank, QuestType.COLLECT_ITEMS, 1, 0, 2800, ModItems.TENC.get(), 350, 45, ModItems.RADIANT_SOUL_GEM.get());
        } else if (rank.getIndex() >= AdventurerRank.D.getIndex()) {
            return makeGuildContract(id, "tenseicraft.quest.daily_soul_mid.title", "tenseicraft.quest.daily_soul_mid.desc",
                    rank, QuestType.COLLECT_ITEMS, 2, 0, 1100, ModItems.TENC.get(), 120, 30, ModItems.RESONANT_SOUL_CRYSTAL.get());
        } else {
            return makeGuildContract(id, "tenseicraft.quest.daily_soul_low.title", "tenseicraft.quest.daily_soul_low.desc",
                    rank, QuestType.COLLECT_ITEMS, 4, 0, 400, ModItems.TENC.get(), 45, 20, ModItems.LESSER_SOUL_FRAGMENT.get());
        }
    }

    /** Pedido de suministros: clásicos del Gremio + pedidos que obligan a viajar a un bioma concreto. */
    private record SupplyOrder(String key, Item item, int count, int xp, int tenc, int rep) {}

    private static final List<SupplyOrder> LOW_SUPPLY = List.of(
            new SupplyOrder("iron", Items.IRON_INGOT, 8, 350, 30, 15),
            new SupplyOrder("leather", Items.LEATHER, 6, 300, 25, 15),
            new SupplyOrder("arrows", Items.ARROW, 16, 320, 25, 15),
            new SupplyOrder("biome:cactus", Items.CACTUS, 16, 380, 32, 15),
            new SupplyOrder("biome:snowball", Items.SNOWBALL, 16, 360, 30, 15),
            new SupplyOrder("biome:kelp", Items.DRIED_KELP, 24, 360, 30, 15),
            new SupplyOrder("biome:bamboo", Items.BAMBOO, 24, 380, 32, 15),
            new SupplyOrder("biome:slime", Items.SLIME_BALL, 4, 420, 40, 18),
            new SupplyOrder("biome:berries", Items.SWEET_BERRIES, 16, 360, 30, 15)
    );

    private static final List<SupplyOrder> HIGH_SUPPLY = List.of(
            new SupplyOrder("gold", Items.GOLD_INGOT, 6, 800, 90, 25),
            new SupplyOrder("diamond", Items.DIAMOND, 2, 1600, 180, 35),
            new SupplyOrder("lapis", Items.LAPIS_LAZULI, 16, 900, 85, 25),
            new SupplyOrder("biome:amethyst", Items.AMETHYST_SHARD, 12, 1000, 110, 28),
            new SupplyOrder("biome:prismarine", Items.PRISMARINE_SHARD, 12, 1200, 130, 30),
            new SupplyOrder("biome:blaze", Items.BLAZE_ROD, 4, 1500, 170, 35),
            new SupplyOrder("biome:packed_ice", Items.PACKED_ICE, 16, 950, 100, 26),
            new SupplyOrder("biome:honeycomb", Items.HONEYCOMB, 6, 1000, 110, 28)
    );

    private static Quest generateSupplyContract(long cycle, AdventurerRank rank) {
        String id = "guild_supply_" + cycle;
        List<SupplyOrder> pool = rank.getIndex() >= AdventurerRank.C.getIndex() ? HIGH_SUPPLY : LOW_SUPPLY;
        SupplyOrder o = pool.get((int) Math.floorMod(cycle * 7 + rank.getIndex(), (long) pool.size()));
        String base = o.key().startsWith("biome:")
                ? "tenseicraft.quest.biome_supply." + o.key().substring(6)
                : "tenseicraft.quest.daily_supply_" + o.key();
        return makeGuildContract(id, base + ".title", base + ".desc", rank, QuestType.COLLECT_ITEMS,
                o.count(), 0, o.xp(), ModItems.TENC.get(), o.tenc(), o.rep(), o.item());
    }

    private static final int[] FIELD_XP = {500, 900, 1500, 2600, 4400, 7600};
    private static final int[] FIELD_TENC = {30, 60, 120, 240, 500, 1000};

    private static Quest generateFieldContract(String id, int kind, AdventurerRank rank) {
        int r = rank.getIndex();
        int xp = FIELD_XP[r];
        int tenc = FIELD_TENC[r];
        int rep = 20 + 5 * r;
        return switch (kind) {
            case 1 -> makeGuildContract(id, "tenseicraft.quest.field.escort.title", "tenseicraft.quest.field.escort.desc",
                    rank, QuestType.FIELD_ESCORT, 1, 0, xp, ModItems.TENC.get(), Math.round(tenc * 1.1F), rep, null);
            case 2 -> makeGuildContract(id, "tenseicraft.quest.field.investigate.title", "tenseicraft.quest.field.investigate.desc",
                    rank, QuestType.FIELD_INVESTIGATE, 4, 0, Math.round(xp * 1.25F), ModItems.TENC.get(), tenc, rep, null);
            default -> makeGuildContract(id, "tenseicraft.quest.field.bounty.title", "tenseicraft.quest.field.bounty.desc",
                    rank, QuestType.FIELD_BOUNTY, 1, 0, xp, ModItems.TENC.get(), tenc, rep, null);
        };
    }

    private static Quest generateGateContract(long cycle, AdventurerRank rank) {
        int r = rank.getIndex();
        return makeGuildContract("guild_gate_" + cycle, "tenseicraft.quest.gate.title", "tenseicraft.quest.gate.desc",
                rank, QuestType.GATE_RAID, 1, 0, Math.round(FIELD_XP[r] * 1.5F), ModItems.TENC.get(),
                Math.round(FIELD_TENC[r] * 1.5F), 25 + 5 * r, null);
    }

    /** Cantidad de misiones que ofrece el tablón del Gremio en cada ciclo. */
    public static final int BOARD_SIZE = 10;

    /**
     * Tablón del Gremio: de todo el pool disponible para el rango (contratos del ciclo + encargos y misiones del Gremio)
     * elige {@value #BOARD_SIZE} distintas. La elección se guarda por ciclo para que no cambie al reabrir el tablón.
     * El Gran Encargo semanal, si está disponible, ocupa siempre uno de los lugares.
     */
    public static List<Quest> getBoardOffer(PlayerQuestData questData, AdventurerRank rank) {
        AdventurerRank safeRank = rank != null ? rank : AdventurerRank.F;
        List<Quest> hourly = getHourlyGuildQuests(questData, safeRank);
        long cycle = questData != null ? questData.getGuildBoardCycle()
                : Math.max(1L, System.currentTimeMillis() / CONTRACT_DURATION_MS);

        if (questData != null && questData.getBoardOfferCycle() == cycle
                && questData.getBoardOfferRank() == safeRank.getIndex() && !questData.getBoardOffer().isEmpty()) {
            List<Quest> stored = new ArrayList<>();
            for (String id : questData.getBoardOffer()) {
                ensureRegistered(id, safeRank);
                Quest q = QuestRegistry.getQuest(id);
                if (q != null) stored.add(q);
            }
            if (!stored.isEmpty()) return stored;
        }

        Quest grand = null;
        List<Quest> pool = new ArrayList<>();
        for (Quest q : hourly) {
            if (isGrandCommissionId(q.id())) grand = q;
            else pool.add(q);
        }
        for (Quest q : QuestRegistry.getQuestsForRank(safeRank)) {
            if (!isTimedGuildContractId(q.id()) && !pool.contains(q)) pool.add(q);
        }
        if (questData != null) {
            // NO excluir misiones ya activas del lote actual: el pool de 10 permanece fijo hasta completarse o reiniciarse
            pool.removeIf(q -> questData.isQuestClaimed(q.id()) && !(q.repeatable() || isHourlyResetGuildQuest(q.id())));
            pool.removeIf(q -> isHourlyResetGuildQuest(q.id()) && questData.isQuestClaimed(q.id()));
        }
        pool.sort(java.util.Comparator.comparing(Quest::id));
        java.util.Collections.shuffle(pool, new java.util.Random(cycle * 31L + safeRank.getIndex() * 7919L));

        List<Quest> chosen = new ArrayList<>();
        if (grand != null && (questData == null || !questData.isQuestClaimed(grand.id()))) chosen.add(grand);
        for (Quest q : pool) {
            if (chosen.size() >= BOARD_SIZE) break;
            chosen.add(q);
        }
        if (questData != null) {
            List<String> ids = new ArrayList<>();
            for (Quest q : chosen) ids.add(q.id());
            questData.setBoardOffer(cycle, safeRank.getIndex(), ids);
        }
        return chosen;
    }

    /** Gran Encargo semanal: 4 oleadas + jefe. El tema rota cada semana (forajidos, Vacío, no-muertos). */
    public static Quest generateGrandCommission(long week, AdventurerRank rank) {
        int r = rank.getIndex();
        int theme = (int) Math.floorMod(week, 3L);
        return makeGuildContract(grandCommissionId(week), "tenseicraft.quest.grand." + theme + ".title",
                "tenseicraft.quest.grand." + theme + ".desc", rank, QuestType.GRAND_COMMISSION, 5, 0,
                FIELD_XP[r] * 4, ModItems.TENC.get(), FIELD_TENC[r] * 5, 60, null);
    }

    private static Quest generateBanditContract(long cycle, AdventurerRank rank) {
        String id = "guild_bandit_" + cycle;
        return makeGuildContract(id, "tenseicraft.quest.daily_bandit.title", "tenseicraft.quest.daily_bandit.desc",
                rank, QuestType.KILL_SPECIFIC_MOB, 3, 0, 650, ModItems.TENC.get(), 75, 25, null);
    }

    private static Quest generatePatrolContract(long cycle, AdventurerRank rank) {
        String id = "guild_patrol_" + cycle;
        return makeGuildContract(id, "tenseicraft.quest.daily_patrol.title", "tenseicraft.quest.daily_patrol.desc",
                rank, QuestType.PATROL_VILLAGE, 4, 0, 550, ModItems.TENC.get(), 65, 20, null);
    }
}
