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
 * Modelo 3D de Kermit (rana peluche sanadora de Tomper), adaptado de Blockbench a NeoForge 1.21.1.
 */
public class TomperFrogModel<T extends TomperBearEntity> extends EntityModel<T> {

    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "tomper_frog"), "main");

    private static final float BASE_BODY_Y = 21.0F;

    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;

    public TomperFrogModel(ModelPart root) {
        this.body = root.getChild("body");
        this.head = this.body.getChild("head");
        this.rightArm = this.body.getChild("brazo_derecho");
        this.leftArm = this.body.getChild("brazo_izquierdo");
        this.rightLeg = this.body.getChild("pierna_derecha");
        this.leftLeg = this.body.getChild("pierna_izquierda");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();

        // Centrado en X = 0 y apoyado en Y = 24.0F (mismo patrón que TomperBearModel)
        PartDefinition body = partdefinition.addOrReplaceChild("body",
                CubeListBuilder.create(),
                PartPose.offset(3.0F, BASE_BODY_Y, -1.0F));

        // Brazos articulados desde los hombros (mismas coordenadas y UVs que el modelo original)
        body.addOrReplaceChild("brazo_derecho",
                CubeListBuilder.create().texOffs(24, 32).addBox(-3.0F, -1.0F, -1.5F, 3.0F, 9.0F, 3.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-7.0F, -12.0F, 1.5F));

        body.addOrReplaceChild("brazo_izquierdo",
                CubeListBuilder.create().texOffs(0, 35).addBox(0.0F, -1.0F, -1.5F, 3.0F, 9.0F, 3.0F, new CubeDeformation(0.0F)),
                PartPose.offset(1.0F, -12.0F, 1.5F));

        body.addOrReplaceChild("head",
                CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-4.0F, -5.0F, -4.0F, 8.0F, 5.0F, 8.0F, new CubeDeformation(0.0F))
                        .texOffs(32, 20).addBox(-2.0F, -7.0F, -4.0F, 4.0F, 2.0F, 3.0F, new CubeDeformation(0.0F))
                        .texOffs(24, 25).addBox(-4.0F, -7.0F, -1.0F, 8.0F, 2.0F, 5.0F, new CubeDeformation(0.0F))
                        .texOffs(36, 36).addBox(2.0F, -8.0F, -3.0F, 3.0F, 3.0F, 2.0F, new CubeDeformation(0.0F))
                        .texOffs(12, 39).addBox(-5.0F, -8.0F, -3.0F, 3.0F, 3.0F, 2.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-3.0F, -13.0F, 1.0F));

        body.addOrReplaceChild("cuerpo",
                CubeListBuilder.create()
                        .texOffs(0, 13).addBox(-5.0F, -1.0F, -3.0F, 10.0F, 6.0F, 6.0F, new CubeDeformation(0.0F))
                        .texOffs(0, 25).addBox(-4.0F, -5.0F, -2.0F, 8.0F, 6.0F, 4.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-3.0F, -8.0F, 1.0F));

        body.addOrReplaceChild("pierna_derecha",
                CubeListBuilder.create()
                        .texOffs(32, 0).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 6.0F, 4.0F, new CubeDeformation(0.0F))
                        .texOffs(12, 35).addBox(-2.0F, 4.0F, -4.0F, 4.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-5.0F, -3.0F, 1.0F));

        body.addOrReplaceChild("pierna_izquierda",
                CubeListBuilder.create()
                        .texOffs(32, 10).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 6.0F, 4.0F, new CubeDeformation(0.0F))
                        .texOffs(36, 32).addBox(-2.0F, 4.0F, -4.0F, 4.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-1.0F, -3.0F, 1.0F));

        return LayerDefinition.create(meshdefinition, 64, 64);
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        // Reset base
        this.body.y = BASE_BODY_Y;
        this.body.xRot = 0.0F;
        this.body.zRot = 0.0F;
        this.head.zRot = 0.0F;
        this.rightArm.xRot = 0.0F;
        this.rightArm.yRot = 0.0F;
        this.rightArm.zRot = 0.0F;
        this.leftArm.xRot = 0.0F;
        this.leftArm.yRot = 0.0F;
        this.leftArm.zRot = 0.0F;
        this.rightLeg.xRot = 0.0F;
        this.leftLeg.xRot = 0.0F;

        // Mirada de la cabeza
        this.head.yRot = Mth.clamp(netHeadYaw, -45.0F, 45.0F) * Mth.DEG_TO_RAD;
        this.head.xRot = Mth.clamp(headPitch, -30.0F, 30.0F) * Mth.DEG_TO_RAD;

        if (entity.isTeddySitting()) {
            this.body.y = BASE_BODY_Y + 3.0F;
            this.rightLeg.xRot = -1.25F;
            this.leftLeg.xRot = -1.25F;
            this.rightArm.xRot = -0.35F;
            this.leftArm.xRot = -0.35F;
            this.rightArm.zRot = 0.15F;
            this.leftArm.zRot = -0.15F;
            return;
        }

        if (entity.isBuffing()) {
            // Salto alegre de ranita sanadora con brazos en alto invocando curación
            float cheer = Mth.sin(ageInTicks * 0.55F);
            this.body.y = BASE_BODY_Y - Mth.abs(cheer) * 2.5F;
            this.rightArm.xRot = -2.4F + cheer * 0.3F;
            this.leftArm.xRot = -2.4F - cheer * 0.3F;
            this.rightArm.zRot = 0.42F;
            this.leftArm.zRot = -0.42F;
            this.head.zRot = cheer * 0.12F;
            return;
        }

        if (entity.isFlailing()) {
            float flailFast = ageInTicks * 0.9F;
            this.rightArm.xRot = -2.4F + Mth.sin(flailFast) * 0.55F;
            this.leftArm.xRot = -2.4F + Mth.cos(flailFast) * 0.55F;
            this.rightArm.zRot = 0.4F;
            this.leftArm.zRot = -0.4F;
            this.body.zRot = Mth.sin(ageInTicks * 0.8F) * 0.12F;
            this.rightLeg.xRot = Mth.cos(limbSwing * 1.1F) * 1.1F * Math.max(limbSwingAmount, 0.3F);
            this.leftLeg.xRot = -this.rightLeg.xRot;
            return;
        }

        // Caminata de ranita de peluche con balanceo de brazos y piernas
        float walk = Mth.cos(limbSwing * 0.8F) * 0.95F * limbSwingAmount;
        this.rightLeg.xRot = walk;
        this.leftLeg.xRot = -walk;
        this.rightArm.xRot = -walk * 0.75F;
        this.leftArm.xRot = walk * 0.75F;

        float breathe = Mth.sin(ageInTicks * 0.10F) * 0.04F;
        this.rightArm.zRot = 0.09F + breathe;
        this.leftArm.zRot = -0.09F - breathe;
        this.body.zRot = Mth.sin(limbSwing * 0.8F) * 0.08F * limbSwingAmount;
        this.body.y = BASE_BODY_Y + Mth.sin(ageInTicks * 0.10F) * 0.18F - Mth.abs(Mth.sin(limbSwing * 0.8F)) * 0.55F * limbSwingAmount;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, int color) {
        this.body.render(poseStack, vertexConsumer, packedLight, packedOverlay, color);
    }
}
