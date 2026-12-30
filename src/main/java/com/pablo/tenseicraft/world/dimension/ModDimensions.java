package com.pablo.tenseicraft.world.dimension;

import com.pablo.tenseicraft.TenseiCraftMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;

public class ModDimensions {
    public static final ResourceLocation ABYSS_RIFT_ID = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "abyss_rift");
    public static final ResourceKey<Level> ABYSS_RIFT_LEVEL = ResourceKey.create(Registries.DIMENSION, ABYSS_RIFT_ID);
    public static final ResourceKey<DimensionType> ABYSS_RIFT_TYPE = ResourceKey.create(Registries.DIMENSION_TYPE, ABYSS_RIFT_ID);

    public static final ResourceLocation VOID_TRIAL_ID = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "void_trial");
    public static final ResourceKey<Level> VOID_TRIAL_LEVEL = ResourceKey.create(Registries.DIMENSION, VOID_TRIAL_ID);
    public static final ResourceKey<DimensionType> VOID_TRIAL_TYPE = ResourceKey.create(Registries.DIMENSION_TYPE, VOID_TRIAL_ID);

    public static final ResourceLocation ASTRAL_ID = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "astral");
    public static final ResourceKey<Level> ASTRAL_LEVEL = ResourceKey.create(Registries.DIMENSION, ASTRAL_ID);
    public static final ResourceKey<DimensionType> ASTRAL_TYPE = ResourceKey.create(Registries.DIMENSION_TYPE, ASTRAL_ID);

    public static final ResourceLocation GENSOKYO_ID = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "gensokyo");
    public static final ResourceKey<Level> GENSOKYO_LEVEL = ResourceKey.create(Registries.DIMENSION, GENSOKYO_ID);
    public static final ResourceKey<DimensionType> GENSOKYO_TYPE = ResourceKey.create(Registries.DIMENSION_TYPE, GENSOKYO_ID);

    public static final ResourceLocation BETWEEN_WORLDS_ID = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "between_worlds");
    public static final ResourceKey<Level> BETWEEN_WORLDS_LEVEL = ResourceKey.create(Registries.DIMENSION, BETWEEN_WORLDS_ID);
    public static final ResourceKey<DimensionType> BETWEEN_WORLDS_TYPE = ResourceKey.create(Registries.DIMENSION_TYPE, BETWEEN_WORLDS_ID);

    // Catacumbas de Ciudad Vega: mazmorra aislada de 3 pisos bajo la Cripta de Vega
    public static final ResourceLocation CATACOMBS_ID = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "catacombs");
    public static final ResourceKey<Level> CATACOMBS_KEY = ResourceKey.create(Registries.DIMENSION, CATACOMBS_ID);
    public static final ResourceKey<DimensionType> CATACOMBS_TYPE = ResourceKey.create(Registries.DIMENSION_TYPE, CATACOMBS_ID);

    public static boolean isCatacombs(Level level) {
        return level != null && level.dimension().equals(CATACOMBS_KEY);
    }

    public static boolean isAbyssRift(Level level) {
        return level != null && level.dimension().equals(ABYSS_RIFT_LEVEL);
    }

    public static boolean isAstral(Level level) {
        return level != null && (level.dimension().equals(ASTRAL_LEVEL) || level.dimension().equals(VOID_TRIAL_LEVEL));
    }

    public static boolean isGensokyo(Level level) {
        return level != null && level.dimension().equals(GENSOKYO_LEVEL);
    }

    public static final ResourceLocation GATE_REALM_ID = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "gate_realm");
    public static final ResourceKey<Level> GATE_REALM_LEVEL = ResourceKey.create(Registries.DIMENSION, GATE_REALM_ID);

    // Arenas de prueba de los Patronos (Croaky y Tomper): una isla aislada por jugador en cada dimensión
    public static final ResourceLocation SHADOW_MARSH_ID = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "shadow_marsh");
    public static final ResourceKey<Level> SHADOW_MARSH_LEVEL = ResourceKey.create(Registries.DIMENSION, SHADOW_MARSH_ID);
    public static final ResourceLocation THREAD_WORKSHOP_ID = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "thread_workshop");
    public static final ResourceKey<Level> THREAD_WORKSHOP_LEVEL = ResourceKey.create(Registries.DIMENSION, THREAD_WORKSHOP_ID);

    public static boolean isPatronArena(Level level) {
        return level != null && (level.dimension().equals(SHADOW_MARSH_LEVEL) || level.dimension().equals(THREAD_WORKSHOP_LEVEL));
    }

    public static boolean isBetweenWorlds(Level level) {
        return level != null && level.dimension().equals(BETWEEN_WORLDS_LEVEL);
    }
}
