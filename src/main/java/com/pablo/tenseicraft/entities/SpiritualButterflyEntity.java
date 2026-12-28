package com.pablo.tenseicraft.entities;

import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.data.ThreatRanked;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.party.PartyManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomFlyingGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Mariposa Espiritual: criatura nocturna que revolotea sobre bosques y praderas. Solo aparece de noche y a cielo
 * abierto (ver {@code SpiritualButterflySpawner}) y se desvanece al amanecer.
 * <p>
 * Al recibir un golpe se teletransporta a media distancia y abre una grieta de la que salen Voidborn hostiles
 * escalados al rango del atacante (o al promedio de su Party). El primer golpe nunca la mata: siempre hay pelea.
 * Al morir suelta 1-3 Polvo del Vacío (+1 por nivel de Botín).
 */
public class SpiritualButterflyEntity extends PathfinderMob implements ThreatRanked {

    public static final String TAG_BUTTERFLY_SUMMON = "TenseiButterflySummon";
    private static final DustParticleOptions SPIRIT_DUST = new DustParticleOptions(new Vector3f(0.55F, 0.75F, 1.0F), 0.8F);

    private static final int GLOW_TICKS = 400; // 20 s brillando tras cada golpe
    private int teleportCooldown = 0;
    private int summonCooldown = 0;
    private boolean hasSummoned = false;

