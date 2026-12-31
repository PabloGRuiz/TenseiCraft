package com.pablo.tenseicraft.world.catacombs;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.divine.DivinePowers;
import com.pablo.tenseicraft.story.MainStoryEvents;
import com.pablo.tenseicraft.guild.GuildScaling;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.magic.SpellUpgradeHelper;
import com.pablo.tenseicraft.reforge.ReforgeManager;
import com.pablo.tenseicraft.ui.ServerUi;
import com.pablo.tenseicraft.world.city.CapitalCityManager;
import com.pablo.tenseicraft.world.dimension.ModDimensions;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Catacumbas de Ciudad Vega: mazmorra aislada de 3 pisos ({@code tenseicraft:catacombs}) a la que se entra por la
 * Gran Puerta de la Cripta de Vega. La geometría la construye {@link CatacombsBuilder}; aquí vive el estado del mundo,
 * el paso entre pisos, los enemigos, los cofres y los sellos de cada Guardián.
 */
public final class CatacombsManager {

    /** Se sube cuando cambie la geometría de {@link CatacombsBuilder} para reconstruir los pisos en mundos existentes. */
    public static final int FLOORS_VERSION = 3; // 3: Catacumbas laberínticas extensas + Gate Rojo giratorio gigante
    /** Los muertos vuelven a sus puestos cada 30 minutos (o al purificar el Piso 3). */
    public static final long REFRESH_TICKS = 20L * 60L * 30L;
    private static final double DOOR_RADIUS = 4.0;
    private static final int USE_COOLDOWN_TICKS = 20;

    public static final String TAG_MOB = "TenseiCatacombMob";
    public static final String TAG_GEN_PREFIX = "TenseiCatacombGen_";
    public static final String TAG_GUARDIAN_1 = "TenseiCatacombGuardian1";
    public static final String TAG_GUARDIAN_2 = "TenseiCatacombGuardian2";
    public static final String TAG_BOSS = "TenseiCatacombBoss";
    private static final String RETURN_KEY = "TenseiCatacombsReturn";

    private static final Map<UUID, Long> LAST_USE = new HashMap<>();
    /** Barras de jefe de los dos Guardianes y del Soberano, por etiqueta. */
    private static final Map<String, ServerBossEvent> BARS = new HashMap<>();

    private CatacombsManager() {
    }

    // =====================================================================================
    // Estado guardado del mundo
    // =====================================================================================

    public static final class CatacombsData extends SavedData {
        private static final String KEY = "tenseicraft_catacombs";

        boolean entranceBuilt;
        @Nullable BlockPos entranceDoor;
        int floorsVersion;
        long lastPopulate = -1L;
        int generation;
        boolean guardian1Defeated;
        boolean guardian2Defeated;
        boolean bossDefeated;

        public static CatacombsData get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(
                    new SavedData.Factory<>(CatacombsData::new, CatacombsData::load), KEY);
        }

        public static CatacombsData load(CompoundTag tag, HolderLookup.Provider provider) {
            CatacombsData d = new CatacombsData();
            d.entranceBuilt = tag.getBoolean("EntranceBuilt");
            if (tag.contains("DoorX")) {
                d.entranceDoor = new BlockPos(tag.getInt("DoorX"), tag.getInt("DoorY"), tag.getInt("DoorZ"));
            }
            d.floorsVersion = tag.getInt("FloorsVersion");
            d.lastPopulate = tag.contains("LastPopulate") ? tag.getLong("LastPopulate") : -1L;
            d.generation = tag.getInt("Generation");
            d.guardian1Defeated = tag.getBoolean("Guardian1");
            d.guardian2Defeated = tag.getBoolean("Guardian2");
            d.bossDefeated = tag.getBoolean("Boss");
            return d;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
            tag.putBoolean("EntranceBuilt", entranceBuilt);
            if (entranceDoor != null) {
                tag.putInt("DoorX", entranceDoor.getX());
                tag.putInt("DoorY", entranceDoor.getY());
                tag.putInt("DoorZ", entranceDoor.getZ());
            }
            tag.putInt("FloorsVersion", floorsVersion);
            tag.putLong("LastPopulate", lastPopulate);
            tag.putInt("Generation", generation);
            tag.putBoolean("Guardian1", guardian1Defeated);
            tag.putBoolean("Guardian2", guardian2Defeated);
            tag.putBoolean("Boss", bossDefeated);
            return tag;
        }

