package com.pablo.tenseicraft.commands;

import com.pablo.tenseicraft.compat.irons.IronsSpellsCompat;
import com.pablo.tenseicraft.data.FactionType;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.StatType;
import com.pablo.tenseicraft.magic.court.AbstractCourtSpell;
import com.pablo.tenseicraft.magic.spiritual.SpiritualAttributes;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.ISpellContainer;
import io.redspace.ironsspellbooks.api.spells.SpellSlot;
import io.redspace.ironsspellbooks.api.util.Utils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * /&lt;root&gt; balance: informe en vivo de los números de combate del jugador para equilibrar
 * Magos de la Corte y Segadores Espirituales con datos y no a ojo.
 * <p>
 * Todo se lee de los atributos reales y de los hechizos equipados, así el informe refleja
 * exactamente el estado actual (grimorio invocado, Zona de Maná, Liberación, Resonancia, Furia...).
 * Para comparar, se ejecuta en cada build con el mismo nivel y se activan/desactivan los buffs.
 */
public final class BalanceReport {

    /** Golpe de referencia para la vida efectiva (daño físico de un élite de rango medio). */
    private static final float REFERENCE_HIT = 20.0F;

    private BalanceReport() {}

    public static int report(ServerPlayer player) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null) return 0;
        long now = player.level().getGameTime();

        header(player, "⚖ Informe de balance — " + player.getName().getString());
        line(player, "Nivel %d | Rango %s | Densidad %s | Dominio %d%%",
                data.getRpgLevel(), data.getRank().name(), data.getSoulDensity().name(), data.getDominion());
        line(player, "Facciones: Corte %d · Segadores %d | Rama de Corte: %s",
                data.getFactionStanding(FactionType.COURT_MAGES), data.getFactionStanding(FactionType.SPIRITUAL_REAPERS),
                data.getCourtPath().name());
        line(player, "Stats efectivos: FOR %d · DES %d · ESP %d · SUE %d · DAÑ %d (%s)",
                data.getTotalStatPoints(player, StatType.FORTITUDE), data.getTotalStatPoints(player, StatType.DEXTERITY),
                data.getTotalStatPoints(player, StatType.SPIRIT), data.getTotalStatPoints(player, StatType.LUCK),
                data.getTotalStatPoints(player, StatType.DAMAGE), com.pablo.tenseicraft.data.AdaptiveDamage.typeOf(data).name());

        // ---- Estados activos ----
        StringBuilder states = new StringBuilder();
        if (data.isGrimoireSummoned()) states.append("Grimorio(x2 poder, x2 coste) ");
        if (data.isManaZoneActive(now)) states.append("Zona de Maná(x1.5) ");
        if (PlayerRpgData.isHoldingReleasedSpiritualSword(player)) states.append("Liberación(stats x1.5+5) ");
        if (data.isSpiritualResonanceActive(now)) states.append("Resonancia(stats x2) ");
        if (data.isPrimordialFuryActive()) states.append("Furia Primordial(stats x3, +40% espada) ");
        if (data.isSuperFormActive()) states.append("Forma Super(FOR/DES/ESP/DAÑ x5, rango S) ");
        line(player, "Estados: %s", states.length() == 0 ? "ninguno" : states.toString().trim());

        // ---- Supervivencia ----
        section(player, "Supervivencia");
        float maxHp = player.getMaxHealth();
        float armor = (float) attr(player, Attributes.ARMOR);
        float toughness = (float) attr(player, Attributes.ARMOR_TOUGHNESS);
        float afterArmor = CombatRules.getDamageAfterAbsorb(player, REFERENCE_HIT, player.damageSources().generic(), armor, toughness);
        double ehp = afterArmor > 0.0F ? maxHp * (REFERENCE_HIT / afterArmor) : maxHp;
        line(player, "Vida %.0f | Armadura %.1f | Dureza %.1f | Vida efectiva (golpe de %.0f) %.0f",
                maxHp, armor, toughness, REFERENCE_HIT, ehp);
        line(player, "Reducción por reforja %.0f%% | Daño a distancia +%.0f%% | Poder mágico por stats +%.0f%%",
                com.pablo.tenseicraft.reforge.ArmorResistance.total(player) * 100.0F,
                data.getRangedDamageBonus(player) * 100.0, data.getMagicRelationSpellPowerBonus(player) * 100.0);

        // ---- Cuerpo a cuerpo ----
        section(player, "Cuerpo a cuerpo (" + player.getMainHandItem().getHoverName().getString() + ")");
        double atk = attr(player, Attributes.ATTACK_DAMAGE);
        double atkSpeed = attr(player, Attributes.ATTACK_SPEED);
        double crit = data.getCritChance(player);
        line(player, "Daño %.1f | Vel. %.2f/s | Crítico %.0f%% | DPS aprox. %.1f",
                atk, atkSpeed, crit, atk * atkSpeed * (1.0 + crit / 100.0 * 0.5));

        // ---- Magia ----
        section(player, "Magia");
        double spiritual = attr(player, SpiritualAttributes.SPIRITUAL_SPELL_POWER);
        if (!IronsSpellsCompat.isLoaded()) {
            line(player, "Poder espiritual x%.2f (Iron's Spells no cargado)", spiritual);
            return 1;
        }
        double maxMana = attr(player, AttributeRegistry.MAX_MANA);
        double regen = attr(player, AttributeRegistry.MANA_REGEN);
        double spellPower = attr(player, AttributeRegistry.SPELL_POWER);
        double cdr = attr(player, AttributeRegistry.COOLDOWN_REDUCTION);
        float costMult = (data.isGrimoireSummoned() ? 2.0F : 1.0F) * (data.isDenseSoul() ? data.getSkillManaCostMultiplier() : 1.0F);
        line(player, "Maná máx. %.0f | Regen. (atributo) x%.2f | Poder mágico x%.2f | Poder espiritual x%.2f",
                maxMana, regen, spellPower, spiritual);
        line(player, "Reducción de enfriamiento x%.2f | Coste de maná x%.2f | Fallo %.0f%%",
                cdr, costMult, data.getTechniqueFailChance() * 100.0);

        // ---- Hechizos equipados ----
        Map<AbstractSpell, Integer> spells = new LinkedHashMap<>();
        collect(spells, Utils.getPlayerSpellbookStack(player));
        collect(spells, player.getMainHandItem());
        if (spells.isEmpty()) {
            line(player, "Sin hechizos equipados (grimorio, libro o espada).");
            return 1;
        }
        section(player, "Hechizos: poder | maná | enfriamiento | poder/s | lanzamientos con maná lleno");
        int spirit = com.pablo.tenseicraft.data.AdaptiveDamage.offense(data, player, StatType.SPIRIT);
        double cdFactor = Math.max(0.25, 2.0 - Math.min(cdr, 1.75));
        for (Map.Entry<AbstractSpell, Integer> e : spells.entrySet()) {
            AbstractSpell spell = e.getKey();
            int lvl = e.getValue();
            double power = spell.getSpellPower(lvl, player);
            if (spell instanceof AbstractCourtSpell) {
                power += spirit * 0.35; // mismo aporte de Espíritu que AbstractCourtSpell#scaledPower
            }
            double cost = spell.getManaCost(lvl) * costMult;
            double cdSec = spell.getSpellCooldown() * cdFactor / 20.0;
            double perSecond = cdSec > 0.0 ? power / cdSec : power;
            int casts = cost > 0.0 ? (int) (maxMana / cost) : 99;
            line(player, " %s (nv %d): %.1f | %.0f | %.1fs | %.2f | %d",
                    spell.getDisplayName(player).getString(), lvl, power, cost, cdSec, perSecond, casts);
        }
        return 1;
    }

    private static void collect(Map<AbstractSpell, Integer> out, ItemStack stack) {
        if (stack == null || stack.isEmpty() || !ISpellContainer.isSpellContainer(stack)) return;
        ISpellContainer container = ISpellContainer.get(stack);
        if (container == null) return;
        for (SpellSlot slot : container.getActiveSpells()) {
            if (slot != null && slot.getSpell() != null) {
                out.merge(slot.getSpell(), slot.getLevel(), Math::max);
            }
        }
    }

    private static double attr(ServerPlayer player, Holder<Attribute> attribute) {
        AttributeInstance inst = player.getAttribute(attribute);
        return inst == null ? 0.0 : inst.getValue();
    }

    private static void header(ServerPlayer player, String text) {
        player.sendSystemMessage(Component.literal(text).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
    }

    private static void section(ServerPlayer player, String text) {
        player.sendSystemMessage(Component.literal("— " + text).withStyle(ChatFormatting.AQUA));
    }

    private static void line(ServerPlayer player, String fmt, Object... args) {
        player.sendSystemMessage(Component.literal(String.format(Locale.ROOT, fmt, args)).withStyle(ChatFormatting.GRAY));
    }
}
