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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Optional;

/**
 * Tempestad de Hojas Espirituales (Estilo Zaraki / Torbellino Cortante):
 * Desata durante 6–8s un vórtice cortante alrededor del usuario que lanza pulsos de tajos 3D
 * cada 0.6s contra los enemigos cercanos y destruye proyectiles hostiles que intenten entrar.
 */
@AutoSpellConfig
public class BladeTempestSpell extends AbstractSpell {

    public static final String TAG_UNTIL = "RpgBladeTempestUntil";
    public static final String TAG_LEVEL = "RpgBladeTempestLevel";

    private final ResourceLocation spellId = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "blade_tempest");
    private final DefaultConfig defaultConfig = new DefaultConfig()
            .setMinRarity(SpellRarity.RARE)
            .setSchoolResource(SpiritualSchool.SPIRITUAL_RESOURCE)
            .setMaxLevel(5)
            .setCooldownSeconds(16)
            .build();

    public BladeTempestSpell() {
        this.baseManaCost = 45;
        this.manaCostPerLevel = 6;
        this.baseSpellPower = 8;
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
        return SpellAnimations.ONE_HANDED_VERTICAL_UPSWING_ANIMATION;
    }

    @Override
    public Optional<SoundEvent> getCastStartSound() {
        return Optional.of(SoundEvents.WARDEN_SONIC_BOOM);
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
        int rgb = ModParticles.getElementColorRgb(element);

        int durationTicks = 120 + (spellLevel * 12); // 6s a 9s
        if (entity instanceof Player player) {
            player.getPersistentData().putLong(TAG_UNTIL, level.getGameTime() + durationTicks);
            player.getPersistentData().putInt(TAG_LEVEL, spellLevel);
        }

        SpawnVfx3dPayload.sendPillar(sl, entity.getX(), entity.getY() + 0.05D, entity.getZ(), rgb, 2.2F, 34);
        SpawnVfx3dPayload.sendShockwave(sl, entity.getX(), entity.getY() + 0.15D, entity.getZ(), rgb, 5.5F, 22);

        sl.playSound(null, entity.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.3F, 0.85F);
        sl.playSound(null, entity.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.9F, 1.3F);

        super.onCast(level, spellLevel, entity, castSource, playerMagicData);
    }

    @Override
    public List<MutableComponent> getUniqueInfo(int spellLevel, LivingEntity caster) {
        return List.of(
                Component.translatable("tenseicraft.spiritual_sword.release.blade_tempest"),
                Component.translatable("ui.tenseicraft.spell_info.innate_awakened_type")
        );
    }
}
