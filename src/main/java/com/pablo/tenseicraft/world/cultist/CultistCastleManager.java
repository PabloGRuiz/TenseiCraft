package com.pablo.tenseicraft.world.cultist;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.entities.CultistLeaderEntity;
import com.pablo.tenseicraft.entities.EclipseCultistEntity;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.init.ModBlocks;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.magic.SpellUpgradeHelper;
import com.pablo.tenseicraft.party.PartyManager;
import com.pablo.tenseicraft.reforge.ReforgeManager;
import com.pablo.tenseicraft.story.MainStoryEvents;
import com.pablo.tenseicraft.ui.ServerUi;
import com.pablo.tenseicraft.world.catacombs.CatacombsManager;
import com.pablo.tenseicraft.world.dimension.ModDimensions;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Castillo de los Cultistas (Rango B): la mazmorra tras el Gate Rojo del Osario (Cap. 1 · Acto 2).
 * <p>
 * Vive en el Reino de los Gates ({@link ModDimensions#GATE_REALM_LEVEL}), lejos de las instancias de los Gates
 * normales, alrededor de {@link CultistCastleBuilder#ORIGIN}. La geometría la construye {@link CultistCastleBuilder};
 * aquí vive el estado, la población (8 sectarios, 4 cofres, el Líder), la protección de bloques y la salida.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class CultistCastleManager {

    /** Se sube cuando cambie la geometría de {@link CultistCastleBuilder} para reconstruirlo en mundos existentes. */
    public static final int CASTLE_VERSION = 1;
    public static final String TAG_MOB = "TenseiCultistCastleMob";

    // Área protegida del Castillo (contrato con CultistCastleBuilder)
    private static final int MIN_X = 9960, MAX_X = 10040;
    private static final int MIN_Z = 9980, MAX_Z = 10080;
    private static final int MIN_Y = 40, MAX_Y = 160;
    /** Radio del Salón del Trono alrededor de BOSS_POS. */
    private static final double THRONE_RADIUS = 26.0D;
    /** Compañeros de Party que se llevan al entrar (deben estar cerca y en las Catacumbas). */
    private static final double PARTY_PULL_RADIUS = 32.0D;
    private static final int CULTISTS = 8;

    private CultistCastleManager() {}

    // =====================================================================================
    // Estado guardado
    // =====================================================================================

    public static final class CastleData extends SavedData {
        public int builtVersion;
        public boolean bossDefeated;
        public long lastPopulate;

        public static CastleData get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(
                    new SavedData.Factory<>(CastleData::new, CastleData::load), "tenseicraft_cultist_castle");
        }

        public static CastleData load(CompoundTag tag, HolderLookup.Provider provider) {
            CastleData d = new CastleData();
            d.builtVersion = tag.getInt("BuiltVersion");
            d.bossDefeated = tag.getBoolean("BossDefeated");
            d.lastPopulate = tag.getLong("LastPopulate");
            return d;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
            tag.putInt("BuiltVersion", builtVersion);
            tag.putBoolean("BossDefeated", bossDefeated);
            tag.putLong("LastPopulate", lastPopulate);
            return tag;
        }
    }

    // =====================================================================================
    // Consultas
    // =====================================================================================

    public static boolean isInCastleArea(Level level, double x, double y, double z) {
        return level.dimension().equals(ModDimensions.GATE_REALM_LEVEL)
                && x >= MIN_X && x <= MAX_X + 1 && z >= MIN_Z && z <= MAX_Z + 1 && y >= MIN_Y && y <= MAX_Y;
    }

    public static boolean isInCastle(Entity e) {
        return e != null && isInCastleArea(e.level(), e.getX(), e.getY(), e.getZ());
    }

    private static AABB castleBox() {
        return new AABB(MIN_X, MIN_Y, MIN_Z, MAX_X + 1, MAX_Y, MAX_Z + 1);
    }

    public static List<ServerPlayer> playersInCastle(ServerLevel realm) {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer p : realm.players()) {
            if (p.isAlive() && !p.isSpectator() && isInCastle(p)) out.add(p);
        }
        return out;
    }

    /** Jugadores presentes en el Salón del Trono (los que reciben la Nota Cifrada). */
    public static List<ServerPlayer> playersInThroneRoom(ServerLevel realm) {
        List<ServerPlayer> out = new ArrayList<>();
        BlockPos boss = CultistCastleBuilder.BOSS_POS;
        for (ServerPlayer p : playersInCastle(realm)) {
            if (p.distanceToSqr(boss.getX() + 0.5, boss.getY(), boss.getZ() + 0.5) <= THRONE_RADIUS * THRONE_RADIUS) {
                out.add(p);
            }
        }
        return out;
    }

    // =====================================================================================
    // Entrada
    // =====================================================================================

    /** Lleva al jugador (y a su Party cercana en las Catacumbas) al Castillo, construyéndolo y poblándolo si toca. */
    public static void enterCastle(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) return;
        ServerLevel realm = server.getLevel(ModDimensions.GATE_REALM_LEVEL);
        if (realm == null) {
            player.sendSystemMessage(Component.translatable("tenseicraft.cultist_castle.unavailable").withStyle(ChatFormatting.RED));
            return;
        }
        CastleData data = CastleData.get(server);

        if (data.builtVersion < CASTLE_VERSION) {
            try {
                CultistCastleBuilder.buildCastle(realm);
                data.builtVersion = CASTLE_VERSION;
                data.setDirty();
            } catch (Exception e) {
                TenseiCraftMod.LOGGER.error("No se pudo construir el Castillo de los Cultistas", e);
                player.sendSystemMessage(Component.translatable("tenseicraft.cultist_castle.unavailable").withStyle(ChatFormatting.RED));
                return;
            }
        }

        // Grupo que entra: el jugador y su Party cercana en las Catacumbas
        List<ServerPlayer> group = new ArrayList<>();
        group.add(player);
        for (ServerPlayer m : PartyManager.getOnlinePartyMembers(player)) {
            if (m == player || !m.isAlive()) continue;
            if (ModDimensions.isCatacombs(m.level()) && m.level() == player.level()
                    && m.distanceToSqr(player) <= PARTY_PULL_RADIUS * PARTY_PULL_RADIUS) {
                group.add(m);
            }
        }

        // Castillo vacío: se repuebla (los muertos vuelven, el Líder renace y se cierra el portal de retorno)
        if (playersInCastle(realm).isEmpty()) {
            populate(realm, data);
        }

        BlockPos spawn = CultistCastleBuilder.SPAWN_POS;
        for (ServerPlayer p : group) {
            p.teleportTo(realm, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, Set.of(), 0.0F, 0.0F);
            p.resetFallDistance();
            ServerUi.title(p, Component.translatable("tenseicraft.cultist_castle.title"),
                    Component.translatable("tenseicraft.cultist_castle.subtitle"));
            p.sendSystemMessage(Component.translatable("tenseicraft.cultist_castle.enter").withStyle(ChatFormatting.DARK_RED));
            p.playNotifySound(SoundEvents.AMBIENT_CAVE.value(), SoundSource.AMBIENT, 1.0F, 0.6F);
        }
        realm.playSound(null, spawn, SoundEvents.END_PORTAL_SPAWN, SoundSource.BLOCKS, 0.5F, 0.6F);
    }

    // =====================================================================================
    // Población
    // =====================================================================================

    private static void populate(ServerLevel realm, CastleData data) {
        data.bossDefeated = false;
        data.lastPopulate = realm.getServer().overworld().getGameTime();
        data.setDirty();

        // Limpia restos de la visita anterior
        List<Entity> stale = new ArrayList<>();
        for (Entity e : realm.getEntities((Entity) null, castleBox(), e -> !(e instanceof Player))) {
            if (e.getTags().contains(TAG_MOB) || e instanceof Mob || e instanceof net.minecraft.world.entity.item.ItemEntity) {
                stale.add(e);
            }
        }
        for (Entity e : stale) e.discard();
        try {
            CultistCastleBuilder.clearVictoryReturnGate(realm);
        } catch (Exception e) {
            TenseiCraftMod.LOGGER.error("No se pudo cerrar el portal de retorno del Castillo", e);
        }

        RandomSource rnd = realm.getRandom();

        // 8 sectarios Rango B
        List<BlockPos> spots;
        try {
            spots = CultistCastleBuilder.getCultistSpawnPositions();
        } catch (Exception e) {
            TenseiCraftMod.LOGGER.error("Sin posiciones de sectarios para el Castillo", e);
            spots = List.of();
        }
        if (spots != null && !spots.isEmpty()) {
            for (int i = 0; i < CULTISTS; i++) {
                BlockPos pos = spots.get(i % spots.size());
                EclipseCultistEntity cultist = ModEntities.ECLIPSE_CULTIST.get().create(realm);
                if (cultist == null) continue;
                cultist.setVariant(rnd.nextInt(3) == 0 ? EclipseCultistEntity.SORCERER : EclipseCultistEntity.ACOLYTE);
                spawnTracked(realm, cultist, pos, rnd.nextFloat() * 360.0F);
                cultist.configureFor(ThreatLevel.B);
            }
        }

        fillChests(realm, rnd);

        // El Líder Cultista en su trono
        CultistLeaderEntity leader = ModEntities.CULTIST_LEADER.get().create(realm);
        if (leader != null) {
            leader.rollElementIfNeeded();
            spawnTracked(realm, leader, CultistCastleBuilder.BOSS_POS, 180.0F);
            leader.configure();
        }
    }

    private static void spawnTracked(ServerLevel realm, Mob mob, BlockPos pos, float yaw) {
        realm.getChunkAt(pos); // asegura el chunk cargado
        mob.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, 0.0F);
        mob.addTag(TAG_MOB);
        mob.setPersistenceRequired();
        realm.addFreshEntity(mob);
    }

    private static void fillChests(ServerLevel realm, RandomSource rnd) {
        List<BlockPos> chests;
        try {
            chests = CultistCastleBuilder.getChestPositions();
        } catch (Exception e) {
            TenseiCraftMod.LOGGER.error("Sin posiciones de cofres para el Castillo", e);
            return;
        }
        if (chests == null) return;
        for (BlockPos pos : chests) {
            if (!(realm.getBlockEntity(pos) instanceof ChestBlockEntity)) {
                realm.setBlock(pos, Blocks.CHEST.defaultBlockState(), 2);
            }
            BlockEntity be = realm.getBlockEntity(pos);
            if (!(be instanceof ChestBlockEntity chest)) continue;
            chest.clearContent();
            List<ItemStack> loot = chestLoot(rnd);
            List<Integer> slots = new ArrayList<>();
            for (int i = 0; i < chest.getContainerSize(); i++) slots.add(i);
            Collections.shuffle(slots, new java.util.Random(rnd.nextLong()));
            for (int i = 0; i < loot.size() && i < slots.size(); i++) chest.setItem(slots.get(i), loot.get(i));
            chest.setChanged();
        }
    }

    private static final Item[] GEAR_B = {
            Items.DIAMOND_SWORD, Items.DIAMOND_AXE, Items.BOW, Items.CROSSBOW, Items.SHIELD,
            Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS,
            Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS
    };

    /** Equipo reforjado paso a paso hasta un rango entre C y B. */
    private static ItemStack reforgedGear(RandomSource rnd) {
        ItemStack stack = new ItemStack(GEAR_B[rnd.nextInt(GEAR_B.length)]);
        if (!ReforgeManager.canReforge(stack)) return stack;
        int target = rnd.nextBoolean() ? ThreatLevel.B.ordinal() : ThreatLevel.C.ordinal();
        int guard = 0;
        while (ReforgeManager.getReforgeRankOrdinal(stack) < target && guard++ < 16) {
            if (ReforgeManager.applySuccessfulReforge(stack, rnd).isEmpty()) break;
        }
        return stack;
    }

    private static void addStacks(List<ItemStack> out, Item item, int count) {
        while (count > 0) {
            int n = Math.min(item.getDefaultMaxStackSize(), count);
            out.add(new ItemStack(item, n));
            count -= n;
        }
    }

    private static List<ItemStack> chestLoot(RandomSource rnd) {
        List<ItemStack> out = new ArrayList<>();
        addStacks(out, ModItems.TENC.get(), 80 + rnd.nextInt(71));
        out.add(reforgedGear(rnd));
        if (rnd.nextFloat() < 0.35F) out.add(reforgedGear(rnd));
        Item dust = SpellUpgradeHelper.getArcaneEssenceItem();
        if (dust != null && dust != Items.AIR) addStacks(out, dust, 14 + rnd.nextInt(11));
        addStacks(out, ModItems.VOID_DUST.get(), 6 + rnd.nextInt(7));
        if (rnd.nextFloat() < 0.5F) addStacks(out, ModItems.RESONANT_SOUL_CRYSTAL.get(), 1 + rnd.nextInt(2));
        if (rnd.nextFloat() < 0.6F) {
            out.add(new ItemStack(switch (rnd.nextInt(3)) {
                case 0 -> ModItems.PRISMATIC_HEALING_POTION.get();
                case 1 -> ModItems.PRISMATIC_STRENGTH_POTION.get();
                default -> ModItems.PRISMATIC_RECOVERY_POTION.get();
            }));
        }
        return out;
    }

    // =====================================================================================
    // Victoria
    // =====================================================================================

    /** El Líder Cultista cayó: se abre el portal de retorno tras el trono. */
    public static void onBossDefeated(ServerLevel realm) {
        MinecraftServer server = realm.getServer();
        CastleData data = CastleData.get(server);
        data.bossDefeated = true;
        data.setDirty();
        try {
            CultistCastleBuilder.placeVictoryReturnGate(realm);
        } catch (Exception e) {
            TenseiCraftMod.LOGGER.error("No se pudo abrir el portal de retorno del Castillo", e);
        }
        BlockPos boss = CultistCastleBuilder.BOSS_POS;
        realm.sendParticles(ParticleTypes.CRIMSON_SPORE, boss.getX() + 0.5, boss.getY() + 1.5, boss.getZ() + 0.5,
                80, 2.0, 1.5, 2.0, 0.02);
        realm.playSound(null, boss, SoundEvents.END_PORTAL_SPAWN, SoundSource.BLOCKS, 0.7F, 0.8F);
        for (ServerPlayer p : playersInCastle(realm)) {
            ServerUi.title(p, Component.translatable("tenseicraft.cultist_castle.victory.title"),
                    Component.translatable("tenseicraft.cultist_castle.victory.subtitle"));
            p.sendSystemMessage(Component.translatable("tenseicraft.cultist_castle.return_gate_opened")
                    .withStyle(ChatFormatting.GOLD));
            p.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.0F);
        }
    }

    /** Saca al jugador del Castillo a Ciudad Vega (frente a la Cripta, como las Catacumbas). */
    public static void leaveCastle(ServerPlayer player) {
        CatacombsManager.returnToOverworld(player);
    }

    // =====================================================================================
    // Protección, salida y seguridad
    // =====================================================================================

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        Player p = event.getPlayer();
        if (p == null || p.isCreative()) return;
        if (event.getLevel() instanceof Level l
                && isInCastleArea(l, event.getPos().getX() + 0.5, event.getPos().getY(), event.getPos().getZ() + 0.5)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof Player p) || p.isCreative()) return;
        if (event.getLevel() instanceof Level l
                && isInCastleArea(l, event.getPos().getX() + 0.5, event.getPos().getY(), event.getPos().getZ() + 0.5)) {
            event.setCanceled(true);
        }
    }

    /** La puerta de entrada del Castillo devuelve a Ciudad Vega (CatacombDoorBlock no sabe salir de aquí). */
    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!player.level().dimension().equals(ModDimensions.GATE_REALM_LEVEL)) return;
        if (!event.getPos().equals(CultistCastleBuilder.EXIT_DOOR_POS)) return;
        event.setCanceled(true);
        event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
        leaveCastle(player);
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.tickCount % 5 != 0) return;
        if (!player.level().dimension().equals(ModDimensions.GATE_REALM_LEVEL)) return;
        double x = player.getX(), z = player.getZ();
        if (x < MIN_X || x > MAX_X + 1 || z < MIN_Z || z > MAX_Z + 1) return;

        // Anti-vacío: quien cae del Castillo vuelve a la entrada
        if (player.getY() < CultistCastleBuilder.ORIGIN.getY() - 30) {
            BlockPos spawn = CultistCastleBuilder.SPAWN_POS;
            player.teleportTo(player.serverLevel(), spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5,
                    Set.of(), player.getYRot(), 0.0F);
            player.resetFallDistance();
            return;
        }

        // Portal de retorno tras el trono (bloque del Gate Rojo): vuelve a Ciudad Vega
        if (touchesStoryGate(player)) {
            MainStoryEvents.onStoryRedGateEntered(player);
        }
    }

    private static boolean touchesStoryGate(ServerPlayer player) {
        BlockPos feet = player.blockPosition();
        return isStoryGate(player.level(), feet) || isStoryGate(player.level(), feet.above());
    }

    private static boolean isStoryGate(Level level, @Nullable BlockPos pos) {
        if (pos == null) return false;
        try {
            return level.getBlockState(pos).is(ModBlocks.STORY_RED_GATE.get());
        } catch (Exception e) {
            return false;
        }
    }
}
