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
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.entities.BanditEntity;
import com.pablo.tenseicraft.entities.EclipseCultistEntity;
import com.pablo.tenseicraft.reforge.ReforgeManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.AbstractIllager;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;

@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public class MobRankHandler {

    // =========================================================================
    // Equipo reforjado para mobs hostiles de Amenaza B o superior
    // =========================================================================

    /** Marca de "ya revisado" para no reforjar dos veces al recargar el mundo. */
    /** Marca de "equipo ya reforjado"; los mobs con equipo diseñado a mano la ponen para quedar fuera. */
    public static final String TAG_GEAR_DONE = "RpgGearReforged";

    private static final ResourceLocation MOD_GEAR_DMG = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "mob_reforged_gear_damage");
    private static final ResourceLocation MOD_GEAR_HP = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "mob_reforged_gear_health");
    private static final ResourceLocation MOD_GEAR_ARMOR = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "mob_reforged_gear_armor");
    private static final ResourceLocation MOD_GEAR_SPEED = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "mob_reforged_gear_speed");

    private static final EquipmentSlot[] GEAR_SLOTS = {
            EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND,
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    /**
     * Mobs recién aparecidos: el equipo vanilla se asigna DESPUÉS de FinalizeSpawnEvent y el rango se fija en
     * otro handler del mismo evento, así que se procesan al final del tick del servidor.
     */
    private static final List<Mob> PENDING_GEAR = new ArrayList<>();

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFinalizeSpawnQueueGear(FinalizeSpawnEvent event) {
        Mob mob = event.getEntity();
        if (mob == null || mob.level().isClientSide()) return;
        if (!(mob instanceof Enemy || mob instanceof Monster)) return;
        if (mob.getPersistentData().getBoolean(TAG_GEAR_DONE)) return;
        PENDING_GEAR.add(mob);
    }

    @SubscribeEvent
    public static void onServerTickApplyGear(ServerTickEvent.Post event) {
        if (PENDING_GEAR.isEmpty()) return;
        List<Mob> batch = new ArrayList<>(PENDING_GEAR);
        PENDING_GEAR.clear();
        for (Mob mob : batch) {
            if (mob.isRemoved() || !mob.isAlive()) continue;
            try {
                applyReforgedGear(mob);
            } catch (RuntimeException ex) {
                TenseiCraftMod.LOGGER.warn("[MobRankHandler] No se pudo reforjar el equipo de {}: {}",
                        mob.getType(), ex.toString());
            }
        }
    }

    /** Humanoides que, aunque aparezcan sin arma, reciben una para lucir su reforja. */
    private static boolean isHumanoidHostile(Mob mob) {
        return mob instanceof Zombie
                || mob instanceof AbstractSkeleton
                || mob instanceof AbstractPiglin
                || mob instanceof AbstractIllager
                || mob instanceof BanditEntity
                || mob instanceof EclipseCultistEntity;
    }

    /**
     * Reforja el equipo de un mob hostil de rango B o superior. No toca su Rango de Amenaza: el equipo es un
     * poder extra natural del mob. B -> reforja C/B, A -> B/A, Hazard o más -> A/Hazard.
     */
    public static void applyReforgedGear(Mob mob) {
        mob.getPersistentData().putBoolean(TAG_GEAR_DONE, true);
        if (isBossOrBlacklisted(mob)) return;
        if (mob instanceof OwnableEntity ownable && ownable.getOwnerUUID() != null) return; // aliado/domesticado

        ThreatLevel threat = getThreatLevel(mob);
        if (threat == null || threat.ordinal() < ThreatLevel.B.ordinal()) return;

        boolean humanoid = isHumanoidHostile(mob);
        boolean hasGear = false;
        for (EquipmentSlot slot : GEAR_SLOTS) {
            if (!mob.getItemBySlot(slot).isEmpty()) {
                hasGear = true;
                break;
            }
        }
        if (!hasGear && !humanoid) return;

        // Humanoide desarmado: recibe un arma sencilla para que la reforja tenga dónde vivir
        if (humanoid && mob.getMainHandItem().isEmpty() && !(mob instanceof AbstractSkeleton)) {
            mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(
                    mob instanceof AbstractPiglin ? Items.GOLDEN_SWORD : Items.IRON_SWORD));
        }

        RandomSource random = mob.getRandom();
        ThreatLevel low;
        ThreatLevel high;
        if (threat.ordinal() >= ThreatLevel.HAZARD.ordinal()) {
            low = ThreatLevel.A;
            high = ThreatLevel.HAZARD;
        } else if (threat == ThreatLevel.A) {
            low = ThreatLevel.B;
            high = ThreatLevel.A;
        } else {
            low = ThreatLevel.C;
            high = ThreatLevel.B;
        }

        double dmg = 0.0;
        double hp = 0.0;
        double armor = 0.0;
        double speed = 0.0;
        for (EquipmentSlot slot : GEAR_SLOTS) {
            ItemStack stack = mob.getItemBySlot(slot);
            if (stack.isEmpty() || !ReforgeManager.canReforge(stack)) continue;
            ThreatLevel target = random.nextBoolean() ? high : low;
            int guard = 0;
            while (ReforgeManager.getReforgeRankOrdinal(stack) < target.ordinal() && guard++ < 16) {
                if (ReforgeManager.applySuccessfulReforge(stack, random).isEmpty()) break;
            }
            if (ReforgeManager.getReforgeRankOrdinal(stack) < 0) continue;
            mob.setItemSlot(slot, stack);
            // El equipo reforjado no cae al morir: es poder del mob, no botín gratis de rango alto
            mob.setDropChance(slot, 0.0F);
            dmg += ReforgeManager.getStat(stack, ReforgeManager.TAG_DMG);
            hp += ReforgeManager.getStat(stack, ReforgeManager.TAG_HP);
            armor += ReforgeManager.getStat(stack, ReforgeManager.TAG_ARMOR);
            speed += ReforgeManager.getStat(stack, ReforgeManager.TAG_SPEED);
        }

        // Los mobs no leen el NBT de reforja por sí solos: sus bonos se aplican como modificadores permanentes
        addGearModifier(mob, Attributes.ATTACK_DAMAGE, MOD_GEAR_DMG, dmg, AttributeModifier.Operation.ADD_VALUE);
        addGearModifier(mob, Attributes.ARMOR, MOD_GEAR_ARMOR, armor * 0.40, AttributeModifier.Operation.ADD_VALUE);
        addGearModifier(mob, Attributes.MOVEMENT_SPEED, MOD_GEAR_SPEED, Math.min(0.20, speed), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        if (addGearModifier(mob, Attributes.MAX_HEALTH, MOD_GEAR_HP, hp, AttributeModifier.Operation.ADD_VALUE)) {
            mob.setHealth(mob.getMaxHealth());
        }
    }

    private static boolean addGearModifier(Mob mob, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
                                           ResourceLocation id, double value, AttributeModifier.Operation op) {
        if (value <= 0.0) return false;
        AttributeInstance inst = mob.getAttribute(attribute);
        if (inst == null) return false;
        inst.removeModifier(id);
        inst.addPermanentModifier(new AttributeModifier(id, value, op));
        return true;
    }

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
