package com.pablo.tenseicraft.magic.court.spells;

import com.pablo.tenseicraft.entities.EclipseBossEntity;
import com.pablo.tenseicraft.entities.EclipseCultistEntity;
import com.pablo.tenseicraft.items.SpiritualSwordItem.BladeElement;
import com.pablo.tenseicraft.magic.court.AbstractCourtSpell;
import com.pablo.tenseicraft.mobs.VoidInvasionManager;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import io.redspace.ironsspellbooks.api.spells.SpellAnimations;
import io.redspace.ironsspellbooks.api.util.AnimationHolder;
import net.minecraft.ChatFormatting;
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
 * Supernova de Astralis: hechizo universal del Grimorio que se gana al derrotar a Vesperion.
 * Hace estallar una estrella en el punto marcado. La luz de Astralis quema el doble a las criaturas
 * del Abismo y de la Orden del Eclipse, y deja ciegos y marcados a los supervivientes.
 */
public class SupernovaOfAstralisSpell extends AbstractCourtSpell {

    private static final float RANGE = 28.0F;
    private static final double SPIRIT_WEIGHT = 0.6D;
    private static final int STAR_RGB = 0xFFF2C0;
    private static final int CORONA_RGB = 0xFFB838;

    public SupernovaOfAstralisSpell() {
        super("supernova_of_astralis", BladeElement.LUX, 75);
        this.baseManaCost = 220;
        this.manaCostPerLevel = 10;
        this.baseSpellPower = 26;
        this.spellPowerPerLevel = 4;
    }

    private static double radius(int spellLevel) {
        return 6.5D + spellLevel * 0.3D;
    }

    /** Voidborn, sectarios y jefes del Eclipse: la luz de Astralis les quema el doble. */
    public static boolean isEclipseOrAbyss(LivingEntity target) {
        return VoidInvasionManager.isAnyVoidborn(target)
                || target instanceof EclipseCultistEntity || target instanceof EclipseBossEntity;
    }

    @Override
    public boolean allowLooting() {
        return false;
    }

    @Override
    public boolean allowCrafting() {
        return false;
    }

    @Override
    protected float scaledPower(int spellLevel, LivingEntity caster) {
        return scaledPower(spellLevel, caster, SPIRIT_WEIGHT);
    }

    @Override
    public AnimationHolder getCastStartAnimation() {
        return SpellAnimations.ANIMATION_CHARGED_CAST;
    }

    @Override
    public Optional<SoundEvent> getCastStartSound() {
        return Optional.of(SoundEvents.BEACON_POWER_SELECT);
    }

    @Override
    public void onCast(Level level, int spellLevel, LivingEntity caster, CastSource castSource, MagicData playerMagicData) {
        if (level instanceof ServerLevel sl) {
            Vec3 center = aimPoint(level, caster, RANGE);
            double radius = radius(spellLevel);
            float damage = scaledPower(spellLevel, caster);

            SpawnVfx3dPayload.sendCastSeal(sl, caster.getX(), caster.getEyeY() - 0.12D, caster.getZ(),
                    caster.getYRot(), caster.getXRot(), STAR_RGB, 1.4F, 26);
            SpawnVfx3dPayload.sendMagicCircle(sl, center.x, center.y + 0.06D, center.z, 0.0F, 90.0F, CORONA_RGB, (float) radius, 34);
            SpawnVfx3dPayload.sendPillar(sl, center.x, center.y, center.z, STAR_RGB, 2.6F, 36);
            SpawnVfx3dPayload.sendDomainDome(sl, center.x, center.y + 0.05D, center.z, STAR_RGB, (float) radius, 30);
            SpawnVfx3dPayload.sendShockwave(sl, center.x, center.y + 0.2D, center.z, CORONA_RGB, (float) radius * 1.3F, 26);
            SpawnVfx3dPayload.sendImpactCross(sl, center.x, center.y + 1.4D, center.z, 0.0F, 0.0F, STAR_RGB, 2.8F, 28);
            SpawnVfx3dPayload.sendImpactCross(sl, center.x, center.y + 1.4D, center.z, 45.0F, 0.0F, CORONA_RGB, 2.2F, 28);
            sl.sendParticles(ParticleTypes.END_ROD, center.x, center.y + 1.0D, center.z, 120, radius * 0.4D, 1.2D, radius * 0.4D, 0.18D);
            sl.sendParticles(ParticleTypes.FLASH, center.x, center.y + 1.0D, center.z, 2, 0.0D, 0.0D, 0.0D, 0.0D);
            sl.playSound(null, center.x, center.y, center.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 2.0F, 1.3F);
            sl.playSound(null, center.x, center.y, center.z, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.6F, 1.6F);

            for (LivingEntity target : enemiesAround(level, caster, center, radius)) {
                double falloff = 1.0D - 0.4D * (target.position().distanceTo(center) / radius);
                float dealt = (float) (damage * falloff) * (isEclipseOrAbyss(target) ? 2.0F : 1.0F);
                if (hurt(target, dealt, caster)) {
                    target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60 + spellLevel * 6, 0));
                    target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200, 0));
                    target.igniteForTicks(60);
                }
            }
        }
        super.onCast(level, spellLevel, caster, castSource, playerMagicData);
    }

    @Override
    public List<MutableComponent> getUniqueInfo(int spellLevel, LivingEntity caster) {
        return List.of(
                chantLine("«Stella Astralis — Nova!»"),
                Component.translatable("ui.tenseicraft.spell_info.damage", fmt(scaledPower(spellLevel, caster))),
                Component.translatable("ui.tenseicraft.spell_info.radius", fmt(radius(spellLevel))),
                Component.translatable("tenseicraft.spell.supernova_of_astralis.effect").withStyle(ChatFormatting.GOLD)
        );
    }
}
