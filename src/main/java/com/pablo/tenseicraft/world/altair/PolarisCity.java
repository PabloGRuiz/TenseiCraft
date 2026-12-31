package com.pablo.tenseicraft.world.altair;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.world.island.VegaIsland;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Polaris, la capital del reino (Casa Nova): al este de Ciudad Vega, cruzando el Puente Este y siguiendo el Camino Real.
 * Altair queda al sur, más cerca de la frontera con el Imperio.
 * Tiene el Castillo del Rey con el Salón del Trono al sur de su plaza.
 * <ul>
 *     <li>Solo se genera en mundos nuevos ({@code gameTime <= 0}), persistido en {@link SavedData}.</li>
 *     <li>Registra su zona llana en {@link CityZones} (radio 230, muralla radio 128) eligiendo la variante según el bioma original.</li>
 *     <li>Construye sus edificios chunk a chunk mediante una cola por tick (máx. 2 chunks/tick) para evitar lag.</li>
 * </ul>
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class PolarisCity {

    public static final String ZONE_ID = "polaris";
    private static final String DATA_NAME = "tenseicraft_polaris_city";

    /** Distancia al este desde el final del Puente Este de Vega hasta el centro de Polaris. */
    public static final int DISTANCE_FROM_BRIDGE_END = 760;
    public static final int ZONE_RADIUS = 230;
    public static final int WALL_RADIUS = 128;

    /** Desplazamiento del Salón del Trono respecto al centro de Polaris. */
    public static final int THRONE_OFFSET_Z = 60;
    public static final int THRONE_OFFSET_Y = 2;

    private static final int MAX_BUILD_CHUNKS_PER_TICK = 4;

    private static final Map<Long, Boolean> ENABLED = new ConcurrentHashMap<>();
    private static final Queue<ChunkPos> PENDING_BUILD = new ArrayDeque<>();
    private static final Set<Long> QUEUED_KEYS = ConcurrentHashMap.newKeySet();

    private PolarisCity() {}

    // ------------------------------------------------------------------ API pública para Claude y comandos

    @Nullable
    public static BlockPos getCenter(ServerLevel level) {
        if (level == null) return null;
        ServerLevel overworld = level.getServer().overworld();
        if (!isEnabled(overworld.getSeed())) return null;
        CityZones.CityZone zone = CityZones.getZone(overworld.getSeed(), ZONE_ID);
        return zone != null ? zone.centerPos() : null;
    }

    @Nullable
    public static BlockPos getKingThroneRoomPos(ServerLevel level) {
        BlockPos center = getCenter(level);
        if (center == null) return null;
        return new BlockPos(center.getX(), center.getY() + THRONE_OFFSET_Y, center.getZ() + THRONE_OFFSET_Z);
    }

    @Nullable
    public static BlockPos getPlazaPos(ServerLevel level) {
        BlockPos center = getCenter(level);
        if (center == null) return null;
        return new BlockPos(center.getX(), center.getY(), center.getZ() - 8);
    }

    public static boolean isEnabled(long seed) {
        return Boolean.TRUE.equals(ENABLED.get(seed));
    }

    // ------------------------------------------------------------------ ciclo de vida y cola por tick

    /**
     * Se ejecuta con prioridad LOW para que {@link CityZones#onLevelLoad} y {@link VegaIsland#onLevelLoad} ya hayan corrido.
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLevelLoad(LevelEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;

        boolean fresh = level.getLevelData().getGameTime() <= 0L;
        PolarisData data = level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(() -> PolarisData.create(fresh), PolarisData::load),
                DATA_NAME
        );
        ENABLED.put(level.getSeed(), data.enabled);
        if (!data.enabled) return;

        if (CityZones.getZone(level.getSeed(), ZONE_ID) == null) {
            int[] vega = VegaIsland.center(level);
            // Al este de Vega, en el mejor tramo de tierra firme cerca de la distancia preferida
            BlockPos site = CityZones.findCitySite(level, vega[0] + VegaIsland.BRIDGE_MAX, vega[1],
                    1, 0, DISTANCE_FROM_BRIDGE_END, WALL_RADIUS);
            int centerX = site.getX();
            int centerZ = site.getZ();
            int baseY = site.getY();
            CityVariant variant = CityZones.detectVariantAt(level, centerX, centerZ);
            CityZones.register(level, ZONE_ID, new BlockPos(centerX, baseY, centerZ), ZONE_RADIUS, WALL_RADIUS, variant);
            TenseiCraftMod.LOGGER.info("[PolarisCity] Registrada en ({}, {}, {}) variante={}", centerX, baseY, centerZ, variant.biomeName());
        }
    }

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        if (!isEnabled(level.getSeed()) || !(event.getChunk() instanceof LevelChunk chunk)) return;

        CityZones.CityZone zone = CityZones.getZone(level.getSeed(), ZONE_ID);
        if (zone == null) return;

        ChunkPos pos = chunk.getPos();
        int lim = zone.wallRadius() + 12;
        if (pos.getMaxBlockX() < zone.centerX() - lim || pos.getMinBlockX() > zone.centerX() + lim) return;
        if (pos.getMaxBlockZ() < zone.centerZ() - lim || pos.getMinBlockZ() > zone.centerZ() + lim) return;

        PolarisData data = level.getDataStorage().get(
                new SavedData.Factory<>(() -> PolarisData.create(false), PolarisData::load), DATA_NAME);
        long key = pos.toLong();
        if (data != null && data.builtChunks.contains(key)) return;

        if (QUEUED_KEYS.add(key)) {
            synchronized (PENDING_BUILD) {
                PENDING_BUILD.add(pos);
            }
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        tickHouses(event.getServer().overworld());
        List<ChunkPos> batch = new ArrayList<>();
        synchronized (PENDING_BUILD) {
            for (int i = 0; i < MAX_BUILD_CHUNKS_PER_TICK && !PENDING_BUILD.isEmpty(); i++) {
                batch.add(PENDING_BUILD.poll());
            }
        }
        if (batch.isEmpty()) return;

        ServerLevel overworld = event.getServer().overworld();
        if (!isEnabled(overworld.getSeed())) return;
        CityZones.CityZone zone = CityZones.getZone(overworld.getSeed(), ZONE_ID);
        if (zone == null) return;

        PolarisData data = overworld.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(() -> PolarisData.create(true), PolarisData::load), DATA_NAME);

        for (ChunkPos pos : batch) {
            long key = pos.toLong();
            QUEUED_KEYS.remove(key);
            if (data.builtChunks.contains(key)) continue;

            LevelChunk chunk = overworld.getChunkSource().getChunkNow(pos.x, pos.z);
            if (chunk == null) continue;

            AltairCityBuilder.buildChunk(overworld, pos, zone, AltairCityBuilder.Layout.POLARIS);
            data.builtChunks.add(key);
            data.setDirty();
        }
    }

    /** Cada 5 ticks coloca la siguiente casa cuyos chunks ya estén construidos (ver {@link CityHousing}). */
    private static void tickHouses(ServerLevel overworld) {
        if (overworld == null || overworld.getGameTime() % 5L != 0L || !isEnabled(overworld.getSeed())) return;
        CityZones.CityZone zone = CityZones.getZone(overworld.getSeed(), ZONE_ID);
        if (zone == null) return;
        PolarisData data = overworld.getDataStorage().get(
                new SavedData.Factory<>(() -> PolarisData.create(false), PolarisData::load), DATA_NAME);
        if (data == null || data.builtChunks.isEmpty()) return;
        CityHousing.tick(overworld, zone, AltairCityBuilder.Layout.POLARIS, data.builtChunks, data.builtPlots, data);
    }

    // ------------------------------------------------------------------ SavedData

    public static final class PolarisData extends SavedData {
        boolean enabled;
        final Set<Long> builtChunks = new HashSet<>();
        final Set<Integer> builtPlots = new HashSet<>();

        static PolarisData create(boolean enabled) {
            PolarisData d = new PolarisData();
            d.enabled = enabled;
            d.setDirty();
            return d;
        }

        static PolarisData load(CompoundTag tag, HolderLookup.Provider provider) {
            PolarisData d = new PolarisData();
            d.enabled = tag.getBoolean("Enabled");
            long[] arr = tag.getLongArray("BuiltChunks");
            for (long k : arr) d.builtChunks.add(k);
            for (int k : tag.getIntArray("BuiltPlots")) d.builtPlots.add(k);
            return d;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
            tag.putBoolean("Enabled", enabled);
            long[] arr = new long[builtChunks.size()];
            int idx = 0;
            for (long k : builtChunks) arr[idx++] = k;
            tag.put("BuiltChunks", new LongArrayTag(arr));
            tag.putIntArray("BuiltPlots", builtPlots.stream().mapToInt(Integer::intValue).toArray());
            return tag;
        }
    }
}
