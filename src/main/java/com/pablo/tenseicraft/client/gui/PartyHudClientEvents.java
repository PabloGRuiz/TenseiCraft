package com.pablo.tenseicraft.client.gui;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.party.ClientPartyData;
import com.pablo.tenseicraft.party.PartyMemberInfo;
import com.pablo.tenseicraft.ui.UiCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

import java.util.List;

@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID, value = Dist.CLIENT)
public class PartyHudClientEvents {

    private static final int BASE_TOP_Y = 10;
    private static int lastHudBottom = 0;
    private static float smoothTopY = BASE_TOP_Y;

    public static int getPartyHudBottom() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || !ClientPartyData.isInParty() || ClientPartyData.getMembers().isEmpty()) {
            return 0;
        }
        return lastHudBottom;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        int xpBottom = RpgXpHudClientEvents.getOccupiedBottomY();
        float targetY = (xpBottom > 0) ? (xpBottom + 4.0f) : BASE_TOP_Y;
        // Baja de inmediato si la XP aparece (cero solapamiento), y vuelve a subir suavemente al desaparecer
        if (targetY > smoothTopY) {
            smoothTopY = targetY;
        } else {
            smoothTopY += (targetY - smoothTopY) * 0.22f;
            if (Math.abs(targetY - smoothTopY) < 0.25f) {
                smoothTopY = targetY;
            }
        }
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiLayerEvent.Post event) {
        if (!event.getName().equals(VanillaGuiLayers.CHAT)) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) {
            return;
        }

        if (!ClientPartyData.isInParty()) {
            return;
        }

        List<PartyMemberInfo> members = ClientPartyData.getMembers();
        if (members.isEmpty()) {
            return;
        }

        GuiGraphics guiGraphics = event.getGuiGraphics();
        Font font = mc.font;

        float hudScale = 0.80f;
        if (guiGraphics.guiHeight() < 360 || guiGraphics.guiWidth() < 640) {
            hudScale = 0.65f;
        }

        // Garantiza que nunca se solape con la barra de XP RPG (incluyendo el primer frame antes del tick)
        int xpBottom = RpgXpHudClientEvents.getOccupiedBottomY();
        float effectiveTopY = (xpBottom > 0) ? Math.max(smoothTopY, xpBottom + 4.0f) : smoothTopY;

        guiGraphics.pose().pushPose();
        guiGraphics.pose().scale(hudScale, hudScale, 1.0f);

        int startX = 10;
        int headerY = Math.round(effectiveTopY / hudScale);
        int startY = headerY + 14;

        // Título del grupo con rango promedio
        AdventurerRank pRank = ClientPartyData.getPartyRank();
        String leaderTitle = "✦ " + ClientPartyData.getLeaderName() + " " + pRank.getBadge().getString() + " (" + members.size() + "/4)";
        int textW = font.width(leaderTitle);
        int frameWidth = Math.max(145, textW + 8);

        guiGraphics.fill(startX, headerY, startX + frameWidth, headerY + 12, 0xEE0E101A);
        guiGraphics.renderOutline(startX, headerY, frameWidth, 12, UiCategory.COMPANION.color);
        guiGraphics.drawString(font, Component.literal(leaderTitle), startX + 4, headerY + 2, UiCategory.COMPANION.color, false);

        int currentY = startY;
        java.util.UUID healTarget = com.pablo.tenseicraft.client.events.HealTargetClientEvents.getSelected();

        java.util.Set<java.util.UUID> memberIds = new java.util.HashSet<>();
        for (PartyMemberInfo m : members) {
            memberIds.add(m.uuid());
        }
        var petsByOwner = ClientPartyPets.collectByOwners(mc, memberIds);

        for (PartyMemberInfo info : members) {
            boolean isSelf = info.uuid().equals(mc.player.getUUID());

            float curHp = isSelf ? mc.player.getHealth() : info.health();
            float maxHp = isSelf ? mc.player.getMaxHealth() : info.maxHealth();

            float curMana;
            float maxMana;
            if (isSelf) {
                PlayerRpgData myData = mc.player.getData(ModAttachments.PLAYER_RPG_DATA);
                curMana = (myData != null) ? myData.getCurrentMana(mc.player) : 0.0f;
                maxMana = (myData != null) ? myData.getMaxMana(mc.player) : 0.0f;
            } else {
                curMana = info.mana();
                maxMana = info.maxMana();
            }

            boolean hasMana = maxMana > 0.0f;
            int boxH = hasMana ? 33 : 20;

            boolean isHealTarget = info.uuid().equals(healTarget);

            // Fondo de miembro (el objetivo de curación elegido con ▲/▼ se marca en verde)
            guiGraphics.fill(startX, currentY, startX + frameWidth, currentY + boxH, isHealTarget ? 0xEE14281C : 0xEE141724);
            guiGraphics.renderOutline(startX, currentY, frameWidth, boxH,
                    isHealTarget ? 0xFF4CFF7A : (isSelf ? 0xFF5A78A5 : 0xFF363B50));
            if (isHealTarget) {
                guiGraphics.drawString(font, Component.literal("§a✚"), startX - 8, currentY + 2, 0xFF4CFF7A, true);
            }

            // Nombre y Rol
            boolean isLeader = info.roleOrRank().contains("Líder") || info.roleOrRank().contains("Leader") || info.roleOrRank().contains("★");
            String namePrefix = info.isNpc() ? "§b[NPC] " : (isLeader ? "§6★ " : (isSelf ? "§e● " : "§f"));
            String displayName = namePrefix + info.name();

            String hpText = String.format("§a%d/%d", (int) Math.ceil(curHp), (int) Math.ceil(maxHp));
            int hpTextW = font.width(hpText);

            int maxNameW = frameWidth - 8 - hpTextW;
            if (font.width(displayName) > maxNameW) {
                displayName = font.plainSubstrByWidth(displayName, maxNameW - 6) + "..";
            }
            guiGraphics.drawString(font, Component.literal(displayName), startX + 4, currentY + 2, 0xFFFFFFFF, false);
            guiGraphics.drawString(font, Component.literal(hpText), startX + frameWidth - 4 - hpTextW, currentY + 2, 0xFFAAAAAA, false);

            // Barra de vida
            int barX = startX + 4;
            int barY = currentY + 12;
            int barW = frameWidth - 8;
            int barH = 4;

            float pct = maxHp > 0.0f ? Math.max(0.0f, Math.min(1.0f, curHp / maxHp)) : 0.0f;
            int fillW = (int) (barW * pct);
            int barColor = (pct > 0.5f) ? 0xFF2ECC71 : (pct > 0.25f ? 0xFFF1C40F : 0xFFE74C3C);

            guiGraphics.fill(barX, barY, barX + barW, barY + barH, 0xFF180A0A);
            if (fillW > 0) {
                guiGraphics.fill(barX, barY, barX + fillW, barY + barH, barColor);
            }

            // Barra de maná (o barra de reanimación de 10 s si es un compañero de historia caído)
            boolean isDownedCompanion = info.isNpc() && info.roleOrRank() != null
                    && (info.roleOrRank().startsWith("§c") || info.roleOrRank().contains("CAÍDO") || info.roleOrRank().contains("DOWNED"));
            if (isDownedCompanion) {
                int revBarY = currentY + 18;
                int revBarH = 4;
                float revMax = maxMana > 0.0f ? maxMana : 200.0f;
                float revPct = Math.max(0.0f, Math.min(1.0f, curMana / revMax));
                int revFillW = (int) (barW * revPct);

                guiGraphics.fill(barX, revBarY, barX + barW, revBarY + revBarH, 0xFF220A0A);
                if (revFillW > 0) {
                    guiGraphics.fill(barX, revBarY, barX + revFillW, revBarY + revBarH, 0xFF4ADE80);
                }
                String revTxt;
                if (curMana > 0.0f) {
                    float secsLeft = Math.max(0.0f, (revMax - curMana) / 20.0f);
                    revTxt = String.format("§a+%d%% (%.1fs)", (int) (revPct * 100), secsLeft);
                } else {
                    revTxt = Component.translatable("tenseicraft.party.downed_hint").getString();
                }
                guiGraphics.drawString(font, Component.literal(revTxt), startX + 4, currentY + 23, 0xFFFF7777, false);
            } else if (hasMana) {
                int manaBarY = currentY + 18;
                int manaBarH = 3;
                float manaPct = Math.max(0.0f, Math.min(1.0f, curMana / maxMana));
                int manaFillW = (int) (barW * manaPct);

                guiGraphics.fill(barX, manaBarY, barX + barW, manaBarY + manaBarH, 0xFF081420);
                if (manaFillW > 0) {
                    guiGraphics.fill(barX, manaBarY, barX + manaFillW, manaBarY + manaBarH, 0xFF2B88E8);
                }

                String mpText = String.format("§b%d/%d MP", (int) Math.ceil(curMana), (int) Math.ceil(maxMana));
                guiGraphics.drawString(font, Component.literal(mpText), startX + frameWidth - 4 - font.width(mpText), currentY + 22, 0xFF70C0FF, false);
            }

            currentY += boxH + 2;

            // Sub-barras estilo WoW/MMORPG para mascotas e invocaciones de este integrante
            List<ClientPartyPets.PetInfo> ownerPets = petsByOwner.get(info.uuid());
            if (ownerPets != null && !ownerPets.isEmpty()) {
                int petIndent = 10;
                int petX = startX + petIndent;
                int petW = frameWidth - petIndent;
                int shown = 0;
                for (ClientPartyPets.PetInfo pet : ownerPets) {
                    if (shown++ >= 3) break;
                    int petH = pet.isTimed() ? 16 : 14;
                    int borderCol = pet.shadowSummon() ? 0xFF8A3EE0 : 0xFF3FA87E;
                    int bgCol = pet.shadowSummon() ? 0xDD171026 : 0xDD101F1C;

                    guiGraphics.fill(petX, currentY, petX + petW, currentY + petH, bgCol);
                    guiGraphics.renderOutline(petX, currentY, petW, petH, borderCol);

                    String rightTxt = pet.isTimed()
                            ? ("§d" + pet.remainingSeconds() + "s")
                            : String.format("§7%d%%", (int) (pet.healthRatio() * 100));
                    int rightW = font.width(rightTxt);
                    String petLabel = (pet.shadowSummon() ? "§d↳ " : "§a↳ ") + pet.name();
                    int maxPetNameW = petW - 8 - rightW;
                    if (font.width(petLabel) > maxPetNameW && maxPetNameW > 12) {
                        petLabel = font.plainSubstrByWidth(petLabel, maxPetNameW - 6) + "..";
                    }
                    guiGraphics.drawString(font, Component.literal(petLabel), petX + 3, currentY + 1, 0xFFE8D8FF, false);
                    guiGraphics.drawString(font, Component.literal(rightTxt), petX + petW - 3 - rightW, currentY + 1, 0xFFCCCCCC, false);

                    int pBarX = petX + 3;
                    int pBarW = petW - 6;
                    int pBarY = currentY + 10;
                    guiGraphics.fill(pBarX, pBarY, pBarX + pBarW, pBarY + 2, 0xFF1A0A14);
                    int pFill = (int) (pBarW * pet.healthRatio());
                    if (pFill > 0) {
                        guiGraphics.fill(pBarX, pBarY, pBarX + pFill, pBarY + 2, pet.shadowSummon() ? 0xFFB066FF : 0xFF42D68A);
                    }
                    if (pet.isTimed()) {
                        int tFill = (int) (pBarW * pet.durationRatio());
                        guiGraphics.fill(pBarX, pBarY + 3, pBarX + pBarW, pBarY + 4, 0xFF120820);
                        if (tFill > 0) {
                            guiGraphics.fill(pBarX, pBarY + 3, pBarX + tFill, pBarY + 4, 0xFF66B8FF);
                        }
                    }
                    currentY += petH + 1;
                }
                currentY += 1;
            }
        }

        lastHudBottom = (int) (currentY * hudScale);
        guiGraphics.pose().popPose();
    }
}
