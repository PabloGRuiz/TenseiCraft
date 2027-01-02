package com.pablo.tenseicraft.client.gui.dialogue;

import com.pablo.tenseicraft.init.ModSounds;
import com.pablo.tenseicraft.ui.UiCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Caja de diálogo JRPG común a todas las conversaciones (dioses, historia y NPCs): barras de cine, retrato, texto que se
 * escribe letra a letra y opciones numeradas apiladas encima.
 * <p>
 * No es una pantalla: cada {@code Screen} tiene la suya, le pasa la entrada y le dice quién habla, el texto y las
 * opciones. Así todas se ven y se manejan igual en cualquier escala de interfaz.
 */
public final class DialogueBox {

    /**
     * Opción de diálogo.
     *
     * @param help    explicación que aparece al lado mientras está resaltada (null = ninguna)
     * @param enabled false = gris, no se puede elegir; {@code help} debería decir por qué
     */
    public record Option(Component label, @Nullable Component help, boolean enabled, Runnable action) {
        public Option(Component label, Runnable action) {
            this(label, null, true, action);
        }
    }

    /** Dibuja el retrato dentro del marco. */
    @FunctionalInterface
    public interface Portrait {
        void render(GuiGraphics g, int x, int y, int size, int mouseX, int mouseY);
    }

    public static final int GOLD = UiCategory.MAIN.color;
    private static final int GOLD_DARK = UiCategory.MAIN.border;
    private static final int TEXT_DEFAULT = 0xFFEDE6F5;
    private static final int TEXT_MUTED = 0xFFB8AFC8;
    private static final int TEXT_DISABLED = 0xFF6F687C;
    private static final int PORTRAIT_TEX = 84;
    private static final int ROW_H = 16;
    /** Opciones por página, sin contar «Más…» ni la fila fija del final. */
    private static final int MAX_OPTIONS = 6;
    private static final long INPUT_DELAY_MS = 350;

    private final Font font;
    private final int accent;
    private final float charsPerSec;
    private final long barsInMs;
    private final Portrait portrait;
    private Component name = Component.empty();
    private Component title = Component.empty();
    @Nullable private Component status;
    /** Se llama al pasar de la última página cuando no hay opciones. */
    private Runnable onFinish = () -> { };

    private List<Component> pages = List.of();
    /** Trozos de texto que caben en la caja: cada página larga se reparte en varios. */
    private final List<List<FormattedCharSequence>> chunks = new ArrayList<>();
    private int chunk;
    private int chunkChars;
    /** 0 = trozo mostrado completo. */
    private long chunkStart;
    private final long openedAt = System.currentTimeMillis();

    private List<Option> options = List.of();
    @Nullable private Option footer;
    private int optionPage;
    private final List<Option> rows = new ArrayList<>();
    private int focus;
    private int helpScroll;

    // Disposición (se recalcula en layout para cualquier escala de interfaz)
    private int width, height, barH, boxX, boxY, boxW, boxH, pad, portraitSize, textX, textW, bodyY, maxLines;
    private int choiceX, choiceW, choiceTop;

    public DialogueBox(int accent, float charsPerSec, long barsInMs, Portrait portrait) {
        this.font = Minecraft.getInstance().font;
        this.accent = accent;
        this.charsPerSec = charsPerSec;
        this.barsInMs = barsInMs;
        this.portrait = portrait;
    }

    // ------------------------------------------------------------------ Contenido

    public void setSpeaker(Component name, Component title, @Nullable Component status) {
        this.name = name;
        this.title = title;
        this.status = status;
    }

    public void setOnFinish(Runnable onFinish) {
        this.onFinish = onFinish;
    }

    /** Cambia el texto y empieza a escribirlo desde el principio. */
    public void setPages(List<Component> newPages) {
        pages = newPages;
        if (width == 0) return; // aún sin disposición: layout() lo arranca
        splitPages();
        if (!chunks.isEmpty()) startChunk(0, false);
    }

    /**
     * Cambia las opciones. {@code footer} es la fila fija del final (Volver, Despedirse) y se ve en todas las páginas.
     *
     * @param keepPosition true al refrescar el mismo menú: conserva la página y la opción resaltada
     */
    public void setOptions(List<Option> newOptions, @Nullable Option newFooter, boolean keepPosition) {
        options = newOptions;
        footer = newFooter;
        if (!keepPosition) {
            optionPage = 0;
            focus = 0;
            helpScroll = 0;
        }
        rebuildRows();
    }

