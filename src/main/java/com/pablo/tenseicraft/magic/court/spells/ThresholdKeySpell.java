package com.pablo.tenseicraft.magic.court.spells;

import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.init.ModParticles;
import com.pablo.tenseicraft.items.SpiritualSwordItem.BladeElement;
import com.pablo.tenseicraft.magic.GrimoireElementHelper;
import com.pablo.tenseicraft.magic.court.AbstractCourtSpell;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import com.pablo.tenseicraft.world.dimension.AbyssPortalBlock;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import io.redspace.ironsspellbooks.api.spells.SpellAnimations;
import io.redspace.ironsspellbooks.api.util.AnimationHolder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;

/**
 * Llave del Umbral: hechizo universal del Grimorio que se aprende al defender Ciudad Vega de la gran brecha.
 * Abre una onda dimensional que aparta a los enemigos y enciende el Portal del Abismo.
 */
public class ThresholdKeySpell extends AbstractCourtSpell {

    private static final double WAVE_RADIUS = 7.0D;
    private static final int IGNITION_RADIUS = 6;

    public ThresholdKeySpell() {
        super("threshold_key", BladeElement.ARCANA, 30);
        this.baseManaCost = 150;
        this.manaCostPerLevel = 0;
        this.baseSpellPower = 8;
        this.spellPowerPerLevel = 2;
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
    public AnimationHolder getCastStartAnimation() {
        return SpellAnimations.TOUCH_GROUND_ANIMATION;
    }

    @Override
    public Optional<SoundEvent> getCastStartSound() {
        return Optional.of(SoundEvents.EVOKER_CAST_SPELL);
    }

    private static int casterColor(LivingEntity caster) {
        BladeElement element = BladeElement.NONE;
        if (caster instanceof Player player) {
            element = GrimoireElementHelper.resolvePlayerElement(player, player.getData(ModAttachments.PLAYER_RPG_DATA));
        }
        return ModParticles.getElementColorRgb(element == BladeElement.NONE ? BladeElement.ARCANA : element);
    }

    @Override
    public void onCast(Level level, int spellLevel, LivingEntity caster, CastSource castSource, MagicData playerMagicData) {
        if (level instanceof ServerLevel sl) {
            Vec3 pos = caster.position();
            int rgb = casterColor(caster);
            SpawnVfx3dPayload.sendMagicCircle(sl, pos.x, pos.y + 0.08D, pos.z, caster.getYRot(), 0.0F, rgb, 2.6F, 30);
            SpawnVfx3dPayload.sendShockwave(sl, pos.x, pos.y + 0.15D, pos.z, rgb, (float) WAVE_RADIUS, 24);
            sl.sendParticles(ParticleTypes.REVERSE_PORTAL, pos.x, pos.y + 1.0D, pos.z, 70, 2.2D, 1.0D, 2.2D, 0.2D);
            sl.playSound(null, pos.x, pos.y, pos.z, SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.PLAYERS, 1.2F, 0.7F);

            float damage = scaledPower(spellLevel, caster);
            for (LivingEntity target : enemiesAround(level, caster, pos, WAVE_RADIUS)) {
                hurt(target, damage, caster);
                Vec3 push = target.position().subtract(pos).normalize();
                target.setDeltaMovement(push.x * 1.3D, 0.4D, push.z * 1.3D);
                target.hurtMarked = true;
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1));
            }

            if (caster instanceof ServerPlayer player && !AbyssPortalBlock.igniteNear(player, IGNITION_RADIUS)) {
                player.displayClientMessage(Component.translatable("tenseicraft.spell.threshold_key.no_frame"), true);
            }
        }
        super.onCast(level, spellLevel, caster, castSource, playerMagicData);
    }

    @Override
    public List<MutableComponent> getUniqueInfo(int spellLevel, LivingEntity caster) {
        return List.of(
                chantLine("«Limen Abyssi, Aperire!»"),
                Component.translatable("ui.tenseicraft.spell_info.damage", fmt(scaledPower(spellLevel, caster))),
                Component.translatable("ui.tenseicraft.spell_info.radius", fmt(WAVE_RADIUS)),
                Component.translatable("tenseicraft.spell.threshold_key.effect")
        );
    }
}
