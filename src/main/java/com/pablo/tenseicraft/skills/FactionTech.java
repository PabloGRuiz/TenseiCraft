package com.pablo.tenseicraft.skills;

import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.magic.AntiMagic;
import net.minecraft.network.chat.Component;

/**
 * Técnicas principales de facción que se mejoran en la pestaña Facción. Se siguen desbloqueando como siempre;
 * la pestaña solo muestra las que el jugador ya tiene.
 */
public enum FactionTech {
    /** Segadores: Resonancia Espiritual (se marca al lanzarla por primera vez). */
    RESONANCE("resonance"),
    /** Magos de la Corte: Mana Zone (la enseña el Hechicero Anciano). */
    MANA_ZONE("mana_zone"),
    /** Camino de la Antimagia: Forma Negra (afinidad 1000). */
    BLACK_FORM("black_form"),
    /** Almas Densas: Furia Primordial (entrenada con Redfox). */
    PRIMORDIAL_FURY("primordial_fury");

    /** Marca guardada en el árbol la primera vez que se lanza la Resonancia. */
    public static final String RESONANCE_FLAG = "faction_resonance";

    private final String id;

    FactionTech(String id) {
        this.id = id;
    }

    public String getId() { return id; }

    public Component getName() {
        return Component.translatable("tenseicraft.skilltree.faction." + id);
    }

    public boolean has(PlayerRpgData data) {
        return switch (this) {
            case RESONANCE -> !data.isDenseSoul() && data.getSkillTree().isUnlockedFlag(RESONANCE_FLAG);
            case MANA_ZONE -> data.hasManaZoneUnlocked();
            case BLACK_FORM -> data.isAntiMagicMage() && data.getGrimoireAffinity() >= AntiMagic.BLACK_FORM_AFFINITY;
            case PRIMORDIAL_FURY -> data.isDenseSoul() && data.isPrimordialFuryTrained();
        };
    }
}
