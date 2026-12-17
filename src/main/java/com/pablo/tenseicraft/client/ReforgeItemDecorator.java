package com.pablo.tenseicraft.client;

import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.reforge.ReforgeManager;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.IItemDecorator;

/**
 * Efecto visual distintivo dibujado sobre ítems reforjados (distinto al brillo de encantamiento vanilla).
 * Muestra un destello metálico animado diagonal con color según el rango de amenaza + un emblema brillante
 * en la esquina superior derecha para identificar equipo reforjado sin pasar el cursor encima.
 */
public class ReforgeItemDecorator implements IItemDecorator {

    public static final ReforgeItemDecorator INSTANCE = new ReforgeItemDecorator();

    @Override
    public boolean render(GuiGraphics guiGraphics, Font font, ItemStack stack, int xOffset, int yOffset) {
        ThreatLevel rank = ReforgeManager.getReforgeRank(stack);
        if (rank == null) {
            return false;
        }

        int baseRgb = getRankRgb(rank);
        long ms = Util.getMillis();

        // Onda diagonal de brillo forjado que recorre el ítem suavemente cada 2.4s
        float cycle = ((ms + (xOffset * 37L) + (yOffset * 53L)) % 2400L) / 2400.0f;
        int sweepPos = Math.round(cycle * 34.0f) - 4; // -4..30

        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(0.0F, 0.0F, 210.0F);

        // 1. Destello diagonal sutil sobre el ícono del objeto (banda de 2px)
        int sheenColor = (0x50 << 24) | baseRgb;
        int coreColor = (0x88 << 24) | 0xFFFFFF;
        for (int py = 0; py < 16; py++) {
            int px = sweepPos - py;
            if (px >= 1 && px < 15) {
                guiGraphics.fill(xOffset + px, yOffset + py, xOffset + px + 1, yOffset + py + 1, coreColor);
            }
            if (px - 1 >= 1 && px - 1 < 15) {
                guiGraphics.fill(xOffset + px - 1, yOffset + py, xOffset + px, yOffset + py + 1, sheenColor);
            }
        }

        // 2. Estrella / marca de forja pulsante en la esquina superior derecha (visible siempre)
        float pulse = 0.65f + 0.35f * (float) Math.sin((ms % 1400L) / 1400.0 * Math.PI * 2.0);
        int starAlpha = Math.max(110, Math.min(255, Math.round(pulse * 255.0f)));
        int starOuter = (starAlpha << 24) | baseRgb;
        int starCenter = (0xFF << 24) | 0xFFFDF0;

        int cx = xOffset + 13;
        int cy = yOffset + 2;
        // Cruz de destello 3x3
        guiGraphics.fill(cx - 1, cy, cx + 2, cy + 1, starOuter);
        guiGraphics.fill(cx, cy - 1, cx + 1, cy + 2, starOuter);
        guiGraphics.fill(cx, cy, cx + 1, cy + 1, starCenter);

        // 3. Línea fina de borde superior en el color del rango para lectura instantánea
        int edgeColor = (0xA0 << 24) | baseRgb;
        guiGraphics.fill(xOffset + 1, yOffset, xOffset + 6, yOffset + 1, edgeColor);

        guiGraphics.pose().popPose();
        return true;
    }

    private static int getRankRgb(ThreatLevel rank) {
        return switch (rank) {
            case F, E -> 0xD8E2F0;        // Plata templada
            case D -> 0x55FF99;           // Verde esmeralda
            case C -> 0x44DDFF;           // Cian acerado
            case B -> 0x5588FF;           // Zafiro
            case A -> 0xFFCC33;           // Oro forjado
            case HAZARD -> 0xFF8822;      // Ámbar ardiente
            case CALAMITY -> 0xCC55FF;    // Amatista
            case DISASTER -> 0xFF4477;    // Rubí
            case GRAND_DISASTER -> 0xFF2244; // Carmesí vivo
            case CATASTROPHE -> 0xFFE655; // Oro cataclísmico radiante
            case GENESIS -> 0xFFFFFF;
        };
    }
}
