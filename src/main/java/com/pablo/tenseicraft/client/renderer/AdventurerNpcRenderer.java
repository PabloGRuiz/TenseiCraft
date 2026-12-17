package com.pablo.tenseicraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.entities.AdventurerNpcEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidArmorModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.resources.ResourceLocation;

public class AdventurerNpcRenderer extends MobRenderer<AdventurerNpcEntity, RpgCombatPlayerModel<AdventurerNpcEntity>> {

    private static final ResourceLocation[] SKINS = new ResourceLocation[] {
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/entity/npc/adventurer_0.png"),
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/entity/npc/adventurer_1.png"),
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/entity/npc/adventurer_2.png")
    };

    private final RpgCombatPlayerModel<AdventurerNpcEntity> classicModel;
    private final RpgCombatPlayerModel<AdventurerNpcEntity> slimModel;

    public AdventurerNpcRenderer(EntityRendererProvider.Context context) {
        super(context, new RpgCombatPlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
        this.classicModel = this.model;
        this.slimModel = new RpgCombatPlayerModel<>(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);

        // Armor layers
        this.addLayer(new HumanoidArmorLayer<>(this,
                new HumanoidArmorModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidArmorModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),
                context.getModelManager()));

        // Held items layer
        this.addLayer(new ItemInHandLayer<>(this, context.getItemInHandRenderer()));
    }

    @Override
    public void render(AdventurerNpcEntity entity, float entityYaw, float partialTicks,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        // adventurer_0 es Classic (4px); adventurer_1 y adventurer_2 son Slim (3px)
        this.model = (entity.getSkinVariant() == 0) ? classicModel : slimModel;
        super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(AdventurerNpcEntity entity) {
        int variant = entity.getSkinVariant();
        if (variant < 0 || variant >= SKINS.length) {
            variant = 0;
        }
        return SKINS[variant];
    }

    @Override
    protected boolean shouldShowName(AdventurerNpcEntity entity) {
        if (Minecraft.getInstance().screen != null) {
            return false;
        }
        return super.shouldShowName(entity);
    }
}
