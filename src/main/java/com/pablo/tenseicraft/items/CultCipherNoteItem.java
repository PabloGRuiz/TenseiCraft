package com.pablo.tenseicraft.items;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Nota Cifrada del Culto:
 * Obtenida al derrotar al Líder Cultista de Grimorio en el Castillo del Gate Rojo (Rango B).
 * Escrita en un lenguaje arcano incomprensible; debe entregarse a Jake en Ciudad Vega para iniciar el Acto 3.
 */
public class CultCipherNoteItem extends Item {

    public CultCipherNoteItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide()) {
            level.playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.85F, 0.9F);
            player.displayClientMessage(Component.translatable("tenseicraft.item.cult_cipher_note.read_unreadable"), true);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltipComponents, TooltipFlag tooltipFlag) {
        tooltipComponents.add(Component.translatable("tenseicraft.item.cult_cipher_note.tooltip")
                .withStyle(ChatFormatting.GRAY));
    }
}
