package com.pablo.tenseicraft.magic.court.spells;

import com.pablo.tenseicraft.items.SpiritualSwordItem.BladeElement;
import com.pablo.tenseicraft.magic.court.AbstractCourtSpell;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import io.redspace.ironsspellbooks.api.spells.SpellAnimations;
import io.redspace.ironsspellbooks.api.util.AnimationHolder;
import net.minecraft.core.particles.BlockParticleOption;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;

/**
 * NATURA — Fauces de Espinas.
 * Raíces espinosas brotan del suelo en el área apuntada: dañan, envenenan e inmovilizan
 * (enraizan) a todos los enemigos atrapados, frenando también su caída/salto.
 */
public class ThornMawSpell extends AbstractCourtSpell {

    private static final float RANGE = 22.0F;

    public ThornMawSpell() {
        super("thorn_maw", BladeElement.NATURA, 15);
        this.baseManaCost = 65;
        this.manaCostPerLevel = 6;
        this.baseSpellPower = 8;
        this.spellPowerPerLevel = 2;
    }

    private static double radius(int spellLevel) {
        return 4.5 + spellLevel * 0.15;
    }

    private static int rootTicks(int spellLevel) {
        return 40 + spellLevel * 4;
    }

    private static int poisonTicks(int spellLevel) {
        return 100 + spellLevel * 6;
    }

    @Override
    public AnimationHolder getCastStartAnimation() {
        return SpellAnimations.TOUCH_GROUND_ANIMATION;
    }

    @Override
    public Optional<SoundEvent> getCastStartSound() {
        return Optional.of(SoundEvents.ROOTED_DIRT_BREAK);
    }

    @Override
    public void onCast(Level level, int spellLevel, LivingEntity caster, CastSource castSource, MagicData playerMagicData) {
        if (level instanceof ServerLevel sl) {
            Vec3 center = aimPoint(level, caster, RANGE);
            double radius = radius(spellLevel);
            float damage = scaledPower(spellLevel, caster);
            int root = rootTicks(spellLevel);
            BlockParticleOption roots = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ROOTED_DIRT.defaultBlockState());

            for (LivingEntity target : enemiesAround(level, caster, center, radius)) {
                if (hurt(target, damage, caster)) {
                    target.addEffect(new MobEffectInstance(MobEffects.POISON, poisonTicks(spellLevel), 1, false, true));
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, root, 9, false, true));
                    target.setDeltaMovement(0, Math.min(0, target.getDeltaMovement().y), 0);
                    target.hurtMarked = true;
                }
                sl.sendParticles(roots, target.getX(), target.getY() + 0.3, target.getZ(), 25, 0.4, 0.6, 0.4, 0.1);
            }

            castCircle(sl, caster, 1.4F);
            SpawnVfx3dPayload.sendShockwave(sl, center.x, center.y + 0.15, center.z, color(), (float) radius, 18);
            SpawnVfx3dPayload.sendMagicCircle(sl, center.x, center.y + 0.05, center.z, 0.0F, 90.0F, color(), (float) radius, 28);
            sl.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR, center.x, center.y + 0.8, center.z, 60, radius * 0.45, 0.6, radius * 0.45, 0.02);
            sl.sendParticles(roots, center.x, center.y + 0.2, center.z, 60, radius * 0.4, 0.3, radius * 0.4, 0.15);
            sl.playSound(null, center.x, center.y, center.z, SoundEvents.ROOTED_DIRT_PLACE, SoundSource.PLAYERS, 1.6F, 0.6F);
        }
        super.onCast(level, spellLevel, caster, castSource, playerMagicData);
    }

    @Override
    public List<MutableComponent> getUniqueInfo(int spellLevel, LivingEntity caster) {
        return List.of(
                chantLine("«Natura Spinarum, Devorare!»"),
                tierLine(),
                Component.translatable("ui.tenseicraft.spell_info.damage", fmt(scaledPower(spellLevel, caster))),
                Component.translatable("ui.tenseicraft.spell_info.radius", fmt(radius(spellLevel))),
                Component.translatable("ui.tenseicraft.spell_info.root_duration", fmt(rootTicks(spellLevel) / 20.0))
        );
    }
}
