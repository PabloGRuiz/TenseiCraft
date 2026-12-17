package com.pablo.tenseicraft.magic.court.spells;

import com.pablo.tenseicraft.items.SpiritualSwordItem.BladeElement;
import com.pablo.tenseicraft.magic.court.AbstractCourtSpell;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import io.redspace.ironsspellbooks.api.spells.SpellAnimations;
import io.redspace.ironsspellbooks.api.util.AnimationHolder;
import net.minecraft.core.particles.DustParticleOptions;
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
import org.joml.Vector3f;

import java.util.List;
import java.util.Optional;

/**
 * SANGUIS — Guadaña Carmesí.
 * Una guadaña de sangre barre un arco frontal amplio dañando a todos los enemigos alcanzados.
 * El mago absorbe parte del daño infligido como vida (con tope por nivel).
 */
public class CrimsonScytheSpell extends AbstractCourtSpell {

    private static final double RANGE = 7.0;
    /** Coseno del semiángulo del arco (≈130° en total). */
    private static final double ARC_COS = Math.cos(Math.toRadians(65));
    private static final float LIFESTEAL = 0.30F;

    public CrimsonScytheSpell() {
        super("crimson_scythe", BladeElement.SANGUIS, 12);
        this.baseManaCost = 60;
        this.manaCostPerLevel = 5;
        this.baseSpellPower = 13;
        this.spellPowerPerLevel = 3;
    }

    private static float healCap(int spellLevel) {
        return 4.0F + spellLevel * 1.5F;
    }

    @Override
    public AnimationHolder getCastStartAnimation() {
        return SpellAnimations.ONE_HANDED_HORIZONTAL_SWING_ANIMATION;
    }

    @Override
    public Optional<SoundEvent> getCastStartSound() {
        return Optional.of(SoundEvents.PLAYER_ATTACK_SWEEP);
    }

    @Override
    public void onCast(Level level, int spellLevel, LivingEntity caster, CastSource castSource, MagicData playerMagicData) {
        if (level instanceof ServerLevel sl) {
            Vec3 origin = caster.position().add(0, caster.getBbHeight() * 0.5, 0);
            Vec3 look = caster.getLookAngle();
            Vec3 flatLook = new Vec3(look.x, 0, look.z).normalize();
            float damage = scaledPower(spellLevel, caster);
            float dealt = 0.0F;

            for (LivingEntity target : enemiesAround(level, caster, origin, RANGE)) {
                Vec3 to = target.position().add(0, target.getBbHeight() * 0.5, 0).subtract(origin);
                Vec3 flatTo = new Vec3(to.x, 0, to.z);
                if (flatTo.lengthSqr() > 0.01 && flatTo.normalize().dot(flatLook) < ARC_COS) continue;
                float before = target.getHealth();
                if (hurt(target, damage, caster)) {
                    dealt += Math.max(0.0F, before - target.getHealth());
                    sl.sendParticles(ParticleTypes.DAMAGE_INDICATOR, target.getX(), target.getY() + 1.0, target.getZ(), 4, 0.3, 0.3, 0.3, 0.1);
                }
            }

            if (dealt > 0.0F) {
                caster.heal(Math.min(healCap(spellLevel), dealt * LIFESTEAL));
                sl.sendParticles(ParticleTypes.HEART, caster.getX(), caster.getY() + 2.0, caster.getZ(), 3, 0.3, 0.2, 0.3, 0.0);
            }

            DustParticleOptions blood = new DustParticleOptions(new Vector3f(0.88F, 0.09F, 0.17F), 1.6F);
            for (int i = -6; i <= 6; i++) {
                double angle = Math.toRadians(caster.getYRot() + 90.0 + i * 10.0);
                double px = origin.x + Math.cos(angle) * (RANGE * 0.7);
                double pz = origin.z + Math.sin(angle) * (RANGE * 0.7);
                sl.sendParticles(blood, px, origin.y, pz, 3, 0.15, 0.15, 0.15, 0.0);
            }
            SpawnVfx3dPayload.sendSlash(sl, origin.x + flatLook.x * 2.0, origin.y, origin.z + flatLook.z * 2.0,
                    caster.getYRot(), 0.0F, 0.0F, color(), (float) RANGE * 0.6F, 12);
            castCircle(sl, caster, 1.2F);
            sl.playSound(null, caster.getX(), caster.getY(), caster.getZ(),
                    SoundEvents.WARDEN_ATTACK_IMPACT, SoundSource.PLAYERS, 1.0F, 1.3F);
        }
        super.onCast(level, spellLevel, caster, castSource, playerMagicData);
    }

    @Override
    public List<MutableComponent> getUniqueInfo(int spellLevel, LivingEntity caster) {
        return List.of(
                chantLine("«Sanguis Falx, Metere!»"),
                tierLine(),
                Component.translatable("ui.tenseicraft.spell_info.damage", fmt(scaledPower(spellLevel, caster))),
                Component.translatable("ui.tenseicraft.spell_info.range", fmt(RANGE)),
                Component.translatable("ui.tenseicraft.spell_info.lifesteal", (int) (LIFESTEAL * 100), fmt(healCap(spellLevel)))
        );
    }
}
