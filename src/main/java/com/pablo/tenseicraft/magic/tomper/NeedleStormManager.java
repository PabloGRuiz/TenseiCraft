package com.pablo.tenseicraft.magic.tomper;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.entities.ThrownNeedleEntity;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Tormenta de Mil Agujas: durante unos segundos, un abanico de agujas brota del carrete
 * a la espalda del lanzador y sale disparado hacia donde mira. Cientos de agujas en total.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class NeedleStormManager {

    /** Tormentas activas: se procesan en el tick del servidor. */
    private static final List<Storm> STORMS = new ArrayList<>();

    private NeedleStormManager() {}

    private static final class Storm {
        final UUID caster;
        final ServerLevel level;
        final AbstractSpell spell;
        final float damage;
        final int needlesPerTick;
        int ticksLeft;

        Storm(UUID caster, ServerLevel level, AbstractSpell spell, float damage, int needlesPerTick, int ticks) {
            this.caster = caster;
            this.level = level;
            this.spell = spell;
            this.damage = damage;
            this.needlesPerTick = needlesPerTick;
            this.ticksLeft = ticks;
        }
    }

    /** Desata la tormenta (si el lanzador ya tenía una en curso, se reemplaza). */
    public static void start(LivingEntity caster, ServerLevel level, AbstractSpell spell, float damagePerNeedle,
                             int needlesPerTick, int durationTicks) {
        STORMS.removeIf(s -> s.caster.equals(caster.getUUID()));
        STORMS.add(new Storm(caster.getUUID(), level, spell, damagePerNeedle, needlesPerTick, durationTicks));
        level.playSound(null, caster.getX(), caster.getY(), caster.getZ(),
                SoundEvents.TRIDENT_RIPTIDE_3.value(), SoundSource.PLAYERS, 1.0F, 1.6F);
        level.sendParticles(ParticleTypes.END_ROD, caster.getX(), caster.getY() + 1.4D, caster.getZ(),
                40, 1.2D, 0.8D, 1.2D, 0.08D);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (STORMS.isEmpty()) return;
        Iterator<Storm> it = STORMS.iterator();
        while (it.hasNext()) {
            Storm storm = it.next();
            Entity e = storm.level.getEntity(storm.caster);
            if (!(e instanceof LivingEntity caster) || !caster.isAlive() || caster.level() != storm.level
                    || (caster instanceof ServerPlayer sp && sp.isSpectator())) {
                it.remove();
                continue;
            }
            fire(storm, caster);
            if (--storm.ticksLeft <= 0) {
                storm.level.playSound(null, caster.getX(), caster.getY(), caster.getZ(),
                        SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 0.9F, 1.3F);
                it.remove();
            }
        }
    }

    private static void fire(Storm storm, LivingEntity caster) {
        RandomSource rand = caster.getRandom();
        Vec3 look = caster.getLookAngle().normalize();
        Vec3 up = new Vec3(0, 1, 0);
        Vec3 right = look.cross(up);
        if (right.lengthSqr() < 1.0E-4D) right = new Vec3(1, 0, 0);
        right = right.normalize();
        Vec3 realUp = right.cross(look).normalize();
        // Punto de mira: hasta 22 bloques por delante del lanzador
        Vec3 eye = caster.getEyePosition();
        Vec3 aim = eye.add(look.scale(22.0D));

        for (int i = 0; i < storm.needlesPerTick; i++) {
            // Brotan de un abanico detrás del lanzador (el carrete en la espalda)
            double angle = rand.nextDouble() * Math.PI;
            double radius = 1.2D + rand.nextDouble() * 1.6D;
            Vec3 origin = eye.add(look.scale(-0.6D))
                    .add(right.scale(Math.cos(angle) * radius))
                    .add(realUp.scale(Math.sin(angle) * radius * 0.8D + 0.2D));
            Vec3 target = aim.add(right.scale((rand.nextDouble() - 0.5D) * 7.0D))
                    .add(realUp.scale((rand.nextDouble() - 0.5D) * 4.0D));
            Vec3 dir = target.subtract(origin).normalize();

            ThrownNeedleEntity needle = new ThrownNeedleEntity(storm.level, caster)
                    .asSpell(storm.spell, storm.damage, 30, true);
            needle.setPos(origin.x, origin.y, origin.z);
            needle.shoot(dir.x, dir.y, dir.z, 2.6F, 2.5F);
            storm.level.addFreshEntity(needle);
        }
        if (storm.ticksLeft % 4 == 0) {
            storm.level.playSound(null, caster.getX(), caster.getY(), caster.getZ(),
                    SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.55F, 1.6F + rand.nextFloat() * 0.3F);
        }
    }
}
