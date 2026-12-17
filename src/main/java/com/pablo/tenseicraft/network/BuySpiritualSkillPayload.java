package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.compat.irons.IronsSpellsCompat;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.economy.TencEconomyHelper;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.magic.SpiritualTechnique;
import com.pablo.tenseicraft.magic.spiritual.SpiritualSpells;
import net.minecraft.core.particles.ParticleTypes;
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
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Optional;

public record BuySpiritualSkillPayload(String skillId) implements CustomPacketPayload {

    public static final Type<BuySpiritualSkillPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "buy_spiritual_skill"));

    public static final StreamCodec<RegistryFriendlyByteBuf, BuySpiritualSkillPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8,
                    BuySpiritualSkillPayload::skillId,
                    BuySpiritualSkillPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(BuySpiritualSkillPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }

            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data == null) return;

            SpiritualTechnique tech = SpiritualTechnique.byId(payload.skillId());
            if (tech == null || !tech.isShopPurchasable()) return;

            if (data.hasSkill(tech.getId())) {
                player.sendSystemMessage(Component.translatable("tenseicraft.spiritual.shop.already_mastered"));
                return;
            }

            long tencCost = tech.getEmeraldCost();
            long available = TencEconomyHelper.getEffectiveBalance(player);

            if (!TencEconomyHelper.spend(player, tencCost)) {
                player.sendSystemMessage(Component.translatable("tenseicraft.spiritual.shop.not_enough_emeralds", tencCost, available));
                player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.8f, 1.0f);
                return;
            }

            // Unlock skill
            data.unlockSkill(tech.getId());
            player.inventoryMenu.broadcastChanges();
            ModNetworking.syncToPlayer(player);

            // Deliver Iron's Spells Official Scroll
            io.redspace.ironsspellbooks.api.spells.AbstractSpell spell = switch (tech.getId()) {
                case "physical_boost" -> SpiritualSpells.PHYSICAL_BOOST.get();
                case "low_healing" -> SpiritualSpells.LOW_HEALING.get();
                case "low_paralize" -> SpiritualSpells.LOW_PARALIZE.get();
                case "low_purification" -> SpiritualSpells.LOW_PURIFICATION.get();
                case "elemental_ball" -> SpiritualSpells.ELEMENTAL_BALL.get();
                case "channel_magic" -> SpiritualSpells.MAGIC_AFFINITY.get();
                default -> null;
            };

            if (spell != null) {
                ItemStack scroll = new ItemStack(io.redspace.ironsspellbooks.registries.ItemRegistry.SCROLL.get());
                io.redspace.ironsspellbooks.api.spells.ISpellContainer.createScrollContainer(spell, 1, scroll);
                if (!player.addItem(scroll)) {
                    player.drop(scroll, false);
                }

                // Sintonización automática en el Grimorio del Segador si el jugador lo porta
                ItemStack bookStack = ItemStack.EMPTY;
                for (ItemStack item : player.getInventory().items) {
                    if (item.is(ModItems.SPIRITUAL_SPELLBOOK.get())) {
                        bookStack = item;
                        break;
                    }
                }
                if (bookStack.isEmpty() && player.getOffhandItem().is(ModItems.SPIRITUAL_SPELLBOOK.get())) {
                    bookStack = player.getOffhandItem();
                }
                if (bookStack.isEmpty() && ModList.get().isLoaded("curios")) {
                    bookStack = top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player)
                            .map(inv -> inv.findFirstCurio(ModItems.SPIRITUAL_SPELLBOOK.get()))
                            .filter(Optional::isPresent)
                            .map(opt -> opt.get().stack())
                            .orElse(ItemStack.EMPTY);
                }

                if (!bookStack.isEmpty()) {
                    IronsSpellsCompat.ensureSpiritualSpellbookUnlocked(bookStack);
                    io.redspace.ironsspellbooks.api.spells.ISpellContainer container = io.redspace.ironsspellbooks.api.spells.ISpellContainer.get(bookStack);
                    if (container != null && container.getIndexForSpell(spell) == -1 && container.getNextAvailableIndex() < container.getMaxSpellCount()) {
                        io.redspace.ironsspellbooks.api.spells.ISpellContainerMutable mutable = container.mutableCopy();
                        if (mutable.addSpell(spell, 1, false)) {
                            io.redspace.ironsspellbooks.api.spells.ISpellContainer.set(bookStack, mutable.toImmutable());
                            player.sendSystemMessage(Component.translatable("tenseicraft.spiritual.shop.grimoire_attuned"));
                        }
                    }
                }
            }

            // Celebration sound and particles
            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0f, 1.2f);
            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1.0f, 1.4f);
            player.serverLevel().sendParticles(ParticleTypes.ENCHANTED_HIT,
                    player.getX(), player.getY() + 1.2, player.getZ(), 40, 0.5, 0.6, 0.5, 0.2);

            player.sendSystemMessage(Component.empty());
            player.sendSystemMessage(Component.translatable("tenseicraft.spiritual.shop.purchased_alice", tech.getDisplayNameComponent()));
            player.sendSystemMessage(Component.translatable("tenseicraft.spiritual.shop.purchased_sequence", tech.getSequenceDisplay(), (int) tech.getManaCost()));
            player.sendSystemMessage(Component.translatable("tenseicraft.spiritual.shop.purchased_scroll"));
            player.sendSystemMessage(Component.empty());
        });
    }
}

