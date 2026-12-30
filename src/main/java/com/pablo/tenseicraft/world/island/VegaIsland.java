package com.pablo.tenseicraft.world.island;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.world.city.CapitalCityStructure;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Isla Grande: Ciudad Vega siempre se levanta en una isla llana (~400 bloques de diámetro) con anillo de bosque
 * tropical y playa, rodeada de mar y unida a tierra firme por un gran puente hacia el sur.
 * <ul>
 *     <li>El terreno lo da {@link VegaIslandFeature} (paso raw_generation, antes de las estructuras y la vegetación).</li>
 *     <li>El bioma {@code tenseicraft:big_island} se pinta al cargar cada chunk por primera vez (como /fillbiome).</li>
 *     <li>Solo en mundos nuevos: un mundo que ya existía no se toca (quedarían cortes de mar a medio generar).</li>
 * </ul>
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class VegaIsland {

    public static final ResourceKey<Biome> BIG_ISLAND = ResourceKey.create(Registries.BIOME,
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "big_island"));

    /** Radio de tierra llana (ciudad + anillo de bosque). */
    public static final double LAND_R = 182.0D;
    public static final double BEACH_R = 198.0D;
    public static final double SHELF_R = 214.0D;
    public static final double SEA_R = 238.0D;
    /** Más allá, el terreno original sin tocar. */
    public static final double BLEND_R = 268.0D;
    /** Hasta dónde se pinta el bioma Isla Grande. */
    public static final double BIOME_R = 246.0D;
    /** Radio sin ondulación (la ciudad y su muralla). */
    public static final double CITY_SAFE_R = 150.0D;
    public static final int BRIDGE_HALF_WIDTH = 3;
    public static final int BRIDGE_START = 158;
    public static final int BRIDGE_MAX = 420;

    /** Seed -> isla activa en ese mundo (se decide al cargar el Overworld). */
    private static final Map<Long, Boolean> ENABLED = new ConcurrentHashMap<>();
    /** Seed -> centro de Vega (x, z). */
    private static final Map<Long, int[]> CENTER = new ConcurrentHashMap<>();

    private static final Queue<ChunkPos> PENDING_BIOME = new ArrayDeque<>();

    private VegaIsland() {}

    // ------------------------------------------------------------------ estado por mundo

    public static boolean isEnabled(long seed) {
        return Boolean.TRUE.equals(ENABLED.get(seed));
    }

    @SubscribeEvent
    public static void onLevelLoad(LevelEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        boolean fresh = level.getLevelData().getGameTime() <= 0L;
        IslandData data = level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(() -> IslandData.create(fresh), IslandData::load), "tenseicraft_vega_island");
        ENABLED.put(level.getSeed(), data.enabled);
    }

    /** Centro de Vega en bloques (mismo cálculo determinista que la estructura). */
    public static int[] center(ServerLevel overworld) {
        return CENTER.computeIfAbsent(overworld.getSeed(), s -> {
            ChunkPos c = CapitalCityStructure.resolveUniqueVegaChunk(overworld);
            return new int[]{c.getMiddleBlockX(), c.getMiddleBlockZ()};
        });
    }

    /** Altura de la ciudad sobre la isla (siempre la misma: llana y baja). */
    public static int baseY(int seaLevel) {
        return seaLevel + 3;
    }

    /** Ondulación de la costa para que la isla no sea un círculo perfecto. */
    public static double wobble(double theta, long seed) {
        double p = (seed & 0xFFFF) / 65535.0D * Math.PI * 2.0D;
        return 9.0D * Math.sin(3.0D * theta + p) + 5.0D * Math.sin(7.0D * theta + p * 1.7D)
                + 2.5D * Math.sin(13.0D * theta + p * 0.3D);
    }

    /** Radio "efectivo" de una columna (con la ondulación aplicada fuera de la ciudad). */
    public static double effectiveRadius(double dx, double dz, long seed) {
        double r = Math.sqrt(dx * dx + dz * dz);
        if (r <= CITY_SAFE_R) return r;
        double fade = Math.min(1.0D, (r - CITY_SAFE_R) / 20.0D);
        return r - wobble(Math.atan2(dz, dx), seed) * fade;
    }

    // ------------------------------------------------------------------ bioma

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        if (!isEnabled(level.getSeed()) || !(event.getChunk() instanceof LevelChunk chunk)) return;
        int[] c = center(level);
        ChunkPos pos = chunk.getPos();
        double dx = Math.max(Math.abs(pos.getMiddleBlockX() - c[0]) - 8, 0);
        double dz = Math.max(Math.abs(pos.getMiddleBlockZ() - c[1]) - 8, 0);
        if (dx * dx + dz * dz > BIOME_R * BIOME_R) return;
        synchronized (PENDING_BIOME) {
            PENDING_BIOME.add(pos);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        List<ChunkPos> batch = new ArrayList<>();
        synchronized (PENDING_BIOME) {
            for (int i = 0; i < 16 && !PENDING_BIOME.isEmpty(); i++) batch.add(PENDING_BIOME.poll());
        }
        if (batch.isEmpty()) return;
        ServerLevel level = event.getServer().overworld();
        Holder<Biome> island = level.registryAccess().registryOrThrow(Registries.BIOME).getHolder(BIG_ISLAND).orElse(null);
        if (island == null) return;
        int[] c = center(level);
        List<ChunkAccess> changed = new ArrayList<>();
        for (ChunkPos pos : batch) {
            LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
            if (chunk == null) continue;
            if (paintChunk(level, chunk, island, c)) changed.add(chunk);
        }
        if (!changed.isEmpty()) {
            level.getChunkSource().chunkMap.resendBiomesForChunks(changed);
        }
    }

    private static boolean paintChunk(ServerLevel level, LevelChunk chunk, Holder<Biome> island, int[] c) {
        long seed = level.getSeed();
        boolean[] any = {false};
        int surfaceQuart = QuartPos.fromBlock(level.getSeaLevel());
        // Ya pintado: la celda más cercana al centro ya es Isla Grande
        int qx = QuartPos.fromBlock(Math.max(chunk.getPos().getMinBlockX(), Math.min(chunk.getPos().getMaxBlockX(), c[0])));
        int qz = QuartPos.fromBlock(Math.max(chunk.getPos().getMinBlockZ(), Math.min(chunk.getPos().getMaxBlockZ(), c[1])));
        if (chunk.getNoiseBiome(qx, surfaceQuart, qz).is(BIG_ISLAND)) return false;

        chunk.fillBiomesFromNoise((x, y, z, sampler) -> {
            Holder<Biome> current = chunk.getNoiseBiome(x, y, z);
            double bx = QuartPos.toBlock(x) + 2 - c[0];
            double bz = QuartPos.toBlock(z) + 2 - c[1];
            if (effectiveRadius(bx, bz, seed) <= BIOME_R) {
                any[0] = true;
                return island;
            }
            return current;
        }, level.getChunkSource().randomState().sampler());
        if (any[0]) chunk.setUnsaved(true);
        return any[0];
    }

    // ------------------------------------------------------------------ datos guardados

    public static final class IslandData extends SavedData {
        boolean enabled;

        static IslandData create(boolean enabled) {
            IslandData d = new IslandData();
            d.enabled = enabled;
            d.setDirty();
            return d;
        }

        static IslandData load(CompoundTag tag, net.minecraft.core.HolderLookup.Provider provider) {
            IslandData d = new IslandData();
            d.enabled = tag.getBoolean("Enabled");
            return d;
        }

        @Override
        public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider provider) {
            tag.putBoolean("Enabled", enabled);
            return tag;
        }
    }
}
