package com.pablo.tenseicraft.economy;

import com.pablo.tenseicraft.items.AncientRingItem;
import com.pablo.tenseicraft.items.ExperienceAmuletItem;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.items.WarriorRingItem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;

import java.util.List;
import java.util.function.Supplier;

/**
 * Catálogo oficial de tiendas de facción (Magos de la Corte y Segadores Espirituales).
 * Todos los precios se cobran mediante la Bolsa Virtual de Tencs (TencEconomyHelper).
 */
public final class FactionShopCatalog {

    public static final String SHOP_COURT_MAGES = "court_mages";
    public static final String SHOP_SPIRITUAL_REAPERS = "spiritual_reapers";
    public static final String SHOP_MEGU_FORGE = "megu_forge";
    public static final String SHOP_ADVENTURERS_GUILD = "adventurers_guild";
    public static final String SHOP_ALCHEMIST = "alchemist";
    /** Encargos de los maestros de Altair: cada uno hace un accesorio a pedido. */
    public static final String SHOP_TOMPER = "tomper_atelier";
    public static final String SHOP_CROAKY = "croaky_pond";
    public static final String SHOP_KAELEN = "kaelen_wind";

    /** Material que la oferta consume del inventario además de los Tencs (forja de Megu). */
    public record ShopIngredient(Supplier<? extends ItemLike> item, int count) {
        public Item asItem() {
            return item.get().asItem();
        }

        public ItemStack displayStack() {
            return new ItemStack(asItem(), count);
        }
    }

    public record ShopOffer(
            String offerId,
            Supplier<ItemStack> stackFactory,
            long tencCost,
            String subtitleKey,
            List<ShopIngredient> ingredients
    ) {
        public ShopOffer(String offerId, Supplier<ItemStack> stackFactory, long tencCost, String subtitleKey) {
            this(offerId, stackFactory, tencCost, subtitleKey, List.of());
        }

        public ItemStack createStack() {
            return stackFactory.get();
        }

        public boolean hasIngredients() {
            return !ingredients.isEmpty();
        }
    }

    /** Forja de Metal Antiguo: N lingotes + 1 plano + Tencs. */
    private static ShopOffer ancientForge(String id, Supplier<? extends ItemLike> result, int ingots, long tencs) {
        return new ShopOffer(id, () -> new ItemStack(result.get()), tencs,
                "tenseicraft.faction_shop.offer.ancient_forge",
                List.of(new ShopIngredient(ModItems.ANCIENT_METAL_INGOT, ingots),
                        new ShopIngredient(ModItems.ANCIENT_METAL_BLUEPRINT, 1)));
    }

    private static final List<ShopOffer> COURT_MAGE_OFFERS = List.of(
            new ShopOffer("cm_mana_crystal_ring",
                    () -> new ItemStack(ModItems.MANA_CRYSTAL_RING.get()),
                    500L, "tenseicraft.faction_shop.offer.mana_crystal_ring"),
            new ShopOffer("cm_mana_focus_pendant",
                    () -> new ItemStack(ModItems.MANA_FOCUS_PENDANT.get()),
                    1200L, "tenseicraft.faction_shop.offer.mana_focus_pendant"),
            new ShopOffer("cm_court_arcane_ring",
                    () -> new ItemStack(ModItems.COURT_ARCANE_RING.get()),
                    2200L, "tenseicraft.faction_shop.offer.court_arcane_ring"),
            new ShopOffer("cm_archmage_amethyst_amulet",
                    () -> new ItemStack(ModItems.ARCHMAGE_AMETHYST_AMULET.get()),
                    5500L, "tenseicraft.faction_shop.offer.archmage_amethyst_amulet"),
            new ShopOffer("cm_magic_knight_mantle",
                    () -> new ItemStack(ModItems.MAGIC_KNIGHT_MANTLE.get()),
                    1800L, "tenseicraft.faction_shop.offer.magic_knight_mantle"),
            new ShopOffer("cm_high_exp_bottle",
                    () -> new ItemStack(ModItems.HIGH_EXPERIENCE_BOTTLE.get(), 2),
                    350L, "tenseicraft.faction_shop.offer.high_exp_bottle"),
            new ShopOffer("cm_court_brooch",
                    () -> new ItemStack(ModItems.COURT_BROOCH.get()),
                    1600L, "tenseicraft.faction_shop.offer.court_brooch")
    );

