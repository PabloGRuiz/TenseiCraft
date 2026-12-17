package com.pablo.tenseicraft.client.cinematics;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.entities.AliceBossEntity;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

import java.util.List;

/**
 * Cinemática de introducción y transición entre fases para Alice (Ingeniera Espiritual) en "Between Worlds".
 * Mismo acabado cinematográfico que Reimu: cámara enfocada con zoom, bloqueo de movimiento,
 * barras panorámicas 21:9 y subtítulos sincronizados por etapa.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID, value = Dist.CLIENT)
public class AliceIntroCinematicClient {

    private static boolean active = false;
    private static AliceBossEntity targetBoss = null;
    private static CameraType savedCameraType = CameraType.FIRST_PERSON;
    private static int activeMode = 0;
    private static int totalDuration = 170;

    public static boolean isActive() {
        return active;
    }

    private static void stopCinematic(Minecraft mc) {
        if (!active) return;
        active = false;
        activeMode = 0;
        targetBoss = null;
        if (mc.player != null) {
            mc.options.setCameraType(savedCameraType);
        }
    }

    @SubscribeEvent
    public static void onMovementInput(MovementInputUpdateEvent event) {
        if (!active) return;
        var input = event.getInput();
        input.forwardImpulse = 0.0F;
        input.leftImpulse = 0.0F;
        input.up = false;
        input.down = false;
        input.left = false;
        input.right = false;
        input.jumping = false;
        input.shiftKeyDown = false;
    }

    @SubscribeEvent
    public static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        if (!active) return;
        event.setCanceled(true);
        event.setSwingHand(false);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            stopCinematic(mc);
            return;
        }

        List<AliceBossEntity> bosses = mc.level.getEntitiesOfClass(
                AliceBossEntity.class,
                mc.player.getBoundingBox().inflate(96.0D),
                b -> b.isAlive() && b.isInCinematic()
        );
        if (bosses.isEmpty()) {
            stopCinematic(mc);
            return;
        }

        AliceBossEntity boss = bosses.get(0);
        int mode = boss.getCinematicMode();
        if (!active || activeMode != mode) {
            if (!active) {
                savedCameraType = mc.options.getCameraType();
                if (savedCameraType != CameraType.FIRST_PERSON) {
                    mc.options.setCameraType(CameraType.FIRST_PERSON);
                }
            }
            active = true;
            activeMode = mode;
            int defaultDur = switch (mode) {
                case AliceBossEntity.CINE_PHASE2 -> 105;
                case AliceBossEntity.CINE_PHASE3 -> 125;
                default -> 170;
            };
            totalDuration = Math.max(boss.getCinematicTicks(), defaultDur);
        }
        targetBoss = boss;

        Vec3 eye = mc.player.getEyePosition(1.0F);
        Vec3 focus = boss.position().add(0.0, 1.42, 0.0);
        Vec3 dir = focus.subtract(eye);
        double horiz = Math.hypot(dir.x, dir.z);
        if (horiz > 1.0E-4) {
            float yaw = (float) (Math.atan2(dir.z, dir.x) * (180.0 / Math.PI)) - 90.0F;
            float pitch = (float) -(Math.atan2(dir.y, horiz) * (180.0 / Math.PI));
            mc.player.setYRot(yaw);
            mc.player.setXRot(pitch);
        }
    }

    private static float computeZoomFactor(int remainingTicks) {
        int easeIn = 18;
        int easeOut = 15;
        int elapsed = Math.max(0, totalDuration - remainingTicks);
        float f;
        if (elapsed < easeIn) {
            f = elapsed / (float) easeIn;
        } else if (remainingTicks < easeOut) {
            f = remainingTicks / (float) easeOut;
        } else {
            f = 1.0F;
        }
        f = Mth.clamp(f, 0.0F, 1.0F);
        return f * f * (3.0F - 2.0F * f);
    }

    @SubscribeEvent
    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (!active || targetBoss == null || !targetBoss.isAlive()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;

        float partial = (float) event.getPartialTick();
        Vec3 camPos = mc.player.getEyePosition(partial);
        Vec3 bossFocus = targetBoss.getPosition(partial).add(0.0, 1.42, 0.0);
        Vec3 dir = bossFocus.subtract(camPos);
        double horiz = Math.hypot(dir.x, dir.z);
        if (horiz < 1.0E-4) return;

        float targetYaw = (float) (Math.atan2(dir.z, dir.x) * (180.0 / Math.PI)) - 90.0F;
        float targetPitch = (float) -(Math.atan2(dir.y, horiz) * (180.0 / Math.PI));

        float time = mc.level.getGameTime() + partial;
        int rem = targetBoss.getCinematicTicks();
        float zoom = computeZoomFactor(rem);
        float swayYaw = Mth.sin(time * 0.04F) * 1.0F * zoom;
        float swayPitch = Mth.cos(time * 0.035F) * 0.6F * zoom;

        if (activeMode == AliceBossEntity.CINE_PHASE3 && rem <= 65) {
            swayYaw += Mth.sin(time * 2.2F) * 0.7F * zoom;
            swayPitch += Mth.cos(time * 2.5F) * 0.45F * zoom;
        }

        event.setYaw(targetYaw + swayYaw);
        event.setPitch(targetPitch + swayPitch);
    }

    @SubscribeEvent
    public static void onComputeFov(ViewportEvent.ComputeFov event) {
        if (!active || targetBoss == null || !targetBoss.isAlive()) return;
        float zoom = computeZoomFactor(targetBoss.getCinematicTicks());
        double baseFov = event.getFOV();
        double targetFov = Math.max(38.0D, baseFov * 0.72D);
        event.setFOV(Mth.lerp(zoom, baseFov, targetFov));
    }

    @SubscribeEvent
    public static void onRenderGuiPost(RenderGuiLayerEvent.Post event) {
        if (!active || targetBoss == null || !targetBoss.isAlive()) return;
        if (!event.getName().equals(VanillaGuiLayers.HOTBAR)) return;

        Minecraft mc = Minecraft.getInstance();
        GuiGraphics g = event.getGuiGraphics();
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();
        int rem = targetBoss.getCinematicTicks();
        float zoom = computeZoomFactor(rem);

        // Barras panorámicas 21:9
        int barH = Math.round(sh * 0.12F * zoom);
        if (barH > 0) {
            g.fill(0, 0, sw, barH, 0xFF06050A);
            g.fill(0, sh - barH, sw, sh, 0xFF06050A);
            g.fill(0, barH, sw, barH + 1, 0xAA8844CC);
            g.fill(0, sh - barH - 1, sw, sh - barH, 0xAA8844CC);
        }

        String subtitleKey = resolveSubtitleKey(activeMode, rem);
        if (subtitleKey != null) {
            Font font = mc.font;
            Component sub = Component.translatable(subtitleKey);
            int y = sh - Math.max(barH, 32) - 18;
            g.drawCenteredString(font, sub, sw / 2, y, 0xFFF3E8FF);
        }
    }

    private static String resolveSubtitleKey(int mode, int rem) {
        if (mode == AliceBossEntity.CINE_INTRO) {
            if (rem > 110) return "tenseicraft.boss.alice.intro.line1";
            if (rem > 50) return "tenseicraft.boss.alice.intro.line2";
            return "tenseicraft.boss.alice.intro.line3";
        }
        if (mode == AliceBossEntity.CINE_PHASE2) {
            return (rem > 30) ? "tenseicraft.boss.alice.phase2.line1" : "tenseicraft.boss.alice.phase2.summon_chant";
        }
        if (mode == AliceBossEntity.CINE_PHASE3) {
            return (rem > 65) ? "tenseicraft.boss.alice.phase3.line1" : "tenseicraft.boss.alice.phase3.release";
        }
        return null;
    }
}
