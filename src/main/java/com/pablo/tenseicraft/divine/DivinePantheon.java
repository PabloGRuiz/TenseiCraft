package com.pablo.tenseicraft.divine;

import com.pablo.tenseicraft.data.GreekGod;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Tablas fijas del Panteón: relaciones entre dioses (aliados y rivales, según el mito),
 * estilo de construcción de cada santuario y ofrendas que pide cada dios.
 */
public final class DivinePantheon {

    private DivinePantheon() {}

    public enum Relation { SELF, ALLY, RIVAL, NEUTRAL }

    private static final Map<GreekGod, List<GreekGod>> ALLIES = new EnumMap<>(GreekGod.class);
    private static final Map<GreekGod, List<GreekGod>> RIVALS = new EnumMap<>(GreekGod.class);

    static {
        ally(GreekGod.ZEUS, GreekGod.ATHENA, GreekGod.HERMES);
        rival(GreekGod.ZEUS, GreekGod.HADES, GreekGod.POSEIDON);

        ally(GreekGod.HADES, GreekGod.HERMES);
        rival(GreekGod.HADES, GreekGod.ZEUS, GreekGod.DEMETER);

        ally(GreekGod.POSEIDON, GreekGod.APOLLO, GreekGod.HEPHAESTUS);
        rival(GreekGod.POSEIDON, GreekGod.ATHENA, GreekGod.ZEUS);

        ally(GreekGod.ARES, GreekGod.APHRODITE);
        rival(GreekGod.ARES, GreekGod.ATHENA, GreekGod.HEPHAESTUS);

        ally(GreekGod.ATHENA, GreekGod.ZEUS, GreekGod.HEPHAESTUS);
        rival(GreekGod.ATHENA, GreekGod.ARES, GreekGod.POSEIDON);

        ally(GreekGod.APOLLO, GreekGod.ARTEMIS, GreekGod.HERMES);
        rival(GreekGod.APOLLO, GreekGod.DIONYSUS, GreekGod.APHRODITE);

        ally(GreekGod.ARTEMIS, GreekGod.APOLLO, GreekGod.DEMETER);
        rival(GreekGod.ARTEMIS, GreekGod.APHRODITE, GreekGod.DIONYSUS);

        ally(GreekGod.HERMES, GreekGod.ZEUS, GreekGod.APOLLO, GreekGod.HADES);
        rival(GreekGod.HERMES, GreekGod.ARES);

        ally(GreekGod.HEPHAESTUS, GreekGod.ATHENA, GreekGod.DIONYSUS);
        rival(GreekGod.HEPHAESTUS, GreekGod.ARES, GreekGod.APHRODITE);

        ally(GreekGod.APHRODITE, GreekGod.ARES, GreekGod.DIONYSUS);
        rival(GreekGod.APHRODITE, GreekGod.ARTEMIS, GreekGod.ATHENA);

        ally(GreekGod.DIONYSUS, GreekGod.DEMETER, GreekGod.HEPHAESTUS, GreekGod.APHRODITE);
        rival(GreekGod.DIONYSUS, GreekGod.APOLLO, GreekGod.ARTEMIS);

        ally(GreekGod.DEMETER, GreekGod.DIONYSUS, GreekGod.ARTEMIS);
        rival(GreekGod.DEMETER, GreekGod.HADES, GreekGod.POSEIDON);
    }

    private static void ally(GreekGod god, GreekGod... others) {
        ALLIES.put(god, List.of(others));
    }

    private static void rival(GreekGod god, GreekGod... others) {
        RIVALS.put(god, List.of(others));
    }

    public static List<GreekGod> alliesOf(GreekGod god) {
        return god == null ? List.of() : ALLIES.getOrDefault(god, List.of());
    }

    public static List<GreekGod> rivalsOf(GreekGod god) {
        return god == null ? List.of() : RIVALS.getOrDefault(god, List.of());
    }

    public static Relation relation(GreekGod patron, GreekGod other) {
        if (patron == null || other == null) return Relation.NEUTRAL;
        if (patron == other) return Relation.SELF;
        if (alliesOf(patron).contains(other)) return Relation.ALLY;
        if (rivalsOf(patron).contains(other)) return Relation.RIVAL;
        return Relation.NEUTRAL;
    }

