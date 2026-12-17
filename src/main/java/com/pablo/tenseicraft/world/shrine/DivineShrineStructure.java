package com.pablo.tenseicraft.world.shrine;

import com.mojang.serialization.MapCodec;
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.GreekGod;
import com.pablo.tenseicraft.world.city.ModStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

/**
 * Santuario Divino: pequeño templo circular dedicado a uno de los 12 dioses (elegido por la posición).
 * Solo se genera en terreno seco y razonablemente plano.
 */
public class DivineShrineStructure extends Structure {

    public static final MapCodec<DivineShrineStructure> CODEC = simpleCodec(DivineShrineStructure::new);

    public static final TagKey<Structure> SHRINES_TAG = TagKey.create(Registries.STRUCTURE,
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "divine_shrines"));

    public DivineShrineStructure(StructureSettings settings) {
        super(settings);
    }

    /** Dios del santuario de un chunk (determinista). */
    public static GreekGod godForChunk(long seed, int chunkX, int chunkZ) {
        long h = seed ^ (chunkX * 0x9E3779B97F4A7C15L) ^ (chunkZ * 0xC2B2AE3D27D4EB4FL);
        h ^= (h >>> 33);
        h *= 0xFF51AFD7ED558CCDL;
        h ^= (h >>> 33);
        GreekGod[] all = GreekGod.values();
        return all[(int) Math.floorMod(h, (long) all.length)];
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        ChunkPos chunk = context.chunkPos();
        int cx = chunk.getMiddleBlockX();
        int cz = chunk.getMiddleBlockZ();
        int sea = context.chunkGenerator().getSeaLevel();

        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        int[][] samples = {{0, 0}, {-6, -6}, {6, -6}, {-6, 6}, {6, 6}};
        for (int[] o : samples) {
            int surface = context.chunkGenerator().getBaseHeight(cx + o[0], cz + o[1],
                    Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());
            int floor = context.chunkGenerator().getBaseHeight(cx + o[0], cz + o[1],
                    Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState());
            if (floor < surface - 1 || surface <= sea) {
                return Optional.empty(); // agua
            }
            min = Math.min(min, surface);
            max = Math.max(max, surface);
        }
        if (max - min > 6 || max > 170) {
            return Optional.empty();
        }

        int baseY = context.chunkGenerator().getBaseHeight(cx, cz,
                Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());
        GreekGod god = godForChunk(context.seed(), chunk.x, chunk.z);
        BlockPos origin = new BlockPos(cx, baseY, cz);
        return Optional.of(new GenerationStub(origin, builder -> builder.addPiece(new DivineShrinePiece(
                new BoundingBox(cx - 8, baseY - 8, cz - 8, cx + 8, baseY + 11, cz + 8),
                cx, baseY, cz, god.ordinal()))));
    }

    @Override
    public StructureType<?> type() {
        return ModStructures.DIVINE_SHRINE.get();
    }
}
