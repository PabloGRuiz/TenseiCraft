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

    private static final float BASE_ALL_Y = 17.0F;

    private final ModelPart all;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;
    private final ModelPart head;
    private final ModelPart leftEar;
    private final ModelPart rightEar;

    public TomperRabbitModel(ModelPart root) {
        this.all = root.getChild("all");
        this.rightArm = this.all.getChild("brazo_derecho");
        this.leftArm = this.all.getChild("brazo_izquierdo");
        this.rightLeg = this.all.getChild("pierna_dercha");
        this.head = this.all.getChild("cara");
        this.leftEar = this.head.getChild("oreja_izquierda");
        this.rightEar = this.head.getChild("oreja_derecha");
        this.leftLeg = this.all.getChild("pierna_izquierda");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();

        // Centrado en X = 0 (el torso vive en X = -2.0F dentro de all) y apoyado en Y = 24.0F
        PartDefinition all = partdefinition.addOrReplaceChild("all",
                CubeListBuilder.create(),
                PartPose.offset(2.0F, BASE_ALL_Y, -1.0F));

        // Brazos articulados desde los hombros (mismas coordenadas y UVs que el modelo original)
        all.addOrReplaceChild("brazo_izquierdo",
                CubeListBuilder.create().texOffs(0, 37).addBox(0.0F, -1.0F, -1.5F, 3.0F, 9.0F, 3.0F, new CubeDeformation(0.0F)),
                PartPose.offset(2.0F, -8.0F, 1.5F));

        all.addOrReplaceChild("brazo_derecho",
                CubeListBuilder.create().texOffs(12, 37).addBox(-3.0F, -1.0F, -1.5F, 3.0F, 9.0F, 3.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-6.0F, -8.0F, 1.5F));

        // Piernas con pivote en la cadera (Y = 1.0F, Z = 1.0F) y cada pie unido a su propia pierna
        all.addOrReplaceChild("pierna_dercha",
                CubeListBuilder.create()
                        .texOffs(24, 27).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 6.0F, 4.0F, new CubeDeformation(0.0F))
                        .texOffs(40, 24).addBox(-2.0F, 4.0F, -4.0F, 4.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-4.0F, 1.0F, 1.0F));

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
                        .texOffs(32, 0).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 6.0F, 4.0F, new CubeDeformation(0.0F))
                        .texOffs(34, 37).addBox(-2.0F, 4.0F, -4.0F, 4.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)),
                PartPose.offset(0.0F, 1.0F, 1.0F));

        return LayerDefinition.create(meshdefinition, 64, 64);
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        // Reset base
        this.all.y = BASE_ALL_Y;
        this.all.xRot = 0.0F;
        this.all.zRot = 0.0F;
        this.head.zRot = 0.0F;
        this.rightArm.xRot = 0.0F;
        this.rightArm.yRot = 0.0F;
        this.rightArm.zRot = 0.0F;
        this.leftArm.xRot = 0.0F;
        this.leftArm.yRot = 0.0F;
        this.leftArm.zRot = 0.0F;
        this.rightLeg.xRot = 0.0F;
        this.leftLeg.xRot = 0.0F;

        // Mirada de la cabeza y movimiento de orejitas
        this.head.yRot = Mth.clamp(netHeadYaw, -45.0F, 45.0F) * Mth.DEG_TO_RAD;
        this.head.xRot = Mth.clamp(headPitch, -30.0F, 30.0F) * Mth.DEG_TO_RAD;

        float earSpeed = entity.isBuffing() ? 0.45F : 0.15F;
        float earBob = Mth.sin(ageInTicks * earSpeed) * (entity.isBuffing() ? 0.28F : 0.12F);
        this.leftEar.xRot = earBob;
        this.rightEar.xRot = -earBob;

        if (entity.isTeddySitting()) {
            this.all.y = BASE_ALL_Y + 3.0F;
            this.rightLeg.xRot = -1.25F;
            this.leftLeg.xRot = -1.25F;
            this.rightArm.xRot = -0.35F;
            this.leftArm.xRot = -0.35F;
            this.rightArm.zRot = 0.15F;
            this.leftArm.zRot = -0.15F;
            return;
        }

        if (entity.isBuffing()) {
            // Saltito alegre de Canelita al buffear con bracitos arriba festejando
            float cheer = Mth.sin(ageInTicks * 0.6F);
            this.all.y = BASE_ALL_Y - Mth.abs(cheer) * 3.0F;
            this.rightArm.xRot = -2.35F + cheer * 0.35F;
            this.leftArm.xRot = -2.35F - cheer * 0.35F;
            this.rightArm.zRot = 0.35F;
            this.leftArm.zRot = -0.35F;
            this.head.zRot = cheer * 0.12F;
            return;
        }

        if (entity.isFlailing()) {
            float flailFast = ageInTicks * 0.9F;
            this.rightArm.xRot = -2.4F + Mth.sin(flailFast) * 0.55F;
            this.leftArm.xRot = -2.4F + Mth.cos(flailFast) * 0.55F;
            this.rightArm.zRot = 0.38F;
            this.leftArm.zRot = -0.38F;
            this.all.zRot = Mth.sin(ageInTicks * 0.8F) * 0.12F;
            this.rightLeg.xRot = Mth.cos(limbSwing * 1.15F) * 1.15F * Math.max(limbSwingAmount, 0.3F);
            this.leftLeg.xRot = -this.rightLeg.xRot;
            return;
        }

        // Caminata saltarina de conejita con balanceo de brazos y piernas
        float walk = Mth.cos(limbSwing * 0.8F) * 0.95F * limbSwingAmount;
        this.rightLeg.xRot = walk;
        this.leftLeg.xRot = -walk;
        this.rightArm.xRot = -walk * 0.75F;
        this.leftArm.xRot = walk * 0.75F;

        float breathe = Mth.sin(ageInTicks * 0.11F) * 0.04F;
        this.rightArm.zRot = 0.08F + breathe;
        this.leftArm.zRot = -0.08F - breathe;
        this.all.zRot = Mth.sin(limbSwing * 0.8F) * 0.08F * limbSwingAmount;
        this.all.y = BASE_ALL_Y + Mth.sin(ageInTicks * 0.11F) * 0.16F - Mth.abs(Mth.sin(limbSwing * 0.8F)) * 0.6F * limbSwingAmount;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, int color) {
        this.all.render(poseStack, vertexConsumer, packedLight, packedOverlay, color);
    }
}
