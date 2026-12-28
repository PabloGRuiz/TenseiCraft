package com.pablo.tenseicraft.blocks;

import com.pablo.tenseicraft.story.MainStoryEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Gate Rojo de Historia:
 * Bloque lógico invisible cuyo vórtice dimensional rojo carmesí gigante (igual que las Gates
 * del mod, pero rojo y más grande) se renderiza mediante {@code StoryRedGateRendererClient}.
 */
public class StoryRedGateBlock extends Block {

    private static final VoxelShape SHAPE = Block.box(-12.0, 0.0, 4.0, 28.0, 40.0, 12.0);

    public StoryRedGateBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (!level.isClientSide() && entity instanceof ServerPlayer serverPlayer) {
            MainStoryEvents.onStoryRedGateEntered(serverPlayer);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hitResult) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            MainStoryEvents.onStoryRedGateEntered(serverPlayer);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        for (int i = 0; i < 4; i++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double rad = 1.6 + random.nextDouble() * 1.1;
            double x = pos.getX() + 0.5 + Math.cos(angle) * rad;
            double y = pos.getY() + 2.2 + Math.sin(angle) * rad;
            double z = pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.4;
            level.addParticle(ParticleTypes.CRIMSON_SPORE, x, y, z, 0.0, 0.02, 0.0);
        }
        if (random.nextInt(3) == 0) {
            level.addParticle(ParticleTypes.FLAME,
                    pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 2.4,
                    pos.getY() + 0.8 + random.nextDouble() * 2.8,
                    pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.4,
                    0.0, 0.02, 0.0);
        }
        if (random.nextInt(70) == 0) {
            level.playLocalSound(pos.getX() + 0.5, pos.getY() + 2.0, pos.getZ() + 0.5,
                    SoundEvents.PORTAL_AMBIENT, SoundSource.BLOCKS, 0.6F, 0.65F, false);
        }
    }
}
