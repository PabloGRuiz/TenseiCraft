package com.pablo.tenseicraft.aureon;

import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.entities.NpcSpellCasterHelper;
import com.pablo.tenseicraft.entities.ai.RpgDuelCombatGoal;
import com.pablo.tenseicraft.entities.ai.TelegraphedAttack;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import io.redspace.ironsspellbooks.registries.ItemRegistry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;

/**
 * Tropas de Aureon.
 * <ul>
 *   <li>{@link #SOLDIER}: lanza y escudo. Cuando uno levanta el escudo, los de al lado lo siguen.</li>
 *   <li>{@link #CLERIC}: cura a los suyos y les devuelve el Halo. Herirlo corta su rezo.</li>
 *   <li>{@link #CAPTAIN}: espadachín que a media vida se convierte en Humano Iluminado.</li>
 * </ul>
 */
public class AureonWarriorEntity extends AureonFighterEntity {

    public static final int SOLDIER = 0;
    public static final int CLERIC = 1;
    public static final int CAPTAIN = 2;

    private static final EntityDataAccessor<Integer> DATA_VARIANT =
            SynchedEntityData.defineId(AureonWarriorEntity.class, EntityDataSerializers.INT);

    private static final double PRAYER_RANGE = 16.0D;
    /** Frente cubierto por el escudo: reduce el golpe a este porcentaje. */
    private static final float SHIELD_DAMAGE_TAKEN = 0.30F;

    private int guardCooldown = 60;
    private int thrustCooldown = 50;
    private int prayerCooldown = 60;
    private int boltCooldown = 50;
    private boolean praying;
    private boolean goalsReady;

