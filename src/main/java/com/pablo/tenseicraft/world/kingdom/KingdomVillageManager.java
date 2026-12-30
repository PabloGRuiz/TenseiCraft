package com.pablo.tenseicraft.world.kingdom;

import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.entities.GuildMasterNpcEntity;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.world.altair.AltairCity;
import com.pablo.tenseicraft.world.altair.CityZones;
import com.pablo.tenseicraft.world.altair.PolarisCity;
import com.pablo.tenseicraft.world.city.CapitalCityManager;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class KingdomVillageManager {

    /** Clave de traducción del lugar con nombre propio en esa posición, o null si no hay ninguno. */
    public static String getPlaceKey(Level level, BlockPos pos) {
        if (level == null || !level.dimension().equals(Level.OVERWORLD)) return null;
        if (level instanceof ServerLevel sl) {
            if (CapitalCityManager.isInsideVegaCity(sl, pos)) return "tenseicraft.city.vega_name";
            long seed = sl.getSeed();
            if (insideWalls(CityZones.getZone(seed, AltairCity.ZONE_ID), pos)) return "tenseicraft.city.altair_name";
            if (insideWalls(CityZones.getZone(seed, PolarisCity.ZONE_ID), pos)) return "tenseicraft.city.polaris_name";
        } else if (CapitalCityManager.isInsideInitialCapital(pos)) {
            return "tenseicraft.city.vega_name";
        }
        return null;
    }

    private static boolean insideWalls(CityZones.CityZone zone, BlockPos pos) {
        if (zone == null) return false;
        int r = zone.wallRadius() + 3;
        return Math.abs(pos.getX() - zone.centerX()) <= r && Math.abs(pos.getZ() - zone.centerZ()) <= r;
    }

    /** Nombre (ya traducido) de la ciudad en esa posición, o null fuera de las ciudades con nombre. */
    public static String getVillageName(Level level, BlockPos pos) {
        String key = getPlaceKey(level, pos);
        return key != null ? Component.translatable(key).getString() : null;
    }

    /**
     * Determina si la posición está cerca de un asentamiento civil (radio dado).
     */
    public static boolean isNearSettlement(Level level, BlockPos pos, double radius) {
        if (level != null && level.dimension().equals(Level.OVERWORLD)) {
            boolean insideVega = (level instanceof ServerLevel sl)
                    ? CapitalCityManager.isInsideVegaCity(sl, pos)
                    : CapitalCityManager.isInsideInitialCapital(pos);
            if (insideVega) {
                return true;
            }
        }
        return findSettlementAnchor(level, pos, radius) != null;
    }

    private record SettlementCacheEntry(BlockPos anchor, long expireTick) {}
    private static final Map<ChunkPos, SettlementCacheEntry> SETTLEMENT_CACHE = new ConcurrentHashMap<>();

    private static BlockPos findSettlementAnchor(Level level, BlockPos pos, double radius) {
        long gameTime = level.getGameTime();
        ChunkPos cp = new ChunkPos(pos);

        SettlementCacheEntry cached = SETTLEMENT_CACHE.get(cp);
        if (cached != null && cached.expireTick() > gameTime) {
            return cached.anchor();
        }

        AABB box = new AABB(pos).inflate(radius, 16.0, radius);
        BlockPos found = null;

        // 1. Maestro del Gremio presente
        List<GuildMasterNpcEntity> masters = level.getEntitiesOfClass(GuildMasterNpcEntity.class, box);
        if (!masters.isEmpty()) {
            found = masters.get(0).blockPosition();
        } else {
            // 2. Aldeanos presentes
            List<Villager> villagers = level.getEntitiesOfClass(Villager.class, box);
            if (!villagers.isEmpty()) {
                found = villagers.get(0).blockPosition();
            }
        }

        // Limpieza periódica de caché
        if (SETTLEMENT_CACHE.size() > 500) {
            SETTLEMENT_CACHE.entrySet().removeIf(e -> e.getValue().expireTick() <= gameTime);
        }
        SETTLEMENT_CACHE.put(cp, new SettlementCacheEntry(found, gameTime + 200L));
        return found;
    }

    /**
     * Guarda en silencio dónde está el jugador (para la tarjeta de aventurero). Sin avisos en pantalla:
     * las ciudades ya se reconocen por sus murallas y distritos.
     */
    public static void checkPlayerLocation(ServerPlayer player) {
        if (player.level().dimension() != Level.OVERWORLD || !player.isAlive()) {
            return;
        }
        String key = getPlaceKey(player.level(), player.blockPosition());
        String location = key != null ? key : "tenseicraft.location.wilds";

        PlayerRpgData rpgData = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (rpgData != null && !location.equals(rpgData.getCurrentLocationName())) {
            rpgData.setCurrentLocationName(location);
            ModNetworking.syncToPlayer(player);
        }
    }
}
