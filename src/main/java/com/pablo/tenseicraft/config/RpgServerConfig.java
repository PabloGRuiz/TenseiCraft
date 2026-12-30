package com.pablo.tenseicraft.config;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

/**
 * Configuración de balanceo del lado servidor (tenseicraft-server.toml).
 * Permite ajustar progresión, tasas de aparición, recompensas y combate sin recompilar.
 */
public final class RpgServerConfig {

    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.DoubleValue RPG_XP_MULTIPLIER;
    public static final ModConfigSpec.DoubleValue RARE_MOB_OVERWORLD_CHANCE;
    public static final ModConfigSpec.DoubleValue RARE_MOB_NETHER_END_CHANCE;
    public static final ModConfigSpec.DoubleValue IRREGULAR_MOB_CHANCE;
    public static final ModConfigSpec.LongValue BOUNTY_PER_CIVILIAN_KILL;
    public static final ModConfigSpec.LongValue LEO_HUNT_REQUIRED_BOUNTY;
    public static final ModConfigSpec.LongValue LEO_HUNT_COOLDOWN_TICKS;
    public static final ModConfigSpec.BooleanValue HIGH_RANK_EXPLOSIVE_ENABLED;
    public static final ModConfigSpec.DoubleValue HIGH_RANK_EXPLOSION_DAMAGE_MULTIPLIER;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> THREAT_OVERRIDES;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.push("progression");
        RPG_XP_MULTIPLIER = builder
                .comment("Multiplicador global de XP RPG ganada.")
                .defineInRange("rpg_xp_multiplier", 1.0D, 0.1D, 10.0D);
        builder.pop();

        builder.push("mobs");
        RARE_MOB_OVERWORLD_CHANCE = builder
                .comment("Probabilidad de aparición de monstruos Raros (+2 rangos) en Overworld (0.0 a 1.0).")
                .defineInRange("rare_mob_overworld_chance", 0.08D, 0.0D, 1.0D);
        RARE_MOB_NETHER_END_CHANCE = builder
                .comment("Probabilidad de aparición de monstruos Raros (+2 rangos) en Nether/End (0.0 a 1.0).")
                .defineInRange("rare_mob_nether_end_chance", 0.14D, 0.0D, 1.0D);
        IRREGULAR_MOB_CHANCE = builder
                .comment("Probabilidad base de aparición de monstruos Irregulares (0.0 a 1.0).")
                .defineInRange("irregular_mob_chance", 0.05D, 0.0D, 1.0D);
        HIGH_RANK_EXPLOSIVE_ENABLED = builder
                .comment("Habilita los ataques explosivos proyectados de entidades hostiles con rango superior a A.")
                .define("high_rank_explosive_enabled", true);
        HIGH_RANK_EXPLOSION_DAMAGE_MULTIPLIER = builder
                .comment("Multiplicador de daño de los ataques explosivos de entidades con rango superior a A.")
                .defineInRange("high_rank_explosion_damage_multiplier", 1.0D, 0.1D, 5.0D);
        THREAT_OVERRIDES = builder
                .comment("Rango de Amenaza forzado para mobs de otros mods, en vez del autoasignador.",
                        "Formato: \"modid:mob=RANGO\" o \"modid:*=RANGO\" para todo un mod.",
                        "Rangos: F, E, D, C, B, A, HAZARD. Los mobs ajenos nunca superan HAZARD (los rangos",
                        "superiores quedan para seres propios de TenseiCraft); un valor mayor se baja a HAZARD.",
                        "Ejemplo: [\"alexsmobs:grizzly_bear=C\", \"mowziesmobs:*=B\"]")
                .defineListAllowEmpty("threat_overrides", List.of(), () -> "modid:mob=C", o -> o instanceof String str && str.contains("="));
        builder.pop();

        builder.push("bounty_and_leo");
        BOUNTY_PER_CIVILIAN_KILL = builder
                .comment("Recompensa en Tencs añadida por cada aldeano o NPC amigable eliminado estando en -100 de reputación.")
                .defineInRange("bounty_per_civilian_kill", 1000L, 100L, 100_000L);
        LEO_HUNT_REQUIRED_BOUNTY = builder
                .comment("Recompensa mínima en Tencs para que Leo, el Héroe de la Humanidad, cace a un jugador de Rango B+.")
                .defineInRange("leo_hunt_required_bounty", 100_000L, 1000L, 10_000_000L);
        LEO_HUNT_COOLDOWN_TICKS = builder
                .comment("Tiempo de espera (en ticks, 20 = 1s) entre cacerías de Leo, el Héroe de la Humanidad, por jugador.")
                .defineInRange("leo_hunt_cooldown_ticks", 12_000L, 200L, 72_000L);
        builder.pop();

        SPEC = builder.build();
    }

    private RpgServerConfig() {}

    public static double getRpgXpMultiplier() {
        return SPEC.isLoaded() ? RPG_XP_MULTIPLIER.get() : 1.0D;
    }

    public static float getRareMobOverworldChance() {
        return SPEC.isLoaded() ? RARE_MOB_OVERWORLD_CHANCE.get().floatValue() : 0.08F;
    }

    public static float getRareMobNetherEndChance() {
        return SPEC.isLoaded() ? RARE_MOB_NETHER_END_CHANCE.get().floatValue() : 0.14F;
    }

    public static float getIrregularMobChance() {
        return SPEC.isLoaded() ? IRREGULAR_MOB_CHANCE.get().floatValue() : 0.05F;
    }

    public static long getBountyPerCivilianKill() {
        return SPEC.isLoaded() ? BOUNTY_PER_CIVILIAN_KILL.get() : 1000L;
    }

    public static long getLeoHuntRequiredBounty() {
        return SPEC.isLoaded() ? LEO_HUNT_REQUIRED_BOUNTY.get() : 100_000L;
    }

    public static long getLeoHuntCooldownTicks() {
        return SPEC.isLoaded() ? LEO_HUNT_COOLDOWN_TICKS.get() : 12_000L;
    }

    public static boolean isHighRankExplosiveEnabled() {
        return !SPEC.isLoaded() || HIGH_RANK_EXPLOSIVE_ENABLED.get();
    }

    public static List<? extends String> getThreatOverrides() {
        return SPEC.isLoaded() ? THREAT_OVERRIDES.get() : List.of();
    }

    public static float getHighRankExplosionDamageMultiplier() {
        return SPEC.isLoaded() ? HIGH_RANK_EXPLOSION_DAMAGE_MULTIPLIER.get().floatValue() : 1.0F;
    }
}
