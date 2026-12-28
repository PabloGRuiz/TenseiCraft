package com.pablo.tenseicraft.world.cultist;

import com.pablo.tenseicraft.blocks.CatacombDoorBlock;
import com.pablo.tenseicraft.init.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * Constructor arquitectónico del Castillo de los Cultistas (Mazmorra del Gate Rojo Rango B),
 * ubicado en una región dedicada y aislada de {@code tenseicraft:gate_realm} ({@link #ORIGIN}).
 */
public final class CultistCastleBuilder {

    public static final BlockPos ORIGIN        = new BlockPos(10000, 80, 10000);
    public static final BlockPos SPAWN_POS     = ORIGIN.offset(0, 1, 4);
    public static final BlockPos EXIT_DOOR_POS = ORIGIN.offset(0, 1, 0);
    public static final BlockPos BOSS_POS      = ORIGIN.offset(0, 1, 52);

    private static final int VICTORY_GATE_Z_OFFSET = 61;

    private static final List<BlockPos> CULTIST_SPAWNS = List.of(
            ORIGIN.offset(-6, 1, 10),
            ORIGIN.offset(6, 1, 10),
            ORIGIN.offset(-7, 1, 20),
            ORIGIN.offset(7, 1, 20),
            ORIGIN.offset(-7, 1, 30),
            ORIGIN.offset(7, 1, 30),
            ORIGIN.offset(-5, 1, 42),
            ORIGIN.offset(5, 1, 42)
    );

    private static final List<BlockPos> CHEST_POSITIONS = List.of(
            ORIGIN.offset(-15, 1, 24),
            ORIGIN.offset(15, 1, 24),
            ORIGIN.offset(-11, 1, 58),
            ORIGIN.offset(11, 1, 58)
    );

    private CultistCastleBuilder() {}

    public static List<BlockPos> getCultistSpawnPositions() {
        return CULTIST_SPAWNS;
    }

    public static List<BlockPos> getChestPositions() {
        return CHEST_POSITIONS;
    }

    /**
     * Construye el Castillo de los Cultistas en {@code gate_realm}. Es idempotente:
     * si la puerta de salida ya existe en {@link #EXIT_DOOR_POS}, no reconstruye.
     */
    public static void buildCastle(ServerLevel level) {
        if (level.getBlockState(EXIT_DOOR_POS).is(ModBlocks.CATACOMB_DOOR.get())) {
            return;
        }

        int ox = ORIGIN.getX();
        int oy = ORIGIN.getY();
        int oz = ORIGIN.getZ();

        BlockState wall = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        BlockState darkWall = Blocks.DEEPSLATE_BRICKS.defaultBlockState();
        BlockState floor = Blocks.DEEPSLATE_TILES.defaultBlockState();
        BlockState carpet = Blocks.RED_CARPET.defaultBlockState();
        BlockState redBlock = Blocks.NETHER_BRICKS.defaultBlockState();
        BlockState gilded = Blocks.GILDED_BLACKSTONE.defaultBlockState();
        BlockState pillar = Blocks.BASALT.defaultBlockState();
        BlockState amethyst = Blocks.AMETHYST_BLOCK.defaultBlockState();
        BlockState lantern = Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
        BlockState air = Blocks.AIR.defaultBlockState();

        // Carcasa gótica principal (38 de ancho x 70 de largo x 16 de alto)
        fillHollow(level, ox - 19, oy, oz - 2, ox + 19, oy + 16, oz + 67, wall, air);
        fill(level, ox - 18, oy, oz - 1, ox + 18, oy, oz + 66, floor);

        // Alfombra procesional carmesí de entrada hasta el trono
        fill(level, ox - 2, oy, oz + 1, ox + 2, oy, oz + 56, redBlock);
        fill(level, ox - 1, oy + 1, oz + 2, ox + 1, oy + 1, oz + 55, carpet);

        // Muralla divisoria entre Patio (z 0..14) y Gran Nave (z 14..38) con gran arco central
        fill(level, ox - 18, oy + 1, oz + 14, ox - 5, oy + 15, oz + 14, darkWall);
        fill(level, ox + 5, oy + 1, oz + 14, ox + 18, oy + 15, oz + 14, darkWall);
        fill(level, ox - 4, oy + 9, oz + 14, ox + 4, oy + 15, oz + 14, darkWall);

        // Muralla divisoria entre Gran Nave (z 14..38) y Salón del Trono (z 38..66)
        fill(level, ox - 18, oy + 1, oz + 38, ox - 5, oy + 15, oz + 38, darkWall);
        fill(level, ox + 5, oy + 1, oz + 38, ox + 18, oy + 15, oz + 38, darkWall);
        fill(level, ox - 4, oy + 10, oz + 38, ox + 4, oy + 15, oz + 38, gilded);

        // Columnas góticas y candelabros a lo largo de la Gran Nave y el Salón del Trono
        for (int dz : new int[]{6, 19, 26, 33, 44, 52, 60}) {
            buildPillar(level, ox - 9, oy + 1, oz + dz, 14, pillar);
            buildPillar(level, ox + 9, oy + 1, oz + dz, 14, pillar);
            level.setBlock(new BlockPos(ox - 8, oy + 10, oz + dz), lantern, 3);
            level.setBlock(new BlockPos(ox + 8, oy + 10, oz + dz), lantern, 3);
        }
        for (int dz : new int[]{10, 25, 48, 56}) {
            level.setBlock(new BlockPos(ox, oy + 13, oz + dz), lantern, 3);
        }

        // Plataforma ritual del Salón del Trono
        fill(level, ox - 6, oy, oz + 47, ox + 6, oy, oz + 57, gilded);
        fill(level, ox - 4, oy, oz + 49, ox + 4, oy, oz + 55, amethyst);

        // Trono oscuro al fondo (z + 59)
        fill(level, ox - 3, oy + 1, oz + 58, ox + 3, oy + 1, oz + 59, gilded);
        fill(level, ox - 2, oy + 2, oz + 59, ox + 2, oy + 6, oz + 59, wall);
        level.setBlock(new BlockPos(ox, oy + 4, oz + 58), amethyst, 3);

        // 4 cofres de tesoro Rango B
        placeChest(level, CHEST_POSITIONS.get(0), Direction.EAST);
        placeChest(level, CHEST_POSITIONS.get(1), Direction.WEST);
        placeChest(level, CHEST_POSITIONS.get(2), Direction.NORTH);
        placeChest(level, CHEST_POSITIONS.get(3), Direction.NORTH);

        // Puerta de salida de emergencia en la entrada
        level.setBlock(EXIT_DOOR_POS, ModBlocks.CATACOMB_DOOR.get().defaultBlockState()
                .setValue(CatacombDoorBlock.FACING, Direction.SOUTH), 3);
    }

    /** Abre el Gate Rojo giratorio gigante de regreso a Vega detrás del trono tras derrotar al Líder Cultista. */
    public static void placeVictoryReturnGate(ServerLevel level) {
        int ox = ORIGIN.getX();
        int y0 = ORIGIN.getY() + 1;
        int gz = ORIGIN.getZ() + VICTORY_GATE_Z_OFFSET;
        fill(level, ox - 3, y0, gz - 1, ox + 3, y0 + 5, gz + 1, Blocks.AIR.defaultBlockState());
        level.setBlock(new BlockPos(ox, y0, gz), ModBlocks.STORY_RED_GATE.get().defaultBlockState(), 3);
    }

    /** Limpia el portal de victoria al reiniciar el castillo. */
    public static void clearVictoryReturnGate(ServerLevel level) {
        int ox = ORIGIN.getX();
        int y0 = ORIGIN.getY() + 1;
        int gz = ORIGIN.getZ() + VICTORY_GATE_Z_OFFSET;
        level.setBlock(new BlockPos(ox, y0, gz), Blocks.AIR.defaultBlockState(), 3);
    }

    private static void fill(ServerLevel level, int x1, int y1, int z1, int x2, int y2, int z2, BlockState state) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                    p.set(x, y, z);
                    level.setBlock(p, state, 2);
                }
            }
        }
    }

    private static void fillHollow(ServerLevel level, int x1, int y1, int z1, int x2, int y2, int z2,
                                   BlockState shell, BlockState interior) {
        int minX = Math.min(x1, x2), maxX = Math.max(x1, x2);
        int minY = Math.min(y1, y2), maxY = Math.max(y1, y2);
        int minZ = Math.min(z1, z2), maxZ = Math.max(z1, z2);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    boolean border = x == minX || x == maxX || y == minY || y == maxY || z == minZ || z == maxZ;
                    p.set(x, y, z);
                    level.setBlock(p, border ? shell : interior, 2);
                }
            }
        }
    }

    private static void buildPillar(ServerLevel level, int x, int yStart, int z, int height, BlockState state) {
        for (int dy = 0; dy < height; dy++) {
            level.setBlock(new BlockPos(x, yStart + dy, z), state, 2);
        }
    }

    private static void placeChest(ServerLevel level, BlockPos pos, Direction facing) {
        level.setBlock(pos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing), 3);
    }
}
