package com.pablo.tenseicraft.magic.spiritual.spells;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.init.ModParticles;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.magic.spiritual.SpiritualSchool;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import com.pablo.tenseicraft.network.SyncEntityAuraPayload;
import io.redspace.ironsspellbooks.api.config.DefaultConfig;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.spells.*;
import io.redspace.ironsspellbooks.api.util.AnimationHolder;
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
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.Optional;

/**
 * Danza del Aliento Carmesí (Estilo Respiración / Kimetsu):
 * Buff de combate cuerpo a cuerpo durante 12–17s que potencia velocidad, fuerza y prisa,
 * y envuelve cada golpe con la Espada Espiritual en un tajo 3D extra con +30% de daño en arco.
 */
@AutoSpellConfig
public class CrimsonBreathDanceSpell extends AbstractSpell {

    public static final String TAG_UNTIL = "RpgCrimsonBreathUntil";
    public static final String TAG_LEVEL = "RpgCrimsonBreathLevel";

    private final ResourceLocation spellId = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "crimson_breath_dance");
    private final DefaultConfig defaultConfig = new DefaultConfig()
            .setMinRarity(SpellRarity.RARE)
            .setSchoolResource(SpiritualSchool.SPIRITUAL_RESOURCE)
            .setMaxLevel(5)
            .setCooldownSeconds(20)
            .build();

    public CrimsonBreathDanceSpell() {
        this.baseManaCost = 45;
        this.manaCostPerLevel = 6;
        this.baseSpellPower = 12;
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
        return Optional.of(SoundEvents.BLAZE_SHOOT);
    }

    @Override
    public void onCast(Level level, int spellLevel, LivingEntity entity, CastSource castSource, MagicData playerMagicData) {
        if (!(level instanceof ServerLevel sl)) {
            super.onCast(level, spellLevel, entity, castSource, playerMagicData);
            return;
        }

        ItemStack held = entity.getMainHandItem();
        if (!(held.getItem() instanceof SpiritualSwordItem)) held = entity.getOffhandItem();
        SpiritualSwordItem.BladeElement element = (held.getItem() instanceof SpiritualSwordItem)
                ? SpiritualSwordItem.getBladeElement(held)
                : SpiritualSwordItem.BladeElement.IGNIS;
        int rgb = (element == SpiritualSwordItem.BladeElement.NONE) ? 0xFF3B2F : ModParticles.getElementColorRgb(element);

        int durationTicks = 240 + (spellLevel * 20); // 12s a 17s
        if (entity instanceof Player player) {
            player.getPersistentData().putLong(TAG_UNTIL, level.getGameTime() + durationTicks);
            player.getPersistentData().putInt(TAG_LEVEL, spellLevel);
        }

        entity.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, durationTicks, 1, false, false, true));
        entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, durationTicks, 1, false, false, true));
        entity.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, durationTicks, 1, false, false, true));
        entity.addEffect(new MobEffectInstance(MobEffects.REGENERATION, durationTicks, 0, false, false, true));

        SpawnVfx3dPayload.sendPillar(sl, entity.getX(), entity.getY() + 0.05D, entity.getZ(), rgb, 1.9F, 30);
        SpawnVfx3dPayload.sendShockwave(sl, entity.getX(), entity.getY() + 0.15D, entity.getZ(), rgb, 4.8F, 20);
        SpawnVfx3dPayload.sendSlash(sl, entity.getX(), entity.getY() + entity.getBbHeight() * 0.65D, entity.getZ(),
                entity.getYRot(), 0.0F, -32.0F, rgb, 2.8F, 14);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(
                entity, new SyncEntityAuraPayload(entity.getId(), durationTicks, 70.0F + spellLevel * 8.0F, rgb));

        sl.playSound(null, entity.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 1.1F, 1.25F);
        sl.playSound(null, entity.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.2F, 1.1F);

        super.onCast(level, spellLevel, entity, castSource, playerMagicData);
    }

    @Override
    public List<MutableComponent> getUniqueInfo(int spellLevel, LivingEntity caster) {
        return List.of(
                Component.translatable("tenseicraft.spiritual_sword.release.crimson_breath"),
                Component.translatable("ui.tenseicraft.spell_info.innate_awakened_type")
        );
    }
}
