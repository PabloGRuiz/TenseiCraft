package com.pablo.tenseicraft.world.city;

import com.pablo.tenseicraft.TenseiCraftMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Registra tipos de estructuras, piezas y emplazamientos personalizados para las Ciudades Capitales.
 */
public final class ModStructures {

    public static final DeferredRegister<StructureType<?>> STRUCTURE_TYPES =
            DeferredRegister.create(Registries.STRUCTURE_TYPE, TenseiCraftMod.MOD_ID);

    public static final DeferredRegister<StructurePieceType> STRUCTURE_PIECES =
            DeferredRegister.create(Registries.STRUCTURE_PIECE, TenseiCraftMod.MOD_ID);

    public static final DeferredRegister<StructurePlacementType<?>> STRUCTURE_PLACEMENTS =
            DeferredRegister.create(Registries.STRUCTURE_PLACEMENT, TenseiCraftMod.MOD_ID);

    public static final DeferredHolder<StructureType<?>, StructureType<CapitalCityStructure>> CAPITAL_CITY =
            STRUCTURE_TYPES.register("capital_city", () -> () -> CapitalCityStructure.CODEC);

    public static final DeferredHolder<StructurePlacementType<?>, StructurePlacementType<CapitalCityPlacement>> CAPITAL_CITY_PLACEMENT =
            STRUCTURE_PLACEMENTS.register("capital_city_placement", () -> () -> CapitalCityPlacement.CODEC);

    public static final DeferredHolder<StructurePieceType, StructurePieceType> CITY_PLOT_PIECE =
            STRUCTURE_PIECES.register("city_plot",
                    () -> (StructurePieceType.ContextlessType) CapitalCityPieces.CityPlotPiece::new);

    public static final DeferredHolder<StructurePieceType, StructurePieceType> CITY_WALL_PIECE =
            STRUCTURE_PIECES.register("city_wall",
                    () -> (StructurePieceType.ContextlessType) CapitalCityPieces.CityWallPiece::new);

    public static final DeferredHolder<StructurePieceType, StructurePieceType> CITY_APPROACH_PIECE =
            STRUCTURE_PIECES.register("city_approach",
                    () -> (StructurePieceType.ContextlessType) CapitalCityPieces.CityApproachPiece::new);

    // Santuarios Divinos (Sprint 4)
    public static final DeferredHolder<StructureType<?>, StructureType<com.pablo.tenseicraft.world.shrine.DivineShrineStructure>> DIVINE_SHRINE =
            STRUCTURE_TYPES.register("divine_shrine", () -> () -> com.pablo.tenseicraft.world.shrine.DivineShrineStructure.CODEC);

    public static final DeferredHolder<StructurePieceType, StructurePieceType> DIVINE_SHRINE_PIECE =
            STRUCTURE_PIECES.register("divine_shrine",
                    () -> (StructurePieceType.ContextlessType) com.pablo.tenseicraft.world.shrine.DivineShrinePiece::new);

    private ModStructures() {}

    public static void register(IEventBus modEventBus) {
        STRUCTURE_TYPES.register(modEventBus);
        STRUCTURE_PIECES.register(modEventBus);
        STRUCTURE_PLACEMENTS.register(modEventBus);
    }
}
