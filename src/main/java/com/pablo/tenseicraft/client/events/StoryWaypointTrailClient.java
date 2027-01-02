package com.pablo.tenseicraft.client.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.blocks.CatacombDoorBlock;
import com.pablo.tenseicraft.blocks.StoryRedGateBlock;
import com.pablo.tenseicraft.client.gui.RpgSettingsScreen;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.entities.GuildMasterNpcEntity;
import com.pablo.tenseicraft.entities.WindMasterNpcEntity;
import com.pablo.tenseicraft.entities.WorldTravelerNpcEntity;
import com.pablo.tenseicraft.quests.PlayerQuestData;
import com.pablo.tenseicraft.world.catacombs.CatacombsBuilder;
import com.pablo.tenseicraft.world.dimension.ModDimensions;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Dibuja una línea punteada dorada en el mundo 3D desde el jugador hacia el NPC u objetivo
 * del paso actual de la misión principal (Jake, Maestro del Gremio, Kaelen, Cripta/Catacumbas).
 * Se puede activar o desactivar en el menú de Configuración RPG ({@link RpgSettingsScreen}).
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID, value = Dist.CLIENT)
public final class StoryWaypointTrailClient {

    private static final DustParticleOptions GOLD_DOT =
            new DustParticleOptions(new Vector3f(0.95F, 0.78F, 0.35F), 0.85F);

    private static int tickCounter = 0;

    private StoryWaypointTrailClient() {}

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        Level level = mc.level;
        if (player == null || level == null || mc.isPaused() || !RpgSettingsScreen.isQuestTrailEnabled()) {
            return;
        }
        if (++tickCounter % 5 != 0) {
            return;
        }

        PlayerRpgData rpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
        PlayerQuestData qd = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (rpg == null || qd == null) return;

        Vec3 target = resolveMainQuestTarget(level, player, rpg, qd);
        if (target == null) return;

        Vec3 origin = player.position().add(0.0, 1.05, 0.0);
        Vec3 delta = target.subtract(origin);
        double dist = delta.length();
        if (dist < 2.8D) return; // Ya está al lado del objetivo

        Vec3 dir = delta.scale(1.0 / dist);
        double maxDraw = Math.min(dist - 1.2, 18.0);
        int dots = 12;
        double phase = (tickCounter * 0.08) % 1.0;

