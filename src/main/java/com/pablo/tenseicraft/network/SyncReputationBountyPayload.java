package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import net.minecraft.client.Minecraft;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Paquete delta ligero S2C para sincronizar reputación, recompensa y saldo virtual de Tencs
 * sin serializar todo el NBT completo de {@link PlayerRpgData}.
 */
public record SyncReputationBountyPayload(int reputationScore, long bounty, long lastLeoHuntTick, long tencsBalance) implements CustomPacketPayload {

    public static final Type<SyncReputationBountyPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "sync_reputation_bounty"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncReputationBountyPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SyncReputationBountyPayload::reputationScore,
            ByteBufCodecs.VAR_LONG, SyncReputationBountyPayload::bounty,
            ByteBufCodecs.VAR_LONG, SyncReputationBountyPayload::lastLeoHuntTick,
            ByteBufCodecs.VAR_LONG, SyncReputationBountyPayload::tencsBalance,
            SyncReputationBountyPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(SyncReputationBountyPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Client.apply(payload, context);
        });
    }

    /** Código solo de cliente, en una clase aparte para que el servidor dedicado nunca la cargue. */
    private static final class Client {
        static void apply(SyncReputationBountyPayload payload, IPayloadContext context) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) return;
            PlayerRpgData data = mc.player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null) {
                data.setReputationScore(payload.reputationScore());
                data.setBounty(payload.bounty());
                data.setLastLeoHuntTick(payload.lastLeoHuntTick());
                data.setTencsBalance(payload.tencsBalance());
            }
        }
    }
}
