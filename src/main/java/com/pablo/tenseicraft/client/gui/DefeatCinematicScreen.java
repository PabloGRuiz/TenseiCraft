package com.pablo.tenseicraft.client.gui;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.cinematics.DefeatCinematicClient;
import com.pablo.tenseicraft.network.DefeatScenePayload;
import com.pablo.tenseicraft.network.DefeatScenePayload.Stage;
import com.pablo.tenseicraft.network.DefeatSceneVotePayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * Franjas de cine, subtítulos y fundidos de la cinemática conjunta de la derrota. Como pantalla, también evita que el
 * jugador se mueva o ataque. Espacio, Enter o clic: frase leída. ESC: votar por saltar la escena entera.
 */
public class DefeatCinematicScreen extends Screen {

    private static final float CHARS_PER_SEC = 42.0F;
    private static final float FADE_OUT_MS = 1100.0F;
    private static final float FADE_IN_MS = 1400.0F;
    private static final float BLINK_MS = 700.0F;
    private static final int PORTRAIT = 48;
    private static final int PORTRAIT_TEX = 84;
    private static final int GOLD = 0xFFE3B341;

    /** El texto en curso se muestra entero. */
    private int revealedLine = Integer.MIN_VALUE;
    private boolean skipVoted;

    public DefeatCinematicScreen() {
        super(Component.translatable("tenseicraft.cinematic.defeat.title"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // La escena se ve nítida detrás
    }

    // --- Entrada ---

    private void advance() {
        DefeatScenePayload s = DefeatCinematicClient.state();
        if (s == null) return;
        if (s.line() >= 0 && typing(s)) {
            revealedLine = lineKey(s);
            return;
        }
        PacketDistributor.sendToServer(new DefeatSceneVotePayload(s.scene(), s.line(), false));
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            DefeatScenePayload s = DefeatCinematicClient.state();
            if (s != null && !skipVoted) {
                skipVoted = true;
                PacketDistributor.sendToServer(new DefeatSceneVotePayload(s.scene(), s.line(), true));
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            advance();
        }
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        advance();
        return true;
    }

    private static int lineKey(DefeatScenePayload s) {
        return s.stage().ordinal() * 100 + s.line();
    }

    private int shownChars(DefeatScenePayload s) {
        return revealedLine == lineKey(s) ? Integer.MAX_VALUE
                : (int) (DefeatCinematicClient.lineMillis() / 1000.0F * CHARS_PER_SEC);
    }

    private boolean typing(DefeatScenePayload s) {
        return shownChars(s) < s.text().getString().length();
    }

    // --- Dibujo ---

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        DefeatScenePayload s = DefeatCinematicClient.state();
        if (s == null) return;
        int bar = Math.max(18, Math.round(height * 0.1F));
        if (s.stage() != Stage.GATHER) {
            g.fill(0, 0, width, bar, 0xFF000000);
            g.fill(0, height - bar, width, height, 0xFF000000);
        }
        if (s.line() >= 0) {
            renderSubtitle(g, s, height - bar - 8);
            renderHints(g, s, height - bar + (bar - 8) / 2);
        }

        int alpha = Math.round(darkness(s) * 255.0F);
        if (alpha > 0) g.fill(0, 0, width, height, alpha << 24);
        if (s.stage() == Stage.DARK) renderLater(g);
    }

    private static float darkness(DefeatScenePayload s) {
        float t = DefeatCinematicClient.stageMillis();
        return switch (s.stage()) {
            case GATHER, DARK -> Mth.clamp(t / FADE_OUT_MS, 0.0F, 1.0F);
            case DIEGO, WAKE -> 1.0F - Mth.clamp(t / FADE_IN_MS, 0.0F, 1.0F);
            case JAKE -> 1.0F - Mth.clamp(t / BLINK_MS, 0.0F, 1.0F); // un parpadeo: ya están en pie
            default -> 0.0F;
        };
    }

    private void renderLater(GuiGraphics g) {
        float t = DefeatCinematicClient.stageMillis() - FADE_OUT_MS - 400.0F;
        int alpha = Math.round(Mth.clamp(t / 900.0F, 0.0F, 1.0F) * 255.0F);
        if (alpha < 8) return;
        g.drawCenteredString(font, Component.translatable("tenseicraft.cinematic.defeat.later").withStyle(ChatFormatting.ITALIC),
                width / 2, height / 2 - 4, (alpha << 24) | 0xE8E8F0);
    }

    private void renderSubtitle(GuiGraphics g, DefeatScenePayload s, int bottom) {
        int boxW = Math.min(width - 16, 400);
        int x = (width - boxW) / 2;
        int boxH = PORTRAIT + 12;
        int y = bottom - boxH;
        g.fill(x, y, x + boxW, bottom, 0xB0080A12);
        g.renderOutline(x, y, boxW, boxH, 0x80E3B341);

        ResourceLocation portrait = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID,
                "textures/gui/portraits/" + s.npcId() + ".png");
        g.renderOutline(x + 5, y + 5, PORTRAIT + 2, PORTRAIT + 2, GOLD);
        g.blit(portrait, x + 6, y + 6, PORTRAIT, PORTRAIT, 0.0F, 0.0F, PORTRAIT_TEX, PORTRAIT_TEX, PORTRAIT_TEX, PORTRAIT_TEX);

        int tx = x + PORTRAIT + 16;
        int tw = boxW - PORTRAIT - 24;
        g.drawString(font, Component.translatable("tenseicraft.astral_dialogue.npc." + s.npcId() + ".name")
                .withStyle(ChatFormatting.BOLD), tx, y + 6, GOLD, true);
        int remaining = shownChars(s);
        int ty = y + 18;
        // El texto se reparte en líneas entero, para que las palabras no salten al escribirse
        List<FormattedText> lines = font.getSplitter().splitLines(s.text(), tw, Style.EMPTY);
        for (FormattedText full : lines) {
            if (remaining <= 0) break;
            String text = full.getString();
            int take = Math.min(remaining, text.length());
            g.drawString(font, FormattedCharSequence.forward(text.substring(0, take), Style.EMPTY), tx, ty, 0xFFF4EFE2, true);
            remaining -= text.length() + 1;
            ty += 10;
        }
    }

    private void renderHints(GuiGraphics g, DefeatScenePayload s, int y) {
        Component next = s.total() > 1
                ? Component.translatable("tenseicraft.cinematic.defeat.next_group", s.ready(), s.total())
                : Component.translatable("tenseicraft.cinematic.defeat.next");
        g.drawString(font, next, 10, y, 0xAAFFFFFF, false);
        Component skip = Component.translatable(skipVoted ? "tenseicraft.cinematic.defeat.skip_voted"
                : "tenseicraft.cinematic.defeat.skip");
        g.drawString(font, skip, width - 10 - font.width(skip), y, 0x77FFFFFF, false);
    }
}
