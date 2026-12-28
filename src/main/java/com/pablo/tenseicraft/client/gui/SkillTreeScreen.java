package com.pablo.tenseicraft.client.gui;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.MasteryPerk;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.network.SkillTreeActionPayload;
import com.pablo.tenseicraft.skills.SkillBranch;
import com.pablo.tenseicraft.skills.SkillNode;
import com.pablo.tenseicraft.skills.SkillTree;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Pantalla del árbol de habilidades (tecla H).
 * Rework simplificado en solo 3 apartados:
 *  1) Generales: lienzo gigante arrastrable con todas las ramificaciones (Movimiento, Combate, Percepción y Facción).
 *  2) Senda: elección y árbol de Senda (Sanador / Guerrero / Guardián).
 *  3) Habilidad Única: evolución, rama de rango C y Ofrenda.
 */
public class SkillTreeScreen extends Screen {

    private enum ViewTab {
        GENERAL,
        SENDA,
        UNIQUE
    }

    private static final int NODE = 26;
    private static final int COL_STEP = 56;
    private static final int ROW_STEP = 48;
    private static final int SENDA_COL_STEP = 72;
    private static final int SENDA_ROW_STEP = 54;

    private static final int MAX_PAN_X = 210;
    private static final int MAX_PAN_Y = 175;

    private static final Map<SkillNode, Boolean> TEXTURE_PRESENT = new HashMap<>();
    private static final Map<String, Boolean> ICON_PRESENT = new HashMap<>();
    private static ViewTab lastTab = ViewTab.GENERAL;

    private int guiWidth = 412;
    private int guiHeight = 284;
    private int gridW = 244;
    private int leftPos;
    private int topPos;

    private ViewTab currentTab = lastTab;
    @Nullable private SkillNode selected;

    // Panning del árbol gigante (pestaña Generales)
    private float panX = 0f;
    private float panY = 0f;
    private boolean draggingCanvas = false;
    private boolean draggedMoved = false;
    private double dragStartX;
    private double dragStartY;
    private float panStartX;
    private float panStartY;

    private Button upgradeButton;
    private Button togglePassiveButton;
    private Button centerTreeButton;
    private final Map<ViewTab, Button> tabButtons = new EnumMap<>(ViewTab.class);
    private final Map<com.pablo.tenseicraft.skills.Senda, Button> sendaButtons =
            new EnumMap<>(com.pablo.tenseicraft.skills.Senda.class);
    @Nullable private com.pablo.tenseicraft.skills.Senda pendingSenda;

    // Pestaña Única: rama de rango C y Ofrenda (doble clic para confirmar)
    private final Map<String, Button> uniqueBranchButtons = new HashMap<>();
    private Button offeringButton;
    @Nullable private String pendingBranch;
    private boolean pendingOffering;

    // Scroll del panel derecho
    private int panelScroll;
    private int panelMaxScroll;
    private int panelTop;
    private int panelBottom = -1;
    @Nullable private String panelScrollKey;

    public SkillTreeScreen() {
        super(Component.translatable("tenseicraft.skilltree.title"));
    }

