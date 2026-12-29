package com.pablo.tenseicraft.client.renderer;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.model.TomperModel;
import com.pablo.tenseicraft.entities.TomperNpcEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public class TomperNpcRenderer extends MobRenderer<TomperNpcEntity, TomperModel> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/entity/npc/tomper.png");

    public TomperNpcRenderer(EntityRendererProvider.Context context) {
        super(context, new TomperModel(context.bakeLayer(TomperModel.LAYER_LOCATION)), 0.45F);
    }

    @Override
    public ResourceLocation getTextureLocation(TomperNpcEntity entity) {
        return TEXTURE;
    }

    @Override
    protected boolean shouldShowName(TomperNpcEntity entity) {
        if (Minecraft.getInstance().screen != null) {
            return false;
        }
        return super.shouldShowName(entity);
    }
}
