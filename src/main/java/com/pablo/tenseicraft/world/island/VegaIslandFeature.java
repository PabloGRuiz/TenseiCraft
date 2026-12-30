package com.pablo.tenseicraft.world.island;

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

/**
 * Da forma a la Isla Grande alrededor de Ciudad Vega, chunk a chunk (ver {@link VegaIsland}):
 * tierra llana a la altura de la ciudad, playa en pendiente, plataforma y mar, transición suave al terreno
 * original, palmeras en el anillo de bosque y un puente de piedra hacia el sur (tras la Puerta Sur y el
 * punto de aparición).
 */
public class VegaIslandFeature extends Feature<NoneFeatureConfiguration> {

    /** Lithosphere sube el mundo hasta y=512: se recorta lo que haga falta (el bucle termina en la superficie original). */
    private static final int MAX_CLEAR = 520;

    public VegaIslandFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WorldGenLevel level = ctx.level();
        ServerLevel server = level.getLevel();
        if (server.dimension() != Level.OVERWORLD || !VegaIsland.isEnabled(server.getSeed())) return false;

        int[] c = VegaIsland.center(server);
        BlockPos origin = ctx.origin();
        int minX = (origin.getX() >> 4) << 4;
        int minZ = (origin.getZ() >> 4) << 4;
        long seed = server.getSeed();

        // Salida rápida: chunk lejos de la isla y fuera de la franja del puente
        double ndx = Math.max(Math.abs(minX + 8 - c[0]) - 8, 0);
        double ndz = Math.max(Math.abs(minZ + 8 - c[1]) - 8, 0);
        boolean nearIsland = ndx * ndx + ndz * ndz <= (VegaIsland.BLEND_R + 16) * (VegaIsland.BLEND_R + 16);
        boolean inBridgeStrip = (Math.abs(minX + 8 - c[0]) <= 8 + VegaIsland.BRIDGE_HALF_WIDTH + 1
                && minZ + 15 - c[1] >= VegaIsland.BRIDGE_START && minZ - c[1] <= VegaIsland.BRIDGE_MAX)
                // Puente Este (hacia Polaris, la capital)
                || (Math.abs(minZ + 8 - c[1]) <= 8 + VegaIsland.BRIDGE_HALF_WIDTH + 1
                && minX + 15 - c[0] >= VegaIsland.BRIDGE_START && minX - c[0] <= VegaIsland.BRIDGE_MAX);
        if (!nearIsland && !inBridgeStrip) return false;

        int sea = server.getSeaLevel();
        int base = VegaIsland.baseY(sea);
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();

