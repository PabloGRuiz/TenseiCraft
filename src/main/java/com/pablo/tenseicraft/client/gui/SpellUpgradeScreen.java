package com.pablo.tenseicraft.client.gui;

import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.magic.SpellUpgradeHelper;
import com.pablo.tenseicraft.network.SkillTreeActionPayload;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * Mejorador de Hechizos nativos de Iron's Spells 'n Spellbooks estilo God of War:
 * mantén presionado el botón de Infusión para canalizar Polvo Arcano del inventario
 * y llenar progresivamente la barra hasta subir de nivel el hechizo seleccionado.
 */
public class SpellUpgradeScreen extends Screen {

    private static final int GUI_WIDTH = 390;
    private static final int GUI_HEIGHT = 264;
    private static final int LIST_W = 166;
    private static final int ROW_H = 26;

    private final Screen parentScreen;
    private int leftPos;
    private int topPos;

    private List<AbstractSpell> spells = new ArrayList<>();
    private int selectedIndex = 0;
    private int scrollOffset = 0;
    private int maxScroll = 0;

    // Estado de canalización continua estilo God of War
    private boolean holdingChannel = false;
    private int channelTickCounter = 0;
    private int animTicks = 0;
    private int levelUpFlashTicks = 0;
    private int lastKnownLevel = -1;

    // Rectángulo del botón "Mantener para Canalizar"
    private int holdBtnX, holdBtnY, holdBtnW, holdBtnH;

    public SpellUpgradeScreen(Screen parentScreen) {
        super(Component.translatable("tenseicraft.gui.spell_upgrade.title"));
        this.parentScreen = parentScreen;
    }

    @Override
    protected void init() {
        super.init();
        this.leftPos = (this.width - GUI_WIDTH) / 2;
        this.topPos = (this.height - GUI_HEIGHT) / 2;

        int rightX = leftPos + LIST_W + 16;
        int rightW = GUI_WIDTH - LIST_W - 26;
        this.holdBtnW = rightW - 16;
        this.holdBtnH = 28;
        this.holdBtnX = rightX + 8;
        this.holdBtnY = topPos + GUI_HEIGHT - 64;

        refreshSpells();

        addRenderableWidget(Button.builder(Component.translatable("tenseicraft.gui.back_btn"), b -> {
            this.holdingChannel = false;
            if (this.minecraft != null) {
                this.minecraft.setScreen(this.parentScreen);
            }
        }).bounds(leftPos + GUI_WIDTH - 80, topPos + GUI_HEIGHT - 26, 70, 18).build());
    }

