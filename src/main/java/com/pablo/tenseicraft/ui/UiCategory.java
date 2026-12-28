package com.pablo.tenseicraft.ui;

import com.pablo.tenseicraft.quests.Quest;
import com.pablo.tenseicraft.quests.QuestLine;
import com.pablo.tenseicraft.quests.QuestRegistry;
import net.minecraft.ChatFormatting;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Paleta única de la interfaz: el mismo color significa lo mismo en el Diario, el mapa, el minimapa,
 * los signos sobre los NPCs y el rastreador de misión. Sin imports de cliente: carga también en el servidor.
 * <ul>
 *   <li>MAIN: Historia Principal (dorado).</li>
 *   <li>FACTION: tramas de facción, Segadores y Corte (violeta).</li>
 *   <li>SIDE: todo lo demás, contratos, cacerías repetibles, Heraldos, cartas (verde).</li>
 *   <li>SERVICE: NPCs de servicio (gris neutro, se distinguen por la forma).</li>
 *   <li>COMPANION: Party y contratados (celeste).</li>
 *   <li>DANGER: jefes, Gates, invasiones y hostiles (rojo).</li>
 * </ul>
 */
public enum UiCategory {
    MAIN(0xFFF2C85B, 0xFF5A3D00),
    FACTION(0xFFB86BFF, 0xFF33105A),
    SIDE(0xFF5AE67A, 0xFF0D4A22),
    SERVICE(0xFFC9CED8, 0xFF2A2E38),
    COMPANION(0xFF5BC8FF, 0xFF06304A),
    DANGER(0xFFFF4A4A, 0xFF3A0606);

    /** Color principal ARGB (texto, icono). */
    public final int color;
    /** Color de borde/fondo oscuro ARGB a juego. */
    public final int border;

    UiCategory(int color, int border) {
        this.color = color;
        this.border = border;
    }

    /** Equivalente aproximado para texto de chat o prefijos §. */
    public ChatFormatting chat() {
        return switch (this) {
            case MAIN -> ChatFormatting.GOLD;
            case FACTION -> ChatFormatting.LIGHT_PURPLE;
            case SIDE -> ChatFormatting.GREEN;
            case SERVICE -> ChatFormatting.GRAY;
            case COMPANION -> ChatFormatting.AQUA;
            case DANGER -> ChatFormatting.RED;
        };
    }

    /** Clave de lang con el nombre de la categoría (leyendas del mapa, tooltips). */
    public String legendKey() {
        return "tenseicraft.ui.category." + name().toLowerCase(Locale.ROOT);
    }

    /** Historia -> MAIN; tramas de Segadores y Corte -> FACTION; el resto (o null) -> SIDE. */
    public static UiCategory forQuest(@Nullable Quest q) {
        if (q == null) return SIDE;
        QuestLine line = QuestLine.of(q);
        if (line == null) return SIDE;
        return line == QuestLine.STORY ? MAIN : FACTION;
    }

    /** Igual que {@link #forQuest(Quest)} buscando la misión por id en el registro. */
    public static UiCategory forQuestId(@Nullable String id) {
        if (id == null || id.isEmpty()) return SIDE;
        return forQuest(QuestRegistry.getQuest(id));
    }
}
