package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.story.MainStoryEvents;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * C2S: el jugador terminó la conversación interactiva con su Dios sobre el Abismo
 * y recibe la Gracia de Rezo para abrir portales de obsidiana llorosa + inicio del Capítulo 2.
 */
public record FinishDivineAbyssTalkPayload() implements CustomPacketPayload {

    public static final Type<FinishDivineAbyssTalkPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "finish_divine_abyss_talk"));

    public static final StreamCodec<ByteBuf, FinishDivineAbyssTalkPayload> STREAM_CODEC =
            StreamCodec.unit(new FinishDivineAbyssTalkPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(FinishDivineAbyssTalkPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                MainStoryEvents.onDivineAbyssTalkFinished(player);
            }
        });
    }
}
