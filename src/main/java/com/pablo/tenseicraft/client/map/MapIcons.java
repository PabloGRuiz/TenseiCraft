package com.pablo.tenseicraft.client.map;

import com.pablo.tenseicraft.entities.AdventurerNpcEntity;
import com.pablo.tenseicraft.entities.AlchemistNpcEntity;
import com.pablo.tenseicraft.entities.AliceNpcEntity;
import com.pablo.tenseicraft.entities.CourtMageEntity;
import com.pablo.tenseicraft.entities.ElderWizardNpcEntity;
import com.pablo.tenseicraft.entities.GuildMasterNpcEntity;
import com.pablo.tenseicraft.entities.MeguNpcEntity;
import com.pablo.tenseicraft.entities.MiraiCaptainNpcEntity;
import com.pablo.tenseicraft.entities.RedfoxEntity;
import com.pablo.tenseicraft.entities.ReimuNpcEntity;
import com.pablo.tenseicraft.entities.SpiritualReaperEntity;
import com.pablo.tenseicraft.entities.TownswomanNpcEntity;
import com.pablo.tenseicraft.entities.WindMasterNpcEntity;
import com.pablo.tenseicraft.entities.WorldTravelerNpcEntity;
import com.pablo.tenseicraft.ui.UiCategory;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.AbstractVillager;

/**
 * Iconografía compartida del minimapa y del Mapa del Mundo, unificada bajo {@link UiCategory}:
 * - Misiones: MAIN (dorado), FACTION (morado), SIDE (verde)
 * - Servicios de ciudad: SERVICE (gris), distinguidos únicamente por forma
 * - Compañeros y Party: COMPANION (celeste)
 * - Peligro (Jefes, Gates, Invasiones, Hostiles): DANGER (rojo), cada uno con su forma
 */
public final class MapIcons {

    private MapIcons() {}

    /** Tipos de objetivo (forma del marcador; el color proviene de UiCategory). */
    public enum MarkerKind {
        /** Cartas / paquetes de entrega: sobre con solapa en V. */
        DELIVERY(UiCategory.SIDE),
        /** Objetivo genérico de misión: diana. */
        QUEST(UiCategory.SIDE),
        /** Portales (Gates): anillo de peligro (rojo DANGER, nunca violeta). */
        GATE(UiCategory.DANGER),
        /** Encargos y eventos divinos: sol/estrella. */
        DIVINE(UiCategory.MAIN);

        public final UiCategory defaultCategory;
        public final int color;
        public final int border;

        MarkerKind(UiCategory defaultCategory) {
            this.defaultCategory = defaultCategory;
            this.color = defaultCategory.color;
            this.border = defaultCategory.border;
        }
    }

    /** Iconos de NPCs con nombre propio o roles de ciudad: servicios en SERVICE (gris) distinguidos por forma. */
    public enum NpcIcon {
        GUILD_MASTER(UiCategory.SERVICE),   // escudo
        BLACKSMITH(UiCategory.SERVICE),     // yunque
        ALICE(UiCategory.SERVICE),          // estrella
        WIZARD(UiCategory.SERVICE),         // sombrero puntiagudo
        MERCHANT(UiCategory.SERVICE),       // moneda
        REDFOX(UiCategory.SERVICE),         // silueta kitsune / orejas de zorro
        SHRINE(UiCategory.SERVICE),         // rombo
        WIND(UiCategory.SERVICE),           // chevron / ala
        TRAVELER(UiCategory.SERVICE),       // brújula / cruz
        GUARD(UiCategory.SERVICE),          // cuadradito
        CITIZEN(UiCategory.SERVICE),        // punto pequeño
        COMPANION(UiCategory.COMPANION);    // cuadrado celeste (contratados)

        public final UiCategory category;
        public final int color;
        public final int border;

        NpcIcon(UiCategory category) {
            this.category = category;
            this.color = category.color;
            this.border = category.border;
        }

