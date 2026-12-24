package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.skills.SendaEffects;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/** C->S: el jugador eligió en el HUD del grupo a quién van sus curaciones ("" = selección automática). */
public record HealTargetPayload(String targetUuid) implements CustomPacketPayload {

    public static final Type<HealTargetPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "heal_target"));

    public static final StreamCodec<RegistryFriendlyByteBuf, HealTargetPayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.STRING_UTF8, HealTargetPayload::targetUuid, HealTargetPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(HealTargetPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            UUID target = null;
            if (!payload.targetUuid().isEmpty()) {
                try {
                    target = UUID.fromString(payload.targetUuid());
                } catch (IllegalArgumentException ignored) {
                    return;
                }
            }
            SendaEffects.setHealTarget(player, target);
        });
    }
}
