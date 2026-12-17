package com.pablo.tenseicraft.items;

import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.reforge.ReforgeManager;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.Unbreakable;

import java.util.List;
import java.util.Locale;

/**
 * Manto de Caballero Mágico (estilo Toros Negros de Black Clover).
 * Armadura de torso INDESTRUCTIBLE con borde dorado, cuello alto y emblema de escuadrón.
 * Sus bonos de Maná Máximo y Poder Mágico escalan con el rango de reforja de la Herrería de Megu
 * (de +200 / +5% sin reforjar hasta +805 / +50% en Catástrofe).
 */
public class MagicKnightMantleItem extends ArmorItem {

    private static final ResourceLocation MOD_MANTLE_MAX_MANA =
            ResourceLocation.fromNamespaceAndPath("tenseicraft", "magic_knight_mantle_max_mana");
    private static final ResourceLocation MOD_MANTLE_SPELL_POWER =
            ResourceLocation.fromNamespaceAndPath("tenseicraft", "magic_knight_mantle_spell_power");

    public static final double BASE_MAX_MANA = 200.0D;
    public static final double MANA_PER_RANK = 55.0D;
    public static final double BASE_SPELL_POWER = 0.05D;
    public static final double FIRST_RANK_SPELL_POWER = 0.08D;
    public static final double MAX_RANK_SPELL_POWER = 0.50D;

    /** Valores de escalado de esta variante de Manto (estándar o Noble). */
    public record MantleScaling(double baseMana, double manaPerRank, double baseSpellPower,
                                double firstRankSpellPower, double maxRankSpellPower) {
        public static final MantleScaling STANDARD = new MantleScaling(
                BASE_MAX_MANA, MANA_PER_RANK, BASE_SPELL_POWER, FIRST_RANK_SPELL_POWER, MAX_RANK_SPELL_POWER);
    }

    protected final MantleScaling scaling;

    /** Modificadores precalculados: índice 0 = sin reforjar, 1..N = ordinal de reforja + 1. */
    private final ItemAttributeModifiers[] modifiersByRank;

    public MagicKnightMantleItem() {
        this(ModArmorMaterials.MAGIC_KNIGHT, Rarity.RARE, MantleScaling.STANDARD);
    }

