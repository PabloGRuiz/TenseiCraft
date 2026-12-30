package com.pablo.tenseicraft.world.arena;

import com.pablo.tenseicraft.world.arena.PatronArenaManager.Patron;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Construye las islas de prueba de los Patronos. Todo se coloca con bloques vanilla y sin actualizaciones de vecinos.
 * <ul>
 *     <li><b>Pantano de las Sombras</b> (Croaky): isla de barro y musgo con charcas, nenúfares, manglares secos y
 *     luces de ranas, bajo una noche violeta.</li>
 *     <li><b>Taller de Hilos</b> (Tomper): el suelo de madera de un costurero gigante, con una alfombra rosa,
 *     carretes de hilo enormes, agujas clavadas y botones caídos.</li>
 * </ul>
 * La isla mide {@link #RADIUS} de radio y la rodea un muro invisible para que nadie caiga al vacío.
 */
public final class PatronArenaBuilder {

    public static final int RADIUS = 26;
    private static final int WALL_R = 31;
    private static final int CLEAR_R = 34;
    private static final int FLAGS = Block.UPDATE_CLIENTS;

    private PatronArenaBuilder() {}

    public static BlockPos playerStart(BlockPos center) {
        return center.offset(0, 0, 16);
    }

    public static void build(ServerLevel level, Patron patron, BlockPos c, int slot, boolean clearFirst) {
        if (clearFirst) clear(level, c);
        RandomSource rnd = RandomSource.create(0x7E15EL * 31L + slot * 977L + patron.ordinal());
        if (patron == Patron.CROAKY) buildMarsh(level, c, rnd);
        else buildWorkshop(level, c, rnd);
        barrierRing(level, c);
    }

    // ------------------------------------------------------------------ utilidades

    private static void set(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, FLAGS);
    }

    private static double dist(int dx, int dz) {
        return Math.sqrt(dx * dx + dz * dz);
    }

    private static void clear(ServerLevel level, BlockPos c) {
        BlockState air = Blocks.AIR.defaultBlockState();
        for (int dx = -CLEAR_R; dx <= CLEAR_R; dx++) {
            for (int dz = -CLEAR_R; dz <= CLEAR_R; dz++) {
                if (dist(dx, dz) > CLEAR_R) continue;
                for (int y = -6; y <= 30; y++) {
                    BlockPos p = c.offset(dx, y, dz);
                    if (!level.getBlockState(p).isAir()) set(level, p, air);
                }
            }
        }
    }

    private static void barrierRing(ServerLevel level, BlockPos c) {
        BlockState barrier = Blocks.BARRIER.defaultBlockState();
        for (int dx = -WALL_R - 1; dx <= WALL_R + 1; dx++) {
            for (int dz = -WALL_R - 1; dz <= WALL_R + 1; dz++) {
                double d = dist(dx, dz);
                if (d < WALL_R - 0.5D || d > WALL_R + 0.7D) continue;
                for (int y = -2; y <= 24; y++) set(level, c.offset(dx, y, dz), barrier);
            }
        }
    }

    // =====================================================================
    // Pantano de las Sombras (Croaky)
    // =====================================================================

    private static void buildMarsh(ServerLevel level, BlockPos c, RandomSource rnd) {
        BlockState mud = Blocks.MUD.defaultBlockState();
        BlockState packed = Blocks.PACKED_MUD.defaultBlockState();
        BlockState moss = Blocks.MOSS_BLOCK.defaultBlockState();
        BlockState water = Blocks.WATER.defaultBlockState();
        BlockState muddyRoots = Blocks.MUDDY_MANGROVE_ROOTS.defaultBlockState();

        // Charcas interiores (lejos del centro y de la llegada)
        int ponds = 4 + rnd.nextInt(3);
        int[][] pond = new int[ponds][3];
        for (int i = 0; i < ponds; i++) {
            double a = rnd.nextDouble() * Math.PI * 2.0D;
            double d = 10.0D + rnd.nextDouble() * 11.0D;
            pond[i][0] = (int) Math.round(Math.cos(a) * d);
            pond[i][1] = (int) Math.round(Math.sin(a) * d);
            pond[i][2] = 2 + rnd.nextInt(2);
        }

        for (int dx = -WALL_R; dx <= WALL_R; dx++) {
            for (int dz = -WALL_R; dz <= WALL_R; dz++) {
                double d = dist(dx, dz);
                if (d > WALL_R - 0.5D) continue;
                // Base de barro
                for (int y = -4; y <= -2; y++) set(level, c.offset(dx, y, dz), y == -4 ? packed : mud);
                BlockPos top = c.offset(dx, -1, dz);
                if (d > RADIUS) {
                    // Borde inundado
                    set(level, top, water);
                    if (rnd.nextInt(9) == 0) set(level, top.above(), Blocks.LILY_PAD.defaultBlockState());
                    continue;
                }
                boolean inPond = false;
                for (int[] p : pond) {
                    if (dist(dx - p[0], dz - p[1]) <= p[2] + rnd.nextDouble() * 0.6D) {
                        inPond = true;
                        break;
                    }
                }
                if (inPond && Math.abs(dz - 16) > 3) {
                    set(level, top, water);
                    if (rnd.nextInt(5) == 0) set(level, top.above(), Blocks.LILY_PAD.defaultBlockState());
                    continue;
                }
                int r = rnd.nextInt(12);
                set(level, top, r < 6 ? moss : (r < 9 ? mud : (r < 11 ? muddyRoots : Blocks.SCULK.defaultBlockState())));
                // Vegetación baja
                if (d > 4.0D && Math.abs(dz - 16) > 2 && rnd.nextInt(7) == 0) {
                    BlockState plant = switch (rnd.nextInt(4)) {
                        case 0 -> Blocks.SHORT_GRASS.defaultBlockState();
                        case 1 -> Blocks.FERN.defaultBlockState();
                        case 2 -> Blocks.MOSS_CARPET.defaultBlockState();
                        default -> Blocks.BROWN_MUSHROOM.defaultBlockState();
                    };
                    set(level, top.above(), plant);
                }
                // Luces de ranas hundidas en el suelo
                if (d > 6.0D && rnd.nextInt(70) == 0) {
                    set(level, top, (rnd.nextBoolean() ? Blocks.VERDANT_FROGLIGHT : Blocks.PEARLESCENT_FROGLIGHT).defaultBlockState());
                }
            }
        }

        // Postes de luz de manglar alrededor del claro
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * 2.0D * i / 8.0D + Math.PI / 8.0D;
            int x = (int) Math.round(Math.cos(a) * 19.0D);
            int z = (int) Math.round(Math.sin(a) * 19.0D);
            BlockPos base = c.offset(x, 0, z);
            set(level, base.below(), mud);
            for (int h = 0; h < 3; h++) set(level, base.above(h), Blocks.MANGROVE_LOG.defaultBlockState());
            set(level, base.above(3), Blocks.OCHRE_FROGLIGHT.defaultBlockState());
            set(level, base.above(4), Blocks.MANGROVE_ROOTS.defaultBlockState());
        }

        // Manglares secos cerca del borde
        for (int i = 0; i < 10; i++) {
            double a = rnd.nextDouble() * Math.PI * 2.0D;
            double d = 23.0D + rnd.nextDouble() * 2.5D;
            int x = (int) Math.round(Math.cos(a) * d);
            int z = (int) Math.round(Math.sin(a) * d);
            if (Math.abs(x) < 4 && z > 10) continue; // no tapar la llegada
            deadMangrove(level, c.offset(x, 0, z), rnd);
        }

        // Charco oscuro central donde nace la sombra
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -7; dz <= -3; dz++) {
                if (dist(dx, dz + 5) <= 2.2D) set(level, c.offset(dx, -1, dz), Blocks.BLACK_CONCRETE_POWDER.defaultBlockState());
            }
        }
    }

    private static void deadMangrove(ServerLevel level, BlockPos base, RandomSource rnd) {
        int h = 5 + rnd.nextInt(4);
        // Raíces en zancos
        for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            set(level, base.offset(o[0], 0, o[1]), Blocks.MANGROVE_ROOTS.defaultBlockState());
        }
        for (int y = 0; y < h; y++) set(level, base.above(y), Blocks.MANGROVE_LOG.defaultBlockState());
        BlockPos top = base.above(h);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int dy = 0; dy <= 1; dy++) {
                    if (Math.abs(dx) + Math.abs(dz) + dy > 3 || rnd.nextInt(4) == 0) continue;
                    BlockPos p = top.offset(dx, dy, dz);
                    if (level.getBlockState(p).isAir()) set(level, p, Blocks.MANGROVE_LEAVES.defaultBlockState()
                            .setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
                }
            }
        }
        for (int i = 0; i < 3; i++) {
            BlockPos v = top.offset(rnd.nextInt(3) - 1, -1, rnd.nextInt(3) - 1);
            if (level.getBlockState(v).isAir()) set(level, v, Blocks.HANGING_ROOTS.defaultBlockState());
        }
    }

    // =====================================================================
    // Taller de Hilos (Tomper)
    // =====================================================================

    private static final Block[] THREAD_WOOL = {
            Blocks.RED_WOOL, Blocks.LIGHT_BLUE_WOOL, Blocks.YELLOW_WOOL, Blocks.LIME_WOOL,
            Blocks.PURPLE_WOOL, Blocks.ORANGE_WOOL, Blocks.MAGENTA_WOOL, Blocks.CYAN_WOOL};

    private static void buildWorkshop(ServerLevel level, BlockPos c, RandomSource rnd) {
        BlockState oak = Blocks.OAK_PLANKS.defaultBlockState();
        BlockState birch = Blocks.BIRCH_PLANKS.defaultBlockState();
        BlockState under = Blocks.SPRUCE_PLANKS.defaultBlockState();
        BlockState rug = Blocks.PINK_WOOL.defaultBlockState();
        BlockState rugEdge = Blocks.WHITE_WOOL.defaultBlockState();

        for (int dx = -WALL_R; dx <= WALL_R; dx++) {
            for (int dz = -WALL_R; dz <= WALL_R; dz++) {
                double d = dist(dx, dz);
                if (d > WALL_R - 0.5D) continue;
                for (int y = -3; y <= -2; y++) set(level, c.offset(dx, y, dz), under);
                BlockPos top = c.offset(dx, -1, dz);
                if (d <= 12.0D) set(level, top, rug);
                else if (d <= 13.2D) set(level, top, rugEdge);
                else set(level, top, ((Math.floorDiv(dx, 3) + Math.floorDiv(dz, 3)) & 1) == 0 ? oak : birch);
                // Borde acolchado: un cojín de lana blanca
                if (d > RADIUS + 1.5D) {
                    for (int y = 0; y < 3; y++) set(level, c.offset(dx, y, dz), y == 2 ? Blocks.PINK_WOOL.defaultBlockState() : rugEdge);
                }
            }
        }

        // Cinta métrica a lo largo del suelo (fuera de la alfombra)
        for (int dx = -RADIUS; dx <= RADIUS; dx++) {
            if (Math.abs(dx) <= 13) continue;
            BlockState tape = (dx % 4 == 0) ? Blocks.BLACK_CONCRETE.defaultBlockState() : Blocks.YELLOW_CONCRETE.defaultBlockState();
            set(level, c.offset(dx, -1, 0), tape);
            set(level, c.offset(dx, -1, 1), Blocks.YELLOW_CONCRETE.defaultBlockState());
        }

        // Carretes gigantes alrededor
        for (int i = 0; i < 6; i++) {
            double a = Math.PI * 2.0D * i / 6.0D + Math.PI / 6.0D;
            int x = (int) Math.round(Math.cos(a) * 21.5D);
            int z = (int) Math.round(Math.sin(a) * 21.5D);
            spool(level, c.offset(x, 0, z), THREAD_WOOL[(i + rnd.nextInt(THREAD_WOOL.length)) % THREAD_WOOL.length].defaultBlockState());
        }

        // Agujas clavadas en el suelo
        for (int i = 0; i < 3; i++) {
            double a = Math.PI * 2.0D * i / 3.0D + 0.4D;
            int x = (int) Math.round(Math.cos(a) * 16.0D);
            int z = (int) Math.round(Math.sin(a) * 16.0D);
            if (Math.abs(x) < 3 && z > 10) x += 6;
            needle(level, c.offset(x, 0, z), 9 + rnd.nextInt(4));
        }

        // Botones caídos (discos de color con cuatro agujeros)
        for (int i = 0; i < 5; i++) {
            double a = rnd.nextDouble() * Math.PI * 2.0D;
            double d = 14.5D + rnd.nextDouble() * 8.0D;
            int x = (int) Math.round(Math.cos(a) * d);
            int z = (int) Math.round(Math.sin(a) * d);
            if (Math.abs(x) < 4 && z > 10) continue;
            button(level, c.offset(x, -1, z), THREAD_WOOL[rnd.nextInt(THREAD_WOOL.length)]);
        }

        // Ovillo suelto y dedal
        yarnBall(level, c.offset(-9, 0, -16), Blocks.LIGHT_BLUE_WOOL.defaultBlockState());
        thimble(level, c.offset(10, 0, -15));
    }

    private static void spool(ServerLevel level, BlockPos base, BlockState thread) {
        BlockState cap = Blocks.STRIPPED_OAK_LOG.defaultBlockState();
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                double d = dist(dx, dz);
                if (d > 3.4D) continue;
                set(level, base.offset(dx, 0, dz), cap);
                set(level, base.offset(dx, 6, dz), cap);
                if (d <= 2.5D) {
                    for (int y = 1; y <= 5; y++) set(level, base.offset(dx, y, dz), thread);
                }
            }
        }
        for (int y = 0; y <= 7; y++) set(level, base.above(y), Blocks.OAK_LOG.defaultBlockState());
        // Hilo suelto colgando
        for (int y = 1; y <= 4; y++) set(level, base.offset(3, y, 0), Blocks.TRIPWIRE.defaultBlockState());
    }

    private static void needle(ServerLevel level, BlockPos base, int height) {
        for (int y = 0; y < height; y++) set(level, base.above(y), Blocks.IRON_BLOCK.defaultBlockState());
        BlockPos eye = base.above(height);
        set(level, eye, Blocks.IRON_BARS.defaultBlockState());
        set(level, eye.above(), Blocks.IRON_BARS.defaultBlockState());
        set(level, eye.above(2), Blocks.IRON_BLOCK.defaultBlockState());
        set(level, eye.above(3), Blocks.LIGHTNING_ROD.defaultBlockState());
    }

    private static void button(ServerLevel level, BlockPos center, Block color) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (dist(dx, dz) > 2.4D) continue;
                boolean hole = Math.abs(dx) == 1 && Math.abs(dz) == 1;
                set(level, center.offset(dx, 0, dz), hole ? Blocks.BLACK_WOOL.defaultBlockState() : color.defaultBlockState());
            }
        }
    }

    private static void yarnBall(ServerLevel level, BlockPos base, BlockState wool) {
        BlockPos c = base.above(2);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (Math.sqrt(dx * dx + dy * dy + dz * dz) <= 2.4D) set(level, c.offset(dx, dy, dz), wool);
                }
            }
        }
    }

    private static void thimble(ServerLevel level, BlockPos base) {
        for (int y = 0; y <= 3; y++) {
            double r = 2.4D - y * 0.25D;
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    double d = dist(dx, dz);
                    if (d > r) continue;
                    boolean shell = y == 3 || d > r - 1.0D;
                    if (shell) set(level, base.offset(dx, y, dz), (y % 2 == 0 ? Blocks.IRON_BLOCK : Blocks.CHISELED_STONE_BRICKS).defaultBlockState());
                }
            }
        }
    }
}
