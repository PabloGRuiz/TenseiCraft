package com.pablo.tenseicraft.world.altair;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

import java.util.Collection;

/**
 * Feature de {@code raw_generation} para todas las zonas registradas en {@link CityZones}:
 * <ul>
 *     <li>Aplana el área principal de la ciudad sin cortes bruscos (suavizado cúbico hasta {@code blendRadius}).</li>
 *     <li>Sella cuevas superficiales, elimina agua/hielo en la planicie y coloca vegetación escasa solo fuera de la muralla.</li>
 *     <li>También traza el camino entre el puente de Vega y la puerta norte de Altair chunk a chunk.</li>
 * </ul>
 */
public class CityBiomeFeature extends Feature<NoneFeatureConfiguration> {

    /** Lithosphere sube el mundo hasta y=512: se recorta lo que haga falta (el bucle termina en la superficie original). */
    private static final int MAX_CLEAR = 520;

    public CityBiomeFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WorldGenLevel level = ctx.level();
        ServerLevel server = level.getLevel();
        if (server.dimension() != Level.OVERWORLD || !CityZones.isEnabled(server.getSeed())) return false;

        BlockPos origin = ctx.origin();
        int minX = (origin.getX() >> 4) << 4;
        int minZ = (origin.getZ() >> 4) << 4;
        Collection<CityZones.CityZone> zones = CityZones.getZonesNear(server, minX + 8, minZ + 8);
        long seed = server.getSeed();
        boolean touched = false;

        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();

        for (CityZones.CityZone zone : zones) {
            double ndx = Math.max(Math.abs(minX + 8 - zone.centerX()) - 8, 0);
            double ndz = Math.max(Math.abs(minZ + 8 - zone.centerZ()) - 8, 0);
            double lim = zone.blendRadius() + 16.0D;
            if (ndx * ndx + ndz * ndz > lim * lim) continue;

            touched = true;
            shapeZoneChunk(level, m, zone, minX, minZ, seed);
        }

        // Camino real desde el final del puente sur de Vega hasta la Puerta Norte de Altair
        if (AltairRoadBuilder.buildChunkRoad(level, server, m, minX, minZ)) {
            touched = true;
        }

