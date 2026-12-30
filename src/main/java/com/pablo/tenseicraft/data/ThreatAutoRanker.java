package com.pablo.tenseicraft.data;

import com.pablo.tenseicraft.config.RpgServerConfig;
import com.pablo.tenseicraft.mobs.BossScalingHandler;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;

import java.util.List;
import java.util.Locale;

/**
 * Autoasignador estándar de Rango de Amenaza para cualquier mob, propio, vanilla o de otro mod.
 *
 * La referencia es el Zombie vanilla (20 de vida, 3 de daño, 2 de armadura, velocidad 0.23), que vale 1.0 y es rango E.
 * El "poder" de un mob es la media geométrica de cuánto aguanta y cuánto pega comparado con ese zombie:
 *
 *   poder = raíz( (vidaEfectiva / vidaEfectivaZombie) × (daño / 3) × factorVelocidad )
 *
 * Así, un oso con el doble de vida y el doble de daño de un zombie vale 2.0 (rango D) y uno con el triple de todo
 * vale 3.0 (rango C). Se mide siempre con las estadísticas ORIGINALES del mob, antes del escalado de TenseiCraft, y el
 * resultado se guarda en el mob (MOB_RANK + MOB_VARIANT 4) para que no vuelva a medirse con la vida ya multiplicada.
 *
 * Después, el escalado de aparición sube sus estadísticas a la escala del rango (ver {@link ThreatLevel#getTargetHp()}).
 */
public final class ThreatAutoRanker {

    /**
     * Tope estándar para todo mob que NO es de TenseiCraft (vanilla u otros mods, jefes incluidos): Hazard.
     * Los rangos superiores (Calamidad a Génesis) quedan reservados para seres propios con rasgos únicos (p. ej. Leo).
     */
    public static final ThreatLevel FOREIGN_MAX = ThreatLevel.HAZARD;

    /** MOB_VARIANT 4 = rango calculado por este autoasignador y guardado en MOB_RANK. */
    public static final int AUTO_VARIANT = 4;

    private static final double ZOMBIE_HP = 20.0;
    private static final double ZOMBIE_DAMAGE = 3.0;
    private static final double ZOMBIE_ARMOR = 2.0;
    private static final double ZOMBIE_SPEED = 0.23;

    /**
     * Límite superior de poder de cada rango, de F a Catástrofe; por encima del último es Génesis.
     * Zombie = 1.0 (E), mob 2x = D, 3x = C, Devastador (≈4.3) = B, Warden (≈16) = Calamidad.
     */
    private static final double[] UPPER_BOUNDS = {
            0.55,  // F
            1.5,   // E
            2.5,   // D
            4.0,   // C
            7.0,   // B
            12.0,  // A
            20.0,  // Hazard
            35.0,  // Calamity
            60.0,  // Disaster
            100.0, // Grand Disaster
            170.0  // Catastrophe
    };

    private ThreatAutoRanker() {}

    public static double effectiveHealth(double hp, double armor) {
        return hp * (1.0 + Math.max(0.0, armor) * 0.04);
    }

    /** Poder relativo al zombie vanilla. */
    public static double power(double hp, double damage, double armor, double speed) {
        double toughness = effectiveHealth(hp, armor) / effectiveHealth(ZOMBIE_HP, ZOMBIE_ARMOR);
        double offense = Math.max(0.0, damage) / ZOMBIE_DAMAGE;
        double speedFactor = speed > 0.0 ? Math.sqrt(clamp(speed / ZOMBIE_SPEED, 0.6, 1.6)) : 1.0;
        return Math.sqrt(Math.max(0.0, toughness * offense * speedFactor));
    }

    /**
     * Clasificación automática por poder: llega como máximo hasta HAZARD.
     * Los rangos superiores a Hazard (Calamity+) se reservan para seres especiales con rasgos únicos (p. ej. Leo).
     */
    public static ThreatLevel fromPower(double power) {
        ThreatLevel[] vals = ThreatLevel.values();
        int maxAuto = ThreatLevel.HAZARD.ordinal();
        for (int i = 0; i < maxAuto && i < UPPER_BOUNDS.length; i++) {
            if (power < UPPER_BOUNDS[i]) return vals[i];
        }
        return ThreatLevel.HAZARD;
    }

    /** Si tiene sentido darle rango: hostiles, neutrales (osos, lobos...) o cualquier mob que pueda pegar. */
    public static boolean isRankable(LivingEntity entity) {
        if (entity == null || entity instanceof Player) return false;
        if (entity instanceof Enemy || entity instanceof Monster || entity instanceof NeutralMob) return true;
        AttributeInstance dmg = entity.getAttribute(Attributes.ATTACK_DAMAGE);
        return dmg != null && dmg.getBaseValue() > 0.0;
    }

