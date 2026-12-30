package com.pablo.tenseicraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.model.TomperBearModel;
import com.pablo.tenseicraft.entities.TomperBearEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public class TomperBearRenderer extends MobRenderer<TomperBearEntity, TomperBearModel<TomperBearEntity>> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/entity/tomper_bear.png");

    public TomperBearRenderer(EntityRendererProvider.Context context) {
        super(context, new TomperBearModel<>(context.bakeLayer(TomperBearModel.LAYER_LOCATION)), 0.4F);
    }

    @Override
    protected void scale(TomperBearEntity entity, PoseStack poseStack, float partialTickTime) {
        poseStack.scale(0.68F, 0.68F, 0.68F);
    }

    @Override
    public ResourceLocation getTextureLocation(TomperBearEntity entity) {
        return TEXTURE;
    }
}
