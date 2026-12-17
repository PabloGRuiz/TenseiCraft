package com.pablo.tenseicraft.divine;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.GreekGod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.events.DivineHeraldManager;
import com.pablo.tenseicraft.network.ModNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.ItemFishedEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Eventos Divinos del mundo (uno a la vez, ~5 minutos, cada 20-35 minutos):
 * - Tormenta de Zeus: rayos castigan a los monstruos cerca de los jugadores.
 * - Marea de Poseidón: lluvia, ahogados surgen del agua y la pesca da tesoros.
 * - Cosecha de Deméter: los cultivos crecen solos y las cosechas maduras rinden el doble.
 * Los devotos del dios del evento ganan Afinidad con la actividad del evento (máx. 20 por evento).
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class DivineWorldEvents {

    private DivineWorldEvents() {}

    public enum Type {
        ZEUS_STORM(GreekGod.ZEUS, BossEvent.BossBarColor.YELLOW),
        POSEIDON_TIDE(GreekGod.POSEIDON, BossEvent.BossBarColor.BLUE),
        DEMETER_HARVEST(GreekGod.DEMETER, BossEvent.BossBarColor.GREEN);

        final GreekGod god;
        final BossEvent.BossBarColor color;

        Type(GreekGod god, BossEvent.BossBarColor color) {
            this.god = god;
            this.color = color;
        }

        String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    private static final int DURATION = 6000; // 5 minutos
    private static final int AFFINITY_CAP = 20;
    private static final String TAG_TIDE = "TenseiTideDrowned";

    private static Type active = null;
    private static Type last = null;
    private static int ticksLeft = 0;
    private static long nextStartTick = -1L;
    private static ServerBossEvent bar = null;
    private static final Map<UUID, Integer> GAINED = new HashMap<>();
    private static final Set<UUID> TIDE_MOBS = new HashSet<>();

    public static Type getActive() {
        return active;
    }

    // ------------------------------------------------------------------ Ciclo

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        ServerLevel ow = server.overworld();
        long now = ow.getGameTime();

        if (active == null) {
            if (now % 1200 != 0) return;
            if (nextStartTick < 0) {
                nextStartTick = now + 24000 + ow.random.nextInt(12000);
                return;
            }
            if (now >= nextStartTick && !ow.players().isEmpty()) {
                List<Type> options = new ArrayList<>(List.of(Type.values()));
                if (last != null && options.size() > 1) options.remove(last);
                start(server, options.get(ow.random.nextInt(options.size())));
            }
            return;
        }

        ticksLeft--;
        if (ticksLeft <= 0) {
            stop(server, true);
            return;
        }
        if (ticksLeft % 20 == 0) {
            updateBar(ow);
        }
        switch (active) {
            case ZEUS_STORM -> {
                if (ticksLeft % 60 == 0) tickStorm(ow);
            }
            case POSEIDON_TIDE -> {
                if (ticksLeft % 100 == 0) tickTide(ow);
            }
            case DEMETER_HARVEST -> {
                if (ticksLeft % 40 == 0) tickHarvest(ow);
            }
        }
    }

    public static boolean start(MinecraftServer server, Type type) {
        if (active != null) stop(server, false);
        ServerLevel ow = server.overworld();
        active = type;
        last = type;
        ticksLeft = DURATION;
        GAINED.clear();
        switch (type) {
            case ZEUS_STORM -> ow.setWeatherParameters(0, DURATION, true, true);
            case POSEIDON_TIDE -> ow.setWeatherParameters(0, DURATION, true, false);
            case DEMETER_HARVEST -> ow.setWeatherParameters(DURATION, 0, false, false);
        }
        bar = new ServerBossEvent(title(), type.color, BossEvent.BossBarOverlay.PROGRESS);
        for (ServerPlayer p : ow.players()) bar.addPlayer(p);

        Component header = type.god.getChatPrefix().append(Component.translatable("tenseicraft.world_event." + type.key() + ".start")
                .withStyle(ChatFormatting.GOLD));
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            p.sendSystemMessage(Component.empty());
            p.sendSystemMessage(header);
            p.sendSystemMessage(Component.translatable("tenseicraft.world_event." + type.key() + ".desc").withStyle(ChatFormatting.GRAY));
            p.playNotifySound(SoundEvents.BEACON_ACTIVATE, SoundSource.AMBIENT, 1.0F, 0.6F);
        }
        return true;
    }

    public static void stop(MinecraftServer server, boolean announce) {
        if (active == null) return;
        Type ended = active;
        active = null;
        ticksLeft = 0;
        ServerLevel ow = server.overworld();
        nextStartTick = ow.getGameTime() + 24000 + ow.random.nextInt(18000);
        if (bar != null) {
            bar.removeAllPlayers();
            bar = null;
        }
        for (UUID id : TIDE_MOBS) {
            Entity e = ow.getEntity(id);
            if (e != null) {
                ow.sendParticles(ParticleTypes.SPLASH, e.getX(), e.getY() + 1, e.getZ(), 20, 0.3, 0.5, 0.3, 0.1);
                e.discard();
            }
        }
        TIDE_MOBS.clear();
        if (ended == Type.ZEUS_STORM || ended == Type.POSEIDON_TIDE) {
            ow.setWeatherParameters(6000, 0, false, false);
        }
        if (announce) {
            Component msg = ended.god.getChatPrefix().append(Component.translatable("tenseicraft.world_event." + ended.key() + ".end")
                    .withStyle(ChatFormatting.GRAY));
            for (ServerPlayer p : server.getPlayerList().getPlayers()) p.sendSystemMessage(msg);
        }
        GAINED.clear();
    }

    private static Component title() {
        int secs = ticksLeft / 20;
        return Component.translatable("tenseicraft.world_event." + active.key() + ".bar", secs / 60, String.format("%02d", secs % 60));
    }

    private static void updateBar(ServerLevel ow) {
        if (bar == null || active == null) return;
        bar.setName(title());
        bar.setProgress(ticksLeft / (float) DURATION);
        for (ServerPlayer p : ow.players()) {
            if (!bar.getPlayers().contains(p)) bar.addPlayer(p);
        }
        for (ServerPlayer p : new ArrayList<>(bar.getPlayers())) {
            if (p.level() != ow || p.isRemoved()) bar.removePlayer(p);
        }
    }

    private static void reward(ServerPlayer p, int amount) {
        if (active == null) return;
        PlayerRpgData data = p.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || !data.hasDivineBlessingUnlocked() || data.getPatronGod() != active.god) return;
        int got = GAINED.getOrDefault(p.getUUID(), 0);
        if (got >= AFFINITY_CAP) return;
        int add = Math.min(amount, AFFINITY_CAP - got);
        GAINED.put(p.getUUID(), got + add);
        int prev = data.getDivineAffinity();
        int next = data.addDivineAffinity(add);
        p.displayClientMessage(Component.translatable("tenseicraft.world_event.affinity", add, got + add, AFFINITY_CAP)
                .withStyle(active.god.getColor()), true);
        DivineHeraldManager.notifyAffinityMilestones(p, active.god, prev, next);
        ModNetworking.syncToPlayer(p);
    }

    private static boolean isDevotee(ServerPlayer p, GreekGod god) {
        PlayerRpgData data = p.getData(ModAttachments.PLAYER_RPG_DATA);
        return data != null && data.hasDivineBlessingUnlocked() && data.getPatronGod() == god;
    }

    // ------------------------------------------------------------------ Tormenta de Zeus

    private static void tickStorm(ServerLevel ow) {
        for (ServerPlayer p : ow.players()) {
            if (!p.isAlive() || p.isSpectator()) continue;
            List<Mob> foes = ow.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(28),
                    m -> m instanceof Enemy && m.isAlive() && m.distanceToSqr(p) > 16 && ow.canSeeSky(m.blockPosition()));
            if (!foes.isEmpty()) {
                Mob m = foes.get(ow.random.nextInt(foes.size()));
                LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(ow);
                if (bolt != null) {
                    bolt.moveTo(m.getX(), m.getY(), m.getZ());
                    bolt.setVisualOnly(true);
                    ow.addFreshEntity(bolt);
                }
                m.hurt(ow.damageSources().lightningBolt(), Math.max(8.0F, m.getMaxHealth() * 0.25F));
                m.getPersistentData().putLong("TenseiStormStruck", ow.getGameTime());
            }
            if (isDevotee(p, GreekGod.ZEUS)) {
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 80, 0, true, false, true));
                p.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 80, 0, true, false, true));
            }
        }
    }

    // ------------------------------------------------------------------ Marea de Poseidón

    private static boolean nearWater(ServerLevel ow, BlockPos center) {
        for (int i = 0; i < 24; i++) {
            BlockPos p = center.offset(ow.random.nextInt(21) - 10, ow.random.nextInt(7) - 4, ow.random.nextInt(21) - 10);
            if (ow.getFluidState(p).is(FluidTags.WATER)) return true;
        }
        return false;
    }

    private static void tickTide(ServerLevel ow) {
        TIDE_MOBS.removeIf(id -> {
            Entity e = ow.getEntity(id);
            return e == null || !e.isAlive();
        });
        for (ServerPlayer p : ow.players()) {
            if (!p.isAlive() || p.isSpectator()) continue;
            if (isDevotee(p, GreekGod.POSEIDON)) {
                p.addEffect(new MobEffectInstance(MobEffects.CONDUIT_POWER, 140, 0, true, false, true));
            }
            if (TIDE_MOBS.size() >= 24 || ow.random.nextFloat() > 0.45F || !nearWater(ow, p.blockPosition())) continue;
            for (int i = 0; i < 1 + ow.random.nextInt(2); i++) {
                double a = ow.random.nextDouble() * Math.PI * 2;
                int x = p.getBlockX() + (int) (Math.cos(a) * (10 + ow.random.nextInt(6)));
                int z = p.getBlockZ() + (int) (Math.sin(a) * (10 + ow.random.nextInt(6)));
                int y = ow.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                BlockPos at = new BlockPos(x, y, z);
                Drowned d = EntityType.DROWNED.create(ow);
                if (d == null) continue;
                d.moveTo(x + 0.5, y, z + 0.5, ow.random.nextFloat() * 360F, 0);
                d.finalizeSpawn(ow, ow.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null);
                d.addTag(TAG_TIDE);
                d.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, DURATION, 0, false, false));
                ow.addFreshEntity(d);
                d.setTarget(p);
                TIDE_MOBS.add(d.getUUID());
                ow.sendParticles(ParticleTypes.SPLASH, x + 0.5, y + 1, z + 0.5, 30, 0.4, 0.6, 0.4, 0.2);
            }
        }
    }

    @SubscribeEvent
    public static void onFished(ItemFishedEvent event) {
        if (active != Type.POSEIDON_TIDE || !(event.getEntity() instanceof ServerPlayer p)) return;
        ServerLevel ow = p.serverLevel();
        List<ItemStack> extra = new ArrayList<>();
        if (ow.random.nextFloat() < 0.5F) {
            extra.add(new ItemStack(ow.random.nextBoolean() ? Items.COD : Items.SALMON));
        }
        float roll = ow.random.nextFloat();
        if (roll < 0.01F) {
            extra.add(new ItemStack(Items.HEART_OF_THE_SEA));
        } else if (roll < 0.06F) {
            extra.add(new ItemStack(Items.NAUTILUS_SHELL));
        } else if (roll < 0.12F) {
            extra.add(new ItemStack(Items.PRISMARINE_SHARD, 4));
        } else if (roll < 0.16F) {
            extra.add(new ItemStack(Items.NAME_TAG));
        }
        for (ItemStack st : extra) {
            if (!p.getInventory().add(st)) p.drop(st, false);
        }
        if (!extra.isEmpty()) {
            p.displayClientMessage(Component.translatable("tenseicraft.world_event.poseidon_tide.bonus").withStyle(ChatFormatting.AQUA), true);
        }
        reward(p, 2);
    }

    // ------------------------------------------------------------------ Cosecha de Deméter

    private static void tickHarvest(ServerLevel ow) {
        for (ServerPlayer p : ow.players()) {
            if (!p.isAlive() || p.isSpectator()) continue;
            BlockPos c = p.blockPosition();
            for (int i = 0; i < 40; i++) {
                BlockPos pos = c.offset(ow.random.nextInt(21) - 10, ow.random.nextInt(5) - 2, ow.random.nextInt(21) - 10);
                BlockState st = ow.getBlockState(pos);
                if (st.getBlock() instanceof CropBlock && st.isRandomlyTicking()) {
                    st.randomTick(ow, pos, ow.random);
                    if (ow.random.nextInt(4) == 0) {
                        ow.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 2, 0.2, 0.2, 0.2, 0.0);
                    }
                }
            }
            if (isDevotee(p, GreekGod.DEMETER) && p.getFoodData().needsFood()) {
                p.getFoodData().eat(1, 0.5F);
            }
        }
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (active != Type.DEMETER_HARVEST || !(event.getPlayer() instanceof ServerPlayer p)) return;
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        BlockState st = event.getState();
        if (!(st.getBlock() instanceof CropBlock crop) || !crop.isMaxAge(st)) return;
        for (ItemStack drop : Block.getDrops(st, level, event.getPos(), null, p, p.getMainHandItem())) {
            Block.popResource(level, event.getPos(), drop);
        }
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, event.getPos().getX() + 0.5, event.getPos().getY() + 0.5,
                event.getPos().getZ() + 0.5, 6, 0.3, 0.3, 0.3, 0.0);
        reward(p, 1);
    }

    // ------------------------------------------------------------------ Bajas durante la tormenta

    @SubscribeEvent
    public static void onKill(LivingDeathEvent event) {
        if (active != Type.ZEUS_STORM) return;
        LivingEntity victim = event.getEntity();
        if (!(victim instanceof Enemy) || !(event.getSource().getEntity() instanceof ServerPlayer p)) return;
        if (!p.level().dimension().equals(Level.OVERWORLD)) return;
        reward(p, 2);
    }
}
