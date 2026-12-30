package com.pablo.tenseicraft.entities;

import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.events.QuestEvents;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.network.OpenNpcDialoguePayload;
import com.pablo.tenseicraft.network.SkillUnlockedPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Jake, el Viajero de Mundos: otro invocado que se quedó en Ciudad Vega para guiar a los recién llegados.
 * Actúa como guía inicial del jugador cerca de la entrada / spawn de la Capital Real
 * y servirá como dador de misiones principales futuras.
 */
public class WorldTravelerNpcEntity extends PathfinderMob {

    private final Map<UUID, Integer> affinityMap = new HashMap<>();
    @Nullable
    private BlockPos homePos = null;

    public WorldTravelerNpcEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 120.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.25D)
                .add(Attributes.ATTACK_DAMAGE, 8.0D)
                .add(Attributes.ARMOR, 10.0D);
    }

    public void setHomePos(@Nullable BlockPos pos) {
        this.homePos = pos != null ? pos.immutable() : null;
    }

    @Nullable
    public BlockPos getHomePos() {
        return this.homePos;
    }

    public int getAffinity(Player player) {
        if (player == null) return 0;
        return affinityMap.getOrDefault(player.getUUID(), 0);
    }

    public void addAffinity(Player player, int amount) {
        if (player == null) return;
        int current = getAffinity(player);
        affinityMap.put(player.getUUID(), Math.max(0, Math.min(100, current + amount)));
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    protected void registerGoals() {
        // Quieto al hablarle, saludo al acercarte y puesto de trabajo
        com.pablo.tenseicraft.entities.ai.NpcSocial.install(this, this.goalSelector);
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new OpenDoorGoal(this, true));
        this.goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, 10.0F));
        this.goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, 0.55D));
        this.goalSelector.addGoal(4, new RandomLookAroundGoal(this));
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!this.level().isClientSide() && this.tickCount == 1
                && (this.getCustomName() == null || "???".equals(this.getCustomName().getString()))) {
            applyJakeName();
        }
        if (!this.level().isClientSide() && this.homePos != null && this.tickCount % 60 == 0) {
            double distSq = this.distanceToSqr(homePos.getX() + 0.5D, homePos.getY(), homePos.getZ() + 0.5D);
            if (distSq > 196.0D) { // > 14 bloques de la entrada de la ciudad
                this.getNavigation().moveTo(homePos.getX() + 0.5D, homePos.getY(), homePos.getZ() + 0.5D, 0.85D);
            }
        }
    }

    /** Nombre traducible; también renombra a los Viajeros guardados como "???" en partidas anteriores. */
    private void applyJakeName() {
        this.setCustomName(Component.translatable("entity.tenseicraft.world_traveler")
                .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
        this.setCustomNameVisible(true);
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        MobSpawnType spawnType, @Nullable SpawnGroupData spawnGroupData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, spawnType, spawnGroupData);
        applyJakeName();
        this.setPersistenceRequired();
        if (this.homePos == null) {
            this.homePos = this.blockPosition().immutable();
        }
        return data;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (!this.level().isClientSide() && player instanceof ServerPlayer serverPlayer) {
            PlayerRpgData rpgData = serverPlayer.getData(ModAttachments.PLAYER_RPG_DATA);
            boolean firstMeeting = rpgData != null && (!rpgData.hasMetWorldTraveler() || !rpgData.hasSkill("enhanced_perception"));
            if (rpgData != null && firstMeeting) {
                rpgData.setHasMetWorldTraveler(true);
                boolean newlyUnlocked = !rpgData.hasSkill("enhanced_perception");
                if (newlyUnlocked) {
                    rpgData.unlockSkill("enhanced_perception");
                }
                ModNetworking.syncToPlayer(serverPlayer);
                QuestEvents.syncMainQuests(serverPlayer, true);

                if (newlyUnlocked) {
                    // Entregar suministros iniciales de bienvenida (set de herramientas de piedra + comida)
                    giveStarterItem(serverPlayer, new ItemStack(Items.STONE_SWORD));
                    giveStarterItem(serverPlayer, new ItemStack(Items.STONE_PICKAXE));
                    giveStarterItem(serverPlayer, new ItemStack(Items.STONE_AXE));
                    giveStarterItem(serverPlayer, new ItemStack(Items.BREAD, 8));
                    giveStarterItem(serverPlayer, new ItemStack(Items.COOKED_BEEF, 4));

                    // La Voz del Mundo lo anuncia (texto y voz); se dibuja encima del diálogo que se abre a continuación
                    com.pablo.tenseicraft.skills.WorldVoice.announce(serverPlayer, "habilidad_desbloqueada",
                            Component.translatable("tenseicraft.skilltree.voice_unlocked",
                                    Component.translatable("tenseicraft.skill.enhanced_perception.name")));
                    serverPlayer.serverLevel().sendParticles(ParticleTypes.END_ROD,
                            serverPlayer.getX(), serverPlayer.getY() + 1.1D, serverPlayer.getZ(),
                            28, 0.45D, 0.6D, 0.45D, 0.08D);
                    serverPlayer.sendSystemMessage(Component.translatable("tenseicraft.skill.enhanced_perception.unlocked_chat"));
                    serverPlayer.sendSystemMessage(Component.translatable("tenseicraft.world_traveler.starter_kit_given"));
                }
            }

            serverPlayer.serverLevel().playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 0.75F, 1.15F);

            // Nota extra (Castillo repetido): la misión ya se cobró, así que el diálogo no promete otra recompensa
            com.pablo.tenseicraft.quests.PlayerQuestData questData = serverPlayer.getData(ModAttachments.PLAYER_QUEST_DATA);
            boolean castleAlreadyDone = questData != null
                    && (questData.isQuestClaimed(com.pablo.tenseicraft.story.MainStoryEvents.ACT2_CASTLE_ID)
                        || questData.isCompleted(com.pablo.tenseicraft.story.MainStoryEvents.ACT2_CASTLE_ID));
            // Cap. 1 · Acto 1 (nivel 10): Jake te manda a buscar a Kaelen a Altair
            String kaelenLine = firstMeeting ? null
                    : com.pablo.tenseicraft.story.MainStoryEvents.onTalkToJakeAboutKaelen(serverPlayer);
            boolean deliveredCipher = !firstMeeting && kaelenLine == null
                    && com.pablo.tenseicraft.story.MainStoryEvents.onDeliverCultCipherToJake(serverPlayer);
            boolean startedCatacombsAct2 = !firstMeeting && !deliveredCipher
                    && com.pablo.tenseicraft.story.MainStoryEvents.onTalkToJakeAct2(serverPlayer);
            // Cap. 1 · Acto 3: Jake no sabe nada del Abismo y te manda con Alice o Rufus
            String abyssLine = (firstMeeting || kaelenLine != null || deliveredCipher || startedCatacombsAct2) ? null
                    : com.pablo.tenseicraft.story.MainStoryEvents.onTalkToJakeAct3(serverPlayer);

            // Cap. 2: los momentos importantes con Jake son mini cinemáticas con opciones
            if (!firstMeeting && kaelenLine == null && !deliveredCipher && !startedCatacombsAct2 && abyssLine == null
                    && com.pablo.tenseicraft.story.Chapter2Story.tryOpenJakeCinematic(serverPlayer)) {
                return InteractionResult.SUCCESS;
            }
            if (!firstMeeting && kaelenLine == null && !deliveredCipher && !startedCatacombsAct2 && abyssLine == null) {
                abyssLine = com.pablo.tenseicraft.story.Chapter2Story.jakeLine(serverPlayer);
            }

            if (deliveredCipher) {
                serverPlayer.serverLevel().playSound(null, this.getX(), this.getY(), this.getZ(),
                        SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.9F, 1.1F);
                serverPlayer.serverLevel().sendParticles(ParticleTypes.END_ROD,
                        this.getX(), this.getY() + 1.2, this.getZ(), 20, 0.4, 0.5, 0.4, 0.06);
            }

            String greeting = firstMeeting
                    ? "tenseicraft.dialogue.world_traveler.first_greeting"
                    : kaelenLine != null ? kaelenLine
                    : (deliveredCipher
                        ? (castleAlreadyDone
                            ? "tenseicraft.story.jake.cipher_delivered_repeat"
                            : "tenseicraft.story.jake.cipher_delivered")
                        : (startedCatacombsAct2
                            ? "tenseicraft.story.jake.catacombs_briefing"
                            : (abyssLine != null ? abyssLine : "tenseicraft.dialogue.world_traveler.greeting")));

            PacketDistributor.sendToPlayer(serverPlayer, new OpenNpcDialoguePayload(
                    this.getId(),
                    "Jake",
                    "world_traveler",
                    0,
                    com.pablo.tenseicraft.data.AdventurerRank.A.getIndex(),
                    getAffinity(serverPlayer),
                    false,
                    false,
                    0L,
                    false,
                    0,
                    false,
                    0,
                    false,
                    0,
                    false,
                    greeting
            ));
        }
        return InteractionResult.sidedSuccess(this.level().isClientSide());
    }

    private static void giveStarterItem(ServerPlayer player, ItemStack stack) {
        if (!player.addItem(stack)) {
            player.drop(stack, false);
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (this.homePos != null) {
            tag.putInt("HomeX", this.homePos.getX());
            tag.putInt("HomeY", this.homePos.getY());
            tag.putInt("HomeZ", this.homePos.getZ());
        }
        CompoundTag affTag = new CompoundTag();
        for (Map.Entry<UUID, Integer> entry : affinityMap.entrySet()) {
            affTag.putInt(entry.getKey().toString(), entry.getValue());
        }
        tag.put("Affinities", affTag);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("HomeX") && tag.contains("HomeY") && tag.contains("HomeZ")) {
            this.homePos = new BlockPos(tag.getInt("HomeX"), tag.getInt("HomeY"), tag.getInt("HomeZ"));
        }
        if (tag.contains("Affinities", CompoundTag.TAG_COMPOUND)) {
            CompoundTag affTag = tag.getCompound("Affinities");
            for (String key : affTag.getAllKeys()) {
                try {
                    affinityMap.put(UUID.fromString(key), affTag.getInt(key));
                } catch (Exception ignored) {}
            }
        }
    }
}
