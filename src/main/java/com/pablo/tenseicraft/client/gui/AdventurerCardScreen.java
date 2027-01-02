package com.pablo.tenseicraft.client.gui;

import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.GreekGod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.StatType;
import com.pablo.tenseicraft.entities.AdventurerNpcEntity;
import com.pablo.tenseicraft.items.AdventurerCardItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;
import java.util.UUID;

public class AdventurerCardScreen extends Screen {

    private final LivingEntity targetEntity;
    private final ItemStack cardStack;
    private final CompoundTag ownerCardTag;
    private final Screen parentScreen;

    private static final int GUI_WIDTH = 360;
    private static final int GUI_HEIGHT = 236;
    private int leftPos;
    private int topPos;
    private boolean redirectToProfile;

    public AdventurerCardScreen(LivingEntity entity, ItemStack cardStack, Screen parentScreen) {
        super(Component.translatable("tenseicraft.gui.card.title"));
        this.targetEntity = entity;
        this.cardStack = cardStack;
        this.ownerCardTag = null;
        this.parentScreen = parentScreen;
    }

    public AdventurerCardScreen(LivingEntity entity, Screen parentScreen) {
        this(entity, ItemStack.EMPTY, parentScreen);
    }

    public AdventurerCardScreen(CompoundTag ownerCardTag, Screen parentScreen) {
        super(Component.translatable("tenseicraft.gui.card.title"));
        this.targetEntity = null;
        this.cardStack = ItemStack.EMPTY;
        this.ownerCardTag = ownerCardTag;
        this.parentScreen = parentScreen;
    }

    @Override
    protected void init() {
        super.init();
        this.leftPos = (this.width - GUI_WIDTH) / 2;
        this.topPos = (this.height - GUI_HEIGHT) / 2;

        // La Tarjeta es para mirar a NPCs y a otros jugadores: la propia se ve en el Perfil (K), que ya
        // muestra lo mismo y el Control de Poder (G). La redirección se hace en el primer tick.
        Minecraft mc = Minecraft.getInstance();
        this.redirectToProfile = mc.player != null && resolveRenderEntity() == mc.player;

        Component closeText = (this.parentScreen != null)
                ? Component.translatable("tenseicraft.gui.back_btn")
                : Component.translatable("tenseicraft.gui.close_btn");
        this.addRenderableWidget(Button.builder(closeText, b -> {
            if (this.minecraft != null) {
                if (this.parentScreen != null) {
                    this.minecraft.setScreen(this.parentScreen);
                } else {
                    this.onClose();
                }
            }
        }).bounds(leftPos + GUI_WIDTH - 90, topPos + GUI_HEIGHT - 25, 78, 18).build());
    }

