package com.pablo.tenseicraft.energy;

import com.pablo.tenseicraft.init.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;

/** Generador Básico de Madera: recuerda qué tronco produce (la muestra que le dio el jugador). */
public class BasicWoodGeneratorBlockEntity extends BlockEntity {

    @Nullable
    private Item sampleLog;

    public BasicWoodGeneratorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.BASIC_WOOD_GENERATOR_BE.get(), pos, state);
    }

    /** El tronco que produce: la muestra guardada, o roble si todavía no tiene. */
    public Item getSampleLog() {
        return sampleLog != null ? sampleLog : Items.OAK_LOG;
    }

    public boolean hasSampleLog() {
        return sampleLog != null;
    }

    /** Acepta cualquier tronco (#minecraft:logs); lo guarda y lo sincroniza con el cliente. */
    public boolean setSampleLog(Item logItem) {
        if (logItem == null || !new ItemStack(logItem).is(ItemTags.LOGS)) return false;
        if (logItem == sampleLog) return true;
        sampleLog = logItem;
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (sampleLog != null) tag.putString("SampleLog", BuiltInRegistries.ITEM.getKey(sampleLog).toString());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        sampleLog = null;
        if (tag.contains("SampleLog")) {
            ResourceLocation id = ResourceLocation.tryParse(tag.getString("SampleLog"));
            if (id != null && BuiltInRegistries.ITEM.containsKey(id)) {
                Item item = BuiltInRegistries.ITEM.get(id);
                if (new ItemStack(item).is(ItemTags.LOGS)) sampleLog = item;
            }
        }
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
