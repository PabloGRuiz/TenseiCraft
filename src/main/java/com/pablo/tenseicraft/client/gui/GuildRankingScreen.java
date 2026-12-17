package com.pablo.tenseicraft.client.gui;

import com.pablo.tenseicraft.data.AdventurerRank;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/**
 * Tablón de Honor: Ranking de Aventureros del Gremio (top 10 + tu posición).
 */
public class GuildRankingScreen extends Screen {

    private static final int GUI_WIDTH = 300;
    private static final int GUI_HEIGHT = 236;
    private static final int ROW_H = 15;

    private final CompoundTag data;
    @Nullable
    private final Screen parent;
    private int leftPos;
    private int topPos;

    public GuildRankingScreen(CompoundTag data, @Nullable Screen parent) {
        super(Component.translatable("tenseicraft.guild_ranking.title"));
        this.data = data;
        this.parent = parent;
    }

    @Override
    protected void init() {
        super.init();
        this.leftPos = (this.width - GUI_WIDTH) / 2;
        this.topPos = (this.height - GUI_HEIGHT) / 2;
        this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.gui.close_btn"), b -> this.onClose())
                .bounds(leftPos + GUI_WIDTH - 88, topPos + GUI_HEIGHT - 24, 78, 18)
                .build());
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        int x0 = leftPos;
        int y0 = topPos;
        // Marco: pergamino oscuro con borde dorado
        g.fill(x0 - 2, y0 - 2, x0 + GUI_WIDTH + 2, y0 + GUI_HEIGHT + 2, 0xFFB8892B);
        g.fill(x0, y0, x0 + GUI_WIDTH, y0 + GUI_HEIGHT, 0xF0141018);
        g.fill(x0, y0, x0 + GUI_WIDTH, y0 + 34, 0xFF2A1E12);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);

        int x0 = leftPos;
        int y0 = topPos;

        g.drawCenteredString(font, Component.translatable("tenseicraft.guild_ranking.title")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), x0 + GUI_WIDTH / 2, y0 + 7, 0xFFFFFFFF);
        g.drawCenteredString(font, Component.translatable("tenseicraft.guild_ranking.subtitle", data.getInt("Total")),
                x0 + GUI_WIDTH / 2, y0 + 20, 0xFFAAAAAA);

        int colPos = x0 + 10;
        int colRank = x0 + 34;
        int colName = x0 + 58;
        int colPts = x0 + GUI_WIDTH - 12;
        int y = y0 + 42;

        g.drawString(font, Component.translatable("tenseicraft.guild_ranking.col_name"), colName, y, 0xFF888888, false);
        Component ptsHdr = Component.translatable("tenseicraft.guild_ranking.col_points");
        g.drawString(font, ptsHdr, colPts - font.width(ptsHdr), y, 0xFF888888, false);
        y += 12;

        ListTag list = data.getList("Entries", Tag.TAG_COMPOUND);
        int lastPos = 0;
        for (int i = 0; i < list.size(); i++) {
            CompoundTag e = list.getCompound(i);
            int pos = e.getInt("Pos");
            if (lastPos > 0 && pos > lastPos + 1) {
                g.drawCenteredString(font, "· · ·", x0 + GUI_WIDTH / 2, y + 3, 0xFF666666);
                y += ROW_H;
            }
            lastPos = pos;

            boolean self = e.getBoolean("Self");
            boolean isPlayer = e.getBoolean("Player");
            if (self) {
                g.fill(x0 + 4, y - 2, x0 + GUI_WIDTH - 4, y + ROW_H - 3, 0x553C2A00);
            } else if ((i & 1) == 0) {
                g.fill(x0 + 4, y - 2, x0 + GUI_WIDTH - 4, y + ROW_H - 3, 0x22FFFFFF);
            }

            int posColor = switch (pos) {
                case 1 -> 0xFFFFD700;
                case 2 -> 0xFFC0C0C0;
                case 3 -> 0xFFCD7F32;
                default -> 0xFFDDDDDD;
            };
            g.drawString(font, "#" + pos, colPos, y, posColor, true);

            AdventurerRank rank = AdventurerRank.fromIndex(e.getInt("Rank"));
            g.drawString(font, rank.getShortBadge(), colRank, y, 0xFFFFFFFF, true);

            int nameColor = self ? 0xFFFFCC33 : (isPlayer ? 0xFF55FFFF : 0xFFE6E6E6);
            String name = e.getString("Name");
            int maxNameW = colPts - colName - 50;
            if (font.width(name) > maxNameW) {
                name = font.plainSubstrByWidth(name, maxNameW - font.width("…")) + "…";
            }
            g.drawString(font, name, colName, y, nameColor, true);

            String pts = String.format("%,d", e.getInt("Points"));
            g.drawString(font, pts, colPts - font.width(pts), y, 0xFFFFE08A, true);
            y += ROW_H;
        }

        int footerY = y0 + GUI_HEIGHT - 40;
        if (data.contains("NextName")) {
            g.drawString(font, Component.translatable("tenseicraft.guild_ranking.next_target",
                    data.getString("NextName"), data.getInt("NextGap")), x0 + 10, footerY, 0xFF9AD0FF, false);
        } else {
            g.drawString(font, Component.translatable("tenseicraft.guild_ranking.how_to"), x0 + 10, footerY, 0xFF9AD0FF, false);
        }
        g.drawString(font, Component.translatable("tenseicraft.guild_ranking.footer"), x0 + 10, y0 + GUI_HEIGHT - 19, 0xFF777777, false);
    }
}
