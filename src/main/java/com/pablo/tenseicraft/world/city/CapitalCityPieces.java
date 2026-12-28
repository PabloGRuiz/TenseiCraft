package com.pablo.tenseicraft.world.city;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

import java.util.List;
import java.util.Optional;

/**
 * Piezas modulares de worldgen para Ciudad Vega (única ciudad circular en Praderas):
 * - Planta CIRCULAR ampliada (radio 132 bloques, diámetro 264x264) con muralla circular, torres y 4 puertas cardinales.
 * - Gran Bosque Central de Vega (3x3 parcelas = 60x60 bloques) en el corazón de la ciudad.
 * - Plataforma base continua de césped hasta el bulevar circular (sin huecos ni abismos).
 * - Limpieza completa del cielo hasta el techo del mundo (sin montañas cortadas ni bloques flotantes encima).
 * - Caminos 100% estandarizados en toda la ciudad y 8 parcelas vacías designadas para el jugador.
 */
public final class CapitalCityPieces {

    public static final int CELL_SIZE = 20;
    public static final int GRID_HALF = 6; // -6..6 = 13x13 cuadrícula recortada en círculo
    public static final int CITY_HALF_EXTENT = 132; // Radio circular total de Ciudad Vega (diámetro 264)
    public static final int INNER_ROAD_RADIUS = CITY_HALF_EXTENT - 10; // 122..129 (bulevar circular interior)
    public static final int WALL_INNER_RADIUS = CITY_HALF_EXTENT - 3;  // 129
    public static final int WALL_OUTER_RADIUS = CITY_HALF_EXTENT;      // 132
    public static final int CENTRAL_FOREST_RADIUS = 32;                // Radio del Gran Bosque Central (3x3 = 60x60)
    public static final int SOUTH_SPAWN_OFFSET_Z = CITY_HALF_EXTENT + 14; // 146 bloques al sur del centro

    public static final String TEMPLATE_CENTRAL_FOREST = "tenseicraft:central_forest";
    public static final String TEMPLATE_EMPTY_PLAYER_PLOT = "tenseicraft:empty_player_plot";
    public static final String TEMPLATE_GRIMOIRE_TOWER = "tenseicraft:grimoire_tower";
    public static final String TEMPLATE_REAPER_SANCTUM = "tenseicraft:reaper_sanctum";
    public static final String TEMPLATE_ALCHEMIST_APOTHECARY = "tenseicraft:alchemist_apothecary";

    private static final List<String> HOUSE_SMALL = List.of(
            "ctov:village/plains/house/small_1",
            "ctov:village/plains/house/small_2",
            "ctov:village/plains/house/small_3",
            "ctov:village/plains/house/small_4",
            "ctov:village/plains/house/small_5"
    );
    private static final List<String> HOUSE_MED_BIG = List.of(
            "ctov:village/plains/house/med_1",
            "ctov:village/plains/house/med_2",
            "ctov:village/plains/house/big_1",
            "ctov:village/plains/house/big_2"
    );
    private static final List<String> ARCANE_BUILDINGS = List.of(
            "ctov:village/plains/jobsite/library",
            "ctov:village/plains/jobsite/chemist",
            "ctov:village/plains/jobsite/cartography",
            "ctov:village/plains/jobsite/scriber",
            "ctov:village/plains/jobsite/priest_tower",
            "ctov:village/plains/house/big_1",
            "ctov:village/plains/house/med_2"
    );
    private static final List<String> ARTISAN_BUILDINGS = List.of(
            "ctov:village/plains/jobsite/mason",
            "ctov:village/plains/jobsite/bakery",
            "ctov:village/plains/jobsite/butcher",
            "ctov:village/plains/jobsite/woodworker",
            "ctov:village/plains/jobsite/shepherd",
            "ctov:village/plains/jobsite/warehouse",
            "ctov:village/plains/house/med_1"
    );
    private static final List<String> SHADOW_BUILDINGS = List.of(
            "ctov:village/plains/jobsite/occultist",
            "ctov:village/plains/jobsite/alchemist",
            "ctov:village/plains/jobsite/cartography",
            "ctov:village/plains/house/small_1",
            "ctov:village/plains/house/small_3",
            "ctov:village/plains/house/small_4",
            "ctov:village/plains/house/small_5"
    );

    private CapitalCityPieces() {}

