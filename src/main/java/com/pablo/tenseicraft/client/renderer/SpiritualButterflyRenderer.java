package com.pablo.tenseicraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.model.SpiritualButterflyModel;
import com.pablo.tenseicraft.entities.SpiritualButterflyEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

/**
 * Renderizador brillante nocturno de la Mariposa Espiritual.
 */
public class SpiritualButterflyRenderer extends MobRenderer<SpiritualButterflyEntity, SpiritualButterflyModel<SpiritualButterflyEntity>> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/entity/spiritual_butterfly.png");

    public SpiritualButterflyRenderer(EntityRendererProvider.Context context) {
        super(context, new SpiritualButterflyModel<>(context.bakeLayer(SpiritualButterflyModel.LAYER_LOCATION)), 0.25F);
    }

    @Override
    protected void scale(SpiritualButterflyEntity entity, PoseStack poseStack, float partialTickTime) {
        poseStack.scale(1.65F, 1.65F, 1.65F);
    }

    @Override
    protected int getBlockLightLevel(SpiritualButterflyEntity entity, BlockPos pos) {
        // Brillo espiritual sutil para que se distinga de noche en los bosques
        return Math.max(12, super.getBlockLightLevel(entity, pos));
    }

    @Override
    public ResourceLocation getTextureLocation(SpiritualButterflyEntity entity) {
        return TEXTURE;
    }
}
