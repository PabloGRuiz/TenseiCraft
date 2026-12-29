package com.pablo.tenseicraft.quests;

import com.pablo.tenseicraft.data.ExtraElement;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.economy.TencEconomyHelper;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.entities.ShadowFrogBossEntity;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import com.pablo.tenseicraft.world.city.CapitalCityManager;
import com.pablo.tenseicraft.world.city.CapitalCityPieces;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Cadena de encargos de la Ranita Errante (Ciudad Vega):
 * <ol>
 *     <li>{@code shadow_frog_dust_1}: 6 Polvo del Vacío</li>
 *     <li>{@code shadow_frog_dust_2}: 14 Polvo del Vacío</li>
 *     <li>{@code shadow_frog_dust_3}: 24 Polvo del Vacío</li>
 *     <li>{@code shadow_frog_trial}: vencer a la Rana Sombría en un claro fuera de la ciudad</li>
 * </ol>
 * Al volver tras la victoria se desbloquea el Elemento Extra Sombra y la Magia de Invocación Sombría.
 * Todo pasa por {@link #onInteract}: un clic acepta, entrega o recuerda lo pendiente.
 */
public final class ShadowFrogQuests {

    public static final String Q_DUST_1 = "shadow_frog_dust_1";
    public static final String Q_DUST_2 = "shadow_frog_dust_2";
    public static final String Q_DUST_3 = "shadow_frog_dust_3";
    public static final String Q_TRIAL = "shadow_frog_trial";
    public static final List<String> CHAIN = List.of(Q_DUST_1, Q_DUST_2, Q_DUST_3, Q_TRIAL);

    /** Tencs por encargo de polvo (además de la experiencia de la misión). */
    private static final long[] DUST_TENCS = {40L, 90L, 160L};

    /** El jefe aparece cuando el retador llega a esta distancia del claro. */
    public static final double ARENA_TRIGGER_RANGE = 40.0D;

    private ShadowFrogQuests() {}

    public static boolean isFrogQuest(@Nullable String questId) {
        return questId != null && questId.startsWith("shadow_frog_");
    }

    /** Índice del capítulo en curso (0-3) o 4 si la cadena está terminada. */
    public static int chapterIndex(@Nullable PlayerQuestData q) {
        if (q == null) return 0;
        for (int i = 0; i < CHAIN.size(); i++) {
            if (!q.isQuestClaimed(CHAIN.get(i))) return i;
        }
        return CHAIN.size();
    }

    @Nullable
    public static String currentQuestId(@Nullable PlayerQuestData q) {
        int i = chapterIndex(q);
        return i < CHAIN.size() ? CHAIN.get(i) : null;
    }

    /** ¿El encargo actual está cumplido? Usa el progreso guardado (el polvo se refleja desde el inventario). */
    public static boolean isCurrentReady(@Nullable PlayerQuestData q) {
        String id = currentQuestId(q);
        if (id == null || !q.isQuestActive(id)) return false;
        Quest quest = QuestRegistry.getQuest(id);
        return quest != null && q.getProgress(id) >= quest.targetCount();
    }

    /** ¿Hay un encargo nuevo por aceptar? */
    public static boolean isNextAvailable(@Nullable PlayerQuestData q) {
        String id = currentQuestId(q);
        return id != null && q != null && !q.isQuestActive(id);
    }

    // =====================================================================
    // Diálogo
    // =====================================================================

    private static void say(ServerPlayer p, String key, Object... args) {
        p.sendSystemMessage(Component.translatable("tenseicraft.shadow_frog.say",
                Component.translatable(key, args).withStyle(ChatFormatting.WHITE)).withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    public static void onInteract(ServerPlayer p, LivingEntity frog) {
        PlayerQuestData q = p.getData(ModAttachments.PLAYER_QUEST_DATA);
        PlayerRpgData d = p.getData(ModAttachments.PLAYER_RPG_DATA);
        if (q == null || d == null) return;
        p.serverLevel().playSound(null, frog.getX(), frog.getY(), frog.getZ(), SoundEvents.FROG_AMBIENT, SoundSource.NEUTRAL, 1.0F, 1.4F);

        int idx = chapterIndex(q);
        if (idx >= CHAIN.size()) {
            // Partidas con la cadena hecha pero sin el elemento (por ejemplo, tras un error): se concede ahora
            if (!d.hasExtraElement(ExtraElement.SHADOW)) grantShadow(p, d);
            else say(p, "tenseicraft.shadow_frog.idle." + p.getRandom().nextInt(3));
            return;
        }
        String id = CHAIN.get(idx);
        Quest quest = QuestRegistry.getQuest(id);
        if (quest == null) return;

        if (!q.isQuestActive(id)) {
            // Ofrecer y aceptar el siguiente encargo
            if (q.acceptQuest(id)) {
                say(p, "tenseicraft.shadow_frog.offer." + idx);
                if (Q_TRIAL.equals(id)) {
                    prepareTrial(p, q);
                } else {
                    p.displayClientMessage(Component.translatable("tenseicraft.shadow_frog.accepted",
                            quest.getTitle()).withStyle(ChatFormatting.LIGHT_PURPLE), true);
                }
                syncDustProgress(p, q);
                ModNetworking.syncQuestsToPlayer(p);
            }
            return;
        }

        if (Q_TRIAL.equals(id)) {
            if (q.getProgress(id) >= quest.targetCount()) {
                completeChapter(p, q, d, id, quest, idx);
                grantShadow(p, d);
            } else {
                BlockPos arena = q.getQuestTargetPos(id);
                if (arena == null) prepareTrial(p, q);
                else say(p, "tenseicraft.shadow_frog.trial_reminder", arena.getX(), arena.getZ());
            }
            return;
        }

        // Encargos de polvo
        int have = p.getInventory().countItem(ModItems.VOID_DUST.get());
        if (have >= quest.targetCount()) {
            consumeDust(p, quest.targetCount());
            completeChapter(p, q, d, id, quest, idx);
            say(p, "tenseicraft.shadow_frog.thanks." + idx);
        } else {
            say(p, "tenseicraft.shadow_frog.missing", quest.targetCount() - have);
        }
    }

    private static void consumeDust(ServerPlayer p, int amount) {
        int remaining = amount;
        for (int i = 0; i < p.getInventory().getContainerSize() && remaining > 0; i++) {
            ItemStack st = p.getInventory().getItem(i);
            if (!st.isEmpty() && st.is(ModItems.VOID_DUST.get())) {
                int take = Math.min(remaining, st.getCount());
                st.shrink(take);
                remaining -= take;
            }
        }
    }

    private static void completeChapter(ServerPlayer p, PlayerQuestData q, PlayerRpgData d, String id, Quest quest, int idx) {
        q.failQuest(id); // quita activa, marcador y fijado
        q.markClaimed(id);
        if (quest.rewardXp() > 0) {
            p.giveExperiencePoints(quest.rewardXp());
            if (d.hasDivineBlessingUnlocked()) d.addRpgXp(p, Math.max(40, quest.rewardXp() / 3));
        }
        if (idx < DUST_TENCS.length) {
            TencEconomyHelper.deposit(p, DUST_TENCS[idx]);
            p.sendSystemMessage(Component.translatable("tenseicraft.quest.claimed.tencs",
                    com.pablo.tenseicraft.items.WantedPosterItem.formatTencs(DUST_TENCS[idx])));
        }
        ModNetworking.sendQuestToast(p, quest.titleKey(), "", true);
        p.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.33F, 1.2F);
        ModNetworking.syncQuestsToPlayer(p);
        ModNetworking.syncToPlayer(p);
    }

    /** Concede el Elemento Extra Sombra y, si el jugador no eligió otro grimorio, el Grimorio Estelar de la Rana. */
    public static void grantShadow(ServerPlayer p, PlayerRpgData d) {
        if (com.pablo.tenseicraft.magic.SpecialGrimoireHelper.isBlockedFrom(p, d,
                com.pablo.tenseicraft.magic.SpecialGrimoireHelper.PATH_FROG)) {
            say(p, "tenseicraft.shadow_frog.grimoire_blocked");
            return;
        }
        if (!d.unlockExtraElement(ExtraElement.SHADOW)) return;
        com.pablo.tenseicraft.magic.SpecialGrimoireHelper.setChosenPath(p,
                com.pablo.tenseicraft.magic.SpecialGrimoireHelper.PATH_FROG);
        ItemStack frogGrimoire = com.pablo.tenseicraft.magic.SpecialGrimoireHelper.buildFrogGrimoire(p);
        if (!p.getInventory().add(frogGrimoire)) {
            p.drop(frogGrimoire, false);
        }
        say(p, "tenseicraft.shadow_frog.reward");
        com.pablo.tenseicraft.skills.WorldVoice.announce(p, "habilidad_desbloqueada",
                Component.translatable("tenseicraft.voz.extra_element_shadow"));
        p.serverLevel().sendParticles(ParticleTypes.SQUID_INK, p.getX(), p.getY() + 1.0D, p.getZ(), 40, 0.6D, 0.8D, 0.6D, 0.05D);
        p.serverLevel().sendParticles(ParticleTypes.REVERSE_PORTAL, p.getX(), p.getY() + 1.0D, p.getZ(), 40, 0.6D, 0.8D, 0.6D, 0.1D);
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.0F, 0.6F);
        ModNetworking.syncToPlayer(p);
        com.pablo.tenseicraft.skills.SendaSpells.scheduleWheelRefresh(p, 5);
    }

    // =====================================================================
    // Reto final: el claro y la aparición de la Rana Sombría
    // =====================================================================

    /** Elige un claro despejado justo fuera de la ciudad, lo marca en el mapa y se lo dice al jugador. */
    private static void prepareTrial(ServerPlayer p, PlayerQuestData q) {
        ServerLevel overworld = p.server.overworld();
        BlockPos arena = findArena(overworld, p);
        if (arena == null) arena = p.blockPosition();
        q.setQuestTargetPos(Q_TRIAL, arena);
        q.setPinnedQuestId(Q_TRIAL);
        say(p, "tenseicraft.shadow_frog.trial_location", arena.getX(), arena.getZ());
        ModNetworking.syncQuestsToPlayer(p);
    }

    @Nullable
    private static BlockPos findArena(ServerLevel level, ServerPlayer p) {
        BlockPos center = CapitalCityManager.resolveVegaCenter(level);
        double base = Math.atan2(p.getZ() - center.getZ(), p.getX() - center.getX());
        for (int attempt = 0; attempt < 48; attempt++) {
            double a = base + (attempt % 2 == 0 ? 1 : -1) * (attempt / 2) * 0.26D;
            double dist = CapitalCityPieces.CITY_HALF_EXTENT + 24.0D + (attempt % 3) * 10.0D;
            int x = center.getX() + (int) Math.round(Math.cos(a) * dist);
            int z = center.getZ() + (int) Math.round(Math.sin(a) * dist);
            if (!level.hasChunk(x >> 4, z >> 4)) continue;
            BlockPos pos = flatClearing(level, x, z);
            if (pos != null) return pos;
        }
        return null;
    }

    /** Suelo firme, seco y sin obstáculos en 7x7 y a 4 de altura, con desnivel máximo de 2. */
    @Nullable
    private static BlockPos flatClearing(ServerLevel level, int cx, int cz) {
        int cy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx, cz);
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx + dx, cz + dz);
                if (Math.abs(y - cy) > 2) return null;
                BlockPos ground = new BlockPos(cx + dx, y - 1, cz + dz);
                BlockState gs = level.getBlockState(ground);
                if (!gs.getFluidState().isEmpty() || !gs.isFaceSturdy(level, ground, Direction.UP)) return null;
                for (int h = 0; h < 4; h++) {
                    BlockPos air = ground.above(1 + h);
                    if (!level.getBlockState(air).getCollisionShape(level, air).isEmpty()) return null;
                }
            }
        }
        return new BlockPos(cx, cy, cz);
    }

    /**
     * Llamado periódicamente por los eventos: si el jugador tiene el reto activo y llega al claro, la Ranita
     * proyecta allí su sombra gigante (una sola por jugador).
     */
    public static void tickTrial(ServerPlayer p, PlayerQuestData q) {
        if (!q.isQuestActive(Q_TRIAL) || q.getProgress(Q_TRIAL) >= 1) return;
        BlockPos arena = q.getQuestTargetPos(Q_TRIAL);
        if (arena == null || p.level() != p.server.overworld()) return;
        if (p.distanceToSqr(arena.getX() + 0.5D, arena.getY(), arena.getZ() + 0.5D) > ARENA_TRIGGER_RANGE * ARENA_TRIGGER_RANGE) return;
        ServerLevel level = p.serverLevel();
        boolean exists = !level.getEntitiesOfClass(ShadowFrogBossEntity.class,
                new net.minecraft.world.phys.AABB(arena).inflate(96.0D),
                b -> b.isAlive() && p.getUUID().equals(b.getChallengerUuid())).isEmpty();
        if (exists) return;

        ShadowFrogBossEntity boss = ModEntities.SHADOW_FROG_BOSS.get().create(level);
        if (boss == null) return;
        boss.moveTo(arena.getX() + 0.5D, arena.getY(), arena.getZ() + 0.5D, level.getRandom().nextFloat() * 360.0F, 0.0F);
        boss.configureForChallenger(p, arena);
        if (!level.addFreshEntity(boss)) return;
        SpawnVfx3dPayload.sendPillar(level, boss.getX(), boss.getY(), boss.getZ(), 0x7A33D6, 3.0F, 40);
        level.sendParticles(ParticleTypes.SQUID_INK, boss.getX(), boss.getY() + 1.0D, boss.getZ(), 80, 1.5D, 1.0D, 1.5D, 0.06D);
        level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.WARDEN_EMERGE, SoundSource.HOSTILE, 1.4F, 1.3F);
        p.sendSystemMessage(Component.translatable("tenseicraft.boss.shadow_frog.intro").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD));
    }

    /**
     * Refleja en el progreso del encargo de polvo cuánto lleva el jugador en el inventario, para que el diario,
     * el mapa y el marcador de la ranita sepan si ya puede entregar (también en el cliente).
     */
    public static void syncDustProgress(ServerPlayer p, PlayerQuestData q) {
        String id = currentQuestId(q);
        if (id == null || Q_TRIAL.equals(id) || !q.isQuestActive(id)) return;
        Quest quest = QuestRegistry.getQuest(id);
        if (quest == null) return;
        int have = Math.min(quest.targetCount(), p.getInventory().countItem(ModItems.VOID_DUST.get()));
        if (have != q.getProgress(id)) {
            q.setProgress(id, have);
            ModNetworking.syncQuestsToPlayer(p);
        }
    }

    /** Versión para el cliente (marcadores): con el inventario local si se tiene al jugador. */
    public static boolean isCurrentReady(@Nullable Player player, @Nullable PlayerQuestData q) {
        if (player == null) return isCurrentReady(q);
        String id = currentQuestId(q);
        if (id == null || !q.isQuestActive(id)) return false;
        Quest quest = QuestRegistry.getQuest(id);
        if (quest == null) return false;
        if (Q_TRIAL.equals(id)) return q.getProgress(id) >= quest.targetCount();
        return player.getInventory().countItem(ModItems.VOID_DUST.get()) >= quest.targetCount();
    }
}
