package com.pablo.tenseicraft.client.gui;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.gui.dialogue.DialogueBox;
import com.pablo.tenseicraft.data.GreekGod;
import com.pablo.tenseicraft.network.FinishDivineAbyssTalkPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Audiencia Divina en el Espacio Astral (Acto 3, ascenso a Rango A), con la misma caja que el resto de diálogos.
 * El jugador pregunta libremente por el origen de los dioses, su bendición y el Abismo; al preguntar por el Abismo
 * aparece la opción de recibir la Gracia del Portal, que termina la charla.
 */
public class DivineLoreDialogueScreen extends Screen {

    private static final String KEY = "tenseicraft.divine_talk.";

    private final DialogueBox box;
    private boolean askedAbyss = false;
    private boolean sent = false;

    public DivineLoreDialogueScreen(String godId) {
        super(Component.translatable(KEY + "title"));
        String safe = (godId == null || godId.isEmpty()) ? "zeus" : godId.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "");
        int accent = AstralDialogueScreen.accentFor(GreekGod.fromId(safe));
        Component name = Component.translatable("tenseicraft.god." + safe + ".name");
        this.box = new DialogueBox(accent, 42.0F, 450, DialogueBox.texture(ResourceLocation.fromNamespaceAndPath(
                TenseiCraftMod.MOD_ID, "textures/gui/portraits/god_" + safe + ".png"), name.getString(), accent));
        box.setSpeaker(name.copy().withStyle(ChatFormatting.BOLD), Component.translatable("tenseicraft.god." + safe + ".title"), null);
        box.setPages(List.of(Component.translatable(KEY + "intro")));
        box.setOnFinish(this::onClose);
        refreshOptions();
    }

    private void refreshOptions() {
        List<DialogueBox.Option> options = new ArrayList<>();
        options.add(question("origin"));
        options.add(question("blessing"));
        options.add(question("abyss"));
        DialogueBox.Option finish = askedAbyss ? new DialogueBox.Option(Component.translatable(KEY + "opt.finish"), () -> {
            // Despedida del dios, ya sin opciones: al pasar la página se cierra y el servidor da la Gracia
            box.setOptions(List.of(), null, false);
            box.setPages(List.of(Component.translatable(KEY + "ans.finish")));
        }) : null;
        box.setOptions(options, finish, true);
    }

    private DialogueBox.Option question(String id) {
        return new DialogueBox.Option(Component.translatable(KEY + "opt." + id), () -> {
            if ("abyss".equals(id)) askedAbyss = true;
            box.setPages(List.of(Component.translatable(KEY + "ans." + id)));
            refreshOptions();
        });
    }

    @Override
    protected void init() {
        box.layout(width, height);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return askedAbyss;
    }

    @Override
    public void onClose() {
        if (askedAbyss && !sent) {
            sent = true;
            PacketDistributor.sendToServer(new FinishDivineAbyssTalkPayload());
        }
        super.onClose();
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
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Sin desenfoque ni oscurecido: el Espacio Astral se ve nítido detrás
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        box.render(g, mouseX, mouseY, title, askedAbyss ? Component.translatable("tenseicraft.intro.skip") : null);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
