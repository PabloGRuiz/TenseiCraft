package com.pablo.tenseicraft.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.config.RpgServerConfig;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.entities.TrueHeroLeoEntity;
import com.pablo.tenseicraft.items.WantedPosterItem;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.network.SpawnLodestoneVfxPayload;
import com.pablo.tenseicraft.world.dimension.ModDimensions;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.List;

/**
 * Cacería del Verdadero Héroe Leo:
 * - Vigila a jugadores de Rango B+ con reputación -100 y recompensa >= 100,000 Tencs.
 * - Invoca a Leo cerca del objetivo y notifica dramáticamente al jugador y al servidor.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public class TrueHeroLeoHuntEvents {

    public static final long REQUIRED_BOUNTY = 100_000L;
    public static final long HUNT_COOLDOWN_TICKS = 12_000L; // 10 minutos entre cacerías

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (event.getServer() == null) return;
        ServerLevel overworld = event.getServer().overworld();
        if (overworld == null || overworld.getGameTime() % 100L != 0L) return;

        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            tryTriggerHunt(player);
        }
    }

    public static boolean tryTriggerHunt(ServerPlayer player) {
        if (player == null || !player.isAlive() || player.isCreative() || player.isSpectator()) {
            return false;
        }
        if (!(player.level() instanceof ServerLevel sl)) {
            return false;
        }
        if (sl.dimension().equals(ModDimensions.ASTRAL_LEVEL) || sl.dimension().equals(ModDimensions.VOID_TRIAL_LEVEL)) {
            return false;
        }

        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null) return false;
        if (data.getRank().getIndex() < AdventurerRank.B.getIndex()) return false;
        if (data.getReputationScore() > -100) return false;
        if (data.getBounty() < RpgServerConfig.getLeoHuntRequiredBounty()) return false;

        long gameTime = sl.getGameTime();
        long lastHunt = data.getLastLeoHuntTick();
        if (lastHunt > 0L && (gameTime - lastHunt) < RpgServerConfig.getLeoHuntCooldownTicks()) {
            return false;
        }

        // Evitar duplicados si ya hay un Verdadero Héroe Leo activo cerca
        List<TrueHeroLeoEntity> nearbyLeos = sl.getEntitiesOfClass(
                TrueHeroLeoEntity.class,
                player.getBoundingBox().inflate(160.0D),
                TrueHeroLeoEntity::isAlive
        );
        if (!nearbyLeos.isEmpty()) {
            return false;
        }

        BlockPos spawnPos = findSafeSpawnNear(sl, player.blockPosition(), sl.getRandom());
        if (spawnPos == null) return false;

        TrueHeroLeoEntity leo = ModEntities.TRUE_HERO_LEO.get().create(sl);
        if (leo == null) return false;

        leo.moveTo(spawnPos.getX() + 0.5D, spawnPos.getY() + 0.1D, spawnPos.getZ() + 0.5D, sl.getRandom().nextFloat() * 360.0F, 0.0F);
        leo.finalizeSpawn(sl, sl.getCurrentDifficultyAt(spawnPos), MobSpawnType.EVENT, null);
        leo.setHuntedPlayerUuid(player.getUUID());
        leo.setTarget(player);
        sl.addFreshEntity(leo);

        data.setLastLeoHuntTick(gameTime);
        ModNetworking.syncReputationAndBounty(player);

        SpawnLodestoneVfxPayload.send(sl, SpawnLodestoneVfxPayload.TYPE_PILLAR_SURGE,
                leo.getX(), leo.getY(), leo.getZ(),
                0.0, 1.0, 0.0, 0xFFD22E, 2.8F, 42);

        sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.1F, 1.25F);
        sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.BELL_RESONATE, SoundSource.HOSTILE, 1.8F, 0.8F);
        sl.playSound(null, leo.getX(), leo.getY(), leo.getZ(),
                SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 1.5F, 1.05F);

        player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 70, 20));
        player.connection.send(new ClientboundSetTitleTextPacket(
                Component.translatable("tenseicraft.leo.hunt.title").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)));
        player.connection.send(new ClientboundSetSubtitleTextPacket(
                Component.translatable("tenseicraft.leo.hunt.subtitle",
                        WantedPosterItem.formatTencs(data.getBounty())).withStyle(ChatFormatting.RED)));

        Component chatAlert = Component.translatable(
                "tenseicraft.leo.hunt.broadcast",
                player.getScoreboardName(),
                WantedPosterItem.formatTencs(data.getBounty())
        );
        for (ServerPlayer other : sl.getServer().getPlayerList().getPlayers()) {
            other.sendSystemMessage(Component.empty());
            other.sendSystemMessage(chatAlert);
            other.sendSystemMessage(Component.empty());
        }
        return true;
    }

    private static BlockPos findSafeSpawnNear(ServerLevel level, BlockPos center, RandomSource rand) {
        for (int attempt = 0; attempt < 18; attempt++) {
            double angle = rand.nextDouble() * Math.PI * 2.0D;
            double dist = 18.0D + rand.nextDouble() * 8.0D;
            int x = center.getX() + (int) Math.round(Math.cos(angle) * dist);
            int z = center.getZ() + (int) Math.round(Math.sin(angle) * dist);
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (y <= level.getMinBuildHeight() + 2) {
                y = center.getY();
            }
            BlockPos candidate = new BlockPos(x, y, z);
            if (level.getBlockState(candidate).isAir() && level.getBlockState(candidate.above()).isAir()) {
                return candidate;
            }
        }
        return center.offset(16, 1, 0);
    }
}