    @Override
    public void tick() {
        super.tick();
        if (this.redirectToProfile && this.minecraft != null) {
            this.redirectToProfile = false;
            this.minecraft.setScreen(new RpgStatsScreen(null));
        }
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        if (this.redirectToProfile) return;
        guiGraphics.fill(0, 0, this.width, this.height, 0xB8080A12);

        guiGraphics.fill(leftPos, topPos, leftPos + GUI_WIDTH, topPos + GUI_HEIGHT, 0xF20D111A);
        guiGraphics.renderOutline(leftPos, topPos, GUI_WIDTH, GUI_HEIGHT, 0xFFD4AF37);
        guiGraphics.renderOutline(leftPos + 2, topPos + 2, GUI_WIDTH - 4, GUI_HEIGHT - 4, 0x60D4AF37);

        guiGraphics.drawString(font, Component.translatable("tenseicraft.gui.card.banner_title"), leftPos + 14, topPos + 9, 0xFFFFFFFF, false);
        guiGraphics.drawString(font, Component.translatable("tenseicraft.gui.card.banner_sub"), leftPos + 14, topPos + 20, 0xFFAAAAAA, false);
        guiGraphics.fill(leftPos + 10, topPos + 32, leftPos + GUI_WIDTH - 10, topPos + 33, 0x80D4AF37);

        int pX1 = leftPos + 14;
        int pY1 = topPos + 40;
        int pX2 = leftPos + 104;
        int pY2 = topPos + 174;

        guiGraphics.fillGradient(pX1, pY1, pX2, pY2, 0x40000000, 0x70000000);
        guiGraphics.renderOutline(pX1, pY1, pX2 - pX1, pY2 - pY1, 0xFF4A4D60);

        LivingEntity renderEntity = resolveRenderEntity();
        if (renderEntity != null) {
            Component oldName = renderEntity.getCustomName();
            boolean oldVisible = renderEntity.isCustomNameVisible();
            try {
                renderEntity.setCustomName(null);
                renderEntity.setCustomNameVisible(false);
                InventoryScreen.renderEntityInInventoryFollowsMouse(guiGraphics, pX1, pY1, pX2, pY2, 42, 0.0625f, mouseX, mouseY, renderEntity);
            } finally {
                renderEntity.setCustomName(oldName);
                renderEntity.setCustomNameVisible(oldVisible);
            }
        } else if (this.ownerCardTag != null) {
            boolean online = this.ownerCardTag.getBoolean(AdventurerCardItem.TAG_IS_ONLINE);
            int centerX = (pX1 + pX2) / 2;
            int centerY = (pY1 + pY2) / 2;
            guiGraphics.drawCenteredString(font, "§6✦", centerX, centerY - 20, 0xFFFFFFFF);
            guiGraphics.drawCenteredString(font, Component.translatable("tenseicraft.gui.card.no_model"), centerX, centerY - 4, 0xFFAAAAAA);
            guiGraphics.drawCenteredString(font, Component.translatable(online ? "tenseicraft.gui.card.out_of_range" : "tenseicraft.gui.card.offline"), centerX, centerY + 8, 0xFF888888);
        }

        if (this.ownerCardTag != null) {
            if (this.ownerCardTag.contains(AdventurerCardItem.TAG_XP_LEVEL)) {
                guiGraphics.drawCenteredString(font, Component.translatable("tenseicraft.gui.card.rpg_level", this.ownerCardTag.getInt(AdventurerCardItem.TAG_XP_LEVEL)), (pX1 + pX2) / 2, pY2 + 6, 0xFFFFFFFF);
            }
        } else if (renderEntity instanceof Player p) {
            PlayerRpgData pData = p.getData(ModAttachments.PLAYER_RPG_DATA);
            int rpgLvl = (pData != null) ? pData.getRpgLevel() : 1;
            guiGraphics.drawCenteredString(font, Component.translatable("tenseicraft.gui.card.rpg_level", rpgLvl), (pX1 + pX2) / 2, pY2 + 6, 0xFFFFFFFF);
        } else if (renderEntity instanceof AdventurerNpcEntity npc) {
            guiGraphics.drawCenteredString(font, Component.translatable("tenseicraft.gui.card.npc_level", npc.getAdventurerLevel()), (pX1 + pX2) / 2, pY2 + 6, 0xFFFFFFFF);
        }

        int infoX = leftPos + 116;
        int curY = topPos + 40;
        int maxInfoW = leftPos + GUI_WIDTH - 14 - infoX;

        if (this.ownerCardTag != null) {
            renderPlayerSnapshotDetails(guiGraphics, this.ownerCardTag, infoX, curY, maxInfoW);
        } else if (renderEntity instanceof Player player) {
            renderPlayerDetails(guiGraphics, player, infoX, curY, maxInfoW);
        } else if (renderEntity instanceof AdventurerNpcEntity npc) {
            renderNpcDetails(guiGraphics, npc, infoX, curY, maxInfoW);
        } else {
            String ownerName = !cardStack.isEmpty() ? AdventurerCardItem.getOwnerName(cardStack) : Component.translatable("tenseicraft.gui.card.default_holder").getString();
            String rankName = !cardStack.isEmpty() ? AdventurerCardItem.getRankName(cardStack) : "F";
            guiGraphics.drawString(font, RpgUiHelper.clip(font, Component.translatable("tenseicraft.gui.card.holder_line", ownerName).getString(), maxInfoW), infoX, curY, 0xFFFFFFFF, false);
            guiGraphics.drawString(font, RpgUiHelper.clip(font, Component.translatable("tenseicraft.gui.card.registered_rank_line", rankName).getString(), maxInfoW), infoX, curY + 14, 0xFFFFFFFF, false);
            guiGraphics.drawString(font, Component.translatable("tenseicraft.gui.card.valid_credential"), infoX, curY + 28, 0xFFAAAAAA, false);
        }

        guiGraphics.fill(leftPos + 10, topPos + GUI_HEIGHT - 33, leftPos + GUI_WIDTH - 10, topPos + GUI_HEIGHT - 32, 0x40D4AF37);
        guiGraphics.drawString(font, Component.translatable("tenseicraft.gui.card.issued_footer"), leftPos + 14, topPos + GUI_HEIGHT - 20, 0xFFAAAAAA, false);

        super.render(guiGraphics, mouseX, mouseY, partialTick);
    }

