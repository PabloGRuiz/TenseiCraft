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
 * Modelo 3D de Michi (gato peluche burst cuerpo a cuerpo de Tomper), adaptado de Blockbench a NeoForge 1.21.1.
 */
public class TomperCatModel<T extends TomperBearEntity> extends EntityModel<T> {

    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "tomper_cat"), "main");

    private static final float BASE_BODY_Y = 21.0F;

    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;
    private final ModelPart tailTip;
    private final ModelPart tailBase;

    public TomperCatModel(ModelPart root) {
        this.body = root.getChild("body");
        this.head = this.body.getChild("head");
        this.rightArm = this.body.getChild("brazo_derecho");
        this.leftArm = this.body.getChild("brazo_izquierdo");
        this.rightLeg = this.body.getChild("pierna_derecha");
        this.leftLeg = this.body.getChild("pierna_izquierda");
        ModelPart cuerpo = this.body.getChild("cuerpo");
        this.tailTip = cuerpo.getChild("colita_r1");
        this.tailBase = cuerpo.getChild("colita_r2");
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
                CubeListBuilder.create().texOffs(32, 10).addBox(-3.0F, -1.0F, -1.5F, 3.0F, 9.0F, 3.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-7.0F, -12.0F, 1.5F));

        body.addOrReplaceChild("brazo_izquierdo",
                CubeListBuilder.create().texOffs(0, 37).addBox(0.0F, -1.0F, -1.5F, 3.0F, 9.0F, 3.0F, new CubeDeformation(0.0F)),
                PartPose.offset(1.0F, -12.0F, 1.5F));

        body.addOrReplaceChild("head",
                CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-4.0F, -7.0F, -4.0F, 8.0F, 7.0F, 8.0F, new CubeDeformation(0.0F))
                        .texOffs(40, 30).addBox(-2.0F, -3.0F, -5.0F, 4.0F, 3.0F, 1.0F, new CubeDeformation(0.0F))
                        .texOffs(40, 34).addBox(1.0F, -9.0F, -1.0F, 3.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
                        .texOffs(40, 38).addBox(-4.0F, -9.0F, -1.0F, 3.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-3.0F, -13.0F, 1.0F));

        PartDefinition cuerpo = body.addOrReplaceChild("cuerpo",
                CubeListBuilder.create()
                        .texOffs(0, 15).addBox(-5.0F, -1.0F, -3.0F, 10.0F, 6.0F, 6.0F, new CubeDeformation(0.0F))
                        .texOffs(0, 27).addBox(-4.0F, -5.0F, -2.0F, 8.0F, 6.0F, 4.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-3.0F, -8.0F, 1.0F));

        cuerpo.addOrReplaceChild("colita_r1",
                CubeListBuilder.create().texOffs(26, 37).addBox(-1.0F, -1.0F, 0.0F, 2.0F, 2.0F, 5.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(0.0F, 4.0F, 6.0F, 0.3054F, 0.0F, 0.0F));

        cuerpo.addOrReplaceChild("colita_r2",
                CubeListBuilder.create().texOffs(12, 37).addBox(-1.0F, -1.0F, -1.0F, 2.0F, 2.0F, 5.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(0.0F, 4.0F, 3.0F, 0.0436F, 0.0F, 0.0F));

        body.addOrReplaceChild("pierna_derecha",
                CubeListBuilder.create()
                        .texOffs(24, 27).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 6.0F, 4.0F, new CubeDeformation(0.0F))
                        .texOffs(32, 22).addBox(-2.0F, 4.0F, -4.0F, 4.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-5.0F, -3.0F, 1.0F));

        body.addOrReplaceChild("pierna_izquierda",
                CubeListBuilder.create()
                        .texOffs(32, 0).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 6.0F, 4.0F, new CubeDeformation(0.0F))
                        .texOffs(40, 26).addBox(-2.0F, 4.0F, -4.0F, 4.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)),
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

        // Meneo suave de colita
        float tailSpeed = entity.isFlailing() ? 0.45F : 0.14F;
        float tailWag = Mth.sin(ageInTicks * tailSpeed) * (entity.isFlailing() ? 0.35F : 0.16F);
        this.tailBase.yRot = tailWag;
        this.tailTip.yRot = tailWag * 1.35F;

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

        if (entity.isFlailing()) {
            // Ráfaga cuerpo a cuerpo de Michi: inclinado hacia adelante lanzando zarpazos rápidos
            float swipe = ageInTicks * 1.05F;
            this.rightArm.xRot = -1.75F + Mth.sin(swipe) * 0.75F;
            this.leftArm.xRot = -1.75F - Mth.sin(swipe) * 0.75F;
            this.rightArm.zRot = 0.28F + Mth.cos(swipe) * 0.22F;
            this.leftArm.zRot = -0.28F - Mth.cos(swipe) * 0.22F;

            int punch = entity.getPunchTicks();
            if (punch > 0) {
                float swing = Mth.sin((punch / 10.0F) * (float) Math.PI);
                if (entity.getPunchHand() == 0) {
                    this.rightArm.xRot = -1.0F - swing * 1.45F;
                    this.rightArm.zRot = 0.22F;
                } else {
                    this.leftArm.xRot = -1.0F - swing * 1.45F;
                    this.leftArm.zRot = -0.22F;
                }
            }

            this.body.xRot = 0.22F;
            this.body.zRot = Mth.sin(ageInTicks * 0.85F) * 0.12F;
            this.body.y = BASE_BODY_Y - Mth.abs(Mth.sin(ageInTicks * 0.85F)) * 0.9F;
            this.rightLeg.xRot = Mth.cos(limbSwing * 1.25F) * 1.3F * Math.max(limbSwingAmount, 0.35F);
            this.leftLeg.xRot = -this.rightLeg.xRot;
            return;
        }

        if (entity.isBuffing()) {
            float cheer = Mth.sin(ageInTicks * 0.65F);
            this.body.y = BASE_BODY_Y - Mth.abs(cheer) * 1.3F;
            this.rightArm.xRot = -2.35F + cheer * 0.35F;
            this.leftArm.xRot = -2.35F - cheer * 0.35F;
            this.rightArm.zRot = 0.35F;
            this.leftArm.zRot = -0.35F;
            this.head.zRot = cheer * 0.12F;
            return;
        }

        // Caminata ágil de gatito de peluche con balanceo de brazos y piernas
        float walk = Mth.cos(limbSwing * 0.85F) * 1.0F * limbSwingAmount;
        this.rightLeg.xRot = walk;
        this.leftLeg.xRot = -walk;
        this.rightArm.xRot = -walk * 0.8F;
        this.leftArm.xRot = walk * 0.8F;

        float breathe = Mth.sin(ageInTicks * 0.12F) * 0.04F;
        this.rightArm.zRot = 0.08F + breathe;
        this.leftArm.zRot = -0.08F - breathe;
        this.body.zRot = Mth.sin(limbSwing * 0.85F) * 0.07F * limbSwingAmount;
        this.body.y = BASE_BODY_Y + Mth.sin(ageInTicks * 0.12F) * 0.16F - Mth.abs(Mth.sin(limbSwing * 0.85F)) * 0.45F * limbSwingAmount;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, int color) {
        this.body.render(poseStack, vertexConsumer, packedLight, packedOverlay, color);
    }
}