    public static void assembleCity(StructurePiecesBuilder builder, RandomSource rand,
                                    int centerX, int baseY, int centerZ, boolean isInitialCapital) {
        int halfCell = CELL_SIZE / 2;

        // 1. PRIMERO: Plataforma base continua de césped + limpieza completa del cielo + bulevar circular + muralla.
        //    Al añadirse primero, nivela TODOS los huecos entre parcelas y circunferencia y elimina cualquier montaña encima
        //    antes de que las parcelas coloquen edificios y árboles.
        int pad = CITY_HALF_EXTENT + 8;
        builder.addPiece(new CityWallPiece(
                new BoundingBox(centerX - pad, baseY - 26, centerZ - pad, centerX + pad, 319, centerZ + pad),
                baseY, centerX, centerZ, Direction.NORTH.get2DDataValue()));

        // 2. Cuadrícula recortada en forma CIRCULAR alrededor del Gran Bosque Central (3x3 parcelas)
        for (int gz = -GRID_HALF; gz <= GRID_HALF; gz++) {
            for (int gx = -GRID_HALF; gx <= GRID_HALF; gx++) {
                // (1, -2) se fusiona con (0, -2) para la Casa del Gremio doble (32 bloques)
                if (gx == 1 && gz == -2) {
                    continue;
                }

                // Solo incluir parcelas que queden holgadamente dentro del bulevar circular interior
                double cellDist = Math.hypot(gx * (double) CELL_SIZE, gz * (double) CELL_SIZE);
                if (cellDist > (INNER_ROAD_RADIUS - 12.0D)) {
                    continue;
                }

                boolean isGuildDouble = (gx == 0 && gz == -2);
                int minX = centerX + gx * CELL_SIZE - halfCell;
                int minZ = centerZ + gz * CELL_SIZE - halfCell;
                int maxX = isGuildDouble ? (minX + CELL_SIZE * 2 - 1) : (minX + CELL_SIZE - 1);
                int maxZ = minZ + CELL_SIZE - 1;

                CityDistrict district = CityDistrict.fromRelativeCell(gx, gz);
                String templateId = pickTemplateForCell(gx, gz, district, rand);
                Rotation rot = pickRotationForCell(gx, gz, isGuildDouble, rand);

                BoundingBox box = new BoundingBox(minX, baseY - 26, minZ, maxX, baseY + 42, maxZ);
                builder.addPiece(new CityPlotPiece(box, baseY, centerX, centerZ, gx, gz, district.ordinal(), templateId, rot.ordinal(), isGuildDouble));
            }
        }

        // 3. Calzada exterior Sur ("Camino de Vega" donde aparece el jugador mirando a la Puerta Sur)
        int appMinX = centerX - 6;
        int appMaxX = centerX + 6;
        int appMinZ = centerZ + CITY_HALF_EXTENT;
        int appMaxZ = centerZ + CITY_HALF_EXTENT + 26;
        builder.addPiece(new CityApproachPiece(
                new BoundingBox(appMinX, baseY - 26, appMinZ, appMaxX, 319, appMaxZ),
                baseY, centerX, centerZ));
    }

    public static boolean isCentralForestCell(int gx, int gz) {
        // Gran Bosque Central de 3x3 parcelas completas (60x60 bloques en el corazón de Ciudad Vega)
        return Math.abs(gx) <= 1 && Math.abs(gz) <= 1;
    }

    public static boolean isEmptyPlayerPlotCell(int gx, int gz) {
        return (gx == 2 && gz == 1)
                || (gx == 3 && gz == 0)
                || (gx == 2 && gz == 2)
                || (gx == -3 && gz == 0)
                || (gx == -2 && gz == 1)
                || (gx == 1 && gz == 3)
                || (gx == -3 && gz == -2)
                || (gx == 3 && gz == -1);
    }

    private static String pickTemplateForCell(int gx, int gz, CityDistrict district, RandomSource rand) {
        // 1. Gran Bosque Central de Vega (corazón natural de la ciudad)
        if (isCentralForestCell(gx, gz)) {
            return TEMPLATE_CENTRAL_FOREST;
        }

        // 2. Parcelas vacías designadas para el jugador (listas para construir)
        if (isEmptyPlayerPlotCell(gx, gz)) {
            return TEMPLATE_EMPTY_PLAYER_PLOT;
        }

        // 3. Edificios icónicos y sedes de NPCs con nombre (alrededor del Gran Bosque Central)
        if (gx == 0 && gz == -2) return "tenseicraft:guild_house";                  // Maestro del Gremio (frente al Bosque)
        if (gx == -2 && gz == -1) return "ctov:village/plains/jobsite/barracks";
        if (gx == 2 && gz == -1) return TEMPLATE_ALCHEMIST_APOTHECARY;              // Boticario Prismático del Alquimista
        if (gx == 1 && gz == 2) return "ctov:village/plains/deco/goddess_statue";

        if (gx == -2 && gz == -2) return TEMPLATE_GRIMOIRE_TOWER;                   // Torre de los Grimorios (Hechicero Anciano)
        if (gx == 2 && gz == -2) return "ctov:village/plains/jobsite/smith";        // Megu la Artesana
        if (gx == -2 && gz == 2) return TEMPLATE_REAPER_SANCTUM;                    // Cuartel/Dojo de los Segadores (Alice)
        if (gx == -1 && gz == 2) return "ctov:village/plains/jobsite/tavern";        // Viajero de Tierras Lejanas (Redfox)

        // Decoraciones y granjas en el anillo exterior
        if (gx == 3 && gz == 3) return "ctov:village/plains/jobsite/windmill";
        if (gx == 3 && gz == 2) return "ctov:village/plains/jobsite/farm";
        if (gx == -3 && gz == 2) return "ctov:village/plains/decos/well";

        return switch (district) {
            case ARCANE_COURT -> ARCANE_BUILDINGS.get(rand.nextInt(ARCANE_BUILDINGS.size()));
            case ARTISAN_MARKET -> ARTISAN_BUILDINGS.get(rand.nextInt(ARTISAN_BUILDINGS.size()));
            case SHADOW_QUARTER -> SHADOW_BUILDINGS.get(rand.nextInt(SHADOW_BUILDINGS.size()));
            case RESIDENTIAL -> rand.nextBoolean()
                    ? HOUSE_MED_BIG.get(rand.nextInt(HOUSE_MED_BIG.size()))
                    : HOUSE_SMALL.get(rand.nextInt(HOUSE_SMALL.size()));
            default -> HOUSE_MED_BIG.get(rand.nextInt(HOUSE_MED_BIG.size()));
        };
    }

    private static Rotation pickRotationForCell(int gx, int gz, boolean isGuildDouble, RandomSource rand) {
        if (isGuildDouble || isCentralForestCell(gx, gz) || isEmptyPlayerPlotCell(gx, gz)) {
            return Rotation.NONE;
        }
        return Rotation.values()[rand.nextInt(4)];
    }

    /**
     * Pavimento de camino 100% estandarizado en TODA Ciudad Vega (ladrillos de piedra + andesita pulida + grietas suaves).
     */
    public static BlockState standardizedRoadBlock(int x, int z) {
        int hash = Math.floorMod(x * 73428767 ^ z * 912931, 100);
        if (hash < 18) return Blocks.POLISHED_ANDESITE.defaultBlockState();
        if (hash < 30) return Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
        return Blocks.STONE_BRICKS.defaultBlockState();
    }

