package com.pablo.tenseicraft.client.gui;

import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.magic.GrimoireElementHelper;
import com.pablo.tenseicraft.network.SkillTreeActionPayload;
import com.pablo.tenseicraft.skills.SendaSpells;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Selector de poderes activos para la rueda de hechizos:
 * permite activar u ocultar individualmente los hechizos del Grimorio, de la Senda y Habilidad Única
 * cuando el jugador tiene demasiados poderes equipados a la vez.
 */
public class ActivePowersScreen extends Screen {

    private record PowerRow(AbstractSpell spell, String categoryKey, int categoryColor) {}

    private static final int GUI_WIDTH = 360;
    private static final int ROW_H = 22;

    private final Screen parentScreen;
    private int guiHeight = 276;
    private int leftPos;
    private int topPos;
    private int scrollOffset = 0;
    private int maxScroll = 0;
    private List<PowerRow> rows = List.of();
    private final List<Button> rowButtons = new ArrayList<>();

    public ActivePowersScreen(Screen parentScreen) {
        super(Component.translatable("tenseicraft.gui.active_powers.title"));
        this.parentScreen = parentScreen;
    }

    @Override
    protected void init() {
        super.init();
        this.guiHeight = Math.min(312, Math.max(240, this.height - 24));
        this.leftPos = (this.width - GUI_WIDTH) / 2;
        this.topPos = (this.height - guiHeight) / 2;

        rebuildRows();
        rebuildRowButtons();
    }

