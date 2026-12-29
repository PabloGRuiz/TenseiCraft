package com.pablo.tenseicraft.guild;

import com.pablo.tenseicraft.data.AdventurerRank;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.RandomSource;

/**
 * Rangos minerales del Gremio (1 Carbón … 7 Netherita), los mismos del jugador. Los aventureros NPC reciben uno al
 * azar dentro de la franja de su rango de poder: un aventurero con mejor rango mineral que sus pares del mismo rango
 * es más fuerte y cobra más por contrato.
 */
public final class GuildMineralTier {

    public static final int MIN = 1;
    public static final int MAX = 7;

    private static final int[] COLORS = {
            0x8A8A8A, // 0 (sin rango)
            0x5A5A5A, // 1 Carbón
            0xC8733A, // 2 Cobre
            0xD8D8D8, // 3 Hierro
            0xF5C542, // 4 Oro
            0x3ED07A, // 5 Esmeralda
            0x5FE3E8, // 6 Diamante
            0x8E6A7A  // 7 Netherita
    };

    /** Mejora sobre los pares del mismo rango de poder, por cada escalón mineral por encima del mínimo. */
    public static final double STAT_BONUS_PER_STEP = 0.10D;
    /** Recargo del contrato por cada escalón mineral por encima del mínimo. */
    public static final double PRICE_BONUS_PER_STEP = 0.35D;

    private GuildMineralTier() {
    }

    /** El rango mineral más bajo posible para un rango de poder (F/E Carbón … A Esmeralda). */
    public static int lowest(AdventurerRank rank) {
        return Math.max(MIN, rank.getIndex());
    }

    public static int highest(AdventurerRank rank) {
        return Math.min(MAX, rank.getIndex() + 2);
    }

    public static boolean fits(int tier, AdventurerRank rank) {
        return tier >= lowest(rank) && tier <= highest(rank);
    }

    /** Cuántos escalones está por encima del mínimo de su rango de poder (0, 1 o 2). */
    public static int stepsAbovePeers(int tier, AdventurerRank rank) {
        return Math.max(0, Math.min(tier, highest(rank)) - lowest(rank));
    }

    /**
     * Sorteo dentro de la franja: lo más común es el escalón del medio; el de arriba es raro.
     * F: Carbón 75% / Cobre 25%. A: Esmeralda 30% / Diamante 55% / Netherita 15%.
     */
    public static int roll(AdventurerRank rank, RandomSource random) {
        int low = lowest(rank);
        int high = highest(rank);
        int r = random.nextInt(100);
        if (high - low == 1) return r < 75 ? low : high;
        if (rank == AdventurerRank.A) return r < 30 ? low : r < 85 ? low + 1 : high;
        return r < 30 ? low : r < 80 ? low + 1 : high;
    }

    public static int color(int tier) {
        return COLORS[Math.max(0, Math.min(MAX, tier))];
    }

    /** "Aventurero Oro", con el color del mineral. */
    public static MutableComponent title(int tier) {
        int t = Math.max(MIN, Math.min(MAX, tier));
        return Component.translatable("tenseicraft.faction.guild.tier." + t).withColor(color(t));
    }
}
