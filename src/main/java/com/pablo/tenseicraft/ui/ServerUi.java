package com.pablo.tenseicraft.ui;

import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/**
 * Atajos del servidor para avisar sin llenar el chat: título + subtítulo para momentos importantes,
 * actionbar para confirmaciones breves. El chat queda para lo que el jugador quiera releer.
 */
public final class ServerUi {

    private ServerUi() {}

    /** Título centrado (entrada 10, 70 visible, salida 20 ticks). */
    public static void title(ServerPlayer player, Component title, @Nullable Component subtitle) {
        title(player, title, subtitle, 10, 70, 20);
    }

    public static void title(ServerPlayer player, Component title, @Nullable Component subtitle, int in, int stay, int out) {
        player.connection.send(new ClientboundSetTitlesAnimationPacket(in, stay, out));
        player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle != null ? subtitle : Component.empty()));
        player.connection.send(new ClientboundSetTitleTextPacket(title));
    }

    /** Mensaje breve sobre la hotbar. */
    public static void actionbar(ServerPlayer player, Component message) {
        player.displayClientMessage(message, true);
    }
}
