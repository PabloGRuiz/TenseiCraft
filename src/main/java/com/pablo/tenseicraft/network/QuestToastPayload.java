package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.gui.QuestHudClientEvents;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record QuestToastPayload(String title, String progressText, boolean isCompleted) implements CustomPacketPayload {

    public static final Type<QuestToastPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "quest_toast"));

    public static final StreamCodec<RegistryFriendlyByteBuf, QuestToastPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8,
                    QuestToastPayload::title,
                    ByteBufCodecs.STRING_UTF8,
                    QuestToastPayload::progressText,
                    ByteBufCodecs.BOOL,
                    QuestToastPayload::isCompleted,
                    QuestToastPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(QuestToastPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Client.apply(payload, context);
        });
    }

    /** Código solo de cliente, en una clase aparte para que el servidor dedicado nunca la cargue. */
    private static final class Client {
        static void apply(QuestToastPayload payload, IPayloadContext context) {
            if (FMLEnvironment.dist.isClient()) {
                String title = (payload.title() != null && payload.title().startsWith("tenseicraft."))
                        ? I18n.get(payload.title())
                        : payload.title();
                String progress = (payload.progressText() != null && payload.progressText().startsWith("tenseicraft."))
                        ? I18n.get(payload.progressText())
                        : payload.progressText();
                QuestHudClientEvents.triggerToast(title, progress, payload.isCompleted());
            }
        }
    }
}
