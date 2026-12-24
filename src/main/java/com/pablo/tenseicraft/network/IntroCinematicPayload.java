package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** S->C: empieza la cinemática de bienvenida. */
public record IntroCinematicPayload() implements CustomPacketPayload {

    public static final Type<IntroCinematicPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "intro_cinematic"));

    public static final StreamCodec<ByteBuf, IntroCinematicPayload> STREAM_CODEC = StreamCodec.unit(new IntroCinematicPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(IntroCinematicPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (FMLEnvironment.dist.isClient()) {
                com.pablo.tenseicraft.client.gui.IntroCinematicScreen.open();
            }
        });
    }
}
