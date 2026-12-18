package com.pablo.tenseicraft.data;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public enum AdventurerRank {
    F(0, "F", ChatFormatting.GRAY, 1.0F),
    E(1, "E", ChatFormatting.GREEN, 1.25F),
    D(2, "D", ChatFormatting.AQUA, 1.5F),
    C(3, "C", ChatFormatting.BLUE, 2.0F),
    B(4, "B", ChatFormatting.DARK_PURPLE, 2.5F),
    A(5, "A", ChatFormatting.GOLD, 3.0F, true);

    private final int index;
    private final String name;
    private final ChatFormatting color;
    private final boolean bold;
    private final float reputationMultiplier;

    AdventurerRank(int index, String name, ChatFormatting color, float reputationMultiplier) {
        this(index, name, color, reputationMultiplier, false);
    }

    AdventurerRank(int index, String name, ChatFormatting color, float reputationMultiplier, boolean bold) {
        this.index = index;
        this.name = name;
        this.color = color;
        this.reputationMultiplier = reputationMultiplier;
        this.bold = bold;
    }

    public int getIndex() {
        return index;
    }

    public String getName() {
        return name;
    }

    public ChatFormatting getColor() {
        return color;
    }

    public boolean isBold() {
        return bold;
    }

    public float getReputationMultiplier() {
        return reputationMultiplier;
    }

    public boolean isMaxRank() {
        return this == A;
    }

    public int getRequiredAscensionLevel() {
        return switch (this) {
            case F -> 15;
            case E -> 30;
            case D -> 45;
            case C -> 60;
            case B -> 75;
            case A -> 90;
        };
    }

    public int getHireCost() {
        return switch (this) {
            // Tencs por día de juego (20 min); se cobra de nuevo automáticamente al renovar
            case F -> 40;
            case E -> 90;
            case D -> 160;
            case C -> 280;
            case B -> 480;
            case A -> 750;
        };
    }

    public AdventurerRank getNextRank() {
        if (isMaxRank()) {
            return this;
        }
        return values()[index + 1];
    }

    public static AdventurerRank fromIndex(int index) {
        if (index < 0 || index >= values().length) {
            return F;
        }
        return values()[index];
    }

    public static AdventurerRank fromString(String name) {
        if (name == null) return null;
        for (AdventurerRank rank : values()) {
            if (rank.name.equalsIgnoreCase(name) || rank.name().equalsIgnoreCase(name)) {
                return rank;
            }
        }
        return null;
    }

    public MutableComponent getBadge() {
        MutableComponent comp = Component.translatable("tenseicraft.rank.badge", name).withStyle(color);
        if (bold) {
            comp = comp.withStyle(ChatFormatting.BOLD);
        }
        return comp;
    }

    public MutableComponent getShortBadge() {
        MutableComponent comp = Component.literal("[" + name + "]").withStyle(color);
        if (bold) {
            comp = comp.withStyle(ChatFormatting.BOLD);
        }
        return comp;
    }
}
