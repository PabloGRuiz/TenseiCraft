package com.pablo.tenseicraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.model.TomperBearModel;
import com.pablo.tenseicraft.client.model.TomperCatModel;
import com.pablo.tenseicraft.client.model.TomperFrogModel;
import com.pablo.tenseicraft.client.model.TomperRabbitModel;
import com.pablo.tenseicraft.entities.TomperBearEntity;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/**
 * Renderizador de los 4 compañeros peluche de Tomper: Teddy (oso), Michi (gato), Canelita (conejo) y Kermit (rana).
 */
public class TomperBearRenderer extends MobRenderer<TomperBearEntity, EntityModel<TomperBearEntity>> {

    private static final ResourceLocation TEX_TEDDY =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/entity/tomper_bear.png");
    private static final ResourceLocation TEX_MICHI =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/entity/tomper_cat.png");
    private static final ResourceLocation TEX_CANELITA =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/entity/tomper_rabbit.png");
    private static final ResourceLocation TEX_KERMIT =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/entity/tomper_frog.png");

    private final EntityModel<TomperBearEntity> teddyModel;
    private final EntityModel<TomperBearEntity> michiModel;
    private final EntityModel<TomperBearEntity> canelitaModel;
    private final EntityModel<TomperBearEntity> kermitModel;

    public TomperBearRenderer(EntityRendererProvider.Context context) {
        super(context, new TomperBearModel<>(context.bakeLayer(TomperBearModel.LAYER_LOCATION)), 0.4F);
        this.teddyModel = this.model;
        this.michiModel = new TomperCatModel<>(context.bakeLayer(TomperCatModel.LAYER_LOCATION));
        this.canelitaModel = new TomperRabbitModel<>(context.bakeLayer(TomperRabbitModel.LAYER_LOCATION));
        this.kermitModel = new TomperFrogModel<>(context.bakeLayer(TomperFrogModel.LAYER_LOCATION));
    }

    @Override
    public void render(TomperBearEntity entity, float entityYaw, float partialTicks, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        this.model = switch (entity.getPlushieKind()) {
            case MICHI -> this.michiModel;
            case CANELITA -> this.canelitaModel;
            case KERMIT -> this.kermitModel;
            case TEDDY -> this.teddyModel;
        };
        super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
    }

    @Override
    protected void scale(TomperBearEntity entity, PoseStack poseStack, float partialTickTime) {
        poseStack.scale(0.68F, 0.68F, 0.68F);
    }

    @Override
    public ResourceLocation getTextureLocation(TomperBearEntity entity) {
        return switch (entity.getPlushieKind()) {
            case MICHI -> TEX_MICHI;
            case CANELITA -> TEX_CANELITA;
            case KERMIT -> TEX_KERMIT;
            case TEDDY -> TEX_TEDDY;
        };
    }
}
