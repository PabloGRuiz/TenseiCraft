package com.pablo.tenseicraft.world.catacombs;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.world.dimension.ModDimensions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Eventos de las Catacumbas de Vega: entrada en la ciudad, sellos, barras, limpieza y protección de la mazmorra. */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class CatacombsEvents {

    private CatacombsEvents() {
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        long time = server.overworld().getGameTime();
        if (time % 200L == 0L) {
            CatacombsManager.tickEntrance(server);
        }
        if (time % 10L == 0L) {
            ServerLevel catacombs = server.getLevel(ModDimensions.CATACOMBS_KEY);
            if (catacombs != null && !catacombs.players().isEmpty()) {
                CatacombsManager.tickBars(catacombs);
            }
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof Mob mob && mob.level() instanceof ServerLevel sl
                && ModDimensions.isCatacombs(sl) && mob.getTags().contains(CatacombsManager.TAG_MOB)) {
            CatacombsManager.onFoeDeath(sl, mob);
        }
    }

    /** Los muertos de las Catacumbas no sueltan nada: el botín está en los cofres (y así no hay granja de cráneos). */
    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        if (event.getEntity().getTags().contains(CatacombsManager.TAG_MOB)) {
            event.getDrops().clear();
        }
    }

    /** Los muertos de una generación anterior se descartan al volver a cargarse su chunk. */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !ModDimensions.isCatacombs(event.getLevel())) return;
        if (!event.getEntity().getTags().contains(CatacombsManager.TAG_MOB)) return;
        MinecraftServer server = event.getLevel().getServer();
        if (server == null) return;
        String gen = CatacombsManager.TAG_GEN_PREFIX + CatacombsManager.CatacombsData.get(server).getGeneration();
        if (!event.getEntity().getTags().contains(gen)) {
            event.setCanceled(true);
        }
    }

    // ------------------------------------------------------------------ Barras de jefe

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp && event.getFrom().equals(ModDimensions.CATACOMBS_KEY)) {
            CatacombsManager.dropFromBars(sp);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) CatacombsManager.dropFromBars(sp);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        CatacombsManager.clearSession();
    }

    // ------------------------------------------------------------------ Protección de la mazmorra

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof Level l && ModDimensions.isCatacombs(l) && !event.getPlayer().isCreative()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof Level l && ModDimensions.isCatacombs(l)
                && event.getEntity() instanceof Player p && !p.isCreative()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onExplode(ExplosionEvent.Detonate event) {
        if (ModDimensions.isCatacombs(event.getLevel())) event.getAffectedBlocks().clear();
    }
}
