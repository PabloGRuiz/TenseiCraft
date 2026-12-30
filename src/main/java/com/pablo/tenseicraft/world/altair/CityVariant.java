package com.pablo.tenseicraft.world.altair;

import com.pablo.tenseicraft.TenseiCraftMod;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Locale;

/**
 * Variantes climáticas del bioma reutilizable "Ciudad" (tenseicraft:city_*).
 * Define el bioma, el terreno natural y la paleta arquitectónica que usan Altair y futuras ciudades (p. ej. Deneb).
 */
public enum CityVariant {
    PLAINS(
            "city_plains",
            Blocks.GRASS_BLOCK.defaultBlockState(),
            Blocks.DIRT.defaultBlockState(),
            Blocks.STONE_BRICKS.defaultBlockState(),
            Blocks.MOSSY_STONE_BRICKS.defaultBlockState(),
            Blocks.CHISELED_STONE_BRICKS.defaultBlockState(),
            Blocks.OAK_PLANKS.defaultBlockState(),
            Blocks.SPRUCE_LOG.defaultBlockState(),
            Blocks.DARK_OAK_PLANKS.defaultBlockState(),
            Blocks.COBBLESTONE.defaultBlockState(),
            Blocks.STONE_BRICK_WALL.defaultBlockState(),
            Blocks.WHITE_TERRACOTTA.defaultBlockState(),
            Blocks.BLUE_WOOL.defaultBlockState(),
            Blocks.RED_WOOL.defaultBlockState(),
            Blocks.OAK_FENCE.defaultBlockState()
    ),
    DESERT(
            "city_desert",
            Blocks.SAND.defaultBlockState(),
            Blocks.SANDSTONE.defaultBlockState(),
            Blocks.CUT_SANDSTONE.defaultBlockState(),
            Blocks.SMOOTH_SANDSTONE.defaultBlockState(),
            Blocks.CHISELED_SANDSTONE.defaultBlockState(),
            Blocks.SMOOTH_SANDSTONE.defaultBlockState(),
            Blocks.STRIPPED_JUNGLE_LOG.defaultBlockState(),
            Blocks.RED_SANDSTONE.defaultBlockState(),
            Blocks.SANDSTONE.defaultBlockState(),
            Blocks.SANDSTONE_WALL.defaultBlockState(),
            Blocks.TERRACOTTA.defaultBlockState(),
            Blocks.ORANGE_WOOL.defaultBlockState(),
            Blocks.YELLOW_WOOL.defaultBlockState(),
            Blocks.JUNGLE_FENCE.defaultBlockState()
    ),
    SNOWY(
            "city_snowy",
            Blocks.GRASS_BLOCK.defaultBlockState(),
            Blocks.DIRT.defaultBlockState(),
            Blocks.DEEPSLATE_BRICKS.defaultBlockState(),
            Blocks.STONE_BRICKS.defaultBlockState(),
            Blocks.CHISELED_DEEPSLATE.defaultBlockState(),
            Blocks.SPRUCE_PLANKS.defaultBlockState(),
            Blocks.SPRUCE_LOG.defaultBlockState(),
            Blocks.DARK_OAK_PLANKS.defaultBlockState(),
            Blocks.COBBLED_DEEPSLATE.defaultBlockState(),
            Blocks.DEEPSLATE_BRICK_WALL.defaultBlockState(),
            Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState(),
            Blocks.CYAN_WOOL.defaultBlockState(),
            Blocks.WHITE_WOOL.defaultBlockState(),
            Blocks.SPRUCE_FENCE.defaultBlockState()
    ),
    SAVANNA(
            "city_savanna",
            Blocks.GRASS_BLOCK.defaultBlockState(),
            Blocks.DIRT.defaultBlockState(),
            Blocks.STONE_BRICKS.defaultBlockState(),
            Blocks.TERRACOTTA.defaultBlockState(),
            Blocks.CHISELED_RED_SANDSTONE.defaultBlockState(),
            Blocks.ACACIA_PLANKS.defaultBlockState(),
            Blocks.ACACIA_LOG.defaultBlockState(),
            Blocks.RED_TERRACOTTA.defaultBlockState(),
            Blocks.SMOOTH_RED_SANDSTONE.defaultBlockState(),
            Blocks.RED_SANDSTONE_WALL.defaultBlockState(),
            Blocks.YELLOW_TERRACOTTA.defaultBlockState(),
            Blocks.RED_WOOL.defaultBlockState(),
            Blocks.ORANGE_WOOL.defaultBlockState(),
            Blocks.ACACIA_FENCE.defaultBlockState()
    );

