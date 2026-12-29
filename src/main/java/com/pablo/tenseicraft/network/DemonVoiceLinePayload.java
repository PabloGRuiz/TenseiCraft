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

/** S->C: una frase del demonio del grimorio antimagia (el texto; el audio llega como sonido aparte). */
public record DemonVoiceLinePayload(Component text) implements CustomPacketPayload {

    public static final Type<DemonVoiceLinePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "demon_voice_line"));

    public static final StreamCodec<RegistryFriendlyByteBuf, DemonVoiceLinePayload> STREAM_CODEC =
            StreamCodec.composite(ComponentSerialization.TRUSTED_STREAM_CODEC, DemonVoiceLinePayload::text, DemonVoiceLinePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(DemonVoiceLinePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (FMLEnvironment.dist.isClient()) {
                com.pablo.tenseicraft.client.gui.DemonVoiceHud.show(payload.text());
            }
        });
    }
}