    private static final List<ShopOffer> SPIRITUAL_REAPER_OFFERS = List.of(
            new ShopOffer("sr_lesser_soul_fragment",
                    () -> new ItemStack(ModItems.LESSER_SOUL_FRAGMENT.get(), 2),
                    250L, "tenseicraft.faction_shop.offer.lesser_soul_fragment"),
            new ShopOffer("sr_resonant_soul_crystal",
                    () -> new ItemStack(ModItems.RESONANT_SOUL_CRYSTAL.get()),
                    900L, "tenseicraft.faction_shop.offer.resonant_soul_crystal"),
            new ShopOffer("sr_radiant_soul_gem",
                    () -> new ItemStack(ModItems.RADIANT_SOUL_GEM.get()),
                    3200L, "tenseicraft.faction_shop.offer.radiant_soul_gem"),
            new ShopOffer("sr_primordial_soul_core",
                    () -> new ItemStack(ModItems.PRIMORDIAL_SOUL_CORE.get()),
                    12000L, "tenseicraft.faction_shop.offer.primordial_soul_core"),
            new ShopOffer("sr_rpg_exp_bottle",
                    () -> new ItemStack(ModItems.RPG_EXPERIENCE_BOTTLE.get()),
                    1500L, "tenseicraft.faction_shop.offer.rpg_exp_bottle"),
            new ShopOffer("sr_reaper_seal",
                    () -> new ItemStack(ModItems.REAPER_SEAL.get()),
                    1600L, "tenseicraft.faction_shop.offer.reaper_seal")
    );

    private static final List<ShopOffer> MEGU_FORGE_OFFERS = List.of(
            ancientForge("mg_ancient_helmet", ModItems.ANCIENT_METAL_HELMET, 5, 650L),
            ancientForge("mg_ancient_chestplate", ModItems.ANCIENT_METAL_CHESTPLATE, 8, 1000L),
            ancientForge("mg_ancient_leggings", ModItems.ANCIENT_METAL_LEGGINGS, 7, 900L),
            ancientForge("mg_ancient_boots", ModItems.ANCIENT_METAL_BOOTS, 4, 550L),
            ancientForge("mg_ancient_sword", ModItems.ANCIENT_METAL_SWORD, 2, 500L),
            ancientForge("mg_ancient_pickaxe", ModItems.ANCIENT_METAL_PICKAXE, 3, 450L),
            ancientForge("mg_ancient_axe", ModItems.ANCIENT_METAL_AXE, 3, 450L),
            ancientForge("mg_ancient_shovel", ModItems.ANCIENT_METAL_SHOVEL, 1, 250L),
            ancientForge("mg_ancient_hoe", ModItems.ANCIENT_METAL_HOE, 2, 300L),
            new ShopOffer("mg_warrior_ring",
                    () -> {
                        ItemStack s = new ItemStack(ModItems.WARRIOR_RING.get());
                        WarriorRingItem.setTier(s, 1);
                        return s;
                    },
                    950L, "tenseicraft.faction_shop.offer.warrior_ring"),
            new ShopOffer("mg_experience_amulet",
                    () -> {
                        ItemStack s = new ItemStack(ModItems.EXPERIENCE_AMULET.get());
                        ExperienceAmuletItem.setTier(s, 1);
                        return s;
                    },
                    950L, "tenseicraft.faction_shop.offer.experience_amulet"),
            new ShopOffer("mg_ancient_ring",
                    () -> {
                        ItemStack s = new ItemStack(ModItems.ANCIENT_RING.get());
                        AncientRingItem.setTier(s, 1);
                        return s;
                    },
                    1200L, "tenseicraft.faction_shop.offer.ancient_ring"),
            new ShopOffer("mg_soul_reliquary",
                    () -> new ItemStack(ModItems.SOUL_RELIQUARY.get()),
                    2000L, "tenseicraft.faction_shop.offer.soul_reliquary",
                    List.of(new ShopIngredient(ModItems.RESONANT_SOUL_CRYSTAL, 1))),
            new ShopOffer("mg_void_setting_ring",
                    () -> new ItemStack(ModItems.VOID_SETTING_RING.get()),
                    2500L, "tenseicraft.faction_shop.offer.void_setting_ring",
                    List.of(new ShopIngredient(ModItems.VOID_DUST, 16))),
            new ShopOffer("mg_voidsteel_belt",
                    () -> new ItemStack(ModItems.VOIDSTEEL_BELT.get()),
                    6000L, "tenseicraft.faction_shop.offer.voidsteel_belt",
                    List.of(new ShopIngredient(ModItems.VOIDSTEEL_INGOT, 4))),
            new ShopOffer("mg_anvil",
                    () -> new ItemStack(Items.ANVIL),
                    120L, "tenseicraft.faction_shop.offer.anvil"),
            new ShopOffer("mg_enchanting_table",
                    () -> new ItemStack(Items.ENCHANTING_TABLE),
                    220L, "tenseicraft.faction_shop.offer.enchanting_table"),
            new ShopOffer("mg_coal",
                    () -> new ItemStack(Items.COAL, 16),
                    40L, "tenseicraft.faction_shop.offer.mineral_coal"),
            new ShopOffer("mg_copper",
                    () -> new ItemStack(Items.COPPER_INGOT, 16),
                    55L, "tenseicraft.faction_shop.offer.mineral_copper"),
            new ShopOffer("mg_iron",
                    () -> new ItemStack(Items.IRON_INGOT, 8),
                    90L, "tenseicraft.faction_shop.offer.mineral_iron"),
            new ShopOffer("mg_gold",
                    () -> new ItemStack(Items.GOLD_INGOT, 8),
                    120L, "tenseicraft.faction_shop.offer.mineral_gold"),
            new ShopOffer("mg_redstone",
                    () -> new ItemStack(Items.REDSTONE, 16),
                    65L, "tenseicraft.faction_shop.offer.mineral_redstone"),
            new ShopOffer("mg_lapis",
                    () -> new ItemStack(Items.LAPIS_LAZULI, 16),
                    75L, "tenseicraft.faction_shop.offer.mineral_lapis"),
            new ShopOffer("mg_amethyst",
                    () -> new ItemStack(Items.AMETHYST_SHARD, 8),
                    100L, "tenseicraft.faction_shop.offer.mineral_amethyst"),
            new ShopOffer("mg_diamond",
                    () -> new ItemStack(Items.DIAMOND, 2),
                    260L, "tenseicraft.faction_shop.offer.mineral_diamond"),
            new ShopOffer("mg_emerald",
                    () -> new ItemStack(Items.EMERALD, 4),
                    180L, "tenseicraft.faction_shop.offer.mineral_emerald"),
            new ShopOffer("mg_quartz",
                    () -> new ItemStack(Items.QUARTZ, 16),
                    70L, "tenseicraft.faction_shop.offer.mineral_quartz")
    );

