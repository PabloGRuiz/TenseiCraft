package com.pablo.tenseicraft.court;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.court.CourtProgress.DuelKind;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.entities.ErikaEntity;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.network.NpcDialogueActionPayload;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import com.pablo.tenseicraft.quests.PlayerQuestData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Duelos con Erika: la hace cortarle el paso a quien tiene un duelo pendiente, impide que nadie muera en ellos
 * (quien caería queda a 1 de vida) y aplica el resultado en la trama de la Corte.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class ErikaDuelManager {

    /** Distancia a la que Erika se fija en un jugador con un duelo pendiente. */
    private static final double ENCOUNTER_RADIUS = 9.0D;

    private static final Set<UUID> DUELING = new HashSet<>();

    private ErikaDuelManager() {
    }

    public static void markDueling(Player player, boolean dueling) {
        if (dueling) DUELING.add(player.getUUID());
        else DUELING.remove(player.getUUID());
    }

    public static boolean isDueling(Player player) {
        return DUELING.contains(player.getUUID());
    }

    @Nullable
    private static ErikaEntity findDuelingErika(ServerPlayer player) {
        if (!isDueling(player)) return null;
        List<ErikaEntity> found = player.serverLevel().getEntitiesOfClass(ErikaEntity.class,
                player.getBoundingBox().inflate(64.0D), e -> e.isDuelingWith(player));
        if (found.isEmpty()) {
            // El duelo quedó huérfano (Erika descargada o eliminada)
            markDueling(player, false);
            return null;
        }
        return found.get(0);
    }

    // =========================================================================
    // Encuentros
    // =========================================================================

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        ServerLevel overworld = event.getServer().overworld();
        if (overworld == null || overworld.getGameTime() % 10L != 0L) return;
        for (ErikaEntity erika : overworld.getEntities(ModEntities.ERIKA.get(), ErikaEntity::canChallengeNow)) {
            for (ServerPlayer player : overworld.getEntitiesOfClass(ServerPlayer.class,
                    erika.getBoundingBox().inflate(ENCOUNTER_RADIUS), p -> p.isAlive() && !p.isSpectator() && !p.isCreative())) {
                if (isDueling(player) || !erika.hasLineOfSight(player)) continue;
                DuelKind kind = CourtProgress.pendingDuel(player.getData(ModAttachments.PLAYER_RPG_DATA),
                        player.getData(ModAttachments.PLAYER_QUEST_DATA));
                if (kind != DuelKind.NONE) {
                    erika.beginChallenge(player, kind);
                    break;
                }
            }
        }
    }

    // =========================================================================
    // Nadie muere en un duelo
    // =========================================================================

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent.Pre event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;
        if (victim instanceof ErikaEntity erika) {
            if (erika.isInAwakeningCinematic()) {
                event.setNewDamage(0.0F);
            } else if (erika.getState() == ErikaEntity.STATE_FIGHT && event.getNewDamage() >= erika.getHealth()) {
                event.setNewDamage(Math.max(0.0F, erika.getHealth() - 1.0F));
                ServerPlayer rival = rivalOf(erika);
                if (rival != null && erika.shouldAwaken(rival)) {
                    erika.startAwakening(rival.serverLevel(), rival);
                } else {
                    erika.finishDuel(true);
                }
            }
        } else if (victim instanceof ServerPlayer player && isDueling(player)) {
            ErikaEntity erika = findDuelingErika(player);
            if (erika != null && erika.isInAwakeningCinematic()) {
                event.setNewDamage(0.0F); // nada interrumpe la escena
            } else if (erika != null && event.getNewDamage() >= player.getHealth()) {
                event.setNewDamage(Math.max(0.0F, player.getHealth() - 1.0F));
                if (erika.getState() == ErikaEntity.STATE_FIGHT && erika.shouldAwaken(player)) {
                    erika.startAwakening(player.serverLevel(), player);
                } else if (erika.getState() == ErikaEntity.STATE_FIGHT) {
                    erika.finishDuel(false);
                } else {
                    erika.cancelDuel(true);
                }
            }
        }
    }

    /** Red de seguridad por si otra fuente remata a alguno de los dos. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;
        if (victim instanceof ErikaEntity erika && erika.isDueling()) {
            event.setCanceled(true);
            erika.setHealth(1.0F);
            if (!erika.isInAwakeningCinematic()) erika.finishDuel(true);
        } else if (victim instanceof ServerPlayer player && isDueling(player)) {
            ErikaEntity erika = findDuelingErika(player);
            if (erika != null) {
                event.setCanceled(true);
                player.setHealth(1.0F);
                if (erika.isInAwakeningCinematic()) return;
                if (erika.getState() == ErikaEntity.STATE_FIGHT) erika.finishDuel(false);
                else erika.cancelDuel(true);
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ErikaEntity erika = findDuelingErika(player);
            if (erika != null) erika.cancelDuel(false);
            markDueling(player, false);
        }
    }

    @Nullable
    private static ServerPlayer rivalOf(ErikaEntity erika) {
        if (!(erika.level() instanceof ServerLevel sl)) return null;
        Entity e = sl.getEntity(erika.getDuelTargetEntityId());
        return e instanceof ServerPlayer sp ? sp : null;
    }

    // =========================================================================
    // Despertar antimagia
    // =========================================================================

    /** Fin de la cinemática: Erika habla en la caja de diálogo (como los dioses) y luego se retira. */
    public static void openAwakeningDialogue(ServerPlayer player, ErikaEntity erika) {
        String name = player.getName().getString();
        List<Component> pages = List.of(
                Component.translatable("tenseicraft.erika.awaken.page1"),
                Component.translatable("tenseicraft.erika.awaken.page2", name),
                Component.translatable("tenseicraft.erika.awaken.page3"),
                Component.translatable("tenseicraft.erika.awaken.page4"));
        com.pablo.tenseicraft.divine.AstralDialogue.openNpc(player, "erika", pages, p -> erika.finishAwakening());
    }

    /** El jugador recupera el control: la prueba queda cumplida y el demonio del grimorio habla. */
    public static void onAwakeningFinished(ServerPlayer player, ErikaEntity erika) {
        PlayerRpgData rpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
        PlayerQuestData qd = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (rpg == null || qd == null) return;
        if (qd.isQuestActive(CourtProgress.Q_ERIKA_TRIAL)) {
            qd.setProgress(CourtProgress.Q_ERIKA_TRIAL, 1);
            ModNetworking.sendQuestToast(player, "tenseicraft.quest.court_erika_trial.title", "1/1", true);
        }
        if (rpg.isAntiMagicMage() && !rpg.hasCourtGrimoire()) {
            NpcDialogueActionPayload.grantAntiMagicGrimoire(player, rpg, null, false);
        }
        com.pablo.tenseicraft.magic.GrimoireDemon.introducePact(player);
        player.sendSystemMessage(Component.translatable("tenseicraft.erika.entry.return_hint")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        ModNetworking.syncQuestsToPlayer(player);
        ModNetworking.syncToPlayer(player);
    }

    // =========================================================================
    // Resultado
    // =========================================================================

    public static void onDuelFinished(ServerPlayer player, ErikaEntity erika, DuelKind kind, boolean playerWon) {
        PlayerRpgData rpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
        PlayerQuestData qd = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (rpg == null || qd == null) return;
        ServerLevel sl = player.serverLevel();
        String result = playerWon ? "won" : "lost";

        switch (kind) {
            case ENTRY -> {
                if (!rpg.isAntiMagicMage() && rpg.hasSpecialGrimoire()) {
                    // Portador de un grimorio especial: sin demonio ni despertar, solo cuenta ganarle con su magia
                    player.sendSystemMessage(Component.translatable("tenseicraft.erika.entry.special_" + result,
                            player.getName()));
                    if (playerWon && qd.isQuestActive(CourtProgress.Q_ERIKA_SPECIAL_TRIAL)) {
                        qd.setProgress(CourtProgress.Q_ERIKA_SPECIAL_TRIAL, 1);
                        ModNetworking.sendQuestToast(player, "tenseicraft.quest.court_erika_special_trial.title", "1/1", true);
                        player.sendSystemMessage(Component.translatable("tenseicraft.erika.entry.special_return_hint")
                                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
                    } else if (!playerWon) {
                        player.sendSystemMessage(Component.translatable("tenseicraft.erika.entry.special_retry")
                                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
                    }
                    break;
                }
                player.sendSystemMessage(Component.translatable("tenseicraft.erika.entry." + result));
                // Al borde de la derrota (o de la victoria) su último hechizo se deshace en las manos del rechazado
                SpawnVfx3dPayload.sendSpellNullify(sl, player.getX(), player.getY() + 1.0, player.getZ(), 2.2F, 30);
                sl.playSound(null, player.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 0.5F, 1.6F);
                player.sendSystemMessage(Component.translatable("tenseicraft.erika.entry.awakening"));
                if (qd.isQuestActive(CourtProgress.Q_ERIKA_TRIAL)) {
                    qd.setProgress(CourtProgress.Q_ERIKA_TRIAL, 1);
                    ModNetworking.sendQuestToast(player, "tenseicraft.quest.court_erika_trial.title", "1/1", true);
                }
                if (rpg.isAntiMagicMage() && !rpg.hasCourtGrimoire()) {
                    NpcDialogueActionPayload.grantAntiMagicGrimoire(player, rpg, null);
                }
                player.sendSystemMessage(Component.translatable("tenseicraft.erika.entry.return_hint")
                        .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            }
            case COURT -> {
                player.sendSystemMessage(Component.translatable("tenseicraft.erika.court." + result, player.getName()));
                CourtKnightDuel.pass(player);
            }
            case ASCENSION -> {
                player.sendSystemMessage(Component.translatable("tenseicraft.erika.ascension." + result, player.getName()));
                ErikaWorldData world = ErikaWorldData.get(sl);
                if (world.raiseStage(ErikaWorldData.STAGE_INTERMEDIATE)) {
                    sl.getServer().getPlayerList().broadcastSystemMessage(
                            Component.translatable("tenseicraft.erika.stage_up.broadcast"), false);
                }
                if (qd.isQuestActive(CourtProgress.Q_ERIKA_REMATCH)) {
                    qd.setProgress(CourtProgress.Q_ERIKA_REMATCH, 1);
                    qd.claimReward(CourtProgress.Q_ERIKA_REMATCH, player);
                }
                player.sendSystemMessage(Component.translatable("tenseicraft.erika.ascension.ally"));
            }
            default -> {
            }
        }
        ModNetworking.syncQuestsToPlayer(player);
        ModNetworking.syncToPlayer(player);
    }

    /** Lo que dice Erika cuando le hablas sin un duelo pendiente. */
    public static Component idleLine(ServerPlayer player, @Nullable PlayerRpgData rpg, @Nullable PlayerQuestData qd) {
        if (!CourtProgress.erikaNotices(rpg, qd)) {
            return Component.translatable("tenseicraft.erika.idle.ignore").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC);
        }
        int pick = player.getRandom().nextInt(3) + 1;
        if (CourtProgress.isErikaAlly(qd)) {
            return Component.translatable("tenseicraft.erika.idle.ally." + pick, player.getName());
        }
        if (qd != null && qd.isQuestActive(CourtProgress.Q_ERIKA_REMATCH)) {
            // Ya ascendió, pero aún no tiene el Rango B que Erika exige para batirse en serio
            return Component.translatable("tenseicraft.erika.idle.rematch_rank", player.getName(),
                    CourtProgress.RIVAL_DUEL_RANK.getName());
        }
        if (rpg != null && rpg.isNobleMage()) {
            return Component.translatable("tenseicraft.erika.idle.noble." + pick, player.getName());
        }
        return Component.translatable("tenseicraft.erika.idle.commoner." + pick, player.getName());
    }

    /** Solo para pruebas: cualquier Erika cargada reta ya al jugador. */
    public static boolean forceChallenge(ServerPlayer player, DuelKind kind) {
        List<ErikaEntity> found = player.serverLevel().getEntitiesOfClass(ErikaEntity.class,
                player.getBoundingBox().inflate(48.0D), Entity::isAlive);
        if (found.isEmpty() || found.get(0).isDueling()) return false;
        found.get(0).beginChallenge(player, kind);
        return true;
    }
}
