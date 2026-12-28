package com.pablo.tenseicraft.entities;

import com.pablo.tenseicraft.data.AdventurerRank;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;

/**
 * Clase de un aventurero de la ciudad.
 * <ul>
 *   <li>Rango F y E: aventureros comunes, sin poderes. Solo {@link #WARRIOR} (espada o arco) o {@link #TANK}.</li>
 *   <li>Rango D en adelante (ya pueden inscribirse en una facción, pero nunca ascendieron en ella):
 *       {@link #MAGE} (grimorio de la Corte), {@link #SPIRIT_BLADE} (espada espiritual de los Segadores),
 *       {@link #HEALER} (grimorio de curación y apoyo) o {@link #TANK} (armas reforjadas).</li>
 * </ul>
 * Todos los tanques, de cualquier rango, saben Provocar de forma nativa.
 */
public enum AdventurerClass {
    WARRIOR("warrior", Group.DAMAGE, ChatFormatting.RED),
    TANK("tank", Group.TANK, ChatFormatting.BLUE),
    MAGE("mage", Group.DAMAGE, ChatFormatting.LIGHT_PURPLE),
    SPIRIT_BLADE("spirit_blade", Group.DAMAGE, ChatFormatting.DARK_AQUA),
    HEALER("healer", Group.SUPPORT, ChatFormatting.GREEN);

    public enum Group { DAMAGE, TANK, SUPPORT }

    public final String id;
    public final Group group;
    public final ChatFormatting color;

    AdventurerClass(String id, Group group, ChatFormatting color) {
        this.id = id;
        this.group = group;
        this.color = color;
    }

    public Component displayName() {
        return Component.translatable("tenseicraft.adventurer_class." + id).withStyle(color);
    }

    /** Solo existe a partir del rango D (poderes de facción). */
    public boolean needsFactionRank() {
        return this == MAGE || this == SPIRIT_BLADE || this == HEALER;
    }

    /** Usa un grimorio en la mano izquierda. */
    public boolean usesGrimoire() {
        return this == MAGE || this == HEALER;
    }

    public static AdventurerClass byId(String id) {
        for (AdventurerClass c : values()) {
            if (c.id.equals(id)) return c;
        }
        return WARRIOR;
    }

    public static boolean isFactionRank(AdventurerRank rank) {
        return rank != null && rank.getIndex() >= AdventurerRank.D.getIndex();
    }

    /** Reparto al aparecer: F/E 70 % guerreros y 30 % tanques; D+ 30 % magos, 30 % espadas, 20 % sanadores, 20 % tanques. */
    public static AdventurerClass roll(AdventurerRank rank, RandomSource random) {
        int roll = random.nextInt(100);
        if (!isFactionRank(rank)) {
            return roll < 70 ? WARRIOR : TANK;
        }
        if (roll < 30) return MAGE;
        if (roll < 60) return SPIRIT_BLADE;
        if (roll < 80) return HEALER;
        return TANK;
    }

    /** Clase válida para el rango: un guerrero que llega a D se vuelve mago o espada; una clase de facción no baja. */
    public static AdventurerClass fitToRank(AdventurerClass current, AdventurerRank rank, RandomSource random) {
        if (current == null) return roll(rank, random);
        if (isFactionRank(rank) && current == WARRIOR) {
            return random.nextBoolean() ? MAGE : SPIRIT_BLADE;
        }
        if (!isFactionRank(rank) && current.needsFactionRank()) {
            return current == HEALER ? TANK : WARRIOR;
        }
        return current;
    }
}
