package com.pablo.tenseicraft.entities;

import com.pablo.tenseicraft.court.CourtProgress;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.FactionType;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.magic.GrimoireElementHelper;
import com.pablo.tenseicraft.network.OpenNpcDialoguePayload;
import com.pablo.tenseicraft.quests.PlayerQuestData;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Hechicero Anciano (Torre del Mago / Hechiceros de la Corte).
 * Temporalmente aparece en las aldeas hasta construir la Torre del Mago.
 * Entrega el Grimorio Personal invocable con [X] al alcanzar el Rango D.
 */
public class ElderWizardNpcEntity extends PathfinderMob {

    private final Map<UUID, Integer> affinityMap = new HashMap<>();

    public ElderWizardNpcEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 80.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.24D)
                .add(Attributes.ATTACK_DAMAGE, 6.0D)
                .add(Attributes.ARMOR, 8.0D);
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    public int getAffinity(Player player) {
        if (player == null) return 0;
        return affinityMap.getOrDefault(player.getUUID(), 0);
    }

    public void addAffinity(Player player, int amount) {
        if (player == null) return;
        int current = getAffinity(player);
        int next = Math.max(0, Math.min(100, current + amount));
        affinityMap.put(player.getUUID(), next);
    }

    @Override
    protected void registerGoals() {
        // Quieto al hablarle, saludo al acercarte y puesto de trabajo
        com.pablo.tenseicraft.entities.ai.NpcSocial.install(this, this.goalSelector);
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new OpenDoorGoal(this, true));
        this.goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, 0.5D));
        this.goalSelector.addGoal(4, new RandomLookAroundGoal(this));
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType spawnType, @Nullable SpawnGroupData spawnGroupData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, spawnType, spawnGroupData);
        this.setCustomName(Component.translatable("tenseicraft.npc.elder_wizard.custom_name"));
        this.setCustomNameVisible(true);
        this.setPersistenceRequired();
        return data;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }

        if (!this.level().isClientSide() && player instanceof ServerPlayer serverPlayer) {
            PlayerRpgData data = serverPlayer.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data == null) {
                return InteractionResult.SUCCESS;
            }

            AdventurerRank rank = data.getRank();
            boolean hasGrimoire = data.hasCourtGrimoire();
            PlayerQuestData questData = serverPlayer.getData(ModAttachments.PLAYER_QUEST_DATA);
            migrateCourtProgress(serverPlayer, data, questData);
            boolean outcast = data.isAntiMagicMage();
            boolean trialActive = questData != null && (outcast
                    ? (questData.isQuestActive("court_outcast_trial") || questData.isQuestActive("court_outcast_grimoire"))
                    : questData.isQuestActive("court_magic_initiation"));
            boolean trialCompleted = questData != null && (outcast
                    ? ((questData.isCompleted("court_outcast_trial") || questData.isQuestClaimed("court_outcast_trial"))
                        && (questData.isCompleted("court_outcast_grimoire") || questData.isQuestClaimed("court_outcast_grimoire")))
                    : (questData.isCompleted("court_magic_initiation") || questData.isQuestClaimed("court_magic_initiation")));

            if (data.getFactionStanding(FactionType.COURT_MAGES) > 0 && !data.hasManaZoneUnlocked()) {
                GrimoireElementHelper.grantManaZone(serverPlayer, data);
            }
            String dialogue;
            // Cap. 1 · Acto 3: preguntar por el Abismo (paso 2) tiene prioridad sobre la conversación normal
            String abyssLine = com.pablo.tenseicraft.story.MainStoryEvents.onAskAboutAbyss(serverPlayer,
                    FactionType.COURT_MAGES);

            if (abyssLine != null) {
                dialogue = abyssLine;
            } else if (hasGrimoire) {
                boolean mantleAwarded = data.isCourtMantleAwarded();
                String courtLine = courtStoryLine(data, questData);
                if (courtLine != null) {
                    dialogue = Component.translatable(courtLine, player.getName(),
                            questData != null ? questData.getProgress(CourtProgress.Q_FIRST_MISSIONS) : 0,
                            CourtProgress.CONTRACTS_FOR_ASCENSION, CourtProgress.RIVAL_DUEL_RANK.getName()).getString();
                } else if (!mantleAwarded) {
                    boolean rogueActive = questData != null && questData.isQuestActive("court_rogue_mage_hunt");
                    boolean rogueDone = questData != null && (questData.isCompleted("court_rogue_mage_hunt") || questData.isQuestClaimed("court_rogue_mage_hunt"));
                    if (rogueDone) {
                        dialogue = Component.translatable("tenseicraft.npc.elder_wizard.dialogue.rogue_ready", player.getName()).getString();
                    } else if (rogueActive) {
                        dialogue = Component.translatable("tenseicraft.npc.elder_wizard.dialogue.rogue_progress", player.getName()).getString();
                    } else {
                        dialogue = Component.translatable("tenseicraft.npc.elder_wizard.dialogue.rogue_intro", player.getName()).getString();
                    }
                } else {
                    dialogue = data.isGrimoireRankCSpellClaimed()
                            ? Component.translatable("tenseicraft.npc.elder_wizard.dialogue.rank_c", player.getName()).getString()
                            : Component.translatable("tenseicraft.npc.elder_wizard.dialogue.has_grimoire", player.getName()).getString();
                }
            } else if (rank.getIndex() >= AdventurerRank.D.getIndex()) {
                boolean specialDone = questData != null && (questData.isCompleted(CourtProgress.Q_ERIKA_SPECIAL_TRIAL)
                        || questData.isQuestClaimed(CourtProgress.Q_ERIKA_SPECIAL_TRIAL));
                if (specialDone) {
                    dialogue = Component.translatable("tenseicraft.npc.elder_wizard.dialogue.special_passed", player.getName()).getString();
                } else if (questData != null && questData.isQuestActive(CourtProgress.Q_ERIKA_SPECIAL_TRIAL)) {
                    dialogue = Component.translatable("tenseicraft.npc.elder_wizard.dialogue.special_trial", player.getName()).getString();
                } else if (outcast && questData != null && questData.isQuestActive(CourtProgress.Q_ERIKA_TRIAL)) {
                    dialogue = Component.translatable("tenseicraft.npc.elder_wizard.dialogue.rejected", player.getName()).getString();
                } else if (trialCompleted) {
                    dialogue = Component.translatable("tenseicraft.npc.elder_wizard.dialogue.trial_passed", player.getName()).getString();
                } else if (trialActive) {
                    dialogue = Component.translatable("tenseicraft.npc.elder_wizard.dialogue.trial_in_progress", player.getName()).getString();
                } else if (com.pablo.tenseicraft.magic.SpecialGrimoireHelper.hasSpecialGrimoire(serverPlayer)) {
                    // Llega con un grimorio propio que no salió de esta torre: el Anciano se sorprende
                    dialogue = Component.translatable("tenseicraft.npc.elder_wizard.dialogue.special_noticed", player.getName()).getString();
                } else {
                    dialogue = Component.translatable("tenseicraft.npc.elder_wizard.dialogue.awaken", rank.getName(), player.getName()).getString();
                }
            } else {
                dialogue = Component.translatable("tenseicraft.npc.elder_wizard.dialogue.locked").getString();
            }

            this.level().playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.NEUTRAL, 0.65F, 1.15F);

            PacketDistributor.sendToPlayer(serverPlayer, new OpenNpcDialoguePayload(
                    this.getId(),
                    Component.translatable("entity.tenseicraft.elder_wizard").getString(),
                    "elder_wizard",
                    0,
                    rank.getIndex(),
                    getAffinity(player),
                    false,
                    false,
                    0L,
                    false,
                    0,
                    hasGrimoire,
                    0,
                    false,
                    0,
                    false,
                    dialogue
            ));
        }
        return InteractionResult.sidedSuccess(this.level().isClientSide());
    }

    /** Línea del Hechicero para las etapas nuevas de la trama de la Corte, o null si no aplica. */
    @org.jetbrains.annotations.Nullable
    private static String courtStoryLine(PlayerRpgData data, @org.jetbrains.annotations.Nullable PlayerQuestData qd) {
        if (qd == null) return null;
        if (CourtProgress.antiMagicMantleReady(data, qd)) {
            return "tenseicraft.npc.elder_wizard.dialogue.erika_trial_done";
        }
        if (!data.isCourtMantleAwarded()) return null;
        if (qd.isQuestActive(CourtProgress.Q_FIRST_MISSIONS)) {
            return qd.isCompleted(CourtProgress.Q_FIRST_MISSIONS)
                    ? "tenseicraft.npc.elder_wizard.dialogue.ascend_ready"
                    : "tenseicraft.npc.elder_wizard.dialogue.first_missions";
        }
        if (qd.isQuestActive(CourtProgress.Q_ERIKA_REMATCH)) {
            return "tenseicraft.npc.elder_wizard.dialogue.rematch_pending";
        }
        if (qd.isQuestActive(CourtProgress.Q_ECLIPSE_INVASION)) {
            return "tenseicraft.npc.elder_wizard.dialogue.eclipse_fighting";
        }
        if (qd.isQuestActive(CourtProgress.Q_ECLIPSE_LETTER)) {
            return "tenseicraft.npc.elder_wizard.dialogue.eclipse_letter_pending";
        }
        if (CourtProgress.eclipseReady(data, qd) && !CourtProgress.eclipseDone(qd)) {
            return "tenseicraft.npc.elder_wizard.dialogue.eclipse_news";
        }
        return null;
    }

    /** Partidas anteriores a la nueva trama: se reencauzan sin perder lo logrado. */
    private static void migrateCourtProgress(ServerPlayer player, PlayerRpgData data,
                                             @org.jetbrains.annotations.Nullable PlayerQuestData qd) {
        if (qd == null) return;
        boolean changed = false;
        // "Los Excluidos" a medias y sin grimoire: ahora es el duelo con Erika el que despierta la Antimagia
        if (data.isAntiMagicMage() && !data.hasCourtGrimoire()
                && (qd.isQuestActive(CourtProgress.Q_LEGACY_OUTCAST_TRIAL) || qd.isQuestActive(CourtProgress.Q_LEGACY_OUTCAST_GRIMOIRE))) {
            qd.failQuest(CourtProgress.Q_LEGACY_OUTCAST_TRIAL);
            qd.failQuest(CourtProgress.Q_LEGACY_OUTCAST_GRIMOIRE);
            if (qd.acceptQuest(CourtProgress.Q_ERIKA_TRIAL)) qd.setPinnedQuestId(CourtProgress.Q_ERIKA_TRIAL);
            changed = true;
        }
        // Caballeros que ya tenían el manto: empiezan sus primeras misiones
        if (data.isCourtMantleAwarded() && !qd.isQuestActive(CourtProgress.Q_FIRST_MISSIONS)
                && !qd.isQuestClaimed(CourtProgress.Q_FIRST_MISSIONS)) {
            changed |= qd.acceptQuest(CourtProgress.Q_FIRST_MISSIONS);
        }
        if (changed) ModNetworking.syncQuestsToPlayer(player);
    }
}
