package com.pablo.tenseicraft.aureon;

import com.pablo.tenseicraft.entities.ai.TelegraphedAttack;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Lo que comparten todas las tropas del Sacro Imperio de Aureon: quién es de los suyos y sus técnicas de luz. */
public final class AureonForces {

    public static final int HOLY = 0xFFD24A;

    private AureonForces() {}

    public static boolean isAureon(Entity e) {
        return e instanceof AureonFighterEntity;
    }

    private static boolean canHit(LivingEntity caster, LivingEntity e) {
        return e != caster && e.isAlive() && !e.isSpectator() && !isAureon(e);
    }

    /** Lanza de luz: atraviesa en línea recta a todo lo que encuentre hasta el primer muro. */
    public static void lance(ServerLevel level, LivingEntity caster, Vec3 feet, Vec3 dir, double range, double width, float damage) {
        Vec3 from = feet.add(0.0D, 1.1D, 0.0D);
        Vec3 to = level.clip(new ClipContext(from, from.add(dir.scale(range)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster)).getLocation();
        double length = to.distanceTo(from);
        for (double d = 0.6D; d < length; d += 0.5D) {
            Vec3 at = from.add(dir.scale(d));
            level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 2, 0.08D, 0.08D, 0.08D, 0.01D);
        }
        SpawnVfx3dPayload.sendImpactCross(level, to.x, to.y, to.z, caster.getYRot(), 0.0F, HOLY, 1.5F, 14);
        level.playSound(null, from.x, from.y, from.z, SoundEvents.TRIDENT_THUNDER.value(), SoundSource.HOSTILE, 0.7F, 1.7F);
        for (LivingEntity hit : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(width + 1.0D),
                e -> canHit(caster, e))) {
            AABB box = hit.getBoundingBox().inflate(width * 0.5D);
            if (box.contains(from) || box.clip(from, to).isPresent()) {
                hit.hurt(caster.damageSources().indirectMagic(caster, caster), damage);
            }
        }
    }

    /** Juicio: una columna de luz sobre el círculo que ya estaba marcado en el suelo. */
    public static void judgement(ServerLevel level, LivingEntity caster, Vec3 spot, double radius, float damage) {
        SpawnVfx3dPayload.sendPillar(level, spot.x, spot.y, spot.z, HOLY, (float) radius * 0.6F, 26);
        SpawnVfx3dPayload.sendShockwave(level, spot.x, spot.y + 0.15D, spot.z, HOLY, (float) radius, 18);
        level.sendParticles(ParticleTypes.END_ROD, spot.x, spot.y + 0.8D, spot.z, 30, radius * 0.4D, 0.8D, radius * 0.4D, 0.1D);
        level.playSound(null, spot.x, spot.y, spot.z, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.HOSTILE, 0.9F, 1.5F);
        for (LivingEntity hit : level.getEntitiesOfClass(LivingEntity.class,
                new AABB(spot, spot).inflate(radius, 3.0D, radius), e -> canHit(caster, e))) {
            if (TelegraphedAttack.isInside(hit, spot, radius)) {
                hit.hurt(caster.damageSources().indirectMagic(caster, caster), damage);
            }
        }
    }
}