    public SpiritualButterflyEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.moveControl = new FlyingMoveControl(this, 20, true);
        this.xpReward = 3;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 8.0D)
                .add(Attributes.FLYING_SPEED, 0.42D)
                .add(Attributes.MOVEMENT_SPEED, 0.2D)
                .add(Attributes.FOLLOW_RANGE, 16.0D);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        FlyingPathNavigation nav = new FlyingPathNavigation(this, level);
        nav.setCanOpenDoors(false);
        nav.setCanFloat(true);
        nav.setCanPassDoors(true);
        return nav;
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(3, new WaterAvoidingRandomFlyingGoal(this, 1.0D));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 6.0F));
    }

    @Override
    public void travel(Vec3 input) {
        if (this.isControlledByLocalInstance()) {
            if (this.isInWater()) {
                this.moveRelative(0.02F, input);
                this.move(MoverType.SELF, this.getDeltaMovement());
                this.setDeltaMovement(this.getDeltaMovement().scale(0.8D));
            } else {
                this.moveRelative(this.getSpeed(), input);
                this.move(MoverType.SELF, this.getDeltaMovement());
                this.setDeltaMovement(this.getDeltaMovement().scale(0.91D));
            }
        }
        this.calculateEntityAnimation(false);
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) {
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (this.level().isClientSide()) {
            if (this.tickCount % 4 == 0) {
                this.level().addParticle(SPIRIT_DUST, this.getRandomX(0.4D), this.getRandomY(), this.getRandomZ(0.4D), 0, -0.01D, 0);
            }
            return;
        }
        if (teleportCooldown > 0) teleportCooldown--;
        if (summonCooldown > 0) summonCooldown--;

        // Criatura de la noche: con el sol se deshace en polvo (sin soltar nada)
        if (this.tickCount % 40 == 0 && this.level().isDay() && !this.isPersistenceRequired()) {
            fadeAway();
        }
    }

    private void fadeAway() {
        if (this.level() instanceof ServerLevel sl) {
            sl.sendParticles(SPIRIT_DUST, this.getX(), this.getY() + 0.2D, this.getZ(), 16, 0.3D, 0.3D, 0.3D, 0.01D);
            sl.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 0.2D, this.getZ(), 4, 0.2D, 0.2D, 0.2D, 0.02D);
        }
        this.discard();
    }

    // =====================================================================
    // Golpe: teletransporte + grieta de Voidborn
    // =====================================================================

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.level().isClientSide() || this.isInvulnerableTo(source)) return super.hurt(source, amount);
        ServerPlayer attacker = resolvePlayer(source.getEntity());
        // El primer golpe de un jugador nunca la mata: esquiva en el último instante y responde
        if (attacker != null && !hasSummoned && amount >= this.getHealth()) {
            amount = Math.max(0.0F, this.getHealth() - 1.0F);
        }
        boolean hurt = super.hurt(source, amount);
        if (!this.isAlive() || !(this.level() instanceof ServerLevel sl)) return hurt;
        if (attacker != null || source.getEntity() instanceof LivingEntity) {
            // Brilla 20 s para que nunca se pierda de vista en la oscuridad
            this.addEffect(new MobEffectInstance(MobEffects.GLOWING, GLOW_TICKS, 0, false, false));
            if (teleportCooldown <= 0) {
                teleportCooldown = 40;
                teleportAway(sl);
            }
            if (attacker != null && summonCooldown <= 0) {
                summonCooldown = 600;
                hasSummoned = true;
                summonVoidborns(sl, attacker);
            }
        }
        return hurt;
    }

    @Nullable
    private static ServerPlayer resolvePlayer(@Nullable Entity e) {
        if (e instanceof ServerPlayer sp) return sp;
        if (e != null && e.level() instanceof ServerLevel sl) {
            java.util.UUID owner = PartyManager.getEntityOwnerUUID(e);
            if (owner != null) return sl.getServer().getPlayerList().getPlayer(owner);
        }
        return null;
    }

    /** Salta a 8-14 bloques en el aire libre, con estela de vacío. */
    private void teleportAway(ServerLevel sl) {
        Vec3 from = this.position();
        RandomSource r = this.getRandom();
        for (int attempt = 0; attempt < 16; attempt++) {
            double a = r.nextDouble() * Math.PI * 2.0D;
            double d = 8.0D + r.nextDouble() * 6.0D;
            int x = (int) Math.floor(from.x + Math.cos(a) * d);
            int z = (int) Math.floor(from.z + Math.sin(a) * d);
            if (!sl.hasChunk(x >> 4, z >> 4)) continue;
            int ground = sl.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            double y = Math.max(ground + 1.5D + r.nextDouble() * 2.5D, Math.min(from.y, ground + 6.0D));
            BlockPos bp = BlockPos.containing(x + 0.5D, y, z + 0.5D);
            if (!sl.getBlockState(bp).getCollisionShape(sl, bp).isEmpty()
                    || !sl.getBlockState(bp.above()).getCollisionShape(sl, bp.above()).isEmpty()) continue;
            sl.sendParticles(ParticleTypes.REVERSE_PORTAL, from.x, from.y + 0.3D, from.z, 24, 0.3D, 0.3D, 0.3D, 0.06D);
            sl.sendParticles(ParticleTypes.SQUID_INK, from.x, from.y + 0.3D, from.z, 8, 0.2D, 0.2D, 0.2D, 0.02D);
            this.teleportTo(x + 0.5D, y, z + 0.5D);
            this.getNavigation().stop();
            sl.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 0.3D, this.getZ(), 30, 0.4D, 0.4D, 0.4D, 0.4D);
            arrivalBeacon(sl);
            sl.playSound(null, from.x, from.y, from.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.NEUTRAL, 0.7F, 1.7F);
            sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 1.4F, 1.6F);
            return;
        }
    }

    /**
     * Destello en el punto de llegada: estallido de luz y una columna de chispas de ~7 bloques.
     * Se envía con largo alcance para que se vea desde lejos, de noche y entre árboles.
     */
    private void arrivalBeacon(ServerLevel sl) {
        double x = this.getX();
        double y = this.getY() + 0.3D;
        double z = this.getZ();
        for (ServerPlayer viewer : sl.players()) {
            if (viewer.distanceToSqr(x, y, z) > 96.0D * 96.0D) continue;
            sl.sendParticles(viewer, ParticleTypes.FLASH, true, x, y, z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
            sl.sendParticles(viewer, ParticleTypes.END_ROD, true, x, y, z, 40, 0.15D, 0.15D, 0.15D, 0.18D);
            sl.sendParticles(viewer, SPIRIT_DUST, true, x, y, z, 30, 0.6D, 0.6D, 0.6D, 0.02D);
            for (int i = 0; i < 14; i++) {
                sl.sendParticles(viewer, ParticleTypes.END_ROD, true, x, y + i * 0.5D, z, 1, 0.03D, 0.05D, 0.03D, 0.0D);
            }
            sl.sendParticles(viewer, ParticleTypes.GLOW, true, x, y + 0.5D, z, 12, 0.5D, 0.8D, 0.5D, 0.05D);
        }
    }

    /** Rango que manda la grieta: el del atacante o el promedio de su Party cercana. */
    private static int effectiveRankIndex(ServerPlayer attacker) {
        List<ServerPlayer> members = PartyManager.getOnlinePartyMembers(attacker);
        int sum = 0;
        int n = 0;
        for (ServerPlayer m : members) {
            if (m.level() != attacker.level() || m.distanceToSqr(attacker) > 48.0D * 48.0D) continue;
            PlayerRpgData d = m.getData(ModAttachments.PLAYER_RPG_DATA);
            sum += d != null ? d.getRank().getIndex() : 0;
            n++;
        }
        if (n == 0) {
            PlayerRpgData d = attacker.getData(ModAttachments.PLAYER_RPG_DATA);
            return d != null ? d.getRank().getIndex() : 0;
        }
        return Math.round(sum / (float) n);
    }

    private enum Spawn { LEECH_WEAK, LEECH_C, LEECH_B, VOIDBORN_B, VOIDBORN_A, HORNLESS, HORNED }

    /**
     * Composición de la grieta por rango:
     * F: 1 Sanguijuela menor · E: 2 menores · D: 2 Sanguijuelas · C: 2 Sanguijuelas (una alfa) + Voidborn ·
     * B: Voidborn + Sin Cuernos + Sanguijuela alfa · A: Voidborn Mayor + Con Cuernos + Sin Cuernos.
     */
    private static List<Spawn> composition(int rankIdx) {
        List<Spawn> list = new ArrayList<>();
        if (rankIdx <= AdventurerRank.F.getIndex()) {
            list.add(Spawn.LEECH_WEAK);
        } else if (rankIdx == AdventurerRank.E.getIndex()) {
            list.add(Spawn.LEECH_WEAK);
            list.add(Spawn.LEECH_WEAK);
        } else if (rankIdx == AdventurerRank.D.getIndex()) {
            list.add(Spawn.LEECH_C);
            list.add(Spawn.LEECH_C);
        } else if (rankIdx == AdventurerRank.C.getIndex()) {
            list.add(Spawn.LEECH_C);
            list.add(Spawn.LEECH_B);
            list.add(Spawn.VOIDBORN_B);
        } else if (rankIdx == AdventurerRank.B.getIndex()) {
            list.add(Spawn.VOIDBORN_B);
            list.add(Spawn.HORNLESS);
            list.add(Spawn.LEECH_B);
        } else {
            list.add(Spawn.VOIDBORN_A);
            list.add(Spawn.HORNED);
            list.add(Spawn.HORNLESS);
        }
        return list;
    }

    private void summonVoidborns(ServerLevel sl, ServerPlayer attacker) {
        List<Spawn> wave = composition(effectiveRankIndex(attacker));
        int spawned = 0;
        for (Spawn kind : wave) {
            BlockPos pos = findGround(sl, attacker.blockPosition(), 5.0D, 9.0D);
            if (pos == null) continue;
            Mob mob = create(sl, kind, pos);
            if (mob == null) continue;
            mob.getPersistentData().putBoolean(TAG_BUTTERFLY_SUMMON, true);
            mob.setTarget(attacker);
            if (sl.addFreshEntity(mob)) {
                spawned++;
                sl.sendParticles(ParticleTypes.REVERSE_PORTAL, mob.getX(), mob.getY() + 1.0D, mob.getZ(), 18, 0.4D, 0.8D, 0.4D, 0.08D);
            }
        }
        if (spawned > 0) {
            sl.playSound(null, attacker.getX(), attacker.getY(), attacker.getZ(), SoundEvents.EVOKER_PREPARE_SUMMON,
                    SoundSource.HOSTILE, 1.0F, 0.6F);
            attacker.displayClientMessage(net.minecraft.network.chat.Component.translatable("tenseicraft.butterfly.rift")
                    .withStyle(net.minecraft.ChatFormatting.DARK_PURPLE), true);
        }
    }

    @Nullable
    private static Mob create(ServerLevel sl, Spawn kind, BlockPos pos) {
        Mob mob = switch (kind) {
            case LEECH_WEAK, LEECH_C, LEECH_B -> ModEntities.VOIDBORN_LEECH.get().create(sl);
            case VOIDBORN_B, VOIDBORN_A -> ModEntities.VOIDBORN.get().create(sl);
            case HORNLESS -> ModEntities.HORNLESS_VOIDBORN.get().create(sl);
            case HORNED -> ModEntities.HORNED_VOIDBORN.get().create(sl);
        };
        if (mob == null) return null;
        mob.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, sl.getRandom().nextFloat() * 360.0F, 0.0F);
        mob.finalizeSpawn(sl, sl.getCurrentDifficultyAt(pos), MobSpawnType.EVENT, null);
        if (mob instanceof VoidbornLeechEntity leech) {
            if (kind == Spawn.LEECH_B) leech.applyRankBTraits();
            else leech.applyRankCTraits();
            leech.updateNameAndThreatTitle();
            if (kind == Spawn.LEECH_WEAK) {
                // Sanguijuela menor para rangos bajos: misma criatura, mucho menos peligrosa
                scale(leech, Attributes.MAX_HEALTH, 0.45D);
                scale(leech, Attributes.ATTACK_DAMAGE, 0.5D);
                scale(leech, Attributes.ARMOR, 0.5D);
            }
        } else if (mob instanceof VoidbornEntity vb) {
            if (kind == Spawn.VOIDBORN_A) vb.applyRankATraits();
            else vb.applyRankBTraits();
            vb.updateNameAndThreatTitle();
        }
        mob.setHealth(mob.getMaxHealth());
        return mob;
    }

    private static void scale(LivingEntity e, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attr,
                              double factor) {
        AttributeInstance inst = e.getAttribute(attr);
        if (inst != null) inst.setBaseValue(inst.getBaseValue() * factor);
    }

    @Nullable
    private static BlockPos findGround(ServerLevel sl, BlockPos c, double minR, double maxR) {
        RandomSource r = sl.getRandom();
        for (int attempt = 0; attempt < 24; attempt++) {
            double a = r.nextDouble() * Math.PI * 2.0D;
            double d = minR + r.nextDouble() * (maxR - minR);
            int x = c.getX() + (int) Math.round(Math.cos(a) * d);
            int z = c.getZ() + (int) Math.round(Math.sin(a) * d);
            if (!sl.hasChunk(x >> 4, z >> 4)) continue;
            int y = sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (Math.abs(y - c.getY()) > 6) continue;
            BlockPos feet = new BlockPos(x, y, z);
            BlockPos ground = feet.below();
            BlockState gs = sl.getBlockState(ground);
            if (gs.getFluidState().isEmpty() && gs.isFaceSturdy(sl, ground, Direction.UP)
                    && sl.getBlockState(feet).getCollisionShape(sl, feet).isEmpty()
                    && sl.getBlockState(feet.above()).getCollisionShape(sl, feet.above()).isEmpty()) {
                return feet;
            }
        }
        return null;
    }

    // =====================================================================
    // Botín: Polvo del Vacío
    // =====================================================================

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        if (resolvePlayer(source.getEntity()) == null) return;
        int looting = 0;
        if (source.getEntity() instanceof LivingEntity killer) {
            looting = EnchantmentHelper.getEnchantmentLevel(
                    level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.LOOTING), killer);
        }
        int count = 1 + this.random.nextInt(3) + (looting > 0 ? this.random.nextInt(looting + 1) : 0);
        this.spawnAtLocation(new ItemStack(ModItems.VOID_DUST.get(), count));
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("HasSummoned", hasSummoned);
        tag.putInt("SummonCooldown", summonCooldown);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.hasSummoned = tag.getBoolean("HasSummoned");
        this.summonCooldown = tag.getInt("SummonCooldown");
    }

    @Override
    public ThreatLevel getThreatRank() {
        return ThreatLevel.F;
    }
}
