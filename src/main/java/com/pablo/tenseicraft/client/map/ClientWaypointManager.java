package com.pablo.tenseicraft.client.map;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.quests.LetterDeliveryManager;
import com.pablo.tenseicraft.quests.PlayerQuestData;
import com.pablo.tenseicraft.quests.Quest;
import com.pablo.tenseicraft.quests.QuestRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Administra los Waypoints personalizados del jugador (guardados en config/tenseicraft_waypoints.json)
 * y extrae los objetivos dorados de misiones activas (cartas y encargos de entrega).
 */
public final class ClientWaypointManager {

    public record Waypoint(String id, String name, int x, int y, int z, int colorRgb, String dimension) {}

    public record QuestObjectiveMarker(String questId, String label, int x, int y, int z,
                                       MapIcons.MarkerKind kind, @javax.annotation.Nullable UUID trackUuid) {
        public QuestObjectiveMarker(String questId, String label, int x, int y, int z) {
            this(questId, label, x, y, z, MapIcons.MarkerKind.QUEST, null);
        }
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path SAVE_PATH = FMLPaths.CONFIGDIR.get().resolve("tenseicraft_waypoints.json");

    private static Map<String, List<Waypoint>> store = null;

    private ClientWaypointManager() {}

    private static void ensureLoaded() {
        if (store != null) return;
        store = new HashMap<>();
        if (Files.exists(SAVE_PATH)) {
            try {
                String json = Files.readString(SAVE_PATH, StandardCharsets.UTF_8);
                Type type = new TypeToken<Map<String, List<Waypoint>>>() {}.getType();
                Map<String, List<Waypoint>> loaded = GSON.fromJson(json, type);
                if (loaded != null) {
                    store.putAll(loaded);
                }
            } catch (Exception e) {
                TenseiCraftMod.LOGGER.warn("No se pudieron cargar los waypoints de TenseiCraft: {}", e.getMessage());
            }
        }
    }

    private static void save() {
        if (store == null) return;
        try {
            Files.createDirectories(SAVE_PATH.getParent());
            Files.writeString(SAVE_PATH, GSON.toJson(store), StandardCharsets.UTF_8);
        } catch (IOException e) {
            TenseiCraftMod.LOGGER.warn("No se pudieron guardar los waypoints de TenseiCraft: {}", e.getMessage());
        }
    }

    /**
     * Clave única del mundo actual. En un jugador combina la carpeta de guardado y la semilla: el nombre visible
     * («Nuevo mundo») se repite entre partidas y antes hacía que mapas y waypoints de mundos distintos se mezclaran.
     */
    public static String getCurrentWorldKey(Minecraft mc) {
        if (mc == null) return "default";
        if (mc.isLocalServer() && mc.getSingleplayerServer() != null) {
            var server = mc.getSingleplayerServer();
            long seed = server.getWorldData().worldGenOptions().seed();
            return "sp_" + getSingleplayerFolderName(mc) + "_" + Long.toHexString(seed);
        }
        if (mc.getCurrentServer() != null && mc.getCurrentServer().ip != null) {
            return "mp_" + mc.getCurrentServer().ip.replace(':', '_');
        }
        return "default";
    }

    /** Carpeta de guardado del mundo de un jugador (única dentro de saves/). */
    public static String getSingleplayerFolderName(Minecraft mc) {
        Path root = getSingleplayerWorldRoot(mc);
        Path name = root == null ? null : root.getFileName();
        return name == null ? "unknown" : name.toString();
    }

    @javax.annotation.Nullable
    public static Path getSingleplayerWorldRoot(Minecraft mc) {
        if (mc == null || !mc.isLocalServer() || mc.getSingleplayerServer() == null) return null;
        return mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
    }

    /** Clave antigua (solo el nombre visible), para trasladar una vez los waypoints guardados antes del arreglo. */
    @javax.annotation.Nullable
    private static String getLegacyWorldKey(Minecraft mc) {
        if (mc == null || !mc.isLocalServer() || mc.getSingleplayerServer() == null) return null;
        return "sp_" + mc.getSingleplayerServer().getWorldData().getLevelName();
    }

    /** Devuelve la clave actual, moviendo a ella los waypoints de la clave antigua si aún no tiene ninguno. */
    private static String resolveWorldKey(Minecraft mc) {
        String key = getCurrentWorldKey(mc);
        String legacy = getLegacyWorldKey(mc);
        if (legacy != null && !store.containsKey(key) && store.containsKey(legacy)) {
            store.put(key, store.remove(legacy));
            save();
        }
        return key;
    }

    public static String getCurrentDimensionId(Minecraft mc) {
        if (mc == null || mc.level == null) return "minecraft:overworld";
        return mc.level.dimension().location().toString();
    }

    public static List<Waypoint> getWaypointsForCurrentDimension(Minecraft mc) {
        ensureLoaded();
        String worldKey = resolveWorldKey(mc);
        String dimId = getCurrentDimensionId(mc);
        List<Waypoint> all = store.getOrDefault(worldKey, List.of());
        List<Waypoint> filtered = new ArrayList<>();
        for (Waypoint wp : all) {
            if (wp != null && dimId.equals(wp.dimension())) {
                filtered.add(wp);
            }
        }
        return filtered;
    }

    public static Waypoint addWaypoint(Minecraft mc, String name, int x, int y, int z, int colorRgb) {
        ensureLoaded();
        String worldKey = resolveWorldKey(mc);
        String dimId = getCurrentDimensionId(mc);
        String safeName = (name == null || name.isBlank()) ? "Waypoint" : name.trim();
        Waypoint wp = new Waypoint(UUID.randomUUID().toString(), safeName, x, y, z, colorRgb & 0xFFFFFF, dimId);
        store.computeIfAbsent(worldKey, k -> new ArrayList<>()).add(wp);
        save();
        return wp;
    }

    public static boolean removeWaypoint(Minecraft mc, String waypointId) {
        ensureLoaded();
        String worldKey = resolveWorldKey(mc);
        List<Waypoint> list = store.get(worldKey);
        if (list == null) return false;
        boolean removed = list.removeIf(w -> w != null && waypointId.equals(w.id()));
        if (removed) {
            save();
        }
        return removed;
    }

    /**
     * Extrae todos los objetivos activos de misiones de entrega/cartas en el inventario del jugador
     * para marcarlos con el símbolo dorado de misión en el minimapa y el mapa completo.
     */
    public static List<QuestObjectiveMarker> getActiveQuestObjectives(Player player) {
        List<QuestObjectiveMarker> markers = new ArrayList<>();
        if (player == null) return markers;

        // Las cartas se entregan en los pueblos y ciudades de la superficie
        if (player.level().dimension() == net.minecraft.world.level.Level.OVERWORLD) {
            for (ItemStack stack : player.getInventory().items) {
                extractLetterMarker(stack, markers);
            }
            extractLetterMarker(player.getOffhandItem(), markers);
        }

        // Marcadores de misiones especiales con coordenadas guardadas en PlayerQuestData (ej. Aventurero No Muerto)
        PlayerQuestData qData = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (qData != null) {
            for (var entry : qData.getQuestTargetPositions().entrySet()) {
                String qId = entry.getKey();
                BlockPos pos = entry.getValue();
                if (!qData.isQuestTargetIn(qId, player.level())) continue;
                if (pos != null && qId.startsWith("gate:")) {
                    String label = net.minecraft.network.chat.Component.translatable("tenseicraft.marker.gate").getString();
                    markers.add(new QuestObjectiveMarker(qId, label, pos.getX(), pos.getY(), pos.getZ(), MapIcons.MarkerKind.GATE, null));
                    continue;
                }
                if (pos != null && qId.startsWith("divine:")) {
                    String label = net.minecraft.network.chat.Component.translatable("tenseicraft.marker." + qId.substring(7).replace(':', '_')).getString();
                    markers.add(new QuestObjectiveMarker(qId, label, pos.getX(), pos.getY(), pos.getZ(), MapIcons.MarkerKind.DIVINE, null));
                    continue;
                }
                if (pos != null && qData.isQuestActive(qId) && !qData.isCompleted(qId, player)) {
                    Quest q = QuestRegistry.getQuest(qId);
                    String label = (q != null) ? q.getTitle().getString() : qId;
                    markers.add(new QuestObjectiveMarker(qId, label, pos.getX(), pos.getY(), pos.getZ()));
                }
            }
        }
        return markers;
    }

    private static void extractLetterMarker(ItemStack stack, List<QuestObjectiveMarker> out) {
        if (!LetterDeliveryManager.isQuestLetter(stack)) return;
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        if (cd == null) return;
        CompoundTag tag = cd.copyTag();
        if (!tag.contains(LetterDeliveryManager.TAG_TARGET_X) || !tag.contains(LetterDeliveryManager.TAG_TARGET_Z)) {
            return;
        }
        String qId = tag.getString(LetterDeliveryManager.TAG_QUEST_ID);
        String targetName = tag.getString(LetterDeliveryManager.TAG_TARGET_NAME);
        int tx = tag.getInt(LetterDeliveryManager.TAG_TARGET_X);
        int ty = tag.getInt(LetterDeliveryManager.TAG_TARGET_Y);
        int tz = tag.getInt(LetterDeliveryManager.TAG_TARGET_Z);
        UUID track = null;
        try {
            String u = tag.getString(LetterDeliveryManager.TAG_TARGET_UUID);
            if (!u.isEmpty()) track = UUID.fromString(u);
        } catch (IllegalArgumentException ignored) {
        }
        String label = targetName.isEmpty()
                ? net.minecraft.network.chat.Component.translatable("tenseicraft.marker.delivery").getString()
                : targetName;
        out.add(new QuestObjectiveMarker(qId, label, tx, ty, tz, MapIcons.MarkerKind.DELIVERY, track));
    }
}
