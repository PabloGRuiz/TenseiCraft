package com.pablo.tenseicraft.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.items.UndeadBeltItem;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;

/**
 * Efectos especiales de accesorios dropeados por jefes:
 * - Cinturón del No Muerto: comer Carne Podrida otorga efectos tipo Manzana Dorada (Regeneración II + Absorción I)
 *   y purifica el efecto de Hambre.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public class BossAccessoryEvents {

    @SubscribeEvent
    public static void onUseItemFinish(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (player.level().isClientSide()) return;
        if (!event.getItem().is(Items.ROTTEN_FLESH)) return;

        if (UndeadBeltItem.isEquipped(player)) {
            player.removeEffect(MobEffects.HUNGER);
            player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 1)); // Regeneración II (5s)
            player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 2400, 0));  // Absorción I (2 min)

            if (player.level() instanceof ServerLevel sl) {
                sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.55F, 1.4F);
                sl.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                        player.getX(), player.getY() + 1.0, player.getZ(), 10, 0.35, 0.4, 0.35, 0.05);
            }
        }
    }
}
