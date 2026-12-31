package com.pablo.tenseicraft.gate;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.divine.DivinePowers;
import com.pablo.tenseicraft.economy.TencEconomyHelper;
import com.pablo.tenseicraft.entities.AdventurerNpcEntity;
import com.pablo.tenseicraft.entities.ai.CompanionTactics;
import com.pablo.tenseicraft.skills.SendaEffects;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.guild.GuildRanking;
import com.pablo.tenseicraft.guild.GuildScaling;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.party.PartyManager;
import com.pablo.tenseicraft.quests.PlayerQuestData;
import com.pablo.tenseicraft.quests.Quest;
import com.pablo.tenseicraft.quests.QuestRegistry;
import com.pablo.tenseicraft.reforge.ReforgeManager;
import com.pablo.tenseicraft.world.dimension.ModDimensions;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Portales (mazmorras estilo Solo Leveling).
 * <ul>
 *   <li>Aparecen solos cada 30-40 min cerca de un jugador, o al aceptar un contrato de Portal del Gremio.</li>
 *   <li>Dentro: cadena de salas (combate, trampa, tesoro) y un jefe. Al morir el jefe el portal se cierra en 60 s.</li>
 *   <li>Muerte real: el botín queda dentro del portal. Hay que volver a entrar y recuperarlo antes de que expire.</li>
 *   <li>Portal Rojo: más difícil y sin salida hasta derrotar al jefe.</li>
 * </ul>
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class GateManager {

    public static final String TAG_MOB = "TenseiGateMob";
    private static final String TAG_LOOT = "TenseiGateLoot";
    private static final String TAG_RETURN = "TenseiGateReturn";

    private static final int FLOOR_Y = 64;
    private static final int SLOT_SPACING = 1024;
    private static final int MAX_SLOTS = 24;

    private static final long NATURAL_LIFE = 48_000L;   // 40 min
    private static final long CONTRACT_LIFE = 36_000L;  // 30 min
    private static final long LOOT_WINDOW = 1_200L;     // 60 s tras matar al jefe
    private static final int MAX_NATURAL = 3;

    private static final Map<String, Gate> GATES = new LinkedHashMap<>();
    private static final Set<String> CLEARED = new HashSet<>();
    private static final Set<String> EXPIRED = new HashSet<>();
    private static final Set<Integer> USED_SLOTS = new HashSet<>();
    private static long nextNaturalAt = -1L;

    private GateManager() {}

    // =====================================================================================
    // Modelo
    // =====================================================================================

    enum RoomType { START, COMBAT, TRAP, TREASURE, BOSS, HALL }

    enum RoomState { IDLE, ACTIVE, CLEARED }

    /** Lado de una sala en la rejilla: este (+X), oeste, sur (+Z) y norte. */
    enum Dir {
        E(1, 0), W(-1, 0), S(0, 1), N(0, -1);

        final int dx;
        final int dz;

        Dir(int dx, int dz) {
            this.dx = dx;
            this.dz = dz;
        }

        Dir opposite() {
            return switch (this) {
                case E -> W;
                case W -> E;
                case S -> N;
                case N -> S;
            };
        }
    }

    /** Separación entre centros de celda de la rejilla de salas (los pasillos ocupan el hueco). */
    private static final int CELL = 36;
    /** Desplazamiento de la celda (0, 0) respecto al inicio del hueco de la instancia. */
    private static final int GRID_ORIGIN = 24;

    static final class Room {
        final RoomType type;
        final int gx;
        final int gz;
        final int cx;
        final int cz;
        final int radius;
        final int height;
        /** Sala de un desvío (fuera del camino principal al jefe). */
        final boolean branch;
        /** Índice de la sala desde la que se llega, o -1 en la inicial. */
        int parent = -1;
        /** Puertas hacia las salas siguientes: se abren al despejar esta. */
        final List<Dir> exits = new ArrayList<>();
        /** Lado por el que se entra (abierto siempre). */
        Dir entry;
        /** Los desvíos de combate guardan un cofre al final. */
        boolean bonusChest;
        RoomState state = RoomState.IDLE;
        int wave;
        int maxWaves;
        long nextWaveAt;
        long trapEndsAt;
        long nextHazardAt;
        final List<UUID> mobs = new ArrayList<>();

        Room(RoomType type, int gx, int gz, int baseX, int radius, int height, boolean branch) {
            this.type = type;
            this.gx = gx;
            this.gz = gz;
            this.cx = baseX + GRID_ORIGIN + gx * CELL;
            this.cz = gz * CELL;
            this.radius = radius;
            this.height = height;
            this.branch = branch;
        }

        /** Coordenada del muro en ese lado (X para E/O, Z para N/S). */
        int wall(Dir d) {
            return switch (d) {
                case E -> cx + radius + 1;
                case W -> cx - radius - 1;
                case S -> cz + radius + 1;
                case N -> cz - radius - 1;
            };
        }

        boolean contains(Vec3 p) {
            return Math.abs(p.x - (cx + 0.5)) <= radius - 0.5 && Math.abs(p.z - (cz + 0.5)) <= radius - 0.5
                    && p.y >= FLOOR_Y && p.y <= FLOOR_Y + height + 1;
        }

        Vec3 center() {
            return new Vec3(cx + 0.5, FLOOR_Y + 1, cz + 0.5);
        }
    }

    static final class Instance {
        final int slot;
        final int baseX;
        final List<Room> rooms = new ArrayList<>();
        final Set<UUID> participants = new HashSet<>();
        final Map<UUID, CompoundTag> returns = new HashMap<>();
        ServerBossEvent bar;
        UUID bossId;
        int bossPhase;
        long clearedAt = -1L;
        UUID exitEntity;
        UUID finalExitEntity;
        int minX;
        int maxX;
        int minZ;
        int maxZ;

        Instance(int slot) {
            this.slot = slot;
            this.baseX = slot * SLOT_SPACING;
            this.minX = baseX;
            this.maxX = baseX;
        }

        boolean contains(Vec3 p) {
            return p.x >= minX - 8 && p.x <= maxX + 8 && p.z >= minZ - 8 && p.z <= maxZ + 8;
        }

        AABB bounds() {
            return new AABB(minX - 8, FLOOR_Y - 2, minZ - 8, maxX + 8, FLOOR_Y + 18, maxZ + 8);
        }

        Room bossRoom() {
            for (Room r : rooms) if (r.type == RoomType.BOSS) return r;
            return rooms.get(rooms.size() - 1);
        }

        Vec3 spawn() {
            Room start = rooms.get(0);
            return start.center();
        }
    }

    static final class Gate {
        final String id;
        final ResourceKey<Level> dim;
        final Vec3 pos;
        final AdventurerRank rank;
        final boolean red;
        final GateTheme theme;
        final long expiresAt;
        final String contractQuest;
        final UUID contractOwner;
        UUID entityId;
        Instance inst;
        boolean closing;

        Gate(String id, ResourceKey<Level> dim, Vec3 pos, AdventurerRank rank, boolean red, GateTheme theme,
             long expiresAt, @Nullable String contractQuest, @Nullable UUID contractOwner) {
            this.id = id;
            this.dim = dim;
            this.pos = pos;
            this.rank = rank;
            this.red = red;
            this.theme = theme;
            this.expiresAt = expiresAt;
            this.contractQuest = contractQuest;
            this.contractOwner = contractOwner;
        }

        String markerKey() {
            return "gate:" + id;
        }
    }

    // =====================================================================================
    // Utilidades públicas
    // =====================================================================================

    public static int rankColor(int rank, boolean red) {
        if (red) return 0xE53935;
        return switch (Mth.clamp(rank, 0, 5)) {
            case 0 -> 0xBDBDBD;
            case 1 -> 0x55FF55;
            case 2 -> 0x55FFFF;
            case 3 -> 0x5577FF;
            case 4 -> 0xC040FF;
            default -> 0xFFAA00;
        };
    }

    public static boolean isGateLevel(Level level) {
        return level != null && level.dimension().equals(ModDimensions.GATE_REALM_LEVEL);
    }

    public static boolean isAlive(GateEntity e) {
        Gate g = GATES.get(e.getGateId());
        return g != null && !g.closing;
    }

    public static void collapseFx(ServerLevel level, Vec3 p) {
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, p.x, p.y + 1.6, p.z, 120, 0.8, 1.4, 0.8, 0.4);
        level.sendParticles(ParticleTypes.EXPLOSION, p.x, p.y + 1.6, p.z, 3, 0.5, 0.8, 0.5, 0.0);
        level.playSound(null, p.x, p.y, p.z, SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.BLOCKS, 1.4F, 0.6F);
    }

    private static Component rankComp(Gate g) {
        Component r = Component.literal(g.rank.getName()).withStyle(g.rank.getColor(), ChatFormatting.BOLD);
        return g.red ? Component.translatable("tenseicraft.gate.red_name", r) : r;
    }

    private static Component themeComp(Gate g) {
        return Component.translatable("tenseicraft.gate.theme." + g.theme.id);
    }

    // =====================================================================================
    // Creación de portales
    // =====================================================================================

    /** Portal que aparece solo cerca de un jugador. */
    public static boolean spawnNatural(ServerPlayer near) {
        PlayerRpgData data = near.getData(ModAttachments.PLAYER_RPG_DATA);
        int base = data != null ? data.getRank().getIndex() : 0;
        RandomSource rnd = near.getRandom();
        float roll = rnd.nextFloat();
        int r = Mth.clamp(roll < 0.15F ? base - 1 : roll < 0.75F ? base : base + 1, 0, 5);
        boolean red = r >= 2 && rnd.nextFloat() < 0.07F;
        BlockPos pos = findSurface(near.serverLevel(), near.blockPosition(), 60, 140, rnd);
        if (pos == null) return false;
        Gate g = create(near.serverLevel(), pos, AdventurerRank.fromIndex(r), red, null, null, NATURAL_LIFE);
        Component msg = Component.translatable("tenseicraft.gate.natural_spawn", rankComp(g), themeComp(g),
                pos.getX(), pos.getY(), pos.getZ()).withStyle(ChatFormatting.LIGHT_PURPLE);
        for (ServerPlayer p : near.serverLevel().players()) {
            if (p.distanceToSqr(Vec3.atCenterOf(pos)) > 400 * 400) continue;
            p.sendSystemMessage(msg);
            p.playNotifySound(SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.AMBIENT, 0.5F, 1.4F);
            PlayerQuestData qd = p.getData(ModAttachments.PLAYER_QUEST_DATA);
            if (qd != null) {
                qd.setQuestTargetPos(g.markerKey(), pos);
                ModNetworking.syncQuestsToPlayer(p);
            }
        }
        return true;
    }

    /** Portal de contrato del Gremio: aparece cerca de quien acepta y lo comparte con su grupo. */
    public static boolean spawnContract(ServerPlayer owner, Quest quest) {
        BlockPos pos = findSurface(owner.serverLevel(), owner.blockPosition(), 40, 90, owner.getRandom());
        if (pos == null) return false;
        PlayerRpgData data = owner.getData(ModAttachments.PLAYER_RPG_DATA);
        AdventurerRank rank = data != null ? data.getRank() : AdventurerRank.F;
        Gate g = create(owner.serverLevel(), pos, rank, false, quest.id(), owner.getUUID(), CONTRACT_LIFE);
        for (ServerPlayer p : partyOf(owner)) {
            PlayerQuestData qd = p.getData(ModAttachments.PLAYER_QUEST_DATA);
            if (qd == null || !qd.isQuestActive(quest.id())) continue;
            qd.setQuestTargetPos(quest.id(), pos);
            ModNetworking.syncQuestsToPlayer(p);
            p.sendSystemMessage(Component.translatable("tenseicraft.gate.contract_spawn", rankComp(g), themeComp(g),
                    pos.getX(), pos.getY(), pos.getZ(), (int) (CONTRACT_LIFE / 1200L)).withStyle(ChatFormatting.GOLD));
        }
        return true;
    }

    /** Atajo de prueba: abre un portal delante del jugador. */
    public static void spawnTest(ServerPlayer player, int rank, boolean red) {
        Vec3 look = player.getLookAngle();
        BlockPos pos = BlockPos.containing(player.getX() + look.x * 6, player.getY(), player.getZ() + look.z * 6);
        Gate g = create(player.serverLevel(), pos, AdventurerRank.fromIndex(Mth.clamp(rank, 0, 5)), red, null, null, NATURAL_LIFE);
        player.sendSystemMessage(Component.translatable("tenseicraft.gate.natural_spawn", rankComp(g), themeComp(g),
                pos.getX(), pos.getY(), pos.getZ()).withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    /**
     * Solo temas cuyos monstruos no superen el rango del Portal + 1: la Cripta (élite Esqueleto
     * Wither, D) desde E y la Fortaleza (Vindicador D, Bruto C, Devastador B) desde D.
     */
    private static GateTheme themeFor(RandomSource rnd, AdventurerRank rank) {
        int r = rank.getIndex();
        List<GateTheme> pool = new ArrayList<>(List.of(GateTheme.NEST, GateTheme.FROST));
        if (r >= 1) pool.add(GateTheme.CRYPT);
        if (r >= 2) pool.add(GateTheme.FORTRESS);
        return pool.get(rnd.nextInt(pool.size()));
    }

    private static Gate create(ServerLevel level, BlockPos pos, AdventurerRank rank, boolean red,
                               @Nullable String quest, @Nullable UUID owner, long life) {
        String id = UUID.randomUUID().toString().substring(0, 8);
        GateTheme theme = themeFor(level.random, rank);
        long now = level.getServer().overworld().getGameTime();
        Gate g = new Gate(id, level.dimension(), Vec3.atBottomCenterOf(pos), rank, red, theme, now + life, quest, owner);
        GateEntity e = ModEntities.GATE.get().create(level);
        if (e != null) {
            float yaw = level.random.nextFloat() * 360.0F;
            e.moveTo(g.pos.x, g.pos.y, g.pos.z, yaw, 0.0F);
            e.setYRot(yaw);
            e.setup(id, rank.getIndex(), red, false);
            level.addFreshEntity(e);
            g.entityId = e.getUUID();
        }
        GATES.put(id, g);
        level.playSound(null, g.pos.x, g.pos.y, g.pos.z, SoundEvents.END_PORTAL_SPAWN, SoundSource.AMBIENT, 1.2F, red ? 0.6F : 1.0F);
        return g;
    }

    @Nullable
    private static BlockPos findSurface(ServerLevel level, BlockPos around, int min, int max, RandomSource rnd) {
        for (int i = 0; i < 24; i++) {
            double a = rnd.nextDouble() * Math.PI * 2;
            int d = min + rnd.nextInt(Math.max(1, max - min));
            int x = around.getX() + (int) (Math.cos(a) * d);
            int z = around.getZ() + (int) (Math.sin(a) * d);
            level.getChunk(x >> 4, z >> 4);
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos ground = new BlockPos(x, y - 1, z);
            if (y <= level.getMinBuildHeight() + 5) continue;
            if (!level.getFluidState(ground).isEmpty() || !level.getFluidState(ground.above()).isEmpty()) continue;
            if (!level.getBlockState(ground.above(2)).isAir() || !level.getBlockState(ground.above(3)).isAir()) continue;
            return new BlockPos(x, y, z);
        }
        return null;
    }

    // =====================================================================================
    // Entrar / salir
    // =====================================================================================

    public static void onGateUse(ServerPlayer player, GateEntity entity) {
        Gate g = GATES.get(entity.getGateId());
        if (g == null || g.closing) {
            player.displayClientMessage(Component.translatable("tenseicraft.gate.closing").withStyle(ChatFormatting.GRAY), true);
            return;
        }
        if (entity.isExit()) {
            leave(player, g, false);
        } else {
            enter(player, g);
        }
    }

    /** Radio alrededor del portal en el que los compañeros de grupo entran junto al que lo cruza. */
    private static final double PARTY_PULL_RADIUS = 48.0;

    private static void enter(ServerPlayer player, Gate g) {
        ServerLevel origin = player.serverLevel();
        Vec3 from = player.position();
        if (!enterOne(player, g)) return;
        pullCompanions(player, origin, from, PARTY_PULL_RADIUS);
        for (ServerPlayer mate : partyOf(player)) {
            if (mate == player || !mate.isAlive() || mate.isSpectator()) continue;
            if (mate.serverLevel() != origin || mate.position().distanceTo(from) > PARTY_PULL_RADIUS) continue;
            Vec3 mateFrom = mate.position();
            if (enterOne(mate, g)) {
                mate.sendSystemMessage(Component.translatable("tenseicraft.gate.party_pulled", player.getDisplayName())
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
                pullCompanions(mate, origin, mateFrom, PARTY_PULL_RADIUS);
            }
        }
    }

    /**
     * Lleva a los aventureros contratados por {@code owner} (en modo seguir) desde {@code fromLevel}
     * hasta la posición actual del dueño, aunque sea en otra dimensión.
     */
    private static void pullCompanions(ServerPlayer owner, ServerLevel fromLevel, Vec3 fromPos, double radius) {
        AABB box = new AABB(fromPos, fromPos).inflate(radius, 24.0, radius);
        List<AdventurerNpcEntity> list = fromLevel.getEntitiesOfClass(AdventurerNpcEntity.class, box,
                a -> a.isAlive() && a.isHiredBy(owner) && !a.isStaying()
                        && a.getStance() == com.pablo.tenseicraft.entities.CompanionStance.FOLLOW);
        for (AdventurerNpcEntity adv : list) {
            moveCompanion(adv, owner.serverLevel(), owner.position(), owner.getYRot());
        }
    }

    private static void moveCompanion(AdventurerNpcEntity adv, ServerLevel to, Vec3 dest, float yRot) {
        adv.stopRiding();
        adv.getNavigation().stop();
        adv.setTarget(null);
        adv.fallDistance = 0.0F;
        adv.teleportTo(to, dest.x, dest.y, dest.z, Set.of(), yRot, 0.0F);
    }

    /** Al cerrarse una instancia, los contratados que sigan dentro vuelven con su dueño (o al portal). */
    private static void rescueCompanion(MinecraftServer server, AdventurerNpcEntity adv, Gate g) {
        java.util.UUID ownerId = adv.getHiringPlayerUUID();
        ServerPlayer owner = ownerId != null ? server.getPlayerList().getPlayer(ownerId) : null;
        if (owner != null && !ModDimensions.GATE_REALM_LEVEL.equals(owner.level().dimension())) {
            moveCompanion(adv, owner.serverLevel(), owner.position(), owner.getYRot());
            return;
        }
        ServerLevel world = server.getLevel(g.dim);
        if (world != null) {
            moveCompanion(adv, world, g.pos.add(1.5, 0.0, 1.5), 0.0F);
        } else {
            adv.discard();
        }
    }

    private static boolean enterOne(ServerPlayer player, Gate g) {
        if (g.inst != null && g.inst.clearedAt >= 0) {
            player.displayClientMessage(Component.translatable("tenseicraft.gate.closing").withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        int pr = data != null ? data.getRank().getIndex() : 0;
        if (!player.isCreative() && pr + 1 < g.rank.getIndex()) {
            player.sendSystemMessage(Component.translatable("tenseicraft.gate.rank_too_low", rankComp(g),
                    AdventurerRank.fromIndex(g.rank.getIndex() - 1).getName()).withStyle(ChatFormatting.RED));
            return false;
        }
        ServerLevel realm = player.server.getLevel(ModDimensions.GATE_REALM_LEVEL);
        if (realm == null) return false;
        if (g.inst == null) {
            int slot = allocateSlot();
            if (slot < 0) {
                player.sendSystemMessage(Component.translatable("tenseicraft.gate.busy").withStyle(ChatFormatting.RED));
                return false;
            }
            g.inst = new Instance(slot);
            build(realm, g);
        }
        CompoundTag ret = new CompoundTag();
        ret.putString("Dim", player.level().dimension().location().toString());
        ret.putDouble("X", player.getX());
        ret.putDouble("Y", player.getY());
        ret.putDouble("Z", player.getZ());
        ret.putString("Gate", g.id);
        player.getPersistentData().put(TAG_RETURN, ret);
        g.inst.returns.put(player.getUUID(), ret);
        g.inst.participants.add(player.getUUID());

        Vec3 s = g.inst.spawn();
        player.teleportTo(realm, s.x, s.y, s.z, Set.of(), -90.0F, 0.0F);
        realm.playSound(null, s.x, s.y, s.z, SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 0.4F, 1.3F);
        title(player, Component.translatable("tenseicraft.gate.title", rankComp(g)),
                Component.translatable("tenseicraft.gate.subtitle", themeComp(g)));
        if (g.red) {
            player.sendSystemMessage(Component.translatable("tenseicraft.gate.red_warning").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
        }
        CompoundTag loot = lootTag(player);
        if (loot != null && g.id.equals(loot.getString("Gate"))) {
            player.sendSystemMessage(Component.translatable("tenseicraft.gate.loot_inside",
                    loot.getInt("X"), loot.getInt("Y"), loot.getInt("Z")).withStyle(ChatFormatting.YELLOW));
        }
        return true;
    }

    private static void leave(ServerPlayer player, Gate g, boolean forced) {
        if (!forced && g.red && (g.inst == null || g.inst.clearedAt < 0) && !player.isCreative()) {
            player.displayClientMessage(Component.translatable("tenseicraft.gate.red_locked").withStyle(ChatFormatting.DARK_RED), true);
            return;
        }
        CompoundTag ret = g.inst != null ? g.inst.returns.remove(player.getUUID()) : null;
        if (ret == null) ret = player.getPersistentData().getCompound(TAG_RETURN);
        ServerLevel fromLevel = player.serverLevel();
        Vec3 fromPos = player.position();
        sendBack(player, ret);
        if (fromLevel != player.serverLevel()) {
            pullCompanions(player, fromLevel, fromPos, 96.0);
        }
    }

    private static void sendBack(ServerPlayer player, @Nullable CompoundTag ret) {
        MinecraftServer server = player.server;
        ServerLevel target = null;
        if (ret != null && ret.contains("Dim")) {
            ResourceLocation loc = ResourceLocation.tryParse(ret.getString("Dim"));
            if (loc != null) {
                target = server.getLevel(ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, loc));
            }
        }
        player.getPersistentData().remove(TAG_RETURN);
        if (target == null || ModDimensions.GATE_REALM_LEVEL.equals(target.dimension())) {
            ServerLevel ow = server.overworld();
            BlockPos sp = ow.getSharedSpawnPos();
            int y = ow.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sp.getX(), sp.getZ());
            player.teleportTo(ow, sp.getX() + 0.5, y, sp.getZ() + 0.5, Set.of(), player.getYRot(), 0.0F);
            return;
        }
        player.teleportTo(target, ret.getDouble("X"), ret.getDouble("Y"), ret.getDouble("Z"), Set.of(), player.getYRot(), 0.0F);
    }

    private static int allocateSlot() {
        for (int i = 0; i < MAX_SLOTS; i++) {
            if (!USED_SLOTS.contains(i)) {
                USED_SLOTS.add(i);
                return i;
            }
        }
        return -1;
    }

    // =====================================================================================
    // Construcción de la instancia
    // =====================================================================================

    /**
     * Mazmorra en rejilla: un camino principal que serpentea hasta el jefe y, colgando de él, desvíos opcionales
     * (salas sueltas, cadenas de salas y cruces). Todo crece con el rango:
     * <pre>
     * Rango   salas del camino   desvíos   profundidad   salas (radio)
     *   F          3 + 2           0-1          1           8
     *   E          4 + 2            1           1           8
     *   D          5 + 2           1-2          2           9
     *   C          6 + 2           2-3          2           9
     *   B          7 + 2           3-4          3          10
     *   A          8 + 2           4-5          3          10
     * </pre>
     * Un Portal Rojo suma una sala y un desvío. Al despejar una sala se abren todas sus salidas; el jefe
     * solo exige el camino principal, los desvíos guardan cofres extra.
     */
    private static void build(ServerLevel lvl, Gate g) {
        Instance inst = g.inst;
        RandomSource rnd = lvl.random;
        int r = g.rank.getIndex();
        int middle = 3 + r + (g.red ? 1 : 0);
        int branches = (r == 0 ? rnd.nextInt(2) : r == 1 ? 1 : r - 1 + rnd.nextInt(2)) + (g.red ? 1 : 0);
        int maxDepth = r <= 1 ? 1 : r <= 3 ? 2 : 3;

        int combatRadius = 8 + r / 2;
        int bossRadius = 12 + r / 2;
        int combatHeight = 7 + r / 3;
        int bossHeight = 10 + r / 3;

        Map<Long, Integer> occupied = new HashMap<>();

        // 1. Camino principal: avanza hacia el este y a veces gira al norte o al sur, sin pisarse
        List<RoomType> types = new ArrayList<>();
        types.add(RoomType.START);
        for (int i = 0; i < middle; i++) types.add(RoomType.COMBAT);
        types.set(middle, RoomType.TREASURE);
        if (middle >= 4) types.set(2 + rnd.nextInt(middle - 3), RoomType.TRAP);
        types.add(RoomType.BOSS);

        int gx = 0;
        int gz = 0;
        int sideSteps = 0;
        for (int i = 0; i < types.size(); i++) {
            RoomType t = types.get(i);
            if (i > 0) {
                Dir step = Dir.E;
                boolean mayTurn = t != RoomType.BOSS && i > 1 && sideSteps < 2;
                if (mayTurn && rnd.nextFloat() < 0.45F) {
                    Dir side = rnd.nextBoolean() ? Dir.S : Dir.N;
                    if (Math.abs(gz + side.dz) > 3 || occupied.containsKey(cellKey(gx, gz + side.dz))) side = side.opposite();
                    if (Math.abs(gz + side.dz) <= 3 && !occupied.containsKey(cellKey(gx, gz + side.dz))) step = side;
                }
                sideSteps = step == Dir.E ? 0 : sideSteps + 1;
                gx += step.dx;
                gz += step.dz;
                Room prev = inst.rooms.get(i - 1);
                prev.exits.add(step);
            }
            int radius = t == RoomType.BOSS ? bossRadius : t == RoomType.START ? 5 : combatRadius;
            int height = t == RoomType.BOSS ? bossHeight : t == RoomType.START ? 7 : combatHeight;
            Room room = new Room(t, gx, gz, inst.baseX, radius, height, false);
            room.maxWaves = t == RoomType.COMBAT ? (r >= 4 ? 3 : 2) : 1;
            if (i > 0) {
                room.parent = i - 1;
                Room prev = inst.rooms.get(i - 1);
                room.entry = prev.exits.get(prev.exits.size() - 1).opposite();
            }
            occupied.put(cellKey(gx, gz), inst.rooms.size());
            inst.rooms.add(room);
        }
        int mainCount = inst.rooms.size();

        // 2. Desvíos: salen de una sala intermedia del camino (nunca de la inicial ni del jefe)
        for (int b = 0; b < branches; b++) {
            for (int attempt = 0; attempt < 12; attempt++) {
                int from = 1 + rnd.nextInt(Math.max(1, mainCount - 2));
                if (inst.rooms.get(from).type == RoomType.BOSS) continue;
                // Desde C, algunos desvíos empiezan en un cruce del que salen dos ramas
                boolean crossroads = r >= 3 && rnd.nextFloat() < 0.4F;
                int depth = 1 + rnd.nextInt(maxDepth);
                if (growBranch(inst, occupied, from, depth, crossroads, combatRadius, combatHeight, r, rnd)) break;
            }
        }

        // 3. Construcción: salas, pasillos y puertas
        inst.minX = Integer.MAX_VALUE;
        inst.maxX = Integer.MIN_VALUE;
        inst.minZ = Integer.MAX_VALUE;
        inst.maxZ = Integer.MIN_VALUE;
        for (Room room : inst.rooms) {
            inst.minX = Math.min(inst.minX, room.wall(Dir.W));
            inst.maxX = Math.max(inst.maxX, room.wall(Dir.E));
            inst.minZ = Math.min(inst.minZ, room.wall(Dir.N));
            inst.maxZ = Math.max(inst.maxZ, room.wall(Dir.S));
        }
        for (Room room : inst.rooms) {
            buildRoom(lvl, g.theme, room, rnd);
            for (Dir d : room.exits) {
                Room next = neighbour(inst, occupied, room, d);
                if (next != null) buildCorridor(lvl, g.theme, room, next, d);
            }
        }
        for (Room room : inst.rooms) {
            if (room.entry != null) setDoor(lvl, room, room.entry, false, false);
            boolean open = room.type == RoomType.START || room.type == RoomType.HALL;
            for (Dir d : room.exits) setDoor(lvl, room, d, !open, false);
            if (open) {
                room.state = RoomState.CLEARED;
                if (room.bonusChest) placeChest(lvl, room.center(), g, false); // cruce sin salida
            }
        }
        // Restos de una instancia anterior en este hueco
        for (Entity e : lvl.getEntities((Entity) null, inst.bounds(), e -> !(e instanceof Player))) {
            e.discard();
        }

        // Portal de salida en la sala inicial, de espaldas a la primera puerta
        Room start = inst.rooms.get(0);
        Dir ahead = start.exits.isEmpty() ? Dir.E : start.exits.get(0);
        GateEntity exit = ModEntities.GATE.get().create(lvl);
        if (exit != null) {
            double ex = start.cx + 0.5 - ahead.dx * (start.radius - 2);
            double ez = start.cz + 0.5 - ahead.dz * (start.radius - 2);
            float yaw = ahead == Dir.E ? 90.0F : ahead == Dir.W ? -90.0F : ahead == Dir.S ? 180.0F : 0.0F;
            exit.moveTo(ex, FLOOR_Y + 1, ez, yaw, 0.0F);
            exit.setYRot(yaw);
            exit.setup(g.id, r, g.red, true);
            lvl.addFreshEntity(exit);
            inst.exitEntity = exit.getUUID();
        }
    }

    private static long cellKey(int gx, int gz) {
        return ((long) gx << 32) ^ (gz & 0xFFFFFFFFL);
    }

    @Nullable
    private static Room neighbour(Instance inst, Map<Long, Integer> occupied, Room room, Dir d) {
        Integer idx = occupied.get(cellKey(room.gx + d.dx, room.gz + d.dz));
        return idx != null ? inst.rooms.get(idx) : null;
    }

    /**
     * Cuelga un desvío de la sala {@code from}: una cadena de {@code depth} salas. Con {@code crossroads}, la primera
     * es un cruce vacío del que salen dos ramas. Las hojas son tesoros o combates con cofre.
     */
    private static boolean growBranch(Instance inst, Map<Long, Integer> occupied, int from, int depth, boolean crossroads,
                                      int radius, int height, int r, RandomSource rnd) {
        Room parent = inst.rooms.get(from);
        Dir d = freeSide(occupied, parent, rnd);
        if (d == null) return false;
        if (crossroads) {
            Room hall = addBranchRoom(inst, occupied, from, d, RoomType.HALL, 5, 7);
            int hallIdx = inst.rooms.size() - 1;
            int arms = 0;
            for (int i = 0; i < 2; i++) {
                Dir arm = freeSide(occupied, hall, rnd);
                if (arm == null) break;
                addChain(inst, occupied, hallIdx, arm, Math.max(1, depth - 1), radius, height, r, rnd);
                arms++;
            }
            if (arms == 0) hall.bonusChest = true; // cruce sin salida: al menos un cofre
            return true;
        }
        addChain(inst, occupied, from, d, depth, radius, height, r, rnd);
        return true;
    }

    private static void addChain(Instance inst, Map<Long, Integer> occupied, int from, Dir first, int depth,
                                 int radius, int height, int r, RandomSource rnd) {
        int cur = from;
        Dir d = first;
        for (int i = 0; i < depth && d != null; i++) {
            boolean leaf = i == depth - 1;
            RoomType type = leaf && rnd.nextFloat() < 0.5F ? RoomType.TREASURE : RoomType.COMBAT;
            Room room = addBranchRoom(inst, occupied, cur, d, type, radius - 1, height);
            room.maxWaves = type == RoomType.COMBAT ? (r >= 3 ? 2 : 1) : 1;
            if (leaf && type == RoomType.COMBAT) room.bonusChest = true;
            cur = inst.rooms.size() - 1;
            if (!leaf) {
                d = freeSide(occupied, room, rnd);
                if (d == null) room.bonusChest = true; // la cadena se cortó: esta pasa a ser la hoja
            }
        }
    }

    private static Room addBranchRoom(Instance inst, Map<Long, Integer> occupied, int from, Dir d, RoomType type,
                                      int radius, int height) {
        Room parent = inst.rooms.get(from);
        Room room = new Room(type, parent.gx + d.dx, parent.gz + d.dz, inst.baseX, radius, height, true);
        room.parent = from;
        room.entry = d.opposite();
        parent.exits.add(d);
        occupied.put(cellKey(room.gx, room.gz), inst.rooms.size());
        inst.rooms.add(room);
        return room;
    }

    /** Lado libre de una sala para colgar algo nuevo (sin salirse de la zona de la instancia). */
    @Nullable
    private static Dir freeSide(Map<Long, Integer> occupied, Room room, RandomSource rnd) {
        List<Dir> dirs = new ArrayList<>(List.of(Dir.values()));
        java.util.Collections.shuffle(dirs, new java.util.Random(rnd.nextLong()));
        for (Dir d : dirs) {
            int nx = room.gx + d.dx;
            int nz = room.gz + d.dz;
            if (nx < -2 || nx > 14 || Math.abs(nz) > 6) continue;
            if (!occupied.containsKey(cellKey(nx, nz))) return d;
        }
        return null;
    }

    private static void buildRoom(ServerLevel lvl, GateTheme th, Room room, RandomSource rnd) {
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState light = Blocks.LIGHT.defaultBlockState();
        int top = FLOOR_Y + room.height + 1;
        int rr = room.radius + 1;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = room.cx - rr; x <= room.cx + rr; x++) {
            for (int z = room.cz - rr; z <= room.cz + rr; z++) {
                boolean edge = Math.abs(x - room.cx) == rr || Math.abs(z - room.cz) == rr;
                for (int y = FLOOR_Y - 1; y <= top; y++) {
                    BlockState st;
                    if (y == FLOOR_Y - 1) st = th.wall.defaultBlockState();
                    else if (y == FLOOR_Y) st = ((x + z) % 3 == 0 || rnd.nextInt(6) == 0 ? th.floorAlt : th.floor).defaultBlockState();
                    else if (y == top || edge) st = th.wall.defaultBlockState();
                    else if (y == top - 1 && (x - room.cx) % 5 == 0 && (z - room.cz) % 5 == 0) st = light;
                    else st = air;
                    lvl.setBlock(m.set(x, y, z), st, 2);
                }
            }
        }
        // Columnas en las esquinas interiores
        int pr = room.radius - 2;
        if (room.type != RoomType.START && room.type != RoomType.HALL) {
            for (int sx : new int[]{-1, 1}) {
                for (int sz : new int[]{-1, 1}) {
                    int x = room.cx + sx * pr;
                    int z = room.cz + sz * pr;
                    for (int y = FLOOR_Y + 1; y < top; y++) lvl.setBlock(new BlockPos(x, y, z), th.pillar.defaultBlockState(), 2);
                    lvl.setBlock(new BlockPos(x + sx * -1, FLOOR_Y + 1, z), th.lamp.defaultBlockState(), 2);
                }
            }
        } else {
            lvl.setBlock(new BlockPos(room.cx + room.radius - 1, FLOOR_Y + 1, room.cz + room.radius - 1), th.lamp.defaultBlockState(), 2);
            lvl.setBlock(new BlockPos(room.cx - room.radius + 1, FLOOR_Y + 1, room.cz - room.radius + 1), th.lamp.defaultBlockState(), 2);
        }
    }

    /** Pasillo de 3 de ancho entre dos salas vecinas de la rejilla. */
    private static void buildCorridor(ServerLevel lvl, GateTheme th, Room from, Room to, Dir d) {
        int a = from.wall(d) + (d.dx + d.dz);
        int b = to.wall(d.opposite()) - (d.dx + d.dz);
        int lo = Math.min(a, b);
        int hi = Math.max(a, b);
        boolean alongX = d.dx != 0;
        int fixed = alongX ? from.cz : from.cx;
        int mid = (lo + hi) / 2;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int t = lo; t <= hi; t++) {
            for (int w = -2; w <= 2; w++) {
                for (int y = FLOOR_Y - 1; y <= FLOOR_Y + 4; y++) {
                    BlockState st;
                    if (y <= FLOOR_Y) st = (y == FLOOR_Y ? th.floor : th.wall).defaultBlockState();
                    else if (y == FLOOR_Y + 4 || Math.abs(w) == 2) st = th.wall.defaultBlockState();
                    else if (y == FLOOR_Y + 3 && w == 0 && (t - mid) % 6 == 0) st = Blocks.LIGHT.defaultBlockState();
                    else st = Blocks.AIR.defaultBlockState();
                    if (alongX) m.set(t, y, fixed + w);
                    else m.set(fixed + w, y, t);
                    lvl.setBlock(m, st, 2);
                }
            }
        }
    }

    /** Abre o cierra (con barrotes) el hueco de 3x3 del muro de una sala en ese lado. */
    private static void setDoor(ServerLevel lvl, Room room, Dir d, boolean closed, boolean fx) {
        BlockState st = closed ? Blocks.IRON_BARS.defaultBlockState() : Blocks.AIR.defaultBlockState();
        int w = room.wall(d);
        boolean alongX = d.dx != 0;
        for (int i = -1; i <= 1; i++) {
            for (int y = FLOOR_Y + 1; y <= FLOOR_Y + 3; y++) {
                BlockPos pos = alongX ? new BlockPos(w, y, room.cz + i) : new BlockPos(room.cx + i, y, w);
                lvl.setBlock(pos, st, 3);
            }
        }
        if (!closed && fx) {
            double x = alongX ? w + 0.5 : room.cx + 0.5;
            double z = alongX ? room.cz + 0.5 : w + 0.5;
            lvl.playSound(null, x, FLOOR_Y + 2, z, SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 1.2F, 0.7F);
            lvl.sendParticles(ParticleTypes.CLOUD, x, FLOOR_Y + 2, z, 20, alongX ? 0.2 : 1.0, 0.8, alongX ? 1.0 : 0.2, 0.02);
        }
    }

    // =====================================================================================
    // Tick
    // =====================================================================================

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        long now = server.overworld().getGameTime();
        if (now % 10 != 0) return;

        scheduleNatural(server, now);

        ServerLevel realm = server.getLevel(ModDimensions.GATE_REALM_LEVEL);
        Iterator<Gate> it = new ArrayList<>(GATES.values()).iterator();
        while (it.hasNext()) {
            Gate g = it.next();
            if (g.closing) continue;
            if (g.inst != null && g.inst.clearedAt >= 0) {
                if (now - g.inst.clearedAt >= LOOT_WINDOW) close(server, g, true);
                continue;
            }
            if (now >= g.expiresAt) {
                close(server, g, false);
                continue;
            }
            if (g.inst != null && realm != null) tickInstance(server, realm, g, now);
        }

        if (now % 100 == 0) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) settleLoot(p);
        }
    }

    private static void scheduleNatural(MinecraftServer server, long now) {
        if (nextNaturalAt < 0) {
            nextNaturalAt = now + 36_000L + server.overworld().random.nextInt(12_000);
            return;
        }
        if (now < nextNaturalAt) return;
        nextNaturalAt = now + 36_000L + server.overworld().random.nextInt(12_000);
        long natural = GATES.values().stream().filter(g -> g.contractQuest == null && !g.closing).count();
        if (natural >= MAX_NATURAL) return;
        List<ServerPlayer> candidates = new ArrayList<>();
        for (ServerPlayer p : server.overworld().players()) {
            PlayerRpgData d = p.getData(ModAttachments.PLAYER_RPG_DATA);
            if (!p.isSpectator() && d != null && d.hasDivineBlessingUnlocked()) candidates.add(p);
        }
        if (candidates.isEmpty()) return;
        spawnNatural(candidates.get(server.overworld().random.nextInt(candidates.size())));
    }

    private static void tickInstance(MinecraftServer server, ServerLevel lvl, Gate g, long now) {
        Instance inst = g.inst;
        List<ServerPlayer> inside = playersInside(lvl, inst);

        // Restos de los caídos: columna de almas y recuperación al acercarse
        for (ServerPlayer p : inside) {
            CompoundTag loot = lootTag(p);
            if (loot == null || !g.id.equals(loot.getString("Gate"))) continue;
            Vec3 lp = new Vec3(loot.getInt("X") + 0.5, loot.getInt("Y"), loot.getInt("Z") + 0.5);
            lvl.sendParticles(ParticleTypes.SOUL, lp.x, lp.y + 1.0, lp.z, 4, 0.2, 1.2, 0.2, 0.01);
            if (p.position().distanceToSqr(lp) < 6.5) restoreLoot(p, loot, true);
        }

        if (inst.bar != null) {
            for (ServerPlayer p : new ArrayList<>(inst.bar.getPlayers())) {
                if (!inside.contains(p)) inst.bar.removePlayer(p);
            }
        }
        if (inside.isEmpty()) return;

        // Varias salas pueden estar activas a la vez si el grupo se separa por los desvíos
        for (Room room : new ArrayList<>(inst.rooms)) {
            if (room.state == RoomState.CLEARED) continue;
            if (inst.clearedAt >= 0) break;
            tickRoom(lvl, g, room, inside, now);
        }
    }

    private static void tickRoom(ServerLevel lvl, Gate g, Room room, List<ServerPlayer> inside, long now) {
        List<ServerPlayer> inRoom = new ArrayList<>();
        for (ServerPlayer p : inside) if (room.contains(p.position())) inRoom.add(p);

        if (room.state == RoomState.IDLE) {
            if (inRoom.isEmpty()) return;
            room.state = RoomState.ACTIVE;
            activate(lvl, g, room, inRoom, now);
            return;
        }

        room.mobs.removeIf(id -> {
            Entity e = lvl.getEntity(id);
            return !(e instanceof LivingEntity le) || !le.isAlive();
        });
        retarget(lvl, g, room, inside);

        switch (room.type) {
            case COMBAT -> {
                if (room.mobs.isEmpty()) {
                    if (room.wave < room.maxWaves) {
                        if (room.nextWaveAt == 0) {
                            room.nextWaveAt = now + 40;
                            actionbar(inside, Component.translatable("tenseicraft.gate.next_wave", room.wave + 1, room.maxWaves));
                        } else if (now >= room.nextWaveAt) {
                            room.nextWaveAt = 0;
                            spawnWave(lvl, g, room, inside);
                        }
                    } else {
                        clearRoom(lvl, g, room, inside);
                    }
                }
            }
            case TRAP -> {
                if (now < room.trapEndsAt) {
                    if (now >= room.nextHazardAt && !inRoom.isEmpty()) {
                        room.nextHazardAt = now + 30;
                        ServerPlayer t = inRoom.get(lvl.random.nextInt(inRoom.size()));
                        DivinePowers.telegraph(lvl, t.position(), 2.5, 25, g.theme.hazard,
                                (float) GuildScaling.rankBaseDamage(g.rank), null);
                    }
                    if (now % 40 == 0) {
                        int left = (int) ((room.trapEndsAt - now) / 20);
                        actionbar(inside, Component.translatable("tenseicraft.gate.trap_timer", left));
                    }
                } else if (room.mobs.isEmpty()) {
                    clearRoom(lvl, g, room, inside);
                }
            }
            case TREASURE -> {
                if (room.mobs.isEmpty()) {
                    placeChest(lvl, room.center(), g, false);
                    clearRoom(lvl, g, room, inside);
                }
            }
            case BOSS -> tickBoss(lvl, g, room, inside, inRoom, now);
            default -> { }
        }
    }

    private static void activate(ServerLevel lvl, Gate g, Room room, List<ServerPlayer> inRoom, long now) {
        List<ServerPlayer> all = playersInside(lvl, g.inst);
        switch (room.type) {
            case COMBAT -> spawnWave(lvl, g, room, all);
            case TRAP -> {
                room.trapEndsAt = now + 400;
                room.nextHazardAt = now + 20;
                title(inRoom, Component.translatable("tenseicraft.gate.trap_title").withStyle(ChatFormatting.RED),
                        Component.translatable("tenseicraft.gate.trap_sub"));
                for (int i = 0; i < 3; i++) spawnMob(lvl, g, room, pick(lvl, g), all, Role.TRASH, null);
            }
            case TREASURE -> {
                title(inRoom, Component.translatable("tenseicraft.gate.treasure_title").withStyle(ChatFormatting.GOLD),
                        Component.translatable("tenseicraft.gate.treasure_sub"));
                spawnMob(lvl, g, room, g.theme.elite, all, Role.ELITE, Component.translatable("tenseicraft.gate.elite." + g.theme.id));
                spawnMob(lvl, g, room, pick(lvl, g), all, Role.TRASH, null);
                spawnMob(lvl, g, room, pick(lvl, g), all, Role.TRASH, null);
            }
            case BOSS -> startBoss(lvl, g, room, all);
            default -> { }
        }
    }

    private static EntityType<?> pick(ServerLevel lvl, Gate g) {
        return g.theme.mobs.get(lvl.random.nextInt(g.theme.mobs.size()));
    }

    private static void spawnWave(ServerLevel lvl, Gate g, Room room, List<ServerPlayer> players) {
        room.wave++;
        int r = g.rank.getIndex();
        int count = Math.min(10, 3 + r / 2 + Math.max(0, players.size() - 1) * 2 + (g.red ? 2 : 0));
        for (int i = 0; i < count; i++) spawnMob(lvl, g, room, pick(lvl, g), players, Role.TRASH, null);
        actionbar(players, Component.translatable("tenseicraft.gate.wave", room.wave, room.maxWaves).withStyle(ChatFormatting.RED));
        lvl.playSound(null, room.cx, FLOOR_Y + 2, room.cz, SoundEvents.ZOMBIE_VILLAGER_CONVERTED, SoundSource.HOSTILE, 0.8F, 0.6F);
    }

    /**
     * Papel del monstruo en la mazmorra. Rango = rango del Portal + desfase:
     * normales y refuerzos al mismo rango o +1, élite +1, jefe +2 (el reto de la mazmorra).
     * hp/dmg multiplican los valores objetivo del rango (los mismos que usan los mobs del mundo).
     */
    private enum Role {
        TRASH(0, 0.85, 0.9),
        ADD(0, 0.7, 0.85),
        ELITE(1, 1.2, 1.0),
        BOSS(2, 1.6, 1.1);

        final int offset;
        final double hp;
        final double dmg;

        Role(int offset, double hp, double dmg) {
            this.offset = offset;
            this.hp = hp;
            this.dmg = dmg;
        }
    }

    @Nullable
    private static Mob spawnMob(ServerLevel lvl, Gate g, Room room, EntityType<?> type, List<ServerPlayer> players,
                                Role role, @Nullable Component name) {
        if (players.isEmpty()) return null;
        Entity raw = type.create(lvl);
        if (!(raw instanceof Mob mob)) {
            if (raw != null) raw.discard();
            return null;
        }
        RandomSource rnd = lvl.random;
        double x = room.cx + 0.5 + (rnd.nextDouble() * 2 - 1) * (room.radius - 3);
        double z = room.cz + 0.5 + (rnd.nextDouble() * 2 - 1) * (room.radius - 3);
        mob.moveTo(x, FLOOR_Y + 1, z, rnd.nextFloat() * 360.0F, 0.0F);
        var weapon = GateTheme.weaponFor(type);
        if (weapon != null) {
            mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(weapon));
            mob.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
        }
        mob.setPersistenceRequired();
        mob.addTag(TAG_MOB);
        mob.addTag(DivinePowers.TAG_FOE);
        lvl.addFreshEntity(mob);

        ServerPlayer ref = players.get(rnd.nextInt(players.size()));
        applyGateStats(mob, g, role, players.size(), rnd);
        if (name != null) {
            mob.setCustomName(name);
            mob.setCustomNameVisible(true);
        }
        aggro(mob, ref);
        room.mobs.add(mob.getUUID());
        return mob;
    }

    private static void applyGateStats(Mob mob, Gate g, Role role, int partySize, RandomSource rnd) {
        int offset = role.offset;
        if (role == Role.TRASH || role == Role.ADD) {
            // Uno de cada cuatro sube un rango (uno de cada dos en un Portal Rojo)
            if (rnd.nextFloat() < (g.red ? 0.5F : 0.25F)) offset = 1;
        }
        ThreatLevel threat = ThreatLevel.values()[Math.min(ThreatLevel.CALAMITY.ordinal(), g.rank.getIndex() + offset)];

        // Los normales ya escalan en número con el grupo; élite y jefe ganan vida por miembro
        double partyMul = (role == Role.ELITE || role == Role.BOSS) ? 1.0 + 0.35 * Math.max(0, partySize - 1) : 1.0;
        double redMul = g.red ? 1.15 : 1.0;

        // Vida base: el x3 global de MobRankEvents se suma encima, igual que en los mobs del mundo
        AttributeInstance hp = mob.getAttribute(Attributes.MAX_HEALTH);
        if (hp != null) {
            hp.setBaseValue(Math.max(4.0, Math.round(threat.getTargetHp() * role.hp * partyMul * redMul)));
            mob.setHealth(mob.getMaxHealth());
        }
        GuildScaling.setTrueAttackDamage(mob, threat.getTargetDamage() * role.dmg * (g.red ? 1.1 : 1.0));
        AttributeInstance armor = mob.getAttribute(Attributes.ARMOR);
        if (armor != null) armor.setBaseValue(Math.max(armor.getBaseValue(), threat.getTargetArmor() * 0.8));
        AttributeInstance tough = mob.getAttribute(Attributes.ARMOR_TOUGHNESS);
        if (tough != null) tough.setBaseValue(Math.max(tough.getBaseValue(), threat.getTargetToughness() * 0.8));
        if (role == Role.BOSS || role == Role.ELITE) {
            AttributeInstance kb = mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
            if (kb != null) kb.setBaseValue(Math.max(kb.getBaseValue(), threat.getTargetKbResistance()));
        }
        ThreatLevel.fixThreat(mob, threat);
    }

    private static void aggro(Mob mob, ServerPlayer target) {
        mob.setTarget(target);
        if (mob instanceof NeutralMob neutral) {
            neutral.setPersistentAngerTarget(target.getUUID());
            neutral.startPersistentAngerTimer();
        }
    }

    private static void retarget(ServerLevel lvl, Gate g, Room room, List<ServerPlayer> inside) {
        if (inside.isEmpty()) return;
        long now = lvl.getGameTime();
        for (UUID id : room.mobs) {
            if (!(lvl.getEntity(id) instanceof Mob mob)) continue;
            LivingEntity t = mob.getTarget();
            if (t instanceof ServerPlayer sp && sp.isAlive() && inside.contains(sp)) continue;
            // Provocado por un tanque, o peleando con un compañero del grupo dentro de la mazmorra: se respeta
            if (mob.getPersistentData().getLong(SendaEffects.TAG_TAUNT_UNTIL) > now) continue;
            if (t != null && t.isAlive() && !(t instanceof Player) && g.inst.contains(t.position())
                    && (t instanceof AdventurerNpcEntity || CompanionTactics.ownerOf(t) != null)) continue;
            ServerPlayer nearest = null;
            double best = Double.MAX_VALUE;
            for (ServerPlayer p : inside) {
                double d = p.distanceToSqr(mob);
                if (d < best) {
                    best = d;
                    nearest = p;
                }
            }
            if (nearest != null) aggro(mob, nearest);
        }
    }

    private static void clearRoom(ServerLevel lvl, Gate g, Room room, List<ServerPlayer> inside) {
        room.state = RoomState.CLEARED;
        for (Dir d : room.exits) setDoor(lvl, room, d, false, true);
        if (room.bonusChest) placeChest(lvl, room.center(), g, false);
        actionbar(inside, Component.translatable("tenseicraft.gate.room_cleared").withStyle(ChatFormatting.GREEN));
        for (ServerPlayer p : inside) p.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6F, 1.6F);
    }

    // =====================================================================================
    // Jefe
    // =====================================================================================

    private static void startBoss(ServerLevel lvl, Gate g, Room room, List<ServerPlayer> players) {
        Component name = Component.translatable("tenseicraft.gate.boss." + g.theme.id);
        Mob boss = spawnMob(lvl, g, room, g.theme.boss, players, Role.BOSS,
                name.copy().withStyle(g.red ? ChatFormatting.DARK_RED : ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
        if (boss == null) {
            clearGate(lvl, g, players);
            return;
        }
        boss.moveTo(room.cx + 0.5, FLOOR_Y + 1, room.cz + 0.5);
        AttributeInstance scale = boss.getAttribute(Attributes.SCALE);
        if (scale != null) scale.setBaseValue(g.theme.bossScale);
        boss.setCustomNameVisible(false);
        g.inst.bossId = boss.getUUID();
        g.inst.bar = new ServerBossEvent(name, g.red ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.PURPLE,
                BossEvent.BossBarOverlay.NOTCHED_10);
        for (ServerPlayer p : players) g.inst.bar.addPlayer(p);
        title(players, name.copy().withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD),
                Component.translatable("tenseicraft.gate.boss_sub"));
        lvl.playSound(null, room.cx, FLOOR_Y + 2, room.cz, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 0.8F, 0.8F);
    }

    private static void tickBoss(ServerLevel lvl, Gate g, Room room, List<ServerPlayer> inside, List<ServerPlayer> inRoom, long now) {
        Instance inst = g.inst;
        Entity e = inst.bossId != null ? lvl.getEntity(inst.bossId) : null;
        if (!(e instanceof LivingEntity boss) || !boss.isAlive()) {
            clearGate(lvl, g, inside);
            return;
        }
        if (inst.bar != null) {
            inst.bar.setProgress(Mth.clamp(boss.getHealth() / boss.getMaxHealth(), 0.0F, 1.0F));
            for (ServerPlayer p : inside) if (!inst.bar.getPlayers().contains(p)) inst.bar.addPlayer(p);
        }
        float frac = boss.getHealth() / boss.getMaxHealth();
        int phase = frac <= 0.33F ? 2 : frac <= 0.66F ? 1 : 0;
        if (phase > inst.bossPhase) {
            inst.bossPhase = phase;
            int adds = 2 + g.rank.getIndex() / 2;
            for (int i = 0; i < adds; i++) spawnMob(lvl, g, room, pick(lvl, g), inside, Role.ADD, null);
            boss.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 20 * 60, phase - 1));
            if (phase >= 2) boss.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 20 * 60, 0));
            actionbar(inside, Component.translatable("tenseicraft.gate.boss_phase." + phase).withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
            lvl.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.2F, 0.7F);
        }
        if (now >= room.nextHazardAt && !inRoom.isEmpty()) {
            room.nextHazardAt = now + (phase >= 1 ? 70 : 110);
            float dmg = (float) (GuildScaling.rankBaseDamage(g.rank) * (g.red ? 2.0 : 1.5));
            for (ServerPlayer p : inRoom) {
                DivinePowers.telegraph(lvl, p.position(), 3.0, 30, g.theme.hazard, dmg, null);
            }
        }
    }

    private static void clearGate(ServerLevel lvl, Gate g, List<ServerPlayer> inside) {
        Instance inst = g.inst;
        inst.clearedAt = lvl.getServer().overworld().getGameTime();
        if (inst.bar != null) {
            inst.bar.removeAllPlayers();
            inst.bar = null;
        }
        for (Room room : inst.rooms) {
            room.state = RoomState.CLEARED;
            for (UUID id : room.mobs) {
                Entity m = lvl.getEntity(id);
                if (m != null) m.discard();
            }
            room.mobs.clear();
        }
        Room boss = inst.bossRoom();
        placeChest(lvl, boss.center().add(0, 0, 3), g, true);
        GateEntity exit = ModEntities.GATE.get().create(lvl);
        if (exit != null) {
            exit.moveTo(boss.cx + 0.5, FLOOR_Y + 1, boss.cz - 3.5, 90.0F, 0.0F);
            exit.setYRot(90.0F);
            exit.setup(g.id, g.rank.getIndex(), g.red, true);
            lvl.addFreshEntity(exit);
            inst.finalExitEntity = exit.getUUID();
        }
        CLEARED.add(g.id);

        for (ServerPlayer p : inside) {
            reward(p, g);
            title(p, Component.translatable("tenseicraft.gate.cleared_title").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                    Component.translatable("tenseicraft.gate.cleared_sub", (int) (LOOT_WINDOW / 20)));
            p.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.0F);
        }
        resolveContract(lvl.getServer(), g, inside);
    }

    private static void placeChest(ServerLevel lvl, Vec3 at, Gate g, boolean boss) {
        BlockPos pos = BlockPos.containing(at.x, FLOOR_Y + 1, at.z);
        lvl.setBlock(pos, Blocks.CHEST.defaultBlockState(), 3);
        BlockEntity be = lvl.getBlockEntity(pos);
        if (be instanceof ChestBlockEntity chest) {
            chest.setLootTable(GateTheme.lootFor(g.rank.getIndex(), boss));
            chest.setLootTableSeed(lvl.random.nextLong());
            // Se desempaqueta ya para poder añadir el botín propio de las mazmorras
            chest.unpackLootTable(null);
            for (ItemStack extra : gateLoot(g, boss, lvl.random)) insertRandom(chest, extra, lvl.random);
            chest.setChanged();
        }
        lvl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 30, 0.4, 0.6, 0.4, 0.2);
    }

    /**
     * Botín exclusivo de mazmorra:
     * - Pepitas de Metal Antiguo en ambos cofres, escalando con el rango (x2 en Portal Rojo).
     * - Plano de Metal Antiguo: moderado en rangos bajos, garantizado en el cofre del jefe desde C.
     * - Espada Única de Espíritu en el cofre del jefe solo desde B: 25% en B, 40% en A, garantizada en Rojo.
     * - Equipo ya reforjado (arma, herramienta o armadura): cofre normal 22% en F a 47% en A, jefe 55% a 95%;
     *   x1.5 en Portal Rojo (por encima del 100% puede salir una segunda pieza) y 35% de pieza extra en jefes B/A.
     */
    private static List<ItemStack> gateLoot(Gate g, boolean boss, RandomSource rnd) {
        int r = g.rank.getIndex();
        int mult = g.red ? 2 : 1;
        List<ItemStack> out = new ArrayList<>();

        int nuggets = boss ? 4 + 4 * r + rnd.nextInt(2 * r + 3) : 2 + 2 * r + rnd.nextInt(r + 2);
        nuggets *= mult;
        while (nuggets > 0) {
            int n = Math.min(64, nuggets);
            out.add(new ItemStack(ModItems.ANCIENT_METAL_NUGGET.get(), n));
            nuggets -= n;
        }

        float blueprint = boss
                ? (r >= 3 ? 1.0F : r == 2 ? 0.5F : r == 1 ? 0.35F : 0.25F)
                : (r >= 3 ? 0.35F : r == 2 ? 0.2F : r == 1 ? 0.12F : 0.08F);
        if (g.red) blueprint = Math.min(1.0F, blueprint * 2.0F);
        if (rnd.nextFloat() < blueprint) out.add(new ItemStack(ModItems.ANCIENT_METAL_BLUEPRINT.get()));

        if (boss && r >= AdventurerRank.B.getIndex()) {
            float sword = g.red ? 1.0F : (r >= AdventurerRank.A.getIndex() ? 0.40F : 0.25F);
            if (rnd.nextFloat() < sword) out.add(randomSpiritSword(rnd));
        }

        // Polvo Arcano (mejora de hechizos de Iron's): la fuente principal está en los Gates.
        // Cofre normal F 4-8 ... A 19-28; jefe F 10-16 ... A 40-56; x1.5 en Portal Rojo.
        int dust = boss ? 10 + 6 * r + rnd.nextInt(7 + 2 * r) : 4 + 3 * r + rnd.nextInt(5 + r);
        if (g.red) dust = Math.round(dust * 1.5F);
        net.minecraft.world.item.Item essence = com.pablo.tenseicraft.magic.SpellUpgradeHelper.getArcaneEssenceItem();
        while (dust > 0) {
            int n = Math.min(64, dust);
            out.add(new ItemStack(essence, n));
            dust -= n;
        }

        // Equipo ya reforjado: más probable y de mejor rango cuanto más alto el Gate
        float reforged = boss ? 0.55F + 0.08F * r : 0.22F + 0.05F * r;
        if (g.red) reforged *= 1.5F;
        // Por encima del 100% la pieza es segura y el resto es la probabilidad de una segunda
        int pieces = 0;
        while (pieces < 2 && rnd.nextFloat() < reforged) {
            out.add(reforgedLoot(r, g.red, boss, rnd));
            pieces++;
            reforged -= 1.0F;
        }
        // Jefes B/A: 35% de una pieza extra
        if (boss && pieces > 0 && r >= AdventurerRank.B.getIndex() && rnd.nextFloat() < 0.35F) {
            out.add(reforgedLoot(r, g.red, true, rnd));
        }
        // Insignia de Expedición (rango E): desde Gates E, 6% en cofres normales y 15% en el del jefe
        if (r >= AdventurerRank.E.getIndex() && rnd.nextFloat() < (boss ? 0.15F : 0.06F)) {
            out.add(new ItemStack(ModItems.EXPEDITION_BADGE.get()));
        }
        return out;
    }

    // Botín de equipo por franja de Gate: F/E hierro y cota de malla, D/C/B hierro y diamante, A (o Rojo B+) diamante y netherita
    private static final Item[] GEAR_LOW = {
            Items.IRON_SWORD, Items.IRON_AXE, Items.IRON_PICKAXE, Items.IRON_SHOVEL, Items.BOW,
            Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS,
            Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE, Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_BOOTS,
            Items.SHIELD
    };
    private static final Item[] GEAR_MID = {
            Items.IRON_SWORD, Items.IRON_AXE, Items.IRON_PICKAXE, Items.BOW, Items.CROSSBOW, Items.SHIELD,
            Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS,
            Items.DIAMOND_SWORD, Items.DIAMOND_AXE, Items.DIAMOND_PICKAXE, Items.DIAMOND_SHOVEL,
            Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS
    };
    private static final Item[] GEAR_HIGH = {
            Items.DIAMOND_SWORD, Items.DIAMOND_AXE, Items.DIAMOND_PICKAXE, Items.BOW, Items.CROSSBOW, Items.TRIDENT,
            Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS,
            Items.NETHERITE_SWORD, Items.NETHERITE_AXE, Items.NETHERITE_PICKAXE,
            Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS
    };

    /**
     * Arma, herramienta o armadura ya reforjada. El rango de reforja sale de la franja del Gate
     * (F: F-E ... A: B-Peligro), +1 en el cofre del jefe y +1 en Portal Rojo, con tope en Calamidad.
     * Se reforja paso a paso con {@link ReforgeManager#applySuccessfulReforge}, así que las
     * estadísticas y los efectos se acumulan igual que si lo hubiera reforjado Megu: más rango, más efectos.
     */
    private static ItemStack reforgedLoot(int gateRank, boolean red, boolean boss, RandomSource rnd) {
        boolean high = gateRank >= AdventurerRank.A.getIndex() || (red && gateRank >= AdventurerRank.B.getIndex());
        Item[] pool = high ? GEAR_HIGH : gateRank <= AdventurerRank.E.getIndex() ? GEAR_LOW : GEAR_MID;
        ItemStack stack = new ItemStack(pool[rnd.nextInt(pool.length)]);
        if (!ReforgeManager.canReforge(stack)) return stack;

        int min = Math.max(0, gateRank - 1);
        int max = gateRank + 1;
        if (boss) { min++; max++; }
        if (red) { min++; max++; }
        int cap = ThreatLevel.CALAMITY.ordinal();
        max = Math.min(max, cap);
        min = Math.min(min, max);
        // Sesgo hacia la mitad baja del rango: los rangos altos son el premio gordo
        int target = min + (int) Math.floor(rnd.nextDouble() * rnd.nextDouble() * (max - min + 1));
        target = Math.min(target, max);

        for (int i = 0; i <= target; i++) {
            if (ReforgeManager.applySuccessfulReforge(stack, rnd).isEmpty()) break;
        }
        return stack;
    }

    private static ItemStack randomSpiritSword(RandomSource rnd) {
        return switch (rnd.nextInt(4)) {
            case 0 -> new ItemStack(ModItems.SYLPHS_FANG.get());
            case 1 -> new ItemStack(ModItems.IFRITS_EDGE.get());
            case 2 -> new ItemStack(ModItems.UNDINES_GRACE.get());
            default -> new ItemStack(ModItems.GNOMES_BASTION.get());
        };
    }

    private static void insertRandom(ChestBlockEntity chest, ItemStack stack, RandomSource rnd) {
        List<Integer> empty = new ArrayList<>();
        for (int i = 0; i < chest.getContainerSize(); i++) {
            if (chest.getItem(i).isEmpty()) empty.add(i);
        }
        if (empty.isEmpty()) {
            // Cofre lleno: se sustituye un hueco al azar, el botín de mazmorra tiene prioridad
            chest.setItem(rnd.nextInt(chest.getContainerSize()), stack);
            return;
        }
        chest.setItem(empty.get(rnd.nextInt(empty.size())), stack);
    }

    // =====================================================================================
    // Recompensas y contratos
    // =====================================================================================

    private static void reward(ServerPlayer p, Gate g) {
        PlayerRpgData data = p.getData(ModAttachments.PLAYER_RPG_DATA);
        int r = g.rank.getIndex();
        int mult = g.red ? 2 : 1;
        int xp = (400 + 300 * r) * mult;
        long tencs = 50L * (r + 1) * mult;
        int stones = (2 + r / 2) * mult;
        if (data != null) data.addRpgXp(p, xp);
        TencEconomyHelper.deposit(p, tencs);
        give(p, MagicStoneItem.create(r, stones));
        if (r >= 2) give(p, new ItemStack(ModItems.RESONANT_SOUL_CRYSTAL.get(), 1 + (r >= 4 ? 1 : 0)));
        if (r >= 4) give(p, new ItemStack(ModItems.RADIANT_SOUL_GEM.get(), g.red ? 2 : 1));
        if (g.red && r >= 4) give(p, new ItemStack(ModItems.PRIMORDIAL_SOUL_CORE.get()));
        GuildRanking.award(p, (10 + 5 * r) * mult, Component.translatable("tenseicraft.gate.ranking_reason"));
        com.pablo.tenseicraft.quests.AdventurerPath.count(p, "gates_cleared");
        if (g.red) com.pablo.tenseicraft.quests.AdventurerPath.count(p, "red_gates");
        if (g.red && r >= 5) com.pablo.tenseicraft.quests.AdventurerPath.count(p, "red_gate_a");
        p.sendSystemMessage(Component.translatable("tenseicraft.gate.reward", xp, tencs, stones).withStyle(ChatFormatting.AQUA));
        if (data != null) ModNetworking.syncToPlayer(p);
    }

    private static void give(ServerPlayer p, ItemStack stack) {
        if (!p.getInventory().add(stack) && !stack.isEmpty()) p.drop(stack, false);
    }

    private static List<ServerPlayer> partyOf(ServerPlayer owner) {
        List<ServerPlayer> list = new ArrayList<>(PartyManager.getOnlinePartyMembers(owner));
        if (!list.contains(owner)) list.add(owner);
        return list;
    }

    /** Contrato de Portal: lo cierra el dueño o su grupo = completado; lo cierra otro = fallado. */
    private static void resolveContract(MinecraftServer server, Gate g, List<ServerPlayer> winners) {
        if (g.contractQuest == null || g.contractOwner == null) return;
        ServerPlayer owner = server.getPlayerList().getPlayer(g.contractOwner);
        Quest quest = QuestRegistry.getQuest(g.contractQuest);
        if (owner == null || quest == null) return;
        List<ServerPlayer> group = partyOf(owner);
        boolean ours = winners.stream().anyMatch(group::contains);
        for (ServerPlayer p : group) {
            PlayerQuestData qd = p.getData(ModAttachments.PLAYER_QUEST_DATA);
            if (qd == null || !qd.isQuestActive(g.contractQuest)) continue;
            qd.clearQuestTargetPos(g.contractQuest);
            if (ours) {
                qd.setProgress(g.contractQuest, quest.targetCount());
                ModNetworking.sendQuestToast(p, quest.titleKey(), "tenseicraft.quest.toast.completed", true);
                p.sendSystemMessage(Component.translatable("tenseicraft.gate.contract_done", quest.getTitle()).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
            } else {
                qd.failQuest(g.contractQuest);
                p.sendSystemMessage(Component.translatable("tenseicraft.gate.contract_stolen").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
                p.playNotifySound(SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 1.0F, 0.8F);
            }
            ModNetworking.syncQuestsToPlayer(p);
        }
    }

    private static void failContractExpired(MinecraftServer server, Gate g) {
        if (g.contractQuest == null || g.contractOwner == null) return;
        ServerPlayer owner = server.getPlayerList().getPlayer(g.contractOwner);
        if (owner == null) return;
        for (ServerPlayer p : partyOf(owner)) {
            PlayerQuestData qd = p.getData(ModAttachments.PLAYER_QUEST_DATA);
            if (qd == null || !qd.isQuestActive(g.contractQuest)) continue;
            qd.clearQuestTargetPos(g.contractQuest);
            qd.failQuest(g.contractQuest);
            p.sendSystemMessage(Component.translatable("tenseicraft.gate.contract_expired").withStyle(ChatFormatting.RED));
            ModNetworking.syncQuestsToPlayer(p);
        }
    }

    // =====================================================================================
    // Cierre
    // =====================================================================================

    private static void close(MinecraftServer server, Gate g, boolean cleared) {
        g.closing = true;
        GATES.remove(g.id);
        if (!cleared) {
            EXPIRED.add(g.id);
            failContractExpired(server, g);
        }
        ServerLevel realm = server.getLevel(ModDimensions.GATE_REALM_LEVEL);
        if (g.inst != null && realm != null) {
            for (ServerPlayer p : playersInside(realm, g.inst)) {
                if (!cleared) p.sendSystemMessage(Component.translatable("tenseicraft.gate.expired_inside").withStyle(ChatFormatting.RED));
                leave(p, g, true);
            }
            if (g.inst.bar != null) g.inst.bar.removeAllPlayers();
            for (Entity e : realm.getEntities((Entity) null, g.inst.bounds(), e -> !(e instanceof Player))) {
                if (e instanceof AdventurerNpcEntity adv && adv.isHired()) {
                    rescueCompanion(server, adv, g);
                    continue;
                }
                e.discard();
            }
            USED_SLOTS.remove(g.inst.slot);
        }
        ServerLevel world = server.getLevel(g.dim);
        if (world != null) {
            if (g.entityId != null) {
                Entity e = world.getEntity(g.entityId);
                if (e != null) e.discard();
            }
            if (world.isLoaded(BlockPos.containing(g.pos))) collapseFx(world, g.pos);
        }
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            PlayerQuestData qd = p.getData(ModAttachments.PLAYER_QUEST_DATA);
            if (qd != null && qd.getQuestTargetPositions().containsKey(g.markerKey())) {
                qd.clearQuestTargetPos(g.markerKey());
                ModNetworking.syncQuestsToPlayer(p);
            }
            if (p.distanceToSqr(g.pos) < 200 * 200 && p.level().dimension().equals(g.dim)) {
                p.sendSystemMessage(Component.translatable(cleared ? "tenseicraft.gate.closed_cleared" : "tenseicraft.gate.closed_expired",
                        rankComp(g)).withStyle(ChatFormatting.GRAY));
            }
            settleLoot(p);
        }
    }

    // =====================================================================================
    // Muerte real y botín
    // =====================================================================================

    @Nullable
    private static CompoundTag lootTag(Player p) {
        CompoundTag pd = p.getPersistentData();
        return pd.contains(TAG_LOOT, Tag.TAG_COMPOUND) ? pd.getCompound(TAG_LOOT) : null;
    }

    @Nullable
    private static Gate gateAt(ServerLevel level, Vec3 pos) {
        if (!isGateLevel(level)) return null;
        for (Gate g : GATES.values()) {
            if (g.inst != null && g.inst.contains(pos)) return g;
        }
        return null;
    }

    /** Muerte dentro de un portal: todo lo que llevaba queda guardado en el lugar de la caída. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDrops(LivingDropsEvent event) {
        LivingEntity dead = event.getEntity();
        if (!(dead.level() instanceof ServerLevel lvl) || !isGateLevel(lvl)) return;
        if (dead.getTags().contains(TAG_MOB)) {
            event.getDrops().clear();
            Gate g = gateAt(lvl, dead.position());
            // Insignia de Expedición: 12% → 18% si quien lo mató la lleva puesta
            boolean badge = event.getSource().getEntity() instanceof Player killer
                    && com.pablo.tenseicraft.items.accessory.TenseiAccessoryItem.isEquipped(killer,
                    ModItems.EXPEDITION_BADGE.get());
            if (g != null && lvl.random.nextFloat() < (badge ? 0.18F : 0.12F)) {
                event.getDrops().add(new ItemEntity(lvl, dead.getX(), dead.getY() + 0.3, dead.getZ(),
                        MagicStoneItem.create(g.rank.getIndex(), 1)));
            }
            return;
        }
        if (!(dead instanceof ServerPlayer player)) return;
        Gate g = gateAt(lvl, player.position());
        if (g == null || event.getDrops().isEmpty()) return;

        CompoundTag loot = lootTag(player);
        ListTag items = loot != null ? loot.getList("Items", Tag.TAG_COMPOUND) : new ListTag();
        for (ItemEntity ie : event.getDrops()) {
            ItemStack s = ie.getItem();
            if (!s.isEmpty()) items.add(s.save(lvl.registryAccess()));
        }
        event.getDrops().clear();
        CompoundTag tag = new CompoundTag();
        tag.putString("Gate", g.id);
        tag.putInt("X", player.blockPosition().getX());
        tag.putInt("Y", FLOOR_Y + 1);
        tag.putInt("Z", player.blockPosition().getZ());
        tag.put("Items", items);
        player.getPersistentData().put(TAG_LOOT, tag);
        if (g.inst != null) g.inst.returns.remove(player.getUUID());
        long left = Math.max(0L, g.expiresAt - lvl.getServer().overworld().getGameTime()) / 1200L;
        player.sendSystemMessage(Component.translatable("tenseicraft.gate.died", rankComp(g), left)
                .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
    }

    /** El botín guardado sobrevive a la reaparición. */
    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        if (!event.isWasDeath()) return;
        CompoundTag old = event.getOriginal().getPersistentData();
        if (old.contains(TAG_LOOT, Tag.TAG_COMPOUND)) {
            event.getEntity().getPersistentData().put(TAG_LOOT, old.getCompound(TAG_LOOT).copy());
        }
    }

    private static void restoreLoot(ServerPlayer p, CompoundTag loot, boolean found) {
        ListTag items = loot.getList("Items", Tag.TAG_COMPOUND);
        for (int i = 0; i < items.size(); i++) {
            ItemStack.parse(p.registryAccess(), items.getCompound(i)).ifPresent(s -> give(p, s));
        }
        p.getPersistentData().remove(TAG_LOOT);
        p.sendSystemMessage(Component.translatable(found ? "tenseicraft.gate.loot_recovered" : "tenseicraft.gate.loot_returned")
                .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
        p.playNotifySound(SoundEvents.ARMOR_EQUIP_NETHERITE.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
    }

    /**
     * Botín de un portal que ya no existe: si se despejó (o se perdió por un reinicio) vuelve a su dueño;
     * si el portal expiró sin que nadie lo cerrara, se pierde.
     */
    private static void settleLoot(ServerPlayer p) {
        CompoundTag loot = lootTag(p);
        if (loot == null) return;
        String id = loot.getString("Gate");
        if (GATES.containsKey(id)) return;
        if (EXPIRED.contains(id)) {
            p.getPersistentData().remove(TAG_LOOT);
            p.sendSystemMessage(Component.translatable("tenseicraft.gate.loot_lost").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
            return;
        }
        restoreLoot(p, loot, false);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        if (isGateLevel(p.level()) && gateAt(p.serverLevel(), p.position()) == null) {
            sendBack(p, p.getPersistentData().getCompound(TAG_RETURN));
        }
        settleLoot(p);
    }

    @SubscribeEvent
    public static void onStopping(ServerStoppingEvent event) {
        GATES.clear();
        USED_SLOTS.clear();
        CLEARED.clear();
        EXPIRED.clear();
        nextNaturalAt = -1L;
    }

    // =====================================================================================
    // Protección de la mazmorra
    // =====================================================================================

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof Level l && isGateLevel(l) && !event.getPlayer().isCreative()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof Level l && isGateLevel(l)
                && event.getEntity() instanceof Player p && !p.isCreative()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onExplode(ExplosionEvent.Detonate event) {
        if (isGateLevel(event.getLevel())) event.getAffectedBlocks().clear();
    }

    // =====================================================================================
    // Pruebas
    // =====================================================================================

    /** Mata al jefe (o despeja la sala actual) del portal donde está el jugador. */
    public static boolean testClear(ServerPlayer player) {
        Gate g = gateAt(player.serverLevel(), player.position());
        if (g == null || g.inst == null) return false;
        clearGate(player.serverLevel(), g, playersInside(player.serverLevel(), g.inst));
        return true;
    }

    public static void testCloseAll(MinecraftServer server) {
        for (Gate g : new ArrayList<>(GATES.values())) close(server, g, true);
    }

    public static List<Component> describe(MinecraftServer server) {
        List<Component> out = new ArrayList<>();
        long now = server.overworld().getGameTime();
        for (Gate g : GATES.values()) {
            long min = Math.max(0, g.expiresAt - now) / 1200L;
            out.add(Component.literal(String.format("• %s [%s] %s %d,%d,%d · %d min%s",
                    g.id, g.rank.getName() + (g.red ? " ROJO" : ""), g.theme.id,
                    (int) g.pos.x, (int) g.pos.y, (int) g.pos.z, min,
                    g.contractQuest != null ? " · contrato" : "")));
        }
        out.add(Component.literal("Próximo portal natural en " + Math.max(0, (nextNaturalAt - now) / 1200L) + " min"));
        return out;
    }

    public static void forceNatural(ServerPlayer player) {
        if (!spawnNatural(player)) {
            player.sendSystemMessage(Component.literal("No se encontró un lugar válido cerca.").withStyle(ChatFormatting.RED));
        }
    }

    // =====================================================================================
    // Varios
    // =====================================================================================

    private static List<ServerPlayer> playersInside(ServerLevel lvl, Instance inst) {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer p : lvl.players()) {
            if (p.isAlive() && !p.isSpectator() && inst.contains(p.position())) out.add(p);
        }
        return out;
    }

    private static void actionbar(List<ServerPlayer> players, Component msg) {
        for (ServerPlayer p : players) p.displayClientMessage(msg, true);
    }

    private static void title(List<ServerPlayer> players, Component title, Component sub) {
        for (ServerPlayer p : players) title(p, title, sub);
    }

    private static void title(ServerPlayer p, Component title, Component sub) {
        p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 50, 15));
        p.connection.send(new ClientboundSetSubtitleTextPacket(sub));
        p.connection.send(new ClientboundSetTitleTextPacket(title));
    }
}
