package com.pablo.tenseicraft.client.gui;

import com.pablo.tenseicraft.network.OpenBaseComputerPayload;
import net.minecraft.client.Minecraft;

/**
 * Helper solo-cliente para abrir o actualizar BaseComputerScreen sin cargar clases de cliente en servidor dedicado.
 */
public final class BaseComputerClientHandler {
    private BaseComputerClientHandler() {}

    public static void openOrUpdate(OpenBaseComputerPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof BaseComputerScreen existing) {
            existing.updateData(payload);
        } else {
            mc.setScreen(new BaseComputerScreen(payload));
        }
    }
}
