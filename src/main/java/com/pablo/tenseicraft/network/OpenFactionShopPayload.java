package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.gui.FactionShopScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * S2C: Abre la pantalla de tienda de facción (Mago de la Corte o Segador Espiritual).
 */
public record OpenFactionShopPayload(int entityId, String shopId, String npcName) implements CustomPacketPayload {

    public static final Type<OpenFactionShopPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "open_faction_shop"));

    public static final StreamCodec<RegistryFriendlyByteBuf, OpenFactionShopPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, OpenFactionShopPayload::entityId,
                    ByteBufCodecs.STRING_UTF8, OpenFactionShopPayload::shopId,
                    ByteBufCodecs.STRING_UTF8, OpenFactionShopPayload::npcName,
                    OpenFactionShopPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(OpenFactionShopPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Client.apply(payload, context);
        });
    }

    /** Código solo de cliente, en una clase aparte para que el servidor dedicado nunca la cargue. */
    private static final class Client {
        static void apply(OpenFactionShopPayload payload, IPayloadContext context) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) {
                mc.setScreen(new FactionShopScreen(
                        payload.entityId(), payload.shopId(), payload.npcName()));
            }
        }
    }
}
