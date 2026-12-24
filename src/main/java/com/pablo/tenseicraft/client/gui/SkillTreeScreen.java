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

/** Pantalla del árbol de habilidades (tecla H). */
public class SkillTreeScreen extends Screen {

    private static final int GUI_WIDTH = 396;
    private static final int NODE = 26;
    private static final int COL_STEP = 72;
    private static final int ROW_STEP = 56;
    private static final int GRID_W = 228;
    private static final Map<SkillNode, Boolean> TEXTURE_PRESENT = new HashMap<>();
    private static SkillBranch lastBranch = SkillBranch.MOVEMENT;

    private int guiHeight = 280;
    private int leftPos;
    private int topPos;
    private SkillBranch branch = lastBranch;
    @Nullable private SkillNode selected;
    private Button upgradeButton;
    private final Map<SkillBranch, Button> branchButtons = new EnumMap<>(SkillBranch.class);
    private final Map<com.pablo.tenseicraft.skills.Senda, Button> sendaButtons =
            new EnumMap<>(com.pablo.tenseicraft.skills.Senda.class);
    @Nullable private com.pablo.tenseicraft.skills.Senda pendingSenda;
    // Pestaña Única: rama de rango C y Ofrenda (doble clic para confirmar)
    private final Map<String, Button> uniqueBranchButtons = new HashMap<>();
    private Button offeringButton;
    @Nullable private String pendingBranch;
    private boolean pendingOffering;

    // Scroll del panel derecho (descripciones largas en pantallas chicas)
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
        guiHeight = Math.min(300, Math.max(244, this.height - 20));
        leftPos = (this.width - GUI_WIDTH) / 2;
        topPos = (this.height - guiHeight) / 2;

        RpgUiHelper.addNavigationBar(this, this::addRenderableWidget, leftPos, topPos, GUI_WIDTH, RpgUiHelper.NavTab.SKILLS);

        SkillBranch[] branches = SkillBranch.values();
        int gap = 3;
        int bw = (GUI_WIDTH - 16 - gap * (branches.length - 1)) / branches.length;
        branchButtons.clear();
        for (int i = 0; i < branches.length; i++) {
            SkillBranch b = branches[i];
            Button btn = Button.builder(Component.literal(RpgUiHelper.clip(font, b.getName().getString(), bw - 6)), x -> {
                branch = b;
                lastBranch = b;
                selected = null;
                refreshButtons();
            }).bounds(leftPos + 8 + i * (bw + gap), topPos + 31, bw, 16).build();
            branchButtons.put(b, btn);
            addRenderableWidget(btn);
        }

        int panelX = leftPos + 8 + GRID_W + 8;
        int panelW = leftPos + GUI_WIDTH - 8 - panelX;
        upgradeButton = Button.builder(Component.translatable("tenseicraft.skilltree.upgrade"), b -> {
            if (selected != null) PacketDistributor.sendToServer(new SkillTreeActionPayload(selected.getId()));
        }).bounds(panelX + 6, topPos + guiHeight - 46, panelW - 12, 18).build();
        addRenderableWidget(upgradeButton);

