package com.pablo.tenseicraft.entities;

import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.party.PartyManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;
import java.util.function.IntConsumer;

/**
 * Contrato común para compañeros de historia únicos (Kaelen y Erika):
 * - Afinidad por jugador (0..100), charla cada 15 minutos y regalos personalizados.
 * - Reclutables al grupo a partir de 50 de afinidad.
 * - No respawnean por lore: si van a morir mientras acompañan al jugador, caen al suelo
 *   a 1 HP (Pose.SLEEPING), pierden el 50% de afinidad y deben ser reanimados agachándose
 *   junto a su cuerpo durante 10 segundos (recuperan el 50% de vida).
 */
public interface StoryCompanion {

    /** Enfriamiento de charla diaria: 15 minutos reales (900 s = 18000 ticks). */
    long CHAT_COOLDOWN_TICKS = 18000L;

    /** Afinidad mínima requerida para invitar al personaje al grupo. */
    int RECRUIT_AFFINITY_THRESHOLD = 50;

    /** Duración de la reanimación agachado: 10 segundos (200 ticks). */
    int REVIVE_DURATION_TICKS = 200;

    /** Radio máximo para reanimar agachado junto al cuerpo caído (~3.2 bloques). */
    double REVIVE_DISTANCE_SQ = 10.24D;

    /** Duración máxima de reclutamiento si hay otros jugadores online (15 min = 18000 ticks). */
    int RECRUIT_MULTIPLAYER_TICKS = 18000;

    /** Máximo de caídas toleradas antes de enojarse y abandonar el grupo (> 3 -> se va). */
    int MAX_DOWNED_BEFORE_ANGRY = 3;

    int getAffinity(Player player);

    void addAffinity(Player player, int delta);

    boolean canChatDaily(Player player);

    void recordChatDaily(Player player);

    @Nullable
    UUID getCompanionOwnerUuid();

    default boolean isRecruitedCompanion() {
        return getCompanionOwnerUuid() != null;
    }

    default boolean isRecruitedBy(@Nullable Player player) {
        UUID owner = getCompanionOwnerUuid();
        return owner != null && player != null && owner.equals(player.getUUID());
    }

    boolean isDowned();

    void setDowned(boolean downed);

    int getReviveProgressTicks();

    void setReviveProgressTicks(int ticks);

    int getDownedCount();

    void setDownedCount(int count);

    int getMultiplayerTicksRemaining();

    void setMultiplayerTicksRemaining(int ticks);

    AdventurerRank getStoryRank();

    boolean recruitCompanion(ServerPlayer player);

    void dismissCompanion(@Nullable ServerPlayer player);

    // =========================================================================
    // Regalos personalizados
    // =========================================================================

    enum GiftReaction {
        LOVED,
        NEUTRAL,
        DISLIKED,
        FLOWER_TSUNDERE
    }

    static boolean isMineralOrOre(ItemStack stack) {
        if (stack.isEmpty()) return false;
        return stack.is(Tags.Items.ORES)
                || stack.is(Tags.Items.RAW_MATERIALS)
                || stack.is(Tags.Items.INGOTS)
                || stack.is(Tags.Items.GEMS)
                || stack.is(Tags.Items.NUGGETS)
                || stack.is(Items.COAL)
                || stack.is(Items.CHARCOAL)
                || stack.is(Items.REDSTONE)
                || stack.is(Items.LAPIS_LAZULI)
                || stack.is(Items.QUARTZ)
                || stack.is(Items.AMETHYST_SHARD)
                || stack.is(Items.NETHERITE_SCRAP)
                || stack.is(ModItems.RAW_VOIDSTEEL.get())
                || stack.is(ModItems.VOIDSTEEL_INGOT.get());
    }

    /**
     * Kaelen:
     * - Le encantan: plumas, cualquier armadura que no sea de cuero y mapas del tesoro/exploración.
     * - Le disgustan: minerales de cualquier tipo y flores.
     */
    static GiftReaction evaluateKaelenGift(ItemStack stack) {
        if (stack.isEmpty()) return GiftReaction.NEUTRAL;
        if (stack.is(Items.FEATHER) || stack.is(Items.FILLED_MAP) || stack.is(Items.MAP)) {
            return GiftReaction.LOVED;
        }
        if (stack.getItem() instanceof ArmorItem armor
                && !armor.getMaterial().is(ArmorMaterials.LEATHER)) {
            return GiftReaction.LOVED;
        }
        if (stack.is(ItemTags.FLOWERS) || isMineralOrOre(stack)) {
            return GiftReaction.DISLIKED;
        }
        return GiftReaction.NEUTRAL;
    }

