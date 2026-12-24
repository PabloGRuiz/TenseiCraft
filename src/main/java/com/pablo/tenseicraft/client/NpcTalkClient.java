package com.pablo.tenseicraft.client;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.entities.ai.NpcSocial;
import com.pablo.tenseicraft.network.NpcTalkPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Tras hablarle a un NPC, mientras sigas con una pantalla abierta (diálogo, tienda, diario...) avisa al servidor
 * cada medio segundo para que el NPC siga quieto. Al cerrarla se lo dice para que vuelva a lo suyo.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID, value = Dist.CLIENT)
public final class NpcTalkClient {

    private static final int OPEN_GRACE = 40;
    private static final int CLOSE_GRACE = 6;
    private static final int HEARTBEAT = 10;

    private static int npcId = -1;
    private static boolean screenSeen;
    private static int graceTicks;
    private static int closedTicks;
    private static int heartbeat;

    private NpcTalkClient() {}

    @SubscribeEvent
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (!event.getLevel().isClientSide() || event.getHand() != InteractionHand.MAIN_HAND) return;
        if (!NpcSocial.canTalk(event.getTarget())) return;
        npcId = event.getTarget().getId();
        screenSeen = false;
        graceTicks = OPEN_GRACE;
        closedTicks = 0;
        heartbeat = 0;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (npcId < 0) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            npcId = -1;
            return;
        }
        Entity npc = mc.level.getEntity(npcId);
        if (npc == null || !npc.isAlive() || npc.distanceToSqr(mc.player) > 10.0 * 10.0) {
            finish(true);
            return;
        }

        if (mc.screen != null) {
            screenSeen = true;
            closedTicks = 0;
            if (--heartbeat <= 0) {
                heartbeat = HEARTBEAT;
                PacketDistributor.sendToServer(new NpcTalkPayload(npcId, true));
            }
        } else if (screenSeen) {
            // Pequeño margen: algunos menús cierran el diálogo y abren la tienda un instante después
            if (++closedTicks >= CLOSE_GRACE) {
                finish(true);
            }
        } else if (--graceTicks <= 0) {
            finish(false); // No se abrió ninguna pantalla: el servidor la deja caducar sola
        }
    }

    private static void finish(boolean notify) {
        if (notify && npcId >= 0 && Minecraft.getInstance().getConnection() != null) {
            PacketDistributor.sendToServer(new NpcTalkPayload(npcId, false));
        }
        npcId = -1;
        screenSeen = false;
    }
}
