package com.pablo.tenseicraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.model.GrimoireModel;
import com.pablo.tenseicraft.entities.GrimoireEntity;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.EnumMap;
import java.util.Map;

/**
 * Renderizador del Grimorio 3D flotante estilo Black Clover con texturas elementales únicas.
 */
public class GrimoireRenderer extends EntityRenderer<GrimoireEntity> {

    private static final ResourceLocation DEFAULT_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/entity/bc_grimoire.png");
    private static final ResourceLocation ANTIMAGIC_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/entity/grimoire_antimagic.png");

    private static final Map<SpiritualSwordItem.BladeElement, ResourceLocation> ELEMENT_TEXTURES =
            new EnumMap<>(SpiritualSwordItem.BladeElement.class);

    static {
        ELEMENT_TEXTURES.put(SpiritualSwordItem.BladeElement.IGNIS,
                ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/entity/bc_grimoire_ignis.png"));
        ELEMENT_TEXTURES.put(SpiritualSwordItem.BladeElement.FULGUR,
                ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/entity/bc_grimoire_fulgur.png"));
        ELEMENT_TEXTURES.put(SpiritualSwordItem.BladeElement.GLACIES,
                ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/entity/bc_grimoire_glacies.png"));
        ELEMENT_TEXTURES.put(SpiritualSwordItem.BladeElement.UMBRA,
                ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/entity/bc_grimoire_umbra.png"));
        ELEMENT_TEXTURES.put(SpiritualSwordItem.BladeElement.LUX,
                ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/entity/bc_grimoire_lux.png"));
        ELEMENT_TEXTURES.put(SpiritualSwordItem.BladeElement.NATURA,
                ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/entity/bc_grimoire_natura.png"));
        ELEMENT_TEXTURES.put(SpiritualSwordItem.BladeElement.SANGUIS,
                ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/entity/bc_grimoire_sanguis.png"));
        ELEMENT_TEXTURES.put(SpiritualSwordItem.BladeElement.ARCANA,
                ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/entity/bc_grimoire_arcana.png"));
    }

    private final GrimoireModel model;

    public GrimoireRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.model = new GrimoireModel(context.bakeLayer(GrimoireModel.LAYER_LOCATION));
        this.shadowRadius = 0.0F;
    }

    @Override
    public ResourceLocation getTextureLocation(GrimoireEntity entity) {
        if (entity != null) {
            if (entity.isAntiMagic()) {
                return ANTIMAGIC_TEXTURE;
            }
            SpiritualSwordItem.BladeElement elem = SpiritualSwordItem.BladeElement.byId(entity.getElementId());
            if (elem != null) {
                ResourceLocation specific = ELEMENT_TEXTURES.get(elem);
                if (specific != null) {
                    return specific;
                }
            }
        }
        return DEFAULT_TEXTURE;
    }

    @Override
    public void render(GrimoireEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        float ageInTicks = entity.tickCount + partialTick;
        float yaw = Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot());

        poseStack.pushPose();
        // Flotación suave vertical y giro suave del grimorio abierto junto al portador
        float bob = Mth.sin(ageInTicks * 0.12F) * 0.08F;
        poseStack.translate(0.0F, 1.501F + bob, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - yaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(18.0F));
        poseStack.scale(-1.15F, -1.15F, 1.15F);

        this.model.setupAnim(entity, 0.0F, 0.0F, ageInTicks, 0.0F, 0.0F);
        ResourceLocation tex = getTextureLocation(entity);
        VertexConsumer consumer = bufferSource.getBuffer(RenderType.entityCutoutNoCull(tex));
        // Sin brillo elemental para el grimorio antimagia
        int renderLight = entity.isAntiMagic() ? packedLight : LightTexture.FULL_BRIGHT;
        this.model.renderToBuffer(poseStack, consumer, renderLight, OverlayTexture.NO_OVERLAY);

        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }
}