    public AureonWarriorEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 80;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 240.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.30D)
                .add(Attributes.ATTACK_DAMAGE, 20.0D)
                .add(Attributes.ARMOR, 10.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.4D)
                .add(Attributes.FOLLOW_RANGE, 40.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_VARIANT, SOLDIER);
    }

    public int getVariant() {
        return this.entityData.get(DATA_VARIANT);
    }

    public boolean isCaptain() {
        return getVariant() == CAPTAIN;
    }

    /** Elige el tipo de tropa y la equipa. Llamar antes de añadirla al mundo. */
    public void setVariant(int variant) {
        this.entityData.set(DATA_VARIANT, variant);
        switch (variant) {
            case CLERIC -> arm(EquipmentSlot.MAINHAND, new ItemStack(ItemRegistry.ARTIFICER_STAFF.get()));
            case CAPTAIN -> arm(EquipmentSlot.MAINHAND, NpcSpellCasterHelper.createSpiritualSwordStack(
                    SpiritualSwordItem.BladeElement.LUX, this.getRandom(), false, "Aureon"));
            default -> {
                arm(EquipmentSlot.MAINHAND, new ItemStack(Items.TRIDENT));
                arm(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
            }
        }
        this.setCustomName(Component.translatable("entity.tenseicraft.aureon_warrior." + switch (variant) {
            case CLERIC -> "cleric";
            case CAPTAIN -> "captain";
            default -> "soldier";
        }));
        installGoals();
    }

    /** Fija la vida y el daño reales. Llamar después de añadirla al mundo. */
    public void configure() {
        switch (getVariant()) {
            case CLERIC -> setStats(180.0D, 14.0D);
            case CAPTAIN -> setStats(450.0D, 24.0D);
            default -> setStats(240.0D, 20.0D);
        }
        ThreatLevel.fixThreat(this, ThreatLevel.A);
    }

    @Override
    protected void onIlluminated() {
        setStats(900.0D, 30.0D);
        this.setCustomName(Component.translatable("entity.tenseicraft.aureon_warrior.illuminated"));
    }

    private void installGoals() {
        if (goalsReady) return;
        goalsReady = true;
        if (getVariant() == CLERIC) this.goalSelector.addGoal(1, new KeepDistanceGoal(this));
        else this.goalSelector.addGoal(1, new RpgDuelCombatGoal<>(this, 1.2D));
    }

    @Override
    public void tick() {
        if (!goalsReady && !this.level().isClientSide()) installGoals();
        super.tick();
        if (!this.level().isClientSide() && this.isAlive() && isCaptain() && !isIlluminated()
                && this.getHealth() <= this.getMaxHealth() * 0.5F) {
            illuminate();
        }
    }

    // --- Técnicas ---

    @Override
    protected void fight(ServerLevel sl, LivingEntity target) {
        switch (getVariant()) {
            case CLERIC -> fightCleric(sl, target);
            case CAPTAIN -> {
                if (tryDash(sl, target, 110)) return;
                if (!isIlluminated()) return;
                if (tryJudgement(sl, target, 180, 1, attackPower() * 1.3F)) return;
                tryLance(sl, target, 100, attackPower() * 1.1F);
            }
            default -> fightSoldier(sl, target);
        }
    }

    private void fightSoldier(ServerLevel sl, LivingEntity target) {
        double dist = this.distanceTo(target);
        if (--guardCooldown <= 0 && dist < 10.0D) {
            raiseShieldWall(sl);
            return;
        }
        if (--thrustCooldown <= 0 && dist > 2.5D && dist < 6.0D && !isBlockingOrParrying()) {
            thrustCooldown = 90 + this.getRandom().nextInt(50);
            Vec3 from = this.position();
            Vec3 dir = TelegraphedAttack.flatDirection(from, target.position());
            TelegraphedAttack.line(sl, from, dir, TelegraphedAttack.DANGER, 6.5D, 16);
            telegraph.start(16, true, () -> {
                this.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                AureonForces.lance(sl, this, from, dir, 6.5D, 1.1D, attackPower() * 1.2F);
            });
        }
    }

    /** Formación: los soldados cercanos levantan el escudo a la vez. */
    private void raiseShieldWall(ServerLevel sl) {
        List<AureonWarriorEntity> line = sl.getEntitiesOfClass(AureonWarriorEntity.class,
                this.getBoundingBox().inflate(5.0D), e -> e.isAlive() && e.getVariant() == SOLDIER && !e.isStunned());
        for (AureonWarriorEntity soldier : line) {
            soldier.guardCooldown = 130 + this.getRandom().nextInt(60);
            soldier.guard(36);
        }
        sl.playSound(null, blockPosition(), SoundEvents.SHIELD_BLOCK, SoundSource.HOSTILE, 1.0F, 0.7F);
    }

    private void fightCleric(ServerLevel sl, LivingEntity target) {
        if (--prayerCooldown <= 0) {
            AureonFighterEntity ally = findAllyToHelp(sl);
            if (ally != null) {
                prayerCooldown = 160 + this.getRandom().nextInt(40);
                praying = true;
                SpawnVfx3dPayload.sendMagicCircle(sl, getX(), getY() + 0.05D, getZ(), 0.0F, 90.0F, 0xFFF2C0, 2.0F, 40);
                telegraph.start(40, true, () -> finishPrayer(sl, ally));
                return;
            }
            prayerCooldown = 30;
        }
        if (--boltCooldown <= 0 && this.distanceTo(target) <= 20.0D && this.hasLineOfSight(target)) {
            boltCooldown = 70 + this.getRandom().nextInt(30);
            Vec3 spot = target.position();
            TelegraphedAttack.target(sl, spot, AureonForces.HOLY, 2.0D, 24);
            telegraph.start(24, true, () -> AureonForces.judgement(sl, this, spot, 2.0D, attackPower()));
        }
    }

    /** Primero quien perdió el Halo, después el más herido. */
    private AureonFighterEntity findAllyToHelp(ServerLevel sl) {
        AureonFighterEntity best = null;
        float bestScore = 0.10F;
        for (AureonFighterEntity ally : sl.getEntitiesOfClass(AureonFighterEntity.class,
                this.getBoundingBox().inflate(PRAYER_RANGE), e -> e != this && e.isAlive())) {
            float missing = 1.0F - ally.getHealth() / ally.getMaxHealth();
            float score = ally.canReceiveHalo() ? 2.0F : missing;
            if (score > bestScore) {
                bestScore = score;
                best = ally;
            }
        }
        return best;
    }

    private void finishPrayer(ServerLevel sl, AureonFighterEntity ally) {
        praying = false;
        if (!ally.isAlive() || ally.distanceTo(this) > PRAYER_RANGE + 6.0D) return;
        if (ally.canReceiveHalo()) {
            ally.restoreHalo(60.0F);
            return;
        }
        ally.heal(Math.min(60.0F, ally.getMaxHealth() * 0.15F));
        SpawnVfx3dPayload.sendHealAura(sl, ally.getX(), ally.getY(), ally.getZ(), 0xFFF2C0, 1.6F, 24);
        sl.playSound(null, ally.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 1.2F, 1.2F);
    }

    // --- Escudo y rezo interrumpido ---

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!this.level().isClientSide()) {
            if (getVariant() == SOLDIER && isBlockingOrParrying() && isFromFront(source)) {
                amount *= SHIELD_DAMAGE_TAKEN;
                this.playSound(SoundEvents.SHIELD_BLOCK, 0.9F, 0.9F + this.getRandom().nextFloat() * 0.2F);
            }
            if (praying && amount > 0.0F && source.getEntity() instanceof LivingEntity) {
                praying = false;
                telegraph.cancel();
            }
        }
        return super.hurt(source, amount);
    }

    private boolean isFromFront(DamageSource source) {
        Vec3 from = source.getSourcePosition();
        if (from == null) return false;
        Vec3 dir = from.subtract(this.position()).multiply(1.0D, 0.0D, 1.0D).normalize();
        Vec3 look = Vec3.directionFromRotation(0.0F, this.getYHeadRot());
        return look.dot(dir) > 0.2D;
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        int tencs = isCaptain() ? 15 + this.getRandom().nextInt(6) : 5 + this.getRandom().nextInt(5);
        this.spawnAtLocation(new ItemStack(ModItems.TENC.get(), tencs));
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("AureonVariant", getVariant());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.entityData.set(DATA_VARIANT, tag.getInt("AureonVariant"));
    }

    /** El clérigo se queda detrás de los suyos. */
    private static final class KeepDistanceGoal extends Goal {
        private final AureonWarriorEntity cleric;

        KeepDistanceGoal(AureonWarriorEntity cleric) {
            this.cleric = cleric;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = cleric.getTarget();
            return t != null && t.isAlive() && !cleric.isCombatSuspended();
        }

        @Override
        public void tick() {
            LivingEntity target = cleric.getTarget();
            if (target == null) return;
            cleric.getLookControl().setLookAt(target, 30.0F, 30.0F);
            double distSq = cleric.distanceToSqr(target);
            if (distSq < 64.0D) {
                Vec3 away = cleric.position().subtract(target.position()).normalize().scale(6.0D);
                cleric.getNavigation().moveTo(cleric.getX() + away.x, cleric.getY(), cleric.getZ() + away.z, 1.15D);
            } else if (distSq > 256.0D || !cleric.hasLineOfSight(target)) {
                cleric.getNavigation().moveTo(target, 1.1D);
            } else {
                cleric.getNavigation().stop();
            }
        }
    }
}
