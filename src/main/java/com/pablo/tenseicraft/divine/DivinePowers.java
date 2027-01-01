package com.pablo.tenseicraft.divine;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.GreekGod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.events.ReputationEvents;
import com.pablo.tenseicraft.party.PartyManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Motor de poderes divinos compartido por Reliquias, Pruebas Divinas, Heraldos rivales y aliados:
 * - Zonas de peligro telegrafiadas (aviso con partículas y luego impacto).
 * - Poder característico de cada dios (lo usan campeones y heraldos).
 * - Habilidades activas de las 12 Reliquias, Bendición del Avatar y Forma de Avatar.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class DivinePowers {

    private DivinePowers() {}

    /** Etiqueta para cualquier enemigo divino: siempre es un objetivo legítimo aunque sea un aventurero o un gólem. */
    public static final String TAG_FOE = "TenseiDivineFoe";

    private static final String KEY_HUNTED_UNTIL = "TenseiHuntedUntil";
    private static final String KEY_AMBUSH_UNTIL = "TenseiHadesAmbushUntil";
    private static final String KEY_AVATAR_FORM_READY = "TenseiAvatarFormReadyAt";

    public static final int AVATAR_FORM_TICKS = 30 * 20;
    public static final int AVATAR_FORM_COOLDOWN = 300 * 20;

    // ------------------------------------------------------------------ Zonas telegrafiadas

    public enum Hazard {
        LIGHTNING, SOULFIRE, TIDE, SUNFLARE, LAVA, WINE, CHARM, VINES;

        ParticleOptions warning() {
            return switch (this) {
                case LIGHTNING -> ParticleTypes.ELECTRIC_SPARK;
                case SOULFIRE -> ParticleTypes.SOUL_FIRE_FLAME;
                case TIDE -> ParticleTypes.SPLASH;
                case SUNFLARE -> ParticleTypes.FLAME;
                case LAVA -> ParticleTypes.LAVA;
                case WINE -> ParticleTypes.WITCH;
                case CHARM -> ParticleTypes.HEART;
                case VINES -> ParticleTypes.HAPPY_VILLAGER;
            };
        }
    }

    private static final class Strike {
        final ResourceKey<Level> dim;
        final Vec3 pos;
        final double radius;
        final Hazard hazard;
        final float damage;
        final UUID onlyTarget;
        int delay;

        Strike(ResourceKey<Level> dim, Vec3 pos, double radius, int delay, Hazard hazard, float damage, UUID onlyTarget) {
            this.dim = dim;
            this.pos = pos;
            this.radius = radius;
            this.delay = delay;
            this.hazard = hazard;
            this.damage = damage;
            this.onlyTarget = onlyTarget;
        }
    }

    private static final List<Strike> STRIKES = new ArrayList<>();
    private static final Map<UUID, CharmEntry> CHARMED = new HashMap<>();
    private static final Map<UUID, TimedEntry> RELIC_WOLVES = new HashMap<>();
    private static final Map<UUID, Long> AVATAR_FORM = new HashMap<>();

    private record CharmEntry(ResourceKey<Level> dim, long until) {}

    private record TimedEntry(ResourceKey<Level> dim, long until) {}

    /** Marca una zona que estallará tras {@code delay} ticks. Si {@code onlyTarget} no es null, solo afecta a ese jugador. */
    public static void telegraph(ServerLevel level, Vec3 pos, double radius, int delay, Hazard hazard,
                                 float damage, UUID onlyTarget) {
        STRIKES.add(new Strike(level.dimension(), pos, radius, Math.max(5, delay), hazard, damage, onlyTarget));
        level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 0.8F, 0.6F);
    }

    private static void drawRing(ServerLevel level, Vec3 c, double r, ParticleOptions p) {
        int points = 10 + (int) (r * 5);
        for (int i = 0; i < points; i++) {
            double a = (Math.PI * 2 * i) / points;
            level.sendParticles(p, c.x + Math.cos(a) * r, c.y + 0.15, c.z + Math.sin(a) * r, 1, 0, 0, 0, 0);
        }
    }

    private static void tickStrikes(MinecraftServer server) {
        if (STRIKES.isEmpty()) return;
        Iterator<Strike> it = STRIKES.iterator();
        while (it.hasNext()) {
            Strike s = it.next();
            ServerLevel level = server.getLevel(s.dim);
            if (level == null) {
                it.remove();
                continue;
            }
            s.delay--;
            if (s.delay % 4 == 0 && s.delay > 0) {
                drawRing(level, s.pos, s.radius, s.hazard.warning());
                if (s.delay < 12) {
                    drawRing(level, s.pos, s.radius * 0.5, s.hazard.warning());
                }
            }
            if (s.delay <= 0) {
                it.remove();
                detonate(level, s);
            }
        }
    }

    private static void detonate(ServerLevel level, Strike s) {
        Vec3 c = s.pos;
        switch (s.hazard) {
            case LIGHTNING -> {
                LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
                if (bolt != null) {
                    bolt.moveTo(c.x, c.y, c.z);
                    bolt.setVisualOnly(true);
                    level.addFreshEntity(bolt);
                }
            }
            case SOULFIRE -> level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, c.x, c.y + 0.5, c.z, 60, s.radius * 0.5, 0.6, s.radius * 0.5, 0.05);
            case TIDE -> {
                level.sendParticles(ParticleTypes.SPLASH, c.x, c.y + 0.5, c.z, 120, s.radius * 0.6, 0.8, s.radius * 0.6, 0.3);
                level.sendParticles(ParticleTypes.BUBBLE_POP, c.x, c.y + 0.5, c.z, 40, s.radius * 0.5, 0.6, s.radius * 0.5, 0.1);
                level.playSound(null, c.x, c.y, c.z, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, SoundSource.HOSTILE, 1.2F, 0.7F);
            }
            case SUNFLARE -> {
                level.sendParticles(ParticleTypes.FLAME, c.x, c.y + 0.4, c.z, 70, s.radius * 0.5, 0.5, s.radius * 0.5, 0.06);
                level.sendParticles(ParticleTypes.END_ROD, c.x, c.y + 1.0, c.z, 25, s.radius * 0.4, 1.0, s.radius * 0.4, 0.05);
                level.playSound(null, c.x, c.y, c.z, SoundEvents.FIRECHARGE_USE, SoundSource.HOSTILE, 1.0F, 1.2F);
            }
            case LAVA -> {
                level.sendParticles(ParticleTypes.LAVA, c.x, c.y + 0.3, c.z, 40, s.radius * 0.4, 0.3, s.radius * 0.4, 0.2);
                level.sendParticles(ParticleTypes.LARGE_SMOKE, c.x, c.y + 0.5, c.z, 30, s.radius * 0.4, 0.6, s.radius * 0.4, 0.03);
                level.playSound(null, c.x, c.y, c.z, SoundEvents.LAVA_POP, SoundSource.HOSTILE, 1.5F, 0.6F);
            }
            case WINE -> level.sendParticles(ParticleTypes.DRAGON_BREATH, c.x, c.y + 0.3, c.z, 60, s.radius * 0.5, 0.3, s.radius * 0.5, 0.02);
            case CHARM -> level.sendParticles(ParticleTypes.HEART, c.x, c.y + 0.8, c.z, 25, s.radius * 0.5, 0.5, s.radius * 0.5, 0.05);
            case VINES -> {
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER, c.x, c.y + 0.4, c.z, 50, s.radius * 0.5, 0.4, s.radius * 0.5, 0.05);
                level.playSound(null, c.x, c.y, c.z, SoundEvents.AZALEA_LEAVES_BREAK, SoundSource.HOSTILE, 1.2F, 0.7F);
            }
        }

        AABB box = new AABB(c.x - s.radius, c.y - 2, c.z - s.radius, c.x + s.radius, c.y + 3, c.z + s.radius);
        for (Player p : level.getEntitiesOfClass(Player.class, box)) {
            if (!(p instanceof ServerPlayer sp) || !sp.isAlive() || sp.isSpectator() || sp.isCreative()) continue;
            if (s.onlyTarget != null && !s.onlyTarget.equals(sp.getUUID())) continue;
            double dx = sp.getX() - c.x;
            double dz = sp.getZ() - c.z;
            if (dx * dx + dz * dz > s.radius * s.radius) continue;
            applyHazard(level, sp, s, dx, dz);
        }
    }

    private static void applyHazard(ServerLevel level, ServerPlayer p, Strike s, double dx, double dz) {
        float dmg = s.damage;
        switch (s.hazard) {
            case LIGHTNING -> p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 1));
            case SOULFIRE -> p.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 0));
            case TIDE -> {
                double len = Math.max(0.3, Math.sqrt(dx * dx + dz * dz));
                p.setDeltaMovement(dx / len * 1.3, 0.45, dz / len * 1.3);
                p.hurtMarked = true;
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1));
            }
            case SUNFLARE -> p.igniteForSeconds(4.0F);
            case LAVA -> {
                p.igniteForSeconds(3.0F);
                p.setDeltaMovement(p.getDeltaMovement().x, 0.75, p.getDeltaMovement().z);
                p.hurtMarked = true;
            }
            case WINE -> {
                dmg *= 0.6F;
                p.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 120, 0));
                p.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 0));
            }
            case CHARM -> {
                dmg *= 0.5F;
                p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 0));
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1));
            }
            case VINES -> {
                dmg *= 0.5F;
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 4));
            }
        }
        if (dmg > 0) {
            p.hurt(level.damageSources().magic(), dmg);
        }
    }

    // ------------------------------------------------------------------ Poder característico (campeones y heraldos)

    /** Lanza el poder característico de un dios desde {@code caster} contra {@code target}. */
    public static void castSignature(GreekGod god, Mob caster, LivingEntity target) {
        if (!(caster.level() instanceof ServerLevel level) || target == null || !target.isAlive()) return;
        float dmg = (float) Math.max(4.0, target.getMaxHealth() * 0.12);
        Vec3 at = target.position();
        UUID only = target instanceof ServerPlayer sp ? sp.getUUID() : null;
        switch (god) {
            case ZEUS -> {
                telegraph(level, at, 2.4, 26, Hazard.LIGHTNING, dmg, only);
                telegraph(level, at.add(level.random.nextGaussian() * 3, 0, level.random.nextGaussian() * 3), 2.0, 34, Hazard.LIGHTNING, dmg, only);
            }
            case HADES -> {
                telegraph(level, at, 3.2, 30, Hazard.SOULFIRE, dmg, only);
                caster.heal(caster.getMaxHealth() * 0.04F);
            }
            case POSEIDON -> telegraph(level, at, 3.2, 26, Hazard.TIDE, dmg, only);
            case ARES -> {
                caster.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 120, 0));
                caster.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 120, 0));
                level.sendParticles(ParticleTypes.ANGRY_VILLAGER, caster.getX(), caster.getY() + 2.0, caster.getZ(), 6, 0.4, 0.2, 0.4, 0.0);
                level.playSound(null, caster.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 0.8F, 1.3F);
            }
            case ATHENA -> {
                caster.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100, 1));
                caster.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 160, 1));
                level.sendParticles(ParticleTypes.ENCHANT, caster.getX(), caster.getY() + 1.0, caster.getZ(), 40, 0.6, 0.8, 0.6, 0.4);
                level.playSound(null, caster.blockPosition(), SoundEvents.SHIELD_BLOCK, SoundSource.HOSTILE, 1.0F, 0.8F);
            }
            case APOLLO -> telegraph(level, at, 2.8, 26, Hazard.SUNFLARE, dmg, only);
            case ARTEMIS -> {
                target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 120, 0));
                caster.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 100, 1));
                level.playSound(null, caster.blockPosition(), SoundEvents.WOLF_HOWL, SoundSource.HOSTILE, 1.0F, 1.0F);
            }
            case HERMES -> {
                Vec3 look = target.getLookAngle().multiply(1, 0, 1).normalize();
                Vec3 behind = target.position().subtract(look.scale(2.2));
                level.sendParticles(ParticleTypes.CLOUD, caster.getX(), caster.getY() + 1, caster.getZ(), 20, 0.3, 0.5, 0.3, 0.05);
                caster.teleportTo(behind.x, target.getY(), behind.z);
                caster.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 80, 1));
                level.playSound(null, caster.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 0.8F, 1.5F);
            }
            case HEPHAESTUS -> telegraph(level, at, 2.8, 30, Hazard.LAVA, dmg, only);
            case APHRODITE -> telegraph(level, at, 3.2, 26, Hazard.CHARM, dmg, only);
            case DIONYSUS -> telegraph(level, at, 3.2, 26, Hazard.WINE, dmg, only);
            case DEMETER -> telegraph(level, at, 3.4, 22, Hazard.VINES, dmg, only);
        }
    }

    // ------------------------------------------------------------------ Reliquias

    public static int relicCooldownSeconds(GreekGod god) {
        return switch (god) {
            case ZEUS -> 40;
            case HADES -> 45;
            case POSEIDON -> 35;
            case ARES -> 50;
            case ATHENA -> 50;
            case APOLLO -> 45;
            case ARTEMIS -> 60;
            case HERMES -> 18;
            case HEPHAESTUS -> 60;
            case APHRODITE -> 50;
            case DIONYSUS -> 45;
            case DEMETER -> 45;
        };
    }

    /** Potencia base de la reliquia: crece con el nivel; el Avatar la multiplica. */
    public static float relicPower(ServerPlayer player) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        int level = data == null ? 1 : Math.max(1, data.getRpgLevel());
        float p = 4.0F + level * 0.4F;
        if (data != null && data.isDivineAvatar()) p *= 1.4F;
        return p;
    }

    public static boolean isFoeOf(LivingEntity e, ServerPlayer p) {
        if (e == null || e == p || !e.isAlive()) return false;
        if (e instanceof Player) return false;
        if (e instanceof TamableAnimal t && t.isTame()) return false;
        if (e.getTags().contains(TAG_FOE)) return true;
        if (ReputationEvents.isFriendlyCivilianOrNpc(e)) return false;
        if (e instanceof Enemy) return true;
        return e instanceof Mob m && m.getTarget() == p;
    }

    private static List<LivingEntity> foesAround(ServerPlayer p, double r) {
        return p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(r),
                e -> isFoeOf(e, p) && e.distanceToSqr(p) <= r * r);
    }

    private static List<LivingEntity> alliesAround(ServerPlayer p, double r) {
        List<LivingEntity> list = new ArrayList<>(PartyManager.getAllies(p, r));
        if (!list.contains(p)) list.add(p);
        return list;
    }

    private static void hurtFoe(ServerPlayer p, LivingEntity e, float dmg) {
        e.hurt(p.damageSources().indirectMagic(p, p), dmg);
    }

    /**
     * Usa la habilidad de la reliquia. Devuelve false si no se pudo (sin enemigos cuando son necesarios).
     */
    public static boolean useRelic(ServerPlayer p, GreekGod god) {
        ServerLevel level = p.serverLevel();
        float power = relicPower(p);
        Vec3 c = p.position();
        switch (god) {
            case ZEUS -> {
                List<LivingEntity> foes = foesAround(p, 14);
                foes.sort((a, b) -> Double.compare(a.distanceToSqr(p), b.distanceToSqr(p)));
                int n = 0;
                for (LivingEntity e : foes) {
                    if (n++ >= 6) break;
                    LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
                    if (bolt != null) {
                        bolt.moveTo(e.getX(), e.getY(), e.getZ());
                        bolt.setVisualOnly(true);
                        level.addFreshEntity(bolt);
                    }
                    hurtFoe(p, e, power * 1.3F);
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 2));
                }
                if (n == 0) {
                    LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
                    if (bolt != null) {
                        Vec3 at = c.add(p.getLookAngle().scale(6));
                        bolt.moveTo(at.x, p.getY(), at.z);
                        bolt.setVisualOnly(true);
                        level.addFreshEntity(bolt);
                    }
                }
                level.playSound(null, p.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 1.0F, 1.2F);
            }
            case HADES -> {
                p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 160, 0, false, false, true));
                p.getPersistentData().putLong(KEY_AMBUSH_UNTIL, level.getGameTime() + 160);
                for (LivingEntity e : foesAround(p, 16)) {
                    if (e instanceof Mob m && m.getTarget() == p) {
                        m.setTarget(null);
                        m.getNavigation().stop();
                    }
                }
                level.sendParticles(ParticleTypes.SQUID_INK, p.getX(), p.getY() + 1, p.getZ(), 50, 0.6, 0.8, 0.6, 0.05);
                level.playSound(null, p.blockPosition(), SoundEvents.WITHER_AMBIENT, SoundSource.PLAYERS, 0.6F, 1.6F);
            }
            case POSEIDON -> {
                boolean wet = p.isInWaterOrRain();
                double r = wet ? 12 : 8;
                float dmg = wet ? power * 1.5F : power;
                for (LivingEntity e : foesAround(p, r)) {
                    hurtFoe(p, e, dmg);
                    e.setDeltaMovement(e.getDeltaMovement().x, 0.8, e.getDeltaMovement().z);
                    e.hurtMarked = true;
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 2));
                }
                level.sendParticles(ParticleTypes.SPLASH, c.x, c.y + 0.3, c.z, 200, r * 0.5, 0.4, r * 0.5, 0.4);
                level.sendParticles(ParticleTypes.NAUTILUS, c.x, c.y + 1.0, c.z, 60, r * 0.4, 0.6, r * 0.4, 0.5);
                level.playSound(null, p.blockPosition(), SoundEvents.TRIDENT_RIPTIDE_3.value(), SoundSource.PLAYERS, 1.0F, 0.8F);
            }
            case ARES -> {
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 240, 1));
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 240, 0));
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 240, 0));
                for (LivingEntity e : foesAround(p, 16)) {
                    if (e instanceof Mob m) m.setTarget(p);
                }
                level.sendParticles(ParticleTypes.ANGRY_VILLAGER, p.getX(), p.getY() + 1.8, p.getZ(), 12, 0.6, 0.3, 0.6, 0.0);
                level.playSound(null, p.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.PLAYERS, 1.0F, 1.1F);
            }
            case ATHENA -> {
                int amp = Math.min(4, 1 + (int) (power / 10));
                for (LivingEntity ally : alliesAround(p, 10)) {
                    ally.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 300, ally == p ? amp : 1));
                    ally.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 120, ally == p ? 1 : 0));
                }
                for (LivingEntity e : foesAround(p, 6)) {
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 9));
                    e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 120, 1));
                    level.sendParticles(ParticleTypes.CLOUD, e.getX(), e.getY() + 1, e.getZ(), 10, 0.3, 0.5, 0.3, 0.0);
                }
                level.sendParticles(ParticleTypes.ENCHANT, c.x, c.y + 1, c.z, 80, 1.0, 1.0, 1.0, 0.8);
                level.playSound(null, p.blockPosition(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1.0F, 0.7F);
            }
            case APOLLO -> {
                for (LivingEntity e : foesAround(p, 10)) {
                    float dmg = e.isInvertedHealAndHarm() ? power * 2.0F : power;
                    hurtFoe(p, e, dmg);
                    e.igniteForSeconds(6.0F);
                    e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 160, 0));
                }
                for (LivingEntity ally : alliesAround(p, 10)) {
                    ally.heal(ally.getMaxHealth() * 0.25F);
                }
                level.sendParticles(ParticleTypes.END_ROD, c.x, c.y + 1.2, c.z, 120, 3.0, 1.2, 3.0, 0.2);
                level.sendParticles(ParticleTypes.FLAME, c.x, c.y + 0.5, c.z, 80, 4.0, 0.4, 4.0, 0.05);
                level.playSound(null, p.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0F, 1.6F);
            }
            case ARTEMIS -> {
                long until = level.getGameTime() + 300;
                for (LivingEntity e : foesAround(p, 24)) {
                    e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 300, 0));
                    e.getPersistentData().putLong(KEY_HUNTED_UNTIL, until);
                }
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 300, 1));
                p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 400, 0));
                for (int i = 0; i < 2; i++) {
                    Wolf wolf = EntityType.WOLF.create(level);
                    if (wolf == null) continue;
                    wolf.moveTo(p.getX() + (i == 0 ? 1.5 : -1.5), p.getY(), p.getZ(), p.getYRot(), 0);
                    wolf.tame(p);
                    wolf.setCustomName(Component.translatable("tenseicraft.relic.artemis.wolf").withStyle(ChatFormatting.GREEN));
                    wolf.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 600, 1));
                    wolf.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 600, 1));
                    level.addFreshEntity(wolf);
                    RELIC_WOLVES.put(wolf.getUUID(), new TimedEntry(level.dimension(), level.getGameTime() + 600));
                }
                level.playSound(null, p.blockPosition(), SoundEvents.WOLF_HOWL, SoundSource.PLAYERS, 1.2F, 1.0F);
            }
            case HERMES -> {
                Vec3 look = p.getLookAngle();
                p.setDeltaMovement(look.x * 2.4, Math.max(0.35, look.y * 1.2 + 0.3), look.z * 2.4);
                p.hurtMarked = true;
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 200, 2));
                p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 120, 0));
                p.addEffect(new MobEffectInstance(MobEffects.JUMP, 200, 1));
                p.resetFallDistance();
                level.sendParticles(ParticleTypes.CLOUD, c.x, c.y + 0.5, c.z, 30, 0.5, 0.3, 0.5, 0.08);
                level.playSound(null, p.blockPosition(), SoundEvents.PHANTOM_FLAP, SoundSource.PLAYERS, 1.2F, 1.4F);
            }
            case HEPHAESTUS -> {
                for (LivingEntity e : foesAround(p, 7)) {
                    hurtFoe(p, e, power * 1.2F);
                    e.igniteForSeconds(5.0F);
                    Vec3 push = e.position().subtract(c).multiply(1, 0, 1).normalize().scale(1.1);
                    e.setDeltaMovement(push.x, 0.5, push.z);
                    e.hurtMarked = true;
                }
                for (EquipmentSlot slot : EquipmentSlot.values()) {
                    ItemStack st = p.getItemBySlot(slot);
                    if (!st.isEmpty() && st.isDamageableItem()) st.setDamageValue(0);
                }
                p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 300, 0));
                level.sendParticles(ParticleTypes.LAVA, c.x, c.y + 0.3, c.z, 40, 3.0, 0.2, 3.0, 0.2);
                level.sendParticles(ParticleTypes.FLAME, c.x, c.y + 0.2, c.z, 120, 3.5, 0.1, 3.5, 0.03);
                level.playSound(null, p.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 1.0F, 0.6F);
            }
            case APHRODITE -> {
                long until = level.getGameTime() + 200;
                for (LivingEntity e : foesAround(p, 10)) {
                    if (e instanceof Mob m) {
                        CHARMED.put(m.getUUID(), new CharmEntry(level.dimension(), until));
                        m.setTarget(null);
                        m.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200, 0));
                        level.sendParticles(ParticleTypes.HEART, m.getX(), m.getY() + m.getBbHeight() + 0.2, m.getZ(), 5, 0.3, 0.2, 0.3, 0.0);
                    }
                }
                for (LivingEntity ally : alliesAround(p, 10)) {
                    ally.heal(6.0F);
                }
                level.playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.5F, 1.4F);
            }
            case DIONYSUS -> {
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 200, 0));
                p.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 200, 1));
                p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 1));
                p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 200, 1));
                for (LivingEntity e : foesAround(p, 8)) {
                    e.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 120, 0));
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 120, 1));
                    e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 120, 0));
                    e.addEffect(new MobEffectInstance(MobEffects.POISON, 120, 0));
                }
                level.sendParticles(ParticleTypes.DRAGON_BREATH, c.x, c.y + 0.5, c.z, 80, 3.0, 0.4, 3.0, 0.02);
                level.playSound(null, p.blockPosition(), SoundEvents.GENERIC_DRINK, SoundSource.PLAYERS, 1.2F, 0.8F);
            }
            case DEMETER -> {
                for (LivingEntity e : foesAround(p, 9)) {
                    hurtFoe(p, e, power * 0.8F);
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 6));
                    level.sendParticles(ParticleTypes.HAPPY_VILLAGER, e.getX(), e.getY() + 0.3, e.getZ(), 12, 0.4, 0.2, 0.4, 0.0);
                }
                for (LivingEntity ally : alliesAround(p, 9)) {
                    ally.heal(ally.getMaxHealth() * (ally == p ? 0.3F : 0.15F));
                }
                p.getFoodData().eat(6, 0.8F);
                growCrops(level, p.blockPosition(), 6);
                level.playSound(null, p.blockPosition(), SoundEvents.CROP_PLANTED, SoundSource.PLAYERS, 1.5F, 0.9F);
            }
        }
        return true;
    }

    public static void growCrops(ServerLevel level, BlockPos center, int r) {
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-r, -2, -r), center.offset(r, 2, r))) {
            BlockState st = level.getBlockState(pos);
            if (st.getBlock() instanceof BonemealableBlock bm && st.is(net.minecraft.tags.BlockTags.CROPS)
                    && bm.isValidBonemealTarget(level, pos, st)) {
                bm.performBonemeal(level, level.random, pos.immutable(), st);
            }
        }
    }

    // ------------------------------------------------------------------ Forma de Avatar

    public static boolean isInAvatarForm(Player p) {
        Long until = AVATAR_FORM.get(p.getUUID());
        return until != null && until > p.level().getGameTime();
    }

    public static long avatarFormReadyIn(ServerPlayer p) {
        long ready = p.getPersistentData().getLong(KEY_AVATAR_FORM_READY);
        return Math.max(0, ready - p.serverLevel().getGameTime());
    }

    /** Corta la Forma de Avatar y los efectos que da (al entrar en la Forma Super). */
    public static void endAvatarForm(ServerPlayer p) {
        if (AVATAR_FORM.remove(p.getUUID()) == null) return;
        p.removeEffect(MobEffects.DAMAGE_BOOST);
        p.removeEffect(MobEffects.DAMAGE_RESISTANCE);
        p.removeEffect(MobEffects.REGENERATION);
        p.removeEffect(MobEffects.MOVEMENT_SPEED);
    }

    public static boolean tryAvatarForm(ServerPlayer p, GreekGod god) {
        if (com.pablo.tenseicraft.superform.SuperForm.blocksOtherForms(p)) return false;
        long left = avatarFormReadyIn(p);
        if (left > 0) {
            p.displayClientMessage(Component.translatable("tenseicraft.avatar.form.cooldown", (left + 19) / 20)
                    .withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        ServerLevel level = p.serverLevel();
        AVATAR_FORM.put(p.getUUID(), level.getGameTime() + AVATAR_FORM_TICKS);
        p.getPersistentData().putLong(KEY_AVATAR_FORM_READY, level.getGameTime() + AVATAR_FORM_COOLDOWN);
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, AVATAR_FORM_TICKS, 1));
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, AVATAR_FORM_TICKS, 0));
        p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, AVATAR_FORM_TICKS, 0));
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, AVATAR_FORM_TICKS, 0));
        p.getCooldowns().removeCooldown(p.getMainHandItem().getItem());
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt != null) {
            bolt.moveTo(p.getX(), p.getY(), p.getZ());
            bolt.setVisualOnly(true);
            level.addFreshEntity(bolt);
        }
        level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, p.getX(), p.getY() + 1, p.getZ(), 120, 0.8, 1.2, 0.8, 0.5);
        level.playSound(null, p.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1.0F, 0.8F);
        p.sendSystemMessage(god.getChatPrefix().append(Component.translatable("tenseicraft.avatar.form.on", god.getDisplayNameComponent())
                .withStyle(ChatFormatting.GOLD)));
        return true;
    }

    private static int godColor(GreekGod god) {
        Integer c = god.getColor().getColor();
        return c == null ? 0xFFFFFF : c;
    }

    // ------------------------------------------------------------------ Ticks

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        tickStrikes(server);
        long now = server.overworld().getGameTime();

        if (now % 10 == 0 && !CHARMED.isEmpty()) {
            Iterator<Map.Entry<UUID, CharmEntry>> it = CHARMED.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<UUID, CharmEntry> en = it.next();
                ServerLevel level = server.getLevel(en.getValue().dim());
                Entity ent = level == null ? null : level.getEntity(en.getKey());
                if (!(ent instanceof Mob m) || !m.isAlive() || en.getValue().until() < level.getGameTime()) {
                    it.remove();
                    continue;
                }
                LivingEntity tgt = m.getTarget();
                if (tgt == null || tgt instanceof Player) {
                    Mob other = null;
                    double best = Double.MAX_VALUE;
                    for (Mob o : level.getEntitiesOfClass(Mob.class, m.getBoundingBox().inflate(10),
                            o -> o != m && o.isAlive() && o instanceof Enemy)) {
                        double d = o.distanceToSqr(m);
                        if (d < best) {
                            best = d;
                            other = o;
                        }
                    }
                    m.setTarget(other);
                }
                if (level.getGameTime() % 20 == 0) {
                    level.sendParticles(ParticleTypes.HEART, m.getX(), m.getY() + m.getBbHeight() + 0.2, m.getZ(), 1, 0.2, 0.1, 0.2, 0.0);
                }
            }
        }

        if (now % 20 == 0 && !RELIC_WOLVES.isEmpty()) {
            Iterator<Map.Entry<UUID, TimedEntry>> it = RELIC_WOLVES.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<UUID, TimedEntry> en = it.next();
                ServerLevel level = server.getLevel(en.getValue().dim());
                Entity ent = level == null ? null : level.getEntity(en.getKey());
                if (ent == null || !ent.isAlive()) {
                    it.remove();
                } else if (en.getValue().until() < level.getGameTime()) {
                    level.sendParticles(ParticleTypes.POOF, ent.getX(), ent.getY() + 0.5, ent.getZ(), 12, 0.3, 0.3, 0.3, 0.02);
                    ent.discard();
                    it.remove();
                }
            }
        }

        if (now % 8 == 0 && !AVATAR_FORM.isEmpty()) {
            Iterator<Map.Entry<UUID, Long>> it = AVATAR_FORM.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<UUID, Long> en = it.next();
                ServerPlayer p = server.getPlayerList().getPlayer(en.getKey());
                if (p == null || !p.isAlive()) {
                    it.remove();
                    continue;
                }
                if (en.getValue() < p.level().getGameTime()) {
                    it.remove();
                    p.displayClientMessage(Component.translatable("tenseicraft.avatar.form.off").withStyle(ChatFormatting.GRAY), true);
                    continue;
                }
                PlayerRpgData data = p.getData(ModAttachments.PLAYER_RPG_DATA);
                GreekGod god = data == null ? null : data.getPatronGod();
                int rgb = god == null ? 0xFFD700 : godColor(god);
                Vector3f col = new Vector3f(((rgb >> 16) & 0xFF) / 255f, ((rgb >> 8) & 0xFF) / 255f, (rgb & 0xFF) / 255f);
                p.serverLevel().sendParticles(new DustParticleOptions(col, 1.4F), p.getX(), p.getY() + 1.0, p.getZ(),
                        8, 0.5, 0.8, 0.5, 0.0);
                p.serverLevel().sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + 2.2, p.getZ(), 1, 0.3, 0.1, 0.3, 0.01);
            }
        }
    }

    // ------------------------------------------------------------------ Modificadores de daño

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onDamagePre(LivingDamageEvent.Pre event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;
        long now = victim.level().getGameTime();
        float dmg = event.getNewDamage();

        Entity src = event.getSource().getEntity();
        if (src instanceof ServerPlayer attacker) {
            PlayerRpgData data = attacker.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null && data.isDivineAvatar()) dmg *= 1.10F;
            if (isInAvatarForm(attacker)) dmg *= 1.20F;

            if (victim.getPersistentData().getLong(KEY_HUNTED_UNTIL) > now) dmg *= 1.35F;

            long ambush = attacker.getPersistentData().getLong(KEY_AMBUSH_UNTIL);
            if (ambush > now && event.getSource().getDirectEntity() == attacker) {
                attacker.getPersistentData().remove(KEY_AMBUSH_UNTIL);
                dmg *= 2.5F;
                victim.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, 1));
                attacker.removeEffect(MobEffects.INVISIBILITY);
                if (victim.level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.SOUL, victim.getX(), victim.getY() + 1, victim.getZ(), 20, 0.4, 0.6, 0.4, 0.05);
                }
            }
        }

        if (victim instanceof ServerPlayer target) {
            PlayerRpgData data = target.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null && data.isDivineAvatar()) dmg *= 0.90F;
        }
        event.setNewDamage(dmg);
    }
}
