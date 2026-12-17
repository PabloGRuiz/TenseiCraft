package com.pablo.tenseicraft.mobs;

import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.entities.AdventurerNpcEntity;
import com.pablo.tenseicraft.entities.AliceBossEntity;
import com.pablo.tenseicraft.entities.AliceNpcEntity;
import com.pablo.tenseicraft.entities.CinnamorollEntity;
import com.pablo.tenseicraft.entities.ColossalVoidbornEntity;
import com.pablo.tenseicraft.entities.CultistBossEntity;
import com.pablo.tenseicraft.entities.GuildMasterNpcEntity;
import com.pablo.tenseicraft.entities.HornedVoidbornEntity;
import com.pablo.tenseicraft.entities.HornlessVoidbornEntity;
import com.pablo.tenseicraft.entities.MeguNpcEntity;
import com.pablo.tenseicraft.entities.MiraiCaptainNpcEntity;
import com.pablo.tenseicraft.entities.RedfoxBossEntity;
import com.pablo.tenseicraft.entities.RedfoxEntity;
import com.pablo.tenseicraft.entities.ReimuBossEntity;
import com.pablo.tenseicraft.entities.ReimuNpcEntity;
import com.pablo.tenseicraft.entities.RogueMageEntity;
import com.pablo.tenseicraft.entities.ShadowCloneEntity;
import com.pablo.tenseicraft.entities.TownswomanNpcEntity;
import com.pablo.tenseicraft.entities.TrueHeroLeoEntity;
import com.pablo.tenseicraft.entities.UndeadAdventurerBossEntity;
import com.pablo.tenseicraft.entities.VoidbornEntity;
import com.pablo.tenseicraft.entities.VoidbornExecutorEntity;
import com.pablo.tenseicraft.entities.VoidbornLeechEntity;
import com.pablo.tenseicraft.entities.VoidbornStalkerEntity;
import com.pablo.tenseicraft.entities.WindMasterBossEntity;
import com.pablo.tenseicraft.entities.WindMasterNpcEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;

public class MobRankHandler {

    /**
     * Obtains the Threat Level for any entity based on its base stats and lore.
     */
    public static ThreatLevel getThreatLevel(LivingEntity entity) {
        return ThreatLevel.determineThreatLevel(entity);
    }

    public static boolean isBossOrBlacklisted(LivingEntity entity) {
        if (entity == null) return true;
        if (BossScalingHandler.isBoss(entity)) return true;
        if (entity instanceof WitherBoss
                || entity instanceof EnderDragon
                || entity instanceof WindMasterBossEntity
                || entity instanceof UndeadAdventurerBossEntity
                || entity instanceof CultistBossEntity
                || entity instanceof ReimuBossEntity
                || entity instanceof TrueHeroLeoEntity
                || entity instanceof AliceBossEntity
                || entity instanceof RedfoxBossEntity
                || entity instanceof RogueMageEntity
                || entity instanceof ShadowCloneEntity
                || entity instanceof ReimuNpcEntity
                || entity instanceof VoidbornExecutorEntity
                || entity instanceof GuildMasterNpcEntity
                || entity instanceof WindMasterNpcEntity
                || entity instanceof AdventurerNpcEntity
                || entity instanceof TownswomanNpcEntity
                || entity instanceof MeguNpcEntity
                || entity instanceof AliceNpcEntity
                || entity instanceof MiraiCaptainNpcEntity
                || entity instanceof RedfoxEntity
                || entity instanceof CinnamorollEntity
                || entity instanceof VoidbornLeechEntity
                || entity instanceof VoidbornStalkerEntity
                || entity instanceof VoidbornEntity
                || entity instanceof HornlessVoidbornEntity
                || entity instanceof HornedVoidbornEntity
                || entity instanceof ColossalVoidbornEntity) {
            return true;
        }
        return false;
    }

    /**
     * Drop loot multiplier based on Threat Level.
     */
    public static float getLootMultiplier(ThreatLevel threat) {
        if (threat == null) return 1.0f;
        return switch (threat) {
            case GENESIS -> 5.0f;
            case CATASTROPHE -> 4.0f;
            case GRAND_DISASTER -> 3.0f;
            case DISASTER -> 2.5f;
            case CALAMITY -> 2.0f;
            case HAZARD -> 1.75f;
            case A -> 1.6f;
            case B -> 1.5f;
            case C -> 1.25f;
            case D -> 1.15f;
            case E -> 1.05f;
            default -> 1.0f;
        };
    }
}
