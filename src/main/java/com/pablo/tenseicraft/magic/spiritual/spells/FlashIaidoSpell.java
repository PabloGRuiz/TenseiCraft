package com.pablo.tenseicraft.magic.spiritual.spells;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.StatType;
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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Corte del Vacío Relámpago (Estilo Zenitsu / Iaijutsu):
 * Embiste instantáneamente hasta 12 bloques en línea recta, atravesando y cortando a todos los
 * enemigos en la trayectoria con múltiples arcos 3D y aturdimiento breve.
 */
@AutoSpellConfig
public class FlashIaidoSpell extends AbstractSpell {

    private final ResourceLocation spellId = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "flash_iaido");
    private final DefaultConfig defaultConfig = new DefaultConfig()
            .setMinRarity(SpellRarity.RARE)
            .setSchoolResource(SpiritualSchool.SPIRITUAL_RESOURCE)
            .setMaxLevel(5)
            .setCooldownSeconds(10)
            .build();

    public FlashIaidoSpell() {
        this.baseManaCost = 35;
        this.manaCostPerLevel = 5;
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
        return SpellAnimations.SLASH_ANIMATION;
    }

    @Override
    public Optional<SoundEvent> getCastStartSound() {
        return Optional.of(SoundEvents.TRIDENT_RIPTIDE_3.value());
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
                : SpiritualSwordItem.BladeElement.FULGUR;
        int rgb = (element == SpiritualSwordItem.BladeElement.NONE) ? 0xFFEE44 : ModParticles.getElementColorRgb(element);

        int spirit = 0;
        int dex = 0;
        if (entity instanceof Player player) {
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null) {
                spirit = com.pablo.tenseicraft.data.AdaptiveDamage.offense(data, player, StatType.SPIRIT);
                dex = com.pablo.tenseicraft.data.AdaptiveDamage.offense(data, player, StatType.DEXTERITY);
            }
        }

        Vec3 start = entity.position();
        Vec3 eye = entity.getEyePosition();
        Vec3 look = entity.getLookAngle().normalize();
        double maxDist = 11.5 + (spellLevel * 1.2);

        HitResult blockHit = level.clip(new ClipContext(
                eye, eye.add(look.scale(maxDist)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity));
        Vec3 dest = (blockHit.getType() != HitResult.Type.MISS)
                ? blockHit.getLocation().subtract(look.scale(0.85))
                : start.add(look.x * maxDist, Math.max(-2.0, look.y * maxDist * 0.5), look.z * maxDist);

        // VFX 3D de salida (Dash Burst + corte)
        SpawnVfx3dPayload.sendDashBurst(sl, start.x, start.y + 1.05D, start.z,
                entity.getYRot(), entity.getXRot() * 0.35F, rgb, 1.65F, 14);
        SpawnVfx3dPayload.sendSlash(sl, start.x, start.y + 1.1D, start.z,
                entity.getYRot(), entity.getXRot() * 0.45F, -32.0F, rgb, 3.0F, 13);

        // Recorrer la trayectoria y cortar a todos los enemigos atravesados
        float damage = (float) (getSpellPower(spellLevel, entity) + (spirit * 0.25) + (dex * 0.20));
        Vec3 path = dest.subtract(start);
        double pathLen = Math.max(1.0, path.length());
        int steps = Math.max(4, (int) Math.ceil(pathLen / 1.5));
        Set<Integer> hitIds = new HashSet<>();

        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            Vec3 pt = start.add(path.scale(t));
            AABB box = new AABB(pt.x - 1.8, pt.y - 0.5, pt.z - 1.8, pt.x + 1.8, pt.y + 2.5, pt.z + 1.8);
            List<LivingEntity> targets = sl.getEntitiesOfClass(LivingEntity.class, box,
                    e -> !hitIds.contains(e.getId()) && SpiritualSwordItem.isValidCombatTarget(entity, e));
            for (LivingEntity target : targets) {
                hitIds.add(target.getId());
                target.hurt(level.damageSources().indirectMagic(entity, entity), damage);
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 3, false, true));
                SpiritualSwordItem.applyElementalStatusEffect(sl, entity, target, element, damage);
                SpawnVfx3dPayload.sendImpactCross(sl, target.getX(), target.getY() + target.getBbHeight() * 0.55D, target.getZ(),
                        entity.getYRot(), 32.0F, rgb, 2.1F, 12);
            }
        }

        // Teletransportar al destino + tajo final cruzado
        entity.teleportTo(dest.x, dest.y, dest.z);
        entity.fallDistance = 0.0F;
        SpawnVfx3dPayload.sendSlash(sl, dest.x, dest.y + 1.1D, dest.z,
                entity.getYRot(), entity.getXRot() * 0.45F, 34.0F, rgb, 3.4F, 15);
        SpawnVfx3dPayload.sendShockwave(sl, dest.x, dest.y + 0.15D, dest.z, rgb, 4.2F, 18);

        sl.playSound(null, dest.x, dest.y, dest.z, SoundEvents.TRIDENT_THUNDER.value(), SoundSource.PLAYERS, 0.85F, 1.65F);
        sl.playSound(null, dest.x, dest.y, dest.z, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.3F, 1.25F);

        super.onCast(level, spellLevel, entity, castSource, playerMagicData);
    }

    @Override
    public List<MutableComponent> getUniqueInfo(int spellLevel, LivingEntity caster) {
        return List.of(
                Component.translatable("tenseicraft.spiritual_sword.release.flash_iaido"),
                Component.translatable("ui.tenseicraft.spell_info.innate_awakened_type")
        );
    }
}
