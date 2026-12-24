package com.pablo.tenseicraft.skills;

import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;

/** Las tres Sendas de rol. Cada jugador elige una sola, después de hablar con Jake. */
public enum Senda {
    HEALER("healer", "senda_sanador"),
    WARRIOR("warrior", "senda_guerrero"),
    GUARDIAN("guardian", "senda_guardian");

    private final String id;
    private final String voiceId;

    Senda(String id, String voiceId) {
        this.id = id;
        this.voiceId = voiceId;
    }

    public String getId() { return id; }
    public String getVoiceId() { return voiceId; }

    public Component getName() {
        return Component.translatable("tenseicraft.senda." + id + ".name");
    }

    public String key(String suffix) {
        return "tenseicraft.senda." + id + "." + suffix;
    }

    @Nullable
    public static Senda byId(String id) {
        for (Senda s : values()) if (s.id.equals(id)) return s;
        return null;
    }
}
