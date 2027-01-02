package com.pablo.tenseicraft.guild;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.economy.TencEconomyHelper;
import com.pablo.tenseicraft.entities.AdventurerNpcEntity;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.events.BetweenWorldsDimensionEvents;
import com.pablo.tenseicraft.items.WantedPosterItem;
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
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Exámenes de Ascenso del Gremio.
 *
 * Al llegar al tope de nivel de su rango, el aventurero ya no puede ascender solo con la bendición
 * de su dios: primero el Gremio debe certificarlo en el Coliseo (dimensión Entre Mundos).
 * Los rivales son aventureros examinadores escalados con el poder real del jugador.
 *
 * Reglas: combate en solitario, nadie muere (los examinadores se rinden al llegar a 1 PV y el jugador
 * queda "fuera de combate" en vez de morir), límite de tiempo, salir del coliseo = abandono.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class GuildExamManager {

    public static final String TAG_EXAMINER = "TenseiGuildExaminer";
    public static final String TAG_SPECTATOR = "TenseiGuildSpectator";
    private static final String TAG_RETRY_AT = "TenseiGuildExamRetryAt";

    private static final int RETRY_COOLDOWN_TICKS = 20 * 120;
    /** Límite de cada ronda (se reinicia en la siguiente). */
    private static final int TIME_LIMIT_TICKS = 20 * 180;
    private static final int MAX_SLOTS = 8;
    private static final int SPECTATOR_COUNT = 10;

    private static final String[] EXAMINER_NAMES = {
            "Brann", "Selene", "Orrin", "Kael", "Mirela", "Tavish", "Ysolde", "Gideon",
            "Lyra", "Dorian", "Freya", "Corvin", "Elara", "Ragnar", "Sable", "Thane"
    };
    private static final String[] CHAMPION_NAMES = {
            "Valeria \"Filo de Plata\"", "Horst \"el Muro\"", "Isolde \"Tormenta\"",
            "Magnus \"Rompeescudos\"", "Seraphine \"la Implacable\""
    };
    private static final int CHEER_LINES = 8;
    private static final int WIN_CHEER_LINES = 4;
    private static final int YIELD_LINES = 6;

    /** weapon: 0 espada, 1 hacha, 2 arco, 3 espada + escudo */
    /** Ajuste global del examen: rivales exigentes pero vencibles sin ir sobreequipado. */
    private static final double EXAM_HP_FACTOR = 0.8;
    private static final double EXAM_HIT_FACTOR = 0.8;

    private record Opponent(AdventurerRank rank, double hpSeconds, double hitFraction, boolean champion, int weapon, double maxHp) {}

    private record Wave(List<Opponent> opponents) {}

    private enum Phase { COUNTDOWN, FIGHT, INTERMISSION, ENDING }

    private static final class Exam {
        final UUID playerId;
        final int slot;
        final AdventurerRank target;
        final List<Wave> waves;
        int waveIndex = -1;
        int fightTicks = 0;
        int phaseTicks = 70;
        Phase phase = Phase.COUNTDOWN;
        boolean passed = false;
        final List<UUID> current = new ArrayList<>();
        final Set<UUID> yielded = new HashSet<>();
        final Set<UUID> champions = new HashSet<>();
        final Set<UUID> secondWindUsed = new HashSet<>();
        final Map<UUID, Integer> discardTimers = new HashMap<>();
        /** Vida máxima fijada a cada rival: ninguna otra mecánica del mod puede subirla durante el examen. */
        final Map<UUID, Double> fixedHp = new HashMap<>();
        final List<UUID> spectators = new ArrayList<>();
        final ServerBossEvent bar;

        Exam(UUID playerId, int slot, AdventurerRank target) {
            this.playerId = playerId;
            this.slot = slot;
            this.target = target;
            this.waves = wavesFor(target);
            this.bar = new ServerBossEvent(Component.translatable("tenseicraft.guild_exam.bar.waiting", target.getBadge()),
                    BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.NOTCHED_10);
        }
    }

    private static final Map<UUID, Exam> ACTIVE = new HashMap<>();
    private static final Map<UUID, UUID> OPPONENT_OWNER = new HashMap<>();
    private static final Set<UUID> SPECTATORS = new HashSet<>();

    private GuildExamManager() {}

    // ------------------------------------------------------------------ Definición de exámenes

    /** Examinador normal: su vida real nunca pasa del tope de su rango, por muy fuerte que sea la build. */
    private static Opponent op(AdventurerRank r, double hp, double hit, int weapon) {
        return new Opponent(r, hp, hit, false, weapon, switch (r) {
            case F, E -> 60.0;
            case D -> 90.0;
            case C -> 130.0;
            case B -> 180.0;
            case A -> 220.0;
        });
    }

    /** Examinador que cierra el examen: aguanta más que el resto. */
    private static Opponent lead(AdventurerRank r, double hp, double hit, int weapon, double maxHp) {
        return new Opponent(r, hp, hit, false, weapon, maxHp);
    }

    private static Opponent champ(AdventurerRank r, double hp, double hit, double maxHp) {
        return new Opponent(r, hp, hit, true, 3, maxHp);
    }

    private static Wave wave(Opponent... ops) {
        return new Wave(List.of(ops));
    }

    private static List<Wave> wavesFor(AdventurerRank target) {
        return switch (target) {
            case F, E -> List.of(
                    wave(lead(AdventurerRank.E, 14, 0.06, 0, 90)));
            case D -> List.of(
                    wave(op(AdventurerRank.E, 8, 0.045, 0), op(AdventurerRank.E, 8, 0.045, 2)),
                    wave(lead(AdventurerRank.D, 16, 0.07, 3, 120)));
            case C -> List.of(
                    wave(op(AdventurerRank.D, 8, 0.045, 0), op(AdventurerRank.D, 8, 0.045, 1)),
                    wave(op(AdventurerRank.D, 7, 0.04, 0), op(AdventurerRank.D, 7, 0.04, 2), op(AdventurerRank.D, 7, 0.04, 1)),
                    wave(champ(AdventurerRank.C, 22, 0.08, 260)));
            case B -> List.of(
                    wave(op(AdventurerRank.C, 9, 0.05, 3), op(AdventurerRank.C, 9, 0.05, 2)),
                    wave(op(AdventurerRank.C, 8, 0.045, 0), op(AdventurerRank.C, 8, 0.045, 1), op(AdventurerRank.C, 8, 0.045, 2)),
                    wave(champ(AdventurerRank.B, 26, 0.085, 380)));
            case A -> List.of(
                    wave(op(AdventurerRank.B, 10, 0.055, 3), op(AdventurerRank.B, 10, 0.055, 2)),
                    wave(op(AdventurerRank.B, 9, 0.05, 0), op(AdventurerRank.B, 9, 0.05, 1), op(AdventurerRank.B, 9, 0.05, 2)),
                    wave(champ(AdventurerRank.A, 30, 0.09, 550), op(AdventurerRank.A, 12, 0.055, 2)));
        };
    }

    // ------------------------------------------------------------------ API pública

    public static boolean isInExam(ServerPlayer player) {
        return player != null && ACTIVE.containsKey(player.getUUID());
    }

    public static boolean isExamParticipant(Entity entity) {
        return entity != null && (entity.getTags().contains(TAG_EXAMINER) || entity.getTags().contains(TAG_SPECTATOR));
    }

    /** Segundos que faltan para poder reintentar (0 si ya puede). */
    public static int retrySecondsLeft(ServerPlayer player) {
        long retryAt = player.getPersistentData().getLong(TAG_RETRY_AT);
        long now = player.serverLevel().getGameTime();
        return retryAt > now ? (int) Math.ceil((retryAt - now) / 20.0) : 0;
    }

    public static void clearRetryCooldown(ServerPlayer player) {
        player.getPersistentData().remove(TAG_RETRY_AT);
    }

    /**
     * Intenta llevar al jugador al Coliseo para rendir el examen del siguiente rango.
     * Devuelve false (y explica el motivo por chat) si no puede empezar.
     */
    public static boolean tryStart(ServerPlayer player) {
        if (player == null || player.getServer() == null) return false;
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || data.getRank().isMaxRank()) return false;
        if (ACTIVE.containsKey(player.getUUID())) return false;
        if (ModDimensions.isBetweenWorlds(player.level())) return false;

        int wait = retrySecondsLeft(player);
        if (wait > 0) {
            player.sendSystemMessage(Component.translatable("tenseicraft.guild_exam.retry_wait", wait)
                    .withStyle(ChatFormatting.RED));
            return false;
        }

        ServerLevel bw = player.getServer().getLevel(ModDimensions.BETWEEN_WORLDS_LEVEL);
        if (bw == null) {
            player.sendSystemMessage(Component.translatable("tenseicraft.between_worlds.unavailable")
                    .withStyle(ChatFormatting.RED));
            return false;
        }

        int slot = -1;
        for (int i = 0; i < MAX_SLOTS && slot < 0; i++) {
            boolean used = false;
            for (Exam e : ACTIVE.values()) {
                if (e.slot == i) {
                    used = true;
                    break;
                }
            }
            if (!used) slot = i;
        }
        if (slot < 0) {
            player.sendSystemMessage(Component.translatable("tenseicraft.guild_exam.arena_busy")
                    .withStyle(ChatFormatting.RED));
            return false;
        }

        AdventurerRank target = data.getRank().getNextRank();
        GuildArena.ensureBuilt(bw, slot);
        BetweenWorldsDimensionEvents.rememberReturnPoint(player);

        ServerLevel origin = player.serverLevel();
        origin.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, player.getX(), player.getY() + 1.0, player.getZ(), 40, 0.5, 0.8, 0.5, 0.25);
        origin.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.1F);

        BlockPos c = GuildArena.center(slot);
        player.teleportTo(bw, c.getX() + 0.5D, c.getY() + 1.05D, c.getZ() + 12.5D, Set.of(), 180.0F, 0.0F);
        player.resetFallDistance();
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);
        player.getFoodData().setSaturation(10.0F);
        player.clearFire();

        Exam exam = new Exam(player.getUUID(), slot, target);
        ACTIVE.put(player.getUUID(), exam);
        exam.bar.addPlayer(player);
        spawnSpectators(bw, exam);

        sendTitle(player,
                Component.translatable("tenseicraft.guild_exam.title").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                Component.translatable("tenseicraft.guild_exam.subtitle", target.getBadge(), exam.waves.size()).withStyle(ChatFormatting.YELLOW),
                10, 50, 15);
        player.sendSystemMessage(Component.translatable("tenseicraft.guild_exam.intro.header", target.getBadge())
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        player.sendSystemMessage(Component.translatable("tenseicraft.guild_exam.intro.rule1", exam.waves.size()));
        player.sendSystemMessage(Component.translatable("tenseicraft.guild_exam.intro.rule2"));
        player.sendSystemMessage(Component.translatable("tenseicraft.guild_exam.intro.rule3", TIME_LIMIT_TICKS / 20));
        bw.playSound(null, c.getX() + 0.5, c.getY() + 1, c.getZ() + 0.5, SoundEvents.RAID_HORN.value(), SoundSource.AMBIENT, 0.7F, 1.2F);
        return true;
    }

    // ------------------------------------------------------------------ Coliseo: público y rivales

    private static void spawnSpectators(ServerLevel bw, Exam exam) {
        BlockPos c = GuildArena.center(exam.slot);
        RandomSource random = bw.getRandom();
        for (int i = 0; i < SPECTATOR_COUNT; i++) {
            double angleDeg = i * (360.0 / SPECTATOR_COUNT) + 10.0 + random.nextInt(14);
            double a = Math.toRadians(angleDeg);
            double r = 24.2;
            double x = c.getX() + 0.5 + Math.cos(a) * r;
            double z = c.getZ() + 0.5 + Math.sin(a) * r;
            double y = c.getY() + GuildArena.standTop(r) + 1.0;

            AdventurerNpcEntity fan = ModEntities.ADVENTURER_NPC.get().create(bw);
            if (fan == null) continue;
            float yaw = (float) Math.toDegrees(Math.atan2(c.getZ() + 0.5 - z, c.getX() + 0.5 - x)) - 90.0F;
            fan.moveTo(x, y, z, yaw, 0.0F);
            fan.finalizeSpawn(bw, bw.getCurrentDifficultyAt(BlockPos.containing(x, y, z)), MobSpawnType.EVENT, null);
            fan.setNoAi(true);
            fan.setInvulnerable(true);
            fan.setSilent(true);
            fan.setPersistenceRequired();
            fan.setYHeadRot(yaw);
            fan.setYBodyRot(yaw);
            fan.addTag(TAG_SPECTATOR);
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                fan.setDropChance(slot, 0.0F);
            }
            SPECTATORS.add(fan.getUUID());
            exam.spectators.add(fan.getUUID());
            bw.addFreshEntity(fan);
        }
    }

    private static Item swordFor(AdventurerRank r) {
        return switch (r) {
            case F -> Items.STONE_SWORD;
            case E, D -> Items.IRON_SWORD;
            case C, B -> Items.DIAMOND_SWORD;
            case A -> Items.NETHERITE_SWORD;
        };
    }

    private static Item axeFor(AdventurerRank r) {
        return switch (r) {
            case F -> Items.STONE_AXE;
            case E, D -> Items.IRON_AXE;
            case C, B -> Items.DIAMOND_AXE;
            case A -> Items.NETHERITE_AXE;
        };
    }

    private static void spawnWave(ServerLevel bw, Exam exam, ServerPlayer player) {
        Wave wave = exam.waves.get(exam.waveIndex);
        BlockPos c = GuildArena.center(exam.slot);
        RandomSource random = bw.getRandom();
        int n = wave.opponents().size();
        exam.current.clear();

        for (int i = 0; i < n; i++) {
            Opponent o = wave.opponents().get(i);
            AdventurerNpcEntity adv = ModEntities.ADVENTURER_NPC.get().create(bw);
            if (adv == null) continue;

            double spread = (i - (n - 1) / 2.0) * 4.5;
            double x = c.getX() + 0.5 + spread;
            double z = c.getZ() + 0.5 - (o.weapon() == 2 ? 11.0 : 7.0);
            double y = c.getY() + 1.0;
            adv.moveTo(x, y, z, 0.0F, 0.0F);
            ThreatLevel examThreat = ThreatLevel.values()[o.rank().getIndex()];
            ThreatLevel.fixThreat(adv, examThreat);
            adv.finalizeSpawn(bw, bw.getCurrentDifficultyAt(BlockPos.containing(x, y, z)), MobSpawnType.EVENT, null);
            adv.setRank(o.rank());
            ThreatLevel.fixThreat(adv, examThreat);

            adv.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            switch (o.weapon()) {
                case 1 -> adv.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(axeFor(o.rank())));
                case 2 -> adv.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
                case 3 -> {
                    adv.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(swordFor(o.rank())));
                    adv.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
                }
                default -> adv.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(swordFor(o.rank())));
            }
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                adv.setDropChance(slot, 0.0F);
            }

            MutableComponent name;
            if (o.champion()) {
                name = Component.translatable("tenseicraft.guild_exam.champion_name",
                        CHAMPION_NAMES[random.nextInt(CHAMPION_NAMES.length)]).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
            } else {
                name = Component.translatable("tenseicraft.guild_exam.examiner_name",
                        EXAMINER_NAMES[random.nextInt(EXAMINER_NAMES.length)]).withStyle(ChatFormatting.WHITE);
            }
            adv.setCustomName(name.append(" ").append(o.rank().getShortBadge()));
            adv.setCustomNameVisible(true);
            adv.addTag(TAG_EXAMINER);
            adv.setPersistenceRequired();

            UUID id = adv.getUUID();
            OPPONENT_OWNER.put(id, exam.playerId);
            exam.current.add(id);
            if (o.champion()) exam.champions.add(id);

            bw.addFreshEntity(adv);
            GuildScaling.apply(adv, player, o.rank(), o.hpSeconds() * EXAM_HP_FACTOR, o.hitFraction() * EXAM_HIT_FACTOR);
            double examHp = Math.min(adv.getMaxHealth(), o.maxHp());
            GuildScaling.setTrueMaxHealth(adv, examHp);
            exam.fixedHp.put(id, examHp);
            if (o.champion()) {
                AttributeInstance spd = adv.getAttribute(Attributes.MOVEMENT_SPEED);
                if (spd != null) spd.setBaseValue(spd.getBaseValue() * 1.12);
                AttributeInstance armor = adv.getAttribute(Attributes.ARMOR);
                if (armor != null) armor.setBaseValue(armor.getBaseValue() + 4.0);
            }
            adv.setTarget(player);

            bw.sendParticles(ParticleTypes.POOF, x, y + 1.0, z, 20, 0.4, 0.6, 0.4, 0.02);
            bw.sendParticles(o.champion() ? ParticleTypes.TOTEM_OF_UNDYING : ParticleTypes.CRIT, x, y + 1.0, z, 25, 0.4, 0.8, 0.4, 0.2);
        }
        bw.playSound(null, c.getX() + 0.5, c.getY() + 1, c.getZ() + 0.5, SoundEvents.BELL_BLOCK, SoundSource.AMBIENT, 1.4F, 0.9F);
    }

    // ------------------------------------------------------------------ Bucle principal

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (ACTIVE.isEmpty()) return;
        MinecraftServer server = event.getServer();
        ServerLevel bw = server.getLevel(ModDimensions.BETWEEN_WORLDS_LEVEL);

        for (Exam exam : new ArrayList<>(ACTIVE.values())) {
            ServerPlayer player = server.getPlayerList().getPlayer(exam.playerId);
            if (bw == null || player == null) {
                abort(exam, bw);
                continue;
            }
            tickDiscards(bw, exam);

            if (exam.phase != Phase.ENDING) {
                BlockPos c = GuildArena.center(exam.slot);
                boolean inArena = ModDimensions.isBetweenWorlds(player.level())
                        && player.distanceToSqr(Vec3.atCenterOf(c)) < 40.0 * 40.0;
                if (!inArena) {
                    fail(exam, player, bw, "tenseicraft.guild_exam.fail.left");
                    continue;
                }
            }

            switch (exam.phase) {
                case COUNTDOWN -> tickCountdown(exam, player, bw);
                case FIGHT -> tickFight(exam, player, bw);
                case INTERMISSION -> {
                    if (--exam.phaseTicks <= 0) {
                        startNextWave(exam, player, bw);
                    }
                }
                case ENDING -> {
                    if (--exam.phaseTicks <= 0) {
                        finish(exam, player, bw);
                    }
                }
            }
        }
    }

    /** Los examinadores no se curan (ni solos, ni entre ellos): el tiempo del examen depende solo del aspirante. */
    @SubscribeEvent
    public static void onExaminerHeal(net.neoforged.neoforge.event.entity.living.LivingHealEvent event) {
        if (OPPONENT_OWNER.containsKey(event.getEntity().getUUID())) event.setCanceled(true);
    }

    private static void tickCountdown(Exam exam, ServerPlayer player, ServerLevel bw) {
        exam.phaseTicks--;
        if (exam.phaseTicks == 60 || exam.phaseTicks == 40 || exam.phaseTicks == 20) {
            String n = String.valueOf(exam.phaseTicks / 20);
            sendTitle(player, Component.literal(n).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Component.empty(), 0, 18, 2);
            player.playNotifySound(SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
        }
        if (exam.phaseTicks <= 0) {
            startNextWave(exam, player, bw);
        }
    }

    private static void startNextWave(Exam exam, ServerPlayer player, ServerLevel bw) {
        exam.waveIndex++;
        exam.fightTicks = 0;
        exam.phase = Phase.FIGHT;
        spawnWave(bw, exam, player);
        Component sub = (exam.waveIndex == exam.waves.size() - 1 && exam.waves.size() > 1)
                ? Component.translatable("tenseicraft.guild_exam.final_round").withStyle(ChatFormatting.RED, ChatFormatting.BOLD)
                : Component.translatable("tenseicraft.guild_exam.round_sub", exam.waves.get(exam.waveIndex).opponents().size()).withStyle(ChatFormatting.GRAY);
        sendTitle(player, Component.translatable("tenseicraft.guild_exam.round", exam.waveIndex + 1, exam.waves.size())
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), sub, 5, 35, 10);
        exam.bar.setColor(BossEvent.BossBarColor.YELLOW);
    }

    private static void tickFight(Exam exam, ServerPlayer player, ServerLevel bw) {
        exam.fightTicks++;
        if (exam.fightTicks > TIME_LIMIT_TICKS) {
            fail(exam, player, bw, "tenseicraft.guild_exam.fail.timeout");
            return;
        }

        float hp = 0.0F;
        float max = 0.0F;
        boolean anyStanding = false;
        for (UUID id : exam.current) {
            if (exam.yielded.contains(id)) continue;
            Entity e = bw.getEntity(id);
            if (!(e instanceof Mob mob) || !mob.isAlive()) {
                exam.yielded.add(id);
                continue;
            }
            anyStanding = true;
            Double fixed = exam.fixedHp.get(id);
            if (fixed != null && Math.abs(mob.getMaxHealth() - fixed) > 1.0) {
                float ratio = mob.getHealth() / mob.getMaxHealth();
                GuildScaling.setTrueMaxHealth(mob, fixed);
                mob.setHealth(Math.max(1.0F, mob.getMaxHealth() * ratio));
            }
            hp += mob.getHealth();
            max += mob.getMaxHealth();

            if ((exam.fightTicks % 10) == 0 && mob.getTarget() != player) {
                mob.setTarget(player);
            }
            if (exam.champions.contains(id) && !exam.secondWindUsed.contains(id)
                    && mob.getHealth() < mob.getMaxHealth() * 0.5F) {
                exam.secondWindUsed.add(id);
                mob.setHealth(Math.min(mob.getMaxHealth(), mob.getHealth() + mob.getMaxHealth() * 0.15F));
                mob.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 20 * 20, 0));
                mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 20 * 20, 0));
                bw.sendParticles(ParticleTypes.FLAME, mob.getX(), mob.getY() + 1.0, mob.getZ(), 40, 0.5, 0.8, 0.5, 0.06);
                bw.playSound(null, mob.getX(), mob.getY(), mob.getZ(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.0F, 1.3F);
                speak(player, mob.getDisplayName(), Component.translatable("tenseicraft.guild_exam.second_wind"));
            }
        }

        int total = exam.waves.size();
        int remainingSec = Math.max(0, (TIME_LIMIT_TICKS - exam.fightTicks) / 20);
        exam.bar.setName(Component.translatable("tenseicraft.guild_exam.bar.round", exam.waveIndex + 1, total, remainingSec));
        exam.bar.setProgress(max > 0 ? Math.max(0.0F, Math.min(1.0F, hp / max)) : 0.0F);

        if (exam.fightTicks % 240 == 120) {
            cheer(player, bw, false);
        }

        if (!anyStanding) {
            if (exam.waveIndex >= total - 1) {
                pass(exam, player, bw);
            } else {
                exam.phase = Phase.INTERMISSION;
                exam.phaseTicks = 70;
                player.heal(player.getMaxHealth() * 0.25F);
                exam.bar.setColor(BossEvent.BossBarColor.GREEN);
                exam.bar.setProgress(1.0F);
                sendTitle(player, Component.translatable("tenseicraft.guild_exam.round_cleared").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD),
                        Component.translatable("tenseicraft.guild_exam.round_cleared_sub").withStyle(ChatFormatting.GRAY), 5, 40, 10);
                player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8F, 1.3F);
                cheer(player, bw, false);
            }
        }
    }

    private static void tickDiscards(ServerLevel bw, Exam exam) {
        Iterator<Map.Entry<UUID, Integer>> it = exam.discardTimers.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Integer> entry = it.next();
            int left = entry.getValue() - 1;
            if (left > 0) {
                entry.setValue(left);
                continue;
            }
            it.remove();
            discard(bw, entry.getKey());
        }
    }

    // ------------------------------------------------------------------ Resultados

    private static void yieldOpponent(Exam exam, LivingEntity opponent) {
        if (!exam.yielded.add(opponent.getUUID())) return;
        if (opponent instanceof Mob mob) {
            mob.setTarget(null);
            mob.getNavigation().stop();
            mob.setNoAi(true);
        }
        opponent.setInvulnerable(true);
        opponent.removeAllEffects();
        if (opponent.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.WHITE_ASH, opponent.getX(), opponent.getY() + 1.0, opponent.getZ(), 30, 0.4, 0.6, 0.4, 0.02);
            sl.playSound(null, opponent.getX(), opponent.getY(), opponent.getZ(), SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 0.9F, 1.4F);
        }
        exam.discardTimers.put(opponent.getUUID(), 50);
        ServerPlayer player = opponent.getServer() != null ? opponent.getServer().getPlayerList().getPlayer(exam.playerId) : null;
        if (player != null) {
            int line = opponent.getRandom().nextInt(YIELD_LINES);
            speak(player, opponent.getDisplayName(), Component.translatable("tenseicraft.guild_exam.yield." + line));
            player.displayClientMessage(Component.translatable("tenseicraft.guild_exam.opponent_down", opponent.getDisplayName())
                    .withStyle(ChatFormatting.GREEN), true);
        }
    }

    private static void pass(Exam exam, ServerPlayer player, ServerLevel bw) {
        exam.passed = true;
        exam.phase = Phase.ENDING;
        exam.phaseTicks = 120;

        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        int idx = exam.target.getIndex();
        if (data != null) {
            data.setGuildExamClearedRank(Math.max(data.getGuildExamClearedRank(), idx));
            ModNetworking.syncToPlayer(player);
        }

        long tencs = 60L * (idx + 1) * (idx + 1);
        TencEconomyHelper.deposit(player, tencs);
        GuildRanking.award(player, 120 * idx, Component.translatable("tenseicraft.guild_ranking.reason.exam", exam.target.getBadge()));

        exam.bar.setName(Component.translatable("tenseicraft.guild_exam.bar.passed"));
        exam.bar.setColor(BossEvent.BossBarColor.GREEN);
        exam.bar.setProgress(1.0F);

        sendTitle(player, Component.translatable("tenseicraft.guild_exam.passed.title").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                Component.translatable("tenseicraft.guild_exam.passed.subtitle", exam.target.getBadge()), 10, 70, 20);
        player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.0F);
        player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0F, 0.8F);

        BlockPos c = GuildArena.center(exam.slot);
        for (int i = 0; i < 6; i++) {
            double a = Math.toRadians(i * 60.0);
            bw.sendParticles(ParticleTypes.FIREWORK, c.getX() + 0.5 + Math.cos(a) * 10, c.getY() + 6.0, c.getZ() + 0.5 + Math.sin(a) * 10,
                    40, 0.8, 0.8, 0.8, 0.15);
        }
        bw.playSound(null, c.getX() + 0.5, c.getY() + 4, c.getZ() + 0.5, SoundEvents.FIREWORK_ROCKET_TWINKLE, SoundSource.AMBIENT, 2.0F, 1.0F);
        cheer(player, bw, true);
        cheer(player, bw, true);

        player.sendSystemMessage(Component.translatable("tenseicraft.guild_exam.passed.chat", exam.target.getBadge())
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        player.sendSystemMessage(Component.translatable("tenseicraft.guild_exam.passed.reward", WantedPosterItem.formatTencs(tencs)));
        player.sendSystemMessage(Component.translatable("tenseicraft.guild_exam.passed.next"));
    }

    private static void fail(Exam exam, ServerPlayer player, ServerLevel bw, String reasonKey) {
        if (exam.phase == Phase.ENDING) return;
        exam.phase = Phase.ENDING;
        exam.phaseTicks = 80;
        exam.passed = false;

        player.setHealth(Math.max(player.getHealth(), player.getMaxHealth() * 0.5F));
        player.clearFire();
        player.getPersistentData().putLong(TAG_RETRY_AT, player.serverLevel().getGameTime() + RETRY_COOLDOWN_TICKS);

        if (bw != null) {
            for (UUID id : exam.current) {
                if (!exam.yielded.contains(id)) {
                    Entity e = bw.getEntity(id);
                    if (e instanceof Mob mob) {
                        mob.setTarget(null);
                        mob.setNoAi(true);
                        mob.setInvulnerable(true);
                    }
                    exam.discardTimers.put(id, 40);
                }
            }
        }

        exam.bar.setName(Component.translatable("tenseicraft.guild_exam.bar.failed"));
        exam.bar.setColor(BossEvent.BossBarColor.RED);
        sendTitle(player, Component.translatable("tenseicraft.guild_exam.failed.title").withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
                Component.translatable(reasonKey).withStyle(ChatFormatting.GRAY), 10, 60, 20);
        player.playNotifySound(SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 1.0F, 0.8F);
        player.sendSystemMessage(Component.translatable("tenseicraft.guild_exam.failed.chat", Component.translatable(reasonKey),
                RETRY_COOLDOWN_TICKS / 20).withStyle(ChatFormatting.RED));
    }

    private static void finish(Exam exam, ServerPlayer player, ServerLevel bw) {
        cleanup(exam, bw);
        if (ModDimensions.isBetweenWorlds(player.level())) {
            BetweenWorldsDimensionEvents.returnFromBetweenWorlds(player);
        }
        if (exam.passed) {
            player.sendSystemMessage(Component.translatable("tenseicraft.guild_exam.passed.return")
                    .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC));
        }
    }

    private static void abort(Exam exam, ServerLevel bw) {
        cleanup(exam, bw);
    }

    private static void cleanup(Exam exam, ServerLevel bw) {
        ACTIVE.remove(exam.playerId);
        exam.bar.removeAllPlayers();
        List<UUID> all = new ArrayList<>(exam.current);
        all.addAll(exam.discardTimers.keySet());
        for (UUID id : all) {
            OPPONENT_OWNER.remove(id);
            if (bw != null) discard(bw, id);
        }
        for (UUID id : exam.spectators) {
            SPECTATORS.remove(id);
            if (bw != null) discard(bw, id);
        }
        exam.discardTimers.clear();
    }

    private static void discard(ServerLevel bw, UUID id) {
        OPPONENT_OWNER.remove(id);
        Entity e = bw.getEntity(id);
        if (e != null) {
            bw.sendParticles(ParticleTypes.POOF, e.getX(), e.getY() + 0.8, e.getZ(), 12, 0.3, 0.5, 0.3, 0.02);
            e.discard();
        }
    }

    // ------------------------------------------------------------------ Ambientación

    private static void speak(ServerPlayer player, Component speaker, Component line) {
        player.sendSystemMessage(Component.translatable("tenseicraft.npc.adventurer.banter_format", speaker, line));
    }

    private static void cheer(ServerPlayer player, ServerLevel bw, boolean victory) {
        RandomSource random = bw.getRandom();
        String key = victory
                ? "tenseicraft.guild_exam.cheer_win." + random.nextInt(WIN_CHEER_LINES)
                : "tenseicraft.guild_exam.cheer." + random.nextInt(CHEER_LINES);
        Component who = Component.translatable("tenseicraft.guild_exam.spectator_name",
                EXAMINER_NAMES[random.nextInt(EXAMINER_NAMES.length)]).withStyle(ChatFormatting.GRAY);
        speak(player, who, Component.translatable(key, player.getName()));
        bw.playSound(null, player.getX(), player.getY(), player.getZ(),
                victory ? SoundEvents.PLAYER_LEVELUP : SoundEvents.VILLAGER_CELEBRATE, SoundSource.AMBIENT, 0.6F, 1.1F);
    }

    private static void sendTitle(ServerPlayer player, Component title, Component subtitle, int in, int stay, int out) {
        player.connection.send(new ClientboundSetTitlesAnimationPacket(in, stay, out));
        player.connection.send(new ClientboundSetTitleTextPacket(title));
        player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
    }

    // ------------------------------------------------------------------ Reglas de combate

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;
        if (victim.getTags().contains(TAG_SPECTATOR)) {
            event.setCanceled(true);
            return;
        }
        if (!victim.getTags().contains(TAG_EXAMINER)) return;

        UUID owner = OPPONENT_OWNER.get(victim.getUUID());
        Exam exam = owner != null ? ACTIVE.get(owner) : null;
        if (exam == null || exam.phase != Phase.FIGHT || exam.yielded.contains(victim.getUUID())) {
            event.setCanceled(true);
            return;
        }
        Entity src = event.getSource().getEntity();
        if (src == null || !owner.equals(src.getUUID())) {
            // Examen en solitario: ni invocaciones ni otros examinadores cuentan
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamagePre(LivingDamageEvent.Pre event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;

        if (victim.getTags().contains(TAG_EXAMINER)) {
            UUID owner = OPPONENT_OWNER.get(victim.getUUID());
            Exam exam = owner != null ? ACTIVE.get(owner) : null;
            if (exam == null) {
                event.setNewDamage(0.0F);
                return;
            }
            if (event.getNewDamage() >= victim.getHealth()) {
                event.setNewDamage(Math.max(0.0F, victim.getHealth() - 1.0F));
                yieldOpponent(exam, victim);
            }
            return;
        }

        if (victim instanceof ServerPlayer player) {
            Exam exam = ACTIVE.get(player.getUUID());
            if (exam == null) return;
            if (exam.phase != Phase.FIGHT) {
                event.setNewDamage(0.0F);
                return;
            }
            if (event.getNewDamage() >= player.getHealth()) {
                event.setNewDamage(0.0F);
                fail(exam, player, player.serverLevel(), "tenseicraft.guild_exam.fail.defeated");
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;
        if (victim.getTags().contains(TAG_SPECTATOR)) {
            event.setCanceled(true);
            victim.setHealth(victim.getMaxHealth());
            return;
        }
        if (victim.getTags().contains(TAG_EXAMINER)) {
            event.setCanceled(true);
            victim.setHealth(1.0F);
            UUID owner = OPPONENT_OWNER.get(victim.getUUID());
            Exam exam = owner != null ? ACTIVE.get(owner) : null;
            if (exam != null) yieldOpponent(exam, victim);
            return;
        }
        if (victim instanceof ServerPlayer player) {
            Exam exam = ACTIVE.get(player.getUUID());
            if (exam != null) {
                event.setCanceled(true);
                player.setHealth(2.0F);
                fail(exam, player, player.serverLevel(), "tenseicraft.guild_exam.fail.defeated");
            }
        }
    }

    /** Examinadores o público "huérfanos" (p. ej. tras reiniciar el servidor a mitad de examen) no vuelven a aparecer. */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        Entity e = event.getEntity();
        if (e.getTags().contains(TAG_EXAMINER) && !OPPONENT_OWNER.containsKey(e.getUUID())) {
            event.setCanceled(true);
        } else if (e.getTags().contains(TAG_SPECTATOR) && !SPECTATORS.contains(e.getUUID())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Exam exam = ACTIVE.get(player.getUUID());
        if (exam == null) return;
        if (!exam.passed) {
            player.getPersistentData().putLong(TAG_RETRY_AT, player.serverLevel().getGameTime() + RETRY_COOLDOWN_TICKS);
        }
        ServerLevel bw = player.getServer() != null ? player.getServer().getLevel(ModDimensions.BETWEEN_WORLDS_LEVEL) : null;
        abort(exam, bw);
        if (ModDimensions.isBetweenWorlds(player.level())) {
            BetweenWorldsDimensionEvents.returnFromBetweenWorlds(player);
        }
    }

    /** Si alguien entra al mundo parado dentro de un Coliseo sin examen activo, lo devolvemos a casa. */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (ModDimensions.isBetweenWorlds(player.level()) && player.getX() > GuildArena.BASE_X - 200
                && !ACTIVE.containsKey(player.getUUID())) {
            BetweenWorldsDimensionEvents.returnFromBetweenWorlds(player);
        }
    }

    // ------------------------------------------------------------------ Herramientas de prueba

    /** Aprueba el examen pendiente sin combatir (comando de prueba). */
    public static void forcePass(ServerPlayer player) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || data.getRank().isMaxRank()) return;
        data.setGuildExamClearedRank(data.getRank().getNextRank().getIndex());
        ModNetworking.syncToPlayer(player);
    }
}
