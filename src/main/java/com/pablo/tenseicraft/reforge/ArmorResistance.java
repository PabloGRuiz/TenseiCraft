package com.pablo.tenseicraft.reforge;

import com.pablo.tenseicraft.data.ThreatLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Reducción de daño de la armadura reforjada. Se suma a la armadura normal y depende del rango de cada pieza:
 * E 1 %, D 2 %, C 3 %, B 4 %, A 6 % y, más allá de A, medio punto por rango hasta el 8 %.
 * Un conjunto completo da entre 4 % y 32 %.
 */
public final class ArmorResistance {

    /** Tope de la reducción total (armadura + habilidades). */
    public static final float MAX_TOTAL = 0.40F;

    private ArmorResistance() {
    }

    /** Fracción de daño que quita una pieza de este rango (0.04 = 4 %). */
    public static float forRank(ThreatLevel rank) {
        if (rank == null) return 0.0F;
        return switch (rank) {
            case F -> 0.0F;
            case E -> 0.01F;
            case D -> 0.02F;
            case C -> 0.03F;
            case B -> 0.04F;
            case A -> 0.06F;
            default -> Math.min(0.08F, 0.06F + (rank.ordinal() - ThreatLevel.A.ordinal()) * 0.005F);
        };
    }

    /** Suma de las cuatro piezas de armadura puestas. */
    public static float ofArmor(Player player) {
        float sum = 0.0F;
        for (ItemStack armor : player.getInventory().armor) {
            sum += forRank(ReforgeManager.getReforgeRank(armor));
        }
        return sum;
    }

    /** Reducción total aplicada al jugador, ya con el tope. */
    public static float total(Player player) {
        return Math.min(MAX_TOTAL, ofArmor(player) + com.pablo.tenseicraft.skills.PassiveSkillEffects.damageReduction(
                player.getData(com.pablo.tenseicraft.data.ModAttachments.PLAYER_RPG_DATA)));
    }
}
