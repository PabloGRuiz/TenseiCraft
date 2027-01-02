package com.pablo.tenseicraft.skills;

import com.pablo.tenseicraft.data.MasteryPerk;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import javax.annotation.Nullable;

/**
 * Nodos de las ramas comunes. Cada nodo se desbloquea (innato, por hazaña o por un NPC) y luego se mejora con puntos.
 * El desbloqueo regala el nivel I; los nodos de Maestría se compran con puntos de Maestría (post nivel 90).
 *
 * <p>Costo de un nivel: {@code nivel + 1} puntos (nivel II = 3, nivel III = 4; un nivel I comprado = 2).</p>
 */
public enum SkillNode {
    // ----- Movimiento -----
    DASH("dash", SkillBranch.MOVEMENT, 3, Unlock.NPC, null, 0, new int[]{0, 2, 4}, 0, 0, null, 0, Items.FEATHER),
    WIND_STEP("wind_step", SkillBranch.MOVEMENT, 2, Unlock.NPC, null, 0, new int[]{3, 3}, 0, 1, "dash", 2, Items.WIND_CHARGE),
    DOUBLE_JUMP("double_jump", SkillBranch.MOVEMENT, 2, Unlock.DEED, "jumps", 100, new int[]{0, 2}, 1, 0, null, 0, Items.RABBIT_FOOT),
    SOFT_FALL("soft_fall", SkillBranch.MOVEMENT, 2, Unlock.DEED, "falls", 50, new int[]{0, 0}, 1, 1, null, 0, Items.LEATHER_BOOTS),
    PERFECT_DODGE("perfect_dodge", SkillBranch.MOVEMENT, 3, Unlock.INNATE, null, 0, new int[]{0, 2, 4}, 2, 0, null, 0, Items.PHANTOM_MEMBRANE),
    MASTERY_REGEN("mastery_regen", SkillBranch.MOVEMENT, MasteryPerk.MAX_RANK, Unlock.MASTERY, null, 0, null, 1, 2, null, 0, Items.HEART_OF_THE_SEA),

    // ----- Combate -----
    PARRY("parry", SkillBranch.COMBAT, 3, Unlock.INNATE, null, 0, new int[]{0, 2, 4}, 0, 0, null, 0, Items.SHIELD),
    COUNTER("counter", SkillBranch.COMBAT, 3, Unlock.DEED, "perfect_parries", 25, new int[]{1, 1, 4}, 0, 1, "parry", 1, Items.IRON_SWORD),
    FIRM_GUARD("firm_guard", SkillBranch.COMBAT, 3, Unlock.DEED, "blocked_damage", 500, new int[]{0, 0, 0}, 1, 0, null, 0, Items.IRON_CHESTPLATE),
    STREAK("streak", SkillBranch.COMBAT, 3, Unlock.DEED, "streak_record", 10, new int[]{0, 3, 3}, 1, 1, null, 0, Items.BLAZE_POWDER),
    CHARGED_STRIKE("charged_strike", SkillBranch.COMBAT, 3, Unlock.NPC, null, 0, new int[]{1, 3, 5}, 2, 0, null, 0, Items.MACE),
    QUICK_HANDS("quick_hands", SkillBranch.COMBAT, 3, Unlock.DEED, "melee_hits", 300, new int[]{0, 0, 3}, 2, 1, null, 0, Items.GOLDEN_SWORD),
    STEADY_AIM("steady_aim", SkillBranch.COMBAT, 3, Unlock.DEED, "arrow_hits", 100, new int[]{0, 0, 3}, 0, 2, null, 0, Items.SPECTRAL_ARROW),
    TOUGH_SKIN("tough_skin", SkillBranch.COMBAT, 3, Unlock.DEED, "damage_taken", 1000, new int[]{0, 2, 4}, 3, 0, null, 0, Items.ARMADILLO_SCUTE),
    LAST_BREATH("last_breath", SkillBranch.COMBAT, 3, Unlock.DEED, "near_death", 10, new int[]{0, 2, 4}, 3, 1, null, 0, Items.GOLDEN_APPLE),
    MASTERY_CRIT("mastery_crit", SkillBranch.COMBAT, MasteryPerk.MAX_RANK, Unlock.MASTERY, null, 0, null, 1, 2, null, 0, Items.NETHERITE_SWORD),

