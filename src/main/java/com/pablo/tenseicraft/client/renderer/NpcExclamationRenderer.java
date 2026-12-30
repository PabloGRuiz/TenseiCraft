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
import com.pablo.tenseicraft.entities.TownswomanNpcEntity;
import com.pablo.tenseicraft.entities.WorldTravelerNpcEntity;
import com.pablo.tenseicraft.quests.PlayerQuestData;
import com.pablo.tenseicraft.quests.Quest;
import com.pablo.tenseicraft.quests.QuestRegistry;
import com.pablo.tenseicraft.ui.UiCategory;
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
 * Renderiza un ícono de exclamación ("!") o interrogación ("?") flotando sobre la cabeza de los NPCs
 * con código de color unificado con el mapa y minimapa:
 * - Dorado  = Historia Principal (Jake al inicio, inscripción al Gremio, hitos principales)
 * - Morado  = Facciones y eventos mayores (Segadores, Magos de la Corte, Mirai, Redfox)
 * - Verde   = Misiones secundarias y contratos (tablón del Gremio, Megu, contratos secundarios)
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID, value = Dist.CLIENT)
public class NpcExclamationRenderer {

    /** Categoría visual unificada para cabezas de NPCs, minimapa y mapa del mundo (paleta desde UiCategory). */
    public enum QuestCategory {
        MAIN(UiCategory.MAIN),
        FACTION(UiCategory.FACTION),
        SIDE(UiCategory.SIDE),
        /** Exclusivo para NPCs únicos reclutables (Kaelen, Erika) — color celeste brillante. */
        UNIQUE_COMPANION(UiCategory.COMPANION);

        public final UiCategory ui;
        public final int color;
        public final int border;

        QuestCategory(UiCategory ui) {
            this.ui = ui;
            this.color = ui.color;
            this.border = ui.border;
        }
    }

    /** Información completa del marcador de un NPC: categoría de color y si está listo para entregar ("?"). */
    public record MarkerInfo(QuestCategory category, boolean turnInReady) {}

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

        // Trabajador/Vasallo con alerta activa (sin energía, sobrecarga, cofre lleno, sin comida, etc.):
        // muestra un ícono de advertencia "!!" pulsante sobre su cabeza (sin spamear el chat).
        if (entity instanceof TownswomanNpcEntity worker) {
            TownswomanNpcEntity.WorkerAlert alert = worker.getWorkerAlert();
            if (alert != TownswomanNpcEntity.WorkerAlert.NONE
                    && entity.distanceToSqr(localPlayer) <= 1296.0D
                    && !NpcBarkRenderer.isActive(entity.getId())) {
                renderWorkerAlertGlyph(event, mc, entity, alert);
            }
            return;
        }

