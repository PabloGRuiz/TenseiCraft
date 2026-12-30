package com.pablo.tenseicraft.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.entities.TeddyAnimated;
import net.minecraft.world.entity.LivingEntity;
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
 * Modelo articulado del Osito compañero de Tomper (64x64).
 * - Centrado en X = 0 y apoyado en Y = 24.0F.
 * - Brazos separados en sus hombros para poder levantarlos y agitarlos frenéticamente al correr a pelear.
 */
public class TomperBearModel<T extends LivingEntity & TeddyAnimated> extends EntityModel<T> {

    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "tomper_bear"), "main");

    private static final float BASE_BODY_Y = 21.0F;

    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart bufanda;
    private final ModelPart cuerpo;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;

    public TomperBearModel(ModelPart root) {
        this.body = root.getChild("body");
        this.head = this.body.getChild("head");
        this.bufanda = this.body.getChild("bufanda");
        this.cuerpo = this.body.getChild("cuerpo");
        this.rightArm = this.body.getChild("brazo_derecho");
        this.leftArm = this.body.getChild("brazo_izquierdo");
        this.rightLeg = this.body.getChild("pierna_derecha");
        this.leftLeg = this.body.getChild("pierna_izquierda");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();

        // Desplazado de (1, 12, -1) a (3, 21, -1) para centrar en X = 0 y apoyar los pies exactamente en Y = 24
        PartDefinition body = partdefinition.addOrReplaceChild("body",
                CubeListBuilder.create()
                        .texOffs(24, 35).addBox(-4.0F, -5.0F, 3.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)),
                PartPose.offset(3.0F, BASE_BODY_Y, -1.0F));

        // Brazos articulados desde los hombros (mismas coordenadas y UVs que el modelo original)
        body.addOrReplaceChild("brazo_derecho",
                CubeListBuilder.create().texOffs(0, 35).addBox(-3.0F, -1.0F, -1.5F, 3.0F, 9.0F, 3.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-7.0F, -12.0F, 1.5F));

        body.addOrReplaceChild("brazo_izquierdo",
                CubeListBuilder.create().texOffs(32, 30).addBox(0.0F, -1.0F, -1.5F, 3.0F, 9.0F, 3.0F, new CubeDeformation(0.0F)),
                PartPose.offset(1.0F, -12.0F, 1.5F));

        body.addOrReplaceChild("head",
                CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-4.0F, -7.0F, -4.0F, 8.0F, 7.0F, 8.0F, new CubeDeformation(0.0F))
                        .texOffs(12, 43).addBox(-2.0F, -3.0F, -5.0F, 4.0F, 3.0F, 1.0F, new CubeDeformation(0.0F))
                        .texOffs(24, 42).addBox(3.0F, -9.0F, -1.0F, 3.0F, 3.0F, 2.0F, new CubeDeformation(0.0F))
                        .texOffs(34, 42).addBox(-6.0F, -9.0F, -1.0F, 3.0F, 3.0F, 2.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-3.0F, -13.0F, 1.0F));

        PartDefinition bufanda = body.addOrReplaceChild("bufanda",
                CubeListBuilder.create().texOffs(0, 27).addBox(-6.0F, -1.0F, -3.0F, 10.0F, 2.0F, 6.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-2.0F, -12.0F, 1.0F));

        bufanda.addOrReplaceChild("cube_r1",
                CubeListBuilder.create().texOffs(44, 30).addBox(-1.0F, 0.9763F, -0.7836F, 2.0F, 3.0F, 1.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(1.0F, 0.0F, -2.0F, -0.2182F, 0.0F, 0.0F));

        body.addOrReplaceChild("cuerpo",
                CubeListBuilder.create()
                        .texOffs(0, 15).addBox(-5.0F, -1.0F, -3.0F, 10.0F, 6.0F, 6.0F, new CubeDeformation(0.0F))
                        .texOffs(32, 0).addBox(-4.0F, -5.0F, -2.0F, 8.0F, 6.0F, 4.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-3.0F, -8.0F, 1.0F));

        body.addOrReplaceChild("pierna_derecha",
                CubeListBuilder.create()
                        .texOffs(32, 10).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 6.0F, 4.0F, new CubeDeformation(0.0F))
                        .texOffs(12, 39).addBox(-2.0F, 4.0F, -4.0F, 4.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-5.0F, -3.0F, 1.0F));

        body.addOrReplaceChild("pierna_izquierda",
                CubeListBuilder.create()
                        .texOffs(32, 20).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 6.0F, 4.0F, new CubeDeformation(0.0F))
                        .texOffs(12, 35).addBox(-2.0F, 4.0F, -4.0F, 4.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-1.0F, -3.0F, 1.0F));

        return LayerDefinition.create(meshdefinition, 64, 64);
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        // Reset base
        this.body.y = BASE_BODY_Y;
        this.body.xRot = 0.0F;
        this.body.zRot = 0.0F;
        this.cuerpo.xRot = 0.0F;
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

        // Vaivén suave de bufanda
        this.bufanda.zRot = Mth.sin(ageInTicks * 0.12F) * 0.04F;

        if (entity.isTeddySitting()) {
            // Sentadito descansando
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
            // MODO PELEA CHISTOSO: corre con los brazos levantados agitándolos para todos lados!
            float flailFast = ageInTicks * 0.95F;
            float flailSide = ageInTicks * 1.15F;

            // Brazos bien levantados y revoleándose frenéticamente en X y Z
            this.rightArm.xRot = -2.65F + Mth.sin(flailFast) * 0.65F;
            this.leftArm.xRot = -2.65F + Mth.cos(flailFast) * 0.65F;
            this.rightArm.zRot = 0.42F + Mth.sin(flailSide) * 0.52F;
            this.leftArm.zRot = -0.42F + Mth.cos(flailSide) * 0.52F;

            // Si acaba de meter un golpe, remata con manotazos alternados hacia adelante
            int punch = entity.getPunchTicks();
            if (punch > 0) {
                float swing = Mth.sin((punch / 10.0F) * (float) Math.PI);
                if (entity.getPunchHand() == 0) {
                    this.rightArm.xRot = -1.1F - swing * 1.4F;
                    this.rightArm.zRot = 0.2F;
                } else {
                    this.leftArm.xRot = -1.1F - swing * 1.4F;
                    this.leftArm.zRot = -0.2F;
                }
            }

            // Tambaleo cómico de cuerpo + pasitos rapidísimos
            this.body.xRot = 0.12F;
            this.body.zRot = Mth.sin(ageInTicks * 0.85F) * 0.14F;
            this.body.y = BASE_BODY_Y - Mth.abs(Mth.sin(ageInTicks * 0.85F)) * 0.9F;
            this.rightLeg.xRot = Mth.cos(limbSwing * 1.25F) * 1.35F * Math.max(limbSwingAmount, 0.35F);
            this.leftLeg.xRot = -this.rightLeg.xRot;
            this.bufanda.zRot = -this.body.zRot * 1.2F;
            return;
        }

        if (entity.isBuffing()) {
            // Animación tierna al tirar buffo de maná o mini escudo: saltito y bracitos arriba festejando
            float cheer = Mth.sin(ageInTicks * 0.65F);
            this.body.y = BASE_BODY_Y - Mth.abs(cheer) * 1.3F;
            this.rightArm.xRot = -2.35F + cheer * 0.35F;
            this.leftArm.xRot = -2.35F - cheer * 0.35F;
            this.rightArm.zRot = 0.35F;
            this.leftArm.zRot = -0.35F;
            this.head.zRot = cheer * 0.12F;
            return;
        }

        // Caminata tierna de osito de peluche
        this.head.zRot = 0.0F;
        float walk = Mth.cos(limbSwing * 0.75F) * 1.05F * limbSwingAmount;
        this.rightLeg.xRot = walk;
        this.leftLeg.xRot = -walk;
        this.rightArm.xRot = -walk * 0.75F;
        this.leftArm.xRot = walk * 0.75F;

        // Balanceo adorable lado a lado al caminar + respiración en reposo
        float breathe = Mth.sin(ageInTicks * 0.10F) * 0.04F;
        this.rightArm.zRot = 0.08F + breathe;
        this.leftArm.zRot = -0.08F - breathe;
        this.body.zRot = Mth.sin(limbSwing * 0.75F) * 0.08F * limbSwingAmount;
        this.body.y = BASE_BODY_Y + Mth.sin(ageInTicks * 0.10F) * 0.18F - Mth.abs(Mth.sin(limbSwing * 0.75F)) * 0.45F * limbSwingAmount;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, int color) {
        this.body.render(poseStack, vertexConsumer, packedLight, packedOverlay, color);
    }
}
