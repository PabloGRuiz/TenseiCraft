package com.pablo.tenseicraft.magic.court.spells;

import com.pablo.tenseicraft.items.SpiritualSwordItem.BladeElement;
import com.pablo.tenseicraft.magic.court.AbstractCourtSpell;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import io.redspace.ironsspellbooks.api.spells.SpellAnimations;
import io.redspace.ironsspellbooks.api.util.AnimationHolder;
import io.redspace.ironsspellbooks.api.util.Utils;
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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * UMBRA — Desgarro del Abismo.
 * Un tajo de sombra que recorre en línea recta hasta 22 bloques atravesando a todos los enemigos,
 * cegándolos y marchitándolos.
 */
public class AbyssalRendSpell extends AbstractCourtSpell {

    private static final double LENGTH = 22.0;
    private static final double WIDTH = 1.4;

    public AbyssalRendSpell() {
        super("abyssal_rend", BladeElement.UMBRA, 14);
        this.baseManaCost = 65;
        this.manaCostPerLevel = 6;
        this.baseSpellPower = 14;
        this.spellPowerPerLevel = 3;
    }

    private static int witherTicks(int spellLevel) {
        return 80 + spellLevel * 6;
    }

    @Override
    public AnimationHolder getCastStartAnimation() {
        return SpellAnimations.ONE_HANDED_HORIZONTAL_SWING_ANIMATION;
    }

    @Override
    public Optional<SoundEvent> getCastStartSound() {
        return Optional.of(SoundEvents.ENDERMAN_SCREAM);
    }

    @Override
    public void onCast(Level level, int spellLevel, LivingEntity caster, CastSource castSource, MagicData playerMagicData) {
        if (level instanceof ServerLevel sl) {
            Vec3 start = caster.getEyePosition().subtract(0, 0.3, 0);
            Vec3 dir = caster.getLookAngle().normalize();
            Vec3 wantedEnd = start.add(dir.scale(LENGTH));
            Vec3 end = Utils.raycastForBlock(level, start, wantedEnd, ClipContext.Fluid.NONE).getLocation();
            double length = start.distanceTo(end);
            float damage = scaledPower(spellLevel, caster);

            Set<LivingEntity> hit = new LinkedHashSet<>();
            for (double d = 0; d <= length; d += 1.0) {
                Vec3 p = start.add(dir.scale(d));
                AABB box = new AABB(p, p).inflate(WIDTH);
                hit.addAll(level.getEntitiesOfClass(LivingEntity.class, box, e -> canHarm(caster, e)));
                if (((int) d) % 2 == 0) {
                    sl.sendParticles(ParticleTypes.REVERSE_PORTAL, p.x, p.y, p.z, 6, 0.3, 0.3, 0.3, 0.02);
                    sl.sendParticles(ParticleTypes.SQUID_INK, p.x, p.y, p.z, 2, 0.2, 0.2, 0.2, 0.01);
                }
            }

            int wither = witherTicks(spellLevel);
            for (LivingEntity target : hit) {
                if (hurt(target, damage, caster)) {
                    target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60, 0, false, true));
                    target.addEffect(new MobEffectInstance(MobEffects.WITHER, wither, 1, false, true));
                }
            }

            // Tres arcos de corte a lo largo de la trayectoria
            for (int i = 1; i <= 3; i++) {
                Vec3 p = start.add(dir.scale(length * i / 3.5));
                SpawnVfx3dPayload.sendSlash(sl, p.x, p.y, p.z, caster.getYRot(), caster.getXRot(), 90.0F,
                        color(), 2.4F, 10 + i * 2);
            }
            castCircle(sl, caster, 1.3F);
            sl.playSound(null, caster.getX(), caster.getY(), caster.getZ(),
                    SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.3F, 0.5F);
        }
        super.onCast(level, spellLevel, caster, castSource, playerMagicData);
    }

    @Override
    public List<MutableComponent> getUniqueInfo(int spellLevel, LivingEntity caster) {
        return List.of(
                chantLine("«Umbra Abyssi, Lacerare!»"),
                tierLine(),
                Component.translatable("ui.tenseicraft.spell_info.damage", fmt(scaledPower(spellLevel, caster))),
                Component.translatable("ui.tenseicraft.spell_info.range", fmt(LENGTH)),
                Component.translatable("ui.tenseicraft.spell_info.wither_duration", fmt(witherTicks(spellLevel) / 20.0))
        );
    }
}
