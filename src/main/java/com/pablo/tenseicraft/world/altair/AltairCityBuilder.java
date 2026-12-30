package com.pablo.tenseicraft.world.altair;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Constructor arquitectónico determinista y estrictamente local a cada chunk para la Ciudad de Altair.
 * Todas las piezas (muralla con cuatro puertas, plaza central, castillo del rey o Barrio de los Maestros, mercado,
 * cuartel y el suelo de los barrios) se evalúan columna a columna desde {@code (dx, dz)}, sin costuras entre chunks.
 * Las casas de los barrios son plantillas enteras (aldeas vanilla y CTOV si está instalado): ver {@link CityHousing}.
 */
public final class AltairCityBuilder {

    private AltairCityBuilder() {}

    /**
     * Disposición de cada asentamiento: Polaris es la capital (castillo); Altair tiene el Barrio de los Maestros;
     * REMOTE es una aldea remota sin muralla (dos calles en cruz, un pozo y casas en parcelas).
     */
    public enum Layout {
        ALTAIR(false),
        POLARIS(true),
        REMOTE(false);

        final boolean capital;

        Layout(boolean capital) {
            this.capital = capital;
        }
    }

    /** Qué hay en cada columna de la ciudad. */
    public enum District { NONE, PERIMETER, STREET, PLAZA, CORE, MARKET, BARRACKS, RESIDENTIAL }

    public static District classify(Layout layout, int dx, int dz, int wallR) {
        int adx = Math.abs(dx);
        int adz = Math.abs(dz);
        if (layout == Layout.REMOTE) {
            // Aldea remota: wallR es el medio lado del pueblo; fuera queda la naturaleza
            if (adx > wallR || adz > wallR) return District.NONE;
            if (adx <= 4 && adz <= 3) return District.PLAZA;
            if (adx <= 4 || adz <= 3) return District.STREET;
            return District.RESIDENTIAL;
        }
        if (adx > wallR + 4 || adz > wallR + 4) return District.NONE;
        if (adx >= wallR - 2 || adz >= wallR - 2) return District.PERIMETER;
        if (isStreet(dx, dz, wallR, layout.capital)) return District.STREET;
        if (adx <= 18 && adz <= 18) return District.PLAZA;
        if (adx <= 24 && dz >= 26 && dz <= 76) return District.CORE;
        if (dx >= -76 && dx <= -24 && adz <= 26) return District.MARKET;
        if (dx >= 24 && dx <= 76 && adz <= 26) return District.BARRACKS;
        return District.RESIDENTIAL;
    }

    public static void buildChunk(ServerLevel level, ChunkPos chunkPos, CityZones.CityZone zone) {
        buildChunk(level, chunkPos, zone, Layout.ALTAIR);
    }

    public static void buildChunk(ServerLevel level, ChunkPos chunkPos, CityZones.CityZone zone, Layout layout) {
        int minX = chunkPos.getMinBlockX();
        int minZ = chunkPos.getMinBlockZ();
        int cx = zone.centerX();
        int cz = zone.centerZ();
        int baseY = zone.baseY();
        int wallR = zone.wallRadius();
        CityVariant v = zone.variant();

        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();

        for (int x = minX; x < minX + 16; x++) {
            int dx = x - cx;
            for (int z = minZ; z < minZ + 16; z++) {
                int dz = z - cz;
                District district = classify(layout, dx, dz, wallR);
                // Cielo libre dentro de la muralla: sin árboles ni colinas cortadas por encima
                if (district != District.NONE) clearSky(level, m, x, z, baseY);
                switch (district) {
                    case PERIMETER -> buildPerimeterColumn(level, m, x, z, dx, dz, baseY, wallR, v);
                    case STREET -> buildStreetColumn(level, m, x, z, dx, dz, baseY, v);
                    case PLAZA -> buildPlazaColumn(level, m, x, z, dx, dz, baseY, v);
                    // Polaris: Castillo del Rey al sur de la plaza. Altair: Barrio de los Maestros.
                    case CORE -> {
                        if (layout.capital) buildCastleColumn(level, m, x, z, dx, dz, baseY, v);
                        else AltairMastersQuarter.buildColumn(level, m, x, z, dx, dz, baseY, v);
                    }
                    case MARKET -> buildMarketColumn(level, m, x, z, dx, dz, baseY, v);
                    case BARRACKS -> buildBarracksColumn(level, m, x, z, dx, dz, baseY, v);
                    // Barrios: solo el suelo; las casas (plantillas vanilla/CTOV) las coloca CityHousing enteras
                    case RESIDENTIAL -> CityHousing.buildGroundColumn(level, m, x, z, dx, dz, zone, layout, v);
                    default -> { }
                }
            }
        }
    }

