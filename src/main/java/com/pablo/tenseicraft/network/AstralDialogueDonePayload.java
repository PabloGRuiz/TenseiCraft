package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.divine.AstralDialogue;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** C->S: el jugador terminó (o saltó) el diálogo astral; el encuentro puede continuar. */
public record AstralDialogueDonePayload(int dialogueId, int choice) implements CustomPacketPayload {

    /** Cerrado sin elegir (o diálogo sin opciones). */
    public AstralDialogueDonePayload(int dialogueId) {
        this(dialogueId, -1);
    }

    public static final Type<AstralDialogueDonePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "astral_dialogue_done"));

    public static final StreamCodec<ByteBuf, AstralDialogueDonePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, AstralDialogueDonePayload::dialogueId,
            ByteBufCodecs.VAR_INT, AstralDialogueDonePayload::choice,
            AstralDialogueDonePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(AstralDialogueDonePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) AstralDialogue.finish(player, payload.dialogueId(), payload.choice());
        });
    }
}
