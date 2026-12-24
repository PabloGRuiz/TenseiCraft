package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.entities.ai.CompanionTactics;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** C->S: orden rápida a los compañeros (cambiar modo, atacar a la entidad mirada o reagruparse). */
public record CompanionOrderPayload(int action, int entityId) implements CustomPacketPayload {

    public static final Type<CompanionOrderPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "companion_order"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CompanionOrderPayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, CompanionOrderPayload::action,
                    ByteBufCodecs.VAR_INT, CompanionOrderPayload::entityId, CompanionOrderPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(CompanionOrderPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                CompanionTactics.issueOrder(player, payload.action(), payload.entityId());
            }
        });
    }
}
