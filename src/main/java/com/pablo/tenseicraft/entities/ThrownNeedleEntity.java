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
    /** Aguja lanzada por un hechizo de Tomper: daño mágico (escala con el Poder de Hechizo, no con Destreza). */
    @org.jetbrains.annotations.Nullable
    private io.redspace.ironsspellbooks.api.spells.AbstractSpell sourceSpell;
    private float spellDamage = 0.0F;
    private int maxLifeTicks = 120;
    /** Agujas de la Tormenta: no curan aliados ni dejan rastro pesado. */
    private boolean stormNeedle = false;

    /** Convierte la aguja en un proyectil de hechizo. */
    public ThrownNeedleEntity asSpell(io.redspace.ironsspellbooks.api.spells.AbstractSpell spell, float damage,
                                      int lifeTicks, boolean storm) {
        this.sourceSpell = spell;
        this.spellDamage = damage;
        this.maxLifeTicks = lifeTicks;
        this.stormNeedle = storm;
        return this;
    }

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
        if (this.level().isClientSide && !this.inGround && (this.lifeTicks % 3 == 0 || this.getId() % 4 == 0)) {
            // Estela de hilo mágico brillante
            this.level().addParticle(ParticleTypes.END_ROD,
                    this.getX(), this.getY(), this.getZ(), 0.0D, 0.0D, 0.0D);
        }
        int maxLife = this.sourceSpell != null ? this.maxLifeTicks : 120;
        int groundLife = this.sourceSpell != null ? 8 : 30;
        if (!this.level().isClientSide && (this.lifeTicks > maxLife || (this.inGround && this.inGroundTime > groundLife))) {
            this.discard();
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        Entity target = result.getEntity();
        Entity owner = this.getOwner();

        if (!this.level().isClientSide && target instanceof LivingEntity livingTarget) {
            boolean isAlly = owner instanceof LivingEntity livingOwner
                    && (livingOwner == livingTarget || PartyManager.isAllied(livingOwner, livingTarget));
            if (isAlly && this.stormNeedle) {
                // La Tormenta atraviesa a los aliados sin tocarlos
                return;
            }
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
            if (this.sourceSpell != null && owner != null) {
                // Cada aguja cuenta: cientos de agujas no se pierden en los marcos de invulnerabilidad
                if (this.stormNeedle) livingTarget.invulnerableTime = 0;
                io.redspace.ironsspellbooks.damage.DamageSources.applyDamage(livingTarget, this.spellDamage,
                        this.sourceSpell.getDamageSource(this, owner));
            } else {
                livingTarget.hurt(this.damageSources().arrow(this, owner != null ? owner : this), (float) this.getBaseDamage());
            }
            livingTarget.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 0, false, true));
            if (this.level() instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(ParticleTypes.CRIT,
                        livingTarget.getX(), livingTarget.getY() + livingTarget.getBbHeight() * 0.6D, livingTarget.getZ(),
                        this.stormNeedle ? 2 : 8, 0.25D, 0.25D, 0.25D, 0.08D);
                if (!this.stormNeedle || this.random.nextInt(6) == 0) {
                    serverLevel.playSound(null, livingTarget.getX(), livingTarget.getY(), livingTarget.getZ(),
                            SoundEvents.ARROW_HIT, SoundSource.PLAYERS, 0.85F, 1.4F);
                }
            }
            this.discard();
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        if (!this.level().isClientSide && (!this.stormNeedle || this.random.nextInt(8) == 0)) {
            this.level().playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.TRIDENT_HIT_GROUND, SoundSource.PLAYERS, 0.5F, 1.7F);
        }
    }
}
