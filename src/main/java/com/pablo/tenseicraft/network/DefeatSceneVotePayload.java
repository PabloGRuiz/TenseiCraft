package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.aureon.DefeatCinematic;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * C->S: el jugador ya leyó la frase {@code line} de la cinemática conjunta, o quiere saltarla entera ({@code skip}).
 * La escena solo avanza antes de tiempo cuando todo el grupo está de acuerdo.
 */
public record DefeatSceneVotePayload(int scene, int line, boolean skip) implements CustomPacketPayload {

    public static final Type<DefeatSceneVotePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "defeat_scene_vote"));

    public static final StreamCodec<ByteBuf, DefeatSceneVotePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, DefeatSceneVotePayload::scene,
            ByteBufCodecs.INT, DefeatSceneVotePayload::line,
            ByteBufCodecs.BOOL, DefeatSceneVotePayload::skip,
            DefeatSceneVotePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(DefeatSceneVotePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                DefeatCinematic.vote(player, payload.scene(), payload.line(), payload.skip());
            }
        });
    }
}
