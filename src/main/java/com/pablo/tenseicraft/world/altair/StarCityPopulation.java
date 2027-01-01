package com.pablo.tenseicraft.world.altair;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.entities.AdventurerNpcEntity;
import com.pablo.tenseicraft.entities.KingNovaEntity;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.entities.TomperNpcEntity;
import com.pablo.tenseicraft.entities.TownswomanNpcEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Habitantes de Altair y Polaris: aldeanos comunes, aldeanos jóvenes ({@link TownswomanNpcEntity}) y aventureros
 * paseando por las avenidas, más Tomper en su taller del Barrio de los Maestros de Altair.
 * Igual que en Vega, la población la lleva un registro persistente (cada residente cuenta aunque su chunk esté
 * descargado), así no se multiplica al ir y volver.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class StarCityPopulation {

    private static final String DATA_NAME = "tenseicraft_star_city_population";
    /** Marca en la entidad: "ciudad:rol". Distinta de la de Vega para que cada registro lleve lo suyo. */
    public static final String TAG_RESIDENT = "TenseiStarCityResident";

    private static final int CHECK_INTERVAL = 200;
    private static final double ACTIVATION_RANGE = 180.0D;
    private static final int MAX_SPAWNS_PER_PULSE = 4;

    private static final String ROLE_VILLAGER = "villager";
    private static final String ROLE_YOUNG = "young";
    private static final String ROLE_ADVENTURER = "adventurer";

    private static final List<VillagerProfession> PROFESSIONS = List.of(
            VillagerProfession.FARMER, VillagerProfession.LIBRARIAN, VillagerProfession.ARMORER,
            VillagerProfession.WEAPONSMITH, VillagerProfession.CLERIC, VillagerProfession.BUTCHER,
            VillagerProfession.CARTOGRAPHER, VillagerProfession.MASON, VillagerProfession.SHEPHERD,
            VillagerProfession.FLETCHER, VillagerProfession.NONE);

    private record City(String id, int villagers, int young, int adventurers) {}

    private static final City ALTAIR = new City(AltairCity.ZONE_ID, 16, 10, 6);
    private static final City POLARIS = new City(PolarisCity.ZONE_ID, 24, 14, 10);

    private StarCityPopulation() {}

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        ServerLevel overworld = event.getServer().overworld();
        if (overworld == null || overworld.getGameTime() % CHECK_INTERVAL != 0L) return;
        try {
            for (City city : new City[]{ALTAIR, POLARIS}) {
                CityZones.CityZone zone = CityZones.getZone(overworld.getSeed(), city.id());
                if (zone == null || !isEnabled(overworld, city)) continue;
                if (!playerNear(overworld, zone)) continue;
                PopulationData data = data(overworld);
                if (city == ALTAIR) ensureTomper(overworld, zone, data);
                else ensureKing(overworld);
                populate(overworld, zone, city, data);
            }
        } catch (Throwable t) {
            TenseiCraftMod.LOGGER.error("Error in StarCityPopulation: ", t);
        }
    }

    private static boolean isEnabled(ServerLevel overworld, City city) {
        return city == ALTAIR ? AltairCity.isEnabled(overworld.getSeed()) : PolarisCity.isEnabled(overworld.getSeed());
    }

    private static boolean playerNear(ServerLevel overworld, CityZones.CityZone zone) {
        for (ServerPlayer p : overworld.players()) {
            double dx = p.getX() - zone.centerX();
            double dz = p.getZ() - zone.centerZ();
            if (dx * dx + dz * dz <= ACTIVATION_RANGE * ACTIVATION_RANGE) return true;
        }
        return false;
    }

    private static AABB bounds(CityZones.CityZone zone) {
        int r = zone.wallRadius() + 8;
        return new AABB(zone.centerX() - r, zone.baseY() - 16, zone.centerZ() - r,
                zone.centerX() + r, zone.baseY() + 32, zone.centerZ() + r);
    }

    // ------------------------------------------------------------------ Tomper

    private static void ensureTomper(ServerLevel overworld, CityZones.CityZone zone, PopulationData data) {
        BlockPos post = AltairMastersQuarter.post(zone.centerPos(), AltairMastersQuarter.TOMPER_DX, AltairMastersQuarter.TOMPER_DZ);
        if (data.tomper != null) {
            Entity e = overworld.getEntity(data.tomper);
            if (e instanceof TomperNpcEntity t && t.isAlive()) {
                if (t.getHomePos() == null) t.setHomePos(post);
                return;
            }
            // Puede estar en un chunk descargado: solo se olvida si su puesto está cargado y no aparece
            if (e == null && !isLoaded(overworld, post)) return;
            data.tomper = null;
            data.setDirty();
        }
        if (!isLoaded(overworld, post)) return;
        List<TomperNpcEntity> loose = overworld.getEntitiesOfClass(TomperNpcEntity.class, bounds(zone), Entity::isAlive);
        if (!loose.isEmpty()) {
            data.tomper = loose.get(0).getUUID();
            loose.get(0).setHomePos(post);
            data.setDirty();
            return;
        }
        TomperNpcEntity tomper = ModEntities.TOMPER.get().create(overworld);
        if (tomper == null) return;
        BlockPos spot = walkable(overworld, post.getX(), zone.baseY(), post.getZ());
        if (spot == null) spot = post;
        tomper.moveTo(spot.getX() + 0.5D, spot.getY(), spot.getZ() + 0.5D, -90.0F, 0.0F);
        tomper.finalizeSpawn(overworld, overworld.getCurrentDifficultyAt(spot), MobSpawnType.EVENT, null);
        tomper.setPersistenceRequired();
        tomper.setHomePos(post);
        data.tomper = tomper.getUUID();
        data.setDirty();
        overworld.addFreshEntity(tomper);
    }

    // ------------------------------------------------------------------ El rey

    /** El rey no se mueve de su trono: si el Salón está cargado y no está allí, aparece. */
    private static void ensureKing(ServerLevel overworld) {
        BlockPos throne = PolarisCity.getKingThroneRoomPos(overworld);
        if (throne == null || !isLoaded(overworld, throne)) return;
        List<KingNovaEntity> kings = overworld.getEntitiesOfClass(KingNovaEntity.class, new AABB(throne).inflate(24.0D), Entity::isAlive);
        for (int i = 1; i < kings.size(); i++) kings.get(i).discard();
        if (!kings.isEmpty()) {
            if (kings.get(0).distanceToSqr(throne.getX() + 0.5D, throne.getY(), throne.getZ() + 0.5D) > 4.0D) {
                kings.get(0).moveTo(throne.getX() + 0.5D, throne.getY(), throne.getZ() + 0.5D, 180.0F, 0.0F);
            }
            return;
        }
        // El castillo se construye por partes: se espera a que haya suelo bajo el trono
        if (walkable(overworld, throne.getX(), throne.getY(), throne.getZ()) == null) return;
        KingNovaEntity king = ModEntities.KING_NOVA.get().create(overworld);
        if (king == null) return;
        king.moveTo(throne.getX() + 0.5D, throne.getY(), throne.getZ() + 0.5D, 180.0F, 0.0F);
        overworld.addFreshEntity(king);
    }

    // ------------------------------------------------------------------ Población común

    private static void populate(ServerLevel overworld, CityZones.CityZone zone, City city, PopulationData data) {
        releaseDeparted(overworld, zone, city, data);
        int villagers = data.count(city.id(), ROLE_VILLAGER);
        int young = data.count(city.id(), ROLE_YOUNG);
        int advs = data.count(city.id(), ROLE_ADVENTURER);
        RandomSource rand = overworld.getRandom();

        for (int spawned = 0; spawned < MAX_SPAWNS_PER_PULSE; ) {
            boolean needV = villagers < city.villagers();
            boolean needY = young < city.young();
            boolean needA = advs < city.adventurers();
            if (!needV && !needY && !needA) return;
            BlockPos spot = pickStreetSpot(overworld, zone, rand);
            if (spot == null) return;

            if (needV && (villagers <= young || (!needY && !needA))) {
                Villager v = EntityType.VILLAGER.create(overworld);
                if (v == null) return;
                place(overworld, v, spot, rand);
                v.setVillagerData(v.getVillagerData().setProfession(PROFESSIONS.get(rand.nextInt(PROFESSIONS.size()))));
                register(overworld, data, city, v, ROLE_VILLAGER);
                villagers++;
            } else if (needY && (young <= advs || !needA)) {
                TownswomanNpcEntity y = ModEntities.TOWNSWOMAN_NPC.get().create(overworld);
                if (y == null) return;
                place(overworld, y, spot, rand);
                register(overworld, data, city, y, ROLE_YOUNG);
                young++;
            } else {
                AdventurerNpcEntity a = ModEntities.ADVENTURER_NPC.get().create(overworld);
                if (a == null) return;
                place(overworld, a, spot, rand);
                register(overworld, data, city, a, ROLE_ADVENTURER);
                advs++;
            }
            spawned++;
        }
    }

    private static void place(ServerLevel overworld, Mob mob, BlockPos spot, RandomSource rand) {
        mob.moveTo(spot.getX() + 0.5D, spot.getY(), spot.getZ() + 0.5D, rand.nextFloat() * 360.0F, 0.0F);
        mob.finalizeSpawn(overworld, overworld.getCurrentDifficultyAt(spot), MobSpawnType.EVENT, null);
        mob.setPersistenceRequired();
    }

    private static void register(ServerLevel overworld, PopulationData data, City city, Mob mob, String role) {
        mob.getPersistentData().putString(TAG_RESIDENT, city.id() + ":" + role);
        data.add(city.id(), role, mob.getUUID());
        overworld.addFreshEntity(mob);
    }

    /** Las aldeanas contratadas y los aventureros reclutados dejan de contar como población. */
    private static void releaseDeparted(ServerLevel overworld, CityZones.CityZone zone, City city, PopulationData data) {
        AABB box = bounds(zone);
        for (TownswomanNpcEntity tw : overworld.getEntitiesOfClass(TownswomanNpcEntity.class, box,
                e -> e.getWorkerStatus() != TownswomanNpcEntity.WorkerStatus.CIVILIAN && e.getPersistentData().contains(TAG_RESIDENT))) {
            data.remove(tw.getUUID());
            tw.getPersistentData().remove(TAG_RESIDENT);
        }
        for (AdventurerNpcEntity adv : overworld.getEntitiesOfClass(AdventurerNpcEntity.class, box,
                e -> e.isHired() && e.getPersistentData().contains(TAG_RESIDENT))) {
            data.remove(adv.getUUID());
            adv.getPersistentData().remove(TAG_RESIDENT);
        }
    }

    /** Un punto libre en una avenida (norte-sur, este-oeste o el anillo) con su chunk activo. */
    @Nullable
    private static BlockPos pickStreetSpot(ServerLevel overworld, CityZones.CityZone zone, RandomSource rand) {
        int wallR = zone.wallRadius();
        for (int attempt = 0; attempt < 20; attempt++) {
            int along = rand.nextIntBetweenInclusive(-(wallR - 8), wallR - 8);
            int across = rand.nextIntBetweenInclusive(-2, 2);
            int dx;
            int dz;
            switch (rand.nextInt(4)) {
                case 0 -> { dx = across; dz = along; }                     // avenida norte-sur
                case 1 -> { dx = along; dz = across; }                     // avenida este-oeste
                case 2 -> { dx = (rand.nextBoolean() ? 82 : -82) + across / 2; dz = rand.nextIntBetweenInclusive(-82, 82); }
                default -> { dz = (rand.nextBoolean() ? 82 : -82) + across / 2; dx = rand.nextIntBetweenInclusive(-82, 82); }
            }
            if (Math.abs(dx) <= 18 && Math.abs(dz) <= 18 && rand.nextInt(3) != 0) continue; // no amontonar la plaza
            int x = zone.centerX() + dx;
            int z = zone.centerZ() + dz;
            if (!isLoaded(overworld, new BlockPos(x, zone.baseY(), z))) continue;
            BlockPos spot = walkable(overworld, x, zone.baseY(), z);
            if (spot != null) return spot;
        }
        return null;
    }

    private static boolean isLoaded(ServerLevel overworld, BlockPos pos) {
        return overworld.isPositionEntityTicking(pos) && overworld.areEntitiesLoaded(ChunkPos.asLong(pos));
    }

    @Nullable
    private static BlockPos walkable(ServerLevel level, int x, int baseY, int z) {
        for (int y = baseY + 3; y >= baseY - 2; y--) {
            BlockPos feet = new BlockPos(x, y, z);
            BlockState below = level.getBlockState(feet.below());
            if (below.isAir() || !below.getFluidState().isEmpty()) continue;
            if (level.getBlockState(feet).isAir() && level.getBlockState(feet.above()).isAir()) return feet;
        }
        return null;
    }

    // ------------------------------------------------------------------ registro

    /** Libera el cupo cuando un residente muere o se descarta (p. ej. un aldeano convertido en zombi). */
    @SubscribeEvent
    public static void onResidentLeave(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel sl)) return;
        Entity entity = event.getEntity();
        boolean resident = entity.getPersistentData().contains(TAG_RESIDENT);
        if (!resident && !(entity instanceof TomperNpcEntity)) return;
        Entity.RemovalReason reason = entity.getRemovalReason();
        if (reason == null || !(reason.shouldDestroy() || reason == Entity.RemovalReason.CHANGED_DIMENSION)) return;
        ServerLevel overworld = sl.getServer().overworld();
        if (sl.dimension() != Level.OVERWORLD && !reason.shouldDestroy()) return;
        PopulationData data = data(overworld);
        if (resident) data.remove(entity.getUUID());
        if (entity.getUUID().equals(data.tomper)) {
            data.tomper = null;
            data.setDirty();
        }
    }

    /** Las casas vanilla traen camas: los residentes no se reproducen, la población la controla el registro. */
    @SubscribeEvent
    public static void onResidentBreed(net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent event) {
        if ((event.getParentA() != null && event.getParentA().getPersistentData().contains(TAG_RESIDENT))
                || (event.getParentB() != null && event.getParentB().getPersistentData().contains(TAG_RESIDENT))) {
            event.setCanceled(true);
        }
    }

    private static PopulationData data(ServerLevel overworld) {
        return overworld.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(PopulationData::new, PopulationData::load), DATA_NAME);
    }

    public static final class PopulationData extends SavedData {
        /** "ciudad:rol" -> residentes */
        final Map<String, Set<UUID>> residents = new HashMap<>();
        @Nullable UUID tomper;

        int count(String city, String role) {
            Set<UUID> set = residents.get(city + ":" + role);
            return set == null ? 0 : set.size();
        }

        void add(String city, String role, UUID id) {
            residents.computeIfAbsent(city + ":" + role, k -> new HashSet<>()).add(id);
            setDirty();
        }

        void remove(UUID id) {
            for (Set<UUID> set : residents.values()) {
                if (set.remove(id)) setDirty();
            }
        }

        static PopulationData load(CompoundTag tag, HolderLookup.Provider provider) {
            PopulationData d = new PopulationData();
            CompoundTag res = tag.getCompound("Residents");
            for (String key : res.getAllKeys()) {
                Set<UUID> set = new HashSet<>();
                for (Tag t : res.getList(key, Tag.TAG_INT_ARRAY)) set.add(NbtUtils.loadUUID(t));
                d.residents.put(key, set);
            }
            if (tag.hasUUID("Tomper")) d.tomper = tag.getUUID("Tomper");
            return d;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
            CompoundTag res = new CompoundTag();
            for (Map.Entry<String, Set<UUID>> e : residents.entrySet()) {
                ListTag list = new ListTag();
                for (UUID id : e.getValue()) list.add(NbtUtils.createUUID(id));
                res.put(e.getKey(), list);
            }
            tag.put("Residents", res);
            if (tomper != null) tag.putUUID("Tomper", tomper);
            return tag;
        }
    }
}