        return touched;
    }

    private static void shapeZoneChunk(
            WorldGenLevel level,
            BlockPos.MutableBlockPos m,
            CityZones.CityZone zone,
            int minX,
            int minZ,
            long seed
    ) {
        int flatTop = zone.baseY() - 1;
        int innerR = zone.radius();
        int blendR = zone.blendRadius();
        int wallSafe = zone.wallRadius() + 10;
        CityVariant variant = zone.variant();

        for (int x = minX; x < minX + 16; x++) {
            for (int z = minZ; z < minZ + 16; z++) {
                int dx = x - zone.centerX();
                int dz = z - zone.centerZ();
                double re = zone.effectiveRadius(dx, dz, seed);
                if (re > blendR) continue;

                int orig = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
                int top;
                if (re <= innerR) {
                    top = flatTop;
                } else {
                    double t = (re - innerR) / Math.max(1.0D, (blendR - innerR));
                    t = t * t * (3.0D - 2.0D * t);
                    top = (int) Math.round(flatTop + (orig - flatTop) * t);
                }

                shapeColumn(level, m, x, z, top, orig, re <= innerR, variant);

                // Vegetación escasa SOLO fuera de la muralla y fuera del camino norte
                boolean remote = RemoteVillages.isRemoteVillage(zone);
                // Las aldeas son cuadradas: sus esquinas llegan más lejos que el círculo de seguridad
                boolean clearOfVillage = !remote || Math.max(Math.abs(dx), Math.abs(dz)) > zone.wallRadius() + 6;
                if (re > wallSafe && re <= innerR - 6 && clearOfVillage) {
                    boolean onNorthRoad = !remote && Math.abs(dx) <= 8 && dz < 0;
                    if (!onNorthRoad) {
                        maybeScatterVegetation(level, m, x, z, top, variant, minX, minZ, remote);
                    }
                }
            }
        }
    }

    private static void shapeColumn(
            WorldGenLevel level,
            BlockPos.MutableBlockPos m,
            int x,
            int z,
            int top,
            int orig,
            boolean inFlatZone,
            CityVariant variant
    ) {
        int clearTo = Math.min(Math.max(orig, top) + 4, top + MAX_CLEAR);
        for (int y = top + 1; y <= clearTo; y++) {
            m.set(x, y, z);
            BlockState cur = level.getBlockState(m);
            if (!cur.isAir()) {
                level.setBlock(m, Blocks.AIR.defaultBlockState(), 2);
            }
        }

        BlockState surface = variant.surface();
        BlockState subsoil = variant.subsoil();

        m.set(x, top, z);
        level.setBlock(m, surface, 2);

        // Nieve ligera solo en el anillo exterior de la variante SNOWY (nunca hielo en la planicie)
        if (variant == CityVariant.SNOWY && !inFlatZone) {
            m.set(x, top + 1, z);
            if (level.getBlockState(m).isAir()) {
                level.setBlock(m, Blocks.SNOW.defaultBlockState(), 2);
            }
        }

        for (int i = 1; i <= 3; i++) {
            m.set(x, top - i, z);
            BlockState fill = (variant == CityVariant.DESERT && i == 3)
                    ? Blocks.SANDSTONE.defaultBlockState()
                    : subsoil;
            level.setBlock(m, fill, 2);
        }

        // Sellado de huecos / agua / cuevas superficiales bajo la ciudad
        for (int y = top - 4; y > level.getMinBuildHeight() + 1 && y > top - 128; y--) {
            m.set(x, y, z);
            BlockState st = level.getBlockState(m);
            if (!st.isAir() && st.getFluidState().isEmpty() && !st.is(Blocks.ICE) && !st.is(Blocks.PACKED_ICE)) {
                break;
            }
            level.setBlock(m, Blocks.STONE.defaultBlockState(), 2);
        }
    }

    private static void maybeScatterVegetation(
            WorldGenLevel level,
            BlockPos.MutableBlockPos m,
            int x,
            int z,
            int top,
            CityVariant variant,
            int minX,
            int minZ,
            boolean grove
    ) {
        // Alrededor de las aldeas remotas crece un bosque más denso
        // El árbol entero debe caber dentro del chunk
        if (x - minX < 3 || x - minX > 12 || z - minZ < 3 || z - minZ > 12) return;
        long h = hash(x, z);

        switch (variant) {
            case PLAINS -> {
                if (Math.floorMod(h, grove ? 34 : 110) == 0) {
                    boolean birch = (h & 4L) != 0L;
                    placeSimpleTree(level, m, x, top, z,
                            birch ? Blocks.BIRCH_LOG.defaultBlockState() : Blocks.OAK_LOG.defaultBlockState(),
                            (birch ? Blocks.BIRCH_LEAVES : Blocks.OAK_LEAVES).defaultBlockState().setValue(LeavesBlock.PERSISTENT, true),
                            4 + (int) Math.floorMod(h >> 8, 2));
                }
            }
            case DESERT -> {
                if (Math.floorMod(h, grove ? 50 : 85) == 0) {
                    int cactusH = 2 + (int) Math.floorMod(h >> 6, 2);
                    for (int i = 1; i <= cactusH; i++) {
                        m.set(x, top + i, z);
                        level.setBlock(m, Blocks.CACTUS.defaultBlockState(), 2);
                    }
                } else if (Math.floorMod(h, 55) == 0) {
                    m.set(x, top + 1, z);
                    if (level.getBlockState(m).isAir()) {
                        level.setBlock(m, Blocks.DEAD_BUSH.defaultBlockState(), 2);
                    }
                }
            }
            case SNOWY -> {
                if (Math.floorMod(h, grove ? 34 : 105) == 0) {
                    placeSpruceTree(level, m, x, top, z, 5 + (int) Math.floorMod(h >> 8, 2));
                } else if (Math.floorMod(h, 3) == 0) {
                    m.set(x, top + 1, z);
                    if (level.getBlockState(m).isAir()) {
                        level.setBlock(m, Blocks.SNOW.defaultBlockState(), 2);
                    }
                }
            }
            case SAVANNA -> {
                if (Math.floorMod(h, grove ? 36 : 120) == 0) {
                    placeAcaciaTree(level, m, x, top, z, 4 + (int) Math.floorMod(h >> 8, 2));
                } else if (Math.floorMod(h, 24) == 0) {
                    m.set(x, top + 1, z);
                    if (level.getBlockState(m).isAir()) {
                        level.setBlock(m, Blocks.SHORT_GRASS.defaultBlockState(), 2);
                    }
                }
            }
        }
    }

    private static void placeSimpleTree(WorldGenLevel level, BlockPos.MutableBlockPos m, int x, int top, int z,
                                        BlockState log, BlockState leaves, int height) {
        for (int i = 1; i <= height; i++) {
            m.set(x, top + i, z);
            level.setBlock(m, log, 2);
        }
        for (int dy = height - 1; dy <= height + 1; dy++) {
            int rad = (dy == height + 1) ? 1 : 2;
            for (int ox = -rad; ox <= rad; ox++) {
                for (int oz = -rad; oz <= rad; oz++) {
                    if (Math.abs(ox) == rad && Math.abs(oz) == rad && dy == height + 1) continue;
                    m.set(x + ox, top + dy, z + oz);
                    if (level.getBlockState(m).isAir()) level.setBlock(m, leaves, 2);
                }
            }
        }
    }

    private static void placeSpruceTree(WorldGenLevel level, BlockPos.MutableBlockPos m, int x, int top, int z, int height) {
        BlockState log = Blocks.SPRUCE_LOG.defaultBlockState();
        BlockState leaves = Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        for (int i = 1; i <= height; i++) {
            m.set(x, top + i, z);
            level.setBlock(m, log, 2);
        }
        for (int dy = 2; dy <= height + 1; dy++) {
            int rad = (dy >= height) ? 1 : 2;
            if (dy == height + 1) rad = 0;
            for (int ox = -rad; ox <= rad; ox++) {
                for (int oz = -rad; oz <= rad; oz++) {
                    if (Math.abs(ox) + Math.abs(oz) > rad + 1) continue;
                    m.set(x + ox, top + dy, z + oz);
                    if (level.getBlockState(m).isAir()) level.setBlock(m, leaves, 2);
                }
            }
        }
    }

    private static void placeAcaciaTree(WorldGenLevel level, BlockPos.MutableBlockPos m, int x, int top, int z, int height) {
        BlockState log = Blocks.ACACIA_LOG.defaultBlockState();
        BlockState leaves = Blocks.ACACIA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        int tx = x;
        for (int i = 1; i <= height; i++) {
            if (i >= height - 1) tx++;
            m.set(tx, top + i, z);
            level.setBlock(m, log, 2);
        }
        for (int ox = -2; ox <= 2; ox++) {
            for (int oz = -2; oz <= 2; oz++) {
                if (Math.abs(ox) == 2 && Math.abs(oz) == 2) continue;
                m.set(tx + ox, top + height + 1, z + oz);
                if (level.getBlockState(m).isAir()) level.setBlock(m, leaves, 2);
            }
        }
    }

    private static long hash(int x, int z) {
        long h = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL;
        h ^= (h >>> 31);
        h *= 0xBF58476D1CE4E5B9L;
        return h ^ (h >>> 29);
    }
}
