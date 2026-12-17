package com.pablo.tenseicraft.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;

public class GuildRankingClientHandler {

    public static void open(CompoundTag data) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new GuildRankingScreen(data, mc.screen));
    }
}