        // Fast-path: solo NPCs interactivos relevantes
        if (!isQuestBearingNpc(entity)) {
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

        MarkerInfo info = getMarkerInfo(entity, localPlayer, rpgData, questData);
        if (info == null) {
            return;
        }

        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource buffer = event.getMultiBufferSource();
        float partialTick = event.getPartialTick();

        float time = (entity.tickCount + partialTick) * 0.12F;
        float bob = Mth.sin(time) * 0.09F;
        float pulse = 1.0F + Mth.sin(time * 1.6F) * (info.turnInReady() || info.category() == QuestCategory.MAIN ? 0.09F : 0.06F);

        poseStack.pushPose();
        poseStack.translate(0.0D, entity.getBbHeight() + 1.05D + bob, 0.0D);
        poseStack.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
        float scale = 0.070F * pulse;
        // En Minecraft 1.21.1 cameraOrientation() ya mira a la cámara: X debe ser POSITIVO para evitar back-face culling
        poseStack.scale(scale, -scale, scale);

        Font font = mc.font;
        String glyph = info.turnInReady() ? "?" : "!";
        float x = -font.width(glyph) / 2.0F;
        float y = -font.lineHeight / 2.0F;
        Matrix4f matrix = poseStack.last().pose();

        int mainColor = info.category().color;
        int outlineColor = info.category().border;

        // Contorno grueso para máxima legibilidad sobre cualquier fondo
        font.drawInBatch(glyph, x - 1.0F, y, outlineColor, false, matrix, buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        font.drawInBatch(glyph, x + 1.0F, y, outlineColor, false, matrix, buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        font.drawInBatch(glyph, x, y - 1.0F, outlineColor, false, matrix, buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        font.drawInBatch(glyph, x, y + 1.0F, outlineColor, false, matrix, buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);

        // Glifo principal brillante
        font.drawInBatch(glyph, x, y, mainColor, false, matrix, buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);

        poseStack.popPose();
    }

    /**
     * Renderiza la doble exclamación de alerta ("!!") sobre un trabajador/vasallo que necesita atención.
     * Rojo (UiCategory.DANGER) para alertas críticas (sobrecarga / sin comida) y ámbar para avisos operativos.
     */
    private static void renderWorkerAlertGlyph(RenderLivingEvent.Post<?, ?> event, Minecraft mc,
                                               LivingEntity entity, TownswomanNpcEntity.WorkerAlert alert) {
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource buffer = event.getMultiBufferSource();
        float partialTick = event.getPartialTick();

        float time = (entity.tickCount + partialTick) * 0.14F;
        float bob = Mth.sin(time) * 0.10F;
        float pulse = 1.0F + Mth.sin(time * 2.2F) * 0.11F;

        poseStack.pushPose();
        poseStack.translate(0.0D, entity.getBbHeight() + 1.08D + bob, 0.0D);
        poseStack.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
        float scale = 0.072F * pulse;
        poseStack.scale(scale, -scale, scale);

        Font font = mc.font;
        String glyph = "!!";
        float x = -font.width(glyph) / 2.0F;
        float y = -font.lineHeight / 2.0F;
        Matrix4f matrix = poseStack.last().pose();

        boolean critical = alert == TownswomanNpcEntity.WorkerAlert.OVERLOADED
                || alert == TownswomanNpcEntity.WorkerAlert.NO_FOOD;
        int mainColor = critical ? UiCategory.DANGER.color : 0xFFFFAA22;
        int outlineColor = critical ? UiCategory.DANGER.border : 0xFF3A1E00;

        font.drawInBatch(glyph, x - 1.0F, y, outlineColor, false, matrix, buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        font.drawInBatch(glyph, x + 1.0F, y, outlineColor, false, matrix, buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        font.drawInBatch(glyph, x, y - 1.0F, outlineColor, false, matrix, buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        font.drawInBatch(glyph, x, y + 1.0F, outlineColor, false, matrix, buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        font.drawInBatch(glyph, x, y, mainColor, false, matrix, buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);

        poseStack.popPose();
    }

    public static boolean isQuestBearingNpc(LivingEntity entity) {
        return entity instanceof AliceNpcEntity
                || entity instanceof MiraiCaptainNpcEntity
                || entity instanceof GuildMasterNpcEntity
                || entity instanceof ElderWizardNpcEntity
                || entity instanceof MeguNpcEntity
                || entity instanceof RedfoxEntity
                || entity instanceof WorldTravelerNpcEntity
                || entity instanceof com.pablo.tenseicraft.entities.ShadowFrogNpcEntity
                || entity instanceof com.pablo.tenseicraft.entities.WindMasterNpcEntity
                || entity instanceof com.pablo.tenseicraft.entities.ErikaEntity;
    }

    /** Información detallada del indicador para el jugador local (usada por mapa, minimapa y cabeza del NPC). */
    public static MarkerInfo markerInfoFor(LivingEntity entity) {
        if (!isQuestBearingNpc(entity)) return null;
        Player localPlayer = Minecraft.getInstance().player;
        if (localPlayer == null) return null;
        PlayerRpgData rpgData = localPlayer.getData(ModAttachments.PLAYER_RPG_DATA);
        if (rpgData == null) return null;
        return getMarkerInfo(entity, localPlayer, rpgData, localPlayer.getData(ModAttachments.PLAYER_QUEST_DATA));
    }

    /** Estado numérico legacy del indicador (lo usa NpcBarkRenderer: 0 = nada, 1 = disponible, 2 = importante/entrega). */
    public static int markerFor(LivingEntity entity) {
        MarkerInfo info = markerInfoFor(entity);
        if (info == null) return 0;
        if (info.turnInReady() || info.category() == QuestCategory.MAIN || info.category() == QuestCategory.FACTION) {
            return 2;
        }
        return 1;
    }

    /**
     * Resuelve la categoría (MAIN > FACTION > SIDE) y si está lista para entregar ("?").
     */
    private static MarkerInfo getMarkerInfo(LivingEntity entity, Player localPlayer, PlayerRpgData rpgData, PlayerQuestData questData) {
        int rankIdx = rpgData.getRank().getIndex();

        // 1. Historia Principal: Jake (inicio, Percepción mejorada, Acto 2 Catacumbas y entrega Nota Cifrada)
        if (entity instanceof WorldTravelerNpcEntity) {
            if (!rpgData.hasMetWorldTraveler() || !rpgData.hasSkill("enhanced_perception")) {
                return new MarkerInfo(QuestCategory.MAIN, false);
            }
            if (questData != null && questData.isQuestActive("story_ch1_act2_cultist_castle")
                    && (questData.getProgress("story_ch1_act2_cultist_castle") >= 1
                        || localPlayer.getInventory().contains(new net.minecraft.world.item.ItemStack(com.pablo.tenseicraft.items.ModItems.CULT_CIPHER_NOTE.get())))) {
                return new MarkerInfo(QuestCategory.MAIN, true);
            }
            if (questData != null && questData.isQuestActive("story_ch1_act2_awakening")) {
                return new MarkerInfo(QuestCategory.MAIN, false);
            }
            return null;
        }

        // 1b. NPCs únicos reclutables (Exclamación CELESTE exclusiva)
        if (entity instanceof com.pablo.tenseicraft.entities.WindMasterNpcEntity kaelen) {
            if (kaelen.isDowned()) return null;
            boolean hasDash = rpgData.hasSkill("agility_dash");
            // Acto 1: desde Nivel 10 hasta aprender Dash
            if (!hasDash && rpgData.getRpgLevel() >= 10) {
                return new MarkerInfo(QuestCategory.UNIQUE_COMPANION, false);
            }
            // Acto 2: al ascender a Rango E, listo para el 2º duelo (aunque acompañe a alguien)
            if (hasDash && rankIdx >= AdventurerRank.E.getIndex() && !rpgData.hasSkill("wind_step")) {
                return new MarkerInfo(QuestCategory.UNIQUE_COMPANION, false);
            }
            return null;
        }

        if (entity instanceof com.pablo.tenseicraft.entities.ErikaEntity erika) {
            if (erika.isDowned() || erika.getState() != com.pablo.tenseicraft.entities.ErikaEntity.STATE_IDLE) {
                return null;
            }
            boolean hasPendingDuel = com.pablo.tenseicraft.court.CourtProgress.pendingDuel(rpgData, questData)
                    != com.pablo.tenseicraft.court.CourtProgress.DuelKind.NONE;
            if (hasPendingDuel) {
                return new MarkerInfo(QuestCategory.UNIQUE_COMPANION, false);
            }
            if (rpgData.hasCourtGrimoire() && !erika.isRecruitedBy(localPlayer)) {
                return new MarkerInfo(QuestCategory.UNIQUE_COMPANION, false);
            }
            return null;
        }

        // 2. Maestro del Gremio: Dorado (inscripción principal) > Verde (contratos secundarios)
        if (entity instanceof GuildMasterNpcEntity) {
            if (!rpgData.isGuildRegistered()) {
                return new MarkerInfo(QuestCategory.MAIN, false);
            }
            int guildAct = hasFactionQuestActivity(FactionType.ADVENTURERS_GUILD, rankIdx, questData);
            if (guildAct == 2) return new MarkerInfo(QuestCategory.SIDE, true);
            if (guildAct == 1) return new MarkerInfo(QuestCategory.SIDE, false);
            return null;
        }

        // 3. Alice (Segadores Espirituales — Morado)
        if (entity instanceof AliceNpcEntity) {
            if (rpgData.isAliceQuestActive() && rpgData.isAliceQuestCompleted()) {
                return new MarkerInfo(QuestCategory.FACTION, true);
            }
            if (rankIdx >= AdventurerRank.D.getIndex() && !rpgData.hasReceivedSpiritualSword() && !rpgData.isAliceQuestActive()) {
                return new MarkerInfo(QuestCategory.FACTION, false);
            }
            if (rpgData.hasReceivedSpiritualSword() && !rpgData.isReaperEmblemUnlocked()) {
                boolean active = questData != null && questData.isQuestActive("reaper_squad_voidborns");
                boolean done = questData != null && questData.isCompleted("reaper_squad_voidborns");
                if (done) return new MarkerInfo(QuestCategory.FACTION, true);
                if (!active) return new MarkerInfo(QuestCategory.FACTION, false);
            }
            // Contratos repetibles de cacería de Alice -> SIDE (pruebas y trama de facción siguen en FACTION)
            int reaperAct = hasFactionQuestActivity(FactionType.SPIRITUAL_REAPERS, rankIdx, questData);
            if (reaperAct == 2) return new MarkerInfo(QuestCategory.SIDE, true);
            if (reaperAct == 1) return new MarkerInfo(QuestCategory.SIDE, false);
            return null;
        }

        // 4. Capitana Mirai (Segadores Espirituales — Morado)
        if (entity instanceof MiraiCaptainNpcEntity) {
            if (rpgData.getPendingInvasionReports() > 0) {
                return new MarkerInfo(QuestCategory.FACTION, true);
            }
            if (!rpgData.isMiraiRecruited()) {
                return new MarkerInfo(QuestCategory.FACTION, false);
            }
            if (!rpgData.isMiraiSubLieutenant()
                    && MiraiCaptainNpcEntity.hasAwakenedSwordOrPrimordial(localPlayer, rpgData)) {
                return new MarkerInfo(QuestCategory.FACTION, true);
            }
            if (rankIdx >= AdventurerRank.B.getIndex() && rpgData.hasReceivedSpiritualSword()
                    && (questData == null || !questData.isQuestClaimed("alice_cultist_hunt"))) {
                boolean done = questData != null && questData.isCompleted("alice_cultist_hunt");
                return new MarkerInfo(QuestCategory.FACTION, done);
            }
            return null;
        }

        // 5. Hechicero Anciano (Magos de la Corte — Morado para historia de facción, Verde para contratos rotativos)
        if (entity instanceof ElderWizardNpcEntity) {
            boolean rejected = questData != null && (questData.isQuestActive(com.pablo.tenseicraft.court.CourtProgress.Q_ERIKA_TRIAL)
                    || (questData.isQuestActive(com.pablo.tenseicraft.court.CourtProgress.Q_ERIKA_SPECIAL_TRIAL)
                        && !questData.isCompleted(com.pablo.tenseicraft.court.CourtProgress.Q_ERIKA_SPECIAL_TRIAL)));
            if (rankIdx >= AdventurerRank.D.getIndex() && !rpgData.hasCourtGrimoire() && !rejected) {
                return new MarkerInfo(QuestCategory.FACTION, false);
            }
            if (questData != null && questData.isCompleted(com.pablo.tenseicraft.court.CourtProgress.Q_FIRST_MISSIONS)) {
                return new MarkerInfo(QuestCategory.FACTION, true);
            }
            if (rpgData.hasCourtGrimoire() && !rpgData.isCourtMantleAwarded()) {
                boolean active = questData != null && questData.isQuestActive("court_rogue_mage_hunt");
                boolean done = questData != null && questData.isCompleted("court_rogue_mage_hunt");
                if (done) return new MarkerInfo(QuestCategory.FACTION, true);
                if (!active) return new MarkerInfo(QuestCategory.FACTION, false);
            }
            if (com.pablo.tenseicraft.court.CourtProgress.eclipseReady(rpgData, questData)
                    && !com.pablo.tenseicraft.court.CourtProgress.eclipseDone(questData)
                    && questData != null && !questData.isQuestActive(com.pablo.tenseicraft.court.CourtProgress.Q_ECLIPSE_LETTER)
                    && !questData.isQuestActive(com.pablo.tenseicraft.court.CourtProgress.Q_ECLIPSE_INVASION)) {
                return new MarkerInfo(QuestCategory.FACTION, false);
            }
            int courtAct = hasFactionQuestActivity(FactionType.COURT_MAGES, rankIdx, questData);
            if (courtAct == 2) return new MarkerInfo(QuestCategory.SIDE, true);
            if (courtAct == 1) return new MarkerInfo(QuestCategory.SIDE, false);
            return null;
        }

        // 6. Redfox (Furia Primordial — evento de facción Morado)
        if (entity instanceof RedfoxEntity) {
            boolean highOrIrregular = rpgData.getSoulDensity() == SoulDensity.HIGH
                    || rpgData.getSoulDensity() == SoulDensity.IRREGULAR;
            if (highOrIrregular && !rpgData.isPrimordialFuryTrained()) {
                return new MarkerInfo(QuestCategory.FACTION, false);
            }
            return null;
        }

        // 7. Megu (Herrería / Yunque Mágico — Secundaria Verde)
        if (entity instanceof MeguNpcEntity) {
            if (!rpgData.isMeguAnvilUnlocked()) {
                return new MarkerInfo(QuestCategory.SIDE, false);
            }
            return null;
        }

        // 8. Patronos de magia temprana: Croaky y Tomper (Secundaria Verde)
        if (entity instanceof com.pablo.tenseicraft.entities.ShadowFrogNpcEntity
                || entity instanceof com.pablo.tenseicraft.entities.TomperNpcEntity) {
            var patron = entity instanceof com.pablo.tenseicraft.entities.TomperNpcEntity
                    ? com.pablo.tenseicraft.world.arena.PatronArenaManager.Patron.TOMPER
                    : com.pablo.tenseicraft.world.arena.PatronArenaManager.Patron.CROAKY;
            int state = com.pablo.tenseicraft.quests.PatronFavorQuests.state(localPlayer, patron, rpgData, questData);
            if (state == com.pablo.tenseicraft.quests.PatronFavorQuests.STATE_GATHER_READY
                    || state == com.pablo.tenseicraft.quests.PatronFavorQuests.STATE_RETURN) {
                return new MarkerInfo(QuestCategory.SIDE, true);
            }
            if (state == com.pablo.tenseicraft.quests.PatronFavorQuests.STATE_OFFER) return new MarkerInfo(QuestCategory.SIDE, false);
            return null;
        }

        return null;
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
