package com.pablo.tenseicraft.reforge;

import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.items.AncientRingItem;
import com.pablo.tenseicraft.items.ExperienceAmuletItem;
import com.pablo.tenseicraft.items.GuildMedalItem;
import com.pablo.tenseicraft.items.MagicKnightMantleItem;
import com.pablo.tenseicraft.items.NightStalkerRingItem;
import com.pablo.tenseicraft.items.SoulCrystalItem;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.items.UndeadBeltItem;
import com.pablo.tenseicraft.items.WarriorRingItem;
import com.pablo.tenseicraft.items.WindBeltItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Núcleo del sistema de Reforjas y Gambling con Cristales de Alma.
 * Gestiona compatibilidad de equipo, NBT de rango (F..Génesis), cálculo de probabilidades
 * según densidad de cristales, tiradas de estadísticas/efectos y límite mortal de Megu.
 */
public final class ReforgeManager {

    public static final String TAG_ROOT = "RpgReforge";
    public static final String TAG_RANK = "RankOrdinal";
    public static final String TAG_DMG = "BonusDamage";
    public static final String TAG_ATK_SPD = "BonusAttackSpeed";
    public static final String TAG_HP = "BonusMaxHealth";
    public static final String TAG_ARMOR = "BonusArmor";
    public static final String TAG_SPEED = "BonusMoveSpeed";
    public static final String TAG_LUCK = "BonusLuck";
    public static final String TAG_MINING = "BonusMiningSpeed";
    public static final String TAG_EFFECTS = "Effects";
    public static final String TAG_BASE_MAX_DAMAGE = "BaseMaxDamage";
    public static final String TAG_BONUS_DURABILITY = "BonusDurability";

    // Estadísticas arcanas (accesorios mágicos: Iron's Spells y joyería de la Corte)
    public static final String TAG_MANA = "BonusMaxMana";
    public static final String TAG_MANA_REGEN = "BonusManaRegen";
    public static final String TAG_SPELL_POWER = "BonusSpellPower";
    public static final String TAG_CDR = "BonusCooldownReduction";
    public static final String TAG_CAST_TIME = "BonusCastTimeReduction";
    public static final String TAG_SPELL_RESIST = "BonusSpellResist";

    private static final net.minecraft.tags.TagKey<Item> CURIOS_SPELLBOOK = net.minecraft.tags.TagKey.create(
            net.minecraft.core.registries.Registries.ITEM,
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("curios", "spellbook"));

    /**
     * Accesorio arcano: anillos y amuletos de Iron's Spells (no los libros de hechizos) y la joyería de la Corte.
     * Al reforjarse reciben estadísticas mágicas en vez de físicas.
     */
    public static boolean isArcaneAccessory(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        Item item = stack.getItem();
        if (item instanceof com.pablo.tenseicraft.items.ArcaneJewelryItem) return true;
        if (!(item instanceof top.theillusivec4.curios.api.type.capability.ICurioItem)) return false;
        if (stack.is(CURIOS_SPELLBOOK)) return false;
        var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
        return "irons_spellbooks".equals(id.getNamespace());
    }

    /** Límite máximo de reforja (tanto con Megu como en el Yunque Mágico): Catástrofe. Génesis es imposible por reforja. */
    public static final ThreatLevel MAX_REFORGE_RANK = ThreatLevel.CATASTROPHE;
    public static final ThreatLevel MEGU_MAX_RANK = ThreatLevel.CATASTROPHE;

