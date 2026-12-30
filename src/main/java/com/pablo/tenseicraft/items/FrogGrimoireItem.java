package com.pablo.tenseicraft.items;

import com.pablo.tenseicraft.magic.GrimoireElementHelper;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import io.redspace.ironsspellbooks.item.SpellBook;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;

import java.util.List;

/**
 * Grimorio Estelar de la Rana: grimorio alternativo en forma de estrella otorgado por la Ranita Errante.
 * Canaliza las invocaciones de la Sombra junto con los hechizos del Elemento Espiritual propio del jugador.
 * Elegir este grimorio es excluyente con el Grimorio de la Corte/Gremio y con el de Tomper.
 */
public class FrogGrimoireItem extends SpellBook {

    public FrogGrimoireItem() {
        super(12, new Properties().rarity(Rarity.EPIC).stacksTo(1).fireResistant());
        this.withAttribute(AttributeRegistry.MAX_MANA, 120.0D);
        this.withAttribute(AttributeRegistry.MANA_REGEN, 0.15D);
        this.withAttribute(AttributeRegistry.SPELL_POWER, 0.15D);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        if (cd != null) {
            CompoundTag tag = cd.copyTag();
            String elemId = tag.getString(GrimoireElementHelper.TAG_GRIMOIRE_ELEMENT);
            SpiritualSwordItem.BladeElement elem = SpiritualSwordItem.BladeElement.byId(elemId);
            if (elem != null && elem != SpiritualSwordItem.BladeElement.NONE) {
                tooltip.add(Component.translatable("item.tenseicraft.court_grimoire.element",
                        Component.translatable(elem.getTranslationKey()).withStyle(elem.getColor())));
            }
        }
        tooltip.add(Component.translatable("item.tenseicraft.frog_grimoire.desc1").withStyle(ChatFormatting.DARK_PURPLE));
        tooltip.add(Component.translatable("item.tenseicraft.frog_grimoire.desc2").withStyle(ChatFormatting.GRAY));
        com.pablo.tenseicraft.magic.SpecialGrimoireHelper.appendProgressTooltip(stack, tooltip);
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
