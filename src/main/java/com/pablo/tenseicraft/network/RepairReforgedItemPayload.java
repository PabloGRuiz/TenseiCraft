package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.economy.TencEconomyHelper;
import com.pablo.tenseicraft.entities.MeguNpcEntity;
import com.pablo.tenseicraft.init.ModBlocks;
import com.pablo.tenseicraft.items.WantedPosterItem;
import com.pablo.tenseicraft.reforge.ReforgeManager;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** C2S: repara por completo un ítem desgastado con Megu o el Yunque Mágico, pagando en Tencs. */
public record RepairReforgedItemPayload(
        int inventorySlot,
        boolean isMagicAnvil,
        int meguEntityId,
        BlockPos anvilPos
) implements CustomPacketPayload {

    public static final Type<RepairReforgedItemPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "repair_reforged_item"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RepairReforgedItemPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, RepairReforgedItemPayload::inventorySlot,
                    ByteBufCodecs.BOOL, RepairReforgedItemPayload::isMagicAnvil,
                    ByteBufCodecs.VAR_INT, RepairReforgedItemPayload::meguEntityId,
                    BlockPos.STREAM_CODEC, RepairReforgedItemPayload::anvilPos,
                    RepairReforgedItemPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(RepairReforgedItemPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player) || !player.isAlive()) return;

            // 1. Proximidad a Megu o al Yunque Mágico
            if (payload.isMagicAnvil()) {
                BlockPos pos = payload.anvilPos();
                if (player.distanceToSqr(Vec3.atCenterOf(pos)) > 64.0D
                        || !player.level().getBlockState(pos).is(ModBlocks.MAGIC_ANVIL.get())) {
                    return;
                }
            } else if (!(player.serverLevel().getEntity(payload.meguEntityId()) instanceof MeguNpcEntity megu)
                    || megu.distanceToSqr(player) > 64.0D) {
                return;
            }

            // 2. Ítem desgastado
            int slot = payload.inventorySlot();
            if (slot < 0 || slot >= player.getInventory().items.size()) return;
            ItemStack stack = player.getInventory().items.get(slot);
            if (!ReforgeManager.canRepair(stack)) return;

            // 3. Cobro (más allá de A también consume Gemas de Alma Radiantes)
            long cost = ReforgeManager.getRepairTencCost(stack);
            int gems = player.isCreative() ? 0 : ReforgeManager.getRepairGemCost(stack);
            if (gems > 0 && countGems(player) < gems) {
                player.sendSystemMessage(Component.translatable("tenseicraft.repair.not_enough_gems", gems));
                return;
            }
            if (!TencEconomyHelper.spend(player, cost)) {
                player.sendSystemMessage(Component.translatable("tenseicraft.repair.not_enough_tencs",
                        WantedPosterItem.formatTencs(cost),
                        WalletActionPayload.formatSignedBalance(TencEconomyHelper.getEffectiveBalance(player))));
                return;
            }

            if (gems > 0) consumeGems(player, gems);

            // 4. Solo cambia el desgaste: encantamientos, reforja y demás componentes quedan intactos
            stack.setDamageValue(0);
            player.getInventory().setChanged();
            player.inventoryMenu.broadcastChanges();

            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 0.9F, 1.15F);
            player.sendSystemMessage(Component.translatable("tenseicraft.repair.success",
                    stack.getHoverName(), WantedPosterItem.formatTencs(player.isCreative() ? 0L : cost)));
        });
    }

    private static int countGems(ServerPlayer player) {
        int n = 0;
        for (ItemStack st : player.getInventory().items) {
            if (!st.isEmpty() && st.is(com.pablo.tenseicraft.items.ModItems.RADIANT_SOUL_GEM.get())) n += st.getCount();
        }
        return n;
    }

    private static void consumeGems(ServerPlayer player, int amount) {
        for (ItemStack st : player.getInventory().items) {
            if (amount <= 0) break;
            if (!st.isEmpty() && st.is(com.pablo.tenseicraft.items.ModItems.RADIANT_SOUL_GEM.get())) {
                int take = Math.min(amount, st.getCount());
                st.shrink(take);
                amount -= take;
            }
        }
    }
}
