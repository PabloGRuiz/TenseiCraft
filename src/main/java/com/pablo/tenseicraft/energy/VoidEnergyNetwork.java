package com.pablo.tenseicraft.energy;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.blocks.VoidResistorBlock;
import com.pablo.tenseicraft.init.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Red de Energía del Vacío (EV/s).
 * <p>
 * Modelo determinista, sin simulación por tick:
 * <ul>
 *   <li>Cada Generador del Vacío reparte su EV/s en partes iguales entre las estaciones básicas
 *       (Generador de Piedra / de Madera) que alcanza por la red.</li>
 *   <li>Cada parte viaja por su mejor camino: los cables (y conectores vecinos) no pierden nada; un salto entre dos
 *       Conectores enlazados deja pasar el 50%; entrar en un Resistor le resta su reducción (mínimo 0).</li>
 *   <li>Lo que llega a una estación desde varios generadores se suma.</li>
 *   <li>Las estaciones y los demás generadores son extremos: no conducen la energía hacia otros bloques.</li>
 * </ul>
 * El resultado se guarda en caché por nivel y solo se recalcula al marcar la red como sucia
 * (bloques puestos o quitados, combustible encendido o agotado, enlaces) o, como respaldo, cada 20 ticks.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class VoidEnergyNetwork {

    public enum StationPowerStatus { UNPOWERED, ACTIVE, OVERLOADED }

    public static final double BASIC_MIN_EV = 2.0;
    public static final double BASIC_MAX_EV = 4.0;
    /** Pérdida al saltar entre dos Conectores enlazados. */
    public static final double LINK_FACTOR = 0.5;
    /** Tope de bloques recorridos por generador, para que una red absurda nunca cause lag. */
    private static final int MAX_NODES = 4096;
    private static final long REFRESH_TICKS = 20L;

    private static final class LevelCache {
        final Set<BlockPos> generators = new HashSet<>();
        final Map<BlockPos, Double> received = new HashMap<>();
        boolean dirty = true;
        long computedAt = Long.MIN_VALUE;
    }

    private static final Map<ResourceKey<Level>, LevelCache> CACHES = new HashMap<>();

    private VoidEnergyNetwork() {
    }

    private static LevelCache cache(ServerLevel level) {
        return CACHES.computeIfAbsent(level.dimension(), k -> new LevelCache());
    }

    // =====================================================================================
    // API pública
    // =====================================================================================

    public static void markDirty(ServerLevel level) {
        cache(level).dirty = true;
    }

    /** EV/s que llegan a una estación básica (0 si no está conectada a ningún generador encendido). */
    public static double getReceivedEvPerSec(ServerLevel level, BlockPos stationPos) {
        LevelCache c = cache(level);
        long now = level.getGameTime();
        if (c.dirty || now - c.computedAt >= REFRESH_TICKS) {
            recompute(level, c);
            c.dirty = false;
            c.computedAt = now;
        }
        return c.received.getOrDefault(stationPos, 0.0);
    }

    public static StationPowerStatus getBasicStationStatus(ServerLevel level, BlockPos stationPos) {
        double ev = getReceivedEvPerSec(level, stationPos);
        if (ev < BASIC_MIN_EV) return StationPowerStatus.UNPOWERED;
        if (ev > BASIC_MAX_EV) return StationPowerStatus.OVERLOADED;
        return StationPowerStatus.ACTIVE;
    }

    /** Fuera de 2.0..4.0 EV/s la estación no trabaja (0.0); dentro escala linealmente de x1.0 a x2.0. */
    public static double getBasicSpeedMultiplier(double evPerSec) {
        if (evPerSec < BASIC_MIN_EV || evPerSec > BASIC_MAX_EV) return 0.0;
        return 1.0 + (evPerSec - BASIC_MIN_EV) / (BASIC_MAX_EV - BASIC_MIN_EV);
    }

    /**
     * Autonomía (ticks) de la energía que recibe una estación: la menor de los generadores encendidos a
     * {@code radius} bloques. Es una aproximación para el farmeo a distancia: cuando el primero se apaga, la red cambia.
     */
    public static int getAutonomyTicks(ServerLevel level, BlockPos stationPos, int radius) {
        int best = Integer.MAX_VALUE;
        double r2 = (double) radius * radius;
        for (BlockPos gen : cache(level).generators) {
            if (gen.distSqr(stationPos) > r2 || !level.isLoaded(gen)) continue;
            if (level.getBlockEntity(gen) instanceof VoidGeneratorBlockEntity be && be.getRemainingBurnTicks() > 0) {
                best = Math.min(best, be.getRemainingBurnTicks());
            }
        }
        return best == Integer.MAX_VALUE ? 0 : best;
    }

    public static boolean isNetworkBlock(BlockState state) {
        return isGenerator(state) || isCable(state) || isConnector(state) || isResistor(state) || isStation(state);
    }

    // =====================================================================================
    // Registro de generadores (lo llaman los propios BlockEntity)
    // =====================================================================================

    static void registerGenerator(ServerLevel level, BlockPos pos) {
        if (cache(level).generators.add(pos.immutable())) markDirty(level);
    }

    static void unregisterGenerator(ServerLevel level, BlockPos pos) {
        if (cache(level).generators.remove(pos)) markDirty(level);
    }

    // =====================================================================================
    // Tipos de bloque
    // =====================================================================================

    static boolean isGenerator(BlockState s) {
        return s.is(ModBlocks.VOID_ENERGY_GENERATOR.get());
    }

    static boolean isCable(BlockState s) {
        return s.is(ModBlocks.VOID_CABLE.get());
    }

    static boolean isConnector(BlockState s) {
        return s.is(ModBlocks.VOID_CONNECTOR.get());
    }

    static boolean isResistor(BlockState s) {
        return s.is(ModBlocks.VOID_RESISTOR.get());
    }

    static boolean isStation(BlockState s) {
        return s.is(ModBlocks.BASIC_STONE_GENERATOR.get()) || s.is(ModBlocks.BASIC_WOOD_GENERATOR.get());
    }

    /** Conductores: la energía entra y sigue de largo. */
    private static boolean conducts(BlockState s) {
        return isCable(s) || isConnector(s) || isResistor(s);
    }

    private static double resistorReduction(BlockState s) {
        if (!s.hasProperty(VoidResistorBlock.LEVEL)) return 0.0;
        return Math.max(0.0, VoidResistorBlock.getReductionForLevel(s.getValue(VoidResistorBlock.LEVEL)));
    }

    // =====================================================================================
    // Cálculo
    // =====================================================================================

    private record Edge(BlockPos to, boolean jump) {
    }

    private static List<Edge> neighbors(ServerLevel level, BlockPos pos, BlockState state) {
        List<Edge> out = new ArrayList<>(7);
        for (Direction d : Direction.values()) {
            BlockPos n = pos.relative(d);
            if (!level.isLoaded(n)) continue;
            if (isNetworkBlock(level.getBlockState(n))) out.add(new Edge(n, false));
        }
        if (isConnector(state) && level.getBlockEntity(pos) instanceof VoidConnectorBlockEntity a) {
            BlockPos l = a.getLinkedPos();
            // El enlace solo vale si es mutuo y el otro extremo está cargado
            if (l != null && level.isLoaded(l) && level.getBlockEntity(l) instanceof VoidConnectorBlockEntity b
                    && pos.equals(b.getLinkedPos())) {
                out.add(new Edge(l, true));
            }
        }
        return out;
    }

    private static void recompute(ServerLevel level, LevelCache c) {
        c.received.clear();
        for (BlockPos genPos : new ArrayList<>(c.generators)) {
            if (!level.isLoaded(genPos)) continue;
            if (!(level.getBlockEntity(genPos) instanceof VoidGeneratorBlockEntity gen)) {
                c.generators.remove(genPos);
                continue;
            }
            double ev = gen.getCurrentEvPerSec();
            if (ev <= 0.0) continue;
            Set<BlockPos> stations = reachableStations(level, genPos);
            if (stations.isEmpty()) continue;
            Map<BlockPos, Double> best = bestFlow(level, genPos, ev / stations.size());
            for (BlockPos s : stations) {
                double v = best.getOrDefault(s, 0.0);
                if (v > 0.0) c.received.merge(s, v, Double::sum);
            }
        }
    }

    /** Estaciones conectadas al generador (sin mirar pérdidas): define entre cuántas se reparte. */
    private static Set<BlockPos> reachableStations(ServerLevel level, BlockPos source) {
        Set<BlockPos> seen = new HashSet<>();
        Set<BlockPos> stations = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        seen.add(source);
        queue.add(source);
        while (!queue.isEmpty() && seen.size() < MAX_NODES) {
            BlockPos u = queue.poll();
            BlockState us = level.getBlockState(u);
            if (!u.equals(source) && !conducts(us)) continue;
            for (Edge e : neighbors(level, u, us)) {
                if (!seen.add(e.to())) continue;
                BlockState ws = level.getBlockState(e.to());
                if (isStation(ws)) stations.add(e.to());
                else if (conducts(ws)) queue.add(e.to());
            }
        }
        return stations;
    }

    /**
     * Máximo EV/s que puede llegar a cada bloque partiendo con {@code start}. Las transformaciones solo
     * reducen el valor (x0.5 y -reducción), así que una búsqueda "mejor primero" da el óptimo exacto.
     */
    private static Map<BlockPos, Double> bestFlow(ServerLevel level, BlockPos source, double start) {
        Map<BlockPos, Double> best = new HashMap<>();
        PriorityQueue<Map.Entry<BlockPos, Double>> queue =
                new PriorityQueue<>((a, b) -> Double.compare(b.getValue(), a.getValue()));
        best.put(source, start);
        queue.add(Map.entry(source, start));
        int expanded = 0;
        while (!queue.isEmpty() && expanded < MAX_NODES) {
            Map.Entry<BlockPos, Double> cur = queue.poll();
            BlockPos u = cur.getKey();
            double v = cur.getValue();
            if (v < best.getOrDefault(u, 0.0)) continue; // entrada vieja
            BlockState us = level.getBlockState(u);
            if (!u.equals(source) && !conducts(us)) continue; // estaciones y generadores no reenvían
            expanded++;
            for (Edge e : neighbors(level, u, us)) {
                BlockState ws = level.getBlockState(e.to());
                if (isGenerator(ws)) continue;
                double nv = e.jump() ? v * LINK_FACTOR : v;
                if (isResistor(ws)) nv = Math.max(0.0, nv - resistorReduction(ws));
                if (nv <= 0.0) continue;
                if (nv > best.getOrDefault(e.to(), 0.0) + 1.0E-9) {
                    best.put(e.to(), nv);
                    queue.add(Map.entry(e.to(), nv));
                }
            }
        }
        return best;
    }

    // =====================================================================================
    // Eventos: cualquier bloque de red puesto o quitado ensucia la caché
    // =====================================================================================

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        dirtyIfNetwork(event.getLevel(), event.getPlacedBlock());
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        dirtyIfNetwork(event.getLevel(), event.getState());
    }

    private static void dirtyIfNetwork(LevelAccessor level, BlockState state) {
        if (level instanceof ServerLevel sl && isNetworkBlock(state)) markDirty(sl);
    }

    @SubscribeEvent
    public static void onUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel sl) CACHES.remove(sl.dimension());
    }
}
