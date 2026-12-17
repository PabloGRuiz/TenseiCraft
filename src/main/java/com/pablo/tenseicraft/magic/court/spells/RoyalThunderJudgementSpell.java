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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * FULGUR — Juicio del Relámpago Real.
 * Descarga varios rayos reales sobre los enemigos más cercanos al punto apuntado,
 * dejándolos paralizados un instante (lentitud extrema + debilidad).
 */
public class RoyalThunderJudgementSpell extends AbstractCourtSpell {

    private static final float RANGE = 28.0F;
    private static final double RADIUS = 7.0;

    public RoyalThunderJudgementSpell() {
        super("royal_thunder_judgement", BladeElement.FULGUR, 15);
        this.baseManaCost = 70;
        this.manaCostPerLevel = 6;
        this.baseSpellPower = 9;
        this.spellPowerPerLevel = 2;
    }

    private static int strikes(int spellLevel) {
        return 3 + spellLevel / 3;
    }

    private static int paralysisTicks(int spellLevel) {
        return 30 + spellLevel * 3;
    }

    @Override
    public AnimationHolder getCastStartAnimation() {
        return SpellAnimations.CHARGE_RAISED_HAND;
    }

    @Override
    public Optional<SoundEvent> getCastStartSound() {
        return Optional.of(SoundEvents.TRIDENT_THUNDER.value());
    }

    @Override
    public void onCast(Level level, int spellLevel, LivingEntity caster, CastSource castSource, MagicData playerMagicData) {
        if (level instanceof ServerLevel sl) {
            Vec3 center = aimPoint(level, caster, RANGE);
            float damage = scaledPower(spellLevel, caster);
            int paralysis = paralysisTicks(spellLevel);

            List<LivingEntity> targets = enemiesAround(level, caster, center, RADIUS);
            targets.sort(Comparator.comparingDouble(e -> e.position().distanceToSqr(center)));

            int bolts = strikes(spellLevel);
            if (targets.isEmpty()) {
                strikeVisual(sl, center);
            }
            // Si hay menos enemigos que rayos, los sobrantes vuelven a caer sobre los objetivos ya marcados.
            for (int i = 0; i < bolts && !targets.isEmpty(); i++) {
                LivingEntity target = targets.get(i % targets.size());
                if (!target.isAlive()) continue;
                target.invulnerableTime = 0;
                if (hurt(target, damage, caster)) {
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, paralysis, 9, false, true));
                    target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, paralysis, 1, false, true));
                }
                strikeVisual(sl, target.position());
            }

            castCircle(sl, caster, 1.5F);
            SpawnVfx3dPayload.sendMagicCircle(sl, center.x, center.y + 6.0, center.z, 0.0F, 90.0F, color(), 3.5F, 22);
        }
        super.onCast(level, spellLevel, caster, castSource, playerMagicData);
    }

    private void strikeVisual(ServerLevel sl, Vec3 pos) {
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(sl);
        if (bolt != null) {
            bolt.moveTo(pos.x, pos.y, pos.z);
            bolt.setVisualOnly(true); // El daño lo aplica el hechizo: el rayo no incendia ni daña aliados.
            sl.addFreshEntity(bolt);
        }
        SpawnVfx3dPayload.sendPillar(sl, pos.x, pos.y, pos.z, color(), 0.9F, 12);
        sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.x, pos.y + 1.0, pos.z, 30, 0.5, 0.8, 0.5, 0.2);
    }

    @Override
    public List<MutableComponent> getUniqueInfo(int spellLevel, LivingEntity caster) {
        return List.of(
                chantLine("«Fulgur Regis, Iudicium!»"),
                tierLine(),
                Component.translatable("ui.tenseicraft.spell_info.damage_per_hit", fmt(scaledPower(spellLevel, caster))),
                Component.translatable("ui.tenseicraft.spell_info.hits", strikes(spellLevel)),
                Component.translatable("ui.tenseicraft.spell_info.paralysis_duration", fmt(paralysisTicks(spellLevel) / 20.0))
        );
    }
}
