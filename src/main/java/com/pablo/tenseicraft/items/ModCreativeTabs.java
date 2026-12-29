package com.pablo.tenseicraft.items;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.init.ModBlocks;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, TenseiCraftMod.MOD_ID);

    public static final Supplier<CreativeModeTab> RPG_TAB = CREATIVE_MODE_TABS.register("rpg_tab",
            () -> CreativeModeTab.builder()
                    .icon(() -> new ItemStack(ModItems.EXPERIENCE_AMULET.get()))
                    .title(Component.translatable("itemGroup.tenseicraft.rpg_tab"))
                    .displayItems((parameters, output) -> {
                        output.accept(ModItems.TENC.get());
                        output.accept(ModItems.ROYAL_TENC.get());
                        output.accept(ModItems.RIFT_SHARD.get());
                        output.accept(ModItems.VOID_DUST.get());
                        output.accept(ModItems.CULT_CIPHER_NOTE.get());
                        output.accept(ModBlocks.WANTED_POSTER.get());
                        output.accept(ModBlocks.DIVINE_ALTAR.get());
                        output.accept(ModItems.BASIC_STONE_GENERATOR.get());
                        output.accept(ModItems.BASIC_WOOD_GENERATOR.get());
                        output.accept(ModItems.VOID_ENERGY_GENERATOR.get());
                        output.accept(ModItems.VOID_CABLE.get());
                        output.accept(ModItems.VOID_CONNECTOR.get());
                        output.accept(ModItems.VOID_RESISTOR.get());
                        output.accept(ModItems.CATACOMB_DOOR.get());
                        ModItems.DIVINE_RELICS.values().forEach(relic -> output.accept(relic.get()));
                        output.accept(ModItems.TRUE_HERO_LEO_SPAWN_EGG.get());
                        output.accept(ModItems.WORLD_TRAVELER_SPAWN_EGG.get());
                        output.accept(ModItems.EXPERIENCE_AMULET.get());
                        output.accept(ModItems.ANCIENT_RING.get());
                        output.accept(ModItems.WARRIOR_RING.get());
                        output.accept(ModItems.MANA_CRYSTAL_RING.get());
                        output.accept(ModItems.COURT_ARCANE_RING.get());
                        output.accept(ModItems.MANA_FOCUS_PENDANT.get());
                        output.accept(ModItems.ARCHMAGE_AMETHYST_AMULET.get());
                        output.accept(ModItems.COAL_GUILD_MEDAL.get());
                        output.accept(ModItems.COPPER_GUILD_MEDAL.get());
                        output.accept(ModItems.IRON_GUILD_MEDAL.get());
                        output.accept(ModItems.GOLD_GUILD_MEDAL.get());
                        output.accept(ModItems.EMERALD_GUILD_MEDAL.get());
                        output.accept(ModItems.DIAMOND_GUILD_MEDAL.get());
                        output.accept(ModItems.NETHERITE_GUILD_MEDAL.get());
                        output.accept(ModItems.SPIRITUAL_SWORD.get());
                        output.accept(ModItems.ADVENTURER_SPAWN_EGG.get());
                        output.accept(ModItems.TOWNSWOMAN_SPAWN_EGG.get());
                        output.accept(ModItems.BANDIT_SPAWN_EGG.get());
                        output.accept(ModItems.UNDEAD_ADVENTURER_SPAWN_EGG.get());
                        output.accept(ModItems.WIND_MASTER_SPAWN_EGG.get());
                        output.accept(ModItems.GUILD_MASTER_SPAWN_EGG.get());
                        output.accept(ModItems.ALICE_SPAWN_EGG.get());
                        output.accept(ModItems.PELOTITA_SPAWN_EGG.get());
                        output.accept(ModItems.STARRY_SPAWN_EGG.get());
                        output.accept(ModItems.BRAMBI_SPAWN_EGG.get());
                        output.accept(ModItems.CHUBBY_SPAWN_EGG.get());
                        output.accept(ModItems.CINNAMOROLL_SPAWN_EGG.get());
                        output.accept(ModItems.REDFOX_SPAWN_EGG.get());
                        output.accept(ModItems.TOMPER_SPAWN_EGG.get());
                        output.accept(ModItems.TOMPER_BEAR_SPAWN_EGG.get());
                        output.accept(com.pablo.tenseicraft.magic.tomper.TomperSpells.createGrimoireForStage(3));
                        output.accept(com.pablo.tenseicraft.magic.SpecialGrimoireHelper.createCreativeFrogGrimoire());
                        output.accept(ModItems.VOIDBORN_SPAWN_EGG.get());
                        output.accept(ModItems.VOIDBORN_EXECUTOR_SPAWN_EGG.get());
                        output.accept(ModItems.HORNLESS_VOIDBORN_SPAWN_EGG.get());
                        output.accept(ModItems.HORNED_VOIDBORN_SPAWN_EGG.get());
                        output.accept(ModItems.COLOSSAL_VOIDBORN_SPAWN_EGG.get());
                        output.accept(ModItems.VOIDBORN_LEECH_SPAWN_EGG.get());
                        output.accept(ModItems.VOIDBORN_STALKER_SPAWN_EGG.get());
                        output.accept(ModItems.ESCAPE_SCROLL.get());
                        output.accept(ModItems.ADVENTURER_CARD.get());
                        output.accept(ModItems.HIGH_EXPERIENCE_BOTTLE.get());
                        output.accept(ModItems.LESSER_SOUL_FRAGMENT.get());
                        output.accept(ModItems.RESONANT_SOUL_CRYSTAL.get());
                        output.accept(ModItems.RADIANT_SOUL_GEM.get());
                        output.accept(ModItems.PRIMORDIAL_SOUL_CORE.get());
                        output.accept(ModItems.ANCIENT_FORGE_REINFORCEMENT.get());
                        output.accept(ModBlocks.ABYSSAL_STONE.get());
                        output.accept(ModBlocks.VOIDSTEEL_ORE.get());
                        output.accept(ModItems.RAW_VOIDSTEEL.get());
                        output.accept(ModItems.VOIDSTEEL_INGOT.get());
                        output.accept(ModItems.VOIDSTEEL_HELMET.get());
                        output.accept(ModItems.VOIDSTEEL_CHESTPLATE.get());
                        output.accept(ModItems.VOIDSTEEL_LEGGINGS.get());
                        output.accept(ModItems.VOIDSTEEL_BOOTS.get());
                        output.accept(ModItems.VOID_APPLE.get());
                        output.accept(ModItems.BUTTER_COOKIE.get());
                        output.accept(ModItems.SYLPHS_FANG.get());
                        output.accept(ModItems.IFRITS_EDGE.get());
                        output.accept(ModItems.UNDINES_GRACE.get());
                        output.accept(ModItems.GNOMES_BASTION.get());
                        output.accept(ModItems.ANCIENT_METAL_NUGGET.get());
                        output.accept(ModItems.ANCIENT_METAL_INGOT.get());
                        output.accept(ModItems.ANCIENT_METAL_BLUEPRINT.get());
                        output.accept(ModItems.ANCIENT_METAL_HELMET.get());
                        output.accept(ModItems.ANCIENT_METAL_CHESTPLATE.get());
                        output.accept(ModItems.ANCIENT_METAL_LEGGINGS.get());
                        output.accept(ModItems.ANCIENT_METAL_BOOTS.get());
                        output.accept(ModItems.ANCIENT_METAL_SWORD.get());
                        output.accept(ModItems.ANCIENT_METAL_PICKAXE.get());
                        output.accept(ModItems.ANCIENT_METAL_AXE.get());
                        output.accept(ModItems.ANCIENT_METAL_SHOVEL.get());
                        output.accept(ModItems.ANCIENT_METAL_HOE.get());
                        for (int gateRank = 0; gateRank <= 5; gateRank++) {
                            output.accept(com.pablo.tenseicraft.gate.MagicStoneItem.create(gateRank, 1));
                        }
                        output.accept(ModBlocks.RIFT_MONOLITH.get());
                        output.accept(ModBlocks.BRAMBI_STATUE.get());
                        output.accept(ModBlocks.STARRY_STATUE.get());
                        output.accept(ModBlocks.CHUBBY_STATUE.get());
                        output.accept(ModItems.LIFE_SEEDS.get());
                        output.accept(ModItems.RAINBOW_PETALS.get());
                        output.accept(ModItems.RPG_EXPERIENCE_BOTTLE.get());
                        output.accept(ModItems.PRISMATIC_POTION.get());
                        output.accept(ModItems.PRISMATIC_STRENGTH_POTION.get());
                        output.accept(ModItems.PRISMATIC_SWIFTNESS_POTION.get());
                        output.accept(ModItems.PRISMATIC_HEALING_POTION.get());
                        output.accept(ModItems.PRISMATIC_RECOVERY_POTION.get());
                        output.accept(ModItems.MEGU_SPAWN_EGG.get());
                        output.accept(ModItems.ALCHEMIST_SPAWN_EGG.get());
                        output.accept(ModItems.ELDER_WIZARD_SPAWN_EGG.get());
                        output.accept(ModItems.COURT_MAGE_SPAWN_EGG.get());
                        output.accept(ModItems.SPIRITUAL_REAPER_SPAWN_EGG.get());
                        output.accept(ModItems.OUTLAW_SPAWN_EGG.get());
                        output.accept(ModItems.MAGIC_KNIGHT_MANTLE.get());
                        output.accept(ModItems.NOBLE_MAGIC_KNIGHT_MANTLE.get());
                        output.accept(ModItems.HIDDENEDGE.get());
                        output.accept(ModItems.REAPER_EMBLEM.get());
                        output.accept(ModItems.WIND_BELT.get());
                        output.accept(ModItems.UNDEAD_BELT.get());
                        output.accept(ModItems.NIGHT_STALKER_RING.get());
                        output.accept(ModItems.CULTIST_BLADE_SCROLL.get());
                        output.accept(ModItems.ROGUE_MAGE_SPAWN_EGG.get());
                        output.accept(ModBlocks.MAGIC_ANVIL.get());
                        output.accept(ModItems.VOIDSTEEL_BLOCK.get());
                        output.accept(ModItems.BASE_COMPUTER.get());
                    })
                    .build());
}