    private void refreshSpells() {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null) {
            spells = List.of();
            return;
        }
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        spells = SpellUpgradeHelper.collectUpgradeableSpells(player, data);
        if (selectedIndex >= spells.size()) {
            selectedIndex = Math.max(0, spells.size() - 1);
        }
        int listH = GUI_HEIGHT - 68;
        maxScroll = Math.max(0, spells.size() * ROW_H - listH);
        scrollOffset = Mth.clamp(scrollOffset, 0, maxScroll);
    }

    private AbstractSpell getSelectedSpell() {
        if (spells.isEmpty() || selectedIndex < 0 || selectedIndex >= spells.size()) return null;
        return spells.get(selectedIndex);
    }

    @Override
    public void tick() {
        super.tick();
        animTicks++;
        if (levelUpFlashTicks > 0) levelUpFlashTicks--;

        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null) {
            holdingChannel = false;
            return;
        }
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        AbstractSpell selected = getSelectedSpell();
        if (data == null || selected == null) {
            holdingChannel = false;
            return;
        }

        int currentLevel = Math.max(1, data.getUnlockedGrimoireSpells().getOrDefault(selected.getSpellId(), 1));
        if (lastKnownLevel > 0 && currentLevel > lastKnownLevel) {
            levelUpFlashTicks = 24;
        }
        lastKnownLevel = currentLevel;

        if (!holdingChannel) {
            channelTickCounter = 0;
            return;
        }

        boolean canUpgrade = currentLevel < selected.getMaxLevel()
                && (player.getAbilities().instabuild || SpellUpgradeHelper.countArcaneEssence(player) > 0);
        if (!canUpgrade) {
            holdingChannel = false;
            return;
        }

        channelTickCounter++;
        // Canaliza 1 Polvo Arcano cada 2 ticks (10 por segundo) mientras se mantiene presionado
        if (channelTickCounter % 2 == 1) {
            PacketDistributor.sendToServer(new SkillTreeActionPayload("upgrade_spell:" + selected.getSpellId()));
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            // 1. Clic sobre la lista izquierda de hechizos
            int listX = leftPos + 10;
            int listTop = topPos + 38;
            int listBottom = topPos + GUI_HEIGHT - 30;
            if (mouseX >= listX && mouseX <= listX + LIST_W && mouseY >= listTop && mouseY <= listBottom) {
                int idx = (int) ((mouseY - listTop + scrollOffset) / ROW_H);
                if (idx >= 0 && idx < spells.size()) {
                    selectedIndex = idx;
                    lastKnownLevel = -1;
                    holdingChannel = false;
                    return true;
                }
            }

            // 2. Mantener presionado sobre el botón de Infusión Arcana
            if (isOverHoldButton(mouseX, mouseY)) {
                AbstractSpell sel = getSelectedSpell();
                Minecraft mc = Minecraft.getInstance();
                Player player = mc.player;
                PlayerRpgData data = player != null ? player.getData(ModAttachments.PLAYER_RPG_DATA) : null;
                if (sel != null && player != null && data != null) {
                    int lvl = Math.max(1, data.getUnlockedGrimoireSpells().getOrDefault(sel.getSpellId(), 1));
                    boolean hasFuel = player.getAbilities().instabuild || SpellUpgradeHelper.countArcaneEssence(player) > 0;
                    if (lvl < sel.getMaxLevel() && hasFuel) {
                        holdingChannel = true;
                        channelTickCounter = 0;
                        // Primer pulso inmediato al hacer clic
                        PacketDistributor.sendToServer(new SkillTreeActionPayload("upgrade_spell:" + sel.getSpellId()));
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && holdingChannel) {
            holdingChannel = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (maxScroll > 0 && mouseX <= leftPos + LIST_W + 14) {
            scrollOffset = Mth.clamp(scrollOffset - (int) Math.round(scrollY * ROW_H), 0, maxScroll);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private boolean isOverHoldButton(double mouseX, double mouseY) {
        return mouseX >= holdBtnX && mouseX <= holdBtnX + holdBtnW
                && mouseY >= holdBtnY && mouseY <= holdBtnY + holdBtnH;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // Evita el blur de 1.21.1 sobre el panel personalizado
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (holdingChannel && !isOverHoldButton(mouseX, mouseY)) {
            holdingChannel = false;
        }

        graphics.fill(0, 0, this.width, this.height, 0xB8090710);

        // Marco principal arcano
        graphics.fill(leftPos - 2, topPos - 2, leftPos + GUI_WIDTH + 2, topPos + GUI_HEIGHT + 2, 0xFF3E2A6E);
        graphics.fill(leftPos, topPos, leftPos + GUI_WIDTH, topPos + GUI_HEIGHT, 0xF2120E1E);
        graphics.renderOutline(leftPos, topPos, GUI_WIDTH, GUI_HEIGHT, 0xFFD4AF37);

        // Título y subtítulo
        graphics.drawCenteredString(this.font, this.title, leftPos + GUI_WIDTH / 2, topPos + 10, 0xFFF5D76E);
        graphics.drawCenteredString(this.font,
                Component.translatable("tenseicraft.gui.spell_upgrade.subtitle"),
                leftPos + GUI_WIDTH / 2, topPos + 23, 0xFFA5B4FC);

        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        PlayerRpgData data = player != null ? player.getData(ModAttachments.PLAYER_RPG_DATA) : null;

        // Panel izquierdo: lista de hechizos ISB
        int listX = leftPos + 10;
        int listTop = topPos + 38;
        int listBottom = topPos + GUI_HEIGHT - 30;
        graphics.fill(listX, listTop, listX + LIST_W, listBottom, 0xCC0A0814);
        graphics.renderOutline(listX, listTop, LIST_W, listBottom - listTop, 0xFF4C3575);

        graphics.enableScissor(listX + 1, listTop + 1, listX + LIST_W - 1, listBottom - 1);
        if (spells.isEmpty()) {
            graphics.drawWordWrap(this.font,
                    Component.translatable("tenseicraft.gui.spell_upgrade.empty"),
                    listX + 8, listTop + 14, LIST_W - 16, 0xFF9CA3AF);
        } else {
            for (int i = 0; i < spells.size(); i++) {
                AbstractSpell sp = spells.get(i);
                int y = listTop + i * ROW_H - scrollOffset;
                if (y + ROW_H < listTop || y > listBottom) continue;

                boolean sel = (i == selectedIndex);
                boolean hov = mouseX >= listX && mouseX <= listX + LIST_W && mouseY >= y && mouseY < y + ROW_H;
                int bg = sel ? 0xDD3B2366 : (hov ? 0xAA24173D : (i % 2 == 0 ? 0x66161126 : 0x44100C1C));
                graphics.fill(listX + 2, y + 1, listX + LIST_W - 2, y + ROW_H - 1, bg);
                if (sel) {
                    graphics.renderOutline(listX + 2, y + 1, LIST_W - 4, ROW_H - 2, 0xFFF4D03F);
                }

                graphics.blit(sp.getSpellIconResource(), listX + 5, y + 5, 0, 0, 16, 16, 16, 16);
                String name = sp.getDisplayName(player).getString();
                if (this.font.width(name) > LIST_W - 64) {
                    name = this.font.plainSubstrByWidth(name, LIST_W - 68) + "…";
                }
                graphics.drawString(this.font, name, listX + 25, y + 5, sel ? 0xFFFFFFFF : 0xFFE2E8F0, false);

                int lvl = data != null ? Math.max(1, data.getUnlockedGrimoireSpells().getOrDefault(sp.getSpellId(), 1)) : 1;
                boolean maxed = lvl >= sp.getMaxLevel();
                String lvlTxt = maxed ? "MAX" : ("Nv." + lvl + "/" + sp.getMaxLevel());
                int lvlCol = maxed ? 0xFFFACC15 : 0xFF38BDF8;
                graphics.drawString(this.font, lvlTxt, listX + 25, y + 15, lvlCol, false);
            }
        }
        graphics.disableScissor();

        // Panel derecho: Altar de Canalización estilo God of War
        int rightX = leftPos + LIST_W + 16;
        int rightW = GUI_WIDTH - LIST_W - 26;
        graphics.fill(rightX, listTop, rightX + rightW, listBottom, 0xCC0C0918);
        int rightBorder = levelUpFlashTicks > 0 ? 0xFFFDE047 : (holdingChannel ? 0xFF38BDF8 : 0xFF4C3575);
        graphics.renderOutline(rightX, listTop, rightW, listBottom - listTop, rightBorder);

        AbstractSpell sel = getSelectedSpell();
        if (sel != null && data != null && player != null) {
            int lvl = Math.max(1, data.getUnlockedGrimoireSpells().getOrDefault(sel.getSpellId(), 1));
            int maxLvl = sel.getMaxLevel();
            boolean maxed = lvl >= maxLvl;
            int cost = SpellUpgradeHelper.getEssenceCostForNextLevel(sel, lvl);
            int prog = maxed ? cost : Mth.clamp(data.getSpellUpgradeProgress(sel.getSpellId()), 0, cost);
            float pct = maxed ? 1.0F : ((float) prog / (float) Math.max(1, cost));
            int essenceCount = SpellUpgradeHelper.countArcaneEssence(player);

            // Cabecera del hechizo seleccionado
            int iconX = rightX + 12;
            int iconY = listTop + 12;
            graphics.fill(iconX - 2, iconY - 2, iconX + 34, iconY + 34, 0xFF1E1436);
            graphics.renderOutline(iconX - 2, iconY - 2, 36, 36, maxed ? 0xFFFACC15 : 0xFF9333EA);
            graphics.blit(sel.getSpellIconResource(), iconX, iconY, 0, 0, 32, 32, 32, 32);

            graphics.drawString(this.font, sel.getDisplayName(player), iconX + 42, iconY + 4, 0xFFFFFFFF, true);
            Component lvlLine = maxed
                    ? Component.translatable("tenseicraft.gui.spell_upgrade.max_level", maxLvl).withStyle(ChatFormatting.GOLD)
                    : Component.translatable("tenseicraft.gui.spell_upgrade.level_arrow", lvl, lvl + 1, maxLvl).withStyle(ChatFormatting.AQUA);
            graphics.drawString(this.font, lvlLine, iconX + 42, iconY + 18, 0xFFFFFFFF, false);

            // Inventario de Polvo Arcano
            int fuelY = listTop + 58;
            ItemStack essenceIcon = new ItemStack(SpellUpgradeHelper.getArcaneEssenceItem());
            graphics.renderItem(essenceIcon, rightX + 12, fuelY - 2);
            Component fuelLabel = Component.translatable("tenseicraft.gui.spell_upgrade.essence_owned", essenceCount);
            int fuelCol = (essenceCount > 0 || player.getAbilities().instabuild) ? 0xFF67E8F9 : 0xFFF87171;
            graphics.drawString(this.font, fuelLabel, rightX + 34, fuelY + 3, fuelCol, false);

            // Barra de Infusión estilo God of War
            int barX = rightX + 12;
            int barY = listTop + 88;
            int barW = rightW - 24;
            int barH = 20;

            graphics.fill(barX - 1, barY - 1, barX + barW + 1, barY + barH + 1, 0xFF2E1E54);
            graphics.fill(barX, barY, barX + barW, barY + barH, 0xFF090612);

            int fillW = (int) Math.round(barW * pct);
            if (fillW > 0) {
                int cLeft = maxed ? 0xFFD97706 : (holdingChannel ? 0xFF06B6D4 : 0xFF6D28D9);
                int cRight = maxed ? 0xFFFDE047 : (holdingChannel ? 0xFFC084FC : 0xFF38BDF8);
                graphics.fillGradient(barX, barY, barX + fillW, barY + barH, cLeft, cRight);
                // Brillo superior
                graphics.fill(barX, barY + 1, barX + fillW, barY + 4, 0x55FFFFFF);
            }

            // Orbes / chispas volando hacia la barra mientras se mantiene presionado
            if (holdingChannel && !maxed) {
                for (int k = 0; k < 5; k++) {
                    float t = ((animTicks * 0.14F + k * 0.2F) % 1.0F);
                    int ox = (int) Mth.lerp(t, rightX + 20, barX + Math.max(6, fillW));
                    int oy = (int) Mth.lerp(t, fuelY + 6, barY + barH / 2) + (int) (Math.sin(t * Math.PI * 2 + k) * 4);
                    graphics.fill(ox - 1, oy - 1, ox + 2, oy + 2, 0xFF67E8F9);
                    graphics.fill(ox, oy, ox + 1, oy + 1, 0xFFFFFFFF);
                }
            }

            graphics.renderOutline(barX, barY, barW, barH, holdingChannel ? 0xFF67E8F9 : 0xFF8B5CF6);
            String barTxt = maxed
                    ? Component.translatable("tenseicraft.gui.spell_upgrade.maxed_short").getString()
                    : (prog + " / " + cost);
            graphics.drawCenteredString(this.font, barTxt, barX + barW / 2, barY + 6, 0xFFFFFFFF);

            // Mensaje de flash al subir de nivel
            if (levelUpFlashTicks > 0) {
                graphics.drawCenteredString(this.font,
                        Component.translatable("tenseicraft.gui.spell_upgrade.level_up"),
                        rightX + rightW / 2, barY + barH + 8, 0xFFFDE047);
            } else if (!maxed) {
                graphics.drawCenteredString(this.font,
                        Component.translatable("tenseicraft.gui.spell_upgrade.hint_hold"),
                        rightX + rightW / 2, barY + barH + 8, 0xFF94A3B8);
            }

            // Botón grande "MANTENER PARA CANALIZAR"
            boolean canHold = !maxed && (essenceCount > 0 || player.getAbilities().instabuild);
            boolean hovHold = isOverHoldButton(mouseX, mouseY);
            int btnTopCol = !canHold ? 0xFF1F2937 : (holdingChannel ? 0xFF0E7490 : (hovHold ? 0xFF5B21B6 : 0xFF3B1A78));
            int btnBotCol = !canHold ? 0xFF111827 : (holdingChannel ? 0xFF4C1D95 : (hovHold ? 0xFF3B0764 : 0xFF1E103D));
            graphics.fillGradient(holdBtnX, holdBtnY, holdBtnX + holdBtnW, holdBtnY + holdBtnH, btnTopCol, btnBotCol);
            int btnBorder = !canHold ? 0xFF4B5563 : (holdingChannel ? 0xFF67E8F9 : 0xFFD4AF37);
            graphics.renderOutline(holdBtnX, holdBtnY, holdBtnW, holdBtnH, btnBorder);

            Component btnLabel;
            if (maxed) {
                btnLabel = Component.translatable("tenseicraft.gui.spell_upgrade.btn_max");
            } else if (!canHold) {
                btnLabel = Component.translatable("tenseicraft.gui.spell_upgrade.btn_no_essence");
            } else if (holdingChannel) {
                btnLabel = Component.translatable("tenseicraft.gui.spell_upgrade.btn_channeling");
            } else {
                btnLabel = Component.translatable("tenseicraft.gui.spell_upgrade.btn_hold");
            }
            graphics.drawCenteredString(this.font, btnLabel,
                    holdBtnX + holdBtnW / 2, holdBtnY + (holdBtnH - 8) / 2,
                    canHold ? 0xFFFFFFFF : 0xFF9CA3AF);
        }

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
