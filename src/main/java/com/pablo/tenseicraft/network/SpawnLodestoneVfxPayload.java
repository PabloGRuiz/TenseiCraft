package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.renderer.LodestoneAuraVfx;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Paquete genérico S2C para disparar efectos de partículas y screenshake de Lodestone
 * desde hechizos, técnicas de espada, habilidades del jugador y ataques explosivos de rango alto.
 */
public record SpawnLodestoneVfxPayload(
        int effectType,
        double x,
        double y,
        double z,
        double dx,
        double dy,
        double dz,
        int colorRgb,
        float scale,
        int count
) implements CustomPacketPayload {

    public static final int TYPE_RING_BURST = 0;
    public static final int TYPE_SLASH_ARC = 1;
    public static final int TYPE_BEAM_TRAIL = 2;
    public static final int TYPE_VORTEX_SWIRL = 3;
    public static final int TYPE_EXPLOSION_BLAST = 4;
    public static final int TYPE_PILLAR_SURGE = 5;
    public static final int TYPE_PHOENIX_RESURRECTION = 6;

    public static final Type<SpawnLodestoneVfxPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "spawn_lodestone_vfx"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SpawnLodestoneVfxPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public SpawnLodestoneVfxPayload decode(RegistryFriendlyByteBuf buf) {
            return new SpawnLodestoneVfxPayload(
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.DOUBLE.decode(buf),
                    ByteBufCodecs.DOUBLE.decode(buf),
                    ByteBufCodecs.DOUBLE.decode(buf),
                    ByteBufCodecs.DOUBLE.decode(buf),
                    ByteBufCodecs.DOUBLE.decode(buf),
                    ByteBufCodecs.DOUBLE.decode(buf),
                    ByteBufCodecs.INT.decode(buf),
                    ByteBufCodecs.FLOAT.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf)
            );
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, SpawnLodestoneVfxPayload value) {
            ByteBufCodecs.VAR_INT.encode(buf, value.effectType());
            ByteBufCodecs.DOUBLE.encode(buf, value.x());
            ByteBufCodecs.DOUBLE.encode(buf, value.y());
            ByteBufCodecs.DOUBLE.encode(buf, value.z());
            ByteBufCodecs.DOUBLE.encode(buf, value.dx());
            ByteBufCodecs.DOUBLE.encode(buf, value.dy());
            ByteBufCodecs.DOUBLE.encode(buf, value.dz());
            ByteBufCodecs.INT.encode(buf, value.colorRgb());
            ByteBufCodecs.FLOAT.encode(buf, value.scale());
            ByteBufCodecs.VAR_INT.encode(buf, value.count());
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void sendToTracking(ServerLevel level, BlockPos pos, SpawnLodestoneVfxPayload payload) {
        if (level == null || payload == null) return;
        double cx = pos != null ? pos.getX() + 0.5 : payload.x();
        double cy = pos != null ? pos.getY() + 0.5 : payload.y();
        double cz = pos != null ? pos.getZ() + 0.5 : payload.z();
        PacketDistributor.sendToPlayersNear(level, null, cx, cy, cz, 64.0, payload);
    }

    public static void send(ServerLevel level, int effectType, double x, double y, double z,
                            double dx, double dy, double dz, int colorRgb, float scale, int count) {
        sendToTracking(level, BlockPos.containing(x, y, z),
                new SpawnLodestoneVfxPayload(effectType, x, y, z, dx, dy, dz, colorRgb, scale, count));
    }

    public static void handle(SpawnLodestoneVfxPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ClientBridge.dispatch(payload));
    }

    private static class ClientBridge {
        private static void dispatch(SpawnLodestoneVfxPayload payload) {
            LodestoneAuraVfx.handleNetworkVfx(payload);
        }
    }
}
