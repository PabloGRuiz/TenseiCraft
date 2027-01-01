package com.pablo.tenseicraft.superform;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Carga y gasto de la energía de la Forma Super, y los momentos en que se apaga sola. */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class SuperFormEvents {

    private static final float ENERGY_PER_HIT = 1.25F;
    private static final float ENERGY_PER_WOUND = 2.0F;
    /** Como mucho una carga cada medio segundo por tipo: las armas rápidas no llenan la barra antes. */
    private static final int GAIN_INTERVAL = 10;

    private static final Map<UUID, Long> LAST_HIT = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_WOUND = new ConcurrentHashMap<>();

    private SuperFormEvents() {}

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (!data.isSuperFormActive()) return;
        data.setSuperEnergy(data.getSuperEnergy() - SuperForm.DRAIN_PER_TICK);
        if (data.getSuperEnergy() <= 0.0F) {
            SuperForm.deactivate(player, true);
            return;
        }
        if (player.tickCount % 10 == 0) SuperForm.syncEnergy(player, data);
        if (player.tickCount % 20 == 0) SuperForm.sendHalo(player, 30);
    }

    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Post event) {
        if (event.getNewDamage() <= 0.0F || event.getEntity().level().isClientSide()) return;
        LivingEntity victim = event.getEntity();
        Entity attacker = event.getSource().getEntity();
        if (attacker instanceof ServerPlayer player && victim != player && isFight(victim, player)
                && ready(LAST_HIT, player)) {
            SuperForm.addEnergy(player, ENERGY_PER_HIT);
        }
        if (victim instanceof ServerPlayer player && attacker instanceof LivingEntity && attacker != player
                && ready(LAST_WOUND, player)) {
            SuperForm.addEnergy(player, ENERGY_PER_WOUND);
        }
    }

    /** Solo cuentan las peleas de verdad, no golpear ganado. */
    private static boolean isFight(LivingEntity victim, ServerPlayer player) {
        return victim instanceof Enemy || victim instanceof ServerPlayer
                || (victim instanceof Mob mob && mob.getTarget() == player);
    }

    private static boolean ready(Map<UUID, Long> last, ServerPlayer player) {
        long now = player.serverLevel().getGameTime();
        Long prev = last.get(player.getUUID());
        if (prev != null && now >= prev && now - prev < GAIN_INTERVAL) return false;
        last.put(player.getUUID(), now);
        return true;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) SuperForm.deactivate(player, false);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        SuperForm.deactivate(player, false);
        LAST_HIT.remove(player.getUUID());
        LAST_WOUND.remove(player.getUUID());
    }

    /** Si el servidor se cayó con la forma activa, no se entra transformado. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            player.getData(ModAttachments.PLAYER_RPG_DATA).setSuperFormActive(false);
        }
    }
}
