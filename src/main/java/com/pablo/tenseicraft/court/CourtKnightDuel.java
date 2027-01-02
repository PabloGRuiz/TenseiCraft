package com.pablo.tenseicraft.court;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.entities.CourtMageEntity;
import com.pablo.tenseicraft.entities.ErikaEntity;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.guild.GuildScaling;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.quests.PlayerQuestData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Segunda prueba de la Corte: un duelo no letal. Mientras Erika siga siendo Caballera Inferior lo toma ella
 * (ganar o perder aprueba); si ya ascendió o no está cerca, lo toma un caballero mágico de rango C al que hay que vencer.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class CourtKnightDuel {

    /** Marca del caballero de la prueba: rival legítimo, no vale reputación ni se guarda con el mundo. */
    public static final String TAG_KNIGHT = "tenseicraft_court_duel_knight";

    // Los mismos números que Erika de rango C
    private static final double KNIGHT_HEALTH = 320.0D;
    private static final double KNIGHT_DAMAGE = 9.0D;
    private static final double KNIGHT_ARMOR = 8.0D;

    private static final double ERIKA_SEARCH_RADIUS = 64.0D;
    private static final int PREPARE_TICKS = 60;
    private static final int TIMEOUT_TICKS = 20 * 60 * 5;
    private static final double MAX_DISTANCE = 40.0D;

    private static final class Duel {
        final CourtMageEntity knight;
        final ServerBossEvent bar = new ServerBossEvent(Component.translatable("tenseicraft.court.knight_duel.bar"),
                BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.NOTCHED_10);
        int ticks;

        Duel(CourtMageEntity knight) {
            this.knight = knight;
        }
    }

    private static final Map<UUID, Duel> DUELS = new HashMap<>();

    private CourtKnightDuel() {}

    /** Acepta la prueba si hace falta y empieza el duelo. Devuelve la clave de error, o null si ya comenzó. */
    @Nullable
    public static String start(ServerPlayer player) {
        if (DUELS.containsKey(player.getUUID()) || ErikaDuelManager.isDueling(player)) {
            return "tenseicraft.dialogue.elder_wizard.duel_busy";
        }
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (quests.acceptQuest(CourtProgress.Q_KNIGHT_DUEL)) {
            quests.setPinnedQuestId(CourtProgress.Q_KNIGHT_DUEL);
            ModNetworking.sendQuestToast(player, "tenseicraft.quest.court_knight_duel.title", "0/1", false);
            ModNetworking.syncQuestsToPlayer(player);
        }
        ServerLevel level = player.serverLevel();
        BlockPos spot = findSpot(level, player);
        if (spot == null) return "tenseicraft.dialogue.elder_wizard.duel_no_space";

        ErikaEntity erika = findInferiorErika(level, player);
        if (erika != null) {
            arrive(level, spot);
            erika.teleportTo(spot.getX() + 0.5D, spot.getY(), spot.getZ() + 0.5D);
            erika.beginChallenge(player, CourtProgress.DuelKind.COURT);
            return null;
        }
        return startKnight(level, player, spot) ? null : "tenseicraft.dialogue.elder_wizard.duel_no_space";
    }

    @Nullable
    private static ErikaEntity findInferiorErika(ServerLevel level, ServerPlayer player) {
        if (ErikaWorldData.get(level).getStage() > ErikaWorldData.STAGE_INFERIOR) return null;
        List<ErikaEntity> found = level.getEntitiesOfClass(ErikaEntity.class,
                player.getBoundingBox().inflate(ERIKA_SEARCH_RADIUS),
                e -> e.isAlive() && e.getState() == ErikaEntity.STATE_IDLE && !e.isRecruitedCompanion() && !e.isDowned());
        return found.isEmpty() ? null : found.get(0);
    }

    private static boolean startKnight(ServerLevel level, ServerPlayer player, BlockPos spot) {
        CourtMageEntity knight = ModEntities.COURT_MAGE.get().create(level);
        if (knight == null) return false;
        knight.moveTo(spot.getX() + 0.5D, spot.getY(), spot.getZ() + 0.5D, player.getYRot() + 180.0F, 0.0F);
        knight.finalizeSpawn(level, level.getCurrentDifficultyAt(spot), MobSpawnType.EVENT, null);
        knight.addTag(TAG_KNIGHT);
        knight.setPersistenceRequired();
        knight.setCustomName(Component.translatable("tenseicraft.court.knight_duel.name").withStyle(ChatFormatting.AQUA));
        GuildScaling.setTrueMaxHealth(knight, KNIGHT_HEALTH);
        GuildScaling.setTrueAttackDamage(knight, KNIGHT_DAMAGE);
        knight.setSpellDamage((float) KNIGHT_DAMAGE);
        var armor = knight.getAttribute(Attributes.ARMOR);
        if (armor != null) armor.setBaseValue(KNIGHT_ARMOR);
        ThreatLevel.fixThreat(knight, ThreatLevel.C);
        knight.setHealth(knight.getMaxHealth());
        knight.setNoAi(true);

        Duel duel = new Duel(knight);
        DUELS.put(player.getUUID(), duel);
        if (!level.addFreshEntity(knight)) {
            DUELS.remove(player.getUUID());
            return false;
        }
        arrive(level, spot);
        duel.bar.addPlayer(player);
        player.sendSystemMessage(Component.translatable("tenseicraft.court.knight_duel.challenge", player.getName()));
        return true;
    }

    private static void arrive(ServerLevel level, BlockPos spot) {
        level.sendParticles(ParticleTypes.ENCHANT, spot.getX() + 0.5D, spot.getY() + 1.2D, spot.getZ() + 0.5D, 60, 0.5, 0.8, 0.5, 0.4);
        level.playSound(null, spot, SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.NEUTRAL, 1.0F, 1.0F);
    }

    /** Un sitio a la vista del jugador, a pocos pasos, con suelo firme y aire para dos bloques. */
    @Nullable
    private static BlockPos findSpot(ServerLevel level, ServerPlayer player) {
        for (int distance = 6; distance >= 3; distance--) {
            for (int i = 0; i < 8; i++) {
                double angle = Math.toRadians(player.getYRot() + 90.0D + i * 45.0D);
                BlockPos base = BlockPos.containing(player.getX() + Math.cos(angle) * distance, player.getY(),
                        player.getZ() + Math.sin(angle) * distance);
                for (int dy = 1; dy >= -2; dy--) {
                    BlockPos pos = base.above(dy);
                    if (level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP)
                            && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                            && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()
                            && canSee(level, player, pos)) {
                        return pos;
                    }
                }
            }
        }
        return null;
    }

    private static boolean canSee(ServerLevel level, ServerPlayer player, BlockPos pos) {
        return level.clip(new net.minecraft.world.level.ClipContext(player.getEyePosition(),
                pos.getCenter().add(0.0D, 1.0D, 0.0D), net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, player)).getType()
                == net.minecraft.world.phys.HitResult.Type.MISS;
    }

    // ------------------------------------------------------------------ durante el duelo

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Duel duel = DUELS.get(player.getUUID());
        if (duel == null) return;
        CourtMageEntity knight = duel.knight;
        if (!player.isAlive() || knight.isRemoved() || knight.level() != player.level()
                || knight.distanceToSqr(player) > MAX_DISTANCE * MAX_DISTANCE || ++duel.ticks > TIMEOUT_TICKS) {
            end(player);
            player.sendSystemMessage(Component.translatable("tenseicraft.court.knight_duel.interrupted"));
            return;
        }
        duel.bar.setProgress(knight.getHealth() / Math.max(1.0F, knight.getMaxHealth()));
        if (duel.ticks == PREPARE_TICKS) {
            knight.setNoAi(false);
            player.sendSystemMessage(Component.translatable("tenseicraft.court.knight_duel.start"));
            player.playNotifySound(SoundEvents.EVOKER_PREPARE_ATTACK, SoundSource.HOSTILE, 1.0F, 1.2F);
        }
        if (duel.ticks >= PREPARE_TICKS && knight.getTarget() != player) knight.setTarget(player);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent.Pre event) {
        if (DUELS.isEmpty() || event.getEntity().level().isClientSide()) return;
        LivingEntity victim = event.getEntity();
        if (victim instanceof CourtMageEntity knight && knight.getTags().contains(TAG_KNIGHT)) {
            ServerPlayer rival = rivalOf(knight);
            if (rival == null) return;
            if (knight.isNoAi() || (event.getSource().getEntity() instanceof ServerPlayer other && other != rival)) {
                event.setNewDamage(0.0F);
            } else if (event.getNewDamage() >= knight.getHealth()) {
                event.setNewDamage(0.0F);
                finish(rival, true);
            }
        } else if (victim instanceof ServerPlayer player && DUELS.containsKey(player.getUUID())
                && event.getNewDamage() >= player.getHealth()) {
            event.setNewDamage(Math.max(0.0F, player.getHealth() - 1.0F));
            finish(player, false);
        }
    }

    @Nullable
    private static ServerPlayer rivalOf(CourtMageEntity knight) {
        for (Map.Entry<UUID, Duel> entry : DUELS.entrySet()) {
            if (entry.getValue().knight == knight) {
                return knight.level().getServer().getPlayerList().getPlayer(entry.getKey());
            }
        }
        return null;
    }

    private static void finish(ServerPlayer player, boolean won) {
        end(player);
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 160, 1));
        player.sendSystemMessage(Component.translatable(
                "tenseicraft.court.knight_duel." + (won ? "won" : "lost"), player.getName()));
        if (won) pass(player);
    }

    /** Prueba superada: toca volver con Rufus por el manto. */
    public static void pass(ServerPlayer player) {
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (!quests.isQuestActive(CourtProgress.Q_KNIGHT_DUEL)) return;
        quests.setProgress(CourtProgress.Q_KNIGHT_DUEL, 1);
        ModNetworking.sendQuestToast(player, "tenseicraft.quest.court_knight_duel.title", "1/1", true);
        player.sendSystemMessage(Component.translatable("tenseicraft.court.knight_duel.return_hint")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        ModNetworking.syncQuestsToPlayer(player);
    }

    private static void end(ServerPlayer player) {
        Duel duel = DUELS.remove(player.getUUID());
        if (duel == null) return;
        duel.bar.removeAllPlayers();
        if (!duel.knight.isRemoved()) {
            if (duel.knight.level() instanceof ServerLevel level) arrive(level, duel.knight.blockPosition());
            duel.knight.discard();
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) end(player);
    }

    /** Un caballero guardado a mitad de un duelo no sigue existiendo al volver a cargar el mundo. */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.loadedFromDisk() && event.getEntity().getTags().contains(TAG_KNIGHT)) {
            event.setCanceled(true);
        }
    }

    /** Partidas con la antigua caza del Mago Desertor a medias: pasan al duelo. Si ya lo vencieron, cobran el manto. */
    public static void migrate(ServerPlayer player) {
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (!quests.isQuestActive(CourtProgress.Q_ROGUE_HUNT) || quests.isCompleted(CourtProgress.Q_ROGUE_HUNT)) return;
        quests.failQuest(CourtProgress.Q_ROGUE_HUNT);
        if (quests.acceptQuest(CourtProgress.Q_KNIGHT_DUEL)) quests.setPinnedQuestId(CourtProgress.Q_KNIGHT_DUEL);
        ModNetworking.sendQuestToast(player, "tenseicraft.quest.court_knight_duel.title", "0/1", false);
        ModNetworking.syncQuestsToPlayer(player);
    }
}
