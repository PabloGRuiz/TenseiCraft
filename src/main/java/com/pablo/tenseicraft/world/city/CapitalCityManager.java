package com.pablo.tenseicraft.world.city;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.entities.AdventurerNpcEntity;
import com.pablo.tenseicraft.entities.AliceNpcEntity;
import com.pablo.tenseicraft.entities.CourtMageEntity;
import com.pablo.tenseicraft.entities.ElderWizardNpcEntity;
import com.pablo.tenseicraft.entities.GuildMasterNpcEntity;
import com.pablo.tenseicraft.entities.MeguNpcEntity;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.entities.RedfoxEntity;
import com.pablo.tenseicraft.entities.SpiritualReaperEntity;
import com.pablo.tenseicraft.entities.TownswomanNpcEntity;
import com.pablo.tenseicraft.entities.WorldTravelerNpcEntity;
import com.pablo.tenseicraft.network.ModNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Administra la Ciudad Capital Inicial centrada en (8, 8) y las Súper Ciudades raras del mundo:
 * - Fuerza el spawn global y del primer ingreso justo a las afueras de la Puerta Sur.
 * - Garantiza que todos los NPCs con nombre (Maestro del Gremio, Hechicero Anciano, Megu, Alice y
 *   Viajero de Tierras Lejanas) aparezcan en sus distritos de la Capital.
 * - Puebla las avenidas y distritos con Aldeanos Adultos, Young Villagers y Aventureros.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public class CapitalCityManager {

    public static final int CAPITAL_CENTER_X = 8;
    public static final int CAPITAL_CENTER_Z = 8;
    private static final String SAVED_DATA_KEY = "tenseicraft_capital_city";

    /**
     * Centro real de Ciudad Vega (resuelto en pradera). Las consultas estáticas sin nivel
     * ({@link #isInsideInitialCapital}) lo usan; antes miraban la constante fija y fallaban
     * cuando la ciudad se generaba en otro lugar.
     */
    private static volatile int cachedCenterX = CAPITAL_CENTER_X;
    private static volatile int cachedCenterZ = CAPITAL_CENTER_Z;

    // ---- Registro persistente de residentes de la ciudad ----
    /** Etiqueta (persistentData) con el rol de residente asignado por la ciudad. */
    public static final String TAG_CITY_ROLE = "TenseiCityRole";
    public static final String ROLE_VILLAGER = "villager";
    public static final String ROLE_YOUNG = "young";
    public static final String ROLE_ADVENTURER = "adventurer";
    public static final String ROLE_MAGE = "mage";
    public static final String ROLE_REAPER = "reaper";
    public static final String ROLE_GUILD_MASTER = "guild_master";
    public static final String ROLE_ELDER_WIZARD = "elder_wizard";
    public static final String ROLE_MEGU = "megu";
    public static final String ROLE_ALICE = "alice";
    public static final String ROLE_REDFOX = "redfox";
    public static final String ROLE_WORLD_TRAVELER = "world_traveler";
    public static final String ROLE_ERIKA = "erika";
    public static final String ROLE_TOMPER = "tomper";

    private static final int TARGET_VILLAGERS = 28;
    private static final int TARGET_YOUNG = 18;
    private static final int TARGET_ADVENTURERS = 10;
    private static final int TARGET_MAGES = 4;
    private static final int TARGET_REAPERS = 4;

    /** Tope de residentes por rol (los NPC únicos tienen tope 1). */
    private static int roleCap(String role) {
        return switch (role) {
            case ROLE_VILLAGER -> TARGET_VILLAGERS;
            case ROLE_YOUNG -> TARGET_YOUNG;
            case ROLE_ADVENTURER -> TARGET_ADVENTURERS;
            case ROLE_MAGE -> TARGET_MAGES;
            case ROLE_REAPER -> TARGET_REAPERS;
            default -> 1;
        };
    }

    public static final ResourceKey<Structure> CAPITAL_CITY_KEY = ResourceKey.create(
            Registries.STRUCTURE,
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "capital_city")
    );

    public static final TagKey<Structure> VEGA_CITY_TAG = TagKey.create(
            Registries.STRUCTURE,
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "vega_city")
    );

    private static final List<VillagerProfession> CAPITAL_PROFESSIONS = List.of(
            VillagerProfession.FARMER,
            VillagerProfession.LIBRARIAN,
            VillagerProfession.ARMORER,
            VillagerProfession.WEAPONSMITH,
            VillagerProfession.CLERIC,
            VillagerProfession.BUTCHER,
            VillagerProfession.CARTOGRAPHER,
            VillagerProfession.MASON,
            VillagerProfession.SHEPHERD,
            VillagerProfession.NONE
    );

    public static class CapitalCityData extends SavedData {
        private int baseY = -1;
        private boolean baseYResolved = false;
        private boolean worldSpawnConfigured = false;
        private int vegaCenterX = CAPITAL_CENTER_X;
        private int vegaCenterZ = CAPITAL_CENTER_Z;
        private boolean vegaCenterResolved = false;
        private final Map<String, UUID> assignedGateGuards = new HashMap<>();
        /** Residentes generados por la ciudad, por rol. La población se cuenta aquí y no con las
         *  entidades cargadas, que solo cubren los chunks cercanos al jugador. */
        private final Map<String, Set<UUID>> residents = new HashMap<>();

        public CapitalCityData() {}

        public int residentCount(String role) {
            Set<UUID> set = this.residents.get(role);
            return set == null ? 0 : set.size();
        }

        public boolean isResident(String role, UUID uuid) {
            Set<UUID> set = this.residents.get(role);
            return set != null && set.contains(uuid);
        }

        public void registerResident(String role, UUID uuid) {
            if (role == null || uuid == null) return;
            if (this.residents.computeIfAbsent(role, k -> new HashSet<>()).add(uuid)) {
                this.setDirty();
            }
        }

        public boolean unregisterResident(UUID uuid) {
            if (uuid == null) return false;
            boolean removed = false;
            for (Set<UUID> set : this.residents.values()) {
                removed |= set.remove(uuid);
            }
            if (removed) {
                this.setDirty();
            }
            return removed;
        }

        public static CapitalCityData load(CompoundTag tag, HolderLookup.Provider provider) {
            CapitalCityData data = new CapitalCityData();
            data.baseY = tag.contains("BaseY") ? tag.getInt("BaseY") : -1;
            boolean hasResolvedFlag = tag.contains("BaseYResolved")
                    ? tag.getBoolean("BaseYResolved")
                    : (tag.contains("BaseY") && data.baseY >= 50);
            data.baseYResolved = hasResolvedFlag && data.baseY >= 32;
            data.worldSpawnConfigured = tag.getBoolean("WorldSpawnConfigured");
            if (tag.contains("VegaCenterX") && tag.contains("VegaCenterZ")) {
                data.vegaCenterX = tag.getInt("VegaCenterX");
                data.vegaCenterZ = tag.getInt("VegaCenterZ");
                data.vegaCenterResolved = tag.getBoolean("VegaCenterResolved");
            }
            if (tag.contains("AssignedGateGuards", Tag.TAG_COMPOUND)) {
                CompoundTag guardsTag = tag.getCompound("AssignedGateGuards");
                for (String key : guardsTag.getAllKeys()) {
                    if (guardsTag.hasUUID(key)) {
                        data.assignedGateGuards.put(key, guardsTag.getUUID(key));
                    }
                }
            }
            if (tag.contains("Residents", Tag.TAG_COMPOUND)) {
                CompoundTag resTag = tag.getCompound("Residents");
                for (String role : resTag.getAllKeys()) {
                    ListTag list = resTag.getList(role, Tag.TAG_INT_ARRAY);
                    Set<UUID> set = new HashSet<>();
                    for (Tag t : list) {
                        set.add(NbtUtils.loadUUID(t));
                    }
                    data.residents.put(role, set);
                }
            }
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
            tag.putInt("BaseY", this.baseY);
            tag.putBoolean("BaseYResolved", this.baseYResolved);
            tag.putBoolean("WorldSpawnConfigured", this.worldSpawnConfigured);
            tag.putInt("VegaCenterX", this.vegaCenterX);
            tag.putInt("VegaCenterZ", this.vegaCenterZ);
            tag.putBoolean("VegaCenterResolved", this.vegaCenterResolved);
            CompoundTag guardsTag = new CompoundTag();
            for (var entry : this.assignedGateGuards.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    guardsTag.putUUID(entry.getKey(), entry.getValue());
                }
            }
            tag.put("AssignedGateGuards", guardsTag);
            CompoundTag resTag = new CompoundTag();
            for (var entry : this.residents.entrySet()) {
                ListTag list = new ListTag();
                for (UUID id : entry.getValue()) {
                    list.add(NbtUtils.createUUID(id));
                }
                resTag.put(entry.getKey(), list);
            }
            tag.put("Residents", resTag);
            return tag;
        }

        public int getVegaCenterX() {
            return vegaCenterX;
        }

        public int getVegaCenterZ() {
            return vegaCenterZ;
        }

        public boolean isVegaCenterResolved() {
            return vegaCenterResolved;
        }

        public void setVegaCenter(int cx, int cz) {
            this.vegaCenterX = cx;
            this.vegaCenterZ = cz;
            this.vegaCenterResolved = true;
            this.setDirty();
        }

        public UUID getAssignedGateGuard(String slotKey) {
            return this.assignedGateGuards.get(slotKey);
        }

        public void setAssignedGateGuard(String slotKey, UUID uuid) {
            if (slotKey == null) return;
            if (uuid == null) {
                if (this.assignedGateGuards.remove(slotKey) != null) {
                    this.setDirty();
                }
            } else {
                this.assignedGateGuards.put(slotKey, uuid);
                this.setDirty();
            }
        }

        public boolean clearDeadGateGuard(UUID deadUuid) {
            if (deadUuid == null) return false;
            boolean removed = this.assignedGateGuards.entrySet().removeIf(e -> deadUuid.equals(e.getValue()));
            if (removed) {
                this.setDirty();
            }
            return removed;
        }

        public boolean isGuardAssigned(UUID uuid) {
            return uuid != null && this.assignedGateGuards.containsValue(uuid);
        }

        public int getBaseY() {
            return baseY;
        }

        public boolean isBaseYResolved() {
            return baseYResolved;
        }

        public void setBaseY(int baseY) {
            this.baseY = baseY;
            this.baseYResolved = true;
            this.setDirty();
        }

        public void resetBaseY() {
            this.baseY = -1;
            this.baseYResolved = false;
            this.worldSpawnConfigured = false;
            this.setDirty();
        }

        public boolean isWorldSpawnConfigured() {
            return worldSpawnConfigured;
        }

        public void setWorldSpawnConfigured(boolean configured) {
            this.worldSpawnConfigured = configured;
            this.setDirty();
        }
    }

    public static CapitalCityData getSavedData(ServerLevel overworld) {
        return overworld.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(CapitalCityData::new, CapitalCityData::load),
                SAVED_DATA_KEY
        );
    }

    /**
     * Localiza la Ciudad Vega única en bioma de Pradera (#tenseicraft:plains_city) usando el mismo resolver determinístico
     * que el worldgen y persiste (o autocorrige) su centro exacto.
     */
    public static BlockPos resolveVegaCenter(ServerLevel overworld) {
        CapitalCityData saved = getSavedData(overworld);
        ChunkPos uniqueChunk = CapitalCityStructure.resolveUniqueVegaChunk(overworld);
        int expectedX = uniqueChunk.getMiddleBlockX();
        int expectedZ = uniqueChunk.getMiddleBlockZ();

        if (!saved.isVegaCenterResolved()
                || saved.getVegaCenterX() != expectedX
                || saved.getVegaCenterZ() != expectedZ) {
            TenseiCraftMod.LOGGER.info("Ciudad Vega resuelta en pradera en centro ({}, {}) (previo: {}, {})",
                    expectedX, expectedZ, saved.getVegaCenterX(), saved.getVegaCenterZ());
            saved.setVegaCenter(expectedX, expectedZ);
            saved.resetBaseY();
        }
        cachedCenterX = expectedX;
        cachedCenterZ = expectedZ;
        return new BlockPos(expectedX, Math.max(overworld.getSeaLevel(), saved.getBaseY()), expectedZ);
    }

    public static int getVegaCenterX(ServerLevel overworld) {
        return resolveVegaCenter(overworld).getX();
    }

    public static int getVegaCenterZ(ServerLevel overworld) {
        return resolveVegaCenter(overworld).getZ();
    }

    public static boolean isInsideInitialCapital(BlockPos pos) {
        if (pos == null) return false;
        return isNearInitialCapital(pos, 28);
    }

    /** ¿Está {@code pos} dentro de la ciudad más un margen extra (en bloques)? Usa el centro real resuelto. */
    public static boolean isNearInitialCapital(BlockPos pos, double margin) {
        if (pos == null) return false;
        return Math.hypot(pos.getX() - cachedCenterX, pos.getZ() - cachedCenterZ) <= CapitalCityPieces.CITY_HALF_EXTENT + margin;
    }

    public static boolean isInsideVegaCity(ServerLevel overworld, BlockPos pos) {
        if (pos == null || overworld == null) return false;
        BlockPos center = resolveVegaCenter(overworld);
        return Math.hypot(pos.getX() - center.getX(), pos.getZ() - center.getZ()) <= CapitalCityPieces.CITY_HALF_EXTENT + 28;
    }

    public static int resolveCapitalBaseY(ServerLevel overworld) {
        CapitalCityData saved = getSavedData(overworld);
        if (saved.isBaseYResolved() && saved.getBaseY() >= overworld.getSeaLevel() - 10) {
            return saved.getBaseY();
        }

        BlockPos vegaCenter = resolveVegaCenter(overworld);
        int vcx = vegaCenter.getX();
        int vcz = vegaCenter.getZ();
        int cChunkX = vcx >> 4;
        int cChunkZ = vcz >> 4;

        int resolvedY = -1;
        try {
            var structReg = overworld.registryAccess().registry(Registries.STRUCTURE);
            if (structReg.isPresent()) {
                Structure capStruct = structReg.get().get(CAPITAL_CITY_KEY);
                if (capStruct != null) {
                    StructureStart start = overworld.structureManager().getStartForStructure(
                            SectionPos.of(cChunkX, 0, cChunkZ), capStruct, overworld.getChunk(cChunkX, cChunkZ));
                    if (start != null && start.isValid() && !start.getPieces().isEmpty()) {
                        for (StructurePiece piece : start.getPieces()) {
                            if (piece instanceof CapitalCityPieces.CityPlotPiece) {
                                resolvedY = piece.getBoundingBox().minY() + 26;
                                break;
                            }
                        }
                    }
                }
            }
        } catch (Throwable t) {
            TenseiCraftMod.LOGGER.warn("No se pudo inspeccionar baseY de Ciudad Vega directamente: {}", t.getMessage());
        }

        // Mundos nuevos: la Isla Grande siempre fija la altura de Vega
        if (resolvedY < overworld.getSeaLevel() - 10
                && com.pablo.tenseicraft.world.island.VegaIsland.isEnabled(overworld.getSeed())) {
            resolvedY = com.pablo.tenseicraft.world.island.VegaIsland.baseY(overworld.getSeaLevel());
        }
        if (resolvedY < overworld.getSeaLevel() - 10) {
            int seamX = vcx;
            int seamZ = vcz + 10;
            overworld.getChunk(seamX >> 4, seamZ >> 4);
            resolvedY = Math.max(overworld.getSeaLevel() + 2,
                    overworld.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, seamX, seamZ));
        }

        saved.setBaseY(resolvedY);
        TenseiCraftMod.LOGGER.info("Ciudad Vega baseY resuelto: {} en centro ({}, {})", resolvedY, vcx, vcz);
        if (!saved.isWorldSpawnConfigured()) {
            BlockPos plazaSpawn = getCentralPlazaSpawnPos(overworld, resolvedY);
            overworld.setDefaultSpawnPos(plazaSpawn, 180.0F);
            saved.setWorldSpawnConfigured(true);
        }
        return resolvedY;
    }

    /**
     * Punto de aparición oficial del jugador en la Plaza Central de Ciudad Vega (sendero sur frente al estanque central).
     */
    public static BlockPos getCentralPlazaSpawnPos(ServerLevel overworld, int baseY) {
        BlockPos center = resolveVegaCenter(overworld);
        int px = center.getX();
        int pz = center.getZ() + 11;
        overworld.getChunk(px >> 4, pz >> 4);
        BlockPos walkable = testWalkableColumn(overworld, px, baseY, pz);
        if (walkable != null) {
            return walkable;
        }
        return new BlockPos(px, baseY, pz);
    }

    public static BlockPos getSouthGateSpawnPos(ServerLevel overworld, int baseY) {
        BlockPos center = resolveVegaCenter(overworld);
        int gx = center.getX();
        int gz = center.getZ() + CapitalCityPieces.SOUTH_SPAWN_OFFSET_Z;
        overworld.getChunk(gx >> 4, gz >> 4);
        int topY = overworld.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, gx, gz);
        int safeY = Math.max(baseY, topY);
        if (Math.abs(topY - baseY) <= 4) {
            safeY = baseY;
        }
        return new BlockPos(gx, safeY, gz);
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        ServerLevel overworld = event.getServer().overworld();
        if (overworld != null) {
            int baseY = resolveCapitalBaseY(overworld);
            BlockPos spawn = getCentralPlazaSpawnPos(overworld, baseY);
            overworld.setDefaultSpawnPos(spawn, 180.0F);
            TenseiCraftMod.LOGGER.info("Ciudad Vega configurada (baseY={}, Plaza Central={})", baseY, spawn);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ServerLevel overworld = player.getServer().overworld();
        if (overworld == null) return;

        PlayerRpgData rpgData = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (rpgData == null || rpgData.hasSpawnedAtCapital()) {
            return;
        }

        BlockPos vegaCenter = resolveVegaCenter(overworld);
        int baseY = resolveCapitalBaseY(overworld);
        BlockPos plazaPos = getCentralPlazaSpawnPos(overworld, baseY);
        overworld.getChunk(plazaPos.getX() >> 4, plazaPos.getZ() >> 4);
        overworld.getChunk(vegaCenter.getX() >> 4, vegaCenter.getZ() >> 4);

        player.teleportTo(overworld, plazaPos.getX() + 0.5D, plazaPos.getY() + 0.1D, plazaPos.getZ() + 0.5D,
                Set.of(), 180.0F, 0.0F);
        player.resetFallDistance();
        player.setRespawnPosition(Level.OVERWORLD, plazaPos, 180.0F, true, false);

        rpgData.setHasSpawnedAtCapital(true);
        ModNetworking.syncToPlayer(player);

        // Pre-generar inmediatamente los NPCs con nombre + población inicial alrededor de los distritos
        int initialSpawned = ensureCapitalNpcs(overworld, true);
        TenseiCraftMod.LOGGER.info("Capital Real inicial poblada al ingresar {}: {} NPCs generados (baseY={})",
                player.getName().getString(), initialSpawned, baseY);

        // Bienvenida: título + 1 línea. Los distritos ya se ven en el mapa (M).
        com.pablo.tenseicraft.ui.ServerUi.title(player, Component.translatable("tenseicraft.capital.welcome.header"),
                Component.translatable("tenseicraft.capital.welcome.subtitle"));
        player.sendSystemMessage(Component.translatable("tenseicraft.capital.welcome.short"));
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        ServerLevel overworld = event.getServer().overworld();
        if (overworld == null) return;
        long gameTime = overworld.getGameTime();

        // Cada segundo (20 ticks): poblar suavemente Ciudad Vega si hay alguien cerca
        if (gameTime % 20L == 0L) {
            BlockPos vegaCenter = resolveVegaCenter(overworld);
            boolean anyoneNearCapital = false;
            for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
                if (player.level().dimension().equals(Level.OVERWORLD)) {
                    double dx = player.getX() - vegaCenter.getX();
                    double dz = player.getZ() - vegaCenter.getZ();
                    if ((dx * dx + dz * dz) <= 280.0D * 280.0D) {
                        anyoneNearCapital = true;
                        break;
                    }
                }
            }
            if (anyoneNearCapital) {
                ensureCapitalNpcs(overworld, false);
            }
        }
    }

    public static int ensureCapitalNpcs(ServerLevel overworld) {
        return ensureCapitalNpcs(overworld, false);
    }

    public static int ensureCapitalNpcs(ServerLevel overworld, boolean forceLoadLandmarks) {
        BlockPos vegaCenter = resolveVegaCenter(overworld);
        int baseY = resolveCapitalBaseY(overworld);
        return populateSuperCity(overworld, vegaCenter.getX(), baseY, vegaCenter.getZ(), true, forceLoadLandmarks);
    }

    /**
     * Pobla una Súper Ciudad (Capital Inicial o Súper Ciudad rara) sobre sus calles y plazas despejadas.
     */
    private static int populateSuperCity(ServerLevel overworld, int centerX, int baseY, int centerZ,
                                         boolean isInitialCapital, boolean forceLoadLandmarks) {
        AABB cityBounds = new AABB(
                centerX - CapitalCityPieces.CITY_HALF_EXTENT - 24, baseY - 24, centerZ - CapitalCityPieces.CITY_HALF_EXTENT - 24,
                centerX + CapitalCityPieces.CITY_HALF_EXTENT + 24, baseY + 42, centerZ + CapitalCityPieces.CITY_HALF_EXTENT + 24
        );

        int spawned = 0;

        // Los NPC únicos se rastrean en el registro persistente: solo se regeneran cuando el
        // registrado murió o desapareció, nunca porque su chunk todavía no cargó sus entidades.

        // 1. Maestro del Gremio -> Avenida Norte frente a la Casa del Gremio (0, -2) mirando al Bosque Central
        if (ensureLandmark(overworld, ROLE_GUILD_MASTER, GuildMasterNpcEntity.class, ModEntities.GUILD_MASTER.get(),
                centerX, baseY, centerZ - 30, cityBounds, forceLoadLandmarks) != null) {
            spawned++;
        }

        if (isInitialCapital) {
            // 2. Hechicero Anciano -> Calle del Distrito Arcano frente a la Torre del Mago (-2, -2)
            if (ensureLandmark(overworld, ROLE_ELDER_WIZARD, ElderWizardNpcEntity.class, ModEntities.ELDER_WIZARD.get(),
                    centerX - 40, baseY, centerZ - 30, cityBounds, forceLoadLandmarks) != null) {
                spawned++;
            }

            // 3. Megu la Artesana -> Calle del Distrito Artesanal frente a la Herrería (+2, -2)
            if (ensureLandmark(overworld, ROLE_MEGU, MeguNpcEntity.class, ModEntities.MEGU.get(),
                    centerX + 40, baseY, centerZ - 30, cityBounds, forceLoadLandmarks) != null) {
                spawned++;
            }

            // 4. Alice -> Calle del Distrito de las Sombras frente al Santuario (-2, +2), permanente
            AliceNpcEntity newAlice = ensureLandmark(overworld, ROLE_ALICE, AliceNpcEntity.class, ModEntities.ALICE.get(),
                    centerX - 40, baseY, centerZ + 50, cityBounds, forceLoadLandmarks);
            if (newAlice != null) {
                spawned++;
            }
            for (AliceNpcEntity alice : overworld.getEntitiesOfClass(AliceNpcEntity.class, cityBounds)) {
                if (alice.isVisiting() || alice == newAlice) {
                    alice.setDespawnDelay(0);
                }
            }

            // 5. Viajero de Tierras Lejanas -> Calle del Distrito de las Sombras frente a la Taberna (-1, +2)
            if (ensureLandmark(overworld, ROLE_REDFOX, RedfoxEntity.class, ModEntities.REDFOX.get(),
                    centerX - 20, baseY, centerZ + 50, cityBounds, forceLoadLandmarks) != null) {
                spawned++;
            }

            // 4b. Erika -> pasea por el Distrito Arcano, cerca de la Torre del Mago
            com.pablo.tenseicraft.entities.ErikaEntity erika = ensureLandmark(overworld, ROLE_ERIKA,
                    com.pablo.tenseicraft.entities.ErikaEntity.class, ModEntities.ERIKA.get(),
                    centerX - 40, baseY, centerZ - 10, cityBounds, forceLoadLandmarks);
            if (erika != null) {
                erika.setHome(erika.blockPosition());
                spawned++;
            }

            // 5b. Viajero de Mundos ("???") -> Recibiendo al jugador en la Plaza Central de Ciudad Vega
            BlockPos plazaSpawn = getCentralPlazaSpawnPos(overworld, baseY);
            WorldTravelerNpcEntity wt = ensureLandmark(overworld, ROLE_WORLD_TRAVELER, WorldTravelerNpcEntity.class,
                    ModEntities.WORLD_TRAVELER.get(), plazaSpawn.getX() + 2, baseY, plazaSpawn.getZ() - 1,
                    cityBounds.inflate(24.0D), forceLoadLandmarks);
            if (wt != null) {
                wt.setHomePos(wt.blockPosition());
                spawned++;
            }

            // 5c. Tomper -> Plaza Central, al otro lado de la fuente (pasea sin alejarse de la plaza).
            //     En los mundos con Altair vive en su taller de allí (StarCityPopulation).
            com.pablo.tenseicraft.entities.TomperNpcEntity tomper = com.pablo.tenseicraft.world.altair.AltairCity.getCenter(overworld) != null
                    ? null : ensureLandmark(overworld, ROLE_TOMPER,
                    com.pablo.tenseicraft.entities.TomperNpcEntity.class, ModEntities.TOMPER.get(),
                    plazaSpawn.getX() - 4, baseY, plazaSpawn.getZ() + 3,
                    cityBounds.inflate(24.0D), forceLoadLandmarks);
            if (tomper != null) {
                tomper.setHomePos(tomper.blockPosition());
                spawned++;
            }
        }

        // 6. Población ciudadana distribuida por las avenidas de la ciudad:
        //    - Aldeanos vanilla (adultos con profesión)
        //    - Young Villagers (7 variantes de aspecto de jugador)
        //    - Aventureros patrullando calles y puertas
        int targetVillagers = TARGET_VILLAGERS;
        int targetYoungVillagers = TARGET_YOUNG;
        int targetAdventurers = TARGET_ADVENTURERS;
        int maxSpawnsThisPulse = forceLoadLandmarks ? 12 : (isInitialCapital ? 5 : 4);
        int batchCount = 0;

        CapitalCityData saved = getSavedData(overworld);
        releaseDepartedResidents(overworld, saved, cityBounds);
        // Conteo global desde el registro (antes: solo entidades cargadas -> cada barrio recién
        // visitado parecía vacío y se volvía a llenar, multiplicando la población).
        int existingVillagers = saved.residentCount(ROLE_VILLAGER);
        int existingYoung = saved.residentCount(ROLE_YOUNG);
        int existingAdvs = saved.residentCount(ROLE_ADVENTURER);

        RandomSource rand = overworld.getRandom();
        while (batchCount < maxSpawnsThisPulse) {
            boolean needVillager = existingVillagers < targetVillagers;
            boolean needYoung = existingYoung < targetYoungVillagers;
            boolean needAdv = existingAdvs < targetAdventurers;
            if (!needVillager && !needYoung && !needAdv) {
                break;
            }

            BlockPos streetSpot = pickOpenAvenueSpot(overworld, centerX, baseY, centerZ, rand, forceLoadLandmarks);
            if (streetSpot == null) {
                break;
            }

            if (needVillager && (existingVillagers <= existingYoung || (!needYoung && !needAdv))) {
                Villager villager = EntityType.VILLAGER.create(overworld);
                if (villager != null) {
                    villager.moveTo(streetSpot.getX() + 0.5D, streetSpot.getY(), streetSpot.getZ() + 0.5D,
                            rand.nextFloat() * 360.0F, 0.0F);
                    villager.finalizeSpawn(overworld, overworld.getCurrentDifficultyAt(streetSpot), MobSpawnType.EVENT, null);
                    VillagerProfession prof = CAPITAL_PROFESSIONS.get(rand.nextInt(CAPITAL_PROFESSIONS.size()));
                    villager.setVillagerData(villager.getVillagerData().setProfession(prof));
                    villager.setPersistenceRequired();
                    markResident(saved, villager, ROLE_VILLAGER);
                    overworld.addFreshEntity(villager);
                    existingVillagers++;
                    spawned++;
                    batchCount++;
                    continue;
                }
            }

            if (needYoung) {
                TownswomanNpcEntity young = ModEntities.TOWNSWOMAN_NPC.get().create(overworld);
                if (young != null) {
                    young.moveTo(streetSpot.getX() + 0.5D, streetSpot.getY(), streetSpot.getZ() + 0.5D,
                            rand.nextFloat() * 360.0F, 0.0F);
                    young.finalizeSpawn(overworld, overworld.getCurrentDifficultyAt(streetSpot), MobSpawnType.EVENT, null);
                    young.setPersistenceRequired();
                    markResident(saved, young, ROLE_YOUNG);
                    overworld.addFreshEntity(young);
                    existingYoung++;
                    spawned++;
                    batchCount++;
                    continue;
                }
            }

            if (needAdv) {
                AdventurerNpcEntity adv = ModEntities.ADVENTURER_NPC.get().create(overworld);
                if (adv != null) {
                    adv.moveTo(streetSpot.getX() + 0.5D, streetSpot.getY(), streetSpot.getZ() + 0.5D,
                            rand.nextFloat() * 360.0F, 0.0F);
                    adv.finalizeSpawn(overworld, overworld.getCurrentDifficultyAt(streetSpot), MobSpawnType.EVENT, null);
                    adv.setPersistenceRequired();
                    markResident(saved, adv, ROLE_ADVENTURER);
                    overworld.addFreshEntity(adv);
                    existingAdvs++;
                    spawned++;
                    batchCount++;
                    continue;
                }
            }

            break;
        }

        // 7. Guardianes de las 4 Puertas de la Ciudad (2 aventureros veteranos apostados por puerta)
        spawned += ensureGateGuardians(overworld, centerX, baseY, centerZ, rand, forceLoadLandmarks);

        // 8. Patrulleros de distrito: Magos de la Corte (Distrito Arcano) y Segadores Espirituales (Distrito de las Sombras)
        spawned += ensureDistrictPatrollers(overworld, centerX, baseY, centerZ, cityBounds, rand, isInitialCapital, forceLoadLandmarks);

        return spawned;
    }

    @SubscribeEvent
    public static void onGateGuardDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        if (event.getEntity() instanceof AdventurerNpcEntity adv && adv.isGateGuard()
                && event.getEntity().level() instanceof ServerLevel sl) {
            ServerLevel overworld = sl.getServer().overworld();
            if (overworld != null) {
                getSavedData(overworld).clearDeadGateGuard(adv.getUUID());
            }
        }
    }

    private static int ensureGateGuardians(ServerLevel overworld, int centerX, int baseY, int centerZ,
                                           RandomSource rand, boolean forceLoad) {
        int spawned = 0;
        CapitalCityData saved = getSavedData(overworld);
        int gateDist = CapitalCityPieces.CITY_HALF_EXTENT + 2;
        String[] gateKeys = {"south", "north", "east", "west"};
        int[][] gateCenters = {
                {centerX, centerZ + gateDist, 0},       // south: offsets along X
                {centerX, centerZ - gateDist, 0},       // north: offsets along X
                {centerX + gateDist, centerZ, 1},       // east:  offsets along Z
                {centerX - gateDist, centerZ, 1}        // west:  offsets along Z
        };
        float[] gateYaws = {0.0F, 180.0F, 90.0F, -90.0F};

        AABB wideCityBox = new AABB(
                centerX - CapitalCityPieces.CITY_HALF_EXTENT - 48, baseY - 32, centerZ - CapitalCityPieces.CITY_HALF_EXTENT - 48,
                centerX + CapitalCityPieces.CITY_HALF_EXTENT + 48, baseY + 48, centerZ + CapitalCityPieces.CITY_HALF_EXTENT + 48
        );
        List<AdventurerNpcEntity> loadedGuards = overworld.getEntitiesOfClass(AdventurerNpcEntity.class, wideCityBox)
                .stream().filter(a -> a.isAlive() && a.isGateGuard()).toList();

        int[] sideOffsets = {-3, 3};

        for (int g = 0; g < gateKeys.length; g++) {
            int gx = gateCenters[g][0];
            int gz = gateCenters[g][1];
            boolean offsetAlongZ = gateCenters[g][2] == 1;
            if (!forceLoad && !overworld.isPositionEntityTicking(new BlockPos(gx, baseY, gz))) {
                continue;
            }

            for (int sideIdx = 0; sideIdx < sideOffsets.length; sideIdx++) {
                String slotKey = centerX + "_" + centerZ + "_" + gateKeys[g] + "_" + sideIdx;
                UUID assignedUuid = saved.getAssignedGateGuard(slotKey);

                // Si ya hay un guardia asignado a este puesto, NO re-generarlo hasta que muera
                if (assignedUuid != null) {
                    Entity existing = overworld.getEntity(assignedUuid);
                    if (existing == null || existing.isAlive()) {
                        continue;
                    }
                    // Si está cargado y muerto/eliminado, liberar el puesto para reemplazo
                    saved.setAssignedGateGuard(slotKey, null);
                }

                // Adoptar un guardia existente de esa puerta que aún no tenga puesto registrado (mundos previos)
                AdventurerNpcEntity adoptable = null;
                for (AdventurerNpcEntity candidate : loadedGuards) {
                    if (gateKeys[g].equals(candidate.getGuardGateKey()) && !saved.isGuardAssigned(candidate.getUUID())) {
                        adoptable = candidate;
                        break;
                    }
                }
                if (adoptable != null) {
                    saved.setAssignedGateGuard(slotKey, adoptable.getUUID());
                    continue;
                }

                int px = gx + (offsetAlongZ ? 0 : sideOffsets[sideIdx]);
                int pz = gz + (offsetAlongZ ? sideOffsets[sideIdx] : 0);
                if (forceLoad) {
                    overworld.getChunk(px >> 4, pz >> 4);
                } else if (!overworld.hasChunk(px >> 4, pz >> 4)) {
                    continue;
                }
                BlockPos safePost = findSafeAvenueSpot(overworld, px, baseY, pz, forceLoad);
                if (safePost == null) continue;
                AdventurerNpcEntity guard = ModEntities.ADVENTURER_NPC.get().create(overworld);
                if (guard != null) {
                    guard.moveTo(safePost.getX() + 0.5D, safePost.getY(), safePost.getZ() + 0.5D, gateYaws[g], 0.0F);
                    guard.finalizeSpawn(overworld, overworld.getCurrentDifficultyAt(safePost), MobSpawnType.EVENT, null);
                    guard.configureAsGateGuard(safePost, gateKeys[g],
                            rand.nextBoolean() ? AdventurerRank.B : AdventurerRank.C);
                    overworld.addFreshEntity(guard);
                    saved.setAssignedGateGuard(slotKey, guard.getUUID());
                    spawned++;
                }
            }
        }
        return spawned;
    }

    private static int ensureDistrictPatrollers(ServerLevel overworld, int centerX, int baseY, int centerZ,
                                                AABB cityBounds, RandomSource rand,
                                                boolean isInitialCapital, boolean forceLoad) {
        int spawned = 0;
        int targetMages = isInitialCapital ? 4 : 2;
        int targetReapers = isInitialCapital ? 4 : 2;

        CapitalCityData saved = getSavedData(overworld);
        int existingMages = saved.residentCount(ROLE_MAGE);
        int existingReapers = saved.residentCount(ROLE_REAPER);

        int maxPerPulse = forceLoad ? 4 : 2;
        int count = 0;

        while (existingMages < targetMages && count < maxPerPulse) {
            int tx = (centerX - 40) + rand.nextIntBetweenInclusive(-20, 20);
            int tz = (centerZ - 40) + rand.nextIntBetweenInclusive(-20, 20);
            if (!forceLoad && !overworld.isPositionEntityTicking(new BlockPos(tx, baseY, tz))) {
                break;
            }
            CourtMageEntity mage = spawnOnAvenue(overworld, ModEntities.COURT_MAGE.get(), tx, baseY, tz, forceLoad, ROLE_MAGE);
            if (mage != null) {
                existingMages++;
                spawned++;
                count++;
            } else {
                break;
            }
        }

        while (existingReapers < targetReapers && count < maxPerPulse) {
            int tx = (centerX - 40) + rand.nextIntBetweenInclusive(-20, 20);
            int tz = (centerZ + 40) + rand.nextIntBetweenInclusive(-20, 20);
            if (!forceLoad && !overworld.isPositionEntityTicking(new BlockPos(tx, baseY, tz))) {
                break;
            }
            SpiritualReaperEntity reaper = spawnOnAvenue(overworld, ModEntities.SPIRITUAL_REAPER.get(), tx, baseY, tz, forceLoad, ROLE_REAPER);
            if (reaper != null) {
                existingReapers++;
                spawned++;
                count++;
            } else {
                break;
            }
        }
        return spawned;
    }

    private static BlockPos pickOpenAvenueSpot(ServerLevel level, int centerX, int baseY, int centerZ,
                                               RandomSource rand, boolean forceLoad) {
        // Las costuras entre celdas de 20x20 están en offset {-70, -50, -30, -10, +10, +30, +50, +70},
        // formando avenidas despejadas de 4 bloques de ancho en toda la ciudad.
        for (int attempt = 0; attempt < 24; attempt++) {
            int seamIdx = rand.nextIntBetweenInclusive(-4, 5);
            int seamOffset = seamIdx * CapitalCityPieces.CELL_SIZE - 10;
            int alongOffset = rand.nextIntBetweenInclusive(-95, 95);
            int sx;
            int sz;
            if (rand.nextBoolean()) {
                sx = centerX + seamOffset + rand.nextIntBetweenInclusive(-1, 1);
                sz = centerZ + alongOffset;
            } else {
                sx = centerX + alongOffset;
                sz = centerZ + seamOffset + rand.nextIntBetweenInclusive(-1, 1);
            }

            if (Math.hypot(sx - centerX, sz - centerZ) > CapitalCityPieces.WALL_INNER_RADIUS - 12.0D) {
                continue;
            }
            if (forceLoad) {
                level.getChunk(sx >> 4, sz >> 4);
            } else if (!level.isPositionEntityTicking(new BlockPos(sx, baseY, sz))) {
                continue;
            }

            BlockPos valid = testWalkableColumn(level, sx, baseY, sz);
            if (valid != null) {
                return valid;
            }
        }
        return null;
    }

    // =========================================================================
    // Registro de residentes (evita la sobrepoblación de la ciudad)
    // =========================================================================

    private static void markResident(CapitalCityData saved, Entity entity, String role) {
        entity.getPersistentData().putString(TAG_CITY_ROLE, role);
        saved.registerResident(role, entity.getUUID());
    }

    /**
     * Garantiza un NPC único de la ciudad. Solo genera uno nuevo si no hay ninguno registrado
     * y el chunk de su puesto ya tiene sus entidades cargadas (si no, el "no hay ninguno"
     * podría ser solo que todavía no terminó de cargar).
     */
    private static <T extends Mob> T ensureLandmark(ServerLevel overworld, String role, Class<T> cls, EntityType<T> type,
                                                    int x, int baseY, int z, AABB searchBounds, boolean forceLoad) {
        CapitalCityData saved = getSavedData(overworld);
        if (saved.residentCount(role) > 0) return null;
        BlockPos post = new BlockPos(x, baseY, z);
        if (!forceLoad && !(overworld.isPositionEntityTicking(post)
                && overworld.areEntitiesLoaded(ChunkPos.asLong(post)))) {
            return null;
        }
        // Adoptar uno ya existente sin registrar (mundos anteriores a este registro)
        List<T> existing = overworld.getEntitiesOfClass(cls, searchBounds, Entity::isAlive);
        if (!existing.isEmpty()) {
            markResident(saved, existing.get(0), role);
            return null;
        }
        return spawnOnAvenue(overworld, type, x, baseY, z, forceLoad, role);
    }

    /** Las aldeanas contratadas y los aventureros reclutados dejan de contar como población de la ciudad. */
    private static void releaseDepartedResidents(ServerLevel overworld, CapitalCityData saved, AABB cityBounds) {
        for (TownswomanNpcEntity tw : overworld.getEntitiesOfClass(TownswomanNpcEntity.class, cityBounds,
                e -> e.getWorkerStatus() != TownswomanNpcEntity.WorkerStatus.CIVILIAN
                        && e.getPersistentData().contains(TAG_CITY_ROLE))) {
            saved.unregisterResident(tw.getUUID());
            tw.getPersistentData().remove(TAG_CITY_ROLE);
        }
        for (AdventurerNpcEntity adv : overworld.getEntitiesOfClass(AdventurerNpcEntity.class, cityBounds,
                e -> e.isHired() && e.getPersistentData().contains(TAG_CITY_ROLE))) {
            saved.unregisterResident(adv.getUUID());
            adv.getPersistentData().remove(TAG_CITY_ROLE);
        }
    }

    /** Un residente marcado que entra al mundo sin estar registrado se adopta si hay cupo; si no, sobra. */
    @SubscribeEvent
    public static void onResidentJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel sl) || sl.dimension() != Level.OVERWORLD) return;
        Entity entity = event.getEntity();
        String role = entity.getPersistentData().getString(TAG_CITY_ROLE);
        if (role.isEmpty()) return;
        CapitalCityData saved = getSavedData(sl);
        if (saved.isResident(role, entity.getUUID())) return;
        if (saved.residentCount(role) < roleCap(role)) {
            saved.registerResident(role, entity.getUUID());
        } else {
            event.setCanceled(true);
        }
    }

    /** Libera el cupo cuando un residente muere, se descarta (p. ej. se convierte en zombi) o cambia de dimensión. */
    @SubscribeEvent
    public static void onResidentLeave(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel sl)) return;
        Entity entity = event.getEntity();
        if (!entity.getPersistentData().contains(TAG_CITY_ROLE)) return;
        Entity.RemovalReason reason = entity.getRemovalReason();
        if (reason == null) return;
        // Alice conserva su puesto mientras escolta a alguien en otro mundo: al terminar regresa a la ciudad
        boolean escortTrip = reason == Entity.RemovalReason.CHANGED_DIMENSION && entity instanceof AliceNpcEntity;
        if (sl.dimension() != Level.OVERWORLD ? !reason.shouldDestroy() : escortTrip) return;
        if (reason.shouldDestroy() || reason == Entity.RemovalReason.CHANGED_DIMENSION) {
            getSavedData(sl.getServer().overworld()).unregisterResident(entity.getUUID());
        }
    }

    /** Puesto de Alice en el Distrito de las Sombras. */
    public static BlockPos getAlicePost(ServerLevel overworld) {
        BlockPos center = resolveVegaCenter(overworld);
        return new BlockPos(center.getX() - 40, resolveCapitalBaseY(overworld), center.getZ() + 50);
    }

    /** Los aldeanos de la ciudad no se reproducen: la población la controla el registro. */
    @SubscribeEvent
    public static void onResidentBreed(BabyEntitySpawnEvent event) {
        if ((event.getParentA() != null && event.getParentA().getPersistentData().contains(TAG_CITY_ROLE))
                || (event.getParentB() != null && event.getParentB().getPersistentData().contains(TAG_CITY_ROLE))) {
            event.setCanceled(true);
        }
    }

    private static <T extends Mob> T spawnOnAvenue(ServerLevel level, EntityType<T> type,
                                                   int targetX, int baseY, int targetZ, boolean forceLoad,
                                                   String role) {
        if (forceLoad) {
            level.getChunk(targetX >> 4, targetZ >> 4);
        } else if (!level.hasChunk(targetX >> 4, targetZ >> 4)) {
            return null;
        }

        BlockPos safePos = findSafeAvenueSpot(level, targetX, baseY, targetZ, forceLoad);
        if (safePos == null) {
            return null;
        }
        T entity = type.create(level);
        if (entity == null) {
            return null;
        }
        entity.moveTo(safePos.getX() + 0.5D, safePos.getY(), safePos.getZ() + 0.5D,
                level.getRandom().nextFloat() * 360.0F, 0.0F);
        entity.finalizeSpawn(level, level.getCurrentDifficultyAt(safePos), MobSpawnType.EVENT, null);
        entity.setPersistenceRequired();
        if (role != null) {
            markResident(getSavedData(level), entity, role);
        }
        level.addFreshEntity(entity);
        return entity;
    }

    private static BlockPos findSafeAvenueSpot(ServerLevel level, int cx, int baseY, int cz, boolean forceLoad) {
        int[][] offsets = {
                {0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1},
                {2, 0}, {-2, 0}, {0, 2}, {0, -2},
                {4, 0}, {-4, 0}, {0, 4}, {0, -4},
                {6, 2}, {-6, 2}, {2, 6}, {-2, -6}
        };
        for (int[] off : offsets) {
            int x = cx + off[0];
            int z = cz + off[1];
            if (forceLoad) {
                level.getChunk(x >> 4, z >> 4);
            } else if (!level.hasChunk(x >> 4, z >> 4)) {
                continue;
            }
            BlockPos cand = testWalkableColumn(level, x, baseY, z);
            if (cand != null) {
                return cand;
            }
        }
        return null;
    }

    private static BlockPos testWalkableColumn(ServerLevel level, int x, int baseY, int z) {
        BlockPos base = new BlockPos(x, baseY, z);
        if (!level.hasChunkAt(base)) return null;
        for (int dy = -3; dy <= 6; dy++) {
            BlockPos feet = base.above(dy);
            if (isWalkableSpot(level, feet)) {
                return feet;
            }
        }
        int surfY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (Math.abs(surfY - baseY) <= 16) {
            BlockPos surfFeet = new BlockPos(x, surfY, z);
            if (isWalkableSpot(level, surfFeet)) {
                return surfFeet;
            }
            BlockPos surfAbove = surfFeet.above();
            if (isWalkableSpot(level, surfAbove)) {
                return surfAbove;
            }
        }
        return null;
    }

    private static boolean isWalkableSpot(ServerLevel level, BlockPos feet) {
        BlockState ground = level.getBlockState(feet.below());
        BlockState s1 = level.getBlockState(feet);
        BlockState s2 = level.getBlockState(feet.above());
        return ground.blocksMotion() && ground.getFluidState().isEmpty()
                && (s1.isAir() || s1.getCollisionShape(level, feet).isEmpty()) && s1.getFluidState().isEmpty()
                && (s2.isAir() || s2.getCollisionShape(level, feet.above()).isEmpty()) && s2.getFluidState().isEmpty();
    }

    public static boolean teleportToDistrict(ServerPlayer player, String target) {
        ServerLevel overworld = player.getServer().overworld();
        BlockPos center = resolveVegaCenter(overworld);
        int cx = center.getX();
        int cz = center.getZ();
        int baseY = resolveCapitalBaseY(overworld);
        BlockPos dest = switch (target.toLowerCase(Locale.ROOT)) {
            case "gate", "puerta" -> getSouthGateSpawnPos(overworld, baseY);
            case "center", "centro" -> new BlockPos(cx, baseY, cz + 10);
            case "guild", "gremio" -> new BlockPos(cx, baseY, cz - 30);
            case "arcane", "arcano", "mago" -> new BlockPos(cx - 40, baseY, cz - 30);
            case "artisan", "artesanal", "megu" -> new BlockPos(cx + 40, baseY, cz - 30);
            case "shadow", "sombras", "alice", "viajero" -> new BlockPos(cx - 30, baseY, cz + 50);
            default -> null;
        };
        if (dest == null) return false;
        overworld.getChunk(dest.getX() >> 4, dest.getZ() >> 4);
        BlockPos safe = testWalkableColumn(overworld, dest.getX(), dest.getY(), dest.getZ());
        if (safe == null) safe = dest;
        float yaw = "gate".equalsIgnoreCase(target) || "puerta".equalsIgnoreCase(target) ? 180.0F : 0.0F;
        player.teleportTo(overworld, safe.getX() + 0.5D, safe.getY() + 0.1D, safe.getZ() + 0.5D, Set.of(), yaw, 0.0F);
        player.resetFallDistance();
        return true;
    }
}
