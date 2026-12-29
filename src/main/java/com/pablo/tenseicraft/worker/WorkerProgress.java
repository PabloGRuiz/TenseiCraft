package com.pablo.tenseicraft.worker;

import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.reforge.ItemLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TieredItem;

/**
 * Progresión de los trabajadores de la base: nivel 1–90 ganado trabajando, 5 rangos de oficio (uno cada 18 niveles)
 * que se ascienden pagando Tencs y un material, y las estadísticas que salen del nivel, el oficio, el rasgo y
 * la herramienta equipada.
 *
 * <p>Fórmulas (t = (nivel − 1) / 89):</p>
 * <ul>
 *   <li>Eficiencia (velocidad de trabajo): ×(1 + t) · oficio · rasgo · (1 + herramienta).</li>
 *   <li>Productividad (probabilidad de trabajo extra): 50 % · t + oficio + rasgo, máx. 90 %.</li>
 *   <li>Resistencia: 20 + 0,6/nivel de vida y 1 de armadura cada 6 niveles.</li>
 *   <li>Hambre: de 10 a 50 objetos por comida (y de 3 a 9 min trabajando).</li>
 *   <li>Energía: el turno se alarga hasta 9.000 ticks; un Gran Maestro casi no duerme.</li>
 * </ul>
 */
public final class WorkerProgress {

    public static final int MAX_LEVEL = 90;
    public static final int LEVELS_PER_RANK = 18;
    public static final int MAX_RANK = 4;

    /** Horario base (ticks del día): trabajo 1000–11500, sueño 13500–23500. */
    public static final long BASE_WORK_START = 1000L;
    public static final long BASE_WORK_END = 11500L;
    public static final long SLEEP_END = 23500L;
    private static final long MAX_SHIFT_EXTENSION = 9500L;
    private static final long MIN_SLEEP_START = 13500L;
    private static final long MAX_SLEEP_START = 22500L;

    private static final int[] RANK_COLORS = {0xB0B0B0, 0x7FD07F, 0x6FA8FF, 0xC77DFF, 0xFFB740};

    private WorkerProgress() {}

    // ------------------------------------------------------------------ rangos y XP

    /** Nivel máximo alcanzable con el rango actual (18, 36, 54, 72, 90). */
    public static int levelCap(int rank) {
        return Math.min(MAX_LEVEL, LEVELS_PER_RANK * (clampRank(rank) + 1));
    }

    public static int xpToNext(int level) {
        return 8 + 2 * Math.max(1, level);
    }

    public static boolean canPromote(int level, int rank) {
        return rank < MAX_RANK && level >= levelCap(rank);
    }

    public static int clampRank(int rank) {
        return Math.max(0, Math.min(MAX_RANK, rank));
    }

    public static Component rankName(int rank) {
        return Component.translatable("tenseicraft.worker.rank." + clampRank(rank));
    }

    public static int rankColor(int rank) {
        return RANK_COLORS[clampRank(rank)];
    }

    /** Coste en Tencs de ascender desde {@code rank} al siguiente rango. */
    public static long promotionTencs(int rank) {
        return switch (clampRank(rank)) {
            case 0 -> 300L;
            case 1 -> 1500L;
            case 2 -> 6000L;
            default -> 20000L;
        };
    }

    public static Item promotionItem(int rank) {
        return switch (clampRank(rank)) {
            case 0 -> Items.IRON_INGOT;
            case 1 -> Items.DIAMOND;
            case 2 -> ModItems.VOIDSTEEL_INGOT.get();
            default -> Items.NETHERITE_INGOT;
        };
    }

    public static int promotionItemCount(int rank) {
        return switch (clampRank(rank)) {
            case 0 -> 8;
            case 1, 2 -> 4;
            default -> 2;
        };
    }

    // ------------------------------------------------------------------ estadísticas

    private static double t(int level) {
        return (Math.max(1, Math.min(MAX_LEVEL, level)) - 1) / (double) (MAX_LEVEL - 1);
    }

    /** Multiplicador de velocidad de trabajo. {@code matching}: null = sin trabajo asignado (sin bono ni pena). */
    public static double efficiency(int level, WorkerTrait trait, Boolean matching, double toolBonus) {
        double oficio = matching == null ? 1.0D : (matching ? WorkerOficio.MATCH_EFFICIENCY : WorkerOficio.MISMATCH_EFFICIENCY);
        return (1.0D + t(level)) * oficio * trait.efficiency * (1.0D + Math.max(0.0D, toolBonus));
    }

    /** Probabilidad (0–0,9) de hacer un trabajo extra o sacar un objeto más. */
    public static double productivity(int level, WorkerTrait trait, boolean matching) {
        double p = 0.5D * t(level) + trait.productivity + (matching ? WorkerOficio.MATCH_PRODUCTIVITY : 0.0D);
        return Math.max(0.0D, Math.min(0.9D, p));
    }

    public static double maxHealth(int level, WorkerTrait trait) {
        return (20.0D + 0.6D * (Math.max(1, level) - 1)) * trait.health;
    }

    public static double armor(int level, WorkerTrait trait) {
        return (Math.max(1, level) - 1) / 6.0D + trait.armor;
    }