    public static BlockState standardizedCurbBlock() {
        return Blocks.CHISELED_STONE_BRICKS.defaultBlockState();
    }

    // -------------------------------------------------------------------------
    // Helpers compartidos para terreno, cimientos y decoración
    // -------------------------------------------------------------------------
    private static void fillColumnFoundation(WorldGenLevel level, BoundingBox chunkBox, int x, int startY, int z,
                                             BlockState filler, BlockState deepFiller) {
        if (!chunkBox.isInside(x, startY, z)) return;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(x, startY, z);
        int minWorldY = Math.max(level.getMinBuildHeight() + 1, startY - 24);
        for (int y = startY; y >= minWorldY; y--) {
            cursor.setY(y);
            BlockState existing = level.getBlockState(cursor);
            if (!existing.isAir() && existing.getFluidState().isEmpty() && existing.blocksMotion()
                    && !existing.is(Blocks.GRASS_BLOCK) && !existing.is(Blocks.SHORT_GRASS)
                    && !existing.is(Blocks.OAK_LEAVES) && y < startY - 1) {
                break;
            }
            BlockState toPlace = (y >= startY - 2) ? filler : deepFiller;
            level.setBlock(cursor, toPlace, 2);
        }
    }

    private static void clearColumnAbove(WorldGenLevel level, BoundingBox chunkBox, int x, int fromY, int toY, int z) {
        if (x < chunkBox.minX() || x > chunkBox.maxX() || z < chunkBox.minZ() || z > chunkBox.maxZ()) {
            return;
        }
        int minY = Math.max(fromY, level.getMinBuildHeight());
        int maxY = Math.min(toY, level.getMaxBuildHeight() - 1);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(x, minY, z);
        for (int y = minY; y <= maxY; y++) {
            cursor.setY(y);
            if (!level.getBlockState(cursor).isAir()) {
                level.setBlock(cursor, Blocks.AIR.defaultBlockState(), 2);
            }
        }
    }

    /**
     * Limpia completamente toda la columna desde fromY hasta el techo del mundo para evitar montañas cortadas o islas flotantes.
     */
    private static void clearColumnToSky(WorldGenLevel level, BoundingBox chunkBox, int x, int fromY, int z) {
        if (x < chunkBox.minX() || x > chunkBox.maxX() || z < chunkBox.minZ() || z > chunkBox.maxZ()) {
            return;
        }
        int minY = Math.max(fromY, level.getMinBuildHeight());
        int maxY = level.getMaxBuildHeight() - 1;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(x, minY, z);
        for (int y = minY; y <= maxY; y++) {
            cursor.setY(y);
            if (!level.getBlockState(cursor).isAir()) {
                level.setBlock(cursor, Blocks.AIR.defaultBlockState(), 2);
            }
        }
    }

    private static void placeLampPost(WorldGenLevel level, BoundingBox chunkBox, int x, int baseY, int z, boolean soul) {
        if (x < chunkBox.minX() || x > chunkBox.maxX() || z < chunkBox.minZ() || z > chunkBox.maxZ()) return;
        setIfInside(level, chunkBox, x, baseY, z, (soul ? Blocks.DEEPSLATE_BRICK_WALL : Blocks.STONE_BRICK_WALL).defaultBlockState());
        setIfInside(level, chunkBox, x, baseY + 1, z, (soul ? Blocks.DARK_OAK_FENCE : Blocks.OAK_FENCE).defaultBlockState());
        setIfInside(level, chunkBox, x, baseY + 2, z, (soul ? Blocks.DARK_OAK_FENCE : Blocks.OAK_FENCE).defaultBlockState());
        setIfInside(level, chunkBox, x, baseY + 3, z, (soul ? Blocks.DEEPSLATE_TILE_SLAB : Blocks.STONE_BRICK_SLAB).defaultBlockState());
        BlockState lantern = (soul ? Blocks.SOUL_LANTERN : Blocks.LANTERN).defaultBlockState()
                .setValue(LanternBlock.HANGING, false);
        setIfInside(level, chunkBox, x, baseY + 4, z, lantern);
    }

    private static void placeSimpleTree(WorldGenLevel level, BoundingBox chunkBox, int tx, int baseY, int tz, boolean birch, int height) {
        BlockState log = (birch ? Blocks.BIRCH_LOG : Blocks.OAK_LOG).defaultBlockState();
        BlockState leaves = (birch ? Blocks.BIRCH_LEAVES : Blocks.OAK_LEAVES).defaultBlockState();
        for (int dy = 0; dy < height; dy++) {
            setIfInside(level, chunkBox, tx, baseY + dy, tz, log);
        }
        int canopyStart = height - 2;
        for (int dy = canopyStart; dy <= height + 1; dy++) {
            int rad = (dy == height + 1) ? 1 : 2;
            for (int dx = -rad; dx <= rad; dx++) {
                for (int dz = -rad; dz <= rad; dz++) {
                    if (Math.abs(dx) == rad && Math.abs(dz) == rad && (dy == height + 1 || dy == canopyStart)) {
                        continue;
                    }
                    if (dx == 0 && dz == 0 && dy < height) continue;
                    setIfInside(level, chunkBox, tx + dx, baseY + dy, tz + dz, leaves);
                }
            }
        }
    }

    private static void setIfInside(WorldGenLevel level, BoundingBox box, int x, int y, int z, BlockState state) {
        if (box.isInside(x, y, z)) {
            level.setBlock(new BlockPos(x, y, z), state, 2);
        }
    }

    // =========================================================================
    // 1. PIEZA DE PARCELA + AVENIDA ESTANDARIZADA + BOSQUE CENTRAL / PARCELA LIBRE
    // =========================================================================
    public static class CityPlotPiece extends StructurePiece {

