package com.pablo.tenseicraft.story;

import com.pablo.tenseicraft.divine.AstralDialogue;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Mini cinemáticas con un NPC (la caja de diálogo de los dioses) que pueden terminar en opciones.
 * Cada opción lleva a otro tramo de la conversación o la termina. Saltar con ESC termina la conversación:
 * lo que la historia tenga que dar se da igual en {@code onEnd}, nadie se queda atascado.
 */
public final class StoryConversation {

    /** Un tramo: páginas que dice el NPC y, opcionalmente, opciones del jugador al final. */
    public record Node(List<Component> pages, List<Option> options) {
        public static Node of(List<Component> pages) {
            return new Node(pages, List.of());
        }
    }

    /** Opción del jugador. {@code next} null = la conversación termina al elegirla. */
    public record Option(Component label, Supplier<Node> next) {
    }

    private StoryConversation() {}

    public static void play(ServerPlayer player, String npcId, Node node, Consumer<ServerPlayer> onEnd) {
        if (node.options().isEmpty()) {
            AstralDialogue.openNpc(player, npcId, node.pages(), onEnd);
            return;
        }
        List<Component> labels = new ArrayList<>();
        for (Option o : node.options()) labels.add(o.label());
        AstralDialogue.openNpcChoices(player, npcId, node.pages(), labels, (p, choice) -> {
            if (choice < 0 || choice >= node.options().size()) {
                onEnd.accept(p);
                return;
            }
            Supplier<Node> next = node.options().get(choice).next();
            if (next == null) {
                onEnd.accept(p);
            } else {
                play(p, npcId, next.get(), onEnd);
            }
        });
    }

    public static List<Component> pages(String keyPrefix, int count, Object... args) {
        List<Component> out = new ArrayList<>();
        for (int i = 1; i <= count; i++) out.add(Component.translatable(keyPrefix + i, args));
        return out;
    }
}
