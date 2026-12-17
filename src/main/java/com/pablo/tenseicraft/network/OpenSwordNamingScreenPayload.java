package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.gui.SwordNamingClientHandler;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Paquete sin datos: su sola llegada es la señal. */
public record OpenSwordNamingScreenPayload() implements CustomPacketPayload {

    public static final Type<OpenSwordNamingScreenPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "open_sword_naming"));

    public static final StreamCodec<RegistryFriendlyByteBuf, OpenSwordNamingScreenPayload> STREAM_CODEC =
            StreamCodec.unit(new OpenSwordNamingScreenPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(OpenSwordNamingScreenPayload payload, IPayloadContext context) {
        context.enqueueWork(SwordNamingClientHandler::openNamingScreen);
    }
}
