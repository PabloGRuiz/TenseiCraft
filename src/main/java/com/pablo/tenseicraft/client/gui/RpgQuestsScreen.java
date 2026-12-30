package com.pablo.tenseicraft.client.gui;

import com.pablo.tenseicraft.client.ModKeyMappings;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.FactionType;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.network.QuestActionPayload;
import com.pablo.tenseicraft.quests.AdventurerPath;
import com.pablo.tenseicraft.quests.CourtContractManager;
import com.pablo.tenseicraft.quests.GuildContractManager;
import com.pablo.tenseicraft.quests.PlayerQuestData;
import com.pablo.tenseicraft.quests.Quest;
import com.pablo.tenseicraft.quests.QuestLine;
import com.pablo.tenseicraft.quests.QuestRegistry;
import com.pablo.tenseicraft.quests.QuestType;
import com.pablo.tenseicraft.ui.UiCategory;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Diario de Misiones: un único visor.
 * <ul>
 *   <li>Izquierda: solo las misiones que el jugador tiene en curso (o listas para entregar), ordenadas por
 *   categoría: Historia (dorado), Facciones (violeta) y Secundarias (verde). "▶" marca la seguida en el HUD y
 *   "✓" las que están listas.</li>
 *   <li>Derecha: el detalle de la seleccionada (categoría, descripción, progreso, recompensa) y como mucho tres
 *   botones: fijar en el HUD, cobrar (solo si se puede desde aquí) y volver/cerrar.</li>
 *   <li>Arriba a la izquierda, un selector discreto: Activas / Completadas. Si se abre desde un NPC con tablón
 *   (Gremio, Alice, Hechicero) aparece además "Tablón", con sus encargos para aceptar.</li>
 * </ul>
 * Los pasos del Camino del Aventurero se completan solos y no se listan aquí (avisan con su toast).
 */
public class RpgQuestsScreen extends Screen {

    private enum View { ACTIVE, BOARD, COMPLETED }

    private static final int GUI_WIDTH = 360;
    private static final int GUI_HEIGHT = 238;

    // Columnas (relativas a leftPos/topPos)
    private static final int LIST_X = 8;
    private static final int LIST_Y = 48;
    private static final int LIST_W = 134;
    private static final int LIST_H = GUI_HEIGHT - LIST_Y - 30;
    private static final int DETAIL_X = LIST_X + LIST_W + 6;
    private static final int DETAIL_Y = LIST_Y;
    private static final int DETAIL_W = GUI_WIDTH - DETAIL_X - 8;
    private static final int DETAIL_H = LIST_H;
    /** Alto de cada tarjeta: línea 1 título, línea 2 objetivo o progreso resumido, con aire entre tarjetas. */
    private static final int ROW_H = 30;
    /** Hueco visual entre tarjetas (incluido en ROW_H). */
    private static final int ROW_GAP = 3;
    private static final int SECTION_H = 13;
    private static final int BUTTON_Y_OFFSET = GUI_HEIGHT - 24;

    // Paleta (fondos neutros; los acentos salen de UiCategory)
    private static final int PANEL_BG = 0x88101524;
    private static final int PANEL_BORDER = 0xFF393F56;
    private static final int ROW_HOVER = 0x55303A58;
    private static final int CARD_BG = 0x44202538;
    private static final int STEP_DONE = 0xFF6FCF7F;
    private static final int STEP_TODO = 0xFF6A7088;
    private static final int TEXT_MAIN = 0xFFFFFFFF;
    private static final int TEXT_SOFT = 0xFFBFC4D6;
    private static final int TEXT_DIM = 0xFF8A90A6;
    private static final int READY_GREEN = 0xFF66FF77;

    @Nullable
    private final Screen parentScreen;
    private int leftPos;
    private int topPos;
    private View view;
    @Nullable
    private String selectedId;
    private double listScroll = 0;
    private double detailScroll = 0;
    private int lastQuestSyncHash = -1;

    /** Filas de la lista izquierda (cabeceras de categoría y misiones), recalculadas en init(). */
    private final List<Row> rows = new ArrayList<>();

    private record Row(@Nullable UiCategory section, @Nullable Quest quest, int y, int h) {}

    public RpgQuestsScreen(@Nullable Screen parentScreen) {
        super(Component.translatable("tenseicraft.gui.quests_title"));
        this.parentScreen = parentScreen;
        // Desde un NPC con tablón se abre directamente su tablón de encargos
        this.view = isBoardNpc() ? View.BOARD : View.ACTIVE;
        Player player = Minecraft.getInstance().player;
        if (player != null && this.view == View.ACTIVE) {
            PlayerQuestData data = player.getData(ModAttachments.PLAYER_QUEST_DATA);
            if (data != null && !data.getPinnedQuestId().isEmpty()) this.selectedId = data.getPinnedQuestId();
        }
    }

