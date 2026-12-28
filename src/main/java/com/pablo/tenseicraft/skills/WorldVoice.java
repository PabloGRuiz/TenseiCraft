package com.pablo.tenseicraft.skills;

import com.pablo.tenseicraft.TenseiCraftMod;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * La Voz del Mundo: muestra el anuncio en pantalla y reproduce {@code tenseicraft:voz.<id>} solo para ese jugador.
 * Sin pack de voz suena el respaldo del mod (un tintineo); con un pack activo, la frase hablada.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class WorldVoice {

    private record Pending(UUID player, long atTick, String voiceId, Component text) {}

    private static final List<Pending> QUEUE = new ArrayList<>();
    private static final Map<UUID, Long> LAST_LINE_TICK = new HashMap<>();
    private static long serverTick;

    /** Lo que dura en pantalla una línea de la Voz, con margen: mientras tanto no conviene pisarla. */
    public static final int LINE_BUSY_TICKS = 120;

    private WorldVoice() {}

    /** Anuncio inmediato. */
    public static void announce(ServerPlayer player, String voiceId, Component text) {
        play(player, voiceId, text);
    }

    /** Solo la voz, sin línea de texto (para efectos frecuentes como el Tiempo Bala). */
    public static void voiceOnly(ServerPlayer player, String voiceId) {
        SoundEvent event = SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "voz." + voiceId));
        player.connection.send(new ClientboundSoundPacket(Holder.direct(event), SoundSource.VOICE,
                player.getX(), player.getY(), player.getZ(), 1.0F, 1.0F, player.getRandom().nextLong()));
    }

    /** Anuncio diferido (para encadenar frases). */
    public static void announceLater(ServerPlayer player, int delayTicks, String voiceId, Component text) {
        synchronized (QUEUE) {
            QUEUE.add(new Pending(player.getUUID(), serverTick + Math.max(1, delayTicks), voiceId, text));
        }
    }

    /**
     * ¿La Voz está hablándole a este jugador (línea reciente en pantalla o frases encadenadas pendientes)?
     * Sirve para que los avisos de fondo no interrumpan un anuncio importante.
     */
    public static boolean isBusy(ServerPlayer player) {
        Long last = LAST_LINE_TICK.get(player.getUUID());
        if (last != null && serverTick - last < LINE_BUSY_TICKS) return true;
        synchronized (QUEUE) {
            for (Pending p : QUEUE) {
                if (p.player().equals(player.getUUID())) return true;
            }
        }
        return false;
    }

    private static void play(ServerPlayer player, String voiceId, Component text) {
        LAST_LINE_TICK.put(player.getUUID(), serverTick);
        Component line = Component.literal("《 ").withStyle(ChatFormatting.DARK_AQUA)
                .append(text.copy().withStyle(ChatFormatting.AQUA))
                .append(Component.literal(" 》").withStyle(ChatFormatting.DARK_AQUA));
        // Línea propia (no el título vanilla): se dibuja también encima de las pantallas abiertas
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,
                new com.pablo.tenseicraft.network.WorldVoiceLinePayload(line));

        SoundEvent event = SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "voz." + voiceId));
        player.connection.send(new ClientboundSoundPacket(Holder.direct(event), SoundSource.VOICE,
                player.getX(), player.getY(), player.getZ(), 1.0F, 1.0F, player.getRandom().nextLong()));
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        serverTick++;
        synchronized (QUEUE) {
            if (QUEUE.isEmpty()) return;
            Iterator<Pending> it = QUEUE.iterator();
            while (it.hasNext()) {
                Pending p = it.next();
                if (p.atTick() > serverTick) continue;
                it.remove();
                ServerPlayer sp = event.getServer().getPlayerList().getPlayer(p.player());
                if (sp != null) play(sp, p.voiceId(), p.text());
            }
        }
    }
}
