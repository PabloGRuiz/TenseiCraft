package com.pablo.tenseicraft.world.altair;

import com.pablo.tenseicraft.TenseiCraftMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Registro independiente del sistema de biomas Ciudad y la Ciudad de Altair.
 */
public final class ModAltairWorldgen {

    public static final DeferredRegister<Feature<?>> FEATURES =
            DeferredRegister.create(Registries.FEATURE, TenseiCraftMod.MOD_ID);

    public static final DeferredHolder<Feature<?>, CityBiomeFeature> CITY_ZONES_FEATURE =
            FEATURES.register("city_zones", () -> new CityBiomeFeature(NoneFeatureConfiguration.CODEC));

    private ModAltairWorldgen() {}

    public static void register(IEventBus modEventBus) {
        FEATURES.register(modEventBus);
    }
}
