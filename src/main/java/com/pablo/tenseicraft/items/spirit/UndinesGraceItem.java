package com.pablo.tenseicraft.items.spirit;

import com.pablo.tenseicraft.events.ReputationEvents;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import com.pablo.tenseicraft.party.PartyManager;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Estocada de Undine (Undine's Grace):
 * - Base equivalente a Netherite (Tiers.NETHERITE), estilo estoque rápido.
 * - Pasiva (Fluidez Cristalina): respiración acuática, sin penalización de movimiento bajo el agua
 *   y aplica Lentitud por presión hidráulica en cada estocada.
 * - Activa (Destello de Marea / Mother's Rosario): dash corto + ráfaga de 5 estocadas rápidas que curan
 *   un porcentaje de vida al portador y aliados cercanos por cada impacto conectado.
 */
public class UndinesGraceItem extends SwordItem implements ISpiritWeapon {

    private static final int COOLDOWN_TICKS = 110; // 5.5s
    private static final int UNDINE_RGB = 0x33AAFF;

    public UndinesGraceItem(Properties properties) {
        super(Tiers.NETHERITE, properties.rarity(Rarity.EPIC)
                .attributes(SwordItem.createAttributes(Tiers.NETHERITE, 3, -1.9F)));
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        boolean res = super.hurtEnemy(stack, target, attacker);
        if (!target.level().isClientSide()) {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 1, false, true));
        }
        return res;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }

        if (!level.isClientSide() && level instanceof ServerLevel sl) {
            Vec3 look = player.getLookAngle().normalize();
            Vec3 flat = new Vec3(look.x, 0.0, look.z);
            if (flat.lengthSqr() > 1.0E-4) flat = flat.normalize();

            // Dash corto hacia adelante
            player.setDeltaMovement(flat.scale(1.15).add(0.0, 0.14, 0.0));
            player.hurtMarked = true;

            // VFX 3D de ráfaga de estocadas Mother's Rosario
            SpawnVfx3dPayload.sendDashBurst(sl, player.getX(), player.getY() + 1.05D, player.getZ(),
                    player.getYRot(), player.getXRot() * 0.35F, UNDINE_RGB, 1.45F, 12);
            SpawnVfx3dPayload.sendSlash(sl, player.getX(), player.getY() + 1.15D, player.getZ(),
                    player.getYRot(), player.getXRot() * 0.45F, -36.0F, UNDINE_RGB, 2.8F, 12);
            SpawnVfx3dPayload.sendSlash(sl, player.getX() + look.x * 1.8D, player.getY() + 1.15D, player.getZ() + look.z * 1.8D,
                    player.getYRot(), player.getXRot() * 0.45F, 36.0F, 0x88EEFF, 2.9F, 14);

            sl.playSound(null, player.blockPosition(), SoundEvents.TRIDENT_RIPTIDE_2.value(), SoundSource.PLAYERS, 1.1F, 1.45F);
            sl.playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.1F, 1.6F);

            // Ráfaga de estocadas en cono frontal (hasta 6 bloques)
            Vec3 center = player.position().add(look.scale(3.0)).add(0.0, 1.0, 0.0);
            AABB hitArea = new AABB(center.x - 3.2, center.y - 1.8, center.z - 3.2,
                    center.x + 3.2, center.y + 1.8, center.z + 3.2);
            List<LivingEntity> targets = sl.getEntitiesOfClass(LivingEntity.class, hitArea,
                    e -> SpiritualSwordItem.isValidCombatTarget(player, e));

            int hitsConnected = 0;
            for (LivingEntity target : targets) {
                target.hurt(player.damageSources().playerAttack(player), 12.5F);
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 70, 1, false, true));
                hitsConnected++;
                SpawnVfx3dPayload.sendImpactCross(sl, target.getX(), target.getY() + target.getBbHeight() * 0.55D, target.getZ(),
                        player.getYRot(), 36.0F, 0x77EEFF, 1.85F, 11);
            }

            // Curación al portador y aliados cercanos por cada impacto conectado (3.5% HP max por impacto, tope 21%)
            if (hitsConnected > 0) {
                float pct = Math.min(0.21F, hitsConnected * 0.035F);
                AABB allyArea = player.getBoundingBox().inflate(7.0, 3.0, 7.0);
                List<LivingEntity> allies = sl.getEntitiesOfClass(LivingEntity.class, allyArea, e ->
                        e.isAlive() && (e == player || e instanceof Player
                                || PartyManager.isAllied(player, e)
                                || player.isAlliedTo(e)
                                || ReputationEvents.isFriendlyCivilianOrNpc(e)));
                for (LivingEntity ally : allies) {
                    ally.heal(Math.max(2.0F, ally.getMaxHealth() * pct));
                    SpawnVfx3dPayload.sendHealAura(sl, ally.getX(), ally.getY() + 0.05D, ally.getZ(), 0x55DDFF, 1.35F, 24);
                }
            }

            player.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
            stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
        }

        player.swing(hand, true);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.tenseicraft.undines_grace.passive").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip.tenseicraft.undines_grace.active").withStyle(ChatFormatting.BLUE));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
