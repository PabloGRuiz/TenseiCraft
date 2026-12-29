package com.pablo.tenseicraft.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.entities.TomperNpcEntity;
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
 * Modelo articulado de Tomper (sastrera y maestra de magia sanadora/soporte, 128x128).
 * Centrado en X = 0 y con cabeza + gorro, torso + carrete de hilo, brazos y piernas articulados.
 */
public class TomperModel extends EntityModel<TomperNpcEntity> {

    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "tomper"), "main");

    private final ModelPart root;
    private final ModelPart head;
    private final ModelPart gorro;
    private final ModelPart body;
    private final ModelPart hilo;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;

    public TomperModel(ModelPart root) {
        this.root = root.getChild("root");
        this.head = this.root.getChild("head");
        this.gorro = this.head.getChild("gorro");
        this.body = this.root.getChild("body");
        this.hilo = this.body.getChild("hilo");
        this.rightArm = this.root.getChild("right_arm");
        this.leftArm = this.root.getChild("left_arm");
        this.rightLeg = this.root.getChild("right_leg");
        this.leftLeg = this.root.getChild("left_leg");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();

        // Desplazado +2.0F en X para centrar el modelo original (que estaba centrado en X = -2.0F)
        PartDefinition root = partdefinition.addOrReplaceChild("root", CubeListBuilder.create(), PartPose.offset(2.0F, 0.0F, 0.0F));

        // Cabeza + Gorro alfiletero con agujas
        PartDefinition head = root.addOrReplaceChild("head",
                CubeListBuilder.create().texOffs(40, 30).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-2.0F, 0.0F, 0.0F));

        PartDefinition gorro = head.addOrReplaceChild("gorro", CubeListBuilder.create(), PartPose.offset(0.0F, -6.0F, 0.0F));

        gorro.addOrReplaceChild("cube_r1",
                CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-7.0F, -1.0926F, -6.3986F, 14.0F, 3.0F, 14.0F, new CubeDeformation(0.0F))
                        .texOffs(0, 17).addBox(-6.0F, -2.0926F, -5.3986F, 12.0F, 1.0F, 12.0F, new CubeDeformation(0.0F))
                        .texOffs(0, 30).addBox(-5.0F, -3.0926F, -4.3986F, 10.0F, 1.0F, 10.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(0.0F, -1.0F, 0.0F, -0.3054F, 0.0F, 0.0F));

        PartDefinition agujas = gorro.addOrReplaceChild("agujas", CubeListBuilder.create(), PartPose.offset(-1.0F, -2.0F, 1.0F));

        agujas.addOrReplaceChild("cube_r2",
                CubeListBuilder.create().texOffs(32, 61).addBox(-1.0F, -2.6084F, 0.0257F, 1.0F, 3.0F, 1.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(5.0F, 0.0F, 4.0F, -0.5947F, 0.149F, 0.2161F));
        agujas.addOrReplaceChild("cube_r3",
                CubeListBuilder.create().texOffs(56, 25).addBox(0.0F, -2.2772F, -0.8699F, 1.0F, 3.0F, 1.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(1.0F, 0.0F, 4.0F, -0.48F, 0.0F, 0.0F));
        agujas.addOrReplaceChild("cube_r4",
                CubeListBuilder.create().texOffs(60, 25).addBox(-0.0341F, -2.6107F, 0.0086F, 1.0F, 3.0F, 1.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(-2.0F, 0.0F, 2.0F, -0.2956F, -0.0779F, -0.2502F));
        agujas.addOrReplaceChild("cube_r5",
                CubeListBuilder.create().texOffs(32, 57).addBox(0.0F, -2.9058F, -0.7157F, 1.0F, 3.0F, 1.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(3.0F, -1.0F, 1.0F, -0.2618F, 0.0F, 0.0F));
        agujas.addOrReplaceChild("cube_r6",
                CubeListBuilder.create().texOffs(36, 57).addBox(-0.7085F, -3.2592F, -0.7646F, 1.0F, 3.0F, 1.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(5.0F, -2.0F, -2.0F, -0.1289F, 0.0227F, 0.1731F));
        agujas.addOrReplaceChild("cube_r7",
                CubeListBuilder.create().texOffs(52, 25).addBox(0.0F, -4.1988F, -0.7855F, 1.0F, 3.0F, 1.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(0.0F, -1.0F, -1.0F, -0.2182F, 0.0F, 0.0F));
        agujas.addOrReplaceChild("cube_r8",
                CubeListBuilder.create().texOffs(48, 25).addBox(-0.4785F, -3.4823F, -0.7646F, 1.0F, 3.0F, 1.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(-3.0F, -1.0F, -2.0F, -0.1249F, -0.0393F, -0.303F));

        // Torso + Carrete de hilo en la espalda
        PartDefinition body = root.addOrReplaceChild("body",
                CubeListBuilder.create().texOffs(0, 41).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-2.0F, 0.0F, 0.0F));

        PartDefinition hilo = body.addOrReplaceChild("hilo",
                CubeListBuilder.create()
                        .texOffs(14, 57).addBox(-4.0F, -3.0F, -4.0F, 1.0F, 6.0F, 6.0F, new CubeDeformation(0.0F))
                        .texOffs(0, 57).addBox(3.0F, -3.0F, -4.0F, 1.0F, 6.0F, 6.0F, new CubeDeformation(0.0F))
                        .texOffs(48, 17).addBox(-3.0F, -2.0F, -3.0F, 6.0F, 4.0F, 4.0F, new CubeDeformation(0.0F)),
                PartPose.offset(0.0F, 3.0F, 6.0F));

        hilo.addOrReplaceChild("cube_r9",
                CubeListBuilder.create().texOffs(28, 57).addBox(-0.5F, -4.134F, 0.0F, 1.0F, 10.0F, 1.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(0.0F, -1.0F, -1.0F, 0.0F, 0.0F, -0.5236F));

        // Brazos y piernas articulados
        root.addOrReplaceChild("right_arm",
                CubeListBuilder.create().texOffs(56, 46).addBox(-4.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-6.0F, 2.0F, 0.0F));

        root.addOrReplaceChild("left_arm",
                CubeListBuilder.create().texOffs(56, 0).addBox(0.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, new CubeDeformation(0.0F)),
                PartPose.offset(2.0F, 2.0F, 0.0F));

        root.addOrReplaceChild("right_leg",
                CubeListBuilder.create().texOffs(24, 41).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-4.0F, 12.0F, 0.0F));

        root.addOrReplaceChild("left_leg",
                CubeListBuilder.create().texOffs(40, 46).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, new CubeDeformation(0.0F)),
                PartPose.offset(0.0F, 12.0F, 0.0F));

        return LayerDefinition.create(meshdefinition, 128, 128);
    }

    @Override
    public void setupAnim(TomperNpcEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        // Mirada natural de cabeza (arrastra el gorro alfiletero)
        this.head.yRot = Mth.clamp(netHeadYaw, -50.0F, 50.0F) * Mth.DEG_TO_RAD;
        this.head.xRot = Mth.clamp(headPitch, -35.0F, 35.0F) * Mth.DEG_TO_RAD;

        // Caminata humanoide suave
        float walkLeg = Mth.cos(limbSwing * 0.6662F) * 1.15F * limbSwingAmount;
        this.rightLeg.xRot = walkLeg;
        this.leftLeg.xRot = -walkLeg;

        // Balanceo suave de brazos + respiración en reposo
        float breathe = Mth.sin(ageInTicks * 0.08F) * 0.04F;
        this.rightArm.xRot = -walkLeg * 0.7F;
        this.leftArm.xRot = walkLeg * 0.7F;
        this.rightArm.zRot = 0.05F + breathe;
        this.leftArm.zRot = -0.05F - breathe;

        // Micro-balanceo del gorro y levitación suave del carrete-grimorio en su espalda
        this.gorro.zRot = Mth.sin(ageInTicks * 0.07F) * 0.02F;
        this.hilo.y = 3.0F + Mth.sin(ageInTicks * 0.10F) * 0.45F;
        this.hilo.zRot = Mth.sin(ageInTicks * 0.06F) * 0.06F + Mth.cos(limbSwing * 0.6662F) * 0.05F * limbSwingAmount;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, int color) {
        this.root.render(poseStack, vertexConsumer, packedLight, packedOverlay, color);
    }
}
