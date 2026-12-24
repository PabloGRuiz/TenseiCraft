package com.pablo.tenseicraft.entities.ai;

import com.pablo.tenseicraft.network.CombatFeedbackPayload;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jetbrains.annotations.Nullable;

/**
 * Ataque pesado de jefe con aviso previo: muestra el telegraph en el suelo, espera la carga y ejecuta la acción
 * sobre el punto o la dirección fijados al empezar, de modo que moverse a tiempo siempre sirve para esquivar.
 * El estado es transitorio: si el jefe se descarga a mitad de carga, el ataque simplemente se pierde.
 */
public final class TelegraphedAttack {

    /** Rojo peligro: cargas, golpes físicos y flechas. */
    public static final int DANGER = 0xFF3344;
    /** Violeta abisal: ataques de sombra y del vacío. */
    public static final int ABYSS = 0xBB44FF;

    /** Jugadores a esta distancia notan la sacudida cuando el ataque detona. */
    private static final double SHAKE_RANGE = 14.0D;

    private final Mob mob;
    private int ticksLeft = 0;
    private boolean rooted = false;
    @Nullable
    private Runnable action = null;

    public TelegraphedAttack(Mob mob) {
        this.mob = mob;
    }

    /** @param rooted si el jefe se queda quieto mientras carga (embestidas y golpes de área) */
    public void start(int windupTicks, boolean rooted, Runnable action) {
        this.ticksLeft = Math.max(1, windupTicks);
        this.rooted = rooted;
        this.action = action;
        // Mente Analítica · Lectura: avisa a quien sabe leer los ataques cargados
        com.pablo.tenseicraft.skills.UniqueEffects.onTelegraph(this.mob, this.ticksLeft);
        // Los compañeros del jugador saltan fuera del golpe justo antes de que caiga
        CompanionTactics.onTelegraph(this.mob, this.ticksLeft);
    }

    public void cancel() {
        this.action = null;
        this.ticksLeft = 0;
        this.rooted = false;
    }

    public boolean isCharging() {
        return this.action != null;
    }

    public boolean isRooted() {
        return this.action != null && this.rooted;
    }

    /** Avanza la carga. Devuelve true mientras haya un ataque en curso (incluido el tick en que se ejecuta). */
    public boolean tick() {
        if (this.action == null) return false;
        if (this.rooted) {
            this.mob.getNavigation().stop();
            this.mob.setDeltaMovement(0.0D, this.mob.getDeltaMovement().y, 0.0D);
        }
        if (--this.ticksLeft <= 0) {
            Runnable run = this.action;
            cancel();
            run.run();
            onFire();
        }
        return true;
    }

    /** Sacude la cámara de los jugadores cercanos cuando el ataque cargado se ejecuta. */
    private void onFire() {
        if (!(this.mob.level() instanceof ServerLevel level) || !this.mob.isAlive()) return;
        for (ServerPlayer player : level.getPlayers(p -> p.distanceToSqr(this.mob) <= SHAKE_RANGE * SHAKE_RANGE
                && !p.isSpectator())) {
            CombatFeedbackPayload.sendCameraShake(player, 0.70F, 10);
        }
    }

    // ---------------------------------------------------------------------
    // Avisos en el suelo
    // ---------------------------------------------------------------------

    public static void circle(ServerLevel level, Vec3 pos, int color, double radius, int ticks) {
        SpawnVfx3dPayload.sendTelegraphCircle(level, pos.x, groundY(level, pos), pos.z, color, (float) radius, ticks);
    }

    public static void line(ServerLevel level, Vec3 from, Vec3 dir, int color, double length, int ticks) {
        float yaw = (float) Math.toDegrees(Math.atan2(dir.z, dir.x)) - 90.0F;
        SpawnVfx3dPayload.sendTelegraphLine(level, from.x, groundY(level, from), from.z, yaw, color, (float) length, ticks);
    }

    public static void target(ServerLevel level, Vec3 pos, int color, double radius, int ticks) {
        SpawnVfx3dPayload.sendTelegraphTarget(level, pos.x, groundY(level, pos), pos.z, color, (float) radius, ticks);
    }

    /** Altura del suelo bajo el punto, para que el aviso no flote si el objetivo está saltando. */
    private static double groundY(ServerLevel level, Vec3 pos) {
        BlockHitResult hit = level.clip(new ClipContext(pos.add(0.0D, 0.5D, 0.0D), pos.add(0.0D, -12.0D, 0.0D),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
        return (hit.getType() == HitResult.Type.MISS ? pos.y : hit.getLocation().y) + 0.02D;
    }

    // ---------------------------------------------------------------------
    // Geometría
    // ---------------------------------------------------------------------

    /** Dirección horizontal unitaria hacia el objetivo. */
    public static Vec3 flatDirection(Vec3 from, Vec3 to) {
        Vec3 flat = new Vec3(to.x - from.x, 0.0D, to.z - from.z);
        return flat.lengthSqr() < 1.0E-4D ? new Vec3(0.0D, 0.0D, 1.0D) : flat.normalize();
    }

    /** Alcance aproximado de una embestida: lo que recorre el impulso inicial más el alcance del arma. */
    public static double dashReach(double speed) {
        return speed * 4.2D + 2.0D;
    }

    /** Ticks que tarda un proyectil en llegar, para que la retícula se cierre justo al impactar. */
    public static int flightTicks(Vec3 from, Vec3 to, double speed) {
        return (int) Math.min(20.0D, from.distanceTo(to) / speed);
    }

    /** Indica si la entidad sigue dentro del círculo marcado. */
    public static boolean isInside(Entity entity, Vec3 center, double radius) {
        double dx = entity.getX() - center.x;
        double dz = entity.getZ() - center.z;
        double r = radius + entity.getBbWidth() * 0.5D;
        return dx * dx + dz * dz <= r * r && Math.abs(entity.getY() - center.y) <= 3.0D;
    }
}