        private final int baseY;
        private final int centerX;
        private final int centerZ;
        private final int gx;
        private final int gz;
        private final int districtOrdinal;
        private final String templateId;
        private final int rotationOrdinal;
        private final boolean doubleGuildPlot;

        public CityPlotPiece(BoundingBox box, int baseY, int centerX, int centerZ, int gx, int gz,
                             int districtOrdinal, String templateId, int rotationOrdinal, boolean doubleGuildPlot) {
            super(ModStructures.CITY_PLOT_PIECE.get(), 0, box);
            this.baseY = baseY;
            this.centerX = centerX;
            this.centerZ = centerZ;
            this.gx = gx;
            this.gz = gz;
            this.districtOrdinal = districtOrdinal;
            this.templateId = templateId;
            this.rotationOrdinal = rotationOrdinal;
            this.doubleGuildPlot = doubleGuildPlot;
        }

        public CityPlotPiece(CompoundTag tag) {
            super(ModStructures.CITY_PLOT_PIECE.get(), tag);
            this.baseY = tag.getInt("BaseY");
            this.centerX = tag.contains("CenterX") ? tag.getInt("CenterX") : 8;
            this.centerZ = tag.contains("CenterZ") ? tag.getInt("CenterZ") : 8;
            this.gx = tag.getInt("Gx");
            this.gz = tag.getInt("Gz");
            this.districtOrdinal = tag.getInt("District");
            this.templateId = tag.getString("Template");
            this.rotationOrdinal = tag.getInt("Rot");
            this.doubleGuildPlot = tag.getBoolean("DoubleGuild");
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
            tag.putInt("BaseY", this.baseY);
            tag.putInt("CenterX", this.centerX);
            tag.putInt("CenterZ", this.centerZ);
            tag.putInt("Gx", this.gx);
            tag.putInt("Gz", this.gz);
            tag.putInt("District", this.districtOrdinal);
            tag.putString("Template", this.templateId);
            tag.putInt("Rot", this.rotationOrdinal);
            tag.putBoolean("DoubleGuild", this.doubleGuildPlot);
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator,
                                RandomSource random, BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
            BoundingBox plot = this.boundingBox;
            int minX = Math.max(plot.minX(), chunkBox.minX());
            int maxX = Math.min(plot.maxX(), chunkBox.maxX());
            int minZ = Math.max(plot.minZ(), chunkBox.minZ());
            int maxZ = Math.min(plot.maxZ(), chunkBox.maxZ());

            // A) BOSQUE CENTRAL DE VEGA
            if (TEMPLATE_CENTRAL_FOREST.equals(this.templateId)) {
                buildCentralForestPlot(level, chunkBox, minX, maxX, minZ, maxZ);
                return;
            }

            // B) PARCELA VACÍA DESIGNADA PARA EL JUGADOR
            if (TEMPLATE_EMPTY_PLAYER_PLOT.equals(this.templateId)) {
                buildEmptyPlayerPlot(level, chunkBox, plot, minX, maxX, minZ, maxZ);
                return;
            }

            // C) PARCELA ESTÁNDAR CON CAMINOS UNIFICADOS EN TODA LA CIUDAD
            boolean isGrandAxis = (this.gx == 0 || this.gz == 0);
            int roadMargin = isGrandAxis ? 3 : 2;
            BlockState curbBlock = standardizedCurbBlock();
            BlockState yardBlock = Blocks.GRASS_BLOCK.defaultBlockState();

            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    double distFromCityCenter = Math.hypot(x - this.centerX, z - this.centerZ);
                    if (distFromCityCenter > WALL_INNER_RADIUS) {
                        continue;
                    }
                    clearColumnAbove(level, chunkBox, x, this.baseY, this.baseY + 30, z);

                    boolean isOuterEdge = (x - plot.minX() < roadMargin) || (plot.maxX() - x < roadMargin)
                            || (z - plot.minZ() < roadMargin) || (plot.maxZ() - z < roadMargin);
                    boolean isCurb = !isOuterEdge && (
                            (x - plot.minX() == roadMargin) || (plot.maxX() - x == roadMargin)
                                    || (z - plot.minZ() == roadMargin) || (plot.maxZ() - z == roadMargin));

                    BlockState topSurface;
                    if (isOuterEdge) {
                        topSurface = standardizedRoadBlock(x, z);
                    } else if (isCurb) {
                        topSurface = curbBlock;
                    } else {
                        topSurface = yardBlock;
                    }

                    fillColumnFoundation(level, chunkBox, x, this.baseY - 1, z, topSurface, Blocks.COBBLESTONE.defaultBlockState());
                }
            }

            // Colocar edificio (.nbt de CTOV / Casa del Gremio)
            ResourceLocation loc = ResourceLocation.tryParse(this.templateId);
            StructureTemplateManager templateMgr = level.getLevel().getStructureManager();
            Optional<StructureTemplate> optTemplate = (loc != null) ? templateMgr.get(loc) : Optional.empty();

            int plotCenterX = (plot.minX() + plot.maxX()) / 2;
            int plotCenterZ = (plot.minZ() + plot.maxZ()) / 2;

