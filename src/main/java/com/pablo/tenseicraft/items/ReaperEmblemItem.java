package com.pablo.tenseicraft.items;

import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.events.BetweenWorldsDimensionEvents;
import com.pablo.tenseicraft.world.dimension.ModDimensions;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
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
 * Emblema de los Segadores Espirituales (inspirado en el emblema de Shinigami Sustituto).
 * Permite solicitar una audiencia instantánea con la Capitana Mirai en el espacio liminal "Between Worlds",
 * y también regresar al mundo normal tras terminar la audiencia.
 */
public class ReaperEmblemItem extends Item {

    public ReaperEmblemItem(Properties properties) {
        super(properties.stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }

        if (!level.isClientSide() && player instanceof ServerPlayer sp) {
            if (ModDimensions.isBetweenWorlds(sp.level())) {
                if (BetweenWorldsDimensionEvents.hasActiveTrialBoss(sp.serverLevel())) {
                    sp.displayClientMessage(Component.translatable("tenseicraft.item.reaper_emblem.in_combat")
                            .withStyle(ChatFormatting.RED), true);
                    return InteractionResultHolder.fail(stack);
                }
                BetweenWorldsDimensionEvents.returnFromBetweenWorlds(sp);
                sp.getCooldowns().addCooldown(this, 40);
                return InteractionResultHolder.success(stack);
            }

            PlayerRpgData rpg = sp.getData(ModAttachments.PLAYER_RPG_DATA);
            if (rpg == null || !rpg.hasReceivedSpiritualSword()) {
                sp.displayClientMessage(Component.translatable("tenseicraft.item.reaper_emblem.not_reaper")
                        .withStyle(ChatFormatting.RED), true);
                sp.playNotifySound(SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.9F, 0.9F);
                return InteractionResultHolder.fail(stack);
            }

            if (BetweenWorldsDimensionEvents.openMiraiAudience(sp)) {
                sp.getCooldowns().addCooldown(this, 40);
            }
        }

        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tenseicraft.item.reaper_emblem.lore1").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
        tooltip.add(Component.translatable("tenseicraft.item.reaper_emblem.lore2").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tenseicraft.item.reaper_emblem.use_hint").withStyle(ChatFormatting.AQUA));
    }
}
