package com.pablo.tenseicraft.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.GreekGod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.entities.CultistBossEntity;
import com.pablo.tenseicraft.entities.ReimuBossEntity;
import com.pablo.tenseicraft.entities.UndeadAdventurerBossEntity;
import com.pablo.tenseicraft.entities.WindMasterBossEntity;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.world.dimension.ModDimensions;
import com.pablo.tenseicraft.world.trial.WarGodTrialManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Pillager;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.monster.Vindicator;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.monster.WitherSkeleton;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Gestiona el camino de los Heraldos de los Dioses:
 * - Llamados periódicos con rayo visual y confirmación interactiva en chat (ignorar no penaliza la ascensión).
 * - Audiencia breve en el Plano Astral con el Dios Patrón.
 * - Cacería de una Entidad Impura (siempre +1 rango por encima del jugador) en una ubicación segura del Overworld.
 * - Protección mutua de carga (~5s) para jugador y criatura, recompensa de +25 Afinidad Divina y regreso automático.
 * - Hitos: 100 Afinidad (x2 puntos por nivel retroactivos) y 200 Afinidad (Habilidad única del Dios + 50% Resistencia Mágica).
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public class DivineHeraldManager {

    public static final int AFFINITY_PER_ERRAND = 25;
    private static final int CALL_EXPIRY_TICKS = 45 * 20;      // 45 segundos para responder
    private static final int AUDIENCE_DURATION_TICKS = 6 * 20; // 6 segundos en Plano Astral
    private static final int LOAD_GRACE_TICKS = 5 * 20;        // 5 segundos de protección mutua
    private static final int RETURN_DELAY_TICKS = 8 * 20;      // 8 segundos tras vencer para volver
    private static final int HERALD_ARENA_Z = 256;
    private static final int ARENA_SPACING = 64;

    private static final AtomicInteger NEXT_ARENA_INDEX = new AtomicInteger(0);

    private record ImpureTemplate(EntityType<? extends Mob> type) {}

    private static final List<ImpureTemplate> LOW_RANK_IMPURES = List.of(
            new ImpureTemplate(EntityType.SKELETON),
            new ImpureTemplate(EntityType.ZOMBIE),
            new ImpureTemplate(EntityType.SPIDER),
            new ImpureTemplate(EntityType.PILLAGER)
    );

    private static final List<ImpureTemplate> HIGH_RANK_IMPURES = List.of(
            new ImpureTemplate(EntityType.SKELETON),
            new ImpureTemplate(EntityType.ZOMBIE),
            new ImpureTemplate(EntityType.PILLAGER),
            new ImpureTemplate(EntityType.VINDICATOR),
            new ImpureTemplate(EntityType.WITCH),
            new ImpureTemplate(EntityType.BLAZE),
            new ImpureTemplate(EntityType.ENDERMAN),
            new ImpureTemplate(EntityType.WITHER_SKELETON)
    );

    private static class PendingCall {
        final GreekGod god;
        long remainingTicks;

        PendingCall(GreekGod god, long remainingTicks) {
            this.god = god;
            this.remainingTicks = remainingTicks;
        }
    }

    private static class AstralAudience {
        final GreekGod god;
        final ResourceKey<Level> returnDim;
        final double returnX;
        final double returnY;
        final double returnZ;
        final float returnYRot;
        final float returnXRot;
        final int centerX;
        final com.pablo.tenseicraft.divine.DivineErrandManager.Kind kind;
        int tickCounter = 0;

        AstralAudience(GreekGod god, ResourceKey<Level> returnDim, double returnX, double returnY, double returnZ,
                       float returnYRot, float returnXRot, int centerX, com.pablo.tenseicraft.divine.DivineErrandManager.Kind kind) {
            this.kind = kind;
            this.god = god;
            this.returnDim = returnDim;
            this.returnX = returnX;
            this.returnY = returnY;
            this.returnZ = returnZ;
            this.returnYRot = returnYRot;
            this.returnXRot = returnXRot;
            this.centerX = centerX;
        }
    }

    private static class ActiveErrand {
        final GreekGod god;
        final UUID mobUuid;
        final Component impureName;
        final ThreatLevel targetThreat;
        final ResourceKey<Level> returnDim;
        final double returnX;
        final double returnY;
        final double returnZ;
        final float returnYRot;
        final float returnXRot;
        int graceTicksRemaining = LOAD_GRACE_TICKS;
        boolean completed = false;
        int returnTicksRemaining = 0;
        int abandonFailTicks = 0;

        ActiveErrand(GreekGod god, UUID mobUuid, Component impureName, ThreatLevel targetThreat,
                     ResourceKey<Level> returnDim, double returnX, double returnY, double returnZ,
                     float returnYRot, float returnXRot) {
            this.god = god;
            this.mobUuid = mobUuid;
            this.impureName = impureName;
            this.targetThreat = targetThreat;
            this.returnDim = returnDim;
            this.returnX = returnX;
            this.returnY = returnY;
            this.returnZ = returnZ;
            this.returnYRot = returnYRot;
            this.returnXRot = returnXRot;
        }
    }

    private static final Map<UUID, PendingCall> PENDING_CALLS = new HashMap<>();
    private static final Map<UUID, AstralAudience> ACTIVE_AUDIENCES = new HashMap<>();
    private static final Map<UUID, ActiveErrand> ACTIVE_ERRANDS = new HashMap<>();
    private static final Map<UUID, Long> NEXT_CALL_TICK = new HashMap<>();
    private static int serverTickPulse = 0;

    public static boolean isBusyWithGod(UUID playerUuid) {
        return PENDING_CALLS.containsKey(playerUuid)
                || ACTIVE_AUDIENCES.containsKey(playerUuid)
                || ACTIVE_ERRANDS.containsKey(playerUuid)
                || com.pablo.tenseicraft.divine.DivineErrandManager.isBusy(playerUuid)
                || com.pablo.tenseicraft.divine.DivineTrialManager.isInTrial(playerUuid);
    }

    public static ThreatLevel getNextImpureThreat(AdventurerRank playerRank) {
        if (playerRank == null) return ThreatLevel.E;
        return switch (playerRank) {
            case F -> ThreatLevel.E;
            case E -> ThreatLevel.D;
            case D -> ThreatLevel.C;
            case C -> ThreatLevel.B;
            case B -> ThreatLevel.A;
            case A -> ThreatLevel.HAZARD;
        };
    }

    // -------------------------------------------------------------------------
    // 1. CICLO PRINCIPAL DEL SERVIDOR
    // -------------------------------------------------------------------------
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server == null) return;

        serverTickPulse++;
        boolean checkEligibility = (serverTickPulse % 40 == 0);

        if (checkEligibility) {
            long overworldTick = server.overworld().getGameTime();
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                tickCallScheduler(player, overworldTick);
            }
        }

        tickPendingCalls(server);
        tickAstralAudiences(server);
        tickActiveErrands(server);
    }

    private static void tickCallScheduler(ServerPlayer player, long gameTime) {
        UUID uuid = player.getUUID();
        if (isBusyWithGod(uuid) || WarGodTrialManager.isInTrial(uuid)
                || com.pablo.tenseicraft.divine.DivineRivalryManager.isInDuel(uuid)) return;
        if (!player.isAlive() || player.isSpectator()) return;

        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || !data.hasDivineBlessingUnlocked() || data.getPatronGod() == null) return;
        if (data.hasDivineOffering()) return;
        if (data.getDivineAffinity() >= PlayerRpgData.MAX_DIVINE_AFFINITY && data.getPendingDivineTrial() == 0) return;
        if (!player.level().dimension().equals(Level.OVERWORLD)) return;

        Long scheduledAt = NEXT_CALL_TICK.get(uuid);
        if (scheduledAt == null) {
            long firstDelay = 6000L + player.getRandom().nextInt(4800); // 5 a 9 minutos
            NEXT_CALL_TICK.put(uuid, gameTime + firstDelay);
            return;
        }

        if (gameTime < scheduledAt) return;
        if (isInBossFight(player)) {
            NEXT_CALL_TICK.put(uuid, gameTime + 600L);
            return;
        }

        triggerDivineCall(player, false);
    }

    private static boolean isInBossFight(ServerPlayer player) {
        AABB box = player.getBoundingBox().inflate(48.0D);
        List<LivingEntity> bosses = player.level().getEntitiesOfClass(LivingEntity.class, box, e ->
                e.isAlive() && (e instanceof ReimuBossEntity
                        || e instanceof CultistBossEntity
                        || e instanceof WindMasterBossEntity
                        || e instanceof UndeadAdventurerBossEntity));
        return !bosses.isEmpty();
    }

    /**
     * Envía el llamado del Dios con un rayo puramente visual alrededor del jugador y un mensaje interactivo en el chat.
     */
    public static boolean triggerDivineCall(ServerPlayer player, boolean forced) {
        if (player == null || !player.isAlive()) return false;
        UUID uuid = player.getUUID();

        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || !data.hasDivineBlessingUnlocked()) {
            if (forced) {
                player.sendSystemMessage(Component.translatable("tenseicraft.herald.need_blessing"));
            }
            return false;
        }
        GreekGod god = data.getPatronGod();
        if (god == null) {
            if (forced) {
                player.sendSystemMessage(Component.translatable("tenseicraft.herald.no_patron_god"));
            }
            return false;
        }

        if (ACTIVE_AUDIENCES.containsKey(uuid) || ACTIVE_ERRANDS.containsKey(uuid) || WarGodTrialManager.isInTrial(uuid)) {
            if (forced) {
                player.sendSystemMessage(Component.translatable("tenseicraft.herald.already_busy"));
            }
            return false;
        }

        if (!player.level().dimension().equals(Level.OVERWORLD)) {
            if (forced) {
                player.sendSystemMessage(Component.translatable("tenseicraft.herald.overworld_only"));
            }
            return false;
        }

        spawnVisualCallLightning(player);

        PENDING_CALLS.put(uuid, new PendingCall(god, CALL_EXPIRY_TICKS));
        scheduleNextCallCooldown(player);

        player.sendSystemMessage(Component.empty());
        player.sendSystemMessage(Component.translatable("tenseicraft.herald.call.header"));
        player.sendSystemMessage(Component.translatable("tenseicraft.herald.call.prompt",
                god.getBadge(), god.getPronounComponent()).withStyle(ChatFormatting.YELLOW));

        MutableComponent acceptBtn = Component.translatable("tenseicraft.herald.call.accept_btn")
                .withStyle(style -> style
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/tc god accept"))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                Component.translatable("tenseicraft.herald.call.accept_hover",
                                        god.getDisplayNameComponent(), AFFINITY_PER_ERRAND))));

        MutableComponent declineBtn = Component.translatable("tenseicraft.herald.call.decline_btn")
                .withStyle(style -> style
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/tc god decline"))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                Component.translatable("tenseicraft.herald.call.decline_hover"))));

        player.sendSystemMessage(acceptBtn.append(Component.literal("   ")).append(declineBtn));
        player.sendSystemMessage(Component.translatable("tenseicraft.herald.call.expiry_hint"));
        player.sendSystemMessage(Component.empty());
        return true;
    }

    private static void spawnVisualCallLightning(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        RandomSource rand = player.getRandom();
        double angle = rand.nextDouble() * Math.PI * 2.0D;
        double dist = 4.5D + rand.nextDouble() * 2.5D;
        double lx = player.getX() + Math.cos(angle) * dist;
        double lz = player.getZ() + Math.sin(angle) * dist;
        int ly = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(lx), (int) Math.floor(lz));

        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt != null) {
            bolt.moveTo(lx, ly, lz);
            bolt.setVisualOnly(true);
            level.addFreshEntity(bolt);
        }
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 1.0f, 1.3f);
    }

    private static void scheduleNextCallCooldown(ServerPlayer player) {
        long overworldTick = player.getServer().overworld().getGameTime();
        long delay = 8400L + player.getRandom().nextInt(4800); // 7 a 11 minutos
        NEXT_CALL_TICK.put(player.getUUID(), overworldTick + delay);
    }

    private static void tickPendingCalls(MinecraftServer server) {
        if (PENDING_CALLS.isEmpty()) return;
        Iterator<Map.Entry<UUID, PendingCall>> it = PENDING_CALLS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, PendingCall> entry = it.next();
            PendingCall call = entry.getValue();
            call.remainingTicks--;
            if (call.remainingTicks <= 0) {
                it.remove();
                ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
                if (player != null) {
                    player.sendSystemMessage(Component.translatable("tenseicraft.herald.call.expired",
                            call.god.getDisplayNameComponent()));
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // 2. RESPUESTAS DE JUGADOR (/tc god accept | decline | return | abandon)
    // -------------------------------------------------------------------------
    public static boolean acceptCall(ServerPlayer player) {
        if (player == null) return false;
        UUID uuid = player.getUUID();
        PendingCall call = PENDING_CALLS.get(uuid);
        if (call == null) {
            player.sendSystemMessage(Component.translatable("tenseicraft.herald.no_pending_call"));
            return false;
        }
        if (ACTIVE_AUDIENCES.containsKey(uuid) || ACTIVE_ERRANDS.containsKey(uuid) || WarGodTrialManager.isInTrial(uuid)) {
            player.sendSystemMessage(Component.translatable("tenseicraft.herald.already_busy_audience"));
            return false;
        }
        if (!player.level().dimension().equals(Level.OVERWORLD)) {
            player.sendSystemMessage(Component.translatable("tenseicraft.herald.overworld_accept_only"));
            return false;
        }

        ServerLevel astralLevel = player.getServer().getLevel(ModDimensions.ASTRAL_LEVEL);
        if (astralLevel == null) {
            player.sendSystemMessage(Component.translatable("tenseicraft.herald.astral_unavailable"));
            return false;
        }

        PENDING_CALLS.remove(uuid);

        ResourceKey<Level> returnDim = player.level().dimension();
        double rx = player.getX();
        double ry = player.getY();
        double rz = player.getZ();
        float ryRot = player.getYRot();
        float rxRot = player.getXRot();

        int centerX = NEXT_ARENA_INDEX.getAndIncrement() * ARENA_SPACING;
        buildAstralChamber(astralLevel, centerX, HERALD_ARENA_Z);

        player.teleportTo(astralLevel, centerX + 0.5D, 65.0D, HERALD_ARENA_Z + 0.5D, Set.of(), 0.0f, 0.0f);
        player.resetFallDistance();
        astralLevel.playSound(null, centerX + 0.5D, 65.0D, HERALD_ARENA_Z + 0.5D,
                SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 0.8f, 1.35f);

        AstralAudience session = new AstralAudience(call.god, returnDim, rx, ry, rz, ryRot, rxRot, centerX,
                com.pablo.tenseicraft.divine.DivineErrandManager.chooseKind(player));
        ACTIVE_AUDIENCES.put(uuid, session);

        player.sendSystemMessage(Component.empty());
        player.sendSystemMessage(call.god.getChatPrefix()
                .append(Component.translatable("tenseicraft.herald.audience.greeting")
                        .withStyle(ChatFormatting.GOLD)));
        return true;
    }

    public static boolean declineCall(ServerPlayer player) {
        if (player == null) return false;
        PendingCall removed = PENDING_CALLS.remove(player.getUUID());
        if (removed == null) {
            player.sendSystemMessage(Component.translatable("tenseicraft.herald.no_pending_call_short"));
            return false;
        }
        player.sendSystemMessage(Component.translatable("tenseicraft.herald.call.declined",
                removed.god.getDisplayNameComponent()));
        return true;
    }

    public static boolean returnFromCompletedErrand(ServerPlayer player) {
        if (player == null) return false;
        if (com.pablo.tenseicraft.divine.DivineErrandManager.returnNow(player)) return true;
        ActiveErrand errand = ACTIVE_ERRANDS.get(player.getUUID());
        if (errand == null || !errand.completed) {
            player.sendSystemMessage(Component.translatable("tenseicraft.herald.no_pending_return"));
            return false;
        }
        ACTIVE_ERRANDS.remove(player.getUUID());
        teleportBackToOrigin(player, errand.returnDim, errand.returnX, errand.returnY, errand.returnZ,
                errand.returnYRot, errand.returnXRot);
        player.sendSystemMessage(Component.translatable("tenseicraft.herald.returned_safely"));
        return true;
    }

    public static boolean abandonErrand(ServerPlayer player) {
        if (player == null) return false;
        if (com.pablo.tenseicraft.divine.DivineErrandManager.abandon(player)) return true;
        ActiveErrand errand = ACTIVE_ERRANDS.remove(player.getUUID());
        if (errand == null) {
            player.sendSystemMessage(Component.translatable("tenseicraft.herald.no_active_errand"));
            return false;
        }
        discardErrandMob(player.getServer(), errand.mobUuid);
        teleportBackToOrigin(player, errand.returnDim, errand.returnX, errand.returnY, errand.returnZ,
                errand.returnYRot, errand.returnXRot);
        player.sendSystemMessage(Component.translatable("tenseicraft.herald.errand.abandoned"));
        return true;
    }

    // -------------------------------------------------------------------------
    // 3. AUDIENCIA ASTRAL Y DESPLIEGUE DE CRIATURA IMPURA
    // -------------------------------------------------------------------------
    private static void buildAstralChamber(ServerLevel level, int centerX, int centerZ) {
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                int x = centerX + dx;
                int z = centerZ + dz;
                level.setBlockAndUpdate(new BlockPos(x, 64, z), Blocks.BARRIER.defaultBlockState());
                level.setBlockAndUpdate(new BlockPos(x, 69, z), Blocks.BARRIER.defaultBlockState());
                for (int y = 65; y <= 68; y++) {
                    if (dx == -4 || dx == 4 || dz == -4 || dz == 4) {
                        level.setBlockAndUpdate(new BlockPos(x, y, z), Blocks.BARRIER.defaultBlockState());
                    } else {
                        level.setBlockAndUpdate(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
                    }
                }
            }
        }
    }

    private static void tickAstralAudiences(MinecraftServer server) {
        if (ACTIVE_AUDIENCES.isEmpty()) return;
        Iterator<Map.Entry<UUID, AstralAudience>> it = ACTIVE_AUDIENCES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, AstralAudience> entry = it.next();
            UUID uuid = entry.getKey();
            AstralAudience session = entry.getValue();
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player == null || !player.isAlive()) {
                it.remove();
                continue;
            }

            session.tickCounter++;

            if (session.tickCounter % 15 == 0 && player.level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.END_ROD,
                        player.getX(), player.getY() + 1.2D, player.getZ(), 10, 1.4D, 0.8D, 1.4D, 0.02D);
            }

            if (session.tickCounter == 45) {
                PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
                ThreatLevel nextThreat = getNextImpureThreat(data != null ? data.getRank() : AdventurerRank.F);
                Component briefing = switch (session.kind) {
                    case DEFENSE -> Component.translatable("tenseicraft.herald.audience.briefing_defense");
                    case OFFERING -> Component.translatable("tenseicraft.herald.audience.briefing_offering");
                    case TRIAL -> Component.translatable(data != null && data.getPendingDivineTrial() == 2
                            ? "tenseicraft.herald.audience.briefing_avatar" : "tenseicraft.herald.audience.briefing_relic");
                    case HUNT -> Component.translatable("tenseicraft.herald.audience.briefing", nextThreat.getShortBadge());
                };
                player.sendSystemMessage(session.god.getChatPrefix()
                        .append(briefing.copy().withStyle(ChatFormatting.YELLOW)));
                player.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.9f, 1.15f);
            }

            if (session.tickCounter >= AUDIENCE_DURATION_TICKS) {
                it.remove();
                if (session.kind != com.pablo.tenseicraft.divine.DivineErrandManager.Kind.HUNT) {
                    var ret = new com.pablo.tenseicraft.divine.DivineErrandManager.ReturnPoint(session.returnDim,
                            session.returnX, session.returnY, session.returnZ, session.returnYRot, session.returnXRot);
                    if (com.pablo.tenseicraft.divine.DivineErrandManager.launch(player, session.god, session.kind, ret)) {
                        continue;
                    }
                    player.sendSystemMessage(session.god.getChatPrefix().append(
                            Component.translatable("tenseicraft.herald.audience.fallback_hunt").withStyle(ChatFormatting.GRAY)));
                }
                launchImpureErrand(player, session);
            }
        }
    }

    private static void launchImpureErrand(ServerPlayer player, AstralAudience session) {
        MinecraftServer server = player.getServer();
        if (server == null) return;
        ServerLevel overworld = server.overworld();

        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        AdventurerRank playerRank = (data != null) ? data.getRank() : AdventurerRank.F;
        ThreatLevel targetThreat = getNextImpureThreat(playerRank);

        BlockPos arenaCenter = findSafeOverworldHuntPos(overworld, session.returnX, session.returnZ, player.getRandom());
        BlockPos mobSpawn = findNearbySurfacePos(overworld, arenaCenter, player.getRandom());

        Mob impureMob = spawnImpureCreature(overworld, mobSpawn, player, playerRank, targetThreat);
        if (impureMob == null) {
            teleportBackToOrigin(player, session.returnDim, session.returnX, session.returnY, session.returnZ,
                    session.returnYRot, session.returnXRot);
            player.sendSystemMessage(Component.translatable("tenseicraft.herald.errand.spawn_failed"));
            return;
        }

        double dx = impureMob.getX() - (arenaCenter.getX() + 0.5D);
        double dz = impureMob.getZ() - (arenaCenter.getZ() + 0.5D);
        float lookYaw = (float) (Math.toDegrees(Math.atan2(-dx, dz)));

        player.teleportTo(overworld, arenaCenter.getX() + 0.5D, arenaCenter.getY() + 0.1D, arenaCenter.getZ() + 0.5D,
                Set.of(), lookYaw, 0.0f);
        player.resetFallDistance();

        Component impureName = Component.translatable("tenseicraft.herald.impure_name", impureMob.getType().getDescription());
        ACTIVE_ERRANDS.put(player.getUUID(), new ActiveErrand(
                session.god, impureMob.getUUID(), impureName, targetThreat,
                session.returnDim, session.returnX, session.returnY, session.returnZ,
                session.returnYRot, session.returnXRot
        ));

        overworld.playSound(null, arenaCenter, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0f, 1.0f);
        player.sendSystemMessage(Component.empty());
        player.sendSystemMessage(Component.translatable("tenseicraft.herald.errand.teleported",
                impureName.copy().withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
                targetThreat.getBadge()));
        player.sendSystemMessage(Component.translatable("tenseicraft.herald.errand.grace_notice"));

        MutableComponent abandonBtn = Component.translatable("tenseicraft.herald.errand.abandon_btn")
                .withStyle(style -> style
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/tc god abandon"))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                Component.translatable("tenseicraft.herald.errand.abandon_hover"))));
        player.sendSystemMessage(abandonBtn);
        player.sendSystemMessage(Component.empty());
    }

    private static BlockPos findSafeOverworldHuntPos(ServerLevel level, double originX, double originZ, RandomSource rand) {
        int minY = level.getMinBuildHeight() + 5;
        int maxY = level.getMaxBuildHeight() - 6;

        // 1. Intento principal: 250 - 500 bloques de distancia en superficie firme y seca
        for (int attempt = 0; attempt < 24; attempt++) {
            double angle = rand.nextDouble() * Math.PI * 2.0D;
            double dist = 250.0D + rand.nextDouble() * 250.0D;
            int bx = (int) Math.round(originX + Math.cos(angle) * dist);
            int bz = (int) Math.round(originZ + Math.sin(angle) * dist);
            BlockPos candidate = validateSurfaceColumn(level, bx, bz, minY, maxY);
            if (candidate != null) {
                return candidate;
            }
        }

        // 2. Respaldo más cercano: 90 - 180 bloques
        for (int attempt = 0; attempt < 16; attempt++) {
            double angle = rand.nextDouble() * Math.PI * 2.0D;
            double dist = 90.0D + rand.nextDouble() * 90.0D;
            int bx = (int) Math.round(originX + Math.cos(angle) * dist);
            int bz = (int) Math.round(originZ + Math.sin(angle) * dist);
            BlockPos candidate = validateSurfaceColumn(level, bx, bz, minY, maxY);
            if (candidate != null) {
                return candidate;
            }
        }

        // 3. Respaldo seguro sobre origen
        int ox = (int) Math.round(originX);
        int oz = (int) Math.round(originZ);
        level.getChunk(ox >> 4, oz >> 4);
        int oy = Math.max(minY, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, ox, oz));
        return new BlockPos(ox, oy, oz);
    }

    private static BlockPos validateSurfaceColumn(ServerLevel level, int bx, int bz, int minY, int maxY) {
        level.getChunk(bx >> 4, bz >> 4);
        int topY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
        if (topY <= minY || topY >= maxY) return null;

        BlockPos feet = new BlockPos(bx, topY, bz);
        BlockPos ground = feet.below();
        BlockPos head = feet.above();

        BlockState groundState = level.getBlockState(ground);
        BlockState feetState = level.getBlockState(feet);
        BlockState headState = level.getBlockState(head);

        if (!groundState.blocksMotion() || !groundState.getFluidState().isEmpty()) return null;
        if (groundState.is(Blocks.LAVA) || groundState.is(Blocks.WATER)
                || groundState.is(Blocks.MAGMA_BLOCK) || groundState.is(Blocks.CACTUS)
                || groundState.is(Blocks.POWDER_SNOW) || groundState.is(Blocks.FIRE)) {
            return null;
        }
        if (!feetState.getFluidState().isEmpty() || feetState.blocksMotion()) return null;
        if (!headState.getFluidState().isEmpty() || headState.blocksMotion()) return null;
        return feet;
    }

    private static BlockPos findNearbySurfacePos(ServerLevel level, BlockPos center, RandomSource rand) {
        int minY = level.getMinBuildHeight() + 5;
        int maxY = level.getMaxBuildHeight() - 6;
        for (int attempt = 0; attempt < 16; attempt++) {
            double angle = rand.nextDouble() * Math.PI * 2.0D;
            double dist = 7.0D + rand.nextDouble() * 4.0D;
            int bx = (int) Math.round(center.getX() + Math.cos(angle) * dist);
            int bz = (int) Math.round(center.getZ() + Math.sin(angle) * dist);
            BlockPos candidate = validateSurfaceColumn(level, bx, bz, minY, maxY);
            if (candidate != null) {
                return candidate;
            }
        }
        return center.offset(6, 0, 6);
    }

    private static Mob spawnImpureCreature(ServerLevel level, BlockPos pos, ServerPlayer owner,
                                            AdventurerRank playerRank, ThreatLevel targetThreat) {
        List<ImpureTemplate> pool = (playerRank.getIndex() >= AdventurerRank.D.getIndex())
                ? HIGH_RANK_IMPURES
                : LOW_RANK_IMPURES;
        ImpureTemplate template = pool.get(level.getRandom().nextInt(pool.size()));

        Mob mob = template.type().create(level);
        if (mob == null) return null;

        mob.moveTo(pos.getX() + 0.5D, pos.getY() + 0.1D, pos.getZ() + 0.5D, level.getRandom().nextFloat() * 360.0F, 0.0F);
        mob.setPersistenceRequired();
        mob.getPersistentData().putBoolean("RpgMobScaled", true);
        mob.getPersistentData().putBoolean("ImpureDivineTarget", true);
        mob.getPersistentData().putUUID("ImpureOwnerUuid", owner.getUUID());
        mob.getPersistentData().putInt("ImpureThreatOrdinal", targetThreat.ordinal());

        // Equipar armas coherentes para que nunca aparezcan desarmados o sin arco
        equipImpureGear(mob, targetThreat);

        // Escalar atributos al nivel de amenaza (siempre +1 rango respecto al jugador)
        double scaledHp = Math.max(24.0D, targetThreat.getMinHp() * 1.15D);
        double scaledDmg = Math.max(5.0D, targetThreat.getMinDamage() * 1.05D);
        double scaledArmor = Math.min(14.0D, targetThreat.ordinal() * 2.0D);

        AttributeInstance maxHp = mob.getAttribute(Attributes.MAX_HEALTH);
        if (maxHp != null) {
            maxHp.setBaseValue(Math.max(maxHp.getBaseValue(), scaledHp));
            mob.setHealth((float) maxHp.getValue());
        }
        AttributeInstance atk = mob.getAttribute(Attributes.ATTACK_DAMAGE);
        if (atk != null) {
            atk.setBaseValue(Math.max(atk.getBaseValue(), scaledDmg));
        }
        AttributeInstance armor = mob.getAttribute(Attributes.ARMOR);
        if (armor != null) {
            armor.setBaseValue(Math.max(armor.getBaseValue(), scaledArmor));
        }
        AttributeInstance follow = mob.getAttribute(Attributes.FOLLOW_RANGE);
        if (follow != null) {
            follow.setBaseValue(Math.max(follow.getBaseValue(), 48.0D));
        }
        AttributeInstance speed = mob.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.setBaseValue(speed.getBaseValue() * 1.08D);
        }

        Component impureDisplayComp = Component.translatable("tenseicraft.herald.impure_name", mob.getType().getDescription());
        mob.setCustomName(Component.literal("§5✦ ")
                .append(impureDisplayComp.copy().withStyle(ChatFormatting.RED, ChatFormatting.BOLD))
                .append(" ")
                .append(targetThreat.getShortBadge()));
        mob.setCustomNameVisible(true);
        mob.addEffect(new MobEffectInstance(MobEffects.GLOWING, 12000, 0, false, false, false));

        level.addFreshEntity(mob);
        return mob;
    }

    private static void equipImpureGear(Mob mob, ThreatLevel threat) {
        if (mob instanceof Skeleton) {
            mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        } else if (mob instanceof WitherSkeleton) {
            mob.setItemSlot(EquipmentSlot.MAINHAND,
                    new ItemStack(threat.ordinal() >= ThreatLevel.B.ordinal() ? Items.DIAMOND_SWORD : Items.IRON_SWORD));
        } else if (mob instanceof Pillager) {
            mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.CROSSBOW));
        } else if (mob instanceof Vindicator) {
            mob.setItemSlot(EquipmentSlot.MAINHAND,
                    new ItemStack(threat.ordinal() >= ThreatLevel.B.ordinal() ? Items.DIAMOND_AXE : Items.IRON_AXE));
        } else if (mob instanceof Zombie) {
            mob.setItemSlot(EquipmentSlot.MAINHAND,
                    new ItemStack(threat.ordinal() >= ThreatLevel.C.ordinal() ? Items.DIAMOND_SWORD : Items.IRON_SWORD));
        }
        // Proteger cabeza frente al sol si es no-muerto (aunque también apagamos su fuego mientras dure el encargo)
        if (mob instanceof Skeleton || mob instanceof Zombie || mob instanceof WitherSkeleton) {
            mob.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
        }
        if (mob instanceof Spider || mob instanceof Witch || mob instanceof Blaze || mob instanceof EnderMan) {
            // Sin arma requerida
        }
    }

    // -------------------------------------------------------------------------
    // 4. PROTECCIÓN DE CARGA, COMBATE, VICTORIA Y REGRESO
    // -------------------------------------------------------------------------
    private static void tickActiveErrands(MinecraftServer server) {
        if (ACTIVE_ERRANDS.isEmpty()) return;
        Iterator<Map.Entry<UUID, ActiveErrand>> it = ACTIVE_ERRANDS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, ActiveErrand> entry = it.next();
            UUID uuid = entry.getKey();
            ActiveErrand errand = entry.getValue();
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player == null) {
                it.remove();
                discardErrandMob(server, errand.mobUuid);
                continue;
            }

            if (errand.completed) {
                errand.returnTicksRemaining--;
                if (errand.returnTicksRemaining % 20 == 0 && errand.returnTicksRemaining > 0) {
                    int secs = errand.returnTicksRemaining / 20;
                    player.displayClientMessage(Component.translatable("tenseicraft.herald.errand.returning_countdown", secs), true);
                }
                if (errand.returnTicksRemaining <= 0) {
                    it.remove();
                    teleportBackToOrigin(player, errand.returnDim, errand.returnX, errand.returnY, errand.returnZ,
                            errand.returnYRot, errand.returnXRot);
                    player.sendSystemMessage(Component.translatable("tenseicraft.herald.returned_safely"));
                }
                continue;
            }

            if (!player.isAlive()) {
                it.remove();
                discardErrandMob(server, errand.mobUuid);
                continue;
            }

            Entity mobEntity = server.overworld().getEntity(errand.mobUuid);
            if (!(mobEntity instanceof Mob mob) || !mob.isAlive()) {
                // Evita quedarse colgado si la entidad desaparece por causa ajena
                errand.abandonFailTicks++;
                if (errand.abandonFailTicks > 60) {
                    it.remove();
                    teleportBackToOrigin(player, errand.returnDim, errand.returnX, errand.returnY, errand.returnZ,
                            errand.returnYRot, errand.returnXRot);
                    player.sendSystemMessage(Component.translatable("tenseicraft.herald.errand.dissipated"));
                }
                continue;
            }
            errand.abandonFailTicks = 0;

            if (mob.isOnFire() && player.level().isDay()) {
                mob.clearFire();
            }

            if (errand.graceTicksRemaining > 0) {
                errand.graceTicksRemaining--;
                mob.setTarget(null);
                mob.getNavigation().stop();
                mob.setDeltaMovement(0.0D, Math.min(0.0D, mob.getDeltaMovement().y), 0.0D);

                if (errand.graceTicksRemaining % 20 == 0) {
                    int secs = Math.max(1, (errand.graceTicksRemaining + 19) / 20);
                    player.displayClientMessage(
                            Component.translatable("tenseicraft.herald.errand.grace_countdown", secs),
                            true);
                }

                if (errand.graceTicksRemaining == 0) {
                    mob.setTarget(player);
                    player.displayClientMessage(
                            Component.translatable("tenseicraft.herald.errand.grace_ended", errand.impureName),
                            true);
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 0.7f, 1.25f);
                }
            } else {
                if (mob.getTarget() == null) {
                    mob.setTarget(player);
                }
                if (serverTickPulse % 10 == 0 && mob.level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.WITCH,
                            mob.getX(), mob.getY() + 1.0D, mob.getZ(), 4, 0.35D, 0.5D, 0.35D, 0.02D);
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;

        // 1. Proteger al jugador en protección de carga
        if (victim instanceof ServerPlayer player) {
            ActiveErrand errand = ACTIVE_ERRANDS.get(player.getUUID());
            if (errand != null && !errand.completed && errand.graceTicksRemaining > 0) {
                event.setCanceled(true);
                return;
            }
        }

        // 2. Proteger al monstruo impuro durante la protección de carga para evitar asesinatos gratis
        if (victim.getPersistentData().getBoolean("ImpureDivineTarget")) {
            UUID ownerUuid = victim.getPersistentData().hasUUID("ImpureOwnerUuid")
                    ? victim.getPersistentData().getUUID("ImpureOwnerUuid")
                    : null;
            if (ownerUuid != null) {
                ActiveErrand errand = ACTIVE_ERRANDS.get(ownerUuid);
                if (errand != null && !errand.completed && errand.graceTicksRemaining > 0) {
                    event.setCanceled(true);
                    if (event.getSource().getEntity() instanceof ServerPlayer attacker) {
                        attacker.displayClientMessage(
                                Component.translatable("tenseicraft.herald.errand.grace_protected"),
                                true);
                    }
                }
            }
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;

        // Si muere el jugador, limpiar encargo
        if (victim instanceof ServerPlayer deadPlayer) {
            PENDING_CALLS.remove(deadPlayer.getUUID());
            ACTIVE_AUDIENCES.remove(deadPlayer.getUUID());
            ActiveErrand errand = ACTIVE_ERRANDS.remove(deadPlayer.getUUID());
            if (errand != null) {
                discardErrandMob(deadPlayer.getServer(), errand.mobUuid);
                deadPlayer.sendSystemMessage(Component.translatable("tenseicraft.herald.errand.player_died"));
            }
            return;
        }

        // Si muere la entidad impura
        if (!victim.getPersistentData().getBoolean("ImpureDivineTarget")) return;
        UUID ownerUuid = victim.getPersistentData().hasUUID("ImpureOwnerUuid")
                ? victim.getPersistentData().getUUID("ImpureOwnerUuid")
                : null;
        if (ownerUuid == null) return;

        ActiveErrand errand = ACTIVE_ERRANDS.get(ownerUuid);
        if (errand == null || errand.completed) return;

        MinecraftServer server = victim.getServer();
        if (server == null) return;
        ServerPlayer player = server.getPlayerList().getPlayer(ownerUuid);
        if (player == null) {
            ACTIVE_ERRANDS.remove(ownerUuid);
            return;
        }

        errand.completed = true;
        errand.returnTicksRemaining = RETURN_DELAY_TICKS;

        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data != null) {
            int prevAffinity = data.getDivineAffinity();
            int nextAffinity = data.addDivineAffinity(AFFINITY_PER_ERRAND);
            com.pablo.tenseicraft.quests.AdventurerPath.count(player, "herald_errands");
            int bonusXp = 100 + errand.targetThreat.ordinal() * 45;
            data.addRpgXp(player, bonusXp);

            ModAttributesHandler.updatePlayerAttributes(player);
            ModNetworking.syncToPlayer(player);

            player.sendSystemMessage(Component.empty());
            player.sendSystemMessage(Component.translatable("tenseicraft.herald.errand.completed_header"));
            player.sendSystemMessage(errand.god.getChatPrefix()
                    .append(Component.translatable("tenseicraft.herald.errand.completed_quote")
                            .withStyle(ChatFormatting.GOLD)));
            player.sendSystemMessage(Component.translatable("tenseicraft.herald.errand.affinity_reward",
                    errand.god.getDisplayNameComponent(), prevAffinity, nextAffinity,
                    PlayerRpgData.MAX_DIVINE_AFFINITY, bonusXp));

            notifyAffinityMilestones(player, errand.god, prevAffinity, nextAffinity);
        }

        MutableComponent returnBtn = Component.translatable("tenseicraft.herald.errand.return_btn")
                .withStyle(style -> style
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/tc god return"))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                Component.translatable("tenseicraft.herald.errand.return_hover"))));
        player.sendSystemMessage(Component.translatable("tenseicraft.herald.errand.auto_return", returnBtn));
        player.sendSystemMessage(Component.empty());

        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0f, 1.25f);
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        UUID uuid = player.getUUID();
        PENDING_CALLS.remove(uuid);
        ACTIVE_AUDIENCES.remove(uuid);
        ActiveErrand errand = ACTIVE_ERRANDS.remove(uuid);
        if (errand != null && player.getServer() != null) {
            discardErrandMob(player.getServer(), errand.mobUuid);
        }
        NEXT_CALL_TICK.remove(uuid);
    }

    /**
     * Anuncia los hitos de 100 Afinidad (Heraldo - x2 puntos retroactivos) y 200 Afinidad (Heraldo Supremo - Habilidad única + 50% Resistencia Mágica).
     */
    public static void notifyAffinityMilestones(ServerPlayer player, GreekGod god, int prevAffinity, int newAffinity) {
        if (player == null || god == null) return;
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null) return;

        if (prevAffinity < PlayerRpgData.DIVINE_AFFINITY_TIER1 && newAffinity >= PlayerRpgData.DIVINE_AFFINITY_TIER1) {
            player.sendSystemMessage(Component.empty());
            player.sendSystemMessage(Component.translatable("tenseicraft.herald.milestone_100.header"));
            player.sendSystemMessage(Component.translatable("tenseicraft.herald.milestone_100.desc",
                    god.getDisplayNameComponent(), data.getPendingPointsCount()));
            player.serverLevel().sendParticles(ParticleTypes.TOTEM_OF_UNDYING,
                    player.getX(), player.getY() + 1.0D, player.getZ(), 40, 0.5D, 0.7D, 0.5D, 0.15D);
            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0f, 1.1f);
        }

        if (prevAffinity < PlayerRpgData.DIVINE_AFFINITY_TIER2 && newAffinity >= PlayerRpgData.DIVINE_AFFINITY_TIER2) {
            player.sendSystemMessage(Component.empty());
            player.sendSystemMessage(Component.translatable("tenseicraft.herald.milestone_200.header"));
            player.sendSystemMessage(Component.translatable("tenseicraft.herald.milestone_200.desc",
                    god.getBadge(), god.getBlessingNameComponent()));
            player.serverLevel().sendParticles(ParticleTypes.END_ROD,
                    player.getX(), player.getY() + 1.1D, player.getZ(), 50, 0.6D, 0.9D, 0.6D, 0.08D);
            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.0f, 1.0f);
        }

        if (prevAffinity < PlayerRpgData.DIVINE_AFFINITY_RELIC && newAffinity >= PlayerRpgData.DIVINE_AFFINITY_RELIC
                && data.getDivineTrialStage() < 1) {
            player.sendSystemMessage(Component.empty());
            player.sendSystemMessage(Component.translatable("tenseicraft.herald.milestone_300.header"));
            player.sendSystemMessage(Component.translatable("tenseicraft.herald.milestone_300.desc", god.getBadge()));
            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.END_PORTAL_FRAME_FILL, SoundSource.PLAYERS, 1.0f, 0.8f);
            NEXT_CALL_TICK.put(player.getUUID(), player.getServer().overworld().getGameTime() + 1200L);
        }

        if (prevAffinity < PlayerRpgData.MAX_DIVINE_AFFINITY && newAffinity >= PlayerRpgData.MAX_DIVINE_AFFINITY) {
            player.sendSystemMessage(Component.empty());
            player.sendSystemMessage(Component.translatable("tenseicraft.herald.milestone_500.header"));
            player.sendSystemMessage(Component.translatable(data.getDivineTrialStage() >= 1
                    ? "tenseicraft.herald.milestone_500.desc" : "tenseicraft.herald.milestone_500.desc_need_relic", god.getBadge()));
            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, 0.6f, 1.2f);
            if (data.getDivineTrialStage() >= 1) {
                NEXT_CALL_TICK.put(player.getUUID(), player.getServer().overworld().getGameTime() + 1200L);
            }
        }
    }

    private static void teleportBackToOrigin(ServerPlayer player, ResourceKey<Level> returnDim,
                                             double x, double y, double z, float yRot, float xRot) {
        MinecraftServer server = player.getServer();
        if (server == null) return;
        ServerLevel targetLevel = server.getLevel(returnDim);
        if (targetLevel == null) {
            targetLevel = server.overworld();
        }
        player.teleportTo(targetLevel, x, y, z, Set.of(), yRot, xRot);
        player.resetFallDistance();
    }

    private static void discardErrandMob(MinecraftServer server, UUID mobUuid) {
        if (server == null || mobUuid == null) return;
        Entity e = server.overworld().getEntity(mobUuid);
        if (e != null) {
            e.discard();
        }
    }

    public static Component getStatusSummaryComponent(ServerPlayer player) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || !data.hasDivineBlessingUnlocked() || data.getPatronGod() == null) {
            return Component.translatable("tenseicraft.herald.status.none");
        }
        GreekGod god = data.getPatronGod();
        int aff = data.getDivineAffinity();
        Component doublePtsTag = Component.translatable(data.hasHeraldDoublePoints()
                ? "tenseicraft.herald.status.double_pts_unlocked"
                : "tenseicraft.herald.status.double_pts_locked");
        Component supremeTag = Component.translatable(data.hasDivineGodBlessingUnlocked()
                ? "tenseicraft.herald.status.supreme_unlocked"
                : "tenseicraft.herald.status.supreme_locked").copy()
                .append(Component.translatable(data.isDivineAvatar() ? "tenseicraft.herald.status.avatar"
                        : (data.hasDivineRelic() ? "tenseicraft.herald.status.relic" : "tenseicraft.herald.status.relic_locked")));
        Component state = ACTIVE_ERRANDS.containsKey(player.getUUID())
                ? Component.translatable("tenseicraft.herald.status.state_errand")
                : (ACTIVE_AUDIENCES.containsKey(player.getUUID())
                ? Component.translatable("tenseicraft.herald.status.state_audience")
                : (PENDING_CALLS.containsKey(player.getUUID())
                ? Component.translatable("tenseicraft.herald.status.state_call")
                : Component.empty()));
        return Component.translatable("tenseicraft.herald.status.summary",
                god.getBadge(), aff, PlayerRpgData.MAX_DIVINE_AFFINITY, doublePtsTag, supremeTag, state);
    }

    public static String getStatusSummary(ServerPlayer player) {
        return getStatusSummaryComponent(player).getString();
    }
}
