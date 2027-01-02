package com.pablo.tenseicraft.skills;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.guild.GuildFieldOps;
import com.pablo.tenseicraft.network.DangerWarningPayload;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.Container;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Efectos de los nodos de las ramas comunes y seguimiento de sus hazañas. */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class SkillEffects {

    public static final String TAG_SAFE_FALL = "TenseiSafeFall";
    private static final String TAG_COUNTER_UNTIL = "TenseiCounterUntil";
    private static final String TAG_STREAK = "TenseiStreak";
    private static final String TAG_STREAK_LAST = "TenseiStreakLast";
    private static final String TAG_CHARGE_TICKS = "TenseiChargeTicks";
    private static final String TAG_CHARGED_UNTIL = "TenseiChargedUntil";
    private static final String TAG_DANGER_LAST = "TenseiDangerLast";
    private static final ResourceLocation SHRED_ID = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "counter_armor_shred");

    private static final int STREAK_TIMEOUT = 60;
    private static final int CHARGE_TIME = 20;
    private static final Map<LivingEntity, Long> SHREDDED = new WeakHashMap<>();

    private SkillEffects() {}

    private static PlayerRpgData data(Player p) {
        return p.getData(ModAttachments.PLAYER_RPG_DATA);
    }

    // ------------------------------------------------------------------ valores usados desde otros sistemas

    public static int parryWindowTicks(PlayerRpgData data, int base) {
        int lv = SkillTree.level(data, SkillNode.PARRY);
        return lv >= 3 ? 10 : lv >= 2 ? 8 : base;
    }

    public static int parryStunTicks(PlayerRpgData data, int base) {
        return SkillTree.level(data, SkillNode.PARRY) >= 2 ? 50 : base;
    }

    public static float dodgeCritBonus(Player player, float base) {
        int lv = SkillTree.level(player, SkillNode.PERFECT_DODGE);
        return lv >= 3 ? 1.7F : lv >= 2 ? 1.5F : base;
    }

    /** Parry logrado: cuenta para la hazaña de Contraataque y deja listo el contragolpe. */
    public static void onParry(ServerPlayer player, PlayerRpgData data, boolean perfect) {
        if (perfect) SkillTree.addDeed(player, "perfect_parries", 1);
        if (SkillTree.level(data, SkillNode.COUNTER) >= 1) {
            player.getPersistentData().putLong(TAG_COUNTER_UNTIL, player.level().getGameTime() + 60);
        }
    }

    private static boolean isBlocking(Player player) {
        if (player.isBlocking()) return true;
        if (!player.isUsingItem()) return false;
        ItemStack use = player.getUseItem();
        return use.getItem() instanceof ShieldItem || use.getItem() instanceof SwordItem;
    }

    private static boolean isMeleeWeapon(ItemStack stack) {
        return stack.getItem() instanceof SwordItem || stack.getItem() instanceof AxeItem
                || stack.getItem() instanceof MaceItem || stack.getItem() instanceof TridentItem;
    }

    private static boolean isBehind(Player player, Entity other) {
        Vec3 look = player.getLookAngle().multiply(1, 0, 1).normalize();
        Vec3 to = other.position().subtract(player.position()).multiply(1, 0, 1);
        if (to.lengthSqr() < 1.0E-4) return false;
        return look.dot(to.normalize()) < -0.25;
    }

    // ------------------------------------------------------------------ caídas

    @SubscribeEvent
    public static void onFall(LivingFallEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide()) return;
        CompoundTag pd = player.getPersistentData();
        boolean safe = pd.getBoolean(TAG_SAFE_FALL);
        pd.remove(TAG_SAFE_FALL);
        if (safe && SkillTree.level(player, SkillNode.DOUBLE_JUMP) >= 2) {
            event.setDamageMultiplier(0.0F);
            return;
        }
        int soft = SkillTree.level(player, SkillNode.SOFT_FALL);
        if (soft > 0) {
            event.setDamageMultiplier(event.getDamageMultiplier() * (soft >= 2 ? 0.4F : 0.7F));
        }
    }

    @SubscribeEvent
    public static void onDamagePost(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.isAlive()
                && event.getSource().is(DamageTypeTags.IS_FALL)) {
            SkillTree.addDeed(player, "falls", 1);
        }
    }

    // ------------------------------------------------------------------ combate

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide()) return;
        DamageSource source = event.getSource();

        // El jugador recibe daño: Guardia firme, corta la Racha, cuenta golpes por la espalda
        if (target instanceof ServerPlayer player) {
            if (isBlocking(player)) {
                int guard = SkillTree.level(player, SkillNode.FIRM_GUARD);
                if (guard > 0) event.setAmount(event.getAmount() * (1.0F - 0.10F * guard));
            }
            player.getPersistentData().putInt(TAG_STREAK, 0);
            Entity attacker = source.getEntity();
            if (attacker instanceof LivingEntity && attacker != player && isBehind(player, attacker)) {
                SkillTree.addDeed(player, "back_hits", 1);
            }
        }

        // El jugador golpea cuerpo a cuerpo
        if (!(source.getEntity() instanceof ServerPlayer player) || source.getDirectEntity() != player
                || target == player || source.is(DamageTypeTags.IS_PROJECTILE)) {
            return;
        }
        PlayerRpgData data = data(player);
        if (data == null) return;
        long now = player.level().getGameTime();
        CompoundTag pd = player.getPersistentData();
        float mult = 1.0F;

        // Golpe cargado
        if (pd.getLong(TAG_CHARGED_UNTIL) > now) {
            pd.remove(TAG_CHARGED_UNTIL);
            int lv = SkillTree.level(data, SkillNode.CHARGED_STRIKE);
            if (lv > 0) {
                mult *= lv >= 3 ? 2.2F : lv >= 2 ? 1.9F : 1.6F;
                releaseCharged(player, target, lv, event.getAmount());
            }
        }

        // Contraataque
        if (pd.getLong(TAG_COUNTER_UNTIL) > now) {
            pd.remove(TAG_COUNTER_UNTIL);
            int lv = SkillTree.level(data, SkillNode.COUNTER);
            if (lv > 0) {
                mult *= lv >= 3 ? 2.0F : lv >= 2 ? 1.75F : 1.5F;
                if (lv >= 3) shredArmor(target, now + 60);
                player.serverLevel().playSound(null, target.getX(), target.getY(), target.getZ(),
                        SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0F, 0.8F);
                player.serverLevel().sendParticles(ParticleTypes.CRIT, target.getX(), target.getY() + 1.0, target.getZ(),
                        12, 0.3, 0.4, 0.3, 0.2);
            }
        }

        // Racha (la hazaña cuenta aunque el nodo no esté desbloqueado)
        int streak = now - pd.getLong(TAG_STREAK_LAST) > STREAK_TIMEOUT ? 0 : pd.getInt(TAG_STREAK);
        int sLv = SkillTree.level(data, SkillNode.STREAK);
        if (sLv > 0) {
            int cap = sLv >= 3 ? 10 : sLv >= 2 ? 7 : 5;
            mult *= 1.0F + 0.03F * Math.min(streak, cap);
        }
        streak++;
        pd.putInt(TAG_STREAK, streak);
        pd.putLong(TAG_STREAK_LAST, now);
        SkillTree.recordDeed(player, "streak_record", streak);

        if (mult != 1.0F) event.setAmount(event.getAmount() * mult);
    }

    private static void releaseCharged(ServerPlayer player, LivingEntity target, int lv, float baseAmount) {
        ServerLevel sl = player.serverLevel();
        Vec3 push = target.position().subtract(player.position()).multiply(1, 0, 1).normalize();
        target.knockback(0.9, -push.x, -push.z);
        sl.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.MACE_SMASH_GROUND, SoundSource.PLAYERS, 1.0F, 1.0F);
        sl.sendParticles(ParticleTypes.EXPLOSION, target.getX(), target.getY() + 0.8, target.getZ(), 1, 0, 0, 0, 0);
        if (lv >= 2) {
            if (target instanceof Player tp && tp.isBlocking()) tp.disableShield();
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 4, false, false, false));
        }
        if (lv >= 3) {
            List<LivingEntity> around = sl.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(2.5),
                    e -> e != player && e != target && e instanceof Enemy && e.isAlive());
            for (LivingEntity e : around) {
                e.hurt(player.damageSources().playerAttack(player), baseAmount * 0.5F);
            }
            sl.sendParticles(ParticleTypes.SWEEP_ATTACK, target.getX(), target.getY() + 0.6, target.getZ(), 6, 1.2, 0.2, 1.2, 0);
        }
    }

    private static void shredArmor(LivingEntity target, long untilTick) {
        AttributeInstance armor = target.getAttribute(Attributes.ARMOR);
        if (armor == null) return;
        if (!armor.hasModifier(SHRED_ID)) {
            armor.addTransientModifier(new AttributeModifier(SHRED_ID, -0.5, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        synchronized (SHREDDED) {
            SHREDDED.put(target, untilTick);
        }
    }

    @SubscribeEvent
    public static void onKnockback(LivingKnockBackEvent event) {
        if (event.getEntity() instanceof Player player && !player.level().isClientSide() && isBlocking(player)) {
            int guard = SkillTree.level(player, SkillNode.FIRM_GUARD);
            if (guard > 0) event.setStrength(event.getStrength() * (1.0F - 0.2F * guard));
        }
    }

    // ------------------------------------------------------------------ percepción

    @SubscribeEvent
    public static void onVisibility(LivingEvent.LivingVisibilityEvent event) {
        if (event.getEntity() instanceof Player player && event.getLookingEntity() instanceof Mob) {
            int lv = SkillTree.level(player, SkillNode.SILENT_STEP);
            if (lv > 0) event.modifyVisibility(lv >= 3 ? 0.5 : lv >= 2 ? 0.65 : 0.8);
        }
    }

    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        int lv = SkillTree.level(player, SkillNode.LOOTER_EYE);
        if (lv <= 0) return;
        double chance = 0.05 * lv;
        for (ItemEntity drop : event.getDrops()) {
            ItemStack st = drop.getItem();
            if (st.isStackable() && st.getCount() < st.getMaxStackSize() && player.getRandom().nextDouble() < chance) {
                st.grow(1);
                drop.setItem(st);
            }
        }
    }

    @SubscribeEvent
    public static void onOpenContainer(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        BlockEntity be = event.getLevel().getBlockEntity(event.getPos());
        if (!(be instanceof RandomizableContainer rc) || rc.getLootTable() == null) return;
        SkillTree.addDeed(player, "loot_chests", 1);
        int lv = SkillTree.level(player, SkillNode.LOOTER_EYE);
        if (lv <= 0 || !(be instanceof Container container)) return;
        rc.unpackLootTable(player);
        int rolls = lv >= 3 ? 2 : 1;
        for (int r = 0; r < rolls; r++) {
            if (player.getRandom().nextDouble() >= 0.05 * lv * 2) continue; // 10% / 20% / 30% por tirada
            int size = container.getContainerSize();
            for (int tries = 0; tries < 8; tries++) {
                ItemStack st = container.getItem(player.getRandom().nextInt(size));
                if (!st.isEmpty() && st.isStackable() && st.getCount() < st.getMaxStackSize()) {
                    st.grow(Math.max(1, Math.min(st.getCount(), st.getMaxStackSize() - st.getCount())));
                    container.setChanged();
                    break;
                }
            }
        }
    }

    @SubscribeEvent
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        if (!(event.getNewAboutToBeSetTarget() instanceof ServerPlayer player)) return;
        LivingEntity mob = event.getEntity();
        int lv = SkillTree.level(player, SkillNode.DANGER_SENSE);
        if (lv <= 0 || mob.level().isClientSide()) return;
        double range = lv >= 2 ? 32 : 16;
        if (mob.distanceToSqr(player) > range * range || !isBehind(player, mob)) return;
        long now = player.level().getGameTime();
        if (now - player.getPersistentData().getLong(TAG_DANGER_LAST) < 20) return;
        player.getPersistentData().putLong(TAG_DANGER_LAST, now);
        PacketDistributor.sendToPlayer(player, new DangerWarningPayload(mob.getX(), mob.getZ()));
    }

    // ------------------------------------------------------------------ por tick

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        PlayerRpgData data = data(player);
        if (data == null) return;
        long now = player.level().getGameTime();

        // Golpe cargado: agachado y quieto 1 s con un arma cuerpo a cuerpo
        int charged = SkillTree.level(data, SkillNode.CHARGED_STRIKE);
        if (charged > 0) {
            CompoundTag pd = player.getPersistentData();
            boolean still = player.getDeltaMovement().horizontalDistanceSqr() < 0.0025;
            if (player.isCrouching() && still && isMeleeWeapon(player.getMainHandItem())) {
                int t = pd.getInt(TAG_CHARGE_TICKS) + 1;
                pd.putInt(TAG_CHARGE_TICKS, t);
                if (t == CHARGE_TIME) {
                    pd.putLong(TAG_CHARGED_UNTIL, now + 200);
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.TRIDENT_RIPTIDE_1, SoundSource.PLAYERS, 0.7F, 1.4F);
                    player.displayClientMessage(net.minecraft.network.chat.Component
                            .translatable("tenseicraft.skilltree.charged_ready"), true);
                }
            } else {
                pd.putInt(TAG_CHARGE_TICKS, 0);
            }
            if (pd.getLong(TAG_CHARGED_UNTIL) > now && now % 6 == 0) {
                player.serverLevel().sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY() + 1.0,
                        player.getZ(), 2, 0.3, 0.4, 0.3, 0.02);
            }
        }

        if (now % 20 != 0) return;

        // Rastreo III: resalta a los objetivos de tus contratos a 32 bloques
        if (SkillTree.level(data, SkillNode.TRACKING) >= 3) {
            for (LivingEntity e : player.serverLevel().getEntitiesOfClass(LivingEntity.class,
                    player.getBoundingBox().inflate(32), e -> e.getPersistentData().hasUUID(GuildFieldOps.TAG_OWNER)
                            && player.getUUID().equals(e.getPersistentData().getUUID(GuildFieldOps.TAG_OWNER)))) {
                e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 30, 0, false, false, false));
            }
        }

        // Hazañas de Paso silencioso y Aspecto poco amenazante: bloques recorridos agachado (estadística de Minecraft)
        if (now % 100 == 0 && (!SkillTree.isUnlocked(data, SkillNode.SILENT_STEP)
                || !SkillTree.isUnlocked(data, SkillNode.UNASSUMING))) {
            int cm = player.getStats().getValue(Stats.CUSTOM.get(Stats.CROUCH_ONE_CM));
            SkillTree.setDeed(player, "crouch_blocks", cm / 100);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        synchronized (SHREDDED) {
            if (SHREDDED.isEmpty()) return;
            Iterator<Map.Entry<LivingEntity, Long>> it = SHREDDED.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<LivingEntity, Long> e = it.next();
                LivingEntity le = e.getKey();
                if (le.isRemoved() || le.level().getGameTime() >= e.getValue()) {
                    AttributeInstance armor = le.getAttribute(Attributes.ARMOR);
                    if (armor != null) armor.removeModifier(SHRED_ID);
                    it.remove();
                }
            }
        }
    }
}
