package com.pablo.tenseicraft.client.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.ModKeyMappings;
import com.pablo.tenseicraft.entities.ai.CompanionTactics;
import com.pablo.tenseicraft.network.CompanionOrderPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Tecla de órdenes a compañeros (B por defecto):
 *  - mirando a un enemigo: "¡atacad a ese!";
 *  - agachado: "reagrupaos" (dejan de pelear y vuelven contigo);
 *  - si no: cambia el modo de combate (Equilibrado → Agresivo → Defensivo → Pasivo).
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID, value = Dist.CLIENT)
public class CompanionOrderClientEvents {

    private static final double PICK_RANGE = 32.0D;

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.screen != null) return;
        while (ModKeyMappings.COMPANION_ORDER_KEY.get().consumeClick()) {
            if (mc.player.isShiftKeyDown()) {
                PacketDistributor.sendToServer(new CompanionOrderPayload(CompanionTactics.ACTION_REGROUP, -1));
                continue;
            }
            Entity looked = pickLooked(mc);
            if (looked != null) {
                PacketDistributor.sendToServer(new CompanionOrderPayload(CompanionTactics.ACTION_FOCUS, looked.getId()));
            } else {
                PacketDistributor.sendToServer(new CompanionOrderPayload(CompanionTactics.ACTION_CYCLE_MODE, -1));
            }
        }
    }

    private static Entity pickLooked(Minecraft mc) {
        Vec3 eye = mc.player.getEyePosition();
        Vec3 look = mc.player.getViewVector(1.0F);
        Vec3 end = eye.add(look.scale(PICK_RANGE));
        // No atravesar paredes: corta el rayo en el primer bloque
        var blockHit = mc.level.clip(new net.minecraft.world.level.ClipContext(eye, end,
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE,
                mc.player));
        if (blockHit.getType() != net.minecraft.world.phys.HitResult.Type.MISS) end = blockHit.getLocation();
        AABB box = mc.player.getBoundingBox().expandTowards(end.subtract(eye)).inflate(1.0D);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(mc.level, mc.player, eye, end, box,
                e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator() && e != mc.player);
        return hit != null ? hit.getEntity() : null;
    }
}
