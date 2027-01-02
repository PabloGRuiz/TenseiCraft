package com.pablo.tenseicraft.skills;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.mobs.BossScalingHandler;
import io.redspace.ironsspellbooks.api.events.SpellOnCastEvent;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Pasivas comunes de la segunda tanda: Aspecto poco amenazante, Manos ágiles, Piel curtida, Pulso firme, Mente serena y
 * Último aliento, con sus hazañas. Los valores que consumen otros sistemas están en los métodos públicos.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class PassiveSkillEffects {

    private static final ResourceLocation LAST_BREATH_ID =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "last_breath_shield");
    private static final String TAG_LAST_BREATH_READY = "TenseiLastBreathReadyAt";
    private static final String TAG_LAST_BREATH_END = "TenseiLastBreathEndAt";
    /** Marca para contar una sola vez cada bajada por debajo del 25 %. */
    private static final String TAG_NEAR_DEATH = "TenseiNearDeath";

    private static final int LAST_BREATH_COOLDOWN = 2400;
    private static final int LAST_BREATH_DURATION = 300;
    private static final float LOW_HEALTH = 0.25F;

    /** Cuánto dura la decisión de un mob sobre si nos ignora. */
    private static final int UNNOTICED_TICKS = 600;
    /**
     * Solo los mobs del mundo pueden ignorarnos. Los de invasiones, duelos, exámenes y misiones los crea el mod a mano y
     * no llevan ninguno de estos orígenes.
     */
    private static final Set<MobSpawnType> WORLD_SPAWNS = EnumSet.of(MobSpawnType.NATURAL, MobSpawnType.CHUNK_GENERATION,
            MobSpawnType.SPAWNER, MobSpawnType.TRIAL_SPAWNER, MobSpawnType.STRUCTURE, MobSpawnType.REINFORCEMENT,
            MobSpawnType.JOCKEY, MobSpawnType.PATROL, MobSpawnType.SPAWN_EGG);
    /** Mob → jugador → tick hasta el que vale la decisión (negativo si lo ignora). Solo en el hilo del servidor. */
    private static final Map<Mob, Map<UUID, Long>> NOTICE = new WeakHashMap<>();

    private PassiveSkillEffects() {
    }

    // ------------------------------------------------------------------ valores para otros sistemas

    /** Manos ágiles: +4 / 8 / 12 % de velocidad de ataque. */
    public static double attackSpeedBonus(PlayerRpgData data) {
        return 0.04 * SkillTree.level(data, SkillNode.QUICK_HANDS);
    }

    /** Mente serena: −5 / 10 / 15 % de tiempo de lanzamiento. */
    public static double castTimeReduction(PlayerRpgData data) {
        return 0.05 * SkillTree.level(data, SkillNode.CALM_MIND);
    }

    /** Piel curtida: −3 / 6 / 10 % de daño recibido. */
    public static float damageReduction(PlayerRpgData data) {
        return switch (SkillTree.level(data, SkillNode.TOUGH_SKIN)) {
            case 0 -> 0.0F;
            case 1 -> 0.03F;
            case 2 -> 0.06F;
            default -> 0.10F;
        };
    }

    // ------------------------------------------------------------------ Aspecto poco amenazante

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        if (!(event.getNewAboutToBeSetTarget() instanceof ServerPlayer player)
                || !(event.getEntity() instanceof Mob mob) || !(mob instanceof Enemy)
                || mob.getTarget() == player) return;
        int lv = SkillTree.level(player, SkillNode.UNASSUMING);
        if (lv <= 0 || !WORLD_SPAWNS.contains(mob.getSpawnType()) || BossScalingHandler.isBoss(mob)) return;
        Map<UUID, Long> memory = NOTICE.computeIfAbsent(mob, m -> new HashMap<>());
        // A quien ya golpeamos no se le olvida
        if (mob.getLastHurtByMob() == player) {
            memory.remove(player.getUUID());
            return;
        }
        long now = mob.level().getGameTime();
        Long decision = memory.get(player.getUUID());
        if (decision == null || Math.abs(decision) < now) {
            double chance = lv >= 3 ? 0.50 : lv >= 2 ? 0.30 : 0.10;
            long until = now + UNNOTICED_TICKS;
            decision = mob.getRandom().nextDouble() < chance ? -until : until;
            memory.put(player.getUUID(), decision);
        }
        if (decision < 0) event.setCanceled(true);
    }

    // ------------------------------------------------------------------ Pulso firme

    @SubscribeEvent
    public static void onArrowShot(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || event.loadedFromDisk()
                || !(event.getEntity() instanceof AbstractArrow arrow) || arrow.tickCount > 0
                || !(arrow.getOwner() instanceof ServerPlayer player)) return;
        int lv = SkillTree.level(player, SkillNode.STEADY_AIM);
        if (lv <= 0) return;
        double mult = 1.0 + 0.10 * lv;
        arrow.setDeltaMovement(arrow.getDeltaMovement().scale(mult));
        // En Minecraft el daño de la flecha sale de su velocidad: se compensa para mejorar solo el vuelo
        arrow.setBaseDamage(arrow.getBaseDamage() / mult);
    }

    // ------------------------------------------------------------------ Último aliento y hazañas

    @SubscribeEvent
    public static void onDamagePost(LivingDamageEvent.Post event) {
        LivingEntity victim = event.getEntity();
        if (event.getSource().getEntity() instanceof ServerPlayer shooter && victim != shooter && victim instanceof Enemy) {
            if (event.getSource().getDirectEntity() instanceof AbstractArrow) {
                SkillTree.addDeed(shooter, "arrow_hits", 1);
            } else if (event.getSource().getDirectEntity() == shooter) {
                SkillTree.addDeed(shooter, "melee_hits", 1);
            }
        }
        if (!(victim instanceof ServerPlayer player) || !player.isAlive()) return;
        if (event.getSource().getEntity() instanceof LivingEntity) {
            SkillTree.addDeed(player, "damage_taken", Math.round(event.getNewDamage()));
        }
        CompoundTag pd = player.getPersistentData();
        if (player.getHealth() >= player.getMaxHealth() * LOW_HEALTH || pd.getBoolean(TAG_NEAR_DEATH)) return;
        pd.putBoolean(TAG_NEAR_DEATH, true);
        SkillTree.addDeed(player, "near_death", 1);
        triggerLastBreath(player, pd);
    }

    private static void triggerLastBreath(ServerPlayer player, CompoundTag pd) {
        int lv = SkillTree.level(player, SkillNode.LAST_BREATH);
        long now = player.level().getGameTime();
        AttributeInstance max = player.getAttribute(Attributes.MAX_ABSORPTION);
        if (lv <= 0 || max == null || now < pd.getLong(TAG_LAST_BREATH_READY)) return;
        float shield = 2.0F + 2.0F * lv;
        max.addOrUpdateTransientModifier(new AttributeModifier(LAST_BREATH_ID, shield, AttributeModifier.Operation.ADD_VALUE));
        player.setAbsorptionAmount(player.getAbsorptionAmount() + shield);
        pd.putLong(TAG_LAST_BREATH_READY, now + LAST_BREATH_COOLDOWN);
        pd.putLong(TAG_LAST_BREATH_END, now + LAST_BREATH_DURATION);
        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.35F, 1.6F);
        player.serverLevel().sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.0, player.getZ(),
                16, 0.4, 0.6, 0.4, 0.04);
        player.displayClientMessage(Component.translatable("tenseicraft.skilltree.last_breath"), true);
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 10 != 0) return;
        CompoundTag pd = player.getPersistentData();
        if (pd.getBoolean(TAG_NEAR_DEATH) && player.getHealth() >= player.getMaxHealth() * LOW_HEALTH) {
            pd.remove(TAG_NEAR_DEATH);
        }
        long end = pd.getLong(TAG_LAST_BREATH_END);
        if (end != 0L && player.level().getGameTime() >= end) {
            pd.remove(TAG_LAST_BREATH_END);
            AttributeInstance max = player.getAttribute(Attributes.MAX_ABSORPTION);
            if (max != null && max.removeModifier(LAST_BREATH_ID)) {
                player.setAbsorptionAmount(Math.min(player.getAbsorptionAmount(), player.getMaxAbsorption()));
            }
        }
    }

    @SubscribeEvent
    public static void onSpellCast(SpellOnCastEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SkillTree.addDeed(player, "spells_cast", 1);
        }
    }
}
