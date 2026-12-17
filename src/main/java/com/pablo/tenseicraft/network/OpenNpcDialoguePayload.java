package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.gui.NpcDialogueScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record OpenNpcDialoguePayload(
        int entityId,
        String npcName,
        String npcType,
        int skinVariant,
        int rankIndex,
        int affinity,
        boolean isHired,
        boolean isHiredByPlayer,
        long hireRemainingTicks,
        boolean isStaying,
        int workerStatus,
        boolean isDevoted,
        int vassalRank,
        boolean isEternalComrade,
        int stance,
        boolean companionReadyToAscend,
        String dialogueText
) implements CustomPacketPayload {

    public static final Type<OpenNpcDialoguePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "open_npc_dialogue"));

    public static final StreamCodec<RegistryFriendlyByteBuf, OpenNpcDialoguePayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public OpenNpcDialoguePayload decode(RegistryFriendlyByteBuf buf) {
            int entityId = buf.readVarInt();
            String npcName = buf.readUtf();
            String npcType = buf.readUtf();
            int skinVariant = buf.readVarInt();
            int rankIndex = buf.readVarInt();
            int affinity = buf.readVarInt();
            boolean isHired = buf.readBoolean();
            boolean isHiredByPlayer = buf.readBoolean();
            long hireRemainingTicks = buf.readVarLong();
            boolean isStaying = buf.readBoolean();
            int workerStatus = buf.readVarInt();
            boolean isDevoted = buf.readBoolean();
            int vassalRank = buf.readVarInt();
            boolean isEternalComrade = buf.readBoolean();
            int stance = buf.readVarInt();
            boolean companionReadyToAscend = buf.readBoolean();
            String dialogueText = buf.readUtf();

            return new OpenNpcDialoguePayload(
                    entityId, npcName, npcType, skinVariant, rankIndex, affinity,
                    isHired, isHiredByPlayer, hireRemainingTicks, isStaying, workerStatus,
                    isDevoted, vassalRank, isEternalComrade, stance, companionReadyToAscend, dialogueText
            );
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, OpenNpcDialoguePayload payload) {
            buf.writeVarInt(payload.entityId());
            buf.writeUtf(payload.npcName());
            buf.writeUtf(payload.npcType());
            buf.writeVarInt(payload.skinVariant());
            buf.writeVarInt(payload.rankIndex());
            buf.writeVarInt(payload.affinity());
            buf.writeBoolean(payload.isHired());
            buf.writeBoolean(payload.isHiredByPlayer());
            buf.writeVarLong(payload.hireRemainingTicks());
            buf.writeBoolean(payload.isStaying());
            buf.writeVarInt(payload.workerStatus());
            buf.writeBoolean(payload.isDevoted());
            buf.writeVarInt(payload.vassalRank());
            buf.writeBoolean(payload.isEternalComrade());
            buf.writeVarInt(payload.stance());
            buf.writeBoolean(payload.companionReadyToAscend());
            buf.writeUtf(payload.dialogueText());
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static final String ENC_SEP = "\u001E";
    public static final String ENC_SUB = "\u001F";

    public static String encodeText(String key, Object... args) {
        if (args == null || args.length == 0) {
            return key;
        }
        StringBuilder sb = new StringBuilder(key);
        for (Object arg : args) {
            sb.append(ENC_SEP).append(arg == null ? "" : String.valueOf(arg));
        }
        return sb.toString();
    }

    public static String encodeSub(String key, Object... args) {
        if (args == null || args.length == 0) {
            return key;
        }
        StringBuilder sb = new StringBuilder(key);
        for (Object arg : args) {
            sb.append(ENC_SUB).append(arg == null ? "" : String.valueOf(arg));
        }
        return sb.toString();
    }

    public static void handle(OpenNpcDialoguePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (FMLEnvironment.dist.isClient()) {
                ClientHandler.handle(payload);
            }
        });
    }

    public static final class ClientHandler {
        private ClientHandler() {}

        public static String translateEncoded(String raw) {
            if (raw == null || raw.isEmpty()) {
                return raw;
            }
            if (!raw.startsWith("tenseicraft.") && !raw.startsWith("entity.")) {
                return raw;
            }
            String[] parts = raw.split(ENC_SEP, -1);
            if (parts.length == 1) {
                return translateSub(parts[0]);
            }
            Object[] args = new Object[parts.length - 1];
            for (int i = 1; i < parts.length; i++) {
                args[i - 1] = translateSub(parts[i]);
            }
            return I18n.get(parts[0], args);
        }

        private static String translateSub(String raw) {
            if (raw == null || raw.isEmpty()) {
                return "";
            }
            if (!raw.startsWith("tenseicraft.") && !raw.startsWith("entity.")) {
                return raw;
            }
            String[] subParts = raw.split(ENC_SUB, -1);
            if (subParts.length == 1) {
                return I18n.get(subParts[0]);
            }
            Object[] subArgs = new Object[subParts.length - 1];
            for (int i = 1; i < subParts.length; i++) {
                String p = subParts[i];
                subArgs[i - 1] = (p.startsWith("tenseicraft.") || p.startsWith("entity."))
                        ? I18n.get(p)
                        : p;
            }
            return I18n.get(subParts[0], subArgs);
        }

        private static void handle(OpenNpcDialoguePayload payload) {
            OpenNpcDialoguePayload translated = new OpenNpcDialoguePayload(
                    payload.entityId(),
                    translateEncoded(payload.npcName()),
                    payload.npcType(),
                    payload.skinVariant(),
                    payload.rankIndex(),
                    payload.affinity(),
                    payload.isHired(),
                    payload.isHiredByPlayer(),
                    payload.hireRemainingTicks(),
                    payload.isStaying(),
                    payload.workerStatus(),
                    payload.isDevoted(),
                    payload.vassalRank(),
                    payload.isEternalComrade(),
                    payload.stance(),
                    payload.companionReadyToAscend(),
                    translateEncoded(payload.dialogueText())
            );
            Minecraft mc = Minecraft.getInstance();
            if (mc.screen instanceof NpcDialogueScreen screen && screen.getEntityId() == translated.entityId()) {
                screen.updateState(translated);
            } else {
                mc.setScreen(new NpcDialogueScreen(translated));
            }
        }
    }
}
