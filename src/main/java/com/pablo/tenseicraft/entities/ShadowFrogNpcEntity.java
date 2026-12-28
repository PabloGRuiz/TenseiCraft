package com.pablo.tenseicraft.entities;

import com.pablo.tenseicraft.data.ExtraElement;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import net.minecraft.sounds.SoundSource;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.data.ThreatRanked;
import com.pablo.tenseicraft.network.OpenNpcDialoguePayload;
import com.pablo.tenseicraft.quests.PlayerQuestData;
import com.pablo.tenseicraft.quests.Quest;
import com.pablo.tenseicraft.quests.QuestRegistry;
import com.pablo.tenseicraft.quests.ShadowFrogQuests;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;

/**
 * Ranita Errante: pequeña rana parlante que vaga por toda Ciudad Vega (nunca se queda en un punto fijo).
 * Reparte la cadena de encargos del Polvo del Vacío y el reto de su sombra gigante (ver {@link ShadowFrogQuests}).
 * Los jugadores no pueden herirla; si un monstruo la mata, vuelve a aparecer en la ciudad al poco tiempo
 * ({@code ShadowFrogNpcSpawner}).
 */
public class ShadowFrogNpcEntity extends PathfinderMob implements ThreatRanked {

    /** Estados para el indicador sobre la cabeza / mapa ({@link #getQuestStageFor}). */
    public static final int STAGE_NONE = 0;
    public static final int STAGE_AVAILABLE = 1;
    public static final int STAGE_TURN_IN = 2;

    /** Radio por el que pasea alrededor del centro de Vega (dentro de la muralla). */
    public static final int WANDER_RADIUS = 105;

    @Nullable
    private BlockPos cityCenter;
    private int interactCooldown = 0;

