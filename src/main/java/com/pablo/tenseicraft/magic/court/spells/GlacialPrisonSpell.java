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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;

/**
 * GLACIES — Prisión Glacial.
 * Encierra en hielo a los enemigos de un área: los congela (escarcha + lentitud extrema).
 * Si un objetivo ya estaba congelado, la prisión estalla y le inflige daño multiplicado.
 */
public class GlacialPrisonSpell extends AbstractCourtSpell {

    private static final float RANGE = 22.0F;
    private static final float SHATTER_MULTIPLIER = 1.8F;

    public GlacialPrisonSpell() {
        super("glacial_prison", BladeElement.GLACIES, 15);
        this.baseManaCost = 70;
        this.manaCostPerLevel = 6;
        this.baseSpellPower = 10;
        this.spellPowerPerLevel = 3;
    }

    private static double radius(int spellLevel) {
        return 4.5 + spellLevel * 0.15;
    }

    private static int freezeTicks(int spellLevel) {
        return 60 + spellLevel * 6;
    }

    @Override
    public AnimationHolder getCastStartAnimation() {
        return SpellAnimations.TOUCH_GROUND_ANIMATION;
    }

    @Override
    public Optional<SoundEvent> getCastStartSound() {
        return Optional.of(SoundEvents.GLASS_BREAK);
    }

    @Override
    public void onCast(Level level, int spellLevel, LivingEntity caster, CastSource castSource, MagicData playerMagicData) {
        if (level instanceof ServerLevel sl) {
            Vec3 center = aimPoint(level, caster, RANGE);
            double radius = radius(spellLevel);
            float damage = scaledPower(spellLevel, caster);
            int freeze = freezeTicks(spellLevel);

            for (LivingEntity target : enemiesAround(level, caster, center, radius)) {
                boolean shatter = target.isFullyFrozen();
                if (hurt(target, shatter ? damage * SHATTER_MULTIPLIER : damage, caster)) {
                    target.setTicksFrozen(target.getTicksRequiredToFreeze() + freeze);
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, freeze, 6, false, true));
                    target.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, freeze, 2, false, true));
                }
                sl.sendParticles(ParticleTypes.SNOWFLAKE, target.getX(), target.getY() + 1.0, target.getZ(),
                        shatter ? 40 : 18, 0.4, 0.8, 0.4, shatter ? 0.25 : 0.05);
                if (shatter) {
                    sl.playSound(null, target.getX(), target.getY(), target.getZ(),
                            SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.2F, 0.7F);
                }
            }

            castCircle(sl, caster, 1.5F);
            SpawnVfx3dPayload.sendMagicCircle(sl, center.x, center.y + 0.05, center.z, 0.0F, 90.0F, color(), (float) radius, 30);
            SpawnVfx3dPayload.sendShockwave(sl, center.x, center.y + 0.2, center.z, color(), (float) radius, 16);
            sl.sendParticles(ParticleTypes.SNOWFLAKE, center.x, center.y + 0.5, center.z, 90, radius * 0.45, 0.5, radius * 0.45, 0.04);
            sl.playSound(null, center.x, center.y, center.z, SoundEvents.POWDER_SNOW_PLACE, SoundSource.PLAYERS, 1.5F, 0.6F);
        }
        super.onCast(level, spellLevel, caster, castSource, playerMagicData);
    }

    @Override
    public List<MutableComponent> getUniqueInfo(int spellLevel, LivingEntity caster) {
        float damage = scaledPower(spellLevel, caster);
        return List.of(
                chantLine("«Glacies Carcer, Claudere!»"),
                tierLine(),
                Component.translatable("ui.tenseicraft.spell_info.damage", fmt(damage)),
                Component.translatable("ui.tenseicraft.spell_info.shatter_damage", fmt(damage * SHATTER_MULTIPLIER)),
                Component.translatable("ui.tenseicraft.spell_info.radius", fmt(radius(spellLevel))),
                Component.translatable("ui.tenseicraft.spell_info.freeze_duration", fmt(freezeTicks(spellLevel) / 20.0))
        );
    }
}
