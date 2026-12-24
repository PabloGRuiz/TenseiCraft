package com.pablo.tenseicraft.client.gui;

import com.pablo.tenseicraft.TenseiCraftMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * Frases de la Voz del Mundo. Se dibujan sobre el HUD y también encima de cualquier pantalla abierta
 * (diálogos con NPC, inventario...), para que nunca queden tapadas. Si llegan varias, esperan su turno.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID, value = Dist.CLIENT)
public final class WorldVoiceHud {

    private static final long FADE_MS = 400;
    private static final long SHOW_MS = 4200;

    private static final Deque<Component> QUEUE = new ArrayDeque<>();
    private static Component current;
    private static long shownAt;

    private WorldVoiceHud() {}

    public static void show(Component text) {
        synchronized (QUEUE) {
            QUEUE.add(text);
        }
    }

    private static void advance(long now) {
        if (current != null && now - shownAt < SHOW_MS + FADE_MS) return;
        synchronized (QUEUE) {
            current = QUEUE.poll();
        }
        shownAt = now;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onHud(RenderGuiEvent.Post event) {
        if (Minecraft.getInstance().screen == null) draw(event.getGuiGraphics());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onScreen(ScreenEvent.Render.Post event) {
        if (event.getScreen() instanceof IntroCinematicScreen) return;
        GuiGraphics g = event.getGuiGraphics();
        g.pose().pushPose();
        g.pose().translate(0, 0, 400); // encima de los widgets de la pantalla
        draw(g);
        g.pose().popPose();
    }

    private static void draw(GuiGraphics g) {
        long now = System.currentTimeMillis();
        advance(now);
        if (current == null) return;
        long t = now - shownAt;
        float alpha = t < FADE_MS ? t / (float) FADE_MS
                : t > SHOW_MS ? 1F - (t - SHOW_MS) / (float) FADE_MS : 1F;
        alpha = Mth.clamp(alpha, 0F, 1F);
        int a = (int) (alpha * 255);
        if (a < 8) return;

        Font font = Minecraft.getInstance().font;
        int w = g.guiWidth();
        float scale = 1.25F;
        List<FormattedCharSequence> lines = font.split(current, (int) (w * 0.7F / scale));
        int lineH = 11;
        int boxW = 0;
        for (FormattedCharSequence l : lines) boxW = Math.max(boxW, font.width(l));
        int y0 = (int) (g.guiHeight() * 0.22F);

        g.pose().pushPose();
        g.pose().scale(scale, scale, 1F);
        float cx = w / 2F / scale;
        float y = y0 / scale;
        int pad = 5;
        int bg = ((int) (alpha * 0.55F * 255) << 24) | 0x050A14;
        g.fill((int) (cx - boxW / 2F - pad), (int) (y - pad), (int) (cx + boxW / 2F + pad),
                (int) (y + lines.size() * lineH + pad - 2), bg);
        for (FormattedCharSequence l : lines) {
            g.drawString(font, l, (int) (cx - font.width(l) / 2F), (int) y, (a << 24) | 0xFFFFFF, true);
            y += lineH;
        }
        g.pose().popPose();
    }
}
