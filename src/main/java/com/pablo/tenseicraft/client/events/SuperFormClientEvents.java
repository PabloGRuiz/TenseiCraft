package com.pablo.tenseicraft.client.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.ModKeyMappings;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.network.ToggleSuperFormPayload;
import com.pablo.tenseicraft.superform.SuperForm;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.network.PacketDistributor;

/** Tecla y barra de energía de la Forma Super. */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID, value = Dist.CLIENT)
public final class SuperFormClientEvents {

    private static final int BAR_W = 92;
    private static final int BAR_H = 6;

    private SuperFormClientEvents() {}

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) return;
        while (ModKeyMappings.SUPER_FORM_KEY.get().consumeClick()) {
            if (mc.player.getData(ModAttachments.PLAYER_RPG_DATA).isSuperFormUnlocked()) {
                PacketDistributor.sendToServer(new ToggleSuperFormPayload());
            }
        }
    }

    @SubscribeEvent
    public static void onRenderGuiLayer(RenderGuiLayerEvent.Post event) {
        if (!event.getName().equals(VanillaGuiLayers.CHAT)) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;
        PlayerRpgData data = mc.player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (!data.isSuperFormUnlocked()) return;

        GuiGraphics g = event.getGuiGraphics();
        boolean furyBar = data.isDenseSoul() && data.isPrimordialFuryTrained();
        boolean active = data.isSuperFormActive();
        float energy = data.getSuperEnergy();
        boolean ready = !active && energy >= SuperForm.MIN_ENERGY_TO_ACTIVATE;
        int x = g.guiWidth() - BAR_W - 10;
        int y = g.guiHeight() - (furyBar ? 42 : 16);

        g.fill(x - 4, y - 13, x + BAR_W + 4, y + BAR_H + 4, 0xA80D101B);
        g.renderOutline(x - 4, y - 13, BAR_W + 8, BAR_H + 17, active ? 0xFFFFF2AA : (ready ? 0xFFFFD24A : 0xFF6B728E));
        g.drawString(mc.font, Component.translatable(active ? "tenseicraft.hud.super.active" : "tenseicraft.hud.super"),
                x, y - 10, active ? 0xFFFFF2AA : 0xFFFFFFFF, true);
        String pct = Math.round(energy) + "%";
        g.drawString(mc.font, pct, x + BAR_W - mc.font.width(pct), y - 10, 0xFFFFFFFF, true);
        g.fill(x, y, x + BAR_W, y + BAR_H, 0xFF1A1F30);
        int fill = Math.round(energy / SuperForm.MAX_ENERGY * BAR_W);
        if (fill > 0) g.fillGradient(x, y, x + fill, y + BAR_H, 0xFFFFF2AA, ready || active ? 0xFFFFB300 : 0xFF9A7B3A);
        // Marca del mínimo para transformarse
        int min = Math.round(SuperForm.MIN_ENERGY_TO_ACTIVATE / SuperForm.MAX_ENERGY * BAR_W);
        g.fill(x + min, y, x + min + 1, y + BAR_H, 0xFFFFFFFF);
        g.renderOutline(x, y, BAR_W, BAR_H, 0xFF3B425C);
    }
}
