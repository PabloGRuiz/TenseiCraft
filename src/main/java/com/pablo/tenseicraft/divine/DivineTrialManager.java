package com.pablo.tenseicraft.divine;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.GreekGod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.economy.TencEconomyHelper;
import com.pablo.tenseicraft.events.ModAttributesHandler;
import com.pablo.tenseicraft.guild.GuildScaling;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.world.dimension.ModDimensions;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Pruebas Divinas en el Plano Astral. Cada dios tiene la suya (como la de Ares en la Ascensión):
 * - Etapa 1 (300 de Afinidad): Prueba de la Reliquia -> Reliquia del dios.
 * - Etapa 2 (500 de Afinidad): Prueba del Avatar -> Avatar del dios (bendición máxima).
 * Objetivos: ELIMINAR oleadas, SOBREVIVIR a la tormenta, RECOGER plumas (Hermes) o DEFENDER el brote (Deméter),
 * con peligros telegrafiados del dios y un campeón mitológico al final. Nadie muere: si caes, la prueba falla.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class DivineTrialManager {

    private DivineTrialManager() {}

    public static final String TAG_TRIAL = "TenseiDivineTrialMob";
    private static final int BASE_X = 4096;
    private static final int BASE_Z = 4096;
    private static final int SPACING = 128;
    private static final int FLOOR_Y = 80;
    private static final int R = 16;
    private static final int MAX_SLOTS = 16;
    private static final int TIME_LIMIT = 7 * 60 * 20;

    private enum Objective { ELIMINATE, SURVIVE, COLLECT, DEFEND }

    private record Def(Objective obj, @Nullable DivinePowers.Hazard hazard, int hazardEvery,
                       List<EntityType<? extends Mob>> pool, @Nullable EntityType<? extends Mob> champion,
                       ItemStack champWeapon, String champKey, double champScale) {}

    private static Def def(GreekGod god) {
        return switch (god) {
            case ZEUS -> new Def(Objective.SURVIVE, DivinePowers.Hazard.LIGHTNING, 30,
                    List.of(EntityType.BREEZE, EntityType.SKELETON), EntityType.SKELETON, new ItemStack(Items.BOW), "typhon", 1.4);
            case HADES -> new Def(Objective.ELIMINATE, DivinePowers.Hazard.SOULFIRE, 70,
                    List.of(EntityType.SKELETON, EntityType.ZOMBIE), EntityType.WITHER_SKELETON, new ItemStack(Items.NETHERITE_SWORD), "thanatos", 1.35);
            case POSEIDON -> new Def(Objective.SURVIVE, DivinePowers.Hazard.TIDE, 45,
                    List.of(EntityType.DROWNED), EntityType.DROWNED, new ItemStack(Items.TRIDENT), "ceto", 1.5);
            case ARES -> new Def(Objective.ELIMINATE, null, 0,
                    List.of(EntityType.VINDICATOR, EntityType.ZOMBIE), EntityType.VINDICATOR, new ItemStack(Items.NETHERITE_AXE), "phobos", 1.3);
            case ATHENA -> new Def(Objective.ELIMINATE, null, 0,
                    List.of(EntityType.SPIDER, EntityType.CAVE_SPIDER), EntityType.SPIDER, ItemStack.EMPTY, "arachne", 1.8);
            case APOLLO -> new Def(Objective.ELIMINATE, DivinePowers.Hazard.SUNFLARE, 70,
                    List.of(EntityType.BLAZE, EntityType.SKELETON), EntityType.BLAZE, ItemStack.EMPTY, "phaethon", 1.6);
            case ARTEMIS -> new Def(Objective.ELIMINATE, null, 0,
                    List.of(EntityType.WOLF, EntityType.STRAY), EntityType.RAVAGER, ItemStack.EMPTY, "calydon", 1.0);
            case HERMES -> new Def(Objective.COLLECT, null, 0,
                    List.of(EntityType.VEX, EntityType.SILVERFISH), null, ItemStack.EMPTY, "", 1.0);
            case HEPHAESTUS -> new Def(Objective.ELIMINATE, DivinePowers.Hazard.LAVA, 60,
                    List.of(EntityType.MAGMA_CUBE, EntityType.ZOMBIE), EntityType.IRON_GOLEM, ItemStack.EMPTY, "talos", 1.3);
            case APHRODITE -> new Def(Objective.ELIMINATE, DivinePowers.Hazard.CHARM, 80,
                    List.of(EntityType.PILLAGER, EntityType.WITCH), EntityType.EVOKER, ItemStack.EMPTY, "eris", 1.2);
            case DIONYSUS -> new Def(Objective.ELIMINATE, DivinePowers.Hazard.WINE, 70,
                    List.of(EntityType.PIGLIN, EntityType.PIGLIN_BRUTE), EntityType.PIGLIN_BRUTE, new ItemStack(Items.GOLDEN_AXE), "lycurgus", 1.3);
            case DEMETER -> new Def(Objective.DEFEND, DivinePowers.Hazard.VINES, 90,
                    List.of(EntityType.SILVERFISH, EntityType.ENDERMITE, EntityType.ZOMBIE), EntityType.HUSK, new ItemStack(Items.IRON_HOE), "erysichthon", 1.5);
        };
    }

    private enum Phase { COUNTDOWN, MAIN, BREAK, CHAMPION, VICTORY, FAILED }

    private static final class Trial {
        final UUID playerId;
        final GreekGod god;
        final int stage;
        final int slot;
        final Def def;
        final DivineErrandManager.ReturnPoint ret;
        final ServerBossEvent bar;
        final Set<UUID> mobs = new HashSet<>();
        final List<Vec3> orbs = new ArrayList<>();
        Phase phase = Phase.COUNTDOWN;
        int phaseTicks = 70;
        int totalTicks = 0;
        int mainTicks = 0;
        int wave = -1;
        int collected = 0;
        int orbTotal = 0;
        float integrity = 100.0F;
        UUID champion;
        boolean secondWind = false;
        /** El dios está hablando en el diálogo astral: la prueba no avanza hasta que el jugador termine de leer. */
        boolean awaitingDialogue = false;

        Trial(UUID playerId, GreekGod god, int stage, int slot, Def def, DivineErrandManager.ReturnPoint ret, ServerBossEvent bar) {
            this.playerId = playerId;
            this.god = god;
            this.stage = stage;
            this.slot = slot;
            this.def = def;
            this.ret = ret;
            this.bar = bar;
        }
    }

    private static final Map<UUID, Trial> TRIALS = new HashMap<>();

    public static boolean isInTrial(UUID id) {
        return TRIALS.containsKey(id);
    }

    private static BlockPos center(int slot) {
        return new BlockPos(BASE_X + slot * SPACING, FLOOR_Y, BASE_Z);
    }

    // ------------------------------------------------------------------ Inicio

    public static boolean start(ServerPlayer player, GreekGod god, int stage, DivineErrandManager.ReturnPoint ret) {
        MinecraftServer server = player.getServer();
        if (server == null || TRIALS.containsKey(player.getUUID())) return false;
        ServerLevel astral = server.getLevel(ModDimensions.ASTRAL_LEVEL);
        if (astral == null) return false;

        int slot = -1;
        Set<Integer> used = new HashSet<>();
        for (Trial t : TRIALS.values()) used.add(t.slot);
        for (int i = 0; i < MAX_SLOTS; i++) {
            if (!used.contains(i)) {
                slot = i;
                break;
            }
        }
        if (slot < 0) return false;

        Def def = def(god);
        BlockPos c = center(slot);
        buildArena(astral, c, god, def);

        ServerBossEvent bar = new ServerBossEvent(Component.translatable("tenseicraft.divine.trial.bar_intro", god.getDisplayNameComponent()),
                bossColor(god), BossEvent.BossBarOverlay.PROGRESS);
        bar.addPlayer(player);
        Trial t = new Trial(player.getUUID(), god, stage, slot, def, ret, bar);
        TRIALS.put(player.getUUID(), t);

        player.teleportTo(astral, c.getX() + 0.5, FLOOR_Y + 1.05, c.getZ() + 10.5, Set.of(), 180.0F, 0.0F);
        player.resetFallDistance();
        player.setHealth(player.getMaxHealth());
        player.getFoodData().eat(20, 1.0F);
        player.clearFire();

        String trialKey = "tenseicraft.divine.trial." + god.getId();
        sendTitle(player, Component.translatable(stage == 2 ? "tenseicraft.divine.trial.avatar_title" : "tenseicraft.divine.trial.relic_title")
                        .withStyle(god.getColor(), ChatFormatting.BOLD),
                Component.translatable(trialKey + ".name").withStyle(ChatFormatting.GRAY), 10, 60, 15);
        // El dios presenta la prueba en el diálogo astral; la cuenta atrás espera a que termines de leer
        Component goal = Component.translatable("tenseicraft.divine.trial.goal." + def.obj().name().toLowerCase(java.util.Locale.ROOT))
                .withStyle(ChatFormatting.YELLOW);
        t.awaitingDialogue = true;
        AstralDialogue.open(player, god, List.of(
                Component.translatable(trialKey + ".intro").withStyle(ChatFormatting.GOLD),
                Component.empty().append(goal).append("\n\n")
                        .append(Component.translatable("tenseicraft.divine.trial.safe").withStyle(ChatFormatting.GRAY))
        ), p -> {
            t.awaitingDialogue = false;
            // Resumen breve para consultar durante el combate
            p.sendSystemMessage(goal);
        });
        astral.playSound(null, c, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0F, 0.7F);
        return true;
    }

    private static BossEvent.BossBarColor bossColor(GreekGod god) {
        return switch (god) {
            case ZEUS, APOLLO -> BossEvent.BossBarColor.YELLOW;
            case POSEIDON -> BossEvent.BossBarColor.BLUE;
            case ARES, HEPHAESTUS -> BossEvent.BossBarColor.RED;
            case ARTEMIS, DEMETER -> BossEvent.BossBarColor.GREEN;
            case APHRODITE -> BossEvent.BossBarColor.PINK;
            case HADES, DIONYSUS -> BossEvent.BossBarColor.PURPLE;
            default -> BossEvent.BossBarColor.WHITE;
        };
    }

    /** La misma arena astral del dios, sin objetivo propio (la usa la prueba de la Forma Super). */
    public static void buildPlainArena(ServerLevel level, BlockPos c, GreekGod god) {
        buildArena(level, c, god, null);
    }

    private static void buildArena(ServerLevel level, BlockPos c, GreekGod god, @Nullable Def def) {
        DivinePantheon.Palette pal = DivinePantheon.palette(god);
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState barrier = Blocks.BARRIER.defaultBlockState();
        BlockState light = Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15);
        int y = c.getY();
        for (int dx = -R - 3; dx <= R + 3; dx++) {
            for (int dz = -R - 3; dz <= R + 3; dz++) {
                double r = Math.sqrt(dx * dx + dz * dz);
                int x = c.getX() + dx;
                int z = c.getZ() + dz;
                if (r > R + 2.5) continue;
                level.setBlock(new BlockPos(x, y + 18, z), barrier, 2);
                if (r <= R + 0.5) {
                    BlockState floor = (r <= 1.5 || r > R - 0.5) ? pal.rim()
                            : (((int) Math.floor(r) % 2 == 0) ? pal.floor() : pal.floorAlt());
                    level.setBlock(new BlockPos(x, y, z), floor, 2);
                    for (int yy = y + 1; yy <= y + 17; yy++) {
                        level.setBlock(new BlockPos(x, yy, z), air, 2);
                    }
                    if (Math.floorMod(dx, 6) == 0 && Math.floorMod(dz, 6) == 0) {
                        level.setBlock(new BlockPos(x, y + 6, z), light, 2);
                    }
                } else {
                    level.setBlock(new BlockPos(x, y, z), pal.rim(), 2);
                    for (int yy = y + 1; yy <= y + 3; yy++) {
                        level.setBlock(new BlockPos(x, yy, z), pal.pillar(), 2);
                    }
                    for (int yy = y + 4; yy <= y + 17; yy++) {
                        level.setBlock(new BlockPos(x, yy, z), barrier, 2);
                    }
                }
            }
        }
        for (int i = 0; i < 6; i++) {
            double a = Math.PI * 2 * i / 6.0 + Math.PI / 6;
            int x = c.getX() + (int) Math.round(Math.cos(a) * 13);
            int z = c.getZ() + (int) Math.round(Math.sin(a) * 13);
            for (int yy = y + 1; yy <= y + 4; yy++) level.setBlock(new BlockPos(x, yy, z), pal.pillar(), 2);
            level.setBlock(new BlockPos(x, y + 5, z), pal.cap(), 2);
            level.setBlock(new BlockPos(x, y + 6, z), pal.light(), 2);
        }
        if (def != null && def.obj() == Objective.DEFEND) {
            level.setBlock(c.above(), Blocks.MOSS_BLOCK.defaultBlockState(), 2);
            level.setBlock(c.above(2), Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true), 2);
        }
    }

    // ------------------------------------------------------------------ Bucle

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (TRIALS.isEmpty()) return;
        MinecraftServer server = event.getServer();
        ServerLevel astral = server.getLevel(ModDimensions.ASTRAL_LEVEL);
        for (Trial t : new ArrayList<>(TRIALS.values())) {
            ServerPlayer player = server.getPlayerList().getPlayer(t.playerId);
            if (astral == null || player == null) {
                finish(server, t, false);
                continue;
            }
            tick(server, astral, player, t);
        }
    }

    private static void tick(MinecraftServer server, ServerLevel astral, ServerPlayer player, Trial t) {
        if (t.awaitingDialogue) return;
        t.totalTicks++;
        BlockPos c = center(t.slot);
        boolean ending = t.phase == Phase.VICTORY || t.phase == Phase.FAILED;

        if (!ending) {
            boolean inside = player.level() == astral
                    && player.distanceToSqr(Vec3.atCenterOf(c)) < 24.0 * 24.0
                    && player.getY() > FLOOR_Y - 4;
            if (!inside) {
                fail(player, astral, t, "tenseicraft.divine.trial.fail.left");
                return;
            }
            if (t.totalTicks > TIME_LIMIT) {
                fail(player, astral, t, "tenseicraft.divine.trial.fail.timeout");
                return;
            }
        }

        switch (t.phase) {
            case COUNTDOWN -> {
                t.phaseTicks--;
                if (t.phaseTicks == 60 || t.phaseTicks == 40 || t.phaseTicks == 20) {
                    sendTitle(player, Component.literal(String.valueOf(t.phaseTicks / 20)).withStyle(t.god.getColor(), ChatFormatting.BOLD),
                            Component.empty(), 0, 18, 2);
                    player.playNotifySound(SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
                }
                if (t.phaseTicks <= 0) beginMain(player, astral, t);
            }
            case MAIN -> tickMain(player, astral, t);
            case BREAK -> {
                if (--t.phaseTicks <= 0) {
                    t.phase = Phase.MAIN;
                    nextWave(player, astral, t);
                }
            }
            case CHAMPION -> tickChampion(player, astral, t);
            case VICTORY, FAILED -> {
                t.phaseTicks--;
                if (t.phaseTicks % 20 == 0 && t.phaseTicks > 0) {
                    player.displayClientMessage(Component.translatable("tenseicraft.herald.errand.returning_countdown", t.phaseTicks / 20), true);
                }
                if (t.phaseTicks <= 0) finish(server, t, true);
            }
        }

        if ((t.phase == Phase.MAIN || t.phase == Phase.CHAMPION) && t.def.hazard() != null) {
            int every = t.stage == 2 ? Math.max(20, (int) (t.def.hazardEvery() * 0.7)) : t.def.hazardEvery();
            if (t.totalTicks % every == 0) {
                float dmg = player.getMaxHealth() * (t.stage == 2 ? 0.13F : 0.10F);
                DivinePowers.telegraph(astral, player.position(), 2.6, 28, t.def.hazard(), dmg, player.getUUID());
                if (t.def.obj() == Objective.SURVIVE) {
                    Vec3 rnd = Vec3.atBottomCenterOf(c.above()).add(astral.random.nextGaussian() * 7, 0, astral.random.nextGaussian() * 7);
                    DivinePowers.telegraph(astral, rnd, 3.0, 34, t.def.hazard(), dmg, player.getUUID());
                }
            }
        }

        if (t.totalTicks % 10 == 0) {
            retarget(astral, player, t, c);
        }
    }

    private static void beginMain(ServerPlayer player, ServerLevel astral, Trial t) {
        t.phase = Phase.MAIN;
        t.mainTicks = 0;
        switch (t.def.obj()) {
            case ELIMINATE -> nextWave(player, astral, t);
            case COLLECT -> {
                t.orbTotal = t.stage == 2 ? 12 : 8;
                BlockPos c = center(t.slot);
                for (int i = 0; i < t.orbTotal; i++) {
                    double a = astral.random.nextDouble() * Math.PI * 2;
                    double r = 4 + astral.random.nextDouble() * 10;
                    t.orbs.add(new Vec3(c.getX() + 0.5 + Math.cos(a) * r, FLOOR_Y + 1.2, c.getZ() + 0.5 + Math.sin(a) * r));
                }
            }
            default -> {
            }
        }
        sendTitle(player, Component.translatable("tenseicraft.divine.trial.begin").withStyle(t.god.getColor(), ChatFormatting.BOLD),
                Component.translatable("tenseicraft.divine.trial.goal." + t.def.obj().name().toLowerCase(java.util.Locale.ROOT))
                        .withStyle(ChatFormatting.GRAY), 5, 40, 10);
    }

    private static int mainDurationTicks(Trial t) {
        return switch (t.def.obj()) {
            case SURVIVE -> (t.stage == 2 ? 80 : 60) * 20;
            case COLLECT -> (t.stage == 2 ? 65 : 50) * 20;
            case DEFEND -> (t.stage == 2 ? 75 : 60) * 20;
            case ELIMINATE -> 0;
        };
    }

    private static void tickMain(ServerPlayer player, ServerLevel astral, Trial t) {
        t.mainTicks++;
        BlockPos c = center(t.slot);
        pruneMobs(astral, t);
        int dur = mainDurationTicks(t);

        switch (t.def.obj()) {
            case ELIMINATE -> {
                int waves = t.stage == 2 ? 3 : 2;
                t.bar.setName(Component.translatable("tenseicraft.divine.trial.bar_wave", t.god.getDisplayNameComponent(),
                        t.wave + 1, waves, t.mobs.size()));
                t.bar.setProgress(Math.max(0.0F, Math.min(1.0F, (t.wave + (t.mobs.isEmpty() ? 1 : 0)) / (float) waves)));
                if (t.mobs.isEmpty()) {
                    if (t.wave >= waves - 1) {
                        beginChampion(player, astral, t);
                    } else {
                        t.phase = Phase.BREAK;
                        t.phaseTicks = 50;
                        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 1));
                    }
                }
            }
            case SURVIVE -> {
                int cap = 3 + t.stage * 2;
                if (t.mainTicks % 80 == 1 && t.mobs.size() < cap) {
                    spawnMinions(player, astral, t, Math.min(2, cap - t.mobs.size()), null);
                }
                int left = Math.max(0, dur - t.mainTicks);
                t.bar.setName(Component.translatable("tenseicraft.divine.trial.bar_survive", t.god.getDisplayNameComponent(), (left + 19) / 20));
                t.bar.setProgress(1.0F - Math.min(1.0F, t.mainTicks / (float) dur));
                if (t.mainTicks >= dur) {
                    discardTracked(astral, t);
                    beginChampion(player, astral, t);
                }
            }
            case COLLECT -> {
                int cap = 2 + t.stage * 2;
                if (t.mainTicks % 100 == 1 && t.mobs.size() < cap) {
                    spawnMinions(player, astral, t, Math.min(2, cap - t.mobs.size()), null);
                }
                for (int i = t.orbs.size() - 1; i >= 0; i--) {
                    Vec3 o = t.orbs.get(i);
                    if (t.mainTicks % 6 == 0) {
                        astral.sendParticles(ParticleTypes.END_ROD, o.x, o.y, o.z, 2, 0.12, 0.35, 0.12, 0.0);
                        astral.sendParticles(ParticleTypes.WAX_ON, o.x, o.y + 0.6, o.z, 1, 0.1, 0.1, 0.1, 0.0);
                    }
                    double dx = player.getX() - o.x;
                    double dz = player.getZ() - o.z;
                    if (dx * dx + dz * dz < 1.7 * 1.7 && Math.abs(player.getY() - FLOOR_Y - 1) < 2.5) {
                        t.orbs.remove(i);
                        t.collected++;
                        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 80, 0));
                        astral.sendParticles(ParticleTypes.CLOUD, o.x, o.y, o.z, 15, 0.3, 0.3, 0.3, 0.05);
                        player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0F, 0.8F + t.collected * 0.05F);
                    }
                }
                int left = Math.max(0, dur - t.mainTicks);
                t.bar.setName(Component.translatable("tenseicraft.divine.trial.bar_collect", t.god.getDisplayNameComponent(),
                        t.collected, t.orbTotal, (left + 19) / 20));
                t.bar.setProgress(t.collected / (float) Math.max(1, t.orbTotal));
                if (t.orbs.isEmpty()) {
                    victory(player, astral, t);
                } else if (t.mainTicks >= dur) {
                    fail(player, astral, t, "tenseicraft.divine.trial.fail.timeout");
                }
            }
            case DEFEND -> {
                int cap = 4 + t.stage * 2;
                if (t.mainTicks % 60 == 1 && t.mobs.size() < cap) {
                    spawnMinions(player, astral, t, Math.min(3, cap - t.mobs.size()), null);
                }
                if (t.mainTicks % 20 == 0) {
                    int eating = 0;
                    for (UUID id : t.mobs) {
                        if (astral.getEntity(id) instanceof Mob m) {
                            double dx = m.getX() - (c.getX() + 0.5);
                            double dz = m.getZ() - (c.getZ() + 0.5);
                            if (dx * dx + dz * dz < 2.6 * 2.6) eating++;
                        }
                    }
                    if (eating > 0) {
                        t.integrity = Math.max(0.0F, t.integrity - 2.0F * eating);
                        astral.sendParticles(ParticleTypes.SMOKE, c.getX() + 0.5, FLOOR_Y + 2.5, c.getZ() + 0.5, 10, 0.4, 0.4, 0.4, 0.02);
                        player.displayClientMessage(Component.translatable("tenseicraft.divine.trial.sprout_hit", eating)
                                .withStyle(ChatFormatting.DARK_RED), true);
                    }
                }
                int left = Math.max(0, dur - t.mainTicks);
                t.bar.setName(Component.translatable("tenseicraft.divine.trial.bar_defend", t.god.getDisplayNameComponent(),
                        Math.round(t.integrity), (left + 19) / 20));
                t.bar.setProgress(t.integrity / 100.0F);
                if (t.integrity <= 0.0F) {
                    fail(player, astral, t, "tenseicraft.divine.trial.fail.sprout");
                } else if (t.mainTicks >= dur) {
                    discardTracked(astral, t);
                    beginChampion(player, astral, t);
                }
            }
        }
    }

    private static void nextWave(ServerPlayer player, ServerLevel astral, Trial t) {
        t.wave++;
        int[] sizes = t.stage == 2 ? new int[]{4, 6, 7} : new int[]{4, 5};
        int n = sizes[Math.min(sizes.length - 1, t.wave)];
        spawnMinions(player, astral, t, n, null);
        player.displayClientMessage(Component.translatable("tenseicraft.divine.trial.wave", t.wave + 1, sizes.length)
                .withStyle(t.god.getColor(), ChatFormatting.BOLD), true);
    }

    private static void spawnMinions(ServerPlayer player, ServerLevel astral, Trial t, int n, @Nullable BlockPos near) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        AdventurerRank rank = data == null ? AdventurerRank.F : data.getRank();
        BlockPos c = center(t.slot);
        for (int i = 0; i < n; i++) {
            EntityType<? extends Mob> type = t.def.pool().get(astral.random.nextInt(t.def.pool().size()));
            Vec3 at;
            if (near != null) {
                at = Vec3.atBottomCenterOf(near).add(astral.random.nextGaussian() * 1.5, 0, astral.random.nextGaussian() * 1.5);
            } else {
                double a = astral.random.nextDouble() * Math.PI * 2;
                at = new Vec3(c.getX() + 0.5 + Math.cos(a) * 13.5, FLOOR_Y + 1, c.getZ() + 0.5 + Math.sin(a) * 13.5);
            }
            Mob mob = spawnTrialMob(astral, t, type, at, ItemStack.EMPTY);
            if (mob == null) continue;
            GuildScaling.apply(mob, player, rank, t.stage == 2 ? 6.0 : 4.5, t.stage == 2 ? 0.05 : 0.04);
            mob.setTarget(player);
            astral.sendParticles(ParticleTypes.REVERSE_PORTAL, at.x, at.y + 1, at.z, 25, 0.4, 0.8, 0.4, 0.05);
        }
    }

    @Nullable
    private static Mob spawnTrialMob(ServerLevel level, Trial t, EntityType<? extends Mob> type, Vec3 at, ItemStack weapon) {
        Mob mob = type.create(level);
        if (mob == null) return null;
        mob.moveTo(at.x, at.y, at.z, level.random.nextFloat() * 360F, 0);
        mob.finalizeSpawn(level, level.getCurrentDifficultyAt(BlockPos.containing(at)), MobSpawnType.EVENT, null);
        if (!weapon.isEmpty()) mob.setItemSlot(EquipmentSlot.MAINHAND, weapon.copy());
        if (type == EntityType.ZOMBIE && mob.getMainHandItem().isEmpty()) {
            mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) mob.setDropChance(slot, 0.0F);
        if (mob instanceof AbstractPiglin piglin) piglin.setImmuneToZombification(true);
        if (mob instanceof Hoglin hoglin) hoglin.setImmuneToZombification(true);
        mob.setPersistenceRequired();
        mob.addTag(DivinePowers.TAG_FOE);
        mob.addTag(TAG_TRIAL);
        mob.getPersistentData().putBoolean("RpgMobScaled", true);
        level.addFreshEntity(mob);
        t.mobs.add(mob.getUUID());
        return mob;
    }

    private static void beginChampion(ServerPlayer player, ServerLevel astral, Trial t) {
        if (t.def.champion() == null) {
            victory(player, astral, t);
            return;
        }
        t.phase = Phase.CHAMPION;
        BlockPos c = center(t.slot);
        Vec3 at = new Vec3(c.getX() + 0.5, FLOOR_Y + 1, c.getZ() - 9.5);
        if (t.def.obj() == Objective.DEFEND) {
            at = new Vec3(c.getX() + 0.5, FLOOR_Y + 1, c.getZ() - 12.5);
        }
        Mob champ = spawnTrialMob(astral, t, t.def.champion(), at, t.def.champWeapon());
        if (champ == null) {
            victory(player, astral, t);
            return;
        }
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        AdventurerRank rank = data == null ? AdventurerRank.F : data.getRank();
        AdventurerRank up = AdventurerRank.fromIndex(Math.min(AdventurerRank.A.getIndex(), rank.getIndex() + 1));
        GuildScaling.apply(champ, player, up, t.stage == 2 ? 38.0 : 26.0, t.stage == 2 ? 0.095 : 0.08);
        AttributeInstance sc = champ.getAttribute(Attributes.SCALE);
        if (sc != null) sc.setBaseValue(t.def.champScale());
        AttributeInstance armor = champ.getAttribute(Attributes.ARMOR);
        if (armor != null) armor.setBaseValue(armor.getBaseValue() + 4.0 + t.stage * 2);
        MutableComponent name = Component.translatable("tenseicraft.divine.champion." + t.def.champKey())
                .withStyle(t.god.getColor(), ChatFormatting.BOLD);
        champ.setCustomName(name);
        champ.setCustomNameVisible(true);
        champ.setTarget(player);
        t.champion = champ.getUUID();

        spawnMinions(player, astral, t, t.stage == 2 ? 3 : 2, BlockPos.containing(at));

        astral.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, at.x, at.y + 1.5, at.z, 80, 0.8, 1.2, 0.8, 0.4);
        astral.playSound(null, BlockPos.containing(at), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 0.6F, 1.3F);
        sendTitle(player, name.copy(), Component.translatable("tenseicraft.divine.champion." + t.def.champKey() + ".sub")
                .withStyle(ChatFormatting.GRAY), 5, 50, 10);
        t.bar.setName(name.copy());
        t.bar.setProgress(1.0F);
    }

    private static void tickChampion(ServerPlayer player, ServerLevel astral, Trial t) {
        pruneMobs(astral, t);
        Entity e = t.champion == null ? null : astral.getEntity(t.champion);
        if (!(e instanceof Mob champ) || !champ.isAlive()) {
            victory(player, astral, t);
            return;
        }
        t.bar.setProgress(Math.max(0.0F, champ.getHealth() / champ.getMaxHealth()));
        int every = t.stage == 2 ? 110 : 160;
        if (t.totalTicks % every == 0) {
            DivinePowers.castSignature(t.god, champ, player);
        }
        if (!t.secondWind && champ.getHealth() < champ.getMaxHealth() * 0.5F) {
            t.secondWind = true;
            champ.heal(champ.getMaxHealth() * 0.2F);
            champ.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 400, 0));
            champ.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 400, 0));
            astral.sendParticles(ParticleTypes.FLASH, champ.getX(), champ.getY() + 1, champ.getZ(), 1, 0, 0, 0, 0);
            player.sendSystemMessage(t.god.getChatPrefix().append(Component.translatable("tenseicraft.divine.trial.second_wind",
                    champ.getDisplayName()).withStyle(ChatFormatting.RED)));
            spawnMinions(player, astral, t, t.stage == 2 ? 3 : 2, champ.blockPosition());
        }
    }

    private static void retarget(ServerLevel astral, ServerPlayer player, Trial t, BlockPos c) {
        for (UUID id : t.mobs) {
            if (!(astral.getEntity(id) instanceof Mob m) || !m.isAlive()) continue;
            if (t.def.obj() == Objective.DEFEND && t.phase == Phase.MAIN && m.distanceToSqr(player) > 7 * 7) {
                m.setTarget(null);
                m.getNavigation().moveTo(c.getX() + 0.5, FLOOR_Y + 1, c.getZ() + 0.5, 1.1);
                continue;
            }
            if (m.getTarget() != player) {
                m.setTarget(player);
                if (m instanceof NeutralMob nm) {
                    nm.setPersistentAngerTarget(player.getUUID());
                    nm.startPersistentAngerTimer();
                }
            }
        }
    }

    private static void pruneMobs(ServerLevel astral, Trial t) {
        t.mobs.removeIf(id -> {
            Entity e = astral.getEntity(id);
            return !(e instanceof LivingEntity le) || !le.isAlive();
        });
    }

    private static void discardTracked(ServerLevel astral, Trial t) {
        for (UUID id : t.mobs) {
            Entity e = astral.getEntity(id);
            if (e != null && !id.equals(t.champion)) {
                astral.sendParticles(ParticleTypes.POOF, e.getX(), e.getY() + 0.5, e.getZ(), 10, 0.3, 0.4, 0.3, 0.02);
                e.discard();
            }
        }
        t.mobs.clear();
    }

    private static void clearArena(ServerLevel astral, Trial t) {
        BlockPos c = center(t.slot);
        AABB box = new AABB(c.getX() - R - 4, FLOOR_Y - 6, c.getZ() - R - 4, c.getX() + R + 4, FLOOR_Y + 20, c.getZ() + R + 4);
        for (Entity e : astral.getEntities((Entity) null, box, e -> !(e instanceof Player))) {
            e.discard();
        }
        t.mobs.clear();
    }

    // ------------------------------------------------------------------ Final

    private static void victory(ServerPlayer player, ServerLevel astral, Trial t) {
        t.phase = Phase.VICTORY;
        t.phaseTicks = 140;
        clearArena(astral, t);
        t.bar.setColor(BossEvent.BossBarColor.GREEN);
        t.bar.setProgress(1.0F);
        t.bar.setName(Component.translatable("tenseicraft.divine.trial.bar_won", t.god.getDisplayNameComponent()));
        player.setHealth(player.getMaxHealth());

        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null) return;
        int r = data.getRank().getIndex();
        BlockPos c = center(t.slot);
        astral.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, c.getX() + 0.5, FLOOR_Y + 2, c.getZ() + 0.5, 200, 3, 2, 3, 0.6);
        astral.playSound(null, c, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.0F);

        if (t.stage == 1) {
            data.setDivineTrialStage(Math.max(1, data.getDivineTrialStage()));
            int xp = 1500 + 200 * r;
            data.addRpgXp(player, xp);
            TencEconomyHelper.deposit(player, 300L);
            ItemStack relic = ModItems.relicFor(t.god);
            if (!player.getInventory().add(relic)) player.drop(relic, false);
            sendTitle(player, Component.translatable("tenseicraft.divine.trial.relic_won.title").withStyle(t.god.getColor(), ChatFormatting.BOLD),
                    relic.getHoverName().copy().withStyle(ChatFormatting.GOLD), 10, 80, 20);
            player.sendSystemMessage(Component.translatable("tenseicraft.divine.trial.relic_won.desc", relic.getHoverName(), xp));
            openVictoryDialogue(player, t, Component.translatable("tenseicraft.divine.trial." + t.god.getId() + ".won")
                    .withStyle(ChatFormatting.GOLD));
        } else {
            data.setDivineTrialStage(2);
            int xp = 5000;
            data.addRpgXp(player, xp);
            TencEconomyHelper.deposit(player, 1500L);
            sendTitle(player, Component.translatable("tenseicraft.divine.trial.avatar_won.title", t.god.getDisplayNameComponent())
                            .withStyle(t.god.getColor(), ChatFormatting.BOLD),
                    Component.translatable("tenseicraft.divine.trial.avatar_won.sub").withStyle(ChatFormatting.GOLD), 10, 100, 20);
            openVictoryDialogue(player, t, Component.translatable("tenseicraft.divine.trial.avatar_won.quote",
                    player.getDisplayName()).withStyle(ChatFormatting.GOLD));
            player.sendSystemMessage(Component.translatable("tenseicraft.divine.trial.avatar_won.desc", xp));
            player.sendSystemMessage(Component.translatable(data.isAvatarAwakened()
                    ? "tenseicraft.divine.trial.avatar_won.form_ready" : "tenseicraft.divine.trial.avatar_won.form_locked",
                    PlayerRpgData.MAX_RPG_LEVEL).withStyle(ChatFormatting.LIGHT_PURPLE));
            Component broadcast = Component.translatable("tenseicraft.divine.avatar.broadcast", player.getDisplayName(), t.god.getBadge());
            for (ServerPlayer other : player.server.getPlayerList().getPlayers()) {
                other.sendSystemMessage(broadcast);
            }
        }
        ModAttributesHandler.updatePlayerAttributes(player);
        ModNetworking.syncToPlayer(player);
    }

    /** Las palabras del dios al vencer: el regreso espera a que el jugador cierre el diálogo. */
    private static void openVictoryDialogue(ServerPlayer player, Trial t, Component quote) {
        t.awaitingDialogue = true;
        AstralDialogue.open(player, t.god, List.of(quote), p -> t.awaitingDialogue = false);
    }

    private static void fail(ServerPlayer player, ServerLevel astral, Trial t, String reasonKey) {
        t.phase = Phase.FAILED;
        t.phaseTicks = 80;
        clearArena(astral, t);
        t.bar.setColor(BossEvent.BossBarColor.RED);
        player.setHealth(Math.max(1.0F, player.getMaxHealth() * 0.5F));
        player.clearFire();
        sendTitle(player, Component.translatable("tenseicraft.divine.trial.failed").withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
                Component.translatable(reasonKey).withStyle(ChatFormatting.GRAY), 5, 50, 10);
        player.sendSystemMessage(t.god.getChatPrefix().append(Component.translatable("tenseicraft.divine.trial.fail_quote")
                .withStyle(ChatFormatting.YELLOW)));
    }

    private static void finish(MinecraftServer server, Trial t, boolean teleport) {
        TRIALS.remove(t.playerId);
        t.bar.removeAllPlayers();
        ServerLevel astral = server.getLevel(ModDimensions.ASTRAL_LEVEL);
        if (astral != null) clearArena(astral, t);
        ServerPlayer player = server.getPlayerList().getPlayer(t.playerId);
        if (player != null && teleport) {
            t.ret.teleport(player);
            player.sendSystemMessage(Component.translatable("tenseicraft.herald.returned_safely"));
        }
    }

    private static void sendTitle(ServerPlayer player, Component title, Component sub, int in, int stay, int out) {
        player.connection.send(new ClientboundSetTitlesAnimationPacket(in, stay, out));
        player.connection.send(new ClientboundSetTitleTextPacket(title));
        player.connection.send(new ClientboundSetSubtitleTextPacket(sub));
    }

    /** Prueba de test: aprueba al instante. */
    public static boolean forceWin(ServerPlayer player) {
        Trial t = TRIALS.get(player.getUUID());
        ServerLevel astral = player.server.getLevel(ModDimensions.ASTRAL_LEVEL);
        if (t == null || astral == null || t.phase == Phase.VICTORY || t.phase == Phase.FAILED) return false;
        victory(player, astral, t);
        return true;
    }

    // ------------------------------------------------------------------ Reglas

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamagePre(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Trial t = TRIALS.get(player.getUUID());
        if (t == null) return;
        if (t.phase == Phase.VICTORY || t.phase == Phase.FAILED || t.phase == Phase.COUNTDOWN) {
            event.setNewDamage(0.0F);
            return;
        }
        if (event.getNewDamage() >= player.getHealth() + player.getAbsorptionAmount()) {
            event.setNewDamage(0.0F);
            ServerLevel astral = player.server.getLevel(ModDimensions.ASTRAL_LEVEL);
            if (astral != null) fail(player, astral, t, "tenseicraft.divine.trial.fail.defeated");
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Trial t = TRIALS.get(player.getUUID());
            if (t != null) {
                event.setCanceled(true);
                player.setHealth(1.0F);
                ServerLevel astral = player.server.getLevel(ModDimensions.ASTRAL_LEVEL);
                if (astral != null && t.phase != Phase.FAILED && t.phase != Phase.VICTORY) {
                    fail(player, astral, t, "tenseicraft.divine.trial.fail.defeated");
                }
            }
        }
    }

    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        if (event.getEntity().getTags().contains(TAG_TRIAL) || event.getEntity().getTags().contains(DivineErrandManager.TAG_RAIDER)) {
            event.getDrops().clear();
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Trial t = TRIALS.get(player.getUUID());
        if (t != null) finish(player.server, t, true);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.level().dimension().equals(ModDimensions.ASTRAL_LEVEL) && player.getX() > BASE_X - 200
                && !TRIALS.containsKey(player.getUUID())) {
            ServerLevel ow = player.server.overworld();
            BlockPos spawn = ow.getSharedSpawnPos();
            player.teleportTo(ow, spawn.getX() + 0.5, ow.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    spawn.getX(), spawn.getZ()) + 0.1, spawn.getZ() + 0.5, Set.of(), player.getYRot(), 0.0F);
        }
    }

    public static boolean isInArenaWorld(Level level) {
        return level.dimension().equals(ModDimensions.ASTRAL_LEVEL);
    }
}