    private String npcType() {
        return (this.parentScreen instanceof NpcDialogueScreen ds) ? ds.getNpcType() : "";
    }

    private boolean isBoardNpc() {
        String npc = npcType();
        return "guild_master".equals(npc) || "alice".equals(npc) || "elder_wizard".equals(npc);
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

    private static int resolveProgress(Player player, Quest quest, @Nullable PlayerRpgData rpg, @Nullable PlayerQuestData data) {
        if (quest.type() == QuestType.COLLECT_ITEMS && quest.requiredItem() != null) {
            return player.getInventory().countItem(quest.requiredItem());
        } else if ("alice_spiritual_trial".equals(quest.id()) && rpg != null) {
            return rpg.getAliceDMonstersKilled();
        }
        return (data != null) ? data.getProgress(quest.id()) : 0;
    }

    /** Claves de lang de los pasos de una misión ("tenseicraft.quest.<id>.stepN"), si las tiene. */
    private static final Map<String, List<String>> STEP_KEYS = new HashMap<>();

    private static List<String> stepKeys(Quest quest) {
        return STEP_KEYS.computeIfAbsent(quest.id(), id -> {
            List<String> keys = new ArrayList<>();
            int max = Math.min(12, Math.max(1, quest.targetCount()));
            for (int i = 1; i <= max; i++) {
                String key = "tenseicraft.quest." + id + ".step" + i;
                if (!I18n.exists(key)) break;
                keys.add(key);
            }
            return keys;
        });
    }

    /** Índice del paso en curso (los pasos se cumplen en orden: progreso = pasos hechos). */
    private static int currentStepIndex(Player player, Quest quest, @Nullable PlayerRpgData rpg, @Nullable PlayerQuestData data) {
        List<String> keys = stepKeys(quest);
        if (keys.isEmpty()) return -1;
        return Mth.clamp(resolveProgress(player, quest, rpg, data), 0, keys.size() - 1);
    }

    /** En curso y con el objetivo cumplido, pendiente de entregar (las principales se completan solas). */
    private static boolean isReady(Player player, Quest q, @Nullable PlayerRpgData rpg, @Nullable PlayerQuestData data) {
        return isActive(q, rpg, data) && !isClaimed(q, rpg, data) && !q.isMain()
                && resolveProgress(player, q, rpg, data) >= Math.max(1, q.targetCount());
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

    /** Misiones internas que nunca se listan: pasos del Camino (se cumplen solos). */
    private static boolean isHidden(Quest q) {
        return AdventurerPath.isPathQuest(q.id());
    }

    // =========================================================================
    // Contenido de cada vista
    // =========================================================================

    private List<Quest> collectQuests(Player player, @Nullable PlayerRpgData rpg, @Nullable PlayerQuestData data) {
        AdventurerRank rank = rpg != null ? rpg.getRank() : AdventurerRank.F;
        boolean registered = rpg != null && rpg.isGuildRegistered();
        // Los contratos rotativos se registran en el cliente al pedirlos: sin esto sus ids no tendrían misión
        GuildContractManager.getHourlyGuildQuests(data, registered ? rank : AdventurerRank.F);
        CourtContractManager.getHourlyCourtQuests(data, rank);

        List<Quest> result = new ArrayList<>();
        switch (view) {
            case ACTIVE -> {
                if (data != null) {
                    for (String id : data.getActiveQuests().keySet()) {
                        Quest q = QuestRegistry.getQuest(id);
                        if (q != null && !isHidden(q) && !isClaimed(q, rpg, data) && !result.contains(q)) result.add(q);
                    }
                }
                Quest alice = QuestRegistry.getQuest("alice_spiritual_trial");
                if (alice != null && rpg != null && rpg.isAliceQuestActive() && !isClaimed(alice, rpg, data)
                        && !result.contains(alice)) {
                    result.add(alice);
                }
            }
            case COMPLETED -> {
                if (data != null) {
                    for (String id : data.getClaimedQuests()) {
                        Quest q = QuestRegistry.getQuest(id);
                        if (q != null && !isHidden(q) && !AdventurerPath.isHeraldStatusQuest(q.id()) && !result.contains(q)) {
                            result.add(q);
                        }
                    }
                }
            }
            case BOARD -> {
                String npc = npcType();
                List<Quest> offer = new ArrayList<>();
                if ("guild_master".equals(npc) && registered) {
                    offer.addAll(GuildContractManager.getBoardOffer(data, rank));
                } else if ("alice".equals(npc)) {
                    offer.addAll(QuestRegistry.getQuestsForFaction(FactionType.SPIRITUAL_REAPERS));
                } else if ("elder_wizard".equals(npc)) {
                    offer.addAll(CourtContractManager.getBoardOffer(data, rank));
                }
                for (Quest q : offer) {
                    if (q == null || QuestLine.isStoryline(q) || isActive(q, rpg, data)) continue;
                    if (!q.repeatable() && isClaimed(q, rpg, data)) continue;
                    if (!result.contains(q)) result.add(q);
                }
            }
        }

        // Prioridad visual: Historia, Facciones, Secundarias; dentro de cada una, las listas primero
        result.sort(Comparator.<Quest>comparingInt(q -> UiCategory.forQuest(q).ordinal())
                .thenComparing(q -> isReady(player, q, rpg, data) ? 0 : 1));
        return result;
    }

    private void buildRows(List<Quest> quests) {
        rows.clear();
        int y = 0;
        UiCategory current = null;
        for (Quest q : quests) {
            UiCategory cat = UiCategory.forQuest(q);
            if (cat != current) {
                current = cat;
                rows.add(new Row(cat, null, y, SECTION_H));
                y += SECTION_H;
            }
            rows.add(new Row(null, q, y, ROW_H));
            y += ROW_H;
        }
    }

    private int listContentHeight() {
        if (rows.isEmpty()) return 0;
        Row last = rows.get(rows.size() - 1);
        return last.y() + last.h();
    }

    @Nullable
    private Quest selectedQuest() {
        if (selectedId == null) return null;
        for (Row r : rows) {
            if (r.quest() != null && r.quest().id().equals(selectedId)) return r.quest();
        }
        return null;
    }

    // =========================================================================
    // Widgets
    // =========================================================================

    @Override
    protected void init() {
        super.init();
        this.leftPos = (this.width - GUI_WIDTH) / 2;
        this.topPos = (this.height - GUI_HEIGHT) / 2;

        RpgUiHelper.addNavigationBar(this, this::addRenderableWidget, leftPos, topPos, GUI_WIDTH, RpgUiHelper.NavTab.QUESTS);

        Player player = Minecraft.getInstance().player;
        if (player == null) return;
        PlayerRpgData rpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
        PlayerQuestData data = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        this.lastQuestSyncHash = computeQuestSyncHash(data);

        buildRows(collectQuests(player, rpg, data));
        if (selectedQuest() == null) {
            selectedId = null;
            for (Row r : rows) {
                if (r.quest() != null) {
                    selectedId = r.quest().id();
                    break;
                }
            }
            detailScroll = 0;
        }
        listScroll = Mth.clamp(listScroll, 0, Math.max(0, listContentHeight() - LIST_H));

        addViewToggle();
        addActionButtons(player, rpg, data);
    }

    /** Selector discreto arriba a la izquierda: Activas / (Tablón) / Completadas. */
    private void addViewToggle() {
        List<View> views = new ArrayList<>();
        views.add(View.ACTIVE);
        if (isBoardNpc()) views.add(View.BOARD);
        views.add(View.COMPLETED);
        int x = leftPos + LIST_X;
        int y = topPos + 31;
        int w = views.size() == 3 ? 44 : 66;
        for (View v : views) {
            String key = "tenseicraft.gui.journal.view." + v.name().toLowerCase(Locale.ROOT);
            boolean current = v == view;
            Component label = Component.translatable(key)
                    .withStyle(current ? ChatFormatting.WHITE : ChatFormatting.GRAY);
            Button btn = Button.builder(label, b -> {
                view = v;
                selectedId = null;
                listScroll = 0;
                detailScroll = 0;
                this.rebuildWidgets();
            }).bounds(x, y, w, 14).tooltip(Tooltip.create(Component.translatable(key + ".tooltip"))).build();
            btn.active = !current;
            this.addRenderableWidget(btn);
            x += w + 1;
        }
    }

    private void addActionButtons(Player player, @Nullable PlayerRpgData rpg, @Nullable PlayerQuestData data) {
        int y = topPos + BUTTON_Y_OFFSET;
        // Fila inferior: [Fijar en HUD] bajo la lista · [Cobrar / Aceptar] bajo el detalle · [Volver] a la derecha
        int x = leftPos + DETAIL_X;
        int actionW = DETAIL_W - 62 - 12;

        // Volver / Cerrar, siempre abajo a la derecha
        boolean hasParent = this.parentScreen != null;
        this.addRenderableWidget(Button.builder(Component.translatable(hasParent
                ? "tenseicraft.gui.journal.btn.back" : "tenseicraft.gui.journal.btn.close"), b -> {
            if (hasParent && this.minecraft != null) this.minecraft.setScreen(this.parentScreen);
            else this.onClose();
        }).bounds(leftPos + GUI_WIDTH - 8 - 62, y, 62, 18).build());

        Quest q = selectedQuest();
        if (q == null || data == null) return;
        String qId = q.id();
        FactionType faction = q.faction() != null ? q.faction() : FactionType.ADVENTURERS_GUILD;

        if (view == View.BOARD) {
            AdventurerRank rank = rpg != null ? rpg.getRank() : AdventurerRank.F;
            if (rank.getIndex() < q.requiredRank().getIndex()) {
                Button locked = Button.builder(Component.translatable("tenseicraft.gui.journal.btn.rank_locked",
                        q.requiredRank().getName()), b -> {}).bounds(x, y, actionW, 18).build();
                locked.active = false;
                this.addRenderableWidget(locked);
            } else if (canInteractHere(faction)) {
                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.gui.journal.btn.accept"), b -> {
                    PacketDistributor.sendToServer(new QuestActionPayload(qId, QuestActionPayload.ACTION_ACCEPT));
                    b.active = false;
                }).bounds(x, y, actionW, 18)
                        .tooltip(Tooltip.create(Component.translatable("tenseicraft.gui.quests.accept_tooltip",
                                faction.getDisplayNameComponent())))
                        .build());
            }
            return;
        }

