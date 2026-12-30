package com.pablo.tenseicraft.client.gui;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.events.TenseiMusicClient;
import com.pablo.tenseicraft.data.GreekGod;
import com.pablo.tenseicraft.init.ModSounds;
import com.pablo.tenseicraft.network.AstralDialogueDonePayload;
import com.pablo.tenseicraft.ui.UiCategory;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Diálogo cinemático estilo JRPG para las audiencias con los dioses en el Espacio Astral.
 * Sin desenfoque (el cosmos se ve nítido detrás), barras de cine, caja inferior con el retrato
 * del dios y texto que se escribe letra a letra. Clic / Espacio / Enter completa la línea o avanza;
 * ESC salta todo. Al cerrarse avisa al servidor para que el encuentro continúe.
 */
public class AstralDialogueScreen extends Screen {

    private static final float CHARS_PER_SEC = 42.0F;
    private static final long INPUT_DELAY_MS = 350;
    private static final long BARS_IN_MS = 450;
    private static final int PORTRAIT_TEX = 84;
    private static final int GOLD = UiCategory.MAIN.color;
    private static final int GOLD_DARK = UiCategory.MAIN.border;
    private static final int TEXT_DEFAULT = 0xFFEDE6F5;

    private final int dialogueId;
    @Nullable private final GreekGod god;
    /** Si no es un dios: el NPC que habla (su retrato está en textures/gui/portraits/&lt;id&gt;.png). */
    @Nullable private final String npcId;
    private final List<Component> pages;
    /** Opciones al final de la última página (vacío = sin opciones). */
    private final List<Component> choices;
    /** Opción elegida (-1 = ninguna: se cierra sin elegir). */
    private int chosen = -1;
    /** Opción resaltada con el teclado o el ratón. */
    private int focus = 0;
    private int choiceX, choiceW, choiceTop;
    private static final int CHOICE_H = 16;
    private final int accent;
    private final ResourceLocation portrait;
    private boolean portraitExists;

    /** Trozos de texto que caben en la caja: cada página larga se reparte en varios. */
    private final List<List<FormattedCharSequence>> chunks = new ArrayList<>();
    private int chunk = 0;
    private int chunkChars = 0;
    private long chunkStart;
    private final long openedAt;
    private boolean finished;

    // Disposición (se recalcula en init para cualquier escala de GUI)
    private int barH, boxX, boxY, boxW, boxH, pad, portraitSize, textX, textW, bodyY, maxLines;

    /** Prefijo del id para un NPC en lugar de un dios (por ejemplo {@code npc:erika}). */
    public static final String NPC_PREFIX = "npc:";
    private static final int NPC_ACCENT = 0xFFE8E8F0;

    public static void open(int dialogueId, String godId, List<Component> pages) {
        open(dialogueId, godId, pages, List.of());
    }

    public static void open(int dialogueId, String godId, List<Component> pages, List<Component> choices) {
        AstralDialogueScreen screen = godId.startsWith(NPC_PREFIX)
                ? new AstralDialogueScreen(dialogueId, null, godId.substring(NPC_PREFIX.length()), pages, choices)
                : new AstralDialogueScreen(dialogueId, GreekGod.fromId(godId), null, pages, choices);
        Minecraft.getInstance().setScreen(screen);
    }

    public AstralDialogueScreen(int dialogueId, @Nullable GreekGod god, List<Component> pages) {
        this(dialogueId, god, null, pages);
    }

    public AstralDialogueScreen(int dialogueId, @Nullable GreekGod god, @Nullable String npcId, List<Component> pages) {
        this(dialogueId, god, npcId, pages, List.of());
    }

