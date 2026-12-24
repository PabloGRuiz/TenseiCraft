package com.pablo.tenseicraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.entities.ai.NpcSocial;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Globo de texto sobre la cabeza de un NPC cuando te saluda. La línea depende de lo que el NPC tenga para ti
 * (mismo criterio que el "!" de {@link NpcExclamationRenderer}): algo importante, misiones disponibles o charla.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID, value = Dist.CLIENT)
public final class NpcBarkRenderer {

    private static final int DURATION = 90;
    private static final int FADE_IN = 5;
    private static final int FADE_OUT = 15;
    private static final int WRAP_WIDTH = 150;

    private record Bark(String text, long startTick) {}

    private static final Map<Integer, Bark> BARKS = new ConcurrentHashMap<>();

    private NpcBarkRenderer() {}

    public static void show(int entityId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        Entity e = mc.level.getEntity(entityId);
        if (!(e instanceof LivingEntity living)) return;
        String type = NpcSocial.typeOf(e);
        if (type == null) return;

        int marker = NpcExclamationRenderer.markerFor(living);
        String key = pickKey(type, marker, e.getRandom().nextInt(1000));
        String text = I18n.get(key, mc.player.getName().getString());
        BARKS.put(entityId, new Bark(text, mc.level.getGameTime()));
    }

    /** Frase de combate de un compañero: elige al azar entre {@code keyBase.0 ... keyBase.5}. */
    public static void showKey(int entityId, String keyBase) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        Entity e = mc.level.getEntity(entityId);
        if (!(e instanceof LivingEntity)) return;
        List<String> keys = new ArrayList<>();
        for (int i = 0; i < 6 && I18n.exists(keyBase + "." + i); i++) keys.add(keyBase + "." + i);
        if (keys.isEmpty()) return;
        String text = I18n.get(keys.get(e.getRandom().nextInt(keys.size())), mc.player.getName().getString());
        BARKS.put(entityId, new Bark(text, mc.level.getGameTime()));
    }

    private static String pickKey(String type, int marker, int roll) {
        String base = "tenseicraft.npc.bark." + type + ".";
        if (marker == 2 && I18n.exists(base + "urgent")) return base + "urgent";
        if (marker == 1 && I18n.exists(base + "offer")) return base + "offer";
        if (marker == 2) return "tenseicraft.npc.bark.generic.urgent";
        if (marker == 1) return "tenseicraft.npc.bark.generic.offer";

        // De noche, frases de cierre/descanso si el NPC las tiene
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.isNight() && I18n.exists(base + "night.0")) {
            List<String> night = new ArrayList<>();
            for (int i = 0; i < 6 && I18n.exists(base + "night." + i); i++) night.add(base + "night." + i);
            return night.get(roll % night.size());
        }

        List<String> idle = new ArrayList<>();
        for (int i = 0; i < 6 && I18n.exists(base + "idle." + i); i++) {
            idle.add(base + "idle." + i);
        }
        if (idle.isEmpty()) {
            for (int i = 0; i < 6 && I18n.exists("tenseicraft.npc.bark.generic.idle." + i); i++) {
                idle.add("tenseicraft.npc.bark.generic.idle." + i);
            }
        }
        return idle.isEmpty() ? "tenseicraft.npc.bark.generic.idle.0" : idle.get(roll % idle.size());
    }

    /** {@code true} mientras el NPC tiene un globo visible (el "!" se oculta para no taparlo). */
    public static boolean isActive(int entityId) {
        Minecraft mc = Minecraft.getInstance();
        Bark b = BARKS.get(entityId);
        if (b == null || mc.level == null) return false;
        if (mc.level.getGameTime() - b.startTick() > DURATION) {
            BARKS.remove(entityId);
            return false;
        }
        return true;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        BARKS.clear();
    }

    @SubscribeEvent
    public static void onRenderLivingPost(RenderLivingEvent.Post<?, ?> event) {
        LivingEntity entity = event.getEntity();
        if (BARKS.isEmpty() || !isActive(entity.getId())) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.level == null) return;
        Bark bark = BARKS.get(entity.getId());
        if (bark == null) return;

        float age = (mc.level.getGameTime() - bark.startTick()) + event.getPartialTick();
        float alpha = Math.min(1.0F, age / FADE_IN);
        if (age > DURATION - FADE_OUT) {
            alpha = Math.max(0.0F, (DURATION - age) / FADE_OUT);
        }
        if (alpha <= 0.05F) return;

        Font font = mc.font;
        List<FormattedCharSequence> lines = font.split(Component.literal(bark.text()), WRAP_WIDTH);
        if (lines.isEmpty()) return;

        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        float rise = (1.0F - Math.min(1.0F, age / FADE_IN)) * -0.15F;
        float scale = 0.024F;
        float lineH = font.lineHeight + 1;
        // La base del globo queda justo encima del nombre; las líneas crecen hacia arriba
        double top = entity.getBbHeight() + 0.75D + rise + lines.size() * lineH * scale;
        pose.translate(0.0D, top, 0.0D);
        pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
        pose.scale(scale, -scale, scale);
        Matrix4f matrix = pose.last().pose();

        int a = Mth.clamp((int) (alpha * 255), 16, 255);
        int textColor = (a << 24) | 0xFFF4D6;
        int bgColor = ((int) (alpha * 0.62F * 255) << 24);
        for (int i = 0; i < lines.size(); i++) {
            FormattedCharSequence line = lines.get(i);
            float x = -font.width(line) / 2.0F;
            font.drawInBatch(line, x, i * lineH, textColor, false, matrix, event.getMultiBufferSource(),
                    Font.DisplayMode.NORMAL, bgColor, LightTexture.FULL_BRIGHT);
        }
        pose.popPose();
    }
}
