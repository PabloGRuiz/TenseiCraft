package com.pablo.tenseicraft.guild;

import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.network.OpenGuildRankingPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Ranking de Aventureros del Gremio.
 *
 * Los jugadores ganan Puntos de Gremio con contratos, exámenes, recompensas y el Gran Encargo.
 * Para que el ranking tenga vida incluso jugando solo, compiten contra 12 aventureros rivales
 * del Gremio cuyos puntos crecen con cada día que pasa en el mundo.
 */
public final class GuildRanking {

    private static final String SAVED_DATA_KEY = "tenseicraft_guild_ranking";
    public static final int TOP_SIZE = 10;

    private record Rival(String name, AdventurerRank rank, int base, int perDay) {}

    private static final Rival[] RIVALS = {
            new Rival("Aldric \"Corazón de Hierro\"", AdventurerRank.A, 4200, 55),
            new Rival("Mirabel la Arquera", AdventurerRank.B, 2600, 40),
            new Rival("Garrick el Errante", AdventurerRank.B, 2100, 34),
            new Rival("Orla la Silenciosa", AdventurerRank.B, 1900, 30),
            new Rival("Hilde Rompemontañas", AdventurerRank.C, 1500, 28),
            new Rival("Celes Lunaplata", AdventurerRank.C, 1300, 22),
            new Rival("Ezra Sombraveloz", AdventurerRank.C, 1150, 24),
            new Rival("Nadia de Vega", AdventurerRank.D, 800, 18),
            new Rival("Rurik Barbarroja", AdventurerRank.D, 650, 15),
            new Rival("Tobías el Novato Eterno", AdventurerRank.E, 350, 6),
            new Rival("Pip \"Dedos Rápidos\"", AdventurerRank.E, 300, 10),
            new Rival("Fenn el Aprendiz", AdventurerRank.F, 80, 5)
    };

    public record Entry(String name, int rankIndex, int points, boolean isPlayer, UUID playerId) {}

    private GuildRanking() {}

    // ------------------------------------------------------------------ Datos persistentes

    public static class RankingData extends SavedData {
        private final Map<UUID, CompoundTag> players = new HashMap<>();

        public static RankingData load(CompoundTag tag, HolderLookup.Provider provider) {
            RankingData data = new RankingData();
            ListTag list = tag.getList("Players", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag p = list.getCompound(i);
                if (p.hasUUID("Id")) {
                    data.players.put(p.getUUID("Id"), p.copy());
                }
            }
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
            ListTag list = new ListTag();
            for (CompoundTag p : players.values()) {
                list.add(p.copy());
            }
            tag.put("Players", list);
            return tag;
        }

        int getPoints(UUID id) {
            CompoundTag p = players.get(id);
            return p == null ? 0 : p.getInt("Points");
        }

        void setPlayer(UUID id, String name, int rankIdx, int points) {
            CompoundTag p = new CompoundTag();
            p.putUUID("Id", id);
            p.putString("Name", name);
            p.putInt("Rank", rankIdx);
            p.putInt("Points", points);
            players.put(id, p);
            setDirty();
        }
    }

