package com.pablo.tenseicraft.reforge;

import com.pablo.tenseicraft.data.ThreatLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Nivel de objeto (iLvl), como en los MMO. Cada pieza reforjada vale el iLvl máximo de su rango de reforja:
 * de F a A suben de 15 en 15 (F = 15 … A = 90) y, como los rangos posteriores a A son monstruosamente más fuertes,
 * desde ahí cada rango suma 50 (Hazard 140, Calamity 190 … Genesis 390).
 * <p>
 * El iLvl de un jugador es el promedio de sus 4 piezas de armadura y de todas sus ranuras de accesorio (Curios,
 * salvo la del grimorio). Una ranura vacía o una pieza sin reforjar cuenta como 0. Todo lo que mira se sincroniza
 * con los demás clientes, así que se puede calcular en cualquier lado.
 */
public final class ItemLevel {

    /** Ranura de Curios del grimorio: no es equipo reforjable. */
    private static final String SPELLBOOK_SLOT = "spellbook";

    private ItemLevel() {
    }

    /** iLvl de un rango de reforja. */
    public static int forRank(ThreatLevel rank) {
        if (rank == null) return 0;
        int ord = rank.ordinal();
        int aOrd = ThreatLevel.A.ordinal();
        if (ord <= aOrd) return (ord + 1) * 15;
        return 90 + (ord - aOrd) * 50;
    }

    /** iLvl de una pieza: 0 si no está reforjada. */
    public static int of(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        return forRank(ReforgeManager.getReforgeRank(stack));
    }

    /** Promedio de armadura y accesorios; las ranuras vacías cuentan como 0. */
    public static int ofPlayer(Player player) {
        if (player == null) return 0;
        int[] sum = {0};
        int[] slots = {0};
        for (ItemStack armor : player.getInventory().armor) {
            sum[0] += of(armor);
            slots[0]++;
        }
        top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).ifPresent(inv ->
                inv.getCurios().forEach((id, handler) -> {
                    if (SPELLBOOK_SLOT.equals(id)) return;
                    var stacks = handler.getStacks();
                    for (int i = 0; i < stacks.getSlots(); i++) {
                        sum[0] += of(stacks.getStackInSlot(i));
                        slots[0]++;
                    }
                }));
        return slots[0] == 0 ? 0 : Math.round(sum[0] / (float) slots[0]);
    }
}
