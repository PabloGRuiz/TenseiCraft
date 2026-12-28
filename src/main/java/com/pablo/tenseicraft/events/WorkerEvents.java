package com.pablo.tenseicraft.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.items.OverseerCaneItem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public class WorkerEvents {

    /**
     * Clic izquierdo con el Bastón del Patrón: no rompe bloques y recuerda el paso actual del asistente.
     * Se cancela en ambos lados para que el cliente tampoco prediga la rotura.
     */
    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        ItemStack held = event.getItemStack();
        if (!held.is(ModItems.OVERSEER_CANE.get())) return;
        event.setCanceled(true);
        if (event.getEntity() instanceof ServerPlayer player
                && event.getAction() == PlayerInteractEvent.LeftClickBlock.Action.START) {
            OverseerCaneItem.showStepHint(player, held);
        }
    }
}