        for (int x = minX; x < minX + 16; x++) {
            for (int z = minZ; z < minZ + 16; z++) {
                int dx = x - c[0];
                int dz = z - c[1];
                double re = VegaIsland.effectiveRadius(dx, dz, seed);
                int orig = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
                int top = Integer.MIN_VALUE;
                if (re <= VegaIsland.BLEND_R) {
                    top = shapedTop(re, base, sea, orig);
                    shapeColumn(level, m, x, z, top, orig, sea, re);
                    if (re > 150 && re <= VegaIsland.BEACH_R - 6) {
                        maybePalm(level, m, x, z, top, sea, re, dx, dz, minX, minZ);
                    }
                }
                if (Math.abs(dx) <= VegaIsland.BRIDGE_HALF_WIDTH && dz >= VegaIsland.BRIDGE_START
                        && dz <= VegaIsland.BRIDGE_MAX) {
                    int finalTop = top != Integer.MIN_VALUE ? top : orig;
                    buildBridge(level, m, x, z, dx, dz, finalTop, base, sea);
                }
                if (Math.abs(dz) <= VegaIsland.BRIDGE_HALF_WIDTH && dx >= VegaIsland.BRIDGE_START
                        && dx <= VegaIsland.BRIDGE_MAX) {
                    int finalTop = top != Integer.MIN_VALUE ? top : orig;
                    // Mismo puente girado: el lateral es dz y el avance es dx
                    buildBridge(level, m, x, z, dz, dx, finalTop, base, sea);
                }
            }
        }
        return true;
    }

    /** Altura final del suelo según el radio efectivo. */
    private static int shapedTop(double re, int base, int sea, int orig) {
        if (re <= VegaIsland.LAND_R) return base - 1;
        if (re <= VegaIsland.BEACH_R) {
            return (int) Math.round(lerp(base - 1, sea - 1, (re - VegaIsland.LAND_R) / (VegaIsland.BEACH_R - VegaIsland.LAND_R)));
        }
        int floor = sea - 11;
        if (re <= VegaIsland.SHELF_R) {
            return (int) Math.round(lerp(sea - 2, floor, (re - VegaIsland.BEACH_R) / (VegaIsland.SHELF_R - VegaIsland.BEACH_R)));
        }
        if (re <= VegaIsland.SEA_R) return floor;
        // Transición al terreno original (si ya era más profundo, se deja como estaba)
        if (orig <= floor) return orig;
        double t = (re - VegaIsland.SEA_R) / (VegaIsland.BLEND_R - VegaIsland.SEA_R);
        t = t * t * (3 - 2 * t);
        return (int) Math.round(lerp(floor, orig, t));
    }

    private static void shapeColumn(WorldGenLevel level, BlockPos.MutableBlockPos m, int x, int z,
                                    int top, int orig, int sea, double re) {
        boolean land = top >= sea;
        boolean beach = re > VegaIsland.LAND_R - 2 && re <= VegaIsland.BEACH_R + 2;
        BlockState surface;
        BlockState under;
        if (land) {
            surface = beach ? Blocks.SAND.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState();
            under = beach ? Blocks.SAND.defaultBlockState() : Blocks.DIRT.defaultBlockState();
        } else {
            surface = re <= VegaIsland.SHELF_R ? Blocks.SAND.defaultBlockState()
                    : (((x * 31 + z * 17) & 7) == 0 ? Blocks.GRAVEL.defaultBlockState() : Blocks.SAND.defaultBlockState());
            under = Blocks.SAND.defaultBlockState();
        }

        // 1) Quitar todo lo que sobresale (montañas, salientes, árboles no hay aún)
        int clearTo = Math.min(Math.max(orig, top) + 2, top + MAX_CLEAR);
        for (int y = top + 1; y <= clearTo; y++) {
            m.set(x, y, z);
            BlockState want = y < sea ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState();
            if (!level.getBlockState(m).equals(want)) level.setBlock(m, want, 2);
        }
        // 2) Suelo: capa superior, subsuelo, y relleno de huecos (océano o cuevas) hasta tocar roca
        m.set(x, top, z);
        level.setBlock(m, surface, 2);
        for (int i = 1; i <= 3; i++) {
            m.set(x, top - i, z);
            level.setBlock(m, i == 3 && under.is(Blocks.SAND) ? Blocks.SANDSTONE.defaultBlockState() : under, 2);
        }
        for (int y = top - 4; y > level.getMinBuildHeight() + 1 && y > top - 128; y--) {
            m.set(x, y, z);
            BlockState st = level.getBlockState(m);
            if (!st.isAir() && st.getFluidState().isEmpty()) break;
            level.setBlock(m, Blocks.STONE.defaultBlockState(), 2);
        }
    }

    // ------------------------------------------------------------------ palmeras

    private static void maybePalm(WorldGenLevel level, BlockPos.MutableBlockPos m, int x, int z, int top, int sea,
                                  double re, int dx, int dz, int chunkMinX, int chunkMinZ) {
        if (top < sea) return;
        // El árbol entero tiene que caber en este chunk (otro chunk aún podría remodelar su terreno)
        if (x - chunkMinX < 4 || x - chunkMinX > 11 || z - chunkMinZ < 4 || z - chunkMinZ > 11) return;
        // Ni en el camino ni en el puente
        if (Math.abs(dx) <= 9 && dz > 0) return;
        long h = hash(x, z);
        boolean onBeach = re > VegaIsland.LAND_R - 2;
        int chance = onBeach ? 70 : 45;
        if (Math.floorMod(h, chance) != 0) return;

        int height = 5 + (int) Math.floorMod(h >> 8, 3);
        int leanX = (int) Math.floorMod(h >> 12, 3) - 1;
        int leanZ = (int) Math.floorMod(h >> 16, 3) - 1;
        BlockState log = Blocks.JUNGLE_LOG.defaultBlockState();
        BlockState leaves = Blocks.JUNGLE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);

        int tx = x, tz = z;
        for (int i = 1; i <= height; i++) {
            if (i == height - 1) { tx += leanX; tz += leanZ; }
            m.set(tx, top + i, tz);
            level.setBlock(m, log, 2);
        }
        int ty = top + height;
        m.set(tx, ty + 1, tz);
        level.setBlock(m, leaves, 2);
        int[][] arms = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] a : arms) {
            for (int k = 1; k <= 3; k++) {
                m.set(tx + a[0] * k, ty + (k == 3 ? -1 : 0), tz + a[1] * k);
                if (level.getBlockState(m).isAir()) level.setBlock(m, leaves, 2);
            }
        }
        int[][] diag = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
        for (int[] a : diag) {
            m.set(tx + a[0], ty, tz + a[1]);
            if (level.getBlockState(m).isAir()) level.setBlock(m, leaves, 2);
            m.set(tx + a[0] * 2, ty - 1, tz + a[1] * 2);
            if (level.getBlockState(m).isAir()) level.setBlock(m, leaves, 2);
        }
        // Algún coco a los pies de la palmera
        if (Math.floorMod(h >> 20, 3) == 0) {
            m.set(x + 1, top + 1, z);
            if (level.getBlockState(m).isAir()) level.setBlock(m, Blocks.MELON.defaultBlockState(), 2);
        }
    }

    // ------------------------------------------------------------------ puente

    private static void buildBridge(WorldGenLevel level, BlockPos.MutableBlockPos m, int x, int z, int dx, int dz,
                                    int finalTop, int base, int sea) {
        int deck = base - 1;
        boolean rail = Math.abs(dx) == VegaIsland.BRIDGE_HALF_WIDTH;
        BlockState road = ((x + z) % 4 == 0) ? Blocks.MOSSY_STONE_BRICKS.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState();

        if (finalTop >= deck && finalTop <= deck + 6 && dz <= 340) {
            // Sobre tierra firme: camino al ras (cortando la ladera si hace falta)
            for (int y = deck + 1; y <= finalTop + 1; y++) {
                m.set(x, y, z);
                level.setBlock(m, Blocks.AIR.defaultBlockState(), 2);
            }
            m.set(x, deck, z);
            level.setBlock(m, rail ? Blocks.CHISELED_STONE_BRICKS.defaultBlockState() : road, 2);
            return;
        }
        if (finalTop >= deck) return; // tierra alta lejos: aquí termina el puente

        // Tablero del puente
        m.set(x, deck, z);
        level.setBlock(m, rail ? Blocks.CHISELED_STONE_BRICKS.defaultBlockState() : road, 2);
        for (int y = deck + 1; y <= deck + 4; y++) {
            m.set(x, y, z);
            if (!level.getBlockState(m).isAir()) level.setBlock(m, Blocks.AIR.defaultBlockState(), 2);
        }
        if (rail) {
            m.set(x, deck + 1, z);
            level.setBlock(m, Blocks.STONE_BRICK_WALL.defaultBlockState(), 2);
            if (dz % 12 == 0) {
                m.set(x, deck + 2, z);
                level.setBlock(m, Blocks.LANTERN.defaultBlockState(), 2);
            }
        }
        // Pilares cada 12 bloques hasta el fondo
        if (dz % 12 == 0 && Math.abs(dx) >= 2) {
            for (int y = deck - 1; y > finalTop && y > deck - 128; y--) {
                m.set(x, y, z);
                level.setBlock(m, Blocks.STONE_BRICKS.defaultBlockState(), 2);
            }
        }
    }

    private static double lerp(double a, double b, double t) {
        t = Math.max(0.0D, Math.min(1.0D, t));
        return a + (b - a) * t;
    }

    private static long hash(int x, int z) {
        long h = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL;
        h ^= (h >>> 31);
        h *= 0xBF58476D1CE4E5B9L;
        return h ^ (h >>> 29);
    }
}
