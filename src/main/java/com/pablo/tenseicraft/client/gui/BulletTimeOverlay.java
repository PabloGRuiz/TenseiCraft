package com.pablo.tenseicraft.client.gui;

import com.pablo.tenseicraft.TenseiCraftMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * Tiempo Bala visto por quien lo activa: imagen apagada y azulada, viñeta, un leve zoom y un golpe de sonido
 * grave. No cambia la velocidad del juego (los demás jugadores no notan nada salvo a los enemigos frenados).
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID, value = Dist.CLIENT)
public final class BulletTimeOverlay {

    private static long startMs;
    private static long durationMs;

    private BulletTimeOverlay() {}

    public static void start(int ticks) {
        startMs = System.currentTimeMillis();
        durationMs = ticks * 50L;
        Minecraft mc = Minecraft.getInstance();
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BEACON_DEACTIVATE, 0.5F, 0.9F));
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.WARDEN_HEARTBEAT, 0.6F, 1.0F));
    }

    /** 0 → 1 → 0 a lo largo del efecto (entrada y salida rápidas). */
    private static float strength() {
        long t = System.currentTimeMillis() - startMs;
        if (durationMs <= 0 || t < 0 || t > durationMs) return 0F;
        float in = Mth.clamp(t / 150F, 0F, 1F);
        float out = Mth.clamp((durationMs - t) / 300F, 0F, 1F);
        return Math.min(in, out);
    }

    @SubscribeEvent
    public static void onHud(RenderGuiEvent.Pre event) {
        float s = strength();
        if (s <= 0F) return;
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        // Velo gris azulado (sensación de imagen desaturada)
        g.fill(0, 0, w, h, ((int) (s * 70) << 24) | 0x1A2A3A);
        // Viñeta: bandas cada vez más oscuras hacia los bordes
        int steps = 10;
        for (int i = 0; i < steps; i++) {
            int a = (int) (s * 18 * (steps - i) / steps);
            int bx = (int) (w * 0.012F * i), by = (int) (h * 0.012F * i);
            int col = (a << 24) | 0x02060C;
            int band = Math.max(1, (int) (Math.min(w, h) * 0.012F));
            g.fill(bx, by, w - bx, by + band, col);
            g.fill(bx, h - by - band, w - bx, h - by, col);
            g.fill(bx, by + band, bx + band, h - by - band, col);
            g.fill(w - bx - band, by + band, w - bx, h - by - band, col);
        }
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov event) {
        float s = strength();
        if (s > 0F) event.setFOV(event.getFOV() * (1.0 - 0.08 * s));
    }
}