        public boolean isImportant() {
            return this != GUARD && this != CITIZEN && this != COMPANION;
        }
    }

    public static NpcIcon classify(Entity e) {
        if (e instanceof GuildMasterNpcEntity) return NpcIcon.GUILD_MASTER;
        if (e instanceof MeguNpcEntity) return NpcIcon.BLACKSMITH;
        if (e instanceof AliceNpcEntity) return NpcIcon.ALICE;
        if (e instanceof ElderWizardNpcEntity) return NpcIcon.WIZARD;
        if (e instanceof AlchemistNpcEntity) return NpcIcon.MERCHANT;
        if (e instanceof RedfoxEntity) return NpcIcon.REDFOX;
        if (e instanceof ReimuNpcEntity) return NpcIcon.SHRINE;
        if (e instanceof WindMasterNpcEntity) return NpcIcon.WIND;
        if (e instanceof WorldTravelerNpcEntity) return NpcIcon.TRAVELER;
        if (e instanceof AdventurerNpcEntity adv && adv.isHired()) return NpcIcon.COMPANION;
        if (e instanceof SpiritualReaperEntity || e instanceof CourtMageEntity
                || e instanceof MiraiCaptainNpcEntity || e instanceof AdventurerNpcEntity) return NpcIcon.GUARD;
        if (e instanceof AbstractVillager || e instanceof TownswomanNpcEntity) return NpcIcon.CITIZEN;
        return null;
    }

    /** 0..1 latido suave para marcadores animados. */
    public static float pulse(long periodMs) {
        long now = Util.getMillis();
        return 0.5F + 0.5F * Mth.sin((now % periodMs) / (float) periodMs * Mth.TWO_PI);
    }

    // ------------------------------------------------------------------------------------------
    // NPCs con misión activa (3 colores de UiCategory: MAIN / FACTION / SIDE)
    // ------------------------------------------------------------------------------------------

    public static void drawQuestNpc(GuiGraphics g,
                                    com.pablo.tenseicraft.client.renderer.NpcExclamationRenderer.QuestCategory category,
                                    boolean turnInReady, int cx, int cy, int scale) {
        float p = pulse(1100L);
        int c = category.color;
        int b = category.border;

        int haloR = 2 * scale + 2 + Math.round(p * scale);
        int haloA = (int) (0x48 + 0x60 * (1.0F - p));
        ring(g, cx, cy, haloR, (haloA << 24) | (c & 0xFFFFFF));

        int r = 2 * scale + 2;
        diamond(g, cx, cy, r, c, b);

        int ink = 0xFF140E1A;
        if (!turnInReady) {
            g.fill(cx, cy - scale - 1, cx + 1, cy + 1, ink);
            g.fill(cx, cy + scale + 1, cx + 1, cy + scale + 2, ink);
        } else {
            g.fill(cx - 1, cy - scale - 1, cx + 2, cy - scale, ink);
            g.fill(cx + 1, cy - scale, cx + 2, cy, ink);
            g.fill(cx, cy, cx + 1, cy + 1, ink);
            g.fill(cx, cy + scale + 1, cx + 1, cy + scale + 2, ink);
        }
    }

    // ------------------------------------------------------------------------------------------
    // NPCs de servicio (SERVICE gris, diferenciados solo por forma) y Compañeros (COMPANION)
    // ------------------------------------------------------------------------------------------