    private void rebuildRows() {
        rows.clear();
        int fixed = footer != null ? 1 : 0;
        int fit = Math.max(4, (boxY - 10 - barH) / ROW_H);
        int capacity = Math.min(MAX_OPTIONS + fixed, fit);
        if (options.size() + fixed <= capacity) {
            optionPage = 0;
            rows.addAll(options);
        } else {
            int perPage = Math.max(1, capacity - fixed - 1);
            int pageCount = (options.size() + perPage - 1) / perPage;
            optionPage = Math.floorMod(optionPage, pageCount);
            int from = optionPage * perPage;
            rows.addAll(options.subList(from, Math.min(options.size(), from + perPage)));
            rows.add(new Option(Component.translatable("tenseicraft.dialogue.more", optionPage + 1, pageCount), () -> {
                optionPage++;
                focus = 0;
                helpScroll = 0;
                rebuildRows();
            }));
        }
        if (footer != null) rows.add(footer);
        focus = rows.isEmpty() ? 0 : Mth.clamp(focus, 0, rows.size() - 1);
    }

    /** Recalcula la disposición; conviene llamarlo en cada {@code init()}. Conserva el avance de la conversación. */
    public void layout(int screenW, int screenH) {
        boolean first = width == 0;
        width = screenW;
        height = screenH;
        barH = Math.max(14, Math.round(height * 0.08F));
        pad = height < 250 ? 6 : 8;
        portraitSize = height < 250 ? 64 : PORTRAIT_TEX;
        boxW = Math.min(width - 16, 440);
        boxH = portraitSize + pad * 2;
        boxX = (width - boxW) / 2;
        boxY = height - barH - 4 - boxH;
        textX = boxX + pad + portraitSize + 4 + 10;
        textW = boxX + boxW - pad - 6 - textX;
        bodyY = boxY + pad + 24;
        maxLines = Math.max(1, (boxY + boxH - pad - 4 - bodyY) / 10);

        splitPages();
        rebuildRows();
        if (chunks.isEmpty()) return;
        if (first) {
            startChunk(0, false);
        } else {
            // Cambió el tamaño de la ventana o volvimos de otra pantalla: el trozo actual se ve completo
            chunk = Mth.clamp(chunk, 0, chunks.size() - 1);
            chunkChars = countChars(chunks.get(chunk));
            chunkStart = 0;
        }
    }

    private void splitPages() {
        chunks.clear();
        for (Component page : pages) {
            List<FormattedCharSequence> lines = font.split(page, textW);
            for (int i = 0; i < lines.size(); i += maxLines) {
                chunks.add(new ArrayList<>(lines.subList(i, Math.min(lines.size(), i + maxLines))));
            }
        }
        // Sin texto pero con opciones (un NPC que no saluda): una página vacía para que se puedan elegir
        if (chunks.isEmpty() && !rowsEmpty()) chunks.add(List.of());
    }

    private boolean rowsEmpty() {
        return options.isEmpty() && footer == null;
    }

    public boolean isEmpty() {
        return chunks.isEmpty();
    }

    private void startChunk(int index, boolean withClick) {
        chunk = index;
        chunkChars = countChars(chunks.get(index));
        chunkStart = System.currentTimeMillis();
        if (withClick) play(SoundEvents.UI_BUTTON_CLICK.value(), 1.6F, 0.25F);
        play(ModSounds.INTRO_TEXT.get(), 1.15F, 0.35F);
    }

    private int shownChars() {
        if (chunkStart == 0) return chunkChars;
        long t = System.currentTimeMillis() - chunkStart;
        return Mth.clamp((int) (t / 1000F * charsPerSec), 0, chunkChars);
    }

    private boolean typing() {
        return shownChars() < chunkChars;
    }

    /** Última página leída y con opciones: toca elegir. */
    public boolean optionsVisible() {
        return !rows.isEmpty() && !chunks.isEmpty() && chunk + 1 >= chunks.size() && !typing();
    }

    // ------------------------------------------------------------------ Entrada

