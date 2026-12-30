package com.pablo.tenseicraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.model.TomperBearModel;
import com.pablo.tenseicraft.entities.GiantTeddyBearEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/** El Teddy Bear gigante usa el mismo modelo y textura que el osito de Tomper, mucho más grande. */
public class GiantTeddyBearRenderer extends MobRenderer<GiantTeddyBearEntity, TomperBearModel<GiantTeddyBearEntity>> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/entity/tomper_bear.png");

    public GiantTeddyBearRenderer(EntityRendererProvider.Context context) {
        super(context, new TomperBearModel<>(context.bakeLayer(TomperBearModel.LAYER_LOCATION)), 1.8F);
    }

    @Override
    protected void scale(GiantTeddyBearEntity entity, PoseStack poseStack, float partialTickTime) {
        poseStack.scale(GiantTeddyBearEntity.SCALE, GiantTeddyBearEntity.SCALE, GiantTeddyBearEntity.SCALE);
    }

    @Override
    public ResourceLocation getTextureLocation(GiantTeddyBearEntity entity) {
        return TEXTURE;
    }
}