    @Nullable
    private static PlayerRpgData data() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? null : mc.player.getData(ModAttachments.PLAYER_RPG_DATA);
    }

    @Override
    protected void init() {
        super.init();
        guiWidth = Math.min(416, Math.max(360, this.width - 16));
        guiHeight = Math.min(304, Math.max(244, this.height - 20));
        gridW = Math.round(guiWidth * 0.59f);
        leftPos = (this.width - guiWidth) / 2;
        topPos = (this.height - guiHeight) / 2;

        RpgUiHelper.addNavigationBar(this, this::addRenderableWidget, leftPos, topPos, guiWidth, RpgUiHelper.NavTab.SKILLS);

        // Solo 3 pestañas limpias: Generales | Senda | Habilidad Única
        ViewTab[] tabs = ViewTab.values();
        int gap = 4;
        int bw = (guiWidth - 16 - gap * (tabs.length - 1)) / tabs.length;
        tabButtons.clear();
        for (int i = 0; i < tabs.length; i++) {
            ViewTab t = tabs[i];
            Component label = switch (t) {
                case GENERAL -> Component.translatable("tenseicraft.skilltree.tab.general");
                case SENDA   -> SkillBranch.SENDA.getName();
                case UNIQUE  -> SkillBranch.UNIQUE.getName();
            };
            Button btn = Button.builder(Component.literal(RpgUiHelper.clip(font, label.getString(), bw - 6)), x -> {
                currentTab = t;
                lastTab = t;
                selected = null;
                refreshButtons();
            }).bounds(leftPos + 8 + i * (bw + gap), topPos + 31, bw, 17).build();
            tabButtons.put(t, btn);
            addRenderableWidget(btn);
        }

        // Botón rápido para centrar el árbol gigante en la pestaña Generales
        centerTreeButton = Button.builder(Component.translatable("tenseicraft.skilltree.btn.center"), b -> {
            panX = 0f;
            panY = 0f;
        }).bounds(gridLeft() + gridW - 50, gridTop() + 4, 46, 14).build();
        addRenderableWidget(centerTreeButton);

        int pX = panelX();
        int pW = panelW();
        togglePassiveButton = Button.builder(Component.empty(), b -> {
            if (selected != null) {
                PacketDistributor.sendToServer(new SkillTreeActionPayload("toggle_node:" + selected.getId()));
            }
        }).bounds(pX + 6, topPos + guiHeight - 66, pW - 12, 17).build();
        addRenderableWidget(togglePassiveButton);

        upgradeButton = Button.builder(Component.translatable("tenseicraft.skilltree.upgrade"), b -> {
            if (selected != null) PacketDistributor.sendToServer(new SkillTreeActionPayload(selected.getId()));
        }).bounds(pX + 6, topPos + guiHeight - 46, pW - 12, 18).build();
        addRenderableWidget(upgradeButton);

        // Elección de Senda
        sendaButtons.clear();
        int cardTop = gridTop() + 22;
        for (com.pablo.tenseicraft.skills.Senda s : com.pablo.tenseicraft.skills.Senda.values()) {
            Button btn = Button.builder(Component.translatable("tenseicraft.senda.choose"), b -> {
                if (pendingSenda == s) {
                    PacketDistributor.sendToServer(new SkillTreeActionPayload("senda:" + s.getId()));
                    pendingSenda = null;
                } else {
                    pendingSenda = s;
                }
            }).bounds(gridLeft() + gridW - 70, cardTop + s.ordinal() * 52 + 14, 62, 16).build();
            sendaButtons.put(s, btn);
            addRenderableWidget(btn);
        }

        // Habilidad Única: rama de rango C y Ofrenda
        uniqueBranchButtons.clear();
        int ugx = gridLeft(), ugBottom = topPos + guiHeight - 28;
        int half = (gridW - 16) / 2;
        for (String ab : new String[]{"a", "b"}) {
            Button btn = Button.builder(Component.empty(), b -> {
                if (ab.equals(pendingBranch)) {
                    PacketDistributor.sendToServer(new SkillTreeActionPayload("unique_branch:" + ab));
                    pendingBranch = null;
                } else {
                    pendingBranch = ab;
                    pendingOffering = false;
                }
            }).bounds(ugx + 6 + ("a".equals(ab) ? 0 : half + 4), ugBottom - 44, half, 18).build();
            uniqueBranchButtons.put(ab, btn);
            addRenderableWidget(btn);
        }
        offeringButton = Button.builder(Component.empty(), b -> {
            if (pendingOffering) {
                PacketDistributor.sendToServer(new SkillTreeActionPayload("offering"));
                pendingOffering = false;
            } else {
                pendingOffering = true;
                pendingBranch = null;
            }
        }).bounds(ugx + 6, ugBottom - 22, gridW - 12, 18).build();
        addRenderableWidget(offeringButton);

        // Barra inferior de accesos rápidos
        addRenderableWidget(Button.builder(Component.translatable("tenseicraft.skilltree.techniques_btn"),
                b -> Minecraft.getInstance().setScreen(new RpgPhysicalSkillsScreen(this)))
                .bounds(leftPos + 8, topPos + guiHeight - 22, 126, 16).build());

        addRenderableWidget(Button.builder(Component.translatable("tenseicraft.skilltree.active_powers_btn"),
                b -> Minecraft.getInstance().setScreen(new ActivePowersScreen(this)))
                .bounds(leftPos + 138, topPos + guiHeight - 22, 118, 16).build());

        PlayerRpgData grimoireData = data();
        if (grimoireData != null && grimoireData.hasCourtGrimoire() && !grimoireData.isAntiMagicMage()) {
            addRenderableWidget(Button.builder(Component.translatable("tenseicraft.gui.spell_upgrade.open_btn"),
                    b -> Minecraft.getInstance().setScreen(new SpellUpgradeScreen(this)))
                    .bounds(leftPos + 260, topPos + guiHeight - 22, guiWidth - 268, 16).build());
        }

        refreshButtons();
    }

    private void refreshButtons() {
        for (Map.Entry<ViewTab, Button> e : tabButtons.entrySet()) {
            e.getValue().active = e.getKey() != currentTab;
        }
        PlayerRpgData data = data();
        boolean awakened = data != null && data.getSkillTree().isAwakened();
        centerTreeButton.visible = currentTab == ViewTab.GENERAL && awakened;

        boolean choosing = currentTab == ViewTab.SENDA && awakened
                && SkillTree.senda(data) == null && data.hasMetWorldTraveler();
        for (Map.Entry<com.pablo.tenseicraft.skills.Senda, Button> e : sendaButtons.entrySet()) {
            e.getValue().visible = choosing;
            e.getValue().setMessage(Component.translatable(pendingSenda == e.getKey()
                    ? "tenseicraft.senda.confirm" : "tenseicraft.senda.choose"));
        }
        if (!choosing) pendingSenda = null;

        com.pablo.tenseicraft.skills.UniqueSkill u = SkillTree.unique(data);
        boolean uniqueTab = currentTab == ViewTab.UNIQUE && u != null && awakened;
        boolean needBranch = uniqueTab && data.getRank().getIndex() >= com.pablo.tenseicraft.skills.UniqueSkill.TIER_BRANCH
                && data.getSkillTree().getUniqueBranch().isEmpty();
        for (Map.Entry<String, Button> e : uniqueBranchButtons.entrySet()) {
            e.getValue().visible = needBranch;
            if (needBranch) {
                Component name = u.branchName(e.getKey());
                e.getValue().setMessage(e.getKey().equals(pendingBranch)
                        ? Component.translatable("tenseicraft.senda.confirm") : name);
            }
        }
        if (!needBranch) pendingBranch = null;
        offeringButton.visible = uniqueTab;
        if (uniqueTab) {
            int cost = SkillTree.offeringCost(data);
            offeringButton.setMessage(Component.translatable(pendingOffering
                    ? "tenseicraft.unique.offering.confirm_btn" : "tenseicraft.unique.offering.btn", cost));
        } else {
            pendingOffering = false;
        }

        upgradeButton.visible = selected != null && currentTab != ViewTab.UNIQUE;
        upgradeButton.active = selected != null && data != null && SkillTree.blockReason(data, selected) == null;

        boolean canToggle = selected != null && currentTab != ViewTab.UNIQUE && data != null
                && SkillTree.isToggleablePassive(selected)
                && SkillTree.rawLevel(data, selected) > 0;
        togglePassiveButton.visible = canToggle;
        if (canToggle) {
            boolean off = SkillTree.isDisabled(data, selected);
            togglePassiveButton.setMessage(Component.translatable(
                    off ? "tenseicraft.skilltree.toggle.off" : "tenseicraft.skilltree.toggle.on"));
        }
    }

    @Override
    public void tick() {
        super.tick();
        refreshButtons();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
    }

    // ------------------------------------------------------------------ geometría

    private int gridLeft() { return leftPos + 8; }
    private int gridTop() { return topPos + 68; }
    private int gridHeight() { return topPos + guiHeight - 28 - gridTop(); }
    private int panelX() { return gridLeft() + gridW + 8; }
    private int panelW() { return leftPos + guiWidth - 8 - panelX(); }

    /** Centro del lienzo gigante en coordenadas de pantalla (aplicando panX/panY). */
    private int canvasCenterX() { return gridLeft() + gridW / 2 + Math.round(panX); }
    private int canvasCenterY() { return gridTop() + gridHeight() / 2 + Math.round(panY); }

    /** Posición X en pantalla de un nodo según la pestaña activa. */
    private int nodeX(SkillNode n) {
        if (currentTab == ViewTab.SENDA) {
            int used = SENDA_COL_STEP * 2 + NODE;
            return gridLeft() + (gridW - used) / 2 + n.getColumn() * SENDA_COL_STEP;
        }
        int cx = canvasCenterX();
        return switch (n.getBranch()) {
            // Arriba-Izquierda: Movimiento
            case MOVEMENT   -> cx - 178 + n.getColumn() * COL_STEP;
            // Arriba-Derecha: Combate
            case COMBAT     -> cx + 40 + n.getColumn() * COL_STEP;
            // Abajo-Izquierda: Percepción
            case PERCEPTION -> cx - 178 + n.getColumn() * COL_STEP;
            // Abajo-Derecha: Facción (solo si tiene técnicas desbloqueadas)
            case FACTION    -> cx + 40 + n.getColumn() * COL_STEP;
            default         -> cx;
        };
    }

    /** Posición Y en pantalla de un nodo según la pestaña activa. */
    private int nodeY(SkillNode n) {
        if (currentTab == ViewTab.SENDA) {
            return gridTop() + 18 + n.getRow() * SENDA_ROW_STEP;
        }
        int cy = canvasCenterY();
        return switch (n.getBranch()) {
            case MOVEMENT   -> cy - 138 + n.getRow() * ROW_STEP;
            case COMBAT     -> cy - 138 + n.getRow() * ROW_STEP;
            case PERCEPTION -> cy + 36 + n.getRow() * ROW_STEP;
            case FACTION    -> cy + 36 + factionRowOf(n) * ROW_STEP;
            default         -> cy;
        };
    }

    private int factionRowOf(SkillNode n) {
        if (n.getFactionTech() == null) return n.getRow();
        PlayerRpgData d = data();
        int row = 0;
        for (com.pablo.tenseicraft.skills.FactionTech t : com.pablo.tenseicraft.skills.FactionTech.values()) {
            if (t == n.getFactionTech()) return row;
            if (d != null && t.has(d)) row++;
        }
        return row;
    }

    private List<SkillNode> visibleNodes() {
        List<SkillNode> list = new ArrayList<>();
        PlayerRpgData d = data();
        if (currentTab == ViewTab.SENDA) {
            com.pablo.tenseicraft.skills.Senda senda = SkillTree.senda(d);
            if (senda == null) return list;
            for (SkillNode n : SkillNode.values()) {
                if (n.getBranch() == SkillBranch.SENDA && n.getSenda() == senda) list.add(n);
            }
            return list;
        }
        if (currentTab == ViewTab.GENERAL) {
            for (SkillNode n : SkillNode.values()) {
                SkillBranch b = n.getBranch();
                if (b == SkillBranch.MOVEMENT || b == SkillBranch.COMBAT || b == SkillBranch.PERCEPTION) {
                    list.add(n);
                } else if (b == SkillBranch.FACTION && d != null && n.getFactionTech() != null && n.getFactionTech().has(d)) {
                    list.add(n);
                }
            }
        }
        return list;
    }

    private boolean hasAnyFactionNode(List<SkillNode> nodes) {
        for (SkillNode n : nodes) {
            if (n.getBranch() == SkillBranch.FACTION) return true;
        }
        return false;
    }

    private boolean isInsideGrid(double mx, double my) {
        return mx >= gridLeft() && mx < gridLeft() + gridW && my >= gridTop() && my < gridTop() + gridHeight();
    }

    // ------------------------------------------------------------------ scroll & drag

    private void beginPanel(GuiGraphics g, int top, int bottom) {
        panelTop = top;
        panelBottom = bottom;
        panelScroll = Mth.clamp(panelScroll, 0, panelMaxScroll);
        g.enableScissor(panelX() + 1, top, panelX() + panelW() - 1, bottom);
        g.pose().pushPose();
        g.pose().translate(0, -panelScroll, 0);
    }

    private void endPanel(GuiGraphics g, int contentEnd) {
        g.pose().popPose();
        g.disableScissor();
        panelMaxScroll = Math.max(0, contentEnd + 4 - panelBottom);
        panelScroll = Mth.clamp(panelScroll, 0, panelMaxScroll);
        if (panelMaxScroll > 0) {
            int trackX = panelX() + panelW() - 4;
            int trackH = panelBottom - panelTop;
            int visible = trackH;
            int total = visible + panelMaxScroll;
            int thumbH = Math.max(12, trackH * visible / total);
            int thumbY = panelTop + (trackH - thumbH) * panelScroll / panelMaxScroll;
            g.fill(trackX, panelTop, trackX + 2, panelBottom, 0x40FFFFFF);
            g.fill(trackX, thumbY, trackX + 2, thumbY + thumbH, 0xFFD4AF37);
        }
    }

    private void resetPanelScrollIfChanged() {
        String key = currentTab + "|" + (selected == null ? "" : selected.getId()) + "|" + pendingSenda + "|" + pendingBranch + "|" + pendingOffering;
        if (!key.equals(panelScrollKey)) {
            panelScrollKey = key;
            panelScroll = 0;
            panelMaxScroll = 0;
        }
        panelBottom = -1;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (panelBottom > 0 && panelMaxScroll > 0 && mouseX >= panelX() && mouseX < panelX() + panelW()
                && mouseY >= panelTop && mouseY < panelBottom) {
            panelScroll = Mth.clamp(panelScroll - (int) Math.round(scrollY * 12), 0, panelMaxScroll);
            return true;
        }
        if (currentTab == ViewTab.GENERAL && isInsideGrid(mouseX, mouseY)) {
            panY = Mth.clamp(panY + (float) (scrollY * 18.0), -MAX_PAN_Y, MAX_PAN_Y);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        PlayerRpgData data = data();
        if (button == 0 && data != null && data.getSkillTree().isAwakened() && isInsideGrid(mouseX, mouseY)) {
            if (currentTab == ViewTab.GENERAL) {
                draggingCanvas = true;
                draggedMoved = false;
                dragStartX = mouseX;
                dragStartY = mouseY;
                panStartX = panX;
                panStartY = panY;
                return true;
            } else if (currentTab == ViewTab.SENDA && SkillTree.senda(data) != null) {
                return trySelectNodeAt(mouseX, mouseY);
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingCanvas && button == 0 && currentTab == ViewTab.GENERAL) {
            double dx = mouseX - dragStartX;
            double dy = mouseY - dragStartY;
            if (Math.abs(dx) > 3.0 || Math.abs(dy) > 3.0) {
                draggedMoved = true;
            }
            panX = Mth.clamp(panStartX + (float) dx, -MAX_PAN_X, MAX_PAN_X);
            panY = Mth.clamp(panStartY + (float) dy, -MAX_PAN_Y, MAX_PAN_Y);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (draggingCanvas && button == 0) {
            draggingCanvas = false;
            if (!draggedMoved && isInsideGrid(mouseX, mouseY)) {
                trySelectNodeAt(mouseX, mouseY);
            }
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private boolean trySelectNodeAt(double mouseX, double mouseY) {
        for (SkillNode n : visibleNodes()) {
            int x = nodeX(n), y = nodeY(n);
            if (mouseX >= x && mouseX < x + NODE && mouseY >= y && mouseY < y + NODE) {
                selected = n;
                refreshButtons();
                Minecraft.getInstance().getSoundManager().play(
                        net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                                net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 1.2F, 0.4F));
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ dibujo

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, 0xB8080A12);
        resetPanelScrollIfChanged();
        RpgUiHelper.drawPanelFrame(g, leftPos, topPos, guiWidth, guiHeight);
        PlayerRpgData data = data();

        // Cabecera: puntos
        if (data != null) {
            int avail = SkillTree.availablePoints(data);
            int earned = SkillTree.earnedPoints(data);
            Component pts = Component.translatable("tenseicraft.skilltree.points", avail, earned);
            g.drawString(font, pts, leftPos + 10, topPos + 54, avail > 0 ? 0xFFFFD866 : 0xFFB0B4C8, false);
            Component mp = Component.translatable("tenseicraft.skilltree.mastery_points", data.getMasteryPoints());
            g.drawString(font, mp, leftPos + guiWidth - 10 - font.width(mp), topPos + 54, 0xFF9AD0FF, false);
        }

        int gx = gridLeft(), gy = gridTop(), gh = gridHeight();
        g.fill(gx, gy, gx + gridW, gy + gh, 0x6606080F);
        g.renderOutline(gx, gy, gridW, gh, 0xFF393F56);

        int pX = panelX(), pW = panelW();
        g.fill(pX, gy, pX + pW, gy + gh, 0x55000000);
        g.renderOutline(pX, gy, pW, gh, 0xFF393F56);

        if (data == null) {
            super.render(g, mouseX, mouseY, partialTick);
            return;
        }

        if (!data.getSkillTree().isAwakened()) {
            drawWrapped(g, Component.translatable("tenseicraft.skilltree.not_awakened_hint"), gx + 12, gy + gh / 2 - 20,
                    gridW - 24, 0xFFB0B4C8, true);
        } else if (currentTab == ViewTab.UNIQUE) {
            renderUnique(g, data, gx, gy, gh, pX, pW);
        } else if (currentTab == ViewTab.SENDA && SkillTree.senda(data) == null) {
            renderSendaChoice(g, data, gx, gy, gh, pX, pW);
        } else {
            if (currentTab == ViewTab.SENDA) {
                com.pablo.tenseicraft.skills.Senda s = SkillTree.senda(data);
                int pct = (int) Math.round(SkillTree.drawback(data) * 100);
                drawWrapped(g, Component.translatable("tenseicraft.senda.drawback_line", s.getName(), pct,
                        Component.translatable(s.key("drawback_short"))), gx + 6, gy + 4, gridW - 12, 0xFFE08080, false);
                renderTreeNodes(g, data, visibleNodes(), mouseX, mouseY, false);
            } else {
                renderGiantGeneralTree(g, data, gx, gy, gh, mouseX, mouseY);
            }
        }

        if (currentTab != ViewTab.UNIQUE && !(currentTab == ViewTab.SENDA && SkillTree.senda(data) == null)) {
            renderDetails(g, data, pX, gy, pW, gh);
        }
        super.render(g, mouseX, mouseY, partialTick);

        // Tooltip con el nombre del nodo al pasar el ratón (recortado al área del lienzo)
        if (data.getSkillTree().isAwakened() && currentTab != ViewTab.UNIQUE && isInsideGrid(mouseX, mouseY)) {
            for (SkillNode n : visibleNodes()) {
                int x = nodeX(n), y = nodeY(n);
                if (mouseX >= x && mouseX < x + NODE && mouseY >= y && mouseY < y + NODE) {
                    g.renderTooltip(font, n.getName(), mouseX, mouseY);
                }
            }
        }
    }

    /** Lienzo gigante arrastrable con núcleo central y ramificaciones por tipo de habilidad. */
    private void renderGiantGeneralTree(GuiGraphics g, PlayerRpgData data, int gx, int gy, int gh, int mouseX, int mouseY) {
        List<SkillNode> nodes = visibleNodes();
        boolean showFaction = hasAnyFactionNode(nodes);
        int cx = canvasCenterX();
        int cy = canvasCenterY();

        g.enableScissor(gx + 1, gy + 1, gx + gridW - 1, gy + gh - 1);

        // Grilla tenue de fondo que se desplaza con el pan
        int step = 24;
        int offX = Math.floorMod(Math.round(panX), step);
        int offY = Math.floorMod(Math.round(panY), step);
        for (int x = gx + offX; x < gx + gridW; x += step) {
            g.vLine(x, gy, gy + gh, 0x12FFFFFF);
        }
        for (int y = gy + offY; y < gy + gh; y += step) {
            g.hLine(gx, gx + gridW, y, 0x12FFFFFF);
        }

        // Líneas troncales desde el núcleo central hacia cada rama
        drawBranchTrunk(g, cx, cy, cx - 108, cy - 90, 0x8838E8FF);  // Movimiento (cian)
        drawBranchTrunk(g, cx, cy, cx + 108, cy - 90, 0x88FF6B52);  // Combate (rojo/dorado)
        drawBranchTrunk(g, cx, cy, cx - 108, cy + 54, 0x88C084FC);  // Percepción (violeta/ámbar)
        if (showFaction) {
            drawBranchTrunk(g, cx, cy, cx + 108, cy + 54, 0x88B86BFF); // Facción (morado)
        }

        // Etiquetas de cada rama
        g.drawString(font, SkillBranch.MOVEMENT.getName(), cx - 178, cy - 152, 0xFF5CE1FF, true);
        g.drawString(font, SkillBranch.COMBAT.getName(), cx + 40, cy - 152, 0xFFFF8866, true);
        g.drawString(font, SkillBranch.PERCEPTION.getName(), cx - 178, cy + 22, 0xFFE2B8FF, true);
        if (showFaction) {
            g.drawString(font, Component.translatable("tenseicraft.skilltree.branch.faction"), cx + 40, cy + 22, 0xFFD08CFF, true);
        }

        // Núcleo central del Alma
        g.fill(cx - 11, cy - 11, cx + 11, cy + 11, 0xFF1A142E);
        g.renderOutline(cx - 11, cy - 11, 22, 22, 0xFFD4AF37);
        g.drawCenteredString(font, "✦", cx, cy - 4, 0xFFFFE57F);

        renderTreeNodes(g, data, nodes, mouseX, mouseY, true);

        g.disableScissor();

        // Hint discreto abajo del lienzo
        Component hint = Component.translatable("tenseicraft.skilltree.pan_hint");
        g.drawCenteredString(font, Component.literal(RpgUiHelper.clip(font, hint.getString(), gridW - 12)),
                gx + gridW / 2, gy + gh - 11, 0x99A0A8C0);
    }

    private void drawBranchTrunk(GuiGraphics g, int x1, int y1, int x2, int y2, int color) {
        int midY = (y1 + y2) / 2;
        g.vLine(x1, Math.min(y1, midY), Math.max(y1, midY), color);
        g.hLine(Math.min(x1, x2), Math.max(x1, x2), midY, color);
        g.vLine(x2, Math.min(midY, y2), Math.max(midY, y2), color);
    }

    private void renderTreeNodes(GuiGraphics g, PlayerRpgData data, List<SkillNode> nodes, int mouseX, int mouseY, boolean checkBounds) {
        // Conectores entre nodos
        for (SkillNode n : nodes) {
            SkillNode req = n.getRequiredNode();
            if (req != null && nodes.contains(req)) {
                boolean met = SkillTree.rawLevel(data, req) >= n.getRequiredLevel();
                connect(g, req, n, met ? 0xFFD4AF37 : 0xFF5A5E72);
            }
            if (n.isCapstone()) {
                for (SkillNode o : nodes) {
                    if (o.getBranch() == n.getBranch() && o.getRow() == n.getRow() - 1) {
                        connect(g, o, n, 0xFF3A6E8C);
                    }
                }
            }
        }

        for (SkillNode n : nodes) {
            int x = nodeX(n), y = nodeY(n);
            int lv = SkillTree.rawLevel(data, n);
            boolean unlocked = SkillTree.isUnlocked(data, n);
            boolean disabled = SkillTree.isDisabled(data, n);
            boolean canUp = SkillTree.blockReason(data, n) == null;
            boolean maxed = lv >= n.getMaxLevel();
            boolean hover = (!checkBounds || isInsideGrid(mouseX, mouseY))
                    && mouseX >= x && mouseX < x + NODE && mouseY >= y && mouseY < y + NODE;

            int bg = !unlocked ? 0xFF1A1C26 : disabled ? 0xFF1F1720 : n.isMastery() ? 0xFF14304A
                    : n.getKind() == SkillNode.Kind.FINAL ? 0xFF3A1430 : 0xFF2A2516;
            int border = n == selected ? 0xFFFFFFFF : disabled ? 0xFF884444 : maxed ? 0xFFFFD866 : canUp ? 0xFF6CE07A
                    : unlocked ? branchAccent(n.getBranch()) : 0xFF4A4D60;
            g.fill(x, y, x + NODE, y + NODE, bg);
            g.renderOutline(x, y, NODE, NODE, border);
            if (hover) g.fill(x + 1, y + 1, x + NODE - 1, y + NODE - 1, 0x30FFFFFF);

            drawIcon(g, n, x + 5, y + 5);
            if (!unlocked) g.fill(x + 1, y + 1, x + NODE - 1, y + NODE - 1, 0xA0101018);

            String lvText = n.isMastery() ? String.valueOf(lv) : toRoman(lv) + "/" + toRoman(n.getMaxLevel());
            if (!unlocked) lvText = "—";
            g.drawCenteredString(font, lvText, x + NODE / 2, y + NODE + 2, unlocked ? 0xFFE0E0E0 : 0xFF70748A);
            if (canUp) g.drawString(font, "+", x + NODE - 6, y + 1, 0xFF6CE07A, true);
        }
    }

    private static int branchAccent(SkillBranch b) {
        return switch (b) {
            case MOVEMENT   -> 0xFF4DE8FF;
            case COMBAT     -> 0xFFFF7B54;
            case PERCEPTION -> 0xFFD49EFF;
            case FACTION    -> 0xFFB86BFF;
            default         -> 0xFFD4AF37;
        };
    }

    private void drawIconId(GuiGraphics g, String id, net.minecraft.world.item.Item fallback, int x, int y, int size) {
        ResourceLocation tex = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/gui/skills/" + id + ".png");
        boolean present = ICON_PRESENT.computeIfAbsent(id,
                k -> Minecraft.getInstance().getResourceManager().getResource(tex).isPresent());
        if (present) {
            g.blit(tex, x, y, size, size, 0, 0, 32, 32, 32, 32);
        } else {
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().scale(size / 16F, size / 16F, 1F);
            g.renderItem(new ItemStack(fallback), 0, 0);
            g.pose().popPose();
        }
    }

    private void renderSendaChoice(GuiGraphics g, PlayerRpgData data, int gx, int gy, int gh, int pX, int pW) {
        if (!data.hasMetWorldTraveler()) {
            drawWrapped(g, Component.translatable("tenseicraft.senda.need_jake"), gx + 12, gy + gh / 2 - 20,
                    gridW - 24, 0xFFB0B4C8, true);
            drawWrapped(g, Component.translatable("tenseicraft.senda.intro"), pX + 6, gy + 8, pW - 12, 0xFFB0B4C8, false);
            return;
        }
        g.drawString(font, Component.translatable("tenseicraft.senda.choose_header"), gx + 6, gy + 6, 0xFFFFD866, false);
        net.minecraft.world.item.Item[] fallback = {net.minecraft.world.item.Items.GOLDEN_APPLE,
                net.minecraft.world.item.Items.IRON_SWORD, net.minecraft.world.item.Items.SHIELD};
        for (com.pablo.tenseicraft.skills.Senda s : com.pablo.tenseicraft.skills.Senda.values()) {
            int cy = gy + 22 + s.ordinal() * 52;
            boolean pending = pendingSenda == s;
            g.fill(gx + 4, cy, gx + gridW - 4, cy + 46, pending ? 0x60403010 : 0x40000000);
            g.renderOutline(gx + 4, cy, gridW - 8, 46, pending ? 0xFFFFD866 : 0xFF4A4D60);
            drawIconId(g, "senda_" + s.getId(), fallback[s.ordinal()], gx + 9, cy + 7, 32);
            g.drawString(font, s.getName(), gx + 46, cy + 6, 0xFFFFE0A0, false);
            drawWrapped(g, Component.translatable(s.key("tagline")), gx + 46, cy + 18, gridW - 124, 0xFFB0B4C8, false);
        }
        com.pablo.tenseicraft.skills.Senda show = pendingSenda;
        if (show == null) {
            drawWrapped(g, Component.translatable("tenseicraft.senda.intro"), pX + 6, gy + 8, pW - 12, 0xFFB0B4C8, false);
            return;
        }
        beginPanel(g, gy + 2, gy + gh - 2);
        int y = gy + 6;
        g.drawString(font, show.getName().copy().withStyle(st -> st.withBold(true)), pX + 6, y, 0xFFFFD866, false);
        y += 13;
        y = drawWrapped(g, Component.translatable(show.key("desc")), pX + 6, y, pW - 12, 0xFFD8D8E0, false) + 4;
        y = drawWrapped(g, Component.translatable(show.key("drawback")), pX + 6, y, pW - 12, 0xFFE08080, false) + 4;
        y = drawWrapped(g, Component.translatable("tenseicraft.senda.confirm_hint"), pX + 6, y, pW - 12, 0xFFE0A050, false);
        endPanel(g, y);
    }

    private void renderUnique(GuiGraphics g, PlayerRpgData data, int gx, int gy, int gh, int pX, int pW) {
        com.pablo.tenseicraft.skills.UniqueSkill u = SkillTree.unique(data);
        if (u == null) {
            drawWrapped(g, Component.translatable("tenseicraft.unique.none"), gx + 12, gy + gh / 2 - 10,
                    gridW - 24, 0xFFB0B4C8, true);
            return;
        }
        int rank = data.getRank().getIndex();
        int tier = Math.min(rank, 5);
        String chosen = data.getSkillTree().getUniqueBranch();

        drawIconId(g, u.getId(), net.minecraft.world.item.Items.NETHER_STAR, gx + 6, gy + 6, 32);
        g.drawString(font, u.getDisplayName(rank).copy().withStyle(st -> st.withBold(true)), gx + 44, gy + 9, 0xFFFFD866, false);
        if (rank >= com.pablo.tenseicraft.skills.UniqueSkill.TIER_AWAKENED) {
            g.drawString(font, Component.translatable("tenseicraft.unique.awakened_from", u.getName()), gx + 44, gy + 21, 0xFF9AD0FF, false);
        } else {
            g.drawString(font, Component.translatable("tenseicraft.unique.current", AdventurerRank.fromIndex(rank).getName()),
                    gx + 44, gy + 21, 0xFF9AD0FF, false);
        }
        int y = gy + 44;
        int limit = gy + gh - (offeringButton.visible ? 24 : 4) - (uniqueBranchButtons.get("a").visible ? 22 : 0);
        g.enableScissor(gx + 1, gy + 40, gx + gridW - 1, limit);
        y = drawWrapped(g, Component.translatable(u.key("tier" + tier)), gx + 8, y, gridW - 16, 0xFF6CE07A, false) + 3;
        if (!chosen.isEmpty() && rank >= com.pablo.tenseicraft.skills.UniqueSkill.TIER_BRANCH) {
            y = drawWrapped(g, Component.translatable("tenseicraft.unique.branch.current", u.branchName(chosen)),
                    gx + 8, y, gridW - 16, 0xFFFFD866, false) + 1;
            drawWrapped(g, u.branchDesc(chosen), gx + 8, y, gridW - 16, 0xFFD8D8E0, false);
        } else if (uniqueBranchButtons.get("a").visible) {
            drawWrapped(g, Component.translatable("tenseicraft.unique.branch.choose_hint"), gx + 8, y, gridW - 16, 0xFFE0A050, false);
        }
        g.disableScissor();

        beginPanel(g, gy + 2, gy + gh - 2);
        int py = gy + 6;
        if (pendingBranch != null) {
            g.drawString(font, u.branchName(pendingBranch).copy().withStyle(st -> st.withBold(true)), pX + 6, py, 0xFFFFD866, false);
            py += 13;
            py = drawWrapped(g, u.branchDesc(pendingBranch), pX + 6, py, pW - 12, 0xFFD8D8E0, false) + 4;
            py = drawWrapped(g, Component.translatable("tenseicraft.unique.branch.confirm_hint"), pX + 6, py, pW - 12, 0xFFE0A050, false);
        } else if (pendingOffering) {
            g.drawString(font, Component.translatable("tenseicraft.unique.offering.title").copy().withStyle(st -> st.withBold(true)),
                    pX + 6, py, 0xFFFFD866, false);
            py += 13;
            py = drawWrapped(g, Component.translatable("tenseicraft.unique.offering.desc"), pX + 6, py, pW - 12, 0xFFD8D8E0, false) + 4;
            py = drawWrapped(g, Component.translatable("tenseicraft.unique.offering.balance", SkillTree.offeringCost(data),
                    data.getTencsBalance()), pX + 6, py, pW - 12,
                    data.getTencsBalance() >= SkillTree.offeringCost(data) ? 0xFF6CE07A : 0xFFE06060, false) + 4;
            py = drawWrapped(g, Component.translatable("tenseicraft.unique.offering.confirm_hint"), pX + 6, py, pW - 12, 0xFFE0A050, false);
        } else {
            py = drawWrapped(g, Component.translatable(u.key("desc")), pX + 6, py, pW - 12, 0xFFD8D8E0, false) + 6;
            g.drawString(font, Component.translatable("tenseicraft.unique.evolution"), pX + 6, py, 0xFFFFD866, false);
            py += 13;
            String[] ranks = {"F", "E", "D", "C", "B", "A"};
            for (int i = 0; i < 6; i++) {
                int color = i < tier ? 0xFF6CE07A : i == tier ? 0xFFFFFFFF : 0xFF7C8098;
                Component line = Component.literal(ranks[i] + " · ").append(Component.translatable(u.key("tier" + i)));
                py = drawWrapped(g, line, pX + 6, py, pW - 12, color, false) + 3;
            }
        }
        endPanel(g, py);
    }

    private void connect(GuiGraphics g, SkillNode a, SkillNode b, int color) {
        int ax = nodeX(a) + NODE / 2, ay = nodeY(a) + NODE / 2;
        int bx = nodeX(b) + NODE / 2, by = nodeY(b) + NODE / 2;
        int midY = (ay + by) / 2;
        g.vLine(ax, Math.min(ay, midY), Math.max(ay, midY), color);
        g.hLine(Math.min(ax, bx), Math.max(ax, bx), midY, color);
        g.vLine(bx, Math.min(midY, by), Math.max(midY, by), color);
    }

    private void drawIcon(GuiGraphics g, SkillNode n, int x, int y) {
        ResourceLocation tex = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/gui/skills/" + n.getId() + ".png");
        boolean present = TEXTURE_PRESENT.computeIfAbsent(n,
                k -> Minecraft.getInstance().getResourceManager().getResource(tex).isPresent());
        if (present) {
            g.blit(tex, x, y, 16, 16, 0, 0, 32, 32, 32, 32);
        } else {
            g.renderItem(new ItemStack(n.getIcon()), x, y);
        }
    }

    private void renderDetails(GuiGraphics g, PlayerRpgData data, int x, int y, int w, int h) {
        if (selected == null || !data.getSkillTree().isAwakened()) {
            drawWrapped(g, Component.translatable("tenseicraft.skilltree.select_hint"), x + 6, y + 8, w - 12, 0xFF8C90A8, false);
            return;
        }
        SkillNode n = selected;
        int lv = SkillTree.rawLevel(data, n);
        int detailBottom = togglePassiveButton.visible ? togglePassiveButton.getY() - 3
                : (upgradeButton.visible ? upgradeButton.getY() - 3 : y + h - 2);
        beginPanel(g, y + 2, detailBottom);
        int cy = y + 6;
        g.drawString(font, n.getName().copy().withStyle(s -> s.withBold(true)), x + 6, cy, 0xFFFFD866, false);
        cy += 11;
        Component lvLine = n.isMastery()
                ? Component.translatable("tenseicraft.skilltree.rank_line", lv, n.getMaxLevel())
                : Component.translatable("tenseicraft.skilltree.level_line", toRoman(Math.max(lv, 0)), toRoman(n.getMaxLevel()));
        g.drawString(font, lvLine, x + 6, cy, 0xFFB0B4C8, false);
        cy += 13;
        cy = drawWrapped(g, Component.translatable(n.key("desc")), x + 6, cy, w - 12, 0xFFD8D8E0, false) + 4;

        if (n.isMastery()) {
            MasteryPerk perk = n.getMasteryPerk();
            if (perk != null) {
                cy = drawWrapped(g, Component.translatable("tenseicraft.skilltree.mastery_effect", lv), x + 6, cy, w - 12, 0xFF9AD0FF, false) + 2;
            }
        } else {
            for (int l = 1; l <= n.getMaxLevel(); l++) {
                int color = l <= lv ? 0xFF6CE07A : 0xFF8C90A8;
                Component line = Component.literal(toRoman(l) + " · ").append(Component.translatable(n.key("lvl" + l)));
                cy = drawWrapped(g, line, x + 6, cy, w - 12, color, false) + 1;
            }
            cy += 3;
        }

        if (!SkillTree.isUnlocked(data, n)) {
            cy = drawWrapped(g, Component.translatable(n.key("unlock")), x + 6, cy, w - 12, 0xFFE0A050, false) + 1;
            if (n.getUnlock() == SkillNode.Unlock.DEED && n.getDeedKey() != null) {
                int raw = n == SkillNode.DOUBLE_JUMP ? data.getJumpCount() : data.getSkillTree().getDeed(n.getDeedKey());
                int prog = Math.min(raw, n.getDeedTarget());
                g.drawString(font, Component.translatable("tenseicraft.skilltree.deed_progress", prog, n.getDeedTarget()),
                        x + 6, cy, 0xFFE0A050, false);
                cy += 10;
            }
        } else if (lv < n.getMaxLevel()) {
            Component cost = n.isMastery()
                    ? Component.translatable("tenseicraft.skilltree.cost_mastery")
                    : Component.translatable("tenseicraft.skilltree.cost", SkillNode.costOf(lv + 1));
            g.drawString(font, cost, x + 6, cy, 0xFFFFD866, false);
            cy += 10;
            int rankReq = n.rankRequiredFor(lv + 1);
            if (!n.isMastery() && rankReq > 0) {
                boolean ok = data.getRank().getIndex() >= rankReq;
                g.drawString(font, Component.translatable("tenseicraft.skilltree.rank_req", AdventurerRank.fromIndex(rankReq).getName()),
                        x + 6, cy, ok ? 0xFF8C90A8 : 0xFFE06060, false);
                cy += 10;
            }
        }

        String reason = SkillTree.blockReason(data, n);
        if (reason != null && !"locked".equals(reason)) {
            Component r = "requires".equals(reason) && n.getRequiredNode() != null
                    ? Component.translatable("tenseicraft.skilltree.reason.requires", n.getRequiredNode().getName(), toRoman(n.getRequiredLevel()))
                    : Component.translatable("tenseicraft.skilltree.reason." + reason);
            int ry = y + h - 34 - 10 * Math.max(1, font.split(r, w - 12).size());
            cy = drawWrapped(g, r, x + 6, Math.max(cy + 2, ry), w - 12, "maxed".equals(reason) ? 0xFFFFD866 : 0xFFE06060, false);
        }
        endPanel(g, cy);
    }

    private int drawWrapped(GuiGraphics g, Component text, int x, int y, int width, int color, boolean centered) {
        List<FormattedCharSequence> lines = font.split(text, width);
        for (FormattedCharSequence line : lines) {
            if (centered) {
                g.drawString(font, line, x + (width - font.width(line)) / 2, y, color, false);
            } else {
                g.drawString(font, line, x, y, color, false);
            }
            y += 10;
        }
        return y;
    }

    private static String toRoman(int n) {
        return switch (n) {
            case 0 -> "0";
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> String.valueOf(n);
        };
    }
}
