package com.pablo.tenseicraft.worker;

import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;

/**
 * Rasgo de personalidad aleatorio de un trabajador. Cada uno da una ventaja y, los más fuertes, una pega.
 * El orden importa: se guarda por ordinal.
 */
public enum WorkerTrait {
    //           eficiencia, productividad, vida, armadura, comida, turno extra (ticks)
    DILIGENT  ("diligent",  1.15D, 0.00D, 1.00D, 0.0D, 1.00D,     0),
    LUCKY     ("lucky",     1.00D, 0.10D, 1.00D, 0.0D, 1.00D,     0),
    STURDY    ("sturdy",    1.00D, 0.00D, 1.30D, 2.0D, 1.00D,     0),
    FRUGAL    ("frugal",    1.00D, 0.00D, 1.00D, 0.0D, 1.40D,     0),
    TIRELESS  ("tireless",  1.00D, 0.00D, 1.00D, 0.0D, 1.00D,  1500),
    GLUTTON   ("glutton",   1.25D, 0.00D, 1.00D, 0.0D, 0.70D,     0),
    SLEEPY    ("sleepy",    1.20D, 0.00D, 1.00D, 0.0D, 1.00D, -1500);

    private final String id;
    public final double efficiency;
    public final double productivity;
    public final double health;
    public final double armor;
    public final double meal;
    public final int shiftTicks;

    WorkerTrait(String id, double efficiency, double productivity, double health, double armor, double meal, int shiftTicks) {
        this.id = id;
        this.efficiency = efficiency;
        this.productivity = productivity;
        this.health = health;
        this.armor = armor;
        this.meal = meal;
        this.shiftTicks = shiftTicks;
    }

    public String id() { return id; }

    public Component displayName() {
        return Component.translatable("tenseicraft.worker.trait." + id);
    }

    public Component description() {
        return Component.translatable("tenseicraft.worker.trait." + id + ".desc");
    }

    public static WorkerTrait byOrdinal(int ord) {
        WorkerTrait[] v = values();
        return ord >= 0 && ord < v.length ? v[ord] : DILIGENT;
    }

    public static WorkerTrait random(RandomSource random) {
        return values()[random.nextInt(values().length)];
    }
}
