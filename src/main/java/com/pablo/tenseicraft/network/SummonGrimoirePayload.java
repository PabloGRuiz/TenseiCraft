package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.entities.GrimoireEntity;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.magic.GrimoireElementHelper;
import io.redspace.ironsspellbooks.api.util.Utils;
import io.redspace.ironsspellbooks.network.EquipmentChangedPacket;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

/**
 * Paquete C->S para invocar o guardar el Grimorio Personal (Tecla [X], estilo Black Clover).
 */
public record SummonGrimoirePayload() implements CustomPacketPayload {

    public static final Type<SummonGrimoirePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "summon_grimoire"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SummonGrimoirePayload> STREAM_CODEC =
            StreamCodec.unit(new SummonGrimoirePayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(SummonGrimoirePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            ServerLevel level = player.serverLevel();
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data == null) return;

            com.pablo.tenseicraft.magic.SpecialGrimoireHelper.getChosenPath(player); // migra datos antiguos
            if (!data.hasPersonalGrimoire()) {
                player.displayClientMessage(Component.translatable("tenseicraft.grimoire.not_owned"), true);
                player.playNotifySound(SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 1.0F, 1.0F);
                return;
            }

            // Antimagia: agachado + [X] pasa a la siguiente espada del grimorio en vez de guardarlo
            if (data.isGrimoireSummoned() && player.isShiftKeyDown()
                    && com.pablo.tenseicraft.magic.AntiMagic.cycleBlade(player)) {
                return;
            }

            if (data.isGrimoireSummoned()) {
                // Guardar Grimorio
                data.setGrimoireSummoned(false);
                discardPlayerGrimoires(level, player);
                if (data.isAntiMagicMage()) {
                    com.pablo.tenseicraft.magic.AntiMagic.removeSwords(player);
                }
                Utils.setPlayerSpellbookStack(player, ItemStack.EMPTY);
                ModNetworking.syncToPlayer(player);
                PacketDistributor.sendToPlayer(player, new EquipmentChangedPacket());

                level.playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0F, 0.85F);
                level.sendParticles(ParticleTypes.ENCHANT, player.getX(), player.getY() + 1.2, player.getZ(), 18, 0.4, 0.5, 0.4, 0.08);
                player.displayClientMessage(Component.translatable("tenseicraft.grimoire.dismissed"), true);
            } else {
                summon(player, level, data);
            }
        });
    }

    /** Invoca el grimorio del jugador (también lo usa la cinemática del despertar antimagia). */
    public static void summon(ServerPlayer player) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || !data.hasPersonalGrimoire() || data.isGrimoireSummoned()) return;
        summon(player, player.serverLevel(), data);
    }

    private static void summon(ServerPlayer player, ServerLevel level, PlayerRpgData data) {
        // Invocar Grimorio
        data.setGrimoireSummoned(true);
        discardPlayerGrimoires(level, player);

        SpiritualSwordItem.BladeElement element = GrimoireElementHelper.ensurePlayerElement(player, data);
        ItemStack grimoireStack = GrimoireElementHelper.buildGrimoireStack(player, data);

        // Limpiar posibles duplicados sueltos en el inventario del jugador
        removeStrayGrimoires(player);

        Utils.setPlayerSpellbookStack(player, grimoireStack);

        GrimoireEntity grimoireEntity = new GrimoireEntity(level, player, element);
        level.addFreshEntity(grimoireEntity);

        ModNetworking.syncToPlayer(player);
        PacketDistributor.sendToPlayer(player, new EquipmentChangedPacket());

        if (data.isAntiMagicMage()) {
            // Grimorio sin magia: de sus páginas emerge la última espada elegida
            com.pablo.tenseicraft.magic.AntiMagic.ensureBlade(player);
            level.playSound(null, player.blockPosition(), SoundEvents.WITHER_SKELETON_AMBIENT, SoundSource.PLAYERS, 1.0F, 0.6F);
            level.playSound(null, player.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.6F, 0.5F);
            com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendSpellNullify(level,
                    player.getX(), player.getY() + 1.0, player.getZ(), 1.4F, 18);
            player.displayClientMessage(Component.translatable("tenseicraft.grimoire.summoned_antimagic"), true);
            return;
        }

        level.playSound(null, player.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1.0F, 1.35F);
        level.playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.2F, 1.2F);
        GrimoireElementHelper.spawnElementParticles(level, grimoireEntity.getX(), grimoireEntity.getY() + 0.3, grimoireEntity.getZ(), element);
        player.displayClientMessage(
                Component.translatable("tenseicraft.grimoire.summoned",
                        Component.translatable(element.getTranslationKey()).withStyle(element.getColor())),
                true
        );
    }

    public static void discardPlayerGrimoires(ServerLevel level, ServerPlayer player) {
        List<GrimoireEntity> existing = level.getEntitiesOfClass(
                GrimoireEntity.class,
                player.getBoundingBox().inflate(64.0),
                g -> player.getUUID().equals(g.getOwnerUUID())
        );
        for (GrimoireEntity g : existing) {
            level.sendParticles(ParticleTypes.POOF, g.getX(), g.getY() + 0.2, g.getZ(), 8, 0.15, 0.15, 0.15, 0.03);
            g.discard();
        }
    }

    public static void removeStrayGrimoires(ServerPlayer player) {
        for (int i = 0; i < player.getInventory().items.size(); i++) {
            ItemStack st = player.getInventory().items.get(i);
            if (GrimoireElementHelper.isPersonalGrimoireStack(st)) {
                player.getInventory().items.set(i, ItemStack.EMPTY);
            }
        }
        if (GrimoireElementHelper.isPersonalGrimoireStack(player.getOffhandItem())) {
            player.getInventory().offhand.set(0, ItemStack.EMPTY);
        }
    }
}
