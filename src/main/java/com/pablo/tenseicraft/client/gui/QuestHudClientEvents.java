package com.pablo.tenseicraft.client.gui;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.quests.GuildContractManager;
import com.pablo.tenseicraft.quests.LetterDeliveryManager;
import com.pablo.tenseicraft.quests.PlayerQuestData;
import com.pablo.tenseicraft.quests.Quest;
import com.pablo.tenseicraft.quests.QuestRegistry;
import com.pablo.tenseicraft.quests.QuestType;
import com.pablo.tenseicraft.ui.UiCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID, value = Dist.CLIENT)
public class QuestHudClientEvents {

    private static String toastTitle = "";
    private static String toastProgress = "";
    private static boolean toastCompleted = false;
    private static long toastStartTime = 0L;

    public static void triggerToast(String title, String progressText, boolean isCompleted) {
        toastTitle = title;
        toastProgress = progressText;
        toastCompleted = isCompleted;
        toastStartTime = System.currentTimeMillis();

        if (isCompleted) {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0F, 0.33F));
        } else {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.2F, 0.6F));
        }
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiLayerEvent.Post event) {
        if (!event.getName().equals(VanillaGuiLayers.CHAT)) {
            return;
        }

        GuiGraphics guiGraphics = event.getGuiGraphics();
        Font font = Minecraft.getInstance().font;

        // 1. Rastreador de 1 línea: debajo del minimapa, o arriba a la derecha (y=10) si el minimapa está oculto
        int minimapBottom = TenseiMinimapHud.getMinimapBottomY();
        int topRightAnchorY = (minimapBottom > 0) ? (minimapBottom + 6) : 10;
        int trackerBottomY = renderPinnedQuestTracker(guiGraphics, font, topRightAnchorY);

        // 2. Toast de misión: debajo del rastreador (o en su lugar si no hay misión fijada), nunca a la izquierda del minimapa
        long elapsed = System.currentTimeMillis() - toastStartTime;
        boolean toastVisible = elapsed < 4000L && !toastTitle.isEmpty();

        if (toastVisible) {
            float alpha = 1.0F;
            if (elapsed < 300L) {
                alpha = elapsed / 300.0F;
            } else if (elapsed > 3200L) {
                alpha = 1.0F - ((elapsed - 3200.0F) / 800.0F);
            }
            alpha = Math.max(0.0F, Math.min(1.0F, alpha));
            int alphaInt = (int) (alpha * 255.0F);
            if (alphaInt > 4) {
                int screenWidth = guiGraphics.guiWidth();
                int width = Math.min(186, screenWidth - 20);
                int height = 28;
                int x = screenWidth - width - 10;
                int y = (trackerBottomY > 0) ? (trackerBottomY + 4) : topRightAnchorY;

                int bgAlpha = (int) (alpha * 230.0F) << 24;
                int borderAlpha = (int) (alpha * 255.0F) << 24;

                UiCategory toastCat = toastCompleted ? UiCategory.SIDE : UiCategory.MAIN;
                int bgColor = bgAlpha | 0x12141F;
                int borderColor = borderAlpha | (toastCat.color & 0x00FFFFFF);

                guiGraphics.fill(x, y, x + width, y + height, bgColor);
                guiGraphics.renderOutline(x, y, width, height, borderColor);

                String prefix = toastCompleted ? "★ " : "📜 ";
                String resolvedTitle = resolveClientText(toastTitle);
                String fullTitle = prefix + resolvedTitle;
                if (font.width(fullTitle) > width - 12) {
                    fullTitle = font.plainSubstrByWidth(fullTitle, width - 20) + "...";
                }
                guiGraphics.drawString(font, Component.literal(fullTitle), x + 6, y + 5, borderColor, false);

                String subText;
                if ("tenseicraft.quest.toast.completed".equals(toastProgress)
                        || (toastCompleted && "¡Completada!".equals(toastProgress))) {
                    subText = I18n.get("tenseicraft.quest.toast.completed");
                } else if (toastProgress != null && toastProgress.startsWith("tenseicraft.")) {
                    subText = I18n.get(toastProgress);
                } else if (toastProgress != null && toastProgress.startsWith("§")) {
                    subText = toastProgress;
                } else {
                    subText = toastCompleted
                            ? I18n.get("tenseicraft.quest.toast.claim_reward")
                            : I18n.get("tenseicraft.quest.toast.progress", resolveClientText(toastProgress));
                }
                if (font.width(subText) > width - 12) {
                    subText = font.plainSubstrByWidth(subText, width - 20) + "...";
                }
                guiGraphics.drawString(font, Component.literal(subText), x + 6, y + 16, borderAlpha | (UiCategory.SERVICE.color & 0x00FFFFFF), false);
            }
        }
    }

    /** Dibuja el rastreador de 1 línea y devuelve su borde inferior Y (o 0 si no se mostró). */
    private static int renderPinnedQuestTracker(GuiGraphics guiGraphics, Font font, int startY) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.options.hideGui || mc.screen != null) {
            return 0;
        }

        PlayerQuestData questData = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        PlayerRpgData rpgData = player.getData(ModAttachments.PLAYER_RPG_DATA);
        String pinnedId = (questData != null) ? questData.getPinnedQuestId() : "";
        if (pinnedId == null || pinnedId.isEmpty()) {
            return 0;
        }

        Quest quest = QuestRegistry.getQuest(pinnedId);
        if (quest == null && com.pablo.tenseicraft.quests.CourtContractManager.isCourtContractId(pinnedId)) {
            com.pablo.tenseicraft.quests.CourtContractManager.ensureRegistered(pinnedId,
                    rpgData != null ? rpgData.getRank() : AdventurerRank.F);
            quest = QuestRegistry.getQuest(pinnedId);
        }
        if (quest == null && GuildContractManager.isTimedGuildContractId(pinnedId)) {
            AdventurerRank rank = (rpgData != null) ? rpgData.getRank() : AdventurerRank.F;
            GuildContractManager.getHourlyGuildQuests(questData, rank);
            quest = QuestRegistry.getQuest(pinnedId);
        }
        if (quest == null) {
            return 0;
        }

        boolean isActive = questData.isQuestActive(pinnedId)
                || ("alice_spiritual_trial".equals(pinnedId) && rpgData != null && rpgData.isAliceQuestActive());
        if (!isActive) {
            return 0;
        }

        int currentProgress = resolveProgress(player, quest, rpgData, questData);
        int targetCount = Math.max(1, quest.targetCount());
        boolean isDone = currentProgress >= targetCount;

        UiCategory cat = UiCategory.forQuestId(pinnedId);
        String suffix = isDone ? " (?)" : (" (" + currentProgress + "/" + targetCount + ")");
        String rawTitle = quest.getTitle().getString();
        int maxW = Math.min(216, guiGraphics.guiWidth() / 2 - 12);
        String prefix = "▶ ";
        int fixedW = font.width(prefix) + font.width(suffix) + 12;
        String clippedTitle = clip(font, rawTitle, Math.max(40, maxW - fixedW));
        String fullText = prefix + clippedTitle + suffix;

        int width = Math.min(maxW, font.width(fullText) + 12);
        int height = 18;
        int x = guiGraphics.guiWidth() - width - 10;
        int y = startY;

        guiGraphics.fill(x, y, x + width, y + height, 0xCC12141F);
        guiGraphics.renderOutline(x, y, width, height, cat.border);
        guiGraphics.drawString(font, Component.literal(fullText), x + 6, y + 5, cat.color, false);

        // Objetivo en otro mundo: no hay flecha que seguir, así que se dice dónde está
        if (!isDone && questData.getQuestTargetPos(pinnedId) != null && !questData.isQuestTargetIn(pinnedId, player.level())) {
            String dim = questData.getQuestTargetDimension(pinnedId);
            String path = dim.substring(dim.indexOf(':') + 1);
            Component where = Component.translatable("tenseicraft.quest.target_in",
                    Component.translatableWithFallback("tenseicraft.dimension." + path, path));
            int w = font.width(where);
            guiGraphics.drawString(font, where, guiGraphics.guiWidth() - w - 12, y + height + 2, 0xFFB8C0D0, true);
            return y + height + 12;
        }
        return y + height;
    }

    private static int resolveProgress(Player player, Quest quest, PlayerRpgData rpgData, PlayerQuestData questData) {
        if (quest.type() == QuestType.COLLECT_ITEMS && quest.requiredItem() != null) {
            return player.getInventory().countItem(quest.requiredItem());
        } else if ("alice_spiritual_trial".equals(quest.id()) && rpgData != null) {
            return rpgData.getAliceDMonstersKilled();
        }
        return (questData != null) ? questData.getProgress(quest.id()) : 0;
    }

    private static String findLetterTargetHint(Player player, String questId) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (LetterDeliveryManager.isQuestLetter(stack)) {
                CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
                if (customData != null) {
                    CompoundTag tag = customData.copyTag();
                    if (questId.equals(tag.getString(LetterDeliveryManager.TAG_QUEST_ID))) {
                        String name = tag.getString(LetterDeliveryManager.TAG_TARGET_NAME);
                        int tx = tag.getInt(LetterDeliveryManager.TAG_TARGET_X);
                        int tz = tag.getInt(LetterDeliveryManager.TAG_TARGET_Z);
                        return "§b→ " + name + " §7(" + tx + ", " + tz + ")";
                    }
                }
            }
        }
        return null;
    }

    private static String clip(Font font, String text, int maxWidth) {
        if (text == null || font.width(text) <= maxWidth) {
            return text != null ? text : "";
        }
        return font.plainSubstrByWidth(text, Math.max(4, maxWidth - 8)) + "...";
    }

    private static String resolveClientText(String text) {
        if (text == null) {
            return "";
        }
        if (text.startsWith("tenseicraft.") || I18n.exists(text)) {
            return I18n.get(text);
        }
        return text;
    }
}
