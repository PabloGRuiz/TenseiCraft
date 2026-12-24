package com.pablo.tenseicraft.skills;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.network.IntroCinematicPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Cinemática de bienvenida: la primera vez que un jugador entra al mundo, la Voz del Mundo le habla
 * sobre una pantalla negra. Mientras dura, el jugador queda quieto, invisible e intocable.
 * La pantalla es solo del cliente de ese jugador; el resto del servidor sigue normal.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class IntroCinematic {

    private static final int START_DELAY = 40;
    private static final int TIMEOUT = 20 * 90;

    private record Active(long startTick, Vec3 anchor) {}

    private static final Map<UUID, Long> PENDING = new HashMap<>();
    private static final Map<UUID, Active> ACTIVE = new HashMap<>();
    private static long serverTick;

    private IntroCinematic() {}

    public static boolean isActive(ServerPlayer player) {
        return ACTIVE.containsKey(player.getUUID());
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data != null && !data.getSkillTree().isIntroSeen()) {
            PENDING.put(player.getUUID(), serverTick + START_DELAY);
        } else if (data != null && !data.getSkillTree().isAwakened()) {
            SkillTree.awaken(player); // ya vio la intro en una versión anterior
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        PENDING.remove(player.getUUID());
        if (ACTIVE.remove(player.getUUID()) != null) {
            player.removeEffect(MobEffects.INVISIBILITY); // la verá de nuevo al volver a entrar
        }
    }

    /** Arranca la cinemática (también desde /tc test intro). */
    public static void start(ServerPlayer player) {
        PENDING.remove(player.getUUID());
        ACTIVE.put(player.getUUID(), new Active(serverTick, player.position()));
        player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, TIMEOUT + 40, 0, false, false, false));
        player.setDeltaMovement(Vec3.ZERO);
        PacketDistributor.sendToPlayer(player, new IntroCinematicPayload());
    }

    /** Fin de la cinemática (terminó, se saltó o expiró). */
    public static void finish(ServerPlayer player) {
        if (ACTIVE.remove(player.getUUID()) == null) return;
        player.removeEffect(MobEffects.INVISIBILITY);
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data != null) data.getSkillTree().setIntroSeen(true);
        // Al terminar (o saltarla) la Voz del Mundo revela la Habilidad Única y abre el árbol
        SkillTree.awaken(player);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        serverTick++;
        if (!PENDING.isEmpty()) {
            Iterator<Map.Entry<UUID, Long>> it = PENDING.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<UUID, Long> e = it.next();
                if (e.getValue() > serverTick) continue;
                it.remove();
                ServerPlayer p = event.getServer().getPlayerList().getPlayer(e.getKey());
                if (p != null) start(p);
            }
        }
        if (ACTIVE.isEmpty()) return;
        for (UUID id : ACTIVE.keySet().toArray(new UUID[0])) {
            ServerPlayer p = event.getServer().getPlayerList().getPlayer(id);
            Active a = ACTIVE.get(id);
            if (p == null || a == null) {
                ACTIVE.remove(id);
                continue;
            }
            if (serverTick - a.startTick() > TIMEOUT) {
                finish(p);
                continue;
            }
            // Quieto en su sitio (por si cae o algo lo empuja)
            if (p.position().distanceToSqr(a.anchor()) > 0.25) {
                p.teleportTo(a.anchor().x, a.anchor().y, a.anchor().z);
            }
            p.setDeltaMovement(Vec3.ZERO);
            p.fallDistance = 0;
        }
    }

    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && isActive(p)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onTarget(LivingChangeTargetEvent event) {
        if (event.getNewAboutToBeSetTarget() instanceof ServerPlayer p && isActive(p)) event.setCanceled(true);
    }
}