    /**
     * Erika:
     * - Le encantan: libros encantados, polvo del vacío y pasteles.
     * - Flores: reacción tsundere (te golpea y manda a volar!).
     * - Minerales: le disgustan.
     */
    static GiftReaction evaluateErikaGift(ItemStack stack) {
        if (stack.isEmpty()) return GiftReaction.NEUTRAL;
        if (stack.is(Items.ENCHANTED_BOOK)
                || stack.is(ModItems.VOID_DUST.get())
                || stack.is(Items.CAKE)
                || stack.is(Items.PUMPKIN_PIE)) {
            return GiftReaction.LOVED;
        }
        if (stack.is(ItemTags.FLOWERS)) {
            return GiftReaction.FLOWER_TSUNDERE;
        }
        if (isMineralOrOre(stack)) {
            return GiftReaction.DISLIKED;
        }
        return GiftReaction.NEUTRAL;
    }

    /** Easter egg tsundere: Erika golpea al jugador y lo manda a volar sin matarlo. */
    static void triggerErikaTsundereSlap(LivingEntity erika, ServerPlayer player) {
        Vec3 push = player.position().subtract(erika.position());
        double horizLen = Math.hypot(push.x, push.z);
        double nx = horizLen > 0.001 ? push.x / horizLen : 0.0;
        double nz = horizLen > 0.001 ? push.z / horizLen : 1.0;

        player.setDeltaMovement(nx * 1.45D, 0.72D, nz * 1.45D);
        player.hurtMarked = true;
        if (player.getHealth() > 2.0F) {
            player.hurt(erika.damageSources().mobAttack(erika), 1.0F);
        }

        ServerLevel sl = player.serverLevel();
        sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.2F, 1.15F);
        sl.playSound(null, erika.getX(), erika.getY(), erika.getZ(),
                SoundEvents.WIND_CHARGE_BURST.value(), SoundSource.NEUTRAL, 0.9F, 1.3F);
        sl.sendParticles(ParticleTypes.ANGRY_VILLAGER, erika.getX(), erika.getY() + 1.9, erika.getZ(),
                6, 0.3, 0.2, 0.3, 0.02);
        sl.sendParticles(ParticleTypes.CRIT, player.getX(), player.getY() + 1.0, player.getZ(),
                14, 0.3, 0.3, 0.3, 0.2);
    }

    // =========================================================================
    // Estado caído ("Downed") y Reanimación de 10 segundos agachado
    // =========================================================================

    /**
     * Se llama cuando un StoryCompanion reclutado recibiría daño letal.
     * Si cae más de 3 veces en el mismo contrato, se enoja y abandona el grupo.
     * Si no, lo deja a 1 HP acostado en el suelo y reduce un 50% la afinidad con su dueño.
     */
    static void enterDownedState(PathfinderMob mob, StoryCompanion sc, Runnable markDowned) {
        int newDownedCount = sc.getDownedCount() + 1;
        sc.setDownedCount(newDownedCount);

        if (mob.level() instanceof ServerLevel sl) {
            UUID ownerId = sc.getCompanionOwnerUuid();
            ServerPlayer owner = (ownerId != null && sl.getServer() != null)
                    ? sl.getServer().getPlayerList().getPlayer(ownerId)
                    : null;

            if (owner != null) {
                int current = sc.getAffinity(owner);
                int loss = (current + 1) / 2; // 50% de pérdida
                if (loss > 0) {
                    sc.addAffinity(owner, -loss);
                }
            }

            // Si ya cayó más de 3 veces, se enoja y abandona el grupo por su cuenta
            if (newDownedCount > MAX_DOWNED_BEFORE_ANGRY) {
                mob.setHealth(mob.getMaxHealth() * 0.5F);
                mob.setPose(Pose.STANDING);
                sl.playSound(null, mob.getX(), mob.getY(), mob.getZ(),
                        SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1.0F, 0.85F);
                sl.sendParticles(ParticleTypes.ANGRY_VILLAGER, mob.getX(), mob.getY() + 1.8, mob.getZ(),
                        8, 0.35, 0.25, 0.35, 0.02);
                if (owner != null) {
                    owner.sendSystemMessage(Component.translatable(
                            "tenseicraft.story_companion.left_angry",
                            mob.getDisplayName()
                    ).withStyle(ChatFormatting.RED));
                }
                sc.dismissCompanion(owner);
                return;
            }

            mob.setHealth(1.0F);
            mob.setTarget(null);
            mob.getNavigation().stop();
            mob.setPose(Pose.SLEEPING);
            markDowned.run();

            sl.playSound(null, mob.getX(), mob.getY(), mob.getZ(),
                    SoundEvents.PLAYER_HURT, SoundSource.NEUTRAL, 1.0F, 0.75F);
            sl.sendParticles(ParticleTypes.SMOKE, mob.getX(), mob.getY() + 0.5, mob.getZ(),
                    14, 0.35, 0.15, 0.35, 0.02);

            if (owner != null) {
                owner.sendSystemMessage(Component.translatable(
                        "tenseicraft.story_companion.downed_alert",
                        mob.getDisplayName(),
                        sc.getAffinity(owner)
                ).withStyle(ChatFormatting.RED));
            }
        }
    }

    /**
     * En multijugador (> 1 jugador conectado), el reclutamiento de NPCs únicos dura 15 minutos
     * para evitar que un jugador los acapare. En solitario (1 jugador) dura indefinidamente.
     */
    static void tickMultiplayerDuration(PathfinderMob mob, StoryCompanion sc) {
        if (!(mob.level() instanceof ServerLevel sl) || sl.getServer() == null) return;
        if (!sc.isRecruitedCompanion()) return;
        if (sl.getServer().getPlayerCount() <= 1) return; // En solitario dura para siempre

        int rem = sc.getMultiplayerTicksRemaining() - 1;
        sc.setMultiplayerTicksRemaining(rem);
        if (rem <= 0) {
            UUID ownerId = sc.getCompanionOwnerUuid();
            ServerPlayer owner = ownerId != null ? sl.getServer().getPlayerList().getPlayer(ownerId) : null;
            if (owner != null) {
                owner.sendSystemMessage(Component.translatable(
                        "tenseicraft.story_companion.mp_expired",
                        mob.getDisplayName()
                ).withStyle(ChatFormatting.YELLOW));
            }
            sc.dismissCompanion(owner);
        }
    }

    /**
     * Tick del servidor mientras el compañero está caído (acostado a 1 HP).
     * Si el dueño o un aliado de la Party se agacha a <= 3.2 bloques durante 10 s (200 ticks),
     * lo reanima con el 50% de su vida máxima.
     */
    static void tickDownedRevive(PathfinderMob mob, StoryCompanion sc,
                                 IntConsumer setReviveTicks, Runnable onRevived) {
        mob.setPose(Pose.SLEEPING);
        mob.setHealth(1.0F);
        mob.setTarget(null);
        mob.getNavigation().stop();
        mob.setDeltaMovement(0.0, Math.min(0.0, mob.getDeltaMovement().y), 0.0);

        if (!(mob.level() instanceof ServerLevel sl)) {
            return;
        }

        // Partículas sutiles indicando que está caído
        if (mob.tickCount % 20 == 0) {
            sl.sendParticles(ParticleTypes.DAMAGE_INDICATOR, mob.getX(), mob.getY() + 0.4, mob.getZ(),
                    2, 0.25, 0.1, 0.25, 0.01);
        }

        // Buscar un jugador aliado agachado cerca
        ServerPlayer reviver = null;
        for (ServerPlayer sp : sl.players()) {
            if (!sp.isAlive() || sp.isSpectator()) continue;
            if (!sp.isShiftKeyDown()) continue;
            if (sp.distanceToSqr(mob) > REVIVE_DISTANCE_SQ) continue;
            if (sc.isRecruitedBy(sp) || PartyManager.isAllied(sp, mob)) {
                reviver = sp;
                break;
            }
        }

        int progress = sc.getReviveProgressTicks();
        if (reviver != null) {
            progress++;
            setReviveTicks.accept(progress);

            if (progress % 10 == 0) {
                sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, mob.getX(), mob.getY() + 0.5, mob.getZ(),
                        4, 0.3, 0.2, 0.3, 0.02);
            }
            if (progress % 20 == 0 && progress < REVIVE_DURATION_TICKS) {
                float pitch = 0.85F + (progress / (float) REVIVE_DURATION_TICKS) * 0.5F;
                sl.playSound(null, mob.getX(), mob.getY(), mob.getZ(),
                        SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.45F, pitch);
            }

            float secsLeft = Math.max(0.0F, (REVIVE_DURATION_TICKS - progress) / 20.0F);
            int pct = Math.min(100, (progress * 100) / REVIVE_DURATION_TICKS);
            reviver.displayClientMessage(Component.translatable(
                    "tenseicraft.story_companion.reviving_bar",
                    mob.getDisplayName(), pct, String.format("%.1f", secsLeft)
            ).withStyle(ChatFormatting.GREEN), true);

            if (progress >= REVIVE_DURATION_TICKS) {
                setReviveTicks.accept(0);
                onRevived.run();
                mob.setPose(Pose.STANDING);
                mob.setHealth(mob.getMaxHealth() * 0.5F);
                sl.playSound(null, mob.getX(), mob.getY(), mob.getZ(),
                        SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.7F, 1.2F);
                sl.sendParticles(ParticleTypes.HEART, mob.getX(), mob.getY() + 1.2, mob.getZ(),
                        12, 0.4, 0.4, 0.4, 0.05);
                reviver.displayClientMessage(Component.translatable(
                        "tenseicraft.story_companion.revived_ok", mob.getDisplayName()
                ).withStyle(ChatFormatting.GOLD), true);
            }
        } else if (progress > 0) {
            setReviveTicks.accept(Math.max(0, progress - 2));
        }
    }

    /**
     * Seguimiento al dueño y selección de objetivo defensivo/ofensivo para compañeros de historia.
     */
    static void tickCompanionFollowAndTarget(PathfinderMob mob, StoryCompanion sc) {
        if (!(mob.level() instanceof ServerLevel sl) || sc.isDowned()) return;
        UUID ownerId = sc.getCompanionOwnerUuid();
        if (ownerId == null || sl.getServer() == null) return;

        ServerPlayer owner = sl.getServer().getPlayerList().getPlayer(ownerId);
        if (owner == null || !owner.isAlive() || owner.level() != sl) {
            return;
        }
        if (com.pablo.tenseicraft.party.CompanionTravel.shouldHold(owner)) {
            // Favor de un dios: espera aquí a que su compañero de viaje regrese
            mob.getNavigation().stop();
            return;
        }

        // Limpiar target si es aliado o murió
        LivingEntity curTarget = mob.getTarget();
        if (curTarget != null && (!curTarget.isAlive() || PartyManager.isAllied(mob, curTarget) || curTarget == owner)) {
            mob.setTarget(null);
            curTarget = null;
        }

        double distSq = mob.distanceToSqr(owner);
        if (distSq > 676.0D) { // > 26 bloques -> teletransporte cerca del dueño
            mob.teleportTo(owner.getX() + (mob.getRandom().nextDouble() - 0.5) * 2.0,
                    owner.getY(),
                    owner.getZ() + (mob.getRandom().nextDouble() - 0.5) * 2.0);
            mob.setTarget(null);
            return;
        }

        // Buscar target: 1) quien atacó al dueño recientemente, 2) a quien ataca el dueño, 3) hostil cercano
        if (curTarget == null && mob.tickCount % 10 == 0) {
            LivingEntity candidate = owner.getLastHurtByMob();
            if (candidate == null || !candidate.isAlive() || PartyManager.isAllied(mob, candidate)
                    || candidate.distanceToSqr(owner) > 400.0D) {
                candidate = owner.getLastHurtMob();
            }
            if (candidate == null || !candidate.isAlive() || PartyManager.isAllied(mob, candidate)
                    || candidate.distanceToSqr(owner) > 400.0D) {
                AABB area = mob.getBoundingBox().inflate(12.0D, 5.0D, 12.0D);
                List<Mob> hostiles = sl.getEntitiesOfClass(Mob.class, area,
                        m -> m.isAlive() && m instanceof Enemy && !PartyManager.isAllied(mob, m));
                double bestD = Double.MAX_VALUE;
                for (Mob h : hostiles) {
                    double d = h.distanceToSqr(mob);
                    if (d < bestD) {
                        bestD = d;
                        candidate = h;
                    }
                }
            }
            if (candidate != null && candidate.isAlive() && !PartyManager.isAllied(mob, candidate)) {
                mob.setTarget(candidate);
                curTarget = candidate;
            }
        }

        // Si no tiene objetivo y está lejos del dueño (> 4.5 bloques), seguirlo
        if (curTarget == null && distSq > 20.25D && mob.tickCount % 10 == 0) {
            mob.getNavigation().moveTo(owner, 1.15D);
        }
    }
}
