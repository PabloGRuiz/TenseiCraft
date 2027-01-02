package com.pablo.tenseicraft.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.config.RpgServerConfig;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.ReputationTier;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.entities.AdventurerNpcEntity;
import com.pablo.tenseicraft.entities.AliceNpcEntity;
import com.pablo.tenseicraft.entities.BanditEntity;
import com.pablo.tenseicraft.entities.CourtMageEntity;
import com.pablo.tenseicraft.entities.ElderWizardNpcEntity;
import com.pablo.tenseicraft.entities.GuildMasterNpcEntity;
import com.pablo.tenseicraft.entities.MeguNpcEntity;
import com.pablo.tenseicraft.entities.RedfoxEntity;
import com.pablo.tenseicraft.entities.ReimuNpcEntity;
import com.pablo.tenseicraft.entities.SpiritualReaperEntity;
import com.pablo.tenseicraft.entities.TownswomanNpcEntity;
import com.pablo.tenseicraft.entities.UndeadAdventurerBossEntity;
import com.pablo.tenseicraft.entities.WindMasterNpcEntity;
import com.pablo.tenseicraft.items.RoyalTencItem;
import com.pablo.tenseicraft.items.WantedPosterItem;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.network.WalletActionPayload;
import com.pablo.tenseicraft.party.PartyManager;
import com.pablo.tenseicraft.world.city.WantedPosterManager;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.TradeWithVillagerEvent;

import java.util.List;

