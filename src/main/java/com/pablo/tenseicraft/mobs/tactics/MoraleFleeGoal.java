package com.pablo.tenseicraft.mobs.tactics;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;

/**
 * Goal de Moral y Huida táctica:
 * Cuando un mob baja del 25% de su vida máxima y sus aliados cercanos (12 bloques)
 * han caído recientemente, puede romper formación y huir durante 4-6 segundos.
 * Los mobs de rango alto (A/S+) tienen una probabilidad mucho menor de huir.
 * Al terminar el tiempo de huida, retoma el combate normalmente con enfriamiento.
 */
public class MoraleFleeGoal extends Goal {

    // =========================================================================
    // CONSTANTES CONFIGURABLES
    // =========================================================================

    /** Umbral de vida restante por debajo del cual puede activarse el pánico (25%). */
    public static final float LOW_HEALTH_RATIO = 0.25f;

    /** Radio en bloques para comprobar aliados sobrevivientes cercanos. */
    public static final double ALLY_CHECK_RADIUS = 12.0;

    /** Ventana de tiempo (en ticks) durante la que cuenta la caída reciente de un aliado (10 s). */
    public static final long RECENT_ALLY_DEATH_WINDOW_TICKS = 200L;

    /** Duración mínima de la huida en ticks (4 segundos). */
    public static final int MIN_FLEE_TICKS = 80;

    /** Duración máxima de la huida en ticks (6 segundos). */
    public static final int MAX_FLEE_TICKS = 120;

    /** Enfriamiento tras terminar de huir antes de poder volver a entrar en pánico (12 s). */
    public static final long FLEE_COOLDOWN_TICKS = 240L;

    /** Enfriamiento corto cuando el mob resiste el pánico para no tirar dados cada pocos ticks (3 s). */
    public static final long RESIST_ROLL_COOLDOWN_TICKS = 60L;

    /** Intervalo de evaluación en ticks para evitar búsquedas por tick. */
    public static final int CHECK_INTERVAL_TICKS = 15;

    /** Intervalo en ticks para recalcular ruta de huida mientras corre. */
    public static final int REPATH_INTERVAL_TICKS = 15;

    /** Probabilidad base de huir para mobs normales (55%). */
    public static final float BASE_FLEE_CHANCE = 0.55f;

    /** Probabilidad reducida de huir para mobs de rango alto A/S+ (15%). */
    public static final float HIGH_RANK_FLEE_CHANCE = 0.15f;

    /** Multiplicador de velocidad al huir. */
    public static final double FLEE_SPEED_MODIFIER = 1.25;

    /** Distancia horizontal buscada al calcular un punto seguro de huida. */
    public static final int FLEE_DISTANCE_XZ = 14;

    /** Rango vertical buscado al calcular un punto seguro de huida. */
    public static final int FLEE_DISTANCE_Y = 4;

    /** Número máximo de aliados vivos cercanos para considerar que "sus aliados cayeron". */
    public static final int MAX_SURVIVING_ALLIES_TO_PANIC = 1;

    private final PathfinderMob mob;
    private LivingEntity threat;
    private Vec3 fleeTargetPos;
    private long fleeEndTick;
    private int repathCooldown;

    public MoraleFleeGoal(PathfinderMob mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        // Evaluación periódica por intervalo para cuidar el rendimiento
        if (mob.tickCount % CHECK_INTERVAL_TICKS != 0) {
            return false;
        }
        if (mob.level().isClientSide() || !mob.isAlive()) {
            return false;
        }
        if (mob.getHealth() > mob.getMaxHealth() * LOW_HEALTH_RATIO) {
            return false;
        }

        long now = mob.level().getGameTime();
        CompoundTag data = mob.getPersistentData();
        if (now < data.getLong(TacticsHelper.NBT_FLEE_COOLDOWN_UNTIL)) {
            return false;
        }

        // Debe haber caído al menos un aliado cercano recientemente
        long lastDeathTick = data.getLong(TacticsHelper.NBT_LAST_ALLY_DEATH_TICK);
        if (lastDeathTick <= 0L || (now - lastDeathTick) > RECENT_ALLY_DEATH_WINDOW_TICKS) {
            return false;
        }

        LivingEntity attacker = resolveThreat();
        if (attacker == null || !attacker.isAlive()) {
            return false;
        }

        // Comprobar con AABB acotada cuántos aliados siguen en pie cerca
        int survivingAllies = countNearbySurvivingAllies();
        if (survivingAllies > MAX_SURVIVING_ALLIES_TO_PANIC) {
            return false;
        }

        // Tirada de moral (menor probabilidad en rango A/S+)
        float fleeChance = TacticsHelper.isHighRank(mob) ? HIGH_RANK_FLEE_CHANCE : BASE_FLEE_CHANCE;
        if (mob.getRandom().nextFloat() > fleeChance) {
            data.putLong(TacticsHelper.NBT_FLEE_COOLDOWN_UNTIL, now + RESIST_ROLL_COOLDOWN_TICKS);
            return false;
        }

        Vec3 awayPos = findFleePosition(attacker);
        if (awayPos == null) {
            return false;
        }

        this.threat = attacker;
        this.fleeTargetPos = awayPos;
        return true;
    }

