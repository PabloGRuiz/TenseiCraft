package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.superform.SuperForm;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** C->S: encender o apagar la Forma Super. Todo se comprueba en el servidor. */
public record ToggleSuperFormPayload() implements CustomPacketPayload {

    public static final Type<ToggleSuperFormPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "toggle_super_form"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ToggleSuperFormPayload> STREAM_CODEC =
            StreamCodec.unit(new ToggleSuperFormPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ToggleSuperFormPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) SuperForm.toggle(player);
        });
    }
}
