package com.pablo.tenseicraft.aureon;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.court.EclipseInvasionManager;
import com.pablo.tenseicraft.entities.AliceNpcEntity;
import com.pablo.tenseicraft.entities.ElderWizardNpcEntity;
import com.pablo.tenseicraft.entities.ErikaEntity;
import com.pablo.tenseicraft.entities.GuildMasterNpcEntity;
import com.pablo.tenseicraft.entities.KingNovaEntity;
import com.pablo.tenseicraft.entities.MeguNpcEntity;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.entities.RedfoxEntity;
import com.pablo.tenseicraft.entities.ShadowFrogNpcEntity;
import com.pablo.tenseicraft.entities.TomperNpcEntity;
import com.pablo.tenseicraft.entities.TownswomanNpcEntity;
import com.pablo.tenseicraft.entities.WindMasterNpcEntity;
import com.pablo.tenseicraft.entities.WorldTravelerNpcEntity;
import com.pablo.tenseicraft.entities.ai.TelegraphedAttack;
import com.pablo.tenseicraft.network.CombatFeedbackPayload;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import com.pablo.tenseicraft.quests.CultistSiegeManager;
import com.pablo.tenseicraft.story.Chapter3Story;
import com.pablo.tenseicraft.world.altair.AltairCity;
import com.pablo.tenseicraft.world.city.CapitalCityManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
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
 * La invasión de Aureon sobre Altair (Cap. 3 · Acto 1).
 * <ol>
 *   <li>Empieza cuando llega a la ciudad alguien con la misión. Cualquiera puede unirse a la defensa.</li>
 *   <li>Tres oleadas, cada una con su capitán; el último llega ya iluminado.</li>
 *   <li>Diego, el comandante. Nadie muere contra él: se cae a 1 de vida. La escena empieza cuando caen todos, tres
 *       minutos después de que se ilumine, o si su vida baja al mínimo (entonces lanza su Veredicto).</li>
 *   <li>Cada participante vive la cinemática y Aureon se retira con lo que vino a buscar.</li>
 * </ol>
 * Uno por servidor y solo en memoria: un reinicio o una ciudad sin defensores lo suspende y se puede repetir.
 * En mundos sin Altair ocurre en Ciudad Vega.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class AureonInvasionManager {

    public static final String TAG = "TenseiAureonInvader";

    private static final int[] WAVE_SIZES = {8, 10, 12};
    private static final double EXTRA_PER_DEFENDER = 0.25D;
    private static final double MAX_SCALE = 2.0D;
    private static final double DEFENDER_RADIUS = 112.0D;
    private static final double VERDICT_RADIUS = 48.0D;

    // Duraciones en medios segundos
    private static final int OMEN = 12;
    private static final int WAVE_BREAK = 16;
    private static final int ABANDON = 180;
    private static final int DIEGO_AFTER_LIGHT = 360;
    /** Límite por si Diego nunca llega a iluminarse. */
    private static final int DIEGO_MAX = 1200;
    private static final int VERDICT = 7;
    private static final int SCENE_MAX = 360;
    private static final int STRAGGLERS_AFTER = 180;

    private enum Phase { IDLE, OMEN, WAVE, BREAK, DIEGO, VERDICT, SCENE }

    private static Phase phase = Phase.IDLE;
    private static int phaseTicks;
    private static int undefended;
    private static int wave;
    private static int waveTotal;
    private static int lightTicks;
    private static boolean skipWaves;
    @Nullable private static BlockPos center;
    @Nullable private static UUID diegoId;
    @Nullable private static ServerBossEvent bar;
    private static final Set<UUID> INVADERS = new HashSet<>();
    private static final Set<UUID> PARTICIPANTS = new HashSet<>();
    private static final Set<UUID> DOWNED = new HashSet<>();
    private static final Set<UUID> WATCHING = new HashSet<>();

    private AureonInvasionManager() {}

    public static boolean isRunning() {
        return phase != Phase.IDLE;
    }

    /** Centro de la batalla: la plaza de Altair, o la de Vega en mundos sin Altair. */
    public static BlockPos battleCenter(ServerLevel level) {
        ServerLevel overworld = level.getServer().overworld();
        BlockPos altair = AltairCity.getPlazaPos(overworld);
        if (altair != null) return altair;
        BlockPos vega = CapitalCityManager.resolveVegaCenter(overworld);
        return new BlockPos(vega.getX(), CapitalCityManager.resolveCapitalBaseY(overworld), vega.getZ());
    }

    /** Intenta empezar la batalla alrededor de {@code player}, que ya está en la ciudad. */
    public static boolean tryStart(ServerPlayer player, boolean onlyCommander) {
        ServerLevel overworld = player.getServer().overworld();
        if (phase != Phase.IDLE || player.level() != overworld || player.isSpectator()) return false;
        if (overworld.getDifficulty() == Difficulty.PEACEFUL) {
            player.displayClientMessage(Component.translatable("tenseicraft.aureon.peaceful")
                    .withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        if (EclipseInvasionManager.isRunning() || CultistSiegeManager.isActive()) return false;
        begin(overworld, battleCenter(overworld), onlyCommander);
        return true;
    }

    private static void begin(ServerLevel overworld, BlockPos at, boolean onlyCommander) {
        clearState();
        center = at.immutable();
        skipWaves = onlyCommander;
        setPhase(Phase.OMEN);
        for (ServerPlayer p : defenders(overworld)) {
            title(p, Component.translatable("tenseicraft.aureon.start.title").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                    Component.translatable("tenseicraft.aureon.start.subtitle").withStyle(ChatFormatting.YELLOW), 80);
            p.sendSystemMessage(Component.translatable("tenseicraft.aureon.start.chat").withStyle(ChatFormatting.GOLD));
            p.playNotifySound(SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 32.0F, 0.8F);
            p.playNotifySound(SoundEvents.BELL_BLOCK, SoundSource.NEUTRAL, 2.0F, 0.7F);
        }
    }

    private static void setPhase(Phase next) {
        phase = next;
        phaseTicks = 0;
    }

    // --- Ciclo (cada medio segundo) ---

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (phase == Phase.IDLE || event.getServer().getTickCount() % 10 != 0) return;
        ServerLevel overworld = event.getServer().overworld();
        phaseTicks++;
        List<ServerPlayer> defenders = defenders(overworld);
        if (phase != Phase.SCENE) {
            for (ServerPlayer p : defenders) PARTICIPANTS.add(p.getUUID());
            undefended = defenders.isEmpty() ? undefended + 1 : 0;
            if (undefended >= ABANDON) {
                suspend(overworld);
                return;
            }
        }
        switch (phase) {
            case OMEN -> {
                if (phaseTicks >= OMEN) {
                    if (skipWaves) spawnDiego(overworld);
                    else startWave(overworld, 0, defenders.size());
                }
            }
            case WAVE -> tickWave(overworld);
            case BREAK -> {
                if (phaseTicks >= WAVE_BREAK) {
                    if (wave + 1 < WAVE_SIZES.length) startWave(overworld, wave + 1, defenders.size());
                    else spawnDiego(overworld);
                }
            }
            case DIEGO -> tickDiego(overworld, defenders);
            case VERDICT -> {
                if (phaseTicks >= VERDICT) strikeVerdict(overworld);
            }
            case SCENE -> tickScene(overworld);
            default -> { }
        }
        if (phase == Phase.IDLE) return;
        if (phase != Phase.SCENE) ambience(overworld, defenders);
        for (UUID id : DOWNED) {
            ServerPlayer p = overworld.getServer().getPlayerList().getPlayer(id);
            if (p != null) holdDown(p);
        }
        if (phaseTicks % 2 == 0) refreshBar(defenders);
    }

    // --- Oleadas ---

    private static void startWave(ServerLevel overworld, int index, int defenders) {
        wave = index;
        double scale = Math.min(MAX_SCALE, 1.0D + EXTRA_PER_DEFENDER * Math.max(0, defenders - 1));
        int count = (int) Math.round(WAVE_SIZES[index] * scale);
        int clerics = Math.max(1, count / 5);
        setPhase(Phase.WAVE);
        for (int i = 0; i < count; i++) {
            int variant = i == 0 ? AureonWarriorEntity.CAPTAIN
                    : i <= clerics ? AureonWarriorEntity.CLERIC : AureonWarriorEntity.SOLDIER;
            spawnWarrior(overworld, variant, i == 0 && index == WAVE_SIZES.length - 1);
        }
        waveTotal = Math.max(1, INVADERS.size());
        for (ServerPlayer p : defenders(overworld)) {
            title(p, Component.empty(), Component.translatable("tenseicraft.aureon.wave", index + 1, WAVE_SIZES.length)
                    .withStyle(ChatFormatting.GOLD), 50);
            p.playNotifySound(SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 24.0F, 1.0F);
        }
    }

    private static void spawnWarrior(ServerLevel overworld, int variant, boolean illuminated) {
        BlockPos pos = EclipseInvasionManager.findSpawnSurface(overworld, center, 12.0D, 30.0D);
        if (pos == null) return;
        AureonWarriorEntity warrior = ModEntities.AUREON_WARRIOR.get().create(overworld);
        if (warrior == null) return;
        warrior.setVariant(variant);
        if (!spawnTracked(overworld, warrior, pos)) return;
        warrior.configure();
        if (illuminated) warrior.illuminate();
    }

    /** Registra al invasor ANTES de añadirlo: el filtro de entrada descarta a los que no están en la lista. */
    private static boolean spawnTracked(ServerLevel level, AureonFighterEntity mob, BlockPos pos) {
        mob.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, level.getRandom().nextFloat() * 360.0F, 0.0F);
        mob.getPersistentData().putBoolean(TAG, true);
        INVADERS.add(mob.getUUID());
        if (!level.addFreshEntity(mob)) {
            INVADERS.remove(mob.getUUID());
            return false;
        }
        level.sendParticles(ParticleTypes.END_ROD, mob.getX(), mob.getY() + 1.0D, mob.getZ(), 16, 0.3D, 0.9D, 0.3D, 0.05D);
        return true;
    }

    private static void tickWave(ServerLevel overworld) {
        INVADERS.removeIf(id -> {
            Entity e = overworld.getEntity(id);
            return e == null ? phaseTicks % 20 == 0 : !e.isAlive();
        });
        // Nadie se pierde: los últimos brillan y quien se alejó vuelve a la plaza
        if (phaseTicks % 20 == 0) {
            for (UUID id : INVADERS) {
                if (!(overworld.getEntity(id) instanceof LivingEntity e)) continue;
                if (phaseTicks >= STRAGGLERS_AFTER || INVADERS.size() <= 3) {
                    e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 260, 0, false, false));
                }
                if (e.distanceToSqr(Vec3.atCenterOf(center)) > 64.0D * 64.0D) {
                    BlockPos back = EclipseInvasionManager.findSpawnSurface(overworld, center, 8.0D, 24.0D);
                    if (back != null) e.teleportTo(back.getX() + 0.5D, back.getY(), back.getZ() + 0.5D);
                }
            }
        }
        if (!INVADERS.isEmpty()) return;
        setPhase(Phase.BREAK);
        boolean last = wave + 1 >= WAVE_SIZES.length;
        for (ServerPlayer p : defenders(overworld)) {
            p.sendSystemMessage(Component.translatable(last ? "tenseicraft.aureon.waves_done" : "tenseicraft.aureon.wave_done")
                    .withStyle(last ? ChatFormatting.DARK_AQUA : ChatFormatting.YELLOW, ChatFormatting.ITALIC));
        }
    }

    // --- Diego ---

    private static void spawnDiego(ServerLevel overworld) {
        BlockPos pos = EclipseInvasionManager.findSpawnSurface(overworld, center, 4.0D, 14.0D);
        if (pos == null) pos = center;
        DiegoEntity diego = ModEntities.DIEGO.get().create(overworld);
        if (diego == null || !spawnTracked(overworld, diego, pos)) {
            TenseiCraftMod.LOGGER.warn("[AureonInvasion] No se pudo crear a Diego en {}; la batalla se suspende", pos);
            suspend(overworld);
            return;
        }
        diego.configure(false);
        diegoId = diego.getUUID();
        lightTicks = 0;
        setPhase(Phase.DIEGO);
        SpawnVfx3dPayload.sendPillar(overworld, diego.getX(), diego.getY(), diego.getZ(), AureonForces.HOLY, 2.8F, 50);
        SpawnVfx3dPayload.sendShockwave(overworld, diego.getX(), diego.getY() + 0.1D, diego.getZ(), AureonForces.HOLY, 10.0F, 28);
        for (ServerPlayer p : defenders(overworld)) {
            title(p, Component.translatable("entity.tenseicraft.diego").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                    Component.translatable("tenseicraft.aureon.diego.subtitle").withStyle(ChatFormatting.YELLOW), 70);
            p.sendSystemMessage(Component.translatable("tenseicraft.aureon.diego.arrive").withStyle(ChatFormatting.GOLD));
            p.playNotifySound(SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 0.8F, 1.3F);
        }
    }

    @Nullable
    private static DiegoEntity diego(ServerLevel overworld) {
        return diegoId != null && overworld.getEntity(diegoId) instanceof DiegoEntity d && d.isAlive() ? d : null;
    }

    private static void tickDiego(ServerLevel overworld, List<ServerPlayer> defenders) {
        // Quien peleó en las oleadas y vuelve tras caer, sigue contando
        for (ServerPlayer p : defenders) {
            if (PARTICIPANTS.contains(p.getUUID())) Chapter3Story.onWavesCleared(p);
        }
        DiegoEntity diego = diego(overworld);
        if (diego == null) {
            // Su chunk está descargado, o alguien lo borró con un comando
            if (phaseTicks % 20 == 0 && !defenders.isEmpty()) spawnDiego(overworld);
            return;
        }
        if (diego.distanceToSqr(Vec3.atCenterOf(center)) > 64.0D * 64.0D) {
            diego.teleportTo(center.getX() + 0.5D, center.getY(), center.getZ() + 0.5D);
        }
        if (diego.isIlluminated()) lightTicks++;

        boolean anyFighter = false;
        boolean anyStanding = false;
        for (ServerPlayer p : defenders) {
            if (p.isCreative()) continue;
            anyFighter = true;
            if (!DOWNED.contains(p.getUUID())) anyStanding = true;
        }
        if (anyFighter && !anyStanding) {
            beginScene(overworld);
        } else if (diego.getHealth() <= diego.getMaxHealth() * (DiegoEntity.INVASION_FLOOR + 0.005F)
                || lightTicks >= DIEGO_AFTER_LIGHT || phaseTicks >= DIEGO_MAX) {
            beginVerdict(overworld, diego);
        }
    }

    /** Ataque inevitable: la historia exige esta derrota, también para un grupo muy fuerte. */
    private static void beginVerdict(ServerLevel overworld, DiegoEntity diego) {
        setPhase(Phase.VERDICT);
        if (!diego.isIlluminated()) diego.illuminate();
        diego.stun(VERDICT * 10 + 20);
        TelegraphedAttack.circle(overworld, diego.position(), AureonForces.HOLY, 24.0D, VERDICT * 10);
        SpawnVfx3dPayload.sendMagicCircle(overworld, diego.getX(), diego.getY() + 0.06D, diego.getZ(), 0.0F, 90.0F,
                AureonForces.HOLY, 24.0F, VERDICT * 10);
        for (ServerPlayer p : defenders(overworld)) {
            p.sendSystemMessage(Component.translatable("tenseicraft.aureon.diego.verdict").withStyle(ChatFormatting.GOLD));
            p.playNotifySound(SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 2.0F, 0.5F);
        }
    }

    private static void strikeVerdict(ServerLevel overworld) {
        DiegoEntity diego = diego(overworld);
        Vec3 at = diego != null ? diego.position() : Vec3.atBottomCenterOf(center);
        SpawnVfx3dPayload.sendDomainDome(overworld, at.x, at.y, at.z, 0xFFF2C0, 24.0F, 24);
        SpawnVfx3dPayload.sendShockwave(overworld, at.x, at.y + 0.2D, at.z, AureonForces.HOLY, (float) VERDICT_RADIUS, 30);
        for (ServerPlayer p : defenders(overworld)) {
            CombatFeedbackPayload.sendScreenFlash(p, 0xFFF6D8, 0.9F, 30);
            CombatFeedbackPayload.sendCameraShake(p, 1.0F, 24);
            p.playNotifySound(SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.HOSTILE, 1.4F, 0.6F);
            if (!p.isCreative()) bringDown(p);
        }
        beginScene(overworld);
    }

    private static void bringDown(ServerPlayer player) {
        player.setHealth(1.0F);
        if (!DOWNED.add(player.getUUID())) return;
        player.removeVehicle();
        holdDown(player);
        player.displayClientMessage(Component.translatable("tenseicraft.aureon.downed").withStyle(ChatFormatting.RED), true);
        player.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1.2F, 0.8F);
    }

    private static void holdDown(ServerPlayer player) {
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 6, false, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 30, 4, false, false, false));
    }

    // --- Escena final ---

    private static void beginScene(ServerLevel overworld) {
        setPhase(Phase.SCENE);
        removeBar();
        DiegoEntity diego = diego(overworld);
        if (diego != null) {
            diego.setTarget(null);
            diego.setNoAi(true);
        }
        WATCHING.clear();
        for (ServerPlayer p : defenders(overworld)) {
            // Primero avanza la misión; la cinemática después: cerrarla o desconectarse no bloquea a nadie
            if (Chapter3Story.onDefeatedByDiego(p)) {
                WATCHING.add(p.getUUID());
                Chapter3Story.playDiegoScene(p, AureonInvasionManager::release);
            }
        }
        for (UUID id : new ArrayList<>(DOWNED)) {
            ServerPlayer p = overworld.getServer().getPlayerList().getPlayer(id);
            if (p != null && !WATCHING.contains(id)) release(p);
        }
    }

    private static void tickScene(ServerLevel overworld) {
        WATCHING.removeIf(id -> overworld.getServer().getPlayerList().getPlayer(id) == null);
        if (phaseTicks < 6 || (!WATCHING.isEmpty() && phaseTicks < SCENE_MAX)) return;
        DiegoEntity diego = diego(overworld);
        if (diego != null) {
            SpawnVfx3dPayload.sendPillar(overworld, diego.getX(), diego.getY(), diego.getZ(), AureonForces.HOLY, 3.0F, 50);
            overworld.playSound(null, diego.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 2.0F, 0.7F);
        }
        for (ServerPlayer p : defenders(overworld)) {
            title(p, Component.translatable("tenseicraft.aureon.end.title").withStyle(ChatFormatting.GRAY, ChatFormatting.BOLD),
                    Component.translatable("tenseicraft.aureon.end.subtitle").withStyle(ChatFormatting.DARK_GRAY), 70);
        }
        reset(overworld);
    }

    /** El jugador vuelve a ponerse en pie. */
    private static void release(ServerPlayer player) {
        WATCHING.remove(player.getUUID());
        if (!DOWNED.remove(player.getUUID())) return;
        player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        player.removeEffect(MobEffects.WEAKNESS);
        player.setHealth(Math.max(player.getHealth(), player.getMaxHealth() * 0.5F));
    }

    // --- Suspensión y limpieza ---

    private static void suspend(ServerLevel overworld) {
        for (UUID id : PARTICIPANTS) {
            ServerPlayer p = overworld.getServer().getPlayerList().getPlayer(id);
            if (p != null) {
                p.sendSystemMessage(Component.translatable("tenseicraft.aureon.suspended").withStyle(ChatFormatting.RED));
            }
        }
        reset(overworld);
    }

    private static void reset(ServerLevel overworld) {
        for (UUID id : new ArrayList<>(DOWNED)) {
            ServerPlayer p = overworld.getServer().getPlayerList().getPlayer(id);
            if (p != null) release(p);
        }
        for (UUID id : new ArrayList<>(INVADERS)) {
            Entity e = overworld.getEntity(id);
            if (e != null) e.discard();
        }
        clearState();
    }

    private static void clearState() {
        phase = Phase.IDLE;
        phaseTicks = 0;
        undefended = 0;
        wave = 0;
        waveTotal = 0;
        lightTicks = 0;
        skipWaves = false;
        center = null;
        diegoId = null;
        INVADERS.clear();
        PARTICIPANTS.clear();
        DOWNED.clear();
        WATCHING.clear();
        removeBar();
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        clearState();
    }

    // --- Ayudas ---

    private static List<ServerPlayer> defenders(ServerLevel overworld) {
        List<ServerPlayer> list = new ArrayList<>();
        if (center == null) return list;
        for (ServerPlayer p : overworld.players()) {
            if (p.isAlive() && !p.isSpectator()
                    && p.distanceToSqr(Vec3.atCenterOf(center)) <= DEFENDER_RADIUS * DEFENDER_RADIUS) list.add(p);
        }
        return list;
    }

    private static void title(ServerPlayer p, Component title, Component subtitle, int stay) {
        p.connection.send(new ClientboundSetTitlesAnimationPacket(10, stay, 20));
        p.connection.send(new ClientboundSetTitleTextPacket(title));
        p.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
    }

    /** Humo y llamas solo visuales: ningún bloque de la ciudad cambia. */
    private static void ambience(ServerLevel overworld, List<ServerPlayer> defenders) {
        for (ServerPlayer p : defenders) {
            BlockPos at = EclipseInvasionManager.findSpawnSurface(overworld, p.blockPosition(), 6.0D, 22.0D);
            if (at == null) continue;
            overworld.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, at.getX() + 0.5D, at.getY() + 0.3D, at.getZ() + 0.5D,
                    3, 0.3D, 0.1D, 0.3D, 0.01D);
            overworld.sendParticles(ParticleTypes.FLAME, at.getX() + 0.5D, at.getY() + 0.1D, at.getZ() + 0.5D,
                    8, 0.4D, 0.1D, 0.4D, 0.01D);
        }
    }

    private static void refreshBar(List<ServerPlayer> viewers) {
        if (phase != Phase.WAVE && phase != Phase.OMEN && phase != Phase.BREAK) {
            removeBar();
            return;
        }
        Component name = phase == Phase.WAVE
                ? Component.translatable("tenseicraft.aureon.bar.wave", wave + 1, WAVE_SIZES.length, INVADERS.size())
                : Component.translatable("tenseicraft.aureon.bar.waiting");
        if (bar == null) bar = new ServerBossEvent(name, BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.NOTCHED_10);
        bar.setName(name);
        bar.setProgress(phase == Phase.WAVE ? Math.min(1.0F, INVADERS.size() / (float) Math.max(1, waveTotal)) : 1.0F);
        for (ServerPlayer old : new ArrayList<>(bar.getPlayers())) {
            if (!viewers.contains(old)) bar.removePlayer(old);
        }
        for (ServerPlayer p : viewers) bar.addPlayer(p);
    }

    private static void removeBar() {
        if (bar == null) return;
        bar.removeAllPlayers();
        bar = null;
    }

    // --- Reglas: nadie muere contra Diego ---

    private static boolean isSafePhase() {
        return phase == Phase.DIEGO || phase == Phase.VERDICT || phase == Phase.SCENE;
    }

    private static boolean isProtectedFromDeath(ServerPlayer player, DamageSource source) {
        return isSafePhase() && center != null && player.level().dimension() == net.minecraft.world.level.Level.OVERWORLD
                && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                && player.distanceToSqr(Vec3.atCenterOf(center)) <= DEFENDER_RADIUS * DEFENDER_RADIUS;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !isProtectedFromDeath(player, event.getSource())) return;
        if (phase == Phase.SCENE || DOWNED.contains(player.getUUID())) {
            event.setNewDamage(0.0F);
        } else if (event.getNewDamage() >= player.getHealth()) {
            event.setNewDamage(0.0F);
            bringDown(player);
        }
    }

    /** Red de seguridad por si otra fuente remata al jugador. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !isProtectedFromDeath(player, event.getSource())) return;
        event.setCanceled(true);
        bringDown(player);
    }

    // --- Filtros: invasores huérfanos, personajes protegidos y jugadores caídos ---

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        Entity e = event.getEntity();
        if (e.getPersistentData().getBoolean(TAG) && !INVADERS.contains(e.getUUID())) event.setCanceled(true);
    }

    private static boolean isInvader(@Nullable Entity e) {
        return e != null && e.getPersistentData().getBoolean(TAG);
    }

    /** Personajes únicos y gente de la ciudad que no pelea. Aventureros, magos, segadores y gólems sí defienden. */
    private static boolean isProtectedNpc(@Nullable Entity e) {
        return e instanceof TomperNpcEntity || e instanceof ShadowFrogNpcEntity || e instanceof WindMasterNpcEntity
                || e instanceof KingNovaEntity || e instanceof WorldTravelerNpcEntity || e instanceof AliceNpcEntity
                || e instanceof ElderWizardNpcEntity || e instanceof MeguNpcEntity || e instanceof GuildMasterNpcEntity
                || e instanceof RedfoxEntity || e instanceof ErikaEntity
                || e instanceof AbstractVillager || e instanceof TownswomanNpcEntity;
    }

    private static boolean isDowned(@Nullable Entity e) {
        return e instanceof ServerPlayer && DOWNED.contains(e.getUUID());
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (phase == Phase.IDLE || event.getEntity().level().isClientSide()) return;
        Entity attacker = event.getSource().getEntity();
        if ((isInvader(attacker) && (isProtectedNpc(event.getEntity()) || isDowned(event.getEntity()))) || isDowned(attacker)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        if (phase == Phase.IDLE || event.getEntity().level().isClientSide() || !isInvader(event.getEntity())) return;
        LivingEntity next = event.getNewAboutToBeSetTarget();
        if (isProtectedNpc(next) || isDowned(next)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) release(player);
    }

    // --- Comandos de prueba ---

    /** Empieza la batalla donde está el jugador, sin pedir misión ni ciudad. */
    public static boolean testStart(ServerPlayer player, boolean onlyCommander) {
        if (phase != Phase.IDLE || player.level() != player.getServer().overworld()
                || player.level().getDifficulty() == Difficulty.PEACEFUL) return false;
        begin(player.serverLevel(), player.blockPosition(), onlyCommander);
        return true;
    }

    public static void testReset(ServerPlayer player) {
        if (phase != Phase.IDLE) reset(player.getServer().overworld());
    }
}
