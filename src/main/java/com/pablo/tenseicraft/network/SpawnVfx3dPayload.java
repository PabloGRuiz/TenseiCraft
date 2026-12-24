package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.vfx.Vfx3dManager;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Paquete ligero S2C para renderizar VFX geométricos 3D emisivos en el cliente:
 * 0 = Slash Arc, 1 = Magic Circle, 2 = Shockwave Ring, 3 = Energy Pillar, 4 = Dash Burst,
 * 5 = Cast Seal (vertical frente al lanzador), 6 = Heal Aura (anillos ascendentes),
 * 7 = Domain Dome (cúpula 3D), 8 = Impact Cross (destello en cruz 3D).
 */
public record SpawnVfx3dPayload(
        int vfxType,
        double x,
        double y,
        double z,
        float yawDeg,
        float pitchDeg,
        float rollDeg,
        int colorRgb,
        float scale,
        int durationTicks
) implements CustomPacketPayload {

    public static final int TYPE_SLASH_ARC = 0;
    public static final int TYPE_MAGIC_CIRCLE = 1;
    public static final int TYPE_SHOCKWAVE_RING = 2;
    public static final int TYPE_ENERGY_PILLAR = 3;
    public static final int TYPE_DASH_BURST = 4;
    public static final int TYPE_CAST_SEAL = 5;
    public static final int TYPE_HEAL_AURA = 6;
    public static final int TYPE_DOMAIN_DOME = 7;
    public static final int TYPE_IMPACT_CROSS = 8;
    public static final int TYPE_ANTIMAGIC_SLASH = 9;
    public static final int TYPE_SPELL_NULLIFY = 10;
    public static final int TYPE_NOBLE_AURA = 11;
    public static final int TYPE_TELEGRAPH_CIRCLE = 12;
    public static final int TYPE_TELEGRAPH_LINE = 13;
    public static final int TYPE_TELEGRAPH_TARGET = 14;
    public static final int TYPE_REACTION_BURST = 15;
    public static final int TYPE_REACTION_VORTEX = 16;

    public static final Type<SpawnVfx3dPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "spawn_vfx_3d"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SpawnVfx3dPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public SpawnVfx3dPayload decode(RegistryFriendlyByteBuf buf) {
            return new SpawnVfx3dPayload(
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.DOUBLE.decode(buf),
                    ByteBufCodecs.DOUBLE.decode(buf),
                    ByteBufCodecs.DOUBLE.decode(buf),
                    ByteBufCodecs.FLOAT.decode(buf),
                    ByteBufCodecs.FLOAT.decode(buf),
                    ByteBufCodecs.FLOAT.decode(buf),
                    ByteBufCodecs.INT.decode(buf),
                    ByteBufCodecs.FLOAT.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf)
            );
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, SpawnVfx3dPayload val) {
            ByteBufCodecs.VAR_INT.encode(buf, val.vfxType());
            ByteBufCodecs.DOUBLE.encode(buf, val.x());
            ByteBufCodecs.DOUBLE.encode(buf, val.y());
            ByteBufCodecs.DOUBLE.encode(buf, val.z());
            ByteBufCodecs.FLOAT.encode(buf, val.yawDeg());
            ByteBufCodecs.FLOAT.encode(buf, val.pitchDeg());
            ByteBufCodecs.FLOAT.encode(buf, val.rollDeg());
            ByteBufCodecs.INT.encode(buf, val.colorRgb());
            ByteBufCodecs.FLOAT.encode(buf, val.scale());
            ByteBufCodecs.VAR_INT.encode(buf, val.durationTicks());
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void sendToNear(ServerLevel level, SpawnVfx3dPayload payload) {
        if (level == null || payload == null) return;
        PacketDistributor.sendToPlayersNear(level, null, payload.x(), payload.y(), payload.z(), 72.0D, payload);
    }

    public static void sendSlash(ServerLevel level, double x, double y, double z,
                                 float yawDeg, float pitchDeg, float rollDeg,
                                 int colorRgb, float scale, int durationTicks) {
        sendToNear(level, new SpawnVfx3dPayload(
                TYPE_SLASH_ARC, x, y, z, yawDeg, pitchDeg, rollDeg, colorRgb, scale, durationTicks));
    }

    public static void sendMagicCircle(ServerLevel level, double x, double y, double z,
                                       float yawDeg, float pitchDeg,
                                       int colorRgb, float scale, int durationTicks) {
        sendToNear(level, new SpawnVfx3dPayload(
                TYPE_MAGIC_CIRCLE, x, y, z, yawDeg, pitchDeg, 0.0F, colorRgb, scale, durationTicks));
    }

    public static void sendShockwave(ServerLevel level, double x, double y, double z,
                                     int colorRgb, float scale, int durationTicks) {
        sendToNear(level, new SpawnVfx3dPayload(
                TYPE_SHOCKWAVE_RING, x, y, z, 0.0F, 0.0F, 0.0F, colorRgb, scale, durationTicks));
    }

    public static void sendPillar(ServerLevel level, double x, double y, double z,
                                  int colorRgb, float scale, int durationTicks) {
        sendToNear(level, new SpawnVfx3dPayload(
                TYPE_ENERGY_PILLAR, x, y, z, 0.0F, 0.0F, 0.0F, colorRgb, scale, durationTicks));
    }

    public static void sendDashBurst(ServerLevel level, double x, double y, double z,
                                     float yawDeg, float pitchDeg,
                                     int colorRgb, float scale, int durationTicks) {
        sendToNear(level, new SpawnVfx3dPayload(
                TYPE_DASH_BURST, x, y, z, yawDeg, pitchDeg, 0.0F, colorRgb, scale, durationTicks));
    }

    public static void sendCastSeal(ServerLevel level, double x, double y, double z,
                                    float yawDeg, float pitchDeg,
                                    int colorRgb, float scale, int durationTicks) {
        sendToNear(level, new SpawnVfx3dPayload(
                TYPE_CAST_SEAL, x, y, z, yawDeg, pitchDeg, 0.0F, colorRgb, scale, durationTicks));
    }

    public static void sendHealAura(ServerLevel level, double x, double y, double z,
                                    int colorRgb, float scale, int durationTicks) {
        sendToNear(level, new SpawnVfx3dPayload(
                TYPE_HEAL_AURA, x, y, z, 0.0F, 0.0F, 0.0F, colorRgb, scale, durationTicks));
    }

    public static void sendDomainDome(ServerLevel level, double x, double y, double z,
                                      int colorRgb, float scale, int durationTicks) {
        sendToNear(level, new SpawnVfx3dPayload(
                TYPE_DOMAIN_DOME, x, y, z, 0.0F, 0.0F, 0.0F, colorRgb, scale, durationTicks));
    }

    public static void sendImpactCross(ServerLevel level, double x, double y, double z,
                                       float yawDeg, float rollDeg,
                                       int colorRgb, float scale, int durationTicks) {
        sendToNear(level, new SpawnVfx3dPayload(
                TYPE_IMPACT_CROSS, x, y, z, yawDeg, 0.0F, rollDeg, colorRgb, scale, durationTicks));
    }

    public static void sendAntiMagicSlash(ServerLevel level, double x, double y, double z,
                                          float yawDeg, float pitchDeg,
                                          float scale, int durationTicks) {
        float roll = (level != null && (level.getGameTime() & 1L) == 0L) ? -34.0F : 34.0F;
        sendToNear(level, new SpawnVfx3dPayload(
                TYPE_ANTIMAGIC_SLASH, x, y, z, yawDeg, pitchDeg, roll, 0x111114, scale, durationTicks));
    }

    public static void sendSpellNullify(ServerLevel level, double x, double y, double z,
                                        float scale, int durationTicks) {
        sendToNear(level, new SpawnVfx3dPayload(
                TYPE_SPELL_NULLIFY, x, y, z, 0.0F, 0.0F, 0.0F, 0x222228, scale, durationTicks));
    }

    public static void sendNobleAura(ServerLevel level, double x, double y, double z,
                                     int colorRgb, float scale, int durationTicks) {
        sendToNear(level, new SpawnVfx3dPayload(
                TYPE_NOBLE_AURA, x, y, z, 0.0F, 0.0F, 0.0F, colorRgb, scale, durationTicks));
    }

    public static void sendTelegraphCircle(ServerLevel level, double x, double y, double z,
                                           int colorRgb, float radius, int durationTicks) {
        sendToNear(level, new SpawnVfx3dPayload(
                TYPE_TELEGRAPH_CIRCLE, x, y, z, 0.0F, 0.0F, 0.0F, colorRgb, radius, durationTicks));
    }

    public static void sendTelegraphLine(ServerLevel level, double x, double y, double z,
                                         float yawDeg, int colorRgb, float length, int durationTicks) {
        sendToNear(level, new SpawnVfx3dPayload(
                TYPE_TELEGRAPH_LINE, x, y, z, yawDeg, 0.0F, 0.0F, colorRgb, length, durationTicks));
    }

    public static void sendTelegraphTarget(ServerLevel level, double x, double y, double z,
                                           int colorRgb, float radius, int durationTicks) {
        sendToNear(level, new SpawnVfx3dPayload(
                TYPE_TELEGRAPH_TARGET, x, y, z, 0.0F, 0.0F, 0.0F, colorRgb, radius, durationTicks));
    }

    public static void sendReactionBurst(ServerLevel level, double x, double y, double z,
                                         int colorRgb, float scale, int durationTicks) {
        sendToNear(level, new SpawnVfx3dPayload(
                TYPE_REACTION_BURST, x, y, z, 0.0F, 0.0F, 0.0F, colorRgb, scale, durationTicks));
    }

    public static void sendReactionVortex(ServerLevel level, double x, double y, double z,
                                          int colorRgb, float scale, int durationTicks) {
        sendToNear(level, new SpawnVfx3dPayload(
                TYPE_REACTION_VORTEX, x, y, z, 0.0F, 0.0F, 0.0F, colorRgb, scale, durationTicks));
    }

    public static void handle(SpawnVfx3dPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ClientBridge.dispatch(payload));
    }

    private static final class ClientBridge {
        private static void dispatch(SpawnVfx3dPayload payload) {
            Vfx3dManager.spawn(payload);
        }
    }
}
