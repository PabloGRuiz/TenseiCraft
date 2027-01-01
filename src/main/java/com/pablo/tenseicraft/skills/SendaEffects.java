package com.pablo.tenseicraft.skills;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.StatType;
import com.pablo.tenseicraft.magic.court.AbstractCourtSpell;
import com.pablo.tenseicraft.party.PartyManager;
import io.redspace.ironsspellbooks.api.magic.MagicData;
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
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.player.CriticalHitEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * Pasivas, habilidades finales y desventajas de las Sendas, más los estados temporales que dejan sus activas
 * (Velo, Golpe Ejecutor, Muro de Escudo, Bastión, Interceptar, Provocar). La Habilidad Única está en UniqueEffects.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class SendaEffects {

    public static final String TAG_VEIL_UNTIL = "TenseiVeilUntil";
    public static final String TAG_EXEC_UNTIL = "TenseiExecUntil";
    public static final String TAG_EXEC_LVL = "TenseiExecLvl";
    public static final String TAG_WALL_UNTIL = "TenseiWallUntil";
    public static final String TAG_BASTION_UNTIL = "TenseiBastionUntil";
    public static final String TAG_BASTION_PCT = "TenseiBastionPct";
    public static final String TAG_INTERCEPT_BY = "TenseiInterceptBy";
    public static final String TAG_INTERCEPT_UNTIL = "TenseiInterceptUntil";
    public static final String TAG_INTERCEPT_PCT = "TenseiInterceptPct";
    public static final String TAG_TAUNT_BY = "TenseiTauntBy";
    public static final String TAG_TAUNT_UNTIL = "TenseiTauntUntil";
    private static final String TAG_VEIL_MARK_BY = "TenseiVeilMarkBy";
    private static final String TAG_VEIL_MARK_AT = "TenseiVeilMarkAt";
    private static final String TAG_BOND_READY = "TenseiBondReadyAt";
    private static final String TAG_LAST_HURT = "TenseiLastHurt";

    private static final ResourceLocation IRON_ARMOR = id("senda_iron_skin_armor");
    private static final ResourceLocation IRON_KB = id("senda_iron_skin_kb");
    private static final ResourceLocation WARRIOR_HP = id("senda_warrior_hp");
    private static final ResourceLocation WARRIOR_ARMOR = id("senda_warrior_armor");

    private static boolean redirecting;

    private SendaEffects() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, path);
    }

    @Nullable
    private static PlayerRpgData data(Player p) {
        return p.getData(ModAttachments.PLAYER_RPG_DATA);
    }

    private static int lv(Player p, SkillNode node) {
        PlayerRpgData d = data(p);
        return d == null || SkillTree.senda(d) != node.getSenda() ? 0 : SkillTree.level(d, node);
    }

    private static long now(Entity e) {
        return e.level().getGameTime();
    }

    private static boolean active(Entity e, String tag) {
        return e.getPersistentData().getLong(tag) > now(e);
    }

    // ------------------------------------------------------------------ curas (Sanador)

    /** Multiplicador de curación: Manos Benditas (+10% por nivel) y Espíritu (+0,5% por punto, hasta +25%). */
    public static float healMultiplier(ServerPlayer healer) {
        PlayerRpgData d = data(healer);
        float mult = 1.0F + 0.10F * lv(healer, SkillNode.BLESSED_HANDS);
        if (d != null && lv(healer, SkillNode.BLESSED_HANDS) > 0) {
            mult += Math.min(0.25F, d.getTotalStatPoints(healer, StatType.SPIRIT) * 0.005F);
        }
        return mult;
    }

    /** Cura de Senda: aplica Manos Benditas y Gracia Compartida. Devuelve lo curado. */
    public static float heal(ServerPlayer healer, LivingEntity target, float base) {
        float amount = base * healMultiplier(healer);
        float before = target.getHealth();
        target.heal(amount);
        float healed = target.getHealth() - before;
        int grace = lv(healer, SkillNode.SHARED_GRACE);
        if (grace > 0 && target != healer && healed > 0) {
            healer.heal(healed * (0.10F + 0.05F * grace));
            PlayerRpgData d = data(healer);
            if (d != null) d.addRpgXp(healer, Math.max(1, Math.round(healed / 2)));
        }
        if (target.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.HEART, target.getX(), target.getY() + target.getBbHeight() + 0.2, target.getZ(),
                    4, 0.3, 0.2, 0.3, 0.0);
        }
        return healed;
    }

    /** Objetivo de curación elegido en el HUD del grupo (jugador -> entidad). Solo en memoria: se reinicia al salir. */
    private static final java.util.Map<java.util.UUID, java.util.UUID> HEAL_TARGETS = new java.util.concurrent.ConcurrentHashMap<>();

    public static void setHealTarget(ServerPlayer player, @Nullable java.util.UUID target) {
        if (target == null) HEAL_TARGETS.remove(player.getUUID());
        else HEAL_TARGETS.put(player.getUUID(), target);
    }

    @SubscribeEvent
    public static void onLogoutClearHealTarget(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        HEAL_TARGETS.remove(event.getEntity().getUUID());
    }

    /**
     * Devuelve el objetivo explícito elegido en el HUD de la Party (si está vivo y a alcance), o null si está en automático.
     */
    @Nullable
    public static LivingEntity getSelectedHealTarget(ServerPlayer caster, double range) {
        if (caster == null) return null;
        java.util.UUID chosen = HEAL_TARGETS.get(caster.getUUID());
        if (chosen == null) return null;
        if (chosen.equals(caster.getUUID())) return caster;
        for (LivingEntity ally : PartyManager.getAllies(caster, range)) {
            if (ally.getUUID().equals(chosen) && ally.isAlive()) return ally;
        }
        if (caster.level() instanceof ServerLevel sl) {
            for (LivingEntity ally : com.pablo.tenseicraft.entities.TomperBearEntity.collectAllFriendlyTargets(sl, caster, range)) {
                if (ally.getUUID().equals(chosen) && ally.isAlive()) return ally;
            }
        }
        return null;
    }

    /**
     * Objetivo de una cura o protección: el elegido en el HUD del grupo (▲/▼ o Alt+Scroll), si está vivo y a alcance;
     * si no, el aliado que miras; si no, el miembro del grupo con menos vida; si no, tú mismo (cuando {@code allowSelf}).
     */
    @Nullable
    public static LivingEntity supportTarget(ServerPlayer caster, double range, boolean allowSelf) {
        java.util.UUID chosen = HEAL_TARGETS.get(caster.getUUID());
        if (chosen != null) {
            if (chosen.equals(caster.getUUID())) {
                if (allowSelf) return caster;
            } else {
                LivingEntity selected = getSelectedHealTarget(caster, range);
                if (selected != null && selected.isAlive()) return selected;
                caster.displayClientMessage(Component.translatable("tenseicraft.party.heal_target.out_of_range")
                        .withStyle(net.minecraft.ChatFormatting.GOLD), true);
            }
        }
        var hit = AbstractCourtSpell.raycast(caster.level(), caster, (float) range);
        if (hit instanceof net.minecraft.world.phys.EntityHitResult ehr && ehr.getEntity() instanceof LivingEntity le
                && le != caster && AbstractCourtSpell.isFriendly(caster, le)) {
            return le;
        }
        LivingEntity lowest = null;
        for (LivingEntity ally : PartyManager.getAllies(caster, range)) {
            if (ally == caster || !ally.isAlive()) continue;
            if (ally.getHealth() >= ally.getMaxHealth()) continue;
            if (lowest == null || ally.getHealth() / ally.getMaxHealth() < lowest.getHealth() / lowest.getMaxHealth()) {
                lowest = ally;
            }
        }
        if (lowest != null) return lowest;
        return allowSelf ? caster : null;
    }

    // ------------------------------------------------------------------ daño

    private static boolean isVoidCreature(Entity e) {
        var key = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
        return key.getNamespace().equals(TenseiCraftMod.MOD_ID) && key.getPath().contains("voidborn");
    }

    private static boolean isFrontal(LivingEntity victim, DamageSource source) {
        Vec3 from = source.getSourcePosition();
        if (from == null) return false;
        Vec3 look = victim.getLookAngle().multiply(1, 0, 1).normalize();
        Vec3 to = from.subtract(victim.position()).multiply(1, 0, 1);
        return to.lengthSqr() > 1.0E-4 && look.dot(to.normalize()) > 0.2;
    }

    private static boolean hasAllyNear(ServerPlayer p, double radius) {
        for (LivingEntity e : PartyManager.getAllies(p, radius)) {
            if (e != p && e instanceof Player) return true;
        }
        return false;
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onIncoming(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;
        DamageSource source = event.getSource();
        float amount = event.getAmount();

        // ----- quien recibe
        if (victim instanceof ServerPlayer vp) {
            vp.getPersistentData().putLong(TAG_LAST_HURT, now(vp));
            if (active(vp, TAG_WALL_UNTIL) && isFrontal(vp, source)) amount *= 0.5F;
            if (active(vp, TAG_BASTION_UNTIL)) amount *= 1.0F - vp.getPersistentData().getFloat(TAG_BASTION_PCT);
        }
        // Fortaleza Viviente: aliados cerca de un Guardián con la final reciben −15%
        if (victim.level() instanceof ServerLevel sl && !(source.is(DamageTypeTags.BYPASSES_INVULNERABILITY))) {
            for (ServerPlayer g : sl.players()) {
                if (g == victim || g.distanceToSqr(victim) > 64) continue;
                if (lv(g, SkillNode.LIVING_FORTRESS) > 0 && PartyManager.isAllied(g, victim)) {
                    amount *= 0.85F;
                    break;
                }
            }
        }
        // Interceptar: el Guardián recibe parte del daño del aliado protegido
        CompoundTag vpd = victim.getPersistentData();
        if (!redirecting && vpd.hasUUID(TAG_INTERCEPT_BY) && vpd.getLong(TAG_INTERCEPT_UNTIL) > now(victim)
                && victim.level() instanceof ServerLevel sl) {
            Player guardian = sl.getPlayerByUUID(vpd.getUUID(TAG_INTERCEPT_BY));
            if (guardian instanceof ServerPlayer gp && gp.isAlive() && gp != victim && gp.distanceToSqr(victim) < 24 * 24) {
                float share = amount * vpd.getFloat(TAG_INTERCEPT_PCT);
                amount -= share;
                redirecting = true;
                try {
                    gp.hurt(gp.damageSources().generic(), share);
                } finally {
                    redirecting = false;
                }
            }
        }

        // ----- quien golpea
        if (source.getEntity() instanceof ServerPlayer ap && ap != victim) {
            PlayerRpgData d = data(ap);
            Senda s = SkillTree.senda(d);
            double drawback = d == null ? 0 : SkillTree.drawback(d);
            if (s == Senda.HEALER) amount *= (float) (1 - drawback);
            if (s == Senda.GUARDIAN && !hasAllyNear(ap, 16)) amount *= (float) (1 - drawback);

            boolean melee = source.getDirectEntity() == ap && !source.is(DamageTypeTags.IS_PROJECTILE);
            if (melee && active(ap, TAG_VEIL_UNTIL)) {
                ap.getPersistentData().remove(TAG_VEIL_UNTIL);
                ap.removeEffect(MobEffects.INVISIBILITY);
                amount *= 1.5F;
                victim.getPersistentData().putUUID(TAG_VEIL_MARK_BY, ap.getUUID());
                victim.getPersistentData().putLong(TAG_VEIL_MARK_AT, now(victim));
                ap.serverLevel().sendParticles(ParticleTypes.SMOKE, victim.getX(), victim.getY() + 1, victim.getZ(), 15, 0.3, 0.4, 0.3, 0.05);
            }
            if (melee && active(ap, TAG_EXEC_UNTIL)) {
                int el = ap.getPersistentData().getInt(TAG_EXEC_LVL);
                ap.getPersistentData().remove(TAG_EXEC_UNTIL);
                if (victim.getHealth() < victim.getMaxHealth() * 0.30F) {
                    amount *= 1.75F + 0.25F * el;
                    ap.serverLevel().playSound(null, victim.getX(), victim.getY(), victim.getZ(),
                            SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0F, 0.6F);
                }
            }
        }
        event.setAmount(amount);
    }

    @SubscribeEvent
    public static void onDamaged(LivingDamageEvent.Post event) {
        LivingEntity victim = event.getEntity();
        DamageSource source = event.getSource();
        float dealt = event.getNewDamage();
        if (dealt <= 0) return;
        // Sed de Sangre: robo de vida cuerpo a cuerpo
        if (source.getEntity() instanceof ServerPlayer ap && source.getDirectEntity() == ap) {
            int bt = lv(ap, SkillNode.BLOODTHIRST);
            if (bt > 0) ap.heal(dealt * (0.03F + 0.025F * (bt - 1)));
        }
        // Espinas: devuelve parte del daño cuerpo a cuerpo recibido
        if (victim instanceof ServerPlayer vp && source.getEntity() instanceof LivingEntity attacker
                && source.getDirectEntity() == attacker && !source.is(DamageTypes.THORNS)) {
            int th = lv(vp, SkillNode.THORNS);
            if (th > 0) attacker.hurt(vp.damageSources().thorns(vp), dealt * (0.05F + 0.05F * th));
        }
    }

    @SubscribeEvent
    public static void onCrit(CriticalHitEvent event) {
        if (!event.isCriticalHit() || !(event.getEntity() instanceof ServerPlayer p)) return;
        int ki = lv(p, SkillNode.KILLER_INSTINCT);
        if (ki > 0) event.setDamageMultiplier(event.getDamageMultiplier() * (1.0F + 0.10F * ki));
    }

    @SubscribeEvent
    public static void onKnockback(LivingKnockBackEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && active(p, TAG_BASTION_UNTIL)) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity dying = event.getEntity();
        if (!(dying.level() instanceof ServerLevel sl)) return;
        // Vínculo Vital: un Sanador cercano evita la muerte de un aliado (o la propia)
        if (dying instanceof Player) {
            long t = sl.getGameTime();
            for (ServerPlayer h : sl.players()) {
                if (h.distanceToSqr(dying) > 24 * 24 || lv(h, SkillNode.VITAL_BOND) <= 0) continue;
                if (h != dying && !PartyManager.isAllied(h, dying)) continue;
                if (h.getPersistentData().getLong(TAG_BOND_READY) > t) continue;
                event.setCanceled(true);
                dying.setHealth(dying.getMaxHealth());
                dying.removeEffect(MobEffects.WITHER);
                dying.removeEffect(MobEffects.POISON);
                h.getPersistentData().putLong(TAG_BOND_READY, t + 20 * 60 * 5);
                sl.playSound(null, dying.getX(), dying.getY(), dying.getZ(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1.0F, 1.2F);
                sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, dying.getX(), dying.getY() + 1, dying.getZ(), 40, 0.5, 0.8, 0.5, 0.3);
                h.displayClientMessage(Component.translatable("tenseicraft.senda.vital_bond_triggered", dying.getDisplayName()), true);
                return;
            }
        }
        // Danza de Sombras: matar con el golpe del Velo reinicia su enfriamiento
        CompoundTag pd = dying.getPersistentData();
        if (pd.hasUUID(TAG_VEIL_MARK_BY) && sl.getGameTime() - pd.getLong(TAG_VEIL_MARK_AT) <= 40) {
            Player killer = sl.getPlayerByUUID(pd.getUUID(TAG_VEIL_MARK_BY));
            if (killer instanceof ServerPlayer kp && lv(kp, SkillNode.SHADOW_DANCE) > 0) {
                MagicData md = MagicData.getPlayerMagicData(kp);
                md.getPlayerCooldowns().removeCooldown(SendaSpells.SHADOW_VEIL.get().getSpellId());
                md.getPlayerCooldowns().syncToPlayer(kp);
                kp.displayClientMessage(Component.translatable("tenseicraft.senda.shadow_dance_reset"), true);
            }
        }
    }

    // ------------------------------------------------------------------ objetivos (Velo, Provocar, desventaja del Guardián)

    @SubscribeEvent
    public static void onTarget(LivingChangeTargetEvent event) {
        LivingEntity mob = event.getEntity();
        if (!(mob.level() instanceof ServerLevel sl)) return;
        LivingEntity target = event.getNewAboutToBeSetTarget();
        // Provocación activa: solo puede mirar al Guardián
        CompoundTag md = mob.getPersistentData();
        if (md.hasUUID(TAG_TAUNT_BY) && md.getLong(TAG_TAUNT_UNTIL) > sl.getGameTime()) {
            // El que provoca puede ser un jugador Guardián o un aventurero tanque
            net.minecraft.world.entity.Entity raw = sl.getEntity(md.getUUID(TAG_TAUNT_BY));
            if (raw instanceof LivingEntity taunter && taunter.isAlive() && target != taunter
                    && taunter.distanceToSqr(mob) < 32.0D * 32.0D) {
                event.setNewAboutToBeSetTarget(taunter);
                return;
            }
        }
        if (target instanceof ServerPlayer tp && active(tp, TAG_VEIL_UNTIL)) {
            event.setCanceled(true);
            return;
        }
        // Desventaja del Guardián: los enemigos lo prefieren cuando está cerca de sus aliados
        if (target instanceof Player && mob instanceof Mob && sl.random.nextFloat() < 0.35F) {
            for (ServerPlayer g : sl.players()) {
                if (g == target || g.distanceToSqr(target) > 64 || !g.isAlive()) continue;
                if (SkillTree.hasSenda(g, Senda.GUARDIAN) && PartyManager.isAllied(g, target)) {
                    event.setNewAboutToBeSetTarget(g);
                    return;
                }
            }
        }
    }

    // ------------------------------------------------------------------ por segundo: atributos y regeneración

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.tickCount % 20 != 0) return;
        PlayerRpgData d = data(p);
        if (d == null) return;
        Senda s = SkillTree.senda(d);
        double drawback = SkillTree.drawback(d);

        int iron = s == Senda.GUARDIAN ? SkillTree.level(d, SkillNode.IRON_SKIN) : 0;
        setModifier(p.getAttribute(Attributes.ARMOR), IRON_ARMOR, 2.0 * iron, AttributeModifier.Operation.ADD_VALUE);
        setModifier(p.getAttribute(Attributes.KNOCKBACK_RESISTANCE), IRON_KB, 0.1 * iron, AttributeModifier.Operation.ADD_VALUE);

        double warrior = s == Senda.WARRIOR ? -drawback : 0;
        setModifier(p.getAttribute(Attributes.MAX_HEALTH), WARRIOR_HP, warrior, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        setModifier(p.getAttribute(Attributes.ARMOR), WARRIOR_ARMOR, warrior, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());

        // Bastión: plantado en el sitio
        if (active(p, TAG_BASTION_UNTIL)) {
            p.serverLevel().sendParticles(ParticleTypes.ENCHANTED_HIT, p.getX(), p.getY() + 0.1, p.getZ(), 8, 0.6, 0.05, 0.6, 0.0);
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

    /** Escalón de la Habilidad Única según el rango (F = 0 … A = 5). */
    public static int uniqueTier(Player p) {
        return UniqueEffects.tier(p);
    }

    /** Aplica la provocación a un enemigo. */
    public static void taunt(ServerPlayer guardian, Mob mob, int ticks) {
        mob.getPersistentData().putUUID(TAG_TAUNT_BY, guardian.getUUID());
        mob.getPersistentData().putLong(TAG_TAUNT_UNTIL, now(mob) + ticks);
        mob.setTarget(guardian);
    }

    /** Hace que los enemigos que te seguían pierdan tu rastro (Velo de Sombra). */
    public static void dropAggro(ServerPlayer p, double radius) {
        List<Mob> mobs = p.serverLevel().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(radius),
                m -> m.getTarget() == p);
        for (Mob m : mobs) {
            m.setTarget(null);
            m.getNavigation().stop();
        }
    }

    /** Protege a un aliado con Interceptar. */
    public static void intercept(ServerPlayer guardian, LivingEntity ally, float pct, int ticks) {
        CompoundTag t = ally.getPersistentData();
        t.putUUID(TAG_INTERCEPT_BY, guardian.getUUID());
        t.putLong(TAG_INTERCEPT_UNTIL, now(ally) + ticks);
        t.putFloat(TAG_INTERCEPT_PCT, pct);
    }

    @Nullable
    public static UUID taunter(Mob mob) {
        return mob.getPersistentData().hasUUID(TAG_TAUNT_BY) ? mob.getPersistentData().getUUID(TAG_TAUNT_BY) : null;
    }
}
