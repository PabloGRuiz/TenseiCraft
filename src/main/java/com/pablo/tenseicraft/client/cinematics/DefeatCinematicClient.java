package com.pablo.tenseicraft.client.cinematics;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.gui.DefeatCinematicScreen;
import com.pablo.tenseicraft.network.DefeatScenePayload;
import com.pablo.tenseicraft.network.DefeatScenePayload.Stage;
import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Lado cliente de la cinemática conjunta de la derrota: cámara libre con varios planos, pose tumbada del jugador propio
 * (la de los demás llega sincronizada) y la pantalla con franjas y subtítulos ({@link DefeatCinematicScreen}).
 * El ritmo lo marca el servidor ({@code DefeatCinematic}).
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID, value = Dist.CLIENT)
public final class DefeatCinematicClient {

    /** Si el servidor calla tanto tiempo, la escena se cierra sola. */
    private static final long SILENCE_MS = 45_000L;

    private enum Shot { WIDE, LOW, LOW_ALT, OVER, TOP }

    private static final Shot[] DIEGO_SHOTS = {Shot.LOW, Shot.OVER, Shot.LOW_ALT, Shot.WIDE, Shot.LOW, Shot.LOW_ALT,
            Shot.OVER, Shot.TOP, Shot.LOW};
    private static final Shot[] JAKE_SHOTS = {Shot.LOW, Shot.WIDE, Shot.OVER, Shot.LOW_ALT, Shot.WIDE, Shot.LOW};

    @Nullable private static DefeatScenePayload state;
    private static long stageStart;
    private static long lineStart;
    private static long lastPacket;
    @Nullable private static CameraType savedCamera;

    private DefeatCinematicClient() {}

    public static void receive(DefeatScenePayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (payload.stage() == Stage.END) {
            stop(mc);
            return;
        }
        long now = Util.getMillis();
        if (state == null) savedCamera = mc.options.getCameraType();
        boolean sameScene = state != null && state.scene() == payload.scene();
        if (!sameScene || state.stage() != payload.stage()) stageStart = now;
        if (!sameScene || state.stage() != payload.stage() || state.line() != payload.line()) lineStart = now;
        lastPacket = now;
        state = payload;
        applyPose(mc);
        if (!(mc.screen instanceof DefeatCinematicScreen)) mc.setScreen(new DefeatCinematicScreen());
    }

    @Nullable
    public static DefeatScenePayload state() {
        return state;
    }

    public static long stageMillis() {
        return Util.getMillis() - stageStart;
    }

    public static long lineMillis() {
        return Util.getMillis() - lineStart;
    }

    private static void stop(Minecraft mc) {
        if (state == null) return;
        state = null;
        if (savedCamera != null) mc.options.setCameraType(savedCamera);
        savedCamera = null;
        if (mc.player != null && mc.player.getForcedPose() == Pose.SLEEPING) mc.player.setForcedPose(null);
        if (mc.screen instanceof DefeatCinematicScreen) mc.setScreen(null);
    }

    private static void applyPose(Minecraft mc) {
        if (mc.player == null || state == null) return;
        boolean lying = state.stage().isLying();
        if (lying) mc.player.setForcedPose(Pose.SLEEPING);
        else if (mc.player.getForcedPose() == Pose.SLEEPING) mc.player.setForcedPose(null);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (state == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || Util.getMillis() - lastPacket > SILENCE_MS) {
            stop(mc);
            return;
        }
        applyPose(mc);
        // En tercera persona se dibuja el cuerpo propio y no la mano
        if (freeCamera() && mc.options.getCameraType() != CameraType.THIRD_PERSON_BACK) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (mc.screen == null) mc.setScreen(new DefeatCinematicScreen());
    }

    // --- Cámara ---

    private static boolean freeCamera() {
        return state != null && state.stage() != Stage.GATHER && state.stage() != Stage.END;
    }

    private static Shot shot() {
        int line = state.line();
        if (state.stage() == Stage.JAKE) return JAKE_SHOTS[Math.floorMod(line, JAKE_SHOTS.length)];
        if (state.stage() == Stage.WAKE) return Shot.TOP;
        if (state.stage() == Stage.DARK) return Shot.LOW;
        return line < 0 ? Shot.WIDE : DIEGO_SHOTS[Math.floorMod(line, DIEGO_SHOTS.length)];
    }

    /** Hacia dónde mira el plano actual. */
    private static Vec3 target() {
        Vec3 speaker = state.speaker();
        return switch (shot()) {
            case WIDE -> speaker.add(0.0D, 1.0D, 0.0D);
            case LOW, LOW_ALT -> speaker.add(0.0D, 1.55D, 0.0D);
            case OVER, TOP -> state.group().add(0.0D, state.stage() == Stage.JAKE ? 1.1D : 0.2D, 0.0D);
        };
    }

