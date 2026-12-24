package com.pablo.tenseicraft.entities.ai;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/**
 * Rutina nocturna de los NPCs con puesto de trabajo: al anochecer vuelven a su puesto y se quedan ahí hasta el
 * amanecer (sin pasear). Los comerciantes avisan cuando cierran y cuando vuelven a abrir.
 * Se puede seguir hablando con ellos: la noche no bloquea misiones ni tiendas.
 */
public class NpcNightRestGoal extends Goal {

    private final PathfinderMob npc;
    private int repath;

    public NpcNightRestGoal(PathfinderMob npc) {
        this.npc = npc;
        this.setFlags(EnumSet.of(Flag.MOVE));
    }

    private boolean isMerchant() {
        String type = NpcSocial.typeOf(npc);
        return "megu".equals(type) || "redfox".equals(type);
    }

    @Override
    public boolean canUse() {
        return npc.level().isNight() && npc.getRestrictCenter() != BlockPos.ZERO && npc.hasRestriction()
                && npc.getTarget() == null && !NpcSocial.isTalking(npc);
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void start() {
        repath = 0;
        if (isMerchant()) NpcSocial.bark(npc, "tenseicraft.npc.bark.merchant.closing", true);
    }

    @Override
    public void tick() {
        if (--repath > 0) return;
        repath = 20;
        BlockPos home = npc.getRestrictCenter();
        if (npc.distanceToSqr(home.getX() + 0.5D, home.getY(), home.getZ() + 0.5D) > 4.0D) {
            npc.getNavigation().moveTo(home.getX() + 0.5D, home.getY(), home.getZ() + 0.5D, 0.6D);
        } else {
            npc.getNavigation().stop();
        }
    }

    @Override
    public void stop() {
        // Al amanecer (y no porque lo interrumpa una charla o una pelea)
        if (!npc.level().isNight() && isMerchant()) {
            NpcSocial.bark(npc, "tenseicraft.npc.bark.merchant.open", true);
        }
    }
}
