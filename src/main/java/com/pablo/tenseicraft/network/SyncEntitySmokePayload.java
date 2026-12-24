package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.renderer.HumoEffectManager;
import net.minecraft.client.Minecraft;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record SyncEntitySmokePayload(int entityId, boolean active, long durationTicks) implements CustomPacketPayload {

    public static final Type<SyncEntitySmokePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "sync_entity_smoke"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncEntitySmokePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SyncEntitySmokePayload::entityId,
            ByteBufCodecs.BOOL, SyncEntitySmokePayload::active,
            ByteBufCodecs.VAR_LONG, SyncEntitySmokePayload::durationTicks,
            SyncEntitySmokePayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(SyncEntitySmokePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Client.apply(payload, context);
        });
    }

    /** Código solo de cliente, en una clase aparte para que el servidor dedicado nunca la cargue. */
    private static final class Client {
        static void apply(SyncEntitySmokePayload payload, IPayloadContext context) {
            if (payload.durationTicks() > 0) {
                Minecraft mc = Minecraft.getInstance();
                if (mc.level != null) {
                    HumoEffectManager.setMantleDuration(payload.entityId(), mc.level.getGameTime() + payload.durationTicks());
                }
            } else {
                HumoEffectManager.setMantleActive(payload.entityId(), payload.active());
            }
        }
    }
}