    private LivingEntity resolveRenderEntity() {
        if (this.ownerCardTag != null) {
            if (this.ownerCardTag.contains(AdventurerCardItem.TAG_OWNER_UUID) && Minecraft.getInstance().level != null) {
                try {
                    UUID ownerUuid = UUID.fromString(this.ownerCardTag.getString(AdventurerCardItem.TAG_OWNER_UUID));
                    return Minecraft.getInstance().level.getPlayerByUUID(ownerUuid);
                } catch (IllegalArgumentException ignored) {
                }
            }
            return null;
        }
        return this.targetEntity != null ? this.targetEntity : Minecraft.getInstance().player;
    }

    private void renderPlayerSnapshotDetails(GuiGraphics guiGraphics, CompoundTag tag, int x, int y, int maxW) {
        String ownerName = tag.contains(AdventurerCardItem.TAG_OWNER_NAME)
                ? tag.getString(AdventurerCardItem.TAG_OWNER_NAME)
                : Component.translatable("tenseicraft.gui.card.anonymous_holder").getString();
        boolean hasSnapshot = tag.getBoolean(AdventurerCardItem.TAG_HAS_SNAPSHOT);
        boolean online = tag.getBoolean(AdventurerCardItem.TAG_IS_ONLINE);

        String statusSuffix = (hasSnapshot && !online) ? Component.translatable("tenseicraft.gui.card.offline_suffix").getString() : "";
        guiGraphics.drawString(font, RpgUiHelper.clip(font, Component.translatable("tenseicraft.gui.card.holder_line", ownerName + statusSuffix).getString(), maxW), x, y, 0xFFFFFFFF, false);

        AdventurerRank rank = tag.contains(AdventurerCardItem.TAG_RANK_INDEX)
                ? AdventurerRank.fromIndex(tag.getInt(AdventurerCardItem.TAG_RANK_INDEX))
                : resolveRankByName(tag.getString(AdventurerCardItem.TAG_RANK));
        guiGraphics.drawString(font, RpgUiHelper.clip(font, Component.translatable("tenseicraft.gui.card.rank_line", rank.getBadge()).getString(), maxW), x, y + 13, 0xFFFFFFFF, false);

        if (!hasSnapshot) {
            guiGraphics.drawString(font, Component.translatable("tenseicraft.gui.card.pre_sync"), x, y + 32, 0xFFAAAAAA, false);
            return;
        }

        int repScore = tag.getInt(AdventurerCardItem.TAG_REP_SCORE);
        String repScoreStr = (repScore > 0 ? "+" : "") + repScore;
        String repDisplay = tag.getString(AdventurerCardItem.TAG_REP_DISPLAY);
        guiGraphics.drawString(font, RpgUiHelper.clip(font, Component.translatable("tenseicraft.gui.card.moral_snapshot", repDisplay, repScoreStr).getString(), maxW), x, y + 26, 0xFFFFFFFF, false);

        guiGraphics.fill(x, y + 38, leftPos + GUI_WIDTH - 14, y + 39, 0x30FFFFFF);

        int statY = y + 44;
        int fortitude = tag.getInt(AdventurerCardItem.TAG_FORTITUDE);
        int dexterity = tag.getInt(AdventurerCardItem.TAG_DEXTERITY);
        int spirit = tag.getInt(AdventurerCardItem.TAG_SPIRIT);
        int luck = tag.getInt(AdventurerCardItem.TAG_LUCK);
        // Cartas guardadas antes del stat de Daño: valor base
        int damage = tag.contains(AdventurerCardItem.TAG_DAMAGE) ? tag.getInt(AdventurerCardItem.TAG_DAMAGE) : 5;
        int maxMana = tag.getInt(AdventurerCardItem.TAG_MAX_MANA);
        float auraStat = Math.max(1.0f, (fortitude + dexterity + spirit + luck + damage - 5) / 4.0f);

        guiGraphics.drawString(font, RpgUiHelper.clip(font, Component.translatable("tenseicraft.gui.card.stat_fort", fortitude, Math.round(fortitude * 1.5)).getString(), maxW), x, statY, 0xFFFFFFFF, false);
        guiGraphics.drawString(font, RpgUiHelper.clip(font, Component.translatable("tenseicraft.gui.card.stat_dex", dexterity, String.format(Locale.US, "%.1f", dexterity * 1.2)).getString(), maxW), x, statY + 11, 0xFFFFFFFF, false);
        guiGraphics.drawString(font, RpgUiHelper.clip(font, Component.translatable("tenseicraft.gui.card.stat_spi", spirit, maxMana).getString(), maxW), x, statY + 22, 0xFFFFFFFF, false);
        guiGraphics.drawString(font, RpgUiHelper.clip(font, Component.translatable("tenseicraft.gui.card.stat_luck", luck, luck * 2).getString(), maxW), x, statY + 33, 0xFFFFFFFF, false);
        guiGraphics.drawString(font, RpgUiHelper.clip(font, Component.translatable("tenseicraft.gui.card.stat_damage", damage).getString(), maxW), x, statY + 44, 0xFFFFFFFF, false);
        guiGraphics.drawString(font, RpgUiHelper.clip(font, Component.translatable("tenseicraft.gui.card.stat_aura", String.format(Locale.US, "%.1f", auraStat)).getString(), maxW), x, statY + 55, 0xFFFFFFFF, false);

        int hp = tag.getInt(AdventurerCardItem.TAG_HEALTH);
        int maxHp = tag.getInt(AdventurerCardItem.TAG_MAX_HEALTH);
        int mana = tag.getInt(AdventurerCardItem.TAG_MANA);

        guiGraphics.drawString(font, RpgUiHelper.clip(font, Component.translatable("tenseicraft.gui.card.hp_mana", hp, maxHp, mana, maxMana).getString(), maxW), x, statY + 67, 0xFFFFFFFF, false);
    }

