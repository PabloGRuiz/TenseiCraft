package com.pablo.tenseicraft.gate;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.joml.Vector3f;

/**
 * Portal visible de una mazmorra. En el mundo es la entrada; dentro de la instancia, la salida.
 * El estado real vive en {@link GateManager}: si el gestor no conoce el portal (p. ej. tras un reinicio), se cierra solo.
 */
public class GateEntity extends Entity {

    private static final EntityDataAccessor<Integer> RANK = SynchedEntityData.defineId(GateEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> RED = SynchedEntityData.defineId(GateEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> EXIT = SynchedEntityData.defineId(GateEntity.class, EntityDataSerializers.BOOLEAN);

    private String gateId = "";

    public GateEntity(EntityType<? extends GateEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(RANK, 0);
        builder.define(RED, false);
        builder.define(EXIT, false);
    }

    public void setup(String gateId, int rank, boolean red, boolean exit) {
        this.gateId = gateId;
        this.entityData.set(RANK, rank);
        this.entityData.set(RED, red);
        this.entityData.set(EXIT, exit);
    }

    public String getGateId() {
        return gateId;
    }

    public int getRankIndex() {
        return this.entityData.get(RANK);
    }

    public boolean isRed() {
        return this.entityData.get(RED);
    }

    public boolean isExit() {
        return this.entityData.get(EXIT);
    }

    /** Color RGB del portal según su rango (rojo si es un Portal Rojo; dorado si es una salida). */
    public int getColor() {
        if (isExit()) return 0xFFD54F;
        return GateManager.rankColor(getRankIndex(), isRed());
    }

    @Override
    public void tick() {
        super.tick();
        Level level = level();
        if (level.isClientSide()) {
            if (this.tickCount % 2 == 0) {
                int c = getColor();
                Vector3f rgb = new Vector3f(((c >> 16) & 0xFF) / 255.0F, ((c >> 8) & 0xFF) / 255.0F, (c & 0xFF) / 255.0F);
                double a = this.random.nextDouble() * Math.PI * 2;
                double yaw = Math.toRadians(-getYRot());
                double r = 1.45;
                double lx = Math.cos(a) * r;
                double ly = Math.sin(a) * r;
                double px = getX() + lx * Math.cos(yaw);
                double pz = getZ() + lx * Math.sin(yaw);
                level.addParticle(new DustParticleOptions(rgb, 1.4F), px, getY() + 1.6 + ly, pz, 0, 0.02, 0);
                if (this.random.nextInt(4) == 0) {
                    level.addParticle(ParticleTypes.PORTAL, getX(), getY() + 1.6, getZ(),
                            (this.random.nextDouble() - 0.5) * 2, (this.random.nextDouble() - 0.5) * 2, (this.random.nextDouble() - 0.5) * 2);
                }
            }
            return;
        }
        if (this.tickCount % 40 == 0 && level instanceof ServerLevel sl && !GateManager.isAlive(this)) {
            GateManager.collapseFx(sl, position());
            discard();
        }
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp) {
            GateManager.onGateUse(sp, this);
        }
        return InteractionResult.sidedSuccess(level().isClientSide());
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 160 * 160;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.gateId = tag.getString("GateId");
        this.entityData.set(RANK, tag.getInt("Rank"));
        this.entityData.set(RED, tag.getBoolean("Red"));
        this.entityData.set(EXIT, tag.getBoolean("Exit"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putString("GateId", gateId);
        tag.putInt("Rank", getRankIndex());
        tag.putBoolean("Red", isRed());
        tag.putBoolean("Exit", isExit());
    }
}
