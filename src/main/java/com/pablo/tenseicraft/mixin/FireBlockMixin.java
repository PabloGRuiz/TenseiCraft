package com.pablo.tenseicraft.mixin;

import com.pablo.tenseicraft.world.kingdom.SettlementRepairManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FireBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Anota los bloques que el fuego está a punto de consumir dentro de ciudades y aldeas, para que
 * {@link SettlementRepairManager} pueda reconstruirlos. {@code require = 0}: si una versión futura
 * cambia el método, simplemente no se registran quemaduras (nunca rompe el arranque).
 */
@Mixin(FireBlock.class)
public abstract class FireBlockMixin {

    @Inject(method = "checkBurnOut", require = 0,
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/level/block/state/BlockState;onCaughtFire(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Lnet/minecraft/world/entity/LivingEntity;)V"))
    private void tenseicraft$recordBurn(Level level, BlockPos pos, int chance, RandomSource random, int age,
                                        Direction face, CallbackInfo ci) {
        if (level instanceof ServerLevel sl) {
            SettlementRepairManager.recordBurn(sl, pos, level.getBlockState(pos));
        }
    }
}
