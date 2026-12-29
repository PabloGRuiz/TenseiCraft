package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.gui.BaseComputerClientHandler;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;

/**
 * Envía al cliente el escaneo en vivo (radio 10 bloques) de la Computadora de Base.
 */
public record OpenBaseComputerPayload(BlockPos origin, int radius, List<NodeInfo> nodes,
                                      List<WorkerRow> workers, List<ProdRow> production) implements CustomPacketPayload {

    /** Ficha resumida de un trabajador de la base. {@code perMin}: objetos por minuto en turno. */
    public record WorkerRow(String name, int rank, int level, int oficio, int trait, int efficiencyPct,
                            float perMin, String alertKey, String lastReport) {}

    /** Producción estimada de un material (objetos por minuto en turno, sumando todos los trabajadores). */
    public record ProdRow(String itemDescId, float perMin) {}

    public OpenBaseComputerPayload(BlockPos origin, int radius, List<NodeInfo> nodes) {
        this(origin, radius, nodes, List.of(), List.of());
    }

    public static final int KIND_COMPUTER  = 0;
    public static final int KIND_GENERATOR = 1;
    public static final int KIND_CABLE     = 2;
    public static final int KIND_CONNECTOR = 3;
    public static final int KIND_RESISTOR  = 4;
    public static final int KIND_STONE_GEN = 5;
    public static final int KIND_WOOD_GEN  = 6;
    public static final int KIND_WORKER    = 7;

    public static final int STATUS_OFF          = 0;
    public static final int STATUS_ACTIVE       = 1;
    public static final int STATUS_WORKING      = 2;
    public static final int STATUS_IDLE_POWERED = 3;
    public static final int STATUS_OVERLOADED   = 4;

    public record NodeInfo(
            int dx, int dy, int dz,
            int kind,
            int status,
            float value,
            int auxInt,
            String extra,
            int linkDx, int linkDz,
            boolean hasLink
    ) {}

    public static final Type<OpenBaseComputerPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "open_base_computer"));

    public static final StreamCodec<ByteBuf, OpenBaseComputerPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public OpenBaseComputerPayload decode(ByteBuf buf) {
            FriendlyByteBuf fb = new FriendlyByteBuf(buf);
            BlockPos origin = fb.readBlockPos();
            int radius = fb.readVarInt();
            int count = fb.readVarInt();
            List<NodeInfo> list = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                int dx = fb.readByte();
                int dy = fb.readByte();
                int dz = fb.readByte();
                int kind = fb.readByte();
                int status = fb.readByte();
                float value = fb.readFloat();
                int auxInt = fb.readVarInt();
                String extra = fb.readUtf(128);
                boolean hasLink = fb.readBoolean();
                int linkDx = hasLink ? fb.readByte() : 0;
                int linkDz = hasLink ? fb.readByte() : 0;
                list.add(new NodeInfo(dx, dy, dz, kind, status, value, auxInt, extra, linkDx, linkDz, hasLink));
            }
            int wc = fb.readVarInt();
            List<WorkerRow> workers = new ArrayList<>(wc);
            for (int i = 0; i < wc; i++) {
                workers.add(new WorkerRow(fb.readUtf(64), fb.readByte(), fb.readByte(), fb.readByte(), fb.readByte(),
                        fb.readVarInt(), fb.readFloat(), fb.readUtf(96), fb.readUtf(160)));
            }
            int pc = fb.readVarInt();
            List<ProdRow> prod = new ArrayList<>(pc);
            for (int i = 0; i < pc; i++) {
                prod.add(new ProdRow(fb.readUtf(128), fb.readFloat()));
            }
            return new OpenBaseComputerPayload(origin, radius, list, workers, prod);
        }

        @Override
        public void encode(ByteBuf buf, OpenBaseComputerPayload payload) {
            FriendlyByteBuf fb = new FriendlyByteBuf(buf);
            fb.writeBlockPos(payload.origin());
            fb.writeVarInt(payload.radius());
            fb.writeVarInt(payload.nodes().size());
            for (NodeInfo n : payload.nodes()) {
                fb.writeByte(n.dx());
                fb.writeByte(n.dy());
                fb.writeByte(n.dz());
                fb.writeByte(n.kind());
                fb.writeByte(n.status());
                fb.writeFloat(n.value());
                fb.writeVarInt(n.auxInt());
                fb.writeUtf(n.extra() != null ? n.extra() : "", 128);
                fb.writeBoolean(n.hasLink());
                if (n.hasLink()) {
                    fb.writeByte(n.linkDx());
                    fb.writeByte(n.linkDz());
                }
            }
            fb.writeVarInt(payload.workers().size());
            for (WorkerRow w : payload.workers()) {
                fb.writeUtf(clip(w.name(), 64), 64);
                fb.writeByte(w.rank());
                fb.writeByte(w.level());
                fb.writeByte(w.oficio());
                fb.writeByte(w.trait());
                fb.writeVarInt(w.efficiencyPct());
                fb.writeFloat(w.perMin());
                fb.writeUtf(clip(w.alertKey(), 96), 96);
                fb.writeUtf(clip(w.lastReport(), 160), 160);
            }
            fb.writeVarInt(payload.production().size());
            for (ProdRow r : payload.production()) {
                fb.writeUtf(clip(r.itemDescId(), 128), 128);
                fb.writeFloat(r.perMin());
            }
        }
    };

    private static String clip(String s, int max) {
        if (s == null) return "";
        return s.length() > max ? s.substring(0, max) : s;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(OpenBaseComputerPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (FMLEnvironment.dist.isClient()) {
                BaseComputerClientHandler.openOrUpdate(payload);
            }
        });
    }
}
