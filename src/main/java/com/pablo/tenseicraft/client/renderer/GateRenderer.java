package com.pablo.tenseicraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.gate.GateEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Portal de mazmorra: varios discos superpuestos que giran en sentidos opuestos, teñidos con el color del rango.
 * La textura (gate_portal.png) es un remolino en escala de grises; el color lo pone el renderer.
 */
public class GateRenderer extends EntityRenderer<GateEntity> {

    public static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/entity/gate_portal.png");

    public GateRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(GateEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(GateEntity entity, float entityYaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int packedLight) {
        int c = entity.getColor();
        float r = ((c >> 16) & 0xFF) / 255.0F;
        float g = ((c >> 8) & 0xFF) / 255.0F;
        float b = (c & 0xFF) / 255.0F;
        float time = entity.tickCount + partialTick;
        float pulse = 1.0F + Mth.sin(time * 0.08F) * 0.04F;

        pose.pushPose();
        pose.translate(0.0, 1.6, 0.0);
        pose.mulPose(Axis.YP.rotationDegrees(-entity.getYRot()));
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE));

        // Halo exterior tenue
        disc(vc, pose, 1.9F * pulse, time * 0.6F, r, g, b, 0.35F);
        // Remolino principal
        disc(vc, pose, 1.55F * pulse, -time * 2.2F, r, g, b, 0.85F);
        // Núcleo claro
        disc(vc, pose, 1.0F, time * 3.5F, Math.min(1, r * 0.4F + 0.6F), Math.min(1, g * 0.4F + 0.6F), Math.min(1, b * 0.4F + 0.6F), 0.7F);
        pose.popPose();
        super.render(entity, entityYaw, partialTick, pose, buffers, packedLight);
    }

    private static void disc(VertexConsumer vc, PoseStack pose, float size, float spin, float r, float g, float b, float a) {
        pose.pushPose();
        pose.mulPose(Axis.ZP.rotationDegrees(spin));
        Matrix4f m = pose.last().pose();
        // Cara frontal
        v(vc, m, -size, -size, 0, 1, r, g, b, a);
        v(vc, m, size, -size, 1, 1, r, g, b, a);
        v(vc, m, size, size, 1, 0, r, g, b, a);
        v(vc, m, -size, size, 0, 0, r, g, b, a);
        // Cara trasera
        v(vc, m, -size, size, 0, 0, r, g, b, a);
        v(vc, m, size, size, 1, 0, r, g, b, a);
        v(vc, m, size, -size, 1, 1, r, g, b, a);
        v(vc, m, -size, -size, 0, 1, r, g, b, a);
        pose.popPose();
    }

    private static void v(VertexConsumer vc, Matrix4f m, float x, float y, float u, float vv,
                          float r, float g, float b, float a) {
        vc.addVertex(m, x, y, 0.0F)
                .setColor(r, g, b, a)
                .setUv(u, vv)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(0.0F, 0.0F, 1.0F);
    }
}
