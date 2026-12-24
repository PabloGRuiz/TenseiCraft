package com.pablo.tenseicraft.skills;

import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;

/**
 * Las tres Habilidades Únicas. Se sortea una al terminar la cinemática y evoluciona sola con el rango:
 * en C se elige una de dos ramas y en A despierta (cambia de nombre y gana su habilidad definitiva).
 */
public enum UniqueSkill {
    VOID_PREDATOR("void_predator", "depredador_vacio", "frenzy", "rama_frenesi", "satiety", "rama_saciedad",
            "despertar_soberano_abismo"),
    ANALYTIC_MIND("analytic_mind", "mente_analitica", "dissection", "rama_diseccion", "reading", "rama_lectura",
            "despertar_ojo_absoluto"),
    INDOMITABLE_HEART("indomitable_heart", "corazon_indomable", "rampart", "rama_muralla", "vengeance", "rama_venganza",
            "despertar_inmortal");

    /** Rangos en que cambia algo (índices de AdventurerRank). */
    public static final int TIER_BRANCH = 3;
    public static final int TIER_AWAKENED = 5;

    private final String id;
    private final String voiceSuffix;
    private final String branchA;
    private final String branchAVoice;
    private final String branchB;
    private final String branchBVoice;
    private final String awakenVoice;

    UniqueSkill(String id, String voiceSuffix, String branchA, String branchAVoice, String branchB, String branchBVoice,
                String awakenVoice) {
        this.id = id;
        this.voiceSuffix = voiceSuffix;
        this.branchA = branchA;
        this.branchAVoice = branchAVoice;
        this.branchB = branchB;
        this.branchBVoice = branchBVoice;
        this.awakenVoice = awakenVoice;
    }

    public String getId() { return id; }
    public String getRevealVoice() { return "revelacion_" + voiceSuffix; }
    public String getOfferingVoice() { return "ofrenda_" + voiceSuffix; }
    public String getAwakenVoice() { return awakenVoice; }

    /** Id de la rama ("a" o "b"). */
    public String branchId(String ab) { return "a".equals(ab) ? branchA : branchB; }
    public String branchVoice(String ab) { return "a".equals(ab) ? branchAVoice : branchBVoice; }

    public Component getName() {
        return Component.translatable("tenseicraft.unique." + id + ".name");
    }

    /** Nombre tras el Despertar de rango A (Soberano del Abismo, Ojo Absoluto, Inmortal). */
    public Component getAwakenedName() {
        return Component.translatable("tenseicraft.unique." + id + ".awakened");
    }

    public Component getDisplayName(int rankIndex) {
        return rankIndex >= TIER_AWAKENED ? getAwakenedName() : getName();
    }

    public Component branchName(String ab) {
        return Component.translatable("tenseicraft.unique.branch." + branchId(ab) + ".name");
    }

    public Component branchDesc(String ab) {
        return Component.translatable("tenseicraft.unique.branch." + branchId(ab) + ".desc");
    }

    public String key(String suffix) {
        return "tenseicraft.unique." + id + "." + suffix;
    }

    @Nullable
    public static UniqueSkill byId(String id) {
        for (UniqueSkill u : values()) if (u.id.equals(id)) return u;
        return null;
    }
}
