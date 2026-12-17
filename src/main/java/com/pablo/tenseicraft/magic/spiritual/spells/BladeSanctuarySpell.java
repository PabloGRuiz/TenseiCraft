package com.pablo.tenseicraft.magic.spiritual.spells;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.StatType;
import com.pablo.tenseicraft.events.ReputationEvents;
import com.pablo.tenseicraft.magic.spiritual.SpiritualSchool;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import com.pablo.tenseicraft.party.PartyManager;
import io.redspace.ironsspellbooks.api.config.DefaultConfig;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.spells.*;
import io.redspace.ironsspellbooks.api.util.AnimationHolder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Plegaria de la Hoja (Estilo Unohana / Minazuki — Apoyo y Curación):
 * Despliega un santuario espiritual 3D que cura al portador y a todos los aliados cercanos,
 * purifica efectos negativos y restaura 15% de maná a los aliados jugadores.
 */
@AutoSpellConfig
public class BladeSanctuarySpell extends AbstractSpell {

    private final ResourceLocation spellId = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "blade_sanctuary");
    private final DefaultConfig defaultConfig = new DefaultConfig()
            .setMinRarity(SpellRarity.RARE)
            .setSchoolResource(SpiritualSchool.SPIRITUAL_RESOURCE)
            .setMaxLevel(5)
            .setCooldownSeconds(18)
            .build();

    public BladeSanctuarySpell() {
        this.baseManaCost = 50;
        this.manaCostPerLevel = 6;
        this.baseSpellPower = 14;
        this.spellPowerPerLevel = 3;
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
        return SpellAnimations.SELF_CAST_TWO_HANDS;
    }

    @Override
    public Optional<SoundEvent> getCastStartSound() {
        return Optional.of(SoundEvents.BEACON_POWER_SELECT);
    }

    @Override
    public void onCast(Level level, int spellLevel, LivingEntity entity, CastSource castSource, MagicData playerMagicData) {
        if (!(level instanceof ServerLevel sl)) {
            super.onCast(level, spellLevel, entity, castSource, playerMagicData);
            return;
        }

        int spirit = 0;
        if (entity instanceof Player player) {
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null) spirit = data.getTotalStatPoints(player, StatType.SPIRIT);
        }

        double radius = 8.5 + (spellLevel * 1.0);
        float healAmt = 14.0F + (spirit * 0.45F) + (spellLevel * 3.0F);
        int sanctuaryRgb = 0x55FFAA;

        SpawnVfx3dPayload.sendDomainDome(sl, entity.getX(), entity.getY() + 0.05D, entity.getZ(), sanctuaryRgb, (float) radius, 42);
        SpawnVfx3dPayload.sendShockwave(sl, entity.getX(), entity.getY() + 0.15D, entity.getZ(), sanctuaryRgb, (float) radius, 24);

        AABB box = entity.getBoundingBox().inflate(radius, 4.0, radius);
        List<LivingEntity> allies = sl.getEntitiesOfClass(LivingEntity.class, box, e ->
                e.isAlive() && (e == entity || e instanceof Player
                        || PartyManager.isAllied(entity, e)
                        || entity.isAlliedTo(e)
                        || ReputationEvents.isFriendlyCivilianOrNpc(e)));

        for (LivingEntity ally : allies) {
            ally.heal(healAmt);
            ally.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100 + spellLevel * 20, 1, false, false, true));

            // Purificar efectos negativos
            List<MobEffectInstance> harmful = new ArrayList<>();
            for (MobEffectInstance inst : ally.getActiveEffects()) {
                if (inst.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
                    harmful.add(inst);
                }
            }
            for (MobEffectInstance bad : harmful) {
                ally.removeEffect(bad.getEffect());
            }

            if (ally instanceof ServerPlayer allyPlayer && allyPlayer != entity) {
                PlayerRpgData allyData = allyPlayer.getData(ModAttachments.PLAYER_RPG_DATA);
                if (allyData != null) {
                    allyData.addMana(allyPlayer, allyData.getMaxMana(allyPlayer) * 0.15F);
                    ModNetworking.syncMana(allyPlayer);
                }
            }
            SpawnVfx3dPayload.sendHealAura(sl, ally.getX(), ally.getY() + 0.05D, ally.getZ(), sanctuaryRgb, 1.55F, 30);
        }

        sl.playSound(null, entity.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0F, 1.4F);
        sl.playSound(null, entity.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.2F, 1.2F);

        super.onCast(level, spellLevel, entity, castSource, playerMagicData);
    }

    @Override
    public List<MutableComponent> getUniqueInfo(int spellLevel, LivingEntity caster) {
        return List.of(
                Component.translatable("tenseicraft.spiritual_sword.release.blade_sanctuary"),
                Component.translatable("ui.tenseicraft.spell_info.innate_awakened_type")
        );
    }
}
