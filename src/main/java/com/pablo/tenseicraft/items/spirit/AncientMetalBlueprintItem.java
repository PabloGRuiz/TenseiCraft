package com.pablo.tenseicraft.items.spirit;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * Plano de Metal Antiguo encontrado en cofres de Mazmorras.
 * Entrégalo junto con Lingotes de Metal Antiguo a Megu la Herrera para forjar el set de Metal Antiguo.
 */
public class AncientMetalBlueprintItem extends Item {

    public AncientMetalBlueprintItem(Properties properties) {
        super(properties.rarity(Rarity.RARE).stacksTo(16));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.tenseicraft.ancient_metal_blueprint.desc").withStyle(ChatFormatting.GOLD));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
