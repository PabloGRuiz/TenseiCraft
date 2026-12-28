package com.pablo.tenseicraft.client.gui;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.map.ClientVoidInvasions;
import com.pablo.tenseicraft.client.map.ClientWaypointManager;
import com.pablo.tenseicraft.client.map.MapIcons;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.entities.AliceNpcEntity;
import com.pablo.tenseicraft.entities.ElderWizardNpcEntity;
import com.pablo.tenseicraft.entities.GuildMasterNpcEntity;
import com.pablo.tenseicraft.entities.MeguNpcEntity;
import com.pablo.tenseicraft.entities.RedfoxEntity;
import com.pablo.tenseicraft.entities.ReimuNpcEntity;
import com.pablo.tenseicraft.entities.WindMasterNpcEntity;
import com.pablo.tenseicraft.entities.WorldTravelerNpcEntity;
import com.pablo.tenseicraft.mobs.BossScalingHandler;
import com.pablo.tenseicraft.party.ClientPartyData;
import com.pablo.tenseicraft.network.SyncVoidInvasionsPayload;
import com.pablo.tenseicraft.party.PartyMemberInfo;
import com.pablo.tenseicraft.ui.UiCategory;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Minimapa nativo circular de TenseiCraft con acabado RPG profesional:
 * - Topología de superficie con tinte de bioma (pasto, follaje, agua), batimetría de profundidad,
 *   sombreado direccional NW, curvas de nivel suaves y bisel ornamental circular dorado/obsidiana.
 * - Integrado con habilidades del mod:
 *   - Base: marcador direccional del jugador (360° suave).
 *   - Grupo (Party): puntos verdes brillantes (siempre visibles en grupo).
 *   - Percepción Mejorada ("enhanced_perception"): rombos dorados para NPCs importantes / de misión.
 *   - Zona Mágica (Mana Zone) / futuras habilidades: comunes (blanco), hostiles (rojo), jefes (rombo morado).
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID, value = Dist.CLIENT)
public class TenseiMinimapHud {

    public static final String SKILL_ENHANCED_PERCEPTION = "enhanced_perception";

    private static final int TEX_SIZE = 112;       // Resolución de la textura (112x112 bloques, 1px = 1 bloque)
    private static final int DISPLAY_SIZE = 102;   // Tamaño circular en pantalla
    private static final int HALF_TEX = TEX_SIZE / 2;
    private static final float DISPLAY_HALF = DISPLAY_SIZE / 2.0F;
    private static final float OUTER_RADIUS = HALF_TEX - 1.0F;
    private static final float BEZEL_INNER_RADIUS = OUTER_RADIUS - 4.2F;
    private static final float MAP_CONTENT_RADIUS = BEZEL_INNER_RADIUS - 1.0F;
    private static final int MARGIN = 10;
    private static final int PILL_HEIGHT = 15;

    private static DynamicTexture mapTexture;
    private static ResourceLocation mapTextureLocation;
    private static int lastCenterX = Integer.MIN_VALUE;
    private static int lastCenterZ = Integer.MIN_VALUE;
    private static String lastDimensionId = "";
    private static long lastBakeGameTime = Long.MIN_VALUE;
    private static boolean lastRadarRingState = false;

    private static boolean minimapEnabled = true;

    public static void setMinimapEnabled(boolean enabled) {
        minimapEnabled = enabled;
    }

    public static boolean isMinimapVisible() {
        Minecraft mc = Minecraft.getInstance();
        return minimapEnabled && mc.player != null && mc.level != null && !mc.options.hideGui && mc.screen == null;
    }

    public static int getMinimapBottomY() {
        if (!isMinimapVisible()) {
            return 0;
        }
        return MARGIN + DISPLAY_SIZE + PILL_HEIGHT + 8;
    }

