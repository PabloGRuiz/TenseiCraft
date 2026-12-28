package com.pablo.tenseicraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.model.ShadowFrogModel;
import com.pablo.tenseicraft.entities.ShadowFrogBossEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/**
 * Renderizador del jefe gigante "Rana Sombría" (escala 4.5x con aspecto sombrío del Vacío).
 */
public class ShadowFrogBossRenderer extends MobRenderer<ShadowFrogBossEntity, ShadowFrogModel<ShadowFrogBossEntity>> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/entity/shadow_frog_boss.png");

    public ShadowFrogBossRenderer(EntityRendererProvider.Context context) {
        super(context, new ShadowFrogModel<>(context.bakeLayer(ShadowFrogModel.LAYER_LOCATION)), 1.6F);
    }

    @Override
    protected void scale(ShadowFrogBossEntity entity, PoseStack poseStack, float partialTickTime) {
        poseStack.scale(1.85F, 1.85F, 1.85F);
    }

    @Override
    public ResourceLocation getTextureLocation(ShadowFrogBossEntity entity) {
        return TEXTURE;
    }
}
