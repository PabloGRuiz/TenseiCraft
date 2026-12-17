package com.pablo.tenseicraft.mobs;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.config.RpgServerConfig;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.entities.BanditEntity;
import com.pablo.tenseicraft.entities.VoidbornEntity;
import com.pablo.tenseicraft.network.SpawnLodestoneVfxPayload;
import com.pablo.tenseicraft.world.dimension.ModDimensions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * Gestor de monstruos "Raros" (ej. Zombie Raro, Hoglin Raro):
 * - Promueve al monstruo exactamente +2 rangos sobre su rango base normal
 *   (ej. Zombie E -> C, Creeper/Blaze D -> B, Hoglin/Enderman C -> A, Ravager B -> HAZARD).
 * - Aplica las estadísticas correspondientes de ese rango superior (HP, Daño, Armadura, Dureza, Velocidad y Empuje).
 * - Emite destellos arcanos de Lodestone y otorga 2.5x experiencia al ser derrotado.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public class RareMobHandler {

    public static final String TAG_RARE = "RpgRareMob";
    public static final String TAG_RARE_THREAT_ORDINAL = "RpgRareThreatOrdinal";

    public static boolean isRare(LivingEntity entity) {
        if (entity == null) return false;
        if (entity.getPersistentData().getBoolean(TAG_RARE)) {
            return true;
        }
        return entity.hasData(ModAttachments.MOB_VARIANT) && entity.getData(ModAttachments.MOB_VARIANT) == 1;
    }

    public static ThreatLevel getRareThreat(LivingEntity entity) {
        if (entity == null) return ThreatLevel.D;
        ThreatLevel[] vals = ThreatLevel.values();
        if (entity.getPersistentData().contains(TAG_RARE_THREAT_ORDINAL)) {
            int ord = entity.getPersistentData().getInt(TAG_RARE_THREAT_ORDINAL);
            return vals[Math.max(0, Math.min(vals.length - 1, ord))];
        }
        if (entity.hasData(ModAttachments.MOB_RANK)) {
            int ord = entity.getData(ModAttachments.MOB_RANK);
            return vals[Math.max(0, Math.min(vals.length - 1, ord))];
        }
        return ThreatLevel.determineBaseThreatLevel(entity).promote(2);
    }

    public static void makeRare(Mob mob) {
        if (mob == null || isRare(mob) || IrregularMobHandler.isIrregular(mob)) {
            return;
        }
        if (MobRankHandler.isBossOrBlacklisted(mob) || mob instanceof VoidbornEntity) {
            return;
        }

        ThreatLevel base = ThreatLevel.determineBaseThreatLevel(mob);
        ThreatLevel promoted = base.promote(2);
        if (promoted.ordinal() < ThreatLevel.D.ordinal()) {
            promoted = ThreatLevel.D;
        }

        mob.getPersistentData().putBoolean(TAG_RARE, true);
        mob.getPersistentData().putInt(TAG_RARE_THREAT_ORDINAL, promoted.ordinal());
        mob.setData(ModAttachments.MOB_RANK, promoted.getRankIndex());
        mob.setData(ModAttachments.MOB_VARIANT, 1);

        // Aplicar todas las stats correspondientes al rango promovido
        AttributeInstance maxHp = mob.getAttribute(Attributes.MAX_HEALTH);
        if (maxHp != null) {
            double finalHp = Math.max(maxHp.getBaseValue(), promoted.getTargetHp());
            maxHp.setBaseValue(finalHp);
            mob.setHealth((float) finalHp);
        }

        AttributeInstance dmg = mob.getAttribute(Attributes.ATTACK_DAMAGE);
        if (dmg != null && dmg.getBaseValue() > 0.0) {
            dmg.setBaseValue(Math.max(dmg.getBaseValue(), promoted.getTargetDamage()));
        }

        AttributeInstance armor = mob.getAttribute(Attributes.ARMOR);
        if (armor != null) {
            armor.setBaseValue(Math.max(armor.getBaseValue(), promoted.getTargetArmor()));
        }

        AttributeInstance toughness = mob.getAttribute(Attributes.ARMOR_TOUGHNESS);
        if (toughness != null) {
            toughness.setBaseValue(Math.max(toughness.getBaseValue(), promoted.getTargetToughness()));
        }

        AttributeInstance speed = mob.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.setBaseValue(speed.getBaseValue() * (1.0 + Math.min(0.24, promoted.getTargetSpeedBonus())));
        }

        AttributeInstance kb = mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (kb != null) {
            kb.setBaseValue(Math.max(kb.getBaseValue(), promoted.getTargetKbResistance()));
        }

        AttributeInstance follow = mob.getAttribute(Attributes.FOLLOW_RANGE);
        if (follow != null) {
            follow.setBaseValue(Math.max(follow.getBaseValue(), 36.0));
        }

        if (mob instanceof BanditEntity bandit) {
            bandit.updateMeasuredRankAndTitle();
        } else {
            mob.setCustomName(Component.translatable("tenseicraft.mob.rare.name", promoted.getBadge(), mob.getType().getDescription()));
            mob.setCustomNameVisible(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onFinalizeSpawn(FinalizeSpawnEvent event) {
        if (event.getSpawnType() == MobSpawnType.CHUNK_GENERATION
                || event.getSpawnType() == MobSpawnType.STRUCTURE) {
            return;
        }

        Mob mob = event.getEntity();
        if (mob == null || mob.level().isClientSide()) {
            return;
        }
        if (!(mob instanceof Enemy || mob instanceof Monster)) {
            return;
        }
        if (MobRankHandler.isBossOrBlacklisted(mob) || mob instanceof VoidbornEntity) {
            return;
        }
        if (isRare(mob) || IrregularMobHandler.isIrregular(mob)) {
            return;
        }

        // Configurable en tenseicraft-server.toml (por defecto 8% Overworld, 14% Nether/End)
        float chance = (mob.level().dimension() == Level.NETHER || mob.level().dimension() == Level.END)
                ? RpgServerConfig.getRareMobNetherEndChance()
                : RpgServerConfig.getRareMobOverworldChance();
        if (ModDimensions.isAbyssRift(mob.level())) {
            chance = 0.0f; // El Abismo ya usa Voidborns e Irregulares
        }

        if (mob.getRandom().nextFloat() < chance) {
            makeRare(mob);
        }
    }

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide() || !mob.isAlive()) {
            return;
        }
        // Salida rápida antes de consultar attachments en todos los mobs del mundo
        if ((mob.tickCount + mob.getId()) % 16 != 0) {
            return;
        }
        if (!isRare(mob)) {
            return;
        }
        if (mob.level() instanceof ServerLevel sl) {
            if (!sl.hasNearbyAlivePlayer(mob.getX(), mob.getY(), mob.getZ(), 32.0)) {
                return;
            }
            ThreatLevel threat = getRareThreat(mob);
            SpawnLodestoneVfxPayload.send(
                    sl,
                    SpawnLodestoneVfxPayload.TYPE_VORTEX_SWIRL,
                    mob.getX(), mob.getY() + mob.getBbHeight() * 0.45, mob.getZ(),
                    0, 0, 0,
                    threat.getAuraColorRgb(),
                    1.1f,
                    6
            );
        }
    }
}
