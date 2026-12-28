package com.pablo.tenseicraft.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.entities.ShadowFrogNpcEntity;
import com.pablo.tenseicraft.quests.PlayerQuestData;
import com.pablo.tenseicraft.quests.ShadowFrogQuests;
import com.pablo.tenseicraft.world.city.CapitalCityManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * Mantiene viva a la Ranita Errante en Ciudad Vega: si no existe la hace aparecer en la Plaza Central y, si un
 * monstruo la mata, vuelve tras {@link #RESPAWN_DELAY_TICKS}. Recuerda su UUID en el mundo para no duplicarla
 * cuando pasea por chunks descargados. También avanza los encargos de la ranita (polvo y reto final).
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class ShadowFrogNpcSpawner {

    public static final int RESPAWN_DELAY_TICKS = 1200; // 1 min
    private static final int CHECK_INTERVAL = 100;
    private static final double ACTIVATION_RANGE = 200.0D;

    private ShadowFrogNpcSpawner() {}

    // =====================================================================
    // Datos del mundo
    // =====================================================================

    public static final class FrogData extends SavedData {
        @Nullable
        UUID frogUuid;
        @Nullable
        BlockPos lastPos;
        long respawnAt = 0L;

        static FrogData load(CompoundTag tag, HolderLookup.Provider provider) {
            FrogData d = new FrogData();
            if (tag.hasUUID("Frog")) d.frogUuid = tag.getUUID("Frog");
            d.lastPos = NbtUtils.readBlockPos(tag, "LastPos").orElse(null);
            d.respawnAt = tag.getLong("RespawnAt");
            return d;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
            if (frogUuid != null) tag.putUUID("Frog", frogUuid);
            if (lastPos != null) tag.put("LastPos", NbtUtils.writeBlockPos(lastPos));
            tag.putLong("RespawnAt", respawnAt);
            return tag;
        }
    }

    private static FrogData data(ServerLevel overworld) {
        return overworld.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(FrogData::new, FrogData::load), "tenseicraft_shadow_frog");
    }

    // =====================================================================
    // Aparición
    // =====================================================================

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
        ensureFrog(overworld, center);
    }

    private static void ensureFrog(ServerLevel overworld, BlockPos center) {
        FrogData d = data(overworld);
        long now = overworld.getGameTime();

        if (d.frogUuid != null) {
            Entity e = overworld.getEntity(d.frogUuid);
            if (e instanceof ShadowFrogNpcEntity frog && frog.isAlive()) {
                if (frog.getCityCenter() == null) frog.setCityCenter(center);
                d.lastPos = frog.blockPosition();
                d.setDirty();
                return;
            }
            // Está paseando por un chunk descargado: sigue existiendo
            if (d.lastPos != null && !overworld.isLoaded(d.lastPos)) return;
            d.frogUuid = null;
            if (d.respawnAt <= now) d.respawnAt = now + RESPAWN_DELAY_TICKS;
            d.setDirty();
        }
        if (now < d.respawnAt) return;

        // ¿Hay alguna ranita suelta (de una versión anterior o perdida del registro)? Adoptarla.
        List<ShadowFrogNpcEntity> loose = overworld.getEntitiesOfClass(ShadowFrogNpcEntity.class,
                new AABB(center).inflate(160.0D, 64.0D, 160.0D), Entity::isAlive);
        if (!loose.isEmpty()) {
            adopt(d, loose.get(0), center);
            for (int i = 1; i < loose.size(); i++) loose.get(i).discard();
            return;
        }

        BlockPos plazaProbe = center.offset(0, 0, 11);
        if (!overworld.isLoaded(plazaProbe)) return;
        BlockPos spawn = CapitalCityManager.getCentralPlazaSpawnPos(overworld, CapitalCityManager.resolveCapitalBaseY(overworld));
        ShadowFrogNpcEntity frog = ModEntities.SHADOW_FROG_NPC.get().create(overworld);
        if (frog == null) return;
        frog.moveTo(spawn.getX() + 0.5D, spawn.getY(), spawn.getZ() + 0.5D, overworld.getRandom().nextFloat() * 360.0F, 0.0F);
        frog.finalizeSpawn(overworld, overworld.getCurrentDifficultyAt(spawn), MobSpawnType.EVENT, null);
        frog.setCityCenter(center);
        d.frogUuid = frog.getUUID(); // antes de añadirla, para que el filtro de duplicados la acepte
        if (!overworld.addFreshEntity(frog)) {
            d.frogUuid = null;
            return;
        }
        d.lastPos = spawn;
        d.respawnAt = 0L;
        d.setDirty();
        overworld.sendParticles(ParticleTypes.SQUID_INK, frog.getX(), frog.getY() + 0.3D, frog.getZ(), 16, 0.3D, 0.2D, 0.3D, 0.03D);
    }

    private static void adopt(FrogData d, ShadowFrogNpcEntity frog, BlockPos center) {
        d.frogUuid = frog.getUUID();
        d.lastPos = frog.blockPosition();
        d.respawnAt = 0L;
        if (frog.getCityCenter() == null) frog.setCityCenter(center);
        d.setDirty();
    }

    /** Nunca dos ranitas: si entra otra mientras la registrada sigue viva, se descarta la nueva. */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getEntity() instanceof ShadowFrogNpcEntity frog) || !(event.getLevel() instanceof ServerLevel sl)) return;
        if (!sl.dimension().equals(Level.OVERWORLD)) return;
        FrogData d = data(sl);
        if (d.frogUuid == null) {
            adopt(d, frog, CapitalCityManager.resolveVegaCenter(sl));
            return;
        }
        if (d.frogUuid.equals(frog.getUUID())) return;
        Entity registered = sl.getEntity(d.frogUuid);
        if (registered != null && registered.isAlive()) event.setCanceled(true);
        else adopt(d, frog, CapitalCityManager.resolveVegaCenter(sl));
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ShadowFrogNpcEntity frog) || !(frog.level() instanceof ServerLevel sl)) return;
        if (!sl.dimension().equals(Level.OVERWORLD)) return;
        FrogData d = data(sl);
        if (frog.getUUID().equals(d.frogUuid)) {
            d.frogUuid = null;
            d.respawnAt = sl.getGameTime() + RESPAWN_DELAY_TICKS;
            d.setDirty();
        }
    }

    // =====================================================================
    // Encargos: progreso del polvo y aparición de la Rana Sombría
    // =====================================================================

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.tickCount % 40 != 0) return;
        PlayerQuestData q = p.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (q == null) return;
        String current = ShadowFrogQuests.currentQuestId(q);
        if (current == null || !q.isQuestActive(current)) return;
        ShadowFrogQuests.syncDustProgress(p, q);
        ShadowFrogQuests.tickTrial(p, q);
    }
}
