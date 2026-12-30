package com.pablo.tenseicraft.story;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.entities.ColossalVoidbornEntity;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.network.OpenNpcDialoguePayload;
import com.pablo.tenseicraft.party.PartyManager;
import com.pablo.tenseicraft.quests.PlayerQuestData;
import com.pablo.tenseicraft.quests.Quest;
import com.pablo.tenseicraft.quests.QuestRegistry;
import com.pablo.tenseicraft.reforge.ItemLevel;
import com.pablo.tenseicraft.world.dimension.ModDimensions;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Capítulo 2 · Actos 2 y 3.
 * <ol>
 *     <li><b>Informe del ejército</b>: tras el primer Voidsteel, Jake cuenta (mini cinemática con opciones) que el
 *     ejército encontró al Coloso del Abismo, un rango Amenaza de 3000 de vida.</li>
 *     <li><b>Trascender el límite humano</b>: única meta, un nivel de objeto mayor a 100.</li>
 *     <li><b>El Coloso del Abismo</b>: aparece en la Zona Profunda del Abismo cuando llega quien tiene la misión.
 *     Derrotarlo cierra el Capítulo 2 y, en ese mundo, suelta a los Colosos en las invasiones del Vacío.</li>
 *     <li><b>El llamado del rey</b> (Acto 3): Jake avisa del ataque a Altair; el rey pide al Gremio sus mejores
 *     aventureros.</li>
 * </ol>
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class Chapter2Story {

    public static final String REPORT_ID = "story_ch2_act2_army_report";
    public static final String TRANSCEND_ID = "story_ch2_act2_transcend";
    public static final String COLOSSUS_ID = "story_ch2_act2_colossus";
    public static final String KINGS_CALL_ID = "story_ch2_act3_kings_call";

    /** "Mayor a 100". */
    public static final int TRANSCEND_ILVL = 101;
    /** Zona Profunda del Abismo (zona 3+): distancia al centro del Abismo. */
    public static final double COLOSSUS_MIN_DISTANCE = 1100.0D;
    private static final double COLOSSUS_SEARCH_RADIUS = 220.0D;
    private static final int COLOSSUS_RETRY_TICKS = 20 * 90;
    private static final String NPC_JAKE = "world_traveler";

    /** Tick en que mostrar el cierre del Capítulo 2 y dar el Acto 3. */
    private static final String TAG_CH2_END_AT = "TenseiStoryCh2EndAt";

    private static final Map<UUID, Long> LAST_SPAWN_TRY = new ConcurrentHashMap<>();

    private Chapter2Story() {}

    // =====================================================================
    // Avance de las misiones
    // =====================================================================

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        int phase = (player.tickCount + player.getId()) % 40;
        if (phase == 19) sync(player);
        if (phase == 29 && player.tickCount % 120 < 40) tickColossusSpawn(player);
        if (phase == 9) tickPendingChapterEnd(player);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST_SPAWN_TRY.remove(event.getEntity().getUUID());
    }

    /** Llamado al completar "Misterios del Abismo": Jake tiene noticias. */
    static void onAct1Completed(ServerPlayer player, PlayerQuestData quests) {
        MainStoryEvents.startQuest(player, quests, REPORT_ID,
                Component.translatable("tenseicraft.quest." + REPORT_ID + ".objective"));
    }

    /** Puesta al día (mundos existentes y misiones que dependen del estado real del jugador). */
    public static void sync(ServerPlayer player) {
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (quests == null || !quests.isQuestClaimed(MainStoryEvents.CH2_ACT1_ID)) return;
        boolean changed = false;

        if (!known(quests, REPORT_ID) && !known(quests, TRANSCEND_ID)) {
            changed |= MainStoryEvents.startQuest(player, quests, REPORT_ID,
                    Component.translatable("tenseicraft.quest." + REPORT_ID + ".objective"));
        }

        if (quests.isQuestActive(TRANSCEND_ID)) {
            int ilvl = ItemLevel.ofPlayer(player);
            int progress = Math.min(TRANSCEND_ILVL, ilvl);
            if (progress != quests.getProgress(TRANSCEND_ID)) {
                quests.setProgress(TRANSCEND_ID, progress);
                changed = true;
            }
            if (ilvl >= TRANSCEND_ILVL) {
                Quest q = QuestRegistry.getQuest(TRANSCEND_ID);
                if (quests.completeMainQuestAuto(TRANSCEND_ID, player) && q != null) {
                    ModNetworking.sendQuestToast(player, q.titleKey(), ilvl + "/" + TRANSCEND_ILVL, true);
                    player.connection.send(new ClientboundSetTitlesAnimationPacket(15, 70, 25));
                    player.connection.send(new ClientboundSetTitleTextPacket(Component.translatable(
                            "tenseicraft.story.ch2.transcend.title").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)));
                    player.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable(
                            "tenseicraft.story.ch2.transcend.subtitle", ilvl).withStyle(ChatFormatting.YELLOW)));
                    player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.7F, 0.9F);
                }
                changed = true;
            }
        }

        if (quests.isQuestClaimed(TRANSCEND_ID) && !known(quests, COLOSSUS_ID)) {
            if (MainStoryEvents.startQuest(player, quests, COLOSSUS_ID,
                    Component.translatable("tenseicraft.quest." + COLOSSUS_ID + ".objective"))) {
                player.sendSystemMessage(Component.translatable("tenseicraft.story.ch2.colossus.jake_letter",
                        player.getName()).withStyle(ChatFormatting.YELLOW, ChatFormatting.ITALIC));
                changed = true;
            }
        }

        if (quests.isQuestClaimed(COLOSSUS_ID) && !known(quests, KINGS_CALL_ID)
                && player.getPersistentData().getLong(TAG_CH2_END_AT) <= 0L) {
            changed |= MainStoryEvents.startQuest(player, quests, KINGS_CALL_ID,
                    Component.translatable("tenseicraft.quest." + KINGS_CALL_ID + ".objective"));
        }

        if (changed) ModNetworking.syncQuestsToPlayer(player);
    }

    private static boolean known(PlayerQuestData q, String id) {
        return q.isQuestActive(id) || q.isQuestClaimed(id);
    }

    // =====================================================================
    // Jake
    // =====================================================================

    /**
     * Si un momento importante de la historia está pendiente con Jake, abre su mini cinemática y devuelve true
     * (Jake no abre su diálogo normal).
     */
    public static boolean tryOpenJakeCinematic(ServerPlayer player) {
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (quests == null) return false;
        if (quests.isQuestActive(REPORT_ID)) {
            StoryConversation.play(player, NPC_JAKE, reportNode(player, new HashSet<>()), Chapter2Story::finishReport);
            return true;
        }
        if (quests.isQuestActive(KINGS_CALL_ID)) {
            StoryConversation.play(player, NPC_JAKE, kingsCallNode(player, false), Chapter2Story::finishKingsCall);
            return true;
        }
        return false;
    }

    /** Línea de Jake mientras dura el Acto 2 (para su diálogo normal), o null. */
    @Nullable
    public static String jakeLine(ServerPlayer player) {
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (quests == null) return null;
        if (quests.isQuestActive(TRANSCEND_ID)) {
            return OpenNpcDialoguePayload.encodeText("tenseicraft.story.jake.transcend_reminder",
                    String.valueOf(ItemLevel.ofPlayer(player)), String.valueOf(TRANSCEND_ILVL));
        }
        if (quests.isQuestActive(COLOSSUS_ID)) {
            return "tenseicraft.story.jake.colossus_reminder";
        }
        return null;
    }

    private static final String R = "tenseicraft.story.ch2.report.";

    private static StoryConversation.Node reportNode(ServerPlayer player, Set<String> asked) {
        List<Component> pages = asked.isEmpty()
                ? StoryConversation.pages(R + "intro", 3, player.getName())
                : List.of(Component.translatable(R + "more"));
        List<StoryConversation.Option> options = new ArrayList<>();
        if (!asked.contains("why")) {
            options.add(new StoryConversation.Option(Component.translatable(R + "ask_why"), () -> {
                Set<String> next = new HashSet<>(asked);
                next.add("why");
                return withFollowUp(StoryConversation.pages(R + "why", 2), reportNode(player, next));
            }));
        }
        if (!asked.contains("hazard")) {
            options.add(new StoryConversation.Option(Component.translatable(R + "ask_hazard"), () -> {
                Set<String> next = new HashSet<>(asked);
                next.add("hazard");
                return withFollowUp(StoryConversation.pages(R + "hazard", 2), reportNode(player, next));
            }));
        }
        options.add(new StoryConversation.Option(Component.translatable(R + "accept"),
                () -> StoryConversation.Node.of(StoryConversation.pages(R + "plan", 4))));
        return new StoryConversation.Node(pages, options);
    }

    /** Las páginas de la respuesta y, al final, otra vez las opciones que quedan. */
    private static StoryConversation.Node withFollowUp(List<Component> answer, StoryConversation.Node back) {
        List<Component> pages = new ArrayList<>(answer);
        pages.addAll(back.pages());
        return new StoryConversation.Node(pages, back.options());
    }

    private static void finishReport(ServerPlayer player) {
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (quests == null || !quests.isQuestActive(REPORT_ID)) return;
        quests.setProgress(REPORT_ID, 1);
        Quest q = QuestRegistry.getQuest(REPORT_ID);
        if (quests.completeMainQuestAuto(REPORT_ID, player) && q != null) {
            ModNetworking.sendQuestToast(player, q.titleKey(), "1/1", true);
        }
        if (MainStoryEvents.startQuest(player, quests, TRANSCEND_ID,
                Component.translatable("tenseicraft.quest." + TRANSCEND_ID + ".objective"))) {
            player.sendSystemMessage(Component.translatable("tenseicraft.story.ch2.transcend.hint")
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        }
        ModNetworking.syncQuestsToPlayer(player);
        sync(player);
    }

    private static final String K = "tenseicraft.story.ch2.kings_call.";

    private static StoryConversation.Node kingsCallNode(ServerPlayer player, boolean askedWho) {
        List<Component> pages = askedWho
                ? StoryConversation.pages(K + "who", 2)
                : StoryConversation.pages(K + "intro", 4, player.getName());
        List<StoryConversation.Option> options = new ArrayList<>();
        if (!askedWho) {
            options.add(new StoryConversation.Option(Component.translatable(K + "ask_who"),
                    () -> kingsCallNode(player, true)));
        }
        options.add(new StoryConversation.Option(Component.translatable(K + "accept"),
                () -> StoryConversation.Node.of(StoryConversation.pages(K + "end", 2))));
        return new StoryConversation.Node(pages, options);
    }

    private static void finishKingsCall(ServerPlayer player) {
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (quests == null || !quests.isQuestActive(KINGS_CALL_ID)) return;
        quests.setProgress(KINGS_CALL_ID, 1);
        Quest q = QuestRegistry.getQuest(KINGS_CALL_ID);
        if (quests.completeMainQuestAuto(KINGS_CALL_ID, player) && q != null) {
            ModNetworking.sendQuestToast(player, q.titleKey(), "1/1", true);
        }
        player.sendSystemMessage(Component.translatable("tenseicraft.story.ch2.kings_call.to_be_continued")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC));
        ModNetworking.syncQuestsToPlayer(player);
    }

    // =====================================================================
    // El Coloso del Abismo
    // =====================================================================

    private static void tickColossusSpawn(ServerPlayer player) {
        if (!ModDimensions.isAbyssRift(player.level()) || player.isSpectator() || !player.isAlive()) return;
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (quests == null || !quests.isQuestActive(COLOSSUS_ID)) return;
        if (Math.sqrt(player.getX() * player.getX() + player.getZ() * player.getZ()) < COLOSSUS_MIN_DISTANCE) return;
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        Long last = LAST_SPAWN_TRY.get(player.getUUID());
        if (last != null && now - last >= 0 && now - last < COLOSSUS_RETRY_TICKS) return;
        LAST_SPAWN_TRY.put(player.getUUID(), now);

        // Uno por zona: si ya hay un Coloso de la historia cerca (el de su grupo), no aparece otro
        if (!level.getEntitiesOfClass(ColossalVoidbornEntity.class,
                player.getBoundingBox().inflate(COLOSSUS_SEARCH_RADIUS),
                c -> c.isAlive() && c.isStoryBoss()).isEmpty()) return;

        BlockPos pos = findGround(level, player);
        if (pos == null) return;
        ColossalVoidbornEntity boss = ModEntities.COLOSSAL_VOIDBORN.get().create(level);
        if (boss == null) return;
        boss.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, player.getRandom().nextFloat() * 360.0F, 0.0F);
        boss.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.EVENT, null);
        boss.setStoryBoss();
        level.addFreshEntity(boss);
        boss.setTarget(player);

        for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, player.getBoundingBox().inflate(96.0D))) {
            p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 70, 20));
            p.connection.send(new ClientboundSetTitleTextPacket(Component.translatable(
                    "tenseicraft.story.ch2.colossus.title").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)));
            p.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable(
                    "tenseicraft.story.ch2.colossus.subtitle").withStyle(ChatFormatting.RED)));
            p.playNotifySound(SoundEvents.WARDEN_EMERGE, SoundSource.HOSTILE, 1.0F, 0.6F);
            p.playNotifySound(SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.0F, 0.5F);
        }
    }

    /** Suelo firme a 18-26 bloques del jugador, con hueco para un coloso. */
    @Nullable
    private static BlockPos findGround(ServerLevel level, Player player) {
        var rnd = player.getRandom();
        for (int attempt = 0; attempt < 12; attempt++) {
            double ang = rnd.nextDouble() * Math.PI * 2.0D;
            double dist = 18.0D + rnd.nextDouble() * 8.0D;
            int x = (int) Math.floor(player.getX() + Math.cos(ang) * dist);
            int z = (int) Math.floor(player.getZ() + Math.sin(ang) * dist);
            if (!level.isLoaded(new BlockPos(x, (int) player.getY(), z))) continue;
            int top = (int) player.getY() + 10;
            for (int y = top; y > player.getY() - 16; y--) {
                BlockPos ground = new BlockPos(x, y, z);
                if (!level.getBlockState(ground).isFaceSturdy(level, ground, Direction.UP)) continue;
                boolean clear = true;
                for (int h = 1; h <= 6 && clear; h++) {
                    clear = level.getBlockState(ground.above(h)).getCollisionShape(level, ground.above(h)).isEmpty();
                }
                if (clear) return ground.above();
                break;
            }
        }
        return null;
    }

    /** Lo llama el Coloso de la historia al morir: cierra el Capítulo 2 para quienes lo enfrentaron. */
    public static void onStoryColossusDefeated(ServerLevel level, ColossalVoidbornEntity boss, DamageSource source) {
        Set<ServerPlayer> credited = new HashSet<>();
        for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, boss.getBoundingBox().inflate(128.0D))) {
            credited.add(p);
        }
        if (source.getEntity() instanceof ServerPlayer killer) {
            credited.add(killer);
            for (ServerPlayer m : PartyManager.getOnlinePartyMembers(killer)) {
                if (m.level() == level && m.distanceToSqr(boss) <= 256.0D * 256.0D) credited.add(m);
            }
        }

        boolean first = MainStoryEvents.AbyssStoryData.get(level.getServer()).markColossusDefeated();
        if (first) {
            level.getServer().getPlayerList().broadcastSystemMessage(Component.translatable(
                    "tenseicraft.story.ch2.colossus.world_broadcast").withStyle(ChatFormatting.DARK_PURPLE), false);
        }

        long endAt = level.getGameTime() + 100;
        for (ServerPlayer p : credited) {
            PlayerQuestData quests = p.getData(ModAttachments.PLAYER_QUEST_DATA);
            if (quests == null || !quests.isQuestActive(COLOSSUS_ID)) continue;
            quests.setProgress(COLOSSUS_ID, 1);
            Quest q = QuestRegistry.getQuest(COLOSSUS_ID);
            if (quests.completeMainQuestAuto(COLOSSUS_ID, p) && q != null) {
                ModNetworking.sendQuestToast(p, q.titleKey(), "1/1", true);
            }
            p.getPersistentData().putLong(TAG_CH2_END_AT, endAt);
            ModNetworking.syncQuestsToPlayer(p);
        }
    }

    private static void tickPendingChapterEnd(ServerPlayer player) {
        long at = player.getPersistentData().getLong(TAG_CH2_END_AT);
        if (at <= 0L || player.serverLevel().getGameTime() < at) return;
        player.getPersistentData().remove(TAG_CH2_END_AT);

        player.connection.send(new ClientboundSetTitlesAnimationPacket(20, 100, 30));
        player.connection.send(new ClientboundSetTitleTextPacket(Component.translatable(
                "tenseicraft.story.ch2.end.title").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD)));
        player.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable(
                "tenseicraft.story.ch2.end.subtitle").withStyle(ChatFormatting.LIGHT_PURPLE)));
        player.sendSystemMessage(Component.translatable("tenseicraft.story.ch2.end.chat")
                .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
        player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.8F, 0.7F);

        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (quests != null && MainStoryEvents.startQuest(player, quests, KINGS_CALL_ID,
                Component.translatable("tenseicraft.quest." + KINGS_CALL_ID + ".objective"))) {
            ModNetworking.syncQuestsToPlayer(player);
        }
    }
}
