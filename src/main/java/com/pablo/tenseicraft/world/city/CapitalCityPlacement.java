package com.pablo.tenseicraft.world.city;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Vec3i;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;

import java.util.Optional;

/**
 * Coloca SIEMPRE la Ciudad Capital Inicial en el chunk (0, 0) del Overworld
 * y permite generar con rara probabilidad otras Súper Ciudades alejadas en el mundo.
 */
public class CapitalCityPlacement extends StructurePlacement {

    public static final MapCodec<CapitalCityPlacement> CODEC = RecordCodecBuilder.mapCodec(instance ->
            placementCodec(instance).and(instance.group(
                    ExtraCodecs.POSITIVE_INT.fieldOf("spacing").forGetter(p -> p.spacing),
                    ExtraCodecs.NON_NEGATIVE_INT.fieldOf("separation").forGetter(p -> p.separation)
            )).apply(instance, CapitalCityPlacement::new)
    );

    public static final int DEFAULT_SPACING = 96;
    public static final int DEFAULT_SEPARATION = 64;
    public static final int DEFAULT_SALT = 71930421;
    public static final int PROTECTION_RADIUS_CHUNKS = 14;
    public static final int SEARCH_STEP_CHUNKS = 8;
    /** Con Lithosphere los biomas son mucho más grandes: se busca pradera hasta ~4000 bloques del origen. */
    public static final int SEARCH_MAX_RADIUS_CHUNKS = 256;

    private final int spacing;
    private final int separation;

    public CapitalCityPlacement(
            Vec3i locateOffset,
            FrequencyReductionMethod frequencyReductionMethod,
            float frequency,
            int salt,
            Optional<ExclusionZone> exclusionZone,
            int spacing,
            int separation
    ) {
        super(locateOffset, frequencyReductionMethod, frequency, salt, exclusionZone);
        this.spacing = Math.max(16, spacing);
        this.separation = Math.min(this.spacing - 1, Math.max(0, separation));
    }

    @Override
    protected boolean isPlacementChunk(ChunkGeneratorStructureState state, int chunkX, int chunkZ) {
        // De momento solo existe UNA única Ciudad Vega en todo el mundo.
        // Habilitamos la cuadrícula de búsqueda en praderas cerca del origen; CapitalCityStructure
        // elige determinísticamente por semilla el ÚNICO chunk válido en pradera y descarta el resto.
        if (Math.abs(chunkX) <= SEARCH_MAX_RADIUS_CHUNKS && Math.abs(chunkZ) <= SEARCH_MAX_RADIUS_CHUNKS) {
            return Math.floorMod(chunkX, SEARCH_STEP_CHUNKS) == 0
                    && Math.floorMod(chunkZ, SEARCH_STEP_CHUNKS) == 0;
        }
        return false;
    }

    /**
     * Determina si un chunk pertenece a la zona protegida de Ciudad Vega,
     * para impedir que otras estructuras (por ejemplo ISB, aldeas o mazmorras) se generen encima y la destruyan.
     */
    public static boolean isProtectedCityChunk(long seed, int chunkX, int chunkZ) {
        ChunkPos vegaChunk = CapitalCityStructure.getCachedUniqueVegaChunk(seed);
        if (vegaChunk != null) {
            return Math.abs(chunkX - vegaChunk.x) <= PROTECTION_RADIUS_CHUNKS
                    && Math.abs(chunkZ - vegaChunk.z) <= PROTECTION_RADIUS_CHUNKS;
        }
        return chunkX >= -PROTECTION_RADIUS_CHUNKS && chunkX <= PROTECTION_RADIUS_CHUNKS
                && chunkZ >= -PROTECTION_RADIUS_CHUNKS && chunkZ <= PROTECTION_RADIUS_CHUNKS + 1;
    }

    @Override
    public StructurePlacementType<?> type() {
        return ModStructures.CAPITAL_CITY_PLACEMENT.get();
    }
}