    public static void drawNpc(GuiGraphics g, NpcIcon icon, int cx, int cy, int scale) {
        int c = icon.color;
        int b = icon.border;
        int s = Math.max(1, scale);

        switch (icon) {
            case COMPANION -> {
                square(g, cx, cy, 2 * s, b, c);
                g.fill(cx, cy, cx + 1, cy + 1, 0xFFFFFFFF);
            }
            case GUILD_MASTER -> {
                // Escudo: bloque ancho arriba que se afina en punta abajo
                int w = 2 * s;
                g.fill(cx - w - 1, cy - w - 1, cx + w + 2, cy + 1, b);
                g.fill(cx - w, cy - w, cx + w + 1, cy, c);
                for (int dy = 1; dy <= w; dy++) {
                    int span = Math.max(0, w - dy);
                    g.fill(cx - span - 1, cy + dy, cx + span + 2, cy + dy + 1, b);
                    g.fill(cx - span, cy + dy, cx + span + 1, cy + dy + 1, c);
                }
                g.fill(cx, cy - s, cx + 1, cy + s, b);
            }
            case BLACKSMITH -> {
                // Yunque: base ancha, cintura estrecha, mesa superior ancha
                int w = 2 * s;
                g.fill(cx - w - 1, cy - s - 2, cx + w + 2, cy, b);
                g.fill(cx - w, cy - s - 1, cx + w + 1, cy - 1, c);
                g.fill(cx - s - 1, cy - 1, cx + s + 2, cy + s + 1, b);
                g.fill(cx - s, cy - 1, cx + s + 1, cy + s, c);
                g.fill(cx - w - 1, cy + s, cx + w + 2, cy + s + 2, b);
                g.fill(cx - w, cy + s, cx + w + 1, cy + s + 1, c);
            }
            case ALICE -> star(g, cx, cy, 2 * s, c, b);
            case WIZARD -> {
                // Sombrero puntiagudo: triángulo + ala inferior
                triangle(g, cx, cy, 2 * s, c, b);
                g.fill(cx - 2 * s - 1, cy + 2 * s, cx + 2 * s + 2, cy + 2 * s + 2, b);
                g.fill(cx - 2 * s, cy + 2 * s, cx + 2 * s + 1, cy + 2 * s + 1, c);
            }
            case MERCHANT -> {
                // Moneda: disco con marca central
                disk(g, cx, cy, 2 * s + 1, b);
                disk(g, cx, cy, 2 * s, c);
                g.fill(cx, cy - s, cx + 1, cy + s + 1, b);
            }
            case REDFOX -> {
                // Silueta de zorro (cabeza compacta + dos orejas puntiagudas arriba)
                int w = 2 * s;
                g.fill(cx - w - 1, cy - 1, cx + w + 2, cy + s + 2, b);
                g.fill(cx - w, cy, cx + w + 1, cy + s + 1, c);
                // Oreja izquierda y derecha
                g.fill(cx - w - 1, cy - w - 1, cx - s + 1, cy, b);
                g.fill(cx - w, cy - w, cx - s, cy, c);
                g.fill(cx + s, cy - w - 1, cx + w + 2, cy, b);
                g.fill(cx + s + 1, cy - w, cx + w + 1, cy, c);
                // Hocico en punta
                g.fill(cx - 1, cy + s + 1, cx + 2, cy + s + 3, b);
                g.fill(cx, cy + s + 1, cx + 1, cy + s + 2, c);
            }
            case SHRINE -> diamond(g, cx, cy, 2 * s, c, b);
            case WIND -> {
                // Chevron / ala de viento
                int w = 2 * s;
                for (int i = 0; i <= w; i++) {
                    g.fill(cx - i - 1, cy - w + i - 1, cx - i + 2, cy - w + i + 2, b);
                    g.fill(cx + i - 1, cy - w + i - 1, cx + i + 2, cy - w + i + 2, b);
                }
                for (int i = 0; i <= w; i++) {
                    g.fill(cx - i, cy - w + i, cx - i + 1, cy - w + i + 1, c);
                    g.fill(cx + i, cy - w + i, cx + i + 1, cy - w + i + 1, c);
                }
            }
            case TRAVELER -> {
                // Cruz de brújula
                int r = 2 * s;
                g.fill(cx - 1, cy - r - 1, cx + 2, cy + r + 2, b);
                g.fill(cx - r - 1, cy - 1, cx + r + 2, cy + 2, b);
                g.fill(cx, cy - r, cx + 1, cy + r + 1, c);
                g.fill(cx - r, cy, cx + r + 1, cy + 1, c);
            }
            case GUARD -> square(g, cx, cy, s, b, c);
            case CITIZEN -> {
                g.fill(cx - 1, cy - 1, cx + 2, cy + 2, b);
                g.fill(cx, cy, cx + 1, cy + 1, c);
            }
        }
    }