    private void rebuildRows() {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null) {
            this.rows = List.of();
            return;
        }
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null) {
            this.rows = List.of();
            return;
        }

        Map<String, PowerRow> unique = new LinkedHashMap<>();
        if (data.hasCourtGrimoire()) {
            SpiritualSwordItem.BladeElement elem = GrimoireElementHelper.resolvePlayerElement(player, data);
            for (AbstractSpell sp : GrimoireElementHelper.collectAllUnlockedGrimoireSpells(data, elem)) {
                unique.putIfAbsent(sp.getSpellId(), new PowerRow(sp, "tenseicraft.gui.active_powers.cat.grimoire", 0xFFC084FC));
            }
        }
        for (AbstractSpell sp : SendaSpells.collectAllUnlockedSendaAndUniqueSpells(data)) {
            boolean isUnique = sp == SendaSpells.ABYSS_SOVEREIGN.get();
            String catKey = isUnique ? "tenseicraft.gui.active_powers.cat.unique" : "tenseicraft.gui.active_powers.cat.senda";
            int catCol = isUnique ? 0xFFF472B6 : 0xFF60A5FA;
            unique.putIfAbsent(sp.getSpellId(), new PowerRow(sp, catKey, catCol));
        }
        for (AbstractSpell sp : com.pablo.tenseicraft.magic.shadow.ShadowSummonSpells.collectUnlockedShadowSpells(data)) {
            unique.putIfAbsent(sp.getSpellId(), new PowerRow(sp, "tenseicraft.gui.active_powers.cat.unique", 0xFFB066FF));
        }

        this.rows = new ArrayList<>(unique.values());
        int listH = guiHeight - 76;
        int contentH = this.rows.size() * ROW_H;
        this.maxScroll = Math.max(0, contentH - listH);
        this.scrollOffset = Mth.clamp(this.scrollOffset, 0, this.maxScroll);
    }

    private void rebuildRowButtons() {
        clearWidgets();
        rowButtons.clear();

        int bottomY = topPos + guiHeight - 24;
        addRenderableWidget(Button.builder(Component.translatable("tenseicraft.gui.active_powers.enable_all"), b -> {
            PacketDistributor.sendToServer(new SkillTreeActionPayload("enable_all_powers"));
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) {
                PlayerRpgData d = mc.player.getData(ModAttachments.PLAYER_RPG_DATA);
                if (d != null) d.clearDisabledWheelSpells();
            }
            rebuildRowButtons();
        }).bounds(leftPos + 10, bottomY, 108, 17).build());

        // "Mejorar Hechizos" se abre directamente desde el árbol (H), junto a este botón.

        addRenderableWidget(Button.builder(Component.translatable("tenseicraft.gui.back_btn"), b -> {
            if (this.minecraft != null) {
                this.minecraft.setScreen(this.parentScreen);
            }
        }).bounds(leftPos + GUI_WIDTH - 80, bottomY, 70, 17).build());

        int listTop = topPos + 42;
        int listBottom = topPos + guiHeight - 32;
        Minecraft mc = Minecraft.getInstance();
        PlayerRpgData data = mc.player != null ? mc.player.getData(ModAttachments.PLAYER_RPG_DATA) : null;

        for (int i = 0; i < rows.size(); i++) {
            PowerRow row = rows.get(i);
            int y = listTop + i * ROW_H - scrollOffset;
            if (y < listTop - 2 || y + ROW_H > listBottom + 2) continue;

            String spellId = row.spell().getSpellId();
            boolean active = data == null || !data.isWheelSpellDisabled(spellId);
            Component label = active
                    ? Component.translatable("tenseicraft.gui.active_powers.on").withStyle(ChatFormatting.GREEN)
                    : Component.translatable("tenseicraft.gui.active_powers.off").withStyle(ChatFormatting.GRAY);

            Button btn = Button.builder(label, b -> {
                PacketDistributor.sendToServer(new SkillTreeActionPayload("toggle_power:" + spellId));
                if (data != null) data.toggleWheelSpell(spellId);
                rebuildRowButtons();
            }).bounds(leftPos + GUI_WIDTH - 86, y + 2, 72, 17).build();
            rowButtons.add(addRenderableWidget(btn));
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (maxScroll > 0) {
            int next = Mth.clamp(scrollOffset - (int) Math.round(scrollY * ROW_H), 0, maxScroll);
            if (next != scrollOffset) {
                scrollOffset = next;
                rebuildRowButtons();
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // Evita el blur de 1.21.1 sobre el panel personalizado al llamar a super.render()
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Fondo oscuro semitransparente sin desenfoque
        g.fill(0, 0, this.width, this.height, 0xA8080912);

        // Panel principal oscuro con marco dorado
        g.fill(leftPos, topPos, leftPos + GUI_WIDTH, topPos + guiHeight, 0xF013101D);
        g.renderOutline(leftPos, topPos, GUI_WIDTH, guiHeight, 0xFFD4AF37);

        g.drawCenteredString(this.font, this.title.copy().withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                leftPos + GUI_WIDTH / 2, topPos + 10, 0xFFFFFFFF);
        g.drawCenteredString(this.font, Component.translatable("tenseicraft.gui.active_powers.subtitle")
                .withStyle(ChatFormatting.GRAY), leftPos + GUI_WIDTH / 2, topPos + 23, 0xFFAAAAAA);

        int listTop = topPos + 42;
        int listBottom = topPos + guiHeight - 32;
        g.fill(leftPos + 8, listTop - 2, leftPos + GUI_WIDTH - 8, listBottom + 2, 0x880B0912);
        g.renderOutline(leftPos + 8, listTop - 2, GUI_WIDTH - 16, listBottom - listTop + 4, 0xFF3E3552);

        if (rows.isEmpty()) {
            g.drawCenteredString(this.font, Component.translatable("tenseicraft.gui.active_powers.empty")
                    .withStyle(ChatFormatting.GRAY), leftPos + GUI_WIDTH / 2, (listTop + listBottom) / 2 - 4, 0xFFAAAAAA);
        } else {
            Minecraft mc = Minecraft.getInstance();
            PlayerRpgData data = mc.player != null ? mc.player.getData(ModAttachments.PLAYER_RPG_DATA) : null;
            for (int i = 0; i < rows.size(); i++) {
                PowerRow row = rows.get(i);
                int y = listTop + i * ROW_H - scrollOffset;
                if (y < listTop - 2 || y + ROW_H > listBottom + 2) continue;

                boolean active = data == null || !data.isWheelSpellDisabled(row.spell().getSpellId());
                int bg = (i % 2 == 0) ? 0x44221C33 : 0x22161224;
                g.fill(leftPos + 10, y, leftPos + GUI_WIDTH - 10, y + ROW_H - 1, bg);

                Component cat = Component.literal("[" + Component.translatable(row.categoryKey()).getString() + "] ");
                int catW = this.font.width(cat);
                g.drawString(this.font, cat, leftPos + 16, y + 6, row.categoryColor(), false);

                Component name = Component.translatable(row.spell().getComponentId());
                int nameColor = active ? 0xFFF3F0FF : 0xFF777288;
                g.drawString(this.font, RpgUiHelper.clip(this.font, name.getString(), GUI_WIDTH - 118 - catW),
                        leftPos + 16 + catW, y + 6, nameColor, false);
            }
        }

        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
