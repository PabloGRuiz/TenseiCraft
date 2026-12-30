package com.pablo.tenseicraft.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.mobs.VoidInvasionManager;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;

/**
 * Los Voidborn, como las Mariposas Espirituales, dejan Polvo del Vacío al morir a manos de un jugador
 * (o de sus invocaciones). Es lo que pide Croaky para ganarse su favor.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class VoidDustDrops {

    private static final float CHANCE = 0.45F;

    private VoidDustDrops() {}

    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide() || !VoidInvasionManager.isAnyVoidborn(victim)) return;
        if (!(event.getSource().getEntity() instanceof Player)
                && !(event.getSource().getEntity() instanceof net.minecraft.world.entity.OwnableEntity)) return;
        if (victim.getRandom().nextFloat() >= CHANCE) return;
        int count = 1 + victim.getRandom().nextInt(2);
        ItemEntity drop = new ItemEntity(victim.level(), victim.getX(), victim.getY() + 0.3D, victim.getZ(),
                new ItemStack(ModItems.VOID_DUST.get(), count));
        drop.setDefaultPickUpDelay();
        event.getDrops().add(drop);
    }
}
