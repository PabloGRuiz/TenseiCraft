package com.pablo.tenseicraft.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.network.ModNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;

@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public class MagicAdvancementEvents {

    public static final String SKILL_ID = "magic_affinity";
    private static final ResourceLocation ENCHANT_ADVANCEMENT = ResourceLocation.withDefaultNamespace("story/enchant_item");

    @SubscribeEvent
    public static void onAdvancementEarn(AdvancementEvent.AdvancementEarnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        AdvancementHolder advancement = event.getAdvancement();
        if (advancement != null && advancement.id().equals(ENCHANT_ADVANCEMENT)) {
            unlockMagicAffinity(player);
        }
    }

    public static void checkRetroactiveAdvancement(ServerPlayer player) {
        if (player == null || player.server == null) {
            return;
        }

        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data != null && !data.hasSkill(SKILL_ID)) {
            AdvancementHolder adv = player.server.getAdvancements().get(ENCHANT_ADVANCEMENT);
            if (adv != null && player.getAdvancements().getOrStartProgress(adv).isDone()) {
                unlockMagicAffinity(player);
            }
        }
    }

    private static void unlockMagicAffinity(ServerPlayer player) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || data.hasSkill(SKILL_ID)) {
            return;
        }

        data.unlockSkill(SKILL_ID);
        ModNetworking.syncToPlayer(player);

        // Tensura Voice of the World Screen Toast + Fanfare
        com.pablo.tenseicraft.skills.WorldVoice.announce(player, "habilidad_desbloqueada",
                Component.translatable("tenseicraft.skilltree.voice_unlocked",
                        Component.translatable("tenseicraft.magic.skill.name")));

        // Tensura Chat Announcement
        player.sendSystemMessage(Component.empty());
        player.sendSystemMessage(Component.translatable("tenseicraft.magic.votw.header").withStyle(ChatFormatting.BOLD));
        player.sendSystemMessage(Component.translatable("tenseicraft.magic.votw.condition"));
        player.sendSystemMessage(Component.translatable("tenseicraft.magic.votw.effect"));
        player.sendSystemMessage(Component.translatable("tenseicraft.magic.votw.chants_header"));
        player.sendSystemMessage(Component.translatable("tenseicraft.magic.votw.chant_physical"));
        player.sendSystemMessage(Component.translatable("tenseicraft.magic.votw.chant_agility"));
        player.sendSystemMessage(Component.translatable("tenseicraft.magic.votw.chant_fireball"));
        player.sendSystemMessage(Component.translatable("tenseicraft.magic.votw.chant_channel"));
        player.sendSystemMessage(Component.empty());
    }
}
