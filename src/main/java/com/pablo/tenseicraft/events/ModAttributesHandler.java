package com.pablo.tenseicraft.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.compat.irons.IronsSpellsCompat;
import com.pablo.tenseicraft.data.GreekGod;
import com.pablo.tenseicraft.data.MasteryPerk;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.StatType;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.magic.spiritual.SpiritualAttributes;
import com.pablo.tenseicraft.superform.SuperForm;
import com.pablo.tenseicraft.reforge.ReforgeManager;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public class ModAttributesHandler {

    private static final ResourceLocation MOD_GLOBAL_HP_3X = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "global_health_3x");
    private static final ResourceLocation MOD_FORT_HP = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "stat_fortitude_hp");
    private static final ResourceLocation MOD_FORT_ARMOR = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "stat_fortitude_armor");
    private static final ResourceLocation MOD_FORT_TOUGHNESS = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "stat_fortitude_toughness");
    private static final ResourceLocation MOD_FORT_KNOCKBACK = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "stat_fortitude_knockback");
    private static final ResourceLocation MOD_FORT_DAMAGE = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "stat_fortitude_damage");
    private static final ResourceLocation MOD_SPIRIT_SWORD_DAMAGE = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "stat_spirit_sword_damage");

    private static final ResourceLocation MOD_QUICK_HANDS = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "skill_quick_hands");
    private static final ResourceLocation MOD_DEX_ATTACK_SPEED = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "stat_dexterity_attack_speed");
    private static final ResourceLocation MOD_DEX_SPEED = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "stat_dexterity_movement_speed");
    private static final ResourceLocation MOD_DEX_JUMP = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "stat_dexterity_jump");
    private static final ResourceLocation MOD_DEX_FALL = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "stat_dexterity_safe_fall");
    private static final ResourceLocation MOD_LUCK = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "stat_luck_bonus");
    private static final ResourceLocation MOD_SPIRIT_SPELL_POWER = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "stat_spirit_spell_power");
    private static final ResourceLocation MOD_SOUL_DENSITY_SPELL_PENALTY = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "soul_density_spell_power_penalty");
    private static final ResourceLocation MOD_DOMINION_HP = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "dominion_max_health");
    private static final ResourceLocation MOD_DOMINION_DAMAGE = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "dominion_attack_damage");
    private static final ResourceLocation MOD_DOMINION_SPIRITUAL_POWER = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "dominion_spiritual_power");
    private static final ResourceLocation MOD_MANA_ZONE_SPIRITUAL_POWER = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "mana_zone_spiritual_power");

    // God Blessing Passive Modifiers
    private static final ResourceLocation MOD_GOD_HERMES_SPEED = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "god_hermes_speed");
    private static final ResourceLocation MOD_GOD_HERMES_LUCK = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "god_hermes_luck");
    private static final ResourceLocation MOD_GOD_HEPHAESTUS_ARMOR = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "god_hephaestus_armor");
    private static final ResourceLocation MOD_GOD_APOLLO_ATK_SPEED = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "god_apollo_attack_speed");
    private static final ResourceLocation MOD_GOD_ARTEMIS_NIGHT_SPEED = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "god_artemis_night_speed");

    // Reforge Equipment Bonus Modifiers
    private static final ResourceLocation MOD_REFORGE_DAMAGE = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "reforge_damage");
    private static final ResourceLocation MOD_REFORGE_ATK_SPEED = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "reforge_attack_speed");
    private static final ResourceLocation MOD_REFORGE_HP = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "reforge_max_health");
    private static final ResourceLocation MOD_REFORGE_ARMOR = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "reforge_armor");
    private static final ResourceLocation MOD_REFORGE_SPEED = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "reforge_move_speed");
    private static final ResourceLocation MOD_REFORGE_MINING = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "reforge_mining_speed");
    private static final ResourceLocation MOD_REFORGE_MANA = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "reforge_max_mana");
    private static final ResourceLocation MOD_REFORGE_MANA_REGEN = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "reforge_mana_regen");
    private static final ResourceLocation MOD_REFORGE_SPELL_POWER = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "reforge_spell_power");
    private static final ResourceLocation MOD_REFORGE_CDR = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "reforge_cooldown_reduction");
    private static final ResourceLocation MOD_REFORGE_CAST_TIME = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "reforge_cast_time_reduction");
    private static final ResourceLocation MOD_REFORGE_SPELL_RESIST = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "reforge_spell_resist");
    private static final ResourceLocation MOD_REFORGE_LUCK = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "reforge_luck");

    // Old modifier IDs for clean removal
    private static final ResourceLocation OLD_MOD_STR = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "stat_buff_strength");
    private static final ResourceLocation OLD_MOD_HP = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "stat_buff_health");
    private static final ResourceLocation OLD_MOD_AGI = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "stat_buff_agility");
    // Antiguo árbol de habilidades físicas (strength_*/fortitude_*), eliminado
    private static final ResourceLocation OLD_MOD_SKILL_PHYSICAL_DAMAGE = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "stat_skill_physical_damage");

    public static void updatePlayerAttributes(Player player) {
        if (player == null || player.level().isClientSide()) {
            return;
        }

        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null) {
            return;
        }

        float powerRatio = data.getPowerOutputRatio();
        float moveRatio = data.getMoveSpeedRatio();
        float atkSpeedRatio = data.getAttackSpeedRatio();
        float jumpRatio = data.getJumpHeightRatio();

        int rawFortitude = data.getTotalStatPoints(player, StatType.FORTITUDE);
        int rawDexterity = data.getTotalStatPoints(player, StatType.DEXTERITY);
        int rawSpirit = data.getTotalStatPoints(player, StatType.SPIRIT);
        int rawLuck = data.getTotalStatPoints(player, StatType.LUCK);

        // Supresión / Regulación de Poder Total (Power Control)
        double fortitude = rawFortitude * powerRatio;
        double dexterity = rawDexterity * powerRatio;
        double spirit = rawSpirit * powerRatio;
        double luck = rawLuck * powerRatio;

        // Baseline estándar = 5 puntos en cada habilidad
        double fortDelta = fortitude - 5.0;
        // Forma Super: la velocidad no se multiplica por 5 como el resto de la Destreza
        double mobilityDelta = data.getMobilityDexterity(player) * powerRatio - 5.0;
        double attackSpeedDelta = data.isSuperFormActive()
                ? (mobilityDelta + 5.0) / SuperForm.MOBILITY_MULTIPLIER * SuperForm.ATTACK_SPEED_MULTIPLIER - 5.0
                : mobilityDelta;
        double spiritDelta = spirit - 5.0;
        double luckDelta = luck - 5.0;

        // Clean up legacy modifiers if present
        removeModifier(player, Attributes.ATTACK_DAMAGE, OLD_MOD_STR);
        removeModifier(player, Attributes.MAX_HEALTH, OLD_MOD_HP);
        removeModifier(player, Attributes.MOVEMENT_SPEED, OLD_MOD_AGI);
        removeModifier(player, Attributes.ATTACK_DAMAGE, OLD_MOD_SKILL_PHYSICAL_DAMAGE);

        // 1. FORTITUDE (Max Health, Armor, Toughness, Knockback Resistance - ya NO da daño por sí sola)
        // En Fortitud = 5 -> +0 HP base (20 -> 60 HP total con multiplicador global x3). Por encima de 5: +2.0 HP/pt (x3 = +6).
        double hpBonus = (fortDelta >= 0.0) ? (fortDelta * 2.0) : (fortDelta * 1.5);
        AttributeInstance maxHpAttr = player.getAttribute(Attributes.MAX_HEALTH);
        boolean hadGlobal3x = maxHpAttr != null && maxHpAttr.hasModifier(MOD_GLOBAL_HP_3X);
        float prevMaxHp = player.getMaxHealth();
        float prevHpRatio = (prevMaxHp > 0.0f) ? (player.getHealth() / prevMaxHp) : 1.0f;

        applyModifier(player, Attributes.MAX_HEALTH, MOD_FORT_HP, hpBonus, AttributeModifier.Operation.ADD_VALUE);
        applyModifier(player, Attributes.MAX_HEALTH, MOD_GLOBAL_HP_3X, 2.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

        if (!hadGlobal3x && player.getMaxHealth() > prevMaxHp) {
            player.setHealth(Math.min(player.getMaxHealth(), Math.max(player.getHealth(), player.getMaxHealth() * prevHpRatio)));
        } else if (player.getHealth() > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
        applyModifier(player, Attributes.ARMOR, MOD_FORT_ARMOR, Math.min(6.0, Math.max(0.0, fortDelta * 0.08)), AttributeModifier.Operation.ADD_VALUE);
        applyModifier(player, Attributes.ARMOR_TOUGHNESS, MOD_FORT_TOUGHNESS, Math.min(3.0, Math.max(0.0, fortDelta * 0.03)), AttributeModifier.Operation.ADD_VALUE);
        applyModifier(player, Attributes.KNOCKBACK_RESISTANCE, MOD_FORT_KNOCKBACK, Math.max(0.0, fortDelta * 0.015), AttributeModifier.Operation.ADD_VALUE);

        // 1b. DAÑO FÍSICO (Determinado por la relación entre Fortitud y Destreza; 0.0 cuando ambas son 5 -> 1.0 daño base)
        double relationDamageBonus = data.getPhysicalRelationDamageBonus(player);
        applyModifier(player, Attributes.ATTACK_DAMAGE, MOD_FORT_DAMAGE, relationDamageBonus, AttributeModifier.Operation.ADD_VALUE);

        // 1c. BONO DE ESPÍRITU EN ESPADAS ESPIRITUALES
        boolean holdingSpiritualSword = player.getMainHandItem().getItem() instanceof SpiritualSwordItem
                && !SpiritualSwordItem.isTemporarilyExhausted(player.getMainHandItem());
        double spiritSwordBonus = holdingSpiritualSword ? data.getSpiritualSwordSpiritBonus(player) : 0.0;
        applyModifier(player, Attributes.ATTACK_DAMAGE, MOD_SPIRIT_SWORD_DAMAGE, spiritSwordBonus, AttributeModifier.Operation.ADD_VALUE);

        // 2. DEXTERITY (Attack Speed, Movement Speed, Jump Strength, Safe Fall Distance - estándar = 0% en Destreza 5)
        applyModifier(player, Attributes.ATTACK_SPEED, MOD_DEX_ATTACK_SPEED, attackSpeedDelta * 0.025 * atkSpeedRatio, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyModifier(player, Attributes.ATTACK_SPEED, MOD_QUICK_HANDS,
                com.pablo.tenseicraft.skills.PassiveSkillEffects.attackSpeedBonus(data) * atkSpeedRatio, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyModifier(player, Attributes.MOVEMENT_SPEED, MOD_DEX_SPEED, mobilityDelta * 0.012 * moveRatio, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyModifier(player, Attributes.JUMP_STRENGTH, MOD_DEX_JUMP, mobilityDelta * 0.01 * jumpRatio, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyModifier(player, Attributes.SAFE_FALL_DISTANCE, MOD_DEX_FALL, Math.max(0.0, mobilityDelta * 0.4 * jumpRatio), AttributeModifier.Operation.ADD_VALUE);

        // 3. LUCK (Native Minecraft Luck: 0.0 en Suerte 5, +/-0.2 por punto)
        applyModifier(player, Attributes.LUCK, MOD_LUCK, luckDelta * 0.2, AttributeModifier.Operation.ADD_VALUE);

        // 4. SPIRIT + DEXTERITY (Poder Mágico Espiritual e ISB escalados por Espíritu y Destreza)
        double magicRelationSpellPower = data.getMagicRelationSpellPowerBonus(player);
        applyModifier(player, SpiritualAttributes.SPIRITUAL_SPELL_POWER,
                MOD_SPIRIT_SPELL_POWER, magicRelationSpellPower, AttributeModifier.Operation.ADD_VALUE);
        double soulSpellPenalty = data.getTechniqueEffectivenessMultiplier() - 1.0;
        applyModifier(player, SpiritualAttributes.SPIRITUAL_SPELL_POWER,
                MOD_SOUL_DENSITY_SPELL_PENALTY, soulSpellPenalty, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

        boolean manaZoneActive = player.level() != null && data.isManaZoneActive(player.level().getGameTime());
        applyModifier(player, SpiritualAttributes.SPIRITUAL_SPELL_POWER,
                MOD_MANA_ZONE_SPIRITUAL_POWER, manaZoneActive ? 0.50 : 0.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

        if (IronsSpellsCompat.isLoaded()) {
            boolean surge = !data.isSuperFormActive() && data.isSpiritSurgeActive(player.level().getGameTime());
            IronsSpellsCompat.applySpiritModifiers(
                    player,
                    (int) Math.round(spirit),
                    data.getChannelMagicTier(),
                    surge,
                    magicRelationSpellPower,
                    data.getDexterityCastTimeReduction(player) + com.pablo.tenseicraft.skills.PassiveSkillEffects.castTimeReduction(data),
                    data.getDexterityCooldownReduction(player)
            );
            // Maestría: +1 % maná máximo / +1 % regeneración de maná por rango
            IronsSpellsCompat.applyMasteryModifiers(player,
                    data.getMasteryBonus(MasteryPerk.MANA), data.getMasteryBonus(MasteryPerk.REGEN));
            IronsSpellsCompat.applyDominionModifiers(player, data.getDominionBonus());
        }

        // 4b. DOMINIO (post nivel 90): +1 % de vida máxima, daño físico y poder espiritual por punto sobre 100
        double dominionBonus = data.getDominionBonus();
        applyModifier(player, Attributes.MAX_HEALTH, MOD_DOMINION_HP, dominionBonus, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        applyModifier(player, Attributes.ATTACK_DAMAGE, MOD_DOMINION_DAMAGE, dominionBonus, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        applyModifier(player, SpiritualAttributes.SPIRITUAL_SPELL_POWER, MOD_DOMINION_SPIRITUAL_POWER, dominionBonus, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

        // 5. BONIFICACIONES PASIVAS DE BENDICIÓN DIVINA (Dios Olímpico, requiere 200 de Afinidad Divina)
        GreekGod activeGod = data.hasDivineGodBlessingUnlocked() ? data.getPatronGod() : null;
        int godTier = GreekGod.getBlessingTier(data.getRank());

        double hermesSpeed = (activeGod == GreekGod.HERMES)
                ? (godTier == 1 ? 0.10 : (godTier == 2 ? 0.15 : 0.20)) : 0.0;
        double hermesLuck = (activeGod == GreekGod.HERMES)
                ? (godTier == 1 ? 1.5 : (godTier == 2 ? 2.5 : 3.5)) : 0.0;
        double hephaestusArmor = (activeGod == GreekGod.HEPHAESTUS)
                ? (godTier * 0.75) : 0.0;
        double apolloAtkSpd = (activeGod == GreekGod.APOLLO
                && GodBlessingEvents.isInSunlight(player, player.level()))
                ? (godTier == 1 ? 0.05 : (godTier == 2 ? 0.08 : 0.12)) : 0.0;

        boolean isNightTime = player.level().dimensionType().natural()
                && (player.level().getDayTime() % 24000L) >= 12500L
                && (player.level().getDayTime() % 24000L) <= 23500L;
        double artemisNightSpeed = (activeGod == GreekGod.ARTEMIS && isNightTime)
                ? (godTier == 1 ? 0.08 : (godTier == 2 ? 0.12 : 0.16)) : 0.0;

        applyModifier(player, Attributes.MOVEMENT_SPEED, MOD_GOD_HERMES_SPEED, hermesSpeed, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyModifier(player, Attributes.LUCK, MOD_GOD_HERMES_LUCK, hermesLuck, AttributeModifier.Operation.ADD_VALUE);
        applyModifier(player, Attributes.ARMOR, MOD_GOD_HEPHAESTUS_ARMOR, hephaestusArmor, AttributeModifier.Operation.ADD_VALUE);
        applyModifier(player, Attributes.ATTACK_SPEED, MOD_GOD_APOLLO_ATK_SPEED, apolloAtkSpd, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyModifier(player, Attributes.MOVEMENT_SPEED, MOD_GOD_ARTEMIS_NIGHT_SPEED, artemisNightSpeed, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);

        // 6. BONIFICACIONES DE EQUIPAMIENTO REFORJADO (Yunque Mágico / Megu)
        double refDmg = 0.0;
        double refAtkSpd = 0.0;
        double refHp = 0.0;
        double refArmor = 0.0;
        double refSpeed = 0.0;
        double refLuck = 0.0;
        double refMining = 0.0;
        for (ItemStack eq : ReforgeManager.getActiveEquippedStacks(player)) {
            refDmg += ReforgeManager.getStat(eq, ReforgeManager.TAG_DMG);
            refAtkSpd += ReforgeManager.getStat(eq, ReforgeManager.TAG_ATK_SPD);
            refHp += ReforgeManager.getStat(eq, ReforgeManager.TAG_HP);
            refArmor += ReforgeManager.getStat(eq, ReforgeManager.TAG_ARMOR);
            refSpeed += ReforgeManager.getStat(eq, ReforgeManager.TAG_SPEED);
            refLuck += ReforgeManager.getStat(eq, ReforgeManager.TAG_LUCK);
            refMining += ReforgeManager.getStat(eq, ReforgeManager.TAG_MINING);
        }
        applyModifier(player, Attributes.ATTACK_DAMAGE, MOD_REFORGE_DAMAGE, refDmg, AttributeModifier.Operation.ADD_VALUE);
        applyModifier(player, Attributes.ATTACK_SPEED, MOD_REFORGE_ATK_SPEED, refAtkSpd, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyModifier(player, Attributes.MAX_HEALTH, MOD_REFORGE_HP, refHp, AttributeModifier.Operation.ADD_VALUE);
        if (player.getHealth() > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
        applyModifier(player, Attributes.ARMOR, MOD_REFORGE_ARMOR, refArmor * 0.40, AttributeModifier.Operation.ADD_VALUE);
        applyModifier(player, Attributes.MOVEMENT_SPEED, MOD_REFORGE_SPEED, refSpeed, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyModifier(player, Attributes.LUCK, MOD_REFORGE_LUCK, refLuck, AttributeModifier.Operation.ADD_VALUE);
        applyModifier(player, Attributes.BLOCK_BREAK_SPEED, MOD_REFORGE_MINING, refMining, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);

        // 7. ESTADÍSTICAS ARCANAS REFORJADAS (accesorios de Iron's Spells y joyería de la Corte)
        double refMana = 0.0, refManaRegen = 0.0, refSpellPower = 0.0, refCdr = 0.0, refCast = 0.0, refResist = 0.0;
        for (ItemStack eq : ReforgeManager.getActiveEquippedStacks(player)) {
            refMana += ReforgeManager.getStat(eq, ReforgeManager.TAG_MANA);
            refManaRegen += ReforgeManager.getStat(eq, ReforgeManager.TAG_MANA_REGEN);
            refSpellPower += ReforgeManager.getStat(eq, ReforgeManager.TAG_SPELL_POWER);
            refCdr += ReforgeManager.getStat(eq, ReforgeManager.TAG_CDR);
            refCast += ReforgeManager.getStat(eq, ReforgeManager.TAG_CAST_TIME);
            refResist += ReforgeManager.getStat(eq, ReforgeManager.TAG_SPELL_RESIST);
        }
        applyModifier(player, io.redspace.ironsspellbooks.api.registry.AttributeRegistry.MAX_MANA, MOD_REFORGE_MANA, refMana, AttributeModifier.Operation.ADD_VALUE);
        applyModifier(player, io.redspace.ironsspellbooks.api.registry.AttributeRegistry.MANA_REGEN, MOD_REFORGE_MANA_REGEN, refManaRegen, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyModifier(player, io.redspace.ironsspellbooks.api.registry.AttributeRegistry.SPELL_POWER, MOD_REFORGE_SPELL_POWER, refSpellPower, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyModifier(player, io.redspace.ironsspellbooks.api.registry.AttributeRegistry.COOLDOWN_REDUCTION, MOD_REFORGE_CDR, refCdr, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyModifier(player, io.redspace.ironsspellbooks.api.registry.AttributeRegistry.CAST_TIME_REDUCTION, MOD_REFORGE_CAST_TIME, refCast, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyModifier(player, io.redspace.ironsspellbooks.api.registry.AttributeRegistry.SPELL_RESIST, MOD_REFORGE_SPELL_RESIST, refResist, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
    }

    private static void applyModifier(Player player, Holder<Attribute> attribute, ResourceLocation id, double value, AttributeModifier.Operation op) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) {
            return;
        }

        AttributeModifier existing = instance.getModifier(id);
        if (existing != null) {
            if (Math.abs(existing.amount() - value) < 0.0001 && existing.operation() == op) {
                return;
            }
            instance.removeModifier(id);
        }
        if (Math.abs(value) > 0.0001) {
            AttributeModifier modifier = new AttributeModifier(id, value, op);
            instance.addTransientModifier(modifier);
        }
    }

    private static void removeModifier(Player player, Holder<Attribute> attribute, ResourceLocation id) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance != null && instance.hasModifier(id)) {
            instance.removeModifier(id);
        }
    }
}
