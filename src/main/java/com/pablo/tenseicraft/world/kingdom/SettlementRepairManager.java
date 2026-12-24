package com.pablo.tenseicraft.world.kingdom;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.entities.TownswomanNpcEntity;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDestroyBlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reconstrucción "realista" de ciudades y aldeas.
 *
 * <p>Cuando una explosión, el fuego o un mob destruyen bloques dentro de un asentamiento (Ciudad Vega o
 * cerca de aldeanos / Maestro del Gremio), se anota el bloque original. Pasados unos minutos de calma,
 * los vecinos lo reconstruyen poco a poco, de abajo hacia arriba, con sonido y partículas de obra:</p>
 * <ul>
 *   <li>Solo se reconstruye si hay vecinos vivos cerca (una aldea arrasada sin aldeanos no se repara sola).</li>
 *   <li>Se pausa mientras haya monstruos cerca (no se trabaja en plena invasión).</li>
 *   <li>Nunca pisa bloques que un jugador haya colocado después: si el hueco ya está ocupado, se olvida.</li>
 *   <li>No emparedará a nadie: espera a que no haya entidades en el hueco.</li>
 * </ul>
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class SettlementRepairManager {

    /** Calma mínima tras el daño antes de empezar a reconstruir (2 min). */
    private static final long REPAIR_DELAY_TICKS = 2400L;
    /** Las anotaciones que no se han podido reparar en 7 días se descartan. */
    private static final long MAX_AGE_TICKS = 24000L * 7L;
    /** Cada cuántos ticks se coloca una tanda de bloques. */
    private static final int TICK_INTERVAL = 10;
    /** Bloques por tanda (≈4 bloques/s). */
    private static final int BLOCKS_PER_PASS = 2;
    private static final int MAX_ENTRIES = 40000;
    private static final double CITIZEN_RADIUS = 64.0;
    private static final double HOSTILE_RADIUS = 20.0;
    private static final String DATA_NAME = TenseiCraftMod.MOD_ID + "_settlement_repairs";

    private SettlementRepairManager() {}

    // =====================================================================================
    // Persistencia
    // =====================================================================================

    private record Entry(BlockState state, long time) {}

    public static final class Data extends SavedData {
        final Long2ObjectOpenHashMap<Entry> entries = new Long2ObjectOpenHashMap<>();

        static Data load(CompoundTag tag, HolderLookup.Provider provider) {
            Data d = new Data();
            ListTag list = tag.getList("Entries", Tag.TAG_COMPOUND);
            var blocks = provider.lookupOrThrow(Registries.BLOCK);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag e = list.getCompound(i);
                BlockState st = NbtUtils.readBlockState(blocks, e.getCompound("S"));
                if (!st.isAir()) {
                    d.entries.put(e.getLong("P"), new Entry(st, e.getLong("T")));
                }
            }
            return d;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
            ListTag list = new ListTag();
            for (Long2ObjectMap.Entry<Entry> e : entries.long2ObjectEntrySet()) {
                CompoundTag c = new CompoundTag();
                c.putLong("P", e.getLongKey());
                c.put("S", NbtUtils.writeBlockState(e.getValue().state()));
                c.putLong("T", e.getValue().time());
                list.add(c);
            }
            tag.put("Entries", list);
            return tag;
        }
    }

    private static Data data(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(Data::new, Data::load, null), DATA_NAME);
    }

    public static int pendingCount(ServerLevel level) {
        return data(level).entries.size();
    }

    // =====================================================================================
    // Registro de daños
    // =====================================================================================

    private static boolean isTrackedLevel(Level level) {
        return level instanceof ServerLevel && level.dimension().equals(Level.OVERWORLD);
    }

    public static boolean isProtected(ServerLevel level, BlockPos pos) {
        return KingdomVillageManager.isNearSettlement(level, pos, 48.0);
    }

    private static boolean isWorthRestoring(BlockState state) {
        return !state.isAir()
                && !(state.getBlock() instanceof BaseFireBlock)
                && !(state.getBlock() instanceof LiquidBlock)
                && !state.is(Blocks.TNT);
    }

    /** Anota un bloque a punto de destruirse (sin comprobar asentamiento). */
    private static void record(ServerLevel level, Data d, BlockPos pos, BlockState state) {
        if (!isWorthRestoring(state) || d.entries.size() >= MAX_ENTRIES) return;
        if (d.entries.putIfAbsent(pos.asLong(), new Entry(state, level.getGameTime())) == null) {
            d.setDirty();
        }
    }

    /**
     * Abre un cráter anotando cada bloque para que los vecinos lo reconstruyan. No suelta objetos y respeta
     * cofres, puertas, camas y agua.
     *
     * @return bloques destruidos (0 si el lugar no es apto).
     */
    public static int demolish(ServerLevel level, BlockPos center, int radius) {
        if (!isTrackedLevel(level)) return 0;
        Data d = data(level);
        int outer = radius + 2;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-outer, -outer, -outer), center.offset(outer, outer, outer))) {
            if (!level.getBlockState(pos).getFluidState().isEmpty()) return 0;
        }
        int count = 0;
        double limit = (radius + 0.4D) * (radius + 0.4D);
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -radius, -radius), center.offset(radius, radius, radius))) {
            if (pos.distSqr(center) > limit) continue;
            BlockState above = level.getBlockState(pos.above());
            if (above.getBlock() instanceof DoorBlock || above.getBlock() instanceof BedBlock) continue;
            if (demolishBlock(level, d, pos.immutable())) count++;
        }
        if (count == 0) return 0;
        // Antorchas, plantas y demás bloques que se quedaron sin apoyo
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-outer, -outer, -outer), center.offset(outer, outer, outer))) {
            BlockState state = level.getBlockState(pos);
            if (!state.isAir() && !state.canSurvive(level, pos) && demolishBlock(level, d, pos.immutable())) count++;
        }
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, center.getX() + 0.5, center.getY() + 0.5, center.getZ() + 0.5,
                1, 0.0, 0.0, 0.0, 0.0);
        level.playSound(null, center, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 3.0F, 0.7F);
        return count;
    }

    private static boolean demolishBlock(ServerLevel level, Data d, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!isWorthRestoring(state) || state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0.0F
                || state.getBlock() instanceof DoorBlock || state.getBlock() instanceof BedBlock
                || d.entries.size() >= MAX_ENTRIES || d.entries.containsKey(pos.asLong())) {
            return false;
        }
        record(level, d, pos, state);
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        return true;
    }

    /** Llamado por el mixin del fuego justo antes de que un bloque se queme. */
    public static void recordBurn(ServerLevel level, BlockPos pos, BlockState state) {
        if (!isTrackedLevel(level) || !isWorthRestoring(state) || !isProtected(level, pos)) return;
        record(level, data(level), pos.immutable(), state);
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !isTrackedLevel(level)) return;
        List<BlockPos> affected = event.getAffectedBlocks();
        if (affected.isEmpty()) return;
        Vec3 c = event.getExplosion().center();
        if (!isProtected(level, BlockPos.containing(c))) return;
        Data d = data(level);
        for (BlockPos p : affected) {
            record(level, d, p.immutable(), level.getBlockState(p));
        }
    }

    @SubscribeEvent
    public static void onMobDestroyBlock(LivingDestroyBlockEvent event) {
        if (event.isCanceled() || !(event.getEntity().level() instanceof ServerLevel level) || !isTrackedLevel(level)) return;
        if (!isProtected(level, event.getPos())) return;
        record(level, data(level), event.getPos().immutable(), event.getState());
    }

    // =====================================================================================
    // Reconstrucción
    // =====================================================================================

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !isTrackedLevel(level)) return;
        long now = level.getGameTime();
        if (now % TICK_INTERVAL != 0) return;
        Data d = data(level);
        if (d.entries.isEmpty()) return;

        // Estado de cada zona (por chunk) calculado una sola vez por pasada
        Map<Long, Boolean> zoneOk = new HashMap<>();
        LongArrayList toRemove = new LongArrayList();
        long[] best = new long[BLOCKS_PER_PASS];
        int[] bestKey = new int[BLOCKS_PER_PASS];
        int found = 0;
        java.util.Arrays.fill(bestKey, Integer.MAX_VALUE);

        for (Long2ObjectMap.Entry<Entry> me : d.entries.long2ObjectEntrySet()) {
            long key = me.getLongKey();
            Entry e = me.getValue();
            long age = now - e.time();
            if (age > MAX_AGE_TICKS || age < -1000L) {
                toRemove.add(key);
                continue;
            }
            if (age < REPAIR_DELAY_TICKS) continue;
            BlockPos pos = BlockPos.of(key);
            if (!level.isLoaded(pos) || !level.shouldTickBlocksAt(pos)) continue;

            BlockState cur = level.getBlockState(pos);
            if (cur == e.state()) {
                toRemove.add(key);
                continue;
            }
            if (!cur.canBeReplaced()) {
                // Alguien construyó encima: respetar el cambio
                toRemove.add(key);
                continue;
            }
            long zone = ((long) (pos.getX() >> 4) << 32) ^ ((pos.getZ() >> 4) & 0xFFFFFFFFL);
            Boolean ok = zoneOk.get(zone);
            if (ok == null) {
                ok = isZoneCalm(level, pos);
                zoneOk.put(zone, ok);
            }
            if (!ok) continue;

            // De abajo hacia arriba; a igual altura, primero lo sólido (las antorchas y puertas después)
            int sortKey = pos.getY() * 2 + (e.state().isCollisionShapeFullBlock(level, pos) ? 0 : 1);
            if (found < BLOCKS_PER_PASS) {
                best[found] = key;
                bestKey[found] = sortKey;
                found++;
            } else {
                int worst = 0;
                for (int i = 1; i < BLOCKS_PER_PASS; i++) if (bestKey[i] > bestKey[worst]) worst = i;
                if (sortKey < bestKey[worst]) {
                    best[worst] = key;
                    bestKey[worst] = sortKey;
                }
            }
        }

        for (int i = 0; i < toRemove.size(); i++) d.entries.remove(toRemove.getLong(i));
        if (!toRemove.isEmpty()) d.setDirty();

        LongOpenHashSet done = new LongOpenHashSet();
        for (int i = 0; i < found; i++) {
            if (done.contains(best[i])) continue;
            restore(level, d, best[i], done);
        }
    }

    private static boolean isZoneCalm(ServerLevel level, BlockPos pos) {
        AABB hostileBox = new AABB(pos).inflate(HOSTILE_RADIUS, 12.0, HOSTILE_RADIUS);
        if (!level.getEntitiesOfClass(Mob.class, hostileBox, m -> m.isAlive() && m instanceof Enemy).isEmpty()) {
            return false;
        }
        AABB citizenBox = new AABB(pos).inflate(CITIZEN_RADIUS, 24.0, CITIZEN_RADIUS);
        return !level.getEntitiesOfClass(LivingEntity.class, citizenBox,
                e -> e.isAlive() && (e instanceof AbstractVillager || e instanceof TownswomanNpcEntity
                        || e instanceof com.pablo.tenseicraft.entities.GuildMasterNpcEntity)).isEmpty();
    }

    private static void restore(ServerLevel level, Data d, long key, LongOpenHashSet done) {
        Entry e = d.entries.get(key);
        if (e == null) return;
        BlockPos pos = BlockPos.of(key);
        BlockState state = e.state();

        // No emparedar a nadie
        if (!state.getCollisionShape(level, pos).isEmpty()
                && !level.getEntitiesOfClass(LivingEntity.class, new AABB(pos), LivingEntity::isAlive).isEmpty()) {
            return;
        }

        place(level, pos, state);
        d.entries.remove(key);
        done.add(key);

        // Bloques dobles (puertas, plantas altas, camas): restaurar la otra mitad a la vez
        BlockPos partner = partnerOf(pos, state);
        if (partner != null) {
            long pk = partner.asLong();
            Entry pe = d.entries.get(pk);
            if (pe != null && level.getBlockState(partner).canBeReplaced()) {
                place(level, partner, pe.state());
                d.entries.remove(pk);
                done.add(pk);
            }
        }
        d.setDirty();
        lookAtWork(level, pos);
    }

    private static void place(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, 3);
        SoundType st = state.getSoundType(level, pos, null);
        level.playSound(null, pos, st.getPlaceSound(), SoundSource.BLOCKS, (st.getVolume() + 1.0F) / 3.0F, st.getPitch() * 0.9F);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state),
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 8, 0.3, 0.3, 0.3, 0.05);
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 1, 0.2, 0.1, 0.2, 0.0);
    }

    @Nullable
    private static BlockPos partnerOf(BlockPos pos, BlockState state) {
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            return state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER ? pos.above() : pos.below();
        }
        if (state.getBlock() instanceof BedBlock && state.hasProperty(BedBlock.PART) && state.hasProperty(BedBlock.FACING)) {
            Direction facing = state.getValue(BedBlock.FACING);
            return state.getValue(BedBlock.PART) == BedPart.FOOT ? pos.relative(facing) : pos.relative(facing.getOpposite());
        }
        return null;
    }

    /** El vecino más cercano mira la obra y gesticula (toque de vida). */
    private static void lookAtWork(ServerLevel level, BlockPos pos) {
        AABB box = new AABB(pos).inflate(16.0, 6.0, 16.0);
        Mob nearest = null;
        double bestD = Double.MAX_VALUE;
        for (Mob m : level.getEntitiesOfClass(Mob.class, box,
                m -> m.isAlive() && (m instanceof AbstractVillager || m instanceof TownswomanNpcEntity))) {
            double dd = m.distanceToSqr(Vec3.atCenterOf(pos));
            if (dd < bestD) {
                bestD = dd;
                nearest = m;
            }
        }
        if (nearest != null) {
            nearest.getLookControl().setLookAt(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
            nearest.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        }
    }
}
