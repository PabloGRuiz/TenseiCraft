package com.pablo.tenseicraft.mixin;

import com.pablo.tenseicraft.world.altair.CityZones;
import com.pablo.tenseicraft.world.city.CapitalCityPlacement;
import com.pablo.tenseicraft.world.city.CapitalCityStructure;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Impide que otras estructuras (especialmente de otros mods como Iron's Spells) se generen dentro de la
 * zona reservada de Ciudad Vega, de Altair, de Polaris o de las aldeas remotas del Overworld.
 */
@Mixin(ChunkGenerator.class)
public abstract class ChunkGeneratorMixin {

    @Inject(method = "tryGenerateStructure", at = @At("HEAD"), cancellable = true)
    private void tenseicraft$protectCapitalCityFromOtherStructures(
            StructureSet.StructureSelectionEntry entry,
            StructureManager structureManager,
            RegistryAccess registryAccess,
            RandomState randomState,
            StructureTemplateManager templateManager,
            long seed,
            ChunkAccess chunk,
            ChunkPos chunkPos,
            SectionPos sectionPos,
            CallbackInfoReturnable<Boolean> cir
    ) {
        if (entry.structure().value() instanceof CapitalCityStructure) {
            return;
        }

        LevelAccessor lvl = ((StructureManagerAccessor) structureManager).tenseicraft$getLevel();
        ServerLevel serverLevel = null;
        if (lvl instanceof ServerLevel sl) {
            serverLevel = sl;
        } else if (lvl instanceof WorldGenRegion wgr) {
            serverLevel = wgr.getLevel();
        }
        if (serverLevel == null || !serverLevel.dimension().equals(Level.OVERWORLD)) {
            return;
        }

        if (CapitalCityPlacement.isProtectedCityChunk(seed, chunkPos.x, chunkPos.z)) {
            cir.setReturnValue(false);
            return;
        }
        // Altair, Polaris y las aldeas remotas: sus llanos se aplanan después, otras estructuras quedarían flotando
        if (CityZones.isInsideAnyZone(serverLevel, chunkPos.getMiddleBlockX(), chunkPos.getMiddleBlockZ(), 16)) {
            cir.setReturnValue(false);
        }
    }
}
