package com.pablo.tenseicraft.client.gui.dialogue;

import com.pablo.tenseicraft.client.gui.NpcDialogueScreen;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.network.NpcDialogueActionPayload;
import com.pablo.tenseicraft.network.OpenNpcDialoguePayload;
import com.pablo.tenseicraft.quests.PlayerQuestData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Lista de opciones de un NPC según su estado y el del jugador. Cada familia de NPCs añade las suyas en su propia clase
 * ({@link GuildNpcOptions}, {@link StoryNpcOptions}); esta reúne los datos comunes y los atajos para declararlas.
 * <p>
 * Solo decide qué se muestra: el servidor vuelve a validar cada acción.
 */
public final class NpcOptions {

    /** Submenús, en el orden en que se muestran. */
    public enum Group {
        TALK, QUESTS, SERVICES, BOND;

        public Component label(boolean alert) {
            Component text = Component.translatable("tenseicraft.dialogue.menu." + name().toLowerCase(Locale.ROOT));
            return alert ? Component.translatable("tenseicraft.dialogue.menu.alert", text) : text;
        }
    }

    /** @param alert hay algo nuevo o pendiente aquí: su submenú se marca con (!) */
    public record Entry(Group group, DialogueBox.Option option, boolean alert) { }

    final NpcDialogueScreen screen;
    final OpenNpcDialoguePayload npc;
    final LocalPlayer player;
    final PlayerRpgData data;
    final PlayerQuestData quests;
    @Nullable final LivingEntity entity;
    private final List<Entry> entries = new ArrayList<>();

    private NpcOptions(NpcDialogueScreen screen, OpenNpcDialoguePayload npc, LocalPlayer player) {
        this.screen = screen;
        this.npc = npc;
        this.player = player;
        this.data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        this.quests = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        this.entity = player.level().getEntity(npc.entityId()) instanceof LivingEntity living ? living : null;
    }

