package com.pablo.tenseicraft.client.gui;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.quests.PlayerQuestData;
import com.pablo.tenseicraft.skills.SkillNode;
import com.pablo.tenseicraft.skills.SkillTree;
import com.pablo.tenseicraft.ui.UiCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/** HUD de las habilidades de Percepción: aviso de Instinto de peligro y flecha de Rastreo. */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID, value = Dist.CLIENT)
public final class SkillHudClientEvents {

    private static final long DANGER_MS = 1600L;
    private static double dangerX, dangerZ;
    private static long dangerStart = 0L;

    private SkillHudClientEvents() {}

    public static void warnDanger(double x, double z) {
        dangerX = x;
        dangerZ = z;
        dangerStart = System.currentTimeMillis();
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL.value(), 0.6F, 0.9F));
    }

    /** Ángulo relativo (grados, 0 = delante, positivo = derecha) desde el jugador hacia (x, z). */
    private static float relativeAngle(LocalPlayer player, double x, double z) {
        double dx = x - player.getX();
        double dz = z - player.getZ();
        float worldYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
        return Mth.wrapDegrees(worldYaw - player.getYRot());
    }

    private static String arrowFor(float angle) {
        String[] arrows = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
        int idx = Math.floorMod(Math.round(angle / 45.0F), 8);
        return arrows[idx];
    }

    @javax.annotation.Nullable
    private static net.minecraft.world.entity.LivingEntity lookedAt(LocalPlayer player, double range) {
        net.minecraft.world.phys.Vec3 eye = player.getEyePosition();
        net.minecraft.world.phys.Vec3 end = eye.add(player.getLookAngle().scale(range));
        net.minecraft.world.phys.AABB box = player.getBoundingBox().expandTowards(player.getLookAngle().scale(range)).inflate(1);
        net.minecraft.world.phys.EntityHitResult hit = net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(
                player, eye, end, box, e -> e instanceof net.minecraft.world.entity.LivingEntity && !e.isSpectator()
                        && !(e instanceof net.minecraft.world.entity.player.Player) && e.isPickable(), range * range);
        if (hit == null) return null;
        // Sin atravesar paredes
        var block = player.level().clip(new net.minecraft.world.level.ClipContext(eye, hit.getLocation(),
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, player));
        if (block.getType() != net.minecraft.world.phys.HitResult.Type.MISS
                && block.getLocation().distanceToSqr(eye) < hit.getLocation().distanceToSqr(eye)) return null;
        return (net.minecraft.world.entity.LivingEntity) hit.getEntity();
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiLayerEvent.Post event) {
        if (!event.getName().equals(VanillaGuiLayers.CROSSHAIR)) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.options.hideGui) return;
        GuiGraphics g = event.getGuiGraphics();
        Font font = mc.font;
        int cx = g.guiWidth() / 2;
        int cy = g.guiHeight() / 2;

        // Instinto de peligro: marca roja alrededor de la mira, hacia el enemigo
        long elapsed = System.currentTimeMillis() - dangerStart;
        if (elapsed < DANGER_MS) {
            float angle = relativeAngle(player, dangerX, dangerZ);
            double rad = Math.toRadians(angle);
            int r = 34;
            int x = cx + (int) Math.round(Math.sin(rad) * r);
            int y = cy - (int) Math.round(Math.cos(rad) * r);
            boolean blink = (elapsed / 200) % 2 == 0;
            int color = blink ? UiCategory.DANGER.color : UiCategory.DANGER.border;
            g.drawCenteredString(font, "⚠", x, y - 4, color);
            g.drawCenteredString(font, arrowFor(angle), x, y + 6, color);
        }

        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);

        // Mente Analítica: vida y amenaza del enemigo que miras (rango E: también su armadura)
        if (SkillTree.unique(data) == com.pablo.tenseicraft.skills.UniqueSkill.ANALYTIC_MIND) {
            net.minecraft.world.entity.LivingEntity seen = lookedAt(player, 24);
            if (seen != null) {
                Component info = seen.getDisplayName().copy().append(Component.literal("  ♥ "
                        + Math.round(seen.getHealth()) + " / " + Math.round(seen.getMaxHealth()) + "  "))
                        .append(com.pablo.tenseicraft.data.ThreatLevel.determineThreatLevel(seen).getShortBadge());
                g.drawCenteredString(font, info, cx, cy + 14, 0xFFE0E8FF);
                if (data != null && data.getRank().getIndex() >= 1) {
                    g.drawCenteredString(font, Component.translatable("tenseicraft.unique.analytic_mind.armor",
                            Math.round(seen.getArmorValue())), cx, cy + 25, 0xFF9AB0D0);
                }
            }
        }

        // Rastreo: dirección (I) y distancia (II) hacia el objetivo del contrato fijado
        int tracking = SkillTree.level(data, SkillNode.TRACKING);
        if (tracking <= 0) return;
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (quests == null) return;
        String pinned = quests.getPinnedQuestId();
        if (pinned == null || pinned.isEmpty()) return;
        BlockPos target = quests.getQuestTargetPos(pinned);
        if (target == null || !player.level().dimension().equals(net.minecraft.world.level.Level.OVERWORLD)) return;
        float angle = relativeAngle(player, target.getX() + 0.5, target.getZ() + 0.5);
        String text = arrowFor(angle);
        if (tracking >= 2) {
            int dist = (int) Math.sqrt(player.distanceToSqr(target.getX() + 0.5, player.getY(), target.getZ() + 0.5));
            text = text + " " + dist + "m";
        }
        int bossBottom = SkillUnlockedToastClient.getBossBarBottomY();
        int trackY = (bossBottom > 0) ? (bossBottom + 4) : 14;
        g.drawCenteredString(font, text, cx, trackY, UiCategory.forQuestId(pinned).color);
    }
}
