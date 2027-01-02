package com.pablo.tenseicraft.party;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.divine.DivineTrialManager;
import com.pablo.tenseicraft.entities.AdventurerNpcEntity;
import com.pablo.tenseicraft.entities.CompanionStance;
import com.pablo.tenseicraft.entities.SpiritualReaperEntity;
import com.pablo.tenseicraft.entities.StoryCompanion;
import com.pablo.tenseicraft.events.DivineHeraldManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Viajes de los compañeros NPC (aventureros contratados, Segadores reclutados, Kaelen y Erika):
 * <ul>
 *   <li>{@link #pull} los lleva con su dueño al cambiar de zona o de mundo;</li>
 *   <li>{@link #shouldHold} les dice cuándo esperar quietos (favores y audiencias de los dioses);</li>
 *   <li>y una red de seguridad recuerda dónde quedó cada uno para reunirlo con su dueño si se pierde.</li>
 * </ul>
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class CompanionTravel {

    /** A partir de esta distancia en el mismo mundo se da por perdido y se reúne con su dueño. */
    private static final double LOST_DISTANCE_SQ = 64.0D * 64.0D;
    /** Intentos de cargar su última posición antes de olvidarlo. */
    private static final int MAX_TRIES = 4;

    /** Compañeros cargados ahora mismo (solo hilo del servidor). */
    private static final Map<UUID, Mob> LOADED = new HashMap<>();

    private CompanionTravel() {
    }

    // ------------------------------------------------------------------ quién sigue a quién

    /** Dueño al que esta entidad está siguiendo ahora, o null si no es un compañero o se le pidió esperar. */
    @Nullable
    public static UUID followedOwnerId(Entity e) {
        if (!e.isAlive()) return null;
        if (e instanceof AdventurerNpcEntity adv) {
            return adv.isHired() && !adv.isStaying() && adv.getStance() == CompanionStance.FOLLOW
                    ? adv.getHiringPlayerUUID() : null;
        }
        if (e instanceof SpiritualReaperEntity reaper) {
            return reaper.isRecruited() && !reaper.isWaiting() ? reaper.getRecruiterUUID() : null;
        }
        if (e instanceof StoryCompanion sc) {
            return sc.isRecruitedCompanion() && !sc.isDowned() ? sc.getCompanionOwnerUuid() : null;
        }
        return null;
    }

    private static boolean canBeCompanion(Entity e) {
        return e instanceof AdventurerNpcEntity || e instanceof SpiritualReaperEntity
                || (e instanceof Mob && e instanceof StoryCompanion);
    }

    /** ¿El dueño está ocupado con un dios? Mientras dure, los compañeros lo esperan donde los dejó. */
    public static boolean shouldHold(ServerPlayer owner) {
        return DivineHeraldManager.isBusyWithGod(owner.getUUID()) || DivineTrialManager.isInTrial(owner.getUUID());
    }

    /** ¿Puede el compañero seguir o teletransportarse junto a su dueño ahora? */
    public static boolean canFollow(Entity companion, Entity owner) {
        return companion.level() == owner.level()
                && !(owner instanceof ServerPlayer sp && shouldHold(sp));
    }

    // ------------------------------------------------------------------ traslados

    /** Lleva junto a {@code owner} (en cualquier mundo) a los compañeros que lo seguían cerca de {@code fromPos}. */
    public static void pull(ServerPlayer owner, ServerLevel fromLevel, Vec3 fromPos, double radius) {
        AABB box = new AABB(fromPos, fromPos).inflate(radius, 24.0, radius);
        for (Mob mob : fromLevel.getEntitiesOfClass(Mob.class, box,
                m -> owner.getUUID().equals(followedOwnerId(m)))) {
            move(mob, owner.serverLevel(), owner.position(), owner.getYRot());
        }
    }

    public static void move(Mob mob, ServerLevel to, Vec3 dest, float yRot) {
        mob.stopRiding();
        mob.getNavigation().stop();
        mob.setTarget(null);
        mob.resetFallDistance();
        mob.teleportTo(to, dest.x, dest.y, dest.z, Set.of(), yRot, 0.0F);
    }

    // ------------------------------------------------------------------ red de seguridad

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && canBeCompanion(event.getEntity())) {
            LOADED.put(event.getEntity().getUUID(), (Mob) event.getEntity());
        }
    }

    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) {
        Entity e = event.getEntity();
        if (!(event.getLevel() instanceof ServerLevel sl) || !canBeCompanion(e)) return;
        // Al cambiar de mundo entra la copia nueva antes de salir la vieja: no hay que borrar la nueva
        if (LOADED.get(e.getUUID()) == e) LOADED.remove(e.getUUID());
        Entity.RemovalReason reason = e.getRemovalReason();
        if (reason == Entity.RemovalReason.KILLED || reason == Entity.RemovalReason.DISCARDED) {
            Records.get(sl.getServer()).forget(e.getUUID());
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        LOADED.clear();
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        int t = server.getTickCount();
        if (t % 40 != 0) return;
        Records records = Records.get(server);

        for (Mob mob : new ArrayList<>(LOADED.values())) {
            if (mob.isRemoved() || !(mob.level() instanceof ServerLevel level)) continue;
            UUID ownerId = followedOwnerId(mob);
            if (ownerId == null) {
                records.forget(mob.getUUID());
                continue;
            }
            ServerPlayer owner = server.getPlayerList().getPlayer(ownerId);
            if (owner != null && canReceive(owner)
                    && (owner.level() != level || mob.distanceToSqr(owner) > LOST_DISTANCE_SQ)) {
                move(mob, owner.serverLevel(), owner.position(), owner.getYRot());
                continue;
            }
            records.remember(mob.getUUID(), ownerId, mob.level().dimension(), mob.blockPosition());
        }

        if (t % 200 == 0) searchLost(server, records);
    }

    /** Carga por unos segundos la última posición conocida de quien falta; al cargarse, el barrido normal lo reúne. */
    private static void searchLost(MinecraftServer server, Records records) {
        Iterator<Map.Entry<UUID, Last>> it = records.last.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Last> entry = it.next();
            if (LOADED.containsKey(entry.getKey())) continue;
            Last last = entry.getValue();
            ServerPlayer owner = server.getPlayerList().getPlayer(last.owner);
            ServerLevel level = server.getLevel(last.dim);
            if (owner == null || !canReceive(owner)) continue;
            if (level == null || last.tries >= MAX_TRIES) {
                it.remove();
                records.setDirty();
                continue;
            }
            last.tries++;
            level.getChunkSource().addRegionTicket(TicketType.PORTAL, new ChunkPos(last.pos), 3, last.pos);
        }
    }

    /** Solo se reúnen en los mundos normales y con el dueño en suelo firme; las instancias tienen su propia entrada. */
    private static boolean canReceive(ServerPlayer owner) {
        if (!owner.isAlive() || owner.isSpectator() || !(owner.onGround() || owner.isInWater()) || shouldHold(owner)) return false;
        ResourceKey<Level> dim = owner.level().dimension();
        return dim == Level.OVERWORLD || dim == Level.NETHER || dim == Level.END;
    }

    private static final class Last {
        final UUID owner;
        final ResourceKey<Level> dim;
        final BlockPos pos;
        int tries;

        Last(UUID owner, ResourceKey<Level> dim, BlockPos pos) {
            this.owner = owner;
            this.dim = dim;
            this.pos = pos;
        }
    }

    /** Última posición conocida de cada compañero, guardada con el mundo. */
    private static final class Records extends SavedData {
        private static final String NAME = "tenseicraft_companion_positions";
        final Map<UUID, Last> last = new HashMap<>();

        static Records get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(
                    new SavedData.Factory<>(Records::new, Records::load), NAME);
        }

        void remember(UUID id, UUID owner, ResourceKey<Level> dim, BlockPos pos) {
            Last old = last.get(id);
            if (old != null && old.tries == 0 && old.pos.equals(pos) && old.dim == dim && old.owner.equals(owner)) return;
            last.put(id, new Last(owner, dim, pos.immutable()));
            setDirty();
        }

        void forget(UUID id) {
            if (last.remove(id) != null) setDirty();
        }

        static Records load(CompoundTag tag, HolderLookup.Provider provider) {
            Records r = new Records();
            for (Tag t : tag.getList("Companions", Tag.TAG_COMPOUND)) {
                CompoundTag c = (CompoundTag) t;
                ResourceLocation dim = ResourceLocation.tryParse(c.getString("Dim"));
                if (dim == null || !c.hasUUID("Id") || !c.hasUUID("Owner")) continue;
                r.last.put(c.getUUID("Id"), new Last(c.getUUID("Owner"),
                        ResourceKey.create(Registries.DIMENSION, dim), BlockPos.of(c.getLong("Pos"))));
            }
            return r;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
            ListTag list = new ListTag();
            last.forEach((id, l) -> {
                CompoundTag c = new CompoundTag();
                c.putUUID("Id", id);
                c.putUUID("Owner", l.owner);
                c.putString("Dim", l.dim.location().toString());
                c.putLong("Pos", l.pos.asLong());
                list.add(c);
            });
            tag.put("Companions", list);
            return tag;
        }
    }
}
