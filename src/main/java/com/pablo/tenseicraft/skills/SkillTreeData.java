package com.pablo.tenseicraft.skills;

import net.minecraft.nbt.CompoundTag;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Estado del árbol de habilidades de un jugador (va dentro de PlayerRpgData, bajo la clave "SkillTree").
 * Los niveles de Maestría no se guardan aquí: siguen en PlayerRpgData.
 */
public class SkillTreeData {

    private boolean awakened;
    /** Nivel actual de cada nodo (incluye el nivel I regalado por el desbloqueo). */
    private final Map<String, Integer> levels = new HashMap<>();
    /** Nodos desbloqueados por hazaña o NPC (su nivel I es gratis). */
    private final Set<String> unlocked = new HashSet<>();
    /** Nodos pasivos temporalmente desactivados por el jugador desde el árbol de habilidades. */
    private final Set<String> disabledNodes = new HashSet<>();
    /** Contadores de hazañas. */
    private final Map<String, Integer> deeds = new HashMap<>();
    private int respecCount;
    /** Puntos extra (solo para pruebas: /tc test skills points). */
    private int bonusPoints;
    /** Ya vio la cinemática de bienvenida (no se borra con reset). */
    private boolean introSeen;
    /** Id de la Senda elegida ("" = ninguna). */
    private String senda = "";
    /** Id de la Habilidad Única sorteada ("" = ninguna). */
    private String unique = "";
    /** Rama elegida en rango C ("" = sin elegir, "a" o "b"). La Ofrenda la borra. */
    private String uniqueBranch = "";
    /** Ofrendas a los dioses ya pagadas (sube el precio de la siguiente). */
    private int offerings;

    public boolean isAwakened() { return awakened; }
    public void setAwakened(boolean awakened) { this.awakened = awakened; }

    public int getLevel(String nodeId) { return levels.getOrDefault(nodeId, 0); }
    public void setLevel(String nodeId, int level) {
        if (level <= 0) levels.remove(nodeId);
        else levels.put(nodeId, level);
    }

    public boolean isUnlockedFlag(String nodeId) { return unlocked.contains(nodeId); }
    public boolean addUnlockedFlag(String nodeId) { return unlocked.add(nodeId); }

    public boolean isDisabled(String nodeId) { return nodeId != null && disabledNodes.contains(nodeId); }
    public void setDisabled(String nodeId, boolean disabled) {
        if (nodeId == null || nodeId.isEmpty()) return;
        if (disabled) disabledNodes.add(nodeId);
        else disabledNodes.remove(nodeId);
    }
    public boolean toggleDisabled(String nodeId) {
        if (nodeId == null || nodeId.isEmpty()) return false;
        if (disabledNodes.contains(nodeId)) {
            disabledNodes.remove(nodeId);
            return false;
        }
        disabledNodes.add(nodeId);
        return true;
    }

    public int getDeed(String key) { return deeds.getOrDefault(key, 0); }
    public void setDeed(String key, int value) { deeds.put(key, Math.max(0, value)); }

    public int getRespecCount() { return respecCount; }
    public void setRespecCount(int respecCount) { this.respecCount = Math.max(0, respecCount); }

    public String getSenda() { return senda; }
    public void setSenda(String senda) { this.senda = senda == null ? "" : senda; }
    public String getUnique() { return unique; }
    public void setUnique(String unique) { this.unique = unique == null ? "" : unique; }
    public String getUniqueBranch() { return uniqueBranch; }
    public void setUniqueBranch(String branch) { this.uniqueBranch = branch == null ? "" : branch; }
    public int getOfferings() { return offerings; }
    public void setOfferings(int offerings) { this.offerings = Math.max(0, offerings); }

    public boolean isIntroSeen() { return introSeen; }
    public void setIntroSeen(boolean introSeen) { this.introSeen = introSeen; }

    public int getBonusPoints() { return bonusPoints; }
    public void setBonusPoints(int bonusPoints) { this.bonusPoints = Math.max(0, bonusPoints); }

    public Map<String, Integer> levelsView() { return levels; }

    public void reset() {
        awakened = false;
        levels.clear();
        unlocked.clear();
        disabledNodes.clear();
        deeds.clear();
        respecCount = 0;
        bonusPoints = 0;
        senda = "";
        unique = "";
        uniqueBranch = "";
        offerings = 0;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("Awakened", awakened);
        CompoundTag lv = new CompoundTag();
        levels.forEach(lv::putInt);
        tag.put("Levels", lv);
        CompoundTag un = new CompoundTag();
        unlocked.forEach(id -> un.putBoolean(id, true));
        tag.put("Unlocked", un);
        CompoundTag dis = new CompoundTag();
        disabledNodes.forEach(id -> dis.putBoolean(id, true));
        tag.put("DisabledNodes", dis);
        CompoundTag dd = new CompoundTag();
        deeds.forEach(dd::putInt);
        tag.put("Deeds", dd);
        tag.putInt("Respecs", respecCount);
        tag.putInt("Bonus", bonusPoints);
        tag.putBoolean("IntroSeen", introSeen);
        tag.putString("Senda", senda);
        tag.putString("Unique", unique);
        tag.putString("UniqueBranch", uniqueBranch);
        tag.putInt("Offerings", offerings);
        return tag;
    }

    public void load(CompoundTag tag) {
        reset();
        awakened = tag.getBoolean("Awakened");
        CompoundTag lv = tag.getCompound("Levels");
        for (String k : lv.getAllKeys()) levels.put(k, lv.getInt(k));
        CompoundTag un = tag.getCompound("Unlocked");
        unlocked.addAll(un.getAllKeys());
        CompoundTag dis = tag.getCompound("DisabledNodes");
        disabledNodes.addAll(dis.getAllKeys());
        CompoundTag dd = tag.getCompound("Deeds");
        for (String k : dd.getAllKeys()) deeds.put(k, dd.getInt(k));
        respecCount = tag.getInt("Respecs");
        bonusPoints = tag.getInt("Bonus");
        introSeen = tag.getBoolean("IntroSeen");
        senda = tag.getString("Senda");
        unique = tag.getString("Unique");
        uniqueBranch = tag.getString("UniqueBranch");
        offerings = tag.getInt("Offerings");
    }
}
