package com.pablo.tenseicraft.client.gui;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import com.pablo.tenseicraft.client.ModKeyMappings;
import com.pablo.tenseicraft.client.map.ClientVoidInvasions;
import com.pablo.tenseicraft.client.map.ClientWaypointManager;
import com.pablo.tenseicraft.client.map.MapIcons;
import com.pablo.tenseicraft.client.map.WorldMapCache;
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
import com.pablo.tenseicraft.network.SyncVoidInvasionsPayload;
import com.pablo.tenseicraft.party.ClientPartyData;
import com.pablo.tenseicraft.party.PartyMemberInfo;
import com.pablo.tenseicraft.ui.UiCategory;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Mapa interactivo en pantalla completa de TenseiCraft (tecla M):
 * - Arrastrar con clic izquierdo para desplazar.
 * - Rueda del mouse o botones +/- para hacer zoom in/out.
 * - Clic derecho sobre el mapa para crear un Waypoint personalizado o eliminar uno cercano.
 * - Muestra objetivos dorados de misiones de entrega/cartas, grupo (verde), NPCs importantes (dorado) y radar.
 * - Renderiza TODO lo explorado guardado en {@link WorldMapCache} (no solo los chunks cargados).
 * - Dibuja las zonas de Invasión del Vacío (anillo pulsante) con una lista lateral para centrar el mapa en ellas.
 */
public class WorldMapScreen extends Screen {

    /** Resolución máxima de la textura del mapa (1 texel = 2 px de pantalla). */
    private static final int MAX_TEX_W = 640;
    private static final int MAX_TEX_H = 400;
    private static final float MIN_ZOOM = 0.08F;
    private static final float MAX_ZOOM = 6.0F;
    private static final int INVASION_PANEL_W = 150;
    private static final int INVASION_ROW_H = 13;
    private static final int[] WAYPOINT_PALETTE = {
            0xFFD700, // Dorado
            0x44EEFF, // Cian
            0x33FF77, // Esmeralda
            0xFF4455, // Carmesí
            0xC055FF, // Violeta
            0xFFFFFF  // Blanco
    };

    private DynamicTexture fullMapTexture;
    private ResourceLocation fullMapLocation;
    private int texW;
    private int texH;

    private double viewCenterX;
    private double viewCenterZ;
    private float zoom = 1.25F; // píxeles de pantalla por bloque de mundo (MIN_ZOOM .. MAX_ZOOM)
    private float targetZoom = 1.25F;
    /** Punto anclado durante el zoom suave (queda fijo bajo el cursor). */
    private double zoomAnchorScreenX;
    private double zoomAnchorScreenY;
    private double zoomAnchorWorldX;
    private double zoomAnchorWorldZ;
    /** Destino del centrado animado (NaN = sin animación). */
    private double panTargetX = Double.NaN;
    private double panTargetZ = Double.NaN;
    /** Filas clicables de la lista de invasiones: {x0, y0, x1, y1} → entrada. */
    private final List<int[]> invasionRowRects = new ArrayList<>();
    private final List<SyncVoidInvasionsPayload.Entry> invasionRowEntries = new ArrayList<>();
    private boolean dragging = false;
    private double lastDragX;
    private double lastDragY;
    private boolean dirtyTexture = true;

    private int mapLeft;
    private int mapTop;
    private int mapWidth;
    private int mapHeight;

    // Modal inline para crear Waypoint
    private boolean addingWaypoint = false;
    private int pendingWpX;
    private int pendingWpY;
    private int pendingWpZ;
    private int selectedWpColorIdx = 0;
    private EditBox wpNameBox;

    public WorldMapScreen() {
        super(Component.translatable("tenseicraft.worldmap.title"));
        Player p = Minecraft.getInstance().player;
        if (p != null) {
            this.viewCenterX = p.getX();
            this.viewCenterZ = p.getZ();
        }
    }

    @Override
    protected void init() {
        super.init();
        this.mapLeft = 18;
        this.mapTop = 26;
        this.mapWidth = Math.max(200, this.width - 36);
        this.mapHeight = Math.max(120, this.height - 54);

        int wantW = Mth.clamp(this.mapWidth / 2, 64, MAX_TEX_W);
        int wantH = Mth.clamp(this.mapHeight / 2, 48, MAX_TEX_H);
        if (this.minecraft != null && (this.fullMapTexture == null || wantW != this.texW || wantH != this.texH)) {
            releaseTexture();
            this.texW = wantW;
            this.texH = wantH;
            this.fullMapTexture = new DynamicTexture(this.texW, this.texH, true);
            this.fullMapLocation = this.minecraft.getTextureManager().register("tenseicraft_worldmap_full", this.fullMapTexture);
        }
        if (this.minecraft != null) {
            WorldMapCache.ensureContext(this.minecraft);
        }
        this.dirtyTexture = true;

        int ctrlX = this.mapLeft + this.mapWidth - 26;
        int ctrlY = this.mapTop + 8;

        this.addRenderableWidget(Button.builder(Component.literal("+"), b -> adjustZoom(0.35F))
                .bounds(ctrlX, ctrlY, 20, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("-"), b -> adjustZoom(-0.35F))
                .bounds(ctrlX, ctrlY + 21, 20, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("⌖"), b -> centerOnPlayer())
                .bounds(ctrlX, ctrlY + 42, 20, 18).build());

        this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.gui.close_btn"), b -> this.onClose())
                .bounds(this.width - 78, 5, 60, 17).build());

