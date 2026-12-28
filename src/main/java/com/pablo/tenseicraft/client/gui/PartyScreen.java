package com.pablo.tenseicraft.client.gui;

import com.pablo.tenseicraft.client.ModKeyMappings;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.network.PartyActionPayload;
import com.pablo.tenseicraft.party.ClientPartyData;
import com.pablo.tenseicraft.party.PartyMemberInfo;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

public class PartyScreen extends Screen {

    private static final int GUI_WIDTH = 340;
    private static final int GUI_HEIGHT = 236;

    private int leftPos;
    private int topPos;
    private EditBox inviteInput;
    private boolean showPetsSubmenu = false;

    public PartyScreen() {
        super(Component.translatable("tenseicraft.gui.party.title"));
    }

    @Override
    protected void init() {
        super.init();
        this.leftPos = (this.width - GUI_WIDTH) / 2;
        this.topPos = (this.height - GUI_HEIGHT) / 2;

        // Barra superior unificada
        RpgUiHelper.addNavigationBar(this, this::addRenderableWidget, leftPos, topPos, GUI_WIDTH, RpgUiHelper.NavTab.PARTY);

        // Botón del submenú de Mascotas / Invocaciones (estilo WoW / MMORPG)
        this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.party.pets.toggle"), b -> {
            this.showPetsSubmenu = !this.showPetsSubmenu;
            this.rebuildWidgets();
        }).bounds(leftPos + GUI_WIDTH - 104, topPos + 28, 90, 14).build());

        if (this.showPetsSubmenu) {
            return;
        }

        boolean inParty = ClientPartyData.isInParty();
        boolean isLeader = ClientPartyData.isLeader();

        if (!inParty) {
            this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.gui.party.create_btn"), b -> {
                ModNetworking.sendPartyAction(PartyActionPayload.ACTION_CREATE, "");
                this.onClose();
            }).bounds(leftPos + 60, topPos + 86, 220, 22)
            .tooltip(Tooltip.create(Component.translatable("tenseicraft.gui.party.create_tooltip")))
            .build());

            this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.gui.party.accept_btn"), b -> {
                ModNetworking.sendPartyAction(PartyActionPayload.ACTION_ACCEPT, "");
                this.onClose();
            }).bounds(leftPos + 60, topPos + 120, 220, 22)
            .tooltip(Tooltip.create(Component.translatable("tenseicraft.gui.party.accept_tooltip")))
            .build());
        } else {
            if (isLeader) {
                this.inviteInput = new EditBox(this.font, leftPos + 14, topPos + 166, 212, 18, Component.translatable("tenseicraft.gui.party.player_input_label"));
                this.inviteInput.setMaxLength(16);
                this.inviteInput.setHint(Component.translatable("tenseicraft.gui.party.player_input_hint"));
                this.addRenderableWidget(this.inviteInput);

                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.gui.party.invite_btn"), b -> {
                    String name = inviteInput.getValue().trim();
                    if (!name.isEmpty()) {
                        ModNetworking.sendPartyAction(PartyActionPayload.ACTION_INVITE, name);
                        inviteInput.setValue("");
                    }
                }).bounds(leftPos + 232, topPos + 165, 94, 20)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.gui.party.invite_tooltip")))
                .build());

                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.gui.party.disband_btn"), b -> {
                    ModNetworking.sendPartyAction(PartyActionPayload.ACTION_DISBAND, "");
                    this.onClose();
                }).bounds(leftPos + 14, topPos + 196, 150, 20)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.gui.party.disband_tooltip")))
                .build());

                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.gui.party.leave_short_btn"), b -> {
                    ModNetworking.sendPartyAction(PartyActionPayload.ACTION_LEAVE, "");
                    this.onClose();
                }).bounds(leftPos + 176, topPos + 196, 150, 20)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.gui.party.leave_tooltip")))
                .build());
            } else {
                this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.gui.party.leave_btn"), b -> {
                    ModNetworking.sendPartyAction(PartyActionPayload.ACTION_LEAVE, "");
                    this.onClose();
                }).bounds(leftPos + 85, topPos + 196, 170, 20)
                .tooltip(Tooltip.create(Component.translatable("tenseicraft.gui.party.leave_tooltip")))
                .build());
            }
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if ((this.inviteInput == null || !this.inviteInput.isFocused())
                && ModKeyMappings.PARTY_KEY.get().matches(keyCode, scanCode)) {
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
        guiGraphics.fill(0, 0, this.width, this.height, 0xC8080A12);
        RpgUiHelper.drawPanelFrame(guiGraphics, leftPos, topPos, GUI_WIDTH, GUI_HEIGHT);

        boolean inParty = ClientPartyData.isInParty();

        if (this.showPetsSubmenu) {
            renderPetsSubmenu(guiGraphics);
            super.render(guiGraphics, mouseX, mouseY, partialTick);
            return;
        }

        if (!inParty) {
            guiGraphics.drawCenteredString(this.font, Component.translatable("tenseicraft.gui.party.empty_header"), leftPos + GUI_WIDTH / 2, topPos + 42, 0xFFFFAA00);
            guiGraphics.drawCenteredString(this.font, Component.translatable("tenseicraft.gui.party.empty_sub"), leftPos + GUI_WIDTH / 2, topPos + 58, 0xFFBBBBBB);
        } else {
            List<PartyMemberInfo> members = ClientPartyData.getMembers();
            String leaderTitle = Component.translatable("tenseicraft.gui.party.leader_header", ClientPartyData.getLeaderName(), members.size()).getString();
            guiGraphics.drawString(this.font, RpgUiHelper.clip(this.font, leaderTitle, 170), leftPos + 14, topPos + 31, 0xFFFFAA00, true);

            var pRank = ClientPartyData.getPartyRank();
            String rankHeader = Component.translatable("tenseicraft.gui.party.rank_header", pRank.getBadge()).getString();
            rankHeader = RpgUiHelper.clip(this.font, rankHeader, 110);
            guiGraphics.drawString(this.font, rankHeader, leftPos + GUI_WIDTH - 110 - this.font.width(rankHeader), topPos + 31, 0xFFFFFFFF, true);

            int listY = topPos + 46;
            int boxW = GUI_WIDTH - 28;

            for (PartyMemberInfo m : members) {
                boolean hasMana = m.maxMana() > 0;
                int rowH = hasMana ? 25 : 19;

                guiGraphics.fill(leftPos + 14, listY, leftPos + 14 + boxW, listY + rowH, 0xCC0E111C);
                guiGraphics.renderOutline(leftPos + 14, listY, boxW, rowH, 0xFF3D435C);

                String nameStr = (m.isNpc() ? Component.translatable("tenseicraft.gui.party.npc_tag").getString() : "§f") + m.name();
                guiGraphics.drawString(this.font, RpgUiHelper.clip(this.font, nameStr, 130), leftPos + 19, listY + 5, 0xFFFFFFFF, true);

                int barX = leftPos + 156;
                int barY = listY + 5;
                int barW = 108;
                int barH = 5;
                float pct = Math.max(0.0f, Math.min(1.0f, m.getHealthPercentage()));
                int fill = (int) (barW * pct);
                int col = pct > 0.5f ? 0xFF2ECC71 : (pct > 0.25f ? 0xFFF1C40F : 0xFFE74C3C);

                guiGraphics.fill(barX, barY, barX + barW, barY + barH, 0xFF180A0A);
                if (fill > 0) {
                    guiGraphics.fill(barX, barY, barX + fill, barY + barH, col);
                }

                String hp = String.format("%d%%", (int) (pct * 100));
                guiGraphics.drawString(this.font, "§7" + hp, barX + barW + 6, listY + 4, 0xFFAAAAAA, false);

                if (hasMana) {
                    int manaY = listY + 14;
                    int manaH = 4;
                    float manaPct = Math.max(0.0f, Math.min(1.0f, m.getManaPercentage()));
                    int manaFill = (int) (barW * manaPct);

                    guiGraphics.fill(barX, manaY, barX + barW, manaY + manaH, 0xFF081420);
                    if (manaFill > 0) {
                        guiGraphics.fill(barX, manaY, barX + manaFill, manaY + manaH, 0xFF2A82E4);
                    }
                    String mp = String.format("%d MP", (int) m.mana());
                    guiGraphics.drawString(this.font, "§b" + mp, barX + barW + 6, manaY - 2, 0xFF55FFFF, false);
                }

                listY += rowH + 4;
                if (listY > topPos + 155) break;
            }
        }

        super.render(guiGraphics, mouseX, mouseY, partialTick);
    }

    /** Submenú estilo MMORPG que lista las mascotas e invocaciones activas de cada miembro del grupo. */
    private void renderPetsSubmenu(GuiGraphics g) {
        g.drawString(this.font, Component.translatable("tenseicraft.party.pets.header"),
                leftPos + 14, topPos + 31, 0xFFD08CFF, true);

        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        java.util.LinkedHashMap<java.util.UUID, String> owners = new java.util.LinkedHashMap<>();
        if (ClientPartyData.isInParty()) {
            for (PartyMemberInfo m : ClientPartyData.getMembers()) {
                owners.put(m.uuid(), m.name());
            }
        } else if (mc.player != null) {
            owners.put(mc.player.getUUID(), mc.player.getScoreboardName());
        }

        var petsByOwner = ClientPartyPets.collectByOwners(mc, owners.keySet());
        int listY = topPos + 48;
        int boxW = GUI_WIDTH - 28;
        boolean any = false;

        for (var entry : owners.entrySet()) {
            List<ClientPartyPets.PetInfo> pets = petsByOwner.get(entry.getKey());
            if (pets == null || pets.isEmpty()) continue;
            any = true;

            g.drawString(this.font, "§6✦ " + entry.getValue(), leftPos + 16, listY, 0xFFFFD466, false);
            listY += 11;

            for (ClientPartyPets.PetInfo pet : pets) {
                if (listY > topPos + GUI_HEIGHT - 24) break;
                int rowH = 18;
                int border = pet.shadowSummon() ? 0xFF8A3EE0 : 0xFF3FA87E;
                g.fill(leftPos + 20, listY, leftPos + 14 + boxW, listY + rowH, 0xCC131020);
                g.renderOutline(leftPos + 20, listY, boxW - 6, rowH, border);

                String prefix = pet.shadowSummon() ? "§d" : "§a";
                g.drawString(this.font, RpgUiHelper.clip(this.font, prefix + pet.name(), 120),
                        leftPos + 25, listY + 5, 0xFFFFFFFF, false);

                int barX = leftPos + 150;
                int barW = 92;
                int barY = listY + 6;
                g.fill(barX, barY, barX + barW, barY + 5, 0xFF1A0A14);
                int fill = (int) (barW * pet.healthRatio());
                if (fill > 0) {
                    g.fill(barX, barY, barX + fill, barY + 5, pet.shadowSummon() ? 0xFFB066FF : 0xFF2ECC71);
                }

                String meta = pet.isTimed()
                        ? Component.translatable("tenseicraft.party.pets.summon_time", pet.remainingSeconds()).getString()
                        : String.format("%d%%", (int) (pet.healthRatio() * 100));
                g.drawString(this.font, "§7" + meta, barX + barW + 6, listY + 5, 0xFFCCCCCC, false);
                listY += rowH + 3;
            }
            listY += 3;
        }

        if (!any) {
            g.drawCenteredString(this.font, Component.translatable("tenseicraft.party.pets.empty"),
                    leftPos + GUI_WIDTH / 2, topPos + 115, 0xFF9999AA);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
