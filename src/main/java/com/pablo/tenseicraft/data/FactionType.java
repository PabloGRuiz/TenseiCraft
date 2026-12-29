package com.pablo.tenseicraft.data;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * Representa las 4 facciones/sendas principales de progresión en TenseiCraft:
 * - Gremio de Aventureros (Maestro del Gremio)
 * - Segadores Espirituales (Alice — cacerías de Voidborns en el Abismo desde Rango A)
 * - Magos de la Corte (Hechicero Anciano — cacería de Magos Fugitivos de Iron's Spells)
 * - Heraldos de los Dioses (Dios Patrón — encargos divinos y afinidad 0..200)
 */
public enum FactionType {
    ADVENTURERS_GUILD(
            "guild",
            "Gremio de Aventureros",
            "⚔",
            ChatFormatting.GOLD,
            0xFFD4AF37,
            "Maestro del Gremio",
            "Contratos rotativos de 1 hora y encargos del Gremio para proteger asentamientos.",
            750
    ),
    SPIRITUAL_REAPERS(
            "reapers",
            "Segadores Espirituales",
            "☠",
            ChatFormatting.DARK_PURPLE,
            0xFFA855F7,
            "Alice (Rango A+ — Abismo)",
            "Orden sombría dedicada a purgar Voidborns y anomalías del Abismo.",
            500
    ),
    COURT_MAGES(
            "court",
            "Magos de la Corte",
            "✦",
            ChatFormatting.AQUA,
            0xFF60A5FA,
            "Rufus",
            "Élite arcana que custodia los grimorios y persigue magos fugitivos.",
            500
    ),
    HERALDS_OF_GODS(
            "heralds",
            "Heraldos de los Dioses",
            "⚡",
            ChatFormatting.YELLOW,
            0xFFFACC15,
            "Dios Patrón Olímpico",
            "Fieles devotos que responden al llamado astral y cazan criaturas impuras.",
            500
    );

    private final String id;
    private final String displayName;
    private final String icon;
    private final ChatFormatting color;
    private final int accentColor;
    private final String emissary;
    private final String description;
    private final int maxStanding;

    FactionType(String id, String displayName, String icon, ChatFormatting color,
                int accentColor, String emissary, String description, int maxStanding) {
        this.id = id;
        this.displayName = displayName;
        this.icon = icon;
        this.color = color;
        this.accentColor = accentColor;
        this.emissary = emissary;
        this.description = description;
        this.maxStanding = maxStanding;
    }

    public String getId() {
        return id;
    }

    public MutableComponent getDisplayNameComponent() {
        return Component.translatable("tenseicraft.faction." + id + ".name");
    }

    public String getDisplayName() {
        return getDisplayNameComponent().getString();
    }

    public String getIcon() {
        return icon;
    }

    public ChatFormatting getColor() {
        return color;
    }

    public int getAccentColor() {
        return accentColor;
    }

    public MutableComponent getEmissaryComponent() {
        return Component.translatable("tenseicraft.faction." + id + ".emissary");
    }

    public MutableComponent getDescriptionComponent() {
        return Component.translatable("tenseicraft.faction." + id + ".desc");
    }

    public String getDescription() {
        return getDescriptionComponent().getString();
    }

    public int getMaxStanding() {
        return maxStanding;
    }

    public MutableComponent getBadge() {
        return Component.literal(icon + " ").append(getDisplayNameComponent()).withStyle(color, ChatFormatting.BOLD);
    }

    public String getRelationTierKey(int standing) {
        if (this == ADVENTURERS_GUILD) {
            int tier = getHierarchyTier(standing);
            return tier > 0 ? ("tenseicraft.faction.guild.tier." + tier) : "tenseicraft.faction.tier.neutral";
        }
        if (this == HERALDS_OF_GODS) {
            if (standing >= 500) return "tenseicraft.faction.heralds.tier.6";
            if (standing >= 300) return "tenseicraft.faction.heralds.tier.5";
            if (standing >= 200) return "tenseicraft.faction.heralds.tier.4";
            if (standing >= 100) return "tenseicraft.faction.heralds.tier.3";
            if (standing >= 50) return "tenseicraft.faction.heralds.tier.2";
            if (standing >= 25) return "tenseicraft.faction.heralds.tier.1";
            return "tenseicraft.faction.heralds.tier.0";
        }
        if (standing >= 400) return switch (this) {
            case SPIRITUAL_REAPERS -> "tenseicraft.faction.reapers.tier.4";
            case COURT_MAGES -> "tenseicraft.faction.court.tier.4";
            default -> "tenseicraft.faction.generic.tier.4";
        };
        if (standing >= 250) return switch (this) {
            case SPIRITUAL_REAPERS -> "tenseicraft.faction.reapers.tier.3";
            case COURT_MAGES -> "tenseicraft.faction.court.tier.3";
            default -> "tenseicraft.faction.generic.tier.3";
        };
        if (standing >= 120) return switch (this) {
            case SPIRITUAL_REAPERS -> "tenseicraft.faction.reapers.tier.2";
            case COURT_MAGES -> "tenseicraft.faction.court.tier.2";
            default -> "tenseicraft.faction.generic.tier.2";
        };
        if (standing >= 25 && this == SPIRITUAL_REAPERS) {
            return "tenseicraft.faction.reapers.tier.1";
        }
        if (standing >= 40) return switch (this) {
            case SPIRITUAL_REAPERS -> "tenseicraft.faction.reapers.tier.1";
            case COURT_MAGES -> "tenseicraft.faction.court.tier.1";
            default -> "tenseicraft.faction.generic.tier.1";
        };
        return "tenseicraft.faction.tier.neutral";
    }

    public MutableComponent getRelationTitleComponent(int standing) {
        return Component.translatable(getRelationTierKey(standing));
    }

    public int getHierarchyTier(int standing) {
        if (this == ADVENTURERS_GUILD) {
            if (standing >= 750) return 7; // Netherita
            if (standing >= 550) return 6; // Diamante
            if (standing >= 400) return 5; // Esmeralda
            if (standing >= 280) return 4; // Oro
            if (standing >= 180) return 3; // Hierro
            if (standing >= 100) return 2; // Cobre
            if (standing >= 40) return 1;  // Carbón
            return 0;
        }
        if (this == HERALDS_OF_GODS) {
            if (standing >= 500) return 6;
            if (standing >= 300) return 5;
            if (standing >= 200) return 4;
            if (standing >= 100) return 3;
            if (standing >= 50) return 2;
            if (standing >= 25) return 1;
            return 0;
        }
        if (standing >= 400) return 4;
        if (standing >= 250) return 3;
        if (standing >= 120) return 2;
        if (standing >= 25 && this == SPIRITUAL_REAPERS) return 1;
        if (standing >= 40) return 1;
        return 0;
    }

    /**
     * Multiplicador de recompensas (Tencs y XP) para misiones del Gremio según el rango mineral (0..7).
     */
    public static float getGuildRewardMultiplier(int guildStanding) {
        return switch (ADVENTURERS_GUILD.getHierarchyTier(guildStanding)) {
            case 1 -> 1.15f; // Carbón
            case 2 -> 1.30f; // Cobre
            case 3 -> 1.50f; // Hierro
            case 4 -> 1.75f; // Oro
            case 5 -> 2.00f; // Esmeralda
            case 6 -> 2.25f; // Diamante
            case 7 -> 2.50f; // Netherita
            default -> 1.00f;
        };
    }

    public MutableComponent getHierarchyBadge(int standing) {
        return Component.literal("[" + icon + " ")
                .append(getRelationTitleComponent(standing))
                .append("]")
                .withStyle(color, ChatFormatting.BOLD);
    }

    /**
     * Determina la facción con mayor progreso de jerarquía del jugador (mínimo Nivel 1 alcanzado).
     * Si el jugador aún no alcanzó un rango de jerarquía en ninguna facción, devuelve {@code null}.
     */
    public static FactionType getPredominantFaction(PlayerRpgData data) {
        return getPredominantFaction(data, false);
    }

    /**
     * Qué título lleva el jugador sobre su nombre: el de mayor jerarquía entre las facciones (Segadores, Corte,
     * Heraldos), que siempre ganan al Gremio. Solo quien no ascendió en ninguna lleva su rango mineral del Gremio.
     */
    public static FactionType getTitleFaction(PlayerRpgData data) {
        FactionType faction = getPredominantFaction(data, true);
        if (faction != null) return faction;
        if (data != null && ADVENTURERS_GUILD.getHierarchyTier(data.getFactionStanding(ADVENTURERS_GUILD)) >= 1) {
            return ADVENTURERS_GUILD;
        }
        return null;
    }

    private static FactionType getPredominantFaction(PlayerRpgData data, boolean excludeGuild) {
        if (data == null) return null;
        FactionType best = null;
        double bestRatio = -1.0D;
        int bestTier = 0;
        int bestStanding = -1;

        for (FactionType faction : values()) {
            if (excludeGuild && faction == ADVENTURERS_GUILD) continue;
            int standing = data.getFactionStanding(faction);
            int tier = faction.getHierarchyTier(standing);
            if (tier < 1) continue;
            double ratio = (double) standing / Math.max(1, faction.getMaxStanding());
            if (ratio > bestRatio + 0.0001D
                    || (Math.abs(ratio - bestRatio) <= 0.0001D && (tier > bestTier || (tier == bestTier && standing > bestStanding)))) {
                best = faction;
                bestRatio = ratio;
                bestTier = tier;
                bestStanding = standing;
            }
        }
        return best;
    }

    public static FactionType fromId(String id) {
        if (id == null || id.isEmpty()) return null;
        for (FactionType f : values()) {
            if (f.id.equalsIgnoreCase(id) || f.name().equalsIgnoreCase(id)) {
                return f;
            }
        }
        return null;
    }
}
