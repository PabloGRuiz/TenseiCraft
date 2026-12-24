package com.pablo.tenseicraft.quests;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.entities.CultistBossEntity;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.magic.SpiritualTechnique;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.world.city.CapitalCityManager;
import com.pablo.tenseicraft.world.kingdom.KingdomVillageManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Caza del Cultista de los Segadores Espirituales (versión anterior a la 1.0.7, que marcaba un lugar en el mapa).
 * <p>
 * Ahora la misión la encarga Mirai y es el asedio de Vega ({@link CultistSiegeManager}). De aquí siguen en uso
 * los requisitos, la técnica Conectar Realidades y las revanchas en el Abismo.
 * <p>
 * Alice marca en el mapa el lugar del ritual. El Cultista aparece cuando el Segador se acerca y, si todos
 * mueren o huyen, se retira: la marca sigue en el mapa y vuelve a aparecer al regresar. Vencerlo enseña
 * la técnica Conectar Realidades, que enciende el Portal del Abismo.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class CultistHuntManager {

    public static final String QUEST_ID = "alice_cultist_hunt";
    private static final String QUEST_TITLE = "tenseicraft.quest.cultist_hunt.title";

    /** Marca en el Cultista invocado por la misión: guarda el UUID del Segador al que pertenece. */
    private static final String TAG_HUNT_OWNER = "TenseiCultistHuntOwner";

    private static final int MIN_DISTANCE = 260;
    private static final int MAX_DISTANCE = 380;
    private static final double AMBUSH_RADIUS = 44.0D;
    private static final double FIGHT_RADIUS = 96.0D;
    /** Segundos sin ningún jugador vivo cerca antes de que el Cultista se retire. */
    private static final int ABANDON_SECONDS = 60;

    private static final class ActiveHunt {
        final CultistBossEntity boss;
        int secondsAlone;

        ActiveHunt(CultistBossEntity boss) {
            this.boss = boss;
        }
    }

    private static final Map<UUID, ActiveHunt> ACTIVE = new HashMap<>();

    private CultistHuntManager() {}

    // --- Misión ---

    public static boolean meetsRequirements(PlayerRpgData data) {
        return data != null && data.hasReceivedSpiritualSword()
                && data.getRank().getIndex() >= AdventurerRank.B.getIndex();
    }

    /**
     * Acepta la misión (si hacía falta) y marca un lugar nuevo en el mapa.
     *
     * @return false si no se encontró un lugar válido.
     */
    public static boolean startOrRelocate(ServerPlayer player) {
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (quests == null || player.getServer() == null) return false;
        ServerLevel overworld = player.getServer().overworld();
        BlockPos origin = player.serverLevel() == overworld ? player.blockPosition() : overworld.getSharedSpawnPos();
        BlockPos site = findSite(overworld, origin);
        if (site == null) return false;

        dismissBoss(player.getUUID());
        quests.acceptQuest(QUEST_ID);
        mark(player, quests, site);
        return true;
    }

    private static void mark(ServerPlayer player, PlayerQuestData quests, BlockPos site) {
        quests.setQuestTargetPos(QUEST_ID, site);
        quests.setPinnedQuestId(QUEST_ID);
        ModNetworking.syncQuestsToPlayer(player);
        int distance = (int) Math.hypot(site.getX() - player.getX(), site.getZ() - player.getZ());
        player.sendSystemMessage(Component.translatable("tenseicraft.cultist_hunt.marked", distance, site.getX(), site.getZ()));
    }

    /** Lugar de superficie, en tierra firme y lejos de la ciudad. Usa el ruido del mundo: no genera terreno. */
    @Nullable
    private static BlockPos findSite(ServerLevel level, BlockPos origin) {
        RandomSource random = level.getRandom();
        var generator = level.getChunkSource().getGenerator();
        var randomState = level.getChunkSource().randomState();
        for (int attempt = 0; attempt < 80; attempt++) {
            // Si cerca solo hay agua, se busca cada vez un poco más lejos
            int extra = attempt < 40 ? 0 : (attempt - 39) * 15;
            double angle = random.nextDouble() * Math.PI * 2.0D;
            int distance = MIN_DISTANCE + random.nextInt(MAX_DISTANCE - MIN_DISTANCE + 1) + extra;
            int x = origin.getX() + (int) Math.round(Math.cos(angle) * distance);
            int z = origin.getZ() + (int) Math.round(Math.sin(angle) * distance);
            int y = generator.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, randomState);
            int floor = generator.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, randomState);
            if (y != floor || y > 150 || y <= level.getMinBuildHeight() + 1) continue;
            BlockPos site = new BlockPos(x, y, z);
            if (CapitalCityManager.isNearInitialCapital(site, 90.0D)) continue;
            if (KingdomVillageManager.isNearSettlement(level, site, 64.0D)) continue;
            return site;
        }
        return null;
    }

    // --- Encuentro ---

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % 20 != 0) return;

        // Desde la 1.0.7 la misión es el asedio de Vega (CultistSiegeManager): aquí solo se terminan
        // los encuentros de la versión anterior que siguieran en curso.
        ACTIVE.entrySet().removeIf(entry -> tickHunt(server, entry.getKey(), entry.getValue()));
    }

    /** @return true si el encuentro terminó y hay que olvidarlo. */
    private static boolean tickHunt(MinecraftServer server, UUID ownerId, ActiveHunt hunt) {
        CultistBossEntity boss = hunt.boss;
        if (!boss.isAlive() || boss.isRemoved()) return true;

        for (ServerPlayer p : ((ServerLevel) boss.level()).players()) {
            if (p.isAlive() && !p.isSpectator() && p.distanceToSqr(boss) <= FIGHT_RADIUS * FIGHT_RADIUS) {
                hunt.secondsAlone = 0;
                return false;
            }
        }
        if (++hunt.secondsAlone < ABANDON_SECONDS) return false;

        retreat(boss);
        ServerPlayer owner = server.getPlayerList().getPlayer(ownerId);
        if (owner != null) {
            owner.sendSystemMessage(Component.translatable("tenseicraft.cultist_hunt.retreated"));
        }
        return true;
    }

    private static void spawnBoss(ServerLevel level, ServerPlayer player, PlayerQuestData quests, BlockPos site) {
        if (!level.isPositionEntityTicking(site)) return;
        BlockPos spot = findGround(level, site);
        if (spot == null) {
            // El terreno real no sirve (agua, lava, construcciones cerradas...): se marca otro lugar
            BlockPos other = findSite(level, player.blockPosition());
            if (other != null) {
                player.sendSystemMessage(Component.translatable("tenseicraft.cultist_hunt.moved"));
                mark(player, quests, other);
            }
            return;
        }

        CultistBossEntity boss = ModEntities.CULTIST.get().create(level);
        if (boss == null) return;
        boss.moveTo(spot.getX() + 0.5D, spot.getY(), spot.getZ() + 0.5D, level.getRandom().nextFloat() * 360.0F, 0.0F);
        boss.finalizeSpawn(level, level.getCurrentDifficultyAt(spot), MobSpawnType.EVENT, null);
        boss.getPersistentData().putUUID(TAG_HUNT_OWNER, player.getUUID());
        if (!level.addFreshEntity(boss)) return;
        boss.setTarget(player);
        ACTIVE.put(player.getUUID(), new ActiveHunt(boss));

        level.sendParticles(ParticleTypes.REVERSE_PORTAL, boss.getX(), boss.getY() + 1.0D, boss.getZ(), 80, 0.8D, 1.0D, 0.8D, 0.2D);
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, boss.getX(), boss.getY() + 0.5D, boss.getZ(), 40, 1.2D, 0.4D, 1.2D, 0.05D);
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(boss) > FIGHT_RADIUS * FIGHT_RADIUS) continue;
            p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 70, 20));
            p.connection.send(new ClientboundSetTitleTextPacket(Component.translatable("tenseicraft.abyss.cultist_spawn.title")));
            p.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("tenseicraft.cultist_hunt.spawn.subtitle")));
            p.sendSystemMessage(Component.translatable("tenseicraft.cultist_hunt.spawn.chat"));
            p.playNotifySound(SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.0F, 0.8F);
        }
    }

    /** Suelo firme y despejado en un radio de 12 bloques del punto marcado. */
    @Nullable
    private static BlockPos findGround(ServerLevel level, BlockPos site) {
        for (int radius = 0; radius <= 12; radius += 2) {
            for (int i = 0; i < (radius == 0 ? 1 : 12); i++) {
                double angle = Math.PI * 2.0D * i / 12.0D;
                int x = site.getX() + (int) Math.round(Math.cos(angle) * radius);
                int z = site.getZ() + (int) Math.round(Math.sin(angle) * radius);
                if (!level.hasChunk(x >> 4, z >> 4)) continue;
                BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
                BlockState ground = level.getBlockState(pos.below());
                if (ground.blocksMotion() && ground.getFluidState().isEmpty()
                        && level.getBlockState(pos).getFluidState().isEmpty()
                        && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                        && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()) {
                    return pos;
                }
            }
        }
        return null;
    }

    private static double horizontalDistance(Entity entity, BlockPos pos) {
        return Math.hypot(entity.getX() - (pos.getX() + 0.5D), entity.getZ() - (pos.getZ() + 0.5D));
    }

    private static void retreat(CultistBossEntity boss) {
        if (boss.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.REVERSE_PORTAL, boss.getX(), boss.getY() + 1.0D, boss.getZ(), 60, 0.5D, 1.0D, 0.5D, 0.15D);
            sl.playSound(null, boss.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.2F, 0.6F);
        }
        boss.discard();
    }

    private static void dismissBoss(UUID ownerId) {
        ActiveHunt hunt = ACTIVE.remove(ownerId);
        if (hunt != null && hunt.boss.isAlive()) retreat(hunt.boss);
    }

    /** Un Cultista de la misión guardado en disco quedó sin encuentro: aparecerá otro al acercarse a la marca. */
    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !event.loadedFromDisk()) return;
        if (event.getEntity() instanceof CultistBossEntity boss && boss.getPersistentData().hasUUID(TAG_HUNT_OWNER)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        ACTIVE.clear();
    }

    // --- Victoria ---

    /** Cualquier Cultista vencido cuenta para los Segadores con la misión que estén en el combate. */
    public static void onCultistDefeated(CultistBossEntity boss) {
        if (!(boss.level() instanceof ServerLevel level)) return;
        ACTIVE.values().removeIf(h -> h.boss == boss);
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator() || player.distanceToSqr(boss) > FIGHT_RADIUS * FIGHT_RADIUS) continue;
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            data.setCultistBossDefeated(true);
            PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
            if (quests.isQuestActive(QUEST_ID)) {
                // El golpe final ya pudo completar la misión desde QuestEvents: no se repite el aviso
                if (!quests.isCompleted(QUEST_ID)) {
                    quests.setProgress(QUEST_ID, 1);
                    ModNetworking.sendQuestToast(player, QUEST_TITLE, "1/1", true);
                }
                quests.clearQuestTargetPos(QUEST_ID);
                teachConnectRealities(player);
            }
            ModNetworking.syncQuestsToPlayer(player);
            ModNetworking.syncToPlayer(player);
        }
    }

    /** @return true si la técnica es nueva para el jugador. */
    public static boolean teachConnectRealities(ServerPlayer player) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        SpiritualTechnique tech = SpiritualTechnique.CONNECT_REALITIES;
        if (data == null || data.hasSkill(tech.getId())) return false;
        data.unlockSkill(tech.getId());
        ModNetworking.syncToPlayer(player);
        player.sendSystemMessage(Component.translatable("tenseicraft.cultist_hunt.learned",
                tech.getDisplayNameComponent(), tech.getSequenceDisplay()));
        player.sendSystemMessage(Component.translatable("tenseicraft.cultist_hunt.learned_hint"));
        player.playNotifySound(SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1.0F, 1.2F);
        return true;
    }

    /** Quien venció al Cultista con la versión anterior de la misión recibe la técnica al entrar. */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (data.hasReceivedSpiritualSword() && (quests.isQuestClaimed(QUEST_ID) || quests.isCompleted(QUEST_ID))) {
            teachConnectRealities(player);
        }
    }

    // --- Comandos de prueba ---

    /** Marca la misión a pocos bloques del jugador para que el Cultista aparezca enseguida. */
    public static boolean startNearby(ServerPlayer player) {
        if (player.level().dimension() != Level.OVERWORLD) return false;
        reset(player);
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        quests.acceptQuest(QUEST_ID);
        mark(player, quests, player.blockPosition().relative(player.getDirection(), 16));
        return true;
    }

    public static void reset(ServerPlayer player) {
        dismissBoss(player.getUUID());
        player.getData(ModAttachments.PLAYER_QUEST_DATA).forget(QUEST_ID);
        ModNetworking.syncQuestsToPlayer(player);
    }
}
