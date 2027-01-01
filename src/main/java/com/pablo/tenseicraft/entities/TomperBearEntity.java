package com.pablo.tenseicraft.entities;

import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.init.ModSounds;
import com.pablo.tenseicraft.party.PartyManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.SitWhenOrderedToGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtTargetGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/**
 * Osito de Tomper: compañero adorable de soporte y pelea cómica.
 * - Puede acompañar a Tomper (NPC) o ser invocado/domesticado por un jugador.
 * - Al entrar en combate, corre hacia el enemigo con los brazos en alto revoleándolos para todos lados y golpea a puñetazos.
 * - Al estar invocado para un jugador, otorga periódicamente regeneración de maná y mini escudos (Absorción) al dueño y su grupo.
 * - De momento es silencioso hasta definirle un sonido propio.
 */
public class TomperBearEntity extends TamableAnimal implements TeddyAnimated {

    public enum PlushieKind {
        TEDDY("teddy"),
        MICHI("michi"),
        CANELITA("canelita"),
        KERMIT("kermit");

        private final String id;

        PlushieKind(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }

        public String translationKey() {
            return "entity.tenseicraft.tomper_plushie." + id;
        }

        public static PlushieKind byOrdinal(int ord) {
            PlushieKind[] vals = values();
            return (ord >= 0 && ord < vals.length) ? vals[ord] : TEDDY;
        }
    }

