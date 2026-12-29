package com.pablo.tenseicraft.blocks;

import com.pablo.tenseicraft.energy.BasicWoodGeneratorBlockEntity;
import com.pablo.tenseicraft.energy.VoidConnectorBlockEntity;
import com.pablo.tenseicraft.energy.VoidEnergyNetwork;
import com.pablo.tenseicraft.energy.VoidGeneratorBlockEntity;
import com.pablo.tenseicraft.entities.TownswomanNpcEntity;
import com.pablo.tenseicraft.network.OpenBaseComputerPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Computadora de Base:
 * Terminal de monitoreo (solo lectura) que escanea un radio de 10 bloques a la redonda
 * y muestra en un mapa tipo maqueta las estaciones de trabajo, generadores de Energía del Vacío,
 * autonomía del combustible, potencias, cables, conectores, resistencias y trabajadores activos.
 */
public class BaseComputerBlock extends Block {

    public static final int SCAN_RADIUS = 10;
    public static final int SCAN_Y_RANGE = 6;

    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    private static final VoxelShape SHAPE = Block.box(1.0, 0.0, 1.0, 15.0, 15.0, 15.0);

    public BaseComputerBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rot) {
        return state.setValue(FACING, rot.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hitResult) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (level instanceof ServerLevel serverLevel && player instanceof ServerPlayer serverPlayer) {
            openMonitor(serverLevel, pos, serverPlayer);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (player.isShiftKeyDown()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide()) {
            return ItemInteractionResult.SUCCESS;
        }
        if (level instanceof ServerLevel serverLevel && player instanceof ServerPlayer serverPlayer) {
            openMonitor(serverLevel, pos, serverPlayer);
        }
        return ItemInteractionResult.CONSUME;
    }

    /** Escanea el radio de 10 bloques a la redonda y envía el mapa maqueta al cliente. */
    public static void openMonitor(ServerLevel level, BlockPos origin, ServerPlayer player) {
        level.playSound(null, origin, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.6F, 1.35F);

        List<OpenBaseComputerPayload.NodeInfo> nodes = new ArrayList<>();

        // Primero recolectamos trabajadores contratados en el radio para saber qué estaciones tienen operario asignado
        AABB box = new AABB(origin).inflate(SCAN_RADIUS + 1.0, SCAN_Y_RANGE + 2.0, SCAN_RADIUS + 1.0);
        List<TownswomanNpcEntity> workers = level.getEntitiesOfClass(TownswomanNpcEntity.class, box,
                TownswomanNpcEntity::isHiredWorker);

        Set<BlockPos> staffedStations = new HashSet<>();
        for (TownswomanNpcEntity w : workers) {
            BlockPos ws = w.getWorkstationPos();
            if (ws != null) {
                staffedStations.add(ws);
            }
        }

        // 1) Escanear bloques de la red de energía y estaciones en 21x21x13
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -SCAN_RADIUS; dx <= SCAN_RADIUS; dx++) {
            for (int dz = -SCAN_RADIUS; dz <= SCAN_RADIUS; dz++) {
                for (int dy = -SCAN_Y_RANGE; dy <= SCAN_Y_RANGE; dy++) {
                    cursor.set(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);
                    BlockState st = level.getBlockState(cursor);
                    Block b = st.getBlock();

                    if (b instanceof BaseComputerBlock && dx == 0 && dy == 0 && dz == 0) {
                        nodes.add(new OpenBaseComputerPayload.NodeInfo(
                                0, 0, 0,
                                OpenBaseComputerPayload.KIND_COMPUTER,
                                OpenBaseComputerPayload.STATUS_ACTIVE,
                                0.0f, 0, "", 0, 0, false));
                    } else if (b instanceof VoidEnergyGeneratorBlock) {
                        double ev = 0.0;
                        int burnTicks = 0;
                        if (level.getBlockEntity(cursor) instanceof VoidGeneratorBlockEntity gen) {
                            ev = gen.getCurrentEvPerSec();
                            burnTicks = gen.getRemainingBurnTicks();
                        }
                        int status = (ev > 0.0 && burnTicks > 0)
                                ? OpenBaseComputerPayload.STATUS_ACTIVE
                                : OpenBaseComputerPayload.STATUS_OFF;
                        nodes.add(new OpenBaseComputerPayload.NodeInfo(
                                dx, dy, dz,
                                OpenBaseComputerPayload.KIND_GENERATOR,
                                status,
                                (float) ev, burnTicks, "", 0, 0, false));
                    } else if (b instanceof VoidCableBlock) {
                        nodes.add(new OpenBaseComputerPayload.NodeInfo(
                                dx, dy, dz,
                                OpenBaseComputerPayload.KIND_CABLE,
                                OpenBaseComputerPayload.STATUS_ACTIVE,
                                0.0f, 0, "", 0, 0, false));
                    } else if (b instanceof VoidConnectorBlock) {
                        int linkDx = 0;
                        int linkDz = 0;
                        boolean hasLink = false;
                        int status = OpenBaseComputerPayload.STATUS_OFF;
                        if (level.getBlockEntity(cursor) instanceof VoidConnectorBlockEntity conn) {
                            BlockPos linked = conn.getLinkedPos();
                            if (linked != null) {
                                linkDx = linked.getX() - origin.getX();
                                linkDz = linked.getZ() - origin.getZ();
                                hasLink = true;
                                status = OpenBaseComputerPayload.STATUS_ACTIVE;
                            }
                        }
                        nodes.add(new OpenBaseComputerPayload.NodeInfo(
                                dx, dy, dz,
                                OpenBaseComputerPayload.KIND_CONNECTOR,
                                status,
                                0.0f, 0, "", linkDx, linkDz, hasLink));
                    } else if (b instanceof VoidResistorBlock) {
                        double red = VoidResistorBlock.getReductionForLevel(st.getValue(VoidResistorBlock.LEVEL));
                        nodes.add(new OpenBaseComputerPayload.NodeInfo(
                                dx, dy, dz,
                                OpenBaseComputerPayload.KIND_RESISTOR,
                                st.getValue(VoidResistorBlock.LEVEL),
                                (float) red, 0, "", 0, 0, false));
                    } else if (b instanceof BasicStoneGeneratorBlock) {
                        BlockPos imm = cursor.immutable();
                        double ev = VoidEnergyNetwork.getReceivedEvPerSec(level, imm);
                        VoidEnergyNetwork.StationPowerStatus ps = VoidEnergyNetwork.getBasicStationStatus(level, imm);
                        boolean hasWorker = staffedStations.contains(imm);
                        int status = switch (ps) {
                            case OVERLOADED -> OpenBaseComputerPayload.STATUS_OVERLOADED;
                            case ACTIVE -> hasWorker ? OpenBaseComputerPayload.STATUS_WORKING : OpenBaseComputerPayload.STATUS_IDLE_POWERED;
                            case UNPOWERED -> OpenBaseComputerPayload.STATUS_OFF;
                        };
                        nodes.add(new OpenBaseComputerPayload.NodeInfo(
                                dx, dy, dz,
                                OpenBaseComputerPayload.KIND_STONE_GEN,
                                status,
                                (float) ev, hasWorker ? 1 : 0, "", 0, 0, false));
                    } else if (b instanceof BasicWoodGeneratorBlock) {
                        BlockPos imm = cursor.immutable();
                        double ev = VoidEnergyNetwork.getReceivedEvPerSec(level, imm);
                        VoidEnergyNetwork.StationPowerStatus ps = VoidEnergyNetwork.getBasicStationStatus(level, imm);
                        boolean hasWorker = staffedStations.contains(imm);
                        int status = switch (ps) {
                            case OVERLOADED -> OpenBaseComputerPayload.STATUS_OVERLOADED;
                            case ACTIVE -> hasWorker ? OpenBaseComputerPayload.STATUS_WORKING : OpenBaseComputerPayload.STATUS_IDLE_POWERED;
                            case UNPOWERED -> OpenBaseComputerPayload.STATUS_OFF;
                        };
                        String sampleName = "";
                        if (level.getBlockEntity(imm) instanceof BasicWoodGeneratorBlockEntity wbe) {
                            sampleName = wbe.getSampleLog().getDescriptionId();
                        }
                        nodes.add(new OpenBaseComputerPayload.NodeInfo(
                                dx, dy, dz,
                                OpenBaseComputerPayload.KIND_WOOD_GEN,
                                status,
                                (float) ev, hasWorker ? 1 : 0, sampleName, 0, 0, false));
                    }
                }
            }
        }

        // 2) Agregar trabajadores contratados dentro del radio
        for (TownswomanNpcEntity w : workers) {
            int dx = (int) Math.round(w.getX() - origin.getX() - 0.5);
            int dy = (int) Math.round(w.getY() - origin.getY());
            int dz = (int) Math.round(w.getZ() - origin.getZ() - 0.5);
            if (Math.abs(dx) > SCAN_RADIUS || Math.abs(dz) > SCAN_RADIUS) continue;
            TownswomanNpcEntity.WorkerAlert alert = w.getWorkerAlert();
            int status = (alert != TownswomanNpcEntity.WorkerAlert.NONE)
                    ? OpenBaseComputerPayload.STATUS_OVERLOADED
                    : (w.getWorkstationPos() != null ? OpenBaseComputerPayload.STATUS_WORKING : OpenBaseComputerPayload.STATUS_ACTIVE);
            String label = w.getDisplayName().getString() + "|" + w.getWorkerAlertLangKey();
            nodes.add(new OpenBaseComputerPayload.NodeInfo(
                    dx, dy, dz,
                    OpenBaseComputerPayload.KIND_WORKER,
                    status,
                    0.0f, w.getWorkstationPos() != null ? 1 : 0, label, 0, 0, false));
        }

        // 3) Fichas de trabajadores y producción estimada por minuto (en turno, al 100 %)
        List<OpenBaseComputerPayload.WorkerRow> rows = new ArrayList<>();
        java.util.Map<net.minecraft.world.item.Item, Double> totals = new java.util.LinkedHashMap<>();
        for (TownswomanNpcEntity w : workers) {
            java.util.Map<net.minecraft.world.item.Item, Double> rates = workerRates(level, w);
            double perMin = 0.0;
            for (var e : rates.entrySet()) {
                perMin += e.getValue();
                totals.merge(e.getKey(), e.getValue(), Double::sum);
            }
            rows.add(new OpenBaseComputerPayload.WorkerRow(
                    w.getDisplayName().getString(), w.getWorkerRank(), w.getWorkerLevel(),
                    w.getOficio().ordinal(), w.getTrait().ordinal(),
                    (int) Math.round(w.getWorkEfficiency() * 100.0), (float) perMin,
                    w.getWorkerAlertLangKey(), w.getLastAwayReport()));
        }
        rows.sort((a, b) -> Integer.compare(b.level(), a.level()));
        List<OpenBaseComputerPayload.ProdRow> prod = new ArrayList<>();
        totals.entrySet().stream()
                .sorted((a, b) -> Double.compare(b.getValue(), a.getValue()))
                .forEach(e -> prod.add(new OpenBaseComputerPayload.ProdRow(e.getKey().getDescriptionId(), e.getValue().floatValue())));

        PacketDistributor.sendToPlayer(player, new OpenBaseComputerPayload(origin, SCAN_RADIUS, nodes, rows, prod));
    }

    /** Objetos por minuto que produce un trabajador durante su turno, por material. */
    private static java.util.Map<net.minecraft.world.item.Item, Double> workerRates(ServerLevel level, TownswomanNpcEntity w) {
        java.util.Map<net.minecraft.world.item.Item, Double> out = new java.util.LinkedHashMap<>();
        if (w.getWorkerStatus() != TownswomanNpcEntity.WorkerStatus.WORKING) return out;
        double eff = w.getWorkEfficiency();
        double prod = w.getWorkProductivity();
        if (w.getWorkRole() == TownswomanNpcEntity.WorkRole.WORKSTATION && w.getWorkstationPos() != null) {
            BlockPos station = w.getWorkstationPos();
            if (!level.isLoaded(station)) return out;
            double ev = VoidEnergyNetwork.getReceivedEvPerSec(level, station);
            VoidEnergyNetwork.StationPowerStatus ps = VoidEnergyNetwork.getBasicStationStatus(level, station);
            if (ps != VoidEnergyNetwork.StationPowerStatus.ACTIVE) return out;
            int step = ev >= 3.5 ? 2 : 1;
            double perMin = com.pablo.tenseicraft.worker.WorkerProgress.stationItemsPerMinute(
                    VoidEnergyNetwork.getBasicSpeedMultiplier(ev), step, eff, prod);
            BlockState st = level.getBlockState(station);
            net.minecraft.world.item.Item item = null;
            if (st.getBlock() instanceof BasicStoneGeneratorBlock) {
                item = net.minecraft.world.item.Items.STONE;
            } else if (st.getBlock() instanceof BasicWoodGeneratorBlock) {
                item = level.getBlockEntity(station) instanceof BasicWoodGeneratorBlockEntity wbe
                        ? wbe.getSampleLog() : net.minecraft.world.item.Items.OAK_LOG;
            }
            if (item != null && perMin > 0.0) out.put(item, perMin);
        } else if (w.getWorkRole() == TownswomanNpcEntity.WorkRole.HOMESTEAD && w.getChestPos() != null) {
            out.putAll(com.pablo.tenseicraft.worker.WorkerAwaySimulator.homesteadRates(level, w, prod));
        }
        return out;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltipComponents, TooltipFlag tooltipFlag) {
        tooltipComponents.add(Component.translatable("tenseicraft.block.base_computer.tooltip")
                .withStyle(ChatFormatting.GRAY));
    }
}
