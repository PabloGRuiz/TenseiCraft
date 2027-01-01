package com.pablo.tenseicraft.client.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.ModKeyMappings;
import com.pablo.tenseicraft.network.HealTargetPayload;
import com.pablo.tenseicraft.party.ClientPartyData;
import com.pablo.tenseicraft.party.PartyMemberInfo;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Selector de objetivo de curación: con las teclas configurables (▲/▼ por defecto) se rota entre los miembros
 * del grupo que muestra el HUD, uno mismo incluido. Las curas y protecciones de la Senda del Sanador van a ese objetivo.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID, value = Dist.CLIENT)
public class HealTargetClientEvents {

    @Nullable
    private static UUID selected;

    @Nullable
    public static UUID getSelected() {
        return selected;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            if (selected != null) selected = null;
            return;
        }

        // Si el objetivo dejó el grupo (o el grupo se disolvió), volver a la selección automática
        if (selected != null && findMember(selected) == null) {
            select(null, mc, false);
        }

        if (mc.screen != null) return;
        while (ModKeyMappings.HEAL_TARGET_PREV_KEY.get().consumeClick()) cycle(mc, -1);
        while (ModKeyMappings.HEAL_TARGET_NEXT_KEY.get().consumeClick()) cycle(mc, 1);
    }

    /** [Alt] (izquierdo o derecho, o la tecla de Cánticos Espirituales) + rueda del mouse: rota el objetivo de curación. */
    @SubscribeEvent
    public static void onScroll(net.neoforged.neoforge.client.event.InputEvent.MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || !ClientPartyData.isInParty()) return;
        boolean altDown = net.minecraft.client.gui.screens.Screen.hasAltDown();
        boolean modDown = false;
        net.minecraft.client.KeyMapping mod = ModKeyMappings.MAGIC_MODIFIER_KEY.get();
        if (!mod.isUnbound()) {
            modDown = mod.getKey().getType() == com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM
                    ? com.mojang.blaze3d.platform.InputConstants.isKeyDown(mc.getWindow().getWindow(), mod.getKey().getValue())
                    : mod.isDown();
        }
        if ((!altDown && !modDown) || event.getScrollDeltaY() == 0) return;
        event.setCanceled(true); // que no cambie el slot de la barra
        cycle(mc, event.getScrollDeltaY() > 0 ? -1 : 1);
    }

    private static void cycle(Minecraft mc, int dir) {
        if (!ClientPartyData.isInParty()) {
            mc.player.displayClientMessage(Component.translatable("tenseicraft.party.heal_target.no_party")
                    .withStyle(ChatFormatting.GRAY), true);
            return;
        }
        List<PartyMemberInfo> options = new ArrayList<>();
        for (PartyMemberInfo info : ClientPartyData.getMembers()) {
            boolean self = info.uuid().equals(mc.player.getUUID());
            if (self || info.maxHealth() > 0.0f && info.health() > 0.0f) options.add(info); // sin desconectados ni lejanos
        }
        if (options.isEmpty()) return;
        UUID current = selected != null ? selected : mc.player.getUUID();
        int idx = 0;
        for (int i = 0; i < options.size(); i++) {
            if (options.get(i).uuid().equals(current)) {
                idx = i;
                break;
            }
        }
        int next = Math.floorMod(idx + dir, options.size()); // sin selección, se parte de uno mismo
        select(options.get(next).uuid(), mc, true);
    }

    private static void select(@Nullable UUID target, Minecraft mc, boolean announce) {
        selected = target;
        PacketDistributor.sendToServer(new HealTargetPayload(target == null ? "" : target.toString()));
        if (announce && target != null) {
            PartyMemberInfo info = findMember(target);
            String name = target.equals(mc.player.getUUID())
                    ? Component.translatable("tenseicraft.party.heal_target.self").getString()
                    : info != null ? info.name() : "?";
            mc.player.displayClientMessage(Component.translatable("tenseicraft.party.heal_target.set", name)
                    .withStyle(ChatFormatting.GREEN), true);
        }
    }

    @Nullable
    private static PartyMemberInfo findMember(UUID uuid) {
        if (!ClientPartyData.isInParty()) return null;
        for (PartyMemberInfo info : ClientPartyData.getMembers()) {
            if (info.uuid().equals(uuid)) return info;
        }
        return null;
    }
}
