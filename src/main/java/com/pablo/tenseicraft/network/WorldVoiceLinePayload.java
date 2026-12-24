package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** S->C: una frase de la Voz del Mundo (el texto; el audio llega como sonido aparte). */
public record WorldVoiceLinePayload(Component text) implements CustomPacketPayload {

    public static final Type<WorldVoiceLinePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "world_voice_line"));

    public static final StreamCodec<RegistryFriendlyByteBuf, WorldVoiceLinePayload> STREAM_CODEC =
            StreamCodec.composite(ComponentSerialization.TRUSTED_STREAM_CODEC, WorldVoiceLinePayload::text, WorldVoiceLinePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(WorldVoiceLinePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (FMLEnvironment.dist.isClient()) {
                com.pablo.tenseicraft.client.gui.WorldVoiceHud.show(payload.text());
            }
        });
    }
}
