package com.pablo.tenseicraft.entities;

import com.pablo.tenseicraft.data.ThreatRanked;

import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.entities.ai.RpgCombatDuelist;
import com.pablo.tenseicraft.entities.ai.TelegraphedAttack;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;

/**
 * Mago Malvado / Mago Desertor (Rogue Mage):
 * Enemigo usuario de Grimorio que deserta del orden del reino.
 * - Posee rango de amenaza variable entre Rango D y Rango A (stats escalados con estándar ×3 HP).
 * - Lanza hechizos arcanos desde su grimorio flotante, mantiene distancia táctica y realiza pausas breves.
 * - Aparece mediante misión a ~200 bloques de distancia en una dirección aleatoria (estilo Aventurero No Muerto).
 */
public class RogueMageEntity extends Monster implements RpgCombatDuelist, GrimoireBearer, ThreatRanked {

    private static final EntityDataAccessor<String> DATA_ELEMENT_ID =
            SynchedEntityData.defineId(RogueMageEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> DATA_THREAT_ORDINAL =
            SynchedEntityData.defineId(RogueMageEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_COMBAT_COMBO =
            SynchedEntityData.defineId(RogueMageEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_IS_PARRYING =
            SynchedEntityData.defineId(RogueMageEntity.class, EntityDataSerializers.BOOLEAN);

    private final ServerBossEvent bossEvent = (ServerBossEvent) new ServerBossEvent(
            Component.translatable("tenseicraft.entity.rogue_mage.name", ThreatLevel.D.getBadge()),
            BossEvent.BossBarColor.PURPLE,
            BossEvent.BossBarOverlay.NOTCHED_10
    ).setDarkenScreen(false);

    private final TelegraphedAttack telegraph = new TelegraphedAttack(this);
    private long lastAttackGameTime = 0L;
    private int parryTicks = 0;
    private List<AbstractSpell> spellPool = List.of();
    private int spellCooldown = 40;
    private int blinkCooldown = 160;
    private int breatherCooldown = 420;
    private int breatherTicks = 0;

    public RogueMageEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 220;
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 240.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.29D)
                .add(Attributes.ATTACK_DAMAGE, 8.0D)
                .add(Attributes.ARMOR, 8.0D)
                .add(Attributes.ARMOR_TOUGHNESS, 3.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.35D)
                .add(Attributes.FOLLOW_RANGE, 44.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ELEMENT_ID, SpiritualSwordItem.BladeElement.IGNIS.getId());
        builder.define(DATA_THREAT_ORDINAL, ThreatLevel.D.ordinal());
        builder.define(DATA_COMBAT_COMBO, 0);
        builder.define(DATA_IS_PARRYING, false);
    }

    @Override
    public int getSkinVariant() {
        return 0;
    }

    @Override
    public SpiritualSwordItem.BladeElement getGrimoireElement() {
        SpiritualSwordItem.BladeElement parsed = SpiritualSwordItem.BladeElement.byId(this.entityData.get(DATA_ELEMENT_ID));
        return (parsed != null && parsed != SpiritualSwordItem.BladeElement.NONE)
                ? parsed
                : SpiritualSwordItem.BladeElement.IGNIS;
    }

    public void setGrimoireElement(SpiritualSwordItem.BladeElement element) {
        SpiritualSwordItem.BladeElement safe = (element != null && element != SpiritualSwordItem.BladeElement.NONE)
                ? element : SpiritualSwordItem.BladeElement.IGNIS;
        this.entityData.set(DATA_ELEMENT_ID, safe.getId());
    }

    public ThreatLevel getAssignedThreatLevel() {
        int ord = this.entityData.get(DATA_THREAT_ORDINAL);
        ThreatLevel[] vals = ThreatLevel.values();
        if (ord >= ThreatLevel.D.ordinal() && ord <= ThreatLevel.A.ordinal() && ord < vals.length) {
            return vals[ord];
        }
        return ThreatLevel.D;
    }

    public void configureThreatRank(ThreatLevel rank) {
        ThreatLevel clamped = rank;
        if (clamped == null || clamped.ordinal() < ThreatLevel.D.ordinal()) {
            clamped = ThreatLevel.D;
        } else if (clamped.ordinal() > ThreatLevel.A.ordinal()) {
            clamped = ThreatLevel.A;
        }
        this.entityData.set(DATA_THREAT_ORDINAL, clamped.ordinal());
        this.setData(ModAttachments.MOB_RANK, clamped.getRankIndex());

        double hp;
        double dmg;
        double armor;
        switch (clamped) {
            case C -> { hp = 270.0D; dmg = 10.0D; armor = 9.0D; this.xpReward = 280; }
            case B -> { hp = 400.0D; dmg = 14.0D; armor = 12.0D; this.xpReward = 380; }
            case A -> { hp = 560.0D; dmg = 18.0D; armor = 15.0D; this.xpReward = 520; }
            default -> { hp = 180.0D; dmg = 7.5D; armor = 6.0D; this.xpReward = 200; } // D
        }
        setBaseStat(Attributes.MAX_HEALTH, hp);
        setBaseStat(Attributes.ATTACK_DAMAGE, dmg);
        setBaseStat(Attributes.ARMOR, armor);
        this.setHealth((float) hp);

        Component title = Component.translatable("tenseicraft.entity.rogue_mage.name", clamped.getBadge())
                .withStyle(ChatFormatting.DARK_RED);
        this.setCustomName(title);
        this.setCustomNameVisible(true);
        this.bossEvent.setName(title);
        this.bossEvent.setColor(clamped.ordinal() >= ThreatLevel.B.ordinal()
                ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.PURPLE);
    }

    private void setBaseStat(Holder<Attribute> attr, double val) {
        AttributeInstance inst = this.getAttribute(attr);
        if (inst != null) {
            inst.setBaseValue(val);
        }
    }

    public float getSpellDamageForRank() {
        return switch (getAssignedThreatLevel()) {
            case C -> 10.5F;
            case B -> 14.5F;
            case A -> 19.0F;
            default -> 8.0F;
        };
    }

    @Override
    public boolean isGrimoireFloatingActive() {
        return this.isAlive();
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

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new RogueMageSpellGoal(this));
        this.goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, 0.9D));
        this.goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 12.0F));
        this.goalSelector.addGoal(5, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, CourtMageEntity.class, true));
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        MobSpawnType reason, @Nullable SpawnGroupData spawnData) {
        RandomSource rand = level.getRandom();
        SpiritualSwordItem.BladeElement elem = NpcSpellCasterHelper.pickRandomElement(rand);
        setGrimoireElement(elem);
        this.spellPool = NpcSpellCasterHelper.buildSpellPoolForElement(elem, rand, 4);

        this.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(ModItems.COURT_GRIMOIRE.get()));
        this.setDropChance(EquipmentSlot.OFFHAND, 0.0F);

        // Si no fue configurado manualmente con un rango concreto, sortear entre D, C, B y A
        ThreatLevel[] allowed = {ThreatLevel.D, ThreatLevel.C, ThreatLevel.B, ThreatLevel.A};
        if (reason != MobSpawnType.EVENT) {
            configureThreatRank(allowed[rand.nextInt(allowed.length)]);
        }
        return super.finalizeSpawn(level, difficulty, reason, spawnData);
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide()) {
            this.bossEvent.setProgress(this.getHealth() / Math.max(1.0F, this.getMaxHealth()));
            if (this.parryTicks > 0 && --this.parryTicks <= 0) {
                setBlockingOrParrying(false);
            }
            if (this.isAlive()) this.telegraph.tick();
            if (this.spellCooldown > 0) this.spellCooldown--;
            if (this.blinkCooldown > 0) this.blinkCooldown--;
            if (this.breatherCooldown > 0) this.breatherCooldown--;

            if (this.breatherTicks > 0) {
                this.breatherTicks--;
                this.getNavigation().stop();
                if (this.breatherTicks % 10 == 0 && this.level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.ENCHANT, this.getX(), this.getY() + 1.2, this.getZ(), 8, 0.3, 0.4, 0.3, 0.05);
                }
                if (this.breatherTicks == 0) {
                    this.heal(this.getMaxHealth() * 0.05F);
                }
            }

            if (this.tickCount % 40 == 0 && this.level() instanceof ServerLevel sl) {
                ensureFloatingGrimoire(sl);
            }
        }
    }

    private void ensureFloatingGrimoire(ServerLevel sl) {
        AABB search = this.getBoundingBox().inflate(5.0D);
        List<GrimoireEntity> nearby = sl.getEntitiesOfClass(GrimoireEntity.class, search,
                g -> this.getUUID().equals(g.getOwnerUUID()));
        if (nearby.isEmpty()) {
            sl.addFreshEntity(new GrimoireEntity(sl, this, getGrimoireElement()));
        }
    }

    private List<AbstractSpell> getOrInitSpells() {
        if (this.spellPool == null || this.spellPool.isEmpty()) {
            this.spellPool = NpcSpellCasterHelper.buildSpellPoolForElement(getGrimoireElement(), this.getRandom(), 4);
        }
        return this.spellPool;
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
    public void die(DamageSource damageSource) {
        this.bossEvent.removeAllPlayers();
        super.die(damageSource);
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource damageSource, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, damageSource, recentlyHit);
        int bonus = Math.max(1, getAssignedThreatLevel().ordinal() - ThreatLevel.D.ordinal() + 1);
        this.spawnAtLocation(new ItemStack(ModItems.TENC.get(), 8 + bonus * 6));
        this.spawnAtLocation(new ItemStack(ModItems.RESONANT_SOUL_CRYSTAL.get(), bonus));
        this.spawnAtLocation(new ItemStack(Items.LAPIS_LAZULI, 4 + bonus * 2));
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
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("ElementId", getGrimoireElement().getId());
        tag.putInt("ThreatOrdinal", getAssignedThreatLevel().ordinal());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("ElementId")) {
            setGrimoireElement(SpiritualSwordItem.BladeElement.byId(tag.getString("ElementId")));
        }
        if (tag.contains("ThreatOrdinal")) {
            int ord = tag.getInt("ThreatOrdinal");
            ThreatLevel[] vals = ThreatLevel.values();
            if (ord >= 0 && ord < vals.length) {
                configureThreatRank(vals[ord]);
            }
        }
    }

    /**
     * Genera un Mago Desertor a ~200 bloques del jugador en una dirección aleatoria
     * (imitando la aparición del Aventurero No Muerto).
     */
    @Nullable
    public static BlockPos spawnRogueMageForQuest(ServerLevel level, ServerPlayer player, ThreatLevel rank) {
        if (level == null || player == null) return null;
        ServerLevel overworld = level.getServer().overworld();
        if (overworld == null) overworld = level;

        BlockPos origin = player.blockPosition();
        BlockPos spawnPos = findSpawnPosAround(overworld, origin);
        if (spawnPos == null) {
            int fx = origin.getX() + 200;
            int fz = origin.getZ();
            overworld.getChunk(fx >> 4, fz >> 4);
            int fy = overworld.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, fx, fz);
            spawnPos = new BlockPos(fx, Math.max(overworld.getSeaLevel() + 1, fy), fz);
        }

        RogueMageEntity mage = ModEntities.ROGUE_MAGE.get().create(overworld);
        if (mage == null) return null;

        mage.moveTo(spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5,
                overworld.getRandom().nextFloat() * 360.0F, 0.0F);
        mage.finalizeSpawn(overworld, overworld.getCurrentDifficultyAt(spawnPos), MobSpawnType.EVENT, null);
        mage.configureThreatRank(rank);
        mage.setPersistenceRequired();
        overworld.addFreshEntity(mage);

        overworld.playSound(null, spawnPos, SoundEvents.EVOKER_PREPARE_SUMMON, SoundSource.HOSTILE, 1.5F, 0.85F);
        overworld.sendParticles(ParticleTypes.WITCH, spawnPos.getX() + 0.5, spawnPos.getY() + 1.2, spawnPos.getZ() + 0.5,
                40, 0.8, 1.0, 0.8, 0.12);
        return spawnPos;
    }

    @Nullable
    private static BlockPos findSpawnPosAround(ServerLevel level, BlockPos origin) {
        RandomSource random = level.getRandom();
        for (int attempt = 0; attempt < 30; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2.0D;
            int dist = 185 + random.nextInt(31); // 185..215 bloques (~200 bloques)
            int x = origin.getX() + (int) Math.round(Math.cos(angle) * dist);
            int z = origin.getZ() + (int) Math.round(Math.sin(angle) * dist);
            level.getChunk(x >> 4, z >> 4);
            int surfY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (surfY < level.getSeaLevel() || surfY > 150) continue;

            BlockPos candidate = new BlockPos(x, surfY, z);
            BlockState ground = level.getBlockState(candidate.below());
            BlockState feet = level.getBlockState(candidate);
            BlockState head = level.getBlockState(candidate.above());
            if (ground.blocksMotion() && ground.getFluidState().isEmpty()
                    && feet.getFluidState().isEmpty() && head.getFluidState().isEmpty()
                    && feet.getCollisionShape(level, candidate).isEmpty()
                    && head.getCollisionShape(level, candidate.above()).isEmpty()) {
                return candidate;
            }
        }
        return null;
    }

    private static class RogueMageSpellGoal extends Goal {
        private final RogueMageEntity mage;
        private int strafeDir = 1;
        private int strafeTimer = 0;

        RogueMageSpellGoal(RogueMageEntity mage) {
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
            if (mage.breatherTicks > 0 || mage.telegraph.isCharging()) return;
            LivingEntity target = mage.getTarget();
            if (target == null || !target.isAlive()) return;

            mage.getLookControl().setLookAt(target, 32.0F, 32.0F);
            double distSq = mage.distanceToSqr(target);

            if (++strafeTimer >= 35) {
                strafeTimer = 0;
                if (mage.getRandom().nextFloat() < 0.45F) strafeDir = -strafeDir;
            }

            // Pausa táctica de recuperación para dar margen al jugador
            if (mage.breatherCooldown <= 0 && mage.getHealth() < mage.getMaxHealth() * 0.70F) {
                mage.breatherTicks = 45;
                mage.breatherCooldown = 480;
                mage.getNavigation().stop();
                return;
            }

            // Reposicionamiento táctico (con cooldown justo de 8s)
            if (distSq < 36.0D) {
                if (mage.blinkCooldown <= 0 && mage.getRandom().nextFloat() < 0.25F) {
                    Vec3 away = mage.position().subtract(target.position()).normalize();
                    mage.setDeltaMovement(away.x * 0.85D, 0.25D, away.z * 0.85D);
                    mage.hurtMarked = true;
                    mage.blinkCooldown = 160;
                    if (mage.level() instanceof ServerLevel sl) {
                        com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendDashBurst(
                                sl, mage.getX(), mage.getY() + 0.95D, mage.getZ(), mage.getYRot(), 0.0F, 0xCC33FF, 1.35F, 10);
                        sl.sendParticles(ParticleTypes.WITCH, mage.getX(), mage.getY() + 1.0, mage.getZ(), 18, 0.3, 0.5, 0.3, 0.08);
                        sl.playSound(null, mage.getX(), mage.getY(), mage.getZ(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 0.9F, 1.3F);
                    }
                } else {
                    Vec3 away = mage.position().subtract(target.position()).normalize().scale(6.0D);
                    mage.getNavigation().moveTo(mage.getX() + away.x, mage.getY(), mage.getZ() + away.z, 1.15D);
                }
            } else if (distSq > 256.0D || !mage.hasLineOfSight(target)) {
                mage.getNavigation().moveTo(target, 1.15D);
            } else {
                mage.getNavigation().stop();
                mage.getMoveControl().strafe(0.0F, strafeDir * 0.48F);
            }

            if (mage.spellCooldown <= 0 && distSq <= 576.0D && mage.hasLineOfSight(target)
                    && mage.level() instanceof ServerLevel sl) {
                List<AbstractSpell> pool = mage.getOrInitSpells();
                AbstractSpell chosen = pool.isEmpty() ? null : pool.get(mage.getRandom().nextInt(pool.size()));
                int rankBoost = Math.max(0, mage.getAssignedThreatLevel().ordinal() - ThreatLevel.D.ordinal());
                int spellLevel = 2 + rankBoost + mage.getRandom().nextInt(2);
                if (isSelfSpell(chosen)) {
                    NpcSpellCasterHelper.castSpellAtTarget(
                            sl, mage, target, chosen, spellLevel, mage.getGrimoireElement(), mage.getSpellDamageForRank());
                } else {
                    // Hechizo ofensivo: marca el suelo y lanza al punto fijado (menos margen cuanto mayor el rango)
                    int windup = 18 - rankBoost;
                    Vec3 spot = target.position();
                    TelegraphedAttack.target(sl, spot, TelegraphedAttack.DANGER, 1.8D, windup);
                    mage.telegraph.start(windup, true, () -> NpcSpellCasterHelper.castSpellAtTarget(
                            sl, mage, target, chosen, spellLevel, mage.getGrimoireElement(), mage.getSpellDamageForRank(), spot));
                }
                mage.spellCooldown = Math.max(36, 56 - rankBoost * 5) + mage.getRandom().nextInt(24);
                mage.setLastAttackGameTime(sl.getGameTime());
            }
        }

        /** Curas, defensas y desplazamientos: no amenazan al jugador, así que no llevan aviso. */
        private static boolean isSelfSpell(@Nullable AbstractSpell spell) {
            return spell != null && (spell == SpellRegistry.HEAL_SPELL.get()
                    || spell == SpellRegistry.FORTIFY_SPELL.get()
                    || spell == SpellRegistry.HASTE_SPELL.get()
                    || spell == SpellRegistry.OAKSKIN_SPELL.get()
                    || spell == SpellRegistry.SHIELD_SPELL.get()
                    || spell == SpellRegistry.EVASION_SPELL.get()
                    || spell == SpellRegistry.CHARGE_SPELL.get()
                    || spell == SpellRegistry.TELEPORT_SPELL.get()
                    || spell == SpellRegistry.FROST_STEP_SPELL.get()
                    || spell == SpellRegistry.BLOOD_STEP_SPELL.get());
        }
    }

    /** Rango de Amenaza declarado: el mismo que muestra su nombre (ver ThreatRanked). */
    @Override
    public ThreatLevel getThreatRank() {
        return getAssignedThreatLevel();
    }
}
