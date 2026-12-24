package com.pablo.tenseicraft.magic;

import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.magic.court.CourtSpells;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Técnicas de las espadas Antimagia. Aparecen en la rueda de hechizos según la hoja empuñada (3 por hoja)
 * y, desde 1000 de Afinidad, la Forma Negra en todas. No son magia: no cuestan maná y la ejecución vive
 * en {@link AntiMagicAbilities}.
 */
public enum AntiMagicAbility {
    // Matademonios
    HEAVY_SLASH("antimagic_heavy_slash", AntiMagicBlade.HEAVY, AntiMagic.SLASH_AFFINITY, 6),
    CHARGE("antimagic_charge", AntiMagicBlade.HEAVY, 0, 8),
    SEISMIC_SLAM("antimagic_seismic_slam", AntiMagicBlade.HEAVY, AntiMagic.WARD_AFFINITY, 14),
    // Rasgavelos
    SWIFT_SLASH("antimagic_swift_slash", AntiMagicBlade.SWIFT, AntiMagic.SLASH_AFFINITY, 3),
    VEIL_STEP("antimagic_veil_step", AntiMagicBlade.SWIFT, 0, 5),
    BLADE_DANCE("antimagic_blade_dance", AntiMagicBlade.SWIFT, AntiMagic.WARD_AFFINITY, 12),
    // Quiebraeclipse
    BREAKER_SLASH("antimagic_breaker_slash", AntiMagicBlade.BREAKER, AntiMagic.SLASH_AFFINITY, 5),
    ECLIPSE_CUT("antimagic_eclipse_cut", AntiMagicBlade.BREAKER, 0, 7),
    SENTENCE("antimagic_sentence", AntiMagicBlade.BREAKER, AntiMagic.WARD_AFFINITY, 18),
    // Todas las hojas
    BLACK_FORM("antimagic_black_form", null, AntiMagic.BLACK_FORM_AFFINITY, 90);

    private final String id;
    @Nullable
    private final AntiMagicBlade blade;
    private final int requiredAffinity;
    private final int cooldownSeconds;

    AntiMagicAbility(String id, @Nullable AntiMagicBlade blade, int requiredAffinity, int cooldownSeconds) {
        this.id = id;
        this.blade = blade;
        this.requiredAffinity = requiredAffinity;
        this.cooldownSeconds = cooldownSeconds;
    }

    public String getId() {
        return id;
    }

    /** Hoja a la que pertenece; null si la comparten todas (Forma Negra). */
    @Nullable
    public AntiMagicBlade getBlade() {
        return blade;
    }

    public int getRequiredAffinity() {
        return requiredAffinity;
    }

    public int getCooldownSeconds() {
        return cooldownSeconds;
    }

    public boolean isSlash() {
        return this == HEAVY_SLASH || this == SWIFT_SLASH || this == BREAKER_SLASH;
    }

    public AbstractSpell getSpell() {
        return CourtSpells.ANTIMAGIC_ABILITIES.get(this).get();
    }

    public String getSpellId() {
        return "tenseicraft:" + id;
    }

    public boolean isUnlocked(PlayerRpgData data) {
        return data != null && data.getGrimoireAffinity() >= requiredAffinity;
    }

    @Nullable
    public static AntiMagicAbility bySpellId(String spellId) {
        if (spellId == null) return null;
        for (AntiMagicAbility a : values()) {
            if (a.getSpellId().equals(spellId)) return a;
        }
        return null;
    }

    @Nullable
    public static AntiMagicAbility byId(String id) {
        for (AntiMagicAbility a : values()) {
            if (a.id.equals(id)) return a;
        }
        return null;
    }

    /** Páginas del Grimorio Antimagia para la hoja dada: sus técnicas desbloqueadas y la Forma Negra. */
    public static List<AbstractSpell> unlockedSpells(PlayerRpgData data, AntiMagicBlade blade) {
        List<AbstractSpell> result = new ArrayList<>();
        for (AntiMagicAbility a : values()) {
            if ((a.blade == null || a.blade == blade) && a.isUnlocked(data)) {
                result.add(a.getSpell());
            }
        }
        return result;
    }
}
