package com.pablo.tenseicraft.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.entities.AlchemistNpcEntity;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.world.city.CapitalCityManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * Mantiene vivo al Alquimista en Ciudad Vega (tanto en mundos nuevos como en mundos ya generados).
 * Si muere, reaparece tras 1 minuto. Guarda su UUID en SavedData para no duplicarlo.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class AlchemistNpcSpawner {

    private static final int CHECK_INTERVAL = 120;
    private static final int RESPAWN_DELAY_TICKS = 1200;
    private static final double ACTIVATION_RANGE = 200.0D;

    private AlchemistNpcSpawner() {}

    public static final class AlchemistData extends SavedData {
        @Nullable UUID npcUuid;
        @Nullable BlockPos lastPos;
        long respawnAt = 0L;

        static AlchemistData load(CompoundTag tag, HolderLookup.Provider provider) {
            AlchemistData d = new AlchemistData();
            if (tag.hasUUID("Npc")) d.npcUuid = tag.getUUID("Npc");
            d.lastPos = NbtUtils.readBlockPos(tag, "LastPos").orElse(null);
            d.respawnAt = tag.getLong("RespawnAt");
            return d;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
            if (npcUuid != null) tag.putUUID("Npc", npcUuid);
            if (lastPos != null) tag.put("LastPos", NbtUtils.writeBlockPos(lastPos));
            tag.putLong("RespawnAt", respawnAt);
            return tag;
        }
    }

    private static AlchemistData data(ServerLevel overworld) {
        return overworld.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(AlchemistData::new, AlchemistData::load), "tenseicraft_alchemist_npc");
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        ServerLevel overworld = event.getServer().overworld();
        if (overworld == null || overworld.getGameTime() % CHECK_INTERVAL != 0L) return;

        BlockPos center = CapitalCityManager.resolveVegaCenter(overworld);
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
        ensureAlchemist(overworld, center);
    }

    private static void ensureAlchemist(ServerLevel overworld, BlockPos center) {
        AlchemistData d = data(overworld);
        long now = overworld.getGameTime();

        if (d.npcUuid != null) {
            Entity e = overworld.getEntity(d.npcUuid);
            if (e instanceof AlchemistNpcEntity alc && alc.isAlive()) {
                if (alc.getHomePos() == null) alc.setHomePos(alc.blockPosition());
                d.lastPos = alc.blockPosition();
                d.setDirty();
                return;
            }
            if (d.lastPos != null && !overworld.isLoaded(d.lastPos)) return;
            d.npcUuid = null;
            if (d.respawnAt <= now) d.respawnAt = now + RESPAWN_DELAY_TICKS;
            d.setDirty();
        }
        if (now < d.respawnAt) return;

        List<AlchemistNpcEntity> loose = overworld.getEntitiesOfClass(AlchemistNpcEntity.class,
                new AABB(center).inflate(160.0D, 64.0D, 160.0D), Entity::isAlive);
        if (!loose.isEmpty()) {
            AlchemistNpcEntity first = loose.get(0);
            d.npcUuid = first.getUUID();
            d.lastPos = first.blockPosition();
            d.respawnAt = 0L;
            d.setDirty();
            for (int i = 1; i < loose.size(); i++) loose.get(i).discard();
            return;
        }

        // Frente al Boticario Prismático de Ciudad Vega (parcela +2, -1 -> offset +40, -14)
        BlockPos probe = center.offset(40, 0, -14);
        if (!overworld.isLoaded(probe)) return;
        int y = overworld.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, probe.getX(), probe.getZ());
        BlockPos spawn = new BlockPos(probe.getX(), Math.max(overworld.getMinBuildHeight() + 1, y), probe.getZ());

        AlchemistNpcEntity alc = ModEntities.ALCHEMIST.get().create(overworld);
        if (alc == null) return;
        alc.moveTo(spawn.getX() + 0.5D, spawn.getY(), spawn.getZ() + 0.5D, 180.0F, 0.0F);
        alc.finalizeSpawn(overworld, overworld.getCurrentDifficultyAt(spawn), MobSpawnType.EVENT, null);
        alc.setHomePos(spawn);
        d.npcUuid = alc.getUUID();
        if (overworld.addFreshEntity(alc)) {
            d.lastPos = spawn;
            d.respawnAt = 0L;
            d.setDirty();
        } else {
            d.npcUuid = null;
        }
    }
}
