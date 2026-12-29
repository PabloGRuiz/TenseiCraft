package com.pablo.tenseicraft.mobs;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.entities.AliceNpcEntity;
import com.pablo.tenseicraft.entities.ElderWizardNpcEntity;
import com.pablo.tenseicraft.entities.GuildMasterNpcEntity;
import com.pablo.tenseicraft.entities.MeguNpcEntity;
import com.pablo.tenseicraft.entities.RedfoxEntity;
import com.pablo.tenseicraft.entities.WorldTravelerNpcEntity;
import com.pablo.tenseicraft.magic.AntiMagicBlade;
import com.pablo.tenseicraft.magic.GrimoireElementHelper;
import com.pablo.tenseicraft.magic.court.CourtSpells;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.quests.PlayerQuestData;
import com.pablo.tenseicraft.world.city.CapitalCityManager;
import com.pablo.tenseicraft.world.kingdom.SettlementRepairManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.Collection;
import java.util.UUID;

/**
 * Misión de los Magos de la Corte (Rango B+): la gran brecha del vacío sobre Ciudad Vega.
 * <p>
 * El Hechicero Anciano avisa a la ciudad, empieza una cuenta atrás y después llega una invasión de nivel 7.
 * Al superarla, cada mago participante con la misión recibe su forma de encender el Portal del Abismo.
 * Si la ciudad cae, queda dañada (los vecinos la reparan solos) y se puede repetir al día siguiente.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class VegaBreachManager {

    public static final String QUEST_ID = "court_void_breach";
    private static final String QUEST_TITLE = "tenseicraft.quest.court_void_breach.title";
    private static final int INVASION_LEVEL = 7;

    private static final int COUNTDOWN_SECONDS = 180;
    /** Tiempo para que alguien llegue a la plaza cuando termina la cuenta atrás. */
    private static final int ARRIVAL_SECONDS = 300;
    /** Tiempo seguido sin ningún defensor vivo antes de dar la ciudad por perdida. */
    private static final int ABANDON_SECONDS = 90;
    private static final int MAX_FIGHT_SECONDS = 1200;
    private static final double DEFENDER_RADIUS = 112.0D;
    private static final int CRATERS = 12;

    public enum RequestResult { STARTED, JOINED, WAIT_TOMORROW, UNAVAILABLE }

    private enum Phase { IDLE, COUNTDOWN, INVASION }

    private static Phase phase = Phase.IDLE;
    private static int countdownLeft;
    private static int elapsed;
    private static int secondsUndefended;
    private static UUID invasionId;
    private static ServerBossEvent countdownBar;

    private VegaBreachManager() {}

    // --- Persistencia: día en que la ciudad cayó por última vez ---

    public static final class Data extends SavedData {
        long failedDay = -1L;

        static Data load(CompoundTag tag, HolderLookup.Provider provider) {
            Data data = new Data();
            data.failedDay = tag.getLong("FailedDay");
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
            tag.putLong("FailedDay", failedDay);
            return tag;
        }
    }

    private static Data data(ServerLevel overworld) {
        return overworld.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(Data::new, Data::load, null), TenseiCraftMod.MOD_ID + "_vega_breach");
    }

    private static long today(ServerLevel overworld) {
        return overworld.getDayTime() / 24000L;
    }

    private static BlockPos cityCenter(ServerLevel overworld) {
        BlockPos center = CapitalCityManager.resolveVegaCenter(overworld);
        return new BlockPos(center.getX(), CapitalCityManager.resolveCapitalBaseY(overworld), center.getZ());
    }

    // --- Inicio ---

    public static boolean meetsRequirements(PlayerRpgData data) {
        return data != null && data.hasCourtGrimoire()
                && data.getRank().getIndex() >= AdventurerRank.B.getIndex();
    }

    /** Acepta la misión y, si la ciudad está en condiciones, pone en marcha la brecha. */
    public static RequestResult request(ServerPlayer player) {
        ServerLevel overworld = player.getServer().overworld();
        if (overworld.getDifficulty() == Difficulty.PEACEFUL) return RequestResult.UNAVAILABLE;
        accept(player, overworld);
        if (phase != Phase.IDLE) return RequestResult.JOINED;
        if (data(overworld).failedDay == today(overworld)) return RequestResult.WAIT_TOMORROW;
        beginCountdown(overworld, COUNTDOWN_SECONDS);
        return RequestResult.STARTED;
    }

    private static void accept(ServerPlayer player, ServerLevel overworld) {
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (quests.acceptQuest(QUEST_ID)) {
            ModNetworking.sendQuestToast(player, QUEST_TITLE, "0/1", false);
        }
        quests.setQuestTargetPos(QUEST_ID, cityCenter(overworld));
        quests.setPinnedQuestId(QUEST_ID);
        ModNetworking.syncQuestsToPlayer(player);
    }

    private static void beginCountdown(ServerLevel overworld, int seconds) {
        phase = Phase.COUNTDOWN;
        countdownLeft = seconds;
        removeBar();
        countdownBar = new ServerBossEvent(Component.empty(), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
        for (ServerPlayer player : overworld.players()) {
            player.sendSystemMessage(Component.translatable("tenseicraft.vega_breach.warning", formatTime(seconds))
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
            player.playNotifySound(SoundEvents.BELL_BLOCK, SoundSource.AMBIENT, 1.0F, 0.6F);
        }
    }

    private static String formatTime(int seconds) {
        return String.format("%d:%02d", seconds / 60, seconds % 60);
    }

    // --- Ciclo ---

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (phase == Phase.IDLE || event.getServer().getTickCount() % 20 != 0) return;
        ServerLevel overworld = event.getServer().overworld();
        if (phase == Phase.COUNTDOWN) {
            tickCountdown(overworld);
        } else {
            tickInvasion(overworld);
        }
    }

    private static void tickCountdown(ServerLevel overworld) {
        countdownLeft--;
        if (countdownLeft <= 0) {
            removeBar();
            phase = Phase.INVASION;
            elapsed = 0;
            secondsUndefended = 0;
            invasionId = VoidInvasionManager.startVegaBreach(overworld, cityCenter(overworld), INVASION_LEVEL);
            return;
        }
        countdownBar.setName(Component.translatable("tenseicraft.vega_breach.bar", formatTime(countdownLeft)));
        countdownBar.setProgress(Math.min(1.0F, countdownLeft / (float) COUNTDOWN_SECONDS));
        for (ServerPlayer player : overworld.getServer().getPlayerList().getPlayers()) {
            boolean show = player.getData(ModAttachments.PLAYER_QUEST_DATA).isQuestActive(QUEST_ID)
                    || (player.level() == overworld && CapitalCityManager.isInsideInitialCapital(player.blockPosition()));
            if (show) {
                countdownBar.addPlayer(player);
            } else {
                countdownBar.removePlayer(player);
            }
        }
        if (countdownLeft == 30 || countdownLeft <= 5) {
            for (ServerPlayer player : countdownBar.getPlayers()) {
                player.playNotifySound(SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.AMBIENT, 1.0F, 0.7F);
            }
        }
    }

    private static void tickInvasion(ServerLevel overworld) {
        VoidInvasionManager.State state = VoidInvasionManager.getState(invasionId);
        if (state == null) {
            // Ya no existe (la victoria pasa antes por onVictory): solo queda olvidarla
            phase = Phase.IDLE;
            return;
        }
        elapsed++;
        if (state == VoidInvasionManager.State.PENDING_ARRIVAL) {
            if (elapsed >= ARRIVAL_SECONDS) {
                fail(overworld);
            }
            return;
        }
        BlockPos center = cityCenter(overworld);
        boolean defended = false;
        for (ServerPlayer player : overworld.players()) {
            if (player.isAlive() && !player.isSpectator()
                    && player.distanceToSqr(center.getX(), center.getY(), center.getZ()) <= DEFENDER_RADIUS * DEFENDER_RADIUS) {
                defended = true;
                break;
            }
        }
        secondsUndefended = defended ? 0 : secondsUndefended + 1;
        if (secondsUndefended >= ABANDON_SECONDS || elapsed >= MAX_FIGHT_SECONDS + ARRIVAL_SECONDS) {
            fail(overworld);
        }
    }

    // --- Desenlaces ---

    /** Llamado por {@link VoidInvasionManager} cuando cae el último invasor de la brecha. */
    static void onVictory(Collection<ServerPlayer> winners) {
        phase = Phase.IDLE;
        for (ServerPlayer player : winners) {
            if (player.getData(ModAttachments.PLAYER_QUEST_DATA).isQuestActive(QUEST_ID)) {
                reward(player);
            }
        }
    }

    /** Completa la misión y enseña la llave del portal que corresponde al camino del mago. */
    public static void reward(ServerPlayer player) {
        PlayerQuestData quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        quests.setProgress(QUEST_ID, 1);
        quests.claimReward(QUEST_ID, player);
        ModNetworking.sendQuestToast(player, QUEST_TITLE, "1/1", true);
        ModNetworking.syncQuestsToPlayer(player);
        teachPortalKey(player, data);
    }

    public static void teachPortalKey(ServerPlayer player, PlayerRpgData data) {
        boolean antiMagic = data.isAntiMagicMage();
        data.unlockGrimoireSpell(antiMagic
                ? AntiMagicBlade.SWIFT.getSpell().getSpellId()
                : CourtSpells.THRESHOLD_KEY.get().getSpellId(), 1);
        if (data.isGrimoireSummoned()) {
            GrimoireElementHelper.equipPersonalGrimoire(player, data); // la página nueva aparece al momento
        }
        ModNetworking.syncToPlayer(player);
        if (antiMagic) {
            // Para la antimagia habla el demonio del grimorio; el aviso del portal queda en una línea corta
            com.pablo.tenseicraft.magic.GrimoireDemon.onBladeAwakened(player, AntiMagicBlade.SWIFT);
            ModNetworking.sendQuestToast(player, "item.tenseicraft.antimagic_swift_sword", "tenseicraft.antimagic.affinity.toast", true);
            player.sendSystemMessage(Component.translatable("tenseicraft.vega_breach.reward.hint"));
            return;
        }
        player.sendSystemMessage(Component.translatable("tenseicraft.vega_breach.reward.header"));
        player.sendSystemMessage(Component.translatable("tenseicraft.vega_breach.reward.spell"));
        player.sendSystemMessage(Component.translatable("tenseicraft.vega_breach.reward.hint"));
    }

    private static void fail(ServerLevel overworld) {
        phase = Phase.IDLE;
        removeBar();
        VoidInvasionManager.cancel(invasionId, overworld);
        invasionId = null;

        Data saved = data(overworld);
        saved.failedDay = today(overworld);
        saved.setDirty();
        damageCity(overworld);

        for (ServerPlayer player : overworld.getServer().getPlayerList().getPlayers()) {
            boolean involved = player.getData(ModAttachments.PLAYER_QUEST_DATA).isQuestActive(QUEST_ID);
            if (!involved && !(player.level() == overworld && CapitalCityManager.isInsideInitialCapital(player.blockPosition()))) {
                continue;
            }
            player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 70, 20));
            player.connection.send(new ClientboundSetTitleTextPacket(Component.translatable("tenseicraft.vega_breach.failed.title")));
            player.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("tenseicraft.vega_breach.failed.subtitle")));
            player.sendSystemMessage(Component.translatable(involved
                    ? "tenseicraft.vega_breach.failed.retry"
                    : "tenseicraft.vega_breach.failed.chat").withStyle(ChatFormatting.RED));
            player.playNotifySound(SoundEvents.WITHER_DEATH, SoundSource.HOSTILE, 0.8F, 0.7F);
        }
    }

    /** Abre cráteres en calles y edificios. Cada bloque queda anotado para que los vecinos lo reconstruyan. */
    public static void damageCity(ServerLevel overworld) {
        BlockPos center = cityCenter(overworld);
        RandomSource random = overworld.getRandom();
        int made = 0;
        for (int attempt = 0; attempt < CRATERS * 4 && made < CRATERS; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2.0D;
            double distance = 12.0D + random.nextDouble() * 60.0D;
            int x = center.getX() + (int) Math.round(Math.cos(angle) * distance);
            int z = center.getZ() + (int) Math.round(Math.sin(angle) * distance);
            overworld.getChunk(x >> 4, z >> 4);
            int top = overworld.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
            int above = top - center.getY();
            int y = above > 3 ? center.getY() + 2 + random.nextInt(Math.min(above - 1, 9)) : top;
            if (SettlementRepairManager.demolish(overworld, new BlockPos(x, y, z), 2 + random.nextInt(2)) > 0) {
                made++;
            }
        }
    }

    // --- Los personajes únicos no pueden morir en la brecha (perderían su vínculo con los jugadores) ---

    private static boolean isProtectedNpc(Entity entity) {
        return entity instanceof AliceNpcEntity || entity instanceof ElderWizardNpcEntity
                || entity instanceof MeguNpcEntity || entity instanceof GuildMasterNpcEntity
                || entity instanceof RedfoxEntity || entity instanceof WorldTravelerNpcEntity;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (phase != Phase.INVASION || event.getEntity().level().isClientSide()) return;
        if (isProtectedNpc(event.getEntity()) && VoidInvasionManager.isAnyVoidborn(event.getSource().getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        if (phase != Phase.INVASION || event.getEntity().level().isClientSide()) return;
        if (VoidInvasionManager.isAnyVoidborn(event.getEntity()) && isProtectedNpc(event.getNewAboutToBeSetTarget())) {
            event.setCanceled(true);
        }
    }

    // --- Limpieza ---

    private static void removeBar() {
        if (countdownBar != null) {
            countdownBar.removeAllPlayers();
            countdownBar = null;
        }
    }

    /** Un reinicio a mitad del evento no cuenta como derrota: el Hechicero Anciano puede lanzarlo otra vez. */
    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        phase = Phase.IDLE;
        invasionId = null;
        countdownBar = null;
    }

    // --- Comandos de prueba ---

    /** Da la misión y empieza la brecha en 5 segundos, sin requisitos ni espera de un día. */
    public static boolean testStart(ServerPlayer player) {
        if (phase != Phase.IDLE) return false;
        player.getData(ModAttachments.PLAYER_QUEST_DATA).forget(QUEST_ID);
        ServerLevel overworld = player.getServer().overworld();
        accept(player, overworld);
        beginCountdown(overworld, 5);
        return true;
    }

    public static boolean testWin() {
        return phase == Phase.INVASION && VoidInvasionManager.clearForTest(invasionId);
    }

    public static boolean testLose(ServerLevel overworld) {
        if (phase != Phase.INVASION) return false;
        fail(overworld);
        return true;
    }

    /** Olvida la misión y la derrota de hoy, para empezar desde el Hechicero Anciano. */
    public static void testReset(ServerPlayer player) {
        ServerLevel overworld = player.getServer().overworld();
        player.getData(ModAttachments.PLAYER_QUEST_DATA).forget(QUEST_ID);
        ModNetworking.syncQuestsToPlayer(player);
        Data saved = data(overworld);
        saved.failedDay = -1L;
        saved.setDirty();
    }
}