    // ----- Percepción -----
    PERCEPTION("perception", SkillBranch.PERCEPTION, 3, Unlock.NPC, null, 0, new int[]{0, 0, 4}, 0, 0, null, 0, Items.SPYGLASS),
    TRACKING("tracking", SkillBranch.PERCEPTION, 3, Unlock.DEED, "contracts", 5, new int[]{0, 0, 3}, 0, 1, null, 0, Items.COMPASS),
    SILENT_STEP("silent_step", SkillBranch.PERCEPTION, 3, Unlock.DEED, "crouch_blocks", 500, new int[]{0, 0, 0}, 1, 0, null, 0, Items.ECHO_SHARD),
    LOOTER_EYE("looter_eye", SkillBranch.PERCEPTION, 3, Unlock.DEED, "loot_chests", 20, new int[]{0, 0, 4}, 1, 1, null, 0, Items.CHEST),
    DANGER_SENSE("danger_sense", SkillBranch.PERCEPTION, 2, Unlock.DEED, "back_hits", 20, new int[]{0, 0}, 2, 0, null, 0, Items.BELL),
    UNASSUMING("unassuming", SkillBranch.PERCEPTION, 3, Unlock.DEED, "crouch_blocks", 1000, new int[]{0, 2, 4}, 2, 1, null, 0, Items.CARVED_PUMPKIN),
    CALM_MIND("calm_mind", SkillBranch.PERCEPTION, 3, Unlock.DEED, "spells_cast", 100, new int[]{0, 0, 3}, 2, 2, null, 0, Items.ENCHANTED_BOOK),
    MASTERY_MANA("mastery_mana", SkillBranch.PERCEPTION, MasteryPerk.MAX_RANK, Unlock.MASTERY, null, 0, null, 1, 2, null, 0, Items.AMETHYST_SHARD),

    // ----- Senda del Sanador -----
    PURIFY("purify", Senda.HEALER, Kind.ACTIVE, false, 1, 0, 0, Items.MILK_BUCKET),
    HEALING_TOUCH("healing_touch", Senda.HEALER, Kind.ACTIVE, true, 0, 1, 0, Items.GLISTERING_MELON_SLICE),
    BLESSED_HANDS("blessed_hands", Senda.HEALER, Kind.PASSIVE, false, 1, 2, 0, Items.GOLDEN_APPLE),
    REGEN_AURA("regen_aura", Senda.HEALER, Kind.ACTIVE, false, 2, 0, 1, Items.GHAST_TEAR),
    LIGHT_SHIELD("light_shield", Senda.HEALER, Kind.ACTIVE, false, 3, 1, 1, Items.GLOWSTONE_DUST),
    SHARED_GRACE("shared_grace", Senda.HEALER, Kind.PASSIVE, false, 2, 2, 1, Items.EXPERIENCE_BOTTLE),
    VITAL_BOND("vital_bond", Senda.HEALER, Kind.FINAL, false, 5, 1, 2, Items.TOTEM_OF_UNDYING),

    // ----- Senda del Guerrero -----
    EXECUTIONER("executioner", Senda.WARRIOR, Kind.ACTIVE, false, 1, 0, 0, Items.IRON_AXE),
    SHADOW_VEIL("shadow_veil", Senda.WARRIOR, Kind.ACTIVE, true, 0, 1, 0, Items.INK_SAC),
    BLOODTHIRST("bloodthirst", Senda.WARRIOR, Kind.PASSIVE, false, 1, 2, 0, Items.REDSTONE),
    WHIRLWIND("whirlwind", Senda.WARRIOR, Kind.ACTIVE, false, 2, 0, 1, Items.DIAMOND_SWORD),
    CHARGE("charge", Senda.WARRIOR, Kind.ACTIVE, false, 3, 1, 1, Items.GOAT_HORN),
    KILLER_INSTINCT("killer_instinct", Senda.WARRIOR, Kind.PASSIVE, false, 2, 2, 1, Items.SPIDER_EYE),
    SHADOW_DANCE("shadow_dance", Senda.WARRIOR, Kind.FINAL, false, 5, 1, 2, Items.WITHER_ROSE),

