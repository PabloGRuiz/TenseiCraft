package com.pablo.tenseicraft.quests;

import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.FactionType;
import com.pablo.tenseicraft.items.ModItems;
import net.minecraft.world.item.Items;

import java.util.*;

public class QuestRegistry {

    private static final Map<String, Quest> QUESTS = new LinkedHashMap<>();

    // =========================================================================
    // MISIONES PRINCIPALES (HISTORIA OFICIAL DE TENSEICRAFT — INICIO EN CIUDAD VEGA)
    // =========================================================================

    public static final Quest MAIN_01_TRAVELER = register(Quest.mainQuest(
            "main_01_traveler",
            "tenseicraft.quest.main_01_traveler.title",
            "tenseicraft.quest.main_01_traveler.desc",
            "tenseicraft.quest.main_01_traveler.objective",
            1,
            null
    ));

    public static final Quest MAIN_02_GUILD = register(Quest.mainQuest(
            "main_02_guild",
            "tenseicraft.quest.main_02_guild.title",
            "tenseicraft.quest.main_02_guild.desc",
            "tenseicraft.quest.main_02_guild.objective",
            1,
            "main_01_traveler"
    ));

    public static final Quest MAIN_03_FIRST_BLOOD = register(Quest.mainQuest(
            "main_03_first_blood",
            "tenseicraft.quest.main_03_first_blood.title",
            "tenseicraft.quest.main_03_first_blood.desc",
            "tenseicraft.quest.main_03_first_blood.objective",
            1,
            "main_02_guild"
    ));

    public static final Quest MAIN_04_ASCEND_E = register(Quest.mainQuest(
            "main_04_ascend_e",
            "tenseicraft.quest.main_04_ascend_e.title",
            "tenseicraft.quest.main_04_ascend_e.desc",
            "tenseicraft.quest.main_04_ascend_e.objective",
            1,
            "main_03_first_blood"
    ));

    public static final Quest MAIN_05_ASCEND_D = register(Quest.mainQuest(
            "main_05_ascend_d",
            "tenseicraft.quest.main_05_ascend_d.title",
            "tenseicraft.quest.main_05_ascend_d.desc",
            "tenseicraft.quest.main_05_ascend_d.objective",
            1,
            "main_04_ascend_e"
    ));

    public static final Quest MAIN_06_JOIN_FACTION = register(Quest.mainQuest(
            "main_06_join_faction",
            "tenseicraft.quest.main_06_join_faction.title",
            "tenseicraft.quest.main_06_join_faction.desc",
            "tenseicraft.quest.main_06_join_faction.objective",
            1,
            "main_05_ascend_d"
    ));

    public static final Quest MAIN_07_VOID_OR_BOSS = register(Quest.mainQuest(
            "main_07_void_or_boss",
            "tenseicraft.quest.main_07_void_or_boss.title",
            "tenseicraft.quest.main_07_void_or_boss.desc",
            "tenseicraft.quest.main_07_void_or_boss.objective",
            1,
            "main_06_join_faction"
    ));

    // Two steps: 1) true awakening (First Release / Primordial Force / Mana Zone), 2) Power Rank B or higher.
    public static final Quest MAIN_08_TRUE_AWAKENING = register(Quest.mainQuest(
            "main_08_true_awakening",
            "tenseicraft.quest.main_08_true_awakening.title",
            "tenseicraft.quest.main_08_true_awakening.desc",
            "tenseicraft.quest.main_08_true_awakening.objective",
            2,
            "main_07_void_or_boss"
    ));

    public static int computeMainQuestRpgXp(AdventurerRank rank, int currentLevel) {
        AdventurerRank safeRank = (rank != null) ? rank : AdventurerRank.F;
        int baseByRank = switch (safeRank) {
            case F -> 450;
            case E -> 2600;
            case D -> 7000;
            case C -> 14000;
            case B -> 23000;
            case A -> 35000;
        };
        int lvl = Math.max(1, currentLevel);
        int nextLevelXp = 80 + ((lvl - 1) * 35) + ((lvl - 1) * (lvl - 1) * 3);
        return Math.max(baseByRank, Math.round(nextLevelXp * 1.65F));
    }

