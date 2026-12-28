package com.pablo.tenseicraft.entities;

import com.pablo.tenseicraft.data.ThreatRanked;

import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.network.SpawnLodestoneVfxPayload;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import net.minecraft.core.component.DataComponents;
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
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Jefe Cazador Supremo: El Verdadero Héroe Leo.
 * - Caza a jugadores de Rango B+ con reputación -100 y recompensa >= 100,000 Tencs.
 * - 5,500 HP, 100 de daño base con Espada de Netherita, aura dorada permanente colosal.
 * - Dash ofensivo, pausa ocasional para comer Manzana Dorada (+5% HP), magia Eldritch de ISB sin grimorio.
 * - Al "derrotarlo", activa su Resurrección de Ave Fénix con aura ígnea alada y vuelve al 100% de vida.
 */
public class TrueHeroLeoEntity extends Monster implements ThreatRanked {

    private static final EntityDataAccessor<Integer> DATA_PHOENIX_STATE =
            SynchedEntityData.defineId(TrueHeroLeoEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_EATING_TICKS =
            SynchedEntityData.defineId(TrueHeroLeoEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_DASHING_TICKS =
            SynchedEntityData.defineId(TrueHeroLeoEntity.class, EntityDataSerializers.INT);

    public static final int PHOENIX_NONE = 0;
    public static final int PHOENIX_RESURRECTING = 1;
    public static final int PHOENIX_AWAKENED = 2;

    private final ServerBossEvent bossEvent = (ServerBossEvent) new ServerBossEvent(
            Component.translatable("tenseicraft.boss.leo.bar", ThreatLevel.CALAMITY.getBadge()),
            BossEvent.BossBarColor.YELLOW,
            BossEvent.BossBarOverlay.NOTCHED_12
    ).setDarkenScreen(true);

    @Nullable
    private UUID huntedPlayerUuid = null;
    private int resurrectTicks = 0;
    private int dashCooldown = 60;
    private int eldritchCooldown = 70;
    private int appleCooldown = 260;
    private int eatingTicks = 0;
    private int dashingTicks = 0;
    private boolean readyForPhoenixGate = false;
    private boolean allowBypassPhoenixGate = false;

    public TrueHeroLeoEntity(EntityType<? extends Monster> entityType, Level level) {
        super(entityType, level);
        this.xpReward = 2500;
        this.setPersistenceRequired();
        this.setHealth(this.getMaxHealth());
        this.readyForPhoenixGate = true;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 10000.0D)
                .add(Attributes.ATTACK_DAMAGE, 93.0D) // +7 Espada de Netherita = 100.0 daño exacto por hit
                .add(Attributes.ARMOR, 24.0D)
                .add(Attributes.ARMOR_TOUGHNESS, 14.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.40D)
                .add(Attributes.FOLLOW_RANGE, 80.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_PHOENIX_STATE, PHOENIX_NONE);
        builder.define(DATA_EATING_TICKS, 0);
        builder.define(DATA_DASHING_TICKS, 0);
    }

    public int getPhoenixState() {
        return this.entityData.get(DATA_PHOENIX_STATE);
    }

    public boolean isPhoenixResurrecting() {
        return getPhoenixState() == PHOENIX_RESURRECTING;
    }

    public boolean isPhoenixAwakened() {
        return getPhoenixState() == PHOENIX_AWAKENED;
    }

    public boolean isEatingApple() {
        return this.entityData.get(DATA_EATING_TICKS) > 0;
    }

    public boolean isDashing() {
        return this.entityData.get(DATA_DASHING_TICKS) > 0;
    }

    public void setHuntedPlayerUuid(@Nullable UUID uuid) {
        this.huntedPlayerUuid = uuid;
    }

    @Nullable
    public UUID getHuntedPlayerUuid() {
        return huntedPlayerUuid;
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new LeoMeleeGoal(this, 1.32D, true));
        this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.85D));
        this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 24.0F));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, false, false,
                player -> {
                    if (this.huntedPlayerUuid != null && this.huntedPlayerUuid.equals(player.getUUID())) {
                        return true;
                    }
                    PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
                    return data != null && data.getReputationScore() < 0;
                }));
    }

    @Override
    protected void populateDefaultEquipmentSlots(RandomSource random, DifficultyInstance difficulty) {
        ItemStack sword = new ItemStack(Items.NETHERITE_SWORD);
        sword.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        this.setItemSlot(EquipmentSlot.MAINHAND, sword);
        this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
        this.setDropChance(EquipmentSlot.OFFHAND, 0.0F);
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        MobSpawnType reason, @Nullable SpawnGroupData spawnData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, spawnData);
        this.setData(ModAttachments.MOB_RANK, ThreatLevel.CALAMITY.ordinal());
        this.setCustomName(Component.translatable("tenseicraft.boss.leo.custom_name", ThreatLevel.CALAMITY.getBadge()));
        this.setCustomNameVisible(true);

        AttributeInstance maxHp = this.getAttribute(Attributes.MAX_HEALTH);
        if (maxHp != null) {
            maxHp.setBaseValue(10000.0D);
        }
        this.setHealth(this.getMaxHealth());
        this.populateDefaultEquipmentSlots(level.getRandom(), difficulty);
        return data;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            this.allowBypassPhoenixGate = true;
            return super.hurt(source, amount);
        }
        if (isPhoenixResurrecting()) {
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    public void setHealth(float health) {
        if (this.readyForPhoenixGate
                && !this.allowBypassPhoenixGate
                && this.level() instanceof ServerLevel sl
                && !this.isDeadOrDying()
                && getPhoenixState() == PHOENIX_NONE
                && health <= 1.0F) {
            super.setHealth(1.0F);
            startPhoenixResurrection(sl);
            return;
        }
        super.setHealth(health);
    }

    private void startPhoenixResurrection(ServerLevel sl) {
        this.entityData.set(DATA_PHOENIX_STATE, PHOENIX_RESURRECTING);
        this.resurrectTicks = 60;
        this.eatingTicks = 0;
        this.entityData.set(DATA_EATING_TICKS, 0);
        this.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        this.getNavigation().stop();

        this.bossEvent.setProgress(0.05F);
        this.bossEvent.setColor(BossEvent.BossBarColor.RED);
        this.bossEvent.setName(Component.translatable("tenseicraft.boss.leo.phoenix_bar", ThreatLevel.CALAMITY.getBadge()));

        sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.TOTEM_USE, SoundSource.HOSTILE, 2.0F, 0.85F);
        sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 1.8F, 1.15F);
        sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.BLAZE_SHOOT, SoundSource.HOSTILE, 1.8F, 0.75F);

        SpawnLodestoneVfxPayload.send(sl, SpawnLodestoneVfxPayload.TYPE_PHOENIX_RESURRECTION,
                this.getX(), this.getY() + 1.0, this.getZ(),
                0.0, 1.0, 0.0, 0xFF6A14, 2.4F, 48);

        for (ServerPlayer sp : sl.getPlayers(p -> p.distanceToSqr(this) <= 80.0D * 80.0D)) {
            sp.sendSystemMessage(Component.translatable("tenseicraft.boss.leo.phoenix_trigger"));
        }
    }

    private void completePhoenixResurrection(ServerLevel sl) {
        this.entityData.set(DATA_PHOENIX_STATE, PHOENIX_AWAKENED);
        this.resurrectTicks = 0;

        this.allowBypassPhoenixGate = true;
        this.setHealth(this.getMaxHealth());
        this.allowBypassPhoenixGate = false;

        this.bossEvent.setProgress(1.0F);
        this.bossEvent.setColor(BossEvent.BossBarColor.RED);
        this.setCustomName(Component.translatable("tenseicraft.boss.leo.phoenix_custom_name", ThreatLevel.CALAMITY.getBadge()));

        sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 2.0F, 0.9F);
        sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.6F, 1.3F);

        SpawnLodestoneVfxPayload.send(sl, SpawnLodestoneVfxPayload.TYPE_PHOENIX_RESURRECTION,
                this.getX(), this.getY() + 1.1, this.getZ(),
                0.0, 1.0, 0.0, 0xFF4500, 3.2F, 64);

        AABB blastBox = this.getBoundingBox().inflate(10.0D);
        for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, blastBox, e -> e != this && e.isAlive())) {
            if (target instanceof Player p && (p.isCreative() || p.isSpectator())) continue;
            Vec3 push = target.position().subtract(this.position());
            if (push.lengthSqr() < 1.0E-4) push = new Vec3(0, 0, 1);
            push = push.normalize();
            target.push(push.x * 1.5, 0.65, push.z * 1.5);
            target.hurtMarked = true;
            target.igniteForSeconds(6);
            target.hurt(this.damageSources().inFire(), 35.0F);
        }

        for (ServerPlayer sp : sl.getPlayers(p -> p.distanceToSqr(this) <= 80.0D * 80.0D)) {
            sp.sendSystemMessage(Component.translatable("tenseicraft.boss.leo.phoenix_reborn"));
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (!(this.level() instanceof ServerLevel sl)) return;

        // Mantener bossbar actualizada
        this.bossEvent.setProgress(Mth.clamp(this.getHealth() / Math.max(1.0F, this.getMaxHealth()), 0.0F, 1.0F));

        // Rasgo de Calamidad (Bendición del Fénix): super regeneración pasiva (aparente inmortalidad)
        if (!isPhoenixResurrecting() && this.isAlive() && this.tickCount % 20 == 0 && this.getHealth() < this.getMaxHealth()) {
            float regenPct = isPhoenixAwakened() ? 0.008F : 0.004F; // 80 HP/s despertado, 40 HP/s normal
            this.heal(this.getMaxHealth() * regenPct);
            sl.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 1.1, this.getZ(),
                    isPhoenixAwakened() ? 8 : 4, 0.45, 0.6, 0.45, 0.02);
        }

        // Mantener foco en la presa designada si sigue cerca
        if (this.huntedPlayerUuid != null && (this.getTarget() == null || !this.getTarget().isAlive())) {
            ServerPlayer hunted = sl.getServer().getPlayerList().getPlayer(this.huntedPlayerUuid);
            if (hunted != null && hunted.level() == sl && hunted.isAlive()
                    && !hunted.isCreative() && !hunted.isSpectator()
                    && hunted.distanceToSqr(this) <= 96.0D * 96.0D) {
                this.setTarget(hunted);
            }
        }

        // Fase de Resurrección del Fénix (suspensión dorada-ígnea, invulnerable)
        if (isPhoenixResurrecting()) {
            this.getNavigation().stop();
            this.setDeltaMovement(this.getDeltaMovement().x * 0.5, 0.035D, this.getDeltaMovement().z * 0.5);
            this.hurtMarked = true;
            if (this.resurrectTicks % 12 == 0) {
                SpawnLodestoneVfxPayload.send(sl, SpawnLodestoneVfxPayload.TYPE_PHOENIX_RESURRECTION,
                        this.getX(), this.getY() + 1.0, this.getZ(),
                        0.0, 1.0, 0.0, 0xFF8811, 2.0F, 36);
            }
            if (--this.resurrectTicks <= 0) {
                completePhoenixResurrection(sl);
            }
            return;
        }

        // Pausa para comer Manzana Dorada (+5% HP)
        if (this.eatingTicks > 0) {
            this.getNavigation().stop();
            this.setDeltaMovement(this.getDeltaMovement().x * 0.4, this.getDeltaMovement().y, this.getDeltaMovement().z * 0.4);
            if (this.eatingTicks % 5 == 0) {
                sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                        SoundEvents.GENERIC_EAT, SoundSource.HOSTILE, 1.2F, 0.95F + this.random.nextFloat() * 0.15F);
                sl.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.GOLDEN_APPLE)),
                        this.getX(), this.getY() + 1.45, this.getZ(),
                        8, 0.25, 0.2, 0.25, 0.06);
            }
            this.eatingTicks--;
            this.entityData.set(DATA_EATING_TICKS, this.eatingTicks);
            if (this.eatingTicks <= 0) {
                float healAmt = this.getMaxHealth() * 0.05F;
                this.heal(healAmt);
                this.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
                sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                        SoundEvents.PLAYER_BURP, SoundSource.HOSTILE, 1.2F, 1.0F);
                sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                        SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.HOSTILE, 1.2F, 1.15F);
                SpawnLodestoneVfxPayload.send(sl, SpawnLodestoneVfxPayload.TYPE_RING_BURST,
                        this.getX(), this.getY() + 0.9, this.getZ(),
                        0.0, 1.0, 0.0, 0xFFD22E, 2.2F, 28);
            }
            return;
        }

        if (this.dashingTicks > 0) {
            this.dashingTicks--;
            this.entityData.set(DATA_DASHING_TICKS, this.dashingTicks);
        }

        if (this.dashCooldown > 0) this.dashCooldown--;
        if (this.eldritchCooldown > 0) this.eldritchCooldown--;
        if (this.appleCooldown > 0) this.appleCooldown--;

        // Iniciar pausa de Manzana Dorada cuando le falte vida
        LivingEntity target = this.getTarget();
        if (this.appleCooldown <= 0 && this.getHealth() < this.getMaxHealth() * 0.88F) {
            this.eatingTicks = 34;
            this.entityData.set(DATA_EATING_TICKS, this.eatingTicks);
            this.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.GOLDEN_APPLE));
            this.appleCooldown = isPhoenixAwakened() ? 240 + this.random.nextInt(80) : 280 + this.random.nextInt(100);
            this.getNavigation().stop();
            return;
        }

        if (target == null || !target.isAlive()) {
            return;
        }

        double distSq = this.distanceToSqr(target);

        // Dash agresivo para acortar distancia hacia el cuello
        if (this.dashCooldown <= 0 && distSq >= 16.0D && distSq <= 900.0D) {
            performCombatDash(sl, target);
            this.dashCooldown = isPhoenixAwakened() ? 38 + this.random.nextInt(18) : 55 + this.random.nextInt(25);
        }

        // Magia Eldritch de Iron's Spells sin necesidad de grimorio
        if (this.eldritchCooldown <= 0 && distSq <= 784.0D && this.hasLineOfSight(target)) {
            castEldritchSpell(sl, target);
            this.eldritchCooldown = isPhoenixAwakened() ? 45 + this.random.nextInt(25) : 70 + this.random.nextInt(30);
        }
    }

    private void performCombatDash(ServerLevel sl, LivingEntity target) {
        Vec3 dir = target.position().subtract(this.position());
        Vec3 horiz = new Vec3(dir.x, 0.0, dir.z);
        if (horiz.lengthSqr() < 1.0E-4) return;
        horiz = horiz.normalize();

        double speed = isPhoenixAwakened() ? 1.85D : 1.55D;
        this.setDeltaMovement(horiz.x * speed, 0.28D, horiz.z * speed);
        this.hurtMarked = true;
        this.dashingTicks = 12;
        this.entityData.set(DATA_DASHING_TICKS, this.dashingTicks);
        NpcSpellCasterHelper.aimAt(this, target);

        sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.4F, 0.85F);
        sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.BLAZE_SHOOT, SoundSource.HOSTILE, 0.9F, 1.25F);

        int color = isPhoenixAwakened() ? 0xFF5511 : 0xFFD230;
        SpawnLodestoneVfxPayload.send(sl, SpawnLodestoneVfxPayload.TYPE_BEAM_TRAIL,
                this.getX(), this.getY() + 1.0, this.getZ(),
                this.getX() + horiz.x * 5.0, this.getY() + 1.0, this.getZ() + horiz.z * 5.0,
                color, 1.4F, 16);
    }

    private void castEldritchSpell(ServerLevel sl, LivingEntity target) {
        List<AbstractSpell> pool = getEldritchSpellPool();
        AbstractSpell chosen = null;
        if (!pool.isEmpty()) {
            // Black Hole como definitiva menos frecuente
            if (isPhoenixAwakened() && this.random.nextFloat() < 0.16F) {
                chosen = SpellRegistry.BLACK_HOLE_SPELL.get();
            }
            if (chosen == null) {
                chosen = pool.get(this.random.nextInt(pool.size()));
            }
        }
        int spellLevel = isPhoenixAwakened() ? (5 + this.random.nextInt(2)) : (4 + this.random.nextInt(2));
        float fallbackDmg = isPhoenixAwakened() ? 65.0F : 50.0F;
        NpcSpellCasterHelper.castSpellAtTarget(sl, this, target, chosen, spellLevel,
                SpiritualSwordItem.BladeElement.UMBRA, fallbackDmg);

        SpawnLodestoneVfxPayload.send(sl, SpawnLodestoneVfxPayload.TYPE_RING_BURST,
                this.getX(), this.getY() + 1.1, this.getZ(),
                0.0, 1.0, 0.0, 0x9922FF, 1.9F, 22);
    }

    private static List<AbstractSpell> cachedEldritchPool;

    private static List<AbstractSpell> getEldritchSpellPool() {
        if (cachedEldritchPool == null) {
            List<AbstractSpell> list = new ArrayList<>();
            addIfNonNull(list, SpellRegistry.ELDRITCH_BLAST_SPELL.get());
            addIfNonNull(list, SpellRegistry.SCULK_TENTACLES_SPELL.get());
            addIfNonNull(list, SpellRegistry.SONIC_BOOM_SPELL.get());
            addIfNonNull(list, SpellRegistry.ABYSSAL_SHROUD_SPELL.get());
            addIfNonNull(list, SpellRegistry.TELEKINESIS_SPELL.get());
            addIfNonNull(list, SpellRegistry.PLANAR_SIGHT_SPELL.get());
            cachedEldritchPool = list;
        }
        return cachedEldritchPool;
    }

    private static void addIfNonNull(List<AbstractSpell> list, @Nullable AbstractSpell spell) {
        if (spell != null) list.add(spell);
    }

    @Override
    public boolean doHurtTarget(Entity entity) {
        boolean hit = super.doHurtTarget(entity);
        if (hit && this.level() instanceof ServerLevel sl) {
            Vec3 look = this.getLookAngle();
            int color = isPhoenixAwakened() ? 0xFF4B0A : 0xFFD93B;
            SpawnLodestoneVfxPayload.send(sl, SpawnLodestoneVfxPayload.TYPE_SLASH_ARC,
                    this.getX(), this.getY() + 1.15, this.getZ(),
                    look.x, look.y, look.z,
                    color, 1.6F, 14);
            if (isPhoenixAwakened() && entity instanceof LivingEntity living) {
                living.igniteForSeconds(5);
            }
        }
        return hit;
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        this.spawnAtLocation(new ItemStack(ModItems.ROYAL_TENC.get(), 64));
        this.spawnAtLocation(new ItemStack(ModItems.ROYAL_TENC.get(), 36));
        this.spawnAtLocation(new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 4));
        this.spawnAtLocation(new ItemStack(Items.NETHER_STAR, 2));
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
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("PhoenixState", getPhoenixState());
        tag.putInt("ResurrectTicks", this.resurrectTicks);
        tag.putInt("DashCooldown", this.dashCooldown);
        tag.putInt("EldritchCooldown", this.eldritchCooldown);
        tag.putInt("AppleCooldown", this.appleCooldown);
        if (this.huntedPlayerUuid != null) {
            tag.putUUID("HuntedPlayerUuid", this.huntedPlayerUuid);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("PhoenixState")) {
            int state = tag.getInt("PhoenixState");
            this.entityData.set(DATA_PHOENIX_STATE, state);
            if (state == PHOENIX_AWAKENED) {
                this.bossEvent.setColor(BossEvent.BossBarColor.RED);
                this.bossEvent.setName(Component.translatable("tenseicraft.boss.leo.phoenix_bar", ThreatLevel.CALAMITY.getBadge()));
            }
        }
        if (tag.contains("ResurrectTicks")) this.resurrectTicks = tag.getInt("ResurrectTicks");
        if (tag.contains("DashCooldown")) this.dashCooldown = tag.getInt("DashCooldown");
        if (tag.contains("EldritchCooldown")) this.eldritchCooldown = tag.getInt("EldritchCooldown");
        if (tag.contains("AppleCooldown")) this.appleCooldown = tag.getInt("AppleCooldown");
        if (tag.hasUUID("HuntedPlayerUuid")) {
            this.huntedPlayerUuid = tag.getUUID("HuntedPlayerUuid");
        }
    }

    @Override
    public void setCustomName(@Nullable Component name) {
        super.setCustomName(name);
        if (name != null) {
            this.bossEvent.setName(name);
        }
    }

    private static class LeoMeleeGoal extends MeleeAttackGoal {
        private final TrueHeroLeoEntity leo;

        LeoMeleeGoal(TrueHeroLeoEntity leo, double speedModifier, boolean followingTargetEvenIfNotSeen) {
            super(leo, speedModifier, followingTargetEvenIfNotSeen);
            this.leo = leo;
        }

        @Override
        public boolean canUse() {
            return !leo.isEatingApple() && !leo.isPhoenixResurrecting() && super.canUse();
        }

        @Override
        public boolean canContinueToUse() {
            return !leo.isEatingApple() && !leo.isPhoenixResurrecting() && super.canContinueToUse();
        }

        @Override
        protected void checkAndPerformAttack(LivingEntity target) {
            if (this.canPerformAttack(target)) {
                this.resetAttackCooldown();
                this.mob.swing(InteractionHand.MAIN_HAND);
                this.mob.doHurtTarget(target);
            }
        }
    }

    /** Rango de Amenaza declarado: el mismo que muestra su nombre (ver ThreatRanked). */
    @Override
    public ThreatLevel getThreatRank() {
        return ThreatLevel.CALAMITY;
    }
}
