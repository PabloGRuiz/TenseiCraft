package com.pablo.tenseicraft.items;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * Refuerzo de Forja Ancestral: seguro de reforja. Si la tirada falla con el seguro activado en la pantalla
 * de reforja, se consume uno y el objeto sobrevive con su rango actual (los cristales y los Tencs se pierden igual).
 * Receta: un Bloque de Acero del Vacío rodeado de 8 lingotes de Netherita.
 */
public class AncientForgeReinforcementItem extends Item {

    public AncientForgeReinforcementItem() {
        super(new Item.Properties().stacksTo(16).rarity(Rarity.EPIC).fireResistant());
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.tenseicraft.ancient_forge_reinforcement.desc1").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("item.tenseicraft.ancient_forge_reinforcement.desc2").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.tenseicraft.ancient_forge_reinforcement.desc3").withStyle(ChatFormatting.DARK_GRAY));
    }
}
