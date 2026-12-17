package com.pablo.tenseicraft.gate;

import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.economy.TencEconomyHelper;
import com.pablo.tenseicraft.entities.GuildMasterNpcEntity;
import com.pablo.tenseicraft.items.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Piedra Mágica: núcleo que dejan los Portales. El Gremio las compra según su rango.
 * Usarla cerca del Maestro del Gremio vende todas las del inventario.
 */
public class MagicStoneItem extends Item {

    private static final String TAG_RANK = "GateRank";
    private static final long[] VALUE = {20L, 40L, 80L, 150L, 280L, 500L};

    public MagicStoneItem(Properties properties) {
        super(properties.rarity(Rarity.UNCOMMON));
    }

    public static ItemStack create(int rank, int count) {
        ItemStack s = new ItemStack(ModItems.MAGIC_STONE.get(), Math.max(1, count));
        CompoundTag tag = new CompoundTag();
        tag.putInt(TAG_RANK, Mth.clamp(rank, 0, 5));
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return s;
    }

    public static int rankOf(ItemStack stack) {
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        return cd == null ? 0 : Mth.clamp(cd.copyTag().getInt(TAG_RANK), 0, 5);
    }

    public static long valueOf(ItemStack stack) {
        return VALUE[rankOf(stack)];
    }

    @Override
    public Component getName(ItemStack stack) {
        AdventurerRank r = AdventurerRank.fromIndex(rankOf(stack));
        return Component.translatable("item.tenseicraft.magic_stone.ranked", r.getName()).withStyle(r.getColor());
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return rankOf(stack) >= 4;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (level.isClientSide() || !(player instanceof ServerPlayer sp)) {
            return InteractionResultHolder.sidedSuccess(held, level.isClientSide());
        }
        boolean nearMaster = !level.getEntitiesOfClass(GuildMasterNpcEntity.class, player.getBoundingBox().inflate(10.0)).isEmpty();
        if (!nearMaster) {
            sp.displayClientMessage(Component.translatable("tenseicraft.magic_stone.need_master").withStyle(ChatFormatting.YELLOW), true);
            return InteractionResultHolder.fail(held);
        }
        long total = 0L;
        int count = 0;
        var inv = sp.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.getItem() instanceof MagicStoneItem) {
                total += valueOf(s) * s.getCount();
                count += s.getCount();
                inv.setItem(i, ItemStack.EMPTY);
            }
        }
        if (count > 0) {
            TencEconomyHelper.deposit(sp, total);
            com.pablo.tenseicraft.quests.AdventurerPath.count(sp, "stones_sold", count);
            sp.sendSystemMessage(Component.translatable("tenseicraft.magic_stone.sold", count, total).withStyle(ChatFormatting.GOLD));
            level.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 1.2F);
        }
        return InteractionResultHolder.consume(ItemStack.EMPTY);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.tenseicraft.magic_stone.value", valueOf(stack)).withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("tooltip.tenseicraft.magic_stone.desc").withStyle(ChatFormatting.GRAY));
    }
}
