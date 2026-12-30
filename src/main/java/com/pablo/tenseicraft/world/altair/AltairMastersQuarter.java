package com.pablo.tenseicraft.world.altair;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Barrio de los Maestros de Altair (al sur de la plaza, donde la capital Polaris tiene su castillo).
 * Huella: |dx| <= 24, dz 26..76 respecto al centro; la Avenida Sur (|dx| <= 4) lo parte en dos.
 * <ul>
 *     <li>Oeste-norte: Taller de costura de Tomper (dx -22..-8, dz 30..44), puerta al este.</li>
 *     <li>Oeste-sur: Patio de los Vientos de Kaelen (dx -24..-6, dz 52..76).</li>
 *     <li>Este: Jardín del Estanque de Croaky (dx 6..24, dz 28..76).</li>
 * </ul>
 * Igual que el resto del constructor, todo se decide columna a columna: sin costuras entre chunks.
 */
public final class AltairMastersQuarter {

    // Puestos de los maestros (desplazamientos desde el centro de Altair)
    public static final int TOMPER_DX = -6, TOMPER_DZ = 37;
    public static final int KAELEN_DX = -15, KAELEN_DZ = 64;
    public static final int CROAKY_DX = 14, CROAKY_DZ = 34;

    // Estanque elíptico del jardín
    private static final int POND_CX = 16, POND_CZ = 55, POND_RX = 6, POND_RZ = 12;

    private AltairMastersQuarter() {}

    static void buildColumn(ServerLevel level, BlockPos.MutableBlockPos m, int x, int z, int dx, int dz, int baseY, CityVariant v) {
        for (int y = baseY; y <= baseY + 14; y++) AltairCityBuilder.set(level, m, x, y, z, Blocks.AIR.defaultBlockState());

        if (dx <= -8 && dx >= -22 && dz >= 30 && dz <= 44) {
            buildTailorShop(level, m, x, z, dx, dz, baseY, v);
        } else if (dx <= -6 && dz >= 52) {
            buildWindYard(level, m, x, z, dx, dz, baseY, v);
        } else if (dx >= 6 && dz >= 28) {
            buildPondGarden(level, m, x, z, dx, dz, baseY, v);
        } else {
            // Senderos entre los talleres
            BlockState floor = ((x + z) % 4 == 0) ? v.wallAccent() : v.roadPrimary();
            if (Math.abs(dx) == 5 || dz == 26) floor = v.wallTrim();
            AltairCityBuilder.set(level, m, x, baseY - 1, z, floor);
            if (Math.abs(dx) == 5 && Math.floorMod(dz, 10) == 0) lampPost(level, m, x, z, baseY, v);
            // Toldo rosa y blanco frente a la puerta del taller de Tomper
            if (dx == -7 && dz >= 36 && dz <= 38) {
                AltairCityBuilder.set(level, m, x, baseY + 3, z,
                        (dz & 1) == 0 ? Blocks.PINK_WOOL.defaultBlockState() : Blocks.WHITE_WOOL.defaultBlockState());
            }
        }
    }

    // ------------------------------------------------------------------ Taller de Tomper