        for (int i = 0; i < dots; i++) {
            double stepDist = 1.6 + ((i + phase) / dots) * maxDraw;
            if (stepDist > maxDraw) continue;
            Vec3 p = origin.add(dir.scale(stepDist));
            // Pequeña ondulación vertical para que se vea viva y fácil de seguir
            double bob = Math.sin((tickCounter * 0.12) + i * 0.6) * 0.08;
            level.addParticle(GOLD_DOT, p.x, p.y + bob, p.z, 0.0, 0.0, 0.0);
        }
    }

    @Nullable
    private static Vec3 resolveMainQuestTarget(Level level, Player player, PlayerRpgData rpg, PlayerQuestData qd) {
        // Acto 1: Despertar (Parte 1)
        if (qd.isQuestActive("story_ch1_act1_awakening")) {
            if (!rpg.hasMetWorldTraveler()) {
                return findNearestEntity(level, player, WorldTravelerNpcEntity.class, 160.0);
            }
            if (!rpg.isGuildRegistered()) {
                return findNearestEntity(level, player, GuildMasterNpcEntity.class, 160.0);
            }
            if (rpg.getRpgLevel() >= 10 && !rpg.hasSkill("agility_dash")) {
                // Paso 4: hablar con Jake; paso 5: buscar a Kaelen (en Altair)
                if (qd.getProgress("story_ch1_act1_awakening") <= 3) {
                    return findNearestEntity(level, player, WorldTravelerNpcEntity.class, 160.0);
                }
                return findNearestEntity(level, player, WindMasterNpcEntity.class, 160.0);
            }
            return null;
        }

        // Acto 2: Despertar (Parte 2) -> Hablar con Jake
        if (qd.isQuestActive("story_ch1_act2_awakening")) {
            return findNearestEntity(level, player, WorldTravelerNpcEntity.class, 160.0);
        }

        // Acto 2: Despejar las Catacumbas
        if (qd.isQuestActive("story_ch1_act2_catacombs")) {
            if (ModDimensions.isCatacombs(level)) {
                int py = player.blockPosition().getY();
                if (py >= CatacombsBuilder.FLOOR_1_Y - 10) {
                    return Vec3.atCenterOf(CatacombsBuilder.FLOOR_1_NEXT_DOOR);
                } else if (py >= CatacombsBuilder.FLOOR_2_Y - 10) {
                    return Vec3.atCenterOf(CatacombsBuilder.FLOOR_2_NEXT_DOOR);
                } else {
                    // Piso 3: si el Gate Rojo ya está abierto, guiar al Gate; si no, al Soberano
                    BlockPos gateCenter = CatacombsBuilder.STORY_RED_GATE_POS;
                    if (level.getBlockState(gateCenter).getBlock() instanceof StoryRedGateBlock) {
                        return Vec3.atCenterOf(gateCenter).add(0.0, 1.5, 0.0);
                    }
                    return Vec3.atCenterOf(CatacombsBuilder.FLOOR_3_BOSS_POS);
                }
            } else {
                // En Overworld: buscar la puerta de la Cripta de las Catacumbas cerca del jugador
                return findNearestBlock(level, player.blockPosition(), 48, CatacombDoorBlock.class);
            }
        }

        // Acto 2: El Castillo del Culto -> Jefe en el Salón del Trono, o entregar Nota Cifrada a Jake
        if (qd.isQuestActive("story_ch1_act2_cultist_castle")) {
            boolean hasNoteOrDefeated = qd.getProgress("story_ch1_act2_cultist_castle") >= 1
                    || player.getInventory().contains(new net.minecraft.world.item.ItemStack(com.pablo.tenseicraft.items.ModItems.CULT_CIPHER_NOTE.get()));
            if (level.dimension().equals(ModDimensions.GATE_REALM_LEVEL)) {
                return hasNoteOrDefeated
                        ? Vec3.atCenterOf(com.pablo.tenseicraft.world.cultist.CultistCastleBuilder.ORIGIN.offset(0, 2, 61))
                        : Vec3.atCenterOf(com.pablo.tenseicraft.world.cultist.CultistCastleBuilder.BOSS_POS);
            }
            if (hasNoteOrDefeated) {
                return findNearestEntity(level, player, WorldTravelerNpcEntity.class, 160.0);
            }
            return findNearestBlock(level, player.blockPosition(), 48, CatacombDoorBlock.class);
        }

        // Acto 3: Despertar (Parte 3) — Descubre qué es el Abismo
        if (qd.isQuestActive("story_ch1_act3_abyss_route")) {
            int prog = qd.getProgress("story_ch1_act3_abyss_route");
            if (prog == 0) {
                return findNearestEntity(level, player, WorldTravelerNpcEntity.class, 160.0);
            }
            if (prog == 1) {
                Vec3 alice = findNearestEntity(level, player, com.pablo.tenseicraft.entities.AliceNpcEntity.class, 160.0);
                Vec3 rufus = findNearestEntity(level, player, com.pablo.tenseicraft.entities.ElderWizardNpcEntity.class, 160.0);
                if (alice == null) return rufus;
                if (rufus == null) return alice;
                return player.position().distanceToSqr(alice) <= player.position().distanceToSqr(rufus) ? alice : rufus;
            }
            return null;
        }

        // Si el jugador tiene una posición objetivo fijada manualmente en el mapa/diario
        String pinned = qd.getPinnedQuestId();
        if (pinned != null && !pinned.isEmpty()) {
            BlockPos pos = qd.getQuestTargetPos(pinned);
            if (pos != null && qd.isQuestTargetIn(pinned, level)) {
                return Vec3.atCenterOf(pos);
            }
        }
        return null;
    }

    @Nullable
    private static <T extends Entity> Vec3 findNearestEntity(Level level, Player player, Class<T> clazz, double radius) {
        AABB box = player.getBoundingBox().inflate(radius, 40.0, radius);
        List<T> list = level.getEntitiesOfClass(clazz, box, Entity::isAlive);
        T best = null;
        double bestDist = Double.MAX_VALUE;
        for (T e : list) {
            double d = e.distanceToSqr(player);
            if (d < bestDist) {
                bestDist = d;
                best = e;
            }
        }
        return best != null ? best.position().add(0.0, 1.3, 0.0) : null;
    }

    @Nullable
    private static Vec3 findNearestBlock(Level level, BlockPos center, int radius, Class<?> blockClass) {
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -radius; dx <= radius; dx += 2) {
            for (int dz = -radius; dz <= radius; dz += 2) {
                for (int dy = -12; dy <= 16; dy += 2) {
                    cursor.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    if (blockClass.isInstance(level.getBlockState(cursor).getBlock())) {
                        double d = cursor.distSqr(center);
                        if (d < bestDist) {
                            bestDist = d;
                            best = cursor.immutable();
                        }
                    }
                }
            }
        }
        return best != null ? Vec3.atCenterOf(best) : null;
    }
}
