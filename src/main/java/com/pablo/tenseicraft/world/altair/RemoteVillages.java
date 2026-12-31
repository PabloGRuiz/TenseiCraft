package com.pablo.tenseicraft.world.altair;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.world.island.VegaIsland;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Aldeas remotas: una por región de {@value #REGION}x{@value #REGION} bloques (si la región tiene buena tierra firme).
 * <ul>
 *     <li>Cada aldea es una zona de {@link CityZones} (llano con bioma de ciudad) sin muralla ni nombre.</li>
 *     <li>Las casas son plantillas enteras de los mods de aldeas compatibles (vanilla y CTOV, ver {@link CityHousing}),
 *     colocadas sobre el llano ya terminado: nunca flotan ni quedan enterradas.</li>
 *     <li>El anillo exterior del llano se cubre de árboles ({@link CityBiomeFeature}).</li>
 *     <li>El sitio es determinista por semilla y región, así que no hace falta guardarlo: solo se guarda qué se construyó.</li>
 * </ul>
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class RemoteVillages {

    public static final int REGION = 1500;
    /** Medio lado del pueblo (calles + parcelas). */
    static final int VILLAGE_HALF = 52;
    /** Radio del llano: el pueblo y su anillo de bosque. */
    static final int ZONE_RADIUS = 112;
    static final int BLEND = 64;
    /** El centro cae en [MIN_OFF, MIN_OFF + SPAN] de su región y se mueve como mucho SITE_JITTER al buscar sitio. */
    private static final int MIN_OFF = 300;
    private static final int SPAN = 900;
    private static final int SITE_JITTER = 120;
    private static final double MAX_SITE_SCORE = 14.0D;
    private static final String PREFIX = "village_";
    private static final String DATA_NAME = "tenseicraft_remote_villages";
    private static final int MAX_BUILD_CHUNKS_PER_TICK = 2;
    private static final int MAX_VILLAGERS = 8;

    /** Seed -> (región -> aldea o vacío). */
    private static final Map<Long, Map<Long, Optional<CityZones.CityZone>>> CACHE = new ConcurrentHashMap<>();

    private record PendingChunk(ChunkPos pos, long region) {}

    private static final Queue<PendingChunk> PENDING = new ArrayDeque<>();
    private static final Set<Long> QUEUED = ConcurrentHashMap.newKeySet();

    private RemoteVillages() {}

    public static boolean isRemoteVillage(CityZones.CityZone zone) {
        return zone.id().startsWith(PREFIX);
    }

    // ------------------------------------------------------------------ sitios

    /** Añade las aldeas de las regiones que tocan (x, z) con un margen de un chunk. */
    static void addZonesNear(ServerLevel level, int x, int z, List<CityZones.CityZone> out) {
        if (level.dimension() != Level.OVERWORLD || !CityZones.isEnabled(level.getSeed())) return;
        Set<Long> seen = new HashSet<>(4);
        for (int ox = -24; ox <= 24; ox += 48) {
            for (int oz = -24; oz <= 24; oz += 48) {
                long region = ChunkPos.asLong(Math.floorDiv(x + ox, REGION), Math.floorDiv(z + oz, REGION));
                if (!seen.add(region)) continue;
                zoneFor(level, region).ifPresent(out::add);
            }
        }
    }

    /** Aldeas remotas de la región de (x, z) y las 8 vecinas (Brújula del Viajero). */
    public static List<CityZones.CityZone> villagesAround(ServerLevel level, int x, int z) {
        List<CityZones.CityZone> out = new java.util.ArrayList<>();
        if (level.dimension() != Level.OVERWORLD || !CityZones.isEnabled(level.getSeed())) return out;
        int rx = Math.floorDiv(x, REGION);
        int rz = Math.floorDiv(z, REGION);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                zoneFor(level, ChunkPos.asLong(rx + dx, rz + dz)).ifPresent(out::add);
            }
        }
        return out;
    }

    private static Optional<CityZones.CityZone> zoneFor(ServerLevel level, long region) {
        Map<Long, Optional<CityZones.CityZone>> bySeed = CACHE.computeIfAbsent(level.getSeed(), s -> new ConcurrentHashMap<>());
        Optional<CityZones.CityZone> cached = bySeed.get(region);
        if (cached != null) return cached;
        Optional<CityZones.CityZone> computed = computeZone(level, ChunkPos.getX(region), ChunkPos.getZ(region));
        Optional<CityZones.CityZone> prev = bySeed.putIfAbsent(region, computed);
        return prev != null ? prev : computed;
    }

    private static Optional<CityZones.CityZone> computeZone(ServerLevel level, int rx, int rz) {
        long seed = level.getSeed();
        RandomSource random = RandomSource.create(seed ^ (rx * 341873128712L) ^ (rz * 132897987541L) ^ 0x7E115EEDL);
        int cx = rx * REGION + MIN_OFF + random.nextInt(SPAN + 1);
        int cz = rz * REGION + MIN_OFF + random.nextInt(SPAN + 1);

        if (tooCloseToKingdom(level, cx, cz)) return Optional.empty();

        // El mejor de cinco puntos cercanos: tierra firme y poco desnivel
        int[][] offsets = {{0, 0}, {SITE_JITTER, 0}, {-SITE_JITTER, 0}, {0, SITE_JITTER}, {0, -SITE_JITTER}};
        double bestScore = Double.MAX_VALUE;
        int bestX = cx, bestZ = cz, bestGround = level.getSeaLevel() + 3;
        for (int[] o : offsets) {
            double[] eval = CityZones.evaluateSite(level, cx + o[0], cz + o[1], VILLAGE_HALF + 8);
            if (eval[0] < bestScore) {
                bestScore = eval[0];
                bestX = cx + o[0];
                bestZ = cz + o[1];
                bestGround = (int) eval[1];
            }
        }
        if (bestScore > MAX_SITE_SCORE) return Optional.empty();

        CityVariant variant = CityZones.detectVariantAt(level, bestX, bestZ);
        CityZones.CityZone zone = new CityZones.CityZone(PREFIX + rx + "_" + rz, bestX, bestZ, bestGround + 1,
                ZONE_RADIUS, ZONE_RADIUS + BLEND, VILLAGE_HALF, variant);
        TenseiCraftMod.LOGGER.info("[RemoteVillages] Aldea {} en ({}, {}, {}) variante={}", zone.id(), bestX, zone.baseY(), bestZ,
                variant.biomeName());
        return Optional.of(zone);
    }

    /** Lejos de Vega, de Altair y Polaris y de los Caminos Reales que las unen. */
    private static boolean tooCloseToKingdom(ServerLevel level, int x, int z) {
        int[] vega = VegaIsland.center(level);
        if (distSq(x, z, vega[0], vega[1]) < 1100L * 1100L) return true;
        for (CityZones.CityZone city : CityZones.getZones(level.getSeed())) {
            long lim = city.blendRadius() + 600L;
            if (distSq(x, z, city.centerX(), city.centerZ()) < lim * lim) return true;
            // Camino sur (mismo x que Vega) o camino este (mismo z que Vega)
            if (Math.abs(city.centerX() - vega[0]) < 4 && Math.abs(x - vega[0]) < 320
                    && z > vega[1] && z < city.centerZ()) return true;
            if (Math.abs(city.centerZ() - vega[1]) < 4 && Math.abs(z - vega[1]) < 320
                    && x > vega[0] && x < city.centerX()) return true;
        }
        return false;
    }

    private static long distSq(int ax, int az, int bx, int bz) {
        long dx = ax - bx;
        long dz = az - bz;
        return dx * dx + dz * dz;
    }

    private static long regionOf(CityZones.CityZone zone) {
        return ChunkPos.asLong(Math.floorDiv(zone.centerX(), REGION), Math.floorDiv(zone.centerZ(), REGION));
    }

    // ------------------------------------------------------------------ construcción

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        if (!CityZones.isEnabled(level.getSeed()) || !(event.getChunk() instanceof LevelChunk chunk)) return;

        ChunkPos pos = chunk.getPos();
        List<CityZones.CityZone> near = new ArrayList<>();
        addZonesNear(level, pos.getMiddleBlockX(), pos.getMiddleBlockZ(), near);
        for (CityZones.CityZone zone : near) {
            int lim = zone.wallRadius() + 2;
            if (pos.getMaxBlockX() < zone.centerX() - lim || pos.getMinBlockX() > zone.centerX() + lim) continue;
            if (pos.getMaxBlockZ() < zone.centerZ() - lim || pos.getMinBlockZ() > zone.centerZ() + lim) continue;

            VillagesData data = data(level);
            VillageState state = data.villages.get(zone.id());
            if (state != null && state.chunks.contains(pos.toLong())) return;
            if (QUEUED.add(pos.toLong())) {
                synchronized (PENDING) {
                    PENDING.add(new PendingChunk(pos, regionOf(zone)));
                }
            }
            return;
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        ServerLevel overworld = event.getServer().overworld();
        if (overworld == null || !CityZones.isEnabled(overworld.getSeed())) return;

        List<PendingChunk> batch = new ArrayList<>();
        synchronized (PENDING) {
            for (int i = 0; i < MAX_BUILD_CHUNKS_PER_TICK && !PENDING.isEmpty(); i++) batch.add(PENDING.poll());
        }
        if (!batch.isEmpty()) {
            VillagesData data = data(overworld);
            for (PendingChunk p : batch) {
                QUEUED.remove(p.pos().toLong());
                Optional<CityZones.CityZone> zone = zoneFor(overworld, p.region());
                if (zone.isEmpty()) continue;
                VillageState state = data.villages.computeIfAbsent(zone.get().id(), k -> new VillageState());
                if (state.chunks.contains(p.pos().toLong())) continue;
                if (overworld.getChunkSource().getChunkNow(p.pos().x, p.pos().z) == null) continue;
                buildChunk(overworld, p.pos(), zone.get());
                state.chunks.add(p.pos().toLong());
                data.setDirty();
            }
        }

        if (overworld.getGameTime() % 5L == 0L) tickHouses(overworld);
    }

    private static void tickHouses(ServerLevel level) {
        VillagesData data = data(level);
        for (Map.Entry<String, VillageState> e : data.villages.entrySet()) {
            VillageState state = e.getValue();
            if (state.populated || state.chunks.isEmpty()) continue;
            Optional<CityZones.CityZone> zone = zoneFromId(level, e.getKey());
            if (zone.isEmpty()) continue;
            CityHousing.tick(level, zone.get(), AltairCityBuilder.Layout.REMOTE, state.chunks, state.plots, data);
            if (CityHousing.allPlotsDone(zone.get(), AltairCityBuilder.Layout.REMOTE, state.plots)) {
                if (populate(level, zone.get())) {
                    state.populated = true;
                    data.setDirty();
                }
            }
        }
    }

    private static Optional<CityZones.CityZone> zoneFromId(ServerLevel level, String id) {
        String[] parts = id.substring(PREFIX.length()).split("_");
        if (parts.length != 2) return Optional.empty();
        try {
            return zoneFor(level, ChunkPos.asLong(Integer.parseInt(parts[0]), Integer.parseInt(parts[1])));
        } catch (NumberFormatException ex) {
            return Optional.empty();
        }
    }

    private static void buildChunk(ServerLevel level, ChunkPos pos, CityZones.CityZone zone) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        CityVariant v = zone.variant();
        int baseY = zone.baseY();
        for (int x = pos.getMinBlockX(); x <= pos.getMaxBlockX(); x++) {
            int dx = x - zone.centerX();
            for (int z = pos.getMinBlockZ(); z <= pos.getMaxBlockZ(); z++) {
                int dz = z - zone.centerZ();
                AltairCityBuilder.District d = AltairCityBuilder.classify(AltairCityBuilder.Layout.REMOTE, dx, dz, zone.wallRadius());
                if (d == AltairCityBuilder.District.NONE) continue;
                AltairCityBuilder.clearSky(level, m, x, z, baseY);
                switch (d) {
                    case PLAZA -> buildWellColumn(level, m, x, z, dx, dz, baseY, v);
                    case STREET -> buildLaneColumn(level, m, x, z, dx, dz, baseY, zone.wallRadius(), v);
                    case RESIDENTIAL -> CityHousing.buildGroundColumn(level, m, x, z, dx, dz, zone,
                            AltairCityBuilder.Layout.REMOTE, v);
                    default -> { }
                }
            }
        }
    }

    private static BlockState laneBlock(CityVariant v) {
        return v == CityVariant.DESERT ? Blocks.SMOOTH_SANDSTONE.defaultBlockState() : Blocks.DIRT_PATH.defaultBlockState();
    }

    /** Cruce central: un pozo de piedra con agua y techito de madera. */
    private static void buildWellColumn(ServerLevel level, BlockPos.MutableBlockPos m, int x, int z, int dx, int dz,
                                        int baseY, CityVariant v) {
        int adx = Math.abs(dx);
        int adz = Math.abs(dz);
        AltairCityBuilder.set(level, m, x, baseY - 1, z, laneBlock(v));
        if (adx > 2 || adz > 2) return;
        BlockState stone = v == CityVariant.DESERT ? Blocks.SANDSTONE.defaultBlockState() : Blocks.COBBLESTONE.defaultBlockState();
        if (adx <= 1 && adz <= 1) {
            if (adx == 0 && adz == 0) {
                for (int y = baseY - 4; y <= baseY - 1; y++) AltairCityBuilder.set(level, m, x, y, z, Blocks.WATER.defaultBlockState());
                AltairCityBuilder.set(level, m, x, baseY - 5, z, stone);
            } else {
                AltairCityBuilder.set(level, m, x, baseY - 1, z, stone);
            }
            AltairCityBuilder.set(level, m, x, baseY + 4, z, v.housePlanks());
            return;
        }
        // Brocal y postes
        AltairCityBuilder.set(level, m, x, baseY, z, stone);
        boolean corner = adx == 2 && adz == 2;
        if (corner) {
            for (int y = baseY + 1; y <= baseY + 3; y++) AltairCityBuilder.set(level, m, x, y, z, v.fence());
        }
        AltairCityBuilder.set(level, m, x, baseY + 4, z, v.housePlanks());
        if (corner) AltairCityBuilder.set(level, m, x, baseY + 5, z, Blocks.LANTERN.defaultBlockState());
    }

    /** Calles de tierra con faroles de madera cada tanto. */
    private static void buildLaneColumn(ServerLevel level, BlockPos.MutableBlockPos m, int x, int z, int dx, int dz,
                                        int baseY, int half, CityVariant v) {
        int adx = Math.abs(dx);
        int adz = Math.abs(dz);
        boolean edge = (adx == 4 && adz > 3) || (adz == 3 && adx > 4);
        AltairCityBuilder.set(level, m, x, baseY - 1, z, edge ? v.surface() : laneBlock(v));
        int along = adx <= 4 ? adz : adx;
        if (edge && along % 14 == 7 && along < half - 2) {
            AltairCityBuilder.set(level, m, x, baseY, z, v.fence());
            AltairCityBuilder.set(level, m, x, baseY + 1, z, v.fence());
            AltairCityBuilder.set(level, m, x, baseY + 2, z, Blocks.LANTERN.defaultBlockState());
        }
    }

    /** Aldeanos comunes (sin registro especial: viven como en cualquier aldea) y un gólem que la cuida. */
    private static boolean populate(ServerLevel level, CityZones.CityZone zone) {
        BlockPos center = zone.centerPos();
        if (!level.isLoaded(center)) return false;
        RandomSource random = RandomSource.create(zone.id().hashCode() ^ level.getSeed());
        int count = Math.min(MAX_VILLAGERS, 3 + CityHousing.plots(zone, AltairCityBuilder.Layout.REMOTE).size() / 2);
        VillagerType type = VillagerType.byBiome(level.getBiome(center));
        for (int i = 0; i < count; i++) {
            int along = 8 + random.nextInt(zone.wallRadius() - 12);
            int sign = random.nextBoolean() ? 1 : -1;
            BlockPos p = (i % 2 == 0)
                    ? new BlockPos(zone.centerX() + sign * along, zone.baseY(), zone.centerZ())
                    : new BlockPos(zone.centerX(), zone.baseY(), zone.centerZ() + sign * along);
            if (!level.isLoaded(p)) continue;
            Villager villager = EntityType.VILLAGER.create(level);
            if (villager == null) continue;
            villager.setVillagerData(villager.getVillagerData().setType(type));
            villager.moveTo(p.getX() + 0.5D, p.getY(), p.getZ() + 0.5D, random.nextFloat() * 360.0F, 0.0F);
            villager.finalizeSpawn(level, level.getCurrentDifficultyAt(p), MobSpawnType.STRUCTURE, null);
            level.addFreshEntity(villager);
        }
        IronGolem golem = EntityType.IRON_GOLEM.create(level);
        if (golem != null) {
            golem.setPlayerCreated(false);
            golem.moveTo(center.getX() + 6.5D, center.getY(), center.getZ() + 0.5D, 0.0F, 0.0F);
            level.addFreshEntity(golem);
        }
        return true;
    }

    // ------------------------------------------------------------------ SavedData

    private static VillagesData data(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(VillagesData::new, VillagesData::load), DATA_NAME);
    }

    static final class VillageState {
        final Set<Long> chunks = new HashSet<>();
        final Set<Integer> plots = new HashSet<>();
        boolean populated;
    }

    public static final class VillagesData extends SavedData {
        final Map<String, VillageState> villages = new HashMap<>();

        static VillagesData load(CompoundTag tag, HolderLookup.Provider provider) {
            VillagesData d = new VillagesData();
            CompoundTag all = tag.getCompound("Villages");
            for (String id : all.getAllKeys()) {
                CompoundTag t = all.getCompound(id);
                VillageState s = new VillageState();
                for (long k : t.getLongArray("Chunks")) s.chunks.add(k);
                for (int k : t.getIntArray("Plots")) s.plots.add(k);
                s.populated = t.getBoolean("Populated");
                d.villages.put(id, s);
            }
            return d;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
            CompoundTag all = new CompoundTag();
            for (Map.Entry<String, VillageState> e : villages.entrySet()) {
                CompoundTag t = new CompoundTag();
                VillageState s = e.getValue();
                t.put("Chunks", new LongArrayTag(s.chunks.stream().mapToLong(Long::longValue).toArray()));
                t.putIntArray("Plots", s.plots.stream().mapToInt(Integer::intValue).toArray());
                t.putBoolean("Populated", s.populated);
                all.put(e.getKey(), t);
            }
            tag.put("Villages", all);
            return tag;
        }
    }
}
