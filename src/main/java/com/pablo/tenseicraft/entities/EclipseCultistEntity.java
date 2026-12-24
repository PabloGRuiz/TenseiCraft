package com.pablo.tenseicraft.entities;

import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.entities.ai.RpgCombatDuelist;
import com.pablo.tenseicraft.entities.ai.TelegraphedAttack;
import com.pablo.tenseicraft.guild.GuildScaling;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;

/**
 * Sectario de la Orden del Eclipse, invasor de Ciudad Vega.
 * <ul>
 *   <li>{@link #ACOLYTE}: fanático con espada espiritual opaca, cuerpo a cuerpo.</li>
 *   <li>{@link #SORCERER}: mago de grimorio negro, hechizos de sombra con aviso en el suelo.</li>
 * </ul>
 * Sus estadísticas las fija {@link #configureFor(ThreatLevel)} después de entrar al mundo.
 */
public class EclipseCultistEntity extends Monster implements RpgCombatDuelist, GrimoireBearer {

    public static final int ACOLYTE = 0;
    public static final int SORCERER = 1;

    private static final EntityDataAccessor<Integer> DATA_VARIANT =
            SynchedEntityData.defineId(EclipseCultistEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_COMBAT_COMBO =
            SynchedEntityData.defineId(EclipseCultistEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_IS_PARRYING =
            SynchedEntityData.defineId(EclipseCultistEntity.class, EntityDataSerializers.BOOLEAN);

    private final TelegraphedAttack telegraph = new TelegraphedAttack(this);
    private List<AbstractSpell> spellPool = List.of();
    private int spellCooldown = 50;
    private long lastAttackGameTime;
    private int parryTicks;
    private boolean goalsReady;

    public EclipseCultistEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 60;
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 160.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.30D)
                .add(Attributes.ATTACK_DAMAGE, 10.0D)
                .add(Attributes.ARMOR, 8.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.2D)
                .add(Attributes.FOLLOW_RANGE, 40.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_VARIANT, ACOLYTE);
        builder.define(DATA_COMBAT_COMBO, 0);
        builder.define(DATA_IS_PARRYING, false);
    }

    public int getVariant() {
        return this.entityData.get(DATA_VARIANT);
    }

    public boolean isSorcerer() {
        return getVariant() == SORCERER;
    }

