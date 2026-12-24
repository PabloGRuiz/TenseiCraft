package com.pablo.tenseicraft.entities.ai;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;

import java.util.EnumSet;

/**
 * Elige el objetivo del compañero con {@link CompanionTactics#pickTarget}: lo que amenaza al dueño, la orden de
 * foco, los heridos y lo que conviene a su rol. Es de un solo disparo: fija el objetivo y deja correr al resto de
 * metas; cada medio segundo vuelve a evaluar y solo cambia si el nuevo objetivo es claramente mejor.
 */
public class CompanionTacticalTargetGoal extends TargetGoal {

    private final PathfinderMob companion;
    private LivingEntity pending;
    private int cooldown;

    public CompanionTacticalTargetGoal(PathfinderMob companion) {
        super(companion, false);
        this.companion = companion;
        this.setFlags(EnumSet.of(Flag.TARGET));
    }

    @Override
    public boolean canUse() {
        if (--cooldown > 0) return false;
        cooldown = 10;
        ServerPlayer owner = CompanionTactics.ownerOf(companion);
        if (owner == null || owner.level() != companion.level()) return false;
        LivingEntity best = CompanionTactics.pickTarget(companion, owner);
        if (best == null) return false;
        LivingEntity current = companion.getTarget();
        if (current == best) return false;
        if (current != null && current.isAlive() && CompanionTactics.isValidEnemy(owner, current)) {
            CompanionTactics.Role role = CompanionTactics.roleOf(companion);
            double gain = CompanionTactics.score(companion, owner, best, role, null)
                    - CompanionTactics.score(companion, owner, current, role, null);
            if (gain < CompanionTactics.SWITCH_MARGIN && !CompanionTactics.isFocus(owner, best)) return false;
        }
        pending = best;
        return true;
    }

    @Override
    public void start() {
        boolean wasIdle = companion.getTarget() == null;
        companion.setTarget(pending);
        if (wasIdle && pending != null) {
            CompanionTactics.Role role = CompanionTactics.roleOf(companion);
            String event = com.pablo.tenseicraft.mobs.BossScalingHandler.isBoss(pending) ? "boss"
                    : role == CompanionTactics.Role.ARCHER && companion.getRandom().nextBoolean() ? "archer_cover"
                    : role == CompanionTactics.Role.GUARDIAN && companion.getRandom().nextBoolean() ? "guardian_hold"
                    : "engage";
            CompanionTactics.bark(companion, event, false);
        }
        pending = null;
    }

    @Override
    public boolean canContinueToUse() {
        return false;
    }
}