    // ------------------------------------------------------------------ 1. Muralla y Puerta Norte

    private static void buildPerimeterColumn(
            ServerLevel level, BlockPos.MutableBlockPos m,
            int x, int z, int dx, int dz, int baseY, int wallR, CityVariant v
    ) {
        int adx = Math.abs(dx);
        int adz = Math.abs(dz);

        // Cuatro puertas (norte, sur, este y oeste), cada una al final de su avenida
        boolean nsGate = adz >= wallR - 3 && adx <= 11;
        boolean ewGate = adx >= wallR - 3 && adz <= 11;
        if (nsGate || ewGate) {
            buildGateColumn(level, m, x, z, nsGate ? adx : adz, nsGate ? adz : adx, baseY, wallR, v);
            return;
        }

        // Torres de esquina
        boolean isCornerTower = adx >= wallR - 3 && adz >= wallR - 3;
        if (isCornerTower) {
            boolean edge = adx == wallR - 3 || adx == wallR + 3 || adz == wallR - 3 || adz == wallR + 3;
            for (int y = baseY - 1; y <= baseY + 13; y++) {
                if (edge || y == baseY - 1 || y == baseY + 13) {
                    set(level, m, x, y, z, (y % 4 == 0) ? v.wallTrim() : v.wallPrimary());
                } else {
                    set(level, m, x, y, z, Blocks.AIR.defaultBlockState());
                }
            }
            if (edge && ((x + z) & 1) == 0) set(level, m, x, baseY + 14, z, v.wallPrimary());
            return;
        }

        // Cortina de muralla estándar (3 bloques de grosor)
        boolean onWallBand = (adx >= wallR - 1 && adx <= wallR + 1 && adz <= wallR + 1)
                || (adz >= wallR - 1 && adz <= wallR + 1 && adx <= wallR + 1);
        if (!onWallBand) return;

        boolean outerFace = adx == wallR + 1 || adz == wallR + 1;
        boolean innerFace = adx == wallR - 1 || adz == wallR - 1;

        for (int y = baseY - 1; y <= baseY + 7; y++) {
            BlockState block = ((x + y + z) % 7 == 0) ? v.wallAccent() : v.wallPrimary();
            set(level, m, x, y, z, block);
        }
        // Almenas y farolas en el adarve
        if (outerFace && ((x + z) & 1) == 0) {
            set(level, m, x, baseY + 8, z, v.wallPrimary());
        } else if (innerFace) {
            set(level, m, x, baseY + 8, z, v.parapetWall());
            if ((x + z) % 16 == 0) {
                set(level, m, x, baseY + 9, z, Blocks.LANTERN.defaultBlockState());
            }
        }
    }

    /** Una columna de puerta: {@code along} = distancia al eje de la avenida, {@code depth} = distancia al centro. */
    private static void buildGateColumn(
            ServerLevel level, BlockPos.MutableBlockPos m,
            int x, int z, int along, int depth, int baseY, int wallR, CityVariant v
    ) {
        if (along <= 4) {
            // Paso de la puerta (arco abierto de 7 de alto)
            set(level, m, x, baseY - 1, z, v.roadPrimary());
            for (int y = baseY; y <= baseY + 6; y++) set(level, m, x, y, z, Blocks.AIR.defaultBlockState());
            if (along == 4) {
                for (int y = baseY; y <= baseY + 6; y++) set(level, m, x, y, z, v.wallTrim());
            }
            for (int y = baseY + 7; y <= baseY + 10; y++) set(level, m, x, y, z, v.wallPrimary());
            if (Math.abs(depth - wallR) == 2 && ((x + z) & 1) == 0) {
                set(level, m, x, baseY + 11, z, v.wallTrim());
            }
            if (along <= 1 && depth == wallR + 2) {
                set(level, m, x, baseY + 8, z, v.bannerPrimary());
                set(level, m, x, baseY + 9, z, v.bannerSecondary());
            }
            return;
        }
        // Torres gemelas de la puerta (along 5..11)
        boolean towerEdge = along == 5 || along == 11 || depth == wallR - 3 || depth == wallR + 3;
        for (int y = baseY - 1; y <= baseY + 14; y++) {
            if (towerEdge || y == baseY - 1 || y == baseY + 14) {
                set(level, m, x, y, z, (y % 4 == 0) ? v.wallTrim() : v.wallPrimary());
            } else {
                set(level, m, x, y, z, Blocks.AIR.defaultBlockState());
            }
        }
        if (towerEdge && ((x + z) & 1) == 0) set(level, m, x, baseY + 15, z, v.wallPrimary());
        if (along == 8 && depth == wallR) set(level, m, x, baseY + 15, z, Blocks.LANTERN.defaultBlockState());
    }

