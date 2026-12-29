package com.pablo.tenseicraft.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.FactionType;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.entities.AdventurerNpcEntity;
import com.pablo.tenseicraft.guild.GuildMineralTier;
import com.pablo.tenseicraft.reforge.ItemLevel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityAttachment;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Lo que se ve sobre la cabeza de los jugadores: en la primera línea el título de mayor jerarquía y el nombre; debajo,
 * el iLvl del equipo. Las facciones siempre ganan al Gremio; sin ninguna, va el rango mineral del Gremio.
 * Los aventureros NPC muestran su rango mineral delante del nombre.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID, value = Dist.CLIENT)
public class RankVisionClientEvents {

    /** El iLvl se recalcula como mucho una vez por segundo por jugador. */
    private static final int ILVL_REFRESH_TICKS = 20;
    private static final Map<UUID, long[]> ILVL_CACHE = new HashMap<>();

    @SubscribeEvent
    public static void onRenderNameTag(RenderNameTagEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null) {
            event.setContent(Component.empty());
            return;
        }

        if (event.getEntity() instanceof AdventurerNpcEntity adventurer) {
            if (adventurer.getGuildTier() > 0 && !adventurer.isGateGuard()) {
                Component name = event.getContent() != null ? event.getContent() : adventurer.getDisplayName();
                event.setContent(Component.literal("[").withColor(GuildMineralTier.color(adventurer.getGuildTier()))
                        .append(GuildMineralTier.title(adventurer.getGuildTier()))
                        .append(Component.literal("] ").withColor(GuildMineralTier.color(adventurer.getGuildTier())))
                        .append(name));
            }
            return;
        }

        if (event.getEntity() instanceof com.pablo.tenseicraft.entities.TownswomanNpcEntity worker) {
            // Trabajador contratado: rango, oficio y nivel debajo del nombre
            if (worker.isHiredWorker() && worker.hasWorkerProfile()) {
                Component line = Component.translatable("tenseicraft.worker.nameplate",
                                com.pablo.tenseicraft.worker.WorkerProgress.rankName(worker.getWorkerRank()),
                                worker.getOficio().displayName(), worker.getWorkerLevel())
                        .withColor(com.pablo.tenseicraft.worker.WorkerProgress.rankColor(worker.getWorkerRank()));
                renderSubLine(event, worker, line, mc, 32.0D);
            }
            return;
        }

        if (!(event.getEntity() instanceof Player player)) {
            return;
        }

        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null) {
            return;
        }

        Component original = event.getContent();
        if (original == null) {
            original = player.getDisplayName();
        }

        if (data.getReputationScore() < 0) {
            // Con reputación negativa se lleva el sello de su amenaza
            ThreatLevel threat = ThreatLevel.getThreatForPlayer(player, data);
            event.setContent(threat.getBadge().append(" ").append(original));
        } else {
            FactionType titled = FactionType.getTitleFaction(data);
            if (titled != null) {
                int standing = data.getFactionStanding(titled);
                event.setContent(titled.getHierarchyBadge(standing).append(" ").append(original));
            } else if (data.isGuildRegistered()) {
                AdventurerRank rank = data.getRank();
                event.setContent(rank.getBadge().append(" ").append(original));
            }
        }

        renderItemLevelLine(event, player, mc);
    }

    /** Segunda línea bajo el nombre: el iLvl del equipo. */
    private static void renderItemLevelLine(RenderNameTagEvent event, Player player, Minecraft mc) {
        if (player == mc.getCameraEntity()) return;
        int ilvl = itemLevel(player);
        if (ilvl <= 0) return;
        renderSubLine(event, player, Component.translatable("tenseicraft.ilvl.nameplate", ilvl).withColor(colorFor(ilvl)), mc, 64.0D);
    }

    /** Dibuja una línea de texto justo debajo del nombre de la entidad, como la etiqueta vanilla. */
    private static void renderSubLine(RenderNameTagEvent event, net.minecraft.world.entity.Entity player, Component line,
                                      Minecraft mc, double maxDistance) {
        if (player.isInvisibleTo(mc.player) || !Minecraft.renderNames()) return;
        if (event.canRender().isFalse()) return;
        if (mc.getEntityRenderDispatcher().distanceToSqr(player) > maxDistance * maxDistance) return;
        Vec3 anchor = player.getAttachments().getNullable(EntityAttachment.NAME_TAG, 0, player.getViewYRot(event.getPartialTick()));
        if (anchor == null) return;

        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(anchor.x, anchor.y + 0.5D, anchor.z);
        pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
        pose.scale(0.02F, -0.02F, 0.02F);
        Matrix4f matrix = pose.last().pose();
        Font font = mc.font;
        float x = -font.width(line) / 2.0F;
        float y = 12.0F; // debajo del nombre
        boolean seeThrough = !player.isDiscrete();
        int bg = (int) (mc.options.getBackgroundOpacity(0.25F) * 255.0F) << 24;
        font.drawInBatch(line, x, y, 0x20FFFFFF, false, matrix, event.getMultiBufferSource(),
                seeThrough ? Font.DisplayMode.SEE_THROUGH : Font.DisplayMode.NORMAL, bg, event.getPackedLight());
        if (seeThrough) {
            font.drawInBatch(line, x, y, -1, false, matrix, event.getMultiBufferSource(),
                    Font.DisplayMode.NORMAL, 0, event.getPackedLight());
        }
        pose.popPose();
    }

    private static int itemLevel(Player player) {
        long now = player.level().getGameTime();
        long[] cached = ILVL_CACHE.get(player.getUUID());
        if (cached != null && now - cached[0] < ILVL_REFRESH_TICKS && now >= cached[0]) return (int) cached[1];
        int value = ItemLevel.ofPlayer(player);
        if (ILVL_CACHE.size() > 256) ILVL_CACHE.clear();
        ILVL_CACHE.put(player.getUUID(), new long[]{now, value});
        return value;
    }

    /** Color por tramo: gris hasta D, azul hasta A y dorado más allá (Hazard en adelante). */
    private static int colorFor(int ilvl) {
        if (ilvl > 90) return 0xFFC040;
        if (ilvl > 45) return 0x7FB2FF;
        return 0xC8C8C8;
    }
}
