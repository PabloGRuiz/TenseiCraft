package com.pablo.tenseicraft.client.cinematics;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.court.CourtProgress.DuelKind;
import com.pablo.tenseicraft.entities.ErikaEntity;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

import java.util.List;

/**
 * Erika corta el paso: franjas de cine, cámara fija en ella, subtítulos y la liberación de su grimorio antes del
 * duelo. Solo la ve el jugador retado; el resto del servidor ve la escena desde fuera.
 * <p>
 * También el despertar antimagia: su último hechizo se deshace, la cámara mira de frente al jugador mientras aparece
 * su grimorio sin magia y vuelve a Erika, sorprendida, antes de su diálogo.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID, value = Dist.CLIENT)
public final class ErikaDuelCinematicClient {

    private static boolean active = false;
    private static ErikaEntity erika = null;
    private static CameraType savedCameraType = CameraType.FIRST_PERSON;

    private ErikaDuelCinematicClient() {
    }

    public static boolean isActive() {
        return active;
    }

    private static void stop(Minecraft mc) {
        if (!active) return;
        active = false;
        erika = null;
        if (mc.player != null) mc.options.setCameraType(savedCameraType);
    }

    @SubscribeEvent
    public static void onMovementInput(MovementInputUpdateEvent event) {
        if (!active) return;
        var input = event.getInput();
        input.forwardImpulse = 0.0F;
        input.leftImpulse = 0.0F;
        input.up = false;
        input.down = false;
        input.left = false;
        input.right = false;
        input.jumping = false;
        input.shiftKeyDown = false;
    }

    @SubscribeEvent
    public static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        if (!active) return;
        event.setCanceled(true);
        event.setSwingHand(false);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            stop(mc);
            return;
        }
        int myId = mc.player.getId();
        List<ErikaEntity> found = mc.level.getEntitiesOfClass(ErikaEntity.class,
                mc.player.getBoundingBox().inflate(48.0D),
                e -> e.isAlive() && (e.isInChallengeCinematic() || e.isInAwakeningCinematic())
                        && e.getDuelTargetEntityId() == myId);
        if (found.isEmpty()) {
            stop(mc);
            return;
        }
        if (!active) {
            savedCameraType = mc.options.getCameraType();
            if (savedCameraType != CameraType.FIRST_PERSON) mc.options.setCameraType(CameraType.FIRST_PERSON);
            active = true;
        }
        erika = found.get(0);
        // Despertar: plano frontal del jugador mientras aparece su grimorio
        CameraType wanted = frontShot() ? CameraType.THIRD_PERSON_FRONT : CameraType.FIRST_PERSON;
        if (mc.options.getCameraType() != wanted) mc.options.setCameraType(wanted);

        Vec3 eye = mc.player.getEyePosition(1.0F);
        Vec3 dir = erika.position().add(0.0, 1.45, 0.0).subtract(eye);
        double horiz = Math.hypot(dir.x, dir.z);
        if (horiz > 1.0E-4) {
            mc.player.setYRot((float) (Math.atan2(dir.z, dir.x) * (180.0 / Math.PI)) - 90.0F);
            mc.player.setXRot((float) -(Math.atan2(dir.y, horiz) * (180.0 / Math.PI)));
        }
    }

    private static boolean awakening() {
        return erika != null && erika.isInAwakeningCinematic();
    }

    private static boolean frontShot() {
        if (!awakening()) return false;
        int t = erika.getCinematicTicks();
        return t <= ErikaEntity.AWAKEN_FRONT_TICK && t > ErikaEntity.AWAKEN_BACK_TICK;
    }

    private static float zoom(int remaining) {
        if (awakening()) {
            int elapsed = Math.max(0, ErikaEntity.AWAKEN_TICKS - remaining);
            float f = Mth.clamp(elapsed / 12.0F, 0.0F, 1.0F);
            return f * f * (3.0F - 2.0F * f);
        }
        int elapsed = Math.max(0, ErikaEntity.CHALLENGE_TICKS - remaining);
        float f;
        if (elapsed < 16) f = elapsed / 16.0F;
        else if (remaining < 12) f = remaining / 12.0F;
        else f = 1.0F;
        f = Mth.clamp(f, 0.0F, 1.0F);
        return f * f * (3.0F - 2.0F * f);
    }

    @SubscribeEvent
    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (!active || erika == null || !erika.isAlive() || frontShot()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        float partial = (float) event.getPartialTick();
        Vec3 cam = mc.player.getEyePosition(partial);
        Vec3 dir = erika.getPosition(partial).add(0.0, 1.45, 0.0).subtract(cam);
        double horiz = Math.hypot(dir.x, dir.z);
        if (horiz < 1.0E-4) return;
        float z = zoom(erika.getCinematicTicks());
        float time = mc.player.tickCount + partial;
        event.setYaw((float) (Math.atan2(dir.z, dir.x) * (180.0 / Math.PI)) - 90.0F + Mth.sin(time * 0.05F) * 0.8F * z);
        event.setPitch((float) -(Math.atan2(dir.y, horiz) * (180.0 / Math.PI)) + Mth.cos(time * 0.04F) * 0.5F * z);
    }

    @SubscribeEvent
    public static void onComputeFov(ViewportEvent.ComputeFov event) {
        if (!active || erika == null || !erika.isAlive()) return;
        if (frontShot()) return;
        float z = zoom(erika.getCinematicTicks());
        // Se acerca un poco más cuando libera el grimorio (o cuando ve deshacerse su hechizo)
        double factor = awakening()
                ? (erika.getCinematicTicks() <= ErikaEntity.AWAKEN_NULLIFY_TICK ? 0.58D : 0.7D)
                : erika.getCinematicTicks() <= ErikaEntity.GRIMOIRE_RELEASE_TICK ? 0.62D : 0.74D;
        event.setFOV(Mth.lerp(z, event.getFOV(), Math.max(34.0D, event.getFOV() * factor)));
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiLayerEvent.Post event) {
        if (!active || erika == null || !erika.isAlive()) return;
        if (!event.getName().equals(VanillaGuiLayers.HOTBAR)) return;
        Minecraft mc = Minecraft.getInstance();
        GuiGraphics g = event.getGuiGraphics();
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();
        int rem = erika.getCinematicTicks();
        int barH = Math.round(sh * 0.12F * zoom(rem));
        if (barH > 0) {
            g.fill(0, 0, sw, barH, 0xFF07080C);
            g.fill(0, sh - barH, sw, sh, 0xFF07080C);
            g.fill(0, barH, sw, barH + 1, 0xAAE8E8F0);
            g.fill(0, sh - barH - 1, sw, sh - barH, 0xAAE8E8F0);
        }
        Component sub;
        if (awakening()) {
            if (frontShot() || rem <= 0) return;
            String line = rem > ErikaEntity.AWAKEN_NULLIFY_TICK ? "line1"
                    : rem > ErikaEntity.AWAKEN_FRONT_TICK ? "line2" : "line3";
            sub = Component.translatable("tenseicraft.erika.cine.awaken." + line);
        } else {
            String kind = switch (erika.getDuelKind()) {
                case ASCENSION -> "ascension";
                case COURT -> "court";
                default -> "entry";
            };
            String line = rem > 80 ? "line1" : (rem > ErikaEntity.GRIMOIRE_RELEASE_TICK ? "line2" : "line3");
            sub = Component.translatable("tenseicraft.erika.cine." + kind + "." + line);
        }
        int y = sh - Math.max(barH, 32) - 18;
        g.drawCenteredString(mc.font, Component.literal("Erika").withStyle(s -> s.withColor(0xE8E8F0).withBold(true)),
                sw / 2, y - 12, 0xFFFFFFFF);
        g.drawCenteredString(mc.font, sub, sw / 2, y, 0xFFF0F0FF);
    }
}
