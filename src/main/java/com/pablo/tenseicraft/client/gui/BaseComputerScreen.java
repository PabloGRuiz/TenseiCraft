package com.pablo.tenseicraft.client.gui;

import com.pablo.tenseicraft.network.OpenBaseComputerPayload;
import com.pablo.tenseicraft.network.OpenBaseComputerPayload.NodeInfo;
import com.pablo.tenseicraft.network.RefreshBaseComputerPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Pantalla de solo lectura de la Computadora de Base:
 * Muestra una maqueta 2D (radio 10 bloques = grilla 21x21) con estaciones de trabajo,
 * generadores de EV, cables, conectores enlazados, resistencias y trabajadores, junto con
 * el resumen de potencia, autonomía del combustible y estado de cada nodo.
 */
public class BaseComputerScreen extends Screen {

    private static final int GUI_W = 416;
    private static final int GUI_H = 248;
    private static final int CELL_SIZE = 9; // 21 * 9 = 189 px

    private OpenBaseComputerPayload data;
    private int leftPos;
    private int topPos;
    private int mapX;
    private int mapY;
    private int mapSize;

    @Nullable
    private NodeInfo selectedNode;

    /** Vista del panel inferior derecho cuando no inspeccionas nada: 0 producción, 1 trabajadores, 2 informes. */
    private static int viewMode = 0;
    private int listScroll = 0;

    public BaseComputerScreen(OpenBaseComputerPayload payload) {
        super(Component.translatable("tenseicraft.base_computer.title"));
        this.data = payload;
    }

    public void updateData(OpenBaseComputerPayload payload) {
        this.data = payload;
        if (selectedNode != null) {
            NodeInfo match = null;
            for (NodeInfo n : payload.nodes()) {
                if (n.dx() == selectedNode.dx() && n.dz() == selectedNode.dz() && n.kind() == selectedNode.kind()) {
                    match = n;
                    break;
                }
            }
            selectedNode = match;
        }
    }

