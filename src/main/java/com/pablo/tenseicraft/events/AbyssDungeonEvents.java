package com.pablo.tenseicraft.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.StatType;
import com.pablo.tenseicraft.entities.AdventurerNpcEntity;
import com.pablo.tenseicraft.entities.ColossalVoidbornEntity;
import com.pablo.tenseicraft.entities.CultistBossEntity;
import com.pablo.tenseicraft.entities.HornedVoidbornEntity;
import com.pablo.tenseicraft.entities.HornlessVoidbornEntity;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.entities.PelotitaEntity;
import com.pablo.tenseicraft.entities.TownswomanNpcEntity;
import com.pablo.tenseicraft.entities.VoidbornEntity;
import com.pablo.tenseicraft.entities.VoidbornExecutorEntity;
import com.pablo.tenseicraft.entities.VoidbornLeechEntity;
import com.pablo.tenseicraft.init.ModBlocks;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.world.dimension.AbyssTeleportHelper;
import com.pablo.tenseicraft.world.dimension.ModDimensions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public class AbyssDungeonEvents {

    // Tracks player-placed blocks in the Abyss Rift to prevent place-and-break ore farming exploits
    private static final Set<Long> PLAYER_PLACED_ORES = ConcurrentHashMap.newKeySet();

    /**
     * En el Abismo solo se permite el spawn de criaturas abisales (Voidborns y Bosses del Abismo).
     * Se bloquean todos los monstruos normales vanilla y modded comunes (zombies, creepers, etc.).
     */
    @SubscribeEvent
    public static void onEntityJoinAbyss(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (ModDimensions.isAbyssRift(event.getLevel())) {
            Entity entity = event.getEntity();
            if (entity instanceof Enemy || entity instanceof Monster) {
                if (!(entity instanceof VoidbornEntity)
                        && !(entity instanceof VoidbornLeechEntity)
                        && !(entity instanceof VoidbornExecutorEntity)
                        && !(entity instanceof ColossalVoidbornEntity)
                        && !(entity instanceof HornedVoidbornEntity)
                        && !(entity instanceof HornlessVoidbornEntity)
                        && !(entity instanceof CultistBossEntity)
                        && !(entity instanceof com.pablo.tenseicraft.entities.EclipseBossEntity)
                        && !(entity instanceof com.pablo.tenseicraft.entities.EclipseCultistEntity)
                        && !(entity instanceof PelotitaEntity)) {
                    event.setCanceled(true);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel().isClientSide()) {
            return;
        }
        if (event.getLevel() instanceof Level level && ModDimensions.isAbyssRift(level)) {
            BlockState placed = event.getPlacedBlock();
            if (isOreBlock(placed)) {
                PLAYER_PLACED_ORES.add(event.getPos().asLong());
            }
        }
    }

    private static boolean isOreBlock(BlockState state) {
        return state.is(Tags.Blocks.ORES)
                || state.getBlock() instanceof DropExperienceBlock
                || state.is(BlockTags.GOLD_ORES)
                || state.is(BlockTags.IRON_ORES)
                || state.is(BlockTags.DIAMOND_ORES);
    }

    /**
     * Radial Ore & Mineral Reward Scaling:
     * When mining ores in the Abyss Rift, distance from (0,0) enriches drops with rarer minerals & artifacts.
     */
    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        Level level = (Level) event.getLevel();
        if (level.isClientSide()) {
            return;
        }

        if (event.getPlayer().isCreative()) {
            return;
        }

        BlockPos pos = event.getPos();
        BlockState state = event.getState();

        // Control de dureza y requerimiento de Pico de Netherite para el Mineral de Voidsteel
        if (state.is(ModBlocks.VOIDSTEEL_ORE.get())) {
            ItemStack tool = event.getPlayer().getMainHandItem();
            boolean isNetheritePickaxe = tool.is(Items.NETHERITE_PICKAXE);
            if (!isNetheritePickaxe) {
                event.getPlayer().displayClientMessage(
                        Component.translatable("tenseicraft.abyss.voidsteel_pickaxe_required"),
                        true
                );
                event.getPlayer().playNotifySound(SoundEvents.ANVIL_HIT, SoundSource.BLOCKS, 0.6f, 0.7f);
                event.setCanceled(true);
                return;
            }
        }

        if (!ModDimensions.isAbyssRift(level)) {
            return;
        }
        if (!isOreBlock(state)) {
            return;
        }

        // Prevent infinite ore duplication exploit from player-placed blocks
        if (PLAYER_PLACED_ORES.remove(pos.asLong())) {
            return;
        }

        // Prevent infinite ore duplication exploit when mining with Silk Touch
        ItemStack tool = event.getPlayer().getMainHandItem();
        var lookup = level.registryAccess().lookup(Registries.ENCHANTMENT);
        if (lookup.isPresent()) {
            var silkTouch = lookup.get().get(Enchantments.SILK_TOUCH);
            if (silkTouch.isPresent() && EnchantmentHelper.getItemEnchantmentLevel(silkTouch.get(), tool) > 0) {
                return;
            }
        }

        double distance = Math.sqrt((double) pos.getX() * pos.getX() + (double) pos.getZ() * pos.getZ());
        RandomSource random = level.getRandom();
        ItemStack bonusDrop = ItemStack.EMPTY;

        // Luck stat bonus (+0.5% chance per Luck point)
        float luckBonus = 0.0f;
        PlayerRpgData data = event.getPlayer().getData(ModAttachments.PLAYER_RPG_DATA);
        if (data != null) {
            int luck = data.getTotalStatPoints(event.getPlayer(), StatType.LUCK);
            luckBonus = luck * 0.005f;
        }

        if (distance < 250) {
            // Zone 1: Extra Iron / Copper / Coal
            if (random.nextFloat() < (0.25f + luckBonus)) {
                bonusDrop = random.nextBoolean() ? new ItemStack(Items.RAW_IRON, 1 + random.nextInt(2))
                        : new ItemStack(Items.RAW_COPPER, 2 + random.nextInt(3));
            }
        } else if (distance < 600) {
            // Zone 2: Gold, Redstone, Lapis, Amethyst
            if (random.nextFloat() < (0.30f + luckBonus)) {
                float r = random.nextFloat();
                if (r < 0.35f) bonusDrop = new ItemStack(Items.RAW_GOLD, 1 + random.nextInt(2));
                else if (r < 0.70f) bonusDrop = new ItemStack(Items.REDSTONE, 2 + random.nextInt(4));
                else bonusDrop = new ItemStack(Items.AMETHYST_SHARD, 1 + random.nextInt(2));
            }
        } else if (distance < 1100) {
            // Zone 3: Diamonds, Emeralds
            if (random.nextFloat() < (0.25f + luckBonus)) {
                bonusDrop = random.nextFloat() < 0.65f ? new ItemStack(Items.DIAMOND, 1 + random.nextInt(2))
                        : new ItemStack(ModItems.TENC.get(), 1 + random.nextInt(2));
            }
        } else if (distance < 1800) {
            // Zone 4: Ancient Debris, Netherite Scrap, Diamond Blocks
            if (random.nextFloat() < (0.20f + luckBonus)) {
                float r = random.nextFloat();
                if (r < 0.50f) bonusDrop = new ItemStack(Items.NETHERITE_SCRAP, 1);
                else if (r < 0.80f) bonusDrop = new ItemStack(Items.ANCIENT_DEBRIS, 1);
                else bonusDrop = new ItemStack(Items.DIAMOND, 3);
            }
        } else {
            // Heart of Abyss: Pure Netherite Ingot, Ancient Debris
            if (random.nextFloat() < (0.15f + luckBonus)) {
                bonusDrop = random.nextFloat() < 0.35f ? new ItemStack(Items.NETHERITE_INGOT, 1)
                        : new ItemStack(Items.ANCIENT_DEBRIS, 2);
            }
        }

        if (!bonusDrop.isEmpty() && level instanceof ServerLevel serverLevel) {
            ItemEntity entity = new ItemEntity(serverLevel, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, bonusDrop);
            entity.setDefaultPickUpDelay();
            serverLevel.addFreshEntity(entity);

            serverLevel.sendParticles(ParticleTypes.PORTAL, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 10, 0.3, 0.3, 0.3, 0.1);
            serverLevel.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 6, 0.3, 0.3, 0.3, 0.05);
            serverLevel.playSound(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.0f, 1.3f);

            event.getPlayer().displayClientMessage(
                    Component.translatable("tenseicraft.abyss.resonance", (int) distance, bonusDrop.getHoverName(), bonusDrop.getCount()),
                    true
            );
        }
    }

    /**
     * Infinite Cave Dungeon Zone HUD:
     * Periodically updates the player's action bar with their current radial distance, zone name, and threat level.
     */
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        if (!ModDimensions.isAbyssRift(player.level())) {
            return;
        }

        // Run check every 2 seconds (40 ticks)
        if (player.tickCount % 40 == 0) {
            int dist = (int) Math.sqrt(player.getX() * player.getX() + player.getZ() * player.getZ());
            Component zoneComp = AbyssTeleportHelper.getZoneComponent(dist);
            Component threatComp = AbyssTeleportHelper.getThreatBadge(dist);

            Component zoneText = Component.translatable("tenseicraft.abyss.zone_hud", zoneComp, dist, threatComp);

            player.displayClientMessage(zoneText, true);
        }

        // Cultist Boss rematch check every 10 seconds (200 ticks)
        if (player.tickCount % 200 == 0) {
            checkCultistSpawn(player);
        }
    }

    /** Reúne con su dueño a los contratados que se hayan quedado solos en el Abismo. */
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % 40 != 0) return;
        ServerLevel abyss = event.getServer().getLevel(ModDimensions.ABYSS_RIFT_LEVEL);
        if (abyss == null) return;
        for (Entity entity : abyss.getAllEntities()) {
            if (entity instanceof AdventurerNpcEntity adv && adv.isHired()) {
                AbyssTeleportHelper.rejoinOwnerIfLeftBehind(adv, adv.getHiringPlayerUUID());
            } else if (entity instanceof TownswomanNpcEntity tw
                    && tw.getWorkerStatus() == TownswomanNpcEntity.WorkerStatus.ESCORTING) {
                AbyssTeleportHelper.rejoinOwnerIfLeftBehind(tw, tw.getHiringPlayerUUID());
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            AbyssTeleportHelper.onOwnerLogout(player);
        }
    }

    private static void checkCultistSpawn(ServerPlayer player) {
        double distFromCenter = Math.sqrt(player.getX() * player.getX() + player.getZ() * player.getZ());
        if (distFromCenter < 50.0) {
            return; // Don't spawn in safe central monolith sanctuary
        }

        long gameTime = player.level().getGameTime();
        long lastSpawn = player.getPersistentData().getLong("RpgLastCultistSpawnAttempt");
        if (lastSpawn > 0 && gameTime - lastSpawn < 2400L) {
            return; // At least 2 minutes between spawn events
        }

        ServerLevel serverLevel = player.serverLevel();
        List<CultistBossEntity> existing = serverLevel.getEntitiesOfClass(
                CultistBossEntity.class,
                player.getBoundingBox().inflate(128.0)
        );
        if (!existing.isEmpty()) {
            return;
        }

        // El primer combate es la misión de Alice en el Overworld; en el Abismo solo hay revanchas
        PlayerRpgData rpgData = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (rpgData == null || !rpgData.hasDefeatedCultistBoss()) {
            return;
        }

        if (player.getRandom().nextFloat() < 0.03f) {
            // Find valid floor position 18 to 28 blocks away from player
            double angle = player.getRandom().nextDouble() * Math.PI * 2.0;
            double radius = 18.0 + player.getRandom().nextDouble() * 10.0;
            int targetX = (int) (player.getX() + Math.cos(angle) * radius);
            int targetZ = (int) (player.getZ() + Math.sin(angle) * radius);
            int playerY = (int) player.getY();

            BlockPos columnCheck = new BlockPos(targetX, playerY, targetZ);
            if (!serverLevel.hasChunkAt(columnCheck)) {
                return;
            }

            BlockPos spawnPos = null;
            for (int dy = -16; dy <= 16; dy++) {
                BlockPos check = new BlockPos(targetX, playerY + dy, targetZ);
                if (serverLevel.getBlockState(check).isAir()
                        && serverLevel.getBlockState(check.above()).isAir()
                        && !serverLevel.getBlockState(check.below()).isAir()
                        && !serverLevel.getBlockState(check.below()).liquid()) {
                    spawnPos = check;
                    break;
                }
            }

            if (spawnPos != null) {
                CultistBossEntity cultist =
                        ModEntities.CULTIST.get().create(serverLevel);
                if (cultist != null) {
                    cultist.moveTo(spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5, player.getRandom().nextFloat() * 360.0F, 0.0F);
                    cultist.finalizeSpawn(serverLevel, serverLevel.getCurrentDifficultyAt(spawnPos), MobSpawnType.EVENT, null);
                    serverLevel.addFreshEntity(cultist);

                    player.getPersistentData().putLong("RpgLastCultistSpawnAttempt", gameTime);

                    // Menacing notification sound and title
                    for (ServerPlayer sp : serverLevel.players()) {
                        if (ModDimensions.isAbyssRift(sp.level())) {
                            sp.connection.send(new ClientboundSetTitlesAnimationPacket(10, 70, 20));
                            sp.connection.send(new ClientboundSetTitleTextPacket(Component.translatable("tenseicraft.abyss.cultist_spawn.title")));
                            sp.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("tenseicraft.abyss.cultist_spawn.subtitle")));

                            sp.sendSystemMessage(Component.translatable("tenseicraft.abyss.cultist_spawn.chat"));
                            sp.playNotifySound(SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.2F, 0.8F);
                            sp.playNotifySound(SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 1.0F, 1.2F);
                        }
                    }
                }
            }
        }
    }

    /**
     * All monsters killed inside the Abyss Rift drop an Escape Scroll
     * ensuring players are never trapped even if they lost their initial scroll.
     */
    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        if (ModDimensions.isAbyssRift(event.getEntity().level())) {
            if (event.getEntity() instanceof Monster) {
                event.getEntity().spawnAtLocation(new ItemStack(ModItems.ESCAPE_SCROLL.get(), 1));
            }
        }
    }
}