    public AstralDialogueScreen(int dialogueId, @Nullable GreekGod god, @Nullable String npcId, List<Component> pages,
                                List<Component> choices) {
        super(Component.translatable("tenseicraft.astral_dialogue.title"));
        this.dialogueId = dialogueId;
        this.god = god;
        this.npcId = npcId;
        this.pages = pages;
        this.choices = choices != null ? choices : List.of();
        this.accent = npcId != null ? NPC_ACCENT : accentFor(god);
        this.portrait = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, npcId != null
                ? "textures/gui/portraits/" + npcId + ".png"
                : "textures/gui/portraits/god_" + (god != null ? god.getId() : "unknown") + ".png");
        this.openedAt = System.currentTimeMillis();
        if (npcId == null) TenseiMusicClient.startAstralTheme();
    }

    /** Color del dios, aclarado si es muy oscuro para que se lea sobre la caja negra. */
    private static int accentFor(@Nullable GreekGod god) {
        if (god == null || god.getColor().getColor() == null) return GOLD;
        int rgb = god.getColor().getColor();
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        float lum = (0.299F * r + 0.587F * g + 0.114F * b) / 255F;
        if (lum < 0.45F) {
            float k = 0.45F;
            r = (int) (r + (255 - r) * k);
            g = (int) (g + (255 - g) * k);
            b = (int) (b + (255 - b) * k);
        }
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Sin desenfoque ni oscurecido: el Espacio Astral se ve nítido detrás
    }

    @Override
    protected void init() {
        portraitExists = minecraft != null && minecraft.getResourceManager().getResource(portrait).isPresent();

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

        // Repartir cada página en trozos que quepan en la caja, conservando el avance actual
        int previousChunks = chunks.size();
        chunks.clear();
        for (Component page : pages) {
            List<FormattedCharSequence> lines = font.split(page, textW);
            if (lines.isEmpty()) continue;
            for (int i = 0; i < lines.size(); i += maxLines) {
                chunks.add(new ArrayList<>(lines.subList(i, Math.min(lines.size(), i + maxLines))));
            }
        }
        if (chunks.isEmpty()) return;
        if (previousChunks == 0) {
            startChunk(0, false);
        } else {
            // Cambió el tamaño de la ventana: mostramos el trozo actual completo
            chunk = Mth.clamp(chunk, 0, chunks.size() - 1);
            chunkChars = countChars(chunks.get(chunk));
            chunkStart = 0;
        }
    }

    private void startChunk(int index, boolean withSound) {
        chunk = index;
        chunkChars = countChars(chunks.get(index));
        chunkStart = System.currentTimeMillis();
        if (withSound && minecraft != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.6F, 0.25F));
        }
        if (minecraft != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.INTRO_TEXT.get(), 1.15F, 0.35F));
        }
    }

    private int shownChars() {
        if (chunkStart == 0) return chunkChars;
        long t = System.currentTimeMillis() - chunkStart;
        return Mth.clamp((int) (t / 1000F * CHARS_PER_SEC), 0, chunkChars);
    }

    private boolean typing() {
        return shownChars() < chunkChars;
    }

    @Override
    public void tick() {
        super.tick();
        if (chunks.isEmpty()) onClose();
    }

    // ------------------------------------------------------------------ Entrada

    /** Última página leída y con opciones: el jugador tiene que elegir. */
    private boolean choicesVisible() {
        return !choices.isEmpty() && !chunks.isEmpty() && chunk + 1 >= chunks.size() && !typing();
    }

    private void choose(int index) {
        if (index < 0 || index >= choices.size()) return;
        chosen = index;
        if (minecraft != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2F, 0.6F));
        }
        onClose();
    }

    private int choiceAt(double mouseX, double mouseY) {
        if (!choicesVisible() || mouseX < choiceX || mouseX > choiceX + choiceW) return -1;
        int i = (int) Math.floor((mouseY - choiceTop) / CHOICE_H);
        return (mouseY >= choiceTop && i >= 0 && i < choices.size()) ? i : -1;
    }

    private void advance() {
        if (chunks.isEmpty() || System.currentTimeMillis() - openedAt < INPUT_DELAY_MS) return;
        if (typing()) {
            chunkStart = 0; // completa la línea al instante
            return;
        }
        if (choicesVisible()) {
            choose(focus);
            return;
        }
        if (chunk + 1 < chunks.size()) {
            startChunk(chunk + 1, true);
        } else {
            if (minecraft != null) {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2F, 0.6F));
            }
            onClose();
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (choicesVisible()) {
            int i = choiceAt(mouseX, mouseY);
            if (i >= 0) choose(i);
            return true;
        }
        advance();
        return true;
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        int i = choiceAt(mouseX, mouseY);
        if (i >= 0) focus = i;
        super.mouseMoved(mouseX, mouseY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (choicesVisible()) {
            if (keyCode >= GLFW.GLFW_KEY_1 && keyCode < GLFW.GLFW_KEY_1 + choices.size()) {
                choose(keyCode - GLFW.GLFW_KEY_1);
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_UP || keyCode == GLFW.GLFW_KEY_W) {
                focus = (focus + choices.size() - 1) % choices.size();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_DOWN || keyCode == GLFW.GLFW_KEY_S) {
                focus = (focus + 1) % choices.size();
                return true;
            }
        }
        if (keyCode == GLFW.GLFW_KEY_SPACE || keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            advance();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // ------------------------------------------------------------------ Dibujo

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        long now = System.currentTimeMillis();
        float in = Mth.clamp((now - openedAt) / (float) BARS_IN_MS, 0F, 1F);
        float ease = 1F - (1F - in) * (1F - in);

        // Barras de cine
        int bar = Math.round(barH * ease);
        if (bar > 0) {
            g.fill(0, 0, width, bar, 0xF0000000);
            g.fill(0, height - bar, width, height, 0xF0000000);
            g.fill(0, bar, width, bar + 1, (accent & 0x00FFFFFF) | 0x40000000);
            g.fill(0, height - bar - 1, width, height - bar, (accent & 0x00FFFFFF) | 0x40000000);
        }
        if (in < 1F || chunks.isEmpty()) return;

        if (npcId == null) {
            Component top = Component.translatable("tenseicraft.cinematic.astral.title");
            g.drawString(font, top, (width - font.width(top)) / 2, (barH - 8) / 2, 0xFFE5C0FF, true);
        }

        renderBox(g);
        renderPortrait(g);
        renderSpeaker(g);
        renderBody(g);
        if (choicesVisible()) {
            renderChoices(g);
        } else {
            renderIndicator(g, now);
        }

        Component hint = Component.translatable(choicesVisible()
                ? "tenseicraft.astral_dialogue.choose_hint" : "tenseicraft.astral_dialogue.hint");
        int hy = height - barH + (barH - 8) / 2;
        g.drawString(font, hint, (width - font.width(hint)) / 2, hy, 0x88FFFFFF, false);
        Component skip = Component.translatable("tenseicraft.intro.skip");
        if (width - font.width(skip) - 8 > (width + font.width(hint)) / 2 + 8) {
            g.drawString(font, skip, width - font.width(skip) - 8, hy, 0x55FFFFFF, false);
        }
    }

    private void renderBox(GuiGraphics g) {
        int x1 = boxX, y1 = boxY, x2 = boxX + boxW, y2 = boxY + boxH;
        g.fillGradient(x1, y1, x2, y2, 0xEE141022, 0xF2070510);
        // Borde exterior en el color del dios y filete interior tenue
        g.renderOutline(x1 - 1, y1 - 1, boxW + 2, boxH + 2, accent);
        g.renderOutline(x1 + 1, y1 + 1, boxW - 2, boxH - 2, (accent & 0x00FFFFFF) | 0x40000000);
        // Remates dorados en las esquinas
        int c = 3;
        g.fill(x1 - 2, y1 - 2, x1 - 2 + c, y1 - 2 + c, GOLD);
        g.fill(x2 + 2 - c, y1 - 2, x2 + 2, y1 - 2 + c, GOLD);
        g.fill(x1 - 2, y2 + 2 - c, x1 - 2 + c, y2 + 2, GOLD);
        g.fill(x2 + 2 - c, y2 + 2 - c, x2 + 2, y2 + 2, GOLD);
    }

    private void renderPortrait(GuiGraphics g) {
        int px = boxX + pad + 2, py = boxY + pad;
        int s = portraitSize;
        // Marco dorado de dos filetes
        g.fill(px - 2, py - 2, px + s + 2, py + s + 2, GOLD);
        g.fill(px - 1, py - 1, px + s + 1, py + s + 1, GOLD_DARK);
        if (portraitExists) {
            g.blit(portrait, px, py, s, s, 0.0F, 0.0F, PORTRAIT_TEX, PORTRAIT_TEX, PORTRAIT_TEX, PORTRAIT_TEX);
        } else {
            // Respaldo: medallón con la inicial del dios
            g.fillGradient(px, py, px + s, py + s, (accent & 0x00FFFFFF) | 0x90000000, 0xFF0A0812);
            String initial = god != null ? god.getDisplayName().substring(0, 1)
                    : npcId != null ? npcName().getString().substring(0, 1) : "?";
            float scale = s / 21F;
            g.pose().pushPose();
            g.pose().translate(px + s / 2F, py + s / 2F, 0);
            g.pose().scale(scale, scale, 1F);
            g.drawString(font, initial, -font.width(initial) / 2, -4, accent, true);
            g.pose().popPose();
        }
    }

    private void renderSpeaker(GuiGraphics g) {
        int y = boxY + pad;
        if (npcId != null) {
            g.drawString(font, npcName().copy().withStyle(ChatFormatting.BOLD), textX, y, accent, true);
            Component title = Component.translatable("tenseicraft.astral_dialogue.npc." + npcId + ".title");
            g.drawString(font, Language.getInstance().getVisualOrder(font.substrByWidth(title, textW)),
                    textX, y + 11, 0xFFB8AFC8, false);
        } else if (god != null) {
            Component name = god.getDisplayNameComponent().withStyle(ChatFormatting.BOLD);
            g.drawString(font, name, textX, y, accent, true);
            Component title = god.getTitleComponent();
            g.drawString(font, Language.getInstance().getVisualOrder(font.substrByWidth(title, textW)),
                    textX, y + 11, 0xFFB8AFC8, false);
        }
        g.fill(textX, y + 21, textX + textW, y + 22, (accent & 0x00FFFFFF) | 0x60000000);
    }

    private Component npcName() {
        return Component.translatable("tenseicraft.astral_dialogue.npc." + npcId + ".name");
    }

    private void renderBody(GuiGraphics g) {
        int remaining = shownChars();
        int y = bodyY;
        for (FormattedCharSequence line : chunks.get(chunk)) {
            if (remaining <= 0) break;
            int take = remaining;
            remaining -= countChars(line);
            g.drawString(font, limit(line, take), textX, y, TEXT_DEFAULT, false);
            y += 10;
        }
    }

    /** Opciones apiladas sobre la caja, alineadas a su derecha (estilo JRPG). */
    private void renderChoices(GuiGraphics g) {
        int maxText = 0;
        for (int i = 0; i < choices.size(); i++) {
            maxText = Math.max(maxText, font.width((i + 1) + ". ") + font.width(choices.get(i)));
        }
        choiceW = Math.min(boxW - 20, Math.max(140, maxText + 24));
        choiceX = boxX + boxW - choiceW;
        choiceTop = boxY - 8 - choices.size() * CHOICE_H;
        g.fillGradient(choiceX - 2, choiceTop - 3, choiceX + choiceW, boxY - 5, 0xEE141022, 0xF2070510);
        g.renderOutline(choiceX - 3, choiceTop - 4, choiceW + 4, boxY - 5 - choiceTop + 5, accent);
        for (int i = 0; i < choices.size(); i++) {
            int y = choiceTop + i * CHOICE_H;
            boolean sel = i == focus;
            if (sel) {
                g.fill(choiceX, y, choiceX + choiceW - 2, y + CHOICE_H - 1, (accent & 0x00FFFFFF) | 0x38000000);
                g.drawString(font, "▶", choiceX + 3, y + 4, GOLD, true);
            }
            Component label = Component.literal((i + 1) + ". ").append(choices.get(i));
            FormattedCharSequence fitted = Language.getInstance().getVisualOrder(
                    font.substrByWidth(label, choiceW - 18));
            g.drawString(font, fitted, choiceX + 13, y + 4, sel ? 0xFFFFFFFF : 0xFFB8AFC8, sel);
        }
    }

    private void renderIndicator(GuiGraphics g, long now) {
        if (typing()) return;
        boolean visible = (now / 450) % 2 == 0;
        if (!visible) return;
        boolean last = chunk + 1 >= chunks.size();
        String mark = last ? "✦" : "▼";
        int bob = (int) ((now / 150) % 2);
        g.drawString(font, mark, boxX + boxW - pad - font.width(mark), boxY + boxH - pad - 8 + bob, GOLD, true);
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

    // ------------------------------------------------------------------ Cierre

    @Override
    public void removed() {
        // También corre si otra pantalla la reemplaza (cambio de dimensión, muerte...)
        if (!finished) {
            finished = true;
            if (npcId == null) TenseiMusicClient.stopAstralTheme();
            if (Minecraft.getInstance().getConnection() != null) {
                PacketDistributor.sendToServer(new AstralDialogueDonePayload(dialogueId, chosen));
            }
        }
        super.removed();
    }
}