    public enum EffectType {
        REGENERATION("regeneration", "❤ Regeneración Vital", ChatFormatting.LIGHT_PURPLE, true),
        SPEED("speed", "💨 Celeridad del Viento", ChatFormatting.AQUA, true),
        STRENGTH("strength", "⚔ Fuerza Interior", ChatFormatting.RED, true),
        RESISTANCE("resistance", "🛡 Baluarte Protector", ChatFormatting.BLUE, true),
        LIFESTEAL("lifesteal", "🩸 Vampirismo", ChatFormatting.DARK_RED, false),
        FIRE_ASPECT("fire_aspect", "🔥 Filo Ígneo", ChatFormatting.GOLD, false),
        FROSTBITE("frostbite", "❄ Toque Gélido", ChatFormatting.AQUA, false),
        LIGHTNING("lightning", "⚡ Descarga Relámpago", ChatFormatting.YELLOW, false),
        VENOM("venom", "☠ Toxina Abisal", ChatFormatting.DARK_GREEN, false);

        private final String id;
        private final String displayName;
        private final ChatFormatting color;
        private final boolean passive;

        EffectType(String id, String displayName, ChatFormatting color, boolean passive) {
            this.id = id;
            this.displayName = displayName;
            this.color = color;
            this.passive = passive;
        }

        public String getId() { return id; }
        public String getDisplayName() { return displayName; }
        public ChatFormatting getColor() { return color; }
        public boolean isPassive() { return passive; }

        public static EffectType byId(String id) {
            if (id == null) return null;
            for (EffectType type : values()) {
                if (type.id.equals(id)) return type;
            }
            return null;
        }
    }

    private ReforgeManager() {}

    public static boolean isSpiritualSword(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.getItem() instanceof SpiritualSwordItem;
    }

    public static boolean canReforge(ItemStack stack) {
        if (stack == null || stack.isEmpty() || isSpiritualSword(stack) || stack.getMaxStackSize() > 1) {
            return false;
        }
        Item item = stack.getItem();
        if (item instanceof SoulCrystalItem || item instanceof PotionItem || item instanceof BlockItem || item instanceof SpawnEggItem) {
            return false;
        }
        if (item instanceof SwordItem
                || item instanceof DiggerItem
                || item instanceof TieredItem
                || item instanceof ArmorItem
                || item instanceof ProjectileWeaponItem
                || item instanceof TridentItem
                || item instanceof ShieldItem
                || item instanceof MaceItem
                || item instanceof MagicKnightMantleItem
                || item instanceof WindBeltItem
                || item instanceof UndeadBeltItem
                || item instanceof NightStalkerRingItem
                || stack.isDamageableItem()
                || (item instanceof top.theillusivec4.curios.api.type.capability.ICurioItem
                        && !(item instanceof GuildMedalItem))) {
            return true;
        }
        var mods = stack.get(DataComponents.ATTRIBUTE_MODIFIERS);
        return mods != null && !mods.modifiers().isEmpty();
    }

    public static int getAccessoryTierFromReforge(ItemStack stack) {
        int ord = getReforgeRankOrdinal(stack);
        if (ord >= ThreatLevel.HAZARD.ordinal()) return 3;
        if (ord >= ThreatLevel.B.ordinal()) return 2;
        return 1;
    }

    public static long getReforgeTencCost(ThreatLevel targetRank) {
        if (targetRank == null) return 0L;
        return switch (targetRank) {
            case F -> 60L;
            case E -> 110L;
            case D -> 190L;
            case C -> 320L;
            case B -> 540L;
            case A -> 850L;
            // Más allá de A: equipo de mid/endgame, imprescindible pero carísimo
            case HAZARD -> 9000L;
            case CALAMITY -> 20000L;
            case DISASTER -> 42000L;
            case GRAND_DISASTER -> 85000L;
            case CATASTROPHE -> 170000L;
            case GENESIS -> 999999L;
        };
    }

    /**
     * Coste en Tencs de reforjar un ítem concreto.
     * Las 4 Espadas Únicas de Espíritus (ISpiritWeapon) cuestan 5× más de lo normal.
     */
    public static long getReforgeTencCost(ItemStack stack, ThreatLevel targetRank) {
        long base = getReforgeTencCost(targetRank);
        if (stack != null && !stack.isEmpty() && stack.getItem() instanceof com.pablo.tenseicraft.items.spirit.ISpiritWeapon) {
            return base * 5L;
        }
        return base;
    }

