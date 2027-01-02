package com.pablo.tenseicraft.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.GreekGod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.StatType;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.entities.AdventurerNpcEntity;
import com.pablo.tenseicraft.entities.BrambiEntity;
import com.pablo.tenseicraft.items.AncientRingItem;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.mobs.BossScalingHandler;
import com.pablo.tenseicraft.mobs.IrregularMobHandler;
import com.pablo.tenseicraft.network.CombatFeedbackPayload;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import com.pablo.tenseicraft.party.PartyManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import top.theillusivec4.curios.api.CuriosApi;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public class CombatEvents {

    // --- Esquive Perfecto (Just Dodge) ---
    private static final String TAG_JUST_DODGE_CRIT_UNTIL = "RpgJustDodgeCritUntil";
    private static final String TAG_JUST_DODGE_COOLDOWN = "RpgJustDodgeCooldownUntil";
    private static final int JUST_DODGE_COOLDOWN_TICKS = 30;
    private static final int JUST_DODGE_CRIT_TICKS = 60;
    private static final float JUST_DODGE_CRIT_BONUS = 1.35f;

    // --- Parry Perfecto (ventana de 6 ticks desde que se alza el escudo o la espada) ---
    private static final String TAG_BLOCK_START = "RpgBlockStartTick";
    private static final String TAG_PARRY_VULNERABLE_UNTIL = "RpgParryVulnerableUntil";
    private static final int PERFECT_PARRY_WINDOW_TICKS = 6;
    private static final int PERFECT_PARRY_STUN_TICKS = 30;
    private static final int PERFECT_PARRY_VULNERABLE_TICKS = 60;
    private static final double PERFECT_PARRY_STUN_RANGE = 6.0;
    private static final float PARRY_VULNERABLE_MULT = 1.40f;

    /** Críticos del golpe en curso (id de víctima → 1 crítico, 2 super-crítico), para el número flotante en Post. */
    private static final Map<Integer, Integer> PENDING_CRITS = new HashMap<>();

    /**
     * 1. EVASION & DEFLECTION
     * - I-Frames: Complete damage immunity during 360 Dash/Dodge
     * - Fortitude: Chance to deflect incoming projectiles
     */
    @SubscribeEvent
    public static void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide()) {
            return;
        }

        // --- NO FUEGO AMIGO PARA MIEMBROS DE LA PARTY Y COMPAÑEROS ---
        DamageSource damageSource = event.getSource();
        Entity attackerEntity = damageSource.getEntity();
        if (attackerEntity != null && PartyManager.isAllied(attackerEntity, target)) {
            event.setCanceled(true);
            return;
        }
        Entity directEntity = damageSource.getDirectEntity();
        if (directEntity != null && PartyManager.isAllied(directEntity, target)) {
            event.setCanceled(true);
            return;
        }

        if (!(target instanceof Player player)) {
            return;
        }

        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null) {
            return;
        }

        // --- I-FRAME EVASION CHECK (Action Game Dodge) ---
        long currentTick = player.level().getGameTime();
        if (data.isDashing(currentTick)) {
            event.setCanceled(true);

            if (player.level() instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(
                        ParticleTypes.SWEEP_ATTACK,
                        player.getX(), player.getY() + 0.8, player.getZ(),
                        1, 0.0, 0.0, 0.0, 0.0
                );
                serverLevel.sendParticles(
                        ParticleTypes.POOF,
                        player.getX(), player.getY() + 1.0, player.getZ(),
                        4, 0.2, 0.2, 0.2, 0.05
                );
                serverLevel.playSound(
                        null,
                        player.getX(), player.getY(), player.getZ(),
                        SoundEvents.PLAYER_ATTACK_NODAMAGE,
                        SoundSource.PLAYERS,
                        1.0f,
                        1.8f
                );
            }

            player.displayClientMessage(
                    Component.translatable("tenseicraft.combat.perfect_dodge").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD),
                    true
            );
            if (player instanceof ServerPlayer dodgePlayer) {
                tryJustDodge(dodgePlayer, data, damageSource, currentTick);
            }
            return;
        }

        // --- PERFECT PARRY CHECK (Shield Parry or Sword Block Parry ONLY; weapon clash removed) ---
        // Shield or Sword block parry: player raised shield or sword within the last 8 ticks (0.4s)
        boolean isUsingShield = player.isBlocking() || (player.isUsingItem() && isParryItem(player.getUseItem()));
        boolean shieldParry = isUsingShield && player.getTicksUsingItem() <= 8;

        Entity attacker = event.getSource().getEntity();
        boolean facingAttacker = true;
        if (attacker != null) {
            Vec3 playerLook = player.getLookAngle();
            Vec3 toAttacker = attacker.position().subtract(player.position()).normalize();
            facingAttacker = playerLook.dot(toAttacker) > -0.2; // Frontal arc
        }

        // Parry Perfecto: golpe recibido en los primeros 6 ticks del bloqueo → anula el 100% sin tirada de azar
        long blockStart = player.getPersistentData().getLong(TAG_BLOCK_START);
        boolean isAttack = attacker != null || damageSource.getDirectEntity() != null;
        if (isUsingShield && facingAttacker && isAttack && blockStart > 0L
                && currentTick - blockStart <= com.pablo.tenseicraft.skills.SkillEffects.parryWindowTicks(data, PERFECT_PARRY_WINDOW_TICKS)
                && !damageSource.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                && player instanceof ServerPlayer parryPlayer) {
            event.setCanceled(true);
            performPerfectParry(parryPlayer, data, attacker, currentTick);
            return;
        }

        if (shieldParry && facingAttacker) {
            // PROBABILIDAD DE PARRY BASADA EN DESTREZA:
            // Base 15% + 1.2% por punto de Destreza (+ bono de Atenea), tope máximo del 80% (95% con Atenea)
            int dex = (data != null) ? data.getMobilityDexterity(player) : 0;
            boolean hasAthena = data != null && data.hasDivineGodBlessingUnlocked()
                    && data.getPatronGod() == GreekGod.ATHENA;
            int athenaTier = hasAthena ? GreekGod.getBlessingTier(data.getRank()) : 0;
            float athenaParryBonus = hasAthena ? (athenaTier == 1 ? 0.10f : (athenaTier == 2 ? 0.15f : 0.20f)) : 0.0f;
            float parryChance = Math.min(hasAthena ? 0.95f : 0.80f, 0.15f + (dex * 0.012f) + athenaParryBonus);
            boolean parrySuccess = player.getRandom().nextFloat() < parryChance;

            if (parrySuccess) {
                event.setCanceled(true);
                if (player instanceof ServerPlayer parrySp) {
                    com.pablo.tenseicraft.skills.SkillEffects.onParry(parrySp, data, false);
                }

                if (hasAthena) {
                    float manaGain = athenaTier == 1 ? 10.0f : (athenaTier == 2 ? 15.0f : 20.0f);
                    data.regenerateMana(player, manaGain);
                    player.addEffect(new MobEffectInstance(
                            MobEffects.DAMAGE_RESISTANCE, 80, 0, false, false, true));
                    if (player instanceof ServerPlayer sp) {
                        ModNetworking.syncMana(sp);
                    }
                }

                if (player.level() instanceof ServerLevel serverLevel) {
                    serverLevel.playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                            SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1.2f, 1.6f);
                    serverLevel.playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                            SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.8f, 1.8f);
                    serverLevel.playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                            SoundEvents.TRIDENT_HIT, SoundSource.PLAYERS, 1.0f, 1.5f);

                    serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                            player.getX(), player.getY() + 1.0, player.getZ(),
                            16, 0.3, 0.3, 0.3, 0.15);
                    serverLevel.sendParticles(ParticleTypes.CRIT,
                            player.getX(), player.getY() + 1.0, player.getZ(),
                            10, 0.2, 0.2, 0.2, 0.1);
                    serverLevel.sendParticles(ParticleTypes.FLASH,
                            player.getX(), player.getY() + 1.0, player.getZ(),
                            1, 0, 0, 0, 0);
                    serverLevel.sendParticles(ParticleTypes.SWEEP_ATTACK,
                            player.getX(), player.getY() + 0.8, player.getZ(),
                            1, 0, 0, 0, 0);
                }

                player.displayClientMessage(
                        Component.translatable("tenseicraft.combat.perfect_parry"),
                        true
                );

                // Rotura de Postura (Stagger) on attacker for 2 seconds (40 ticks)
                if (attacker instanceof LivingEntity livingAttacker) {
                    livingAttacker.getPersistentData().putLong("RpgStaggerUntilTick", currentTick + 40);
                    livingAttacker.setDeltaMovement(0, 0, 0);
                    livingAttacker.hurtMarked = true;
                    livingAttacker.addEffect(new MobEffectInstance(
                            MobEffects.MOVEMENT_SLOWDOWN, 40, 9, false, false, false));
                    livingAttacker.addEffect(new MobEffectInstance(
                            MobEffects.WEAKNESS, 40, 9, false, false, false));
                }
                return;
            }
        }

        DamageSource source = event.getSource();
        boolean isProjectile = source.is(DamageTypeTags.IS_PROJECTILE) || source.getDirectEntity() instanceof Projectile;

        // --- SWORD BLOCKING DAMAGE MITIGATION (Classic Sword Block) ---
        if (player.isUsingItem() && player.getUseItem().getItem() instanceof SpiritualSwordItem) {
            Vec3 playerLook = player.getLookAngle();
            Vec3 toDamage = null;
            if (attacker != null) {
                toDamage = attacker.position().subtract(player.position()).normalize();
            } else if (source.getDirectEntity() != null) {
                toDamage = source.getDirectEntity().position().subtract(player.position()).normalize();
            }

            boolean isFrontal = toDamage == null || playerLook.dot(toDamage) > -0.1;
            if (isFrontal) {
                player.getPersistentData().putLong("RpgLastSwordBlockTick", currentTick);

                // Block 65% of damage (Baluarte blocks 80%)
                SpiritualSwordItem.BladeStyle style = SpiritualSwordItem.getBladeStyle(player.getUseItem());
                float reductionRatio = (style == SpiritualSwordItem.BladeStyle.BULWARK) ? 0.80f : 0.65f;
                float originalDmg = event.getAmount();
                float blockedDmg = originalDmg * reductionRatio;
                float finalDmg = Math.max(0.5f, originalDmg - blockedDmg);
                if (player instanceof ServerPlayer blockPlayer) {
                    com.pablo.tenseicraft.skills.SkillTree.addDeed(blockPlayer, "blocked_damage", Math.round(blockedDmg));
                }
                event.setAmount(finalDmg);

                // Reduce durability on the sword (clamped by SpiritualSwordItem.setDamage so it never breaks)
                player.getUseItem().hurtAndBreak(1, player, LivingEntity.getSlotForHand(player.getUsedItemHand()));

                // Audio & particle feedback
                if (player.level() instanceof ServerLevel serverLevel) {
                    serverLevel.playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                            SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.9f, 1.4f);
                    serverLevel.sendParticles(ParticleTypes.CRIT, player.getX(), player.getY() + 1.0, player.getZ(),
                            6, 0.2, 0.2, 0.2, 0.05);

                    // Elemental burst on block if sword has an element
                    SpiritualSwordItem.BladeElement element = SpiritualSwordItem.getBladeElement(player.getUseItem());
                    if (element != SpiritualSwordItem.BladeElement.NONE) {
                        SpiritualSwordItem.spawnHeldElementalAura(serverLevel, player, element);
                    }
                }

                if (isProjectile && source.getDirectEntity() instanceof Projectile projectile) {
                    projectile.setDeltaMovement(projectile.getDeltaMovement().scale(-0.4).add(0, 0.15, 0));
                }
            }
        }

        // --- BULWARK PASSIVE: BARRERA ÉGIDA DE MANÁ (When hit below 45% HP while holding Bulwark Sword) ---
        ItemStack mainSword = player.getMainHandItem();
        if (mainSword.getItem() instanceof SpiritualSwordItem
                && SpiritualSwordItem.getBladeStyle(mainSword) == SpiritualSwordItem.BladeStyle.BULWARK
                && (player.getHealth() - event.getAmount() <= player.getMaxHealth() * 0.45f)) {
            long lastBarrier = player.getPersistentData().getLong("RpgBulwarkBarrierCooldown");
            if (currentTick - lastBarrier >= 160 && data.consumeMana(player, 4.0f)) {
                player.getPersistentData().putLong("RpgBulwarkBarrierCooldown", currentTick);
                event.setAmount(event.getAmount() * 0.55f);
                player.addEffect(new MobEffectInstance(
                        MobEffects.ABSORPTION, 100, 0, false, false, true));
                if (player instanceof ServerPlayer sp) {
                    ModNetworking.syncMana(sp);
                    sp.serverLevel().sendParticles(ParticleTypes.ENCHANTED_HIT, sp.getX(), sp.getY() + 1.0, sp.getZ(), 20, 0.4, 0.5, 0.4, 0.1);
                    sp.serverLevel().playSound(null, sp.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.8f, 1.5f);
                }
            }
        }

        if (!isProjectile) {
            return;
        }

        int fortPoints = data.getTotalStatPoints(player, StatType.FORTITUDE);
        if (fortPoints <= 0) {
            return;
        }

        // 0.7% per fortitude point, max 70%
        double deflectChance = Math.min(0.70, fortPoints * 0.007);
        if (player.getRandom().nextDouble() < deflectChance) {
            // Deflect successful!
            event.setCanceled(true);

            // Audio-visual feedback
            if (player.level() instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(ParticleTypes.CRIT, player.getX(), player.getY() + 1.0, player.getZ(), 12, 0.3, 0.3, 0.3, 0.15);
                serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY() + 1.0, player.getZ(), 8, 0.2, 0.2, 0.2, 0.1);
            }
            player.level().playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                    SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1.0f, 1.3f);

            // Deflect projectile velocity
            Entity direct = source.getDirectEntity();
            if (direct instanceof Projectile projectile) {
                projectile.setDeltaMovement(projectile.getDeltaMovement().scale(-0.5).add(0, 0.2, 0));
            }
        }
    }

    /** Escudos (vanilla o de otros mods) y espadas espirituales, que se bloquean con clic derecho. */
    private static boolean isParryItem(ItemStack stack) {
        return stack.is(Items.SHIELD) || stack.getItem() instanceof ShieldItem
                || stack.getItem() instanceof SpiritualSwordItem;
    }

    /** Guarda el tick exacto en que el jugador alza el escudo o la espada, para la ventana del Parry Perfecto. */
    @SubscribeEvent
    public static void onUseItemStart(LivingEntityUseItemEvent.Start event) {
        if (event.getEntity() instanceof ServerPlayer player && isParryItem(event.getItem())) {
            player.getPersistentData().putLong(TAG_BLOCK_START, player.level().getGameTime());
        }
    }

    /**
     * Esquive Perfecto: un ataque anulado por los I-Frames del dash devuelve el maná, reduce a la mitad el cooldown
     * del dash y deja listo un crítico garantizado (+35%) durante 3 s. Solo cuenta si el daño viene de un atacante.
     */
    private static void tryJustDodge(ServerPlayer player, PlayerRpgData data, DamageSource source, long currentTick) {
        if (!(source.getEntity() instanceof LivingEntity) || source.getEntity() == player) return;
        CompoundTag pd = player.getPersistentData();
        if (currentTick < pd.getLong(TAG_JUST_DODGE_COOLDOWN)) return;

        pd.putLong(TAG_JUST_DODGE_COOLDOWN, currentTick + JUST_DODGE_COOLDOWN_TICKS);
        pd.putLong(TAG_JUST_DODGE_CRIT_UNTIL, currentTick + JUST_DODGE_CRIT_TICKS);
        // Esquive perfecto III: medio segundo extra de invulnerabilidad
        if (com.pablo.tenseicraft.skills.SkillTree.level(data, com.pablo.tenseicraft.skills.SkillNode.PERFECT_DODGE) >= 3) {
            data.extendDashIFrames(currentTick + 10);
        }
        data.addMana(player, PlayerRpgData.DASH_MANA_COST);
        data.scaleDashCooldown(currentTick, player, 0.5D);
        ModNetworking.syncMana(player);
        ModNetworking.syncToPlayer(player);

        ServerLevel sl = player.serverLevel();
        sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.4f, 1.6f);
        sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.5f, 1.9f);
        CombatFeedbackPayload.sendScreenFlash(player, 0x55EEFF, 0.42F, 12);
        CombatFeedbackPayload.sendCameraShake(player, 0.40F, 8);
        CombatFeedbackPayload.sendFloatingText(sl, player.getX(), player.getY() + 2.1, player.getZ(),
                Component.translatable("tenseicraft.feedback.just_dodge").getString(), 0x66FFFF, 1.4F);
    }

    /** Parry Perfecto: el golpe ya se ha anulado; aturde y deja vulnerable al atacante si está cerca. */
    public static void performPerfectParry(ServerPlayer player, PlayerRpgData data, Entity attacker, long currentTick) {
        com.pablo.tenseicraft.skills.SkillEffects.onParry(player, data, true);
        com.pablo.tenseicraft.skills.UniqueEffects.onPerfectParry(player);
        final int PERFECT_PARRY_STUN_TICKS = com.pablo.tenseicraft.skills.SkillEffects.parryStunTicks(data, CombatEvents.PERFECT_PARRY_STUN_TICKS);
        // Bendición de Atenea: misma recompensa que el parry normal
        if (data.hasDivineGodBlessingUnlocked() && data.getPatronGod() == GreekGod.ATHENA) {
            int athenaTier = GreekGod.getBlessingTier(data.getRank());
            data.regenerateMana(player, athenaTier == 1 ? 10.0f : (athenaTier == 2 ? 15.0f : 20.0f));
            player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 80, 0, false, false, true));
            ModNetworking.syncMana(player);
        }

        if (attacker instanceof LivingEntity living && living != player
                && living.distanceToSqr(player) <= PERFECT_PARRY_STUN_RANGE * PERFECT_PARRY_STUN_RANGE) {
            living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, PERFECT_PARRY_STUN_TICKS, 3, false, false, false));
            living.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, PERFECT_PARRY_STUN_TICKS, 1, false, false, false));
            living.getPersistentData().putLong(TAG_PARRY_VULNERABLE_UNTIL, currentTick + PERFECT_PARRY_VULNERABLE_TICKS);
            // Mantiene el Golpe de Remate del parry clásico mientras dure el aturdimiento
            living.getPersistentData().putLong("RpgStaggerUntilTick", currentTick + PERFECT_PARRY_STUN_TICKS);
            living.setDeltaMovement(0, living.getDeltaMovement().y, 0);
            living.hurtMarked = true;
            if (living instanceof com.pablo.tenseicraft.aureon.AureonFighterEntity fighter) fighter.onPerfectlyParried();
        }

        ServerLevel sl = player.serverLevel();
        SpawnVfx3dPayload.sendShockwave(sl, player.getX(), player.getY() + 0.9, player.getZ(), 0xFFD955, 3.6F, 16);
        sl.playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 0.9f, 1.7f);
        sl.playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                SoundEvents.TRIDENT_RETURN, SoundSource.PLAYERS, 1.2f, 1.2f);
        CombatFeedbackPayload.sendCameraShake(player, 0.65F, 10);
        CombatFeedbackPayload.sendScreenFlash(player, 0xFFE066, 0.45F, 12);
        CombatFeedbackPayload.sendFloatingText(sl, player.getX(), player.getY() + 2.1, player.getZ(),
                Component.translatable("tenseicraft.feedback.perfect_parry").getString(), 0xFFD955, 1.45F);
        player.displayClientMessage(Component.translatable("tenseicraft.combat.perfect_parry_timed"), true);
    }

    /** Números de daño flotantes en los golpes de los jugadores (dorados y más grandes si fue crítico). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDamagePost(LivingDamageEvent.Post event) {
        LivingEntity victim = event.getEntity();
        Integer crit = PENDING_CRITS.remove(victim.getId());
        if (!(event.getSource().getEntity() instanceof ServerPlayer player) || player == victim
                || !(victim.level() instanceof ServerLevel sl)) {
            return;
        }
        float damage = event.getNewDamage();
        if (damage < 0.05f) return;

        String amount = damage < 10.0f
                ? String.format(Locale.ROOT, "%.1f", damage)
                : String.valueOf(Math.round(damage));
        double x = victim.getX() + (sl.random.nextDouble() - 0.5) * 0.6;
        double y = victim.getY() + victim.getBbHeight() * 0.8 + 0.25;
        double z = victim.getZ() + (sl.random.nextDouble() - 0.5) * 0.6;
        if (crit == null) {
            CombatFeedbackPayload.sendFloatingText(sl, x, y, z, amount, 0xD8D8D8, 0.95F);
        } else if (crit == 2) {
            CombatFeedbackPayload.sendFloatingText(sl, x, y, z, "✦✦ " + amount, 0xFFAA22, 1.35F);
        } else {
            CombatFeedbackPayload.sendFloatingText(sl, x, y, z, "✦ " + amount, 0xFFD733, 1.35F);
        }
    }

    @SubscribeEvent
    public static void onPlayerAttackEntity(AttackEntityEvent event) {
        Player player = event.getEntity();
        Entity target = event.getTarget();
        if (target != null && PartyManager.isAllied(player, target)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onLivingChangeTarget(LivingChangeTargetEvent event) {
        LivingEntity newTarget = event.getNewAboutToBeSetTarget();
        if (newTarget != null) {
            LivingEntity entity = event.getEntity();
            if (PartyManager.isAllied(entity, newTarget)) {
                event.setNewAboutToBeSetTarget(null);
                event.setCanceled(true);
            }
        }
    }

    /**
     * 2. DAMAGE MODIFIERS:
     * - DEXTERITY: Boost ranged projectile damage (+4% per point).
     * - RIPOSTE (GOLPE DE REMATE): Brutal critical damage against Staggered enemies!
     */
    @SubscribeEvent
    public static void onLivingDamagePre(LivingDamageEvent.Pre event) {
        DamageSource source = event.getSource();
        Entity attacker = source.getEntity();
        Entity direct = source.getDirectEntity();
        LivingEntity victim = event.getEntity();

        // Bloquear daño de barrido/ataques si son aliados en la party
        if (attacker != null && PartyManager.isAllied(attacker, victim)) {
            event.setNewDamage(0.0f);
            return;
        }
        if (direct != null && PartyManager.isAllied(direct, victim)) {
            event.setNewDamage(0.0f);
            return;
        }

        // Invulnerabilidad total durante la cinemática de Resonancia Espiritual o Forma Primordial
        if (victim instanceof Player victimPlayer) {
            PlayerRpgData victimData = victimPlayer.getData(ModAttachments.PLAYER_RPG_DATA);
            long gTime = victim.level().getGameTime();
            if (victimData != null && (victimData.isSpiritualResonanceCinematicActive(gTime)
                    || victimData.isPrimordialCinematicActive(gTime))) {
                event.setNewDamage(0.0f);
                return;
            }
        }

        // --- DEFENSA DE BRASAS DE BRAMBI ---
        // Si un enemigo golpea a su dueño o a un aliado, Brambi contraataca con un cabezazo ardiente
        if (attacker instanceof LivingEntity livingAttacker && !victim.level().isClientSide()) {
            List<BrambiEntity> brambis = victim.level().getEntitiesOfClass(
                    BrambiEntity.class,
                    victim.getBoundingBox().inflate(8.0D),
                    b -> b.isAlive() && !b.isOrderedToSit() && PartyManager.isAllied(b, victim)
            );
            for (var b : brambis) {
                if (b.triggerEmberDefense(livingAttacker)) {
                    break;
                }
            }
        }

        // Vulnerable tras un Parry Perfecto: +40% de daño recibido durante 3 s
        if (victim.getPersistentData().getLong(TAG_PARRY_VULNERABLE_UNTIL) > victim.level().getGameTime()) {
            event.setNewDamage(event.getNewDamage() * PARRY_VULNERABLE_MULT);
        }

        // Check for Riposte against Staggered target
        boolean isRiposte = false;
        if (attacker instanceof ServerPlayer player) {
            long currentTick = victim.level().getGameTime();
            long staggerUntil = victim.getPersistentData().getLong("RpgStaggerUntilTick");

            if (staggerUntil > currentTick) {
                isRiposte = true;
                // Consume Stagger state
                victim.getPersistentData().remove("RpgStaggerUntilTick");
                victim.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
                victim.removeEffect(MobEffects.WEAKNESS);

                PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
                int dex = (data != null) ? data.getMobilityDexterity(player) : 0;
                int fort = (data != null) ? data.getTotalStatPoints(player, StatType.FORTITUDE) : 0;
                float riposteMult = 2.5f + (dex * 0.05f) + (fort * 0.025f);

                event.setNewDamage(event.getNewDamage() * riposteMult);

                ServerLevel serverLevel = player.serverLevel();
                serverLevel.playSound(null, victim.getX(), victim.getY() + 1.0, victim.getZ(),
                        SoundEvents.TRIDENT_THUNDER.value(), SoundSource.PLAYERS, 1.3f, 1.1f);
                serverLevel.playSound(null, victim.getX(), victim.getY() + 1.0, victim.getZ(),
                        SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.2f, 0.85f);
                serverLevel.playSound(null, victim.getX(), victim.getY() + 1.0, victim.getZ(),
                        SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 0.7f, 1.6f);

                serverLevel.sendParticles(ParticleTypes.SWEEP_ATTACK, victim.getX(), victim.getY() + 1.0, victim.getZ(), 2, 0.1, 0.1, 0.1, 0.0);
                serverLevel.sendParticles(ParticleTypes.FLASH, victim.getX(), victim.getY() + 1.0, victim.getZ(), 1, 0, 0, 0, 0);
                serverLevel.sendParticles(ParticleTypes.EXPLOSION, victim.getX(), victim.getY() + 0.8, victim.getZ(), 1, 0, 0, 0, 0);
                serverLevel.sendParticles(ParticleTypes.CRIT, victim.getX(), victim.getY() + 1.0, victim.getZ(), 25, 0.5, 0.5, 0.5, 0.2);

                player.displayClientMessage(
                        Component.translatable("tenseicraft.combat.riposte", String.format("%.1f", riposteMult)),
                        true
                );
            }
        }

        // --- SPIRITUAL SWORD 4x4x4x4 SYSTEM & ANCIENT RING LIFESTEAL ---
        double bonusSwordCritChance = 0.0;
        double bonusSwordCritMult = 0.0;

        boolean isMeleeHit = (direct == attacker)
                && !source.is(DamageTypeTags.IS_PROJECTILE)
                && !source.is(DamageTypeTags.BYPASSES_ARMOR)
                && !"indirectMagic".equals(source.getMsgId())
                && !"magic".equals(source.getMsgId())
                && !source.getMsgId().contains("spell");

        if (attacker instanceof ServerPlayer player && (direct == attacker || !(direct instanceof Projectile))) {
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null) {
                ItemStack heldSword = player.getMainHandItem();
                if (isMeleeHit && heldSword.getItem() instanceof SpiritualSwordItem && !SpiritualSwordItem.isTemporarilyExhausted(heldSword)) {
                    String ownerUuid = SpiritualSwordItem.getOwnerUUID(heldSword);
                    boolean isOwner = ownerUuid.isEmpty() || ownerUuid.equals(player.getUUID().toString());

                    if (isOwner) {
                        if (!SpiritualSwordItem.isInitialized(heldSword)) {
                            SpiritualSwordItem.imprintSoulBlade(heldSword, player);
                        }

                        if (SpiritualSwordItem.isFirstRelease(heldSword) && !data.isDenseSoul()) {
                            // Power-up de Primera Liberación: +30% al daño cuerpo a cuerpo
                            event.setNewDamage(event.getNewDamage() * 1.30f);
                        }

                        long currentTick = player.level().getGameTime();
                        boolean overdrive = player.getPersistentData().getLong("RpgSwordOverdriveUntil") > currentTick;
                        float overdriveMult = overdrive ? 1.5f : 1.0f;

                        SpiritualSwordItem.BladeStyle style = SpiritualSwordItem.getBladeStyle(heldSword);
                        SpiritualSwordItem.BladeElement element = SpiritualSwordItem.getBladeElement(heldSword);
                        SpiritualSwordItem.BladeResonance resonance = SpiritualSwordItem.getBladeResonance(heldSword);

                        // A. ESTILO PASIVO (Duelista / Frenesí / Baluarte / Filo Fantasma)
                        switch (style) {
                            case DUELIST -> {
                                // Duelista: +10% daño base y +25% adicional si contraataca tras un bloqueo o parry reciente
                                long lastBlock = player.getPersistentData().getLong("RpgLastSwordBlockTick");
                                boolean counterStrike = isRiposte || (currentTick - lastBlock <= 60);
                                float duelistMult = counterStrike ? 1.35f : 1.10f;
                                event.setNewDamage(event.getNewDamage() * duelistMult);
                            }
                            case FRENZY -> {
                                // Frenesí: Golpes consecutivos acumulan hasta 5 cargas (+5% daño por carga y Prisa en mano)
                                long lastHit = player.getPersistentData().getLong("RpgFrenzyLastHitTick");
                                int stacks = (currentTick - lastHit <= 70) ? player.getPersistentData().getInt("RpgFrenzyStacks") : 0;
                                stacks = Math.min(5, stacks + 1);
                                player.getPersistentData().putLong("RpgFrenzyLastHitTick", currentTick);
                                player.getPersistentData().putInt("RpgFrenzyStacks", stacks);

                                event.setNewDamage(event.getNewDamage() * (1.0f + stacks * 0.05f));
                                player.addEffect(new MobEffectInstance(
                                        MobEffects.DIG_SPEED, 65, Math.min(2, stacks - 1), false, false, false));
                            }
                            default -> {}
                        }

                        // B. RESONANCIA DEL ALMA (Sinergia con Estadísticas RPG)
                        switch (resonance) {
                            case SPIRIT -> {
                                int spirit = com.pablo.tenseicraft.data.AdaptiveDamage.offense(data, player, StatType.SPIRIT);
                                event.setNewDamage(event.getNewDamage() + (spirit * 0.22f * overdriveMult));
                                data.regenerateMana(player, 1.5f * overdriveMult);
                                ModNetworking.syncMana(player);
                            }
                            case FORTITUDE -> {
                                int fort = com.pablo.tenseicraft.data.AdaptiveDamage.offense(data, player, StatType.FORTITUDE);
                                event.setNewDamage(event.getNewDamage() + (fort * 0.20f * overdriveMult));
                                Vec3 kb = player.getLookAngle().normalize().scale(0.35);
                                victim.push(kb.x, 0.1, kb.z);
                            }
                            case DEXTERITY -> {
                                int dex = com.pablo.tenseicraft.data.AdaptiveDamage.offense(data, player, StatType.DEXTERITY);
                                event.setNewDamage(event.getNewDamage() + (dex * 0.16f * overdriveMult));
                                bonusSwordCritChance = 12.0 * overdriveMult;
                                bonusSwordCritMult = 0.22 * overdriveMult;
                            }
                            case LUCK -> {
                                int luck = data.getTotalStatPoints(player, StatType.LUCK);
                                event.setNewDamage(event.getNewDamage() + (luck * 0.18f * overdriveMult));
                                double jackpotChance = (12.0 + luck * 0.8) * overdriveMult;
                                if (player.getRandom().nextDouble() * 100.0 < jackpotChance) {
                                    event.setNewDamage(event.getNewDamage() * 1.45f);
                                    data.regenerateMana(player, 4.0f);
                                    ModNetworking.syncMana(player);
                                    if (player.level() instanceof ServerLevel sl) {
                                        sl.addFreshEntity(new ExperienceOrb(sl, victim.getX(), victim.getY() + 0.5, victim.getZ(), 4 + luck));
                                        sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, victim.getX(), victim.getY() + 1.0, victim.getZ(), 12, 0.3, 0.4, 0.3, 0.12);
                                    }
                                }
                            }
                        }

                        // C. EFECTO DE IMPACTO ELEMENTAL (Ignis / Fulgur / Glacies / Umbra) — disparo único
                        if (player.level() instanceof ServerLevel sl
                                && element != SpiritualSwordItem.BladeElement.NONE
                                && (SpiritualSwordItem.getAffinity(heldSword) >= 100 || SpiritualSwordItem.isFirstRelease(heldSword))) {
                            SpiritualSwordItem.applyElementalStatusEffect(sl, player, victim, element, event.getNewDamage());
                        }
                    }
                }

                // 2. Ancient Ring: Lifesteal on melee hits
                var curiosOpt = CuriosApi.getCuriosInventory(player);
                if (curiosOpt.isPresent()) {
                    var ancientOpt = curiosOpt.get().findFirstCurio(s -> s.getItem() instanceof AncientRingItem);
                    if (ancientOpt.isPresent() && player.getHealth() < player.getMaxHealth()) {
                        float lifestealRatio = AncientRingItem.getLifestealFraction(ancientOpt.get().stack());
                        float healAmount = Math.min(6.0f, event.getNewDamage() * lifestealRatio);
                        if (healAmount >= 0.2f) {
                            player.heal(healAmount);
                            if (player.level() instanceof ServerLevel sl) {
                                sl.sendParticles(ParticleTypes.HEART, player.getX(), player.getY() + 1.5, player.getZ(), 1, 0.2, 0.2, 0.2, 0.02);
                            }
                        }
                    }
                }
            }
        }

        // Proyectil físico (flecha, virote, tridente, aguja...): no los hechizos de Iron's, que escalan con el Poder Mágico
        String srcMsg = source.getMsgId() != null ? source.getMsgId() : "";
        boolean spellSource = source.getClass().getName().contains("SpellDamageSource")
                || "indirectMagic".equals(srcMsg) || "magic".equals(srcMsg) || srcMsg.contains("spell");
        boolean physicalProjectile = attacker instanceof ServerPlayer && direct instanceof Projectile
                && direct != attacker && !spellSource;

        // --- RPG CRITICAL STRIKES & SUPER-CRÍTICOS (>100% Crit Chance) ---
        // Los proyectiles físicos también pueden ser críticos (la Suerte manda)
        if (!isRiposte && attacker instanceof ServerPlayer player
                && (direct == attacker || !(direct instanceof Projectile) || physicalProjectile)) {
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null) {
                double critChance = data.getCritChance(player) + bonusSwordCritChance;
                // Tras un Esquive Perfecto el siguiente ataque es crítico seguro con +35% de daño
                boolean justDodgeCrit = player.getPersistentData().getLong(TAG_JUST_DODGE_CRIT_UNTIL) > player.level().getGameTime();
                boolean isCrit = justDodgeCrit || (critChance >= 100.0) || (player.getRandom().nextDouble() * 100.0 < critChance);

                if (isCrit) {
                    float critMult = (float) (data.getCritDamageMultiplier(critChance) + bonusSwordCritMult);
                    if (justDodgeCrit) {
                        critMult *= com.pablo.tenseicraft.skills.SkillEffects.dodgeCritBonus(player, JUST_DODGE_CRIT_BONUS);
                        player.getPersistentData().remove(TAG_JUST_DODGE_CRIT_UNTIL);
                    }
                    event.setNewDamage(event.getNewDamage() * critMult);
                    if (PENDING_CRITS.size() > 256) PENDING_CRITS.clear(); // golpes anulados después de Pre
                    PENDING_CRITS.put(victim.getId(), critChance > 100.0 ? 2 : 1);

                    ServerLevel serverLevel = player.serverLevel();
                    if (critChance > 100.0) {
                        // Super-Crítico: Excess chance increases critical damage multiplier!
                        serverLevel.sendParticles(ParticleTypes.FLASH, victim.getX(), victim.getY() + 1.0, victim.getZ(), 1, 0, 0, 0, 0);
                        serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK, victim.getX(), victim.getY() + 1.0, victim.getZ(), 20, 0.4, 0.4, 0.4, 0.15);
                        serverLevel.sendParticles(ParticleTypes.CRIT, victim.getX(), victim.getY() + 1.0, victim.getZ(), 25, 0.4, 0.4, 0.4, 0.15);
                        serverLevel.playSound(null, victim.getX(), victim.getY() + 1.0, victim.getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.2f, 0.75f);
                        serverLevel.playSound(null, victim.getX(), victim.getY() + 1.0, victim.getZ(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.4f, 1.8f);

                        player.displayClientMessage(
                                Component.translatable("tenseicraft.combat.super_crit", String.format("%.2f", critMult)),
                                true
                        );
                    } else {
                        // Standard Critical Strike
                        serverLevel.sendParticles(ParticleTypes.CRIT, victim.getX(), victim.getY() + 1.0, victim.getZ(), 16, 0.3, 0.3, 0.3, 0.1);
                        serverLevel.sendParticles(ParticleTypes.ENCHANTED_HIT, victim.getX(), victim.getY() + 1.0, victim.getZ(), 8, 0.2, 0.2, 0.2, 0.05);
                        serverLevel.playSound(null, victim.getX(), victim.getY() + 1.0, victim.getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0f, 1.15f);

                        player.displayClientMessage(
                                Component.translatable("tenseicraft.combat.crit"),
                                true
                        );
                    }
                }
            }
        }

        // Daño a distancia: los proyectiles físicos escalan con Destreza + Suerte
        if (physicalProjectile && attacker instanceof ServerPlayer player) {
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null) {
                float multiplier = 1.0f + (float) data.getRangedDamageBonus(player);
                event.setNewDamage(event.getNewDamage() * multiplier);
            }
        } else if (attacker instanceof ServerPlayer player && direct instanceof Projectile && spellSource) {
            // Proyectiles mágicos: una parte la pone la Destreza y el resto el stat de Daño
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null) {
                event.setNewDamage(event.getNewDamage()
                        * com.pablo.tenseicraft.data.AdaptiveDamage.spellProjectileMultiplier(data, player));
            }
        }

        // --- VICTIM IS IRREGULAR MOB: ANTI-ONESHOT BURST CAP (MAX 40% HP PER HIT) ---
        if (victim instanceof Mob irregularMob
                && IrregularMobHandler.isIrregular(irregularMob)) {
            float maxBurst = Math.max(25.0f, irregularMob.getMaxHealth() * 0.40f);
            if (event.getNewDamage() > maxBurst) {
                event.setNewDamage(maxBurst);
            }
        }

        // --- VICTIM IS PLAYER: REDUCED FORTITUDE MITIGATION, HIGH-RANK ARMOR PIERCE & ONE-SHOT PROTECTION ---
        if (victim instanceof ServerPlayer player) {
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null) {
                // 1. Passive Fortitude Damage Reduction fuertemente reducida: 0.12% por punto (tope 10%)
                int fort = data.getTotalStatPoints(player, StatType.FORTITUDE);
                if (fort > 0) {
                    float reduction = Math.min(0.10f, fort * 0.0012f);
                    event.setNewDamage(event.getNewDamage() * (1.0f - reduction));
                }

                // 1a. Armadura reforjada. Va antes de la penetración: los jefes de alto rango siguen doliendo
                if (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
                    event.setNewDamage(event.getNewDamage()
                            * (1.0f - com.pablo.tenseicraft.reforge.ArmorResistance.total(player)));
                }

                // 1b. Penetración de defensa de monstruos/jefes de alto rango (C+) para que Hazard+ sigan doliendo
                //     incluso contra jugadores con armadura de Netherita encantada y bonificaciones
                if (attacker instanceof LivingEntity mobAttacker && !(attacker instanceof Player)) {
                    ThreatLevel threat =
                            ThreatLevel.determineThreatLevel(mobAttacker);
                    float pierceFloorRatio = switch (threat) {
                        case C -> 0.22f;
                        case B -> 0.28f;
                        case A -> 0.36f;
                        case HAZARD -> 0.46f;
                        case CALAMITY -> 0.54f;
                        case DISASTER -> 0.60f;
                        case GRAND_DISASTER, CATASTROPHE, GENESIS -> 0.68f;
                        default -> 0.0f;
                    };
                    if (pierceFloorRatio > 0.0f) {
                        float rawOrig = event.getOriginalDamage();
                        float minPiercingDamage = rawOrig * pierceFloorRatio;
                        if (event.getNewDamage() < minPiercingDamage) {
                            event.setNewDamage(minPiercingDamage);
                        }
                    }
                }

                // 2. One-Shot Protection (Anti-Muerte Súbita)
                // If player is at > 65% HP and incoming damage is lethal, survive with 1 heart (2 HP)
                float incomingDmg = event.getNewDamage();
                if (player.getHealth() >= player.getMaxHealth() * 0.65f && incomingDmg >= player.getHealth()) {
                    long currentTick = player.level().getGameTime();
                    long cooldownUntil = player.getPersistentData().getLong("RpgOneShotProtectionCooldown");

                    if (currentTick >= cooldownUntil) {
                        float survivableDmg = Math.max(0.0f, player.getHealth() - 2.0f);
                        event.setNewDamage(survivableDmg);

                        // 60-second cooldown (1200 ticks)
                        player.getPersistentData().putLong("RpgOneShotProtectionCooldown", currentTick + 1200);

                        // Brief Resistance buff to allow dodging out of harm's way
                        player.addEffect(new MobEffectInstance(
                                MobEffects.DAMAGE_RESISTANCE, 40, 2, false, false, true));

                        ServerLevel serverLevel = player.serverLevel();
                        serverLevel.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, player.getX(), player.getY() + 1.0, player.getZ(), 30, 0.4, 0.4, 0.4, 0.15);
                        serverLevel.sendParticles(ParticleTypes.FLASH, player.getX(), player.getY() + 1.0, player.getZ(), 1, 0, 0, 0, 0);
                        serverLevel.playSound(null, player.getX(), player.getY() + 1.0, player.getZ(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1.2f, 0.6f);
                        serverLevel.playSound(null, player.getX(), player.getY() + 1.0, player.getZ(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.9f, 1.6f);

                        player.displayClientMessage(
                                Component.translatable("tenseicraft.combat.oneshot_protection"),
                                true
                        );
                    }
                }
            }
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide()) return;

        LivingEntity victim = event.getEntity();
        Entity killer = event.getSource().getEntity();
        if (killer == null) {
            killer = victim.getLastHurtByMob();
        }

        Player responsiblePlayer = null;
        if (killer instanceof Player p) {
            responsiblePlayer = p;
        } else if (killer instanceof AdventurerNpcEntity adv && adv.isHired()) {
            responsiblePlayer = adv.getHiringPlayer();
            adv.addExperience(35);
        } else if (victim.getLastHurtByMob() instanceof Player p) {
            responsiblePlayer = p;
        }

        if (killer instanceof AdventurerNpcEntity advKiller && !(killer instanceof AdventurerNpcEntity advHired && advHired.isHired())) {
            advKiller.addExperience(25);
        }

        // Ruta del Bien o del Mal: TODA entidad viva (monstruos, neutrales, aldeanos, NPCs, guardias, animales) otorga XP RPG
        boolean validVictim = !(victim instanceof ArmorStand)
                && victim != responsiblePlayer;

        if (responsiblePlayer instanceof ServerPlayer serverPlayer && validVictim) {
            ThreatLevel threat = ThreatLevel.determineThreatLevel(victim);

            // Aumento de afinidad con la Espada Espiritual según el nivel de amenaza derrotado (hasta +15)
            ItemStack sword = null;
            if (serverPlayer.getMainHandItem().getItem() instanceof SpiritualSwordItem) {
                sword = serverPlayer.getMainHandItem();
            } else if (serverPlayer.getOffhandItem().getItem() instanceof SpiritualSwordItem) {
                sword = serverPlayer.getOffhandItem();
            } else {
                for (ItemStack item : serverPlayer.getInventory().items) {
                    if (item.getItem() instanceof SpiritualSwordItem) {
                        sword = item;
                        break;
                    }
                }
            }

            if (sword != null) {
                int affinityGain = switch (threat) {
                    case GENESIS, CATASTROPHE, GRAND_DISASTER -> 6;
                    case DISASTER -> 5;
                    case CALAMITY, HAZARD -> 4;
                    case A, B -> 3;
                    case C -> 2;
                    case D, E -> 1;
                    default -> (serverPlayer.getRandom().nextFloat() < 0.40f ? 1 : 0);
                };

                int currentAff = SpiritualSwordItem.getAffinity(sword);
                PlayerRpgData swordRpg = serverPlayer.getData(ModAttachments.PLAYER_RPG_DATA);
                int maxAff = SpiritualSwordItem.getMaxAffinityForRank(sword, swordRpg);
                if (affinityGain > 0 && currentAff < maxAff) {
                    int newAff = Math.min(maxAff, currentAff + affinityGain);
                    SpiritualSwordItem.setAffinity(sword, newAff);

                    serverPlayer.displayClientMessage(
                            Component.translatable("tenseicraft.combat.spiritual_sword.affinity_gain", (newAff - currentAff), newAff, maxAff),
                            true
                    );

                    if (!SpiritualSwordItem.isSoulBound(sword)) {
                        com.pablo.tenseicraft.story.ReaperInitiation.refreshUnboundSword(serverPlayer, sword);
                    }
                    if (newAff >= 100 && !SpiritualSwordItem.isFirstReleaseUnlocked(sword) && currentAff < 100) {
                        serverPlayer.sendSystemMessage(Component.translatable("tenseicraft.combat.spiritual_sword.max_affinity.title"));
                        serverPlayer.sendSystemMessage(Component.translatable("tenseicraft.combat.spiritual_sword.max_affinity.desc1"));
                        serverPlayer.sendSystemMessage(Component.translatable("tenseicraft.combat.spiritual_sword.max_affinity.desc2"));

                        serverPlayer.serverLevel().playSound(null, serverPlayer.getX(), serverPlayer.getY(), serverPlayer.getZ(),
                                SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0f, 1.2f);
                        serverPlayer.serverLevel().playSound(null, serverPlayer.getX(), serverPlayer.getY(), serverPlayer.getZ(),
                                SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0f, 1.5f);
                        serverPlayer.serverLevel().sendParticles(ParticleTypes.TOTEM_OF_UNDYING,
                                serverPlayer.getX(), serverPlayer.getY() + 1.0, serverPlayer.getZ(), 40, 0.4, 0.6, 0.4, 0.15);
                    }
                }
            }

            int baseReward = getBaseXpForEntity(victim, threat);

            // Detección y recompensa aumentada para Jefes de Cataclysm, Jefes Mundiales y Jefes del Mod
            boolean isBoss = BossScalingHandler.isBoss(victim);
            if (isBoss) {
                baseReward = Math.max(baseReward, BossScalingHandler.getBossBaseXp(victim));
            }

            // La XP de la kill se reparte entre los miembros conectados del grupo, con un bono por cada miembro extra
            // (2 jugadores: 60 % cada uno; 4 jugadores: 40 % cada uno). Así ir en grupo compensa sin multiplicar la XP.
            List<ServerPlayer> partyMembers = PartyManager.getOnlinePartyMembers(serverPlayer);
            int memberShare = getPartyXpShare(baseReward, partyMembers.size());
            for (ServerPlayer member : partyMembers) {
                PlayerRpgData memberData = member.getData(ModAttachments.PLAYER_RPG_DATA);
                if (memberData == null) continue;
                int memberXp = calculateRankScaledXp(memberShare, memberData.getRank(), threat);
                if (memberData.hasDivineBlessingUnlocked()) {
                    memberData.addRpgXp(member, memberXp);
                }
                if (isBoss) {
                    if (member == serverPlayer) {
                        member.sendSystemMessage(Component.translatable(
                                "tenseicraft.combat.boss_defeated", victim.getDisplayName(), memberXp));
                        member.serverLevel().playSound(null, member.getX(), member.getY(), member.getZ(),
                                SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0f, 1.1f);
                    } else {
                        member.sendSystemMessage(Component.translatable(
                                "tenseicraft.combat.boss_defeated_party", victim.getDisplayName(), memberXp));
                    }
                }
            }

            // Repartir experiencia a los aventureros NPC contratados cercanos
            List<LivingEntity> recipients = PartyManager.getPartyXpRecipients(serverPlayer, 48.0);
            if (!recipients.isEmpty()) {
                for (LivingEntity recipient : recipients) {
                    if (recipient instanceof AdventurerNpcEntity adv) {
                        int advShare = Math.max(isBoss ? 150 : 25, baseReward / recipients.size());
                        adv.addExperience(advShare);
                        if (adv.isHiredBy(serverPlayer) && (isBoss || threat.ordinal() >= ThreatLevel.C.ordinal())) {
                            adv.addAffinity(serverPlayer, isBoss ? 3 : 1);
                        }
                    }
                }
            }
        }
    }

    /**
     * Calcula la XP RPG base de cualquier entidad viva (hostil, neutral o NPC amigable)
     * combinando su rango de amenaza y el promedio de sus estadísticas (vida, armadura y ataque).
     */
    public static int getBaseXpForEntity(LivingEntity victim, ThreatLevel threat) {
        int rankXp = getBaseXpForThreat(threat);
        double maxHp = Math.max(1.0D, victim.getMaxHealth());
        double armor = Math.max(0.0D, victim.getArmorValue());
        double attack = 0.0D;
        var atkAttr = victim.getAttribute(Attributes.ATTACK_DAMAGE);
        if (atkAttr != null) {
            attack = Math.max(0.0D, atkAttr.getValue());
        }
        // Puntuación basada en estadísticas reales de la entidad
        int statXp = (int) Math.round(maxHp * 0.85D + armor * 3.0D + attack * 6.0D);
        // Promediar rango + stats (para entidades fuertes o NPCs de ciudad/guardias otorga XP real y justa)
        int blended = (rankXp + statXp) / 2;
        return Math.max(15, Math.max(blended, Math.min(rankXp, statXp + 15)));
    }

    /**
     * Recompensa base de XP RPG por nivel de amenaza de criatura abatida.
     */
    public static int getBaseXpForThreat(ThreatLevel threat) {
        if (threat == null) return 25;
        return switch (threat) {
            case GENESIS -> 9000;
            case CATASTROPHE -> 5500;
            case GRAND_DISASTER -> 3500;
            case DISASTER -> 2200;
            case CALAMITY -> 1400;
            case HAZARD -> 800;
            case A -> 450;
            case B -> 250;
            case C -> 140;
            case D -> 80;
            case E -> 45;
            default -> 25;
        };
    }

    /** Bono lineal por cada rango de amenaza por encima del cazador, y techo del multiplicador. */
    private static final double XP_BONUS_PER_RANK_ABOVE = 0.5;
    private static final double MAX_RANK_XP_MULTIPLIER = 3.0;
    /** XP extra que genera cada miembro adicional del grupo antes de repartirla. */
    private static final double PARTY_XP_BONUS_PER_EXTRA_MEMBER = 0.2;

    /**
     * Escala la XP según la diferencia entre la amenaza del monstruo y el rango del aventurero.
     * Por encima del rango: +50 % por rango de diferencia, con tope ×3 (antes era 1.9^diff, hasta ×89,
     * lo que permitía saltar un rango entero de una sola muerte y perder el resto de la XP).
     * Por debajo del rango: -15 % por rango, con un mínimo del 25 %.
     */
    /** Parte de XP de cada miembro: total × (1 + 20 % por miembro extra) ÷ miembros. */
    public static int getPartyXpShare(int baseReward, int memberCount) {
        if (memberCount <= 1) {
            return baseReward;
        }
        double pool = baseReward * (1.0 + PARTY_XP_BONUS_PER_EXTRA_MEMBER * (memberCount - 1));
        return Math.max(1, (int) Math.round(pool / memberCount));
    }

    public static int calculateRankScaledXp(int baseReward, AdventurerRank playerRank, ThreatLevel threat) {
        if (playerRank == null || threat == null || baseReward <= 0) {
            return baseReward;
        }

        int playerRankIndex = playerRank.getIndex(); // 0 (F) to 5 (A)
        int mobThreatIndex = threat.ordinal();       // 0 (F) to 11 (GENESIS)
        int rankDiff = mobThreatIndex - playerRankIndex;

        if (rankDiff > 0) {
            double multiplier = Math.min(MAX_RANK_XP_MULTIPLIER, 1.0 + rankDiff * XP_BONUS_PER_RANK_ABOVE);
            return Math.max(baseReward, (int) Math.round(baseReward * multiplier));
        } else if (rankDiff < 0) {
            // Penalización suave cuando un cazador de rango alto elimina criaturas muy débiles
            double underlevelMult = Math.max(0.25, 1.0 - (Math.abs(rankDiff) * 0.15));
            return Math.max(1, (int) Math.round(baseReward * underlevelMult));
        } else {
            // Mismo rango: recompensa base completa
            return baseReward;
        }
    }
}
