package com.pablo.tenseicraft.entities.ai;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.entities.AdventurerNpcEntity;
import com.pablo.tenseicraft.entities.SpiritualReaperEntity;
import com.pablo.tenseicraft.magic.court.AbstractCourtSpell;
import com.pablo.tenseicraft.mobs.BossScalingHandler;
import com.pablo.tenseicraft.network.CombatBarkPayload;
import com.pablo.tenseicraft.party.PartyManager;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * IA táctica común a los compañeros del jugador (aventureros contratados y el Segador reclutado):
 * prioridad de objetivos, rol según el arma, modo de combate y órdenes rápidas, esquive de ataques
 * telegrafiados y frases de combate en globo.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class CompanionTactics {

    // ------------------------------------------------------------------ ajustes

    /** Radio (alrededor del dueño) en el que los compañeros buscan enemigos. */
    public static final double ENGAGE_RADIUS = 16.0D;
    public static final double ENGAGE_RADIUS_AGGRESSIVE = 24.0D;
    /** En modo Defensivo no persiguen a nada que esté a más de esta distancia del dueño. */
    public static final double DEFENSIVE_LEASH = 12.0D;
    /** Margen de puntaje para cambiar de objetivo (evita que salten de uno a otro sin parar). */
    public static final double SWITCH_MARGIN = 15.0D;
    /** Duración de la orden "atacar a ese". */
    public static final int FOCUS_TICKS = 400;
    /** Duración de la orden "reagruparse": dejan de pelear y vuelven con el dueño. */
    public static final int REGROUP_TICKS = 80;

    private static final String TAG_ORDER = "TenseiCompanionOrder";
    private static final String TAG_REGROUP_UNTIL = "TenseiCompanionRegroupUntil";

    private CompanionTactics() {
    }

    // ------------------------------------------------------------------ roles y modos

    public enum Role {
        WARRIOR("warrior"), ARCHER("archer"), GUARDIAN("guardian");

        public final String id;

        Role(String id) {
            this.id = id;
        }

        public Component displayName() {
            return Component.translatable("tenseicraft.companion.role." + id);
        }
    }

    /** Modo de combate que el jugador elige para todos sus compañeros (tecla de órdenes). */
    public enum Order {
        BALANCED("balanced"), AGGRESSIVE("aggressive"), DEFENSIVE("defensive"), PASSIVE("passive");

        public final String id;

        Order(String id) {
            this.id = id;
        }

        public Order next() {
            return values()[(ordinal() + 1) % values().length];
        }

        public static Order byIndex(int i) {
            return i >= 0 && i < values().length ? values()[i] : BALANCED;
        }
    }

    public static Role roleOf(LivingEntity companion) {
        if (companion instanceof SpiritualReaperEntity) return Role.WARRIOR;
        if (companion instanceof AdventurerNpcEntity adv) {
            switch (adv.getAdventurerClass()) {
                case TANK -> { return Role.GUARDIAN; }
                case MAGE, HEALER -> { return Role.ARCHER; } // a distancia: cubren y no se meten en el cuerpo a cuerpo
                case SPIRIT_BLADE -> { return Role.WARRIOR; }
                default -> { }
            }
        }
        ItemStack main = companion.getMainHandItem();
        if (main.getItem() instanceof BowItem || main.getItem() instanceof CrossbowItem) return Role.ARCHER;
        if (companion.getOffhandItem().getItem() instanceof ShieldItem) return Role.GUARDIAN;
        return Role.WARRIOR;
    }

    public static Order orderOf(@Nullable ServerPlayer owner) {
        return owner == null ? Order.BALANCED : Order.byIndex(owner.getPersistentData().getInt(TAG_ORDER));
    }

    // ------------------------------------------------------------------ dueño y compañeros

    /**
     * Dueño de un compañero activo que te sigue, o null. Los que dejaste esperando o de guardia en un puesto
     * no reciben órdenes ni persiguen lo que te ataca a lo lejos (solo se defienden).
     */
    @Nullable
    public static ServerPlayer ownerOf(Entity e) {
        if (e instanceof AdventurerNpcEntity adv && adv.isHired() && !adv.isStaying()
                && adv.getHiringPlayer() instanceof ServerPlayer sp && sp.isAlive()) {
            return sp;
        }
        if (e instanceof SpiritualReaperEntity reaper && reaper.isRecruited() && !reaper.isWaiting()) {
            ServerPlayer sp = reaper.getRecruiter();
            return sp != null && sp.isAlive() ? sp : null;
        }
        return null;
    }

    /** Compañeros cargados de un jugador cerca de él. */
    public static List<PathfinderMob> companionsOf(ServerPlayer owner, double radius) {
        List<PathfinderMob> out = new ArrayList<>();
        for (PathfinderMob mob : owner.serverLevel().getEntitiesOfClass(PathfinderMob.class,
                owner.getBoundingBox().inflate(radius), m -> m.isAlive() && ownerOf(m) == owner)) {
            out.add(mob);
        }
        return out;
    }

    public static boolean isRegrouping(Mob mob) {
        return mob.getPersistentData().getLong(TAG_REGROUP_UNTIL) > mob.level().getGameTime();
    }

    // ------------------------------------------------------------------ objetivo

    private record Focus(UUID target, long until) {}

    private static final Map<UUID, Focus> FOCUS = new ConcurrentHashMap<>();

    @Nullable
    private static UUID focusOf(ServerPlayer owner) {
        Focus f = FOCUS.get(owner.getUUID());
        if (f == null) return null;
        if (f.until() < owner.level().getGameTime()) {
            FOCUS.remove(owner.getUUID());
            return null;
        }
        return f.target();
    }

    /** {@code true} si el jugador ordenó atacar a esta entidad y la orden sigue vigente. */
    public static boolean isFocus(ServerPlayer owner, LivingEntity e) {
        UUID f = focusOf(owner);
        return f != null && f.equals(e.getUUID());
    }

    /** Enemigo válido para un compañero: hostil (o atacando a alguien del grupo) y que se le pueda pegar. */
    public static boolean isValidEnemy(ServerPlayer owner, LivingEntity e) {
        if (!e.isAlive() || !AbstractCourtSpell.canHarm(owner, e)) return false;
        if (e instanceof Enemy) return true;
        return e instanceof Mob m && m.getTarget() != null && PartyManager.isAllied(owner, m.getTarget());
    }

    /** Puntaje de un enemigo para un compañero: más alto = más urgente. */
    public static double score(PathfinderMob companion, ServerPlayer owner, LivingEntity e, Role role,
                               @Nullable UUID focus) {
        double s = 10.0D;
        if (focus != null && focus.equals(e.getUUID())) s += 80.0D;
        LivingEntity victim = e instanceof Mob m ? m.getTarget() : null;
        if (victim == owner) {
            s += 40.0D;
            if (role == Role.GUARDIAN) s += 25.0D;
        } else if (victim == companion) {
            s += 20.0D;
        } else if (victim != null && PartyManager.isAllied(owner, victim)) {
            s += 25.0D;
        }
        float hpPct = e.getMaxHealth() > 0 ? e.getHealth() / e.getMaxHealth() : 1.0F;
        s += 20.0D * (1.0D - hpPct);
        if (role == Role.WARRIOR) s += 10.0D * (1.0D - hpPct); // remata a los heridos
        double dist = companion.distanceTo(e);
        s -= dist * 1.5D;
        if (role == Role.ARCHER) {
            if (e instanceof RangedAttackMob) s += 15.0D;          // contra-tirador
            if (e.distanceTo(owner) > 8.0D) s += 8.0D;             // cubre lo que el dueño no alcanza
        } else if (e instanceof Creeper) {
            s -= 30.0D;                                            // cuerpo a cuerpo: lejos de los creepers
        }
        if (BossScalingHandler.isBoss(e)) s += 5.0D;
        return s;
    }

    /** Mejor enemigo para este compañero según su rol, el modo y la orden de foco. */
    @Nullable
    public static LivingEntity pickTarget(PathfinderMob companion, ServerPlayer owner) {
        Order order = orderOf(owner);
        if (order == Order.PASSIVE || isRegrouping(companion)) return null;
        if (companion.level() != owner.level() || companion.distanceToSqr(owner) > 28.0D * 28.0D) return null;
        Role role = roleOf(companion);
        UUID focus = focusOf(owner);
        double radius = order == Order.AGGRESSIVE ? ENGAGE_RADIUS_AGGRESSIVE : ENGAGE_RADIUS;
        AABB box = owner.getBoundingBox().inflate(radius, 8.0D, radius);
        LivingEntity best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (LivingEntity e : owner.serverLevel().getEntitiesOfClass(LivingEntity.class, box,
                x -> x != companion && x != owner && isValidEnemy(owner, x))) {
            if (order == Order.DEFENSIVE) {
                // Solo lo que amenaza al grupo
                LivingEntity victim = e instanceof Mob m ? m.getTarget() : null;
                boolean threat = victim != null && PartyManager.isAllied(owner, victim);
                boolean focused = focus != null && focus.equals(e.getUUID());
                if (!threat && !focused) continue;
            }
            double sc = score(companion, owner, e, role, focus);
            if (sc > bestScore) {
                bestScore = sc;
                best = e;
            }
        }
        return best;
    }

    /**
     * Ajustes por tick (cada 10 ticks) que aplican el modo de combate a un compañero:
     * Pasivo y Reagruparse sueltan el objetivo; Defensivo no persigue lejos del dueño; el Guardián provoca.
     */
    public static void tickCompanion(PathfinderMob companion) {
        if (companion.level().isClientSide() || companion.tickCount % 10 != 0) return;
        ServerPlayer owner = ownerOf(companion);
        if (owner == null || owner.level() != companion.level()) return;
        LivingEntity target = companion.getTarget();
        Order order = orderOf(owner);

        if (isRegrouping(companion)) {
            if (target != null) companion.setTarget(null);
            if (companion.distanceToSqr(owner) > 9.0D) companion.getNavigation().moveTo(owner, 1.3D);
            return;
        }
        if (target != null) {
            UUID focus = focusOf(owner);
            boolean selfDefense = (companion.getLastHurtByMob() == target
                    && companion.tickCount - companion.getLastHurtByMobTimestamp() < 100)
                    || (focus != null && focus.equals(target.getUUID()));
            if (order == Order.PASSIVE && !selfDefense) {
                companion.setTarget(null);
            } else if (order == Order.DEFENSIVE && !selfDefense && target.distanceTo(owner) > DEFENSIVE_LEASH) {
                companion.setTarget(null);
            } else if (target instanceof Player p && !(p == companion.getLastHurtByMob())
                    && PartyManager.isAllied(owner, p)) {
                companion.setTarget(null); // nunca contra alguien del grupo
            }
        }

        // Aviso cuando el dueño está muy herido (como mucho cada 20 s)
        if (owner.getHealth() < owner.getMaxHealth() * 0.25F && companion.distanceToSqr(owner) < 16.0D * 16.0D) {
            long now = companion.level().getGameTime();
            if (now - companion.getPersistentData().getLong("TenseiCompanionLowOwnerAt") > 400L) {
                companion.getPersistentData().putLong("TenseiCompanionLowOwnerAt", now);
                bark(companion, "low_owner", true);
            }
        }

        // Guardián: cada 3 s provoca a quien amenaza a su dueño
        // (los aventureros tanque tienen su propia Provocar nativa en AdventurerClassKit)
        if (companion.tickCount % 60 == 0 && roleOf(companion) == Role.GUARDIAN && order != Order.PASSIVE
                && !(companion instanceof AdventurerNpcEntity)) {
            for (Mob m : owner.serverLevel().getEntitiesOfClass(Mob.class, companion.getBoundingBox().inflate(8.0D),
                    m -> m.isAlive() && m.getTarget() == owner && !BossScalingHandler.isBoss(m))) {
                if (companion.getRandom().nextFloat() < 0.4F) {
                    m.setTarget(companion);
                    bark(companion, "taunt", false);
                }
            }
        }
    }

    // ------------------------------------------------------------------ órdenes rápidas

    public static final int ACTION_CYCLE_MODE = 0;
    public static final int ACTION_FOCUS = 1;
    public static final int ACTION_REGROUP = 2;

    public static void issueOrder(ServerPlayer owner, int action, int entityId) {
        List<PathfinderMob> companions = companionsOf(owner, 48.0D);
        if (companions.isEmpty()) {
            owner.displayClientMessage(Component.translatable("tenseicraft.companion.order.none")
                    .withStyle(ChatFormatting.GRAY), true);
            return;
        }
        long now = owner.level().getGameTime();
        switch (action) {
            case ACTION_FOCUS -> {
                Entity e = owner.serverLevel().getEntity(entityId);
                if (!(e instanceof LivingEntity target) || !isValidEnemy(owner, target)
                        || e.distanceToSqr(owner) > 48.0D * 48.0D) {
                    owner.displayClientMessage(Component.translatable("tenseicraft.companion.order.no_target")
                            .withStyle(ChatFormatting.GRAY), true);
                    return;
                }
                FOCUS.put(owner.getUUID(), new Focus(target.getUUID(), now + FOCUS_TICKS));
                for (PathfinderMob c : companions) {
                    c.getPersistentData().remove(TAG_REGROUP_UNTIL);
                    c.setTarget(target); // la orden directa manda incluso en modo Pasivo
                }
                bark(companions.get(0), "focus", true);
                owner.displayClientMessage(Component.translatable("tenseicraft.companion.order.focus",
                        target.getDisplayName()).withStyle(ChatFormatting.RED), true);
                owner.playNotifySound(SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 0.7F, 1.4F);
            }
            case ACTION_REGROUP -> {
                FOCUS.remove(owner.getUUID());
                for (PathfinderMob c : companions) {
                    c.getPersistentData().putLong(TAG_REGROUP_UNTIL, now + REGROUP_TICKS);
                    c.setTarget(null);
                    c.getNavigation().moveTo(owner, 1.3D);
                }
                bark(companions.get(0), "regroup", true);
                owner.displayClientMessage(Component.translatable("tenseicraft.companion.order.regroup")
                        .withStyle(ChatFormatting.AQUA), true);
                owner.playNotifySound(SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 0.7F, 0.9F);
            }
            default -> {
                Order next = orderOf(owner).next();
                owner.getPersistentData().putInt(TAG_ORDER, next.ordinal());
                if (next == Order.PASSIVE) companions.forEach(c -> c.setTarget(null));
                owner.displayClientMessage(Component.translatable("tenseicraft.companion.order.mode",
                                Component.translatable("tenseicraft.companion.mode." + next.id),
                                Component.translatable("tenseicraft.companion.mode." + next.id + ".desc"))
                        .withStyle(ChatFormatting.GOLD), true);
                owner.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.6F, 1.2F);
            }
        }
    }

    // ------------------------------------------------------------------ frases de combate

    /**
     * Globo de diálogo sobre el compañero con una frase al azar de {@code tenseicraft.companion.bark.<event>.N}.
     * Las frases normales respetan un enfriamiento; las importantes (órdenes) suenan siempre.
     */
    public static void bark(Mob companion, String event, boolean important) {
        NpcSocial.bark(companion, "tenseicraft.companion.bark." + event, important);
    }

    @SubscribeEvent
    public static void onKill(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        if (event.getSource().getEntity() instanceof PathfinderMob killer && ownerOf(killer) != null) {
            if (BossScalingHandler.isBoss(event.getEntity())) {
                bark(killer, "boss_down", true);
            } else {
                // Si no queda nadie cerca, celebra la victoria; si no, a veces comenta la baja
                ServerPlayer owner = ownerOf(killer);
                LivingEntity dead = event.getEntity();
                boolean clear = owner != null && killer.level().getEntitiesOfClass(LivingEntity.class,
                        killer.getBoundingBox().inflate(12.0D), e -> e != dead && isValidEnemy(owner, e)).isEmpty();
                if (clear) {
                    bark(killer, "victory", false);
                } else if (killer.getRandom().nextFloat() < 0.35F) {
                    bark(killer, "kill", false);
                }
            }
        }
    }

    // ------------------------------------------------------------------ esquive de ataques telegrafiados

    private record Dodge(UUID companion, ServerLevel level, Vec3 from, long at) {}

    private static final List<Dodge> DODGES = new ArrayList<>();

    /** Lo llama {@link TelegraphedAttack#start}: los compañeros cercanos saltan fuera justo antes del golpe. */
    public static void onTelegraph(Mob attacker, int windupTicks) {
        if (!(attacker.level() instanceof ServerLevel sl)) return;
        long at = sl.getGameTime() + Math.max(2, windupTicks - 8);
        for (PathfinderMob c : sl.getEntitiesOfClass(PathfinderMob.class, attacker.getBoundingBox().inflate(10.0D),
                m -> m.isAlive() && m != attacker && ownerOf(m) != null)) {
            synchronized (DODGES) {
                DODGES.add(new Dodge(c.getUUID(), sl, attacker.position(), at));
            }
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        synchronized (DODGES) {
            if (DODGES.isEmpty()) return;
            Iterator<Dodge> it = DODGES.iterator();
            while (it.hasNext()) {
                Dodge d = it.next();
                if (d.level().getGameTime() < d.at()) continue;
                it.remove();
                if (!(d.level().getEntity(d.companion()) instanceof PathfinderMob c) || !c.isAlive()) continue;
                Vec3 away = c.position().subtract(d.from()).multiply(1.0D, 0.0D, 1.0D);
                if (away.lengthSqr() > 7.0D * 7.0D) continue; // ya está a salvo
                away = away.lengthSqr() < 1.0E-4 ? c.getLookAngle().reverse().multiply(1.0D, 0.0D, 1.0D) : away;
                away = away.normalize();
                c.getNavigation().stop();
                c.setDeltaMovement(away.x * 0.9D, 0.32D, away.z * 0.9D);
                c.hurtMarked = true;
                if (c.getRandom().nextFloat() < 0.5F) bark(c, "dodge", false);
            }
        }
    }
}
