package com.pablo.tenseicraft.client.gui;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.ui.UiCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID, value = Dist.CLIENT)
public class RpgXpHudClientEvents {

    private static final int MAX_DISPLAY_TICKS = 90; // ~4.5 seconds
    private static final int TOP_MARGIN = 10;
    private static final int FRAME_WIDTH = 140;
    private static final int FRAME_HEIGHT = 26;
    private static int displayTicks = 0;
    private static int gainedXp = 0;
    private static int currentXp = 0;
    private static int maxXp = 100;
    private static int currentLevel = 1;
    private static boolean isAtCap = false;

    private static float visualProgress = 0.0f;
    private static float targetProgress = 0.0f;

    public static void onXpGainReceived(int amount, int curXp, int reqXp, int level, boolean atCap) {
        if (displayTicks > 0) {
            gainedXp += amount;
        } else {
            gainedXp = amount;
            float prevFraction = (reqXp > 0) ? Math.max(0.0f, (float)(curXp - amount) / (float) reqXp) : 0.0f;
            visualProgress = Math.min(1.0f, Math.max(0.0f, prevFraction));
        }

        currentXp = curXp;
        maxXp = Math.max(1, reqXp);
        currentLevel = level;
        isAtCap = atCap;
        targetProgress = isAtCap ? 1.0f : Math.min(1.0f, (float) currentXp / (float) maxXp);
        displayTicks = MAX_DISPLAY_TICKS;
    }

    /**
     * Altura ocupada por la barra de XP en la esquina superior izquierda (incluido su fundido),
     * o 0 cuando no está visible. La usa PartyHudClientEvents para desplazarse hacia abajo sin solaparse.
     */
    public static int getOccupiedBottomY() {
        Minecraft mc = Minecraft.getInstance();
        if (displayTicks <= 0 || mc.player == null || mc.options.hideGui) {
            return 0;
        }
        return TOP_MARGIN + FRAME_HEIGHT;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (displayTicks > 0) {
            displayTicks--;
            if (displayTicks == 0) {
                gainedXp = 0;
            }
        }

        // Smooth visual bar progression
        visualProgress += (targetProgress - visualProgress) * 0.18f;
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiLayerEvent.Post event) {
        if (!event.getName().equals(VanillaGuiLayers.CHAT)) {
            return;
        }

        if (displayTicks <= 0) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) {
            return;
        }

        // Alpha calculation: smooth ease-in (15 ticks) and ease-out (20 ticks)
        float alpha;
        if (displayTicks > (MAX_DISPLAY_TICKS - 15)) {
            alpha = (float) (MAX_DISPLAY_TICKS - displayTicks) / 15.0f;
        } else if (displayTicks < 20) {
            alpha = (float) displayTicks / 20.0f;
        } else {
            alpha = 1.0f;
        }
        alpha = Math.max(0.0f, Math.min(1.0f, alpha));
        if (alpha < 0.04f) {
            return;
        }

        // Esquina superior izquierda fija: la Party baja suavemente cuando esta barra está visible
        int startX = 10;
        int startY = TOP_MARGIN;

        GuiGraphics guiGraphics = event.getGuiGraphics();
        Font font = mc.font;

        int frameWidth = FRAME_WIDTH;
        int frameHeight = FRAME_HEIGHT;

        // Background box
        guiGraphics.fill(startX, startY, startX + frameWidth, startY + frameHeight, withAlpha(0xEE0E101A, alpha));

        // Border outline (UiCategory)
        int borderColor = isAtCap ? UiCategory.FACTION.color : UiCategory.MAIN.color;
        guiGraphics.renderOutline(startX, startY, frameWidth, frameHeight, withAlpha(borderColor, alpha));

        // 1. Header Row: Level + XP gained pop
        String levelTitle = isAtCap
                ? I18n.get("tenseicraft.hud.xp.level_cap", currentLevel)
                : I18n.get("tenseicraft.hud.xp.level", currentLevel);
        guiGraphics.drawString(font, Component.literal(levelTitle), startX + 4, startY + 2, withAlpha(UiCategory.MAIN.color, alpha), false);

        String gainText = "+" + gainedXp + " XP";
        int gainW = font.width(gainText);
        guiGraphics.drawString(font, Component.literal(gainText), startX + frameWidth - 4 - gainW, startY + 2, withAlpha(UiCategory.SIDE.color, alpha), false);

        // 2. Middle Row: Progress Bar Track
        int barX = startX + 4;
        int barY = startY + 12;
        int barW = frameWidth - 8;
        int barH = 3;

        guiGraphics.fill(barX, barY, barX + barW, barY + barH, withAlpha(0xFF141724, alpha));
        guiGraphics.renderOutline(barX, barY, barW, barH, withAlpha(UiCategory.SERVICE.border, alpha));

        // Progress Bar Fill
        float clampedProgress = Math.max(0.0f, Math.min(1.0f, visualProgress));
        int fillW = (int) (barW * clampedProgress);
        if (fillW > 0) {
            int barColor = isAtCap ? UiCategory.FACTION.color : (clampedProgress >= 0.75f ? UiCategory.SIDE.color : UiCategory.COMPANION.color);
            guiGraphics.fill(barX, barY, barX + fillW, barY + barH, withAlpha(barColor, alpha));
            guiGraphics.fill(barX, barY, barX + fillW, barY + 1, withAlpha(0xFFE8FFE8, alpha * 0.75f));
        }

        // 3. Bottom Row: Numerical Progression or Milestone Ascension prompt
        String bottomText = isAtCap
                ? I18n.get(needsExamClient() ? "tenseicraft.hud.xp.exam_to_ascend" : "tenseicraft.hud.xp.sleep_to_ascend")
                : String.format("%d / %d XP (%d%%)", currentXp, maxXp, (int) (clampedProgress * 100));
        int bottomW = font.width(bottomText);
        int bottomX = startX + (frameWidth - bottomW) / 2;
        guiGraphics.drawString(font, Component.literal(bottomText), bottomX, startY + 16, withAlpha(UiCategory.SERVICE.color, alpha), false);
    }

    private static boolean needsExamClient() {
        net.minecraft.client.player.LocalPlayer p = net.minecraft.client.Minecraft.getInstance().player;
        if (p == null) return false;
        com.pablo.tenseicraft.data.PlayerRpgData d = p.getData(com.pablo.tenseicraft.data.ModAttachments.PLAYER_RPG_DATA);
        return d != null && d.needsGuildExam();
    }

    private static int withAlpha(int argb, float alpha) {
        int a = (int) (((argb >> 24) & 0xFF) * alpha);
        return (a << 24) | (argb & 0x00FFFFFF);
    }
}