    // ------------------------------------------------------------------ 2. Calles y Avenidas

    private static boolean isStreet(int dx, int dz, int wallR, boolean capital) {
        int adx = Math.abs(dx);
        int adz = Math.abs(dz);
        // Avenida Norte (Puerta Norte -> Plaza)
        if (adx <= 4 && dz < -18 && dz > -(wallR - 2)) return true;
        // Avenida Sur: en Polaris rodea el castillo (plaza -> entrada y fondo -> Puerta Sur);
        // en Altair cruza el Barrio de los Maestros hasta la Puerta Sur
        if (adx <= 4 && dz > 18 && dz < 26) return true;
        if (adx <= 4 && dz > (capital ? 76 : 18) && dz < wallR - 2) return true;
        // Avenida Este-Oeste (Puerta Oeste <-> Mercado <-> Plaza <-> Cuartel <-> Puerta Este)
        if (adz <= 3 && adx > 18 && adx < wallR - 2) return true;
        // Anillo interior de circunvalación
        if ((adx >= 80 && adx <= 84 && adz <= 84) || (adz >= 80 && adz <= 84 && adx <= 84)) return true;
        return false;
    }

    private static void buildStreetColumn(
            ServerLevel level, BlockPos.MutableBlockPos m,
            int x, int z, int dx, int dz, int baseY, CityVariant v
    ) {
        int adx = Math.abs(dx);
        int adz = Math.abs(dz);
        boolean curb = adx == 4 || adz == 3 || adx == 80 || adx == 84 || adz == 80 || adz == 84;
        BlockState floor = curb ? v.wallTrim()
                : (((x + z) % 5 == 0) ? v.wallAccent() : v.roadPrimary());
        set(level, m, x, baseY - 1, z, floor);
        for (int y = baseY; y <= baseY + 5; y++) set(level, m, x, y, z, Blocks.AIR.defaultBlockState());

        // Farolas regulares en los bordes de las avenidas
        if (curb && ((Math.floorMod(x, 16) == 0 && Math.floorMod(z, 16) == 4)
                || (Math.floorMod(z, 16) == 0 && Math.floorMod(x, 16) == 4))) {
            set(level, m, x, baseY, z, v.wallPrimary());
            set(level, m, x, baseY + 1, z, v.fence());
            set(level, m, x, baseY + 2, z, v.fence());
            set(level, m, x, baseY + 3, z, Blocks.LANTERN.defaultBlockState());
        }
    }

    // ------------------------------------------------------------------ 3. Plaza Central

