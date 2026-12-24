package com.pablo.tenseicraft.party;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.util.UUID;

public record PartyMemberInfo(
        UUID uuid,
        String name,
        float health,
        float maxHealth,
        float mana,
        float maxMana,
        boolean isNpc,
        String roleOrRank,
        boolean hasPos,
        double x,
        double z,
        String dimension
) {

    /** Sin posición conocida (desconectado, o compañero que nunca se vio cargado). */
    public PartyMemberInfo(UUID uuid, String name, float health, float maxHealth, float mana, float maxMana,
                           boolean isNpc, String roleOrRank) {
        this(uuid, name, health, maxHealth, mana, maxMana, isNpc, roleOrRank, false, 0.0D, 0.0D, "");
    }

    public static final StreamCodec<FriendlyByteBuf, PartyMemberInfo> STREAM_CODEC = StreamCodec.of(
            (buf, info) -> {
                buf.writeUUID(info.uuid);
                buf.writeUtf(info.name);
                buf.writeFloat(info.health);
                buf.writeFloat(info.maxHealth);
                buf.writeFloat(info.mana);
                buf.writeFloat(info.maxMana);
                buf.writeBoolean(info.isNpc);
                buf.writeUtf(info.roleOrRank);
                buf.writeBoolean(info.hasPos);
                buf.writeDouble(info.x);
                buf.writeDouble(info.z);
                buf.writeUtf(info.dimension);
            },
            buf -> new PartyMemberInfo(
                    buf.readUUID(),
                    buf.readUtf(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readBoolean(),
                    buf.readUtf(),
                    buf.readBoolean(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readUtf()
            )
    );

    public float getHealthPercentage() {
        return maxHealth > 0.0f ? (health / maxHealth) : 0.0f;
    }

    public float getManaPercentage() {
        return maxMana > 0.0f ? (mana / maxMana) : 0.0f;
    }
}

