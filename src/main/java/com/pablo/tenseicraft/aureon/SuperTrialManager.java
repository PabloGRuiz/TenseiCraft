package com.pablo.tenseicraft.aureon;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.GreekGod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.divine.AstralDialogue;
import com.pablo.tenseicraft.divine.DivineErrandManager;
import com.pablo.tenseicraft.divine.DivineTrialManager;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import com.pablo.tenseicraft.story.Chapter3Story;
import com.pablo.tenseicraft.superform.SuperForm;
import com.pablo.tenseicraft.world.dimension.ModDimensions;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * La prueba del Cap. 3: un duelo individual en el Plano Astral contra el reflejo de Diego.
 * Primero no se puede ganar: al caer (o al llevar al reflejo a media vida) despierta la Forma Super, y con ella se
 * decide el duelo. Nadie muere aquí: quien cae vuelve al mundo y puede repetir la prueba.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class SuperTrialManager {

    private static final int BASE_X = 4096;
    /** Otra fila del Plano Astral, lejos de las Pruebas Divinas (z = 4096). */
    private static final int BASE_Z = 8192;
    private static final int SPACING = 128;
    private static final int FLOOR_Y = 80;
    private static final int RADIUS = 16;
    private static final int MAX_SLOTS = 16;
    /** Si nadie cae en minuto y medio, el despertar llega igual. */
    private static final int HOPELESS_TICKS = 90 * 20;
    private static final int TIME_LIMIT = 8 * 60 * 20;

    private enum Phase { TALK, HOPELESS, AWAKENING, DUEL, ENDING }

    private static final class Trial {
        final UUID playerId;
        final int slot;
        final GreekGod god;
        final DivineErrandManager.ReturnPoint back;
        Phase phase = Phase.TALK;
        int ticks;
        boolean won;
        @Nullable UUID diego;

        Trial(UUID playerId, int slot, GreekGod god, DivineErrandManager.ReturnPoint back) {
            this.playerId = playerId;
            this.slot = slot;
            this.god = god;
            this.back = back;
        }
    }

    private static final Map<UUID, Trial> TRIALS = new HashMap<>();

    private SuperTrialManager() {}

    public static boolean isInTrial(Player player) {
        return TRIALS.containsKey(player.getUUID());
    }

    private static BlockPos center(int slot) {
        return new BlockPos(BASE_X + slot * SPACING, FLOOR_Y, BASE_Z);
    }

    // --- Inicio ---

    public static boolean start(ServerPlayer player, GreekGod god) {
        ServerLevel astral = player.server.getLevel(ModDimensions.ASTRAL_LEVEL);
        if (astral == null || isInTrial(player) || ModDimensions.isAstral(player.level())) return false;
        int slot = freeSlot();
        if (slot < 0) return false;

        BlockPos c = center(slot);
        DivineTrialManager.buildPlainArena(astral, c, god);
        Trial t = new Trial(player.getUUID(), slot, god, new DivineErrandManager.ReturnPoint(player.level().dimension(),
                player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot()));
        TRIALS.put(player.getUUID(), t);

        SuperForm.deactivate(player, false);
        player.stopRiding();
        player.teleportTo(astral, c.getX() + 0.5D, FLOOR_Y + 1.05D, c.getZ() + 10.5D, Set.of(), 180.0F, 0.0F);
        player.resetFallDistance();
        player.clearFire();
        player.setHealth(player.getMaxHealth());
        player.getFoodData().eat(20, 1.0F);
        astral.playSound(null, c, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0F, 0.6F);

        AstralDialogue.open(player, god, List.of(
                Component.translatable("tenseicraft.story.ch3.trial.intro1"),
                Component.translatable("tenseicraft.story.ch3.trial.intro2")), p -> beginFight(p, t));
        return true;
    }

    private static int freeSlot() {
        for (int i = 0; i < MAX_SLOTS; i++) {
            final int slot = i;
            if (TRIALS.values().stream().noneMatch(t -> t.slot == slot)) return i;
        }
        return -1;
    }

    private static void beginFight(ServerPlayer player, Trial t) {
        if (TRIALS.get(player.getUUID()) != t || t.phase != Phase.TALK) return;
        ServerLevel astral = player.serverLevel();
        BlockPos c = center(t.slot);
        DiegoEntity diego = ModEntities.DIEGO.get().create(astral);
        if (diego == null) {
            finish(player.server, t);
            return;
        }
        diego.moveTo(c.getX() + 0.5D, FLOOR_Y + 1.0D, c.getZ() - 8.5D, 0.0F, 0.0F);
        astral.addFreshEntity(diego);
        diego.configure(true);
        diego.illuminate();
        diego.setTarget(player);
        t.diego = diego.getUUID();
        t.ticks = 0;
        // Quien repite la prueba ya despertó la forma: directo al duelo, con la energía llena
        if (player.getData(ModAttachments.PLAYER_RPG_DATA).isSuperFormUnlocked()) {
            t.phase = Phase.DUEL;
            fillEnergy(player);
            sendTitle(player, "tenseicraft.story.ch3.trial.retry.title", "tenseicraft.story.ch3.trial.retry.subtitle");
        } else {
            t.phase = Phase.HOPELESS;
            sendTitle(player, "tenseicraft.story.ch3.trial.start.title", "tenseicraft.story.ch3.trial.start.subtitle");
        }
    }

    @Nullable
    private static DiegoEntity diego(ServerLevel astral, Trial t) {
        return t.diego != null && astral.getEntity(t.diego) instanceof DiegoEntity d && d.isAlive() ? d : null;
    }

    // --- Ciclo ---

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (TRIALS.isEmpty()) return;
        MinecraftServer server = event.getServer();
        ServerLevel astral = server.getLevel(ModDimensions.ASTRAL_LEVEL);
        for (Trial t : new ArrayList<>(TRIALS.values())) {
            ServerPlayer player = server.getPlayerList().getPlayer(t.playerId);
            if (astral == null || player == null) {
                TRIALS.remove(t.playerId);
                continue;
            }
            tick(astral, player, t);
        }
    }

    private static void tick(ServerLevel astral, ServerPlayer player, Trial t) {
        t.ticks++;
        if (t.phase == Phase.ENDING) {
            if (t.ticks >= 90) finish(player.server, t);
            return;
        }
        BlockPos c = center(t.slot);
        boolean inside = player.level() == astral && player.distanceToSqr(Vec3.atCenterOf(c)) < 26.0D * 26.0D
                && player.getY() > FLOOR_Y - 4;
        if (!inside) {
            end(player, t, false);
            return;
        }
        if (t.phase != Phase.HOPELESS && t.phase != Phase.DUEL) return;
        DiegoEntity diego = diego(astral, t);
        if (diego == null) {
            if (t.ticks < 60) return; // su chunk puede estar terminando de cargar
            end(player, t, t.phase == Phase.DUEL);
            return;
        }
        if (diego.getTarget() != player && player.isAlive()) diego.setTarget(player);
        if (diego.getY() < FLOOR_Y - 2) diego.teleportTo(c.getX() + 0.5D, FLOOR_Y + 1.0D, c.getZ() + 0.5D);
        if (t.phase == Phase.HOPELESS && t.ticks >= HOPELESS_TICKS) beginAwakening(player, t);
        else if (t.phase == Phase.DUEL && t.ticks >= TIME_LIMIT) end(player, t, false);
    }

    /** El punto más bajo: el reflejo se detiene, el dios habla y la luz responde desde dentro. */
    private static void beginAwakening(ServerPlayer player, Trial t) {
        t.phase = Phase.AWAKENING;
        t.ticks = 0;
        ServerLevel astral = player.serverLevel();
        DiegoEntity diego = diego(astral, t);
        if (diego != null) diego.setNoAi(true);
        player.setHealth(1.0F);
        astral.playSound(null, player.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1.5F, 0.7F);
        AstralDialogue.open(player, t.god, List.of(
                Component.translatable("tenseicraft.story.ch3.trial.awaken1", player.getName()),
                Component.translatable("tenseicraft.story.ch3.trial.awaken2"),
                Component.translatable("tenseicraft.story.ch3.trial.awaken3")), p -> finishAwakening(p, t));
    }

    private static void finishAwakening(ServerPlayer player, Trial t) {
        if (TRIALS.get(player.getUUID()) != t || t.phase != Phase.AWAKENING) return;
        t.phase = Phase.DUEL;
        t.ticks = 0;
        SuperForm.unlock(player);
        fillEnergy(player);
        player.setHealth(player.getMaxHealth());
        SuperForm.activate(player);
        SpawnVfx3dPayload.sendDomainDome(player.serverLevel(), player.getX(), player.getY(), player.getZ(), SuperForm.GOLD, 8.0F, 30);
        sendTitle(player, "tenseicraft.story.ch3.trial.super.title", "tenseicraft.story.ch3.trial.super.subtitle");
        player.sendSystemMessage(Component.translatable("tenseicraft.story.ch3.trial.super.hint",
                Component.keybind("key.tenseicraft.super_form")).withStyle(ChatFormatting.YELLOW));
        DiegoEntity diego = diego(player.serverLevel(), t);
        if (diego != null) {
            diego.setNoAi(false);
            diego.setHealth(diego.getMaxHealth());
            diego.setTarget(player);
        }
    }

    private static void fillEnergy(ServerPlayer player) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        data.setSuperEnergy(SuperForm.MAX_ENERGY);
        SuperForm.syncEnergy(player, data);
    }

    // --- Final ---

    private static void end(ServerPlayer player, Trial t, boolean won) {
        t.phase = Phase.ENDING;
        t.ticks = 0;
        t.won = won;
        if (player.serverLevel().dimension().equals(ModDimensions.ASTRAL_LEVEL)) clearArena(player.serverLevel(), t);
        player.clearFire();
        if (won) {
            player.setHealth(player.getMaxHealth());
            player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 0.9F);
            sendTitle(player, "tenseicraft.story.ch3.trial.won.title", "tenseicraft.story.ch3.trial.won.subtitle");
            Chapter3Story.onTrialWon(player);
        } else {
            player.setHealth(Math.max(player.getHealth(), player.getMaxHealth() * 0.5F));
            sendTitle(player, "tenseicraft.story.ch3.trial.lost.title", "tenseicraft.story.ch3.trial.lost.subtitle");
            player.sendSystemMessage(Component.translatable("tenseicraft.story.ch3.trial.lost.chat").withStyle(ChatFormatting.GRAY));
        }
    }

    private static void finish(MinecraftServer server, Trial t) {
        TRIALS.remove(t.playerId);
        ServerLevel astral = server.getLevel(ModDimensions.ASTRAL_LEVEL);
        if (astral != null) clearArena(astral, t);
        ServerPlayer player = server.getPlayerList().getPlayer(t.playerId);
        // Si salió por su cuenta (comando o muerte), no se lo mueve de donde esté
        if (player != null && player.level() == astral) t.back.teleport(player);
    }

    private static void clearArena(ServerLevel astral, Trial t) {
        BlockPos c = center(t.slot);
        AABB box = new AABB(c).inflate(RADIUS + 4.0D, 20.0D, RADIUS + 4.0D);
        for (Entity e : astral.getEntities((Entity) null, box, e -> !(e instanceof Player))) e.discard();
    }

    private static void sendTitle(ServerPlayer player, String titleKey, String subtitleKey) {
        player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 60, 20));
        player.connection.send(new ClientboundSetTitleTextPacket(Component.translatable(titleKey)
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)));
        player.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable(subtitleKey)
                .withStyle(ChatFormatting.YELLOW)));
    }

    // --- Reglas ---

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent.Pre event) {
        if (TRIALS.isEmpty()) return;
        if (event.getEntity() instanceof ServerPlayer player) {
            Trial t = TRIALS.get(player.getUUID());
            if (t == null || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
            if (t.phase != Phase.HOPELESS && t.phase != Phase.DUEL) {
                event.setNewDamage(0.0F);
            } else if (event.getNewDamage() >= player.getHealth()) {
                event.setNewDamage(0.0F);
                fall(player, t);
            }
        } else if (event.getEntity() instanceof DiegoEntity diego && diego.isReflection()
                && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            for (Trial t : TRIALS.values()) {
                if (!diego.getUUID().equals(t.diego)) continue;
                if (t.phase == Phase.DUEL) return;
                // Antes del despertar su vida no baja de la mitad: llegar ahí también lo provoca
                float allowed = Math.max(0.0F, diego.getHealth() - diego.getMaxHealth() * 0.5F);
                if (event.getNewDamage() < allowed) return;
                event.setNewDamage(allowed);
                ServerPlayer player = diego.getServer().getPlayerList().getPlayer(t.playerId);
                if (player != null && t.phase == Phase.HOPELESS) beginAwakening(player, t);
                return;
            }
        }
    }

    private static void fall(ServerPlayer player, Trial t) {
        if (t.phase == Phase.HOPELESS) beginAwakening(player, t);
        else if (t.phase == Phase.DUEL) end(player, t, false);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Trial t = TRIALS.get(player.getUUID());
        if (t == null) return;
        event.setCanceled(true);
        player.setHealth(1.0F);
        fall(player, t);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Trial t = TRIALS.get(player.getUUID());
        if (t != null) finish(player.server, t);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        TRIALS.clear();
    }
}