    private void activate(int index) {
        if (index < 0 || index >= rows.size()) return;
        Option option = rows.get(index);
        focus = index;
        if (!option.enabled()) {
            play(SoundEvents.DISPENSER_FAIL, 1.4F, 0.35F);
            return;
        }
        play(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2F, 0.6F);
        option.action().run();
    }

    private void advance() {
        if (chunks.isEmpty() || System.currentTimeMillis() - openedAt < INPUT_DELAY_MS) return;
        if (typing()) {
            chunkStart = 0; // completa la línea al instante
        } else if (optionsVisible()) {
            activate(focus);
        } else if (chunk + 1 < chunks.size()) {
            startChunk(chunk + 1, true);
        } else {
            play(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2F, 0.6F);
            onFinish.run();
        }
    }

    private int rowAt(double mouseX, double mouseY) {
        if (!optionsVisible() || mouseX < choiceX || mouseX > choiceX + choiceW || mouseY < choiceTop) return -1;
        int i = (int) Math.floor((mouseY - choiceTop) / ROW_H);
        return i < rows.size() ? i : -1;
    }

    private void setFocus(int index) {
        if (index != focus) helpScroll = 0;
        focus = index;
    }

    public boolean mouseClicked(double mouseX, double mouseY) {
        if (optionsVisible()) {
            activate(rowAt(mouseX, mouseY));
        } else {
            advance();
        }
        return true;
    }

    public void mouseMoved(double mouseX, double mouseY) {
        int i = rowAt(mouseX, mouseY);
        if (i >= 0) setFocus(i);
    }

    public boolean mouseScrolled(double scrollY) {
        if (!optionsVisible() || scrollY == 0) return false;
        helpScroll = Math.max(0, helpScroll - (int) Math.signum(scrollY)); // el máximo se ajusta al dibujar
        return true;
    }

    public boolean keyPressed(int keyCode) {
        if (optionsVisible()) {
            if (keyCode >= GLFW.GLFW_KEY_1 && keyCode <= GLFW.GLFW_KEY_9 && keyCode - GLFW.GLFW_KEY_1 < rows.size()) {
                activate(keyCode - GLFW.GLFW_KEY_1);
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_UP || keyCode == GLFW.GLFW_KEY_W) {
                setFocus((focus + rows.size() - 1) % rows.size());
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_DOWN || keyCode == GLFW.GLFW_KEY_S) {
                setFocus((focus + 1) % rows.size());
                return true;
            }
        }
        if (keyCode == GLFW.GLFW_KEY_SPACE || keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            advance();
            return true;
        }
        return false;
    }

