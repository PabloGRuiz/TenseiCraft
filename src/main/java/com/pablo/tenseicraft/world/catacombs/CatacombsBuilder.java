package com.pablo.tenseicraft.world.catacombs;

import com.pablo.tenseicraft.blocks.CatacombDoorBlock;
import com.pablo.tenseicraft.init.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.List;

/**
 * Constructor arquitectónico laberíntico de las Catacumbas de Ciudad Vega ({@code tenseicraft:catacombs}):
 * <ul>
 *   <li>Piso 1 ({@link #FLOOR_1_Y}): Laberinto de Criptas Antiguas (~88 bloques de recorrido con pasillos, bifurcaciones, salas laterales y callejones con cofres).</li>
 *   <li>Piso 2 ({@link #FLOOR_2_Y}): Laberinto de Acueductos y Cámaras Selladas (~96 bloques con canales inundados, puentes cruzados y cámaras ocultas).</li>
 *   <li>Piso 3 ({@link #FLOOR_3_Y}): Galerías dobles del Osario + Gran Santuario del Soberano + Gate Rojo giratorio gigante.</li>
 * </ul>
 */
public final class CatacombsBuilder {

    public static final int FLOOR_1_Y = 100;
    public static final int FLOOR_2_Y = 64;
    public static final int FLOOR_3_Y = 28;

    public static final BlockPos FLOOR_1_SPAWN = new BlockPos(0, FLOOR_1_Y + 1, 3);
    public static final BlockPos FLOOR_2_SPAWN = new BlockPos(0, FLOOR_2_Y + 1, 3);
    public static final BlockPos FLOOR_3_SPAWN = new BlockPos(0, FLOOR_3_Y + 1, 3);

    public static final BlockPos FLOOR_1_EXIT_DOOR = new BlockPos(0, FLOOR_1_Y + 1, 0);
    public static final BlockPos FLOOR_1_NEXT_DOOR = new BlockPos(0, FLOOR_1_Y + 1, 86);

    public static final BlockPos FLOOR_2_EXIT_DOOR = new BlockPos(0, FLOOR_2_Y + 1, 0);
    public static final BlockPos FLOOR_2_NEXT_DOOR = new BlockPos(0, FLOOR_2_Y + 1, 94);

    public static final BlockPos FLOOR_3_EXIT_DOOR = new BlockPos(0, FLOOR_3_Y + 1, 0);
    public static final BlockPos FLOOR_3_BOSS_POS  = new BlockPos(0, FLOOR_3_Y + 1, 54);
    public static final BlockPos STORY_RED_GATE_POS = new BlockPos(0, FLOOR_3_Y + 1, 66);

    private static final List<BlockPos> FLOOR_1_CHESTS = List.of(
            new BlockPos(-22, FLOOR_1_Y + 1, 18),
            new BlockPos(22, FLOOR_1_Y + 1, 30),
            new BlockPos(-22, FLOOR_1_Y + 1, 54),
            new BlockPos(22, FLOOR_1_Y + 1, 60)
    );

    private static final List<BlockPos> FLOOR_2_CHESTS = List.of(
            new BlockPos(-24, FLOOR_2_Y + 1, 20),
            new BlockPos(24, FLOOR_2_Y + 1, 34),
            new BlockPos(-24, FLOOR_2_Y + 1, 58),
            new BlockPos(24, FLOOR_2_Y + 1, 66)
    );

    private static final List<BlockPos> FLOOR_3_CHESTS = List.of(
            new BlockPos(-20, FLOOR_3_Y + 1, 22),
            new BlockPos(20, FLOOR_3_Y + 1, 22),
            new BlockPos(-10, FLOOR_3_Y + 1, 70),
            new BlockPos(10, FLOOR_3_Y + 1, 70)
    );

    private CatacombsBuilder() {}

    public static List<BlockPos> getFloorChestPositions(int floor) {
        return switch (floor) {
            case 1 -> FLOOR_1_CHESTS;
            case 2 -> FLOOR_2_CHESTS;
            case 3 -> FLOOR_3_CHESTS;
            default -> List.of();
        };
    }

    /** Construye o reconstruye los 3 pisos laberínticos completos. */
    public static void buildAllFloors(ServerLevel level) {
        buildFloor1(level);
        buildFloor2(level);
        buildFloor3(level);
    }

