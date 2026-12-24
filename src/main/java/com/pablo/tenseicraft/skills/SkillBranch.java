package com.pablo.tenseicraft.skills;

import net.minecraft.network.chat.Component;

/** Pestañas del árbol de habilidades. Facción, Senda y Única llegan en fases posteriores. */
public enum SkillBranch {
    MOVEMENT("movement", true),
    COMBAT("combat", true),
    PERCEPTION("perception", true),
    FACTION("faction", true),
    SENDA("senda", true),
    UNIQUE("unique", true);

    private final String id;
    private final boolean implemented;

    SkillBranch(String id, boolean implemented) {
        this.id = id;
        this.implemented = implemented;
    }

    public String getId() {
        return id;
    }

    public boolean isImplemented() {
        return implemented;
    }

    public Component getName() {
        return Component.translatable("tenseicraft.skilltree.branch." + id);
    }
}
