package com.pablo.tenseicraft.init;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.blocks.LifeFlowerCropBlock;
import com.pablo.tenseicraft.blocks.MagicAnvilBlock;
import com.pablo.tenseicraft.blocks.StatueBlock;
import com.pablo.tenseicraft.blocks.WantedPosterBlock;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.items.WantedPosterItem;
import com.pablo.tenseicraft.world.dimension.AbyssPortalBlock;
import com.pablo.tenseicraft.world.dimension.RiftMonolithBlock;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Function;
import java.util.function.Supplier;

public class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(TenseiCraftMod.MOD_ID);

    public static final DeferredBlock<RiftMonolithBlock> RIFT_MONOLITH = registerBlock("rift_monolith",
            () -> new RiftMonolithBlock(BlockBehaviour.Properties.of()
                    .sound(SoundType.DEEPSLATE)
                    .strength(4.0f, 1200.0f)
                    .lightLevel(state -> 12)
                    .requiresCorrectToolForDrops()),
            block -> new BlockItem(block, new Item.Properties().rarity(Rarity.EPIC)));

    public static final DeferredBlock<AbyssPortalBlock> ABYSS_PORTAL =
            BLOCKS.register("abyss_portal", AbyssPortalBlock::new);

    // Piedra del Abismo: Roca única de escala de grises/ceniza que compone todo el terreno del Abismo
    public static final DeferredBlock<Block> ABYSSAL_STONE = registerBlock("abyssal_stone",
            () -> new Block(BlockBehaviour.Properties.of()
                    .sound(SoundType.STONE)
                    .strength(2.2f, 6.0f)
                    .requiresCorrectToolForDrops()),
            block -> new BlockItem(block, new Item.Properties()));

    // Mineral de Voidsteel: Vetas luminosas violeta fluorescente incrustadas en la roca del Abismo
    public static final DeferredBlock<Block> VOIDSTEEL_ORE = registerBlock("voidsteel_ore",
            () -> new DropExperienceBlock(
                    UniformInt.of(3, 7),
                    BlockBehaviour.Properties.of()
                            .sound(SoundType.DEEPSLATE)
                            .strength(4.5f, 9.0f)
                            .lightLevel(state -> 11) // Bloque luminoso
                            .requiresCorrectToolForDrops()),
            block -> new BlockItem(block, new Item.Properties().rarity(Rarity.RARE)));

    // Estatuas decorativas de compañeros (caben en 1 bloque)
    public static final DeferredBlock<StatueBlock> BRAMBI_STATUE = registerBlock("brambi_statue",
            () -> new StatueBlock(
                    BlockBehaviour.Properties.of()
                            .sound(SoundType.STONE)
                            .strength(1.5f, 6.0f)
                            .noOcclusion(),
                    () -> SoundEvents.CHERRY_LEAVES_BREAK,
                    () -> ParticleTypes.CHERRY_LEAVES),
            block -> new BlockItem(block, new Item.Properties().rarity(Rarity.RARE)));

    public static final DeferredBlock<StatueBlock> STARRY_STATUE = registerBlock("starry_statue",
            () -> new StatueBlock(
                    BlockBehaviour.Properties.of()
                            .sound(SoundType.STONE)
                            .strength(1.5f, 6.0f)
                            .noOcclusion(),
                    () -> SoundEvents.AMETHYST_BLOCK_CHIME,
                    () -> ParticleTypes.ENCHANT),
            block -> new BlockItem(block, new Item.Properties().rarity(Rarity.RARE)));

    public static final DeferredBlock<StatueBlock> CHUBBY_STATUE = registerBlock("chubby_statue",
            () -> new StatueBlock(
                    BlockBehaviour.Properties.of()
                            .sound(SoundType.STONE)
                            .strength(1.5f, 6.0f)
                            .noOcclusion(),
                    () -> SoundEvents.AMETHYST_BLOCK_CHIME,
                    () -> ParticleTypes.ELECTRIC_SPARK),
            block -> new BlockItem(block, new Item.Properties().rarity(Rarity.RARE)));

    // Cultivo de la Flor de la Vida (Semillas de Vida -> Flor Arcoíris -> Pétalos Arcoíris)
    public static final DeferredBlock<LifeFlowerCropBlock> LIFE_FLOWER_CROP =
            BLOCKS.register("life_flower_crop",
                    () -> new LifeFlowerCropBlock(
                            BlockBehaviour.Properties.ofFullCopy(Blocks.WHEAT)
                                    .lightLevel(state -> state.getValue(LifeFlowerCropBlock.AGE) == 7 ? 7 : 0)));

    // Yunque Mágico (vendido por Megu al superar su habilidad de herrera)
    public static final DeferredBlock<MagicAnvilBlock> MAGIC_ANVIL = registerBlock("magic_anvil",
            () -> new MagicAnvilBlock(
                    BlockBehaviour.Properties.of()
                            .sound(SoundType.ANVIL)
                            .strength(5.0f, 1200.0f)
                            .lightLevel(state -> 7)
                            .requiresCorrectToolForDrops()),
            block -> new BlockItem(block, new Item.Properties().rarity(Rarity.EPIC)));

    // Cartel de Se Busca (único por jugador, colocable en muros)
    public static final DeferredBlock<WantedPosterBlock> WANTED_POSTER = registerBlock("wanted_poster",
            WantedPosterBlock::new,
            WantedPosterItem::new);

    // Altar Divino (centro de los Santuarios de los Dioses; indestructible)
    public static final DeferredBlock<com.pablo.tenseicraft.blocks.DivineAltarBlock> DIVINE_ALTAR = registerBlock("divine_altar",
            () -> new com.pablo.tenseicraft.blocks.DivineAltarBlock(
                    BlockBehaviour.Properties.of()
                            .sound(SoundType.STONE)
                            .strength(-1.0f, 3600000.0f)
                            .noLootTable()
                            .lightLevel(state -> 12)),
            block -> new BlockItem(block, new Item.Properties().rarity(Rarity.EPIC)));

    // Estación de trabajo: Generador Básico de Piedra (BlockItem registrado en ModItems)
    public static final DeferredBlock<Block> BASIC_STONE_GENERATOR = BLOCKS.register("basic_stone_generator",
            () -> new com.pablo.tenseicraft.blocks.BasicStoneGeneratorBlock(
                    BlockBehaviour.Properties.of()
                            .sound(SoundType.STONE)
                            .strength(2.5f, 9.0f)
                            .noOcclusion()
                            .lightLevel(state -> state.getValue(com.pablo.tenseicraft.blocks.BasicStoneGeneratorBlock.PROGRESS) > 0 ? 5 : 2)));

    // Puerta Monumental de las Catacumbas de Vega (indestructible; BlockItem registrado en ModItems)
    public static final DeferredBlock<com.pablo.tenseicraft.blocks.CatacombDoorBlock> CATACOMB_DOOR = BLOCKS.register("catacomb_door",
            () -> new com.pablo.tenseicraft.blocks.CatacombDoorBlock(
                    BlockBehaviour.Properties.of()
                            .sound(SoundType.DEEPSLATE_BRICKS)
                            .strength(-1.0f, 3600000.0f)
                            .noLootTable()
                            .noOcclusion()
                            .lightLevel(state -> 6)));

    // Estación de trabajo: Generador Básico de Madera (BlockItem registrado en ModItems)
    public static final DeferredBlock<com.pablo.tenseicraft.blocks.BasicWoodGeneratorBlock> BASIC_WOOD_GENERATOR = BLOCKS.register("basic_wood_generator",
            () -> new com.pablo.tenseicraft.blocks.BasicWoodGeneratorBlock(
                    BlockBehaviour.Properties.of()
                            .sound(SoundType.WOOD)
                            .strength(2.5f, 9.0f)
                            .noOcclusion()
                            .lightLevel(state -> state.getValue(com.pablo.tenseicraft.blocks.BasicWoodGeneratorBlock.PROGRESS) > 0 ? 5 : 2)));

    // Red de Energía del Vacío (EV/s) — BlockItems registrados en ModItems
    public static final DeferredBlock<com.pablo.tenseicraft.blocks.VoidEnergyGeneratorBlock> VOID_ENERGY_GENERATOR = BLOCKS.register("void_energy_generator",
            () -> new com.pablo.tenseicraft.blocks.VoidEnergyGeneratorBlock(
                    BlockBehaviour.Properties.of()
                            .sound(SoundType.METAL)
                            .strength(3.5f, 12.0f)
                            .requiresCorrectToolForDrops()
                            .lightLevel(state -> state.getValue(com.pablo.tenseicraft.blocks.VoidEnergyGeneratorBlock.LIT) ? 12 : 2)));

    public static final DeferredBlock<com.pablo.tenseicraft.blocks.VoidCableBlock> VOID_CABLE = BLOCKS.register("void_cable",
            () -> new com.pablo.tenseicraft.blocks.VoidCableBlock(
                    BlockBehaviour.Properties.of()
                            .sound(SoundType.COPPER)
                            .strength(1.2f, 4.0f)
                            .noOcclusion()
                            .lightLevel(state -> 3)));

    public static final DeferredBlock<com.pablo.tenseicraft.blocks.VoidConnectorBlock> VOID_CONNECTOR = BLOCKS.register("void_connector",
            () -> new com.pablo.tenseicraft.blocks.VoidConnectorBlock(
                    BlockBehaviour.Properties.of()
                            .sound(SoundType.AMETHYST)
                            .strength(2.0f, 8.0f)
                            .noOcclusion()
                            .lightLevel(state -> 7)));

    public static final DeferredBlock<com.pablo.tenseicraft.blocks.VoidResistorBlock> VOID_RESISTOR = BLOCKS.register("void_resistor",
            () -> new com.pablo.tenseicraft.blocks.VoidResistorBlock(
                    BlockBehaviour.Properties.of()
                            .sound(SoundType.METAL)
                            .strength(2.2f, 8.0f)
                            .noOcclusion()
                            .lightLevel(state -> 4)));

    // Bloque sólido de Voidsteel (9 lingotes) y Computadora de Base (monitoreo 10 bloques a la redonda)
    public static final DeferredBlock<Block> VOIDSTEEL_BLOCK = BLOCKS.register("voidsteel_block",
            () -> new Block(BlockBehaviour.Properties.of()
                    .sound(SoundType.NETHERITE_BLOCK)
                    .strength(6.0f, 1200.0f)
                    .requiresCorrectToolForDrops()
                    .lightLevel(state -> 7)));

    public static final DeferredBlock<com.pablo.tenseicraft.blocks.BaseComputerBlock> BASE_COMPUTER = BLOCKS.register("base_computer",
            () -> new com.pablo.tenseicraft.blocks.BaseComputerBlock(
                    BlockBehaviour.Properties.of()
                            .sound(SoundType.WOOD)
                            .strength(2.8f, 10.0f)
                            .noOcclusion()
                            .lightLevel(state -> 9)));

    // Gate Rojo de Historia (Acto 2 -> Acto 3 WIP, aparece en el Osario al derrotar al Soberano)
    public static final DeferredBlock<com.pablo.tenseicraft.blocks.StoryRedGateBlock> STORY_RED_GATE = BLOCKS.register("story_red_gate",
            () -> new com.pablo.tenseicraft.blocks.StoryRedGateBlock(
                    BlockBehaviour.Properties.of()
                            .sound(SoundType.GLASS)
                            .strength(-1.0f, 3600000.0f)
                            .noCollission()
                            .noLootTable()
                            .noOcclusion()
                            .lightLevel(state -> 15)));

    private static <T extends Block> DeferredBlock<T> registerBlock(String name, Supplier<T> blockSupplier, Function<T, BlockItem> itemFactory) {
        DeferredBlock<T> block = BLOCKS.register(name, blockSupplier);
        ModItems.ITEMS.register(name, () -> itemFactory.apply(block.get()));
        return block;
    }
}