    public static int computeMainQuestVanillaXp(AdventurerRank rank) {
        AdventurerRank safeRank = (rank != null) ? rank : AdventurerRank.F;
        return switch (safeRank) {
            case F -> 120;
            case E -> 250;
            case D -> 450;
            case C -> 750;
            case B -> 1200;
            case A -> 2000;
        };
    }

    // =========================================================================
    // MISIONES SECUNDARIAS DEL GREMIO Y DE LOS SEGADORES
    // =========================================================================

    public static final Quest ALICE_SPIRITUAL_TRIAL = register(new Quest(
            "alice_spiritual_trial",
            "tenseicraft.quest.alice_trial.title",
            "tenseicraft.quest.alice_trial.desc",
            null,
            AdventurerRank.F,
            QuestType.KILL_MOBS_BY_RANK,
            5,
            2, // Rank D or higher (Brujas, Hoglins, Ahogados con tridente, etc.)
            500,
            ModItems.SPIRITUAL_SWORD.get(),
            1,
            0,
            null,
            false,
            false,
            null,
            FactionType.SPIRITUAL_REAPERS,
            25,
            null,
            false
    ));

    public static final Quest NOVICE_HUNT = register(new Quest(
            "novice_hunt",
            "tenseicraft.quest.novice_hunt.title",
            "tenseicraft.quest.novice_hunt.desc",
            AdventurerRank.F,
            QuestType.KILL_MOBS_BY_RANK,
            5,
            0, // Rank F or higher
            150,
            Items.IRON_INGOT,
            5
    ));

    public static final Quest BEAST_TRAPPER = register(new Quest(
            "beast_trapper",
            "tenseicraft.quest.beast_trapper.title",
            "tenseicraft.quest.beast_trapper.desc",
            AdventurerRank.F,
            QuestType.HUNT_ANIMALS,
            6,
            0,
            150,
            Items.LEATHER,
            4
    ));

    public static final Quest CAVE_PURGE = register(new Quest(
            "cave_purge",
            "tenseicraft.quest.cave_purge.title",
            "tenseicraft.quest.cave_purge.desc",
            AdventurerRank.E,
            QuestType.KILL_MOBS_BY_RANK,
            3,
            2, // Rank D or higher
            350,
            Items.GOLD_INGOT,
            3
    ));

    public static final Quest ARCANE_AWAKENING = register(new Quest(
            "arcane_awakening",
            "tenseicraft.quest.arcane_awakening.title",
            "tenseicraft.quest.arcane_awakening.desc",
            AdventurerRank.E,
            QuestType.EVOLVE_ACCESSORY,
            1,
            0,
            500,
            ModItems.TENC.get(),
            3
    ));

    public static final Quest ABYSSAL_SLAYER = register(new Quest(
            "abyssal_slayer",
            "tenseicraft.quest.abyssal_slayer.title",
            "tenseicraft.quest.abyssal_slayer.desc",
            AdventurerRank.D,
            QuestType.KILL_MOBS_BY_RANK,
            3,
            3, // Rank C or higher
            800,
            Items.DIAMOND,
            2
    ));

    public static final Quest ALICE_CULTIST_HUNT = register(new Quest(
            "alice_cultist_hunt",
            "tenseicraft.quest.cultist_hunt.title",
            "tenseicraft.quest.cultist_hunt.desc",
            null,
            AdventurerRank.B,
            QuestType.KILL_SPECIFIC_MOB,
            1,
            0,
            2500,
            ModItems.CULTIST_SPIRITUAL_SWORD.get(),
            1,
            0,
            null,
            false,
            false,
            null,
            FactionType.SPIRITUAL_REAPERS,
            50,
            null,
            false
    ));

