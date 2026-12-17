package com.pablo.tenseicraft.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.entities.TrueHeroLeoEntity;
import com.pablo.tenseicraft.items.ModItems;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;

/**
 * Drop exclusivo de la Butter Cookie:
 * - 100% garantizado al derrotar a Leo (TrueHeroLeoEntity).
 * - 0.005% (0.00005) de probabilidad al derrotar cualquier NPC.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class ButterCookieDropEvents {

    private static final double NPC_DROP_CHANCE = 0.00005D; // 0.005%

    private ButterCookieDropEvents() {}

    @SubscribeEvent
    public static void onLivingDrops(LivingDropsEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) return;

        boolean shouldDrop = false;
        if (entity instanceof TrueHeroLeoEntity) {
            shouldDrop = true;
        } else if (entity instanceof AbstractVillager || ReputationEvents.isFriendlyCivilianOrNpc(entity)) {
            if (entity.getRandom().nextDouble() < NPC_DROP_CHANCE) {
                shouldDrop = true;
            }
        }

        if (shouldDrop) {
            ItemStack cookie = new ItemStack(ModItems.BUTTER_COOKIE.get());
            event.getDrops().add(new ItemEntity(
                    entity.level(), entity.getX(), entity.getY() + 0.5D, entity.getZ(), cookie));
        }
    }
}
