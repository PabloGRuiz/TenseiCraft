package com.pablo.tenseicraft.guild;

import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.events.MobRankEvents;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/**
 * Escalado de rivales del Gremio (examinadores, élites de recompensa y oleadas del Gran Encargo)
 * en función del poder REAL del jugador, para que ningún examen sea trivial ni imposible.
 *
 * - Vida: "segundos de daño sostenido del jugador" que debe resistir el rival.
 * - Daño: fracción de la vida máxima del jugador por golpe (antes de armadura).
 */
public final class GuildScaling {

    private GuildScaling() {}

    private static double attr(LivingEntity e, Holder<Attribute> attribute, double fallback) {
        AttributeInstance inst = e.getAttribute(attribute);
        return inst == null ? fallback : inst.getValue();
    }

    /** Daño por segundo aproximado del jugador: el mayor entre su cuerpo a cuerpo y su estimación como lanzador. */
    public static double estimatePlayerDps(Player player) {
        double dmg = attr(player, Attributes.ATTACK_DAMAGE, 1.0);
        double speed = Math.min(2.5, attr(player, Attributes.ATTACK_SPEED, 4.0));
        double melee = dmg * speed;

        int level = 1;
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data != null) {
            level = Math.max(1, data.getRpgLevel());
        }
        double spellPower = Math.max(1.0, attr(player, AttributeRegistry.SPELL_POWER, 1.0));
        double caster = (3.0 + level * 0.25) * spellPower;

        return Math.max(3.0, Math.max(melee, caster));
    }

    public static double rankBaseHp(AdventurerRank rank) {
        return switch (rank) {
            case F -> 30.0;
            case E -> 45.0;
            case D -> 65.0;
            case C -> 90.0;
            case B -> 130.0;
            case A -> 180.0;
        };
    }

    public static double rankBaseDamage(AdventurerRank rank) {
        return switch (rank) {
            case F -> 4.0;
            case E -> 5.5;
            case D -> 7.0;
            case C -> 9.0;
            case B -> 12.0;
            case A -> 15.0;
        };
    }

    /**
     * Ajusta vida y daño de un rival. Se llama DESPUÉS de addFreshEntity para pisar cualquier
     * reescalado automático aplicado al unirse al mundo.
     */
    public static void apply(LivingEntity mob, Player player, AdventurerRank rank,
                             double hpSeconds, double hitFraction) {
        double dps = estimatePlayerDps(player);
        double baseHp = rankBaseHp(rank);
        // Los rangos A deben mantenerse por debajo de 1000 de vida real (1000+ es Hazard)
        double maxHpCap = (rank == AdventurerRank.A) ? 950.0 : baseHp * 14.0;
        double hp = Math.max(baseHp, Math.min(maxHpCap, dps * hpSeconds));
        double dmg = Math.max(rankBaseDamage(rank), player.getMaxHealth() * hitFraction);

        setTrueMaxHealth(mob, hp);
        setTrueAttackDamage(mob, dmg);
        AttributeInstance kb = mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (kb != null) {
            kb.setBaseValue(Math.max(kb.getBaseValue(), 0.35));
        }
        mob.setHealth(mob.getMaxHealth());
    }

    /**
     * Fija la vida máxima REAL. El x3 global de vida (MobRankEvents) se aplica al unirse al mundo,
     * así que si ya está presente se compensa: si no, el rival acabaría con el triple de lo previsto.
     */
    public static void setTrueMaxHealth(LivingEntity mob, double hp) {
        AttributeInstance hpInst = mob.getAttribute(Attributes.MAX_HEALTH);
        if (hpInst == null) return;
        // Vida ya calculada para el rival: el x10 de jefe no debe aplicarse encima en el primer golpe
        mob.getPersistentData().putBoolean(com.pablo.tenseicraft.mobs.BossScalingHandler.NBT_DESIGNED_STATS, true);
        double base = hpInst.hasModifier(MobRankEvents.MOD_GLOBAL_ENTITY_HP_3X) ? hp / 3.0 : hp;
        hpInst.setBaseValue(Math.max(1.0, base));
        mob.setHealth(mob.getMaxHealth());
    }

    /** Fija el daño por golpe REAL, descontando lo que ya suma el arma de la mano principal. */
    public static void setTrueAttackDamage(LivingEntity mob, double dmg) {
        AttributeInstance dmgInst = mob.getAttribute(Attributes.ATTACK_DAMAGE);
        if (dmgInst == null) return;
        dmgInst.setBaseValue(Math.max(1.0, dmg - weaponBonus(mob.getItemBySlot(EquipmentSlot.MAINHAND))));
    }

    private static double weaponBonus(ItemStack stack) {
        if (stack.isEmpty()) return 0.0;
        double bonus = 0.0;
        ItemAttributeModifiers mods = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        for (ItemAttributeModifiers.Entry e : mods.modifiers()) {
            if (e.attribute().is(Attributes.ATTACK_DAMAGE)
                    && e.modifier().operation() == AttributeModifier.Operation.ADD_VALUE) {
                bonus += e.modifier().amount();
            }
        }
        return bonus;
    }
}
