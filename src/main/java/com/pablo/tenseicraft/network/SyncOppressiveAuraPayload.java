package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.renderer.KiAuraRenderer;
import com.pablo.tenseicraft.client.renderer.LodestoneAuraVfx;
import net.minecraft.client.Minecraft;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record SyncOppressiveAuraPayload(int entityId, long durationTicks, float maxRadius, float auraPower, int colorRgb) implements CustomPacketPayload {

    public static final Type<SyncOppressiveAuraPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "sync_oppressive_aura"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncOppressiveAuraPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SyncOppressiveAuraPayload::entityId,
            ByteBufCodecs.VAR_LONG, SyncOppressiveAuraPayload::durationTicks,
            ByteBufCodecs.FLOAT, SyncOppressiveAuraPayload::maxRadius,
            ByteBufCodecs.FLOAT, SyncOppressiveAuraPayload::auraPower,
            ByteBufCodecs.INT, SyncOppressiveAuraPayload::colorRgb,
            SyncOppressiveAuraPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(SyncOppressiveAuraPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Client.apply(payload, context);
        });
    }

    /** Código solo de cliente, en una clase aparte para que el servidor dedicado nunca la cargue. */
    private static final class Client {
        static void apply(SyncOppressiveAuraPayload payload, IPayloadContext context) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null) {
                if (payload.durationTicks() <= 0L) {
                    KiAuraRenderer.clearOppressiveAura(payload.entityId());
                } else {
                    long currentTick = mc.level.getGameTime();
                    long expireTick = currentTick + payload.durationTicks();
                    float r = ((payload.colorRgb() >> 16) & 0xFF) / 255.0f;
                    float g = ((payload.colorRgb() >> 8) & 0xFF) / 255.0f;
                    float b = (payload.colorRgb() & 0xFF) / 255.0f;
                    KiAuraRenderer.setOppressiveAura(payload.entityId(), currentTick, expireTick, payload.maxRadius(), payload.auraPower(), r, g, b);
                    LodestoneAuraVfx.triggerActivationBurst(
                            payload.entityId(), r, g, b, Math.max(1.5f, payload.maxRadius() / 6.0f), true);
                }
            }
        }
    }
}
