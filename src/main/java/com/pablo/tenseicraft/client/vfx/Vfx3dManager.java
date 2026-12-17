package com.pablo.tenseicraft.client.vfx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Gestor cliente de VFX 3D emisivos.
 * Mantiene una lista ligera de efectos activos con interpolación en tiempo real (ms)
 * y los renderiza en {@link RenderLevelStageEvent.Stage#AFTER_PARTICLES}.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID, value = Dist.CLIENT)
public final class Vfx3dManager {

    private static final int MAX_ACTIVE_VFX = 128;

    public record ActiveVfx(
            int vfxType,
            double x,
            double y,
            double z,
            float yawDeg,
            float pitchDeg,
            float rollDeg,
            int colorRgb,
            float scale,
            long startMs,
            long durationMs
    ) {
        public float progress(long nowMs) {
            if (durationMs <= 0L) return 1.0F;
            return Math.max(0.0F, Math.min(1.0F, (float) (nowMs - startMs) / (float) durationMs));
        }

        public boolean isExpired(long nowMs) {
            return (nowMs - startMs) >= durationMs;
        }
    }

    private static final List<ActiveVfx> ACTIVE = new CopyOnWriteArrayList<>();

    private Vfx3dManager() {}

    public static void spawn(SpawnVfx3dPayload payload) {
        if (payload == null) return;
        if (ACTIVE.size() >= MAX_ACTIVE_VFX) {
            ACTIVE.remove(0);
        }
        long durMs = Math.max(120L, payload.durationTicks() * 50L);
        ACTIVE.add(new ActiveVfx(
                payload.vfxType(),
                payload.x(),
                payload.y(),
                payload.z(),
                payload.yawDeg(),
                payload.pitchDeg(),
                payload.rollDeg(),
                payload.colorRgb(),
                Math.max(0.25F, payload.scale()),
                Util.getMillis(),
                durMs
        ));
    }

    public static void clear() {
        ACTIVE.clear();
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        if (ACTIVE.isEmpty()) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            ACTIVE.clear();
            return;
        }

        long nowMs = Util.getMillis();
        ACTIVE.removeIf(vfx -> vfx.isExpired(nowMs));
        if (ACTIVE.isEmpty()) {
            return;
        }

        Vec3 camPos = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();

        poseStack.pushPose();
        poseStack.translate(-camPos.x, -camPos.y, -camPos.z);

        for (ActiveVfx vfx : ACTIVE) {
            float progress = vfx.progress(nowMs);
            Vfx3dRenderer.render(vfx, progress, poseStack, bufferSource);
        }

        poseStack.popPose();
        bufferSource.endBatch();
    }
}
