package com.pablo.tenseicraft.court;

import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.quests.PlayerQuestData;
import org.jetbrains.annotations.Nullable;

/**
 * Progreso de la trama de los Magos de la Corte. Lo usan el servidor (diálogos, Erika) y el cliente (botones),
 * así que solo lee datos sincronizados: misiones y datos RPG.
 * <ol>
 *   <li>Ingreso: Iniciación Mágica + duelo por el manto (alma normal o noble), o el rechazo y el duelo con Erika
 *   que despierta la Antimagia.</li>
 *   <li>Primeras misiones: {@link #CONTRACTS_FOR_ASCENSION} contratos de la Corte.</li>
 *   <li>Ascenso a Caballero Mágico Intermedio y duelo de rivales con Erika (Rango B).</li>
 * </ol>
 */
public final class CourtProgress {

    public static final String Q_INITIATION = "court_magic_initiation";
    public static final String Q_ERIKA_TRIAL = "court_erika_trial";
    /** Duelo de entrada de quien ya tiene un grimorio especial (Tomper / Rana): sin demonio, con su propia magia. */
    public static final String Q_ERIKA_SPECIAL_TRIAL = "court_erika_special_trial";
    /** Segunda prueba: duelo no letal por el manto ({@link CourtKnightDuel}). */
    public static final String Q_KNIGHT_DUEL = "court_knight_duel";
    /** Segunda prueba anterior (caza del Mago Desertor): solo para partidas que ya la cumplieron. */
    public static final String Q_ROGUE_HUNT = "court_rogue_mage_hunt";
    public static final String Q_FIRST_MISSIONS = "court_first_missions";
    public static final String Q_ERIKA_REMATCH = "court_erika_rematch";
    /** Camino Antimagia anterior: se migra a {@link #Q_ERIKA_TRIAL} si quedó a medias. */
    public static final String Q_LEGACY_OUTCAST_TRIAL = "court_outcast_trial";
    public static final String Q_LEGACY_OUTCAST_GRIMOIRE = "court_outcast_grimoire";

    public static final int CONTRACTS_FOR_ASCENSION = 10;
    /** Reputación de la Corte que corresponde al rango Caballero Mágico Intermedio. */
    public static final int INTERMEDIATE_STANDING = 120;
    public static final AdventurerRank RIVAL_DUEL_RANK = AdventurerRank.B;

    /** Duelo con Erika pendiente para un jugador. */
    public enum DuelKind {
        NONE,
        /** Camino Antimagia: el rechazado se cruza con Erika y su Antimagia despierta. */
        ENTRY,
        /** Tras el ascenso a Intermedio: el duelo de rivales. */
        ASCENSION,
        /** Segunda prueba de la Corte contra la Erika de rango C: ganar o perder aprueba. */
        COURT;

        public static DuelKind byOrdinal(int ord) {
            DuelKind[] v = values();
            return ord >= 0 && ord < v.length ? v[ord] : NONE;
        }
    }

    private CourtProgress() {
    }

    public static boolean isDone(@Nullable PlayerQuestData qd, String id) {
        return qd != null && (qd.isCompleted(id) || qd.isQuestClaimed(id));
    }

    /** Cumplió la segunda prueba (la actual o la antigua) y puede recibir el manto. */
    public static boolean secondTrialDone(@Nullable PlayerQuestData qd) {
        return isDone(qd, Q_KNIGHT_DUEL) || isDone(qd, Q_ROGUE_HUNT);
    }

    public static boolean isIntermediate(@Nullable PlayerQuestData qd) {
        return qd != null && qd.isQuestClaimed(Q_FIRST_MISSIONS);
    }

    /** Ya se batió con Erika como Caballero Intermedio: desde entonces es su aliada (y rival). */
    public static boolean isErikaAlly(@Nullable PlayerQuestData qd) {
        return qd != null && qd.isQuestClaimed(Q_ERIKA_REMATCH);
    }

    /** Erika solo se fija en los miembros de la Corte, y en el rechazado cuya magia "no existe". */
    public static boolean erikaNotices(@Nullable PlayerRpgData rpg, @Nullable PlayerQuestData qd) {
        return (rpg != null && rpg.hasCourtGrimoire())
                || (qd != null && (qd.isQuestActive(Q_ERIKA_TRIAL) || qd.isQuestActive(Q_ERIKA_SPECIAL_TRIAL)));
    }

