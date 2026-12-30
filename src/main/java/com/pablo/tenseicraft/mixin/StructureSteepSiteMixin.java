package com.pablo.tenseicraft.mixin;

import com.pablo.tenseicraft.world.StructureFoundations;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Predicate;

/**
 * Descarta las estructuras de superficie del Overworld que caerían sobre un desnivel extremo (acantilados de
 * Lithosphere). El resto se apoya en cimientos ({@link StructureFoundations}).
 */
@Mixin(Structure.class)
public abstract class StructureSteepSiteMixin {

    @Inject(method = "generate", at = @At("RETURN"), cancellable = true)
    private void tenseicraft$rejectSteepSites(
            RegistryAccess registryAccess,
            ChunkGenerator generator,
            BiomeSource biomeSource,
            RandomState randomState,
            StructureTemplateManager templateManager,
            long seed,
            ChunkPos chunkPos,
            int references,
            LevelHeightAccessor heightAccessor,
            Predicate<Holder<Biome>> validBiome,
            CallbackInfoReturnable<StructureStart> cir
    ) {
        StructureStart start = cir.getReturnValue();
        if (start == null || !start.isValid()) return;
        if (StructureFoundations.isTooSteep((Structure) (Object) this, start, generator, randomState, heightAccessor, registryAccess)) {
            cir.setReturnValue(StructureStart.INVALID_START);
        }
    }
}
