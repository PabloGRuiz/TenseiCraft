package com.pablo.tenseicraft.magic.spiritual.spells;

import com.pablo.tenseicraft.TenseiCraftMod;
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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Optional;

/**
 * Técnica Espiritual Nº 6: Afinidad Mágica (Grado Principiante - Rama Ingeniero)
 * Cántico: «Anima Aether Fluctuo!»
 * Estabiliza el flujo de maná, potencia la regeneración mágica y resuena con la espada espiritual.
 */
public class MagicAffinitySpell extends AbstractSpell {

    private final ResourceLocation spellId = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "magic_affinity");

    private final DefaultConfig defaultConfig = new DefaultConfig()
            .setMinRarity(SpellRarity.COMMON)
            .setSchoolResource(SpiritualSchool.SPIRITUAL_RESOURCE)
            .setMaxLevel(10)
            .setCooldownSeconds(15)
            .build();

    public MagicAffinitySpell() {
        this.baseManaCost = 40;
        this.manaCostPerLevel = 4;
        this.baseSpellPower = 1;
        this.spellPowerPerLevel = 1;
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
        return SpellAnimations.SELF_CAST_ANIMATION;
    }

    @Override
    public Optional<SoundEvent> getCastStartSound() {
        return Optional.of(SoundEvents.AMETHYST_BLOCK_CHIME);
    }

    @Override
    public void onCast(Level level, int spellLevel, LivingEntity entity, CastSource castSource, MagicData playerMagicData) {
        if (entity instanceof Player player) {
            ItemStack mainHand = player.getMainHandItem();
            if (mainHand.getItem() instanceof SpiritualSwordItem && !SpiritualSwordItem.isSoulBound(mainHand)) {
                // Si la espada es virgen y tiene nombre, forjar vínculo
                if (mainHand.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)) {
                    SpiritualSwordItem.bindSoulVassal(mainHand, player);
                }
            } else if (mainHand.getItem() instanceof SpiritualSwordItem && SpiritualSwordItem.isSoulBound(mainHand)) {
                int currentAff = SpiritualSwordItem.getAffinity(mainHand);
                SpiritualSwordItem.setAffinity(mainHand, currentAff + 2 + spellLevel);
            }
        }

        // Restaura maná instantáneo
        if (playerMagicData != null) {
            playerMagicData.addMana(15.0f + (spellLevel * 5.0f));
        }

        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.ENCHANT, entity.getX(), entity.getY() + 1.2, entity.getZ(), 40, 0.5, 0.6, 0.5, 0.2);
            serverLevel.sendParticles(ParticleTypes.GLOW, entity.getX(), entity.getY() + 0.8, entity.getZ(), 20, 0.4, 0.5, 0.4, 0.05);
            SpawnLodestoneVfxPayload.send(
                    serverLevel, SpawnLodestoneVfxPayload.TYPE_VORTEX_SWIRL,
                    entity.getX(), entity.getY() + 0.3, entity.getZ(), 0, 0, 0, 0x45D9FF, 1.8f, 26);
        }

        super.onCast(level, spellLevel, entity, castSource, playerMagicData);
    }

    @Override
    public List<MutableComponent> getUniqueInfo(int spellLevel, LivingEntity caster) {
        float manaBonus = 15.0f + (spellLevel * 5.0f);
        return List.of(
                Component.translatable("ui.tenseicraft.technique_chant", "«Anima Aether Fluctuo!»"),
                Component.translatable("ui.tenseicraft.tier_info", Component.translatable("ui.tenseicraft.tier.beginner_engineer")),
                Component.translatable("ui.tenseicraft.spell_info.mana_restore", (int) manaBonus),
                Component.translatable("ui.tenseicraft.spell_info.sword_affinity_resonance")
        );
    }
}