    private AdventurerRank resolveRankByName(String rankName) {
        if (rankName == null || rankName.isEmpty()) return AdventurerRank.F;
        for (AdventurerRank r : AdventurerRank.values()) {
            if (r.getName().equalsIgnoreCase(rankName)) return r;
        }
        return AdventurerRank.F;
    }

    private void renderPlayerDetails(GuiGraphics guiGraphics, Player player, int x, int y, int maxW) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null) return;

        AdventurerRank rank = data.getRank();
        String playerName = player.getName().getString();
        GreekGod god = data.hasDivineBlessingUnlocked() ? data.getPatronGod() : null;

        String rankVal = rank.getBadge().getString();
        if (data.isSuperFormUnlocked()) rankVal += Component.translatable("tenseicraft.super.card_badge").getString();
        guiGraphics.drawString(font, RpgUiHelper.clip(font, Component.translatable("tenseicraft.gui.card.holder_line", playerName).getString(), maxW), x, y, 0xFFFFFFFF, false);
        guiGraphics.drawString(font, RpgUiHelper.clip(font, Component.translatable("tenseicraft.gui.card.rank_line", rankVal).getString(), maxW), x, y + 12, 0xFFFFFFFF, false);

        String repScoreStr = (data.getReputationScore() > 0 ? "+" : "") + data.getReputationScore();
        String moralLine = Component.translatable("tenseicraft.gui.card.moral_player", data.getReputationTier().getDisplayName(), repScoreStr).getString();
        String godSuffix = (god != null) ? (" §8| " + god.getBadge().getString()) : "";
        guiGraphics.drawString(font, RpgUiHelper.clip(font, moralLine + godSuffix, maxW), x, y + 24, 0xFFFFFFFF, false);

        guiGraphics.fill(x, y + 36, leftPos + GUI_WIDTH - 14, y + 37, 0x30FFFFFF);

        int statY = y + 42;
        int fortitude = data.getTotalStatPoints(player, StatType.FORTITUDE);
        int dexterity = data.getTotalStatPoints(player, StatType.DEXTERITY);
        int spirit = data.getTotalStatPoints(player, StatType.SPIRIT);
        int luck = data.getTotalStatPoints(player, StatType.LUCK);
        int damage = data.getTotalStatPoints(player, StatType.DAMAGE);
        float auraStat = data.getAuraStat(player);

        guiGraphics.drawString(font, RpgUiHelper.clip(font, Component.translatable("tenseicraft.gui.card.stat_fort", fortitude, Math.round(fortitude * 1.5)).getString(), maxW), x, statY, 0xFFFFFFFF, false);
        guiGraphics.drawString(font, RpgUiHelper.clip(font, Component.translatable("tenseicraft.gui.card.stat_dex", dexterity, String.format(Locale.US, "%.1f", dexterity * 1.2)).getString(), maxW), x, statY + 10, 0xFFFFFFFF, false);
        guiGraphics.drawString(font, RpgUiHelper.clip(font, Component.translatable("tenseicraft.gui.card.stat_spi", spirit, (int) data.getMaxMana(player)).getString(), maxW), x, statY + 20, 0xFFFFFFFF, false);
        guiGraphics.drawString(font, RpgUiHelper.clip(font, Component.translatable("tenseicraft.gui.card.stat_luck", luck, luck * 2).getString(), maxW), x, statY + 30, 0xFFFFFFFF, false);
        guiGraphics.drawString(font, RpgUiHelper.clip(font, Component.translatable("tenseicraft.gui.card.stat_damage", damage).getString(), maxW), x, statY + 40, 0xFFFFFFFF, false);
        guiGraphics.drawString(font, RpgUiHelper.clip(font, Component.translatable("tenseicraft.gui.card.stat_aura", String.format(Locale.US, "%.1f", auraStat)).getString(), maxW), x, statY + 50, 0xFFFFFFFF, false);

        int hp = (int) player.getHealth();
        int maxHp = (int) player.getMaxHealth();
        int mana = (int) data.getCurrentMana(player);
        int maxMana = (int) data.getMaxMana(player);
        guiGraphics.drawString(font, RpgUiHelper.clip(font, Component.translatable("tenseicraft.gui.card.hp_mana", hp, maxHp, mana, maxMana).getString(), maxW), x, statY + 62, 0xFFFFFFFF, false);

        String loc = data.getCurrentLocationName();
        if (loc == null || loc.isEmpty() || !loc.startsWith("tenseicraft.")) {
            // Vacío o guardado con el sistema viejo de nombres aleatorios
            loc = "tenseicraft.gui.card.default_location";
        }
        loc = Component.translatable(loc).getString();
        guiGraphics.drawString(font, RpgUiHelper.clip(font, Component.translatable("tenseicraft.gui.card.location_line", loc).getString(), maxW), x, statY + 75, 0xFFFFFFFF, false);
    }

    private void renderNpcDetails(GuiGraphics guiGraphics, AdventurerNpcEntity npc, int x, int y, int maxW) {
        AdventurerRank rank = npc.getRank();
        String npcName = npc.hasCustomName() ? npc.getCustomName().getString() : Component.translatable("tenseicraft.gui.card.npc_default_name").getString();

        guiGraphics.drawString(font, RpgUiHelper.clip(font, Component.translatable("tenseicraft.gui.card.holder_line", npcName).getString(), maxW), x, y, 0xFFFFFFFF, false);
        guiGraphics.drawString(font, RpgUiHelper.clip(font, Component.translatable("tenseicraft.gui.card.official_rank_line", rank.getBadge()).getString(), maxW), x, y + 12, 0xFFFFFFFF, false);

        int level = npc.getAdventurerLevel();
        int xp = npc.getAdventurerXp();
        int reqXp = npc.getRequiredXpForNextLevel();
        boolean ready = npc.isReadyToAscend();

        guiGraphics.drawString(font, Component.translatable("tenseicraft.gui.card.npc_level_xp", level, xp, reqXp), x, y + 24, 0xFFFFFFFF, false);
        int barW = Math.min(160, maxW);
        int barH = 3;
        float xpRatio = Math.min(1.0f, (float) xp / Math.max(1, reqXp));
        guiGraphics.fill(x, y + 34, x + barW, y + 34 + barH, 0xFF222635);
        guiGraphics.fill(x, y + 34, x + (int) (barW * xpRatio), y + 34 + barH, 0xFF55FF55);

        int nextY = y + 41;
        if (ready) {
            guiGraphics.drawString(font, RpgUiHelper.clip(font, Component.translatable("tenseicraft.gui.card.npc_ready_ascend", rank.getNextRank().getName()).getString(), maxW), x, nextY, 0xFFFFAA00, false);
            guiGraphics.drawString(font, Component.translatable("tenseicraft.gui.card.visit_guild_master"), x, nextY + 10, 0xFFAAAAAA, false);
            nextY += 22;
        } else {
            Player clientPlayer = Minecraft.getInstance().player;
            int affinity = (clientPlayer != null) ? npc.getAffinity(clientPlayer) : 0;
            Component statusComp = npc.isEternalComrade()
                    ? Component.translatable("tenseicraft.gui.card.status_eternal")
                    : (npc.isHired() ? Component.translatable("tenseicraft.gui.card.status_hired") : Component.translatable("tenseicraft.gui.card.status_available"));
            guiGraphics.drawString(font, RpgUiHelper.clip(font, Component.translatable("tenseicraft.gui.card.npc_status_affinity", statusComp, affinity).getString(), maxW), x, nextY, 0xFFFFFFFF, false);
            nextY += 13;
        }

        guiGraphics.fill(x, nextY, leftPos + GUI_WIDTH - 14, nextY + 1, 0x30FFFFFF);

        int statY = nextY + 6;
        int hp = (int) npc.getHealth();
        int maxHp = (int) npc.getMaxHealth();
        double armor = npc.getArmorValue();
        double dmg = npc.getAttributeValue(Attributes.ATTACK_DAMAGE);
        double speed = npc.getAttributeValue(Attributes.MOVEMENT_SPEED);
        Component combatRole = (npc.getMainHandItem().getItem() instanceof BowItem)
                ? Component.translatable("tenseicraft.gui.card.role_archer")
                : Component.translatable("tenseicraft.gui.card.role_duelist");

        guiGraphics.drawString(font, Component.translatable("tenseicraft.gui.card.npc_hp", hp, maxHp), x, statY, 0xFFFFFFFF, false);
        guiGraphics.drawString(font, Component.translatable("tenseicraft.gui.card.npc_armor", String.format(Locale.ROOT, "%.1f", armor)), x, statY + 12, 0xFFFFFFFF, false);
        guiGraphics.drawString(font, Component.translatable("tenseicraft.gui.card.npc_dmg", String.format(Locale.ROOT, "%.1f", dmg)), x, statY + 24, 0xFFFFFFFF, false);
        guiGraphics.drawString(font, Component.translatable("tenseicraft.gui.card.npc_speed", String.format(Locale.ROOT, "%.2f", speed)), x, statY + 36, 0xFFFFFFFF, false);
        guiGraphics.drawString(font, Component.translatable("tenseicraft.gui.card.npc_role", combatRole), x, statY + 48, 0xFFAAAAAA, false);
    }
}
