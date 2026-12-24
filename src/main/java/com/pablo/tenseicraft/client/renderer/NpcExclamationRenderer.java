package com.pablo.tenseicraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.FactionType;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.SoulDensity;
import com.pablo.tenseicraft.entities.AliceNpcEntity;
import com.pablo.tenseicraft.entities.ElderWizardNpcEntity;
import com.pablo.tenseicraft.entities.GuildMasterNpcEntity;
import com.pablo.tenseicraft.entities.MeguNpcEntity;
import com.pablo.tenseicraft.entities.MiraiCaptainNpcEntity;
import com.pablo.tenseicraft.entities.RedfoxEntity;
import com.pablo.tenseicraft.entities.WorldTravelerNpcEntity;
import com.pablo.tenseicraft.quests.PlayerQuestData;
import com.pablo.tenseicraft.quests.Quest;
import com.pablo.tenseicraft.quests.QuestRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import org.joml.Matrix4f;

/**
 * Renderiza un ícono de exclamación grande ("!") flotando sobre la cabeza de los NPCs
 * siempre que tengan misiones disponibles, recompensas listas para reclamar o eventos nuevos para el jugador.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID, value = Dist.CLIENT)
public class NpcExclamationRenderer {

    @SubscribeEvent
    public static void onRenderLivingPost(RenderLivingEvent.Post<?, ?> event) {
        Minecraft mc = Minecraft.getInstance();
        Player localPlayer = mc.player;
        if (localPlayer == null || mc.screen != null) {
            return;
        }

        LivingEntity entity = event.getEntity();
        if (!entity.isAlive() || entity.isInvisible()) {
            return;
        }

        // Fast-path: solo NPCs interactivos relevantes
        if (!(entity instanceof AliceNpcEntity
                || entity instanceof MiraiCaptainNpcEntity
                || entity instanceof GuildMasterNpcEntity
                || entity instanceof ElderWizardNpcEntity
                || entity instanceof MeguNpcEntity
                || entity instanceof RedfoxEntity
                || entity instanceof WorldTravelerNpcEntity)) {
            return;
        }

        if (entity.distanceToSqr(localPlayer) > 1296.0D) { // 36 bloques
            return;
        }
        if (NpcBarkRenderer.isActive(entity.getId())) {
            return; // El globo de saludo ocupa ese lugar
        }

        PlayerRpgData rpgData = localPlayer.getData(ModAttachments.PLAYER_RPG_DATA);
        if (rpgData == null) {
            return;
        }
        PlayerQuestData questData = localPlayer.getData(ModAttachments.PLAYER_QUEST_DATA);

        int markerState = getMarkerState(entity, localPlayer, rpgData, questData);
        if (markerState == 0) {
            return;
        }

        // markerState == 2 -> Dorado intenso (evento importante o entrega lista)
        // markerState == 1 -> Amarillo dorado (misiones disponibles)
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource buffer = event.getMultiBufferSource();
        float partialTick = event.getPartialTick();

        float time = (entity.tickCount + partialTick) * 0.12F;
        float bob = Mth.sin(time) * 0.09F;
        float pulse = 1.0F + Mth.sin(time * 1.6F) * 0.07F;

        poseStack.pushPose();
        poseStack.translate(0.0D, entity.getBbHeight() + 1.05D + bob, 0.0D);
        poseStack.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
        float scale = 0.068F * pulse;
        // En Minecraft 1.21.1 cameraOrientation() ya mira a la cámara: X debe ser POSITIVO para evitar back-face culling
        poseStack.scale(scale, -scale, scale);

        Font font = mc.font;
        String glyph = "!";
        float x = -font.width(glyph) / 2.0F;
        float y = -font.lineHeight / 2.0F;
        Matrix4f matrix = poseStack.last().pose();

        int mainColor = (markerState == 2) ? 0xFFFFD426 : 0xFFFFEA55;
        int outlineColor = (markerState == 2) ? 0xFF6B2D00 : 0xFF4A2E00;

        // Contorno grueso para máxima legibilidad sobre cualquier fondo
        font.drawInBatch(glyph, x - 1.0F, y, outlineColor, false, matrix, buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        font.drawInBatch(glyph, x + 1.0F, y, outlineColor, false, matrix, buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        font.drawInBatch(glyph, x, y - 1.0F, outlineColor, false, matrix, buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        font.drawInBatch(glyph, x, y + 1.0F, outlineColor, false, matrix, buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);

        // Glifo principal brillante
        font.drawInBatch(glyph, x, y, mainColor, false, matrix, buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);

        poseStack.popPose();
    }

    /** Estado del indicador para el jugador local (lo usa también el globo de saludo). */
    public static int markerFor(LivingEntity entity) {
        Player localPlayer = Minecraft.getInstance().player;
        if (localPlayer == null) return 0;
        PlayerRpgData rpgData = localPlayer.getData(ModAttachments.PLAYER_RPG_DATA);
        if (rpgData == null) return 0;
        return getMarkerState(entity, localPlayer, rpgData, localPlayer.getData(ModAttachments.PLAYER_QUEST_DATA));
    }

    /**
     * @return 0 = sin indicador, 1 = misiones disponibles, 2 = evento / recompensa importante lista
     */
    private static int getMarkerState(LivingEntity entity, Player localPlayer, PlayerRpgData rpgData, PlayerQuestData questData) {
        int rankIdx = rpgData.getRank().getIndex();

        if (entity instanceof AliceNpcEntity) {
            // 1. Prueba espiritual lista para entregar o disponible en Rango D+
            if (rpgData.isAliceQuestActive() && rpgData.isAliceQuestCompleted()) {
                return 2;
            }
            if (rankIdx >= AdventurerRank.D.getIndex() && !rpgData.hasReceivedSpiritualSword() && !rpgData.isAliceQuestActive()) {
                return 2;
            }
            // 1.5. Misión de escuadrón para obtener el Emblema de los Segadores
            if (rpgData.hasReceivedSpiritualSword() && !rpgData.isReaperEmblemUnlocked()) {
                boolean active = questData != null && questData.isQuestActive("reaper_squad_voidborns");
                boolean done = questData != null && questData.isCompleted("reaper_squad_voidborns");
                if (!active || done) {
                    return 2;
                }
            }
            // 2. Evento de Caza del Cultista en Rango B+
            if (rankIdx >= AdventurerRank.B.getIndex() && rpgData.hasReceivedSpiritualSword()
                    && (questData == null || !questData.isQuestClaimed("alice_cultist_hunt"))) {
                return 2;
            }
            // 3. Misiones de los Segadores Espirituales disponibles o listas para cobrar
            return hasFactionQuestActivity(FactionType.SPIRITUAL_REAPERS, rankIdx, questData);
        }

        if (entity instanceof MiraiCaptainNpcEntity) {
            if (!rpgData.isMiraiRecruited() || rpgData.getPendingInvasionReports() > 0) {
                return 2;
            }
            if (!rpgData.isMiraiSubLieutenant()
                    && MiraiCaptainNpcEntity.hasAwakenedSwordOrPrimordial(localPlayer, rpgData)) {
                return 2;
            }
            return 0;
        }

        if (entity instanceof GuildMasterNpcEntity) {
            if (!rpgData.isGuildRegistered()) {
                return 2;
            }
            return hasFactionQuestActivity(FactionType.ADVENTURERS_GUILD, rankIdx, questData);
        }

        if (entity instanceof ElderWizardNpcEntity) {
            // El rechazado ya no tiene nada que hacer con el Hechicero: es Erika quien lo buscará
            boolean rejected = questData != null && questData.isQuestActive(com.pablo.tenseicraft.court.CourtProgress.Q_ERIKA_TRIAL);
            if (rankIdx >= AdventurerRank.D.getIndex() && !rpgData.hasCourtGrimoire() && !rejected) {
                return 2;
            }
            if (questData != null && questData.isCompleted(com.pablo.tenseicraft.court.CourtProgress.Q_FIRST_MISSIONS)) {
                return 2;
            }
            if (rpgData.hasCourtGrimoire() && !rpgData.isCourtMantleAwarded()) {
                boolean active = questData != null && questData.isQuestActive("court_rogue_mage_hunt");
                boolean done = questData != null && questData.isCompleted("court_rogue_mage_hunt");
                if (!active || done) {
                    return 2;
                }
            }
            if (com.pablo.tenseicraft.court.CourtProgress.eclipseReady(rpgData, questData)
                    && !com.pablo.tenseicraft.court.CourtProgress.eclipseDone(questData)
                    && questData != null && !questData.isQuestActive(com.pablo.tenseicraft.court.CourtProgress.Q_ECLIPSE_LETTER)
                    && !questData.isQuestActive(com.pablo.tenseicraft.court.CourtProgress.Q_ECLIPSE_INVASION)) {
                return 2;
            }
            return hasFactionQuestActivity(FactionType.COURT_MAGES, rankIdx, questData);
        }

        if (entity instanceof MeguNpcEntity) {
            if (!rpgData.isMeguAnvilUnlocked()) {
                return 2;
            }
            return 0;
        }

        if (entity instanceof RedfoxEntity) {
            boolean highOrIrregular = rpgData.getSoulDensity() == SoulDensity.HIGH
                    || rpgData.getSoulDensity() == SoulDensity.IRREGULAR;
            if (highOrIrregular && !rpgData.isPrimordialFuryTrained()) {
                return 2;
            }
            return 0;
        }

        if (entity instanceof WorldTravelerNpcEntity) {
            if (!rpgData.hasMetWorldTraveler() || !rpgData.hasSkill("enhanced_perception")) {
                return 2;
            }
            return 0;
        }

        return 0;
    }

    private static int hasFactionQuestActivity(FactionType faction, int playerRankIdx, PlayerQuestData questData) {
        if (questData == null) {
            return 0;
        }
        boolean hasAvailable = false;
        for (Quest quest : QuestRegistry.getAllQuests()) {
            if (quest.isMain()) continue;
            FactionType qFaction = quest.faction() != null ? quest.faction() : FactionType.ADVENTURERS_GUILD;
            if (qFaction != faction) continue;
            if (quest.requiredRank() != null && playerRankIdx < quest.requiredRank().getIndex()) continue;

            String qId = quest.id();
            if (questData.isQuestActive(qId)) {
                if (questData.getProgress(qId) >= quest.targetCount()) {
                    return 2; // Lista para reclamar
                }
            } else if (!questData.isQuestClaimed(qId) || quest.repeatable()) {
                hasAvailable = true;
            }
        }
        return hasAvailable ? 1 : 0;
    }
}
