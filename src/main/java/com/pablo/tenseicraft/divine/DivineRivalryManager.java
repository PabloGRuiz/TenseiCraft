package com.pablo.tenseicraft.divine;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.GreekGod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.economy.TencEconomyHelper;
import com.pablo.tenseicraft.entities.AdventurerNpcEntity;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.events.DivineHeraldManager;
import com.pablo.tenseicraft.events.ModAttributesHandler;
import com.pablo.tenseicraft.guild.GuildExamManager;
import com.pablo.tenseicraft.guild.GuildScaling;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.world.trial.WarGodTrialManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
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
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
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
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Rivalidades entre dioses. Según tu dios patrón:
 * - Un HERALDO RIVAL puede desafiarte a duelo (no letal). Ganar da Afinidad; perder la resta un poco.
 *   Rezar en el santuario de un dios rival también puede provocar el desafío.
 * - Un HERALDO ALIADO puede descender para ayudarte cuando estás en apuros contra monstruos.
 * Los heraldos son aventureros NPC investidos por su dios.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class DivineRivalryManager {

    private DivineRivalryManager() {}

    public static final String TAG_RIVAL = "TenseiRivalHerald";
    public static final String TAG_ALLY = "TenseiAllyHerald";

    private static final int CHALLENGE_EXPIRY = 40 * 20;
    private static final int DUEL_LIMIT = 150 * 20;
    private static final int ALLY_DURATION = 35 * 20;
    private static final int ALLY_COOLDOWN = 15 * 60 * 20;
    private static final int MIN_AFFINITY = 50;

    private enum DuelPhase { OFFER, COUNTDOWN, FIGHT, END }

    private static final class Duel {
        final UUID playerId;
        final UUID heraldId;
        final GreekGod rivalGod;
        final GreekGod patron;
        final ServerBossEvent bar;
        DuelPhase phase = DuelPhase.OFFER;
        int ticks = CHALLENGE_EXPIRY;
        int fightTicks = 0;

        Duel(UUID playerId, UUID heraldId, GreekGod rivalGod, GreekGod patron, ServerBossEvent bar) {
            this.playerId = playerId;
            this.heraldId = heraldId;
            this.rivalGod = rivalGod;
            this.patron = patron;
            this.bar = bar;
        }
    }

    private record Ally(UUID playerId, GreekGod god, long until) {}

    private static final Map<UUID, Duel> DUELS = new HashMap<>();
    private static final Map<UUID, UUID> HERALD_TO_PLAYER = new HashMap<>();
    private static final Map<UUID, Ally> ALLIES = new HashMap<>();
    private static final Map<UUID, Long> NEXT_RIVAL = new HashMap<>();
    private static final Map<UUID, Long> NEXT_ALLY = new HashMap<>();

    public static boolean isInDuel(UUID playerId) {
        return DUELS.containsKey(playerId);
    }

    private static boolean isBusy(ServerPlayer p) {
        UUID id = p.getUUID();
        return DUELS.containsKey(id)
                || DivineHeraldManager.isBusyWithGod(id)
                || WarGodTrialManager.isInTrial(id)
                || GuildExamManager.isInExam(p);
    }

    // ------------------------------------------------------------------ Programación

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        ServerLevel ow = server.overworld();
        long now = ow.getGameTime();

        if (now % 40 == 0) {
            for (ServerPlayer p : ow.players()) {
                PlayerRpgData data = p.getData(ModAttachments.PLAYER_RPG_DATA);
                if (data == null || !data.hasDivineBlessingUnlocked() || data.getPatronGod() == null
                        || data.getDivineAffinity() < MIN_AFFINITY || !p.isAlive() || p.isSpectator()) continue;
                Long next = NEXT_RIVAL.get(p.getUUID());
                if (next == null) {
                    NEXT_RIVAL.put(p.getUUID(), now + 18000 + p.getRandom().nextInt(18000));
                    continue;
                }
                if (now < next || isBusy(p)) continue;
                NEXT_RIVAL.put(p.getUUID(), now + 30000 + p.getRandom().nextInt(24000));
                List<GreekGod> rivals = DivinePantheon.rivalsOf(data.getPatronGod());
                if (!rivals.isEmpty()) {
                    challenge(p, rivals.get(p.getRandom().nextInt(rivals.size())), false);
                }
            }
        }

        for (Duel d : new ArrayList<>(DUELS.values())) {
            tickDuel(server, d);
        }

        if (now % 10 == 0 && !ALLIES.isEmpty()) {
            tickAllies(server, now);
        }
    }

    // ------------------------------------------------------------------ Desafío

    private static Item weaponFor(GreekGod god, AdventurerRank rank) {
        boolean high = rank.getIndex() >= AdventurerRank.C.getIndex();
        return switch (god) {
            case APOLLO, ARTEMIS -> Items.BOW;
            case ARES, HEPHAESTUS -> high ? Items.DIAMOND_AXE : Items.IRON_AXE;
            case POSEIDON -> Items.TRIDENT;
            default -> high ? Items.DIAMOND_SWORD : Items.IRON_SWORD;
        };
    }

    private static AdventurerNpcEntity spawnHerald(ServerLevel level, BlockPos at, GreekGod god, AdventurerRank rank, String tag, boolean rival) {
        AdventurerNpcEntity adv = ModEntities.ADVENTURER_NPC.get().create(level);
        if (adv == null) return null;
        adv.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        adv.setData(ModAttachments.MOB_RANK, rank.getIndex());
        adv.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null);
        adv.setRank(rank);
        // Heraldos: guerreros (o tanques con escudo, los de Atenea) con el arma de su dios, sin poderes de facción
        adv.setAdventurerClass(god == GreekGod.ATHENA
                ? com.pablo.tenseicraft.entities.AdventurerClass.TANK
                : com.pablo.tenseicraft.entities.AdventurerClass.WARRIOR);
        adv.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(weaponFor(god, rank)));
        adv.setItemSlot(EquipmentSlot.OFFHAND, god == GreekGod.ATHENA ? new ItemStack(Items.SHIELD) : ItemStack.EMPTY);
        adv.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET));
        for (EquipmentSlot slot : EquipmentSlot.values()) adv.setDropChance(slot, 0.0F);
        adv.setCustomName(Component.translatable(rival ? "tenseicraft.rivalry.rival_name" : "tenseicraft.rivalry.ally_name",
                god.getDisplayNameComponent()).withStyle(god.getColor(), ChatFormatting.BOLD));
        adv.setCustomNameVisible(true);
        adv.setPersistenceRequired();
        adv.addTag(tag);
        if (rival) adv.addTag(DivinePowers.TAG_FOE);
        level.addFreshEntity(adv);

        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt != null) {
            bolt.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
            bolt.setVisualOnly(true);
            level.addFreshEntity(bolt);
        }
        level.sendParticles(ParticleTypes.END_ROD, at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, 40, 0.4, 1.0, 0.4, 0.05);
        return adv;
    }

    private static BlockPos nearbySurface(ServerLevel level, ServerPlayer p, double dist) {
        for (int i = 0; i < 12; i++) {
            double a = level.random.nextDouble() * Math.PI * 2;
            int x = p.getBlockX() + (int) Math.round(Math.cos(a) * dist);
            int z = p.getBlockZ() + (int) Math.round(Math.sin(a) * dist);
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (Math.abs(y - p.getBlockY()) <= 4 && level.getFluidState(new BlockPos(x, y - 1, z)).isEmpty()) {
                return new BlockPos(x, y, z);
            }
        }
        return p.blockPosition().offset(2, 0, 2);
    }

    /** Un heraldo rival aparece y desafía al jugador. {@code provoked} = vino de rezar en su santuario. */
    public static boolean challenge(ServerPlayer p, GreekGod rivalGod, boolean provoked) {
        PlayerRpgData data = p.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || data.getPatronGod() == null || isBusy(p) || !p.level().dimension().equals(Level.OVERWORLD)) {
            return false;
        }
        ServerLevel level = p.serverLevel();
        AdventurerRank rank = data.getRank();
        BlockPos at = nearbySurface(level, p, 8);
        AdventurerNpcEntity herald = spawnHerald(level, at, rivalGod, rank, TAG_RIVAL, true);
        if (herald == null) return false;
        herald.setNoAi(true);
        herald.setInvulnerable(true);
        herald.lookAt(p, 180, 180);

        ServerBossEvent bar = new ServerBossEvent(herald.getDisplayName(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
        Duel d = new Duel(p.getUUID(), herald.getUUID(), rivalGod, data.getPatronGod(), bar);
        DUELS.put(p.getUUID(), d);
        HERALD_TO_PLAYER.put(herald.getUUID(), p.getUUID());

        p.sendSystemMessage(rivalGod.getChatPrefix().append(Component.translatable(
                provoked ? "tenseicraft.rivalry.challenge_provoked" : "tenseicraft.rivalry.challenge",
                data.getPatronGod().getDisplayNameComponent()).withStyle(ChatFormatting.RED)));
        MutableComponent accept = Component.translatable("tenseicraft.rivalry.accept_btn").withStyle(s -> s
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/tc god duel accept"))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("tenseicraft.rivalry.accept_hover"))));
        MutableComponent decline = Component.translatable("tenseicraft.rivalry.decline_btn").withStyle(s -> s
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/tc god duel decline"))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("tenseicraft.rivalry.decline_hover"))));
        p.sendSystemMessage(accept.append(Component.literal("   ")).append(decline));
        level.playSound(null, at, SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 0.6F, 1.6F);
        return true;
    }

    public static boolean accept(ServerPlayer p) {
        Duel d = DUELS.get(p.getUUID());
        if (d == null || d.phase != DuelPhase.OFFER) {
            p.sendSystemMessage(Component.translatable("tenseicraft.rivalry.no_challenge").withStyle(ChatFormatting.GRAY));
            return false;
        }
        Entity e = p.serverLevel().getEntity(d.heraldId);
        if (!(e instanceof AdventurerNpcEntity herald)) {
            endDuel(p.server, d);
            return false;
        }
        PlayerRpgData data = p.getData(ModAttachments.PLAYER_RPG_DATA);
        AdventurerRank rank = data == null ? AdventurerRank.F : data.getRank();
        GuildScaling.apply(herald, p, rank, 22.0, 0.075);
        AttributeInstance armor = herald.getAttribute(Attributes.ARMOR);
        if (armor != null) armor.setBaseValue(armor.getBaseValue() + 2.0);
        d.phase = DuelPhase.COUNTDOWN;
        d.ticks = 60;
        d.bar.addPlayer(p);
        p.sendSystemMessage(d.rivalGod.getChatPrefix().append(Component.translatable("tenseicraft.rivalry.accepted").withStyle(ChatFormatting.RED)));
        return true;
    }

    public static boolean decline(ServerPlayer p) {
        Duel d = DUELS.get(p.getUUID());
        if (d == null || d.phase != DuelPhase.OFFER) {
            p.sendSystemMessage(Component.translatable("tenseicraft.rivalry.no_challenge").withStyle(ChatFormatting.GRAY));
            return false;
        }
        p.sendSystemMessage(d.rivalGod.getChatPrefix().append(Component.translatable("tenseicraft.rivalry.declined",
                d.patron.getDisplayNameComponent()).withStyle(ChatFormatting.GRAY)));
        endDuel(p.server, d);
        return true;
    }

    private static void tickDuel(MinecraftServer server, Duel d) {
        ServerPlayer p = server.getPlayerList().getPlayer(d.playerId);
        ServerLevel ow = server.overworld();
        Entity e = ow.getEntity(d.heraldId);
        if (p == null || !(e instanceof AdventurerNpcEntity herald) || !herald.isAlive()) {
            endDuel(server, d);
            return;
        }
        d.ticks--;
        switch (d.phase) {
            case OFFER -> {
                herald.lookAt(p, 30, 30);
                if (d.ticks <= 0 || herald.distanceToSqr(p) > 48 * 48) {
                    p.sendSystemMessage(d.rivalGod.getChatPrefix().append(Component.translatable("tenseicraft.rivalry.expired")
                            .withStyle(ChatFormatting.GRAY)));
                    endDuel(server, d);
                }
            }
            case COUNTDOWN -> {
                if (d.ticks == 40 || d.ticks == 20) {
                    p.displayClientMessage(Component.literal(String.valueOf(d.ticks / 20 + 1)).withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
                    p.playNotifySound(SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
                }
                if (d.ticks <= 0) {
                    d.phase = DuelPhase.FIGHT;
                    herald.setNoAi(false);
                    herald.setInvulnerable(false);
                    herald.setTarget(p);
                    p.displayClientMessage(Component.translatable("tenseicraft.rivalry.fight").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
                    ow.playSound(null, herald.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 0.7F, 1.4F);
                }
            }
            case FIGHT -> {
                d.fightTicks++;
                d.bar.setProgress(Math.max(0.0F, herald.getHealth() / herald.getMaxHealth()));
                if (d.fightTicks % 10 == 0 && herald.getTarget() != p) herald.setTarget(p);
                if (d.fightTicks % 170 == 0) DivinePowers.castSignature(d.rivalGod, herald, p);
                if (d.fightTicks > DUEL_LIMIT) {
                    p.sendSystemMessage(d.rivalGod.getChatPrefix().append(Component.translatable("tenseicraft.rivalry.draw")
                            .withStyle(ChatFormatting.GRAY)));
                    endDuel(server, d);
                } else if (herald.distanceToSqr(p) > 40 * 40 || !p.level().dimension().equals(Level.OVERWORLD)) {
                    resolve(p, herald, d, false, "tenseicraft.rivalry.fled");
                }
            }
            case END -> {
                if (d.ticks <= 0) endDuel(server, d);
            }
        }
    }

    private static void resolve(ServerPlayer p, AdventurerNpcEntity herald, Duel d, boolean won, String key) {
        d.phase = DuelPhase.END;
        d.ticks = 50;
        herald.setTarget(null);
        herald.setNoAi(true);
        herald.setInvulnerable(true);
        PlayerRpgData data = p.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null) return;
        int prev = data.getDivineAffinity();
        if (won) {
            int r = data.getRank().getIndex();
            int next = data.addDivineAffinity(15);
            com.pablo.tenseicraft.quests.AdventurerPath.count(p, "rival_wins");
            int xp = 200 + 100 * r;
            long tencs = 30L * (r + 1);
            data.addRpgXp(p, xp);
            TencEconomyHelper.deposit(p, tencs);
            p.sendSystemMessage(d.rivalGod.getChatPrefix().append(Component.translatable("tenseicraft.rivalry.won_quote",
                    d.patron.getDisplayNameComponent()).withStyle(ChatFormatting.YELLOW)));
            p.sendSystemMessage(d.patron.getChatPrefix().append(Component.translatable("tenseicraft.rivalry.won_patron")
                    .withStyle(ChatFormatting.GOLD)));
            p.sendSystemMessage(Component.translatable("tenseicraft.divine.reward_line", prev, next,
                    PlayerRpgData.MAX_DIVINE_AFFINITY, xp, tencs));
            DivineHeraldManager.notifyAffinityMilestones(p, d.patron, prev, next);
            p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0F, 1.2F);
        } else {
            int next = data.addDivineAffinity(-5);
            p.sendSystemMessage(d.rivalGod.getChatPrefix().append(Component.translatable(key).withStyle(ChatFormatting.RED)));
            p.sendSystemMessage(Component.translatable("tenseicraft.rivalry.lost_penalty", prev, next).withStyle(ChatFormatting.GRAY));
        }
        ModAttributesHandler.updatePlayerAttributes(p);
        ModNetworking.syncToPlayer(p);
    }

    private static void endDuel(MinecraftServer server, Duel d) {
        DUELS.remove(d.playerId);
        HERALD_TO_PLAYER.remove(d.heraldId);
        d.bar.removeAllPlayers();
        ServerLevel ow = server.overworld();
        Entity e = ow.getEntity(d.heraldId);
        if (e != null) {
            ow.sendParticles(ParticleTypes.END_ROD, e.getX(), e.getY() + 1, e.getZ(), 30, 0.3, 0.8, 0.3, 0.08);
            e.discard();
        }
    }

    // ------------------------------------------------------------------ Aliados

    private static void tickAllies(MinecraftServer server, long now) {
        ServerLevel ow = server.overworld();
        for (Map.Entry<UUID, Ally> en : new ArrayList<>(ALLIES.entrySet())) {
            Entity e = ow.getEntity(en.getKey());
            Ally a = en.getValue();
            ServerPlayer p = server.getPlayerList().getPlayer(a.playerId());
            if (!(e instanceof AdventurerNpcEntity herald) || !herald.isAlive() || p == null || now > a.until()
                    || herald.distanceToSqr(p) > 64 * 64) {
                if (e != null) {
                    ow.sendParticles(ParticleTypes.END_ROD, e.getX(), e.getY() + 1, e.getZ(), 25, 0.3, 0.8, 0.3, 0.08);
                    e.discard();
                }
                ALLIES.remove(en.getKey());
                continue;
            }
            LivingEntity tgt = herald.getTarget();
            if (tgt == null || !tgt.isAlive() || tgt instanceof ServerPlayer) {
                Mob best = null;
                double bd = Double.MAX_VALUE;
                for (Mob m : ow.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(14),
                        m -> m.isAlive() && (m instanceof Enemy || m.getTarget() == p) && !m.getTags().contains(TAG_ALLY))) {
                    double dd = m.distanceToSqr(p);
                    if (dd < bd) {
                        bd = dd;
                        best = m;
                    }
                }
                herald.setTarget(best);
                if (best == null && herald.distanceToSqr(p) > 6 * 6) {
                    herald.getNavigation().moveTo(p, 1.1);
                }
            }
        }
    }

    private static void summonAlly(ServerPlayer p, GreekGod allyGod) {
        ServerLevel level = p.serverLevel();
        PlayerRpgData data = p.getData(ModAttachments.PLAYER_RPG_DATA);
        AdventurerRank rank = data == null ? AdventurerRank.F : data.getRank();
        BlockPos at = nearbySurface(level, p, 3);
        AdventurerNpcEntity herald = spawnHerald(level, at, allyGod, rank, TAG_ALLY, false);
        if (herald == null) return;
        herald.setInvulnerable(true);
        AttributeInstance dmg = herald.getAttribute(Attributes.ATTACK_DAMAGE);
        if (dmg != null) dmg.setBaseValue(GuildScaling.rankBaseDamage(rank) * 1.6);
        ALLIES.put(herald.getUUID(), new Ally(p.getUUID(), allyGod, level.getGameTime() + ALLY_DURATION));

        p.heal(p.getMaxHealth() * 0.25F);
        p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 1));
        DivineShrineManager.applyShrineBoon(p, allyGod, 600);
        p.sendSystemMessage(allyGod.getChatPrefix().append(Component.translatable("tenseicraft.rivalry.ally_arrives",
                data != null && data.getPatronGod() != null ? data.getPatronGod().getDisplayNameComponent() : Component.empty())
                .withStyle(ChatFormatting.AQUA)));
        level.playSound(null, at, SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.0F, 1.3F);
    }

    // ------------------------------------------------------------------ Reglas de combate

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;
        if (victim.getTags().contains(TAG_ALLY)) {
            event.setCanceled(true);
            return;
        }
        if (victim.getTags().contains(TAG_RIVAL)) {
            UUID owner = HERALD_TO_PLAYER.get(victim.getUUID());
            Duel d = owner == null ? null : DUELS.get(owner);
            Entity src = event.getSource().getEntity();
            if (d == null || d.phase != DuelPhase.FIGHT || src == null || !src.getUUID().equals(d.playerId)) {
                event.setCanceled(true);
            }
            return;
        }
        // El aliado no puede herir al jugador (proyectiles perdidos)
        Entity src = event.getSource().getEntity();
        if (victim instanceof ServerPlayer && src != null && src.getTags().contains(TAG_ALLY)) {
            event.setCanceled(true);
        }
        if (src instanceof Projectile proj && proj.getOwner() != null && proj.getOwner().getTags().contains(TAG_ALLY)
                && victim instanceof ServerPlayer) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamagePre(LivingDamageEvent.Pre event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;

        // Heraldo rival: se rinde a 1 de vida
        if (victim instanceof AdventurerNpcEntity herald && herald.getTags().contains(TAG_RIVAL)) {
            UUID owner = HERALD_TO_PLAYER.get(herald.getUUID());
            Duel d = owner == null ? null : DUELS.get(owner);
            if (d != null && d.phase == DuelPhase.FIGHT && event.getNewDamage() >= herald.getHealth()) {
                event.setNewDamage(Math.max(0.0F, herald.getHealth() - 1.0F));
                ServerPlayer p = herald.getServer() == null ? null : herald.getServer().getPlayerList().getPlayer(owner);
                if (p != null) resolve(p, herald, d, true, "");
            }
            return;
        }

        if (!(victim instanceof ServerPlayer p)) return;
        Duel d = DUELS.get(p.getUUID());
        Entity src = event.getSource().getEntity();
        if (d != null && d.phase == DuelPhase.FIGHT && src != null && src.getUUID().equals(d.heraldId)
                && event.getNewDamage() >= p.getHealth() + p.getAbsorptionAmount()) {
            event.setNewDamage(Math.max(0.0F, p.getHealth() - 1.0F));
            if (src instanceof AdventurerNpcEntity herald) resolve(p, herald, d, false, "tenseicraft.rivalry.lost_quote");
            return;
        }

        // Heraldo aliado al rescate
        if (!(src instanceof Mob attacker) || !(attacker instanceof Enemy || attacker.getTarget() == p)) return;
        float after = p.getHealth() - event.getNewDamage();
        if (after > p.getMaxHealth() * 0.35F || after <= 0) return;
        PlayerRpgData data = p.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || !data.hasDivineBlessingUnlocked() || data.getPatronGod() == null || data.getDivineAffinity() < MIN_AFFINITY) return;
        if (!p.level().dimension().equals(Level.OVERWORLD) || isBusy(p)) return;
        long now = p.serverLevel().getGameTime();
        if (NEXT_ALLY.getOrDefault(p.getUUID(), 0L) > now) return;
        NEXT_ALLY.put(p.getUUID(), now + 1200);
        if (p.getRandom().nextFloat() > 0.4F) return;
        List<GreekGod> allies = DivinePantheon.alliesOf(data.getPatronGod());
        if (allies.isEmpty()) return;
        NEXT_ALLY.put(p.getUUID(), now + ALLY_COOLDOWN);
        summonAlly(p, allies.get(p.getRandom().nextInt(allies.size())));
    }

    @SubscribeEvent
    public static void onPlayerDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            Duel d = DUELS.get(p.getUUID());
            if (d != null) endDuel(p.server, d);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Duel d = DUELS.get(p.getUUID());
        if (d != null) endDuel(p.server, d);
        for (Map.Entry<UUID, Ally> en : new ArrayList<>(ALLIES.entrySet())) {
            if (en.getValue().playerId().equals(p.getUUID())) {
                Entity e = p.serverLevel().getEntity(en.getKey());
                if (e != null) e.discard();
                ALLIES.remove(en.getKey());
            }
        }
    }

    /** Heraldos huérfanos tras un reinicio: se desvanecen al cargar. */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || event.loadedFromDisk() == false) return;
        Entity e = event.getEntity();
        if ((e.getTags().contains(TAG_RIVAL) && !HERALD_TO_PLAYER.containsKey(e.getUUID()))
                || (e.getTags().contains(TAG_ALLY) && !ALLIES.containsKey(e.getUUID()))) {
            event.setCanceled(true);
        }
    }

    /** Test: fuerza un desafío o un aliado. */
    public static boolean testRival(ServerPlayer p) {
        PlayerRpgData data = p.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || data.getPatronGod() == null) return false;
        List<GreekGod> rivals = DivinePantheon.rivalsOf(data.getPatronGod());
        return !rivals.isEmpty() && challenge(p, rivals.get(p.getRandom().nextInt(rivals.size())), false);
    }

    public static boolean testAlly(ServerPlayer p) {
        PlayerRpgData data = p.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || data.getPatronGod() == null) return false;
        List<GreekGod> allies = DivinePantheon.alliesOf(data.getPatronGod());
        if (allies.isEmpty()) return false;
        summonAlly(p, allies.get(p.getRandom().nextInt(allies.size())));
        return true;
    }
}
