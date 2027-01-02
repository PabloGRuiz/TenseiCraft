package com.pablo.tenseicraft.client.gui;

import com.pablo.tenseicraft.client.ModKeyMappings;
import com.pablo.tenseicraft.data.GreekGod;
import com.pablo.tenseicraft.data.MasteryPerk;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.ReputationTier;
import com.pablo.tenseicraft.data.StatType;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.items.RoyalTencItem;
import com.pablo.tenseicraft.items.WantedPosterItem;
import com.pablo.tenseicraft.network.UpdatePowerControlPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import top.theillusivec4.curios.api.CuriosApi;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pantalla unificada de Personaje (expandida verticalmente con scroll suave):
 * - Barra lateral fija: Modelo 3D, Hito XP, Moral/Recompensa y acción principal.
 * - Panel derecho scrolleable: Atributos (+1), Control de Poder, Bendición Divina y Guardián, Accesorios y Técnicas.
 */
public class RpgStatsScreen extends Screen {

    private record ClickBox(int x, int y, int w, int h, Runnable action, List<Component> tooltip) {}

    private final Screen parentScreen;
    private static final int GUI_WIDTH = 406;
    private int guiHeight = 280;
    private int leftPos;
    private int topPos;

    private double scrollOffset = 0.0;
    private double maxScroll = 0.0;
    private final List<ClickBox> dynamicClickBoxes = new ArrayList<>();

    private float powerOut = 1.0F;
    private float moveSpeed = 1.0F;
    private float atkSpeed = 1.0F;
    private float jumpHeight = 1.0F;

    public RpgStatsScreen(Screen parentScreen) {
        this(parentScreen, false);
    }

    public RpgStatsScreen(Screen parentScreen, boolean scrollToPower) {
        super(Component.translatable("tenseicraft.gui.stats_title"));
        this.parentScreen = parentScreen;
        if (scrollToPower) {
            this.scrollOffset = 188.0;
        }
        syncLocalPowerFromPlayer();
    }

