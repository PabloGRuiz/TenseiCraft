package com.pablo.tenseicraft.entities.ai;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.entities.AdventurerNpcEntity;
import com.pablo.tenseicraft.entities.AliceNpcEntity;
import com.pablo.tenseicraft.entities.CourtMageEntity;
import com.pablo.tenseicraft.entities.ElderWizardNpcEntity;
import com.pablo.tenseicraft.entities.GuildMasterNpcEntity;
import com.pablo.tenseicraft.entities.MeguNpcEntity;
import com.pablo.tenseicraft.entities.MiraiCaptainNpcEntity;
import com.pablo.tenseicraft.entities.RedfoxEntity;
import com.pablo.tenseicraft.entities.ReimuNpcEntity;
import com.pablo.tenseicraft.entities.SpiritualReaperEntity;
import com.pablo.tenseicraft.entities.TownswomanNpcEntity;
import com.pablo.tenseicraft.entities.WindMasterNpcEntity;
import com.pablo.tenseicraft.entities.WorldTravelerNpcEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Comportamiento social común de los NPC con los que se habla:
 * <ul>
 *   <li><b>Conversación:</b> al hablarles se quedan quietos mirándote mientras tengas abierto su diálogo, tienda o
 *   diario (el cliente envía un latido con {@code NpcTalkPayload}; sin latido la conversación caduca sola).</li>
 *   <li><b>Saludo:</b> los NPC de facción y tiendas te miran y dicen una línea en un globo cuando llegas cerca.</li>
 *   <li><b>Puesto de trabajo:</b> algunos NPC fijos pasean solo alrededor de su puesto (guardado en sus datos).</li>
 * </ul>
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class NpcSocial {

    public static final String TAG_HOME = "TenseiNpcHome";
    /** Ticks que dura una conversación sin latido del cliente (cubre la latencia hasta que abre la pantalla). */
    public static final int TALK_GRACE_TICKS = 40;
    public static final int TALK_HEARTBEAT_TICKS = 30;
    private static final double TALK_MAX_DIST_SQR = 10.0 * 10.0;

    private record Talk(UUID player, long until) {}

    /** NPC (UUID) -> conversación en curso. */
    private static final Map<UUID, Talk> TALKS = new ConcurrentHashMap<>();
    /** NPC (UUID) -> (jugador -> último tick en que estuvo cerca). Lo usa {@link NpcGreetGoal}. */
    static final Map<UUID, Map<UUID, Long>> LAST_NEAR = new ConcurrentHashMap<>();
    /** NPC (UUID) -> (jugador -> último saludo). */
    static final Map<UUID, Map<UUID, Long>> LAST_GREET = new ConcurrentHashMap<>();

    private NpcSocial() {}

    // ------------------------------------------------------------------ clasificación

    /** Clave del NPC para sus líneas de saludo; {@code null} si no saluda. */
    @Nullable
    public static String typeOf(Entity e) {
        if (e instanceof GuildMasterNpcEntity) return "guild_master";
        if (e instanceof ElderWizardNpcEntity) return "elder_wizard";
        if (e instanceof MiraiCaptainNpcEntity) return "mirai";
        if (e instanceof WorldTravelerNpcEntity) return "traveler";
        if (e instanceof MeguNpcEntity) return "megu";
        if (e instanceof ReimuNpcEntity) return "reimu";
        if (e instanceof AliceNpcEntity) return "alice";
        if (e instanceof RedfoxEntity) return "redfox";
        if (e instanceof WindMasterNpcEntity) return "wind_master";
        if (e instanceof AdventurerNpcEntity adv && adv.isGateGuard() && !adv.isHired()) return "guard";
        if (e instanceof TownswomanNpcEntity) return "citizen";
        return null;
    }

    /** NPC que se quedan quietos cuando les hablas. */
    public static boolean canTalk(Entity e) {
        return typeOf(e) != null
                || e instanceof AdventurerNpcEntity
                || e instanceof TownswomanNpcEntity
                || e instanceof CourtMageEntity
                || e instanceof SpiritualReaperEntity;
    }

    /** Radio del puesto de trabajo (0 = pasea libre o ya tiene su propio anclaje). */
    public static int homeRadius(Entity e) {
        if (e instanceof GuildMasterNpcEntity) return 10;
        if (e instanceof ElderWizardNpcEntity) return 10;
        if (e instanceof MeguNpcEntity) return 8;
        if (e instanceof RedfoxEntity) return 10;
        return 0;
    }

    /** Llamar al final de {@code registerGoals()} de cada NPC conversable. */
    public static void install(PathfinderMob npc, GoalSelector goals) {
        goals.addGoal(0, new NpcTalkGoal(npc));
        // Guardias y ciudadanos también saludan (el tipo se decide en cada saludo: un guardia contratado no)
        if (typeOf(npc) != null || npc instanceof AdventurerNpcEntity || npc instanceof TownswomanNpcEntity) {
            goals.addGoal(0, new NpcGreetGoal(npc));
        }
        if (homeRadius(npc) > 0) {
            goals.addGoal(1, new NpcNightRestGoal(npc));
            goals.addGoal(2, new MoveTowardsRestrictionGoal(npc, 0.6D));
        }
    }

    // ------------------------------------------------------------------ frases en globo

    private static final String TAG_BARK_AT = "TenseiCompanionBarkAt";
    /** Enfriamiento de las frases normales por NPC. */
    public static final int BARK_COOLDOWN = 160;

    /**
     * Globo de diálogo sobre un NPC con una variante al azar de {@code keyBase.0 ... keyBase.5}, visible para los
     * jugadores a 32 bloques. Las frases normales respetan un enfriamiento; las importantes suenan siempre.
     */
    public static void bark(net.minecraft.world.entity.Mob npc, String keyBase, boolean important) {
        if (!(npc.level() instanceof net.minecraft.server.level.ServerLevel sl)) return;
        long now = sl.getGameTime();
        long last = npc.getPersistentData().getLong(TAG_BARK_AT);
        if (!important && now - last < BARK_COOLDOWN) return;
        npc.getPersistentData().putLong(TAG_BARK_AT, now);
        var payload = new com.pablo.tenseicraft.network.CombatBarkPayload(npc.getId(), keyBase);
        for (ServerPlayer p : sl.players()) {
            if (p.distanceToSqr(npc) < 32.0D * 32.0D) {
                net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, payload);
            }
        }
    }

    // ------------------------------------------------------------------ conversación

    public static void beginTalk(PathfinderMob npc, Player player, int ticks) {
        long until = npc.level().getGameTime() + ticks;
        TALKS.put(npc.getUUID(), new Talk(player.getUUID(), until));
        npc.getNavigation().stop();
    }

    public static void endTalk(Entity npc, Player player) {
        Talk t = TALKS.get(npc.getUUID());
        if (t != null && t.player().equals(player.getUUID())) {
            TALKS.remove(npc.getUUID());
        }
    }

    /** Jugador con el que está hablando ahora, o {@code null}. */
    @Nullable
    public static Player talkPartner(PathfinderMob npc) {
        Talk t = TALKS.get(npc.getUUID());
        if (t == null) return null;
        if (npc.level().getGameTime() > t.until()) {
            TALKS.remove(npc.getUUID());
            return null;
        }
        Player p = npc.level().getPlayerByUUID(t.player());
        if (p == null || !p.isAlive() || p.distanceToSqr(npc) > TALK_MAX_DIST_SQR) {
            TALKS.remove(npc.getUUID());
            return null;
        }
        return p;
    }

    public static boolean isTalking(PathfinderMob npc) {
        return talkPartner(npc) != null;
    }

    /** Latido o cierre enviado por el cliente. */
    public static void onClientTalkState(ServerPlayer player, int entityId, boolean talking) {
        Entity e = player.serverLevel().getEntity(entityId);
        if (!(e instanceof PathfinderMob npc) || !canTalk(npc)) return;
        if (talking) {
            if (npc.distanceToSqr(player) <= TALK_MAX_DIST_SQR) {
                beginTalk(npc, player, TALK_HEARTBEAT_TICKS);
            }
        } else {
            endTalk(npc, player);
        }
    }

    @SubscribeEvent
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getLevel().isClientSide() || event.getHand() != InteractionHand.MAIN_HAND) return;
        if (event.getTarget() instanceof PathfinderMob npc && canTalk(npc) && npc.getTarget() == null) {
            beginTalk(npc, event.getEntity(), TALK_GRACE_TICKS);
        }
    }

    // ------------------------------------------------------------------ saludo

    /** Borra los recuerdos de saludo de un NPC para que vuelva a saludar (pruebas). */
    public static void resetGreetings(Entity npc) {
        LAST_NEAR.remove(npc.getUUID());
        LAST_GREET.remove(npc.getUUID());
    }

    // ------------------------------------------------------------------ puesto de trabajo

    public static void setHome(PathfinderMob npc, BlockPos pos) {
        npc.getPersistentData().putLong(TAG_HOME, pos.asLong());
        int r = homeRadius(npc);
        if (r > 0) npc.restrictTo(pos, r);
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (!(event.getEntity() instanceof PathfinderMob npc)) return;
        int r = homeRadius(npc);
        if (r <= 0) return;
        BlockPos home = npc.getPersistentData().contains(TAG_HOME)
                ? BlockPos.of(npc.getPersistentData().getLong(TAG_HOME))
                : npc.blockPosition().immutable();
        setHome(npc, home);
    }

    /** Limpieza al descargar el NPC (evita que los mapas crezcan sin fin). */
    public static void forget(Entity npc) {
        TALKS.remove(npc.getUUID());
        LAST_NEAR.remove(npc.getUUID());
        LAST_GREET.remove(npc.getUUID());
    }

    @SubscribeEvent
    public static void onLeave(net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide() && canTalk(event.getEntity())) {
            forget(event.getEntity());
        }
    }
}
