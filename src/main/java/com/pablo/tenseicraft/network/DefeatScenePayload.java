package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * S->C: estado de la cinemática conjunta de la derrota ante Diego. Todo el grupo recibe lo mismo a la vez.
 *
 * @param scene   identificador de la escena
 * @param speaker posición de quien habla
 * @param group   centro del grupo
 * @param npcId   quien habla (retrato y nombre)
 * @param line    frase actual, o -1 si es un plano sin texto
 * @param ready   cuántas personas ya quieren pasar a la siguiente frase
 * @param total   cuántas personas ven la escena
 */
public record DefeatScenePayload(int scene, Stage stage, Vec3 speaker, Vec3 group, String npcId, int line, Component text,
                                 int ready, int total) implements CustomPacketPayload {

    public enum Stage {
        /** Fundido a negro mientras el servidor coloca a todo el grupo. */
        GATHER,
        /** El grupo en el suelo y el discurso de Diego. */
        DIEGO,
        /** Se cierran los ojos: negro y viaje a Ciudad Vega. */
        DARK,
        /** El grupo, todavía en el suelo, despierta en Vega. */
        WAKE,
        /** Ya en pie, habla Jake. */
        JAKE,
        END;

        /** ¿El grupo está tumbado en este momento? */
        public boolean isLying() {
            return this == DIEGO || this == DARK || this == WAKE;
        }
    }

    public static final Type<DefeatScenePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "defeat_scene"));

    public static final StreamCodec<RegistryFriendlyByteBuf, DefeatScenePayload> STREAM_CODEC =
            StreamCodec.ofMember(DefeatScenePayload::write, DefeatScenePayload::read);

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(scene);
        buf.writeEnum(stage);
        buf.writeVec3(speaker);
        buf.writeVec3(group);
        buf.writeUtf(npcId);
        buf.writeInt(line);
        ComponentSerialization.STREAM_CODEC.encode(buf, text);
        buf.writeVarInt(ready);
        buf.writeVarInt(total);
    }

    private static DefeatScenePayload read(RegistryFriendlyByteBuf buf) {
        return new DefeatScenePayload(buf.readVarInt(), buf.readEnum(Stage.class), buf.readVec3(), buf.readVec3(), buf.readUtf(),
                buf.readInt(), ComponentSerialization.STREAM_CODEC.decode(buf), buf.readVarInt(), buf.readVarInt());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(DefeatScenePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> Client.receive(payload));
    }

    /** Aislado para que el servidor dedicado nunca cargue clases de cliente. */
    private static final class Client {
        static void receive(DefeatScenePayload payload) {
            com.pablo.tenseicraft.client.cinematics.DefeatCinematicClient.receive(payload);
        }
    }
}
