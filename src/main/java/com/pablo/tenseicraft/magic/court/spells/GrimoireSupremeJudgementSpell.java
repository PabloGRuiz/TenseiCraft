package com.pablo.tenseicraft.magic.court.spells;

import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.StatType;
import com.pablo.tenseicraft.init.ModParticles;
import com.pablo.tenseicraft.items.SpiritualSwordItem.BladeElement;
import com.pablo.tenseicraft.magic.GrimoireAffinity;
import com.pablo.tenseicraft.magic.GrimoireElementHelper;
import com.pablo.tenseicraft.magic.court.AbstractCourtSpell;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import io.redspace.ironsspellbooks.api.spells.SpellAnimations;
import io.redspace.ironsspellbooks.api.util.AnimationHolder;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * ULTIMATE del Grimorio — Juicio Supremo del Grimorio (Afinidad 1000).
 * <p>
 * Hechizo universal del Grimorio (no depende de la escuela): se adapta al Elemento Espiritual del mago,
 * cambiando color, nombre del impacto y efecto secundario. Golpea un área masiva bajo la mira con daño
 * escalado por Poder Mágico + Espíritu, respetando siempre a aliados, party y NPCs amistosos.
 */
public class GrimoireSupremeJudgementSpell extends AbstractCourtSpell {

    private static final float RANGE = 32.0F;
    private static final double ULT_SPIRIT_SCALING = 0.9D;

    public GrimoireSupremeJudgementSpell() {
        super("grimoire_supreme_judgement", BladeElement.ARCANA, 150);
        this.baseManaCost = 320;
        this.manaCostPerLevel = 20;
        this.baseSpellPower = 38;
        this.spellPowerPerLevel = 6;
    }

    private static double radius(int spellLevel) {
        return 9.0 + spellLevel * 0.4;
    }

    private static BladeElement casterElement(LivingEntity caster) {
        if (caster instanceof Player player) {
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            BladeElement e = GrimoireElementHelper.resolvePlayerElement(player, data);
            if (e != null && e != BladeElement.NONE) return e;
        }
        return BladeElement.ARCANA;
    }

    @Override
    protected float scaledPower(int spellLevel, LivingEntity caster) {
        return scaledPower(spellLevel, caster, ULT_SPIRIT_SCALING);
    }

    @Override
    public AnimationHolder getCastStartAnimation() {
        return SpellAnimations.ANIMATION_CHARGED_CAST;
    }

    @Override
    public Optional<SoundEvent> getCastStartSound() {
        return Optional.of(SoundEvents.WITHER_SPAWN);
    }

