package com.pablo.tenseicraft.magic.spiritual.spells;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.init.ModParticles;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.magic.spiritual.SpiritualSchool;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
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

import java.util.List;
import java.util.Optional;

/**
 * Postura del Espejo Espiritual (Guardia Defensiva + Contraataque 3D):
 * Durante 5–7s envuelve al espadachín en una barrera espiritual que reduce el daño entrante un 60%
 * y devuelve un contraataque cortante 3D a cualquier atacante cercano.
 */
@AutoSpellConfig
public class MirrorStanceSpell extends AbstractSpell {

    public static final String TAG_UNTIL = "RpgMirrorStanceUntil";
    public static final String TAG_LEVEL = "RpgMirrorStanceLevel";

    private final ResourceLocation spellId = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "mirror_stance");
    private final DefaultConfig defaultConfig = new DefaultConfig()
            .setMinRarity(SpellRarity.RARE)
            .setSchoolResource(SpiritualSchool.SPIRITUAL_RESOURCE)
            .setMaxLevel(5)
            .setCooldownSeconds(14)
            .build();

    public MirrorStanceSpell() {
        this.baseManaCost = 35;
        this.manaCostPerLevel = 5;
        this.baseSpellPower = 10;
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
        return SpellAnimations.SELF_CAST_ANIMATION;
    }

    @Override
    public Optional<SoundEvent> getCastStartSound() {
        return Optional.of(SoundEvents.SHIELD_BLOCK);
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
                : SpiritualSwordItem.BladeElement.NONE;
        int rgb = (element == SpiritualSwordItem.BladeElement.NONE) ? 0x66EEFF : ModParticles.getElementColorRgb(element);

        int durationTicks = 100 + (spellLevel * 12); // 5s a 8s
        if (entity instanceof Player player) {
            player.getPersistentData().putLong(TAG_UNTIL, level.getGameTime() + durationTicks);
            player.getPersistentData().putInt(TAG_LEVEL, spellLevel);
        }

        entity.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, durationTicks, 2, false, false, true));
        entity.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, durationTicks, 1, false, false, true));

        SpawnVfx3dPayload.sendDomainDome(sl, entity.getX(), entity.getY() + 0.05D, entity.getZ(), rgb, 2.75F, Math.min(45, durationTicks));
        SpawnVfx3dPayload.sendMagicCircle(sl, entity.getX(), entity.getY() + 0.08D, entity.getZ(), entity.getYRot(), 0.0F, rgb, 2.8F, 36);

        sl.playSound(null, entity.blockPosition(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1.1F, 1.3F);
        sl.playSound(null, entity.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.1F, 1.5F);

        super.onCast(level, spellLevel, entity, castSource, playerMagicData);
    }

    @Override
    public List<MutableComponent> getUniqueInfo(int spellLevel, LivingEntity caster) {
        return List.of(
                Component.translatable("tenseicraft.spiritual_sword.release.mirror_stance"),
                Component.translatable("ui.tenseicraft.spell_info.innate_awakened_type")
        );
    }
}