    /** Hostiles en la familia DANGER (rojo) con forma de cuadro compacto. */
    public static void drawHostile(GuiGraphics g, LivingEntity e, int cx, int cy, int scale) {
        int size = scale + 1;
        g.fill(cx - size, cy - size, cx + size + 1, cy + size + 1, UiCategory.DANGER.border);
        g.fill(cx - size + 1, cy - size + 1, cx + size, cy + size, UiCategory.DANGER.color);
    }

    /** Jefes en la familia DANGER (rojo) con forma de rombo pulsante y cruz brillante. */
    public static void drawBoss(GuiGraphics g, int cx, int cy, int scale) {
        float p = pulse(900L);
        int r = 2 * scale + 1 + (p > 0.5F ? 1 : 0);
        diamond(g, cx, cy, r, UiCategory.DANGER.color, UiCategory.DANGER.border);
        g.fill(cx - 1, cy, cx + 2, cy + 1, 0xFFFFD6DF);
        g.fill(cx, cy - 1, cx + 1, cy + 2, 0xFFFFD6DF);
    }

    /** Miembros de la Party en COMPANION (celeste). */
    public static void drawPartyMember(GuiGraphics g, int cx, int cy, int scale) {
        disk(g, cx, cy, 2 * scale + 1, UiCategory.COMPANION.border);
        disk(g, cx, cy, 2 * scale, UiCategory.COMPANION.color);
    }

    // ------------------------------------------------------------------------------------------
    // Objetivos de misión (conservan su FORMA; el color sale de UiCategory)
    // ------------------------------------------------------------------------------------------

    public static void drawMarker(GuiGraphics g, MarkerKind kind, int cx, int cy, int scale) {
        drawMarker(g, kind, kind.defaultCategory, cx, cy, scale);
    }

    public static void drawMarker(GuiGraphics g, MarkerKind kind, UiCategory category, int cx, int cy, int scale) {
        UiCategory cat = (category != null) ? category : kind.defaultCategory;
        float p = pulse(1100L);
        int c = cat.color;
        int b = cat.border;

        int haloR = 3 * scale + 1 + Math.round(p * scale * 1.5F);
        int haloA = (int) (0x50 + 0x70 * (1.0F - p));
        ring(g, cx, cy, haloR, (haloA << 24) | (c & 0xFFFFFF));

        switch (kind) {
            case DELIVERY -> {
                // Sobre: rectángulo con solapa en V
                int w = 3 * scale;
                int h = 2 * scale;
                g.fill(cx - w - 1, cy - h - 1, cx + w + 2, cy + h + 2, b);
                g.fill(cx - w, cy - h, cx + w + 1, cy + h + 1, c);
                for (int i = 0; i <= w; i++) {
                    int y = cy - h + Math.round(i * (float) h / w);
                    g.fill(cx - w + i, y, cx - w + i + 1, y + 1, 0xFFFFF4E0);
                    g.fill(cx + w - i, y, cx + w - i + 1, y + 1, 0xFFFFF4E0);
                }
            }
            case QUEST -> {
                disk(g, cx, cy, 2 * scale + 1, b);
                disk(g, cx, cy, 2 * scale, c);
                disk(g, cx, cy, Math.max(1, scale), 0xFFFFFFFF);
                g.fill(cx, cy, cx + 1, cy + 1, c);
            }
            case GATE -> {
                // Anillo de portal en color DANGER (rojo), núcleo oscuro y chispa clara
                disk(g, cx, cy, 2 * scale + 1, b);
                disk(g, cx, cy, 2 * scale, c);
                disk(g, cx, cy, Math.max(1, scale), b);
                g.fill(cx, cy, cx + 1, cy + 1, 0xFFFFD6DF);
            }
            case DIVINE -> {
                // Sol: estrella + centro claro
                star(g, cx, cy, 2 * scale + 1, c, b);
                disk(g, cx, cy, scale, 0xFFFFFFE0);
            }
        }
    }

