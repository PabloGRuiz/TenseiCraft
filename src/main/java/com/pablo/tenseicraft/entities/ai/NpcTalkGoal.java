package com.pablo.tenseicraft.entities.ai;

import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;

import java.util.EnumSet;

/** Mientras el jugador le habla (diálogo, tienda o diario abiertos), el NPC se queda quieto y lo mira. */
public class NpcTalkGoal extends Goal {

    private final PathfinderMob npc;
    private Player partner;

    public NpcTalkGoal(PathfinderMob npc) {
        this.npc = npc;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    private boolean available() {
        if (npc.getTarget() != null || npc.isSleeping() || npc.isPassenger()) return false;
        partner = NpcSocial.talkPartner(npc);
        return partner != null;
    }

    @Override
    public boolean canUse() {
        return available();
    }

    @Override
    public boolean canContinueToUse() {
        return available();
    }

    @Override
    public void start() {
        npc.getNavigation().stop();
    }

    @Override
    public void stop() {
        partner = null;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        npc.getNavigation().stop();
        if (partner != null) {
            npc.getLookControl().setLookAt(partner, 30.0F, 30.0F);
            // Gira el cuerpo hacia el jugador poco a poco para que no hable de costado
            double dx = partner.getX() - npc.getX();
            double dz = partner.getZ() - npc.getZ();
            float wanted = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
            float body = npc.yBodyRot + net.minecraft.util.Mth.wrapDegrees(wanted - npc.yBodyRot) * 0.25F;
            npc.setYBodyRot(body);
        }
    }
}
