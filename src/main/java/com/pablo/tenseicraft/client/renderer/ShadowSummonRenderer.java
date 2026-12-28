package com.pablo.tenseicraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.model.ShadowFrogModel;
import com.pablo.tenseicraft.client.model.VoidbornLeechModel;
import com.pablo.tenseicraft.entities.ShadowSummonEntity;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Renderizador paranormal en "modo sombra" para ShadowSummonEntity:
 * reutiliza geometrías de Lobo, Voidborn Leech, Esqueleto y Rana con tinte sombrío translúcido violáceo.
 */
public class ShadowSummonRenderer extends EntityRenderer<ShadowSummonEntity> {

    private static final ResourceLocation TEX_WOLF = ResourceLocation.withDefaultNamespace("textures/entity/wolf/wolf.png");
    private static final ResourceLocation TEX_SKELETON = ResourceLocation.withDefaultNamespace("textures/entity/skeleton/skeleton.png");
    private static final ResourceLocation TEX_LEECH = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/entity/voidborn_leech.png");
    private static final ResourceLocation TEX_TOAD = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/entity/shadow_frog_boss.png");

    /** Tinte paranormal sombrío translúcido (violeta muy oscuro con alfa ~82%). */
    private static final int SHADOW_TINT = 0xD24A227A;
    private static final int SHADOW_TINT_TOAD = 0xE6C8A8FF;

    private final ModelPart wolfRoot;
    private final ModelPart skeletonRoot;
    private final ModelPart leechRoot;
    private final ModelPart toadRoot;

    public ShadowSummonRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.45F;
        this.wolfRoot = context.bakeLayer(ModelLayers.WOLF);
        this.skeletonRoot = context.bakeLayer(ModelLayers.SKELETON);
        this.leechRoot = context.bakeLayer(VoidbornLeechModel.LAYER_LOCATION);
        this.toadRoot = context.bakeLayer(ShadowFrogModel.LAYER_LOCATION);
    }

    @Override
    public void render(ShadowSummonEntity entity, float entityYaw, float partialTicks,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);

        ShadowSummonEntity.SummonKind kind = entity.getSummonKind();
        if (kind == null) kind = ShadowSummonEntity.SummonKind.WOLF;

        poseStack.pushPose();
        float bodyYaw = Mth.rotLerp(partialTicks, entity.yBodyRotO, entity.yBodyRot);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - bodyYaw));
        // Inversión estándar de modelos de entidad en Minecraft
        poseStack.scale(-1.0F, -1.0F, 1.0F);

        float bob = Mth.sin((entity.tickCount + partialTicks) * 0.22F) * 0.04F;
        switch (kind) {
            case WOLF -> {
                poseStack.scale(1.05F, 1.05F, 1.05F);
                poseStack.translate(0.0F, -1.501F + bob, 0.0F);
                VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(TEX_WOLF));
                wolfRoot.render(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, SHADOW_TINT);
            }
            case LEECH -> {
                poseStack.scale(1.15F, 1.15F, 1.15F);
                poseStack.translate(0.0F, -1.501F + bob, 0.0F);
                VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(TEX_LEECH));
                leechRoot.render(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, SHADOW_TINT);
            }
            case SENTINEL -> {
                poseStack.translate(0.0F, -1.501F + bob, 0.0F);
                VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(TEX_SKELETON));
                skeletonRoot.render(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, SHADOW_TINT);
            }
            case TOAD -> {
                poseStack.scale(2.15F, 2.15F, 2.15F);
                poseStack.translate(0.0F, -1.501F, 0.0F);
                VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(TEX_TOAD));
                toadRoot.render(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, SHADOW_TINT_TOAD);
            }
        }

        poseStack.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(ShadowSummonEntity entity) {
        ShadowSummonEntity.SummonKind kind = entity.getSummonKind();
        if (kind == null) return TEX_WOLF;
        return switch (kind) {
            case WOLF -> TEX_WOLF;
            case LEECH -> TEX_LEECH;
            case SENTINEL -> TEX_SKELETON;
            case TOAD -> TEX_TOAD;
        };
    }
}
