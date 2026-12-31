package com.pablo.tenseicraft.items.accessory;

import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurioItem;

import java.util.List;
import java.util.function.BiConsumer;

/**
 * Accesorio de Curios de TenseiCraft (anillo, collar, cinturón o amuleto). Su efecto especial vive en
 * {@link AccessoryEvents}; aquí solo están los atributos fijos y el tooltip.
 * <p>
 * Tooltip: una línea de ambientación ({@code item.tenseicraft.<id>.lore}) y una de efecto
 * ({@code item.tenseicraft.<id>.effect}), que es texto de sistema y puede llevar números.
 */
public class TenseiAccessoryItem extends Item implements ICurioItem {

    /** Atributos fijos del accesorio: recibe el id base del slot y el mapa a rellenar. */
    @FunctionalInterface
    public interface AttributeFiller extends BiConsumer<ResourceLocation, Multimap<Holder<Attribute>, AttributeModifier>> {}

    private final String id;
    private final boolean foil;
    private final AttributeFiller attributes;

    public TenseiAccessoryItem(Properties properties, String id, boolean foil, AttributeFiller attributes) {
        super(properties.stacksTo(1));
        this.id = id;
        this.foil = foil;
        this.attributes = attributes;
    }

    public TenseiAccessoryItem(Properties properties, String id, boolean foil) {
        this(properties, id, foil, (slotId, map) -> {});
    }

    public String accessoryId() {
        return id;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return foil || super.isFoil(stack);
    }

    @Override
    public Multimap<Holder<Attribute>, AttributeModifier> getAttributeModifiers(SlotContext slotContext, ResourceLocation slotId, ItemStack stack) {
        Multimap<Holder<Attribute>, AttributeModifier> map = LinkedHashMultimap.create();
        attributes.accept(slotId, map);
        return map;
    }

    @Override
    public boolean canEquipFromUse(SlotContext slotContext, ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.tenseicraft." + id + ".lore").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.translatable("item.tenseicraft." + id + ".effect").withStyle(ChatFormatting.AQUA));
        super.appendHoverText(stack, context, tooltip, flag);
    }

    /** True si la entidad lleva puesto este accesorio en cualquier ranura de Curios. */
    public static boolean isEquipped(LivingEntity entity, Item item) {
        if (entity == null || item == null) return false;
        return CuriosApi.getCuriosInventory(entity)
                .map(inv -> inv.isEquipped(item))
                .orElse(false);
    }
}
