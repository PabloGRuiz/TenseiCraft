package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record NameSpiritualSwordPayload(String swordName) implements CustomPacketPayload {

    public static final Type<NameSpiritualSwordPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "name_spiritual_sword"));

    public static final StreamCodec<RegistryFriendlyByteBuf, NameSpiritualSwordPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8,
                    NameSpiritualSwordPayload::swordName,
                    NameSpiritualSwordPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(NameSpiritualSwordPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (payload.swordName() == null) {
                return;
            }
            String cleanName = payload.swordName().trim();
            if (cleanName.isEmpty()) {
                return;
            }
            if (cleanName.length() > 28) {
                cleanName = cleanName.substring(0, 28).trim();
            }

            ItemStack sword = findReadyToNameSword(player);
            if (sword.isEmpty()) {
                player.displayClientMessage(
                        Component.translatable("tenseicraft.spiritual_sword.name_cmd.no_sword").withStyle(ChatFormatting.RED),
                        true
                );
                return;
            }

            PlayerRpgData rpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
            rpg.setSwordNameSpoken(true);
            ModNetworking.syncToPlayer(player);
            SpiritualSwordItem.setReadyToName(sword, false);
            if (rpg.hasPrimordialDestiny()) {
                refuseName(player, sword, cleanName);
                return;
            }

            sword.set(DataComponents.CUSTOM_NAME, Component.literal(cleanName).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
            SpiritualSwordItem.bindSoulVassal(sword, player);

            ServerLevel sl = player.serverLevel();
            sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1.1F, 1.2F);
            sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.1F, 1.0F);
            sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.9F, 1.4F);
            sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING,
                    player.getX(), player.getY() + 1.0, player.getZ(), 45, 0.5, 0.8, 0.5, 0.15);
            sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                    player.getX(), player.getY() + 1.0, player.getZ(), 35, 0.45, 0.7, 0.45, 0.08);

            Component swordHover = sword.getHoverName();
            player.sendSystemMessage(Component.translatable("tenseicraft.spiritual_sword.named.header"));
            player.sendSystemMessage(Component.translatable("tenseicraft.spiritual_sword.named.bond_forged", swordHover));
            player.sendSystemMessage(Component.translatable("tenseicraft.spiritual_sword.named.press_z_hint"));
            player.displayClientMessage(
                    Component.translatable("tenseicraft.spiritual_sword.named.actionbar", swordHover),
                    true
            );
        });
    }

    /** Destino Primordial: la hoja queda ligada, pero no acepta ningún nombre. */
    private static void refuseName(ServerPlayer player, ItemStack sword, String spokenName) {
        SpiritualSwordItem.bindSoulVassal(sword, player);
        ServerLevel sl = player.serverLevel();
        sl.playSound(null, player.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.0F, 0.7F);
        sl.playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.8F, 0.8F);
        sl.sendParticles(ParticleTypes.SMOKE, player.getX(), player.getY() + 1.0, player.getZ(), 40, 0.45, 0.7, 0.45, 0.05);
        player.sendSystemMessage(Component.translatable("tenseicraft.spiritual_sword.voice.header"));
        player.sendSystemMessage(Component.translatable("tenseicraft.spiritual_sword.refused.line1", spokenName));
        player.sendSystemMessage(Component.translatable("tenseicraft.spiritual_sword.refused.line2"));
        player.sendSystemMessage(Component.translatable("tenseicraft.spiritual_sword.refused.hint"));
    }

    private static ItemStack findReadyToNameSword(ServerPlayer player) {
        ItemStack main = player.getMainHandItem();
        if (isReadyUnboundSword(main)) return main;
        ItemStack off = player.getOffhandItem();
        if (isReadyUnboundSword(off)) return off;
        for (ItemStack invStack : player.getInventory().items) {
            if (isReadyUnboundSword(invStack)) {
                return invStack;
            }
        }
        return ItemStack.EMPTY;
    }

    private static boolean isReadyUnboundSword(ItemStack stack) {
        return !stack.isEmpty()
                && stack.getItem() instanceof SpiritualSwordItem
                && !SpiritualSwordItem.isSoulBound(stack)
                && SpiritualSwordItem.isReadyToName(stack);
    }
}