    public static int getMinimapLeftX(int guiWidth) {
        return guiWidth - DISPLAY_SIZE - MARGIN - 4;
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiLayerEvent.Post event) {
        if (!event.getName().equals(VanillaGuiLayers.CHAT)) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (!isMinimapVisible()) {
            return;
        }
        Player player = mc.player;

        ensureTextureInitialized(mc);
        if (mapTexture == null || mapTextureLocation == null) {
            return;
        }

        PlayerRpgData rpgData = player.getData(ModAttachments.PLAYER_RPG_DATA);
        long gameTime = mc.level.getGameTime();
        boolean radarActive = canSeeImportantNpcs(rpgData, gameTime) || canSeeHostileAndBosses(rpgData, gameTime);

        int centerX = Mth.floor(player.getX());
        int centerZ = Mth.floor(player.getZ());
        String dimId = mc.level.dimension().location().toString();

        // Re-genera la textura topográfica circular solo al moverse de bloque, cambiar de dimensión, cambiar radar o cada 20 ticks
        if (centerX != lastCenterX || centerZ != lastCenterZ
                || !dimId.equals(lastDimensionId)
                || radarActive != lastRadarRingState
                || (gameTime - lastBakeGameTime) >= 20L) {
            bakeCircularTopology(mc.level, centerX, centerZ, radarActive);
            lastCenterX = centerX;
            lastCenterZ = centerZ;
            lastDimensionId = dimId;
            lastRadarRingState = radarActive;
            lastBakeGameTime = gameTime;
        }

        GuiGraphics gui = event.getGuiGraphics();
        Font font = mc.font;
        int screenW = gui.guiWidth();

        int mapX = screenW - DISPLAY_SIZE - MARGIN;
        int mapY = MARGIN;
        float centerScreenX = mapX + DISPLAY_HALF;
        float centerScreenY = mapY + DISPLAY_HALF;

        // 1. Textura circular de topología + bisel ornamental con alpha blending suave
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        gui.blit(mapTextureLocation, mapX, mapY, DISPLAY_SIZE, DISPLAY_SIZE, 0.0F, 0.0F, TEX_SIZE, TEX_SIZE, TEX_SIZE, TEX_SIZE);
        RenderSystem.disableBlend();

        // 1b. Zonas de Invasión del Vacío (disco recortado al círculo, o indicador en el borde si están lejos)
        renderVoidInvasionOverlay(gui, player, centerScreenX, centerScreenY);

        // 2. Puntos de entidades (recortados estrictamente al interior del círculo)
        renderEntityDots(gui, mc.level, player, rpgData, centerScreenX, centerScreenY);
        renderPartyMembers(gui, mc, player, centerScreenX, centerScreenY);

        // 2b. Waypoints personalizados y objetivos dorados de misiones (cartas/entregas) — fijados al borde si están lejos
        renderWaypointsAndQuestMarkers(gui, mc, player, centerScreenX, centerScreenY);

        // 3. Flecha direccional suave del jugador (360°)
        renderSmoothPlayerArrow(gui, player, centerScreenX, centerScreenY);

        // 4. Insignias cardinales sobre el bisel (N resaltado en dorado-carmesí)
        drawCardinalBadge(gui, font, "N", Math.round(centerScreenX), mapY - 2, 0xFFFFD859, 0xE63D1418, 0xFFE5A93C);
        drawCardinalBadge(gui, font, "S", Math.round(centerScreenX), mapY + DISPLAY_SIZE - 7, 0xFFD5DEEC, 0xCC0D121E, 0xFF5A6B8A);
        drawCardinalBadge(gui, font, "W", mapX + 1, Math.round(centerScreenY) - 4, 0xFFD5DEEC, 0xCC0D121E, 0xFF5A6B8A);
        drawCardinalBadge(gui, font, "E", mapX + DISPLAY_SIZE - 1, Math.round(centerScreenY) - 4, 0xFFD5DEEC, 0xCC0D121E, 0xFF5A6B8A);

        // 5. Cápsula inferior elegante con coordenadas e indicadores de radar activo
        renderFooterPill(gui, font, centerScreenX, mapY + DISPLAY_SIZE + 4, centerX, Mth.floor(player.getY()), centerZ, rpgData, gameTime);
    }

    private static void drawCardinalBadge(GuiGraphics gui, Font font, String letter, int cx, int y,
                                          int textColor, int bgColor, int borderColor) {
        int boxW = 9;
        int boxH = 9;
        int x0 = cx - boxW / 2;
        gui.fill(x0, y, x0 + boxW, y + boxH, bgColor);
        gui.renderOutline(x0, y, boxW, boxH, borderColor);
        gui.pose().pushPose();
        float s = 0.72F;
        gui.pose().scale(s, s, 1.0F);
        gui.drawCenteredString(font, letter, Math.round(cx / s), Math.round((y + 1.8F) / s), textColor);
        gui.pose().popPose();
    }

    private static void renderFooterPill(GuiGraphics gui, Font font, float centerScreenX, int pillY,
                                         int x, int y, int z, PlayerRpgData rpgData, long gameTime) {
        boolean hasPerception = canSeeImportantNpcs(rpgData, gameTime);
        boolean hasManaZone = rpgData != null && rpgData.isManaZoneActive(gameTime);

        String coordsText = x + "  " + y + "  " + z;
        float scale = 0.76F;
        int scaledTextW = Math.round(font.width(coordsText) * scale);
        int extraBadgesW = (hasPerception ? 9 : 0) + (hasManaZone ? 9 : 0);
        int pillW = Math.max(76, scaledTextW + extraBadgesW + 14);
        int pillX = Math.round(centerScreenX - pillW / 2.0F);

        // Sombra suave + fondo cristal oscuro + borde doble sutil
        gui.fill(pillX - 1, pillY + 1, pillX + pillW + 1, pillY + PILL_HEIGHT + 1, 0x55000000);
        gui.fill(pillX, pillY, pillX + pillW, pillY + PILL_HEIGHT, 0xDE0B0F1B);
        int borderCol = hasManaZone ? 0xFF55DDFF : (hasPerception ? 0xFFD4AF37 : 0xFF475573);
        gui.renderOutline(pillX, pillY, pillW, PILL_HEIGHT, borderCol);
        // Línea de brillo superior
        gui.fill(pillX + 1, pillY + 1, pillX + pillW - 1, pillY + 2, 0x26FFFFFF);

        int textOffsetX = (hasPerception || hasManaZone) ? (extraBadgesW / 2) : 0;
        gui.pose().pushPose();
        gui.pose().scale(scale, scale, 1.0F);
        gui.drawCenteredString(font, Component.literal(coordsText),
                Math.round((centerScreenX - textOffsetX) / scale),
                Math.round((pillY + 4.0F) / scale),
                0xFFE4ECF7);
        gui.pose().popPose();

        // Pequeños íconos de estado de percepción a la derecha dentro de la cápsula
        int badgeX = pillX + pillW - 8;
        int badgeY = pillY + 5;
        if (hasManaZone) {
            drawDiamond(gui, badgeX, badgeY + 2, 2, 0xFF55EEFF, 0xFF0A3248);
            badgeX -= 8;
        }
        if (hasPerception) {
            drawDiamond(gui, badgeX, badgeY + 2, 2, 0xFFFFD700, 0xFF4A2E00);
        }
    }

