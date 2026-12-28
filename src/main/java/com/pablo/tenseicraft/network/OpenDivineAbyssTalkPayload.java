package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.gui.DivineAbyssTalkClientHandler;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * S2C: abre la pantalla interactiva de Audiencia Divina con el Dios del jugador al ascender a Rango A
 * durante el Acto 3 ("Despertar — Parte 3").
 */
public record OpenDivineAbyssTalkPayload(String godId) implements CustomPacketPayload {

    public static final Type<OpenDivineAbyssTalkPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "open_divine_abyss_talk"));

    public static final StreamCodec<ByteBuf, OpenDivineAbyssTalkPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public OpenDivineAbyssTalkPayload decode(ByteBuf buf) {
            return new OpenDivineAbyssTalkPayload(new FriendlyByteBuf(buf).readUtf(64));
        }

        @Override
        public void encode(ByteBuf buf, OpenDivineAbyssTalkPayload payload) {
            new FriendlyByteBuf(buf).writeUtf(payload.godId() != null ? payload.godId() : "zeus", 64);
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(OpenDivineAbyssTalkPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (FMLEnvironment.dist.isClient()) {
                DivineAbyssTalkClientHandler.open(payload.godId());
            }
        });
    }
}
