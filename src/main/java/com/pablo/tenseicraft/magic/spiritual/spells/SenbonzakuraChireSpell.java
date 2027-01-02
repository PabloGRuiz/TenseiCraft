package com.pablo.tenseicraft.magic.spiritual.spells;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.StatType;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.magic.spiritual.SpiritualSchool;
import com.pablo.tenseicraft.network.SpawnLodestoneVfxPayload;
import io.redspace.ironsspellbooks.api.config.DefaultConfig;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.spells.*;
import io.redspace.ironsspellbooks.api.util.AnimationHolder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;

/**
 * Ataque Característico de Byakuya Kuchiki (Bleach):
 * Senbonzakura: Chire (散れ, 千本桜 - Dispersa, Senbonzakura)
 * Desintegra la hoja en un torrente masivo de miles de pétalos cortantes que barren a todos los enemigos en área.
 */
public class SenbonzakuraChireSpell extends AbstractSpell {

    private final ResourceLocation spellId = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "senbonzakura_chire");

    private final DefaultConfig defaultConfig = new DefaultConfig()
            .setMinRarity(SpellRarity.EPIC)
            .setSchoolResource(SpiritualSchool.SPIRITUAL_RESOURCE)
            .setMaxLevel(5)
            .setCooldownSeconds(9)
            .build();

    public SenbonzakuraChireSpell() {
        this.baseManaCost = 30;
        this.manaCostPerLevel = 5;
        this.baseSpellPower = 10;
        this.spellPowerPerLevel = 2;
        this.castTime = 0;
    }

    @Override
    public ResourceLocation getSpellResource() {
        return spellId;
    }

    @Override
    public DefaultConfig getDefaultConfig() {
        return defaultConfig;
    }

    @Override
    public CastType getCastType() {
        return CastType.INSTANT;
    }

    @Override
    public AnimationHolder getCastStartAnimation() {
        return SpellAnimations.SLASH_ANIMATION;
    }

    @Override
    public Optional<SoundEvent> getCastStartSound() {
        return Optional.of(SoundEvents.CHERRY_WOOD_BREAK);
    }

    @Override
    public void onCast(Level level, int spellLevel, LivingEntity entity, CastSource castSource, MagicData playerMagicData) {
        if (!(level instanceof ServerLevel serverLevel)) {
            super.onCast(level, spellLevel, entity, castSource, playerMagicData);
            return;
        }

        int spirit = 5;
        int dex = 5;
        if (entity instanceof Player player) {
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null) {
                spirit = com.pablo.tenseicraft.data.AdaptiveDamage.offense(data, player, StatType.SPIRIT);
                dex = com.pablo.tenseicraft.data.AdaptiveDamage.offense(data, player, StatType.DEXTERITY);
            }
            player.displayClientMessage(Component.translatable("tenseicraft.spell.senbonzakura_chire.cast_msg"), true);
        }

        Vec3 look = entity.getLookAngle().normalize();
        Vec3 start = entity.getEyePosition();
        double maxDist = 14.0 + (spellLevel * 1.5);
        float damage = (float) (getSpellPower(spellLevel, entity) + (spirit * 0.22) + (dex * 0.14));

        // Sonidos icónicos del despertar de la hoja en pétalos
        serverLevel.playSound(null, entity.getX(), entity.getY(), entity.getZ(),
                SoundEvents.CHERRY_LEAVES_BREAK, SoundSource.PLAYERS, 1.6f, 1.2f);
        serverLevel.playSound(null, entity.getX(), entity.getY(), entity.getZ(),
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.4f, 1.4f);
        serverLevel.playSound(null, entity.getX(), entity.getY(), entity.getZ(),
                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.6f, 1.3f);
        com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendSlash(
                serverLevel, entity.getX(), entity.getY() + entity.getBbHeight() * 0.62D, entity.getZ(),
                entity.getYRot(), entity.getXRot() * 0.45F, -28.0F, 0xFFA6D9, 3.6F, 15);
        com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendSlash(
                serverLevel, entity.getX(), entity.getY() + entity.getBbHeight() * 0.62D, entity.getZ(),
                entity.getYRot(), entity.getXRot() * 0.45F, 28.0F, 0xFFA6D9, 3.6F, 15);
        com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendSlash(
                serverLevel, entity.getX() + look.x * 2.8D, entity.getY() + entity.getBbHeight() * 0.62D, entity.getZ() + look.z * 2.8D,
                entity.getYRot(), entity.getXRot() * 0.45F, 0.0F, 0xFFD0EB, 4.0F, 18);
        com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendShockwave(
                serverLevel, entity.getX(), entity.getY() + 0.15D, entity.getZ(), 0xFFA6D9, 5.2F, 20);

        // Pétalos sutiles de acento (los tajos 3D llevan el protagonismo visual)
        for (double d = 2.0; d <= maxDist; d += 2.2) {
            Vec3 center = start.add(look.scale(d));
            serverLevel.sendParticles(ParticleTypes.CHERRY_LEAVES, center.x, center.y, center.z, 3, 0.7, 0.45, 0.7, 0.04);
        }

        // Búsqueda y daño a todos los enemigos en el área cónica
        AABB coneBox = entity.getBoundingBox().inflate(maxDist);
        List<LivingEntity> targets = serverLevel.getEntitiesOfClass(LivingEntity.class, coneBox,
                e -> e != entity && SpiritualSwordItem.isValidCombatTarget(entity, e));

        for (LivingEntity target : targets) {
            Vec3 toTarget = target.position().subtract(entity.position()).normalize();
            double dot = look.dot(toTarget);
            double dist = entity.distanceTo(target);

            // Cobertura angular generosa (~70 grados)
            if (dist <= maxDist && dot > 0.35) {
                target.hurt(level.damageSources().indirectMagic(entity, entity), damage);
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 1, false, true));
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 1, false, true));

                // Retroceso por la tremenda presión espiritual de los pétalos
                Vec3 push = look.scale(0.40).add(0, 0.12, 0);
                target.push(push.x, push.y, push.z);

                serverLevel.sendParticles(ParticleTypes.CHERRY_LEAVES, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), 6, 0.3, 0.4, 0.3, 0.08);
                com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendImpactCross(
                        serverLevel, target.getX(), target.getY() + target.getBbHeight() * 0.55D, target.getZ(),
                        entity.getYRot(), 28.0F, 0xFFA6D9, 1.9F, 12);
            }
        }

        super.onCast(level, spellLevel, entity, castSource, playerMagicData);
    }

    @Override
    public List<MutableComponent> getUniqueInfo(int spellLevel, LivingEntity caster) {
        float power = (float) getSpellPower(spellLevel, caster);
        return List.of(
                Component.translatable("ui.tenseicraft.spell_info.petal_damage", String.format(java.util.Locale.ROOT, "%.1f", power)),
                Component.translatable("ui.tenseicraft.spell_info.frontal_cone_range", String.format(java.util.Locale.ROOT, "%.1f", 14.0 + (spellLevel * 1.5)))
        );
    }
}
