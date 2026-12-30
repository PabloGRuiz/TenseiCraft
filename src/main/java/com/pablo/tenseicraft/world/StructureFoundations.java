package com.pablo.tenseicraft.world;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.world.city.CapitalCityStructure;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;

/**
 * Apoyo de estructuras de superficie sobre el terreno de Lithosphere (o cualquier terreno empinado):
 * <ul>
 *     <li>{@link #isTooSteep}: descarta las que caerían sobre un desnivel extremo.</li>
 *     <li>{@link #apply}: bajo la base de cada pieza rígida rellena el aire con una columna de cimiento hasta el suelo.</li>
 * </ul>
 * Solo Overworld y solo estructuras de superficie: minas, ciudades antiguas, naufragios bajo el agua, etc. no se tocan.
 */
public final class StructureFoundations {

    /** Desnivel tolerado (más margen cuanto más grande es la estructura). */
    private static final int STEEP_BASE = 14;
    /** Hasta dónde baja un cimiento como mucho. */
    private static final int MAX_DEPTH = 64;

    private StructureFoundations() {}

    private static boolean isSurface(Structure structure) {
        return structure.step() == GenerationStep.Decoration.SURFACE_STRUCTURES
                && !(structure instanceof CapitalCityStructure);
    }

    private static boolean isOverworldGenerator(ChunkGenerator generator) {
        if (!(generator instanceof NoiseBasedChunkGenerator noise)) return false;
        var settings = noise.generatorSettings();
        return settings.is(NoiseGeneratorSettings.OVERWORLD)
                || settings.is(NoiseGeneratorSettings.LARGE_BIOMES)
                || settings.is(NoiseGeneratorSettings.AMPLIFIED);
    }

    // ------------------------------------------------------------------ sitios empinados

    public static boolean isTooSteep(Structure structure, StructureStart start, ChunkGenerator generator,
                                     RandomState randomState, LevelHeightAccessor heights, RegistryAccess registries) {
        try {
            if (!isSurface(structure) || !isOverworldGenerator(generator)) return false;
            // Las nuestras (Gremio, santuarios) se mantienen siempre: se apoyan en cimientos
            ResourceLocation id = registries.registryOrThrow(Registries.STRUCTURE).getKey(structure);
            if (id != null && TenseiCraftMod.MOD_ID.equals(id.getNamespace())) return false;

            BoundingBox box = start.getBoundingBox();
            int[][] points = {
                    {box.minX(), box.minZ()}, {box.maxX(), box.minZ()},
                    {box.minX(), box.maxZ()}, {box.maxX(), box.maxZ()},
                    {(box.minX() + box.maxX()) / 2, (box.minZ() + box.maxZ()) / 2}
            };
            int min = Integer.MAX_VALUE;
            int max = Integer.MIN_VALUE;
            for (int[] p : points) {
                int h = generator.getBaseHeight(p[0], p[1], Heightmap.Types.WORLD_SURFACE_WG, heights, randomState);
                min = Math.min(min, h);
                max = Math.max(max, h);
            }
            int span = Math.max(box.getXSpan(), box.getZSpan());
            return max - min > STEEP_BASE + span / 6;
        } catch (Throwable t) {
            return false;
        }
    }

    // ------------------------------------------------------------------ cimientos

    public static void apply(StructureStart start, WorldGenLevel level, BoundingBox chunkBox) {
        try {
            if (!start.isValid() || !isSurface(start.getStructure())) return;
            if (level.getLevel().dimension() != Level.OVERWORLD) return;

            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            for (StructurePiece piece : start.getPieces()) {
                BoundingBox box = piece.getBoundingBox();
                if (!box.intersects(chunkBox)) continue;
                // Calles y caminos de aldea ya siguen el terreno
                if (piece instanceof PoolElementStructurePiece pool
                        && pool.getElement().getProjection() == StructureTemplatePool.Projection.TERRAIN_MATCHING) continue;

                int minX = Math.max(box.minX(), chunkBox.minX());
                int maxX = Math.min(box.maxX(), chunkBox.maxX());
                int minZ = Math.max(box.minZ(), chunkBox.minZ());
                int maxZ = Math.min(box.maxZ(), chunkBox.maxZ());
                for (int x = minX; x <= maxX; x++) {
                    for (int z = minZ; z <= maxZ; z++) {
                        supportColumn(level, m, x, z, box.minY(), Math.min(box.minY() + 2, box.maxY()));
                    }
                }
            }
        } catch (Throwable t) {
            // Nunca romper la generación del mundo por un cimiento
        }
    }

    private static void supportColumn(WorldGenLevel level, BlockPos.MutableBlockPos m, int x, int z, int fromY, int toY) {
        for (int y = fromY; y <= toY; y++) {
            m.set(x, y, z);
            BlockState base = level.getBlockState(m);
            if (base.isAir() || !base.getFluidState().isEmpty()) continue;

            m.set(x, y - 1, z);
            if (!isGap(level.getBlockState(m))) return; // ya apoyada

            // Medir el hueco: solo se rellena si se encuentra suelo (no sobre el vacío ni sobre agua)
            int bottom = Integer.MIN_VALUE;
            for (int d = 1; d <= MAX_DEPTH && y - d > level.getMinBuildHeight(); d++) {
                m.set(x, y - d, z);
                BlockState st = level.getBlockState(m);
                if (!st.getFluidState().isEmpty()) return;
                if (!isGap(st)) {
                    bottom = y - d;
                    break;
                }
            }
            if (bottom == Integer.MIN_VALUE) return;

            BlockState fill = foundationFor(base);
            for (int yy = y - 1; yy > bottom; yy--) {
                m.set(x, yy, z);
                long h = (x * 3129871L) ^ (z * 116129781L) ^ yy;
                level.setBlock(m, mossy(fill, h), 2);
            }
            return;
        }
    }

    private static boolean isGap(BlockState st) {
        return st.isAir() || (st.canBeReplaced() && st.getFluidState().isEmpty());
    }

    private static BlockState foundationFor(BlockState base) {
        String id = base.getBlock().builtInRegistryHolder().key().location().getPath();
        if (id.contains("red_sand") || id.contains("terracotta")) return Blocks.TERRACOTTA.defaultBlockState();
        if (id.contains("sand")) return Blocks.SANDSTONE.defaultBlockState();
        if (id.contains("deepslate")) return Blocks.COBBLED_DEEPSLATE.defaultBlockState();
        if (id.contains("blackstone")) return Blocks.BLACKSTONE.defaultBlockState();
        if (id.contains("snow") || id.contains("ice")) return Blocks.STONE_BRICKS.defaultBlockState();
        return Blocks.COBBLESTONE.defaultBlockState();
    }

    private static BlockState mossy(BlockState fill, long h) {
        if (fill.is(Blocks.COBBLESTONE) && Math.floorMod(h, 6) == 0) return Blocks.MOSSY_COBBLESTONE.defaultBlockState();
        return fill;
    }
}
