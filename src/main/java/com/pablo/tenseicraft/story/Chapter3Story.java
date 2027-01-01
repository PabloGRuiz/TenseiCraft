package com.pablo.tenseicraft.story;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.advancements.ModAdvancements;
import com.pablo.tenseicraft.aureon.AureonInvasionManager;
import com.pablo.tenseicraft.aureon.SuperTrialManager;
import com.pablo.tenseicraft.data.GreekGod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.divine.AstralDialogue;
import com.pablo.tenseicraft.divine.DivineTrialManager;
import com.pablo.tenseicraft.economy.TencEconomyHelper;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.quests.PlayerQuestData;
import com.pablo.tenseicraft.quests.Quest;
import com.pablo.tenseicraft.quests.QuestRegistry;
import com.pablo.tenseicraft.world.altair.AltairCity;
import com.pablo.tenseicraft.world.altair.PolarisCity;
import com.pablo.tenseicraft.world.dimension.ModDimensions;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Capítulo 3: el Sacro Imperio de Aureon.
 * <ol>
 *     <li><b>Acto 1</b>: la defensa de Altair y la derrota ante Diego ({@link AureonInvasionManager}).</li>
 *     <li><b>Acto 2</b>: el rey convoca a quienes defendieron la ciudad (Polaris) y el dios patrón habla por última vez
 *     en mucho tiempo, al dormir o rezar.</li>
 *     <li><b>Acto 3</b>: la prueba contra el reflejo de Diego ({@link SuperTrialManager}), donde despierta la Forma
 *     Super, y el rey pone nombre a un rango que no existe.</li>
 * </ol>
 * En mundos sin Altair la batalla es en Vega; sin Polaris, Jake lee las cartas del rey.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class Chapter3Story {

    public static final String ALTAIR_ID = "story_ch3_act1_altair";
    public static final String COMMANDER_ID = "story_ch3_act1_commander";
    public static final String CAPITAL_ID = "story_ch3_act2_capital";
    public static final String LIMIT_ID = "story_ch3_act2_limit";
    public static final String TRIAL_ID = "story_ch3_act3_trial";
    public static final String RANK_S_ID = "story_ch3_act3_rank_s";
    private static final List<String> ALL = List.of(ALTAIR_ID, COMMANDER_ID, CAPITAL_ID, LIMIT_ID, TRIAL_ID, RANK_S_ID);

    /** Jake (0→1) y la audiencia con el rey (1→2). */
    public static final int CAPITAL_STEPS = 2;
    public static final long KING_TENC_REWARD = 3000L;

    private static final String NPC_JAKE = "world_traveler";
    private static final String NPC_KING = "king_nova";
    /** Distancia a la plaza a la que empieza la batalla. */
    private static final double ARRIVAL_RADIUS = 80.0D;

    /** Sin Altair la batalla es en Vega, donde ya está el jugador: se le da un margen para prepararse. */
    private static final String TAG_VEGA_ATTACK_AT = "TenseiCh3VegaAttackAt";
    private static final int VEGA_ATTACK_DELAY = 5 * 60 * 20;

    /** Jugadores que acaban de dormir y deben soñar con su dios en cuanto estén despiertos del todo. */
    private static final Map<UUID, Long> DREAMING = new ConcurrentHashMap<>();

    private static final String S = "tenseicraft.story.ch3.";

    private Chapter3Story() {}

    // =====================================================================
    // Avance
    // =====================================================================

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if ((player.tickCount + player.getId()) % 20 != 3) return;
        PlayerQuestData quests = quests(player);
        if (quests == null || !quests.isQuestClaimed(Chapter2Story.KINGS_CALL_ID)) return;
        sync(player, quests);

        boolean altair = quests.isQuestActive(ALTAIR_ID);
        if ((altair || quests.isQuestActive(COMMANDER_ID)) && !AureonInvasionManager.isRunning()
                && player.serverLevel().getGameTime() >= player.getPersistentData().getLong(TAG_VEGA_ATTACK_AT)
                && player.isAlive() && player.level() == player.server.overworld()
                && player.distanceToSqr(Vec3.atCenterOf(AureonInvasionManager.battleCenter(player.serverLevel())))
                <= ARRIVAL_RADIUS * ARRIVAL_RADIUS) {
            AureonInvasionManager.tryStart(player, !altair);
        }

        // En un servidor la noche no salta hasta que duermen todos: basta con dormir profundamente
        if (player.isSleepingLongEnough() && awaitsGod(quests)) player.stopSleepInBed(false, true);
        Long dream = DREAMING.get(player.getUUID());
        if (dream != null && !player.isSleeping() && player.serverLevel().getGameTime() >= dream) {
            DREAMING.remove(player.getUUID());
            meetGod(player);
        }
    }

    @SubscribeEvent
    public static void onWakeUp(PlayerWakeUpEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isSleepingLongEnough()) return;
        PlayerQuestData quests = quests(player);
        if (quests != null && awaitsGod(quests)) {
            DREAMING.put(player.getUUID(), player.serverLevel().getGameTime() + 10L);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        DREAMING.remove(event.getEntity().getUUID());
    }

    /** Da la misión que toque: cubre partidas que ya habían cerrado el Capítulo 2 y cualquier paso perdido. */
    private static void sync(ServerPlayer player, PlayerQuestData quests) {
        String previous = null;
        for (String id : ALL) {
            if (quests.isQuestActive(id)) return;
            if (!quests.isQuestClaimed(id)) {
                if (!start(player, quests, id)) return;
                if (previous == null) showChapterTitle(player, "start", ChatFormatting.GOLD);
                ModNetworking.syncQuestsToPlayer(player);
                return;
            }
            previous = id;
        }
    }

    private static boolean start(ServerPlayer player, PlayerQuestData quests, String id) {
        boolean given = MainStoryEvents.startQuest(player, quests, id, Component.translatable(objectiveKey(player, id)));
        if (given) setTarget(player, quests, id);
        if (given && id.equals(ALTAIR_ID) && AltairCity.getCenter(player.serverLevel()) == null) {
            player.getPersistentData().putLong(TAG_VEGA_ATTACK_AT, player.serverLevel().getGameTime() + VEGA_ATTACK_DELAY);
        }
        return given;
    }

    /** En mundos sin Altair o Polaris el objetivo se cumple en Vega o con Jake. */
    private static String objectiveKey(ServerPlayer player, String id) {
        boolean vega = switch (id) {
            case ALTAIR_ID, COMMANDER_ID -> AltairCity.getCenter(player.serverLevel()) == null;
            case RANK_S_ID -> PolarisCity.getCenter(player.serverLevel()) == null;
            default -> false;
        };
        return "tenseicraft.quest." + id + ".objective" + (vega ? "_vega" : "");
    }

    private static void setTarget(ServerPlayer player, PlayerQuestData quests, String id) {
        BlockPos pos = switch (id) {
            case ALTAIR_ID, COMMANDER_ID -> AureonInvasionManager.battleCenter(player.serverLevel());
            case RANK_S_ID -> PolarisCity.getKingThroneRoomPos(player.serverLevel());
            default -> null;
        };
        if (pos != null) quests.setQuestTargetPos(id, pos);
    }

    private static boolean complete(ServerPlayer player, PlayerQuestData quests, String id) {
        if (!quests.isQuestActive(id)) return false;
        Quest q = QuestRegistry.getQuest(id);
        if (q == null) return false;
        quests.setProgress(id, q.targetCount());
        quests.clearQuestTargetPos(id);
        if (!quests.completeMainQuestAuto(id, player)) return false;
        ModNetworking.sendQuestToast(player, q.titleKey(), q.targetCount() + "/" + q.targetCount(), true);
        return true;
    }

    /** Cierra {@code done}, entrega {@code next} y sincroniza. */
    private static boolean advance(ServerPlayer player, String done, @Nullable String next) {
        PlayerQuestData quests = quests(player);
        if (quests == null || !complete(player, quests, done)) return false;
        if (next != null) start(player, quests, next);
        ModNetworking.syncQuestsToPlayer(player);
        ModNetworking.syncToPlayer(player);
        return true;
    }

    @Nullable
    private static PlayerQuestData quests(ServerPlayer player) {
        return player.getData(ModAttachments.PLAYER_QUEST_DATA);
    }

    private static void showChapterTitle(ServerPlayer player, String which, ChatFormatting color) {
        player.connection.send(new ClientboundSetTitlesAnimationPacket(20, 100, 30));
        player.connection.send(new ClientboundSetTitleTextPacket(
                Component.translatable(S + which + ".title").withStyle(color, ChatFormatting.BOLD)));
        player.connection.send(new ClientboundSetSubtitleTextPacket(
                Component.translatable(S + which + ".subtitle").withStyle(ChatFormatting.YELLOW)));
        player.sendSystemMessage(Component.translatable(S + which + ".chat").withStyle(color, ChatFormatting.ITALIC));
        player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.8F, 0.8F);
    }

    // =====================================================================
    // Acto 1: la batalla (lo llama AureonInvasionManager)
    // =====================================================================

    public static void onWavesCleared(ServerPlayer player) {
        advance(player, ALTAIR_ID, COMMANDER_ID);
    }

    /** La derrota hace avanzar la historia antes de que empiece la cinemática conjunta. */
    public static void onDefeatedByDiego(ServerPlayer player) {
        onWavesCleared(player);
        advance(player, COMMANDER_ID, CAPITAL_ID);
    }

    /** Jake ya dio el mensaje del rey en la cinemática: queda ir a Polaris. Sin Polaris falta leer la carta con él. */
    public static void onBriefedByJake(ServerPlayer player) {
        PlayerQuestData quests = quests(player);
        if (quests == null || !quests.isQuestActive(CAPITAL_ID) || quests.getProgress(CAPITAL_ID) >= 1
                || PolarisCity.getCenter(player.serverLevel()) == null) return;
        quests.setProgress(CAPITAL_ID, 1);
        quests.setQuestTargetPos(CAPITAL_ID, PolarisCity.getKingThroneRoomPos(player.serverLevel()));
        ModNetworking.syncQuestsToPlayer(player);
    }

    /**
     * Conversación con preguntas: la entrada ({@code intro}), una opción por cada tema aún no preguntado y una última
     * opción ({@code accept}) que lleva al cierre ({@code end}). Cada respuesta tiene dos páginas.
     */
    private static StoryConversation.Node askNode(String base, int introPages, int endPages, List<String> topics, Set<String> asked,
                                                  java.util.function.Function<Set<String>, StoryConversation.Node> self, Object... args) {
        List<Component> pages = asked.isEmpty()
                ? StoryConversation.pages(base + "intro", introPages, args)
                : List.of(Component.translatable(base + "more"));
        List<StoryConversation.Option> options = new ArrayList<>();
        for (String topic : topics) {
            if (asked.contains(topic)) continue;
            options.add(new StoryConversation.Option(Component.translatable(base + "ask_" + topic), () -> {
                Set<String> next = new HashSet<>(asked);
                next.add(topic);
                StoryConversation.Node back = self.apply(next);
                List<Component> answer = new ArrayList<>(StoryConversation.pages(base + topic, 2));
                answer.addAll(back.pages());
                return new StoryConversation.Node(answer, back.options());
            }));
        }
        options.add(new StoryConversation.Option(Component.translatable(base + "accept"),
                () -> StoryConversation.Node.of(StoryConversation.pages(base + "end", endPages, args))));
        return new StoryConversation.Node(pages, options);
    }

    // =====================================================================
    // Jake
    // =====================================================================

    /** Abre la escena pendiente con Jake y devuelve true, o false si no hay ninguna. */
    static boolean tryOpenJakeCinematic(ServerPlayer player) {
        PlayerQuestData quests = quests(player);
        if (quests == null) return false;
        boolean polaris = PolarisCity.getCenter(player.serverLevel()) != null;
        if (quests.isQuestActive(CAPITAL_ID) && quests.getProgress(CAPITAL_ID) < 1) {
            quests.setProgress(CAPITAL_ID, 1);
            if (polaris) quests.setQuestTargetPos(CAPITAL_ID, PolarisCity.getKingThroneRoomPos(player.serverLevel()));
            ModNetworking.syncQuestsToPlayer(player);
            StoryConversation.play(player, NPC_JAKE, StoryConversation.Node.of(
                    StoryConversation.pages(S + "jake." + (polaris ? "summons" : "letter"), 4, player.getName())), p -> {
                if (!polaris) finishAudience(p);
            });
            return true;
        }
        if (polaris) return false;
        if (quests.isQuestActive(CAPITAL_ID)) {
            finishAudience(player);
            return false;
        }
        if (quests.isQuestActive(RANK_S_ID)) {
            StoryConversation.play(player, NPC_JAKE, StoryConversation.Node.of(
                    StoryConversation.pages(S + "jake.letter_s", 4, player.getName())), Chapter3Story::finishChapter);
            return true;
        }
        return false;
    }

    /** Lo que dice Jake en su diálogo normal durante el Capítulo 3, o null. */
    @Nullable
    static String jakeLine(ServerPlayer player) {
        PlayerQuestData quests = quests(player);
        if (quests == null) return null;
        if (quests.isQuestActive(ALTAIR_ID) || quests.isQuestActive(COMMANDER_ID)) {
            return S + "jake.reminder_altair" + (AltairCity.getCenter(player.serverLevel()) == null ? "_vega" : "");
        }
        if (quests.isQuestActive(CAPITAL_ID) || quests.isQuestActive(RANK_S_ID)) return S + "jake.reminder_king";
        if (awaitsGod(quests)) return S + "jake.reminder_god";
        return null;
    }

    // =====================================================================
    // El rey
    // =====================================================================

    public static void onTalkToKing(ServerPlayer player) {
        PlayerQuestData quests = quests(player);
        if (quests == null || AstralDialogue.isWaiting(player)) return;
        if (quests.isQuestActive(CAPITAL_ID)) {
            StoryConversation.play(player, NPC_KING, kingNode(player, Set.of()), Chapter3Story::finishAudience);
        } else if (quests.isQuestActive(RANK_S_ID)) {
            StoryConversation.play(player, NPC_KING, rankSNode(player, Set.of()), Chapter3Story::finishChapter);
        } else {
            String line = quests.isQuestClaimed(RANK_S_ID) ? "after" : quests.isQuestClaimed(CAPITAL_ID) ? "waiting" : "stranger";
            StoryConversation.play(player, NPC_KING, StoryConversation.Node.of(
                    List.of(Component.translatable(S + "king.idle." + line, player.getName()))), p -> { });
        }
    }

    private static StoryConversation.Node kingNode(ServerPlayer player, Set<String> asked) {
        return askNode(S + "king.", 4, 3, List.of("relic", "aureon"), asked, next -> kingNode(player, next), player.getName());
    }

    private static StoryConversation.Node rankSNode(ServerPlayer player, Set<String> asked) {
        return askNode(S + "king_s.", 4, 4, List.of("super"), asked, next -> rankSNode(player, next), player.getName());
    }

    /** La recompensa va al cerrar la misión: saltarse la escena no la pierde ni la repite. */
    private static void finishAudience(ServerPlayer player) {
        if (!advance(player, CAPITAL_ID, LIMIT_ID)) return;
        TencEconomyHelper.deposit(player, KING_TENC_REWARD);
        player.sendSystemMessage(Component.translatable(S + "king.reward", KING_TENC_REWARD).withStyle(ChatFormatting.GOLD));
        ModAdvancements.award(player, ModAdvancements.SHIELD_OF_ALTAIR);
        ModNetworking.syncToPlayer(player);
    }

    private static void finishChapter(ServerPlayer player) {
        if (!advance(player, RANK_S_ID, null)) return;
        ModAdvancements.award(player, ModAdvancements.RANK_S);
        showChapterTitle(player, "end", ChatFormatting.GOLD);
        player.server.getPlayerList().broadcastSystemMessage(
                Component.translatable(S + "end.broadcast", player.getDisplayName()).withStyle(ChatFormatting.GOLD), false);
    }

    // =====================================================================
    // El dios patrón y la prueba
    // =====================================================================

    private static boolean awaitsGod(PlayerQuestData quests) {
        return quests.isQuestActive(LIMIT_ID) || quests.isQuestActive(TRIAL_ID);
    }

    /** Rezar en cualquier altar también llama al dios. Devuelve true si la oración ya quedó atendida. */
    public static boolean onPray(ServerPlayer player) {
        PlayerQuestData quests = quests(player);
        return quests != null && awaitsGod(quests) && meetGod(player);
    }

    private static boolean meetGod(ServerPlayer player) {
        PlayerQuestData quests = quests(player);
        if (quests == null || !player.isAlive() || AstralDialogue.isWaiting(player) || AureonInvasionManager.isRunning()
                || ModDimensions.isAstral(player.level()) || DivineTrialManager.isInTrial(player.getUUID())) return false;
        GreekGod god = player.getData(ModAttachments.PLAYER_RPG_DATA).getPatronGod();
        if (god == null) god = GreekGod.ZEUS; // sin patrón elegido: responde el padre de los dioses
        GreekGod speaker = god;
        if (advance(player, LIMIT_ID, TRIAL_ID)) {
            AstralDialogue.open(player, speaker, StoryConversation.pages(S + "god.talk", 6, player.getName()),
                    p -> startTrial(p, speaker));
            return true;
        }
        if (!quests.isQuestActive(TRIAL_ID)) return false;
        startTrial(player, speaker);
        return true;
    }

    private static void startTrial(ServerPlayer player, GreekGod god) {
        if (!SuperTrialManager.start(player, god)) {
            player.sendSystemMessage(Component.translatable(S + "trial.busy").withStyle(ChatFormatting.GRAY));
        }
    }

    public static void onTrialWon(ServerPlayer player) {
        advance(player, TRIAL_ID, RANK_S_ID);
    }

    // =====================================================================
    // Comandos de prueba
    // =====================================================================

    /** Deja al jugador justo al principio del Capítulo 3, o en la misión indicada. */
    public static void testJumpTo(ServerPlayer player, String questId) {
        PlayerQuestData quests = quests(player);
        if (quests == null) return;
        quests.failQuest(Chapter2Story.KINGS_CALL_ID);
        quests.markClaimed(Chapter2Story.KINGS_CALL_ID);
        for (String id : ALL) quests.forget(id);
        for (String id : ALL) {
            if (id.equals(questId)) break;
            quests.markClaimed(id);
        }
        sync(player, quests);
        ModNetworking.syncQuestsToPlayer(player);
    }
}
