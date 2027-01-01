package com.pablo.tenseicraft.aureon;

import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.entities.NpcSpellCasterHelper;
import com.pablo.tenseicraft.entities.ai.RpgDuelCombatGoal;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * Diego, comandante del Sacro Imperio de Aureon. En Altair no puede caer: la historia lo protege hasta que termina la
 * escena. Su reflejo, en la Prueba del Plano Astral, sí puede ser vencido con la Forma Super.
 */
public class DiegoEntity extends AureonFighterEntity {

    public static final double INVASION_HP = 3000.0D;
    public static final double DAMAGE = 32.0D;
    /** El reflejo se pelea en solitario y empieza ya iluminado. */
    public static final double REFLECTION_HP = 2000.0D;
    /** En la invasión su vida nunca baja de aquí: llegar a este punto adelanta el final de la escena. */
    public static final float INVASION_FLOOR = 0.10F;
    /** Tras romperse, su Halo vuelve solo al cabo de este tiempo. */
    private static final int HALO_RETURN_TICKS = 25 * 20;

    private static final EntityDataAccessor<Boolean> DATA_REFLECTION =
            SynchedEntityData.defineId(DiegoEntity.class, EntityDataSerializers.BOOLEAN);

    private int haloReturn;

    public DiegoEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 400;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 1000.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.34D)
                .add(Attributes.ATTACK_DAMAGE, DAMAGE)
                .add(Attributes.ARMOR, 14.0D)
                .add(Attributes.ARMOR_TOUGHNESS, 6.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.9D)
                .add(Attributes.FOLLOW_RANGE, 64.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_REFLECTION, false);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        this.goalSelector.addGoal(1, new RpgDuelCombatGoal<>(this, 1.3D));
        this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    public boolean isReflection() {
        return this.entityData.get(DATA_REFLECTION);
    }

    /** Equipa a Diego y fija sus números reales. Llamar después de añadirlo al mundo. */
    public void configure(boolean reflection) {
        this.entityData.set(DATA_REFLECTION, reflection);
        arm(EquipmentSlot.MAINHAND, NpcSpellCasterHelper.createSpiritualSwordStack(
                SpiritualSwordItem.BladeElement.LUX, this.getRandom(), true, "Diego"));
        setStats(reflection ? REFLECTION_HP : INVASION_HP, DAMAGE);
        ThreatLevel.fixThreat(this, reflection ? ThreatLevel.HAZARD : ThreatLevel.A);
        this.setCustomName(Component.translatable(reflection
                ? "entity.tenseicraft.diego.reflection" : "entity.tenseicraft.diego"));
        this.setCustomNameVisible(true);
    }

    @Override
    protected void onIlluminated() {
        if (!isReflection()) this.setCustomName(Component.translatable("entity.tenseicraft.diego.illuminated"));
    }

    @Override
    protected boolean hasBossBar() {
        return true;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide() || !this.isAlive()) return;
        if (!isIlluminated() && this.getHealth() <= this.getMaxHealth() * 0.5F) illuminate();
        if (isIlluminated() && !halo.isLit() && !isStunned() && ++haloReturn >= HALO_RETURN_TICKS) {
            haloReturn = 0;
            restoreHalo(AureonHalo.MAX);
        }
    }

    @Override
    protected void onStunEnd() {
        haloReturn = 0;
    }

    @Override
    protected void fight(ServerLevel sl, LivingEntity target) {
        boolean lit = isIlluminated();
        if (tryDash(sl, target, lit ? 70 : 100)) return;
        if (tryLance(sl, target, lit ? 70 : 120, attackPower() * (lit ? 1.3F : 1.0F))) return;
        if (lit) tryJudgement(sl, target, 140, 4, attackPower() * 1.5F);
    }

    /** Golpe recibido durante la invasión: se recorta para que la historia pueda terminar la escena. */
    float limitInvasionDamage(float damage) {
        if (isReflection()) return damage;
        return Math.min(damage, Math.max(0.0F, this.getHealth() - this.getMaxHealth() * INVASION_FLOOR));
    }

    @Override
    public void die(DamageSource source) {
        // Ninguna fuente lo remata en Altair, salvo /kill y el vacío
        if (!isReflection() && !this.level().isClientSide()
                && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            this.setHealth(this.getMaxHealth() * INVASION_FLOOR);
            return;
        }
        super.die(source);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Reflection", isReflection());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.entityData.set(DATA_REFLECTION, tag.getBoolean("Reflection"));
    }
}
