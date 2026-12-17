package com.pablo.tenseicraft.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.mobs.VoidInvasionManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Eventos del sistema de Invasiones del Vacío:
 * - Rastrea bajas de invasores y dispara victorias.
 * - Programa invasiones periódicas en aldeas cercanas del Overworld (niveles 1..10).
 * - Descarta invasores huérfanos (de invasiones expiradas o anteriores a un reinicio).
 * - Sincroniza las zonas de invasión al cliente al entrar o cambiar de dimensión.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public class VoidInvasionEvents {

    private static int tickCounter = 0;
    private static long lastAutoInvasionTick = -20000L;
    private static final long MIN_AUTO_COOLDOWN_TICKS = 14400L; // 12 minutos mínimo entre invasiones automáticas

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        if (!VoidInvasionManager.isAnyVoidborn(event.getEntity())) return;

        ServerPlayer killer = null;
        if (event.getSource().getEntity() instanceof ServerPlayer sp) {
            killer = sp;
        }
        VoidInvasionManager.onInvaderDeath(event.getEntity(), killer);
    }

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (!VoidInvasionManager.isAnyVoidborn(event.getEntity())) return;
        if (VoidInvasionManager.shouldDiscardOrphan(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            VoidInvasionManager.syncToPlayer(sp);
        }
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            VoidInvasionManager.syncToPlayer(sp);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        tickCounter++;
        if (tickCounter % 20 != 0) return;

        MinecraftServer server = event.getServer();
        ServerLevel overworld = server.overworld();
        if (overworld == null) return;

        VoidInvasionManager.tickInvasions(overworld);

        // Evaluar disparo automático de Invasión del Vacío cada 2 minutos (2400 ticks)
        if (tickCounter % 2400 != 0) return;
        if (VoidInvasionManager.hasAnyActiveInvasion()) return;

        long gameTime = overworld.getGameTime();
        if (gameTime - lastAutoInvasionTick < MIN_AUTO_COOLDOWN_TICKS) return;

        List<ServerPlayer> candidates = new ArrayList<>();
        for (ServerPlayer sp : overworld.players()) {
            if (!sp.isAlive() || sp.isSpectator()) continue;
            PlayerRpgData rpg = sp.getData(ModAttachments.PLAYER_RPG_DATA);
            if (rpg == null) continue;
            // Elegible si es Segador Espiritual o al menos Rango D
            if (rpg.hasReceivedSpiritualSword() || rpg.getRank().getIndex() >= AdventurerRank.D.getIndex()) {
                candidates.add(sp);
            }
        }
        if (candidates.isEmpty()) return;

        // 35% de probabilidad cada 2 minutos tras cumplir el cooldown
        if (overworld.random.nextFloat() >= 0.35F) return;

        ServerPlayer chosen = candidates.get(overworld.random.nextInt(candidates.size()));
        BlockPos villagePos = VoidInvasionManager.findVillageTargetNear(overworld, chosen.blockPosition());
        if (villagePos == null) return;

        int invLevel = VoidInvasionManager.pickInvasionLevelForPlayer(chosen);
        if (VoidInvasionManager.triggerInvasionAt(overworld, villagePos, invLevel, chosen)) {
            lastAutoInvasionTick = gameTime;
        }
    }
}
