package com.pablo.tenseicraft.client.vfx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.pablo.tenseicraft.TenseiCraftMod;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Renderiza el glifo de Marca Elemental flotando sobre la cabeza de los enemigos (estilo Genshin Impact)
 * para que el jugador vea al instante qué Reacción Elemental puede detonar.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID, value = Dist.CLIENT)
public final class ElementalMarkRenderer {

    private record ActiveMark(ResourceLocation texture, long expireMs) {}

    private static final Map<Integer, ActiveMark> MARKS = new ConcurrentHashMap<>();
    private static final Map<String, ResourceLocation> GLYPHS = Map.of(
            "fire",      tex("mark_fire"),
            "water",     tex("mark_water"),
            "ice",       tex("mark_ice"),
            "lightning", tex("mark_lightning"),
            "wind",      tex("mark_wind"),
            "earth",     tex("mark_earth"),
            "shadow",    tex("mark_shadow"),
            "light",     tex("mark_light")
    );

    private ElementalMarkRenderer() {}

    private static ResourceLocation tex(String name) {
        return ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/vfx/" + name + ".png");
    }

    public static void setEntityMark(int entityId, String elementId, int durationTicks) {
        if (elementId == null || elementId.isBlank() || durationTicks <= 0) {
            MARKS.remove(entityId);
            return;
        }
        String key = elementId.toLowerCase(Locale.ROOT).trim();
        ResourceLocation glyph = GLYPHS.get(key);
        if (glyph == null) {
            MARKS.remove(entityId);
            return;
        }
        MARKS.put(entityId, new ActiveMark(glyph, Util.getMillis() + durationTicks * 50L));
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        MARKS.clear();
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (MARKS.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            MARKS.clear();
            return;
        }

        long now = Util.getMillis();
        MARKS.entrySet().removeIf(e -> now >= e.getValue().expireMs());
        if (MARKS.isEmpty()) return;

        Vec3 camPos = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(true);

        for (Map.Entry<Integer, ActiveMark> entry : MARKS.entrySet()) {
            Entity ent = mc.level.getEntity(entry.getKey());
            if (ent == null || !ent.isAlive() || ent.distanceToSqr(camPos) > 1600.0D) continue;

            ActiveMark mark = entry.getValue();
            long remainingMs = mark.expireMs() - now;
            float fade = remainingMs < 600L ? Mth.clamp(remainingMs / 600.0F, 0.0F, 1.0F) : 1.0F;
            float bob = Mth.sin(now * 0.006F + entry.getKey()) * 0.07F;
            float pulse = 1.0F + 0.08F * Mth.sin(now * 0.010F);

            double ex = Mth.lerp(partialTick, ent.xo, ent.getX());
            double ey = Mth.lerp(partialTick, ent.yo, ent.getY()) + ent.getBbHeight() + 0.58D + bob;
            double ez = Mth.lerp(partialTick, ent.zo, ent.getZ());

            poseStack.pushPose();
            poseStack.translate(ex - camPos.x, ey - camPos.y, ez - camPos.z);
            poseStack.mulPose(event.getCamera().rotation());

            float half = 0.28F * pulse;
            VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(mark.texture()));
            Matrix4f mat = poseStack.last().pose();

            vc.addVertex(mat, -half, -half, 0.0F).setColor(1.0F, 1.0F, 1.0F, fade)
                    .setUv(0.0F, 1.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0.0F, 0.0F, 1.0F);
            vc.addVertex(mat, -half, half, 0.0F).setColor(1.0F, 1.0F, 1.0F, fade)
                    .setUv(0.0F, 0.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0.0F, 0.0F, 1.0F);
            vc.addVertex(mat, half, half, 0.0F).setColor(1.0F, 1.0F, 1.0F, fade)
                    .setUv(1.0F, 0.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0.0F, 0.0F, 1.0F);
            vc.addVertex(mat, half, -half, 0.0F).setColor(1.0F, 1.0F, 1.0F, fade)
                    .setUv(1.0F, 1.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0.0F, 0.0F, 1.0F);

            poseStack.popPose();
        }
        bufferSource.endBatch();
    }
}
