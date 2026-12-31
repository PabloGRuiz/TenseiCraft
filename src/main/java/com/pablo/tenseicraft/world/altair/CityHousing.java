package com.pablo.tenseicraft.world.altair;

import com.pablo.tenseicraft.TenseiCraftMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Casas de los barrios de Altair y Polaris: plantillas enteras de las aldeas vanilla de cada clima, mezcladas con las de
 * ChoiceTheorem's Overhauled Village (CTOV) cuando está instalado.
 * <p>
 * Los barrios se dividen en parcelas de {@value #CELL}x{@value #CELL} que empiezan justo después de las avenidas
 * (rejilla reflejada en cada cuadrante). Solo se usan las parcelas que no tocan ninguna calle ni distrito, así ninguna
 * casa queda cortada. Una casa se coloca cuando todos los chunks de su parcela ya están cargados y construidos.
 */
public final class CityHousing {

    /** Tamaño de cada parcela (incluye el sendero perimetral). */
    public static final int CELL = 16;
    private static final int MARGIN = 1;
    /** Espacio útil para la casa dentro de la parcela. */
    private static final int INTERIOR = CELL - 2 * MARGIN;
    /** Las rejillas empiezan tras la Avenida Norte-Sur (|dx| <= 4) y la Este-Oeste (|dz| <= 3). */
    private static final int START_X = 5;
    private static final int START_Z = 4;
    private static final int MAX_PLACEMENTS_PER_CALL = 2;

    /** Parcela: esquina mínima absoluta y si queda como plazoleta/jardín. */
    public record Plot(int index, int minX, int minZ, boolean park) {}

    private static final Map<String, List<Plot>> PLOTS = new ConcurrentHashMap<>();
    private static final Map<String, Boolean> VALID_CELLS = new ConcurrentHashMap<>();
    private static final Map<String, List<ResourceLocation>> TEMPLATES = new ConcurrentHashMap<>();

    private CityHousing() {}

    // ------------------------------------------------------------------ rejilla

    /** Índice con signo de la celda en un eje, o {@link Integer#MIN_VALUE} si cae en la avenida. */
    private static int cellIndex(int d, int start) {
        int ad = Math.abs(d);
        if (ad < start) return Integer.MIN_VALUE;
        int idx = (ad - start) / CELL;
        return d > 0 ? idx : -idx - 1;
    }

    private static int localCoord(int d, int start) {
        return (Math.abs(d) - start) % CELL;
    }

    /** dx/dz mínimos (relativos al centro) de la celda {@code idx}. */
    private static int cellMin(int idx, int start) {
        return idx >= 0 ? start + idx * CELL : -(start + (-idx - 1) * CELL) - (CELL - 1);
    }

    private static boolean isValidCell(CityZones.CityZone zone, AltairCityBuilder.Layout layout, int ix, int iz) {
        String key = zone.id() + ":" + zone.wallRadius() + ":" + layout + ":" + ix + ":" + iz;
        return VALID_CELLS.computeIfAbsent(key, k -> {
            int minDx = cellMin(ix, START_X);
            int minDz = cellMin(iz, START_Z);
            for (int dx = minDx; dx < minDx + CELL; dx++) {
                for (int dz = minDz; dz < minDz + CELL; dz++) {
                    if (AltairCityBuilder.classify(layout, dx, dz, zone.wallRadius()) != AltairCityBuilder.District.RESIDENTIAL) {
                        return false;
                    }
                }
            }
            return true;
        });
    }

    private static boolean isPark(CityZones.CityZone zone, int ix, int iz) {
        long h = (ix * 341873128712L) ^ (iz * 132897987541L) ^ zone.id().hashCode();
        return Math.floorMod(h, 7) == 0;
    }

    /** Todas las parcelas ya procesadas (casas o plazoletas colocadas). */
    public static boolean allPlotsDone(CityZones.CityZone zone, AltairCityBuilder.Layout layout, Set<Integer> builtPlots) {
        return builtPlots.size() >= plots(zone, layout).size();
    }

    public static List<Plot> plots(CityZones.CityZone zone, AltairCityBuilder.Layout layout) {
        String key = zone.id() + ":" + zone.centerX() + ":" + zone.centerZ() + ":" + zone.wallRadius() + ":" + layout;
        return PLOTS.computeIfAbsent(key, k -> {
            List<Plot> list = new ArrayList<>();
            int maxIdx = zone.wallRadius() / CELL + 1;
            for (int ix = -maxIdx - 1; ix <= maxIdx; ix++) {
                for (int iz = -maxIdx - 1; iz <= maxIdx; iz++) {
                    if (!isValidCell(zone, layout, ix, iz)) continue;
                    list.add(new Plot(list.size(),
                            zone.centerX() + cellMin(ix, START_X),
                            zone.centerZ() + cellMin(iz, START_Z),
                            isPark(zone, ix, iz)));
                }
            }
            return list;
        });
    }

    // ------------------------------------------------------------------ suelo (por columnas)

    static void buildGroundColumn(ServerLevel level, BlockPos.MutableBlockPos m, int x, int z, int dx, int dz,
                                  CityZones.CityZone zone, AltairCityBuilder.Layout layout, CityVariant v) {
        int baseY = zone.baseY();
        for (int y = baseY; y <= baseY + 14; y++) AltairCityBuilder.set(level, m, x, y, z, Blocks.AIR.defaultBlockState());

        int ix = cellIndex(dx, START_X);
        int iz = cellIndex(dz, START_Z);
        boolean inCell = ix != Integer.MIN_VALUE && iz != Integer.MIN_VALUE && isValidCell(zone, layout, ix, iz);
        long h = (x * 73428767L) ^ (z * 912931L);

        if (!inCell) {
            // Retazos entre calles y distritos: jardincitos
            AltairCityBuilder.set(level, m, x, baseY - 1, z, v.surface());
            if (Math.floorMod(h, 23) == 0) AltairCityBuilder.set(level, m, x, baseY, z, flower(v, h));
            return;
        }

        int lx = localCoord(dx, START_X);
        int lz = localCoord(dz, START_Z);
        boolean path = lx < MARGIN || lx >= CELL - MARGIN || lz < MARGIN || lz >= CELL - MARGIN;
        AltairCityBuilder.set(level, m, x, baseY - 1, z, path ? v.roadPrimary() : v.surface());
        if (path) return;

        if (isPark(zone, ix, iz)) {
            // Plazoleta: farol central, bancos de setos y flores
            int c = CELL / 2;
            if (lx == c && lz == c) {
                AltairCityBuilder.set(level, m, x, baseY, z, v.wallTrim());
                AltairCityBuilder.set(level, m, x, baseY + 1, z, v.fence());
                AltairCityBuilder.set(level, m, x, baseY + 2, z, v.fence());
                AltairCityBuilder.set(level, m, x, baseY + 3, z, Blocks.LANTERN.defaultBlockState());
            } else if (Math.abs(lx - c) + Math.abs(lz - c) == 5) {
                AltairCityBuilder.set(level, m, x, baseY - 1, z, v.wallAccent());
            } else if ((lx == MARGIN || lx == CELL - MARGIN - 1 || lz == MARGIN || lz == CELL - MARGIN - 1)
                    && Math.floorMod(h, 3) != 0) {
                AltairCityBuilder.set(level, m, x, baseY, z, Blocks.OAK_LEAVES.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
            } else if (Math.floorMod(h, 9) == 0) {
                AltairCityBuilder.set(level, m, x, baseY, z, flower(v, h));
            }
        }
    }

    private static BlockState flower(CityVariant v, long h) {
        if (v == CityVariant.DESERT) return Blocks.DEAD_BUSH.defaultBlockState();
        if (v == CityVariant.SNOWY) return Blocks.SNOW.defaultBlockState();
        return switch ((int) Math.floorMod(h >> 3, 4)) {
            case 0 -> Blocks.POPPY.defaultBlockState();
            case 1 -> Blocks.DANDELION.defaultBlockState();
            case 2 -> Blocks.CORNFLOWER.defaultBlockState();
            default -> Blocks.SHORT_GRASS.defaultBlockState();
        };
    }

    // ------------------------------------------------------------------ casas (plantillas enteras)

    /**
     * Coloca las casas de las parcelas listas (todos sus chunks construidos y cargados). Devuelve true si colocó alguna.
     */
    public static boolean tick(ServerLevel level, CityZones.CityZone zone, AltairCityBuilder.Layout layout,
                               Set<Long> builtChunks, Set<Integer> builtPlots, SavedData data) {
        int placed = 0;
        for (Plot plot : plots(zone, layout)) {
            if (placed >= MAX_PLACEMENTS_PER_CALL) break;
            if (builtPlots.contains(plot.index())) continue;
            if (!chunksReady(level, plot, builtChunks)) continue;
            if (plot.park()) {
                builtPlots.add(plot.index());
                data.setDirty();
                continue;
            }
            try {
                if (placeHouse(level, zone, layout, plot, builtChunks)) {
                    builtPlots.add(plot.index());
                    data.setDirty();
                    placed++;
                }
            } catch (Throwable t) {
                builtPlots.add(plot.index());
                data.setDirty();
                TenseiCraftMod.LOGGER.error("[CityHousing] Error colocando casa en {} parcela {}", zone.id(), plot.index(), t);
            }
        }
        return placed > 0;
    }

    private static boolean chunksReady(ServerLevel level, Plot plot, Set<Long> builtChunks) {
        for (int cx = plot.minX() >> 4; cx <= (plot.minX() + CELL - 1) >> 4; cx++) {
            for (int cz = plot.minZ() >> 4; cz <= (plot.minZ() + CELL - 1) >> 4; cz++) {
                if (!builtChunks.contains(ChunkPos.asLong(cx, cz))) return false;
                if (level.getChunkSource().getChunkNow(cx, cz) == null) return false;
            }
        }
        return true;
    }

    private static boolean placeHouse(ServerLevel level, CityZones.CityZone zone, AltairCityBuilder.Layout layout,
                                      Plot plot, Set<Long> builtChunks) {
        List<ResourceLocation> pool = templates(level, zone.variant(), layout);
        if (pool.isEmpty()) return false;
        long h = (plot.minX() * 341873128712L) ^ (plot.minZ() * 132897987541L) ^ level.getSeed();
        RandomSource random = RandomSource.create(h);
        StructureTemplateManager manager = level.getStructureManager();
        Optional<StructureTemplate> opt = manager.get(pool.get(random.nextInt(pool.size())));
        if (opt.isEmpty()) return false;
        StructureTemplate template = opt.get();

        Rotation rotation = Rotation.values()[random.nextInt(4)];
        StructurePlaceSettings settings = new StructurePlaceSettings()
                .setRotation(rotation)
                .setMirror(Mirror.NONE)
                .setIgnoreEntities(true)
                .addProcessor(JigsawReplacementProcessor.INSTANCE)
                .addProcessor(BlockIgnoreProcessor.STRUCTURE_BLOCK);

        BoundingBox box = template.getBoundingBox(settings, BlockPos.ZERO);
        // El bloque jigsaw de la casa marca el nivel de la calle: va a la altura del suelo de la ciudad
        int jigsawY = box.minY();
        List<StructureTemplate.StructureBlockInfo> jigsaws = template.filterBlocks(BlockPos.ZERO, settings, Blocks.JIGSAW);
        if (!jigsaws.isEmpty()) {
            jigsawY = Integer.MAX_VALUE;
            for (StructureTemplate.StructureBlockInfo info : jigsaws) jigsawY = Math.min(jigsawY, info.pos().getY());
        }

        int targetMinX = plot.minX() + MARGIN + Math.max(0, (INTERIOR - box.getXSpan()) / 2);
        int targetMinZ = plot.minZ() + MARGIN + Math.max(0, (INTERIOR - box.getZSpan()) / 2);
        BlockPos origin = new BlockPos(targetMinX - box.minX(), zone.baseY() - 1 - jigsawY, targetMinZ - box.minZ());

        // Verificar que todos los chunks tocados por el BoundingBox real ya estén construidos y cargados
        BoundingBox worldBox = template.getBoundingBox(settings, origin);
        for (int cx = worldBox.minX() >> 4; cx <= worldBox.maxX() >> 4; cx++) {
            for (int cz = worldBox.minZ() >> 4; cz <= worldBox.maxZ() >> 4; cz++) {
                if (!builtChunks.contains(ChunkPos.asLong(cx, cz))) return false;
                if (level.getChunkSource().getChunkNow(cx, cz) == null) return false;
            }
        }
        return template.placeInWorld(level, origin, origin, settings, random, 2);
    }

    /** Plantillas de casas completas autocontenidas del clima de la ciudad que caben en una parcela de 16x16. */
    private static List<ResourceLocation> templates(ServerLevel level, CityVariant variant, AltairCityBuilder.Layout layout) {
        String key = variant.name() + ":" + layout;
        return TEMPLATES.computeIfAbsent(key, k -> {
            List<String> prefixes = new ArrayList<>();
            switch (variant) {
                case DESERT -> prefixes.add("minecraft:village/desert/houses/");
                case SNOWY -> prefixes.add("minecraft:village/snowy/houses/");
                case SAVANNA -> prefixes.add("minecraft:village/savanna/houses/");
                default -> prefixes.add("minecraft:village/plains/houses/");
            }
            StructureTemplateManager manager = level.getStructureManager();
            StructurePlaceSettings probeSettings = new StructurePlaceSettings();
            List<ResourceLocation> out = new ArrayList<>();
            manager.listTemplates().forEach(rl -> {
                String id = rl.toString();
                if (id.contains("zombie") || id.contains("ruin") || id.contains("farm") || id.contains("pen")) return;
                boolean match = false;
                for (String p : prefixes) {
                    if (id.startsWith(p)) {
                        match = true;
                        break;
                    }
                }
                if (!match) return;
                manager.get(rl).ifPresent(t -> {
                    Vec3i size = t.getSize();
                    int big = Math.max(size.getX(), size.getZ());
                    int small = Math.min(size.getX(), size.getZ());
                    // Descartar fragmentos jigsaw multipieza (más de 1 conector) o estructuras que no caben
                    int jigsawCount = t.filterBlocks(BlockPos.ZERO, probeSettings, Blocks.JIGSAW).size();
                    if (big <= INTERIOR && small >= 4 && size.getY() >= 4 && size.getY() <= 24 && jigsawCount <= 1) {
                        out.add(rl);
                    }
                });
            });
            out.sort(java.util.Comparator.comparing(ResourceLocation::toString)); // orden estable entre sesiones
            TenseiCraftMod.LOGGER.info("[CityHousing] {} plantillas completas de casas para {}", out.size(), key);
            return out;
        });
    }
}
