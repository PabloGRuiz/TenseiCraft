package com.pablo.tenseicraft.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.network.FinishDivineAbyssTalkPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.Locale;

/**
 * Pantalla interactiva de Audiencia Divina en el Espacio Astral (Acto 3, ascenso a Rango A).
 * Muestra el portrait 84x84 del Dios del jugador y permite elegir libremente preguntas sobre
 * el origen de los dioses, su bendición y qué es el Abismo antes de recibir la Gracia del Portal.
 */
public class DivineLoreDialogueScreen extends Screen {

    private static final int GUI_W = 408;
    private static final int GUI_H = 248;

    private final String godId;
    private final ResourceLocation portraitLoc;

    private int leftPos;
    private int topPos;
    private String currentTextKey = "tenseicraft.divine_talk.intro";
    private boolean askedAbyss = false;
    private boolean confirmedFinish = false;
    private int textScroll = 0;

    private Button originBtn;
    private Button blessingBtn;
    private Button abyssBtn;
    private Button finishBtn;

    public DivineLoreDialogueScreen(String godId) {
        super(Component.translatable("tenseicraft.divine_talk.title"));
        String safe = (godId == null || godId.isEmpty()) ? "zeus" : godId.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "");
        this.godId = safe;
        this.portraitLoc = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/gui/portraits/god_" + safe + ".png");
    }

    @Override
    protected void init() {
        super.init();
        this.leftPos = (this.width - GUI_W) / 2;
        this.topPos = (this.height - GUI_H) / 2;

        int bx = leftPos + 118;
        int bw = GUI_W - 130;
        int row1Y = topPos + 146;
        int row2Y = topPos + 170;
        int row3Y = topPos + 194;
        int row4Y = topPos + 218;

        originBtn = Button.builder(Component.translatable("tenseicraft.divine_talk.opt.origin"), b -> {
            currentTextKey = "tenseicraft.divine_talk.ans.origin";
            textScroll = 0;
        }).bounds(bx, row1Y, bw, 20).build();
        this.addRenderableWidget(originBtn);

        blessingBtn = Button.builder(Component.translatable("tenseicraft.divine_talk.opt.blessing"), b -> {
            currentTextKey = "tenseicraft.divine_talk.ans.blessing";
            textScroll = 0;
        }).bounds(bx, row2Y, bw, 20).build();
        this.addRenderableWidget(blessingBtn);

        abyssBtn = Button.builder(Component.translatable("tenseicraft.divine_talk.opt.abyss"), b -> {
            currentTextKey = "tenseicraft.divine_talk.ans.abyss";
            askedAbyss = true;
            textScroll = 0;
            updateButtons();
        }).bounds(bx, row3Y, bw, 20).build();
        this.addRenderableWidget(abyssBtn);

        finishBtn = Button.builder(Component.translatable("tenseicraft.divine_talk.opt.finish"), b -> {
            if (!confirmedFinish) {
                confirmedFinish = true;
                currentTextKey = "tenseicraft.divine_talk.ans.finish";
                textScroll = 0;
                updateButtons();
            } else {
                PacketDistributor.sendToServer(new FinishDivineAbyssTalkPayload());
                this.onClose();
            }
        }).bounds(bx, row4Y, bw, 20).build();
        this.addRenderableWidget(finishBtn);

        updateButtons();
    }

    private void updateButtons() {
        finishBtn.visible = askedAbyss;
        if (confirmedFinish) {
            originBtn.active = false;
            blessingBtn.active = false;
            abyssBtn.active = false;
        }
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return askedAbyss;
    }

    @Override
    public void onClose() {
        if (askedAbyss && !confirmedFinish) {
            PacketDistributor.sendToServer(new FinishDivineAbyssTalkPayload());
        }
        super.onClose();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int boxX = leftPos + 118;
        int boxY = topPos + 42;
        int boxW = GUI_W - 130;
        int boxH = 98;
        if (mouseX >= boxX && mouseX <= boxX + boxW && mouseY >= boxY && mouseY <= boxY + boxH) {
            textScroll = Math.max(0, textScroll - (int) Math.signum(scrollY));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        guiGraphics.fillGradient(0, 0, this.width, this.height, 0xD8050610, 0xE80D0A1E);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g, mouseX, mouseY, partialTick);

        // Marco divino dorado
        g.fillGradient(leftPos, topPos, leftPos + GUI_W, topPos + GUI_H, 0xF40B0D18, 0xF8151226);
        g.renderOutline(leftPos, topPos, GUI_W, GUI_H, 0xFFD4AF37);
        g.renderOutline(leftPos + 2, topPos + 2, GUI_W - 4, GUI_H - 4, 0xFF4B3D6B);

        // Portrait 84x84 del Dios
        int px = leftPos + 16;
        int py = topPos + 20;
        int pSize = 88;
        g.fillGradient(px, py, px + pSize, py + pSize, 0xFF0A0B14, 0xFF141024);
        if (Minecraft.getInstance().getResourceManager().getResource(portraitLoc).isPresent()) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            g.blit(portraitLoc, px + 2, py + 2, 84, 84, 0.0F, 0.0F, 84, 84, 84, 84);
            RenderSystem.disableBlend();
        }
        g.renderOutline(px, py, pSize, pSize, 0xFFD4AF37);

        // Nombre y título del Dios debajo del portrait
        Component godName = Component.translatable("tenseicraft.god." + godId + ".name");
        Component godTitle = Component.translatable("tenseicraft.god." + godId + ".title");
        g.drawCenteredString(this.font, godName.copy().withStyle(s -> s.withBold(true)), px + pSize / 2, py + pSize + 8, 0xFFFFE078);
        int ty = py + pSize + 22;
        for (FormattedCharSequence line : this.font.split(godTitle, pSize + 6)) {
            g.drawCenteredString(this.font, line, px + pSize / 2, ty, 0xFFB5A8D4);
            ty += 10;
        }

        // Cabecera derecha
        int rx = leftPos + 118;
        int rw = GUI_W - 130;
        g.drawString(this.font, Component.translatable("tenseicraft.divine_talk.title").copy().withStyle(s -> s.withBold(true)),
                rx, topPos + 14, 0xFFFFD866, true);
        g.hLine(rx, rx + rw, topPos + 28, 0xFF6B538F);

        // Caja de texto narrativo con scroll
        int boxY = topPos + 36;
        int boxH = 102;
        g.fillGradient(rx, boxY, rx + rw, boxY + boxH, 0xCC070912, 0xCC111326);
        g.renderOutline(rx, boxY, rw, boxH, 0xFF494366);

        List<FormattedCharSequence> lines = this.font.split(Component.translatable(currentTextKey), rw - 16);
        int maxVisible = 8;
        int maxScroll = Math.max(0, lines.size() - maxVisible);
        textScroll = Mth.clamp(textScroll, 0, maxScroll);

        int ly = boxY + 8;
        for (int i = textScroll; i < Math.min(lines.size(), textScroll + maxVisible); i++) {
            g.drawString(this.font, lines.get(i), rx + 8, ly, 0xFFECEBF5, false);
            ly += 11;
        }
        if (maxScroll > 0) {
            int trackX = rx + rw - 6;
            int trackH = boxH - 12;
            int thumbH = Math.max(14, trackH * maxVisible / lines.size());
            int thumbY = boxY + 6 + (trackH - thumbH) * textScroll / maxScroll;
            g.fill(trackX, boxY + 6, trackX + 3, boxY + boxH - 6, 0x44FFFFFF);
            g.fill(trackX, thumbY, trackX + 3, thumbY + thumbH, 0xFFD4AF37);
        }

        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
