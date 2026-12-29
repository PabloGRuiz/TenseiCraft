package com.pablo.tenseicraft.worker;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.blocks.BasicStoneGeneratorBlock;
import com.pablo.tenseicraft.blocks.BasicWoodGeneratorBlock;
import com.pablo.tenseicraft.energy.BasicWoodGeneratorBlockEntity;
import com.pablo.tenseicraft.entities.TownswomanNpcEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Farmeo a distancia (AFB) y desconectado (AFK, solo servidores). Mientras el chunk de la base está descargado
 * nada se ejecuta; al volver a cargarse, cada trabajador calcula de una vez lo que habría producido:
 * <ul>
 *   <li>ritmo real (nivel, oficio, rasgo, herramienta y energía al irte) × 50 % conectado / 30 % desconectado;</li>
 *   <li>solo las horas de su turno, y como mucho {@link WorkerProgress#awayCapTicks(int)} (30 min a 12 h);</li>
 *   <li>limitado por la comida del Cofre Único, su espacio libre y la autonomía de los generadores.</li>
 * </ul>
 * Los informes de todos los trabajadores de un dueño se juntan en un solo mensaje.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class WorkerAwaySimulator {

    /** Ausencias más cortas que esto no se simulan (la IA real ya cubre esos huecos). */
    public static final long MIN_AWAY_TICKS = 1200L;
    private static final int MAX_DROP_ROLLS = 1500;
    private static final int AUTONOMY_RADIUS = 16;
    private static final long REPORT_DELAY_TICKS = 60L;

    private WorkerAwaySimulator() {}

    /** Resultado de una ausencia. */
    public record Result(String workerName, long awayTicks, Map<Item, Integer> produced, int levelsGained,
                         boolean ranOutOfFood, boolean chestFull, boolean noEnergy) {

        public int totalItems() {
            int t = 0;
            for (int v : produced.values()) t += v;
            return t;
        }
    }

    // ------------------------------------------------------------------ simulación

    /**
     * Simula la ausencia de un trabajador. {@code onlineTicks}/{@code offlineTicks}: cuánto de la ausencia estuvo
     * su dueño conectado y desconectado. Deposita lo producido en el Cofre Único y devuelve el informe (o null).
     */
    public static Result simulate(TownswomanNpcEntity worker, ServerLevel sl, long onlineTicks, long offlineTicks,
                                  double evMult, int step, int autonomyTicks) {
        if (!WorkerPresence.offlineFarmingAllowed(sl.getServer())) offlineTicks = 0L;
        long total = Math.max(0L, onlineTicks) + Math.max(0L, offlineTicks);
        if (total < MIN_AWAY_TICKS) return null;

        int level = worker.getWorkerLevel();
        WorkerTrait trait = worker.getTrait();
        long cap = WorkerProgress.awayCapTicks(level);
        if (total > cap) {
            double k = cap / (double) total;
            onlineTicks = Math.round(onlineTicks * k);
            offlineTicks = Math.round(offlineTicks * k);
            total = onlineTicks + offlineTicks;
        }
        double weighted = onlineTicks * WorkerProgress.AWAY_RATE + offlineTicks * WorkerProgress.OFFLINE_RATE;
        if (weighted <= 0.0D) return null;

        Container chest = worker.getChestContainer();
        if (chest == null) return null;

        Map<Item, Integer> produced = new LinkedHashMap<>();
        boolean noEnergy = false;
        boolean ranOutOfFood = false;
        int actions;
        RandomSource rnd = worker.getRandom();
        double eff = worker.getWorkEfficiency();
        double prod = worker.getWorkProductivity();

        if (worker.getWorkRole() == TownswomanNpcEntity.WorkRole.WORKSTATION && worker.getWorkstationPos() != null) {
            BlockPos station = worker.getWorkstationPos();
            BlockState st = sl.getBlockState(station);
            Item output;
            if (st.getBlock() instanceof BasicStoneGeneratorBlock) {
                output = Items.STONE;
            } else if (st.getBlock() instanceof BasicWoodGeneratorBlock) {
                output = sl.getBlockEntity(station) instanceof BasicWoodGeneratorBlockEntity be ? be.getSampleLog() : Items.OAK_LOG;
            } else {
                return null;
            }
            double workTicks = weighted * WorkerProgress.shiftFraction(level, trait);
            // Sin energía al irte, o se acabó el combustible antes de volver
            if (evMult <= 0.0D) {
                workTicks = 0.0D;
                noEnergy = true;
            } else if (autonomyTicks < total) {
                workTicks *= Math.max(0.0D, autonomyTicks) / (double) total;
                noEnergy = true;
            }
            double interval = WorkerProgress.stationInterval(evMult, eff);
            actions = interval == Double.MAX_VALUE ? 0 : (int) Math.floor(workTicks / interval);
            int items = (int) Math.floor(actions * (1.0D + prod) * Math.max(1, step) / 5.0D);

            // Comida: una por cada X objetos o cada Y ticks trabajados, lo que llegue antes
            int meals = (int) Math.ceil(Math.max(items / (double) WorkerProgress.itemsPerMeal(level, trait),
                    workTicks / WorkerProgress.workTicksPerMeal(level, trait)));
            int food = countFood(chest);
            if (meals > food) {
                double k = meals <= 0 ? 0.0D : food / (double) meals;
                items = (int) Math.floor(items * k);
                actions = (int) Math.floor(actions * k);
                meals = food;
                ranOutOfFood = true;
            }
            consumeFood(chest, meals);
            worker.setNeedsMeal(ranOutOfFood);
            if (items > 0) produced.put(output, items);
        } else if (worker.getWorkRole() == TownswomanNpcEntity.WorkRole.HOMESTEAD) {
            BlockPos home = worker.getChestPos();
            List<BlockPos> crops = findCrops(sl, home);
            int harvests = (int) Math.floor(crops.size() * weighted / WorkerProgress.CROP_CYCLE_TICKS);
            actions = harvests;
            if (harvests > 0 && !crops.isEmpty()) {
                int rolls = Math.min(harvests, MAX_DROP_ROLLS);
                double scale = harvests / (double) rolls;
                Map<Item, Double> acc = new HashMap<>();
                for (int i = 0; i < rolls; i++) {
                    BlockPos pos = crops.get(rnd.nextInt(crops.size()));
                    BlockState state = sl.getBlockState(pos);
                    if (!(state.getBlock() instanceof CropBlock crop)) continue;
                    List<ItemStack> drops = Block.getDrops(crop.getStateForAge(crop.getMaxAge()), sl, pos, null, worker, ItemStack.EMPTY);
                    Item seed = crop.asItem();
                    boolean replanted = false;
                    boolean bonus = rnd.nextDouble() < prod;
                    for (ItemStack d : drops) {
                        if (d.isEmpty()) continue;
                        int c = d.getCount();
                        if (!replanted && d.is(seed)) {
                            c--;
                            replanted = true;
                        }
                        if (bonus && !d.is(seed)) {
                            c++;
                            bonus = false;
                        }
                        if (c > 0) acc.merge(d.getItem(), (double) c, Double::sum);
                    }
                }
                acc.forEach((item, v) -> {
                    int n = (int) Math.round(v * scale);
                    if (n > 0) produced.put(item, n);
                });
            }
        } else {
            return null;
        }

        // Guardar en el Cofre Único: lo que no cabe se pierde
        boolean chestFull = false;
        Map<Item, Integer> stored = new LinkedHashMap<>();
        for (Map.Entry<Item, Integer> e : produced.entrySet()) {
            int left = e.getValue();
            int max = new ItemStack(e.getKey()).getMaxStackSize();
            while (left > 0) {
                int n = Math.min(left, max);
                ItemStack rest = HopperBlockEntity.addItem(null, chest, new ItemStack(e.getKey(), n), null);
                int put = n - rest.getCount();
                if (put > 0) stored.merge(e.getKey(), put, Integer::sum);
                left -= n;
                if (!rest.isEmpty()) {
                    chestFull = true;
                    break;
                }
            }
        }
        chest.setChanged();

        // XP y desgaste de la herramienta
        int before = worker.getWorkerLevel();
        int storedTotal = 0;
        for (int v : stored.values()) storedTotal += v;
        boolean homestead = worker.getWorkRole() == TownswomanNpcEntity.WorkRole.HOMESTEAD;
        worker.addWorkerXp(homestead ? Math.max(0, actions) * 2 : storedTotal);
        worker.wearWorkerToolBy(sl, Math.max(0, actions));
        int gained = worker.getWorkerLevel() - before;

        if (stored.isEmpty() && gained <= 0 && !ranOutOfFood && !noEnergy && !chestFull) return null;
        return new Result(worker.getDisplayName().getString(), total, stored, gained, ranOutOfFood, chestFull, noEnergy);
    }

    private static List<BlockPos> findCrops(ServerLevel sl, BlockPos home) {
        List<BlockPos> out = new ArrayList<>();
        if (home == null) return out;
        int r = TownswomanNpcEntity.HOMESTEAD_RADIUS;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                for (int dy = -3; dy <= 3; dy++) {
                    m.set(home.getX() + dx, home.getY() + dy, home.getZ() + dz);
                    if (!sl.isLoaded(m)) continue;
                    if (sl.getBlockState(m).getBlock() instanceof CropBlock) out.add(m.immutable());
                }
            }
        }
        return out;
    }

    /**
     * Cosecha por minuto de un trabajador en Modo Hogar, por producto: cada cultivo madura de media cada
     * {@link WorkerProgress#CROP_CYCLE_TICKS}; se descuenta la semilla de la replantación.
     */
    public static Map<Item, Double> homesteadRates(ServerLevel sl, TownswomanNpcEntity worker, double productivity) {
        Map<Item, Double> out = new LinkedHashMap<>();
        Map<Block, Integer> byCrop = new LinkedHashMap<>();
        Map<Block, BlockPos> samplePos = new HashMap<>();
        for (BlockPos pos : findCrops(sl, worker.getChestPos())) {
            Block b = sl.getBlockState(pos).getBlock();
            byCrop.merge(b, 1, Integer::sum);
            samplePos.putIfAbsent(b, pos);
        }
        double harvestsPerMinPerCrop = 1200.0D / WorkerProgress.CROP_CYCLE_TICKS;
        for (Map.Entry<Block, Integer> e : byCrop.entrySet()) {
            if (!(e.getKey() instanceof CropBlock crop)) continue;
            BlockPos pos = samplePos.get(e.getKey());
            Item seed = crop.asItem();
            // Media de unas pocas tiradas del botín de un cultivo maduro
            Map<Item, Double> perHarvest = new HashMap<>();
            int samples = 8;
            for (int i = 0; i < samples; i++) {
                boolean replanted = false;
                for (ItemStack d : Block.getDrops(crop.getStateForAge(crop.getMaxAge()), sl, pos, null, worker, ItemStack.EMPTY)) {
                    int c = d.getCount();
                    if (!replanted && d.is(seed)) {
                        c--;
                        replanted = true;
                    }
                    if (c > 0) perHarvest.merge(d.getItem(), c / (double) samples, Double::sum);
                }
            }
            double harvests = e.getValue() * harvestsPerMinPerCrop;
            boolean bonusGiven = false;
            for (Map.Entry<Item, Double> d : perHarvest.entrySet()) {
                double v = d.getValue();
                if (!bonusGiven && d.getKey() != seed) {
                    v += productivity;
                    bonusGiven = true;
                }
                out.merge(d.getKey(), v * harvests, Double::sum);
            }
        }
        return out;
    }

    /** Cultivos alrededor del Cofre Único (lo usa también la Computadora de Base). */
    public static int countCrops(ServerLevel sl, BlockPos home) {
        return findCrops(sl, home).size();
    }

    private static int countFood(Container c) {
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack st = c.getItem(i);
            if (!st.isEmpty() && st.has(DataComponents.FOOD)) n += st.getCount();
        }
        return n;
    }

    private static void consumeFood(Container c, int amount) {
        for (int i = 0; i < c.getContainerSize() && amount > 0; i++) {
            ItemStack st = c.getItem(i);
            if (!st.isEmpty() && st.has(DataComponents.FOOD)) {
                int take = Math.min(amount, st.getCount());
                st.shrink(take);
                amount -= take;
                if (st.isEmpty()) c.setItem(i, ItemStack.EMPTY);
            }
        }
    }

    // ------------------------------------------------------------------ informe agrupado por dueño

    private static final class Pending {
        long flushAt;
        long awayTicks;
        final Map<Item, Integer> items = new LinkedHashMap<>();
        int levels;
        final List<String> hungry = new ArrayList<>();
        final List<String> full = new ArrayList<>();
        final List<String> unpowered = new ArrayList<>();
    }

    private static final Map<UUID, Pending> PENDING = new HashMap<>();

    public static void queueReport(ServerLevel sl, UUID owner, Result r) {
        if (owner == null || r == null) return;
        Pending p = PENDING.computeIfAbsent(owner, k -> new Pending());
        p.flushAt = sl.getServer().overworld().getGameTime() + REPORT_DELAY_TICKS;
        p.awayTicks = Math.max(p.awayTicks, r.awayTicks());
        r.produced().forEach((item, n) -> p.items.merge(item, n, Integer::sum));
        p.levels += r.levelsGained();
        if (r.ranOutOfFood()) p.hungry.add(r.workerName());
        if (r.chestFull()) p.full.add(r.workerName());
        if (r.noEnergy()) p.unpowered.add(r.workerName());
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (PENDING.isEmpty()) return;
        long now = event.getServer().overworld().getGameTime();
        PENDING.entrySet().removeIf(entry -> {
            Pending p = entry.getValue();
            if (now < p.flushAt) return false;
            ServerPlayer owner = event.getServer().getPlayerList().getPlayer(entry.getKey());
            if (owner != null) owner.sendSystemMessage(buildMessage(p));
            return true;
        });
    }

    private static Component buildMessage(Pending p) {
        MutableComponent msg = Component.translatable("tenseicraft.worker.away.header",
                WorkerProgress.formatDuration(p.awayTicks)).withStyle(ChatFormatting.GOLD);
        if (p.items.isEmpty()) {
            msg.append(Component.translatable("tenseicraft.worker.away.nothing").withStyle(ChatFormatting.GRAY));
        } else {
            boolean first = true;
            for (Map.Entry<Item, Integer> e : p.items.entrySet()) {
                msg.append(Component.literal(first ? " " : ", ").withStyle(ChatFormatting.GRAY));
                msg.append(Component.literal(e.getValue() + " ").withStyle(ChatFormatting.WHITE));
                msg.append(new ItemStack(e.getKey()).getHoverName().copy().withStyle(ChatFormatting.WHITE));
                first = false;
            }
        }
        if (p.levels > 0) {
            msg.append(Component.translatable("tenseicraft.worker.away.levels", p.levels).withStyle(ChatFormatting.GREEN));
        }
        if (!p.hungry.isEmpty()) {
            msg.append(Component.translatable("tenseicraft.worker.away.hungry", String.join(", ", p.hungry)).withStyle(ChatFormatting.RED));
        }
        if (!p.unpowered.isEmpty()) {
            msg.append(Component.translatable("tenseicraft.worker.away.unpowered", String.join(", ", p.unpowered)).withStyle(ChatFormatting.RED));
        }
        if (!p.full.isEmpty()) {
            msg.append(Component.translatable("tenseicraft.worker.away.full", String.join(", ", p.full)).withStyle(ChatFormatting.YELLOW));
        }
        return msg;
    }

    /** Texto corto del último informe de un trabajador (para la Computadora de Base). */
    public static String summarize(Result r) {
        StringBuilder sb = new StringBuilder();
        sb.append(WorkerProgress.formatDuration(r.awayTicks())).append(": ");
        boolean first = true;
        for (Map.Entry<Item, Integer> e : r.produced().entrySet()) {
            if (!first) sb.append(", ");
            sb.append(e.getValue()).append(' ').append(new ItemStack(e.getKey()).getHoverName().getString());
            first = false;
        }
        if (first) sb.append('—');
        if (r.levelsGained() > 0) sb.append(" · +").append(r.levelsGained()).append(" Nv.");
        if (r.ranOutOfFood()) sb.append(" · ⚠🍞");
        if (r.noEnergy()) sb.append(" · ⚠⚡");
        if (r.chestFull()) sb.append(" · ⚠📦");
        return sb.length() > 120 ? sb.substring(0, 117) + "..." : sb.toString();
    }

    static int autonomyRadius() {
        return AUTONOMY_RADIUS;
    }
}
