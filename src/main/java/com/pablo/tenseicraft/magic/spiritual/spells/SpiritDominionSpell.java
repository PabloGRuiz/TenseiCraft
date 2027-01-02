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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Optional;

/**
 * Habilidad Despertada de la Espada Espiritual: Dominio Gravitacional (Spirit Dominion)
 * Libera una aplastante presión espiritual en 8 bloques a la redonda, estrellando a los
 * enemigos contra el suelo con gravedad forzada e inmovilizándolos.
 */
public class SpiritDominionSpell extends AbstractSpell {

    private final ResourceLocation spellId = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "spirit_dominion");

    private final DefaultConfig defaultConfig = new DefaultConfig()
            .setMinRarity(SpellRarity.LEGENDARY)
            .setSchoolResource(SpiritualSchool.SPIRITUAL_RESOURCE)
            .setMaxLevel(5)
            .setCooldownSeconds(11)
            .build();

    public SpiritDominionSpell() {
        this.baseManaCost = 45;
        this.manaCostPerLevel = 6;
        this.baseSpellPower = 9;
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
        return SpellAnimations.TOUCH_GROUND_ANIMATION;
    }

    @Override
    public Optional<SoundEvent> getCastStartSound() {
        return Optional.of(SoundEvents.ANVIL_LAND);
    }

    @Override
    public void onCast(Level level, int spellLevel, LivingEntity entity, CastSource castSource, MagicData playerMagicData) {
        if (!(level instanceof ServerLevel serverLevel)) {
            super.onCast(level, spellLevel, entity, castSource, playerMagicData);
            return;
        }

        ItemStack held = entity.getMainHandItem();
        if (!(held.getItem() instanceof SpiritualSwordItem)) {
            held = entity.getOffhandItem();
        }

        SpiritualSwordItem.BladeElement element = (held.getItem() instanceof SpiritualSwordItem)
                ? SpiritualSwordItem.getBladeElement(held)
                : SpiritualSwordItem.BladeElement.NONE;

        int spirit = 0;
        int fortitude = 0;
        if (entity instanceof Player player) {
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null) {
                spirit = com.pablo.tenseicraft.data.AdaptiveDamage.offense(data, player, StatType.SPIRIT);
                fortitude = com.pablo.tenseicraft.data.AdaptiveDamage.offense(data, player, StatType.FORTITUDE);
            }
        }

        double radius = 7.0 + (spellLevel * 0.5);
        float damage = (float) (getSpellPower(spellLevel, entity) + (spirit * 0.15) + (fortitude * 0.15));

        // Sonidos colosales de impacto gravitacional
        serverLevel.playSound(null, entity.getX(), entity.getY(), entity.getZ(),
                SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.2f, 0.6f);
        serverLevel.playSound(null, entity.getX(), entity.getY(), entity.getZ(),
                SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 1.2f, 0.9f);
        serverLevel.playSound(null, entity.getX(), entity.getY(), entity.getZ(),
                SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.9f, 0.5f);
        int domRgb = SpiritualSwordItem.getElementColorRgb(element, false);
        com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendDomainDome(
                serverLevel, entity.getX(), entity.getY() + 0.05D, entity.getZ(), domRgb, (float) radius, 42);
        com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendShockwave(
                serverLevel, entity.getX(), entity.getY() + 0.15D, entity.getZ(), domRgb, (float) radius, 24);
        com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendMagicCircle(
                serverLevel, entity.getX(), entity.getY() + 0.08D, entity.getZ(), entity.getYRot(), 0.0F, domRgb, (float) radius * 0.85F, 36);

        // Polvo sutil de impacto gravitacional
        serverLevel.sendParticles(ParticleTypes.SCULK_SOUL, entity.getX(), entity.getY() + 0.3, entity.getZ(), 14, radius * 0.4, 0.2, radius * 0.4, 0.03);

        // El usuario obtiene Barrera de Resistencia por su dominio espiritual
        entity.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 80 + spellLevel * 20, 1, false, true));

        // Aplastar a todos los enemigos en el área
        AABB area = entity.getBoundingBox().inflate(radius, 3.5, radius);
        List<LivingEntity> targets = serverLevel.getEntitiesOfClass(LivingEntity.class, area,
                e -> e != entity && SpiritualSwordItem.isValidCombatTarget(entity, e));

        for (LivingEntity target : targets) {
            if (entity.distanceTo(target) <= radius) {
                target.hurt(level.damageSources().indirectMagic(entity, entity), damage);

                // Aplastamiento gravitacional hacia abajo
                target.setDeltaMovement(target.getDeltaMovement().x * 0.2, -1.2, target.getDeltaMovement().z * 0.2);
                target.hurtMarked = true;

                // Inmovilización y debilitamiento masivo
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 70 + spellLevel * 10, 3, false, true));
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 70 + spellLevel * 10, 1, false, true));

                // Partículas de caída aplastante
                serverLevel.sendParticles(ParticleTypes.EXPLOSION, target.getX(), target.getY() + 0.2, target.getZ(), 1, 0, 0, 0, 0);

                SpiritualSwordItem.applyElementalStatusEffect(serverLevel, entity, target, element, damage);
            }
        }

        super.onCast(level, spellLevel, entity, castSource, playerMagicData);
    }

    @Override
    public List<MutableComponent> getUniqueInfo(int spellLevel, LivingEntity caster) {
        float power = (float) getSpellPower(spellLevel, caster);
        return List.of(
                Component.translatable("ui.tenseicraft.spell_info.damage", String.format("%.1f", power)),
                Component.translatable("ui.tenseicraft.spell_info.radius", String.format("%.1f", 7.0 + (spellLevel * 0.5)))
        );
    }
}
