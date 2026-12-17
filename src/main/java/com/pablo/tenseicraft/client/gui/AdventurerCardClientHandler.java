package com.pablo.tenseicraft.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;

public class AdventurerCardClientHandler {

    public static void openCardFromSnapshot(CompoundTag cardTag) {
        Minecraft.getInstance().setScreen(new AdventurerCardScreen(cardTag, null));
    }
}