    public static DuelKind pendingDuel(@Nullable PlayerRpgData rpg, @Nullable PlayerQuestData qd) {
        if (rpg == null || qd == null) return DuelKind.NONE;
        if (qd.isQuestActive(Q_ERIKA_TRIAL) && !qd.isCompleted(Q_ERIKA_TRIAL)) {
            return DuelKind.ENTRY;
        }
        if (qd.isQuestActive(Q_ERIKA_SPECIAL_TRIAL) && !qd.isCompleted(Q_ERIKA_SPECIAL_TRIAL)) {
            return DuelKind.ENTRY;
        }
        if (qd.isQuestActive(Q_ERIKA_REMATCH) && !qd.isCompleted(Q_ERIKA_REMATCH)
                && rpg.getRank().getIndex() >= RIVAL_DUEL_RANK.getIndex()) {
            return DuelKind.ASCENSION;
        }
        return DuelKind.NONE;
    }

    public static final String Q_ECLIPSE_LETTER = "court_eclipse_letter";
    public static final String Q_ECLIPSE_INVASION = "court_eclipse_invasion";
    public static final AdventurerRank ECLIPSE_RANK = AdventurerRank.A;

    /**
     * La invasión de la Orden del Eclipse: Caballero Intermedio, duelo de rivales con Erika hecho y Rango A
     * (sobrevivir en el Abismo lo exige).
     */
    public static boolean eclipseReady(@Nullable PlayerRpgData rpg, @Nullable PlayerQuestData qd) {
        return rpg != null && rpg.hasCourtGrimoire() && isIntermediate(qd) && isErikaAlly(qd)
                && rpg.getRank().getIndex() >= ECLIPSE_RANK.getIndex();
    }

    public static boolean eclipseDone(@Nullable PlayerQuestData qd) {
        return qd != null && qd.isQuestClaimed(Q_ECLIPSE_INVASION);
    }

    /** El rechazado del camino Antimagia ya pasó su duelo y puede volver con el Hechicero por su manto. */
    public static boolean antiMagicMantleReady(@Nullable PlayerRpgData rpg, @Nullable PlayerQuestData qd) {
        return rpg != null && rpg.isAntiMagicMage() && rpg.hasCourtGrimoire() && !rpg.isCourtMantleAwarded()
                && isDone(qd, Q_ERIKA_TRIAL);
    }

    /** Distancia máxima al Hechicero Anciano para que cuente la prueba de iniciación. */
    public static final double EXAMINER_RANGE = 15.0D;

    /**
     * Prueba de iniciación: cuenta cualquier poder propio del camino lanzado cerca del Hechicero Anciano.
     * La Chispa Arcana para los magos comunes y Nobles, y cualquier técnica o espada del camino Antimagia
     * (así el rechazado le demuestra que lo suyo es anular la magia, no usarla).
     */
    public static void tryPassInitiation(net.minecraft.server.level.ServerPlayer player) {
        PlayerQuestData questData = player.getData(com.pablo.tenseicraft.data.ModAttachments.PLAYER_QUEST_DATA);
        if (questData == null || !questData.isQuestActive(Q_INITIATION) || questData.isCompleted(Q_INITIATION)) return;
        net.minecraft.server.level.ServerLevel level = player.serverLevel();
        boolean examinerNear = !level.getEntitiesOfClass(
                com.pablo.tenseicraft.entities.ElderWizardNpcEntity.class,
                player.getBoundingBox().inflate(EXAMINER_RANGE),
                e -> e.isAlive() && e.distanceToSqr(player) <= EXAMINER_RANGE * EXAMINER_RANGE).isEmpty();
        if (!examinerNear) return;
        questData.setProgress(Q_INITIATION, 1);
        com.pablo.tenseicraft.network.ModNetworking.syncQuestsToPlayer(player);
        com.pablo.tenseicraft.network.ModNetworking.sendQuestToast(player, "tenseicraft.quest.court_magic_initiation.title", "1/1", true);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                net.minecraft.sounds.SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 1.15F);
        player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("tenseicraft.quest.court_magic_initiation.passed"));
    }
}
