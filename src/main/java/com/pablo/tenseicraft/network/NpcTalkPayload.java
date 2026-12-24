package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.entities.ai.NpcSocial;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** C->S: el jugador sigue con una pantalla del NPC abierta ({@code talking}) o la acaba de cerrar. */
public record NpcTalkPayload(int entityId, boolean talking) implements CustomPacketPayload {

    public static final Type<NpcTalkPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "npc_talk"));

    public static final StreamCodec<RegistryFriendlyByteBuf, NpcTalkPayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, NpcTalkPayload::entityId,
                    ByteBufCodecs.BOOL, NpcTalkPayload::talking, NpcTalkPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(NpcTalkPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                NpcSocial.onClientTalkState(player, payload.entityId(), payload.talking());
            }
        });
    }
}
