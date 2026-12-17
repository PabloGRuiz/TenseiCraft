package com.pablo.tenseicraft.client.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.ModKeyMappings;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.network.ToggleSwordReleasePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID, value = Dist.CLIENT)
public class SwordReleaseClientEvents {

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.screen != null) {
            return;
        }

        while (ModKeyMappings.RELEASE_SWORD_KEY.get().consumeClick()) {
            ItemStack held = player.getMainHandItem();
            if (!(held.getItem() instanceof SpiritualSwordItem)) {
                held = player.getOffhandItem();
            }

            if (!(held.getItem() instanceof SpiritualSwordItem)) {
                player.displayClientMessage(Component.translatable("tenseicraft.sword.must_wield_to_release"), true);
                continue;
            }

            PacketDistributor.sendToServer(new ToggleSwordReleasePayload());
        }
    }
}