    private static void ensureTextureInitialized(Minecraft mc) {
        if (mapTexture == null) {
            mapTexture = new DynamicTexture(TEX_SIZE, TEX_SIZE, true);
            mapTextureLocation = mc.getTextureManager().register("tenseicraft_minimap_surface", mapTexture);
        }
    }

    /**
     * Genera la textura circular de topología de superficie con tinte de bioma,
     * profundidad de agua, sombreado direccional NW, curvas de nivel y bisel ornamental.
     */
    private static void bakeCircularTopology(Level level, int centerX, int centerZ, boolean showRadarRing) {
        NativeImage img = mapTexture.getPixels();
        if (img == null) return;

        int minY = level.getMinBuildHeight();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int[] heights = new int[TEX_SIZE * TEX_SIZE];
        int[] baseColors = new int[TEX_SIZE * TEX_SIZE];
        boolean[] isWater = new boolean[TEX_SIZE * TEX_SIZE];

        // 1. Muestreo de superficie solo dentro del radio visible (+1px de margen para sombreado)
        float sampleRadiusSq = (MAP_CONTENT_RADIUS + 2.5F) * (MAP_CONTENT_RADIUS + 2.5F);
        for (int pz = 0; pz < TEX_SIZE; pz++) {
            float dz = (pz + 0.5F) - HALF_TEX;
            int wz = centerZ - HALF_TEX + pz;
            for (int px = 0; px < TEX_SIZE; px++) {
                float dx = (px + 0.5F) - HALF_TEX;
                int idx = pz * TEX_SIZE + px;
                if (dx * dx + dz * dz > sampleRadiusSq) {
                    heights[idx] = minY;
                    baseColors[idx] = 0x0B0F1A;
                    continue;
                }

                int wx = centerX - HALF_TEX + px;
                if (!level.hasChunk(wx >> 4, wz >> 4)) {
                    heights[idx] = minY;
                    baseColors[idx] = 0x0F1524;
                    continue;
                }

                int surfaceY = level.getHeight(Heightmap.Types.WORLD_SURFACE, wx, wz) - 1;
                if (surfaceY < minY) {
                    heights[idx] = minY;
                    baseColors[idx] = 0x0F1524;
                    continue;
                }

                pos.set(wx, surfaceY, wz);
                BlockState state = level.getBlockState(pos);
                while (surfaceY > minY && state.getMapColor(level, pos) == MapColor.NONE) {
                    surfaceY--;
                    pos.set(wx, surfaceY, wz);
                    state = level.getBlockState(pos);
                }

                heights[idx] = surfaceY;
                FluidState fluid = state.getFluidState();
                if (!fluid.isEmpty() && fluid.is(FluidTags.WATER)) {
                    isWater[idx] = true;
                    // Batimetría: medir profundidad hasta 10 bloques para gradiente realista de costa a profundo
                    int depth = 1;
                    while (depth < 10 && surfaceY - depth > minY) {
                        pos.set(wx, surfaceY - depth, wz);
                        if (!level.getFluidState(pos).is(FluidTags.WATER)) {
                            break;
                        }
                        depth++;
                    }
                    pos.set(wx, surfaceY, wz);
                    int waterTint = BiomeColors.getAverageWaterColor(level, pos);
                    float depthFactor = Mth.clamp(1.08F - depth * 0.068F, 0.48F, 1.05F);
                    int wr = Mth.clamp((int) (((waterTint >> 16) & 0xFF) * depthFactor * 0.72F), 14, 150);
                    int wg = Mth.clamp((int) (((waterTint >> 8) & 0xFF) * depthFactor * 0.88F), 32, 200);
                    int wb = Mth.clamp((int) ((waterTint & 0xFF) * depthFactor * 1.05F), 62, 235);
                    baseColors[idx] = (wr << 16) | (wg << 8) | wb;
                } else {
                    baseColors[idx] = resolveSurfaceBlockColor(level, pos, state);
                }
            }
        }

        // 2. Composición final: topografía sombreada + viñeta interior + bisel ornamental circular anti-aliased
        float radarRingR = MAP_CONTENT_RADIUS * 0.52F;

        for (int pz = 0; pz < TEX_SIZE; pz++) {
            float dz = (pz + 0.5F) - HALF_TEX;
            for (int px = 0; px < TEX_SIZE; px++) {
                float dx = (px + 0.5F) - HALF_TEX;
                float dist = (float) Math.sqrt(dx * dx + dz * dz);

                // Fuera del círculo exterior -> transparente
                if (dist > OUTER_RADIUS + 0.8F) {
                    img.setPixelRGBA(px, pz, 0x00000000);
                    continue;
                }

                // Bisel ornamental (anillo metálico oscuro con filete dorado y brillo direccional NW)
                if (dist >= BEZEL_INNER_RADIUS) {
                    float edgeAlpha = Mth.clamp((OUTER_RADIUS + 0.8F - dist) / 1.1F, 0.0F, 1.0F);
                    float lightAngle = (-dx - dz) / Math.max(1.0F, dist * 1.414F); // +1 en NW, -1 en SE
                    float bezelPos = (dist - BEZEL_INNER_RADIUS) / (OUTER_RADIUS - BEZEL_INNER_RADIUS);

                    int br, bg, bb;
                    if (bezelPos < 0.22F) {
                        // Borde interno dorado fino
                        float spec = 0.85F + lightAngle * 0.22F;
                        br = Mth.clamp((int) (212 * spec), 0, 255);
                        bg = Mth.clamp((int) (168 * spec), 0, 255);
                        bb = Mth.clamp((int) (68 * spec), 0, 255);
                    } else if (bezelPos < 0.78F) {
                        // Cuerpo principal de obsidiana / acero oscuro
                        float spec = 0.90F + lightAngle * 0.18F;
                        br = Mth.clamp((int) (24 * spec), 0, 255);
                        bg = Mth.clamp((int) (31 * spec), 0, 255);
                        bb = Mth.clamp((int) (49 * spec), 0, 255);
                    } else {
                        // Filo exterior metálico azul-dorado sutil
                        float spec = 0.85F + lightAngle * 0.25F;
                        br = Mth.clamp((int) (132 * spec), 0, 255);
                        bg = Mth.clamp((int) (118 * spec), 0, 255);
                        bb = Mth.clamp((int) (88 * spec), 0, 255);
                    }

                    int a = Mth.clamp((int) (edgeAlpha * 246.0F), 0, 255);
                    img.setPixelRGBA(px, pz, packAbgr(a, br, bg, bb));
                    continue;
                }

                // Interior del mapa topográfico
                int idx = pz * TEX_SIZE + px;
                int rgb = baseColors[idx];
                int h = heights[idx];
                int r = (rgb >> 16) & 0xFF;
                int g = (rgb >> 8) & 0xFF;
                int b = rgb & 0xFF;

                if (!isWater[idx]) {
                    int hNorth = (pz > 0) ? heights[(pz - 1) * TEX_SIZE + px] : h;
                    int hWest = (px > 0) ? heights[pz * TEX_SIZE + (px - 1)] : h;
                    int slope = (h - hNorth) + (h - hWest);

                    float shade;
                    if (slope > 0) {
                        shade = Math.min(1.26F, 1.0F + slope * 0.072F);
                    } else if (slope < 0) {
                        shade = Math.max(0.66F, 1.0F + slope * 0.082F);
                    } else {
                        shade = 0.97F + Mth.clamp((h - 64) * 0.0016F, -0.07F, 0.09F);
                    }

                    // Curvas de nivel suaves cada 6 bloques en pendientes
                    if (h > minY && (h % 6 == 0) && slope != 0) {
                        shade *= 0.91F;
                    }

                    r = Mth.clamp((int) (r * shade), 0, 255);
                    g = Mth.clamp((int) (g * shade), 0, 255);
                    b = Mth.clamp((int) (b * shade), 0, 255);
                }

                // Sombra viñeta interior junto al bisel para sensación de lente/profundidad
                float rimT = Mth.clamp((dist - (BEZEL_INNER_RADIUS - 7.5F)) / 7.5F, 0.0F, 1.0F);
                if (rimT > 0.0F) {
                    float vig = 1.0F - rimT * rimT * 0.34F;
                    r = (int) (r * vig);
                    g = (int) (g * vig);
                    b = (int) (b * vig);
                }

                // Anillo de radar ultra-sutil al 52% del radio cuando hay percepción/zona mágica activa
                if (showRadarRing && Math.abs(dist - radarRingR) < 0.55F) {
                    r = Mth.clamp(r + 22, 0, 255);
                    g = Mth.clamp(g + 20, 0, 255);
                    b = Mth.clamp(b + 12, 0, 255);
                }

                img.setPixelRGBA(px, pz, packAbgr(242, r, g, b));
            }
        }

        mapTexture.upload();
    }

