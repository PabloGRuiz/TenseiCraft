package com.pablo.tenseicraft.gate;

import com.pablo.tenseicraft.divine.DivinePowers;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootTable;

import java.util.List;

/** Temas de mazmorra: paleta de bloques, enemigos, campeón y peligro telegrafiado del jefe. */
public enum GateTheme {
    CRYPT("crypt",
            Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.DEEPSLATE_BRICKS, Blocks.CHISELED_STONE_BRICKS,
            Blocks.SOUL_LANTERN,
            List.of(EntityType.ZOMBIE, EntityType.SKELETON, EntityType.HUSK),
            EntityType.WITHER_SKELETON, EntityType.WITHER_SKELETON, 1.6F,
            DivinePowers.Hazard.SOULFIRE),
    FROST("frost",
            Blocks.SNOW_BLOCK, Blocks.PACKED_ICE, Blocks.PACKED_ICE, Blocks.BLUE_ICE,
            Blocks.LANTERN,
            List.of(EntityType.STRAY, EntityType.SKELETON, EntityType.ZOMBIE),
            EntityType.STRAY, EntityType.POLAR_BEAR, 2.0F,
            DivinePowers.Hazard.TIDE),
    NEST("nest",
            Blocks.MOSS_BLOCK, Blocks.ROOTED_DIRT, Blocks.MUD_BRICKS, Blocks.MUDDY_MANGROVE_ROOTS,
            Blocks.OCHRE_FROGLIGHT,
            List.of(EntityType.SPIDER, EntityType.CAVE_SPIDER, EntityType.SILVERFISH),
            EntityType.SPIDER, EntityType.SPIDER, 2.6F,
            DivinePowers.Hazard.VINES),
    FORTRESS("fortress",
            Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS, Blocks.BLACKSTONE, Blocks.GILDED_BLACKSTONE,
            Blocks.LANTERN,
            List.of(EntityType.VINDICATOR, EntityType.PILLAGER, EntityType.PIGLIN_BRUTE),
            EntityType.PIGLIN_BRUTE, EntityType.RAVAGER, 1.2F,
            DivinePowers.Hazard.LAVA);

    public final String id;
    public final Block floor;
    public final Block floorAlt;
    public final Block wall;
    public final Block pillar;
    public final Block lamp;
    public final List<EntityType<?>> mobs;
    public final EntityType<?> elite;
    public final EntityType<?> boss;
    public final float bossScale;
    public final DivinePowers.Hazard hazard;

    GateTheme(String id, Block floor, Block floorAlt, Block wall, Block pillar, Block lamp,
              List<EntityType<?>> mobs, EntityType<?> elite, EntityType<?> boss, float bossScale,
              DivinePowers.Hazard hazard) {
        this.id = id;
        this.floor = floor;
        this.floorAlt = floorAlt;
        this.wall = wall;
        this.pillar = pillar;
        this.lamp = lamp;
        this.mobs = mobs;
        this.elite = elite;
        this.boss = boss;
        this.bossScale = bossScale;
        this.hazard = hazard;
    }

    /** Arma que se le da a cada tipo de enemigo (sin probabilidad de soltarla). */
    public static Item weaponFor(EntityType<?> type) {
        if (type == EntityType.SKELETON || type == EntityType.STRAY) return Items.BOW;
        if (type == EntityType.PILLAGER) return Items.CROSSBOW;
        if (type == EntityType.VINDICATOR) return Items.IRON_AXE;
        if (type == EntityType.PIGLIN_BRUTE) return Items.GOLDEN_AXE;
        if (type == EntityType.WITHER_SKELETON) return Items.STONE_SWORD;
        if (type == EntityType.ZOMBIE || type == EntityType.HUSK) return Items.IRON_SHOVEL;
        return null;
    }

    /** Botín del cofre según el rango del portal (0=F .. 5=A). */
    public static ResourceKey<LootTable> lootFor(int rank, boolean boss) {
        if (boss) {
            return rank >= 4 ? BuiltInLootTables.END_CITY_TREASURE
                    : rank >= 2 ? BuiltInLootTables.BASTION_TREASURE : BuiltInLootTables.STRONGHOLD_CORRIDOR;
        }
        return rank >= 4 ? BuiltInLootTables.ANCIENT_CITY
                : rank >= 2 ? BuiltInLootTables.ABANDONED_MINESHAFT : BuiltInLootTables.SIMPLE_DUNGEON;
    }
}
