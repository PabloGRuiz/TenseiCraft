package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.gui.GuildRankingClientHandler;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Servidor -> Cliente: abre el Ranking de Aventureros del Gremio con la tabla ya calculada. */
public record OpenGuildRankingPayload(CompoundTag data) implements CustomPacketPayload {

    public static final Type<OpenGuildRankingPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "open_guild_ranking"));

    public static final StreamCodec<RegistryFriendlyByteBuf, OpenGuildRankingPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.COMPOUND_TAG, OpenGuildRankingPayload::data,
                    OpenGuildRankingPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(OpenGuildRankingPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() != null && context.player().level().isClientSide()) {
                GuildRankingClientHandler.open(payload.data());
            }
        });
    }
}
