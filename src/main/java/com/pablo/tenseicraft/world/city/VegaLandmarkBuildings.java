package com.pablo.tenseicraft.world.city;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Edificios emblemáticos 100% originales de Ciudad Vega y mobiliario urbano de su Plaza/Bosque Central:
 * - Torre de los Grimorios (Distrito Arcano, parcela -2,-2)
 * - Cuartel / Dojo de los Segadores Espirituales (Distrito de las Sombras, parcela -2,+2)
 * - Boticario Prismático del Alquimista (Distrito Artesanal, parcela +2,-1)
 * - Puestos de mercado con toldos, bancos de plaza, nenúfares y fuente central "Estrella Vega".
 */
public final class VegaLandmarkBuildings {

    private VegaLandmarkBuildings() {}

    private static void set(WorldGenLevel level, BoundingBox box, int x, int y, int z, BlockState state) {
        if (box.isInside(x, y, z)) {
            level.setBlock(new BlockPos(x, y, z), state, 2);
        }
    }

    private static void fill(WorldGenLevel level, BoundingBox box, int x1, int y1, int z1, int x2, int y2, int z2, BlockState state) {
        int minX = Math.max(Math.min(x1, x2), box.minX());
        int maxX = Math.min(Math.max(x1, x2), box.maxX());
        int minY = Math.max(Math.min(y1, y2), box.minY());
        int maxY = Math.min(Math.max(y1, y2), box.maxY());
        int minZ = Math.max(Math.min(z1, z2), box.minZ());
        int maxZ = Math.min(Math.max(z1, z2), box.maxZ());
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int y = minY; y <= maxY; y++) {
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    p.set(x, y, z);
                    level.setBlock(p, state, 2);
                }
            }
        }
    }

    // =========================================================================
    // 1. TORRE DE LOS GRIMORIOS (Hechicero Anciano — Distrito Arcano)
    // =========================================================================
    public static void buildGrimoireTower(WorldGenLevel level, BoundingBox box, int cx, int baseY, int cz) {
        BlockState deepBrick = Blocks.DEEPSLATE_BRICKS.defaultBlockState();
        BlockState deepPol = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
        BlockState deepTile = Blocks.DEEPSLATE_TILES.defaultBlockState();
        BlockState stoneChis = Blocks.CHISELED_STONE_BRICKS.defaultBlockState();
        BlockState purpleGlass = Blocks.PURPLE_STAINED_GLASS_PANE.defaultBlockState();
        BlockState blueGlass = Blocks.BLUE_STAINED_GLASS_PANE.defaultBlockState();
        BlockState amethyst = Blocks.AMETHYST_BLOCK.defaultBlockState();
        BlockState oakPlanks = Blocks.DARK_OAK_PLANKS.defaultBlockState();
        BlockState bookshelf = Blocks.BOOKSHELF.defaultBlockState();
        BlockState soulLantern = Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false);
        BlockState hangSoul = Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);

        // Zócalo octogonal amplio (radio 6) + escalinata de acceso al Sur
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
                int man = Math.abs(dx) + Math.abs(dz);
                if (man <= 8) {
                    set(level, box, cx + dx, baseY - 1, cz + dz, (man == 8) ? deepPol : deepBrick);
                    set(level, box, cx + dx, baseY, cz + dz, (man <= 6) ? oakPlanks : deepPol);
                }
            }
        }

        // Cuerpo principal de la torre (3 niveles: y = baseY+1 .. baseY+16, planta octogonal radio 5)
        for (int dy = 1; dy <= 16; dy++) {
            int y = baseY + dy;
            boolean isFloorDivider = (dy == 6 || dy == 12);
            for (int dx = -5; dx <= 5; dx++) {
                for (int dz = -5; dz <= 5; dz++) {
                    int man = Math.abs(dx) + Math.abs(dz);
                    if (man > 7) continue;
                    boolean onWall = (Math.abs(dx) == 5 || Math.abs(dz) == 5 || man == 7);

                    if (onWall) {
                        // Puerta principal al Sur (dz == 5, dx in -1..1, dy in 1..3)
                        if (dz == 5 && Math.abs(dx) <= 1 && dy <= 3) {
                            set(level, box, cx + dx, y, cz + dz, Blocks.AIR.defaultBlockState());
                            continue;
                        }
                        // Vitrales altos en los 4 ejes cardinales
                        boolean isWindowX = (Math.abs(dx) == 5 && Math.abs(dz) <= 1);
                        boolean isWindowZ = (Math.abs(dz) == 5 && Math.abs(dx) <= 1);
                        if ((isWindowX || isWindowZ) && ((dy >= 2 && dy <= 4 && !(dz == 5)) || (dy >= 8 && dy <= 10) || (dy >= 13 && dy <= 15))) {
                            set(level, box, cx + dx, y, cz + dz, (dy % 2 == 0) ? purpleGlass : blueGlass);
                        } else if (isFloorDivider) {
                            set(level, box, cx + dx, y, cz + dz, stoneChis);
                        } else if (man == 7) {
                            set(level, box, cx + dx, y, cz + dz, deepTile);
                        } else {
                            set(level, box, cx + dx, y, cz + dz, deepBrick);
                        }
                    } else if (isFloorDivider) {
                        // Entre-pisos con hueco de escalera en esquina norte
                        if (!(dx == 0 && dz == -3)) {
                            set(level, box, cx + dx, y, cz + dz, oakPlanks);
                        }
                    } else {
                        set(level, box, cx + dx, y, cz + dz, Blocks.AIR.defaultBlockState());
                    }
                }
            }
        }

        // Decoración interior planta baja: biblioteca circular + atril del Hechicero + mesa de encantamientos
        int[][] shelfPos = {{-3, -3}, {-2, -4}, {2, -4}, {3, -3}, {-4, -1}, {-4, 1}, {4, -1}, {4, 1}};
        for (int[] sp : shelfPos) {
            set(level, box, cx + sp[0], baseY + 1, cz + sp[1], bookshelf);
            set(level, box, cx + sp[0], baseY + 2, cz + sp[1], bookshelf);
            set(level, box, cx + sp[0], baseY + 3, cz + sp[1], bookshelf);
        }
        set(level, box, cx, baseY + 1, cz - 1, Blocks.ENCHANTING_TABLE.defaultBlockState());
        set(level, box, cx, baseY + 1, cz + 1, Blocks.LECTERN.defaultBlockState());
        set(level, box, cx - 2, baseY + 1, cz, Blocks.BLUE_CARPET.defaultBlockState());
        set(level, box, cx + 2, baseY + 1, cz, Blocks.BLUE_CARPET.defaultBlockState());
        set(level, box, cx, baseY + 1, cz, Blocks.PURPLE_CARPET.defaultBlockState());
        set(level, box, cx, baseY + 5, cz, hangSoul);

        // Escalera interior hasta el mirador
        for (int dy = 1; dy <= 16; dy++) {
            set(level, box, cx, baseY + dy, cz - 4, Blocks.LADDER.defaultBlockState());
        }

        // Corona / Mirador superior (y = baseY+17) con almenas y aguja de amatista hasta y = baseY+24
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
                int man = Math.abs(dx) + Math.abs(dz);
                if (man <= 8) {
                    set(level, box, cx + dx, baseY + 17, cz + dz, deepPol);
                    if (man == 8 || Math.abs(dx) == 6 || Math.abs(dz) == 6) {
                        if ((dx + dz) % 2 == 0) {
                            set(level, box, cx + dx, baseY + 18, cz + dz, deepTile);
                        } else {
                            set(level, box, cx + dx, baseY + 18, cz + dz, Blocks.DEEPSLATE_BRICK_WALL.defaultBlockState());
                        }
                    }
                }
            }
        }
        // Aguja cónica + cristal arcano flotante en la cúspide
        for (int layer = 0; layer < 5; layer++) {
            int rad = 4 - layer;
            int y = baseY + 18 + layer;
            for (int dx = -rad; dx <= rad; dx++) {
                for (int dz = -rad; dz <= rad; dz++) {
                    if (Math.abs(dx) + Math.abs(dz) <= rad + 1 && (Math.abs(dx) == rad || Math.abs(dz) == rad)) {
                        set(level, box, cx + dx, y, cz + dz, (layer == 4) ? amethyst : deepTile);
                    }
                }
            }
        }
        set(level, box, cx, baseY + 23, cz, amethyst);
        set(level, box, cx, baseY + 24, cz, Blocks.SEA_LANTERN.defaultBlockState());
        set(level, box, cx, baseY + 25, cz, Blocks.END_ROD.defaultBlockState());

        // Faroles arcanos flanqueando la entrada
        set(level, box, cx - 2, baseY + 1, cz + 6, Blocks.DEEPSLATE_BRICK_WALL.defaultBlockState());
        set(level, box, cx - 2, baseY + 2, cz + 6, soulLantern);
        set(level, box, cx + 2, baseY + 1, cz + 6, Blocks.DEEPSLATE_BRICK_WALL.defaultBlockState());
        set(level, box, cx + 2, baseY + 2, cz + 6, soulLantern);
    }

    // =========================================================================
    // 2. CUARTEL / DOJO DE LOS SEGADORES ESPIRITUALES (Alice — Distrito Sombras)
    // =========================================================================
    public static void buildReaperSanctum(WorldGenLevel level, BoundingBox box, int cx, int baseY, int cz) {
        BlockState basalt = Blocks.POLISHED_BASALT.defaultBlockState();
        BlockState darkLog = Blocks.DARK_OAK_LOG.defaultBlockState();
        BlockState darkPlank = Blocks.DARK_OAK_PLANKS.defaultBlockState();
        BlockState deepTile = Blocks.DEEPSLATE_TILES.defaultBlockState();
        BlockState deepBrick = Blocks.DEEPSLATE_BRICKS.defaultBlockState();
        BlockState calcite = Blocks.CALCITE.defaultBlockState();
        BlockState soulLantern = Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
        BlockState standSoul = Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false);

        // Patio zen de grava y camino de basalto al frente (Sur: cz+3..cz+6)
        fill(level, box, cx - 6, baseY - 1, cz - 6, cx + 6, baseY - 1, cz + 6, Blocks.GRAVEL.defaultBlockState());
        fill(level, box, cx - 1, baseY - 1, cz + 2, cx + 1, baseY - 1, cz + 6, basalt);

        // Puerta estilo Torii oscuro en la entrada frontal (cz + 5)
        for (int dy = 0; dy <= 4; dy++) {
            set(level, box, cx - 2, baseY + dy, cz + 5, basalt);
            set(level, box, cx + 2, baseY + dy, cz + 5, basalt);
        }
        fill(level, box, cx - 3, baseY + 4, cz + 5, cx + 3, baseY + 4, cz + 5, darkLog);
        fill(level, box, cx - 4, baseY + 5, cz + 5, cx + 4, baseY + 5, cz + 5, deepTile);
        set(level, box, cx - 3, baseY + 3, cz + 5, soulLantern);
        set(level, box, cx + 3, baseY + 3, cz + 5, soulLantern);

        // Pabellón del Dojo (cx-5..cx+5, cz-5..cz+2)
        fill(level, box, cx - 5, baseY, cz - 5, cx + 5, baseY, cz + 2, darkPlank);
        for (int dy = 1; dy <= 5; dy++) {
            int y = baseY + dy;
            for (int dx = -5; dx <= 5; dx++) {
                for (int dz = -5; dz <= 2; dz++) {
                    boolean borderX = (dx == -5 || dx == 5);
                    boolean borderZ = (dz == -5 || dz == 2);
                    if (borderX || borderZ) {
                        if (dz == 2 && Math.abs(dx) <= 1 && dy <= 3) {
                            set(level, box, cx + dx, y, cz + dz, Blocks.AIR.defaultBlockState());
                            continue;
                        }
                        if (borderX && borderZ) {
                            set(level, box, cx + dx, y, cz + dz, darkLog);
                        } else if (dy == 1) {
                            set(level, box, cx + dx, y, cz + dz, deepBrick);
                        } else if (dy == 5) {
                            set(level, box, cx + dx, y, cz + dz, darkPlank);
                        } else if (dy == 3 && (Math.abs(dx) == 2 || dz == -2)) {
                            set(level, box, cx + dx, y, cz + dz, Blocks.PURPLE_STAINED_GLASS_PANE.defaultBlockState());
                        } else {
                            set(level, box, cx + dx, y, cz + dz, calcite);
                        }
                    } else {
                        set(level, box, cx + dx, y, cz + dz, Blocks.AIR.defaultBlockState());
                    }
                }
            }
        }

        // Techo oriental escalonado de tejas de pizarra profunda con aleros
        for (int step = 0; step <= 4; step++) {
            int y = baseY + 6 + step;
            int rx = 6 - step;
            int rzN = -6 + step;
            int rzS = 3 - step;
            if (rx < 1 || rzN > rzS) break;
            fill(level, box, cx - rx, y, cz + rzN, cx + rx, y, cz + rzS, deepTile);
            // Puntas de alero levantadas en las esquinas
            if (step == 0) {
                set(level, box, cx - rx, y + 1, cz + rzN, Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState());
                set(level, box, cx + rx, y + 1, cz + rzN, Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState());
                set(level, box, cx - rx, y + 1, cz + rzS, Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState());
                set(level, box, cx + rx, y + 1, cz + rzS, Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState());
            }
        }

        // Interior del Dojo: tatami púrpura/gris, altar de espadas espirituales y linternas de almas
        fill(level, box, cx - 3, baseY + 1, cz - 3, cx + 3, baseY + 1, cz, Blocks.LIGHT_GRAY_CARPET.defaultBlockState());
        fill(level, box, cx - 1, baseY + 1, cz - 2, cx + 1, baseY + 1, cz - 1, Blocks.PURPLE_CARPET.defaultBlockState());
        set(level, box, cx, baseY + 1, cz - 4, Blocks.SMITHING_TABLE.defaultBlockState());
        set(level, box, cx - 2, baseY + 1, cz - 4, Blocks.GRINDSTONE.defaultBlockState());
        set(level, box, cx + 2, baseY + 1, cz - 4, Blocks.ANVIL.defaultBlockState());
        set(level, box, cx - 4, baseY + 1, cz - 4, standSoul);
        set(level, box, cx + 4, baseY + 1, cz - 4, standSoul);
        set(level, box, cx, baseY + 5, cz - 2, soulLantern);
    }

    // =========================================================================
    // 3. BOTICARIO PRISMÁTICO DEL ALQUIMISTA (Distrito Artesanal, parcela +2,-1)
    // =========================================================================
    public static void buildAlchemistApothecary(WorldGenLevel level, BoundingBox box, int cx, int baseY, int cz) {
        BlockState darkLog = Blocks.DARK_OAK_LOG.defaultBlockState();
        BlockState stoneBrick = Blocks.STONE_BRICKS.defaultBlockState();
        BlockState sprucePlank = Blocks.SPRUCE_PLANKS.defaultBlockState();
        BlockState calcite = Blocks.CALCITE.defaultBlockState();
        BlockState oxCopper = Blocks.OXIDIZED_CUT_COPPER.defaultBlockState();
        BlockState wCopper = Blocks.WEATHERED_CUT_COPPER.defaultBlockState();
        BlockState cyanGlass = Blocks.CYAN_STAINED_GLASS_PANE.defaultBlockState();
        BlockState lantern = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false);
        BlockState hangLantern = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);

        // Base y suelo acogedor (cx-5..cx+4, cz-4..cz+4) + pequeño jardín de hierbas al Este (cx+5..cx+6)
        fill(level, box, cx - 5, baseY - 1, cz - 4, cx + 4, baseY - 1, cz + 4, stoneBrick);
        fill(level, box, cx - 4, baseY, cz - 3, cx + 3, baseY, cz + 3, sprucePlank);

        // Paredes entramadas de madera + piedra + calcita
        for (int dy = 1; dy <= 5; dy++) {
            int y = baseY + dy;
            for (int dx = -5; dx <= 4; dx++) {
                for (int dz = -4; dz <= 4; dz++) {
                    boolean bx = (dx == -5 || dx == 4);
                    boolean bz = (dz == -4 || dz == 4);
                    if (bx || bz) {
                        if (dz == 4 && (dx == -1 || dx == 0) && dy <= 3) {
                            set(level, box, cx + dx, y, cz + dz, Blocks.AIR.defaultBlockState());
                            continue;
                        }
                        if (bx && bz) {
                            set(level, box, cx + dx, y, cz + dz, darkLog);
                        } else if (dy == 1) {
                            set(level, box, cx + dx, y, cz + dz, stoneBrick);
                        } else if (dy == 5) {
                            set(level, box, cx + dx, y, cz + dz, darkLog);
                        } else if (dy == 3 && ((bz && (dx == -3 || dx == 2)) || (bx && Math.abs(dz) <= 1))) {
                            set(level, box, cx + dx, y, cz + dz, cyanGlass);
                        } else {
                            set(level, box, cx + dx, y, cz + dz, calcite);
                        }
                    } else {
                        set(level, box, cx + dx, y, cz + dz, Blocks.AIR.defaultBlockState());
                    }
                }
            }
        }

        // Techo a dos aguas de cobre oxidado y erosionado (súper reconocible desde lejos)
        for (int step = 0; step <= 5; step++) {
            int y = baseY + 6 + step;
            int minZ = -5 + step;
            int maxZ = 5 - step;
            if (minZ > maxZ) break;
            for (int dx = -6; dx <= 5; dx++) {
                BlockState roof = ((dx + step) % 3 == 0) ? wCopper : oxCopper;
                set(level, box, cx + dx, y, cz + minZ, roof);
                set(level, box, cx + dx, y, cz + maxZ, roof);
                if (dx == -5 || dx == 4) {
                    for (int gz = minZ + 1; gz < maxZ; gz++) {
                        set(level, box, cx + dx, y, cz + gz, calcite);
                    }
                }
            }
        }

        // Interior del Boticario: mostrador con 3 Soportes para Pociones, calderos, barriles y estanterías
        for (int dx = -3; dx <= 2; dx++) {
            set(level, box, cx + dx, baseY + 1, cz - 1, Blocks.SPRUCE_SLAB.defaultBlockState());
        }
        set(level, box, cx - 2, baseY + 2, cz - 1, Blocks.BREWING_STAND.defaultBlockState());
        set(level, box, cx, baseY + 2, cz - 1, Blocks.BREWING_STAND.defaultBlockState());
        set(level, box, cx + 2, baseY + 2, cz - 1, Blocks.BREWING_STAND.defaultBlockState());
        set(level, box, cx - 3, baseY + 1, cz - 3, Blocks.WATER_CAULDRON.defaultBlockState());
        set(level, box, cx + 2, baseY + 1, cz - 3, Blocks.WATER_CAULDRON.defaultBlockState());
        set(level, box, cx - 1, baseY + 1, cz - 3, Blocks.BOOKSHELF.defaultBlockState());
        set(level, box, cx, baseY + 1, cz - 3, Blocks.BOOKSHELF.defaultBlockState());
        set(level, box, cx - 1, baseY + 2, cz - 3, Blocks.BOOKSHELF.defaultBlockState());
        set(level, box, cx, baseY + 2, cz - 3, Blocks.BOOKSHELF.defaultBlockState());
        set(level, box, cx - 4, baseY + 1, cz + 1, Blocks.BARREL.defaultBlockState());
        set(level, box, cx + 3, baseY + 1, cz + 1, Blocks.BARREL.defaultBlockState());
        set(level, box, cx - 1, baseY + 5, cz, hangLantern);

        // Pequeño huerto lateral de hierbas alquímicas al Este
        for (int dz = -2; dz <= 2; dz++) {
            set(level, box, cx + 5, baseY - 1, cz + dz, Blocks.MOSS_BLOCK.defaultBlockState());
            set(level, box, cx + 5, baseY, cz + dz, (dz % 2 == 0) ? Blocks.ALLIUM.defaultBlockState() : Blocks.LILY_OF_THE_VALLEY.defaultBlockState());
        }
        // Faroles en la entrada
        set(level, box, cx - 2, baseY + 1, cz + 5, Blocks.OAK_FENCE.defaultBlockState());
        set(level, box, cx - 2, baseY + 2, cz + 5, lantern);
        set(level, box, cx + 1, baseY + 1, cz + 5, Blocks.OAK_FENCE.defaultBlockState());
        set(level, box, cx + 1, baseY + 2, cz + 5, lantern);
    }

    // =========================================================================
    // 4. VIDA URBANA EN LA PLAZA / BOSQUE CENTRAL: Puestos de mercado, bancos y fuente
    // =========================================================================
    public static void buildCentralMarketAndDecor(WorldGenLevel level, BoundingBox box, int centerX, int baseY, int centerZ) {
        // 4 puestos de mercado con toldos de colores junto a las avenidas cardinales
        placeMarketStall(level, box, centerX - 6, baseY, centerZ + 11, Blocks.RED_WOOL.defaultBlockState(), Blocks.WHITE_WOOL.defaultBlockState());
        placeMarketStall(level, box, centerX + 6, baseY, centerZ + 11, Blocks.BLUE_WOOL.defaultBlockState(), Blocks.WHITE_WOOL.defaultBlockState());
        placeMarketStall(level, box, centerX - 6, baseY, centerZ - 11, Blocks.GREEN_WOOL.defaultBlockState(), Blocks.WHITE_WOOL.defaultBlockState());
        placeMarketStall(level, box, centerX + 6, baseY, centerZ - 11, Blocks.YELLOW_WOOL.defaultBlockState(), Blocks.WHITE_WOOL.defaultBlockState());

        // Bancos de madera mirando al estanque central
        placeBench(level, box, centerX - 6, baseY, centerZ - 6, Direction.SOUTH);
        placeBench(level, box, centerX + 6, baseY, centerZ - 6, Direction.SOUTH);
        placeBench(level, box, centerX - 6, baseY, centerZ + 6, Direction.NORTH);
        placeBench(level, box, centerX + 6, baseY, centerZ + 6, Direction.NORTH);

        // Fuente central "Estrella Vega" mejorada (pedestal + chorro luminoso + nenúfares)
        set(level, box, centerX, baseY, centerZ, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
        set(level, box, centerX, baseY + 1, centerZ, Blocks.STONE_BRICK_WALL.defaultBlockState());
        set(level, box, centerX, baseY + 2, centerZ, Blocks.SEA_LANTERN.defaultBlockState());
        set(level, box, centerX, baseY + 3, centerZ, Blocks.WATER.defaultBlockState());
        int[][] lilies = {{-4, -2}, {4, -3}, {-3, 4}, {5, 2}, {2, -5}, {-5, 1}};
        for (int[] l : lilies) {
            set(level, box, centerX + l[0], baseY, centerZ + l[1], Blocks.LILY_PAD.defaultBlockState());
        }
    }

    private static void placeMarketStall(WorldGenLevel level, BoundingBox box, int cx, int baseY, int cz,
                                         BlockState woolA, BlockState woolB) {
        // Suelo empedrado limpio debajo del puesto
        fill(level, box, cx - 2, baseY - 1, cz - 1, cx + 2, baseY - 1, cz + 1, Blocks.STONE_BRICKS.defaultBlockState());
        // Postes de madera en las 4 esquinas
        for (int dy = 0; dy <= 2; dy++) {
            set(level, box, cx - 2, baseY + dy, cz - 1, Blocks.OAK_FENCE.defaultBlockState());
            set(level, box, cx + 2, baseY + dy, cz - 1, Blocks.OAK_FENCE.defaultBlockState());
            set(level, box, cx - 2, baseY + dy, cz + 1, Blocks.OAK_FENCE.defaultBlockState());
            set(level, box, cx + 2, baseY + dy, cz + 1, Blocks.OAK_FENCE.defaultBlockState());
        }
        // Mostrador y barriles
        set(level, box, cx - 1, baseY, cz, Blocks.BARREL.defaultBlockState());
        set(level, box, cx, baseY, cz, Blocks.SPRUCE_PLANKS.defaultBlockState());
        set(level, box, cx + 1, baseY, cz, Blocks.BARREL.defaultBlockState());
        set(level, box, cx, baseY + 1, cz, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
        // Toldo a rayas de 2 colores
        for (int dx = -2; dx <= 2; dx++) {
            BlockState w = (Math.abs(dx) % 2 == 0) ? woolA : woolB;
            set(level, box, cx + dx, baseY + 3, cz - 1, w);
            set(level, box, cx + dx, baseY + 3, cz, w);
            set(level, box, cx + dx, baseY + 3, cz + 1, w);
        }
    }

    private static void placeBench(WorldGenLevel level, BoundingBox box, int cx, int baseY, int cz, Direction facing) {
        BlockState stair = Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, facing);
        set(level, box, cx - 1, baseY, cz, stair);
        set(level, box, cx, baseY, cz, stair);
        set(level, box, cx + 1, baseY, cz, stair);
    }
}
