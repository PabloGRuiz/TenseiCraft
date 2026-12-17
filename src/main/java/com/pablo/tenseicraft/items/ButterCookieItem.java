package com.pablo.tenseicraft.items;

import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.events.ModAttributesHandler;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Butter Cookie (Galleta de Mantequilla Encantada):
 * Drop ultra-raro de NPCs (0.005%) y garantizado (100%) al derrotar a Leo.
 * Al comerla sube +1 nivel RPG. En el tope de rango (o nivel 90) esa XP pasa a Maestría/Dominio.
 * Sin Bendición Divina no se consume.
 */
public class ButterCookieItem extends Item {

    public static final FoodProperties BUTTER_COOKIE_FOOD = new FoodProperties.Builder()
            .nutrition(2)
            .saturationModifier(0.6F)
            .alwaysEdible()
            .fast()
            .build();

    public ButterCookieItem(Properties properties) {
        super(properties.rarity(Rarity.EPIC).food(BUTTER_COOKIE_FOOD));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (!level.isClientSide() && entity instanceof ServerPlayer p) {
            PlayerRpgData pre = p.getData(ModAttachments.PLAYER_RPG_DATA);
            if (pre == null || !pre.hasDivineBlessingUnlocked()) {
                // Sin la Bendición Divina todavía no existe el Nivel RPG: no se consume
                p.displayClientMessage(Component.translatable("tenseicraft.item.butter_cookie.no_blessing")
                        .withStyle(ChatFormatting.YELLOW), true);
                p.inventoryMenu.sendAllDataToRemote();
                return stack;
            }
        }
        ItemStack result = super.finishUsingItem(stack, level, entity);
        if (!level.isClientSide() && level instanceof ServerLevel sl && entity instanceof ServerPlayer player) {
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null && data.hasDivineBlessingUnlocked()) {
                boolean capped = data.isLevelCapped();
                data.grantOneRpgLevel(player);
                ModAttributesHandler.updatePlayerAttributes(player);
                ModNetworking.syncToPlayer(player);
                player.displayClientMessage(
                        (capped
                                ? Component.translatable("tenseicraft.item.butter_cookie.eaten_capped")
                                : Component.translatable("tenseicraft.item.butter_cookie.eaten", data.getRpgLevel()))
                                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                        true
                );
            }

            SpawnVfx3dPayload.sendNobleAura(sl, player.getX(), player.getY() + 0.05D, player.getZ(), 0xFFE07A, 1.35F, 26);
            sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0F, 1.25F);
        }
        return result;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.tenseicraft.butter_cookie.desc").withStyle(ChatFormatting.GOLD));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