    public static int itemsPerMeal(int level, WorkerTrait trait) {
        return (int) Math.round((10.0D + 0.45D * (Math.max(1, level) - 1)) * trait.meal);
    }

    public static int workTicksPerMeal(int level, WorkerTrait trait) {
        return (int) Math.round(3600.0D * (1.0D + 2.0D * t(level)) * trait.meal);
    }

    /** Ticks que se alarga el turno de trabajo respecto al horario base. */
    public static long shiftExtension(int level, WorkerTrait trait) {
        long ext = Math.round(9000.0D * t(level)) + trait.shiftTicks;
        return Math.max(0L, Math.min(MAX_SHIFT_EXTENSION, ext));
    }

    public static long workStart(int level) {
        return BASE_WORK_START - Math.round(1000.0D * t(level));
    }

    public static long workEnd(int level, WorkerTrait trait) {
        return BASE_WORK_END + shiftExtension(level, trait);
    }

    public static long sleepStart(int level, WorkerTrait trait) {
        return Math.max(MIN_SLEEP_START, Math.min(MAX_SLEEP_START, workEnd(level, trait) + 2000L));
    }

    public static boolean isWorkShift(long dayTime, int level, WorkerTrait trait) {
        long d = Math.floorMod(dayTime, 24000L);
        return d >= workStart(level) && d < workEnd(level, trait);
    }

    public static boolean isSleepTime(long dayTime, int level, WorkerTrait trait) {
        long d = Math.floorMod(dayTime, 24000L);
        return d >= sleepStart(level, trait) && d <= SLEEP_END;
    }

    // ------------------------------------------------------------------ farmeo a distancia (AFB) y desconectado (AFK)

    /** Ritmo de producción respecto al real: lejos de la base pero conectado / desconectado (solo servidores). */
    public static final double AWAY_RATE = 0.50D;
    public static final double OFFLINE_RATE = 0.30D;
    /** Ticks que tarda de media un cultivo en madurar sobre tierra húmeda (~1,4 días del juego). */
    public static final int CROP_CYCLE_TICKS = 30000;
    private static final long AWAY_CAP_MIN = 36000L;   // 30 min
    private static final long AWAY_CAP_MAX = 864000L;  // 12 h

    /** Tiempo máximo de ausencia que se acumula: de 30 min (nivel 1) a 12 h (nivel 90). */
    public static long awayCapTicks(int level) {
        return AWAY_CAP_MIN + Math.round((AWAY_CAP_MAX - AWAY_CAP_MIN) * t(level));
    }

    /** Fracción del día que pasa trabajando. */
    public static double shiftFraction(int level, WorkerTrait trait) {
        return Math.max(0.0D, (workEnd(level, trait) - workStart(level)) / 24000.0D);
    }

    /** Intervalo en ticks entre golpes a la estación (igual que la IA real). */
    public static double stationInterval(double evMultiplier, double efficiency) {
        if (evMultiplier <= 0.0D || efficiency <= 0.0D) return Double.MAX_VALUE;
        return Math.max(5.0D, 40.0D / (evMultiplier * efficiency));
    }

    /** Objetos por minuto de una estación durante el turno (5 golpes por objeto, {@code step} por golpe). */
    public static double stationItemsPerMinute(double evMultiplier, int step, double efficiency, double productivity) {
        double interval = stationInterval(evMultiplier, efficiency);
        if (interval == Double.MAX_VALUE) return 0.0D;
        return 1200.0D / interval * (1.0D + productivity) * Math.max(1, step) / 5.0D;
    }

    public static String formatDuration(long ticks) {
        long minutes = Math.max(0L, ticks) / 1200L;
        long h = minutes / 60L;
        long m = minutes % 60L;
        return h > 0 ? (h + " h " + m + " min") : (m + " min");
    }

    // ------------------------------------------------------------------ herramienta

    /**
     * Bono de eficiencia de la herramienta: por material (madera 5 % … netherita 35 %) más su reforja
     * (0,4 % por punto de iLvl: A = +36 %, Hazard = +56 %, Catástrofe = +136 %). 0 si está vacía o gastada.
     */
    public static double toolBonus(ItemStack tool) {
        if (tool == null || tool.isEmpty() || isToolWorn(tool)) return 0.0D;
        double tierBonus = 0.20D;
        if (tool.getItem() instanceof TieredItem tiered) {
            Tier tier = tiered.getTier();
            if (tier == Tiers.WOOD) tierBonus = 0.05D;
            else if (tier == Tiers.STONE) tierBonus = 0.10D;
            else if (tier == Tiers.IRON) tierBonus = 0.15D;
            else if (tier == Tiers.GOLD) tierBonus = 0.10D;
            else if (tier == Tiers.DIAMOND) tierBonus = 0.25D;
            else if (tier == Tiers.NETHERITE) tierBonus = 0.35D;
            else tierBonus = 0.30D; // materiales del mod (Acero del Vacío, Metal Ancestral…)
        }
        return tierBonus + ItemLevel.of(tool) * 0.004D;
    }

    /** La herramienta nunca se rompe: al quedarle 1 de durabilidad deja de dar bono hasta que la repares. */
    public static boolean isToolWorn(ItemStack tool) {
        return tool != null && !tool.isEmpty() && tool.isDamageableItem() && tool.getDamageValue() >= tool.getMaxDamage() - 1;
    }
}