    // =========================================================================
    // ENCARGOS INICIALES REPETIBLES DEL GREMIO EN LA CAPITAL (RANGO F -> TENCS)
    // =========================================================================

    public static final Quest CAPITAL_ERRAND_TIMBER = register(new Quest(
            "capital_errand_timber",
            "tenseicraft.quest.capital_errand_timber.title",
            "tenseicraft.quest.capital_errand_timber.desc",
            null,
            AdventurerRank.F,
            QuestType.COLLECT_ITEMS,
            16,
            0,
            200,
            ModItems.TENC.get(),
            8,
            10,
            Items.OAK_LOG,
            false,
            false,
            null,
            FactionType.ADVENTURERS_GUILD,
            10,
            null,
            false
    ));

    public static final Quest CAPITAL_ERRAND_TORCHES = register(new Quest(
            "capital_errand_torches",
            "tenseicraft.quest.capital_errand_torches.title",
            "tenseicraft.quest.capital_errand_torches.desc",
            null,
            AdventurerRank.F,
            QuestType.COLLECT_ITEMS,
            16,
            0,
            180,
            ModItems.TENC.get(),
            6,
            10,
            Items.TORCH,
            false,
            false,
            null,
            FactionType.ADVENTURERS_GUILD,
            10,
            null,
            false
    ));

    public static final Quest CAPITAL_ERRAND_PROVISIONS = register(new Quest(
            "capital_errand_provisions",
            "tenseicraft.quest.capital_errand_provisions.title",
            "tenseicraft.quest.capital_errand_provisions.desc",
            null,
            AdventurerRank.F,
            QuestType.COLLECT_ITEMS,
            8,
            0,
            220,
            ModItems.TENC.get(),
            10,
            12,
            Items.BREAD,
            false,
            false,
            null,
            FactionType.ADVENTURERS_GUILD,
            12,
            null,
            false
    ));

    public static final Quest CAPITAL_ERRAND_MASONRY = register(new Quest(
            "capital_errand_masonry",
            "tenseicraft.quest.capital_errand_masonry.title",
            "tenseicraft.quest.capital_errand_masonry.desc",
            null,
            AdventurerRank.F,
            QuestType.COLLECT_ITEMS,
            32,
            0,
            180,
            ModItems.TENC.get(),
            7,
            10,
            Items.COBBLESTONE,
            false,
            false,
            null,
            FactionType.ADVENTURERS_GUILD,
            10,
            null,
            false
    ));

    public static final Quest CAPITAL_ERRAND_PERIMETER = register(new Quest(
            "capital_errand_perimeter",
            "tenseicraft.quest.capital_errand_perimeter.title",
            "tenseicraft.quest.capital_errand_perimeter.desc",
            null,
            AdventurerRank.F,
            QuestType.PATROL_VILLAGE,
            4,
            0,
            280,
            ModItems.TENC.get(),
            12,
            15,
            null,
            false,
            false,
            null,
            FactionType.ADVENTURERS_GUILD,
            15,
            null,
            false
    ));

    public static final Quest CAPITAL_ERRAND_LETTER = register(new Quest(
            "capital_errand_letter",
            "tenseicraft.quest.capital_errand_letter.title",
            "tenseicraft.quest.capital_errand_letter.desc",
            null,
            AdventurerRank.F,
            QuestType.DELIVER_LETTER,
            1,
            0,
            240,
            ModItems.TENC.get(),
            9,
            12,
            null,
            false,
            false,
            null,
            FactionType.ADVENTURERS_GUILD,
            12,
            null,
            false
    ));

