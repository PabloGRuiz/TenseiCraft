package com.pablo.tenseicraft.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.pablo.tenseicraft.TenseiCraftMod;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;

/**
 * Modelo de la Mariposa Espiritual (adaptado de Blockbench a NeoForge 1.21.1 con aleteo suave).
 */
public class SpiritualButterflyModel<T extends Mob> extends EntityModel<T> {

    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "spiritual_butterfly"), "main");

    private final ModelPart bbMain;
    private final ModelPart leftWing;
    private final ModelPart rightWing;

    public SpiritualButterflyModel(ModelPart root) {
        this.bbMain = root.getChild("bb_main");
        this.leftWing = this.bbMain.getChild("L_wing_r1");
        this.rightWing = this.bbMain.getChild("R_wing_r1");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();

        PartDefinition bbMain = partdefinition.addOrReplaceChild("bb_main",
                CubeListBuilder.create().texOffs(8, 0).addBox(0.0F, -1.0F, -1.0F, 1.0F, 1.0F, 2.0F, new CubeDeformation(0.0F)),
                PartPose.offset(0.0F, 24.0F, 0.0F));

        bbMain.addOrReplaceChild("L_wing_r1",
                CubeListBuilder.create().texOffs(0, 7).addBox(0.1953F, 0.5634F, -2.0F, 0.0F, 3.0F, 4.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(0.5F, -0.6F, 0.0F, 0.0F, 0.0F, -1.9199F));

        bbMain.addOrReplaceChild("R_wing_r1",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.0603F, -3.3420F, -2.0F, 0.0F, 3.0F, 4.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(0.4F, -0.9F, 0.0F, 0.0F, 0.0F, -1.2217F));

        return LayerDefinition.create(meshdefinition, 16, 16);
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        float flap = Mth.sin(ageInTicks * 0.75F) * 0.55F;
        this.leftWing.zRot = -1.9199F + flap;
        this.rightWing.zRot = -1.2217F - flap;
        this.bbMain.y = 22.0F + Mth.sin(ageInTicks * 0.20F) * 1.4F;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, int color) {
        bbMain.render(poseStack, vertexConsumer, packedLight, packedOverlay, color);
    }
}