    @Override
    public void onCast(Level level, int spellLevel, LivingEntity caster, CastSource castSource, MagicData playerMagicData) {
        if (level instanceof ServerLevel sl) {
            BladeElement elem = casterElement(caster);
            int rgb = ModParticles.getElementColorRgb(elem);
            Vec3 center = aimPoint(level, caster, RANGE);
            double radius = radius(spellLevel);
            float damage = scaledPower(spellLevel, caster);

            // --- VFX épicos (motor 3D) ---
            SpawnVfx3dPayload.sendMagicCircle(sl, caster.getX(), caster.getY() + 0.08D, caster.getZ(),
                    caster.getYRot(), 0.0F, rgb, 3.2F, 40);
            SpawnVfx3dPayload.sendCastSeal(sl, caster.getX(), caster.getEyeY() - 0.12D, caster.getZ(),
                    caster.getYRot(), caster.getXRot(), rgb, 1.6F, 30);
            SpawnVfx3dPayload.sendDomainDome(sl, center.x, center.y + 0.05, center.z, rgb, (float) radius, 60);
            SpawnVfx3dPayload.sendPillar(sl, center.x, center.y, center.z, rgb, 3.0F, 45);
            SpawnVfx3dPayload.sendShockwave(sl, center.x, center.y + 0.2, center.z, rgb, (float) radius * 1.2F, 30);
            SpawnVfx3dPayload.sendImpactCross(sl, center.x, center.y + 1.2, center.z, caster.getYRot(), 0.0F, rgb, 3.0F, 30);
            SpawnVfx3dPayload.sendImpactCross(sl, center.x, center.y + 1.2, center.z, caster.getYRot() + 45.0F, 0.0F, rgb, 2.4F, 30);
            for (int i = 0; i < 6; i++) {
                double a = Math.PI * 2.0 * i / 6.0;
                double px = center.x + Math.cos(a) * radius * 0.65;
                double pz = center.z + Math.sin(a) * radius * 0.65;
                SpawnVfx3dPayload.sendPillar(sl, px, center.y, pz, rgb, 1.2F, 32);
            }
            sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, center.x, center.y + 0.5, center.z, 2, 1.0, 0.2, 1.0, 0);
            sl.sendParticles(elementParticle(elem), center.x, center.y + 0.8, center.z,
                    160, radius * 0.45, 1.0, radius * 0.45, 0.1);
            sl.playSound(null, center.x, center.y, center.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 2.0F, 0.6F);
            sl.playSound(null, center.x, center.y, center.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 1.4F, 0.8F);

            // --- Daño + efecto elemental ---
            float totalDealt = 0.0F;
            int bolts = 0;
            for (LivingEntity target : enemiesAround(level, caster, center, radius)) {
                double falloff = 1.0 - 0.35 * (target.position().distanceTo(center) / radius);
                float dealt = (float) (damage * falloff);
                if (hurt(target, dealt, caster)) {
                    totalDealt += dealt;
                    applyElementalEffect(sl, elem, caster, target, spellLevel, dealt);
                    if (elem == BladeElement.FULGUR && bolts < 6) {
                        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(sl);
                        if (bolt != null) {
                            bolt.moveTo(target.getX(), target.getY(), target.getZ());
                            bolt.setVisualOnly(true);
                            sl.addFreshEntity(bolt);
                            bolts++;
                        }
                    }
                }
            }
            applyAreaFollowUp(sl, elem, caster, center, radius, damage, totalDealt);

            caster.sendSystemMessage(Component.translatable("tenseicraft.spell.grimoire_supreme_judgement.impact." + elem.getId())
                    .withStyle(elem.getColor(), ChatFormatting.BOLD));
        }
        super.onCast(level, spellLevel, caster, castSource, playerMagicData);
    }

    private static ParticleOptions elementParticle(BladeElement elem) {
        return switch (elem) {
            case IGNIS -> ParticleTypes.FLAME;
            case FULGUR -> ParticleTypes.ELECTRIC_SPARK;
            case GLACIES -> ParticleTypes.SNOWFLAKE;
            case UMBRA -> ParticleTypes.SQUID_INK;
            case LUX -> ParticleTypes.END_ROD;
            case NATURA -> ParticleTypes.SPORE_BLOSSOM_AIR;
            case SANGUIS -> ParticleTypes.DAMAGE_INDICATOR;
            default -> ParticleTypes.WITCH;
        };
    }

    private void applyElementalEffect(ServerLevel sl, BladeElement elem, LivingEntity caster,
                                      LivingEntity target, int spellLevel, float dealt) {
        int lvlBonus = spellLevel * 10;
        switch (elem) {
            case IGNIS -> target.igniteForTicks(300 + lvlBonus);
            case FULGUR -> {
                // Parálisis eléctrica
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 70 + lvlBonus, 9));
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 120 + lvlBonus, 1));
            }
            case GLACIES -> {
                // Congelación profunda
                target.setTicksFrozen(Math.max(target.getTicksFrozen(), 400 + lvlBonus));
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 160 + lvlBonus, 3));
            }
            case UMBRA -> {
                target.addEffect(new MobEffectInstance(MobEffects.WITHER, 160 + lvlBonus, 1));
                target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100 + lvlBonus, 0));
            }
            case LUX -> {
                target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 120 + lvlBonus, 0));
                target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200 + lvlBonus, 0));
            }
            case NATURA -> {
                // Enraizamiento venenoso
                target.addEffect(new MobEffectInstance(MobEffects.POISON, 200 + lvlBonus, 2));
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 120 + lvlBonus, 6));
            }
            case SANGUIS -> target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 160 + lvlBonus, 1));
            default -> {
                // Explosión arcana: empuje radial
                Vec3 push = target.position().subtract(caster.position()).normalize().scale(1.4);
                target.push(push.x, 0.55, push.z);
                target.hurtMarked = true;
            }
        }
    }

    private void applyAreaFollowUp(ServerLevel sl, BladeElement elem, LivingEntity caster, Vec3 center,
                                   double radius, float damage, float totalDealt) {
        int rgb = ModParticles.getElementColorRgb(elem);
        switch (elem) {
            case LUX -> {
                // Curación aliada sagrada
                AABB box = new AABB(center, center).inflate(radius);
                List<LivingEntity> allies = new ArrayList<>(sl.getEntitiesOfClass(LivingEntity.class, box,
                        e -> isFriendly(caster, e)));
                if (!allies.contains(caster) && caster.position().distanceTo(center) <= radius + 12) {
                    allies.add(caster);
                }
                for (LivingEntity ally : allies) {
                    ally.heal(ally.getMaxHealth() * 0.30F);
                    ally.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 160, 1));
                    SpawnVfx3dPayload.sendHealAura(sl, ally.getX(), ally.getY() + 0.05, ally.getZ(), rgb, 1.2F, 30);
                }
            }
            case SANGUIS -> {
                // Robo de vida masivo
                if (totalDealt > 0) {
                    caster.heal(Math.min(caster.getMaxHealth() * 0.6F, totalDealt * 0.35F));
                    SpawnVfx3dPayload.sendHealAura(sl, caster.getX(), caster.getY() + 0.05, caster.getZ(), rgb, 1.4F, 30);
                }
            }
            case ARCANA, NONE -> {
                // Segunda detonación arcana
                for (LivingEntity target : enemiesAround(sl, caster, center, radius * 0.6)) {
                    hurt(target, damage * 0.4F, caster);
                }
                SpawnVfx3dPayload.sendShockwave(sl, center.x, center.y + 0.4, center.z, rgb, (float) radius * 0.8F, 22);
            }
            default -> { }
        }
    }

    @Override
    public List<MutableComponent> getUniqueInfo(int spellLevel, LivingEntity caster) {
        BladeElement elem = casterElement(caster);
        double spirit = 0;
        if (caster instanceof Player p) {
            PlayerRpgData d = p.getData(ModAttachments.PLAYER_RPG_DATA);
            if (d != null) spirit = com.pablo.tenseicraft.data.AdaptiveDamage.offense(d, p, StatType.SPIRIT);
        }
        return List.of(
                chantLine("«Liber Supremus — Iudicium!»"),
                Component.translatable("tenseicraft.spell.grimoire_supreme_judgement.tier"),
                Component.translatable("ui.tenseicraft.spell_info.damage", fmt(scaledPower(spellLevel, caster))),
                Component.translatable("ui.tenseicraft.spell_info.radius", fmt(radius(spellLevel))),
                Component.translatable("tenseicraft.spell.grimoire_supreme_judgement.spirit", fmt(spirit * ULT_SPIRIT_SCALING)),
                Component.translatable("tenseicraft.spell.grimoire_supreme_judgement.effect." + elem.getId())
                        .withStyle(elem.getColor()),
                Component.translatable("tenseicraft.spell.grimoire_supreme_judgement.requires", GrimoireAffinity.ULTIMATE)
        );
    }
}
