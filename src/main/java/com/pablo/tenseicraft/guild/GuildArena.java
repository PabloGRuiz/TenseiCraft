package com.pablo.tenseicraft.guild;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * "Coliseo del Gremio": arena circular construida proceduralmente en la dimensión Entre Mundos.
 * Cada examen simultáneo usa su propio coliseo (slot) separado por {@link #SPACING} bloques.
 *
 * Disposición (radio desde el centro):
 *  - 0..19   suelo de combate (emblema dorado, anillos de piedra lisa, linternas marinas empotradas)
 *  - 19..20.5 muro de ladrillo de piedra + columna de barrera invisible (nadie sale ni entra volando)
 *  - 20.5..26 gradas escalonadas donde se sienta el público
 */
public final class GuildArena {

    public static final int BASE_X = 6000;
    public static final int BASE_Z = 0;
    public static final int SPACING = 160;
    public static final int FLOOR_Y = 20; // la dimensión empieza en Y=0: dejamos margen para el marcador
    public static final int FIGHT_RADIUS = 18;
    private static final int OUTER = 26;

    private GuildArena() {}

    public static BlockPos center(int slot) {
        return new BlockPos(BASE_X + slot * SPACING, FLOOR_Y, BASE_Z);
    }

    /** Altura (superficie superior) de la grada en un radio dado. */
    public static int standTop(double r) {
        if (r < 22.0) return 3;
        if (r < 23.5) return 4;
        return 5;
    }

    public static void ensureBuilt(ServerLevel level, int slot) {
        BlockPos c = center(slot);
        BlockPos marker = c.below();
        if (level.getBlockState(marker).is(Blocks.BEDROCK)) {
            return;
        }
        build(level, c);
        level.setBlock(marker, Blocks.BEDROCK.defaultBlockState(), 2);
    }

    private static void set(ServerLevel level, BlockPos.MutableBlockPos pos, int x, int y, int z, BlockState state) {
        pos.set(x, y, z);
        level.setBlock(pos, state, 2);
    }

    private static void build(ServerLevel level, BlockPos c) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int cx = c.getX();
        int cz = c.getZ();
        int y0 = c.getY();

        for (int dx = -OUTER; dx <= OUTER; dx++) {
            for (int dz = -OUTER; dz <= OUTER; dz++) {
                double r = Math.sqrt(dx * dx + dz * dz);
                if (r > OUTER) continue;
                int x = cx + dx;
                int z = cz + dz;
                double angle = Math.toDegrees(Math.atan2(dz, dx));
                if (angle < 0) angle += 360.0;

                if (r < 19.0) {
                    // Suelo de combate
                    BlockState floor;
                    if (r < 1.6) {
                        floor = Blocks.GOLD_BLOCK.defaultBlockState();
                    } else if (r < 3.2) {
                        floor = Blocks.CHISELED_STONE_BRICKS.defaultBlockState();
                    } else if ((r >= 6.4 && r < 7.4) || (r >= 13.4 && r < 14.4)) {
                        floor = Blocks.SMOOTH_STONE.defaultBlockState();
                    } else if (r >= 16.0 && r < 17.0 && (Math.round(angle) % 30 < 4)) {
                        floor = Blocks.SEA_LANTERN.defaultBlockState();
                    } else if (((dx * 31 + dz * 17) & 7) == 0) {
                        floor = Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
                    } else if (((dx * 13 + dz * 7) & 3) == 0) {
                        floor = Blocks.STONE_BRICKS.defaultBlockState();
                    } else {
                        floor = Blocks.POLISHED_ANDESITE.defaultBlockState();
                    }
                    set(level, pos, x, y0, z, floor);
                    for (int y = y0 + 1; y <= y0 + 14; y++) {
                        set(level, pos, x, y, z, Blocks.AIR.defaultBlockState());
                    }
                } else if (r < 20.5) {
                    // Muro perimetral + barrera invisible
                    for (int y = y0; y <= y0 + 2; y++) {
                        set(level, pos, x, y, z, Blocks.STONE_BRICKS.defaultBlockState());
                    }
                    set(level, pos, x, y0 + 3, z, Blocks.STONE_BRICK_WALL.defaultBlockState());
                    for (int y = y0 + 4; y <= y0 + 16; y++) {
                        set(level, pos, x, y, z, Blocks.BARRIER.defaultBlockState());
                    }
                } else {
                    // Gradas
                    int top = y0 + standTop(r);
                    for (int y = y0; y <= top; y++) {
                        boolean seat = (y == top);
                        BlockState st;
                        if (seat && Math.round(angle) % 45 < 3) {
                            st = Blocks.SEA_LANTERN.defaultBlockState();
                        } else if (seat) {
                            st = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
                        } else {
                            st = Blocks.DEEPSLATE_BRICKS.defaultBlockState();
                        }
                        set(level, pos, x, y, z, st);
                    }
                    for (int y = top + 1; y <= y0 + 9; y++) {
                        set(level, pos, x, y, z, Blocks.AIR.defaultBlockState());
                    }
                }
            }
        }

        // Faroles colgantes en el muro (8 direcciones)
        for (int i = 0; i < 8; i++) {
            double a = Math.toRadians(i * 45.0 + 22.5);
            int lx = cx + (int) Math.round(Math.cos(a) * 18.4);
            int lz = cz + (int) Math.round(Math.sin(a) * 18.4);
            set(level, pos, lx, y0 + 1, lz, Blocks.LANTERN.defaultBlockState());
        }
    }
}
