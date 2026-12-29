package com.pablo.tenseicraft.entities;

import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.party.PartyManager;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;

/**
 * Proyectil de la Aguja de Tomper:
 * - Impacto en enemigo: daño perforante + ralentización breve ("cosido").
 * - Impacto en aliado / mascota: sutura mágica (+4 HP y partículas de corazón).
 */
public class ThrownNeedleEntity extends AbstractArrow {

    private int lifeTicks = 0;

    public ThrownNeedleEntity(EntityType<? extends ThrownNeedleEntity> type, Level level) {
        super(type, level);
        this.pickup = Pickup.DISALLOWED;
        this.setBaseDamage(7.5D);
    }

    public ThrownNeedleEntity(Level level, LivingEntity shooter) {
        super(ModEntities.THROWN_NEEDLE.get(), shooter, level, new ItemStack(ModItems.TOMPER_NEEDLE.get()), null);
        this.pickup = Pickup.DISALLOWED;
        this.setBaseDamage(7.5D);
    }

    @Override
    protected ItemStack getDefaultPickupItem() {
        return new ItemStack(ModItems.TOMPER_NEEDLE.get());
    }

    @Override
    public void tick() {
        super.tick();
        this.lifeTicks++;
        if (this.level().isClientSide && !this.inGround) {
            // Estela de hilo mágico brillante
            this.level().addParticle(ParticleTypes.END_ROD,
                    this.getX(), this.getY(), this.getZ(), 0.0D, 0.0D, 0.0D);
        }
        if (!this.level().isClientSide && (this.lifeTicks > 120 || (this.inGround && this.inGroundTime > 30))) {
            this.discard();
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        Entity target = result.getEntity();
        Entity owner = this.getOwner();

        if (!this.level().isClientSide && target instanceof LivingEntity livingTarget) {
            boolean isAlly = owner instanceof LivingEntity livingOwner && PartyManager.isAllied(livingOwner, livingTarget);
            if (isAlly) {
                // Sutura mágica sobre aliados
                livingTarget.heal(4.0F);
                if (this.level() instanceof ServerLevel serverLevel) {
                    serverLevel.sendParticles(ParticleTypes.HEART,
                            livingTarget.getX(), livingTarget.getY() + livingTarget.getBbHeight() * 0.7D, livingTarget.getZ(),
                            5, 0.3D, 0.3D, 0.3D, 0.02D);
                    serverLevel.playSound(null, livingTarget.getX(), livingTarget.getY(), livingTarget.getZ(),
                            SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.7F, 1.5F);
                }
                this.discard();
                return;
            }

            // Enemigo: daño perforante + breve costura ralentizadora
            livingTarget.hurt(this.damageSources().arrow(this, owner != null ? owner : this), (float) this.getBaseDamage());
            livingTarget.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 0, false, true));
            if (this.level() instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(ParticleTypes.CRIT,
                        livingTarget.getX(), livingTarget.getY() + livingTarget.getBbHeight() * 0.6D, livingTarget.getZ(),
                        8, 0.25D, 0.25D, 0.25D, 0.08D);
                serverLevel.playSound(null, livingTarget.getX(), livingTarget.getY(), livingTarget.getZ(),
                        SoundEvents.ARROW_HIT, SoundSource.PLAYERS, 0.85F, 1.4F);
            }
            this.discard();
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        if (!this.level().isClientSide) {
            this.level().playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.TRIDENT_HIT_GROUND, SoundSource.PLAYERS, 0.5F, 1.7F);
        }
    }
}
