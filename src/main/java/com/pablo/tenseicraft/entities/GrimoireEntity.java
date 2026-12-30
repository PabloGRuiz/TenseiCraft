package com.pablo.tenseicraft.entities;

import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.magic.GrimoireElementHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.Optional;
import java.util.UUID;

/**
 * Entidad visual y de acompañamiento del Grimorio Personal invocado (Tecla [X]).
 * Orbita y flota abierto junto al portador mientras esté invocado, emitiendo partículas de su Elemento Espiritual.
 */
public class GrimoireEntity extends Entity {

    private static final EntityDataAccessor<Optional<UUID>> DATA_OWNER_UUID =
            SynchedEntityData.defineId(GrimoireEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<String> DATA_ELEMENT_ID =
            SynchedEntityData.defineId(GrimoireEntity.class, EntityDataSerializers.STRING);
    /** Grimorio sin hechizos del camino Antimagia (el renderer usa una textura negra y desgastada). */
    private static final EntityDataAccessor<Boolean> DATA_ANTIMAGIC =
            SynchedEntityData.defineId(GrimoireEntity.class, EntityDataSerializers.BOOLEAN);
    /** Camino del grimorio especial (Tomper / Rana): el renderer dibuja ese libro en vez del de la Corte. */
    private static final EntityDataAccessor<String> DATA_SPECIAL_PATH =
            SynchedEntityData.defineId(GrimoireEntity.class, EntityDataSerializers.STRING);

    public GrimoireEntity(EntityType<?> entityType, Level level) {
        super(entityType, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    public GrimoireEntity(Level level, Player owner, SpiritualSwordItem.BladeElement element) {
        this(level, (LivingEntity) owner, element);
    }

    public GrimoireEntity(Level level, LivingEntity owner, SpiritualSwordItem.BladeElement element) {
        this(ModEntities.GRIMOIRE.get(), level);
        this.setOwnerUUID(owner.getUUID());
        this.setElementId(element != null ? element.getId() : "");
        if (owner instanceof Player player) {
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            this.setAntiMagic(data != null && data.isAntiMagicMage());
            this.setSpecialPath(data != null && !data.isAntiMagicMage() ? data.getSpecialGrimoirePath() : "");
        }
        double[] anchor = computeTargetAnchor(owner);
        this.moveTo(anchor[0], anchor[1], anchor[2], owner.getYRot(), 0.0F);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_OWNER_UUID, Optional.empty());
        builder.define(DATA_ELEMENT_ID, "");
        builder.define(DATA_ANTIMAGIC, false);
        builder.define(DATA_SPECIAL_PATH, "");
    }

    public String getSpecialPath() {
        return this.entityData.get(DATA_SPECIAL_PATH);
    }

    public void setSpecialPath(String path) {
        this.entityData.set(DATA_SPECIAL_PATH, path != null ? path : "");
    }

    public boolean isAntiMagic() {
        return this.entityData.get(DATA_ANTIMAGIC);
    }

    public void setAntiMagic(boolean antiMagic) {
        this.entityData.set(DATA_ANTIMAGIC, antiMagic);
    }

    public UUID getOwnerUUID() {
        return this.entityData.get(DATA_OWNER_UUID).orElse(null);
    }

    public void setOwnerUUID(UUID uuid) {
        this.entityData.set(DATA_OWNER_UUID, Optional.ofNullable(uuid));
    }

    public String getElementId() {
        return this.entityData.get(DATA_ELEMENT_ID);
    }

    public void setElementId(String elementId) {
        this.entityData.set(DATA_ELEMENT_ID, elementId != null ? elementId : "");
    }

    private double[] computeTargetAnchor(LivingEntity owner) {
        double yawRad = Math.toRadians(owner.getYRot());
        // Lado derecho-trasero del portador (como los grimorios flotantes en combate de Black Clover)
        double rightX = -Math.cos(yawRad);
        double rightZ = -Math.sin(yawRad);
        double backX = Math.sin(yawRad);
        double backZ = -Math.cos(yawRad);

        double tx = owner.getX() + rightX * 0.92 + backX * 0.55;
        double ty = owner.getY() + 1.32 + Math.sin((this.tickCount + owner.tickCount) * 0.08) * 0.08;
        double tz = owner.getZ() + rightZ * 0.92 + backZ * 0.55;
        return new double[]{tx, ty, tz};
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            return;
        }

        UUID ownerUuid = getOwnerUUID();
        if (ownerUuid == null || !(this.level() instanceof ServerLevel serverLevel)) {
            this.discard();
            return;
        }

        Entity owner = serverLevel.getEntity(ownerUuid);
        if (owner instanceof ServerPlayer serverPlayer) {
            if (!serverPlayer.isAlive() || serverPlayer.isSpectator()) {
                this.discard();
                return;
            }
            PlayerRpgData data = serverPlayer.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data == null || !data.hasPersonalGrimoire() || !data.isGrimoireSummoned()) {
                this.discard();
                return;
            }
            double[] target = computeTargetAnchor(serverPlayer);
            double nx = Mth.lerp(0.35, this.getX(), target[0]);
            double ny = Mth.lerp(0.35, this.getY(), target[1]);
            double nz = Mth.lerp(0.35, this.getZ(), target[2]);
            float nextYaw = Mth.rotLerp(0.25F, this.getYRot(), serverPlayer.getYRot());
            this.setPos(nx, ny, nz);
            this.setYRot(nextYaw);
            this.yRotO = this.getYRot();

            SpiritualSwordItem.BladeElement resolved = GrimoireElementHelper.resolvePlayerElement(serverPlayer, data);
            if (!resolved.getId().equals(getElementId())) {
                setElementId(resolved.getId());
            }
            String special = data.isAntiMagicMage() ? "" : data.getSpecialGrimoirePath();
            if (!special.equals(getSpecialPath())) {
                setSpecialPath(special);
            }
            return;
        }

        if (owner instanceof LivingEntity living && living.isAlive()
                && owner instanceof GrimoireBearer bearer && bearer.isGrimoireFloatingActive()) {
            double[] target = computeTargetAnchor(living);
            double nx = Mth.lerp(0.35, this.getX(), target[0]);
            double ny = Mth.lerp(0.35, this.getY(), target[1]);
            double nz = Mth.lerp(0.35, this.getZ(), target[2]);
            float nextYaw = Mth.rotLerp(0.25F, this.getYRot(), living.getYRot());
            this.setPos(nx, ny, nz);
            this.setYRot(nextYaw);
            this.yRotO = this.getYRot();

            SpiritualSwordItem.BladeElement resolved = bearer.getGrimoireElement();
            if (resolved != null && !resolved.getId().equals(getElementId())) {
                setElementId(resolved.getId());
            }
            return;
        }

        this.discard();
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isInvulnerable() {
        return true;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("Owner")) {
            setOwnerUUID(tag.getUUID("Owner"));
        }
        if (tag.contains("ElementId")) {
            setElementId(tag.getString("ElementId"));
        }
        setAntiMagic(tag.getBoolean("AntiMagic"));
        setSpecialPath(tag.getString("SpecialPath"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        UUID ownerUuid = getOwnerUUID();
        if (ownerUuid != null) {
            tag.putUUID("Owner", ownerUuid);
        }
        tag.putString("ElementId", getElementId());
        tag.putBoolean("AntiMagic", isAntiMagic());
        tag.putString("SpecialPath", getSpecialPath());
    }
}