    /** Intendencia del Gremio: suministros de campaña para aventureros (descuento según la medalla del Gremio). */
    private static final List<ShopOffer> GUILD_OFFERS = List.of(
            new ShopOffer("ag_healing_potion",
                    () -> new ItemStack(ModItems.PRISMATIC_HEALING_POTION.get(), 2),
                    160L, "tenseicraft.faction_shop.offer.guild_healing"),
            new ShopOffer("ag_strength_potion",
                    () -> new ItemStack(ModItems.PRISMATIC_STRENGTH_POTION.get()),
                    140L, "tenseicraft.faction_shop.offer.guild_strength"),
            new ShopOffer("ag_swiftness_potion",
                    () -> new ItemStack(ModItems.PRISMATIC_SWIFTNESS_POTION.get()),
                    110L, "tenseicraft.faction_shop.offer.guild_swiftness"),
            new ShopOffer("ag_escape_scroll",
                    () -> new ItemStack(ModItems.ESCAPE_SCROLL.get()),
                    260L, "tenseicraft.faction_shop.offer.guild_escape"),
            new ShopOffer("ag_golden_apples",
                    () -> new ItemStack(Items.GOLDEN_APPLE, 2),
                    180L, "tenseicraft.faction_shop.offer.guild_apples"),
            new ShopOffer("ag_ender_pearls",
                    () -> new ItemStack(Items.ENDER_PEARL, 4),
                    120L, "tenseicraft.faction_shop.offer.guild_pearls"),
            new ShopOffer("ag_rations",
                    () -> new ItemStack(Items.COOKED_BEEF, 16),
                    45L, "tenseicraft.faction_shop.offer.guild_rations"),
            new ShopOffer("ag_arrows",
                    () -> new ItemStack(Items.ARROW, 32),
                    35L, "tenseicraft.faction_shop.offer.guild_arrows"),
            new ShopOffer("ag_shield",
                    () -> new ItemStack(Items.SHIELD),
                    60L, "tenseicraft.faction_shop.offer.guild_shield"),
            new ShopOffer("ag_spyglass",
                    () -> new ItemStack(Items.SPYGLASS),
                    90L, "tenseicraft.faction_shop.offer.guild_spyglass"),
            new ShopOffer("ag_high_exp_bottle",
                    () -> new ItemStack(ModItems.HIGH_EXPERIENCE_BOTTLE.get(), 2),
                    320L, "tenseicraft.faction_shop.offer.high_exp_bottle"),
            new ShopOffer("ag_totem",
                    () -> new ItemStack(Items.TOTEM_OF_UNDYING),
                    2800L, "tenseicraft.faction_shop.offer.guild_totem"),
            new ShopOffer("ag_travel_compass",
                    () -> new ItemStack(ModItems.TRAVEL_COMPASS.get()),
                    150L, "tenseicraft.faction_shop.offer.travel_compass"),
            new ShopOffer("ag_foreman_ring",
                    () -> new ItemStack(ModItems.FOREMAN_RING.get()),
                    1800L, "tenseicraft.faction_shop.offer.foreman_ring")
    );

