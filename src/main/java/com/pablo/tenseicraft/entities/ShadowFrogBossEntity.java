package com.pablo.tenseicraft.entities;

import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.data.ThreatRanked;
import com.pablo.tenseicraft.entities.ai.TelegraphedAttack;
import com.pablo.tenseicraft.mobs.tactics.TacticsHelper;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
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
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.UUID;

/**
 * Rana Sombría: la sombra gigante de Croaky, su prueba de combate en el Pantano de las Sombras.
 * <ul>
 *     <li>Salto Sísmico: marca un círculo donde va a caer, salta y suelta una onda de choque al aterrizar.</li>
 *     <li>Lengüetazo Sombrío: marca una línea, lanza la lengua y atrae y golpea a quien siga en ella.</li>
 *     <li>Fase 2 (menos del 50%): invoca sombras menores (Sanguijuelas y Lobos) y acelera sus ataques.</li>
 * </ul>
 * Su rango es uno por encima del retador (mínimo E, máximo Hazard). Queda fuera de las tácticas de grupo (es jefe).
 */
public class ShadowFrogBossEntity extends Monster implements ThreatRanked {

    private static final EntityDataAccessor<Integer> DATA_PHASE =
            SynchedEntityData.defineId(ShadowFrogBossEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_RANK =
            SynchedEntityData.defineId(ShadowFrogBossEntity.class, EntityDataSerializers.INT);
    /** 0 = nada, 1 = cargando salto, 2 = en el aire, 3 = lengua (para animaciones del modelo). */
    private static final EntityDataAccessor<Integer> DATA_ACTION =
            SynchedEntityData.defineId(ShadowFrogBossEntity.class, EntityDataSerializers.INT);

    public static final int ACTION_NONE = 0;
    public static final int ACTION_LEAP_CHARGE = 1;
    public static final int ACTION_AIRBORNE = 2;
    public static final int ACTION_TONGUE = 3;

    private static final int SHADOW_COLOR = 0x7A33D6;
    private static final DustParticleOptions SHADOW_DUST = new DustParticleOptions(new Vector3f(0.35F, 0.1F, 0.55F), 1.6F);

    private final ServerBossEvent bossEvent = (ServerBossEvent) new ServerBossEvent(
            Component.translatable("tenseicraft.boss.shadow_frog.bar", ThreatLevel.D.getShortBadge()),
            BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.NOTCHED_10).setDarkenScreen(true);

    private final TelegraphedAttack telegraph = new TelegraphedAttack(this);
    @Nullable
    private UUID challengerUuid;
    @Nullable
    private BlockPos home;
    private double baseDamage = 8.0D;
    private boolean phase2 = false;

    private int leapCooldown = 70;
    private int tongueCooldown = 110;
    private int summonCooldown = 0;
    private int airborneTicks = 0;
    @Nullable
    private Vec3 leapTarget;
    private int lonelyTicks = 0;

    public ShadowFrogBossEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 400;
        this.setPersistenceRequired();
        this.addTag(TacticsHelper.BOSS_TAG);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 160.0D)
                .add(Attributes.ATTACK_DAMAGE, 8.0D)
                .add(Attributes.ARMOR, 6.0D)
                .add(Attributes.ARMOR_TOUGHNESS, 2.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.85D)
                .add(Attributes.MOVEMENT_SPEED, 0.30D)
                .add(Attributes.FOLLOW_RANGE, 48.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_PHASE, 1);
        builder.define(DATA_RANK, ThreatLevel.D.ordinal());
        builder.define(DATA_ACTION, ACTION_NONE);
    }

    public int getPhase() {
        return this.entityData.get(DATA_PHASE);
    }

    public int getAction() {
        return this.entityData.get(DATA_ACTION);
    }

    public ThreatLevel getFrogThreatLevel() {
        ThreatLevel[] v = ThreatLevel.values();
        return v[Math.max(0, Math.min(v.length - 1, this.entityData.get(DATA_RANK)))];
    }

    @Nullable
    public UUID getChallengerUuid() {
        return challengerUuid;
    }

    /** Ajusta vida, daño y rango al retador; {@code home} es el centro del claro donde pelea. */
    public void configureForChallenger(ServerPlayer challenger, BlockPos home) {
        this.challengerUuid = challenger.getUUID();
        this.home = home.immutable();
        PlayerRpgData rpg = challenger.getData(ModAttachments.PLAYER_RPG_DATA);
        AdventurerRank rank = rpg != null ? rpg.getRank() : AdventurerRank.F;
        int idx = Math.max(ThreatLevel.E.ordinal(), Math.min(ThreatLevel.HAZARD.ordinal(), rank.getIndex() + 1));
        ThreatLevel threat = ThreatLevel.values()[idx];
        this.entityData.set(DATA_RANK, threat.ordinal());

        this.baseDamage = Math.max(6.0D, threat.getTargetDamage());
        setBase(Attributes.MAX_HEALTH, threat.getTargetHp() * 2.2D);
        setBase(Attributes.ATTACK_DAMAGE, baseDamage);
        setBase(Attributes.ARMOR, Math.max(4.0D, threat.getTargetArmor() + 1.0D));
        setBase(Attributes.ARMOR_TOUGHNESS, Math.max(1.0D, threat.getTargetToughness() + 1.0D));
        setBase(Attributes.MOVEMENT_SPEED, Math.min(0.38D, 0.28D + threat.getTargetSpeedBonus() * 0.3D));
        this.setHealth(this.getMaxHealth());

        Component title = Component.translatable("tenseicraft.boss.shadow_frog.bar", threat.getShortBadge());
        this.setCustomName(title);
        this.setCustomNameVisible(true);
        this.bossEvent.setName(title);
    }

    private void setBase(net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attr, double v) {
        AttributeInstance inst = this.getAttribute(attr);
        if (inst != null) inst.setBaseValue(v);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.15D, true) {
            @Override
            public boolean canUse() {
                return !busy() && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return !busy() && super.canContinueToUse();
            }
        });
        this.goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 32.0F));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true,
                e -> e instanceof Player p && p.isAlive() && !p.isCreative() && !p.isSpectator()));
    }

    private boolean busy() {
        return telegraph.isRooted() || airborneTicks > 0;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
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

    // =====================================================================
    // Combate
    // =====================================================================

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        this.bossEvent.setProgress(this.getHealth() / Math.max(1.0F, this.getMaxHealth()));
        if (!(this.level() instanceof ServerLevel sl)) return;

        if (this.tickCount % 4 == 0) {
            sl.sendParticles(SHADOW_DUST, this.getX(), this.getY() + 0.6D, this.getZ(), 3, 1.0D, 0.5D, 1.0D, 0.0D);
        }

        Player target = findTarget(sl);
        if (target != null && (this.getTarget() == null || !this.getTarget().isAlive())) this.setTarget(target);

        // Sin retador cerca durante 2 minutos: la sombra vuelve a la ranita (se puede volver a pedir el reto)
        if (target == null || target.distanceToSqr(this) > 64.0D * 64.0D) {
            if (++lonelyTicks > 2400) {
                vanish(sl);
                return;
            }
        } else {
            lonelyTicks = 0;
        }

        // No alejarse del claro
        if (home != null && this.distanceToSqr(Vec3.atBottomCenterOf(home)) > 40.0D * 40.0D && airborneTicks == 0) {
            this.teleportTo(home.getX() + 0.5D, home.getY(), home.getZ() + 0.5D);
            this.getNavigation().stop();
        }

        if (!phase2 && this.getHealth() <= this.getMaxHealth() * 0.5F) enterPhase2(sl);

        if (airborneTicks > 0) {
            tickLeap(sl);
            return;
        }
        if (this.telegraph.tick()) return;
        this.entityData.set(DATA_ACTION, ACTION_NONE);

        if (leapCooldown > 0) leapCooldown--;
        if (tongueCooldown > 0) tongueCooldown--;
        if (summonCooldown > 0) summonCooldown--;
        if (target == null || !target.isAlive()) return;

        if (phase2 && summonCooldown <= 0) {
            summonCooldown = 400;
            summonMinorShadows(sl, target);
            return;
        }

        double distSq = this.distanceToSqr(target);
        if (leapCooldown <= 0 && this.onGround() && distSq >= 9.0D && distSq <= 22.0D * 22.0D) {
            leapCooldown = phase2 ? 90 : 150;
            startLeap(sl, target);
            return;
        }
        if (tongueCooldown <= 0 && distSq >= 9.0D && distSq <= 13.0D * 13.0D && this.hasLineOfSight(target)) {
            tongueCooldown = phase2 ? 80 : 130;
            startTongue(sl, target);
        }
    }

    @Nullable
    private Player findTarget(ServerLevel sl) {
        if (challengerUuid != null) {
            Player p = sl.getPlayerByUUID(challengerUuid);
            if (p != null && p.isAlive() && !p.isSpectator() && !p.isCreative()) return p;
        }
        Player nearest = sl.getNearestPlayer(this, 48.0D);
        return nearest != null && !nearest.isCreative() && !nearest.isSpectator() ? nearest : null;
    }

    private double leapRadius() {
        return phase2 ? 5.5D : 4.5D;
    }

    private void startLeap(ServerLevel sl, Player target) {
        Vec3 point = target.position();
        int windup = phase2 ? 16 : 24;
        TelegraphedAttack.circle(sl, point, TelegraphedAttack.ABYSS, leapRadius(), windup + 18);
        this.entityData.set(DATA_ACTION, ACTION_LEAP_CHARGE);
        sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.FROG_LONG_JUMP, SoundSource.HOSTILE, 1.6F, 0.4F);
        this.telegraph.start(windup, true, () -> launch(sl, point));
    }

    private void launch(ServerLevel sl, Vec3 point) {
        Vec3 delta = point.subtract(this.position());
        int flight = 16;
        double vx = delta.x / flight;
        double vz = delta.z / flight;
        double vy = 0.9D + Math.max(0.0D, delta.y) * 0.08D;
        this.setDeltaMovement(vx, vy, vz);
        this.hurtMarked = true;
        this.leapTarget = point;
        this.airborneTicks = 1;
        this.entityData.set(DATA_ACTION, ACTION_AIRBORNE);
        sl.sendParticles(ParticleTypes.SQUID_INK, this.getX(), this.getY() + 0.3D, this.getZ(), 20, 1.0D, 0.2D, 1.0D, 0.05D);
    }

    private void tickLeap(ServerLevel sl) {
        airborneTicks++;
        if (leapTarget != null && airborneTicks < 30) {
            // Corrige el rumbo para caer dentro del círculo marcado
            Vec3 flat = new Vec3(leapTarget.x - this.getX(), 0.0D, leapTarget.z - this.getZ());
            if (flat.lengthSqr() > 0.25D) {
                Vec3 v = this.getDeltaMovement();
                Vec3 steer = flat.normalize().scale(Math.min(0.9D, flat.length() / 6.0D));
                this.setDeltaMovement(steer.x, v.y, steer.z);
            }
        }
        if ((airborneTicks > 4 && this.onGround()) || airborneTicks > 40) land(sl);
    }

    private void land(ServerLevel sl) {
        airborneTicks = 0;
        leapTarget = null;
        this.entityData.set(DATA_ACTION, ACTION_NONE);
        double r = leapRadius();
        float dmg = (float) (baseDamage * (phase2 ? 1.5D : 1.25D));
        for (Player p : sl.getEntitiesOfClass(Player.class, this.getBoundingBox().inflate(r, 3.0D, r), LivingEntity::isAlive)) {
            if (p.isCreative() || p.isSpectator() || !TelegraphedAttack.isInside(p, this.position(), r)) continue;
            p.hurt(sl.damageSources().mobAttack(this), dmg);
            Vec3 away = p.position().subtract(this.position()).multiply(1, 0, 1);
            if (away.lengthSqr() < 1.0E-4D) away = new Vec3(0, 0, 1);
            p.setDeltaMovement(away.normalize().scale(1.1D).add(0.0D, 0.5D, 0.0D));
            p.hurtMarked = true;
        }
        SpawnVfx3dPayload.sendShockwave(sl, this.getX(), this.getY() + 0.08D, this.getZ(), SHADOW_COLOR, (float) r + 0.5F, 18);
        sl.sendParticles(ParticleTypes.SQUID_INK, this.getX(), this.getY() + 0.2D, this.getZ(), 50, r * 0.5D, 0.2D, r * 0.5D, 0.06D);
        sl.sendParticles(ParticleTypes.EXPLOSION, this.getX(), this.getY() + 0.2D, this.getZ(), 2, 0.5D, 0.1D, 0.5D, 0.0D);
        sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.0F, 0.6F);
        sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 1.6F, 0.4F);
        for (ServerPlayer sp : sl.getPlayers(p -> p.distanceToSqr(this) <= 16.0D * 16.0D)) {
            com.pablo.tenseicraft.network.CombatFeedbackPayload.sendCameraShake(sp, 0.8F, 12);
        }
    }

    private static final double TONGUE_LENGTH = 13.0D;

    private void startTongue(ServerLevel sl, Player target) {
        Vec3 dir = TelegraphedAttack.flatDirection(this.position(), target.position());
        int windup = phase2 ? 12 : 18;
        TelegraphedAttack.line(sl, this.position(), dir, TelegraphedAttack.ABYSS, TONGUE_LENGTH, windup + 4);
        this.entityData.set(DATA_ACTION, ACTION_TONGUE);
        sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.FROG_TONGUE, SoundSource.HOSTILE, 1.6F, 0.5F);
        this.telegraph.start(windup, true, () -> lashTongue(sl, dir));
    }

    private void lashTongue(ServerLevel sl, Vec3 dir) {
        Vec3 origin = this.position().add(0.0D, 0.6D, 0.0D);
        for (int i = 1; i <= (int) (TONGUE_LENGTH * 2); i++) {
            Vec3 p = origin.add(dir.scale(i * 0.5D));
            sl.sendParticles(SHADOW_DUST, p.x, p.y, p.z, 2, 0.05D, 0.05D, 0.05D, 0.0D);
        }
        sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.FROG_EAT, SoundSource.HOSTILE, 1.6F, 0.5F);
        float dmg = (float) (baseDamage * (phase2 ? 1.1D : 0.9D));
        AABB box = this.getBoundingBox().inflate(TONGUE_LENGTH + 1.0D, 3.0D, TONGUE_LENGTH + 1.0D);
        for (Player p : sl.getEntitiesOfClass(Player.class, box, LivingEntity::isAlive)) {
            if (p.isCreative() || p.isSpectator()) continue;
            Vec3 rel = p.position().subtract(this.position()).multiply(1, 0, 1);
            double along = rel.dot(dir);
            if (along < 0.0D || along > TONGUE_LENGTH) continue;
            double side = rel.subtract(dir.scale(along)).length();
            if (side > 1.3D + p.getBbWidth() * 0.5D || Math.abs(p.getY() - this.getY()) > 3.0D) continue;
            p.hurt(sl.damageSources().mobAttack(this), dmg);
            // Atracción hacia la boca
            Vec3 pull = dir.scale(-Math.min(1.6D, 0.5D + along * 0.11D));
            p.setDeltaMovement(pull.x, 0.35D, pull.z);
            p.hurtMarked = true;
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1, false, true));
        }
    }

    private void enterPhase2(ServerLevel sl) {
        phase2 = true;
        this.entityData.set(DATA_PHASE, 2);
        this.bossEvent.setColor(BossEvent.BossBarColor.RED);
        this.telegraph.cancel();
        AttributeInstance spd = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (spd != null) spd.setBaseValue(Math.min(0.44D, spd.getBaseValue() * 1.2D));
        setBase(Attributes.ATTACK_DAMAGE, baseDamage * 1.25D);
        summonCooldown = 20;
        leapCooldown = Math.min(leapCooldown, 40);
        broadcast(sl, Component.translatable("tenseicraft.boss.shadow_frog.phase2").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD));
        SpawnVfx3dPayload.sendPillar(sl, this.getX(), this.getY(), this.getZ(), SHADOW_COLOR, 2.6F, 36);
        sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.WARDEN_ROAR, SoundSource.HOSTILE, 1.2F, 1.4F);
    }

    private void summonMinorShadows(ServerLevel sl, Player target) {
        ThreatLevel minorRank = getFrogThreatLevel().promote(-1);
        int n = 2 + (getFrogThreatLevel().ordinal() >= ThreatLevel.B.ordinal() ? 1 : 0);
        for (int i = 0; i < n; i++) {
            ShadowSummonEntity s = ModEntities.SHADOW_SUMMON.get().create(sl);
            if (s == null) continue;
            double a = this.random.nextDouble() * Math.PI * 2.0D;
            double x = this.getX() + Math.cos(a) * 3.0D;
            double z = this.getZ() + Math.sin(a) * 3.0D;
            s.moveTo(x, this.getY(), z, this.random.nextFloat() * 360.0F, 0.0F);
            s.configureHostile(this, i % 2 == 0 ? ShadowSummonEntity.SummonKind.LEECH : ShadowSummonEntity.SummonKind.WOLF,
                    600, minorRank);
            s.setTarget(target);
            if (sl.addFreshEntity(s)) {
                sl.sendParticles(ParticleTypes.SQUID_INK, x, this.getY() + 0.5D, z, 16, 0.3D, 0.4D, 0.3D, 0.05D);
            }
        }
        sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.EVOKER_PREPARE_SUMMON, SoundSource.HOSTILE, 1.2F, 0.5F);
        broadcast(sl, Component.translatable("tenseicraft.boss.shadow_frog.summon").withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    private void vanish(ServerLevel sl) {
        broadcast(sl, Component.translatable("tenseicraft.boss.shadow_frog.vanish").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        sl.sendParticles(ParticleTypes.SQUID_INK, this.getX(), this.getY() + 1.0D, this.getZ(), 60, 1.2D, 1.0D, 1.2D, 0.05D);
        this.discard();
    }

    private void broadcast(ServerLevel sl, Component msg) {
        for (ServerPlayer sp : sl.players()) {
            if (sp.distanceToSqr(this) <= 64.0D * 64.0D) sp.sendSystemMessage(msg);
        }
    }

    @Override
    public void die(DamageSource source) {
        if (this.level() instanceof ServerLevel sl) {
            broadcast(sl, Component.translatable("tenseicraft.boss.shadow_frog.defeated").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
            sl.sendParticles(ParticleTypes.SQUID_INK, this.getX(), this.getY() + 1.0D, this.getZ(), 80, 1.4D, 1.0D, 1.4D, 0.06D);
            sl.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.0D, this.getZ(), 30, 1.0D, 1.0D, 1.0D, 0.05D);
            com.pablo.tenseicraft.world.arena.PatronArenaManager.onTrialBossDefeated(sl, challengerUuid,
                    com.pablo.tenseicraft.world.arena.PatronArenaManager.Patron.CROAKY);
        }
        super.die(source);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (challengerUuid != null) tag.putUUID("ChallengerUuid", challengerUuid);
        if (home != null) tag.put("Home", NbtUtils.writeBlockPos(home));
        tag.putInt("Phase", getPhase());
        tag.putInt("RankOrdinal", this.entityData.get(DATA_RANK));
        tag.putDouble("BaseDamage", baseDamage);
        tag.putBoolean("Phase2", phase2);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("ChallengerUuid")) this.challengerUuid = tag.getUUID("ChallengerUuid");
        this.home = NbtUtils.readBlockPos(tag, "Home").orElse(null);
        if (tag.contains("Phase")) this.entityData.set(DATA_PHASE, tag.getInt("Phase"));
        if (tag.contains("RankOrdinal")) this.entityData.set(DATA_RANK, tag.getInt("RankOrdinal"));
        if (tag.contains("BaseDamage")) this.baseDamage = tag.getDouble("BaseDamage");
        this.phase2 = tag.getBoolean("Phase2");
        if (this.phase2) this.bossEvent.setColor(BossEvent.BossBarColor.RED);
        if (this.hasCustomName()) this.bossEvent.setName(this.getDisplayName());
    }

    @Override
    public ThreatLevel getThreatRank() {
        return getFrogThreatLevel();
    }
}