    /** Elige el tipo de sectario y lo equipa. Llamar antes de añadirlo al mundo. */
    public void setVariant(int variant) {
        this.entityData.set(DATA_VARIANT, variant == SORCERER ? SORCERER : ACOLYTE);
        if (isSorcerer()) {
            this.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            this.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(ModItems.COURT_GRIMOIRE.get()));
        } else {
            this.setItemSlot(EquipmentSlot.MAINHAND,
                    NpcSpellCasterHelper.createSpiritualSwordStack(SpiritualSwordItem.BladeElement.UMBRA, this.getRandom(), false, "Eclipse"));
        }
        this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
        this.setDropChance(EquipmentSlot.OFFHAND, 0.0F);
        this.setCustomName(Component.translatable(isSorcerer()
                ? "entity.tenseicraft.eclipse_cultist.sorcerer" : "entity.tenseicraft.eclipse_cultist.acolyte")
                .withStyle(ChatFormatting.DARK_PURPLE));
        installGoals();
    }

    /** Fija vida y daño reales (descuenta el x3 global). Llamar después de añadirlo al mundo. */
    public void configureFor(ThreatLevel threat) {
        boolean elite = threat.ordinal() >= ThreatLevel.A.ordinal();
        double hp = isSorcerer() ? (elite ? 150.0D : 110.0D) : (elite ? 190.0D : 140.0D);
        double dmg = isSorcerer() ? 7.0D : (elite ? 14.0D : 10.0D);
        GuildScaling.setTrueMaxHealth(this, hp);
        GuildScaling.setTrueAttackDamage(this, dmg);
        ThreatLevel.fixThreat(this, threat);
    }

    private float spellDamage() {
        return getData(com.pablo.tenseicraft.data.ModAttachments.MOB_RANK) >= ThreatLevel.A.ordinal() ? 13.0F : 9.0F;
    }

    @Override
    public SpiritualSwordItem.BladeElement getGrimoireElement() {
        return SpiritualSwordItem.BladeElement.UMBRA;
    }

    @Override
    public boolean isGrimoireFloatingActive() {
        return this.isAlive() && isSorcerer();
    }

    @Override
    public int getSkinVariant() {
        return getVariant();
    }

    @Override
    public int getCombatCombo() {
        return this.entityData.get(DATA_COMBAT_COMBO);
    }

    @Override
    public void setCombatCombo(int combo) {
        this.entityData.set(DATA_COMBAT_COMBO, combo);
    }

    @Override
    public boolean isBlockingOrParrying() {
        return this.entityData.get(DATA_IS_PARRYING);
    }

    @Override
    public void setBlockingOrParrying(boolean parrying) {
        this.entityData.set(DATA_IS_PARRYING, parrying);
        if (parrying) this.parryTicks = 8;
    }

    @Override
    public long getLastAttackGameTime() {
        return lastAttackGameTime;
    }

    @Override
    public void setLastAttackGameTime(long time) {
        this.lastAttackGameTime = time;
    }

    @Override
    public PathfinderMob getDuelistMob() {
        return this;
    }

    // Los goals dependen del tipo, que se conoce después del constructor
    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.9D));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, CourtMageEntity.class, true));
        this.targetSelector.addGoal(4, new NearestAttackableTargetGoal<>(this, SpiritualReaperEntity.class, true));
        this.targetSelector.addGoal(5, new NearestAttackableTargetGoal<>(this, IronGolem.class, true));
    }

    private void installGoals() {
        if (goalsReady) return;
        goalsReady = true;
        if (isSorcerer()) {
            this.goalSelector.addGoal(1, new SorcererGoal(this));
        } else {
            this.goalSelector.addGoal(1, new com.pablo.tenseicraft.entities.ai.RpgDuelCombatGoal<>(this, 1.2D));
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel sl)) return;
        if (!goalsReady) installGoals();
        if (this.parryTicks > 0 && --this.parryTicks <= 0) setBlockingOrParrying(false);
        if (this.spellCooldown > 0) this.spellCooldown--;
        this.telegraph.tick();
        if (isSorcerer() && this.tickCount % 40 == 0) {
            AABB search = this.getBoundingBox().inflate(5.0D);
            if (sl.getEntitiesOfClass(GrimoireEntity.class, search, g -> this.getUUID().equals(g.getOwnerUUID())).isEmpty()) {
                sl.addFreshEntity(new GrimoireEntity(sl, this, getGrimoireElement()));
            }
        }
        if (this.tickCount % 20 == 0) {
            sl.sendParticles(ParticleTypes.SQUID_INK, getX(), getY() + 1.0, getZ(), 2, 0.3, 0.5, 0.3, 0.0);
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.EVOKER_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.EVOKER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.EVOKER_DEATH;
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        this.spawnAtLocation(new ItemStack(ModItems.TENC.get(), 4 + this.getRandom().nextInt(5)));
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("EclipseVariant", getVariant());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.entityData.set(DATA_VARIANT, tag.getInt("EclipseVariant") == SORCERER ? SORCERER : ACOLYTE);
    }

    private List<AbstractSpell> spells() {
        if (spellPool == null || spellPool.isEmpty()) {
            spellPool = NpcSpellCasterHelper.buildSpellPoolForElement(getGrimoireElement(), this.getRandom(), 3);
        }
        return spellPool;
    }

    /** Mago: guarda distancia y lanza con aviso al punto marcado. */
    private static class SorcererGoal extends Goal {
        private final EclipseCultistEntity mage;
        private int strafeDir = 1;
        private int strafeTimer;

        SorcererGoal(EclipseCultistEntity mage) {
            this.mage = mage;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = mage.getTarget();
            return t != null && t.isAlive();
        }

        @Override
        public void tick() {
            if (mage.telegraph.isCharging()) return;
            if (com.pablo.tenseicraft.magic.AntiMagic.isSilenced(mage)) return;
            LivingEntity target = mage.getTarget();
            if (target == null || !(mage.level() instanceof ServerLevel sl)) return;
            mage.getLookControl().setLookAt(target, 30.0F, 30.0F);
            double distSq = mage.distanceToSqr(target);
            if (++strafeTimer >= 35) {
                strafeTimer = 0;
                if (mage.getRandom().nextBoolean()) strafeDir = -strafeDir;
            }
            if (distSq < 36.0D) {
                Vec3 away = mage.position().subtract(target.position()).normalize().scale(6.0D);
                mage.getNavigation().moveTo(mage.getX() + away.x, mage.getY(), mage.getZ() + away.z, 1.15D);
            } else if (distSq > 225.0D || !mage.hasLineOfSight(target)) {
                mage.getNavigation().moveTo(target, 1.1D);
            } else {
                mage.getNavigation().stop();
                mage.getMoveControl().strafe(0.0F, strafeDir * 0.45F);
            }
            if (mage.spellCooldown <= 0 && distSq <= 484.0D && mage.hasLineOfSight(target)) {
                List<AbstractSpell> pool = mage.spells();
                AbstractSpell chosen = pool.isEmpty() ? null : pool.get(mage.getRandom().nextInt(pool.size()));
                Vec3 spot = target.position();
                TelegraphedAttack.target(sl, spot, TelegraphedAttack.DANGER, 1.8D, 20);
                float dmg = mage.spellDamage();
                mage.telegraph.start(20, true, () -> NpcSpellCasterHelper.castSpellAtTarget(
                        sl, mage, target, chosen, 3, mage.getGrimoireElement(), dmg, spot));
                mage.spellCooldown = 60 + mage.getRandom().nextInt(30);
                mage.setLastAttackGameTime(sl.getGameTime());
            }
        }
    }
}