    private static final List<ShopOffer> TOMPER_OFFERS = List.of(
            new ShopOffer("tp_thread_spool_charm",
                    () -> new ItemStack(ModItems.THREAD_SPOOL_CHARM.get()),
                    900L, "tenseicraft.faction_shop.offer.thread_spool_charm",
                    List.of(new ShopIngredient(() -> Items.STRING, 12), new ShopIngredient(() -> Items.WHITE_WOOL, 4)))
    );

    private static final List<ShopOffer> CROAKY_OFFERS = List.of(
            new ShopOffer("ck_pond_amulet",
                    () -> new ItemStack(ModItems.POND_AMULET.get()),
                    900L, "tenseicraft.faction_shop.offer.pond_amulet",
                    List.of(new ShopIngredient(() -> Items.LILY_PAD, 6), new ShopIngredient(() -> Items.PRISMARINE_SHARD, 4)))
    );

    private static final List<ShopOffer> KAELEN_OFFERS = List.of(
            new ShopOffer("kl_wind_bracelet",
                    () -> new ItemStack(ModItems.WIND_BRACELET.get()),
                    1600L, "tenseicraft.faction_shop.offer.wind_bracelet",
                    List.of(new ShopIngredient(() -> Items.FEATHER, 8), new ShopIngredient(() -> Items.PHANTOM_MEMBRANE, 2)))
    );

    private FactionShopCatalog() {}

    /**
     * Descuento por jerarquía del Gremio (la misma que otorga las Medallas):
     * 4% por nivel en la Intendencia del Gremio (máx. 28%) y 2% por nivel en la Forja de Megu (máx. 14%).
     */
    public static int getDiscountPercent(String shopId, net.minecraft.world.entity.player.Player player) {
        if (player == null) return 0;
        com.pablo.tenseicraft.data.PlayerRpgData data = player.getData(com.pablo.tenseicraft.data.ModAttachments.PLAYER_RPG_DATA);
        if (data == null || !data.isGuildRegistered()) return 0;
        int tier = com.pablo.tenseicraft.data.FactionType.ADVENTURERS_GUILD.getHierarchyTier(
                data.getFactionStanding(com.pablo.tenseicraft.data.FactionType.ADVENTURERS_GUILD));
        if (SHOP_ADVENTURERS_GUILD.equals(shopId)) return 4 * tier;
        if (SHOP_MEGU_FORGE.equals(shopId)) return 2 * tier;
        return 0;
    }

    public static long getEffectivePrice(String shopId, ShopOffer offer, net.minecraft.world.entity.player.Player player) {
        int pct = getDiscountPercent(shopId, player);
        if (pct <= 0) return offer.tencCost();
        return Math.max(1L, Math.round(offer.tencCost() * (100 - pct) / 100.0));
    }

    /** Cuántas unidades de un material lleva el jugador (inventario principal + mano secundaria). */
    public static int countIngredient(Player player, Item item) {
        if (player == null) return 0;
        int total = 0;
        for (ItemStack s : player.getInventory().items) {
            if (s.is(item)) total += s.getCount();
        }
        for (ItemStack s : player.getInventory().offhand) {
            if (s.is(item)) total += s.getCount();
        }
        return total;
    }

