package com.pablo.tenseicraft.magic.court;

import com.pablo.tenseicraft.items.SpiritualSwordItem.BladeElement;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import io.redspace.ironsspellbooks.api.spells.SpellAnimations;
import io.redspace.ironsspellbooks.api.util.AnimationHolder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Magia Curativa Elemental de los Magos de la Corte (mecánica compartida por los 8 elementos).
 * <p>
 * Si el mago apunta a un aliado (jugador, miembro de party, mascota o NPC amistoso) a 16 bloques o menos,
 * lo cura a él; si no, se cura a sí mismo. Cada elemento añade un efecto secundario temático
 * en {@link #applyElementalEffect}.
 */
public abstract class AbstractElementalHealSpell extends AbstractCourtSpell {

    public static final float TARGET_RANGE = 16.0F;
    /** Los hechizos de soporte escalan menos con Espíritu que los ofensivos. */
    private static final double HEAL_SPIRIT_SCALING = 0.20D;

    protected AbstractElementalHealSpell(String id, BladeElement element) {
        super(id, element, 14);
        this.baseManaCost = 45;
        this.manaCostPerLevel = 5;
        this.baseSpellPower = 6;
        this.spellPowerPerLevel = 1;
    }

    /** Efecto temático del elemento sobre el objetivo curado. */
    protected abstract void applyElementalEffect(ServerLevel level, LivingEntity caster, LivingEntity target,
                                                 int spellLevel, float healAmount, MagicData casterMagic);

    /** Líneas extra de tooltip para describir el efecto secundario. */
    protected abstract List<MutableComponent> getElementalInfo(int spellLevel, LivingEntity caster);

    protected abstract String getChant();

    protected float healAmount(int spellLevel, LivingEntity caster) {
        return scaledPower(spellLevel, caster, HEAL_SPIRIT_SCALING, false);
    }

    /** Duración en ticks del efecto secundario, escalada por nivel. */
    protected static int effectTicks(int baseSeconds, int spellLevel) {
        return (baseSeconds + spellLevel) * 20;
    }

    @Override
    public AnimationHolder getCastStartAnimation() {
        return SpellAnimations.SELF_CAST_ANIMATION;
    }

    @Override
    public Optional<SoundEvent> getCastStartSound() {
        return Optional.of(SoundEvents.AMETHYST_BLOCK_CHIME);
    }

    /** Objetivo de curación: primero el Target elegido en la Party (▲/▼ o Alt+Scroll), si no mira/aliado/mago. */
    public static LivingEntity resolveHealTarget(Level level, LivingEntity caster) {
        if (caster instanceof net.minecraft.server.level.ServerPlayer sp) {
            LivingEntity partyTarget = com.pablo.tenseicraft.skills.SendaEffects.supportTarget(sp, TARGET_RANGE, true);
            if (partyTarget != null) {
                return partyTarget;
            }
        }
        HitResult hit = raycast(level, caster, TARGET_RANGE);
        if (hit instanceof EntityHitResult ehr && ehr.getEntity() instanceof LivingEntity living
                && living != caster && isFriendly(caster, living)) {
            return living;
        }
        return caster;
    }

    @Override
    public void onCast(Level level, int spellLevel, LivingEntity caster, CastSource castSource, MagicData playerMagicData) {
        if (level instanceof ServerLevel sl) {
            LivingEntity target = resolveHealTarget(level, caster);
            float heal = healAmount(spellLevel, caster);
            target.heal(heal);
            applyElementalEffect(sl, caster, target, spellLevel, heal, playerMagicData);

            castCircle(sl, caster, 1.2F);
            SpawnVfx3dPayload.sendHealAura(sl, target.getX(), target.getY() + 0.05D, target.getZ(), color(), 1.55F, 30);
            sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, target.getX(), target.getY() + 1.0, target.getZ(), 12, 0.4, 0.6, 0.4, 0.02);
            sl.sendParticles(ParticleTypes.HEART, target.getX(), target.getY() + 2.0, target.getZ(), 2, 0.3, 0.1, 0.3, 0.0);
            sl.playSound(null, target.getX(), target.getY(), target.getZ(),
                    SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0F, 1.5F);
        }
        super.onCast(level, spellLevel, caster, castSource, playerMagicData);
    }

    @Override
    public List<MutableComponent> getUniqueInfo(int spellLevel, LivingEntity caster) {
        List<MutableComponent> info = new ArrayList<>();
        info.add(chantLine(getChant()));
        info.add(tierLine());
        info.add(Component.translatable("ui.tenseicraft.spell_info.healing_amount", fmt(healAmount(spellLevel, caster))));
        info.add(Component.translatable("ui.tenseicraft.spell_info.heal_target_range", fmt(TARGET_RANGE)));
        info.addAll(getElementalInfo(spellLevel, caster));
        return info;
    }
}
