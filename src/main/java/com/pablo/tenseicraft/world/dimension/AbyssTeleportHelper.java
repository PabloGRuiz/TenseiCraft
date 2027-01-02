package com.pablo.tenseicraft.world.dimension;

import com.pablo.tenseicraft.advancements.ModAdvancements;
import com.pablo.tenseicraft.entities.AdventurerNpcEntity;
import com.pablo.tenseicraft.entities.AliceNpcEntity;
import com.pablo.tenseicraft.entities.CompanionStance;
import com.pablo.tenseicraft.entities.TownswomanNpcEntity;
import com.pablo.tenseicraft.init.ModBlocks;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.party.PartyManager;
import com.pablo.tenseicraft.world.city.CapitalCityManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class AbyssTeleportHelper {

    /** Zona del Abismo según la distancia a 0,0: 0 Entrada, 1 Intermedia, 2 Catacumbas, 3 Profundidades, 4 Corazón. */
    public static int getZoneIndex(double distance) {
        if (distance < 250) return 0;
        if (distance < 600) return 1;
        if (distance < 1100) return 2;
        if (distance < 1800) return 3;
        return 4;
    }

    public static Component getZoneComponent(double distance) {
        if (distance < 250) {
            return Component.translatable("tenseicraft.abyss.zone_entrance");
        } else if (distance < 600) {
            return Component.translatable("tenseicraft.abyss.zone_intermediate");
        } else if (distance < 1100) {
            return Component.translatable("tenseicraft.abyss.zone_catacombs");
        } else if (distance < 1800) {
            return Component.translatable("tenseicraft.abyss.zone_deep");
        } else {
            return Component.translatable("tenseicraft.abyss.zone_heart");
        }
    }

    public static Component getThreatBadge(double distance) {
        if (distance < 250) {
            return Component.literal("§a").append(Component.translatable("tenseicraft.abyss.threat")).append(": F-E");
        } else if (distance < 600) {
            return Component.literal("§e").append(Component.translatable("tenseicraft.abyss.threat")).append(": D-C");
        } else if (distance < 1100) {
            return Component.literal("§6").append(Component.translatable("tenseicraft.abyss.threat")).append(": B-A");
        } else if (distance < 1800) {
            return Component.literal("§c").append(Component.translatable("tenseicraft.abyss.threat")).append(": S-SS");
        } else {
            return Component.literal("§5§l").append(Component.translatable("tenseicraft.abyss.threat")).append(": SSS EXTREME");
        }
    }

    /** Radio en el que los miembros del grupo cruzan junto a quien usa el portal. */
    private static final double PARTY_TRAVEL_RADIUS = 48.0;
    /** Radio en el que los contratados siguen a su dueño al entrar. */
    private static final double COMPANION_RADIUS = 64.0;

    private static final String TAG_ENTRY_DIM = "RpgOverworldEntryDim";
    private static final String TAG_ENTRY_X = "RpgOverworldEntryX";
    private static final String TAG_ENTRY_Y = "RpgOverworldEntryY";
    private static final String TAG_ENTRY_Z = "RpgOverworldEntryZ";

    /** Puntos libres de la plataforma del santuario (lejos del monolito, las antorchas y el portal). */
    private static final double[][] SANCTUARY_SPOTS = {
            {9.5, 8.5}, {6.5, 8.5}, {10.5, 9.5}, {6.5, 10.5}, {9.5, 10.5},
            {10.5, 8.5}, {5.5, 8.5}, {8.5, 11.3}, {6.5, 9.5}, {10.5, 10.5}
    };

    /** Entra al Abismo con los miembros cercanos del grupo y con los contratados de cada uno. */
    public static void enterAbyssRift(ServerPlayer player) {
        if (ModDimensions.isAbyssRift(player.level())) {
            player.sendSystemMessage(Component.translatable("tenseicraft.abyss.already_in_rift"));
            return;
        }

        ServerLevel abyssLevel = player.getServer().getLevel(ModDimensions.ABYSS_RIFT_LEVEL);
        if (abyssLevel == null) {
            player.sendSystemMessage(Component.translatable("tenseicraft.abyss.rift_unavailable"));
            return;
        }

        List<ServerPlayer> travelers = collectTravelers(player);
        int targetY = findOrCreateSanctuary(abyssLevel);
        int spot = 0;
        for (ServerPlayer traveler : travelers) {
            List<Mob> companions = companionsNear(traveler);
            double[] at = SANCTUARY_SPOTS[spot++ % SANCTUARY_SPOTS.length];
            enterOne(traveler, abyssLevel, at[0], targetY, at[1]);
            if (traveler != player) {
                traveler.sendSystemMessage(Component.translatable("tenseicraft.abyss.party_entered", player.getDisplayName()));
            }
            for (Mob companion : companions) {
                at = SANCTUARY_SPOTS[spot++ % SANCTUARY_SPOTS.length];
                moveCompanion(companion, abyssLevel, at[0], targetY, at[1]);
            }
        }

        abyssLevel.playSound(null, 8.5, targetY + 1.0, 8.5, SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 1.0f, 0.8f);
        abyssLevel.playSound(null, 8.5, targetY + 1.0, 8.5, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 0.8f, 1.8f);
    }

    private static void enterOne(ServerPlayer player, ServerLevel abyssLevel, double x, double y, double z) {
        // Punto de entrada, para poder regresar
        CompoundTag tag = player.getPersistentData();
        tag.putString(TAG_ENTRY_DIM, player.level().dimension().location().toString());
        tag.putDouble(TAG_ENTRY_X, player.getX());
        tag.putDouble(TAG_ENTRY_Y, player.getY());
        tag.putDouble(TAG_ENTRY_Z, player.getZ());

        player.teleportTo(abyssLevel, x, y, z, Set.of(), -90.0f, 0.0f);
        player.resetFallDistance();
        AbyssPortalBlock.markArrival(player);

        ModAdvancements.award(player, ModAdvancements.ENTER_ABYSS);

        // Ensure player has an Escape Scroll to return safely
        boolean hasScroll = false;
        for (ItemStack item : player.getInventory().items) {
            if (item.is(ModItems.ESCAPE_SCROLL.get())) {
                hasScroll = true;
                break;
            }
        }
        if (!hasScroll) {
            ItemStack scrollStack = new ItemStack(ModItems.ESCAPE_SCROLL.get(), 1);
            if (!player.getInventory().add(scrollStack)) {
                player.drop(scrollStack, false);
            }
            player.sendSystemMessage(Component.translatable("tenseicraft.abyss.scroll_received"));
        }

        player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 35, 0, false, false, false));

        player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 70, 20));
        player.connection.send(new ClientboundSetTitleTextPacket(Component.literal("§5§l").append(Component.translatable("tenseicraft.abyss.enter_title"))));
        player.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal("§7").append(Component.translatable("tenseicraft.abyss.enter_sub"))));

        player.sendSystemMessage(Component.translatable("tenseicraft.abyss.descended"));
    }

    /**
     * Sale del Abismo con los miembros cercanos del grupo y con todos los contratados de cada uno.
     * El grupo completo aparece en el punto por el que entró quien inicia la salida.
     */
    public static void exitAbyssRift(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) return;
        boolean inAbyss = ModDimensions.isAbyssRift(player.level());

        ServerLevel destination = server.overworld();
        BlockPos spawn = destination.getSharedSpawnPos();
        Vec3 target = new Vec3(spawn.getX() + 0.5, spawn.getY() + 1.0, spawn.getZ() + 0.5);
        CompoundTag tag = player.getPersistentData();
        if (tag.contains(TAG_ENTRY_X)) {
            ServerLevel entryLevel = resolveReturnLevel(server, tag.getString(TAG_ENTRY_DIM));
            if (entryLevel != null) {
                destination = entryLevel;
                target = new Vec3(tag.getDouble(TAG_ENTRY_X), tag.getDouble(TAG_ENTRY_Y), tag.getDouble(TAG_ENTRY_Z));
            }
        }

        // Fuera del Abismo (p. ej. un Pergamino de Escape usado en otra parte) solo viaja el propio jugador
        List<ServerPlayer> travelers = inAbyss ? collectTravelers(player) : List.of(player);
        for (ServerPlayer traveler : travelers) {
            List<Mob> companions = inAbyss ? companionsInLevel(traveler) : companionsNear(traveler);
            traveler.teleportTo(destination, target.x, target.y, target.z, Set.of(), traveler.getYRot(), traveler.getXRot());
            traveler.resetFallDistance();
            AbyssPortalBlock.markArrival(traveler);
            if (traveler != player) {
                traveler.sendSystemMessage(Component.translatable("tenseicraft.abyss.party_left", player.getDisplayName()));
            }
            for (Mob companion : companions) {
                moveCompanion(companion, destination, target.x, target.y, target.z);
            }

            traveler.connection.send(new ClientboundSetTitlesAnimationPacket(10, 50, 20));
            traveler.connection.send(new ClientboundSetTitleTextPacket(Component.literal("§a§l").append(Component.translatable("tenseicraft.abyss.overworld_title"))));
            traveler.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal("§7").append(Component.translatable("tenseicraft.abyss.overworld_sub"))));
        }

        destination.playSound(null, target.x, target.y, target.z, SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 1.0f, 1.2f);
        destination.playSound(null, target.x, target.y, target.z, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0f, 1.0f);
    }

    /** Solo se regresa a los mundos normales; las demás dimensiones tienen su propia entrada y salida. */
    @Nullable
    private static ServerLevel resolveReturnLevel(MinecraftServer server, String dimension) {
        if (dimension.isEmpty() || dimension.equals(Level.OVERWORLD.location().toString())) return server.overworld();
        if (dimension.equals(Level.NETHER.location().toString())) return server.getLevel(Level.NETHER);
        if (dimension.equals(Level.END.location().toString())) return server.getLevel(Level.END);
        return null;
    }

    /** Quien viaja más los miembros vivos de su grupo que estén cerca. Avisa a los que quedan lejos. */
    private static List<ServerPlayer> collectTravelers(ServerPlayer player) {
        List<ServerPlayer> travelers = new ArrayList<>();
        travelers.add(player);
        for (ServerPlayer mate : PartyManager.getOnlinePartyMembers(player)) {
            if (mate == player || !mate.isAlive() || mate.isSpectator() || mate.serverLevel() != player.serverLevel()) continue;
            if (mate.distanceToSqr(player) <= PARTY_TRAVEL_RADIUS * PARTY_TRAVEL_RADIUS) {
                travelers.add(mate);
            } else {
                mate.sendSystemMessage(Component.translatable(ModDimensions.isAbyssRift(player.level())
                        ? "tenseicraft.abyss.party_too_far_exit"
                        : "tenseicraft.abyss.party_too_far_enter", player.getDisplayName()));
            }
        }
        return travelers;
    }

    // --- Contratados ---

    private static boolean isCompanionOf(Entity entity, Player owner) {
        if (!entity.isAlive()) return false;
        if (entity instanceof AdventurerNpcEntity adv) return adv.isHiredBy(owner);
        if (entity instanceof TownswomanNpcEntity tw) {
            return tw.isHiredBy(owner) && tw.getWorkerStatus() == TownswomanNpcEntity.WorkerStatus.ESCORTING;
        }
        if (entity instanceof com.pablo.tenseicraft.entities.SpiritualReaperEntity reaper) {
            return owner.getUUID().equals(reaper.getRecruiterUUID()) && !reaper.isWaiting();
        }
        if (entity instanceof com.pablo.tenseicraft.entities.StoryCompanion) {
            return owner.getUUID().equals(com.pablo.tenseicraft.party.CompanionTravel.followedOwnerId(entity));
        }
        return entity instanceof AliceNpcEntity alice && alice.isEscorting(owner);
    }

    private static List<Mob> companionsNear(ServerPlayer owner) {
        return new ArrayList<>(owner.serverLevel().getEntitiesOfClass(Mob.class,
                owner.getBoundingBox().inflate(COMPANION_RADIUS), e -> isCompanionOf(e, owner)));
    }

    private static List<Mob> companionsInLevel(ServerPlayer owner) {
        List<Mob> result = new ArrayList<>();
        for (Entity entity : owner.serverLevel().getAllEntities()) {
            if (entity instanceof Mob mob && isCompanionOf(mob, owner)) result.add(mob);
        }
        return result;
    }

    private static void moveCompanion(Mob companion, ServerLevel to, double x, double y, double z) {
        if (companion instanceof AdventurerNpcEntity adv) adv.setStance(CompanionStance.FOLLOW);
        com.pablo.tenseicraft.party.CompanionTravel.move(companion, to, new Vec3(x, y, z), companion.getYRot());
    }

    /**
     * Red de seguridad: si un contratado sigue en el Abismo y su dueño ya está en otro mundo (murió, usó otro
     * medio de salida o el contratado estaba en una zona sin cargar), se reúne con él.
     *
     * @return true si hay que dejar de procesar a la entidad en este tick porque va a cambiar de mundo.
     */
    public static boolean rejoinOwnerIfLeftBehind(Mob companion, @Nullable UUID ownerId) {
        if (ownerId == null || !(companion.level() instanceof ServerLevel sl) || !ModDimensions.isAbyssRift(sl)) return false;
        ServerPlayer owner = sl.getServer().getPlayerList().getPlayer(ownerId);
        if (owner == null || !owner.isAlive() || owner.isSpectator() || owner.serverLevel() == sl
                || resolveReturnLevel(sl.getServer(), owner.level().dimension().location().toString()) == null) {
            return false;
        }
        afterTick(sl.getServer(), () -> {
            if (companion.isAlive() && owner.isAlive() && owner.serverLevel() != companion.level()) {
                moveCompanion(companion, owner.serverLevel(), owner.getX(), owner.getY(), owner.getZ());
            }
        });
        return true;
    }

    /** Devuelve a Alice a su puesto en Ciudad Vega cuando su escolta termina dentro del Abismo. */
    public static void sendAliceHome(AliceNpcEntity alice) {
        if (!(alice.level() instanceof ServerLevel sl) || !ModDimensions.isAbyssRift(sl)) return;
        afterTick(sl.getServer(), () -> {
            if (!alice.isAlive() || !ModDimensions.isAbyssRift(alice.level())) return;
            ServerLevel overworld = sl.getServer().overworld();
            BlockPos post = CapitalCityManager.getAlicePost(overworld);
            moveCompanion(alice, overworld, post.getX() + 0.5, post.getY(), post.getZ() + 0.5);
        });
    }

    /** Si el dueño se desconecta dentro del Abismo, Alice no puede quedarse allí sola en una zona sin cargar. */
    public static void onOwnerLogout(ServerPlayer player) {
        if (!ModDimensions.isAbyssRift(player.level())) return;
        for (Mob mob : companionsInLevel(player)) {
            if (mob instanceof AliceNpcEntity alice) {
                alice.stopEscort();
                sendAliceHome(alice);
            }
        }
    }

    /** Cambiar de mundo a una entidad mientras se procesa su propio tick no es seguro: se deja para el siguiente. */
    private static void afterTick(MinecraftServer server, Runnable action) {
        server.tell(new TickTask(server.getTickCount(), action));
    }

    private static int cachedSanctuaryFloorY = -1;

    private static int findOrCreateSanctuary(ServerLevel level) {
        final int centerX = 8;
        final int centerZ = 8;

        // Fast-path: if already constructed in this session and the monolith is intact, return immediately without block writes
        if (cachedSanctuaryFloorY > 0) {
            BlockPos monolithCheck = new BlockPos(centerX, cachedSanctuaryFloorY, centerZ);
            if (level.getBlockState(monolithCheck).is(ModBlocks.RIFT_MONOLITH.get())) {
                return cachedSanctuaryFloorY;
            }
        }

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(centerX, 50, centerZ);
        int floorY = -1;

        for (int y = 35; y <= 85; y++) {
            cursor.set(centerX, y, centerZ);
            if (level.getBlockState(cursor).is(ModBlocks.RIFT_MONOLITH.get())) {
                cachedSanctuaryFloorY = y;
                return y;
            }
            boolean solidBelow = !level.getBlockState(cursor.below()).isAir();
            boolean air1 = level.getBlockState(cursor).isAir();
            boolean air2 = level.getBlockState(cursor.above()).isAir();
            boolean air3 = level.getBlockState(cursor.above(2)).isAir();
            if (solidBelow && air1 && air2 && air3) {
                floorY = y;
                break;
            }
        }

        if (floorY < 0) {
            floorY = 50;
        }

        // Use Block.UPDATE_CLIENTS (2) inside a single chunk (X: 6..10, Z: 6..10 in chunk 0,0)
        // to avoid cross-chunk neighbor cascades and lighting deadlocks during dimension entry.
        final int flags = Block.UPDATE_CLIENTS;
        var deepslate = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
        var air = Blocks.AIR.defaultBlockState();
        var torch = Blocks.SOUL_TORCH.defaultBlockState();

        // Guarantee a solid 7x7 platform at floorY - 1 and clear air space above it
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                int bx = centerX + dx;
                int bz = centerZ + dz;
                // Solid floor
                level.setBlock(new BlockPos(bx, floorY - 1, bz), deepslate, flags);
                // Clear headspace
                for (int dy = 0; dy <= 4; dy++) {
                    level.setBlock(new BlockPos(bx, floorY + dy, bz), air, flags);
                }
            }
        }

        // Construir Portal de Retorno de Obsidiana Llorosa en (centerX, floorY, centerZ - 2)
        var cryingObsidian = Blocks.CRYING_OBSIDIAN.defaultBlockState();
        int pz = centerZ - 2;
        // Base
        level.setBlock(new BlockPos(centerX, floorY, pz), cryingObsidian, flags);
        level.setBlock(new BlockPos(centerX + 1, floorY, pz), cryingObsidian, flags);
        // Columnas laterales
        for (int dy = 0; dy <= 4; dy++) {
            level.setBlock(new BlockPos(centerX - 1, floorY + dy, pz), cryingObsidian, flags);
            level.setBlock(new BlockPos(centerX + 2, floorY + dy, pz), cryingObsidian, flags);
        }
        // Techo
        level.setBlock(new BlockPos(centerX, floorY + 4, pz), cryingObsidian, flags);
        level.setBlock(new BlockPos(centerX + 1, floorY + 4, pz), cryingObsidian, flags);

        // Rellenar interior del portal (2 ancho x 3 alto)
        var portalState = ModBlocks.ABYSS_PORTAL.get().defaultBlockState().setValue(AbyssPortalBlock.AXIS, Direction.Axis.X);
        for (int dy = 1; dy <= 3; dy++) {
            level.setBlock(new BlockPos(centerX, floorY + dy, pz), portalState, flags);
            level.setBlock(new BlockPos(centerX + 1, floorY + dy, pz), portalState, flags);
        }

        // Place Central Return Monolith at (8, floorY, 9)
        BlockPos monolithPos = new BlockPos(centerX, floorY, centerZ + 1);
        level.setBlock(monolithPos, ModBlocks.RIFT_MONOLITH.get().defaultBlockState(), flags);

        // Soul Torches on corners to illuminate the sanctuary
        level.setBlock(new BlockPos(centerX + 3, floorY, centerZ + 3), torch, flags);
        level.setBlock(new BlockPos(centerX - 3, floorY, centerZ - 3), torch, flags);
        level.setBlock(new BlockPos(centerX - 3, floorY, centerZ + 3), torch, flags);
        level.setBlock(new BlockPos(centerX + 3, floorY, centerZ - 3), torch, flags);

        cachedSanctuaryFloorY = floorY;
        return floorY;
    }
}
