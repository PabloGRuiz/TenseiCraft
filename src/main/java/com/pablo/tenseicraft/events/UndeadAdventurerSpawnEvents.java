package com.pablo.tenseicraft.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.entities.UndeadAdventurerBossEntity;
import com.pablo.tenseicraft.world.city.CapitalCityManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public class UndeadAdventurerSpawnEvents {

    public static final String LAST_BOSS_KEY = "LastUndeadBossTime";
    public static final String DEFEATED_BOSS_KEY = "DefeatedUndeadBossOnce";

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        // El Aventurero No Muerto ya NO aparece aleatoriamente en el mundo:
        // únicamente aparece al aceptar su Misión Especial irrepetible de Rango E en el Gremio de Aventureros.
    }

    /**
     * Genera al jefe Aventurero No Muerto en las afueras de Ciudad Vega (~200 bloques del centro)
     * para la misión especial irrepetible de Rango E del Gremio.
     */
    public static BlockPos spawnUndeadBossForQuest(ServerLevel level, ServerPlayer player) {
        if (level == null || player == null) return null;
        ServerLevel overworld = level.getServer().overworld();
        if (overworld == null) overworld = level;

        BlockPos cityCenter = CapitalCityManager.resolveVegaCenter(overworld);
        BlockPos spawnPos = findOutskirtsSpawnPos(overworld, cityCenter);
        if (spawnPos == null) {
            int fallbackX = cityCenter.getX() + 200;
            int fallbackZ = cityCenter.getZ();
            overworld.getChunk(fallbackX >> 4, fallbackZ >> 4);
            int y = overworld.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, fallbackX, fallbackZ);
            spawnPos = new BlockPos(fallbackX, Math.max(overworld.getSeaLevel() + 1, y), fallbackZ);
        }

        UndeadAdventurerBossEntity boss = ModEntities.UNDEAD_ADVENTURER.get().create(overworld);
        if (boss == null) {
            return null;
        }
        boss.moveTo(spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5,
                overworld.getRandom().nextFloat() * 360F, 0.0F);
        boss.finalizeSpawn(overworld, overworld.getCurrentDifficultyAt(spawnPos), MobSpawnType.EVENT, null);
        boss.setPersistenceRequired();
        overworld.addFreshEntity(boss);

        overworld.playSound(null, spawnPos, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, 1.8F, 0.8F);
        overworld.playSound(null, spawnPos, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.4F, 0.8F);
        overworld.sendParticles(ParticleTypes.EXPLOSION_EMITTER, spawnPos.getX() + 0.5, spawnPos.getY() + 1.0, spawnPos.getZ() + 0.5, 1, 0, 0, 0, 0);

        player.playNotifySound(SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 0.85F, 0.85F);
        player.sendSystemMessage(Component.translatable("tenseicraft.undead_boss.spawn.aura"));
        player.sendSystemMessage(Component.translatable("tenseicraft.undead_boss.spawn.quote"));
        return spawnPos;
    }

    private static BlockPos findOutskirtsSpawnPos(ServerLevel level, BlockPos cityCenter) {
        RandomSource random = level.getRandom();
        for (int attempt = 0; attempt < 28; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            int dist = 190 + random.nextInt(26); // ~200 bloques del centro de Ciudad Vega (fuera de la muralla de radio 132)
            int x = cityCenter.getX() + (int) Math.round(Math.cos(angle) * dist);
            int z = cityCenter.getZ() + (int) Math.round(Math.sin(angle) * dist);
            level.getChunk(x >> 4, z >> 4);
            int surfY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (surfY < level.getSeaLevel() || surfY > 140) continue;

            BlockPos candidate = new BlockPos(x, surfY, z);
            BlockState ground = level.getBlockState(candidate.below());
            BlockState feet = level.getBlockState(candidate);
            BlockState head = level.getBlockState(candidate.above());
            if (ground.blocksMotion() && ground.getFluidState().isEmpty()
                    && feet.getFluidState().isEmpty() && head.getFluidState().isEmpty()
                    && feet.getCollisionShape(level, candidate).isEmpty()
                    && head.getCollisionShape(level, candidate.above()).isEmpty()) {
                return candidate;
            }
        }
        return null;
    }
}
