package com.pablo.tenseicraft.items;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Rarity;

import java.util.List;

/**
 * Manto Noble de los Caballeros Mágicos: lo reciben los magos de Linaje Noble (densidad de alma Alta,
 * o Irregular con 10+ de Espíritu), reconocidos al nivel de la nobleza. Indestructible, colores claros
 * (textura de capa {@code noble_magic_knight}) y mayor caudal de maná y poder que el Manto estándar.
 * Mientras se lleva puesto, el portador emite la pasiva "Presión de Maná Noble" (ver CourtPathEvents).
 */
public class NobleMagicKnightMantleItem extends MagicKnightMantleItem {

    public static final MantleScaling NOBLE = new MantleScaling(300.0D, 70.0D, 0.10D, 0.13D, 0.60D);

    public NobleMagicKnightMantleItem() {
        super(ModArmorMaterials.NOBLE_MAGIC_KNIGHT, Rarity.EPIC, NOBLE);
    }

    @Override
    protected void appendFlavorLines(List<Component> tooltip) {
        tooltip.add(Component.translatable("item.tenseicraft.noble_magic_knight_mantle.desc1"));
        tooltip.add(Component.translatable("item.tenseicraft.noble_magic_knight_mantle.desc2"));
        tooltip.add(Component.translatable("item.tenseicraft.noble_magic_knight_mantle.pressure")
                .withStyle(ChatFormatting.YELLOW));
    }
}
