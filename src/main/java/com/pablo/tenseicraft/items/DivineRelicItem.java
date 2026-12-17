package com.pablo.tenseicraft.items;

import com.pablo.tenseicraft.data.GreekGod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.divine.DivinePowers;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Reliquia Divina: se gana al superar la Prueba de la Reliquia (300 de Afinidad).
 * Clic derecho: habilidad del dios. Agacharse + clic derecho (Avatar a nivel 90): Forma de Avatar.
 * Solo responde a quien tiene a ese dios como patrón y superó su prueba.
 */
public class DivineRelicItem extends Item {

    private final GreekGod god;

    public DivineRelicItem(GreekGod god) {
        super(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant());
        this.god = god;
    }

    public GreekGod getGod() {
        return god;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide() || !(player instanceof ServerPlayer sp)) {
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }
        PlayerRpgData data = sp.getData(ModAttachments.PLAYER_RPG_DATA);
        boolean worthy = sp.isCreative()
                || (data != null && data.hasDivineRelic() && data.getPatronGod() == god);
        if (!worthy) {
            sp.displayClientMessage(Component.translatable("tenseicraft.relic.unworthy", god.getDisplayNameComponent())
                    .withStyle(ChatFormatting.GRAY), true);
            return InteractionResultHolder.fail(stack);
        }

        if (sp.isShiftKeyDown() && data != null && data.isAvatarAwakened()) {
            DivinePowers.tryAvatarForm(sp, god);
            return InteractionResultHolder.consume(stack);
        }

        if (!DivinePowers.useRelic(sp, god)) {
            return InteractionResultHolder.fail(stack);
        }
        int cd = DivinePowers.relicCooldownSeconds(god) * 20;
        if (data != null && data.isDivineAvatar()) cd = (int) (cd * 0.7);
        sp.getCooldowns().addCooldown(this, cd);
        sp.displayClientMessage(Component.translatable("tenseicraft.relic." + god.getId() + ".used")
                .withStyle(god.getColor()), true);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tenseicraft.relic.of", god.getBadge()));
        tooltip.add(Component.translatable("tenseicraft.relic." + god.getId() + ".ability").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("tenseicraft.relic." + god.getId() + ".desc").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tenseicraft.relic.cooldown", DivinePowers.relicCooldownSeconds(god))
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("tenseicraft.relic.scaling").withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("tenseicraft.relic.avatar_hint").withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.translatable("tenseicraft.relic.soulbound").withStyle(ChatFormatting.DARK_PURPLE));
    }
}
