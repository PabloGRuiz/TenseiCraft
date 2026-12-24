package com.pablo.tenseicraft.client.gui;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.init.ModSounds;
import com.pablo.tenseicraft.network.IntroFinishedPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Cinemática de bienvenida: pantalla negra, frases de la Voz del Mundo que se escriben letra a letra,
 * destellos místicos y (con el pack de voz) la voz hablada. ESC la salta.
 */
public class IntroCinematicScreen extends Screen {

    private static final int LINES = 6;
    private static final long LEAD_IN_MS = 2500;
    private static final float CHARS_PER_SEC = 26.0F;
    private static final long FADE_MS = 900;
    private static final long GAP_MS = 700;
    private static final long OUTRO_MS = 2200;

    private enum Phase { LEAD_IN, TYPING, HOLD, FADE_OUT, GAP, OUTRO }

    private Phase phase = Phase.LEAD_IN;
    private long phaseStart;
    private final long openedAt;
    private int line = 0;
    private long minHoldMs;
    @Nullable private SoundInstance voice;
    private boolean finished;

    public static void open() {
        Minecraft.getInstance().setScreen(new IntroCinematicScreen());
    }

    public IntroCinematicScreen() {
        super(Component.translatable("tenseicraft.intro.title"));
        openedAt = System.currentTimeMillis();
        phaseStart = openedAt;
        com.pablo.tenseicraft.client.events.TenseiMusicClient.startIntro();
    }

    private Component text(int i) {
        return Component.translatable("tenseicraft.intro.line" + (i + 1));
    }

    private boolean isLast() {
        return line == LINES - 1;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    }

    private void enter(Phase p) {
        phase = p;
        phaseStart = System.currentTimeMillis();
    }

    private void startLine() {
        enter(Phase.TYPING);
        Minecraft mc = Minecraft.getInstance();
        mc.getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.INTRO_TEXT.get(), 1.0F, 0.6F));
        voice = null;
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "voz.intro_" + (line + 1));
        // Solo suena si hay un pack de voz con esa frase (el mod no trae sonido de respaldo para la intro)
        if (mc.getSoundManager().getSoundEvent(id) != null) {
            voice = new VoiceInstance(id);
            mc.getSoundManager().play(voice);
        }
        int chars = text(line).getString().length();
        minHoldMs = isLast() ? 3800 : Math.max(2600, (long) (chars * 55));
    }

    @Override
    public void tick() {
        super.tick();
        long now = System.currentTimeMillis();
        long t = now - phaseStart;
        switch (phase) {
            case LEAD_IN -> {
                if (t >= LEAD_IN_MS) startLine();
            }
            case TYPING -> {
                int chars = text(line).getString().length();
                if (t >= (long) (chars / CHARS_PER_SEC * 1000F)) enter(Phase.HOLD);
            }
            case HOLD -> {
                boolean speaking = voice != null && Minecraft.getInstance().getSoundManager().isActive(voice);
                if (t >= minHoldMs && !speaking) enter(isLast() ? Phase.OUTRO : Phase.FADE_OUT);
            }
            case FADE_OUT -> {
                if (t >= FADE_MS) enter(Phase.GAP);
            }
            case GAP -> {
                if (t >= GAP_MS) {
                    line++;
                    startLine();
                }
            }
            case OUTRO -> {
                if (t >= OUTRO_MS) onClose();
            }
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        long now = System.currentTimeMillis();
        long t = now - phaseStart;

        // Fondo negro; en el cierre se aclara poco a poco hacia el mundo
        float bgAlpha = phase == Phase.OUTRO ? 1.0F - Mth.clamp((t - 1000) / (float) (OUTRO_MS - 1000), 0F, 1F) : 1.0F;
        g.fill(0, 0, width, height, ((int) (bgAlpha * 255) << 24));

        if (phase != Phase.LEAD_IN && phase != Phase.GAP) {
            String full = text(line).getString();
            int shown = full.length();
            if (phase == Phase.TYPING) shown = Mth.clamp((int) (t / 1000F * CHARS_PER_SEC), 0, full.length());
            float alpha = 1.0F;
            if (phase == Phase.FADE_OUT) alpha = 1.0F - t / (float) FADE_MS;
            if (phase == Phase.OUTRO) alpha = 1.0F - Mth.clamp(t / 1000F, 0F, 1F);
            drawLine(g, full.substring(0, shown), full, alpha);
        }

        long since = now - openedAt;
        if (since > 3000 && phase != Phase.OUTRO) {
            Component hint = Component.translatable("tenseicraft.intro.skip");
            g.drawString(font, hint, width - font.width(hint) - 10, height - 16, 0x66FFFFFF, false);
        }
    }

    private void drawLine(GuiGraphics g, String shown, String full, float alpha) {
        int a = (int) (Mth.clamp(alpha, 0F, 1F) * 255);
        if (a < 8) return;
        float scale = isLast() ? 2.4F : 1.4F;
        int color = (a << 24) | (isLast() ? 0xF2D98A : 0xDDE8F0);
        int maxW = (int) (width * 0.72F / scale);
        // Cortamos el texto completo para que las líneas no salten mientras se escribe
        List<FormattedCharSequence> fullLines = font.split(Component.literal(full), maxW);
        g.pose().pushPose();
        g.pose().scale(scale, scale, 1F);
        int lineH = 11;
        int totalH = fullLines.size() * lineH;
        float cx = width / 2F / scale;
        float y = (height / 2F) / scale - totalH / 2F;
        int remaining = shown.length();
        for (FormattedCharSequence seq : fullLines) {
            String lineStr = toPlain(seq);
            int take = Math.min(remaining, lineStr.length());
            remaining -= lineStr.length();
            int lineWidth = font.width(lineStr);
            if (take > 0) {
                g.drawString(font, lineStr.substring(0, take), (int) (cx - lineWidth / 2F), (int) y, color, false);
            }
            y += lineH;
        }
        g.pose().popPose();
    }

    private static String toPlain(FormattedCharSequence seq) {
        StringBuilder sb = new StringBuilder();
        seq.accept((index, style, codePoint) -> {
            sb.appendCodePoint(codePoint);
            return true;
        });
        return sb.toString();
    }

    @Override
    public void onClose() {
        if (!finished) {
            finished = true;
            if (voice != null) Minecraft.getInstance().getSoundManager().stop(voice);
            // Si se saltó con ESC la música se apaga; si terminó sola, sigue hasta su final
            com.pablo.tenseicraft.client.events.TenseiMusicClient.introClosed(phase != Phase.OUTRO);
            PacketDistributor.sendToServer(new IntroFinishedPayload());
        }
        super.onClose();
    }

    /** La voz, sin posición (se oye igual en ambos oídos) y en el canal de Voz. */
    private static final class VoiceInstance extends net.minecraft.client.resources.sounds.AbstractSoundInstance {
        VoiceInstance(ResourceLocation id) {
            super(id, SoundSource.VOICE, SoundInstance.createUnseededRandom());
            this.relative = true;
            this.attenuation = Attenuation.NONE;
            this.volume = 1.0F;
        }
    }
}