    public static boolean canRepair(ItemStack stack) {
        return canReforge(stack) && stack.isDamageableItem() && stack.getDamageValue() > 0;
    }

    /**
     * Coste en Tencs de reparar un ítem por completo, según la durabilidad perdida y su rango de reforja:
     * de 40–120 sin reforjar a 600–1200 en Catástrofe (2× para las Espadas Únicas de Espíritus).
     */
    public static long getRepairTencCost(ItemStack stack) {
        if (!canRepair(stack)) return 0L;
        double lost = Math.min(1.0D, stack.getDamageValue() / (double) Math.max(1, stack.getMaxDamage()));
        double rank = Math.min(1.0D, (getReforgeRankOrdinal(stack) + 1) / (double) (MAX_REFORGE_RANK.ordinal() + 1));
        double min = 40.0D * Math.pow(15.0D, rank);
        double max = 120.0D * Math.pow(10.0D, rank);
        long cost = Math.round((min + (max - min) * lost) * repairRankMultiplier(getReforgeRank(stack)) / 5.0D) * 5L;
        return stack.getItem() instanceof com.pablo.tenseicraft.items.spirit.ISpiritWeapon ? cost * 2L : cost;
    }

    /** Mantener equipo más allá de A cuesta muchísimo más. */
    private static double repairRankMultiplier(ThreatLevel rank) {
        if (rank == null) return 1.0D;
        return switch (rank) {
            case HAZARD -> 4.0D;
            case CALAMITY -> 8.0D;
            case DISASTER -> 14.0D;
            case GRAND_DISASTER -> 22.0D;
            case CATASTROPHE, GENESIS -> 35.0D;
            default -> 1.0D;
        };
    }

    /**
     * Gemas de Alma Radiantes que consume reparar un ítem más allá de A (1 por rango por encima de A:
     * Hazard 1 … Catástrofe 5). 0 hasta A.
     */
    public static int getRepairGemCost(ItemStack stack) {
        int ord = getReforgeRankOrdinal(stack);
        return Math.max(0, ord - ThreatLevel.A.ordinal());
    }

    public static boolean isValidEquippedReforge(ItemStack stack, EquipmentSlot slot) {
        if (stack == null || stack.isEmpty() || getReforgeRankOrdinal(stack) < 0) {
            return false;
        }
        Item item = stack.getItem();
        if (slot.isArmor()) {
            return item instanceof ArmorItem || item instanceof Equipable;
        }
        if (slot == EquipmentSlot.OFFHAND) {
            return !(item instanceof ArmorItem)
                    && (item instanceof ShieldItem
                    || item instanceof SwordItem
                    || item instanceof ProjectileWeaponItem
                    || item instanceof TridentItem
                    || stack.is(Items.TOTEM_OF_UNDYING));
        }
        return !(item instanceof ArmorItem);
    }

