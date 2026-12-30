package com.pablo.tenseicraft.quests;

import com.pablo.tenseicraft.data.FactionType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Tramas principales del Diario: la historia de Astralis y la línea propia de cada facción. Como en un RPG de mundo
 * abierto, se pueden llevar en paralelo, pausar y retomar cuando se quiera: ninguna caduca ni bloquea a las demás.
 * Todo lo que no pertenece a una trama (contratos, encargos, Heraldos...) es una misión secundaria.
 * <p>
 * Para añadir la trama de una facción nueva basta con añadir una entrada con sus capítulos en orden.
 */
public enum QuestLine {

    STORY("story", 0xCC66FF, null, List.of()),
    REAPERS("reapers", 0x55DDFF, FactionType.SPIRITUAL_REAPERS, List.of(
            "alice_spiritual_trial",
            "reaper_squad_voidborns",
            "reaper_mirai_awakening",
            "alice_cultist_hunt")),
    COURT("court", 0xFFAA33, FactionType.COURT_MAGES, List.of(
            "court_magic_initiation",
            "court_erika_trial",
            "court_erika_special_trial",
            "court_outcast_trial",
            "court_outcast_grimoire",
            "court_rogue_mage_hunt",
            "court_first_missions",
            "court_erika_rematch",
            "court_void_breach",
            "court_eclipse_letter",
            "court_eclipse_invasion"));

    /** Camino Antimagia: el duelo con Erika (y las pruebas antiguas de "Los Excluidos" en partidas previas). */
    private static final List<String> COURT_OUTCAST_PATH =
            List.of("court_erika_trial", "court_outcast_trial", "court_outcast_grimoire");

    private final String id;
    private final int color;
    @Nullable
    private final FactionType faction;
    private final List<String> chapterIds;

    QuestLine(String id, int color, @Nullable FactionType faction, List<String> chapterIds) {
        this.id = id;
        this.color = color;
        this.faction = faction;
        this.chapterIds = chapterIds;
    }

    public String getId() {
        return id;
    }

    public int getColor() {
        return color;
    }

    @Nullable
    public FactionType getFaction() {
        return faction;
    }

    public String nameKey() {
        return "tenseicraft.gui.quests.line." + id;
    }

    public String lockedHintKey() {
        return "tenseicraft.gui.quests.line." + id + ".locked";
    }

    /** Todos los capítulos de la trama, en orden. */
    public List<Quest> allChapters() {
        if (this == STORY) return QuestRegistry.getMainQuests();
        List<Quest> result = new ArrayList<>();
        for (String chapterId : chapterIds) {
            Quest q = QuestRegistry.getQuest(chapterId);
            if (q != null) result.add(q);
        }
        return result;
    }

    /**
     * Capítulos que se muestran al jugador. En la Corte, el camino Antimagia (duelo con Erika) sustituye a la
     * Iniciación Mágica y a la caza del Mago Desertor: se oculta lo que el jugador no sigue para que nunca quede un
     * capítulo bloqueado para siempre. Las pruebas antiguas de "Los Excluidos" solo se ven si las empezó.
     */
    public List<Quest> visibleChapters(@Nullable PlayerQuestData data) {
        List<Quest> all = allChapters();
        if (this != COURT) return all;
        // La brecha del Vacío fue sustituida por la invasión del Eclipse: solo se ve si se hizo. La carta es solo el
        // detonante: se ve mientras está en curso.
        all.removeIf(q -> ("court_void_breach".equals(q.id()) || "court_eclipse_letter".equals(q.id()))
                && (data == null || (!data.isQuestActive(q.id()) && !data.isQuestClaimed(q.id()))));
        boolean onOutcastPath = data != null && COURT_OUTCAST_PATH.stream()
                .anyMatch(id -> data.isQuestActive(id) || data.isQuestClaimed(id));
        boolean onSpecialPath = data != null && (data.isQuestActive("court_erika_special_trial")
                || data.isQuestClaimed("court_erika_special_trial"));
        if (onSpecialPath) {
            all.removeIf(q -> "court_magic_initiation".equals(q.id()) || COURT_OUTCAST_PATH.contains(q.id()));
            return all;
        }
        all.removeIf(q -> "court_erika_special_trial".equals(q.id()));
        if (onOutcastPath) {
            all.removeIf(q -> "court_magic_initiation".equals(q.id())
                    || ((COURT_OUTCAST_PATH.contains(q.id()) || "court_rogue_mage_hunt".equals(q.id()))
                    && !data.isQuestActive(q.id()) && !data.isQuestClaimed(q.id())));
        } else {
            all.removeIf(q -> COURT_OUTCAST_PATH.contains(q.id()));
        }
        return all;
    }

    public boolean contains(Quest quest) {
        return this == STORY ? quest.isMain() : chapterIds.contains(quest.id());
    }

    @Nullable
    public static QuestLine of(Quest quest) {
        for (QuestLine line : values()) {
            if (line.contains(quest)) return line;
        }
        return null;
    }

    /** Misiones de trama (pestaña Principales): todo lo demás es secundario. */
    public static boolean isStoryline(Quest quest) {
        return of(quest) != null;
    }
}