    public static final Quest CAPITAL_ERRAND_ARCANE_SEAL = register(new Quest(
            "capital_errand_arcane_seal",
            "tenseicraft.quest.capital_errand_arcane_seal.title",
            "tenseicraft.quest.capital_errand_arcane_seal.desc",
            null,
            AdventurerRank.F,
            QuestType.DELIVER_LETTER,
            1,
            0,
            260,
            ModItems.TENC.get(),
            12,
            14,
            null,
            false,
            false,
            null,
            FactionType.ADVENTURERS_GUILD,
            14,
            null,
            false
    ));

    public static final Quest CAPITAL_ERRAND_FORGE_ORDER = register(new Quest(
            "capital_errand_forge_order",
            "tenseicraft.quest.capital_errand_forge_order.title",
            "tenseicraft.quest.capital_errand_forge_order.desc",
            null,
            AdventurerRank.F,
            QuestType.DELIVER_LETTER,
            1,
            0,
            260,
            ModItems.TENC.get(),
            12,
            14,
            null,
            false,
            false,
            null,
            FactionType.ADVENTURERS_GUILD,
            14,
            null,
            false
    ));

    public static final Quest CAPITAL_ERRAND_GUARD_DISPATCH = register(new Quest(
            "capital_errand_guard_dispatch",
            "tenseicraft.quest.capital_errand_guard_dispatch.title",
            "tenseicraft.quest.capital_errand_guard_dispatch.desc",
            null,
            AdventurerRank.F,
            QuestType.DELIVER_LETTER,
            1,
            0,
            250,
            ModItems.TENC.get(),
            11,
            13,
            null,
            false,
            false,
            null,
            FactionType.ADVENTURERS_GUILD,
            13,
            null,
            false
    ));

    public static final Quest CAPITAL_ERRAND_REMEDY_PARCEL = register(new Quest(
            "capital_errand_remedy_parcel",
            "tenseicraft.quest.capital_errand_remedy_parcel.title",
            "tenseicraft.quest.capital_errand_remedy_parcel.desc",
            null,
            AdventurerRank.F,
            QuestType.DELIVER_LETTER,
            1,
            0,
            250,
            ModItems.TENC.get(),
            11,
            13,
            null,
            false,
            false,
            null,
            FactionType.ADVENTURERS_GUILD,
            13,
            null,
            false
    ));

    public static final Quest CAPITAL_ERRAND_ROUTE_LEDGER = register(new Quest(
            "capital_errand_route_ledger",
            "tenseicraft.quest.capital_errand_route_ledger.title",
            "tenseicraft.quest.capital_errand_route_ledger.desc",
            null,
            AdventurerRank.E,
            QuestType.DELIVER_LETTER,
            1,
            0,
            340,
            ModItems.TENC.get(),
            18,
            16,
            null,
            false,
            false,
            null,
            FactionType.ADVENTURERS_GUILD,
            16,
            null,
            false
    ));

    // =========================================================================
    // MISIÓN ESPECIAL IRREPETIBLE DEL GREMIO (RANGO E): EL AVENTURERO NO MUERTO
    // =========================================================================

    public static final Quest GUILD_SPECIAL_UNDEAD_ADVENTURER = register(new Quest(
            "guild_special_undead_adventurer",
            "tenseicraft.quest.guild_special_undead_adventurer.title",
            "tenseicraft.quest.guild_special_undead_adventurer.desc",
            null,
            AdventurerRank.E,
            QuestType.KILL_SPECIFIC_MOB,
            1,
            0,
            1800,
            ModItems.TENC.get(),
            250,
            60,
            null,
            false,
            false,
            null,
            FactionType.ADVENTURERS_GUILD,
            50,
            null,
            false
    ));

    // =========================================================================
    // MISIONES DE FACCIÓN: SEGADORES ESPIRITUALES (Alice — Rango de Poder D+)
    // =========================================================================

    public static final Quest REAPER_ABYSS_VOIDBORN_SWEEP = register(Quest.factionQuest(
            "reaper_abyss_voidborn_sweep",
            "tenseicraft.quest.reaper_abyss_voidborn_sweep.title",
            "tenseicraft.quest.reaper_abyss_voidborn_sweep.desc",
            FactionType.SPIRITUAL_REAPERS, AdventurerRank.D, QuestType.KILL_ABYSS_VOIDBORN,
            6, "any_voidborn", 1800, ModItems.TENC.get(), 60, 30, true
    ));

