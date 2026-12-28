package com.pablo.tenseicraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.model.ShadowFrogModel;
import com.pablo.tenseicraft.entities.ShadowFrogNpcEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/**
 * Renderizador de la Ranita Errante mística de Ciudad Vega (escala ~1.65x).
 */
public class ShadowFrogNpcRenderer extends MobRenderer<ShadowFrogNpcEntity, ShadowFrogModel<ShadowFrogNpcEntity>> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/entity/shadow_frog_npc.png");

    public ShadowFrogNpcRenderer(EntityRendererProvider.Context context) {
        super(context, new ShadowFrogModel<>(context.bakeLayer(ShadowFrogModel.LAYER_LOCATION)), 0.55F);
    }

    @Override
    protected void scale(ShadowFrogNpcEntity entity, PoseStack poseStack, float partialTickTime) {
        poseStack.scale(1.65F, 1.65F, 1.65F);
    }

    @Override
    public ResourceLocation getTextureLocation(ShadowFrogNpcEntity entity) {
        return TEXTURE;
    }
}
