package com.pablo.tenseicraft.client.gui;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.events.TenseiMusicClient;
import com.pablo.tenseicraft.client.gui.dialogue.DialogueBox;
import com.pablo.tenseicraft.data.GreekGod;
import com.pablo.tenseicraft.network.AstralDialogueDonePayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Diálogo cinemático estilo JRPG para las audiencias con los dioses en el Espacio Astral y las escenas de historia.
 * Sin desenfoque (el cosmos se ve nítido detrás); el dibujo y la entrada son de {@link DialogueBox}.
 * ESC salta todo. Al cerrarse avisa al servidor para que el encuentro continúe.
 */
public class AstralDialogueScreen extends Screen {

    private static final float CHARS_PER_SEC = 42.0F;
    private static final long BARS_IN_MS = 450;
    /** Prefijo del id para un NPC en lugar de un dios (por ejemplo {@code npc:erika}). */
    public static final String NPC_PREFIX = "npc:";
    private static final int NPC_ACCENT = 0xFFE8E8F0;

    private final int dialogueId;
    /** Si no es un dios: el NPC que habla (su retrato está en textures/gui/portraits/&lt;id&gt;.png). */
    @Nullable private final String npcId;
    private final DialogueBox box;
    /** Opción elegida (-1 = ninguna: se cierra sin elegir). */
    private int chosen = -1;
    private boolean finished;

    public static void open(int dialogueId, String godId, List<Component> pages) {
        open(dialogueId, godId, pages, List.of());
    }

    public static void open(int dialogueId, String godId, List<Component> pages, List<Component> choices) {
        AstralDialogueScreen screen = godId.startsWith(NPC_PREFIX)
                ? new AstralDialogueScreen(dialogueId, null, godId.substring(NPC_PREFIX.length()), pages, choices)
                : new AstralDialogueScreen(dialogueId, GreekGod.fromId(godId), null, pages, choices);
        Minecraft.getInstance().setScreen(screen);
    }

    /** @param choices opciones al final de la última página (vacío = sin opciones) */
    public AstralDialogueScreen(int dialogueId, @Nullable GreekGod god, @Nullable String npcId, List<Component> pages,
                                @Nullable List<Component> choices) {
        super(Component.translatable("tenseicraft.astral_dialogue.title"));
        this.dialogueId = dialogueId;
        this.npcId = npcId;
        int accent = npcId != null ? NPC_ACCENT : accentFor(god);
        Component name = npcId != null ? Component.translatable("tenseicraft.astral_dialogue.npc." + npcId + ".name")
                : god != null ? god.getDisplayNameComponent() : Component.empty();
        Component title = npcId != null ? Component.translatable("tenseicraft.astral_dialogue.npc." + npcId + ".title")
                : god != null ? god.getTitleComponent() : Component.empty();
        ResourceLocation portrait = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/gui/portraits/"
                + (npcId != null ? npcId : "god_" + (god != null ? god.getId() : "unknown")) + ".png");

        this.box = new DialogueBox(accent, CHARS_PER_SEC, BARS_IN_MS, DialogueBox.texture(portrait, name.getString(), accent));
        box.setSpeaker(name.copy().withStyle(ChatFormatting.BOLD), title, null);
        box.setPages(pages);
        box.setOnFinish(this::onClose);
        List<DialogueBox.Option> options = new ArrayList<>();
        for (int i = 0; choices != null && i < choices.size(); i++) {
            int index = i;
            options.add(new DialogueBox.Option(choices.get(i), () -> {
                chosen = index;
                onClose();
            }));
        }
        box.setOptions(options, null, false);
        if (npcId == null) TenseiMusicClient.startAstralTheme();
    }

    /** Color del dios, aclarado si es muy oscuro para que se lea sobre la caja negra. */
    static int accentFor(@Nullable GreekGod god) {
        if (god == null || god.getColor().getColor() == null) return DialogueBox.GOLD;
        int rgb = god.getColor().getColor();
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        float lum = (0.299F * r + 0.587F * g + 0.114F * b) / 255F;
        if (lum < 0.45F) {
            float k = 0.45F;
            r = (int) (r + (255 - r) * k);
            g = (int) (g + (255 - g) * k);
            b = (int) (b + (255 - b) * k);
        }
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Sin desenfoque ni oscurecido: el Espacio Astral se ve nítido detrás
    }

    @Override
    protected void init() {
        box.layout(width, height);
    }

    @Override
    public void tick() {
        super.tick();
        if (box.isEmpty()) onClose();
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
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return box.keyPressed(keyCode) || super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        box.render(g, mouseX, mouseY, npcId == null ? Component.translatable("tenseicraft.cinematic.astral.title") : null,
                Component.translatable("tenseicraft.intro.skip"));
    }

    @Override
    public void removed() {
        // También corre si otra pantalla la reemplaza (cambio de dimensión, muerte...)
        if (!finished) {
            finished = true;
            if (npcId == null) TenseiMusicClient.stopAstralTheme();
            if (Minecraft.getInstance().getConnection() != null) {
                PacketDistributor.sendToServer(new AstralDialogueDonePayload(dialogueId, chosen));
            }
        }
        super.removed();
    }
}
