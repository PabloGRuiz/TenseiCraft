package com.pablo.tenseicraft.quests;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Restos de la cadena antigua de encargos de la rana (3 misiones de polvo y un reto en el Overworld). Hoy Croaky
 * pide su favor con una sola misión por pasos: ver {@link PatronFavorQuests}. Las ids viejas siguen registradas
 * para que las partidas anteriores carguen bien; al hablar con Croaky se retiran.
 */
public final class ShadowFrogQuests {

    public static final String Q_DUST_1 = "shadow_frog_dust_1";
    public static final String Q_DUST_2 = "shadow_frog_dust_2";
    public static final String Q_DUST_3 = "shadow_frog_dust_3";
    public static final String Q_TRIAL = "shadow_frog_trial";
    public static final List<String> LEGACY_CHAIN = List.of(Q_DUST_1, Q_DUST_2, Q_DUST_3, Q_TRIAL);

    private ShadowFrogQuests() {}

    /** Misiones de los Patronos (Croaky, Tomper) y las viejas de la rana: solo se entregan hablando con ellos. */
    public static boolean isFrogQuest(@Nullable String questId) {
        return questId != null && (questId.startsWith("shadow_frog_") || PatronFavorQuests.isPatronQuest(questId));
    }
}
