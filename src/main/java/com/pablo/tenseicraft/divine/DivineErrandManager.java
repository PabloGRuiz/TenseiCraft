package com.pablo.tenseicraft.divine;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.GreekGod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.economy.TencEconomyHelper;
import com.pablo.tenseicraft.events.DivineHeraldManager;
import com.pablo.tenseicraft.events.ModAttributesHandler;
import com.pablo.tenseicraft.guild.GuildScaling;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.quests.PlayerQuestData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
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
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Encargos divinos nuevos que reparte el llamado del Heraldo:
 * - DEFENSA: proteger el Altar de un Santuario contra oleadas de profanadores.
 * - OFRENDA: llevar los presentes que pide tu dios a cualquier Santuario.
 * - PRUEBA: la Prueba de la Reliquia (300) o del Avatar (500), delegada a {@link DivineTrialManager}.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class DivineErrandManager {

    private DivineErrandManager() {}

    public static final String MARKER_OFFERING = "divine:offering";
    public static final String MARKER_DEFENSE = "divine:defense";
    public static final String TAG_RAIDER = "TenseiShrineRaider";

    public static final int AFFINITY_DEFENSE = 30;
    public static final int AFFINITY_OFFERING = 20;
    public static final int AFFINITY_OFFERING_BONUS = 10;
    private static final int OFFERING_TICKS = 36000; // 30 minutos
    private static final int SHRINE_SEARCH_CHUNKS = 64;

    public enum Kind { HUNT, DEFENSE, OFFERING, TRIAL }

    /** Punto de regreso tras un encargo. */
    public record ReturnPoint(ResourceKey<Level> dim, double x, double y, double z, float yRot, float xRot) {
        public void teleport(ServerPlayer player) {
            MinecraftServer server = player.getServer();
            if (server == null) return;
            ServerLevel lvl = server.getLevel(dim);
            if (lvl == null) lvl = server.overworld();
            player.teleportTo(lvl, x, y, z, Set.of(), yRot, xRot);
            player.resetFallDistance();
        }
    }

    public static Kind chooseKind(ServerPlayer player) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data != null && data.getPendingDivineTrial() > 0) return Kind.TRIAL;
        float r = player.getRandom().nextFloat();
        if (r < 0.40F) return Kind.HUNT;
        if (r < 0.70F) return Kind.DEFENSE;
        return Kind.OFFERING;
    }

    /** Lanza el encargo elegido tras la audiencia. Devuelve false si no se pudo (se cae a la cacería clásica). */
    public static boolean launch(ServerPlayer player, GreekGod god, Kind kind, ReturnPoint ret) {
        return switch (kind) {
            case TRIAL -> {
                PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
                int stage = data == null ? 0 : data.getPendingDivineTrial();
                yield stage > 0 && DivineTrialManager.start(player, god, stage, ret);
            }
            case DEFENSE -> startDefense(player, god, ret);
            case OFFERING -> startOffering(player, god, ret);
            case HUNT -> false;
        };
    }

    // ================================================================== DEFENSA DEL SANTUARIO

    private enum Phase { PREP, WAVE, BREAK, WON, LOST }

    private static final class Defense {
        final UUID playerId;
        final GreekGod god;
        final GreekGod shrineGod;
        final BlockPos altar;
        final ReturnPoint ret;
        final int totalWaves;
        final Set<UUID> mobs = new HashSet<>();
        final ServerBossEvent bar;
        Phase phase = Phase.PREP;
        int phaseTicks = 100;
        int wave = -1;
        float integrity = 100.0F;

        Defense(UUID playerId, GreekGod god, GreekGod shrineGod, BlockPos altar, ReturnPoint ret, int totalWaves, ServerBossEvent bar) {
            this.playerId = playerId;
            this.god = god;
            this.shrineGod = shrineGod;
            this.altar = altar;
            this.ret = ret;
            this.totalWaves = totalWaves;
            this.bar = bar;
        }
    }

    private static final Map<UUID, Defense> DEFENSES = new HashMap<>();

    public static boolean isBusy(UUID playerId) {
        return DEFENSES.containsKey(playerId);
    }

    private static boolean startDefense(ServerPlayer player, GreekGod god, ReturnPoint ret) {
        MinecraftServer server = player.getServer();
        if (server == null) return false;
        ServerLevel ow = server.overworld();
        BlockPos approx = DivineShrineManager.locateNearest(ow, BlockPos.containing(ret.x(), ret.y(), ret.z()), SHRINE_SEARCH_CHUNKS);
        if (approx == null) return false;
        BlockPos altar = DivineShrineManager.resolveAltar(ow, approx);
        GreekGod shrineGod = DivineShrineManager.godAt(ow, altar);

        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        int rankIdx = data == null ? 0 : data.getRank().getIndex();
        int waves = rankIdx >= AdventurerRank.C.getIndex() ? 4 : 3;

        ServerBossEvent bar = new ServerBossEvent(Component.translatable("tenseicraft.divine.defense.bar",
                shrineGod.getDisplayNameComponent(), 100), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.NOTCHED_10);
        bar.addPlayer(player);

        Defense d = new Defense(player.getUUID(), god, shrineGod, altar, ret, waves, bar);
        DEFENSES.put(player.getUUID(), d);

        player.teleportTo(ow, altar.getX() + 0.5, altar.getY(), altar.getZ() + 3.5, Set.of(), 180.0F, 10.0F);
        player.resetFallDistance();
        ow.playSound(null, altar, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);

        PlayerQuestData q = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (q != null) {
            q.setQuestTargetPos(MARKER_DEFENSE, altar);
            ModNetworking.syncQuestsToPlayer(player);
        }

        player.sendSystemMessage(Component.empty());
        player.sendSystemMessage(god.getChatPrefix().append(Component.translatable(
                shrineGod == god ? "tenseicraft.divine.defense.intro_own" : "tenseicraft.divine.defense.intro_other",
                shrineGod.getDisplayNameComponent()).withStyle(ChatFormatting.GOLD)));
        player.sendSystemMessage(Component.translatable("tenseicraft.divine.defense.rules", waves).withStyle(ChatFormatting.GRAY));
        return true;
    }

    private static List<EntityType<? extends Mob>> raiderPool(int rankIdx) {
        List<EntityType<? extends Mob>> pool = new ArrayList<>(List.of(EntityType.ZOMBIE, EntityType.SKELETON, EntityType.HUSK, EntityType.SPIDER));
        if (rankIdx >= AdventurerRank.D.getIndex()) {
            pool.add(EntityType.VINDICATOR);
            pool.add(EntityType.PILLAGER);
        }
        if (rankIdx >= AdventurerRank.B.getIndex()) {
            pool.add(EntityType.WITCH);
            pool.add(EntityType.WITHER_SKELETON);
        }
        return pool;
    }

    private static void spawnDefenseWave(ServerPlayer player, ServerLevel ow, Defense d) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        AdventurerRank rank = data == null ? AdventurerRank.F : data.getRank();
        List<EntityType<? extends Mob>> pool = raiderPool(rank.getIndex());
        boolean last = d.wave == d.totalWaves - 1;
        int count = 3 + d.wave * 2;

        for (int i = 0; i < count + (last ? 1 : 0); i++) {
            boolean champion = last && i == count;
            EntityType<? extends Mob> type = champion ? EntityType.VINDICATOR : pool.get(ow.random.nextInt(pool.size()));
            BlockPos at = ringSurface(ow, d.altar, 15 + ow.random.nextInt(4));
            Mob mob = type.create(ow);
            if (mob == null) continue;
            mob.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, ow.random.nextFloat() * 360F, 0);
            mob.finalizeSpawn(ow, ow.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null);
            if (mob instanceof Zombie && mob.getMainHandItem().isEmpty()) {
                mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
            }
            if (champion) {
                mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_AXE));
            }
            for (EquipmentSlot slot : EquipmentSlot.values()) mob.setDropChance(slot, 0.0F);
            mob.setPersistenceRequired();
            mob.addTag(DivinePowers.TAG_FOE);
            mob.addTag(TAG_RAIDER);
            mob.getPersistentData().putBoolean("RpgMobScaled", true);
            mob.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 20 * 600, 0, false, false));
            MutableComponent name = Component.translatable(champion ? "tenseicraft.divine.defense.champion" : "tenseicraft.divine.defense.raider")
                    .withStyle(champion ? ChatFormatting.DARK_RED : ChatFormatting.RED);
            mob.setCustomName(name);
            mob.setCustomNameVisible(champion);
            ow.addFreshEntity(mob);
            if (champion) {
                AdventurerRank up = AdventurerRank.fromIndex(Math.min(AdventurerRank.A.getIndex(), rank.getIndex() + 1));
                GuildScaling.apply(mob, player, up, 16.0, 0.07);
                AttributeInstance sc = mob.getAttribute(Attributes.SCALE);
                if (sc != null) sc.setBaseValue(1.25);
            } else {
                GuildScaling.apply(mob, player, rank, 5.0, 0.045);
            }
            d.mobs.add(mob.getUUID());
            ow.sendParticles(ParticleTypes.PORTAL, at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, 30, 0.4, 0.8, 0.4, 0.3);
        }
        ow.playSound(null, d.altar, SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 0.9F, 1.2F);
        player.displayClientMessage(Component.translatable("tenseicraft.divine.defense.wave", d.wave + 1, d.totalWaves)
                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
    }

    static BlockPos ringSurface(ServerLevel level, BlockPos center, int radius) {
        double a = level.random.nextDouble() * Math.PI * 2;
        int x = center.getX() + (int) Math.round(Math.cos(a) * radius);
        int z = center.getZ() + (int) Math.round(Math.sin(a) * radius);
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        return new BlockPos(x, y, z);
    }

    private static void tickDefense(MinecraftServer server, Defense d) {
        ServerPlayer player = server.getPlayerList().getPlayer(d.playerId);
        ServerLevel ow = server.overworld();
        if (player == null) {
            endDefense(server, d, false);
            return;
        }
        d.phaseTicks--;

        if (d.phase == Phase.WON || d.phase == Phase.LOST) {
            if (d.phaseTicks % 20 == 0 && d.phaseTicks > 0) {
                player.displayClientMessage(Component.translatable("tenseicraft.herald.errand.returning_countdown", d.phaseTicks / 20), true);
            }
            if (d.phaseTicks <= 0) {
                endDefense(server, d, true);
            }
            return;
        }

        if (!player.level().dimension().equals(Level.OVERWORLD)
                || player.distanceToSqr(Vec3.atCenterOf(d.altar)) > 56.0 * 56.0) {
            loseDefense(player, ow, d, "tenseicraft.divine.defense.fail.left");
            return;
        }

        switch (d.phase) {
            case PREP, BREAK -> {
                if (d.phaseTicks % 20 == 0 && d.phaseTicks > 0) {
                    player.displayClientMessage(Component.translatable("tenseicraft.divine.defense.next_wave", d.phaseTicks / 20)
                            .withStyle(ChatFormatting.YELLOW), true);
                }
                if (d.phaseTicks <= 0) {
                    d.wave++;
                    d.phase = Phase.WAVE;
                    spawnDefenseWave(player, ow, d);
                }
            }
            case WAVE -> {
                if (ow.getGameTime() % 20 != 0) break;
                int defiling = 0;
                d.mobs.removeIf(id -> {
                    Entity e = ow.getEntity(id);
                    return !(e instanceof Mob m) || !m.isAlive();
                });
                for (UUID id : d.mobs) {
                    if (!(ow.getEntity(id) instanceof Mob m)) continue;
                    double toPlayer = m.distanceToSqr(player);
                    double dx = m.getX() - (d.altar.getX() + 0.5);
                    double dz = m.getZ() - (d.altar.getZ() + 0.5);
                    double toAltar = dx * dx + dz * dz;
                    if (toAltar < 3.2 * 3.2 && Math.abs(m.getY() - d.altar.getY()) < 3.5) {
                        defiling++;
                        ow.sendParticles(ParticleTypes.SMOKE, d.altar.getX() + 0.5, d.altar.getY() + 1.2, d.altar.getZ() + 0.5, 8, 0.3, 0.3, 0.3, 0.02);
                    }
                    if (toPlayer < 8.0 * 8.0) {
                        m.setTarget(player);
                    } else {
                        m.setTarget(null);
                        m.getNavigation().moveTo(d.altar.getX() + 0.5, d.altar.getY(), d.altar.getZ() + 0.5, 1.0);
                    }
                }
                if (defiling > 0) {
                    d.integrity = Math.max(0.0F, d.integrity - 2.5F * defiling);
                    ow.playSound(null, d.altar, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, SoundSource.HOSTILE, 0.5F, 1.4F);
                    player.displayClientMessage(Component.translatable("tenseicraft.divine.defense.defiled", defiling)
                            .withStyle(ChatFormatting.DARK_RED), true);
                }
                d.bar.setProgress(d.integrity / 100.0F);
                d.bar.setName(Component.translatable("tenseicraft.divine.defense.bar_wave", d.shrineGod.getDisplayNameComponent(),
                        Math.round(d.integrity), d.wave + 1, d.totalWaves, d.mobs.size()));
                if (d.integrity <= 0.0F) {
                    loseDefense(player, ow, d, "tenseicraft.divine.defense.fail.defiled");
                } else if (d.mobs.isEmpty()) {
                    if (d.wave >= d.totalWaves - 1) {
                        winDefense(player, ow, d);
                    } else {
                        d.phase = Phase.BREAK;
                        d.phaseTicks = 80;
                        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 80, 1));
                    }
                }
            }
            default -> {
            }
        }
    }

    private static void winDefense(ServerPlayer player, ServerLevel ow, Defense d) {
        d.phase = Phase.WON;
        d.phaseTicks = 160;
        d.bar.setColor(BossEvent.BossBarColor.GREEN);
        d.bar.setProgress(1.0F);
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data != null) {
            int r = data.getRank().getIndex();
            int prev = data.getDivineAffinity();
            int next = data.addDivineAffinity(AFFINITY_DEFENSE);
            com.pablo.tenseicraft.quests.AdventurerPath.count(player, "herald_errands");
            int xp = 150 + 80 * r;
            data.addRpgXp(player, xp);
            long tencs = 40L * (r + 1);
            TencEconomyHelper.deposit(player, tencs);
            ModAttributesHandler.updatePlayerAttributes(player);
            ModNetworking.syncToPlayer(player);
            player.sendSystemMessage(Component.empty());
            player.sendSystemMessage(d.god.getChatPrefix().append(Component.translatable("tenseicraft.divine.defense.won",
                    d.shrineGod.getDisplayNameComponent()).withStyle(ChatFormatting.GOLD)));
            player.sendSystemMessage(Component.translatable("tenseicraft.divine.reward_line", prev, next,
                    PlayerRpgData.MAX_DIVINE_AFFINITY, xp, tencs));
            DivineHeraldManager.notifyAffinityMilestones(player, d.god, prev, next);
        }
        ow.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, d.altar.getX() + 0.5, d.altar.getY() + 1.5, d.altar.getZ() + 0.5, 80, 1.0, 1.5, 1.0, 0.4);
        ow.playSound(null, d.altar, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.0F);
    }

    private static void loseDefense(ServerPlayer player, ServerLevel ow, Defense d, String reasonKey) {
        d.phase = Phase.LOST;
        d.phaseTicks = 100;
        d.bar.setColor(BossEvent.BossBarColor.RED);
        discardAll(ow, d.mobs);
        player.sendSystemMessage(d.god.getChatPrefix().append(Component.translatable(reasonKey).withStyle(ChatFormatting.RED)));
        ow.playSound(null, d.altar, SoundEvents.WITHER_DEATH, SoundSource.PLAYERS, 0.4F, 1.4F);
    }

    private static void endDefense(MinecraftServer server, Defense d, boolean teleport) {
        DEFENSES.remove(d.playerId);
        d.bar.removeAllPlayers();
        discardAll(server.overworld(), d.mobs);
        ServerPlayer player = server.getPlayerList().getPlayer(d.playerId);
        if (player != null) {
            PlayerQuestData q = player.getData(ModAttachments.PLAYER_QUEST_DATA);
            if (q != null) {
                q.clearQuestTargetPos(MARKER_DEFENSE);
                ModNetworking.syncQuestsToPlayer(player);
            }
            if (teleport && player.isAlive()) {
                d.ret.teleport(player);
                player.sendSystemMessage(Component.translatable("tenseicraft.herald.returned_safely"));
            }
        }
    }

    private static void discardAll(ServerLevel level, Set<UUID> ids) {
        for (UUID id : ids) {
            Entity e = level.getEntity(id);
            if (e != null) {
                level.sendParticles(ParticleTypes.POOF, e.getX(), e.getY() + 0.5, e.getZ(), 10, 0.3, 0.4, 0.3, 0.02);
                e.discard();
            }
        }
        ids.clear();
    }

    /** /tc god return: vuelve al instante si la defensa ya terminó. */
    public static boolean returnNow(ServerPlayer player) {
        Defense d = DEFENSES.get(player.getUUID());
        if (d == null || (d.phase != Phase.WON && d.phase != Phase.LOST)) return false;
        endDefense(player.server, d, true);
        return true;
    }

    /** /tc god abandon durante una defensa. */
    public static boolean abandon(ServerPlayer player) {
        Defense d = DEFENSES.get(player.getUUID());
        if (d == null) return false;
        endDefense(player.server, d, true);
        player.sendSystemMessage(Component.translatable("tenseicraft.herald.errand.abandoned"));
        return true;
    }

    // ================================================================== OFRENDA

    private static boolean startOffering(ServerPlayer player, GreekGod god, ReturnPoint ret) {
        MinecraftServer server = player.getServer();
        if (server == null) return false;
        ServerLevel ow = server.overworld();
        BlockPos shrine = DivineShrineManager.locateNearest(ow, BlockPos.containing(ret.x(), ret.y(), ret.z()), SHRINE_SEARCH_CHUNKS);
        if (shrine == null) return false;

        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null) return false;
        int rankIdx = data.getRank().getIndex();

        CompoundTag tag = new CompoundTag();
        tag.putString("God", god.getId());
        tag.putLong("Expire", ow.getGameTime() + OFFERING_TICKS);
        ListTag items = new ListTag();
        for (DivinePantheon.OfferingItem oi : DivinePantheon.offering(god)) {
            CompoundTag it = new CompoundTag();
            it.putString("Id", BuiltInRegistries.ITEM.getKey(oi.item()).toString());
            it.putInt("Count", DivinePantheon.scaledCount(oi, rankIdx));
            items.add(it);
        }
        tag.put("Items", items);
        data.setDivineOffering(tag);

        ret.teleport(player);

        PlayerQuestData q = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (q != null) {
            q.setQuestTargetPos(MARKER_OFFERING, shrine);
            ModNetworking.syncQuestsToPlayer(player);
        }
        ModNetworking.syncToPlayer(player);

        player.sendSystemMessage(Component.empty());
        player.sendSystemMessage(god.getChatPrefix().append(Component.translatable("tenseicraft.divine.offering.intro")
                .withStyle(ChatFormatting.GOLD)));
        player.sendSystemMessage(Component.translatable("tenseicraft.divine.offering.list", describeItems(tag)));
        player.sendSystemMessage(Component.translatable("tenseicraft.divine.offering.where", shrine.getX(), shrine.getZ(),
                god.getDisplayNameComponent(), OFFERING_TICKS / 1200));
        player.sendSystemMessage(Component.empty());
        return true;
    }

    private static MutableComponent describeItems(CompoundTag tag) {
        MutableComponent out = Component.empty();
        ListTag items = tag.getList("Items", Tag.TAG_COMPOUND);
        for (int i = 0; i < items.size(); i++) {
            CompoundTag it = items.getCompound(i);
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(it.getString("Id")));
            if (i > 0) out.append(Component.literal(", ").withStyle(ChatFormatting.GRAY));
            out.append(Component.literal(it.getInt("Count") + "× ").withStyle(ChatFormatting.WHITE))
                    .append(new ItemStack(item).getHoverName().copy().withStyle(ChatFormatting.YELLOW));
        }
        return out;
    }

    public static void tryDeliverOffering(ServerPlayer player, PlayerRpgData data, GreekGod shrineGod, BlockPos altar) {
        CompoundTag tag = data.getDivineOffering();
        GreekGod god = GreekGod.fromId(tag.getString("God"));
        ListTag items = tag.getList("Items", Tag.TAG_COMPOUND);

        List<Component> missing = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            CompoundTag it = items.getCompound(i);
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(it.getString("Id")));
            int need = it.getInt("Count");
            int have = player.getInventory().countItem(item);
            if (have < need) {
                missing.add(Component.literal((need - have) + "× ").append(new ItemStack(item).getHoverName()));
            }
        }
        if (!missing.isEmpty()) {
            MutableComponent list = Component.empty();
            for (int i = 0; i < missing.size(); i++) {
                if (i > 0) list.append(", ");
                list.append(missing.get(i));
            }
            player.sendSystemMessage(Component.translatable("tenseicraft.divine.offering.missing", list).withStyle(ChatFormatting.RED));
            return;
        }

        for (int i = 0; i < items.size(); i++) {
            CompoundTag it = items.getCompound(i);
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(it.getString("Id")));
            int left = it.getInt("Count");
            for (int s = 0; s < player.getInventory().getContainerSize() && left > 0; s++) {
                ItemStack st = player.getInventory().getItem(s);
                if (st.is(item)) {
                    int take = Math.min(left, st.getCount());
                    st.shrink(take);
                    left -= take;
                }
            }
        }

        int r = data.getRank().getIndex();
        boolean bonus = god != null && shrineGod == god;
        int prev = data.getDivineAffinity();
        int next = data.addDivineAffinity(AFFINITY_OFFERING + (bonus ? AFFINITY_OFFERING_BONUS : 0));
        com.pablo.tenseicraft.quests.AdventurerPath.count(player, "herald_errands");
        int xp = 120 + 50 * r;
        data.addRpgXp(player, xp);
        long tencs = 25L * (r + 1);
        TencEconomyHelper.deposit(player, tencs);
        data.setDivineOffering(null);

        PlayerQuestData q = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (q != null) {
            q.clearQuestTargetPos(MARKER_OFFERING);
            ModNetworking.syncQuestsToPlayer(player);
        }
        ModAttributesHandler.updatePlayerAttributes(player);
        ModNetworking.syncToPlayer(player);

        ServerLevel level = player.serverLevel();
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, altar.getX() + 0.5, altar.getY() + 1.2, altar.getZ() + 0.5, 30, 0.6, 0.6, 0.6, 0.1);
        level.sendParticles(ParticleTypes.END_ROD, altar.getX() + 0.5, altar.getY() + 1.5, altar.getZ() + 0.5, 40, 0.4, 1.4, 0.4, 0.05);
        level.playSound(null, altar, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 1.0F, 0.8F);

        GreekGod speaker = god != null ? god : shrineGod;
        player.sendSystemMessage(Component.empty());
        player.sendSystemMessage(speaker.getChatPrefix().append(Component.translatable(
                bonus ? "tenseicraft.divine.offering.done_own" : "tenseicraft.divine.offering.done_other",
                shrineGod.getDisplayNameComponent()).withStyle(ChatFormatting.GOLD)));
        player.sendSystemMessage(Component.translatable("tenseicraft.divine.reward_line", prev, next,
                PlayerRpgData.MAX_DIVINE_AFFINITY, xp, tencs));
        if (god != null) {
            DivineHeraldManager.notifyAffinityMilestones(player, god, prev, next);
        }
    }

    /** Resumen de la ofrenda activa (para /tc god status). */
    public static Component offeringStatus(ServerPlayer player) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || !data.hasDivineOffering()) return null;
        long left = Math.max(0, data.getDivineOffering().getLong("Expire") - player.server.overworld().getGameTime());
        return Component.translatable("tenseicraft.divine.offering.status", describeItems(data.getDivineOffering()), left / 1200);
    }

    // ================================================================== Eventos

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (DEFENSES.isEmpty()) return;
        MinecraftServer server = event.getServer();
        for (Defense d : new ArrayList<>(DEFENSES.values())) {
            tickDefense(server, d);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 100 != 0) return;
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || !data.hasDivineOffering()) return;
        long expire = data.getDivineOffering().getLong("Expire");
        if (player.server.overworld().getGameTime() > expire) {
            GreekGod god = GreekGod.fromId(data.getDivineOffering().getString("God"));
            data.setDivineOffering(null);
            PlayerQuestData q = player.getData(ModAttachments.PLAYER_QUEST_DATA);
            if (q != null) {
                q.clearQuestTargetPos(MARKER_OFFERING);
                ModNetworking.syncQuestsToPlayer(player);
            }
            ModNetworking.syncToPlayer(player);
            player.sendSystemMessage(Component.translatable("tenseicraft.divine.offering.expired",
                    god == null ? Component.translatable("tenseicraft.god.fallback") : god.getDisplayNameComponent())
                    .withStyle(ChatFormatting.GRAY));
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Defense d = DEFENSES.get(player.getUUID());
        if (d != null) {
            player.sendSystemMessage(Component.translatable("tenseicraft.divine.defense.fail.died").withStyle(ChatFormatting.RED));
            endDefense(player.server, d, false);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Defense d = DEFENSES.get(player.getUUID());
        if (d != null) {
            endDefense(player.server, d, true);
        }
    }
}
