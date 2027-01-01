package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.renderer.HaloRenderer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * S->C: halo y aura dorados sobre una entidad (Forma Super o Humano Iluminado). Se reenvía cada segundo para que
 * también lo vea quien llega tarde; 0 ticks lo apaga.
 */
public record SyncHaloPayload(int entityId, int ticks) implements CustomPacketPayload {

    public static final Type<SyncHaloPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "sync_halo"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncHaloPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SyncHaloPayload::entityId,
            ByteBufCodecs.VAR_INT, SyncHaloPayload::ticks,
            SyncHaloPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(SyncHaloPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> Client.apply(payload));
    }

    /** Código solo de cliente, en una clase aparte para que el servidor dedicado nunca la cargue. */
    private static final class Client {
        static void apply(SyncHaloPayload payload) {
            HaloRenderer.set(payload.entityId(), payload.ticks());
        }
    }
}
