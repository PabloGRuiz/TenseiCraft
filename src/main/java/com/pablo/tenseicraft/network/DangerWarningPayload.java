package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** S->C: Instinto de peligro. Un enemigo te fijó como objetivo desde tu espalda, en esa posición. */
public record DangerWarningPayload(double x, double z) implements CustomPacketPayload {

    public static final Type<DangerWarningPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "danger_warning"));

    public static final StreamCodec<RegistryFriendlyByteBuf, DangerWarningPayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.DOUBLE, DangerWarningPayload::x,
                    ByteBufCodecs.DOUBLE, DangerWarningPayload::z, DangerWarningPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(DangerWarningPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (FMLEnvironment.dist.isClient()) {
                com.pablo.tenseicraft.client.gui.SkillHudClientEvents.warnDanger(payload.x(), payload.z());
            }
        });
    }
}
