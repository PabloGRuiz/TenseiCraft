package com.pablo.tenseicraft.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pablo.tenseicraft.entities.GrimoireBearer;
import com.pablo.tenseicraft.items.ModItems;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Los magos con grimorio flotante (Corte, Erika, forajidos, cultistas...) llevan el libro de la Corte
 * en la mano secundaria solo como marca de clase: no se dibuja, ya se ve el grimorio invocado a su lado.
 * {@code require = 0}: si el método cambia en otra versión, simplemente se vuelve a ver el libro.
 */
@Mixin(ItemInHandLayer.class)
public abstract class ItemInHandLayerMixin {

    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true, require = 0)
    private void tenseicraft$hideBearerGrimoire(LivingEntity entity, ItemStack stack, ItemDisplayContext context,
                                               HumanoidArm arm, PoseStack poseStack, MultiBufferSource buffer,
                                               int packedLight, CallbackInfo ci) {
        if (entity instanceof GrimoireBearer && stack.is(ModItems.COURT_GRIMOIRE.get())) {
            ci.cancel();
        }
    }
}
