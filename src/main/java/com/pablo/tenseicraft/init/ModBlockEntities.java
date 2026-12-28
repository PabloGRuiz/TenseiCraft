package com.pablo.tenseicraft.init;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.blocks.WantedPosterBlockEntity;
import com.pablo.tenseicraft.energy.BasicWoodGeneratorBlockEntity;
import com.pablo.tenseicraft.energy.VoidConnectorBlockEntity;
import com.pablo.tenseicraft.energy.VoidGeneratorBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public class ModBlockEntities {

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, TenseiCraftMod.MOD_ID);

    public static final Supplier<BlockEntityType<WantedPosterBlockEntity>> WANTED_POSTER =
            BLOCK_ENTITIES.register("wanted_poster",
                    () -> BlockEntityType.Builder.of(
                            WantedPosterBlockEntity::new,
                            ModBlocks.WANTED_POSTER.get()
                    ).build(null));

    // ===== Energía del Vacío (EV/s) =====
    public static final Supplier<BlockEntityType<VoidGeneratorBlockEntity>> VOID_GENERATOR_BE =
            BLOCK_ENTITIES.register("void_energy_generator",
                    () -> BlockEntityType.Builder.of(VoidGeneratorBlockEntity::new, ModBlocks.VOID_ENERGY_GENERATOR.get()).build(null));

    public static final Supplier<BlockEntityType<VoidConnectorBlockEntity>> VOID_CONNECTOR_BE =
            BLOCK_ENTITIES.register("void_connector",
                    () -> BlockEntityType.Builder.of(VoidConnectorBlockEntity::new, ModBlocks.VOID_CONNECTOR.get()).build(null));

    public static final Supplier<BlockEntityType<BasicWoodGeneratorBlockEntity>> BASIC_WOOD_GENERATOR_BE =
            BLOCK_ENTITIES.register("basic_wood_generator",
                    () -> BlockEntityType.Builder.of(BasicWoodGeneratorBlockEntity::new, ModBlocks.BASIC_WOOD_GENERATOR.get()).build(null));
}