    private final String biomeName;
    private final ResourceKey<Biome> biomeKey;
    private final BlockState surface;
    private final BlockState subsoil;
    private final BlockState wallPrimary;
    private final BlockState wallAccent;
    private final BlockState wallTrim;
    private final BlockState housePlanks;
    private final BlockState houseLog;
    private final BlockState roofBlock;
    private final BlockState roadPrimary;
    private final BlockState parapetWall;
    private final BlockState plaster;
    private final BlockState bannerPrimary;
    private final BlockState bannerSecondary;
    private final BlockState fence;

    CityVariant(
            String biomeName,
            BlockState surface,
            BlockState subsoil,
            BlockState wallPrimary,
            BlockState wallAccent,
            BlockState wallTrim,
            BlockState housePlanks,
            BlockState houseLog,
            BlockState roofBlock,
            BlockState roadPrimary,
            BlockState parapetWall,
            BlockState plaster,
            BlockState bannerPrimary,
            BlockState bannerSecondary,
            BlockState fence
    ) {
        this.biomeName = biomeName;
        this.biomeKey = ResourceKey.create(Registries.BIOME,
                ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, biomeName));
        this.surface = surface;
        this.subsoil = subsoil;
        this.wallPrimary = wallPrimary;
        this.wallAccent = wallAccent;
        this.wallTrim = wallTrim;
        this.housePlanks = housePlanks;
        this.houseLog = houseLog;
        this.roofBlock = roofBlock;
        this.roadPrimary = roadPrimary;
        this.parapetWall = parapetWall;
        this.plaster = plaster;
        this.bannerPrimary = bannerPrimary;
        this.bannerSecondary = bannerSecondary;
        this.fence = fence;
    }

    public String biomeName() { return biomeName; }
    public ResourceKey<Biome> biomeKey() { return biomeKey; }
    public BlockState surface() { return surface; }
    public BlockState subsoil() { return subsoil; }
    public BlockState wallPrimary() { return wallPrimary; }
    public BlockState wallAccent() { return wallAccent; }
    public BlockState wallTrim() { return wallTrim; }
    public BlockState housePlanks() { return housePlanks; }
    public BlockState houseLog() { return houseLog; }
    public BlockState roofBlock() { return roofBlock; }
    public BlockState roadPrimary() { return roadPrimary; }
    public BlockState parapetWall() { return parapetWall; }
    public BlockState plaster() { return plaster; }
    public BlockState bannerPrimary() { return bannerPrimary; }
    public BlockState bannerSecondary() { return bannerSecondary; }
    public BlockState fence() { return fence; }

    /**
     * Elige la variante del bioma Ciudad a partir del bioma vanilla original del centro de la ciudad.
     */
    public static CityVariant detectFromBiome(Holder<Biome> holder) {
        if (holder == null) return PLAINS;
        String id = holder.unwrapKey()
                .map(k -> k.location().getPath().toLowerCase(Locale.ROOT))
                .orElse("");

        if (holder.is(BiomeTags.IS_BADLANDS) || id.contains("desert") || id.contains("badlands")) {
            return DESERT;
        }
        if (holder.is(BiomeTags.IS_SAVANNA) || id.contains("savanna")) {
            return SAVANNA;
        }
        if (id.contains("snow") || id.contains("frozen") || id.contains("ice") || id.contains("grove")
                || id.contains("peaks") || id.contains("taiga")) {
            Biome b = holder.value();
            if (b.getBaseTemperature() <= 0.25F) {
                return SNOWY;
            }
        }

        Biome biome = holder.value();
        float temp = biome.getBaseTemperature();
        if (temp <= 0.15F) return SNOWY;
        if (temp >= 1.5F && !biome.hasPrecipitation()) return DESERT;
        if (temp >= 1.1F) return SAVANNA;
        return PLAINS;
    }

    public static CityVariant byName(String name) {
        if (name == null) return PLAINS;
        for (CityVariant v : values()) {
            if (v.name().equalsIgnoreCase(name) || v.biomeName.equalsIgnoreCase(name)) {
                return v;
            }
        }
        return PLAINS;
    }
}
