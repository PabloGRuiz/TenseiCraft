package com.pablo.tenseicraft.quests;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.court.EclipseInvasionManager;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.entities.AliceNpcEntity;
import com.pablo.tenseicraft.entities.CultistBossEntity;
import com.pablo.tenseicraft.entities.ElderWizardNpcEntity;
import com.pablo.tenseicraft.entities.ErikaEntity;
import com.pablo.tenseicraft.entities.GuildMasterNpcEntity;
import com.pablo.tenseicraft.entities.MeguNpcEntity;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.entities.RedfoxEntity;
import com.pablo.tenseicraft.entities.VoidbornStalkerEntity;
import com.pablo.tenseicraft.entities.WorldTravelerNpcEntity;
import com.pablo.tenseicraft.mobs.VegaBreachManager;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.world.city.CapitalCityManager;
import com.pablo.tenseicraft.world.dimension.AbyssTeleportHelper;
import com.pablo.tenseicraft.world.dimension.ModDimensions;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Misión de rango B de los Segadores, encargada por la Capitana Mirai: el asedio del Cultista a Ciudad Vega.
 * <ol>
 *   <li>Mirai encarga la misión en el espacio liminal. Al volver al Overworld no pasa nada hasta entrar en Vega.</li>
 *   <li>Al entrar en la ciudad, el cielo se oscurece y el Cultista aparece en la plaza con un gran grupo de
 *       Voidborns; mientras viva llegan refuerzos.</li>
 *   <li>Al caer, los Voidborn se deshacen y su última maldición arrastra al grupo al Abismo.</li>
 *   <li>Allí Mirai habla por el emblema y enseña por telepatía Conectar Realidades.</li>
 * </ol>
 * Si nadie defiende la ciudad, cae: queda dañada y el asedio se repite al entrar en Vega al día siguiente.
 * Es único por servidor y no coincide con la invasión del Eclipse de los Magos.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class CultistSiegeManager {

    public static final String TAG = "TenseiCultistSiege";
    private static final String QUEST_ID = CultistHuntManager.QUEST_ID;
    private static final String QUEST_TITLE = "tenseicraft.quest.cultist_hunt.title";

    private static final int OMEN_SECONDS = 8;
    private static final int FIRST_GROUP = 8;
    private static final int ABANDON_SECONDS = 90;
    private static final int MAX_SECONDS = 1500;
    private static final double DEFENDER_RADIUS = 112.0D;
    /** Ticks entre la caída del Cultista y el arrastre al Abismo. */
    private static final int CURSE_DELAY = 80;

    private enum Phase { IDLE, OMEN, SIEGE }

    private static Phase phase = Phase.IDLE;
    private static int seconds;
    private static int secondsUndefended;
    @Nullable private static BlockPos center;
    @Nullable private static UUID cultistId;
    private static final Set<UUID> INVADERS = new HashSet<>();

    /** Tareas diferidas: arrastre al Abismo y voz de Mirai por el emblema. */
    private record Pending(long at, UUID player, int step) {}
    private static final List<Pending> PENDING = new ArrayList<>();
    private static final int STEP_CURSE = 0;
    private static final int STEP_MIRAI_1 = 1;
    private static final int STEP_MIRAI_2 = 2;
    private static final int STEP_MIRAI_3 = 3;
    private static final int STEP_MIRAI_4 = 4;

    private CultistSiegeManager() {}

    // --- Persistencia: día en que la ciudad cayó por última vez ---

    public static final class Data extends SavedData {
        long failedDay = -1L;

        static Data load(CompoundTag tag, HolderLookup.Provider provider) {
            Data data = new Data();
            data.failedDay = tag.getLong("FailedDay");
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
            tag.putLong("FailedDay", failedDay);
            return tag;
        }
    }

    private static Data data(ServerLevel overworld) {
        return overworld.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(Data::new, Data::load, null), TenseiCraftMod.MOD_ID + "_cultist_siege");
    }

    private static long today(ServerLevel overworld) {
        return overworld.getDayTime() / 24000L;
    }

    private static BlockPos cityCenter(ServerLevel overworld) {
        BlockPos c = CapitalCityManager.resolveVegaCenter(overworld);
        return new BlockPos(c.getX(), CapitalCityManager.resolveCapitalBaseY(overworld), c.getZ());
    }

    public static boolean isActive() {
        return phase != Phase.IDLE;
    }

    // --- Misión (la da Mirai) ---

    /** Segador reclutado por Mirai y de rango B o más. */
    public static boolean meetsRequirements(PlayerRpgData data) {
        return data != null && data.isMiraiRecruited() && CultistHuntManager.meetsRequirements(data);
    }

    /** Acepta la misión y marca Ciudad Vega en el mapa. */
    public static void accept(ServerPlayer player) {
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        ServerLevel overworld = player.getServer().overworld();
        if (quests.acceptQuest(QUEST_ID)) {
            ModNetworking.sendQuestToast(player, QUEST_TITLE, "0/1", false);
        }
        quests.setQuestTargetPos(QUEST_ID, cityCenter(overworld));
        quests.setPinnedQuestId(QUEST_ID);
        ModNetworking.syncQuestsToPlayer(player);
    }

    private static boolean wantsSiege(ServerPlayer p) {
        PlayerQuestData quests = p.getData(ModAttachments.PLAYER_QUEST_DATA);
        return quests.isQuestActive(QUEST_ID) && !quests.isCompleted(QUEST_ID);
    }

    private static boolean inCity(ServerPlayer p, ServerLevel overworld) {
        return p.level() == overworld && CapitalCityManager.isInsideInitialCapital(p.blockPosition());
    }

    // --- Ciclo (cada segundo) ---

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        tickPending(server);
        if (server.getTickCount() % 20 != 0) return;
        ServerLevel overworld = server.overworld();
        switch (phase) {
            case IDLE -> tickIdle(overworld);
            case OMEN -> tickOmen(overworld);
            case SIEGE -> tickSiege(overworld);
        }
    }

    private static void tickIdle(ServerLevel overworld) {
        for (ServerPlayer p : overworld.players()) {
            if (!p.isAlive() || p.isSpectator() || !wantsSiege(p) || !inCity(p, overworld)) continue;
            if (overworld.getDifficulty() == Difficulty.PEACEFUL) {
                if (overworld.getGameTime() % 1200 < 20) {
                    p.displayClientMessage(Component.translatable("tenseicraft.cultist_siege.peaceful"), true);
                }
                continue;
            }
            if (data(overworld).failedDay == today(overworld)) {
                if (overworld.getGameTime() % 1200 < 20) {
                    p.displayClientMessage(Component.translatable("tenseicraft.cultist_siege.tomorrow"), true);
                }
                continue;
            }
            if (EclipseInvasionManager.isRunning()
                    || com.pablo.tenseicraft.aureon.AureonInvasionManager.isRunning()) {
                if (overworld.getGameTime() % 600 < 20) {
                    p.displayClientMessage(Component.translatable("tenseicraft.cultist_siege.busy"), true);
                }
                continue;
            }
            beginOmen(overworld);
            return;
        }
    }

    private static void beginOmen(ServerLevel overworld) {
        phase = Phase.OMEN;
        seconds = 0;
        secondsUndefended = 0;
        center = cityCenter(overworld);
        overworld.setWeatherParameters(0, 9000, true, true);
        overworld.playSound(null, center, SoundEvents.BELL_BLOCK, SoundSource.AMBIENT, 2.0F, 0.5F);
        for (ServerPlayer p : overworld.getServer().getPlayerList().getPlayers()) {
            if (!inCity(p, overworld) && !wantsSiege(p)) continue;
            p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 70, 20));
            p.connection.send(new ClientboundSetTitleTextPacket(Component.translatable("tenseicraft.cultist_siege.omen.title")));
            p.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("tenseicraft.cultist_siege.omen.subtitle")));
            p.sendSystemMessage(Component.translatable("tenseicraft.cultist_siege.omen.chat").withStyle(ChatFormatting.DARK_PURPLE));
            p.playNotifySound(SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 0.8F, 0.6F);
        }
    }

    private static void tickOmen(ServerLevel overworld) {
        seconds++;
        if (seconds % 2 == 0) strikeAround(overworld, center, 2, 26.0D);
        if (seconds >= OMEN_SECONDS) beginSiege(overworld);
    }

    private static void beginSiege(ServerLevel overworld) {
        phase = Phase.SIEGE;
        seconds = 0;
        BlockPos pos = findSpawnSurface(overworld, center, 4.0D, 10.0D);
        if (pos == null) pos = center;
        CultistBossEntity cultist = ModEntities.CULTIST.get().create(overworld);
        if (cultist == null || pos == null) {
            reset(overworld, true);
            return;
        }
        spawnTracked(overworld, cultist, pos);
        cultistId = cultist.getUUID();
        strikeAround(overworld, pos, 1, 0.5D);
        overworld.sendParticles(ParticleTypes.REVERSE_PORTAL, pos.getX() + 0.5D, pos.getY() + 1.0D, pos.getZ() + 0.5D, 80, 0.8D, 1.0D, 0.8D, 0.2D);
        spawnGroup(overworld, FIRST_GROUP);
        for (ServerPlayer p : nearbyDefenders(overworld)) {
            p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 60, 20));
            p.connection.send(new ClientboundSetTitleTextPacket(Component.translatable("tenseicraft.abyss.cultist_spawn.title")));
            p.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("tenseicraft.cultist_siege.arrive.subtitle")));
            p.sendSystemMessage(Component.translatable("tenseicraft.cultist_siege.arrive.chat").withStyle(ChatFormatting.DARK_PURPLE));
            if (wantsSiege(p)) {
                p.getData(ModAttachments.PLAYER_QUEST_DATA).setQuestTargetPos(QUEST_ID, pos);
                ModNetworking.syncQuestsToPlayer(p);
            }
        }
    }

    private static void tickSiege(ServerLevel overworld) {
        seconds++;
        INVADERS.removeIf(id -> {
            Entity e = overworld.getEntity(id);
            return e != null && !e.isAlive();
        });
        CultistBossEntity cultist = cultistId == null ? null
                : overworld.getEntity(cultistId) instanceof CultistBossEntity c && c.isAlive() ? c : null;
        // Refuerzos mientras viva el Cultista
        if (cultist != null && seconds % 25 == 0 && countMinions() < 4) {
            spawnGroup(overworld, 4 + overworld.getRandom().nextInt(3));
            broadcastNear(overworld, Component.translatable("tenseicraft.cultist_siege.reinforcements").withStyle(ChatFormatting.DARK_PURPLE));
        }
        boolean defended = false;
        for (ServerPlayer p : overworld.players()) {
            if (!p.isAlive() || p.isSpectator()) continue;
            if (p.distanceToSqr(Vec3.atCenterOf(center)) <= DEFENDER_RADIUS * DEFENDER_RADIUS
                    || (cultist != null && p.distanceToSqr(cultist) <= 48.0D * 48.0D)) {
                defended = true;
                break;
            }
        }
        secondsUndefended = defended ? 0 : secondsUndefended + 1;
        if (secondsUndefended >= ABANDON_SECONDS || seconds >= MAX_SECONDS) {
            fail(overworld);
        } else if (cultist == null && cultistId != null && seconds % 10 == 0 && overworld.getEntity(cultistId) == null) {
            // El Cultista quedó descargado (se alejó a chunks sin jugadores): vuelve a la plaza
            respawnCultist(overworld);
        }
    }

    private static void respawnCultist(ServerLevel overworld) {
        BlockPos pos = findSpawnSurface(overworld, center, 4.0D, 10.0D);
        if (pos == null) return;
        CultistBossEntity cultist = ModEntities.CULTIST.get().create(overworld);
        if (cultist == null) return;
        INVADERS.remove(cultistId);
        spawnTracked(overworld, cultist, pos);
        cultistId = cultist.getUUID();
    }

    private static int countMinions() {
        int n = 0;
        for (UUID id : INVADERS) if (!id.equals(cultistId)) n++;
        return n;
    }

    // --- Invasores ---

    private static void spawnGroup(ServerLevel overworld, int count) {
        for (int i = 0; i < count; i++) {
            BlockPos pos = findSpawnSurface(overworld, center, 10.0D, 28.0D);
            if (pos == null) continue;
            Mob mob = createInvader(overworld);
            if (mob == null) continue;
            spawnTracked(overworld, mob, pos);
            if (mob instanceof VoidbornStalkerEntity stalker) stalker.makeInvasionHunter();
        }
        if (center != null) overworld.playSound(null, center, SoundEvents.EVOKER_PREPARE_SUMMON, SoundSource.HOSTILE, 1.4F, 0.6F);
    }

    @Nullable
    private static Mob createInvader(ServerLevel level) {
        RandomSource r = level.getRandom();
        return switch (r.nextInt(7)) {
            case 0, 1 -> ModEntities.VOIDBORN_LEECH.get().create(level);
            case 2, 3 -> ModEntities.VOIDBORN.get().create(level);
            case 4 -> ModEntities.HORNLESS_VOIDBORN.get().create(level);
            case 5 -> ModEntities.HORNED_VOIDBORN.get().create(level);
            default -> ModEntities.VOIDBORN_STALKER.get().create(level);
        };
    }

    /** Registra al invasor antes de añadirlo, para que el filtro de huérfanos no lo descarte. */
    private static void spawnTracked(ServerLevel level, Mob mob, BlockPos pos) {
        mob.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, level.getRandom().nextFloat() * 360.0F, 0.0F);
        mob.setPersistenceRequired();
        mob.getPersistentData().putBoolean(TAG, true);
        mob.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.EVENT, null);
        INVADERS.add(mob.getUUID());
        if (!level.addFreshEntity(mob)) {
            INVADERS.remove(mob.getUUID());
            return;
        }
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, mob.getX(), mob.getY() + 1.0D, mob.getZ(), 18, 0.4D, 0.8D, 0.4D, 0.08D);
    }

    @Nullable
    private static BlockPos findSpawnSurface(ServerLevel level, @Nullable BlockPos c, double minR, double maxR) {
        if (c == null) return null;
        RandomSource r = level.getRandom();
        for (int attempt = 0; attempt < 40; attempt++) {
            double a = r.nextDouble() * Math.PI * 2.0D;
            double d = minR + r.nextDouble() * (maxR - minR);
            int x = c.getX() + (int) Math.round(Math.cos(a) * d);
            int z = c.getZ() + (int) Math.round(Math.sin(a) * d);
            if (!level.hasChunk(x >> 4, z >> 4)) continue;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (Math.abs(y - c.getY()) > 4) continue; // a nivel de calle, nunca en los tejados
            BlockPos feet = new BlockPos(x, y, z);
            BlockPos ground = feet.below();
            BlockState gs = level.getBlockState(ground);
            if (gs.getFluidState().isEmpty() && gs.isFaceSturdy(level, ground, Direction.UP)
                    && level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                    && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()) {
                return feet;
            }
        }
        return null;
    }

    private static void strikeAround(ServerLevel level, @Nullable BlockPos c, int bolts, double radius) {
        if (c == null) return;
        RandomSource r = level.getRandom();
        for (int i = 0; i < bolts; i++) {
            double a = r.nextDouble() * Math.PI * 2.0D;
            double d = 4.0D + r.nextDouble() * radius;
            int x = c.getX() + (int) Math.round(Math.cos(a) * d);
            int z = c.getZ() + (int) Math.round(Math.sin(a) * d);
            if (!level.hasChunk(x >> 4, z >> 4)) continue;
            LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
            if (bolt == null) continue;
            bolt.moveTo(x + 0.5D, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z + 0.5D);
            bolt.setVisualOnly(true);
            level.addFreshEntity(bolt);
        }
    }

    private static List<ServerPlayer> nearbyDefenders(ServerLevel overworld) {
        List<ServerPlayer> list = new ArrayList<>();
        if (center == null) return list;
        for (ServerPlayer p : overworld.players()) {
            if (p.isAlive() && !p.isSpectator() && p.distanceToSqr(Vec3.atCenterOf(center)) <= DEFENDER_RADIUS * DEFENDER_RADIUS) {
                list.add(p);
            }
        }
        return list;
    }

    private static void broadcastNear(ServerLevel overworld, Component msg) {
        for (ServerPlayer p : nearbyDefenders(overworld)) p.sendSystemMessage(msg);
    }

    // --- Victoria ---

    public static boolean isSiegeCultist(CultistBossEntity boss) {
        return boss.getPersistentData().getBoolean(TAG);
    }

    /** El Cultista del asedio cayó: los Voidborn se deshacen y su maldición arrastra a los Segadores al Abismo. */
    public static void onCultistDefeated(CultistBossEntity boss) {
        if (!(boss.level() instanceof ServerLevel level)) return;
        ServerLevel overworld = level.getServer().overworld();
        List<ServerPlayer> winners = new ArrayList<>();
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator()) continue;
            boolean near = p.distanceToSqr(boss) <= 64.0D * 64.0D
                    || (center != null && p.distanceToSqr(Vec3.atCenterOf(center)) <= DEFENDER_RADIUS * DEFENDER_RADIUS);
            if (near) winners.add(p);
        }
        discardAll(level.getServer());
        level.sendParticles(ParticleTypes.SOUL, boss.getX(), boss.getY() + 1.0D, boss.getZ(), 60, 1.5D, 1.0D, 1.5D, 0.05D);
        long now = level.getServer().getTickCount();
        for (ServerPlayer p : winners) {
            p.sendSystemMessage(Component.translatable("tenseicraft.cultist_siege.dissolve").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            if (!wantsSiege(p) && !p.getData(ModAttachments.PLAYER_QUEST_DATA).isQuestActive(QUEST_ID)) continue;
            reward(p);
            p.sendSystemMessage(Component.translatable("tenseicraft.cultist_siege.curse").withStyle(ChatFormatting.DARK_PURPLE));
            p.playNotifySound(SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.HOSTILE, 1.0F, 0.6F);
            PENDING.add(new Pending(now + CURSE_DELAY, p.getUUID(), STEP_CURSE));
        }
        reset(overworld, true);
    }

    private static void reward(ServerPlayer player) {
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        data.setCultistBossDefeated(true);
        if (quests.isQuestActive(QUEST_ID)) {
            if (!quests.isCompleted(QUEST_ID)) {
                quests.setProgress(QUEST_ID, 1);
                ModNetworking.sendQuestToast(player, QUEST_TITLE, "1/1", true);
            }
            quests.clearQuestTargetPos(QUEST_ID);
            quests.claimReward(QUEST_ID, player);
        }
        if (data.hasReceivedSpiritualSword()) {
            data.recordVoidInvasionVictory(5); // Mirai también lo cuenta en sus informes
        }
        ModNetworking.syncQuestsToPlayer(player);
        ModNetworking.syncToPlayer(player);
    }

    private static void tickPending(MinecraftServer server) {
        if (PENDING.isEmpty()) return;
        long now = server.getTickCount();
        List<Pending> due = new ArrayList<>();
        for (Iterator<Pending> it = PENDING.iterator(); it.hasNext(); ) {
            Pending p = it.next();
            if (p.at() <= now) {
                due.add(p);
                it.remove();
            }
        }
        for (Pending p : due) {
            ServerPlayer player = server.getPlayerList().getPlayer(p.player());
            if (player == null) {
                // Se desconectó: aprende la técnica igualmente al volver (CultistHuntManager.onLogin)
                continue;
            }
            runStep(server, player, p.step());
        }
    }

    private static void runStep(MinecraftServer server, ServerPlayer player, int step) {
        long now = server.getTickCount();
        switch (step) {
            case STEP_CURSE -> {
                if (!ModDimensions.isAbyssRift(player.level())) {
                    AbyssTeleportHelper.enterAbyssRift(player);
                }
                PENDING.add(new Pending(now + 100, player.getUUID(), STEP_MIRAI_1));
            }
            case STEP_MIRAI_1 -> {
                miraiSays(player, "tenseicraft.cultist_siege.mirai.1", player.getName());
                PENDING.add(new Pending(now + 120, player.getUUID(), STEP_MIRAI_2));
            }
            case STEP_MIRAI_2 -> {
                miraiSays(player, "tenseicraft.cultist_siege.mirai.2");
                PENDING.add(new Pending(now + 120, player.getUUID(), STEP_MIRAI_3));
            }
            case STEP_MIRAI_3 -> {
                miraiSays(player, "tenseicraft.cultist_siege.mirai.3");
                CultistHuntManager.teachConnectRealities(player);
                PENDING.add(new Pending(now + 140, player.getUUID(), STEP_MIRAI_4));
            }
            case STEP_MIRAI_4 -> miraiSays(player, "tenseicraft.cultist_siege.mirai.4");
            default -> { }
        }
    }

    /** Mirai habla a través del Emblema de los Segadores (chat). */
    private static void miraiSays(ServerPlayer player, String key, Object... args) {
        player.sendSystemMessage(Component.translatable(key, args));
        player.playNotifySound(SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.9F, 1.4F);
    }

    // --- Derrota ---

    private static void fail(ServerLevel overworld) {
        Data saved = data(overworld);
        saved.failedDay = today(overworld);
        saved.setDirty();
        VegaBreachManager.damageCity(overworld);
        for (ServerPlayer p : overworld.getServer().getPlayerList().getPlayers()) {
            boolean involved = wantsSiege(p);
            if (!involved && !inCity(p, overworld)) continue;
            if (involved && center != null) {
                p.getData(ModAttachments.PLAYER_QUEST_DATA).setQuestTargetPos(QUEST_ID, cityCenter(overworld));
                ModNetworking.syncQuestsToPlayer(p);
            }
            p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 70, 20));
            p.connection.send(new ClientboundSetTitleTextPacket(Component.translatable("tenseicraft.cultist_siege.failed.title")));
            p.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("tenseicraft.cultist_siege.failed.subtitle")));
            p.sendSystemMessage(Component.translatable(involved ? "tenseicraft.cultist_siege.failed.retry" : "tenseicraft.cultist_siege.failed.chat")
                    .withStyle(ChatFormatting.RED));
            p.playNotifySound(SoundEvents.WITHER_DEATH, SoundSource.HOSTILE, 0.8F, 0.7F);
        }
        reset(overworld, true);
    }

    private static void reset(ServerLevel overworld, boolean clearWeather) {
        discardAll(overworld.getServer());
        if (clearWeather) overworld.setWeatherParameters(6000, 0, false, false);
        phase = Phase.IDLE;
        seconds = 0;
        secondsUndefended = 0;
        center = null;
        cultistId = null;
    }

    private static void discardAll(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            for (UUID id : new ArrayList<>(INVADERS)) {
                Entity e = level.getEntity(id);
                if (e != null && e.isAlive() && !(e instanceof CultistBossEntity c && c.isDeadOrDying())) {
                    e.discard();
                }
            }
        }
        INVADERS.clear();
    }

    // --- Filtros: invasores huérfanos y personajes únicos protegidos ---

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        Entity e = event.getEntity();
        if (e.getPersistentData().getBoolean(TAG) && !INVADERS.contains(e.getUUID())) {
            event.setCanceled(true); // quedó de un asedio que ya terminó (o de antes de un reinicio)
        }
    }

    @SubscribeEvent
    public static void onInvaderDeath(LivingDeathEvent event) {
        if (phase != Phase.IDLE && !event.getEntity().level().isClientSide()) {
            LivingEntity dead = event.getEntity();
            if (!(dead instanceof CultistBossEntity)) INVADERS.remove(dead.getUUID());
        }
    }

    private static boolean isInvader(@Nullable Entity e) {
        return e != null && e.getPersistentData().getBoolean(TAG);
    }

    private static boolean isProtectedNpc(@Nullable Entity e) {
        return e instanceof AliceNpcEntity || e instanceof ElderWizardNpcEntity || e instanceof MeguNpcEntity
                || e instanceof GuildMasterNpcEntity || e instanceof RedfoxEntity || e instanceof WorldTravelerNpcEntity
                || e instanceof ErikaEntity;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (phase == Phase.IDLE || event.getEntity().level().isClientSide()) return;
        if (isProtectedNpc(event.getEntity()) && isInvader(event.getSource().getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        if (phase == Phase.IDLE || event.getEntity().level().isClientSide()) return;
        if (isInvader(event.getEntity()) && isProtectedNpc(event.getNewAboutToBeSetTarget())) {
            event.setCanceled(true);
        }
    }

    /** Un reinicio a mitad del asedio no cuenta como derrota: se repite al volver a entrar en Vega. */
    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        phase = Phase.IDLE;
        INVADERS.clear();
        PENDING.clear();
        center = null;
        cultistId = null;
    }

    // --- Comandos de prueba ---

    /** Da la misión y empieza el asedio ya, sin requisitos ni espera de un día (hay que estar en Vega o cerca). */
    public static boolean testStart(ServerPlayer player) {
        if (phase != Phase.IDLE) return false;
        ServerLevel overworld = player.getServer().overworld();
        player.getData(ModAttachments.PLAYER_QUEST_DATA).forget(QUEST_ID);
        accept(player);
        Data saved = data(overworld);
        saved.failedDay = -1L;
        saved.setDirty();
        beginOmen(overworld);
        return true;
    }

    /** Vence al Cultista del asedio en curso. */
    public static boolean testWin(ServerLevel overworld) {
        if (phase != Phase.SIEGE || cultistId == null) return false;
        Entity e = overworld.getEntity(cultistId);
        if (!(e instanceof CultistBossEntity cultist)) return false;
        cultist.kill();
        return true;
    }

    public static boolean testLose(ServerLevel overworld) {
        if (phase != Phase.SIEGE) return false;
        fail(overworld);
        return true;
    }

    public static void testReset(ServerPlayer player) {
        ServerLevel overworld = player.getServer().overworld();
        if (phase != Phase.IDLE) reset(overworld, true);
        player.getData(ModAttachments.PLAYER_QUEST_DATA).forget(QUEST_ID);
        ModNetworking.syncQuestsToPlayer(player);
        Data saved = data(overworld);
        saved.failedDay = -1L;
        saved.setDirty();
    }
}
