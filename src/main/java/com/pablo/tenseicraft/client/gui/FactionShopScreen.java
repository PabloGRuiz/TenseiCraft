package com.pablo.tenseicraft.client.gui;

import com.pablo.tenseicraft.economy.FactionShopCatalog;
import com.pablo.tenseicraft.economy.TencEconomyHelper;
import com.pablo.tenseicraft.items.WantedPosterItem;
import com.pablo.tenseicraft.network.BuyFactionItemPayload;
import com.pablo.tenseicraft.network.WalletActionPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * Interfaz de tienda de facción (Magos de la Corte y Segadores Espirituales) con scroll vertical y saldo virtual de Tencs.
 */
public class FactionShopScreen extends Screen {

    private static final int MIN_GUI_WIDTH = 340;
    private static final int MAX_GUI_WIDTH = 440;
    /** Desplazamiento del texto largo al pasar el mouse por una fila: píxeles por milisegundo y pausa en cada extremo. */
    private static final double MARQUEE_PX_PER_MS = 0.03D;
    private static final long MARQUEE_PAUSE_MS = 1000L;
    private static final int ROW_HEIGHT = 34;

    private final int entityId;
    private final String shopId;
    private final String npcName;

    private int guiWidth = MIN_GUI_WIDTH;
    private int guiHeight = 250;
    private int marqueeRow = -1;
    private long marqueeStartMs = 0L;
    private int leftPos;
    private int topPos;
    private int scrollOffset = 0;
    private int maxScroll = 0;

    public FactionShopScreen(int entityId, String shopId, String npcName) {
        super(Component.translatable(FactionShopCatalog.getTitleKey(shopId)));
        this.entityId = entityId;
        this.shopId = shopId;
        this.npcName = npcName;
    }

