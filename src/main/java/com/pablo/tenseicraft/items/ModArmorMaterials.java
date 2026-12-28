package com.pablo.tenseicraft.items;

import com.pablo.tenseicraft.TenseiCraftMod;
import net.minecraft.Util;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.EnumMap;
import java.util.List;

/**
 * Materiales de armadura propios de TenseiCraft.
 */
public final class ModArmorMaterials {

    public static final DeferredRegister<ArmorMaterial> ARMOR_MATERIALS =
            DeferredRegister.create(Registries.ARMOR_MATERIAL, TenseiCraftMod.MOD_ID);

    public static final Holder<ArmorMaterial> MAGIC_KNIGHT = ARMOR_MATERIALS.register("magic_knight", () ->
            new ArmorMaterial(
                    Util.make(new EnumMap<>(ArmorItem.Type.class), map -> {
                        map.put(ArmorItem.Type.BOOTS, 2);
                        map.put(ArmorItem.Type.LEGGINGS, 5);
                        map.put(ArmorItem.Type.CHESTPLATE, 6);
                        map.put(ArmorItem.Type.HELMET, 2);
                        map.put(ArmorItem.Type.BODY, 6);
                    }),
                    20,
                    SoundEvents.ARMOR_EQUIP_LEATHER,
                    () -> Ingredient.of(Items.BLACK_WOOL, Items.GOLD_INGOT, Items.AMETHYST_SHARD),
                    List.of(new ArmorMaterial.Layer(
                            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "magic_knight")
                    )),
                    1.0F,
                    0.0F
            )
    );

    /** Manto Noble (Linaje Noble de la Corte): misma defensa que el Manto, textura clara (capa "noble_magic_knight"). */
    public static final Holder<ArmorMaterial> NOBLE_MAGIC_KNIGHT = ARMOR_MATERIALS.register("noble_magic_knight", () ->
            new ArmorMaterial(
                    Util.make(new EnumMap<>(ArmorItem.Type.class), map -> {
                        map.put(ArmorItem.Type.BOOTS, 2);
                        map.put(ArmorItem.Type.LEGGINGS, 5);
                        map.put(ArmorItem.Type.CHESTPLATE, 7);
                        map.put(ArmorItem.Type.HELMET, 2);
                        map.put(ArmorItem.Type.BODY, 7);
                    }),
                    25,
                    SoundEvents.ARMOR_EQUIP_LEATHER,
                    () -> Ingredient.of(Items.WHITE_WOOL, Items.GOLD_INGOT, Items.AMETHYST_SHARD),
                    List.of(new ArmorMaterial.Layer(
                            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "noble_magic_knight")
                    )),
                    1.5F,
                    0.0F
            )
    );

    public static final Holder<ArmorMaterial> VOIDSTEEL = ARMOR_MATERIALS.register("voidsteel", () ->
            new ArmorMaterial(
                    Util.make(new EnumMap<>(ArmorItem.Type.class), map -> {
                        map.put(ArmorItem.Type.BOOTS, 4);
                        map.put(ArmorItem.Type.LEGGINGS, 7);
                        map.put(ArmorItem.Type.CHESTPLATE, 9);
                        map.put(ArmorItem.Type.HELMET, 4);
                        map.put(ArmorItem.Type.BODY, 11);
                    }),
                    22,
                    SoundEvents.ARMOR_EQUIP_NETHERITE,
                    () -> Ingredient.of(ModItems.VOIDSTEEL_INGOT.get()),
                    List.of(new ArmorMaterial.Layer(
                            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "voidsteel")
                    )),
                    4.0F,
                    0.15F
            )
    );

    public static final Holder<ArmorMaterial> ANCIENT_METAL = ARMOR_MATERIALS.register("ancient_metal", () ->
            new ArmorMaterial(
                    Util.make(new EnumMap<>(ArmorItem.Type.class), map -> {
                        map.put(ArmorItem.Type.BOOTS, 5);
                        map.put(ArmorItem.Type.LEGGINGS, 9);
                        map.put(ArmorItem.Type.CHESTPLATE, 11);
                        map.put(ArmorItem.Type.HELMET, 5);
                        map.put(ArmorItem.Type.BODY, 14);
                    }),
                    25,
                    SoundEvents.ARMOR_EQUIP_NETHERITE,
                    () -> Ingredient.of(ModItems.ANCIENT_METAL_INGOT.get()),
                    List.of(new ArmorMaterial.Layer(
                            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "ancient_metal")
                    )),
                    6.5F,
                    0.22F
            )
    );

    private ModArmorMaterials() {}
}
