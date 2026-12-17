package com.pablo.tenseicraft.items;

import com.pablo.tenseicraft.reforge.ReforgeManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurioItem;

import java.util.List;

public class ExperienceAmuletItem extends Item implements ICurioItem {

    // XP Requirements: Tier 0 -> Tier 1 (160 XP / Lvl 10), Tier 1 -> Tier 2 (550 XP / Lvl 20), Tier 2 -> Tier 3 (2920 XP / Lvl 40)
    public static final int XP_REQ_TIER_1 = 160;
    public static final int XP_REQ_TIER_2 = 550;
    public static final int XP_REQ_TIER_3 = 2920;

    public ExperienceAmuletItem(Properties properties) {
        super(properties);
    }

    @SuppressWarnings("deprecation")
    public static int getTier(ItemStack stack) {
        int storedTier = 1;
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData != null && customData.getUnsafe().contains("AmuletTier")) {
            storedTier = Math.max(1, customData.getUnsafe().getInt("AmuletTier"));
        }
        int reforgeTier = ReforgeManager.getAccessoryTierFromReforge(stack);
        return Math.min(3, Math.max(storedTier, reforgeTier));
    }

    public static void setTier(ItemStack stack, int tier) {
        CustomData customData = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        CompoundTag tag = customData.copyTag();
        tag.putInt("AmuletTier", Math.min(3, Math.max(0, tier)));
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    @SuppressWarnings("deprecation")
    public static int getStoredXp(ItemStack stack) {
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData != null) {
            return customData.getUnsafe().getInt("StoredXp");
        }
        return 0;
    }

    public static void setStoredXp(ItemStack stack, int xp) {
        CustomData customData = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        CompoundTag tag = customData.copyTag();
        tag.putInt("StoredXp", Math.max(0, xp));
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    public static void addStoredXp(ItemStack stack, int amount) {
        setStoredXp(stack, getStoredXp(stack) + amount);
    }

    @SuppressWarnings("deprecation")
    public static boolean isReadyToEvolve(ItemStack stack) {
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData != null) {
            return customData.getUnsafe().getBoolean("ReadyToEvolve");
        }
        return false;
    }

    public static void setReadyToEvolve(ItemStack stack, boolean ready) {
        CustomData customData = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        CompoundTag tag = customData.copyTag();
        tag.putBoolean("ReadyToEvolve", ready);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    public static int getRequiredXpForCurrentTier(int tier) {
        return switch (tier) {
            case 0 -> XP_REQ_TIER_1;
            case 1 -> XP_REQ_TIER_2;
            case 2 -> XP_REQ_TIER_3;
            default -> Integer.MAX_VALUE;
        };
    }

    public static float getXpMultiplier(int tier) {
        return switch (tier) {
            case 1 -> 1.5f;
            case 2 -> 2.0f;
            case 3 -> 3.0f;
            default -> 1.0f;
        };
    }

    public static int getSpiritBonus(ItemStack stack) {
        int tier = getTier(stack);
        return switch (tier) {
            case 1 -> 1;
            case 2 -> 2;
            case 3 -> 5;
            default -> 0;
        };
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return getTier(stack) >= 1 || isReadyToEvolve(stack);
    }

    @Override
    public Component getName(ItemStack stack) {
        int tier = getTier(stack);
        MutableComponent baseName = Component.translatable("item.tenseicraft.experience_amulet");

        return switch (tier) {
            case 1 -> Component.translatable("tenseicraft.tier.common").append(" ").append(baseName).withStyle(ChatFormatting.GREEN);
            case 2 -> Component.translatable("tenseicraft.tier.rare").append(" ").append(baseName).withStyle(ChatFormatting.BLUE);
            case 3 -> Component.translatable("tenseicraft.tier.legendary").append(" ").append(baseName).withStyle(ChatFormatting.GOLD);
            default -> baseName.withStyle(ChatFormatting.GRAY);
        };
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltipComponents, TooltipFlag tooltipFlag) {
        int tier = getTier(stack);
        int stored = getStoredXp(stack);
        int req = getRequiredXpForCurrentTier(tier);
        float multiplier = getXpMultiplier(tier);
        int spiritBonus = getSpiritBonus(stack);

        tooltipComponents.add(Component.translatable("item.tenseicraft.experience_amulet.desc").withStyle(ChatFormatting.GRAY));

        if (tier == 0) {
            tooltipComponents.add(Component.translatable("tenseicraft.amulet.inactive").withStyle(ChatFormatting.DARK_GRAY));
        } else {
            tooltipComponents.add(Component.translatable("tenseicraft.amulet.multiplier", String.format("%.1f", multiplier)).withStyle(ChatFormatting.YELLOW));
            if (spiritBonus > 0) {
                tooltipComponents.add(Component.translatable("tenseicraft.experience_amulet.spirit_boost", spiritBonus).withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
            }
        }

        if (tier < 3) {
            tooltipComponents.add(Component.translatable("tenseicraft.accessory.reforge_upgrade_hint").withStyle(ChatFormatting.AQUA));
        } else {
            tooltipComponents.add(Component.translatable("tenseicraft.amulet.max_tier").withStyle(ChatFormatting.LIGHT_PURPLE));
        }

        tooltipComponents.add(Component.translatable("item.tenseicraft.curio.slot_necklace").withStyle(ChatFormatting.DARK_GRAY));
        super.appendHoverText(stack, context, tooltipComponents, tooltipFlag);
    }

    @Override
    public boolean canEquipFromUse(SlotContext slotContext, ItemStack stack) {
        return true;
    }
}
