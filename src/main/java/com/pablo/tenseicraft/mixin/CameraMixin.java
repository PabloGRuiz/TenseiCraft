package com.pablo.tenseicraft.mixin;

import com.pablo.tenseicraft.client.cinematics.DefeatCinematicClient;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Cámara libre en la cinemática conjunta de la derrota: los eventos de NeoForge solo permiten girar la cámara, no
 * moverla. Fuera de la cinemática no hace nada.
 */
@Mixin(Camera.class)
public abstract class CameraMixin {

    @Shadow
    protected abstract void setPosition(Vec3 pos);

    @Inject(method = "setup", at = @At("TAIL"))
    private void tenseicraft$freeCamera(BlockGetter level, Entity entity, boolean detached, boolean mirrored, float partialTick,
                                        CallbackInfo ci) {
        Vec3 pos = DefeatCinematicClient.cameraPosition();
        if (pos != null) this.setPosition(pos);
    }
}
