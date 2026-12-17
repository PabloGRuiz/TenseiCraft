package com.pablo.tenseicraft.compat.patchouli;

import com.pablo.tenseicraft.TenseiCraftMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import vazkii.patchouli.api.PatchouliAPI;

public class PatchouliCompat {

    public static final ResourceLocation BOOK_ID = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "tenseicraft_guide");

    public static boolean isLoaded() {
        return ModList.get().isLoaded("patchouli");
    }

    public static ItemStack getGuideBookStack() {
        if (!isLoaded()) {
            return ItemStack.EMPTY;
        }
        try {
            return PatchouliAPI.get().getBookStack(BOOK_ID);
        } catch (Throwable t) {
            return ItemStack.EMPTY;
        }
    }
}

