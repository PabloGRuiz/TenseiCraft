package com.pablo.tenseicraft.items;

import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.world.dimension.AbyssPortalBlock;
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
 * Fragmento de Brecha: trozo de una gran invasión del vacío (nivel 7 o más). Enciende un Portal del Abismo
 * una sola vez. Lo obtienen los aventureros que no pertenecen a los Segadores ni a los Magos de la Corte.
 */
public class RiftShardItem extends Item {

    public static final int MIN_INVASION_LEVEL = 7;
    private static final int IGNITION_RADIUS = 5;

    public RiftShardItem() {
        super(new Properties().stacksTo(16).rarity(Rarity.RARE).fireResistant());
    }

    /** Entrega el fragmento si la invasión era lo bastante fuerte y el jugador no tiene facción mágica. */
    public static void awardForInvasion(ServerPlayer player, PlayerRpgData data, int invasionLevel) {
        if (invasionLevel < MIN_INVASION_LEVEL || data == null
                || data.hasReceivedSpiritualSword() || data.hasCourtGrimoire()) return;
        give(player);
    }

    public static void give(ServerPlayer player) {
        ItemStack shard = new ItemStack(ModItems.RIFT_SHARD.get());
        if (!player.getInventory().add(shard)) {
            player.drop(shard, false);
        }
        player.sendSystemMessage(Component.translatable("item.tenseicraft.rift_shard.received")
                .withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }
        player.getCooldowns().addCooldown(this, 20);
        if (!AbyssPortalBlock.igniteNear(serverPlayer, IGNITION_RADIUS)) {
            player.displayClientMessage(Component.translatable("item.tenseicraft.rift_shard.no_frame")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(stack);
        }
        level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 1.2F, 0.6F);
        stack.consume(1, player);
        return InteractionResultHolder.success(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.tenseicraft.rift_shard.desc1").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.tenseicraft.rift_shard.desc2").withStyle(ChatFormatting.DARK_PURPLE));
        super.appendHoverText(stack, context, tooltip, flag);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }
}
