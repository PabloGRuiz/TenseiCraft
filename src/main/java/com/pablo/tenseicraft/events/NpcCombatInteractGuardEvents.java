package com.pablo.tenseicraft.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.entities.ErikaEntity;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Impide abrir la interfaz de diálogo de cualquier NPC mientras está en combate
 * (por ejemplo, examinadores en los exámenes de ascenso o compañeros peleando),
 * permitiendo que el clic derecho del jugador funcione con el escudo o habilidades.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class NpcCombatInteractGuardEvents {

    private NpcCombatInteractGuardEvents() {}

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (isNpcInCombat(event.getTarget())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.PASS);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        if (isNpcInCombat(event.getTarget())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.PASS);
        }
    }

    private static boolean isNpcInCombat(Entity target) {
        if (!(target instanceof Mob mob)) return false;
        if (mob instanceof ErikaEntity erika && erika.getState() != ErikaEntity.STATE_IDLE) {
            return true;
        }
        LivingEntity mobTarget = mob.getTarget();
        return mobTarget != null && mobTarget.isAlive();
    }
}
