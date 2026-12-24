package com.pablo.tenseicraft.entities.ai;

import com.pablo.tenseicraft.network.NpcBarkPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Cuando un jugador llega cerca (tras haber estado lejos un rato), el NPC lo mira y le dice una línea
 * en un globo sobre la cabeza. La línea la elige el cliente según el estado de misiones del jugador.
 */
public class NpcGreetGoal extends Goal {

    private static final double GREET_RANGE = 6.0;
    /** El jugador tiene que haberse alejado al menos este tiempo para que cuente como "llegada". */
    private static final long AWAY_TICKS = 20L * 60;
    /** Mínimo entre dos saludos al mismo jugador. */
    private static final long GREET_COOLDOWN = 20L * 180;
    private static final int LOOK_TICKS = 50;

    private final PathfinderMob npc;
    private ServerPlayer target;
    private int lookTicks;
    private int scanCooldown;

    public NpcGreetGoal(PathfinderMob npc) {
        this.npc = npc;
        this.setFlags(EnumSet.of(Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (--scanCooldown > 0) return false;
        scanCooldown = 10;
        if (NpcSocial.typeOf(npc) == null) return false; // p. ej. un aventurero contratado
        boolean busy = npc.getTarget() != null || npc.isSleeping() || NpcSocial.isTalking(npc);

        long now = npc.level().getGameTime();
        Map<UUID, Long> near = NpcSocial.LAST_NEAR.computeIfAbsent(npc.getUUID(), k -> new HashMap<>());
        Map<UUID, Long> greeted = NpcSocial.LAST_GREET.computeIfAbsent(npc.getUUID(), k -> new HashMap<>());

        ServerPlayer chosen = null;
        double best = Double.MAX_VALUE;
        for (Player p : npc.level().players()) {
            if (!(p instanceof ServerPlayer sp) || sp.isSpectator() || sp.isInvisible()) continue;
            double d = sp.distanceToSqr(npc);
            if (d > GREET_RANGE * GREET_RANGE) continue;
            Long lastNear = near.put(sp.getUUID(), now);
            boolean arrived = lastNear == null || now - lastNear > AWAY_TICKS;
            Long lastGreet = greeted.get(sp.getUUID());
            boolean cooled = lastGreet == null || now - lastGreet > GREET_COOLDOWN;
            if (!busy && arrived && cooled && d < best && npc.hasLineOfSight(sp)) {
                best = d;
                chosen = sp;
            }
        }
        if (chosen == null) return false;
        greeted.put(chosen.getUUID(), now);
        target = chosen;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return lookTicks > 0 && target != null && target.isAlive()
                && target.distanceToSqr(npc) < 10.0 * 10.0
                && npc.getTarget() == null && !NpcSocial.isTalking(npc);
    }

    @Override
    public void start() {
        lookTicks = LOOK_TICKS;
        String type = NpcSocial.typeOf(npc);
        if ("guard".equals(type) || "citizen".equals(type)) {
            // El cliente no sabe si un aventurero es guardia de puerta: la clave la elige el servidor
            String cat = "citizen".equals(type) && npc.level().isNight() ? "night" : "idle";
            PacketDistributor.sendToPlayer(target, new com.pablo.tenseicraft.network.CombatBarkPayload(
                    npc.getId(), "tenseicraft.npc.bark." + type + "." + cat));
        } else {
            PacketDistributor.sendToPlayer(target, new NpcBarkPayload(npc.getId()));
        }
        target.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 0.55F,
                0.9F + npc.getRandom().nextFloat() * 0.3F);
    }

    @Override
    public void stop() {
        target = null;
        lookTicks = 0;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        lookTicks--;
        if (target != null) {
            npc.getLookControl().setLookAt(target, 30.0F, 30.0F);
        }
    }
}