    private static void buildPlazaColumn(
            ServerLevel level, BlockPos.MutableBlockPos m,
            int x, int z, int dx, int dz, int baseY, CityVariant v
    ) {
        int adx = Math.abs(dx);
        int adz = Math.abs(dz);

        // Suelo geométrico de la plaza
        boolean ring = adx == 18 || adz == 18 || adx == 12 || adz == 12;
        BlockState floor = ring ? v.wallTrim()
                : (((dx + dz) & 1) == 0 ? v.wallPrimary() : v.roadPrimary());
        set(level, m, x, baseY - 1, z, floor);
        for (int y = baseY; y <= baseY + 12; y++) set(level, m, x, y, z, Blocks.AIR.defaultBlockState());

        // Fuente / Obelisco Real en el centro exacto (adx <= 4, adz <= 4)
        if (adx <= 4 && adz <= 4) {
            if (adx == 4 || adz == 4) {
                set(level, m, x, baseY, z, v.wallTrim());
            } else if (adx <= 1 && adz <= 1) {
                // Pedestal y obelisco de Altair
                int h = (adx == 0 && adz == 0) ? 8 : 3;
                for (int y = baseY; y < baseY + h; y++) {
                    set(level, m, x, y, z, (y == baseY + 7) ? Blocks.GOLD_BLOCK.defaultBlockState() : v.wallTrim());
                }
                if (adx == 0 && adz == 0) {
                    set(level, m, x, baseY + 8, z, Blocks.LANTERN.defaultBlockState());
                }
            } else {
                // Agua en la fuente (en variante SNOWY usamos cristal azul claro / linterna de mar para que no se congele)
                set(level, m, x, baseY, z,
                        v == CityVariant.SNOWY ? Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState() : Blocks.WATER.defaultBlockState());
                set(level, m, x, baseY - 1, z, Blocks.SEA_LANTERN.defaultBlockState());
            }
            return;
        }

        // 4 pilares ornamentales con estandartes y farolas en las esquinas de la plaza
        if (adx == 14 && adz == 14) {
            set(level, m, x, baseY, z, v.wallTrim());
            set(level, m, x, baseY + 1, z, v.wallPrimary());
            set(level, m, x, baseY + 2, z, v.bannerPrimary());
            set(level, m, x, baseY + 3, z, v.wallTrim());
            set(level, m, x, baseY + 4, z, Blocks.LANTERN.defaultBlockState());
        }
    }

    // ------------------------------------------------------------------ 4. Castillo del Rey (Salón del Trono)

