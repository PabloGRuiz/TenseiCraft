package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.skills.SkillNode;
import com.pablo.tenseicraft.skills.SkillTree;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** C->S: el jugador quiere mejorar un nodo del árbol de habilidades. */
public record SkillTreeActionPayload(String nodeId) implements CustomPacketPayload {

    public static final Type<SkillTreeActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "skill_tree_action"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SkillTreeActionPayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.STRING_UTF8, SkillTreeActionPayload::nodeId, SkillTreeActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(SkillTreeActionPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            if (payload.nodeId().startsWith("senda:")) {
                com.pablo.tenseicraft.skills.Senda s = com.pablo.tenseicraft.skills.Senda.byId(payload.nodeId().substring(6));
                if (s != null) SkillTree.chooseSenda(player, s);
                return;
            }
            if (payload.nodeId().startsWith("unique_branch:")) {
                SkillTree.chooseUniqueBranch(player, payload.nodeId().substring(14));
                return;
            }
            if (payload.nodeId().equals("offering")) {
                SkillTree.makeOffering(player);
                return;
            }
            if (payload.nodeId().startsWith("toggle_node:")) {
                SkillNode target = SkillNode.byId(payload.nodeId().substring("toggle_node:".length()));
                if (target != null) SkillTree.togglePassive(player, target);
                return;
            }
            if (payload.nodeId().startsWith("upgrade_spell:")) {
                var data = player.getData(com.pablo.tenseicraft.data.ModAttachments.PLAYER_RPG_DATA);
                if (data == null) return;
                String spellId = payload.nodeId().substring("upgrade_spell:".length());
                com.pablo.tenseicraft.magic.SpellUpgradeHelper.channelOneEssence(player, data, spellId);
                return;
            }
            if (payload.nodeId().startsWith("toggle_power:") || payload.nodeId().equals("enable_all_powers")) {
                var data = player.getData(com.pablo.tenseicraft.data.ModAttachments.PLAYER_RPG_DATA);
                if (data == null) return;
                if (payload.nodeId().equals("enable_all_powers")) {
                    data.clearDisabledWheelSpells();
                } else {
                    data.toggleWheelSpell(payload.nodeId().substring("toggle_power:".length()));
                }
                if (data.hasCourtGrimoire() && data.isGrimoireSummoned()) {
                    var rebuilt = com.pablo.tenseicraft.magic.GrimoireElementHelper.buildGrimoireStack(player, data);
                    io.redspace.ironsspellbooks.api.util.Utils.setPlayerSpellbookStack(player, rebuilt);
                    net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(
                            player, new io.redspace.ironsspellbooks.network.EquipmentChangedPacket());
                }
                ModNetworking.syncToPlayer(player);
                SkillTree.refreshSpellWheel(player);
                return;
            }
            SkillNode node = SkillNode.byId(payload.nodeId());
            if (node != null) SkillTree.upgrade(player, node);
        });
    }
}
