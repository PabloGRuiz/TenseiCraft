package com.pablo.tenseicraft.worker;

import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;

/**
 * Oficio de un trabajador: define en qué trabajo rinde mejor y qué herramienta acepta.
 * Granjero = Modo Hogar (cultivos), Leñador = Generador de Madera, Cantero = Generador de Piedra.
 * El orden importa: se guarda por ordinal y viaja empaquetado en un dato sincronizado.
 */
public enum WorkerOficio {
    FARMER("farmer", 0x9ACD32),
    LUMBERJACK("lumberjack", 0xC08A4A),
    MASON("mason", 0xA8A8B8);

    /** Rendimiento trabajando en su oficio / fuera de él. */
    public static final double MATCH_EFFICIENCY = 1.25D;
    public static final double MISMATCH_EFFICIENCY = 0.85D;
    public static final double MATCH_PRODUCTIVITY = 0.10D;

    private final String id;
    private final int color;

    WorkerOficio(String id, int color) {
        this.id = id;
        this.color = color;
    }

    public String id() { return id; }
    public int color() { return color; }

    public Component displayName() {
        return Component.translatable("tenseicraft.worker.oficio." + id);
    }

    public boolean acceptsTool(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        return switch (this) {
            case FARMER -> stack.getItem() instanceof HoeItem;
            case LUMBERJACK -> stack.getItem() instanceof AxeItem;
            case MASON -> stack.getItem() instanceof PickaxeItem;
        };
    }

    public static WorkerOficio byOrdinal(int ord) {
        WorkerOficio[] v = values();
        return ord >= 0 && ord < v.length ? v[ord] : FARMER;
    }

    public static WorkerOficio random(RandomSource random) {
        return values()[random.nextInt(values().length)];
    }
}