    private static int resolveSurfaceBlockColor(Level level, BlockPos pos, BlockState state) {
        if (state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.SHORT_GRASS) || state.is(Blocks.TALL_GRASS) || state.is(Blocks.FERN)) {
            return blendRgb(BiomeColors.getAverageGrassColor(level, pos), 0x4E8E3A, 0.22F);
        }
        if (state.is(BlockTags.LEAVES)) {
            return blendRgb(BiomeColors.getAverageFoliageColor(level, pos), 0x2F6B28, 0.28F);
        }
        MapColor mapColor = state.getMapColor(level, pos);
        return (mapColor != MapColor.NONE) ? mapColor.col : 0x242B3A;
    }

    private static int blendRgb(int c1, int c2, float t) {
        int r = (int) (((c1 >> 16) & 0xFF) * (1.0F - t) + ((c2 >> 16) & 0xFF) * t);
        int g = (int) (((c1 >> 8) & 0xFF) * (1.0F - t) + ((c2 >> 8) & 0xFF) * t);
        int b = (int) ((c1 & 0xFF) * (1.0F - t) + (c2 & 0xFF) * t);
        return (Mth.clamp(r, 0, 255) << 16) | (Mth.clamp(g, 0, 255) << 8) | Mth.clamp(b, 0, 255);
    }

    private static int packAbgr(int a, int r, int g, int b) {
        return ((a & 0xFF) << 24) | ((b & 0xFF) << 16) | ((g & 0xFF) << 8) | (r & 0xFF);
    }

    public static boolean canSeeImportantNpcs(PlayerRpgData data, long gameTime) {
        if (data == null) return false;
        return data.hasSkill(SKILL_ENHANCED_PERCEPTION) || data.isManaZoneActive(gameTime);
    }

    public static boolean canSeeHostileAndBosses(PlayerRpgData data, long gameTime) {
        if (data == null) return false;
        return data.isManaZoneActive(gameTime)
                || com.pablo.tenseicraft.skills.SkillTree.level(data, com.pablo.tenseicraft.skills.SkillNode.PERCEPTION) >= 2;
    }

    public static boolean canSeeCommonEntities(PlayerRpgData data, long gameTime) {
        if (data == null) return false;
        return data.isManaZoneActive(gameTime);
    }

    private static boolean isImportantQuestNpc(Entity entity) {
        return entity instanceof GuildMasterNpcEntity
                || entity instanceof AliceNpcEntity
                || entity instanceof MeguNpcEntity
                || entity instanceof ElderWizardNpcEntity
                || entity instanceof RedfoxEntity
                || entity instanceof ReimuNpcEntity
                || entity instanceof WindMasterNpcEntity
                || entity instanceof WorldTravelerNpcEntity;
    }

    private static Set<UUID> collectPartyMemberUuids() {
        if (!ClientPartyData.isInParty()) {
            return Collections.emptySet();
        }
        Set<UUID> uuids = new HashSet<>();
        for (PartyMemberInfo info : ClientPartyData.getMembers()) {
            if (info != null && info.uuid() != null) {
                uuids.add(info.uuid());
            }
        }
        return uuids;
    }

    private static void renderEntityDots(GuiGraphics gui, Level level, Player player, PlayerRpgData rpgData,
                                         float centerScreenX, float centerScreenY) {
        long gameTime = level.getGameTime();
        boolean showImportantNpcs = canSeeImportantNpcs(rpgData, gameTime);
        boolean showHostilesAndBosses = canSeeHostileAndBosses(rpgData, gameTime);
        boolean showCommon = canSeeCommonEntities(rpgData, gameTime);
        Set<UUID> partyUuids = collectPartyMemberUuids();
        boolean showParty = !partyUuids.isEmpty();
        boolean seesInvisible = com.pablo.tenseicraft.skills.SkillTree.level(rpgData, com.pablo.tenseicraft.skills.SkillNode.PERCEPTION) >= 3;


        double range = MAP_CONTENT_RADIUS - 2.0D;
        AABB searchBox = new AABB(
                player.getX() - range, player.getY() - 48.0D, player.getZ() - range,
                player.getX() + range, player.getY() + 48.0D, player.getZ() + range
        );

        List<LivingEntity> entities = level.getEntitiesOfClass(LivingEntity.class, searchBox,
                e -> e != player && e.isAlive() && (!e.isInvisible() || (seesInvisible && e.distanceToSqr(player) <= 256.0D)));

        float scaleToScreen = (float) DISPLAY_SIZE / (float) TEX_SIZE;
        float maxScreenRadiusSq = ((MAP_CONTENT_RADIUS - 2.5F) * scaleToScreen) * ((MAP_CONTENT_RADIUS - 2.5F) * scaleToScreen);

        for (LivingEntity entity : entities) {
            float sx = (float) (entity.getX() - player.getX()) * scaleToScreen;
            float sz = (float) (entity.getZ() - player.getZ()) * scaleToScreen;
            if (sx * sx + sz * sz > maxScreenRadiusSq) {
                continue;
            }

            int dotX = Math.round(centerScreenX + sx);
            int dotY = Math.round(centerScreenY + sz);

            // 0. Miembros del grupo: los dibuja renderPartyMembers (también en el borde si están lejos)
            if (showParty && partyUuids.contains(entity.getUUID())) {
                continue;
            }

            MapIcons.NpcIcon icon = MapIcons.classify(entity);

            // 0b. Aventureros contratados (cuadrado lima — siempre visibles)
            if (icon == MapIcons.NpcIcon.COMPANION) {
                MapIcons.drawNpc(gui, icon, dotX, dotY, 1);
                continue;
            }

            // 1. NPCs con misión/evento activo: ícono unificado en 3 colores (Dorado/Morado/Verde)
            var questMarker = com.pablo.tenseicraft.client.renderer.NpcExclamationRenderer.markerInfoFor(entity);
            if (questMarker != null) {
                if (showImportantNpcs) {
                    MapIcons.drawQuestNpc(gui, questMarker.category(), questMarker.turnInReady(), dotX, dotY, 1);
                }
                continue;
            }

            // 1b. NPCs de servicio sin misión pendiente: ícono discreto único
            if (icon != null && icon.isImportant()) {
                if (showImportantNpcs) {
                    MapIcons.drawNpc(gui, icon, dotX, dotY, 1);
                }
                continue;
            }

            // 2. Jefes (rombo morado pulsante)
            if (BossScalingHandler.isBoss(entity)) {
                if (showHostilesAndBosses) {
                    MapIcons.drawBoss(gui, dotX, dotY, 1);
                }
                continue;
            }

            // 3. Hostiles: coloreados por rango de amenaza
            if (entity instanceof Monster || entity instanceof Enemy) {
                if (showHostilesAndBosses) {
                    MapIcons.drawHostile(gui, entity, dotX, dotY, 1);
                }
                continue;
            }

            // 4. Guardias de ciudad (acero) y ciudadanos (claro); el resto, punto neutro
            if (showCommon) {
                if (icon != null) {
                    MapIcons.drawNpc(gui, icon, dotX, dotY, 1);
                } else {
                    drawDot(gui, dotX, dotY, 0xFFB8C2D0, 0xFF1A2230, 2);
                }
            }
        }
    }

    /**
     * Miembros del grupo y compañeros (disco verde esmeralda): siempre visibles. Si están fuera del minimapa
     * quedan fijos en el borde con una punta hacia su dirección, aunque estén lejísimos o descargados en el cliente.
     */
    private static void renderPartyMembers(GuiGraphics gui, Minecraft mc, Player player,
                                           float centerScreenX, float centerScreenY) {
        if (!ClientPartyData.isInParty() || mc.level == null) return;
        List<PartyMemberInfo> members = ClientPartyData.getMembers();
        if (members.size() <= 1) return;

        Map<UUID, Entity> live = new HashMap<>();
        Set<UUID> wanted = collectPartyMemberUuids();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e != null && e != player && e.isAlive() && wanted.contains(e.getUUID())) live.put(e.getUUID(), e);
        }

        String dim = mc.level.dimension().location().toString();
        float scaleToScreen = (float) DISPLAY_SIZE / (float) TEX_SIZE;
        float clampRadius = (MAP_CONTENT_RADIUS - 3.0F) * scaleToScreen;
        for (PartyMemberInfo info : members) {
            if (info.uuid().equals(player.getUUID())) continue;
            double wx;
            double wz;
            Entity e = live.get(info.uuid());
            if (e != null) {
                wx = e.getX();
                wz = e.getZ();
            } else if (info.hasPos() && dim.equals(info.dimension())) {
                wx = info.x();
                wz = info.z();
            } else {
                continue; // otra dimensión o sin posición conocida
            }
            float sx = (float) (wx - player.getX()) * scaleToScreen;
            float sz = (float) (wz - player.getZ()) * scaleToScreen;
            float dist = (float) Math.sqrt(sx * sx + sz * sz);
            boolean offMap = dist > clampRadius;
            if (offMap) {
                sx = (sx / dist) * clampRadius;
                sz = (sz / dist) * clampRadius;
            }
            int px = Math.round(centerScreenX + sx);
            int py = Math.round(centerScreenY + sz);
            MapIcons.drawPartyMember(gui, px, py, 1);
            if (offMap) {
                float dx = sx / clampRadius;
                float dz = sz / clampRadius;
                for (int i = 4; i <= 5; i++) {
                    int tx = Math.round(px + dx * i);
                    int ty = Math.round(py + dz * i);
                    gui.fill(tx, ty, tx + 1, ty + 1, UiCategory.COMPANION.color);
                }
            }
        }
    }

    /** Busca en el cliente las entidades destinatarias de entregas para seguirlas en vivo. */
    public static Map<UUID, Entity> resolveTrackedEntities(Minecraft mc,
                                                           List<ClientWaypointManager.QuestObjectiveMarker> objectives) {
        Set<UUID> wanted = new HashSet<>();
        for (ClientWaypointManager.QuestObjectiveMarker o : objectives) {
            if (o.trackUuid() != null) wanted.add(o.trackUuid());
        }
        if (wanted.isEmpty() || mc.level == null) {
            return Collections.emptyMap();
        }
        Map<UUID, Entity> found = new HashMap<>();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e != null && e.isAlive() && wanted.contains(e.getUUID())) {
                found.put(e.getUUID(), e);
                if (found.size() == wanted.size()) break;
            }
        }
        return found;
    }

    private static void renderWaypointsAndQuestMarkers(GuiGraphics gui, Minecraft mc, Player player,
                                                       float centerScreenX, float centerScreenY) {
        float scaleToScreen = (float) DISPLAY_SIZE / (float) TEX_SIZE;
        float clampRadius = (MAP_CONTENT_RADIUS - 2.0F) * scaleToScreen;

        // 1. Waypoints personalizados
        for (ClientWaypointManager.Waypoint wp :
                ClientWaypointManager.getWaypointsForCurrentDimension(mc)) {
            float sx = (float) (wp.x() - player.getX()) * scaleToScreen;
            float sz = (float) (wp.z() - player.getZ()) * scaleToScreen;
            float dist = (float) Math.sqrt(sx * sx + sz * sz);
            if (dist > clampRadius) {
                sx = (sx / dist) * clampRadius;
                sz = (sz / dist) * clampRadius;
            }
            int px = Math.round(centerScreenX + sx);
            int py = Math.round(centerScreenY + sz);
            drawDiamond(gui, px, py, 2, 0xFF000000 | wp.colorRgb(), 0xFF0A0E16);
        }

        // 2. Objetivos de misión: cada tipo con su icono (entrega = sobre naranja, portal = anillo violeta,
        //    divino = sol dorado, misión = diana carmesí). Si el destinatario de una entrega está cargado
        //    en el cliente, se sigue su posición en tiempo real.
        List<ClientWaypointManager.QuestObjectiveMarker> objectives = ClientWaypointManager.getActiveQuestObjectives(player);
        Map<UUID, Entity> tracked = resolveTrackedEntities(mc, objectives);
        for (ClientWaypointManager.QuestObjectiveMarker obj : objectives) {
            double wx = obj.x() + 0.5D;
            double wz = obj.z() + 0.5D;
            Entity live = obj.trackUuid() != null ? tracked.get(obj.trackUuid()) : null;
            if (live != null) {
                wx = live.getX();
                wz = live.getZ();
            }
            float sx = (float) (wx - player.getX()) * scaleToScreen;
            float sz = (float) (wz - player.getZ()) * scaleToScreen;
            float dist = (float) Math.sqrt(sx * sx + sz * sz);
            boolean offMap = dist > clampRadius;
            if (offMap) {
                sx = (sx / dist) * clampRadius;
                sz = (sz / dist) * clampRadius;
            }
            int px = Math.round(centerScreenX + sx);
            int py = Math.round(centerScreenY + sz);
            UiCategory cat = (obj.kind() == MapIcons.MarkerKind.GATE)
                    ? UiCategory.DANGER
                    : UiCategory.forQuestId(obj.questId());
            MapIcons.drawMarker(gui, obj.kind(), cat, px, py, 1);
            if (offMap) {
                // Punta hacia fuera indicando la dirección del objetivo
                float dx = sx / clampRadius;
                float dz = sz / clampRadius;
                for (int i = 4; i <= 5; i++) {
                    int tx = Math.round(px + dx * i);
                    int ty = Math.round(py + dz * i);
                    gui.fill(tx, ty, tx + 1, ty + 1, cat.color);
                }
            }
        }
    }

    /**
     * Zonas de Invasión del Vacío en el minimapa: si la zona alcanza el área visible, se dibuja
     * un disco translúcido recortado al círculo del mapa con su anillo; si el centro queda fuera
     * del minimapa, aparece un indicador pulsante en el borde apuntando hacia la invasión.
     */
    private static void renderVoidInvasionOverlay(GuiGraphics gui, Player player,
                                                  float centerScreenX, float centerScreenY) {
        List<SyncVoidInvasionsPayload.Entry> invasions = ClientVoidInvasions.get();
        if (invasions.isEmpty()) {
            return;
        }
        float scaleToScreen = (float) DISPLAY_SIZE / (float) TEX_SIZE;
        float mapRadius = (MAP_CONTENT_RADIUS - 1.0F) * scaleToScreen;
        float clampRadius = (MAP_CONTENT_RADIUS - 3.0F) * scaleToScreen;
        long now = Util.getMillis();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        for (SyncVoidInvasionsPayload.Entry e : invasions) {
            int rgb = ClientVoidInvasions.zoneColorRgb(e);
            float pulse = 0.5F + 0.5F * Mth.sin((now % 1600L) / 1600.0F * Mth.TWO_PI);
            float sx = (float) (e.centerX() + 0.5D - player.getX()) * scaleToScreen;
            float sz = (float) (e.centerZ() + 0.5D - player.getZ()) * scaleToScreen;
            float dist = (float) Math.sqrt(sx * sx + sz * sz);
            float zoneR = Math.max(3.0F, e.radius() * scaleToScreen);

            // Disco + anillo dentro del círculo del mapa (si se solapan)
            if (dist - zoneR < mapRadius) {
                int fillAlpha = (int) (0x30 + 0x30 * pulse);
                int ringAlpha = (int) (0x90 + 0x6F * pulse);
                fillClippedDisk(gui, centerScreenX, centerScreenY, mapRadius,
                        centerScreenX + sx, centerScreenY + sz, zoneR, (fillAlpha << 24) | rgb);
                drawClippedRing(gui, centerScreenX, centerScreenY, mapRadius,
                        centerScreenX + sx, centerScreenY + sz, zoneR, (ringAlpha << 24) | rgb);
            }

            if (dist <= clampRadius) {
                // Icono central de la zona
                int px = Math.round(centerScreenX + sx);
                int py = Math.round(centerScreenY + sz);
                drawDiamond(gui, px, py, 3, 0xFF000000 | rgb, 0xFF14001E);
                gui.fill(px, py - 1, px + 1, py + 1, 0xFFFFFFFF);
            } else {
                // Indicador direccional pulsante en el borde
                float dx = sx / dist;
                float dz = sz / dist;
                int px = Math.round(centerScreenX + dx * clampRadius);
                int py = Math.round(centerScreenY + dz * clampRadius);
                int size = pulse > 0.5F ? 3 : 2;
                int color = (0xFF << 24) | (pulse > 0.5F ? rgb : blendRgb(rgb, 0xFFFFFF, 0.35F));
                drawDiamond(gui, px, py, size, color, 0xFF14001E);
                // Punta de flecha hacia fuera
                for (int i = 1; i <= 2; i++) {
                    int tx = Math.round(centerScreenX + dx * (clampRadius + 3.0F + i));
                    int ty = Math.round(centerScreenY + dz * (clampRadius + 3.0F + i));
                    gui.fill(tx, ty, tx + 1, ty + 1, 0xFF000000 | rgb);
                }
                gui.fill(px, py, px + 1, py + 1, 0xFFFFFFFF);
            }
        }
        RenderSystem.disableBlend();
    }

    /** Rellena por filas la intersección de un disco con el círculo del minimapa. */
    private static void fillClippedDisk(GuiGraphics gui, float mcx, float mcy, float mr,
                                        float zcx, float zcy, float zr, int argb) {
        int y0 = (int) Math.floor(Math.max(zcy - zr, mcy - mr));
        int y1 = (int) Math.ceil(Math.min(zcy + zr, mcy + mr));
        for (int y = y0; y < y1; y++) {
            float fy = y + 0.5F;
            float dzy = fy - zcy;
            float dmy = fy - mcy;
            float zr2 = zr * zr - dzy * dzy;
            float mr2 = mr * mr - dmy * dmy;
            if (zr2 <= 0.0F || mr2 <= 0.0F) {
                continue;
            }
            float zh = (float) Math.sqrt(zr2);
            float mh = (float) Math.sqrt(mr2);
            int x0 = Math.round(Math.max(zcx - zh, mcx - mh));
            int x1 = Math.round(Math.min(zcx + zh, mcx + mh));
            if (x1 > x0) {
                gui.fill(x0, y, x1, y + 1, argb);
            }
        }
    }

    /** Dibuja un anillo de 1px muestreado por ángulo, omitiendo los puntos fuera del minimapa. */
    private static void drawClippedRing(GuiGraphics gui, float mcx, float mcy, float mr,
                                        float zcx, float zcy, float zr, int argb) {
        int steps = Math.max(24, Math.min(160, (int) (zr * 6.0F)));
        float mr2 = mr * mr;
        int lastX = Integer.MIN_VALUE;
        int lastY = Integer.MIN_VALUE;
        for (int i = 0; i < steps; i++) {
            float a = (float) i / steps * Mth.TWO_PI;
            float x = zcx + Mth.cos(a) * zr;
            float y = zcy + Mth.sin(a) * zr;
            float ddx = x - mcx;
            float ddy = y - mcy;
            if (ddx * ddx + ddy * ddy > mr2) {
                continue;
            }
            int ix = Math.round(x);
            int iy = Math.round(y);
            if (ix == lastX && iy == lastY) {
                continue;
            }
            gui.fill(ix, iy, ix + 1, iy + 1, argb);
            lastX = ix;
            lastY = iy;
        }
    }

    private static void drawDot(GuiGraphics gui, int cx, int cy, int color, int borderColor, int size) {
        int half = size / 2;
        int x0 = cx - half;
        int y0 = cy - half;
        gui.fill(x0 - 1, y0 - 1, x0 + size + 1, y0 + size + 1, borderColor);
        gui.fill(x0, y0, x0 + size, y0 + size, color);
    }

    private static void drawDiamond(GuiGraphics gui, int cx, int cy, int radius, int color, int borderColor) {
        // Borde exterior de rombo
        int br = radius + 1;
        for (int dy = -br; dy <= br; dy++) {
            int span = br - Math.abs(dy);
            gui.fill(cx - span, cy + dy, cx + span + 1, cy + dy + 1, borderColor);
        }
        // Relleno interior
        for (int dy = -radius; dy <= radius; dy++) {
            int span = radius - Math.abs(dy);
            gui.fill(cx - span, cy + dy, cx + span + 1, cy + dy + 1, color);
        }
    }

    /**
     * Flecha direccional suave del jugador (360° rotada con PoseStack).
     */
    private static void renderSmoothPlayerArrow(GuiGraphics gui, Player player, float cx, float cy) {
        gui.pose().pushPose();
        gui.pose().translate(cx, cy, 0.0F);
        // En Minecraft: yaw 0 = Sur (+Y en pantalla), 180 = Norte (-Y en pantalla)
        gui.pose().mulPose(Axis.ZP.rotationDegrees(player.getYRot() + 180.0F));

        // Sombra oscura del puntero
        gui.fill(-2, -4, 3, 2, 0xCC06101E);
        gui.fill(-3, 0, 4, 3, 0xCC06101E);
        // Punta brillante blanca-cian apuntando hacia arriba (-Y)
        gui.fill(-1, -4, 2, -2, 0xFFFFFFFF);
        gui.fill(-2, -2, 3, 0, 0xFF55EEFF);
        gui.fill(-3, 0, 4, 2, 0xFF22B8E8);
        // Muesca trasera para forma de chevron limpio
        gui.fill(-1, 1, 2, 3, 0xCC06101E);

        gui.pose().popPose();
    }
}
