package com.pablo.tenseicraft.data;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jetbrains.annotations.Nullable;

/**
 * Elementos Extras: afinidades que se ganan jugando (no al nacer). Se suman al elemento de nacimiento y son
 * compatibles con cualquier facción o Senda. Para añadir uno nuevo basta con una entrada más aquí y sus claves
 * de idioma {@code tenseicraft.extra_element.<id>} y {@code tenseicraft.extra_element.<id>.desc}.
 */
public enum ExtraElement {
    /** Sombra: lo concede la Ranita Errante de Ciudad Vega. Da acceso a la Magia de Invocación Sombría. */
    SHADOW("shadow", ChatFormatting.DARK_PURPLE, 0x6A2BB8);

    private final String id;
    private final ChatFormatting color;
    private final int rgb;

    ExtraElement(String id, ChatFormatting color, int rgb) {
        this.id = id;
        this.color = color;
        this.rgb = rgb;
    }

    public String getId() {
        return id;
    }

    public ChatFormatting getColor() {
        return color;
    }

    public int getRgb() {
        return rgb;
    }

    public String translationKey() {
        return "tenseicraft.extra_element." + id;
    }

    public MutableComponent getDisplayName() {
        return Component.translatable(translationKey()).withStyle(color);
    }

    public MutableComponent getDescription() {
        return Component.translatable(translationKey() + ".desc");
    }

    @Nullable
    public static ExtraElement byId(@Nullable String id) {
        if (id == null) return null;
        for (ExtraElement e : values()) {
            if (e.id.equalsIgnoreCase(id)) return e;
        }
        return null;
    }
}
