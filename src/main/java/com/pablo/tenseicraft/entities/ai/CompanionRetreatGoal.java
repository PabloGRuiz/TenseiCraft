package com.pablo.tenseicraft.entities.ai;

import com.pablo.tenseicraft.entities.SpiritualReaperEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * Retirada táctica: con poca vida el compañero deja de pelear y se pone detrás de su dueño (o se aleja del enemigo)
 * hasta recuperarse. Los aventureros se curan solos con sus pociones; el Segador canaliza energía espiritual.
 */
public class CompanionRetreatGoal extends Goal {

    /** Por debajo de esta fracción de vida se retira (en modo Agresivo, de la mitad). */
    public static final float RETREAT_AT = 0.30F;
    /** Vuelve a pelear al superar esta fracción. */
    public static final float RETURN_AT = 0.55F;
    public static final int MAX_TICKS = 120;
    public static final int COOLDOWN_TICKS = 300;

    private final PathfinderMob companion;
    private int ticks;
    private long nextAllowed;
    private LivingEntity threat;

    public CompanionRetreatGoal(PathfinderMob companion) {
        this.companion = companion;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    private float threshold(ServerPlayer owner) {
        return CompanionTactics.orderOf(owner) == CompanionTactics.Order.AGGRESSIVE ? RETREAT_AT * 0.5F : RETREAT_AT;
    }

    @Override
    public boolean canUse() {
        if (companion.level().getGameTime() < nextAllowed) return false;
        ServerPlayer owner = CompanionTactics.ownerOf(companion);
        if (owner == null) return false;
        LivingEntity t = companion.getTarget();
        if (t == null || !t.isAlive() || companion.distanceToSqr(t) > 14.0D * 14.0D) return false;
        if (companion.getHealth() > companion.getMaxHealth() * threshold(owner)) return false;
        threat = t;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return ticks < MAX_TICKS && threat != null && threat.isAlive()
                && companion.getHealth() < companion.getMaxHealth() * RETURN_AT
                && CompanionTactics.ownerOf(companion) != null;
    }

    @Override
    public void start() {
        ticks = 0;
        CompanionTactics.bark(companion, "retreat", true);
        if (companion instanceof SpiritualReaperEntity) {
            companion.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 1));
        }
        repath();
    }

    @Override
    public void tick() {
        ticks++;
        if (threat != null) companion.getLookControl().setLookAt(threat, 30.0F, 30.0F);
        if (ticks % 10 == 0) repath();
    }

    private void repath() {
        ServerPlayer owner = CompanionTactics.ownerOf(companion);
        Vec3 goal = null;
        if (owner != null && threat != null) {
            Vec3 behind = owner.position().subtract(threat.position()).multiply(1.0D, 0.0D, 1.0D);
            if (behind.lengthSqr() > 1.0E-4) goal = owner.position().add(behind.normalize().scale(4.0D));
        }
        if (goal == null && threat != null) goal = DefaultRandomPos.getPosAway(companion, 12, 5, threat.position());
        if (goal != null) companion.getNavigation().moveTo(goal.x, goal.y, goal.z, 1.35D);
    }

    @Override
    public void stop() {
        nextAllowed = companion.level().getGameTime() + COOLDOWN_TICKS;
        threat = null;
        companion.getNavigation().stop();
    }
}
