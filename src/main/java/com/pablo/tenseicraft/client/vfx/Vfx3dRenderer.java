package com.pablo.tenseicraft.client.vfx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Renderizador geométrico 3D emisivo v2 para TenseiCraft.
 * Optimizado para ser claramente visible tanto en 1ra persona como en 3ra persona:
 * - TYPE_SLASH_ARC: corte curvo 3D proyectado hacia adelante con doble filo luminoso
 * - TYPE_MAGIC_CIRCLE: doble círculo rúnico contrarrotante en el suelo
 * - TYPE_SHOCKWAVE_RING: ondas expansivas + pared cilíndrica de choque
 * - TYPE_ENERGY_PILLAR: vórtice vertical ascendente de doble cilindro
 * - TYPE_DASH_BURST: 3 anillos direccionales de velocidad a lo largo del dash
 * - TYPE_CAST_SEAL: sello rúnico vertical flotando frente al lanzador al castear
 * - TYPE_HEAL_AURA: 3 anillos ascendentes + columna luminosa suave de sanación
 * - TYPE_DOMAIN_DOME: cúpula hemisférica 3D semitransparente (Mana Zone / Spirit Dominion)
 * - TYPE_IMPACT_CROSS: estallido en cruz 3D brillante en el punto de impacto
 */
public final class Vfx3dRenderer {

    private static final ResourceLocation TEX_SLASH =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/vfx/slash_arc.png");
    private static final ResourceLocation TEX_CIRCLE =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/vfx/magic_circle.png");
    private static final ResourceLocation TEX_SHOCKWAVE =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/vfx/shockwave_ring.png");
    private static final ResourceLocation TEX_VORTEX =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/vfx/energy_vortex.png");
    private static final ResourceLocation TEX_IMPACT =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/vfx/impact_star.png");
    private static final ResourceLocation TEX_SHARDS =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/vfx/shatter_shards.png");
    private static final ResourceLocation TEX_TELEGRAPH_CIRCLE =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/vfx/telegraph_circle.png");
    private static final ResourceLocation TEX_TELEGRAPH_LINE =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/vfx/telegraph_line.png");
    private static final ResourceLocation TEX_TELEGRAPH_TARGET =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/vfx/telegraph_target.png");

    private Vfx3dRenderer() {}

    public static void render(Vfx3dManager.ActiveVfx vfx, float progress,
                              PoseStack poseStack, MultiBufferSource bufferSource) {
        float r = ((vfx.colorRgb() >> 16) & 0xFF) / 255.0F;
        float g = ((vfx.colorRgb() >> 8) & 0xFF) / 255.0F;
        float b = (vfx.colorRgb() & 0xFF) / 255.0F;

        poseStack.pushPose();
        poseStack.translate(vfx.x(), vfx.y(), vfx.z());

        switch (vfx.vfxType()) {
            case SpawnVfx3dPayload.TYPE_SLASH_ARC -> renderSlashArc(vfx, progress, r, g, b, poseStack, bufferSource);
            case SpawnVfx3dPayload.TYPE_MAGIC_CIRCLE -> renderMagicCircle(vfx, progress, r, g, b, poseStack, bufferSource);
            case SpawnVfx3dPayload.TYPE_SHOCKWAVE_RING -> renderShockwaveRing(vfx, progress, r, g, b, poseStack, bufferSource);
            case SpawnVfx3dPayload.TYPE_ENERGY_PILLAR -> renderEnergyPillar(vfx, progress, r, g, b, poseStack, bufferSource);
            case SpawnVfx3dPayload.TYPE_DASH_BURST -> renderDashBurst(vfx, progress, r, g, b, poseStack, bufferSource);
            case SpawnVfx3dPayload.TYPE_CAST_SEAL -> renderCastSeal(vfx, progress, r, g, b, poseStack, bufferSource);
            case SpawnVfx3dPayload.TYPE_HEAL_AURA -> renderHealAura(vfx, progress, r, g, b, poseStack, bufferSource);
            case SpawnVfx3dPayload.TYPE_DOMAIN_DOME -> renderDomainDome(vfx, progress, r, g, b, poseStack, bufferSource);
            case SpawnVfx3dPayload.TYPE_IMPACT_CROSS -> renderImpactCross(vfx, progress, r, g, b, poseStack, bufferSource);
            case SpawnVfx3dPayload.TYPE_ANTIMAGIC_SLASH -> renderAntiMagicSlash(vfx, progress, poseStack, bufferSource);
            case SpawnVfx3dPayload.TYPE_SPELL_NULLIFY -> renderSpellNullify(vfx, progress, poseStack, bufferSource);
            case SpawnVfx3dPayload.TYPE_NOBLE_AURA -> renderNobleAura(vfx, progress, r, g, b, poseStack, bufferSource);
            case SpawnVfx3dPayload.TYPE_TELEGRAPH_CIRCLE -> renderTelegraphCircle(vfx, progress, r, g, b, poseStack, bufferSource);
            case SpawnVfx3dPayload.TYPE_TELEGRAPH_LINE -> renderTelegraphLine(vfx, progress, r, g, b, poseStack, bufferSource);
            case SpawnVfx3dPayload.TYPE_TELEGRAPH_TARGET -> renderTelegraphTarget(vfx, progress, r, g, b, poseStack, bufferSource);
            case SpawnVfx3dPayload.TYPE_REACTION_BURST -> renderReactionBurst(vfx, progress, r, g, b, poseStack, bufferSource);
            case SpawnVfx3dPayload.TYPE_REACTION_VORTEX -> renderReactionVortex(vfx, progress, r, g, b, poseStack, bufferSource);
            default -> {}
        }

        poseStack.popPose();
    }

