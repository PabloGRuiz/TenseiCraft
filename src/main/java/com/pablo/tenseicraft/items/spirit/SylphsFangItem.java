package com.pablo.tenseicraft.items.spirit;

import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Colmillo de Sylph (Sylph's Fang):
 * - Base equivalente a Netherite (Tiers.NETHERITE).
 * - Pasiva (Brisa Ligera): +18% velocidad de movimiento, +25% velocidad de ataque y -65% daño por caída.
 * - Activa (Tajo Vendaval / Spirit Storm): media luna cortante de viento a distancia que atraviesa enemigos
 *   en línea recta (14 bloques) y los empuja hacia atrás con knockback direccional.
 */
public class SylphsFangItem extends SwordItem implements ISpiritWeapon {

    private static final int COOLDOWN_TICKS = 90; // 4.5s
    private static final int SYLPH_RGB = 0x33FF99;

    public SylphsFangItem(Properties properties) {
        super(Tiers.NETHERITE, properties.rarity(Rarity.EPIC).attributes(createSpiritAttributes()));
    }

    private static ItemAttributeModifiers createSpiritAttributes() {
        return SwordItem.createAttributes(Tiers.NETHERITE, 3, -2.0F)
                .withModifierAdded(
                        Attributes.MOVEMENT_SPEED,
                        new AttributeModifier(
                                ResourceLocation.fromNamespaceAndPath("tenseicraft", "sylphs_fang_speed"),
                                0.18D,
                                AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
                        EquipmentSlotGroup.MAINHAND
                );
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }

        if (!level.isClientSide() && level instanceof ServerLevel sl) {
            Vec3 eye = player.getEyePosition().subtract(0.0, 0.2, 0.0);
            Vec3 look = player.getLookAngle().normalize();

            // VFX 3D de Tajo Vendaval (doble arco esmeralda + ráfaga direccional)
            SpawnVfx3dPayload.sendDashBurst(sl, player.getX(), player.getY() + 1.05D, player.getZ(),
                    player.getYRot(), player.getXRot() * 0.4F, SYLPH_RGB, 1.55F, 12);
            SpawnVfx3dPayload.sendSlash(sl, player.getX(), player.getY() + 1.15D, player.getZ(),
                    player.getYRot(), player.getXRot() * 0.5F, -24.0F, SYLPH_RGB, 3.4F, 14);
            SpawnVfx3dPayload.sendSlash(sl, player.getX() + look.x * 3.5D, player.getY() + 1.15D + look.y * 3.5D, player.getZ() + look.z * 3.5D,
                    player.getYRot(), player.getXRot() * 0.5F, 24.0F, 0x88FFCC, 3.0F, 16);

            sl.playSound(null, player.blockPosition(), SoundEvents.WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 1.2F, 1.35F);
            sl.playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.1F, 1.4F);

            float dmg = 11.0F;
            Set<Integer> hitIds = new HashSet<>();
            for (double d = 1.4; d <= 14.0; d += 1.0) {
                Vec3 pt = eye.add(look.scale(d));
                if (((int) d) % 3 == 0) {
                    sl.sendParticles(ParticleTypes.CLOUD, pt.x, pt.y, pt.z, 2, 0.25, 0.15, 0.25, 0.03);
                }
                AABB box = new AABB(pt.x - 1.7, pt.y - 1.3, pt.z - 1.7, pt.x + 1.7, pt.y + 1.3, pt.z + 1.7);
                List<LivingEntity> targets = sl.getEntitiesOfClass(LivingEntity.class, box,
                        e -> !hitIds.contains(e.getId()) && SpiritualSwordItem.isValidCombatTarget(player, e));
                for (LivingEntity target : targets) {
                    hitIds.add(target.getId());
                    target.hurt(player.damageSources().playerAttack(player), dmg);
                    Vec3 kb = new Vec3(look.x, 0.0, look.z);
                    if (kb.lengthSqr() > 1.0E-4) kb = kb.normalize().scale(1.35);
                    target.setDeltaMovement(target.getDeltaMovement().add(kb.x, 0.42, kb.z));
                    target.hurtMarked = true;
                    SpawnVfx3dPayload.sendImpactCross(sl, target.getX(), target.getY() + target.getBbHeight() * 0.55D, target.getZ(),
                            player.getYRot(), -24.0F, SYLPH_RGB, 1.7F, 10);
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
        tooltip.add(Component.translatable("tooltip.tenseicraft.sylphs_fang.passive").withStyle(ChatFormatting.GREEN));
        tooltip.add(Component.translatable("tooltip.tenseicraft.sylphs_fang.active").withStyle(ChatFormatting.AQUA));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
