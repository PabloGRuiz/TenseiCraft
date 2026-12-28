package com.pablo.tenseicraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.blocks.StoryRedGateBlock;
import com.pablo.tenseicraft.world.dimension.ModDimensions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Renderiza cada {@link StoryRedGateBlock} usando exactamente el mismo vórtice dimensional
 * giratorio de {@link GateRenderer} ({@code gate_portal.png}), pero en rojo carmesí brillante
 * y ~1.4x más grande que una Gate normal.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID, value = Dist.CLIENT)
public final class StoryRedGateRendererClient {

    private static final List<BlockPos> CACHED_GATES = new ArrayList<>();
    private static long lastScanTick = -1L;

    private StoryRedGateRendererClient() {}

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Level level = mc.level;
        if (level == null || mc.player == null) return;
        // Solo activo en dimensiones donde existen Gates Rojos de historia (0 coste en el Overworld)
        if (!ModDimensions.isCatacombs(level) && !level.dimension().equals(ModDimensions.GATE_REALM_LEVEL)) {
            return;
        }

        long gameTime = level.getGameTime();
        if (gameTime - lastScanTick >= 15L || gameTime < lastScanTick) {
            lastScanTick = gameTime;
            CACHED_GATES.clear();
            BlockPos center = mc.player.blockPosition();
            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
            for (int dx = -40; dx <= 40; dx++) {
                for (int dz = -40; dz <= 40; dz++) {
                    for (int dy = -8; dy <= 10; dy++) {
                        cursor.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                        if (level.getBlockState(cursor).getBlock() instanceof StoryRedGateBlock) {
                            CACHED_GATES.add(cursor.immutable());
                        }
                    }
                }
            }
        }

        if (CACHED_GATES.isEmpty()) return;

        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float time = gameTime + partialTick;
        float pulse = 1.0F + Mth.sin(time * 0.08F) * 0.05F;
        Vec3 cam = event.getCamera().getPosition();

        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(GateRenderer.TEXTURE));

        // Rojo carmesí brillante
        float r = 1.0F, g = 0.12F, b = 0.18F;

        for (BlockPos pos : CACHED_GATES) {
            pose.pushPose();
            pose.translate(pos.getX() + 0.5 - cam.x, pos.getY() + 2.2 - cam.y, pos.getZ() + 0.5 - cam.z);

            // ~1.4x más grande que GateRenderer (1.9 -> 2.7, 1.55 -> 2.2, 1.0 -> 1.4)
            disc(vc, pose, 2.70F * pulse, time * 0.65F, r, g, b, 0.42F);
            disc(vc, pose, 2.20F * pulse, -time * 2.3F, r, g, b, 0.90F);
            disc(vc, pose, 1.40F, time * 3.8F, 1.0F, 0.62F, 0.65F, 0.78F);

            pose.popPose();
        }
        buffers.endBatch(RenderType.entityTranslucentEmissive(GateRenderer.TEXTURE));
    }

    private static void disc(VertexConsumer vc, PoseStack pose, float size, float spin,
                             float r, float g, float b, float a) {
        pose.pushPose();
        pose.mulPose(Axis.ZP.rotationDegrees(spin));
        Matrix4f m = pose.last().pose();
        // Cara frontal
        v(vc, m, -size, -size, 0, 1, r, g, b, a);
        v(vc, m, size, -size, 1, 1, r, g, b, a);
        v(vc, m, size, size, 1, 0, r, g, b, a);
        v(vc, m, -size, size, 0, 0, r, g, b, a);
        // Cara trasera
        v(vc, m, -size, size, 0, 0, r, g, b, a);
        v(vc, m, size, size, 1, 0, r, g, b, a);
        v(vc, m, size, -size, 1, 1, r, g, b, a);
        v(vc, m, -size, -size, 0, 1, r, g, b, a);
        pose.popPose();
    }

    private static void v(VertexConsumer vc, Matrix4f m, float x, float y, float u, float vv,
                          float r, float g, float b, float a) {
        vc.addVertex(m, x, y, 0.0F)
                .setColor(r, g, b, a)
                .setUv(u, vv)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(0.0F, 0.0F, 1.0F);
    }
}
