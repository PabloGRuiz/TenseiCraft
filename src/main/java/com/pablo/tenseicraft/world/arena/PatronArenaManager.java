package com.pablo.tenseicraft.world.arena;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.entities.GiantTeddyBearEntity;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.entities.ShadowFrogBossEntity;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import com.pablo.tenseicraft.quests.PatronFavorQuests;
import com.pablo.tenseicraft.ui.ServerUi;
import com.pablo.tenseicraft.world.dimension.ModDimensions;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Pruebas de combate de los Patronos de magia temprana: Croaky (la sombra gigante, en el Pantano de las Sombras) y
 * Tomper (el Teddy Bear gigante, en el Taller de Hilos).
 * <ul>
 *     <li>Cada jugador tiene su propia isla en cada dimensión (separadas {@link #SPACING} bloques): el combate es
 *     siempre individual.</li>
 *     <li>Caer en combate no mata: la invocación expulsa al retador a donde estaba, y puede volver a intentarlo.</li>
 *     <li>Al vencer, el retador vuelve solo a los pocos segundos; falta hablar con el Patrono para recibir su poder.</li>
 * </ul>
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class PatronArenaManager {

    public enum Patron {
        CROAKY("croaky", ModDimensions.SHADOW_MARSH_LEVEL),
        TOMPER("tomper", ModDimensions.THREAD_WORKSHOP_LEVEL);

        private final String id;
        private final ResourceKey<Level> dimension;

        Patron(String id, ResourceKey<Level> dimension) {
            this.id = id;
            this.dimension = dimension;
        }

        public String id() {
            return id;
        }

        public ResourceKey<Level> dimension() {
            return dimension;
        }

        @Nullable
        public static Patron forLevel(Level level) {
            for (Patron p : values()) {
                if (level.dimension().equals(p.dimension)) return p;
            }
            return null;
        }
    }

    public static final int FLOOR_Y = 64;
    public static final int SPACING = 512;
    /** Versión del diseño de las arenas: subirla reconstruye las islas ya hechas. */
    private static final int ARENA_VERSION = 1;
    private static final int SPAWN_DELAY = 60;
    private static final int RETURN_DELAY = 100;
    private static final String RETURN_KEY = "TenseiPatronArenaReturn";

    private static final class Session {
        final Patron patron;
        final BlockPos center;
        int spawnDelay = SPAWN_DELAY;
        @Nullable
        UUID bossUuid;
        boolean won;
        int returnDelay = RETURN_DELAY;

        Session(Patron patron, BlockPos center) {
            this.patron = patron;
            this.center = center;
        }
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    private PatronArenaManager() {}

    // =====================================================================
    // Datos guardados: una isla por jugador
    // =====================================================================

    public static final class ArenaData extends SavedData {
        private static final String KEY = "tenseicraft_patron_arenas";
        private final Map<UUID, Integer> slots = new HashMap<>();
        private final Set<String> built = new HashSet<>();
        private int nextSlot = 0;

        public static ArenaData get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(
                    new SavedData.Factory<>(ArenaData::new, ArenaData::load), KEY);
        }

        public static ArenaData load(CompoundTag tag, HolderLookup.Provider provider) {
            ArenaData d = new ArenaData();
            d.nextSlot = tag.getInt("NextSlot");
            CompoundTag s = tag.getCompound("Slots");
            for (String k : s.getAllKeys()) {
                try {
                    d.slots.put(UUID.fromString(k), s.getInt(k));
                } catch (IllegalArgumentException ignored) {
                }
            }
            ListTag b = tag.getList("Built", Tag.TAG_STRING);
            for (int i = 0; i < b.size(); i++) d.built.add(b.getString(i));
            return d;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
            tag.putInt("NextSlot", nextSlot);
            CompoundTag s = new CompoundTag();
            slots.forEach((u, i) -> s.putInt(u.toString(), i));
            tag.put("Slots", s);
            ListTag b = new ListTag();
            for (String k : built) b.add(StringTag.valueOf(k));
            tag.put("Built", b);
            return tag;
        }

        int slotFor(UUID player) {
            Integer slot = slots.get(player);
            if (slot == null) {
                slot = nextSlot++;
                slots.put(player, slot);
                setDirty();
            }
            return slot;
        }
    }

    public static BlockPos arenaCenter(int slot) {
        return new BlockPos(slot * SPACING, FLOOR_Y, 0);
    }

    // =====================================================================
    // Entrar / salir
    // =====================================================================

    public static boolean isInTrial(ServerPlayer player) {
        return SESSIONS.containsKey(player.getUUID());
    }

    /** Lleva al jugador a su isla de prueba del Patrono. */
    public static boolean enter(ServerPlayer player, Patron patron) {
        MinecraftServer server = player.getServer();
        if (server == null) return false;
        ServerLevel arena = server.getLevel(patron.dimension());
        if (arena == null) {
            TenseiCraftMod.LOGGER.error("La dimensión {} no está cargada", patron.dimension().location());
            return false;
        }
        ArenaData data = ArenaData.get(server);
        int slot = data.slotFor(player.getUUID());
        BlockPos center = arenaCenter(slot);

        String builtKey = patron.id() + ":" + slot + ":" + ARENA_VERSION;
        if (!data.built.contains(builtKey)) {
            boolean rebuild = data.built.stream().anyMatch(k -> k.startsWith(patron.id() + ":" + slot + ":"));
            try {
                PatronArenaBuilder.build(arena, patron, center, slot, rebuild);
            } catch (Exception e) {
                TenseiCraftMod.LOGGER.error("No se pudo construir la arena de {}", patron.id(), e);
                return false;
            }
            data.built.removeIf(k -> k.startsWith(patron.id() + ":" + slot + ":"));
            data.built.add(builtKey);
            data.setDirty();
        }
        clearBosses(arena, center);

        if (!ModDimensions.isPatronArena(player.level())) {
            CompoundTag ret = new CompoundTag();
            ret.putString("Dim", player.level().dimension().location().toString());
            ret.putDouble("X", player.getX());
            ret.putDouble("Y", player.getY());
            ret.putDouble("Z", player.getZ());
            ret.putFloat("Yaw", player.getYRot());
            player.getPersistentData().put(RETURN_KEY, ret);
        }

        BlockPos start = PatronArenaBuilder.playerStart(center);
        player.teleportTo(arena, start.getX() + 0.5D, start.getY(), start.getZ() + 0.5D, Set.of(), 180.0F, 0.0F);
        player.resetFallDistance();
        SESSIONS.put(player.getUUID(), new Session(patron, center));

        ServerUi.title(player, Component.translatable("tenseicraft.patron_arena." + patron.id() + ".title"),
                Component.translatable("tenseicraft.patron_arena." + patron.id() + ".subtitle"));
        arena.playSound(null, start, patron == Patron.CROAKY ? SoundEvents.FROG_AMBIENT : SoundEvents.WOOL_PLACE,
                SoundSource.AMBIENT, 1.0F, 0.6F);
        return true;
    }

    /** Devuelve al jugador a donde estaba antes de la prueba. */
    public static void sendBack(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) return;
        CompoundTag ret = player.getPersistentData().getCompound(RETURN_KEY);
        ServerLevel target = null;
        if (ret.contains("Dim")) {
            ResourceLocation id = ResourceLocation.tryParse(ret.getString("Dim"));
            if (id != null) target = server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
        }
        double x, y, z;
        float yaw = player.getYRot();
        if (target != null && ret.contains("X")) {
            x = ret.getDouble("X");
            y = ret.getDouble("Y");
            z = ret.getDouble("Z");
            yaw = ret.getFloat("Yaw");
        } else {
            target = server.overworld();
            BlockPos s = target.getSharedSpawnPos();
            x = s.getX() + 0.5D;
            z = s.getZ() + 0.5D;
            y = target.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, s.getX(), s.getZ());
        }
        player.getPersistentData().remove(RETURN_KEY);
        player.teleportTo(target, x, y, z, Set.of(), yaw, 0.0F);
        player.resetFallDistance();
        target.sendParticles(ParticleTypes.REVERSE_PORTAL, x, y + 1.0D, z, 30, 0.4D, 0.8D, 0.4D, 0.05D);
        target.playSound(null, x, y, z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8F, 1.2F);
    }

    private static void endSession(MinecraftServer server, UUID player, Session s) {
        ServerLevel arena = server.getLevel(s.patron.dimension());
        if (arena != null) clearBosses(arena, s.center);
        SESSIONS.remove(player);
    }

    private static void clearBosses(ServerLevel arena, BlockPos center) {
        AABB box = new AABB(center).inflate(64.0D);
        for (Entity e : arena.getEntitiesOfClass(Mob.class, box, m -> true)) {
            e.discard();
        }
    }

    // =====================================================================
    // Jefe
    // =====================================================================

    private static void spawnBoss(ServerPlayer player, Session s) {
        ServerLevel arena = player.serverLevel();
        Mob boss;
        if (s.patron == Patron.CROAKY) {
            ShadowFrogBossEntity frog = ModEntities.SHADOW_FROG_BOSS.get().create(arena);
            if (frog == null) return;
            frog.configureForChallenger(player, s.center);
            boss = frog;
        } else {
            GiantTeddyBearEntity teddy = ModEntities.GIANT_TEDDY_BEAR.get().create(arena);
            if (teddy == null) return;
            teddy.configureForChallenger(player, s.center);
            boss = teddy;
        }
        boss.moveTo(s.center.getX() + 0.5D, s.center.getY(), s.center.getZ() - 4.5D, 0.0F, 0.0F);
        if (!arena.addFreshEntity(boss)) return;
        s.bossUuid = boss.getUUID();
        int color = s.patron == Patron.CROAKY ? 0x7A33D6 : 0xF4A8D4;
        SpawnVfx3dPayload.sendPillar(arena, boss.getX(), boss.getY(), boss.getZ(), color, 3.0F, 40);
        if (s.patron == Patron.CROAKY) {
            arena.sendParticles(ParticleTypes.SQUID_INK, boss.getX(), boss.getY() + 1.0D, boss.getZ(), 80, 1.5D, 1.0D, 1.5D, 0.06D);
            arena.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.WARDEN_EMERGE, SoundSource.HOSTILE, 1.4F, 1.3F);
        } else {
            arena.sendParticles(ParticleTypes.CHERRY_LEAVES, boss.getX(), boss.getY() + 2.0D, boss.getZ(), 80, 1.5D, 1.5D, 1.5D, 0.06D);
            arena.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.WOOL_PLACE, SoundSource.HOSTILE, 2.0F, 0.4F);
        }
        player.sendSystemMessage(Component.translatable("tenseicraft.patron_arena." + s.patron.id() + ".intro")
                .withStyle(s.patron == Patron.CROAKY ? ChatFormatting.DARK_PURPLE : ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
    }

    /** Lo llaman los jefes al morir (solo cuenta dentro de una arena de Patrono). */
    public static void onTrialBossDefeated(ServerLevel level, @Nullable UUID challenger, Patron patron) {
        if (challenger == null || Patron.forLevel(level) != patron) return;
        Session s = SESSIONS.get(challenger);
        if (s == null || s.patron != patron || s.won) return;
        s.won = true;
        s.returnDelay = RETURN_DELAY;
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(challenger);
        if (player != null) {
            PatronFavorQuests.onTrialWon(player, patron);
            ServerUi.title(player, Component.translatable("tenseicraft.patron_arena.victory.title").withStyle(ChatFormatting.GOLD),
                    Component.translatable("tenseicraft.patron_arena." + patron.id() + ".victory"));
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.0F);
        }
    }

    // =====================================================================
    // Eventos
    // =====================================================================

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (SESSIONS.isEmpty()) return;
        MinecraftServer server = event.getServer();
        Iterator<Map.Entry<UUID, Session>> it = SESSIONS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Session> e = it.next();
            Session s = e.getValue();
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p == null || !p.level().dimension().equals(s.patron.dimension())) {
                ServerLevel arena = server.getLevel(s.patron.dimension());
                if (arena != null) clearBosses(arena, s.center);
                it.remove();
                continue;
            }
            if (s.won) {
                if (--s.returnDelay <= 0) {
                    it.remove();
                    sendBack(p);
                    p.sendSystemMessage(Component.translatable("tenseicraft.patron_arena." + s.patron.id() + ".return")
                            .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
                }
                continue;
            }
            if (s.bossUuid == null) {
                if (--s.spawnDelay <= 0) spawnBoss(p, s);
            } else if (p.tickCount % 40 == 0) {
                // La sombra de la rana puede "cansarse" y desvanecerse: vuelve a aparecer
                Entity boss = p.serverLevel().getEntity(s.bossUuid);
                if (boss == null || !boss.isAlive()) {
                    s.bossUuid = null;
                    s.spawnDelay = SPAWN_DELAY;
                }
            }
        }
    }

    /** En la arena no se muere: la invocación expulsa al retador, que puede volver a intentarlo. */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !ModDimensions.isPatronArena(p.level())) return;
        event.setCanceled(true);
        p.setHealth(Math.max(2.0F, p.getMaxHealth() * 0.25F));
        p.removeAllEffects();
        p.clearFire();
        Patron patron = Patron.forLevel(p.level());
        Session s = SESSIONS.remove(p.getUUID());
        if (s != null && p.getServer() != null) {
            ServerLevel arena = p.getServer().getLevel(s.patron.dimension());
            if (arena != null) clearBosses(arena, s.center);
        }
        sendBack(p);
        if (patron != null) {
            p.sendSystemMessage(Component.translatable("tenseicraft.patron_arena." + patron.id() + ".defeat")
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        }
    }

    /** Tras un reinicio no hay prueba en curso: quien quedó dentro vuelve a su sitio. */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && ModDimensions.isPatronArena(p.level()) && !isInTrial(p)) {
            sendBack(p);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && p.getServer() != null) {
            Session s = SESSIONS.get(p.getUUID());
            if (s != null) endSession(p.getServer(), p.getUUID(), s);
        }
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof Level level && ModDimensions.isPatronArena(level)
                && !event.getPlayer().isCreative()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof Level level && ModDimensions.isPatronArena(level)
                && !(event.getEntity() instanceof net.minecraft.world.entity.player.Player pl && pl.isCreative())) {
            event.setCanceled(true);
        }
    }
}