    // ------------------------------------------------------------------ Estilo de santuarios y arenas

    /** Bloques con los que se construye un santuario (y la arena de su Prueba Divina). */
    public record Palette(BlockState floor, BlockState floorAlt, BlockState rim, BlockState pillar,
                          BlockState cap, BlockState light, BlockState deco, BlockState foundation) {}

    private static BlockState s(net.minecraft.world.level.block.Block b) {
        return b.defaultBlockState();
    }

    public static Palette palette(GreekGod god) {
        return switch (god) {
            case ZEUS -> new Palette(s(Blocks.QUARTZ_BRICKS), s(Blocks.SMOOTH_QUARTZ), s(Blocks.CHISELED_QUARTZ_BLOCK),
                    s(Blocks.QUARTZ_PILLAR), s(Blocks.CHISELED_QUARTZ_BLOCK), s(Blocks.LIGHTNING_ROD), s(Blocks.END_ROD),
                    s(Blocks.SMOOTH_STONE));
            case HADES -> new Palette(s(Blocks.POLISHED_BLACKSTONE_BRICKS), s(Blocks.BLACKSTONE), s(Blocks.POLISHED_BLACKSTONE),
                    s(Blocks.POLISHED_BASALT), s(Blocks.CHISELED_POLISHED_BLACKSTONE), s(Blocks.SOUL_LANTERN), s(Blocks.SOUL_CAMPFIRE),
                    s(Blocks.BLACKSTONE));
            case POSEIDON -> new Palette(s(Blocks.PRISMARINE_BRICKS), s(Blocks.PRISMARINE), s(Blocks.DARK_PRISMARINE),
                    s(Blocks.PRISMARINE_BRICKS), s(Blocks.DARK_PRISMARINE), s(Blocks.SEA_LANTERN), s(Blocks.SEA_LANTERN),
                    s(Blocks.STONE));
            case ARES -> new Palette(s(Blocks.RED_NETHER_BRICKS), s(Blocks.NETHER_BRICKS), s(Blocks.CHISELED_NETHER_BRICKS),
                    s(Blocks.NETHER_BRICKS), s(Blocks.CHISELED_NETHER_BRICKS), s(Blocks.CAMPFIRE), s(Blocks.CHIPPED_ANVIL),
                    s(Blocks.COBBLESTONE));
            case ATHENA -> new Palette(s(Blocks.STONE_BRICKS), s(Blocks.POLISHED_ANDESITE), s(Blocks.CHISELED_STONE_BRICKS),
                    s(Blocks.QUARTZ_PILLAR), s(Blocks.CHISELED_STONE_BRICKS), s(Blocks.LANTERN), s(Blocks.BOOKSHELF),
                    s(Blocks.STONE_BRICKS));
            case APOLLO -> new Palette(s(Blocks.SMOOTH_SANDSTONE), s(Blocks.CUT_SANDSTONE), s(Blocks.CHISELED_SANDSTONE),
                    s(Blocks.SMOOTH_SANDSTONE), s(Blocks.CHISELED_SANDSTONE), s(Blocks.GLOWSTONE), s(Blocks.SHROOMLIGHT),
                    s(Blocks.SANDSTONE));
            case ARTEMIS -> new Palette(s(Blocks.MOSSY_STONE_BRICKS), s(Blocks.MOSS_BLOCK), s(Blocks.MOSSY_COBBLESTONE),
                    s(Blocks.BIRCH_LOG), s(Blocks.STRIPPED_BIRCH_WOOD), s(Blocks.LANTERN), s(Blocks.TARGET),
                    s(Blocks.COBBLESTONE));
            case HERMES -> new Palette(s(Blocks.CALCITE), s(Blocks.TUFF_BRICKS), s(Blocks.POLISHED_TUFF),
                    s(Blocks.TUFF_BRICKS), s(Blocks.CHISELED_TUFF_BRICKS), s(Blocks.LANTERN), s(Blocks.DECORATED_POT),
                    s(Blocks.TUFF));
            case HEPHAESTUS -> new Palette(s(Blocks.DEEPSLATE_BRICKS), s(Blocks.DEEPSLATE_TILES), s(Blocks.CHISELED_DEEPSLATE),
                    s(Blocks.POLISHED_DEEPSLATE), s(Blocks.CHISELED_DEEPSLATE), s(Blocks.MAGMA_BLOCK), s(Blocks.LAVA_CAULDRON),
                    s(Blocks.COBBLED_DEEPSLATE));
            case APHRODITE -> new Palette(s(Blocks.CHERRY_PLANKS), s(Blocks.PINK_TERRACOTTA), s(Blocks.SMOOTH_QUARTZ),
                    s(Blocks.CHERRY_LOG), s(Blocks.STRIPPED_CHERRY_WOOD),
                    Blocks.CHERRY_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true),
                    Blocks.PINK_CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 4).setValue(CandleBlock.LIT, true),
                    s(Blocks.STONE));
            case DIONYSUS -> new Palette(s(Blocks.DARK_OAK_PLANKS), s(Blocks.PURPLE_TERRACOTTA), s(Blocks.PURPUR_BLOCK),
                    s(Blocks.DARK_OAK_LOG), s(Blocks.STRIPPED_DARK_OAK_WOOD), s(Blocks.LANTERN), s(Blocks.BARREL),
                    s(Blocks.COBBLESTONE));
            case DEMETER -> new Palette(s(Blocks.PACKED_MUD), s(Blocks.MUD_BRICKS), s(Blocks.HAY_BLOCK),
                    s(Blocks.OAK_LOG), s(Blocks.HAY_BLOCK), s(Blocks.LANTERN), s(Blocks.COMPOSTER),
                    s(Blocks.DIRT));
        };
    }

    // ------------------------------------------------------------------ Ofrendas

    public record OfferingItem(Item item, int baseCount) {}

    public static List<OfferingItem> offering(GreekGod god) {
        return switch (god) {
            case ZEUS -> List.of(new OfferingItem(Items.COPPER_INGOT, 16), new OfferingItem(Items.FEATHER, 8));
            case HADES -> List.of(new OfferingItem(Items.BONE, 12), new OfferingItem(Items.GOLD_INGOT, 4));
            case POSEIDON -> List.of(new OfferingItem(Items.COD, 6), new OfferingItem(Items.KELP, 16));
            case ARES -> List.of(new OfferingItem(Items.IRON_INGOT, 10), new OfferingItem(Items.BONE, 8));
            case ATHENA -> List.of(new OfferingItem(Items.BOOK, 3), new OfferingItem(Items.LAPIS_LAZULI, 6));
            case APOLLO -> List.of(new OfferingItem(Items.SUNFLOWER, 4), new OfferingItem(Items.GOLD_NUGGET, 18));
            case ARTEMIS -> List.of(new OfferingItem(Items.LEATHER, 6), new OfferingItem(Items.ARROW, 16));
            case HERMES -> List.of(new OfferingItem(Items.EMERALD, 2), new OfferingItem(Items.PAPER, 8));
            case HEPHAESTUS -> List.of(new OfferingItem(Items.COAL, 16), new OfferingItem(Items.IRON_INGOT, 8));
            case APHRODITE -> List.of(new OfferingItem(Items.POPPY, 8), new OfferingItem(Items.HONEY_BOTTLE, 1));
            case DIONYSUS -> List.of(new OfferingItem(Items.SWEET_BERRIES, 16), new OfferingItem(Items.SUGAR, 8));
            case DEMETER -> List.of(new OfferingItem(Items.WHEAT, 24), new OfferingItem(Items.BREAD, 6));
        };
    }

    /** Cantidad pedida según el rango (F = 0 ... A = 5). */
    public static int scaledCount(OfferingItem item, int rankIdx) {
        int max = new net.minecraft.world.item.ItemStack(item.item()).getMaxStackSize();
        return Math.max(1, Math.min(max, Math.round(item.baseCount() * (1.0f + rankIdx * 0.3f))));
    }
}
