package com.pablo.tenseicraft.world.trial;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.advancements.ModAdvancements;
import com.pablo.tenseicraft.blocks.StatueBlock;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.GreekGod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.divine.AstralDialogue;
import com.pablo.tenseicraft.events.ModAttributesHandler;
import com.pablo.tenseicraft.events.QuestEvents;
import com.pablo.tenseicraft.init.ModBlocks;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.network.StartAstralCinematicPayload;
import com.pablo.tenseicraft.party.PartyManager;
import com.pablo.tenseicraft.story.MainStoryEvents;
import com.pablo.tenseicraft.world.dimension.ModDimensions;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public class WarGodTrialManager {

    private static final AtomicInteger NEXT_ARENA_INDEX = new AtomicInteger(0);
    private static final int ARENA_SPACING = 64;

    public enum EncounterType {
        FIRST_BLESSING,
        ASCENSION
    }

    private static class AstralSession {
        final UUID playerUuid;
        final int centerX;
        final int centerZ;
        final EncounterType type;
        final GreekGod god;
        final boolean isAscendingToB;
        boolean guardianChosen = false;
        int postChoiceTicks = 0;
        int tickCounter = 0;
        int step = 0;
        boolean dialogueDone = false;
        int dialogueDoneTick = 0;
        /** Rank A ascension with Act 3 on step 3: the Abyss audience is open and the return waits for it. */
        int abyssTalkStartTick = 0;
        boolean abyssTalkDone = false;
        int abyssTalkDoneTick = 0;

        AstralSession(UUID playerUuid, int centerX, int centerZ, EncounterType type, GreekGod god,
                boolean isAscendingToB) {
            this.playerUuid = playerUuid;
            this.centerX = centerX;
            this.centerZ = centerZ;
            this.type = type;
            this.god = god;
            this.isAscendingToB = isAscendingToB;
        }
    }

    private static final Map<UUID, AstralSession> ACTIVE_SESSIONS = new HashMap<>();
    private static final Map<UUID, Integer> PENDING_ENCOUNTERS = new HashMap<>();

    public static boolean isInTrial(UUID playerUuid) {
        return ACTIVE_SESSIONS.containsKey(playerUuid) || PENDING_ENCOUNTERS.containsKey(playerUuid);
    }

    /** Longest wait in the Astral Plane for the Abyss audience (if the screen was closed without finishing). */
    private static final int ABYSS_TALK_MAX_TICKS = 2400;

    /** Called by MainStoryEvents when the Abyss audience ends: the player goes back to their world. */
    public static void onDivineAbyssTalkFinished(ServerPlayer player) {
        AstralSession session = ACTIVE_SESSIONS.get(player.getUUID());
        if (session != null && session.step == 5 && !session.abyssTalkDone) {
            session.abyssTalkDone = true;
            session.abyssTalkDoneTick = session.tickCounter;
        }
    }

    /**
     * 1. Detect when player kills their first enemy -> A random Greek God takes
     * interest in them!
     */
    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide())
            return;

        LivingEntity victim = event.getEntity();
        if (victim instanceof net.minecraft.world.entity.decoration.ArmorStand) {
            return;
        }

        ServerPlayer player = null;
        Entity sourceEntity = event.getSource().getEntity();
        if (sourceEntity instanceof ServerPlayer sp) {
            player = sp;
        } else if (sourceEntity instanceof TamableAnimal tamable && tamable.getOwner() instanceof ServerPlayer sp) {
            player = sp;
        } else if (victim.getLastHurtByMob() instanceof ServerPlayer sp) {
            player = sp;
        }

        if (player == null || victim == player)
            return;

        for (ServerPlayer member : PartyManager.getOnlinePartyMembers(player)) {
            PlayerRpgData data = member.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null && !data.hasKilledFirstMonster()) {
                data.setHasKilledFirstMonster(true);
                if (data.getPatronGod() == null) {
                    GreekGod chosenGod = GreekGod.pickRandom(member.getRandom());
                    data.setPatronGodId(chosenGod.getId());
                }
                ModNetworking.syncToPlayer(member);
                QuestEvents.syncMainQuests(member, true);

                member.sendSystemMessage(Component.translatable("tenseicraft.trial.olympus_gaze.header"));
                member.sendSystemMessage(Component.translatable("tenseicraft.trial.olympus_gaze.desc"));
                member.sendSystemMessage(Component.translatable("tenseicraft.trial.olympus_gaze.hint"));

                member.level().playSound(null, member.getX(), member.getY(), member.getZ(),
                        SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.9f, 1.4f);
            }
        }
    }

    /**
     * 2. Detect when player wakes up from bed to trigger the Astral Encounter
     */
    @SubscribeEvent
    public static void onPlayerWakeUp(PlayerWakeUpEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player))
            return;
        if (player.level().isClientSide() || ModDimensions.isAstral(player.level()))
            return;

        checkAndScheduleAstralEncounter(player, 15);
    }

    /**
     * Also allow triggering when interacting with a bed if an Astral Encounter is
     * ready (even during daytime!)
     */
    @SubscribeEvent
    public static void onRightClickBed(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player))
            return;
        if (player.level().isClientSide() || ModDimensions.isAstral(player.level()))
            return;

        if (player.level().getBlockState(event.getPos()).getBlock() instanceof BedBlock) {
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data == null)
                return;

            boolean needsFirstBlessing = data.hasKilledFirstMonster() && !data.hasDivineBlessingUnlocked();
            boolean needsAscension = data.hasDivineBlessingUnlocked() && data.isAtMilestoneCap() && data.hasPassedRankExam();

            if (data.hasDivineBlessingUnlocked() && data.needsGuildExam()) {
                // El dios no asciende a quien el Gremio todavía no certificó
                player.displayClientMessage(Component.translatable("tenseicraft.guild_exam.bed_blocked"), true);
            }

            if ((needsFirstBlessing || needsAscension) && !isInTrial(player.getUUID())) {
                // Save bed position as spawn/return point and transport to Astral Dream
                PENDING_ENCOUNTERS.put(player.getUUID(), 15);
                player.displayClientMessage(
                        Component.translatable("tenseicraft.trial.astral_drag"),
                        true);
            }
        }
    }

    public static void checkAndScheduleAstralEncounter(ServerPlayer player, int delayTicks) {
        if (isInTrial(player.getUUID()))
            return;
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null)
            return;

        boolean needsFirstBlessing = data.hasKilledFirstMonster() && !data.hasDivineBlessingUnlocked();
        boolean needsAscension = data.hasDivineBlessingUnlocked() && data.isAtMilestoneCap() && data.hasPassedRankExam();

        if (needsFirstBlessing || needsAscension) {
            PENDING_ENCOUNTERS.put(player.getUUID(), Math.max(5, delayTicks));
        }
    }

    /**
     * Starts an Astral Encounter (either First Blessing or Milestone Rank
     * Ascension)
     */
    public static void startTrial(ServerPlayer player) {
        if (player == null || !player.isAlive() || ModDimensions.isAstral(player.level()))
            return;

        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null)
            return;

        GreekGod god = data.getPatronGod();
        if (god == null) {
            god = GreekGod.pickRandom(player.getRandom());
            data.setPatronGodId(god.getId());
        }

        EncounterType type = (!data.hasDivineBlessingUnlocked())
                ? EncounterType.FIRST_BLESSING
                : EncounterType.ASCENSION;

        ServerLevel astralLevel = player.getServer().getLevel(ModDimensions.ASTRAL_LEVEL);
        if (astralLevel == null) {
            astralLevel = player.getServer().getLevel(ModDimensions.VOID_TRIAL_LEVEL);
        }
        if (astralLevel == null) {
            // Fallback if dimension couldn't load
            completeEncounterEffects(player, data, type, god);
            return;
        }

        boolean isAscendingToB = (type == EncounterType.ASCENSION && data.getRank() == AdventurerRank.C);

        // Save player's current position & dimension to return after the Astral
        // audience
        player.getPersistentData().putString("WarTrialReturnDim", player.level().dimension().location().toString());
        player.getPersistentData().putDouble("WarTrialReturnX", player.getX());
        player.getPersistentData().putDouble("WarTrialReturnY", player.getY());
        player.getPersistentData().putDouble("WarTrialReturnZ", player.getZ());

        int index = NEXT_ARENA_INDEX.getAndIncrement();
        int centerX = index * ARENA_SPACING;
        int centerZ = 0;

        buildBarrierRoom(astralLevel, centerX, centerZ, isAscendingToB, player);

        player.teleportTo(astralLevel, centerX + 0.5, 65.0, centerZ + 0.5, Set.of(), 0.0f, 0.0f);
        player.resetFallDistance();

        astralLevel.playSound(null, centerX + 0.5, 65.0, centerZ + 0.5,
                SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 0.8f, 1.4f);

        // Enviar cinemática con varios planos alrededor del jugador en el espacio
        // astral
        int cinematicDuration = isAscendingToB ? 400 : 320;
        PacketDistributor.sendToPlayer(player,
                new StartAstralCinematicPayload(player.getId(), cinematicDuration, isAscendingToB));

        ACTIVE_SESSIONS.put(player.getUUID(),
                new AstralSession(player.getUUID(), centerX, centerZ, type, god, isAscendingToB));
    }

    private static void buildBarrierRoom(ServerLevel level, int centerX, int centerZ, boolean isAscendingToB,
            ServerPlayer player) {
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

        if (isAscendingToB && player != null) {
            // Pedestal Izquierdo: Starry (bloque 3D real orientado hacia el jugador)
            level.setBlockAndUpdate(new BlockPos(centerX - 2, 64, centerZ + 3),
                    Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(centerX - 2, 65, centerZ + 3),
                    Blocks.PURPUR_PILLAR.defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(centerX - 2, 66, centerZ + 3),
                    ModBlocks.STARRY_STATUE.get().defaultBlockState().setValue(StatueBlock.FACING, Direction.NORTH));
            spawnStatueLabel(level, centerX - 2 + 0.5, 67.15, centerZ + 3 + 0.5,
                    Component.translatable("tenseicraft.trial.statue.starry"), player.getUUID());

            // Pedestal Central: Chubby (bloque 3D real orientado hacia el jugador)
            level.setBlockAndUpdate(new BlockPos(centerX, 64, centerZ + 3),
                    Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(centerX, 65, centerZ + 3), Blocks.QUARTZ_PILLAR.defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(centerX, 66, centerZ + 3),
                    ModBlocks.CHUBBY_STATUE.get().defaultBlockState().setValue(StatueBlock.FACING, Direction.NORTH));
            spawnStatueLabel(level, centerX + 0.5, 67.15, centerZ + 3 + 0.5,
                    Component.translatable("tenseicraft.trial.statue.chubby"), player.getUUID());

            // Pedestal Derecho: Brambi (bloque 3D real orientado hacia el jugador)
            level.setBlockAndUpdate(new BlockPos(centerX + 2, 64, centerZ + 3),
                    Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(centerX + 2, 65, centerZ + 3),
                    Blocks.OCHRE_FROGLIGHT.defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(centerX + 2, 66, centerZ + 3),
                    ModBlocks.BRAMBI_STATUE.get().defaultBlockState().setValue(StatueBlock.FACING, Direction.NORTH));
            spawnStatueLabel(level, centerX + 2 + 0.5, 67.15, centerZ + 3 + 0.5,
                    Component.translatable("tenseicraft.trial.statue.brambi"), player.getUUID());
        }
    }

    private static void spawnStatueLabel(ServerLevel level, double x, double y, double z, Component label, UUID playerUuid) {
        ArmorStand stand = new ArmorStand(level, x, y, z);
        stand.setInvisible(true);
        stand.setNoGravity(true);
        stand.setInvulnerable(true);
        stand.setSilent(true);
        stand.setCustomName(label);
        stand.setCustomNameVisible(true);
        stand.addTag("AstralStatueLabel");
        stand.addTag("Session_" + playerUuid);
        // Marker=1b asegura hitbox nula para nunca interferir al hacer clic derecho sobre la estatua
        CompoundTag nbt = new CompoundTag();
        stand.addAdditionalSaveData(nbt);
        nbt.putBoolean("Marker", true);
        stand.readAdditionalSaveData(nbt);
        level.addFreshEntity(stand);
    }

    private static void cleanupAstralSession(ServerLevel level, UUID playerUuid, int centerX, int centerZ) {
        level.setBlockAndUpdate(new BlockPos(centerX - 2, 66, centerZ + 3), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(new BlockPos(centerX, 66, centerZ + 3), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(new BlockPos(centerX + 2, 66, centerZ + 3), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(new BlockPos(centerX - 2, 65, centerZ + 3), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(new BlockPos(centerX, 65, centerZ + 3), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(new BlockPos(centerX + 2, 65, centerZ + 3), Blocks.AIR.defaultBlockState());

        AABB box = new AABB(centerX - 6, 62, centerZ - 6, centerX + 6, 72, centerZ + 6);
        List<Entity> labels = level.getEntitiesOfClass(Entity.class, box,
                e -> e.getTags().contains("Session_" + playerUuid)
                        || e.getTags().contains("AstralStatue")
                        || e.getTags().contains("AstralStatueLabel"));
        for (Entity s : labels) {
            s.discard();
        }
    }

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (event.getPlayer() != null && ModDimensions.isAstral(event.getPlayer().level())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onBlockInteract(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND)
            return;
        if (!(event.getEntity() instanceof ServerPlayer player))
            return;
        BlockPos pos = event.getPos();
        ServerLevel level = player.serverLevel();
        BlockState state = level.getBlockState(pos);

        AstralSession session = ACTIVE_SESSIONS.get(player.getUUID());
        if (session == null || !session.isAscendingToB || session.guardianChosen)
            return;

        // Permitir clic directo sobre el bloque de la estatua o sobre su pedestal inmediato inferior
        BlockPos targetPos = pos;
        BlockState checkState = state;
        if (!isGuardianStatueBlock(checkState)) {
            BlockPos abovePos = pos.above();
            BlockState aboveState = level.getBlockState(abovePos);
            if (isGuardianStatueBlock(aboveState)) {
                targetPos = abovePos;
                checkState = aboveState;
            }
        }

        String guardianType = "";
        Component guardianName = Component.empty();
        if (checkState.is(ModBlocks.STARRY_STATUE.get())) {
            guardianType = "starry";
            guardianName = Component.translatable("tenseicraft.trial.guardian.starry");
        } else if (checkState.is(ModBlocks.CHUBBY_STATUE.get())) {
            guardianType = "chubby";
            guardianName = Component.translatable("tenseicraft.trial.guardian.chubby");
        } else if (checkState.is(ModBlocks.BRAMBI_STATUE.get())) {
            guardianType = "brambi";
            guardianName = Component.translatable("tenseicraft.trial.guardian.brambi");
        }

        if (!guardianType.isEmpty()) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            selectGuardian(player, session, guardianType, guardianName, targetPos.getX() + 0.5, targetPos.getY() + 0.8,
                    targetPos.getZ() + 0.5);
        }
    }

    private static boolean isGuardianStatueBlock(BlockState state) {
        return state.is(ModBlocks.STARRY_STATUE.get())
                || state.is(ModBlocks.CHUBBY_STATUE.get())
                || state.is(ModBlocks.BRAMBI_STATUE.get());
    }

    private static void selectGuardian(ServerPlayer player, AstralSession session, String guardianType,
            Component guardianName, double x, double y, double z) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null)
            return;

        data.setChosenGuardian(guardianType);
        ModNetworking.syncToPlayer(player);
        session.guardianChosen = true;

        ServerLevel level = player.serverLevel();
        level.playSound(null, x, y, z, SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1.2f, 1.0f);
        level.playSound(null, x, y, z, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.4f, 1.3f);
        level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, x, y, z, 45, 0.4, 0.5, 0.4, 0.12);
        level.sendParticles(ParticleTypes.FLASH, x, y, z, 1, 0, 0, 0, 0);

        player.sendSystemMessage(session.god.getChatPrefix()
                .append(Component.translatable("tenseicraft.trial.guardian.pact",
                        guardianName.copy().withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD))
                        .withStyle(ChatFormatting.GOLD)));

        player.displayClientMessage(
                Component.translatable("tenseicraft.trial.guardian.bound", guardianName),
                false);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (!PENDING_ENCOUNTERS.isEmpty()) {
            Iterator<Map.Entry<UUID, Integer>> pIt = PENDING_ENCOUNTERS.entrySet().iterator();
            while (pIt.hasNext()) {
                Map.Entry<UUID, Integer> pEntry = pIt.next();
                int delay = pEntry.getValue() - 1;
                if (delay <= 0) {
                    pIt.remove();
                    ServerPlayer player = event.getServer().getPlayerList().getPlayer(pEntry.getKey());
                    if (player != null && player.isAlive() && !ACTIVE_SESSIONS.containsKey(pEntry.getKey())) {
                        startTrial(player);
                    }
                } else {
                    pEntry.setValue(delay);
                }
            }
        }

        if (ACTIVE_SESSIONS.isEmpty())
            return;

        Iterator<Map.Entry<UUID, AstralSession>> it = ACTIVE_SESSIONS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, AstralSession> entry = it.next();
            AstralSession session = entry.getValue();
            ServerPlayer player = event.getServer().getPlayerList().getPlayer(session.playerUuid);

            if (player == null || !player.isAlive()) {
                it.remove();
                continue;
            }

            session.tickCounter++;

            // Ambient cosmic particles in the Astral Plane
            if (session.tickCounter % 10 == 0 && player.level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.END_ROD,
                        player.getX(), player.getY() + 1.2, player.getZ(),
                        6, 2.5, 1.5, 2.5, 0.02);
                sl.sendParticles(ParticleTypes.PORTAL,
                        player.getX(), player.getY() + 0.5, player.getZ(),
                        10, 1.5, 1.0, 1.5, 0.1);
            }

            // Step 0 -> Step 1 (Tick 30: God's Presentation)
            if (session.step == 0 && session.tickCounter >= 30) {
                session.step = 1;

                player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 70, 20));
                player.connection
                        .send(new ClientboundSetTitleTextPacket(Component.translatable("tenseicraft.trial.astral_space.title")));
                player.connection.send(new ClientboundSetSubtitleTextPacket(
                        Component.translatable("tenseicraft.trial.astral_space.subtitle", session.god.getBadge())));

                player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.5f, 0.7f);
                player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1.0f, 0.8f);
            }

            // Step 1 -> Step 2 (Tick 55: the god speaks in the cinematic dialogue; the player reads at their own pace)
            else if (session.step == 1 && session.tickCounter >= 55) {
                session.step = 2;
                AstralDialogue.open(player, session.god, audiencePages(player, session), p -> {
                    session.dialogueDone = true;
                    session.dialogueDoneTick = session.tickCounter;
                });
            }

            // Step 2 -> Step 3 (dialogue finished: guardian choice or granting)
            else if (session.step == 2) {
                if (!session.dialogueDone) {
                    continue;
                }
                session.step = 3;
                if (session.isAscendingToB) {
                    player.displayClientMessage(
                            Component.translatable("tenseicraft.trial.rank_b.touch_statue"),
                            false);
                }
                player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.2f, 1.2f);
            }

            // Step 3 -> Step 4 (Lightning Strike & Return Home)
            else if (session.step == 3) {
                if (session.isAscendingToB) {
                    // Si es ascensión a B, esperamos a que el jugador elija a su guardián
                    if (!session.guardianChosen) {
                        if (session.tickCounter % 160 == 0) {
                            player.displayClientMessage(Component.translatable("tenseicraft.trial.rank_b.choose_hint"),
                                    true);
                        }
                        continue;
                    }

                    session.postChoiceTicks++;
                    if (session.postChoiceTicks < 45) {
                        continue;
                    }
                } else {
                    // Un respiro tras cerrar el diálogo para que la cámara salga de la cinemática
                    if (session.tickCounter < session.dialogueDoneTick + 30) {
                        continue;
                    }
                }

                session.step = 4;

                // Spawn visual lightning bolt in the Astral Plane
                spawnVisualLightning(player.serverLevel(), player.getX(), player.getY(), player.getZ());

                PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
                if (data != null) {
                    completeEncounterEffects(player, data, session.type, session.god);
                }

                // Ascended to Rank A while asking about the Abyss (Ch. 1 · Act 3): the God answers before the return
                if (data != null && session.type == EncounterType.ASCENSION && data.getRank() == AdventurerRank.A
                        && MainStoryEvents.isAwaitingDivineAbyssTalk(player)) {
                    session.step = 5;
                    session.abyssTalkStartTick = session.tickCounter;
                    MainStoryEvents.sendDivineAbyssTalk(player, session.god);
                    continue;
                }

                cleanupAstralSession(player.serverLevel(), session.playerUuid, session.centerX, session.centerZ);

                returnPlayerToOverworld(player);
                // Also strike visual lightning at their waking location
                spawnVisualLightning(player.serverLevel(), player.getX(), player.getY(), player.getZ());

                it.remove();
            }

            // Step 5 -> return (Abyss audience finished, or timed out)
            else if (session.step == 5) {
                boolean timedOut = session.tickCounter >= session.abyssTalkStartTick + ABYSS_TALK_MAX_TICKS;
                if (!timedOut && (!session.abyssTalkDone || session.tickCounter < session.abyssTalkDoneTick + 20)) {
                    continue;
                }
                session.step = 6;
                cleanupAstralSession(player.serverLevel(), session.playerUuid, session.centerX, session.centerZ);
                returnPlayerToOverworld(player);
                spawnVisualLightning(player.serverLevel(), player.getX(), player.getY(), player.getZ());
                it.remove();
            }
        }
    }

    /** Las palabras del dios en la audiencia; la última página va en dorado (con sus resaltados §). */
    private static List<Component> audiencePages(ServerPlayer player, AstralSession session) {
        GreekGod god = session.god;
        if (session.type == EncounterType.FIRST_BLESSING) {
            return List.of(
                    Component.translatable("tenseicraft.trial.quote", god.getIntroLine1Component()),
                    Component.translatable("tenseicraft.trial.quote", god.getIntroLine2Component()),
                    Component.translatable("tenseicraft.trial.quote", god.getIntroLine3Component())
                            .withStyle(ChatFormatting.GOLD));
        }
        if (session.isAscendingToB) {
            return List.of(
                    Component.translatable("tenseicraft.trial.rank_b.welcome"),
                    Component.translatable("tenseicraft.trial.rank_b.guardian_offer"),
                    Component.translatable("tenseicraft.trial.rank_b.statues_prompt").withStyle(ChatFormatting.GOLD));
        }
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        int lvl = (data != null) ? data.getRpgLevel() : 20;
        AdventurerRank nextRank = (data != null) ? data.getRank().getNextRank() : AdventurerRank.E;
        if (nextRank == AdventurerRank.E) {
            // Primer ascenso (F -> E): sea cual sea su Dios, advierte de lo que perturba el poder divino (Cap. 1)
            return List.of(
                    Component.translatable("tenseicraft.trial.ascension.welcome", lvl),
                    Component.translatable("tenseicraft.trial.quote", god.getAscensionCongratulationComponent()),
                    Component.translatable("tenseicraft.trial.quote",
                            Component.translatable("tenseicraft.story.ch1.gods_warning"))
                            .withStyle(ChatFormatting.DARK_PURPLE),
                    Component.translatable("tenseicraft.trial.ascension.grant_quote", nextRank.getBadge())
                            .withStyle(ChatFormatting.GOLD));
        }
        return List.of(
                Component.translatable("tenseicraft.trial.ascension.welcome", lvl),
                Component.translatable("tenseicraft.trial.quote", god.getAscensionCongratulationComponent()),
                Component.translatable("tenseicraft.trial.ascension.grant_quote", nextRank.getBadge())
                        .withStyle(ChatFormatting.GOLD));
    }

    private static void completeEncounterEffects(ServerPlayer player, PlayerRpgData data, EncounterType type,
            GreekGod god) {
        if (type == EncounterType.FIRST_BLESSING) {
            data.setDivineBlessingUnlocked(true);
            data.setWarTrialCompleted(true);
            data.addBonusPendingPoints(1); // 1 welcome attribute point with the blessing
            ModAttributesHandler.updatePlayerAttributes(player);
            ModNetworking.syncToPlayer(player);

            player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 70, 20));
            player.connection
                    .send(new ClientboundSetTitleTextPacket(Component.translatable("tenseicraft.trial.progression_unlocked.title")));
            player.connection.send(new ClientboundSetSubtitleTextPacket(
                    Component.translatable("tenseicraft.trial.progression_unlocked.subtitle", god.getBadge())));

            // El título ya anuncia la bendición: el chat guarda el don y el siguiente paso.
            player.sendSystemMessage(Component.translatable("tenseicraft.trial.blessing_engraved.received",
                    god.getBadge(), god.getTitleComponent()));
            player.sendSystemMessage(Component.translatable("tenseicraft.trial.blessing_engraved.gift",
                    god.getBlessingNameComponent(), god.getBlessingShortSummaryComponent()));
            player.sendSystemMessage(
                    Component.translatable("tenseicraft.trial.blessing_engraved.rpg_unlocked"));
            player.sendSystemMessage(Component.translatable("tenseicraft.trial.blessing_engraved.tip2"));

            player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0f, 1.0f);
        } else {
            boolean ascended = data.performAscension();
            if (ascended) {
                ModAttributesHandler.updatePlayerAttributes(player);
                ModNetworking.syncToPlayer(player);

                ModAdvancements.award(player,
                        ModAdvancements.FIRST_ASCENSION);
                if (data.getRank().getIndex() >= AdventurerRank.B.getIndex()) {
                    ModAdvancements.award(player,
                            ModAdvancements.RANK_B);
                }

                Component rankBadge = data.getRank().getBadge();
                player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 70, 20));
                player.connection.send(new ClientboundSetTitleTextPacket(Component.translatable("tenseicraft.trial.ascension_complete.title")));
                player.connection.send(new ClientboundSetSubtitleTextPacket(
                        Component.translatable("tenseicraft.trial.ascension_complete.subtitle", rankBadge)));

                // Título y subtítulo ya muestran la ascensión y el rango nuevo.
                player.sendSystemMessage(
                        Component.translatable("tenseicraft.trial.ascension_complete.cap", data.getCurrentMilestoneCap()));
                player.sendSystemMessage(Component
                        .translatable("tenseicraft.trial.ascension_complete.points"));
                if (data.getRank() == AdventurerRank.E) {
                    // Eco en el chat de la advertencia del sueño astral, para poder releerla
                    player.sendSystemMessage(Component.translatable("tenseicraft.story.ch1.gods_warning.chat",
                            god.getBadge()).withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
                }

                player.playNotifySound(SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1.0f, 1.0f);
                player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0f, 1.0f);
                // La Voz del Mundo confirma el ascenso cuando termina el título (100 ticks)
                String rankVoice = "ascenso_" + data.getRank().getName().toLowerCase(java.util.Locale.ROOT);
                com.pablo.tenseicraft.skills.WorldVoice.announceLater(player, 105, rankVoice,
                        Component.translatable("tenseicraft.voz." + rankVoice));
                com.pablo.tenseicraft.skills.WorldVoice.announceLater(player, 175, "puntos_obtenidos",
                        Component.translatable("tenseicraft.voz.puntos_obtenidos"));
                // La Habilidad Única evoluciona con el nuevo rango
                com.pablo.tenseicraft.skills.SkillTree.onAscended(player, 245);
            }
        }
        QuestEvents.syncMainQuests(player, true);
        ModNetworking.syncQuestsToPlayer(player);
    }

    private static void spawnVisualLightning(ServerLevel level, double x, double y, double z) {
        if (level == null)
            return;
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt != null) {
            bolt.moveTo(x, y, z);
            bolt.setVisualOnly(true);
            level.addFreshEntity(bolt);
        }
        level.playSound(null, x, y, z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, 1.2f, 1.0f);
        level.playSound(null, x, y, z, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.WEATHER, 1.0f, 1.1f);
        level.sendParticles(ParticleTypes.FLASH, x, y + 1.0, z, 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, x, y + 1.0, z, 35, 0.5, 0.6, 0.5, 0.15);
    }

    private static void returnPlayerToOverworld(ServerPlayer player) {
        ServerLevel targetLevel = player.getServer().overworld();
        if (player.getPersistentData().contains("WarTrialReturnDim")) {
            String dimStr = player.getPersistentData().getString("WarTrialReturnDim");
            ResourceLocation dimLoc = ResourceLocation.tryParse(dimStr);
            if (dimLoc != null) {
                ResourceKey<Level> dimKey = ResourceKey.create(Registries.DIMENSION, dimLoc);
                ServerLevel resolved = player.getServer().getLevel(dimKey);
                if (resolved != null && !ModDimensions.isAstral(resolved)) {
                    targetLevel = resolved;
                }
            }
        }
        if (targetLevel == null)
            return;

        double targetX = player.getPersistentData().contains("WarTrialReturnX")
                ? player.getPersistentData().getDouble("WarTrialReturnX")
                : targetLevel.getSharedSpawnPos().getX() + 0.5;
        double targetY = player.getPersistentData().contains("WarTrialReturnY")
                ? player.getPersistentData().getDouble("WarTrialReturnY")
                : targetLevel.getSharedSpawnPos().getY() + 1.0;
        double targetZ = player.getPersistentData().contains("WarTrialReturnZ")
                ? player.getPersistentData().getDouble("WarTrialReturnZ")
                : targetLevel.getSharedSpawnPos().getZ() + 0.5;

        player.teleportTo(targetLevel, targetX, targetY, targetZ, Set.of(), player.getYRot(), player.getXRot());
        player.resetFallDistance();

        targetLevel.playSound(null, targetX, targetY, targetZ, SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 1.0f,
                1.2f);
    }
}
