package com.pablo.tenseicraft.client.map;

import com.pablo.tenseicraft.TenseiCraftMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Caché local y persistente del mapa explorado (solo cliente).
 * <p>
 * Guarda el color de superficie ya sombreado de cada bloque (16×16 px por chunk) en regiones de 32×32 chunks,
 * comprimidas en {@code <carpeta del mundo>/tenseicraft_map/<dimensión>/r.<rx>.<rz>.tmap} en un jugador
 * (se borra junto con el mundo) y en {@code <gameDir>/tenseicraft_map/<servidor>/<dimensión>/} en multijugador.
 * <ul>
 *   <li>Muestrea los chunks cargados de forma espaciada (presupuesto fijo por tick → cero lag).</li>
 *   <li>Re-muestrea periódicamente los chunks alrededor del jugador para capturar construcciones.</li>
 *   <li>Vuelca a disco cada minuto en un hilo aparte y de forma síncrona al desconectarse.</li>
 *   <li>Se vacía al cambiar de mundo o dimensión para no mezclar mapas.</li>
 * </ul>
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID, value = Dist.CLIENT)
public final class WorldMapCache {

    public static final int UNKNOWN = -1;

    private static final int REGION_SHIFT = 5;                  // 32 chunks por región
    private static final int REGION_CHUNKS = 1 << REGION_SHIFT;
    private static final int CHUNK_BYTES = 16 * 16 * 3;          // RGB por bloque
    private static final int FILE_MAGIC = 0x544D4150;            // "TMAP"
    private static final int FILE_VERSION = 1;

    private static final int SCAN_INTERVAL_TICKS = 5;
    private static final int NEW_CHUNKS_PER_SCAN = 6;
    private static final int REFRESH_INTERVAL_TICKS = 100;
    private static final int REFRESH_RADIUS_CHUNKS = 2;
    private static final int FLUSH_INTERVAL_TICKS = 1200;

    private static final class Region {
        final byte[] rgb = new byte[REGION_CHUNKS * REGION_CHUNKS * CHUNK_BYTES];
        final BitSet present = new BitSet(REGION_CHUNKS * REGION_CHUNKS);
        boolean dirty;
    }

