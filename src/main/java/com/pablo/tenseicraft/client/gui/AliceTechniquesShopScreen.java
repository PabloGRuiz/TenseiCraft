package com.pablo.tenseicraft.client.gui;

import com.pablo.tenseicraft.client.ModKeyMappings;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.economy.TencEconomyHelper;
import com.pablo.tenseicraft.magic.SpiritualTechnique;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.network.NpcDialogueActionPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

import java.util.Locale;

public class AliceTechniquesShopScreen extends Screen {

    private final Screen parentScreen;
    private final int GUI_WIDTH = 345;
    private final int GUI_HEIGHT = 285;
    private int leftPos;
    private int topPos;

    public AliceTechniquesShopScreen(Screen parentScreen) {
        super(Component.translatable("tenseicraft.gui.alice_shop.title"));
        this.parentScreen = parentScreen;
    }

    @Override
    protected void init() {
        super.init();
        this.leftPos = (this.width - GUI_WIDTH) / 2;
        this.topPos = (this.height - GUI_HEIGHT) / 2;

        Player player = Minecraft.getInstance().player;
        PlayerRpgData data = (player != null) ? player.getData(ModAttachments.PLAYER_RPG_DATA) : null;
        int emeralds = getPlayerEmeralds(player);
        String magicKey = ModKeyMappings.MAGIC_MODIFIER_KEY.get().getTranslatedKeyMessage().getString();
        String swordKey = ModKeyMappings.RELEASE_SWORD_KEY.get().getTranslatedKeyMessage().getString();

        SpiritualTechnique[] techniques = SpiritualTechnique.getShopTechniques();
        int startY = topPos + 36;
        int rowHeight = 22;

        for (int i = 0; i < techniques.length; i++) {
            SpiritualTechnique tech = techniques[i];
            int currentY = startY + (i * rowHeight);
            boolean alreadyLearned = data != null && data.hasSkill(tech.getId());
            boolean canAfford = emeralds >= tech.getEmeraldCost();

            Component btnText;
            if (alreadyLearned) {
                btnText = Component.translatable("tenseicraft.gui.alice_shop.learned_btn");
            } else {
                btnText = canAfford
                        ? Component.translatable("tenseicraft.gui.alice_shop.learn_btn", tech.getEmeraldCost())
                        : Component.translatable("tenseicraft.gui.alice_shop.need_emeralds_btn", tech.getEmeraldCost());
            }

            // Rich Tooltip with full description, sequence, and mana cost
            Component techName = tech == SpiritualTechnique.ELEMENTAL_BALL && player != null
                    ? SpiritualTechnique.getDynamicElementalBallNameComponent(player)
                    : tech.getDisplayNameComponent();

            Component tierDisplay = switch (tech) {
                case CONNECT_REALITIES, OPPRESSIVE_AURA -> Component.translatable("tenseicraft.gui.tech_tier.advanced");
                case FAST_HEALING -> Component.translatable("tenseicraft.gui.tech_tier.intermediate");
                case HAKUREI -> Component.translatable("tenseicraft.gui.tech_tier.unique");
                default -> Component.translatable("tenseicraft.gui.tech_tier.beginner");
            };

            Component tooltipContent = Component.translatable(
                    "tenseicraft.gui.alice_shop.tech_tooltip",
                    techName,
                    tierDisplay,
                    tech.getChant(),
                    magicKey,
                    tech.getSequenceDisplay(),
                    (int) tech.getManaCost(),
                    String.format(Locale.ROOT, "%.1f", tech.getCooldownSeconds()),
                    tech.getEmeraldCost(),
                    tech.getDescriptionComponent()
            );

            Button buyBtn = Button.builder(btnText, b -> {
                ModNetworking.sendBuySpiritualSkill(tech.getId());
                b.active = false;
            })
            .bounds(leftPos + GUI_WIDTH - 105, currentY + 1, 95, 18)
            .tooltip(Tooltip.create(tooltipContent))
            .build();

            buyBtn.active = !alreadyLearned && canAfford;
            this.addRenderableWidget(buyBtn);
        }

        // Botón Reroll Espada (25 Esmeraldas)
        if (data != null && data.hasReceivedSpiritualSword()) {
            int parentEntityId = (this.parentScreen instanceof NpcDialogueScreen npcScreen) ? npcScreen.getEntityId() : -1;
            if (parentEntityId != -1) {
                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.gui.alice_shop.reroll_btn"), b -> {
                    ModNetworking.sendNpcDialogueAction(parentEntityId, NpcDialogueActionPayload.ACTION_ALICE_REROLL_SOUL_BLADE);
                    Minecraft.getInstance().tell(this::rebuildWidgets);
                })
                .bounds(leftPos + 12, topPos + GUI_HEIGHT - 23, 140, 18)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.gui.alice_shop.reroll_tooltip", swordKey)))
                .build());
            }
        }

        // Back / Close Button
        this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.gui.back_btn"), b -> {
            if (this.minecraft != null) {
                this.minecraft.setScreen(this.parentScreen);
            }
        }).bounds(leftPos + GUI_WIDTH - 95, topPos + GUI_HEIGHT - 23, 85, 18).build());
    }

    /**
     * Reconstruye los botones de la tienda al instante cuando llegan los datos sincronizados del servidor.
     */
    public void refreshFromServer() {
        this.rebuildWidgets();
    }

    public static int getPlayerEmeralds(Player player) {
        if (player == null) return 0;
        long total = TencEconomyHelper.getEffectiveBalance(player);
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, total));
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        // Sin shader de desenfoque
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        // Oscurecer fondo
        guiGraphics.fill(0, 0, this.width, this.height, 0xB0080A12);

        // Ventana principal
        guiGraphics.fill(leftPos, topPos, leftPos + GUI_WIDTH, topPos + GUI_HEIGHT, 0xF010121C);
        guiGraphics.renderOutline(leftPos, topPos, GUI_WIDTH, GUI_HEIGHT, 0xFF8A55C8);
        guiGraphics.renderOutline(leftPos + 2, topPos + 2, GUI_WIDTH - 4, GUI_HEIGHT - 4, 0x408A55C8);

        // Header
        guiGraphics.drawString(font, Component.translatable("tenseicraft.gui.alice_shop.header"), leftPos + 12, topPos + 10, 0xFFFFFFFF, false);
        guiGraphics.drawString(font, Component.translatable("tenseicraft.gui.alice_shop.subtitle"), leftPos + 12, topPos + 22, 0xFFAAAAAA, false);

        Player player = Minecraft.getInstance().player;
        int emeralds = getPlayerEmeralds(player);
        Component emeraldsComp = Component.translatable("tenseicraft.gui.alice_shop.emeralds", emeralds);
        guiGraphics.drawString(font, emeraldsComp, leftPos + GUI_WIDTH - 14 - font.width(emeraldsComp), topPos + 10, 0xFF55DDFF, false);

        // Divisor
        guiGraphics.fill(leftPos + 10, topPos + 34, leftPos + GUI_WIDTH - 10, topPos + 35, 0x806A35A8);

        // Listar técnicas
        SpiritualTechnique[] techniques = SpiritualTechnique.getShopTechniques();
        int startY = topPos + 36;
        int rowHeight = 22;

        for (int i = 0; i < techniques.length; i++) {
            SpiritualTechnique tech = techniques[i];
            int currentY = startY + (i * rowHeight);

            // Row background highlight
            int rowBg = (i % 2 == 0) ? 0x251F1835 : 0x151F1835;
            guiGraphics.fill(leftPos + 10, currentY, leftPos + GUI_WIDTH - 10, currentY + 20, rowBg);

            // Tier badge
            Component tierBadge = switch (tech) {
                case CONNECT_REALITIES, OPPRESSIVE_AURA -> Component.translatable("tenseicraft.gui.tech_tier_short.advanced");
                case FAST_HEALING -> Component.translatable("tenseicraft.gui.tech_tier_short.intermediate");
                case HAKUREI -> Component.translatable("tenseicraft.gui.tech_tier_short.unique");
                default -> Component.translatable("tenseicraft.gui.tech_tier_short.beginner");
            };
            guiGraphics.drawString(font, tierBadge, leftPos + 14, currentY + 3, 0xFFFFFFFF, false);

            // Skill display name
            String techName = tech == SpiritualTechnique.ELEMENTAL_BALL && player != null
                    ? SpiritualTechnique.getDynamicElementalBallNameComponent(player).getString()
                    : tech.getDisplayNameComponent().getString();

            // Truncate if long for label
            String shortName = techName
                    .replace("Técnica Espiritual Nro. ", "Nº")
                    .replace("Spiritual Technique No. ", "#")
                    .replace("Spiritual Technique Nº ", "#")
                    .replace("Spiritual Technique #", "#");
            guiGraphics.drawString(font, "§f" + shortName, leftPos + 60, currentY + 3, 0xFFFFFFFF, false);

            // Sequence & Mana subline
            Component subline = Component.translatable("tenseicraft.gui.alice_shop.subline", tech.getSequenceDisplay(), (int) tech.getManaCost());
            guiGraphics.drawString(font, subline, leftPos + 60, currentY + 13, 0xFFAAAAAA, false);
        }

        super.render(guiGraphics, mouseX, mouseY, partialTick);
    }
}

