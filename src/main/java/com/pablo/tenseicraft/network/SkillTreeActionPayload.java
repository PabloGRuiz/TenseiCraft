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
            SkillNode node = SkillNode.byId(payload.nodeId());
            if (node != null) SkillTree.upgrade(player, node);
        });
    }
}
