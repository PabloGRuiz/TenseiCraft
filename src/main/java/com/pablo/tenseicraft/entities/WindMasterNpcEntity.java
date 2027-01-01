package com.pablo.tenseicraft.entities;

import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.network.OpenNpcDialoguePayload;
import com.pablo.tenseicraft.network.SyncRpgDataPayload;
import com.pablo.tenseicraft.party.PartyManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Kaelen, Maestro del Viento (NPC amistoso y compañero de historia de Rango C).
 * - Enseña Dash tras vencerlo en duelo y ofrece revanchas.
 * - Tiene afinidad (0..100), charla diaria cada 15 min y regalos personalizados.
 * - A partir de 50 de afinidad puede acompañarte en tu grupo; si cae en combate queda
 *   en el suelo a 1 HP (pierde 50% de afinidad) y debes agacharte 10 s para reanimarlo.
 */
public class WindMasterNpcEntity extends PathfinderMob implements StoryCompanion {

    private static final EntityDataAccessor<Boolean> DATA_DOWNED =
            SynchedEntityData.defineId(WindMasterNpcEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_REVIVE_TICKS =
            SynchedEntityData.defineId(WindMasterNpcEntity.class, EntityDataSerializers.INT);

    private int despawnDelay = 0;

    // Afinidad y compañero de historia
    private final Map<UUID, Integer> affinityMap = new HashMap<>();
    private final Map<UUID, Long> lastChatTickMap = new HashMap<>();
    @Nullable
    private UUID companionOwnerUuid;
    private int downedCount = 0;
    private int multiplayerTicksRemaining = RECRUIT_MULTIPLAYER_TICKS;
    private int windAttackCooldown = 0;
    private int windGustCooldown = 0;

    public WindMasterNpcEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_DOWNED, false);
        builder.define(DATA_REVIVE_TICKS, 0);
    }

    public void setDespawnDelay(int delay) {
        this.despawnDelay = delay;
    }

    public int getDespawnDelay() {
        return this.despawnDelay;
    }

    // =========================================================================
    // StoryCompanion
    // =========================================================================

    @Override
    public int getAffinity(Player player) {
        return player == null ? 0 : affinityMap.getOrDefault(player.getUUID(), 0);
    }

    @Override
    public void addAffinity(Player player, int delta) {
        if (player == null) return;
        // Kaelen solo permite subir afinidad una vez que aprendiste el Dash tras vencerlo
        if (delta > 0) {
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data == null || !data.hasSkill("agility_dash")) {
                return;
            }
        }
        int cur = affinityMap.getOrDefault(player.getUUID(), 0);
        int next = Math.max(0, Math.min(100, cur + delta));
        affinityMap.put(player.getUUID(), next);
    }

    @Override
    public boolean canChatDaily(Player player) {
        if (player == null) return false;
        long now = this.level().getGameTime();
        long last = lastChatTickMap.getOrDefault(player.getUUID(), -CHAT_COOLDOWN_TICKS);
        return (now - last) >= CHAT_COOLDOWN_TICKS;
    }

    @Override
    public void recordChatDaily(Player player) {
        if (player != null) {
            lastChatTickMap.put(player.getUUID(), this.level().getGameTime());
        }
    }

    @Nullable
    @Override
    public UUID getCompanionOwnerUuid() {
        return companionOwnerUuid;
    }

    @Override
    public boolean isDowned() {
        return this.entityData.get(DATA_DOWNED);
    }

    @Override
    public void setDowned(boolean downed) {
        this.entityData.set(DATA_DOWNED, downed);
    }

    @Override
    public int getReviveProgressTicks() {
        return this.entityData.get(DATA_REVIVE_TICKS);
    }

    @Override
    public void setReviveProgressTicks(int ticks) {
        this.entityData.set(DATA_REVIVE_TICKS, Math.max(0, Math.min(REVIVE_DURATION_TICKS, ticks)));
    }

    @Override
    public int getDownedCount() {
        return this.downedCount;
    }

    @Override
    public void setDownedCount(int count) {
        this.downedCount = Math.max(0, count);
    }

    @Override
    public int getMultiplayerTicksRemaining() {
        return this.multiplayerTicksRemaining;
    }

    @Override
    public void setMultiplayerTicksRemaining(int ticks) {
        this.multiplayerTicksRemaining = Math.max(0, ticks);
    }

    @Override
    public AdventurerRank getStoryRank() {
        if (this.level() instanceof ServerLevel sl) {
            return com.pablo.tenseicraft.story.KaelenWorldData.get(sl).getKaelenRank();
        }
        return AdventurerRank.E;
    }

    @Override
    public boolean recruitCompanion(ServerPlayer player) {
        if (getAffinity(player) < RECRUIT_AFFINITY_THRESHOLD) return false;
        if (isRecruitedCompanion() && !isRecruitedBy(player)) return false;
        if (!isRecruitedBy(player) && !PartyManager.hasRoomForCompanion(player, false)) return false;

        this.companionOwnerUuid = player.getUUID();
        this.despawnDelay = 0; // Nunca despawnea mientras acompaña al jugador
        this.downedCount = 0;
        this.multiplayerTicksRemaining = RECRUIT_MULTIPLAYER_TICKS;
        this.setPersistenceRequired();
        this.setDowned(false);
        this.setReviveProgressTicks(0);
        double hp = (getStoryRank().getIndex() >= AdventurerRank.C.getIndex()) ? 160.0D : 110.0D;
        if (this.getAttribute(Attributes.MAX_HEALTH) != null) {
            this.getAttribute(Attributes.MAX_HEALTH).setBaseValue(hp);
            this.setHealth(this.getMaxHealth());
        }
        PartyManager.addCompanion(player, this, false);
        return true;
    }

    @Override
    public void dismissCompanion(@Nullable ServerPlayer player) {
        if (this.companionOwnerUuid != null && this.level().getServer() != null) {
            PartyManager.removeCompanion(this.getUUID(), this.level().getServer());
        }
        this.companionOwnerUuid = null;
        this.setTarget(null);
        this.setDowned(false);
        this.setReviveProgressTicks(0);
        this.setPose(Pose.STANDING);
    }

    @Override
    public void aiStep() {
        super.aiStep();

        if (this.level().isClientSide()) {
            if (isDowned()) {
                this.setPose(Pose.SLEEPING);
            }
            return;
        }

        if (isDowned()) {
            StoryCompanion.tickDownedRevive(this, this, this::setReviveProgressTicks, () -> this.setDowned(false));
            return;
        }

        if (isRecruitedCompanion()) {
            StoryCompanion.tickMultiplayerDuration(this, this);
            if (!isRecruitedCompanion()) return;
            StoryCompanion.tickCompanionFollowAndTarget(this, this);
            tickKaelenCompanionCombat();
            return;
        }

        if (this.despawnDelay > 0) {
            this.despawnDelay--;
            if (this.despawnDelay <= 0) {
                if (this.level() instanceof ServerLevel serverLevel) {
                    serverLevel.sendParticles(ParticleTypes.GUST, this.getX(), this.getY() + 1.0, this.getZ(), 25, 0.4, 0.5, 0.4, 0.1);
                    serverLevel.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 1.0, this.getZ(), 20, 0.3, 0.3, 0.3, 0.05);
                    serverLevel.playSound(null, this.blockPosition(), SoundEvents.WIND_CHARGE_BURST.value(), SoundSource.NEUTRAL, 1.0F, 1.4F);
                    for (Player p : serverLevel.players()) {
                        if (p.distanceToSqr(this) <= 1024.0) {
                            p.sendSystemMessage(Component.translatable("tenseicraft.npc.wind_master.departed"));
                        }
                    }
                }
                this.discard();
            }
        }
    }

    /** Combate ágil de viento cuando Kaelen acompaña al jugador (Rango C). */
    private void tickKaelenCompanionCombat() {
        if (!(this.level() instanceof ServerLevel sl)) return;
        if (windAttackCooldown > 0) windAttackCooldown--;
        if (windGustCooldown > 0) windGustCooldown--;

        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive() || PartyManager.isAllied(this, target)) return;

        this.getLookControl().setLookAt(target, 45.0F, 45.0F);
        double distSq = this.distanceToSqr(target);

        boolean isRankC = getStoryRank().getIndex() >= AdventurerRank.C.getIndex();
        float meleeDmg = isRankC ? 15.0F : 10.0F;
        float gustDmg = isRankC ? 12.0F : 8.0F;

        if (distSq <= 7.5D) {
            this.getNavigation().stop();
            if (windAttackCooldown <= 0) {
                this.swing(InteractionHand.MAIN_HAND);
                target.hurt(this.damageSources().mobAttack(this), meleeDmg);
                sl.sendParticles(ParticleTypes.SWEEP_ATTACK, target.getX(), target.getY() + 1.0, target.getZ(), 1, 0, 0, 0, 0);
                sl.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.NEUTRAL, 0.85F, 1.25F);
                windAttackCooldown = 14;
            }
        } else {
            if (this.tickCount % 6 == 0) {
                this.getNavigation().moveTo(target, 1.3D);
            }
            // Ráfaga de viento a media distancia
            if (distSq <= 100.0D && windGustCooldown <= 0 && this.hasLineOfSight(target)) {
                Vec3 dir = target.position().subtract(this.position()).normalize();
                target.hurt(this.damageSources().mobAttack(this), gustDmg);
                target.setDeltaMovement(target.getDeltaMovement().add(dir.x * 0.7, 0.35, dir.z * 0.7));
                target.hurtMarked = true;
                sl.sendParticles(ParticleTypes.GUST, target.getX(), target.getY() + 1.0, target.getZ(), 6, 0.3, 0.3, 0.3, 0.05);
                sl.playSound(null, target.blockPosition(), SoundEvents.WIND_CHARGE_BURST.value(), SoundSource.NEUTRAL, 0.8F, 1.3F);
                windGustCooldown = 70;
            }
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag compound) {
        super.addAdditionalSaveData(compound);
        compound.putInt("DespawnDelay", this.despawnDelay);
        compound.putBoolean("StoryDowned", isDowned());
        compound.putInt("StoryReviveTicks", getReviveProgressTicks());
        compound.putInt("StoryDownedCount", this.downedCount);
        compound.putInt("StoryMpTicks", this.multiplayerTicksRemaining);
        if (this.companionOwnerUuid != null) {
            compound.putUUID("StoryOwner", this.companionOwnerUuid);
        }
        CompoundTag affTag = new CompoundTag();
        affinityMap.forEach((k, v) -> affTag.putInt(k.toString(), v));
        compound.put("StoryAffinity", affTag);

        CompoundTag chatTag = new CompoundTag();
        lastChatTickMap.forEach((k, v) -> chatTag.putLong(k.toString(), v));
        compound.put("StoryChatTicks", chatTag);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag compound) {
        super.readAdditionalSaveData(compound);
        if (compound.contains("DespawnDelay")) {
            this.despawnDelay = compound.getInt("DespawnDelay");
        }
        setDowned(compound.getBoolean("StoryDowned"));
        setReviveProgressTicks(compound.getInt("StoryReviveTicks"));
        this.downedCount = compound.getInt("StoryDownedCount");
        this.multiplayerTicksRemaining = compound.contains("StoryMpTicks")
                ? compound.getInt("StoryMpTicks") : RECRUIT_MULTIPLAYER_TICKS;
        this.companionOwnerUuid = compound.hasUUID("StoryOwner") ? compound.getUUID("StoryOwner") : null;

        affinityMap.clear();
        if (compound.contains("StoryAffinity")) {
            CompoundTag affTag = compound.getCompound("StoryAffinity");
            for (String key : affTag.getAllKeys()) {
                try { affinityMap.put(UUID.fromString(key), affTag.getInt(key)); } catch (Exception ignored) {}
            }
        }
        lastChatTickMap.clear();
        if (compound.contains("StoryChatTicks")) {
            CompoundTag chatTag = compound.getCompound("StoryChatTicks");
            for (String key : chatTag.getAllKeys()) {
                try { lastChatTickMap.put(UUID.fromString(key), chatTag.getLong(key)); } catch (Exception ignored) {}
            }
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 120.0)
                .add(Attributes.ATTACK_DAMAGE, 11.0)
                .add(Attributes.ARMOR, 8.0)
                .add(Attributes.MOVEMENT_SPEED, 0.30);
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    protected void registerGoals() {
        com.pablo.tenseicraft.entities.ai.NpcSocial.install(this, this.goalSelector);
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new WaterAvoidingRandomStrollGoal(this, 0.8));
        this.goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(3, new RandomLookAroundGoal(this));
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.level().isClientSide()) {
            return super.hurt(source, amount);
        }
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurt(source, amount);
        }
        if (isDowned()) {
            return false; // Inmune mientras espera reanimación
        }
        if (isRecruitedCompanion()) {
            if (source.getEntity() != null && PartyManager.isAllied(this, source.getEntity())) {
                return false;
            }
            if (this.getHealth() - amount <= 1.0F) {
                StoryCompanion.enterDownedState(this, this, () -> setDowned(true));
                return false;
            }
            return super.hurt(source, amount);
        }
        if (source.getEntity() instanceof ServerPlayer player) {
            triggerRematch(player);
            return true;
        }
        return super.hurt(source, amount);
    }

    public void triggerRematch(ServerPlayer player) {
        if (isRecruitedCompanion()) {
            dismissCompanion(player);
        }
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        boolean hasDash = data != null && data.hasSkill("agility_dash");

        LightningBolt lightning = EntityType.LIGHTNING_BOLT.create(this.level());
        if (lightning != null) {
            lightning.moveTo(this.getX(), this.getY(), this.getZ());
            lightning.setVisualOnly(true);
            this.level().addFreshEntity(lightning);
        }

        this.level().playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, 1.0F, 1.0F);
        this.level().playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.2F, 1.2F);

        if (this.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, this.getX(), this.getY() + 1.0, this.getZ(), 1, 0, 0, 0, 0);
            sl.sendParticles(ParticleTypes.GUST, this.getX(), this.getY() + 1.0, this.getZ(), 20, 0.4, 0.5, 0.4, 0.1);
            sl.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 1.0, this.getZ(), 30, 0.4, 0.5, 0.4, 0.1);
        }

        if (hasDash) {
            player.sendSystemMessage(Component.translatable("tenseicraft.npc.wind_master.rematch_empowered").withStyle(ChatFormatting.RED));
        } else {
            player.sendSystemMessage(Component.translatable("tenseicraft.npc.wind_master.duel_started").withStyle(ChatFormatting.RED));
        }

        WindMasterBossEntity boss = ModEntities.WIND_MASTER.get().create(this.level());
        if (boss != null) {
            boss.moveTo(this.getX(), this.getY(), this.getZ(), this.getYRot(), this.getXRot());
            boss.setEmpowered(hasDash);
            boss.setTarget(player);
            this.level().addFreshEntity(boss);
        }

        this.discard();
    }

    public boolean teachDash(ServerPlayer serverPlayer) {
        PlayerRpgData data = serverPlayer.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || data.hasSkill("agility_dash")) return false;
        if (!serverPlayer.getPersistentData().getBoolean("DefeatedKaelenDuel")) return false;

        data.unlockSkill("agility_dash");
        serverPlayer.getPersistentData().remove("DefeatedKaelenDuel");
        PacketDistributor.sendToPlayer(serverPlayer, new SyncRpgDataPayload(data.serializeNBT(serverPlayer.registryAccess())));

        serverPlayer.serverLevel().playSound(null, serverPlayer.getX(), serverPlayer.getY(), serverPlayer.getZ(),
                SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.0F);
        serverPlayer.serverLevel().playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 1.2F);

        if (serverPlayer.serverLevel() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.GUST, serverPlayer.getX(), serverPlayer.getY() + 0.5, serverPlayer.getZ(), 15, 0.3, 0.3, 0.3, 0.1);
            sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, serverPlayer.getX(), serverPlayer.getY() + 1.0, serverPlayer.getZ(), 30, 0.4, 0.6, 0.4, 0.15);
        }

        serverPlayer.sendSystemMessage(Component.translatable("tenseicraft.npc.wind_master.skill_learned_1").withStyle(ChatFormatting.AQUA));
        serverPlayer.sendSystemMessage(Component.translatable("tenseicraft.npc.wind_master.skill_learned_2").withStyle(ChatFormatting.GRAY));
        serverPlayer.sendSystemMessage(Component.translatable("tenseicraft.npc.wind_master.skill_learned_3").withStyle(ChatFormatting.WHITE));
        return true;
    }

    public void openDialogue(ServerPlayer serverPlayer, @javax.annotation.Nullable String overrideDialogue) {
        PlayerRpgData data = serverPlayer.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null) return;

        boolean hasDash = data.hasSkill("agility_dash");
        boolean defeatedDuel = serverPlayer.getPersistentData().getBoolean("DefeatedKaelenDuel");

        if (hasDash && com.pablo.tenseicraft.skills.SkillTree.level(data, com.pablo.tenseicraft.skills.SkillNode.DASH) >= 2
                && com.pablo.tenseicraft.skills.SkillTree.unlock(serverPlayer, com.pablo.tenseicraft.skills.SkillNode.WIND_STEP)) {
            serverPlayer.sendSystemMessage(Component.translatable("tenseicraft.skilltree.npc.wind_step").withStyle(ChatFormatting.AQUA));
        }

        String dialogue = overrideDialogue;
        if (dialogue == null || dialogue.isEmpty()) {
            if (!hasDash && defeatedDuel) {
                dialogue = Component.translatable("tenseicraft.social.kaelen.dialogue.ready_dash").getString();
            } else if (!hasDash) {
                dialogue = Component.translatable("tenseicraft.npc.wind_master.challenge_prompt").getString();
            } else {
                dialogue = Component.translatable("tenseicraft.npc.wind_master.rematch_prompt").getString();
            }
        }

        PacketDistributor.sendToPlayer(serverPlayer, new OpenNpcDialoguePayload(
                this.getId(),
                "Kaelen",
                "wind_master",
                0,
                getStoryRank().getIndex(),
                getAffinity(serverPlayer),
                isRecruitedCompanion(),
                isRecruitedBy(serverPlayer),
                0L,
                hasDash,
                defeatedDuel ? 1 : 0,
                false,
                0,
                false,
                0,
                false,
                dialogue
        ));
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (isDowned()) {
            return InteractionResult.PASS;
        }

        if (!this.level().isClientSide() && player instanceof ServerPlayer serverPlayer) {
            PlayerRpgData data = serverPlayer.getData(ModAttachments.PLAYER_RPG_DATA);
            boolean canTalk = isRecruitedBy(serverPlayer)
                    || (data != null && (data.getRpgLevel() >= 10
                        || data.hasSkill("agility_dash")
                        || data.getRank().getIndex() >= AdventurerRank.E.getIndex()))
                    || serverPlayer.getPersistentData().getBoolean("DefeatedKaelenDuel");
            if (!canTalk) {
                serverPlayer.sendSystemMessage(Component.translatable("tenseicraft.story_companion.ignoring", "Kaelen")
                        .withStyle(ChatFormatting.GRAY));
                return InteractionResult.SUCCESS;
            }
            serverPlayer.serverLevel().playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 0.8F, 1.1F);
            openDialogue(serverPlayer, null);
            return InteractionResult.SUCCESS;
        }

        return InteractionResult.sidedSuccess(this.level().isClientSide());
    }
}
