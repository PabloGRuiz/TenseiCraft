package com.pablo.tenseicraft.divine;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.GreekGod;
import com.pablo.tenseicraft.network.OpenAstralDialoguePayload;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Diálogo cinemático de los dioses en el Espacio Astral (lado servidor).
 * Abre la pantalla de diálogo en el cliente y espera a que el jugador termine de leer
 * (o la salte con ESC) para continuar el encuentro. Si el cliente nunca responde,
 * el encuentro sigue solo tras {@link #TIMEOUT_TICKS}.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class AstralDialogue {

    /** 5 minutos: margen de sobra para leer con calma. */
    private static final int TIMEOUT_TICKS = 20 * 60 * 5;
    private static final AtomicInteger NEXT_ID = new AtomicInteger(1);

    private static final class Pending {
        final int id;
        /** Recibe la opción elegida (-1 = ninguna: sin opciones, saltado o tiempo agotado). */
        final BiConsumer<ServerPlayer, Integer> onDone;
        int ticksLeft = TIMEOUT_TICKS;

        Pending(int id, BiConsumer<ServerPlayer, Integer> onDone) {
            this.id = id;
            this.onDone = onDone;
        }
    }

    private static final Map<UUID, Pending> PENDING = new HashMap<>();

    private AstralDialogue() {
    }

    /**
     * Muestra las páginas del dios al jugador; {@code onDone} corre en el hilo del servidor
     * cuando el jugador cierra la última página (o la salta).
     */
    public static void open(ServerPlayer player, GreekGod god, List<Component> pages, Consumer<ServerPlayer> onDone) {
        open(player, god.getId(), pages, onDone);
    }

    /** Lo mismo, con un NPC que habla en la misma caja (su retrato: textures/gui/portraits/&lt;npcId&gt;.png). */
    public static void openNpc(ServerPlayer player, String npcId, List<Component> pages, Consumer<ServerPlayer> onDone) {
        open(player, "npc:" + npcId, pages, onDone);
    }

    private static void open(ServerPlayer player, String speakerId, List<Component> pages, Consumer<ServerPlayer> onDone) {
        open(player, speakerId, pages, List.of(), (p, choice) -> onDone.accept(p));
    }

    /**
     * Mini cinemática con un NPC que termina en opciones: {@code onChoice} recibe el índice elegido,
     * o -1 si el jugador la saltó con ESC (o no respondió).
     */
    public static void openNpcChoices(ServerPlayer player, String npcId, List<Component> pages, List<Component> choices,
                                      BiConsumer<ServerPlayer, Integer> onChoice) {
        open(player, "npc:" + npcId, pages, choices, onChoice);
    }

    private static void open(ServerPlayer player, String speakerId, List<Component> pages, List<Component> choices,
                             BiConsumer<ServerPlayer, Integer> onDone) {
        Pending previous = PENDING.remove(player.getUUID());
        if (previous != null) previous.onDone.accept(player, -1);
        if (pages.isEmpty()) {
            onDone.accept(player, -1);
            return;
        }
        int id = NEXT_ID.getAndIncrement();
        PENDING.put(player.getUUID(), new Pending(id, onDone));
        PacketDistributor.sendToPlayer(player, new OpenAstralDialoguePayload(id, speakerId, List.copyOf(pages),
                List.copyOf(choices)));
    }

    public static boolean isWaiting(ServerPlayer player) {
        return PENDING.containsKey(player.getUUID());
    }

    /** Lo llama {@code AstralDialogueDonePayload} cuando el cliente cierra la pantalla. */
    public static void finish(ServerPlayer player, int dialogueId) {
        finish(player, dialogueId, -1);
    }

    public static void finish(ServerPlayer player, int dialogueId, int choice) {
        Pending p = PENDING.get(player.getUUID());
        if (p == null || p.id != dialogueId) return;
        PENDING.remove(player.getUUID());
        p.onDone.accept(player, choice);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (PENDING.isEmpty()) return;
        Iterator<Map.Entry<UUID, Pending>> it = PENDING.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Pending> e = it.next();
            if (--e.getValue().ticksLeft > 0) continue;
            it.remove();
            ServerPlayer player = event.getServer().getPlayerList().getPlayer(e.getKey());
            if (player != null) e.getValue().onDone.accept(player, -1);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        // Los propios encuentros limpian su sesión al desconectarse el jugador
        PENDING.remove(event.getEntity().getUUID());
    }
}