    private static void buildTailorShop(ServerLevel level, BlockPos.MutableBlockPos m, int x, int z, int dx, int dz, int baseY, CityVariant v) {
        int lx = dx + 22; // 0..14 (oeste -> este)
        int lz = dz - 30; // 0..14 (norte -> sur)
        boolean wall = lx == 0 || lx == 14 || lz == 0 || lz == 14;
        boolean corner = (lx == 0 || lx == 14) && (lz == 0 || lz == 14);
        boolean door = lx == 14 && lz >= 6 && lz <= 8;
        int wallH = 5;

        AltairCityBuilder.set(level, m, x, baseY - 1, z,
                ((lx + lz) & 1) == 0 ? Blocks.BIRCH_PLANKS.defaultBlockState() : Blocks.OAK_PLANKS.defaultBlockState());

        if (wall) {
            for (int y = baseY; y <= baseY + wallH; y++) {
                if (door && y <= baseY + 2) continue;
                BlockState b;
                if (corner) b = Blocks.STRIPPED_BIRCH_LOG.defaultBlockState();
                else if (y == baseY) b = v.wallPrimary();
                else if (y == baseY + 3) b = Blocks.WHITE_WOOL.defaultBlockState(); // ribete de tela
                else if (y == baseY + 1 || y == baseY + 2) {
                    boolean window = !door && (lx % 4 == 2 || lz % 4 == 2);
                    b = window ? Blocks.PINK_STAINED_GLASS_PANE.defaultBlockState() : Blocks.BIRCH_PLANKS.defaultBlockState();
                } else b = Blocks.PINK_TERRACOTTA.defaultBlockState();
                AltairCityBuilder.set(level, m, x, y, z, b);
            }
        } else {
            // Techo interior de tablones
            AltairCityBuilder.set(level, m, x, baseY + wallH, z, Blocks.BIRCH_PLANKS.defaultBlockState());
            // Interior: telares, mesas de corte, ovillos y estanterías de tela
            if (lz == 2 && lx >= 2 && lx <= 12 && lx % 3 == 2) {
                AltairCityBuilder.set(level, m, x, baseY, z, Blocks.LOOM.defaultBlockState());
            } else if (lz == 12 && lx >= 2 && lx <= 12) {
                BlockState shelf = switch (lx % 4) {
                    case 0 -> Blocks.PINK_WOOL.defaultBlockState();
                    case 1 -> Blocks.WHITE_WOOL.defaultBlockState();
                    case 2 -> Blocks.LIGHT_BLUE_WOOL.defaultBlockState();
                    default -> Blocks.YELLOW_WOOL.defaultBlockState();
                };
                AltairCityBuilder.set(level, m, x, baseY, z, Blocks.BARREL.defaultBlockState());
                AltairCityBuilder.set(level, m, x, baseY + 1, z, shelf);
            } else if (lx == 7 && lz >= 5 && lz <= 9) {
                AltairCityBuilder.set(level, m, x, baseY, z, Blocks.CRAFTING_TABLE.defaultBlockState());
            } else if (lx >= 3 && lx <= 11 && lz >= 4 && lz <= 10) {
                AltairCityBuilder.set(level, m, x, baseY, z, Blocks.PINK_CARPET.defaultBlockState());
            }
            if ((lx == 4 || lx == 10) && lz == 7) {
                AltairCityBuilder.set(level, m, x, baseY + wallH - 1, z,
                        Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
            }
        }

        // Tejado a dos aguas (eje este-oeste) en lana rosa con cumbrera blanca
        int distFromEdge = Math.min(lz, 14 - lz);
        int roofY = baseY + wallH + 1 + Math.min(4, distFromEdge / 2);
        AltairCityBuilder.set(level, m, x, roofY, z,
                distFromEdge >= 7 ? Blocks.WHITE_WOOL.defaultBlockState() : Blocks.PINK_TERRACOTTA.defaultBlockState());
        if (lx == 0 || lx == 14) {
            for (int y = baseY + wallH + 1; y < roofY; y++) {
                AltairCityBuilder.set(level, m, x, y, z, v.plaster());
            }
        }
    }

    // ------------------------------------------------------------------ Patio de Kaelen

    private static void buildWindYard(ServerLevel level, BlockPos.MutableBlockPos m, int x, int z, int dx, int dz, int baseY, CityVariant v) {
        int lx = dx + 24; // 0..18
        int lz = dz - 52; // 0..24
        boolean fence = lx == 0 || lz == 0 || lz == 24 || lx == 18;
        boolean gate = lx == 18 && lz >= 10 && lz <= 14;

        // Suelo de arena compactada con anillos de entrenamiento
        int rx = dx - KAELEN_DX;
        int rz = dz - KAELEN_DZ;
        int r2 = rx * rx + rz * rz;
        BlockState floor = (r2 >= 49 && r2 <= 64) ? v.wallTrim()
                : ((x + z) % 3 == 0 ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.PACKED_MUD.defaultBlockState());
        AltairCityBuilder.set(level, m, x, baseY - 1, z, floor);

        if (fence) {
            if (!gate) AltairCityBuilder.set(level, m, x, baseY, z, v.fence());
            if (!gate && (lx + lz) % 8 == 0) {
                AltairCityBuilder.set(level, m, x, baseY + 1, z, v.fence());
                AltairCityBuilder.set(level, m, x, baseY + 2, z, Blocks.WHITE_BANNER.defaultBlockState());
            }
            return;
        }

        // Pabellón central 7x7 (el puesto de Kaelen)
        if (Math.abs(rx) <= 3 && Math.abs(rz) <= 3) {
            AltairCityBuilder.set(level, m, x, baseY - 1, z, Blocks.SMOOTH_STONE.defaultBlockState());
            if (Math.abs(rx) == 3 && Math.abs(rz) == 3) {
                for (int y = baseY; y <= baseY + 3; y++) AltairCityBuilder.set(level, m, x, y, z, v.houseLog());
            }
            AltairCityBuilder.set(level, m, x, baseY + 4, z, Math.abs(rx) <= 1 && Math.abs(rz) <= 1
                    ? Blocks.WHITE_WOOL.defaultBlockState() : v.roofBlock());
            if (rx == 0 && rz == 0) {
                AltairCityBuilder.set(level, m, x, baseY + 3, z, Blocks.CHAIN.defaultBlockState());
                AltairCityBuilder.set(level, m, x, baseY + 2, z,
                        Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
            }
            return;
        }

        // Muñecos de práctica y postes con veletas (lana blanca) alrededor del pabellón
        if ((lx == 3 || lx == 15) && (lz == 4 || lz == 12 || lz == 20)) {
            AltairCityBuilder.set(level, m, x, baseY, z, v.fence());
            AltairCityBuilder.set(level, m, x, baseY + 1, z, Blocks.HAY_BLOCK.defaultBlockState());
            AltairCityBuilder.set(level, m, x, baseY + 2, z, Blocks.TARGET.defaultBlockState());
        } else if ((lx == 9) && (lz == 3 || lz == 21)) {
            for (int y = baseY; y <= baseY + 4; y++) AltairCityBuilder.set(level, m, x, y, z, v.fence());
            AltairCityBuilder.set(level, m, x, baseY + 5, z, Blocks.WHITE_WOOL.defaultBlockState());
        }
    }

    // ------------------------------------------------------------------ Jardín de Croaky

    private static void buildPondGarden(ServerLevel level, BlockPos.MutableBlockPos m, int x, int z, int dx, int dz, int baseY, CityVariant v) {
        boolean border = dx == 24 || dz == 28 || dz == 76;
        boolean opening = dx == 6 && ((dz >= 32 && dz <= 36) || (dz >= 53 && dz <= 57));
        boolean westEdge = dx == 6;

        double ex = (dx - POND_CX) / (double) POND_RX;
        double ez = (dz - POND_CZ) / (double) POND_RZ;
        double e = ex * ex + ez * ez;

        if (e <= 1.0D) {
            // Agua sobre lecho de barro
            AltairCityBuilder.set(level, m, x, baseY - 2, z, Blocks.MUD.defaultBlockState());
            AltairCityBuilder.set(level, m, x, baseY - 3, z, Blocks.MUD.defaultBlockState());
            AltairCityBuilder.set(level, m, x, baseY - 1, z, Blocks.WATER.defaultBlockState());
            long h = (x * 341873128712L) ^ (z * 132897987541L);
            if (e < 0.8D && Math.floorMod(h, 7) == 0) {
                AltairCityBuilder.set(level, m, x, baseY, z, Blocks.LILY_PAD.defaultBlockState());
            }
            return;
        }

        boolean shore = e <= 1.45D;
        AltairCityBuilder.set(level, m, x, baseY - 1, z, shore
                ? (((x + z) & 1) == 0 ? Blocks.MUD.defaultBlockState() : Blocks.MOSS_BLOCK.defaultBlockState())
                : Blocks.GRASS_BLOCK.defaultBlockState());

        if ((border || westEdge) && !opening) {
            AltairCityBuilder.set(level, m, x, baseY, z, Blocks.MANGROVE_FENCE.defaultBlockState());
            if ((dx + dz) % 6 == 0) {
                AltairCityBuilder.set(level, m, x, baseY + 1, z, Blocks.MANGROVE_FENCE.defaultBlockState());
                AltairCityBuilder.set(level, m, x, baseY + 2, z, Blocks.VERDANT_FROGLIGHT.defaultBlockState());
            }
            return;
        }

        long h = (x * 73428767L) ^ (z * 912931L);
        int r = (int) Math.floorMod(h, 13);
        if (shore) {
            if (r == 0) AltairCityBuilder.set(level, m, x, baseY, z, Blocks.MOSS_CARPET.defaultBlockState());
            return;
        }
        // Postes de luz rana alrededor del estanque y vegetación de pantano
        if ((dx == 9 || dx == 22) && (dz == 40 || dz == 55 || dz == 70)) {
            AltairCityBuilder.set(level, m, x, baseY, z, Blocks.MANGROVE_LOG.defaultBlockState());
            AltairCityBuilder.set(level, m, x, baseY + 1, z, Blocks.MANGROVE_LOG.defaultBlockState());
            AltairCityBuilder.set(level, m, x, baseY + 2, z, Blocks.PEARLESCENT_FROGLIGHT.defaultBlockState());
        } else if (r == 1 || r == 2) {
            AltairCityBuilder.set(level, m, x, baseY, z, Blocks.FERN.defaultBlockState());
        } else if (r == 3) {
            AltairCityBuilder.set(level, m, x, baseY, z, Blocks.SHORT_GRASS.defaultBlockState());
        } else if (r == 4 && dz > 30) {
            AltairCityBuilder.set(level, m, x, baseY, z, Blocks.BLUE_ORCHID.defaultBlockState());
        }
    }

    private static void lampPost(ServerLevel level, BlockPos.MutableBlockPos m, int x, int z, int baseY, CityVariant v) {
        AltairCityBuilder.set(level, m, x, baseY, z, v.wallPrimary());
        AltairCityBuilder.set(level, m, x, baseY + 1, z, v.fence());
        AltairCityBuilder.set(level, m, x, baseY + 2, z, v.fence());
        AltairCityBuilder.set(level, m, x, baseY + 3, z, Blocks.LANTERN.defaultBlockState());
    }

    /** Puesto absoluto de un maestro a partir del centro de Altair. */
    static BlockPos post(BlockPos center, int dx, int dz) {
        return new BlockPos(center.getX() + dx, center.getY(), center.getZ() + dz);
    }
}
