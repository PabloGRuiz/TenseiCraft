package com.pablo.tenseicraft.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.advancements.ModAdvancements;
import com.pablo.tenseicraft.data.FactionType;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.entities.AliceBossEntity;
import com.pablo.tenseicraft.entities.MagicSpellProjectileEntity;
import com.pablo.tenseicraft.entities.MiraiCaptainNpcEntity;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.entities.RedfoxBossEntity;
import com.pablo.tenseicraft.entities.ShadowCloneEntity;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.world.dimension.ModDimensions;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Gestor de la dimensión liminal "Between Worlds" (Entre Mundos) y la Prueba 1 de Iniciación
 * de los Segadores Espirituales (combate contra Alice — Ingeniera Espiritual).
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public class BetweenWorldsDimensionEvents {

    private static final String TAG_RETURN_DIM = "BetweenWorldsReturnDim";
    private static final String TAG_RETURN_X = "BetweenWorldsReturnX";
    private static final String TAG_RETURN_Y = "BetweenWorldsReturnY";
    private static final String TAG_RETURN_Z = "BetweenWorldsReturnZ";

    private static final Map<UUID, Integer> PENDING_RETURN_TICKS = new HashMap<>();

    /**
     * Inicia la Prueba 1 de los Segadores Espirituales: transporta al jugador a "Between Worlds"
     * y manifiesta a Alice (Jefe Ingeniera Espiritual) frente a él.
     */
    public static boolean startAliceCombatTrial(ServerPlayer player) {
        if (player == null || player.getServer() == null) return false;
        ServerLevel bw = player.getServer().getLevel(ModDimensions.BETWEEN_WORLDS_LEVEL);
        if (bw == null) {
            player.sendSystemMessage(Component.translatable("tenseicraft.between_worlds.unavailable")
                    .withStyle(ChatFormatting.RED));
            return false;
        }

        // Guardar coordenadas de retorno antes de transportar
        CompoundTag pData = player.getPersistentData();
        pData.putString(TAG_RETURN_DIM, player.level().dimension().location().toString());
        pData.putDouble(TAG_RETURN_X, player.getX());
        pData.putDouble(TAG_RETURN_Y, player.getY());
        pData.putDouble(TAG_RETURN_Z, player.getZ());

        // Limpiar arena previa y garantizar suelo de barrera invisible en Y=0
        clearArenaEntities(bw);
        ensureInvisibleFloor(bw, 0, 0, 48);

        // Efectos en origen
        ServerLevel origin = player.serverLevel();
        origin.sendParticles(ParticleTypes.REVERSE_PORTAL, player.getX(), player.getY() + 1.0, player.getZ(), 45, 0.5, 0.8, 0.5, 0.12);
        origin.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.2F, 0.85F);

        // Transportar al jugador a Between Worlds (Y=1 sobre la capa invisible de Y=0)
        player.teleportTo(bw, 0.5D, 1.1D, 11.5D, Set.of(), 180.0F, 0.0F);
        player.resetFallDistance();
        player.setHealth(player.getMaxHealth());

        // Manifestar a Alice Jefe frente al jugador
        AliceBossEntity boss = ModEntities.ALICE_BOSS.get().create(bw);
        if (boss != null) {
            boss.moveTo(0.5D, 1.0D, -4.5D, 0.0F, 0.0F);
            boss.configureForChallenger(player);
            bw.addFreshEntity(boss);
        }

        // Título liminal de entrada
        player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 50, 15));
        player.connection.send(new ClientboundSetTitleTextPacket(
                Component.translatable("tenseicraft.between_worlds.title").withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD)));
        player.connection.send(new ClientboundSetSubtitleTextPacket(
                Component.translatable("tenseicraft.between_worlds.subtitle").withStyle(ChatFormatting.LIGHT_PURPLE)));

        bw.playSound(null, 0.5D, 1.0D, 3.0D, SoundEvents.BEACON_ACTIVATE, SoundSource.AMBIENT, 1.0F, 1.2F);
        return true;
    }

    /**
     * Inicia la Prueba 2 de los Segadores Espirituales: combate contra Redfox (Especialista en Combate)
     * usando Fuerza Primordial dentro de "Between Worlds".
     */
    public static boolean startRedfoxCombatTrial(ServerPlayer player) {
        if (player == null || player.getServer() == null) return false;
        ServerLevel bw = player.getServer().getLevel(ModDimensions.BETWEEN_WORLDS_LEVEL);
        if (bw == null) {
            player.sendSystemMessage(Component.translatable("tenseicraft.between_worlds.unavailable")
                    .withStyle(ChatFormatting.RED));
            return false;
        }

        CompoundTag pData = player.getPersistentData();
        pData.putString(TAG_RETURN_DIM, player.level().dimension().location().toString());
        pData.putDouble(TAG_RETURN_X, player.getX());
        pData.putDouble(TAG_RETURN_Y, player.getY());
        pData.putDouble(TAG_RETURN_Z, player.getZ());

        clearArenaEntities(bw);
        ensureInvisibleFloor(bw, 0, 0, 48);

        ServerLevel origin = player.serverLevel();
        origin.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.0, player.getZ(), 40, 0.5, 0.8, 0.5, 0.12);
        origin.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.2F, 1.05F);

        player.teleportTo(bw, 0.5D, 1.1D, 11.5D, Set.of(), 180.0F, 0.0F);
        player.resetFallDistance();
        player.setHealth(player.getMaxHealth());

        RedfoxBossEntity boss = ModEntities.REDFOX_BOSS.get().create(bw);
        if (boss != null) {
            boss.moveTo(0.5D, 1.0D, -4.5D, 0.0F, 0.0F);
            boss.configureForChallenger(player);
            bw.addFreshEntity(boss);
        }

        player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 50, 15));
        player.connection.send(new ClientboundSetTitleTextPacket(
                Component.translatable("tenseicraft.between_worlds.title").withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD)));
        player.connection.send(new ClientboundSetSubtitleTextPacket(
                Component.translatable("tenseicraft.between_worlds.subtitle_redfox").withStyle(ChatFormatting.GOLD)));

        bw.playSound(null, 0.5D, 1.0D, 3.0D, SoundEvents.BEACON_ACTIVATE, SoundSource.AMBIENT, 1.0F, 1.2F);
        return true;
    }

    /**
     * Indica si actualmente hay un jefe de prueba activo en Between Worlds.
     */
    public static boolean hasActiveTrialBoss(ServerLevel bw) {
        if (bw == null) return false;
        return !bw.getEntities(ModEntities.ALICE_BOSS.get(), Entity::isAlive).isEmpty()
                || !bw.getEntities(ModEntities.REDFOX_BOSS.get(), Entity::isAlive).isEmpty();
    }

    /**
     * Abre una audiencia liminal con la Capitana Mirai en "Between Worlds" mediante el Emblema de los Segadores.
     */
    public static boolean openMiraiAudience(ServerPlayer player) {
        if (player == null || player.getServer() == null) return false;
        ServerLevel bw = player.getServer().getLevel(ModDimensions.BETWEEN_WORLDS_LEVEL);
        if (bw == null) {
            player.sendSystemMessage(Component.translatable("tenseicraft.between_worlds.unavailable")
                    .withStyle(ChatFormatting.RED));
            return false;
        }
        if (hasActiveTrialBoss(bw)) {
            player.displayClientMessage(Component.translatable("tenseicraft.item.reaper_emblem.in_combat")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }

        if (!ModDimensions.isBetweenWorlds(player.level())) {
            CompoundTag pData = player.getPersistentData();
            pData.putString(TAG_RETURN_DIM, player.level().dimension().location().toString());
            pData.putDouble(TAG_RETURN_X, player.getX());
            pData.putDouble(TAG_RETURN_Y, player.getY());
            pData.putDouble(TAG_RETURN_Z, player.getZ());
        }

        clearArenaEntities(bw);
        ensureInvisibleFloor(bw, 0, 0, 48);

        ServerLevel origin = player.serverLevel();
        origin.sendParticles(ParticleTypes.ENCHANT, player.getX(), player.getY() + 1.0, player.getZ(), 45, 0.6, 0.9, 0.6, 0.15);
        origin.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.1F, 1.15F);

        player.teleportTo(bw, 0.5D, 1.1D, 8.5D, Set.of(), 180.0F, 0.0F);
        player.resetFallDistance();

        MiraiCaptainNpcEntity mirai = ModEntities.MIRAI_CAPTAIN.get().create(bw);
        if (mirai != null) {
            mirai.moveTo(0.5D, 1.0D, 2.0D, 0.0F, 0.0F);
            mirai.finalizeSpawn(bw, bw.getCurrentDifficultyAt(mirai.blockPosition()),
                    MobSpawnType.EVENT, null);
            bw.addFreshEntity(mirai);
        }

        player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 45, 15));
        player.connection.send(new ClientboundSetTitleTextPacket(
                Component.translatable("tenseicraft.between_worlds.title").withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD)));
        player.connection.send(new ClientboundSetSubtitleTextPacket(
                Component.translatable("tenseicraft.between_worlds.subtitle_mirai").withStyle(ChatFormatting.AQUA)));

        bw.playSound(null, 0.5D, 1.0D, 3.0D, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.AMBIENT, 1.2F, 1.05F);
        return true;
    }

    /** Guarda el punto de retorno del jugador antes de llevarlo a Entre Mundos (usado también por el Coliseo del Gremio). */
    public static void rememberReturnPoint(ServerPlayer player) {
        if (player == null || ModDimensions.isBetweenWorlds(player.level())) return;
        CompoundTag pData = player.getPersistentData();
        pData.putString(TAG_RETURN_DIM, player.level().dimension().location().toString());
        pData.putDouble(TAG_RETURN_X, player.getX());
        pData.putDouble(TAG_RETURN_Y, player.getY());
        pData.putDouble(TAG_RETURN_Z, player.getZ());
    }

    public static void returnFromBetweenWorlds(ServerPlayer player) {
        if (player == null || player.getServer() == null) return;
        MinecraftServer server = player.getServer();
        CompoundTag pData = player.getPersistentData();

        ServerLevel dest = server.overworld();
        if (pData.contains(TAG_RETURN_DIM)) {
            ResourceLocation dimLoc = ResourceLocation.tryParse(pData.getString(TAG_RETURN_DIM));
            if (dimLoc != null) {
                ServerLevel savedLevel = server.getLevel(ResourceKey.create(Registries.DIMENSION, dimLoc));
                if (savedLevel != null && !ModDimensions.isBetweenWorlds(savedLevel)) {
                    dest = savedLevel;
                }
            }
        }

        double rx = pData.contains(TAG_RETURN_X) ? pData.getDouble(TAG_RETURN_X) : dest.getSharedSpawnPos().getX() + 0.5D;
        double ry = pData.contains(TAG_RETURN_Y) ? pData.getDouble(TAG_RETURN_Y) : dest.getSharedSpawnPos().getY() + 1.0D;
        double rz = pData.contains(TAG_RETURN_Z) ? pData.getDouble(TAG_RETURN_Z) : dest.getSharedSpawnPos().getZ() + 0.5D;

        player.teleportTo(dest, rx, ry, rz, Set.of(), player.getYRot(), 0.0F);
        player.resetFallDistance();
        dest.sendParticles(ParticleTypes.END_ROD, rx, ry + 1.0, rz, 30, 0.5, 0.7, 0.5, 0.08);
        dest.playSound(null, rx, ry, rz, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.15F);
    }

    private static void ensureInvisibleFloor(ServerLevel level, int cx, int cz, int radius) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = cx - radius; x <= cx + radius; x++) {
            for (int z = cz - radius; z <= cz + radius; z++) {
                pos.set(x, 0, z);
                if (!level.getBlockState(pos).is(Blocks.BARRIER)) {
                    level.setBlock(pos, Blocks.BARRIER.defaultBlockState(), 2);
                }
            }
        }
    }

    private static void clearArenaEntities(ServerLevel bw) {
        List<AliceBossEntity> bosses = new ArrayList<>();
        bw.getEntities(ModEntities.ALICE_BOSS.get(), e -> true).forEach(bosses::add);
        for (AliceBossEntity b : bosses) b.discard();

        List<RedfoxBossEntity> rBosses = new ArrayList<>();
        bw.getEntities(ModEntities.REDFOX_BOSS.get(), e -> true).forEach(rBosses::add);
        for (RedfoxBossEntity rb : rBosses) rb.discard();

        List<ShadowCloneEntity> clones = new ArrayList<>();
        bw.getEntities(ModEntities.SHADOW_CLONE.get(), e -> true).forEach(clones::add);
        for (ShadowCloneEntity c : clones) c.discard();

        List<MagicSpellProjectileEntity> projs = new ArrayList<>();
        bw.getEntities(ModEntities.MAGIC_SPELL_PROJECTILE.get(), e -> true).forEach(projs::add);
        for (MagicSpellProjectileEntity p : projs) p.discard();

        List<MiraiCaptainNpcEntity> mirais = new ArrayList<>();
        bw.getEntities(ModEntities.MIRAI_CAPTAIN.get(), e -> true).forEach(mirais::add);
        for (MiraiCaptainNpcEntity m : mirais) m.discard();
    }

    @SubscribeEvent
    public static void onEntityJoinBetweenWorlds(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (!ModDimensions.isBetweenWorlds(event.getLevel())) return;

        Entity entity = event.getEntity();
        if (entity instanceof AliceBossEntity || entity instanceof RedfoxBossEntity
                || entity instanceof MiraiCaptainNpcEntity
                || entity instanceof ShadowCloneEntity
                || entity instanceof MagicSpellProjectileEntity) {
            return;
        }
        if (entity instanceof Enemy || entity instanceof Monster) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        if (!ModDimensions.isBetweenWorlds(event.getEntity().level())) return;

        if (event.getEntity() instanceof RedfoxBossEntity && event.getEntity().level() instanceof ServerLevel bw) {
            for (ServerPlayer sp : bw.players()) {
                PlayerRpgData rpg = sp.getData(ModAttachments.PLAYER_RPG_DATA);
                if (rpg != null) {
                    rpg.setRedfoxCombatTrialCompleted(true);
                    rpg.setAliceQuestActive(true);
                    rpg.setAliceQuestCompleted(true);
                    if (!rpg.hasReceivedSpiritualSword()) {
                        rpg.unlockSkill("magic_affinity");
                        rpg.setReceivedSpiritualSword(true);
                        rpg.addFactionStanding(FactionType.SPIRITUAL_REAPERS, 25);
                        ItemStack sword =
                                new ItemStack(ModItems.SPIRITUAL_SWORD.get());
                        if (!sp.addItem(sword)) {
                            sp.drop(sword, false);
                        }
                        ModAdvancements.award(
                                sp, ModAdvancements.OBTAIN_SPIRITUAL_SWORD);
                    }
                    if (rpg.hasDivineBlessingUnlocked()) {
                        rpg.addRpgXp(sp, 1500);
                    }
                    sp.giveExperiencePoints(450);
                    ModNetworking.syncToPlayer(sp);

                    // Detalle de lore: si el alma es Alta o Irregular, Redfox anticipa su futuro reencuentro (Fuerza Primordial)
                    if (rpg.getSoulDensity() != null && rpg.getSoulDensity().isDenseSoul()) {
                        sp.sendSystemMessage(Component.translatable("tenseicraft.boss.redfox.dense_soul_foreshadow")
                                .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC));
                    }
                }
                sp.sendSystemMessage(Component.translatable("tenseicraft.between_worlds.trial2_passed")
                        .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
                sp.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.1F);
                PENDING_RETURN_TICKS.put(sp.getUUID(), 100); // 5 segundos antes de volver al mundo real
            }
            return;
        }

        if (event.getEntity() instanceof AliceBossEntity boss && boss.level() instanceof ServerLevel bw) {
            for (ServerPlayer sp : bw.players()) {
                PlayerRpgData rpg = sp.getData(ModAttachments.PLAYER_RPG_DATA);
                if (rpg != null) {
                    rpg.setAliceCombatTrialCompleted(true);
                    if (rpg.hasDivineBlessingUnlocked()) {
                        rpg.addRpgXp(sp, 1200);
                    }
                    sp.giveExperiencePoints(350);
                    ModNetworking.syncToPlayer(sp);
                }
                sp.sendSystemMessage(Component.translatable("tenseicraft.between_worlds.trial_passed")
                        .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
                sp.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.1F);
                PENDING_RETURN_TICKS.put(sp.getUUID(), 80); // 4 segundos antes de volver al mundo real
            }
            return;
        }

        if (event.getEntity() instanceof ServerPlayer player) {
            PENDING_RETURN_TICKS.remove(player.getUUID());
            cleanupIfEmpty(player.serverLevel(), player);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        ServerLevel bw = server.getLevel(ModDimensions.BETWEEN_WORLDS_LEVEL);
        if (bw == null) return;

        // Seguridad anti-vacío en Between Worlds
        for (ServerPlayer sp : bw.players()) {
            if (sp.getY() < -4.0D) {
                sp.teleportTo(bw, sp.getX(), 1.5D, sp.getZ(), Set.of(), sp.getYRot(), sp.getXRot());
                sp.resetFallDistance();
            }
        }

        if (PENDING_RETURN_TICKS.isEmpty()) return;
        List<UUID> toReturn = new ArrayList<>();
        for (Map.Entry<UUID, Integer> entry : PENDING_RETURN_TICKS.entrySet()) {
            int rem = entry.getValue() - 1;
            if (rem <= 0) {
                toReturn.add(entry.getKey());
            } else {
                entry.setValue(rem);
            }
        }
        for (UUID uuid : toReturn) {
            PENDING_RETURN_TICKS.remove(uuid);
            ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
            if (sp != null && sp.isAlive() && ModDimensions.isBetweenWorlds(sp.level())) {
                returnFromBetweenWorlds(sp);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (event.getFrom().equals(ModDimensions.BETWEEN_WORLDS_LEVEL) && player.getServer() != null) {
            PENDING_RETURN_TICKS.remove(player.getUUID());
            ServerLevel bw = player.getServer().getLevel(ModDimensions.BETWEEN_WORLDS_LEVEL);
            if (bw != null) cleanupIfEmpty(bw, player);
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (ModDimensions.isBetweenWorlds(player.level()) && player.getServer() != null) {
            PENDING_RETURN_TICKS.remove(player.getUUID());
            ServerLevel bw = player.getServer().getLevel(ModDimensions.BETWEEN_WORLDS_LEVEL);
            if (bw != null) cleanupIfEmpty(bw, player);
        }
    }

    private static void cleanupIfEmpty(ServerLevel bw, @Nullable ServerPlayer excludingPlayer) {
        boolean anyRemaining = bw.players().stream()
                .anyMatch(p -> p != excludingPlayer && p.isAlive() && !p.isSpectator());
        if (!anyRemaining) {
            clearArenaEntities(bw);
        }
    }
}