    public ShadowFrogNpcEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        this.setCustomName(Component.translatable("entity.tenseicraft.shadow_frog_npc"));
        this.setCustomNameVisible(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 30.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.24D)
                .add(Attributes.FOLLOW_RANGE, 24.0D);
    }

    // =====================================================================
    // Contrato para marcadores (NpcExclamationRenderer, mapa, minimapa)
    // =====================================================================

    /**
     * 0 = nada que hacer, 1 = encargo nuevo disponible, 2 = encargo cumplido, listo para entregar.
     * Funciona en cliente: el progreso del polvo se refleja desde el inventario en el servidor.
     */
    public static int getQuestStageFor(@Nullable PlayerRpgData data, @Nullable PlayerQuestData questData) {
        if (questData == null) return STAGE_NONE;
        if (ShadowFrogQuests.chapterIndex(questData) >= ShadowFrogQuests.CHAIN.size()) return STAGE_NONE;
        if (ShadowFrogQuests.isCurrentReady(questData)) return STAGE_TURN_IN;
        if (ShadowFrogQuests.isNextAvailable(questData)) return STAGE_AVAILABLE;
        return STAGE_NONE;
    }

    /** Variante con el jugador: mira el inventario directamente (sin esperar a la sincronización). */
    public static int getQuestStageFor(@Nullable Player player, @Nullable PlayerRpgData data, @Nullable PlayerQuestData questData) {
        if (questData == null) return STAGE_NONE;
        if (ShadowFrogQuests.chapterIndex(questData) >= ShadowFrogQuests.CHAIN.size()) return STAGE_NONE;
        if (ShadowFrogQuests.isCurrentReady(player, questData)) return STAGE_TURN_IN;
        if (ShadowFrogQuests.isNextAvailable(questData)) return STAGE_AVAILABLE;
        return STAGE_NONE;
    }

    public static boolean hasQuestAvailable(@Nullable PlayerRpgData data, @Nullable PlayerQuestData questData) {
        return getQuestStageFor(data, questData) == STAGE_AVAILABLE;
    }

    public static boolean isQuestReadyToTurnIn(@Nullable PlayerRpgData data, @Nullable PlayerQuestData questData) {
        return getQuestStageFor(data, questData) == STAGE_TURN_IN;
    }

    // =====================================================================
    // Comportamiento
    // =====================================================================

    public void setCityCenter(BlockPos center) {
        this.cityCenter = center.immutable();
        this.restrictTo(this.cityCenter, WANDER_RADIUS);
    }

    @Nullable
    public BlockPos getCityCenter() {
        return cityCenter;
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new PanicGoal(this, 1.5D));
        this.goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 6.0F, 0.6F));
        this.goalSelector.addGoal(4, new RoamCityGoal(this));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8D, 0.02F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (this.level().isClientSide()) return InteractionResult.SUCCESS;
        if (interactCooldown > 0 || !(player instanceof ServerPlayer sp)) return InteractionResult.CONSUME;
        interactCooldown = 10;
        this.getNavigation().stop();
        this.getLookControl().setLookAt(player, 30.0F, 30.0F);
        this.level().playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.FROG_AMBIENT, SoundSource.NEUTRAL, 0.9F, 1.35F);
        openDialogue(sp, null);
        return InteractionResult.CONSUME;
    }

    public void openDialogue(ServerPlayer sp, @Nullable String overrideDialogue) {
        PlayerQuestData q = sp.getData(ModAttachments.PLAYER_QUEST_DATA);
        PlayerRpgData d = sp.getData(ModAttachments.PLAYER_RPG_DATA);
        int idx = ShadowFrogQuests.chapterIndex(q);
        String dialogue = overrideDialogue;
        if (dialogue == null || dialogue.isEmpty()) {
            if (idx >= ShadowFrogQuests.CHAIN.size()) {
                dialogue = Component.translatable("tenseicraft.shadow_frog.idle." + sp.getRandom().nextInt(3)).getString();
            } else {
                String id = ShadowFrogQuests.CHAIN.get(idx);
                Quest quest = QuestRegistry.getQuest(id);
                if (q != null && !q.isQuestActive(id)) {
                    dialogue = Component.translatable("tenseicraft.shadow_frog.offer." + idx).getString();
                } else if (ShadowFrogQuests.Q_TRIAL.equals(id)) {
                    if (q != null && quest != null && q.getProgress(id) >= quest.targetCount()) {
                        dialogue = Component.translatable("tenseicraft.social.frog.trial_ready").getString();
                    } else {
                        BlockPos arena = q != null ? q.getQuestTargetPos(id) : null;
                        dialogue = arena != null
                                ? Component.translatable("tenseicraft.shadow_frog.trial_reminder", arena.getX(), arena.getZ()).getString()
                                : Component.translatable("tenseicraft.shadow_frog.offer." + idx).getString();
                    }
                } else {
                    int have = sp.getInventory().countItem(com.pablo.tenseicraft.items.ModItems.VOID_DUST.get());
                    int target = quest != null ? quest.targetCount() : 6;
                    if (have >= target) {
                        dialogue = Component.translatable("tenseicraft.social.frog.dust_ready", target).getString();
                    } else {
                        dialogue = Component.translatable("tenseicraft.shadow_frog.missing", target - have).getString();
                    }
                }
            }
        }
        int rankIdx = d != null ? d.getRank().getIndex() : 0;
        boolean hasShadow = d != null && d.hasExtraElement(ExtraElement.SHADOW);
        int stage = getQuestStageFor(d, q);
        PacketDistributor.sendToPlayer(sp, new OpenNpcDialoguePayload(
                this.getId(),
                this.getDisplayName().getString(),
                "shadow_frog",
                idx,
                rankIdx,
                0,
                false,
                false,
                0L,
                hasShadow,
                stage,
                false,
                0,
                false,
                0,
                false,
                dialogue
        ));
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (interactCooldown > 0) interactCooldown--;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        // Los jugadores (y sus invocaciones) no le hacen daño
        if (source.getEntity() instanceof Player) return false;
        if (source.getEntity() instanceof ShadowSummonEntity s && !s.isHostileShadow()) return false;
        return super.hurt(source, amount);
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.FROG_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.FROG_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.FROG_DEATH;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 240;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (cityCenter != null) tag.put("CityCenter", NbtUtils.writeBlockPos(cityCenter));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        NbtUtils.readBlockPos(tag, "CityCenter").ifPresent(this::setCityCenter);
    }

    @Override
    public ThreatLevel getThreatRank() {
        return ThreatLevel.F;
    }

    /** Cada 20-45 s elige otro barrio de la ciudad y camina hasta allí: así recorre toda Vega. */
    static final class RoamCityGoal extends Goal {
        private final ShadowFrogNpcEntity frog;
        private int waitTicks = 200;
        @Nullable
        private BlockPos dest;

        RoamCityGoal(ShadowFrogNpcEntity frog) {
            this.frog = frog;
            this.setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (frog.cityCenter == null || !(frog.level() instanceof ServerLevel sl)) return false;
            if (--waitTicks > 0) return false;
            waitTicks = 400 + frog.getRandom().nextInt(500);
            for (int attempt = 0; attempt < 10; attempt++) {
                double a = frog.getRandom().nextDouble() * Math.PI * 2.0D;
                double d = 12.0D + frog.getRandom().nextDouble() * (WANDER_RADIUS - 12.0D);
                int x = frog.cityCenter.getX() + (int) Math.round(Math.cos(a) * d);
                int z = frog.cityCenter.getZ() + (int) Math.round(Math.sin(a) * d);
                if (!sl.hasChunk(x >> 4, z >> 4)) continue;
                int y = sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                if (Math.abs(y - frog.cityCenter.getY()) > 6) continue; // calles, no tejados
                BlockPos target = new BlockPos(x, y, z);
                if (!sl.getBlockState(target.below()).getFluidState().isEmpty()) continue;
                if (frog.getNavigation().createPath(target, 1) != null) {
                    dest = target;
                    return true;
                }
            }
            return false;
        }

        @Override
        public void start() {
            if (dest != null) frog.getNavigation().moveTo(dest.getX() + 0.5D, dest.getY(), dest.getZ() + 0.5D, 0.9D);
        }

        @Override
        public boolean canContinueToUse() {
            return dest != null && !frog.getNavigation().isDone();
        }

        @Override
        public void stop() {
            dest = null;
        }
    }
}
