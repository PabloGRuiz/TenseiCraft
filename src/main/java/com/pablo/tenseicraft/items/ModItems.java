package com.pablo.tenseicraft.items;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.init.ModBlocks;
import com.pablo.tenseicraft.magic.spiritual.SpiritualAttributes;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.component.Unbreakable;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(TenseiCraftMod.MOD_ID);

    // Amuleto de Experiencia (Accesorio Curios para la ranura 'necklace' o 'charm')
    public static final DeferredItem<Item> EXPERIENCE_AMULET = ITEMS.register("experience_amulet",
            () -> new ExperienceAmuletItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)));

    // Anillo de Fuerza Ancestral (Accesorio Curios para la ranura 'ring')
    public static final DeferredItem<Item> ANCIENT_RING = ITEMS.register("ancient_ring",
            () -> new AncientRingItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)));

    // Anillo del Guerrero (Accesorio Evolutivo con Autoataque)
    public static final DeferredItem<Item> WARRIOR_RING = ITEMS.register("warrior_ring",
            () -> new WarriorRingItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)));

    // Huevo generador de NPC Aventurero
    public static final DeferredItem<Item> ADVENTURER_SPAWN_EGG = ITEMS.register("adventurer_spawn_egg",
            () -> new DeferredSpawnEggItem(
                    ModEntities.ADVENTURER_NPC,
                    0x2B3D52, // Primario (Azul acero)
                    0xD4AF37, // Secundario (Dorado)
                    new Item.Properties()));

    // Huevo generador de NPC Aldeana
    public static final DeferredItem<Item> TOWNSWOMAN_SPAWN_EGG = ITEMS.register("townswoman_spawn_egg",
            () -> new DeferredSpawnEggItem(
                    ModEntities.TOWNSWOMAN_NPC,
                    0xBD8B72, // Primario (Terracota cálido)
                    0x55A065, // Secundario (Verde esmeralda / lazo)
                    new Item.Properties()));

    // Huevo generador de Bandido
    public static final DeferredItem<Item> BANDIT_SPAWN_EGG = ITEMS.register("bandit_spawn_egg",
            () -> new DeferredSpawnEggItem(
                    ModEntities.BANDIT,
                    0x36393E, // Primario (Gris oscuro forajido)
                    0x9E1F27, // Secundario (Rojo carmesí bandana)
                    new Item.Properties()));

    // Huevo generador de Undead Adventurer Boss
    public static final DeferredItem<Item> UNDEAD_ADVENTURER_SPAWN_EGG = ITEMS.register("undead_adventurer_spawn_egg",
            () -> new DeferredSpawnEggItem(
                    ModEntities.UNDEAD_ADVENTURER,
                    0x1B122C, // Primario (Morado oscuro sepulcral)
                    0x9B2226, // Secundario (Rojo sangre espectral)
                    new Item.Properties()));

    // Huevo generador de Wind Master Boss (Kaelen)
    public static final DeferredItem<Item> WIND_MASTER_SPAWN_EGG = ITEMS.register("wind_master_spawn_egg",
            () -> new DeferredSpawnEggItem(
                    ModEntities.WIND_MASTER,
                    0x2E5A36, // Primario (Verde esmeralda viento)
                    0xE6C35C, // Secundario (Dorado ágil)
                    new Item.Properties()));

    // Huevo generador de Guild Master (Maestro del Gremio)
    public static final DeferredItem<Item> GUILD_MASTER_SPAWN_EGG = ITEMS.register("guild_master_spawn_egg",
            () -> new DeferredSpawnEggItem(
                    ModEntities.GUILD_MASTER,
                    0xD4AF37, // Primario (Dorado de gremio)
                    0x2C3E50, // Secundario (Azul marino solemne)
                    new Item.Properties()));

    // Huevo generador de Alice (Ingeniera de los Segadores Espirituales)
    public static final DeferredItem<Item> ALICE_SPAWN_EGG = ITEMS.register("alice_spawn_egg",
            () -> new DeferredSpawnEggItem(
                    ModEntities.ALICE,
                    0x6A0DAD, // Primario (Púrpura Segador)
                    0xE6E6FA, // Secundario (Lavanda etéreo)
                    new Item.Properties()));

    // Espada Espiritual (Hoja Despierta)
    public static final DeferredItem<Item> SPIRITUAL_SWORD = ITEMS.register("spiritual_sword",
            () -> new SpiritualSwordItem(new Item.Properties()));

    // Hiddenedge: Espada Espiritual Liberada única de Alice (Ingeniera Espiritual)
    public static final DeferredItem<Item> HIDDENEDGE = ITEMS.register("hiddenedge",
            () -> new HiddenedgeSwordItem(new Item.Properties()));

    // Pergamino de Escape del Abismo
    public static final DeferredItem<Item> ESCAPE_SCROLL = ITEMS.register("escape_scroll",
            EscapeScrollItem::new);

    // Tarjeta de Aventurero (Documento de Identificación y Ficha Oficial del Gremio)
    public static final DeferredItem<Item> ADVENTURER_CARD = ITEMS.register("adventurer_card",
            () -> new AdventurerCardItem(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));

    // Bastón del Patrón (Overseer's Cane)
    public static final DeferredItem<Item> OVERSEER_CANE = ITEMS.register("overseer_cane",
            () -> new OverseerCaneItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)));

    // Espada Espiritual Despertada del Cultista (Shadowblade)
    public static final DeferredItem<Item> CULTIST_SPIRITUAL_SWORD = ITEMS.register("cultist_spiritual_sword",
            () -> new SwordItem(Tiers.NETHERITE,
                    new Item.Properties().attributes(
                            SwordItem.createAttributes(Tiers.NETHERITE, 8, -2.4f)
                    ).component(DataComponents.UNBREAKABLE,
                            new Unbreakable(true))
                    .rarity(Rarity.EPIC)));

    // Huevo generador de Cultista (Jefe Hazard)
    public static final DeferredItem<Item> CULTIST_SPAWN_EGG = ITEMS.register("cultist_spawn_egg",
            () -> new DeferredSpawnEggItem(
                    ModEntities.CULTIST,
                    0x2B0D38, // Morado oscuro abisal
                    0xA31828, // Carmesí hereje
                    new Item.Properties()));

    // Huevo generador de Pelotita
    public static final DeferredItem<Item> PELOTITA_SPAWN_EGG = ITEMS.register("pelotita_spawn_egg",
            () -> new DeferredSpawnEggItem(
                    ModEntities.PELOTITA,
                    0xFF9EC7, // Rosa pastel
                    0xFFFFFF, // Blanco
                    new Item.Properties()));

    // Huevo generador de Nacido del Vacío (Voidborn)
    public static final DeferredItem<Item> VOIDBORN_SPAWN_EGG = ITEMS.register("voidborn_spawn_egg",
            () -> new DeferredSpawnEggItem(
                    ModEntities.VOIDBORN,
                    0x150B24, // Púrpura oscuro abisal / Vacío
                    0xEDE7E3, // Blanco máscara ósea Hollow
                    new Item.Properties()));

    // Huevo generador de Voidborn Executor (Rango HAZARD con Espada Espiritual)
    public static final DeferredItem<Item> VOIDBORN_EXECUTOR_SPAWN_EGG = ITEMS.register("voidborn_executor_spawn_egg",
            () -> new DeferredSpawnEggItem(
                    ModEntities.VOIDBORN_EXECUTOR,
                    0x2A0B3D, // Púrpura abisal real
                    0xFFB300, // Dorado Hazard brillante
                    new Item.Properties()));

    // Huevo generador de Hornless Voidborn
    public static final DeferredItem<Item> HORNLESS_VOIDBORN_SPAWN_EGG = ITEMS.register("hornless_voidborn_spawn_egg",
            () -> new DeferredSpawnEggItem(
                    ModEntities.HORNLESS_VOIDBORN,
                    0x1E1230, // Púrpura abisal
                    0xE5DFD5, // Blanco hueso
                    new Item.Properties()));

    // Huevo generador de Horned Voidborn
    public static final DeferredItem<Item> HORNED_VOIDBORN_SPAWN_EGG = ITEMS.register("horned_voidborn_spawn_egg",
            () -> new DeferredSpawnEggItem(
                    ModEntities.HORNED_VOIDBORN,
                    0x291038, // Púrpura oscuro
                    0xC92A2A, // Carmesí cuernos
                    new Item.Properties()));

    // Huevo generador de Colossal Voidborn
    public static final DeferredItem<Item> COLOSSAL_VOIDBORN_SPAWN_EGG = ITEMS.register("colossal_voidborn_spawn_egg",
            () -> new DeferredSpawnEggItem(
                    ModEntities.COLOSSAL_VOIDBORN,
                    0x11071C, // Negro abisal
                    0x9C36B5, // Violeta espiritual
                    new Item.Properties()));

    // Huevo generador de Starry (Compañero zorro místico)
    public static final DeferredItem<Item> STARRY_SPAWN_EGG = ITEMS.register("starry_spawn_egg",
            () -> new DeferredSpawnEggItem(
                    ModEntities.STARRY,
                    0xFFA6D5, // Rosa pastel floreciente
                    0x7EE8FA, // Celeste estelar celestial
                    new Item.Properties()));

    // Huevo generador de Brambi (Compañero venado espiritual de la naturaleza)
    public static final DeferredItem<Item> BRAMBI_SPAWN_EGG = ITEMS.register("brambi_spawn_egg",
            () -> new DeferredSpawnEggItem(
                    ModEntities.BRAMBI,
                    0x935B37, // Marrón ciervo bosque
                    0x55A065, // Verde flora viva
                    new Item.Properties()));

    // Huevo generador de Chubby (Compañero nubecita de tormenta)
    public static final DeferredItem<Item> CHUBBY_SPAWN_EGG = ITEMS.register("chubby_spawn_egg",
            () -> new DeferredSpawnEggItem(
                    ModEntities.CHUBBY,
                    0xCFE6F8, // Blanco nube celeste
                    0xFAD02C, // Amarillo relámpago
                    new Item.Properties()));

    // Huevo generador de Cinnamoroll (Cachorrito blanco de las nubes)
    public static final DeferredItem<Item> CINNAMOROLL_SPAWN_EGG = ITEMS.register("cinnamoroll_spawn_egg",
            () -> new DeferredSpawnEggItem(
                    ModEntities.CINNAMOROLL,
                    0xFFFFFF, // Blanco nube suave
                    0x89CFF0, // Celeste pastel Cinnamoroll
                    new Item.Properties()));

    // Huevo generador de Voidborn Leech (Voidborn inicial de entrenamiento)
    public static final DeferredItem<Item> VOIDBORN_LEECH_SPAWN_EGG = ITEMS.register("voidborn_leech_spawn_egg",
            () -> new DeferredSpawnEggItem(
                    ModEntities.VOIDBORN_LEECH,
                    0x1A1025, // Caparazón oscuro del Vacío
                    0xA855F7, // Violeta abisal suave
                    new Item.Properties()));

    // Huevo generador de Voidborn Stalker (Acechador nocturno del Vacío)
    public static final DeferredItem<Item> VOIDBORN_STALKER_SPAWN_EGG = ITEMS.register("voidborn_stalker_spawn_egg",
            () -> new DeferredSpawnEggItem(
                    ModEntities.VOIDBORN_STALKER,
                    0x0B0812, // Negro abisal profundo
                    0x6D28D9, // Violeta espectral
                    new Item.Properties()));

    // Huevo generador de Redfox (Aventurera Kitsune errante)
    public static final DeferredItem<Item> REDFOX_SPAWN_EGG = ITEMS.register("redfox_spawn_egg",
            () -> new DeferredSpawnEggItem(
                    ModEntities.REDFOX,
                    0xD94F04, // Naranja zorro fuego
                    0xFFF2E6, // Blanco nieve
                    new Item.Properties()));

    // Huevo generador de Tomper (NPC sastrera y sanadora)
    public static final DeferredItem<Item> TOMPER_SPAWN_EGG = ITEMS.register("tomper_spawn_egg",
            () -> new DeferredSpawnEggItem(
                    ModEntities.TOMPER,
                    0xD9A79C, // Rosa pastel gorro alfiletero
                    0x6D4C9A, // Violeta vestido / hilo
                    new Item.Properties()));

    // Huevo generador del Osito de Tomper (compañero de soporte)
    public static final DeferredItem<Item> TOMPER_BEAR_SPAWN_EGG = ITEMS.register("tomper_bear_spawn_egg",
            () -> new DeferredSpawnEggItem(
                    ModEntities.TOMPER_BEAR,
                    0xB8824A, // Marrón osito de peluche
                    0xD94B4B, // Rojo bufanda rayada
                    new Item.Properties()));

    // Aguja de Tomper (arma melee rápida + arrojadiza)
    public static final DeferredItem<Item> TOMPER_NEEDLE = ITEMS.register("tomper_needle",
            TomperNeedleItem::new);

    // Grimorio del Carrete Vital (grimorio personal de Tomper con magia sanadora/soporte)
    public static final DeferredItem<Item> TOMPER_GRIMOIRE = ITEMS.register("tomper_grimoire",
            TomperGrimoireItem::new);

    // Grimorio Estelar de la Rana (grimorio alternativo en forma de estrella de la Ranita Errante)
    public static final DeferredItem<Item> FROG_GRIMOIRE = ITEMS.register("frog_grimoire",
            FrogGrimoireItem::new);

    // Grimorio del Segador Espiritual (Libro de Hechizos Oficial de Iron's Spells - 3 ranuras rápidas)
    public static final DeferredItem<Item> SPIRITUAL_SPELLBOOK = ITEMS.register("spiritual_spellbook",
            () -> new io.redspace.ironsspellbooks.item.SpellBook(3, new Item.Properties().rarity(Rarity.RARE).stacksTo(1))
                    .withAttribute(SpiritualAttributes.SPIRITUAL_SPELL_POWER, 0.15)
                    .withAttribute(io.redspace.ironsspellbooks.api.registry.AttributeRegistry.MAX_MANA, 100.0)
                    .withAttribute(io.redspace.ironsspellbooks.api.registry.AttributeRegistry.COOLDOWN_REDUCTION, 0.10));

    // Botella de Gran Experiencia (10x Experiencia de la botella común)
    public static final DeferredItem<Item> HIGH_EXPERIENCE_BOTTLE = ITEMS.register("high_experience_bottle",
            () -> new HighExperienceBottleItem(new Item.Properties().rarity(Rarity.UNCOMMON)));

    // Cristales de Alma (Solidificación anímica para reforjas y armería humana)
    public static final DeferredItem<Item> LESSER_SOUL_FRAGMENT = ITEMS.register("lesser_soul_fragment",
            () -> new SoulCrystalItem(SoulCrystalItem.Tier.LESSER));

    public static final DeferredItem<Item> RESONANT_SOUL_CRYSTAL = ITEMS.register("resonant_soul_crystal",
            () -> new SoulCrystalItem(SoulCrystalItem.Tier.RESONANT));

    public static final DeferredItem<Item> RADIANT_SOUL_GEM = ITEMS.register("radiant_soul_gem",
            () -> new SoulCrystalItem(SoulCrystalItem.Tier.RADIANT));

    public static final DeferredItem<Item> PRIMORDIAL_SOUL_CORE = ITEMS.register("primordial_soul_core",
            () -> new SoulCrystalItem(SoulCrystalItem.Tier.PRIMORDIAL));

    // Seguro de reforja: protege el objeto si la tirada falla (Bloque de Acero del Vacío + 8 Netherita)
    public static final DeferredItem<Item> ANCIENT_FORGE_REINFORCEMENT = ITEMS.register("ancient_forge_reinforcement",
            AncientForgeReinforcementItem::new);

    // Voidsteel: Mineral exclusivo del Abismo (Violeta fluorescente)
    public static final DeferredItem<Item> RAW_VOIDSTEEL = ITEMS.register("raw_voidsteel",
            () -> new Item(new Item.Properties().rarity(Rarity.RARE)));

    public static final DeferredItem<Item> VOIDSTEEL_INGOT = ITEMS.register("voidsteel_ingot",
            () -> new Item(new Item.Properties().rarity(Rarity.EPIC)));

    // Semillas de Vida (Dropeadas por Espíritus Protectores al reunir Energía Vital)
    public static final DeferredItem<Item> LIFE_SEEDS = ITEMS.register("life_seeds",
            () -> new LifeSeedsItem(ModBlocks.LIFE_FLOWER_CROP.get(),
                    new Item.Properties().rarity(Rarity.RARE)));

    // Pétalos Arcoíris (Cosechados al cultivar la Flor de la Vida madura)
    public static final DeferredItem<Item> RAINBOW_PETALS = ITEMS.register("rainbow_petals",
            () -> new RainbowPetalsItem(new Item.Properties().rarity(Rarity.EPIC)));

    // Frasco de Experiencia RPG Universal (equivale a derrotar una amenaza de rango superior al tuyo)
    public static final DeferredItem<Item> RPG_EXPERIENCE_BOTTLE = ITEMS.register("rpg_experience_bottle",
            () -> new RpgExperienceBottleItem(new Item.Properties().stacksTo(16).rarity(Rarity.EPIC)));

    // Sistema de Pociones Prismáticas (apilables hasta 16; envase cristalino vuelve a frasco común tras consumirse)
    public static final DeferredItem<Item> PRISMATIC_POTION = ITEMS.register("prismatic_potion",
            () -> new PrismaticPotionItem(PrismaticPotionItem.PrismaticType.BASE,
                    new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON)));

    public static final DeferredItem<Item> PRISMATIC_STRENGTH_POTION = ITEMS.register("prismatic_strength_potion",
            () -> new PrismaticPotionItem(PrismaticPotionItem.PrismaticType.STRENGTH,
                    new Item.Properties().stacksTo(16).rarity(Rarity.RARE)));

    public static final DeferredItem<Item> PRISMATIC_SWIFTNESS_POTION = ITEMS.register("prismatic_swiftness_potion",
            () -> new PrismaticPotionItem(PrismaticPotionItem.PrismaticType.SWIFTNESS,
                    new Item.Properties().stacksTo(16).rarity(Rarity.RARE)));

    public static final DeferredItem<Item> PRISMATIC_HEALING_POTION = ITEMS.register("prismatic_healing_potion",
            () -> new PrismaticPotionItem(PrismaticPotionItem.PrismaticType.HEALING,
                    new Item.Properties().stacksTo(16).rarity(Rarity.RARE)));

    public static final DeferredItem<Item> PRISMATIC_RECOVERY_POTION = ITEMS.register("prismatic_recovery_potion",
            () -> new PrismaticPotionItem(PrismaticPotionItem.PrismaticType.RECOVERY,
                    new Item.Properties().stacksTo(16).rarity(Rarity.RARE)));

    // Huevo generador de Megu (Artesana y Herrera de Reforjas)
    public static final DeferredItem<Item> MEGU_SPAWN_EGG = ITEMS.register("megu_spawn_egg",
            () -> new DeferredSpawnEggItem(
                    ModEntities.MEGU,
                    0x2B2321, // Marrón carbón oscuro
                    0x55C271, // Verde jade
                    new Item.Properties()));

    // Huevo generador del Alquimista de Ciudad Vega
    public static final DeferredItem<Item> ALCHEMIST_SPAWN_EGG = ITEMS.register("alchemist_spawn_egg",
            () -> new DeferredSpawnEggItem(
                    ModEntities.ALCHEMIST,
                    0x1E5645, // Verde alquímico profundo
                    0xB8F2E6, // Brillo prismático menta
                    new Item.Properties()));

    // Grimorio Personal de los Hechiceros de la Corte (estilo Black Clover)
    public static final DeferredItem<Item> COURT_GRIMOIRE = ITEMS.register("court_grimoire",
            CourtGrimoireItem::new);

    // Huevo generador del Hechicero Anciano (Torre de los Grimorios)
    public static final DeferredItem<Item> ELDER_WIZARD_SPAWN_EGG = ITEMS.register("elder_wizard_spawn_egg",
            () -> new DeferredSpawnEggItem(
                    ModEntities.ELDER_WIZARD,
                    0x2E1A47, // Púrpura arcano
                    0xF4D03F, // Dorado runa
                    new Item.Properties()));

    // Manto de Caballero Mágico (estilo Toros Negros)
    public static final DeferredItem<Item> MAGIC_KNIGHT_MANTLE = ITEMS.register("magic_knight_mantle",
            MagicKnightMantleItem::new);

    // Manto Noble (Linaje Noble: almas de densidad Alta, o Irregular con 10+ de Espíritu)
    public static final DeferredItem<Item> NOBLE_MAGIC_KNIGHT_MANTLE = ITEMS.register("noble_magic_knight_mantle",
            NobleMagicKnightMantleItem::new);

    // Espada Antimagia (camino Antimagia: alma Irregular con menos de 10 de Espíritu)
    public static final DeferredItem<Item> ANTIMAGIC_SWORD = ITEMS.register("antimagic_sword",
            () -> new AntiMagicSwordItem(com.pablo.tenseicraft.magic.AntiMagicBlade.HEAVY, 6, -2.8F));
    // Rasgavelos: segunda hoja del Grimorio Antimagia, corta y veloz (recompensa de la brecha de Ciudad Vega)
    public static final DeferredItem<Item> ANTIMAGIC_SWIFT_SWORD = ITEMS.register("antimagic_swift_sword",
            () -> new AntiMagicSwordItem(com.pablo.tenseicraft.magic.AntiMagicBlade.SWIFT, 2, -2.0F));
    // Quiebraeclipse: tercera hoja del Grimorio Antimagia (recompensa de Vesperion, Orden del Eclipse)
    public static final DeferredItem<Item> ECLIPSE_BREAKER = ITEMS.register("eclipse_breaker",
            () -> new AntiMagicSwordItem(com.pablo.tenseicraft.magic.AntiMagicBlade.BREAKER, 8, -2.5F));

    public static final DeferredItem<Item> COURT_MAGE_SPAWN_EGG = ITEMS.register("court_mage_spawn_egg",
            () -> new DeferredSpawnEggItem(
                    ModEntities.COURT_MAGE,
                    0x1E3A8A,
                    0x60A5FA,
                    new Item.Properties()));

    public static final DeferredItem<Item> SPIRITUAL_REAPER_SPAWN_EGG = ITEMS.register("spiritual_reaper_spawn_egg",
            () -> new DeferredSpawnEggItem(
                    ModEntities.SPIRITUAL_REAPER,
                    0x2D1B4E,
                    0xA855F7,
                    new Item.Properties()));

    public static final DeferredItem<Item> OUTLAW_SPAWN_EGG = ITEMS.register("outlaw_spawn_egg",
            () -> new DeferredSpawnEggItem(
                    ModEntities.OUTLAW,
                    0x1C1917,
                    0xDC2626,
                    new Item.Properties()));

    // Tenc: Moneda oficial azul de TenseiCraft
    public static final DeferredItem<Item> TENC = ITEMS.register("tenc", TencItem::new);

    // Tenc Real: Moneda dorada equivalente a 1,000 Tencs comunes
    public static final DeferredItem<Item> ROYAL_TENC = ITEMS.register("royal_tenc", RoyalTencItem::new);

    // Joyas y Accesorios Arcanos (vendidos por los Magos de la Corte - ranuras Curios ring / necklace)
    public static final DeferredItem<Item> MANA_CRYSTAL_RING = ITEMS.register("mana_crystal_ring",
            () -> new ArcaneJewelryItem(
                    new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON),
                    60.0D, 0.05D, 0.0D, "item.tenseicraft.mana_crystal_ring.lore", false));

    public static final DeferredItem<Item> COURT_ARCANE_RING = ITEMS.register("court_arcane_ring",
            () -> new ArcaneJewelryItem(
                    new Item.Properties().stacksTo(1).rarity(Rarity.RARE),
                    140.0D, 0.12D, 0.0D, "item.tenseicraft.court_arcane_ring.lore", true));

    public static final DeferredItem<Item> MANA_FOCUS_PENDANT = ITEMS.register("mana_focus_pendant",
            () -> new ArcaneJewelryItem(
                    new Item.Properties().stacksTo(1).rarity(Rarity.RARE),
                    100.0D, 0.08D, 0.0D, "item.tenseicraft.mana_focus_pendant.lore", false));

    public static final DeferredItem<Item> ARCHMAGE_AMETHYST_AMULET = ITEMS.register("archmage_amethyst_amulet",
            () -> new ArcaneJewelryItem(
                    new Item.Properties().stacksTo(1).rarity(Rarity.EPIC),
                    250.0D, 0.18D, 0.08D, "item.tenseicraft.archmage_amethyst_amulet.lore", true));

    // Huevo generador de El Verdadero Héroe Leo
    public static final DeferredItem<Item> TRUE_HERO_LEO_SPAWN_EGG = ITEMS.register("true_hero_leo_spawn_egg",
            () -> new DeferredSpawnEggItem(
                    ModEntities.TRUE_HERO_LEO,
                    0x1A0F12,
                    0xF5B82E,
                    new Item.Properties()));

    // Medallas Jerárquicas del Gremio de Aventureros (Carbón -> Netherita, ranura Curios 'charm')
    public static final DeferredItem<Item> COAL_GUILD_MEDAL = ITEMS.register("coal_guild_medal",
            () -> new GuildMedalItem(GuildMedalItem.MedalTier.COAL));
    public static final DeferredItem<Item> COPPER_GUILD_MEDAL = ITEMS.register("copper_guild_medal",
            () -> new GuildMedalItem(GuildMedalItem.MedalTier.COPPER));
    public static final DeferredItem<Item> IRON_GUILD_MEDAL = ITEMS.register("iron_guild_medal",
            () -> new GuildMedalItem(GuildMedalItem.MedalTier.IRON));
    public static final DeferredItem<Item> GOLD_GUILD_MEDAL = ITEMS.register("gold_guild_medal",
            () -> new GuildMedalItem(GuildMedalItem.MedalTier.GOLD));
    public static final DeferredItem<Item> EMERALD_GUILD_MEDAL = ITEMS.register("emerald_guild_medal",
            () -> new GuildMedalItem(GuildMedalItem.MedalTier.EMERALD));
    public static final DeferredItem<Item> DIAMOND_GUILD_MEDAL = ITEMS.register("diamond_guild_medal",
            () -> new GuildMedalItem(GuildMedalItem.MedalTier.DIAMOND));
    public static final DeferredItem<Item> NETHERITE_GUILD_MEDAL = ITEMS.register("netherite_guild_medal",
            () -> new GuildMedalItem(GuildMedalItem.MedalTier.NETHERITE));

    // Huevo generador del Viajero de Mundos (???)
    public static final DeferredItem<Item> WORLD_TRAVELER_SPAWN_EGG = ITEMS.register("world_traveler_spawn_egg",
            () -> new DeferredSpawnEggItem(
                    ModEntities.WORLD_TRAVELER,
                    0x182538,
                    0x55DDFF,
                    new Item.Properties()));

    // Emblema de los Segadores Espirituales (permite solicitar audiencia con la Capitana Mirai en Between Worlds)
    public static final DeferredItem<Item> REAPER_EMBLEM = ITEMS.register("reaper_emblem",
            () -> new ReaperEmblemItem(new Item.Properties()));

    // Accesorios y reliquias dropeados por Jefes (v1.0.3)
    public static final DeferredItem<Item> WIND_BELT = ITEMS.register("wind_belt",
            () -> new WindBeltItem(new Item.Properties()));
    public static final DeferredItem<Item> UNDEAD_BELT = ITEMS.register("undead_belt",
            () -> new UndeadBeltItem(new Item.Properties()));
    public static final DeferredItem<Item> NIGHT_STALKER_RING = ITEMS.register("night_stalker_ring",
            () -> new NightStalkerRingItem(new Item.Properties()));
    public static final DeferredItem<Item> CULTIST_BLADE_SCROLL = ITEMS.register("cultist_blade_scroll",
            () -> new CultistBladeScrollItem(new Item.Properties()));

    public static final DeferredItem<Item> ROGUE_MAGE_SPAWN_EGG = ITEMS.register("rogue_mage_spawn_egg",
            () -> new DeferredSpawnEggItem(
                    ModEntities.ROGUE_MAGE,
                    0x2A0F2E,
                    0xDC2626,
                    new Item.Properties()));

    // Set de Armadura de Voidsteel (Endgame Abisal - v1.4)
    public static final DeferredItem<Item> VOIDSTEEL_HELMET = ITEMS.register("voidsteel_helmet",
            () -> new net.minecraft.world.item.ArmorItem(ModArmorMaterials.VOIDSTEEL,
                    net.minecraft.world.item.ArmorItem.Type.HELMET,
                    new Item.Properties().rarity(Rarity.EPIC).fireResistant()
                            .durability(net.minecraft.world.item.ArmorItem.Type.HELMET.getDurability(45))));
    public static final DeferredItem<Item> VOIDSTEEL_CHESTPLATE = ITEMS.register("voidsteel_chestplate",
            () -> new net.minecraft.world.item.ArmorItem(ModArmorMaterials.VOIDSTEEL,
                    net.minecraft.world.item.ArmorItem.Type.CHESTPLATE,
                    new Item.Properties().rarity(Rarity.EPIC).fireResistant()
                            .durability(net.minecraft.world.item.ArmorItem.Type.CHESTPLATE.getDurability(45))));
    public static final DeferredItem<Item> VOIDSTEEL_LEGGINGS = ITEMS.register("voidsteel_leggings",
            () -> new net.minecraft.world.item.ArmorItem(ModArmorMaterials.VOIDSTEEL,
                    net.minecraft.world.item.ArmorItem.Type.LEGGINGS,
                    new Item.Properties().rarity(Rarity.EPIC).fireResistant()
                            .durability(net.minecraft.world.item.ArmorItem.Type.LEGGINGS.getDurability(45))));
    public static final DeferredItem<Item> VOIDSTEEL_BOOTS = ITEMS.register("voidsteel_boots",
            () -> new net.minecraft.world.item.ArmorItem(ModArmorMaterials.VOIDSTEEL,
                    net.minecraft.world.item.ArmorItem.Type.BOOTS,
                    new Item.Properties().rarity(Rarity.EPIC).fireResistant()
                            .durability(net.minecraft.world.item.ArmorItem.Type.BOOTS.getDurability(45))));

    // Manzana del Vacío (Void Apple - Manzana Dorada rodeada de Voidsteel)
    public static final DeferredItem<Item> VOID_APPLE = ITEMS.register("void_apple",
            () -> new VoidAppleItem(new Item.Properties().fireResistant()));

    // Butter Cookie (Galleta de Mantequilla Encantada: +1 nivel; 0.005% NPCs, 100% Leo)
    public static final DeferredItem<Item> BUTTER_COOKIE = ITEMS.register("butter_cookie",
            () -> new ButterCookieItem(new Item.Properties()));

    // =========================================================================
    // SPRINT A: 4 ESPADAS ÚNICAS DE ESPÍRITUS (Drop exclusivo Jefe de Gate Rango B+)
    // =========================================================================
    public static final DeferredItem<Item> SYLPHS_FANG = ITEMS.register("sylphs_fang",
            () -> new com.pablo.tenseicraft.items.spirit.SylphsFangItem(new Item.Properties()));
    public static final DeferredItem<Item> IFRITS_EDGE = ITEMS.register("ifrits_edge",
            () -> new com.pablo.tenseicraft.items.spirit.IfritsEdgeItem(new Item.Properties()));
    public static final DeferredItem<Item> UNDINES_GRACE = ITEMS.register("undines_grace",
            () -> new com.pablo.tenseicraft.items.spirit.UndinesGraceItem(new Item.Properties()));
    public static final DeferredItem<Item> GNOMES_BASTION = ITEMS.register("gnomes_bastion",
            () -> new com.pablo.tenseicraft.items.spirit.GnomesBastionItem(new Item.Properties()));

    // =========================================================================
    // SPRINT A: SET DE METAL ANTIGUO (Loot de cofres de Mazmorras + Forja de Megu)
    // =========================================================================
    public static final DeferredItem<Item> ANCIENT_METAL_NUGGET = ITEMS.register("ancient_metal_nugget",
            () -> new Item(new Item.Properties().rarity(Rarity.UNCOMMON)));
    public static final DeferredItem<Item> ANCIENT_METAL_INGOT = ITEMS.register("ancient_metal_ingot",
            () -> new Item(new Item.Properties().rarity(Rarity.RARE)));
    public static final DeferredItem<Item> ANCIENT_METAL_BLUEPRINT = ITEMS.register("ancient_metal_blueprint",
            () -> new com.pablo.tenseicraft.items.spirit.AncientMetalBlueprintItem(new Item.Properties()));

    public static final net.minecraft.world.item.Tier ANCIENT_METAL_TIER = new net.neoforged.neoforge.common.SimpleTier(
            net.minecraft.tags.BlockTags.INCORRECT_FOR_DIAMOND_TOOL,
            950,
            7.5F,
            2.5F,
            14,
            () -> net.minecraft.world.item.crafting.Ingredient.of(ANCIENT_METAL_INGOT.get())
    );

    public static final DeferredItem<Item> ANCIENT_METAL_HELMET = ITEMS.register("ancient_metal_helmet",
            () -> new net.minecraft.world.item.ArmorItem(ModArmorMaterials.ANCIENT_METAL,
                    net.minecraft.world.item.ArmorItem.Type.HELMET,
                    new Item.Properties().rarity(Rarity.EPIC).fireResistant()
                            .durability(net.minecraft.world.item.ArmorItem.Type.HELMET.getDurability(60))));
    public static final DeferredItem<Item> ANCIENT_METAL_CHESTPLATE = ITEMS.register("ancient_metal_chestplate",
            () -> new net.minecraft.world.item.ArmorItem(ModArmorMaterials.ANCIENT_METAL,
                    net.minecraft.world.item.ArmorItem.Type.CHESTPLATE,
                    new Item.Properties().rarity(Rarity.EPIC).fireResistant()
                            .durability(net.minecraft.world.item.ArmorItem.Type.CHESTPLATE.getDurability(60))));
    public static final DeferredItem<Item> ANCIENT_METAL_LEGGINGS = ITEMS.register("ancient_metal_leggings",
            () -> new net.minecraft.world.item.ArmorItem(ModArmorMaterials.ANCIENT_METAL,
                    net.minecraft.world.item.ArmorItem.Type.LEGGINGS,
                    new Item.Properties().rarity(Rarity.EPIC).fireResistant()
                            .durability(net.minecraft.world.item.ArmorItem.Type.LEGGINGS.getDurability(60))));
    public static final DeferredItem<Item> ANCIENT_METAL_BOOTS = ITEMS.register("ancient_metal_boots",
            () -> new net.minecraft.world.item.ArmorItem(ModArmorMaterials.ANCIENT_METAL,
                    net.minecraft.world.item.ArmorItem.Type.BOOTS,
                    new Item.Properties().rarity(Rarity.EPIC).fireResistant()
                            .durability(net.minecraft.world.item.ArmorItem.Type.BOOTS.getDurability(60))));

    public static final DeferredItem<Item> ANCIENT_METAL_SWORD = ITEMS.register("ancient_metal_sword",
            () -> new net.minecraft.world.item.SwordItem(ANCIENT_METAL_TIER,
                    new Item.Properties().rarity(Rarity.RARE)
                            .attributes(net.minecraft.world.item.SwordItem.createAttributes(ANCIENT_METAL_TIER, 3, -2.4F))));
    public static final DeferredItem<Item> ANCIENT_METAL_PICKAXE = ITEMS.register("ancient_metal_pickaxe",
            () -> new net.minecraft.world.item.PickaxeItem(ANCIENT_METAL_TIER,
                    new Item.Properties().rarity(Rarity.RARE)
                            .attributes(net.minecraft.world.item.PickaxeItem.createAttributes(ANCIENT_METAL_TIER, 1.0F, -2.8F))));
    public static final DeferredItem<Item> ANCIENT_METAL_AXE = ITEMS.register("ancient_metal_axe",
            () -> new net.minecraft.world.item.AxeItem(ANCIENT_METAL_TIER,
                    new Item.Properties().rarity(Rarity.RARE)
                            .attributes(net.minecraft.world.item.AxeItem.createAttributes(ANCIENT_METAL_TIER, 5.5F, -3.0F))));
    public static final DeferredItem<Item> ANCIENT_METAL_SHOVEL = ITEMS.register("ancient_metal_shovel",
            () -> new net.minecraft.world.item.ShovelItem(ANCIENT_METAL_TIER,
                    new Item.Properties().rarity(Rarity.RARE)
                            .attributes(net.minecraft.world.item.ShovelItem.createAttributes(ANCIENT_METAL_TIER, 1.5F, -3.0F))));
    public static final DeferredItem<Item> ANCIENT_METAL_HOE = ITEMS.register("ancient_metal_hoe",
            () -> new net.minecraft.world.item.HoeItem(ANCIENT_METAL_TIER,
                    new Item.Properties().rarity(Rarity.RARE)
                            .attributes(net.minecraft.world.item.HoeItem.createAttributes(ANCIENT_METAL_TIER, -2.5F, -1.0F))));

    // Piedra Mágica: núcleo que sueltan los Portales; el Gremio la compra según su rango
    public static final DeferredItem<Item> MAGIC_STONE = ITEMS.register("magic_stone",
            () -> new com.pablo.tenseicraft.gate.MagicStoneItem(new Item.Properties().stacksTo(64)));

    // Fragmento de Brecha: enciende una vez el Portal del Abismo (jugadores sin facción)
    public static final DeferredItem<Item> RIFT_SHARD = ITEMS.register("rift_shard", RiftShardItem::new);

    // Polvo del Vacío: lo sueltan las Mariposas Espirituales; la Ranita Errante de Vega lo pide en sus encargos
    // Cap. 1 · Acto 2: la suelta el Líder Cultista; se entrega a Jake para abrir el Acto 3
    public static final DeferredItem<Item> CULT_CIPHER_NOTE = ITEMS.register("cult_cipher_note",
            () -> new CultCipherNoteItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)));

    public static final DeferredItem<Item> VOID_DUST = ITEMS.register("void_dust",
            () -> new Item(new Item.Properties().stacksTo(64).rarity(Rarity.UNCOMMON)));

    // Generador Básico de Piedra: el bloque lo registra ModBlocks.BASIC_STONE_GENERATOR (BLOCKS.register, sin helper)
    public static final DeferredItem<Item> BASIC_STONE_GENERATOR = ITEMS.register("basic_stone_generator",
            () -> new net.minecraft.world.item.BlockItem(ModBlocks.BASIC_STONE_GENERATOR.get(), new Item.Properties()));

    // Energía del Vacío (EV/s): los bloques los registra ModBlocks (BLOCKS.register, sin helper)
    public static final DeferredItem<Item> BASIC_WOOD_GENERATOR = ITEMS.register("basic_wood_generator",
            () -> new net.minecraft.world.item.BlockItem(ModBlocks.BASIC_WOOD_GENERATOR.get(), new Item.Properties()));
    public static final DeferredItem<Item> VOID_ENERGY_GENERATOR = ITEMS.register("void_energy_generator",
            () -> new net.minecraft.world.item.BlockItem(ModBlocks.VOID_ENERGY_GENERATOR.get(), new Item.Properties().rarity(Rarity.UNCOMMON)));
    public static final DeferredItem<Item> VOID_CABLE = ITEMS.register("void_cable",
            () -> new net.minecraft.world.item.BlockItem(ModBlocks.VOID_CABLE.get(), new Item.Properties()));
    public static final DeferredItem<Item> VOID_CONNECTOR = ITEMS.register("void_connector",
            () -> new net.minecraft.world.item.BlockItem(ModBlocks.VOID_CONNECTOR.get(), new Item.Properties()));
    public static final DeferredItem<Item> VOID_RESISTOR = ITEMS.register("void_resistor",
            () -> new net.minecraft.world.item.BlockItem(ModBlocks.VOID_RESISTOR.get(), new Item.Properties()));
    public static final DeferredItem<Item> VOIDSTEEL_BLOCK = ITEMS.register("voidsteel_block",
            () -> new net.minecraft.world.item.BlockItem(ModBlocks.VOIDSTEEL_BLOCK.get(), new Item.Properties().rarity(Rarity.RARE)));
    public static final DeferredItem<Item> BASE_COMPUTER = ITEMS.register("base_computer",
            () -> new net.minecraft.world.item.BlockItem(ModBlocks.BASE_COMPUTER.get(), new Item.Properties().rarity(Rarity.UNCOMMON)));

    // Gran Puerta de las Catacumbas: el bloque lo registra ModBlocks.CATACOMB_DOOR (BLOCKS.register, sin helper)
    public static final DeferredItem<Item> CATACOMB_DOOR = ITEMS.register("catacomb_door",
            () -> new net.minecraft.world.item.BlockItem(ModBlocks.CATACOMB_DOOR.get(), new Item.Properties().rarity(Rarity.RARE)));

    // Reliquias Divinas (una por dios, se ganan en la Prueba de la Reliquia)
    public static final java.util.Map<com.pablo.tenseicraft.data.GreekGod, DeferredItem<Item>> DIVINE_RELICS = registerRelics();

    // =====================================================================
    // Accesorios de Curios (efectos en items/accessory/AccessoryEvents)
    // =====================================================================
    private static DeferredItem<Item> accessory(String id, Rarity rarity, boolean foil) {
        return ITEMS.register(id, () -> new com.pablo.tenseicraft.items.accessory.TenseiAccessoryItem(
                new Item.Properties().rarity(rarity), id, foil));
    }

    /** Rango F · Gremio: marca la ciudad o aldea más cercana. */
    public static final DeferredItem<Item> TRAVEL_COMPASS = accessory("travel_compass", Rarity.COMMON, false);
    /** Rango E · Cofres de Gate: más Piedras Mágicas dentro de los portales. */
    public static final DeferredItem<Item> EXPEDITION_BADGE = accessory("expedition_badge", Rarity.UNCOMMON, false);
    /** Rango D · Encargo de Tomper: los golpes a veces enredan al enemigo. */
    public static final DeferredItem<Item> THREAD_SPOOL_CHARM = accessory("thread_spool_charm", Rarity.UNCOMMON, false);
    /** Rango D · Encargo de Croaky: respirar bajo el agua y moverse mejor con agua o lluvia. */
    public static final DeferredItem<Item> POND_AMULET = accessory("pond_amulet", Rarity.UNCOMMON, false);
    /** Rango C · Kaelen: menos enfriamiento del esquive. */
    public static final DeferredItem<Item> WIND_BRACELET = accessory("wind_bracelet", Rarity.RARE, false);
    /** Rango C · Gremio: los trabajadores cercanos rinden más. */
    public static final DeferredItem<Item> FOREMAN_RING = accessory("foreman_ring", Rarity.RARE, false);
    /** Rango C · Segadores: matar con la espada espiritual cura. */
    public static final DeferredItem<Item> REAPER_SEAL = accessory("reaper_seal", Rarity.RARE, false);
    /** Rango C · Corte: más regeneración de maná, el doble quieto. */
    public static final DeferredItem<Item> COURT_BROOCH = accessory("court_brooch", Rarity.RARE, false);
    /** Rango C · Megu: guarda el botín al morir, como en los Gates (se consume). */
    public static final DeferredItem<Item> SOUL_RELIQUARY = accessory("soul_reliquary", Rarity.RARE, true);
    /** Rango B · Megu (Polvo del Vacío): fuerte contra los Nacidos del Vacío. */
    public static final DeferredItem<Item> VOID_SETTING_RING = accessory("void_setting_ring", Rarity.EPIC, false);
    /** Rango B · Soberano del Osario: protección al quedar con poca vida. */
    public static final DeferredItem<Item> OSSUARY_CROWN = accessory("ossuary_crown", Rarity.EPIC, true);
    /** Rango B · Comandantes del Eclipse: mucho poder de hechizo a cambio de vida. */
    public static final DeferredItem<Item> ECLIPSE_PENDANT = accessory("eclipse_pendant", Rarity.EPIC, true);
    /** Rango A · Megu (Voidsteel): armadura y firmeza. */
    public static final DeferredItem<Item> VOIDSTEEL_BELT = ITEMS.register("voidsteel_belt",
            () -> new com.pablo.tenseicraft.items.accessory.TenseiAccessoryItem(
                    new Item.Properties().rarity(Rarity.EPIC), "voidsteel_belt", false,
                    (slotId, map) -> {
                        map.put(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR,
                                new net.minecraft.world.entity.ai.attributes.AttributeModifier(slotId.withSuffix("_armor"), 5.0D,
                                        net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
                        map.put(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS,
                                new net.minecraft.world.entity.ai.attributes.AttributeModifier(slotId.withSuffix("_toughness"), 2.0D,
                                        net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
                        map.put(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE,
                                new net.minecraft.world.entity.ai.attributes.AttributeModifier(slotId.withSuffix("_kb"), 0.25D,
                                        net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
                    }));
    /** Hazard · Coloso del Vacío: onda de choque al caer. */
    public static final DeferredItem<Item> COLOSSUS_CORE = accessory("colossus_core", Rarity.EPIC, true);

    private static java.util.Map<com.pablo.tenseicraft.data.GreekGod, DeferredItem<Item>> registerRelics() {
        java.util.Map<com.pablo.tenseicraft.data.GreekGod, DeferredItem<Item>> map =
                new java.util.EnumMap<>(com.pablo.tenseicraft.data.GreekGod.class);
        for (com.pablo.tenseicraft.data.GreekGod god : com.pablo.tenseicraft.data.GreekGod.values()) {
            map.put(god, ITEMS.register("relic_" + god.getId(), () -> new DivineRelicItem(god)));
        }
        return java.util.Collections.unmodifiableMap(map);
    }

    public static net.minecraft.world.item.ItemStack relicFor(com.pablo.tenseicraft.data.GreekGod god) {
        DeferredItem<Item> item = god == null ? null : DIVINE_RELICS.get(god);
        return item == null ? net.minecraft.world.item.ItemStack.EMPTY : new net.minecraft.world.item.ItemStack(item.get());
    }
}
