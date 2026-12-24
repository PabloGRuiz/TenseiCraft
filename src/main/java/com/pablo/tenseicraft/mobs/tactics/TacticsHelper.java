package com.pablo.tenseicraft.mobs.tactics;

import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.entities.BanditEntity;
import com.pablo.tenseicraft.entities.HornedVoidbornEntity;
import com.pablo.tenseicraft.entities.HornlessVoidbornEntity;
import com.pablo.tenseicraft.entities.OutlawEntity;
import com.pablo.tenseicraft.entities.VoidbornEntity;
import com.pablo.tenseicraft.entities.VoidbornLeechEntity;
import com.pablo.tenseicraft.entities.VoidbornStalkerEntity;
import com.pablo.tenseicraft.mobs.BossScalingHandler;
import com.pablo.tenseicraft.mobs.MobRankHandler;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.monster.AbstractIllager;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ProjectileWeaponItem;

/**
 * Utilidades compartidas para la IA táctica de enemigos (moral, alarma y formación).
 * Centraliza los criterios de elegibilidad, exclusión de jefes, detección de rol
 * (cuerpo a cuerpo vs. a distancia) y claves NBT persistentes.
 */
public final class TacticsHelper {

    // =========================================================================
    // CONSTANTES CONFIGURABLES
    // =========================================================================

    /** Tag de entidad o marca NBT usada por el mod para identificar jefes. */
    public static final String BOSS_TAG = "TenseiBoss";

    /**
     * Si es true, la alarma y el seguimiento de moral agrupan también por familia
     * táctica (ej. bandidos con forajidos, illagers entre sí, Voidborn entre sí).
     * Si es false, solo coordina exactamente el mismo EntityType.
     */
    public static final boolean ALLOW_SAME_FAMILY_COORDINATION = true;

    /** Rango mínimo considerado "rango alto" (A / S / Hazard o superior) para moral. */
    public static final ThreatLevel HIGH_RANK_THRESHOLD = ThreatLevel.A;

    // Claves NBT almacenadas en entity.getPersistentData()
    public static final String NBT_LAST_ALLY_DEATH_TICK = "TenseiTacticsLastAllyDeathTick";
    public static final String NBT_ALLY_DEATH_COUNT = "TenseiTacticsAllyDeathCount";
    public static final String NBT_FLEE_UNTIL_TICK = "TenseiTacticsFleeUntilTick";
    public static final String NBT_FLEE_COOLDOWN_UNTIL = "TenseiTacticsFleeCooldownUntil";
    public static final String NBT_ALARM_COOLDOWN_UNTIL = "TenseiTacticsAlarmCooldownUntil";
    public static final String NBT_FLANK_SIDE = "TenseiTacticsFlankSide";

    private TacticsHelper() {
    }

    /**
     * Comprueba si la entidad es elegible para recibir la IA táctica.
     * Incluye: zombis, esqueletos, illagers, bandidos y Voidborn del mod.
     * Excluye: cualquier jefe (BossScalingHandler.isBoss o tag "TenseiBoss").
     */
    public static boolean isEligibleTacticalMob(Entity entity) {
        if (!(entity instanceof PathfinderMob mob)) {
            return false;
        }
        if (isExcludedBoss(mob)) {
            return false;
        }
        return getTacticalFamily(mob) != TacticalFamily.NONE;
    }

    /**
     * Verifica si la entidad debe excluirse por ser jefe o mini-jefe.
     */
    public static boolean isExcludedBoss(LivingEntity entity) {
        if (entity == null) {
            return true;
        }
        if (BossScalingHandler.isBoss(entity)) {
            return true;
        }
        if (entity.getTags().contains(BOSS_TAG)) {
            return true;
        }
        return entity.getPersistentData().getBoolean(BOSS_TAG);
    }

    /**
     * Determina si el mob combate a distancia (porta arco o ballesta en mano principal o secundaria).
     */
    public static boolean isRangedCombatant(Mob mob) {
        if (mob == null) {
            return false;
        }
        return mob.getMainHandItem().getItem() instanceof ProjectileWeaponItem
                || mob.getOffhandItem().getItem() instanceof ProjectileWeaponItem;
    }

    /**
     * Indica si el mob es de rango alto (A, Hazard/S o superior), lo que reduce
     * su probabilidad de entrar en pánico y huir.
     */
    public static boolean isHighRank(LivingEntity entity) {
        ThreatLevel threat = MobRankHandler.getThreatLevel(entity);
        return threat != null && threat.ordinal() >= HIGH_RANK_THRESHOLD.ordinal();
    }

    /**
     * Indica si el mob está actualmente en estado de huida por moral baja.
     */
    public static boolean isCurrentlyFleeing(Mob mob) {
        if (mob == null || mob.level() == null) {
            return false;
        }
        long fleeUntil = mob.getPersistentData().getLong(NBT_FLEE_UNTIL_TICK);
        return mob.level().getGameTime() < fleeUntil;
    }

    /**
     * Determina si dos mobs pertenecen al mismo tipo o familia táctica para
     * compartir alarmas y moral.
     */
    public static boolean areTacticalAllies(Mob source, Mob candidate) {
        if (source == null || candidate == null || source == candidate) {
            return false;
        }
        if (source.getType() == candidate.getType()) {
            return true;
        }
        if (!ALLOW_SAME_FAMILY_COORDINATION) {
            return false;
        }
        TacticalFamily f1 = getTacticalFamily(source);
        return f1 != TacticalFamily.NONE && f1 == getTacticalFamily(candidate);
    }

    /**
     * Clasifica al mob en una de las familias tácticas soportadas.
     */
    public static TacticalFamily getTacticalFamily(Entity entity) {
        if (entity instanceof Zombie) {
            return TacticalFamily.ZOMBIE;
        }
        if (entity instanceof AbstractSkeleton) {
            return TacticalFamily.SKELETON;
        }
        if (entity instanceof AbstractIllager) {
            return TacticalFamily.ILLAGER;
        }
        if (entity instanceof BanditEntity || entity instanceof OutlawEntity) {
            return TacticalFamily.BANDIT;
        }
        // El Voidborn Stalker queda fuera: es un acechador de terror con su propia IA (huir o flanquear la rompería)
        if (entity instanceof VoidbornStalkerEntity) {
            return TacticalFamily.NONE;
        }
        if (entity instanceof VoidbornEntity
                || entity instanceof VoidbornLeechEntity
                || entity instanceof HornedVoidbornEntity
                || entity instanceof HornlessVoidbornEntity) {
            return TacticalFamily.VOIDBORN;
        }
        return TacticalFamily.NONE;
    }

    public enum TacticalFamily {
        NONE,
        ZOMBIE,
        SKELETON,
        ILLAGER,
        BANDIT,
        VOIDBORN
    }
}
