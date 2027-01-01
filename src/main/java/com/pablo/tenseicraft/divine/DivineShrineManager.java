package com.pablo.tenseicraft.divine;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.GreekGod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.events.DivineHeraldManager;
import com.pablo.tenseicraft.events.ModAttributesHandler;
import com.pablo.tenseicraft.init.ModBlocks;
import com.pablo.tenseicraft.items.DivineRelicItem;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.world.shrine.DivineShrineStructure;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Santuarios Divinos en el mundo: descubrimiento, rezos diarios, entrega de ofrendas,
 * recuperación de la Reliquia y conservación de la Reliquia al morir.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class DivineShrineManager {

    private DivineShrineManager() {}

    private static final String KEY_SEEN = "TenseiShrinesSeen";
    private static final Map<UUID, List<ItemStack>> KEPT_RELICS = new HashMap<>();

    // ------------------------------------------------------------------ Localización

    /** Centro aproximado (x, z) del santuario más cercano, o null si no hay ninguno en el radio. */
    public static BlockPos locateNearest(ServerLevel level, BlockPos from, int radiusChunks) {
        if (!level.dimension().equals(Level.OVERWORLD)) return null;
        BlockPos found = level.findNearestMapStructure(DivineShrineStructure.SHRINES_TAG, from, radiusChunks, false);
        if (found == null) return null;
        int cx = (found.getX() & ~15) + 8;
        int cz = (found.getZ() & ~15) + 8;
        return new BlockPos(cx, 64, cz);
    }

    /** Carga el chunk del santuario y devuelve la posición exacta del altar (o el suelo del centro). */
    public static BlockPos resolveAltar(ServerLevel level, BlockPos approxCenter) {
        LevelChunk chunk = level.getChunk(approxCenter.getX() >> 4, approxCenter.getZ() >> 4);
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, approxCenter.getX(), approxCenter.getZ());
        for (int y = Math.min(level.getMaxBuildHeight() - 1, top + 4); y > level.getMinBuildHeight(); y--) {
            BlockPos p = new BlockPos(approxCenter.getX(), y, approxCenter.getZ());
            if (chunk.getBlockState(p).is(ModBlocks.DIVINE_ALTAR.get())) {
                return p;
            }
        }
        return new BlockPos(approxCenter.getX(), top, approxCenter.getZ());
    }

    public static GreekGod godAt(ServerLevel level, BlockPos altar) {
        var state = level.getBlockState(altar);
        if (state.is(ModBlocks.DIVINE_ALTAR.get())) {
            return com.pablo.tenseicraft.blocks.DivineAltarBlock.godOf(state);
        }
        return DivineShrineStructure.godForChunk(level.getSeed(), altar.getX() >> 4, altar.getZ() >> 4);
    }

    // ------------------------------------------------------------------ Altar

    public static void onAltarUse(ServerPlayer player, BlockPos pos, GreekGod shrineGod) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null) return;
        ServerLevel level = player.serverLevel();

        // Cap. 3: el dios patrón espera esta oración
        if (com.pablo.tenseicraft.story.Chapter3Story.onPray(player)) return;

        // 1. Ofrenda pendiente
        if (data.hasDivineOffering()) {
            DivineErrandManager.tryDeliverOffering(player, data, shrineGod, pos);
            return;
        }

        GreekGod patron = data.getPatronGod();

        // 2. Recuperar la Reliquia perdida en el santuario del propio dios
        if (data.hasDivineRelic() && patron == shrineGod && !hasRelic(player, patron)) {
            ItemStack relic = ModItems.relicFor(patron);
            if (!player.getInventory().add(relic)) {
                player.drop(relic, false);
            }
            player.sendSystemMessage(patron.getChatPrefix().append(
                    Component.translatable("tenseicraft.shrine.relic_restored").withStyle(ChatFormatting.GOLD)));
            level.playSound(null, pos, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
            return;
        }

        // 3. Rezo diario
        long day = level.getDayTime() / 24000L;
        if (data.getDivinePrayerDay() == day) {
            player.displayClientMessage(Component.translatable("tenseicraft.shrine.already_prayed")
                    .withStyle(ChatFormatting.GRAY), true);
            return;
        }
        data.setDivinePrayerDay(day);
        com.pablo.tenseicraft.quests.AdventurerPath.count(player, "shrine_prayers");

        DivinePantheon.Relation rel = (data.hasDivineBlessingUnlocked() && patron != null)
                ? DivinePantheon.relation(patron, shrineGod) : DivinePantheon.Relation.NEUTRAL;

        level.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5, 40, 0.5, 1.0, 0.5, 0.05);
        switch (rel) {
            case SELF -> {
                int prev = data.getDivineAffinity();
                int next = data.addDivineAffinity(3);
                applyShrineBoon(player, shrineGod, 12000);
                player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 1));
                player.sendSystemMessage(shrineGod.getChatPrefix().append(
                        Component.translatable("tenseicraft.shrine.pray.self", player.getDisplayName(), prev, next,
                                PlayerRpgData.MAX_DIVINE_AFFINITY).withStyle(ChatFormatting.GOLD)));
                DivineHeraldManager.notifyAffinityMilestones(player, shrineGod, prev, next);
                level.playSound(null, pos, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 1.0F, 1.2F);
            }
            case ALLY -> {
                int prev = data.getDivineAffinity();
                int next = data.addDivineAffinity(1);
                applyShrineBoon(player, shrineGod, 6000);
                player.sendSystemMessage(shrineGod.getChatPrefix().append(
                        Component.translatable("tenseicraft.shrine.pray.ally", patron.getDisplayNameComponent())
                                .withStyle(ChatFormatting.YELLOW)));
                DivineHeraldManager.notifyAffinityMilestones(player, patron, prev, next);
                level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.0F, 1.2F);
            }
            case RIVAL -> {
                player.sendSystemMessage(shrineGod.getChatPrefix().append(
                        Component.translatable("tenseicraft.shrine.pray.rival", patron.getDisplayNameComponent())
                                .withStyle(ChatFormatting.RED)));
                level.playSound(null, pos, SoundEvents.WITHER_AMBIENT, SoundSource.BLOCKS, 0.6F, 1.2F);
                if (player.getRandom().nextFloat() < 0.6F) {
                    DivineRivalryManager.challenge(player, shrineGod, true);
                }
            }
            case NEUTRAL -> {
                applyShrineBoon(player, shrineGod, 6000);
                player.sendSystemMessage(shrineGod.getChatPrefix().append(
                        Component.translatable("tenseicraft.shrine.pray.neutral").withStyle(ChatFormatting.YELLOW)));
                level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.0F, 1.0F);
            }
        }
        ModAttributesHandler.updatePlayerAttributes(player);
        ModNetworking.syncToPlayer(player);
    }

    /** Bendición temporal propia del dios del santuario. */
    public static void applyShrineBoon(ServerPlayer p, GreekGod god, int ticks) {
        switch (god) {
            case ZEUS -> {
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, ticks, 0));
                p.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, ticks, 0));
            }
            case HADES -> {
                p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, ticks, 0));
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, ticks / 4, 0));
            }
            case POSEIDON -> {
                p.addEffect(new MobEffectInstance(MobEffects.CONDUIT_POWER, ticks, 0));
                p.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, ticks / 4, 0));
            }
            case ARES -> p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, ticks / 2, 0));
            case ATHENA -> {
                p.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, ticks, 1));
                p.addEffect(new MobEffectInstance(MobEffects.LUCK, ticks, 0));
            }
            case APOLLO -> {
                p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, ticks, 0));
                p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 400, 0));
            }
            case ARTEMIS -> {
                p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, ticks, 0));
                p.addEffect(new MobEffectInstance(MobEffects.JUMP, ticks, 0));
            }
            case HERMES -> p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, ticks, 1));
            case HEPHAESTUS -> {
                p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, ticks, 0));
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, ticks / 4, 0));
            }
            case APHRODITE -> p.addEffect(new MobEffectInstance(MobEffects.HEALTH_BOOST, ticks, 1));
            case DIONYSUS -> {
                p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, ticks / 2, 1));
                p.addEffect(new MobEffectInstance(MobEffects.SATURATION, 20, 0));
            }
            case DEMETER -> {
                p.addEffect(new MobEffectInstance(MobEffects.SATURATION, 60, 0));
                p.addEffect(new MobEffectInstance(MobEffects.HEALTH_BOOST, ticks, 0));
            }
        }
    }

    // ------------------------------------------------------------------ Descubrimiento

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 40 != 0) return;
        if (!player.level().dimension().equals(Level.OVERWORLD)) return;
        ServerLevel level = player.serverLevel();
        StructureStart start = level.structureManager().getStructureWithPieceAt(player.blockPosition(),
                DivineShrineStructure.SHRINES_TAG);
        if (start == null || !start.isValid()) return;

        long key = start.getChunkPos().toLong();
        ListTag seen = player.getPersistentData().getList(KEY_SEEN, Tag.TAG_LONG);
        for (Tag t : seen) {
            if (t instanceof LongTag lt && lt.getAsLong() == key) return;
        }
        seen.add(LongTag.valueOf(key));
        while (seen.size() > 128) seen.remove(0);
        player.getPersistentData().put(KEY_SEEN, seen);

        BlockPos center = new BlockPos(start.getChunkPos().getMiddleBlockX(), player.getBlockY(), start.getChunkPos().getMiddleBlockZ());
        GreekGod god = DivineShrineStructure.godForChunk(level.getSeed(), start.getChunkPos().x, start.getChunkPos().z);

        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        GreekGod patron = data != null && data.hasDivineBlessingUnlocked() ? data.getPatronGod() : null;
        DivinePantheon.Relation rel = patron == null ? DivinePantheon.Relation.NEUTRAL : DivinePantheon.relation(patron, god);
        MutableComponent relComp = Component.translatable("tenseicraft.shrine.relation." + rel.name().toLowerCase(java.util.Locale.ROOT));

        player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 60, 20));
        player.connection.send(new ClientboundSetTitleTextPacket(Component.translatable("tenseicraft.shrine.discovered.title",
                god.getDisplayNameComponent()).withStyle(god.getColor(), ChatFormatting.BOLD)));
        player.connection.send(new ClientboundSetSubtitleTextPacket(relComp.copy().withStyle(ChatFormatting.GRAY)));
        player.sendSystemMessage(Component.translatable("tenseicraft.shrine.discovered.chat", god.getBadge(), relComp,
                center.getX(), center.getZ()));
        level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.AMBIENT, 1.0F, 0.8F);
    }

    // ------------------------------------------------------------------ Reliquia ligada al alma

    public static boolean hasRelic(ServerPlayer player, GreekGod god) {
        for (ItemStack st : player.getInventory().items) {
            if (st.getItem() instanceof DivineRelicItem r && r.getGod() == god) return true;
        }
        for (ItemStack st : player.getInventory().offhand) {
            if (st.getItem() instanceof DivineRelicItem r && r.getGod() == god) return true;
        }
        return false;
    }

    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        List<ItemStack> kept = new ArrayList<>();
        event.getDrops().removeIf(ie -> {
            if (ie.getItem().getItem() instanceof DivineRelicItem) {
                kept.add(ie.getItem().copy());
                return true;
            }
            return false;
        });
        if (!kept.isEmpty()) {
            KEPT_RELICS.computeIfAbsent(player.getUUID(), k -> new ArrayList<>()).addAll(kept);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        List<ItemStack> kept = KEPT_RELICS.remove(player.getUUID());
        if (kept == null) return;
        for (ItemStack st : kept) {
            if (!player.getInventory().add(st)) {
                ItemEntity ie = player.drop(st, false);
                if (ie != null) ie.setNoPickUpDelay();
            }
        }
        player.sendSystemMessage(Component.translatable("tenseicraft.relic.returned_on_respawn").withStyle(ChatFormatting.LIGHT_PURPLE));
    }
}