    public static final Quest REAPER_ABYSS_ELITE_HUNT = register(Quest.factionQuest(
            "reaper_abyss_elite_hunt",
            "tenseicraft.quest.reaper_abyss_elite_hunt.title",
            "tenseicraft.quest.reaper_abyss_elite_hunt.desc",
            FactionType.SPIRITUAL_REAPERS, AdventurerRank.D, QuestType.KILL_ABYSS_VOIDBORN,
            3, "elite_voidborn", 2800, ModItems.RADIANT_SOUL_GEM.get(), 1, 45, true
    ));

    public static final Quest REAPER_ABYSS_COLOSSAL_PURGE = register(Quest.factionQuest(
            "reaper_abyss_colossal_purge",
            "tenseicraft.quest.reaper_abyss_colossal_purge.title",
            "tenseicraft.quest.reaper_abyss_colossal_purge.desc",
            FactionType.SPIRITUAL_REAPERS, AdventurerRank.D, QuestType.KILL_ABYSS_VOIDBORN,
            1, "boss_voidborn", 4500, ModItems.TENC.get(), 120, 70, true
    ));

    // =========================================================================
    // MISIONES DE FACCIÓN: MAGOS DE LA CORTE (Hechicero Anciano — Rango de Poder D+)
    // =========================================================================

    public static final Quest COURT_MAGIC_INITIATION = register(Quest.factionQuest(
            "court_magic_initiation",
            "tenseicraft.quest.court_magic_initiation.title",
            "tenseicraft.quest.court_magic_initiation.desc",
            FactionType.COURT_MAGES, AdventurerRank.D, QuestType.CAST_BASIC_MAGIC_NEAR_EXAMINER,
            1, null, 600, ModItems.TENC.get(), 100, 0, false
    ));

    // Camino Antimagia (alma Irregular con menos de 10 de Espíritu): "Los Excluidos"
    public static final Quest COURT_OUTCAST_TRIAL = register(Quest.factionQuest(
            "court_outcast_trial",
            "tenseicraft.quest.court_outcast_trial.title",
            "tenseicraft.quest.court_outcast_trial.desc",
            FactionType.COURT_MAGES, AdventurerRank.D, QuestType.KILL_SPECIFIC_MOB,
            8, "voidborn_no_magic", 900, ModItems.TENC.get(), 100, 0, false
    ));

    public static final Quest COURT_OUTCAST_GRIMOIRE = register(Quest.factionQuest(
            "court_outcast_grimoire",
            "tenseicraft.quest.court_outcast_grimoire.title",
            "tenseicraft.quest.court_outcast_grimoire.desc",
            FactionType.COURT_MAGES, AdventurerRank.D, QuestType.KILL_SPECIFIC_MOB,
            1, "void_invasion_cleared", 1400, ModItems.TENC.get(), 150, 0, false
    ));

    // Camino Antimagia (desde 2026-12): el rechazado se cruza con Erika y su Antimagia despierta en el duelo.
    // La completa ErikaDuelManager, no una baja concreta.
    public static final Quest COURT_ERIKA_TRIAL = register(Quest.factionQuest(
            "court_erika_trial",
            "tenseicraft.quest.court_erika_trial.title",
            "tenseicraft.quest.court_erika_trial.desc",
            FactionType.COURT_MAGES, AdventurerRank.D, QuestType.KILL_SPECIFIC_MOB,
            1, "erika_duel", 900, ModItems.TENC.get(), 150, 0, false
    ));

