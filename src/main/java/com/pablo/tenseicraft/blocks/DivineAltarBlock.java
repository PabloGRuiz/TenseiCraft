package com.pablo.tenseicraft.blocks;

import com.pablo.tenseicraft.data.GreekGod;
import com.pablo.tenseicraft.divine.DivineShrineManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Altar de un Santuario Divino. El dios se guarda en la propiedad "god" (índice de GreekGod).
 * Clic derecho: entregar ofrenda, recuperar la Reliquia o rezar (una vez por día).
 */
public class DivineAltarBlock extends Block {

    public static final IntegerProperty GOD = IntegerProperty.create("god", 0, GreekGod.values().length - 1);

    public DivineAltarBlock(Properties properties) {
        super(properties);
        registerDefaultState(this.stateDefinition.any().setValue(GOD, 0));
    }

    public static GreekGod godOf(BlockState state) {
        GreekGod[] all = GreekGod.values();
        int idx = state.getValue(GOD);
        return all[Math.max(0, Math.min(all.length - 1, idx))];
    }

    public static BlockState forGod(Block block, GreekGod god) {
        return block.defaultBlockState().setValue(GOD, god.ordinal());
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(GOD);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide() && player instanceof ServerPlayer sp) {
            DivineShrineManager.onAltarUse(sp, pos, godOf(state));
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(3) == 0) {
            level.addParticle(ParticleTypes.END_ROD,
                    pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 0.6,
                    pos.getY() + 1.1,
                    pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.6,
                    0.0, 0.03, 0.0);
        }
        if (random.nextInt(5) == 0) {
            level.addParticle(ParticleTypes.ENCHANT,
                    pos.getX() + 0.5, pos.getY() + 1.6, pos.getZ() + 0.5,
                    (random.nextDouble() - 0.5) * 1.5, -0.6, (random.nextDouble() - 0.5) * 1.5);
        }
    }
}
