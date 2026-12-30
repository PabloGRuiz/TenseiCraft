package com.pablo.tenseicraft.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.entities.WindMasterBossEntity;
import com.pablo.tenseicraft.entities.WindMasterNpcEntity;
import com.pablo.tenseicraft.story.KaelenWorldData;
import com.pablo.tenseicraft.world.city.CapitalCityManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.List;

/**
 * Keeps a single Kaelen living in Ciudad Vega (same pattern as ShadowFrogNpcSpawner and Erika): if they do not
 * exist they appear in the Central Plaza, stroll around the city and never despawn. Their UUID is stored in
 * {@link KaelenWorldData} so they are never duplicated while walking through unloaded chunks. While a duel is
 * running Kaelen is the boss ({@link WindMasterBossEntity}); the spawner waits until the duel ends.
 * <p>
 * The old random visits near the player's base (with chat announcements) were removed.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class KaelenVisitingSpawner {

    public static final int RESPAWN_DELAY_TICKS = 2400; // 2 min
    private static final int CHECK_INTERVAL = 100;
    private static final double ACTIVATION_RANGE = 200.0D;
    /** Kaelen strolls within this radius of the city center. */
    private static final int HOME_RADIUS = 40;
    /** Past this distance (and not escorting anybody) Kaelen goes back to the plaza. */
    private static final double RETURN_DISTANCE = 160.0D;

    private KaelenVisitingSpawner() {}

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        ServerLevel overworld = event.getServer().overworld();
        if (overworld == null || overworld.getGameTime() % CHECK_INTERVAL != 0L) return;
        try {
            BlockPos center = homeCenter(overworld);
            boolean anyoneNear = false;
            for (ServerPlayer p : overworld.players()) {
                double dx = p.getX() - center.getX();
                double dz = p.getZ() - center.getZ();
                if (dx * dx + dz * dz <= ACTIVATION_RANGE * ACTIVATION_RANGE) {
                    anyoneNear = true;
                    break;
                }
            }
            if (!anyoneNear) return;
            ensureKaelen(overworld, center);
        } catch (Throwable t) {
            TenseiCraftMod.LOGGER.error("Error in KaelenVisitingSpawner: ", t);
        }
    }

    private static void ensureKaelen(ServerLevel overworld, BlockPos center) {
        KaelenWorldData d = KaelenWorldData.get(overworld);
        long now = overworld.getGameTime();

        // A duel is running: the boss will hand Kaelen back when it ends
        if (d.getDuelBossUuid() != null) {
            Entity boss = overworld.getEntity(d.getDuelBossUuid());
            if (boss instanceof WindMasterBossEntity && boss.isAlive()) return;
            if (boss == null && d.getLastPos() != null && !overworld.isLoaded(d.getLastPos())) return;
            d.setDuelBossUuid(null);
        }

        if (d.getKaelenUuid() != null) {
            Entity e = overworld.getEntity(d.getKaelenUuid());
            if (e instanceof WindMasterNpcEntity kaelen && kaelen.isAlive()) {
                keepHome(overworld, kaelen, center);
                d.setLastPos(kaelen.blockPosition());
                return;
            }
            // Walking through an unloaded chunk (or escorting someone far away): still exists
            if (e == null && d.getLastPos() != null && !overworld.isLoaded(d.getLastPos())) return;
            d.setKaelenUuid(null);
            if (d.getRespawnAt() <= now) d.setRespawnAt(now + RESPAWN_DELAY_TICKS);
        }
        if (now < d.getRespawnAt()) return;

        // Any loose Kaelen (an old visitor, or lost from the registry)? Adopt them.
        List<WindMasterNpcEntity> loose = overworld.getEntitiesOfClass(WindMasterNpcEntity.class,
                new AABB(center).inflate(160.0D, 64.0D, 160.0D), Entity::isAlive);
        if (!loose.isEmpty()) {
            adopt(d, loose.get(0));
            for (int i = 1; i < loose.size(); i++) {
                if (!loose.get(i).isRecruitedCompanion()) loose.get(i).discard();
            }
            return;
        }

        BlockPos plazaProbe = homeSpawnProbe(overworld, center);
        if (!overworld.isLoaded(plazaProbe)) return;
        BlockPos spawn = homeSpawn(overworld);
        WindMasterNpcEntity kaelen = ModEntities.WIND_MASTER_NPC.get().create(overworld);
        if (kaelen == null) return;
        kaelen.moveTo(spawn.getX() + 0.5D, spawn.getY(), spawn.getZ() + 0.5D,
                overworld.getRandom().nextFloat() * 360.0F, 0.0F);
        kaelen.finalizeSpawn(overworld, overworld.getCurrentDifficultyAt(spawn), MobSpawnType.EVENT, null);
        prepareResident(kaelen);
        d.setKaelenUuid(kaelen.getUUID()); // before adding, so the duplicate filter accepts them
        if (!overworld.addFreshEntity(kaelen)) {
            d.setKaelenUuid(null);
            return;
        }
        d.setLastPos(spawn);
        overworld.sendParticles(ParticleTypes.GUST, kaelen.getX(), kaelen.getY() + 1.0D, kaelen.getZ(),
                12, 0.4D, 0.6D, 0.4D, 0.05D);
    }

    /** Resident Kaelen: named, never despawns, never removed when far away. */
    public static void prepareResident(WindMasterNpcEntity kaelen) {
        kaelen.setCustomName(Component.translatable("tenseicraft.npc.wind_master.custom_name"));
        kaelen.setCustomNameVisible(true);
        kaelen.setDespawnDelay(0);
        kaelen.setPersistenceRequired();
    }

    private static void keepHome(ServerLevel overworld, WindMasterNpcEntity kaelen, BlockPos center) {
        if (kaelen.getDespawnDelay() != 0) kaelen.setDespawnDelay(0);
        if (kaelen.isRecruitedCompanion()) {
            if (kaelen.hasRestriction()) kaelen.clearRestriction();
            return;
        }
        kaelen.restrictTo(center, HOME_RADIUS);
        if (kaelen.distanceToSqr(center.getX() + 0.5D, kaelen.getY(), center.getZ() + 0.5D)
                > RETURN_DISTANCE * RETURN_DISTANCE) {
            BlockPos plazaProbe = homeSpawnProbe(overworld, center);
            if (!overworld.isLoaded(plazaProbe)) return;
            BlockPos spawn = homeSpawn(overworld);
            kaelen.getNavigation().stop();
            kaelen.teleportTo(spawn.getX() + 0.5D, spawn.getY(), spawn.getZ() + 0.5D);
        }
    }

    /**
     * Kaelen vive en Altair, en el Patio de los Vientos del Barrio de los Maestros; en mundos sin Altair, en Vega.
     * El centro de su zona de paseo es su pabellón (en Vega, el centro de la ciudad).
     */
    public static BlockPos homeCenter(ServerLevel overworld) {
        BlockPos post = com.pablo.tenseicraft.world.altair.AltairCity.getKaelenPost(overworld);
        return post != null ? post : CapitalCityManager.resolveVegaCenter(overworld);
    }

    private static BlockPos homeSpawnProbe(ServerLevel overworld, BlockPos center) {
        BlockPos post = com.pablo.tenseicraft.world.altair.AltairCity.getKaelenPost(overworld);
        return post != null ? post : center.offset(0, 0, 11);
    }

    private static BlockPos homeSpawn(ServerLevel overworld) {
        BlockPos post = com.pablo.tenseicraft.world.altair.AltairCity.getKaelenPost(overworld);
        return post != null ? post : CapitalCityManager.getCentralPlazaSpawnPos(overworld,
                CapitalCityManager.resolveCapitalBaseY(overworld));
    }

    private static void adopt(KaelenWorldData d, WindMasterNpcEntity kaelen) {
        prepareResident(kaelen);
        d.setKaelenUuid(kaelen.getUUID());
        d.setLastPos(kaelen.blockPosition());
    }

    /** Never two Kaelens: if another one joins while the registered one is alive, the new one is dropped. */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getEntity() instanceof WindMasterBossEntity) && !(event.getEntity() instanceof WindMasterNpcEntity)) return;
        if (!(event.getLevel() instanceof ServerLevel sl) || !sl.dimension().equals(Level.OVERWORLD)) return;
        KaelenWorldData d = KaelenWorldData.get(sl);
        if (event.getEntity() instanceof WindMasterBossEntity boss) {
            // The NPC turned into the boss: remember the duel so the spawner does not make another Kaelen
            if (!boss.getUUID().equals(d.getDuelBossUuid())) d.setDuelBossUuid(boss.getUUID());
            d.setLastPos(boss.blockPosition());
            return;
        }
        if (!(event.getEntity() instanceof WindMasterNpcEntity kaelen)) return;
        if (d.getKaelenUuid() == null) {
            adopt(d, kaelen);
            return;
        }
        if (d.getKaelenUuid().equals(kaelen.getUUID())) {
            prepareResident(kaelen);
            return;
        }
        Entity registered = sl.getEntity(d.getKaelenUuid());
        if (registered instanceof WindMasterNpcEntity && registered.isAlive()) {
            if (!kaelen.isRecruitedCompanion()) event.setCanceled(true);
        } else {
            adopt(d, kaelen);
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof WindMasterNpcEntity kaelen) || !(kaelen.level() instanceof ServerLevel sl)) return;
        KaelenWorldData d = KaelenWorldData.get(sl);
        if (kaelen.getUUID().equals(d.getKaelenUuid())) {
            d.setKaelenUuid(null);
            d.setRespawnAt(sl.getGameTime() + RESPAWN_DELAY_TICKS);
        }
    }
}