    private static final Map<Long, Region> REGIONS = new HashMap<>();
    /** Regiones ya buscadas en disco sin éxito (evita reintentos de E/S en cada frame). */
    private static final Set<Long> MISSING_ON_DISK = new HashSet<>();
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "TenseiCraft-WorldMapCache-IO");
        t.setDaemon(true);
        return t;
    });

    private static String contextKey = null;
    private static Path contextDir = null;
    private static int tickCounter = 0;
    private static long lastRegionKey = Long.MIN_VALUE;
    private static Region lastRegion = null;

    private WorldMapCache() {}

    // =========================================================================
    // API pública
    // =========================================================================

    /** Color RGB (0xRRGGBB) del bloque explorado en (wx, wz), o {@link #UNKNOWN} si nunca se exploró. */
    public static int getColor(int wx, int wz) {
        int cx = wx >> 4;
        int cz = wz >> 4;
        Region region = getRegion(cx >> REGION_SHIFT, cz >> REGION_SHIFT, false);
        if (region == null) return UNKNOWN;
        int chunkIdx = chunkIndex(cx, cz);
        if (!region.present.get(chunkIdx)) return UNKNOWN;
        int off = chunkIdx * CHUNK_BYTES + ((wz & 15) * 16 + (wx & 15)) * 3;
        return ((region.rgb[off] & 0xFF) << 16) | ((region.rgb[off + 1] & 0xFF) << 8) | (region.rgb[off + 2] & 0xFF);
    }

    public static boolean isChunkKnown(int cx, int cz) {
        Region region = getRegion(cx >> REGION_SHIFT, cz >> REGION_SHIFT, false);
        return region != null && region.present.get(chunkIndex(cx, cz));
    }

    /** Garantiza que la caché corresponde al mundo y dimensión actuales (si no, vuelca y reinicia). */
    public static void ensureContext(Minecraft mc) {
        if (mc.level == null) return;
        String key = sanitize(ClientWaypointManager.getCurrentWorldKey(mc))
                + "/" + sanitize(mc.level.dimension().location().toString());
        if (key.equals(contextKey)) return;
        flushSync();
        clearMemory();
        contextKey = key;
        Path worldRoot = ClientWaypointManager.getSingleplayerWorldRoot(mc);
        String dimension = sanitize(mc.level.dimension().location().toString());
        contextDir = (worldRoot != null)
                ? worldRoot.resolve("tenseicraft_map").resolve(dimension)
                : mc.gameDirectory.toPath().resolve("tenseicraft_map").resolve(key);
    }

    /**
     * Muestrea un chunk cargado y guarda sus 16×16 colores sombreados en la caché.
     *
     * @return true si el chunk estaba listo y se guardó
     */
    public static boolean sampleChunk(Level level, int cx, int cz) {
        if (contextKey == null || !level.hasChunk(cx, cz)) return false;
        LevelChunk chunk = level.getChunk(cx, cz);
        if (chunk == null || chunk.isEmpty()) return false;

        Region region = getRegion(cx >> REGION_SHIFT, cz >> REGION_SHIFT, true);
        if (region == null) return false;

        int minY = level.getMinBuildHeight();
        int baseX = cx << 4;
        int baseZ = cz << 4;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        // Alturas 17×17: fila/columna extra al N y al O para el sombreado direccional
        int[] heights = new int[17 * 17];
        int[] colors = new int[16 * 16];
        boolean[] water = new boolean[16 * 16];
        for (int lz = -1; lz < 16; lz++) {
            for (int lx = -1; lx < 16; lx++) {
                int wx = baseX + lx;
                int wz = baseZ + lz;
                boolean inside = lx >= 0 && lz >= 0;
                if (!inside && !level.hasChunk(wx >> 4, wz >> 4)) {
                    heights[(lz + 1) * 17 + (lx + 1)] = Integer.MIN_VALUE; // se resuelve abajo
                    continue;
                }
                int sy = surfaceY(level, wx, wz, pos, minY);
                heights[(lz + 1) * 17 + (lx + 1)] = sy;
                if (inside) {
                    int idx = lz * 16 + lx;
                    if (sy <= minY) {
                        colors[idx] = 0x0D121F;
                        continue;
                    }
                    pos.set(wx, sy, wz);
                    BlockState state = level.getBlockState(pos);
                    FluidState fluid = state.getFluidState();
                    if (!fluid.isEmpty() && fluid.is(FluidTags.WATER)) {
                        water[idx] = true;
                        colors[idx] = waterColor(level, pos, wx, sy, wz, minY);
                    } else {
                        colors[idx] = blockColor(level, pos, state);
                    }
                }
            }
        }

        int chunkIdx = chunkIndex(cx, cz);
        int base = chunkIdx * CHUNK_BYTES;
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                int idx = lz * 16 + lx;
                int rgb = colors[idx];
                int r = (rgb >> 16) & 0xFF;
                int g = (rgb >> 8) & 0xFF;
                int b = rgb & 0xFF;
                int h = heights[(lz + 1) * 17 + (lx + 1)];
                if (!water[idx] && h > minY) {
                    int hN = heights[lz * 17 + (lx + 1)];
                    int hW = heights[(lz + 1) * 17 + lx];
                    if (hN == Integer.MIN_VALUE) hN = h;
                    if (hW == Integer.MIN_VALUE) hW = h;
                    int slope = (h - hN) + (h - hW);
                    float shade = (slope > 0) ? Math.min(1.24F, 1.0F + slope * 0.068F)
                            : (slope < 0 ? Math.max(0.68F, 1.0F + slope * 0.078F) : 0.98F);
                    if ((h % 8 == 0) && slope != 0) shade *= 0.92F;
                    r = Mth.clamp((int) (r * shade), 0, 255);
                    g = Mth.clamp((int) (g * shade), 0, 255);
                    b = Mth.clamp((int) (b * shade), 0, 255);
                }
                int off = base + idx * 3;
                region.rgb[off] = (byte) r;
                region.rgb[off + 1] = (byte) g;
                region.rgb[off + 2] = (byte) b;
            }
        }
        region.present.set(chunkIdx);
        region.dirty = true;
        return true;
    }

    // =========================================================================
    // Muestreo de superficie (compartido con el estilo del minimapa)
    // =========================================================================

    private static int surfaceY(Level level, int wx, int wz, BlockPos.MutableBlockPos pos, int minY) {
        int sy;
        if (level.dimensionType().hasCeiling()) {
            // Nether y similares: bajar desde una altura razonable hasta el primer hueco con suelo
            sy = Math.min(level.getMaxBuildHeight() - 1, 110);
            pos.set(wx, sy, wz);
            while (sy > minY && !level.getBlockState(pos).isAir()) {
                sy--;
                pos.set(wx, sy, wz);
            }
            while (sy > minY && level.getBlockState(pos).isAir()) {
                sy--;
                pos.set(wx, sy, wz);
            }
            return sy;
        }
        sy = level.getHeight(Heightmap.Types.WORLD_SURFACE, wx, wz) - 1;
        if (sy < minY) return minY;
        pos.set(wx, sy, wz);
        BlockState state = level.getBlockState(pos);
        while (sy > minY && state.getMapColor(level, pos) == MapColor.NONE) {
            sy--;
            pos.set(wx, sy, wz);
            state = level.getBlockState(pos);
        }
        return sy;
    }

    private static int waterColor(Level level, BlockPos.MutableBlockPos pos, int wx, int sy, int wz, int minY) {
        int depth = 1;
        while (depth < 8 && sy - depth > minY) {
            pos.set(wx, sy - depth, wz);
            if (!level.getFluidState(pos).is(FluidTags.WATER)) break;
            depth++;
        }
        pos.set(wx, sy, wz);
        int tint = BiomeColors.getAverageWaterColor(level, pos);
        float df = Mth.clamp(1.06F - depth * 0.075F, 0.50F, 1.05F);
        int r = Mth.clamp((int) (((tint >> 16) & 0xFF) * df * 0.72F), 14, 150);
        int g = Mth.clamp((int) (((tint >> 8) & 0xFF) * df * 0.88F), 32, 200);
        int b = Mth.clamp((int) ((tint & 0xFF) * df * 1.05F), 62, 235);
        return (r << 16) | (g << 8) | b;
    }

    private static int blockColor(Level level, BlockPos pos, BlockState state) {
        if (state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.SHORT_GRASS) || state.is(Blocks.TALL_GRASS) || state.is(Blocks.FERN)) {
            return blend(BiomeColors.getAverageGrassColor(level, pos), 0x4E8E3A, 0.22F);
        }
        if (state.is(BlockTags.LEAVES)) {
            return blend(BiomeColors.getAverageFoliageColor(level, pos), 0x2F6B28, 0.28F);
        }
        MapColor mc = state.getMapColor(level, pos);
        return (mc != MapColor.NONE) ? mc.col : 0x242B3A;
    }

    private static int blend(int c1, int c2, float t) {
        int r = (int) (((c1 >> 16) & 0xFF) * (1.0F - t) + ((c2 >> 16) & 0xFF) * t);
        int g = (int) (((c1 >> 8) & 0xFF) * (1.0F - t) + ((c2 >> 8) & 0xFF) * t);
        int b = (int) ((c1 & 0xFF) * (1.0F - t) + (c2 & 0xFF) * t);
        return (Mth.clamp(r, 0, 255) << 16) | (Mth.clamp(g, 0, 255) << 8) | Mth.clamp(b, 0, 255);
    }

    // =========================================================================
    // Eventos de cliente
    // =========================================================================

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        Level level = mc.level;
        Player player = mc.player;
        if (level == null || player == null) return;

        ensureContext(mc);
        tickCounter++;

        int pcx = player.blockPosition().getX() >> 4;
        int pcz = player.blockPosition().getZ() >> 4;

        if (tickCounter % SCAN_INTERVAL_TICKS == 0) {
            scanNewChunks(level, pcx, pcz, Math.max(2, mc.options.getEffectiveRenderDistance()));
        }
        if (tickCounter % REFRESH_INTERVAL_TICKS == 0) {
            for (int dz = -REFRESH_RADIUS_CHUNKS; dz <= REFRESH_RADIUS_CHUNKS; dz++) {
                for (int dx = -REFRESH_RADIUS_CHUNKS; dx <= REFRESH_RADIUS_CHUNKS; dx++) {
                    sampleChunk(level, pcx + dx, pcz + dz);
                }
            }
        }
        if (tickCounter % FLUSH_INTERVAL_TICKS == 0) {
            flushAsync();
        }
    }

    /** Recorre anillos alrededor del jugador y muestrea los primeros chunks cargados aún desconocidos. */
    private static void scanNewChunks(Level level, int pcx, int pcz, int radius) {
        int budget = NEW_CHUNKS_PER_SCAN;
        for (int r = 0; r <= radius && budget > 0; r++) {
            for (int dx = -r; dx <= r && budget > 0; dx++) {
                for (int dz = -r; dz <= r && budget > 0; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue; // solo el borde del anillo
                    int cx = pcx + dx;
                    int cz = pcz + dz;
                    if (isChunkKnown(cx, cz) || !level.hasChunk(cx, cz)) continue;
                    if (sampleChunk(level, cx, cz)) budget--;
                }
            }
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        flushSync();
        clearMemory();
        contextKey = null;
        contextDir = null;
        ClientVoidInvasions.clear();
    }

    // =========================================================================
    // Regiones y disco
    // =========================================================================

    private static long regionKey(int rx, int rz) {
        return ((long) rx << 32) | (rz & 0xFFFFFFFFL);
    }

    private static int chunkIndex(int cx, int cz) {
        return (cz & (REGION_CHUNKS - 1)) * REGION_CHUNKS + (cx & (REGION_CHUNKS - 1));
    }

    private static Region getRegion(int rx, int rz, boolean create) {
        long key = regionKey(rx, rz);
        if (key == lastRegionKey && lastRegion != null) return lastRegion;
        Region region = REGIONS.get(key);
        if (region == null && contextDir != null && !MISSING_ON_DISK.contains(key)) {
            region = loadRegion(rx, rz);
            if (region != null) {
                REGIONS.put(key, region);
            } else {
                MISSING_ON_DISK.add(key);
            }
        }
        if (region == null && create) {
            region = new Region();
            REGIONS.put(key, region);
            MISSING_ON_DISK.remove(key);
        }
        if (region != null) {
            lastRegionKey = key;
            lastRegion = region;
        }
        return region;
    }

    private static Path regionFile(Path dir, int rx, int rz) {
        return dir.resolve("r." + rx + "." + rz + ".tmap");
    }

    private static Region loadRegion(int rx, int rz) {
        Path file = regionFile(contextDir, rx, rz);
        if (!Files.isRegularFile(file)) return null;
        try (InputStream raw = Files.newInputStream(file);
             DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(raw)))) {
            if (in.readInt() != FILE_MAGIC || in.readInt() != FILE_VERSION) return null;
            long[] words = new long[(REGION_CHUNKS * REGION_CHUNKS) / 64];
            for (int i = 0; i < words.length; i++) words[i] = in.readLong();
            Region region = new Region();
            region.present.or(BitSet.valueOf(words));
            for (int idx = region.present.nextSetBit(0); idx >= 0; idx = region.present.nextSetBit(idx + 1)) {
                in.readFully(region.rgb, idx * CHUNK_BYTES, CHUNK_BYTES);
            }
            return region;
        } catch (IOException ex) {
            TenseiCraftMod.LOGGER.warn("[WorldMapCache] No se pudo leer {}: {}", file, ex.toString());
            return null;
        }
    }

    private record RegionSnapshot(Path file, byte[] rgb, BitSet present) {}

    private static List<RegionSnapshot> collectDirtySnapshots() {
        List<RegionSnapshot> out = new ArrayList<>();
        if (contextDir == null) return out;
        for (Map.Entry<Long, Region> e : REGIONS.entrySet()) {
            Region region = e.getValue();
            if (!region.dirty) continue;
            int rx = (int) (e.getKey() >> 32);
            int rz = (int) (long) e.getKey();
            out.add(new RegionSnapshot(regionFile(contextDir, rx, rz), region.rgb.clone(), (BitSet) region.present.clone()));
            region.dirty = false;
        }
        return out;
    }

    private static void writeSnapshot(RegionSnapshot snap) {
        try {
            Files.createDirectories(snap.file().getParent());
            Path tmp = snap.file().resolveSibling(snap.file().getFileName() + ".tmp");
            try (OutputStream raw = Files.newOutputStream(tmp);
                 DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(raw)))) {
                out.writeInt(FILE_MAGIC);
                out.writeInt(FILE_VERSION);
                long[] words = snap.present().toLongArray();
                int wordCount = (REGION_CHUNKS * REGION_CHUNKS) / 64;
                for (int i = 0; i < wordCount; i++) {
                    out.writeLong(i < words.length ? words[i] : 0L);
                }
                for (int idx = snap.present().nextSetBit(0); idx >= 0; idx = snap.present().nextSetBit(idx + 1)) {
                    out.write(snap.rgb(), idx * CHUNK_BYTES, CHUNK_BYTES);
                }
            }
            Files.move(tmp, snap.file(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException ex) {
            TenseiCraftMod.LOGGER.warn("[WorldMapCache] No se pudo guardar {}: {}", snap.file(), ex.toString());
        }
    }

    /** Vuelca las regiones modificadas en el hilo de E/S (sin bloquear el render). */
    public static void flushAsync() {
        List<RegionSnapshot> snaps = collectDirtySnapshots();
        if (!snaps.isEmpty()) {
            IO.execute(() -> snaps.forEach(WorldMapCache::writeSnapshot));
        }
    }

    /** Vuelca las regiones modificadas y espera a que terminen (desconexión / cambio de dimensión). */
    public static void flushSync() {
        List<RegionSnapshot> snaps = collectDirtySnapshots();
        if (snaps.isEmpty()) return;
        try {
            IO.submit(() -> snaps.forEach(WorldMapCache::writeSnapshot)).get();
        } catch (Exception ex) {
            TenseiCraftMod.LOGGER.warn("[WorldMapCache] Error al volcar el mapa: {}", ex.toString());
        }
    }

    private static void clearMemory() {
        REGIONS.clear();
        MISSING_ON_DISK.clear();
        lastRegion = null;
        lastRegionKey = Long.MIN_VALUE;
    }

    private static String sanitize(String raw) {
        if (raw == null || raw.isEmpty()) return "unknown";
        return raw.replaceAll("[^a-zA-Z0-9._-]", "_");
    }
}
