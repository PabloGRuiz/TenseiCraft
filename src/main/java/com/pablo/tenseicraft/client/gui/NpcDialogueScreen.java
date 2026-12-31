package com.pablo.tenseicraft.client.gui;

import com.pablo.tenseicraft.court.CourtProgress;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.entities.MiraiCaptainNpcEntity;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.network.NpcDialogueActionPayload;
import com.pablo.tenseicraft.network.OpenNpcDialoguePayload;
import com.pablo.tenseicraft.quests.PlayerQuestData;
import com.pablo.tenseicraft.social.NpcSocialManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Locale;

public class NpcDialogueScreen extends Screen {

    private final int GUI_WIDTH = 340;
    private final int GUI_HEIGHT = 220;
    private static final java.util.Map<String, Boolean> PORTRAIT_CACHE = new java.util.HashMap<>();
    private int leftPos;
    private int topPos;

    private int entityId;
    private String npcName;
    private String npcType;
    private int skinVariant;
    private int rankIndex;
    private int affinity;
    private boolean isHired;
    private boolean isHiredByPlayer;
    private long hireRemainingTicks;
    private boolean isStaying;
    private int workerStatus;
    private boolean isDevoted;
    private int vassalRank;
    private boolean isEternalComrade;
    private int stance;
    private boolean companionReadyToAscend;
    private String dialogueText;
    private int dialogueScrollOffset = 0;
    private static final int MAX_VISIBLE_LINES = 6;
    private boolean socialTab = false;

    private LivingEntity cachedEntity;

    public NpcDialogueScreen(OpenNpcDialoguePayload payload) {
        super(Component.literal(resolveNpcName(payload.npcName(), payload.npcType())));
        updateState(payload);
    }

    public String getNpcType() {
        return this.npcType;
    }

    public int getEntityId() {
        return entityId;
    }

    public void updateState(OpenNpcDialoguePayload payload) {
        if (this.entityId != payload.entityId()) {
            this.socialTab = false;
        }
        this.entityId = payload.entityId();
        this.npcName = payload.npcName();
        this.npcType = payload.npcType();
        this.skinVariant = payload.skinVariant();
        this.rankIndex = payload.rankIndex();
        this.affinity = payload.affinity();
        this.isHired = payload.isHired();
        this.isHiredByPlayer = payload.isHiredByPlayer();
        this.hireRemainingTicks = payload.hireRemainingTicks();
        this.isStaying = payload.isStaying();
        this.workerStatus = payload.workerStatus();
        this.isDevoted = payload.isDevoted();
        this.vassalRank = payload.vassalRank();
        this.isEternalComrade = payload.isEternalComrade();
        this.stance = payload.stance();
        this.companionReadyToAscend = payload.companionReadyToAscend();
        this.dialogueText = payload.dialogueText();
        this.dialogueScrollOffset = 0;

        if (this.minecraft != null) {
            this.rebuildWidgets();
        }
    }

