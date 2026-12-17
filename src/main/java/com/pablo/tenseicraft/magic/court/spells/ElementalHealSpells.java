package com.pablo.tenseicraft.magic.court.spells;

import com.pablo.tenseicraft.items.SpiritualSwordItem.BladeElement;
import com.pablo.tenseicraft.magic.court.AbstractElementalHealSpell;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/**
 * Las 8 variantes de Magia Curativa Elemental (una por Elemento Espiritual).
 * Todas comparten la mecánica de {@link AbstractElementalHealSpell}; solo cambia el efecto secundario.
 */
public final class ElementalHealSpells {

    private ElementalHealSpells() {}

    private static MutableComponent effectLine(String spellId, Object... args) {
        return Component.translatable("ui.tenseicraft.spell_info." + spellId + ".effect", args);
    }

    private static String seconds(int ticks) {
        return String.valueOf(ticks / 20);
    }

    // ---------------------------------------------------------------------
    // IGNIS — Llama Cauterizante: purga efectos negativos y otorga Resistencia al Fuego.
    // ---------------------------------------------------------------------
    public static final class CauterizingFlame extends AbstractElementalHealSpell {
        public CauterizingFlame() {
            super("cauterizing_flame", BladeElement.IGNIS);
        }

        @Override
        protected void applyElementalEffect(ServerLevel level, LivingEntity caster, LivingEntity target,
                                            int spellLevel, float healAmount, MagicData casterMagic) {
            List<Holder<MobEffect>> harmful = new ArrayList<>();
            for (MobEffectInstance inst : target.getActiveEffects()) {
                if (inst.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
                    harmful.add(inst.getEffect());
                }
            }
            harmful.forEach(target::removeEffect);
            target.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, effectTicks(10, spellLevel), 0));
            level.sendParticles(ParticleTypes.FLAME, target.getX(), target.getY() + 1.0, target.getZ(), 20, 0.4, 0.7, 0.4, 0.03);
        }

        @Override
        protected List<MutableComponent> getElementalInfo(int spellLevel, LivingEntity caster) {
            return List.of(effectLine(getSpellName(), seconds(effectTicks(10, spellLevel))));
        }

        @Override
        protected String getChant() {
            return "«Ignis Sanans, Purgare!»";
        }
    }

    // ---------------------------------------------------------------------
    // FULGUR — Chispa Vital: Velocidad II.
    // ---------------------------------------------------------------------
    public static final class VitalSpark extends AbstractElementalHealSpell {
        public VitalSpark() {
            super("vital_spark", BladeElement.FULGUR);
        }

        @Override
        protected void applyElementalEffect(ServerLevel level, LivingEntity caster, LivingEntity target,
                                            int spellLevel, float healAmount, MagicData casterMagic) {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, effectTicks(6, spellLevel), 1));
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, target.getX(), target.getY() + 1.0, target.getZ(), 25, 0.4, 0.7, 0.4, 0.15);
        }

        @Override
        protected List<MutableComponent> getElementalInfo(int spellLevel, LivingEntity caster) {
            return List.of(effectLine(getSpellName(), seconds(effectTicks(6, spellLevel))));
        }

        @Override
        protected String getChant() {
            return "«Fulgur Vitae, Excitare!»";
        }
    }

    // ---------------------------------------------------------------------
    // GLACIES — Velo de Escarcha: Absorción (II desde nivel 6).
    // ---------------------------------------------------------------------
    public static final class FrostVeil extends AbstractElementalHealSpell {
        public FrostVeil() {
            super("frost_veil", BladeElement.GLACIES);
        }

        private static int amplifier(int spellLevel) {
            return spellLevel >= 6 ? 1 : 0;
        }

        @Override
        protected void applyElementalEffect(ServerLevel level, LivingEntity caster, LivingEntity target,
                                            int spellLevel, float healAmount, MagicData casterMagic) {
            target.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, effectTicks(20, spellLevel), amplifier(spellLevel)));
            level.sendParticles(ParticleTypes.SNOWFLAKE, target.getX(), target.getY() + 1.0, target.getZ(), 25, 0.4, 0.7, 0.4, 0.03);
        }

        @Override
        protected List<MutableComponent> getElementalInfo(int spellLevel, LivingEntity caster) {
            return List.of(effectLine(getSpellName(), amplifier(spellLevel) + 1, seconds(effectTicks(20, spellLevel))));
        }

        @Override
        protected String getChant() {
            return "«Glacies Velamen, Tegere!»";
        }
    }

    // ---------------------------------------------------------------------
    // UMBRA — Abrazo de Sombras: Invisibilidad breve + Velocidad I.
    // ---------------------------------------------------------------------
    public static final class ShadowEmbrace extends AbstractElementalHealSpell {
        public ShadowEmbrace() {
            super("shadow_embrace", BladeElement.UMBRA);
        }

        private static int invisTicks(int spellLevel) {
            return (3 + spellLevel / 2) * 20;
        }

        @Override
        protected void applyElementalEffect(ServerLevel level, LivingEntity caster, LivingEntity target,
                                            int spellLevel, float healAmount, MagicData casterMagic) {
            target.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, invisTicks(spellLevel), 0));
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, effectTicks(5, spellLevel), 0));
            level.sendParticles(ParticleTypes.LARGE_SMOKE, target.getX(), target.getY() + 0.8, target.getZ(), 20, 0.4, 0.6, 0.4, 0.02);
        }

        @Override
        protected List<MutableComponent> getElementalInfo(int spellLevel, LivingEntity caster) {
            return List.of(effectLine(getSpellName(), seconds(invisTicks(spellLevel)), seconds(effectTicks(5, spellLevel))));
        }

        @Override
        protected String getChant() {
            return "«Umbra Amplexus, Celare!»";
        }
    }

    // ---------------------------------------------------------------------
    // LUX — Gracia Radiante: cura también a los aliados cercanos al objetivo (50%).
    // ---------------------------------------------------------------------
    public static final class RadiantGrace extends AbstractElementalHealSpell {
        private static final double AREA_RADIUS = 6.0;
        private static final float AREA_FACTOR = 0.5F;

        public RadiantGrace() {
            super("radiant_grace", BladeElement.LUX);
        }

        @Override
        protected void applyElementalEffect(ServerLevel level, LivingEntity caster, LivingEntity target,
                                            int spellLevel, float healAmount, MagicData casterMagic) {
            AABB area = target.getBoundingBox().inflate(AREA_RADIUS);
            for (LivingEntity ally : level.getEntitiesOfClass(LivingEntity.class, area,
                    e -> e != target && isFriendly(caster, e))) {
                ally.heal(healAmount * AREA_FACTOR);
                level.sendParticles(ParticleTypes.END_ROD, ally.getX(), ally.getY() + 1.0, ally.getZ(), 6, 0.3, 0.5, 0.3, 0.02);
            }
            SpawnVfx3dPayload.sendShockwave(level, target.getX(), target.getY() + 0.1, target.getZ(), color(), (float) AREA_RADIUS, 16);
        }

        @Override
        protected List<MutableComponent> getElementalInfo(int spellLevel, LivingEntity caster) {
            return List.of(effectLine(getSpellName(), (int) (AREA_FACTOR * 100), fmt(AREA_RADIUS)));
        }

        @Override
        protected String getChant() {
            return "«Lux Gratiae, Diffundere!»";
        }
    }

    // ---------------------------------------------------------------------
    // NATURA — Brote Vital: Regeneración prolongada.
    // ---------------------------------------------------------------------
    public static final class VerdantBloom extends AbstractElementalHealSpell {
        public VerdantBloom() {
            super("verdant_bloom", BladeElement.NATURA);
        }

        private static int amplifier(int spellLevel) {
            return spellLevel >= 7 ? 1 : 0;
        }

        @Override
        protected void applyElementalEffect(ServerLevel level, LivingEntity caster, LivingEntity target,
                                            int spellLevel, float healAmount, MagicData casterMagic) {
            target.addEffect(new MobEffectInstance(MobEffects.REGENERATION, effectTicks(12, spellLevel), amplifier(spellLevel)));
            level.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR, target.getX(), target.getY() + 1.2, target.getZ(), 25, 0.5, 0.6, 0.5, 0.02);
        }

        @Override
        protected List<MutableComponent> getElementalInfo(int spellLevel, LivingEntity caster) {
            return List.of(effectLine(getSpellName(), amplifier(spellLevel) + 1, seconds(effectTicks(12, spellLevel))));
        }

        @Override
        protected String getChant() {
            return "«Natura Florens, Renasci!»";
        }
    }

    // ---------------------------------------------------------------------
    // SANGUIS — Pacto de Sangre: Fuerza I.
    // ---------------------------------------------------------------------
    public static final class BloodPact extends AbstractElementalHealSpell {
        public BloodPact() {
            super("blood_pact", BladeElement.SANGUIS);
        }

        @Override
        protected void applyElementalEffect(ServerLevel level, LivingEntity caster, LivingEntity target,
                                            int spellLevel, float healAmount, MagicData casterMagic) {
            target.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, effectTicks(10, spellLevel), 0));
            level.sendParticles(ParticleTypes.DAMAGE_INDICATOR, target.getX(), target.getY() + 1.0, target.getZ(), 10, 0.4, 0.6, 0.4, 0.05);
        }

        @Override
        protected List<MutableComponent> getElementalInfo(int spellLevel, LivingEntity caster) {
            return List.of(effectLine(getSpellName(), seconds(effectTicks(10, spellLevel))));
        }

        @Override
        protected String getChant() {
            return "«Sanguis Foedus, Roborare!»";
        }
    }

    // ---------------------------------------------------------------------
    // ARCANA — Tejido de Maná: Resistencia I + recuperación ligera de maná.
    // ---------------------------------------------------------------------
    public static final class ManaWeave extends AbstractElementalHealSpell {
        public ManaWeave() {
            super("mana_weave", BladeElement.ARCANA);
        }

        private static float manaRestore(int spellLevel) {
            return 8.0F + spellLevel * 2.0F;
        }

        @Override
        protected void applyElementalEffect(ServerLevel level, LivingEntity caster, LivingEntity target,
                                            int spellLevel, float healAmount, MagicData casterMagic) {
            target.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, effectTicks(8, spellLevel), 0));
            // El maná va al objetivo si es un jugador; si cura a un NPC o a sí mismo, lo recupera el mago.
            MagicData receiver = (target instanceof Player && target != caster)
                    ? MagicData.getPlayerMagicData(target)
                    : casterMagic;
            if (receiver != null) {
                receiver.addMana(manaRestore(spellLevel));
            }
            level.sendParticles(ParticleTypes.ENCHANT, target.getX(), target.getY() + 1.2, target.getZ(), 30, 0.4, 0.7, 0.4, 0.5);
        }

        @Override
        protected List<MutableComponent> getElementalInfo(int spellLevel, LivingEntity caster) {
            return List.of(
                    effectLine(getSpellName(), seconds(effectTicks(8, spellLevel))),
                    Component.translatable("ui.tenseicraft.spell_info.mana_restore", (int) manaRestore(spellLevel))
            );
        }

        @Override
        protected String getChant() {
            return "«Arcana Textura, Reficere!»";
        }
    }
}
