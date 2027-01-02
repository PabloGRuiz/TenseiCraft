package com.pablo.tenseicraft.client.gui;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.gui.dialogue.DialogueBox;
import com.pablo.tenseicraft.client.gui.dialogue.NpcOptions;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.entities.AdventurerNpcEntity;
import com.pablo.tenseicraft.entities.TownswomanNpcEntity;
import com.pablo.tenseicraft.guild.GuildMineralTier;
import com.pablo.tenseicraft.network.OpenNpcDialoguePayload;
import com.pablo.tenseicraft.social.NpcSocialManager;
import com.pablo.tenseicraft.worker.WorkerProgress;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Conversación con un NPC, con la caja JRPG común ({@link DialogueBox}). Las opciones las declara {@link NpcOptions}: si
 * son pocas se ven todas juntas y, si no, se reparten en submenús (misiones, servicios, relación).
 */
public class NpcDialogueScreen extends Screen {

    private static final float CHARS_PER_SEC = 70.0F;
    private static final long BARS_IN_MS = 180;
    /** Con más opciones que estas se pasa a submenús. */
    private static final int FLAT_LIMIT = 6;
    private static final int DEFAULT_ACCENT = 0xFFE8E8F0;
    /** Color de cada NPC: borde de la caja y nombre. */
    private static final Map<String, Integer> ACCENTS = Map.ofEntries(
            Map.entry("adventurer", 0xFFFFD27A), Map.entry("guild_master", 0xFFFFAA00), Map.entry("megu", 0xFFFFAA00),
            Map.entry("alice", 0xFFDA70D6), Map.entry("reimu", 0xFFFF6B6B), Map.entry("elder_wizard", 0xFFCC66FF),
            Map.entry("world_traveler", 0xFF55DDFF), Map.entry("mirai", 0xFF55FFFF), Map.entry("shadow_frog", 0xFFC084FC),
            Map.entry("tomper", 0xFFF4A8D4), Map.entry("wind_master", 0xFF34D399), Map.entry("erika", 0xFFF472B6),
            Map.entry("alchemist", 0xFF34D399), Map.entry("townswoman", 0xFFE8D28A), Map.entry("villager", 0xFFE8D28A));

    private OpenNpcDialoguePayload npc;
    private final DialogueBox box;
    /** Submenú abierto (null = menú principal). */
    @Nullable private NpcOptions.Group menu;
    private int refreshTimer;

    public NpcDialogueScreen(OpenNpcDialoguePayload payload) {
        super(Component.literal(resolveNpcName(payload.npcName(), payload.npcType())));
        this.npc = payload;
        int accent = ACCENTS.getOrDefault(payload.npcType(), DEFAULT_ACCENT);
        this.box = new DialogueBox(accent, CHARS_PER_SEC, BARS_IN_MS, portraitFor(payload, accent));
        refreshSpeaker();
        refreshOptions(false);
        showText(dialogueText());
    }

    public String getNpcType() {
        return npc.npcType();
    }

    public int getEntityId() {
        return npc.entityId();
    }

    /** Nombre del NPC sin título ni sufijos. */
    public String getCleanName() {
        return resolveNpcName(npc.npcName(), npc.npcType());
    }

    /** Respuesta del servidor a una acción: nuevo texto y nuevo estado, sin salir del submenú. */
    public void updateState(OpenNpcDialoguePayload payload) {
        boolean sameText = payload.dialogueText().equals(npc.dialogueText());
        this.npc = payload;
        refreshSpeaker();
        refreshOptions(true);
        if (!sameText) showText(dialogueText());
    }

    /** Muestra un texto en la caja, como si lo dijera el NPC. */
    public void showText(Component text) {
        box.setPages(List.of(text));
    }

    // ------------------------------------------------------------------ Opciones

    private void openMenu(@Nullable NpcOptions.Group group) {
        menu = group;
        refreshOptions(false);
    }

