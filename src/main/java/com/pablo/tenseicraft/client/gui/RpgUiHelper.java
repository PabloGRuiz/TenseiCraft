package com.pablo.tenseicraft.client.gui;

import com.pablo.tenseicraft.client.ModKeyMappings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.function.Consumer;

/**
 * Utilidades compartidas de interfaz para unificar el diseño, la barra superior
 * simplificada de 5 pestañas, scrollbars y el recorte seguro de textos en TenseiCraft.
 */
public final class RpgUiHelper {

    public enum NavTab {
        PROFILE("tenseicraft.gui.nav.profile"),
        SKILLS("tenseicraft.gui.nav.skills"),
        QUESTS("tenseicraft.gui.nav.quests"),
        PARTY("tenseicraft.gui.nav.party"),
        MAP("tenseicraft.gui.nav.map"),
        SETTINGS("tenseicraft.gui.nav.settings");

        private final String translationKey;

        NavTab(String translationKey) {
            this.translationKey = translationKey;
        }

        public Component getLabelComponent() {
            return Component.translatable(translationKey);
        }

        public String getLabel() {
            return getLabelComponent().getString();
        }
    }

    private RpgUiHelper() {}

    public static void drawPanelFrame(GuiGraphics g, int leftPos, int topPos, int width, int height) {
        g.fillGradient(leftPos, topPos, leftPos + width, topPos + height, 0xF2101320, 0xF2181D2E);
        g.renderOutline(leftPos, topPos, width, height, 0xFFD4AF37);
        g.renderOutline(leftPos + 2, topPos + 2, width - 4, height - 4, 0xFF393F56);
        g.hLine(leftPos + 8, leftPos + width - 8, topPos + 26, 0xFF8C7233);
    }

    public static void drawScrollbar(GuiGraphics g, int x, int y, int trackHeight, double scrollOffset, double maxScroll) {
        if (maxScroll <= 1.0 || trackHeight <= 16) return;
        g.fill(x, y, x + 4, y + trackHeight, 0x66101320);
        g.renderOutline(x, y, 4, trackHeight, 0x884A4D60);

        double viewRatio = trackHeight / (trackHeight + maxScroll);
        int thumbH = Math.max(18, (int) Math.round(trackHeight * viewRatio));
        double progress = Mth.clamp(scrollOffset / maxScroll, 0.0, 1.0);
        int thumbY = y + (int) Math.round(progress * (trackHeight - thumbH));

        g.fill(x + 1, thumbY, x + 3, thumbY + thumbH, 0xFFD4AF37);
    }

    public static void addNavigationBar(Screen screen, Consumer<Button> addWidget,
                                        int leftPos, int topPos, int guiWidth, NavTab activeTab) {
        int startX = leftPos + 8;
        int endX = leftPos + guiWidth - 26;
        int gap = 4;

        Minecraft mc = Minecraft.getInstance();
        NavTab[] tabs = NavTab.values();
        int btnW = (endX - startX - gap * (tabs.length - 1)) / tabs.length;
        int y = topPos + 6;

        for (int i = 0; i < tabs.length; i++) {
            NavTab tab = tabs[i];
            int bx = startX + i * (btnW + gap);
            boolean isActive = (tab == activeTab);
            String prefix = isActive ? "§6§l" : "§7";
            String tabText = clip(mc.font, tab.getLabel(), Math.max(30, btnW - 6));
            Component label = Component.literal(prefix + tabText);
            String keyName = getKeyLabelForTab(tab);
            Component tooltipText = Component.translatable("tenseicraft.gui.nav.tooltip.default", tab.getLabelComponent(), keyName);

            Button btn = Button.builder(label, b -> {
                if (!isActive) {
                    openTabScreen(tab);
                }
            })
            .bounds(bx, y, btnW, 16)
            .tooltip(Tooltip.create(tooltipText))
            .build();

            btn.active = !isActive;
            addWidget.accept(btn);
        }

        Button closeBtn = Button.builder(Component.literal("§c✕"), b -> screen.onClose())
                .bounds(leftPos + guiWidth - 22, y, 16, 16)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.gui.close_esc_tooltip")))
                .build();
        addWidget.accept(closeBtn);
    }

    private static String getKeyLabelForTab(NavTab tab) {
        return switch (tab) {
            case PROFILE -> ModKeyMappings.OPEN_STATS_KEY.get().getTranslatedKeyMessage().getString();
            case SKILLS -> ModKeyMappings.OPEN_SKILLS_KEY.get().getTranslatedKeyMessage().getString();
            case QUESTS -> ModKeyMappings.OPEN_QUESTS_KEY.get().getTranslatedKeyMessage().getString();
            case PARTY -> ModKeyMappings.PARTY_KEY.get().getTranslatedKeyMessage().getString();
            case MAP -> ModKeyMappings.OPEN_WORLD_MAP_KEY.get().getTranslatedKeyMessage().getString();
            case SETTINGS -> "—";
        };
    }

    public static void openTabScreen(NavTab tab) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        switch (tab) {
            case PROFILE -> mc.setScreen(new RpgStatsScreen(null));
            case SKILLS -> mc.setScreen(new SkillTreeScreen());
            case QUESTS -> mc.setScreen(new RpgQuestsScreen(null));
            case PARTY -> mc.setScreen(new PartyScreen());
            case MAP -> mc.setScreen(new WorldMapScreen());
            case SETTINGS -> mc.setScreen(new RpgSettingsScreen());
        }
    }

    public static String clip(Font font, String text, int maxWidth) {
        if (text == null || maxWidth <= 8) return "";
        if (font.width(text) <= maxWidth) return text;
        int ellipsisW = font.width("…");
        String sub = font.plainSubstrByWidth(text, Math.max(4, maxWidth - ellipsisW));
        return sub + "…";
    }
}