            // Edificios emblemáticos propios de TenseiCraft (construidos por código con detalle)
            if (TEMPLATE_GRIMOIRE_TOWER.equals(this.templateId)) {
                VegaLandmarkBuildings.buildGrimoireTower(level, chunkBox, plotCenterX, this.baseY, plotCenterZ);
            } else if (TEMPLATE_REAPER_SANCTUM.equals(this.templateId)) {
                VegaLandmarkBuildings.buildReaperSanctum(level, chunkBox, plotCenterX, this.baseY, plotCenterZ);
            } else if (TEMPLATE_ALCHEMIST_APOTHECARY.equals(this.templateId)) {
                VegaLandmarkBuildings.buildAlchemistApothecary(level, chunkBox, plotCenterX, this.baseY, plotCenterZ);
            } else if (optTemplate.isPresent()) {
                StructureTemplate template = optTemplate.get();
                Rotation rot = Rotation.values()[Math.max(0, Math.min(3, this.rotationOrdinal))];
                StructurePlaceSettings settings = new StructurePlaceSettings()
                        .setRotation(rot)
                        .setBoundingBox(chunkBox)
                        .setIgnoreEntities(true)
                        .setLiquidSettings(LiquidSettings.IGNORE_WATERLOGGING)
                        .addProcessor(BlockIgnoreProcessor.STRUCTURE_BLOCK)
                        .addProcessor(JigsawReplacementProcessor.INSTANCE);

                BoundingBox tBox = template.getBoundingBox(settings, BlockPos.ZERO);
                int offsetX = plotCenterX - (tBox.minX() + tBox.getXSpan() / 2);
                int offsetZ = plotCenterZ - (tBox.minZ() + tBox.getZSpan() / 2);
                int placeY = "tenseicraft:guild_house".equals(this.templateId) ? this.baseY : (this.baseY - 1);
                BlockPos origin = new BlockPos(offsetX, placeY, offsetZ);
                template.placeInWorld(level, origin, origin, settings, random, 2);

                BoundingBox placedBox = template.getBoundingBox(settings, origin);
                int fMinX = Math.max(placedBox.minX(), chunkBox.minX());
                int fMaxX = Math.min(placedBox.maxX(), chunkBox.maxX());
                int fMinZ = Math.max(placedBox.minZ(), chunkBox.minZ());
                int fMaxZ = Math.min(placedBox.maxZ(), chunkBox.maxZ());
                for (int x = fMinX; x <= fMaxX; x++) {
                    for (int z = fMinZ; z <= fMaxZ; z++) {
                        fillColumnFoundation(level, chunkBox, x, this.baseY - 2, z,
                                Blocks.STONE_BRICKS.defaultBlockState(), Blocks.COBBLESTONE.defaultBlockState());
                    }
                }
            } else {
                placeFallbackHouse(level, chunkBox, plotCenterX, this.baseY, plotCenterZ);
            }

