package com.pablo.tenseicraft.party;

import java.util.*;

public class Party {
    private final UUID partyId;
    private UUID leaderUUID;
    private String leaderName;
    private final Set<UUID> memberUUIDs = new LinkedHashSet<>();
    private final Map<UUID, String> memberNames = new HashMap<>();
    /** Compañeros NPC (aventureros contratados, escoltas, segadores reclutados, Alice): cuentan para el límite. */
    private final Map<UUID, Companion> companions = new LinkedHashMap<>();
    /** Grupo creado solo porque alguien se unió a un jugador sin grupo: se disuelve cuando vuelve a quedar solo. */
    private boolean autoCreated;

    /** Un compañero NPC del grupo y el jugador al que sigue. Las escoltas pueden ocupar una 5.ª plaza. */
    public record Companion(UUID entityUUID, UUID ownerUUID, String name, boolean escort) {}

    public Party(UUID leaderUUID, String leaderName) {
        this.partyId = UUID.randomUUID();
        this.leaderUUID = leaderUUID;
        this.leaderName = leaderName;
        this.memberUUIDs.add(leaderUUID);
        this.memberNames.put(leaderUUID, leaderName);
    }

    public UUID getPartyId() {
        return partyId;
    }

    public UUID getLeaderUUID() {
        return leaderUUID;
    }

    public void setLeader(UUID newLeader, String name) {
        this.leaderUUID = newLeader;
        this.leaderName = name;
    }

    public String getLeaderName() {
        return leaderName;
    }

    public Set<UUID> getMemberUUIDs() {
        return Collections.unmodifiableSet(memberUUIDs);
    }

    public Map<UUID, String> getMemberNames() {
        return Collections.unmodifiableMap(memberNames);
    }

    public static final int MAX_MEMBERS = 4;
    /** Plaza extra que solo puede ocupar el NPC de una misión de escolta. */
    public static final int MAX_WITH_ESCORT = 5;

    public boolean isLeader(UUID playerUUID) {
        return leaderUUID.equals(playerUUID);
    }

    public boolean isMember(UUID playerUUID) {
        return memberUUIDs.contains(playerUUID);
    }

    public boolean addMember(UUID playerUUID, String name) {
        if (getTotalCount() >= MAX_MEMBERS) {
            return false; // Límite máximo de 4 miembros por grupo de aventura
        }
        memberNames.put(playerUUID, name);
        return memberUUIDs.add(playerUUID);
    }

    public boolean removeMember(UUID playerUUID) {
        memberNames.remove(playerUUID);
        return memberUUIDs.remove(playerUUID);
    }

    public int getMemberCount() {
        return memberUUIDs.size();
    }

    /** Jugadores más compañeros NPC. */
    public int getTotalCount() {
        return memberUUIDs.size() + companions.size();
    }

    public boolean hasRoomForCompanion(boolean escort) {
        if (escort) return getTotalCount() < MAX_WITH_ESCORT;
        int nonEscort = memberUUIDs.size();
        for (Companion c : companions.values()) {
            if (!c.escort()) nonEscort++;
        }
        // La plaza de la escolta no se puede usar para un compañero normal
        return nonEscort < MAX_MEMBERS && getTotalCount() < MAX_WITH_ESCORT;
    }

    public Map<UUID, Companion> getCompanions() {
        return Collections.unmodifiableMap(companions);
    }

    public boolean hasCompanion(UUID entityUUID) {
        return companions.containsKey(entityUUID);
    }

    void putCompanion(Companion companion) {
        companions.put(companion.entityUUID(), companion);
    }

    Companion removeCompanion(UUID entityUUID) {
        return companions.remove(entityUUID);
    }

    /** Quita los compañeros de un jugador (cuando ese jugador deja el grupo) y los devuelve. */
    List<Companion> removeCompanionsOf(UUID ownerUUID) {
        List<Companion> removed = new ArrayList<>();
        companions.values().removeIf(c -> {
            if (c.ownerUUID().equals(ownerUUID)) {
                removed.add(c);
                return true;
            }
            return false;
        });
        return removed;
    }

    public boolean isAutoCreated() {
        return autoCreated;
    }

    void setAutoCreated(boolean autoCreated) {
        this.autoCreated = autoCreated;
    }
}