    private static void buildCastleColumn(
            ServerLevel level, BlockPos.MutableBlockPos m,
            int x, int z, int dx, int dz, int baseY, CityVariant v
    ) {
        int adx = Math.abs(dx);
        int relZ = dz - 26; // 0..50 (frente norte en relZ=0, fondo sur en relZ=50)

        // Base sólida del castillo
        set(level, m, x, baseY - 1, z, v.wallPrimary());
        for (int y = baseY; y <= baseY + 22; y++) set(level, m, x, y, z, Blocks.AIR.defaultBlockState());

        // 4 Torres de esquina del castillo (altura 20)
        boolean inCornerTurret = adx >= 18 && (relZ <= 6 || relZ >= 44);
        if (inCornerTurret) {
            boolean edge = adx == 18 || adx == 24 || relZ == 0 || relZ == 6 || relZ == 44 || relZ == 50;
            for (int y = baseY; y <= baseY + 19; y++) {
                if (edge || y == baseY + 19) {
                    set(level, m, x, y, z, (y % 5 == 0) ? v.wallTrim() : v.wallPrimary());
                }
            }
            if (edge && ((x + z) & 1) == 0) set(level, m, x, baseY + 20, z, v.wallTrim());
            if (adx == 21 && (relZ == 3 || relZ == 47)) {
                set(level, m, x, baseY + 20, z, Blocks.GOLD_BLOCK.defaultBlockState());
                set(level, m, x, baseY + 21, z, Blocks.LANTERN.defaultBlockState());
            }
            return;
        }

        // Cuerpo principal del Salón del Trono: adx <= 18, relZ 2..48
        if (adx > 18 || relZ < 2 || relZ > 48) {
            // Explanada / escalinata frente a la entrada
            set(level, m, x, baseY - 1, z, v.wallTrim());
            return;
        }

        boolean outerWall = adx == 18 || relZ == 2 || relZ == 48;
        int wallH = 14;

        // Suelo interior de piedra pulida + alfombra real roja y dorada hacia el trono
        BlockState floor = v.wallPrimary();
        if (adx <= 2 && relZ >= 2 && relZ <= 38) {
            floor = (adx == 2) ? Blocks.YELLOW_WOOL.defaultBlockState() : Blocks.RED_WOOL.defaultBlockState();
        }
        set(level, m, x, baseY - 1, z, floor);

        // Puerta monumental del Castillo mirando al norte (relZ == 2, adx <= 3)
        if (relZ == 2 && adx <= 3) {
            for (int y = baseY + 6; y <= baseY + wallH; y++) {
                set(level, m, x, y, z, (y == baseY + 6) ? v.wallTrim() : v.wallPrimary());
            }
            if (adx == 0) {
                set(level, m, x, baseY + 9, z, Blocks.GOLD_BLOCK.defaultBlockState());
            }
            return;
        }

        if (outerWall) {
            for (int y = baseY; y <= baseY + wallH; y++) {
                boolean window = (y >= baseY + 4 && y <= baseY + 9)
                        && ((adx == 18 && relZ % 8 >= 3 && relZ % 8 <= 5)
                        || (relZ == 48 && adx >= 5 && adx <= 11 && adx % 4 != 0));
                if (window) {
                    set(level, m, x, y, z, Blocks.BLUE_STAINED_GLASS.defaultBlockState());
                } else {
                    set(level, m, x, y, z, (y % 5 == 0) ? v.wallTrim() : v.wallPrimary());
                }
            }
            if ((x + z) % 2 == 0) set(level, m, x, baseY + wallH + 1, z, v.wallPrimary());
            return;
        }

        // Techo abovedado del Salón del Trono
        set(level, m, x, baseY + wallH, z, v.roofBlock());
        if (adx <= 12) set(level, m, x, baseY + wallH + 1, z, v.roofBlock());

        // Columnas interiores y candelabros
        if (adx == 10 && relZ >= 8 && relZ <= 42 && (relZ - 8) % 8 == 0) {
            for (int y = baseY; y < baseY + wallH; y++) {
                set(level, m, x, y, z, (y == baseY || y == baseY + wallH - 1) ? v.wallTrim() : v.wallPrimary());
            }
        }
        if (adx == 0 && (relZ == 14 || relZ == 26 || relZ == 38)) {
            set(level, m, x, baseY + wallH - 1, z, Blocks.CHAIN.defaultBlockState());
            set(level, m, x, baseY + wallH - 2, z, Blocks.CHAIN.defaultBlockState());
            set(level, m, x, baseY + wallH - 3, z, Blocks.LANTERN.defaultBlockState());
        }

        // Estrado y Trono del Rey (dz == centerZ + 60 -> relZ == 34)
        if (adx <= 6 && relZ >= 31 && relZ <= 40) {
            set(level, m, x, baseY, z, v.wallTrim());
            if (adx <= 4 && relZ >= 33 && relZ <= 39) {
                set(level, m, x, baseY + 1, z, Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState());
            }
            // Trono real en (dx=0, relZ=36..37) -> el Rey / jugador se para en (0, baseY+2, dz=60)
            if (adx <= 1 && relZ == 37) {
                set(level, m, x, baseY + 2, z, Blocks.GOLD_BLOCK.defaultBlockState());
                set(level, m, x, baseY + 3, z, Blocks.GOLD_BLOCK.defaultBlockState());
                if (adx == 0) set(level, m, x, baseY + 4, z, Blocks.RED_WOOL.defaultBlockState());
            }
            // Farolas flanqueando el estrado
            if (adx == 5 && (relZ == 32 || relZ == 39)) {
                set(level, m, x, baseY + 1, z, v.wallPrimary());
                set(level, m, x, baseY + 2, z, Blocks.LANTERN.defaultBlockState());
            }
        }
    }

    // ------------------------------------------------------------------ 5. Mercado (Oeste)

    private static void buildMarketColumn(
            ServerLevel level, BlockPos.MutableBlockPos m,
            int x, int z, int dx, int dz, int baseY, CityVariant v
    ) {
        set(level, m, x, baseY - 1, z, ((x + z) % 3 == 0) ? v.wallAccent() : v.roadPrimary());
        for (int y = baseY; y <= baseY + 7; y++) set(level, m, x, y, z, Blocks.AIR.defaultBlockState());

        // Celdas de puestos de mercado 10x10 con pasillos amplios
        int lx = Math.floorMod(dx + 76, 12);
        int lz = Math.floorMod(dz + 26, 12);
        // Sin puestos pegados a la Avenida Este-Oeste (la cortaría por la mitad)
        if (Math.abs(dz) <= 5) return;
        if (lx < 2 || lx > 8 || lz < 2 || lz > 7) return;

        boolean post = (lx == 2 || lx == 8) && (lz == 2 || lz == 7);
        if (post) {
            for (int y = baseY; y <= baseY + 3; y++) set(level, m, x, y, z, v.fence());
            if (lx == 2 && lz == 2) set(level, m, x, baseY + 4, z, Blocks.LANTERN.defaultBlockState());
        }
        // Toldo rayado con los colores de la variante
        BlockState awning = ((lx & 1) == 0) ? v.bannerPrimary() : v.bannerSecondary();
        set(level, m, x, baseY + 4, z, awning);

        // Mostrador y barriles
        if (lz == 4 && lx >= 3 && lx <= 7) {
            set(level, m, x, baseY, z, (lx == 5) ? Blocks.BARREL.defaultBlockState() : v.housePlanks());
        }
    }

