package com.pablo.tenseicraft.party;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.entities.AdventurerNpcEntity;
import com.pablo.tenseicraft.entities.TownswomanNpcEntity;
import com.pablo.tenseicraft.network.SyncPartyPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.*;

@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public class PartyManager {

    private static final Map<UUID, Party> PARTIES_BY_ID = new HashMap<>();
    private static final Map<UUID, UUID> PLAYER_TO_PARTY = new HashMap<>();
    private static final Map<UUID, UUID> PENDING_INVITES = new HashMap<>(); // targetUUID -> leaderUUID

    public static Party getParty(UUID playerUUID) {
        UUID partyId = PLAYER_TO_PARTY.get(playerUUID);
        return partyId != null ? PARTIES_BY_ID.get(partyId) : null;
    }

    public static Party createParty(ServerPlayer leader) {
        UUID leaderUUID = leader.getUUID();
        if (PLAYER_TO_PARTY.containsKey(leaderUUID)) {
            leader.sendSystemMessage(Component.translatable("tenseicraft.party.already_in_party"));
            return null;
        }

        Party party = new Party(leaderUUID, leader.getName().getString());
        PARTIES_BY_ID.put(party.getPartyId(), party);
        PLAYER_TO_PARTY.put(leaderUUID, party.getPartyId());

        leader.sendSystemMessage(Component.empty());
        leader.sendSystemMessage(Component.translatable("tenseicraft.party.created.header").withStyle(ChatFormatting.BOLD));
        leader.sendSystemMessage(Component.translatable("tenseicraft.party.created.hint"));
        leader.sendSystemMessage(Component.empty());

        syncPartyToMembers(party, leader.server);
        return party;
    }

    public static boolean invitePlayer(ServerPlayer leader, ServerPlayer target) {
        Party party = getParty(leader.getUUID());
        if (party == null || !party.isLeader(leader.getUUID())) {
            leader.sendSystemMessage(Component.translatable("tenseicraft.party.only_leader_invite"));
            return false;
        }

        if (target.getUUID().equals(leader.getUUID())) {
            leader.sendSystemMessage(Component.translatable("tenseicraft.party.cannot_invite_self"));
            return false;
        }

        if (PLAYER_TO_PARTY.containsKey(target.getUUID())) {
            leader.sendSystemMessage(Component.translatable("tenseicraft.party.target_already_in_party", target.getName()));
            return false;
        }

        if (party.getMemberCount() >= Party.MAX_MEMBERS) {
            leader.sendSystemMessage(Component.translatable("tenseicraft.party.max_members_reached", Party.MAX_MEMBERS));
            return false;
        }

        PENDING_INVITES.put(target.getUUID(), leader.getUUID());

        leader.sendSystemMessage(Component.translatable("tenseicraft.party.invite_sent", target.getName()));

        target.sendSystemMessage(Component.empty());
        target.sendSystemMessage(Component.translatable("tenseicraft.party.invite_received", leader.getName()));
        target.sendSystemMessage(Component.translatable("tenseicraft.party.invite_accept_hint"));
        target.sendSystemMessage(Component.empty());

        return true;
    }

    public static boolean acceptInvite(ServerPlayer target) {
        UUID targetUUID = target.getUUID();
        UUID leaderUUID = PENDING_INVITES.remove(targetUUID);

        if (leaderUUID == null) {
            target.sendSystemMessage(Component.translatable("tenseicraft.party.no_pending_invites"));
            return false;
        }

        Party party = getParty(leaderUUID);
        if (party == null) {
            target.sendSystemMessage(Component.translatable("tenseicraft.party.invite_party_disbanded"));
            return false;
        }

        if (party.addMember(targetUUID, target.getName().getString())) {
            PLAYER_TO_PARTY.put(targetUUID, party.getPartyId());

            // Notify all members
            broadcastToParty(party, target.server,
                    Component.translatable("tenseicraft.party.member_joined", target.getName()));

            syncPartyToMembers(party, target.server);
            return true;
        } else {
            target.sendSystemMessage(Component.translatable("tenseicraft.party.cannot_join_full"));
            return false;
        }
    }

    public static boolean leaveParty(ServerPlayer player) {
        UUID playerUUID = player.getUUID();
        Party party = getParty(playerUUID);
        if (party == null) {
            player.sendSystemMessage(Component.translatable("tenseicraft.party.not_in_party"));
            return false;
        }

        if (party.isLeader(playerUUID)) {
            // Si el líder se va y hay otros miembros, traspasa el liderazgo o disuelve si está solo
            if (party.getMemberCount() <= 1) {
                disbandParty(player);
                return true;
            } else {
                party.removeMember(playerUUID);
                PLAYER_TO_PARTY.remove(playerUUID);
                UUID nextLeader = party.getMemberUUIDs().iterator().next();
                String nextName = party.getMemberNames().getOrDefault(nextLeader,
                        Component.translatable("tenseicraft.party.leader_fallback").getString());
                party.setLeader(nextLeader, nextName);

                ServerPlayer nextLeaderPlayer = player.server.getPlayerList().getPlayer(nextLeader);
                Component nextNameComp = (nextLeaderPlayer != null)
                        ? nextLeaderPlayer.getName()
                        : (party.getMemberNames().containsKey(nextLeader)
                        ? Component.literal(party.getMemberNames().get(nextLeader))
                        : Component.translatable("tenseicraft.party.leader_fallback"));

                player.sendSystemMessage(Component.translatable("tenseicraft.party.left_self"));
                PacketDistributor.sendToPlayer(player, new SyncPartyPayload(false, false, "", 0, List.of()));

                broadcastToParty(party, player.server,
                        Component.translatable("tenseicraft.party.leader_left_new_leader", player.getName(), nextNameComp));
                syncPartyToMembers(party, player.server);
                return true;
            }
        } else {
            party.removeMember(playerUUID);
            PLAYER_TO_PARTY.remove(playerUUID);

            player.sendSystemMessage(Component.translatable("tenseicraft.party.left_self"));
            PacketDistributor.sendToPlayer(player, new SyncPartyPayload(false, false, "", 0, List.of()));

            broadcastToParty(party, player.server,
                    Component.translatable("tenseicraft.party.member_left", player.getName()));
            syncPartyToMembers(party, player.server);
            return true;
        }
    }

    public static boolean disbandParty(ServerPlayer leader) {
        UUID leaderUUID = leader.getUUID();
        Party party = getParty(leaderUUID);
        if (party == null || !party.isLeader(leaderUUID)) {
            leader.sendSystemMessage(Component.translatable("tenseicraft.party.only_leader_disband"));
            return false;
        }

        broadcastToParty(party, leader.server,
                Component.translatable("tenseicraft.party.disbanded"));

        for (UUID memberUUID : party.getMemberUUIDs()) {
            PLAYER_TO_PARTY.remove(memberUUID);
            ServerPlayer member = leader.server.getPlayerList().getPlayer(memberUUID);
            if (member != null) {
                PacketDistributor.sendToPlayer(member, new SyncPartyPayload(false, false, "", 0, List.of()));
            }
        }

        PARTIES_BY_ID.remove(party.getPartyId());
        return true;
    }

    public static boolean kickMember(ServerPlayer leader, UUID targetUUID) {
        Party party = getParty(leader.getUUID());
        if (party == null || !party.isLeader(leader.getUUID())) {
            leader.sendSystemMessage(Component.translatable("tenseicraft.party.only_leader_kick"));
            return false;
        }

        if (leader.getUUID().equals(targetUUID)) {
            leader.sendSystemMessage(Component.translatable("tenseicraft.party.cannot_kick_self"));
            return false;
        }

        ServerPlayer targetPlayer = leader.server.getPlayerList().getPlayer(targetUUID);
        Component targetNameComp = (targetPlayer != null)
                ? targetPlayer.getName()
                : (party.getMemberNames().containsKey(targetUUID)
                ? Component.literal(party.getMemberNames().get(targetUUID))
                : Component.translatable("tenseicraft.party.member_fallback"));
        if (party.removeMember(targetUUID)) {
            PLAYER_TO_PARTY.remove(targetUUID);

            if (targetPlayer != null) {
                targetPlayer.sendSystemMessage(Component.translatable("tenseicraft.party.kicked_self"));
                PacketDistributor.sendToPlayer(targetPlayer, new SyncPartyPayload(false, false, "", 0, List.of()));
            }

            broadcastToParty(party, leader.server,
                    Component.translatable("tenseicraft.party.member_kicked", targetNameComp));

            syncPartyToMembers(party, leader.server);
            return true;
        }

        return false;
    }

    /**
     * Retorna todas las entidades aliadas en el radio especificado para el auto-targeteo y soporte.
     * Incluye: al propio jugador, miembros de la party, NPCs contratados (aldeanas/aventureros) y mascotas.
     */
    public static List<LivingEntity> getAllies(ServerPlayer player, double radius) {
        List<LivingEntity> allies = new ArrayList<>();
        allies.add(player);

        Party party = getParty(player.getUUID());
        Set<UUID> alliedPlayerUUIDs = new HashSet<>();
        alliedPlayerUUIDs.add(player.getUUID());

        if (party != null) {
            alliedPlayerUUIDs.addAll(party.getMemberUUIDs());
        }

        // Buscar en la esfera alrededor del jugador
        List<LivingEntity> nearby = player.serverLevel().getEntitiesOfClass(
                LivingEntity.class,
                player.getBoundingBox().inflate(radius),
                e -> e.isAlive() && e != player
        );

        for (LivingEntity entity : nearby) {
            // Otros jugadores de la party
            if (entity instanceof ServerPlayer otherPlayer) {
                if (alliedPlayerUUIDs.contains(otherPlayer.getUUID())) {
                    allies.add(otherPlayer);
                }
            }
            // Aldeanas contratadas
            else if (entity instanceof TownswomanNpcEntity tw) {
                for (UUID ownerUUID : alliedPlayerUUIDs) {
                    ServerPlayer owner = player.server.getPlayerList().getPlayer(ownerUUID);
                    if (owner != null && tw.isHiredBy(owner)) {
                        allies.add(tw);
                        break;
                    }
                }
            }
            // Aventureros contratados
            else if (entity instanceof AdventurerNpcEntity adv) {
                for (UUID ownerUUID : alliedPlayerUUIDs) {
                    ServerPlayer owner = player.server.getPlayerList().getPlayer(ownerUUID);
                    if (owner != null && adv.isHiredBy(owner)) {
                        allies.add(adv);
                        break;
                    }
                }
            }
            // Mascotas domadas
            else if (entity instanceof TamableAnimal pet) {
                if (pet.getOwnerUUID() != null && alliedPlayerUUIDs.contains(pet.getOwnerUUID())) {
                    allies.add(pet);
                }
            }
        }

        return allies;
    }

    /**
     * Resuelve el UUID del jugador dueño o controlador de una entidad (jugador, aventurero contratado, mascota).
     */
    public static UUID getEntityOwnerUUID(Entity entity) {
        if (entity instanceof Player player) {
            return player.getUUID();
        }
        if (entity instanceof AdventurerNpcEntity adv && adv.isHired()) {
            return adv.getHiringPlayerUUID();
        }
        if (entity instanceof TownswomanNpcEntity tw && tw.isHired()) {
            return tw.getHiringPlayerUUID();
        }
        if (entity instanceof TamableAnimal pet && pet.isTame()) {
            return pet.getOwnerUUID();
        }
        return null;
    }

    /**
     * Comprueba si dos entidades son aliadas dentro del sistema de Party (para No Fuego Amigo).
     * Devuelve true si pertenecen al mismo jugador, a la misma party o son compañeros/mascotas aliados.
     */
    public static boolean isAllied(Entity a, Entity b) {
        if (a == null || b == null) {
            return false;
        }
        if (a == b) {
            return true;
        }

        // Mascotas y animales domesticados son siempre aliados entre sí
        if (a instanceof TamableAnimal petA && petA.isTame() && b instanceof TamableAnimal petB && petB.isTame()) {
            return true;
        }

        UUID ownerA = getEntityOwnerUUID(a);
        UUID ownerB = getEntityOwnerUUID(b);

        if (ownerA == null || ownerB == null) {
            return false;
        }

        // Mismo jugador o misma mascota/acompañante del mismo dueño
        if (ownerA.equals(ownerB)) {
            return true;
        }

        // Comprobar si ambos jugadores pertenecen a la misma party
        Party partyA = getParty(ownerA);
        if (partyA != null && partyA.isMember(ownerB)) {
            return true;
        }

        Party partyB = getParty(ownerB);
        return partyB != null && partyB.isMember(ownerA);
    }

    /**
     * Devuelve todos los jugadores conectados del grupo del jugador (incluyéndolo a él mismo).
     * Si no pertenece a ningún grupo, devuelve una lista con solo ese jugador.
     */
    public static List<ServerPlayer> getOnlinePartyMembers(ServerPlayer player) {
        List<ServerPlayer> result = new ArrayList<>();
        if (player == null) return result;
        Party party = getParty(player.getUUID());
        if (party == null || player.server == null) {
            result.add(player);
            return result;
        }
        for (UUID memberUUID : party.getMemberUUIDs()) {
            ServerPlayer sp = player.server.getPlayerList().getPlayer(memberUUID);
            if (sp != null) {
                result.add(sp);
            }
        }
        if (!result.contains(player)) {
            result.add(player);
        }
        return result;
    }

    /**
     * Obtiene los destinatarios de experiencia compartida en el radio especificado.
     * Incluye al jugador, miembros de la party y aventureros aliados contratados.
     */
    public static List<LivingEntity> getPartyXpRecipients(ServerPlayer player, double radius) {
        List<LivingEntity> recipients = new ArrayList<>();
        recipients.add(player);

        Party party = getParty(player.getUUID());
        Set<UUID> alliedPlayerUUIDs = new HashSet<>();
        alliedPlayerUUIDs.add(player.getUUID());

        if (party != null) {
            alliedPlayerUUIDs.addAll(party.getMemberUUIDs());
        }

        List<LivingEntity> nearby = player.serverLevel().getEntitiesOfClass(
                LivingEntity.class,
                player.getBoundingBox().inflate(radius),
                e -> e.isAlive() && e != player
        );

        for (LivingEntity entity : nearby) {
            if (entity instanceof ServerPlayer otherPlayer) {
                if (alliedPlayerUUIDs.contains(otherPlayer.getUUID())) {
                    recipients.add(otherPlayer);
                }
            } else if (entity instanceof AdventurerNpcEntity adv && adv.isHired()) {
                if (adv.getHiringPlayerUUID() != null && alliedPlayerUUIDs.contains(adv.getHiringPlayerUUID())) {
                    recipients.add(adv);
                }
            }
        }

        return recipients;
    }

    public static void broadcastToParty(Party party, MinecraftServer server, Component message) {
        for (UUID memberUUID : party.getMemberUUIDs()) {
            ServerPlayer p = server.getPlayerList().getPlayer(memberUUID);
            if (p != null) {
                p.sendSystemMessage(message);
            }
        }
    }

    public static void syncPartyToMembers(Party party, MinecraftServer server) {
        List<PartyMemberInfo> memberInfos = new ArrayList<>();
        int totalRankPoints = 0;
        int count = 0;

        // 1. Jugadores miembros y acompañantes procesados en una sola pasada
        for (UUID memberUUID : party.getMemberUUIDs()) {
            ServerPlayer p = server.getPlayerList().getPlayer(memberUUID);
            if (p != null) {
                PlayerRpgData data = p.getData(ModAttachments.PLAYER_RPG_DATA);
                String rankStr;
                if (data != null && data.isGuildRegistered()) {
                    rankStr = data.getRank().getBadge().getString();
                    totalRankPoints += data.getRank().getIndex();
                } else {
                    rankStr = Component.translatable(party.isLeader(memberUUID)
                            ? "tenseicraft.party.role.leader"
                            : "tenseicraft.party.role.member").getString();
                    totalRankPoints += AdventurerRank.F.getIndex();
                }
                count++;

                float curMana = (data != null) ? data.getCurrentMana(p) : 0.0f;
                float maxMana = (data != null) ? data.getMaxMana(p) : 0.0f;

                memberInfos.add(new PartyMemberInfo(
                        memberUUID,
                        p.getName().getString(),
                        p.getHealth(),
                        p.getMaxHealth(),
                        curMana,
                        maxMana,
                        false,
                        rankStr
                ));

                // Escaneo espacial de acompañantes (unificado para memberInfos y cálculo de rango)
                List<LivingEntity> nearbyCompanions = p.serverLevel().getEntitiesOfClass(
                        LivingEntity.class,
                        p.getBoundingBox().inflate(48),
                        e -> (e instanceof TownswomanNpcEntity tw && tw.isHiredBy(p))
                                || (e instanceof AdventurerNpcEntity adv && adv.isHiredBy(p))
                );

                for (LivingEntity comp : nearbyCompanions) {
                    if (comp instanceof AdventurerNpcEntity adv) {
                        totalRankPoints += adv.getRank().getIndex();
                        count++;
                    }
                    String role = Component.translatable((comp instanceof TownswomanNpcEntity)
                            ? "tenseicraft.party.role.vassal"
                            : "tenseicraft.party.role.escort").getString();
                    memberInfos.add(new PartyMemberInfo(
                            comp.getUUID(),
                            comp.getDisplayName().getString(),
                            comp.getHealth(),
                            comp.getMaxHealth(),
                            0.0f,
                            0.0f,
                            true,
                            "§a" + role
                    ));
                }
            } else {
                String offlineLabel = Component.translatable("tenseicraft.party.offline").getString();
                memberInfos.add(new PartyMemberInfo(
                        memberUUID,
                        party.getMemberNames().getOrDefault(memberUUID, offlineLabel),
                        0.0f,
                        20.0f,
                        0.0f,
                        0.0f,
                        false,
                        "§7" + offlineLabel
                ));
            }
        }

        // Calcular rango promedio del grupo directamente sin redundancia
        int avgRank = (count > 0) ? (int) Math.round((double) totalRankPoints / count) : AdventurerRank.F.getIndex();
        AdventurerRank partyRank = AdventurerRank.fromIndex(avgRank);

        // Enviar paquete sincronizado a cada miembro
        for (UUID memberUUID : party.getMemberUUIDs()) {
            ServerPlayer p = server.getPlayerList().getPlayer(memberUUID);
            if (p != null) {
                boolean isLeader = party.isLeader(memberUUID);
                PacketDistributor.sendToPlayer(p, new SyncPartyPayload(true, isLeader, party.getLeaderName(), partyRank.getIndex(), memberInfos));
            }
        }
    }

    public static AdventurerRank calculatePartyRank(Party party, MinecraftServer server) {
        if (party == null || server == null) return AdventurerRank.F;

        int totalRankPoints = 0;
        int count = 0;

        for (UUID memberUUID : party.getMemberUUIDs()) {
            ServerPlayer p = server.getPlayerList().getPlayer(memberUUID);
            if (p != null) {
                PlayerRpgData data = p.getData(ModAttachments.PLAYER_RPG_DATA);
                if (data != null && data.isGuildRegistered()) {
                    totalRankPoints += data.getRank().getIndex();
                } else {
                    totalRankPoints += AdventurerRank.F.getIndex();
                }
                count++;

                List<AdventurerNpcEntity> companions = p.serverLevel().getEntitiesOfClass(
                        AdventurerNpcEntity.class,
                        p.getBoundingBox().inflate(48),
                        adv -> adv.isHiredBy(p)
                );
                for (AdventurerNpcEntity adv : companions) {
                    totalRankPoints += adv.getRank().getIndex();
                    count++;
                }
            }
        }

        if (count == 0) return AdventurerRank.F;
        int avg = (int) Math.round((double) totalRankPoints / count);
        return AdventurerRank.fromIndex(avg);
    }

    /**
     * Sincronización periódica de vida y miembros cada 20 ticks (1 segundo).
     */
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % 20 != 0 || PARTIES_BY_ID.isEmpty()) return;

        MinecraftServer server = event.getServer();
        for (Party party : PARTIES_BY_ID.values()) {
            syncPartyToMembers(party, server);
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PENDING_INVITES.remove(player.getUUID());
        }
    }
}

