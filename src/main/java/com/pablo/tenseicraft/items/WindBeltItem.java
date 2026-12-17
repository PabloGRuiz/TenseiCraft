package com.pablo.tenseicraft.items;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurioItem;

import java.util.List;

/**
 * Cinturón de los Vientos: dropeado por Kaelen (Maestra del Viento) en su segunda versión potenciada.
 * Reduce el enfriamiento del Dash en un 20% mientras está equipado en la ranura de cinturón (Curios).
 */
public class WindBeltItem extends Item implements ICurioItem {

    public static final double DASH_COOLDOWN_MULTIPLIER = 0.80D; // -20% cooldown

    public WindBeltItem(Properties properties) {
        super(properties.stacksTo(1).rarity(Rarity.RARE));
    }

    public static boolean isEquipped(Player player) {
        if (player == null) return false;
        return CuriosApi.getCuriosInventory(player)
                .map(inv -> !inv.findCurios(stack -> stack.getItem() instanceof WindBeltItem).isEmpty())
                .orElse(false);
    }

    @Override
    public boolean canEquipFromUse(SlotContext slotContext, ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.tenseicraft.wind_belt.desc1").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("item.tenseicraft.wind_belt.desc2").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.translatable("item.tenseicraft.curio.slot_belt").withStyle(ChatFormatting.DARK_GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
