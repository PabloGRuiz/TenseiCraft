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

    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;

    public TomperCatModel(ModelPart root) {
        this.body = root.getChild("body");
        this.head = this.body.getChild("head");
        this.rightLeg = this.body.getChild("pierna_derecha");
        this.leftLeg = this.body.getChild("pierna_izquierda");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();

        PartDefinition body = partdefinition.addOrReplaceChild("body",
                CubeListBuilder.create()
                        .texOffs(32, 10).addBox(-10.0F, -13.0F, 0.0F, 3.0F, 9.0F, 3.0F, new CubeDeformation(0.0F))
                        .texOffs(0, 37).addBox(1.0F, -13.0F, 0.0F, 3.0F, 9.0F, 3.0F, new CubeDeformation(0.0F)),
                PartPose.offset(1.0F, 12.0F, -1.0F));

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
        this.head.yRot = netHeadYaw * Mth.DEG_TO_RAD * 0.7F;
        this.head.xRot = headPitch * Mth.DEG_TO_RAD * 0.5F;

        float walk = Mth.cos(limbSwing * 0.85F) * 0.7F * limbSwingAmount;
        this.rightLeg.xRot = walk;
        this.leftLeg.xRot = -walk;

        // Inclinación agresiva al saltar en ráfaga
        this.body.xRot = entity.isFlailing() ? 0.25F : 0.0F;
        this.body.y = 21.0F;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, int color) {
        this.body.render(poseStack, vertexConsumer, packedLight, packedOverlay, color);
    }
}
