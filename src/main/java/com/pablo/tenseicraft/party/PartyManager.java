package com.pablo.tenseicraft.party;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.entities.AdventurerNpcEntity;
import com.pablo.tenseicraft.entities.AliceNpcEntity;
import com.pablo.tenseicraft.entities.SpiritualReaperEntity;
import com.pablo.tenseicraft.guild.GuildFieldOps;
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
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.*;

@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public class PartyManager {

    private static final Map<UUID, Party> PARTIES_BY_ID = new HashMap<>();
    private static final Map<UUID, UUID> PLAYER_TO_PARTY = new HashMap<>();
    private static final Map<UUID, UUID> PENDING_INVITES = new HashMap<>(); // targetUUID -> leaderUUID
    private static final Map<UUID, UUID> COMPANION_TO_PARTY = new HashMap<>(); // entityUUID -> partyId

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

        leader.sendSystemMessage(Component.translatable("tenseicraft.party.created.header").withStyle(ChatFormatting.BOLD));
        leader.sendSystemMessage(Component.translatable("tenseicraft.party.created.hint"));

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

        Party targetParty = getParty(target.getUUID());
        if (targetParty != null && targetParty.getMemberCount() > 1) {
            leader.sendSystemMessage(Component.translatable("tenseicraft.party.target_already_in_party", target.getName()));
            return false;
        }

        if (party.getTotalCount() >= Party.MAX_MEMBERS) {
            leader.sendSystemMessage(Component.translatable("tenseicraft.party.max_members_reached", Party.MAX_MEMBERS));
            return false;
        }

        PENDING_INVITES.put(target.getUUID(), leader.getUUID());

        leader.sendSystemMessage(Component.translatable("tenseicraft.party.invite_sent", target.getName()));

        target.sendSystemMessage(Component.translatable("tenseicraft.party.invite_received", leader.getName()));
        target.sendSystemMessage(Component.translatable("tenseicraft.party.invite_accept_hint"));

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

        // Quien estaba solo con sus compañeros NPC entra con ellos, si caben
        Party ownParty = getParty(targetUUID);
        if (ownParty == party) {
            target.sendSystemMessage(Component.translatable("tenseicraft.party.already_in_party"));
            return false;
        }
        List<Party.Companion> carried = new ArrayList<>();
        if (ownParty != null) {
            if (ownParty.getMemberCount() > 1) {
                target.sendSystemMessage(Component.translatable("tenseicraft.party.already_in_party"));
                return false;
            }
            int needed = 1 + ownParty.getCompanions().size();
            if (party.getTotalCount() + needed > Party.MAX_MEMBERS) {
                target.sendSystemMessage(Component.translatable("tenseicraft.party.cannot_join_companions",
                        Party.MAX_MEMBERS, ownParty.getCompanions().size()));
                return false;
            }
            carried.addAll(ownParty.getCompanions().values());
            dissolveQuietly(ownParty, target.server);
        }

        if (party.addMember(targetUUID, target.getName().getString())) {
            PLAYER_TO_PARTY.put(targetUUID, party.getPartyId());
            party.setAutoCreated(false);
            for (Party.Companion c : carried) {
                party.putCompanion(c);
                COMPANION_TO_PARTY.put(c.entityUUID(), party.getPartyId());
            }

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
                dropCompanionsOf(party, playerUUID);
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
            dropCompanionsOf(party, playerUUID);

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

        dissolveQuietly(party, leader.server);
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
            dropCompanionsOf(party, targetUUID);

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

    // =========================================================================
    // Compañeros NPC dentro del grupo
    // =========================================================================

    /** Deshace un grupo sin anunciarlo por el chat (los compañeros siguen contratados). */
    private static void dissolveQuietly(Party party, MinecraftServer server) {
        for (UUID memberUUID : party.getMemberUUIDs()) {
            PLAYER_TO_PARTY.remove(memberUUID);
            ServerPlayer member = server.getPlayerList().getPlayer(memberUUID);
            if (member != null) {
                PacketDistributor.sendToPlayer(member, new SyncPartyPayload(false, false, "", 0, List.of()));
            }
        }
        for (UUID compId : party.getCompanions().keySet()) {
            COMPANION_TO_PARTY.remove(compId);
        }
        PARTIES_BY_ID.remove(party.getPartyId());
    }

    private static void dropCompanionsOf(Party party, UUID ownerUUID) {
        for (Party.Companion c : party.removeCompanionsOf(ownerUUID)) {
            COMPANION_TO_PARTY.remove(c.entityUUID());
        }
    }

    /** Dueño de un compañero NPC activo (contratado, escoltando o reclutado), o null. */
    @Nullable
    public static UUID companionOwner(Entity entity) {
        if (entity == null || !entity.isAlive()) return null;
        if (entity instanceof AdventurerNpcEntity adv && adv.isHired()) return adv.getHiringPlayerUUID();
        if (entity instanceof SpiritualReaperEntity reaper && reaper.isRecruited()) return reaper.getRecruiterUUID();
        if (entity instanceof AliceNpcEntity alice) return alice.getEscortOwnerUUID();
        if (entity instanceof com.pablo.tenseicraft.entities.StoryCompanion sc && sc.isRecruitedCompanion()) {
            return sc.getCompanionOwnerUuid();
        }
        return null;
    }

    /** El NPC de una misión de escolta del gremio o de la corte: puede ocupar la 5.ª plaza. */
    public static boolean isEscortMissionNpc(Entity entity) {
        return entity != null && "escort".equals(entity.getPersistentData().getString(GuildFieldOps.TAG_ROLE));
    }

    /** ¿Cabe un compañero más en el grupo de este jugador (o en el que se le crearía)? */
    public static boolean hasRoomForCompanion(ServerPlayer owner, boolean escort) {
        Party party = getParty(owner.getUUID());
        return party == null || party.hasRoomForCompanion(escort);
    }

    /**
     * Mete al compañero en el grupo del jugador; si el jugador no tenía grupo, se crea uno.
     *
     * @param force si es true entra aunque el grupo esté lleno (compañeros que ya estaban antes de reiniciar)
     * @return false si no cabía
     */
    public static boolean addCompanion(ServerPlayer owner, LivingEntity companion, boolean force) {
        UUID compId = companion.getUUID();
        Party party = getParty(owner.getUUID());
        if (party != null && party.hasCompanion(compId)) return true;
        boolean escort = isEscortMissionNpc(companion);
        if (party != null && !force && !party.hasRoomForCompanion(escort)) {
            owner.sendSystemMessage(Component.translatable("tenseicraft.party.companion_full", Party.MAX_MEMBERS));
            return false;
        }
        // Un compañero solo puede estar en un grupo
        removeCompanion(compId, owner.server);
        if (party == null) {
            party = new Party(owner.getUUID(), owner.getName().getString());
            party.setAutoCreated(true);
            PARTIES_BY_ID.put(party.getPartyId(), party);
            PLAYER_TO_PARTY.put(owner.getUUID(), party.getPartyId());
            if (!force) {
                owner.sendSystemMessage(Component.translatable("tenseicraft.party.auto_created", companion.getDisplayName()));
            }
        }
        party.putCompanion(new Party.Companion(compId, owner.getUUID(), companion.getDisplayName().getString(), escort));
        COMPANION_TO_PARTY.put(compId, party.getPartyId());
        if (!force) {
            broadcastToParty(party, owner.server, Component.translatable("tenseicraft.party.companion_joined",
                    companion.getDisplayName(), owner.getName()));
        }
        syncPartyToMembers(party, owner.server);
        return true;
    }

    /** Saca a un compañero NPC de su grupo; si el grupo automático queda solo con su jugador, se disuelve. */
    public static void removeCompanion(UUID compId, MinecraftServer server) {
        UUID partyId = COMPANION_TO_PARTY.remove(compId);
        Party party = partyId == null ? null : PARTIES_BY_ID.get(partyId);
        if (party == null) return;
        Party.Companion c = party.removeCompanion(compId);
        if (c != null) {
            broadcastToParty(party, server, Component.translatable("tenseicraft.party.companion_left", c.name()));
        }
        if (party.isAutoCreated() && party.getMemberCount() <= 1 && party.getCompanions().isEmpty()) {
            dissolveQuietly(party, server);
        } else {
            syncPartyToMembers(party, server);
        }
    }

    @Nullable
    private static LivingEntity findLoaded(MinecraftServer server, UUID id) {
        for (var level : server.getAllLevels()) {
            Entity e = level.getEntity(id);
            if (e instanceof LivingEntity living) return living;
        }
        return null;
    }

    /** Quita a los compañeros que ya no siguen a nadie (contrato vencido, despedidos, muertos). */
    private static void reconcileCompanions(Party party, MinecraftServer server) {
        for (Party.Companion c : new ArrayList<>(party.getCompanions().values())) {
            LivingEntity e = findLoaded(server, c.entityUUID());
            if (e == null) continue; // Descargado (otra dimensión o lejos): se conserva
            UUID owner = companionOwner(e);
            if (owner == null || !owner.equals(c.ownerUUID())) {
                removeCompanion(c.entityUUID(), server);
            }
        }
    }

    /** Un compañero guardado en disco vuelve a cargarse: entra en el grupo de su dueño si está conectado. */
    @SubscribeEvent
    public static void onCompanionJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof LivingEntity living)) return;
        UUID owner = companionOwner(living);
        if (owner == null || COMPANION_TO_PARTY.containsKey(living.getUUID())) return;
        ServerPlayer player = event.getLevel().getServer() == null ? null
                : event.getLevel().getServer().getPlayerList().getPlayer(owner);
        if (player != null) addCompanion(player, living, true);
    }

    @SubscribeEvent
    public static void onCompanionDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide() || event.getEntity().level().getServer() == null) return;
        if (COMPANION_TO_PARTY.containsKey(event.getEntity().getUUID())) {
            removeCompanion(event.getEntity().getUUID(), event.getEntity().level().getServer());
        }
    }

    /** Al conectarse, sus compañeros ya cargados vuelven a su grupo (los grupos no sobreviven a un reinicio). */
    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        for (var level : player.server.getAllLevels()) {
            for (Entity e : level.getAllEntities()) {
                if (e instanceof LivingEntity living && player.getUUID().equals(companionOwner(living))) {
                    addCompanion(player, living, true);
                }
            }
        }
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
            // Segadores reclutados y Alice escoltando
            else if (entity instanceof SpiritualReaperEntity || entity instanceof AliceNpcEntity) {
                UUID owner = companionOwner(entity);
                if (owner != null && alliedPlayerUUIDs.contains(owner)) {
                    allies.add(entity);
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
        if (entity instanceof SpiritualReaperEntity || entity instanceof AliceNpcEntity) {
            return companionOwner(entity);
        }
        if (entity instanceof TamableAnimal pet && pet.isTame()) {
            return pet.getOwnerUUID();
        }
        // Invocaciones Sombrías: pertenecen a quien las llamó (y por tanto a su Party)
        if (entity instanceof com.pablo.tenseicraft.entities.ShadowSummonEntity summon) {
            return summon.getOwnerUUID();
        }
        // Compañeros de historia únicos (Kaelen y Erika)
        if (entity instanceof com.pablo.tenseicraft.entities.StoryCompanion sc && sc.isRecruitedCompanion()) {
            return sc.getCompanionOwnerUuid();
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

    /** Última posición conocida de cada compañero NPC, para seguir mostrándolo en el minimapa cuando se descarga. */
    private static final Map<UUID, Object[]> COMPANION_LAST_POS = new java.util.concurrent.ConcurrentHashMap<>();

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
                        rankStr,
                        true,
                        p.getX(),
                        p.getZ(),
                        p.level().dimension().location().toString()
                ));

                // Compañeros NPC del grupo que siguen a este jugador, y vasallas cercanas (no ocupan plaza)
                List<LivingEntity> nearbyCompanions = new ArrayList<>(p.serverLevel().getEntitiesOfClass(
                        LivingEntity.class,
                        p.getBoundingBox().inflate(48),
                        e -> e instanceof TownswomanNpcEntity tw && tw.isHiredBy(p)
                ));
                for (Party.Companion c : party.getCompanions().values()) {
                    if (!c.ownerUUID().equals(memberUUID)) continue;
                    LivingEntity loaded = findLoaded(server, c.entityUUID());
                    if (loaded != null) {
                        nearbyCompanions.add(loaded);
                    } else {
                        Object[] last = COMPANION_LAST_POS.get(c.entityUUID());
                        String farLabel = "§7" + Component.translatable("tenseicraft.party.role.far").getString();
                        memberInfos.add(last != null
                                ? new PartyMemberInfo(c.entityUUID(), c.name(), 0.0f, 20.0f, 0.0f, 0.0f, true, farLabel,
                                        true, (Double) last[0], (Double) last[1], (String) last[2])
                                : new PartyMemberInfo(c.entityUUID(), c.name(), 0.0f, 20.0f, 0.0f, 0.0f, true, farLabel));
                    }
                }

                for (LivingEntity comp : nearbyCompanions) {
                    if (comp instanceof AdventurerNpcEntity adv) {
                        totalRankPoints += adv.getRank().getIndex();
                        count++;
                    } else if (comp instanceof com.pablo.tenseicraft.entities.StoryCompanion sc) {
                        totalRankPoints += sc.getStoryRank().getIndex();
                        count++;
                    }
                    boolean isStoryDowned = comp instanceof com.pablo.tenseicraft.entities.StoryCompanion sc && sc.isDowned();
                    String roleKey = isStoryDowned ? "tenseicraft.party.role.downed"
                            : comp instanceof com.pablo.tenseicraft.entities.StoryCompanion ? "tenseicraft.party.role.story"
                            : comp instanceof TownswomanNpcEntity ? "tenseicraft.party.role.vassal"
                            : isEscortMissionNpc(comp) ? "tenseicraft.party.role.escort_mission"
                            : comp instanceof SpiritualReaperEntity ? "tenseicraft.party.role.reaper"
                            : comp instanceof AliceNpcEntity ? "tenseicraft.party.role.support"
                            : "tenseicraft.party.role.escort";
                    String role = Component.translatable(roleKey).getString();
                    if (comp instanceof AdventurerNpcEntity) {
                        role += " · " + com.pablo.tenseicraft.entities.ai.CompanionTactics.roleOf(comp).displayName().getString();
                    }
                    String roleColor = isStoryDowned ? "§c"
                            : comp instanceof com.pablo.tenseicraft.entities.StoryCompanion ? "§b" : "§a";
                    float compMana = isStoryDowned
                            ? ((com.pablo.tenseicraft.entities.StoryCompanion) comp).getReviveProgressTicks()
                            : 0.0f;
                    float compMaxMana = isStoryDowned
                            ? (float) com.pablo.tenseicraft.entities.StoryCompanion.REVIVE_DURATION_TICKS
                            : 0.0f;
                    String compDim = comp.level().dimension().location().toString();
                    COMPANION_LAST_POS.put(comp.getUUID(), new Object[]{comp.getX(), comp.getZ(), compDim});
                    memberInfos.add(new PartyMemberInfo(
                            comp.getUUID(),
                            comp.getDisplayName().getString(),
                            comp.getHealth(),
                            comp.getMaxHealth(),
                            compMana,
                            compMaxMana,
                            true,
                            roleColor + role,
                            true,
                            comp.getX(),
                            comp.getZ(),
                            compDim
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
        for (Party party : new ArrayList<>(PARTIES_BY_ID.values())) {
            reconcileCompanions(party, server);
            if (PARTIES_BY_ID.containsKey(party.getPartyId())) {
                syncPartyToMembers(party, server);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PENDING_INVITES.remove(player.getUUID());
        }
    }
}