    /** Posición de la cámara durante la cinemática, o null para dejar la normal. La llama {@code CameraMixin}. */
    @Nullable
    public static Vec3 cameraPosition() {
        Minecraft mc = Minecraft.getInstance();
        if (!freeCamera() || mc.level == null || mc.player == null) return null;
        Vec3 speaker = state.speaker();
        Vec3 group = state.group();
        Vec3 flat = new Vec3(speaker.x - group.x, 0.0D, speaker.z - group.z);
        Vec3 dir = flat.lengthSqr() < 1.0E-4D ? new Vec3(0.0D, 0.0D, 1.0D) : flat.normalize(); // del grupo a quien habla
        Vec3 side = new Vec3(-dir.z, 0.0D, dir.x);
        double drift = Math.min(12.0D, lineMillis() / 1000.0D) * 0.1D; // travelling lento
        boolean jake = state.stage() == Stage.JAKE;
        Vec3 pos = switch (shot()) {
            case WIDE -> group.subtract(dir.scale(5.5D - drift)).add(side.scale(1.5D)).add(0.0D, 3.2D, 0.0D);
            case LOW -> speaker.subtract(dir.scale(2.4D - drift * 0.5D)).add(side.scale(1.1D)).add(0.0D, jake ? 1.5D : 0.6D, 0.0D);
            case LOW_ALT -> speaker.subtract(dir.scale(2.2D)).subtract(side.scale(1.3D - drift * 0.5D))
                    .add(0.0D, jake ? 1.6D : 0.9D, 0.0D);
            case OVER -> speaker.add(dir.scale(2.0D)).add(side.scale(1.2D - drift * 0.5D)).add(0.0D, 2.4D, 0.0D);
            case TOP -> group.add(side.scale(2.0D + drift)).subtract(dir.scale(1.5D)).add(0.0D, 6.0D - drift, 0.0D);
        };
        // Nunca dentro de una pared: se acerca al objetivo hasta quedar a la vista
        Vec3 from = target();
        BlockHitResult hit = mc.level.clip(new ClipContext(from, pos, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        if (hit.getType() != HitResult.Type.MISS) {
            Vec3 back = from.subtract(hit.getLocation());
            pos = hit.getLocation().add(back.normalize().scale(Math.min(0.3D, back.length() * 0.5D)));
        }
        return pos;
    }

    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        Vec3 pos = cameraPosition();
        if (pos == null) return;
        Vec3 look = target().subtract(pos);
        double flat = Math.hypot(look.x, look.z);
        event.setYaw((float) (Mth.atan2(look.z, look.x) * Mth.RAD_TO_DEG) - 90.0F);
        event.setPitch((float) -(Mth.atan2(look.y, flat) * Mth.RAD_TO_DEG));
        event.setRoll(0.0F);
    }

    // --- Dibujo ---

    @SubscribeEvent
    public static void onRenderHud(RenderGuiEvent.Pre event) {
        if (state != null) event.setCanceled(true);
    }

    /** Tumbado sin cama: el modelo se hundiría dos píxeles en el suelo. */
    private static boolean isLyingOnFloor(Player player) {
        return player.hasPose(Pose.SLEEPING) && player.getSleepingPos().isEmpty();
    }

    @SubscribeEvent
    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        if (isLyingOnFloor(event.getEntity())) event.getPoseStack().translate(0.0D, 0.14D, 0.0D);
    }

    @SubscribeEvent
    public static void onRenderPlayerPost(RenderPlayerEvent.Post event) {
        if (isLyingOnFloor(event.getEntity())) event.getPoseStack().translate(0.0D, -0.14D, 0.0D);
    }

    /** Los compañeros NPC tumbados, igual que los jugadores. */
    private static boolean isLyingCompanion(LivingEntity entity) {
        return state != null && !(entity instanceof Player) && entity.hasPose(Pose.SLEEPING) && entity.getSleepingPos().isEmpty();
    }

    @SubscribeEvent
    public static void onRenderLivingPre(RenderLivingEvent.Pre<?, ?> event) {
        if (isLyingCompanion(event.getEntity())) event.getPoseStack().translate(0.0D, 0.14D, 0.0D);
    }

    @SubscribeEvent
    public static void onRenderLivingPost(RenderLivingEvent.Post<?, ?> event) {
        if (isLyingCompanion(event.getEntity())) event.getPoseStack().translate(0.0D, -0.14D, 0.0D);
    }
}
