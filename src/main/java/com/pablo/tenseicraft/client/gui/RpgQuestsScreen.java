package com.pablo.tenseicraft.client.gui;

import com.pablo.tenseicraft.client.ModKeyMappings;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.FactionType;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.network.QuestActionPayload;
import com.pablo.tenseicraft.quests.AdventurerPath;
import com.pablo.tenseicraft.quests.GuildContractManager;
import com.pablo.tenseicraft.quests.PlayerQuestData;
import com.pablo.tenseicraft.quests.Quest;
import com.pablo.tenseicraft.quests.QuestLine;
import com.pablo.tenseicraft.quests.QuestRegistry;
import com.pablo.tenseicraft.quests.QuestType;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Diario de Misiones.
 * <ul>
 *   <li><b>Principales</b>: la historia de Astralis y la trama de cada facción, por capítulos. Se llevan en paralelo
 *   y se pueden pausar y retomar cuando se quiera.</li>
 *   <li><b>Secundarias</b>: contratos del Gremio y de las facciones, encargos de los Heraldos, cartas y demás.
 *   En el tablón de un NPC se ven también sus encargos disponibles.</li>
 *   <li><b>Camino</b>: guía del Aventurero, que se completa sola.</li>
 * </ul>
 */
public class RpgQuestsScreen extends Screen {

    private static final int TAB_MAIN = 0;
    private static final int TAB_SECONDARY = 1;
    private static final int TAB_PATH = 2;

    private static final int GUI_WIDTH = 360;
    private static final int GUI_HEIGHT = 238;
    private static final int PAGE_SIZE = 4;
    private static final int CHAPTERS_PER_PAGE = 3;

    // Tarjeta narrativa de la pestaña Principales
    private static final int CARD_Y = 80;
    private static final int CARD_H = 100;

    @Nullable
    private final Screen parentScreen;
    private int leftPos;
    private int topPos;
    private int selectedTab;
    private QuestLine selectedLine = QuestLine.STORY;
    private int selectedChapter = -1;
    private int chapterPage = 0;
    private int currentPage = 0;
    private int lastQuestSyncHash = -1;
    /** Hay un botón (seguir / entregar) en el hueco de la pista inferior de Principales. */
    private boolean mainActionShown = false;

    public RpgQuestsScreen(@Nullable Screen parentScreen) {
        super(Component.translatable("tenseicraft.gui.quests_title"));
        this.parentScreen = parentScreen;
        String npcType = npcType();
        // Desde un NPC con tablón se abre directamente su tablón de encargos
        this.selectedTab = ("guild_master".equals(npcType) || "alice".equals(npcType) || "elder_wizard".equals(npcType))
                ? TAB_SECONDARY : TAB_MAIN;
        Player player = Minecraft.getInstance().player;
        if (player != null) {
            this.selectedLine = defaultLine(player.getData(ModAttachments.PLAYER_QUEST_DATA));
        }
    }

    private String npcType() {
        return (this.parentScreen instanceof NpcDialogueScreen ds) ? ds.getNpcType() : "";
    }

    // =========================================================================
    // Estado de una misión (incluye la prueba de Alice, guardada en PlayerRpgData)
    // =========================================================================

    private static boolean isActive(Quest q, @Nullable PlayerRpgData rpg, @Nullable PlayerQuestData data) {
        return (data != null && data.isQuestActive(q.id()))
                || ("alice_spiritual_trial".equals(q.id()) && rpg != null && rpg.isAliceQuestActive());
    }

    private static boolean isClaimed(Quest q, @Nullable PlayerRpgData rpg, @Nullable PlayerQuestData data) {
        return (data != null && data.isQuestClaimed(q.id()))
                || ("alice_spiritual_trial".equals(q.id()) && rpg != null && rpg.hasReceivedSpiritualSword());
    }

    private int resolveProgress(Player player, Quest quest, @Nullable PlayerRpgData rpg, @Nullable PlayerQuestData data) {
        if (quest.type() == QuestType.COLLECT_ITEMS && quest.requiredItem() != null) {
            return player.getInventory().countItem(quest.requiredItem());
        } else if ("alice_spiritual_trial".equals(quest.id()) && rpg != null) {
            return rpg.getAliceDMonstersKilled();
        }
        return (data != null) ? data.getProgress(quest.id()) : 0;
    }

    private static boolean lineStarted(QuestLine line, @Nullable PlayerRpgData rpg, @Nullable PlayerQuestData data) {
        if (line == QuestLine.STORY) return true;
        for (Quest q : line.allChapters()) {
            if (isActive(q, rpg, data) || isClaimed(q, rpg, data)) return true;
        }
        return false;
    }

    /** Trama de la misión seguida en el HUD, o la Historia. */
    private static QuestLine defaultLine(@Nullable PlayerQuestData data) {
        if (data != null && !data.getPinnedQuestId().isEmpty()) {
            Quest pinned = QuestRegistry.getQuest(data.getPinnedQuestId());
            QuestLine line = pinned != null ? QuestLine.of(pinned) : null;
            if (line != null) return line;
        }
        return QuestLine.STORY;
    }

