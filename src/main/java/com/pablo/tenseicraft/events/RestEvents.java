package com.pablo.tenseicraft.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.SleepFinishedTimeEvent;

/**
 * Descanso: dormir la noche entera cura el 60% de la vida máxima. Se aplica cuando la noche se salta de verdad
 * (todos durmieron), no al levantarse a mitad de camino.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class RestEvents {

    public static final float SLEEP_HEAL_FRACTION = 0.60F;

    private RestEvents() {
    }

    @SubscribeEvent
    public static void onSleepFinished(SleepFinishedTimeEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        for (ServerPlayer player : level.players()) {
            if (!player.isSleeping() || !player.isAlive()) continue;
            float before = player.getHealth();
            player.heal(player.getMaxHealth() * SLEEP_HEAL_FRACTION);
            int healed = Math.round(player.getHealth() - before);
            if (healed > 0) {
                player.displayClientMessage(Component.translatable("tenseicraft.rest.sleep_heal", healed)
                        .withStyle(ChatFormatting.GREEN), true);
            }
        }
    }
}