    // ----- Senda del Guardián -----
    SHIELD_WALL("shield_wall", Senda.GUARDIAN, Kind.ACTIVE, false, 1, 0, 0, Items.SHIELD),
    TAUNT("taunt", Senda.GUARDIAN, Kind.ACTIVE, true, 0, 1, 0, Items.GOAT_HORN),
    IRON_SKIN("iron_skin", Senda.GUARDIAN, Kind.PASSIVE, false, 1, 2, 0, Items.IRON_INGOT),
    INTERCEPT("intercept", Senda.GUARDIAN, Kind.ACTIVE, false, 2, 0, 1, Items.LEAD),
    BASTION("bastion", Senda.GUARDIAN, Kind.ACTIVE, false, 3, 1, 1, Items.OBSIDIAN),
    THORNS("thorns", Senda.GUARDIAN, Kind.PASSIVE, false, 2, 2, 1, Items.CACTUS),
    LIVING_FORTRESS("living_fortress", Senda.GUARDIAN, Kind.FINAL, false, 5, 1, 2, Items.BEACON),

    // ----- Facción (se pagan desde el nivel I; la pestaña muestra solo las técnicas que tienes) -----
    RES_DURATION("res_duration", FactionTech.RESONANCE, 3, new int[]{0, 0, 4}, 0, Items.CLOCK),
    RES_COOLDOWN("res_cooldown", FactionTech.RESONANCE, 3, new int[]{0, 0, 4}, 1, Items.AMETHYST_CLUSTER),
    RES_ECHO("res_echo", FactionTech.RESONANCE, 2, new int[]{0, 5}, 2, Items.ECHO_SHARD),
    MZ_EXPANSION("mz_expansion", FactionTech.MANA_ZONE, 3, new int[]{0, 0, 4}, 0, Items.ENDER_EYE),
    MZ_POWER("mz_power", FactionTech.MANA_ZONE, 3, new int[]{0, 0, 4}, 1, Items.LAPIS_LAZULI),
    MZ_DOMINION("mz_dominion", FactionTech.MANA_ZONE, 2, new int[]{0, 5}, 2, Items.BEACON),
    BF_DURATION("bf_duration", FactionTech.BLACK_FORM, 3, new int[]{0, 3, 4}, 0, Items.CLOCK),
    BF_POWER("bf_power", FactionTech.BLACK_FORM, 3, new int[]{0, 4, 5}, 1, Items.NETHERITE_SCRAP),
    BF_SILENCE("bf_silence", FactionTech.BLACK_FORM, 2, new int[]{0, 4}, 2, Items.SCULK_SHRIEKER),
    PF_CHARGE("pf_charge", FactionTech.PRIMORDIAL_FURY, 2, new int[]{0, 0}, 0, Items.BLAZE_POWDER),
    PF_DURATION("pf_duration", FactionTech.PRIMORDIAL_FURY, 3, new int[]{0, 0, 4}, 1, Items.CLOCK),
    PF_FINALE("pf_finale", FactionTech.PRIMORDIAL_FURY, 2, new int[]{3, 5}, 2, Items.GOAT_HORN);

    /** RANK: habilidades de Senda, que abre el rango y se compran (salvo la inicial, que llega gratis). */
    public enum Unlock { INNATE, DEED, NPC, MASTERY, RANK, FACTION }

    /** Tipo de habilidad de Senda. */
    public enum Kind { ACTIVE, PASSIVE, FINAL }

    private final String id;
    private final SkillBranch branch;
    private final int maxLevel;
    private final Unlock unlock;
    @Nullable private final String deedKey;
    private final int deedTarget;
    /** Rango mínimo (índice F=0 … A=5) para cada nivel; null en Maestría. */
    @Nullable private final int[] rankForLevel;
    private final int column;
    private final int row;
    @Nullable private final String requiresNode;
    private final int requiresLevel;
    private final Item icon;
    @Nullable private final Senda senda;
    @Nullable private final Kind kind;
    @Nullable private FactionTech factionTech;
    private final boolean starter;

    /** Nodo de Senda: se abre con el rango {@code rank}; la habilidad final tiene un solo nivel. */
    SkillNode(String id, FactionTech tech, int maxLevel, int[] rankForLevel, int column, Item icon) {
        this(id, SkillBranch.FACTION, maxLevel, Unlock.FACTION, null, 0, rankForLevel, column, tech.ordinal(), null, 0, icon,
                null, null, false);
        this.factionTech = tech;
    }

