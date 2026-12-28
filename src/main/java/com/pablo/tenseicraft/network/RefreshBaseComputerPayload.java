package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.blocks.BaseComputerBlock;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Solicitud cliente -> servidor para refrescar los datos de la Computadora de Base abierta.
 */
public record RefreshBaseComputerPayload(BlockPos origin) implements CustomPacketPayload {

    public static final Type<RefreshBaseComputerPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "refresh_base_computer"));

    public static final StreamCodec<ByteBuf, RefreshBaseComputerPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public RefreshBaseComputerPayload decode(ByteBuf buf) {
            return new RefreshBaseComputerPayload(new FriendlyByteBuf(buf).readBlockPos());
        }

        @Override
        public void encode(ByteBuf buf, RefreshBaseComputerPayload payload) {
            new FriendlyByteBuf(buf).writeBlockPos(payload.origin());
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(RefreshBaseComputerPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                ServerLevel level = player.serverLevel();
                BlockPos pos = payload.origin();
                if (player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64.0D
                        && level.getBlockState(pos).getBlock() instanceof BaseComputerBlock) {
                    BaseComputerBlock.openMonitor(level, pos, player);
                }
            }
        });
    }
}