    /** Coloca el Gate Rojo giratorio gigante (estilo Gate del mod, rojo carmesí) al fondo del Osario. */
    public static void placeStoryRedGate(ServerLevel level) {
        BlockState air = Blocks.AIR.defaultBlockState();
        // Despejar espacio libre alrededor del vórtice
        fill(level, -3, STORY_RED_GATE_POS.getY(), STORY_RED_GATE_POS.getZ() - 1,
                3, STORY_RED_GATE_POS.getY() + 5, STORY_RED_GATE_POS.getZ() + 1, air);
        level.setBlock(STORY_RED_GATE_POS, ModBlocks.STORY_RED_GATE.get().defaultBlockState(), 3);
    }

    /** Limpia el Gate Rojo al repoblar las Catacumbas. */
    public static void clearStoryRedGate(ServerLevel level) {
        level.setBlock(STORY_RED_GATE_POS, Blocks.AIR.defaultBlockState(), 3);
    }

    /** Construye la Cripta de Entrada de las Catacumbas en Ciudad Vega (compatible con mundos existentes). */
    public static BlockPos ensureOverworldEntrance(ServerLevel overworld, BlockPos vegaCenter) {
        int ex = vegaCenter.getX() - 16;
        int ez = vegaCenter.getZ() - 26;
        overworld.getChunk(ex >> 4, ez >> 4);
        int baseY = overworld.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, ex, ez);
        if (baseY < overworld.getMinBuildHeight() + 6) {
            baseY = vegaCenter.getY();
        }
        BlockPos doorPos = new BlockPos(ex, baseY + 1, ez - 2);
        if (overworld.getBlockState(doorPos).is(ModBlocks.CATACOMB_DOOR.get())) {
            return doorPos;
        }

