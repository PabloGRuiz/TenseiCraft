package com.pablo.tenseicraft.magic;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.network.DemonVoiceLinePayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * El demonio que habita el grimorio antimagia. La antimagia es el fruto de un pacto involuntario: el demonio eligió
 * al jugador como su "juguete". Es arrogante y burlón, y aún no dice su nombre.
 * <p>
 * Tiene voz propia, distinta de la Voz del Mundo: su línea se dibuja con {@code DemonVoiceHud} (negro y carmesí) y
 * suena {@code tenseicraft:demonio.<id>}. Sin pack de voz suena un respaldo suave; los packs en inglés y japonés
 * traen la frase hablada. Cada intervención se dice una sola vez por jugador (se guarda en sus datos persistentes).
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class GrimoireDemon {

    private static final String TAG_ROOT = "TenseiGrimoireDemon";
    /** Espacio entre frases encadenadas: lo que dura una línea en pantalla. */
    private static final int LINE_GAP = 95;

    private record Pending(UUID player, long atTick, String voiceId, Component text) {}

    private static final List<Pending> QUEUE = new ArrayList<>();
    private static long serverTick;

    private GrimoireDemon() {}

    // =========================================================================
    // Momentos de la historia
    // =========================================================================

    /** Rufus lo rechaza: un susurro sutil en el chat y un audio muy bajo. */
    public static void whisperOnRejection(ServerPlayer player) {
        if (!markOnce(player, "rejection_whisper")) return;
        synchronized (QUEUE) {
            // Tras cerrar el diálogo del Hechicero, para que se lea
            QUEUE.add(new Pending(player.getUUID(), serverTick + 60, "!whisper:susurro_rechazo",
                    Component.translatable("tenseicraft.demon.whisper.rejection")));
        }
    }

    /** Tras la cinemática con Erika: el pacto queda sellado y el demonio se presenta. */
    public static void introducePact(ServerPlayer player) {
        if (!markOnce(player, "pact_intro")) return;
        String[] ids = {"pacto_felicidades", "pacto_presentacion", "pacto_involuntario", "pacto_grimorio", "pacto_afinidad"};
        for (int i = 0; i < ids.length; i++) {
            speakLater(player, 30 + i * LINE_GAP, ids[i], Component.translatable("tenseicraft.demon.line." + ids[i]));
        }
    }

    /** Hito de afinidad: slash (Tajo), ward (Guardia y tercera técnica) o black_form (Forma Negra). */
    public static void onPowerUnlocked(ServerPlayer player, String key) {
        String voice = switch (key) {
            case "slash" -> "poder_tajo";
            case "ward" -> "poder_guardia";
            case "black_form" -> "poder_forma_negra";
            default -> null;
        };
        if (voice == null || !markOnce(player, "power_" + key)) return;
        speakLater(player, 10, voice, Component.translatable("tenseicraft.demon.line." + voice));
        if (key.equals("black_form")) {
            speakLater(player, 10 + LINE_GAP, "poder_forma_negra_2",
                    Component.translatable("tenseicraft.demon.line.poder_forma_negra_2"));
        }
    }

    /** Una hoja nueva despierta en el grimorio (Rasgavelos o Quiebraeclipse). */
    public static void onBladeAwakened(ServerPlayer player, AntiMagicBlade blade) {
        String voice = switch (blade) {
            case SWIFT -> "hoja_rasgavelos";
            case BREAKER -> "hoja_quiebraeclipse";
            default -> null;
        };
        if (voice == null || !markOnce(player, "blade_" + blade.name().toLowerCase())) return;
        speakLater(player, 20, voice, Component.translatable("tenseicraft.demon.line." + voice));
    }

    // =========================================================================
    // Voz
    // =========================================================================

    /** Frase inmediata con el estilo del demonio. */
    public static void speak(ServerPlayer player, String voiceId, Component text) {
        PacketDistributor.sendToPlayer(player, new DemonVoiceLinePayload(text));
        playVoice(player, voiceId, 1.0F);
    }

    /** Solo la línea en pantalla, sin voz (avisos menores, como cada mejora de la Forma Negra). */
    public static void title(ServerPlayer player, Component text) {
        PacketDistributor.sendToPlayer(player, new DemonVoiceLinePayload(text));
    }

    public static void speakLater(ServerPlayer player, int delayTicks, String voiceId, Component text) {
        synchronized (QUEUE) {
            QUEUE.add(new Pending(player.getUUID(), serverTick + Math.max(1, delayTicks), voiceId, text));
        }
    }

    /** Susurro: solo una línea tenue en el chat y la voz muy baja. */
    public static void whisper(ServerPlayer player, String voiceId, Component text) {
        player.sendSystemMessage(Component.literal("…").withStyle(ChatFormatting.DARK_GRAY)
                .append(text.copy().withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC)));
        playVoice(player, voiceId, 0.35F);
    }

    private static void playVoice(ServerPlayer player, String voiceId, float volume) {
        SoundEvent event = SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "demonio." + voiceId));
        player.connection.send(new ClientboundSoundPacket(Holder.direct(event), SoundSource.VOICE,
                player.getX(), player.getY(), player.getZ(), volume, 1.0F, player.getRandom().nextLong()));
    }

    /** true la primera vez (y lo deja anotado); false si ya ocurrió. */
    private static boolean markOnce(ServerPlayer player, String key) {
        CompoundTag root = player.getPersistentData().getCompound(TAG_ROOT);
        if (root.getBoolean(key)) return false;
        root.putBoolean(key, true);
        player.getPersistentData().put(TAG_ROOT, root);
        return true;
    }

    /** Solo para pruebas: olvida lo que ya dijo. */
    public static void reset(ServerPlayer player) {
        player.getPersistentData().remove(TAG_ROOT);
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
                if (sp == null) continue;
                if (p.voiceId().startsWith("!whisper:")) {
                    whisper(sp, p.voiceId().substring("!whisper:".length()), p.text());
                } else {
                    speak(sp, p.voiceId(), p.text());
                }
            }
        }
    }

    /** Lo que ya dijo se conserva al morir. */
    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        CompoundTag old = event.getOriginal().getPersistentData();
        if (old.contains(TAG_ROOT)) {
            event.getEntity().getPersistentData().put(TAG_ROOT, old.getCompound(TAG_ROOT).copy());
        }
    }
}
