package com.pablo.tenseicraft.data;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * Camino del Mago de la Corte, fijado al iniciar la iniciación con el Hechicero Anciano:
 * <ul>
 *   <li>{@link #STANDARD}: densidad Menor/Moderada.</li>
 *   <li>{@link #NOBLE}: densidad Alta, o Irregular con 10+ de Espíritu (Linaje Noble: Manto Noble y alivio de densidad).</li>
 *   <li>{@link #ANTIMAGIC}: densidad Irregular con menos de 10 de Espíritu (Grimorio sin hechizos + Espada Antimagia).</li>
 * </ul>
 */
public enum CourtMagePath {
    NONE("none"),
    STANDARD("standard"),
    NOBLE("noble"),
    ANTIMAGIC("antimagic");

    /** Espíritu mínimo para que un alma Irregular siga el camino Noble en lugar del Antimagia. */
    public static final int ANTIMAGIC_SPIRIT_THRESHOLD = 10;

    private final String id;

    CourtMagePath(String id) {
        this.id = id;
    }

    public String getId() {
        return id;
    }

    public MutableComponent getDisplayName() {
        return Component.translatable("tenseicraft.court_path." + id);
    }

    public static CourtMagePath byId(String id) {
        if (id != null) {
            for (CourtMagePath p : values()) {
                if (p.id.equals(id)) return p;
            }
        }
        return NONE;
    }

    /** Determina el camino según la densidad de alma y el Espíritu total en el momento de unirse. */
    public static CourtMagePath resolve(SoulDensity density, int totalSpirit) {
        if (density == SoulDensity.IRREGULAR) {
            return totalSpirit < ANTIMAGIC_SPIRIT_THRESHOLD ? ANTIMAGIC : NOBLE;
        }
        if (density == SoulDensity.HIGH) {
            return NOBLE;
        }
        return STANDARD;
    }
}