    /** Poder medido con las estadísticas originales del mob (deshace el x3 global y el x10 de jefe). */
    public static double measurePower(LivingEntity entity) {
        double hp = ThreatLevel.getNormalizedMaxHealth(entity);
        double damage = attr(entity, Attributes.ATTACK_DAMAGE);
        var tag = entity.getPersistentData();
        if (tag.getBoolean(BossScalingHandler.NBT_BOSS_SCALED) && tag.contains(BossScalingHandler.NBT_ORIGINAL_HP)) {
            hp = tag.getDouble(BossScalingHandler.NBT_ORIGINAL_HP);
            damage = damage / 2.5;
        }
        if (damage <= 0.0 && (entity instanceof Enemy || entity instanceof Monster)) {
            // Hostiles sin cuerpo a cuerpo (arqueros, magos, explosivos): se los trata como un zombie en ofensiva
            damage = ZOMBIE_DAMAGE;
        }
        return power(hp, damage, attr(entity, Attributes.ARMOR), attr(entity, Attributes.MOVEMENT_SPEED));
    }

    /**
     * Rango por estadísticas, sin mirar listas ni rangos guardados.
     * Regla de vida real: < 1000 HP es como máximo Rango A; >= 1000 HP es Hazard (tope automático).
     */
    public static ThreatLevel measure(LivingEntity entity) {
        if (!isRankable(entity)) return ThreatLevel.F;
        double realHp = entity.getMaxHealth();
        if (realHp >= 1000.0) {
            return ThreatLevel.HAZARD;
        }
        ThreatLevel measured = fromPower(measurePower(entity));
        if (measured.ordinal() >= ThreatLevel.HAZARD.ordinal()) {
            return ThreatLevel.A;
        }
        return measured;
    }

    /**
     * Rango de un jefe de otro mod: su rango medido sube uno por tener mecánicas de jefe, entre A y Hazard.
     */
    public static ThreatLevel bossRank(LivingEntity entity) {
        ThreatLevel measured = fromPower(measurePower(entity)).promote(1);
        if (measured.ordinal() < ThreatLevel.A.ordinal()) return ThreatLevel.A;
        if (measured.ordinal() > ThreatLevel.HAZARD.ordinal()) return ThreatLevel.HAZARD;
        return measured;
    }

    /** Rango forzado en tenseicraft-server.toml ("modid:mob=RANGO" o "modid:*=RANGO"), o null. */
    public static ThreatLevel configOverride(LivingEntity entity) {
        List<? extends String> entries = RpgServerConfig.getThreatOverrides();
        if (entries.isEmpty()) return null;
        ResourceLocation loc = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        if (loc == null) return null;
        String id = loc.toString();
        String wildcard = loc.getNamespace() + ":*";
        ThreatLevel byNamespace = null;
        for (String entry : entries) {
            int eq = entry.indexOf('=');
            if (eq <= 0) continue;
            String key = entry.substring(0, eq).trim().toLowerCase(Locale.ROOT);
            ThreatLevel rank = parse(entry.substring(eq + 1));
            if (rank == null) continue;
            if (key.equals(id)) return rank;
            if (key.equals(wildcard)) byNamespace = rank;
        }
        return byNamespace;
    }

    public static ThreatLevel parse(String value) {
        if (value == null) return null;
        String v = value.trim().toUpperCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
        if (v.startsWith("RANGO_")) v = v.substring(6);
        if (v.startsWith("RANK_")) v = v.substring(5);
        for (ThreatLevel t : ThreatLevel.values()) {
            if (t.name().equals(v)) return t;
        }
        return null;
    }

    public static boolean hasStoredRank(LivingEntity entity) {
        return entity.hasData(ModAttachments.MOB_VARIANT) && entity.getData(ModAttachments.MOB_VARIANT) == AUTO_VARIANT;
    }

    public static ThreatLevel storedRank(LivingEntity entity) {
        ThreatLevel[] vals = ThreatLevel.values();
        int ord = entity.hasData(ModAttachments.MOB_RANK) ? entity.getData(ModAttachments.MOB_RANK) : 0;
        return vals[Math.max(0, Math.min(vals.length - 1, ord))];
    }

    /** True si la entidad pertenece a otro mod o a vanilla (no es de TenseiCraft). */
    public static boolean isForeign(LivingEntity entity) {
        if (entity == null) return false;
        ResourceLocation loc = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        return loc == null || !com.pablo.tenseicraft.TenseiCraftMod.MOD_ID.equals(loc.getNamespace());
    }

    /** Aplica el tope {@link #FOREIGN_MAX} a los mobs ajenos; los propios pasan sin cambios. */
    public static ThreatLevel capForeign(LivingEntity entity, ThreatLevel rank) {
        if (rank == null) return null;
        if (rank.ordinal() > FOREIGN_MAX.ordinal() && isForeign(entity)) return FOREIGN_MAX;
        return rank;
    }

    /** Guarda el rango calculado. No pisa a Raros, Irregulares ni rangos fijados a mano. */
    public static void store(LivingEntity entity, ThreatLevel rank) {
        int variant = entity.hasData(ModAttachments.MOB_VARIANT) ? entity.getData(ModAttachments.MOB_VARIANT) : 0;
        if (variant != 0 && variant != AUTO_VARIANT) return;
        rank = capForeign(entity, rank);
        entity.setData(ModAttachments.MOB_RANK, rank.ordinal());
        entity.setData(ModAttachments.MOB_VARIANT, AUTO_VARIANT);
    }

    private static double attr(LivingEntity entity, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute) {
        AttributeInstance inst = entity.getAttribute(attribute);
        return inst != null ? inst.getValue() : 0.0;
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }
}
