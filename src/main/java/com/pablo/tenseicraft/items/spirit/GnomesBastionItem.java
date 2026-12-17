package com.pablo.tenseicraft.items.spirit;

import com.pablo.tenseicraft.events.SpiritWeaponEvents;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Quebrantadora de Gnome (Gnome's Bastion):
 * - Base equivalente a Netherite (Tiers.NETHERITE).
 * - Pasiva (Cuerpo de Basalto): +4 Armadura plana, +0.40 Resistencia al Empuje, y hasta +35% de daño
 *   cuanto más quieto/firme esté el jugador.
 * - Activa (Muralla Sísmica): en tierra levanta un muro temporal de piedra frente al jugador (6s);
 *   si se activa en el aire cayendo, genera un impacto sísmico en área que aturde y derriba enemigos.
 */
public class GnomesBastionItem extends SwordItem implements ISpiritWeapon {

    private static final int COOLDOWN_TICKS = 120; // 6s
    private static final int GNOME_RGB = 0xDD9933;

    public GnomesBastionItem(Properties properties) {
        super(Tiers.NETHERITE, properties.rarity(Rarity.EPIC).attributes(createSpiritAttributes()));
    }

    private static ItemAttributeModifiers createSpiritAttributes() {
        return SwordItem.createAttributes(Tiers.NETHERITE, 3, -2.6F)
                .withModifierAdded(
                        Attributes.ARMOR,
                        new AttributeModifier(
                                ResourceLocation.fromNamespaceAndPath("tenseicraft", "gnomes_bastion_armor"),
                                4.0D,
                                AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND
                )
                .withModifierAdded(
                        Attributes.KNOCKBACK_RESISTANCE,
                        new AttributeModifier(
                                ResourceLocation.fromNamespaceAndPath("tenseicraft", "gnomes_bastion_kb_res"),
                                0.40D,
                                AttributeModifier.Operation.ADD_VALUE),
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
            boolean fallingAttack = !player.onGround() && player.getDeltaMovement().y < -0.08D;

            if (fallingAttack) {
                // Impacto Sísmico Aéreo en área
                double radius = 6.5D;
                SpawnVfx3dPayload.sendShockwave(sl, player.getX(), player.getY() + 0.15D, player.getZ(), GNOME_RGB, (float) radius, 24);
                SpawnVfx3dPayload.sendPillar(sl, player.getX(), player.getY() + 0.05D, player.getZ(), 0xFFCC55, 2.2F, 24);
                sl.playSound(null, player.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 1.2F, 0.7F);
                sl.playSound(null, player.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.95F, 0.8F);

                AABB area = player.getBoundingBox().inflate(radius, 3.5, radius);
                List<LivingEntity> targets = sl.getEntitiesOfClass(LivingEntity.class, area,
                        e -> SpiritualSwordItem.isValidCombatTarget(player, e));
                for (LivingEntity target : targets) {
                    if (player.distanceTo(target) <= radius) {
                        target.hurt(player.damageSources().playerAttack(player), 14.0F);
                        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 70, 3, false, true));
                        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 70, 1, false, true));
                        Vec3 away = target.position().subtract(player.position());
                        Vec3 flat = new Vec3(away.x, 0.0, away.z);
                        if (flat.lengthSqr() > 1.0E-4) flat = flat.normalize().scale(0.95);
                        target.setDeltaMovement(flat.x, 0.55, flat.z);
                        target.hurtMarked = true;
                    }
                }
                player.fallDistance = 0.0F;
            } else {
                // Levantar Muro Temporal de Piedra frente al jugador (5 bloques de ancho × 3 de alto, dura 6s)
                Direction facing = player.getDirection();
                Direction side = facing.getClockWise();
                BlockPos wallCenter = player.blockPosition().relative(facing, 3);
                long expireTick = sl.getGameTime() + 120L;

                for (int w = -2; w <= 2; w++) {
                    for (int h = 0; h < 3; h++) {
                        BlockPos pos = wallCenter.relative(side, w).above(h);
                        if (sl.getBlockState(pos).isAir() || sl.getBlockState(pos).canBeReplaced()) {
                            sl.setBlock(pos, Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 3);
                            SpiritWeaponEvents.registerTemporaryWallBlock(sl, pos, expireTick);
                        }
                    }
                }
                SpawnVfx3dPayload.sendShockwave(sl, wallCenter.getX() + 0.5, wallCenter.getY() + 0.15, wallCenter.getZ() + 0.5,
                        GNOME_RGB, 4.2F, 18);
                sl.playSound(null, wallCenter, SoundEvents.STONE_PLACE, SoundSource.PLAYERS, 1.4F, 0.7F);
                sl.playSound(null, wallCenter, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.75F, 0.65F);
            }

            player.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
            stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
        }

        player.swing(hand, true);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.tenseicraft.gnomes_bastion.passive").withStyle(ChatFormatting.YELLOW));
        tooltip.add(Component.translatable("tooltip.tenseicraft.gnomes_bastion.active").withStyle(ChatFormatting.GOLD));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
