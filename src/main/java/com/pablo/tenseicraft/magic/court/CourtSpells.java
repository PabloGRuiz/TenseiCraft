package com.pablo.tenseicraft.magic.court;

import com.pablo.tenseicraft.magic.AntiMagicBlade;
import com.pablo.tenseicraft.magic.court.spells.AntiMagicDrawSpell;
import com.pablo.tenseicraft.magic.court.spells.ThresholdKeySpell;
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.items.SpiritualSwordItem.BladeElement;
import com.pablo.tenseicraft.magic.court.spells.AbyssalRendSpell;
import com.pablo.tenseicraft.magic.court.spells.CrimsonScytheSpell;
import com.pablo.tenseicraft.magic.court.spells.ElementalHealSpells;
import com.pablo.tenseicraft.magic.court.spells.GlacialPrisonSpell;
import com.pablo.tenseicraft.magic.court.spells.GrimoireSupremeJudgementSpell;
import com.pablo.tenseicraft.magic.court.spells.LightSwordRainSpell;
import com.pablo.tenseicraft.magic.court.spells.RoyalThunderJudgementSpell;
import com.pablo.tenseicraft.magic.court.spells.SolarSupernovaSpell;
import com.pablo.tenseicraft.magic.court.spells.StellarRuneBarrageSpell;
import com.pablo.tenseicraft.magic.court.spells.SupernovaOfAstralisSpell;
import com.pablo.tenseicraft.magic.court.spells.ThornMawSpell;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Hechizos exclusivos de los Magos de la Corte: 1 ofensivo único + 1 curativo por Elemento Espiritual.
 * Se desbloquean en el Grimorio Personal desde {@code GrimoireElementHelper#tryGrantCourtSignatureSpells}.
 */
public final class CourtSpells {

    public static final DeferredRegister<AbstractSpell> SPELLS =
            DeferredRegister.create(SpellRegistry.SPELL_REGISTRY_KEY, TenseiCraftMod.MOD_ID);

    // =========================================================================
    // HECHIZOS OFENSIVOS ÚNICOS (Rango B)
    // =========================================================================
    public static final DeferredHolder<AbstractSpell, SolarSupernovaSpell> SOLAR_SUPERNOVA =
            SPELLS.register("solar_supernova", SolarSupernovaSpell::new);
    public static final DeferredHolder<AbstractSpell, RoyalThunderJudgementSpell> ROYAL_THUNDER_JUDGEMENT =
            SPELLS.register("royal_thunder_judgement", RoyalThunderJudgementSpell::new);
    public static final DeferredHolder<AbstractSpell, GlacialPrisonSpell> GLACIAL_PRISON =
            SPELLS.register("glacial_prison", GlacialPrisonSpell::new);
    public static final DeferredHolder<AbstractSpell, AbyssalRendSpell> ABYSSAL_REND =
            SPELLS.register("abyssal_rend", AbyssalRendSpell::new);
    public static final DeferredHolder<AbstractSpell, LightSwordRainSpell> LIGHT_SWORD_RAIN =
            SPELLS.register("light_sword_rain", LightSwordRainSpell::new);
    public static final DeferredHolder<AbstractSpell, ThornMawSpell> THORN_MAW =
            SPELLS.register("thorn_maw", ThornMawSpell::new);
    public static final DeferredHolder<AbstractSpell, CrimsonScytheSpell> CRIMSON_SCYTHE =
            SPELLS.register("crimson_scythe", CrimsonScytheSpell::new);
    public static final DeferredHolder<AbstractSpell, StellarRuneBarrageSpell> STELLAR_RUNE_BARRAGE =
            SPELLS.register("stellar_rune_barrage", StellarRuneBarrageSpell::new);

    // =========================================================================
    // MAGIA CURATIVA ELEMENTAL (Manto de Caballero Mágico o Rango C)
    // =========================================================================
    public static final DeferredHolder<AbstractSpell, ElementalHealSpells.CauterizingFlame> CAUTERIZING_FLAME =
            SPELLS.register("cauterizing_flame", ElementalHealSpells.CauterizingFlame::new);
    public static final DeferredHolder<AbstractSpell, ElementalHealSpells.VitalSpark> VITAL_SPARK =
            SPELLS.register("vital_spark", ElementalHealSpells.VitalSpark::new);
    public static final DeferredHolder<AbstractSpell, ElementalHealSpells.FrostVeil> FROST_VEIL =
            SPELLS.register("frost_veil", ElementalHealSpells.FrostVeil::new);
    public static final DeferredHolder<AbstractSpell, ElementalHealSpells.ShadowEmbrace> SHADOW_EMBRACE =
            SPELLS.register("shadow_embrace", ElementalHealSpells.ShadowEmbrace::new);
    public static final DeferredHolder<AbstractSpell, ElementalHealSpells.RadiantGrace> RADIANT_GRACE =
            SPELLS.register("radiant_grace", ElementalHealSpells.RadiantGrace::new);
    public static final DeferredHolder<AbstractSpell, ElementalHealSpells.VerdantBloom> VERDANT_BLOOM =
            SPELLS.register("verdant_bloom", ElementalHealSpells.VerdantBloom::new);
    public static final DeferredHolder<AbstractSpell, ElementalHealSpells.BloodPact> BLOOD_PACT =
            SPELLS.register("blood_pact", ElementalHealSpells.BloodPact::new);
    public static final DeferredHolder<AbstractSpell, ElementalHealSpells.ManaWeave> MANA_WEAVE =
            SPELLS.register("mana_weave", ElementalHealSpells.ManaWeave::new);

    // =========================================================================
    // ULTIMATE DEL GRIMORIO (Afinidad 1000) — adaptativa al elemento del mago
    // =========================================================================
    public static final DeferredHolder<AbstractSpell, GrimoireSupremeJudgementSpell> GRIMOIRE_SUPREME_JUDGEMENT =
            SPELLS.register("grimoire_supreme_judgement", GrimoireSupremeJudgementSpell::new);

    // =========================================================================
    // RECOMPENSA DE LA BRECHA DE CIUDAD VEGA — universal, enciende el Portal del Abismo
    // =========================================================================
    public static final DeferredHolder<AbstractSpell, ThresholdKeySpell> THRESHOLD_KEY =
            SPELLS.register("threshold_key", ThresholdKeySpell::new);

    // =========================================================================
    // RECOMPENSA DE VESPERION (Orden del Eclipse) — universal, la luz de Astralis
    // =========================================================================
    public static final DeferredHolder<AbstractSpell, SupernovaOfAstralisSpell> SUPERNOVA_OF_ASTRALIS =
            SPELLS.register("supernova_of_astralis", SupernovaOfAstralisSpell::new);

    // =========================================================================
    // PÁGINAS DEL GRIMORIO ANTIMAGIA — cada una saca una de sus espadas
    // =========================================================================
    public static final DeferredHolder<AbstractSpell, AntiMagicDrawSpell> DRAW_DEMON_SLAYER =
            SPELLS.register("draw_demon_slayer", () -> new AntiMagicDrawSpell("draw_demon_slayer", AntiMagicBlade.HEAVY));
    public static final DeferredHolder<AbstractSpell, AntiMagicDrawSpell> DRAW_VEILRENDER =
            SPELLS.register("draw_veilrender", () -> new AntiMagicDrawSpell("draw_veilrender", AntiMagicBlade.SWIFT));
    public static final DeferredHolder<AbstractSpell, AntiMagicDrawSpell> DRAW_ECLIPSE_BREAKER =
            SPELLS.register("draw_eclipse_breaker", () -> new AntiMagicDrawSpell("draw_eclipse_breaker", AntiMagicBlade.BREAKER));

    // =========================================================================
    // TÉCNICAS DE LAS ESPADAS ANTIMAGIA — la rueda muestra las de la hoja empuñada
    // =========================================================================
    public static final java.util.Map<com.pablo.tenseicraft.magic.AntiMagicAbility,
            DeferredHolder<AbstractSpell, com.pablo.tenseicraft.magic.court.spells.AntiMagicAbilitySpell>> ANTIMAGIC_ABILITIES =
            new java.util.EnumMap<>(com.pablo.tenseicraft.magic.AntiMagicAbility.class);

    static {
        for (com.pablo.tenseicraft.magic.AntiMagicAbility ability : com.pablo.tenseicraft.magic.AntiMagicAbility.values()) {
            ANTIMAGIC_ABILITIES.put(ability, SPELLS.register(ability.getId(),
                    () -> new com.pablo.tenseicraft.magic.court.spells.AntiMagicAbilitySpell(ability)));
        }
    }

    private CourtSpells() {}

    /** Hechizo ofensivo único del elemento (null para NONE). */
    public static AbstractSpell getSignatureSpell(BladeElement element) {
        if (element == null) return null;
        return switch (element) {
            case IGNIS -> SOLAR_SUPERNOVA.get();
            case FULGUR -> ROYAL_THUNDER_JUDGEMENT.get();
            case GLACIES -> GLACIAL_PRISON.get();
            case UMBRA -> ABYSSAL_REND.get();
            case LUX -> LIGHT_SWORD_RAIN.get();
            case NATURA -> THORN_MAW.get();
            case SANGUIS -> CRIMSON_SCYTHE.get();
            case ARCANA -> STELLAR_RUNE_BARRAGE.get();
            default -> null;
        };
    }

    /** Hechizo curativo elemental (null para NONE). */
    public static AbstractSpell getHealSpell(BladeElement element) {
        if (element == null) return null;
        return switch (element) {
            case IGNIS -> CAUTERIZING_FLAME.get();
            case FULGUR -> VITAL_SPARK.get();
            case GLACIES -> FROST_VEIL.get();
            case UMBRA -> SHADOW_EMBRACE.get();
            case LUX -> RADIANT_GRACE.get();
            case NATURA -> VERDANT_BLOOM.get();
            case SANGUIS -> BLOOD_PACT.get();
            case ARCANA -> MANA_WEAVE.get();
            default -> null;
        };
    }
}
