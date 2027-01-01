package com.pablo.tenseicraft.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.entities.TomperBearEntity;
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

/**
 * Modelo 3D de Canelita (conejo peluche buffer de Tomper), adaptado de Blockbench a NeoForge 1.21.1.
 */
public class TomperRabbitModel<T extends TomperBearEntity> extends EntityModel<T> {

    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "tomper_rabbit"), "main");

    private final ModelPart all;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;
    private final ModelPart head;
    private final ModelPart leftEar;
    private final ModelPart rightEar;

    public TomperRabbitModel(ModelPart root) {
        this.all = root.getChild("all");
        this.rightLeg = this.all.getChild("pierna_dercha");
        this.head = this.all.getChild("cara");
        this.leftEar = this.head.getChild("oreja_izquierda");
        this.rightEar = this.head.getChild("oreja_derecha");
        this.leftLeg = this.all.getChild("pierna_izquierda");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();

        PartDefinition all = partdefinition.addOrReplaceChild("all",
                CubeListBuilder.create()
                        .texOffs(0, 37).addBox(2.0F, -9.0F, 0.0F, 3.0F, 9.0F, 3.0F, new CubeDeformation(0.0F))
                        .texOffs(12, 37).addBox(-9.0F, -9.0F, 0.0F, 3.0F, 9.0F, 3.0F, new CubeDeformation(0.0F)),
                PartPose.offset(0.0F, 17.0F, -1.0F));

        all.addOrReplaceChild("pierna_dercha",
                CubeListBuilder.create()
                        .texOffs(32, 0).addBox(-2.0F, 1.0F, -1.0F, 4.0F, 6.0F, 4.0F, new CubeDeformation(0.0F))
                        .texOffs(40, 24).addBox(-6.0F, 5.0F, -3.0F, 4.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)),
                PartPose.offset(0.0F, 0.0F, 0.0F));

        all.addOrReplaceChild("cuerpo",
                CubeListBuilder.create()
                        .texOffs(42, 18).addBox(-1.0F, -1.0F, -1.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
                        .texOffs(0, 27).addBox(-4.0F, -9.0F, -5.0F, 8.0F, 6.0F, 4.0F, new CubeDeformation(0.0F))
                        .texOffs(0, 15).addBox(-5.0F, -5.0F, -6.0F, 10.0F, 6.0F, 6.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-2.0F, 0.0F, 4.0F));

        PartDefinition cara = all.addOrReplaceChild("cara",
                CubeListBuilder.create()
                        .texOffs(34, 41).addBox(-2.0F, -2.0F, -1.0F, 4.0F, 3.0F, 1.0F, new CubeDeformation(0.0F))
                        .texOffs(0, 0).addBox(-4.0F, -6.0F, 0.0F, 8.0F, 7.0F, 8.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-2.0F, -10.0F, -3.0F));

        PartDefinition orejaIzq = cara.addOrReplaceChild("oreja_izquierda",
                CubeListBuilder.create()
                        .texOffs(32, 18).addBox(0.0F, -4.0F, -1.0F, 3.0F, 4.0F, 2.0F, new CubeDeformation(0.0F)),
                PartPose.offset(1.0F, -6.0F, 4.0F));

        orejaIzq.addOrReplaceChild("oreja_izquierda_arriba_r1",
                CubeListBuilder.create()
                        .texOffs(32, 10).addBox(-1.0F, -2.0F, -4.0F, 3.0F, 2.0F, 6.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(1.0F, -4.0F, -1.0F, -0.2618F, 0.0F, 0.0F));

        cara.addOrReplaceChild("oreja_derecha",
                CubeListBuilder.create()
                        .texOffs(24, 37).addBox(-3.0F, -4.0F, -1.0F, 3.0F, 4.0F, 2.0F, new CubeDeformation(0.0F))
                        .texOffs(40, 28).addBox(-3.0F, -8.0F, -1.0F, 3.0F, 4.0F, 2.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-1.0F, -6.0F, 4.0F));

        all.addOrReplaceChild("pierna_izquierda",
                CubeListBuilder.create()
                        .texOffs(34, 37).addBox(-1.0F, -1.0F, -2.0F, 4.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
                        .texOffs(24, 27).addBox(-5.0F, -5.0F, 0.0F, 4.0F, 6.0F, 4.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-1.0F, 6.0F, -1.0F));

        return LayerDefinition.create(meshdefinition, 64, 64);
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        this.head.yRot = netHeadYaw * Mth.DEG_TO_RAD * 0.6F;
        this.head.xRot = headPitch * Mth.DEG_TO_RAD * 0.5F;

        float walk = Mth.cos(limbSwing * 0.8F) * 0.6F * limbSwingAmount;
        this.rightLeg.xRot = walk;
        this.leftLeg.xRot = -walk;

        float earBob = Mth.sin(ageInTicks * 0.15F) * 0.12F;
        this.leftEar.xRot = earBob;
        this.rightEar.xRot = -earBob;

        // Saltito alegre al buffear
        float hop = entity.isBuffing() ? Math.abs(Mth.sin(ageInTicks * 0.6F)) * 3.0F : 0.0F;
        this.all.y = 17.0F - hop;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, int color) {
        this.all.render(poseStack, vertexConsumer, packedLight, packedOverlay, color);
    }
}
