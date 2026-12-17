package com.pablo.tenseicraft.items;

import com.pablo.tenseicraft.init.ModBlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;

import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Ítem colocable en muros para el Cartel de Se Busca único de cada jugador.
 */
public class WantedPosterItem extends BlockItem {

    public static final String TAG_TARGET_NAME = "TargetName";
    public static final String TAG_TARGET_UUID = "TargetUUID";
    public static final String TAG_BOUNTY = "Bounty";

    public WantedPosterItem(Block block) {
        super(block, new Item.Properties()
                .stacksTo(16)
                .rarity(Rarity.RARE));
    }

    public static ItemStack createForPlayer(UUID uuid, String playerName, long bounty) {
        ItemStack stack = new ItemStack(ModBlocks.WANTED_POSTER.get());
        CompoundTag tag = new CompoundTag();
        if (uuid != null) {
            tag.putString(TAG_TARGET_UUID, uuid.toString());
        }
        tag.putString(TAG_TARGET_NAME, playerName != null && !playerName.isBlank() ? playerName : "Unknown");
        tag.putLong(TAG_BOUNTY, Math.max(0L, bounty));
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    public static String getTargetName(ItemStack stack) {
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData == null) return "";
        CompoundTag tag = customData.copyTag();
        return tag.contains(TAG_TARGET_NAME) ? tag.getString(TAG_TARGET_NAME) : "";
    }

    public static String getTargetUuid(ItemStack stack) {
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData == null) return "";
        CompoundTag tag = customData.copyTag();
        return tag.contains(TAG_TARGET_UUID) ? tag.getString(TAG_TARGET_UUID) : "";
    }

    public static long getBounty(ItemStack stack) {
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData == null) return 0L;
        CompoundTag tag = customData.copyTag();
        return tag.contains(TAG_BOUNTY) ? Math.max(0L, tag.getLong(TAG_BOUNTY)) : 0L;
    }

    public static String formatTencs(long bounty) {
        return NumberFormat.getIntegerInstance(Locale.US).format(Math.max(0L, bounty));
    }

    @Override
    public Component getName(ItemStack stack) {
        String target = getTargetName(stack);
        if (!target.isEmpty()) {
            return Component.translatable("item.tenseicraft.wanted_poster.named", target);
        }
        return super.getName(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltipComponents, TooltipFlag tooltipFlag) {
        String target = getTargetName(stack);
        long bounty = getBounty(stack);
        if (!target.isEmpty()) {
            tooltipComponents.add(Component.translatable("tenseicraft.wanted_poster.tooltip.target", target).withStyle(ChatFormatting.YELLOW));
            tooltipComponents.add(Component.translatable("tenseicraft.wanted_poster.tooltip.only_dead").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
            tooltipComponents.add(Component.translatable("tenseicraft.wanted_poster.tooltip.bounty",
                    formatTencs(bounty),
                    formatTencs(bounty / RoyalTencItem.TENC_VALUE)).withStyle(ChatFormatting.GOLD));
        } else {
            tooltipComponents.add(Component.translatable("tenseicraft.wanted_poster.tooltip.blank").withStyle(ChatFormatting.GRAY));
        }
        tooltipComponents.add(Component.translatable("tenseicraft.wanted_poster.tooltip.place_hint").withStyle(ChatFormatting.DARK_GRAY));
        super.appendHoverText(stack, context, tooltipComponents, tooltipFlag);
    }
}