    // Primeras misiones como Caballero Mágico: cuenta los contratos de la Corte entregados (PlayerQuestData.claimReward)
    public static final Quest COURT_FIRST_MISSIONS = register(Quest.factionQuest(
            "court_first_missions",
            "tenseicraft.quest.court_first_missions.title",
            "tenseicraft.quest.court_first_missions.desc",
            FactionType.COURT_MAGES, AdventurerRank.D, QuestType.KILL_SPECIFIC_MOB,
            10, "court_contracts", 2000, ModItems.TENC.get(), 300, 0, false
    ));

    // Tras el ascenso a Caballero Intermedio, Erika exige un duelo de rivales (desde Rango B)
    public static final Quest COURT_ERIKA_REMATCH = register(Quest.factionQuest(
            "court_erika_rematch",
            "tenseicraft.quest.court_erika_rematch.title",
            "tenseicraft.quest.court_erika_rematch.desc",
            FactionType.COURT_MAGES, AdventurerRank.B, QuestType.KILL_SPECIFIC_MOB,
            1, "erika_duel", 2500, ModItems.TENC.get(), 400, 0, false
    ));

    // Invasión de la Orden del Eclipse: la carta urgente nunca llega a entregarse (la invasión la interrumpe)
    public static final Quest COURT_ECLIPSE_LETTER = register(Quest.factionQuest(
            "court_eclipse_letter",
            "tenseicraft.quest.court_eclipse_letter.title",
            "tenseicraft.quest.court_eclipse_letter.desc",
            FactionType.COURT_MAGES, AdventurerRank.A, QuestType.KILL_SPECIFIC_MOB,
            1, "eclipse_letter", 0, null, 0, 0, false
    ));

    // La completa EclipseInvasionManager al caer Vesperion
    public static final Quest COURT_ECLIPSE_INVASION = register(Quest.factionQuest(
            "court_eclipse_invasion",
            "tenseicraft.quest.court_eclipse_invasion.title",
            "tenseicraft.quest.court_eclipse_invasion.desc",
            FactionType.COURT_MAGES, AdventurerRank.A, QuestType.KILL_SPECIFIC_MOB,
            1, "eclipse_invasion", 4000, ModItems.TENC.get(), 600, 0, false
    ));

    public static final Quest COURT_ROGUE_MAGE_HUNT = register(Quest.factionQuest(
            "court_rogue_mage_hunt",
            "tenseicraft.quest.court_rogue_mage_hunt.title",
            "tenseicraft.quest.court_rogue_mage_hunt.desc",
            FactionType.COURT_MAGES, AdventurerRank.D, QuestType.KILL_SPECIFIC_MOB,
            1, "rogue_mage", 1000, ModItems.TENC.get(), 150, 0, false
    ));

    public static final Quest COURT_FUGITIVE_ANY = register(Quest.factionQuest(
            "court_fugitive_any",
            "tenseicraft.quest.court_fugitive_any.title",
            "tenseicraft.quest.court_fugitive_any.desc",
            FactionType.COURT_MAGES, AdventurerRank.D, QuestType.KILL_ISB_BOSS,
            2, "any_isb_boss", 2600, ModItems.TENC.get(), 10, 55, true
    ));

    public static final Quest COURT_FUGITIVE_PYROMANCER = register(Quest.factionQuest(
            "court_fugitive_pyromancer",
            "tenseicraft.quest.court_fugitive_pyromancer.title",
            "tenseicraft.quest.court_fugitive_pyromancer.desc",
            FactionType.COURT_MAGES, AdventurerRank.D, QuestType.KILL_ISB_BOSS,
            1, "pyromancer", 1600, ModItems.TENC.get(), 6, 35, true
    ));

    public static final Quest COURT_FUGITIVE_CRYOMANCER = register(Quest.factionQuest(
            "court_fugitive_cryomancer",
            "tenseicraft.quest.court_fugitive_cryomancer.title",
            "tenseicraft.quest.court_fugitive_cryomancer.desc",
            FactionType.COURT_MAGES, AdventurerRank.D, QuestType.KILL_ISB_BOSS,
            1, "cryomancer", 1600, ModItems.TENC.get(), 6, 35, true
    ));

