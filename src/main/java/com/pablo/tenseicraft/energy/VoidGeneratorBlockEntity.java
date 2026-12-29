package com.pablo.tenseicraft.energy;

import com.pablo.tenseicraft.blocks.VoidEnergyGeneratorBlock;
import com.pablo.tenseicraft.init.ModBlockEntities;
import com.pablo.tenseicraft.items.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * Generador de Energía del Vacío: quema un combustible y emite EV/s a la red mientras dura.
 * <ul>
 *   <li>Esencia Arcana (Iron's): 1 EV/s durante 60 s</li>
 *   <li>Polvo del Vacío: 5 EV/s durante 90 s</li>
 *   <li>Acero del Vacío en bruto: 20 EV/s durante 180 s</li>
 * </ul>
 * Echar más del mismo combustible alarga la quema (hasta {@link #MAX_STACKED_FUEL} cargas); para cambiar de
 * combustible hay que esperar a que se apague.
 */
public class VoidGeneratorBlockEntity extends BlockEntity {

    public static final int MAX_STACKED_FUEL = 8;
    private static final ResourceLocation ARCANE_ESSENCE_ID = ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "arcane_essence");

    public record Fuel(double evPerSec, int burnTicks) {
    }

    private double currentEvPerSec = 0.0;
    private int remainingBurnTicks = 0;
    private boolean registered = false;
    /** Tick del último rechazo con aviso propio: el estado que se pide justo después no lo tapa. */
    private long rejectTick = Long.MIN_VALUE;
    /** Tick del mundo en el último guardado; al volver a cargarse, quema lo que habría quemado mientras tanto. */
    private long pendingOfflineSince = -1L;

    public VoidGeneratorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.VOID_GENERATOR_BE.get(), pos, state);
    }

    @Nullable
    public static Fuel fuelFor(ItemStack stack) {
        if (stack.isEmpty()) return null;
        Item item = stack.getItem();
        if (item == ModItems.VOID_DUST.get()) return new Fuel(5.0, 1800);
        if (item == ModItems.RAW_VOIDSTEEL.get()) return new Fuel(20.0, 3600);
        Item essence = BuiltInRegistries.ITEM.get(ARCANE_ESSENCE_ID);
        if (essence != Items.AIR && item == essence) return new Fuel(1.0, 1200);
        return null;
    }

    // ------------------------------------------------------------------ Tick

    public static void serverTick(Level level, BlockPos pos, BlockState state, VoidGeneratorBlockEntity be) {
        if (!(level instanceof ServerLevel sl)) return;
        if (be.pendingOfflineSince >= 0L) {
            // Farmeo a distancia: el combustible sigue quemándose aunque el chunk estuviera descargado
            long elapsed = sl.getGameTime() - be.pendingOfflineSince;
            be.pendingOfflineSince = -1L;
            if (elapsed > 0L && be.remainingBurnTicks > 0) {
                be.remainingBurnTicks = (int) Math.max(1L, be.remainingBurnTicks - elapsed);
                be.setChanged();
            }
        }
        if (!be.registered) {
            be.registered = true;
            VoidEnergyNetwork.registerGenerator(sl, pos);
        }
        if (be.remainingBurnTicks > 0) {
            be.remainingBurnTicks--;
            if (be.remainingBurnTicks <= 0) {
                be.remainingBurnTicks = 0;
                be.currentEvPerSec = 0.0;
                be.setLit(false);
                be.syncAndSave();
                VoidEnergyNetwork.markDirty(sl);
                sl.playSound(null, pos, SoundEvents.BEACON_DEACTIVATE, SoundSource.BLOCKS, 0.5F, 1.4F);
            } else if (be.remainingBurnTicks % 20 == 0) {
                be.setChanged();
            }
        } else if (state.hasProperty(VoidEnergyGeneratorBlock.LIT) && state.getValue(VoidEnergyGeneratorBlock.LIT)) {
            // Estado inconsistente (p. ej. bloque recién colocado o cargado sin combustible)
            be.setLit(false);
        }
    }

    @Override
    public void setRemoved() {
        if (level instanceof ServerLevel sl) VoidEnergyNetwork.unregisterGenerator(sl, worldPosition);
        registered = false;
        super.setRemoved();
    }

    // ------------------------------------------------------------------ Combustible

    /** Echa una unidad del combustible en la mano. Devuelve true si se aceptó (y lo consume salvo en creativo). */
    public boolean tryInsertFuel(ServerPlayer player, ItemStack stack) {
        Fuel fuel = fuelFor(stack);
        if (fuel == null) {
            // No es combustible: quien llama muestra el estado del generador
            return false;
        }
        if (remainingBurnTicks > 0 && Math.abs(currentEvPerSec - fuel.evPerSec()) > 1.0E-6) {
            reject(player, "tenseicraft.void_energy.generator.other_fuel");
            return false;
        }
        if (remainingBurnTicks + fuel.burnTicks() > fuel.burnTicks() * MAX_STACKED_FUEL) {
            reject(player, "tenseicraft.void_energy.generator.full");
            return false;
        }
        boolean wasOff = remainingBurnTicks <= 0;
        currentEvPerSec = fuel.evPerSec();
        remainingBurnTicks += fuel.burnTicks();
        if (!player.getAbilities().instabuild) stack.shrink(1);
        setLit(true);
        syncAndSave();
        if (level instanceof ServerLevel sl) {
            if (wasOff) VoidEnergyNetwork.markDirty(sl);
            sl.playSound(null, worldPosition, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.BLOCKS, 0.6F, 1.3F);
        }
        sendStatusTo(player);
        return true;
    }

    private void reject(ServerPlayer player, String key) {
        player.displayClientMessage(Component.translatable(key), true);
        if (level != null) rejectTick = level.getGameTime();
    }

    public double getCurrentEvPerSec() {
        return remainingBurnTicks > 0 ? currentEvPerSec : 0.0;
    }

    public int getRemainingBurnTicks() {
        return remainingBurnTicks;
    }

    /** Estado en la barra de acción: EV/s y tiempo restante, o apagado. */
    public void sendStatusTo(ServerPlayer player) {
        if (level != null && level.getGameTime() == rejectTick) return;
        if (remainingBurnTicks <= 0) {
            player.displayClientMessage(Component.translatable("tenseicraft.void_energy.generator.status_off"), true);
            return;
        }
        int secs = (remainingBurnTicks + 19) / 20;
        String time = String.format(Locale.ROOT, "%d:%02d", secs / 60, secs % 60);
        player.displayClientMessage(Component.translatable("tenseicraft.void_energy.generator.status_on",
                Component.literal(formatEv(currentEvPerSec)).withStyle(ChatFormatting.LIGHT_PURPLE),
                Component.literal(time).withStyle(ChatFormatting.WHITE)), true);
    }

    public static String formatEv(double ev) {
        return String.format(Locale.ROOT, "%.1f", ev);
    }

    private void setLit(boolean lit) {
        if (level == null) return;
        BlockState state = getBlockState();
        if (state.hasProperty(VoidEnergyGeneratorBlock.LIT) && state.getValue(VoidEnergyGeneratorBlock.LIT) != lit) {
            level.setBlock(worldPosition, state.setValue(VoidEnergyGeneratorBlock.LIT, lit), Block.UPDATE_ALL);
        }
    }

    private void syncAndSave() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    // ------------------------------------------------------------------ NBT y sincronización

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("EvPerSec", currentEvPerSec);
        tag.putInt("BurnTicks", remainingBurnTicks);
        if (level != null && !level.isClientSide()) tag.putLong("SavedAt", level.getGameTime());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        currentEvPerSec = tag.getDouble("EvPerSec");
        remainingBurnTicks = Math.max(0, tag.getInt("BurnTicks"));
        if (tag.contains("SavedAt") && pendingOfflineSince < 0L) pendingOfflineSince = tag.getLong("SavedAt");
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
