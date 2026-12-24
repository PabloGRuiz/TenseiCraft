package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** S->C: un compañero dice una frase de combate; el cliente elige una variante de la clave y la muestra en globo. */
public record CombatBarkPayload(int entityId, String keyBase) implements CustomPacketPayload {

    public static final Type<CombatBarkPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "combat_bark"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CombatBarkPayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, CombatBarkPayload::entityId,
                    ByteBufCodecs.STRING_UTF8, CombatBarkPayload::keyBase, CombatBarkPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(CombatBarkPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (FMLEnvironment.dist.isClient()) {
                com.pablo.tenseicraft.client.renderer.NpcBarkRenderer.showKey(payload.entityId(), payload.keyBase());
            }
        });
    }
}
