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
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;

/**
 * LUX — Lluvia de Espadas de Luz.
 * Invoca una ráfaga de espadas de luz que caen sobre los enemigos del área apuntada.
 * Muchos impactos rápidos de daño moderado; los objetivos quedan marcados (Glowing).
 */
public class LightSwordRainSpell extends AbstractCourtSpell {

    private static final float RANGE = 26.0F;
    private static final double RADIUS = 6.0;
    /** Máximo de VFX 3D por casteo para no saturar la red. */
    private static final int MAX_VFX = 10;

    public LightSwordRainSpell() {
        super("light_sword_rain", BladeElement.LUX, 14);
        this.baseManaCost = 65;
        this.manaCostPerLevel = 6;
        this.baseSpellPower = 4;
        this.spellPowerPerLevel = 1;
    }

    private static int swords(int spellLevel) {
        return 6 + spellLevel;
    }

    @Override
    public AnimationHolder getCastStartAnimation() {
        return SpellAnimations.ANIMATION_CONTINUOUS_OVERHEAD;
    }

    @Override
    public Optional<SoundEvent> getCastStartSound() {
        return Optional.of(SoundEvents.AMETHYST_BLOCK_RESONATE);
    }

    @Override
    public void onCast(Level level, int spellLevel, LivingEntity caster, CastSource castSource, MagicData playerMagicData) {
        if (level instanceof ServerLevel sl) {
            Vec3 center = aimPoint(level, caster, RANGE);
            float damage = scaledPower(spellLevel, caster);
            List<LivingEntity> targets = enemiesAround(level, caster, center, RADIUS);
            RandomSource random = caster.getRandom();

            int count = swords(spellLevel);
            for (int i = 0; i < count; i++) {
                Vec3 impact;
                if (!targets.isEmpty()) {
                    LivingEntity target = targets.get(random.nextInt(targets.size()));
                    if (target.isAlive()) {
                        target.invulnerableTime = 0;
                        if (hurt(target, damage, caster)) {
                            target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 100, 0, false, false));
                        }
                    }
                    impact = target.position();
                } else {
                    impact = center.add((random.nextDouble() - 0.5) * RADIUS * 2, 0, (random.nextDouble() - 0.5) * RADIUS * 2);
                }
                if (i < MAX_VFX) {
                    SpawnVfx3dPayload.sendPillar(sl, impact.x, impact.y, impact.z, color(), 0.35F, 10 + i);
                }
                sl.sendParticles(ParticleTypes.END_ROD, impact.x, impact.y + 2.5, impact.z, 6, 0.05, 1.2, 0.05, 0.0);
            }

            castCircle(sl, caster, 1.4F);
            SpawnVfx3dPayload.sendMagicCircle(sl, center.x, center.y + 8.0, center.z, 0.0F, 90.0F, color(), (float) RADIUS, 26);
            sl.playSound(null, center.x, center.y, center.z, SoundEvents.TRIDENT_RIPTIDE_3.value(), SoundSource.PLAYERS, 1.2F, 1.6F);
        }
        super.onCast(level, spellLevel, caster, castSource, playerMagicData);
    }

    @Override
    public List<MutableComponent> getUniqueInfo(int spellLevel, LivingEntity caster) {
        return List.of(
                chantLine("«Lux Gladiorum, Pluvia!»"),
                tierLine(),
                Component.translatable("ui.tenseicraft.spell_info.damage_per_hit", fmt(scaledPower(spellLevel, caster))),
                Component.translatable("ui.tenseicraft.spell_info.hits", swords(spellLevel)),
                Component.translatable("ui.tenseicraft.spell_info.radius", fmt(RADIUS))
        );
    }
}
