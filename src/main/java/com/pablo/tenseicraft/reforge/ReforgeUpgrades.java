package com.pablo.tenseicraft.reforge;

import com.pablo.tenseicraft.data.ThreatLevel;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Selector de mejoras de Megu: cada tipo de equipo (arma cuerpo a cuerpo, arma a distancia, armadura,
 * escudo, herramienta) tiene un catálogo cerrado de mejoras que el jugador puede elegir antes de reforjar.
 * "Aleatoria" mantiene el comportamiento clásico (más tiradas pero sin control) al coste base;
 * las mejoras dirigidas cuestan más y garantizan el resultado elegido.
 * Los accesorios arcanos (Iron's Spells y joyería de la Corte) eligen entre estadísticas mágicas; el resto de
 * accesorios (anillos, mantos, cinturones, amuletos) no tiene selector y sigue con su evolución aleatoria.
 */
public final class ReforgeUpgrades {

    private ReforgeUpgrades() {}

    public enum Category { MELEE, RANGED, ARMOR, SHIELD, TOOL, ARCANE, ACCESSORY }

    public enum Upgrade {
        RANDOM("random", null, null, ChatFormatting.GOLD, "✦"),
        DAMAGE("damage", ReforgeManager.TAG_DMG, null, ChatFormatting.RED, "⚔"),
        ATTACK_SPEED("attack_speed", ReforgeManager.TAG_ATK_SPD, null, ChatFormatting.YELLOW, "➹"),
        MAX_HEALTH("max_health", ReforgeManager.TAG_HP, null, ChatFormatting.LIGHT_PURPLE, "❤"),
        ARMOR("armor", ReforgeManager.TAG_ARMOR, null, ChatFormatting.AQUA, "⛨"),
        MOVE_SPEED("move_speed", ReforgeManager.TAG_SPEED, null, ChatFormatting.GREEN, "»"),
        LUCK("luck", ReforgeManager.TAG_LUCK, null, ChatFormatting.GREEN, "☘"),
        MINING_SPEED("mining_speed", ReforgeManager.TAG_MINING, null, ChatFormatting.GOLD, "⛏"),
        REGENERATION("regeneration", null, ReforgeManager.EffectType.REGENERATION, ChatFormatting.LIGHT_PURPLE, "❤"),
        RESISTANCE("resistance", null, ReforgeManager.EffectType.RESISTANCE, ChatFormatting.BLUE, "🛡"),
        SPEED("speed", null, ReforgeManager.EffectType.SPEED, ChatFormatting.AQUA, "💨"),
        STRENGTH("strength", null, ReforgeManager.EffectType.STRENGTH, ChatFormatting.RED, "⚔"),
        LIFESTEAL("lifesteal", null, ReforgeManager.EffectType.LIFESTEAL, ChatFormatting.DARK_RED, "🩸"),
        FIRE_ASPECT("fire_aspect", null, ReforgeManager.EffectType.FIRE_ASPECT, ChatFormatting.GOLD, "🔥"),
        FROSTBITE("frostbite", null, ReforgeManager.EffectType.FROSTBITE, ChatFormatting.AQUA, "❄"),
        LIGHTNING("lightning", null, ReforgeManager.EffectType.LIGHTNING, ChatFormatting.YELLOW, "⚡"),
        VENOM("venom", null, ReforgeManager.EffectType.VENOM, ChatFormatting.DARK_GREEN, "☠"),
        MAX_MANA("max_mana", ReforgeManager.TAG_MANA, null, ChatFormatting.BLUE, "✧"),
        MANA_REGEN("mana_regen", ReforgeManager.TAG_MANA_REGEN, null, ChatFormatting.AQUA, "↻"),
        SPELL_POWER("spell_power", ReforgeManager.TAG_SPELL_POWER, null, ChatFormatting.LIGHT_PURPLE, "✦"),
        COOLDOWN("cooldown", ReforgeManager.TAG_CDR, null, ChatFormatting.DARK_AQUA, "⌛"),
        CAST_TIME("cast_time", ReforgeManager.TAG_CAST_TIME, null, ChatFormatting.YELLOW, "➤"),
        SPELL_RESIST("spell_resist", ReforgeManager.TAG_SPELL_RESIST, null, ChatFormatting.DARK_PURPLE, "◈");

        private final String id;
        @Nullable private final String statTag;
        @Nullable private final ReforgeManager.EffectType effect;
        private final ChatFormatting color;
        private final String glyph;

        Upgrade(String id, @Nullable String statTag, @Nullable ReforgeManager.EffectType effect,
                ChatFormatting color, String glyph) {
            this.id = id;
            this.statTag = statTag;
            this.effect = effect;
            this.color = color;
            this.glyph = glyph;
        }

        public String id() { return id; }
        @Nullable public String statTag() { return statTag; }
        @Nullable public ReforgeManager.EffectType effect() { return effect; }
        public ChatFormatting color() { return color; }
        public String glyph() { return glyph; }
        public boolean isStat() { return statTag != null; }
        public boolean isEffect() { return effect != null; }

        public Component displayName() {
            if (effect != null) {
                return Component.translatable("tenseicraft.reforge.effect." + effect.getId());
            }
            return Component.translatable("tenseicraft.reforge.upgrade." + id);
        }

        public Component description() {
            return Component.translatable("tenseicraft.reforge.upgrade." + id + ".desc");
        }

        public static Upgrade byId(@Nullable String id) {
            if (id == null || id.isEmpty()) return RANDOM;
            for (Upgrade u : values()) {
                if (u.id.equals(id.toLowerCase(Locale.ROOT))) return u;
            }
            return RANDOM;
        }
    }

    /** Estadísticas que puede recibir un accesorio arcano (selector y tiradas aleatorias). */
    public static final List<Upgrade> ARCANE_STATS = List.of(Upgrade.MAX_MANA, Upgrade.MANA_REGEN,
            Upgrade.SPELL_POWER, Upgrade.COOLDOWN, Upgrade.CAST_TIME, Upgrade.SPELL_RESIST);

    public static Category categoryOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return Category.ACCESSORY;
        if (ReforgeManager.isArcaneAccessory(stack)) return Category.ARCANE;
        Item item = stack.getItem();
        if (item instanceof ArmorItem) return Category.ARMOR;
        if (item instanceof ShieldItem) return Category.SHIELD;
        if (item instanceof ProjectileWeaponItem) return Category.RANGED;
        if (item instanceof SwordItem || item instanceof AxeItem || item instanceof MaceItem || item instanceof TridentItem) {
            return Category.MELEE;
        }
        if (item instanceof DiggerItem) return Category.TOOL;
        return Category.ACCESSORY;
    }

    /** Mejoras disponibles para el ítem (siempre empieza por RANDOM). */
    public static List<Upgrade> optionsFor(ItemStack stack) {
        List<Upgrade> list = new ArrayList<>();
        list.add(Upgrade.RANDOM);
        switch (categoryOf(stack)) {
            case MELEE -> list.addAll(List.of(Upgrade.DAMAGE, Upgrade.ATTACK_SPEED, Upgrade.LIFESTEAL,
                    Upgrade.FIRE_ASPECT, Upgrade.FROSTBITE, Upgrade.LIGHTNING, Upgrade.VENOM, Upgrade.STRENGTH));
            case RANGED -> list.addAll(List.of(Upgrade.DAMAGE, Upgrade.LIFESTEAL, Upgrade.FIRE_ASPECT,
                    Upgrade.FROSTBITE, Upgrade.LIGHTNING, Upgrade.VENOM, Upgrade.MOVE_SPEED, Upgrade.SPEED));
            case ARMOR -> list.addAll(List.of(Upgrade.ARMOR, Upgrade.MAX_HEALTH, Upgrade.REGENERATION,
                    Upgrade.RESISTANCE, Upgrade.MOVE_SPEED, Upgrade.SPEED, Upgrade.LUCK));
            case SHIELD -> list.addAll(List.of(Upgrade.ARMOR, Upgrade.MAX_HEALTH, Upgrade.REGENERATION,
                    Upgrade.RESISTANCE));
            case TOOL -> list.addAll(List.of(Upgrade.MINING_SPEED, Upgrade.LUCK, Upgrade.MOVE_SPEED, Upgrade.SPEED));
            case ARCANE -> list.addAll(ARCANE_STATS);
            case ACCESSORY -> { }
        }
        return list;
    }

    public static boolean hasSelector(ItemStack stack) {
        return categoryOf(stack) != Category.ACCESSORY;
    }

    /** Rango mínimo del objetivo de reforja para subir un efecto a cada nivel (I, II, III). */
    public static ThreatLevel minRankForTier(int tier) {
        return switch (tier) {
            case 1 -> ThreatLevel.F;
            case 2 -> ThreatLevel.D;
            default -> ThreatLevel.B;
        };
    }

    public static int currentTier(ItemStack stack, Upgrade u) {
        if (u.effect() == null) return 0;
        Map<ReforgeManager.EffectType, Integer> fx = ReforgeManager.getEffects(stack);
        return fx.getOrDefault(u.effect(), 0);
    }

    /**
     * @return null si la mejora puede aplicarse; si no, la clave de traducción del motivo.
     */
    @Nullable
    public static String lockReason(ItemStack stack, @Nullable ThreatLevel nextRank, Upgrade u) {
        if (u == Upgrade.RANDOM) return null;
        if (!optionsFor(stack).contains(u)) return "tenseicraft.reforge.upgrade.lock.not_for_item";
        if (nextRank == null) return "tenseicraft.gui.reforge.tip_max";
        if (u.isEffect()) {
            int tier = currentTier(stack, u);
            if (tier >= 3) return "tenseicraft.reforge.upgrade.lock.maxed";
            if (nextRank.ordinal() < minRankForTier(tier + 1).ordinal()) {
                return "tenseicraft.reforge.upgrade.lock.rank";
            }
        }
        return null;
    }

    /** Multiplicador sobre el coste base de Tencs. */
    public static double costMultiplier(ItemStack stack, Upgrade u) {
        if (u == Upgrade.RANDOM) return 1.0;
        if (u.isStat()) return 1.5;
        int nextTier = currentTier(stack, u) + 1;
        return switch (nextTier) {
            case 1 -> 1.75;
            case 2 -> 2.25;
            default -> 3.0;
        };
    }

    public static long tencCost(ItemStack stack, @Nullable ThreatLevel nextRank, Upgrade u) {
        long base = ReforgeManager.getReforgeTencCost(stack, nextRank);
        return Math.round(base * costMultiplier(stack, u));
    }
}
