package com.pablo.tenseicraft.entities;

import net.minecraft.network.chat.Component;

public enum CompanionStance {
    FOLLOW(0, "tenseicraft.companion.stance.follow", "tenseicraft.companion.stance.follow.btn"),
    WANDER_BASE(1, "tenseicraft.companion.stance.wander_base", "tenseicraft.companion.stance.wander_base.btn"),
    STAY_GUARD(2, "tenseicraft.companion.stance.stay_guard", "tenseicraft.companion.stance.stay_guard.btn");

    private final int id;
    private final String displayKey;
    private final String buttonKey;

    CompanionStance(int id, String displayKey, String buttonKey) {
        this.id = id;
        this.displayKey = displayKey;
        this.buttonKey = buttonKey;
    }

    public int getId() {
        return id;
    }

    public Component getDisplayNameComponent() {
        return Component.translatable(displayKey);
    }

    public String getDisplayName() {
        return getDisplayNameComponent().getString();
    }

    public Component getButtonLabelComponent() {
        return Component.translatable(buttonKey);
    }

    public static CompanionStance fromId(int id) {
        for (CompanionStance stance : values()) {
            if (stance.id == id) {
                return stance;
            }
        }
        return FOLLOW;
    }
}

