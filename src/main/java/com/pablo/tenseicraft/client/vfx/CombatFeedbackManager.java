package com.pablo.tenseicraft.client.vfx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pablo.tenseicraft.TenseiCraftMod;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Gestor de Game Feel AAA en cliente:
 * - Camera Shake suave y contundente en impactos pesados, parries y explosiones de jefes.
 * - Viñeta cromática breve en los bordes de la pantalla (reacciones, parry, esquive perfecto, baja vida).
 * - Textos flotantes 3D en el mundo con física de salto para daño, super-críticos y reacciones elementales.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID, value = Dist.CLIENT)
public final class CombatFeedbackManager {

    private static long shakeStartMs = 0L;
    private static long shakeDurationMs = 0L;
    private static float shakeIntensity = 0.0F;

    private static long flashStartMs = 0L;
    private static long flashDurationMs = 0L;
    private static int flashColorRgb = 0xFFFFFF;
    private static float flashMaxAlpha = 0.0F;

    private record FloatingText(
            double x,
            double y,
            double z,
            double vx,
            double vz,
            String text,
            int colorRgb,
            float scale,
            long startMs,
            long durationMs
    ) {
        float progress(long now) {
            if (durationMs <= 0L) return 1.0F;
            return Mth.clamp((float) (now - startMs) / (float) durationMs, 0.0F, 1.0F);
        }

        boolean isExpired(long now) {
            return (now - startMs) >= durationMs;
        }
    }

    private static final List<FloatingText> FLOATING_TEXTS = new CopyOnWriteArrayList<>();
    private static int textSeq = 0;

    private CombatFeedbackManager() {}

    public static void triggerCameraShake(float intensity, int durationTicks) {
        long now = Util.getMillis();
        long dur = Math.max(120L, durationTicks * 50L);
        float clamped = Mth.clamp(intensity, 0.05F, 1.5F);
        // Si ya hay un shake activo más fuerte, conservar el máximo
        if (now - shakeStartMs < shakeDurationMs && shakeIntensity > clamped) {
            shakeDurationMs = Math.max(shakeDurationMs, (now - shakeStartMs) + dur / 2L);
            return;
        }
        shakeStartMs = now;
        shakeDurationMs = dur;
        shakeIntensity = clamped;
    }

    public static void triggerScreenFlash(int colorRgb, float alpha, int durationTicks) {
        flashStartMs = Util.getMillis();
        flashDurationMs = Math.max(150L, durationTicks * 50L);
        flashColorRgb = colorRgb & 0xFFFFFF;
        flashMaxAlpha = Mth.clamp(alpha, 0.05F, 0.65F);
    }

    public static void spawnFloatingText(double x, double y, double z, String text,
                                         int colorRgb, float scale, int durationTicks) {
        if (FLOATING_TEXTS.size() >= 48) {
            FLOATING_TEXTS.remove(0);
        }
        int seq = ++textSeq;
        double angle = (seq * 2.399963D); // ángulo áureo para evitar solapamientos
        double spread = 0.22D;
        FLOATING_TEXTS.add(new FloatingText(
                x + Math.cos(angle) * spread,
                y,
                z + Math.sin(angle) * spread,
                Math.cos(angle) * 0.22D,
                Math.sin(angle) * 0.22D,
                text,
                colorRgb & 0xFFFFFF,
                Mth.clamp(scale, 0.7F, 2.2F),
                Util.getMillis(),
                Math.max(550L, durationTicks * 50L)
        ));
    }

    public static void clear() {
        shakeDurationMs = 0L;
        flashDurationMs = 0L;
        FLOATING_TEXTS.clear();
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    @SubscribeEvent
    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (shakeDurationMs <= 0L) return;
        long now = Util.getMillis();
        long elapsed = now - shakeStartMs;
        if (elapsed >= shakeDurationMs) {
            shakeDurationMs = 0L;
            return;
        }

        float p = (float) elapsed / (float) shakeDurationMs;
        float decay = (1.0F - p) * (1.0F - p);
        float amp = shakeIntensity * decay;
        float t = elapsed * 0.055F;

        float dYaw = Mth.sin(t * 1.7F) * amp * 2.4F;
        float dPitch = Mth.cos(t * 2.3F) * amp * 1.8F;
        float dRoll = Mth.sin(t * 2.9F + 1.1F) * amp * 2.8F;

        event.setYaw(event.getYaw() + dYaw);
        event.setPitch(event.getPitch() + dPitch);
        event.setRoll(event.getRoll() + dRoll);
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;

        GuiGraphics gui = event.getGuiGraphics();
        int w = gui.guiWidth();
        int h = gui.guiHeight();
        long now = Util.getMillis();

        // 1. Viñeta breve por evento de combate (Parry, Esquive Perfecto, Reacción Elemental)
        if (flashDurationMs > 0L) {
            long elapsed = now - flashStartMs;
            if (elapsed >= flashDurationMs) {
                flashDurationMs = 0L;
            } else {
                float p = (float) elapsed / (float) flashDurationMs;
                float a = flashMaxAlpha * (p < 0.15F ? (p / 0.15F) : (1.0F - (p - 0.15F) / 0.85F));
                drawEdgeVignette(gui, w, h, flashColorRgb, a);
            }
        }

        // 2. Pulso rojo sutil en bordes cuando el jugador está bajo de 25% HP en supervivencia
        if (!mc.player.isCreative() && !mc.player.isSpectator() && mc.player.isAlive()) {
            float hpPct = mc.player.getHealth() / Math.max(1.0F, mc.player.getMaxHealth());
            if (hpPct < 0.25F) {
                float pulse = 0.5F + 0.5F * Mth.sin(now * 0.008F);
                float lowAlpha = (0.12F + 0.16F * pulse) * (1.0F - hpPct / 0.25F);
                drawEdgeVignette(gui, w, h, 0xCC1122, lowAlpha);
            }
        }
    }