    public static List<ItemStack> getActiveEquippedStacks(Player player) {
        List<ItemStack> list = new ArrayList<>();
        if (player == null) return list;

        ItemStack main = player.getMainHandItem();
        if (isValidEquippedReforge(main, EquipmentSlot.MAINHAND)) {
            list.add(main);
        }
        ItemStack off = player.getOffhandItem();
        if (isValidEquippedReforge(off, EquipmentSlot.OFFHAND)) {
            list.add(off);
        }
        EquipmentSlot[] armorSlots = {EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD};
        for (int i = 0; i < armorSlots.length && i < player.getInventory().armor.size(); i++) {
            ItemStack armor = player.getInventory().armor.get(i);
            if (isValidEquippedReforge(armor, armorSlots[i])) {
                list.add(armor);
            }
        }
        top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).ifPresent(inv ->
                inv.findCurios(stack -> !stack.isEmpty() && getReforgeRankOrdinal(stack) >= 0)
                        .forEach(sr -> list.add(sr.stack()))
        );
        return list;
    }

    @SuppressWarnings("deprecation")
    private static CompoundTag getRootTag(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        if (cd == null) return null;
        CompoundTag unsafe = cd.getUnsafe();
        if (unsafe != null && unsafe.contains(TAG_ROOT, Tag.TAG_COMPOUND)) {
            return unsafe.getCompound(TAG_ROOT);
        }
        return null;
    }

    public static int getReforgeRankOrdinal(ItemStack stack) {
        CompoundTag root = getRootTag(stack);
        if (root == null || !root.contains(TAG_RANK, Tag.TAG_INT)) {
            return -1;
        }
        int ord = root.getInt(TAG_RANK);
        ThreatLevel[] values = ThreatLevel.values();
        return (ord >= 0 && ord < values.length) ? ord : -1;
    }

    public static ThreatLevel getReforgeRank(ItemStack stack) {
        int ord = getReforgeRankOrdinal(stack);
        return (ord >= 0) ? ThreatLevel.values()[ord] : null;
    }

    public static ThreatLevel getNextTargetRank(ItemStack stack) {
        if (!canReforge(stack)) return null;
        int current = getReforgeRankOrdinal(stack);
        ThreatLevel[] values = ThreatLevel.values();
        if (current < 0) return ThreatLevel.F;
        if (current >= MAX_REFORGE_RANK.ordinal() || current >= values.length - 1) return null; // Tope Catástrofe (Génesis imposible)
        return values[current + 1];
    }

    public static double getStat(ItemStack stack, String key) {
        CompoundTag root = getRootTag(stack);
        return (root != null && root.contains(key)) ? root.getDouble(key) : 0.0;
    }

    public static Map<EffectType, Integer> getEffects(ItemStack stack) {
        Map<EffectType, Integer> map = new LinkedHashMap<>();
        CompoundTag root = getRootTag(stack);
        if (root == null || !root.contains(TAG_EFFECTS, Tag.TAG_COMPOUND)) {
            return map;
        }
        CompoundTag effTag = root.getCompound(TAG_EFFECTS);
        for (EffectType type : EffectType.values()) {
            if (effTag.contains(type.getId())) {
                int tier = Math.max(1, Math.min(3, effTag.getInt(type.getId())));
                map.put(type, tier);
            }
        }
        return map;
    }

    public static int getRequiredSoulPowerForMax(ThreatLevel rank) {
        if (rank == null) return 3;
        return switch (rank) {
            case F -> 3;
            case E -> 6;
            case D -> 12;
            case C -> 25;
            case B -> 50;
            case A -> 100;
            case HAZARD -> 400;
            case CALAMITY -> 900;
            case DISASTER -> 1800;
            case GRAND_DISASTER -> 3200;
            case CATASTROPHE -> 5000;
            case GENESIS -> 2500;
        };
    }

    /** Techo de probabilidad de éxito: 95% hasta A; más allá de A nunca es seguro (por eso existe el Refuerzo de Forja Ancestral). */
    public static double getMaxSuccessChance(ThreatLevel rank) {
        if (rank == null) return 95.0;
        return switch (rank) {
            case HAZARD -> 85.0;
            case CALAMITY -> 75.0;
            case DISASTER -> 65.0;
            case GRAND_DISASTER -> 55.0;
            case CATASTROPHE, GENESIS -> 45.0;
            default -> 95.0;
        };
    }

    /** El seguro se activa solo por defecto cuando se reforja más allá de A. */
    public static boolean isBeyondA(ThreatLevel rank) {
        return rank != null && rank.ordinal() > ThreatLevel.A.ordinal();
    }

    public static int computeSoulPower(int lesser, int resonant, int radiant, int primordial) {
        return Math.max(0, lesser)
                + Math.max(0, resonant) * 5
                + Math.max(0, radiant) * 25
                + Math.max(0, primordial) * 125;
    }

    public static float calculateSuccessChance(ThreatLevel targetRank, int lesser, int resonant,
                                               int radiant, int primordial, int playerLuckPoints) {
        int totalPower = computeSoulPower(lesser, resonant, radiant, primordial);
        if (totalPower <= 0 || targetRank == null) {
            return 0.0f;
        }
        int req = getRequiredSoulPowerForMax(targetRank);
        double ratio = Math.min(1.0, (double) totalPower / Math.max(1, req));
        double baseChance = 5.0 + 90.0 * Math.pow(ratio, 0.85);
        double luckBonus = Math.max(0, playerLuckPoints - 5) * 0.25;
        float clamped = (float) Math.min(getMaxSuccessChance(targetRank), Math.max(1.0, baseChance + luckBonus));
        return Math.round(clamped * 10.0f) / 10.0f;
    }

    /**
     * Aplica la mejora de rango y los rolls aleatorios de estadísticas/efectos sobre el ítem.
     * Preserva encantamientos, durabilidad y otros datos existentes del ítem.
     */
    public static String applySuccessfulReforge(ItemStack stack, RandomSource random) {
        return applySuccessfulReforge(stack, random, ReforgeUpgrades.Upgrade.RANDOM);
    }

    /**
     * Igual que {@link #applySuccessfulReforge(ItemStack, RandomSource)} pero con una mejora elegida en el
     * selector de Megu: en lugar de las tiradas aleatorias, se aplica de forma garantizada la mejora pedida
     * (estadística potenciada ×1.6 o +1 nivel de efecto). El crecimiento fijo de armadura y la durabilidad se mantienen.
     */
    public static String applySuccessfulReforge(ItemStack stack, RandomSource random, ReforgeUpgrades.Upgrade focus) {
        if (focus == null) focus = ReforgeUpgrades.Upgrade.RANDOM;
        ThreatLevel nextRank = getNextTargetRank(stack);
        if (nextRank == null) return "";

        CustomData cd = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        CompoundTag fullTag = cd.copyTag();
        CompoundTag root = fullTag.contains(TAG_ROOT, Tag.TAG_COMPOUND)
                ? fullTag.getCompound(TAG_ROOT).copy()
                : new CompoundTag();

        root.putInt(TAG_RANK, nextRank.ordinal());

        double scale = 1.0 + (nextRank.ordinal() * 0.55);
        boolean isArmorPiece = stack.getItem() instanceof ArmorItem;
        boolean isAccessoryItem = !isArmorPiece && (stack.getItem() instanceof top.theillusivec4.curios.api.type.capability.ICurioItem
                || stack.getItem() instanceof WindBeltItem
                || stack.getItem() instanceof UndeadBeltItem
                || stack.getItem() instanceof NightStalkerRingItem);

        List<String> gainNotes = new ArrayList<>();

        // Crecimiento garantizado fuerte para Armaduras (Cuero al máx > Voidsteel base; Voidsteel al máx = endgame)
        if (isArmorPiece) {
            double guaranteedArmor = round2(1.25 + (nextRank.ordinal() * 0.25));
            double guaranteedHp = round2(2.0 + (nextRank.ordinal() * 0.65));
            root.putDouble(TAG_ARMOR, round2(root.getDouble(TAG_ARMOR) + guaranteedArmor));
            root.putDouble(TAG_HP, round2(root.getDouble(TAG_HP) + guaranteedHp));
            gainNotes.add("§b+" + fmt(guaranteedArmor) + " Armadura");
            gainNotes.add("§d+" + fmt(guaranteedHp) + " HP");
        }

        // Los accesorios reciben siempre 2 rolls mejorados (1.35x) para que reforjarlos valga muchísimo la pena
        double rollMult = isAccessoryItem ? scale * 1.35 : scale;

        if (focus != ReforgeUpgrades.Upgrade.RANDOM) {
            if (focus.isStat()) {
                rollStat(root, focus, rollMult * 1.6, random, gainNotes);
            } else if (focus.effect() != null) {
                CompoundTag effTag = root.contains(TAG_EFFECTS, Tag.TAG_COMPOUND)
                        ? root.getCompound(TAG_EFFECTS).copy()
                        : new CompoundTag();
                EffectType chosen = focus.effect();
                int nextTier = Math.min(3, (effTag.contains(chosen.getId()) ? effTag.getInt(chosen.getId()) : 0) + 1);
                effTag.putInt(chosen.getId(), nextTier);
                root.put(TAG_EFFECTS, effTag);
                gainNotes.add(chosen.getColor() + chosen.getDisplayName() + " " + roman(nextTier));
            }
        } else {
        int statRolls = isAccessoryItem
                ? 2
                : ((nextRank.ordinal() >= ThreatLevel.B.ordinal() && random.nextFloat() < 0.70f) ? 2 : 1);

        boolean arcane = isArcaneAccessory(stack);
        for (int r = 0; r < statRolls; r++) {
            if (arcane) {
                List<ReforgeUpgrades.Upgrade> pool = ReforgeUpgrades.ARCANE_STATS;
                rollStat(root, pool.get(random.nextInt(pool.size())), rollMult, random, gainNotes);
                continue;
            }
            int pick = random.nextInt(6);
            switch (pick) {
                case 0 -> {
                    double add = round2((1.0 + random.nextDouble() * 1.6) * rollMult);
                    root.putDouble(TAG_DMG, round2(root.getDouble(TAG_DMG) + add));
                    gainNotes.add("§c+" + fmt(add) + " Daño");
                }
                case 1 -> {
                    double add = round3((0.03 + random.nextDouble() * 0.035) * rollMult);
                    root.putDouble(TAG_ATK_SPD, round3(root.getDouble(TAG_ATK_SPD) + add));
                    gainNotes.add("§e+" + fmt(add * 100.0) + "% Vel.Atq");
                }
                case 2 -> {
                    double add = round2((1.5 + random.nextDouble() * 2.0) * rollMult);
                    root.putDouble(TAG_HP, round2(root.getDouble(TAG_HP) + add));
                    gainNotes.add("§d+" + fmt(add) + " HP");
                }
                case 3 -> {
                    double add = round2((0.9 + random.nextDouble() * 1.2) * rollMult);
                    root.putDouble(TAG_ARMOR, round2(root.getDouble(TAG_ARMOR) + add));
                    gainNotes.add("§b+" + fmt(add) + " Armadura");
                }
                case 4 -> {
                    double add = round3((0.015 + random.nextDouble() * 0.02) * rollMult);
                    root.putDouble(TAG_SPEED, round3(root.getDouble(TAG_SPEED) + add));
                    gainNotes.add("§a+" + fmt(add * 100.0) + "% Velocidad");
                }
                default -> {
                    double add = round2((0.6 + random.nextDouble() * 0.8) * rollMult);
                    root.putDouble(TAG_LUCK, round2(root.getDouble(TAG_LUCK) + add));
                    gainNotes.add("§a+" + fmt(add) + " Suerte");
                }
            }
        }

        // Roll de efecto especial (65% en F..C, 100% en B..Génesis)
        float effChance = (nextRank.ordinal() >= ThreatLevel.B.ordinal()) ? 1.0f : 0.65f;
        if (random.nextFloat() < effChance) {
            CompoundTag effTag = root.contains(TAG_EFFECTS, Tag.TAG_COMPOUND)
                    ? root.getCompound(TAG_EFFECTS).copy()
                    : new CompoundTag();

            // Construir candidatos que aún no estén en Tier 3
            List<EffectType> candidates = new ArrayList<>();
            boolean passiveOnly = isArmorPiece || isAccessoryItem;
            for (EffectType type : EffectType.values()) {
                // Armaduras y accesorios priorizan efectos pasivos; armas pueden llevar pasivos y de impacto
                if (passiveOnly && !type.isPassive()) continue;
                int curTier = effTag.contains(type.getId()) ? effTag.getInt(type.getId()) : 0;
                if (curTier < 3) {
                    candidates.add(type);
                }
            }

            if (!candidates.isEmpty()) {
                EffectType chosen = candidates.get(random.nextInt(candidates.size()));
                int nextTier = Math.min(3, (effTag.contains(chosen.getId()) ? effTag.getInt(chosen.getId()) : 0) + 1);
                effTag.putInt(chosen.getId(), nextTier);
                root.put(TAG_EFFECTS, effTag);
                gainNotes.add(chosen.getColor() + chosen.getDisplayName() + " " + roman(nextTier));
            }
        }
        } // fin de tiradas aleatorias

        // Aumento de durabilidad máxima en ítems desgastables (+15% por rango de reforja)
        if (stack.isDamageableItem()) {
            int baseMax = root.contains(TAG_BASE_MAX_DAMAGE, Tag.TAG_INT)
                    ? root.getInt(TAG_BASE_MAX_DAMAGE)
                    : stack.getMaxDamage();
            if (baseMax <= 0) baseMax = Math.max(1, stack.getMaxDamage());
            root.putInt(TAG_BASE_MAX_DAMAGE, baseMax);

            int bonusDur = Math.max(10 * (nextRank.ordinal() + 1),
                    (int) Math.round(baseMax * 0.15D * (nextRank.ordinal() + 1)));
            int newMax = Math.min(1_000_000, baseMax + bonusDur);
            int prevBonus = root.getInt(TAG_BONUS_DURABILITY);
            int addedDur = Math.max(0, bonusDur - prevBonus);
            root.putInt(TAG_BONUS_DURABILITY, bonusDur);

            stack.set(DataComponents.MAX_DAMAGE, newMax);
            if (stack.getDamageValue() > 0) {
                int repaired = Math.max(1, stack.getDamageValue() / 4);
                stack.setDamageValue(Math.max(0, stack.getDamageValue() - repaired));
            }
            if (addedDur > 0) {
                gainNotes.add("§3+" + addedDur + " Durab.");
            }
        }

        // Si es uno de los accesorios mejorables, actualizar también su tier automáticamente
        if (stack.getItem() instanceof ExperienceAmuletItem) {
            int newTier = nextRank.ordinal() >= ThreatLevel.HAZARD.ordinal() ? 3 : (nextRank.ordinal() >= ThreatLevel.B.ordinal() ? 2 : 1);
            fullTag.putInt("AmuletTier", newTier);
        } else if (stack.getItem() instanceof WarriorRingItem) {
            int newTier = nextRank.ordinal() >= ThreatLevel.HAZARD.ordinal() ? 3 : (nextRank.ordinal() >= ThreatLevel.B.ordinal() ? 2 : 1);
            fullTag.putInt("RingTier", newTier);
        } else if (stack.getItem() instanceof AncientRingItem) {
            int newTier = nextRank.ordinal() >= ThreatLevel.HAZARD.ordinal() ? 3 : (nextRank.ordinal() >= ThreatLevel.B.ordinal() ? 2 : 1);
            fullTag.putInt("AncientRingTier", newTier);
        }

        fullTag.put(TAG_ROOT, root);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(fullTag));

        return nextRank.getShortBadge().getString() + " §8| " + String.join(" §7• ", gainNotes);
    }

    /** Tirada de una estadística concreta (usada por el selector de mejoras). */
    private static void rollStat(CompoundTag root, ReforgeUpgrades.Upgrade u, double mult, RandomSource random, List<String> notes) {
        switch (u) {
            case DAMAGE -> {
                double add = round2((1.0 + random.nextDouble() * 1.6) * mult);
                root.putDouble(TAG_DMG, round2(root.getDouble(TAG_DMG) + add));
                notes.add("§c+" + fmt(add) + " Daño");
            }
            case ATTACK_SPEED -> {
                double add = round3((0.03 + random.nextDouble() * 0.035) * mult);
                root.putDouble(TAG_ATK_SPD, round3(root.getDouble(TAG_ATK_SPD) + add));
                notes.add("§e+" + fmt(add * 100.0) + "% Vel.Atq");
            }
            case MAX_HEALTH -> {
                double add = round2((1.5 + random.nextDouble() * 2.0) * mult);
                root.putDouble(TAG_HP, round2(root.getDouble(TAG_HP) + add));
                notes.add("§d+" + fmt(add) + " HP");
            }
            case ARMOR -> {
                double add = round2((0.9 + random.nextDouble() * 1.2) * mult);
                root.putDouble(TAG_ARMOR, round2(root.getDouble(TAG_ARMOR) + add));
                notes.add("§b+" + fmt(add) + " Armadura");
            }
            case MOVE_SPEED -> {
                double add = round3((0.015 + random.nextDouble() * 0.02) * mult);
                root.putDouble(TAG_SPEED, round3(root.getDouble(TAG_SPEED) + add));
                notes.add("§a+" + fmt(add * 100.0) + "% Velocidad");
            }
            case LUCK -> {
                double add = round2((0.6 + random.nextDouble() * 0.8) * mult);
                root.putDouble(TAG_LUCK, round2(root.getDouble(TAG_LUCK) + add));
                notes.add("§a+" + fmt(add) + " Suerte");
            }
            case MINING_SPEED -> {
                double add = round3((0.06 + random.nextDouble() * 0.06) * mult);
                root.putDouble(TAG_MINING, round3(root.getDouble(TAG_MINING) + add));
                notes.add("§6+" + fmt(add * 100.0) + "% Vel. Minado");
            }
            // Arcanas (valores por tirada antes del multiplicador de rango; ver ReforgeUpgrades.ARCANE_STATS)
            case MAX_MANA -> {
                double add = round2((5.0 + random.nextDouble() * 4.0) * mult);
                root.putDouble(TAG_MANA, round2(root.getDouble(TAG_MANA) + add));
                notes.add("§9+" + fmt(add) + " Maná");
            }
            case MANA_REGEN -> {
                double add = round3((0.008 + random.nextDouble() * 0.008) * mult);
                root.putDouble(TAG_MANA_REGEN, round3(root.getDouble(TAG_MANA_REGEN) + add));
                notes.add("§b+" + fmt(add * 100.0) + "% Regen. Maná");
            }
            case SPELL_POWER -> {
                double add = round3((0.005 + random.nextDouble() * 0.005) * mult);
                root.putDouble(TAG_SPELL_POWER, round3(root.getDouble(TAG_SPELL_POWER) + add));
                notes.add("§d+" + fmt(add * 100.0) + "% Poder Hechizo");
            }
            case COOLDOWN -> {
                double add = round3((0.004 + random.nextDouble() * 0.004) * mult);
                root.putDouble(TAG_CDR, round3(root.getDouble(TAG_CDR) + add));
                notes.add("§3+" + fmt(add * 100.0) + "% Red. Enfriamiento");
            }
            case CAST_TIME -> {
                double add = round3((0.004 + random.nextDouble() * 0.004) * mult);
                root.putDouble(TAG_CAST_TIME, round3(root.getDouble(TAG_CAST_TIME) + add));
                notes.add("§e+" + fmt(add * 100.0) + "% Red. Lanzamiento");
            }
            case SPELL_RESIST -> {
                double add = round3((0.005 + random.nextDouble() * 0.005) * mult);
                root.putDouble(TAG_SPELL_RESIST, round3(root.getDouble(TAG_SPELL_RESIST) + add));
                notes.add("§5+" + fmt(add * 100.0) + "% Res. Mágica");
            }
            default -> { }
        }
    }

    public static String roman(int tier) {
        return switch (tier) {
            case 2 -> "II";
            case 3 -> "III";
            default -> "I";
        };
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static double round3(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }

    private static String fmt(double v) {
        return String.format(Locale.ROOT, "%.1f", v);
    }
}