    private static RankingData getData(ServerLevel overworld) {
        return overworld.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(RankingData::new, RankingData::load), SAVED_DATA_KEY);
    }

    // ------------------------------------------------------------------ Cálculo del ranking

    private static int rivalPoints(int index, long day) {
        Rival r = RIVALS[index];
        int wobble = (int) Math.floorMod(day * 37L + index * 11L, 23L);
        return r.base() + (int) (r.perDay() * day) + wobble;
    }

    private static List<Entry> buildEntries(ServerLevel overworld) {
        long day = overworld.getGameTime() / 24000L;
        List<Entry> entries = new ArrayList<>();
        for (int i = 0; i < RIVALS.length; i++) {
            entries.add(new Entry(RIVALS[i].name(), RIVALS[i].rank().getIndex(), rivalPoints(i, day), false, null));
        }
        for (Map.Entry<UUID, CompoundTag> e : getData(overworld).players.entrySet()) {
            CompoundTag p = e.getValue();
            entries.add(new Entry(p.getString("Name"), p.getInt("Rank"), p.getInt("Points"), true, e.getKey()));
        }
        entries.sort(Comparator.comparingInt(Entry::points).reversed());
        return entries;
    }

    private static int positionOf(List<Entry> entries, UUID playerId) {
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).isPlayer() && playerId.equals(entries.get(i).playerId())) {
                return i;
            }
        }
        return -1;
    }

    public static int getPoints(ServerPlayer player) {
        if (player.getServer() == null) return 0;
        return getData(player.getServer().overworld()).getPoints(player.getUUID());
    }

    /**
     * Suma Puntos de Gremio, avisa al jugador y celebra si superó a alguien en el ranking.
     */
    public static void award(ServerPlayer player, int points, Component reason) {
        if (player == null || points <= 0 || player.getServer() == null) return;
        ServerLevel overworld = player.getServer().overworld();
        RankingData data = getData(overworld);
        PlayerRpgData rpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
        int rankIdx = rpg != null ? rpg.getRank().getIndex() : 0;

        List<Entry> before = buildEntries(overworld);
        int posBefore = positionOf(before, player.getUUID());

        int total = data.getPoints(player.getUUID()) + points;
        data.setPlayer(player.getUUID(), player.getGameProfile().getName(), rankIdx, total);

        List<Entry> after = buildEntries(overworld);
        int posAfter = positionOf(after, player.getUUID());

        player.sendSystemMessage(Component.translatable("tenseicraft.guild_ranking.points_gained", points, reason, total)
                .withStyle(ChatFormatting.YELLOW));

        boolean improved = posAfter >= 0 && (posBefore < 0 || posAfter < posBefore);
        if (improved && posAfter + 1 < after.size()) {
            Entry passed = after.get(posAfter + 1);
            if (posAfter == 0) {
                player.sendSystemMessage(Component.translatable("tenseicraft.guild_ranking.now_first", passed.name())
                        .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
                player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.2F);
            } else {
                player.sendSystemMessage(Component.translatable("tenseicraft.guild_ranking.overtook", passed.name(), posAfter + 1)
                        .withStyle(ChatFormatting.AQUA));
                player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7F, 1.5F);
            }
        }
    }

    /** Refresca nombre/rango del jugador en el ranking (por ejemplo al abrirlo o tras ascender). */
    public static void touch(ServerPlayer player) {
        if (player.getServer() == null) return;
        RankingData data = getData(player.getServer().overworld());
        PlayerRpgData rpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (rpg == null || !rpg.isGuildRegistered()) return;
        data.setPlayer(player.getUUID(), player.getGameProfile().getName(), rpg.getRank().getIndex(),
                data.getPoints(player.getUUID()));
    }

    public static void openFor(ServerPlayer player) {
        if (player.getServer() == null) return;
        touch(player);
        List<Entry> entries = buildEntries(player.getServer().overworld());
        int selfPos = positionOf(entries, player.getUUID());

        CompoundTag root = new CompoundTag();
        ListTag list = new ListTag();
        for (int i = 0; i < entries.size(); i++) {
            boolean self = (i == selfPos);
            if (i >= TOP_SIZE && !self) continue;
            Entry e = entries.get(i);
            CompoundTag t = new CompoundTag();
            t.putInt("Pos", i + 1);
            t.putString("Name", e.name());
            t.putInt("Rank", e.rankIndex());
            t.putInt("Points", e.points());
            t.putBoolean("Player", e.isPlayer());
            t.putBoolean("Self", self);
            list.add(t);
        }
        root.put("Entries", list);
        root.putInt("Total", entries.size());
        if (selfPos > 0) {
            Entry ahead = entries.get(selfPos - 1);
            root.putString("NextName", ahead.name());
            root.putInt("NextGap", Math.max(1, ahead.points() - entries.get(selfPos).points() + 1));
        }
        PacketDistributor.sendToPlayer(player, new OpenGuildRankingPayload(root));
    }
}
