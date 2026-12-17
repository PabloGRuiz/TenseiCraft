package com.pablo.tenseicraft.mobs;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.config.RpgServerConfig;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.entities.AdventurerNpcEntity;
import com.pablo.tenseicraft.entities.AliceNpcEntity;
import com.pablo.tenseicraft.entities.ElderWizardNpcEntity;
import com.pablo.tenseicraft.entities.GuildMasterNpcEntity;
import com.pablo.tenseicraft.entities.MeguNpcEntity;
import com.pablo.tenseicraft.entities.ReimuNpcEntity;
import com.pablo.tenseicraft.entities.TownswomanNpcEntity;
import com.pablo.tenseicraft.entities.VoidbornLeechEntity;
import com.pablo.tenseicraft.entities.WindMasterNpcEntity;
import com.pablo.tenseicraft.network.SpawnLodestoneVfxPayload;
import com.pablo.tenseicraft.world.city.CapitalCityManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * Ataque explosivo universal para toda entidad hostil con Rango superior a A (HAZARD en adelante):
 * - No es autodestructivo: la entidad sobrevive ilesa y proyecta la detonación sobre su objetivo.
 * - Tanto el radio de explosión como el daño escalan progresivamente desde HAZARD hasta GENESIS.
 * - Incluye telegrafiado visual/sonoro con Lodestone (1.2s) antes de detonar.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public class HighRankExplosiveAttackHandler {

    private static final String TAG_WINDUP = "RpgHighRankBlastWindup";
    private static final String TAG_NEXT_TICK = "RpgHighRankBlastNextTick";
    private static final String TAG_TARGET_X = "RpgHighRankBlastTx";
    private static final String TAG_TARGET_Y = "RpgHighRankBlastTy";
    private static final String TAG_TARGET_Z = "RpgHighRankBlastTz";

    private static final int WINDUP_TICKS = 24;

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (!RpgServerConfig.isHighRankExplosiveEnabled()) {
            return;
        }
        if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide() || !mob.isAlive()) {
            return;
        }
        if ((mob.tickCount + mob.getId()) % 4 != 0) {
            return;
        }
        // Salida rápida O(1) para mobs sin objetivo ni windup activo (evita consultas pesadas en mobs ociosos)
        CompoundTag pData = mob.getPersistentData();
        int windup = pData.getInt(TAG_WINDUP);
        if (windup <= 0 && mob.getTarget() == null) {
            return;
        }
        if (!(mob instanceof Enemy || mob instanceof Monster || BossScalingHandler.isBoss(mob))) {
            return;
        }
        if (!isEligibleAttacker(mob)) {
            return;
        }

        ThreatLevel threat = ThreatLevel.determineThreatLevel(mob);
        if (threat.ordinal() <= ThreatLevel.A.ordinal()) {
            return;
        }

        ServerLevel sl = (ServerLevel) mob.level();
        long gameTime = sl.getGameTime();

        if (windup > 0) {
            windup += 4;
            double tx = pData.getDouble(TAG_TARGET_X);
            double ty = pData.getDouble(TAG_TARGET_Y);
            double tz = pData.getDouble(TAG_TARGET_Z);

            // Actualizar suavemente la posición hacia el objetivo en los primeros instantes
            LivingEntity curTarget = mob.getTarget();
            if (windup <= 12 && curTarget != null && curTarget.isAlive()) {
                tx = curTarget.getX();
                ty = curTarget.getY() + 0.25;
                tz = curTarget.getZ();
                pData.putDouble(TAG_TARGET_X, tx);
                pData.putDouble(TAG_TARGET_Y, ty);
                pData.putDouble(TAG_TARGET_Z, tz);
            }

            if (windup >= WINDUP_TICKS) {
                pData.putInt(TAG_WINDUP, 0);
                pData.putLong(TAG_NEXT_TICK, gameTime + getCooldownForThreat(threat));
                detonateProjectedBlast(sl, mob, threat, tx, ty, tz);
            } else {
                pData.putInt(TAG_WINDUP, windup);
                int rgb = threat.getAuraColorRgb();
                SpawnLodestoneVfxPayload.send(sl, SpawnLodestoneVfxPayload.TYPE_VORTEX_SWIRL,
                        mob.getX(), mob.getY() + mob.getBbHeight() * 0.5, mob.getZ(), 0, 0, 0, rgb, 1.5f, 8);
                SpawnLodestoneVfxPayload.send(sl, SpawnLodestoneVfxPayload.TYPE_VORTEX_SWIRL,
                        tx, ty + 0.2, tz, 0, 0, 0, rgb, getRadiusForThreat(threat) * 0.7f, 10);
            }
            return;
        }

        long nextAllowed = pData.getLong(TAG_NEXT_TICK);
        if (gameTime < nextAllowed) {
            return;
        }

        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive() || target.isInvulnerable()) {
            return;
        }

        double distSqr = mob.distanceToSqr(target);
        if (distSqr < 6.25D || distSqr > 484.0D) { // 2.5 a 22 bloques
            return;
        }

        // Iniciar telegrafiado del ataque explosivo
        pData.putInt(TAG_WINDUP, 1);
        pData.putDouble(TAG_TARGET_X, target.getX());
        pData.putDouble(TAG_TARGET_Y, target.getY() + 0.25);
        pData.putDouble(TAG_TARGET_Z, target.getZ());

        sl.playSound(null, mob.getX(), mob.getY(), mob.getZ(),
                SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.HOSTILE, 1.1F, 0.85F);
        sl.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.BEACON_AMBIENT, SoundSource.HOSTILE, 0.9F, 1.4F);
    }

    private static void detonateProjectedBlast(ServerLevel sl, Mob attacker, ThreatLevel threat,
                                             double tx, double ty, double tz) {
        final float radius = getRadiusForThreat(threat);
        final float maxDamage = getDamageForThreat(threat);
        final boolean isVoidCaster = VoidbornLeechEntity.isSameVoidFaction(attacker);

        boolean insideCapital = CapitalCityManager.isInsideInitialCapital(BlockPos.containing(tx, ty, tz));
        Level.ExplosionInteraction interaction = insideCapital
                ? Level.ExplosionInteraction.NONE
                : Level.ExplosionInteraction.MOB;

        ExplosionDamageCalculator calc = new ExplosionDamageCalculator() {
            @Override
            public boolean shouldDamageEntity(Explosion explosion, Entity entity) {
                if (entity == attacker) {
                    return false;
                }
                if (attacker.isAlliedTo(entity)) {
                    return false;
                }
                if (isVoidCaster && VoidbornLeechEntity.isSameVoidFaction(entity)) {
                    return false;
                }
                return true;
            }

            @Override
            public float getEntityDamageAmount(Explosion explosion, Entity entity) {
                double dist = Math.sqrt(entity.distanceToSqr(tx, ty, tz));
                float factor = (float) Mth.clamp(1.0 - (dist / (radius * 1.35)), 0.25, 1.0);
                return maxDamage * factor * RpgServerConfig.getHighRankExplosionDamageMultiplier();
            }
        };

        sl.explode(
                attacker,
                attacker.damageSources().explosion(attacker, attacker),
                calc,
                tx, ty + 0.35, tz,
                radius,
                false,
                interaction
        );

        sl.playSound(null, tx, ty, tz, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.6F, 0.75F);
        sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, tx, ty + 0.5, tz, 1, 0, 0, 0, 0);
        SpawnLodestoneVfxPayload.send(
                sl,
                SpawnLodestoneVfxPayload.TYPE_EXPLOSION_BLAST,
                tx, ty + 0.4, tz,
                0, 0, 0,
                threat.getAuraColorRgb(),
                radius,
                Math.min(72, 26 + (int) (radius * 4))
        );
    }

    private static boolean isEligibleAttacker(Mob mob) {
        if (mob instanceof TamableAnimal tamable && tamable.isTame()) {
            return false;
        }
        return !(mob instanceof TownswomanNpcEntity
                || mob instanceof AdventurerNpcEntity
                || mob instanceof GuildMasterNpcEntity
                || mob instanceof ElderWizardNpcEntity
                || mob instanceof AliceNpcEntity
                || mob instanceof MeguNpcEntity
                || mob instanceof WindMasterNpcEntity
                || mob instanceof ReimuNpcEntity);
    }

    public static float getRadiusForThreat(ThreatLevel threat) {
        return switch (threat) {
            case HAZARD -> 3.5F;
            case CALAMITY -> 4.5F;
            case DISASTER -> 5.5F;
            case GRAND_DISASTER -> 6.5F;
            case CATASTROPHE -> 7.5F;
            case GENESIS -> 9.0F;
            default -> 3.0F;
        };
    }

    public static float getDamageForThreat(ThreatLevel threat) {
        return switch (threat) {
            case HAZARD -> 18.0F;
            case CALAMITY -> 26.0F;
            case DISASTER -> 36.0F;
            case GRAND_DISASTER -> 48.0F;
            case CATASTROPHE -> 62.0F;
            case GENESIS -> 80.0F;
            default -> 14.0F;
        };
    }

    public static int getCooldownForThreat(ThreatLevel threat) {
        return switch (threat) {
            case HAZARD -> 220;
            case CALAMITY -> 200;
            case DISASTER -> 180;
            case GRAND_DISASTER -> 160;
            case CATASTROPHE -> 150;
            case GENESIS -> 140;
            default -> 240;
        };
    }
}
