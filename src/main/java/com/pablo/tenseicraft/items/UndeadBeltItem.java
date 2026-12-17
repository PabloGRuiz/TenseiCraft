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
 * Cinturón del No Muerto: dropeado por el jefe Aventurero No Muerto.
 * Mientras está equipado, comer Carne Podrida elimina Hambre y otorga Regeneración II + Absorción I
 * (efectos equivalentes a una Manzana Dorada).
 */
public class UndeadBeltItem extends Item implements ICurioItem {

    public UndeadBeltItem(Properties properties) {
        super(properties.stacksTo(1).rarity(Rarity.RARE));
    }

    public static boolean isEquipped(Player player) {
        if (player == null) return false;
        return CuriosApi.getCuriosInventory(player)
                .map(inv -> !inv.findCurios(stack -> stack.getItem() instanceof UndeadBeltItem).isEmpty())
                .orElse(false);
    }

    @Override
    public boolean canEquipFromUse(SlotContext slotContext, ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.tenseicraft.undead_belt.desc1").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("item.tenseicraft.undead_belt.desc2").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.translatable("item.tenseicraft.curio.slot_belt").withStyle(ChatFormatting.DARK_GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
