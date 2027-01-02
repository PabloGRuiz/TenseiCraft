package com.pablo.tenseicraft.items;

import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.StatType;
import com.pablo.tenseicraft.network.ModNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;

/**
 * Hiddenedge: Espada Espiritual Liberada única de Alice (Ingeniera Espiritual).
 * Habilidad característica: Desplazamiento Sombrío (teletransporte instantáneo a la espalda del objetivo + tajo sombrío).
 */
public class HiddenedgeSwordItem extends SwordItem {

    public static final float SHADOW_SHIFT_MANA_COST = 40.0F;
    public static final int SHADOW_SHIFT_COOLDOWN_TICKS = 100; // 5s

    public HiddenedgeSwordItem(Item.Properties properties) {
        super(Tiers.NETHERITE, properties
                .stacksTo(1)
                .rarity(Rarity.EPIC)
                .fireResistant()
                .attributes(SwordItem.createAttributes(Tiers.NETHERITE, 7, -2.0F)));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResultHolder.pass(stack);
        }
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }

        if (!level.isClientSide() && player instanceof ServerPlayer sp) {
            LivingEntity target = findLookTarget(sp, 18.0D);
            if (target == null) {
                sp.displayClientMessage(Component.translatable("tenseicraft.item.hiddenedge.no_target")
                        .withStyle(ChatFormatting.DARK_PURPLE), true);
                return InteractionResultHolder.fail(stack);
            }

            PlayerRpgData rpg = sp.getData(ModAttachments.PLAYER_RPG_DATA);
            if (rpg != null && !rpg.consumeMana(sp, SHADOW_SHIFT_MANA_COST)) {
                sp.displayClientMessage(Component.translatable("tenseicraft.item.hiddenedge.no_mana",
                        (int) SHADOW_SHIFT_MANA_COST).withStyle(ChatFormatting.RED), true);
                return InteractionResultHolder.fail(stack);
            }
            if (rpg != null) {
                ModNetworking.syncMana(sp);
            }

            float spiritBonus = (rpg != null) ? com.pablo.tenseicraft.data.AdaptiveDamage.offense(rpg, sp, StatType.SPIRIT) * 0.65F : 0.0F;
            float slashDamage = 14.0F + spiritBonus;
            performShadowShift(sp, target, slashDamage);
            sp.getCooldowns().addCooldown(this, SHADOW_SHIFT_COOLDOWN_TICKS);
            sp.displayClientMessage(Component.translatable("tenseicraft.item.hiddenedge.shadow_shift_used")
                    .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD), true);
        }

        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    /**
     * Ejecuta el Desplazamiento Sombrío: desaparece entre sombras, reaparece justo a las espaldas
     * del objetivo mirando hacia él y ejecuta un tajo sombrío letal.
     */
    public static void performShadowShift(LivingEntity caster, LivingEntity target, float slashDamage) {
        if (caster == null || target == null || !target.isAlive() || !(caster.level() instanceof ServerLevel sl)) {
            return;
        }

        // Partículas en origen
        sl.sendParticles(ParticleTypes.SQUID_INK, caster.getX(), caster.getY() + 1.0, caster.getZ(), 18, 0.35, 0.6, 0.35, 0.06);
        sl.sendParticles(ParticleTypes.LARGE_SMOKE, caster.getX(), caster.getY() + 1.0, caster.getZ(), 14, 0.35, 0.55, 0.35, 0.04);
        sl.playSound(null, caster.getX(), caster.getY(), caster.getZ(),
                SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.0F, 0.72F);

        // Posición detrás de la espalda del objetivo
        Vec3 targetLook = target.getLookAngle();
        Vec3 horizLook = new Vec3(targetLook.x, 0.0, targetLook.z);
        if (horizLook.lengthSqr() < 1.0E-4) {
            horizLook = caster.position().subtract(target.position());
            horizLook = new Vec3(horizLook.x, 0.0, horizLook.z);
        }
        if (horizLook.lengthSqr() < 1.0E-4) {
            horizLook = new Vec3(0.0, 0.0, 1.0);
        }
        Vec3 behindDir = horizLook.normalize().scale(-1.95D);
        double destX = target.getX() + behindDir.x;
        double destY = target.getY();
        double destZ = target.getZ() + behindDir.z;

        // Orientar al lanzador mirando directamente hacia la espalda del objetivo
        double dx = target.getX() - destX;
        double dz = target.getZ() - destZ;
        float yaw = (float) (Math.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F;

        caster.teleportTo(destX, destY, destZ);
        caster.setYRot(yaw);
        caster.setYHeadRot(yaw);
        caster.yBodyRot = yaw;
        caster.swing(InteractionHand.MAIN_HAND, true);

        // Tajo sombrío
        if (caster instanceof Player p) {
            target.hurt(sl.damageSources().playerAttack(p), slashDamage);
        } else {
            target.hurt(sl.damageSources().mobAttack(caster), slashDamage);
        }

        // Partículas y sonido del corte sombrío
        sl.sendParticles(ParticleTypes.SWEEP_ATTACK, target.getX(), target.getY() + 1.1, target.getZ(), 3, 0.35, 0.2, 0.35, 0.0);
        sl.sendParticles(ParticleTypes.SQUID_INK, target.getX(), target.getY() + 1.0, target.getZ(), 24, 0.45, 0.55, 0.45, 0.09);
        sl.sendParticles(ParticleTypes.WITCH, target.getX(), target.getY() + 1.0, target.getZ(), 18, 0.4, 0.5, 0.4, 0.06);
        sl.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.2F, 0.65F);
        sl.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 0.9F, 1.35F);
    }

    private static LivingEntity findLookTarget(ServerPlayer player, double maxRange) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        AABB box = player.getBoundingBox().inflate(maxRange);

        List<LivingEntity> candidates = player.serverLevel().getEntitiesOfClass(
                LivingEntity.class,
                box,
                e -> e != player && e.isAlive() && !e.isSpectator() && player.hasLineOfSight(e)
        );

        return candidates.stream()
                .filter(e -> {
                    Vec3 toEntity = e.getBoundingBox().getCenter().subtract(eye);
                    double dist = toEntity.length();
                    if (dist > maxRange || dist < 0.5) return false;
                    return look.dot(toEntity.normalize()) > 0.72;
                })
                .min(Comparator.comparingDouble(e -> e.distanceToSqr(player)))
                .orElse(null);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tenseicraft.item.hiddenedge.lore1").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
        tooltip.add(Component.translatable("tenseicraft.item.hiddenedge.lore2").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tenseicraft.item.hiddenedge.ability", (int) SHADOW_SHIFT_MANA_COST).withStyle(ChatFormatting.LIGHT_PURPLE));
    }
}