    public static final Quest COURT_FUGITIVE_ARCHEVOKER = register(Quest.factionQuest(
            "court_fugitive_archevoker",
            "tenseicraft.quest.court_fugitive_archevoker.title",
            "tenseicraft.quest.court_fugitive_archevoker.desc",
            FactionType.COURT_MAGES, AdventurerRank.D, QuestType.KILL_ISB_BOSS,
            1, "archevoker", 1800, ModItems.TENC.get(), 8, 40, true
    ));

    public static final Quest COURT_FUGITIVE_APOTHECARIST = register(Quest.factionQuest(
            "court_fugitive_apothecarist",
            "tenseicraft.quest.court_fugitive_apothecarist.title",
            "tenseicraft.quest.court_fugitive_apothecarist.desc",
            FactionType.COURT_MAGES, AdventurerRank.D, QuestType.KILL_ISB_BOSS,
            1, "apothecarist", 1600, ModItems.TENC.get(), 6, 35, true
    ));

    public static final Quest COURT_FUGITIVE_NECROMANCER = register(Quest.factionQuest(
            "court_fugitive_necromancer",
            "tenseicraft.quest.court_fugitive_necromancer.title",
            "tenseicraft.quest.court_fugitive_necromancer.desc",
            FactionType.COURT_MAGES, AdventurerRank.D, QuestType.KILL_ISB_BOSS,
            1, "necromancer", 1800, ModItems.TENC.get(), 8, 40, true
    ));

    // Brecha de Ciudad Vega: la completa VegaBreachManager al superar la invasión, no una baja concreta
    public static final Quest COURT_VOID_BREACH = register(Quest.factionQuest(
            "court_void_breach",
            "tenseicraft.quest.court_void_breach.title",
            "tenseicraft.quest.court_void_breach.desc",
            FactionType.COURT_MAGES, AdventurerRank.B, QuestType.KILL_SPECIFIC_MOB,
            1, "vega_invasion", 2500, ModItems.TENC.get(), 24, 60, false
    ));

    public static final Quest COURT_FUGITIVE_CULTIST = register(Quest.factionQuest(
            "court_fugitive_cultist",
            "tenseicraft.quest.court_fugitive_cultist.title",
            "tenseicraft.quest.court_fugitive_cultist.desc",
            FactionType.COURT_MAGES, AdventurerRank.D, QuestType.KILL_ISB_BOSS,
            1, "cultist", 1800, ModItems.TENC.get(), 8, 40, true
    ));

    public static final Quest COURT_FUGITIVE_KEEPER = register(Quest.factionQuest(
            "court_fugitive_keeper",
            "tenseicraft.quest.court_fugitive_keeper.title",
            "tenseicraft.quest.court_fugitive_keeper.desc",
            FactionType.COURT_MAGES, AdventurerRank.D, QuestType.KILL_ISB_BOSS,
            1, "citadel_keeper", 2400, ModItems.TENC.get(), 10, 50, true
    ));

    public static final Quest COURT_FUGITIVE_DEAD_KING = register(Quest.factionQuest(
            "court_fugitive_dead_king",
            "tenseicraft.quest.court_fugitive_dead_king.title",
            "tenseicraft.quest.court_fugitive_dead_king.desc",
            FactionType.COURT_MAGES, AdventurerRank.D, QuestType.KILL_ISB_BOSS,
            1, "dead_king", 4000, ModItems.TENC.get(), 16, 80, true
    ));

    public static final Quest COURT_FUGITIVE_FIRE_BOSS = register(Quest.factionQuest(
            "court_fugitive_fire_boss",
            "tenseicraft.quest.court_fugitive_fire_boss.title",
            "tenseicraft.quest.court_fugitive_fire_boss.desc",
            FactionType.COURT_MAGES, AdventurerRank.D, QuestType.KILL_ISB_BOSS,
            1, "fire_boss", 4200, ModItems.TENC.get(), 16, 85, true
    ));

