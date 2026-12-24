package com.pablo.tenseicraft.entities.ai;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.entities.AdventurerNpcEntity;
import com.pablo.tenseicraft.entities.TownswomanNpcEntity;
import com.pablo.tenseicraft.mobs.BossScalingHandler;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Reacción al peligro en los asentamientos:
 *  - los civiles (aldeanos y pueblerinas) gritan y huyen de los monstruos cercanos;
 *  - los guardias de las puertas dan la alarma, salen a defenderlos y agradecen al jugador que los ayuda.
 * Solo se revisa alrededor de los jugadores, una vez por segundo.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class CivilianDangerEvents {

    /** Radio alrededor de cada jugador en el que se revisan civiles. */
    public static final double SCAN_RADIUS = 32.0D;
    /** Un monstruo a esta distancia de un civil lo pone en peligro. */
    public static final double DANGER_RADIUS = 7.0D;
    /** Los guardias acuden desde esta distancia. */
    public static final double GUARD_ASSIST_RADIUS = 24.0D;
    /** Enfriamiento del grito de un civil. */
    public static final long FLEE_BARK_COOLDOWN = 300L;

    private static final String TAG_FLEE_BARK_AT = "TenseiCivilianFleeBarkAt";

    private CivilianDangerEvents() {
    }

    public static boolean isCivilian(LivingEntity e) {
        return e instanceof AbstractVillager || e instanceof TownswomanNpcEntity;
    }

    public static boolean isGuard(LivingEntity e) {
        return e instanceof AdventurerNpcEntity adv && adv.isGateGuard() && !adv.isHired();
    }

    private static boolean isThreat(LivingEntity e) {
        return e instanceof Enemy && e.isAlive() && !BossScalingHandler.isBoss(e);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % 20 != 7) return;
        for (ServerLevel level : event.getServer().getAllLevels()) {
            if (level.players().isEmpty()) continue;
            Set<LivingEntity> seen = new HashSet<>();
            long now = level.getGameTime();
            for (ServerPlayer player : level.players()) {
                if (player.isSpectator()) continue;
                List<LivingEntity> civilians = level.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(SCAN_RADIUS, 12.0D, SCAN_RADIUS),
                        e -> e.isAlive() && isCivilian(e));
                for (LivingEntity civ : civilians) {
                    if (!seen.add(civ)) continue;
                    Mob threat = nearestThreat(level, civ);
                    if (threat == null) continue;
                    reactCivilian(civ, threat, now);
                    callGuards(level, civ, threat);
                }
            }
        }
    }

    private static Mob nearestThreat(ServerLevel level, LivingEntity civ) {
        Mob best = null;
        double bestD = Double.MAX_VALUE;
        for (Mob m : level.getEntitiesOfClass(Mob.class, civ.getBoundingBox().inflate(DANGER_RADIUS),
                m -> isThreat(m) && m.hasLineOfSight(civ))) {
            double d = m.distanceToSqr(civ);
            if (d < bestD) {
                bestD = d;
                best = m;
            }
        }
        return best;
    }

    private static void reactCivilian(LivingEntity civ, Mob threat, long now) {
        if (now - civ.getPersistentData().getLong(TAG_FLEE_BARK_AT) > FLEE_BARK_COOLDOWN && civ instanceof Mob m) {
            civ.getPersistentData().putLong(TAG_FLEE_BARK_AT, now);
            NpcSocial.bark(m, "tenseicraft.npc.bark.citizen.flee", true);
        }
        // Las pueblerinas huyen con su IA de navegación; los aldeanos ya entran en pánico con su propio cerebro
        if (civ instanceof TownswomanNpcEntity tw && !tw.isSleeping()) {
            Vec3 away = DefaultRandomPos.getPosAway(tw, 10, 4, threat.position());
            if (away != null) tw.getNavigation().moveTo(away.x, away.y, away.z, 1.4D);
        }
    }

    private static void callGuards(ServerLevel level, LivingEntity civ, Mob threat) {
        for (PathfinderMob g : level.getEntitiesOfClass(PathfinderMob.class, civ.getBoundingBox().inflate(GUARD_ASSIST_RADIUS),
                g -> g.isAlive() && isGuard(g) && g.getTarget() == null)) {
            g.setTarget(threat); // el aviso lo da onGuardTarget
        }
    }

    /** Un guardia que pasa de tranquilo a pelear contra un monstruo da la alarma. */
    @SubscribeEvent
    public static void onGuardTarget(LivingChangeTargetEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        if (!(event.getEntity() instanceof PathfinderMob guard) || !isGuard(guard)) return;
        LivingEntity next = event.getNewAboutToBeSetTarget();
        if (guard.getTarget() == null && next != null && isThreat(next)) {
            NpcSocial.bark(guard, "tenseicraft.npc.bark.guard.alarm", false);
        }
    }

    /** Si el jugador mata a un monstruo que un guardia estaba enfrentando, el guardia se lo agradece. */
    @SubscribeEvent
    public static void onThreatKilled(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (dead.level().isClientSide() || !isThreat(dead)) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer)) return;
        for (PathfinderMob g : dead.level().getEntitiesOfClass(PathfinderMob.class, dead.getBoundingBox().inflate(16.0D),
                g -> g.isAlive() && isGuard(g) && g.getTarget() == dead)) {
            if (g.getRandom().nextFloat() < 0.6F) NpcSocial.bark(g, "tenseicraft.npc.bark.guard.thanks", false);
            break;
        }
    }
}