    private void refreshOptions(boolean keepPosition) {
        List<NpcOptions.Entry> entries = NpcOptions.build(this, npc);
        List<DialogueBox.Option> options = new ArrayList<>();
        if (menu != null) {
            for (NpcOptions.Entry entry : entries) {
                if (entry.group() == menu) options.add(entry.option());
            }
            if (!options.isEmpty()) {
                box.setOptions(options, new DialogueBox.Option(Component.translatable("tenseicraft.dialogue.back"),
                        () -> openMenu(null)), keepPosition);
                return;
            }
            menu = null; // el submenú se quedó sin opciones
        }
        for (NpcOptions.Group group : NpcOptions.Group.values()) {
            List<NpcOptions.Entry> own = entries.stream().filter(e -> e.group() == group).toList();
            if (entries.size() <= FLAT_LIMIT || own.size() == 1) {
                own.forEach(e -> options.add(e.option()));
            } else if (!own.isEmpty()) {
                boolean alert = own.stream().anyMatch(NpcOptions.Entry::alert);
                options.add(new DialogueBox.Option(group.label(alert), () -> openMenu(group)));
            }
        }
        box.setOptions(options, new DialogueBox.Option(Component.translatable("tenseicraft.social.farewell"), this::onClose),
                keepPosition);
    }

    // ------------------------------------------------------------------ Quien habla

