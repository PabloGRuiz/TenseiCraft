package com.pablo.tenseicraft.world.city;

import com.mojang.serialization.MapCodec;
import com.pablo.tenseicraft.TenseiCraftMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Ciudad Vega: ciudad circular amurallada única en bioma de Pradera (#tenseicraft:plains_city),
 * construida alrededor de un gran Bosque Central con caminos estandarizados y parcelas vacías para el jugador.
 */
public class CapitalCityStructure extends Structure {

    public static final MapCodec<CapitalCityStructure> CODEC = simpleCodec(CapitalCityStructure::new);

    public static final TagKey<Biome> PLAINS_CITY_BIOME_TAG = TagKey.create(
            Registries.BIOME,
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "plains_city")
    );

    private static final Map<Long, ChunkPos> UNIQUE_VEGA_CHUNK_BY_SEED = new ConcurrentHashMap<>();

    public CapitalCityStructure(StructureSettings settings) {
        super(settings);
    }

    public static ChunkPos getCachedUniqueVegaChunk(long seed) {
        return UNIQUE_VEGA_CHUNK_BY_SEED.get(seed);
    }

    /**
     * Resuelve el ÚNICO chunk exacto de Ciudad Vega desde un ServerLevel (usado por CapitalCityManager para spawn y NPCs).
     * Garantiza coincidencia 100% exacta con el worldgen sin depender de ChunkGenerator.findNearestMapStructure.
     */
    public static ChunkPos resolveUniqueVegaChunk(ServerLevel overworld) {
        return findUniqueVegaChunk(
                overworld.getSeed(),
                overworld.getChunkSource().getGenerator().getBiomeSource(),
                overworld.getChunkSource().randomState().sampler(),
                biome -> biome.is(PLAINS_CITY_BIOME_TAG)
        );
    }

    /**
     * Determina de forma 100% determinística por semilla el ÚNICO chunk de Ciudad Vega en todo el mundo,
     * buscando en espiral desde (0, 0) el primer candidato en bioma de Pradera (#tenseicraft:plains_city).
     */
    private static ChunkPos resolveUniqueVegaChunk(GenerationContext context) {
        return findUniqueVegaChunk(
                context.seed(),
                context.chunkGenerator().getBiomeSource(),
                context.randomState().sampler(),
                context.validBiome()
        );
    }

    private static ChunkPos findUniqueVegaChunk(long seed, BiomeSource biomeSource, Climate.Sampler sampler,
                                                Predicate<Holder<Biome>> ignoredStructureBiomes) {
        // Siempre el mismo criterio (pradera), venga la llamada del worldgen o del servidor: el resultado debe coincidir
        return UNIQUE_VEGA_CHUNK_BY_SEED.computeIfAbsent(seed, s -> {
            // 1) Pradera rodeada de tierra firme; 2) cualquier tierra firme llana; 3) el origen
            ChunkPos found = spiralSearch(biomeSource, sampler, biome -> biome.is(PLAINS_CITY_BIOME_TAG));
            if (found == null) {
                found = spiralSearch(biomeSource, sampler, biome -> !biome.is(BiomeTags.IS_MOUNTAIN)
                        && !biome.is(BiomeTags.IS_BEACH) && !biome.is(BiomeTags.IS_BADLANDS));
            }
            if (found == null) {
                TenseiCraftMod.LOGGER.warn("[Vega] No se encontró tierra firme cerca del origen: Vega se levanta en (0, 0)");
                found = new ChunkPos(0, 0);
            }
            return found;
        });
    }

    private static ChunkPos spiralSearch(BiomeSource biomeSource, Climate.Sampler sampler, Predicate<Holder<Biome>> wanted) {
        int step = CapitalCityPlacement.SEARCH_STEP_CHUNKS;
        int maxRing = CapitalCityPlacement.SEARCH_MAX_RADIUS_CHUNKS / step;
        for (int ring = 0; ring <= maxRing; ring++) {
            for (int ix = -ring; ix <= ring; ix++) {
                for (int iz = -ring; iz <= ring; iz++) {
                    if (Math.max(Math.abs(ix), Math.abs(iz)) != ring) continue;
                    int cx = ix * step;
                    int cz = iz * step;
                    int bx = (cx << 4) + 8;
                    int bz = (cz << 4) + 8;

                    Holder<Biome> centerBiome = biomeSource.getNoiseBiome(
                            QuartPos.fromBlock(bx), QuartPos.fromBlock(68), QuartPos.fromBlock(bz), sampler);
                    if (!isValidPlainsCityBiome(wanted, centerBiome)) continue;

                    // Al menos 3 de 4 puntos alrededor deben ser tierra firme (nada de islotes diminutos)
                    int validSurrounding = 0;
                    int[][] checks = {{-64, 0}, {64, 0}, {0, -64}, {0, 64}};
                    for (int[] off : checks) {
                        Holder<Biome> nb = biomeSource.getNoiseBiome(
                                QuartPos.fromBlock(bx + off[0]), QuartPos.fromBlock(68), QuartPos.fromBlock(bz + off[1]), sampler);
                        if (!nb.is(BiomeTags.IS_OCEAN) && !nb.is(BiomeTags.IS_DEEP_OCEAN)) validSurrounding++;
                    }
                    if (validSurrounding >= 3) return new ChunkPos(cx, cz);
                }
            }
        }
        return null;
    }

    private static boolean isValidPlainsCityBiome(Predicate<Holder<Biome>> validBiomePredicate, Holder<Biome> biome) {
        return validBiomePredicate.test(biome)
                && !biome.is(BiomeTags.IS_OCEAN)
                && !biome.is(BiomeTags.IS_DEEP_OCEAN)
                && !biome.is(BiomeTags.IS_RIVER);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        ChunkPos chunkPos = context.chunkPos();
        ChunkPos uniqueVega = resolveUniqueVegaChunk(context);
        if (!chunkPos.equals(uniqueVega)) {
            return Optional.empty();
        }

        int centerX = chunkPos.getMiddleBlockX();
        int centerZ = chunkPos.getMiddleBlockZ();
        int seaLevel = context.chunkGenerator().getSeaLevel();

        int centerSurface = context.chunkGenerator().getBaseHeight(
                centerX, centerZ, Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());

        // Muestreo de alturas alrededor del centro para suavizar la plataforma circular de la ciudad
        int sampleSum = Math.max(seaLevel + 2, Math.min(96, centerSurface));
        int sampleCount = 1;
        int[][] offsets = {{-64, 0}, {64, 0}, {0, -64}, {0, 64}};
        for (int[] off : offsets) {
            int h = context.chunkGenerator().getBaseHeight(
                    centerX + off[0], centerZ + off[1],
                    Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());
            if (h >= seaLevel - 4 && h <= 112) {
                sampleSum += h;
                sampleCount++;
            }
        }
        // Mundos nuevos: Vega se levanta sobre la Isla Grande, siempre llana y a la misma altura
        int baseY = com.pablo.tenseicraft.world.island.VegaIsland.isEnabled(context.seed())
                ? com.pablo.tenseicraft.world.island.VegaIsland.baseY(seaLevel)
                : Math.max(seaLevel + 2, Math.min(96, Math.round((float) sampleSum / sampleCount)));
        BlockPos origin = new BlockPos(centerX, baseY, centerZ);

        return Optional.of(new GenerationStub(origin, builder -> generatePieces(builder, context, centerX, baseY, centerZ, true)));
    }

    private void generatePieces(StructurePiecesBuilder builder, GenerationContext context,
                                int centerX, int baseY, int centerZ, boolean isInitialCapital) {
        WorldgenRandom rand = new WorldgenRandom(new LegacyRandomSource(context.seed() ^ (centerX * 341873128712L + centerZ * 132897987541L)));
        CapitalCityPieces.assembleCity(builder, rand, centerX, baseY, centerZ, isInitialCapital);
    }

    @Override
    public StructureType<?> type() {
        return ModStructures.CAPITAL_CITY.get();
    }
}
