package com.pablo.tenseicraft.client.gui;

import com.pablo.tenseicraft.client.ModKeyMappings;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.FactionType;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.network.QuestActionPayload;
import com.pablo.tenseicraft.quests.GuildContractManager;
import com.pablo.tenseicraft.quests.PlayerQuestData;
import com.pablo.tenseicraft.quests.Quest;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class RpgQuestsScreen extends Screen {

    private final Screen parentScreen;
    private static final int GUI_WIDTH = 360;
    private static final int GUI_HEIGHT = 238;
    private static final int PAGE_SIZE = 4;
    private static final int MAIN_PILLS_PER_PAGE = 3;

    private int leftPos;
    private int topPos;
    private int selectedTab; // 0 = Historia, 1 = Gremio, 2 = Facciones
    private int currentPage = 0;
    private int selectedMainIndex = -1;
    private int mainSelectorPage = 0;
    private int lastQuestSyncHash = -1;

    public RpgQuestsScreen(Screen parentScreen) {
        super(Component.translatable("tenseicraft.gui.quests_title"));
        this.parentScreen = parentScreen;
        String npcType = (parentScreen instanceof NpcDialogueScreen ds) ? ds.getNpcType() : "";
        if ("guild_master".equals(npcType)) {
            this.selectedTab = 1;
        } else if ("alice".equals(npcType) || "elder_wizard".equals(npcType)) {
            this.selectedTab = 2;
        } else {
            this.selectedTab = 0;
        }
    }

    @Override
    protected void init() {
        super.init();
        this.leftPos = (this.width - GUI_WIDTH) / 2;
        this.topPos = (this.height - GUI_HEIGHT) / 2;

        // 1. Barra superior unificada
        RpgUiHelper.addNavigationBar(this, this::addRenderableWidget, leftPos, topPos, GUI_WIDTH, RpgUiHelper.NavTab.QUESTS);

        Player player = Minecraft.getInstance().player;
        if (player == null) return;

        PlayerRpgData rpgData = player.getData(ModAttachments.PLAYER_RPG_DATA);
        boolean isRegistered = rpgData != null && rpgData.isGuildRegistered();
        AdventurerRank rank = isRegistered ? rpgData.getRank() : AdventurerRank.F;
        PlayerQuestData questData = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        this.lastQuestSyncHash = computeQuestSyncHash(questData);

        // 2. Tres sub-pestañas limpias del tablón (sin diarias): Historia | Gremio (1h) | Facciones
        int tabY = topPos + 42;
        int tabW = 82;
        int tabGap = 4;

        Component tab0Text = Component.literal(selectedTab == 0 ? "§d§l" : "§7").append(Component.translatable("tenseicraft.gui.quests.tab.story"));
        this.addRenderableWidget(Button.builder(tab0Text, b -> {
            selectedTab = 0;
            selectedMainIndex = -1;
            this.rebuildWidgets();
        }).bounds(leftPos + 10, tabY, tabW, 17)
        .tooltip(Tooltip.create(Component.translatable("tenseicraft.gui.quests.tab.story_tooltip")))
        .build());

        Component tab1Text = Component.literal(selectedTab == 1 ? "§e§l" : "§7").append(Component.translatable("tenseicraft.gui.quests.tab.guild"));
        this.addRenderableWidget(Button.builder(tab1Text, b -> {
            selectedTab = 1;
            currentPage = 0;
            this.rebuildWidgets();
        }).bounds(leftPos + 10 + (tabW + tabGap), tabY, tabW, 17)
        .tooltip(Tooltip.create(Component.translatable("tenseicraft.gui.quests.tab.guild_tooltip")))
        .build());

        Component tab2Text = Component.literal(selectedTab == 2 ? "§b§l" : "§7").append(Component.translatable("tenseicraft.gui.quests.tab.factions"));
        this.addRenderableWidget(Button.builder(tab2Text, b -> {
            selectedTab = 2;
            currentPage = 0;
            this.rebuildWidgets();
        }).bounds(leftPos + 10 + (tabW + tabGap) * 2, tabY, tabW, 17)
        .tooltip(Tooltip.create(Component.translatable("tenseicraft.gui.quests.tab.factions_tooltip")))
        .build());

        Component tab3Text = Component.literal(selectedTab == 3 ? "§a§l" : "§7").append(Component.translatable("tenseicraft.gui.quests.tab.path"));
        this.addRenderableWidget(Button.builder(tab3Text, b -> {
            selectedTab = 3;
            currentPage = 0;
            this.rebuildWidgets();
        }).bounds(leftPos + 10 + (tabW + tabGap) * 3, tabY, tabW, 17)
        .tooltip(Tooltip.create(Component.translatable("tenseicraft.gui.quests.tab.path_tooltip")))
        .build());

        if (selectedTab == 0) {
            initMainStoryTab(questData);
            return;
        }

        // 3. Misiones filtradas y paginadas (Diarias / Gremio / Facciones)
        List<Quest> displayQuests = collectDisplayQuests(player, rpgData, questData, isRegistered, rank);
        int totalPages = Math.max(1, (int) Math.ceil(displayQuests.size() / (double) PAGE_SIZE));
        currentPage = Math.max(0, Math.min(currentPage, totalPages - 1));

        int startIdx = currentPage * PAGE_SIZE;
        int endIdx = Math.min(displayQuests.size(), startIdx + PAGE_SIZE);
        String parentNpcType = (this.parentScreen instanceof NpcDialogueScreen ds) ? ds.getNpcType() : "";
        boolean isAtGuildMaster = "guild_master".equals(parentNpcType);
        boolean isAtAlice = "alice".equals(parentNpcType);
        boolean isAtWizard = "elder_wizard".equals(parentNpcType);

        int itemY = topPos + 64;
        for (int i = startIdx; i < endIdx; i++) {
            Quest quest = displayQuests.get(i);
            String qId = quest.id();
            FactionType qFaction = quest.faction() != null ? quest.faction() : FactionType.ADVENTURERS_GUILD;
            boolean isLegacyAliceQuest = "alice_spiritual_trial".equals(qId) || "alice_cultist_hunt".equals(qId);
            boolean isActive = (questData != null && questData.isQuestActive(qId))
                    || ("alice_spiritual_trial".equals(qId) && rpgData != null && rpgData.isAliceQuestActive());
            boolean isClaimed = !quest.repeatable() && ((questData != null && questData.isQuestClaimed(qId))
                    || ("alice_spiritual_trial".equals(qId) && rpgData != null && rpgData.hasReceivedSpiritualSword()));

            int currentProgress = resolveProgress(player, quest, rpgData, questData);
            boolean isDone = currentProgress >= quest.targetCount();
            boolean meetsRank = rank.getIndex() >= quest.requiredRank().getIndex();
            boolean canInteractHere = switch (qFaction) {
                case SPIRITUAL_REAPERS -> isAtAlice;
                case COURT_MAGES -> isAtWizard;
                default -> isAtGuildMaster;
            };
            Component npcLockName = switch (qFaction) {
                case SPIRITUAL_REAPERS -> Component.literal("Alice");
                case COURT_MAGES -> Component.translatable("tenseicraft.gui.quests.npc_wizard");
                default -> Component.translatable("tenseicraft.gui.quests.npc_guild");
            };

            int btnX = leftPos + GUI_WIDTH - 80;
            int btnY = itemY + 8;

            if (!isClaimed) {
                if (isActive) {
                    boolean isPinned = questData != null && questData.isPinned(qId);
                    this.addRenderableWidget(Button.builder(Component.literal(isPinned ? "§6★" : "§7☆"), b -> {
                        PacketDistributor.sendToServer(new QuestActionPayload(qId, QuestActionPayload.ACTION_TOGGLE_PIN));
                    }).bounds(btnX - 21, btnY, 17, 17)
                    .tooltip(Tooltip.create(Component.translatable(isPinned
                            ? "tenseicraft.gui.quests.unpin_tooltip"
                            : "tenseicraft.gui.quests.pin_tooltip")))
                    .build());

                    if (isDone) {
                        if (isLegacyAliceQuest) {
                            this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.gui.quests.talk_btn"), b -> {
                                if (this.minecraft != null && this.minecraft.player != null) {
                                    this.minecraft.player.displayClientMessage(
                                            Component.translatable("tenseicraft.gui.quests.alice_turnin_chat"),
                                            false);
                                }
                            }).bounds(btnX, btnY, 68, 17)
                            .tooltip(Tooltip.create(Component.translatable("tenseicraft.gui.quests.alice_village_tooltip")))
                            .build());
                        } else if (canInteractHere) {
                            this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.gui.quests.deliver_btn"), b -> {
                                PacketDistributor.sendToServer(new QuestActionPayload(qId, QuestActionPayload.ACTION_CLAIM));
                                b.active = false;
                            }).bounds(btnX, btnY, 68, 17)
                            .tooltip(Tooltip.create(Component.translatable("tenseicraft.gui.quests.deliver_tooltip", npcLockName)))
                            .build());
                        } else {
                            Button disabledBtn = Button.builder(Component.literal("§8🔒 ").append(npcLockName), b -> {})
                                    .bounds(btnX, btnY, 68, 17)
                                    .tooltip(Tooltip.create(Component.translatable("tenseicraft.gui.quests.turnin_locked_tooltip", npcLockName, npcLockName)))
                                    .build();
                            disabledBtn.active = false;
                            this.addRenderableWidget(disabledBtn);
                        }
                    }
                } else {
                    if (isLegacyAliceQuest) {
                        this.addRenderableWidget(Button.builder(Component.literal("§d✦ Alice"), b -> {
                            if (this.minecraft != null && this.minecraft.player != null) {
                                this.minecraft.player.displayClientMessage(
                                        Component.translatable("tenseicraft.gui.quests.alice_accept_chat"),
                                        false);
                            }
                        }).bounds(btnX, btnY, 68, 17)
                        .tooltip(Tooltip.create(Component.translatable("tenseicraft.gui.quests.alice_start_tooltip")))
                        .build());
                    } else if (!meetsRank) {
                        Button rankLockedBtn = Button.builder(Component.translatable("tenseicraft.gui.quests.rank_locked_btn", quest.requiredRank().getName()), b -> {})
                                .bounds(btnX, btnY, 68, 17)
                                .tooltip(Tooltip.create(Component.translatable("tenseicraft.gui.quests.rank_locked_tooltip", quest.requiredRank().getName())))
                                .build();
                        rankLockedBtn.active = false;
                        this.addRenderableWidget(rankLockedBtn);
                    } else if (canInteractHere) {
                        this.addRenderableWidget(Button.builder(Component.literal("§e").append(Component.translatable("tenseicraft.gui.quests_start")), b -> {
                            PacketDistributor.sendToServer(new QuestActionPayload(qId, QuestActionPayload.ACTION_ACCEPT));
                            b.active = false;
                        }).bounds(btnX, btnY, 68, 17)
                        .tooltip(Tooltip.create(Component.translatable("tenseicraft.gui.quests.accept_tooltip", qFaction.getDisplayNameComponent())))
                        .build());
                    } else {
                        Button disabledBtn = Button.builder(Component.literal("§8🔒 ").append(npcLockName), b -> {})
                                .bounds(btnX, btnY, 68, 17)
                                .tooltip(Tooltip.create(Component.translatable("tenseicraft.gui.quests.accept_locked_tooltip", npcLockName, npcLockName)))
                                .build();
                        disabledBtn.active = false;
                        this.addRenderableWidget(disabledBtn);
                    }
                }
            }

            itemY += 37;
        }

        // 4. Controles de paginación inferiores
        int bottomY = topPos + GUI_HEIGHT - 24;
        Button prevBtn = Button.builder(Component.literal("§e◀"), b -> {
            if (currentPage > 0) {
                currentPage--;
                this.rebuildWidgets();
            }
        }).bounds(leftPos + 10, bottomY, 24, 17).build();
        prevBtn.active = currentPage > 0;
        this.addRenderableWidget(prevBtn);

        Button nextBtn = Button.builder(Component.literal("§e▶"), b -> {
            if (currentPage < totalPages - 1) {
                currentPage++;
                this.rebuildWidgets();
            }
        }).bounds(leftPos + 92, bottomY, 24, 17).build();
        nextBtn.active = currentPage < totalPages - 1;
        this.addRenderableWidget(nextBtn);

        if (this.parentScreen != null) {
            this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.gui.back_btn"), b -> {
                if (this.minecraft != null) {
                    this.minecraft.setScreen(this.parentScreen);
                }
            }).bounds(leftPos + GUI_WIDTH - 80, bottomY, 70, 17).build());
        }
    }

    private void initMainStoryTab(PlayerQuestData questData) {
        List<Quest> mainQuests = QuestRegistry.getMainQuests();
        int totalMain = mainQuests.size();
        if (selectedMainIndex < 0 || selectedMainIndex >= totalMain) {
            selectedMainIndex = findDefaultMainQuestIndex(mainQuests, questData);
            mainSelectorPage = selectedMainIndex / MAIN_PILLS_PER_PAGE;
        }

        int totalSelectorPages = Math.max(1, (int) Math.ceil(totalMain / (double) MAIN_PILLS_PER_PAGE));
        mainSelectorPage = Math.max(0, Math.min(mainSelectorPage, totalSelectorPages - 1));

        // Fila selectora de capítulos en la parte inferior de la tarjeta narrativa
        int selectorY = topPos + 178;
        int start = mainSelectorPage * MAIN_PILLS_PER_PAGE;
        int end = Math.min(totalMain, start + MAIN_PILLS_PER_PAGE);
        int pillW = 108;
        int pillGap = 8;

        for (int idx = start; idx < end; idx++) {
            final int chapterIdx = idx;
            Quest q = mainQuests.get(idx);
            boolean isClaimed = questData != null && questData.isQuestClaimed(q.id());
            boolean isActive = questData != null && questData.isQuestActive(q.id());
            boolean isSelected = (chapterIdx == selectedMainIndex);
            int slot = idx - start;
            int px = leftPos + 10 + slot * (pillW + pillGap);

            if (isClaimed || isActive) {
                String icon = isClaimed ? "§a✔ " : "§d★ ";
                String color = isSelected ? "§l" : "";
                Component label = Component.literal(icon + color).append(Component.translatable("tenseicraft.gui.quests.part_label", chapterIdx + 1));
                Button chBtn = Button.builder(label, b -> {
                    selectedMainIndex = chapterIdx;
                    this.rebuildWidgets();
                }).bounds(px, selectorY, pillW, 18)
                .tooltip(Tooltip.create(q.getTitle().copy().withStyle(isClaimed ? ChatFormatting.GREEN : ChatFormatting.LIGHT_PURPLE)))
                .build();
                chBtn.active = !isSelected;
                this.addRenderableWidget(chBtn);
            } else {
                Button lockedBtn = Button.builder(Component.translatable("tenseicraft.gui.quests.part_locked", chapterIdx + 1), b -> {})
                        .bounds(px, selectorY, pillW, 18)
                        .tooltip(Tooltip.create(Component.translatable("tenseicraft.gui.quests.chapter_locked_tooltip")))
                        .build();
                lockedBtn.active = false;
                this.addRenderableWidget(lockedBtn);
            }
        }

        // Navegación inferior si hay más de 3 capítulos
        int bottomY = topPos + GUI_HEIGHT - 24;
        Button prevBtn = Button.builder(Component.literal("§e◀"), b -> {
            if (mainSelectorPage > 0) {
                mainSelectorPage--;
                this.rebuildWidgets();
            }
        }).bounds(leftPos + 10, bottomY, 24, 17).build();
        prevBtn.active = mainSelectorPage > 0;
        this.addRenderableWidget(prevBtn);

        Button nextBtn = Button.builder(Component.literal("§e▶"), b -> {
            if (mainSelectorPage < totalSelectorPages - 1) {
                mainSelectorPage++;
                this.rebuildWidgets();
            }
        }).bounds(leftPos + 92, bottomY, 24, 17).build();
        nextBtn.active = mainSelectorPage < totalSelectorPages - 1;
        this.addRenderableWidget(nextBtn);

        if (!mainQuests.isEmpty() && selectedMainIndex >= 0 && selectedMainIndex < mainQuests.size()) {
            Quest selQ = mainQuests.get(selectedMainIndex);
            if (questData != null && questData.isQuestActive(selQ.id()) && !questData.isQuestClaimed(selQ.id())) {
                boolean isPinned = questData.isPinned(selQ.id());
                Component pinLabel = Component.literal(isPinned ? "§6★ " : "§7☆ ")
                        .append(Component.translatable(isPinned ? "tenseicraft.gui.quests.pinned_btn" : "tenseicraft.gui.quests.pin_btn"));
                this.addRenderableWidget(Button.builder(pinLabel, b -> {
                    PacketDistributor.sendToServer(new QuestActionPayload(selQ.id(), QuestActionPayload.ACTION_TOGGLE_PIN));
                }).bounds(leftPos + 130, bottomY, 96, 17)
                .tooltip(Tooltip.create(Component.translatable(isPinned
                        ? "tenseicraft.gui.quests.unpin_tooltip"
                        : "tenseicraft.gui.quests.pin_tooltip")))
                .build());
            }
        }

        if (this.parentScreen != null) {
            this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.gui.back_btn"), b -> {
                if (this.minecraft != null) {
                    this.minecraft.setScreen(this.parentScreen);
                }
            }).bounds(leftPos + GUI_WIDTH - 80, bottomY, 70, 17).build());
        }
    }

    private int findDefaultMainQuestIndex(List<Quest> mainQuests, PlayerQuestData questData) {
        if (mainQuests.isEmpty() || questData == null) return 0;
        for (int i = 0; i < mainQuests.size(); i++) {
            if (questData.isQuestActive(mainQuests.get(i).id())) {
                return i;
            }
        }
        int lastClaimed = 0;
        for (int i = 0; i < mainQuests.size(); i++) {
            if (questData.isQuestClaimed(mainQuests.get(i).id())) {
                lastClaimed = i;
            }
        }
        return lastClaimed;
    }

    private boolean isQuestAccepted(Quest quest, PlayerRpgData rpgData, PlayerQuestData questData) {
        if (quest == null) return false;
        String qId = quest.id();
        if (questData != null && questData.isQuestActive(qId)) {
            return true;
        }
        return "alice_spiritual_trial".equals(qId) && rpgData != null && rpgData.isAliceQuestActive();
    }

    private List<Quest> collectDisplayQuests(Player player, PlayerRpgData rpgData, PlayerQuestData questData,
                                             boolean isRegistered, AdventurerRank rank) {
        String npcType = (this.parentScreen instanceof NpcDialogueScreen ds) ? ds.getNpcType() : "";
        boolean isAtGuildMaster = "guild_master".equals(npcType);
        boolean isAtAlice = "alice".equals(npcType);
        boolean isAtWizard = "elder_wizard".equals(npcType);

        List<Quest> displayQuests = new ArrayList<>();
        if (selectedTab == 3) {
            // Camino del Aventurero: guía por capítulos (se completa sola)
            return com.pablo.tenseicraft.quests.AdventurerPath.visibleQuests(questData, rank);
        }
        if (selectedTab == 2) {
            if (isAtAlice) {
                displayQuests.addAll(QuestRegistry.getQuestsForFaction(FactionType.SPIRITUAL_REAPERS));
            } else if (isAtWizard) {
                displayQuests.addAll(QuestRegistry.getQuestsForFaction(FactionType.COURT_MAGES));
            }
            // Todo lo que las facciones tienen en curso para el jugador: misiones dadas por diálogo
            // (Alice, Mirai, Hechicero Anciano) y encargos de los Heraldos, estés donde estés
            if (rpgData != null && rpgData.isAliceQuestActive() && !rpgData.hasReceivedSpiritualSword()) {
                Quest alice = QuestRegistry.getQuest("alice_spiritual_trial");
                if (alice != null && !displayQuests.contains(alice)) displayQuests.add(alice);
            }
            if (questData != null) {
                for (String activeId : questData.getActiveQuests().keySet()) {
                    Quest q = QuestRegistry.getQuest(activeId);
                    if (q == null || q.isMain() || displayQuests.contains(q)) continue;
                    FactionType f = q.faction();
                    boolean factionQuest = f == FactionType.SPIRITUAL_REAPERS || f == FactionType.COURT_MAGES
                            || f == FactionType.HERALDS_OF_GODS;
                    if (!factionQuest) continue;
                    if (isAtAlice && f != FactionType.SPIRITUAL_REAPERS) continue;
                    if (isAtWizard && f != FactionType.COURT_MAGES) continue;
                    displayQuests.add(q);
                }
            }
        } else {
            // Pestaña 1: Misiones del Gremio (Contratos rotativos de 1h + encargos del Gremio)
            // Solo visibles en el tablón al hablar con el Maestro del Gremio; fuera de él, solo se ven las ya aceptadas
            // El tablón ofrece 5 misiones distintas elegidas del pool del rango (ver GuildContractManager.getBoardOffer)
            if (isAtGuildMaster && isRegistered) {
                displayQuests.addAll(GuildContractManager.getBoardOffer(questData, rank));
            } else {
                GuildContractManager.getHourlyGuildQuests(questData, rank);
            }
            if (questData != null) {
                for (String activeId : questData.getActiveQuests().keySet()) {
                    Quest q = QuestRegistry.getQuest(activeId);
                    if (q != null && !q.isMain()
                            && q.faction() != FactionType.SPIRITUAL_REAPERS
                            && q.faction() != FactionType.COURT_MAGES
                            && q.faction() != FactionType.HERALDS_OF_GODS
                            && !com.pablo.tenseicraft.quests.AdventurerPath.isPathQuest(q.id())
                            && !displayQuests.contains(q)) {
                        displayQuests.add(q);
                    }
                }
            }
        }
        return displayQuests;
    }

    private int resolveProgress(Player player, Quest quest, PlayerRpgData rpgData, PlayerQuestData questData) {
        if (quest.type() == QuestType.COLLECT_ITEMS && quest.requiredItem() != null) {
            return player.getInventory().countItem(quest.requiredItem());
        } else if ("alice_spiritual_trial".equals(quest.id()) && rpgData != null) {
            return rpgData.getAliceDMonstersKilled();
        }
        return (questData != null) ? questData.getProgress(quest.id()) : 0;
    }

    private int computeQuestSyncHash(PlayerQuestData questData) {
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
            PlayerQuestData questData = this.minecraft.player.getData(ModAttachments.PLAYER_QUEST_DATA);
            int hash = computeQuestSyncHash(questData);
            if (hash != this.lastQuestSyncHash) {
                this.lastQuestSyncHash = hash;
                if (selectedTab == 0) {
                    selectedMainIndex = -1;
                }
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

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        guiGraphics.fill(0, 0, this.width, this.height, 0xB8080A12);
        RpgUiHelper.drawPanelFrame(guiGraphics, leftPos, topPos, GUI_WIDTH, GUI_HEIGHT);

        Player player = Minecraft.getInstance().player;
        if (player == null) return;

        PlayerRpgData rpgData = player.getData(ModAttachments.PLAYER_RPG_DATA);
        boolean isRegistered = rpgData != null && rpgData.isGuildRegistered();
        AdventurerRank rank = (rpgData != null) ? rpgData.getRank() : AdventurerRank.F;
        PlayerQuestData questData = player.getData(ModAttachments.PLAYER_QUEST_DATA);

        // Sub-cabecera
        String parentNpc = (this.parentScreen instanceof NpcDialogueScreen ds) ? ds.getNpcType() : "";
        Component subHeader = switch (selectedTab) {
            case 0 -> Component.translatable("tenseicraft.gui.quests.subheader.story");
            case 3 -> {
                AdventurerRank chapter = com.pablo.tenseicraft.quests.AdventurerPath.currentChapter(questData, rank);
                int[] prog = com.pablo.tenseicraft.quests.AdventurerPath.chapterProgress(questData, chapter);
                yield Component.translatable("tenseicraft.gui.quests.subheader.path",
                        Component.translatable("tenseicraft.path.chapter." + chapter.getIndex()), prog[0], prog[1]);
            }
            case 2 -> {
                if ("alice".equals(parentNpc)) yield Component.translatable("tenseicraft.gui.quests.subheader.alice");
                if ("elder_wizard".equals(parentNpc)) yield Component.translatable("tenseicraft.gui.quests.subheader.wizard");
                yield Component.translatable("tenseicraft.gui.quests.subheader.factions");
            }
            default -> {
                if (questData != null) {
                    long remSec = questData.getGuildBoardRemainingMs(System.currentTimeMillis()) / 1000L;
                    long mins = remSec / 60L;
                    long secs = remSec % 60L;
                    yield Component.translatable("tenseicraft.gui.quests.subheader.guild_timed",
                            String.format(Locale.ROOT, "%02d:%02d", mins, secs));
                }
                yield Component.translatable("tenseicraft.gui.quests.subheader.guild");
            }
        };
        guiGraphics.drawString(this.font, subHeader, leftPos + 10, topPos + 30, 0xFFFFAA00, true);
        Component rankBadge = isRegistered ? rank.getBadge() : Component.translatable("tenseicraft.gui.quests.unregistered_badge").withStyle(ChatFormatting.DARK_GRAY);
        guiGraphics.drawString(this.font, rankBadge, leftPos + GUI_WIDTH - 10 - this.font.width(rankBadge), topPos + 30, 0xFFFFFFFF, false);

        if (selectedTab == 0) {
            renderMainStoryTab(guiGraphics, rpgData, questData, rank);
            super.render(guiGraphics, mouseX, mouseY, partialTick);
            return;
        }

        List<Quest> displayQuests = collectDisplayQuests(player, rpgData, questData, isRegistered, rank);
        int totalPages = Math.max(1, (int) Math.ceil(displayQuests.size() / (double) PAGE_SIZE));
        currentPage = Math.max(0, Math.min(currentPage, totalPages - 1));

        List<Component> hoveredCardTooltip = null;

        if (displayQuests.isEmpty()) {
            boolean isBoardForThisTab = (selectedTab == 1)
                    ? "guild_master".equals(parentNpc)
                    : (selectedTab == 2 && ("alice".equals(parentNpc) || "elder_wizard".equals(parentNpc)));
            Component emptyMsg = selectedTab == 3
                    ? Component.translatable("tenseicraft.gui.quests.empty_path")
                    : isBoardForThisTab
                    ? Component.translatable("tenseicraft.gui.quests.empty_category")
                    : Component.translatable("tenseicraft.gui.quests.empty_accepted");
            guiGraphics.drawCenteredString(this.font, emptyMsg, leftPos + GUI_WIDTH / 2, topPos + 115, 0xFFAAAAAA);
        } else {
            int startIdx = currentPage * PAGE_SIZE;
            int endIdx = Math.min(displayQuests.size(), startIdx + PAGE_SIZE);
            int itemY = topPos + 64;
            int cardW = GUI_WIDTH - 20;
            int cardH = 34;

            for (int i = startIdx; i < endIdx; i++) {
                Quest quest = displayQuests.get(i);
                String qId = quest.id();
                boolean isActive = (questData != null && questData.isQuestActive(qId))
                        || ("alice_spiritual_trial".equals(qId) && rpgData != null && rpgData.isAliceQuestActive());
                boolean isClaimed = (questData != null && questData.isQuestClaimed(qId))
                        || ("alice_spiritual_trial".equals(qId) && rpgData != null && rpgData.hasReceivedSpiritualSword());

                int currentProgress = resolveProgress(player, quest, rpgData, questData);
                boolean isDone = currentProgress >= quest.targetCount();

                int cardX = leftPos + 10;
                boolean isPinned = questData != null && questData.isPinned(qId);
                boolean hover = mouseX >= cardX && mouseX <= cardX + cardW - ((isActive && !isClaimed) ? 95 : 74) && mouseY >= itemY && mouseY <= itemY + cardH;

                int cardBg = isClaimed ? 0x26FFFFFF : (isDone ? 0x33165026 : (hover ? 0xAA172034 : 0x66101524));
                int outline = isDone ? 0xFF55FF55 : (isPinned ? 0xFFE5A93C : (hover ? 0xFFE5A93C : 0xFF3E445C));
                guiGraphics.fill(cardX, itemY, cardX + cardW, itemY + cardH, cardBg);
                guiGraphics.renderOutline(cardX, itemY, cardW, cardH, outline);

                String repStr = quest.rewardFactionStanding() > 0 && quest.faction() != null
                        ? " §b+" + quest.rewardFactionStanding() + " " + Component.translatable(switch (quest.faction()) {
                            case SPIRITUAL_REAPERS -> "tenseicraft.faction.reapers.short";
                            case COURT_MAGES -> "tenseicraft.faction.court.short";
                            case HERALDS_OF_GODS -> "tenseicraft.faction.heralds.short";
                            case ADVENTURERS_GUILD -> "tenseicraft.faction.guild.short";
                        }).getString()
                        : (quest.rewardReputation() > 0 ? " §6+" + quest.rewardReputation() + " Rep" : "");
                String rewardStr = "§e+" + quest.rewardXp() + " XP" + repStr;
                String titleLine = "§f" + quest.getTitle().getString() + " §7(" + rewardStr + "§7)";
                int maxTitleW = (isActive && !isClaimed) ? (cardW - 104) : (cardW - 82);
                guiGraphics.drawString(this.font, RpgUiHelper.clip(this.font, titleLine, maxTitleW), cardX + 6, itemY + 5, 0xFFFFFFFF, false);

                if (isClaimed) {
                    guiGraphics.drawString(this.font, Component.translatable("tenseicraft.gui.quests.claimed_status"), cardX + 6, itemY + 19, 0xFF88FF88, false);
                } else if (isActive) {
                    float pct = Math.min(1.0f, (float) currentProgress / Math.max(1, quest.targetCount()));
                    int barWidth = 140;
                    int barX = cardX + 6;
                    int barY = itemY + 20;
                    guiGraphics.fill(barX, barY, barX + barWidth, barY + 6, 0xFF222530);
                    int fill = (int) (barWidth * pct);
                    if (fill > 0) {
                        guiGraphics.fill(barX, barY, barX + fill, barY + 6, isDone ? 0xFF55FF55 : 0xFF33AAFF);
                    }
                    guiGraphics.renderOutline(barX, barY, barWidth, 6, 0xFF555555);

                    Component progressLabel = (quest.type() == QuestType.COLLECT_ITEMS)
                            ? Component.translatable("tenseicraft.gui.quests.inv_progress", currentProgress, quest.targetCount())
                            : Component.literal("§e" + currentProgress + "/" + quest.targetCount());
                    guiGraphics.drawString(this.font, progressLabel, barX + barWidth + 8, barY - 1, 0xFFFFFFFF, false);
                } else {
                    guiGraphics.drawString(this.font, RpgUiHelper.clip(this.font, quest.getDescription().getString(), cardW - 82),
                            cardX + 6, itemY + 19, 0xFFAAAAAA, false);
                }

                if (hover) {
                    List<Component> tip = new ArrayList<>();
                    tip.add(quest.getTitle().copy().withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
                    tip.addAll(this.font.split(quest.getDescription().copy().withStyle(ChatFormatting.GRAY), 210)
                            .stream().map(seq -> Component.literal("").append(convertSeq(seq))).toList());
                    String itemNote = "";
                    ItemStack rewardItem = quest.createRewardItemStack();
                    if (!rewardItem.isEmpty()) {
                        itemNote = " §8| §b" + rewardItem.getCount() + "x " + rewardItem.getHoverName().getString();
                    }
                    String factionTip = (quest.rewardFactionStanding() > 0 && quest.faction() != null)
                            ? Component.translatable("tenseicraft.gui.quests.tt_faction_standing", quest.rewardFactionStanding(), quest.faction().getDisplayNameComponent()).getString()
                            : (quest.rewardReputation() > 0 ? Component.translatable("tenseicraft.gui.quests.tt_rep", quest.rewardReputation()).getString() : "");
                    tip.add(Component.translatable("tenseicraft.gui.quests.tt_reward", quest.rewardXp(), factionTip, itemNote));
                    hoveredCardTooltip = tip;
                }

                itemY += 37;
            }
        }

        String parentNpcHint = (this.parentScreen instanceof NpcDialogueScreen ds) ? ds.getNpcType() : "";
        boolean isAtGuildMaster = "guild_master".equals(parentNpcHint);
        Component pageLabel = Component.translatable("tenseicraft.gui.page_label", currentPage + 1, totalPages);
        guiGraphics.drawCenteredString(this.font, pageLabel, leftPos + 63, topPos + GUI_HEIGHT - 19, 0xFFFFFFFF);

        String modeHint;
        if (selectedTab == 3) {
            if ("alice".equals(parentNpcHint)) {
                modeHint = Component.translatable("tenseicraft.gui.quests.hint.alice").getString();
            } else if ("elder_wizard".equals(parentNpcHint)) {
                modeHint = Component.translatable("tenseicraft.gui.quests.hint.wizard").getString();
            } else {
                modeHint = Component.translatable("tenseicraft.gui.quests.hint.factions_readonly").getString();
            }
        } else {
            modeHint = Component.translatable(isAtGuildMaster
                    ? "tenseicraft.gui.quests.hint.guild_master"
                    : "tenseicraft.gui.quests.hint.guild_readonly").getString();
        }
        int maxHintW = (this.parentScreen != null) ? (GUI_WIDTH - 208) : (GUI_WIDTH - 132);
        guiGraphics.drawString(this.font, RpgUiHelper.clip(this.font, modeHint, maxHintW),
                leftPos + 122, topPos + GUI_HEIGHT - 19, 0xFFAAAAAA, false);

        super.render(guiGraphics, mouseX, mouseY, partialTick);

        if (hoveredCardTooltip != null) {
            guiGraphics.renderComponentTooltip(this.font, hoveredCardTooltip, mouseX, mouseY);
        }
    }

    private void renderMainStoryTab(GuiGraphics guiGraphics, PlayerRpgData rpgData, PlayerQuestData questData, AdventurerRank rank) {
        List<Quest> mainQuests = QuestRegistry.getMainQuests();
        int totalMain = mainQuests.size();
        int idx = Math.max(0, Math.min(totalMain - 1, selectedMainIndex));
        int boxX = leftPos + 10;
        int boxY = topPos + 64;
        int boxW = GUI_WIDTH - 20;
        int boxH = 108;

        guiGraphics.fill(boxX, boxY, boxX + boxW, boxY + boxH, 0x77161226);

        if (mainQuests.isEmpty()) {
            guiGraphics.renderOutline(boxX, boxY, boxW, boxH, 0xFF3E445C);
            guiGraphics.drawCenteredString(this.font, Component.translatable("tenseicraft.gui.quests.empty_main"), leftPos + GUI_WIDTH / 2, boxY + 46, 0xFFAAAAAA);
            return;
        }

        Quest q = mainQuests.get(idx);
        boolean isClaimed = questData != null && questData.isQuestClaimed(q.id());
        boolean isActive = questData != null && questData.isQuestActive(q.id());

        int border = isClaimed ? 0xFF55FF55 : (isActive ? 0xFFCC66FF : 0xFF3E445C);
        guiGraphics.renderOutline(boxX, boxY, boxW, boxH, border);

        if (!isClaimed && !isActive) {
            guiGraphics.drawCenteredString(this.font, Component.translatable("tenseicraft.gui.quests.chapter_locked"), leftPos + GUI_WIDTH / 2, boxY + 40, 0xFF888888);
            guiGraphics.drawCenteredString(this.font, Component.translatable("tenseicraft.gui.quests.chapter_locked_sub"), leftPos + GUI_WIDTH / 2, boxY + 54, 0xFF777777);
        } else {
            // Título del capítulo y estado a la derecha
            Component statusBadge = Component.translatable(isClaimed
                    ? "tenseicraft.gui.quests.status_completed"
                    : "tenseicraft.gui.quests.status_in_progress");
            int statusW = this.font.width(statusBadge);
            guiGraphics.drawString(this.font, statusBadge, boxX + boxW - 8 - statusW, boxY + 7, 0xFFFFFFFF, false);

            String titleStr = "§d§l" + q.getTitle().getString();
            guiGraphics.drawString(this.font, RpgUiHelper.clip(this.font, titleStr, boxW - statusW - 22), boxX + 8, boxY + 7, 0xFFFFFFFF, false);
            guiGraphics.hLine(boxX + 6, boxX + boxW - 6, boxY + 18, 0xFF393F56);

            // Descripción narrativa completa en varias líneas
            List<FormattedCharSequence> wrappedDesc = this.font.split(q.getDescription().copy().withStyle(ChatFormatting.GRAY), boxW - 16);
            int lineY = boxY + 23;
            for (int l = 0; l < wrappedDesc.size() && lineY <= boxY + 68; l++) {
                guiGraphics.drawString(this.font, wrappedDesc.get(l), boxX + 8, lineY, 0xFFCCCCCC, false);
                lineY += 9;
            }

            // Separador y bloque de Objetivo + Recompensa relativa al rango
            guiGraphics.hLine(boxX + 6, boxX + boxW - 6, boxY + 77, 0xFF2D334A);
            String objLine = Component.translatable("tenseicraft.gui.quests.objective_line", q.getObjective()).getString();
            guiGraphics.drawString(this.font, RpgUiHelper.clip(this.font, objLine, boxW - 16), boxX + 8, boxY + 82, 0xFFFFFFFF, false);

            boolean blessed = rpgData != null && rpgData.hasDivineBlessingUnlocked();
            int curLvl = (rpgData != null) ? rpgData.getRpgLevel() : 1;
            int vanillaXp = QuestRegistry.computeMainQuestVanillaXp(rank);
            int rpgXp = QuestRegistry.computeMainQuestRpgXp(rank, curLvl);
            String rewardPreview = blessed
                    ? Component.translatable("tenseicraft.gui.quests.reward_blessed", rpgXp, rank.getName(), vanillaXp).getString()
                    : Component.translatable("tenseicraft.gui.quests.reward_unblessed", vanillaXp).getString();
            guiGraphics.drawString(this.font, RpgUiHelper.clip(this.font, rewardPreview, boxW - 16), boxX + 8, boxY + 94, 0xFFAAAAAA, false);
        }

        // Pie de página e indicación si está esperando sorpresa/desbloqueo tras completar el capítulo activo
        int totalSelectorPages = Math.max(1, (int) Math.ceil(totalMain / (double) MAIN_PILLS_PER_PAGE));
        Component pageLabel = Component.translatable("tenseicraft.gui.page_label", mainSelectorPage + 1, totalSelectorPages);
        guiGraphics.drawCenteredString(this.font, pageLabel, leftPos + 63, topPos + GUI_HEIGHT - 19, 0xFFFFFFFF);

        boolean hasActiveMain = mainQuests.stream().anyMatch(mq -> questData != null && questData.isQuestActive(mq.id()));
        String hint = Component.translatable((!hasActiveMain && questData != null && questData.isQuestClaimed("main_03_first_blood") && !questData.isQuestClaimed("main_04_ascend_e"))
                ? "tenseicraft.gui.quests.main_hint_sleep"
                : "tenseicraft.gui.quests.main_hint_auto").getString();
        int maxHintW = (this.parentScreen != null) ? (GUI_WIDTH - 208) : (GUI_WIDTH - 132);
        guiGraphics.drawString(this.font, RpgUiHelper.clip(this.font, hint, maxHintW),
                leftPos + 122, topPos + GUI_HEIGHT - 19, 0xFFAAAAAA, false);
    }

    private Component convertSeq(FormattedCharSequence seq) {
        StringBuilder sb = new StringBuilder();
        seq.accept((idx, style, codePoint) -> {
            sb.appendCodePoint(codePoint);
            return true;
        });
        return Component.literal(sb.toString()).withStyle(ChatFormatting.GRAY);
    }
}
