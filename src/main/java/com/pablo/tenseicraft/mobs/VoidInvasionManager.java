package com.pablo.tenseicraft.mobs;

import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.entities.ColossalVoidbornEntity;
import com.pablo.tenseicraft.entities.HornedVoidbornEntity;
import com.pablo.tenseicraft.entities.HornlessVoidbornEntity;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.entities.VoidbornEntity;
import com.pablo.tenseicraft.entities.VoidbornExecutorEntity;
import com.pablo.tenseicraft.entities.VoidbornLeechEntity;
import com.pablo.tenseicraft.entities.VoidbornStalkerEntity;
import com.pablo.tenseicraft.events.ReputationEvents;
import com.pablo.tenseicraft.items.RiftShardItem;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.network.SyncVoidInvasionsPayload;
import com.pablo.tenseicraft.world.city.CapitalCityManager;
import com.pablo.tenseicraft.world.kingdom.KingdomVillageManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.tags.StructureTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Gestor de Invasiones del Vacío (Niveles 1 al 10).
 * <p>
 * Ciclo de vida (v1.0.3):
 * <ol>
 *   <li>{@link State#PENDING_ARRIVAL}: la grieta se anuncia (telepatía de Alice) pero NO se genera ningún mob.
 *       Así nada despawnea ni queda atascado en chunks sin cargar mientras el jugador viaja.</li>
 *   <li>{@link State#ACTIVE}: en cuanto un jugador entra a {@value #ARRIVAL_RADIUS} bloques del centro,
 *       los Voidborns salen en oleadas controladas (con un tope de mobs vivos simultáneos).</li>
 *   <li>Si nadie defiende la aldea, la oleada se pausa; tras un tiempo sin defensores la grieta se cierra.</li>
 * </ol>
 * El contador de invasores restantes se basa en bajas reales: los mobs perdidos (descarga, vacío, etc.)
 * vuelven a la cola y se re-generan, así la invasión nunca queda bloqueada.
 */
public class VoidInvasionManager {

    public static final String TAG_INVASION_ID = "TenseiVoidInvasionId";

    /** Radio de llegada que activa la invasión. */
    public static final double ARRIVAL_RADIUS = 64.0D;
    /** Si no hay jugadores dentro de este radio, la invasión activa se pausa (no genera más oleadas). */
    private static final double DEFENDER_RADIUS = 112.0D;
    private static final double BOSSBAR_ADD_RADIUS = 112.0D;
    private static final double BOSSBAR_REMOVE_RADIUS = 140.0D;
    /** Radio aproximado de la zona (para el mapa del cliente). */
    public static final float ZONE_RADIUS = 36.0F;

    private static final long PENDING_TIMEOUT_MS = 15L * 60L * 1000L;  // 15 min sin que nadie llegue
    private static final long UNATTENDED_TIMEOUT_MS = 5L * 60L * 1000L; // 5 min activa sin defensores
    /** Segundos seguidos que un invasor rastreado puede faltar (con un jugador cerca) antes de darlo por perdido. */
    private static final int MISSING_GRACE_SECONDS = 4;
    /** Con esta cantidad de invasores restantes (y sin oleadas pendientes) se marcan con Brillo. */
    private static final int LAST_INVADERS_GLOW = 3;

    public enum State {
        PENDING_ARRIVAL,
        ACTIVE
    }

    /** Tipo de invasor de la composición (permite re-generar exactamente el mismo mob perdido). */
    public enum InvaderKind {
        LEECH(18.0D), VOIDBORN(22.0D), VOIDBORN_RANK_A(22.0D), HORNLESS(24.0D), HORNED(24.0D),
        STALKER(26.0D), EXECUTOR(26.0D), COLOSSAL(30.0D);

        public final double spawnRadius;

        InvaderKind(double spawnRadius) {
            this.spawnRadius = spawnRadius;
        }
    }

    public static class InvasionInstance {
        public final UUID invasionId;
        public final int level; // 1..10
        public final BlockPos centerPos;
        public final String villageLabel;
        public final ServerBossEvent bossEvent;
        public final int totalInvaders;
        public final int totalWaves;
        public final long createdMs;

        public State state = State.PENDING_ARRIVAL;
        /** Invasores aún no generados, en orden de oleada. */
        final Deque<InvaderKind> pendingSpawns = new ArrayDeque<>();
        /** Tamaño de cada oleada (cuántos de {@link #pendingSpawns} salen por oleada). */
        final int[] waveSizes;
        int nextWave = 0;
        /** Invasores vivos actualmente rastreados → su tipo (para re-generarlos si se pierden). */
        final Map<UUID, InvaderKind> invaders = new HashMap<>();
        final Map<UUID, Integer> missingSeconds = new HashMap<>();
        public final Set<UUID> participantUuids = new HashSet<>();
        public int killed = 0;
        long lastDefenderSeenMs;
        /** Brecha de Ciudad Vega: {@link VegaBreachManager} decide cuándo se pierde y los invasores salen a nivel de calle. */
        boolean vegaBreach = false;

        InvasionInstance(UUID invasionId, int level, BlockPos centerPos, String villageLabel,
                         ServerBossEvent bossEvent, List<InvaderKind> roster, int[] waveSizes) {
            this.invasionId = invasionId;
            this.level = level;
            this.centerPos = centerPos;
            this.villageLabel = villageLabel;
            this.bossEvent = bossEvent;
            this.pendingSpawns.addAll(roster);
            this.totalInvaders = roster.size();
            this.waveSizes = waveSizes;
            this.totalWaves = waveSizes.length;
            this.createdMs = System.currentTimeMillis();
            this.lastDefenderSeenMs = this.createdMs;
        }

        public int getRemaining() {
            return Math.max(0, totalInvaders - killed);
        }

        public int getCurrentWave() {
            return Math.max(1, Math.min(nextWave, totalWaves));
        }

        double distSqTo(Entity e) {
            return e.distanceToSqr(centerPos.getX() + 0.5D, centerPos.getY(), centerPos.getZ() + 0.5D);
        }
    }

    private static final Map<UUID, InvasionInstance> INVASIONS = new ConcurrentHashMap<>();
    private static int lastSyncHash = 0;

    // =========================================================================
    // Consultas
    // =========================================================================

    public static boolean hasAnyActiveInvasion() {
        return !INVASIONS.isEmpty();
    }

    public static int getActiveInvasionCount() {
        return INVASIONS.size();
    }

    public static boolean isTrackedInvasion(String invasionId) {
        if (invasionId == null || invasionId.isEmpty()) return false;
        try {
            return INVASIONS.containsKey(UUID.fromString(invasionId));
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    /** True si el mob pertenece a una invasión en curso y está siendo rastreado por ella. */
    public static boolean isTrackedInvader(Entity entity) {
        String tag = entity.getPersistentData().getString(TAG_INVASION_ID);
        if (tag.isEmpty()) return false;
        try {
            InvasionInstance inv = INVASIONS.get(UUID.fromString(tag));
            return inv != null && inv.invaders.containsKey(entity.getUUID());
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    public static boolean isAnyVoidborn(@Nullable Entity entity) {
        return entity instanceof VoidbornLeechEntity
                || entity instanceof VoidbornEntity
                || entity instanceof HornlessVoidbornEntity
                || entity instanceof HornedVoidbornEntity
                || entity instanceof VoidbornStalkerEntity
                || entity instanceof VoidbornExecutorEntity
                || entity instanceof ColossalVoidbornEntity;
    }

    /**
     * Elige un nivel de invasión (1..10) acorde al rango del jugador, manteniendo variedad.
     */
    public static int pickInvasionLevelForPlayer(ServerPlayer player) {
        PlayerRpgData rpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
        AdventurerRank rank = rpg != null ? rpg.getRank() : AdventurerRank.D;
        int rIdx = rank.getIndex();
        int minLvl;
        int maxLvl;
        if (rIdx <= AdventurerRank.D.getIndex()) {
            minLvl = 1;
            maxLvl = 3;
        } else if (rIdx == AdventurerRank.C.getIndex()) {
            minLvl = 2;
            maxLvl = 5;
        } else if (rIdx == AdventurerRank.B.getIndex()) {
            minLvl = 4;
            maxLvl = 7;
        } else if (rIdx == AdventurerRank.A.getIndex()) {
            minLvl = 6;
            maxLvl = 9;
        } else {
            minLvl = 7;
            maxLvl = 10;
        }
        return minLvl + player.serverLevel().random.nextInt(maxLvl - minLvl + 1);
    }

    /**
     * Busca la aldea más cercana al jugador para desencadenar una Invasión del Vacío.
     * Evita el interior de Ciudad Vega para proteger la plaza central.
     */
    @Nullable
    public static BlockPos findVillageTargetNear(ServerLevel overworld, BlockPos origin) {
        // 1. Primero comprobar aldeanos cargados cerca (excluyendo Ciudad Vega)
        if (!CapitalCityManager.isInsideVegaCity(overworld, origin)) {
            List<Villager> villagers = overworld.getEntitiesOfClass(
                    Villager.class, new AABB(origin).inflate(96.0D, 32.0D, 96.0D));
            for (Villager v : villagers) {
                if (!CapitalCityManager.isInsideVegaCity(overworld, v.blockPosition())) {
                    return v.blockPosition();
                }
            }
        }

        // 2. Buscar estructura de aldea vanilla en un radio de 18 chunks (~288 bloques)
        BlockPos found = overworld.findNearestMapStructure(StructureTags.VILLAGE, origin, 18, false);
        if (found != null && !CapitalCityManager.isInsideVegaCity(overworld, found)) {
            int surfY = overworld.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, found.getX(), found.getZ());
            return new BlockPos(found.getX(), Math.max(overworld.getSeaLevel(), surfY), found.getZ());
        }
        return null;
    }

    // =========================================================================
    // Creación (PENDING_ARRIVAL)
    // =========================================================================

    /**
     * Anuncia una Invasión del Vacío de nivel 1..10 en las coordenadas indicadas del Overworld.
     * Los Voidborns NO se generan aquí: aparecerán en oleadas cuando un jugador llegue a la aldea.
     */
    public static boolean triggerInvasionAt(ServerLevel overworld, BlockPos rawPos, int rawLevel,
                                            @Nullable ServerPlayer initiator) {
        if (overworld == null || overworld.dimension() != Level.OVERWORLD) return false;

        // No apilar dos grietas sobre la misma aldea
        for (InvasionInstance other : INVASIONS.values()) {
            if (other.centerPos.distSqr(rawPos) < 96.0D * 96.0D) {
                return false;
            }
        }

        int level = Mth.clamp(rawLevel, 1, 10);
        int surfaceY = overworld.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, rawPos.getX(), rawPos.getZ());
        BlockPos centerPos = new BlockPos(rawPos.getX(), Math.max(overworld.getSeaLevel(), surfaceY), rawPos.getZ());

        String villageName = KingdomVillageManager.getVillageName(overworld, centerPos);
        if (villageName == null || villageName.isBlank()) {
            villageName = Component.translatable("tenseicraft.void_invasion.default_village").getString();
        }

        InvasionInstance instance = createInstance(level, centerPos, villageName);

        // Aviso: telepatía de Alice a los Segadores y alerta a quien esté cerca
        for (ServerPlayer sp : overworld.players()) {
            double dist = Math.sqrt(instance.distSqTo(sp));
            PlayerRpgData rpg = sp.getData(ModAttachments.PLAYER_RPG_DATA);
            if (rpg != null && rpg.hasReceivedSpiritualSword()) {
                sp.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 1.25F);
                sp.sendSystemMessage(Component.translatable("tenseicraft.void_invasion.alice_telepathy.header")
                        .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD));
                sp.sendSystemMessage(Component.translatable(
                        "tenseicraft.void_invasion.alice_telepathy.body",
                        level, villageName, centerPos.getX(), centerPos.getZ(), (int) Math.round(dist))
                        .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC));
                sp.sendSystemMessage(Component.translatable("tenseicraft.void_invasion.map_hint")
                        .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            } else if (dist <= BOSSBAR_ADD_RADIUS * 2.0D) {
                sp.sendSystemMessage(Component.translatable(
                        "tenseicraft.void_invasion.nearby_alert", level, villageName, centerPos.getX(), centerPos.getZ())
                        .withStyle(ChatFormatting.RED));
            }
        }

        syncToClients(overworld, true);
        return true;
    }

    private static InvasionInstance createInstance(int level, BlockPos centerPos, String label) {
        List<InvaderKind> roster = buildRoster(level);
        int[] waves = splitIntoWaves(roster.size(), level);

        UUID invasionId = UUID.randomUUID();
        ServerBossEvent bossEvent = new ServerBossEvent(
                Component.translatable("tenseicraft.void_invasion.bar", level, roster.size(), roster.size()),
                BossEvent.BossBarColor.PURPLE,
                BossEvent.BossBarOverlay.NOTCHED_10
        );
        bossEvent.setProgress(1.0F);

        InvasionInstance instance = new InvasionInstance(invasionId, level, centerPos, label, bossEvent, roster, waves);
        INVASIONS.put(invasionId, instance);
        return instance;
    }

    // =========================================================================
    // Brecha de Ciudad Vega (ver VegaBreachManager)
    // =========================================================================

    static UUID startVegaBreach(ServerLevel overworld, BlockPos center, int level) {
        InvasionInstance instance = createInstance(level, center,
                Component.translatable("tenseicraft.vega_breach.city").getString());
        instance.vegaBreach = true;
        syncToClients(overworld, true);
        return instance.invasionId;
    }

    /** Estado de una invasión, o null si ya terminó. */
    @Nullable
    static State getState(@Nullable UUID invasionId) {
        InvasionInstance inv = invasionId == null ? null : INVASIONS.get(invasionId);
        return inv == null ? null : inv.state;
    }

    /** Termina una invasión sin recompensa ni avisos y retira a los invasores. */
    static void cancel(@Nullable UUID invasionId, ServerLevel overworld) {
        InvasionInstance inv = invasionId == null ? null : INVASIONS.remove(invasionId);
        if (inv == null) return;
        discardInvaders(inv, overworld);
        syncToClients(overworld, true);
    }

    /** Da por vencidos a todos los invasores: la victoria se procesa en el siguiente tick. Solo para pruebas. */
    static boolean clearForTest(@Nullable UUID invasionId) {
        InvasionInstance inv = invasionId == null ? null : INVASIONS.get(invasionId);
        if (inv == null || inv.state != State.ACTIVE) return false;
        for (UUID id : new ArrayList<>(inv.invaders.keySet())) {
            for (ServerPlayer sp : inv.bossEvent.getPlayers()) {
                Entity e = sp.serverLevel().getEntity(id);
                if (e != null) e.discard();
            }
        }
        inv.invaders.clear();
        inv.pendingSpawns.clear();
        inv.nextWave = inv.totalWaves;
        inv.killed = inv.totalInvaders;
        return true;
    }

    /** Composición completa de la invasión según el nivel (más débiles primero, colosos al final). */
    private static List<InvaderKind> buildRoster(int invLevel) {
        int leeches;
        int voidborns;
        int hornless = 0;
        int horned = 0;
        int stalkers = 0;
        int executors = 0;
        int colossals = 0;

        switch (invLevel) {
            case 1 -> { leeches = 4; voidborns = 2; }
            case 2 -> { leeches = 4; voidborns = 4; }
            case 3 -> { leeches = 4; voidborns = 4; hornless = 2; }
            case 4 -> { leeches = 4; voidborns = 4; hornless = 3; stalkers = 1; }
            case 5 -> { leeches = 4; voidborns = 4; hornless = 3; horned = 2; stalkers = 1; }
            case 6 -> { leeches = 4; voidborns = 4; hornless = 3; horned = 3; stalkers = 2; }
            case 7 -> { leeches = 4; voidborns = 3; hornless = 3; horned = 4; stalkers = 2; executors = 2; }
            case 8 -> { leeches = 4; voidborns = 3; hornless = 3; horned = 4; stalkers = 3; executors = 2; colossals = 1; }
            case 9 -> { leeches = 4; voidborns = 3; hornless = 3; horned = 4; stalkers = 3; executors = 3; colossals = 2; }
            default -> { leeches = 5; voidborns = 3; hornless = 3; horned = 4; stalkers = 3; executors = 4; colossals = 3; }
        }

        // Los Colosos solo invaden un mundo cuando alguien derrotó al Coloso del Abismo (fin del Cap. 2).
        // Hasta entonces su lugar lo ocupan Verdugos.
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (colossals > 0 && (server == null
                || !com.pablo.tenseicraft.story.MainStoryEvents.AbyssStoryData.get(server).isColossusDefeated())) {
            executors += colossals;
            colossals = 0;
        }

        InvaderKind voidbornKind = invLevel >= 5 ? InvaderKind.VOIDBORN_RANK_A : InvaderKind.VOIDBORN;
        List<InvaderKind> roster = new ArrayList<>();
        repeat(roster, InvaderKind.LEECH, leeches);
        repeat(roster, voidbornKind, voidborns);
        repeat(roster, InvaderKind.HORNLESS, hornless);
        repeat(roster, InvaderKind.HORNED, horned);
        repeat(roster, InvaderKind.STALKER, stalkers);
        repeat(roster, InvaderKind.EXECUTOR, executors);
        repeat(roster, InvaderKind.COLOSSAL, colossals);
        return roster;
    }

    private static void repeat(List<InvaderKind> list, InvaderKind kind, int count) {
        for (int i = 0; i < count; i++) list.add(kind);
    }

    /** 2 oleadas hasta nivel 4, 3 oleadas desde nivel 5 (la última concentra a la élite). */
    private static int[] splitIntoWaves(int total, int level) {
        int waves = level <= 4 ? 2 : 3;
        int[] sizes = new int[waves];
        int base = total / waves;
        int extra = total % waves;
        for (int i = 0; i < waves; i++) {
            sizes[i] = base + (i < extra ? 1 : 0);
        }
        return sizes;
    }

    /** Máximo de invasores vivos a la vez (rendimiento + combate legible). */
    private static int maxSimultaneous(int level) {
        return Math.min(14, 6 + level);
    }

    // =========================================================================
    // Activación y oleadas
    // =========================================================================

    private static void activate(InvasionInstance inv, ServerLevel overworld) {
        inv.state = State.ACTIVE;
        inv.lastDefenderSeenMs = System.currentTimeMillis();
        BlockPos c = inv.centerPos;

        overworld.sendParticles(ParticleTypes.REVERSE_PORTAL,
                c.getX() + 0.5, c.getY() + 2.5, c.getZ() + 0.5, 120, 10.0, 4.0, 10.0, 0.15);
        overworld.playSound(null, c.getX(), c.getY(), c.getZ(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.4F, 0.72F);
        overworld.playSound(null, c.getX(), c.getY(), c.getZ(), SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 32.0F, 0.75F);

        for (ServerPlayer sp : overworld.players()) {
            if (inv.distSqTo(sp) <= BOSSBAR_ADD_RADIUS * BOSSBAR_ADD_RADIUS) {
                inv.bossEvent.addPlayer(sp);
                sp.connection.send(new ClientboundSetTitlesAnimationPacket(10, 55, 15));
                sp.connection.send(new ClientboundSetTitleTextPacket(
                        Component.translatable("tenseicraft.void_invasion.title", inv.level)
                                .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD)));
                sp.connection.send(new ClientboundSetSubtitleTextPacket(
                        Component.translatable("tenseicraft.void_invasion.subtitle", inv.villageLabel)
                                .withStyle(ChatFormatting.LIGHT_PURPLE)));
            }
        }

        spawnNextWave(inv, overworld);
    }

    /**
     * Libera la siguiente oleada (o reposición de perdidos) respetando el tope de vivos simultáneos.
     */
    private static void spawnNextWave(InvasionInstance inv, ServerLevel overworld) {
        int room = maxSimultaneous(inv.level) - inv.invaders.size();
        if (room <= 0 || inv.pendingSpawns.isEmpty()) return;

        int waveBudget;
        if (inv.nextWave < inv.totalWaves) {
            waveBudget = inv.waveSizes[inv.nextWave];
            inv.nextWave++;
            broadcastWave(inv, overworld);
        } else {
            // Todas las oleadas ya salieron: solo reposición de invasores perdidos
            waveBudget = inv.pendingSpawns.size();
        }

        LivingEntity target = findInitialTarget(overworld, inv.centerPos);
        int toSpawn = Math.min(room, waveBudget);
        for (int i = 0; i < toSpawn && !inv.pendingSpawns.isEmpty(); i++) {
            InvaderKind kind = inv.pendingSpawns.pollFirst();
            Mob mob = spawnInvader(overworld, inv, kind, target);
            if (mob == null) {
                // No hubo superficie válida ahora: reintentar en el próximo tick
                inv.pendingSpawns.addFirst(kind);
                break;
            }
        }
        updateBossBar(inv);
    }

    private static void broadcastWave(InvasionInstance inv, ServerLevel overworld) {
        if (inv.totalWaves <= 1) return;
        Component msg = Component.translatable("tenseicraft.void_invasion.wave", inv.nextWave, inv.totalWaves)
                .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD);
        for (ServerPlayer sp : inv.bossEvent.getPlayers()) {
            sp.displayClientMessage(msg, true);
        }
        BlockPos c = inv.centerPos;
        overworld.playSound(null, c.getX(), c.getY(), c.getZ(), SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 24.0F, 0.9F);
    }

    @Nullable
    private static Mob spawnInvader(ServerLevel level, InvasionInstance inv, InvaderKind kind, @Nullable LivingEntity target) {
        BlockPos spawnPos = findSpawnSurface(level, inv, kind.spawnRadius);
        if (spawnPos == null) return null;

        Mob mob = createMob(level, kind);
        if (mob == null) return null;

        mob.moveTo(spawnPos.getX() + 0.5D, spawnPos.getY(), spawnPos.getZ() + 0.5D, level.random.nextFloat() * 360.0F, 0.0F);
        mob.setPersistenceRequired();
        mob.getPersistentData().putString(TAG_INVASION_ID, inv.invasionId.toString());
        mob.finalizeSpawn(level, level.getCurrentDifficultyAt(spawnPos), MobSpawnType.EVENT, null);
        if (mob instanceof VoidbornStalkerEntity stalker) {
            // EVENT les daba 38% de "solo susto" (se esfuman sin morir) y acecho inmóvil
            stalker.makeInvasionHunter();
        }
        if (target != null) {
            mob.setTarget(target);
        }
        // Registrar ANTES de añadirlo al mundo: el filtro de EntityJoinLevel descarta invasores no rastreados.
        inv.invaders.put(mob.getUUID(), kind);
        if (!level.addFreshEntity(mob)) {
            inv.invaders.remove(mob.getUUID());
            return null;
        }
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, mob.getX(), mob.getY() + 1.0, mob.getZ(), 18, 0.4, 0.8, 0.4, 0.08);
        return mob;
    }

    @Nullable
    private static Mob createMob(ServerLevel level, InvaderKind kind) {
        return switch (kind) {
            case LEECH -> ModEntities.VOIDBORN_LEECH.get().create(level);
            case VOIDBORN -> ModEntities.VOIDBORN.get().create(level);
            case VOIDBORN_RANK_A -> {
                VoidbornEntity vb = ModEntities.VOIDBORN.get().create(level);
                if (vb != null) vb.setRankA(true);
                yield vb;
            }
            case HORNLESS -> ModEntities.HORNLESS_VOIDBORN.get().create(level);
            case HORNED -> ModEntities.HORNED_VOIDBORN.get().create(level);
            case STALKER -> ModEntities.VOIDBORN_STALKER.get().create(level);
            case EXECUTOR -> ModEntities.VOIDBORN_EXECUTOR.get().create(level);
            case COLOSSAL -> ModEntities.COLOSSAL_VOIDBORN.get().create(level);
        };
    }

    /**
     * Busca una superficie sólida y seca (sin hojas) cargada alrededor del centro.
     * Devuelve null si tras varios intentos no encuentra ninguna (se reintenta más tarde).
     */
    @Nullable
    private static BlockPos findSpawnSurface(ServerLevel level, InvasionInstance inv, double maxRadius) {
        BlockPos center = inv.centerPos;
        int attempts = inv.vegaBreach ? 40 : 10;
        for (int attempt = 0; attempt < attempts; attempt++) {
            double angle = level.random.nextDouble() * Math.PI * 2.0D;
            double dist = 8.0D + level.random.nextDouble() * Math.max(6.0D, maxRadius - 8.0D);
            int sx = center.getX() + (int) Math.round(Math.cos(angle) * dist);
            int sz = center.getZ() + (int) Math.round(Math.sin(angle) * dist);
            if (!level.hasChunk(sx >> 4, sz >> 4)) continue;

            int sy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sx, sz);
            // En la ciudad, solo a nivel de calle: nunca sobre los tejados
            if (inv.vegaBreach && Math.abs(sy - center.getY()) > 3) continue;
            BlockPos feet = new BlockPos(sx, sy, sz);
            BlockPos ground = feet.below();
            BlockState groundState = level.getBlockState(ground);
            if (!groundState.getFluidState().isEmpty()) continue;
            if (!groundState.isFaceSturdy(level, ground, Direction.UP)) continue;
            if (!level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()) continue;
            if (!level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()) continue;
            return feet;
        }
        // Último recurso: el centro de la aldea si es suelo firme y está cargado
        if (!inv.vegaBreach && level.hasChunk(center.getX() >> 4, center.getZ() >> 4)) {
            int sy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, center.getX(), center.getZ());
            BlockPos feet = new BlockPos(center.getX(), sy, center.getZ());
            if (level.getBlockState(feet.below()).getFluidState().isEmpty()) {
                return feet;
            }
        }
        return null;
    }

    @Nullable
    private static LivingEntity findInitialTarget(ServerLevel level, BlockPos center) {
        List<Villager> villagers = level.getEntitiesOfClass(Villager.class, new AABB(center).inflate(48.0D, 16.0D, 48.0D));
        if (!villagers.isEmpty()) {
            return villagers.get(level.random.nextInt(villagers.size()));
        }
        ServerPlayer nearest = null;
        double best = ARRIVAL_RADIUS * ARRIVAL_RADIUS * 4.0D;
        for (ServerPlayer sp : level.players()) {
            if (!sp.isAlive() || sp.isCreative() || sp.isSpectator()) continue;
            double d = sp.distanceToSqr(center.getX() + 0.5D, center.getY(), center.getZ() + 0.5D);
            if (d < best) {
                best = d;
                nearest = sp;
            }
        }
        return nearest;
    }

    // =========================================================================
    // Bajas y victoria
    // =========================================================================

    /**
     * Registra la muerte de un invasor del Vacío y actualiza la barra / condición de victoria.
     */
    public static void onInvaderDeath(LivingEntity dead, @Nullable ServerPlayer killer) {
        if (dead == null || dead.level().isClientSide() || !(dead.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (INVASIONS.isEmpty()) return;

        UUID deadId = dead.getUUID();
        for (Iterator<Map.Entry<UUID, InvasionInstance>> it = INVASIONS.entrySet().iterator(); it.hasNext(); ) {
            InvasionInstance inv = it.next().getValue();
            if (inv.invaders.remove(deadId) != null) {
                inv.missingSeconds.remove(deadId);
                inv.killed++;
                if (killer != null) {
                    inv.participantUuids.add(killer.getUUID());
                }
                updateBossBar(inv);

                if (isCleared(inv)) {
                    completeInvasionVictory(inv, serverLevel);
                    it.remove();
                }
                syncToClients(serverLevel, false);
                break;
            }
        }
    }

    private static boolean isCleared(InvasionInstance inv) {
        return inv.state == State.ACTIVE && inv.invaders.isEmpty() && inv.pendingSpawns.isEmpty();
    }

    private static void updateBossBar(InvasionInstance inv) {
        int remaining = inv.getRemaining();
        Component name = inv.totalWaves > 1
                ? Component.translatable("tenseicraft.void_invasion.bar_wave",
                        inv.level, inv.getCurrentWave(), inv.totalWaves, remaining, inv.totalInvaders)
                : Component.translatable("tenseicraft.void_invasion.bar", inv.level, remaining, inv.totalInvaders);
        inv.bossEvent.setName(name);
        float progress = inv.totalInvaders > 0 ? (float) remaining / (float) inv.totalInvaders : 0.0F;
        inv.bossEvent.setProgress(Mth.clamp(progress, 0.0F, 1.0F));
    }

    private static void completeInvasionVictory(InvasionInstance inv, ServerLevel overworld) {
        inv.bossEvent.removeAllPlayers();

        // Recopilar todos los jugadores que participaron o defendieron la aldea
        Set<ServerPlayer> winners = new HashSet<>();
        for (UUID uid : inv.participantUuids) {
            ServerPlayer sp = overworld.getServer().getPlayerList().getPlayer(uid);
            if (sp != null) winners.add(sp);
        }
        for (ServerPlayer sp : overworld.players()) {
            if (inv.distSqTo(sp) <= 85.0D * 85.0D) {
                winners.add(sp);
            }
        }

        overworld.playSound(null, inv.centerPos.getX(), inv.centerPos.getY(), inv.centerPos.getZ(),
                SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.2F, 1.0F);
        overworld.sendParticles(ParticleTypes.TOTEM_OF_UNDYING,
                inv.centerPos.getX() + 0.5, inv.centerPos.getY() + 2.0, inv.centerPos.getZ() + 0.5,
                90, 4.0, 2.0, 4.0, 0.25);

        for (ServerPlayer sp : winners) {
            sp.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.05F);
            sp.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.9F, 0.9F);
            sp.connection.send(new ClientboundSetTitlesAnimationPacket(10, 55, 15));
            sp.connection.send(new ClientboundSetTitleTextPacket(
                    Component.translatable("tenseicraft.void_invasion.victory.title")
                            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)));
            sp.connection.send(new ClientboundSetSubtitleTextPacket(
                    Component.translatable("tenseicraft.void_invasion.victory.subtitle", inv.level, inv.villageLabel)
                            .withStyle(ChatFormatting.AQUA)));

            ReputationEvents.modifyReputation(
                    sp, 10 + inv.level, "tenseicraft.reputation.reason.void_invasion_cleared");
            progressOutcastGrimoireQuest(sp);
            RiftShardItem.awardForInvasion(sp, sp.getData(ModAttachments.PLAYER_RPG_DATA), inv.level);

            // Lluvia de XP vanilla proporcional al nivel
            int orbCount = 10 + inv.level * 2;
            for (int i = 0; i < orbCount; i++) {
                double ox = (overworld.random.nextDouble() - 0.5D) * 4.0D;
                double oz = (overworld.random.nextDouble() - 0.5D) * 4.0D;
                int xpVal = 20 + inv.level * 12;
                ExperienceOrb orb = new ExperienceOrb(overworld, sp.getX() + ox, sp.getY() + 2.0D, sp.getZ() + oz, xpVal);
                overworld.addFreshEntity(orb);
            }

            PlayerRpgData rpg = sp.getData(ModAttachments.PLAYER_RPG_DATA);
            if (rpg != null && rpg.hasReceivedSpiritualSword()) {
                rpg.recordVoidInvasionVictory(inv.level);
                ModNetworking.syncToPlayer(sp);
                sp.sendSystemMessage(Component.translatable(
                        "tenseicraft.void_invasion.victory.reaper_log",
                        inv.level, rpg.getPendingInvasionReports())
                        .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
            } else if (rpg != null && rpg.hasDivineBlessingUnlocked()) {
                int helperXp = 180 * inv.level;
                rpg.addRpgXp(sp, helperXp);
                sp.sendSystemMessage(Component.translatable("tenseicraft.void_invasion.victory.helper_xp", helperXp)
                        .withStyle(ChatFormatting.GREEN));
            }
        }
        if (inv.vegaBreach) {
            VegaBreachManager.onVictory(winners);
        }
    }

    private static void discardInvaders(InvasionInstance inv, ServerLevel overworld) {
        for (UUID mobId : inv.invaders.keySet()) {
            Entity e = overworld.getEntity(mobId);
            if (e != null && e.isAlive()) {
                e.discard();
            }
        }
        inv.invaders.clear();
        inv.bossEvent.removeAllPlayers();
    }

    /** Cierra la grieta sin recompensa (nadie llegó o nadie la defendió) y retira a los invasores. */
    private static void expireInvasion(InvasionInstance inv, ServerLevel overworld) {
        discardInvaders(inv, overworld);

        Component msg = Component.translatable("tenseicraft.void_invasion.expired", inv.level, inv.villageLabel)
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC);
        for (ServerPlayer sp : overworld.players()) {
            PlayerRpgData rpg = sp.getData(ModAttachments.PLAYER_RPG_DATA);
            if ((rpg != null && rpg.hasReceivedSpiritualSword()) || inv.distSqTo(sp) <= DEFENDER_RADIUS * DEFENDER_RADIUS * 4.0D) {
                sp.sendSystemMessage(msg);
            }
        }
    }

    // =========================================================================
    // Tick (cada 20 ticks desde VoidInvasionEvents)
    // =========================================================================

    public static void tickInvasions(ServerLevel overworld) {
        if (INVASIONS.isEmpty()) {
            if (lastSyncHash != 0) {
                syncToClients(overworld, true);
            }
            return;
        }

        long now = System.currentTimeMillis();
        for (Iterator<Map.Entry<UUID, InvasionInstance>> it = INVASIONS.entrySet().iterator(); it.hasNext(); ) {
            InvasionInstance inv = it.next().getValue();

            boolean defenderNear = false;
            boolean arrived = false;
            for (ServerPlayer sp : overworld.players()) {
                if (!sp.isAlive() || sp.isSpectator()) continue;
                double d = inv.distSqTo(sp);
                if (d <= DEFENDER_RADIUS * DEFENDER_RADIUS) defenderNear = true;
                if (d <= ARRIVAL_RADIUS * ARRIVAL_RADIUS) arrived = true;
            }
            if (defenderNear) {
                inv.lastDefenderSeenMs = now;
            }

            if (inv.state == State.PENDING_ARRIVAL) {
                if (arrived) {
                    activate(inv, overworld);
                } else if (!inv.vegaBreach && now - inv.createdMs > PENDING_TIMEOUT_MS) {
                    expireInvasion(inv, overworld);
                    it.remove();
                }
                continue;
            }

            // ---- ACTIVE ----
            if (!inv.vegaBreach && !defenderNear && now - inv.lastDefenderSeenMs > UNATTENDED_TIMEOUT_MS) {
                expireInvasion(inv, overworld);
                it.remove();
                continue;
            }

            refreshBossBarViewers(inv, overworld);

            if (defenderNear) {
                // Con un jugador cerca los chunks están cargados: un invasor ausente es un invasor perdido.
                reconcileMissingInvaders(inv, overworld);

                // Siguiente oleada cuando la actual está casi despejada (o reposición si se perdieron mobs)
                int threshold = Math.max(1, maxSimultaneous(inv.level) / 4);
                if (!inv.pendingSpawns.isEmpty() && inv.invaders.size() <= threshold) {
                    spawnNextWave(inv, overworld);
                }

                // Últimos invasores: brillan para que no queden escondidos y se pueda cerrar la invasión
                if (inv.nextWave >= inv.totalWaves && inv.pendingSpawns.isEmpty()
                        && !inv.invaders.isEmpty() && inv.invaders.size() <= LAST_INVADERS_GLOW) {
                    for (UUID id : inv.invaders.keySet()) {
                        if (overworld.getEntity(id) instanceof LivingEntity le && le.isAlive()) {
                            le.addEffect(new MobEffectInstance(MobEffects.GLOWING, 60, 0, false, false));
                        }
                    }
                }
            }
            // Sin defensores: oleadas en pausa (no se genera nada) hasta que alguien vuelva.

            updateBossBar(inv);
            if (isCleared(inv)) {
                completeInvasionVictory(inv, overworld);
                it.remove();
            }
        }

        syncToClients(overworld, false);
    }

    private static void refreshBossBarViewers(InvasionInstance inv, ServerLevel overworld) {
        for (ServerPlayer sp : overworld.players()) {
            double distSq = inv.distSqTo(sp);
            if (distSq <= BOSSBAR_ADD_RADIUS * BOSSBAR_ADD_RADIUS) {
                inv.bossEvent.addPlayer(sp);
            } else if (distSq > BOSSBAR_REMOVE_RADIUS * BOSSBAR_REMOVE_RADIUS) {
                inv.bossEvent.removePlayer(sp);
            }
        }
        List<ServerPlayer> toRemove = new ArrayList<>();
        for (ServerPlayer tracked : inv.bossEvent.getPlayers()) {
            if (tracked.isRemoved() || tracked.level() != overworld) {
                toRemove.add(tracked);
            }
        }
        toRemove.forEach(inv.bossEvent::removePlayer);
    }

    /**
     * Devuelve a la cola a los invasores que desaparecieron sin morir (descarga de chunk, vacío, /kill, etc.)
     * tras {@value #MISSING_GRACE_SECONDS} s de ausencia, para que se vuelvan a generar.
     */
    private static void reconcileMissingInvaders(InvasionInstance inv, ServerLevel overworld) {
        List<UUID> lost = new ArrayList<>();
        for (Map.Entry<UUID, InvaderKind> entry : inv.invaders.entrySet()) {
            UUID id = entry.getKey();
            Entity e = overworld.getEntity(id);
            boolean present = e != null && e.isAlive() && !e.isRemoved();
            if (present) {
                inv.missingSeconds.remove(id);
                // Si se alejó demasiado (persiguiendo a alguien o arrastrado), traerlo de vuelta a la aldea
                if (inv.distSqTo(e) > (DEFENDER_RADIUS * 1.5D) * (DEFENDER_RADIUS * 1.5D) && e instanceof Mob mob) {
                    BlockPos back = findSpawnSurface(overworld, inv, entry.getValue().spawnRadius);
                    if (back != null) {
                        mob.teleportTo(back.getX() + 0.5D, back.getY(), back.getZ() + 0.5D);
                    }
                }
                continue;
            }
            int secs = inv.missingSeconds.merge(id, 1, Integer::sum);
            if (secs >= MISSING_GRACE_SECONDS) {
                lost.add(id);
            }
        }
        for (UUID id : lost) {
            InvaderKind kind = inv.invaders.remove(id);
            inv.missingSeconds.remove(id);
            if (kind != null) {
                inv.pendingSpawns.addFirst(kind);
            }
        }
    }

    // =========================================================================
    // Limpieza de invasores huérfanos (llamado desde EntityJoinLevelEvent)
    // =========================================================================

    /**
     * Un Voidborn marcado como invasor que entra al mundo sin estar rastreado (invasión expirada,
     * reinicio del servidor o un mob dado por perdido que reaparece al recargar su chunk) se descarta,
     * para no dejar mobs fantasma ni duplicar invasores ya re-generados.
     */
    /** Camino Antimagia: despejar una invasión recupera el "Grimorio Polvoriento" de la grieta. */
    private static void progressOutcastGrimoireQuest(ServerPlayer sp) {
        com.pablo.tenseicraft.quests.PlayerQuestData qd = sp.getData(com.pablo.tenseicraft.data.ModAttachments.PLAYER_QUEST_DATA);
        if (qd == null || !qd.isQuestActive("court_outcast_grimoire") || qd.isCompleted("court_outcast_grimoire")) return;
        if (qd.addProgress("court_outcast_grimoire", 1)) {
            com.pablo.tenseicraft.network.ModNetworking.sendQuestToast(sp,
                    "tenseicraft.quest.court_outcast_grimoire.title", "1/1", true);
            com.pablo.tenseicraft.network.ModNetworking.syncQuestsToPlayer(sp);
            sp.sendSystemMessage(Component.translatable("tenseicraft.quest.court_outcast_grimoire.found")
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.BOLD));
        }
    }

    public static boolean shouldDiscardOrphan(Entity entity) {
        String tag = entity.getPersistentData().getString(TAG_INVASION_ID);
        if (tag.isEmpty()) return false;
        return !isTrackedInvader(entity);
    }

    // =========================================================================
    // Sincronización al cliente (mapa grande + minimapa)
    // =========================================================================

    public static List<SyncVoidInvasionsPayload.Entry> snapshot() {
        List<SyncVoidInvasionsPayload.Entry> list = new ArrayList<>();
        for (InvasionInstance inv : INVASIONS.values()) {
            list.add(new SyncVoidInvasionsPayload.Entry(
                    inv.invasionId,
                    inv.centerPos.getX(),
                    inv.centerPos.getZ(),
                    ZONE_RADIUS,
                    inv.level,
                    inv.state == State.ACTIVE ? SyncVoidInvasionsPayload.STATE_ACTIVE : SyncVoidInvasionsPayload.STATE_PENDING,
                    inv.getRemaining(),
                    inv.totalInvaders));
        }
        return list;
    }

    /**
     * Envía la lista a todos los jugadores si cambió (o siempre con {@code force}).
     * Los jugadores fuera del Overworld reciben una lista vacía.
     */
    public static void syncToClients(ServerLevel overworld, boolean force) {
        List<SyncVoidInvasionsPayload.Entry> entries = snapshot();
        int hash = entries.hashCode();
        if (!force && hash == lastSyncHash) return;
        lastSyncHash = hash;

        SyncVoidInvasionsPayload full = new SyncVoidInvasionsPayload(entries);
        SyncVoidInvasionsPayload empty = new SyncVoidInvasionsPayload(List.of());
        for (ServerPlayer sp : overworld.getServer().getPlayerList().getPlayers()) {
            PacketDistributor.sendToPlayer(sp, sp.level().dimension() == Level.OVERWORLD ? full : empty);
        }
    }

    /** Sincronización puntual (login / cambio de dimensión). */
    public static void syncToPlayer(ServerPlayer player) {
        List<SyncVoidInvasionsPayload.Entry> entries =
                player.level().dimension() == Level.OVERWORLD ? snapshot() : List.of();
        PacketDistributor.sendToPlayer(player, new SyncVoidInvasionsPayload(entries));
    }
}
