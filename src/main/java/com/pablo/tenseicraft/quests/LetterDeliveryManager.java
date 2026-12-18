package com.pablo.tenseicraft.quests;

import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.entities.AdventurerNpcEntity;
import com.pablo.tenseicraft.entities.AliceNpcEntity;
import com.pablo.tenseicraft.entities.ElderWizardNpcEntity;
import com.pablo.tenseicraft.entities.MeguNpcEntity;
import com.pablo.tenseicraft.entities.RedfoxEntity;
import com.pablo.tenseicraft.entities.TownswomanNpcEntity;
import com.pablo.tenseicraft.network.ModNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class LetterDeliveryManager {

    public static final String TAG_QUEST_ID = "TenseiLetterQuestId";
    public static final String TAG_TARGET_UUID = "TenseiLetterTargetUuid";
    public static final String TAG_TARGET_NAME = "TenseiLetterTargetName";
    public static final String TAG_TARGET_X = "TenseiLetterTargetX";
    public static final String TAG_TARGET_Y = "TenseiLetterTargetY";
    public static final String TAG_TARGET_Z = "TenseiLetterTargetZ";
    public static final String TAG_ORIGIN_X = "TenseiLetterOriginX";
    public static final String TAG_ORIGIN_Z = "TenseiLetterOriginZ";

    public static final String ACTIVE_LETTER_TAG = "TenseiActiveLetter";

    private LetterDeliveryManager() {
    }

    public static boolean isQuestLetter(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        return customData != null && customData.copyTag().contains(TAG_QUEST_ID);
    }

    private static Item resolveDeliveryItem(String questId) {
        if (questId == null) return Items.PAPER;
        return switch (questId) {
            case "capital_errand_arcane_seal" -> Items.AMETHYST_SHARD;
            case "capital_errand_forge_order" -> Items.IRON_INGOT;
            case "capital_errand_guard_dispatch" -> Items.MAP;
            case "capital_errand_remedy_parcel" -> Items.HONEY_BOTTLE;
            case "capital_errand_route_ledger" -> Items.BOOK;
            default -> Items.PAPER;
        };
    }

    private static String resolveDeliveryItemNameKey(String questId) {
        if (questId == null) return "tenseicraft.quest.letter.item_name";
        return switch (questId) {
            case "capital_errand_arcane_seal" -> "tenseicraft.quest.delivery.arcane_seal.item_name";
            case "capital_errand_forge_order" -> "tenseicraft.quest.delivery.forge_order.item_name";
            case "capital_errand_guard_dispatch" -> "tenseicraft.quest.delivery.guard_dispatch.item_name";
            case "capital_errand_remedy_parcel" -> "tenseicraft.quest.delivery.remedy_parcel.item_name";
            case "capital_errand_route_ledger" -> "tenseicraft.quest.delivery.route_ledger.item_name";
            default -> "tenseicraft.quest.letter.item_name";
        };
    }

    private static boolean isSupportedDeliveryNpc(Entity target) {
        return target instanceof Villager
                || target instanceof TownswomanNpcEntity
                || target instanceof AdventurerNpcEntity
                || target instanceof ElderWizardNpcEntity
                || target instanceof MeguNpcEntity
                || target instanceof AliceNpcEntity
                || target instanceof RedfoxEntity;
    }

    public static boolean startLetterQuest(ServerPlayer player, Quest quest, PlayerQuestData data) {
        if (player == null || quest == null || data == null || data.isQuestActive(quest.id())) {
            return false;
        }
        if (player.getInventory().getFreeSlot() == -1) {
            player.sendSystemMessage(Component.translatable("tenseicraft.quest.letter.inventory_full")
                    .withStyle(ChatFormatting.RED));
            return false;
        }

        LivingEntity recipient = pickRecipient(player, quest.id());
        if (recipient == null) {
            player.sendSystemMessage(Component.translatable("tenseicraft.quest.letter.no_recipient")
                    .withStyle(ChatFormatting.YELLOW));
            return false;
        }

        String targetName = recipient.getDisplayName().getString();
        BlockPos targetPos = recipient.blockPosition();
        int distBlocks = (int) Math.round(Math.hypot(recipient.getX() - player.getX(), recipient.getZ() - player.getZ()));

        ItemStack letter = new ItemStack(resolveDeliveryItem(quest.id()));
        letter.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        letter.set(DataComponents.CUSTOM_NAME, Component.translatable(resolveDeliveryItemNameKey(quest.id()))
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        letter.set(DataComponents.LORE, new ItemLore(List.of(
                Component.translatable("tenseicraft.quest.letter.lore_recipient", targetName)
                        .withStyle(ChatFormatting.AQUA),
                Component.translatable("tenseicraft.quest.letter.lore_coords", targetPos.getX(), targetPos.getZ())
                        .withStyle(ChatFormatting.GRAY),
                Component.translatable("tenseicraft.quest.letter.lore_warning")
                        .withStyle(ChatFormatting.RED)
        )));

        CompoundTag tag = new CompoundTag();
        tag.putString(TAG_QUEST_ID, quest.id());
        tag.putString(TAG_TARGET_UUID, recipient.getUUID().toString());
        tag.putString(TAG_TARGET_NAME, targetName);
        tag.putInt(TAG_TARGET_X, targetPos.getX());
        tag.putInt(TAG_TARGET_Y, targetPos.getY());
        tag.putInt(TAG_TARGET_Z, targetPos.getZ());
        tag.putInt(TAG_ORIGIN_X, player.blockPosition().getX());
        tag.putInt(TAG_ORIGIN_Z, player.blockPosition().getZ());
        letter.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));

        if (!player.getInventory().add(letter)) {
            return false;
        }

        data.acceptQuest(quest.id());

        CompoundTag activeTag = new CompoundTag();
        activeTag.putString("QuestId", quest.id());
        activeTag.putString("TargetUuid", recipient.getUUID().toString());
        activeTag.putInt("TargetX", targetPos.getX());
        activeTag.putInt("TargetY", targetPos.getY());
        activeTag.putInt("TargetZ", targetPos.getZ());
        player.getPersistentData().put(ACTIVE_LETTER_TAG, activeTag);

        player.playNotifySound(SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0f, 1.05f);
        player.sendSystemMessage(Component.translatable(
                "tenseicraft.quest.letter.accepted",
                targetName, targetPos.getX(), targetPos.getZ(), distBlocks
        ).withStyle(ChatFormatting.GOLD));
        return true;
    }

    public static boolean handleInteractEntity(ServerPlayer player, Entity target, ItemStack heldStack) {
        if (player == null || target == null || !isQuestLetter(heldStack)) {
            return false;
        }
        if (!isSupportedDeliveryNpc(target)) {
            return false;
        }

        CustomData customData = heldStack.get(DataComponents.CUSTOM_DATA);
        if (customData == null) {
            return false;
        }
        CompoundTag tag = customData.copyTag();
        String questId = tag.getString(TAG_QUEST_ID);
        String targetUuidStr = tag.getString(TAG_TARGET_UUID);
        String targetName = tag.getString(TAG_TARGET_NAME);
        int targetX = tag.getInt(TAG_TARGET_X);
        int targetZ = tag.getInt(TAG_TARGET_Z);
        int originX = tag.getInt(TAG_ORIGIN_X);
        int originZ = tag.getInt(TAG_ORIGIN_Z);

        PlayerQuestData data = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (data == null || !data.isQuestActive(questId) || data.isCompleted(questId)) {
            return false;
        }

        boolean matched = target.getUUID().toString().equals(targetUuidStr);
        if (!matched) {
            Entity orig = null;
            try {
                orig = player.serverLevel().getEntity(UUID.fromString(targetUuidStr));
            } catch (IllegalArgumentException ignored) {
            }
            if (orig == null || !orig.isAlive()) {
                double distFromOrigin = Math.hypot(target.getX() - originX, target.getZ() - originZ);
                if (distFromOrigin >= 35.0) {
                    matched = true;
                }
            }
        }

        if (!matched) {
            player.sendSystemMessage(Component.translatable(
                    "tenseicraft.quest.letter.wrong_recipient",
                    targetName, targetX, targetZ
            ).withStyle(ChatFormatting.YELLOW));
            player.playNotifySound(SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.9f, 1.0f);
            return true;
        }

        heldStack.shrink(1);
        Quest quest = QuestRegistry.getQuest(questId);
        int goal = (quest != null) ? quest.targetCount() : 1;
        data.setProgress(questId, goal);
        player.getPersistentData().remove(ACTIVE_LETTER_TAG);

        ServerLevel level = player.serverLevel();
        double headY = target.getY() + target.getBbHeight() + 0.3;
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, target.getX(), headY, target.getZ(), 10, 0.35, 0.25, 0.35, 0.05);
        level.sendParticles(ParticleTypes.HEART, target.getX(), headY + 0.2, target.getZ(), 5, 0.3, 0.2, 0.3, 0.02);

        player.playNotifySound(SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0f, 1.15f);
        player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.8f, 1.1f);
        player.sendSystemMessage(Component.translatable("tenseicraft.quest.letter.delivered")
                .withStyle(ChatFormatting.GREEN));

        String titleKey = (quest != null && quest.titleKey() != null) ? quest.titleKey() : questId;
        ModNetworking.sendQuestToast(player, titleKey, goal + "/" + goal, true);
        ModNetworking.syncQuestsToPlayer(player);
        return true;
    }

    public static void handleLetterDropped(ServerPlayer player, ItemEntity droppedEntity) {
        if (player == null || droppedEntity == null) {
            return;
        }
        ItemStack stack = droppedEntity.getItem();
        if (!isQuestLetter(stack)) {
            return;
        }

        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        String questId = (customData != null) ? customData.copyTag().getString(TAG_QUEST_ID) : "";

        droppedEntity.discard();
        player.getPersistentData().remove(ACTIVE_LETTER_TAG);

        if (questId.isEmpty()) {
            return;
        }

        PlayerQuestData data = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (data != null && data.isQuestActive(questId) && !data.isCompleted(questId)) {
            data.failQuest(questId);
            ModNetworking.syncQuestsToPlayer(player);
            player.playNotifySound(SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 1.0f, 0.8f);
            player.playNotifySound(SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 0.9f, 0.9f);
            player.sendSystemMessage(Component.translatable("tenseicraft.quest.letter.failed_dropped")
                    .withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
            ModNetworking.sendQuestToast(player, "tenseicraft.quest.letter.failed_toast_title", "0/1", false);
        }
    }

    public static void tickRecipientBeacon(ServerPlayer player) {
        if (player == null || !player.getPersistentData().contains(ACTIVE_LETTER_TAG)) {
            return;
        }
        CompoundTag activeTag = player.getPersistentData().getCompound(ACTIVE_LETTER_TAG);
        String questId = activeTag.getString("QuestId");
        String targetUuidStr = activeTag.getString("TargetUuid");

        PlayerQuestData data = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (data == null || !data.isQuestActive(questId) || data.isCompleted(questId)) {
            player.getPersistentData().remove(ACTIVE_LETTER_TAG);
            return;
        }

        Entity target = null;
        try {
            target = player.serverLevel().getEntity(UUID.fromString(targetUuidStr));
        } catch (IllegalArgumentException ignored) {
        }

        // Seguimiento en vivo: si el destinatario se ha movido, actualizar las coordenadas de la carta
        // (minimapa, Mapa del Mundo y lore) para no perderle la pista mientras deambula.
        if (target != null && target.isAlive()) {
            BlockPos now = target.blockPosition();
            int ox = activeTag.getInt("TargetX");
            int oz = activeTag.getInt("TargetZ");
            if (Math.abs(now.getX() - ox) >= 2 || Math.abs(now.getZ() - oz) >= 2) {
                activeTag.putInt("TargetX", now.getX());
                activeTag.putInt("TargetY", now.getY());
                activeTag.putInt("TargetZ", now.getZ());
                player.getPersistentData().put(ACTIVE_LETTER_TAG, activeTag);
                updateLetterCoords(player, questId, now);
            }
        }

        if (target != null && target.isAlive() && target.distanceToSqr(player) <= 32.0 * 32.0) {
            player.serverLevel().sendParticles(
                    ParticleTypes.HAPPY_VILLAGER,
                    target.getX(),
                    target.getY() + target.getBbHeight() + 0.45,
                    target.getZ(),
                    4,
                    0.25, 0.2, 0.25,
                    0.02
            );
        }
    }

    private static void updateLetterCoords(ServerPlayer player, String questId, BlockPos pos) {
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (!isQuestLetter(stack)) continue;
            CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
            if (cd == null) continue;
            CompoundTag tag = cd.copyTag();
            if (!questId.equals(tag.getString(TAG_QUEST_ID))) continue;
            tag.putInt(TAG_TARGET_X, pos.getX());
            tag.putInt(TAG_TARGET_Y, pos.getY());
            tag.putInt(TAG_TARGET_Z, pos.getZ());
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
            String targetName = tag.getString(TAG_TARGET_NAME);
            stack.set(DataComponents.LORE, new ItemLore(List.of(
                    Component.translatable("tenseicraft.quest.letter.lore_recipient", targetName)
                            .withStyle(ChatFormatting.AQUA),
                    Component.translatable("tenseicraft.quest.letter.lore_coords", pos.getX(), pos.getZ())
                            .withStyle(ChatFormatting.GRAY),
                    Component.translatable("tenseicraft.quest.letter.lore_live")
                            .withStyle(ChatFormatting.DARK_AQUA),
                    Component.translatable("tenseicraft.quest.letter.lore_warning")
                            .withStyle(ChatFormatting.RED)
            )));
        }
    }

    private static LivingEntity pickRecipient(ServerPlayer player, String questId) {
        ServerLevel level = player.serverLevel();
        AABB box = player.getBoundingBox().inflate(180.0);

        // 1. Destinatario temático prioritario según el tipo de encargo
        List<LivingEntity> themed = new ArrayList<>();
        if ("capital_errand_arcane_seal".equals(questId)) {
            themed.addAll(level.getEntitiesOfClass(ElderWizardNpcEntity.class, box, LivingEntity::isAlive));
        } else if ("capital_errand_forge_order".equals(questId)) {
            themed.addAll(level.getEntitiesOfClass(MeguNpcEntity.class, box, LivingEntity::isAlive));
        } else if ("capital_errand_guard_dispatch".equals(questId)) {
            themed.addAll(level.getEntitiesOfClass(AdventurerNpcEntity.class, box, LivingEntity::isAlive));
        } else if ("capital_errand_remedy_parcel".equals(questId)) {
            themed.addAll(level.getEntitiesOfClass(AliceNpcEntity.class, box, LivingEntity::isAlive));
            if (themed.isEmpty()) {
                themed.addAll(level.getEntitiesOfClass(TownswomanNpcEntity.class, box, LivingEntity::isAlive));
            }
        } else if ("capital_errand_route_ledger".equals(questId)) {
            themed.addAll(level.getEntitiesOfClass(RedfoxEntity.class, box, LivingEntity::isAlive));
        }

        if (!themed.isEmpty()) {
            return themed.get(player.getRandom().nextInt(themed.size()));
        }

        // 2. Fallback general: ciudadanos y aldeanos de la ciudad
        List<LivingEntity> candidates = new ArrayList<>();
        for (Villager v : level.getEntitiesOfClass(Villager.class, box)) {
            if (v.isAlive() && !v.isBaby()) {
                candidates.add(v);
            }
        }
        for (TownswomanNpcEntity t : level.getEntitiesOfClass(TownswomanNpcEntity.class, box)) {
            if (t.isAlive()) {
                candidates.add(t);
            }
        }

        List<LivingEntity> ideal = new ArrayList<>();
        List<LivingEntity> moderate = new ArrayList<>();
        List<LivingEntity> fallback = new ArrayList<>();

        for (LivingEntity candidate : candidates) {
            double dist = Math.hypot(candidate.getX() - player.getX(), candidate.getZ() - player.getZ());
            if (dist >= 45.0 && dist <= 135.0) {
                ideal.add(candidate);
            } else if (dist >= 25.0 && dist <= 160.0) {
                moderate.add(candidate);
            } else if (dist >= 12.0) {
                fallback.add(candidate);
            }
        }

        List<LivingEntity> chosenPool = !ideal.isEmpty() ? ideal : (!moderate.isEmpty() ? moderate : fallback);
        if (chosenPool.isEmpty()) {
            return null;
        }
        return chosenPool.get(player.getRandom().nextInt(chosenPool.size()));
    }
}
