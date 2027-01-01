package com.pablo.tenseicraft.compat.irons;

import com.pablo.tenseicraft.skills.SendaEffects;
import io.redspace.ironsspellbooks.api.events.SpellOnCastEvent;
import io.redspace.ironsspellbooks.api.events.SpellPreCastEvent;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import io.redspace.ironsspellbooks.capabilities.magic.TargetEntityCastData;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Integra los hechizos curativos y de soporte nativos de Iron's Spells 'n Spellbooks con el sistema de
 * Target de la Party ({@link SendaEffects#getSelectedHealTarget}):
 * <ul>
 *     <li>{@code blessing_of_life} y {@code fortify}: inyectan al aliado seleccionado como objetivo del hechizo.</li>
 *     <li>{@code heal}, {@code greater_heal}, {@code cleanse} y {@code healing_circle}: aplican también su curación/efecto
 *     escalado con Spell Power directamente sobre el aliado elegido en el HUD de la Party.</li>
 * </ul>
 */
public final class PartyHealSpellsCompat {

    private static final double RANGE = 20.0D;

    @SubscribeEvent
    public void onPreCast(SpellPreCastEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        String id = event.getSpellId();
        if (id == null || !id.startsWith("irons_spellbooks:")) return;
        if (!"irons_spellbooks:blessing_of_life".equals(id) && !"irons_spellbooks:fortify".equals(id)) return;

        LivingEntity target = SendaEffects.getSelectedHealTarget(player, RANGE);
        if (target == null || target == player) return;

        MagicData magicData = MagicData.getPlayerMagicData(player);
        if (magicData != null) {
            magicData.setAdditionalCastData(new TargetEntityCastData(target));
        }
    }

    @SubscribeEvent
    public void onSpellCast(SpellOnCastEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!(player.level() instanceof ServerLevel sl)) return;
        String id = event.getSpellId();
        if (id == null || !id.startsWith("irons_spellbooks:")) return;

        LivingEntity target = SendaEffects.getSelectedHealTarget(player, RANGE);
        if (target == null || target == player || !target.isAlive()) return;

        int level = Math.max(1, event.getSpellLevel());
        double spAttr = player.getAttributes().hasAttribute(AttributeRegistry.SPELL_POWER)
                ? player.getAttributeValue(AttributeRegistry.SPELL_POWER)
                : 1.0D;
        float power = (float) Math.max(0.5D, spAttr);

        switch (id) {
            case "irons_spellbooks:heal" -> {
                float amount = (5.0F + level * 2.0F) * power;
                target.heal(amount);
                spawnHealVfx(sl, target, 8);
            }
            case "irons_spellbooks:greater_heal" -> {
                target.heal(target.getMaxHealth());
                spawnHealVfx(sl, target, 16);
            }
            case "irons_spellbooks:blessing_of_life" -> {
                float amount = (6.0F + level * 2.0F) * power;
                target.heal(amount);
                spawnHealVfx(sl, target, 10);
            }
            case "irons_spellbooks:fortify" -> {
                int duration = (16 + level * 4) * 20;
                int amp = Math.min(3, level / 2);
                target.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, duration, amp, false, true, true));
                sl.sendParticles(ParticleTypes.END_ROD,
                        target.getX(), target.getY() + 1.0D, target.getZ(),
                        12, 0.4D, 0.5D, 0.4D, 0.03D);
            }
            case "irons_spellbooks:cleanse" -> {
                List<net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>> toRemove = new ArrayList<>();
                for (MobEffectInstance inst : target.getActiveEffects()) {
                    if (inst.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
                        toRemove.add(inst.getEffect());
                    }
                }
                for (var eff : toRemove) {
                    target.removeEffect(eff);
                }
                sl.sendParticles(ParticleTypes.WAX_OFF,
                        target.getX(), target.getY() + 1.0D, target.getZ(),
                        12, 0.4D, 0.5D, 0.4D, 0.04D);
            }
            case "irons_spellbooks:healing_circle" -> {
                float amount = (4.0F + level * 1.5F) * power;
                target.heal(amount);
                target.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 120, 1, false, true, true));
                spawnHealVfx(sl, target, 10);
            }
            default -> {
            }
        }
    }

    private static void spawnHealVfx(ServerLevel sl, LivingEntity target, int hearts) {
        sl.sendParticles(ParticleTypes.HEART,
                target.getX(), target.getY() + target.getBbHeight() * 0.75D, target.getZ(),
                hearts, 0.35D, 0.35D, 0.35D, 0.02D);
        sl.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8F, 1.35F);
    }
}
