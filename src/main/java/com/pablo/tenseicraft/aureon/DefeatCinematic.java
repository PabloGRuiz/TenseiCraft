package com.pablo.tenseicraft.aureon;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.entities.AdventurerNpcEntity;
import com.pablo.tenseicraft.entities.SpiritualReaperEntity;
import com.pablo.tenseicraft.entities.StoryCompanion;
import com.pablo.tenseicraft.entities.WorldTravelerNpcEntity;
import com.pablo.tenseicraft.network.DefeatScenePayload;
import com.pablo.tenseicraft.network.DefeatScenePayload.Stage;
import com.pablo.tenseicraft.party.PartyManager;
import com.pablo.tenseicraft.story.Chapter3Story;
import com.pablo.tenseicraft.world.altair.AltairCity;
import com.pablo.tenseicraft.world.altair.PolarisCity;
import com.pablo.tenseicraft.world.city.CapitalCityManager;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Cinemática conjunta de la derrota (Cap. 3 · Acto 1): todo el grupo yace en el suelo, Diego habla, la pantalla se
 * funde a negro y despiertan juntos en Ciudad Vega, donde Jake los recibe.
 * <p>
 * El servidor lleva el ritmo: coloca a los jugadores de verdad (por eso todos se ven entre sí) y envía cada plano y
 * cada frase a la vez. Una frase termina sola o cuando todo el grupo la ha leído. Solo hay una escena por servidor.
 * Los compañeros NPC que siguen a alguien del grupo también caen, viajan y despiertan con él.
 * La historia ya avanzó antes de empezar: desconectarse a mitad no bloquea a nadie.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class DefeatCinematic {

    private static final String DIEGO = "diego_illuminated";
    private static final String JAKE = "world_traveler";
    private static final String KEY = "tenseicraft.story.ch3.defeat.";

    private static final int GATHER_PLACE = 26;
    private static final int GATHER_END = 44;
    /** Planos sin texto: el grupo en el suelo antes del discurso y el despertar en Vega. */
    private static final int OPENING = 80;
    private static final int WAKE = 90;
    private static final int DARK_PLACE = 30;
    private static final int DARK_END = 120;
    private static final int LINE = 150;
    private static final int DIEGO_LINES = 9;
    /** Con todo el grupo de acuerdo, lo mínimo que dura una frase o un plano. */
    private static final int MIN_LINE = 6;
    private static final int MIN_SHOT = 30;

    private static int sceneId;
    @Nullable private static Stage stage;
    private static int ticks;
    private static int line;
    private static List<Component> lines = List.of();
    private static Vec3 speaker = Vec3.ZERO;
    private static Vec3 group = Vec3.ZERO;
    @Nullable private static Mob actor;
    @Nullable private static Runnable onDiegoDone;
    /** Compañeros NPC en la escena, con el sitio que ocupan. Solo en memoria: nada queda guardado en ellos. */
    private static final Map<PathfinderMob, Vec3> CAST = new LinkedHashMap<>();
    private static final Set<UUID> VIEWERS = new LinkedHashSet<>();
    private static final Set<UUID> READY = new HashSet<>();
    private static final Set<UUID> SKIP = new HashSet<>();

    private DefeatCinematic() {}

    public static boolean isWatching(UUID id) {
        return stage != null && VIEWERS.contains(id);
    }

    /** Empieza la escena para {@code players}; {@code diegoDone} corre en negro, cuando Diego ya puede desaparecer. */
    static void start(ServerLevel overworld, DiegoEntity diego, List<ServerPlayer> players, Runnable diegoDone) {
        if (stage != null) finish(overworld);
        sceneId++;
        VIEWERS.clear();
        READY.clear();
        SKIP.clear();
        for (ServerPlayer p : players) {
            VIEWERS.add(p.getUUID());
            p.closeContainer();
            p.stopRiding();
        }
        gatherCast(overworld, players);
        actor = diego;
        onDiegoDone = diegoDone;
        speaker = diego.position();
        group = speaker;
        enter(overworld, Stage.GATHER, List.of());
    }

    // --- Ciclo ---

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (stage == null) return;
        ServerLevel overworld = event.getServer().overworld();
        VIEWERS.removeIf(id -> {
            ServerPlayer p = event.getServer().getPlayerList().getPlayer(id);
            if (p != null && p.isAlive() && p.level() == overworld) return false;
            if (p != null) stand(p);
            return true;
        });
        if (VIEWERS.isEmpty()) {
            finish(overworld);
            return;
        }
        ticks++;
        holdActor();
        holdCast();
        switch (stage) {
            case GATHER -> {
                if (ticks == GATHER_PLACE) placeWithDiego(overworld);
                if (ticks >= GATHER_END) enter(overworld, Stage.DIEGO, diegoLines());
            }
            case DIEGO -> {
                if (talk(overworld, OPENING)) enter(overworld, Stage.DARK, List.of());
            }
            case DARK -> {
                if (ticks == DARK_PLACE) {
                    diegoLeaves();
                    placeWithJake(overworld);
                } else if (ticks > DARK_PLACE && actor == null && ticks % 10 == 0) {
                    findJake(overworld); // su chunk puede tardar un poco en cargar
                }
                if (ticks >= DARK_END) enter(overworld, Stage.WAKE, List.of());
            }
            case WAKE -> {
                if (ticks >= (everyoneReady() ? MIN_SHOT : WAKE)) {
                    for (ServerPlayer p : viewers(overworld)) stand(p);
                    enter(overworld, Stage.JAKE, jakeLines(overworld));
                }
            }
            case JAKE -> {
                if (talk(overworld, 0)) finish(overworld);
            }
            default -> finish(overworld);
        }
    }

    private static void enter(ServerLevel overworld, Stage next, List<Component> text) {
        stage = next;
        ticks = 0;
        lines = text;
        line = next == Stage.JAKE ? 0 : -1;
        READY.clear();
        broadcast(overworld);
        switch (next) {
            case GATHER -> play(overworld, SoundEvents.WARDEN_HEARTBEAT, 1.2F, 0.7F);
            case DARK -> play(overworld, SoundEvents.WARDEN_HEARTBEAT, 1.2F, 0.5F);
            case WAKE -> play(overworld, SoundEvents.BELL_BLOCK, 0.4F, 1.1F);
            default -> { }
        }
    }

    /** Hace avanzar las frases. Devuelve true cuando se acabaron. {@code opening}: plano sin texto previo. */
    private static boolean talk(ServerLevel overworld, int opening) {
        boolean ready = everyoneReady();
        int needed = line < 0 ? (ready ? MIN_SHOT : opening) : (ready ? MIN_LINE : LINE);
        if (ticks < needed) return false;
        if (line + 1 >= lines.size()) return true;
        line++;
        ticks = 0;
        READY.clear();
        if (stage == Stage.DIEGO) warmUpVega(overworld);
        broadcast(overworld);
        return false;
    }

    private static boolean everyoneReady() {
        for (UUID id : VIEWERS) {
            if (!READY.contains(id) && !SKIP.contains(id)) return false;
        }
        return true;
    }

    /** Lo llama {@code DefeatSceneVotePayload}. */
    public static void vote(ServerPlayer player, int scene, int votedLine, boolean skip) {
        if (stage == null || scene != sceneId || !VIEWERS.contains(player.getUUID())) return;
        boolean changed = skip ? SKIP.add(player.getUUID()) : votedLine == line && READY.add(player.getUUID());
        if (changed) broadcast(player.server.overworld());
    }

    private static void broadcast(ServerLevel overworld) {
        int ready = 0;
        for (UUID id : VIEWERS) {
            if (READY.contains(id) || SKIP.contains(id)) ready++;
        }
        boolean jake = stage == Stage.WAKE || stage == Stage.JAKE;
        Component text = line >= 0 && line < lines.size() ? lines.get(line) : Component.empty();
        DefeatScenePayload payload = new DefeatScenePayload(sceneId, stage, speaker, group, jake ? JAKE : DIEGO, line, text,
                ready, VIEWERS.size());
        for (ServerPlayer p : viewers(overworld)) PacketDistributor.sendToPlayer(p, payload);
    }

    private static void finish(ServerLevel overworld) {
        diegoLeaves();
        stage = Stage.END;
        line = -1;
        broadcast(overworld);
        for (ServerPlayer p : viewers(overworld)) {
            stand(p);
            p.setHealth(p.getMaxHealth());
            Chapter3Story.onBriefedByJake(p);
        }
        for (PathfinderMob mob : CAST.keySet()) release(mob);
        clear();
    }

    private static void clear() {
        stage = null;
        actor = null;
        onDiegoDone = null;
        lines = List.of();
        CAST.clear();
        VIEWERS.clear();
        READY.clear();
        SKIP.clear();
    }

    // --- Textos ---

    private static List<Component> diegoLines() {
        List<Component> out = new ArrayList<>();
        for (int i = 1; i <= DIEGO_LINES; i++) out.add(Component.translatable(KEY + "diego" + i));
        return out;
    }

    private static List<Component> jakeLines(ServerLevel overworld) {
        String base = KEY + (VIEWERS.size() > 1 || !CAST.isEmpty() ? "jake_group" : "jake_solo");
        List<Component> out = new ArrayList<>();
        out.add(Component.translatable(base + 1));
        out.add(Component.translatable(base + 2));
        // Sin Altair la batalla fue en la propia Vega: nadie tuvo que traerlos
        out.add(Component.translatable(base + (AltairCity.getCenter(overworld) != null ? "3" : "3_vega")));
        out.add(Component.translatable(base + 4));
        // Sin Polaris, el rey se comunica por carta: Jake la lee al hablar con él
        if (PolarisCity.getCenter(overworld) != null) {
            out.add(Component.translatable(base + 5));
            out.add(Component.translatable(base + 6));
        }
        return out;
    }

    // --- Colocación ---

    private static void placeWithDiego(ServerLevel overworld) {
        Vec3 at = actor != null ? actor.position() : speaker;
        place(overworld, at, 4.0D);
        if (actor != null) actor.teleportTo(speaker.x, speaker.y, speaker.z);
    }

    private static void placeWithJake(ServerLevel overworld) {
        place(overworld, Vec3.atBottomCenterOf(vegaPlaza(overworld)), 3.4D);
        findJake(overworld);
    }

    private static BlockPos vegaPlaza(ServerLevel overworld) {
        return CapitalCityManager.getCentralPlazaSpawnPos(overworld, CapitalCityManager.resolveCapitalBaseY(overworld));
    }

    /** Pide la plaza de Vega por adelantado para que el viaje no dé un tirón. */
    private static void warmUpVega(ServerLevel overworld) {
        BlockPos plaza = vegaPlaza(overworld);
        overworld.getChunkSource().addRegionTicket(TicketType.PORTAL, new ChunkPos(plaza), 3, plaza);
    }

    private static void findJake(ServerLevel overworld) {
        overworld.getEntitiesOfClass(WorldTravelerNpcEntity.class, new AABB(BlockPos.containing(speaker)).inflate(64.0D),
                        WorldTravelerNpcEntity::isAlive)
                .stream().min(Comparator.comparingDouble(j -> j.distanceToSqr(speaker))).ifPresent(jake -> {
                    actor = jake;
                    jake.teleportTo(speaker.x, speaker.y, speaker.z);
                });
    }

    /** Coloca a todo el grupo, tumbado, en filas frente a {@code anchor}, hacia el lado más despejado. */
    private static void place(ServerLevel overworld, Vec3 anchor, double firstRow) {
        Vec3 floor = floorAt(overworld, anchor);
        speaker = floor != null ? floor : anchor;
        List<ServerPlayer> players = viewers(overworld);
        List<Vec3> best = List.of();
        for (int i = 0; i < 8; i++) {
            double a = Math.PI / 4.0D * i;
            List<Vec3> spots = spots(overworld, new Vec3(Math.cos(a), 0.0D, Math.sin(a)), firstRow, Math.max(12, players.size() + CAST.size()));
            if (spots.size() > best.size()) best = spots;
        }
        if (best.isEmpty()) best = List.of(speaker);
        Vec3 sum = Vec3.ZERO;
        for (int i = 0; i < players.size(); i++) {
            ServerPlayer p = players.get(i);
            Vec3 at = best.get(i % best.size());
            sum = sum.add(at);
            if (p.getAbilities().flying) {
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
            }
            // Cada cuerpo cae hacia un lado distinto
            p.teleportTo(overworld, at.x, at.y, at.z, Set.of(), yawTo(at, speaker) + (i * 67.0F) % 180.0F - 90.0F, 0.0F);
            p.setDeltaMovement(Vec3.ZERO);
            p.resetFallDistance();
            p.setForcedPose(Pose.SLEEPING);
        }
        int i = players.size();
        for (Map.Entry<PathfinderMob, Vec3> e : CAST.entrySet()) {
            Vec3 at = best.get(i % best.size());
            sum = sum.add(at);
            e.setValue(at);
            PathfinderMob mob = e.getKey();
            mob.stopRiding();
            mob.teleportTo(at.x, at.y, at.z);
            turn(mob, yawTo(at, speaker) + (i * 67.0F) % 180.0F - 90.0F);
            i++;
        }
        group = sum.scale(1.0D / Math.max(1, i));
    }

    // --- Compañeros NPC ---

    /** Los que siguen a alguien del grupo ahora mismo; quien se quedó esperando o de guardia no viaja. */
    private static void gatherCast(ServerLevel overworld, List<ServerPlayer> players) {
        CAST.clear();
        for (ServerPlayer p : players) {
            for (PathfinderMob mob : overworld.getEntitiesOfClass(PathfinderMob.class, p.getBoundingBox().inflate(96.0D),
                    m -> p.getUUID().equals(PartyManager.companionOwner(m)))) {
                if (mob instanceof AdventurerNpcEntity adv && adv.isStaying()) continue;
                if (mob instanceof SpiritualReaperEntity reaper && reaper.isWaiting()) continue;
                CAST.put(mob, mob.position());
            }
        }
    }

    /** Quietos en su sitio, sin su IA: tumbados hasta que despierta el grupo y luego atentos a Jake. */
    private static void holdCast() {
        CAST.keySet().removeIf(mob -> mob.isRemoved() || !mob.isAlive());
        if (stage == Stage.GATHER && ticks < GATHER_PLACE) return;
        boolean lying = stage != Stage.JAKE;
        for (Map.Entry<PathfinderMob, Vec3> e : CAST.entrySet()) {
            PathfinderMob mob = e.getKey();
            Vec3 at = e.getValue();
            for (Goal.Flag flag : Goal.Flag.values()) {
                mob.goalSelector.disableControlFlag(flag);
                mob.targetSelector.disableControlFlag(flag);
            }
            mob.setTarget(null);
            mob.getNavigation().stop();
            mob.setDeltaMovement(Vec3.ZERO);
            if (mob.position().distanceToSqr(at) > 0.01D) mob.setPos(at.x, at.y, at.z);
            if (!lying) {
                if (mob instanceof StoryCompanion sc && sc.isDowned()) {
                    sc.setDowned(false);
                    sc.setReviveProgressTicks(0);
                }
                turn(mob, yawTo(at, speaker));
            }
            mob.setPose(lying ? Pose.SLEEPING : Pose.STANDING);
        }
    }

    /** Vuelve a su vida normal, también con la vida llena. */
    private static void release(PathfinderMob mob) {
        for (Goal.Flag flag : Goal.Flag.values()) {
            mob.goalSelector.enableControlFlag(flag);
            mob.targetSelector.enableControlFlag(flag);
        }
        if (mob instanceof StoryCompanion sc && sc.isDowned()) {
            sc.setDowned(false);
            sc.setReviveProgressTicks(0);
        }
        mob.setPose(Pose.STANDING);
        mob.setHealth(mob.getMaxHealth());
    }

    private static void turn(Mob mob, float yaw) {
        mob.setYRot(yaw);
        mob.setYBodyRot(yaw);
        mob.setYHeadRot(yaw);
    }

    private static List<Vec3> spots(ServerLevel level, Vec3 dir, double firstRow, int wanted) {
        Vec3 side = new Vec3(-dir.z, 0.0D, dir.x);
        List<Vec3> out = new ArrayList<>();
        for (int row = 0; row < 5; row++) {
            for (int col = 0; col < 5 && out.size() < wanted; col++) {
                double lateral = ((col + 1) / 2) * (col % 2 == 0 ? -2.2D : 2.2D);
                Vec3 at = floorAt(level, speaker.add(dir.scale(firstRow + row * 2.4D)).add(side.scale(lateral)));
                if (at != null) out.add(at);
            }
        }
        return out;
    }

    /** Suelo firme, seco y con sitio para estar de pie, a la altura de la calle; null si no hay. */
    @Nullable
    private static Vec3 floorAt(ServerLevel level, Vec3 near) {
        for (int i = 0; i < 7; i++) {
            int dy = ((i + 1) / 2) * (i % 2 == 0 ? -1 : 1);
            BlockPos ground = BlockPos.containing(near.x, near.y + dy - 0.5D, near.z);
            VoxelShape shape = level.getBlockState(ground).getCollisionShape(level, ground);
            if (shape.isEmpty() || shape.max(net.minecraft.core.Direction.Axis.Y) > 1.0D) continue;
            if (!level.getFluidState(ground.above()).isEmpty() || !isFree(level, ground.above())
                    || !isFree(level, ground.above(2))) continue;
            return new Vec3(ground.getX() + 0.5D, ground.getY() + shape.max(net.minecraft.core.Direction.Axis.Y), ground.getZ() + 0.5D);
        }
        return null;
    }

    private static boolean isFree(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    /** Quien habla no se mueve de su sitio y mira al grupo. */
    private static void holdActor() {
        if (actor == null || !actor.isAlive() || stage == Stage.GATHER) return;
        actor.getNavigation().stop();
        float yaw = yawTo(actor.position(), group);
        turn(actor, yaw);
        actor.setXRot(stage == Stage.DIEGO ? 20.0F : 5.0F);
    }

    private static float yawTo(Vec3 from, Vec3 to) {
        return (float) (Mth.atan2(to.z - from.z, to.x - from.x) * Mth.RAD_TO_DEG) - 90.0F;
    }

    private static void stand(ServerPlayer player) {
        if (player.getForcedPose() != Pose.SLEEPING) return;
        player.setForcedPose(null);
        if (stage == Stage.WAKE) {
            player.teleportTo(player.serverLevel(), player.getX(), player.getY(), player.getZ(), Set.of(),
                    yawTo(player.position(), speaker), 0.0F);
        }
    }

    private static void diegoLeaves() {
        Runnable done = onDiegoDone;
        if (done == null) return;
        onDiegoDone = null;
        actor = null;
        done.run();
    }

    private static List<ServerPlayer> viewers(ServerLevel overworld) {
        List<ServerPlayer> out = new ArrayList<>();
        for (UUID id : VIEWERS) {
            ServerPlayer p = overworld.getServer().getPlayerList().getPlayer(id);
            if (p != null) out.add(p);
        }
        return out;
    }

    private static void play(ServerLevel overworld, SoundEvent sound, float volume, float pitch) {
        for (ServerPlayer p : viewers(overworld)) p.playNotifySound(sound, SoundSource.PLAYERS, volume, pitch);
    }

    // --- Eventos ---

    /** Nada interrumpe la escena. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (stage == null || event.getEntity().level().isClientSide()) return;
        boolean inScene = event.getEntity() instanceof ServerPlayer p ? VIEWERS.contains(p.getUUID())
                : event.getEntity() instanceof PathfinderMob mob && CAST.containsKey(mob);
        if (inScene && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !VIEWERS.remove(p.getUUID())) return;
        p.setForcedPose(null);
        READY.remove(p.getUUID());
        SKIP.remove(p.getUUID());
        if (stage != null) broadcast(p.server.overworld());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        clear();
    }
}
