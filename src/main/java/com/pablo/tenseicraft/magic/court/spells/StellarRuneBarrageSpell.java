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

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * ARCANA — Descarga Rúnica Estelar.
 * Inscribe varias runas estelares que se disparan contra los enemigos cercanos al punto apuntado.
 * Cada runa golpea a un objetivo distinto (repitiendo si faltan) y explota dañando a su alrededor.
 */
public class StellarRuneBarrageSpell extends AbstractCourtSpell {

    private static final float RANGE = 24.0F;
    private static final double SEARCH_RADIUS = 9.0;
    private static final double SPLASH_RADIUS = 2.5;
    private static final float SPLASH_FACTOR = 0.5F;

    public StellarRuneBarrageSpell() {
        super("stellar_rune_barrage", BladeElement.ARCANA, 14);
        this.baseManaCost = 65;
        this.manaCostPerLevel = 6;
        this.baseSpellPower = 7;
        this.spellPowerPerLevel = 2;
    }

    private static int runes(int spellLevel) {
        return 3 + spellLevel / 2;
    }

    @Override
    public AnimationHolder getCastStartAnimation() {
        return SpellAnimations.ANIMATION_INSTANT_CAST;
    }

    @Override
    public Optional<SoundEvent> getCastStartSound() {
        return Optional.of(SoundEvents.ILLUSIONER_CAST_SPELL);
    }

    @Override
    public void onCast(Level level, int spellLevel, LivingEntity caster, CastSource castSource, MagicData playerMagicData) {
        if (level instanceof ServerLevel sl) {
            Vec3 center = aimPoint(level, caster, RANGE);
            float damage = scaledPower(spellLevel, caster);
            List<LivingEntity> targets = enemiesAround(level, caster, center, SEARCH_RADIUS);
            targets.sort(Comparator.comparingDouble(e -> e.position().distanceToSqr(center)));

            int count = runes(spellLevel);
            if (targets.isEmpty()) {
                detonate(sl, caster, center, damage * SPLASH_FACTOR, null);
            }
            for (int i = 0; i < count && !targets.isEmpty(); i++) {
                LivingEntity target = targets.get(i % targets.size());
                if (!target.isAlive()) continue;
                target.invulnerableTime = 0;
                hurt(target, damage, caster);
                detonate(sl, caster, target.position(), damage * SPLASH_FACTOR, target);
            }

            castCircle(sl, caster, 1.6F);
            Vec3 eye = caster.getEyePosition();
            SpawnVfx3dPayload.sendMagicCircle(sl, eye.x + caster.getLookAngle().x * 1.2, eye.y, eye.z + caster.getLookAngle().z * 1.2,
                    caster.getYRot(), caster.getXRot(), color(), 1.8F, 20);
            sl.playSound(null, caster.getX(), caster.getY(), caster.getZ(),
                    SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 1.2F, 1.4F);
        }
        super.onCast(level, spellLevel, caster, castSource, playerMagicData);
    }

    /** Explosión rúnica: daña a los enemigos alrededor del impacto (excepto al objetivo principal). */
    private void detonate(ServerLevel sl, LivingEntity caster, Vec3 pos, float splash, LivingEntity primary) {
        for (LivingEntity other : enemiesAround(sl, caster, pos, SPLASH_RADIUS)) {
            if (other == primary) continue;
            other.invulnerableTime = 0;
            hurt(other, splash, caster);
        }
        SpawnVfx3dPayload.sendShockwave(sl, pos.x, pos.y + 0.3, pos.z, color(), (float) SPLASH_RADIUS, 10);
        sl.sendParticles(ParticleTypes.ENCHANT, pos.x, pos.y + 1.0, pos.z, 25, 0.4, 0.6, 0.4, 0.6);
        sl.sendParticles(ParticleTypes.WITCH, pos.x, pos.y + 1.0, pos.z, 12, 0.4, 0.5, 0.4, 0.05);
    }

    @Override
    public List<MutableComponent> getUniqueInfo(int spellLevel, LivingEntity caster) {
        float damage = scaledPower(spellLevel, caster);
        return List.of(
                chantLine("«Arcana Stellarum, Runa Fulminis!»"),
                tierLine(),
                Component.translatable("ui.tenseicraft.spell_info.damage_per_hit", fmt(damage)),
                Component.translatable("ui.tenseicraft.spell_info.hits", runes(spellLevel)),
                Component.translatable("ui.tenseicraft.spell_info.explosion_radius", fmt(SPLASH_RADIUS))
        );
    }
}
