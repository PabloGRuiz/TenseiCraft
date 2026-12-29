package com.pablo.tenseicraft.worker;

import com.pablo.tenseicraft.TenseiCraftMod;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Cuánto tiempo (en ticks del mundo) ha pasado conectado cada jugador. Sirve para repartir una ausencia de la base
 * entre "lejos pero conectado" (50 %) y "desconectado" (30 %, solo en servidores).
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public class WorkerPresence extends SavedData {

    private static final String KEY = "tenseicraft_worker_presence";

    private final Map<UUID, Long> onlineTotal = new HashMap<>();
    /** Momento de la conexión actual (no se guarda: al arrancar el servidor no hay nadie conectado). */
    private final Map<UUID, Long> loginAt = new HashMap<>();

    public static WorkerPresence get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(WorkerPresence::new, WorkerPresence::load), KEY);
    }

    public static WorkerPresence load(CompoundTag tag, HolderLookup.Provider provider) {
        WorkerPresence data = new WorkerPresence();
        CompoundTag totals = tag.getCompound("Online");
        for (String key : totals.getAllKeys()) {
            try {
                data.onlineTotal.put(UUID.fromString(key), totals.getLong(key));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        CompoundTag totals = new CompoundTag();
        onlineTotal.forEach((id, v) -> totals.putLong(id.toString(), v));
        tag.put("Online", totals);
        return tag;
    }

    /** Ticks totales conectado hasta {@code now}, contando la sesión en curso. */
    public long onlineTicks(UUID player, long now) {
        long total = onlineTotal.getOrDefault(player, 0L);
        Long since = loginAt.get(player);
        if (since != null) total += Math.max(0L, now - since);
        return total;
    }

    private void login(UUID player, long now) {
        loginAt.put(player, now);
    }

    private void logout(UUID player, long now) {
        Long since = loginAt.remove(player);
        if (since != null) {
            onlineTotal.merge(player, Math.max(0L, now - since), Long::sum);
            setDirty();
        }
    }

    /** El farmeo desconectado (AFK) solo existe en servidores (dedicados o mundos abiertos a LAN). */
    public static boolean offlineFarmingAllowed(MinecraftServer server) {
        return server.isDedicatedServer() || server.isPublished();
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            get(sp.server).login(sp.getUUID(), sp.server.overworld().getGameTime());
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            get(sp.server).logout(sp.getUUID(), sp.server.overworld().getGameTime());
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        MinecraftServer server = event.getServer();
        WorkerPresence data = get(server);
        long now = server.overworld().getGameTime();
        for (UUID id : Map.copyOf(data.loginAt).keySet()) {
            data.logout(id, now);
        }
    }
}