    @Nullable
    private LivingEntity entity() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && mc.level.getEntity(npc.entityId()) instanceof LivingEntity living ? living : null;
    }

    private void refreshSpeaker() {
        box.setSpeaker(Component.literal(getCleanName()).withStyle(ChatFormatting.BOLD), speakerTitle(), affinityLine());
    }

    private Component speakerTitle() {
        String type = npc.npcType();
        AdventurerRank rank = AdventurerRank.fromIndex(npc.rankIndex());
        switch (type) {
            case "adventurer" -> {
                Component title = Component.translatable("tenseicraft.social.npc_type_adventurer").append(" | ").append(rank.getBadge());
                if (entity() instanceof AdventurerNpcEntity adv) {
                    title = title.copy().append(" | ").append(adv.getAdventurerClass().displayName());
                    if (adv.getGuildTier() > 0) {
                        title = title.copy().append(" | ").append(GuildMineralTier.title(adv.getGuildTier()));
                    }
                }
                return title;
            }
            case "world_traveler" -> {
                return Component.translatable("tenseicraft.social.npc_title.world_traveler").append(" | ").append(AdventurerRank.A.getBadge());
            }
            case "wind_master", "erika" -> {
                return Component.translatable("tenseicraft.social.npc_title." + type).append(" | ").append(rank.getBadge());
            }
            case "guild_master", "alice", "megu", "reimu", "redfox", "elder_wizard", "mirai", "shadow_frog", "tomper", "alchemist" -> {
                return Component.translatable("tenseicraft.social.npc_title." + type);
            }
            case "villager" -> {
                return Component.translatable("tenseicraft.social.npc_type_villager");
            }
            default -> {
                Component title = Component.translatable(npc.isDevoted()
                        ? "tenseicraft.social.vassal.rank_" + Math.max(1, Math.min(4, npc.vassalRank()))
                        : "tenseicraft.social.npc_title.townswoman");
                // " | Oficial Cantero · Nv. 23" para trabajadores (o el oficio solo, si aún no lo contrataste)
                if (entity() instanceof TownswomanNpcEntity w && w.hasWorkerProfile()) {
                    title = title.copy().append(" | ").append(Component.translatable("tenseicraft.worker.header",
                            WorkerProgress.rankName(w.getWorkerRank()), w.getOficio().displayName(), w.getWorkerLevel())
                            .withColor(WorkerProgress.rankColor(w.getWorkerRank())));
                }
                return title;
            }
        }
    }

    /** Cinco corazones (20 puntos cada uno) y el nivel de la relación. */
    private Component affinityLine() {
        int affinity = npc.affinity();
        NpcSocialManager.RelationshipTier tier = NpcSocialManager.RelationshipTier.fromPoints(affinity);
        StringBuilder hearts = new StringBuilder();
        for (int i = 0; i < 5; i++) {
            hearts.append(i < affinity / 20 ? "§c❤" : i == affinity / 20 && affinity % 20 >= 10 ? "§e❤" : "§8❤");
        }
        return Component.literal(hearts + " " + tier.getColorCode())
                .append(Component.translatable("tenseicraft.social.tier." + tier.name().toLowerCase(Locale.ROOT)))
                .append(Component.literal(" §7" + affinity + "/100"));
    }

    /** Retrato dibujado si existe; si no, el modelo del NPC. */
    private static DialogueBox.Portrait portraitFor(OpenNpcDialoguePayload npc, int accent) {
        String safe = npc.npcType().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "");
        ResourceLocation texture = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/gui/portraits/" + safe + ".png");
        if (!safe.isEmpty() && Minecraft.getInstance().getResourceManager().getResource(texture).isPresent()) {
            return DialogueBox.texture(texture, npc.npcName(), accent);
        }
        return (g, x, y, size, mouseX, mouseY) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || !(mc.level.getEntity(npc.entityId()) instanceof LivingEntity living)) return;
            Component name = living.getCustomName();
            boolean nameVisible = living.isCustomNameVisible();
            try {
                living.setCustomName(null);
                living.setCustomNameVisible(false);
                InventoryScreen.renderEntityInInventoryFollowsMouse(g, x, y, x + size, y + size,
                        Math.round(size * 0.42F), 0.0625F, mouseX, mouseY, living);
            } finally {
                living.setCustomName(name);
                living.setCustomNameVisible(nameVisible);
            }
        };
    }

    private Component dialogueText() {
        String text = npc.dialogueText() == null ? "" : npc.dialogueText();
        if (I18n.exists(text)) text = I18n.get(text);
        // Un trabajador con un problema lo cuenta primero
        if (entity() instanceof TownswomanNpcEntity worker && "townswoman".equals(npc.npcType())) {
            TownswomanNpcEntity.WorkerAlert alert = worker.getWorkerAlert();
            String key = worker.getWorkerAlertLangKey();
            if (alert != TownswomanNpcEntity.WorkerAlert.NONE && key != null && !key.isEmpty()) {
                boolean critical = alert == TownswomanNpcEntity.WorkerAlert.OVERLOADED
                        || alert == TownswomanNpcEntity.WorkerAlert.NO_FOOD;
                String line = (critical ? "§c" : "§e") + "!! " + I18n.get(key, getCleanName());
                text = text.isEmpty() ? line : line + "\n§r" + text;
            }
        }
        return Component.literal(text);
    }

    private static String resolveNpcName(String rawName, String type) {
        String clean = rawName != null ? rawName : "NPC";
        if (clean.contains(" - ")) {
            clean = clean.substring(0, clean.indexOf(" - "));
        }
        if (clean.startsWith("tenseicraft.") || clean.startsWith("entity.tenseicraft.")) {
            return I18n.get(clean);
        }
        if ("redfox".equals(type) && ("Viajero de Tierras Lejanas".equals(clean) || "Traveler from Far Lands".equals(clean))) {
            return I18n.get("tenseicraft.social.npc_name.redfox");
        }
        if ("elder_wizard".equals(type) && ("Hechicero Anciano".equals(clean) || "Elder Wizard".equals(clean))) {
            return I18n.get("entity.tenseicraft.elder_wizard");
        }
        if ("townswoman".equals(type) && ("Aldeano Joven".equals(clean) || "Young Villager".equals(clean))) {
            return I18n.get("tenseicraft.social.npc_name.townswoman");
        }
        return clean;
    }

    // ------------------------------------------------------------------ Pantalla

    @Override
    protected void init() {
        refreshOptions(true);
        box.layout(width, height);
    }

    @Override
    public void tick() {
        super.tick();
        // Las misiones, el inventario y los datos del trabajador se sincronizan aparte: se refrescan solos
        if (++refreshTimer % 10 == 0) {
            refreshSpeaker();
            refreshOptions(true);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return box.mouseClicked(mouseX, mouseY);
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        box.mouseMoved(mouseX, mouseY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return box.mouseScrolled(scrollY) || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE && menu != null) {
            openMenu(null);
            return true;
        }
        return box.keyPressed(keyCode) || super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        // Sin desenfoque: el NPC se ve detrás de la caja
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        box.render(g, mouseX, mouseY, null, Component.translatable(menu != null
                ? "tenseicraft.dialogue.esc_back" : "tenseicraft.dialogue.esc_leave"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
