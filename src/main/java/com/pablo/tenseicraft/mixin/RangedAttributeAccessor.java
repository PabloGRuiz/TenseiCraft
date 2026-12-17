package com.pablo.tenseicraft.mixin;

import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Permite modificar el tope ({@code maxValue}, campo final) de un {@link RangedAttribute} vanilla.
 * Sustituye al antiguo acceso por reflexión, que dependía del nombre del campo y tenía una búsqueda de respaldo frágil.
 */
@Mixin(RangedAttribute.class)
public interface RangedAttributeAccessor {

    @Mutable
    @Accessor("maxValue")
    void tenseicraft$setMaxValue(double maxValue);
}
