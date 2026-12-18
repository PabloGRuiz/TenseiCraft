package com.pablo.tenseicraft.client.map;

import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.entities.AdventurerNpcEntity;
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
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.AbstractVillager;

/**
 * Iconografía compartida del minimapa y del Mapa del Mundo.
 * Cada categoría tiene una forma y una gama de color propias para que los NPCs de servicio
 * no se confundan con los objetivos de misión (que además laten).
 */
public final class MapIcons {

    private MapIcons() {}

    /** Tipos de objetivo de misión (marcadores de destino). */
    public enum MarkerKind {
        /** Cartas / paquetes de entrega: sobre naranja con anillo pulsante. */
        DELIVERY(0xFFFF8A1F, 0xFF4A1C00),
        /** Objetivo genérico de misión (cazas, objetivos especiales): diana carmesí. */
        QUEST(0xFFFF3D6E, 0xFF3D0014),
        /** Portales (Gates) del Gremio: anillo violeta. */
        GATE(0xFFA066FF, 0xFF1E0840),
        /** Encargos y eventos divinos: sol dorado. */
        DIVINE(0xFFFFD84A, 0xFF4A3300);

        public final int color;
        public final int border;

        MarkerKind(int color, int border) {
            this.color = color;
            this.border = border;
        }
    }

    /** Iconos de NPCs con nombre propio o roles de ciudad. */
    public enum NpcIcon {
        GUILD_MASTER(0xFF3FA9FF, 0xFF061C33),   // escudo azul
        BLACKSMITH(0xFFE0893A, 0xFF331500),     // yunque bronce
        ALICE(0xFFFF7AD9, 0xFF3A0630),          // estrella rosa
        WIZARD(0xFF4FE3E3, 0xFF06302F),         // sombrero (triángulo) cian
        MERCHANT(0xFFE4F04A, 0xFF333300),       // moneda amarilla
        SHRINE(0xFFFF5C8A, 0xFF3A0618),         // rombo carmesí-rosa
        WIND(0xFF7CFFB2, 0xFF06331A),           // triángulo menta
        TRAVELER(0xFF2EC4B6, 0xFF032E2A),       // cuadrado turquesa
        GUARD(0xFF9FB4E0, 0xFF101A30),          // cuadradito acero (segadores, magos de la corte)
        CITIZEN(0xFFE8EDF5, 0xFF1A2230),        // punto claro (aldeanos, pueblerinas)
        COMPANION(0xFF9BFF4A, 0xFF183800);      // cuadrado verde lima (contratados)

        public final int color;
        public final int border;

        NpcIcon(int color, int border) {
            this.color = color;
            this.border = border;
        }

        /** NPCs de misión / servicio que antes compartían el rombo dorado. */
        public boolean isImportant() {
            return this != GUARD && this != CITIZEN && this != COMPANION;
        }
    }