    SkillNode(String id, Senda senda, Kind kind, boolean starter, int rank, int column, int row, Item icon) {
        this(id, SkillBranch.SENDA, kind == Kind.FINAL ? 1 : 3, Unlock.RANK, null, 0,
                kind == Kind.FINAL ? new int[]{rank} : new int[]{rank, rank, Math.min(5, rank + 1)},
                column, row, null, 0, icon, senda, kind, starter);
    }

    SkillNode(String id, SkillBranch branch, int maxLevel, Unlock unlock, @Nullable String deedKey, int deedTarget,
              @Nullable int[] rankForLevel, int column, int row, @Nullable String requiresNode, int requiresLevel, Item icon) {
        this(id, branch, maxLevel, unlock, deedKey, deedTarget, rankForLevel, column, row, requiresNode, requiresLevel, icon,
                null, null, false);
    }

    SkillNode(String id, SkillBranch branch, int maxLevel, Unlock unlock, @Nullable String deedKey, int deedTarget,
              @Nullable int[] rankForLevel, int column, int row, @Nullable String requiresNode, int requiresLevel, Item icon,
              @Nullable Senda senda, @Nullable Kind kind, boolean starter) {
        this.senda = senda;
        this.kind = kind;
        this.starter = starter;
        this.id = id;
        this.branch = branch;
        this.maxLevel = maxLevel;
        this.unlock = unlock;
        this.deedKey = deedKey;
        this.deedTarget = deedTarget;
        this.rankForLevel = rankForLevel;
        this.column = column;
        this.row = row;
        this.requiresNode = requiresNode;
        this.requiresLevel = requiresLevel;
        this.icon = icon;
    }

    public String getId() { return id; }
    public SkillBranch getBranch() { return branch; }
    public int getMaxLevel() { return maxLevel; }
    public Unlock getUnlock() { return unlock; }
    @Nullable public String getDeedKey() { return deedKey; }
    public int getDeedTarget() { return deedTarget; }
    public int getColumn() { return column; }
    public int getRow() { return row; }
    public Item getIcon() { return icon; }
    public boolean isMastery() { return unlock == Unlock.MASTERY; }
    @Nullable public Senda getSenda() { return senda; }
    @Nullable public Kind getKind() { return kind; }
    /** La primera activa de cada Senda: llega gratis al elegirla. */
    public boolean isStarter() { return starter; }
    public boolean isActive() { return kind == Kind.ACTIVE; }
    /** Nodos que cierran una rama (Maestría o habilidad final de Senda). */
    public boolean isCapstone() { return isMastery() || kind == Kind.FINAL; }
    /** ¿El desbloqueo regala el nivel I? (hazaña, NPC, innata o la activa inicial de la Senda). */
    public boolean grantsFreeLevel() { return (unlock != Unlock.RANK && unlock != Unlock.FACTION) || starter; }

    /** Técnica de facción que mejora este nodo (null fuera de la pestaña Facción). */
    @Nullable public FactionTech getFactionTech() { return factionTech; }

    @Nullable
    public SkillNode getRequiredNode() {
        return requiresNode == null ? null : byId(requiresNode);
    }

    public int getRequiredLevel() { return requiresLevel; }

    /** Rango mínimo para tener el nivel indicado (1-based). */
    public int rankRequiredFor(int level) {
        if (rankForLevel == null || level < 1 || level > rankForLevel.length) return 0;
        return rankForLevel[level - 1];
    }

    /** Puntos que cuesta alcanzar este nivel. */
    public static int costOf(int level) {
        return level + 1;
    }

    @Nullable
    public MasteryPerk getMasteryPerk() {
        return switch (this) {
            case MASTERY_REGEN -> MasteryPerk.REGEN;
            case MASTERY_CRIT -> MasteryPerk.CRIT;
            case MASTERY_MANA -> MasteryPerk.MANA;
            default -> null;
        };
    }

    public Component getName() {
        return Component.translatable("tenseicraft.skilltree.node." + id + ".name");
    }

    public String key(String suffix) {
        return "tenseicraft.skilltree.node." + id + "." + suffix;
    }

    @Nullable
    public static SkillNode byId(String id) {
        for (SkillNode n : values()) {
            if (n.id.equals(id)) return n;
        }
        return null;
    }
}
