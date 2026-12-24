package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.vfx.CombatFeedbackManager;
import com.pablo.tenseicraft.client.vfx.ElementalMarkRenderer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Paquete S2C unificado para Game Feel AAA en el cliente:
 * 0 = Camera Shake, 1 = Viñeta/Flash de pantalla, 2 = Texto Flotante 3D, 3 = Marca Elemental sobre entidad.
 */
public record CombatFeedbackPayload(
        int kind,
        double x,
        double y,
        double z,
        int intA,
        int intB,
        float floatA,
        String text
) implements CustomPacketPayload {

    public static final int KIND_CAMERA_SHAKE = 0;
    public static final int KIND_SCREEN_FLASH = 1;
    public static final int KIND_FLOATING_TEXT = 2;
    public static final int KIND_ENTITY_MARK = 3;

    public static final Type<CombatFeedbackPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "combat_feedback"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CombatFeedbackPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public CombatFeedbackPayload decode(RegistryFriendlyByteBuf buf) {
            return new CombatFeedbackPayload(
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.DOUBLE.decode(buf),
                    ByteBufCodecs.DOUBLE.decode(buf),
                    ByteBufCodecs.DOUBLE.decode(buf),
                    ByteBufCodecs.INT.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.FLOAT.decode(buf),
                    ByteBufCodecs.STRING_UTF8.decode(buf)
            );
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, CombatFeedbackPayload val) {
            ByteBufCodecs.VAR_INT.encode(buf, val.kind());
            ByteBufCodecs.DOUBLE.encode(buf, val.x());
            ByteBufCodecs.DOUBLE.encode(buf, val.y());
            ByteBufCodecs.DOUBLE.encode(buf, val.z());
            ByteBufCodecs.INT.encode(buf, val.intA());
            ByteBufCodecs.VAR_INT.encode(buf, val.intB());
            ByteBufCodecs.FLOAT.encode(buf, val.floatA());
            ByteBufCodecs.STRING_UTF8.encode(buf, val.text() != null ? val.text() : "");
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void sendCameraShake(ServerPlayer player, float intensity, int durationTicks) {
        if (player == null) return;
        PacketDistributor.sendToPlayer(player, new CombatFeedbackPayload(
                KIND_CAMERA_SHAKE, 0.0D, 0.0D, 0.0D, 0, Math.max(1, durationTicks), intensity, ""));
    }

    public static void sendScreenFlash(ServerPlayer player, int colorRgb, float alpha, int durationTicks) {
        if (player == null) return;
        PacketDistributor.sendToPlayer(player, new CombatFeedbackPayload(
                KIND_SCREEN_FLASH, 0.0D, 0.0D, 0.0D, colorRgb, Math.max(1, durationTicks), alpha, ""));
    }

    public static void sendFloatingText(ServerLevel level, double x, double y, double z,
                                        String text, int colorRgb, float scale) {
        if (level == null || text == null || text.isEmpty()) return;
        PacketDistributor.sendToPlayersNear(level, null, x, y, z, 48.0D, new CombatFeedbackPayload(
                KIND_FLOATING_TEXT, x, y, z, colorRgb, 22, scale, text));
    }

    public static void sendEntityMark(ServerLevel level, int entityId, String elementId, int durationTicks) {
        if (level == null) return;
        var entity = level.getEntity(entityId);
        if (entity == null) return;
        PacketDistributor.sendToPlayersNear(level, null, entity.getX(), entity.getY(), entity.getZ(), 56.0D,
                new CombatFeedbackPayload(
                        KIND_ENTITY_MARK, entity.getX(), entity.getY(), entity.getZ(),
                        entityId, Math.max(0, durationTicks), 1.0F, elementId != null ? elementId : ""));
    }

    public static void handle(CombatFeedbackPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ClientBridge.dispatch(payload));
    }

    private static final class ClientBridge {
        private static void dispatch(CombatFeedbackPayload p) {
            switch (p.kind()) {
                case KIND_CAMERA_SHAKE -> CombatFeedbackManager.triggerCameraShake(p.floatA(), p.intB());
                case KIND_SCREEN_FLASH -> CombatFeedbackManager.triggerScreenFlash(p.intA(), p.floatA(), p.intB());
                case KIND_FLOATING_TEXT -> CombatFeedbackManager.spawnFloatingText(
                        p.x(), p.y(), p.z(), p.text(), p.intA(), p.floatA(), p.intB());
                case KIND_ENTITY_MARK -> ElementalMarkRenderer.setEntityMark(p.intA(), p.text(), p.intB());
                default -> {}
            }
        }
    }
}
