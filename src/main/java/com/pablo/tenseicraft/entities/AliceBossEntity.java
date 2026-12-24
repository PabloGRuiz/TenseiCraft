package com.pablo.tenseicraft.entities;

import com.pablo.tenseicraft.data.ThreatRanked;

import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.entities.ai.TelegraphedAttack;
import com.pablo.tenseicraft.items.HiddenedgeSwordItem;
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
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * Jefe de Prueba de Iniciación de los Segadores Espirituales: Alice (Ingeniera Espiritual).
 * - Se combate en la dimensión "Between Worlds" (Entre Mundos).
 * - Rango superior en 1 al del jugador con el DOBLE de vida normal de ese rango (+ multiplicador global x3).
 * - Elemento único: Sombras (Shadow Balls, Clones de Sombra, Hiddenedge + Desplazamiento Sombrío).
 * - 3 Fases con cinemáticas estilo Reimu + pausas periódicas comiendo pan (+5% HP).
 */
public class AliceBossEntity extends Monster implements ThreatRanked {

    private static final EntityDataAccessor<Integer> DATA_PHASE =
            SynchedEntityData.defineId(AliceBossEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_CINEMATIC_MODE =
            SynchedEntityData.defineId(AliceBossEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_CINEMATIC_TICKS =
            SynchedEntityData.defineId(AliceBossEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_EATING_TICKS =
            SynchedEntityData.defineId(AliceBossEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_RANK_ORDINAL =
            SynchedEntityData.defineId(AliceBossEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_RESONANCE_ACTIVE =
            SynchedEntityData.defineId(AliceBossEntity.class, EntityDataSerializers.BOOLEAN);

    public static final int CINE_NONE = 0;
    public static final int CINE_INTRO = 1;
    public static final int CINE_PHASE2 = 2;
    public static final int CINE_PHASE3 = 3;

    private final ServerBossEvent bossEvent = (ServerBossEvent) new ServerBossEvent(
            Component.translatable("tenseicraft.boss.alice.bar", ThreatLevel.C.getShortBadge()),
            BossEvent.BossBarColor.PURPLE,
            BossEvent.BossBarOverlay.NOTCHED_10
    ).setDarkenScreen(false);

    @Nullable
    private UUID challengerUuid = null;
    private double baseDamageValue = 11.5D;
    private boolean phase2Triggered = false;
    private boolean phase3Triggered = false;

    private static final double SHADOW_SHIFT_RADIUS = 2.6D;
    private static final double PARALIZE_RADIUS = 2.2D;

    private final TelegraphedAttack telegraph = new TelegraphedAttack(this);
    private int physicalBoostCooldown = 80;
    private int paralizeCooldown = 120;
    private int shadowBallCooldown = 50;
    private int shadowCloneResummonCooldown = 520;
    private int shadowShiftCooldown = 90;
    private int breadCooldown = 340;
    private int eatingTicks = 0;

    public AliceBossEntity(EntityType<? extends Monster> entityType, Level level) {
        super(entityType, level);
        this.xpReward = 450;
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 144.0D) // Base C x2 (se reconfigura según rango del retador)
                .add(Attributes.ATTACK_DAMAGE, 11.5D)
                .add(Attributes.ARMOR, 8.0D)
                .add(Attributes.ARMOR_TOUGHNESS, 2.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.55D)
                .add(Attributes.MOVEMENT_SPEED, 0.34D)
                .add(Attributes.FOLLOW_RANGE, 64.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_PHASE, 1);
        builder.define(DATA_CINEMATIC_MODE, CINE_NONE);
        builder.define(DATA_CINEMATIC_TICKS, 0);
        builder.define(DATA_EATING_TICKS, 0);
        builder.define(DATA_RANK_ORDINAL, ThreatLevel.C.ordinal());
        builder.define(DATA_RESONANCE_ACTIVE, false);
    }

    /**
     * Configura a Alice con 1 rango superior al del retador y el DOBLE de la vida normal de ese rango.
     */
    public void configureForChallenger(ServerPlayer challenger) {
        this.challengerUuid = challenger.getUUID();
        PlayerRpgData rpg = challenger.getData(ModAttachments.PLAYER_RPG_DATA);
        AdventurerRank playerRank = (rpg != null) ? rpg.getRank() : AdventurerRank.D;

        ThreatLevel[] threats = ThreatLevel.values();
        int aliceThreatIdx = Math.max(ThreatLevel.C.ordinal(), Math.min(ThreatLevel.HAZARD.ordinal(), playerRank.getIndex() + 1));
        ThreatLevel aliceThreat = threats[aliceThreatIdx];
        this.entityData.set(DATA_RANK_ORDINAL, aliceThreat.ordinal());

        // Doble de vida normal de ese rango (el multiplicador global x3 de MobRankEvents se aplicará al añadir al nivel)
        double targetBaseHp = aliceThreat.getTargetHp() * 2.0D;
        AttributeInstance hpAttr = this.getAttribute(Attributes.MAX_HEALTH);
        if (hpAttr != null) {
            hpAttr.setBaseValue(targetBaseHp);
            this.setHealth(this.getMaxHealth());
        }

        this.baseDamageValue = Math.max(10.0D, aliceThreat.getTargetDamage());
        AttributeInstance dmgAttr = this.getAttribute(Attributes.ATTACK_DAMAGE);
        if (dmgAttr != null) {
            dmgAttr.setBaseValue(this.baseDamageValue);
        }

        AttributeInstance armorAttr = this.getAttribute(Attributes.ARMOR);
        if (armorAttr != null) {
            armorAttr.setBaseValue(Math.max(6.0D, aliceThreat.getTargetArmor() + 2.0D));
        }

        AttributeInstance toughAttr = this.getAttribute(Attributes.ARMOR_TOUGHNESS);
        if (toughAttr != null) {
            toughAttr.setBaseValue(Math.max(1.5D, aliceThreat.getTargetToughness() + 1.0D));
        }

        AttributeInstance spdAttr = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (spdAttr != null) {
            spdAttr.setBaseValue(Math.min(0.40D, 0.33D + aliceThreat.getTargetSpeedBonus() * 0.35D));
        }

        this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.SPIRITUAL_SWORD.get()));
        this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
        this.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        this.setDropChance(EquipmentSlot.OFFHAND, 0.0F);

        Component title = Component.translatable("tenseicraft.boss.alice.bar", aliceThreat.getShortBadge());
        this.setCustomName(title);
        this.setCustomNameVisible(true);
        this.bossEvent.setName(title);

        // Iniciar cinemática introductoria (170 ticks = 8.5s)
        this.entityData.set(DATA_PHASE, 1);
        startCinematic(CINE_INTRO, 170);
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

    public boolean isEatingBread() {
        return this.entityData.get(DATA_EATING_TICKS) > 0;
    }

    public boolean isResonanceActive() {
        return this.entityData.get(DATA_RESONANCE_ACTIVE);
    }

    public ThreatLevel getAliceThreatLevel() {
        ThreatLevel[] vals = ThreatLevel.values();
        int idx = this.entityData.get(DATA_RANK_ORDINAL);
        return vals[Math.max(0, Math.min(vals.length - 1, idx))];
    }

    @Nullable
    public UUID getChallengerUuid() {
        return challengerUuid;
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
        this.goalSelector.addGoal(1, new AliceMeleeGoal(this, 1.24D, true));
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
        if (source.getEntity() instanceof ShadowCloneEntity clone && clone.isHostileToPlayers()) {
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

        // Mantener al retador como objetivo principal
        Player targetPlayer = findChallengerOrNearestPlayer(sl);
        if (targetPlayer != null && (this.getTarget() == null || !this.getTarget().isAlive())) {
            this.setTarget(targetPlayer);
        }

        // Partículas de aura en Resonancia Espiritual (Fase 3)
        if (isResonanceActive() && this.tickCount % 3 == 0) {
            sl.sendParticles(ParticleTypes.SQUID_INK, this.getX(), this.getY() + 1.0, this.getZ(), 4, 0.4, 0.6, 0.4, 0.03);
            sl.sendParticles(ParticleTypes.WITCH, this.getX(), this.getY() + 1.1, this.getZ(), 3, 0.45, 0.55, 0.45, 0.04);
        }

        // 1. Procesamiento de cinemáticas (Intro, Fase 2, Fase 3)
        if (isInCinematic()) {
            this.getNavigation().stop();
            this.setDeltaMovement(0.0, Math.min(0.0, this.getDeltaMovement().y), 0.0);
            if (targetPlayer != null) {
                this.getLookControl().setLookAt(targetPlayer, 30.0F, 30.0F);
            }
            handleCinematicTick(sl, targetPlayer);
            return;
        }

        // 2. Comprobar umbrales de transición de fase (70% -> Fase 2 | 30% -> Fase 3)
        float hpRatio = this.getHealth() / Math.max(1.0F, this.getMaxHealth());
        if (!phase2Triggered && hpRatio <= 0.70F) {
            phase2Triggered = true;
            this.entityData.set(DATA_PHASE, 2);
            this.bossEvent.setColor(BossEvent.BossBarColor.BLUE);
            startCinematic(CINE_PHASE2, 105);
            broadcastToArena(sl, Component.translatable("tenseicraft.boss.alice.phase2.line1")
                    .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
            sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 0.85F, 1.35F);
            return;
        }
        if (!phase3Triggered && hpRatio <= 0.30F) {
            phase3Triggered = true;
            this.entityData.set(DATA_PHASE, 3);
            this.bossEvent.setColor(BossEvent.BossBarColor.RED);
            dismissAliceShadowClones(sl);
            startCinematic(CINE_PHASE3, 125);
            broadcastToArena(sl, Component.translatable("tenseicraft.boss.alice.phase3.line1")
                    .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD));
            sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 1.2F, 0.7F);
            return;
        }

        // Ataque pesado en carga (ya avisado en el suelo)
        if (this.telegraph.tick()) {
            return;
        }

        // 3. Pausa táctica para comer pan (+5% HP, dando respiro al jugador)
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
                        SoundEvents.GENERIC_EAT, SoundSource.HOSTILE, 1.0F, 0.95F + this.random.nextFloat() * 0.15F);
                sl.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.BREAD)),
                        this.getX(), this.getY() + 1.45, this.getZ(), 6, 0.18, 0.12, 0.18, 0.05);
            }
            if (this.eatingTicks == 0) {
                this.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
                float healAmt = this.getMaxHealth() * 0.05F;
                this.heal(healAmt);
                sl.sendParticles(ParticleTypes.HEART, this.getX(), this.getY() + 1.5, this.getZ(), 6, 0.35, 0.25, 0.35, 0.03);
                sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                        SoundEvents.PLAYER_BURP, SoundSource.HOSTILE, 0.7F, 1.15F);
            }
            return;
        }

        if (breadCooldown > 0) breadCooldown--;
        if (breadCooldown <= 0 && hpRatio < 0.92F) {
            breadCooldown = 360 + this.random.nextInt(100); // cada ~18-23s
            this.eatingTicks = 55; // 2.75s de pausa comiendo pan
            this.entityData.set(DATA_EATING_TICKS, this.eatingTicks);
            this.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.BREAD));
            broadcastToArena(sl, Component.translatable("tenseicraft.boss.alice.bread_pause")
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            return;
        }

        // 4. Inteligencia de combate según fase
        if (targetPlayer == null || !targetPlayer.isAlive()) {
            return;
        }

        int phase = getPhase();
        double distSq = this.distanceToSqr(targetPlayer);

        if (physicalBoostCooldown > 0) physicalBoostCooldown--;
        if (paralizeCooldown > 0) paralizeCooldown--;
        if (shadowBallCooldown > 0) shadowBallCooldown--;
        if (shadowCloneResummonCooldown > 0) shadowCloneResummonCooldown--;
        if (shadowShiftCooldown > 0) shadowShiftCooldown--;

        if (phase == 1 || phase == 2) {
            // Técnica Espiritual Nro. 1: Physical Boost
            if (physicalBoostCooldown <= 0) {
                physicalBoostCooldown = 460;
                castPhysicalBoost(sl);
            }

            // Técnica Espiritual Nro. 3: Low Paralize
            if (paralizeCooldown <= 0 && distSq <= 484.0D && this.hasLineOfSight(targetPlayer)) {
                paralizeCooldown = 260;
                Vec3 spot = targetPlayer.position();
                TelegraphedAttack.circle(sl, spot, TelegraphedAttack.ABYSS, PARALIZE_RADIUS, 18);
                this.telegraph.start(18, false, () -> castLowParalize(sl, targetPlayer, spot));
                return;
            }

            // Técnica Espiritual Nro. 5: Shadow Ball (Elemento Sombras)
            if (shadowBallCooldown <= 0 && distSq <= 900.0D && this.hasLineOfSight(targetPlayer)) {
                shadowBallCooldown = (phase == 2) ? 55 : 48;
                prepareShadowBall(sl, targetPlayer, false);
                return;
            }

            // En Fase 2, si el jugador eliminó todos los clones, Alice puede re-invocar clones tras enfriamiento largo
            if (phase == 2 && shadowCloneResummonCooldown <= 0) {
                int aliveClones = sl.getEntitiesOfClass(ShadowCloneEntity.class, this.getBoundingBox().inflate(96.0D),
                        c -> c.isAlive() && c.isHostileToPlayers() && this.getUUID().equals(c.getOwnerUuid())).size();
                if (aliveClones == 0) {
                    shadowCloneResummonCooldown = 560;
                    summonThreeShadowClones(sl);
                } else {
                    shadowCloneResummonCooldown = 160;
                }
            }
        } else {
            // FASE 3: Hiddenedge + Resonancia Espiritual -> Combate cuerpo a cuerpo + Desplazamiento Sombrío
            // + Shadow Balls únicamente si el jugador se aleja
            if (shadowShiftCooldown <= 0 && distSq <= 625.0D && distSq >= 9.0D) {
                shadowShiftCooldown = 110; // cada 5.5s
                Vec3 spot = targetPlayer.position();
                TelegraphedAttack.circle(sl, spot, TelegraphedAttack.ABYSS, SHADOW_SHIFT_RADIUS, 16);
                this.telegraph.start(16, true, () -> performShadowShift(sl, targetPlayer, spot));
            } else if (shadowBallCooldown <= 0 && distSq > 81.0D && distSq <= 1024.0D && this.hasLineOfSight(targetPlayer)) {
                // Solo dispara Shadow Balls en Fase 3 si el jugador se aleja (> 9 bloques)
                shadowBallCooldown = 58;
                prepareShadowBall(sl, targetPlayer, true);
            }
        }
    }

    /** Desplazamiento Sombrío: solo corta si el jugador sigue en el círculo marcado; si no, Alice aparece allí y falla. */
    private void performShadowShift(ServerLevel sl, Player target, Vec3 spot) {
        if (target.isAlive() && TelegraphedAttack.isInside(target, spot, SHADOW_SHIFT_RADIUS)) {
            HiddenedgeSwordItem.performShadowShift(this, target, (float) (this.baseDamageValue * 1.45D));
        } else {
            sl.sendParticles(ParticleTypes.SQUID_INK, this.getX(), this.getY() + 1.0, this.getZ(), 18, 0.35, 0.6, 0.35, 0.06);
            this.teleportTo(spot.x, spot.y, spot.z);
            this.swing(InteractionHand.MAIN_HAND, true);
            sl.playSound(null, spot.x, spot.y, spot.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.0F, 0.72F);
            sl.playSound(null, spot.x, spot.y, spot.z, SoundEvents.PLAYER_ATTACK_NODAMAGE, SoundSource.HOSTILE, 1.0F, 0.9F);
        }
        com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendDashBurst(
                sl, this.getX(), this.getY() + 1.0D, this.getZ(), this.getYRot(), 0.0F, 0x8822EE, 1.5F, 10);
        com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendSlash(
                sl, this.getX(), this.getY() + 1.1D, this.getZ(), this.getYRot(), 0.0F, -25.0F, 0xAA33FF, 2.5F, 10);
        broadcastToArena(sl, Component.translatable("tenseicraft.boss.alice.shadow_shift")
                .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
    }

    private void prepareShadowBall(ServerLevel sl, LivingEntity target, boolean empowered) {
        Vec3 aim = target.getBoundingBox().getCenter();
        int flight = TelegraphedAttack.flightTicks(this.getEyePosition(), aim, empowered ? 1.55D : 1.30D);
        TelegraphedAttack.target(sl, target.position(), TelegraphedAttack.ABYSS, 3.0D, 15 + flight);
        this.telegraph.start(15, false, () -> castShadowBall(sl, aim, empowered));
    }

    private void handleCinematicTick(ServerLevel sl, @Nullable Player targetPlayer) {
        int mode = getCinematicMode();
        int rem = getCinematicTicks();

        if (mode == CINE_INTRO) {
            if (rem == 165) {
                broadcastToArena(sl, Component.translatable("tenseicraft.boss.alice.intro.line1")
                        .withStyle(ChatFormatting.AQUA));
            } else if (rem == 105) {
                broadcastToArena(sl, Component.translatable("tenseicraft.boss.alice.intro.line2")
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
            } else if (rem == 45) {
                broadcastToArena(sl, Component.translatable("tenseicraft.boss.alice.intro.line3")
                        .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD));
                sl.sendParticles(ParticleTypes.SQUID_INK, this.getX(), this.getY() + 1.0, this.getZ(), 24, 0.5, 0.6, 0.5, 0.06);
            }
        } else if (mode == CINE_PHASE2) {
            // Empuja lejos al jugador con habilidad desconocida
            if (rem == 60 && targetPlayer != null) {
                Vec3 away = targetPlayer.position().subtract(this.position());
                Vec3 horiz = new Vec3(away.x, 0.0, away.z);
                if (horiz.lengthSqr() < 1.0E-4) horiz = new Vec3(0.0, 0.0, 1.0);
                Vec3 push = horiz.normalize().scale(2.4D).add(0.0, 0.55D, 0.0);
                targetPlayer.setDeltaMovement(push);
                targetPlayer.hurtMarked = true;

                sl.sendParticles(ParticleTypes.SONIC_BOOM, this.getX(), this.getY() + 1.1, this.getZ(), 1, 0, 0, 0, 0);
                com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendShockwave(
                        sl, this.getX(), this.getY() + 0.08D, this.getZ(), 0x9933FF, 6.5F, 20);
                sl.sendParticles(ParticleTypes.REVERSE_PORTAL, this.getX(), this.getY() + 1.0, this.getZ(), 50, 1.6, 0.6, 1.6, 0.14);
                sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                        SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 1.2F, 1.25F);
            }
            // Invoca 3 clones de sombra mediante Técnica Espiritual Nro. 15
            if (rem == 25) {
                broadcastToArena(sl, Component.translatable("tenseicraft.boss.alice.phase2.summon_chant")
                        .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD));
                com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendMagicCircle(
                        sl, this.getX(), this.getY() + 0.08D, this.getZ(), this.getYRot(), 0.0F, 0x7722DD, 3.6F, 40);
                summonThreeShadowClones(sl);
            }
        } else if (mode == CINE_PHASE3) {
            // Animación de liberación de Hiddenedge + Resonancia Espiritual
            if (rem % 4 == 0) {
                sl.sendParticles(ParticleTypes.SQUID_INK, this.getX(), this.getY() + 1.2, this.getZ(), 10, 0.6, 0.9, 0.6, 0.08);
                sl.sendParticles(ParticleTypes.REVERSE_PORTAL, this.getX(), this.getY() + 1.1, this.getZ(), 12, 0.7, 0.9, 0.7, 0.1);
            }
            if (rem == 65) {
                broadcastToArena(sl, Component.translatable("tenseicraft.boss.alice.phase3.release")
                        .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD));
                this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.HIDDENEDGE.get()));
                this.entityData.set(DATA_RESONANCE_ACTIVE, true);
                applySpiritualResonanceBoost();

                sl.sendParticles(ParticleTypes.FLASH, this.getX(), this.getY() + 1.2, this.getZ(), 2, 0.2, 0.2, 0.2, 0.0);
                com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendPillar(
                        sl, this.getX(), this.getY(), this.getZ(), 0xAA44FF, 2.6F, 44);
                sl.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.0, this.getZ(), 45, 0.9, 1.1, 0.9, 0.15);
                sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                        SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 1.4F, 0.9F);
                sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                        SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.1F, 1.25F);
            }
        }

        int nextRem = rem - 1;
        this.entityData.set(DATA_CINEMATIC_TICKS, Math.max(0, nextRem));
        if (nextRem <= 0) {
            this.entityData.set(DATA_CINEMATIC_MODE, CINE_NONE);
        }
    }

    private void applySpiritualResonanceBoost() {
        AttributeInstance dmgAttr = this.getAttribute(Attributes.ATTACK_DAMAGE);
        if (dmgAttr != null) {
            dmgAttr.setBaseValue(this.baseDamageValue * 1.45D);
        }
        AttributeInstance spdAttr = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (spdAttr != null) {
            spdAttr.setBaseValue(Math.min(0.46D, spdAttr.getBaseValue() * 1.22D));
        }
        AttributeInstance armorAttr = this.getAttribute(Attributes.ARMOR);
        if (armorAttr != null) {
            armorAttr.setBaseValue(armorAttr.getBaseValue() + 6.0D);
        }
        this.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 2400, 1, false, false));
        this.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 2400, 1, false, false));
    }

    private void castPhysicalBoost(ServerLevel sl) {
        this.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 360, 1));
        this.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 360, 1));
        this.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 360, 0));
        sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 1.0, this.getZ(), 24, 0.4, 0.6, 0.4, 0.06);
        sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 1.0F, 1.2F);
        broadcastToArena(sl, Component.translatable("tenseicraft.boss.alice.cast_boost")
                .withStyle(ChatFormatting.GOLD));
    }

    private void castLowParalize(ServerLevel sl, LivingEntity target, Vec3 spot) {
        this.swing(InteractionHand.MAIN_HAND);
        sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, spot.x, spot.y + 0.4, spot.z, 18, 0.9, 0.3, 0.9, 0.1);
        if (!target.isAlive() || !TelegraphedAttack.isInside(target, spot, PARALIZE_RADIUS)) {
            sl.playSound(null, spot.x, spot.y, spot.z, SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.HOSTILE, 0.8F, 1.7F);
            return;
        }
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 55, 5));
        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 55, 1));
        target.setDeltaMovement(0.0, target.getDeltaMovement().y, 0.0);
        target.hurtMarked = true;

        sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, target.getX(), target.getY() + 1.0, target.getZ(), 28, 0.45, 0.7, 0.45, 0.12);
        com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendMagicCircle(
                sl, target.getX(), target.getY() + 0.08D, target.getZ(), 0.0F, 0.0F, 0xFFDD44, 1.9F, 26);
        sl.sendParticles(ParticleTypes.SQUID_INK, target.getX(), target.getY() + 1.0, target.getZ(), 14, 0.4, 0.5, 0.4, 0.05);
        sl.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.HOSTILE, 1.1F, 1.4F);
        broadcastToArena(sl, Component.translatable("tenseicraft.boss.alice.cast_paralize")
                .withStyle(ChatFormatting.YELLOW));
    }

    private void castShadowBall(ServerLevel sl, Vec3 to, boolean empowered) {
        this.swing(InteractionHand.MAIN_HAND);
        Vec3 from = this.getEyePosition();
        Vec3 dir = to.subtract(from).normalize();

        MagicSpellProjectileEntity orb = new MagicSpellProjectileEntity(
                sl, this, MagicSpellProjectileEntity.SpellType.ELEMENTAL_BALL,
                "umbra",
                (float) (this.baseDamageValue * (empowered ? 1.15D : 0.85D)));
        orb.setPos(from.x + dir.x * 0.8, from.y - 0.1, from.z + dir.z * 0.8);
        orb.shoot(dir.x, dir.y, dir.z, empowered ? 1.55F : 1.30F, 1.2F);
        sl.addFreshEntity(orb);

        sl.sendParticles(ParticleTypes.SQUID_INK, from.x, from.y, from.z, 10, 0.2, 0.2, 0.2, 0.04);
        sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.EVOKER_CAST_SPELL, SoundSource.HOSTILE, 0.9F, 0.75F);
    }

    private void summonThreeShadowClones(ServerLevel sl) {
        ThreatLevel aliceRank = getAliceThreatLevel();
        ThreatLevel[] vals = ThreatLevel.values();
        ThreatLevel cloneRank = vals[Math.max(0, aliceRank.ordinal() - 1)];

        for (int i = 0; i < 3; i++) {
            double angle = (Math.PI * 2.0 / 3.0) * i + this.random.nextDouble() * 0.4;
            double sx = this.getX() + Math.cos(angle) * 3.2;
            double sz = this.getZ() + Math.sin(angle) * 3.2;

            ShadowCloneEntity clone = ModEntities.SHADOW_CLONE.get().create(sl);
            if (clone != null) {
                clone.moveTo(sx, this.getY(), sz, this.getYRot(), 0.0F);
                clone.configureForSummoner(this, cloneRank, true, 2400);
                if (this.getTarget() != null) {
                    clone.setTarget(this.getTarget());
                }
                sl.addFreshEntity(clone);
                sl.sendParticles(ParticleTypes.SQUID_INK, sx, this.getY() + 1.0, sz, 24, 0.4, 0.6, 0.4, 0.08);
                sl.sendParticles(ParticleTypes.WITCH, sx, this.getY() + 1.0, sz, 16, 0.4, 0.5, 0.4, 0.06);
            }
        }
        sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.HOSTILE, 1.3F, 0.65F);
    }

    public void dismissAliceShadowClones(ServerLevel sl) {
        List<ShadowCloneEntity> clones = sl.getEntitiesOfClass(ShadowCloneEntity.class, this.getBoundingBox().inflate(128.0D),
                c -> c.isAlive() && c.isHostileToPlayers());
        for (ShadowCloneEntity clone : clones) {
            clone.dissolveIntoShadow();
        }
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
            dismissAliceShadowClones(sl);
            broadcastToArena(sl, Component.translatable("tenseicraft.boss.alice.defeated")
                    .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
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
        tag.putBoolean("Phase3Triggered", phase3Triggered);
        tag.putBoolean("ResonanceActive", isResonanceActive());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("ChallengerUuid")) this.challengerUuid = tag.getUUID("ChallengerUuid");
        if (tag.contains("Phase")) this.entityData.set(DATA_PHASE, tag.getInt("Phase"));
        if (tag.contains("RankOrdinal")) this.entityData.set(DATA_RANK_ORDINAL, tag.getInt("RankOrdinal"));
        if (tag.contains("BaseDamage")) this.baseDamageValue = tag.getDouble("BaseDamage");
        this.phase2Triggered = tag.getBoolean("Phase2Triggered");
        this.phase3Triggered = tag.getBoolean("Phase3Triggered");
        this.entityData.set(DATA_RESONANCE_ACTIVE, tag.getBoolean("ResonanceActive"));
        if (this.hasCustomName()) {
            this.bossEvent.setName(this.getDisplayName());
        }
    }

    private static class AliceMeleeGoal extends MeleeAttackGoal {
        private final AliceBossEntity alice;

        AliceMeleeGoal(AliceBossEntity mob, double speedModifier, boolean followingTargetEvenIfNotSeen) {
            super(mob, speedModifier, followingTargetEvenIfNotSeen);
            this.alice = mob;
        }

        @Override
        public boolean canUse() {
            return !alice.isInCinematic() && !alice.isEatingBread() && !alice.telegraph.isRooted() && super.canUse();
        }

        @Override
        public boolean canContinueToUse() {
            return !alice.isInCinematic() && !alice.isEatingBread() && !alice.telegraph.isRooted() && super.canContinueToUse();
        }
    }

    /** Rango de Amenaza declarado: el mismo que muestra su nombre (ver ThreatRanked). */
    @Override
    public ThreatLevel getThreatRank() {
        return getAliceThreatLevel();
    }
}