            // Faroles estandarizados en intersecciones (linternas de almas en el Distrito de las Sombras)
            boolean soulDistrict = (this.districtOrdinal == CityDistrict.SHADOW_QUARTER.ordinal());
            placeLampPost(level, chunkBox, plot.minX() + roadMargin, this.baseY, plot.minZ() + roadMargin, soulDistrict);
            placeLampPost(level, chunkBox, plot.maxX() - roadMargin, this.baseY, plot.maxZ() - roadMargin, soulDistrict);
        }

        private void buildCentralForestPlot(WorldGenLevel level, BoundingBox chunkBox,
                                            int minX, int maxX, int minZ, int maxZ) {
            BlockState[] flowers = {
                    Blocks.DANDELION.defaultBlockState(),
                    Blocks.POPPY.defaultBlockState(),
                    Blocks.AZURE_BLUET.defaultBlockState(),
                    Blocks.OXEYE_DAISY.defaultBlockState(),
                    Blocks.CORNFLOWER.defaultBlockState(),
                    Blocks.SHORT_GRASS.defaultBlockState(),
                    Blocks.FERN.defaultBlockState()
            };

            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    clearColumnAbove(level, chunkBox, x, this.baseY, this.baseY + 26, z);

                    int dx = x - this.centerX;
                    int dz = z - this.centerZ;
                    double dist = Math.hypot(dx, dz);

                    // Estanque cristalino ampliado en el corazón del Gran Bosque de Ciudad Vega (radio <= 7.5)
                    if (dist <= 7.5D) {
                        fillColumnFoundation(level, chunkBox, x, this.baseY - 3, z,
                                Blocks.GRAVEL.defaultBlockState(), Blocks.STONE.defaultBlockState());
                        setIfInside(level, chunkBox, x, this.baseY - 2, z, Blocks.WATER.defaultBlockState());
                        setIfInside(level, chunkBox, x, this.baseY - 1, z, Blocks.WATER.defaultBlockState());
                        if (dist <= 1.6D) {
                            // Pedestal central de luz estelar ("Estrella Vega")
                            setIfInside(level, chunkBox, x, this.baseY - 1, z, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
                            if (dx == 0 && dz == 0) {
                                setIfInside(level, chunkBox, x, this.baseY, z, Blocks.STONE_BRICK_WALL.defaultBlockState());
                                setIfInside(level, chunkBox, x, this.baseY + 1, z, Blocks.SEA_LANTERN.defaultBlockState());
                            }
                        }
                        continue;
                    }

                    // Bordillo de piedra del estanque y senderos estandarizados N/S/E/W atravesando el bosque
                    boolean onMainPath = (Math.abs(dx) <= 2 || Math.abs(dz) <= 2);
                    boolean onPathCurb = !onMainPath && (Math.abs(dx) == 3 || Math.abs(dz) == 3);
                    boolean isPondRim = dist <= 8.6D;

                    if (isPondRim || onPathCurb) {
                        fillColumnFoundation(level, chunkBox, x, this.baseY - 1, z,
                                standardizedCurbBlock(), Blocks.COBBLESTONE.defaultBlockState());
                    } else if (onMainPath) {
                        fillColumnFoundation(level, chunkBox, x, this.baseY - 1, z,
                                standardizedRoadBlock(x, z), Blocks.COBBLESTONE.defaultBlockState());
                    } else {
                        int h = Math.floorMod(x * 31337 ^ z * 19793, 100);
                        BlockState ground = (h < 14) ? Blocks.MOSS_BLOCK.defaultBlockState()
                                : (h < 22 ? Blocks.PODZOL.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState());
                        fillColumnFoundation(level, chunkBox, x, this.baseY - 1, z, ground, Blocks.DIRT.defaultBlockState());
                        if (h >= 70 && h < 86) {
                            setIfInside(level, chunkBox, x, this.baseY, z, flowers[h % flowers.length]);
                        }
                    }
                }
            }

            // Plantar abundantes robles y abedules determinísticos por los 4 cuadrantes del Gran Bosque Central (60x60)
            int[][] treeOffsets = {
                    // Anillo interior alrededor del estanque
                    {-10, -10}, {10, -10}, {-10, 10}, {10, 10},
                    {-16, -7}, {16, -7}, {-16, 7}, {16, 7},
                    {-7, -16}, {7, -16}, {-7, 16}, {7, 16},
                    // Anillo medio del bosque 3x3
                    {-18, -16}, {18, -16}, {-18, 16}, {18, 16},
                    {-24, -8}, {24, -8}, {-24, 8}, {24, 8},
                    {-8, -24}, {8, -24}, {-8, 24}, {8, 24},
                    // Anillo exterior (esquinas de las 3x3 parcelas)
                    {-25, -18}, {25, -18}, {-25, 18}, {25, 18},
                    {-18, -25}, {18, -25}, {-18, 25}, {18, 25},
                    {-25, -25}, {25, -25}, {-25, 25}, {25, 25}
            };
            for (int i = 0; i < treeOffsets.length; i++) {
                int tx = this.centerX + treeOffsets[i][0];
                int tz = this.centerZ + treeOffsets[i][1];
                if (Math.abs(tx - this.centerX) <= 5 || Math.abs(tz - this.centerZ) <= 5) continue;
                if (Math.hypot(tx - this.centerX, tz - this.centerZ) <= 10.5D) continue;
                if (tx < this.boundingBox.minX() || tx > this.boundingBox.maxX()
                        || tz < this.boundingBox.minZ() || tz > this.boundingBox.maxZ()) {
                    continue;
                }
                boolean birch = (i % 3 == 0);
                int height = 5 + (i % 4);
                placeSimpleTree(level, chunkBox, tx, this.baseY, tz, birch, height);
            }

            // Faroles cálidos a lo largo de los senderos del Gran Bosque Central
            int[] lampDists = {12, 24};
            for (int d : lampDists) {
                placeLampPost(level, chunkBox, this.centerX - 3, this.baseY, this.centerZ - d, false);
                placeLampPost(level, chunkBox, this.centerX + 3, this.baseY, this.centerZ - d, false);
                placeLampPost(level, chunkBox, this.centerX - 3, this.baseY, this.centerZ + d, false);
                placeLampPost(level, chunkBox, this.centerX + 3, this.baseY, this.centerZ + d, false);
                placeLampPost(level, chunkBox, this.centerX - d, this.baseY, this.centerZ - 3, false);
                placeLampPost(level, chunkBox, this.centerX - d, this.baseY, this.centerZ + 3, false);
                placeLampPost(level, chunkBox, this.centerX + d, this.baseY, this.centerZ - 3, false);
                placeLampPost(level, chunkBox, this.centerX + d, this.baseY, this.centerZ + 3, false);
            }

            // Puestos de mercado con toldos, bancos mirando al estanque, nenúfares y fuente Estrella Vega
            VegaLandmarkBuildings.buildCentralMarketAndDecor(level, chunkBox, this.centerX, this.baseY, this.centerZ);
        }

        private void buildEmptyPlayerPlot(WorldGenLevel level, BoundingBox chunkBox, BoundingBox plot,
                                          int minX, int maxX, int minZ, int maxZ) {
            int roadMargin = (this.gx == 0 || this.gz == 0) ? 3 : 2;
            BlockState curbBlock = standardizedCurbBlock();

            int fenceMinX = plot.minX() + roadMargin + 1;
            int fenceMaxX = plot.maxX() - roadMargin - 1;
            int fenceMinZ = plot.minZ() + roadMargin + 1;
            int fenceMaxZ = plot.maxZ() - roadMargin - 1;
            int midX = (fenceMinX + fenceMaxX) / 2;
            int midZ = (fenceMinZ + fenceMaxZ) / 2;

            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    if (Math.hypot(x - this.centerX, z - this.centerZ) > WALL_INNER_RADIUS) {
                        continue;
                    }
                    clearColumnAbove(level, chunkBox, x, this.baseY, this.baseY + 24, z);

                    boolean isOuterEdge = (x - plot.minX() < roadMargin) || (plot.maxX() - x < roadMargin)
                            || (z - plot.minZ() < roadMargin) || (plot.maxZ() - z < roadMargin);
                    boolean isCurb = !isOuterEdge && (
                            (x - plot.minX() == roadMargin) || (plot.maxX() - x == roadMargin)
                                    || (z - plot.minZ() == roadMargin) || (plot.maxZ() - z == roadMargin));

                    BlockState top = isOuterEdge ? standardizedRoadBlock(x, z)
                            : (isCurb ? curbBlock : Blocks.GRASS_BLOCK.defaultBlockState());
                    fillColumnFoundation(level, chunkBox, x, this.baseY - 1, z, top, Blocks.DIRT.defaultBlockState());

                    // Cercado limpio delimitando la parcela vacía del jugador con entrada abierta
                    boolean onFenceX = (x == fenceMinX || x == fenceMaxX) && z >= fenceMinZ && z <= fenceMaxZ;
                    boolean onFenceZ = (z == fenceMinZ || z == fenceMaxZ) && x >= fenceMinX && x <= fenceMaxX;
                    if (onFenceX || onFenceZ) {
                        boolean isCorner = (x == fenceMinX || x == fenceMaxX) && (z == fenceMinZ || z == fenceMaxZ);
                        boolean isGateGap = (z == fenceMaxZ && Math.abs(x - midX) <= 1)
                                || (x == fenceMinX && Math.abs(z - midZ) <= 1);
                        if (isCorner) {
                            setIfInside(level, chunkBox, x, this.baseY, z, Blocks.OAK_LOG.defaultBlockState());
                            setIfInside(level, chunkBox, x, this.baseY + 1, z,
                                    Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
                        } else if (!isGateGap) {
                            setIfInside(level, chunkBox, x, this.baseY, z, Blocks.OAK_FENCE.defaultBlockState());
                        }
                    }
                }
            }
        }

        private void placeFallbackHouse(WorldGenLevel level, BoundingBox chunkBox, int cx, int y, int cz) {
            for (int dx = -4; dx <= 4; dx++) {
                for (int dz = -4; dz <= 4; dz++) {
                    setIfInside(level, chunkBox, cx + dx, y - 1, cz + dz, Blocks.COBBLESTONE.defaultBlockState());
                    for (int dy = 0; dy <= 4; dy++) {
                        boolean wall = Math.abs(dx) == 4 || Math.abs(dz) == 4;
                        boolean corner = Math.abs(dx) == 4 && Math.abs(dz) == 4;
                        boolean door = (dz == 4 && Math.abs(dx) <= 0 && dy <= 1);
                        if (dy == 4) {
                            setIfInside(level, chunkBox, cx + dx, y + dy, cz + dz, Blocks.DARK_OAK_PLANKS.defaultBlockState());
                        } else if (wall && !door) {
                            setIfInside(level, chunkBox, cx + dx, y + dy, cz + dz,
                                    corner ? Blocks.OAK_LOG.defaultBlockState() : Blocks.OAK_PLANKS.defaultBlockState());
                        }
                    }
                }
            }
        }
    }

    // =========================================================================
    // 2. MURALLA CIRCULAR PERIMETRAL CON 4 PUERTAS CARDINALES, BULEVAR Y TORRES
    // =========================================================================
    public static class CityWallPiece extends StructurePiece {

        private final int baseY;
        private final int centerX;
        private final int centerZ;
        private final int dir2D;

        public CityWallPiece(BoundingBox box, int baseY, int centerX, int centerZ, int dir2D) {
            super(ModStructures.CITY_WALL_PIECE.get(), 0, box);
            this.baseY = baseY;
            this.centerX = centerX;
            this.centerZ = centerZ;
            this.dir2D = dir2D;
        }

        public CityWallPiece(CompoundTag tag) {
            super(ModStructures.CITY_WALL_PIECE.get(), tag);
            this.baseY = tag.getInt("BaseY");
            this.centerX = tag.getInt("CenterX");
            this.centerZ = tag.getInt("CenterZ");
            this.dir2D = tag.getInt("Dir2D");
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
            tag.putInt("BaseY", this.baseY);
            tag.putInt("CenterX", this.centerX);
            tag.putInt("CenterZ", this.centerZ);
            tag.putInt("Dir2D", this.dir2D);
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator,
                                RandomSource random, BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
            int minX = Math.max(this.boundingBox.minX(), chunkBox.minX());
            int maxX = Math.min(this.boundingBox.maxX(), chunkBox.maxX());
            int minZ = Math.max(this.boundingBox.minZ(), chunkBox.minZ());
            int maxZ = Math.min(this.boundingBox.maxZ(), chunkBox.maxZ());

            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    int dx = x - this.centerX;
                    int dz = z - this.centerZ;
                    double dist = Math.hypot(dx, dz);

                    // Margen exterior suave de limpieza aérea para eliminar salientes de montañas pegadas a la muralla
                    if (dist > WALL_OUTER_RADIUS + 1.5D) {
                        if (dist <= WALL_OUTER_RADIUS + 6.5D) {
                            clearColumnToSky(level, chunkBox, x, this.baseY + 12, z);
                        }
                        continue;
                    }

                    // Limpiar COMPLETAMENTE el cielo sobre toda Ciudad Vega hasta el techo del mundo
                    clearColumnToSky(level, chunkBox, x, this.baseY, z);

                    // A) Interior de la ciudad: rellenar TODO con césped nivelado y conectar avenidas cardinales + bulevar circular
                    if (dist < WALL_INNER_RADIUS) {
                        boolean onCardinalRoad = (Math.abs(dx) <= 2 || Math.abs(dz) <= 2);
                        boolean onCardinalCurb = !onCardinalRoad && (Math.abs(dx) == 3 || Math.abs(dz) == 3);

                        if (dist >= INNER_ROAD_RADIUS) {
                            // Bulevar circular interior estandarizado
                            boolean isInnerCurb = dist < INNER_ROAD_RADIUS + 1.2D && !onCardinalRoad;
                            BlockState top = isInnerCurb ? standardizedCurbBlock() : standardizedRoadBlock(x, z);
                            fillColumnFoundation(level, chunkBox, x, this.baseY - 1, z, top, Blocks.COBBLESTONE.defaultBlockState());
                        } else if (onCardinalRoad) {
                            fillColumnFoundation(level, chunkBox, x, this.baseY - 1, z,
                                    standardizedRoadBlock(x, z), Blocks.COBBLESTONE.defaultBlockState());
                        } else if (onCardinalCurb) {
                            fillColumnFoundation(level, chunkBox, x, this.baseY - 1, z,
                                    standardizedCurbBlock(), Blocks.COBBLESTONE.defaultBlockState());
                        } else {
                            // Relleno continuo de césped entre parcelas y bulevar circular (elimina por completo los abismos)
                            fillColumnFoundation(level, chunkBox, x, this.baseY - 1, z,
                                    Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.DIRT.defaultBlockState());
                        }
                        continue;
                    }

                    // B) Muralla circular de piedra (radio WALL_INNER_RADIUS..WALL_OUTER_RADIUS)
                    fillColumnFoundation(level, chunkBox, x, this.baseY - 1, z,
                            standardizedRoadBlock(x, z), Blocks.COBBLESTONE.defaultBlockState());

                    boolean nearNSAxis = Math.abs(dx) <= 3 && Math.abs(dz) > 100;
                    boolean nearEWAxis = Math.abs(dz) <= 3 && Math.abs(dx) > 100;
                    boolean inGateOpening = nearNSAxis || nearEWAxis;

                    boolean isGatePillar = ((Math.abs(dx) == 4 || Math.abs(dx) == 5) && Math.abs(dz) > 100)
                            || ((Math.abs(dz) == 4 || Math.abs(dz) == 5) && Math.abs(dx) > 100);

                    // Torres de vigilancia cada 45 grados (diagonales NE, NW, SE, SW)
                    double angleDeg = Math.toDegrees(Math.atan2(dz, dx));
                    double normAngle = ((angleDeg % 90.0D) + 90.0D) % 90.0D;
                    boolean isDiagonalTower = Math.abs(normAngle - 45.0D) < 3.2D;

                    if (inGateOpening) {
                        // Arco de entrada de 7x6 bloques libre sobre la calzada estandarizada
                        setIfInside(level, chunkBox, x, this.baseY + 6, z, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
                        setIfInside(level, chunkBox, x, this.baseY + 7, z, Blocks.STONE_BRICKS.defaultBlockState());
                        if (dx == 0 || dz == 0) {
                            setIfInside(level, chunkBox, x, this.baseY + 8, z, Blocks.GOLD_BLOCK.defaultBlockState());
                        }
                        continue;
                    }

                    int wallHeight = isDiagonalTower ? 11 : (isGatePillar ? 9 : 7);
                    boolean isOuterRing = dist >= WALL_OUTER_RADIUS - 0.8D;
                    boolean isInnerRing = dist <= WALL_INNER_RADIUS + 0.9D;

                    for (int dy = 0; dy <= wallHeight; dy++) {
                        if (dy == wallHeight) {
                            if ((isOuterRing || isInnerRing) && (((x + z) & 1) == 0)) {
                                setIfInside(level, chunkBox, x, this.baseY + dy, z, Blocks.STONE_BRICK_SLAB.defaultBlockState());
                            }
                        } else if (dy == wallHeight - 1 && !isOuterRing && !isInnerRing) {
                            setIfInside(level, chunkBox, x, this.baseY + dy, z, Blocks.STONE_BRICKS.defaultBlockState());
                        } else if (isOuterRing || isInnerRing || dy < wallHeight - 1) {
                            BlockState block = (dy == 0 || isGatePillar || isDiagonalTower)
                                    ? Blocks.CHISELED_STONE_BRICKS.defaultBlockState()
                                    : Blocks.STONE_BRICKS.defaultBlockState();
                            setIfInside(level, chunkBox, x, this.baseY + dy, z, block);
                        }
                    }

                    if (isGatePillar && isOuterRing && (Math.abs(dx) == 4 || Math.abs(dz) == 4)) {
                        setIfInside(level, chunkBox, x, this.baseY + 3, z, Blocks.SHROOMLIGHT.defaultBlockState());
                        setIfInside(level, chunkBox, x, this.baseY + wallHeight + 1, z, Blocks.LANTERN.defaultBlockState());
                    }
                }
            }
        }
    }

    // =========================================================================
    // 3. CALZADA EXTERIOR SUR ("CAMINO DE VEGA") — PUNTO DE INICIO DEL JUGADOR
    // =========================================================================
    public static class CityApproachPiece extends StructurePiece {

        private final int baseY;
        private final int centerX;
        private final int centerZ;

        public CityApproachPiece(BoundingBox box, int baseY, int centerX, int centerZ) {
            super(ModStructures.CITY_APPROACH_PIECE.get(), 0, box);
            this.baseY = baseY;
            this.centerX = centerX;
            this.centerZ = centerZ;
        }

        public CityApproachPiece(CompoundTag tag) {
            super(ModStructures.CITY_APPROACH_PIECE.get(), tag);
            this.baseY = tag.getInt("BaseY");
            this.centerX = tag.getInt("CenterX");
            this.centerZ = tag.getInt("CenterZ");
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
            tag.putInt("BaseY", this.baseY);
            tag.putInt("CenterX", this.centerX);
            tag.putInt("CenterZ", this.centerZ);
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator,
                                RandomSource random, BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
            int startZ = this.centerZ + CITY_HALF_EXTENT;
            int endZ = this.centerZ + CITY_HALF_EXTENT + 24;
            int spawnZ = this.centerZ + SOUTH_SPAWN_OFFSET_Z;

            for (int z = startZ; z <= endZ; z++) {
                boolean nearSpawnCircle = Math.abs(z - spawnZ) <= 4;
                int halfW = nearSpawnCircle ? 5 : 4;
                for (int dx = -halfW; dx <= halfW; dx++) {
                    int x = this.centerX + dx;
                    if (x < chunkBox.minX() || x > chunkBox.maxX() || z < chunkBox.minZ() || z > chunkBox.maxZ()) {
                        continue;
                    }
                    clearColumnToSky(level, chunkBox, x, this.baseY, z);
                    boolean isCurb = Math.abs(dx) == halfW;
                    boolean isCenterSeal = nearSpawnCircle && Math.abs(dx) <= 1 && Math.abs(z - spawnZ) <= 1;
                    BlockState top = isCenterSeal ? Blocks.GOLD_BLOCK.defaultBlockState()
                            : (isCurb ? standardizedCurbBlock() : standardizedRoadBlock(x, z));
                    fillColumnFoundation(level, chunkBox, x, this.baseY - 1, z, top, Blocks.COBBLESTONE.defaultBlockState());
                }

                if ((z - startZ) % 6 == 0) {
                    placeLampPost(level, chunkBox, this.centerX - halfW, this.baseY, z, false);
                    placeLampPost(level, chunkBox, this.centerX + halfW, this.baseY, z, false);
                }
            }
        }
    }
}
