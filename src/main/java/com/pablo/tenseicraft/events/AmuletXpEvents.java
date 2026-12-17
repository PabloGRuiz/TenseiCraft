package com.pablo.tenseicraft.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.StatType;
import com.pablo.tenseicraft.items.AncientRingItem;
import com.pablo.tenseicraft.items.ExperienceAmuletItem;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.items.WarriorRingItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerXpEvent;
import top.theillusivec4.curios.api.CuriosApi;

import java.util.ArrayList;
import java.util.List;

/**
 * Gestiona el multiplicador de XP del Collar de Experiencia y la carga de XP de la Espada Espiritual.
 * (La antigua mecánica de imbuir/evolucionar accesorios con rayos fue eliminada: ahora se mejoran mediante la Reforja de Megu.)
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public class AmuletXpEvents {

    public static List<ItemStack> findAllEvolvableAccessories(Player player) {
        List<ItemStack> list = new ArrayList<>();
        var curiosOpt = CuriosApi.getCuriosInventory(player);
        if (curiosOpt.isPresent()) {
            var curiosInv = curiosOpt.get();
            curiosInv.findCurios(stack ->
                    stack.getItem() instanceof ExperienceAmuletItem
                            || stack.getItem() instanceof WarriorRingItem
                            || stack.getItem() instanceof AncientRingItem
            ).forEach(slotResult -> list.add(slotResult.stack()));
        }
        return list;
    }

    @SubscribeEvent
    public static void onPickupXp(PlayerXpEvent.PickupXp event) {
        Player player = event.getEntity();
        if (player.level().isClientSide()) {
            return;
        }

        List<ItemStack> accessories = findAllEvolvableAccessories(player);
        if (accessories.isEmpty()) {
            return;
        }

        int originalXp = event.getOrb().getValue();
        if (originalXp <= 0) {
            return;
        }

        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        int spiritPoints = (data != null) ? data.getTotalStatPoints(player, StatType.SPIRIT) : 0;
        float spiritBonusMultiplier = 1.0f + (spiritPoints * 0.001f);

        for (ItemStack accessory : accessories) {
            if (accessory.getItem() instanceof ExperienceAmuletItem) {
                int tier = ExperienceAmuletItem.getTier(accessory);
                float baseAmuletMultiplier = ExperienceAmuletItem.getXpMultiplier(tier);
                float totalMultiplier = baseAmuletMultiplier * spiritBonusMultiplier;

                if (totalMultiplier > 1.0f) {
                    int bonusXp = Math.round(originalXp * (totalMultiplier - 1.0f));
                    if (bonusXp > 0) {
                        player.giveExperiencePoints(bonusXp);
                    }
                }
                break;
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onSwordXpGain(PlayerXpEvent.XpChange event) {
        if (!(event.getEntity() instanceof ServerPlayer serverPlayer) || event.getEntity().level().isClientSide()) {
            return;
        }
        int gained = event.getAmount();
        if (gained <= 0) {
            return;
        }

        ItemStack targetSword = findUnboundChargeableSword(serverPlayer);
        if (targetSword.isEmpty()) {
            return;
        }

        SpiritualSwordItem.addStoredXp(targetSword, gained);
        if (SpiritualSwordItem.getStoredXp(targetSword) >= SpiritualSwordItem.XP_REQUIRED_TO_NAME) {
            SpiritualSwordItem.setReadyToName(targetSword, true);
            notifySwordReadyToName(serverPlayer);
        }
    }

    private static ItemStack findUnboundChargeableSword(ServerPlayer player) {
        ItemStack main = player.getMainHandItem();
        if (isUnboundChargeableSword(main)) return main;
        ItemStack off = player.getOffhandItem();
        if (isUnboundChargeableSword(off)) return off;
        for (ItemStack invStack : player.getInventory().items) {
            if (isUnboundChargeableSword(invStack)) {
                return invStack;
            }
        }
        return ItemStack.EMPTY;
    }

    private static boolean isUnboundChargeableSword(ItemStack stack) {
        return !stack.isEmpty()
                && stack.getItem() instanceof SpiritualSwordItem
                && !SpiritualSwordItem.isSoulBound(stack)
                && !SpiritualSwordItem.isReadyToName(stack);
    }

    public static void notifySwordReadyToName(ServerPlayer player) {
        if (player == null) return;

        ServerLevel sl = player.serverLevel();
        sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.9F, 1.35F);
        sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 1.2F);
        sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.9F, 1.0F);
        sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                player.getX(), player.getY() + 1.0, player.getZ(), 25, 0.45, 0.6, 0.45, 0.06);
        sl.sendParticles(ParticleTypes.ENCHANT,
                player.getX(), player.getY() + 1.1, player.getZ(), 30, 0.5, 0.7, 0.5, 0.14);

        MutableComponent nameBtn = Component.translatable("tenseicraft.spiritual_sword.voice.name_button")
                .withStyle(style -> style
                        .withColor(ChatFormatting.GOLD)
                        .withBold(true)
                        .withUnderlined(true)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/tenseicraft name_sword"))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                Component.translatable("tenseicraft.spiritual_sword.voice.name_button_hover"))));

        player.sendSystemMessage(Component.empty());
        player.sendSystemMessage(Component.translatable("tenseicraft.spiritual_sword.voice.header"));
        player.sendSystemMessage(Component.translatable("tenseicraft.spiritual_sword.voice.whisper"));
        player.sendSystemMessage(Component.empty().append(nameBtn));
        player.sendSystemMessage(Component.empty());
    }
}