    public static List<Entry> build(NpcDialogueScreen screen, OpenNpcDialoguePayload npc) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return List.of();
        NpcOptions o = new NpcOptions(screen, npc, player);
        // Los patronos tienen su propia charla y no aceptan regalos
        boolean patron = "shadow_frog".equals(npc.npcType()) || "tomper".equals(npc.npcType());
        if (!patron) o.addChat();
        switch (npc.npcType()) {
            case "adventurer" -> GuildNpcOptions.adventurer(o);
            case "townswoman" -> GuildNpcOptions.worker(o);
            case "guild_master" -> GuildNpcOptions.guildMaster(o);
            case "alice" -> StoryNpcOptions.alice(o);
            case "megu" -> StoryNpcOptions.megu(o);
            case "reimu" -> StoryNpcOptions.reimu(o);
            case "redfox" -> StoryNpcOptions.redfox(o);
            case "elder_wizard" -> StoryNpcOptions.elderWizard(o);
            case "mirai" -> StoryNpcOptions.mirai(o);
            case "shadow_frog", "tomper" -> StoryNpcOptions.patron(o);
            case "wind_master" -> StoryNpcOptions.kaelen(o);
            case "erika" -> StoryNpcOptions.storyCompanion(o);
            case "alchemist" -> StoryNpcOptions.alchemist(o);
            default -> { }
        }
        if (!patron) {
            o.send(Group.BOND, "tenseicraft.social.gift", "tenseicraft.social.gift_tooltip", NpcDialogueActionPayload.ACTION_GIFT);
        }
        return o.entries;
    }

    /** Charla común; se marca cuando el NPC tiene algo importante que decir. */
    private void addChat() {
        String event = null;
        switch (npc.npcType()) {
            case "alice" -> {
                ItemStack sword = spiritualSword();
                if (data.isSwordRejectionTriggered() && !data.isAliceSentToRedfox()) {
                    event = "alice_rejection";
                } else if (sword != null && !data.isAliceSentToRedfox() && SpiritualSwordItem.getAffinity(sword) >= 100
                        && !SpiritualSwordItem.isFirstReleaseUnlocked(sword)) {
                    event = "alice_trial";
                }
            }
            case "redfox" -> {
                if (data.isAliceSentToRedfox() && !data.isPrimordialFuryTrained()) event = "redfox_train";
            }
            case "adventurer" -> {
                if (npc.isHiredByPlayer() && !npc.isEternalComrade() && npc.affinity() >= 100) event = "comrade_bond";
            }
            default -> { }
        }
        boolean grimoire = "elder_wizard".equals(npc.npcType()) && !npc.isDevoted()
                && npc.rankIndex() >= AdventurerRank.D.getIndex();
        boolean alert = event != null || grimoire;
        Component help = event != null ? Component.translatable("tenseicraft.social.chat_tooltip." + event)
                : Component.translatable("tenseicraft.social.chat_tooltip", screen.getCleanName());
        add(Group.TALK, Component.translatable(alert ? "tenseicraft.social.chat_exclamation" : "tenseicraft.social.chat"),
                help, true, alert, sender(NpcDialogueActionPayload.ACTION_CHAT));
    }

    // ------------------------------------------------------------------ Atajos para declarar opciones

    void add(Group group, Component label, @Nullable Component help, boolean enabled, boolean alert, Runnable action) {
        entries.add(new Entry(group, new DialogueBox.Option(label, help, enabled, action), alert && enabled));
    }

    /** Acción del servidor con texto y ayuda por clave. */
    void send(Group group, String labelKey, String helpKey, int action) {
        add(group, Component.translatable(labelKey), Component.translatable(helpKey), true, false, sender(action));
    }

    /** Como {@link #send}, con la ayuda en {@code labelKey + ".tooltip"}. */
    void send(Group group, String labelKey, int action) {
        send(group, labelKey, labelKey + ".tooltip", action);
    }

    /** Paso pendiente de una misión: marca su submenú con (!). */
    void sendAlert(Group group, String labelKey, int action) {
        add(group, Component.translatable(labelKey), Component.translatable(labelKey + ".tooltip"), true, true, sender(action));
    }

    /** Acción que nos lleva a otro sitio: cierra el diálogo. */
    void sendAndClose(Group group, String labelKey, int action) {
        add(group, Component.translatable(labelKey), Component.translatable(labelKey + ".tooltip"), true, false, () -> {
            sender(action).run();
            screen.onClose();
        });
    }

    void openScreen(Group group, String labelKey, String helpKey, java.util.function.Supplier<Screen> target) {
        add(group, Component.translatable(labelKey), Component.translatable(helpKey), true, false,
                () -> Minecraft.getInstance().setScreen(target.get()));
    }

    /** Opción informativa o bloqueada: gris, con el motivo en la ayuda. */
    void locked(Group group, Component label, @Nullable Component help) {
        add(group, label, help, false, false, () -> { });
    }

    void locked(Group group, String labelKey) {
        locked(group, Component.translatable(labelKey), Component.translatable(labelKey + ".tooltip"));
    }

    Runnable sender(int action) {
        return () -> ModNetworking.sendNpcDialogueAction(npc.entityId(), action);
    }

    // ------------------------------------------------------------------ Consultas comunes

    boolean rankAtLeast(AdventurerRank rank) {
        return data.getRank().getIndex() >= rank.getIndex();
    }

    /** mm:ss que le quedan al contrato. */
    String hireTimeLeft() {
        long seconds = npc.hireRemainingTicks() / 20L;
        return String.format(Locale.ROOT, "%02d:%02d", seconds / 60L, seconds % 60L);
    }

    boolean carries(Item item) {
        return player.getOffhandItem().is(item) || player.getInventory().items.stream().anyMatch(s -> s.is(item));
    }

    @Nullable
    ItemStack spiritualSword() {
        if (player.getMainHandItem().getItem() instanceof SpiritualSwordItem) return player.getMainHandItem();
        if (player.getOffhandItem().getItem() instanceof SpiritualSwordItem) return player.getOffhandItem();
        for (ItemStack item : player.getInventory().items) {
            if (item.getItem() instanceof SpiritualSwordItem) return item;
        }
        return null;
    }
}
