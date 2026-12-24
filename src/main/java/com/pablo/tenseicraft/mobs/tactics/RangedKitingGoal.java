package com.pablo.tenseicraft.mobs.tactics;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * Goal de Formación para combatientes a distancia (arcos y ballestas):
 * Mantiene una distancia óptima de 8 a 12 bloques respecto al objetivo.
 * - Si el objetivo se acerca a menos de 8 bloques, retrocede buscando espacio.
 * - Si está entre 8 y 12 bloques, detiene el avance y hace ligero desplazamiento lateral.
 *
 * No reserva Flag.MOVE ni Flag.LOOK para cooperar sin interrumpir los Goals
 * de disparo de arco/ballesta (RangedBowAttackGoal, RangedCrossbowAttackGoal, etc.).
 */
public class RangedKitingGoal extends Goal {

    // =========================================================================
    // CONSTANTES CONFIGURABLES
    // =========================================================================

    /** Distancia mínima deseada al objetivo en bloques (por debajo retrocede). */
    public static final double MIN_PREFERRED_DISTANCE = 8.0;

    /** Distancia máxima deseada al objetivo en bloques (por encima deja avanzar). */
    public static final double MAX_PREFERRED_DISTANCE = 12.0;

    /** Intervalo de evaluación y ajuste de posición en ticks (sin cálculos por tick). */
    public static final int CHECK_INTERVAL_TICKS = 10;

    /** Multiplicador de velocidad al retroceder de un objetivo cercano. */
    public static final double RETREAT_SPEED_MODIFIER = 1.15;

    /** Intensidad del paso atrás directo con MoveControl cuando retrocede. */
    public static final float BACKPEDAL_STRAFE_FORWARD = -0.55f;

    /** Intensidad del movimiento lateral mientras sostiene el rango 8-12 bloques. */
    public static final float HOLD_STRAFE_SIDE = 0.35f;

    /** Distancia horizontal al buscar posición segura de retroceso. */
    public static final int RETREAT_STEP_XZ = 7;

    /** Rango vertical al buscar posición segura de retroceso. */
    public static final int RETREAT_STEP_Y = 3;

    /** Intervalo en ticks para alternar la dirección lateral de strafe. */
    public static final int STRAFE_FLIP_INTERVAL_TICKS = 60;

    private final PathfinderMob mob;
    private int actionCooldown;
    private float strafeDirection = 1.0f;

    public RangedKitingGoal(PathfinderMob mob) {
        this.mob = mob;
        // Sin flags exclusivas para no cancelar el disparo de arco/ballesta
        this.setFlags(EnumSet.noneOf(Flag.class));
    }

    @Override
    public boolean canUse() {
        if (mob.level().isClientSide() || !mob.isAlive()) {
            return false;
        }
        if (TacticsHelper.isCurrentlyFleeing(mob)) {
            return false;
        }
        if (!TacticsHelper.isRangedCombatant(mob)) {
            return false;
        }
        LivingEntity target = mob.getTarget();
        return target != null && target.isAlive();
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void start() {
        this.actionCooldown = 0;
        this.strafeDirection = mob.getRandom().nextBoolean() ? 1.0f : -1.0f;
    }

    @Override
    public void tick() {
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive()) {
            return;
        }

        if (mob.tickCount % STRAFE_FLIP_INTERVAL_TICKS == 0) {
            strafeDirection = -strafeDirection;
        }

        if (actionCooldown > 0) {
            actionCooldown--;
            return;
        }
        actionCooldown = CHECK_INTERVAL_TICKS;

        double distSq = mob.distanceToSqr(target);
        double minDistSq = MIN_PREFERRED_DISTANCE * MIN_PREFERRED_DISTANCE;
        double maxDistSq = MAX_PREFERRED_DISTANCE * MAX_PREFERRED_DISTANCE;

        if (distSq < minDistSq) {
            // Demasiado cerca (< 8 bloques): retroceder manteniendo la mirada en el objetivo
            mob.getLookControl().setLookAt(target, 30.0F, 30.0F);
            Vec3 awayPos = DefaultRandomPos.getPosAway(mob, RETREAT_STEP_XZ, RETREAT_STEP_Y, target.position());
            if (awayPos != null) {
                mob.getNavigation().moveTo(awayPos.x, awayPos.y, awayPos.z, RETREAT_SPEED_MODIFIER);
            } else {
                mob.getMoveControl().strafe(BACKPEDAL_STRAFE_FORWARD, HOLD_STRAFE_SIDE * strafeDirection);
            }
        } else if (distSq <= maxDistSq) {
            // Dentro de la zona óptima (8-12 bloques): no acercarse más, mantener posición
            if (!mob.getNavigation().isDone()) {
                mob.getNavigation().stop();
            }
            mob.getLookControl().setLookAt(target, 30.0F, 30.0F);
            mob.getMoveControl().strafe(0.0f, HOLD_STRAFE_SIDE * strafeDirection);
        }
        // Si está a más de 12 bloques, deja que su Goal normal se acerque hasta entrar en rango
    }
}
