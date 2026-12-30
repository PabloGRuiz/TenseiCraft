package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

/**
 * S->C: abre el diálogo cinemático de un dios en el Espacio Astral (o de un NPC, {@code npc:<id>}).
 * {@code choices}: opciones a elegir al final de la última página (vacío = sin opciones).
 */
public record OpenAstralDialoguePayload(int dialogueId, String godId, List<Component> pages, List<Component> choices)
        implements CustomPacketPayload {

    public OpenAstralDialoguePayload(int dialogueId, String godId, List<Component> pages) {
        this(dialogueId, godId, pages, List.of());
    }

    public static final Type<OpenAstralDialoguePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "open_astral_dialogue"));

    public static final StreamCodec<RegistryFriendlyByteBuf, OpenAstralDialoguePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, OpenAstralDialoguePayload::dialogueId,
            ByteBufCodecs.STRING_UTF8, OpenAstralDialoguePayload::godId,
            ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list(32)), OpenAstralDialoguePayload::pages,
            ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list(8)), OpenAstralDialoguePayload::choices,
            OpenAstralDialoguePayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(OpenAstralDialoguePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.pablo.tenseicraft.client.gui.AstralDialogueScreen.open(
                payload.dialogueId(), payload.godId(), payload.pages(), payload.choices()));
    }
}