        if (view != View.ACTIVE || !isActive(q, rpg, data) || isClaimed(q, rpg, data)) return;

        boolean pinned = data.isPinned(qId);
        this.addRenderableWidget(Button.builder(Component.translatable(pinned
                        ? "tenseicraft.gui.journal.btn.unpin" : "tenseicraft.gui.journal.btn.pin"),
                b -> PacketDistributor.sendToServer(new QuestActionPayload(qId, QuestActionPayload.ACTION_TOGGLE_PIN)))
                .bounds(leftPos + LIST_X, y, LIST_W, 18)
                .tooltip(Tooltip.create(Component.translatable(pinned
                        ? "tenseicraft.gui.quests.unpin_tooltip" : "tenseicraft.gui.quests.pin_tooltip")))
                .build());

        // Cobrar: solo listas, que no sean de trama (esas se entregan hablando con su NPC) y ante su NPC
        if (isReady(player, q, rpg, data) && !QuestLine.isStoryline(q) && canInteractHere(faction)) {
            this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.gui.journal.btn.claim"), b -> {
                PacketDistributor.sendToServer(new QuestActionPayload(qId, QuestActionPayload.ACTION_CLAIM));
                b.active = false;
            }).bounds(x, y, actionW, 18)
                    .tooltip(Tooltip.create(Component.translatable("tenseicraft.gui.quests.deliver_tooltip", npcName(faction))))
                    .build());
        }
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
                + questData.getPinnedQuestId().hashCode() * 13
                + (int) (questData.getGuildBoardCycle() * 17L)
                + (int) (questData.getCourtBoardCycle() * 23L);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.minecraft != null && this.minecraft.player != null) {
            int hash = computeQuestSyncHash(this.minecraft.player.getData(ModAttachments.PLAYER_QUEST_DATA));
            if (hash != this.lastQuestSyncHash) {
                this.lastQuestSyncHash = hash;
                this.rebuildWidgets();
            }
        }
    }

    // =========================================================================
    // Entrada
    // =========================================================================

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
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        if (button != 0 || !inList(mouseX, mouseY)) return false;
        double localY = mouseY - (topPos + LIST_Y) + listScroll;
        for (Row r : rows) {
            if (r.quest() != null && localY >= r.y() && localY < r.y() + r.h()) {
                if (!r.quest().id().equals(selectedId)) {
                    selectedId = r.quest().id();
                    detailScroll = 0;
                    this.rebuildWidgets();
                    if (this.minecraft != null) {
                        this.minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                                net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 1.0F, 0.5F));
                    }
                }
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (inList(mouseX, mouseY)) {
            listScroll = Mth.clamp(listScroll - scrollY * ROW_H, 0, Math.max(0, listContentHeight() - LIST_H));
            return true;
        }
        if (inDetail(mouseX, mouseY)) {
            detailScroll = Math.max(0, detailScroll - scrollY * 9);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private boolean inList(double mx, double my) {
        int x = leftPos + LIST_X, y = topPos + LIST_Y;
        return mx >= x && mx < x + LIST_W && my >= y && my < y + LIST_H;
    }

    private boolean inDetail(double mx, double my) {
        int x = leftPos + DETAIL_X, y = topPos + DETAIL_Y;
        return mx >= x && mx < x + DETAIL_W && my >= y && my < y + DETAIL_H;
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
        PlayerRpgData rpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
        PlayerQuestData data = player.getData(ModAttachments.PLAYER_QUEST_DATA);

        renderHeader(g, rpg, data);
        renderList(g, player, rpg, data, mouseX, mouseY);
        renderDetail(g, player, rpg, data);

        super.render(g, mouseX, mouseY, partialTick);
    }

    private void renderHeader(GuiGraphics g, @Nullable PlayerRpgData rpg, @Nullable PlayerQuestData data) {
        boolean registered = rpg != null && rpg.isGuildRegistered();
        AdventurerRank rank = rpg != null ? rpg.getRank() : AdventurerRank.F;
        Component badge = registered ? rank.getBadge()
                : Component.translatable("tenseicraft.gui.quests.unregistered_badge").withStyle(ChatFormatting.DARK_GRAY);
        int badgeX = leftPos + GUI_WIDTH - 8 - this.font.width(badge);
        g.drawString(this.font, badge, badgeX, topPos + 34, TEXT_MAIN, false);

        // Contexto breve a la derecha del selector: cuántas en curso, o el reloj del tablón
        Component info;
        if (view == View.BOARD && data != null) {
            long ms = "elder_wizard".equals(npcType())
                    ? data.getCourtBoardRemainingMs(System.currentTimeMillis())
                    : data.getGuildBoardRemainingMs(System.currentTimeMillis());
            long sec = Math.max(0, ms / 1000L);
            info = "alice".equals(npcType())
                    ? Component.translatable("tenseicraft.gui.journal.header.alice")
                    : Component.translatable("tenseicraft.gui.journal.header.board",
                    String.format(Locale.ROOT, "%02d:%02d", sec / 60L, sec % 60L));
        } else {
            int count = 0;
            for (Row r : rows) if (r.quest() != null) count++;
            info = Component.translatable(view == View.COMPLETED
                    ? "tenseicraft.gui.journal.header.completed" : "tenseicraft.gui.journal.header.active", count);
        }
        int infoX = leftPos + DETAIL_X;
        int maxW = badgeX - 6 - infoX;
        if (maxW > 20) {
            g.drawString(this.font, RpgUiHelper.clip(this.font, info.getString(), maxW), infoX, topPos + 34, TEXT_DIM, false);
        }
    }

    private void renderList(GuiGraphics g, Player player, @Nullable PlayerRpgData rpg, @Nullable PlayerQuestData data,
                            int mouseX, int mouseY) {
        int x = leftPos + LIST_X;
        int y = topPos + LIST_Y;
        g.fill(x, y, x + LIST_W, y + LIST_H, PANEL_BG);
        g.renderOutline(x, y, LIST_W, LIST_H, PANEL_BORDER);

        if (rows.isEmpty()) {
            String key = switch (view) {
                case ACTIVE -> "tenseicraft.gui.journal.empty.active";
                case BOARD -> "tenseicraft.gui.journal.empty.board";
                case COMPLETED -> "tenseicraft.gui.journal.empty.completed";
            };
            List<FormattedCharSequence> lines = this.font.split(Component.translatable(key), LIST_W - 16);
            int ty = y + LIST_H / 2 - lines.size() * 5;
            for (FormattedCharSequence line : lines) {
                g.drawCenteredString(this.font, line, x + LIST_W / 2, ty, TEXT_DIM);
                ty += 10;
            }
            return;
        }

        String pinnedId = data != null ? data.getPinnedQuestId() : "";
        boolean scrollable = listContentHeight() > LIST_H;
        int innerW = LIST_W - (scrollable ? 8 : 2);
        g.enableScissor(x + 1, y + 1, x + LIST_W - 1, y + LIST_H - 1);
        for (Row r : rows) {
            int ry = y + r.y() - (int) listScroll;
            if (ry + r.h() < y || ry > y + LIST_H) continue;
            if (r.section() != null) {
                UiCategory cat = r.section();
                g.drawString(this.font, Component.translatable("tenseicraft.gui.journal.section." + cat.name().toLowerCase(Locale.ROOT))
                        .withStyle(s -> s.withColor(cat.color & 0xFFFFFF).withBold(true)), x + 5, ry + 3, TEXT_MAIN, false);
                g.hLine(x + 4, x + innerW - 2, ry + SECTION_H - 1, cat.border);
                continue;
            }
            Quest q = r.quest();
            UiCategory cat = UiCategory.forQuest(q);
            boolean selected = q.id().equals(selectedId);
            boolean hover = inList(mouseX, mouseY) && mouseY >= ry && mouseY < ry + r.h();
            boolean ready = view == View.ACTIVE && isReady(player, q, rpg, data);
            boolean pinned = view == View.ACTIVE && q.id().equals(pinnedId);

            int cardTop = ry + 1;
            int cardBottom = ry + r.h() - ROW_GAP;
            if (selected) {
                g.fill(x + 2, cardTop, x + innerW, cardBottom, (cat.border & 0x00FFFFFF) | 0xAA000000);
                g.fill(x + 2, cardTop, x + 4, cardBottom, cat.color);
            } else {
                g.fill(x + 2, cardTop, x + innerW, cardBottom, hover ? ROW_HOVER : CARD_BG);
                g.fill(x + 2, cardTop, x + 3, cardBottom, (cat.color & 0x00FFFFFF) | 0x88000000);
            }
            int line1 = ry + 5;
            int line2 = ry + 16;

            String marker = ready ? "✓ " : (pinned ? "▶ " : "");
            int markerW = marker.isEmpty() ? 0 : this.font.width(marker);
            if (!marker.isEmpty()) {
                g.drawString(this.font, marker, x + 7, line1, ready ? READY_GREEN : cat.color, false);
            }
            String title = RpgUiHelper.clip(this.font, q.getTitle().getString(), innerW - 9 - markerW);
            g.drawString(this.font, title, x + 7 + markerW, line1, selected ? TEXT_MAIN : TEXT_SOFT, false);

            Component sub;
            int subColor = TEXT_DIM;
            if (view == View.COMPLETED) {
                sub = Component.translatable("tenseicraft.gui.journal.status.completed");
            } else if (view == View.BOARD) {
                sub = Component.literal(shortReward(q));
            } else if (ready) {
                sub = Component.translatable("tenseicraft.gui.journal.status.ready");
                subColor = READY_GREEN;
            } else if (!stepKeys(q).isEmpty()) {
                // Paso exacto en curso, resumido en una línea (el detalle lo muestra completo)
                List<String> keys = stepKeys(q);
                int idx = currentStepIndex(player, q, rpg, data);
                sub = Component.literal("▸ " + I18n.get(keys.get(idx)));
                subColor = TEXT_SOFT;
                String count = (idx + 1) + "/" + keys.size();
                int countW = this.font.width(count);
                g.drawString(this.font, count, x + innerW - 3 - countW, line2, TEXT_DIM, false);
                g.drawString(this.font, RpgUiHelper.clip(this.font, sub.getString(), innerW - 14 - countW), x + 7, line2, subColor, false);
                continue;
            } else if (q.isMain() && q.targetCount() <= 1) {
                sub = q.objectiveKey() != null ? q.getObjective()
                        : Component.translatable("tenseicraft.gui.journal.status.in_progress");
            } else {
                int target = Math.max(1, q.targetCount());
                int prog = Math.min(target, resolveProgress(player, q, rpg, data));
                int barW = 40;
                int bx = x + 7, by = line2 + 3;
                g.fill(bx, by, bx + barW, by + 3, 0xFF222530);
                int fill = (int) (barW * (prog / (float) target));
                if (fill > 0) g.fill(bx, by, bx + fill, by + 3, cat.color);
                sub = Component.literal(prog + "/" + target);
                g.drawString(this.font, sub, bx + barW + 4, line2, subColor, false);
                continue;
            }
            g.drawString(this.font, RpgUiHelper.clip(this.font, sub.getString(), innerW - 9), x + 7, line2, subColor, false);
        }
        g.disableScissor();

        if (scrollable) {
            RpgUiHelper.drawScrollbar(g, x + LIST_W - 6, y + 2, LIST_H - 4, listScroll, listContentHeight() - LIST_H);
        }
    }

    private void renderDetail(GuiGraphics g, Player player, @Nullable PlayerRpgData rpg, @Nullable PlayerQuestData data) {
        int x = leftPos + DETAIL_X;
        int y = topPos + DETAIL_Y;
        g.fill(x, y, x + DETAIL_W, y + DETAIL_H, PANEL_BG);

        Quest q = selectedQuest();
        if (q == null) {
            g.renderOutline(x, y, DETAIL_W, DETAIL_H, PANEL_BORDER);
            if (!rows.isEmpty()) {
                g.drawCenteredString(this.font, Component.translatable("tenseicraft.gui.journal.select_hint"),
                        x + DETAIL_W / 2, y + DETAIL_H / 2 - 4, TEXT_DIM);
            }
            return;
        }
        UiCategory cat = UiCategory.forQuest(q);
        g.renderOutline(x, y, DETAIL_W, DETAIL_H, cat.border);
        int pad = 7;
        int innerW = DETAIL_W - pad * 2;

        // Cabecera: píldora de categoría + título
        Component pill = Component.translatable("tenseicraft.gui.journal.pill." + cat.name().toLowerCase(Locale.ROOT));
        int pillW = this.font.width(pill) + 8;
        g.fill(x + pad, y + 6, x + pad + pillW, y + 17, cat.border);
        g.renderOutline(x + pad, y + 6, pillW, 11, cat.color);
        g.drawString(this.font, pill, x + pad + 4, y + 8, cat.color, false);

        boolean claimed = isClaimed(q, rpg, data);
        boolean ready = view == View.ACTIVE && isReady(player, q, rpg, data);
        Component status = claimed ? Component.translatable("tenseicraft.gui.journal.status.completed")
                : ready ? Component.translatable("tenseicraft.gui.journal.status.ready") : null;
        if (status != null) {
            g.drawString(this.font, status, x + DETAIL_W - pad - this.font.width(status), y + 8, READY_GREEN, false);
        }

        List<FormattedCharSequence> titleLines = this.font.split(q.getTitle().copy()
                .withStyle(s -> s.withColor(cat.color & 0xFFFFFF).withBold(true)), innerW);
        int ty = y + 21;
        for (int i = 0; i < Math.min(2, titleLines.size()); i++) {
            g.drawString(this.font, titleLines.get(i), x + pad, ty, TEXT_MAIN, false);
            ty += 10;
        }
        g.hLine(x + pad - 2, x + DETAIL_W - pad + 2, ty + 1, PANEL_BORDER);

        // Pie: progreso, recompensa y pista de entrega (de abajo arriba)
        int footerTop = y + DETAIL_H - 40;
        int fy = footerTop;
        g.hLine(x + pad - 2, x + DETAIL_W - pad + 2, fy - 3, PANEL_BORDER);
        int target = Math.max(1, q.targetCount());
        int prog = claimed ? target : Math.min(target, resolveProgress(player, q, rpg, data));
        Component progLabel = (q.type() == QuestType.COLLECT_ITEMS)
                ? Component.translatable("tenseicraft.gui.journal.progress_inv", prog, target)
                : Component.translatable("tenseicraft.gui.journal.progress", prog, target);
        g.drawString(this.font, progLabel, x + pad, fy, TEXT_SOFT, false);
        int barX = x + pad + this.font.width(progLabel) + 6;
        int barW = x + DETAIL_W - pad - barX;
        if (barW > 20) {
            g.fill(barX, fy + 2, barX + barW, fy + 6, 0xFF222530);
            int fill = (int) (barW * (prog / (float) target));
            if (fill > 0) g.fill(barX, fy + 2, barX + fill, fy + 6, prog >= target ? READY_GREEN : cat.color);
            g.renderOutline(barX, fy + 2, barW, 4, 0xFF4A4D60);
        }
        fy += 12;
        g.drawString(this.font, RpgUiHelper.clip(this.font, rewardLine(q, rpg), innerW), x + pad, fy, TEXT_SOFT, false);
        fy += 12;
        Component hint = deliveryHint(player, q, rpg, data);
        if (hint != null) {
            g.drawString(this.font, RpgUiHelper.clip(this.font, hint.getString(), innerW), x + pad, fy, TEXT_DIM, false);
        }

        // Cuerpo: objetivo (principales) y descripción, con scroll
        int bodyTop = ty + 5;
        int bodyBottom = footerTop - 6;
        List<FormattedCharSequence> body = new ArrayList<>();
        List<String> steps = stepKeys(q);
        if (!steps.isEmpty()) {
            // Misión por pasos: el paso actual completo arriba y la lista entera debajo
            int current = claimed ? steps.size() : currentStepIndex(player, q, rpg, data);
            if (!claimed) {
                body.addAll(this.font.split(Component.translatable("tenseicraft.gui.journal.current_step")
                        .withStyle(s -> s.withColor(cat.color & 0xFFFFFF).withBold(true)), innerW));
                body.addAll(this.font.split(Component.literal("▶ ").append(Component.translatable(steps.get(current)))
                        .withStyle(ChatFormatting.WHITE), innerW));
                body.add(FormattedCharSequence.EMPTY);
            }
            body.addAll(this.font.split(Component.translatable("tenseicraft.gui.journal.steps")
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.UNDERLINE), innerW));
            for (int i = 0; i < steps.size(); i++) {
                Component line;
                if (i < current) {
                    line = Component.literal("✔ ").append(Component.translatable(steps.get(i)))
                            .withStyle(s -> s.withColor(STEP_DONE & 0xFFFFFF));
                } else if (i == current) {
                    line = Component.literal("▶ ").append(Component.translatable(steps.get(i)))
                            .withStyle(s -> s.withColor(cat.color & 0xFFFFFF));
                } else {
                    line = Component.literal("• ").append(Component.translatable(steps.get(i)))
                            .withStyle(s -> s.withColor(STEP_TODO & 0xFFFFFF));
                }
                body.addAll(this.font.split(line, innerW));
            }
            body.add(FormattedCharSequence.EMPTY);
        } else if (q.isMain() && q.objectiveKey() != null && !claimed) {
            body.addAll(this.font.split(Component.translatable("tenseicraft.gui.journal.objective", q.getObjective())
                    .withStyle(ChatFormatting.WHITE), innerW));
            body.add(FormattedCharSequence.EMPTY);
        }
        body.addAll(this.font.split(q.getDescription().copy().withStyle(ChatFormatting.GRAY), innerW));
        int bodyH = body.size() * 10;
        int maxScroll = Math.max(0, bodyH - (bodyBottom - bodyTop));
        detailScroll = Math.min(detailScroll, maxScroll);
        g.enableScissor(x + 1, bodyTop, x + DETAIL_W - 1, bodyBottom);
        int by = bodyTop - (int) detailScroll;
        for (FormattedCharSequence line : body) {
            if (by + 10 >= bodyTop && by <= bodyBottom) {
                g.drawString(this.font, line, x + pad, by, TEXT_SOFT, false);
            }
            by += 10;
        }
        g.disableScissor();
        if (maxScroll > 0) {
            RpgUiHelper.drawScrollbar(g, x + DETAIL_W - 5, bodyTop, bodyBottom - bodyTop, detailScroll, maxScroll);
        }
    }

    /** A quién entregarla o cómo se completa; null si no hace falta decir nada. */
    @Nullable
    private Component deliveryHint(Player player, Quest q, @Nullable PlayerRpgData rpg, @Nullable PlayerQuestData data) {
        FactionType faction = q.faction() != null ? q.faction() : FactionType.ADVENTURERS_GUILD;
        if (view == View.BOARD) {
            AdventurerRank rank = rpg != null ? rpg.getRank() : AdventurerRank.F;
            if (rank.getIndex() < q.requiredRank().getIndex()) {
                return Component.translatable("tenseicraft.gui.journal.hint.rank", q.requiredRank().getName());
            }
            return canInteractHere(faction) ? null
                    : Component.translatable("tenseicraft.gui.journal.hint.accept_at", npcName(faction));
        }
        if (view != View.ACTIVE || isClaimed(q, rpg, data)) return null;
        if (q.isMain()) return Component.translatable("tenseicraft.gui.journal.hint.auto");
        if (!isReady(player, q, rpg, data)) return null;
        if (com.pablo.tenseicraft.quests.PatronFavorQuests.Q_CROAKY.equals(q.id())) {
            return Component.translatable("tenseicraft.gui.journal.hint.turnin", Component.translatable("entity.tenseicraft.shadow_frog_npc"));
        }
        if (com.pablo.tenseicraft.quests.PatronFavorQuests.Q_TOMPER.equals(q.id())) {
            return Component.translatable("tenseicraft.gui.journal.hint.turnin", Component.translatable("entity.tenseicraft.tomper"));
        }
        if (QuestLine.isStoryline(q) || !canInteractHere(faction)) {
            return Component.translatable("tenseicraft.gui.journal.hint.turnin", npcName(faction));
        }
        return null;
    }

    private String rewardLine(Quest q, @Nullable PlayerRpgData rpg) {
        AdventurerRank rank = rpg != null ? rpg.getRank() : AdventurerRank.F;
        if (q.isMain()) {
            boolean blessed = rpg != null && rpg.hasDivineBlessingUnlocked();
            int curLvl = rpg != null ? rpg.getRpgLevel() : 1;
            int vanillaXp = QuestRegistry.computeMainQuestVanillaXp(rank);
            int rpgXp = QuestRegistry.computeMainQuestRpgXp(rank, curLvl);
            return blessed
                    ? Component.translatable("tenseicraft.gui.journal.reward_main_blessed", rpgXp, vanillaXp).getString()
                    : Component.translatable("tenseicraft.gui.journal.reward_main", vanillaXp).getString();
        }
        String standing = (q.rewardFactionStanding() > 0 && q.faction() != null)
                ? Component.translatable("tenseicraft.gui.quests.tt_faction_standing", q.rewardFactionStanding(),
                q.faction().getDisplayNameComponent()).getString()
                : (q.rewardReputation() > 0
                ? Component.translatable("tenseicraft.gui.quests.tt_rep", q.rewardReputation()).getString() : "");
        ItemStack item = q.createRewardItemStack();
        String itemNote = item.isEmpty() ? "" : " §8| §b" + item.getCount() + "x " + item.getHoverName().getString();
        return Component.translatable("tenseicraft.gui.quests.tt_reward", q.rewardXp(), standing, itemNote).getString();
    }

    private static String shortReward(Quest quest) {
        String rep = quest.rewardFactionStanding() > 0 && quest.faction() != null
                ? " §b+" + quest.rewardFactionStanding()
                : (quest.rewardReputation() > 0 ? " §6+" + quest.rewardReputation() + " Rep" : "");
        return "§e+" + quest.rewardXp() + " XP" + rep;
    }
}