@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public class ReputationEvents {

    /**
     * Changes player reputation and notifies them with feedback and sound.
     */
    public static void modifyReputation(ServerPlayer player, int amount, String reasonKey, Object... args) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || amount == 0) return;

        // Adventurer Guild Rank Multiplier: High rank adventurers have greater influence and scrutiny!
        if (data.isGuildRegistered()) {
            float mult = data.getRank().getReputationMultiplier();
            amount = Math.round(amount * mult);
            if (amount == 0) amount = (mult > 0 ? 1 : -1);
        }

        int oldScore = data.getReputationScore();
        int changed = data.addReputation(amount);
        if (changed == 0) return;

        ModNetworking.syncReputationAndBounty(player);

        ChatFormatting color = (amount > 0) ? ChatFormatting.GREEN : ChatFormatting.RED;
        String sign = (amount > 0) ? "+" : "";
        Component msg = Component.literal("§8[⚖] ")
                .append(Component.translatable("tenseicraft.reputation.actionbar_delta", sign + amount).withStyle(color, ChatFormatting.BOLD))
                .append(Component.literal("(" + data.getReputationScore() + "/100) ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal("• ").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.translatable(reasonKey, args).withStyle(ChatFormatting.YELLOW));

        player.displayClientMessage(msg, true);

        if (oldScore > -100 && data.getReputationScore() <= -100 && data.getBounty() == 0L) {
            increaseBounty(player, RpgServerConfig.getBountyPerCivilianKill());
        }
    }

    public static void increaseBounty(ServerPlayer player, long delta) {
        if (player == null || delta <= 0L) return;
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null) return;

        long added = data.addBounty(delta);
        if (added <= 0L) return;

        ModNetworking.syncReputationAndBounty(player);

        if (player.getServer() != null && player.getServer().overworld() != null) {
            WantedPosterManager.syncCapitalPostersForPlayer(player.getServer().overworld(), player, data.getBounty());
        }

        String totalStr = WantedPosterItem.formatTencs(data.getBounty());
        String deltaStr = WantedPosterItem.formatTencs(added);
        String royalStr = WantedPosterItem.formatTencs(data.getBounty() / RoyalTencItem.TENC_VALUE);
        player.displayClientMessage(
                Component.translatable("tenseicraft.bounty.actionbar_increased", deltaStr, totalStr),
                true
        );
        player.sendSystemMessage(Component.translatable("tenseicraft.bounty.increased_chat", deltaStr, totalStr, royalStr));
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 0.85F, 0.75F);

        TrueHeroLeoHuntEvents.tryTriggerHunt(player);
    }

    public static boolean isFriendlyCivilianOrNpc(LivingEntity victim) {
        // Los examinadores del Gremio son rivales legítimos durante un Examen de Ascenso
        if (victim.getTags().contains(com.pablo.tenseicraft.guild.GuildExamManager.TAG_EXAMINER)) {
            return false;
        }
        if (victim.getTags().contains(com.pablo.tenseicraft.court.CourtKnightDuel.TAG_KNIGHT)) {
            return false;
        }
        // Enemigos divinos (pruebas, profanadores, heraldos rivales): siempre objetivos legítimos
        if (victim.getTags().contains(com.pablo.tenseicraft.divine.DivinePowers.TAG_FOE)) {
            return false;
        }
        return victim instanceof Villager
                || victim instanceof TownswomanNpcEntity
                || victim instanceof AdventurerNpcEntity
                || victim instanceof IronGolem
                || victim instanceof GuildMasterNpcEntity
                || victim instanceof MeguNpcEntity
                || victim instanceof ElderWizardNpcEntity
                || victim instanceof AliceNpcEntity
                || victim instanceof CourtMageEntity
                || victim instanceof SpiritualReaperEntity
                || victim instanceof WindMasterNpcEntity
                || victim instanceof ReimuNpcEntity
                || victim instanceof RedfoxEntity;
    }

    /**
     * 1. KILL EVENTS (Monsters, Bosses, Civilians, Adventurers, Golems)
     */
    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;

        LivingEntity victim = event.getEntity();

        // --- COBRO DE RECOMPENSA EN PVP (CON PENALIZACIÓN / DEUDA AL CRIMINAL PARA EVITAR FARMEO) ---
        if (victim instanceof ServerPlayer victimPlayer && victimPlayer != player) {
            PlayerRpgData victimData = victimPlayer.getData(ModAttachments.PLAYER_RPG_DATA);
            PlayerRpgData killerData = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (victimData != null && killerData != null && victimData.getBounty() > 0L) {
                long claimed = victimData.getBounty();
                killerData.addTencsBalance(claimed);
                victimData.addTencsBalance(-claimed); // Puede quedar en negativo si no tenía fondos suficientes
                victimData.setBounty(0L);

                ModNetworking.syncReputationAndBounty(player);
                ModNetworking.syncReputationAndBounty(victimPlayer);

                if (player.getServer() != null && player.getServer().overworld() != null) {
                    WantedPosterManager.syncCapitalPostersForPlayer(player.getServer().overworld(), victimPlayer, 0L);
                }

                player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.15F);

                String amtStr = WantedPosterItem.formatTencs(claimed);
                String victimBalStr = WalletActionPayload.formatSignedBalance(victimData.getTencsBalance());
                Component broadcast = Component.translatable("tenseicraft.bounty.claimed_broadcast",
                        player.getScoreboardName(), victimPlayer.getScoreboardName(), amtStr);
                if (player.getServer() != null) {
                    for (ServerPlayer sp : player.getServer().getPlayerList().getPlayers()) {
                        sp.sendSystemMessage(broadcast);
                    }
                }
                victimPlayer.sendSystemMessage(Component.translatable("tenseicraft.bounty.victim_deducted", amtStr, victimBalStr));
            }
            return;
        }

        // Las kills del grupo cuentan para TODOS los miembros conectados del grupo (incluida pérdida de reputación / recompensa)
        List<ServerPlayer> partyMembers = PartyManager.getOnlinePartyMembers(player);

        // --- NEGATIVE REPUTATION / BOUNTY AT -100: KILLING INNOCENTS & FRIENDLY NPCS ---
        if (isFriendlyCivilianOrNpc(victim)) {
            int repLoss;
            String reasonKey;
            if (victim instanceof Villager || victim instanceof TownswomanNpcEntity) {
                repLoss = -15;
                reasonKey = "tenseicraft.reputation.reason.killed_civilian";
            } else if (victim instanceof IronGolem) {
                repLoss = -10;
                reasonKey = "tenseicraft.reputation.reason.killed_golem";
            } else {
                repLoss = -20;
                reasonKey = "tenseicraft.reputation.reason.killed_adventurer";
            }

            for (ServerPlayer member : partyMembers) {
                PlayerRpgData data = member.getData(ModAttachments.PLAYER_RPG_DATA);
                boolean wasAlreadyPublicEnemyMax = (data != null && data.getReputationScore() <= -100);
                modifyReputation(member, repLoss, reasonKey);
                if (wasAlreadyPublicEnemyMax) {
                    increaseBounty(member, RpgServerConfig.getBountyPerCivilianKill());
                }
                if (member != player) {
                    member.sendSystemMessage(Component.translatable(
                            "tenseicraft.reputation.party_crime_notice", player.getName(), victim.getDisplayName()));
                }
            }
            return;
        }

        // --- POSITIVE REPUTATION: DEFEATING FOES, BANDITS AND BOSSES ---
        if (victim instanceof BanditEntity) {
            for (ServerPlayer member : partyMembers) {
                modifyReputation(member, 2, "tenseicraft.reputation.reason.killed_bandit");
            }
            return;
        }

        if (victim instanceof Warden || victim instanceof WitherBoss) {
            for (ServerPlayer member : partyMembers) {
                modifyReputation(member, 25, "tenseicraft.reputation.reason.killed_world_boss");
            }
            return;
        }

        // Check if boss from this mod
        if (victim instanceof UndeadAdventurerBossEntity) {
            for (ServerPlayer member : partyMembers) {
                modifyReputation(member, 15, "tenseicraft.reputation.reason.killed_boss");
            }
            return;
        }

        if (victim instanceof Enemy || victim instanceof Monster) {
            // Check Threat Level of defeated foe
            ThreatLevel threat = ThreatLevel.determineThreatLevel(victim);
            int bonus = switch (threat) {
                case GENESIS -> 30;
                case CATASTROPHE -> 20;
                case GRAND_DISASTER -> 15;
                case DISASTER -> 10;
                case CALAMITY -> 6;
                case HAZARD -> 4;
                case B -> 3;
                case C -> 2;
                default -> 1;
            };

            for (ServerPlayer member : partyMembers) {
                long lastKillTick = member.getPersistentData().getLong("RpgLastMonsterRepTick");
                long gameTime = member.level().getGameTime();
                if (gameTime - lastKillTick >= 60 || bonus > 1) { // once every 3s for normal mobs
                    member.getPersistentData().putLong("RpgLastMonsterRepTick", gameTime);
                    modifyReputation(member, bonus, "tenseicraft.reputation.reason.killed_monster");
                }
            }
        }
    }

    /**
     * 2. TRADE WITH VILLAGERS (Positive reputation + apply price modifier based on reputation tier)
     */
    @SubscribeEvent
    public static void onTradeWithVillager(TradeWithVillagerEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        long lastTradeTick = player.getPersistentData().getLong("RpgLastTradeRepTick");
        long gameTime = player.level().getGameTime();
        // Prevent trade spam exploit (at most +1 every 20 seconds / 400 ticks)
        if (gameTime - lastTradeTick >= 400) {
            player.getPersistentData().putLong("RpgLastTradeRepTick", gameTime);
            modifyReputation(player, 1, "tenseicraft.reputation.reason.trade_villager");
        }
    }

    /**
     * Dynamically adjusts merchant trade costs based on Player's Reputation Tier:
     * - Heroes get discounts (up to -40%)
     * - Outlaws/Public Enemies get inflated prices (+25% to +60%)
     */
    public static void applyReputationPriceModifier(Player player, MerchantOffers offers) {
        if (offers == null || offers.isEmpty()) return;
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null) return;

        float mod = data.getReputationTier().getPriceModifier();
        if (Math.abs(mod) < 0.001f) return;

        for (MerchantOffer offer : offers) {
            int baseCostA = offer.getBaseCostA().getCount();
            if (baseCostA > 0) {
                int delta = Math.round(baseCostA * mod);
                // SpecialPrice modifier in vanilla MerchantOffer adjusts the cost (negative reduces price, positive raises it)
                offer.addToSpecialPriceDiff(delta);
            }
        }
    }

    /**
     * 3. HERO OF THE VILLAGE ADVANCEMENT (Raid repelled +20 Rep)
     */
    @SubscribeEvent
    public static void onAdvancementEarn(AdvancementEvent.AdvancementEarnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (event.getAdvancement() != null && event.getAdvancement().id().getPath().contains("hero_of_the_village")) {
            modifyReputation(player, 20, "tenseicraft.reputation.reason.raid_victory");
        }
    }

    /**
     * 4. PIGLIN BARTER (Trading with Piglins decreases reputation in Overworld lore)
     */
    @SubscribeEvent
    public static void onPlayerInteractEntity(PlayerInteractEvent.EntityInteract event) {
        if (event.getEntity().level().isClientSide()) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        if (event.getTarget() instanceof AbstractPiglin piglin) {
            ItemStack held = player.getItemInHand(event.getHand());
            if (held.is(Items.GOLD_INGOT)) {
                modifyReputation(player, -2, "tenseicraft.reputation.reason.piglin_trade");
            }
        }
    }

    /**
     * 5. PUBLIC ENEMY HOSTILITY:
     * - Iron Golems attack Public Enemies (-75 to -100 reputation) on sight!
     */
    @SubscribeEvent
    public static void onLivingChangeTarget(LivingChangeTargetEvent event) {
        if (event.getEntity() instanceof IronGolem golem) {
            if (event.getNewAboutToBeSetTarget() == null) {
                // Look for nearby public enemies within 16 blocks
                for (Player p : golem.level().players()) {
                    if (p.distanceToSqr(golem) <= 256.0) {
                        PlayerRpgData data = p.getData(ModAttachments.PLAYER_RPG_DATA);
                        if (data != null && data.getReputationTier() == ReputationTier.PUBLIC_ENEMY) {
                            event.setNewAboutToBeSetTarget(p);
                            break;
                        }
                    }
                }
            }
        }
    }
}
