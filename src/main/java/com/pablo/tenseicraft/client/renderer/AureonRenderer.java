package com.pablo.tenseicraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.aureon.AureonFighterEntity;
import com.pablo.tenseicraft.aureon.AureonWarriorEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Tropas de Aureon y Diego: modelo de jugador clásico; la skin cambia al iluminarse. */
public class AureonRenderer extends HumanoidMobRenderer<AureonFighterEntity, PlayerModel<AureonFighterEntity>> {

    private static final ResourceLocation SOLDIER = tex("aureon_soldier");
    private static final ResourceLocation CLERIC = tex("aureon_cleric");
    private static final ResourceLocation CAPTAIN = tex("aureon_captain");
    private static final ResourceLocation ILLUMINATED = tex("aureon_illuminated");
    private static final ResourceLocation DIEGO = tex("diego");
    private static final ResourceLocation DIEGO_ILLUMINATED = tex("diego_illuminated");

    public AureonRenderer(EntityRendererProvider.Context context) {
        super(context, new RpgCombatPlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
    }

    private static ResourceLocation tex(String name) {
        return ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/entity/npc/" + name + ".png");
    }

    @Override
    public void render(AureonFighterEntity entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffer, int light) {
        boolean shield = entity instanceof AureonWarriorEntity w && w.getVariant() == AureonWarriorEntity.SOLDIER;
        this.model.leftArmPose = !shield ? HumanoidModel.ArmPose.EMPTY
                : entity.isBlockingOrParrying() ? HumanoidModel.ArmPose.BLOCK : HumanoidModel.ArmPose.ITEM;
        super.render(entity, yaw, partialTick, pose, buffer, light);
    }

    @Override
    public ResourceLocation getTextureLocation(AureonFighterEntity entity) {
        if (entity instanceof AureonWarriorEntity warrior) {
            return switch (warrior.getVariant()) {
                case AureonWarriorEntity.CLERIC -> CLERIC;
                case AureonWarriorEntity.CAPTAIN -> warrior.isIlluminated() ? ILLUMINATED : CAPTAIN;
                default -> SOLDIER;
            };
        }
        return entity.isIlluminated() ? DIEGO_ILLUMINATED : DIEGO;
    }
}