    protected MagicKnightMantleItem(net.minecraft.core.Holder<net.minecraft.world.item.ArmorMaterial> material,
                                    Rarity rarity, MantleScaling scaling) {
        super(material, Type.CHESTPLATE,
                new Item.Properties().rarity(rarity).durability(480)
                        .component(DataComponents.UNBREAKABLE, new Unbreakable(false)));
        this.scaling = scaling;
        int maxOrd = ReforgeManager.MAX_REFORGE_RANK.ordinal();
        this.modifiersByRank = new ItemAttributeModifiers[maxOrd + 2];
        for (int i = 0; i < modifiersByRank.length; i++) {
            int rankOrd = i - 1;
            modifiersByRank[i] = super.getDefaultAttributeModifiers()
                    .withModifierAdded(
                            AttributeRegistry.MAX_MANA,
                            new AttributeModifier(MOD_MANTLE_MAX_MANA, maxManaFor(scaling, rankOrd), AttributeModifier.Operation.ADD_VALUE),
                            EquipmentSlotGroup.CHEST
                    )
                    .withModifierAdded(
                            AttributeRegistry.SPELL_POWER,
                            new AttributeModifier(MOD_MANTLE_SPELL_POWER, spellPowerFor(scaling, rankOrd), AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
                            EquipmentSlotGroup.CHEST
                    );
        }
    }

    /** Maná Máximo según el ordinal de reforja (-1 = sin reforjar). */
    public static double maxManaFor(MantleScaling sc, int rankOrd) {
        int maxOrd = ReforgeManager.MAX_REFORGE_RANK.ordinal();
        int r = Math.max(-1, Math.min(maxOrd, rankOrd));
        return sc.baseMana() + sc.manaPerRank() * (r + 1);
    }

    /** Poder Mágico (multiplicador de base) según el ordinal de reforja (-1 = sin reforjar). */
    public static double spellPowerFor(MantleScaling sc, int rankOrd) {
        int maxOrd = ReforgeManager.MAX_REFORGE_RANK.ordinal();
        if (rankOrd < 0) return sc.baseSpellPower();
        int r = Math.min(maxOrd, rankOrd);
        double t = maxOrd > 0 ? r / (double) maxOrd : 1.0;
        return sc.firstRankSpellPower() + (sc.maxRankSpellPower() - sc.firstRankSpellPower()) * t;
    }

    private static int rankOrdinal(ItemStack stack) {
        try {
            return ReforgeManager.getReforgeRankOrdinal(stack);
        } catch (Throwable ignored) {
            return -1;
        }
    }

    private ItemAttributeModifiers modifiersFor(int rankOrd) {
        int idx = Math.max(0, Math.min(modifiersByRank.length - 1, rankOrd + 1));
        return modifiersByRank[idx];
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers() {
        return modifiersByRank[0];
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        ItemAttributeModifiers custom = stack.get(DataComponents.ATTRIBUTE_MODIFIERS);
        if (custom != null && !custom.modifiers().isEmpty()) {
            return custom;
        }
        return modifiersFor(rankOrdinal(stack));
    }

    /** Indestructible: nunca pierde durabilidad. */
    @Override
    public boolean isDamageable(ItemStack stack) {
        return false;
    }

    @Override
    public <T extends net.minecraft.world.entity.LivingEntity> int damageItem(ItemStack stack, int amount, T entity,
                                                                              java.util.function.Consumer<Item> onBroken) {
        return 0;
    }

    /** Líneas descriptivas propias de cada variante. */
    protected void appendFlavorLines(List<Component> tooltip) {
        tooltip.add(Component.translatable("item.tenseicraft.magic_knight_mantle.desc1"));
        tooltip.add(Component.translatable("item.tenseicraft.magic_knight_mantle.desc2"));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltipComponents, TooltipFlag tooltipFlag) {
        appendFlavorLines(tooltipComponents);
        tooltipComponents.add(Component.translatable("item.tenseicraft.magic_knight_mantle.indestructible")
                .withStyle(ChatFormatting.GOLD));

        int rankOrd = rankOrdinal(stack);
        ThreatLevel rank = rankOrd >= 0 ? ThreatLevel.values()[rankOrd] : null;
        tooltipComponents.add(rank != null
                ? Component.translatable("item.tenseicraft.magic_knight_mantle.reforge_rank",
                        rank.getDisplayNameComponent().withStyle(rank.getColor()))
                : Component.translatable("item.tenseicraft.magic_knight_mantle.reforge_none").withStyle(ChatFormatting.DARK_GRAY));
        tooltipComponents.add(Component.translatable("item.tenseicraft.magic_knight_mantle.bonus_mana",
                String.format(Locale.ROOT, "%.0f", maxManaFor(scaling, rankOrd))).withStyle(ChatFormatting.AQUA));
        tooltipComponents.add(Component.translatable("item.tenseicraft.magic_knight_mantle.bonus_power",
                String.format(Locale.ROOT, "%.0f", spellPowerFor(scaling, rankOrd) * 100.0)).withStyle(ChatFormatting.LIGHT_PURPLE));
        if (rankOrd < ReforgeManager.MAX_REFORGE_RANK.ordinal()) {
            tooltipComponents.add(Component.translatable("item.tenseicraft.magic_knight_mantle.reforge_hint",
                    String.format(Locale.ROOT, "%.0f", maxManaFor(scaling, ReforgeManager.MAX_REFORGE_RANK.ordinal())),
                    String.format(Locale.ROOT, "%.0f", scaling.maxRankSpellPower() * 100.0)).withStyle(ChatFormatting.DARK_GRAY));
        }
        super.appendHoverText(stack, context, tooltipComponents, tooltipFlag);
    }
}
