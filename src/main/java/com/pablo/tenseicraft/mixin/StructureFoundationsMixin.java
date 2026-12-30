package com.pablo.tenseicraft.mixin;

import com.pablo.tenseicraft.world.StructureFoundations;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tras colocar las piezas de una estructura en un chunk, rellena con cimientos los huecos de aire bajo su base
 * (casas en ladera de CTOV, vanilla u otros mods). Ver {@link StructureFoundations}.
 */
@Mixin(StructureStart.class)
public abstract class StructureFoundationsMixin {

    @Inject(method = "placeInChunk", at = @At("RETURN"))
    private void tenseicraft$addFoundations(
            WorldGenLevel level,
            StructureManager structureManager,
            ChunkGenerator generator,
            RandomSource random,
            BoundingBox chunkBox,
            ChunkPos chunkPos,
            CallbackInfo ci
    ) {
        StructureFoundations.apply((StructureStart) (Object) this, level, chunkBox);
    }
}
