package com.pablo.tenseicraft.magic;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.magic.court.AbstractCourtSpell;
import com.pablo.tenseicraft.network.CombatFeedbackPayload;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Ejecución de las técnicas de las espadas Antimagia ({@link AntiMagicAbility}).
 * Llegan desde la rueda de hechizos (tecla de lanzamiento de Iron's interceptada en el cliente) y no cuestan maná:
 * el enfriamiento se guarda en los cooldowns de Iron's para que la rueda lo muestre.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class AntiMagicAbilities {

    private static final int DARK = 0x111114;

    /** Movimientos en curso (dashes, saltos, cargas) por jugador. */
    private static final Map<UUID, Motion> MOTIONS = new ConcurrentHashMap<>();
    /** Invulnerabilidad breve (Paso del Velo, Danza de Cortes). */
    private static final Map<UUID, Long> INVULNERABLE_UNTIL = new ConcurrentHashMap<>();
    /** Sin daño por caída tras el Golpe Sísmico. */
    private static final Map<UUID, Long> NO_FALL_UNTIL = new ConcurrentHashMap<>();

    private AntiMagicAbilities() {}

    // =========================================================================
    // Entrada
    // =========================================================================

    public static boolean tryCast(ServerPlayer player, AntiMagicAbility ability) {
        PlayerRpgData data = AntiMagic.antiMagicData(player);
        if (data == null || ability == null || !player.isAlive()) return false;
        if (!data.isGrimoireSummoned()) {
            deny(player, Component.translatable("tenseicraft.antimagic.ability.need_grimoire"));
            return false;
        }
        if (AntiMagic.isSilenced(player)) {
            deny(player, Component.translatable("tenseicraft.antimagic.silenced_self"));
            return false;
        }
        // La Forma Negra se puede deshacer en cualquier momento
        if (ability == AntiMagicAbility.BLACK_FORM && AntiMagic.isInBlackForm(player)) {
            AntiMagic.endBlackForm(player);
            return true;
        }
        if (!ability.isUnlocked(data)) {
            deny(player, Component.translatable("tenseicraft.antimagic.ability.locked",
                    Component.translatable("spell.tenseicraft." + ability.getId()), ability.getRequiredAffinity()));
            return false;
        }
        AntiMagicBlade held = AntiMagicBlade.of(player.getMainHandItem());
        if (held == null || (ability.getBlade() != null && ability.getBlade() != held)) {
            AntiMagicBlade needed = ability.getBlade() != null ? ability.getBlade() : AntiMagicBlade.active(data);
            deny(player, Component.translatable("tenseicraft.antimagic.ability.need_blade",
                    new ItemStack(needed.getItem()).getHoverName()));
            return false;
        }
        if (MOTIONS.containsKey(player.getUUID())) return false;

        MagicData magic = MagicData.getPlayerMagicData(player);
        AbstractSpell spell = ability.getSpell();
        if (magic.getPlayerCooldowns().isOnCooldown(spell)) {
            deny(player, Component.translatable("tenseicraft.antimagic.ability.cooldown",
                    Component.translatable("spell.tenseicraft." + ability.getId())));
            return false;
        }

        boolean done = switch (ability) {
            case HEAVY_SLASH, SWIFT_SLASH, BREAKER_SLASH -> AntiMagic.antiMagicSlash(player, data, held);
            case CHARGE -> startCharge(player);
            case SEISMIC_SLAM -> startSlam(player);
            case VEIL_STEP -> veilStep(player);
            case BLADE_DANCE -> startDance(player);
            case ECLIPSE_CUT -> startEclipseCut(player);
            case SENTENCE -> startSentence(player);
            case BLACK_FORM -> AntiMagic.activateBlackForm(player, data);
        };
        if (!done) return false;

        int cooldown = cooldownTicks(player, data, ability, held);
        if (ability.isSlash()) {
            // El Tajo comparte enfriamiento entre hojas: cambiar de espada no regala otro
            for (AntiMagicAbility slash : AntiMagicAbility.values()) {
                if (slash.isSlash()) magic.getPlayerCooldowns().addCooldown(slash.getSpell(), cooldown);
            }
        } else {
            magic.getPlayerCooldowns().addCooldown(spell, cooldown);
        }
        magic.getPlayerCooldowns().syncToPlayer(player);
        com.pablo.tenseicraft.court.CourtProgress.tryPassInitiation(player);
        return true;
    }

    private static int cooldownTicks(ServerPlayer player, PlayerRpgData data, AntiMagicAbility ability, AntiMagicBlade held) {
        if (ability == AntiMagicAbility.BLACK_FORM) {
            return com.pablo.tenseicraft.skills.FactionEffects.blackFormDurationTicks(data) + AntiMagic.BLACK_FORM_COOLDOWN_TICKS;
        }
        if (ability.isSlash()) {
            int base = AntiMagic.isInBlackForm(player) ? AntiMagic.VOID_CUT_COOLDOWN_TICKS : ability.getCooldownSeconds() * 20;
            return Math.round(base * (AntiMagic.isInBlackForm(player) ? held.techniqueCooldown : 1.0F));
        }
        int ticks = ability.getCooldownSeconds() * 20;
        // La Forma Negra acelera las técnicas a la mitad
        return AntiMagic.isInBlackForm(player) ? ticks / 2 : ticks;
    }

    private static void deny(ServerPlayer player, Component message) {
        player.displayClientMessage(message.copy().withStyle(ChatFormatting.DARK_GRAY), true);
    }

    public static boolean isInvulnerable(ServerPlayer player, long now) {
        Long until = INVULNERABLE_UNTIL.get(player.getUUID());
        return until != null && until > now;
    }

    public static boolean ignoresFall(ServerPlayer player, long now) {
        Long until = NO_FALL_UNTIL.get(player.getUUID());
        return until != null && until > now;
    }

    // =========================================================================
    // Técnicas
    // =========================================================================

    /** Embestida (Matademonios): carga de 6 bloques que derriba y aturde a quien encuentra. */
    private static boolean startCharge(ServerPlayer player) {
        Vec3 dir = flatLook(player);
        ServerLevel level = player.serverLevel();
        SpawnVfx3dPayload.sendDashBurst(level, player.getX(), player.getY() + 0.9, player.getZ(),
                player.getYRot(), 0.0F, DARK, 1.6F, 14);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.RAVAGER_ROAR, SoundSource.PLAYERS, 0.6F, 1.4F);
        MOTIONS.put(player.getUUID(), new Motion(AntiMagicAbility.CHARGE, dir, 7, null));
        return true;
    }

    /** Golpe Sísmico (Matademonios): salto y caída que sacude el suelo y despoja de su magia a los enemigos. */
    private static boolean startSlam(ServerPlayer player) {
        Vec3 dir = flatLook(player);
        player.setDeltaMovement(dir.x * 0.6, 0.95, dir.z * 0.6);
        player.hurtMarked = true;
        ServerLevel level = player.serverLevel();
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.WARDEN_ATTACK_IMPACT, SoundSource.PLAYERS, 0.8F, 0.7F);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, player.getX(), player.getY() + 0.2, player.getZ(),
                12, 0.4, 0.1, 0.4, 0.02);
        MOTIONS.put(player.getUUID(), new Motion(AntiMagicAbility.SEISMIC_SLAM, dir, 40, null));
        NO_FALL_UNTIL.put(player.getUUID(), level.getGameTime() + 60);
        return true;
    }

    /** Paso del Velo (Rasgavelos): 8 bloques a través de los enemigos, cortándolos, con un instante de invulnerabilidad. */
    private static boolean veilStep(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3 dir = flatLook(player);
        Vec3 start = player.position();
        Vec3 end = start;
        for (double d = 0.5; d <= 8.0; d += 0.5) {
            Vec3 candidate = start.add(dir.scale(d));
            if (!level.noCollision(player, player.getBoundingBox().move(candidate.subtract(start)))) break;
            end = candidate;
        }
        if (end.distanceToSqr(start) < 1.0) {
            deny(player, Component.translatable("tenseicraft.antimagic.ability.blocked"));
            return false;
        }
        long now = level.getGameTime();
        INVULNERABLE_UNTIL.put(player.getUUID(), now + 12);

        AABB path = player.getBoundingBox().expandTowards(end.subtract(start)).inflate(0.8);
        List<LivingEntity> hit = level.getEntitiesOfClass(LivingEntity.class, path, e -> AbstractCourtSpell.canHarm(player, e));
        SpawnVfx3dPayload.sendDashBurst(level, start.x, start.y + 0.9, start.z, player.getYRot(), 0.0F, DARK, 1.4F, 12);
        for (double d = 0.0; d <= start.distanceTo(end); d += 0.6) {
            Vec3 p = start.add(dir.scale(d));
            level.sendParticles(ParticleTypes.REVERSE_PORTAL, p.x, p.y + 1.0, p.z, 3, 0.2, 0.4, 0.2, 0.01);
        }
        player.teleportTo(end.x, end.y, end.z);
        player.fallDistance = 0.0F;
        for (LivingEntity target : hit) {
            strike(player, target, 1.1F);
            SpawnVfx3dPayload.sendAntiMagicSlash(level, target.getX(), target.getY() + target.getBbHeight() * 0.6,
                    target.getZ(), player.getYRot(), 0.0F, 1.1F, 10);
        }
        level.playSound(null, end.x, end.y, end.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8F, 1.5F);
        level.playSound(null, end.x, end.y, end.z, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0F, 1.3F);
        return true;
    }

    /** Danza de Cortes (Rasgavelos): tres saltos encadenados hacia los enemigos cercanos. */
    private static boolean startDance(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(10.0),
                e -> AbstractCourtSpell.canHarm(player, e) && player.hasLineOfSight(e));
        if (targets.isEmpty()) {
            deny(player, Component.translatable("tenseicraft.antimagic.ability.no_targets"));
            return false;
        }
        targets.sort(Comparator.comparingDouble(player::distanceToSqr));
        List<LivingEntity> order = new ArrayList<>();
        for (int i = 0; i < 3; i++) order.add(targets.get(i % Math.min(3, targets.size())));
        INVULNERABLE_UNTIL.put(player.getUUID(), level.getGameTime() + 24);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 1.0F, 1.3F);
        MOTIONS.put(player.getUUID(), new Motion(AntiMagicAbility.BLADE_DANCE, Vec3.ZERO, 15, order));
        return true;
    }

    /** Corte Eclipse (Quiebraeclipse): embestida tras una media luna que deshace los proyectiles mágicos. */
    private static boolean startEclipseCut(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3 dir = flatLook(player);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.WITHER_BREAK_BLOCK, SoundSource.PLAYERS, 0.6F, 1.6F);
        SpawnVfx3dPayload.sendSpellNullify(level, player.getX(), player.getY() + 1.0, player.getZ(), 1.2F, 12);
        MOTIONS.put(player.getUUID(), new Motion(AntiMagicAbility.ECLIPSE_CUT, dir, 7, null));
        return true;
    }

    /** Sentencia (Quiebraeclipse): golpe cargado que silencia a magos y jefes. */
    private static boolean startSentence(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 16, 3, false, false, false));
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.9F, 0.5F);
        SpawnVfx3dPayload.sendMagicCircle(level, player.getX(), player.getY() + 0.05, player.getZ(), 0.0F, 90.0F,
                0xD9A441, 2.2F, 16);
        player.displayClientMessage(Component.translatable("tenseicraft.antimagic.sentence.charge")
                .withStyle(ChatFormatting.GOLD), true);
        MOTIONS.put(player.getUUID(), new Motion(AntiMagicAbility.SENTENCE, Vec3.ZERO, 16, null));
        return true;
    }

    // =========================================================================
    // Tick de los movimientos
    // =========================================================================

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Motion motion = MOTIONS.get(player.getUUID());
        if (motion == null) return;
        if (!player.isAlive() || AntiMagic.antiMagicData(player) == null) {
            MOTIONS.remove(player.getUUID());
            return;
        }
        motion.age++;
        boolean finished = switch (motion.ability) {
            case CHARGE -> tickCharge(player, motion, 1.15, 1.0F, false);
            case ECLIPSE_CUT -> tickCharge(player, motion, 1.1, 1.3F, true);
            case SEISMIC_SLAM -> tickSlam(player, motion);
            case BLADE_DANCE -> tickDance(player, motion);
            case SENTENCE -> tickSentence(player, motion);
            default -> true;
        };
        if (finished || motion.age >= motion.duration) {
            if (!finished && motion.ability == AntiMagicAbility.SEISMIC_SLAM) slam(player);
            if (!finished && motion.ability == AntiMagicAbility.SENTENCE) sentence(player);
            MOTIONS.remove(player.getUUID());
        }
    }

    private static boolean tickCharge(ServerPlayer player, Motion motion, double speed, float damageMult, boolean eclipse) {
        ServerLevel level = player.serverLevel();
        player.setDeltaMovement(motion.dir.x * speed, Math.min(player.getDeltaMovement().y, 0.1), motion.dir.z * speed);
        player.hurtMarked = true;
        player.fallDistance = 0.0F;
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(eclipse ? 1.4 : 1.0),
                e -> AbstractCourtSpell.canHarm(player, e) && !motion.hit.contains(e.getUUID()))) {
            motion.hit.add(target.getUUID());
            strike(player, target, damageMult);
            if (eclipse) {
                SpawnVfx3dPayload.sendImpactCross(level, target.getX(), target.getY() + target.getBbHeight() * 0.6,
                        target.getZ(), player.getYRot(), 30.0F, 0xD9A441, 1.0F, 10);
            } else {
                target.knockback(1.6, -motion.dir.x, -motion.dir.z);
                target.hurtMarked = true;
                AntiMagic.stun(target, 30);
                level.playSound(null, target.getX(), target.getY(), target.getZ(),
                        SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1.0F, 0.7F);
            }
        }
        if (eclipse) {
            AntiMagic.nullifyAround(player, player.getEyePosition(), 3.0);
            if (motion.age % 2 == 1) {
                SpawnVfx3dPayload.sendAntiMagicSlash(level, player.getX() + motion.dir.x, player.getY() + 1.0,
                        player.getZ() + motion.dir.z, player.getYRot(), 0.0F, 1.8F, 10);
            }
        } else {
            level.sendParticles(ParticleTypes.LARGE_SMOKE, player.getX(), player.getY() + 0.5, player.getZ(),
                    3, 0.3, 0.3, 0.3, 0.01);
        }
        return false;
    }

    private static boolean tickSlam(ServerPlayer player, Motion motion) {
        player.fallDistance = 0.0F;
        if (motion.age == 9) {
            player.setDeltaMovement(player.getDeltaMovement().x * 0.5, -1.6, player.getDeltaMovement().z * 0.5);
            player.hurtMarked = true;
        }
        if (motion.age > 4 && player.onGround()) {
            slam(player);
            return true;
        }
        return false;
    }

    private static void slam(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        PlayerRpgData data = AntiMagic.antiMagicData(player);
        double radius = 4.5 + (data != null && data.getGrimoireAffinity() >= AntiMagic.BLACK_FORM_AFFINITY ? 1.0 : 0.0);
        NO_FALL_UNTIL.put(player.getUUID(), level.getGameTime() + 10);
        player.fallDistance = 0.0F;
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(radius, 2.0, radius),
                e -> AbstractCourtSpell.canHarm(player, e) && e.distanceToSqr(player) <= radius * radius)) {
            strike(player, target, 1.6F);
            AntiMagic.stripMagic(player, target);
            target.setDeltaMovement(target.getDeltaMovement().add(0, 0.55, 0));
            target.hurtMarked = true;
            AntiMagic.stun(target, 20);
        }
        SpawnVfx3dPayload.sendShockwave(level, player.getX(), player.getY() + 0.1, player.getZ(), DARK, (float) radius, 18);
        SpawnVfx3dPayload.sendSpellNullify(level, player.getX(), player.getY() + 0.4, player.getZ(), 1.6F, 16);
        level.sendParticles(ParticleTypes.EXPLOSION, player.getX(), player.getY() + 0.2, player.getZ(), 3, 1.2, 0.1, 1.2, 0.0);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.8F, 0.6F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.8F, 0.5F);
        CombatFeedbackPayload.sendCameraShake(player, 0.7F, 12);
    }

    private static boolean tickDance(ServerPlayer player, Motion motion) {
        if (motion.age % 5 != 1) return false;
        int step = motion.age / 5;
        if (motion.targets == null || step >= motion.targets.size()) return true;
        LivingEntity target = motion.targets.get(step);
        if (target == null || !target.isAlive()) return step + 1 >= motion.targets.size();
        ServerLevel level = player.serverLevel();
        Vec3 from = player.position();
        Vec3 through = target.position().subtract(from);
        Vec3 dir = through.lengthSqr() < 0.01 ? flatLook(player) : new Vec3(through.x, 0, through.z).normalize();
        Vec3 land = target.position().add(dir.scale(target.getBbWidth() * 0.5 + 0.9));
        if (!level.noCollision(player, player.getBoundingBox().move(land.subtract(from)))) {
            land = target.position().subtract(dir.scale(target.getBbWidth() * 0.5 + 0.9));
        }
        float yaw = (float) (Math.toDegrees(Math.atan2(-dir.x, dir.z)) + 180.0);
        for (double d = 0.0; d <= from.distanceTo(land); d += 0.7) {
            Vec3 p = from.add(land.subtract(from).normalize().scale(d));
            level.sendParticles(ParticleTypes.REVERSE_PORTAL, p.x, p.y + 1.0, p.z, 2, 0.15, 0.3, 0.15, 0.01);
        }
        player.teleportTo(level, land.x, land.y, land.z, java.util.Set.of(), yaw, player.getXRot());
        player.fallDistance = 0.0F;
        strike(player, target, 1.0F);
        SpawnVfx3dPayload.sendAntiMagicSlash(level, target.getX(), target.getY() + target.getBbHeight() * 0.6,
                target.getZ(), yaw, 0.0F, 1.3F, 10);
        level.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0F, 1.4F + step * 0.15F);
        return step + 1 >= motion.targets.size();
    }

    private static boolean tickSentence(ServerPlayer player, Motion motion) {
        if (motion.age % 4 == 0) {
            ServerLevel level = player.serverLevel();
            SpawnVfx3dPayload.sendSpellNullify(level, player.getX(), player.getY() + 1.0, player.getZ(),
                    1.6F - motion.age * 0.06F, 6);
            level.sendParticles(ParticleTypes.ENCHANT, player.getX(), player.getY() + 1.2, player.getZ(),
                    10, 0.8, 0.8, 0.8, 0.4);
        }
        return false;
    }

    private static void sentence(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(6.0),
                e -> AbstractCourtSpell.canHarm(player, e) && player.hasLineOfSight(e))) {
            Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
            double dist = to.length();
            if (dist > 6.5 || to.normalize().dot(look) < 0.75) continue;
            if (dist < bestDist) {
                bestDist = dist;
                best = e;
            }
        }
        Vec3 fx = best != null ? best.getBoundingBox().getCenter() : eye.add(look.scale(3.0));
        SpawnVfx3dPayload.sendAntiMagicSlash(level, fx.x, fx.y, fx.z, player.getYRot(), player.getXRot(), 2.4F, 16);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.WITHER_BREAK_BLOCK, SoundSource.PLAYERS, 1.0F, 0.5F);
        if (best == null) return;

        strike(player, best, 3.0F);
        boolean caster = AntiMagic.isMagicalTarget(best);
        PlayerRpgData sData = AntiMagic.antiMagicData(player);
        int silenceTicks = (caster ? 100 : 40) + com.pablo.tenseicraft.skills.FactionEffects.silenceBonusTicks(sData);
        AntiMagic.silence(best, silenceTicks);
        // Silencio II (Facción): también alcanza a los enemigos cercanos al objetivo
        if (com.pablo.tenseicraft.skills.FactionEffects.silenceSpreads(sData)) {
            final LivingEntity center = best;
            for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, best.getBoundingBox().inflate(4.0),
                    e -> e != center && e != player && e.isAlive() && e instanceof net.minecraft.world.entity.monster.Enemy)) {
                AntiMagic.silence(near, silenceTicks / 2);
            }
        }
        AntiMagic.stun(best, 40);
        SpawnVfx3dPayload.sendImpactCross(level, fx.x, fx.y, fx.z, player.getYRot(), 45.0F, 0xD9A441, 1.6F, 16);
        CombatFeedbackPayload.sendCameraShake(player, 0.6F, 10);
        CombatFeedbackPayload.sendFloatingText(level, best.getX(), best.getY() + best.getBbHeight() + 0.4, best.getZ(),
                Component.translatable("tenseicraft.antimagic.sentence.hit").getString(), 0xD9A441, 1.3F);
    }

    // =========================================================================
    // Utilidades
    // =========================================================================

    /** Golpe de la espada: pasa por el daño cuerpo a cuerpo, así hereda Afinidad, bonus contra lo mágico y despojo. */
    private static void strike(ServerPlayer player, LivingEntity target, float mult) {
        float base = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        target.invulnerableTime = 0;
        target.hurt(player.damageSources().playerAttack(player), base * mult);
    }

    private static Vec3 flatLook(ServerPlayer player) {
        Vec3 look = player.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0, look.z);
        return flat.lengthSqr() < 1.0E-4 ? Vec3.directionFromRotation(0, player.getYRot()) : flat.normalize();
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        MOTIONS.remove(id);
        INVULNERABLE_UNTIL.remove(id);
        NO_FALL_UNTIL.remove(id);
    }

    private static final class Motion {
        final AntiMagicAbility ability;
        final Vec3 dir;
        final int duration;
        final List<LivingEntity> targets;
        final Set<UUID> hit = new HashSet<>();
        int age;

        Motion(AntiMagicAbility ability, Vec3 dir, int duration, List<LivingEntity> targets) {
            this.ability = ability;
            this.dir = dir;
            this.duration = duration;
            this.targets = targets;
        }
    }
}
