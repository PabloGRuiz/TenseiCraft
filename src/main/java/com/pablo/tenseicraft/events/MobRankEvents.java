package com.pablo.tenseicraft.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.StatType;
import com.pablo.tenseicraft.data.ThreatAutoRanker;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.data.ThreatRanked;
import com.pablo.tenseicraft.entities.BanditEntity;
import com.pablo.tenseicraft.entities.SwordSpiritEntity;
import com.pablo.tenseicraft.mobs.BossScalingHandler;
import com.pablo.tenseicraft.mobs.IrregularMobHandler;
import com.pablo.tenseicraft.mobs.MobRankHandler;
import com.pablo.tenseicraft.mobs.RareMobHandler;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;

@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public class MobRankEvents {

    public static final ResourceLocation MOD_GLOBAL_ENTITY_HP_3X =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "global_entity_hp_3x");
    private static final String NBT_GLOBAL_HP_3X_HEALED = "TenseiGlobalHp3xApplied";

    /**
     * Aplica un multiplicador global de x3 de Vida Máxima a TODOS los mobs y jefes (incluyendo True Hero Leo),
     * alargando los combates sin alterar la base que usa ThreatLevel para calcular los rangos de amenaza.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onEntityJoinApplyGlobalHealth3x(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (!(event.getEntity() instanceof LivingEntity living)) return;
        if (living instanceof Player || living instanceof ArmorStand
                || living instanceof SwordSpiritEntity
                || living instanceof com.pablo.tenseicraft.entities.TrueHeroLeoEntity) return;

        AttributeInstance maxHp = living.getAttribute(Attributes.MAX_HEALTH);
        if (maxHp == null) return;

        if (!maxHp.hasModifier(MOD_GLOBAL_ENTITY_HP_3X)) {
            float prevMax = living.getMaxHealth();
            float ratio = (prevMax > 0.0F) ? Math.min(1.0F, living.getHealth() / prevMax) : 1.0F;
            maxHp.addPermanentModifier(new AttributeModifier(
                    MOD_GLOBAL_ENTITY_HP_3X, 2.0D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            if (!living.getPersistentData().getBoolean(NBT_GLOBAL_HP_3X_HEALED)) {
                living.getPersistentData().putBoolean(NBT_GLOBAL_HP_3X_HEALED, true);
                living.setHealth(living.getMaxHealth() * ratio);
            }
        }
    }

    /**
     * Guarda el rango de los mobs que no pasaron por el escalado de aparición (generados con el mundo, estructuras,
     * spawners de otros mods o partidas viejas), para que el rango no cambie después con la vida ya multiplicada.
     */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onEntityJoinStoreThreat(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (!(event.getEntity() instanceof LivingEntity living)) return;
        if (living instanceof ThreatRanked || !ThreatAutoRanker.isRankable(living)) return;
        // Los mobs propios manejan su rango solos (los aventureros usan MOB_RANK para su rango del Gremio)
        ResourceLocation typeId = BuiltInRegistries.ENTITY_TYPE.getKey(living.getType());
        if (typeId != null && TenseiCraftMod.MOD_ID.equals(typeId.getNamespace())) return;
        int variant = living.hasData(ModAttachments.MOB_VARIANT) ? living.getData(ModAttachments.MOB_VARIANT) : 0;
        if (variant != 0) return;

        ThreatLevel rank;
        if (living.getPersistentData().getBoolean("RpgMobScaled") && living.hasData(ModAttachments.MOB_RANK)) {
            // Mob de una partida vieja ya escalado: su rango base se guardó al aparecer
            rank = ThreatAutoRanker.storedRank(living);
        } else if (BossScalingHandler.isBoss(living)) {
            ThreatLevel forced = ThreatAutoRanker.configOverride(living);
            rank = forced != null ? forced : ThreatAutoRanker.bossRank(living);
        } else {
            rank = ThreatLevel.determineBaseThreatLevel(living);
        }
        ThreatAutoRanker.store(living, rank);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFinalizeSpawnScaleMobs(FinalizeSpawnEvent event) {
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
        if (MobRankHandler.isBossOrBlacklisted(mob)
                || IrregularMobHandler.isIrregular(mob)
                || RareMobHandler.isRare(mob)) {
            return;
        }
        if (mob.getPersistentData().getBoolean("RpgMobScaled")) {
            return;
        }

        mob.getPersistentData().putBoolean("RpgMobScaled", true);

        // Rango base medido con las estadísticas originales (antes de escalar) y guardado para no volver a medirlo
        ThreatLevel baseRank = ThreatLevel.determineBaseThreatLevel(mob);
        ThreatAutoRanker.store(mob, baseRank);

        double tier = IrregularMobHandler.computeWorldEffectiveTier(mob.level(), mob.getX(), mob.getY(), mob.getZ());
        double worldBonus = Math.min(0.25, tier * 0.06);

        AttributeInstance maxHp = mob.getAttribute(Attributes.MAX_HEALTH);
        if (maxHp != null) {
            double floorHp = Math.max(maxHp.getBaseValue(), baseRank.getTargetHp() * 0.85);
            double newHp = Math.round(floorHp * (1.0 + worldBonus));
            // Respetar umbrales de vida real (con el x3 global): Rango A < 1000 HP, Hazard entre 1000 y 5000 HP
            if (baseRank == ThreatLevel.A) {
                newHp = Math.min(newHp, 330.0);
            } else if (baseRank == ThreatLevel.HAZARD) {
                newHp = Math.max(334.0, Math.min(newHp, 1666.0));
            }
            maxHp.setBaseValue(newHp);
            mob.setHealth(mob.getMaxHealth());
        }

        AttributeInstance dmg = mob.getAttribute(Attributes.ATTACK_DAMAGE);
        if (dmg != null && dmg.getBaseValue() > 0.0) {
            double floorDmg = Math.max(dmg.getBaseValue(), baseRank.getTargetDamage() * 0.85);
            dmg.setBaseValue(floorDmg * (1.0 + worldBonus * 0.8));
        }

        AttributeInstance armor = mob.getAttribute(Attributes.ARMOR);
        if (armor != null) {
            armor.setBaseValue(Math.max(armor.getBaseValue(), baseRank.getTargetArmor() * 0.85));
        }

        AttributeInstance toughness = mob.getAttribute(Attributes.ARMOR_TOUGHNESS);
        if (toughness != null) {
            toughness.setBaseValue(Math.max(toughness.getBaseValue(), baseRank.getTargetToughness() * 0.8));
        }

        if (mob instanceof BanditEntity bandit) {
            bandit.updateMeasuredRankAndTitle();
        }
    }

    @SubscribeEvent
    public static void onLivingDrops(LivingDropsEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || !(entity instanceof Monster || entity instanceof Enemy || BossScalingHandler.isBoss(entity))) {
            return;
        }

        ThreatLevel threat = MobRankHandler.getThreatLevel(entity);
        float multiplier = MobRankHandler.getLootMultiplier(threat);

        // Luck Stat bonus: +3% drop loot multiplier per point
        Player killer = null;
        if (event.getSource() != null && event.getSource().getEntity() instanceof Player p) {
            killer = p;
        } else if (entity.getKillCredit() instanceof Player p) {
            killer = p;
        } else if (entity.getLastAttacker() instanceof Player p) {
            killer = p;
        }

        if (killer != null) {
            PlayerRpgData data = killer.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null) {
                int luck = data.getTotalStatPoints(killer, StatType.LUCK);
                if (luck > 0) {
                    multiplier += (luck * 0.03f);
                }
            }
        }

        if (multiplier <= 1.0f) {
            return;
        }

        for (ItemEntity drop : event.getDrops()) {
            ItemStack stack = drop.getItem();
            if (stack.isEmpty()) {
                continue;
            }
            int maxStack = stack.getMaxStackSize();
            // Los objetos que no stackean (armas, armaduras, grimorios, accesorios, etc.) NUNCA se multiplican ni superan 1
            if (maxStack <= 1) {
                if (stack.getCount() > 1) {
                    stack.setCount(1);
                    drop.setItem(stack);
                }
                continue;
            }
            int originalCount = stack.getCount();
            float rawCount = originalCount * multiplier;
            int guaranteed = (int) rawCount;
            float remainder = rawCount - guaranteed;
            if (entity.getRandom().nextFloat() < remainder) {
                guaranteed++;
            }
            stack.setCount(Math.min(maxStack, Math.max(1, guaranteed)));
            drop.setItem(stack);
        }
    }

    @SubscribeEvent
    public static void onLivingExperienceDrop(LivingExperienceDropEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || !(entity instanceof Monster || entity instanceof Enemy || BossScalingHandler.isBoss(entity))) {
            return;
        }

        int baseExp = event.getDroppedExperience();

        if (BossScalingHandler.isIronsSpellbooksBoss(entity)) {
            ResourceLocation loc = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
            String path = (loc != null) ? loc.getPath() : "";
            boolean isMajorBoss = "dead_king".equals(path) || "fire_boss".equals(path);
            int boostedExp = isMajorBoss ? Math.max(baseExp * 5, 650) : Math.max(baseExp * 6, 320);
            event.setDroppedExperience(boostedExp);
            return;
        }

        // Irregular mobs drop 4x experience; Rare mobs drop 2.5x experience
        if (IrregularMobHandler.isIrregular(entity)) {
            event.setDroppedExperience(Math.min(250, Math.max(25, baseExp * 4)));
            return;
        }
        if (RareMobHandler.isRare(entity)) {
            event.setDroppedExperience(Math.min(180, Math.max(18, Math.round(baseExp * 2.5f))));
            return;
        }

        ThreatLevel threat = MobRankHandler.getThreatLevel(entity);
        float expMult = 1.0f + Math.min(1.5f, threat.ordinal() * 0.20f);
        if (expMult <= 1.0f) {
            return;
        }

        event.setDroppedExperience(Math.max(1, Math.round(baseExp * expMult)));
    }
}
