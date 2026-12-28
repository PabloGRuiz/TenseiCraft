package com.pablo.tenseicraft.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.entities.ShadowFrogBossEntity;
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
 * Modelo personalizado de la Ranita Errante / Rana Sombría (128x128) compatible con cualquier Mob
 * (NPC Ranita Errante, Jefe Rana Sombría e invocación Sapo Abismal).
 */
public class ShadowFrogModel<T extends Mob> extends EntityModel<T> {

    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "shadow_frog"), "main");

    private static final float BASE_ALL_Y = 13.0F;

    private final ModelPart all;
    private final ModelPart rightArm;
    private final ModelPart rightHand;
    private final ModelPart leftArm;
    private final ModelPart leftHand;
    private final ModelPart head;
    private final ModelPart bufanda;
    private final ModelPart leftLeg;
    private final ModelPart rightLeg;

    public ShadowFrogModel(ModelPart root) {
        this.all = root.getChild("all");
        this.rightArm = this.all.getChild("right_arm");
        this.rightHand = this.rightArm.getChild("bone3");
        this.leftArm = this.all.getChild("left_arm");
        this.leftHand = this.leftArm.getChild("bone2");
        this.head = this.all.getChild("head");
        this.bufanda = this.all.getChild("bufanda");
        this.leftLeg = this.all.getChild("left_leg");
        this.rightLeg = this.all.getChild("right_leg");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();

        // Desplazado a Y = 13.0F (desde 6.0F) para que patas y manos apoyen exactamente en el suelo (Y = 24.0F)
        PartDefinition all = partdefinition.addOrReplaceChild("all", CubeListBuilder.create(), PartPose.offset(0.0F, BASE_ALL_Y, 0.0F));

        all.addOrReplaceChild("body_r1",
                CubeListBuilder.create().texOffs(0, 23).addBox(-3.7753F, -6.2929F, -6.0F, 8.0F, 12.0F, 12.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(0.0F, 3.0F, 2.0F, 1.5708F, 1.309F, 1.5708F));

        PartDefinition rightArm = all.addOrReplaceChild("right_arm",
                CubeListBuilder.create()
                        .texOffs(60, 56).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 5.0F, 2.0F, new CubeDeformation(0.0F))
                        .texOffs(32, 56).addBox(-1.0F, 5.0F, -1.0F, 2.0F, 6.0F, 2.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-6.0F, 0.0F, -3.0F));

        PartDefinition bone3 = rightArm.addOrReplaceChild("bone3", CubeListBuilder.create(), PartPose.offset(0.0F, 11.0F, 0.0F));

        bone3.addOrReplaceChild("cube_r1",
                CubeListBuilder.create().texOffs(50, 61).addBox(-0.3244F, 0.0F, -3.2627F, 1.0F, 0.0F, 4.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.829F, 0.0F));

        bone3.addOrReplaceChild("cube_r2",
                CubeListBuilder.create().texOffs(0, 63).addBox(-0.4617F, 0.0F, -2.887F, 1.0F, 0.0F, 3.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, -0.48F, 0.0F));

        bone3.addOrReplaceChild("cube_r3",
                CubeListBuilder.create().texOffs(8, 63).addBox(-0.0937F, 0.0F, -0.4226F, 3.0F, 0.0F, 1.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, -0.4363F, 0.0F));

        PartDefinition leftArm = all.addOrReplaceChild("left_arm",
                CubeListBuilder.create()
                        .texOffs(60, 42).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 5.0F, 2.0F, new CubeDeformation(0.0F))
                        .texOffs(56, 10).addBox(-1.0F, 5.0F, -1.0F, 2.0F, 6.0F, 2.0F, new CubeDeformation(0.0F)),
                PartPose.offset(6.0F, 0.0F, -3.0F));

        PartDefinition bone2 = leftArm.addOrReplaceChild("bone2", CubeListBuilder.create(), PartPose.offset(0.0F, 11.0F, 0.0F));

        bone2.addOrReplaceChild("cube_r4",
                CubeListBuilder.create().texOffs(32, 51).addBox(-2.9063F, 0.0F, -0.4226F, 3.0F, 0.0F, 1.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.4363F, 0.0F));

        bone2.addOrReplaceChild("cube_r5",
                CubeListBuilder.create().texOffs(40, 61).addBox(-0.6756F, 0.0F, -3.2627F, 1.0F, 0.0F, 4.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, -0.829F, 0.0F));

        bone2.addOrReplaceChild("cube_r6",
                CubeListBuilder.create().texOffs(60, 49).addBox(-0.5383F, 0.0F, -2.887F, 1.0F, 0.0F, 3.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.48F, 0.0F));

        PartDefinition head = all.addOrReplaceChild("head", CubeListBuilder.create(), PartPose.offset(0.0F, 0.0F, 0.0F));

        head.addOrReplaceChild("cube_r7",
                CubeListBuilder.create().texOffs(40, 42).addBox(-3.0F, -5.0F, -3.0F, 5.0F, 5.0F, 5.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(-5.0F, -7.0F, -2.0F, 0.0F, 1.5708F, 0.0F));

        head.addOrReplaceChild("cube_r8",
                CubeListBuilder.create().texOffs(40, 32).addBox(-2.0F, -5.0F, -2.0F, 5.0F, 5.0F, 5.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(5.0F, -7.0F, -1.0F, 0.0F, 1.5708F, 0.0F));

        head.addOrReplaceChild("cube_r9",
                CubeListBuilder.create().texOffs(40, 23).addBox(-4.0F, -3.0F, -3.0F, 8.0F, 3.0F, 6.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(0.0F, -7.0F, -1.0F, 0.0F, 1.5708F, 0.0F));

        head.addOrReplaceChild("cube_r10",
                CubeListBuilder.create().texOffs(0, 0).addBox(-5.0F, -5.0F, -9.0F, 10.0F, 5.0F, 18.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(0.0F, -2.0F, 0.0F, 0.0F, 1.5708F, 0.0F));

        PartDefinition bufanda = all.addOrReplaceChild("bufanda", CubeListBuilder.create(), PartPose.offset(0.0F, -1.0F, 1.0F));

        bufanda.addOrReplaceChild("cube_r11",
                CubeListBuilder.create().texOffs(0, 47).addBox(-5.0F, -1.0F, -2.0F, 8.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(-6.0F, 0.0F, -1.0F, 0.0F, 1.5708F, 0.0F));

        bufanda.addOrReplaceChild("cube_r12",
                CubeListBuilder.create().texOffs(0, 58).addBox(-1.0F, -1.0F, -2.0F, 2.0F, 2.0F, 3.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(-4.0F, 0.0F, -5.0F, 0.0F, 1.5708F, 0.0F));

        bufanda.addOrReplaceChild("cube_r13",
                CubeListBuilder.create().texOffs(60, 37).addBox(-1.0F, -1.0F, -2.0F, 2.0F, 2.0F, 3.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(-1.0F, 0.0F, -5.0F, 0.0F, 1.5708F, 0.0F));

        bufanda.addOrReplaceChild("cube_r14",
                CubeListBuilder.create().texOffs(20, 58).addBox(0.0F, -1.0F, -2.0F, 2.0F, 2.0F, 3.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(2.0F, 0.0F, -4.0F, 0.0F, 1.5708F, 0.0F));

        bufanda.addOrReplaceChild("cube_r15",
                CubeListBuilder.create().texOffs(50, 56).addBox(0.0F, -1.0F, -2.0F, 2.0F, 2.0F, 3.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(5.0F, 0.0F, -4.0F, 0.0F, 1.5708F, 0.0F));

        bufanda.addOrReplaceChild("cube_r16",
                CubeListBuilder.create().texOffs(20, 47).addBox(-4.0F, -1.0F, 0.0F, 8.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(6.0F, 0.0F, 0.0F, 0.0F, 1.5708F, 0.0F));

        bufanda.addOrReplaceChild("cube_r17",
                CubeListBuilder.create().texOffs(10, 58).addBox(-2.0F, -1.0F, -1.0F, 2.0F, 2.0F, 3.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(4.0F, 0.0F, 3.0F, 0.0F, 1.5708F, 0.0F));

        bufanda.addOrReplaceChild("cube_r18",
                CubeListBuilder.create().texOffs(40, 56).addBox(-2.0F, -1.0F, -2.0F, 2.0F, 2.0F, 3.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(2.0F, 0.0F, 3.0F, 0.0F, 1.5708F, 0.0F));

        bufanda.addOrReplaceChild("cube_r19",
                CubeListBuilder.create().texOffs(60, 32).addBox(-2.0F, -1.0F, -2.0F, 2.0F, 2.0F, 3.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(-1.0F, 0.0F, 3.0F, 0.0F, 1.5708F, 0.0F));

        bufanda.addOrReplaceChild("cube_r20",
                CubeListBuilder.create().texOffs(56, 18).addBox(-2.0F, -1.0F, -1.0F, 2.0F, 2.0F, 3.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(-5.0F, 0.0F, 3.0F, 0.0F, 1.5708F, 0.0F));

        PartDefinition leftLeg = all.addOrReplaceChild("left_leg",
                CubeListBuilder.create()
                        .texOffs(16, 63).addBox(-1.0F, 5.0F, -4.0F, 1.0F, 0.0F, 2.0F, new CubeDeformation(0.0F))
                        .texOffs(60, 63).addBox(1.0F, 5.0F, -4.0F, 1.0F, 0.0F, 2.0F, new CubeDeformation(0.0F))
                        .texOffs(64, 10).addBox(3.0F, 5.0F, -4.0F, 1.0F, 0.0F, 2.0F, new CubeDeformation(0.0F))
                        .texOffs(50, 52).addBox(-1.0F, 5.0F, -2.0F, 5.0F, 0.0F, 4.0F, new CubeDeformation(0.0F)),
                PartPose.offset(6.0F, 6.0F, 3.0F));

        leftLeg.addOrReplaceChild("cube_r21",
                CubeListBuilder.create().texOffs(56, 0).addBox(-1.0F, 0.0F, -2.0F, 3.0F, 2.0F, 3.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(2.0F, 3.0F, 2.0F, 0.0F, 1.5708F, 0.0F));

        leftLeg.addOrReplaceChild("cube_r22",
                CubeListBuilder.create().texOffs(0, 51).addBox(-3.0F, -2.0F, 0.0F, 5.0F, 4.0F, 3.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(0.0F, 1.0F, 0.0F, 0.0F, 1.5708F, 0.0F));

        PartDefinition rightLeg = all.addOrReplaceChild("right_leg",
                CubeListBuilder.create()
                        .texOffs(32, 52).addBox(-3.0F, 4.0F, -3.0F, 5.0F, 0.0F, 4.0F, new CubeDeformation(0.0F))
                        .texOffs(22, 63).addBox(1.0F, 4.0F, -5.0F, 1.0F, 0.0F, 2.0F, new CubeDeformation(0.0F))
                        .texOffs(8, 64).addBox(-1.0F, 4.0F, -5.0F, 1.0F, 0.0F, 2.0F, new CubeDeformation(0.0F))
                        .texOffs(64, 12).addBox(-3.0F, 4.0F, -5.0F, 1.0F, 0.0F, 2.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-7.0F, 7.0F, 4.0F));

        rightLeg.addOrReplaceChild("cube_r23",
                CubeListBuilder.create().texOffs(56, 5).addBox(-1.0F, 0.0F, -2.0F, 3.0F, 2.0F, 3.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(-1.0F, 2.0F, 0.0F, 0.0F, -1.5708F, 0.0F));

        rightLeg.addOrReplaceChild("cube_r24",
                CubeListBuilder.create().texOffs(16, 51).addBox(-3.0F, -2.0F, 0.0F, 5.0F, 4.0F, 3.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(1.0F, 0.0F, 0.0F, 0.0F, -1.5708F, 0.0F));

        return LayerDefinition.create(meshdefinition, 128, 128);
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        // Reset base transforms
        this.all.y = BASE_ALL_Y;
        this.all.xRot = 0.0F;
        this.all.zRot = 0.0F;
        this.leftArm.zRot = 0.0F;
        this.rightArm.zRot = 0.0F;
        this.leftHand.xRot = 0.0F;
        this.rightHand.xRot = 0.0F;

        // Respiración suave en reposo
        float breathe = Mth.sin(ageInTicks * 0.12F) * 0.035F;
        this.all.y += Mth.sin(ageInTicks * 0.12F) * 0.22F;

        // Mirada de la cabeza
        this.head.yRot = Mth.clamp(netHeadYaw, -45.0F, 45.0F) * Mth.DEG_TO_RAD * 0.55F;
        this.head.xRot = Mth.clamp(headPitch, -30.0F, 30.0F) * Mth.DEG_TO_RAD * 0.45F + breathe;

        // Movimiento suave de la bufanda
        this.bufanda.xRot = breathe * 0.8F;
        this.bufanda.zRot = Mth.cos(ageInTicks * 0.09F) * 0.03F;

        // Caminata / saltito al desplazarse
        float walk = Mth.cos(limbSwing * 0.8F) * 0.65F * limbSwingAmount;
        float hopBounce = Mth.abs(Mth.sin(limbSwing * 0.8F)) * 0.9F * limbSwingAmount;
        this.all.y -= hopBounce;

        this.leftLeg.xRot = walk;
        this.rightLeg.xRot = -walk;
        this.leftArm.xRot = -walk * 0.55F;
        this.rightArm.xRot = walk * 0.55F;
        this.leftHand.xRot = -this.leftArm.xRot * 0.5F;
        this.rightHand.xRot = -this.rightArm.xRot * 0.5F;

        // Estados especiales del jefe Rana Sombría
        int bossAction = (entity instanceof ShadowFrogBossEntity boss) ? boss.getAction() : ShadowFrogBossEntity.ACTION_NONE;

        if (bossAction == ShadowFrogBossEntity.ACTION_LEAP_CHARGE) {
            // Agachada cargando el salto sísmico con ligero temblor
            float tremor = Mth.sin(ageInTicks * 1.8F) * 0.04F;
            this.all.y = BASE_ALL_Y + 1.8F;
            this.all.xRot = 0.16F;
            this.all.zRot = tremor;
            this.leftLeg.xRot = -0.45F;
            this.rightLeg.xRot = -0.45F;
            this.leftArm.xRot = -0.25F;
            this.rightArm.xRot = -0.25F;
            this.leftArm.zRot = -0.18F;
            this.rightArm.zRot = 0.18F;
        } else if (bossAction == ShadowFrogBossEntity.ACTION_AIRBORNE || !entity.onGround()) {
            // Salto en el aire: cuerpo inclinado, patas traseras extendidas atrás, brazos adelante
            this.all.xRot = -0.22F;
            this.leftLeg.xRot = 0.72F;
            this.rightLeg.xRot = 0.72F;
            this.leftArm.xRot = -0.38F;
            this.rightArm.xRot = -0.38F;
            this.leftHand.xRot = 0.25F;
            this.rightHand.xRot = 0.25F;
            this.bufanda.xRot = 0.22F;
        } else if (bossAction == ShadowFrogBossEntity.ACTION_TONGUE) {
            // Lengüetazo sombrío: se yergue levemente y abre brazos
            this.all.xRot = -0.14F;
            this.head.xRot -= 0.22F;
            this.leftArm.xRot = -0.3F;
            this.rightArm.xRot = -0.3F;
            this.leftArm.zRot = -0.22F;
            this.rightArm.zRot = 0.22F;
            this.bufanda.xRot = 0.12F;
        }
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, int color) {
        this.all.render(poseStack, vertexConsumer, packedLight, packedOverlay, color);
    }
}
