package com.pablo.tenseicraft.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.magic.reactions.ElementalReactionManager;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

/** Conecta el daño elemental con {@link ElementalReactionManager}. */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class ElementalReactionEvents {

    private ElementalReactionEvents() {}

    /** Al final de la cadena, para que el bono se calcule sobre el daño definitivo del golpe. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDamagePre(LivingDamageEvent.Pre event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;

        LivingEntity attacker = event.getSource().getEntity() instanceof LivingEntity living ? living : null;
        if (attacker == victim) return;

        float bonus = ElementalReactionManager.onElementalHit(victim, attacker,
                ElementalReactionManager.resolveElement(event.getSource()), event.getNewDamage());
        if (bonus > 0.0F) {
            event.setNewDamage(event.getNewDamage() + bonus);
        }
    }
}
