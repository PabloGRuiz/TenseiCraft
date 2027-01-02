package com.pablo.tenseicraft.client.gui;

import com.pablo.tenseicraft.data.BossBestiary;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.items.WantedPosterItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Bestiario de Jefes: lista de los jefes principales con su rango, si ya los has vencido y sus recompensas exclusivas. */
public class BossChecklistScreen extends Screen {

    private static final int GUI_WIDTH = 340;
    private static final int CARD_HEIGHT = 50;
    private static final int CARD_GAP = 4;

    @Nullable
    private final Screen parentScreen;
    private int guiHeight;
    private int leftPos;
    private int topPos;
    private double scrollOffset = 0.0D;
    private double maxScroll = 0.0D;

    public BossChecklistScreen(@Nullable Screen parentScreen) {
        super(Component.translatable("tenseicraft.bestiary.title"));
        this.parentScreen = parentScreen;
    }

    @Override
    protected void init() {
        super.init();
        this.guiHeight = Math.min(300, Math.max(200, this.height - 30));
        this.leftPos = (this.width - GUI_WIDTH) / 2;
        this.topPos = (this.height - guiHeight) / 2;

        this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.bestiary.back"), b -> onClose())
                .bounds(leftPos + 10, topPos + guiHeight - 24, 90, 16).build());
        this.addRenderableWidget(Button.builder(Component.literal("§c✕"), b -> onClose())
                .bounds(leftPos + GUI_WIDTH - 22, topPos + 6, 16, 16).build());
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parentScreen != null ? this.parentScreen : new RpgStatsScreen(null));
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (maxScroll > 0.0D) {
            this.scrollOffset = Mth.clamp(this.scrollOffset - scrollY * 20.0D, 0.0D, this.maxScroll);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        PlayerRpgData data = mc.player.getData(ModAttachments.PLAYER_RPG_DATA);

        g.fill(0, 0, this.width, this.height, 0xB8080A12);
        RpgUiHelper.drawPanelFrame(g, leftPos, topPos, GUI_WIDTH, guiHeight);

        BossBestiary[] bosses = java.util.Arrays.stream(BossBestiary.values())
                .filter(b -> !b.isRetired() || (data != null && data.hasDefeatedBoss(b.getId())))
                .toArray(BossBestiary[]::new);
        int defeated = 0;
        for (BossBestiary boss : bosses) {
            if (data != null && data.hasDefeatedBoss(boss.getId())) defeated++;
        }

        g.drawString(this.font, Component.translatable("tenseicraft.bestiary.title"), leftPos + 10, topPos + 11, 0xFFFFD555, false);
        String progress = Component.translatable("tenseicraft.bestiary.progress", defeated, bosses.length).getString();
        g.drawString(this.font, progress, leftPos + GUI_WIDTH - 28 - this.font.width(progress), topPos + 11, 0xFFBBBBBB, false);

        int listX = leftPos + 10;
        int listW = GUI_WIDTH - 26;
        int listTop = topPos + 32;
        int listBottom = topPos + guiHeight - 30;
        int contentH = bosses.length * (CARD_HEIGHT + CARD_GAP) - CARD_GAP;
        this.maxScroll = Math.max(0, contentH - (listBottom - listTop));
        this.scrollOffset = Mth.clamp(this.scrollOffset, 0.0D, this.maxScroll);

        List<Component> tooltip = null;
        g.enableScissor(listX, listTop, listX + listW, listBottom);
        int y = listTop - (int) Math.round(scrollOffset);
        for (BossBestiary boss : bosses) {
            if (y + CARD_HEIGHT >= listTop && y <= listBottom) {
                boolean done = data != null && data.hasDefeatedBoss(boss.getId());
                List<Component> hovered = renderCard(g, boss, done, listX, y, listW, mouseX, mouseY,
                        mouseY >= listTop && mouseY <= listBottom);
                if (hovered != null) tooltip = hovered;
            }
            y += CARD_HEIGHT + CARD_GAP;
        }
        g.disableScissor();
        RpgUiHelper.drawScrollbar(g, leftPos + GUI_WIDTH - 13, listTop, listBottom - listTop, scrollOffset, maxScroll);

        String hint = Component.translatable("tenseicraft.bestiary.hint").getString();
        g.drawString(this.font, RpgUiHelper.clip(this.font, hint, GUI_WIDTH - 120), leftPos + 108, topPos + guiHeight - 20, 0xFF888888, false);

        super.render(g, mouseX, mouseY, partialTick);
        if (tooltip != null) {
            g.renderComponentTooltip(this.font, tooltip, mouseX, mouseY);
        }
    }

    @Nullable
    private List<Component> renderCard(GuiGraphics g, BossBestiary boss, boolean done, int x, int y, int w,
                                       int mouseX, int mouseY, boolean mouseInList) {
        g.fillGradient(x, y, x + w, y + CARD_HEIGHT, done ? 0x66203A22 : 0x55000000, done ? 0x88142416 : 0x88000000);
        g.renderOutline(x, y, w, CARD_HEIGHT, done ? 0xFF5FAF5F : 0xFF4A4D60);

        // Línea 1: nombre y estado
        String status = Component.translatable(done ? "tenseicraft.bestiary.status_defeated"
                : "tenseicraft.bestiary.status_pending").getString();
        int statusW = this.font.width(status);
        g.drawString(this.font, status, x + w - 6 - statusW, y + 5, done ? 0xFF77EE77 : 0xFF999999, false);
        String name = RpgUiHelper.clip(this.font, boss.getName().getString(), w - statusW - 18);
        g.drawString(this.font, name, x + 6, y + 5, done ? 0xFFFFD555 : 0xFFFFFFFF, false);

        // Línea 2: rango y bono de primera victoria
        String rank = Component.translatable("tenseicraft.bestiary.rank", boss.getRankText()).getString();
        g.drawString(this.font, RpgUiHelper.clip(this.font, rank, w / 2 - 8), x + 6, y + 17, 0xFFCCCCCC, false);
        String bonus = Component.translatable(done ? "tenseicraft.bestiary.bonus_claimed" : "tenseicraft.bestiary.bonus",
                WantedPosterItem.formatTencs(boss.getFirstDefeatTencs())).getString();
        int bonusW = Math.min(this.font.width(bonus), w / 2 - 8);
        g.drawString(this.font, RpgUiHelper.clip(this.font, bonus, w / 2 - 8), x + w - 6 - bonusW, y + 17,
                done ? 0xFF888888 : 0xFFFFCC44, false);

        // Línea 3: iconos de los drops exclusivos + descripción
        int iconX = x + 6;
        List<ItemStack> icons = boss.getDropIcons();
        for (ItemStack icon : icons) {
            g.renderItem(icon, iconX, y + 29);
            iconX += 17;
        }
        int textX = icons.isEmpty() ? x + 6 : iconX + 3;
        String drops = boss.getDropsText().getString();
        g.drawString(this.font, RpgUiHelper.clip(this.font, drops, x + w - 6 - textX), textX, y + 34, 0xFF9FC5E8, false);

        if (!mouseInList || mouseX < x || mouseX > x + w || mouseY < y || mouseY > y + CARD_HEIGHT) return null;
        if (mouseY >= y + 28) {
            iconX = x + 6;
            for (ItemStack icon : icons) {
                if (mouseX >= iconX && mouseX < iconX + 16) {
                    return List.of(icon.getHoverName());
                }
                iconX += 17;
            }
            if (this.font.width(drops) > x + w - 6 - textX) {
                return List.of(Component.translatable("tenseicraft.bestiary.drops_label"), boss.getDropsText());
            }
        }
        return null;
    }
}
