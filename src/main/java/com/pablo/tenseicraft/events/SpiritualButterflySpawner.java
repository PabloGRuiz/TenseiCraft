package com.pablo.tenseicraft.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.entities.SpiritualButterflyEntity;
import com.pablo.tenseicraft.world.city.CapitalCityManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Aparición natural de las Mariposas Espirituales, como cualquier criatura de la noche:
 * - solo de noche y solo en el Overworld;
 * - solo a cielo abierto y en la superficie (heightmap), nunca en cuevas ni bajo techo;
 * - solo en zonas exteriores oscuras (luz de bloque baja: no junto a antorchas ni pueblos iluminados);
 * - en bosques, taigas, junglas, pantanos, praderas, sabanas y prados; nunca dentro de Ciudad Vega.
 * Cada jugador se revisa cada 3 s; aparecen más cerca de él (12-32 bloques), a veces en parejas,
 * hasta 7 a su alrededor. Tope global por mundo para no saturar servidores con mucha gente.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class SpiritualButterflySpawner {

    private static final int SLOTS = 3;           // 3 ranuras x 20 ticks = cada jugador cada 60 ticks
    private static final float SPAWN_CHANCE = 0.55F;
    private static final float PAIR_CHANCE = 0.30F;
    private static final int MAX_NEARBY = 7;
    private static final double NEARBY_RADIUS = 48.0D;
    private static final int MAX_GLOBAL = 60;
    private static final int MAX_BLOCK_LIGHT = 7;

    private SpiritualButterflySpawner() {}

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        ServerLevel level = event.getServer().overworld();
        if (level == null) return;
        long t = level.getGameTime();
        if (t % 20L != 0L || !level.isNight()) return;
        int slot = (int) ((t / 20L) % SLOTS);
        int global = -1;
        for (ServerPlayer p : level.players()) {
            if (Math.floorMod(p.getUUID().hashCode(), SLOTS) != slot || p.isSpectator()) continue;
            if (global < 0) global = countGlobal(level);
            if (global >= MAX_GLOBAL) return;
            global += trySpawnNear(level, p);
        }
    }

    private static int countGlobal(ServerLevel level) {
        int n = 0;
        for (var e : level.getAllEntities()) {
            if (e instanceof SpiritualButterflyEntity) n++;
        }
        return n;
    }

    /** Devuelve cuántas mariposas aparecieron. */
    private static int trySpawnNear(ServerLevel level, ServerPlayer p) {
        RandomSource r = level.getRandom();
        if (r.nextFloat() > SPAWN_CHANCE) return 0;
        // No aparecen si el jugador mismo está bajo tierra: así no "llueven" sobre la entrada de una cueva
        if (!level.canSeeSky(p.blockPosition().above()) && p.getY() < level.getSeaLevel() - 8) return 0;
        int nearby = level.getEntitiesOfClass(SpiritualButterflyEntity.class, p.getBoundingBox().inflate(NEARBY_RADIUS)).size();
        if (nearby >= MAX_NEARBY) return 0;

        int want = (r.nextFloat() < PAIR_CHANCE && nearby + 2 <= MAX_NEARBY) ? 2 : 1;
        int spawned = 0;
        for (int attempt = 0; attempt < 12 && spawned < want; attempt++) {
            double a = r.nextDouble() * Math.PI * 2.0D;
            // Sesgo hacia cerca del jugador: la mayoría entre 12 y 22 bloques
            double d = 12.0D + r.nextDouble() * r.nextDouble() * 20.0D;
            int x = Mth.floor(p.getX() + Math.cos(a) * d);
            int z = Mth.floor(p.getZ() + Math.sin(a) * d);
            if (!level.hasChunk(x >> 4, z >> 4)) continue;
            int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            BlockPos pos = new BlockPos(x, surface + 1 + r.nextInt(3), z);
            if (!isValidSpot(level, pos)) continue;

            SpiritualButterflyEntity b = ModEntities.SPIRITUAL_BUTTERFLY.get().create(level);
            if (b == null) return spawned;
            b.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, r.nextFloat() * 360.0F, 0.0F);
            b.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.NATURAL, null);
            level.addFreshEntity(b);
            spawned++;
        }
        return spawned;
    }

    private static boolean isValidSpot(ServerLevel level, BlockPos pos) {
        if (!level.canSeeSky(pos)) return false;
        if (level.getBrightness(LightLayer.BLOCK, pos) > MAX_BLOCK_LIGHT) return false;
        if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) return false;
        if (!level.getBlockState(pos).getFluidState().isEmpty()) return false;
        if (!level.getBlockState(pos.below()).getFluidState().isEmpty()) return false;
        Holder<Biome> biome = level.getBiome(pos);
        boolean wildOutdoors = biome.is(BiomeTags.IS_FOREST) || biome.is(BiomeTags.IS_TAIGA)
                || biome.is(BiomeTags.IS_JUNGLE) || biome.is(BiomeTags.IS_SAVANNA)
                || biome.is(Tags.Biomes.IS_PLAINS) || biome.is(Tags.Biomes.IS_SWAMP)
                || biome.is(Biomes.DARK_FOREST) || biome.is(Biomes.MEADOW) || biome.is(Biomes.CHERRY_GROVE);
        if (!wildOutdoors) return false;
        return !CapitalCityManager.isInsideVegaCity(level, pos);
    }
}