    public static boolean hasIngredients(Player player, ShopOffer offer) {
        for (ShopIngredient ing : offer.ingredients()) {
            if (countIngredient(player, ing.asItem()) < ing.count()) return false;
        }
        return true;
    }

    /** Consume los materiales (llamar solo tras comprobar hasIngredients en el servidor). */
    public static void consumeIngredients(Player player, ShopOffer offer) {
        for (ShopIngredient ing : offer.ingredients()) {
            int left = ing.count();
            Item item = ing.asItem();
            left = shrinkMatching(player.getInventory().items, item, left);
            if (left > 0) shrinkMatching(player.getInventory().offhand, item, left);
        }
        player.getInventory().setChanged();
    }

    private static int shrinkMatching(List<ItemStack> stacks, Item item, int left) {
        for (ItemStack s : stacks) {
            if (left <= 0) break;
            if (!s.is(item)) continue;
            int take = Math.min(left, s.getCount());
            s.shrink(take);
            left -= take;
        }
        return left;
    }

    private static final List<ShopOffer> ALCHEMIST_OFFERS = List.of(
            new ShopOffer("alc_recovery_potion",
                    () -> new ItemStack(ModItems.PRISMATIC_RECOVERY_POTION.get(), 2),
                    180L, "tenseicraft.faction_shop.offer.alc_recovery"),
            new ShopOffer("alc_recovery_potion_2",
                    () -> com.pablo.tenseicraft.items.PrismaticPotionItem.withTier(
                            new ItemStack(ModItems.PRISMATIC_RECOVERY_POTION.get(), 1), 1),
                    260L, "tenseicraft.faction_shop.offer.alc_recovery_2"),
            new ShopOffer("alc_healing_potion",
                    () -> new ItemStack(ModItems.PRISMATIC_HEALING_POTION.get(), 2),
                    200L, "tenseicraft.faction_shop.offer.alc_healing"),
            new ShopOffer("alc_healing_potion_2",
                    () -> com.pablo.tenseicraft.items.PrismaticPotionItem.withTier(
                            new ItemStack(ModItems.PRISMATIC_HEALING_POTION.get(), 1), 1),
                    290L, "tenseicraft.faction_shop.offer.alc_healing_2"),
            new ShopOffer("alc_strength_potion",
                    () -> new ItemStack(ModItems.PRISMATIC_STRENGTH_POTION.get(), 2),
                    240L, "tenseicraft.faction_shop.offer.alc_strength"),
            new ShopOffer("alc_strength_potion_2",
                    () -> com.pablo.tenseicraft.items.PrismaticPotionItem.withTier(
                            new ItemStack(ModItems.PRISMATIC_STRENGTH_POTION.get(), 1), 1),
                    340L, "tenseicraft.faction_shop.offer.alc_strength_2"),
            new ShopOffer("alc_swiftness_potion",
                    () -> new ItemStack(ModItems.PRISMATIC_SWIFTNESS_POTION.get(), 2),
                    210L, "tenseicraft.faction_shop.offer.alc_swiftness"),
            new ShopOffer("alc_swiftness_potion_2",
                    () -> com.pablo.tenseicraft.items.PrismaticPotionItem.withTier(
                            new ItemStack(ModItems.PRISMATIC_SWIFTNESS_POTION.get(), 1), 1),
                    300L, "tenseicraft.faction_shop.offer.alc_swiftness_2"),
            new ShopOffer("alc_prismatic_base",
                    () -> new ItemStack(ModItems.PRISMATIC_POTION.get(), 4),
                    120L, "tenseicraft.faction_shop.offer.alc_base"),
            new ShopOffer("alc_high_exp_bottle",
                    () -> new ItemStack(ModItems.HIGH_EXPERIENCE_BOTTLE.get(), 2),
                    350L, "tenseicraft.faction_shop.offer.high_exp_bottle"),
            new ShopOffer("alc_arcane_essence",
                    () -> {
                        Item essence = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "arcane_essence"));
                        if (essence == Items.AIR) essence = Items.AMETHYST_SHARD;
                        return new ItemStack(essence, 4);
                    },
                    220L, "tenseicraft.faction_shop.offer.alc_arcane_essence")
    );

    public static List<ShopOffer> getOffers(String shopId) {
        if (SHOP_COURT_MAGES.equals(shopId)) {
            return COURT_MAGE_OFFERS;
        }
        if (SHOP_SPIRITUAL_REAPERS.equals(shopId)) {
            return SPIRITUAL_REAPER_OFFERS;
        }
        if (SHOP_MEGU_FORGE.equals(shopId)) {
            return MEGU_FORGE_OFFERS;
        }
        if (SHOP_ADVENTURERS_GUILD.equals(shopId)) {
            return GUILD_OFFERS;
        }
        if (SHOP_ALCHEMIST.equals(shopId)) {
            return ALCHEMIST_OFFERS;
        }
        if (SHOP_TOMPER.equals(shopId)) return TOMPER_OFFERS;
        if (SHOP_CROAKY.equals(shopId)) return CROAKY_OFFERS;
        if (SHOP_KAELEN.equals(shopId)) return KAELEN_OFFERS;
        return List.of();
    }

    public static ShopOffer findOffer(String shopId, String offerId) {
        for (ShopOffer offer : getOffers(shopId)) {
            if (offer.offerId().equals(offerId)) {
                return offer;
            }
        }
        return null;
    }

    public static String getTitleKey(String shopId) {
        if (SHOP_COURT_MAGES.equals(shopId)) {
            return "tenseicraft.faction_shop.court_mages.title";
        }
        if (SHOP_SPIRITUAL_REAPERS.equals(shopId)) {
            return "tenseicraft.faction_shop.spiritual_reapers.title";
        }
        if (SHOP_MEGU_FORGE.equals(shopId)) {
            return "tenseicraft.faction_shop.megu_forge.title";
        }
        if (SHOP_ADVENTURERS_GUILD.equals(shopId)) {
            return "tenseicraft.faction_shop.adventurers_guild.title";
        }
        if (SHOP_ALCHEMIST.equals(shopId)) {
            return "tenseicraft.faction_shop.alchemist.title";
        }
        if (SHOP_TOMPER.equals(shopId) || SHOP_CROAKY.equals(shopId) || SHOP_KAELEN.equals(shopId)) {
            return "tenseicraft.faction_shop." + shopId + ".title";
        }
        return "tenseicraft.faction_shop.generic.title";
    }

    public static String getSubtitleKey(String shopId) {
        if (SHOP_COURT_MAGES.equals(shopId)) {
            return "tenseicraft.faction_shop.court_mages.subtitle";
        }
        if (SHOP_SPIRITUAL_REAPERS.equals(shopId)) {
            return "tenseicraft.faction_shop.spiritual_reapers.subtitle";
        }
        if (SHOP_MEGU_FORGE.equals(shopId)) {
            return "tenseicraft.faction_shop.megu_forge.subtitle";
        }
        if (SHOP_ADVENTURERS_GUILD.equals(shopId)) {
            return "tenseicraft.faction_shop.adventurers_guild.subtitle";
        }
        if (SHOP_ALCHEMIST.equals(shopId)) {
            return "tenseicraft.faction_shop.alchemist.subtitle";
        }
        if (SHOP_TOMPER.equals(shopId) || SHOP_CROAKY.equals(shopId) || SHOP_KAELEN.equals(shopId)) {
            return "tenseicraft.faction_shop." + shopId + ".subtitle";
        }
        return "tenseicraft.faction_shop.generic.subtitle";
    }

    public static int getAccentColor(String shopId) {
        if (SHOP_COURT_MAGES.equals(shopId)) {
            return 0xFF3B82F6; // Azul Arcano
        }
        if (SHOP_SPIRITUAL_REAPERS.equals(shopId)) {
            return 0xFFA855F7; // Púrpura Segador
        }
        if (SHOP_MEGU_FORGE.equals(shopId)) {
            return 0xFFE69A28; // Oro de Forja
        }
        if (SHOP_ADVENTURERS_GUILD.equals(shopId)) {
            return 0xFF4CAF50; // Verde Gremio
        }
        if (SHOP_ALCHEMIST.equals(shopId)) {
            return 0xFF2DD4BF; // Turquesa Alquímico
        }
        if (SHOP_TOMPER.equals(shopId)) return 0xFFF472B6; // Rosa de hilo
        if (SHOP_CROAKY.equals(shopId)) return 0xFF22C55E; // Verde charca
        if (SHOP_KAELEN.equals(shopId)) return 0xFF7DD3FC; // Celeste viento
        return 0xFFD4AF37;
    }
}
