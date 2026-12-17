package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.map.ClientVoidInvasions;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * S2C: lista completa de Invasiones del Vacío (pendientes o activas) en la dimensión actual del jugador,
 * para dibujar sus zonas en el mapa grande (M) y el minimapa. Se envía solo cuando cambia algo.
 */
public record SyncVoidInvasionsPayload(List<Entry> entries) implements CustomPacketPayload {

    public static final byte STATE_PENDING = 0;
    public static final byte STATE_ACTIVE = 1;
    private static final int MAX_ENTRIES = 64;

    public record Entry(UUID id, int centerX, int centerZ, float radius, int level, byte state, int remaining, int total) {
        public boolean isActive() {
            return state == STATE_ACTIVE;
        }

        static final StreamCodec<FriendlyByteBuf, Entry> CODEC = new StreamCodec<>() {
            @Override
            public Entry decode(FriendlyByteBuf buf) {
                return new Entry(
                        UUIDUtil.STREAM_CODEC.decode(buf),
                        ByteBufCodecs.VAR_INT.decode(buf),
                        ByteBufCodecs.VAR_INT.decode(buf),
                        ByteBufCodecs.FLOAT.decode(buf),
                        ByteBufCodecs.VAR_INT.decode(buf),
                        ByteBufCodecs.BYTE.decode(buf),
                        ByteBufCodecs.VAR_INT.decode(buf),
                        ByteBufCodecs.VAR_INT.decode(buf));
            }

            @Override
            public void encode(FriendlyByteBuf buf, Entry e) {
                UUIDUtil.STREAM_CODEC.encode(buf, e.id());
                ByteBufCodecs.VAR_INT.encode(buf, e.centerX());
                ByteBufCodecs.VAR_INT.encode(buf, e.centerZ());
                ByteBufCodecs.FLOAT.encode(buf, e.radius());
                ByteBufCodecs.VAR_INT.encode(buf, e.level());
                ByteBufCodecs.BYTE.encode(buf, e.state());
                ByteBufCodecs.VAR_INT.encode(buf, e.remaining());
                ByteBufCodecs.VAR_INT.encode(buf, e.total());
            }
        };
    }

    public static final Type<SyncVoidInvasionsPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "sync_void_invasions"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncVoidInvasionsPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public SyncVoidInvasionsPayload decode(RegistryFriendlyByteBuf buf) {
            int n = Math.min(MAX_ENTRIES, buf.readVarInt());
            List<Entry> list = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                list.add(Entry.CODEC.decode(buf));
            }
            return new SyncVoidInvasionsPayload(list);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, SyncVoidInvasionsPayload payload) {
            int n = Math.min(MAX_ENTRIES, payload.entries().size());
            buf.writeVarInt(n);
            for (int i = 0; i < n; i++) {
                Entry.CODEC.encode(buf, payload.entries().get(i));
            }
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(SyncVoidInvasionsPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ClientBridge.apply(payload.entries()));
    }

    private static final class ClientBridge {
        private static void apply(List<Entry> entries) {
            ClientVoidInvasions.set(entries);
        }
    }
}
