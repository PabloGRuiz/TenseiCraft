package com.pablo.tenseicraft.mobs;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.entities.ColossalVoidbornEntity;
import com.pablo.tenseicraft.entities.HornedVoidbornEntity;
import com.pablo.tenseicraft.entities.HornlessVoidbornEntity;
import com.pablo.tenseicraft.entities.VoidbornEntity;
import com.pablo.tenseicraft.entities.VoidbornExecutorEntity;
import com.pablo.tenseicraft.entities.VoidbornLeechEntity;
import com.pablo.tenseicraft.world.dimension.AbyssTeleportHelper;
import com.pablo.tenseicraft.world.dimension.ModDimensions;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;

/**
 * Fase 6 del Abismo: los Voidborn son más fuertes en su hogar que fuera de él, y los más peligrosos
 * solo aparecen en las zonas profundas.
 * <ul>
 *   <li>Dentro del Abismo: vida x1.5 y daño x1.25 en la Entrada, subiendo por zona
 *       (en el Corazón, vida x2.1 y daño x1.45). Fuera del Abismo no cambian.</li>
 *   <li>Aparición natural: el Coloso solo desde las Catacumbas (600 bloques) y el Ejecutor
 *       solo desde las Profundidades (1100). El bioma decide además quién puede aparecer.</li>
 *   <li>En Profundidades y Corazón, la mitad de los Voidborn comunes nacen como la variante Mayor (rango A).</li>
 * </ul>
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class AbyssVoidbornScaling {

    public static final ResourceLocation HP_MOD =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "abyss_home_health");
    public static final ResourceLocation DMG_MOD =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "abyss_home_damage");
    private static final String TAG_SCALED = "TenseiAbyssScaled";

    public static final int COLOSSAL_MIN_ZONE = 2;
    public static final int EXECUTOR_MIN_ZONE = 3;
    private static final int GREATER_MIN_ZONE = 3;

    private AbyssVoidbornScaling() {}

    public static boolean isVoidbornKin(Entity e) {
        return e instanceof VoidbornEntity
                || e instanceof VoidbornLeechEntity
                || e instanceof HornedVoidbornEntity
                || e instanceof HornlessVoidbornEntity
                || e instanceof ColossalVoidbornEntity;
    }

    /** Multiplicador de vida (total) del Abismo para la zona dada. */
    public static double healthMultiplier(int zone) {
        return 1.5 + 0.15 * zone;
    }

    /** Multiplicador de daño (total) del Abismo para la zona dada. */
    public static double damageMultiplier(int zone) {
        return 1.25 + 0.05 * zone;
    }

    private static int zoneOf(Entity e) {
        return AbyssTeleportHelper.getZoneIndex(Math.sqrt(e.getX() * e.getX() + e.getZ() * e.getZ()));
    }

    /** Bloquea la aparición natural de los Voidborn de élite fuera de sus zonas profundas. */
    @SubscribeEvent
    public static void onPositionCheck(MobSpawnEvent.PositionCheck event) {
        if (event.getSpawnType() != MobSpawnType.NATURAL) return;
        Entity e = event.getEntity();
        if (!(e.level() instanceof Level level) || !ModDimensions.isAbyssRift(level)) return;
        int zone = AbyssTeleportHelper.getZoneIndex(Math.sqrt(event.getX() * event.getX() + event.getZ() * event.getZ()));
        if (e instanceof ColossalVoidbornEntity && zone < COLOSSAL_MIN_ZONE) {
            event.setResult(MobSpawnEvent.PositionCheck.Result.FAIL);
        } else if (e instanceof VoidbornExecutorEntity && zone < EXECUTOR_MIN_ZONE) {
            event.setResult(MobSpawnEvent.PositionCheck.Result.FAIL);
        }
    }

    /**
     * Prioridad LOW: corre antes del x3 global de vida (LOWEST), que se multiplica encima.
     * Se aplica una sola vez por criatura; los modificadores son permanentes y se guardan con ella.
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (!ModDimensions.isAbyssRift(event.getLevel())) return;
        Entity e = event.getEntity();
        if (!isVoidbornKin(e) || !(e instanceof LivingEntity living)) return;
        if (living.getPersistentData().getBoolean(TAG_SCALED)) return;
        living.getPersistentData().putBoolean(TAG_SCALED, true);

        int zone = zoneOf(living);

        if (zone >= GREATER_MIN_ZONE && living instanceof VoidbornEntity vb
                && !(living instanceof VoidbornExecutorEntity)
                && !vb.isExecutor() && !vb.isRankA()
                && living.getRandom().nextFloat() < 0.5f) {
            vb.applyRankATraits();
            vb.updateNameAndThreatTitle();
            living.setHealth(living.getMaxHealth());
        }

        float prevMax = living.getMaxHealth();
        float ratio = prevMax > 0.0F ? Math.min(1.0F, living.getHealth() / prevMax) : 1.0F;

        AttributeInstance hp = living.getAttribute(Attributes.MAX_HEALTH);
        if (hp != null && !hp.hasModifier(HP_MOD)) {
            hp.addPermanentModifier(new AttributeModifier(HP_MOD, healthMultiplier(zone) - 1.0,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        AttributeInstance dmg = living.getAttribute(Attributes.ATTACK_DAMAGE);
        if (dmg != null && !dmg.hasModifier(DMG_MOD)) {
            dmg.addPermanentModifier(new AttributeModifier(DMG_MOD, damageMultiplier(zone) - 1.0,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        living.setHealth(living.getMaxHealth() * ratio);
    }
}