    public static NpcIcon classify(Entity e) {
        if (e instanceof GuildMasterNpcEntity) return NpcIcon.GUILD_MASTER;
        if (e instanceof MeguNpcEntity) return NpcIcon.BLACKSMITH;
        if (e instanceof AliceNpcEntity) return NpcIcon.ALICE;
        if (e instanceof ElderWizardNpcEntity) return NpcIcon.WIZARD;
        if (e instanceof RedfoxEntity) return NpcIcon.MERCHANT;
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
    // NPCs
    // ------------------------------------------------------------------------------------------

    public static void drawNpc(GuiGraphics g, NpcIcon icon, int cx, int cy, int scale) {
        int c = icon.color;
        int b = icon.border;
        switch (icon) {
            case GUILD_MASTER -> {
                // Escudo: cuadrado con punta inferior
                square(g, cx, cy - scale, 2 * scale, b, c);
                for (int i = 0; i <= scale; i++) {
                    int span = scale - i;
                    g.fill(cx - span - 1, cy + scale + i - 1, cx + span + 2, cy + scale + i, b);
                    if (span > 0) g.fill(cx - span, cy + scale + i - 1, cx + span + 1, cy + scale + i, c);
                }
                g.fill(cx, cy - scale - 1, cx + 1, cy + scale, 0xFFFFFFFF);
            }
            case BLACKSMITH -> {
                // Yunque: barra superior ancha y base estrecha
                int w = 3 * scale;
                g.fill(cx - w - 1, cy - 2 * scale - 1, cx + w + 2, cy + 1, b);
                g.fill(cx - w, cy - 2 * scale, cx + w + 1, cy, c);
                g.fill(cx - scale - 1, cy, cx + scale + 2, cy + 2 * scale + 2, b);
                g.fill(cx - scale, cy, cx + scale + 1, cy + 2 * scale + 1, c);
            }
            case ALICE -> star(g, cx, cy, 2 * scale + 1, c, b);
            case WIZARD, WIND -> triangle(g, cx, cy, 2 * scale + 1, c, b);
            case MERCHANT -> {
                disk(g, cx, cy, 2 * scale + 1, b);
                disk(g, cx, cy, 2 * scale, c);
                g.fill(cx, cy - scale, cx + 1, cy + scale + 1, b);
            }
            case SHRINE -> {
                diamond(g, cx, cy, 2 * scale + 1, c, b);
                g.fill(cx, cy, cx + 1, cy + 1, 0xFFFFFFFF);
            }
            case TRAVELER -> {
                square(g, cx, cy, 2 * scale, b, c);
                g.fill(cx - scale + 1, cy, cx + scale, cy + 1, 0xFFFFFFFF);
            }
            case COMPANION -> {
                square(g, cx, cy, 2 * scale, b, c);
                g.fill(cx, cy, cx + 1, cy + 1, 0xFFFFFFFF);
            }
            case GUARD -> square(g, cx, cy, Math.max(1, scale), b, c);
            case CITIZEN -> square(g, cx, cy, Math.max(1, scale), b, c);
        }
    }

    /** Hostiles con el color de su rango de amenaza (F gris … Calamidad carmesí). */
    public static void drawHostile(GuiGraphics g, LivingEntity e, int cx, int cy, int scale) {
        int rgb = 0xFF3B3B;
        try {
            ThreatLevel t = ThreatLevel.determineThreatLevel(e);
            if (t != null) rgb = t.getAuraColorRgb();
        } catch (Exception ignored) {
        }
        int size = scale + 1;
        g.fill(cx - size, cy - size, cx + size + 1, cy + size + 1, 0xFF2A0404);
        g.fill(cx - size + 1, cy - size + 1, cx + size, cy + size, 0xFF000000 | rgb);
    }

    public static void drawBoss(GuiGraphics g, int cx, int cy, int scale) {
        float p = pulse(900L);
        int r = 2 * scale + 1 + (p > 0.5F ? 1 : 0);
        diamond(g, cx, cy, r, 0xFFC055FF, 0xFF28063F);
        g.fill(cx - 1, cy, cx + 2, cy + 1, 0xFFF3D4FF);
        g.fill(cx, cy - 1, cx + 1, cy + 2, 0xFFF3D4FF);
    }

    public static void drawPartyMember(GuiGraphics g, int cx, int cy, int scale) {
        disk(g, cx, cy, 2 * scale + 1, 0xFF06381A);
        disk(g, cx, cy, 2 * scale, 0xFF33FF77);
    }

    // ------------------------------------------------------------------------------------------
    // Objetivos de misión (laten para destacar sobre todo lo demás)
    // ------------------------------------------------------------------------------------------

    public static void drawMarker(GuiGraphics g, MarkerKind kind, int cx, int cy, int scale) {
        float p = pulse(1100L);
        int c = kind.color;
        int b = kind.border;
        // Halo pulsante común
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
                disk(g, cx, cy, 2 * scale + 1, b);
                disk(g, cx, cy, 2 * scale, c);
                disk(g, cx, cy, Math.max(1, scale), 0xFF14002A);
                g.fill(cx, cy, cx + 1, cy + 1, 0xFFE6D4FF);
            }
            case DIVINE -> {
                // Sol: cruz + diagonales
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
