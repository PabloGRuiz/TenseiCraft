package com.pablo.tenseicraft.client.events;

import com.mojang.blaze3d.shaders.FogShape;
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.init.ModBiomes;
import com.pablo.tenseicraft.world.dimension.ModDimensions;
import net.minecraft.client.Camera;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ViewportEvent;

@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID, value = Dist.CLIENT)
public class AbyssFogClientEvents {

    /**
     * Atmospheric 5-chunk fog limiter:
     * When inside the Abyss Rift, restricts visibility to 5 chunks (~75 blocks)
     * with dense impenetrable shadow beyond.
     */
    @SubscribeEvent
    public static void onRenderFog(ViewportEvent.RenderFog event) {
        Camera camera = event.getCamera();
        Entity entity = camera.getEntity();
        if (entity == null) return;
        Level level = entity.level();
        if (!ModDimensions.isAbyssRift(level)) return;

        // Niebla atmosférica, no ceguera: se ve con claridad hasta ~40 bloques y se pierde hacia los ~130
        float far = Math.min(event.getFarPlaneDistance(), 130.0f);
        // Engarce de Vacío: la niebla del Abismo se aleja un 30%
        if (entity instanceof net.minecraft.world.entity.LivingEntity living
                && com.pablo.tenseicraft.items.accessory.TenseiAccessoryItem.isEquipped(living,
                com.pablo.tenseicraft.items.ModItems.VOID_SETTING_RING.get())) {
            far = Math.min(event.getFarPlaneDistance(), 169.0f);
        }
        event.setNearPlaneDistance(Math.min(40.0f, far * 0.3f));
        event.setFarPlaneDistance(far);
        event.setFogShape(FogShape.SPHERE);
        event.setCanceled(true);
    }

    /**
     * Atmospheric fog coloring based on abyssal biome:
     * - Basalt Deltas / Magma: dark volcanic charcoal with deep crimson ember tint
     * - Frozen Peaks / Ice: deep frozen midnight navy cyan
     * - Dripstone Caves: cold dark slate charcoal
     */
    @SubscribeEvent
    public static void onComputeFogColor(ViewportEvent.ComputeFogColor event) {
        Camera camera = event.getCamera();
        Entity entity = camera.getEntity();
        if (entity == null) return;
        Level level = entity.level();
        if (!ModDimensions.isAbyssRift(level)) return;

        BlockPos pos = camera.getBlockPosition();
        Holder<Biome> biome = level.getBiome(pos);

        if (biome.is(ModBiomes.MAGMA_CHASM) || biome.is(Biomes.BASALT_DELTAS) || biome.is(Biomes.NETHER_WASTES)) {
            // Dark volcanic crimson tint
            event.setRed(0.24f);
            event.setGreen(0.07f);
            event.setBlue(0.04f);
        } else if (biome.is(ModBiomes.FROSTED_HOLLOW) || biome.is(Biomes.FROZEN_PEAKS) || biome.is(Biomes.JAGGED_PEAKS) || biome.is(Biomes.ICE_SPIKES)) {
            // Deep frosted navy cyan tint
            event.setRed(0.09f);
            event.setGreen(0.16f);
            event.setBlue(0.24f);
        } else {
            // Abyssal slate dark mist
            event.setRed(0.10f);
            event.setGreen(0.08f);
            event.setBlue(0.13f);
        }
    }
}
