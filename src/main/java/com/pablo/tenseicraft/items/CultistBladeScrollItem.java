package com.pablo.tenseicraft.items;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Pergamino de la Hoja del Cultista: dropeado por el jefe Cultista.
 * Al usarlo, transmuta el diseño base de la Espada Espiritual del jugador para que adopte
 * el aspecto de la espada despertada del Cultista (Shadowblade).
 */
public class CultistBladeScrollItem extends Item {

    public CultistBladeScrollItem(Properties properties) {
        super(properties.stacksTo(16).rarity(Rarity.EPIC));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack scroll = player.getItemInHand(hand);
        if (!level.isClientSide() && player instanceof ServerPlayer sp) {
            ItemStack sword = findPlayerSpiritualSword(sp);
            if (sword.isEmpty()) {
                sp.displayClientMessage(Component.translatable("tenseicraft.item.cultist_blade_scroll.no_sword")
                        .withStyle(ChatFormatting.RED), true);
                sp.playNotifySound(SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.9F, 0.9F);
                return InteractionResultHolder.fail(scroll);
            }

            if (SpiritualSwordItem.hasCultistBaseSkin(sword)) {
                sp.displayClientMessage(Component.translatable("tenseicraft.item.cultist_blade_scroll.already_applied")
                        .withStyle(ChatFormatting.YELLOW), true);
                return InteractionResultHolder.fail(scroll);
            }

            SpiritualSwordItem.setCultistBaseSkin(sword, true);
            if (!sp.isCreative()) {
                scroll.shrink(1);
            }
            sp.getInventory().setChanged();

            ServerLevel sl = sp.serverLevel();
            sl.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                    SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1.1F, 0.85F);
            sl.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                    SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.15F);
            sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, sp.getX(), sp.getY() + 1.1, sp.getZ(), 35, 0.5, 0.6, 0.5, 0.08);
            sl.sendParticles(ParticleTypes.WITCH, sp.getX(), sp.getY() + 1.0, sp.getZ(), 30, 0.4, 0.6, 0.4, 0.12);

            sp.sendSystemMessage(Component.translatable("tenseicraft.item.cultist_blade_scroll.applied")
                    .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD));
            return InteractionResultHolder.success(scroll);
        }
        return InteractionResultHolder.sidedSuccess(scroll, level.isClientSide());
    }

    private static ItemStack findPlayerSpiritualSword(Player player) {
        if (player.getMainHandItem().getItem() instanceof SpiritualSwordItem) {
            return player.getMainHandItem();
        }
        if (player.getOffhandItem().getItem() instanceof SpiritualSwordItem) {
            return player.getOffhandItem();
        }
        for (ItemStack it : player.getInventory().items) {
            if (!it.isEmpty() && it.getItem() instanceof SpiritualSwordItem) {
                return it;
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.tenseicraft.cultist_blade_scroll.desc1").withStyle(ChatFormatting.DARK_PURPLE));
        tooltip.add(Component.translatable("item.tenseicraft.cultist_blade_scroll.desc2").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
