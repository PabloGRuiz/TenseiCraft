package com.pablo.tenseicraft.items;

import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.magic.GrimoireAffinity;
import com.pablo.tenseicraft.magic.GrimoireElementHelper;
import io.redspace.ironsspellbooks.item.SpellBook;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.fml.loading.FMLEnvironment;
import top.theillusivec4.curios.api.SlotContext;

import java.util.List;

/**
 * Grimorio Personal de la Corte (estilo Black Clover).
 * Único por jugador, indestructible e invocable únicamente mediante la tecla [X].
 */
public class CourtGrimoireItem extends SpellBook {

    public CourtGrimoireItem() {
        super(GrimoireElementHelper.GRIMOIRE_SLOTS, new Item.Properties().rarity(Rarity.EPIC).stacksTo(1).fireResistant());
    }

    @Override
    public boolean canEquipFromUse(SlotContext slotContext, ItemStack stack) {
        return false;
    }

    @Override
    public Component getName(ItemStack stack) {
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        if (cd != null) {
            CompoundTag tag = cd.copyTag();
            String elemId = tag.getString(GrimoireElementHelper.TAG_GRIMOIRE_ELEMENT);
            SpiritualSwordItem.BladeElement elem = SpiritualSwordItem.BladeElement.byId(elemId);
            if (elem != null && elem != SpiritualSwordItem.BladeElement.NONE) {
                return Component.translatable("item.tenseicraft.court_grimoire")
                        .withStyle(elem.getColor(), ChatFormatting.BOLD)
                        .append(Component.literal(" [").withStyle(ChatFormatting.DARK_GRAY))
                        .append(Component.translatable(elem.getTranslationKey()).withStyle(elem.getColor()))
                        .append(Component.literal("]").withStyle(ChatFormatting.DARK_GRAY));
            }
        }
        return Component.translatable("item.tenseicraft.court_grimoire")
                .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltipComponents, TooltipFlag tooltipFlag) {
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        if (cd != null) {
            CompoundTag tag = cd.copyTag();
            String owner = tag.getString(GrimoireElementHelper.TAG_GRIMOIRE_OWNER_NAME);
            String elemId = tag.getString(GrimoireElementHelper.TAG_GRIMOIRE_ELEMENT);
            SpiritualSwordItem.BladeElement elem = SpiritualSwordItem.BladeElement.byId(elemId);
            if (!owner.isEmpty()) {
                tooltipComponents.add(Component.translatable("item.tenseicraft.court_grimoire.owner", owner));
            }
            if (elem != null && elem != SpiritualSwordItem.BladeElement.NONE) {
                tooltipComponents.add(Component.translatable("item.tenseicraft.court_grimoire.element",
                        Component.translatable(elem.getTranslationKey()).withStyle(elem.getColor())));
            }
        }
        appendAffinityLines(stack, tooltipComponents);
        tooltipComponents.add(Component.translatable("item.tenseicraft.court_grimoire.summon_hint"));
        super.appendHoverText(stack, context, tooltipComponents, tooltipFlag);
    }

    /** Afinidad del Grimorio (X / 1000) + próximo hito; solo en cliente (lee los datos sincronizados del jugador local). */
    private static void appendAffinityLines(ItemStack stack, List<Component> tooltip) {
        if (!FMLEnvironment.dist.isClient()) return;
        PlayerRpgData data = ClientAccess.localData();
        if (data == null || !data.hasCourtGrimoire()) return;

        int affinity = data.getGrimoireAffinity();
        int filled = Math.min(20, Math.round(affinity / (float) data.getGrimoireAffinityMax() * 20));
        String bar = "|".repeat(filled);
        String rest = "|".repeat(20 - filled);
        tooltip.add(Component.translatable("item.tenseicraft.court_grimoire.affinity", affinity, data.getGrimoireAffinityMax())
                .withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.literal(" ").append(Component.literal(bar).withStyle(ChatFormatting.LIGHT_PURPLE))
                .append(Component.literal(rest).withStyle(ChatFormatting.DARK_GRAY)));

        SpiritualSwordItem.BladeElement elem = SpiritualSwordItem.BladeElement.byId(data.getSoulBladeElement());
        int next = GrimoireAffinity.nextMilestone(affinity);
        if (next < 0) {
            tooltip.add(Component.translatable("item.tenseicraft.court_grimoire.affinity_maxed")
                    .withStyle(ChatFormatting.GOLD));
        } else {
            tooltip.add(Component.translatable("item.tenseicraft.court_grimoire.next_milestone", next,
                    GrimoireAffinity.describeMilestone(next, elem)).withStyle(ChatFormatting.GRAY));
        }
        if (GrimoireAffinity.isHighManaZone(data)) {
            tooltip.add(Component.translatable("item.tenseicraft.court_grimoire.high_mana_zone")
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
    }

    /** Acceso aislado a clases de cliente (solo se carga si dist == CLIENT). */
    private static final class ClientAccess {
        private static PlayerRpgData localData() {
            net.minecraft.client.player.LocalPlayer player = net.minecraft.client.Minecraft.getInstance().player;
            return player != null ? player.getData(ModAttachments.PLAYER_RPG_DATA) : null;
        }
    }
}
