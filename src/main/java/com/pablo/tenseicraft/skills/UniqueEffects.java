package com.pablo.tenseicraft.skills;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.network.BulletTimePayload;
import com.pablo.tenseicraft.network.DangerWarningPayload;
import com.pablo.tenseicraft.party.PartyManager;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Efectos de las Habilidades Únicas, de rango F a A. El escalón es el rango del jugador (F = 0 … A = 5).
 *
 * <ul>
 *   <li><b>Depredador del Vacío</b>: más daño contra criaturas del Vacío cercanas; Festín (curarse al matarlas);
 *       en C Frenesí (velocidad de ataque) o Saciedad (Festín doble); en B un aura que las debilita; en A
 *       Soberano del Abismo, una transformación de 20 s que se lanza desde la rueda.</li>
 *   <li><b>Mente Analítica</b>: ves vida, rango y armadura (cliente); en D marcas al enemigo que golpeas
 *       (+10% de daño); en C Disección (+25%) o Lectura (avisa los ataques cargados); en B el parry perfecto
 *       activa el Tiempo Bala; en A Ojo Absoluto (Tiempo Bala más largo y la Marca se reparte).</li>
 *   <li><b>Corazón Indomable</b>: menos daño recibido y regeneración fuera de combate; en D los enemigos te
 *       prefieren; en C Muralla (escudo para el grupo) o Venganza (devuelves daño); en B resistencia con poca
 *       vida; en A Inmortal (evita la muerte una vez cada 10 min).</li>
 * </ul>
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class UniqueEffects {

    private static final String TAG_LAST_HURT = "TenseiUniqueLastHurt";
    private static final String TAG_MARK_UNTIL = "TenseiMarkUntil";
    private static final String TAG_MARK_PCT = "TenseiMarkPct";
    private static final String TAG_BT_READY = "TenseiBulletTimeReady";
    private static final String TAG_BT_UNTIL = "TenseiBulletTimeUntil";
    private static final String TAG_BT_SLOWED = "TenseiBulletTimeSlowed";
    private static final String TAG_RAMPART_READY = "TenseiRampartReady";
    private static final String TAG_IMMORTAL_READY = "TenseiImmortalReady";
    public static final String TAG_SOVEREIGN_UNTIL = "TenseiSovereignUntil";

    private static final ResourceLocation FRENZY_SPEED = id("unique_frenzy_speed");

    private static final float[] PREDATOR_BONUS = {0.05F, 0.15F, 0.35F, 0.70F, 1.20F, 2.00F};

    private UniqueEffects() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, path);
    }

    @Nullable
    private static PlayerRpgData data(Player p) {
        return p.getData(ModAttachments.PLAYER_RPG_DATA);
    }

    private static long now(Entity e) {
        return e.level().getGameTime();
    }

    /** Escalón de la Habilidad Única según el rango (F = 0 … A = 5). */
    public static int tier(Player p) {
        PlayerRpgData d = data(p);
        return d == null ? 0 : Math.min(UniqueSkill.TIER_AWAKENED, d.getRank().getIndex());
    }

    /** ¿Tiene esta Única? */
    public static boolean has(Player p, UniqueSkill u) {
        return SkillTree.unique(data(p)) == u;
    }

    /** Rama elegida en rango C ("a", "b" o "" si aún no eligió / no llegó). */
    public static String branch(Player p) {
        PlayerRpgData d = data(p);
        if (d == null || tier(p) < UniqueSkill.TIER_BRANCH) return "";
        return d.getSkillTree().getUniqueBranch();
    }

    public static boolean isVoidCreature(Entity e) {
        var key = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
        return key.getNamespace().equals(TenseiCraftMod.MOD_ID) && key.getPath().contains("voidborn");
    }

    private static boolean isHostile(Entity e) {
        return e instanceof Enemy || (e instanceof Mob m && m.getTarget() instanceof Player);
    }

    // ================================================================== daño entrante / saliente

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onIncoming(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;
        DamageSource source = event.getSource();
        float amount = event.getAmount();

        // ----- quien recibe: Corazón Indomable
        if (victim instanceof ServerPlayer vp) {
            vp.getPersistentData().putLong(TAG_LAST_HURT, now(vp));
            if (has(vp, UniqueSkill.INDOMITABLE_HEART)) {
                int t = tier(vp);
                amount *= t >= 1 ? 0.92F : 0.95F;
                // B: con menos del 30% de vida, +30% de resistencia
                if (t >= 4 && vp.getHealth() < vp.getMaxHealth() * 0.30F) amount *= 0.70F;
                // C · Muralla: al recibir un golpe, escudo para el grupo (cada 30 s)
                if ("a".equals(branch(vp)) && vp.getPersistentData().getLong(TAG_RAMPART_READY) <= now(vp)
                        && source.getEntity() instanceof LivingEntity) {
                    vp.getPersistentData().putLong(TAG_RAMPART_READY, now(vp) + 600);
                    for (LivingEntity ally : PartyManager.getAllies(vp, 8)) {
                        ally.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 200, 1, false, true, true));
                    }
                    vp.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 200, 1, false, true, true));
                    vp.serverLevel().playSound(null, vp.getX(), vp.getY(), vp.getZ(),
                            SoundEvents.ARMOR_EQUIP_NETHERITE.value(), SoundSource.PLAYERS, 1.0F, 0.8F);
                    vp.serverLevel().sendParticles(ParticleTypes.WAX_ON, vp.getX(), vp.getY() + 1, vp.getZ(),
                            30, 2.0, 0.8, 2.0, 0.0);
                }
            }
        }

        // ----- Marca de la Mente Analítica: el marcado recibe más daño de todos
        CompoundTag vt = victim.getPersistentData();
        if (vt.getLong(TAG_MARK_UNTIL) > now(victim)) amount *= 1.0F + vt.getFloat(TAG_MARK_PCT);

        // ----- quien golpea
        if (source.getEntity() instanceof ServerPlayer ap && ap != victim) {
            int t = tier(ap);
            if (has(ap, UniqueSkill.VOID_PREDATOR) && isVoidCreature(victim)) {
                double radius = t >= 1 ? 24 : 16;
                if (ap.distanceToSqr(victim) <= radius * radius) amount *= 1.0F + PREDATOR_BONUS[t];
            }
            // Soberano del Abismo: +30% contra todo mientras dura la transformación
            if (ap.getPersistentData().getLong(TAG_SOVEREIGN_UNTIL) > now(ap)) amount *= 1.30F;
            // D: golpear marca al enemigo
            if (has(ap, UniqueSkill.ANALYTIC_MIND) && t >= 2 && victim instanceof Mob) {
                float pct = "a".equals(branch(ap)) ? 0.25F : 0.10F;
                mark(victim, pct);
                if (t >= UniqueSkill.TIER_AWAKENED) {
                    for (Mob m : victim.level().getEntitiesOfClass(Mob.class, victim.getBoundingBox().inflate(6),
                            m -> m != victim && m.isAlive() && isHostile(m))) {
                        mark(m, pct);
                    }
                }
            }
        }
        event.setAmount(amount);
    }

    private static void mark(LivingEntity e, float pct) {
        CompoundTag t = e.getPersistentData();
        float previous = t.getLong(TAG_MARK_UNTIL) > now(e) ? t.getFloat(TAG_MARK_PCT) : 0F;
        t.putLong(TAG_MARK_UNTIL, now(e) + 200);
        t.putFloat(TAG_MARK_PCT, Math.max(pct, previous));
        e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200, 0, false, false, false));
    }

    @SubscribeEvent
    public static void onDamaged(LivingDamageEvent.Post event) {
        LivingEntity victim = event.getEntity();
        DamageSource source = event.getSource();
        float dealt = event.getNewDamage();
        if (dealt <= 0 || !(victim instanceof ServerPlayer vp)) return;
        // C · Venganza: devuelves un 15% del daño recibido
        if (has(vp, UniqueSkill.INDOMITABLE_HEART) && "b".equals(branch(vp))
                && source.getEntity() instanceof LivingEntity attacker && attacker != vp
                && !source.is(DamageTypes.THORNS)) {
            attacker.hurt(vp.damageSources().thorns(vp), dealt * 0.15F);
        }
    }

    // ================================================================== muerte: Festín e Inmortal

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity dying = event.getEntity();
        if (!(dying.level() instanceof ServerLevel sl)) return;

        // A · Inmortal: una vez cada 10 min, evita la muerte y quedas con 1 de vida
        if (dying instanceof ServerPlayer p && has(p, UniqueSkill.INDOMITABLE_HEART) && tier(p) >= UniqueSkill.TIER_AWAKENED
                && p.getPersistentData().getLong(TAG_IMMORTAL_READY) <= now(p)
                && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            event.setCanceled(true);
            p.setHealth(1.0F);
            p.getPersistentData().putLong(TAG_IMMORTAL_READY, now(p) + 20 * 60 * 10);
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 40, 4, false, false, true));
            sl.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1.0F, 0.7F);
            sl.sendParticles(ParticleTypes.FLAME, p.getX(), p.getY() + 1, p.getZ(), 50, 0.5, 0.9, 0.5, 0.08);
            WorldVoice.announce(p, "inmortal_activado", Component.translatable("tenseicraft.voz.inmortal_activado"));
            return;
        }

        // D · Festín: matar criaturas del Vacío cura (Saciedad lo duplica)
        if (isVoidCreature(dying) && event.getSource().getEntity() instanceof ServerPlayer kp
                && has(kp, UniqueSkill.VOID_PREDATOR) && tier(kp) >= 2) {
            float pct = "b".equals(branch(kp)) ? 0.20F : 0.10F;
            kp.heal(kp.getMaxHealth() * pct);
            sl.sendParticles(ParticleTypes.SOUL, dying.getX(), dying.getY() + 1, dying.getZ(), 12, 0.3, 0.4, 0.3, 0.02);
        }
    }

    // ================================================================== objetivos: provocación pasiva

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onTarget(LivingChangeTargetEvent event) {
        LivingEntity mob = event.getEntity();
        if (!(mob.level() instanceof ServerLevel sl) || !(mob instanceof Mob)) return;
        LivingEntity target = event.getNewAboutToBeSetTarget();
        if (!(target instanceof Player) || sl.random.nextFloat() >= 0.35F) return;
        // D · Corazón Indomable: los enemigos cercanos te prefieren a ti antes que a tus aliados
        for (ServerPlayer h : sl.players()) {
            if (h == target || !h.isAlive() || h.distanceToSqr(mob) > 10 * 10) continue;
            if (has(h, UniqueSkill.INDOMITABLE_HEART) && tier(h) >= 2 && PartyManager.isAllied(h, target)) {
                event.setNewAboutToBeSetTarget(h);
                return;
            }
        }
    }

    // ================================================================== Tiempo Bala (Mente Analítica B)

    /** Llamado desde el parry perfecto. */
    public static void onPerfectParry(ServerPlayer p) {
        if (!has(p, UniqueSkill.ANALYTIC_MIND) || tier(p) < 4) return;
        long t = now(p);
        if (p.getPersistentData().getLong(TAG_BT_READY) > t) return;
        boolean absolute = tier(p) >= UniqueSkill.TIER_AWAKENED;
        int ticks = absolute ? 50 : 30;
        p.getPersistentData().putLong(TAG_BT_READY, t + 160);
        p.getPersistentData().putLong(TAG_BT_UNTIL, t + ticks);
        List<Mob> mobs = p.serverLevel().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(6),
                m -> m.isAlive() && (isHostile(m) || m.getTarget() == p));
        for (Mob m : mobs) {
            m.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 6, false, false, false));
            m.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, ticks, 2, false, false, false));
            m.setDeltaMovement(m.getDeltaMovement().multiply(0.1, 1.0, 0.1));
            if (absolute) mark(m, "a".equals(branch(p)) ? 0.25F : 0.10F);
        }
        PacketDistributor.sendToPlayer(p, new BulletTimePayload(ticks));
        WorldVoice.voiceOnly(p, "tiempo_bala");
    }

    // ================================================================== Lectura (Mente Analítica C)

    /** Llamado cuando un jefe empieza a cargar un ataque con aviso. */
    public static void onTelegraph(Mob boss, int windupTicks) {
        if (!(boss.level() instanceof ServerLevel sl)) return;
        for (ServerPlayer p : sl.players()) {
            if (p.distanceToSqr(boss) > 32 * 32 || !has(p, UniqueSkill.ANALYTIC_MIND) || !"b".equals(branch(p))) continue;
            PacketDistributor.sendToPlayer(p, new DangerWarningPayload(boss.getX(), boss.getZ()));
            p.displayClientMessage(Component.translatable("tenseicraft.unique.reading.warning", boss.getDisplayName(),
                    String.format(java.util.Locale.ROOT, "%.1f", windupTicks / 20.0)), true);
        }
    }

    // ================================================================== Soberano del Abismo (Depredador A)

    public static void startSovereign(ServerPlayer p) {
        int ticks = 400;
        p.getPersistentData().putLong(TAG_SOVEREIGN_UNTIL, now(p) + ticks);
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, ticks, 1, false, true, true));
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, ticks, 1, false, true, true));
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, ticks, 0, false, true, true));
        ServerLevel sl = p.serverLevel();
        sl.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WARDEN_ROAR, SoundSource.PLAYERS, 0.8F, 1.3F);
        sl.sendParticles(ParticleTypes.REVERSE_PORTAL, p.getX(), p.getY() + 1, p.getZ(), 80, 0.6, 1.0, 0.6, 0.15);
        WorldVoice.announce(p, "soberano_manifestado", Component.translatable("tenseicraft.voz.soberano_manifestado"));
    }

    // ================================================================== por tick

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        PlayerRpgData d = data(p);
        if (d == null) return;
        UniqueSkill u = SkillTree.unique(d);
        long t = now(p);

        // Tiempo Bala: frena los proyectiles enemigos que entran en el radio
        if (p.getPersistentData().getLong(TAG_BT_UNTIL) > t) {
            for (Projectile pr : p.serverLevel().getEntitiesOfClass(Projectile.class, p.getBoundingBox().inflate(6),
                    pr -> pr.getOwner() != p && !pr.getPersistentData().getBoolean(TAG_BT_SLOWED))) {
                pr.setDeltaMovement(pr.getDeltaMovement().scale(0.2));
                pr.getPersistentData().putBoolean(TAG_BT_SLOWED, true);
                pr.hurtMarked = true;
            }
        }
        if (p.getPersistentData().getLong(TAG_SOVEREIGN_UNTIL) > t && p.tickCount % 5 == 0) {
            p.serverLevel().sendParticles(ParticleTypes.SQUID_INK, p.getX(), p.getY() + 1, p.getZ(), 3, 0.3, 0.5, 0.3, 0.01);
        }

        if (p.tickCount % 20 != 0) return;
        int tier = tier(p);

        // C · Frenesí: +25% de velocidad de ataque con criaturas del Vacío cerca
        boolean frenzy = u == UniqueSkill.VOID_PREDATOR && "a".equals(branch(p))
                && !p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(24),
                        UniqueEffects::isVoidCreature).isEmpty();
        setModifier(p.getAttribute(Attributes.ATTACK_SPEED), FRENZY_SPEED, frenzy ? 0.25 : 0,
                AttributeModifier.Operation.ADD_MULTIPLIED_BASE);

        // B · Depredador: aura que debilita a las criaturas del Vacío cercanas
        if (u == UniqueSkill.VOID_PREDATOR && tier >= 4) {
            for (LivingEntity v : p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(8),
                    UniqueEffects::isVoidCreature)) {
                v.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0, false, true, false));
                v.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 0, false, true, false));
            }
        }

        // E · Corazón Indomable: regenera fuera de combate (8 s sin recibir daño)
        if (u == UniqueSkill.INDOMITABLE_HEART && tier >= 1 && p.tickCount % 40 == 0
                && t - p.getPersistentData().getLong(TAG_LAST_HURT) > 160 && p.getHealth() < p.getMaxHealth()) {
            p.heal(1.0F);
        }
    }

    private static void setModifier(@Nullable AttributeInstance attr, ResourceLocation id, double value,
                                    AttributeModifier.Operation op) {
        if (attr == null) return;
        AttributeModifier current = attr.getModifier(id);
        if (value == 0) {
            if (current != null) attr.removeModifier(id);
            return;
        }
        if (current != null && current.amount() == value) return;
        attr.removeModifier(id);
        attr.addTransientModifier(new AttributeModifier(id, value, op));
    }

    /** Segundos que faltan para que Inmortal vuelva a estar listo (0 = listo). */
    public static int immortalCooldownSeconds(ServerPlayer p) {
        return (int) Math.max(0, (p.getPersistentData().getLong(TAG_IMMORTAL_READY) - now(p)) / 20);
    }
}