    // =========================================================================
    // MISIONES DE JERARQUÍA — SEGADORES ESPIRITUALES (ALICE & CAPITANA MIRAI)
    // =========================================================================

    public static final Quest REAPER_SQUAD_VOIDBORNS = register(Quest.factionQuest(
            "reaper_squad_voidborns",
            "tenseicraft.quest.reaper_squad_voidborns.title",
            "tenseicraft.quest.reaper_squad_voidborns.desc",
            FactionType.SPIRITUAL_REAPERS, AdventurerRank.D, QuestType.KILL_SPECIFIC_MOB,
            5, "any_voidborn", 500, ModItems.TENC.get(), 60, 0, false
    ));

    public static final Quest REAPER_MIRAI_AWAKENING = register(Quest.factionQuest(
            "reaper_mirai_awakening",
            "tenseicraft.quest.reaper_mirai_awakening.title",
            "tenseicraft.quest.reaper_mirai_awakening.desc",
            FactionType.SPIRITUAL_REAPERS, AdventurerRank.D, QuestType.KILL_SPECIFIC_MOB,
            1, "awaken_sword_or_primordial", 1200, ModItems.TENC.get(), 180, 0, false
    ));

    public static Quest register(Quest quest) {
        QUESTS.put(quest.id(), quest);
        return quest;
    }

    public static Quest getQuest(String id) {
        Quest q = QUESTS.get(id);
        if (q == null && id != null && (AdventurerPath.isPathQuest(id) || AdventurerPath.isHeraldStatusQuest(id))) {
            AdventurerPath.init();
            q = QUESTS.get(id);
        }
        return q;
    }

    public static Collection<Quest> getAllQuests() {
        return Collections.unmodifiableCollection(QUESTS.values());
    }

    public static List<Quest> getMainQuests() {
        List<Quest> result = new ArrayList<>();
        for (Quest q : QUESTS.values()) {
            if (q.isMain()) {
                result.add(q);
            }
        }
        return result;
    }

    public static List<Quest> getQuestsForRank(AdventurerRank rank) {
        List<Quest> result = new ArrayList<>();
        for (Quest q : QUESTS.values()) {
            if (!q.isMain() && !q.isBoardContract()
                    && q.faction() != FactionType.SPIRITUAL_REAPERS
                    && q.faction() != FactionType.COURT_MAGES
                    && q.faction() != FactionType.HERALDS_OF_GODS
                    && !AdventurerPath.isPathQuest(q.id())
                    && rank.getIndex() >= q.requiredRank().getIndex()) {
                result.add(q);
            }
        }
        return result;
    }

    public static List<Quest> getQuestsForFaction(FactionType faction) {
        List<Quest> result = new ArrayList<>();
        for (Quest q : QUESTS.values()) {
            if (!q.isMain() && !q.isBoardContract() && q.faction() == faction
                    && !"alice_spiritual_trial".equals(q.id())
                    && !"alice_cultist_hunt".equals(q.id())
                    && !"reaper_squad_voidborns".equals(q.id())
                    && !"reaper_mirai_awakening".equals(q.id())
                    && !"court_magic_initiation".equals(q.id())
                    && !"court_erika_trial".equals(q.id())
                    && !"court_first_missions".equals(q.id())
                    && !"court_erika_rematch".equals(q.id())
                    && !"court_eclipse_letter".equals(q.id())
                    && !"court_eclipse_invasion".equals(q.id())
                    && !"court_outcast_trial".equals(q.id())
                    && !"court_outcast_grimoire".equals(q.id())
                    && !"court_rogue_mage_hunt".equals(q.id())
                    && !"court_void_breach".equals(q.id())) {
                result.add(q);
            }
        }
        return result;
    }
}
