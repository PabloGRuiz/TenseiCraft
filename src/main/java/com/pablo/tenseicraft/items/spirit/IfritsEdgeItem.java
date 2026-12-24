package com.pablo.tenseicraft.items.spirit;

import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.magic.reactions.ElementalReactionManager;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Hoja de Ifrit (Ifrit's Edge):
 * - Base equivalente a Netherite (Tiers.NETHERITE).
 * - Pasiva (Aura Ígnea): prende fuego al impacto y otorga inmunidad a fuego/lava mientras se empuña.
 * - Activa (Erupción de Flare Circle): anillo explosivo de llamas en área que aplica cargas de calor (1..3);
 *   al llegar a 3 cargas en un objetivo, detona una explosión térmica de alto daño.
 */
public class IfritsEdgeItem extends SwordItem implements ISpiritWeapon {

    public static final String TAG_HEAT_STACKS = "RpgIfritHeatStacks";
    public static final String TAG_HEAT_EXPIRES = "RpgIfritHeatExpires";
    private static final int COOLDOWN_TICKS = 110; // 5.5s
    private static final int IFRIT_RGB = 0xFF5511;

    public IfritsEdgeItem(Properties properties) {
        super(Tiers.NETHERITE, properties.rarity(Rarity.EPIC).fireResistant()
                .attributes(SwordItem.createAttributes(Tiers.NETHERITE, 3, -2.5F)));
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        boolean res = super.hurtEnemy(stack, target, attacker);
        if (!target.level().isClientSide() && target.level() instanceof ServerLevel sl) {
            target.igniteForSeconds(6.0F);
            addHeatStackAndCheckDetonation(sl, attacker, target, 1);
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
            double radius = 6.0D;
            SpawnVfx3dPayload.sendShockwave(sl, player.getX(), player.getY() + 0.15D, player.getZ(), IFRIT_RGB, (float) radius, 22);
            SpawnVfx3dPayload.sendPillar(sl, player.getX(), player.getY() + 0.05D, player.getZ(), 0xFF8822, 2.1F, 26);
            sl.sendParticles(ParticleTypes.FLAME, player.getX(), player.getY() + 0.6, player.getZ(), 24, 2.2, 0.3, 2.2, 0.08);
            sl.playSound(null, player.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 1.3F, 0.85F);
            sl.playSound(null, player.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.85F, 1.2F);

            AABB area = player.getBoundingBox().inflate(radius, 3.0, radius);
            List<LivingEntity> targets = sl.getEntitiesOfClass(LivingEntity.class, area,
                    e -> SpiritualSwordItem.isValidCombatTarget(player, e));
            for (LivingEntity target : targets) {
                if (player.distanceTo(target) <= radius) {
                    // inFire() no lleva atacante, así que la marca elemental se aplica aparte
                    if (target.hurt(player.damageSources().inFire(), 9.0F)) {
                        float bonus = ElementalReactionManager.onElementalHit(
                                target, player, ElementalReactionManager.Element.FIRE, 9.0F);
                        if (bonus > 0.0F) {
                            target.invulnerableTime = 0;
                            target.hurt(player.damageSources().inFire(), bonus);
                        }
                    }
                    target.igniteForSeconds(8.0F);
                    addHeatStackAndCheckDetonation(sl, player, target, 1);
                }
            }

            player.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
            stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
        }

        player.swing(hand, true);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    public static void addHeatStackAndCheckDetonation(ServerLevel sl, LivingEntity attacker, LivingEntity target, int add) {
        long now = sl.getGameTime();
        long expires = target.getPersistentData().getLong(TAG_HEAT_EXPIRES);
        int stacks = (expires > now) ? target.getPersistentData().getInt(TAG_HEAT_STACKS) : 0;
        stacks += add;

        if (stacks >= 3) {
            // ¡Detonación Térmica al llegar a 3 cargas!
            target.getPersistentData().putInt(TAG_HEAT_STACKS, 0);
            target.getPersistentData().putLong(TAG_HEAT_EXPIRES, 0L);

            float blastDmg = 18.0F;
            target.hurt(attacker instanceof Player p ? p.damageSources().playerAttack(p) : sl.damageSources().onFire(), blastDmg);
            Vec3 launch = new Vec3(0.0, 0.45, 0.0);
            target.setDeltaMovement(target.getDeltaMovement().add(launch));
            target.hurtMarked = true;

            SpawnVfx3dPayload.sendShockwave(sl, target.getX(), target.getY() + 0.25D, target.getZ(), 0xFF3300, 4.5F, 20);
            SpawnVfx3dPayload.sendImpactCross(sl, target.getX(), target.getY() + target.getBbHeight() * 0.55D, target.getZ(),
                    target.getYRot(), 30.0F, 0xFFAA22, 2.4F, 14);
            sl.playSound(null, target.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.1F, 0.9F);
        } else {
            target.getPersistentData().putInt(TAG_HEAT_STACKS, stacks);
            target.getPersistentData().putLong(TAG_HEAT_EXPIRES, now + 200L); // 10s para acumular
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.tenseicraft.ifrits_edge.passive").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("tooltip.tenseicraft.ifrits_edge.active").withStyle(ChatFormatting.RED));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