        // Elección de Senda (solo se ven en la pestaña Senda mientras no hay una elegida)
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
            }).bounds(gridLeft() + GRID_W - 70, cardTop + s.ordinal() * 52 + 14, 62, 16).build();
            sendaButtons.put(s, btn);
            addRenderableWidget(btn);
        }

        // Habilidad Única: rama de rango C y Ofrenda
        uniqueBranchButtons.clear();
        int ugx = gridLeft(), ugBottom = topPos + guiHeight - 28;
        int half = (GRID_W - 16) / 2;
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
        }).bounds(ugx + 6, ugBottom - 22, GRID_W - 12, 18).build();
        addRenderableWidget(offeringButton);

        addRenderableWidget(Button.builder(Component.translatable("tenseicraft.skilltree.techniques_btn"),
                b -> Minecraft.getInstance().setScreen(new RpgPhysicalSkillsScreen(this)))
                .bounds(leftPos + 8, topPos + guiHeight - 22, 130, 16).build());

        refreshButtons();
    }

    private void refreshButtons() {
        for (Map.Entry<SkillBranch, Button> e : branchButtons.entrySet()) {
            e.getValue().active = e.getKey() != branch;
        }
        PlayerRpgData data = data();
        boolean choosing = branch == SkillBranch.SENDA && data != null && data.getSkillTree().isAwakened()
                && SkillTree.senda(data) == null && data.hasMetWorldTraveler();
        for (Map.Entry<com.pablo.tenseicraft.skills.Senda, Button> e : sendaButtons.entrySet()) {
            e.getValue().visible = choosing;
            e.getValue().setMessage(Component.translatable(pendingSenda == e.getKey()
                    ? "tenseicraft.senda.confirm" : "tenseicraft.senda.choose"));
        }
        if (!choosing) pendingSenda = null;

        com.pablo.tenseicraft.skills.UniqueSkill u = SkillTree.unique(data);
        boolean uniqueTab = branch == SkillBranch.UNIQUE && u != null && data.getSkillTree().isAwakened();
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
        upgradeButton.visible = selected != null;
        upgradeButton.active = selected != null && data != null && SkillTree.blockReason(data, selected) == null;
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

    // ------------------------------------------------------------------ geometría de la grilla

    private int gridLeft() { return leftPos + 8; }
    private int gridTop() { return topPos + 70; }

    private int nodeX(SkillNode n) {
        int used = COL_STEP * 2 + NODE;
        return gridLeft() + (GRID_W - used) / 2 + n.getColumn() * COL_STEP;
    }

    private int nodeY(SkillNode n) {
        return gridTop() + 14 + rowOf(n) * ROW_STEP;
    }

    /** En Facción la fila depende de qué técnicas tienes (solo se muestran esas, sin huecos). */
    private int rowOf(SkillNode n) {
        if (n.getFactionTech() == null) return n.getRow();
        PlayerRpgData d = data();
        int row = 0;
        for (com.pablo.tenseicraft.skills.FactionTech t : com.pablo.tenseicraft.skills.FactionTech.values()) {
            if (t == n.getFactionTech()) return row;
            if (d != null && t.has(d)) row++;
        }
        return row;
    }

    private List<SkillNode> nodesOf(SkillBranch b) {
        List<SkillNode> list = new ArrayList<>();
        com.pablo.tenseicraft.skills.Senda senda = SkillTree.senda(data());
        for (SkillNode n : SkillNode.values()) {
            if (n.getBranch() != b) continue;
            if (b == SkillBranch.SENDA && (senda == null || n.getSenda() != senda)) continue;
            if (b == SkillBranch.FACTION && (data() == null || n.getFactionTech() == null || !n.getFactionTech().has(data()))) continue;
            list.add(n);
        }
        return list;
    }

    private int panelX() { return gridLeft() + GRID_W + 8; }
    private int panelW() { return leftPos + GUI_WIDTH - 8 - panelX(); }

    /** Empieza el contenido desplazable del panel derecho, recortado entre top y bottom. */
    private void beginPanel(GuiGraphics g, int top, int bottom) {
        panelTop = top;
        panelBottom = bottom;
        panelScroll = Mth.clamp(panelScroll, 0, panelMaxScroll);
        g.enableScissor(panelX() + 1, top, panelX() + panelW() - 1, bottom);
        g.pose().pushPose();
        g.pose().translate(0, -panelScroll, 0);
    }

    /** Cierra el panel; contentEnd es la Y (sin desplazar) donde terminó el texto. */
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
        String key = branch + "|" + (selected == null ? "" : selected.getId()) + "|" + pendingSenda + "|" + pendingBranch + "|" + pendingOffering;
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
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        PlayerRpgData data = data();
        if (button == 0 && branch.isImplemented() && data != null && data.getSkillTree().isAwakened()) {
            for (SkillNode n : nodesOf(branch)) {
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
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    // ------------------------------------------------------------------ dibujo

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, 0xB8080A12);
        resetPanelScrollIfChanged();
        RpgUiHelper.drawPanelFrame(g, leftPos, topPos, GUI_WIDTH, guiHeight);
        PlayerRpgData data = data();

        // Cabecera: puntos
        if (data != null) {
            int avail = SkillTree.availablePoints(data);
            int earned = SkillTree.earnedPoints(data);
            Component pts = Component.translatable("tenseicraft.skilltree.points", avail, earned);
            g.drawString(font, pts, leftPos + 10, topPos + 54, avail > 0 ? 0xFFFFD866 : 0xFFB0B4C8, false);
            Component mp = Component.translatable("tenseicraft.skilltree.mastery_points", data.getMasteryPoints());
            g.drawString(font, mp, leftPos + GUI_WIDTH - 10 - font.width(mp), topPos + 54, 0xFF9AD0FF, false);
        }

        int gx = gridLeft(), gy = gridTop();
        int gh = topPos + guiHeight - 28 - gy;
        g.fill(gx, gy, gx + GRID_W, gy + gh, 0x55000000);
        g.renderOutline(gx, gy, GRID_W, gh, 0xFF393F56);

        int panelX = gx + GRID_W + 8;
        int panelW = leftPos + GUI_WIDTH - 8 - panelX;
        g.fill(panelX, gy, panelX + panelW, gy + gh, 0x55000000);
        g.renderOutline(panelX, gy, panelW, gh, 0xFF393F56);

        if (data == null) {
            super.render(g, mouseX, mouseY, partialTick);
            return;
        }

        if (!data.getSkillTree().isAwakened()) {
            drawWrapped(g, Component.translatable("tenseicraft.skilltree.not_awakened_hint"), gx + 12, gy + gh / 2 - 20,
                    GRID_W - 24, 0xFFB0B4C8, true);
        } else if (!branch.isImplemented()) {
            g.drawCenteredString(font, Component.translatable("tenseicraft.skilltree.soon"), gx + GRID_W / 2, gy + gh / 2 - 4, 0xFF8C90A8);
        } else if (branch == SkillBranch.UNIQUE) {
            renderUnique(g, data, gx, gy, gh, panelX, panelW);
        } else if (branch == SkillBranch.SENDA && SkillTree.senda(data) == null) {
            renderSendaChoice(g, data, gx, gy, gh, panelX, panelW);
        } else {
            if (branch == SkillBranch.SENDA) {
                com.pablo.tenseicraft.skills.Senda s = SkillTree.senda(data);
                int pct = (int) Math.round(SkillTree.drawback(data) * 100);
                drawWrapped(g, Component.translatable("tenseicraft.senda.drawback_line", s.getName(), pct,
                        Component.translatable(s.key("drawback_short"))), gx + 6, gy + 4, GRID_W - 12, 0xFFE08080, false);
            }
            if (branch == SkillBranch.FACTION && nodesOf(branch).isEmpty()) {
                drawWrapped(g, Component.translatable("tenseicraft.skilltree.faction.none"), gx + 12, gy + 20,
                        GRID_W - 24, 0xFFB0B4C8, true);
            } else {
                renderGrid(g, data, mouseX, mouseY);
            }
        }

        if (branch != SkillBranch.UNIQUE && !(branch == SkillBranch.SENDA && SkillTree.senda(data) == null)) {
            renderDetails(g, data, panelX, gy, panelW, gh);
        }
        super.render(g, mouseX, mouseY, partialTick);

        // Tooltip con el nombre al pasar el ratón
        if (data.getSkillTree().isAwakened() && branch.isImplemented()) {
            for (SkillNode n : nodesOf(branch)) {
                int x = nodeX(n), y = nodeY(n);
                if (mouseX >= x && mouseX < x + NODE && mouseY >= y && mouseY < y + NODE) {
                    g.renderTooltip(font, n.getName(), mouseX, mouseY);
                }
            }
        }
    }

    private void renderGrid(GuiGraphics g, PlayerRpgData data, int mouseX, int mouseY) {
        List<SkillNode> nodes = nodesOf(branch);
        // Facción: el nombre de cada técnica sobre su fila
        if (branch == SkillBranch.FACTION) {
            java.util.Set<com.pablo.tenseicraft.skills.FactionTech> drawn = new java.util.HashSet<>();
            for (SkillNode n : nodes) {
                if (drawn.add(n.getFactionTech())) {
                    g.drawString(font, n.getFactionTech().getName(), gridLeft() + 6, nodeY(n) - 11, 0xFFFFD866, false);
                }
            }
        }
        // Conectores: requisitos reales en dorado, camino a la Maestría tenue
        for (SkillNode n : nodes) {
            SkillNode req = n.getRequiredNode();
            if (req != null) {
                boolean met = SkillTree.level(data, req) >= n.getRequiredLevel();
                connect(g, req, n, met ? 0xFFD4AF37 : 0xFF5A5E72);
            }
            if (n.isCapstone()) {
                for (SkillNode o : nodes) {
                    if (o.getRow() == n.getRow() - 1) connect(g, o, n, 0xFF3A6E8C);
                }
            }
        }
        for (SkillNode n : nodes) {
            int x = nodeX(n), y = nodeY(n);
            int lv = SkillTree.level(data, n);
            boolean unlocked = SkillTree.isUnlocked(data, n);
            boolean canUp = SkillTree.blockReason(data, n) == null;
            boolean maxed = lv >= n.getMaxLevel();
            boolean hover = mouseX >= x && mouseX < x + NODE && mouseY >= y && mouseY < y + NODE;

            int bg = !unlocked ? 0xFF1A1C26 : n.isMastery() ? 0xFF14304A
                    : n.getKind() == SkillNode.Kind.FINAL ? 0xFF3A1430 : 0xFF2A2516;
            int border = n == selected ? 0xFFFFFFFF : maxed ? 0xFFFFD866 : canUp ? 0xFF6CE07A
                    : unlocked ? 0xFFD4AF37 : 0xFF4A4D60;
            g.fill(x, y, x + NODE, y + NODE, bg);
            g.renderOutline(x, y, NODE, NODE, border);
            if (hover) g.fill(x + 1, y + 1, x + NODE - 1, y + NODE - 1, 0x30FFFFFF);

            drawIcon(g, n, x + 5, y + 5);
            if (!unlocked) g.fill(x + 1, y + 1, x + NODE - 1, y + NODE - 1, 0xA0101018);

            String lvText = n.isMastery() ? String.valueOf(lv) : toRoman(lv) + "/" + toRoman(n.getMaxLevel());
            if (!unlocked) lvText = "—";
            g.drawCenteredString(font, lvText, x + NODE / 2, y + NODE + 3, unlocked ? 0xFFE0E0E0 : 0xFF70748A);
            if (canUp) g.drawString(font, "+", x + NODE - 6, y + 1, 0xFF6CE07A, true);
        }
    }

    private static final Map<String, Boolean> ICON_PRESENT = new HashMap<>();

    /** Icono de gui/skills/<id>.png si existe; si no, el ítem de respaldo. */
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

    private void renderSendaChoice(GuiGraphics g, PlayerRpgData data, int gx, int gy, int gh, int panelX, int panelW) {
        if (!data.hasMetWorldTraveler()) {
            drawWrapped(g, Component.translatable("tenseicraft.senda.need_jake"), gx + 12, gy + gh / 2 - 20,
                    GRID_W - 24, 0xFFB0B4C8, true);
            drawWrapped(g, Component.translatable("tenseicraft.senda.intro"), panelX + 6, gy + 8, panelW - 12, 0xFFB0B4C8, false);
            return;
        }
        g.drawString(font, Component.translatable("tenseicraft.senda.choose_header"), gx + 6, gy + 6, 0xFFFFD866, false);
        net.minecraft.world.item.Item[] fallback = {net.minecraft.world.item.Items.GOLDEN_APPLE,
                net.minecraft.world.item.Items.IRON_SWORD, net.minecraft.world.item.Items.SHIELD};
        for (com.pablo.tenseicraft.skills.Senda s : com.pablo.tenseicraft.skills.Senda.values()) {
            int cy = gy + 22 + s.ordinal() * 52;
            boolean pending = pendingSenda == s;
            g.fill(gx + 4, cy, gx + GRID_W - 4, cy + 46, pending ? 0x60403010 : 0x40000000);
            g.renderOutline(gx + 4, cy, GRID_W - 8, 46, pending ? 0xFFFFD866 : 0xFF4A4D60);
            drawIconId(g, "senda_" + s.getId(), fallback[s.ordinal()], gx + 9, cy + 7, 32);
            g.drawString(font, s.getName(), gx + 46, cy + 6, 0xFFFFE0A0, false);
            drawWrapped(g, Component.translatable(s.key("tagline")), gx + 46, cy + 18, GRID_W - 124, 0xFFB0B4C8, false);
        }
        com.pablo.tenseicraft.skills.Senda show = pendingSenda;
        if (show == null) {
            drawWrapped(g, Component.translatable("tenseicraft.senda.intro"), panelX + 6, gy + 8, panelW - 12, 0xFFB0B4C8, false);
            return;
        }
        beginPanel(g, gy + 2, gy + gh - 2);
        int y = gy + 6;
        g.drawString(font, show.getName().copy().withStyle(st -> st.withBold(true)), panelX + 6, y, 0xFFFFD866, false);
        y += 13;
        y = drawWrapped(g, Component.translatable(show.key("desc")), panelX + 6, y, panelW - 12, 0xFFD8D8E0, false) + 4;
        y = drawWrapped(g, Component.translatable(show.key("drawback")), panelX + 6, y, panelW - 12, 0xFFE08080, false) + 4;
        y = drawWrapped(g, Component.translatable("tenseicraft.senda.confirm_hint"), panelX + 6, y, panelW - 12, 0xFFE0A050, false);
        endPanel(g, y);
    }

    private void renderUnique(GuiGraphics g, PlayerRpgData data, int gx, int gy, int gh, int panelX, int panelW) {
        com.pablo.tenseicraft.skills.UniqueSkill u = SkillTree.unique(data);
        if (u == null) {
            drawWrapped(g, Component.translatable("tenseicraft.unique.none"), gx + 12, gy + gh / 2 - 10,
                    GRID_W - 24, 0xFFB0B4C8, true);
            return;
        }
        int rank = data.getRank().getIndex();
        int tier = Math.min(rank, 5);
        String chosen = data.getSkillTree().getUniqueBranch();

        // ----- columna izquierda: quién eres y qué hace ahora
        drawIconId(g, u.getId(), net.minecraft.world.item.Items.NETHER_STAR, gx + 6, gy + 6, 32);
        g.drawString(font, u.getDisplayName(rank).copy().withStyle(st -> st.withBold(true)), gx + 44, gy + 9, 0xFFFFD866, false);
        if (rank >= com.pablo.tenseicraft.skills.UniqueSkill.TIER_AWAKENED) {
            g.drawString(font, Component.translatable("tenseicraft.unique.awakened_from", u.getName()), gx + 44, gy + 21, 0xFF9AD0FF, false);
        } else {
            g.drawString(font, Component.translatable("tenseicraft.unique.current", com.pablo.tenseicraft.data.AdventurerRank
                    .fromIndex(rank).getName()), gx + 44, gy + 21, 0xFF9AD0FF, false);
        }
        int y = gy + 44;
        int limit = gy + gh - (offeringButton.visible ? 24 : 4) - (uniqueBranchButtons.get("a").visible ? 22 : 0);
        g.enableScissor(gx + 1, gy + 40, gx + GRID_W - 1, limit);
        y = drawWrapped(g, Component.translatable(u.key("tier" + tier)), gx + 8, y, GRID_W - 16, 0xFF6CE07A, false) + 3;
        if (!chosen.isEmpty() && rank >= com.pablo.tenseicraft.skills.UniqueSkill.TIER_BRANCH) {
            y = drawWrapped(g, Component.translatable("tenseicraft.unique.branch.current", u.branchName(chosen)),
                    gx + 8, y, GRID_W - 16, 0xFFFFD866, false) + 1;
            drawWrapped(g, u.branchDesc(chosen), gx + 8, y, GRID_W - 16, 0xFFD8D8E0, false);
        } else if (uniqueBranchButtons.get("a").visible) {
            drawWrapped(g, Component.translatable("tenseicraft.unique.branch.choose_hint"), gx + 8, y, GRID_W - 16, 0xFFE0A050, false);
        }
        g.disableScissor();

        // ----- panel derecho (con scroll): detalle de lo pendiente, o descripción y evolución
        beginPanel(g, gy + 2, gy + gh - 2);
        int py = gy + 6;
        if (pendingBranch != null) {
            g.drawString(font, u.branchName(pendingBranch).copy().withStyle(st -> st.withBold(true)), panelX + 6, py, 0xFFFFD866, false);
            py += 13;
            py = drawWrapped(g, u.branchDesc(pendingBranch), panelX + 6, py, panelW - 12, 0xFFD8D8E0, false) + 4;
            py = drawWrapped(g, Component.translatable("tenseicraft.unique.branch.confirm_hint"), panelX + 6, py, panelW - 12, 0xFFE0A050, false);
        } else if (pendingOffering) {
            g.drawString(font, Component.translatable("tenseicraft.unique.offering.title").copy().withStyle(st -> st.withBold(true)),
                    panelX + 6, py, 0xFFFFD866, false);
            py += 13;
            py = drawWrapped(g, Component.translatable("tenseicraft.unique.offering.desc"), panelX + 6, py, panelW - 12, 0xFFD8D8E0, false) + 4;
            py = drawWrapped(g, Component.translatable("tenseicraft.unique.offering.balance", SkillTree.offeringCost(data),
                    data.getTencsBalance()), panelX + 6, py, panelW - 12,
                    data.getTencsBalance() >= SkillTree.offeringCost(data) ? 0xFF6CE07A : 0xFFE06060, false) + 4;
            py = drawWrapped(g, Component.translatable("tenseicraft.unique.offering.confirm_hint"), panelX + 6, py, panelW - 12, 0xFFE0A050, false);
        } else {
            py = drawWrapped(g, Component.translatable(u.key("desc")), panelX + 6, py, panelW - 12, 0xFFD8D8E0, false) + 6;
            g.drawString(font, Component.translatable("tenseicraft.unique.evolution"), panelX + 6, py, 0xFFFFD866, false);
            py += 13;
            String[] ranks = {"F", "E", "D", "C", "B", "A"};
            for (int i = 0; i < 6; i++) {
                int color = i < tier ? 0xFF6CE07A : i == tier ? 0xFFFFFFFF : 0xFF7C8098;
                Component line = Component.literal(ranks[i] + " · ").append(Component.translatable(u.key("tier" + i)));
                py = drawWrapped(g, line, panelX + 6, py, panelW - 12, color, false) + 3;
            }
        }
        endPanel(g, py);
    }

    private void connect(GuiGraphics g, SkillNode a, SkillNode b, int color) {
        int ax = nodeX(a) + NODE / 2, ay = nodeY(a) + NODE / 2;
        int bx = nodeX(b) + NODE / 2, by = nodeY(b) + NODE / 2;
        int midY = (ay + by) / 2;
        g.vLine(ax, ay, midY, color);
        g.hLine(Math.min(ax, bx), Math.max(ax, bx), midY, color);
        g.vLine(bx, midY, by, color);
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
        if (selected == null || !data.getSkillTree().isAwakened() || !branch.isImplemented()) {
            drawWrapped(g, Component.translatable("tenseicraft.skilltree.select_hint"), x + 6, y + 8, w - 12, 0xFF8C90A8, false);
            return;
        }
        SkillNode n = selected;
        int lv = SkillTree.level(data, n);
        // El botón Mejorar queda fijo abajo; el texto se desplaza por encima de él
        beginPanel(g, y + 2, upgradeButton.visible ? upgradeButton.getY() - 3 : y + h - 2);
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

        // Cómo se desbloquea / qué falta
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
