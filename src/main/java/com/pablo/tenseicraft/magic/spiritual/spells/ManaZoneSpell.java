package com.pablo.tenseicraft.magic.spiritual.spells;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.events.ModAttributesHandler;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.events.GrimoireEvents;
import com.pablo.tenseicraft.magic.GrimoireAffinity;
import com.pablo.tenseicraft.magic.GrimoireElementHelper;
import com.pablo.tenseicraft.magic.spiritual.SpiritualSchool;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.network.SyncManaZonePayload;
import io.redspace.ironsspellbooks.api.config.DefaultConfig;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import io.redspace.ironsspellbooks.api.spells.CastType;
import io.redspace.ironsspellbooks.api.spells.SpellAnimations;
import io.redspace.ironsspellbooks.api.spells.SpellRarity;
import io.redspace.ironsspellbooks.api.util.AnimationHolder;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Hechizo único de los Magos de la Corte (enseñado por el Mago Anciano): Zona de Maná (Mana Zone).
 * Despliega una esfera de maná escalada por el maná máximo y poder mágico del usuario,
 * otorga +50% de poder mágico y revela con Glowing a toda entidad dentro de su dominio.
 */
public class ManaZoneSpell extends AbstractSpell {

    private final ResourceLocation spellId = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "mana_zone");

    private final DefaultConfig defaultConfig = new DefaultConfig()
            .setMinRarity(SpellRarity.EPIC)
            .setSchoolResource(SpiritualSchool.SPIRITUAL_RESOURCE)
            .setMaxLevel(5)
            .setCooldownSeconds(25)
            .build();

    public ManaZoneSpell() {
        this.baseManaCost = 60;
        this.manaCostPerLevel = 10;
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
        return SpellAnimations.SELF_CAST_TWO_HANDS;
    }

    @Override
    public Optional<SoundEvent> getCastStartSound() {
        return Optional.of(SoundEvents.BEACON_ACTIVATE);
    }

    public static float computeManaZoneRadius(Player player, PlayerRpgData data) {
        if (player == null) {
            return 10.0F;
        }
        float maxMana = (data != null) ? data.getMaxMana(player) : 100.0F;
        double spellPower = 1.0;
        try {
            AttributeInstance inst = player.getAttribute(AttributeRegistry.SPELL_POWER);
            if (inst != null) {
                spellPower = inst.getValue();
            } else if (data != null) {
                spellPower = 1.0 + data.getMagicRelationSpellPowerBonus(player);
            }
        } catch (Throwable ignored) {
            if (data != null) {
                spellPower = 1.0 + data.getMagicRelationSpellPowerBonus(player);
            }
        }

        // Evitar que el propio bono de +50% de Zona de Maná infle el radio al relanzarla
        if (data != null && player.level() != null && data.isManaZoneActive(player.level().getGameTime())) {
            spellPower /= 1.0 + com.pablo.tenseicraft.skills.FactionEffects.manaZonePower(data);
        }

        double manaScale = Math.sqrt(Math.max(0.0, maxMana)) * 0.42;
        double powerScale = Math.max(0.0, spellPower - 1.0) * 3.0;
        // Expansión (Facción): +2/+4/+6 de radio, aparte del tope de 30
        return (float) Math.max(7.5, Math.min(30.0, 5.5 + manaScale + powerScale))
                + com.pablo.tenseicraft.skills.FactionEffects.manaZoneExtraRadius(data);
    }

    public static int getElementColorRgb(SpiritualSwordItem.BladeElement element) {
        if (element == null) {
            return 0x3EC6FF;
        }
        return switch (element) {
            case IGNIS -> 0xFF7A18;
            case FULGUR -> 0xFFEE33;
            case GLACIES -> 0x45E6FF;
            case UMBRA -> 0xA832FF;
            case LUX -> 0xFFF099;
            case NATURA -> 0x3CE078;
            case SANGUIS -> 0xE62848;
            case ARCANA -> 0x4CA8FF;
            default -> 0x3EC6FF;
        };
    }

    @Override
    public void onCast(Level level, int spellLevel, LivingEntity entity, CastSource castSource, MagicData playerMagicData) {
        if (!(level instanceof ServerLevel serverLevel) || !(entity instanceof ServerPlayer player)) {
            super.onCast(level, spellLevel, entity, castSource, playerMagicData);
            return;
        }

        PlayerRpgData rpgData = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (rpgData == null) {
            super.onCast(level, spellLevel, entity, castSource, playerMagicData);
            return;
        }

        long gameTime = serverLevel.getGameTime();
        if (player.isShiftKeyDown() && rpgData.isManaZoneActive(gameTime)) {
            rpgData.clearManaZone();
            ModAttributesHandler.updatePlayerAttributes(player);
            ModNetworking.syncToPlayer(player);
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(
                    player,
                    new SyncManaZonePayload(player.getId(), 0L, 0.0F, 0)
            );
            serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.9F, 1.15F);
            player.displayClientMessage(
                    Component.translatable("tenseicraft.spell.mana_zone.deactivated").withStyle(ChatFormatting.GRAY),
                    true
            );
            super.onCast(level, spellLevel, entity, castSource, playerMagicData);
            return;
        }

        int durationTicks = 400 + (Math.max(0, spellLevel - 1) * 80); // 20s a 36s
        float radius = computeManaZoneRadius(player, rpgData);
        SpiritualSwordItem.BladeElement element = GrimoireElementHelper.resolvePlayerElement(player, rpgData);
        int colorRgb = getElementColorRgb(element);

        rpgData.activateManaZone(gameTime, durationTicks, radius);
        ModAttributesHandler.updatePlayerAttributes(player);
        ModNetworking.syncToPlayer(player);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(
                player,
                new SyncManaZonePayload(player.getId(), durationTicks, radius, colorRgb)
        );

        serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0F, 1.2F);
        serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1.0F, 1.15F);
        serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 0.9F, 1.1F);

        double ringRadius = Math.min(radius, 6.0);
        for (int i = 0; i < 24; i++) {
            double angle = (Math.PI * 2.0 * i) / 24.0;
            double px = player.getX() + Math.cos(angle) * ringRadius;
            double pz = player.getZ() + Math.sin(angle) * ringRadius;
            serverLevel.sendParticles(ParticleTypes.END_ROD, px, player.getY() + 1.0, pz, 1, 0.05, 0.2, 0.05, 0.03);
            if (i % 2 == 0) {
                GrimoireElementHelper.spawnElementParticles(serverLevel, px, player.getY() + 1.1, pz, element);
            }
        }
        serverLevel.sendParticles(ParticleTypes.ENCHANT, player.getX(), player.getY() + 1.2, player.getZ(),
                40, 0.8, 0.8, 0.8, 0.25);
        com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendDomainDome(
                serverLevel, player.getX(), player.getY() + 0.05D, player.getZ(),
                colorRgb, Math.min(12.0F, radius), 50);
        com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendShockwave(
                serverLevel, player.getX(), player.getY() + 0.15D, player.getZ(),
                colorRgb, Math.min(10.0F, radius * 0.85F), 26);

        boolean high = GrimoireAffinity.isHighManaZone(rpgData);
        if (high) {
            // High Mana Zone: Escudo Mágico Protector alrededor del cuerpo del mago
            com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendDomainDome(
                    serverLevel, player.getX(), player.getY() + 0.05D, player.getZ(),
                    colorRgb, 1.6F, 60);
            com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendPillar(
                    serverLevel, player.getX(), player.getY(), player.getZ(),
                    colorRgb, 1.5F, 40);
            serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.0F, 0.85F);
            GrimoireEvents.applyHighManaZoneShield(player, rpgData, true);
        }

        player.displayClientMessage(
                Component.translatable(high ? "tenseicraft.spell.high_mana_zone.activated" : "tenseicraft.spell.mana_zone.activated",
                        String.format("%.1f", radius), durationTicks / 20)
                        .withStyle(high ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.AQUA, ChatFormatting.BOLD),
                true
        );

        super.onCast(level, spellLevel, entity, castSource, playerMagicData);
    }

    @Override
    public List<MutableComponent> getUniqueInfo(int spellLevel, LivingEntity caster) {
        float previewRadius = (caster instanceof Player p)
                ? computeManaZoneRadius(p, p.getData(ModAttachments.PLAYER_RPG_DATA))
                : 10.0F;
        int durationSec = 20 + (Math.max(0, spellLevel - 1) * 4);
        boolean high = caster instanceof Player p2
                && GrimoireAffinity.isHighManaZone(p2.getData(ModAttachments.PLAYER_RPG_DATA));
        List<MutableComponent> info = new ArrayList<>();
        if (high) {
            info.add(Component.translatable("tenseicraft.spell.high_mana_zone.info_title")
                    .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
        }
        info.add(Component.translatable("tenseicraft.spell.mana_zone.info_radius", String.format("%.1f", previewRadius)));
        info.add(Component.translatable("tenseicraft.spell.mana_zone.info_duration", durationSec));
        info.add(Component.translatable("tenseicraft.spell.mana_zone.info_power"));
        info.add(Component.translatable("tenseicraft.spell.mana_zone.info_detect"));
        if (high) {
            info.add(Component.translatable("tenseicraft.spell.high_mana_zone.info_shield").withStyle(ChatFormatting.LIGHT_PURPLE));
        } else {
            info.add(Component.translatable("tenseicraft.spell.high_mana_zone.info_locked", GrimoireAffinity.HIGH_MANA_ZONE)
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        return info;
    }
}