    private void syncLocalPowerFromPlayer() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            PlayerRpgData data = mc.player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null) {
                this.powerOut = data.getPowerOutputRatio();
                this.moveSpeed = data.getMoveSpeedRatio();
                this.atkSpeed = data.getAttackSpeedRatio();
                this.jumpHeight = data.getJumpHeightRatio();
            }
        }
    }

    private void pushPowerControl() {
        PacketDistributor.sendToServer(new UpdatePowerControlPayload(powerOut, moveSpeed, atkSpeed, jumpHeight));
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            PlayerRpgData data = mc.player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null) {
                data.setPowerControl(powerOut, moveSpeed, atkSpeed, jumpHeight);
            }
        }
    }

    @Override
    protected void init() {
        super.init();
        this.guiHeight = Math.min(324, Math.max(244, this.height - 20));
        this.leftPos = (this.width - GUI_WIDTH) / 2;
        this.topPos = (this.height - guiHeight) / 2;

        // 1. Barra superior simplificada de 4 pestañas
        RpgUiHelper.addNavigationBar(this, this::addRenderableWidget, leftPos, topPos, GUI_WIDTH, RpgUiHelper.NavTab.PROFILE);

        Player player = Minecraft.getInstance().player;
        PlayerRpgData data = (player != null) ? player.getData(ModAttachments.PLAYER_RPG_DATA) : null;

        // 2. Botón inferior izquierdo (Bendición / Ascender / Volver al Inventario)
        int leftBtnX = leftPos + 10;
        int leftBtnY = topPos + guiHeight - 26;
        int leftBtnW = 104;
        if (data != null && !data.hasDivineBlessingUnlocked()) {
            this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.gui.stats.no_blessing_btn"), b -> {
                if (this.minecraft != null && this.minecraft.player != null) {
                    this.minecraft.player.displayClientMessage(Component.translatable("tenseicraft.gui.stats.no_blessing_chat"), false);
                }
            }).bounds(leftBtnX, leftBtnY, leftBtnW, 18)
            .tooltip(Tooltip.create(Component.translatable("tenseicraft.gui.stats.no_blessing_tooltip")))
            .build());
        } else if (data != null && data.isAtMilestoneCap()) {
            boolean examPending = data.needsGuildExam();
            this.addRenderableWidget(Button.builder(Component.translatable(examPending
                    ? "tenseicraft.gui.stats.exam_btn" : "tenseicraft.gui.stats.ascend_btn"), b -> {
                if (this.minecraft != null && this.minecraft.player != null) {
                    this.minecraft.player.displayClientMessage(examPending
                            ? Component.translatable("tenseicraft.gui.stats.exam_chat", data.getRank().getNextRank().getBadge())
                            : Component.translatable("tenseicraft.gui.stats.ascend_chat", data.getCurrentMilestoneCap()), false);
                }
            }).bounds(leftBtnX, leftBtnY, leftBtnW, 18)
            .tooltip(Tooltip.create(Component.translatable(examPending
                    ? "tenseicraft.gui.stats.exam_tooltip" : "tenseicraft.gui.stats.ascend_tooltip")))
            .build());
        } else {
            this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.gui.back_inventory"), b -> {
                if (this.minecraft != null) {
                    if (this.parentScreen instanceof InventoryScreen) {
                        this.minecraft.setScreen(this.parentScreen);
                    } else if (this.minecraft.player != null) {
                        this.minecraft.setScreen(new InventoryScreen(this.minecraft.player));
                    }
                }
            }).bounds(leftBtnX, leftBtnY, leftBtnW, 18).build());
        }

        // 3. Bestiario de Jefes (justo encima del botón inferior izquierdo)
        this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.bestiary.open_btn"), b -> {
            if (this.minecraft != null) {
                this.minecraft.setScreen(new BossChecklistScreen(this));
            }
        }).bounds(leftBtnX, leftBtnY - 19, leftBtnW, 16)
        .tooltip(Tooltip.create(Component.translatable("tenseicraft.bestiary.open_tooltip")))
        .build());
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (maxScroll > 0.0) {
            this.scrollOffset = Mth.clamp(this.scrollOffset - scrollY * 22.0, 0.0, this.maxScroll);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int scrollTop = topPos + 45;
            int scrollBottom = topPos + guiHeight - 10;
            if (mouseY >= scrollTop && mouseY <= scrollBottom) {
                for (ClickBox box : dynamicClickBoxes) {
                    if (mouseX >= box.x() && mouseX <= box.x() + box.w()
                            && mouseY >= box.y() && mouseY <= box.y() + box.h()) {
                        box.action().run();
                        if (this.minecraft != null) {
                            this.minecraft.getSoundManager().play(
                                    SimpleSoundInstance.forUI(
                                            SoundEvents.UI_BUTTON_CLICK, 1.0F));
                        }
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (ModKeyMappings.OPEN_STATS_KEY.get().matches(keyCode, scanCode)
                || (this.minecraft != null && this.minecraft.options.keyInventory.matches(keyCode, scanCode))) {
            this.onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        Player player = Minecraft.getInstance().player;
        if (player == null) return;

        guiGraphics.fill(0, 0, this.width, this.height, 0xB8080A12);
        RpgUiHelper.drawPanelFrame(guiGraphics, leftPos, topPos, GUI_WIDTH, guiHeight);

        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        int currentLevel = (data != null) ? data.getRpgLevel() : 1;

        // 1. Sub-cabecera de Identidad
        Component rankOrThreatBadge;
        if (data != null && data.getReputationScore() < 0) {
            rankOrThreatBadge = ThreatLevel.getThreatForPlayer(player, data).getBadge();
        } else if (data != null && data.isGuildRegistered()) {
            rankOrThreatBadge = data.getRank().getBadge();
        } else {
            rankOrThreatBadge = Component.translatable("tenseicraft.gui.stats.civilian_badge").withStyle(ChatFormatting.DARK_GRAY);
        }

        String leftIdentity = Component.translatable("tenseicraft.gui.stats.identity_line", rankOrThreatBadge, player.getName(), currentLevel).getString();
        guiGraphics.drawString(this.font, RpgUiHelper.clip(this.font, leftIdentity, 235), leftPos + 10, topPos + 31, 0xFFFFFFFF, false);

        GreekGod patronGod = (data != null && data.hasDivineBlessingUnlocked()) ? data.getPatronGod() : null;
        String godRight = (patronGod != null)
                ? patronGod.getBadge().getString()
                : Component.translatable("tenseicraft.gui.stats.no_blessing_header").getString();
        godRight = RpgUiHelper.clip(this.font, godRight, 145);
        guiGraphics.drawString(this.font, godRight, leftPos + GUI_WIDTH - 10 - this.font.width(godRight), topPos + 31, 0xFFFFFFFF, false);

        guiGraphics.hLine(leftPos + 8, leftPos + GUI_WIDTH - 8, topPos + 41, 0xFF34394C);

        // 2. Barra Lateral Izquierda fija (Modelo 3D + Hito XP + Moral + Recompensa)
        int sideX = leftPos + 10;
        int sideW = 104;
        int pY1 = topPos + 45;
        int pY2 = pY1 + 92;
        guiGraphics.fillGradient(sideX, pY1, sideX + sideW, pY2, 0x55000000, 0x88000000);
        guiGraphics.renderOutline(sideX, pY1, sideW, pY2 - pY1, 0xFF4A4D60);
        InventoryScreen.renderEntityInInventoryFollowsMouse(guiGraphics, sideX, pY1, sideX + sideW, pY2, 39, 0.0625f, mouseX, mouseY, player);
        // Nivel de objeto del equipo (armadura + accesorios), el mismo que ven los demás bajo tu nombre
        Component ilvl = Component.translatable("tenseicraft.ilvl.nameplate", com.pablo.tenseicraft.reforge.ItemLevel.ofPlayer(player));
        guiGraphics.drawString(this.font, ilvl, sideX + 4, pY1 + 4, 0xFFFFC040, true);

        renderMilestoneBar(guiGraphics, data, sideX, pY2 + 6, sideW);
        List<Component> repTooltip = renderReputationBar(guiGraphics, data, sideX, pY2 + 36, sideW, mouseX, mouseY);

        if (data != null && data.getBounty() > 0L) {
            int bY = pY2 + 66;
            guiGraphics.fill(sideX, bY, sideX + sideW, bY + 24, 0x8824090B);
            guiGraphics.renderOutline(sideX, bY, sideW, 24, 0xFFAA2222);
            guiGraphics.drawString(this.font, Component.literal("§4§l☠ SE BUSCA"), sideX + 4, bY + 3, 0xFFFFFFFF, false);
            String bLine = "§6" + WantedPosterItem.formatTencs(data.getBounty()) + " T";
            guiGraphics.drawString(this.font, RpgUiHelper.clip(this.font, bLine, sideW - 8), sideX + 4, bY + 13, 0xFFFFD555, false);
        }

        // Separador vertical
        guiGraphics.vLine(leftPos + 118, topPos + 43, topPos + guiHeight - 8, 0xFF34394C);

        // 3. Panel Derecho Scrolleable (todas las secciones verticales con amplio espacio)
        int rightX = leftPos + 123;
        int scrollTop = topPos + 45;
        int scrollBottom = topPos + guiHeight - 10;
        int viewH = scrollBottom - scrollTop;
        int rightW = GUI_WIDTH - 139; // deja margen para scrollbar

        dynamicClickBoxes.clear();
        List<Component> hoveredTooltip = null;
        boolean insideViewport = mouseX >= rightX && mouseX <= rightX + rightW && mouseY >= scrollTop && mouseY <= scrollBottom;

        guiGraphics.enableScissor(rightX, scrollTop, rightX + rightW, scrollBottom);

        int y = scrollTop - (int) Math.round(scrollOffset);
        int startContentY = y;

        // --- SECCIÓN 1: ATRIBUTOS RPG ---
        hoveredTooltip = renderStatsSection(guiGraphics, player, data, currentLevel, rightX, y, rightW, mouseX, mouseY, insideViewport);
        y += statsSectionHeight(data);

        // --- SECCIÓN 2: CONTROL DE PODER ---
        renderPowerControlSection(guiGraphics, rightX, y, rightW, mouseX, mouseY, insideViewport);
        y += 124;

        // --- SECCIÓN 3: BENDICIÓN DIVINA Y GUARDIÁN ---
        renderBlessingSection(guiGraphics, data, rightX, y, rightW);
        y += 184;

        // --- SECCIÓN 4: EQUIPO (accesorios) ---
        renderGearSection(guiGraphics, player, rightX, y, rightW);
        y += 78;

        guiGraphics.disableScissor();

        int totalContentH = y - startContentY;
        this.maxScroll = Math.max(0.0, totalContentH - viewH);
        this.scrollOffset = Mth.clamp(this.scrollOffset, 0.0, this.maxScroll);

        // Scrollbar lateral derecho
        RpgUiHelper.drawScrollbar(guiGraphics, leftPos + GUI_WIDTH - 11, scrollTop, viewH, scrollOffset, maxScroll);

        // Revisar tooltip de botones dinámicos scrolleables
        if (hoveredTooltip == null && insideViewport) {
            for (ClickBox box : dynamicClickBoxes) {
                if (box.tooltip() != null && !box.tooltip().isEmpty()
                        && mouseX >= box.x() && mouseX <= box.x() + box.w()
                        && mouseY >= box.y() && mouseY <= box.y() + box.h()) {
                    hoveredTooltip = box.tooltip();
                    break;
                }
            }
        }

        // 4. Widgets fijos (barra de navegación + botón inferior izquierdo)
        super.render(guiGraphics, mouseX, mouseY, partialTick);

        // 5. Tooltips en la capa más alta
        if (hoveredTooltip != null && !hoveredTooltip.isEmpty()) {
            guiGraphics.renderComponentTooltip(this.font, hoveredTooltip, mouseX, mouseY);
        } else if (repTooltip != null && !repTooltip.isEmpty()) {
            guiGraphics.renderComponentTooltip(this.font, repTooltip, mouseX, mouseY);
        }
    }

    private void drawSectionHeader(GuiGraphics g, int x, int y, int w, Component title) {
        g.fill(x, y, x + w, y + 13, 0x881B2136);
        g.hLine(x, x + w - 1, y + 12, 0xFF8C7233);
        g.drawString(this.font, title, x + 5, y + 3, 0xFFFFD866, true);
    }

    private void drawMiniButton(GuiGraphics g, int x, int y, int w, int h, String label, int mouseX, int mouseY,
                                boolean insideViewport, Runnable action, List<Component> tooltip) {
        boolean hover = insideViewport && isHover(mouseX, mouseY, x, y, w, h);
        g.fill(x, y, x + w, y + h, hover ? 0xDD2E3B60 : 0xCC181E32);
        g.renderOutline(x, y, w, h, hover ? 0xFFFFD24C : 0xFF566082);
        int tw = this.font.width(label);
        g.drawString(this.font, label, x + (w - tw) / 2, y + (h - 8) / 2, 0xFFFFFFFF, false);
        dynamicClickBoxes.add(new ClickBox(x, y, w, h, action, tooltip));
    }

    /** Alto de la sección de atributos: cinco tarjetas y, si queda pendiente, la fila del reinicio gratis. */
    private static int statsSectionHeight(PlayerRpgData data) {
        return 217 + (data != null && data.hasFreeStatReset() ? 20 : 0);
    }

    private List<Component> renderStatsSection(GuiGraphics g, Player player, PlayerRpgData data, int currentLevel,
                                               int startX, int startY, int totalW, int mouseX, int mouseY, boolean insideViewport) {
        int pendingPoints = (data != null) ? data.getPendingPointsCount() : 0;
        Component header = (pendingPoints > 0)
                ? Component.translatable("tenseicraft.gui.unassigned_points", pendingPoints)
                : Component.translatable("tenseicraft.gui.stats.tab.attributes");
        drawSectionHeader(g, startX, startY, totalW, header);

        int fortPerm = (data != null) ? data.getPermanentPoints(StatType.FORTITUDE) : 0;
        int fortActive = (data != null) ? data.getLifePoints(StatType.FORTITUDE) : 0;
        int fortCurios = (data != null) ? data.getCuriosBonus(player, StatType.FORTITUDE) : 0;
        int fortTotal = (data != null) ? data.getTotalStatPoints(player, StatType.FORTITUDE) : 0;

        int dexPerm = (data != null) ? data.getPermanentPoints(StatType.DEXTERITY) : 0;
        int dexActive = (data != null) ? data.getLifePoints(StatType.DEXTERITY) : 0;
        int dexCurios = (data != null) ? data.getCuriosBonus(player, StatType.DEXTERITY) : 0;
        int dexTotal = (data != null) ? data.getTotalStatPoints(player, StatType.DEXTERITY) : 0;

        int spiPerm = (data != null) ? data.getPermanentPoints(StatType.SPIRIT) : 0;
        int spiActive = (data != null) ? data.getLifePoints(StatType.SPIRIT) : 0;
        int spiCurios = (data != null) ? data.getCuriosBonus(player, StatType.SPIRIT) : 0;
        int spiTotal = (data != null) ? data.getTotalStatPoints(player, StatType.SPIRIT) : 0;

        int luckPerm = (data != null) ? data.getPermanentPoints(StatType.LUCK) : 0;
        int luckActive = (data != null) ? data.getLifePoints(StatType.LUCK) : 0;
        int luckCurios = (data != null) ? data.getCuriosBonus(player, StatType.LUCK) : 0;
        int luckTotal = (data != null) ? data.getTotalStatPoints(player, StatType.LUCK) : 0;

        int dmgPerm = (data != null) ? data.getPermanentPoints(StatType.DAMAGE) : 0;
        int dmgActive = (data != null) ? data.getLifePoints(StatType.DAMAGE) : 0;
        int dmgCurios = (data != null) ? data.getCuriosBonus(player, StatType.DAMAGE) : 0;
        int dmgTotal = (data != null) ? data.getTotalStatPoints(player, StatType.DAMAGE) : 0;

        double critChance = (data != null) ? data.getCritChance(player) : 5.0;
        double critMult = (data != null) ? data.getCritDamageMultiplier(critChance) : 1.5;

        AttributeInstance hpAttr = player.getAttribute(Attributes.MAX_HEALTH);
        double liveHealth = (hpAttr != null) ? hpAttr.getValue() : 20.0;
        AttributeInstance armorAttr = player.getAttribute(Attributes.ARMOR);
        double liveArmor = (armorAttr != null) ? armorAttr.getValue() : 0.0;
        double deflectChance = Math.min(70.0, fortTotal * 0.7);
        float maxMana = (data != null) ? data.getMaxMana(player) : 100.0f;
        float curMana = (data != null) ? data.getCurrentMana(player) : maxMana;
        double relDmgBonus = (data != null) ? data.getPhysicalRelationDamageBonus(player) : 0.0;
        double spiritSwordBonus = (data != null) ? data.getSpiritualSwordSpiritBonus(player) : 0.0;
        double rangedPct = (data != null) ? data.getRangedDamageBonus(player) * 100.0 : 0.0;
        String rangedStr = (rangedPct >= 0 ? "+" : "") + String.format(Locale.ROOT, "%.1f", rangedPct);
        double hpDelta = (fortTotal >= 5) ? ((fortTotal - 5) * 2.0) : ((fortTotal - 5) * 1.5);

        // Lo mismo que aplica CombatEvents: Fortaleza (0.12 % por punto, tope 10 %) y después la armadura reforjada
        double armorReduction = com.pablo.tenseicraft.reforge.ArmorResistance.total(player) * 100.0;
        double mitigation = 100.0 - (100.0 - Math.min(10.0, fortTotal * 0.12)) * (1.0 - armorReduction / 100.0);

        int cardW = (pendingPoints > 0) ? (totalW - 22) : totalW;
        int cardH = 35;
        int cardStartY = startY + 17;
        if (data != null && data.hasFreeStatReset()) {
            drawMiniButton(g, startX, cardStartY, totalW, 16,
                    RpgUiHelper.clip(this.font, Component.translatable("tenseicraft.gui.stats.free_reset").getString(), totalW - 6),
                    mouseX, mouseY, insideViewport, () -> {
                        if (this.minecraft != null && this.minecraft.player != null) {
                            this.minecraft.player.connection.sendCommand("tenseicraft freereset");
                        }
                    }, List.of(Component.translatable("tenseicraft.gui.stats.free_reset.tt")));
            cardStartY += 20;
        }
        int cardStep = 39;
        List<Component> hovered = null;

        // Card 1: Fortaleza
        int y0 = cardStartY;
        boolean h0 = insideViewport && isHover(mouseX, mouseY, startX, y0, cardW, cardH);
        drawStatCard(g, startX, y0, cardW, cardH, h0,
                Component.translatable("tenseicraft.gui.stats.card_title", "🛡️ §c§l", Component.translatable("tenseicraft.stat.fortitude.name"), fortTotal).getString(),
                formatStatBadge(fortPerm, fortActive, fortCurios),
                Component.translatable("tenseicraft.gui.stats.fort.line1", (int) liveHealth, String.format(Locale.ROOT, "%.1f", liveArmor)).getString(),
                Component.translatable("tenseicraft.gui.stats.fort.line2", String.format(Locale.ROOT, "%.1f", deflectChance), String.format(Locale.ROOT, "%.1f", mitigation)).getString());
        if (h0) {
            hovered = List.of(
                    Component.translatable("tenseicraft.gui.stats.tooltip.title", "🛡️ §c§l", Component.translatable("tenseicraft.stat.fortitude.name"), fortTotal),
                    formatBreakdownTooltip(fortPerm, fortActive, fortCurios),
                    Component.translatable("tenseicraft.gui.stats.fort.tt1", (hpDelta >= 0 ? "+" : "") + String.format(Locale.ROOT, "%.1f", hpDelta), (int) (liveHealth / 2.0)),
                    Component.translatable("tenseicraft.gui.stats.fort.tt2", String.format(Locale.ROOT, "%.1f", liveArmor), (relDmgBonus >= 0 ? "+" : "") + String.format(Locale.ROOT, "%.2f", relDmgBonus)),
                    Component.translatable("tenseicraft.gui.stats.fort.tt3", String.format(Locale.ROOT, "%.1f", deflectChance), String.format(Locale.ROOT, "%.1f", mitigation)),
                    Component.translatable("tenseicraft.gui.stats.fort.tt4", String.format(Locale.ROOT, "%.1f", armorReduction))
            );
        }

        // Card 2: Destreza
        int y1 = cardStartY + cardStep;
        boolean h1 = insideViewport && isHover(mouseX, mouseY, startX, y1, cardW, cardH);
        double dexPctAtk = (dexTotal - 5) * 2.5;
        float dexCdrPct = Math.min(60.0f, dexTotal * 1.2f);
        drawStatCard(g, startX, y1, cardW, cardH, h1,
                Component.translatable("tenseicraft.gui.stats.card_title", "🎯 §b§l", Component.translatable("tenseicraft.stat.dexterity.name"), dexTotal).getString(),
                formatStatBadge(dexPerm, dexActive, dexCurios),
                Component.translatable("tenseicraft.gui.stats.dex.line1", (dexPctAtk >= 0 ? "+" : "") + String.format(Locale.ROOT, "%.1f", dexPctAtk), (relDmgBonus >= 0 ? "+" : "") + String.format(Locale.ROOT, "%.1f", relDmgBonus)).getString(),
                Component.translatable("tenseicraft.gui.stats.dex.line2", String.format(Locale.ROOT, "%.0f", Math.min(80.0, 15.0 + dexTotal * 1.2)), String.format(Locale.ROOT, "%.0f", dexCdrPct)).getString());
        if (h1 && hovered == null) {
            hovered = List.of(
                    Component.translatable("tenseicraft.gui.stats.tooltip.title", "🎯 §b§l", Component.translatable("tenseicraft.stat.dexterity.name"), dexTotal),
                    formatBreakdownTooltip(dexPerm, dexActive, dexCurios),
                    Component.translatable("tenseicraft.gui.stats.dex.tt1", (dexPctAtk >= 0 ? "+" : "") + String.format(Locale.ROOT, "%.1f", dexPctAtk), String.format(Locale.ROOT, "%.1f", (dexTotal - 5) * 1.2)),
                    Component.translatable("tenseicraft.gui.stats.dex.tt2", (relDmgBonus >= 0 ? "+" : "") + String.format(Locale.ROOT, "%.2f", relDmgBonus), (dexTotal - 5)),
                    Component.translatable("tenseicraft.gui.stats.dex.tt3", String.format(Locale.ROOT, "%.1f", Math.min(80.0, 15.0 + dexTotal * 1.2)), String.format(Locale.ROOT, "%.1f", dexCdrPct)),
                    Component.translatable("tenseicraft.gui.stats.ranged.tt", rangedStr)
            );
        }

        // Card 3: Espíritu
        int y2 = cardStartY + cardStep * 2;
        boolean h2 = insideViewport && isHover(mouseX, mouseY, startX, y2, cardW, cardH);
        drawStatCard(g, startX, y2, cardW, cardH, h2,
                Component.translatable("tenseicraft.gui.stats.card_title", "✨ §d§l", Component.translatable("tenseicraft.stat.spirit.name"), spiTotal).getString(),
                formatStatBadge(spiPerm, spiActive, spiCurios),
                Component.translatable("tenseicraft.gui.stats.spi.line1", (int) curMana, (int) maxMana, String.format(Locale.ROOT, "%.1f", spiritSwordBonus)).getString(),
                Component.translatable("tenseicraft.gui.stats.spi.line2", String.format(Locale.ROOT, "%.2f", Math.max(0.0f, (spiTotal - 5) * 0.05f)), String.format(Locale.ROOT, "%.0f", Math.max(0.0, (spiTotal - 5) * 2.0))).getString());
        if (h2 && hovered == null) {
            hovered = List.of(
                    Component.translatable("tenseicraft.gui.stats.tooltip.title", "✨ §d§l", Component.translatable("tenseicraft.stat.spirit.name"), spiTotal),
                    formatBreakdownTooltip(spiPerm, spiActive, spiCurios),
                    Component.translatable("tenseicraft.gui.stats.spi.tt1", (int) maxMana, String.format(Locale.ROOT, "%.2f", Math.max(0.0f, (spiTotal - 5) * 0.05f))),
                    Component.translatable("tenseicraft.gui.stats.spi.tt2", String.format(Locale.ROOT, "%.2f", spiritSwordBonus)),
                    Component.translatable("tenseicraft.gui.stats.spi.tt3", String.format(Locale.ROOT, "%.0f", Math.max(0.0, (spiTotal - 5) * 2.0)))
            );
        }

        // Card 4: Suerte
        int y3 = cardStartY + cardStep * 3;
        boolean h3 = insideViewport && isHover(mouseX, mouseY, startX, y3, cardW, cardH);
        drawStatCard(g, startX, y3, cardW, cardH, h3,
                Component.translatable("tenseicraft.gui.stats.card_title", "🍀 §a§l", Component.translatable("tenseicraft.stat.luck.name"), luckTotal).getString(),
                formatStatBadge(luckPerm, luckActive, luckCurios),
                Component.translatable("tenseicraft.gui.stats.luck.line1", String.format(Locale.ROOT, "%.1f", critChance), String.format(Locale.ROOT, "%.2f", critMult)).getString(),
                Component.translatable("tenseicraft.gui.stats.luck.line2", luckTotal * 3, String.format(Locale.ROOT, "%.1f", (luckTotal - 5) * 0.2)).getString());
        if (h3 && hovered == null) {
            hovered = List.of(
                    Component.translatable("tenseicraft.gui.stats.tooltip.title", "🍀 §a§l", Component.translatable("tenseicraft.stat.luck.name"), luckTotal),
                    formatBreakdownTooltip(luckPerm, luckActive, luckCurios),
                    Component.translatable("tenseicraft.gui.stats.luck.tt1", String.format(Locale.ROOT, "%.1f", critChance), String.format(Locale.ROOT, "%.2f", critMult)),
                    Component.translatable("tenseicraft.gui.stats.luck.tt2", luckTotal * 3, String.format(Locale.ROOT, "%.1f", (luckTotal - 5) * 0.2)),
                    Component.translatable("tenseicraft.gui.stats.ranged.tt", rangedStr)
            );
        }

        // Card 5: Daño adaptable
        int y4 = cardStartY + cardStep * 4;
        boolean h4 = insideViewport && isHover(mouseX, mouseY, startX, y4, cardW, cardH);
        com.pablo.tenseicraft.data.AdaptiveDamage.Type dmgType = (data != null)
                ? com.pablo.tenseicraft.data.AdaptiveDamage.typeOf(data) : com.pablo.tenseicraft.data.AdaptiveDamage.Type.MELEE;
        Component dmgTypeName = Component.translatable(dmgType.getTranslationKey());
        Component dmgStatName = Component.translatable(dmgType.getStat().getTranslationKey());
        double magicPct = (data != null) ? data.getMagicRelationSpellPowerBonus(player) * 100.0 : 0.0;
        String dmgValue = switch (dmgType) {
            case MELEE -> Component.translatable("tenseicraft.gui.stats.dmg.melee", String.format(Locale.ROOT, "%+.1f", relDmgBonus)).getString();
            case RANGED -> Component.translatable("tenseicraft.gui.stats.dmg.ranged", rangedStr).getString();
            case MAGIC -> Component.translatable("tenseicraft.gui.stats.dmg.magic", String.format(Locale.ROOT, "%+.0f", magicPct),
                    String.format(Locale.ROOT, "%.1f", spiritSwordBonus)).getString();
        };
        drawStatCard(g, startX, y4, cardW, cardH, h4,
                Component.translatable("tenseicraft.gui.stats.card_title", "⚔️ §6§l", Component.translatable("tenseicraft.stat.damage.name"), dmgTotal).getString(),
                formatStatBadge(dmgPerm, dmgActive, dmgCurios),
                Component.translatable("tenseicraft.gui.stats.dmg.line1", dmgTypeName, dmgStatName).getString(),
                dmgValue);
        if (h4 && hovered == null) {
            hovered = List.of(
                    Component.translatable("tenseicraft.gui.stats.tooltip.title", "⚔️ §6§l", Component.translatable("tenseicraft.stat.damage.name"), dmgTotal),
                    formatBreakdownTooltip(dmgPerm, dmgActive, dmgCurios),
                    Component.translatable("tenseicraft.gui.stats.dmg.tt1", dmgTypeName),
                    Component.translatable("tenseicraft.gui.stats.dmg.tt2"),
                    Component.translatable("tenseicraft.gui.stats.dmg.tt3"),
                    Component.translatable("tenseicraft.gui.stats.dmg.tt4"),
                    Component.translatable("tenseicraft.gui.stats.dmg.tt5")
            );
        }

        // Botones +1 scrolleables junto a cada tarjeta
        if (pendingPoints > 0) {
            int btnX = startX + cardW + 4;
            addDynamicStatUpgrade(g, btnX, y0 + 8, "fortitude", "§c+", pendingPoints, mouseX, mouseY, insideViewport);
            addDynamicStatUpgrade(g, btnX, y1 + 8, "dexterity", "§b+", pendingPoints, mouseX, mouseY, insideViewport);
            addDynamicStatUpgrade(g, btnX, y2 + 8, "spirit", "§d+", pendingPoints, mouseX, mouseY, insideViewport);
            addDynamicStatUpgrade(g, btnX, y3 + 8, "luck", "§a+", pendingPoints, mouseX, mouseY, insideViewport);
            addDynamicStatUpgrade(g, btnX, y4 + 8, "damage", "§6+", pendingPoints, mouseX, mouseY, insideViewport);
        }

        return hovered;
    }

    private void addDynamicStatUpgrade(GuiGraphics g, int x, int y, String statId, String label, int pending,
                                       int mouseX, int mouseY, boolean insideViewport) {
        List<Component> tt = List.of(
                Component.literal(label + "1 ").append(Component.translatable("tenseicraft.stat." + statId + ".name")),
                Component.translatable("tenseicraft.stat." + statId + ".hover"),
                Component.literal("§a").append(Component.translatable("tenseicraft.gui.stat_points_pending", pending))
        );
        drawMiniButton(g, x, y, 18, 18, label, mouseX, mouseY, insideViewport, () -> {
            if (this.minecraft != null && this.minecraft.player != null) {
                this.minecraft.player.connection.sendCommand("tenseicraft choose " + statId);
            }
        }, tt);
    }

    private void renderPowerControlSection(GuiGraphics g, int x, int y, int w, int mouseX, int mouseY, boolean insideViewport) {
        drawSectionHeader(g, x, y, w, Component.translatable("tenseicraft.gui.power.title"));

        int boxY = y + 16;
        int boxH = 100;
        g.fill(x, boxY, x + w, boxY + boxH, 0x99121626);
        g.renderOutline(x, boxY, w, boxH, 0xFF394058);

        int rowY = boxY + 6;
        drawPowerRow(g, x + 6, rowY, w - 12,
                Component.translatable("tenseicraft.gui.power.slider.total").getString(), powerOut,
                () -> { powerOut = Mth.clamp(powerOut - 0.10F, 0.05F, 1.0F); pushPowerControl(); },
                () -> { powerOut = Mth.clamp(powerOut + 0.10F, 0.05F, 1.0F); pushPowerControl(); },
                mouseX, mouseY, insideViewport);
        rowY += 18;
        drawPowerRow(g, x + 6, rowY, w - 12,
                Component.translatable("tenseicraft.gui.power.slider.move_speed").getString(), moveSpeed,
                () -> { moveSpeed = Mth.clamp(moveSpeed - 0.10F, 0.10F, 1.0F); pushPowerControl(); },
                () -> { moveSpeed = Mth.clamp(moveSpeed + 0.10F, 0.10F, 1.0F); pushPowerControl(); },
                mouseX, mouseY, insideViewport);
        rowY += 18;
        drawPowerRow(g, x + 6, rowY, w - 12,
                Component.translatable("tenseicraft.gui.power.slider.atk_speed").getString(), atkSpeed,
                () -> { atkSpeed = Mth.clamp(atkSpeed - 0.10F, 0.10F, 1.0F); pushPowerControl(); },
                () -> { atkSpeed = Mth.clamp(atkSpeed + 0.10F, 0.10F, 1.0F); pushPowerControl(); },
                mouseX, mouseY, insideViewport);
        rowY += 18;
        drawPowerRow(g, x + 6, rowY, w - 12,
                Component.translatable("tenseicraft.gui.power.slider.jump_height").getString(), jumpHeight,
                () -> { jumpHeight = Mth.clamp(jumpHeight - 0.10F, 0.00F, 1.0F); pushPowerControl(); },
                () -> { jumpHeight = Mth.clamp(jumpHeight + 0.10F, 0.00F, 1.0F); pushPowerControl(); },
                mouseX, mouseY, insideViewport);

        // Presets rápidos
        int pY = boxY + boxH - 20;
        int halfW = (w - 18) / 2;
        drawMiniButton(g, x + 6, pY, halfW, 15,
                RpgUiHelper.clip(this.font, Component.translatable("tenseicraft.gui.power.preset_max").getString(), halfW - 4),
                mouseX, mouseY, insideViewport, () -> {
                    powerOut = 1.0F; moveSpeed = 1.0F; atkSpeed = 1.0F; jumpHeight = 1.0F;
                    pushPowerControl();
                }, null);
        drawMiniButton(g, x + 12 + halfW, pY, halfW, 15,
                RpgUiHelper.clip(this.font, Component.translatable("tenseicraft.gui.power.preset_city").getString(), halfW - 4),
                mouseX, mouseY, insideViewport, () -> {
                    powerOut = 0.15F; moveSpeed = 0.55F; atkSpeed = 0.50F; jumpHeight = 0.20F;
                    pushPowerControl();
                }, null);
    }

    private void drawPowerRow(GuiGraphics g, int x, int y, int w, String label, float value,
                              Runnable onDec, Runnable onInc, int mouseX, int mouseY, boolean insideViewport) {
        int pct = Math.round(value * 100.0F);
        String left = RpgUiHelper.clip(this.font, label, w - 84);
        g.drawString(this.font, left, x, y + 3, 0xFFD8DEEE, false);

        int decX = x + w - 74;
        drawMiniButton(g, decX, y, 16, 14, "§c-", mouseX, mouseY, insideViewport, onDec, null);

        String pctStr = "§e" + pct + "%";
        int pw = this.font.width(pctStr);
        g.drawString(this.font, pctStr, decX + 18 + (36 - pw) / 2, y + 3, 0xFFFFFFFF, false);

        drawMiniButton(g, decX + 56, y, 16, 14, "§a+", mouseX, mouseY, insideViewport, onInc, null);
    }

    private void renderMilestoneBar(GuiGraphics g, PlayerRpgData data, int x, int y, int width) {
        if (data == null || !data.hasDivineBlessingUnlocked()) {
            g.drawString(this.font, RpgUiHelper.clip(this.font, Component.translatable("tenseicraft.gui.stats.milestone_locked_hint").getString(), width), x, y, 0xFFAA88FF, false);
            g.fill(x, y + 10, x + width, y + 14, 0xFF222530);
            g.renderOutline(x, y + 10, width, 4, 0xFF555555);
            g.drawString(this.font, Component.translatable("tenseicraft.gui.stats.locked"), x, y + 16, 0xFF777777, false);
            return;
        }

        if (data.isDominionUnlocked()) {
            // Nivel 90: la progresión pasa al Dominio (+1% por punto, sin techo)
            g.drawString(this.font, RpgUiHelper.clip(this.font, Component.translatable("tenseicraft.gui.stats.dominion_title", data.getDominion()).getString(), width), x, y, 0xFFFFD27A, false);
            float domProgress = Math.min(1.0f, (float) data.getDominionXp() / Math.max(1, data.getXpPerDominionPoint()));
            g.fill(x, y + 10, x + width, y + 14, 0xFF222530);
            int domFill = (int) (width * domProgress);
            if (domFill > 0) {
                g.fillGradient(x, y + 10, x + domFill, y + 14, 0xFFFFE08A, 0xFFFF9A2E);
            }
            g.renderOutline(x, y + 10, width, 4, 0xFFFFDD33);
            Component domFooter = Component.translatable("tenseicraft.gui.stats.dominion_progress",
                    data.getDominionXp(), data.getXpPerDominionPoint());
            g.drawString(this.font, RpgUiHelper.clip(this.font, domFooter.getString(), width), x, y + 16, 0xFFFFDD66, false);
            return;
        }

        if (data.isLevelCapped()) {
            // En el tope de nivel la barra muestra el progreso de Maestría (la XP sobrante ya no se pierde)
            Component title = data.isAtMilestoneCap()
                    ? Component.translatable("tenseicraft.gui.stats.milestone_cap_reached", data.getCurrentMilestoneCap())
                    : Component.translatable("tenseicraft.gui.stats.max_level_reached");
            g.drawString(this.font, title, x, y, 0xFFFFAAFF, false);

            float masteryProgress = data.isMasteryComplete() ? 1.0f
                    : Math.min(1.0f, (float) data.getMasteryXp() / MasteryPerk.XP_PER_POINT);
            g.fill(x, y + 10, x + width, y + 14, 0xFF222530);
            int fill = (int) (width * masteryProgress);
            if (fill > 0) {
                g.fillGradient(x, y + 10, x + fill, y + 14, 0xFFFF55FF, 0xFF55FFFF);
            }
            g.renderOutline(x, y + 10, width, 4, 0xFFFFDD33);

            // Alterna cada 3 s entre la pista de ascensión y el estado de Maestría
            boolean showAscendHint = data.isAtMilestoneCap() && (System.currentTimeMillis() / 3000L) % 2L == 0L;
            Component footer = showAscendHint
                    ? Component.translatable(data.needsGuildExam()
                            ? "tenseicraft.gui.stats.exam_to_ascend" : "tenseicraft.gui.stats.sleep_to_ascend")
                    : Component.translatable("tenseicraft.gui.stats.mastery_progress",
                            data.getMasteryXp(), MasteryPerk.XP_PER_POINT, data.getMasteryPoints());
            g.drawString(this.font, RpgUiHelper.clip(this.font, footer.getString(), width), x, y + 16, 0xFFFFDD66, false);
            return;
        }

        int curXp = data.getRpgXp();
        int reqXp = Math.max(1, data.getXpForNextLevel());
        float progress = Math.min(1.0f, (float) curXp / reqXp);
        int cap = data.getCurrentMilestoneCap();

        g.drawString(this.font, Component.translatable("tenseicraft.gui.stats.milestone_progress", cap, (int) (progress * 100)), x, y, 0xFFCCCCCC, false);
        int barY = y + 10;
        g.fill(x, barY, x + width, barY + 4, 0xFF222530);
        int fillWidth = (int) (width * progress);
        if (fillWidth > 0) {
            g.fillGradient(x, barY, x + fillWidth, barY + 4, 0xFF55FF55, 0xFF00AA00);
        }
        g.renderOutline(x, barY, width, 4, 0xFF555555);
        g.drawString(this.font, RpgUiHelper.clip(this.font, Component.translatable("tenseicraft.gui.stats.xp_progress", curXp, reqXp).getString(), width), x, y + 16, 0xFFAAAAAA, false);
    }

    private List<Component> renderReputationBar(GuiGraphics g, PlayerRpgData data, int x, int y, int width, int mouseX, int mouseY) {
        int score = (data != null) ? data.getReputationScore() : 0;
        ReputationTier tier = (data != null) ? data.getReputationTier() : ReputationTier.NEUTRAL;
        String scoreStr = (score > 0 ? "+" : "") + score;

        Component repName = Component.translatable(tier.getTranslationKey()).withStyle(tier.getColor());
        String labelText = Component.translatable("tenseicraft.gui.stats.moral_label", tier.getIcon(), repName).getString();
        g.drawString(this.font, RpgUiHelper.clip(this.font, labelText, width), x, y, 0xFFD4D4D4, false);

        int barY = y + 10;
        int barH = 5;
        int midX = x + (width / 2);
        g.fill(x, barY, x + width, barY + barH, 0xFF181A22);
        g.renderOutline(x, barY, width, barH, 0xFF4A4E62);
        g.vLine(midX, barY - 1, barY + barH, 0xFFFFAA00);

        float normalized = Math.min(1.0f, Math.abs(score) / 100.0f);
        int fillLen = (int) ((width / 2.0f) * normalized);
        if (score > 0 && fillLen > 0) {
            g.fillGradient(midX, barY + 1, Math.min(x + width - 1, midX + fillLen), barY + barH - 1, 0xFF55FF55, 0xFF00AA00);
        } else if (score < 0 && fillLen > 0) {
            g.fillGradient(Math.max(x + 1, midX - fillLen), barY + 1, midX, barY + barH - 1, 0xFFFF3333, 0xFFAA0000);
        }
        g.drawString(this.font, Component.translatable("tenseicraft.gui.stats.moral_score_short", scoreStr), x, barY + 7, 0xFF888888, false);

        if (mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= barY + barH + 8) {
            List<Component> tooltip = new ArrayList<>();
            tooltip.add(Component.translatable("tenseicraft.gui.reputation_tooltip_title").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            tooltip.add(Component.translatable("tenseicraft.gui.reputation_tooltip_score", scoreStr).withStyle(tier.getColor()));
            tooltip.add(Component.translatable("tenseicraft.gui.reputation_tooltip_desc." + tier.getId()).withStyle(ChatFormatting.GRAY));
            if (data != null && data.getBounty() > 0L) {
                tooltip.add(Component.translatable("tenseicraft.cmd.info.bounty",
                        WantedPosterItem.formatTencs(data.getBounty()),
                        WantedPosterItem.formatTencs(data.getBounty() / RoyalTencItem.TENC_VALUE)));
            }
            if (tier.getPriceModifier() < 0) {
                int discount = Math.round(Math.abs(tier.getPriceModifier()) * 100);
                tooltip.add(Component.translatable("tenseicraft.gui.stats.moral_discount", discount));
            } else if (tier.getPriceModifier() > 0) {
                int penalty = Math.round(tier.getPriceModifier() * 100);
                tooltip.add(Component.translatable("tenseicraft.gui.stats.moral_penalty", penalty));
            }
            return tooltip;
        }
        return null;
    }

    private String formatStatBadge(int perm, int active, int curios) {
        String curiosSuffix = curios > 0 ? " +" + curios : "";
        return Component.translatable("tenseicraft.gui.stats.card_badge_short", perm, active, curiosSuffix).getString();
    }

    private Component formatBreakdownTooltip(int perm, int active, int curios) {
        return (curios > 0)
                ? Component.translatable("tenseicraft.gui.stats.tooltip.breakdown_curios", perm, active, curios)
                : Component.translatable("tenseicraft.gui.stats.tooltip.breakdown", perm, active);
    }

    private void drawStatCard(GuiGraphics g, int x, int y, int w, int h, boolean hover,
                              String titleLeft, String badgeRight, String line1, String line2) {
        g.fill(x, y, x + w, y + h, hover ? 0xDD1C2338 : 0x90101423);
        g.renderOutline(x, y, w, h, hover ? 0xFFE5A93C : 0xFF2D334A);

        int badgeW = this.font.width(badgeRight);
        int maxTitleW = Math.max(40, w - badgeW - 14);
        g.drawString(this.font, RpgUiHelper.clip(this.font, titleLeft, maxTitleW), x + 5, y + 4, 0xFFFFFFFF, true);
        g.drawString(this.font, badgeRight, x + w - 5 - badgeW, y + 4, 0xFF888888, false);
        g.drawString(this.font, RpgUiHelper.clip(this.font, line1, w - 10), x + 5, y + 15, 0xFFCCCCCC, false);
        g.drawString(this.font, RpgUiHelper.clip(this.font, line2, w - 10), x + 5, y + 24, 0xFF99A0B8, false);
    }

    private void renderBlessingSection(GuiGraphics g, PlayerRpgData data, int x, int y, int w) {
        drawSectionHeader(g, x, y, w, Component.translatable("tenseicraft.gui.stats.tab.blessing"));
        int godY = y + 16;
        int godCardH = 92;
        g.fill(x, godY, x + w, godY + godCardH, 0x99121626);
        g.renderOutline(x, godY, w, godCardH, 0xFFD4AF37);

        if (data == null || !data.hasDivineBlessingUnlocked() || data.getPatronGod() == null) {
            g.drawString(this.font, Component.translatable("tenseicraft.gui.stats.blessing_locked_title"), x + 7, godY + 7, 0xFFFFFFFF, true);
            List<FormattedCharSequence> lines = this.font.split(Component.translatable("tenseicraft.gui.stats.blessing_locked_desc"), w - 14);
            int ly = godY + 23;
            for (FormattedCharSequence line : lines) {
                g.drawString(this.font, line, x + 7, ly, 0xFFBBBBBB, false);
                ly += 10;
            }
        } else {
            GreekGod god = data.getPatronGod();
            int affinity = data.getDivineAffinity();
            int tier = GreekGod.getBlessingTier(data.getRank());
            String roman = tier == 1 ? "I" : (tier == 2 ? "II" : "III");

            g.drawString(this.font, god.getBadge(), x + 7, godY + 6, 0xFFFFFFFF, true);
            Component affBadge = Component.translatable("tenseicraft.gui.stats.affinity_label", affinity, PlayerRpgData.MAX_DIVINE_AFFINITY);
            g.drawString(this.font, affBadge, x + w - 7 - this.font.width(affBadge), godY + 6, 0xFFFFFFFF, false);

            if (data.hasDivineGodBlessingUnlocked()) {
                g.drawString(this.font, Component.translatable("tenseicraft.gui.stats.blessing_active_header", god.getBlessingNameComponent(), roman), x + 7, godY + 18, 0xFFFFDD66, true);
                g.hLine(x + 6, x + w - 6, godY + 29, 0xFF394058);

                int textY = godY + 33;
                for (Component detail : god.getBlessingDetailsComponents(tier)) {
                    for (FormattedCharSequence line : this.font.split(Component.literal("§f").append(detail), w - 14)) {
                        if (textY > godY + godCardH - 16) break;
                        g.drawString(this.font, line, x + 7, textY, 0xFFD8DEEE, false);
                        textY += 9;
                    }
                }
                g.drawString(this.font, RpgUiHelper.clip(this.font, Component.translatable("tenseicraft.gui.stats.supreme_herald_footer").getString(), w - 14), x + 7, godY + godCardH - 12, 0xFF88EE88, false);
            } else {
                String t1Status = Component.translatable(data.hasHeraldDoublePoints()
                        ? "tenseicraft.gui.stats.milestone_100_active"
                        : "tenseicraft.gui.stats.milestone_100_locked").getString();
                g.drawString(this.font, RpgUiHelper.clip(this.font, t1Status, w - 14), x + 7, godY + 19, 0xFFFFFFFF, false);
                g.hLine(x + 6, x + w - 6, godY + 30, 0xFF394058);

                List<FormattedCharSequence> lines = this.font.split(
                        Component.translatable("tenseicraft.gui.stats.milestone_200_desc", god.getBlessingNameComponent(), god.getDisplayNameComponent()),
                        w - 14);
                int textY = godY + 35;
                for (FormattedCharSequence line : lines) {
                    if (textY > godY + godCardH - 12) break;
                    g.drawString(this.font, line, x + 7, textY, 0xFFCCCCCC, false);
                    textY += 10;
                }
            }
        }

        // Guardián Espiritual & Energía Vital
        int guardY = godY + godCardH + 6;
        int guardH = 64;
        g.fill(x, guardY, x + w, guardY + guardH, 0x99121626);
        g.renderOutline(x, guardY, w, guardH, 0xFF55A065);

        String summonKey = ModKeyMappings.SUMMON_GUARDIAN_KEY.get().getTranslatedKeyMessage().getString();
        if (data == null || !data.hasChosenGuardian()) {
            g.drawString(this.font, Component.translatable("tenseicraft.gui.stats.guardian_title"), x + 7, guardY + 7, 0xFFFFFFFF, true);
            g.drawString(this.font, Component.translatable("tenseicraft.gui.stats.guardian_unlock_hint"), x + 7, guardY + 21, 0xFFAAAAAA, false);
            g.drawString(this.font, Component.translatable("tenseicraft.gui.stats.guardian_summon_locked_hint", summonKey), x + 7, guardY + 34, 0xFF888888, false);
        } else {
            String gId = data.getChosenGuardian();
            Component gName = switch (gId) {
                case "starry" -> Component.translatable("tenseicraft.guardian.starry.full");
                case "chubby" -> Component.translatable("tenseicraft.guardian.chubby.full");
                default -> Component.translatable("tenseicraft.guardian.brambi.full");
            };
            g.drawString(this.font, RpgUiHelper.clip(this.font, Component.translatable("tenseicraft.gui.stats.guardian_named", gName).getString(), w - 14), x + 7, guardY + 6, 0xFFFFFFFF, true);
            g.drawString(this.font, Component.translatable("tenseicraft.gui.stats.guardian_controls", summonKey), x + 7, guardY + 18, 0xFFCCCCCC, false);

            int vital = data.getGuardianVitalEnergy();
            int maxVital = PlayerRpgData.MAX_GUARDIAN_VITAL_ENERGY;
            float pct = Math.min(1.0f, Math.max(0.0f, (float) vital / Math.max(1, maxVital)));

            g.drawString(this.font, Component.translatable("tenseicraft.gui.stats.vital_energy", vital, maxVital), x + 7, guardY + 30, 0xFFFFFFFF, false);
            Component dropHint = Component.translatable("tenseicraft.gui.stats.life_seeds_hint");
            g.drawString(this.font, dropHint, x + w - 7 - this.font.width(dropHint), guardY + 30, 0xFF88FF88, false);

            int barX = x + 7;
            int barY = guardY + 41;
            int barW = w - 14;
            g.fill(barX, barY, barX + barW, barY + 5, 0xFF18221A);
            int fillW = (int) (barW * pct);
            if (fillW > 0) {
                g.fillGradient(barX, barY, barX + fillW, barY + 5, 0xFF55FF88, 0xFFFFD740);
            }
            g.renderOutline(barX, barY, barW, 5, 0xFF3E6648);
            g.drawString(this.font, Component.translatable("tenseicraft.gui.stats.vital_energy_desc"), barX, guardY + 50, 0xFF888888, false);
        }
    }

    /** Equipo: solo los accesorios de Curios. Las técnicas aprendidas viven en H › Técnicas aprendidas. */
    private void renderGearSection(GuiGraphics g, Player player, int x, int y, int w) {
        drawSectionHeader(g, x, y, w, Component.translatable("tenseicraft.gui.stats.tab.gear"));
        int accY = y + 16;
        int accH = 56;
        g.fill(x, accY, x + w, accY + accH, 0x99121626);
        g.renderOutline(x, accY, w, accH, 0xFF394058);
        g.drawString(this.font, Component.translatable("tenseicraft.gui.accessories_title"), x + 7, accY + 6, 0xFFFFAA00, true);

        List<Component> equipped = new ArrayList<>();
        var curiosOpt = CuriosApi.getCuriosInventory(player);
        if (curiosOpt.isPresent()) {
            curiosOpt.get().findCurios(s -> !s.isEmpty()).forEach(res -> equipped.add(res.stack().getHoverName()));
        }

        if (equipped.isEmpty()) {
            g.drawString(this.font, Component.translatable("tenseicraft.gui.no_accessories"), x + 7, accY + 20, 0xFF888888, false);
        } else {
            int rowY = accY + 19;
            for (int i = 0; i < Math.min(3, equipped.size()); i++) {
                String itemLine = "• " + equipped.get(i).getString();
                g.drawString(this.font, RpgUiHelper.clip(this.font, itemLine, w - 14), x + 7, rowY, 0xFFFFFFFF, false);
                rowY += 11;
            }
        }
    }

    private boolean isHover(int mouseX, int mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
    }
}
