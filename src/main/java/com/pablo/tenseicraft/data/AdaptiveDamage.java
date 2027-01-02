package com.pablo.tenseicraft.data;

import net.minecraft.world.entity.player.Player;

/**
 * Stat de Daño adaptable: refuerza el tipo de daño del atributo principal del jugador.
 * <p>
 * Fortaleza → cuerpo a cuerpo, Destreza → distancia, Espíritu → espada espiritual y magia. Se decide con los puntos
 * <b>base</b> (nacimiento + asignados), para que un accesorio o una transformación no cambien el tipo a mitad de un
 * combate; en caso de empate gana ese mismo orden. La Suerte no participa.
 * <p>
 * Los tres atributos conservan el {@link #KEPT 30 %} del daño que daban solos. El resto sale del Daño, tanto directo como
 * combinado con el atributo principal, así que repartir entre los dos rinde más que volcarlo todo en uno.
 */
public final class AdaptiveDamage {

    /** Parte del daño antiguo que conservan Fortaleza, Destreza y Espíritu por sí solos. */
    private static final double KEPT = 0.30;
    /** Valor estándar de cualquier atributo: con 5 no hay bono ni penalización. */
    private static final double BASELINE = 5.0;

    private AdaptiveDamage() {
    }

    public enum Type {
        MELEE("melee", StatType.FORTITUDE),
        RANGED("ranged", StatType.DEXTERITY),
        MAGIC("magic", StatType.SPIRIT);

        private final String id;
        private final StatType stat;

        Type(String id, StatType stat) {
            this.id = id;
            this.stat = stat;
        }

        public String getTranslationKey() {
            return "tenseicraft.stat.damage.type." + id;
        }

        public StatType getStat() {
            return stat;
        }
    }

    /** Tipo de daño que refuerza ahora mismo el stat de Daño. */
    public static Type typeOf(PlayerRpgData data) {
        Type best = Type.MELEE;
        for (Type type : Type.values()) {
            if (data.getBaseStatPoints(type.stat) > data.getBaseStatPoints(best.stat)) {
                best = type;
            }
        }
        return best;
    }

    /** Daño físico plano. Antes lo daban Fortaleza y Destreza en solitario. */
    public static double physicalBonus(PlayerRpgData data, Player player) {
        double fort = delta(data, player, StatType.FORTITUDE);
        double dex = delta(data, player, StatType.DEXTERITY);
        double own = (fort * 0.15) + (dex * 0.15) + synergy(fort, dex) * 0.10;
        double dmg = damageDelta(data, player, Type.MELEE);
        return Math.max(-0.5, own * KEPT + dmg * 0.16 + synergy(dmg, fort) * 0.18);
    }

    /** Daño plano extra de las espadas espirituales. */
    public static double spiritualSwordBonus(PlayerRpgData data, Player player) {
        double spirit = total(data, player, StatType.SPIRIT) * data.getPowerOutputRatio();
        double dmg = damageDelta(data, player, Type.MAGIC);
        return Math.max(0.0, spirit * 0.15 * KEPT + dmg * 0.13 + synergy(dmg, spirit - BASELINE) * 0.14);
    }

    /** Multiplicador de flechas, virotes y demás proyectiles físicos (0.5 = +50 %). La Suerte sigue sumando igual. */
    public static double rangedBonus(PlayerRpgData data, Player player) {
        double dex = delta(data, player, StatType.DEXTERITY);
        double luck = delta(data, player, StatType.LUCK);
        double own = (dex * 0.035 + synergy(dex, luck) * 0.010) * KEPT + luck * 0.020;
        double dmg = damageDelta(data, player, Type.RANGED);
        return Math.max(-0.30, own + dmg * 0.028 + synergy(dmg, dex) * 0.031);
    }

    /** Poder mágico (Iron's Spells y técnicas espirituales). Es la parte que más sube respecto al reparto antiguo. */
    public static double magicBonus(PlayerRpgData data, Player player) {
        double spirit = delta(data, player, StatType.SPIRIT);
        double dex = delta(data, player, StatType.DEXTERITY);
        double own = (spirit * 0.020) + (dex * 0.012) + synergy(spirit, dex) * 0.013;
        double dmg = damageDelta(data, player, Type.MAGIC);
        return Math.max(-0.25, own * KEPT + dmg * 0.034 + synergy(dmg, spirit) * 0.052);
    }

    /**
     * Multiplicador de los proyectiles mágicos. Se aplica encima del daño, así que usa los valores de movilidad: con la
     * Forma Super no se multiplica por 5 otra vez.
     */
    public static float spellProjectileMultiplier(PlayerRpgData data, Player player) {
        double dmg = typeOf(data) == Type.MAGIC ? Math.max(0.0, data.getMobilityDamage(player) - BASELINE) : 0.0;
        return (float) (1.0 + Math.max(0, data.getMobilityDexterity(player)) * 0.04 * KEPT + dmg * 0.006);
    }

    /**
     * Atributo equivalente para las fórmulas de daño del tipo «atributo × coeficiente» repartidas por hechizos y
     * técnicas. Solo para daño: curaciones, requisitos y utilidad usan el atributo normal.
     */
    public static int offense(PlayerRpgData data, Player player, StatType stat) {
        double own = total(data, player, stat);
        double value = own * KEPT + Math.min(own, BASELINE) * (1.0 - KEPT);
        if (typeOf(data).stat == stat) {
            double dmg = Math.max(0.0, total(data, player, StatType.DAMAGE) - BASELINE);
            value += dmg * 0.80 + Math.sqrt(dmg * Math.max(0.0, own)) * 0.90;
        }
        return (int) Math.round(value);
    }

    private static double damageDelta(PlayerRpgData data, Player player, Type type) {
        return typeOf(data) == type ? delta(data, player, StatType.DAMAGE) : 0.0;
    }

    private static double synergy(double a, double b) {
        return a > 0.0 && b > 0.0 ? Math.sqrt(a * b) : 0.0;
    }

    private static double delta(PlayerRpgData data, Player player, StatType stat) {
        return total(data, player, stat) * data.getPowerOutputRatio() - BASELINE;
    }

    private static int total(PlayerRpgData data, Player player, StatType stat) {
        return player != null ? data.getTotalStatPoints(player, stat) : (int) BASELINE;
    }
}