    // ------------------------------------------------------------------ 6. Cuartel / Guarnición (Este)

    private static void buildBarracksColumn(
            ServerLevel level, BlockPos.MutableBlockPos m,
            int x, int z, int dx, int dz, int baseY, CityVariant v
    ) {
        set(level, m, x, baseY - 1, z, v.roadPrimary());
        for (int y = baseY; y <= baseY + 12; y++) set(level, m, x, y, z, Blocks.AIR.defaultBlockState());

        int bx = dx - 24; // 0..52
        int bz = dz + 26; // 0..52

        // Muro bajo del patio de armas
        if (bx == 0 || bx == 52 || bz == 0 || bz == 52) {
            boolean gate = (bx == 0 && Math.abs(dz) <= 3);
            if (!gate) {
                set(level, m, x, baseY, z, v.wallPrimary());
                set(level, m, x, baseY + 1, z, v.parapetWall());
                if ((bx + bz) % 12 == 0) set(level, m, x, baseY + 2, z, Blocks.LANTERN.defaultBlockState());
            }
            return;
        }

        // Dos pabellones del Cuartel, uno a cada lado de la Avenida Este-Oeste (|dz| 7..21),
        // con la puerta mirando a la avenida
        int adz = Math.abs(dz);
        if (bx >= 22 && bx <= 46 && adz >= 7 && adz <= 21) {
            boolean wall = bx == 22 || bx == 46 || adz == 7 || adz == 21;
            boolean door = adz == 7 && bx >= 33 && bx <= 35;
            set(level, m, x, baseY - 1, z, v.wallPrimary());
            if (wall && !door) {
                for (int y = baseY; y <= baseY + 6; y++) {
                    boolean win = (y == baseY + 2 || y == baseY + 3) && ((bx + bz) % 6 == 0);
                    set(level, m, x, y, z, win ? Blocks.GLASS_PANE.defaultBlockState() : v.wallPrimary());
                }
            }
            set(level, m, x, baseY + 7, z, v.roofBlock());
            if (wall && ((bx + bz) & 1) == 0) set(level, m, x, baseY + 8, z, v.wallTrim());
            // Yunques / armería interior
            if (bx == 42 && (adz == 10 || adz == 14 || adz == 18)) {
                set(level, m, x, baseY, z, Blocks.ANVIL.defaultBlockState());
            }
            if (bx == 34 && adz == 14) {
                set(level, m, x, baseY + 6, z, Blocks.LANTERN.defaultBlockState());
            }
            return;
        }

        // Diana y postes de entrenamiento en el patio (bx 6..18)
        if ((bx == 10 || bx == 16) && (bz == 16 || bz == 36)) {
            set(level, m, x, baseY, z, v.fence());
            set(level, m, x, baseY + 1, z, Blocks.HAY_BLOCK.defaultBlockState());
            set(level, m, x, baseY + 2, z, Blocks.TARGET.defaultBlockState());
        }
    }

    /** Altura despejada sobre el suelo de la ciudad (más alta que cualquier árbol o colina vanilla). */
    private static final int SKY_CLEAR = 64;

    static void clearSky(ServerLevel level, BlockPos.MutableBlockPos m, int x, int z, int baseY) {
        int top = Math.min(baseY + SKY_CLEAR, level.getMaxBuildHeight() - 1);
        for (int y = baseY; y <= top; y++) {
            m.set(x, y, z);
            if (!level.getBlockState(m).isAir()) level.setBlock(m, Blocks.AIR.defaultBlockState(), 2);
        }
    }

    static void set(ServerLevel level, BlockPos.MutableBlockPos m, int x, int y, int z, BlockState state) {
        m.set(x, y, z);
        level.setBlock(m, state, 2);
    }
}
