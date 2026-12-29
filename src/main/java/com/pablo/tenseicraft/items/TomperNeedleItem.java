package com.pablo.tenseicraft.items;

import com.pablo.tenseicraft.entities.ThrownNeedleEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Aguja de Tomper: arma ligera de cuerpo a cuerpo y arrojadiza.
 * - Clic Izquierdo: estocadas rápidas y precisas.
 * - Clic Derecho: arroja una aguja enhebrada de alta velocidad que daña y ralentiza enemigos,
 *   o sutura y sana a aliados si impacta en un compañero.
 */
public class TomperNeedleItem extends SwordItem {

    public TomperNeedleItem() {
        super(Tiers.DIAMOND, new Properties()
                .rarity(Rarity.RARE)
                .stacksTo(1)
                .attributes(SwordItem.createAttributes(Tiers.DIAMOND, 2, -1.8F)));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.TRIDENT_THROW, SoundSource.PLAYERS, 0.75F, 1.45F + level.random.nextFloat() * 0.25F);

        if (!level.isClientSide) {
            ThrownNeedleEntity needle = new ThrownNeedleEntity(level, player);
            needle.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 2.35F, 0.6F);
            level.addFreshEntity(needle);
        }

        player.getCooldowns().addCooldown(this, 12);
        player.awardStat(Stats.ITEM_USED.get(this));
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.tenseicraft.tomper_needle.desc1").withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.translatable("item.tenseicraft.tomper_needle.desc2").withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
