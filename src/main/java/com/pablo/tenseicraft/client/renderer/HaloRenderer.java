package com.pablo.tenseicraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.pablo.tenseicraft.TenseiCraftMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import org.joml.Matrix4f;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Halo de luz con rayos sobre la cabeza de los Humanos Iluminados y de los jugadores en Forma Super. */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID, value = Dist.CLIENT)
public final class HaloRenderer {

    private static final int SEGMENTS = 28;
    private static final int RAYS = 8;
    private static final float AURA_POWER = 110.0F;

    private static final Map<Integer, Long> HALOS = new ConcurrentHashMap<>();

    private HaloRenderer() {}

    public static void set(int entityId, int ticks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (ticks <= 0) {
            HALOS.remove(entityId);
            KiAuraRenderer.clearEntityAura(entityId);
            return;
        }
        long until = mc.level.getGameTime() + ticks;
        HALOS.values().removeIf(t -> t < mc.level.getGameTime() - 200L);
        HALOS.put(entityId, until);
        KiAuraRenderer.setEntityAura(entityId, until, AURA_POWER, 1.0F, 0.82F, 0.29F);
    }

    @SubscribeEvent
    public static void onRenderLiving(RenderLivingEvent.Post<?, ?> event) {
        LivingEntity entity = event.getEntity();
        Long until = HALOS.get(entity.getId());
        if (until == null || until < entity.level().getGameTime() || !entity.isAlive() || entity.isInvisible()) return;

        float time = entity.tickCount + event.getPartialTick();
        float scale = entity.getBbWidth() / 0.6F;
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(0.0D, entity.getBbHeight() + 0.22D * scale + Mth.sin(time * 0.08F) * 0.03D, 0.0D);
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(time * 1.5F));
        pose.scale(scale, scale, scale);
        Matrix4f m = pose.last().pose();
        VertexConsumer vc = event.getMultiBufferSource().getBuffer(RenderType.lightning());
        for (int i = 0; i < SEGMENTS; i++) {
            float a0 = Mth.TWO_PI * i / SEGMENTS, a1 = Mth.TWO_PI * (i + 1) / SEGMENTS;
            band(vc, m, a0, a1, 0.30F, 0.38F, 0.85F);
        }
        for (int i = 0; i < RAYS; i++) {
            float a = Mth.TWO_PI * i / RAYS;
            band(vc, m, a - 0.07F, a + 0.07F, 0.41F, 0.54F, 0.65F);
        }
        pose.popPose();
    }

    /** Tramo plano de anillo, visible por las dos caras. */
    private static void band(VertexConsumer vc, Matrix4f m, float a0, float a1, float inner, float outer, float alpha) {
        float[][] p = {
                {Mth.cos(a0) * inner, Mth.sin(a0) * inner}, {Mth.cos(a0) * outer, Mth.sin(a0) * outer},
                {Mth.cos(a1) * outer, Mth.sin(a1) * outer}, {Mth.cos(a1) * inner, Mth.sin(a1) * inner}};
        for (int i = 0; i < 4; i++) vc.addVertex(m, p[i][0], 0.0F, p[i][1]).setColor(1.0F, 0.85F, 0.35F, alpha);
        for (int i = 3; i >= 0; i--) vc.addVertex(m, p[i][0], 0.0F, p[i][1]).setColor(1.0F, 0.85F, 0.35F, alpha);
    }
}