    private static Component npcName(@Nullable FactionType faction) {
        if (faction == FactionType.SPIRITUAL_REAPERS) return Component.literal("Alice");
        if (faction == FactionType.COURT_MAGES) return Component.translatable("tenseicraft.gui.quests.npc_wizard");
        return Component.translatable("tenseicraft.gui.quests.npc_guild");
    }

    private boolean canInteractHere(@Nullable FactionType faction) {
        String npc = npcType();
        if (faction == FactionType.SPIRITUAL_REAPERS) return "alice".equals(npc);
        if (faction == FactionType.COURT_MAGES) return "elder_wizard".equals(npc);
        return "guild_master".equals(npc);
    }

    // =========================================================================
    // Widgets
    // =========================================================================

    @Override
    protected void init() {
        super.init();
        this.leftPos = (this.width - GUI_WIDTH) / 2;
        this.topPos = (this.height - GUI_HEIGHT) / 2;
        this.mainActionShown = false;

        RpgUiHelper.addNavigationBar(this, this::addRenderableWidget, leftPos, topPos, GUI_WIDTH, RpgUiHelper.NavTab.QUESTS);

        Player player = Minecraft.getInstance().player;
        if (player == null) return;
        PlayerRpgData rpgData = player.getData(ModAttachments.PLAYER_RPG_DATA);
        PlayerQuestData questData = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        this.lastQuestSyncHash = computeQuestSyncHash(questData);

        int tabY = topPos + 42;
        int tabW = 112;
        int tabGap = 6;
        addTab(TAB_MAIN, "§d§l", "tenseicraft.gui.quests.tab.main", "tenseicraft.gui.quests.tab.main_tooltip", leftPos + 10, tabY, tabW);
        addTab(TAB_SECONDARY, "§e§l", "tenseicraft.gui.quests.tab.secondary", "tenseicraft.gui.quests.tab.secondary_tooltip",
                leftPos + 10 + tabW + tabGap, tabY, tabW);
        addTab(TAB_PATH, "§a§l", "tenseicraft.gui.quests.tab.path", "tenseicraft.gui.quests.tab.path_tooltip",
                leftPos + 10 + (tabW + tabGap) * 2, tabY, tabW);

        if (selectedTab == TAB_MAIN) {
            initMainTab(player, rpgData, questData);
        } else {
            initListTab(player, rpgData, questData);
        }

        if (this.parentScreen != null) {
            this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.gui.back_btn"), b -> {
                if (this.minecraft != null) {
                    this.minecraft.setScreen(this.parentScreen);
                }
            }).bounds(leftPos + GUI_WIDTH - 80, topPos + GUI_HEIGHT - 24, 70, 17).build());
        }
    }

    private void addTab(int tab, String activeStyle, String key, String tooltipKey, int x, int y, int w) {
        Component label = Component.literal(selectedTab == tab ? activeStyle : "§7").append(Component.translatable(key));
        Button btn = Button.builder(label, b -> {
            selectedTab = tab;
            currentPage = 0;
            selectedChapter = -1;
            this.rebuildWidgets();
        }).bounds(x, y, w, 17).tooltip(Tooltip.create(Component.translatable(tooltipKey))).build();
        btn.active = selectedTab != tab;
        this.addRenderableWidget(btn);
    }

    private void initMainTab(Player player, @Nullable PlayerRpgData rpgData, @Nullable PlayerQuestData questData) {
        // 1. Selector de trama
        QuestLine[] lines = QuestLine.values();
        int lineGap = 4;
        int lineW = (GUI_WIDTH - 20 - lineGap * (lines.length - 1)) / lines.length;
        for (int i = 0; i < lines.length; i++) {
            QuestLine line = lines[i];
            boolean started = lineStarted(line, rpgData, questData);
            boolean selected = line == selectedLine;
            String prefix = selected ? "§l" : (started ? "" : "§8🔒 ");
            Component label = Component.literal(prefix).append(Component.translatable(line.nameKey()))
                    .withStyle(s -> s.withColor(started ? line.getColor() : 0x777777));
            Button btn = Button.builder(label, b -> {
                selectedLine = line;
                selectedChapter = -1;
                this.rebuildWidgets();
            }).bounds(leftPos + 10 + i * (lineW + lineGap), topPos + 62, lineW, 15)
                    .tooltip(Tooltip.create(Component.translatable(started
                            ? "tenseicraft.gui.quests.line_tooltip" : line.lockedHintKey())))
                    .build();
            btn.active = !selected;
            this.addRenderableWidget(btn);
        }

        if (!lineStarted(selectedLine, rpgData, questData)) return;

        // 2. Capítulos de la trama seleccionada
        List<Quest> chapters = selectedLine.visibleChapters(questData);
        if (chapters.isEmpty()) return;
        if (selectedChapter < 0 || selectedChapter >= chapters.size()) {
            selectedChapter = defaultChapter(chapters, rpgData, questData);
            chapterPage = selectedChapter / CHAPTERS_PER_PAGE;
        }
        int totalPages = Math.max(1, (int) Math.ceil(chapters.size() / (double) CHAPTERS_PER_PAGE));
        chapterPage = Math.max(0, Math.min(chapterPage, totalPages - 1));

        int pillY = topPos + CARD_Y + CARD_H + 6;
        int pillW = 108;
        int pillGap = 8;
        int start = chapterPage * CHAPTERS_PER_PAGE;
        int end = Math.min(chapters.size(), start + CHAPTERS_PER_PAGE);
        for (int idx = start; idx < end; idx++) {
            final int chapterIdx = idx;
            Quest q = chapters.get(idx);
            boolean claimed = isClaimed(q, rpgData, questData);
            boolean active = isActive(q, rpgData, questData);
            boolean selected = chapterIdx == selectedChapter;
            int px = leftPos + 10 + (idx - start) * (pillW + pillGap);
            if (claimed || active) {
                Component label = Component.literal((claimed ? "§a✔ " : "§d★ ") + (selected ? "§l" : ""))
                        .append(Component.translatable("tenseicraft.gui.quests.part_label", chapterIdx + 1));
                Button btn = Button.builder(label, b -> {
                    selectedChapter = chapterIdx;
                    this.rebuildWidgets();
                }).bounds(px, pillY, pillW, 18)
                        .tooltip(Tooltip.create(q.getTitle().copy().withStyle(claimed ? ChatFormatting.GREEN : ChatFormatting.LIGHT_PURPLE)))
                        .build();
                btn.active = !selected;
                this.addRenderableWidget(btn);
            } else {
                Button locked = Button.builder(Component.translatable("tenseicraft.gui.quests.part_locked", chapterIdx + 1), b -> {})
                        .bounds(px, pillY, pillW, 18)
                        .tooltip(Tooltip.create(Component.translatable("tenseicraft.gui.quests.chapter_locked_tooltip")))
                        .build();
                locked.active = false;
                this.addRenderableWidget(locked);
            }
        }

        int bottomY = topPos + GUI_HEIGHT - 24;
        addPager(bottomY, chapterPage > 0, chapterPage < totalPages - 1,
                () -> chapterPage--, () -> chapterPage++);

        // 3. Acción del capítulo seleccionado: entregar en su NPC o seguirlo en el HUD
        Quest sel = chapters.get(selectedChapter);
        boolean active = isActive(sel, rpgData, questData);
        boolean claimed = isClaimed(sel, rpgData, questData);
        if (!active || claimed || questData == null) return;
        // Los capítulos de trama se entregan hablando con su NPC (el diálogo encadena el siguiente capítulo):
        // cuando está listo no hay botón, solo la pista de a quién hablar.
        boolean done = resolveProgress(player, sel, rpgData, questData) >= sel.targetCount();
        if (done && !sel.isMain()) return;
        {
            boolean pinned = questData.isPinned(sel.id());
            Component pinLabel = Component.literal(pinned ? "§6★ " : "§7☆ ")
                    .append(Component.translatable(pinned ? "tenseicraft.gui.quests.pinned_btn" : "tenseicraft.gui.quests.pin_btn"));
            this.addRenderableWidget(Button.builder(pinLabel,
                            b -> PacketDistributor.sendToServer(new QuestActionPayload(sel.id(), QuestActionPayload.ACTION_TOGGLE_PIN)))
                    .bounds(leftPos + 130, bottomY, 96, 17)
                    .tooltip(Tooltip.create(Component.translatable(pinned
                            ? "tenseicraft.gui.quests.unpin_tooltip" : "tenseicraft.gui.quests.pin_tooltip")))
                    .build());
        }
        this.mainActionShown = true;
    }

    /** Capítulo en curso; si no hay, el último completado. */
    private static int defaultChapter(List<Quest> chapters, @Nullable PlayerRpgData rpg, @Nullable PlayerQuestData data) {
        for (int i = 0; i < chapters.size(); i++) {
            if (isActive(chapters.get(i), rpg, data) && !isClaimed(chapters.get(i), rpg, data)) return i;
        }
        int last = 0;
        for (int i = 0; i < chapters.size(); i++) {
            if (isClaimed(chapters.get(i), rpg, data)) last = i;
        }
        return last;
    }

    private void addPager(int y, boolean canPrev, boolean canNext, Runnable prev, Runnable next) {
        Button prevBtn = Button.builder(Component.literal("§e◀"), b -> {
            prev.run();
            this.rebuildWidgets();
        }).bounds(leftPos + 10, y, 24, 17).build();
        prevBtn.active = canPrev;
        this.addRenderableWidget(prevBtn);
        Button nextBtn = Button.builder(Component.literal("§e▶"), b -> {
            next.run();
            this.rebuildWidgets();
        }).bounds(leftPos + 92, y, 24, 17).build();
        nextBtn.active = canNext;
        this.addRenderableWidget(nextBtn);
    }

    private void initListTab(Player player, @Nullable PlayerRpgData rpgData, @Nullable PlayerQuestData questData) {
        boolean isRegistered = rpgData != null && rpgData.isGuildRegistered();
        AdventurerRank rank = isRegistered ? rpgData.getRank() : AdventurerRank.F;
        List<Quest> quests = collectListQuests(rpgData, questData, isRegistered, rank);
        int totalPages = Math.max(1, (int) Math.ceil(quests.size() / (double) PAGE_SIZE));
        currentPage = Math.max(0, Math.min(currentPage, totalPages - 1));

        int startIdx = currentPage * PAGE_SIZE;
        int endIdx = Math.min(quests.size(), startIdx + PAGE_SIZE);
        int itemY = topPos + 64;
        for (int i = startIdx; i < endIdx; i++) {
            addCardButtons(player, quests.get(i), rpgData, questData, rank, itemY);
            itemY += 37;
        }
        addPager(topPos + GUI_HEIGHT - 24, currentPage > 0, currentPage < totalPages - 1,
                () -> currentPage--, () -> currentPage++);
    }

    private void addCardButtons(Player player, Quest quest, @Nullable PlayerRpgData rpgData,
                                @Nullable PlayerQuestData questData, AdventurerRank rank, int itemY) {
        String qId = quest.id();
        FactionType faction = quest.faction() != null ? quest.faction() : FactionType.ADVENTURERS_GUILD;
        boolean active = isActive(quest, rpgData, questData);
        boolean claimed = !quest.repeatable() && isClaimed(quest, rpgData, questData);
        if (claimed) return;
        boolean done = resolveProgress(player, quest, rpgData, questData) >= quest.targetCount();
        boolean here = canInteractHere(faction);
        Component npc = npcName(faction);
        int btnX = leftPos + GUI_WIDTH - 80;
        int btnY = itemY + 8;

        if (active) {
            boolean pinned = questData != null && questData.isPinned(qId);
            this.addRenderableWidget(Button.builder(Component.literal(pinned ? "§6★" : "§7☆"),
                            b -> PacketDistributor.sendToServer(new QuestActionPayload(qId, QuestActionPayload.ACTION_TOGGLE_PIN)))
                    .bounds(btnX - 21, btnY, 17, 17)
                    .tooltip(Tooltip.create(Component.translatable(pinned
                            ? "tenseicraft.gui.quests.unpin_tooltip" : "tenseicraft.gui.quests.pin_tooltip")))
                    .build());
            if (!done) return;
            if (here) {
                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.gui.quests.deliver_btn"), b -> {
                    PacketDistributor.sendToServer(new QuestActionPayload(qId, QuestActionPayload.ACTION_CLAIM));
                    b.active = false;
                }).bounds(btnX, btnY, 68, 17)
                        .tooltip(Tooltip.create(Component.translatable("tenseicraft.gui.quests.deliver_tooltip", npc)))
                        .build());
            } else {
                addDisabled(Component.literal("§8🔒 ").append(npc),
                        Component.translatable("tenseicraft.gui.quests.turnin_locked_tooltip", npc, npc), btnX, btnY);
            }
            return;
        }

        if (selectedTab == TAB_PATH) return; // los pasos del Camino se cumplen solos
        if (rank.getIndex() < quest.requiredRank().getIndex()) {
            addDisabled(Component.translatable("tenseicraft.gui.quests.rank_locked_btn", quest.requiredRank().getName()),
                    Component.translatable("tenseicraft.gui.quests.rank_locked_tooltip", quest.requiredRank().getName()), btnX, btnY);
        } else if (here) {
            this.addRenderableWidget(Button.builder(Component.literal("§e").append(Component.translatable("tenseicraft.gui.quests_start")), b -> {
                PacketDistributor.sendToServer(new QuestActionPayload(qId, QuestActionPayload.ACTION_ACCEPT));
                b.active = false;
            }).bounds(btnX, btnY, 68, 17)
                    .tooltip(Tooltip.create(Component.translatable("tenseicraft.gui.quests.accept_tooltip", faction.getDisplayNameComponent())))
                    .build());
        } else {
            addDisabled(Component.literal("§8🔒 ").append(npc),
                    Component.translatable("tenseicraft.gui.quests.accept_locked_tooltip", npc, npc), btnX, btnY);
        }
    }

    private void addDisabled(Component label, Component tooltip, int x, int y) {
        Button btn = Button.builder(label, b -> {}).bounds(x, y, 68, 17).tooltip(Tooltip.create(tooltip)).build();
        btn.active = false;
        this.addRenderableWidget(btn);
    }

    /**
     * Secundarias: el tablón del NPC con el que hablas (si tiene) y todas tus misiones aceptadas que no son de
     * trama. Camino: los pasos visibles del Camino del Aventurero.
     */
    private List<Quest> collectListQuests(@Nullable PlayerRpgData rpgData, @Nullable PlayerQuestData questData,
                                          boolean isRegistered, AdventurerRank rank) {
        if (selectedTab == TAB_PATH) {
            return AdventurerPath.visibleQuests(questData, rank);
        }
        List<Quest> result = new ArrayList<>();
        // Los contratos de la Corte aceptados deben existir en el registro del cliente aunque no estés con el Mago
        com.pablo.tenseicraft.quests.CourtContractManager.getHourlyCourtQuests(questData,
                rpgData != null ? rpgData.getRank() : AdventurerRank.F);
        String npc = npcType();
        if ("guild_master".equals(npc) && isRegistered) {
            result.addAll(GuildContractManager.getBoardOffer(questData, rank));
        } else {
            GuildContractManager.getHourlyGuildQuests(questData, rank);
        }
        if ("alice".equals(npc)) {
            result.addAll(QuestRegistry.getQuestsForFaction(FactionType.SPIRITUAL_REAPERS));
        } else if ("elder_wizard".equals(npc)) {
            // Tablón de la Corte: lote rotativo de 5 contratos (la trama de la Corte se lleva aparte)
            result.addAll(com.pablo.tenseicraft.quests.CourtContractManager.getBoardOffer(questData,
                    rpgData != null ? rpgData.getRank() : AdventurerRank.F));
        }
        result.removeIf(QuestLine::isStoryline);
        if (questData != null) {
            for (String activeId : questData.getActiveQuests().keySet()) {
                Quest q = QuestRegistry.getQuest(activeId);
                if (q == null || QuestLine.isStoryline(q) || AdventurerPath.isPathQuest(q.id()) || result.contains(q)) continue;
                result.add(q);
            }
        }
        return result;
    }

    private int computeQuestSyncHash(@Nullable PlayerQuestData questData) {
        if (questData == null) return 0;
        int progSum = 0;
        for (int v : questData.getActiveQuests().values()) {
            progSum = progSum * 31 + v;
        }
        return questData.getActiveQuests().size() * 97
                + questData.getClaimedQuests().size() * 31
                + progSum
                + questData.getPinnedQuestId().hashCode() * 13;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.minecraft != null && this.minecraft.player != null) {
            int hash = computeQuestSyncHash(this.minecraft.player.getData(ModAttachments.PLAYER_QUEST_DATA));
            if (hash != this.lastQuestSyncHash) {
                this.lastQuestSyncHash = hash;
                this.selectedChapter = -1;
                this.rebuildWidgets();
            }
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (ModKeyMappings.OPEN_QUESTS_KEY.get().matches(keyCode, scanCode)
                || (this.minecraft != null && this.minecraft.options.keyInventory.matches(keyCode, scanCode))) {
            this.onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // =========================================================================
    // Render
    // =========================================================================

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, 0xB8080A12);
        RpgUiHelper.drawPanelFrame(g, leftPos, topPos, GUI_WIDTH, GUI_HEIGHT);

        Player player = Minecraft.getInstance().player;
        if (player == null) return;
        PlayerRpgData rpgData = player.getData(ModAttachments.PLAYER_RPG_DATA);
        boolean isRegistered = rpgData != null && rpgData.isGuildRegistered();
        AdventurerRank rank = (rpgData != null) ? rpgData.getRank() : AdventurerRank.F;
        PlayerQuestData questData = player.getData(ModAttachments.PLAYER_QUEST_DATA);

        g.drawString(this.font, subHeader(questData, rank), leftPos + 10, topPos + 30, 0xFFFFAA00, true);
        Component rankBadge = isRegistered ? rank.getBadge()
                : Component.translatable("tenseicraft.gui.quests.unregistered_badge").withStyle(ChatFormatting.DARK_GRAY);
        g.drawString(this.font, rankBadge, leftPos + GUI_WIDTH - 10 - this.font.width(rankBadge), topPos + 30, 0xFFFFFFFF, false);

        List<Component> tooltip;
        if (selectedTab == TAB_MAIN) {
            renderMainTab(g, player, rpgData, questData, rank);
            tooltip = null;
        } else {
            tooltip = renderListTab(g, player, rpgData, questData, isRegistered, rank, mouseX, mouseY);
        }

        super.render(g, mouseX, mouseY, partialTick);
        if (tooltip != null) {
            g.renderComponentTooltip(this.font, tooltip, mouseX, mouseY);
        }
    }

    private Component subHeader(@Nullable PlayerQuestData questData, AdventurerRank rank) {
        String npc = npcType();
        if (selectedTab == TAB_MAIN) return Component.translatable("tenseicraft.gui.quests.subheader.main");
        if (selectedTab == TAB_PATH) {
            AdventurerRank chapter = AdventurerPath.currentChapter(questData, rank);
            int[] prog = AdventurerPath.chapterProgress(questData, chapter);
            return Component.translatable("tenseicraft.gui.quests.subheader.path",
                    Component.translatable("tenseicraft.path.chapter." + chapter.getIndex()), prog[0], prog[1]);
        }
        if ("alice".equals(npc)) return Component.translatable("tenseicraft.gui.quests.subheader.alice");
        if ("elder_wizard".equals(npc)) return Component.translatable("tenseicraft.gui.quests.subheader.wizard");
        if ("guild_master".equals(npc) && questData != null) {
            long remSec = questData.getGuildBoardRemainingMs(System.currentTimeMillis()) / 1000L;
            return Component.translatable("tenseicraft.gui.quests.subheader.guild_timed",
                    String.format(Locale.ROOT, "%02d:%02d", remSec / 60L, remSec % 60L));
        }
        return Component.translatable("tenseicraft.gui.quests.subheader.secondary");
    }

    private void renderMainTab(GuiGraphics g, Player player, @Nullable PlayerRpgData rpgData,
                               @Nullable PlayerQuestData questData, AdventurerRank rank) {
        int boxX = leftPos + 10;
        int boxY = topPos + CARD_Y;
        int boxW = GUI_WIDTH - 20;
        g.fill(boxX, boxY, boxX + boxW, boxY + CARD_H, 0x77161226);
        int center = leftPos + GUI_WIDTH / 2;

        if (!lineStarted(selectedLine, rpgData, questData)) {
            g.renderOutline(boxX, boxY, boxW, CARD_H, 0xFF3E445C);
            g.drawCenteredString(this.font, Component.translatable(selectedLine.nameKey())
                    .withStyle(s -> s.withColor(selectedLine.getColor()).withBold(true)), center, boxY + 30, 0xFFFFFFFF);
            List<FormattedCharSequence> hint = this.font.split(Component.translatable(selectedLine.lockedHintKey())
                    .withStyle(ChatFormatting.GRAY), boxW - 30);
            int y = boxY + 46;
            for (FormattedCharSequence line : hint) {
                g.drawCenteredString(this.font, line, center, y, 0xFFAAAAAA);
                y += 10;
            }
            drawFooter(g, Component.translatable("tenseicraft.gui.quests.line_hint"));
            return;
        }

        List<Quest> chapters = selectedLine.visibleChapters(questData);
        if (chapters.isEmpty()) {
            g.renderOutline(boxX, boxY, boxW, CARD_H, 0xFF3E445C);
            g.drawCenteredString(this.font, Component.translatable("tenseicraft.gui.quests.empty_main"), center, boxY + 46, 0xFFAAAAAA);
            return;
        }
        int idx = Math.max(0, Math.min(chapters.size() - 1, selectedChapter));
        Quest q = chapters.get(idx);
        boolean claimed = isClaimed(q, rpgData, questData);
        boolean active = isActive(q, rpgData, questData);
        g.renderOutline(boxX, boxY, boxW, CARD_H, claimed ? 0xFF55FF55 : (active ? (0xFF000000 | selectedLine.getColor()) : 0xFF3E445C));

        if (!claimed && !active) {
            g.drawCenteredString(this.font, Component.translatable("tenseicraft.gui.quests.chapter_locked"), center, boxY + 38, 0xFF888888);
            g.drawCenteredString(this.font, Component.translatable("tenseicraft.gui.quests.chapter_locked_sub"), center, boxY + 52, 0xFF777777);
        } else {
            Component status = Component.translatable(claimed
                    ? "tenseicraft.gui.quests.status_completed" : "tenseicraft.gui.quests.status_in_progress");
            int statusW = this.font.width(status);
            g.drawString(this.font, status, boxX + boxW - 8 - statusW, boxY + 6, 0xFFFFFFFF, false);
            String title = RpgUiHelper.clip(this.font, q.getTitle().getString(), boxW - statusW - 22);
            g.drawString(this.font, Component.literal(title).withStyle(s -> s.withColor(selectedLine.getColor()).withBold(true)),
                    boxX + 8, boxY + 6, 0xFFFFFFFF, false);
            g.hLine(boxX + 6, boxX + boxW - 6, boxY + 17, 0xFF393F56);

            List<FormattedCharSequence> desc = this.font.split(q.getDescription().copy().withStyle(ChatFormatting.GRAY), boxW - 16);
            int lineY = boxY + 21;
            for (int l = 0; l < desc.size() && lineY <= boxY + 48; l++) {
                g.drawString(this.font, desc.get(l), boxX + 8, lineY, 0xFFCCCCCC, false);
                lineY += 9;
            }
            g.hLine(boxX + 6, boxX + boxW - 6, boxY + 60, 0xFF2D334A);

            int progress = resolveProgress(player, q, rpgData, questData);
            String objective = q.isMain() && q.objectiveKey() != null
                    ? Component.translatable("tenseicraft.gui.quests.objective_line", q.getObjective()).getString()
                    : Component.translatable("tenseicraft.gui.quests.progress_line",
                    Math.min(progress, q.targetCount()), q.targetCount()).getString();
            g.drawString(this.font, RpgUiHelper.clip(this.font, objective, boxW - 16), boxX + 8, boxY + 65, 0xFFFFFFFF, false);
            if (!claimed && !q.isMain()) {
                drawProgressBar(g, boxX + 8, boxY + 76, boxW - 16, progress, q.targetCount());
            }
            g.drawString(this.font, RpgUiHelper.clip(this.font, rewardLine(q, rpgData, rank), boxW - 16),
                    boxX + 8, boxY + 86, 0xFFAAAAAA, false);
        }

        int totalPages = Math.max(1, (int) Math.ceil(chapters.size() / (double) CHAPTERS_PER_PAGE));
        g.drawCenteredString(this.font, Component.translatable("tenseicraft.gui.page_label", chapterPage + 1, totalPages),
                leftPos + 63, topPos + GUI_HEIGHT - 19, 0xFFFFFFFF);

        Component hint;
        if (active && !claimed && !q.isMain()
                && resolveProgress(player, q, rpgData, questData) >= q.targetCount()) {
            hint = Component.translatable("tenseicraft.gui.quests.turnin_hint", npcName(q.faction()));
        } else if (selectedLine == QuestLine.STORY) {
            boolean anyActive = chapters.stream().anyMatch(c -> isActive(c, rpgData, questData) && !isClaimed(c, rpgData, questData));
            hint = Component.translatable(!anyActive && questData != null && questData.isQuestClaimed("main_03_first_blood")
                    && !questData.isQuestClaimed("main_04_ascend_e")
                    ? "tenseicraft.gui.quests.main_hint_sleep" : "tenseicraft.gui.quests.main_hint_auto");
        } else {
            hint = Component.translatable("tenseicraft.gui.quests.line_hint");
        }
        drawFooter(g, hint);
    }

    /** Pista inferior; si el hueco lo ocupa un botón, se desplaza a su derecha. */
    private void drawFooter(GuiGraphics g, Component hint) {
        int x = leftPos + (mainActionShown ? 230 : 122);
        int maxW = (this.parentScreen != null ? leftPos + GUI_WIDTH - 84 : leftPos + GUI_WIDTH - 10) - x;
        if (maxW < 30) return;
        g.drawString(this.font, RpgUiHelper.clip(this.font, hint.getString(), maxW), x, topPos + GUI_HEIGHT - 19, 0xFFAAAAAA, false);
    }

    private void drawProgressBar(GuiGraphics g, int x, int y, int w, int progress, int target) {
        float pct = Math.min(1.0f, (float) progress / Math.max(1, target));
        g.fill(x, y, x + w, y + 5, 0xFF222530);
        int fill = (int) (w * pct);
        if (fill > 0) {
            g.fill(x, y, x + fill, y + 5, pct >= 1.0f ? 0xFF55FF55 : (0xFF000000 | selectedLine.getColor()));
        }
        g.renderOutline(x, y, w, 5, 0xFF555555);
    }

    private String rewardLine(Quest q, @Nullable PlayerRpgData rpgData, AdventurerRank rank) {
        if (q.isMain()) {
            boolean blessed = rpgData != null && rpgData.hasDivineBlessingUnlocked();
            int curLvl = (rpgData != null) ? rpgData.getRpgLevel() : 1;
            int vanillaXp = QuestRegistry.computeMainQuestVanillaXp(rank);
            int rpgXp = QuestRegistry.computeMainQuestRpgXp(rank, curLvl);
            return blessed
                    ? Component.translatable("tenseicraft.gui.quests.reward_blessed", rpgXp, rank.getName(), vanillaXp).getString()
                    : Component.translatable("tenseicraft.gui.quests.reward_unblessed", vanillaXp).getString();
        }
        String standing = (q.rewardFactionStanding() > 0 && q.faction() != null)
                ? Component.translatable("tenseicraft.gui.quests.tt_faction_standing", q.rewardFactionStanding(),
                q.faction().getDisplayNameComponent()).getString()
                : "";
        ItemStack item = q.createRewardItemStack();
        String itemNote = item.isEmpty() ? "" : " §8| §b" + item.getCount() + "x " + item.getHoverName().getString();
        return Component.translatable("tenseicraft.gui.quests.tt_reward", q.rewardXp(), standing, itemNote).getString();
    }

    @Nullable
    private List<Component> renderListTab(GuiGraphics g, Player player, @Nullable PlayerRpgData rpgData,
                                          @Nullable PlayerQuestData questData, boolean isRegistered, AdventurerRank rank,
                                          int mouseX, int mouseY) {
        List<Quest> quests = collectListQuests(rpgData, questData, isRegistered, rank);
        int totalPages = Math.max(1, (int) Math.ceil(quests.size() / (double) PAGE_SIZE));
        currentPage = Math.max(0, Math.min(currentPage, totalPages - 1));
        String npc = npcType();
        List<Component> hovered = null;

        if (quests.isEmpty()) {
            boolean board = "guild_master".equals(npc) || "alice".equals(npc) || "elder_wizard".equals(npc);
            Component empty = selectedTab == TAB_PATH
                    ? Component.translatable("tenseicraft.gui.quests.empty_path")
                    : Component.translatable(board ? "tenseicraft.gui.quests.empty_category" : "tenseicraft.gui.quests.empty_accepted");
            g.drawCenteredString(this.font, empty, leftPos + GUI_WIDTH / 2, topPos + 115, 0xFFAAAAAA);
        } else {
            int startIdx = currentPage * PAGE_SIZE;
            int endIdx = Math.min(quests.size(), startIdx + PAGE_SIZE);
            int itemY = topPos + 64;
            int cardW = GUI_WIDTH - 20;
            int cardH = 34;
            for (int i = startIdx; i < endIdx; i++) {
                Quest quest = quests.get(i);
                boolean active = isActive(quest, rpgData, questData);
                boolean claimed = isClaimed(quest, rpgData, questData) && !quest.repeatable();
                int progress = resolveProgress(player, quest, rpgData, questData);
                boolean done = progress >= quest.targetCount();
                int cardX = leftPos + 10;
                boolean pinned = questData != null && questData.isPinned(quest.id());
                boolean hover = mouseX >= cardX && mouseX <= cardX + cardW - ((active && !claimed) ? 95 : 74)
                        && mouseY >= itemY && mouseY <= itemY + cardH;

                int bg = claimed ? 0x26FFFFFF : (done && active ? 0x33165026 : (hover ? 0xAA172034 : 0x66101524));
                int outline = done && active ? 0xFF55FF55 : ((pinned || hover) ? 0xFFE5A93C : 0xFF3E445C);
                g.fill(cardX, itemY, cardX + cardW, itemY + cardH, bg);
                g.renderOutline(cardX, itemY, cardW, cardH, outline);

                String title = factionTag(quest) + "§f" + quest.getTitle().getString() + " §7(" + shortReward(quest) + "§7)";
                int maxTitleW = (active && !claimed) ? (cardW - 104) : (cardW - 82);
                g.drawString(this.font, RpgUiHelper.clip(this.font, title, maxTitleW), cardX + 6, itemY + 5, 0xFFFFFFFF, false);

                if (claimed) {
                    g.drawString(this.font, Component.translatable("tenseicraft.gui.quests.claimed_status"), cardX + 6, itemY + 19, 0xFF88FF88, false);
                } else if (active) {
                    int barX = cardX + 6;
                    int barY = itemY + 20;
                    float pct = Math.min(1.0f, (float) progress / Math.max(1, quest.targetCount()));
                    g.fill(barX, barY, barX + 140, barY + 6, 0xFF222530);
                    int fill = (int) (140 * pct);
                    if (fill > 0) g.fill(barX, barY, barX + fill, barY + 6, done ? 0xFF55FF55 : 0xFF33AAFF);
                    g.renderOutline(barX, barY, 140, 6, 0xFF555555);
                    Component label = (quest.type() == QuestType.COLLECT_ITEMS)
                            ? Component.translatable("tenseicraft.gui.quests.inv_progress", progress, quest.targetCount())
                            : Component.literal("§e" + progress + "/" + quest.targetCount());
                    g.drawString(this.font, label, barX + 148, barY - 1, 0xFFFFFFFF, false);
                } else {
                    g.drawString(this.font, RpgUiHelper.clip(this.font, quest.getDescription().getString(), cardW - 82),
                            cardX + 6, itemY + 19, 0xFFAAAAAA, false);
                }

                if (hover) {
                    List<Component> tip = new ArrayList<>();
                    tip.add(quest.getTitle().copy().withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
                    for (FormattedCharSequence seq : this.font.split(quest.getDescription().copy().withStyle(ChatFormatting.GRAY), 210)) {
                        tip.add(toComponent(seq));
                    }
                    ItemStack item = quest.createRewardItemStack();
                    String itemNote = item.isEmpty() ? "" : " §8| §b" + item.getCount() + "x " + item.getHoverName().getString();
                    String standing = (quest.rewardFactionStanding() > 0 && quest.faction() != null)
                            ? Component.translatable("tenseicraft.gui.quests.tt_faction_standing", quest.rewardFactionStanding(),
                            quest.faction().getDisplayNameComponent()).getString()
                            : (quest.rewardReputation() > 0
                            ? Component.translatable("tenseicraft.gui.quests.tt_rep", quest.rewardReputation()).getString() : "");
                    tip.add(Component.translatable("tenseicraft.gui.quests.tt_reward", quest.rewardXp(), standing, itemNote));
                    hovered = tip;
                }
                itemY += 37;
            }
        }

        g.drawCenteredString(this.font, Component.translatable("tenseicraft.gui.page_label", currentPage + 1, totalPages),
                leftPos + 63, topPos + GUI_HEIGHT - 19, 0xFFFFFFFF);
        String hintKey;
        if (selectedTab == TAB_PATH) hintKey = "tenseicraft.gui.quests.hint.path";
        else if ("guild_master".equals(npc)) hintKey = "tenseicraft.gui.quests.hint.guild_master";
        else if ("alice".equals(npc)) hintKey = "tenseicraft.gui.quests.hint.alice";
        else if ("elder_wizard".equals(npc)) hintKey = "tenseicraft.gui.quests.hint.wizard";
        else hintKey = "tenseicraft.gui.quests.hint.secondary_readonly";
        drawFooter(g, Component.translatable(hintKey));
        return hovered;
    }

    private static String factionTag(Quest quest) {
        FactionType f = quest.faction() != null ? quest.faction() : FactionType.ADVENTURERS_GUILD;
        String color = switch (f) {
            case SPIRITUAL_REAPERS -> "§b";
            case COURT_MAGES -> "§6";
            case HERALDS_OF_GODS -> "§d";
            case ADVENTURERS_GUILD -> "§e";
        };
        String key = switch (f) {
            case SPIRITUAL_REAPERS -> "tenseicraft.faction.reapers.short";
            case COURT_MAGES -> "tenseicraft.faction.court.short";
            case HERALDS_OF_GODS -> "tenseicraft.faction.heralds.short";
            case ADVENTURERS_GUILD -> "tenseicraft.faction.guild.short";
        };
        return "§8[" + color + Component.translatable(key).getString() + "§8] ";
    }

    private static String shortReward(Quest quest) {
        String rep = quest.rewardFactionStanding() > 0 && quest.faction() != null
                ? " §b+" + quest.rewardFactionStanding()
                : (quest.rewardReputation() > 0 ? " §6+" + quest.rewardReputation() + " Rep" : "");
        return "§e+" + quest.rewardXp() + " XP" + rep;
    }

    private static Component toComponent(FormattedCharSequence seq) {
        StringBuilder sb = new StringBuilder();
        seq.accept((idx, style, codePoint) -> {
            sb.appendCodePoint(codePoint);
            return true;
        });
        return Component.literal(sb.toString()).withStyle(ChatFormatting.GRAY);
    }
}
