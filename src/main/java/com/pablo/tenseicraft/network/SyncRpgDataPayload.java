package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.gui.AliceTechniquesShopScreen;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record SyncRpgDataPayload(CompoundTag tag) implements CustomPacketPayload {
    public static final Type<SyncRpgDataPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "sync_rpg_data"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncRpgDataPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.COMPOUND_TAG,
            SyncRpgDataPayload::tag,
            SyncRpgDataPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(SyncRpgDataPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Client.apply(payload, context);
        });
    }

    /** Código solo de cliente, en una clase aparte para que el servidor dedicado nunca la cargue. */
    private static final class Client {
        static void apply(SyncRpgDataPayload payload, IPayloadContext context) {
            Player player = context.player();
            if (player != null) {
                PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
                if (data != null) {
                    data.deserializeNBT(player.registryAccess(), payload.tag());
                    Minecraft mc = Minecraft.getInstance();
                    if (mc.screen instanceof AliceTechniquesShopScreen shop) {
                        shop.refreshFromServer();
                    }
                }
            }
        }
    }
}