    /**
     * Arco curvo 3D de corte de espada con volumen real en cuña + cresta vertical:
     * imposible que se vea "de canto" en 1ra persona, nítido y estilo anime.
     */
    private static void renderSlashArc(Vfx3dManager.ActiveVfx vfx, float p, float r, float g, float b,
                                       PoseStack poseStack, MultiBufferSource bufferSource) {
        float eased = 1.0F - (float) Math.pow(1.0F - p, 2.4D);
        float alpha = (p < 0.10F) ? (p / 0.10F) : (1.0F - ((p - 0.10F) / 0.90F));
        alpha = Mth.clamp(alpha, 0.0F, 1.0F);
        if (alpha <= 0.01F) return;

        poseStack.mulPose(Axis.YP.rotationDegrees(-vfx.yawDeg()));
        poseStack.mulPose(Axis.XP.rotationDegrees(vfx.pitchDeg()));
        poseStack.mulPose(Axis.ZP.rotationDegrees(vfx.rollDeg()));

        // Proyección clara frente a la cámara (+1.15 -> +2.6 * scale) para verse enorme y afilado en 1ra persona
        poseStack.translate(0.0F, -0.08F, 1.15F + eased * 1.45F * vfx.scale());
        float sweepRot = Mth.lerp(eased, -56.0F, 56.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(sweepRot));

        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEX_SLASH));
        Matrix4f mat = poseStack.last().pose();

        float outerR = vfx.scale() * (1.05F + 0.60F * eased);
        float innerR = outerR * 0.30F;
        float thick = Math.max(0.18F, vfx.scale() * 0.16F);
        float arcSpanDeg = 185.0F;
        int segments = 20;

        // 1. Cuchilla 3D en cuña (cara superior e inferior inclinadas para volumen real en 1ra persona)
        drawArcWedge(vc, mat, innerR, outerR, thick, arcSpanDeg, segments, r, g, b, alpha * 0.95F);

        // 2. Cresta vertical curva en el borde del tajo (siempre visible incluso si se mira 100% recto)
        drawArcVerticalWall(vc, mat, outerR * 0.88F, thick * 1.15F, arcSpanDeg * 0.96F, segments, r, g, b, alpha * 0.78F);

        // 3. Núcleo blanco candente afilado en el filo exterior
        float wr = Math.min(1.0F, r * 0.20F + 0.80F);
        float wg = Math.min(1.0F, g * 0.20F + 0.80F);
        float wb = Math.min(1.0F, b * 0.20F + 0.80F);
        drawArcWedge(vc, mat, outerR * 0.62F, outerR * 1.02F, thick * 0.45F, arcSpanDeg * 0.94F, segments, wr, wg, wb, alpha);
    }

    /**
     * Círculo mágico rotatorio de 2 capas concéntricas (suelo o inclinado).
     */
    private static void renderMagicCircle(Vfx3dManager.ActiveVfx vfx, float p, float r, float g, float b,
                                          PoseStack poseStack, MultiBufferSource bufferSource) {
        float popIn = (p < 0.16F) ? Mth.sin((p / 0.16F) * Mth.HALF_PI) : 1.0F;
        float fadeOut = (p > 0.72F) ? (1.0F - ((p - 0.72F) / 0.28F)) : 1.0F;
        float alpha = Mth.clamp(popIn * fadeOut, 0.0F, 1.0F);
        if (alpha <= 0.01F) return;

        poseStack.mulPose(Axis.YP.rotationDegrees(-vfx.yawDeg()));
        poseStack.mulPose(Axis.XP.rotationDegrees(vfx.pitchDeg()));

        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEX_CIRCLE));
        float radius = vfx.scale() * (1.05F + 0.20F * popIn);

        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(p * 180.0F));
        drawHorizontalQuad(vc, poseStack.last().pose(), radius, 0.0F, r, g, b, alpha * 0.90F);
        poseStack.popPose();

        poseStack.pushPose();
        poseStack.translate(0.0F, 0.04F, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-p * 270.0F));
        float wr = Math.min(1.0F, r * 0.45F + 0.55F);
        float wg = Math.min(1.0F, g * 0.45F + 0.55F);
        float wb = Math.min(1.0F, b * 0.45F + 0.55F);
        drawHorizontalQuad(vc, poseStack.last().pose(), radius * 0.66F, 0.0F, wr, wg, wb, alpha * 0.78F);
        poseStack.popPose();
    }

    /**
     * Gran círculo mágico vertical detrás de la espalda del personaje al castear (estilo anime clásico).
     */
    private static void renderCastSeal(Vfx3dManager.ActiveVfx vfx, float p, float r, float g, float b,
                                       PoseStack poseStack, MultiBufferSource bufferSource) {
        float popIn = (p < 0.16F) ? Mth.sin((p / 0.16F) * Mth.HALF_PI) : 1.0F;
        float fadeOut = (p > 0.70F) ? (1.0F - ((p - 0.70F) / 0.30F)) : 1.0F;
        float alpha = Mth.clamp(popIn * fadeOut, 0.0F, 1.0F);
        if (alpha <= 0.01F) return;

        poseStack.mulPose(Axis.YP.rotationDegrees(-vfx.yawDeg()));
        // Inclinación mínima para que permanezca erguido detrás de la espalda sin clavarse en el suelo
        poseStack.mulPose(Axis.XP.rotationDegrees(vfx.pitchDeg() * 0.15F));
        // Detrás de la espalda del personaje (-Z) y centrado a la altura del torso/hombros
        poseStack.translate(0.0F, -0.18F, -0.78F - p * 0.18F);
        poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));

        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEX_CIRCLE));
        float radius = vfx.scale() * (1.85F + 0.55F * popIn);

        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(p * 200.0F));
        drawHorizontalQuad(vc, poseStack.last().pose(), radius, 0.0F, r, g, b, alpha * 0.95F);
        poseStack.popPose();

        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(-p * 300.0F));
        float wr = Math.min(1.0F, r * 0.30F + 0.70F);
        float wg = Math.min(1.0F, g * 0.30F + 0.70F);
        float wb = Math.min(1.0F, b * 0.30F + 0.70F);
        drawHorizontalQuad(vc, poseStack.last().pose(), radius * 0.65F, 0.08F, wr, wg, wb, alpha * 0.90F);
        poseStack.popPose();

        // Anillo exterior expansivo de energía al desplegar el círculo detrás de la espalda
        VertexConsumer ringVc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEX_SHOCKWAVE));
        drawHorizontalQuad(ringVc, poseStack.last().pose(), radius * (1.12F + 0.28F * p), -0.05F, r, g, b, alpha * 0.65F);
    }

    /**
     * Onda de choque expansiva horizontal + aro vertical tridimensional.
     */
    private static void renderShockwaveRing(Vfx3dManager.ActiveVfx vfx, float p, float r, float g, float b,
                                            PoseStack poseStack, MultiBufferSource bufferSource) {
        float eased = 1.0F - (float) Math.pow(1.0F - p, 2.5D);
        float alpha = Mth.clamp(1.0F - p, 0.0F, 1.0F);
        if (alpha <= 0.01F) return;

        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEX_SHOCKWAVE));

        float mainR = vfx.scale() * (0.20F + 0.85F * eased);
        drawHorizontalQuad(vc, poseStack.last().pose(), mainR, 0.08F, r, g, b, alpha * 0.92F);

        float innerR = vfx.scale() * (0.12F + 0.62F * eased);
        float wr = Math.min(1.0F, r * 0.4F + 0.6F);
        float wg = Math.min(1.0F, g * 0.4F + 0.6F);
        float wb = Math.min(1.0F, b * 0.4F + 0.6F);
        drawHorizontalQuad(vc, poseStack.last().pose(), innerR, 0.16F, wr, wg, wb, alpha * 0.75F);

        VertexConsumer vortexVc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEX_VORTEX));
        float wallHeight = Math.max(0.55F, vfx.scale() * 0.30F * (1.0F - p * 0.45F));
        drawVerticalCylinder(vortexVc, poseStack.last().pose(), mainR * 0.92F, wallHeight, -p * 1.5F,
                r, g, b, alpha * 0.60F, 20);
    }

    /**
     * Pilar vertical giratorio de energía (liberación de espada, despertar, aura de jefe).
     */
    private static void renderEnergyPillar(Vfx3dManager.ActiveVfx vfx, float p, float r, float g, float b,
                                           PoseStack poseStack, MultiBufferSource bufferSource) {
        float popIn = (p < 0.15F) ? (p / 0.15F) : 1.0F;
        float fadeOut = (p > 0.65F) ? (1.0F - ((p - 0.65F) / 0.35F)) : 1.0F;
        float alpha = Mth.clamp(popIn * fadeOut, 0.0F, 1.0F);
        if (alpha <= 0.01F) return;

        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEX_VORTEX));
        float radius = vfx.scale() * (0.75F + 0.35F * popIn);
        float height = vfx.scale() * (2.6F + 1.4F * p);

        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(p * 260.0F));
        drawVerticalCylinder(vc, poseStack.last().pose(), radius, height, -p * 2.8F, r, g, b, alpha * 0.68F, 18);
        poseStack.popPose();

        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(-p * 380.0F));
        float wr = Math.min(1.0F, r * 0.35F + 0.65F);
        float wg = Math.min(1.0F, g * 0.35F + 0.65F);
        float wb = Math.min(1.0F, b * 0.35F + 0.65F);
        drawVerticalCylinder(vc, poseStack.last().pose(), radius * 0.52F, height * 1.08F, -p * 4.0F,
                wr, wg, wb, alpha * 0.85F, 14);
        poseStack.popPose();

        VertexConsumer ringVc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEX_SHOCKWAVE));
        drawHorizontalQuad(ringVc, poseStack.last().pose(), radius * 1.45F, 0.06F, r, g, b, alpha * 0.72F);
    }

    /**
     * Ráfaga direccional de 3 anillos de velocidad escalonados (visible incluso en 1ra persona al dashear).
     */
    private static void renderDashBurst(Vfx3dManager.ActiveVfx vfx, float p, float r, float g, float b,
                                        PoseStack poseStack, MultiBufferSource bufferSource) {
        float eased = 1.0F - (float) Math.pow(1.0F - p, 2.0D);
        float alpha = Mth.clamp(1.0F - p, 0.0F, 1.0F);
        if (alpha <= 0.01F) return;

        poseStack.mulPose(Axis.YP.rotationDegrees(-vfx.yawDeg()));
        poseStack.mulPose(Axis.XP.rotationDegrees(vfx.pitchDeg() + 90.0F));

        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEX_SHOCKWAVE));
        float r1 = vfx.scale() * (0.45F + 1.05F * eased);
        float wr = Math.min(1.0F, r * 0.45F + 0.55F);
        float wg = Math.min(1.0F, g * 0.45F + 0.55F);
        float wb = Math.min(1.0F, b * 0.45F + 0.55F);

        // 3 anillos a lo largo de la trayectoria (+adelante para verse al pasar en 1ra persona)
        drawHorizontalQuad(vc, poseStack.last().pose(), r1, 1.4F * eased, r, g, b, alpha * 0.85F);
        drawHorizontalQuad(vc, poseStack.last().pose(), r1 * 0.78F, 0.4F * eased, wr, wg, wb, alpha * 0.78F);
        drawHorizontalQuad(vc, poseStack.last().pose(), r1 * 0.56F, -0.5F * eased, r, g, b, alpha * 0.65F);
    }

    /**
     * Aura de sanación: 3 anillos ascendentes con brillo suave + círculo rúnico base.
     */
    private static void renderHealAura(Vfx3dManager.ActiveVfx vfx, float p, float r, float g, float b,
                                       PoseStack poseStack, MultiBufferSource bufferSource) {
        float fadeOut = (p > 0.65F) ? (1.0F - ((p - 0.65F) / 0.35F)) : 1.0F;
        float popIn = (p < 0.15F) ? (p / 0.15F) : 1.0F;
        float alpha = Mth.clamp(popIn * fadeOut, 0.0F, 1.0F);
        if (alpha <= 0.01F) return;

        VertexConsumer circleVc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEX_CIRCLE));
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(p * 200.0F));
        drawHorizontalQuad(circleVc, poseStack.last().pose(), vfx.scale() * 1.15F, 0.06F, r, g, b, alpha * 0.75F);
        poseStack.popPose();

        VertexConsumer ringVc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEX_SHOCKWAVE));
        float wr = Math.min(1.0F, r * 0.35F + 0.65F);
        float wg = Math.min(1.0F, g * 0.35F + 0.65F);
        float wb = Math.min(1.0F, b * 0.35F + 0.65F);

        for (int i = 0; i < 3; i++) {
            float phase = (p + i * 0.30F) % 1.0F;
            float y = 0.15F + phase * 2.25F;
            float ringR = vfx.scale() * (0.90F + 0.38F * Mth.sin(phase * Mth.PI));
            float ringAlpha = Mth.sin(phase * Mth.PI) * alpha * 0.92F;
            drawHorizontalQuad(ringVc, poseStack.last().pose(), ringR, y,
                    i == 1 ? wr : r, i == 1 ? wg : g, i == 1 ? wb : b, ringAlpha);
        }

        // Columna luminosa suave envolvente (visible en 1ra persona alrededor del jugador)
        VertexConsumer vortexVc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEX_VORTEX));
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(p * 180.0F));
        drawVerticalCylinder(vortexVc, poseStack.last().pose(), vfx.scale() * 0.92F, 2.35F, -p * 2.2F,
                r, g, b, alpha * 0.45F, 16);
        poseStack.popPose();
    }

    /**
     * Cúpula hemisférica 3D semitransparente expansiva (Mana Zone, Spirit Dominion).
     */
    private static void renderDomainDome(Vfx3dManager.ActiveVfx vfx, float p, float r, float g, float b,
                                         PoseStack poseStack, MultiBufferSource bufferSource) {
        float expand = 1.0F - (float) Math.pow(1.0F - Math.min(1.0F, p * 3.5F), 3.0D);
        float fadeOut = (p > 0.72F) ? (1.0F - ((p - 0.72F) / 0.28F)) : 1.0F;
        float alpha = Mth.clamp(fadeOut * 0.56F, 0.0F, 0.62F);
        if (alpha <= 0.01F) return;

        float radius = vfx.scale() * Math.max(0.2F, expand);
        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEX_VORTEX));
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(p * 65.0F));
        drawHemisphere(vc, poseStack.last().pose(), radius, -p * 1.2F, r, g, b, alpha, 16, 7);
        poseStack.popPose();

        // Anillos brillantes de latitud (base + altura media) marcando el volumen del dominio
        VertexConsumer ringVc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEX_SHOCKWAVE));
        drawHorizontalQuad(ringVc, poseStack.last().pose(), radius * 1.04F, 0.08F, r, g, b, Math.min(1.0F, alpha * 1.5F));
        drawHorizontalQuad(ringVc, poseStack.last().pose(), radius * 0.88F, radius * 0.42F, r, g, b, alpha * 0.85F);
    }

    /**
     * Destello en cruz 3D volumétrico (3 planos ortogonales + anillo) en el punto de impacto.
     */
    private static void renderImpactCross(Vfx3dManager.ActiveVfx vfx, float p, float r, float g, float b,
                                          PoseStack poseStack, MultiBufferSource bufferSource) {
        float pop = (p < 0.16F) ? (p / 0.16F) : (1.0F - ((p - 0.16F) / 0.84F));
        float alpha = Mth.clamp(pop, 0.0F, 1.0F);
        if (alpha <= 0.01F) return;

        float size = vfx.scale() * (0.65F + 0.85F * p);
        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEX_IMPACT));

        poseStack.mulPose(Axis.YP.rotationDegrees(-vfx.yawDeg()));
        poseStack.mulPose(Axis.ZP.rotationDegrees(vfx.rollDeg()));

        float wr = Math.min(1.0F, r * 0.25F + 0.75F);
        float wg = Math.min(1.0F, g * 0.25F + 0.75F);
        float wb = Math.min(1.0F, b * 0.25F + 0.75F);

        // Plano 1 (vertical frontal)
        poseStack.pushPose();
        poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
        drawHorizontalQuad(vc, poseStack.last().pose(), size, 0.0F, r, g, b, alpha);
        poseStack.popPose();

        // Plano 2 (vertical ortogonal)
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(90.0F));
        poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
        drawHorizontalQuad(vc, poseStack.last().pose(), size * 0.90F, 0.0F, wr, wg, wb, alpha * 0.95F);
        poseStack.popPose();

        // Plano 3 (horizontal)
        drawHorizontalQuad(vc, poseStack.last().pose(), size * 0.85F, 0.0F, r, g, b, alpha * 0.85F);
    }

    /**
     * TYPE_ANTIMAGIC_SLASH (9): Arco de corte negro profundo con filo blanco cortante y distorsión irregular.
     */
    private static void renderAntiMagicSlash(Vfx3dManager.ActiveVfx vfx, float p,
                                             PoseStack poseStack, MultiBufferSource bufferSource) {
        float eased = 1.0F - (float) Math.pow(1.0F - p, 2.3D);
        float alpha = (p < 0.08F) ? (p / 0.08F) : (1.0F - ((p - 0.08F) / 0.92F));
        alpha = Mth.clamp(alpha, 0.0F, 1.0F);
        if (alpha <= 0.01F) return;

        poseStack.mulPose(Axis.YP.rotationDegrees(-vfx.yawDeg()));
        poseStack.mulPose(Axis.XP.rotationDegrees(vfx.pitchDeg()));
        poseStack.mulPose(Axis.ZP.rotationDegrees(vfx.rollDeg()));

        poseStack.translate(0.0F, -0.06F, 1.20F + eased * 1.65F * vfx.scale());
        float sweepRot = Mth.lerp(eased, -62.0F, 62.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(sweepRot));

        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEX_SLASH));
        Matrix4f mat = poseStack.last().pose();

        float outerR = vfx.scale() * (1.15F + 0.65F * eased);
        float innerR = outerR * 0.24F;
        float thick = Math.max(0.22F, vfx.scale() * 0.19F);
        float arcSpanDeg = 195.0F;
        int segments = 22;

        // 1. Cuerpo principal negro denso con distorsión irregular en los segmentos
        drawJaggedAntiMagicArc(vc, mat, innerR, outerR * 0.96F, thick, arcSpanDeg, segments,
                p, 0.05F, 0.05F, 0.07F, alpha * 0.96F);

        // 2. Cresta vertical oscura para volumen agresivo en 1ra persona
        drawArcVerticalWall(vc, mat, outerR * 0.84F, thick * 1.25F, arcSpanDeg * 0.95F, segments,
                0.08F, 0.08F, 0.10F, alpha * 0.85F);

        // 3. Filo exterior blanco puro afilado (contraste antimagia negro/blanco)
        drawJaggedAntiMagicArc(vc, mat, outerR * 0.78F, outerR * 1.06F, thick * 0.42F, arcSpanDeg * 0.98F, segments,
                p, 0.96F, 0.97F, 1.00F, alpha);
    }

    /**
     * TYPE_SPELL_NULLIFY (10): Estallido de "cristal roto" negro/gris al anular un hechizo.
     */
    private static void renderSpellNullify(Vfx3dManager.ActiveVfx vfx, float p,
                                           PoseStack poseStack, MultiBufferSource bufferSource) {
        float eased = 1.0F - (float) Math.pow(1.0F - p, 2.6D);
        float alpha = Mth.clamp(1.0F - p, 0.0F, 1.0F);
        if (alpha <= 0.01F) return;

        // Onda expansiva negra/gris en el punto de anulación
        VertexConsumer ringVc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEX_SHOCKWAVE));
        float ringR = vfx.scale() * (0.30F + 1.45F * eased);
        drawHorizontalQuad(ringVc, poseStack.last().pose(), ringR, 0.0F, 0.16F, 0.16F, 0.19F, alpha * 0.90F);
        drawHorizontalQuad(ringVc, poseStack.last().pose(), ringR * 0.72F, 0.04F, 0.82F, 0.84F, 0.88F, alpha * 0.75F);

        // 12 esquirlas de cristal roto negro/gris disparadas y rotando en 3D
        VertexConsumer shardVc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEX_SHARDS));
        int shardCount = 12;
        for (int i = 0; i < shardCount; i++) {
            float angle = (float) (2.0 * Math.PI * i / shardCount) + (i % 3) * 0.21F;
            float elev = ((i % 4) - 1.5F) * 0.42F;
            float dist = vfx.scale() * (0.25F + (0.95F + (i % 3) * 0.28F) * eased);
            float sx = Mth.cos(angle) * dist;
            float sy = elev * dist - (p * p * 0.55F * vfx.scale());
            float sz = Mth.sin(angle) * dist;
            float shardSize = vfx.scale() * (0.24F + (i % 3) * 0.08F) * (1.0F - p * 0.35F);

            poseStack.pushPose();
            poseStack.translate(sx, sy, sz);
            poseStack.mulPose(Axis.YP.rotationDegrees(angle * Mth.RAD_TO_DEG + p * 220.0F * ((i % 2 == 0) ? 1 : -1)));
            poseStack.mulPose(Axis.XP.rotationDegrees(45.0F + i * 31.0F + p * 290.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees(i * 47.0F));

            boolean lightShard = (i % 3 == 0);
            float cr = lightShard ? 0.84F : 0.14F;
            float cg = lightShard ? 0.86F : 0.14F;
            float cb = lightShard ? 0.90F : 0.17F;
            drawHorizontalQuad(shardVc, poseStack.last().pose(), shardSize, 0.0F, cr, cg, cb, alpha * 0.95F);
            poseStack.popPose();
        }
    }

    /**
     * TYPE_NOBLE_AURA (11): Aura ascendente elegante con anillos y destellos dorados mezclados con colorRgb.
     */
    private static void renderNobleAura(Vfx3dManager.ActiveVfx vfx, float p, float r, float g, float b,
                                        PoseStack poseStack, MultiBufferSource bufferSource) {
        float popIn = (p < 0.14F) ? (p / 0.14F) : 1.0F;
        float fadeOut = (p > 0.68F) ? (1.0F - ((p - 0.68F) / 0.32F)) : 1.0F;
        float alpha = Mth.clamp(popIn * fadeOut, 0.0F, 1.0F);
        if (alpha <= 0.01F) return;

        // Dorado real elegante
        float gr = 1.00F, gg = 0.85F, gb = 0.34F;

        // 1. Doble círculo rúnico contrarrotante en el suelo (dorado + colorRgb)
        VertexConsumer circleVc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEX_CIRCLE));
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(p * 160.0F));
        drawHorizontalQuad(circleVc, poseStack.last().pose(), vfx.scale() * 1.45F, 0.06F, gr, gg, gb, alpha * 0.88F);
        poseStack.popPose();

        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(-p * 240.0F));
        drawHorizontalQuad(circleVc, poseStack.last().pose(), vfx.scale() * 0.98F, 0.11F, r, g, b, alpha * 0.82F);
        poseStack.popPose();

        // 2. Cuatro anillos ascendentes alternando dorado y colorRgb
        VertexConsumer ringVc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEX_SHOCKWAVE));
        for (int i = 0; i < 4; i++) {
            float phase = (p + i * 0.25F) % 1.0F;
            float y = 0.12F + phase * (2.6F * Math.max(0.8F, vfx.scale() * 0.7F));
            float ringR = vfx.scale() * (0.95F + 0.32F * Mth.sin(phase * Mth.PI));
            float ringAlpha = Mth.sin(phase * Mth.PI) * alpha * 0.90F;
            boolean useGold = (i % 2 == 0);
            drawHorizontalQuad(ringVc, poseStack.last().pose(), ringR, y,
                    useGold ? gr : r, useGold ? gg : g, useGold ? gb : b, ringAlpha);
        }

        // 3. Columna luminosa elegante dorada/elemental + 6 destellos estelares ascendentes
        VertexConsumer vortexVc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEX_VORTEX));
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(p * 140.0F));
        drawVerticalCylinder(vortexVc, poseStack.last().pose(), vfx.scale() * 0.95F, 2.8F, -p * 2.0F,
                (gr + r) * 0.5F, (gg + g) * 0.5F, (gb + b) * 0.5F, alpha * 0.42F, 18);
        poseStack.popPose();

        VertexConsumer starVc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEX_IMPACT));
        for (int i = 0; i < 6; i++) {
            float phase = (p * 1.2F + i * 0.17F) % 1.0F;
            float ang = (float) (2.0 * Math.PI * i / 6.0) + p * 2.4F;
            float rad = vfx.scale() * (0.85F + 0.15F * Mth.sin(phase * Mth.PI));
            float sx = Mth.cos(ang) * rad;
            float sy = 0.25F + phase * 2.45F;
            float sz = Mth.sin(ang) * rad;
            float starAlpha = Mth.sin(phase * Mth.PI) * alpha * 0.92F;
            float starSize = 0.24F * vfx.scale();

            poseStack.pushPose();
            poseStack.translate(sx, sy, sz);
            poseStack.mulPose(Axis.YP.rotationDegrees(-ang * Mth.RAD_TO_DEG));
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            boolean goldStar = (i % 2 == 0);
            drawHorizontalQuad(starVc, poseStack.last().pose(), starSize, 0.0F,
                    goldStar ? gr : r, goldStar ? gg : g, goldStar ? gb : b, starAlpha);
            poseStack.popPose();
        }
    }

    /**
     * Calcula la claridad (0.30 .. 1.00) con la que el jugador local percibe los telegraphs de jefes,
     * escalando con su percepción (Destreza + Espíritu + Nivel RPG).
     */
    private static float computePerceptionClarity() {
        try {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.player == null) return 0.65F;
            if (mc.player.isCreative() || mc.player.isSpectator()) return 1.0F;
            com.pablo.tenseicraft.data.PlayerRpgData data =
                    mc.player.getData(com.pablo.tenseicraft.data.ModAttachments.PLAYER_RPG_DATA);
            if (data == null) return 0.50F;
            int perceptionScore = data.getTotalStatPoints(mc.player, com.pablo.tenseicraft.data.StatType.DEXTERITY)
                    + data.getTotalStatPoints(mc.player, com.pablo.tenseicraft.data.StatType.SPIRIT)
                    + data.getRpgLevel();
            // Empieza tenue (~0.30) en nivel bajo y llega a 1.00 súper nítido al subir percepción/nivel
            return Mth.clamp(0.28F + (perceptionScore / 110.0F) * 0.72F, 0.28F, 1.00F);
        } catch (Throwable ignored) {
            return 0.75F;
        }
    }

    /**
     * TYPE_TELEGRAPH_CIRCLE (12): Indicador circular rúnico AoE con relleno progresivo hasta el impacto.
     */
    private static void renderTelegraphCircle(Vfx3dManager.ActiveVfx vfx, float p, float r, float g, float b,
                                              PoseStack poseStack, MultiBufferSource bufferSource) {
        float clarity = computePerceptionClarity();
        float popIn = (p < 0.10F) ? (p / 0.10F) : 1.0F;
        float endFade = (p > 0.94F) ? (1.0F - ((p - 0.94F) / 0.06F)) : 1.0F;
        float flash = (p > 0.82F) ? (0.75F + 0.25F * Mth.sin(p * 75.0F)) : 1.0F;
        float baseAlpha = Mth.clamp(popIn * endFade * clarity * flash, 0.0F, 1.0F);
        if (baseAlpha <= 0.01F) return;

        float radius = vfx.scale();
        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEX_TELEGRAPH_CIRCLE));

        // 1. Aro exterior rúnico fijo marcando el radio exacto del peligro
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(p * 42.0F));
        drawHorizontalQuad(vc, poseStack.last().pose(), radius, 0.06F, r, g, b, baseAlpha * 0.92F);
        poseStack.popPose();

        // 2. Disco interior progresivo que se llena de 0 -> radius avisando el instante exacto del impacto
        float fillR = radius * Mth.clamp(p, 0.05F, 1.0F);
        float wr = Math.min(1.0F, r * 0.55F + 0.45F);
        float wg = Math.min(1.0F, g * 0.55F + 0.45F);
        float wb = Math.min(1.0F, b * 0.55F + 0.45F);
        drawHorizontalQuad(vc, poseStack.last().pose(), fillR, 0.09F, wr, wg, wb, baseAlpha * (0.45F + 0.45F * p));
    }

    /**
     * TYPE_TELEGRAPH_LINE (13): Corredor lineal direccional con punta de flecha y barra de carga en el suelo.
     */
    private static void renderTelegraphLine(Vfx3dManager.ActiveVfx vfx, float p, float r, float g, float b,
                                            PoseStack poseStack, MultiBufferSource bufferSource) {
        float clarity = computePerceptionClarity();
        float popIn = (p < 0.10F) ? (p / 0.10F) : 1.0F;
        float endFade = (p > 0.94F) ? (1.0F - ((p - 0.94F) / 0.06F)) : 1.0F;
        float baseAlpha = Mth.clamp(popIn * endFade * clarity, 0.0F, 1.0F);
        if (baseAlpha <= 0.01F) return;

        float length = Math.max(2.0F, vfx.scale());
        float halfW = Math.max(0.85F, Math.min(1.85F, length * 0.14F));

        poseStack.mulPose(Axis.YP.rotationDegrees(-vfx.yawDeg()));
        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEX_TELEGRAPH_LINE));
        Matrix4f mat = poseStack.last().pose();

        // 1. Silueta completa del corredor desde z=0 hasta z=+length (v=0 en punta +length, v=1 en base 0)
        putDoubleHorizontalRect(vc, mat, -halfW, halfW, 0.0F, length, 0.07F, r, g, b, baseAlpha * 0.78F);

        // 2. Barra interior de carga avanzando de 0 -> length
        float fillLen = length * Mth.clamp(p, 0.06F, 1.0F);
        float wr = Math.min(1.0F, r * 0.45F + 0.55F);
        float wg = Math.min(1.0F, g * 0.45F + 0.55F);
        float wb = Math.min(1.0F, b * 0.45F + 0.55F);
        putDoubleHorizontalRect(vc, mat, -halfW * 0.72F, halfW * 0.72F, 0.0F, fillLen, 0.10F, wr, wg, wb, baseAlpha * 0.88F);
    }

    /**
     * TYPE_TELEGRAPH_TARGET (14): Retícula cuadrada táctica que se contrae y fija sobre el punto de caída.
     */
    private static void renderTelegraphTarget(Vfx3dManager.ActiveVfx vfx, float p, float r, float g, float b,
                                              PoseStack poseStack, MultiBufferSource bufferSource) {
        float clarity = computePerceptionClarity();
        float popIn = (p < 0.12F) ? (p / 0.12F) : 1.0F;
        float endFade = (p > 0.94F) ? (1.0F - ((p - 0.94F) / 0.06F)) : 1.0F;
        float flash = (p > 0.78F) ? (0.70F + 0.30F * Mth.sin(p * 85.0F)) : 1.0F;
        float baseAlpha = Mth.clamp(popIn * endFade * clarity * flash, 0.0F, 1.0F);
        if (baseAlpha <= 0.01F) return;

        float eased = 1.0F - (float) Math.pow(1.0F - p, 2.0D);
        float radius = vfx.scale() * Mth.lerp(eased, 1.45F, 0.95F);
        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEX_TELEGRAPH_TARGET));

        // Retícula principal en el suelo
        drawHorizontalQuad(vc, poseStack.last().pose(), radius, 0.08F, r, g, b, baseAlpha * 0.95F);

        // Segunda retícula interior más brillante indicando cierre inminente
        float wr = Math.min(1.0F, r * 0.40F + 0.60F);
        float wg = Math.min(1.0F, g * 0.40F + 0.60F);
        float wb = Math.min(1.0F, b * 0.40F + 0.60F);
        drawHorizontalQuad(vc, poseStack.last().pose(), vfx.scale() * (0.45F + 0.50F * p), 0.11F, wr, wg, wb, baseAlpha * 0.72F);
    }

    /**
     * TYPE_REACTION_BURST (15): Estallido 3D multi-capa para Reacciones Elementales.
     */
    private static void renderReactionBurst(Vfx3dManager.ActiveVfx vfx, float p, float r, float g, float b,
                                            PoseStack poseStack, MultiBufferSource bufferSource) {
        float eased = 1.0F - (float) Math.pow(1.0F - p, 2.5D);
        float alpha = Mth.clamp(1.0F - p, 0.0F, 1.0F);
        if (alpha <= 0.01F) return;

        float scale = vfx.scale();
        float wr = Math.min(1.0F, r * 0.30F + 0.70F);
        float wg = Math.min(1.0F, g * 0.30F + 0.70F);
        float wb = Math.min(1.0F, b * 0.30F + 0.70F);

        // 1. Onda de choque horizontal + anillo ascendente
        VertexConsumer ringVc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEX_SHOCKWAVE));
        float ringR = scale * (0.25F + 0.95F * eased);
        drawHorizontalQuad(ringVc, poseStack.last().pose(), ringR, 0.12F, r, g, b, alpha * 0.95F);
        drawHorizontalQuad(ringVc, poseStack.last().pose(), ringR * 0.68F, 0.25F + p * 1.4F, wr, wg, wb, alpha * 0.85F);

        // 2. Doble estrella 3D de impacto rotando
        VertexConsumer starVc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEX_IMPACT));
        float starSize = scale * (0.45F + 0.55F * eased);
        poseStack.pushPose();
        poseStack.translate(0.0F, 0.85F, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(p * 140.0F));
        poseStack.pushPose();
        poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
        drawHorizontalQuad(starVc, poseStack.last().pose(), starSize, 0.0F, r, g, b, alpha);
        poseStack.popPose();
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(90.0F));
        poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
        drawHorizontalQuad(starVc, poseStack.last().pose(), starSize * 0.88F, 0.0F, wr, wg, wb, alpha * 0.95F);
        poseStack.popPose();
        poseStack.popPose();

        // 3. Pilar central breve
        VertexConsumer vortexVc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEX_VORTEX));
        drawVerticalCylinder(vortexVc, poseStack.last().pose(), scale * 0.38F * (1.0F + 0.35F * eased),
                scale * 1.25F, -p * 3.0F, wr, wg, wb, alpha * 0.72F, 16);
    }

    /**
     * TYPE_REACTION_VORTEX (16): Torbellino elemental 3D giratorio (Torbellino Ígneo, Ventisca, etc.).
     */
    private static void renderReactionVortex(Vfx3dManager.ActiveVfx vfx, float p, float r, float g, float b,
                                             PoseStack poseStack, MultiBufferSource bufferSource) {
        float popIn = (p < 0.14F) ? (p / 0.14F) : 1.0F;
        float fadeOut = (p > 0.70F) ? (1.0F - ((p - 0.70F) / 0.30F)) : 1.0F;
        float alpha = Mth.clamp(popIn * fadeOut, 0.0F, 1.0F);
        if (alpha <= 0.01F) return;

        float scale = vfx.scale();
        float wr = Math.min(1.0F, r * 0.35F + 0.65F);
        float wg = Math.min(1.0F, g * 0.35F + 0.65F);
        float wb = Math.min(1.0F, b * 0.35F + 0.65F);

        VertexConsumer vortexVc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEX_VORTEX));
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(p * 380.0F));
        drawVerticalCylinder(vortexVc, poseStack.last().pose(), scale * 0.75F, scale * 1.35F, -p * 3.8F,
                r, g, b, alpha * 0.78F, 18);
        poseStack.popPose();

        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(-p * 520.0F));
        drawVerticalCylinder(vortexVc, poseStack.last().pose(), scale * 0.42F, scale * 1.55F, -p * 5.0F,
                wr, wg, wb, alpha * 0.85F, 14);
        poseStack.popPose();

        // 3 anillos espirales ascendentes
        VertexConsumer ringVc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEX_SHOCKWAVE));
        for (int i = 0; i < 3; i++) {
            float phase = (p * 1.4F + i * 0.33F) % 1.0F;
            float y = 0.15F + phase * (scale * 1.2F);
            float rad = scale * (0.45F + 0.55F * phase);
            float ra = Mth.sin(phase * Mth.PI) * alpha * 0.88F;
            drawHorizontalQuad(ringVc, poseStack.last().pose(), rad, y,
                    i == 1 ? wr : r, i == 1 ? wg : g, i == 1 ? wb : b, ra);
        }
    }

    private static void putDoubleHorizontalRect(VertexConsumer vc, Matrix4f mat,
                                                float xMin, float xMax, float zMin, float zMax, float y,
                                                float r, float g, float b, float a) {
        putQuad(vc, mat,
                xMin, y, zMin, 0.0F, 1.0F,
                xMin, y, zMax, 0.0F, 0.0F,
                xMax, y, zMax, 1.0F, 0.0F,
                xMax, y, zMin, 1.0F, 1.0F,
                r, g, b, a);
        putQuad(vc, mat,
                xMax, y, zMin, 1.0F, 1.0F,
                xMax, y, zMax, 1.0F, 0.0F,
                xMin, y, zMax, 0.0F, 0.0F,
                xMin, y, zMin, 0.0F, 1.0F,
                r, g, b, a);
    }

    /**
     * Cuchilla curva irregular para Anti-Magia con dientes/distorsión en el radio exterior.
     */
    private static void drawJaggedAntiMagicArc(VertexConsumer vc, Matrix4f mat, float innerR, float outerR,
                                               float halfThickness, float arcSpanDeg, int segments,
                                               float progress, float r, float g, float b, float a) {
        float halfSpan = (float) Math.toRadians(arcSpanDeg * 0.5F);
        for (int i = 0; i < segments; i++) {
            float t0 = (float) i / (float) segments;
            float t1 = (float) (i + 1) / (float) segments;
            float ang0 = Mth.lerp(t0, -halfSpan, halfSpan);
            float ang1 = Mth.lerp(t1, -halfSpan, halfSpan);

            float jag0 = 1.0F + 0.11F * Mth.sin(i * 2.7F + progress * 14.0F);
            float jag1 = 1.0F + 0.11F * Mth.sin((i + 1) * 2.7F + progress * 14.0F);
            float y0 = halfThickness * Mth.sin(t0 * Mth.PI);
            float y1 = halfThickness * Mth.sin(t1 * Mth.PI);

            float sin0 = Mth.sin(ang0), cos0 = Mth.cos(ang0);
            float sin1 = Mth.sin(ang1), cos1 = Mth.cos(ang1);

            float ix0 = sin0 * innerR, iz0 = cos0 * innerR;
            float ox0 = sin0 * (outerR * jag0), oz0 = cos0 * (outerR * jag0);
            float ix1 = sin1 * innerR, iz1 = cos1 * innerR;
            float ox1 = sin1 * (outerR * jag1), oz1 = cos1 * (outerR * jag1);

            putQuad(vc, mat,
                    ix0, y0, iz0, t0, 1.0F,
                    ox0, 0.0F, oz0, t0, 0.0F,
                    ox1, 0.0F, oz1, t1, 0.0F,
                    ix1, y1, iz1, t1, 1.0F,
                    r, g, b, a);
            putQuad(vc, mat,
                    ix1, y1, iz1, t1, 1.0F,
                    ox1, 0.0F, oz1, t1, 0.0F,
                    ox0, 0.0F, oz0, t0, 0.0F,
                    ix0, y0, iz0, t0, 1.0F,
                    r, g, b, a);
            putQuad(vc, mat,
                    ix0, -y0, iz0, t0, 1.0F,
                    ox0, 0.0F, oz0, t0, 0.0F,
                    ox1, 0.0F, oz1, t1, 0.0F,
                    ix1, -y1, iz1, t1, 1.0F,
                    r, g, b, a);
            putQuad(vc, mat,
                    ix1, -y1, iz1, t1, 1.0F,
                    ox1, 0.0F, oz1, t1, 0.0F,
                    ox0, 0.0F, oz0, t0, 0.0F,
                    ix0, -y0, iz0, t0, 1.0F,
                    r, g, b, a);
        }
    }

    // ==================== PRIMITIVAS GEOMÉTRICAS DOBLE CARA ====================

    /**
     * Dibuja una cuchilla curva 3D en cuña (cara superior e inferior que convergen al filo exterior).
     */
    private static void drawArcWedge(VertexConsumer vc, Matrix4f mat, float innerR, float outerR,
                                     float halfThickness, float arcSpanDeg, int segments,
                                     float r, float g, float b, float a) {
        float halfSpan = (float) Math.toRadians(arcSpanDeg * 0.5F);
        for (int i = 0; i < segments; i++) {
            float t0 = (float) i / (float) segments;
            float t1 = (float) (i + 1) / (float) segments;
            float ang0 = Mth.lerp(t0, -halfSpan, halfSpan);
            float ang1 = Mth.lerp(t1, -halfSpan, halfSpan);

            // Ahusamiento vertical hacia las puntas del arco
            float tip0 = Mth.sin(t0 * Mth.PI);
            float tip1 = Mth.sin(t1 * Mth.PI);
            float y0 = halfThickness * tip0;
            float y1 = halfThickness * tip1;

            float sin0 = Mth.sin(ang0), cos0 = Mth.cos(ang0);
            float sin1 = Mth.sin(ang1), cos1 = Mth.cos(ang1);

            float ix0 = sin0 * innerR, iz0 = cos0 * innerR;
            float ox0 = sin0 * outerR, oz0 = cos0 * outerR;
            float ix1 = sin1 * innerR, iz1 = cos1 * innerR;
            float ox1 = sin1 * outerR, oz1 = cos1 * outerR;

            // Cara superior (de +y interno hacia 0 en el filo) - doble cara
            putQuad(vc, mat,
                    ix0, y0, iz0, t0, 1.0F,
                    ox0, 0.0F, oz0, t0, 0.0F,
                    ox1, 0.0F, oz1, t1, 0.0F,
                    ix1, y1, iz1, t1, 1.0F,
                    r, g, b, a);
            putQuad(vc, mat,
                    ix1, y1, iz1, t1, 1.0F,
                    ox1, 0.0F, oz1, t1, 0.0F,
                    ox0, 0.0F, oz0, t0, 0.0F,
                    ix0, y0, iz0, t0, 1.0F,
                    r, g, b, a);

            // Cara inferior (de -y interno hacia 0 en el filo) - doble cara
            putQuad(vc, mat,
                    ix0, -y0, iz0, t0, 1.0F,
                    ox0, 0.0F, oz0, t0, 0.0F,
                    ox1, 0.0F, oz1, t1, 0.0F,
                    ix1, -y1, iz1, t1, 1.0F,
                    r, g, b, a);
            putQuad(vc, mat,
                    ix1, -y1, iz1, t1, 1.0F,
                    ox1, 0.0F, oz1, t1, 0.0F,
                    ox0, 0.0F, oz0, t0, 0.0F,
                    ix0, -y0, iz0, t0, 1.0F,
                    r, g, b, a);
        }
    }

    /**
     * Cresta vertical curva a lo largo del borde exterior del tajo para visibilidad total de perfil.
     */
    private static void drawArcVerticalWall(VertexConsumer vc, Matrix4f mat, float radius,
                                            float halfHeight, float arcSpanDeg, int segments,
                                            float r, float g, float b, float a) {
        float halfSpan = (float) Math.toRadians(arcSpanDeg * 0.5F);
        for (int i = 0; i < segments; i++) {
            float t0 = (float) i / (float) segments;
            float t1 = (float) (i + 1) / (float) segments;
            float ang0 = Mth.lerp(t0, -halfSpan, halfSpan);
            float ang1 = Mth.lerp(t1, -halfSpan, halfSpan);

            float h0 = halfHeight * Mth.sin(t0 * Mth.PI);
            float h1 = halfHeight * Mth.sin(t1 * Mth.PI);

            float x0 = Mth.sin(ang0) * radius, z0 = Mth.cos(ang0) * radius;
            float x1 = Mth.sin(ang1) * radius, z1 = Mth.cos(ang1) * radius;

            putQuad(vc, mat,
                    x0, -h0, z0, t0, 1.0F,
                    x0, h0, z0, t0, 0.0F,
                    x1, h1, z1, t1, 0.0F,
                    x1, -h1, z1, t1, 1.0F,
                    r, g, b, a);
            putQuad(vc, mat,
                    x1, -h1, z1, t1, 1.0F,
                    x1, h1, z1, t1, 0.0F,
                    x0, h0, z0, t0, 0.0F,
                    x0, -h0, z0, t0, 1.0F,
                    r, g, b, a);
        }
    }

    private static void drawHorizontalQuad(VertexConsumer vc, Matrix4f mat, float radius, float y,
                                           float r, float g, float b, float a) {
        putQuad(vc, mat,
                -radius, y, -radius, 0.0F, 0.0F,
                -radius, y, radius, 0.0F, 1.0F,
                radius, y, radius, 1.0F, 1.0F,
                radius, y, -radius, 1.0F, 0.0F,
                r, g, b, a);
        putQuad(vc, mat,
                radius, y, -radius, 1.0F, 0.0F,
                radius, y, radius, 1.0F, 1.0F,
                -radius, y, radius, 0.0F, 1.0F,
                -radius, y, -radius, 0.0F, 0.0F,
                r, g, b, a);
    }

    private static void drawVerticalCylinder(VertexConsumer vc, Matrix4f mat, float radius, float height,
                                             float vOffset, float r, float g, float b, float a, int segments) {
        float v0 = vOffset;
        float v1 = vOffset + 1.2F;
        for (int i = 0; i < segments; i++) {
            float a0 = (float) (2.0 * Math.PI * i / segments);
            float a1 = (float) (2.0 * Math.PI * (i + 1) / segments);
            float u0 = (float) i / (float) segments;
            float u1 = (float) (i + 1) / (float) segments;

            float x0 = Mth.cos(a0) * radius;
            float z0 = Mth.sin(a0) * radius;
            float x1 = Mth.cos(a1) * radius;
            float z1 = Mth.sin(a1) * radius;

            putQuad(vc, mat,
                    x0, 0.0F, z0, u0, v1,
                    x0, height, z0, u0, v0,
                    x1, height, z1, u1, v0,
                    x1, 0.0F, z1, u1, v1,
                    r, g, b, a);
            putQuad(vc, mat,
                    x1, 0.0F, z1, u1, v1,
                    x1, height, z1, u1, v0,
                    x0, height, z0, u0, v0,
                    x0, 0.0F, z0, u0, v1,
                    r, g, b, a);
        }
    }

    private static void drawHemisphere(VertexConsumer vc, Matrix4f mat, float radius, float vOffset,
                                       float r, float g, float b, float a, int lonSegs, int latSegs) {
        for (int lat = 0; lat < latSegs; lat++) {
            float phi0 = (float) (lat * (Math.PI * 0.5) / latSegs);
            float phi1 = (float) ((lat + 1) * (Math.PI * 0.5) / latSegs);
            float y0 = Mth.sin(phi0) * radius;
            float r0 = Mth.cos(phi0) * radius;
            float y1 = Mth.sin(phi1) * radius;
            float r1 = Mth.cos(phi1) * radius;
            float v0 = vOffset + (float) lat / latSegs;
            float v1 = vOffset + (float) (lat + 1) / latSegs;

            for (int lon = 0; lon < lonSegs; lon++) {
                float th0 = (float) (2.0 * Math.PI * lon / lonSegs);
                float th1 = (float) (2.0 * Math.PI * (lon + 1) / lonSegs);
                float u0 = (float) lon / lonSegs;
                float u1 = (float) (lon + 1) / lonSegs;

                float x00 = Mth.cos(th0) * r0, z00 = Mth.sin(th0) * r0;
                float x10 = Mth.cos(th1) * r0, z10 = Mth.sin(th1) * r0;
                float x01 = Mth.cos(th0) * r1, z01 = Mth.sin(th0) * r1;
                float x11 = Mth.cos(th1) * r1, z11 = Mth.sin(th1) * r1;

                // Exterior
                putQuad(vc, mat,
                        x00, y0, z00, u0, v0,
                        x01, y1, z01, u0, v1,
                        x11, y1, z11, u1, v1,
                        x10, y0, z10, u1, v0,
                        r, g, b, a);
                // Interior (para que el jugador dentro del domo también lo vea!)
                putQuad(vc, mat,
                        x10, y0, z10, u1, v0,
                        x11, y1, z11, u1, v1,
                        x01, y1, z01, u0, v1,
                        x00, y0, z00, u0, v0,
                        r, g, b, a * 0.75F);
            }
        }
    }

    private static void putQuad(VertexConsumer vc, Matrix4f mat,
                                float x1, float y1, float z1, float u1, float v1,
                                float x2, float y2, float z2, float u2, float v2,
                                float x3, float y3, float z3, float u3, float v3,
                                float x4, float y4, float z4, float u4, float v4,
                                float r, float g, float b, float a) {
        vc.addVertex(mat, x1, y1, z1).setColor(r, g, b, a).setUv(u1, v1)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0.0F, 1.0F, 0.0F);
        vc.addVertex(mat, x2, y2, z2).setColor(r, g, b, a).setUv(u2, v2)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0.0F, 1.0F, 0.0F);
        vc.addVertex(mat, x3, y3, z3).setColor(r, g, b, a).setUv(u3, v3)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0.0F, 1.0F, 0.0F);
        vc.addVertex(mat, x4, y4, z4).setColor(r, g, b, a).setUv(u4, v4)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0.0F, 1.0F, 0.0F);
    }
}
