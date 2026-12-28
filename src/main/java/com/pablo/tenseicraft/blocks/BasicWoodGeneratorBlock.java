package com.pablo.tenseicraft.blocks;

import com.pablo.tenseicraft.energy.BasicWoodGeneratorBlockEntity;
import com.pablo.tenseicraft.energy.VoidEnergyNetwork;
import com.pablo.tenseicraft.init.ModBlockEntities;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Estación de trabajo "Generador Básico de Madera":
 * Permite fijar un tronco de muestra (cualquier ítem con tag #minecraft:logs) y genera
 * ese mismo tipo de madera cada 5 interacciones manuales o mediante un Vasallo + Energía del Vacío (2-4 EV/s).
 */
public class BasicWoodGeneratorBlock extends Block implements EntityBlock {

    public static final int CLICKS_PER_LOG = 5;
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final IntegerProperty PROGRESS = IntegerProperty.create("progress", 0, CLICKS_PER_LOG - 1);

    private static final VoxelShape SHAPE = Block.box(1.0, 0.0, 1.0, 15.0, 14.0, 15.0);

    public BasicWoodGeneratorBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(PROGRESS, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PROGRESS);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState()
                .setValue(FACING, context.getHorizontalDirection().getOpposite())
                .setValue(PROGRESS, 0);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BasicWoodGeneratorBlockEntity(pos, state);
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
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide() && level instanceof ServerLevel serverLevel && !oldState.is(this)) {
            VoidEnergyNetwork.markDirty(serverLevel);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        super.onRemove(state, level, pos, newState, movedByPiston);
        if (!level.isClientSide() && level instanceof ServerLevel serverLevel && !newState.is(this)) {
            VoidEnergyNetwork.markDirty(serverLevel);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hitResult) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (level instanceof ServerLevel serverLevel) {
            if (player.isShiftKeyDown() && player instanceof ServerPlayer serverPlayer) {
                sendEnergyStatus(serverLevel, pos, serverPlayer);
            } else {
                interactWorkstation(serverLevel, pos, player);
            }
        }
        return InteractionResult.CONSUME;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hitResult) {
        // Si sostiene cualquier tronco (#minecraft:logs), fija la madera de muestra sin consumirla
        if (stack.is(ItemTags.LOGS)) {
            if (level.isClientSide()) {
                return ItemInteractionResult.SUCCESS;
            }
            if (level.getBlockEntity(pos) instanceof BasicWoodGeneratorBlockEntity be) {
                if (be.setSampleLog(stack.getItem())) {
                    level.playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.9F, 1.15F);
                    if (level instanceof ServerLevel serverLevel) {
                        serverLevel.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                                pos.getX() + 0.5, pos.getY() + 0.95, pos.getZ() + 0.5,
                                6, 0.2, 0.1, 0.2, 0.02);
                    }
                    player.displayClientMessage(
                            Component.translatable("tenseicraft.void_energy.wood.sample_set",
                                    stack.getHoverName().copy().withStyle(ChatFormatting.YELLOW))
                                    .withStyle(ChatFormatting.LIGHT_PURPLE),
                            true);
                }
            }
            return ItemInteractionResult.CONSUME;
        }

        if (player.isShiftKeyDown()) {
            if (!level.isClientSide() && level instanceof ServerLevel serverLevel && player instanceof ServerPlayer sp) {
                sendEnergyStatus(serverLevel, pos, sp);
            }
            return ItemInteractionResult.CONSUME;
        }

        if (level.isClientSide()) {
            return ItemInteractionResult.SUCCESS;
        }
        if (level instanceof ServerLevel serverLevel) {
            interactWorkstation(serverLevel, pos, player);
        }
        return ItemInteractionResult.CONSUME;
    }

    private static void sendEnergyStatus(ServerLevel level, BlockPos pos, ServerPlayer player) {
        double ev = VoidEnergyNetwork.getReceivedEvPerSec(level, pos);
        VoidEnergyNetwork.StationPowerStatus status = VoidEnergyNetwork.getBasicStationStatus(level, pos);
        Item sample = Items.OAK_LOG;
        if (level.getBlockEntity(pos) instanceof BasicWoodGeneratorBlockEntity be) {
            sample = be.getSampleLog();
        }
        String evStr = String.format("%.1f", ev);
        Component statusMsg = switch (status) {
            case UNPOWERED -> Component.translatable("tenseicraft.void_energy.station.unpowered", evStr)
                    .withStyle(ChatFormatting.GRAY);
            case ACTIVE -> Component.translatable("tenseicraft.void_energy.station.active", evStr,
                    String.format("%.1f", VoidEnergyNetwork.getBasicSpeedMultiplier(ev)))
                    .withStyle(ChatFormatting.GREEN);
            case OVERLOADED -> Component.translatable("tenseicraft.void_energy.station.overloaded", evStr)
                    .withStyle(ChatFormatting.RED);
        };
        player.displayClientMessage(
                statusMsg.copy()
                        .append(Component.literal(" | ").withStyle(ChatFormatting.DARK_GRAY))
                        .append(new ItemStack(sample).getHoverName().copy().withStyle(ChatFormatting.YELLOW)),
                true);
    }

    /**
     * Ejecuta una interacción de trabajo sobre el Generador Básico de Madera.
     * Respeta el estado de {@link VoidEnergyNetwork}: si está sobrecargada (>4 EV/s) se frena.
     * Si es un jugador, permite trabajo manual; si es un trabajador/vasallo (no jugador),
     * exige energía activa (2-4 EV/s).
     */
    public static boolean interactWorkstation(ServerLevel level, BlockPos pos, @Nullable LivingEntity worker) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof BasicWoodGeneratorBlock)) {
            return false;
        }

        double ev = VoidEnergyNetwork.getReceivedEvPerSec(level, pos);
        VoidEnergyNetwork.StationPowerStatus status = VoidEnergyNetwork.getBasicStationStatus(level, pos);

        if (status == VoidEnergyNetwork.StationPowerStatus.OVERLOADED) {
            level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.6F, 1.6F);
            level.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 0.95, pos.getZ() + 0.5,
                    8, 0.22, 0.15, 0.22, 0.02);
            level.sendParticles(ParticleTypes.WITCH, pos.getX() + 0.5, pos.getY() + 0.95, pos.getZ() + 0.5,
                    6, 0.25, 0.15, 0.25, 0.04);
            if (worker instanceof Player p) {
                p.displayClientMessage(
                        Component.translatable("tenseicraft.void_energy.station.overload_warn", String.format("%.1f", ev))
                                .withStyle(ChatFormatting.RED), true);
            }
            return false;
        }

        // Los vasallos/trabajadores no-jugador requieren energía activa (2-4 EV/s)
        if (!(worker instanceof Player) && status != VoidEnergyNetwork.StationPowerStatus.ACTIVE) {
            return false;
        }

        Item logItem = Items.OAK_LOG;
        if (level.getBlockEntity(pos) instanceof BasicWoodGeneratorBlockEntity be) {
            logItem = be.getSampleLog();
        }

        // Si está energizada cerca del máximo (3.5+ EV/s), cada interacción cuenta doble
        int step = (status == VoidEnergyNetwork.StationPowerStatus.ACTIVE && ev >= 3.5) ? 2 : 1;
        int current = state.getValue(PROGRESS);
        int next = current + step;

        if (next >= CLICKS_PER_LOG) {
            level.setBlock(pos, state.setValue(PROGRESS, 0), Block.UPDATE_ALL);

            ItemStack output = new ItemStack(logItem, 1);
            ItemEntity drop = new ItemEntity(
                    level,
                    pos.getX() + 0.5,
                    pos.getY() + 0.98,
                    pos.getZ() + 0.5,
                    output
            );
            drop.setDeltaMovement(
                    (level.random.nextDouble() - 0.5) * 0.08,
                    0.22,
                    (level.random.nextDouble() - 0.5) * 0.08
            );
            drop.setDefaultPickUpDelay();
            level.addFreshEntity(drop);

            level.playSound(null, pos, SoundEvents.WOOD_BREAK, SoundSource.BLOCKS, 0.85F, 1.15F);
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.50F, 1.35F);
            level.sendParticles(ParticleTypes.WITCH, pos.getX() + 0.5, pos.getY() + 0.95, pos.getZ() + 0.5,
                    7, 0.22, 0.12, 0.22, 0.02);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.OAK_LOG.defaultBlockState()),
                    pos.getX() + 0.5, pos.getY() + 0.95, pos.getZ() + 0.5,
                    8, 0.20, 0.12, 0.20, 0.05);

            if (worker instanceof Player p) {
                p.displayClientMessage(
                        Component.translatable("tenseicraft.void_energy.station.produced",
                                output.getHoverName().copy().withStyle(ChatFormatting.YELLOW))
                                .withStyle(ChatFormatting.LIGHT_PURPLE),
                        true);
            }
            return true;
        } else {
            level.setBlock(pos, state.setValue(PROGRESS, next), Block.UPDATE_ALL);
            float pitch = 0.85F + next * 0.12F;
            level.playSound(null, pos, SoundEvents.WOOD_HIT, SoundSource.BLOCKS, 0.75F, pitch);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.OAK_LOG.defaultBlockState()),
                    pos.getX() + 0.5, pos.getY() + 0.92, pos.getZ() + 0.5,
                    4, 0.15, 0.08, 0.15, 0.03);

            if (worker instanceof Player p) {
                p.displayClientMessage(Component.literal("⚒ " + next + " / " + CLICKS_PER_LOG)
                        .withStyle(ChatFormatting.GRAY), true);
            }
            return false;
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltipComponents, TooltipFlag tooltipFlag) {
        tooltipComponents.add(Component.translatable("tenseicraft.block.basic_wood_generator.tooltip")
                .withStyle(ChatFormatting.GRAY));
    }
}