    private static void play(SoundEvent sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    // ------------------------------------------------------------------ Dibujo

    /**
     * @param topTitle texto de la barra superior (null = ninguno)
     * @param escHint  texto de la tecla ESC, abajo a la derecha (null = ninguno)
     */
    public void render(GuiGraphics g, int mouseX, int mouseY, @Nullable Component topTitle, @Nullable Component escHint) {
        long now = System.currentTimeMillis();
        float in = Mth.clamp((now - openedAt) / (float) barsInMs, 0F, 1F);
        int bar = Math.round(barH * (1F - (1F - in) * (1F - in)));
        if (bar > 0) {
            g.fill(0, 0, width, bar, 0xF0000000);
            g.fill(0, height - bar, width, height, 0xF0000000);
            g.fill(0, bar, width, bar + 1, tint(0x40));
            g.fill(0, height - bar - 1, width, height - bar, tint(0x40));
        }
        if (in < 1F || chunks.isEmpty()) return;

        if (topTitle != null) {
            g.drawString(font, topTitle, (width - font.width(topTitle)) / 2, (barH - 8) / 2, 0xFFE5C0FF, true);
        }
        renderFrame(g, boxX, boxY, boxW, boxH);
        renderPortrait(g, mouseX, mouseY);
        renderSpeaker(g);
        renderBody(g);
        boolean choosing = optionsVisible();
        if (choosing) {
            renderOptions(g);
        } else {
            renderIndicator(g, now);
        }

        Component hint = choosing ? Component.translatable("tenseicraft.astral_dialogue.choose_hint", rows.size())
                : Component.translatable("tenseicraft.astral_dialogue.hint");
        int hy = height - barH + (barH - 8) / 2;
        g.drawString(font, hint, (width - font.width(hint)) / 2, hy, 0x88FFFFFF, false);
        if (escHint != null && width - font.width(escHint) - 8 > (width + font.width(hint)) / 2 + 8) {
            g.drawString(font, escHint, width - font.width(escHint) - 8, hy, 0x55FFFFFF, false);
        }
    }

    private int tint(int alpha) {
        return (accent & 0x00FFFFFF) | (alpha << 24);
    }

    private void renderFrame(GuiGraphics g, int x, int y, int w, int h) {
        int x2 = x + w, y2 = y + h;
        g.fillGradient(x, y, x2, y2, 0xEE141022, 0xF2070510);
        // Borde exterior en el color de quien habla y filete interior tenue
        g.renderOutline(x - 1, y - 1, w + 2, h + 2, accent);
        g.renderOutline(x + 1, y + 1, w - 2, h - 2, tint(0x40));
        // Remates dorados en las esquinas
        int c = 3;
        g.fill(x - 2, y - 2, x - 2 + c, y - 2 + c, GOLD);
        g.fill(x2 + 2 - c, y - 2, x2 + 2, y - 2 + c, GOLD);
        g.fill(x - 2, y2 + 2 - c, x - 2 + c, y2 + 2, GOLD);
        g.fill(x2 + 2 - c, y2 + 2 - c, x2 + 2, y2 + 2, GOLD);
    }

    private void renderPortrait(GuiGraphics g, int mouseX, int mouseY) {
        int px = boxX + pad + 2, py = boxY + pad;
        int s = portraitSize;
        g.fill(px - 2, py - 2, px + s + 2, py + s + 2, GOLD);
        g.fill(px - 1, py - 1, px + s + 1, py + s + 1, GOLD_DARK);
        g.fillGradient(px, py, px + s, py + s, 0xFF0B0D14, 0xFF141024);
        portrait.render(g, px, py, s, mouseX, mouseY);
    }

    /** Retrato de textura, con un medallón con la inicial si el archivo no existe. */
    public static Portrait texture(ResourceLocation texture, String fallbackName, int accent) {
        boolean exists = Minecraft.getInstance().getResourceManager().getResource(texture).isPresent();
        return (g, x, y, s, mouseX, mouseY) -> {
            if (exists) {
                g.blit(texture, x, y, s, s, 0.0F, 0.0F, PORTRAIT_TEX, PORTRAIT_TEX, PORTRAIT_TEX, PORTRAIT_TEX);
                return;
            }
            Font font = Minecraft.getInstance().font;
            g.fillGradient(x, y, x + s, y + s, (accent & 0x00FFFFFF) | 0x90000000, 0xFF0A0812);
            String initial = fallbackName.isEmpty() ? "?" : fallbackName.substring(0, 1);
            float scale = s / 21F;
            g.pose().pushPose();
            g.pose().translate(x + s / 2F, y + s / 2F, 0);
            g.pose().scale(scale, scale, 1F);
            g.drawString(font, initial, -font.width(initial) / 2, -4, accent, true);
            g.pose().popPose();
        };
    }

    private void renderSpeaker(GuiGraphics g) {
        int y = boxY + pad;
        int nameW = textW;
        if (status != null) {
            int w = Math.min(font.width(status), textW * 3 / 5);
            drawFitted(g, status, textX + textW - w, y, w, 0xFFFFFFFF, false);
            nameW -= w + 6;
        }
        drawFitted(g, name, textX, y, nameW, accent, true);
        drawFitted(g, title, textX, y + 11, textW, TEXT_MUTED, false);
        g.fill(textX, y + 21, textX + textW, y + 22, tint(0x60));
    }

    private void renderBody(GuiGraphics g) {
        int remaining = shownChars();
        int y = bodyY;
        for (FormattedCharSequence line : chunks.get(chunk)) {
            if (remaining <= 0) break;
            g.drawString(font, limit(line, remaining), textX, y, TEXT_DEFAULT, false);
            remaining -= countChars(line);
            y += 10;
        }
    }

    /** Opciones apiladas sobre la caja, a la derecha, con la explicación de la resaltada a su izquierda. */
    private void renderOptions(GuiGraphics g) {
        int maxText = 0;
        boolean anyHelp = false;
        for (Option option : rows) {
            maxText = Math.max(maxText, font.width("0. ") + font.width(option.label()));
            anyHelp |= option.help() != null;
        }
        choiceW = Mth.clamp(maxText + 24, 140, anyHelp ? boxW * 11 / 20 : boxW - 20);
        choiceX = boxX + boxW - choiceW;
        choiceTop = boxY - 8 - rows.size() * ROW_H;
        renderPanel(g, choiceX - 2, choiceTop - 3, boxX + boxW, boxY - 5);
        for (int i = 0; i < rows.size(); i++) {
            Option option = rows.get(i);
            int y = choiceTop + i * ROW_H;
            boolean sel = i == focus;
            if (sel) {
                g.fill(choiceX, y, choiceX + choiceW - 2, y + ROW_H - 1, tint(option.enabled() ? 0x38 : 0x18));
                g.drawString(font, "▶", choiceX + 3, y + 4, option.enabled() ? GOLD : TEXT_DISABLED, true);
            }
            int color = !option.enabled() ? TEXT_DISABLED : sel ? 0xFFFFFFFF : TEXT_MUTED;
            drawFitted(g, Component.literal((i + 1) + ". ").append(option.label()),
                    choiceX + 13, y + 4, choiceW - 18, color, sel && option.enabled());
        }
        Component help = rows.get(focus).help();
        if (help != null) renderHelp(g, help);
    }

    private void renderHelp(GuiGraphics g, Component help) {
        int w = choiceX - 8 - boxX;
        if (w < 80) return;
        List<FormattedCharSequence> lines = font.split(help, w - 12);
        int fit = Math.max(1, (boxY - 5 - 4 - 8) / 10);
        int shown = Math.min(fit, lines.size());
        helpScroll = Mth.clamp(helpScroll, 0, lines.size() - shown);
        int top = boxY - 5 - shown * 10 - 7;
        renderPanel(g, boxX, top, boxX + w, boxY - 5);
        for (int i = 0; i < shown; i++) {
            g.drawString(font, lines.get(helpScroll + i), boxX + 6, top + 4 + i * 10, 0xFFD8D0E4, false);
        }
        if (helpScroll + shown < lines.size()) {
            g.drawString(font, "▼", boxX + w - 10, boxY - 16, GOLD, true);
        }
    }

    private void renderPanel(GuiGraphics g, int x1, int y1, int x2, int y2) {
        g.fillGradient(x1, y1, x2, y2, 0xF0141022, 0xF2070510);
        g.renderOutline(x1 - 1, y1 - 1, x2 - x1 + 2, y2 - y1 + 2, accent);
    }

    private void renderIndicator(GuiGraphics g, long now) {
        if (typing() || (now / 450) % 2 != 0) return;
        String mark = chunk + 1 >= chunks.size() ? "✦" : "▼";
        int bob = (int) ((now / 150) % 2);
        g.drawString(font, mark, boxX + boxW - pad - font.width(mark), boxY + boxH - pad - 8 + bob, GOLD, true);
    }

    /** Encoge el texto para que quepa (hasta el 60 %); si aún sobra, lo recorta. */
    private void drawFitted(GuiGraphics g, Component text, int x, int y, int avail, int color, boolean shadow) {
        int w = font.width(text);
        if (avail <= 0) return;
        if (w <= avail) {
            g.drawString(font, text, x, y, color, shadow);
            return;
        }
        float scale = Math.max(0.6F, avail / (float) w);
        g.enableScissor(x, y - 2, x + avail, y + 11);
        g.pose().pushPose();
        g.pose().translate(x, y + (1.0F - scale) * 4.0F, 0.0F);
        g.pose().scale(scale, scale, 1.0F);
        g.drawString(font, text, 0, 0, color, shadow);
        g.pose().popPose();
        g.disableScissor();
    }

    private static int countChars(List<FormattedCharSequence> lines) {
        int n = 0;
        for (FormattedCharSequence l : lines) n += countChars(l);
        return n;
    }

    private static int countChars(FormattedCharSequence seq) {
        int[] n = {0};
        seq.accept((index, style, codePoint) -> {
            n[0]++;
            return true;
        });
        return n[0];
    }

    /** Solo los primeros {@code max} caracteres, conservando colores y estilos. */
    private static FormattedCharSequence limit(FormattedCharSequence seq, int max) {
        return sink -> {
            int[] n = {0};
            return seq.accept((index, style, codePoint) -> n[0]++ < max && sink.accept(index, style, codePoint));
        };
    }
}
