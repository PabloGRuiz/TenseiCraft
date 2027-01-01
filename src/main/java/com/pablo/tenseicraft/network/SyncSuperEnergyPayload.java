package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** S->C: energía de la Forma Super para la barra del HUD (evita reenviar todos los datos RPG). */
public record SyncSuperEnergyPayload(float energy) implements CustomPacketPayload {

    public static final Type<SyncSuperEnergyPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "sync_super_energy"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncSuperEnergyPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.FLOAT, SyncSuperEnergyPayload::energy, SyncSuperEnergyPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(SyncSuperEnergyPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> context.player().getData(ModAttachments.PLAYER_RPG_DATA).setSuperEnergy(payload.energy()));
    }
}
