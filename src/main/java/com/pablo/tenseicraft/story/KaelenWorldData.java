package com.pablo.tenseicraft.story;

import com.pablo.tenseicraft.data.AdventurerRank;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Kaelen's state, shared by the whole world (or server), like ErikaWorldData: there is a single Kaelen living in
 * Ciudad Vega. Stores their stage (rank) and the UUID of the friendly NPC so the spawner never duplicates them.
 * While a duel is running the NPC becomes the boss: its UUID is kept apart so the spawner waits for the duel to end.
 */
public class KaelenWorldData extends SavedData {

    private static final String KEY = "tenseicraft_kaelen";

    /** Kaelen as Rank E adventurer (Act 1). */
    public static final int STAGE_RANK_E = 0;
    /** Kaelen as Rank C adventurer (later acts). */
    public static final int STAGE_RANK_C = 1;
    public static final int MAX_STAGE = STAGE_RANK_C;

    private int stage = STAGE_RANK_E;
    @Nullable
    private UUID kaelenUuid;
    @Nullable
    private UUID duelBossUuid;
    @Nullable
    private BlockPos lastPos;
    private long respawnAt = 0L;

    public static KaelenWorldData get(ServerLevel level) {
        ServerLevel overworld = level.getServer().overworld();
        return overworld.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(KaelenWorldData::new, KaelenWorldData::load), KEY);
    }

    public static KaelenWorldData load(CompoundTag tag, HolderLookup.Provider provider) {
        KaelenWorldData data = new KaelenWorldData();
        data.stage = Math.max(STAGE_RANK_E, Math.min(MAX_STAGE, tag.getInt("Stage")));
        if (tag.hasUUID("Kaelen")) data.kaelenUuid = tag.getUUID("Kaelen");
        if (tag.hasUUID("DuelBoss")) data.duelBossUuid = tag.getUUID("DuelBoss");
        data.lastPos = NbtUtils.readBlockPos(tag, "LastPos").orElse(null);
        data.respawnAt = tag.getLong("RespawnAt");
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        tag.putInt("Stage", stage);
        if (kaelenUuid != null) tag.putUUID("Kaelen", kaelenUuid);
        if (duelBossUuid != null) tag.putUUID("DuelBoss", duelBossUuid);
        if (lastPos != null) tag.put("LastPos", NbtUtils.writeBlockPos(lastPos));
        tag.putLong("RespawnAt", respawnAt);
        return tag;
    }

    // ---- Contract with Gemini ----

    public int getStage() {
        return stage;
    }

    public void setStage(int stage) {
        int clamped = Math.max(STAGE_RANK_E, Math.min(MAX_STAGE, stage));
        if (clamped == this.stage) return;
        this.stage = clamped;
        setDirty();
    }

    public AdventurerRank getKaelenRank() {
        return stage == STAGE_RANK_C ? AdventurerRank.C : AdventurerRank.E;
    }

    @Nullable
    public UUID getKaelenUuid() {
        return kaelenUuid;
    }

    public void setKaelenUuid(@Nullable UUID uuid) {
        this.kaelenUuid = uuid;
        if (uuid != null) {
            this.duelBossUuid = null;
            this.respawnAt = 0L;
        }
        setDirty();
    }

    // ---- Spawner bookkeeping ----

    @Nullable
    public UUID getDuelBossUuid() {
        return duelBossUuid;
    }

    public void setDuelBossUuid(@Nullable UUID uuid) {
        this.duelBossUuid = uuid;
        setDirty();
    }

    @Nullable
    public BlockPos getLastPos() {
        return lastPos;
    }

    public void setLastPos(@Nullable BlockPos pos) {
        if (pos != null && pos.equals(lastPos)) return;
        this.lastPos = pos;
        setDirty();
    }

    public long getRespawnAt() {
        return respawnAt;
    }

    public void setRespawnAt(long tick) {
        this.respawnAt = tick;
        setDirty();
    }
}
