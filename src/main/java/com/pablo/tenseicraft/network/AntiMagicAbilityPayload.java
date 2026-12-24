package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.magic.AntiMagicAbilities;
import com.pablo.tenseicraft.magic.AntiMagicAbility;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Paquete C->S: el jugador Antimagia pulsó la tecla de lanzamiento (o un atajo rápido) de Iron's con una técnica
 * de espada seleccionada en la rueda. Se ejecuta por {@link AntiMagicAbilities}, sin pasar por el lanzamiento de Iron's.
 */
public record AntiMagicAbilityPayload(String abilityId) implements CustomPacketPayload {

    public static final Type<AntiMagicAbilityPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "antimagic_ability"));

    public static final StreamCodec<RegistryFriendlyByteBuf, AntiMagicAbilityPayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.STRING_UTF8, AntiMagicAbilityPayload::abilityId, AntiMagicAbilityPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(AntiMagicAbilityPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            AntiMagicAbility ability = AntiMagicAbility.byId(payload.abilityId());
            if (ability != null) {
                AntiMagicAbilities.tryCast(player, ability);
            }
        });
    }
}
