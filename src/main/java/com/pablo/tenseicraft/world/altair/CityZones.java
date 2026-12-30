package com.pablo.tenseicraft.world.altair;

import com.pablo.tenseicraft.TenseiCraftMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;

/**
 * API reutilizable de zonas de bioma "Ciudad" (tenseicraft:city_*), pensada para Altair y futuras ciudades (Deneb, etc.).
 * <ul>
 *     <li>{@link #register(ServerLevel, BlockPos, int, CityVariant)} registra una zona llana que {@link CityBiomeFeature}
 *     aplana y difumina suavemente contra el terreno original en {@code raw_generation}.</li>
 *     <li>Al cargar cada chunk por primera vez, pinta el bioma correspondiente en cola por tick (sin lag).</li>
 *     <li>Solo se activa en mundos nuevos ({@code gameTime <= 0}) y se persiste en {@link SavedData}.</li>
 * </ul>
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class CityZones {

    private static final String DATA_NAME = "tenseicraft_city_zones";
    /** Ancho de la rampa entre la ciudad y el terreno natural (amplia para las montañas altas de Lithosphere). */
    private static final int DEFAULT_BLEND_MARGIN = 64;
    private static final int MAX_BIOME_CHUNKS_PER_TICK = 16;

    /** Definición de una zona de ciudad registrada en el Overworld. */
    public record CityZone(
            String id,
            int centerX,
            int centerZ,
            int baseY,
            int radius,
            int blendRadius,
            int wallRadius,
            CityVariant variant
    ) {
        public BlockPos centerPos() {
            return new BlockPos(centerX, baseY, centerZ);
        }

        public double effectiveRadius(double dx, double dz, long seed) {
            double r = Math.sqrt(dx * dx + dz * dz);
            double safe = Math.max(wallRadius + 16.0D, radius - 34.0D);
            if (r <= safe) return r;
            double fade = Math.min(1.0D, (r - safe) / 24.0D);
            double theta = Math.atan2(dz, dx);
            double p = ((seed ^ id.hashCode()) & 0xFFFF) / 65535.0D * Math.PI * 2.0D;
            double wobble = 7.0D * Math.sin(3.0D * theta + p)
                    + 4.0D * Math.sin(7.0D * theta + p * 1.6D)
                    + 2.0D * Math.sin(11.0D * theta + p * 0.4D);
            return r - wobble * fade;
        }
    }

    private static final Map<Long, Boolean> ENABLED = new ConcurrentHashMap<>();
    private static final Map<Long, Map<String, CityZone>> ZONES_BY_SEED = new ConcurrentHashMap<>();
    private static final Queue<ChunkPos> PENDING_BIOME = new ArrayDeque<>();

    private CityZones() {}

    public static boolean isEnabled(long seed) {
        return Boolean.TRUE.equals(ENABLED.get(seed));
    }

    /**
     * Registra una zona Ciudad reutilizable (API pública).
     * Aplana el radio indicado, pinta el bioma elegido y difumina el borde con el terreno original.
     */
    public static CityZone register(ServerLevel level, BlockPos center, int radius, CityVariant variant) {
        String id = "city_" + center.getX() + "_" + center.getZ();
        int wallRadius = Math.max(48, (int) Math.round(radius * 0.56D));
        return register(level, id, center, radius, wallRadius, variant);
    }

    /**
     * Variante con id y radio de muralla explícito (usada por Altair y futuras ciudades con nombre).
     */
    public static CityZone register(ServerLevel level, String id, BlockPos center, int radius, int wallRadius, CityVariant variant) {
        if (level == null || level.dimension() != Level.OVERWORLD) return null;
        if (!isEnabled(level.getSeed())) return null;

        int safeRadius = Math.max(64, radius);
        int blendRadius = safeRadius + DEFAULT_BLEND_MARGIN;
        int baseY = center.getY() > level.getMinBuildHeight() ? center.getY() : level.getSeaLevel() + 4;
        CityVariant resolved = variant != null ? variant : detectVariantAt(level, center.getX(), center.getZ());

        CityZone zone = new CityZone(id, center.getX(), center.getZ(), baseY, safeRadius, blendRadius, wallRadius, resolved);
        Map<String, CityZone> map = ZONES_BY_SEED.computeIfAbsent(level.getSeed(), s -> new ConcurrentHashMap<>());
        map.put(id, zone);

        ZonesData data = getOrCreateData(level);
        data.zones.put(id, zone);
        data.setDirty();
        return zone;
    }

    /**
     * Busca el mejor sitio para una ciudad a lo largo de una dirección fija desde Vega (para que el camino
     * siga recto). Mide la altura del terreno con el generador (vanilla, Lithosphere u otro) y prefiere tierra
     * firme, poco desnivel y una distancia cercana a la preferida. Devuelve el centro con su altura de suelo.
     */
    public static BlockPos findCitySite(ServerLevel level, int originX, int originZ, int dirX, int dirZ,
                                        int preferredDist, int wallRadius) {
        int[] offsets = {0, -80, 80, -160, 160, 240, 320, 440, 560};
        BlockPos best = null;
        double bestScore = Double.MAX_VALUE;
        for (int off : offsets) {
            int cx = originX + dirX * (preferredDist + off);
            int cz = originZ + dirZ * (preferredDist + off);
            double[] eval = evaluateSite(level, cx, cz, wallRadius);
            double score = eval[0] + Math.abs(off) * 0.05D;
            if (score < bestScore) {
                bestScore = score;
                best = new BlockPos(cx, (int) eval[1] + 1, cz);
            }
        }
        TenseiCraftMod.LOGGER.info("[CityZones] Sitio elegido {} (puntuación {})", best, String.format("%.1f", bestScore));
        return best;
    }

    /**
     * Mide un sitio con la altura del generador (sirve con Lithosphere u otro terreno). Devuelve
     * {puntuación (menor es mejor), altura del suelo}: penaliza agua, desnivel y montañas altas.
     */
    public static double[] evaluateSite(ServerLevel level, int cx, int cz, int wallRadius) {
        var gen = level.getChunkSource().getGenerator();
        var rs = level.getChunkSource().randomState();
        int sea = level.getSeaLevel();
        int[] rings = {0, wallRadius / 2, wallRadius};

        List<Integer> heights = new ArrayList<>();
        int water = 0;
        for (int r : rings) {
            int steps = r == 0 ? 1 : 8;
            for (int i = 0; i < steps; i++) {
                double a = Math.PI * 2.0D * i / steps;
                int x = cx + (int) Math.round(Math.cos(a) * r);
                int z = cz + (int) Math.round(Math.sin(a) * r);
                int h = gen.getBaseHeight(x, z, net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG, level, rs);
                if (h < sea) water++;
                heights.add(h);
            }
        }
        Collections.sort(heights);
        int median = heights.get(heights.size() / 2);
        int ground = Math.max(sea + 3, Math.min(sea + 24, median));
        double spread = 0;
        for (int h : heights) spread += Math.abs(h - ground);
        spread /= heights.size();
        double score = water * 40.0D + spread + Math.max(0, median - (sea + 40)) * 2.0D;
        return new double[]{score, ground};
    }

    /** Zonas fijas (Altair, Polaris) más las aldeas remotas cuyas regiones tocan esa posición. */
    public static List<CityZone> getZonesNear(ServerLevel level, int x, int z) {
        List<CityZone> out = new ArrayList<>(getZones(level.getSeed()));
        RemoteVillages.addZonesNear(level, x, z, out);
        return out;
    }

    /** true si el bloque cae dentro del área aplanada (incluida la rampa) de alguna zona. */
    public static boolean isInsideAnyZone(ServerLevel level, int x, int z, int extra) {
        if (!isEnabled(level.getSeed())) return false;
        for (CityZone zone : getZonesNear(level, x, z)) {
            double dx = x - zone.centerX();
            double dz = z - zone.centerZ();
            double lim = zone.blendRadius() + extra;
            if (dx * dx + dz * dz <= lim * lim) return true;
        }
        return false;
    }

    public static CityVariant detectVariantAt(ServerLevel level, int x, int z) {
        Holder<Biome> raw = level.getChunkSource().getGenerator().getBiomeSource().getNoiseBiome(
                QuartPos.fromBlock(x),
                QuartPos.fromBlock(level.getSeaLevel() + 4),
                QuartPos.fromBlock(z),
                level.getChunkSource().randomState().sampler()
        );
        return CityVariant.detectFromBiome(raw);
    }

    public static Collection<CityZone> getZones(long seed) {
        Map<String, CityZone> map = ZONES_BY_SEED.get(seed);
        return map == null ? Collections.emptyList() : map.values();
    }

    public static CityZone getZone(long seed, String id) {
        Map<String, CityZone> map = ZONES_BY_SEED.get(seed);
        return map == null ? null : map.get(id);
    }

    private static ZonesData getOrCreateData(ServerLevel level) {
        boolean fresh = level.getLevelData().getGameTime() <= 0L;
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(() -> ZonesData.create(fresh), ZonesData::load),
                DATA_NAME
        );
    }

    // ------------------------------------------------------------------ eventos del ciclo de vida

    @SubscribeEvent
    public static void onLevelLoad(LevelEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        ZonesData data = getOrCreateData(level);
        ENABLED.put(level.getSeed(), data.enabled);
        Map<String, CityZone> map = ZONES_BY_SEED.computeIfAbsent(level.getSeed(), s -> new ConcurrentHashMap<>());
        map.clear();
        map.putAll(data.zones);
    }

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        if (!isEnabled(level.getSeed()) || !(event.getChunk() instanceof LevelChunk chunk)) return;
        ChunkPos pos = chunk.getPos();
        int midX = pos.getMiddleBlockX();
        int midZ = pos.getMiddleBlockZ();
        Collection<CityZone> zones = getZonesNear(level, midX, midZ);
        if (zones.isEmpty()) return;
        for (CityZone z : zones) {
            double dx = Math.max(Math.abs(midX - z.centerX()) - 8, 0);
            double dz = Math.max(Math.abs(midZ - z.centerZ()) - 8, 0);
            double lim = z.radius() + 18.0D;
            if (dx * dx + dz * dz <= lim * lim) {
                synchronized (PENDING_BIOME) {
                    PENDING_BIOME.add(pos);
                }
                return;
            }
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        List<ChunkPos> batch = new ArrayList<>();
        synchronized (PENDING_BIOME) {
            for (int i = 0; i < MAX_BIOME_CHUNKS_PER_TICK && !PENDING_BIOME.isEmpty(); i++) {
                batch.add(PENDING_BIOME.poll());
            }
        }
        if (batch.isEmpty()) return;
        ServerLevel level = event.getServer().overworld();
        if (!isEnabled(level.getSeed())) return;

        var biomeRegistry = level.registryAccess().registryOrThrow(Registries.BIOME);
        List<ChunkAccess> changed = new ArrayList<>();

        for (ChunkPos pos : batch) {
            LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
            if (chunk == null) continue;
            List<CityZone> zones = getZonesNear(level, pos.getMiddleBlockX(), pos.getMiddleBlockZ());
            if (zones.isEmpty()) continue;
            if (paintChunkForZones(level, chunk, zones, biomeRegistry)) {
                changed.add(chunk);
            }
        }

        if (!changed.isEmpty()) {
            level.getChunkSource().chunkMap.resendBiomesForChunks(changed);
        }
    }

    /**
     * Evita la aparición natural de mobs hostiles en la superficie dentro de cualquier zona de bioma Ciudad.
     */
    @SubscribeEvent
    public static void onMobSpawnCheck(MobSpawnEvent.PositionCheck event) {
        if (event.getSpawnType() != MobSpawnType.NATURAL) return;
        if (event.getEntity().getType().getCategory() != MobCategory.MONSTER) return;
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        if (!isEnabled(level.getSeed())) return;

        BlockPos pos = BlockPos.containing(event.getX(), event.getY(), event.getZ());
        for (CityZone z : getZonesNear(level, pos.getX(), pos.getZ())) {
            if (pos.getY() < z.baseY() - 8) continue; // cuevas profundas siguen normales
            double dx = pos.getX() - z.centerX();
            double dz = pos.getZ() - z.centerZ();
            if (dx * dx + dz * dz <= (double) z.radius() * z.radius()) {
                event.setResult(MobSpawnEvent.PositionCheck.Result.FAIL);
                return;
            }
        }
    }

    private static boolean paintChunkForZones(
            ServerLevel level,
            LevelChunk chunk,
            Collection<CityZone> zones,
            net.minecraft.core.Registry<Biome> biomeRegistry
    ) {
        long seed = level.getSeed();
        int surfaceQuart = QuartPos.fromBlock(level.getSeaLevel() + 4);
        int midX = chunk.getPos().getMiddleBlockX();
        int midZ = chunk.getPos().getMiddleBlockZ();

        CityZone target = null;
        for (CityZone z : zones) {
            double dx = Math.max(Math.abs(midX - z.centerX()) - 8, 0);
            double dz = Math.max(Math.abs(midZ - z.centerZ()) - 8, 0);
            double lim = z.radius() + 18.0D;
            if (dx * dx + dz * dz <= lim * lim) {
                target = z;
                break;
            }
        }
        if (target == null) return false;

        Holder<Biome> biomeHolder = biomeRegistry.getHolder(target.variant().biomeKey()).orElse(null);
        if (biomeHolder == null) return false;

        int qx = QuartPos.fromBlock(Math.max(chunk.getPos().getMinBlockX(), Math.min(chunk.getPos().getMaxBlockX(), target.centerX())));
        int qz = QuartPos.fromBlock(Math.max(chunk.getPos().getMinBlockZ(), Math.min(chunk.getPos().getMaxBlockZ(), target.centerZ())));
        if (chunk.getNoiseBiome(qx, surfaceQuart, qz).is(target.variant().biomeKey())) {
            return false;
        }

        final CityZone zone = target;
        final double biomeRadius = zone.radius() + 10.0D;
        boolean[] any = {false};

        chunk.fillBiomesFromNoise((x, y, z, sampler) -> {
            Holder<Biome> current = chunk.getNoiseBiome(x, y, z);
            double bx = QuartPos.toBlock(x) + 2 - zone.centerX();
            double bz = QuartPos.toBlock(z) + 2 - zone.centerZ();
            if (zone.effectiveRadius(bx, bz, seed) <= biomeRadius) {
                any[0] = true;
                return biomeHolder;
            }
            return current;
        }, level.getChunkSource().randomState().sampler());

        if (any[0]) chunk.setUnsaved(true);
        return any[0];
    }

    // ------------------------------------------------------------------ SavedData

    public static final class ZonesData extends SavedData {
        boolean enabled;
        final Map<String, CityZone> zones = new ConcurrentHashMap<>();

        static ZonesData create(boolean enabled) {
            ZonesData d = new ZonesData();
            d.enabled = enabled;
            d.setDirty();
            return d;
        }

        static ZonesData load(CompoundTag tag, HolderLookup.Provider provider) {
            ZonesData d = new ZonesData();
            d.enabled = tag.getBoolean("Enabled");
            ListTag list = tag.getList("Zones", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag z = list.getCompound(i);
                CityZone zone = new CityZone(
                        z.getString("Id"),
                        z.getInt("CenterX"),
                        z.getInt("CenterZ"),
                        z.getInt("BaseY"),
                        z.getInt("Radius"),
                        z.getInt("BlendRadius"),
                        z.getInt("WallRadius"),
                        CityVariant.byName(z.getString("Variant"))
                );
                d.zones.put(zone.id(), zone);
            }
            return d;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
            tag.putBoolean("Enabled", enabled);
            ListTag list = new ListTag();
            for (CityZone zone : zones.values()) {
                CompoundTag z = new CompoundTag();
                z.putString("Id", zone.id());
                z.putInt("CenterX", zone.centerX());
                z.putInt("CenterZ", zone.centerZ());
                z.putInt("BaseY", zone.baseY());
                z.putInt("Radius", zone.radius());
                z.putInt("BlendRadius", zone.blendRadius());
                z.putInt("WallRadius", zone.wallRadius());
                z.putString("Variant", zone.variant().name());
                list.add(z);
            }
            tag.put("Zones", list);
            return tag;
        }
    }
}