        BlockState deepBrick = Blocks.DEEPSLATE_BRICKS.defaultBlockState();
        BlockState deepTile = Blocks.DEEPSLATE_TILES.defaultBlockState();
        BlockState mossy = Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
        BlockState cracked = Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
        BlockState ironBars = Blocks.IRON_BARS.defaultBlockState();
        BlockState soulLantern = Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false);

        fill(overworld, ex - 4, baseY - 2, ez - 4, ex + 4, baseY, ez + 4, deepBrick);
        fill(overworld, ex - 3, baseY, ez - 3, ex + 3, baseY, ez + 3, mossy);
        fill(overworld, ex - 4, baseY + 1, ez - 4, ex + 4, baseY + 7, ez + 4, Blocks.AIR.defaultBlockState());

        fill(overworld, ex - 3, baseY + 1, ez - 3, ex + 3, baseY + 4, ez - 3, deepBrick);
        fill(overworld, ex - 3, baseY + 1, ez - 2, ex - 3, baseY + 4, ez + 2, cracked);
        fill(overworld, ex + 3, baseY + 1, ez - 2, ex + 3, baseY + 4, ez + 2, cracked);
        fill(overworld, ex - 3, baseY + 5, ez - 3, ex + 3, baseY + 5, ez + 2, deepTile);
        fill(overworld, ex - 2, baseY + 6, ez - 2, ex + 2, baseY + 6, ez + 1, deepBrick);

        overworld.setBlock(new BlockPos(ex - 2, baseY + 1, ez + 2), deepBrick, 3);
        overworld.setBlock(new BlockPos(ex + 2, baseY + 1, ez + 2), deepBrick, 3);
        overworld.setBlock(new BlockPos(ex - 2, baseY + 2, ez + 2), soulLantern, 3);
        overworld.setBlock(new BlockPos(ex + 2, baseY + 2, ez + 2), soulLantern, 3);
        overworld.setBlock(new BlockPos(ex - 2, baseY + 3, ez - 2), ironBars, 3);
        overworld.setBlock(new BlockPos(ex + 2, baseY + 3, ez - 2), ironBars, 3);

        overworld.setBlock(doorPos, ModBlocks.CATACOMB_DOOR.get().defaultBlockState()
                .setValue(CatacombDoorBlock.FACING, Direction.SOUTH), 3);

        return doorPos;
    }

    // =========================================================================
    // PISO 1: LABERINTO DE CRIPTAS ANTIGUAS (Y = 100, recorrido ~88 bloques)
    // =========================================================================
    private static void buildFloor1(ServerLevel level) {
        int y = FLOOR_1_Y;
        BlockState wall = Blocks.DEEPSLATE_BRICKS.defaultBlockState();
        BlockState floor = Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
        BlockState path = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
        BlockState lantern = Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);

        // Bloque sólido exterior donde excavamos el laberinto real
        fill(level, -27, y, -3, 27, y + 8, 89, wall);

        // 1) Vestíbulo de entrada
        carveRoom(level, -5, y, -1, 5, 6, 10, floor, lantern);
        fill(level, -1, y, 0, 1, y, 10, path);

        // 2) Primera encrucijada (z=10..14): se abre a ala Oeste y ala Este
        carveCorridor(level, -18, y, 10, 18, 5, 14, floor, lantern);

        // Ala Oeste serpenteante: z 14 -> 34 -> callejón cofre 1 (-22, 18) -> sala intermedia -> z 58
        carveCorridor(level, -18, y, 14, -14, 5, 36, floor, lantern);
        carveRoom(level, -24, y, 15, -18, 5, 22, floor, lantern); // Callejón cofre 1
        carveCorridor(level, -14, y, 32, 0, 5, 36, floor, lantern); // Conexión al centro
        carveRoom(level, -18, y, 36, -8, 6, 46, floor, lantern); // Sala de criptas oeste
        carveCorridor(level, -16, y, 46, -12, 5, 62, floor, lantern);
        carveRoom(level, -24, y, 50, -16, 5, 58, floor, lantern); // Callejón cofre 3
        carveCorridor(level, -14, y, 58, 0, 5, 62, floor, lantern); // Hacia la sala del Guardián

        // Ala Este serpenteante: z 14 -> sala cripta este -> callejón cofre 2 (22, 30) -> zigzag -> cofre 4 (22, 60)
        carveCorridor(level, 14, y, 14, 18, 5, 34, floor, lantern);
        carveRoom(level, 18, y, 26, 24, 5, 34, floor, lantern); // Callejón cofre 2
        carveCorridor(level, 2, y, 22, 14, 5, 26, floor, lantern); // Puente transversal hacia sala central
        carveRoom(level, -4, y, 20, 4, 6, 30, floor, lantern); // Cámara central de encrucijada
        carveCorridor(level, -2, y, 30, 2, 5, 48, floor, lantern); // Corredor central
        carveRoom(level, 8, y, 40, 18, 6, 50, floor, lantern); // Sala este inferior
        carveCorridor(level, 2, y, 44, 8, 5, 48, floor, lantern);
        carveCorridor(level, 14, y, 50, 18, 5, 64, floor, lantern);
        carveRoom(level, 18, y, 56, 24, 5, 64, floor, lantern); // Callejón cofre 4
        carveCorridor(level, 0, y, 60, 14, 5, 64, floor, lantern);

        // Pasillo final hacia la Gran Sala del Caballero del Osario
        carveCorridor(level, -2, y, 62, 2, 6, 70, path, lantern);

        // 3) Gran Sala del Caballero del Osario (z=70..87)
        carveRoom(level, -12, y, 70, 12, 7, 87, floor, lantern);
        fill(level, -2, y, 70, 2, y, 86, path);

        // Cofres escondidos en los 4 callejones del laberinto
        placeChest(level, FLOOR_1_CHESTS.get(0), Direction.EAST);
        placeChest(level, FLOOR_1_CHESTS.get(1), Direction.WEST);
        placeChest(level, FLOOR_1_CHESTS.get(2), Direction.EAST);
        placeChest(level, FLOOR_1_CHESTS.get(3), Direction.WEST);

        // Puertas
        level.setBlock(FLOOR_1_EXIT_DOOR, ModBlocks.CATACOMB_DOOR.get().defaultBlockState()
                .setValue(CatacombDoorBlock.FACING, Direction.SOUTH), 3);
        level.setBlock(FLOOR_1_NEXT_DOOR, ModBlocks.CATACOMB_DOOR.get().defaultBlockState()
                .setValue(CatacombDoorBlock.FACING, Direction.NORTH), 3);
    }

    // =========================================================================
    // PISO 2: LABERINTO DE ACUEDUCTOS Y CÁMARAS SELLADAS (Y = 64, ~96 bloques)
    // =========================================================================
    private static void buildFloor2(ServerLevel level) {
        int y = FLOOR_2_Y;
        BlockState wall = Blocks.DEEPSLATE_TILES.defaultBlockState();
        BlockState floor = Blocks.STONE_BRICKS.defaultBlockState();
        BlockState bridge = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
        BlockState water = Blocks.WATER.defaultBlockState();
        BlockState lantern = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);

        fill(level, -29, y - 1, -3, 29, y + 8, 97, wall);

        // 1) Vestíbulo
        carveRoom(level, -5, y, -1, 5, 6, 10, floor, lantern);

        // 2) Bifurcación norte con canal de agua central
        carveCorridor(level, -20, y, 10, 20, 5, 14, bridge, lantern);

        // Laberinto Oeste con cámaras inundadas y puentes
        carveCorridor(level, -20, y, 14, -16, 5, 42, bridge, lantern);
        carveRoom(level, -26, y, 16, -20, 5, 24, floor, lantern); // Cámara cofre 1
        carveCorridor(level, -16, y, 26, -4, 5, 30, bridge, lantern);
        carveRoom(level, -8, y, 22, 8, 6, 36, water, lantern); // Cisterna central inundada
        fill(level, -2, y, 22, 2, y, 36, bridge); // Puente norte-sur sobre la cisterna
        fill(level, -8, y, 27, 8, y, 30, bridge); // Puente este-oeste sobre la cisterna

        // Laberinto Este
        carveCorridor(level, 16, y, 14, 20, 5, 44, bridge, lantern);
        carveRoom(level, 20, y, 30, 26, 5, 38, floor, lantern); // Cámara cofre 2
        carveCorridor(level, 8, y, 27, 16, 5, 31, bridge, lantern);

        // Tramo medio-sur (z=36..74) con 2 bucles laberínticos y canales
        carveCorridor(level, -16, y, 42, -12, 5, 68, bridge, lantern);
        carveRoom(level, -26, y, 54, -16, 5, 62, floor, lantern); // Cámara cofre 3
        carveCorridor(level, -12, y, 50, 12, 5, 54, bridge, lantern);
        carveRoom(level, -6, y, 46, 6, 6, 58, water, lantern); // Segunda cisterna
        fill(level, -2, y, 46, 2, y, 58, bridge);
        fill(level, -6, y, 50, 6, y, 54, bridge);

        carveCorridor(level, 12, y, 44, 16, 5, 72, bridge, lantern);
        carveRoom(level, 16, y, 62, 26, 5, 70, floor, lantern); // Cámara cofre 4
        carveCorridor(level, -14, y, 66, 16, 5, 70, bridge, lantern);

        // Pasillo de acceso a la Sala del Centinela
        carveCorridor(level, -3, y, 70, 3, 6, 78, bridge, lantern);

        // 3) Gran Sala del Centinela del Osario (z=78..95)
        carveRoom(level, -13, y, 78, 13, 7, 95, floor, lantern);
        fill(level, -2, y, 78, 2, y, 94, bridge);

        // Cofres
        placeChest(level, FLOOR_2_CHESTS.get(0), Direction.EAST);
        placeChest(level, FLOOR_2_CHESTS.get(1), Direction.WEST);
        placeChest(level, FLOOR_2_CHESTS.get(2), Direction.EAST);
        placeChest(level, FLOOR_2_CHESTS.get(3), Direction.WEST);

        // Puertas
        level.setBlock(FLOOR_2_EXIT_DOOR, ModBlocks.CATACOMB_DOOR.get().defaultBlockState()
                .setValue(CatacombDoorBlock.FACING, Direction.SOUTH), 3);
        level.setBlock(FLOOR_2_NEXT_DOOR, ModBlocks.CATACOMB_DOOR.get().defaultBlockState()
                .setValue(CatacombDoorBlock.FACING, Direction.NORTH), 3);
    }

    // =========================================================================
    // PISO 3: GALERÍAS DEL OSARIO + GRAN SANTUARIO DEL SOBERANO (Y = 28)
    // =========================================================================
    private static void buildFloor3(ServerLevel level) {
        int y = FLOOR_3_Y;
        BlockState wall = Blocks.BLACKSTONE.defaultBlockState();
        BlockState brick = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        BlockState floor = Blocks.DEEPSLATE_TILES.defaultBlockState();
        BlockState amethyst = Blocks.AMETHYST_BLOCK.defaultBlockState();
        BlockState pillar = Blocks.BASALT.defaultBlockState();
        BlockState soulLantern = Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);

        fill(level, -26, y, -3, 26, y + 14, 79, wall);

        // 1) Vestíbulo y galerías laberínticas dobles (Oeste y Este) antes del Santuario
        carveRoom(level, -5, y, -1, 5, 6, 10, floor, soulLantern);
        carveCorridor(level, -18, y, 10, 18, 6, 14, brick, soulLantern);

        // Ala Oeste con cámara de relicario (cofre 1)
        carveCorridor(level, -18, y, 14, -14, 6, 36, floor, soulLantern);
        carveRoom(level, -23, y, 18, -18, 6, 26, floor, soulLantern);
        carveCorridor(level, -14, y, 32, -4, 6, 36, brick, soulLantern);

        // Ala Este con cámara de relicario (cofre 2)
        carveCorridor(level, 14, y, 14, 18, 6, 36, floor, soulLantern);
        carveRoom(level, 18, y, 18, 23, 6, 26, floor, soulLantern);
        carveCorridor(level, 4, y, 32, 14, 6, 36, brick, soulLantern);

        // Corredor central de entrada al Santuario
        carveCorridor(level, -4, y, 30, 4, 8, 40, brick, soulLantern);

        // 2) Gran Santuario del Soberano del Osario (z=40..76)
        carveRoom(level, -20, y, 40, 20, 13, 76, floor, soulLantern);

        // Plataforma de amatista del Soberano + camino hacia el Gate Rojo (z=66)
        fill(level, -7, y, 47, 7, y, 61, amethyst);
        fill(level, -3, y, 40, 3, y, 70, brick);

        // Columnas monumentales en el Santuario
        int[][] cols = {
                {-14, 46}, {14, 46}, {-16, 56}, {16, 56},
                {-14, 68}, {14, 68}
        };
        for (int[] c : cols) {
            buildPillar(level, c[0], y + 1, c[1], 12, pillar);
            level.setBlock(new BlockPos(c[0], y + 12, c[1]), amethyst, 3);
        }

        // Cofres
        placeChest(level, FLOOR_3_CHESTS.get(0), Direction.EAST);
        placeChest(level, FLOOR_3_CHESTS.get(1), Direction.WEST);
        placeChest(level, FLOOR_3_CHESTS.get(2), Direction.NORTH);
        placeChest(level, FLOOR_3_CHESTS.get(3), Direction.NORTH);

        // Puerta de retorno al Overworld
        level.setBlock(FLOOR_3_EXIT_DOOR, ModBlocks.CATACOMB_DOOR.get().defaultBlockState()
                .setValue(CatacombDoorBlock.FACING, Direction.SOUTH), 3);
    }

    // =========================================================================
    // Helpers de excavación laberíntica
    // =========================================================================
    private static void carveRoom(ServerLevel level, int x1, int yFloor, int z1, int x2, int height, int z2,
                                  BlockState floorState, BlockState lantern) {
        int minX = Math.min(x1, x2), maxX = Math.max(x1, x2);
        int minZ = Math.min(z1, z2), maxZ = Math.max(z1, z2);
        fill(level, minX, yFloor, minZ, maxX, yFloor, maxZ, floorState);
        fill(level, minX, yFloor + 1, minZ, maxX, yFloor + height, maxZ, Blocks.AIR.defaultBlockState());
        // Iluminación espaciada en el techo
        for (int lx = minX + 3; lx <= maxX - 3; lx += 8) {
            for (int lz = minZ + 3; lz <= maxZ - 3; lz += 8) {
                level.setBlock(new BlockPos(lx, yFloor + height, lz), lantern, 2);
            }
        }
        level.setBlock(new BlockPos((minX + maxX) / 2, yFloor + height, (minZ + maxZ) / 2), lantern, 2);
    }

    private static void carveCorridor(ServerLevel level, int x1, int yFloor, int z1, int x2, int height, int z2,
                                      BlockState floorState, BlockState lantern) {
        carveRoom(level, x1, yFloor, z1, x2, height, z2, floorState, lantern);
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

    private static void buildPillar(ServerLevel level, int x, int yStart, int z, int height, BlockState state) {
        for (int dy = 0; dy < height; dy++) {
            level.setBlock(new BlockPos(x, yStart + dy, z), state, 2);
        }
    }

    private static void placeChest(ServerLevel level, BlockPos pos, Direction facing) {
        level.setBlock(pos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing), 3);
    }
}
