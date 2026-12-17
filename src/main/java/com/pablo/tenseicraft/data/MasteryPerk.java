package com.pablo.tenseicraft.data;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.Locale;

/**
 * Ventajas menores de Maestría. Se compran con los puntos que genera la XP sobrante al alcanzar
 * el tope de nivel del rango (o el nivel máximo), para que farmear nunca se desperdicie.
 * Cada rango aporta +1 % al efecto, hasta {@link #MAX_RANK}.
 */
public enum MasteryPerk {
    /** +1 % de maná máximo por rango. */
    MANA("mana", ChatFormatting.AQUA),
    /** +1 punto porcentual de probabilidad de crítico por rango. */
    CRIT("crit", ChatFormatting.RED),
    /** +1 % de regeneración de maná por rango. */
    REGEN("regen", ChatFormatting.GREEN);

    public static final int MAX_RANK = 15;
    /** XP sobrante necesaria para obtener un punto de Maestría. */
    public static final int XP_PER_POINT = 2000;

    private final String id;
    private final ChatFormatting color;

    MasteryPerk(String id, ChatFormatting color) {
        this.id = id;
        this.color = color;
    }

    public String getId() {
        return id;
    }

    public ChatFormatting getColor() {
        return color;
    }

    public MutableComponent getDisplayName() {
        return Component.translatable("tenseicraft.mastery.perk." + id).withStyle(color);
    }

    public MutableComponent getDescription() {
        return Component.translatable("tenseicraft.mastery.perk." + id + ".desc");
    }

    public static MasteryPerk fromString(String raw) {
        if (raw == null) return null;
        String norm = raw.toLowerCase(Locale.ROOT).trim();
        return switch (norm) {
            case "mana", "maná" -> MANA;
            case "crit", "critico", "crítico", "critical" -> CRIT;
            case "regen", "regeneracion", "regeneración", "regeneration" -> REGEN;
            default -> null;
        };
    }

    /** Puntos de Maestría totales que se pueden llegar a tener (todas las ventajas al máximo). */
    public static int maxTotalPoints() {
        return values().length * MAX_RANK;
    }
}
