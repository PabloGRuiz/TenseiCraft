package com.pablo.tenseicraft.magic.court.spells;

import com.pablo.tenseicraft.items.SpiritualSwordItem.BladeElement;
import com.pablo.tenseicraft.magic.court.AbstractCourtSpell;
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
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;

/**
 * IGNIS — Supernova Solar.
 * Condensa un sol en miniatura en el punto apuntado (hasta 24 bloques) que estalla en área,
 * incendiando con fuerza a todos los enemigos alcanzados.
 */
public class SolarSupernovaSpell extends AbstractCourtSpell {

    private static final float RANGE = 24.0F;

    public SolarSupernovaSpell() {
        super("solar_supernova", BladeElement.IGNIS, 16);
        this.baseManaCost = 70;
        this.manaCostPerLevel = 6;
        this.baseSpellPower = 12;
        this.spellPowerPerLevel = 3;
    }

    private static double radius(int spellLevel) {
        return 4.0 + spellLevel * 0.2;
    }

    private static int burnTicks(int spellLevel) {
        return 120 + spellLevel * 10;
    }

    @Override
    public AnimationHolder getCastStartAnimation() {
        return SpellAnimations.ANIMATION_CHARGED_CAST;
    }

    @Override
    public Optional<SoundEvent> getCastStartSound() {
        return Optional.of(SoundEvents.BLAZE_SHOOT);
    }

    @Override
    public void onCast(Level level, int spellLevel, LivingEntity caster, CastSource castSource, MagicData playerMagicData) {
        if (level instanceof ServerLevel sl) {
            Vec3 center = aimPoint(level, caster, RANGE);
            double radius = radius(spellLevel);
            float damage = scaledPower(spellLevel, caster);

            for (LivingEntity target : enemiesAround(level, caster, center, radius)) {
                double falloff = 1.0 - 0.4 * (target.position().distanceTo(center) / radius);
                if (hurt(target, (float) (damage * falloff), caster)) {
                    target.igniteForTicks(burnTicks(spellLevel));
                }
            }

            castCircle(sl, caster, 1.6F);
            SpawnVfx3dPayload.sendShockwave(sl, center.x, center.y + 0.2, center.z, color(), (float) radius, 18);
            SpawnVfx3dPayload.sendPillar(sl, center.x, center.y, center.z, color(), 1.4F, 20);
            sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, center.x, center.y + 0.5, center.z, 1, 0, 0, 0, 0);
            sl.sendParticles(ParticleTypes.FLAME, center.x, center.y + 0.6, center.z, 80, radius * 0.4, 0.6, radius * 0.4, 0.08);
            sl.sendParticles(ParticleTypes.LAVA, center.x, center.y + 0.6, center.z, 20, radius * 0.3, 0.3, radius * 0.3, 0.1);
            sl.playSound(null, center.x, center.y, center.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.4F, 0.8F);
        }
        super.onCast(level, spellLevel, caster, castSource, playerMagicData);
    }

    @Override
    public List<MutableComponent> getUniqueInfo(int spellLevel, LivingEntity caster) {
        return List.of(
                chantLine("«Sol Invictus, Supernova!»"),
                tierLine(),
                Component.translatable("ui.tenseicraft.spell_info.damage", fmt(scaledPower(spellLevel, caster))),
                Component.translatable("ui.tenseicraft.spell_info.radius", fmt(radius(spellLevel))),
                Component.translatable("ui.tenseicraft.spell_info.burn_duration", fmt(burnTicks(spellLevel) / 20.0))
        );
    }
}
