package com.pablo.tenseicraft.mobs.tactics;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.AABB;

import java.util.EnumSet;
import java.util.List;

/**
 * Goal de Formación para combatientes cuerpo a cuerpo:
 * En lugar de avanzar todos en fila recta hacia el objetivo, aplica un desplazamiento
 * lateral (flanqueo por izquierda o derecha) mientras se aproximan, rodeando al jugador.
 * Cuando ya están a distancia de golpe (< MIN_FLANK_DISTANCE), ceden el control total
 * al Goal de ataque cuerpo a cuerpo.
 */
public class MeleeFlankGoal extends Goal {

    // =========================================================================
    // CONSTANTES CONFIGURABLES
    // =========================================================================

    /** Intervalo en ticks entre recálculos de la ruta de flanqueo. */
    public static final int CHECK_INTERVAL_TICKS = 12;

    /** Distancia mínima al objetivo (bloques): más cerca de esto va directo a golpear. */
    public static final double MIN_FLANK_DISTANCE = 3.2;

    /** Distancia máxima al objetivo (bloques): más lejos de esto usa persecución directa. */
    public static final double MAX_FLANK_DISTANCE = 18.0;

    /** Desplazamiento lateral máximo en bloques para abrir el arco de flanqueo. */
    public static final double FLANK_LATERAL_OFFSET = 3.2;

    /** Factor de avance hacia el objetivo desde la posición actual al calcular el punto de flanco. */
    public static final double FLANK_APPROACH_FACTOR = 0.65;

    /** Radio acotado en bloques para comprobar si hay otros aliados cuerpo a cuerpo cerca. */
    public static final double ALLY_CROWD_RADIUS = 6.0;

    /** Velocidad de desplazamiento durante la maniobra de flanqueo. */
    public static final double FLANK_SPEED_MODIFIER = 1.08;

    /** Si es true, solo flanquea cuando hay al menos otro aliado cerca (o siempre si es false). */
    public static final boolean REQUIRE_NEARBY_ALLY = false;

    private final PathfinderMob mob;
    private int updateCooldown;
    private int flankSide; // +1 derecha, -1 izquierda

    public MeleeFlankGoal(PathfinderMob mob) {
        this.mob = mob;
        // Sin flags exclusivas para no cancelar MeleeAttackGoal ni RpgDuelCombatGoal
        this.setFlags(EnumSet.noneOf(Flag.class));
    }

    @Override
    public boolean canUse() {
        if (mob.level().isClientSide() || !mob.isAlive()) {
            return false;
        }
        if (TacticsHelper.isCurrentlyFleeing(mob) || TacticsHelper.isRangedCombatant(mob)) {
            return false;
        }
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive()) {
            return false;
        }
        double distSq = mob.distanceToSqr(target);
        return distSq >= (MIN_FLANK_DISTANCE * MIN_FLANK_DISTANCE)
                && distSq <= (MAX_FLANK_DISTANCE * MAX_FLANK_DISTANCE);
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void start() {
        this.updateCooldown = 0;
        this.flankSide = resolveOrAssignFlankSide();
    }

    @Override
    public void tick() {
        if (updateCooldown > 0) {
            updateCooldown--;
            return;
        }
        updateCooldown = CHECK_INTERVAL_TICKS;

        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive()) {
            return;
        }

        double dx = target.getX() - mob.getX();
        double dz = target.getZ() - mob.getZ();
        double horizDist = Math.hypot(dx, dz);
        if (horizDist < MIN_FLANK_DISTANCE || horizDist > MAX_FLANK_DISTANCE) {
            return;
        }

        // Comprobar aliados cercanos en una AABB pequeña para repartir lados y evitar aglomeración
        int sameSideAllies = 0;
        int totalNearbyAllies = 0;
        AABB crowdBox = mob.getBoundingBox().inflate(ALLY_CROWD_RADIUS);
        List<PathfinderMob> nearbyAllies = mob.level().getEntitiesOfClass(
                PathfinderMob.class,
                crowdBox,
                other -> other != mob
                        && other.isAlive()
                        && !TacticsHelper.isRangedCombatant(other)
                        && TacticsHelper.areTacticalAllies(mob, other)
        );
        for (PathfinderMob ally : nearbyAllies) {
            totalNearbyAllies++;
            int allySide = ally.getPersistentData().getInt(TacticsHelper.NBT_FLANK_SIDE);
            if (allySide == this.flankSide) {
                sameSideAllies++;
            }
        }

        if (REQUIRE_NEARBY_ALLY && totalNearbyAllies == 0) {
            return;
        }

        // Si ya hay demasiados aliados en nuestro mismo flanco, cambiamos al flanco opuesto
        if (sameSideAllies >= 2) {
            this.flankSide = -this.flankSide;
            mob.getPersistentData().putInt(TacticsHelper.NBT_FLANK_SIDE, this.flankSide);
        }

        // Vector normalizado hacia el objetivo y vector perpendicular para el offset lateral
        double dirX = dx / horizDist;
        double dirZ = dz / horizDist;
        double perpX = -dirZ * flankSide;
        double perpZ = dirX * flankSide;

        // El offset lateral se atenúa suavemente al acercarse para cerrar en curva sobre el objetivo
        double distFactor = Math.min(1.0, (horizDist - MIN_FLANK_DISTANCE) / 6.0);
        double lateral = FLANK_LATERAL_OFFSET * distFactor;

        double flankX = mob.getX() + dx * FLANK_APPROACH_FACTOR + perpX * lateral;
        double flankZ = mob.getZ() + dz * FLANK_APPROACH_FACTOR + perpZ * lateral;
        double flankY = target.getY();

        mob.getNavigation().moveTo(flankX, flankY, flankZ, FLANK_SPEED_MODIFIER);
    }

    private int resolveOrAssignFlankSide() {
        CompoundTag data = mob.getPersistentData();
        int stored = data.getInt(TacticsHelper.NBT_FLANK_SIDE);
        if (stored == 1 || stored == -1) {
            return stored;
        }
        int chosen = mob.getRandom().nextBoolean() ? 1 : -1;
        data.putInt(TacticsHelper.NBT_FLANK_SIDE, chosen);
        return chosen;
    }
}
