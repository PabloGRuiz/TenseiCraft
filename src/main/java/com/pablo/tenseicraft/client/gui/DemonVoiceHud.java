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
 * Frases del demonio del grimorio antimagia. A diferencia de la Voz del Mundo (azul y serena), se dibujan en negro y
 * carmesí, un poco más abajo, con un leve temblor que delata quién habla. Encima de cualquier pantalla abierta.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID, value = Dist.CLIENT)
public final class DemonVoiceHud {

    private static final long FADE_MS = 350;
    private static final long SHOW_MS = 4300;
    private static final int CRIMSON = 0xC0182A;
    private static final int TEXT = 0xF2C6CC;

    private static final Deque<Component> QUEUE = new ArrayDeque<>();
    private static Component current;
    private static long shownAt;

    private DemonVoiceHud() {}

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
        g.pose().translate(0, 0, 400);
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
        float scale = 1.2F;
        List<FormattedCharSequence> lines = font.split(current, (int) (w * 0.66F / scale));
        int lineH = 11;
        int boxW = 0;
        for (FormattedCharSequence l : lines) boxW = Math.max(boxW, font.width(l));
        Component label = Component.translatable("tenseicraft.demon.hud.label");
        boxW = Math.max(boxW, font.width(label));

        g.pose().pushPose();
        g.pose().scale(scale, scale, 1F);
        float cx = w / 2F / scale;
        float y = g.guiHeight() * 0.34F / scale;
        int pad = 5;
        int x1 = (int) (cx - boxW / 2F - pad), x2 = (int) (cx + boxW / 2F + pad);
        int y1 = (int) (y - pad - 11), y2 = (int) (y + lines.size() * lineH + pad - 2);
        g.fill(x1, y1, x2, y2, ((int) (alpha * 0.78F * 255) << 24) | 0x07020A);
        // Filetes carmesí arriba y abajo
        int edge = ((int) (alpha * 0.9F * 255) << 24) | CRIMSON;
        g.fill(x1, y1, x2, y1 + 1, edge);
        g.fill(x1, y2 - 1, x2, y2, edge);
        g.drawString(font, label, (int) (cx - font.width(label) / 2F), (int) (y - 11), (a << 24) | CRIMSON, false);

        // Temblor leve, como si la voz se colara desde dentro del grimorio
        int jitter = (now / 90) % 7 == 0 ? 1 : 0;
        for (FormattedCharSequence l : lines) {
            g.drawString(font, l, (int) (cx - font.width(l) / 2F) + jitter, (int) y, (a << 24) | TEXT, true);
            y += lineH;
        }
        g.pose().popPose();
    }
}
