package com.pablo.tenseicraft.court;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.entities.AliceNpcEntity;
import com.pablo.tenseicraft.entities.EclipseBossEntity;
import com.pablo.tenseicraft.entities.EclipseCultistEntity;
import com.pablo.tenseicraft.entities.ElderWizardNpcEntity;
import com.pablo.tenseicraft.entities.ErikaEntity;
import com.pablo.tenseicraft.entities.GuildMasterNpcEntity;
import com.pablo.tenseicraft.entities.MeguNpcEntity;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.entities.RedfoxEntity;
import com.pablo.tenseicraft.entities.VoidbornEntity;
import com.pablo.tenseicraft.entities.VoidbornStalkerEntity;
import com.pablo.tenseicraft.entities.WorldTravelerNpcEntity;
import com.pablo.tenseicraft.magic.AntiMagicBlade;
import com.pablo.tenseicraft.magic.GrimoireElementHelper;
import com.pablo.tenseicraft.magic.court.CourtSpells;
import com.pablo.tenseicraft.mobs.VegaBreachManager;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import com.pablo.tenseicraft.quests.PlayerQuestData;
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
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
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
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * La invasión de la Orden del Eclipse sobre Ciudad Vega (Magos de la Corte, Parte B).
 * <ol>
 *   <li>El Hechicero Anciano entrega una carta urgente para Megu.</li>
 *   <li>A unos pasos de él caen rayos, estalla la tormenta y la carta arde: empieza la invasión.</li>
 *   <li>Oleadas sin fin de 5 a 10 voidborns y sectarios, hasta derrotar a 20.</li>
 *   <li>Llega Noctis (rango A). Acorralado, arrastra al grupo al Abismo con el Hechizo Inverso.</li>
 *   <li>Vencido allí, cada mago recibe la Llave del Umbral (o Rasgavelos) y el grupo vuelve a la ciudad.</li>
 *   <li>Una última oleada y aparece Vesperion, el Sumo Sacerdote (Hazard). Su caída cierra la misión.</li>
 * </ol>
 * Si la ciudad se queda sin defensores, cae: queda dañada y se puede repetir al día siguiente.
 * El evento es único por servidor; cualquiera puede unirse.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class EclipseInvasionManager {

    public static final String TAG = "TenseiEclipseInvader";
    private static final String LETTER_TITLE = "tenseicraft.quest.court_eclipse_letter.title";
    private static final String INVASION_TITLE = "tenseicraft.quest.court_eclipse_invasion.title";

    /** Distancia al Hechicero a la que la carta arde y empieza el ataque. */
    private static final double LETTER_TRIGGER_DISTANCE = 15.0D;
    public static final int KILLS_FOR_NOCTIS = 20;
    private static final int FINAL_WAVE_SIZE = 8;
    private static final int STORM_SECONDS = 5;
    private static final int ABANDON_SECONDS = 90;
    private static final int ABYSS_WIPE_SECONDS = 20;
    private static final double DEFENDER_RADIUS = 112.0D;

    public enum RequestResult { STARTED, LETTER_ACTIVE, JOINED, WAIT_TOMORROW, UNAVAILABLE, CITY_BUSY }

    private enum Phase { IDLE, LETTER, STORM, WAVES, NOCTIS, ABYSS, REWARD, RETURN, FINAL_WAVE, VESPERION }

    private static Phase phase = Phase.IDLE;
    /** Medios segundos dentro de la fase actual. */
    private static int phaseTicks;
    private static int secondsUndefended;
    private static int abyssEmptyHalfSeconds;
    private static int kills;
    @Nullable private static UUID starter;
    @Nullable private static BlockPos wizardPos;
    @Nullable private static BlockPos eventCenter;
    @Nullable private static UUID noctisId;
    @Nullable private static UUID vesperionId;
    private static final Set<UUID> INVADERS = new HashSet<>();
    private static final Set<UUID> ABYSS_PARTY = new HashSet<>();
    private static final List<UUID> PENDING_BLADE = new ArrayList<>();
    @Nullable private static ServerBossEvent bar;

    private EclipseInvasionManager() {}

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
                new SavedData.Factory<>(Data::new, Data::load, null), TenseiCraftMod.MOD_ID + "_eclipse_invasion");
    }

    private static long today(ServerLevel overworld) {
        return overworld.getDayTime() / 24000L;
    }

    private static BlockPos cityCenter(ServerLevel overworld) {
        BlockPos center = CapitalCityManager.resolveVegaCenter(overworld);
        return new BlockPos(center.getX(), CapitalCityManager.resolveCapitalBaseY(overworld), center.getZ());
    }

    /** Frente a la herrería de Megu, al otro lado de la avenida norte. */
    private static BlockPos meguPos(ServerLevel overworld) {
        BlockPos c = cityCenter(overworld);
        return new BlockPos(c.getX() + 40, c.getY(), c.getZ() - 30);
    }

    public static boolean isRunning() {
        return phase != Phase.IDLE && phase != Phase.LETTER;
    }

    public static boolean isNoctisPhase() {
        return phase == Phase.NOCTIS;
    }

    // --- Inicio: la carta ---

    /** El Hechicero Anciano entrega la carta. Quien la reciba desata la invasión al alejarse de él. */
    public static RequestResult request(ServerPlayer player, BlockPos wizard) {
        ServerLevel overworld = player.getServer().overworld();
        if (overworld.getDifficulty() == Difficulty.PEACEFUL) return RequestResult.UNAVAILABLE;
        if (phase == Phase.LETTER) {
            return player.getUUID().equals(starter) ? RequestResult.LETTER_ACTIVE : RequestResult.JOINED;
        }
        if (phase != Phase.IDLE) {
            joinInvasion(player);
            return RequestResult.JOINED;
        }
        if (data(overworld).failedDay == today(overworld)) return RequestResult.WAIT_TOMORROW;
        // El Cultista de los Segadores está asediando Vega: la Orden del Eclipse espera su turno
        if (com.pablo.tenseicraft.quests.CultistSiegeManager.isActive()
                || com.pablo.tenseicraft.aureon.AureonInvasionManager.isRunning()) return RequestResult.CITY_BUSY;

        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        quests.forget(CourtProgress.Q_ECLIPSE_LETTER);
        if (quests.acceptQuest(CourtProgress.Q_ECLIPSE_LETTER)) {
            ModNetworking.sendQuestToast(player, LETTER_TITLE, "0/1", false);
        }
        quests.setQuestTargetPos(CourtProgress.Q_ECLIPSE_LETTER, meguPos(overworld));
        quests.setPinnedQuestId(CourtProgress.Q_ECLIPSE_LETTER);
        ModNetworking.syncQuestsToPlayer(player);

        starter = player.getUUID();
        wizardPos = wizard.immutable();
        setPhase(Phase.LETTER);
        return RequestResult.STARTED;
    }

    private static void joinInvasion(ServerPlayer player) {
        PlayerRpgData rpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (!rpg.hasCourtGrimoire()) return;
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (quests.isQuestClaimed(CourtProgress.Q_ECLIPSE_INVASION)) return;
        if (quests.acceptQuest(CourtProgress.Q_ECLIPSE_INVASION)) {
            ModNetworking.sendQuestToast(player, INVASION_TITLE, "0/1", false);
        }
        if (eventCenter != null) quests.setQuestTargetPos(CourtProgress.Q_ECLIPSE_INVASION, eventCenter);
        quests.setPinnedQuestId(CourtProgress.Q_ECLIPSE_INVASION);
        ModNetworking.syncQuestsToPlayer(player);
    }

    private static void setPhase(Phase next) {
        phase = next;
        phaseTicks = 0;
    }

    // --- Ciclo (cada medio segundo) ---

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (phase == Phase.IDLE || event.getServer().getTickCount() % 10 != 0) return;
        MinecraftServer server = event.getServer();
        ServerLevel overworld = server.overworld();
        phaseTicks++;
        switch (phase) {
            case LETTER -> tickLetter(server, overworld);
            case STORM -> {
                if (phaseTicks % 2 == 0) strikeAround(overworld, eventCenter, 2, 24.0D);
                if (phaseTicks >= STORM_SECONDS * 2) beginWaves(overworld);
            }
            case WAVES -> tickWaves(overworld);
            case NOCTIS, VESPERION, FINAL_WAVE -> tickBattle(overworld);
            case ABYSS -> tickAbyss(server, overworld);
            case REWARD -> tickReward(server, overworld);
            case RETURN -> {
                if (phaseTicks >= 10) beginFinalWave(overworld);
            }
            default -> { }
        }
        if (phaseTicks % 2 == 0 && phase != Phase.LETTER) refreshBar(overworld);
        if (phaseTicks % 2 == 0 && phase.ordinal() >= Phase.WAVES.ordinal()
                && phase != Phase.ABYSS && phase != Phase.REWARD && phase != Phase.RETURN) {
            checkAbandon(overworld);
        }
    }

    private static void tickLetter(MinecraftServer server, ServerLevel overworld) {
        ServerPlayer player = starter == null ? null : server.getPlayerList().getPlayer(starter);
        if (player == null || wizardPos == null) {
            reset(overworld, false);
            return;
        }
        if (player.level() != overworld) return;
        if (player.distanceToSqr(Vec3.atCenterOf(wizardPos)) < LETTER_TRIGGER_DISTANCE * LETTER_TRIGGER_DISTANCE) return;
        beginStorm(player, overworld);
    }

    private static void beginStorm(ServerPlayer player, ServerLevel overworld) {
        eventCenter = player.blockPosition();
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        quests.failQuest(CourtProgress.Q_ECLIPSE_LETTER);
        player.sendSystemMessage(Component.translatable("tenseicraft.eclipse.letter_burns").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));

        overworld.setWeatherParameters(0, 12000, true, true);
        strikeAround(overworld, eventCenter, 4, 10.0D);
        overworld.playSound(null, eventCenter, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.5F, 0.6F);

        for (ServerPlayer p : overworld.getServer().getPlayerList().getPlayers()) {
            if (!inCity(p, overworld) && !p.getUUID().equals(starter)) continue;
            p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 70, 20));
            p.connection.send(new ClientboundSetTitleTextPacket(Component.translatable("tenseicraft.eclipse.start.title")));
            p.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("tenseicraft.eclipse.start.subtitle")));
            p.sendSystemMessage(Component.translatable("tenseicraft.eclipse.start.chat").withStyle(ChatFormatting.LIGHT_PURPLE));
            joinInvasion(p);
        }
        setPhase(Phase.STORM);
    }

    private static boolean inCity(ServerPlayer p, ServerLevel overworld) {
        return p.level() == overworld && CapitalCityManager.isInsideInitialCapital(p.blockPosition());
    }

    private static void strikeAround(ServerLevel level, @Nullable BlockPos center, int bolts, double radius) {
        if (center == null) return;
        RandomSource r = level.getRandom();
        for (int i = 0; i < bolts; i++) {
            double a = r.nextDouble() * Math.PI * 2.0D;
            double d = 4.0D + r.nextDouble() * radius;
            int x = center.getX() + (int) Math.round(Math.cos(a) * d);
            int z = center.getZ() + (int) Math.round(Math.sin(a) * d);
            if (!level.hasChunk(x >> 4, z >> 4)) continue;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
            if (bolt == null) continue;
            bolt.moveTo(x + 0.5D, y, z + 0.5D);
            bolt.setVisualOnly(true);
            level.addFreshEntity(bolt);
        }
    }

    // --- Oleadas ---

    private static void beginWaves(ServerLevel overworld) {
        kills = 0;
        setPhase(Phase.WAVES);
        spawnBatch(overworld, 5 + overworld.getRandom().nextInt(6), ThreatLevel.B);
    }

    private static void tickWaves(ServerLevel overworld) {
        pruneInvaders(overworld);
        if (phaseTicks % 6 == 0 && INVADERS.size() < 3) {
            spawnBatch(overworld, 5 + overworld.getRandom().nextInt(6), kills >= 10 ? ThreatLevel.A : ThreatLevel.B);
            broadcastNear(overworld, Component.translatable("tenseicraft.eclipse.wave").withStyle(ChatFormatting.DARK_PURPLE));
        }
    }

    private static void spawnBatch(ServerLevel overworld, int count, ThreatLevel cultistThreat) {
        for (int i = 0; i < count; i++) {
            BlockPos pos = findSpawnSurface(overworld, eventCenter, 12.0D, 30.0D);
            if (pos == null) continue;
            Mob mob = createInvader(overworld, cultistThreat == ThreatLevel.A);
            if (mob == null) continue;
            spawnTracked(overworld, mob, pos);
            if (mob instanceof EclipseCultistEntity cultist) cultist.configureFor(cultistThreat);
        }
        if (eventCenter != null) {
            overworld.playSound(null, eventCenter, SoundEvents.EVOKER_PREPARE_SUMMON, SoundSource.HOSTILE, 1.4F, 0.7F);
        }
    }

    @Nullable
    private static Mob createInvader(ServerLevel level, boolean late) {
        RandomSource r = level.getRandom();
        if (r.nextBoolean()) {
            EclipseCultistEntity cultist = ModEntities.ECLIPSE_CULTIST.get().create(level);
            if (cultist != null) cultist.setVariant(r.nextInt(3) == 0 ? EclipseCultistEntity.SORCERER : EclipseCultistEntity.ACOLYTE);
            return cultist;
        }
        return switch (r.nextInt(late ? 5 : 4)) {
            case 0 -> ModEntities.HORNLESS_VOIDBORN.get().create(level);
            case 1 -> ModEntities.HORNED_VOIDBORN.get().create(level);
            case 2 -> ModEntities.VOIDBORN_STALKER.get().create(level);
            case 3 -> ModEntities.VOIDBORN.get().create(level);
            default -> {
                VoidbornEntity vb = ModEntities.VOIDBORN.get().create(level);
                if (vb != null) vb.setRankA(true);
                yield vb;
            }
        };
    }

    /** Registra al invasor ANTES de añadirlo: el filtro de entrada descarta a los que no están en la lista. */
    private static void spawnTracked(ServerLevel level, Mob mob, BlockPos pos) {
        mob.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, level.getRandom().nextFloat() * 360.0F, 0.0F);
        mob.setPersistenceRequired();
        mob.getPersistentData().putBoolean(TAG, true);
        if (!(mob instanceof EclipseCultistEntity) && !(mob instanceof EclipseBossEntity)) {
            mob.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.EVENT, null);
        }
        if (mob instanceof VoidbornStalkerEntity stalker) stalker.makeInvasionHunter();
        INVADERS.add(mob.getUUID());
        if (!level.addFreshEntity(mob)) {
            INVADERS.remove(mob.getUUID());
            return;
        }
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, mob.getX(), mob.getY() + 1.0D, mob.getZ(), 18, 0.4D, 0.8D, 0.4D, 0.08D);
    }

    /** Suelo libre a nivel de calle alrededor de un punto (también lo usa la invasión de Aureon). */
    @Nullable
    public static BlockPos findSpawnSurface(ServerLevel level, @Nullable BlockPos center, double minR, double maxR) {
        if (center == null) return null;
        RandomSource r = level.getRandom();
        for (int attempt = 0; attempt < 40; attempt++) {
            double a = r.nextDouble() * Math.PI * 2.0D;
            double d = minR + r.nextDouble() * (maxR - minR);
            int x = center.getX() + (int) Math.round(Math.cos(a) * d);
            int z = center.getZ() + (int) Math.round(Math.sin(a) * d);
            if (!level.hasChunk(x >> 4, z >> 4)) continue;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (Math.abs(y - center.getY()) > 4) continue; // a nivel de calle, nunca en los tejados
            BlockPos feet = new BlockPos(x, y, z);
            if (isStandable(level, feet)) return feet;
        }
        return null;
    }

    private static boolean isStandable(ServerLevel level, BlockPos feet) {
        BlockPos ground = feet.below();
        BlockState groundState = level.getBlockState(ground);
        return groundState.getFluidState().isEmpty()
                && groundState.isFaceSturdy(level, ground, Direction.UP)
                && level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty();
    }

    /** Olvida a los invasores que ya no existen (descargados o eliminados sin morir). */
    private static void pruneInvaders(ServerLevel overworld) {
        INVADERS.removeIf(id -> {
            Entity e = overworld.getEntity(id);
            return e == null ? !isBoss(id) && phaseTicks % 20 == 0 && !anyLevelHas(overworld, id) : !e.isAlive();
        });
    }

    private static boolean anyLevelHas(ServerLevel overworld, UUID id) {
        for (ServerLevel level : overworld.getServer().getAllLevels()) {
            if (level.getEntity(id) != null) return true;
        }
        return false;
    }

    private static boolean isBoss(UUID id) {
        return id.equals(noctisId) || id.equals(vesperionId);
    }

    @SubscribeEvent
    public static void onInvaderDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (phase == Phase.IDLE || dead.level().isClientSide() || !INVADERS.remove(dead.getUUID())) return;
        if (!(dead.level() instanceof ServerLevel level)) return;
        ServerLevel overworld = level.getServer().overworld();
        if (phase == Phase.WAVES && !(dead instanceof EclipseBossEntity)) {
            kills++;
            if (kills >= KILLS_FOR_NOCTIS) spawnNoctis(overworld, 1.0F);
        } else if (phase == Phase.FINAL_WAVE && countMinions() == 0) {
            spawnVesperion(overworld);
        }
    }

    /** Noctis, la última oleada o Vesperion: limpia la lista y, si la oleada final se vació sin muertes, sigue. */
    private static void tickBattle(ServerLevel overworld) {
        pruneInvaders(overworld);
        if (phase == Phase.FINAL_WAVE && countMinions() == 0) spawnVesperion(overworld);
    }

    private static int countMinions() {
        int n = 0;
        for (UUID id : INVADERS) if (!isBoss(id)) n++;
        return n;
    }

    // --- Noctis ---

    private static void spawnNoctis(ServerLevel overworld, float health) {
        BlockPos pos = findSpawnSurface(overworld, eventCenter, 6.0D, 14.0D);
        if (pos == null) pos = eventCenter;
        if (pos == null) return;
        EclipseBossEntity noctis = ModEntities.NOCTIS.get().create(overworld);
        if (noctis == null) return;
        spawnTracked(overworld, noctis, pos);
        noctis.configure(health);
        noctisId = noctis.getUUID();
        setPhase(Phase.NOCTIS);
        strikeAround(overworld, pos, 1, 0.5D);
        SpawnVfx3dPayload.sendPillar(overworld, pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, 0x6611AA, 2.4F, 40);
        for (ServerPlayer p : nearbyDefenders(overworld)) {
            p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 60, 20));
            p.connection.send(new ClientboundSetTitleTextPacket(Component.translatable("entity.tenseicraft.noctis").withStyle(ChatFormatting.DARK_PURPLE)));
            p.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("tenseicraft.eclipse.noctis.subtitle")));
            p.sendSystemMessage(Component.translatable("tenseicraft.eclipse.noctis.arrive").withStyle(ChatFormatting.DARK_PURPLE));
        }
    }

    /** Noctis termina el Hechizo Inverso: el grupo de su objetivo cae con él al Abismo. */
    public static void onNoctisInverseSpell(ServerLevel level, EclipseBossEntity noctis) {
        if (phase != Phase.NOCTIS) return;
        ServerPlayer victim = noctis.getTarget() instanceof ServerPlayer sp && sp.isAlive() ? sp : null;
        if (victim == null) {
            double best = 24.0D * 24.0D;
            for (ServerPlayer p : level.players()) {
                double d = p.distanceToSqr(noctis);
                if (p.isAlive() && !p.isSpectator() && d < best) {
                    best = d;
                    victim = p;
                }
            }
        }
        if (victim == null) {
            noctis.setHealth(noctis.getMaxHealth() * 0.6F); // nadie a quien llevarse: recupera fuerzas
            return;
        }
        ServerLevel abyss = level.getServer().getLevel(ModDimensions.ABYSS_RIFT_LEVEL);
        if (abyss == null) return;

        // Los invasores que quedan se disuelven con la tormenta: la ciudad respira mientras tanto
        discardAll(level.getServer(), true);
        SpawnVfx3dPayload.sendDomainDome(level, noctis.getX(), noctis.getY(), noctis.getZ(), 0x220033, 9.0F, 30);
        INVADERS.remove(noctis.getUUID());
        noctis.discard();
        noctisId = null;

        AbyssTeleportHelper.enterAbyssRift(victim);
        if (!ModDimensions.isAbyssRift(victim.level())) {
            spawnNoctis(level, 0.5F); // el Abismo no respondió: la pelea sigue en la ciudad
            return;
        }
        ABYSS_PARTY.clear();
        for (ServerPlayer p : abyss.players()) {
            if (p.distanceToSqr(victim) <= 32.0D * 32.0D) ABYSS_PARTY.add(p.getUUID());
        }
        BlockPos pos = findSpawnSurface(abyss, victim.blockPosition(), 5.0D, 9.0D);
        if (pos == null) pos = victim.blockPosition().offset(3, 0, 0);
        EclipseBossEntity abyssNoctis = ModEntities.NOCTIS.get().create(abyss);
        if (abyssNoctis == null) return;
        abyssNoctis.markInverseUsed();
        spawnTracked(abyss, abyssNoctis, pos);
        abyssNoctis.configure(0.5F);
        abyssNoctis.setTarget(victim);
        noctisId = abyssNoctis.getUUID();
        abyssEmptyHalfSeconds = 0;
        setPhase(Phase.ABYSS);
        for (UUID id : ABYSS_PARTY) {
            ServerPlayer p = abyss.getServer().getPlayerList().getPlayer(id);
            if (p != null) p.sendSystemMessage(Component.translatable("tenseicraft.eclipse.noctis.abyss").withStyle(ChatFormatting.DARK_PURPLE));
        }
    }

    private static void tickAbyss(MinecraftServer server, ServerLevel overworld) {
        ServerLevel abyss = server.getLevel(ModDimensions.ABYSS_RIFT_LEVEL);
        boolean anyone = false;
        if (abyss != null) {
            for (UUID id : ABYSS_PARTY) {
                ServerPlayer p = server.getPlayerList().getPlayer(id);
                if (p != null && p.isAlive() && p.level() == abyss) {
                    anyone = true;
                    break;
                }
            }
        }
        abyssEmptyHalfSeconds = anyone ? 0 : abyssEmptyHalfSeconds + 1;
        if (abyssEmptyHalfSeconds < ABYSS_WIPE_SECONDS * 2) return;

        // El grupo cayó o huyó: Noctis vuelve a la ciudad a por más
        if (abyss != null && noctisId != null) {
            Entity old = abyss.getEntity(noctisId);
            if (old != null) old.discard();
        }
        INVADERS.remove(noctisId);
        noctisId = null;
        broadcastNear(overworld, Component.translatable("tenseicraft.eclipse.noctis.returns").withStyle(ChatFormatting.DARK_PURPLE));
        spawnNoctis(overworld, 0.6F);
    }

    // --- Recompensa del Abismo y regreso ---

    private static void onNoctisDefeated(ServerLevel level, EclipseBossEntity noctis) {
        noctisId = null;
        MinecraftServer server = level.getServer();
        List<ServerPlayer> winners = new ArrayList<>();
        if (ModDimensions.isAbyssRift(level)) {
            for (UUID id : ABYSS_PARTY) {
                ServerPlayer p = server.getPlayerList().getPlayer(id);
                if (p != null && p.level() == level) winners.add(p);
            }
        }
        for (ServerPlayer p : level.players()) {
            if (!winners.contains(p) && p.distanceToSqr(noctis) <= 48.0D * 48.0D) winners.add(p);
        }
        PENDING_BLADE.clear();
        for (ServerPlayer p : winners) {
            p.sendSystemMessage(Component.translatable("tenseicraft.eclipse.noctis.defeated").withStyle(ChatFormatting.DARK_PURPLE));
            PlayerRpgData rpg = p.getData(ModAttachments.PLAYER_RPG_DATA);
            PlayerQuestData quests = p.getData(ModAttachments.PLAYER_QUEST_DATA);
            if (!rpg.hasCourtGrimoire() || !quests.isQuestActive(CourtProgress.Q_ECLIPSE_INVASION)) continue;
            if (rpg.isAntiMagicMage()) {
                // Primero el presentimiento; la hoja despierta unos segundos después
                p.sendSystemMessage(Component.translatable("tenseicraft.eclipse.reward.grimoire_stirs")
                        .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
                p.playNotifySound(SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 1.0F, 0.6F);
                PENDING_BLADE.add(p.getUUID());
            } else {
                p.sendSystemMessage(Component.translatable("tenseicraft.eclipse.reward.seal_breaks")
                        .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC));
                VegaBreachManager.teachPortalKey(p, rpg);
            }
        }
        setPhase(Phase.REWARD);
    }

    private static void tickReward(MinecraftServer server, ServerLevel overworld) {
        if (phaseTicks == 6) {
            for (UUID id : PENDING_BLADE) {
                ServerPlayer p = server.getPlayerList().getPlayer(id);
                if (p == null) continue;
                if (p.level() instanceof ServerLevel sl) {
                    SpawnVfx3dPayload.sendSpellNullify(sl, p.getX(), p.getY() + 1.0D, p.getZ(), 2.2F, 30);
                    SpawnVfx3dPayload.sendShockwave(sl, p.getX(), p.getY() + 0.1D, p.getZ(), 0x222228, 3.0F, 20);
                    sl.playSound(null, p.blockPosition(), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.PLAYERS, 0.8F, 1.4F);
                }
                VegaBreachManager.teachPortalKey(p, p.getData(ModAttachments.PLAYER_RPG_DATA));
            }
            PENDING_BLADE.clear();
        }
        if (phaseTicks < 14) return;
        // De vuelta a la ciudad con todo el grupo
        ServerLevel abyss = server.getLevel(ModDimensions.ABYSS_RIFT_LEVEL);
        for (UUID id : ABYSS_PARTY) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null && abyss != null && p.level() == abyss) {
                AbyssTeleportHelper.exitAbyssRift(p);
            }
        }
        ABYSS_PARTY.clear();
        broadcastNear(overworld, Component.translatable("tenseicraft.eclipse.final_warning").withStyle(ChatFormatting.GOLD));
        setPhase(Phase.RETURN);
    }

    private static void beginFinalWave(ServerLevel overworld) {
        setPhase(Phase.FINAL_WAVE);
        spawnBatch(overworld, FINAL_WAVE_SIZE, ThreatLevel.A);
        strikeAround(overworld, eventCenter, 3, 16.0D);
        if (countMinions() == 0) spawnVesperion(overworld);
    }

    // --- Vesperion ---

    private static void spawnVesperion(ServerLevel overworld) {
        if (vesperionId != null) return;
        BlockPos pos = findSpawnSurface(overworld, eventCenter, 6.0D, 14.0D);
        if (pos == null) pos = eventCenter;
        if (pos == null) return;
        EclipseBossEntity vesperion = ModEntities.VESPERION.get().create(overworld);
        if (vesperion == null) return;
        spawnTracked(overworld, vesperion, pos);
        vesperion.configure(1.0F);
        vesperionId = vesperion.getUUID();
        setPhase(Phase.VESPERION);
        strikeAround(overworld, pos, 3, 4.0D);
        SpawnVfx3dPayload.sendPillar(overworld, pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, 0xFFAA22, 3.0F, 50);
        SpawnVfx3dPayload.sendShockwave(overworld, pos.getX() + 0.5D, pos.getY() + 0.1D, pos.getZ() + 0.5D, 0xFFAA22, 10.0F, 30);
        for (ServerPlayer p : nearbyDefenders(overworld)) {
            p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 70, 20));
            p.connection.send(new ClientboundSetTitleTextPacket(Component.translatable("entity.tenseicraft.vesperion").withStyle(ChatFormatting.GOLD)));
            p.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("tenseicraft.eclipse.vesperion.subtitle")));
            p.sendSystemMessage(Component.translatable("tenseicraft.eclipse.vesperion.arrive").withStyle(ChatFormatting.GOLD));
            p.playNotifySound(SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 1.0F, 0.7F);
        }
    }

    /** Vesperion, a media vida, llama a sus hechiceros. */
    public static void summonGuard(ServerLevel level, EclipseBossEntity boss, int count) {
        if (phase == Phase.IDLE) return;
        for (int i = 0; i < count; i++) {
            BlockPos pos = findSpawnSurface(level, boss.blockPosition(), 3.0D, 7.0D);
            if (pos == null) continue;
            EclipseCultistEntity mage = ModEntities.ECLIPSE_CULTIST.get().create(level);
            if (mage == null) continue;
            mage.setVariant(EclipseCultistEntity.SORCERER);
            spawnTracked(level, mage, pos);
            mage.configureFor(ThreatLevel.A);
        }
    }

    private static void onVesperionDefeated(ServerLevel level) {
        vesperionId = null;
        MinecraftServer server = level.getServer();
        ServerLevel overworld = server.overworld();
        discardAll(server, false);
        overworld.setWeatherParameters(6000, 0, false, false);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            PlayerQuestData quests = p.getData(ModAttachments.PLAYER_QUEST_DATA);
            boolean involved = quests.isQuestActive(CourtProgress.Q_ECLIPSE_INVASION);
            if (!involved && !inCity(p, overworld)) continue;
            p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 80, 20));
            p.connection.send(new ClientboundSetTitleTextPacket(Component.translatable("tenseicraft.eclipse.victory.title")));
            p.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("tenseicraft.eclipse.victory.subtitle")));
            p.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.0F);
            if (involved) {
                quests.setProgress(CourtProgress.Q_ECLIPSE_INVASION, 1);
                quests.claimReward(CourtProgress.Q_ECLIPSE_INVASION, p);
                ModNetworking.sendQuestToast(p, INVASION_TITLE, "1/1", true);
                ModNetworking.syncQuestsToPlayer(p);
                p.sendSystemMessage(Component.translatable("tenseicraft.eclipse.victory.chat").withStyle(ChatFormatting.GOLD));
                grantVesperionRelic(p);
            }
        }
        reset(overworld, false);
    }

    /**
     * Lo que Vesperion deja en el grimorio de cada mago que lo enfrentó: la Supernova de Astralis,
     * o la Quiebraeclipse si el grimorio es Antimagia.
     */
    public static void grantVesperionRelic(ServerPlayer player) {
        PlayerRpgData rpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (!rpg.hasCourtGrimoire()) return;
        boolean antiMagic = rpg.isAntiMagicMage();
        String spellId = antiMagic
                ? AntiMagicBlade.BREAKER.getSpell().getSpellId()
                : CourtSpells.SUPERNOVA_OF_ASTRALIS.get().getSpellId();
        rpg.unlockGrimoireSpell(spellId, 1);
        if (rpg.isGrimoireSummoned()) {
            GrimoireElementHelper.equipPersonalGrimoire(player, rpg); // la página nueva aparece al momento
        }
        ModNetworking.syncToPlayer(player);
        if (player.level() instanceof ServerLevel sl) {
            if (antiMagic) {
                SpawnVfx3dPayload.sendSpellNullify(sl, player.getX(), player.getY() + 1.0D, player.getZ(), 2.4F, 30);
                SpawnVfx3dPayload.sendShockwave(sl, player.getX(), player.getY() + 0.1D, player.getZ(), 0x111114, 4.0F, 24);
            } else {
                SpawnVfx3dPayload.sendPillar(sl, player.getX(), player.getY(), player.getZ(), 0xFFF2C0, 1.8F, 36);
                SpawnVfx3dPayload.sendShockwave(sl, player.getX(), player.getY() + 0.1D, player.getZ(), 0xFFB838, 4.0F, 24);
            }
            sl.playSound(null, player.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.0F, antiMagic ? 0.6F : 1.4F);
        }
        if (antiMagic) {
            com.pablo.tenseicraft.magic.GrimoireDemon.onBladeAwakened(player, AntiMagicBlade.BREAKER);
            ModNetworking.sendQuestToast(player, "item.tenseicraft.eclipse_breaker", "tenseicraft.antimagic.affinity.toast", true);
            return;
        }
        player.sendSystemMessage(Component.translatable("tenseicraft.eclipse.relic.header"));
        player.sendSystemMessage(Component.translatable("tenseicraft.eclipse.relic.spell"));
    }

    /** Llamado al morir un jefe del Eclipse. */
    public static void onBossDefeated(ServerLevel level, EclipseBossEntity boss) {
        INVADERS.remove(boss.getUUID());
        if (boss.isVesperion()) {
            if (boss.getUUID().equals(vesperionId)) onVesperionDefeated(level);
        } else if (boss.getUUID().equals(noctisId) && (phase == Phase.ABYSS || phase == Phase.NOCTIS)) {
            onNoctisDefeated(level, boss);
        }
    }

    // --- Derrota ---

    private static List<ServerPlayer> nearbyDefenders(ServerLevel overworld) {
        List<ServerPlayer> list = new ArrayList<>();
        if (eventCenter == null) return list;
        for (ServerPlayer p : overworld.players()) {
            if (p.isAlive() && !p.isSpectator() && p.distanceToSqr(Vec3.atCenterOf(eventCenter)) <= DEFENDER_RADIUS * DEFENDER_RADIUS) {
                list.add(p);
            }
        }
        return list;
    }

    private static void checkAbandon(ServerLevel overworld) {
        secondsUndefended = nearbyDefenders(overworld).isEmpty() ? secondsUndefended + 1 : 0;
        if (secondsUndefended >= ABANDON_SECONDS) fail(overworld);
    }

    private static void fail(ServerLevel overworld) {
        Data saved = data(overworld);
        saved.failedDay = today(overworld);
        saved.setDirty();
        VegaBreachManager.damageCity(overworld);
        for (ServerPlayer p : overworld.getServer().getPlayerList().getPlayers()) {
            PlayerQuestData quests = p.getData(ModAttachments.PLAYER_QUEST_DATA);
            boolean involved = quests.isQuestActive(CourtProgress.Q_ECLIPSE_INVASION);
            if (!involved && !inCity(p, overworld)) continue;
            if (involved) {
                quests.failQuest(CourtProgress.Q_ECLIPSE_INVASION);
                ModNetworking.syncQuestsToPlayer(p);
            }
            p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 70, 20));
            p.connection.send(new ClientboundSetTitleTextPacket(Component.translatable("tenseicraft.eclipse.failed.title")));
            p.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("tenseicraft.eclipse.failed.subtitle")));
            p.sendSystemMessage(Component.translatable(involved ? "tenseicraft.eclipse.failed.retry" : "tenseicraft.eclipse.failed.chat")
                    .withStyle(ChatFormatting.RED));
            p.playNotifySound(SoundEvents.WITHER_DEATH, SoundSource.HOSTILE, 0.8F, 0.7F);
        }
        reset(overworld, true);
    }

    /** Termina el evento y retira a todos los invasores. */
    private static void reset(ServerLevel overworld, boolean clearWeather) {
        discardAll(overworld.getServer(), false);
        if (clearWeather) overworld.setWeatherParameters(6000, 0, false, false);
        if (phase == Phase.LETTER && starter != null) {
            ServerPlayer p = overworld.getServer().getPlayerList().getPlayer(starter);
            if (p != null) {
                p.getData(ModAttachments.PLAYER_QUEST_DATA).failQuest(CourtProgress.Q_ECLIPSE_LETTER);
                ModNetworking.syncQuestsToPlayer(p);
            }
        }
        phase = Phase.IDLE;
        phaseTicks = 0;
        kills = 0;
        secondsUndefended = 0;
        starter = null;
        wizardPos = null;
        eventCenter = null;
        noctisId = null;
        vesperionId = null;
        ABYSS_PARTY.clear();
        PENDING_BLADE.clear();
        removeBar();
    }

    private static void discardAll(MinecraftServer server, boolean keepBosses) {
        for (ServerLevel level : server.getAllLevels()) {
            for (UUID id : new ArrayList<>(INVADERS)) {
                if (keepBosses && isBoss(id)) continue;
                Entity e = level.getEntity(id);
                if (e != null) {
                    e.discard();
                    INVADERS.remove(id);
                }
            }
        }
        if (!keepBosses) INVADERS.clear();
        else INVADERS.removeIf(id -> !isBoss(id));
    }

    // --- Barra ---

    private static void refreshBar(ServerLevel overworld) {
        Component name = switch (phase) {
            case STORM -> Component.translatable("tenseicraft.eclipse.bar.storm");
            case WAVES -> Component.translatable("tenseicraft.eclipse.bar.waves", kills, KILLS_FOR_NOCTIS);
            case FINAL_WAVE -> Component.translatable("tenseicraft.eclipse.bar.final", countMinions());
            default -> null;
        };
        if (name == null) {
            removeBar();
            return;
        }
        if (bar == null) {
            bar = new ServerBossEvent(name, BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.NOTCHED_20);
        }
        bar.setName(name);
        bar.setProgress(phase == Phase.WAVES ? Math.min(1.0F, kills / (float) KILLS_FOR_NOCTIS)
                : phase == Phase.FINAL_WAVE ? Math.min(1.0F, countMinions() / (float) FINAL_WAVE_SIZE) : 1.0F);
        List<ServerPlayer> viewers = nearbyDefenders(overworld);
        for (ServerPlayer p : overworld.getServer().getPlayerList().getPlayers()) {
            if (viewers.contains(p)) bar.addPlayer(p);
            else bar.removePlayer(p);
        }
    }

    private static void removeBar() {
        if (bar != null) {
            bar.removeAllPlayers();
            bar = null;
        }
    }

    private static void broadcastNear(ServerLevel overworld, Component msg) {
        for (ServerPlayer p : nearbyDefenders(overworld)) p.sendSystemMessage(msg);
    }

    // --- Filtros: invasores huérfanos y personajes únicos protegidos ---

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        Entity e = event.getEntity();
        if (e.getPersistentData().getBoolean(TAG) && !INVADERS.contains(e.getUUID())) {
            event.setCanceled(true); // quedó de un evento que ya terminó (o de antes de un reinicio)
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

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        // Quien lleva la carta se fue antes de salir de la torre: la carta vuelve al Hechicero
        if (phase == Phase.LETTER && event.getEntity().getUUID().equals(starter)
                && event.getEntity() instanceof ServerPlayer sp) {
            sp.getData(ModAttachments.PLAYER_QUEST_DATA).failQuest(CourtProgress.Q_ECLIPSE_LETTER);
            reset(sp.getServer().overworld(), false);
        }
    }

    /** Un reinicio a mitad del evento no cuenta como derrota; los invasores que queden se descartan al cargar. */
    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        phase = Phase.IDLE;
        INVADERS.clear();
        ABYSS_PARTY.clear();
        PENDING_BLADE.clear();
        starter = null;
        wizardPos = null;
        eventCenter = null;
        noctisId = null;
        vesperionId = null;
        bar = null;
    }

    // --- Comandos de prueba ---

    /** Empieza en la tormenta, alrededor del jugador, sin requisitos ni espera de un día. */
    public static boolean testStart(ServerPlayer player) {
        ServerLevel overworld = player.getServer().overworld();
        if (phase != Phase.IDLE || player.level() != overworld) return false;
        player.getData(ModAttachments.PLAYER_QUEST_DATA).forget(CourtProgress.Q_ECLIPSE_INVASION);
        starter = player.getUUID();
        wizardPos = player.blockPosition();
        beginStorm(player, overworld);
        return true;
    }

    /** Salta a Noctis (desde la tormenta o las oleadas). */
    public static boolean testNoctis(ServerPlayer player) {
        if (!testStart(player) && phase != Phase.STORM && phase != Phase.WAVES) return false;
        ServerLevel overworld = player.getServer().overworld();
        discardAll(player.getServer(), false);
        kills = KILLS_FOR_NOCTIS;
        spawnNoctis(overworld, 1.0F);
        return true;
    }

    /** Salta a la última oleada (como si el grupo acabara de volver del Abismo). */
    public static boolean testFinal(ServerPlayer player) {
        if (!testStart(player) && phase == Phase.IDLE) return false;
        discardAll(player.getServer(), false);
        noctisId = null;
        beginFinalWave(player.getServer().overworld());
        return true;
    }

    public static boolean testLose(ServerLevel overworld) {
        if (phase == Phase.IDLE) return false;
        fail(overworld);
        return true;
    }

    /** Termina el evento sin ganar ni perder, y olvida la misión y la derrota de hoy. */
    public static void testReset(ServerPlayer player) {
        ServerLevel overworld = player.getServer().overworld();
        reset(overworld, true);
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        quests.forget(CourtProgress.Q_ECLIPSE_LETTER);
        quests.forget(CourtProgress.Q_ECLIPSE_INVASION);
        ModNetworking.syncQuestsToPlayer(player);
        Data saved = data(overworld);
        saved.failedDay = -1L;
        saved.setDirty();
    }
}