    private static void drawEdgeVignette(GuiGraphics gui, int w, int h, int rgb, float alpha) {
        int a = Mth.clamp((int) (alpha * 255.0F), 0, 180);
        if (a <= 2) return;
        int edge = (a << 24) | (rgb & 0xFFFFFF);
        int clear = (rgb & 0xFFFFFF);
        int bandH = Math.max(18, h / 6);
        int bandW = Math.max(18, w / 9);

        // Borde superior e inferior con gradiente vertical
        gui.fillGradient(0, 0, w, bandH, edge, clear);
        gui.fillGradient(0, h - bandH, w, h, clear, edge);

        // Bordes laterales en 3 franjas suaves (sin interferir en el centro)
        int a2 = (a * 2 / 3) << 24 | (rgb & 0xFFFFFF);
        int a3 = (a / 3) << 24 | (rgb & 0xFFFFFF);
        int s1 = Math.max(4, bandW / 3);
        gui.fill(0, bandH / 2, s1, h - bandH / 2, edge);
        gui.fill(s1, bandH / 2, s1 * 2, h - bandH / 2, a2);
        gui.fill(s1 * 2, bandH / 2, s1 * 3, h - bandH / 2, a3);

        gui.fill(w - s1, bandH / 2, w, h - bandH / 2, edge);
        gui.fill(w - s1 * 2, bandH / 2, w - s1, h - bandH / 2, a2);
        gui.fill(w - s1 * 3, bandH / 2, w - s1 * 2, h - bandH / 2, a3);
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (FLOATING_TEXTS.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            FLOATING_TEXTS.clear();
            return;
        }

        long now = Util.getMillis();
        FLOATING_TEXTS.removeIf(ft -> ft.isExpired(now));
        if (FLOATING_TEXTS.isEmpty()) return;

        Vec3 camPos = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();
        Font font = mc.font;

        for (FloatingText ft : FLOATING_TEXTS) {
            float p = ft.progress(now);
            float pop = (p < 0.14F) ? Mth.lerp(p / 0.14F, 0.55F, 1.18F) : Mth.lerp(Math.min(1.0F, (p - 0.14F) / 0.18F), 1.18F, 1.0F);
            float alphaF = (p > 0.68F) ? (1.0F - (p - 0.68F) / 0.32F) : 1.0F;
            int alphaByte = Mth.clamp((int) (alphaF * 255.0F), 0, 255);
            if (alphaByte < 8) continue;

            // Parábola suave hacia arriba + leve desplazamiento lateral
            double yOff = (1.15D * p) - (0.35D * p * p);
            double wx = ft.x() + ft.vx() * p;
            double wy = ft.y() + yOff;
            double wz = ft.z() + ft.vz() * p;

            poseStack.pushPose();
            poseStack.translate(wx - camPos.x, wy - camPos.y, wz - camPos.z);
            poseStack.mulPose(event.getCamera().rotation());
            float s = 0.028F * ft.scale() * pop;
            poseStack.scale(s, -s, s);

            float halfW = -font.width(ft.text()) * 0.5F;
            int argb = (alphaByte << 24) | ft.colorRgb();
            int shadowArgb = (Math.max(8, alphaByte * 3 / 4) << 24) | 0x0C0A12;

            // Sombra nítida + texto principal en full-bright
            font.drawInBatch(ft.text(), halfW + 1.0F, 1.0F, shadowArgb, false,
                    poseStack.last().pose(), bufferSource, Font.DisplayMode.SEE_THROUGH, 0, LightTexture.FULL_BRIGHT);
            font.drawInBatch(ft.text(), halfW, 0.0F, argb, false,
                    poseStack.last().pose(), bufferSource, Font.DisplayMode.SEE_THROUGH, 0, LightTexture.FULL_BRIGHT);

            poseStack.popPose();
        }
        bufferSource.endBatch();
    }
}