    private static final EntityDataAccessor<Boolean> FLAILING =
            SynchedEntityData.defineId(TomperBearEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> BUFFING =
            SynchedEntityData.defineId(TomperBearEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> PUNCH_TICKS =
            SynchedEntityData.defineId(TomperBearEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> PUNCH_HAND =
            SynchedEntityData.defineId(TomperBearEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> PLUSHIE_KIND =
            SynchedEntityData.defineId(TomperBearEntity.class, EntityDataSerializers.INT);

    @Nullable
    private UUID npcMasterUuid;

    /** Ticks restantes para peluches invocados (3 min = 3600 ticks); -1 = permanente (oso del NPC Tomper). */
    private int remainingTicks = -1;
    private long summonedAtTick = 0L;

    private int roleActionCooldown = 40;
    private int michiChainDelay = 0;
    private final List<UUID> michiChainTargets = new ArrayList<>();
    private boolean michiReturning = false;
    private int buffAnimTicks = 0;

    public TomperBearEntity(EntityType<? extends TamableAnimal> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(FLAILING, false);
        builder.define(BUFFING, false);
        builder.define(PUNCH_TICKS, 0);
        builder.define(PUNCH_HAND, 0);
        builder.define(PLUSHIE_KIND, PlushieKind.TEDDY.ordinal());
    }

    public PlushieKind getPlushieKind() {
        return PlushieKind.byOrdinal(this.entityData.get(PLUSHIE_KIND));
    }

    public long getSummonedAtTick() {
        return this.summonedAtTick;
    }

    public int getRemainingTicks() {
        return this.remainingTicks;
    }

    /** Configura tipo de peluche, estadísticas de su rol, nombre y duración en ticks (-1 = permanente). */
    public void configurePlushie(PlushieKind kind, int durationTicks) {
        this.entityData.set(PLUSHIE_KIND, kind.ordinal());
        this.remainingTicks = durationTicks;
        this.summonedAtTick = this.level().getGameTime();
        this.setCustomName(Component.translatable(kind.translationKey()));
        this.setCustomNameVisible(true);

        var maxHp = this.getAttribute(Attributes.MAX_HEALTH);
        var dmg = this.getAttribute(Attributes.ATTACK_DAMAGE);
        var armor = this.getAttribute(Attributes.ARMOR);
        var speed = this.getAttribute(Attributes.MOVEMENT_SPEED);

        switch (kind) {
            case TEDDY -> {
                if (maxHp != null) maxHp.setBaseValue(64.0D);
                if (dmg != null) dmg.setBaseValue(6.0D);
                if (armor != null) armor.setBaseValue(10.0D);
                if (speed != null) speed.setBaseValue(0.30D);
            }
            case MICHI -> {
                if (maxHp != null) maxHp.setBaseValue(36.0D);
                if (dmg != null) dmg.setBaseValue(9.0D);
                if (armor != null) armor.setBaseValue(4.0D);
                if (speed != null) speed.setBaseValue(0.36D);
            }
            case CANELITA -> {
                if (maxHp != null) maxHp.setBaseValue(36.0D);
                if (dmg != null) dmg.setBaseValue(3.0D);
                if (armor != null) armor.setBaseValue(4.0D);
                if (speed != null) speed.setBaseValue(0.34D);
            }
            case KERMIT -> {
                if (maxHp != null) maxHp.setBaseValue(38.0D);
                if (dmg != null) dmg.setBaseValue(3.0D);
                if (armor != null) armor.setBaseValue(4.0D);
                if (speed != null) speed.setBaseValue(0.30D);
            }
        }
        this.setHealth(this.getMaxHealth());
    }

    @Override
    public boolean isTeddySitting() {
        return this.isOrderedToSit();
    }

    @Override
    public boolean isFlailing() {
        return this.entityData.get(FLAILING);
    }

    public boolean isBuffing() {
        return this.entityData.get(BUFFING);
    }

    public int getPunchTicks() {
        return this.entityData.get(PUNCH_TICKS);
    }

    public int getPunchHand() {
        return this.entityData.get(PUNCH_HAND);
    }

    @Nullable
    public UUID getNpcMasterUuid() {
        return this.npcMasterUuid;
    }

    public void setNpcMaster(@Nullable TomperNpcEntity master) {
        this.npcMasterUuid = master != null ? master.getUUID() : null;
        if (master != null) {
            this.setPersistenceRequired();
        }
    }

    @Nullable
    public TomperNpcEntity getNpcMaster() {
        if (this.npcMasterUuid == null || !(this.level() instanceof ServerLevel serverLevel)) {
            return null;
        }
        Entity entity = serverLevel.getEntity(this.npcMasterUuid);
        return (entity instanceof TomperNpcEntity tomper && tomper.isAlive()) ? tomper : null;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return TamableAnimal.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 36.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.30D)
                .add(Attributes.ATTACK_DAMAGE, 5.0D)
                .add(Attributes.ARMOR, 4.0D)
                .add(Attributes.FOLLOW_RANGE, 24.0D);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new SitWhenOrderedToGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.45D, true));
        this.goalSelector.addGoal(3, new FollowOwnerGoal(this, 1.25D, 5.5F, 2.0F));
        this.goalSelector.addGoal(4, new FollowNpcMasterGoal(this, 1.20D, 4.0F, 2.0F));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 1.0D));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new OwnerHurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new OwnerHurtTargetGoal(this));
        this.targetSelector.addGoal(3, new DefendNpcMasterGoal(this));
        this.targetSelector.addGoal(4, new HurtByTargetGoal(this));
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean result = super.hurt(source, amount);
        if (!this.level().isClientSide && result && source.getEntity() instanceof LivingEntity attacker) {
            TomperNpcEntity master = this.getNpcMaster();
            if (master != null && attacker != master) {
                master.onCompanionBearHurt(attacker);
            }
        }
        return result;
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean hit = super.doHurtTarget(target);
        if (hit && !this.level().isClientSide) {
            this.entityData.set(PUNCH_TICKS, 10);
            this.entityData.set(PUNCH_HAND, this.entityData.get(PUNCH_HAND) == 0 ? 1 : 0);
            if (this.level() instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(ParticleTypes.CRIT,
                        target.getX(), target.getY() + target.getBbHeight() * 0.6D, target.getZ(),
                        5, 0.25D, 0.25D, 0.25D, 0.05D);
                serverLevel.playSound(null, this.getX(), this.getY(), this.getZ(),
                        ModSounds.TOMPER_BEAR_CHEER.get(), SoundSource.NEUTRAL,
                        0.55F, 1.05F + this.random.nextFloat() * 0.35F);
            }
        }
        return hit;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (this.level().isClientSide) return;

        // Estado de pelea cómica: mientras persigue o pelea con un enemigo, revolea los brazos en alto
        LivingEntity target = this.getTarget();
        boolean fighting = target != null && target.isAlive() && !this.isOrderedToSit();
        if (this.entityData.get(FLAILING) != fighting) {
            this.entityData.set(FLAILING, fighting);
        }

        // Temporizador de animación de puñetazo
        int punch = this.entityData.get(PUNCH_TICKS);
        if (punch > 0) {
            this.entityData.set(PUNCH_TICKS, punch - 1);
        }

        // Temporizador de animación de buffo
        if (this.buffAnimTicks > 0) {
            this.buffAnimTicks--;
            if (this.buffAnimTicks == 0) {
                this.entityData.set(BUFFING, false);
            }
        }

        // Regeneración propia suave fuera de peligro
        if (this.tickCount % 60 == 0 && this.getHealth() < this.getMaxHealth()) {
            this.heal(1.0F);
        }

        // Temporizador de duración para peluches invocados por jugador (3 minutos)
        if (this.remainingTicks > 0) {
            this.remainingTicks--;
            if (this.remainingTicks == 0) {
                if (this.level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.POOF, this.getX(), this.getY() + 0.5D, this.getZ(),
                            12, 0.3D, 0.3D, 0.3D, 0.04D);
                }
                this.discard();
                return;
            }
        }

        // Comportamiento de rol cuando está invocado/domesticado por un jugador
        if (this.isTame() && !this.isOrderedToSit() && this.level() instanceof ServerLevel serverLevel) {
            tickPlushieRole(serverLevel);
        }
    }

    private void tickPlushieRole(ServerLevel serverLevel) {
        LivingEntity owner = this.getOwner();
        if (!(owner instanceof ServerPlayer ownerPlayer) || !ownerPlayer.isAlive()) return;
        if (this.distanceToSqr(ownerPlayer) > 400.0D) return; // Máx 20 bloques

        switch (getPlushieKind()) {
            case TEDDY -> tickTeddyTank(serverLevel, ownerPlayer);
            case MICHI -> tickMichiBurst(serverLevel, ownerPlayer);
            case CANELITA -> tickCanelitaBuffer(serverLevel, ownerPlayer);
            case KERMIT -> tickKermitHealer(serverLevel, ownerPlayer);
        }
    }

    /** Teddy (Tanque): provoca a los enemigos cercanos para que lo ataquen a él. */
    private void tickTeddyTank(ServerLevel serverLevel, ServerPlayer owner) {
        if (this.roleActionCooldown > 0) {
            this.roleActionCooldown--;
            return;
        }
        this.roleActionCooldown = 60; // Cada 3 s
        var box = this.getBoundingBox().inflate(10.0D, 5.0D, 10.0D);
        List<net.minecraft.world.entity.Mob> hostiles = serverLevel.getEntitiesOfClass(
                net.minecraft.world.entity.Mob.class, box,
                m -> m.isAlive() && m != this && (m instanceof net.minecraft.world.entity.monster.Enemy)
                        && !PartyManager.isAllied(owner, m));
        if (hostiles.isEmpty()) return;

        for (net.minecraft.world.entity.Mob hostile : hostiles) {
            hostile.setTarget(this);
            serverLevel.sendParticles(ParticleTypes.ANGRY_VILLAGER,
                    hostile.getX(), hostile.getY() + hostile.getBbHeight() + 0.2D, hostile.getZ(),
                    2, 0.2D, 0.1D, 0.2D, 0.0D);
        }
        if (this.getTarget() == null || !this.getTarget().isAlive()) {
            this.setTarget(hostiles.get(0));
        }
        triggerBuffAnimation(serverLevel, ParticleTypes.CRIT);
    }

    /** Michi (Burst cuerpo a cuerpo): salta de enemigo en enemigo golpeando y vuelve junto al invocador. */
    private void tickMichiBurst(ServerLevel serverLevel, ServerPlayer owner) {
        if (this.michiReturning) {
            this.michiReturning = false;
            double rx = owner.getX() + (this.random.nextDouble() - 0.5D) * 1.8D;
            double rz = owner.getZ() + (this.random.nextDouble() - 0.5D) * 1.8D;
            this.teleportTo(rx, owner.getY() + 0.2D, rz);
            this.setTarget(null);
            this.entityData.set(FLAILING, false);
            serverLevel.sendParticles(ParticleTypes.CLOUD, rx, owner.getY() + 0.5D, rz, 8, 0.25D, 0.2D, 0.25D, 0.04D);
            this.roleActionCooldown = 80; // 4 s de enfriamiento antes de la siguiente ráfaga
            return;
        }

        if (!this.michiChainTargets.isEmpty()) {
            this.entityData.set(FLAILING, true);
            if (this.michiChainDelay > 0) {
                this.michiChainDelay--;
                return;
            }
            UUID nextId = this.michiChainTargets.remove(0);
            Entity ent = serverLevel.getEntity(nextId);
            if (ent instanceof LivingEntity enemy && enemy.isAlive() && enemy.distanceToSqr(owner) <= 256.0D) {
                this.teleportTo(enemy.getX(), enemy.getY() + 0.2D, enemy.getZ());
                float burstDmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE);
                enemy.hurt(this.damageSources().mobAttack(this), burstDmg);
                serverLevel.sendParticles(ParticleTypes.SWEEP_ATTACK,
                        enemy.getX(), enemy.getY() + enemy.getBbHeight() * 0.6D, enemy.getZ(),
                        1, 0.0D, 0.0D, 0.0D, 0.0D);
                serverLevel.sendParticles(ParticleTypes.CRIT,
                        enemy.getX(), enemy.getY() + enemy.getBbHeight() * 0.5D, enemy.getZ(),
                        8, 0.3D, 0.3D, 0.3D, 0.08D);
                serverLevel.playSound(null, enemy.getX(), enemy.getY(), enemy.getZ(),
                        net.minecraft.sounds.SoundEvents.CAT_HISS, SoundSource.NEUTRAL, 0.65F, 1.35F);
            }
            this.michiChainDelay = 7;
            if (this.michiChainTargets.isEmpty()) {
                this.michiReturning = true;
            }
            return;
        }

        if (this.roleActionCooldown > 0) {
            this.roleActionCooldown--;
            return;
        }
        var searchBox = owner.getBoundingBox().inflate(13.0D, 6.0D, 13.0D);
        List<LivingEntity> enemies = serverLevel.getEntitiesOfClass(LivingEntity.class, searchBox,
                e -> e.isAlive() && e != this && e != owner
                        && (e instanceof net.minecraft.world.entity.monster.Enemy)
                        && !PartyManager.isAllied(owner, e));
        if (enemies.isEmpty()) {
            this.roleActionCooldown = 20;
            return;
        }
        enemies.sort(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(this)));
        int maxHits = Math.min(4, enemies.size());
        for (int i = 0; i < maxHits; i++) {
            this.michiChainTargets.add(enemies.get(i).getUUID());
        }
        this.michiChainDelay = 0;
    }

    /** Canelita (Buffer): otorga Velocidad II y Salto Elevado II al invocador, aliados e invocaciones. */
    private void tickCanelitaBuffer(ServerLevel serverLevel, ServerPlayer owner) {
        if (this.roleActionCooldown > 0) {
            this.roleActionCooldown--;
            return;
        }
        this.roleActionCooldown = 100; // Cada 5 s
        List<LivingEntity> targets = collectAllFriendlyTargets(serverLevel, owner, 12.0D);
        for (LivingEntity ally : targets) {
            ally.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 160, 1, false, true, true));
            ally.addEffect(new MobEffectInstance(MobEffects.JUMP, 160, 1, false, true, true));
            serverLevel.sendParticles(ParticleTypes.CLOUD,
                    ally.getX(), ally.getY() + 0.5D, ally.getZ(),
                    5, 0.3D, 0.2D, 0.3D, 0.03D);
        }
        triggerBuffAnimation(serverLevel, ParticleTypes.END_ROD);
    }

    /** Kermit (Sanador): cura y da Regeneración II al invocador, aliados e invocaciones. */
    private void tickKermitHealer(ServerLevel serverLevel, ServerPlayer owner) {
        if (this.roleActionCooldown > 0) {
            this.roleActionCooldown--;
            return;
        }
        this.roleActionCooldown = 80; // Cada 4 s
        List<LivingEntity> targets = collectAllFriendlyTargets(serverLevel, owner, 12.0D);
        boolean any = false;
        for (LivingEntity ally : targets) {
            if (ally.getHealth() < ally.getMaxHealth()) {
                ally.heal(4.0F);
                any = true;
            }
            ally.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 120, 1, false, true, true));
            serverLevel.sendParticles(ParticleTypes.HEART,
                    ally.getX(), ally.getY() + ally.getBbHeight() * 0.75D, ally.getZ(),
                    3, 0.3D, 0.25D, 0.3D, 0.02D);
        }
        if (any || !targets.isEmpty()) {
            triggerBuffAnimation(serverLevel, ParticleTypes.HAPPY_VILLAGER);
        }
    }

    /**
     * Reúne al invocador, miembros de la Party, compañeros NPC y TODAS las invocaciones del invocador o aliados.
     */
    public static List<LivingEntity> collectAllFriendlyTargets(ServerLevel serverLevel, ServerPlayer owner, double radius) {
        java.util.LinkedHashSet<LivingEntity> set = new java.util.LinkedHashSet<>();
        set.add(owner);
        for (LivingEntity ally : PartyManager.getAllies(owner, radius)) {
            if (ally.isAlive() && ally.level() == serverLevel) {
                set.add(ally);
            }
        }
        // Incluir explícitamente todas las invocaciones (peluches, sombras, mascotas domesticadas) del dueño o de su grupo
        var box = owner.getBoundingBox().inflate(radius, 12.0D, radius);
        for (LivingEntity entity : serverLevel.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
            if (set.contains(entity)) continue;
            UUID entOwner = PartyManager.getEntityOwnerUUID(entity);
            if ((entOwner != null && entOwner.equals(owner.getUUID())) || PartyManager.isAllied(owner, entity)) {
                set.add(entity);
            }
        }
        return new ArrayList<>(set);
    }

    private void triggerBuffAnimation(ServerLevel serverLevel, net.minecraft.core.particles.ParticleOptions particle) {
        this.buffAnimTicks = 22;
        this.entityData.set(BUFFING, true);
        serverLevel.sendParticles(particle,
                this.getX(), this.getY() + 0.9D, this.getZ(),
                10, 0.35D, 0.35D, 0.35D, 0.04D);
        serverLevel.playSound(null, this.getX(), this.getY(), this.getZ(),
                ModSounds.TOMPER_BEAR_CHEER.get(), SoundSource.NEUTRAL,
                0.5F, 1.12F + this.random.nextFloat() * 0.2F);
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (this.level().isClientSide) {
            return InteractionResult.SUCCESS;
        }

        if (this.isTame() && this.isOwnedBy(player)) {
            if (player.isShiftKeyDown()) {
                boolean sit = !this.isOrderedToSit();
                this.setOrderedToSit(sit);
                this.navigation.stop();
                this.setTarget(null);
                player.sendSystemMessage(Component.translatable(
                        sit ? "tenseicraft.pet.tomper_bear.sit" : "tenseicraft.pet.tomper_bear.stand"));
            } else {
                // Acariciar al osito
                if (this.level() instanceof ServerLevel serverLevel) {
                    triggerBuffAnimation(serverLevel, ParticleTypes.HEART);
                }
            }
            return InteractionResult.SUCCESS;
        }

        // Si es un osito libre (invocado por huevo generador), Click Der lo vincula para probar rápido
        if (!this.isTame() && this.npcMasterUuid == null) {
            this.tame(player);
            if (this.level() instanceof ServerLevel serverLevel) {
                triggerBuffAnimation(serverLevel, ParticleTypes.HEART);
            }
            player.sendSystemMessage(Component.translatable("tenseicraft.pet.tomper_bear.tamed"));
            return InteractionResult.SUCCESS;
        }

        return super.mobInteract(player, hand);
    }

    @Override
    public boolean isFood(ItemStack stack) {
        return false;
    }

    @Nullable
    @Override
    public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob otherParent) {
        return null;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    // Sonido único de peluche con tonos suaves y variados
    @Override
    public int getAmbientSoundInterval() {
        return 220;
    }

    @Nullable
    @Override
    protected SoundEvent getAmbientSound() {
        return ModSounds.TOMPER_BEAR_AMBIENT.get();
    }

    @Nullable
    @Override
    protected SoundEvent getHurtSound(DamageSource damageSource) {
        return ModSounds.TOMPER_BEAR_HURT.get();
    }

    @Nullable
    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.TOMPER_BEAR_HURT.get();
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        // Sin sonido de pasos por ahora
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (this.npcMasterUuid != null) {
            tag.putUUID("NpcMaster", this.npcMasterUuid);
        }
        tag.putInt("PlushieKind", getPlushieKind().ordinal());
        tag.putInt("RemainingTicks", this.remainingTicks);
        tag.putLong("SummonedAtTick", this.summonedAtTick);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("NpcMaster")) {
            this.npcMasterUuid = tag.getUUID("NpcMaster");
        }
        if (tag.contains("PlushieKind")) {
            this.entityData.set(PLUSHIE_KIND, PlushieKind.byOrdinal(tag.getInt("PlushieKind")).ordinal());
        }
        if (tag.contains("RemainingTicks")) {
            this.remainingTicks = tag.getInt("RemainingTicks");
        }
        if (tag.contains("SummonedAtTick")) {
            this.summonedAtTick = tag.getLong("SummonedAtTick");
        }
    }

    // =========================================================================
    // IA personalizada para acompañar y defender a Tomper (NPC)
    // =========================================================================

    private static class FollowNpcMasterGoal extends Goal {
        private final TomperBearEntity bear;
        private final double speed;
        private final float startDistance;
        private final float stopDistance;
        @Nullable
        private TomperNpcEntity master;
        private int recalcTicks;

        FollowNpcMasterGoal(TomperBearEntity bear, double speed, float startDistance, float stopDistance) {
            this.bear = bear;
            this.speed = speed;
            this.startDistance = startDistance;
            this.stopDistance = stopDistance;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (this.bear.isTame() || this.bear.isOrderedToSit()) return false;
            TomperNpcEntity npc = this.bear.getNpcMaster();
            if (npc == null) return false;
            if (this.bear.distanceToSqr(npc) < (double) (this.startDistance * this.startDistance)) return false;
            this.master = npc;
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            if (this.bear.isTame() || this.bear.isOrderedToSit()) return false;
            if (this.master == null || !this.master.isAlive()) return false;
            if (this.bear.getTarget() != null && this.bear.getTarget().isAlive()) return false;
            return this.bear.distanceToSqr(this.master) > (double) (this.stopDistance * this.stopDistance);
        }

        @Override
        public void start() {
            this.recalcTicks = 0;
        }

        @Override
        public void stop() {
            this.master = null;
            this.bear.getNavigation().stop();
        }

        @Override
        public void tick() {
            if (this.master == null) return;
            this.bear.getLookControl().setLookAt(this.master, 10.0F, (float) this.bear.getMaxHeadXRot());
            if (--this.recalcTicks <= 0) {
                this.recalcTicks = 10;
                double distSq = this.bear.distanceToSqr(this.master);
                if (distSq > 256.0D) {
                    this.bear.moveTo(this.master.getX() + 1.0D, this.master.getY(), this.master.getZ() + 1.0D,
                            this.bear.getYRot(), this.bear.getXRot());
                    this.bear.getNavigation().stop();
                } else {
                    this.bear.getNavigation().moveTo(this.master, this.speed);
                }
            }
        }
    }

    private static class DefendNpcMasterGoal extends TargetGoal {
        private final TomperBearEntity bear;
        @Nullable
        private LivingEntity attacker;
        private int lastHurtTimestamp;

        DefendNpcMasterGoal(TomperBearEntity bear) {
            super(bear, false);
            this.bear = bear;
            this.setFlags(EnumSet.of(Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            if (this.bear.isTame() || this.bear.isOrderedToSit()) return false;
            TomperNpcEntity master = this.bear.getNpcMaster();
            if (master == null) return false;
            LivingEntity hurtBy = master.getLastHurtByMob();
            int timestamp = master.getLastHurtByMobTimestamp();
            if (hurtBy == null || !hurtBy.isAlive() || hurtBy == this.bear || hurtBy == master) return false;
            if (timestamp == this.lastHurtTimestamp) return false;
            this.attacker = hurtBy;
            return true;
        }

        @Override
        public void start() {
            TomperNpcEntity master = this.bear.getNpcMaster();
            if (master != null) {
                this.lastHurtTimestamp = master.getLastHurtByMobTimestamp();
            }
            this.mob.setTarget(this.attacker);
            super.start();
        }
    }
}
