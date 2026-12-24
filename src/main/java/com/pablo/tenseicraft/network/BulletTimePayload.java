package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** S->C: Tiempo Bala de la Mente Analítica. Solo efectos visuales y de sonido para quien lo activa. */
public record BulletTimePayload(int ticks) implements CustomPacketPayload {

    public static final Type<BulletTimePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "bullet_time"));

    public static final StreamCodec<RegistryFriendlyByteBuf, BulletTimePayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, BulletTimePayload::ticks, BulletTimePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(BulletTimePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (FMLEnvironment.dist.isClient()) {
                com.pablo.tenseicraft.client.gui.BulletTimeOverlay.start(payload.ticks());
            }
        });
    }
}