    @Override
    protected void init() {
        super.init();
        this.leftPos = (this.width - GUI_WIDTH) / 2;
        this.topPos = (this.height - GUI_HEIGHT) / 2;

        if (this.minecraft != null && this.minecraft.level != null) {
            Entity ent = this.minecraft.level.getEntity(this.entityId);
            if (ent instanceof LivingEntity living) {
                this.cachedEntity = living;
            }
        }

        // Action Buttons
        int btnWidth = 100;
        int btnHeight = 20;
        int rightColumnX = leftPos + 120;
        int actionY = topPos + 126;

        // 1. Chat button
        boolean hasAliceTrialEvent = false;
        boolean hasAliceRejectionEvent = false;
        boolean hasRedfoxTrainEvent = false;
        Player localPlayerCheck = Minecraft.getInstance().player;
        PlayerRpgData checkData = localPlayerCheck != null
                ? localPlayerCheck.getData(ModAttachments.PLAYER_RPG_DATA)
                : null;

        if ("alice".equals(npcType) && localPlayerCheck != null) {
            if (checkData != null && checkData.isSwordRejectionTriggered() && !checkData.isAliceSentToRedfox()) {
                hasAliceRejectionEvent = true;
            } else {
                ItemStack sword = findSpiritualSword(localPlayerCheck);
                if (sword != null && SpiritualSwordItem.getAffinity(sword) >= 100
                        && !SpiritualSwordItem.isFirstReleaseUnlocked(sword)
                        && (checkData == null || !checkData.isAliceSentToRedfox())) {
                    hasAliceTrialEvent = true;
                }
            }
        } else if ("redfox".equals(npcType) && checkData != null
                && checkData.isAliceSentToRedfox() && !checkData.isPrimordialFuryTrained()) {
            hasRedfoxTrainEvent = true;
        }

        boolean hasComradeBondEvent = "adventurer".equals(npcType) && isHiredByPlayer && !isEternalComrade && affinity >= 100;
        boolean hasElderWizardGrimoireEvent = "elder_wizard".equals(npcType) && !isDevoted && rankIndex >= AdventurerRank.D.getIndex();
        boolean hasExclamation = hasAliceTrialEvent || hasAliceRejectionEvent || hasRedfoxTrainEvent || hasComradeBondEvent || hasElderWizardGrimoireEvent;

        Component chatLabel = hasExclamation
                ? Component.translatable("tenseicraft.social.chat_exclamation")
                : Component.translatable("tenseicraft.social.chat");

        Tooltip chatTooltip;
        if (hasComradeBondEvent) {
            chatTooltip = Tooltip.create(Component.translatable("tenseicraft.social.chat_tooltip.comrade_bond"));
        } else if (hasAliceRejectionEvent) {
            chatTooltip = Tooltip.create(Component.translatable("tenseicraft.social.chat_tooltip.alice_rejection"));
        } else if (hasRedfoxTrainEvent) {
            chatTooltip = Tooltip.create(Component.translatable("tenseicraft.social.chat_tooltip.redfox_train"));
        } else if (hasAliceTrialEvent) {
            chatTooltip = Tooltip.create(Component.translatable("tenseicraft.social.chat_tooltip.alice_trial"));
        } else {
            chatTooltip = Tooltip.create(Component.translatable("tenseicraft.social.chat_tooltip", resolveNpcName(npcName, npcType)));
        }

        boolean customButtonsOnly = "shadow_frog".equals(npcType) || "tomper".equals(npcType);
        boolean usesTabs = !customButtonsOnly && (
                "guild_master".equals(npcType)
                || "alice".equals(npcType)
                || "elder_wizard".equals(npcType)
                || ("adventurer".equals(npcType) && (isHiredByPlayer || isEternalComrade))
                || ("townswoman".equals(npcType) && isHiredByPlayer)
        );

        if (usesTabs) {
            int tabY = topPos + 122;
            int tabW = 104;
            int tabH = 16;
            String mainTabKey = "guild_master".equals(npcType)
                    ? "tenseicraft.social.tab.guild"
                    : ("alice".equals(npcType) || "elder_wizard".equals(npcType))
                    ? "tenseicraft.social.tab.faction"
                    : "tenseicraft.social.tab.actions";
            Button mainTabBtn = Button.builder(Component.translatable(mainTabKey), b -> {
                this.socialTab = false;
                this.rebuildWidgets();
            }).bounds(rightColumnX, tabY, tabW, tabH).build();
            mainTabBtn.active = this.socialTab;
            this.addRenderableWidget(mainTabBtn);

            Component socialTabLabel = hasExclamation
                    ? Component.translatable("tenseicraft.social.tab.social_alert")
                    : Component.translatable("tenseicraft.social.tab.social");
            Button socialTabBtn = Button.builder(socialTabLabel, b -> {
                this.socialTab = true;
                this.rebuildWidgets();
            }).bounds(rightColumnX + tabW + 4, tabY, tabW, tabH).build();
            socialTabBtn.active = !this.socialTab;
            this.addRenderableWidget(socialTabBtn);

            if (this.socialTab) {
                int socialRowY = tabY + 22;
                this.addRenderableWidget(Button.builder(chatLabel, b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_CHAT);
                }).bounds(rightColumnX, socialRowY, btnWidth, btnHeight)
                .tooltip(chatTooltip)
                .build());

                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.gift"), b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_GIFT);
                }).bounds(rightColumnX + 106, socialRowY, btnWidth, btnHeight)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.gift_tooltip")))
                .build());
            } else {
                // Mueve las filas funcionales (secondRowY = actionY + 24) justo debajo de las pestañas
                actionY = tabY - 2;
            }
        } else if (!customButtonsOnly) {
            this.addRenderableWidget(Button.builder(chatLabel, b -> {
                ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_CHAT);
            }).bounds(rightColumnX, actionY, btnWidth, btnHeight)
            .tooltip(chatTooltip)
            .build());

            // 2. Gift button
            this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.gift"), b -> {
                ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_GIFT);
            }).bounds(rightColumnX + 106, actionY, btnWidth, btnHeight)
            .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.gift_tooltip")))
            .build());
        }

        // 3. Adventurer specific: Hire / Stay / Stances / Rename buttons
        if ("adventurer".equals(npcType) && (!usesTabs || !this.socialTab)) {
            int secondRowY = actionY + 24;

            if (isEternalComrade) {
                // 3 Stance Buttons: Follow / Base / Guard
                Component followLabel = (stance == 0)
                        ? Component.translatable("tenseicraft.social.stance.follow.active")
                        : Component.translatable("tenseicraft.social.stance.follow");
                Component baseLabel = (stance == 1)
                        ? Component.translatable("tenseicraft.social.stance.base.active")
                        : Component.translatable("tenseicraft.social.stance.base");
                Component guardLabel = (stance == 2)
                        ? Component.translatable("tenseicraft.social.stance.guard.active")
                        : Component.translatable("tenseicraft.social.stance.guard");

                this.addRenderableWidget(Button.builder(followLabel, b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_STANCE_FOLLOW);
                }).bounds(rightColumnX, secondRowY, 68, btnHeight)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.stance.follow.tooltip")))
                .build());

                this.addRenderableWidget(Button.builder(baseLabel, b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_STANCE_BASE);
                }).bounds(rightColumnX + 71, secondRowY, 70, btnHeight)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.stance.base.tooltip")))
                .build());

                this.addRenderableWidget(Button.builder(guardLabel, b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_STANCE_GUARD);
                }).bounds(rightColumnX + 144, secondRowY, 65, btnHeight)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.stance.guard.tooltip")))
                .build());

                // Row 3: Card button + Rename button + Backpack
                int thirdRowY = actionY + 48;
                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.btn.card"), b -> {
                    if (this.minecraft != null && this.minecraft.level != null) {
                        Entity entity = this.minecraft.level.getEntity(entityId);
                        if (entity instanceof LivingEntity living) {
                            this.minecraft.setScreen(new AdventurerCardScreen(living, this));
                        }
                    }
                }).bounds(rightColumnX, thirdRowY, 68, btnHeight)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.btn.card.tooltip_short")))
                .build());

                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.btn.rename"), b -> {
                    if (this.minecraft != null) {
                        this.minecraft.setScreen(new CompanionNamingScreen(entityId, npcName, this));
                    }
                }).bounds(rightColumnX + 71, thirdRowY, 68, btnHeight)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.btn.rename.tooltip")))
                .build());

                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.btn.backpack"), b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_OPEN_COMPANION_INVENTORY);
                }).bounds(rightColumnX + 142, thirdRowY, 68, btnHeight)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.btn.backpack.tooltip")))
                .build());

            } else if (!isHired) {
                AdventurerRank rank = AdventurerRank.fromIndex(rankIndex);
                int hireCost = rank.getHireCost();
                if (this.minecraft != null && this.minecraft.level != null
                        && this.minecraft.level.getEntity(entityId) instanceof com.pablo.tenseicraft.entities.AdventurerNpcEntity adv) {
                    hireCost = com.pablo.tenseicraft.entities.AdventurerNpcEntity.hireCostFor(rank, adv.getGuildTier());
                }
                String hireTooltipKey = hireCost == 1
                        ? "tenseicraft.social.btn.hire_cost.tooltip_one"
                        : "tenseicraft.social.btn.hire_cost.tooltip_many";
                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.btn.hire_cost", hireCost), b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_HIRE);
                }).bounds(rightColumnX, secondRowY, 130, btnHeight)
                .tooltip(Tooltip.create(Component.translatable(hireTooltipKey, hireCost)))
                .build());

                int thirdRowY = actionY + 48;
                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.btn.view_card"), b -> {
                    if (this.minecraft != null && this.minecraft.level != null) {
                        Entity entity = this.minecraft.level.getEntity(entityId);
                        if (entity instanceof LivingEntity living) {
                            this.minecraft.setScreen(new AdventurerCardScreen(living, this));
                        }
                    }
                }).bounds(rightColumnX, thirdRowY, 110, btnHeight)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.btn.card.tooltip_full")))
                .build());

            } else if (isHiredByPlayer) {
                long totalSeconds = hireRemainingTicks / 20L;
                long minutes = totalSeconds / 60L;
                long seconds = totalSeconds % 60L;
                String timeFormatted = String.format("%02d:%02d", minutes, seconds);

                // Toggle Stay / Follow
                Component stayLabel = isStaying
                        ? Component.translatable("tenseicraft.social.follow")
                        : Component.translatable("tenseicraft.social.guard");
                this.addRenderableWidget(Button.builder(stayLabel, b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_TOGGLE_STAY);
                }).bounds(rightColumnX, secondRowY, 105, btnHeight)
                .tooltip(Tooltip.create(Component.translatable(
                        isStaying ? "tenseicraft.social.hire.stay_tooltip" : "tenseicraft.social.hire.guard_tooltip",
                        timeFormatted)))
                .build());

                // Dismiss contract early
                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.dismiss"), b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_DISMISS);
                }).bounds(rightColumnX + 110, secondRowY, 90, btnHeight)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.hire.dismiss_tooltip", timeFormatted)))
                .build());

                int thirdRowY = actionY + 48;
                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.btn.card"), b -> {
                    if (this.minecraft != null && this.minecraft.level != null) {
                        Entity entity = this.minecraft.level.getEntity(entityId);
                        if (entity instanceof LivingEntity living) {
                            this.minecraft.setScreen(new AdventurerCardScreen(living, this));
                        }
                    }
                }).bounds(rightColumnX, thirdRowY, 100, btnHeight)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.btn.card.tooltip_full")))
                .build());

                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.btn.backpack"), b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_OPEN_COMPANION_INVENTORY);
                }).bounds(rightColumnX + 104, thirdRowY, 95, btnHeight)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.btn.backpack.tooltip")))
                .build());
            }
        }

        // 4. Townswoman specific: Worker hiring, escorting to base, Overseer Cane & Vassal progression
        if ("townswoman".equals(npcType) && (!usesTabs || !this.socialTab)) {
            int secondRowY = actionY + 24;
            int thirdRowY = secondRowY + 24;

            if (!isHired && workerStatus == 0) {
                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.worker.hire_btn"), b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_HIRE_WORKER);
                }).bounds(rightColumnX, secondRowY, 170, btnHeight)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.worker.hire_tooltip")))
                .build());
            } else if (isHiredByPlayer) {
                if (workerStatus == 1) {
                    // Escorting to base
                    this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.worker.arrive_base_btn"), b -> {
                        ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_ARRIVE_BASE);
                    }).bounds(rightColumnX, secondRowY, 130, btnHeight)
                    .tooltip(Tooltip.create(Component.translatable("tenseicraft.worker.arrive_base_tooltip")))
                    .build());

                    this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.worker.dismiss_btn"), b -> {
                        ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_DISMISS_WORKER);
                    }).bounds(rightColumnX + 134, secondRowY, 70, btnHeight)
                    .tooltip(Tooltip.create(Component.translatable("tenseicraft.worker.dismiss_tooltip")))
                    .build());
                } else {
                    // WAITING_SETUP (2) or WORKING (3)
                    this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.worker.edit_work_btn"), b -> {
                        ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_EDIT_WORK);
                    }).bounds(rightColumnX, secondRowY, 102, btnHeight)
                    .tooltip(Tooltip.create(Component.translatable("tenseicraft.worker.edit_work_tooltip")))
                    .build());

                    this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.worker.inventory_btn"), b -> {
                        ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_OPEN_WORKER_INVENTORY);
                    }).bounds(rightColumnX + 106, secondRowY, 98, btnHeight)
                    .tooltip(Tooltip.create(Component.translatable("tenseicraft.worker.inventory_tooltip")))
                    .build());

                    this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.worker.dismiss_btn"), b -> {
                        ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_DISMISS_WORKER);
                    }).bounds(rightColumnX, thirdRowY, 72, btnHeight)
                    .tooltip(Tooltip.create(Component.translatable("tenseicraft.worker.dismiss_tooltip")))
                    .build());

                    // Ficha del trabajador (nivel, rango, oficio, rasgo y estadísticas) y ascenso de rango
                    if (cachedEntity instanceof com.pablo.tenseicraft.entities.TownswomanNpcEntity w) {
                        int bottomY = topPos + GUI_HEIGHT - 24;
                        this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.worker.sheet_btn"), b -> { })
                                .bounds(rightColumnX, bottomY, 72, 18)
                                .tooltip(Tooltip.create(buildWorkerSheet(w)))
                                .build());
                        if (w.isReadyToPromote()) {
                            int rank = w.getWorkerRank();
                            ItemStack mat = new ItemStack(com.pablo.tenseicraft.worker.WorkerProgress.promotionItem(rank));
                            this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.worker.promote_btn",
                                            com.pablo.tenseicraft.worker.WorkerProgress.rankName(rank + 1)), b -> {
                                        ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_WORKER_PROMOTE);
                                    })
                                    .bounds(rightColumnX + 76, bottomY, 128, 18)
                                    .tooltip(Tooltip.create(Component.translatable("tenseicraft.worker.promote_tooltip",
                                            com.pablo.tenseicraft.worker.WorkerProgress.rankName(rank + 1),
                                            com.pablo.tenseicraft.items.WantedPosterItem.formatTencs(
                                                    com.pablo.tenseicraft.worker.WorkerProgress.promotionTencs(rank)),
                                            com.pablo.tenseicraft.worker.WorkerProgress.promotionItemCount(rank),
                                            mat.getHoverName(),
                                            com.pablo.tenseicraft.worker.WorkerProgress.levelCap(rank + 1))))
                                    .build());
                        }
                    }

                    if (!isDevoted && affinity >= 100) {
                        this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.worker.devotion_btn"), b -> {
                            ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_DEVOTION_PACT);
                        }).bounds(rightColumnX + 76, thirdRowY, 128, btnHeight)
                        .tooltip(Tooltip.create(Component.translatable("tenseicraft.worker.devotion_tooltip")))
                        .build());
                    } else if (isDevoted) {
                        this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.worker.baptism_btn"), b -> {
                            ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_MANA_BAPTISM);
                        }).bounds(rightColumnX + 76, thirdRowY, 128, btnHeight)
                        .tooltip(Tooltip.create(Component.translatable("tenseicraft.worker.baptism_tooltip")))
                        .build());
                    }
                }
            }
        }

        // 5. Guild Master specific: Register in Guild / View Quests
        if ("guild_master".equals(npcType) && (!usesTabs || !this.socialTab)) {
            Player localPlayer = Minecraft.getInstance().player;
            PlayerRpgData clientData = localPlayer != null ? localPlayer.getData(ModAttachments.PLAYER_RPG_DATA) : null;
            boolean isRegistered = clientData != null && clientData.isGuildRegistered();
            boolean isCriminal = clientData != null && clientData.getReputationScore() < 0;

            int secondRowY = actionY + 24;

            if (!isRegistered && !isCriminal) {
                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.guild.register"), b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_REGISTER_GUILD);
                }).bounds(rightColumnX, secondRowY, 170, btnHeight)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.guild.register.tooltip")))
                .build());
            } else if (isRegistered) {
                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.guild.quest_board"), b -> {
                    Minecraft.getInstance().setScreen(new RpgQuestsScreen(this));
                }).bounds(rightColumnX, secondRowY, 110, btnHeight)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.guild.quest_board.tooltip")))
                .build());

                if (!clientData.getRank().isMaxRank()) {
                    AdventurerRank nextRank = clientData.getRank().getNextRank();
                    int reqLvl = clientData.getCurrentMilestoneCap();
                    boolean ready = clientData.isAtMilestoneCap();
                    boolean needsExam = clientData.needsGuildExam();
                    Component btnLabel = needsExam
                            ? Component.translatable("tenseicraft.social.guild.take_exam")
                            : ready
                            ? Component.translatable("tenseicraft.social.guild.milestone_reached")
                            : Component.translatable("tenseicraft.social.guild.milestone_level", reqLvl);
                    Tooltip ascendTooltip = needsExam
                            ? Tooltip.create(Component.translatable("tenseicraft.social.guild.take_exam.tooltip", nextRank.getBadge()))
                            : Tooltip.create(Component.translatable("tenseicraft.social.guild.ascend.tooltip",
                                    nextRank.getBadge(), reqLvl, clientData.getRpgLevel()));
                    this.addRenderableWidget(Button.builder(btnLabel, b -> {
                        ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_GUILD_ASCEND);
                        if (needsExam) {
                            this.onClose();
                        }
                    }).bounds(rightColumnX + 114, secondRowY, 100, btnHeight)
                    .tooltip(ascendTooltip)
                    .build());
                }

                // Ranking de Aventureros e Intendencia del Gremio
                int guildRowY = actionY + 48;
                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.guild.ranking"), b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_GUILD_RANKING);
                }).bounds(rightColumnX, guildRowY, 104, btnHeight)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.guild.ranking.tooltip")))
                .build());
                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.guild.shop"), b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_GUILD_SHOP);
                }).bounds(rightColumnX + 110, guildRowY, 104, btnHeight)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.guild.shop.tooltip")))
                .build());

                if (companionReadyToAscend) {
                    int thirdRowY = actionY + 72;
                    this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.guild.ascend_companion"), b -> {
                        ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_GUILD_ASCEND_COMPANION);
                    }).bounds(rightColumnX, thirdRowY, 150, btnHeight)
                    .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.guild.ascend_companion.tooltip")))
                    .build());
                }
            }
        }

        // 6. Alice specific: Start Quest / Show Progress / Claim Reward
        if ("alice".equals(npcType) && (!usesTabs || !this.socialTab)) {
            Player localPlayer = Minecraft.getInstance().player;
            PlayerRpgData clientData = localPlayer != null ? localPlayer.getData(ModAttachments.PLAYER_RPG_DATA) : null;
            boolean combatTrialDone = clientData != null && clientData.isAliceCombatTrialCompleted();
            boolean redfoxTrialDone = clientData != null && clientData.isRedfoxCombatTrialCompleted();
            boolean isRankD = clientData != null && clientData.getRank().getIndex() >= AdventurerRank.D.getIndex();
            boolean questActive = clientData != null && clientData.isAliceQuestActive();
            boolean questCompleted = clientData != null && clientData.isAliceQuestCompleted();
            boolean receivedSword = clientData != null && clientData.hasReceivedSpiritualSword();
            int kills = clientData != null ? clientData.getAliceDMonstersKilled() : 0;

            int secondRowY = actionY + 24;

            if (!receivedSword && !isRankD) {
                Button lockedBtn = Button.builder(Component.translatable("tenseicraft.social.alice.rank_d_locked"), b -> {})
                        .bounds(rightColumnX, secondRowY, 175, btnHeight)
                        .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.alice.rank_d_locked.tooltip")))
                        .build();
                lockedBtn.active = false;
                this.addRenderableWidget(lockedBtn);
            } else if (!receivedSword && !combatTrialDone) {
                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.alice.trial1_duel"), b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_ALICE_START_COMBAT_TRIAL);
                    this.onClose();
                }).bounds(rightColumnX, secondRowY, 175, btnHeight)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.alice.trial1_duel.tooltip")))
                .build());
            } else if (!receivedSword && !redfoxTrialDone) {
                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.alice.trial2_duel"), b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_ALICE_START_REDFOX_TRIAL);
                    this.onClose();
                }).bounds(rightColumnX, secondRowY, 175, btnHeight)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.alice.trial2_duel.tooltip")))
                .build());
            } else if (!questActive && !questCompleted) {
                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.alice.accept_quest"), b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_ALICE_START_QUEST);
                }).bounds(rightColumnX, secondRowY, 175, btnHeight)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.alice.accept_quest.tooltip")))
                .build());
            } else if (questActive && !questCompleted) {
                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.alice.quest_progress", kills), b -> {})
                .bounds(rightColumnX, secondRowY, 160, btnHeight)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.alice.quest_progress.tooltip")))
                .build());
            } else if (questCompleted && !receivedSword) {
                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.alice.claim_sword"), b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_ALICE_CLAIM_REWARD);
                }).bounds(rightColumnX, secondRowY, 170, btnHeight)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.alice.claim_sword.tooltip")))
                .build());
            } else if (receivedSword) {
                boolean hasSwordInInventory = false;
                if (localPlayer != null) {
                    if (localPlayer.getMainHandItem().getItem() instanceof SpiritualSwordItem
                            || localPlayer.getOffhandItem().getItem() instanceof SpiritualSwordItem) {
                        hasSwordInInventory = true;
                    } else {
                        for (ItemStack item : localPlayer.getInventory().items) {
                            if (!item.isEmpty() && item.getItem() instanceof SpiritualSwordItem) {
                                hasSwordInInventory = true;
                                break;
                            }
                        }
                    }
                }

                if (hasSwordInInventory) {
                    this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.alice.shop"), b -> {
                        Minecraft.getInstance().setScreen(new AliceTechniquesShopScreen(this));
                    }).bounds(rightColumnX, secondRowY, 95, btnHeight)
                    .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.alice.shop.tooltip")))
                    .build());

                    boolean shadowbladeUnlocked = isDevoted || affinity >= 50;
                    if (shadowbladeUnlocked) {
                        if (isHiredByPlayer) {
                            long totalSeconds = hireRemainingTicks / 20L;
                            long minutes = totalSeconds / 60L;
                            long seconds = totalSeconds % 60L;
                            String timeFormatted = String.format("%02d:%02d", minutes, seconds);
                            this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.alice.support_active_time", timeFormatted), b -> {})
                                    .bounds(rightColumnX + 99, secondRowY, 110, btnHeight)
                                    .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.alice.support_active.tooltip", timeFormatted)))
                                    .build());
                        } else {
                            this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.alice.support_hire_time"), b -> {
                                ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_ALICE_HIRE_SUPPORT);
                            }).bounds(rightColumnX + 99, secondRowY, 110, btnHeight)
                            .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.alice.support_hire.tooltip")))
                            .build());
                        }
                    } else {
                        this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.alice.support_locked"), b -> {})
                                .bounds(rightColumnX + 99, secondRowY, 110, btnHeight)
                                .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.alice.support_locked.tooltip")))
                                .build());
                    }
                } else {
                    // When player lost their sword: show Tienda (60), Apoyo (65), and Reemplazar (82)
                    this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.alice.shop"), b -> {
                        Minecraft.getInstance().setScreen(new AliceTechniquesShopScreen(this));
                    }).bounds(rightColumnX, secondRowY, 60, btnHeight)
                    .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.alice.shop.tooltip_short")))
                    .build());

                    boolean shadowbladeUnlocked = isDevoted || affinity >= 50;
                    if (shadowbladeUnlocked) {
                        if (isHiredByPlayer) {
                            long totalSeconds = hireRemainingTicks / 20L;
                            long minutes = totalSeconds / 60L;
                            long seconds = totalSeconds % 60L;
                            String timeFormatted = String.format("%02d:%02d", minutes, seconds);
                            this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.alice.support_active"), b -> {})
                                    .bounds(rightColumnX + 64, secondRowY, 65, btnHeight)
                                    .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.alice.support_active.tooltip_short", timeFormatted)))
                                    .build());
                        } else {
                            this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.alice.support_hire"), b -> {
                                ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_ALICE_HIRE_SUPPORT);
                            }).bounds(rightColumnX + 64, secondRowY, 65, btnHeight)
                            .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.alice.support_hire.tooltip_short")))
                            .build());
                        }
                    } else {
                        this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.alice.support_locked"), b -> {})
                                .bounds(rightColumnX + 64, secondRowY, 65, btnHeight)
                                .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.alice.support_locked.tooltip_short")))
                                .build());
                    }

                    this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.alice.replace_sword"), b -> {
                        ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_ALICE_BUY_REPLACEMENT_SWORD);
                    }).bounds(rightColumnX + 133, secondRowY, 82, btnHeight)
                    .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.alice.replace_sword.tooltip")))
                    .build());
                }
            }

            // Contratos de cacería de Alice (accesibles desde Rango D+, sin spoilers de Mirai ni del Cultista)
            if (receivedSword) {
                PlayerQuestData clientQuestData = localPlayer != null ? localPlayer.getData(ModAttachments.PLAYER_QUEST_DATA) : null;
                int thirdRowY = actionY + 48;

                // Misiones de Facción de Alice (todas las facciones accesibles desde Rango de Poder D+)
                boolean isRankDForAlice = checkData != null && checkData.getRank().getIndex() >= AdventurerRank.D.getIndex();
                if (isRankDForAlice) {
                    this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.alice.abyss_contracts"), b -> {
                        if (this.minecraft != null) {
                            this.minecraft.setScreen(new RpgQuestsScreen(this));
                        }
                    }).bounds(rightColumnX, thirdRowY, 214, btnHeight)
                    .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.alice.abyss_contracts.tooltip")))
                    .build());
                } else {
                    Button lockedAbyssBtn = Button.builder(Component.translatable("tenseicraft.social.alice.abyss_contracts_locked"), b -> {})
                            .bounds(rightColumnX, thirdRowY, 214, btnHeight)
                            .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.alice.abyss_contracts_locked.tooltip")))
                            .build();
                    lockedAbyssBtn.active = false;
                    this.addRenderableWidget(lockedAbyssBtn);
                }

                // Botón para Reroll Completo de la Espada Espiritual (25 Tencs) en la columna inferior izquierda
                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.alice.reroll"), b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_ALICE_REROLL_SOUL_BLADE);
                }).bounds(leftPos + 12, topPos + GUI_HEIGHT - 24, 104, 18)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.alice.reroll.tooltip")))
                .build());

                // Progresión de Escuadrón & Emblema de los Segadores (Mirai)
                boolean emblemUnlocked = clientData != null && clientData.isReaperEmblemUnlocked();
                boolean squadActive = clientQuestData != null && clientQuestData.isQuestActive("reaper_squad_voidborns");
                boolean squadDone = clientQuestData != null && (clientQuestData.isCompleted("reaper_squad_voidborns") || clientQuestData.isQuestClaimed("reaper_squad_voidborns"));
                int squadProg = clientQuestData != null ? clientQuestData.getProgress("reaper_squad_voidborns") : 0;

                boolean hasEmblemInInv = false;
                if (localPlayer != null) {
                    if (localPlayer.getOffhandItem().is(ModItems.REAPER_EMBLEM.get())) {
                        hasEmblemInInv = true;
                    } else {
                        for (ItemStack it : localPlayer.getInventory().items) {
                            if (!it.isEmpty() && it.is(ModItems.REAPER_EMBLEM.get())) {
                                hasEmblemInInv = true;
                                break;
                            }
                        }
                    }
                }

                if (!emblemUnlocked && !squadActive && !squadDone) {
                    this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.alice.squad_start"), b -> {
                        ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_ALICE_START_SQUAD_QUEST);
                    }).bounds(rightColumnX, topPos + GUI_HEIGHT - 24, 132, 18)
                    .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.alice.squad_start.tooltip")))
                    .build());
                } else if (!emblemUnlocked && squadActive && !squadDone) {
                    Button progBtn = Button.builder(Component.translatable("tenseicraft.social.alice.squad_progress", squadProg), b -> {})
                            .bounds(rightColumnX, topPos + GUI_HEIGHT - 24, 132, 18)
                            .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.alice.squad_progress.tooltip")))
                            .build();
                    progBtn.active = false;
                    this.addRenderableWidget(progBtn);
                } else if (!emblemUnlocked && squadDone) {
                    this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.alice.claim_emblem"), b -> {
                        ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_ALICE_CLAIM_EMBLEM);
                    }).bounds(rightColumnX, topPos + GUI_HEIGHT - 24, 132, 18)
                    .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.alice.claim_emblem.tooltip")))
                    .build());
                } else if (emblemUnlocked && !hasEmblemInInv) {
                    this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.alice.buy_emblem"), b -> {
                        ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_ALICE_BUY_EMBLEM);
                    }).bounds(rightColumnX, topPos + GUI_HEIGHT - 24, 132, 18)
                    .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.alice.buy_emblem.tooltip")))
                    .build());
                } else {
                    Button hasEmblemBtn = Button.builder(Component.translatable("tenseicraft.social.alice.emblem_owned"), b -> {})
                            .bounds(rightColumnX, topPos + GUI_HEIGHT - 24, 132, 18)
                            .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.alice.emblem_owned.tooltip")))
                            .build();
                    hasEmblemBtn.active = false;
                    this.addRenderableWidget(hasEmblemBtn);
                }
            }
        }

        // 7. Megu specific: Reforge, Blacksmith Shop & Buy Magic Anvil (unlocked only at Catastrophe max reforge)
        if ("megu".equals(npcType)) {
            Player localPlayer = Minecraft.getInstance().player;
            PlayerRpgData clientData = localPlayer != null ? localPlayer.getData(ModAttachments.PLAYER_RPG_DATA) : null;
            boolean anvilUnlocked = isDevoted || (clientData != null && clientData.isMeguAnvilUnlocked());
            int secondRowY = actionY + 24;
            int thirdRowY = actionY + 48;

            this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.megu.reforge"), b -> {
                ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_MEGU_REFORGE);
            }).bounds(rightColumnX, secondRowY, 102, btnHeight)
            .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.megu.reforge.tooltip")))
            .build());

            this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.megu.shop"), b -> {
                ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_MEGU_OPEN_SHOP);
            }).bounds(rightColumnX + 106, secondRowY, 104, btnHeight)
            .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.megu.shop.tooltip")))
            .build());

            if (anvilUnlocked) {
                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.megu.buy_anvil"), b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_MEGU_BUY_MAGIC_ANVIL);
                }).bounds(rightColumnX, thirdRowY, 210, btnHeight)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.megu.buy_anvil.tooltip")))
                .build());
            } else {
                Button lockedBtn = Button.builder(Component.translatable("tenseicraft.social.megu.anvil_locked"), b -> {})
                        .bounds(rightColumnX, thirdRowY, 210, btnHeight)
                        .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.megu.anvil_locked.tooltip_max")))
                        .build();
                lockedBtn.active = false;
                this.addRenderableWidget(lockedBtn);
            }
        }

        // 8. Reimu specific: Rematch Challenge
        if ("reimu".equals(npcType)) {
            int secondRowY = actionY + 24;
            this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.reimu.rematch"), b -> {
                ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_REIMU_CHALLENGE);
                this.onClose();
            }).bounds(rightColumnX, secondRowY, 150, btnHeight)
            .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.reimu.rematch.tooltip")))
            .build());
        }

        // 9. Redfox specific: Primordial Fury Training
        if ("redfox".equals(npcType) && checkData != null && checkData.isAliceSentToRedfox()) {
            int secondRowY = actionY + 24;
            if (!checkData.isPrimordialFuryTrained()) {
                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.redfox.train"), b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_REDFOX_TRAIN_PRIMORDIAL_FURY);
                }).bounds(rightColumnX, secondRowY, 175, btnHeight)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.redfox.train.tooltip")))
                .build());
            } else {
                Button masteredBtn = Button.builder(Component.translatable("tenseicraft.social.redfox.mastered"), b -> {})
                        .bounds(rightColumnX, secondRowY, 175, btnHeight)
                        .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.redfox.mastered.tooltip")))
                        .build();
                masteredBtn.active = false;
                this.addRenderableWidget(masteredBtn);
            }
        }

        // 10. Elder Wizard specific: Court Mages Initiation Trial -> Receive Personal Grimoire & Junior Magic Knight rank at Power Rank D+
        if ("elder_wizard".equals(npcType) && (!usesTabs || !this.socialTab)) {
            int secondRowY = actionY + 24;
            boolean alreadyHasGrimoire = isDevoted || (checkData != null && checkData.hasCourtGrimoire());
            boolean meetsRankD = rankIndex >= AdventurerRank.D.getIndex()
                    || (checkData != null && checkData.getRank().getIndex() >= AdventurerRank.D.getIndex());
            PlayerQuestData qData = localPlayerCheck != null
                    ? localPlayerCheck.getData(ModAttachments.PLAYER_QUEST_DATA)
                    : null;
            boolean trialActive = qData != null && qData.isQuestActive("court_magic_initiation");
            boolean trialPassed = qData != null && (qData.isCompleted("court_magic_initiation") || qData.isQuestClaimed("court_magic_initiation"));
            // Portador de un grimorio especial: su prueba es el duelo con Erika
            boolean specialTrialDone = qData != null && (qData.isCompleted(CourtProgress.Q_ERIKA_SPECIAL_TRIAL)
                    || qData.isQuestClaimed(CourtProgress.Q_ERIKA_SPECIAL_TRIAL));
            boolean specialTrialActive = qData != null && !specialTrialDone
                    && qData.isQuestActive(CourtProgress.Q_ERIKA_SPECIAL_TRIAL);
            trialPassed = trialPassed || specialTrialDone;

            if (alreadyHasGrimoire) {
                boolean mantleAwarded = checkData != null && checkData.isCourtMantleAwarded();
                boolean rogueActive = qData != null && qData.isQuestActive("court_rogue_mage_hunt");
                boolean rogueDone = qData != null && (qData.isCompleted("court_rogue_mage_hunt") || qData.isQuestClaimed("court_rogue_mage_hunt"));

                boolean firstMissionsActive = qData != null && qData.isQuestActive(CourtProgress.Q_FIRST_MISSIONS);
                if (mantleAwarded && firstMissionsActive && qData.isCompleted(CourtProgress.Q_FIRST_MISSIONS)) {
                    this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.elder_wizard.ascend"), b -> {
                        ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_ELDER_WIZARD_ASCEND);
                    }).bounds(rightColumnX, secondRowY, 210, btnHeight)
                    .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.elder_wizard.ascend.tooltip")))
                    .build());
                } else if (mantleAwarded && firstMissionsActive) {
                    Button progBtn = Button.builder(Component.translatable("tenseicraft.social.elder_wizard.first_missions",
                                    qData.getProgress(CourtProgress.Q_FIRST_MISSIONS), CourtProgress.CONTRACTS_FOR_ASCENSION), b -> {})
                            .bounds(rightColumnX, secondRowY, 210, btnHeight)
                            .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.elder_wizard.first_missions.tooltip")))
                            .build();
                    progBtn.active = false;
                    this.addRenderableWidget(progBtn);
                } else if (mantleAwarded && qData != null && qData.isQuestActive(CourtProgress.Q_ERIKA_REMATCH)) {
                    Button rivalBtn = Button.builder(Component.translatable("tenseicraft.social.elder_wizard.rematch"), b -> {})
                            .bounds(rightColumnX, secondRowY, 210, btnHeight)
                            .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.elder_wizard.rematch.tooltip",
                                    CourtProgress.RIVAL_DUEL_RANK.getName())))
                            .build();
                    rivalBtn.active = false;
                    this.addRenderableWidget(rivalBtn);
                } else if (mantleAwarded) {
                    boolean intermediate = CourtProgress.isIntermediate(qData);
                    Button doneBtn = Button.builder(Component.translatable(intermediate
                                    ? "tenseicraft.social.elder_wizard.knight_intermediate"
                                    : "tenseicraft.social.elder_wizard.knight_official"), b -> {})
                            .bounds(rightColumnX, secondRowY, 210, btnHeight)
                            .tooltip(Tooltip.create(Component.translatable(intermediate
                                    ? "tenseicraft.social.elder_wizard.knight_intermediate.tooltip"
                                    : "tenseicraft.social.elder_wizard.knight_official.tooltip")))
                            .build();
                    doneBtn.active = false;
                    this.addRenderableWidget(doneBtn);
                } else if (rogueDone || CourtProgress.antiMagicMantleReady(checkData, qData)) {
                    this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.elder_wizard.claim_mantle"), b -> {
                        ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_ELDER_WIZARD_CLAIM_MANTLE);
                    }).bounds(rightColumnX, secondRowY, 210, btnHeight)
                    .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.elder_wizard.claim_mantle.tooltip")))
                    .build());
                } else if (rogueActive) {
                    Button huntingBtn = Button.builder(Component.translatable("tenseicraft.social.elder_wizard.rogue_in_progress"), b -> {})
                            .bounds(rightColumnX, secondRowY, 210, btnHeight)
                            .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.elder_wizard.rogue_in_progress.tooltip")))
                            .build();
                    huntingBtn.active = false;
                    this.addRenderableWidget(huntingBtn);
                } else {
                    this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.elder_wizard.start_rogue_hunt"), b -> {
                        ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_ELDER_WIZARD_START_ROGUE_HUNT);
                    }).bounds(rightColumnX, secondRowY, 210, btnHeight)
                    .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.elder_wizard.start_rogue_hunt.tooltip")))
                    .build());
                }
            } else if (meetsRankD) {
                if (qData != null && qData.isQuestActive(CourtProgress.Q_ERIKA_TRIAL)) {
                    Button rejectedBtn = Button.builder(Component.translatable("tenseicraft.social.elder_wizard.rejected"), b -> {})
                            .bounds(rightColumnX, secondRowY, 195, btnHeight)
                            .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.elder_wizard.rejected.tooltip")))
                            .build();
                    rejectedBtn.active = false;
                    this.addRenderableWidget(rejectedBtn);
                } else if (specialTrialActive) {
                    Button duelBtn = Button.builder(Component.translatable("tenseicraft.social.elder_wizard.special_trial"), b -> {})
                            .bounds(rightColumnX, secondRowY, 195, btnHeight)
                            .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.elder_wizard.special_trial.tooltip")))
                            .build();
                    duelBtn.active = false;
                    this.addRenderableWidget(duelBtn);
                } else if (specialTrialDone) {
                    this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.elder_wizard.join_special"), b -> {
                        ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_ELDER_WIZARD_RECEIVE_GRIMOIRE);
                    }).bounds(rightColumnX, secondRowY, 195, btnHeight)
                    .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.elder_wizard.join_special.tooltip")))
                    .build());
                } else if (trialPassed) {
                    this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.elder_wizard.receive_grimoire"), b -> {
                        ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_ELDER_WIZARD_RECEIVE_GRIMOIRE);
                    }).bounds(rightColumnX, secondRowY, 195, btnHeight)
                    .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.elder_wizard.receive_grimoire.tooltip")))
                    .build());
                } else if (trialActive) {
                    Button inProgBtn = Button.builder(Component.translatable("tenseicraft.social.elder_wizard.trial_in_progress"), b -> {})
                            .bounds(rightColumnX, secondRowY, 195, btnHeight)
                            .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.elder_wizard.trial_in_progress.tooltip")))
                            .build();
                    inProgBtn.active = false;
                    this.addRenderableWidget(inProgBtn);
                } else {
                    // Con un grimorio propio (Tomper / Croaky) no hay iniciación: solo el examen de combate con Erika
                    boolean specialHolder = localPlayerCheck != null
                            && com.pablo.tenseicraft.magic.SpecialGrimoireHelper.hasSpecialGrimoire(localPlayerCheck);
                    String startKey = specialHolder ? "tenseicraft.social.elder_wizard.start_special" : "tenseicraft.social.elder_wizard.start_trial";
                    this.addRenderableWidget(Button.builder(Component.translatable(startKey), b -> {
                        ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_ELDER_WIZARD_START_INITIATION);
                    }).bounds(rightColumnX, secondRowY, 195, btnHeight)
                    .tooltip(Tooltip.create(Component.translatable(startKey + ".tooltip")))
                    .build());
                }
            } else {
                Button lockedBtn = Button.builder(Component.translatable("tenseicraft.social.elder_wizard.grimoire_locked"), b -> {})
                        .bounds(rightColumnX, secondRowY, 195, btnHeight)
                        .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.elder_wizard.grimoire_locked.tooltip")))
                        .build();
                lockedBtn.active = false;
                this.addRenderableWidget(lockedBtn);
            }

            // Encargos de Facción: Magos Fugitivos (Iron's Spells Rango A)
            int thirdRowY = actionY + 48;
            // Orden del Eclipse: la carta urgente del Hechicero (Caballero Intermedio, aliado de Erika)
            boolean showBreach = alreadyHasGrimoire && CourtProgress.isIntermediate(qData)
                    && CourtProgress.isErikaAlly(qData) && !CourtProgress.eclipseDone(qData);
            int fugitivesWidth = showBreach ? 103 : 210;
            if (showBreach) {
                boolean ready = CourtProgress.eclipseReady(checkData, qData);
                boolean carrying = qData != null && (qData.isQuestActive(CourtProgress.Q_ECLIPSE_LETTER)
                        || qData.isQuestActive(CourtProgress.Q_ECLIPSE_INVASION));
                String eclipseKey = !ready ? "tenseicraft.social.elder_wizard.eclipse_locked"
                        : carrying ? "tenseicraft.social.elder_wizard.eclipse_active"
                        : "tenseicraft.social.elder_wizard.eclipse";
                Button eclipseBtn = Button.builder(Component.translatable(eclipseKey), b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_ELDER_WIZARD_VOID_BREACH);
                }).bounds(rightColumnX + 107, thirdRowY, 103, btnHeight)
                .tooltip(Tooltip.create(Component.translatable(eclipseKey + ".tooltip",
                        CourtProgress.ECLIPSE_RANK.getName())))
                .build();
                eclipseBtn.active = ready;
                this.addRenderableWidget(eclipseBtn);
            }
            if (meetsRankD) {
                this.addRenderableWidget(Button.builder(Component.translatable(showBreach
                        ? "tenseicraft.social.elder_wizard.fugitives_short"
                        : "tenseicraft.social.elder_wizard.fugitives"), b -> {
                    if (this.minecraft != null) {
                        this.minecraft.setScreen(new RpgQuestsScreen(this));
                    }
                }).bounds(rightColumnX, thirdRowY, fugitivesWidth, btnHeight)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.elder_wizard.fugitives.tooltip")))
                .build());
            } else {
                Button fugitiveLocked = Button.builder(Component.translatable("tenseicraft.social.elder_wizard.fugitives_locked"), b -> {})
                        .bounds(rightColumnX, thirdRowY, fugitivesWidth, btnHeight)
                        .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.elder_wizard.fugitives_locked.tooltip")))
                        .build();
                fugitiveLocked.active = false;
                this.addRenderableWidget(fugitiveLocked);
            }
        }

        // 11. Captain Mirai specific: Recruit into Squad, Sub-Lieutenant promotion, Void Invasion Rewards, Return
        if ("mirai".equals(npcType)) {
            int secondRowY = actionY + 24;
            int thirdRowY = actionY + 48;
            boolean recruited = checkData != null && checkData.isMiraiRecruited();
            boolean subLt = checkData != null && checkData.isMiraiSubLieutenant();
            boolean awakened = isDevoted || (checkData != null && MiraiCaptainNpcEntity.hasAwakenedSwordOrPrimordial(localPlayerCheck, checkData));
            int pendingInv = Math.max(vassalRank, checkData != null ? checkData.getPendingInvasionReports() : 0);

            if (!recruited) {
                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.mirai.recruit"), b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_MIRAI_RECRUIT);
                }).bounds(rightColumnX, secondRowY, 206, btnHeight)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.mirai.recruit.tooltip")))
                .build());
            } else if (!subLt && awakened) {
                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.mirai.promote_sub_lt"), b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_MIRAI_PROMOTE_SUB_LT);
                }).bounds(rightColumnX, secondRowY, 206, btnHeight)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.mirai.promote_sub_lt.tooltip")))
                .build());
            } else if (!subLt) {
                Button waitBtn = Button.builder(Component.translatable("tenseicraft.social.mirai.sub_lt_locked"), b -> {})
                        .bounds(rightColumnX, secondRowY, 206, btnHeight)
                        .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.mirai.sub_lt_locked.tooltip")))
                        .build();
                waitBtn.active = false;
                this.addRenderableWidget(waitBtn);
            } else {
                Button maxBtn = Button.builder(Component.translatable("tenseicraft.social.mirai.sub_lt_done"), b -> {})
                        .bounds(rightColumnX, secondRowY, 206, btnHeight)
                        .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.mirai.sub_lt_done.tooltip")))
                        .build();
                maxBtn.active = false;
                this.addRenderableWidget(maxBtn);
            }

            // Misión de rango B: el asedio del Cultista a Ciudad Vega
            if (recruited) {
                PlayerQuestData miraiQuests = localPlayerCheck != null ? localPlayerCheck.getData(ModAttachments.PLAYER_QUEST_DATA) : null;
                boolean cultistClaimed = (miraiQuests != null && miraiQuests.isQuestClaimed("alice_cultist_hunt"))
                        || (checkData != null && checkData.hasDefeatedCultistBoss());
                if (!cultistClaimed) {
                    boolean rankB = checkData != null && checkData.getRank().getIndex() >= AdventurerRank.B.getIndex();
                    boolean active = miraiQuests != null && miraiQuests.isQuestActive("alice_cultist_hunt");
                    String key = !rankB ? "tenseicraft.social.mirai.cultist_locked"
                            : active ? "tenseicraft.social.mirai.cultist_active"
                            : "tenseicraft.social.mirai.cultist";
                    Button cultistBtn = Button.builder(Component.translatable(key), b -> {
                        ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_MIRAI_CULTIST);
                    }).bounds(rightColumnX, actionY + 72, 130, btnHeight)
                    .tooltip(Tooltip.create(Component.translatable(key + ".tooltip")))
                    .build();
                    cultistBtn.active = rankB;
                    this.addRenderableWidget(cultistBtn);
                }
            }

            if (pendingInv > 0) {
                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.mirai.claim_invasions", pendingInv), b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_MIRAI_CLAIM_INVASIONS);
                }).bounds(rightColumnX, thirdRowY, 126, btnHeight)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.mirai.claim_invasions.tooltip", pendingInv)))
                .build());

                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.mirai.return_short"), b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_MIRAI_RETURN_WORLD);
                    this.onClose();
                }).bounds(rightColumnX + 130, thirdRowY, 76, btnHeight)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.mirai.return.tooltip")))
                .build());
            } else {
                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.mirai.return"), b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_MIRAI_RETURN_WORLD);
                    this.onClose();
                }).bounds(rightColumnX, thirdRowY, 206, btnHeight)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.mirai.return.tooltip")))
                .build());
            }
        } else if ("shadow_frog".equals(npcType) || "tomper".equals(npcType)) {
            // Patronos de magia temprana (Croaky / Tomper): su favor por pasos y, Tomper, sanar
            int row1Y = actionY;
            int row2Y = actionY + 26;
            boolean tomper = "tomper".equals(npcType);
            int state = this.skinVariant;
            boolean finished = state == com.pablo.tenseicraft.quests.PatronFavorQuests.STATE_DONE
                    || state == com.pablo.tenseicraft.quests.PatronFavorQuests.STATE_BLOCKED;
            int interact = tomper ? NpcDialogueActionPayload.ACTION_TOMPER_TRIAL : NpcDialogueActionPayload.ACTION_FROG_INTERACT;
            int startTrial = tomper ? NpcDialogueActionPayload.ACTION_TOMPER_START_TRIAL : NpcDialogueActionPayload.ACTION_FROG_START_TRIAL;
            int chat = tomper ? NpcDialogueActionPayload.ACTION_TOMPER_CHAT : NpcDialogueActionPayload.ACTION_FROG_CHAT;

            if (!finished) {
                String stateId = switch (state) {
                    case com.pablo.tenseicraft.quests.PatronFavorQuests.STATE_GATHER -> "gather";
                    case com.pablo.tenseicraft.quests.PatronFavorQuests.STATE_GATHER_READY -> "gather_ready";
                    case com.pablo.tenseicraft.quests.PatronFavorQuests.STATE_TRIAL -> "trial";
                    case com.pablo.tenseicraft.quests.PatronFavorQuests.STATE_RETURN -> "return";
                    default -> "offer";
                };
                String btnKey = "tenseicraft.social.patron.btn." + stateId;
                String tipKey = btnKey + "." + (tomper ? "tomper" : "croaky");
                boolean goToArena = state == com.pablo.tenseicraft.quests.PatronFavorQuests.STATE_TRIAL;
                this.addRenderableWidget(Button.builder(Component.translatable(btnKey), b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, goToArena ? startTrial : interact);
                    if (goToArena) this.onClose();
                }).bounds(rightColumnX, row1Y, 206, btnHeight)
                .tooltip(Tooltip.create(Component.translatable(tipKey)))
                .build());
            } else if (tomper) {
                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.tomper.btn_heal"), b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_TOMPER_HEAL);
                }).bounds(rightColumnX, row1Y, 206, btnHeight)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.tomper.btn_heal.tooltip")))
                .build());
            } else {
                Button doneBtn = Button.builder(Component.translatable(state == com.pablo.tenseicraft.quests.PatronFavorQuests.STATE_DONE
                                ? "tenseicraft.social.frog.btn_done" : "tenseicraft.social.patron.btn.blocked"), b -> {})
                        .bounds(rightColumnX, row1Y, 206, btnHeight)
                        .build();
                doneBtn.active = false;
                this.addRenderableWidget(doneBtn);
            }

            this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.master.btn_commission"), b -> {
                ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_MASTER_COMMISSION);
            }).bounds(rightColumnX, row2Y, 101, btnHeight)
            .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.master.btn_commission.tooltip")))
            .build());

            this.addRenderableWidget(Button.builder(Component.translatable(tomper
                    ? "tenseicraft.social.tomper.btn_chat" : "tenseicraft.social.frog.btn_chat"), b -> {
                ModNetworking.sendNpcDialogueAction(entityId, chat);
            }).bounds(rightColumnX + 105, row2Y, 101, btnHeight)
            .build());
        } else if ("wind_master".equals(npcType)) {
            int row2Y = actionY + 24;
            boolean hasDash = this.isStaying;
            boolean defeatedDuel = this.workerStatus == 1;

            if (!hasDash && defeatedDuel) {
                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.kaelen.btn_learn_dash"), b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_KAELEN_LEARN_DASH);
                }).bounds(rightColumnX, row2Y, 102, btnHeight)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.kaelen.btn_learn_dash.tooltip")))
                .build());
            } else {
                String duelKey = hasDash ? "tenseicraft.social.kaelen.btn_rematch" : "tenseicraft.social.kaelen.btn_duel";
                this.addRenderableWidget(Button.builder(Component.translatable(duelKey), b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_KAELEN_DUEL);
                    this.onClose();
                }).bounds(rightColumnX, row2Y, 102, btnHeight)
                .tooltip(Tooltip.create(Component.translatable(duelKey + ".tooltip")))
                .build());
            }

            if (isHiredByPlayer) {
                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.story_companion.btn_dismiss"), b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_STORY_DISMISS);
                }).bounds(rightColumnX + 106, row2Y, 100, btnHeight)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.story_companion.btn_dismiss.tooltip")))
                .build());
            } else if (!isHired) {
                boolean canRecruit = affinity >= 50;
                Button recBtn = Button.builder(Component.translatable("tenseicraft.story_companion.btn_recruit"), b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_STORY_RECRUIT);
                }).bounds(rightColumnX + 106, row2Y, 100, btnHeight)
                .tooltip(Tooltip.create(Component.translatable(canRecruit
                        ? "tenseicraft.story_companion.btn_recruit.tooltip"
                        : "tenseicraft.story_companion.btn_recruit_locked.tooltip")))
                .build();
                recBtn.active = canRecruit;
                this.addRenderableWidget(recBtn);
            }

            int row3Y = actionY + 48;
            this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.master.btn_commission"), b -> {
                ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_MASTER_COMMISSION);
            }).bounds(rightColumnX, row3Y, 206, btnHeight)
            .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.master.btn_commission.tooltip")))
            .build());
        } else if ("erika".equals(npcType)) {
            int row2Y = actionY + 24;
            if (isHiredByPlayer) {
                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.story_companion.btn_dismiss"), b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_STORY_DISMISS);
                }).bounds(rightColumnX, row2Y, 160, btnHeight)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.story_companion.btn_dismiss.tooltip")))
                .build());
            } else if (!isHired) {
                boolean canRecruit = affinity >= 50;
                Button recBtn = Button.builder(Component.translatable("tenseicraft.story_companion.btn_recruit"), b -> {
                    ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_STORY_RECRUIT);
                }).bounds(rightColumnX, row2Y, 160, btnHeight)
                .tooltip(Tooltip.create(Component.translatable(canRecruit
                        ? "tenseicraft.story_companion.btn_recruit.tooltip"
                        : "tenseicraft.story_companion.btn_recruit_locked.tooltip")))
                .build();
                recBtn.active = canRecruit;
                this.addRenderableWidget(recBtn);
            }
        } else if ("alchemist".equals(npcType)) {
            int row2Y = actionY + 24;
            this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.alchemist.shop_btn"), b -> {
                ModNetworking.sendNpcDialogueAction(entityId, NpcDialogueActionPayload.ACTION_ALCHEMIST_SHOP);
                this.onClose();
            }).bounds(rightColumnX, row2Y, 170, btnHeight)
            .tooltip(Tooltip.create(Component.translatable("tenseicraft.social.alchemist.shop_tooltip")))
            .build());
        }

        // Close / Farewell button
        this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.social.farewell"), b -> {
            this.onClose();
        }).bounds(leftPos + GUI_WIDTH - 85, topPos + GUI_HEIGHT - 24, 75, 18).build());
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        // Intencionalmente vacío para evitar processBlurEffect de Minecraft 1.21
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        // Oscurecer el fondo sin shader de desenfoque
        guiGraphics.fill(0, 0, this.width, this.height, 0xB0080A12);

        // 1. Background Frames (MCA / Dark RPG style)
        renderBackgroundFrames(guiGraphics);

        // 2. 3D Model of the NPC
        renderNpcPortrait(guiGraphics, mouseX, mouseY);

        // 3. NPC Name, Title and Rank
        renderNpcHeader(guiGraphics);

        // 4. Affinity Hearts Bar (MCA Style)
        renderAffinityHearts(guiGraphics);

        // 5. Dialogue Speech Bubble
        renderDialogueBubble(guiGraphics);

        // 6. Render interactive action buttons on top
        super.render(guiGraphics, mouseX, mouseY, partialTick);
    }

    private void renderBackgroundFrames(GuiGraphics guiGraphics) {
        // Main panel
        guiGraphics.fillGradient(leftPos, topPos, leftPos + GUI_WIDTH, topPos + GUI_HEIGHT, 0xF212141F, 0xF21A1E2C);
        guiGraphics.renderOutline(leftPos, topPos, GUI_WIDTH, GUI_HEIGHT, 0xFFD4AF37);
        guiGraphics.renderOutline(leftPos + 2, topPos + 2, GUI_WIDTH - 4, GUI_HEIGHT - 4, 0xFF35394A);

        // Separator between portrait and dialogue
        guiGraphics.vLine(leftPos + 108, topPos + 8, topPos + GUI_HEIGHT - 8, 0xFF4A4E65);
    }

    private void renderNpcPortrait(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        int pX1 = leftPos + 12;
        int pY1 = topPos + 12;
        int pX2 = leftPos + 98;
        int pY2 = topPos + 140;

        net.minecraft.resources.ResourceLocation portraitLoc = resolvePortraitTexture(this.npcType);
        if (portraitLoc != null) {
            // Marco cuadrado 86x86 (84x84 interior, proporción 1:1 estilo RPG/Terraria)
            int sqY1 = topPos + 14;
            int sqY2 = sqY1 + (pX2 - pX1);
            guiGraphics.fillGradient(pX1, sqY1, pX2, sqY2, 0xF00B0D14, 0xF8101420);
            int innerX = pX1 + 1;
            int innerY = sqY1 + 1;
            int innerSize = (pX2 - pX1) - 2;
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
            guiGraphics.blit(portraitLoc, innerX, innerY, innerSize, innerSize, 0.0F, 0.0F, 84, 84, 84, 84);
            com.mojang.blaze3d.systems.RenderSystem.disableBlend();
            guiGraphics.renderOutline(pX1, sqY1, pX2 - pX1, sqY2 - sqY1, 0xFFD4AF37);
            return;
        }

        guiGraphics.fillGradient(pX1, pY1, pX2, pY2, 0xF00B0D14, 0xF8101420);
        guiGraphics.renderOutline(pX1, pY1, pX2 - pX1, pY2 - pY1, 0xFF555A70);

        if (cachedEntity != null) {
            Component oldName = cachedEntity.getCustomName();
            boolean oldVisible = cachedEntity.isCustomNameVisible();
            try {
                cachedEntity.setCustomName(null);
                cachedEntity.setCustomNameVisible(false);
                InventoryScreen.renderEntityInInventoryFollowsMouse(
                        guiGraphics,
                        pX1, pY1, pX2, pY2,
                        46, 0.0625f,
                        mouseX, mouseY,
                        cachedEntity
                );
            } finally {
                cachedEntity.setCustomName(oldName);
                cachedEntity.setCustomNameVisible(oldVisible);
            }
        }
    }

    @javax.annotation.Nullable
    private static net.minecraft.resources.ResourceLocation resolvePortraitTexture(String npcType) {
        if (npcType == null || npcType.isEmpty()) return null;
        String safe = npcType.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "");
        if (safe.isEmpty()) return null;
        net.minecraft.resources.ResourceLocation loc = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                com.pablo.tenseicraft.TenseiCraftMod.MOD_ID, "textures/gui/portraits/" + safe + ".png");
        boolean exists = PORTRAIT_CACHE.computeIfAbsent(safe,
                k -> Minecraft.getInstance().getResourceManager().getResource(loc).isPresent());
        return exists ? loc : null;
    }

    private void renderNpcHeader(GuiGraphics guiGraphics) {
        // Name & Title
        int textX = leftPos + 120;
        int textY = topPos + 14;

        String cleanName = resolveNpcName(npcName, npcType);
        drawFitted(guiGraphics, HEADER_MAX_W, Component.literal("§6§l" + cleanName), textX, textY, 0xFFFFFFFF, true);

        if ("adventurer".equals(npcType)) {
            AdventurerRank rank = AdventurerRank.fromIndex(rankIndex);
            Component header = Component.literal("§7").append(Component.translatable("tenseicraft.social.npc_type_adventurer")).append(" | ").append(rank.getBadge());
            if (this.minecraft != null && this.minecraft.level != null
                    && this.minecraft.level.getEntity(entityId) instanceof com.pablo.tenseicraft.entities.AdventurerNpcEntity adv) {
                header = header.copy().append(Component.literal(" §7| ")).append(adv.getAdventurerClass().displayName());
                if (adv.getGuildTier() > 0) {
                    header = header.copy().append(Component.literal(" §7| "))
                            .append(com.pablo.tenseicraft.guild.GuildMineralTier.title(adv.getGuildTier()));
                }
            }
            drawFitted(guiGraphics, HEADER_MAX_W, header, textX, textY + 11, 0xFFAAAAAA, false);
        } else if ("guild_master".equals(npcType)) {
            drawFitted(guiGraphics, HEADER_MAX_W, Component.translatable("tenseicraft.social.npc_title.guild_master"), textX, textY + 11, 0xFFFFAA00, false);
        } else if ("alice".equals(npcType)) {
            drawFitted(guiGraphics, HEADER_MAX_W, Component.translatable("tenseicraft.social.npc_title.alice"), textX, textY + 11, 0xFFDA70D6, false);
        } else if ("megu".equals(npcType)) {
            drawFitted(guiGraphics, HEADER_MAX_W, Component.translatable("tenseicraft.social.npc_title.megu"), textX, textY + 11, 0xFFFFAA00, false);
        } else if ("reimu".equals(npcType)) {
            drawFitted(guiGraphics, HEADER_MAX_W, Component.translatable("tenseicraft.social.npc_title.reimu"), textX, textY + 11, 0xFFFF5555, false);
        } else if ("redfox".equals(npcType)) {
            drawFitted(guiGraphics, HEADER_MAX_W, Component.translatable("tenseicraft.social.npc_title.redfox"), textX, textY + 11, 0xFFE0E0E0, false);
        } else if ("elder_wizard".equals(npcType)) {
            drawFitted(guiGraphics, HEADER_MAX_W, Component.translatable("tenseicraft.social.npc_title.elder_wizard"), textX, textY + 11, 0xFFCC66FF, false);
        } else if ("world_traveler".equals(npcType)) {
            drawFitted(guiGraphics, HEADER_MAX_W,
                    Component.translatable("tenseicraft.social.npc_title.world_traveler")
                            .append(Component.literal(" | "))
                            .append(AdventurerRank.A.getBadge()),
                    textX, textY + 11, 0xFF55DDFF, false);
        } else if ("mirai".equals(npcType)) {
            drawFitted(guiGraphics, HEADER_MAX_W, Component.translatable("tenseicraft.social.npc_title.mirai"), textX, textY + 11, 0xFF55FFFF, false);
        } else if ("shadow_frog".equals(npcType)) {
            drawFitted(guiGraphics, HEADER_MAX_W, Component.translatable("tenseicraft.social.npc_title.shadow_frog"), textX, textY + 11, 0xFFC084FC, false);
        } else if ("tomper".equals(npcType)) {
            drawFitted(guiGraphics, HEADER_MAX_W, Component.translatable("tenseicraft.social.npc_title.tomper"), textX, textY + 11, 0xFFF4A8D4, false);
        } else if ("wind_master".equals(npcType)) {
            AdventurerRank kRank = AdventurerRank.fromIndex(rankIndex);
            drawFitted(guiGraphics, HEADER_MAX_W,
                    Component.translatable("tenseicraft.social.npc_title.wind_master")
                            .append(Component.literal(" | "))
                            .append(kRank.getBadge()),
                    textX, textY + 11, 0xFF34D399, false);
        } else if ("erika".equals(npcType)) {
            AdventurerRank eRank = AdventurerRank.fromIndex(rankIndex);
            drawFitted(guiGraphics, HEADER_MAX_W,
                    Component.translatable("tenseicraft.social.npc_title.erika")
                            .append(Component.literal(" | "))
                            .append(eRank.getBadge()),
                    textX, textY + 11, 0xFFF472B6, false);
        } else if ("alchemist".equals(npcType)) {
            drawFitted(guiGraphics, HEADER_MAX_W,
                    Component.translatable("tenseicraft.social.npc_title.alchemist"),
                    textX, textY + 11, 0xFF34D399, false);
        } else if ("villager".equals(npcType)) {
            drawFitted(guiGraphics, HEADER_MAX_W, Component.literal("§e").append(Component.translatable("tenseicraft.social.npc_type_villager")), textX, textY + 11, 0xFFAAAAAA, false);
        } else {
            if (isDevoted) {
                String rankKey = switch (vassalRank) {
                    case 4 -> "tenseicraft.social.vassal.rank_4";
                    case 3 -> "tenseicraft.social.vassal.rank_3";
                    case 2 -> "tenseicraft.social.vassal.rank_2";
                    default -> "tenseicraft.social.vassal.rank_1";
                };
                drawFitted(guiGraphics, HEADER_MAX_W, Component.translatable(rankKey).append(workerHeaderSuffix()), textX, textY + 11, 0xFFFFAA00, false);
            } else {
                drawFitted(guiGraphics, HEADER_MAX_W, Component.literal("§e").append(Component.translatable("tenseicraft.social.npc_title.townswoman")).append(workerHeaderSuffix()), textX, textY + 11, 0xFFAAAAAA, false);
            }
        }
    }

    /** Marcador: el ancho disponible se calcula desde x hasta el borde derecho del panel. */
    private static final int HEADER_MAX_W = -1;

    /** Dibuja el texto encogiéndolo para que no se salga del panel (hasta 60 %; si aún no cabe, se recorta). */
    private void drawFitted(GuiGraphics g, int maxW, Component text, int x, int y, int color, boolean shadow) {
        int avail = maxW > 0 ? maxW : (leftPos + GUI_WIDTH - 10) - x;
        drawFittedTo(g, avail, text, x, y, color, shadow);
    }

    private void drawFittedTo(GuiGraphics g, int avail, Component text, int x, int y, int color, boolean shadow) {
        int w = this.font.width(text);
        if (w <= avail || avail <= 0) {
            g.drawString(this.font, text, x, y, color, shadow);
            return;
        }
        float scale = Math.max(0.6F, avail / (float) w);
        g.enableScissor(x, y - 2, x + avail, y + 11);
        g.pose().pushPose();
        g.pose().translate(x, y + (1.0F - scale) * 4.0F, 0.0F);
        g.pose().scale(scale, scale, 1.0F);
        g.drawString(this.font, text, 0, 0, color, shadow);
        g.pose().popPose();
        g.disableScissor();
    }

    private void renderAffinityHearts(GuiGraphics guiGraphics) {
        // 5 Hearts Meter (each heart represents 20 affinity points)
        int startX = leftPos + 12;
        int startY = (resolvePortraitTexture(this.npcType) != null) ? (topPos + 108) : (topPos + 148);

        NpcSocialManager.RelationshipTier tier = NpcSocialManager.RelationshipTier.fromPoints(affinity);

        // Hearts string: 5 hearts total
        StringBuilder hearts = new StringBuilder();
        int fullHearts = affinity / 20;
        boolean hasHalf = (affinity % 20) >= 10;

        for (int i = 0; i < 5; i++) {
            if (i < fullHearts) {
                hearts.append("§c❤ ");
            } else if (i == fullHearts && hasHalf) {
                hearts.append("§e❤ ");
            } else {
                hearts.append("§8❤ ");
            }
        }

        guiGraphics.drawString(this.font, Component.literal(hearts.toString().trim()), startX, startY, 0xFFFFFFFF, false);
        Component tierComp = Component.translatable("tenseicraft.social.tier." + tier.name().toLowerCase(Locale.ROOT));
        drawFittedTo(guiGraphics, 100, Component.literal(tier.getColorCode()).append(tierComp).append(" §7(" + affinity + "/100)"), startX, startY + 12, 0xFFAAAAAA, false);
    }

    private void renderDialogueBubble(GuiGraphics guiGraphics) {
        int bubbleX = leftPos + 116;
        int bubbleY = topPos + 38;
        int bubbleW = GUI_WIDTH - 128;
        int bubbleH = 82;

        // Speech bubble container
        guiGraphics.fillGradient(bubbleX, bubbleY, bubbleX + bubbleW, bubbleY + bubbleH, 0xAA080A12, 0xAA121625);
        guiGraphics.renderOutline(bubbleX, bubbleY, bubbleW, bubbleH, 0xFF42475E);

        // Quote symbol
        guiGraphics.drawString(this.font, Component.literal("§e“"), bubbleX + 6, bubbleY + 6, 0xFFFFAA00, false);

        // Wrapped dialogue text (accounting for scrollbar width)
        List<FormattedCharSequence> lines = this.font.split(Component.literal(getResolvedDialogueText()), bubbleW - 32);
        int maxScroll = Math.max(0, lines.size() - MAX_VISIBLE_LINES);
        dialogueScrollOffset = Math.max(0, Math.min(dialogueScrollOffset, maxScroll));

        int startLine = dialogueScrollOffset;
        int endLine = Math.min(lines.size(), startLine + MAX_VISIBLE_LINES);
        int lineY = bubbleY + 8;
        for (int i = startLine; i < endLine; i++) {
            guiGraphics.drawString(this.font, lines.get(i), bubbleX + 18, lineY, 0xFFFFFFFF, false);
            lineY += 11;
        }

        // Scrollbar if there are more lines than MAX_VISIBLE_LINES
        if (maxScroll > 0) {
            int trackX = bubbleX + bubbleW - 8;
            int trackY = bubbleY + 8;
            int trackW = 4;
            int trackH = bubbleH - 16;

            // Track background
            guiGraphics.fill(trackX, trackY, trackX + trackW, trackY + trackH, 0x55000000);

            // Thumb
            int thumbH = Math.max(12, trackH * MAX_VISIBLE_LINES / lines.size());
            int thumbY = trackY + (int) ((trackH - thumbH) * ((float) dialogueScrollOffset / maxScroll));
            guiGraphics.fill(trackX, thumbY, trackX + trackW, thumbY + thumbH, 0xFF6C80A8);

            // Up/Down arrows
            if (dialogueScrollOffset > 0) {
                guiGraphics.drawString(this.font, Component.literal("§e▲"), trackX - 7, trackY - 4, 0xFFFFAA00, false);
            }
            if (dialogueScrollOffset < maxScroll) {
                guiGraphics.drawString(this.font, Component.literal("§e▼"), trackX - 7, trackY + trackH - 5, 0xFFFFAA00, false);
            }
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int bubbleX = leftPos + 116;
        int bubbleY = topPos + 38;
        int bubbleW = GUI_WIDTH - 128;
        int bubbleH = 82;

        if (mouseX >= bubbleX && mouseX <= bubbleX + bubbleW && mouseY >= bubbleY && mouseY <= bubbleY + bubbleH) {
            List<FormattedCharSequence> lines = this.font.split(Component.literal(getResolvedDialogueText()), bubbleW - 32);
            int maxScroll = Math.max(0, lines.size() - MAX_VISIBLE_LINES);
            if (maxScroll > 0) {
                if (scrollY > 0) {
                    dialogueScrollOffset = Math.max(0, dialogueScrollOffset - 1);
                } else if (scrollY < 0) {
                    dialogueScrollOffset = Math.min(maxScroll, dialogueScrollOffset + 1);
                }
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int bubbleX = leftPos + 116;
        int bubbleY = topPos + 38;
        int bubbleW = GUI_WIDTH - 128;
        int bubbleH = 82;

        if (button == 0 && mouseX >= bubbleX + bubbleW - 16 && mouseX <= bubbleX + bubbleW) {
            List<FormattedCharSequence> lines = this.font.split(Component.literal(getResolvedDialogueText()), bubbleW - 32);
            int maxScroll = Math.max(0, lines.size() - MAX_VISIBLE_LINES);
            if (maxScroll > 0) {
                if (mouseY >= bubbleY && mouseY <= bubbleY + 20) {
                    dialogueScrollOffset = Math.max(0, dialogueScrollOffset - 1);
                    return true;
                } else if (mouseY >= bubbleY + bubbleH - 20 && mouseY <= bubbleY + bubbleH) {
                    dialogueScrollOffset = Math.min(maxScroll, dialogueScrollOffset + 1);
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private ItemStack findSpiritualSword(Player player) {
        if (player == null) return null;
        if (player.getMainHandItem().getItem() instanceof SpiritualSwordItem) {
            return player.getMainHandItem();
        }
        if (player.getOffhandItem().getItem() instanceof SpiritualSwordItem) {
            return player.getOffhandItem();
        }
        for (ItemStack item : player.getInventory().items) {
            if (item.getItem() instanceof SpiritualSwordItem) {
                return item;
            }
        }
        return null;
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

    /** " | Oficial Cantero · Nv. 23" para trabajadores (o el oficio solo, si aún no la has contratado). */
    private Component workerHeaderSuffix() {
        if (!(cachedEntity instanceof com.pablo.tenseicraft.entities.TownswomanNpcEntity w) || !w.hasWorkerProfile()) {
            return Component.empty();
        }
        return Component.literal(" | ").withStyle(net.minecraft.ChatFormatting.DARK_GRAY)
                .append(Component.translatable("tenseicraft.worker.header",
                        com.pablo.tenseicraft.worker.WorkerProgress.rankName(w.getWorkerRank()),
                        w.getOficio().displayName(), w.getWorkerLevel())
                        .withColor(com.pablo.tenseicraft.worker.WorkerProgress.rankColor(w.getWorkerRank())));
    }

    private static String clock(long ticks) {
        long t = Math.floorMod(ticks, 24000L);
        long hour = (t / 1000L + 6L) % 24L;
        long min = (t % 1000L) * 60L / 1000L;
        return String.format(Locale.ROOT, "%02d:%02d", hour, min);
    }

    /** Ficha completa del trabajador (tooltip del botón «Ficha»). Se calcula en el cliente con los datos sincronizados. */
    private Component buildWorkerSheet(com.pablo.tenseicraft.entities.TownswomanNpcEntity w) {
        int level = w.getWorkerLevel();
        int rank = w.getWorkerRank();
        com.pablo.tenseicraft.worker.WorkerTrait trait = w.getTrait();
        com.pablo.tenseicraft.worker.WorkerOficio oficio = w.getOficio();
        Boolean own = w.isWorkingOwnOficio();
        int toolPct = w.getToolBonusPercent();
        double eff = com.pablo.tenseicraft.worker.WorkerProgress.efficiency(level, trait, own, Math.max(0, toolPct) / 100.0D);
        double prod = com.pablo.tenseicraft.worker.WorkerProgress.productivity(level, trait, own != null && own);
        int cap = com.pablo.tenseicraft.worker.WorkerProgress.levelCap(rank);
        String xp = level >= cap ? "—" : (w.getWorkerXp() + "/" + com.pablo.tenseicraft.worker.WorkerProgress.xpToNext(level));

        net.minecraft.network.chat.MutableComponent c = Component.translatable("tenseicraft.worker.sheet.title", w.getDisplayName());
        c.append("\n").append(Component.translatable("tenseicraft.worker.sheet.rank",
                com.pablo.tenseicraft.worker.WorkerProgress.rankName(rank).copy()
                        .withColor(com.pablo.tenseicraft.worker.WorkerProgress.rankColor(rank)), level, cap, xp));
        String ownKey = own == null ? "tenseicraft.worker.sheet.own_none"
                : (own ? "tenseicraft.worker.sheet.own_yes" : "tenseicraft.worker.sheet.own_no");
        c.append("\n").append(Component.translatable("tenseicraft.worker.sheet.oficio",
                oficio.displayName().copy().withColor(oficio.color()), Component.translatable(ownKey)));
        c.append("\n").append(Component.translatable("tenseicraft.worker.sheet.trait", trait.displayName(), trait.description()));
        c.append("\n").append(Component.translatable("tenseicraft.worker.sheet.efficiency", String.format(Locale.ROOT, "%.2f", eff)));
        c.append("\n").append(Component.translatable("tenseicraft.worker.sheet.productivity", Math.round(prod * 100.0D)));
        c.append("\n").append(Component.translatable("tenseicraft.worker.sheet.resistance",
                Math.round(w.getMaxHealth()), String.format(Locale.ROOT, "%.1f", w.getArmorValue() * 1.0D)));
        c.append("\n").append(Component.translatable("tenseicraft.worker.sheet.hunger",
                com.pablo.tenseicraft.worker.WorkerProgress.itemsPerMeal(level, trait)));
        c.append("\n").append(Component.translatable("tenseicraft.worker.sheet.shift",
                clock(com.pablo.tenseicraft.worker.WorkerProgress.workStart(level)),
                clock(com.pablo.tenseicraft.worker.WorkerProgress.workEnd(level, trait)),
                clock(com.pablo.tenseicraft.worker.WorkerProgress.sleepStart(level, trait)),
                clock(com.pablo.tenseicraft.worker.WorkerProgress.SLEEP_END)));
        Component tool = toolPct == -1 ? Component.translatable("tenseicraft.worker.sheet.tool_none")
                : toolPct == -2 ? Component.translatable("tenseicraft.worker.sheet.tool_worn")
                : Component.translatable("tenseicraft.worker.sheet.tool_bonus", toolPct);
        c.append("\n").append(Component.translatable("tenseicraft.worker.sheet.tool", tool));
        if (w.isReadyToPromote()) {
            c.append("\n\n").append(Component.translatable("tenseicraft.worker.sheet.ready"));
        }
        return c;
    }

    private String getResolvedDialogueText() {
        String base = "";
        if (dialogueText != null) {
            if (dialogueText.startsWith("tenseicraft.") || I18n.exists(dialogueText)) {
                base = I18n.get(dialogueText);
            } else {
                base = dialogueText;
            }
        }
        // Si es un trabajador/vasallo con alerta activa, mostrarla completa dentro del cuadro de texto
        if ("townswoman".equals(npcType) && cachedEntity instanceof com.pablo.tenseicraft.entities.TownswomanNpcEntity worker) {
            com.pablo.tenseicraft.entities.TownswomanNpcEntity.WorkerAlert alert = worker.getWorkerAlert();
            if (alert != com.pablo.tenseicraft.entities.TownswomanNpcEntity.WorkerAlert.NONE) {
                String key = worker.getWorkerAlertLangKey();
                if (key != null && !key.isEmpty()) {
                    String cleanName = resolveNpcName(npcName, npcType);
                    boolean critical = alert == com.pablo.tenseicraft.entities.TownswomanNpcEntity.WorkerAlert.OVERLOADED
                            || alert == com.pablo.tenseicraft.entities.TownswomanNpcEntity.WorkerAlert.NO_FOOD;
                    String color = critical ? "§c" : "§e";
                    String alertLine = color + "!! " + I18n.get(key, cleanName);
                    return base.isEmpty() ? alertLine : (alertLine + "\n\n§r" + base);
                }
            }
        }
        return base;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
