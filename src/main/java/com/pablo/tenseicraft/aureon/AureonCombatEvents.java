package com.pablo.tenseicraft.aureon;

import com.pablo.tenseicraft.TenseiCraftMod;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

/** Aplica el Halo cuando el resto de reglas (críticos, brecha de rango, reforja) ya calcularon el golpe. */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class AureonCombatEvents {

    private AureonCombatEvents() {}

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onDamagePre(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof AureonFighterEntity fighter) || fighter.level().isClientSide()) return;
        float damage = fighter.absorb(event.getSource(), event.getNewDamage());
        if (fighter instanceof DiegoEntity diego) damage = diego.limitInvasionDamage(damage);
        event.setNewDamage(damage);
    }
}
