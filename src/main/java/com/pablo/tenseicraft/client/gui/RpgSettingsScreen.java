package com.pablo.tenseicraft.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Menú de Configuración RPG (accesible desde la barra superior del menú RPG).
 * Permite activar o desactivar ayudas visuales del cliente como la línea punteada guía
 * hacia el objetivo de la misión principal.
 */
public class RpgSettingsScreen extends Screen {

    private static final int GUI_WIDTH = 360;
    private static final int GUI_HEIGHT = 210;
    private static final String KEY_QUEST_TRAIL = "quest_trail_enabled";

    private static boolean loaded = false;
    private static boolean questTrailEnabled = true;

    private int leftPos;
    private int topPos;
    private Button questTrailBtn;

    public RpgSettingsScreen() {
        super(Component.translatable("tenseicraft.settings.title"));
        ensureLoaded();
    }

    public static boolean isQuestTrailEnabled() {
        ensureLoaded();
        return questTrailEnabled;
    }

    public static void setQuestTrailEnabled(boolean enabled) {
        ensureLoaded();
        questTrailEnabled = enabled;
        saveConfig();
    }

    private static Path configPath() {
        return FMLPaths.CONFIGDIR.get().resolve("tenseicraft_client.properties");
    }

    private static void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        Path path = configPath();
        if (!Files.exists(path)) return;
        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(path)) {
            props.load(in);
            String val = props.getProperty(KEY_QUEST_TRAIL);
            if (val != null) {
                questTrailEnabled = Boolean.parseBoolean(val.trim());
            }
        } catch (IOException ignored) {
        }
    }

    private static void saveConfig() {
        Path path = configPath();
        Properties props = new Properties();
        props.setProperty(KEY_QUEST_TRAIL, Boolean.toString(questTrailEnabled));
        try {
            Files.createDirectories(path.getParent());
            try (OutputStream out = Files.newOutputStream(path)) {
                props.store(out, "TenseiCraft Client RPG Settings");
            }
        } catch (IOException ignored) {
        }
    }

    @Override
    protected void init() {
        super.init();
        this.leftPos = (this.width - GUI_WIDTH) / 2;
        this.topPos = (this.height - GUI_HEIGHT) / 2;

        RpgUiHelper.addNavigationBar(this, this::addRenderableWidget, leftPos, topPos, GUI_WIDTH, RpgUiHelper.NavTab.SETTINGS);

        int rowY = topPos + 54;
        questTrailBtn = Button.builder(toggleLabel(questTrailEnabled), b -> {
            setQuestTrailEnabled(!questTrailEnabled);
            b.setMessage(toggleLabel(questTrailEnabled));
        }).bounds(leftPos + GUI_WIDTH - 104, rowY + 4, 88, 20).build();
        this.addRenderableWidget(questTrailBtn);
    }

    private static Component toggleLabel(boolean enabled) {
        return Component.translatable(enabled ? "tenseicraft.settings.on" : "tenseicraft.settings.off");
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        guiGraphics.fill(0, 0, this.width, this.height, 0xB0080A12);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g, mouseX, mouseY, partialTick);
        RpgUiHelper.drawPanelFrame(g, leftPos, topPos, GUI_WIDTH, GUI_HEIGHT);

        g.drawString(this.font, Component.translatable("tenseicraft.settings.title"),
                leftPos + 14, topPos + 34, 0xFFFFD866, true);

        // Fila 1: Guía punteada de misión principal
        int rowX = leftPos + 12;
        int rowY = topPos + 50;
        int rowW = GUI_WIDTH - 24;
        int rowH = 44;
        g.fill(rowX, rowY, rowX + rowW, rowY + rowH, 0x660B0E18);
        g.renderOutline(rowX, rowY, rowW, rowH, 0xFF3A4159);

        g.drawString(this.font, Component.translatable("tenseicraft.settings.quest_trail"),
                rowX + 8, rowY + 7, 0xFFFFFFFF, true);
        int descY = rowY + 19;
        for (var line : this.font.split(Component.translatable("tenseicraft.settings.quest_trail.desc"), rowW - 110)) {
            g.drawString(this.font, line, rowX + 8, descY, 0xFF9AA3B8, false);
            descY += 10;
        }

        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