        if (this.addingWaypoint) {
            initWaypointModalWidgets();
        }
    }

    private void initWaypointModalWidgets() {
        int modalW = 210;
        int modalH = 92;
        int mx = (this.width - modalW) / 2;
        int my = (this.height - modalH) / 2;

        this.wpNameBox = new EditBox(this.font, mx + 10, my + 24, modalW - 20, 18,
                Component.translatable("tenseicraft.worldmap.waypoint_name"));
        this.wpNameBox.setMaxLength(28);
        this.wpNameBox.setValue("Waypoint");
        this.addRenderableWidget(this.wpNameBox);
        this.setInitialFocus(this.wpNameBox);

        for (int i = 0; i < WAYPOINT_PALETTE.length; i++) {
            final int idx = i;
            this.addRenderableWidget(Button.builder(Component.literal(idx == selectedWpColorIdx ? "●" : " "), b -> {
                this.selectedWpColorIdx = idx;
                this.rebuildWidgets();
            }).bounds(mx + 10 + i * 22, my + 48, 18, 14).build());
        }

        this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.worldmap.save_wp"), b -> {
            String name = (this.wpNameBox != null) ? this.wpNameBox.getValue() : "Waypoint";
            ClientWaypointManager.addWaypoint(this.minecraft, name, pendingWpX, pendingWpY, pendingWpZ, WAYPOINT_PALETTE[selectedWpColorIdx]);
            if (this.minecraft != null) {
                this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.3F, 0.8F));
            }
            this.addingWaypoint = false;
            this.rebuildWidgets();
        }).bounds(mx + 10, my + 68, 90, 17).build());

        this.addRenderableWidget(Button.builder(Component.translatable("tenseicraft.worldmap.cancel_wp"), b -> {
            this.addingWaypoint = false;
            this.rebuildWidgets();
        }).bounds(mx + modalW - 100, my + 68, 90, 17).build());
    }

    /** Zoom multiplicativo suave anclado en el centro del mapa (botones +/-). */
    private void adjustZoom(float delta) {
        zoomAround(delta, this.mapLeft + this.mapWidth / 2.0D, this.mapTop + this.mapHeight / 2.0D);
    }

    /** Fija un nuevo zoom objetivo manteniendo fijo el punto del mundo bajo (sx, sy). */
    private void zoomAround(float steps, double sx, double sy) {
        float factor = (float) Math.pow(1.18D, steps / 0.25D);
        this.targetZoom = Mth.clamp(this.targetZoom * factor, MIN_ZOOM, MAX_ZOOM);
        this.zoomAnchorScreenX = sx;
        this.zoomAnchorScreenY = sy;
        this.zoomAnchorWorldX = screenToWorldX(sx);
        this.zoomAnchorWorldZ = screenToWorldZ(sy);
        this.panTargetX = Double.NaN;
        this.panTargetZ = Double.NaN;
    }

    /** Interpola zoom y centrado animado; marca la textura para re-generar si algo cambió. */
    private void animateView() {
        if (Math.abs(this.targetZoom - this.zoom) > 0.0005F) {
            float next = this.zoom + (this.targetZoom - this.zoom) * 0.35F;
            if (Math.abs(this.targetZoom - next) < 0.0005F) next = this.targetZoom;
            this.zoom = next;
            this.viewCenterX = this.zoomAnchorWorldX - (this.zoomAnchorScreenX - (this.mapLeft + this.mapWidth / 2.0D)) / this.zoom;
            this.viewCenterZ = this.zoomAnchorWorldZ - (this.zoomAnchorScreenY - (this.mapTop + this.mapHeight / 2.0D)) / this.zoom;
            this.dirtyTexture = true;
        }
        if (!Double.isNaN(this.panTargetX)) {
            double dx = this.panTargetX - this.viewCenterX;
            double dz = this.panTargetZ - this.viewCenterZ;
            if (Math.abs(dx) < 0.5D && Math.abs(dz) < 0.5D) {
                this.viewCenterX = this.panTargetX;
                this.viewCenterZ = this.panTargetZ;
                this.panTargetX = Double.NaN;
                this.panTargetZ = Double.NaN;
            } else {
                this.viewCenterX += dx * 0.25D;
                this.viewCenterZ += dz * 0.25D;
            }
            this.dirtyTexture = true;
        }
    }

    private void centerOn(double wx, double wz) {
        this.panTargetX = wx;
        this.panTargetZ = wz;
        if (this.minecraft != null) {
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.0F, 1.2F));
        }
    }

    private void centerOnPlayer() {
        Player p = Minecraft.getInstance().player;
        if (p != null) {
            this.panTargetX = p.getX();
            this.panTargetZ = p.getZ();
        }
    }

    private double screenToWorldX(double sx) {
        return this.viewCenterX + (sx - (this.mapLeft + this.mapWidth / 2.0D)) / this.zoom;
    }

    private double screenToWorldZ(double sy) {
        return this.viewCenterZ + (sy - (this.mapTop + this.mapHeight / 2.0D)) / this.zoom;
    }

    private float worldToScreenX(double wx) {
        return (float) (this.mapLeft + this.mapWidth / 2.0D + (wx - this.viewCenterX) * this.zoom);
    }

    private float worldToScreenY(double wz) {
        return (float) (this.mapTop + this.mapHeight / 2.0D + (wz - this.viewCenterZ) * this.zoom);
    }

    private boolean isInsideMap(double mx, double my) {
        return mx >= mapLeft && mx <= mapLeft + mapWidth && my >= mapTop && my <= mapTop + mapHeight;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!addingWaypoint && isInsideMap(mouseX, mouseY)) {
            zoomAround((float) (scrollY * 0.25F), mouseX, mouseY);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (addingWaypoint) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button == 0) {
            for (int i = 0; i < this.invasionRowRects.size(); i++) {
                int[] r = this.invasionRowRects.get(i);
                if (mouseX >= r[0] && mouseX <= r[2] && mouseY >= r[1] && mouseY <= r[3]) {
                    SyncVoidInvasionsPayload.Entry e = this.invasionRowEntries.get(i);
                    centerOn(e.centerX() + 0.5D, e.centerZ() + 0.5D);
                    return true;
                }
            }
            if (isInsideMap(mouseX, mouseY)) {
                for (SyncVoidInvasionsPayload.Entry e : ClientVoidInvasions.get()) {
                    if (Math.hypot(mouseX - worldToScreenX(e.centerX() + 0.5D), mouseY - worldToScreenY(e.centerZ() + 0.5D)) <= 8.0D) {
                        centerOn(e.centerX() + 0.5D, e.centerZ() + 0.5D);
                        return true;
                    }
                }
            }
        }
        if (isInsideMap(mouseX, mouseY)) {
            if (button == 0) {
                this.dragging = true;
                this.panTargetX = Double.NaN;
                this.panTargetZ = Double.NaN;
                this.lastDragX = mouseX;
                this.lastDragY = mouseY;
                return true;
            } else if (button == 1 && this.minecraft != null) {
                // Clic derecho: si está cerca de un waypoint existente lo borra; si no, abre modal para crear uno nuevo
                for (ClientWaypointManager.Waypoint wp : ClientWaypointManager.getWaypointsForCurrentDimension(this.minecraft)) {
                    float wx = worldToScreenX(wp.x());
                    float wy = worldToScreenY(wp.z());
                    if (Math.hypot(mouseX - wx, mouseY - wy) <= 9.0D) {
                        ClientWaypointManager.removeWaypoint(this.minecraft, wp.id());
                        this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 0.8F, 0.7F));
                        return true;
                    }
                }
                int wx = Mth.floor(screenToWorldX(mouseX));
                int wz = Mth.floor(screenToWorldZ(mouseY));
                int wy = (this.minecraft.level != null && this.minecraft.level.hasChunk(wx >> 4, wz >> 4))
                        ? this.minecraft.level.getHeight(Heightmap.Types.WORLD_SURFACE, wx, wz)
                        : (this.minecraft.player != null ? Mth.floor(this.minecraft.player.getY()) : 64);
                this.pendingWpX = wx;
                this.pendingWpY = wy;
                this.pendingWpZ = wz;
                this.addingWaypoint = true;
                this.rebuildWidgets();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (this.dragging && button == 0 && !addingWaypoint) {
            double dx = mouseX - this.lastDragX;
            double dy = mouseY - this.lastDragY;
            this.lastDragX = mouseX;
            this.lastDragY = mouseY;
            this.viewCenterX -= dx / this.zoom;
            this.viewCenterZ -= dy / this.zoom;
            // Un arrastre cancela el anclaje del zoom en curso
            this.zoomAnchorWorldX -= dx / this.zoom;
            this.zoomAnchorWorldZ -= dy / this.zoom;
            this.zoomAnchorScreenX = this.mapLeft + this.mapWidth / 2.0D + (this.zoomAnchorWorldX - this.viewCenterX) * this.zoom;
            this.zoomAnchorScreenY = this.mapTop + this.mapHeight / 2.0D + (this.zoomAnchorWorldZ - this.viewCenterZ) * this.zoom;
            this.dirtyTexture = true;
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) {
            this.dragging = false;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (!addingWaypoint && ModKeyMappings.OPEN_WORLD_MAP_KEY.get().matches(keyCode, scanCode)) {
            this.onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        releaseTexture();
        super.onClose();
    }

    private void releaseTexture() {
        if (this.fullMapLocation != null && this.minecraft != null) {
            this.minecraft.getTextureManager().release(this.fullMapLocation); // también cierra la DynamicTexture
        } else if (this.fullMapTexture != null) {
            this.fullMapTexture.close();
        }
        this.fullMapTexture = null;
        this.fullMapLocation = null;
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        // Sin desenfoque vanilla
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        Level level = mc.level;
        Player player = mc.player;

        guiGraphics.fill(0, 0, this.width, this.height, 0xEA080B13);

        // Encabezado
        guiGraphics.drawString(this.font, Component.translatable("tenseicraft.worldmap.title"),
                this.mapLeft, 9, 0xFFFFD859, true);
        animateView();
        String zoomStr = String.format(Locale.ROOT, "Zoom %.2fx", this.zoom);
        guiGraphics.drawString(this.font, zoomStr, this.mapLeft + 150, 9, 0xFF9FB2CC, false);

        if (level != null && this.dirtyTexture && this.fullMapTexture != null) {
            bakeFullMapTopology(level);
            this.dirtyTexture = false;
        }

        // Marco del mapa
        guiGraphics.fill(mapLeft - 2, mapTop - 2, mapLeft + mapWidth + 2, mapTop + mapHeight + 2, 0xFF0A0E18);
        guiGraphics.renderOutline(mapLeft - 2, mapTop - 2, mapWidth + 4, mapHeight + 4, 0xFFD4AF37);
        guiGraphics.renderOutline(mapLeft - 1, mapTop - 1, mapWidth + 2, mapHeight + 2, 0xFF28344D);

        // Render de textura topográfica
        if (this.fullMapLocation != null) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            guiGraphics.blit(this.fullMapLocation, mapLeft, mapTop, mapWidth, mapHeight, 0.0F, 0.0F, this.texW, this.texH, this.texW, this.texH);
            RenderSystem.disableBlend();
        }

        // Overlays dentro de scissor
        guiGraphics.enableScissor(mapLeft, mapTop, mapLeft + mapWidth, mapTop + mapHeight);
        SyncVoidInvasionsPayload.Entry hoveredInvasion = null;
        if (level != null && player != null) {
            hoveredInvasion = renderVoidInvasionZones(guiGraphics, player, mouseX, mouseY);
            renderEntitiesOnFullMap(guiGraphics, level, player);
            renderWaypointsAndQuests(guiGraphics, mc, player);
            renderPlayerArrow(guiGraphics, player);
        }
        guiGraphics.disableScissor();
        if (player != null) {
            renderInvasionListPanel(guiGraphics, player, mouseX, mouseY);
            renderIconLegend(guiGraphics);
        }

        // Pie de controles y coordenadas del cursor
        int footerY = mapTop + mapHeight + 8;
        if (isInsideMap(mouseX, mouseY)) {
            int cx = Mth.floor(screenToWorldX(mouseX));
            int cz = Mth.floor(screenToWorldZ(mouseY));
            guiGraphics.drawString(this.font, Component.translatable("tenseicraft.worldmap.cursor_coords", cx, cz),
                    mapLeft, footerY, 0xFFE4ECF7, false);
        }
        Component helpComp = Component.translatable("tenseicraft.worldmap.controls_hint");
        guiGraphics.drawString(this.font, helpComp,
                mapLeft + mapWidth - this.font.width(helpComp), footerY, 0xFF8C9BB2, false);

        // Modal de Waypoint si está activo
        if (addingWaypoint) {
            int modalW = 210;
            int modalH = 92;
            int mx = (this.width - modalW) / 2;
            int my = (this.height - modalH) / 2;
            guiGraphics.fill(0, 0, this.width, this.height, 0x80000000);
            guiGraphics.fill(mx, my, mx + modalW, my + modalH, 0xF5111624);
            guiGraphics.renderOutline(mx, my, modalW, modalH, 0xFFD4AF37);
            guiGraphics.drawString(this.font,
                    Component.translatable("tenseicraft.worldmap.new_waypoint_header", pendingWpX, pendingWpZ),
                    mx + 10, my + 8, 0xFFFFD859, true);
            for (int i = 0; i < WAYPOINT_PALETTE.length; i++) {
                int sx = mx + 10 + i * 22;
                int sy = my + 48;
                guiGraphics.fill(sx + 2, sy + 2, sx + 16, sy + 12, 0xFF000000 | WAYPOINT_PALETTE[i]);
            }
        }

        super.render(guiGraphics, mouseX, mouseY, partialTick);

        if (hoveredInvasion != null && !addingWaypoint && player != null) {
            guiGraphics.renderComponentTooltip(this.font, buildInvasionTooltip(hoveredInvasion, player), mouseX, mouseY);
        }
    }

    /**
     * Genera la textura del mapa desde {@link WorldMapCache} (todo lo explorado). Si un chunk visible está
     * cargado pero aún no se muestreó, se muestrea al vuelo para que el mapa siempre esté al día.
     */
    private void bakeFullMapTopology(Level level) {
        NativeImage img = this.fullMapTexture.getPixels();
        if (img == null) return;

        double blocksPerTexX = (this.mapWidth / (double) this.texW) / this.zoom;
        double blocksPerTexZ = (this.mapHeight / (double) this.texH) / this.zoom;
        Set<Long> sampledNow = new HashSet<>();

        for (int pz = 0; pz < this.texH; pz++) {
            int wz = Mth.floor(this.viewCenterZ + (pz - this.texH / 2.0D) * blocksPerTexZ);
            for (int px = 0; px < this.texW; px++) {
                int wx = Mth.floor(this.viewCenterX + (px - this.texW / 2.0D) * blocksPerTexX);
                int rgb = WorldMapCache.getColor(wx, wz);
                if (rgb == WorldMapCache.UNKNOWN && level.hasChunk(wx >> 4, wz >> 4)) {
                    long ck = ((long) (wx >> 4) << 32) | ((wz >> 4) & 0xFFFFFFFFL);
                    if (sampledNow.add(ck) && WorldMapCache.sampleChunk(level, wx >> 4, wz >> 4)) {
                        rgb = WorldMapCache.getColor(wx, wz);
                    }
                }
                if (rgb == WorldMapCache.UNKNOWN) {
                    // Niebla de guerra: cuadrícula oscura en lo no explorado
                    int gx = Mth.floor(wx / 64.0D);
                    int gz = Mth.floor(wz / 64.0D);
                    rgb = ((gx + gz) & 1) == 0 ? 0x0B0F1A : 0x0E1321;
                }
                int r = (rgb >> 16) & 0xFF;
                int g = (rgb >> 8) & 0xFF;
                int b = rgb & 0xFF;
                img.setPixelRGBA(px, pz, (0xFF << 24) | (b << 16) | (g << 8) | r);
            }
        }
        this.fullMapTexture.upload();
    }

    // =========================================================================
    // Zonas de Invasión del Vacío
    // =========================================================================

    /** Dibuja todas las zonas y devuelve la que está bajo el cursor (para el tooltip), si la hay. */
    private SyncVoidInvasionsPayload.Entry renderVoidInvasionZones(GuiGraphics gui, Player player, int mouseX, int mouseY) {
        List<SyncVoidInvasionsPayload.Entry> entries = ClientVoidInvasions.get();
        if (entries.isEmpty()) return null;

        float pulse = 0.5F + 0.5F * Mth.sin((Util.getMillis() % 100000L) / 260.0F);
        SyncVoidInvasionsPayload.Entry hovered = null;

        for (SyncVoidInvasionsPayload.Entry e : entries) {
            float cx = worldToScreenX(e.centerX() + 0.5D);
            float cy = worldToScreenY(e.centerZ() + 0.5D);
            int radius = Math.max(12, Math.round(e.radius() * this.zoom));
            if (cx + radius < mapLeft || cx - radius > mapLeft + mapWidth || cy + radius < mapTop || cy - radius > mapTop + mapHeight) {
                continue;
            }
            int rgb = ClientVoidInvasions.zoneColorRgb(e);
            int fillAlpha = 0x26 + Math.round(0x22 * pulse);
            fillDisk(gui, Math.round(cx), Math.round(cy), radius, (fillAlpha << 24) | rgb);
            drawRing(gui, cx, cy, radius, (0xC0 + Math.round(0x3F * pulse)) << 24 | rgb, 2);
            drawRing(gui, cx, cy, radius + 3 + Math.round(3 * pulse), (0x50 << 24) | rgb, 1);

            // Ícono central: rombo grande en la familia DANGER (rojo) con núcleo y signo de alerta
            int ix = Math.round(cx);
            int iy = Math.round(cy);
            drawDiamond(gui, ix, iy, 6, 0xFF000000 | rgb, UiCategory.DANGER.border);
            drawDiamond(gui, ix, iy, 3, UiCategory.DANGER.border, UiCategory.DANGER.border);
            gui.fill(ix, iy - 2, ix + 1, iy + 1, 0xFFFFE6EC);
            gui.fill(ix, iy + 2, ix + 1, iy + 3, 0xFFFFE6EC);

            // Etiquetas siempre visibles
            Component title = Component.translatable("tenseicraft.worldmap.invasion_label", e.level());
            Component coords = Component.translatable("tenseicraft.worldmap.invasion_coords", e.centerX(), e.centerZ());
            int labelY = iy - 22;
            int tw = Math.max(this.font.width(title), Math.round(this.font.width(coords) * 0.8F)) + 8;
            gui.fill(ix - tw / 2, labelY - 2, ix + tw / 2, labelY + 18, 0xB0100614);
            gui.renderOutline(ix - tw / 2, labelY - 2, tw, 20, 0xFF000000 | rgb);
            gui.drawCenteredString(this.font, title, ix, labelY, 0xFFFFD6E6);
            gui.pose().pushPose();
            float s = 0.8F;
            gui.pose().scale(s, s, 1.0F);
            gui.drawCenteredString(this.font, coords, Math.round(ix / s), Math.round((labelY + 10) / s), 0xFFD9C3E6);
            gui.pose().popPose();

            if (hovered == null && Math.hypot(mouseX - cx, mouseY - cy) <= radius && isInsideMap(mouseX, mouseY)) {
                hovered = e;
            }
        }
        return hovered;
    }

    private List<Component> buildInvasionTooltip(SyncVoidInvasionsPayload.Entry e, Player player) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("tenseicraft.worldmap.invasion_label", e.level()).withStyle(s -> s.withColor(0xFF7FB2).withBold(true)));
        lines.add(Component.translatable("tenseicraft.worldmap.invasion_coords", e.centerX(), e.centerZ()).withStyle(s -> s.withColor(0xD9C3E6)));
        lines.add(e.isActive()
                ? Component.translatable("tenseicraft.worldmap.invasion_active", e.remaining(), e.total()).withStyle(s -> s.withColor(0xFF5577))
                : Component.translatable("tenseicraft.worldmap.invasion_pending").withStyle(s -> s.withColor(0xC9A3FF)));
        int dist = (int) Math.round(Math.hypot(e.centerX() + 0.5D - player.getX(), e.centerZ() + 0.5D - player.getZ()));
        lines.add(Component.translatable("tenseicraft.worldmap.invasion_distance", dist).withStyle(s -> s.withColor(0x9FB2CC)));
        lines.add(Component.translatable("tenseicraft.worldmap.invasion_click").withStyle(s -> s.withColor(0x7C8BA3).withItalic(true)));
        return lines;
    }

    /** Leyenda unificada en las 4 categorías: Misiones (3 colores), Servicios, Compañeros y Peligro. */
    private void renderIconLegend(GuiGraphics gui) {
        if (addingWaypoint) return;
        int colW = 98;
        int rowH = 13;
        int rows = 3;
        int x0 = mapLeft + 6;
        int y0 = mapTop + mapHeight - 6 - (15 + rows * rowH);
        int w = colW * 2 + 8;
        int h = 15 + rows * rowH + 2;
        gui.fill(x0, y0, x0 + w, y0 + h, 0xCC0A0E18);
        gui.renderOutline(x0, y0, w, h, 0xFF475573);
        gui.drawString(this.font, Component.translatable("tenseicraft.worldmap.legend"), x0 + 5, y0 + 4, 0xFFD4AF37, false);

        int i = 0;
        // Columna 1: Misiones en los 3 colores de UiCategory
        int[] pMain = legendSlot(i++, x0, y0, colW, rowH, rows);
        MapIcons.drawQuestNpc(gui, com.pablo.tenseicraft.client.renderer.NpcExclamationRenderer.QuestCategory.MAIN, false, pMain[0] + 5, pMain[1] + 4, 1);
        legendLabel(gui, UiCategory.MAIN.legendKey(), pMain, UiCategory.MAIN.color);

        int[] pFac = legendSlot(i++, x0, y0, colW, rowH, rows);
        MapIcons.drawQuestNpc(gui, com.pablo.tenseicraft.client.renderer.NpcExclamationRenderer.QuestCategory.FACTION, false, pFac[0] + 5, pFac[1] + 4, 1);
        legendLabel(gui, UiCategory.FACTION.legendKey(), pFac, UiCategory.FACTION.color);

        int[] pSide = legendSlot(i++, x0, y0, colW, rowH, rows);
        MapIcons.drawQuestNpc(gui, com.pablo.tenseicraft.client.renderer.NpcExclamationRenderer.QuestCategory.SIDE, false, pSide[0] + 5, pSide[1] + 4, 1);
        legendLabel(gui, UiCategory.SIDE.legendKey(), pSide, UiCategory.SIDE.color);

        // Columna 2: Servicios, Compañeros y Peligro
        int[] pSvc = legendSlot(i++, x0, y0, colW, rowH, rows);
        MapIcons.drawNpc(gui, MapIcons.NpcIcon.GUILD_MASTER, pSvc[0] + 5, pSvc[1] + 4, 1);
        legendLabel(gui, UiCategory.SERVICE.legendKey(), pSvc, UiCategory.SERVICE.color);

        int[] pComp = legendSlot(i++, x0, y0, colW, rowH, rows);
        MapIcons.drawPartyMember(gui, pComp[0] + 5, pComp[1] + 4, 1);
        legendLabel(gui, UiCategory.COMPANION.legendKey(), pComp, UiCategory.COMPANION.color);

        int[] pDanger = legendSlot(i++, x0, y0, colW, rowH, rows);
        MapIcons.drawBoss(gui, pDanger[0] + 5, pDanger[1] + 4, 1);
        legendLabel(gui, UiCategory.DANGER.legendKey(), pDanger, UiCategory.DANGER.color);
    }

    private static int[] legendSlot(int i, int x0, int y0, int colW, int rowH, int rows) {
        int col = i / rows;
        int row = i % rows;
        return new int[]{x0 + 4 + col * colW, y0 + 14 + row * rowH};
    }

    private void legendLabel(GuiGraphics gui, String key, int[] p, int color) {
        gui.pose().pushPose();
        float s = 0.75F;
        gui.pose().scale(s, s, 1.0F);
        gui.drawString(this.font, Component.translatable(key), Math.round((p[0] + 13) / s), Math.round((p[1] + 1) / s), color, false);
        gui.pose().popPose();
    }

    /** Lista lateral discreta (esquina superior izquierda del mapa) para saltar a cada invasión. */
    private void renderInvasionListPanel(GuiGraphics gui, Player player, int mouseX, int mouseY) {
        this.invasionRowRects.clear();
        this.invasionRowEntries.clear();
        List<SyncVoidInvasionsPayload.Entry> entries = ClientVoidInvasions.get();
        if (entries.isEmpty() || addingWaypoint) return;

        int x0 = mapLeft + 6;
        int y0 = mapTop + 6;
        int rows = Math.min(entries.size(), 6);
        int panelH = 14 + rows * INVASION_ROW_H + 3;
        gui.fill(x0, y0, x0 + INVASION_PANEL_W, y0 + panelH, 0xD80E0614);
        gui.renderOutline(x0, y0, INVASION_PANEL_W, panelH, 0xFFB0305E);
        gui.drawString(this.font, Component.translatable("tenseicraft.worldmap.invasions_header", entries.size()),
                x0 + 5, y0 + 4, 0xFFFF7FB2, false);

        for (int i = 0; i < rows; i++) {
            SyncVoidInvasionsPayload.Entry e = entries.get(i);
            int ry = y0 + 14 + i * INVASION_ROW_H;
            int[] rect = {x0 + 2, ry, x0 + INVASION_PANEL_W - 2, ry + INVASION_ROW_H - 1};
            boolean hover = mouseX >= rect[0] && mouseX <= rect[2] && mouseY >= rect[1] && mouseY <= rect[3];
            if (hover) {
                gui.fill(rect[0], rect[1], rect[2], rect[3], 0x40FF5599);
            }
            int rgb = ClientVoidInvasions.zoneColorRgb(e);
            drawDiamond(gui, x0 + 9, ry + 5, 3, 0xFF000000 | rgb, 0xFF1A0420);
            int dist = (int) Math.round(Math.hypot(e.centerX() + 0.5D - player.getX(), e.centerZ() + 0.5D - player.getZ()));
            Component row = Component.translatable("tenseicraft.worldmap.invasion_row", e.level(), dist);
            gui.drawString(this.font, row, x0 + 17, ry + 2, hover ? 0xFFFFFFFF : 0xFFE4D0EE, false);
            this.invasionRowRects.add(rect);
            this.invasionRowEntries.add(e);
        }
    }

    private static void fillDisk(GuiGraphics gui, int cx, int cy, int r, int argb) {
        for (int dy = -r; dy <= r; dy++) {
            int half = (int) Math.sqrt((double) r * r - (double) dy * dy);
            gui.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, argb);
        }
    }

    private static void drawRing(GuiGraphics gui, float cx, float cy, int r, int argb, int thickness) {
        int steps = Mth.clamp(Math.round(r * 2.2F), 32, 480);
        for (int i = 0; i < steps; i++) {
            double a = (Math.PI * 2.0D * i) / steps;
            int x = Math.round(cx + (float) Math.cos(a) * r);
            int y = Math.round(cy + (float) Math.sin(a) * r);
            gui.fill(x, y, x + thickness, y + thickness, argb);
        }
    }

    private void renderEntitiesOnFullMap(GuiGraphics gui, Level level, Player player) {
        PlayerRpgData rpgData = player.getData(ModAttachments.PLAYER_RPG_DATA);
        long gameTime = level.getGameTime();
        boolean showNpcs = TenseiMinimapHud.canSeeImportantNpcs(rpgData, gameTime);
        boolean showHostiles = TenseiMinimapHud.canSeeHostileAndBosses(rpgData, gameTime);
        boolean showCommon = TenseiMinimapHud.canSeeCommonEntities(rpgData, gameTime);

        Set<UUID> partyUuids = new HashSet<>();
        if (ClientPartyData.isInParty()) {
            for (PartyMemberInfo info : ClientPartyData.getMembers()) {
                if (info != null && info.uuid() != null) partyUuids.add(info.uuid());
            }
        }
        boolean showParty = !partyUuids.isEmpty();

        double searchR = 160.0D;
        AABB box = new AABB(player.getX() - searchR, player.getY() - 64.0D, player.getZ() - searchR,
                player.getX() + searchR, player.getY() + 64.0D, player.getZ() + searchR);
        List<LivingEntity> list = level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != player && e.isAlive() && !e.isInvisible());

        for (LivingEntity e : list) {
            int sx = Math.round(worldToScreenX(e.getX()));
            int sy = Math.round(worldToScreenY(e.getZ()));
            if (sx < mapLeft || sx > mapLeft + mapWidth || sy < mapTop || sy > mapTop + mapHeight) continue;

            if (showParty && partyUuids.contains(e.getUUID())) {
                MapIcons.drawPartyMember(gui, sx, sy, 2);
                continue;
            }
            MapIcons.NpcIcon icon = MapIcons.classify(e);
            if (icon == MapIcons.NpcIcon.COMPANION) {
                MapIcons.drawNpc(gui, icon, sx, sy, 2);
                continue;
            }
            var questMarker = com.pablo.tenseicraft.client.renderer.NpcExclamationRenderer.markerInfoFor(e);
            if (questMarker != null) {
                if (showNpcs) {
                    MapIcons.drawQuestNpc(gui, questMarker.category(), questMarker.turnInReady(), sx, sy, 2);
                }
                continue;
            }
            if (icon != null && icon.isImportant()) {
                if (showNpcs) {
                    MapIcons.drawNpc(gui, icon, sx, sy, 2);
                }
                continue;
            }
            if (BossScalingHandler.isBoss(e)) {
                if (showHostiles) {
                    MapIcons.drawBoss(gui, sx, sy, 2);
                }
                continue;
            }
            if (e instanceof Monster || e instanceof Enemy) {
                if (showHostiles) {
                    MapIcons.drawHostile(gui, e, sx, sy, 1);
                }
                continue;
            }
            if (showCommon) {
                if (icon != null) {
                    MapIcons.drawNpc(gui, icon, sx, sy, 1);
                } else {
                    gui.fill(sx - 1, sy - 1, sx + 2, sy + 2, 0xFFB8C2D0);
                }
            }
        }
    }

    private void renderWaypointsAndQuests(GuiGraphics gui, Minecraft mc, Player player) {
        // 1. Waypoints personalizados
        for (ClientWaypointManager.Waypoint wp : ClientWaypointManager.getWaypointsForCurrentDimension(mc)) {
            int sx = Math.round(worldToScreenX(wp.x()));
            int sy = Math.round(worldToScreenY(wp.z()));
            if (sx < mapLeft - 20 || sx > mapLeft + mapWidth + 20 || sy < mapTop - 20 || sy > mapTop + mapHeight + 20) continue;

            int argb = 0xFF000000 | wp.colorRgb();
            drawDiamond(gui, sx, sy, 4, argb, 0xFF0D111A);
            gui.pose().pushPose();
            float s = 0.78F;
            gui.pose().scale(s, s, 1.0F);
            gui.drawCenteredString(this.font, wp.name(), Math.round(sx / s), Math.round((sy - 13) / s), argb);
            gui.pose().popPose();
        }

        // 2. Objetivos dorados de misiones de entrega / cartas (símbolo dorado especial ★)
        List<ClientWaypointManager.QuestObjectiveMarker> objectives = ClientWaypointManager.getActiveQuestObjectives(player);
        java.util.Map<UUID, net.minecraft.world.entity.Entity> tracked = TenseiMinimapHud.resolveTrackedEntities(mc, objectives);
        for (ClientWaypointManager.QuestObjectiveMarker obj : objectives) {
            double wx = obj.x() + 0.5D;
            double wz = obj.z() + 0.5D;
            net.minecraft.world.entity.Entity live = obj.trackUuid() != null ? tracked.get(obj.trackUuid()) : null;
            if (live != null) {
                wx = live.getX();
                wz = live.getZ();
            }
            int sx = Math.round(worldToScreenX(wx));
            int sy = Math.round(worldToScreenY(wz));
            UiCategory cat = (obj.kind() == MapIcons.MarkerKind.GATE)
                    ? UiCategory.DANGER
                    : UiCategory.forQuestId(obj.questId());
            MapIcons.drawMarker(gui, obj.kind(), cat, sx, sy, 2);

            int dist = (int) Math.round(Math.hypot(wx - player.getX(), wz - player.getZ()));
            String tag = obj.label() + " (" + dist + "m)";
            gui.pose().pushPose();
            float s = 0.80F;
            gui.pose().scale(s, s, 1.0F);
            gui.drawCenteredString(this.font, tag, Math.round(sx / s), Math.round((sy - 15) / s), cat.color);
            gui.pose().popPose();
        }
    }

    private void renderPlayerArrow(GuiGraphics gui, Player player) {
        float sx = worldToScreenX(player.getX());
        float sy = worldToScreenY(player.getZ());
        gui.pose().pushPose();
        gui.pose().translate(sx, sy, 0.0F);
        gui.pose().mulPose(Axis.ZP.rotationDegrees(player.getYRot() + 180.0F));
        gui.fill(-2, -5, 3, 2, 0xCC06101E);
        gui.fill(-3, 0, 4, 4, 0xCC06101E);
        gui.fill(-1, -5, 2, -2, 0xFFFFFFFF);
        gui.fill(-2, -2, 3, 1, 0xFF55EEFF);
        gui.fill(-3, 1, 4, 3, 0xFF22B8E8);
        gui.pose().popPose();
    }

    private static void drawDiamond(GuiGraphics gui, int cx, int cy, int radius, int color, int borderColor) {
        int br = radius + 1;
        for (int dy = -br; dy <= br; dy++) {
            int span = br - Math.abs(dy);
            gui.fill(cx - span, cy + dy, cx + span + 1, cy + dy + 1, borderColor);
        }
        for (int dy = -radius; dy <= radius; dy++) {
            int span = radius - Math.abs(dy);
            gui.fill(cx - span, cy + dy, cx + span + 1, cy + dy + 1, color);
        }
    }

    private static boolean isImportantNpc(Entity entity) {
        return entity instanceof GuildMasterNpcEntity
                || entity instanceof AliceNpcEntity
                || entity instanceof MeguNpcEntity
                || entity instanceof ElderWizardNpcEntity
                || entity instanceof RedfoxEntity
                || entity instanceof ReimuNpcEntity
                || entity instanceof WindMasterNpcEntity
                || entity instanceof WorldTravelerNpcEntity;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
