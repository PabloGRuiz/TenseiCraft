package com.pablo.tenseicraft.entities;

import com.pablo.tenseicraft.data.ThreatRanked;

import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.entities.ai.TelegraphedAttack;
import com.pablo.tenseicraft.items.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Jefe de la Prueba 2 de Iniciación de los Segadores Espirituales: Redfox (Especialista en Combate).
 * - A diferencia de Alice, Redfox nunca pudo despertar su Espada Espiritual y domina la Fuerza Primordial.
 * - Combate físico explosivo: embestidas primordiales, ondas de choque en área y liberación de Fuerza Primordial en Fase 2.
 * - Si el retador posee alma Alta o Irregular, le anticipa que volverán a verse en un futuro cercano.
 */
public class RedfoxBossEntity extends Monster implements ThreatRanked {

    private static final EntityDataAccessor<Integer> DATA_PHASE =
            SynchedEntityData.defineId(RedfoxBossEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_CINEMATIC_MODE =
            SynchedEntityData.defineId(RedfoxBossEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_CINEMATIC_TICKS =
            SynchedEntityData.defineId(RedfoxBossEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_EATING_TICKS =
            SynchedEntityData.defineId(RedfoxBossEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_RANK_ORDINAL =
            SynchedEntityData.defineId(RedfoxBossEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_PRIMORDIAL_ACTIVE =
            SynchedEntityData.defineId(RedfoxBossEntity.class, EntityDataSerializers.BOOLEAN);

    public static final int CINE_NONE = 0;
    public static final int CINE_INTRO = 1;
    public static final int CINE_PHASE2 = 2;

    private final ServerBossEvent bossEvent = (ServerBossEvent) new ServerBossEvent(
            Component.translatable("tenseicraft.boss.redfox.bar", ThreatLevel.C.getShortBadge()),
            BossEvent.BossBarColor.WHITE,
            BossEvent.BossBarOverlay.NOTCHED_10
    ).setDarkenScreen(false);

    @Nullable
    private UUID challengerUuid = null;
    private double baseDamageValue = 12.5D;
    private boolean phase2Triggered = false;

    private final TelegraphedAttack telegraph = new TelegraphedAttack(this);
    private int dashCooldown = 80;
    private int shockwaveCooldown = 140;
    private int salmonCooldown = 360;
    private int eatingTicks = 0;

    public RedfoxBossEntity(EntityType<? extends Monster> entityType, Level level) {
        super(entityType, level);
        this.xpReward = 500;
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 144.0D)
                .add(Attributes.ATTACK_DAMAGE, 12.5D)
                .add(Attributes.ARMOR, 8.0D)
                .add(Attributes.ARMOR_TOUGHNESS, 2.5D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.65D)
                .add(Attributes.MOVEMENT_SPEED, 0.36D)
                .add(Attributes.FOLLOW_RANGE, 64.0D);
    }

    public void configureForChallenger(ServerPlayer challenger) {
        this.challengerUuid = challenger.getUUID();
        PlayerRpgData rpg = challenger.getData(ModAttachments.PLAYER_RPG_DATA);
        AdventurerRank playerRank = (rpg != null) ? rpg.getRank() : AdventurerRank.D;

        ThreatLevel[] threats = ThreatLevel.values();
        int bossIdx = Math.max(ThreatLevel.C.ordinal(), Math.min(ThreatLevel.HAZARD.ordinal(), playerRank.getIndex() + 1));
        ThreatLevel bossThreat = threats[bossIdx];
        this.entityData.set(DATA_RANK_ORDINAL, bossThreat.ordinal());

        double targetBaseHp = bossThreat.getTargetHp() * 2.0D;
        AttributeInstance hpAttr = this.getAttribute(Attributes.MAX_HEALTH);
        if (hpAttr != null) {
            hpAttr.setBaseValue(targetBaseHp);
            this.setHealth(this.getMaxHealth());
        }

        this.baseDamageValue = Math.max(11.0D, bossThreat.getTargetDamage() * 1.08D);
        AttributeInstance dmgAttr = this.getAttribute(Attributes.ATTACK_DAMAGE);
        if (dmgAttr != null) {
            dmgAttr.setBaseValue(this.baseDamageValue);
        }

        AttributeInstance armorAttr = this.getAttribute(Attributes.ARMOR);
        if (armorAttr != null) {
            armorAttr.setBaseValue(Math.max(6.0D, bossThreat.getTargetArmor() + 2.0D));
        }

        AttributeInstance toughAttr = this.getAttribute(Attributes.ARMOR_TOUGHNESS);
        if (toughAttr != null) {
            toughAttr.setBaseValue(Math.max(2.0D, bossThreat.getTargetToughness() + 1.5D));
        }

        AttributeInstance spdAttr = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (spdAttr != null) {
            spdAttr.setBaseValue(Math.min(0.42D, 0.35D + bossThreat.getTargetSpeedBonus() * 0.35D));
        }

        // Espada espiritual sin despertar (nunca pudo liberarla)
        this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.SPIRITUAL_SWORD.get()));
        this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
        this.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        this.setDropChance(EquipmentSlot.OFFHAND, 0.0F);

        Component title = Component.translatable("tenseicraft.boss.redfox.bar", bossThreat.getShortBadge());
        this.setCustomName(title);
        this.setCustomNameVisible(true);
        this.bossEvent.setName(title);

        this.entityData.set(DATA_PHASE, 1);
        startCinematic(CINE_INTRO, 170);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_PHASE, 1);
        builder.define(DATA_CINEMATIC_MODE, CINE_NONE);
        builder.define(DATA_CINEMATIC_TICKS, 0);
        builder.define(DATA_EATING_TICKS, 0);
        builder.define(DATA_RANK_ORDINAL, ThreatLevel.C.ordinal());
        builder.define(DATA_PRIMORDIAL_ACTIVE, false);
    }

    public int getPhase() {
        return this.entityData.get(DATA_PHASE);
    }

    public int getCinematicMode() {
        return this.entityData.get(DATA_CINEMATIC_MODE);
    }

    public int getCinematicTicks() {
        return this.entityData.get(DATA_CINEMATIC_TICKS);
    }

    public boolean isInCinematic() {
        return getCinematicMode() != CINE_NONE && getCinematicTicks() > 0;
    }

    public boolean isEatingSalmon() {
        return this.entityData.get(DATA_EATING_TICKS) > 0;
    }

    public boolean isPrimordialActive() {
        return this.entityData.get(DATA_PRIMORDIAL_ACTIVE);
    }

    public ThreatLevel getRedfoxThreatLevel() {
        ThreatLevel[] vals = ThreatLevel.values();
        int idx = this.entityData.get(DATA_RANK_ORDINAL);
        return vals[Math.max(0, Math.min(vals.length - 1, idx))];
    }

    private void startCinematic(int mode, int durationTicks) {
        this.telegraph.cancel();
        this.entityData.set(DATA_CINEMATIC_MODE, mode);
        this.entityData.set(DATA_CINEMATIC_TICKS, durationTicks);
        this.eatingTicks = 0;
        this.entityData.set(DATA_EATING_TICKS, 0);
        this.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new RedfoxMeleeGoal(this, 1.28D, true));
        this.goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 32.0F));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true,
                e -> e instanceof Player pl && pl.isAlive() && !pl.isCreative() && !pl.isSpectator()));
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (isInCinematic()) {
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        this.bossEvent.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        this.bossEvent.removePlayer(player);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        this.bossEvent.setProgress(this.getHealth() / this.getMaxHealth());

        if (!(this.level() instanceof ServerLevel sl)) {
            return;
        }

        Player targetPlayer = findChallengerOrNearestPlayer(sl);
        if (targetPlayer != null && (this.getTarget() == null || !this.getTarget().isAlive())) {
            this.setTarget(targetPlayer);
        }

        if (isPrimordialActive() && this.tickCount % 3 == 0) {
            sl.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.0, this.getZ(), 4, 0.4, 0.6, 0.4, 0.04);
            sl.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 0.5, this.getZ(), 3, 0.45, 0.35, 0.45, 0.03);
        }

        if (isInCinematic()) {
            this.getNavigation().stop();
            this.setDeltaMovement(0.0, Math.min(0.0, this.getDeltaMovement().y), 0.0);
            if (targetPlayer != null) {
                this.getLookControl().setLookAt(targetPlayer, 30.0F, 30.0F);
            }
            handleCinematicTick(sl, targetPlayer);
            return;
        }

        float hpRatio = this.getHealth() / Math.max(1.0F, this.getMaxHealth());
        if (!phase2Triggered && hpRatio <= 0.50F) {
            phase2Triggered = true;
            this.entityData.set(DATA_PHASE, 2);
            this.bossEvent.setColor(BossEvent.BossBarColor.YELLOW);
            startCinematic(CINE_PHASE2, 110);
            broadcastToArena(sl, Component.translatable("tenseicraft.boss.redfox.phase2.line1")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.FOX_SCREECH, SoundSource.HOSTILE, 1.1F, 0.9F);
            return;
        }

        // Ataque pesado en carga (ya avisado en el suelo)
        if (this.telegraph.tick()) {
            return;
        }

        // Pausa táctica para comer salmón cocido (+5% HP)
        if (this.eatingTicks > 0) {
            this.eatingTicks--;
            this.entityData.set(DATA_EATING_TICKS, this.eatingTicks);
            this.getNavigation().stop();
            this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
            if (targetPlayer != null) {
                this.getLookControl().setLookAt(targetPlayer, 30.0F, 30.0F);
            }
            if (this.eatingTicks % 6 == 0) {
                sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                        SoundEvents.GENERIC_EAT, SoundSource.HOSTILE, 1.0F, 1.0F);
                sl.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.COOKED_SALMON)),
                        this.getX(), this.getY() + 1.45, this.getZ(), 6, 0.18, 0.12, 0.18, 0.05);
            }
            if (this.eatingTicks == 0) {
                this.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
                this.heal(this.getMaxHealth() * 0.05F);
                sl.sendParticles(ParticleTypes.HEART, this.getX(), this.getY() + 1.5, this.getZ(), 6, 0.35, 0.25, 0.35, 0.03);
            }
            return;
        }

        if (salmonCooldown > 0) salmonCooldown--;
        if (salmonCooldown <= 0 && hpRatio < 0.90F) {
            salmonCooldown = 360 + this.random.nextInt(100);
            this.eatingTicks = 55;
            this.entityData.set(DATA_EATING_TICKS, this.eatingTicks);
            this.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.COOKED_SALMON));
            broadcastToArena(sl, Component.translatable("tenseicraft.boss.redfox.salmon_pause")
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            return;
        }

        if (targetPlayer == null || !targetPlayer.isAlive()) {
            return;
        }

        double distSq = this.distanceToSqr(targetPlayer);
        if (dashCooldown > 0) dashCooldown--;
        if (shockwaveCooldown > 0) shockwaveCooldown--;

        // Embestida Primordial para cerrar distancia o combo
        if (dashCooldown <= 0 && this.onGround() && distSq >= 16.0D && distSq <= 400.0D && this.hasLineOfSight(targetPlayer)) {
            dashCooldown = isPrimordialActive() ? 95 : 135;
            double speed = isPrimordialActive() ? 1.55D : 1.25D;
            Vec3 dir = TelegraphedAttack.flatDirection(this.position(), targetPlayer.position());
            TelegraphedAttack.line(sl, this.position(), dir, TelegraphedAttack.DANGER, TelegraphedAttack.dashReach(speed), 16);
            this.telegraph.start(16, true, () -> performPrimordialDash(sl, dir, speed));
            return;
        }

        // Onda de Choque de Fuerza Primordial en área cercana
        if (shockwaveCooldown <= 0 && distSq <= 64.0D) {
            shockwaveCooldown = isPrimordialActive() ? 150 : 210;
            TelegraphedAttack.circle(sl, this.position(), TelegraphedAttack.DANGER, shockwaveRadius(), 20);
            this.telegraph.start(20, true, () -> unleashPrimordialShockwave(sl));
        }
    }

    private void performPrimordialDash(ServerLevel sl, Vec3 dir, double speed) {
        this.setDeltaMovement(dir.x * speed, 0.26D, dir.z * speed);
        this.hurtMarked = true;
        this.swing(InteractionHand.MAIN_HAND, true);
        sl.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 0.5, this.getZ(), 18, 0.3, 0.2, 0.3, 0.08);
        sl.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.0, this.getZ(), 12, 0.3, 0.3, 0.3, 0.08);
        sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.1F, 0.85F);
    }

    private double shockwaveRadius() {
        return isPrimordialActive() ? 7.5D : 5.5D;
    }

    private void unleashPrimordialShockwave(ServerLevel sl) {
        this.swing(InteractionHand.MAIN_HAND, true);
        double radius = shockwaveRadius();
        float dmg = (float) (this.baseDamageValue * (isPrimordialActive() ? 1.35D : 1.05D));

        AABB box = this.getBoundingBox().inflate(radius, 3.0D, radius);
        for (Player p : sl.getEntitiesOfClass(Player.class, box, LivingEntity::isAlive)) {
            if (p.isCreative() || p.isSpectator() || !TelegraphedAttack.isInside(p, this.position(), radius)) continue;
            p.hurt(sl.damageSources().mobAttack(this), dmg);
            Vec3 away = p.position().subtract(this.position());
            Vec3 horiz = new Vec3(away.x, 0.0, away.z);
            if (horiz.lengthSqr() < 1.0E-4) horiz = new Vec3(0.0, 0.0, 1.0);
            p.setDeltaMovement(horiz.normalize().scale(1.4D).add(0.0, 0.45D, 0.0));
            p.hurtMarked = true;
        }

        sl.sendParticles(ParticleTypes.SONIC_BOOM, this.getX(), this.getY() + 0.8, this.getZ(), 1, 0, 0, 0, 0);
        com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendShockwave(
                sl, this.getX(), this.getY() + 0.08D, this.getZ(),
                0xFFF2B8, isPrimordialActive() ? 7.2F : 5.2F, 18);
        sl.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 0.6, this.getZ(), 36, 1.8, 0.4, 1.8, 0.12);
        sl.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 0.3, this.getZ(), 28, 1.8, 0.2, 1.8, 0.08);
        sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 1.1F, 1.1F);
        broadcastToArena(sl, Component.translatable("tenseicraft.boss.redfox.shockwave")
                .withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD));
    }

    private void handleCinematicTick(ServerLevel sl, @Nullable Player targetPlayer) {
        int mode = getCinematicMode();
        int rem = getCinematicTicks();

        if (mode == CINE_INTRO) {
            if (rem == 165) {
                broadcastToArena(sl, Component.translatable("tenseicraft.boss.redfox.intro.line1")
                        .withStyle(ChatFormatting.GOLD));
            } else if (rem == 105) {
                broadcastToArena(sl, Component.translatable("tenseicraft.boss.redfox.intro.line2")
                        .withStyle(ChatFormatting.WHITE));
            } else if (rem == 45) {
                broadcastToArena(sl, Component.translatable("tenseicraft.boss.redfox.intro.line3")
                        .withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD));
                sl.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.0, this.getZ(), 24, 0.5, 0.6, 0.5, 0.08);
            }
        } else if (mode == CINE_PHASE2) {
            if (rem % 4 == 0) {
                sl.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 1.0, this.getZ(), 10, 0.6, 0.8, 0.6, 0.08);
                sl.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.1, this.getZ(), 10, 0.6, 0.9, 0.6, 0.10);
            }
            if (rem == 55) {
                broadcastToArena(sl, Component.translatable("tenseicraft.boss.redfox.phase2.release")
                        .withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD));
                this.entityData.set(DATA_PRIMORDIAL_ACTIVE, true);
                applyPrimordialForceBoost();

                sl.sendParticles(ParticleTypes.FLASH, this.getX(), this.getY() + 1.2, this.getZ(), 2, 0.2, 0.2, 0.2, 0.0);
                com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendPillar(
                        sl, this.getX(), this.getY(), this.getZ(), 0xFFE680, 2.4F, 38);
                sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                        SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 1.3F, 1.2F);
                sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                        SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 1.2F, 1.1F);
            }
        }

        int nextRem = rem - 1;
        this.entityData.set(DATA_CINEMATIC_TICKS, Math.max(0, nextRem));
        if (nextRem <= 0) {
            this.entityData.set(DATA_CINEMATIC_MODE, CINE_NONE);
        }
    }

    private void applyPrimordialForceBoost() {
        AttributeInstance dmgAttr = this.getAttribute(Attributes.ATTACK_DAMAGE);
        if (dmgAttr != null) {
            dmgAttr.setBaseValue(this.baseDamageValue * 1.45D);
        }
        AttributeInstance spdAttr = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (spdAttr != null) {
            spdAttr.setBaseValue(Math.min(0.47D, spdAttr.getBaseValue() * 1.20D));
        }
        AttributeInstance armorAttr = this.getAttribute(Attributes.ARMOR);
        if (armorAttr != null) {
            armorAttr.setBaseValue(armorAttr.getBaseValue() + 6.0D);
        }
        this.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 2400, 1, false, false));
        this.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 2400, 1, false, false));
    }

    @Nullable
    private Player findChallengerOrNearestPlayer(ServerLevel sl) {
        if (challengerUuid != null) {
            Player p = sl.getPlayerByUUID(challengerUuid);
            if (p != null && p.isAlive() && !p.isSpectator()) {
                return p;
            }
        }
        return sl.getNearestPlayer(this, 96.0D);
    }

    private void broadcastToArena(ServerLevel sl, Component msg) {
        for (ServerPlayer sp : sl.players()) {
            if (sp.distanceToSqr(this) <= 10000.0D) {
                sp.sendSystemMessage(msg);
            }
        }
    }

    @Override
    public void die(DamageSource damageSource) {
        if (this.level() instanceof ServerLevel sl) {
            broadcastToArena(sl, Component.translatable("tenseicraft.boss.redfox.defeated")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        }
        super.die(damageSource);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (challengerUuid != null) tag.putUUID("ChallengerUuid", challengerUuid);
        tag.putInt("Phase", getPhase());
        tag.putInt("RankOrdinal", this.entityData.get(DATA_RANK_ORDINAL));
        tag.putDouble("BaseDamage", baseDamageValue);
        tag.putBoolean("Phase2Triggered", phase2Triggered);
        tag.putBoolean("PrimordialActive", isPrimordialActive());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("ChallengerUuid")) this.challengerUuid = tag.getUUID("ChallengerUuid");
        if (tag.contains("Phase")) this.entityData.set(DATA_PHASE, tag.getInt("Phase"));
        if (tag.contains("RankOrdinal")) this.entityData.set(DATA_RANK_ORDINAL, tag.getInt("RankOrdinal"));
        if (tag.contains("BaseDamage")) this.baseDamageValue = tag.getDouble("BaseDamage");
        this.phase2Triggered = tag.getBoolean("Phase2Triggered");
        this.entityData.set(DATA_PRIMORDIAL_ACTIVE, tag.getBoolean("PrimordialActive"));
        if (this.hasCustomName()) {
            this.bossEvent.setName(this.getDisplayName());
        }
    }

    private static class RedfoxMeleeGoal extends MeleeAttackGoal {
        private final RedfoxBossEntity redfox;

        RedfoxMeleeGoal(RedfoxBossEntity mob, double speedModifier, boolean followingTargetEvenIfNotSeen) {
            super(mob, speedModifier, followingTargetEvenIfNotSeen);
            this.redfox = mob;
        }

        @Override
        public boolean canUse() {
            return !redfox.isInCinematic() && !redfox.isEatingSalmon() && !redfox.telegraph.isRooted() && super.canUse();
        }

        @Override
        public boolean canContinueToUse() {
            return !redfox.isInCinematic() && !redfox.isEatingSalmon() && !redfox.telegraph.isRooted() && super.canContinueToUse();
        }
    }

    /** Rango de Amenaza declarado: el mismo que muestra su nombre (ver ThreatRanked). */
    @Override
    public ThreatLevel getThreatRank() {
        return getRedfoxThreatLevel();
    }
}
