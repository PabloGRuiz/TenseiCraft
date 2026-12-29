package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.StatType;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.economy.TencEconomyHelper;
import com.pablo.tenseicraft.entities.MeguNpcEntity;
import com.pablo.tenseicraft.events.ModAttributesHandler;
import com.pablo.tenseicraft.events.QuestEvents;
import com.pablo.tenseicraft.init.ModBlocks;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.items.WantedPosterItem;
import com.pablo.tenseicraft.reforge.ReforgeManager;
import com.pablo.tenseicraft.reforge.ReforgeUpgrades;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record PerformReforgePayload(
        int inventorySlot,
        int lesserCount,
        int resonantCount,
        int radiantCount,
        int primordialCount,
        boolean isMagicAnvil,
        int meguEntityId,
        BlockPos anvilPos,
        String upgradeId,
        boolean useInsurance
) implements CustomPacketPayload {

    public static final Type<PerformReforgePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "perform_reforge"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PerformReforgePayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public PerformReforgePayload decode(RegistryFriendlyByteBuf buf) {
                    return new PerformReforgePayload(
                            buf.readVarInt(),
                            buf.readVarInt(),
                            buf.readVarInt(),
                            buf.readVarInt(),
                            buf.readVarInt(),
                            buf.readBoolean(),
                            buf.readVarInt(),
                            buf.readBlockPos(),
                            buf.readUtf(64),
                            buf.readBoolean()
                    );
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, PerformReforgePayload val) {
                    buf.writeVarInt(val.inventorySlot());
                    buf.writeVarInt(val.lesserCount());
                    buf.writeVarInt(val.resonantCount());
                    buf.writeVarInt(val.radiantCount());
                    buf.writeVarInt(val.primordialCount());
                    buf.writeBoolean(val.isMagicAnvil());
                    buf.writeVarInt(val.meguEntityId());
                    buf.writeBlockPos(val.anvilPos());
                    buf.writeUtf(val.upgradeId() == null ? "" : val.upgradeId(), 64);
                    buf.writeBoolean(val.useInsurance());
                }
            };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(PerformReforgePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }

            // 1. Validar proximidad a Megu o al Yunque Mágico
            if (payload.isMagicAnvil()) {
                BlockPos pos = payload.anvilPos();
                if (!player.level().getBlockState(pos).is(ModBlocks.MAGIC_ANVIL.get())
                        || player.distanceToSqr(Vec3.atCenterOf(pos)) > 64.0) {
                    return;
                }
            } else {
                Entity ent = player.serverLevel().getEntity(payload.meguEntityId());
                if (!(ent instanceof MeguNpcEntity megu) || megu.distanceToSqr(player) > 64.0) {
                    return;
                }
            }

            // 2. Validar slot e ítem compatible (excluye Espada Espiritual)
            int slot = payload.inventorySlot();
            if (slot < 0 || slot >= player.getInventory().items.size()) {
                return;
            }
            ItemStack target = player.getInventory().items.get(slot);
            if (ReforgeManager.isSpiritualSword(target)) {
                player.sendSystemMessage(Component.translatable("tenseicraft.reforge.spiritual_sword_excluded"));
                return;
            }
            if (!ReforgeManager.canReforge(target)) {
                return;
            }

            ThreatLevel nextRank = ReforgeManager.getNextTargetRank(target);
            if (nextRank == null) {
                player.sendSystemMessage(Component.translatable("tenseicraft.reforge.max_rank_reached"));
                return;
            }

            PlayerRpgData rpgData = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (rpgData == null) {
                return;
            }

            // 3. Verificar límite máximo (Catástrofe — Génesis es imposible mediante reforja)
            if (nextRank.ordinal() > ReforgeManager.MAX_REFORGE_RANK.ordinal()) {
                player.sendSystemMessage(Component.translatable("tenseicraft.reforge.max_rank_reached"));
                return;
            }

            // 3.2. Mejora elegida en el selector (solo armas, armaduras, escudos y herramientas)
            ReforgeUpgrades.Upgrade upgrade = ReforgeUpgrades.Upgrade.byId(payload.upgradeId());
            String lock = ReforgeUpgrades.lockReason(target, nextRank, upgrade);
            if (lock != null) {
                player.sendSystemMessage(Component.translatable(lock));
                return;
            }

            // 3.5. Validar y cobrar costo en Tencs (5× para las 4 Espadas Únicas de Espíritus; más caro si se elige mejora)
            long tencCost = ReforgeUpgrades.tencCost(target, nextRank, upgrade);
            if (!player.isCreative() && tencCost > 0L) {
                long balance = TencEconomyHelper.getEffectiveBalance(player);
                if (balance < tencCost) {
                    player.sendSystemMessage(Component.translatable(
                            "tenseicraft.reforge.not_enough_tencs",
                            WantedPosterItem.formatTencs(tencCost),
                            WalletActionPayload.formatSignedBalance(balance)));
                    return;
                }
            }

            // 4. Validar y consumir Cristales de Alma del inventario
            int lesser = Math.max(0, payload.lesserCount());
            int resonant = Math.max(0, payload.resonantCount());
            int radiant = Math.max(0, payload.radiantCount());
            int primordial = Math.max(0, payload.primordialCount());
            if (lesser + resonant + radiant + primordial <= 0) {
                return;
            }

            if (countItem(player, ModItems.LESSER_SOUL_FRAGMENT.get()) < lesser
                    || countItem(player, ModItems.RESONANT_SOUL_CRYSTAL.get()) < resonant
                    || countItem(player, ModItems.RADIANT_SOUL_GEM.get()) < radiant
                    || countItem(player, ModItems.PRIMORDIAL_SOUL_CORE.get()) < primordial) {
                player.sendSystemMessage(Component.translatable("tenseicraft.reforge.not_enough_crystals"));
                return;
            }

            if (!player.isCreative() && tencCost > 0L) {
                if (!TencEconomyHelper.spend(player, tencCost)) {
                    return;
                }
            }

            consumeItem(player, ModItems.LESSER_SOUL_FRAGMENT.get(), lesser);
            consumeItem(player, ModItems.RESONANT_SOUL_CRYSTAL.get(), resonant);
            consumeItem(player, ModItems.RADIANT_SOUL_GEM.get(), radiant);
            consumeItem(player, ModItems.PRIMORDIAL_SOUL_CORE.get(), primordial);

            // 5. Calcular probabilidad y tirar ruleta
            int luckPoints = rpgData.getTotalStatPoints(player, StatType.LUCK);
            float chance = ReforgeManager.calculateSuccessChance(nextRank, lesser, resonant, radiant, primordial, luckPoints);
            float roll = player.getRandom().nextFloat() * 100.0f;
            boolean success = roll <= chance;

            float winArcDeg = Math.max(4.0f, Math.min(350.0f, chance * 3.6f));
            float finalAngle;
            String summary;

            if (success) {
                String perksSummary = ReforgeManager.applySuccessfulReforge(target, player.getRandom(), upgrade);
                finalAngle = 2.0f + player.getRandom().nextFloat() * Math.max(1.0f, winArcDeg - 4.0f);
                summary = OpenNpcDialoguePayload.encodeText("tenseicraft.reforge.result.success", perksSummary);

                if (target.getItem() instanceof top.theillusivec4.curios.api.type.capability.ICurioItem) {
                    QuestEvents.onAccessoryEvolved(player);
                }

                if (!payload.isMagicAnvil()) {
                    int count = rpgData.getMeguReforgeCount() + 1;
                    rpgData.setMeguReforgeCount(count);
                    // El Yunque Mágico solo se desbloquea al reforjar un objeto hasta nivel máximo (Catástrofe) con Megu
                    if (ReforgeManager.getReforgeRankOrdinal(target) >= ReforgeManager.MAX_REFORGE_RANK.ordinal()) {
                        boolean newlyUnlocked = !rpgData.isMeguAnvilUnlocked();
                        rpgData.setMeguAnvilUnlocked(true);
                        if (newlyUnlocked) {
                            player.sendSystemMessage(Component.translatable("tenseicraft.reforge.megu_anvil_unlocked"));
                        }
                    }
                }
            } else {
                // Refuerzo de Forja Ancestral: el objeto sobrevive con su rango actual; cristales y Tencs se pierden igual
                boolean insured = payload.useInsurance()
                        && (player.isCreative() || countItem(player, ModItems.ANCIENT_FORGE_REINFORCEMENT.get()) > 0);
                if (insured) {
                    if (!player.isCreative()) consumeItem(player, ModItems.ANCIENT_FORGE_REINFORCEMENT.get(), 1);
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            net.minecraft.sounds.SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(),
                            net.minecraft.sounds.SoundSource.PLAYERS, 0.9F, 0.8F);
                } else {
                    player.getInventory().setItem(slot, ItemStack.EMPTY);
                }
                float failArcSpan = Math.max(2.0f, 356.0f - winArcDeg);
                finalAngle = winArcDeg + 2.0f + player.getRandom().nextFloat() * failArcSpan;
                summary = insured ? "tenseicraft.reforge.result.fail_insured" : "tenseicraft.reforge.result.fail";

                if (!payload.isMagicAnvil()) {
                    int count = rpgData.getMeguReforgeCount() + 1;
                    rpgData.setMeguReforgeCount(count);
                }
            }

            player.getInventory().setChanged();
            ModAttributesHandler.updatePlayerAttributes(player);
            ModNetworking.syncToPlayer(player);

            PacketDistributor.sendToPlayer(player, new ReforgeResultPayload(success, chance, finalAngle, summary));
        });
    }

    private static int countItem(ServerPlayer player, Item item) {
        int count = 0;
        for (ItemStack stack : player.getInventory().items) {
            if (!stack.isEmpty() && stack.is(item)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    private static void consumeItem(ServerPlayer player, Item item, int amount) {
        int remaining = amount;
        for (int i = 0; i < player.getInventory().items.size() && remaining > 0; i++) {
            ItemStack stack = player.getInventory().items.get(i);
            if (!stack.isEmpty() && stack.is(item)) {
                int take = Math.min(remaining, stack.getCount());
                stack.shrink(take);
                remaining -= take;
            }
        }
    }
}