    @Override
    protected void init() {
        super.init();
        this.leftPos = (this.width - GUI_W) / 2;
        this.topPos = (this.height - GUI_H) / 2;
        int gridCells = data.radius() * 2 + 1;
        this.mapSize = gridCells * CELL_SIZE;
        this.mapX = leftPos + 14;
        this.mapY = topPos + 30;

        int btnY = topPos + GUI_H - 26;
        int rightX = mapX + mapSize + 14;
        int rightW = (leftPos + GUI_W - 12) - rightX;

        int box2Y = mapY - 2 + 84 + 8;
        this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.base_computer.view." + viewMode), b -> {
            viewMode = (viewMode + 1) % 3;
            listScroll = 0;
            this.selectedNode = null;
            this.rebuildWidgets();
        }).bounds(rightX + rightW - 78, box2Y + 3, 74, 12)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("tenseicraft.base_computer.view.tip")))
                .build());

        this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.base_computer.refresh"), b -> {
            PacketDistributor.sendToServer(new RefreshBaseComputerPayload(data.origin()));
        }).bounds(rightX, btnY, (rightW - 6) / 2, 18).build());

        this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.base_computer.close"), b -> {
            this.onClose();
        }).bounds(rightX + (rightW - 6) / 2 + 6, btnY, (rightW - 6) / 2, 18).build());
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        guiGraphics.fill(0, 0, this.width, this.height, 0xA005070D);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(guiGraphics, mouseX, mouseY, partialTick);

        // Marco principal estilo consola oscura de Voidsteel
        guiGraphics.fillGradient(leftPos, topPos, leftPos + GUI_W, topPos + GUI_H, 0xF40B0F1A, 0xF8121728);
        guiGraphics.renderOutline(leftPos, topPos, GUI_W, GUI_H, 0xFF7B52C9);
        guiGraphics.renderOutline(leftPos + 2, topPos + 2, GUI_W - 4, GUI_H - 4, 0xFF2B2742);

        // Cabecera
        guiGraphics.drawString(this.font,
                Component.translatable("tenseicraft.base_computer.title").getString(),
                leftPos + 14, topPos + 10, 0xFF8CE8FF, true);
        String radiusLabel = I18n.get("tenseicraft.base_computer.radius", data.radius());
        guiGraphics.drawString(this.font, radiusLabel,
                leftPos + GUI_W - 14 - this.font.width(radiusLabel), topPos + 10, 0xFF9AA3B8, false);
        guiGraphics.hLine(leftPos + 10, leftPos + GUI_W - 10, topPos + 22, 0xFF393259);

        // Mapa maqueta izquierdo
        NodeInfo hovered = renderBaseMap(guiGraphics, mouseX, mouseY);

        // Panel derecho: resumen global + ficha detallada del nodo bajo ratón o seleccionado
        renderRightPanel(guiGraphics, hovered != null ? hovered : selectedNode);

        super.render(guiGraphics, mouseX, mouseY, partialTick);
    }

    @Nullable
    private NodeInfo renderBaseMap(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        int r = data.radius();
        int gridCells = r * 2 + 1;

        // Fondo de maqueta
        guiGraphics.fill(mapX - 2, mapY - 2, mapX + mapSize + 2, mapY + mapSize + 2, 0xFF070A12);
        guiGraphics.renderOutline(mapX - 2, mapY - 2, mapSize + 4, mapSize + 4, 0xFF3E4A6E);

        // Grilla sutil
        for (int i = 0; i <= gridCells; i++) {
            int gx = mapX + i * CELL_SIZE;
            int gy = mapY + i * CELL_SIZE;
            int lineCol = (i == r || i == r + 1) ? 0x336088B8 : 0x1A485475;
            guiGraphics.vLine(gx, mapY, mapY + mapSize, lineCol);
            guiGraphics.hLine(mapX, mapX + mapSize, gy, lineCol);
        }

        // Indicador Norte
        guiGraphics.drawString(this.font, "N", mapX + mapSize / 2 - 2, mapY - 10, 0xFF70D8FF, false);

        // Primero dibujar enlaces inalámbricos entre Conectores (línea punteada)
        for (NodeInfo n : data.nodes()) {
            if (n.kind() == OpenBaseComputerPayload.KIND_CONNECTOR && n.hasLink()) {
                int x1 = mapX + (n.dx() + r) * CELL_SIZE + CELL_SIZE / 2;
                int y1 = mapY + (n.dz() + r) * CELL_SIZE + CELL_SIZE / 2;
                int x2 = mapX + (n.linkDx() + r) * CELL_SIZE + CELL_SIZE / 2;
                int y2 = mapY + (n.linkDz() + r) * CELL_SIZE + CELL_SIZE / 2;
                drawDottedLine(guiGraphics, x1, y1, x2, y2, 0xAA4DE8FF);
            }
        }

        // Orden de dibujo por prioridad: cables -> conectores/resistencias -> generadores/estaciones -> computadora -> trabajadores
        int[] drawOrder = {
                OpenBaseComputerPayload.KIND_CABLE,
                OpenBaseComputerPayload.KIND_RESISTOR,
                OpenBaseComputerPayload.KIND_CONNECTOR,
                OpenBaseComputerPayload.KIND_GENERATOR,
                OpenBaseComputerPayload.KIND_STONE_GEN,
                OpenBaseComputerPayload.KIND_WOOD_GEN,
                OpenBaseComputerPayload.KIND_COMPUTER,
                OpenBaseComputerPayload.KIND_WORKER
        };

        boolean blink = ((System.currentTimeMillis() / 350L) % 2L) == 0L;
        NodeInfo hovered = null;

        for (int targetKind : drawOrder) {
            for (NodeInfo n : data.nodes()) {
                if (n.kind() != targetKind) continue;
                int cx = mapX + (n.dx() + r) * CELL_SIZE;
                int cy = mapY + (n.dz() + r) * CELL_SIZE;

                int fill = colorForNode(n, blink);
                int pad = (targetKind == OpenBaseComputerPayload.KIND_CABLE) ? 2 : 1;
                guiGraphics.fill(cx + pad, cy + pad, cx + CELL_SIZE - pad, cy + CELL_SIZE - pad, fill);

                if (targetKind == OpenBaseComputerPayload.KIND_COMPUTER) {
                    guiGraphics.renderOutline(cx, cy, CELL_SIZE, CELL_SIZE, 0xFFFFFFFF);
                } else if (targetKind == OpenBaseComputerPayload.KIND_WORKER) {
                    guiGraphics.renderOutline(cx + 1, cy + 1, CELL_SIZE - 2, CELL_SIZE - 2,
                            n.status() == OpenBaseComputerPayload.STATUS_OVERLOADED ? 0xFFFF3333 : 0xFFFFE57F);
                } else if (targetKind == OpenBaseComputerPayload.KIND_STONE_GEN
                        || targetKind == OpenBaseComputerPayload.KIND_WOOD_GEN
                        || targetKind == OpenBaseComputerPayload.KIND_GENERATOR) {
                    guiGraphics.renderOutline(cx + 1, cy + 1, CELL_SIZE - 2, CELL_SIZE - 2, 0xAA000000);
                }

                // Selección / Hover
                boolean isSel = selectedNode != null
                        && selectedNode.dx() == n.dx() && selectedNode.dz() == n.dz() && selectedNode.kind() == n.kind();
                if (isSel) {
                    guiGraphics.renderOutline(cx - 1, cy - 1, CELL_SIZE + 2, CELL_SIZE + 2, 0xFFFFFF55);
                }
                if (mouseX >= cx && mouseX < cx + CELL_SIZE && mouseY >= cy && mouseY < cy + CELL_SIZE) {
                    hovered = n;
                }
            }
        }

        if (hovered != null) {
            int cx = mapX + (hovered.dx() + r) * CELL_SIZE;
            int cy = mapY + (hovered.dz() + r) * CELL_SIZE;
            guiGraphics.renderOutline(cx - 1, cy - 1, CELL_SIZE + 2, CELL_SIZE + 2, 0xFFFFFFFF);
        }

        // Leyenda compacta bajo el mapa
        int legY = mapY + mapSize + 7;
        drawLegendDot(guiGraphics, mapX, legY, 0xFFB05CFF, I18n.get("tenseicraft.base_computer.leg.gen"));
        drawLegendDot(guiGraphics, mapX + 48, legY, 0xFF42E06E, I18n.get("tenseicraft.base_computer.leg.work"));
        drawLegendDot(guiGraphics, mapX + 102, legY, 0xFFFF4444, I18n.get("tenseicraft.base_computer.leg.alert"));
        drawLegendDot(guiGraphics, mapX + 150, legY, 0xFFFFD84D, I18n.get("tenseicraft.base_computer.leg.npc"));

        return hovered;
    }

    private void drawLegendDot(GuiGraphics g, int x, int y, int col, String label) {
        g.fill(x, y + 1, x + 6, y + 7, col);
        g.drawString(this.font, label, x + 8, y, 0xFFB5BDD0, false);
    }

    private void renderRightPanel(GuiGraphics g, @Nullable NodeInfo focus) {
        int rx = mapX + mapSize + 14;
        int ry = mapY - 2;
        int rw = (leftPos + GUI_W - 12) - rx;

        // Calcular resumen global
        double totalEv = 0.0;
        int genOn = 0, genTotal = 0;
        int minBurnTicks = Integer.MAX_VALUE;
        int stWorking = 0, stIdlePow = 0, stOff = 0, stOver = 0;
        int workersTotal = 0, workersAlert = 0;

        for (NodeInfo n : data.nodes()) {
            switch (n.kind()) {
                case OpenBaseComputerPayload.KIND_GENERATOR -> {
                    genTotal++;
                    if (n.status() == OpenBaseComputerPayload.STATUS_ACTIVE) {
                        genOn++;
                        totalEv += n.value();
                        if (n.auxInt() > 0 && n.auxInt() < minBurnTicks) {
                            minBurnTicks = n.auxInt();
                        }
                    }
                }
                case OpenBaseComputerPayload.KIND_STONE_GEN, OpenBaseComputerPayload.KIND_WOOD_GEN -> {
                    if (n.status() == OpenBaseComputerPayload.STATUS_WORKING) stWorking++;
                    else if (n.status() == OpenBaseComputerPayload.STATUS_IDLE_POWERED) stIdlePow++;
                    else if (n.status() == OpenBaseComputerPayload.STATUS_OVERLOADED) stOver++;
                    else stOff++;
                }
                case OpenBaseComputerPayload.KIND_WORKER -> {
                    workersTotal++;
                    if (n.status() == OpenBaseComputerPayload.STATUS_OVERLOADED) workersAlert++;
                }
            }
        }

        // Caja 1: Resumen de la Base
        int box1H = 84;
        g.fill(rx, ry, rx + rw, ry + box1H, 0xCC0D1220);
        g.renderOutline(rx, ry, rw, box1H, 0xFF3A355C);

        int ty = ry + 6;
        g.drawString(this.font, I18n.get("tenseicraft.base_computer.summary"), rx + 6, ty, 0xFFD8B4FE, true);
        ty += 13;
        g.drawString(this.font, I18n.get("tenseicraft.base_computer.total_power", String.format("%.1f", totalEv)), rx + 6, ty, 0xFFE2E8F0, false);
        ty += 11;
        g.drawString(this.font, I18n.get("tenseicraft.base_computer.generators", genOn, genTotal), rx + 6, ty, genOn > 0 ? 0xFFC084FC : 0xFF94A3B8, false);
        ty += 11;
        String minAuto = (minBurnTicks == Integer.MAX_VALUE) ? "--:--" : formatTicks(minBurnTicks);
        g.drawString(this.font, I18n.get("tenseicraft.base_computer.autonomy", minAuto), rx + 6, ty, 0xFF7DD3FC, false);
        ty += 11;
        g.drawString(this.font, I18n.get("tenseicraft.base_computer.stations", stWorking, (stWorking + stIdlePow + stOff + stOver)), rx + 6, ty,
                stOver > 0 ? 0xFFFF6B6B : (stWorking > 0 ? 0xFF4ADE80 : 0xFFCBD5E1), false);
        ty += 11;
        g.drawString(this.font, I18n.get("tenseicraft.base_computer.workers", workersTotal, workersAlert), rx + 6, ty,
                workersAlert > 0 ? 0xFFFFB020 : 0xFFFDE047, false);

        // Caja 2: Ficha de Detalle del nodo seleccionado / bajo ratón
        int box2Y = ry + box1H + 8;
        int box2H = (topPos + GUI_H - 32) - box2Y;
        g.fill(rx, box2Y, rx + rw, box2Y + box2H, 0xCC0D1220);
        g.renderOutline(rx, box2Y, rw, box2H, 0xFF3A355C);

        int dy = box2Y + 6;
        if (focus == null) {
            renderListView(g, rx, box2Y, rw, box2H);
            return;
        }

        List<String> lines = buildNodeDetails(focus);
        int idx = 0;
        for (String raw : lines) {
            if (dy > box2Y + box2H - 12) break;
            for (var wrapped : this.font.split(Component.literal(raw), rw - 12)) {
                if (dy > box2Y + box2H - 12) break;
                g.drawString(this.font, wrapped, rx + 6, dy, idx == 0 ? 0xFF8CE8FF : 0xFFE2E8F0, idx == 0);
                dy += 10;
            }
            idx++;
        }
    }

    /** Panel sin inspección: producción por minuto, fichas de trabajadores o últimos informes de ausencia. */
    private void renderListView(GuiGraphics g, int rx, int box2Y, int rw, int box2H) {
        int dy = box2Y + 6;
        g.drawString(this.font, I18n.get("tenseicraft.base_computer.view_title." + viewMode), rx + 6, dy, 0xFFD8B4FE, true);
        dy += 14;
        List<String> lines = new ArrayList<>();
        switch (viewMode) {
            case 0 -> {
                if (data.production().isEmpty()) {
                    lines.add("§8" + I18n.get("tenseicraft.base_computer.prod.none"));
                } else {
                    for (OpenBaseComputerPayload.ProdRow r : data.production()) {
                        lines.add("§f" + I18n.get(r.itemDescId()) + " §7≈ §a" + String.format(java.util.Locale.ROOT, "%.1f", r.perMin()) + "§7/min");
                    }
                }
                lines.add("§8" + I18n.get("tenseicraft.base_computer.prod.note"));
            }
            case 1 -> {
                if (data.workers().isEmpty()) {
                    lines.add("§8" + I18n.get("tenseicraft.base_computer.workers.none"));
                }
                for (OpenBaseComputerPayload.WorkerRow w : data.workers()) {
                    String rank = I18n.get("tenseicraft.worker.rank." + w.rank());
                    String oficio = I18n.get("tenseicraft.worker.oficio." + com.pablo.tenseicraft.worker.WorkerOficio.byOrdinal(w.oficio()).id());
                    lines.add("§e" + w.name() + " §8· §b" + I18n.get("tenseicraft.worker.header", rank, oficio, w.level()));
                }
            }
            default -> {
                boolean any = false;
                for (OpenBaseComputerPayload.WorkerRow w : data.workers()) {
                    if (w.lastReport() == null || w.lastReport().isEmpty()) continue;
                    lines.add("§e" + w.name() + "§7: §f" + w.lastReport());
                    any = true;
                }
                if (!any) lines.add("§8" + I18n.get("tenseicraft.base_computer.reports.none"));
                lines.add("§8" + I18n.get("tenseicraft.base_computer.reports.note"));
            }
        }
        List<net.minecraft.util.FormattedCharSequence> wrapped = new ArrayList<>();
        for (String raw : lines) wrapped.addAll(this.font.split(Component.literal(raw), rw - 12));
        int visible = Math.max(1, (box2Y + box2H - 4 - dy) / 10);
        listScroll = Math.max(0, Math.min(listScroll, Math.max(0, wrapped.size() - visible)));
        for (int i = listScroll; i < wrapped.size() && i < listScroll + visible; i++) {
            g.drawString(this.font, wrapped.get(i), rx + 6, dy, 0xFFE2E8F0, false);
            dy += 10;
        }
        if (wrapped.size() > visible) {
            g.drawString(this.font, "§8▲▼", rx + rw - 18, box2Y + box2H - 11, 0xFF64748B, false);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        listScroll = Math.max(0, listScroll - (int) Math.signum(scrollY));
        return true;
    }

    @Nullable
    private OpenBaseComputerPayload.WorkerRow rowFor(String name) {
        for (OpenBaseComputerPayload.WorkerRow w : data.workers()) {
            if (w.name().equals(name)) return w;
        }
        return null;
    }

    private List<String> buildNodeDetails(NodeInfo n) {
        List<String> out = new ArrayList<>();
        String coords = String.format("§8(%+d, %+d, %+d)", n.dx(), n.dy(), n.dz());
        switch (n.kind()) {
            case OpenBaseComputerPayload.KIND_COMPUTER -> {
                out.add(I18n.get("block.tenseicraft.base_computer"));
                out.add(coords);
                out.add(I18n.get("tenseicraft.base_computer.readonly_note"));
            }
            case OpenBaseComputerPayload.KIND_GENERATOR -> {
                out.add(I18n.get("block.tenseicraft.void_energy_generator"));
                out.add(coords);
                if (n.status() == OpenBaseComputerPayload.STATUS_ACTIVE) {
                    out.add("§d" + I18n.get("tenseicraft.base_computer.detail.output", String.format("%.1f", n.value())));
                    out.add("§b" + I18n.get("tenseicraft.base_computer.detail.fuel_time", formatTicks(n.auxInt())));
                } else {
                    out.add("§7" + I18n.get("tenseicraft.base_computer.detail.off"));
                }
            }
            case OpenBaseComputerPayload.KIND_STONE_GEN, OpenBaseComputerPayload.KIND_WOOD_GEN -> {
                boolean isWood = n.kind() == OpenBaseComputerPayload.KIND_WOOD_GEN;
                out.add(I18n.get(isWood ? "block.tenseicraft.basic_wood_generator" : "block.tenseicraft.basic_stone_generator"));
                out.add(coords);
                out.add("§d" + I18n.get("tenseicraft.base_computer.detail.input", String.format("%.1f", n.value())));
                String stKey = switch (n.status()) {
                    case OpenBaseComputerPayload.STATUS_WORKING -> "§a" + I18n.get("tenseicraft.base_computer.state.working");
                    case OpenBaseComputerPayload.STATUS_IDLE_POWERED -> "§e" + I18n.get("tenseicraft.base_computer.state.no_worker");
                    case OpenBaseComputerPayload.STATUS_OVERLOADED -> "§c" + I18n.get("tenseicraft.base_computer.state.overloaded");
                    default -> "§7" + I18n.get("tenseicraft.base_computer.state.unpowered");
                };
                out.add(stKey);
                if (n.value() >= 2.0f && n.value() <= 4.0f) {
                    double mult = 1.0 + (n.value() - 2.0) / 2.0;
                    out.add("§b" + I18n.get("tenseicraft.base_computer.detail.speed", String.format("%.1f", mult)));
                }
                if (isWood && n.extra() != null && !n.extra().isEmpty()) {
                    out.add("§e" + I18n.get("tenseicraft.base_computer.detail.sample", I18n.get(n.extra())));
                }
            }
            case OpenBaseComputerPayload.KIND_RESISTOR -> {
                out.add(I18n.get("block.tenseicraft.void_resistor"));
                out.add(coords);
                out.add("§6" + I18n.get("tenseicraft.base_computer.detail.reduction", String.format("%.0f", n.value())));
            }
            case OpenBaseComputerPayload.KIND_CONNECTOR -> {
                out.add(I18n.get("block.tenseicraft.void_connector"));
                out.add(coords);
                if (n.hasLink()) {
                    out.add("§a" + I18n.get("tenseicraft.base_computer.detail.linked"));
                } else {
                    out.add("§7" + I18n.get("tenseicraft.base_computer.detail.unlinked"));
                }
            }
            case OpenBaseComputerPayload.KIND_CABLE -> {
                out.add(I18n.get("block.tenseicraft.void_cable"));
                out.add(coords);
            }
            case OpenBaseComputerPayload.KIND_WORKER -> {
                String[] parts = (n.extra() != null ? n.extra() : "NPC|").split("\\|", -1);
                String name = parts.length > 0 && !parts[0].isEmpty() ? parts[0] : "Worker";
                String alertKey = parts.length > 1 ? parts[1] : "";
                out.add("§e" + name);
                out.add(coords);
                out.add(n.auxInt() == 1
                        ? "§a" + I18n.get("tenseicraft.base_computer.worker.station")
                        : "§b" + I18n.get("tenseicraft.base_computer.worker.homestead"));
                OpenBaseComputerPayload.WorkerRow row = rowFor(name);
                if (row != null) {
                    String oficio = I18n.get("tenseicraft.worker.oficio." + com.pablo.tenseicraft.worker.WorkerOficio.byOrdinal(row.oficio()).id());
                    String trait = I18n.get("tenseicraft.worker.trait." + com.pablo.tenseicraft.worker.WorkerTrait.byOrdinal(row.trait()).id());
                    out.add("§b" + I18n.get("tenseicraft.worker.header", I18n.get("tenseicraft.worker.rank." + row.rank()), oficio, row.level()));
                    out.add("§d" + I18n.get("tenseicraft.base_computer.worker.trait", trait));
                    out.add("§a" + I18n.get("tenseicraft.base_computer.worker.rate",
                            String.format(java.util.Locale.ROOT, "%.2f", row.efficiencyPct() / 100.0),
                            String.format(java.util.Locale.ROOT, "%.1f", row.perMin())));
                    if (row.lastReport() != null && !row.lastReport().isEmpty()) {
                        out.add("§7" + I18n.get("tenseicraft.base_computer.worker.report", row.lastReport()));
                    }
                }
                if (!alertKey.isEmpty()) {
                    out.add("§c!! " + I18n.get(alertKey, name));
                }
            }
        }
        return out;
    }

    private static int colorForNode(NodeInfo n, boolean blink) {
        return switch (n.kind()) {
            case OpenBaseComputerPayload.KIND_COMPUTER -> 0xFF38E8FF;
            case OpenBaseComputerPayload.KIND_GENERATOR ->
                    n.status() == OpenBaseComputerPayload.STATUS_ACTIVE ? 0xFFB05CFF : 0xFF475569;
            case OpenBaseComputerPayload.KIND_CABLE -> 0xFF6B3FA0;
            case OpenBaseComputerPayload.KIND_CONNECTOR ->
                    n.hasLink() ? 0xFF38BDF8 : 0xFF475569;
            case OpenBaseComputerPayload.KIND_RESISTOR -> switch (n.status()) {
                case 0 -> 0xFF35C45A;
                case 1 -> 0xFFE8BA2E;
                case 2 -> 0xFFF07022;
                default -> 0xFFE02854;
            };
            case OpenBaseComputerPayload.KIND_STONE_GEN, OpenBaseComputerPayload.KIND_WOOD_GEN -> switch (n.status()) {
                case OpenBaseComputerPayload.STATUS_WORKING -> 0xFF42E06E;
                case OpenBaseComputerPayload.STATUS_IDLE_POWERED -> 0xFFEAB308;
                case OpenBaseComputerPayload.STATUS_OVERLOADED -> blink ? 0xFFFF3333 : 0xFF991B1B;
                default -> 0xFF64748B;
            };
            case OpenBaseComputerPayload.KIND_WORKER ->
                    n.status() == OpenBaseComputerPayload.STATUS_OVERLOADED
                            ? (blink ? 0xFFFF4444 : 0xFFFFAA22)
                            : 0xFFFFD84D;
            default -> 0xFFFFFFFF;
        };
    }

    private static void drawDottedLine(GuiGraphics g, int x1, int y1, int x2, int y2, int color) {
        int steps = Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1));
        if (steps == 0) return;
        for (int i = 0; i <= steps; i += 3) {
            int px = x1 + (x2 - x1) * i / steps;
            int py = y1 + (y2 - y1) * i / steps;
            g.fill(px, py, px + 2, py + 2, color);
        }
    }

    private static String formatTicks(int ticks) {
        int totalSec = Math.max(0, ticks / 20);
        int min = totalSec / 60;
        int sec = totalSec % 60;
        return String.format("%d:%02d", min, sec);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int r = data.radius();
            if (mouseX >= mapX && mouseX < mapX + mapSize && mouseY >= mapY && mouseY < mapY + mapSize) {
                int clickDx = (int) ((mouseX - mapX) / CELL_SIZE) - r;
                int clickDz = (int) ((mouseY - mapY) / CELL_SIZE) - r;
                NodeInfo best = null;
                for (NodeInfo n : data.nodes()) {
                    if (n.dx() == clickDx && n.dz() == clickDz) {
                        best = n;
                    }
                }
                this.selectedNode = best;
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