    @Override
    public void start() {
        long now = mob.level().getGameTime();
        int duration = MIN_FLEE_TICKS + mob.getRandom().nextInt(MAX_FLEE_TICKS - MIN_FLEE_TICKS + 1);
        this.fleeEndTick = now + duration;
        this.repathCooldown = REPATH_INTERVAL_TICKS;

        mob.getPersistentData().putLong(TacticsHelper.NBT_FLEE_UNTIL_TICK, this.fleeEndTick);
        if (fleeTargetPos != null) {
            mob.getNavigation().moveTo(fleeTargetPos.x, fleeTargetPos.y, fleeTargetPos.z, FLEE_SPEED_MODIFIER);
        }

        // Señal visual discreta de ruptura de moral
        if (mob.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(
                    ParticleTypes.SMOKE,
                    mob.getX(), mob.getEyeY() + 0.35, mob.getZ(),
                    5, 0.25, 0.15, 0.25, 0.02
            );
        }
    }

    @Override
    public boolean canContinueToUse() {
        if (!mob.isAlive() || mob.level().isClientSide()) {
            return false;
        }
        if (mob.level().getGameTime() >= fleeEndTick) {
            return false;
        }
        return threat != null && threat.isAlive();
    }

    @Override
    public void tick() {
        if (threat == null || !threat.isAlive()) {
            return;
        }

        repathCooldown--;
        if (repathCooldown <= 0 || mob.getNavigation().isDone()) {
            repathCooldown = REPATH_INTERVAL_TICKS;
            Vec3 awayPos = findFleePosition(threat);
            if (awayPos != null) {
                this.fleeTargetPos = awayPos;
                mob.getNavigation().moveTo(awayPos.x, awayPos.y, awayPos.z, FLEE_SPEED_MODIFIER);
            }
        }
    }

    @Override
    public void stop() {
        long now = mob.level().getGameTime();
        CompoundTag data = mob.getPersistentData();
        data.putLong(TacticsHelper.NBT_FLEE_UNTIL_TICK, 0L);
        data.putLong(TacticsHelper.NBT_FLEE_COOLDOWN_UNTIL, now + FLEE_COOLDOWN_TICKS);

        // Si el atacante sigue vivo, vuelve a pelear contra él
        if (threat != null && threat.isAlive() && mob.getTarget() == null) {
            mob.setTarget(threat);
        }
        this.threat = null;
        this.fleeTargetPos = null;
    }

    private LivingEntity resolveThreat() {
        LivingEntity currentTarget = mob.getTarget();
        if (currentTarget != null && currentTarget.isAlive()) {
            return currentTarget;
        }
        return mob.getLastHurtByMob();
    }

    private int countNearbySurvivingAllies() {
        AABB box = mob.getBoundingBox().inflate(ALLY_CHECK_RADIUS);
        List<PathfinderMob> nearby = mob.level().getEntitiesOfClass(
                PathfinderMob.class,
                box,
                other -> other != mob && other.isAlive() && TacticsHelper.areTacticalAllies(mob, other)
        );
        return nearby.size();
    }

    private Vec3 findFleePosition(LivingEntity fromEntity) {
        Vec3 pos = DefaultRandomPos.getPosAway(mob, FLEE_DISTANCE_XZ, FLEE_DISTANCE_Y, fromEntity.position());
        if (pos != null) {
            return pos;
        }
        // Respaldo simple en dirección opuesta al atacante si no encontró punto aleatorio
        Vec3 awayDir = mob.position().subtract(fromEntity.position());
        double horizLen = Math.hypot(awayDir.x, awayDir.z);
        if (horizLen < 0.001) {
            return null;
        }
        double scale = 10.0 / horizLen;
        return new Vec3(mob.getX() + awayDir.x * scale, mob.getY(), mob.getZ() + awayDir.z * scale);
    }
}