        public int getGeneration() {
            return generation;
        }
    }

    // =====================================================================================
    // Entrada en Ciudad Vega (mundos nuevos y existentes)
    // =====================================================================================

    /** Construye la Cripta de Vega una sola vez por mundo, cuando alguien anda cerca de la ciudad. */
    static void tickEntrance(MinecraftServer server) {
        CatacombsData data = CatacombsData.get(server);
        if (data.entranceBuilt) return;
        ServerLevel overworld = server.overworld();
        BlockPos center = CapitalCityManager.resolveVegaCenter(overworld);
        boolean near = false;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.level() == overworld && p.blockPosition().distToCenterSqr(center.getX(), p.getY(), center.getZ()) < 200.0 * 200.0) {
                near = true;
                break;
            }
        }
        if (!near) return;
        try {
            BlockPos vega = new BlockPos(center.getX(), CapitalCityManager.resolveCapitalBaseY(overworld), center.getZ());
            BlockPos door = CatacombsBuilder.ensureOverworldEntrance(overworld, vega);
            data.entranceBuilt = true;
            data.entranceDoor = door != null ? door.immutable() : null;
            data.setDirty();
            TenseiCraftMod.LOGGER.info("Cripta de Vega construida; Gran Puerta en {}", door);
        } catch (Exception e) {
            TenseiCraftMod.LOGGER.error("No se pudo construir la Cripta de Vega", e);
        }
    }

    // =====================================================================================
    // Gran Puerta (la llama CatacombDoorBlock con clic derecho)
    // =====================================================================================

    public static void onDoorInteract(ServerPlayer player, BlockPos doorPos) {
        MinecraftServer server = player.getServer();
        if (server == null) return;
        long now = server.overworld().getGameTime();
        Long last = LAST_USE.get(player.getUUID());
        if (last != null && now - last < USE_COOLDOWN_TICKS) return;
        LAST_USE.put(player.getUUID(), now);

        Level level = player.level();
        if (ModDimensions.isCatacombs(level)) {
            interactInside(player, (ServerLevel) level, doorPos);
        } else if (level.dimension().equals(Level.OVERWORLD)) {
            enter(player, doorPos);
        } else {
            player.displayClientMessage(Component.translatable("tenseicraft.catacombs.wrong_dimension"), true);
        }
    }

    private static void enter(ServerPlayer player, BlockPos doorPos) {
        MinecraftServer server = player.getServer();
        ServerLevel catacombs = server.getLevel(ModDimensions.CATACOMBS_KEY);
        if (catacombs == null) {
            TenseiCraftMod.LOGGER.error("La dimensión tenseicraft:catacombs no está cargada");
            return;
        }
        CatacombsData data = CatacombsData.get(server);
        if (data.entranceDoor == null) {
            // Puerta colocada a mano (creativo) antes de que se construyera la cripta: sirve de entrada
            data.entranceDoor = doorPos.immutable();
            data.setDirty();
        }

        CompoundTag ret = new CompoundTag();
        ret.putDouble("X", player.getX());
        ret.putDouble("Y", player.getY());
        ret.putDouble("Z", player.getZ());
        ret.putFloat("Yaw", player.getYRot());
        player.getPersistentData().put(RETURN_KEY, ret);

        if (data.floorsVersion < FLOORS_VERSION) {
            try {
                CatacombsBuilder.buildAllFloors(catacombs);
                data.floorsVersion = FLOORS_VERSION;
                data.setDirty();
            } catch (Exception e) {
                TenseiCraftMod.LOGGER.error("No se pudieron construir los pisos de las Catacumbas", e);
                return;
            }
        }

        teleport(player, catacombs, CatacombsBuilder.FLOOR_1_SPAWN, 0.0F);
        long now = server.overworld().getGameTime();
        boolean due = data.lastPopulate < 0 || data.bossDefeated || now - data.lastPopulate >= REFRESH_TICKS;
        // Nunca repoblar con otros jugadores dentro: les cambiaría la mazmorra bajo los pies
        if (due && playersInside(catacombs, player).isEmpty()) {
            populate(catacombs, data, now);
            player.displayClientMessage(Component.translatable("tenseicraft.catacombs.refreshed"), true);
        }
        ServerUi.title(player, Component.translatable("tenseicraft.catacombs.floor1.title"),
                Component.translatable("tenseicraft.catacombs.floor1.subtitle"));
        catacombs.playSound(null, player.blockPosition(), SoundEvents.AMBIENT_CAVE.value(), SoundSource.AMBIENT, 1.0F, 0.7F);
    }

    private static void interactInside(ServerPlayer player, ServerLevel catacombs, BlockPos doorPos) {
        CatacombsData data = CatacombsData.get(player.getServer());
        if (near(doorPos, CatacombsBuilder.FLOOR_1_EXIT_DOOR) || near(doorPos, CatacombsBuilder.FLOOR_2_EXIT_DOOR)
                || near(doorPos, CatacombsBuilder.FLOOR_3_EXIT_DOOR)) {
            leave(player);
        } else if (near(doorPos, CatacombsBuilder.FLOOR_1_NEXT_DOOR)) {
            com.pablo.tenseicraft.data.PlayerRpgData rpg = player.getData(com.pablo.tenseicraft.data.ModAttachments.PLAYER_RPG_DATA);
            if (rpg == null || rpg.getRank().getIndex() < com.pablo.tenseicraft.data.AdventurerRank.D.getIndex()) {
                player.sendSystemMessage(Component.translatable("tenseicraft.catacombs.rank_locked.2"));
                player.playNotifySound(SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 0.8F, 0.6F);
                return;
            }
            if (data.guardian1Defeated || !guardianAlive(catacombs, TAG_GUARDIAN_1, data, doorPos)) {
                teleport(player, catacombs, CatacombsBuilder.FLOOR_2_SPAWN, 0.0F);
                ServerUi.title(player, Component.translatable("tenseicraft.catacombs.floor2.title"),
                        Component.translatable("tenseicraft.catacombs.floor2.subtitle"));
                catacombs.playSound(null, player.blockPosition(), SoundEvents.AMBIENT_CAVE.value(), SoundSource.AMBIENT, 1.0F, 0.6F);
            } else {
                sealLocked(player, 1);
            }
        } else if (near(doorPos, CatacombsBuilder.FLOOR_2_NEXT_DOOR)) {
            com.pablo.tenseicraft.data.PlayerRpgData rpg = player.getData(com.pablo.tenseicraft.data.ModAttachments.PLAYER_RPG_DATA);
            if (rpg == null || rpg.getRank().getIndex() < com.pablo.tenseicraft.data.AdventurerRank.C.getIndex()) {
                player.sendSystemMessage(Component.translatable("tenseicraft.catacombs.rank_locked.3"));
                player.playNotifySound(SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 0.8F, 0.6F);
                return;
            }
            if (data.guardian2Defeated || !guardianAlive(catacombs, TAG_GUARDIAN_2, data, doorPos)) {
                teleport(player, catacombs, CatacombsBuilder.FLOOR_3_SPAWN, 0.0F);
                ServerUi.title(player, Component.translatable("tenseicraft.catacombs.floor3.title"),
                        Component.translatable("tenseicraft.catacombs.floor3.subtitle"));
                wakeBoss(catacombs, data, player);
            } else {
                sealLocked(player, 2);
            }
        }
    }

    private static void sealLocked(ServerPlayer player, int floor) {
        player.sendSystemMessage(Component.translatable("tenseicraft.catacombs.seal_locked." + floor));
        player.playNotifySound(SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 0.8F, 0.6F);
    }

    private static boolean near(BlockPos a, BlockPos b) {
        return a.distSqr(b) <= DOOR_RADIUS * DOOR_RADIUS;
    }

    /** ¿Sigue en pie el Guardián de esta generación en su piso? (si se descargó o desapareció, el sello cede). */
    private static boolean guardianAlive(ServerLevel level, String tag, CatacombsData data, BlockPos around) {
        String gen = TAG_GEN_PREFIX + data.generation;
        AABB box = new AABB(around).inflate(80.0, 12.0, 80.0);
        return !level.getEntitiesOfClass(Mob.class, box,
                m -> m.isAlive() && m.getTags().contains(tag) && m.getTags().contains(gen)).isEmpty();
    }

    /**
     * Saca al jugador de las Catacumbas al Overworld, frente a la Cripta de Vega (o a su posición de retorno).
     * Lo usa también el Gate Rojo de Historia del Osario (MainStoryEvents.onStoryRedGateEntered).
     */
    public static void returnToOverworld(ServerPlayer player) {
        if (player.getServer() == null) return;
        leave(player);
    }

    private static void leave(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        ServerLevel overworld = server.overworld();
        CatacombsData data = CatacombsData.get(server);
        BlockPos door = data.entranceDoor;

        double x, y, z;
        float yaw = player.getYRot();
        CompoundTag ret = player.getPersistentData().getCompound(RETURN_KEY);
        boolean savedOk = ret.contains("X") && (door == null
                || door.distToCenterSqr(ret.getDouble("X"), ret.getDouble("Y"), ret.getDouble("Z")) < 24.0 * 24.0);
        if (savedOk) {
            x = ret.getDouble("X");
            y = ret.getDouble("Y");
            z = ret.getDouble("Z");
            yaw = ret.getFloat("Yaw") + 180.0F; // de espaldas a la puerta, mirando a la ciudad
        } else {
            BlockPos spot = door != null ? safeSpotNear(overworld, door) : null;
            if (spot == null) {
                BlockPos s = overworld.getSharedSpawnPos();
                spot = new BlockPos(s.getX(), overworld.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, s.getX(), s.getZ()), s.getZ());
            }
            x = spot.getX() + 0.5;
            y = spot.getY();
            z = spot.getZ() + 0.5;
        }
        player.getPersistentData().remove(RETURN_KEY);
        ServerLevel fromLevel = player.serverLevel();
        net.minecraft.world.phys.Vec3 fromPos = player.position();
        player.teleportTo(overworld, x, y, z, Set.of(), yaw, 0.0F);
        player.resetFallDistance();
        pullCompanions(player, fromLevel, fromPos, 64.0);
        player.sendSystemMessage(Component.translatable("tenseicraft.catacombs.exit"));
        overworld.playSound(null, x, y, z, SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 0.8F, 0.7F);
    }

    @Nullable
    private static BlockPos safeSpotNear(ServerLevel level, BlockPos door) {
        // Primero delante de la puerta (hacia donde mira), para no aparecer dentro de la cripta
        BlockState doorState = level.getBlockState(door);
        if (doorState.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            Direction facing = doorState.getValue(BlockStateProperties.HORIZONTAL_FACING);
            for (int d = 2; d <= 4; d++) {
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos p = door.relative(facing, d).above(dy);
                    if (standable(level, p)) return p;
                }
            }
        }
        for (int r = 2; r <= 5; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    for (int dy = -2; dy <= 2; dy++) {
                        BlockPos p = door.offset(dx, dy, dz);
                        if (standable(level, p)) return p;
                    }
                }
            }
        }
        return null;
    }

    private static boolean standable(ServerLevel level, BlockPos feet) {
        BlockState below = level.getBlockState(feet.below());
        return below.isFaceSturdy(level, feet.below(), Direction.UP)
                && level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty();
    }

    private static void teleport(ServerPlayer player, ServerLevel level, BlockPos pos, float yaw) {
        ServerLevel fromLevel = player.serverLevel();
        net.minecraft.world.phys.Vec3 fromPos = player.position();
        player.teleportTo(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, Set.of(), yaw, 0.0F);
        player.resetFallDistance();
        pullCompanions(player, fromLevel, fromPos, 48.0);
    }

    /**
     * Lleva a los aventureros contratados y compañeros de historia (Kaelen/Erika) en modo seguir
     * junto con su dueño al entrar, cambiar de piso o salir de las Catacumbas.
     */
    private static void pullCompanions(ServerPlayer owner, ServerLevel fromLevel, net.minecraft.world.phys.Vec3 fromPos, double radius) {
        AABB box = new AABB(fromPos, fromPos).inflate(radius, 24.0, radius);
        ServerLevel toLevel = owner.serverLevel();
        net.minecraft.world.phys.Vec3 dest = owner.position();
        float yaw = owner.getYRot();

        List<com.pablo.tenseicraft.entities.AdventurerNpcEntity> adventurers = fromLevel.getEntitiesOfClass(
                com.pablo.tenseicraft.entities.AdventurerNpcEntity.class, box,
                a -> a.isAlive() && a.isHiredBy(owner) && !a.isStaying()
                        && a.getStance() == com.pablo.tenseicraft.entities.CompanionStance.FOLLOW);
        for (com.pablo.tenseicraft.entities.AdventurerNpcEntity adv : adventurers) {
            moveCompanion(adv, toLevel, dest, yaw);
        }

        List<Mob> storyCompanions = fromLevel.getEntitiesOfClass(Mob.class, box,
                m -> m.isAlive()
                        && m instanceof com.pablo.tenseicraft.entities.StoryCompanion sc
                        && sc.isRecruitedCompanion()
                        && owner.getUUID().equals(sc.getCompanionOwnerUuid())
                        && !sc.isDowned());
        for (Mob comp : storyCompanions) {
            moveCompanion(comp, toLevel, dest, yaw);
        }
    }

    private static void moveCompanion(Mob mob, ServerLevel to, net.minecraft.world.phys.Vec3 dest, float yRot) {
        mob.stopRiding();
        mob.getNavigation().stop();
        mob.setTarget(null);
        mob.fallDistance = 0.0F;
        mob.teleportTo(to, dest.x, dest.y, dest.z, Set.of(), yRot, 0.0F);
    }

    static List<ServerPlayer> playersInside(ServerLevel catacombs, @Nullable ServerPlayer except) {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer p : catacombs.players()) {
            if (p != except) out.add(p);
        }
        return out;
    }

    // =====================================================================================
    // Población: enemigos y cofres
    // =====================================================================================

    private static void populate(ServerLevel level, CatacombsData data, long now) {
        // Una generación nueva: los muertos de la anterior se descartan al cargarse (ver CatacombsEvents)
        data.generation++;
        data.lastPopulate = now;
        data.guardian1Defeated = false;
        data.guardian2Defeated = false;
        data.bossDefeated = false;
        data.setDirty();
        clearStoryRedGate(level);
        List<Entity> stale = new ArrayList<>();
        for (Entity e : level.getAllEntities()) {
            if (e.getTags().contains(TAG_MOB)) stale.add(e);
        }
        stale.forEach(Entity::discard);

        RandomSource rnd = level.random;
        String gen = TAG_GEN_PREFIX + data.generation;

        // Piso 1 (Rango E-D): esqueletos y zombis equipados + Caballero del Osario
        EntityType<?>[] f1 = {EntityType.ZOMBIE, EntityType.SKELETON, EntityType.HUSK, EntityType.ZOMBIE, EntityType.SKELETON};
        for (int i = 0; i < 9; i++) {
            ThreatLevel t = rnd.nextFloat() < 0.3F ? ThreatLevel.D : ThreatLevel.E;
            spawnFoe(level, f1[rnd.nextInt(f1.length)], spotAlong(level, CatacombsBuilder.FLOOR_1_Y,
                    CatacombsBuilder.FLOOR_1_SPAWN.getZ() + 8, CatacombsBuilder.FLOOR_1_NEXT_DOOR.getZ() - 8, rnd), t, 1.0, 1.0, 0, gen, null, null);
        }
        Mob g1 = spawnFoe(level, EntityType.ZOMBIE, spotAlong(level, CatacombsBuilder.FLOOR_1_Y,
                        CatacombsBuilder.FLOOR_1_NEXT_DOOR.getZ() - 7, CatacombsBuilder.FLOOR_1_NEXT_DOOR.getZ() - 5, rnd),
                ThreatLevel.D, 2.2, 1.15, 0, gen, TAG_GUARDIAN_1, name("guardian1", ChatFormatting.GOLD));
        if (g1 != null) {
            fullSet(g1, Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS, Items.IRON_SWORD);
            g1.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
            g1.setDropChance(EquipmentSlot.OFFHAND, 0.0F);
            scale(g1, 1.25);
        }

        // Piso 2 (Rango D-C): no-muertos fuertes + acólitos + Centinela del Osario
        EntityType<?>[] f2 = {EntityType.ZOMBIE, EntityType.SKELETON, EntityType.STRAY, EntityType.WITCH, EntityType.ZOMBIE};
        for (int i = 0; i < 10; i++) {
            ThreatLevel t = rnd.nextFloat() < 0.35F ? ThreatLevel.C : ThreatLevel.D;
            EntityType<?> type = f2[rnd.nextInt(f2.length)];
            spawnFoe(level, type, spotAlong(level, CatacombsBuilder.FLOOR_2_Y,
                            CatacombsBuilder.FLOOR_2_SPAWN.getZ() + 8, CatacombsBuilder.FLOOR_2_NEXT_DOOR.getZ() - 8, rnd), t, 1.0, 1.0, 1, gen, null,
                    type == EntityType.WITCH ? name("acolyte", ChatFormatting.DARK_PURPLE) : null);
        }
        Mob g2 = spawnFoe(level, EntityType.WITHER_SKELETON, spotAlong(level, CatacombsBuilder.FLOOR_2_Y,
                        CatacombsBuilder.FLOOR_2_NEXT_DOOR.getZ() - 7, CatacombsBuilder.FLOOR_2_NEXT_DOOR.getZ() - 5, rnd),
                ThreatLevel.C, 2.6, 1.2, 1, gen, TAG_GUARDIAN_2, name("guardian2", ChatFormatting.LIGHT_PURPLE));
        if (g2 != null) {
            fullSet(g2, Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS, Items.DIAMOND_SWORD);
            scale(g2, 1.3);
        }

        // Piso 3 (Rango C-B): guardia del Osario; el Soberano despierta al bajar (wakeBoss)
        EntityType<?>[] f3 = {EntityType.SKELETON, EntityType.WITHER_SKELETON, EntityType.STRAY, EntityType.ZOMBIE};
        for (int i = 0; i < 6; i++) {
            spawnFoe(level, f3[rnd.nextInt(f3.length)], spotAlong(level, CatacombsBuilder.FLOOR_3_Y,
                    CatacombsBuilder.FLOOR_3_SPAWN.getZ() + 6, CatacombsBuilder.FLOOR_3_BOSS_POS.getZ() - 6, rnd), ThreatLevel.C, 1.1, 1.0, 2, gen, null, null);
        }

        for (int floor = 1; floor <= 3; floor++) fillChests(level, floor, rnd);
    }

    private static void wakeBoss(ServerLevel level, CatacombsData data, ServerPlayer player) {
        if (data.bossDefeated) {
            player.displayClientMessage(Component.translatable("tenseicraft.catacombs.boss.already_purified"), true);
            return;
        }
        String gen = TAG_GEN_PREFIX + data.generation;
        BlockPos at = CatacombsBuilder.FLOOR_3_BOSS_POS;
        boolean present = !level.getEntitiesOfClass(Mob.class, new AABB(at).inflate(48.0, 10.0, 48.0),
                m -> m.isAlive() && m.getTags().contains(TAG_BOSS) && m.getTags().contains(gen)).isEmpty();
        if (!present) {
            Mob boss = spawnFoe(level, EntityType.WITHER_SKELETON, at, ThreatLevel.B, 4.0, 1.25, 2, gen, TAG_BOSS,
                    name("boss", ChatFormatting.DARK_RED));
            if (boss != null) {
                fullSet(boss, Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS, Items.NETHERITE_SWORD);
                scale(boss, 1.8);
                boss.setCustomNameVisible(false); // ya lo muestra la barra de jefe
                boss.setTarget(player);
            }
            RandomSource rnd = level.random;
            for (int i = 0; i < 4; i++) {
                Mob add = spawnFoe(level, rnd.nextBoolean() ? EntityType.SKELETON : EntityType.WITHER_SKELETON,
                        spotAlong(level, CatacombsBuilder.FLOOR_3_Y, at.getZ() - 4, at.getZ() + 2, rnd), ThreatLevel.C, 1.0, 1.0, 2, gen, null, null);
                if (add != null) add.setTarget(player);
            }
        }
        for (ServerPlayer p : level.players()) {
            if (floorOf(p) == 3) {
                ServerUi.title(p, Component.translatable("tenseicraft.catacombs.boss.awaken.title"),
                        Component.translatable("tenseicraft.catacombs.boss.awaken.subtitle"));
            }
        }
        level.playSound(null, at, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 0.7F, 0.6F);
    }

    private static Component name(String key, ChatFormatting color) {
        return Component.translatable("tenseicraft.catacombs.mob." + key).withStyle(color, ChatFormatting.BOLD);
    }

    @Nullable
    private static Mob spawnFoe(ServerLevel level, EntityType<?> type, BlockPos pos, ThreatLevel threat, double hpMul, double dmgMul,
                                int gearTier, String genTag, @Nullable String roleTag, @Nullable Component name) {
        Entity raw = type.create(level);
        if (!(raw instanceof Mob mob)) {
            if (raw != null) raw.discard();
            return null;
        }
        RandomSource rnd = level.random;
        mob.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, rnd.nextFloat() * 360.0F, 0.0F);
        equip(mob, gearTier, rnd);
        mob.setPersistenceRequired();
        mob.addTag(TAG_MOB);
        mob.addTag(genTag);
        mob.addTag(DivinePowers.TAG_FOE);
        if (roleTag != null) mob.addTag(roleTag);
        level.addFreshEntity(mob);

        AttributeInstance hp = mob.getAttribute(Attributes.MAX_HEALTH);
        if (hp != null) {
            hp.setBaseValue(Math.max(4.0, Math.round(threat.getTargetHp() * hpMul)));
            mob.setHealth(mob.getMaxHealth());
        }
        GuildScaling.setTrueAttackDamage(mob, threat.getTargetDamage() * dmgMul);
        AttributeInstance armor = mob.getAttribute(Attributes.ARMOR);
        if (armor != null) armor.setBaseValue(Math.max(armor.getBaseValue(), threat.getTargetArmor() * 0.8));
        AttributeInstance tough = mob.getAttribute(Attributes.ARMOR_TOUGHNESS);
        if (tough != null) tough.setBaseValue(Math.max(tough.getBaseValue(), threat.getTargetToughness() * 0.8));
        if (roleTag != null) {
            AttributeInstance kb = mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
            if (kb != null) kb.setBaseValue(Math.max(kb.getBaseValue(), threat.getTargetKbResistance()));
        }
        ThreatLevel.fixThreat(mob, threat);
        if (name != null) {
            mob.setCustomName(name);
            mob.setCustomNameVisible(true);
        }
        return mob;
    }

    /** Equipo de los muertos según el piso: 0 cota/hierro, 1 hierro/diamante, 2 diamante. Nunca lo sueltan. */
    private static void equip(Mob mob, int tier, RandomSource rnd) {
        if (mob.getType() == EntityType.WITCH) return;
        Item[][] armor = {
                {Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE, Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_BOOTS},
                {Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS},
                {Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS}
        };
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (int i = 0; i < 4; i++) {
            if (rnd.nextFloat() < 0.45F + 0.15F * tier) {
                int t = Math.min(2, tier + (rnd.nextFloat() < 0.3F ? 1 : 0));
                mob.setItemSlot(slots[i], new ItemStack(armor[t][i]));
                mob.setDropChance(slots[i], 0.0F);
            }
        }
        boolean archer = mob.getType() == EntityType.SKELETON || mob.getType() == EntityType.STRAY;
        Item weapon = archer ? Items.BOW
                : tier == 0 ? (rnd.nextBoolean() ? Items.STONE_SWORD : Items.IRON_SHOVEL)
                : tier == 1 ? (rnd.nextBoolean() ? Items.IRON_SWORD : Items.IRON_AXE)
                : Items.DIAMOND_SWORD;
        mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(weapon));
        mob.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
    }

    private static void fullSet(Mob mob, Item head, Item chest, Item legs, Item feet, Item weapon) {
        mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(head));
        mob.setItemSlot(EquipmentSlot.CHEST, new ItemStack(chest));
        mob.setItemSlot(EquipmentSlot.LEGS, new ItemStack(legs));
        mob.setItemSlot(EquipmentSlot.FEET, new ItemStack(feet));
        mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(weapon));
        for (EquipmentSlot s : EquipmentSlot.values()) mob.setDropChance(s, 0.0F);
    }

    private static void scale(Mob mob, double s) {
        AttributeInstance a = mob.getAttribute(Attributes.SCALE);
        if (a != null) a.setBaseValue(s);
    }

    /**
     * Un sitio libre en el piso entre {@code zMin} y {@code zMax}: suelo sólido y dos bloques de aire.
     * Si no lo encuentra, cae en el punto de aparición del piso.
     */
    private static BlockPos spotAlong(ServerLevel level, int floorY, int zMin, int zMax, RandomSource rnd) {
        int lo = Math.min(zMin, zMax), hi = Math.max(zMin, zMax);
        for (int tries = 0; tries < 24; tries++) {
            int x = rnd.nextInt(13) - 6;
            int z = lo + rnd.nextInt(Math.max(1, hi - lo + 1));
            for (int y = floorY + 1; y <= floorY + 4; y++) {
                BlockPos p = new BlockPos(x, y, z);
                if (standable(level, p)) return p;
            }
        }
        if (floorY == CatacombsBuilder.FLOOR_1_Y) return CatacombsBuilder.FLOOR_1_SPAWN.offset(0, 0, 4);
        if (floorY == CatacombsBuilder.FLOOR_2_Y) return CatacombsBuilder.FLOOR_2_SPAWN.offset(0, 0, 4);
        return CatacombsBuilder.FLOOR_3_SPAWN.offset(0, 0, 4);
    }

    static int floorOf(Entity e) {
        double y = e.getY();
        if (y > CatacombsBuilder.FLOOR_2_Y + 18) return 1;
        if (y > CatacombsBuilder.FLOOR_3_Y + 18) return 2;
        return 3;
    }

    // =====================================================================================
    // Cofres
    // =====================================================================================

    private static void fillChests(ServerLevel level, int floor, RandomSource rnd) {
        List<BlockPos> chests;
        try {
            chests = CatacombsBuilder.getFloorChestPositions(floor);
        } catch (Exception e) {
            TenseiCraftMod.LOGGER.error("Sin posiciones de cofres para el piso {} de las Catacumbas", floor, e);
            return;
        }
        if (chests == null) return;
        for (BlockPos pos : chests) {
            if (!(level.getBlockEntity(pos) instanceof ChestBlockEntity)) {
                level.setBlock(pos, Blocks.CHEST.defaultBlockState(), 2);
            }
            BlockEntity be = level.getBlockEntity(pos);
            if (!(be instanceof ChestBlockEntity chest)) continue;
            chest.clearContent();
            List<ItemStack> loot = chestLoot(floor, rnd);
            List<Integer> slots = new ArrayList<>();
            for (int i = 0; i < chest.getContainerSize(); i++) slots.add(i);
            Collections.shuffle(slots, new java.util.Random(rnd.nextLong()));
            for (int i = 0; i < loot.size() && i < slots.size(); i++) chest.setItem(slots.get(i), loot.get(i));
            chest.setChanged();
        }
    }

    private static Item randomPrismatic(RandomSource rnd) {
        return switch (rnd.nextInt(5)) {
            case 0 -> ModItems.PRISMATIC_POTION.get();
            case 1 -> ModItems.PRISMATIC_STRENGTH_POTION.get();
            case 2 -> ModItems.PRISMATIC_SWIFTNESS_POTION.get();
            case 3 -> ModItems.PRISMATIC_HEALING_POTION.get();
            default -> ModItems.PRISMATIC_RECOVERY_POTION.get();
        };
    }

    private static final Item[] GEAR_LOW = {
            Items.IRON_SWORD, Items.IRON_AXE, Items.BOW, Items.SHIELD,
            Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS,
            Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE, Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_BOOTS
    };
    private static final Item[] GEAR_MID = {
            Items.IRON_SWORD, Items.IRON_AXE, Items.BOW, Items.CROSSBOW, Items.SHIELD,
            Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS,
            Items.DIAMOND_SWORD, Items.DIAMOND_AXE, Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE,
            Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS
    };

    /** Equipo ya reforjado: se reforja paso a paso como en los Gates (rango F=0 ... B=4). */
    private static ItemStack reforged(Item[] pool, int minRank, int maxRank, RandomSource rnd) {
        ItemStack stack = new ItemStack(pool[rnd.nextInt(pool.length)]);
        if (!ReforgeManager.canReforge(stack)) return stack;
        int target = minRank + rnd.nextInt(maxRank - minRank + 1);
        for (int i = 0; i <= target; i++) {
            if (ReforgeManager.applySuccessfulReforge(stack, rnd).isEmpty()) break;
        }
        return stack;
    }

    private static void addStacks(List<ItemStack> out, Item item, int count) {
        while (count > 0) {
            int n = Math.min(item.getDefaultMaxStackSize(), count);
            out.add(new ItemStack(item, n));
            count -= n;
        }
    }

    private static List<ItemStack> chestLoot(int floor, RandomSource rnd) {
        List<ItemStack> out = new ArrayList<>();
        Item dust = SpellUpgradeHelper.getArcaneEssenceItem();
        switch (floor) {
            case 1 -> {
                addStacks(out, ModItems.TENC.get(), 15 + rnd.nextInt(26));
                int potions = 1 + rnd.nextInt(2);
                for (int i = 0; i < potions; i++) out.add(new ItemStack(randomPrismatic(rnd)));
                if (rnd.nextFloat() < 0.45F) out.add(reforged(GEAR_LOW, 0, 2, rnd));
                addStacks(out, Items.BONE, 2 + rnd.nextInt(5));
                addStacks(out, Items.ARROW, 6 + rnd.nextInt(10));
            }
            case 2 -> {
                addStacks(out, ModItems.TENC.get(), 30 + rnd.nextInt(41));
                if (rnd.nextFloat() < 0.6F) out.add(reforged(GEAR_MID, 2, 3, rnd));
                if (dust != null && dust != Items.AIR) addStacks(out, dust, 8 + rnd.nextInt(9));
                addStacks(out, ModItems.RESONANT_SOUL_CRYSTAL.get(), rnd.nextFloat() < 0.4F ? 2 : 1);
                if (rnd.nextBoolean()) out.add(new ItemStack(randomPrismatic(rnd)));
            }
            default -> {
                addStacks(out, ModItems.TENC.get(), 60 + rnd.nextInt(61));
                addStacks(out, ModItems.ANCIENT_METAL_NUGGET.get(), 8 + rnd.nextInt(9));
                if (rnd.nextFloat() < 0.35F) out.add(new ItemStack(ModItems.ANCIENT_METAL_INGOT.get()));
                if (rnd.nextFloat() < 0.4F) out.add(new ItemStack(ModItems.ANCIENT_METAL_BLUEPRINT.get()));
                if (rnd.nextFloat() < 0.75F) out.add(reforged(GEAR_MID, 4, 4, rnd));
                if (dust != null && dust != Items.AIR) addStacks(out, dust, 12 + rnd.nextInt(9));
            }
        }
        return out;
    }

    // =====================================================================================
    // Guardianes, jefe y barras
    // =====================================================================================

    /** Muerte de un Guardián o del Soberano en las Catacumbas: rompe el sello o purifica el Osario. */
    static void onFoeDeath(ServerLevel level, Mob mob) {
        CatacombsData data = CatacombsData.get(level.getServer());
        if (!mob.getTags().contains(TAG_GEN_PREFIX + data.generation)) return;
        if (mob.getTags().contains(TAG_GUARDIAN_1) && !data.guardian1Defeated) {
            data.guardian1Defeated = true;
            data.setDirty();
            announceFloor(level, 1, Component.translatable("tenseicraft.catacombs.seal_broken.1"));
        } else if (mob.getTags().contains(TAG_GUARDIAN_2) && !data.guardian2Defeated) {
            data.guardian2Defeated = true;
            data.setDirty();
            announceFloor(level, 2, Component.translatable("tenseicraft.catacombs.seal_broken.2"));
        } else if (mob.getTags().contains(TAG_BOSS) && !data.bossDefeated) {
            data.bossDefeated = true;
            data.setDirty();
            for (ServerPlayer p : level.players()) {
                ServerUi.title(p, Component.translatable("tenseicraft.catacombs.boss.defeated.title"),
                        Component.translatable("tenseicraft.catacombs.boss.defeated.subtitle"));
                p.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.0F);
            }
            // Historia (Cap. 1 · Acto 2): quien estaba en el Osario cumple el 1/2 y se abre el Gate Rojo
            List<ServerPlayer> inOssuary = new ArrayList<>();
            for (ServerPlayer p : level.players()) {
                if (floorOf(p) == 3) inOssuary.add(p);
            }
            for (ServerPlayer p : inOssuary) {
                MainStoryEvents.onCatacombsBossDefeated(p);
            }
            openStoryRedGate(level, inOssuary);
        }
    }

    // =====================================================================================
    // Gate Rojo de Historia (Cap. 1 · Acto 2): se abre en el centro del Osario al caer el Soberano
    // =====================================================================================

    private static final DustParticleOptions CRIMSON = new DustParticleOptions(new Vector3f(0.75F, 0.05F, 0.1F), 1.6F);

    private static void openStoryRedGate(ServerLevel level, List<ServerPlayer> witnesses) {
        BlockPos at = CatacombsBuilder.FLOOR_3_BOSS_POS;
        try {
            CatacombsBuilder.placeStoryRedGate(level);
        } catch (Exception e) {
            TenseiCraftMod.LOGGER.error("No se pudo abrir el Gate Rojo del Osario", e);
            return;
        }
        double x = at.getX() + 0.5, y = at.getY() + 1.0, z = at.getZ() + 0.5;
        level.sendParticles(CRIMSON, x, y, z, 80, 0.9, 1.2, 0.9, 0.02);
        level.sendParticles(ParticleTypes.CRIMSON_SPORE, x, y, z, 60, 1.5, 1.5, 1.5, 0.02);
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, x, y, z, 50, 0.6, 1.0, 0.6, 0.05);
        level.playSound(null, at, SoundEvents.END_PORTAL_SPAWN, SoundSource.BLOCKS, 0.7F, 0.6F);
        level.playSound(null, at, SoundEvents.PORTAL_TRIGGER, SoundSource.BLOCKS, 0.8F, 0.8F);
        for (ServerPlayer p : witnesses) {
            p.sendSystemMessage(Component.translatable("tenseicraft.catacombs.story_gate.opened")
                    .withStyle(ChatFormatting.DARK_RED));
        }
        // Mismo título del Soberano caído, con el subtítulo del Gate (un segundo título lo taparía)
        for (ServerPlayer p : witnesses) {
            ServerUi.title(p, Component.translatable("tenseicraft.catacombs.boss.defeated.title"),
                    Component.translatable("tenseicraft.catacombs.story_gate.subtitle"));
            p.playNotifySound(SoundEvents.PORTAL_AMBIENT, SoundSource.BLOCKS, 0.8F, 0.7F);
        }
    }

    /** Al repoblar las Catacumbas el Gate se cierra, para que vuelva a abrirse al vencer de nuevo al Soberano. */
    private static void clearStoryRedGate(ServerLevel level) {
        try {
            CatacombsBuilder.clearStoryRedGate(level);
        } catch (Exception e) {
            TenseiCraftMod.LOGGER.error("No se pudo cerrar el Gate Rojo del Osario", e);
        }
    }

    private static void announceFloor(ServerLevel level, int floor, Component msg) {
        for (ServerPlayer p : level.players()) {
            if (floorOf(p) != floor) continue;
            p.sendSystemMessage(msg);
            p.playNotifySound(SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 0.9F, 0.8F);
        }
    }

    /** Cada medio segundo: barras de jefe para quien esté cerca de un Guardián o del Soberano. */
    static void tickBars(ServerLevel level) {
        String gen = TAG_GEN_PREFIX + CatacombsData.get(level.getServer()).generation;
        for (String tag : List.of(TAG_GUARDIAN_1, TAG_GUARDIAN_2, TAG_BOSS)) {
            Mob foe = null;
            for (ServerPlayer p : level.players()) {
                List<Mob> found = level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(40.0),
                        m -> m.isAlive() && m.getTags().contains(tag) && m.getTags().contains(gen));
                if (!found.isEmpty()) {
                    foe = found.get(0);
                    break;
                }
            }
            ServerBossEvent bar = BARS.get(tag);
            if (foe == null) {
                if (bar != null) bar.removeAllPlayers();
                continue;
            }
            if (bar == null) {
                String key = tag.equals(TAG_BOSS) ? "boss" : tag.equals(TAG_GUARDIAN_1) ? "guardian1" : "guardian2";
                bar = new ServerBossEvent(Component.translatable("tenseicraft.catacombs.mob." + key),
                        tag.equals(TAG_BOSS) ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.PURPLE,
                        BossEvent.BossBarOverlay.NOTCHED_10);
                if (tag.equals(TAG_BOSS)) bar.setDarkenScreen(true);
                BARS.put(tag, bar);
            }
            bar.setProgress(Math.max(0.0F, foe.getHealth() / foe.getMaxHealth()));
            for (ServerPlayer p : level.players()) {
                if (p.distanceToSqr(foe) < 40.0 * 40.0) bar.addPlayer(p);
                else bar.removePlayer(p);
            }
        }
    }

    /** Al salir de la dimensión (o desconectarse) nadie se lleva una barra colgada. */
    static void dropFromBars(ServerPlayer player) {
        for (ServerBossEvent bar : BARS.values()) bar.removePlayer(player);
        LAST_USE.remove(player.getUUID());
    }

    static void clearSession() {
        for (ServerBossEvent bar : BARS.values()) bar.removeAllPlayers();
        BARS.clear();
        LAST_USE.clear();
    }
}
