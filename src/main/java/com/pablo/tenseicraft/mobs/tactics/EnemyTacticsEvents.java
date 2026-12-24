package com.pablo.tenseicraft.mobs.tactics;

import com.pablo.tenseicraft.TenseiCraftMod;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

import java.util.List;

/**
 * Registro de eventos para la IA táctica de enemigos (moral, alarma y formación).
 * - EntityJoinLevelEvent: inyecta los Goals tácticos en mobs hostiles elegibles (excluyendo jefes).
 * - LivingChangeTargetEvent: propaga la alarma a aliados cercanos del mismo tipo/familia.
 * - LivingDeathEvent: registra bajas de aliados cercanos para disparar la comprobación de moral.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class EnemyTacticsEvents {

    // =========================================================================
    // CONSTANTES CONFIGURABLES
    // =========================================================================

    /** Radio en bloques en el que un mob alerta a sus aliados al detectar al jugador. */
    public static final double ALARM_RADIUS = 16.0;

    /** Enfriamiento de alarma por entidad (en ticks) para evitar spam o reacciones en cadena (8 s). */
    public static final long ALARM_COOLDOWN_TICKS = 160L;

    /** Radio en bloques en el que la muerte de un aliado afecta a la moral de los sobrevivientes. */
    public static final double MORALE_ALLY_DEATH_RADIUS = 12.0;

    /** Prioridad del Goal de huida por moral (alta, justo después de flotar). */
    public static final int MORALE_GOAL_PRIORITY = 1;

    /** Prioridad del Goal de posicionamiento para mobs a distancia (8-12 bloques). */
    public static final int RANGED_KITING_GOAL_PRIORITY = 2;

    /** Prioridad del Goal de flanqueo para mobs cuerpo a cuerpo. */
    public static final int MELEE_FLANK_GOAL_PRIORITY = 3;

    private EnemyTacticsEvents() {
    }

    /**
     * Inyecta los Goals de moral y formación al entrar la entidad al mundo (lado servidor).
     * Verifica la lista de Goals activos para no duplicarlos al recargar chunks.
     */
    @SubscribeEvent
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) {
            return;
        }
        if (!TacticsHelper.isEligibleTacticalMob(event.getEntity())) {
            return;
        }

        PathfinderMob mob = (PathfinderMob) event.getEntity();
        boolean alreadyInjected = mob.goalSelector.getAvailableGoals().stream()
                .anyMatch(wrapped -> wrapped.getGoal() instanceof MoraleFleeGoal);
        if (alreadyInjected) {
            return;
        }

        mob.goalSelector.addGoal(MORALE_GOAL_PRIORITY, new MoraleFleeGoal(mob));
        mob.goalSelector.addGoal(RANGED_KITING_GOAL_PRIORITY, new RangedKitingGoal(mob));
        mob.goalSelector.addGoal(MELEE_FLANK_GOAL_PRIORITY, new MeleeFlankGoal(mob));
    }

    /**
     * Alarma táctica: cuando un mob detecta a un jugador, avisa a los aliados de su tipo
     * en un radio de 16 bloques y les asigna el mismo objetivo (con enfriamiento).
     */
    @SubscribeEvent
    public static void onLivingChangeTarget(LivingChangeTargetEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) {
            return;
        }
        LivingEntity newTarget = event.getNewAboutToBeSetTarget();
        if (!(newTarget instanceof Player player) || !player.isAlive() || player.isCreative() || player.isSpectator()) {
            return;
        }
        if (!TacticsHelper.isEligibleTacticalMob(entity)) {
            return;
        }

        PathfinderMob spotter = (PathfinderMob) entity;
        long now = spotter.level().getGameTime();
        CompoundTag spotterData = spotter.getPersistentData();
        if (now < spotterData.getLong(TacticsHelper.NBT_ALARM_COOLDOWN_UNTIL)) {
            return;
        }

        // Marcar enfriamiento antes de propagar para evitar bucles o cascadas
        spotterData.putLong(TacticsHelper.NBT_ALARM_COOLDOWN_UNTIL, now + ALARM_COOLDOWN_TICKS);

        AABB alarmBox = spotter.getBoundingBox().inflate(ALARM_RADIUS);
        List<PathfinderMob> allies = spotter.level().getEntitiesOfClass(
                PathfinderMob.class,
                alarmBox,
                ally -> ally != spotter
                        && ally.isAlive()
                        && ally.getTarget() == null
                        && !TacticsHelper.isExcludedBoss(ally)
                        && TacticsHelper.areTacticalAllies(spotter, ally)
        );

        if (allies.isEmpty()) {
            return;
        }

        int alerted = 0;
        for (PathfinderMob ally : allies) {
            // También ponemos enfriamiento en el aliado alertado para impedir reacciones en cadena
            ally.getPersistentData().putLong(TacticsHelper.NBT_ALARM_COOLDOWN_UNTIL, now + ALARM_COOLDOWN_TICKS);
            ally.setTarget(player);
            alerted++;
        }

        if (alerted > 0 && spotter.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(
                    ParticleTypes.ANGRY_VILLAGER,
                    spotter.getX(), spotter.getEyeY() + 0.5, spotter.getZ(),
                    2, 0.2, 0.1, 0.2, 0.0
            );
        }
    }

    /**
     * Seguimiento de bajas para la moral: cuando muere un mob táctico, registra el suceso
     * en los aliados cercanos (12 bloques) para que MoraleFleeGoal pueda evaluarlo sin escaneos por tick.
     */
    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) {
            return;
        }
        if (!TacticsHelper.isEligibleTacticalMob(entity)) {
            return;
        }

        PathfinderMob fallen = (PathfinderMob) entity;
        long now = fallen.level().getGameTime();

        AABB moraleBox = fallen.getBoundingBox().inflate(MORALE_ALLY_DEATH_RADIUS);
        List<PathfinderMob> nearbyAllies = fallen.level().getEntitiesOfClass(
                PathfinderMob.class,
                moraleBox,
                ally -> ally != fallen
                        && ally.isAlive()
                        && !TacticsHelper.isExcludedBoss(ally)
                        && TacticsHelper.areTacticalAllies(fallen, ally)
        );

        for (PathfinderMob ally : nearbyAllies) {
            CompoundTag data = ally.getPersistentData();
            long prevTick = data.getLong(TacticsHelper.NBT_LAST_ALLY_DEATH_TICK);
            int count = (prevTick > 0L && (now - prevTick) <= MoraleFleeGoal.RECENT_ALLY_DEATH_WINDOW_TICKS)
                    ? data.getInt(TacticsHelper.NBT_ALLY_DEATH_COUNT) + 1
                    : 1;
            data.putLong(TacticsHelper.NBT_LAST_ALLY_DEATH_TICK, now);
            data.putInt(TacticsHelper.NBT_ALLY_DEATH_COUNT, count);
        }
    }
}