    // ------------------------------------------------------------------------------------------
    // Primitivas
    // ------------------------------------------------------------------------------------------

    public static void square(GuiGraphics g, int cx, int cy, int half, int border, int fill) {
        g.fill(cx - half - 1, cy - half - 1, cx + half + 2, cy + half + 2, border);
        g.fill(cx - half, cy - half, cx + half + 1, cy + half + 1, fill);
    }

    public static void diamond(GuiGraphics g, int cx, int cy, int radius, int color, int borderColor) {
        int br = radius + 1;
        for (int dy = -br; dy <= br; dy++) {
            int span = br - Math.abs(dy);
            g.fill(cx - span, cy + dy, cx + span + 1, cy + dy + 1, borderColor);
        }
        for (int dy = -radius; dy <= radius; dy++) {
            int span = radius - Math.abs(dy);
            g.fill(cx - span, cy + dy, cx + span + 1, cy + dy + 1, color);
        }
    }

    public static void triangle(GuiGraphics g, int cx, int cy, int r, int color, int border) {
        int top = cy - r;
        int rows = 2 * r + 1;
        for (int i = 0; i <= rows; i++) {
            int span = (i * (r + 1)) / rows;
            g.fill(cx - span - 1, top + i - 1, cx + span + 2, top + i + 1, border);
        }
        for (int i = 0; i < rows; i++) {
            int span = (i * r) / rows;
            g.fill(cx - span, top + i, cx + span + 1, top + i + 1, color);
        }
    }

    public static void star(GuiGraphics g, int cx, int cy, int r, int color, int border) {
        g.fill(cx - 1, cy - r - 1, cx + 2, cy + r + 2, border);
        g.fill(cx - r - 1, cy - 1, cx + r + 2, cy + 2, border);
        int d = Math.max(1, r - 1);
        for (int i = 1; i <= d; i++) {
            g.fill(cx - i - 1, cy - i - 1, cx - i + 1, cy - i + 1, border);
            g.fill(cx + i, cy - i - 1, cx + i + 2, cy - i + 1, border);
            g.fill(cx - i - 1, cy + i, cx - i + 1, cy + i + 2, border);
            g.fill(cx + i, cy + i, cx + i + 2, cy + i + 2, border);
        }
        g.fill(cx, cy - r, cx + 1, cy + r + 1, color);
        g.fill(cx - r, cy, cx + r + 1, cy + 1, color);
        for (int i = 1; i <= d; i++) {
            g.fill(cx - i, cy - i, cx - i + 1, cy - i + 1, color);
            g.fill(cx + i, cy - i, cx + i + 1, cy - i + 1, color);
            g.fill(cx - i, cy + i, cx - i + 1, cy + i + 1, color);
            g.fill(cx + i, cy + i, cx + i + 1, cy + i + 1, color);
        }
    }

    public static void disk(GuiGraphics g, int cx, int cy, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int span = (int) Math.floor(Math.sqrt(r * r - dy * dy + 0.3));
            g.fill(cx - span, cy + dy, cx + span + 1, cy + dy + 1, color);
        }
    }

    public static void ring(GuiGraphics g, int cx, int cy, int r, int argb) {
        int steps = Math.max(16, r * 8);
        int lx = Integer.MIN_VALUE;
        int ly = Integer.MIN_VALUE;
        for (int i = 0; i < steps; i++) {
            float a = (float) i / steps * Mth.TWO_PI;
            int x = cx + Math.round(Mth.cos(a) * r);
            int y = cy + Math.round(Mth.sin(a) * r);
            if (x == lx && y == ly) continue;
            g.fill(x, y, x + 1, y + 1, argb);
            lx = x;
            ly = y;
        }
    }
}
