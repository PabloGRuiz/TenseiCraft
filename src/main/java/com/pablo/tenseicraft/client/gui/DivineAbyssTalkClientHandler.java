package com.pablo.tenseicraft.client.gui;

import net.minecraft.client.Minecraft;

/** Helper solo-cliente para abrir DivineLoreDialogueScreen sin cargar clases cliente en servidor dedicado. */
public final class DivineAbyssTalkClientHandler {
    private DivineAbyssTalkClientHandler() {}

    public static void open(String godId) {
        Minecraft.getInstance().setScreen(new DivineLoreDialogueScreen(godId));
    }
}
