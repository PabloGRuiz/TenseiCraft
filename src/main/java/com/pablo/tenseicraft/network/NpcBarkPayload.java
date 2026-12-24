package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** S->C: un NPC saluda al jugador; el cliente elige la línea y la muestra en un globo sobre su cabeza. */
public record NpcBarkPayload(int entityId) implements CustomPacketPayload {

    public static final Type<NpcBarkPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "npc_bark"));

    public static final StreamCodec<RegistryFriendlyByteBuf, NpcBarkPayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, NpcBarkPayload::entityId, NpcBarkPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(NpcBarkPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (FMLEnvironment.dist.isClient()) {
                com.pablo.tenseicraft.client.renderer.NpcBarkRenderer.show(payload.entityId());
            }
        });
    }
}
