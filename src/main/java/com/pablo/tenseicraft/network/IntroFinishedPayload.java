package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.skills.IntroCinematic;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** C->S: la cinemática de bienvenida terminó o se saltó. */
public record IntroFinishedPayload() implements CustomPacketPayload {

    public static final Type<IntroFinishedPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "intro_finished"));

    public static final StreamCodec<ByteBuf, IntroFinishedPayload> STREAM_CODEC = StreamCodec.unit(new IntroFinishedPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(IntroFinishedPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) IntroCinematic.finish(player);
        });
    }
}
