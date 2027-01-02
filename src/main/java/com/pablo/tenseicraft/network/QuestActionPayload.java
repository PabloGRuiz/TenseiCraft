package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.FactionType;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.entities.AliceNpcEntity;
import com.pablo.tenseicraft.entities.ElderWizardNpcEntity;
import com.pablo.tenseicraft.entities.GuildMasterNpcEntity;
import com.pablo.tenseicraft.events.QuestEvents;
import com.pablo.tenseicraft.events.UndeadAdventurerSpawnEvents;
import com.pablo.tenseicraft.party.PartyManager;
import com.pablo.tenseicraft.quests.GuildContractManager;
import com.pablo.tenseicraft.quests.LetterDeliveryManager;
import com.pablo.tenseicraft.quests.PlayerQuestData;
import com.pablo.tenseicraft.quests.Quest;
import com.pablo.tenseicraft.quests.QuestRegistry;
import com.pablo.tenseicraft.quests.QuestType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record QuestActionPayload(String questId, int actionType) implements CustomPacketPayload {

    public static final int ACTION_ACCEPT = 0;
    public static final int ACTION_CLAIM = 1;
    public static final int ACTION_TOGGLE_PIN = 2;

    public static final Type<QuestActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "quest_action"));

    public static final StreamCodec<RegistryFriendlyByteBuf, QuestActionPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8,
                    QuestActionPayload::questId,
                    ByteBufCodecs.VAR_INT,
                    QuestActionPayload::actionType,
                    QuestActionPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(QuestActionPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                PlayerQuestData data = player.getData(ModAttachments.PLAYER_QUEST_DATA);
                if (data == null) {
                    return;
                }

                String qId = payload.questId();
                if (payload.actionType() == ACTION_TOGGLE_PIN) {
                    if (qId != null && qId.equals(data.getPinnedQuestId())) {
                        data.setPinnedQuestId("");
                    } else if (qId != null) {
                        PlayerRpgData rpgData = player.getData(ModAttachments.PLAYER_RPG_DATA);
                        boolean active = data.isQuestActive(qId)
                                || ("alice_spiritual_trial".equals(qId) && rpgData != null && rpgData.isAliceQuestActive());
                        if (active) {
                            data.setPinnedQuestId(qId);
                        }
                    }
                    ModNetworking.syncQuestsToPlayer(player);
                    return;
                }

                boolean isAliceQuest = "alice_spiritual_trial".equals(qId) || "alice_cultist_hunt".equals(qId)
                        || "reaper_sword_name".equals(qId) || "reaper_awaken_sword".equals(qId);
                if (isAliceQuest) {
                    player.sendSystemMessage(Component.translatable(
                            "tenseicraft.quest.action.alice_direct"));
                    return;
                }
                if ("court_magic_initiation".equals(qId) && payload.actionType() == ACTION_CLAIM) {
                    player.sendSystemMessage(Component.translatable(
                            "tenseicraft.quest.action.wizard_initiation_direct"));
                    return;
                }

                if (com.pablo.tenseicraft.mobs.VegaBreachManager.QUEST_ID.equals(qId)) {
                    player.sendSystemMessage(Component.translatable("tenseicraft.quest.action.wizard_breach_direct"));
                    return;
                }

                if (com.pablo.tenseicraft.quests.CourtContractManager.isCourtContractId(qId)) {
                    PlayerRpgData courtRpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
                    com.pablo.tenseicraft.data.AdventurerRank courtRank =
                            courtRpg != null ? courtRpg.getRank() : com.pablo.tenseicraft.data.AdventurerRank.F;
                    data.checkCourtBoardExpiry(System.currentTimeMillis());
                    com.pablo.tenseicraft.quests.CourtContractManager.getBoardOffer(data, courtRank);
                    com.pablo.tenseicraft.quests.CourtContractManager.ensureRegistered(qId, courtRank);
                } else {
                    // Fija en el servidor el lote actual de 10 misiones del Gremio antes de aceptar/cobrar,
                    // evitando que el cliente regenere el tablón con misiones distintas al sincronizar.
                    PlayerRpgData guildRpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
                    com.pablo.tenseicraft.data.AdventurerRank guildRank =
                            guildRpg != null ? guildRpg.getRank() : com.pablo.tenseicraft.data.AdventurerRank.F;
                    data.checkGuildBoardExpiry(System.currentTimeMillis());
                    GuildContractManager.getBoardOffer(data, guildRank);
                    GuildContractManager.ensureRegistered(qId, guildRank);
                }
                Quest targetQuest = QuestRegistry.getQuest(qId);
                boolean isMainQuest = (targetQuest != null && targetQuest.isMain());
                FactionType faction = (targetQuest != null && targetQuest.faction() != null)
                        ? targetQuest.faction()
                        : FactionType.ADVENTURERS_GUILD;

                if (payload.actionType() == ACTION_ACCEPT) {
                    if (isMainQuest) {
                        String prereq = targetQuest.prerequisiteId();
                        if (prereq == null || data.isQuestClaimed(prereq)) {
                            data.acceptQuest(qId);
                            QuestEvents.syncMainQuests(player, false);
                        }
                    } else if (faction == FactionType.SPIRITUAL_REAPERS) {
                        PlayerRpgData rpgData = player.getData(ModAttachments.PLAYER_RPG_DATA);
                        var nearbyAlice = player.serverLevel().getEntitiesOfClass(
                                AliceNpcEntity.class,
                                player.getBoundingBox().inflate(8.0)
                        );
                        if (nearbyAlice.isEmpty()) {
                            player.sendSystemMessage(Component.translatable(
                                    "tenseicraft.quest.action.reapers_talk_alice_accept"));
                            return;
                        }
                        if (rpgData == null || rpgData.getRank().getIndex() < targetQuest.requiredRank().getIndex()) {
                            player.sendSystemMessage(Component.translatable(
                                    "tenseicraft.quest.action.reapers_rank_required",
                                    targetQuest.requiredRank().getName()));
                            return;
                        }
                        data.acceptQuest(qId);
                    } else if (faction == FactionType.COURT_MAGES) {
                        PlayerRpgData rpgData = player.getData(ModAttachments.PLAYER_RPG_DATA);
                        var nearbyWizard = player.serverLevel().getEntitiesOfClass(
                                ElderWizardNpcEntity.class,
                                player.getBoundingBox().inflate(8.0)
                        );
                        if (nearbyWizard.isEmpty()) {
                            player.sendSystemMessage(Component.translatable(
                                    "tenseicraft.quest.action.court_talk_wizard_accept"));
                            return;
                        }
                        if (rpgData == null || rpgData.getRank().getIndex() < targetQuest.requiredRank().getIndex()) {
                            player.sendSystemMessage(Component.translatable(
                                    "tenseicraft.quest.action.court_rank_required",
                                    targetQuest.requiredRank().getName()));
                            return;
                        }
                        if (com.pablo.tenseicraft.guild.GuildFieldOps.isFieldQuest(targetQuest)) {
                            // Contratos de campo de la Corte: lugar en el mundo, compartido con el grupo
                            if (data.acceptQuest(qId)) {
                                if (!com.pablo.tenseicraft.guild.GuildFieldOps.start(player, targetQuest, data)) {
                                    data.failQuest(qId);
                                    player.sendSystemMessage(Component.translatable("tenseicraft.field.no_site"));
                                } else {
                                    for (ServerPlayer member : PartyManager.getOnlinePartyMembers(player)) {
                                        if (member == player) continue;
                                        PlayerQuestData mQuest = member.getData(ModAttachments.PLAYER_QUEST_DATA);
                                        if (mQuest != null && !mQuest.isQuestActive(qId) && mQuest.acceptQuest(qId)) {
                                            com.pablo.tenseicraft.guild.GuildFieldOps.linkMember(player, member, qId);
                                            ModNetworking.syncQuestsToPlayer(member);
                                            member.sendSystemMessage(Component.translatable(
                                                    "tenseicraft.quest.party_shared_guild",
                                                    player.getName(), targetQuest.getTitle()));
                                        }
                                    }
                                }
                            }
                        } else {
                            data.acceptQuest(qId);
                        }
                    } else {
                        PlayerRpgData rpgData = player.getData(ModAttachments.PLAYER_RPG_DATA);
                        if (rpgData == null || !rpgData.isGuildRegistered()) {
                            player.sendSystemMessage(Component.translatable(
                                    "tenseicraft.quest.action.guild_not_registered"));
                            return;
                        }

                        var nearbyMasters = player.serverLevel().getEntitiesOfClass(
                                GuildMasterNpcEntity.class,
                                player.getBoundingBox().inflate(8.0)
                        );
                        if (nearbyMasters.isEmpty()) {
                            player.sendSystemMessage(Component.translatable(
                                    "tenseicraft.quest.action.guild_talk_master_accept"));
                            return;
                        }

                        // Asegura que los contratos horarios del Gremio estén registrados en el servidor antes de aceptar
                        data.checkGuildBoardExpiry(System.currentTimeMillis());
                        GuildContractManager.getHourlyGuildQuests(data, rpgData.getRank());
                        Quest resolvedGuildQuest = QuestRegistry.getQuest(qId);
                        if (resolvedGuildQuest != null && rpgData.getRank().getIndex() < resolvedGuildQuest.requiredRank().getIndex()) {
                            player.sendSystemMessage(Component.translatable(
                                    "tenseicraft.quest.action.guild_rank_required",
                                    resolvedGuildQuest.requiredRank().getName()));
                            return;
                        }
                        if (resolvedGuildQuest != null && resolvedGuildQuest.type() == QuestType.DELIVER_LETTER) {
                            LetterDeliveryManager.startLetterQuest(player, resolvedGuildQuest, data);
                        } else if (resolvedGuildQuest != null && resolvedGuildQuest.type() == QuestType.GATE_RAID) {
                            // Contrato de Portal: se comparte con el grupo y abre una mazmorra cerca
                            if (data.acceptQuest(qId)) {
                                java.util.List<ServerPlayer> sharedWith = new java.util.ArrayList<>();
                                for (ServerPlayer member : PartyManager.getOnlinePartyMembers(player)) {
                                    if (member == player) continue;
                                    PlayerRpgData mRpg = member.getData(ModAttachments.PLAYER_RPG_DATA);
                                    PlayerQuestData mQuest = member.getData(ModAttachments.PLAYER_QUEST_DATA);
                                    if (mRpg != null && mRpg.isGuildRegistered() && mQuest != null
                                            && !mQuest.isQuestActive(qId) && mQuest.acceptQuest(qId)) {
                                        sharedWith.add(member);
                                        member.sendSystemMessage(Component.translatable(
                                                "tenseicraft.quest.party_shared_guild",
                                                player.getName(), resolvedGuildQuest.getTitle()));
                                    }
                                }
                                if (!com.pablo.tenseicraft.gate.GateManager.spawnContract(player, resolvedGuildQuest)) {
                                    data.failQuest(qId);
                                    for (ServerPlayer member : sharedWith) {
                                        PlayerQuestData mQuest = member.getData(ModAttachments.PLAYER_QUEST_DATA);
                                        if (mQuest != null) mQuest.failQuest(qId);
                                        ModNetworking.syncQuestsToPlayer(member);
                                    }
                                    player.sendSystemMessage(Component.translatable("tenseicraft.gate.no_site"));
                                } else {
                                    for (ServerPlayer member : sharedWith) ModNetworking.syncQuestsToPlayer(member);
                                }
                            }
                        } else if (com.pablo.tenseicraft.guild.GuildFieldOps.isFieldQuest(resolvedGuildQuest)) {
                            // Contratos de Campo: eligen un lugar en el mundo y se comparten con el grupo
                            if (data.acceptQuest(qId)) {
                                if (!com.pablo.tenseicraft.guild.GuildFieldOps.start(player, resolvedGuildQuest, data)) {
                                    data.failQuest(qId);
                                    player.sendSystemMessage(Component.translatable("tenseicraft.field.no_site"));
                                } else {
                                    for (ServerPlayer member : PartyManager.getOnlinePartyMembers(player)) {
                                        if (member == player) continue;
                                        PlayerRpgData mRpg = member.getData(ModAttachments.PLAYER_RPG_DATA);
                                        PlayerQuestData mQuest = member.getData(ModAttachments.PLAYER_QUEST_DATA);
                                        if (mRpg != null && mRpg.isGuildRegistered() && mQuest != null
                                                && !mQuest.isQuestActive(qId) && mQuest.acceptQuest(qId)) {
                                            com.pablo.tenseicraft.guild.GuildFieldOps.linkMember(player, member, qId);
                                            ModNetworking.syncQuestsToPlayer(member);
                                            member.sendSystemMessage(Component.translatable(
                                                    "tenseicraft.quest.party_shared_guild",
                                                    player.getName(), resolvedGuildQuest.getTitle()));
                                        }
                                    }
                                }
                            }
                        } else if ("guild_special_undead_adventurer".equals(qId)) {
                            if (data.acceptQuest(qId)) {
                                BlockPos bossPos = UndeadAdventurerSpawnEvents
                                        .spawnUndeadBossForQuest(player.serverLevel(), player);
                                if (bossPos != null) {
                                    data.setQuestTargetPos(qId, bossPos);
                                    if (data.getPinnedQuestId().isEmpty()) {
                                        data.setPinnedQuestId(qId);
                                    }
                                    int dist = (int) Math.round(Math.hypot(bossPos.getX() - player.getX(), bossPos.getZ() - player.getZ()));
                                    player.sendSystemMessage(Component.translatable(
                                            "tenseicraft.quest.undead_boss.spawned_coords",
                                            bossPos.getX(), bossPos.getY(), bossPos.getZ(), dist));
                                }
                            }
                        } else {
                            boolean accepted = data.acceptQuest(qId);
                            // Compartir misiones del Gremio con el resto de los miembros conectados del grupo
                            if (accepted && resolvedGuildQuest != null) {
                                for (ServerPlayer member : PartyManager.getOnlinePartyMembers(player)) {
                                    if (member == player) continue;
                                    PlayerRpgData mRpg = member.getData(ModAttachments.PLAYER_RPG_DATA);
                                    PlayerQuestData mQuest = member.getData(ModAttachments.PLAYER_QUEST_DATA);
                                    if (mRpg != null && mRpg.isGuildRegistered() && mQuest != null && !mQuest.isQuestActive(qId)) {
                                        if (mQuest.acceptQuest(qId)) {
                                            ModNetworking.syncQuestsToPlayer(member);
                                            member.sendSystemMessage(Component.translatable(
                                                    "tenseicraft.quest.party_shared_guild",
                                                    player.getName(), resolvedGuildQuest.getTitle()));
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (payload.actionType() == ACTION_CLAIM) {
                    if (!isMainQuest) {
                        if (faction == FactionType.SPIRITUAL_REAPERS) {
                            var nearbyAlice = player.serverLevel().getEntitiesOfClass(
                                    AliceNpcEntity.class,
                                    player.getBoundingBox().inflate(8.0)
                            );
                            if (nearbyAlice.isEmpty()) {
                                player.sendSystemMessage(Component.translatable(
                                        "tenseicraft.quest.action.reapers_talk_alice_claim"));
                                return;
                            }
                        } else if (faction == FactionType.COURT_MAGES) {
                            var nearbyWizard = player.serverLevel().getEntitiesOfClass(
                                    ElderWizardNpcEntity.class,
                                    player.getBoundingBox().inflate(8.0)
                            );
                            if (nearbyWizard.isEmpty()) {
                                player.sendSystemMessage(Component.translatable(
                                        "tenseicraft.quest.action.court_talk_wizard_claim"));
                                return;
                            }
                        } else {
                            var nearbyMasters = player.serverLevel().getEntitiesOfClass(
                                    GuildMasterNpcEntity.class,
                                    player.getBoundingBox().inflate(8.0)
                            );
                            if (nearbyMasters.isEmpty()) {
                                player.sendSystemMessage(Component.translatable(
                                        "tenseicraft.quest.action.guild_talk_master_claim"));
                                return;
                            }
                        }
                    }

                    boolean success = data.claimReward(qId, player);
                    if (success && targetQuest != null && !isMainQuest && faction == FactionType.ADVENTURERS_GUILD) {
                        // Ranking del Gremio + trofeo único del Gran Encargo
                        int r = targetQuest.requiredRank().getIndex() + 1;
                        int pts;
                        if (targetQuest.type() == QuestType.GRAND_COMMISSION) {
                            pts = 200 * r;
                            com.pablo.tenseicraft.guild.GuildFieldOps.grantGrandTrophy(player, targetQuest);
                        } else if (com.pablo.tenseicraft.guild.GuildFieldOps.isFieldQuest(targetQuest)) {
                            pts = 35 * r;
                        } else {
                            pts = 12 * r;
                        }
                        com.pablo.tenseicraft.guild.GuildRanking.award(player, pts,
                                Component.translatable("tenseicraft.guild_ranking.reason.contract"));
                    }
                    if (!success && targetQuest != null && targetQuest.requiredItem() != null) {
                        player.sendSystemMessage(Component.translatable(
                                "tenseicraft.quest.action.not_enough_items"));
                    }
                }
                ModNetworking.syncQuestsToPlayer(player);
            }
        });
    }
}
