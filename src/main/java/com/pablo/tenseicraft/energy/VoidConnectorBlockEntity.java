package com.pablo.tenseicraft.energy;

import com.pablo.tenseicraft.init.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;

/**
 * Conector del Vacío: se enlaza con otro conector a {@link #MAX_LINK_DISTANCE} bloques o menos y la energía salta
 * entre ambos sin cable (perdiendo el 50%). Cada conector admite un solo enlace.
 * Clic en un conector y luego en otro: enlaza. Agachado + clic: desenlaza.
 */
public class VoidConnectorBlockEntity extends BlockEntity {

    public static final int MAX_LINK_DISTANCE = 12;
    private static final String PENDING_KEY = "TenseiVoidLinkStart";

    @Nullable
    private BlockPos linkedPos;

    public VoidConnectorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.VOID_CONNECTOR_BE.get(), pos, state);
    }

    @Nullable
    public BlockPos getLinkedPos() {
        return linkedPos;
    }

    public void setLinkedPos(@Nullable BlockPos pos) {
        this.linkedPos = pos == null ? null : pos.immutable();
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            if (level instanceof ServerLevel sl) VoidEnergyNetwork.markDirty(sl);
        }
    }

    @Override
    public void setRemoved() {
        // Al quitar el bloque, el otro extremo queda libre
        if (level instanceof ServerLevel sl && linkedPos != null && sl.isLoaded(linkedPos)
                && !sl.getBlockState(worldPosition).is(getBlockState().getBlock())
                && sl.getBlockEntity(linkedPos) instanceof VoidConnectorBlockEntity other
                && worldPosition.equals(other.linkedPos)) {
            other.setLinkedPos(null);
        }
        super.setRemoved();
    }

    // ------------------------------------------------------------------ Interacción

    public static void onPlayerInteract(ServerPlayer player, ServerLevel level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof VoidConnectorBlockEntity self)) return;

        if (player.isShiftKeyDown()) {
            player.getPersistentData().remove(PENDING_KEY);
            if (self.linkedPos == null) {
                player.displayClientMessage(Component.translatable("tenseicraft.void_energy.connector.not_linked"), true);
                return;
            }
            unlinkPartner(level, self);
            self.setLinkedPos(null);
            player.displayClientMessage(Component.translatable("tenseicraft.void_energy.connector.unlinked"), true);
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.BLOCKS, 0.7F, 0.8F);
            return;
        }

        CompoundTag pending = player.getPersistentData().getCompound(PENDING_KEY);
        BlockPos first = null;
        if (pending.contains("Pos") && level.dimension().location().toString().equals(pending.getString("Dim"))) {
            first = BlockPos.of(pending.getLong("Pos"));
        }

        // Primer conector (o se volvió a tocar el mismo, o el anterior ya no existe)
        if (first == null || first.equals(pos) || !(level.getBlockEntity(first) instanceof VoidConnectorBlockEntity other)) {
            CompoundTag tag = new CompoundTag();
            tag.putLong("Pos", pos.asLong());
            tag.putString("Dim", level.dimension().location().toString());
            player.getPersistentData().put(PENDING_KEY, tag);
            player.displayClientMessage(Component.translatable("tenseicraft.void_energy.connector.first",
                    MAX_LINK_DISTANCE), true);
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.8F, 1.2F);
            return;
        }

        if (first.distSqr(pos) > (double) MAX_LINK_DISTANCE * MAX_LINK_DISTANCE) {
            // Demasiado lejos: este pasa a ser el nuevo primer conector
            CompoundTag tag = new CompoundTag();
            tag.putLong("Pos", pos.asLong());
            tag.putString("Dim", level.dimension().location().toString());
            player.getPersistentData().put(PENDING_KEY, tag);
            player.displayClientMessage(Component.translatable("tenseicraft.void_energy.connector.too_far",
                    MAX_LINK_DISTANCE), true);
            return;
        }

        // Un solo enlace por conector: se sueltan los anteriores
        unlinkPartner(level, self);
        unlinkPartner(level, other);
        self.setLinkedPos(first);
        other.setLinkedPos(pos);
        player.getPersistentData().remove(PENDING_KEY);
        VoidEnergyNetwork.markDirty(level);
        player.displayClientMessage(Component.translatable("tenseicraft.void_energy.connector.linked",
                String.format(java.util.Locale.ROOT, "%.1f", Math.sqrt(first.distSqr(pos)))), true);
        level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1.0F, 1.0F);
    }

    private static void unlinkPartner(ServerLevel level, VoidConnectorBlockEntity be) {
        BlockPos old = be.linkedPos;
        if (old == null || !level.isLoaded(old)) return;
        if (level.getBlockEntity(old) instanceof VoidConnectorBlockEntity partner && be.worldPosition.equals(partner.linkedPos)) {
            partner.setLinkedPos(null);
        }
    }

    // ------------------------------------------------------------------ NBT y sincronización

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (linkedPos != null) tag.putLong("Linked", linkedPos.asLong());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        linkedPos = tag.contains("Linked") ? BlockPos.of(tag.getLong("Linked")) : null;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