    @Override
    protected void init() {
        super.init();
        this.guiWidth = Mth.clamp(this.width - 40, MIN_GUI_WIDTH, MAX_GUI_WIDTH);
        this.guiHeight = Mth.clamp(this.height - 32, 220, 330);
        this.leftPos = (this.width - guiWidth) / 2;
        this.topPos = (this.height - this.guiHeight) / 2;

        List<FactionShopCatalog.ShopOffer> offers = FactionShopCatalog.getOffers(this.shopId);
        int viewportH = getViewportHeight();
        int contentH = offers.size() * ROW_HEIGHT + 4;
        this.maxScroll = Math.max(0, contentH - viewportH);
        this.scrollOffset = Mth.clamp(this.scrollOffset, 0, this.maxScroll);

        this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.gui.close_btn"), b -> this.onClose())
                .bounds(leftPos + guiWidth - 88, topPos + guiHeight - 24, 78, 18)
                .build());
    }

    private int getViewportTop() {
        return topPos + 46;
    }

    private int getViewportBottom() {
        return topPos + guiHeight - 30;
    }

    private int getViewportHeight() {
        return Math.max(40, getViewportBottom() - getViewportTop());
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (this.maxScroll > 0) {
            this.scrollOffset = Mth.clamp(this.scrollOffset - (int) (scrollY * 20), 0, this.maxScroll);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int vpTop = getViewportTop();
            int vpBottom = getViewportBottom();
            if (mouseY >= vpTop && mouseY <= vpBottom && mouseX >= leftPos + 10 && mouseX <= leftPos + guiWidth - 14) {
                Player player = Minecraft.getInstance().player;
                List<FactionShopCatalog.ShopOffer> offers = FactionShopCatalog.getOffers(this.shopId);
                for (int i = 0; i < offers.size(); i++) {
                    int rowY = vpTop + 2 + i * ROW_HEIGHT - scrollOffset;
                    int btnX = leftPos + guiWidth - 96;
                    int btnY = rowY + 6;
                    int btnW = 78;
                    int btnH = 20;
                    if (mouseX >= btnX && mouseX <= btnX + btnW && mouseY >= btnY && mouseY <= btnY + btnH) {
                        FactionShopCatalog.ShopOffer offer = offers.get(i);
                        if (TencEconomyHelper.canAfford(player, FactionShopCatalog.getEffectivePrice(this.shopId, offer, player))) {
                            PacketDistributor.sendToServer(new BuyFactionItemPayload(this.entityId, this.shopId, offer.offerId()));
                        }
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        // Sin desenfoque vanilla
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        guiGraphics.fill(0, 0, this.width, this.height, 0xB0070910);

        int accent = FactionShopCatalog.getAccentColor(this.shopId);
        guiGraphics.fill(leftPos, topPos, leftPos + guiWidth, topPos + guiHeight, 0xF210131E);
        guiGraphics.renderOutline(leftPos, topPos, guiWidth, guiHeight, accent);
        guiGraphics.renderOutline(leftPos + 2, topPos + 2, guiWidth - 4, guiHeight - 4, (accent & 0x00FFFFFF) | 0x44000000);

        // Header
        guiGraphics.drawString(font, Component.translatable(FactionShopCatalog.getTitleKey(this.shopId)), leftPos + 12, topPos + 10, 0xFFFFFFFF, true);
        guiGraphics.drawString(font, Component.translatable(FactionShopCatalog.getSubtitleKey(this.shopId)), leftPos + 12, topPos + 23, 0xFFAAAAAA, false);
        int medalDiscount = FactionShopCatalog.getDiscountPercent(this.shopId, Minecraft.getInstance().player);
        if (medalDiscount > 0) {
            Component dc = Component.translatable("tenseicraft.faction_shop.medal_discount", medalDiscount);
            guiGraphics.drawString(font, dc, leftPos + guiWidth - 12 - font.width(dc), topPos + 10, 0xFF55FF55, false);
        }

        Player player = Minecraft.getInstance().player;
        long balance = TencEconomyHelper.getEffectiveBalance(player);
        boolean inDebt = balance < 0L;
        String balText = WalletActionPayload.formatSignedBalance(balance) + " T";
        Component balComp = Component.translatable(inDebt ? "tenseicraft.faction_shop.debt_label" : "tenseicraft.faction_shop.balance_label", balText);
        guiGraphics.drawString(font, balComp, leftPos + guiWidth - 12 - font.width(balComp), topPos + 10, inDebt ? 0xFFFF5555 : 0xFF55DDFF, true);

        if (this.npcName != null && !this.npcName.isEmpty()) {
            guiGraphics.drawString(font, this.npcName, leftPos + 12, topPos + guiHeight - 20, 0xFF8899AA, false);
        }

        // Divider
        guiGraphics.fill(leftPos + 10, topPos + 39, leftPos + guiWidth - 10, topPos + 40, (accent & 0x00FFFFFF) | 0x88000000);

        int vpTop = getViewportTop();
        int vpBottom = getViewportBottom();
        List<FactionShopCatalog.ShopOffer> offers = FactionShopCatalog.getOffers(this.shopId);

        ItemStack hoveredStack = ItemStack.EMPTY;
        List<Component> hoveredLines = null;

        boolean anyRowHovered = mouseY >= vpTop && mouseY <= vpBottom
                && mouseX >= leftPos + 10 && mouseX <= leftPos + guiWidth - 14;
        if (!anyRowHovered) {
            marqueeRow = -1;
        }
        guiGraphics.enableScissor(leftPos + 8, vpTop, leftPos + guiWidth - 8, vpBottom);
        for (int i = 0; i < offers.size(); i++) {
            FactionShopCatalog.ShopOffer offer = offers.get(i);
            int rowY = vpTop + 2 + i * ROW_HEIGHT - scrollOffset;
            if (rowY + ROW_HEIGHT < vpTop || rowY > vpBottom) {
                continue;
            }

            int rowBg = (i % 2 == 0) ? 0x301B2236 : 0x20151B2B;
            guiGraphics.fill(leftPos + 10, rowY, leftPos + guiWidth - 14, rowY + ROW_HEIGHT - 2, rowBg);
            guiGraphics.renderOutline(leftPos + 10, rowY, guiWidth - 24, ROW_HEIGHT - 2, 0x33667799);

            ItemStack stack = offer.createStack();
            int iconX = leftPos + 16;
            int iconY = rowY + 8;
            guiGraphics.renderItem(stack, iconX, iconY);
            guiGraphics.renderItemDecorations(font, stack, iconX, iconY);

            if (mouseX >= iconX && mouseX <= iconX + 16 && mouseY >= iconY && mouseY <= iconY + 16
                    && mouseY >= vpTop && mouseY <= vpBottom) {
                hoveredStack = stack;
            }

            int btnX = leftPos + guiWidth - 96;
            int btnY = rowY + 6;
            int btnW = 78;
            int btnH = 20;
            boolean inViewport = mouseY >= vpTop && mouseY <= vpBottom;

            // Materiales requeridos (forja): iconos con cantidad, en rojo si faltan
            boolean hasMaterials = FactionShopCatalog.hasIngredients(player, offer);
            int textRight = btnX - 6;
            List<FactionShopCatalog.ShopIngredient> ings = offer.ingredients();
            for (int j = 0; j < ings.size(); j++) {
                FactionShopCatalog.ShopIngredient ing = ings.get(j);
                int ix = btnX - 6 - (ings.size() - j) * 22;
                int iy = rowY + 8;
                int have = FactionShopCatalog.countIngredient(player, ing.asItem());
                boolean enough = have >= ing.count();
                guiGraphics.fill(ix - 2, iy - 2, ix + 18, iy + 18, enough ? 0x3055FF88 : 0x50FF4444);
                ItemStack ingStack = ing.displayStack();
                guiGraphics.renderItem(ingStack, ix, iy);
                guiGraphics.renderItemDecorations(font, ingStack, ix, iy, String.valueOf(ing.count()));
                textRight = Math.min(textRight, ix - 6);
                if (inViewport && mouseX >= ix && mouseX <= ix + 16 && mouseY >= iy && mouseY <= iy + 16) {
                    hoveredLines = ingredientTooltip(offer, player);
                }
            }

            int textW = Math.max(20, textRight - (leftPos + 38));
            boolean rowHovered = inViewport && mouseX >= leftPos + 10 && mouseX <= leftPos + guiWidth - 14
                    && mouseY >= rowY && mouseY < rowY + ROW_HEIGHT - 2;
            if (rowHovered && marqueeRow != i) {
                marqueeRow = i;
                marqueeStartMs = net.minecraft.Util.getMillis();
            }
            boolean scrolling = rowHovered && marqueeRow == i;
            drawMarquee(guiGraphics, stack.getHoverName(), leftPos + 38, rowY + 5, textW, 0xFFFFFFFF, scrolling);
            drawMarquee(guiGraphics, Component.translatable(offer.subtitleKey()), leftPos + 38, rowY + 17, textW, 0xFF9AA8BC, scrolling);

            long price = FactionShopCatalog.getEffectivePrice(this.shopId, offer, player);
            boolean canAfford = TencEconomyHelper.canAfford(player, price) && hasMaterials;
            boolean hoveredBtn = mouseX >= btnX && mouseX <= btnX + btnW && mouseY >= btnY && mouseY <= btnY + btnH
                    && inViewport;
            if (hoveredBtn && offer.hasIngredients()) {
                hoveredLines = ingredientTooltip(offer, player);
            }

            int btnBg = !canAfford ? 0xAA2A1820 : (hoveredBtn ? 0xE0255E8A : 0xCC1A3D5C);
            int btnBorder = !canAfford ? 0xFF6E3540 : (hoveredBtn ? 0xFF77DDFF : accent);
            guiGraphics.fill(btnX, btnY, btnX + btnW, btnY + btnH, btnBg);
            guiGraphics.renderOutline(btnX, btnY, btnW, btnH, btnBorder);

            String priceLabel = WantedPosterItem.formatTencs(price) + " T";
            guiGraphics.drawCenteredString(font, priceLabel, btnX + btnW / 2, btnY + 6, canAfford ? 0xFF55FFAA : 0xFFFF6666);
        }
        guiGraphics.disableScissor();

        if (this.maxScroll > 0) {
            RpgUiHelper.drawScrollbar(guiGraphics, leftPos + guiWidth - 11, vpTop, getViewportHeight(),
                    this.scrollOffset, this.maxScroll);
        }

        super.render(guiGraphics, mouseX, mouseY, partialTick);

        if (hoveredLines != null) {
            guiGraphics.renderComponentTooltip(font, hoveredLines, mouseX, mouseY);
        } else if (!hoveredStack.isEmpty()) {
            guiGraphics.renderTooltip(font, hoveredStack, mouseX, mouseY);
        }
    }

    /**
     * Dibuja una línea recortada a {@code width}; si la fila está bajo el mouse y el texto no entra,
     * lo desplaza de ida y vuelta (con pausa en cada extremo) para poder leerlo completo.
     */
    private void drawMarquee(GuiGraphics g, Component text, int x, int y, int width, int color, boolean active) {
        String s = text.getString();
        int full = font.width(s);
        if (full <= width) {
            g.drawString(font, s, x, y, color, false);
            return;
        }
        if (!active) {
            g.drawString(font, trim(text, width), x, y, color, false);
            return;
        }
        int overflow = full - width;
        long travel = Math.max(1L, (long) (overflow / MARQUEE_PX_PER_MS));
        long cycle = 2L * (travel + MARQUEE_PAUSE_MS);
        long t = (net.minecraft.Util.getMillis() - marqueeStartMs) % cycle;
        int offset;
        if (t < MARQUEE_PAUSE_MS) {
            offset = 0;
        } else if (t < MARQUEE_PAUSE_MS + travel) {
            offset = (int) ((t - MARQUEE_PAUSE_MS) * MARQUEE_PX_PER_MS);
        } else if (t < 2L * MARQUEE_PAUSE_MS + travel) {
            offset = overflow;
        } else {
            offset = overflow - (int) ((t - 2L * MARQUEE_PAUSE_MS - travel) * MARQUEE_PX_PER_MS);
        }
        offset = Mth.clamp(offset, 0, overflow);
        g.enableScissor(x, y - 1, x + width, y + font.lineHeight + 1);
        g.drawString(font, s, x - offset, y, color, false);
        g.disableScissor();
    }

    private String trim(Component text, int width) {
        String s = text.getString();
        if (font.width(s) <= width) return s;
        return font.plainSubstrByWidth(s, Math.max(0, width - font.width("…"))) + "…";
    }

    private static List<Component> ingredientTooltip(FactionShopCatalog.ShopOffer offer, Player player) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("tenseicraft.faction_shop.requires").withStyle(net.minecraft.ChatFormatting.GOLD));
        for (FactionShopCatalog.ShopIngredient ing : offer.ingredients()) {
            int have = FactionShopCatalog.countIngredient(player, ing.asItem());
            boolean enough = have >= ing.count();
            lines.add(Component.translatable("tenseicraft.faction_shop.requires_line", ing.count(),
                            ing.displayStack().getHoverName(), have)
                    .withStyle(enough ? net.minecraft.ChatFormatting.GREEN : net.minecraft.ChatFormatting.RED));
        }
        lines.add(Component.translatable("tenseicraft.faction_shop.requires_tencs").withStyle(net.minecraft.ChatFormatting.GRAY));
        return lines;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
