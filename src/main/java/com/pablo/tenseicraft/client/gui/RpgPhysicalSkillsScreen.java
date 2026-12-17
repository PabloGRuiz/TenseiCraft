package com.pablo.tenseicraft.client.gui;

import com.pablo.tenseicraft.client.ModKeyMappings;
import com.pablo.tenseicraft.data.GreekGod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.magic.SpiritualTechnique;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pantalla de recordatorio de todas las técnicas aprendidas y artes desbloqueadas
 * (Técnicas Espirituales, Espada Espiritual, Movilidad, Guardián y Bendición).
 */
public class RpgPhysicalSkillsScreen extends Screen {

    private record LearnedEntry(
            String title,
            String controlBadge,
            String subline,
            int borderColor,
            List<Component> tooltip
    ) {}

    private final Screen parentScreen;
    private static final int GUI_WIDTH = 396;
    private int guiHeight = 280;

    private int leftPos;
    private int topPos;
    private double scrollOffset = 0.0;
    private double maxScroll = 0.0;

    public RpgPhysicalSkillsScreen(Screen parentScreen) {
        super(Component.translatable("tenseicraft.gui.skills_title"));
        this.parentScreen = parentScreen;
    }

    @Override
    protected void init() {
        super.init();
        this.guiHeight = Math.min(324, Math.max(244, this.height - 20));
        this.leftPos = (this.width - GUI_WIDTH) / 2;
        this.topPos = (this.height - guiHeight) / 2;

        // 1. Barra superior unificada (4 pestañas)
        RpgUiHelper.addNavigationBar(this, this::addRenderableWidget, leftPos, topPos, GUI_WIDTH, RpgUiHelper.NavTab.SKILLS);

        if (this.parentScreen != null) {
            int bottomY = topPos + guiHeight - 24;
            this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.gui.back_btn"), b -> {
                if (this.minecraft != null) {
                    this.minecraft.setScreen(this.parentScreen);
                }
            }).bounds(leftPos + GUI_WIDTH - 80, bottomY, 70, 17).build());
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (maxScroll > 0.0) {
            this.scrollOffset = Mth.clamp(this.scrollOffset - scrollY * 22.0, 0.0, this.maxScroll);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private List<SpiritualTechnique> collectLearnedSpiritual(PlayerRpgData data) {
        List<SpiritualTechnique> list = new ArrayList<>();
        if (data == null) return list;
        for (SpiritualTechnique tech : SpiritualTechnique.values()) {
            if (data.hasSkill(tech.getId())) {
                list.add(tech);
            }
        }
        return list;
    }

    private ItemStack findSpiritualSword(Player player) {
        if (player == null) return ItemStack.EMPTY;
        if (player.getMainHandItem().getItem() instanceof SpiritualSwordItem) {
            return player.getMainHandItem();
        }
        if (player.getOffhandItem().getItem() instanceof SpiritualSwordItem) {
            return player.getOffhandItem();
        }
        for (ItemStack stack : player.getInventory().items) {
            if (stack.getItem() instanceof SpiritualSwordItem) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    private List<LearnedEntry> collectLearnedOther(Player player, PlayerRpgData data) {
        List<LearnedEntry> entries = new ArrayList<>();
        if (player == null || data == null) return entries;

        ItemStack swordStack = findSpiritualSword(player);
        String dashKey = ModKeyMappings.DASH_KEY.get().getTranslatedKeyMessage().getString();
        String magicKey = ModKeyMappings.MAGIC_MODIFIER_KEY.get().getTranslatedKeyMessage().getString();
        String swordKey = ModKeyMappings.RELEASE_SWORD_KEY.get().getTranslatedKeyMessage().getString();
        String summonKey = ModKeyMappings.SUMMON_GUARDIAN_KEY.get().getTranslatedKeyMessage().getString();

        // 1. Dash 360°
        if (data.hasSkill("agility_dash")) {
            String dashCdStr = String.format(Locale.ROOT, "%.1f", data.getDashCooldownTicks(player) / 20.0f);
            List<Component> tt = new ArrayList<>();
            tt.add(Component.translatable("tenseicraft.gui.skills.dash.tt_title"));
            tt.add(Component.translatable("tenseicraft.gui.skills.dash.tt_key", dashKey, dashCdStr));
            wrapLines(tt, Component.translatable("tenseicraft.gui.skills.dash.tt_desc").getString(), ChatFormatting.GRAY, 220);
            entries.add(new LearnedEntry(
                    Component.translatable("tenseicraft.gui.skills.dash.title").getString(),
                    "§e[" + dashKey + "]",
                    Component.translatable("tenseicraft.gui.skills.dash.subline", dashCdStr).getString(),
                    0xFF3A8FB7,
                    tt
            ));
        }

        // 1b. Percepción Mejorada (Habilidad Pasiva del Viajero de Mundos)
        if (data.hasSkill(TenseiMinimapHud.SKILL_ENHANCED_PERCEPTION)) {
            List<Component> tt = new ArrayList<>();
            tt.add(Component.translatable("tenseicraft.gui.skills.enhanced_perception.tt_title"));
            tt.add(Component.translatable("tenseicraft.gui.skills.enhanced_perception.tt_ctrl"));
            wrapLines(tt, Component.translatable("tenseicraft.gui.skills.enhanced_perception.tt_desc").getString(), ChatFormatting.GRAY, 220);
            entries.add(new LearnedEntry(
                    Component.translatable("tenseicraft.gui.skills.enhanced_perception.title").getString(),
                    Component.translatable("tenseicraft.gui.skills.enhanced_perception.ctrl_badge").getString(),
                    Component.translatable("tenseicraft.gui.skills.enhanced_perception.subline").getString(),
                    0xFFD4AF37,
                    tt
            ));
        }

        // 2. Doble Salto Aéreo
        if (data.hasSkill("agility_double_jump")) {
            List<Component> tt = new ArrayList<>();
            tt.add(Component.translatable("tenseicraft.gui.skills.double_jump.tt_title"));
            tt.add(Component.translatable("tenseicraft.gui.skills.double_jump.tt_ctrl"));
            wrapLines(tt, Component.translatable("tenseicraft.gui.skills.double_jump.tt_desc").getString(), ChatFormatting.GRAY, 220);
            entries.add(new LearnedEntry(
                    Component.translatable("tenseicraft.gui.skills.double_jump.title").getString(),
                    Component.translatable("tenseicraft.gui.skills.double_jump.ctrl_badge").getString(),
                    Component.translatable("tenseicraft.gui.skills.double_jump.subline").getString(),
                    0xFF45A860,
                    tt
            ));
        }

        // 3. Afinidad Espiritual
        if (data.hasSkill("magic_affinity")) {
            List<Component> tt = new ArrayList<>();
            tt.add(Component.translatable("tenseicraft.gui.skills.affinity.tt_title"));
            tt.add(Component.translatable("tenseicraft.gui.skills.affinity.tt_ctrl", magicKey));
            wrapLines(tt, Component.translatable("tenseicraft.gui.skills.affinity.tt_desc").getString(), ChatFormatting.GRAY, 220);
            entries.add(new LearnedEntry(
                    Component.translatable("tenseicraft.gui.skills.affinity.title").getString(),
                    "§e[" + magicKey + "] + 1/2/3",
                    Component.translatable("tenseicraft.gui.skills.affinity.subline").getString(),
                    0xFF9C55CC,
                    tt
            ));
        }

        // 4. Espada Espiritual — Liberación
        if (data.hasReceivedSpiritualSword() || !swordStack.isEmpty()) {
            List<Component> tt = new ArrayList<>();
            tt.add(Component.translatable("tenseicraft.gui.skills.sword_release.tt_title"));
            tt.add(Component.translatable("tenseicraft.gui.skills.sword_release.tt_key", swordKey));
            String subline;
            if (!swordStack.isEmpty()) {
                SpiritualSwordItem.BladeStyle style = SpiritualSwordItem.getBladeStyle(swordStack);
                SpiritualSwordItem.BladeElement elem = SpiritualSwordItem.getBladeElement(swordStack);
                SpiritualSwordItem.BladeResonance res = SpiritualSwordItem.getBladeResonance(swordStack);
                int aff = SpiritualSwordItem.getAffinity(swordStack);
                int maxAff = SpiritualSwordItem.getMaxAffinity(swordStack);
                Component styleName = Component.translatable(style.getTranslationKey());
                Component elemName = Component.translatable(elem.getTranslationKey());
                Component resName = Component.translatable(res.getTranslationKey());
                subline = Component.translatable("tenseicraft.gui.skills.sword_release.subline_equipped",
                        style.getColor().toString(), styleName, elem.getColor().toString(), elemName).getString();
                tt.add(Component.translatable("tenseicraft.gui.skills.sword_release.tt_style", style.getColor().toString(), styleName));
                tt.add(Component.translatable("tenseicraft.gui.skills.sword_release.tt_elem", elem.getColor().toString(), elemName));
                tt.add(Component.translatable("tenseicraft.gui.skills.sword_release.tt_res", res.getColor().toString(), resName));
                tt.add(Component.translatable("tenseicraft.gui.skills.sword_release.tt_aff", aff, maxAff));
            } else {
                subline = Component.translatable("tenseicraft.gui.skills.sword_release.subline_unequipped").getString();
            }
            tt.add(Component.translatable("tenseicraft.gui.skills.sword_release.tt_free_mana"));
            entries.add(new LearnedEntry(
                    Component.translatable("tenseicraft.gui.skills.sword_release.title").getString(),
                    "§e[" + swordKey + "]",
                    subline,
                    0xFFAA44CC,
                    tt
            ));
        }

        // 5. 1ª Liberación Activa
        if (data.isFirstReleaseUnlocked() || (!swordStack.isEmpty() && SpiritualSwordItem.isFirstReleaseUnlocked(swordStack))) {
            List<Component> tt = new ArrayList<>();
            String title;
            String subline;
            if (!swordStack.isEmpty()) {
                SpiritualSwordItem.BladeRelease rel = SpiritualSwordItem.getBladeRelease(swordStack);
                Component relName = Component.translatable(rel.getTranslationKey());
                String relDesc = Component.translatable(rel.getDescriptionKey()).getString();
                title = Component.translatable("tenseicraft.gui.skills.first_release.named", rel.getColor().toString(), relName).getString();
                String costLine = Component.translatable("tenseicraft.gui.skills.first_release.cost_cd",
                        (int) rel.getManaCost(), String.format(Locale.ROOT, "%.1f", rel.getCooldownTicks() / 20.0f)).getString();
                subline = Component.translatable("tenseicraft.gui.skills.first_release.subline_released", costLine).getString();
                tt.add(Component.literal(title));
                tt.add(Component.translatable("tenseicraft.gui.skills.first_release.tt_usage_released"));
                tt.add(Component.literal(costLine));
                wrapLines(tt, relDesc, ChatFormatting.GRAY, 220);
            } else {
                title = Component.translatable("tenseicraft.gui.skills.first_release.generic_title").getString();
                subline = Component.translatable("tenseicraft.gui.skills.first_release.generic_subline").getString();
                tt.add(Component.literal(title));
                tt.add(Component.translatable("tenseicraft.gui.skills.first_release.tt_usage"));
                wrapLines(tt, Component.translatable("tenseicraft.gui.skills.first_release.tt_unequipped").getString(), ChatFormatting.GRAY, 220);
            }
            entries.add(new LearnedEntry(
                    title,
                    Component.translatable("tenseicraft.gui.skills.first_release.ctrl_badge").getString(),
                    subline,
                    0xFFD4AF37,
                    tt
            ));
        }

        // 6. Guardián Espiritual
        if (data.hasChosenGuardian()) {
            String gId = data.getChosenGuardian();
            Component gName = switch (gId) {
                case "starry" -> Component.translatable("tenseicraft.guardian.starry.full");
                case "chubby" -> Component.translatable("tenseicraft.guardian.chubby.full");
                default -> Component.translatable("tenseicraft.guardian.brambi.full");
            };
            int vital = data.getGuardianVitalEnergy();
            int maxVital = PlayerRpgData.MAX_GUARDIAN_VITAL_ENERGY;
            List<Component> tt = new ArrayList<>();
            tt.add(Component.translatable("tenseicraft.gui.skills.guardian.tt_title", gName));
            tt.add(Component.translatable("tenseicraft.gui.skills.guardian.tt_summon", summonKey));
            tt.add(Component.translatable("tenseicraft.gui.stats.vital_energy", vital, maxVital));
            wrapLines(tt, Component.translatable("tenseicraft.gui.skills.guardian.tt_desc").getString(), ChatFormatting.GRAY, 220);
            entries.add(new LearnedEntry(
                    Component.translatable("tenseicraft.gui.stats.guardian_named", gName).getString(),
                    "§e[" + summonKey + "]",
                    Component.translatable("tenseicraft.gui.skills.guardian.subline", vital, maxVital).getString(),
                    0xFF55A065,
                    tt
            ));
        }

        // 7. Senda de los Heraldos / Bendición Olímpica
        if (data.hasDivineBlessingUnlocked() && data.getPatronGod() != null) {
            GreekGod god = data.getPatronGod();
            if (data.hasHeraldDoublePoints()) {
                entries.add(new LearnedEntry(
                        Component.translatable("tenseicraft.gui.skills.herald.title", god.getBadge()).getString(),
                        "§a[100/200]",
                        Component.translatable("tenseicraft.gui.skills.herald.subline").getString(),
                        0xFF66CC66,
                        List.of(Component.translatable("tenseicraft.gui.skills.herald.tt"))
                ));
            }
            if (data.hasDivineGodBlessingUnlocked()) {
                int tier = GreekGod.getBlessingTier(data.getRank());
                String roman = tier == 1 ? "I" : (tier == 2 ? "II" : "III");
                List<Component> tt = new ArrayList<>();
                tt.add(Component.translatable("tenseicraft.gui.skills.supreme_herald.tt_title", god.getBadge(), god.getBlessingNameComponent(), roman));
                tt.add(Component.translatable("tenseicraft.gui.skills.supreme_herald.tt_resist"));
                for (Component detail : god.getBlessingDetailsComponents(tier)) {
                    wrapLines(tt, detail.getString(), ChatFormatting.GRAY, 220);
                }
                entries.add(new LearnedEntry(
                        Component.translatable("tenseicraft.gui.skills.supreme_herald.title", god.getBadge(), god.getBlessingNameComponent()).getString(),
                        Component.translatable("tenseicraft.gui.skills.supreme_herald.badge", roman).getString(),
                        Component.translatable("tenseicraft.gui.skills.supreme_herald.subline", god.getBlessingShortSummaryComponent()).getString(),
                        0xFFD4AF37,
                        tt
                ));
            }
        }

        return entries;
    }

    private void wrapLines(List<Component> out, String text, ChatFormatting color, int maxWidth) {
        if (text == null || text.isEmpty()) return;
        for (FormattedText ft : this.font.getSplitter().splitLines(text, maxWidth, Style.EMPTY)) {
            out.add(Component.literal(ft.getString()).withStyle(color));
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (ModKeyMappings.OPEN_SKILLS_KEY.get().matches(keyCode, scanCode)
                || (this.minecraft != null && this.minecraft.options.keyInventory.matches(keyCode, scanCode))) {
            this.onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, 0xB8080A12);
        RpgUiHelper.drawPanelFrame(graphics, leftPos, topPos, GUI_WIDTH, guiHeight);

        Player player = Minecraft.getInstance().player;
        PlayerRpgData data = (player != null) ? player.getData(ModAttachments.PLAYER_RPG_DATA) : null;

        List<SpiritualTechnique> learnedSpiritual = collectLearnedSpiritual(data);
        List<LearnedEntry> learnedOther = collectLearnedOther(player, data);
        boolean showFury = data != null && data.isDenseSoul() && data.isPrimordialFuryTabUnlocked();

        // Sub-cabecera
        graphics.drawString(this.font, Component.translatable("tenseicraft.gui.skills.header"), leftPos + 10, topPos + 30, 0xFFFFFFFF, true);
        Component summary = Component.translatable("tenseicraft.gui.skills.summary", learnedSpiritual.size(), SpiritualTechnique.values().length, learnedOther.size());
        graphics.drawString(this.font, summary, leftPos + GUI_WIDTH - 10 - this.font.width(summary), topPos + 30, 0xFFFFFFFF, false);
        graphics.hLine(leftPos + 8, leftPos + GUI_WIDTH - 8, topPos + 41, 0xFF34394C);

        int viewX = leftPos + 10;
        int viewTop = topPos + 45;
        int viewBottom = topPos + guiHeight - (this.parentScreen != null ? 28 : 16);
        int viewH = viewBottom - viewTop;
        int cardW = GUI_WIDTH - 28;
        int cardH = 34;

        boolean insideViewport = mouseX >= viewX && mouseX <= viewX + cardW && mouseY >= viewTop && mouseY <= viewBottom;
        List<Component> hoveredTooltip = null;

        graphics.enableScissor(viewX, viewTop, viewX + cardW, viewBottom);
        int itemY = viewTop - (int) Math.round(scrollOffset);
        int startY = itemY;

        // --- SECCIÓN 1: TÉCNICAS ESPIRITUALES ---
        drawSkillsSectionHeader(graphics, viewX, itemY, cardW,
                Component.translatable("tenseicraft.gui.skills.tab.spiritual", learnedSpiritual.size()));
        itemY += 16;

        if (learnedSpiritual.isEmpty()) {
            graphics.drawString(this.font, Component.translatable("tenseicraft.gui.skills.empty_spiritual_1"), viewX + 6, itemY + 2, 0xFFAAAAAA, false);
            graphics.drawString(this.font, Component.translatable("tenseicraft.gui.skills.empty_spiritual_2"), viewX + 6, itemY + 13, 0xFF777777, false);
            itemY += 28;
        } else {
            String magicKey = ModKeyMappings.MAGIC_MODIFIER_KEY.get().getTranslatedKeyMessage().getString();
            boolean freeMana = player != null && PlayerRpgData.isHoldingReleasedSpiritualSword(player);
            for (SpiritualTechnique tech : learnedSpiritual) {
                boolean hover = insideViewport && mouseX >= viewX && mouseX <= viewX + cardW && mouseY >= itemY && mouseY <= itemY + cardH;

                graphics.fill(viewX, itemY, viewX + cardW, itemY + cardH, hover ? 0xAA172034 : 0x66101524);
                graphics.renderOutline(viewX, itemY, cardW, cardH, hover ? 0xFFE5A93C : 0xFF5D3F88);

                Component tierTag = switch (tech) {
                    case HAKUREI -> Component.translatable("tenseicraft.gui.tech_tier_short.unique");
                    case CONNECT_REALITIES, OPPRESSIVE_AURA -> Component.translatable("tenseicraft.gui.tech_tier_short.advanced");
                    case FAST_HEALING -> Component.translatable("tenseicraft.gui.tech_tier_short.intermediate");
                    default -> Component.translatable("tenseicraft.gui.tech_tier_short.beginner");
                };
                String rawName = (tech == SpiritualTechnique.ELEMENTAL_BALL && player != null)
                        ? SpiritualTechnique.getDynamicElementalBallNameComponent(player).getString()
                        : tech.getDisplayNameComponent().getString();
                String compactName = rawName
                        .replace("Técnica Espiritual Nro. ", "Nº ")
                        .replace("Spiritual Technique No. ", "No. ")
                        .replace("Spiritual Technique Nº ", "Nº ")
                        .replace("Spiritual Technique #", "#");
                String comboStr = "§e[" + magicKey + "] + " + tech.getSequenceDisplay();
                int comboW = this.font.width(comboStr);

                String line1Left = tierTag.getString() + " §f" + compactName;
                graphics.drawString(this.font, RpgUiHelper.clip(this.font, line1Left, cardW - comboW - 18), viewX + 6, itemY + 5, 0xFFFFFFFF, false);
                graphics.drawString(this.font, comboStr, viewX + cardW - 6 - comboW, itemY + 5, 0xFFFFFFFF, false);

                float cdSec = (data != null && player != null)
                        ? data.getTechniqueCooldownTicks(player, tech) / 20.0f
                        : tech.getCooldownSeconds();
                String cdFormatted = String.format(Locale.ROOT, "%.1f", cdSec);
                String statsStr = (freeMana ? "§a0 MP" : "§b" + (int) tech.getManaCost() + " MP")
                        + " §8| §3" + cdFormatted + "s";
                int statsW = this.font.width(statsStr);
                String chantLine = "§d" + tech.getChant();
                graphics.drawString(this.font, RpgUiHelper.clip(this.font, chantLine, cardW - statsW - 18), viewX + 6, itemY + 19, 0xFFDDDDDD, false);
                graphics.drawString(this.font, statsStr, viewX + cardW - 6 - statsW, itemY + 19, 0xFFFFFFFF, false);

                if (hover) {
                    List<Component> tt = new ArrayList<>();
                    tt.add(Component.literal(tech.getColor() + "" + ChatFormatting.BOLD + rawName));
                    tt.add(Component.translatable("tenseicraft.gui.skills.tt_rank_chant", tierTag, tech.getChant()));
                    tt.add(Component.translatable("tenseicraft.gui.skills.tt_combo", magicKey, tech.getSequenceDisplay()));
                    tt.add(Component.translatable(
                            freeMana ? "tenseicraft.gui.skills.tt_cost_cd_free" : "tenseicraft.gui.skills.tt_cost_cd_normal",
                            (int) tech.getManaCost(), cdFormatted));
                    wrapLines(tt, tech.getDescriptionComponent().getString(), ChatFormatting.GRAY, 220);
                    hoveredTooltip = tt;
                }
                itemY += 38;
            }
        }

        itemY += 6;

        // --- SECCIÓN 2: ARTES, MOVILIDAD Y DOMINIOS ---
        drawSkillsSectionHeader(graphics, viewX, itemY, cardW,
                Component.translatable("tenseicraft.gui.skills.tab.arts", learnedOther.size()));
        itemY += 16;

        if (learnedOther.isEmpty()) {
            graphics.drawString(this.font, Component.translatable("tenseicraft.gui.skills.empty_arts_1"), viewX + 6, itemY + 2, 0xFFAAAAAA, false);
            graphics.drawString(this.font, Component.translatable("tenseicraft.gui.skills.empty_arts_2"), viewX + 6, itemY + 13, 0xFF777777, false);
            itemY += 28;
        } else {
            for (LearnedEntry entry : learnedOther) {
                boolean hover = insideViewport && mouseX >= viewX && mouseX <= viewX + cardW && mouseY >= itemY && mouseY <= itemY + cardH;

                graphics.fill(viewX, itemY, viewX + cardW, itemY + cardH, hover ? 0xAA172034 : 0x66101524);
                graphics.renderOutline(viewX, itemY, cardW, cardH, hover ? 0xFFE5A93C : entry.borderColor());

                int ctrlW = this.font.width(entry.controlBadge());
                graphics.drawString(this.font, RpgUiHelper.clip(this.font, entry.title(), cardW - ctrlW - 18), viewX + 6, itemY + 5, 0xFFFFFFFF, false);
                graphics.drawString(this.font, entry.controlBadge(), viewX + cardW - 6 - ctrlW, itemY + 5, 0xFFFFFFFF, false);
                graphics.drawString(this.font, RpgUiHelper.clip(this.font, entry.subline(), cardW - 12), viewX + 6, itemY + 19, 0xFFBBBBBB, false);

                if (hover && hoveredTooltip == null) {
                    hoveredTooltip = entry.tooltip();
                }
                itemY += 38;
            }
        }

        // --- SECCIÓN 3 (SI DESBLOQUEADA): FURIA PRIMORDIAL ---
        if (showFury) {
            itemY += 6;
            drawSkillsSectionHeader(graphics, viewX, itemY, cardW, Component.translatable("tenseicraft.gui.fury.header"));
            itemY += 16;
            boolean trained = data.isPrimordialFuryTrained();
            String releaseKey = ModKeyMappings.RELEASE_SWORD_KEY.get().getTranslatedKeyMessage().getString().toUpperCase();
            String[][] furyCards = {
                    { Component.translatable("tenseicraft.gui.fury.card1.title").getString(), Component.translatable("tenseicraft.gui.fury.card1.ctrl", releaseKey).getString(), Component.translatable("tenseicraft.gui.fury.card1.desc").getString() },
                    { Component.translatable("tenseicraft.gui.fury.card2.title").getString(), Component.translatable("tenseicraft.gui.fury.card2.ctrl").getString(), Component.translatable("tenseicraft.gui.fury.card2.desc").getString() },
                    { Component.translatable("tenseicraft.gui.fury.card3.title").getString(), Component.translatable("tenseicraft.gui.fury.card3.ctrl").getString(), Component.translatable("tenseicraft.gui.fury.card3.desc").getString() },
                    { Component.translatable("tenseicraft.gui.fury.card4.title").getString(), Component.translatable("tenseicraft.gui.fury.card4.ctrl").getString(), Component.translatable("tenseicraft.gui.fury.card4.desc").getString() }
            };
            for (String[] fc : furyCards) {
                graphics.fill(viewX, itemY, viewX + cardW, itemY + 38, trained ? 0xCC1B1E32 : 0xAA10131E);
                graphics.renderOutline(viewX, itemY, cardW, 38, trained ? 0xFFE5A93C : 0xFF31364A);
                String t = trained ? fc[0] : "§8🔒 " + fc[0].replaceAll("§.", "");
                String c = trained ? fc[1] : "§8" + fc[1].replaceAll("§.", "");
                int cw = this.font.width(c);
                graphics.drawString(this.font, RpgUiHelper.clip(this.font, t, cardW - cw - 16), viewX + 6, itemY + 5, 0xFFFFFFFF, false);
                graphics.drawString(this.font, c, viewX + cardW - 6 - cw, itemY + 5, 0xFFE0E0E0, false);
                String desc = trained ? fc[2] : Component.translatable("tenseicraft.gui.fury.locked_desc").getString();
                graphics.drawString(this.font, RpgUiHelper.clip(this.font, desc, cardW - 12), viewX + 6, itemY + 19, 0xFFCCCCCC, false);
                itemY += 42;
            }
        }

        graphics.disableScissor();

        int totalContentH = itemY - startY;
        this.maxScroll = Math.max(0.0, totalContentH - viewH);
        this.scrollOffset = Mth.clamp(this.scrollOffset, 0.0, this.maxScroll);
        RpgUiHelper.drawScrollbar(graphics, leftPos + GUI_WIDTH - 11, viewTop, viewH, scrollOffset, maxScroll);

        String hint = Component.translatable("tenseicraft.gui.skills.footer_hint").getString();
        int maxHintW = (this.parentScreen != null) ? (GUI_WIDTH - 100) : (GUI_WIDTH - 24);
        graphics.drawString(this.font, RpgUiHelper.clip(this.font, hint, maxHintW), leftPos + 10, topPos + guiHeight - 13, 0xFF999999, false);

        super.render(graphics, mouseX, mouseY, partialTick);

        if (hoveredTooltip != null && !hoveredTooltip.isEmpty()) {
            graphics.renderComponentTooltip(this.font, hoveredTooltip, mouseX, mouseY);
        }
    }

    private void drawSkillsSectionHeader(GuiGraphics g, int x, int y, int w, Component title) {
        g.fill(x, y, x + w, y + 13, 0x881B2136);
        g.hLine(x, x + w - 1, y + 12, 0xFF8C7233);
        g.drawString(this.font, title, x + 5, y + 3, 0xFFFFD866, true);
    }
}
