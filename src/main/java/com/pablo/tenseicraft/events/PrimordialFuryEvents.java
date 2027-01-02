package com.pablo.tenseicraft.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.StatType;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.network.PrimordialFuryComboPayload;
import com.pablo.tenseicraft.network.SpawnLodestoneVfxPayload;
import com.pablo.tenseicraft.network.StartSpiritualResonanceCinematicPayload;
import com.pablo.tenseicraft.network.SyncEntityAuraPayload;
import com.pablo.tenseicraft.network.SyncEntitySmokePayload;
import com.pablo.tenseicraft.network.SyncOppressiveAuraPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Motor del modo temporal "Furia Primordial" (estilo Modo Tachy + Manto Celestial).
 * - Se carga peleando con la Espada Espiritual sellada (0% -> 100%).
 * - Al 100%, presionar [Z] desata el Manto Celestial por tiempo limitado (~22s).
 * - Habilita 3 combos destructivos (100% visuales, sin romper bloques del terreno).
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public class PrimordialFuryEvents {

    private static final float DRAIN_PER_TICK = 0.22f; // ~454 ticks (~22.7 segundos)
    private static final float CHARGE_PER_HIT = 1.8f;
    private static final float CHARGE_PER_KILL = 4.0f;
    private static final long CHARGE_HIT_COOLDOWN_TICKS = 5L;
    private static final long COMBO_COOLDOWN_TICKS = 14L;
    private static final long SLASH_COOLDOWN_TICKS = 7L;

    private static final Map<UUID, Long> LAST_CHARGE_HIT_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_COMBO_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_SLASH_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_ASCENDING_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> AERIAL_DROP_START_TICK = new ConcurrentHashMap<>();

    /** Apaga la Furia y el Manto Celestial sin gastar la carga que quede. */
    public static void endFury(ServerPlayer player, PlayerRpgData data) {
        if (!data.isPrimordialFuryActive()) return;
        data.setPrimordialFuryActive(false);
        data.setCelestialMantleActive(false);
        AERIAL_DROP_START_TICK.remove(player.getUUID());
        for (var effect : java.util.List.of(MobEffects.MOVEMENT_SPEED, MobEffects.DAMAGE_BOOST,
                MobEffects.DAMAGE_RESISTANCE, MobEffects.JUMP, MobEffects.REGENERATION)) {
            MobEffectInstance active = player.getEffect(effect);
            if (active != null && active.getDuration() <= 30) player.removeEffect(effect);
        }
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new SyncEntitySmokePayload(player.getId(), false, 0L));
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new SyncEntityAuraPayload(player.getId(), 0L, 0.0f, 0));
    }

    public static void tryActivateFury(ServerPlayer player) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || !data.isDenseSoul() || !data.isPrimordialFuryTrained()) return;
        if (com.pablo.tenseicraft.superform.SuperForm.blocksOtherForms(player)) return;

        if (data.isPrimordialFuryActive()) {
            player.displayClientMessage(Component.translatable("tenseicraft.fury.already_active",
                    Math.round(data.getPrimordialFuryCharge())), true);
            return;
        }

        if (data.getPrimordialFuryCharge() < 100.0f) {
            player.displayClientMessage(Component.translatable("tenseicraft.fury.insufficient_charge",
                    Math.round(data.getPrimordialFuryCharge())), true);
            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.7f, 1.3f);
            return;
        }

        // ¡DESATAR FURIA PRIMORDIAL + CINEMÁTICA DEL MANTO CELESTIAL!
        long gameTime = player.level().getGameTime();
        int cinematicTicks = 70;
        long totalDurationTicks = 525L; // ~70 ticks cinemática + ~455 ticks combate
        data.setPrimordialFuryActive(true);
        data.setCelestialMantleActive(true);
        data.activatePrimordialCinematic(gameTime, cinematicTicks);
        ModAttributesHandler.updatePlayerAttributes(player);
        ModNetworking.syncToPlayer(player);

        float auraPower = Math.max(95.0f, data.getAuraStat(player) * 1.85f);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                new StartSpiritualResonanceCinematicPayload(
                        player.getId(), cinematicTicks, 35,
                        StartSpiritualResonanceCinematicPayload.MODE_PRIMORDIAL_FORM));
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new SyncEntitySmokePayload(player.getId(), true, 0L));
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                new SyncEntityAuraPayload(player.getId(), totalDurationTicks, auraPower, 0xFFF2AA));
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                new SyncOppressiveAuraPayload(player.getId(), (long) cinematicTicks, 14.0f, auraPower, 0xFFF2AA));
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, cinematicTicks + 10, 4, false, false, true));

        ServerLevel sl = player.serverLevel();
        double px = player.getX();
        double py = player.getY();
        double pz = player.getZ();

        // Onda expansiva visual y sonora de activación
        sl.playSound(null, px, py, pz, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 0.7f, 1.35f);
        sl.playSound(null, px, py, pz, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0f, 1.2f);
        sl.playSound(null, px, py, pz, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.5f, 1.45f);

        // VFX 3D limpio de activación de Furia Primordial (pilar + onda expansiva dorada)
        sl.sendParticles(ParticleTypes.END_ROD, px, py + 1.1, pz, 12, 0.6, 0.8, 0.6, 0.12);
        com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendPillar(sl, px, py + 0.05D, pz, 0xFFF2AA, 2.6F, 42);
        com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendShockwave(sl, px, py + 0.15D, pz, 0xFFF2AA, 6.8F, 24);

        // Empuje inicial a enemigos cercanos al desatar el aura
        AABB pushArea = player.getBoundingBox().inflate(6.0, 3.0, 6.0);
        for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, pushArea, e -> SpiritualSwordItem.isValidCombatTarget(player, e))) {
            Vec3 away = target.position().subtract(player.position());
            Vec3 flat = new Vec3(away.x, 0.0, away.z);
            if (flat.lengthSqr() < 1.0E-4) flat = new Vec3(1.0, 0.0, 0.0);
            Vec3 push = flat.normalize().scale(1.15).add(0.0, 0.45, 0.0);
            target.setDeltaMovement(push);
            target.hurtMarked = true;
        }

        player.displayClientMessage(Component.translatable("tenseicraft.fury.unleashed.actionbar"), true);
        player.sendSystemMessage(Component.translatable("tenseicraft.fury.unleashed.chat"));
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null) return;

        long gameTime = player.level().getGameTime();

        // Verificar aterrizaje de Caída Destructiva (Combo 2)
        Long dropStart = AERIAL_DROP_START_TICK.get(player.getUUID());
        if (dropStart != null) {
            ServerLevel sl = player.serverLevel();
            sl.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.4, player.getZ(), 4, 0.25, 0.2, 0.25, 0.03);
            sl.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 0.5, player.getZ(), 3, 0.2, 0.2, 0.2, 0.04);
            player.fallDistance = 0.0F;

            boolean landed = player.onGround() && (gameTime - dropStart) >= 2;
            boolean timedOut = (gameTime - dropStart) > 45;
            if (landed || timedOut) {
                AERIAL_DROP_START_TICK.remove(player.getUUID());
                if (landed) {
                    triggerAerialDropImpact(player, data);
                }
            }
        }

        if (!data.isPrimordialFuryActive()) return;

        if (!data.isDenseSoul()) {
            data.setPrimordialFuryActive(false);
            data.setCelestialMantleActive(false);
            AERIAL_DROP_START_TICK.remove(player.getUUID());
            ModAttributesHandler.updatePlayerAttributes(player);
            ModNetworking.syncToPlayer(player);
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new SyncEntitySmokePayload(player.getId(), false, 0L));
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                    new SyncEntityAuraPayload(player.getId(), 0L, 0.0f, 0));
            return;
        }

        // Pausar drenado durante la cinemática de activación para no desperdiciar tiempo útil de combate
        if (!data.isPrimordialCinematicActive(gameTime)) {
            float nextCharge = data.getPrimordialFuryCharge() - com.pablo.tenseicraft.skills.FactionEffects.furyDrainPerTick(data, DRAIN_PER_TICK);
            data.setPrimordialFuryCharge(nextCharge);
        }
        player.fallDistance = 0.0F;

        // Buffs grosos durante Furia Primordial
        if (gameTime % 10 == 0) {
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 30, 2, false, false, true));
            player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 30, 2, false, false, true));
            player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 30, 0, false, false, true));
            player.addEffect(new MobEffectInstance(MobEffects.JUMP, 30, 1, false, false, true));
            player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 30, 0, false, false, true));
        }

        // Sincronizar cada 5 ticks para que la barra del HUD baje de forma fluida
        if (gameTime % 5 == 0) {
            ModNetworking.syncToPlayer(player);
        }

        // Cuando la barra llega a 0%, finalizar el modo y apagar el Manto Celestial
        if (data.getPrimordialFuryCharge() <= 0.0f) {
            data.setPrimordialFuryActive(false);
            data.setCelestialMantleActive(false);
            AERIAL_DROP_START_TICK.remove(player.getUUID());
            ModAttributesHandler.updatePlayerAttributes(player);
            ModNetworking.syncToPlayer(player);
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new SyncEntitySmokePayload(player.getId(), false, 0L));
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                    new SyncEntityAuraPayload(player.getId(), 0L, 0.0f, 0));

            ServerLevel sl = player.serverLevel();
            sl.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.9f, 1.1f);
            sl.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 1.0, player.getZ(), 20, 0.5, 0.5, 0.5, 0.04);
            player.displayClientMessage(Component.translatable("tenseicraft.fury.ended"), true);
        }
    }

    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        if (!(player.getMainHandItem().getItem() instanceof SpiritualSwordItem)) return;

        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data != null && data.isDenseSoul() && data.isPrimordialFuryActive()) {
            // +40% de daño en golpes con la espada sellada durante Furia Primordial
            event.setAmount(event.getAmount() * 1.40f);
        }
    }

    @SubscribeEvent
    public static void onDamageDealt(LivingDamageEvent.Post event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        if (!(player.getMainHandItem().getItem() instanceof SpiritualSwordItem)) return;
        if (!SpiritualSwordItem.isValidCombatTarget(player, event.getEntity())) return;

        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || !data.isDenseSoul() || !data.isPrimordialFuryTrained()) return;

        ServerLevel sl = player.serverLevel();
        LivingEntity target = event.getEntity();

        if (data.isPrimordialFuryActive()) {
            // Chispas celestiales extra en cada golpe
            sl.sendParticles(ParticleTypes.END_ROD, target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(), 6, 0.3, 0.3, 0.3, 0.08);
            sl.sendParticles(ParticleTypes.CLOUD, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), 4, 0.25, 0.25, 0.25, 0.04);
            return;
        }

        // Cargar barra de Furia Primordial al golpear con la espada sellada (con pequeño cooldown anti-spam)
        long now = player.level().getGameTime();
        long lastChargeTick = LAST_CHARGE_HIT_TICK.getOrDefault(player.getUUID(), 0L);
        if (now - lastChargeTick < CHARGE_HIT_COOLDOWN_TICKS) return;
        LAST_CHARGE_HIT_TICK.put(player.getUUID(), now);

        float before = data.getPrimordialFuryCharge();
        if (before < 100.0f) {
            data.addPrimordialFuryCharge(CHARGE_PER_HIT * com.pablo.tenseicraft.skills.FactionEffects.furyChargeMultiplier(data));
            notifyIfReady(player, before, data.getPrimordialFuryCharge());
            ModNetworking.syncToPlayer(player);
        }
    }

    @SubscribeEvent
    public static void onEntityKilled(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        if (!(player.getMainHandItem().getItem() instanceof SpiritualSwordItem)) return;

        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || !data.isDenseSoul() || !data.isPrimordialFuryTrained() || data.isPrimordialFuryActive()) return;

        float before = data.getPrimordialFuryCharge();
        if (before < 100.0f) {
            data.addPrimordialFuryCharge(CHARGE_PER_KILL * com.pablo.tenseicraft.skills.FactionEffects.furyChargeMultiplier(data));
            notifyIfReady(player, before, data.getPrimordialFuryCharge());
            ModNetworking.syncToPlayer(player);
        }
    }

    private static void notifyIfReady(ServerPlayer player, float before, float after) {
        if (before < 100.0f && after >= 100.0f) {
            ServerLevel sl = player.serverLevel();
            sl.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.9f, 1.4f);
            sl.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, 1.3f);
            sl.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.1, player.getZ(), 20, 0.4, 0.5, 0.4, 0.08);
            player.displayClientMessage(Component.translatable("tenseicraft.fury.ready"), true);
        }
    }

    /**
     * Ejecuta uno de los 3 combos destructivos (100% impacto visual y daño en área, sin romper bloques).
     */
    public static void executeCombo(ServerPlayer player, int comboType) {
        if (player.isSpectator() || player.isDeadOrDying()) return;
        if (!(player.getMainHandItem().getItem() instanceof SpiritualSwordItem)) return;

        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || !data.isDenseSoul() || !data.isPrimordialFuryTrained() || !data.isPrimordialFuryActive()) return;

        long now = player.level().getGameTime();

        // Golpe normal potenciado (Onda Celestial): cooldown más corto e independiente
        if (comboType == PrimordialFuryComboPayload.COMBO_CELESTIAL_SLASH) {
            long lastSlash = LAST_SLASH_TICK.getOrDefault(player.getUUID(), 0L);
            if (now - lastSlash < SLASH_COOLDOWN_TICKS) return;
            LAST_SLASH_TICK.put(player.getUUID(), now);
            performCelestialSlash(player, data);
            return;
        }

        // Permitir encadenar Tajo Ascendente -> Caída Destructiva al instante en el aire
        boolean chainingAerialAfterAscending = (comboType == PrimordialFuryComboPayload.COMBO_AERIAL_DROP)
                && (now - LAST_ASCENDING_TICK.getOrDefault(player.getUUID(), -100L) <= 35L);

        long last = LAST_COMBO_TICK.getOrDefault(player.getUUID(), 0L);
        if (!chainingAerialAfterAscending && (now - last < COMBO_COOLDOWN_TICKS)) return;
        LAST_COMBO_TICK.put(player.getUUID(), now);

        switch (comboType) {
            case PrimordialFuryComboPayload.COMBO_SEISMIC_SLAM -> performSeismicSlam(player, data);
            case PrimordialFuryComboPayload.COMBO_AERIAL_DROP -> performAerialDropStart(player);
            case PrimordialFuryComboPayload.COMBO_PRIMAL_ROAR -> {
                if (com.pablo.tenseicraft.skills.FactionEffects.furyFinaleLevel(data) >= 1) performPrimalRoar(player, data);
            }
            case PrimordialFuryComboPayload.COMBO_ASCENDING_SLASH -> {
                LAST_ASCENDING_TICK.put(player.getUUID(), now);
                performAscendingSlash(player, data);
            }
        }
    }

    /**
     * GOLPE NORMAL POTENCIADO (Click Izq normal en Furia Primordial):
     * Desata un corte de presión celestial en media luna de 4.5m que atraviesa múltiples enemigos.
     */
    private static void performCelestialSlash(ServerPlayer player, PlayerRpgData data) {
        ServerLevel sl = player.serverLevel();
        Vec3 eye = player.getEyePosition().subtract(0.0, 0.25, 0.0);
        Vec3 look = player.getLookAngle().normalize();
        Vec3 right = look.cross(new Vec3(0.0, 1.0, 0.0));
        if (right.lengthSqr() < 1.0E-4) right = new Vec3(1.0, 0.0, 0.0);
        right = right.normalize();

        // Sonido afilado de corte de aire celestial
        sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.9f, 1.35f);
        sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.TRIDENT_RETURN, SoundSource.PLAYERS, 0.45f, 1.6f);

        // Tajo 3D dorado limpio de Onda Celestial (sin nube de partículas viejas que lo tapen)
        float slashRoll = (player.tickCount % 2 == 0) ? -24.0F : 24.0F;
        com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendSlash(
                sl, player.getX(), player.getY() + player.getBbHeight() * 0.65D, player.getZ(),
                player.getYRot(), player.getXRot() * 0.5F, slashRoll, 0xFFF2AA, 3.0F, 13);
        Vec3 sparkPos = eye.add(look.scale(2.4));
        sl.sendParticles(ParticleTypes.END_ROD, sparkPos.x, sparkPos.y, sparkPos.z, 5, 0.4, 0.2, 0.4, 0.04);

        // Daño en cono frontal (hasta 4.8 bloques de alcance)
        float dmg = computeComboDamage(player, data, 10.0f);
        Vec3 center = player.position().add(look.scale(2.6)).add(0.0, 1.0, 0.0);
        AABB area = new AABB(center.x - 3.0, center.y - 1.8, center.z - 3.0,
                center.x + 3.0, center.y + 2.0, center.z + 3.0);
        List<LivingEntity> targets = sl.getEntitiesOfClass(LivingEntity.class, area,
                e -> SpiritualSwordItem.isValidCombatTarget(player, e));
        for (LivingEntity target : targets) {
            Vec3 toTarget = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0).subtract(eye);
            if (toTarget.lengthSqr() <= 24.0 && toTarget.normalize().dot(look) > 0.25) {
                target.hurt(player.damageSources().playerAttack(player), dmg);
                com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendImpactCross(
                        sl, target.getX(), target.getY() + target.getBbHeight() * 0.55D, target.getZ(),
                        player.getYRot(), slashRoll, 0xFFF2AA, 1.7F, 10);
                Vec3 push = new Vec3(look.x, 0.0, look.z).normalize().scale(0.45).add(0.0, 0.18, 0.0);
                target.setDeltaMovement(target.getDeltaMovement().add(push));
                target.hurtMarked = true;
            }
        }
    }

    /**
     * COMBO 4 (Facción · Combo final): Rugido Primordial (agacharse + clic). Onda de 6 bloques alrededor;
     * con Combo final II, además aturde a los enemigos alcanzados.
     */
    private static void performPrimalRoar(ServerPlayer player, PlayerRpgData data) {
        ServerLevel sl = player.serverLevel();
        sl.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.RAVAGER_ROAR, SoundSource.PLAYERS, 1.2f, 0.8f);
        sl.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 0.6f, 0.7f);
        com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendShockwave(sl, player.getX(), player.getY() + 0.2D, player.getZ(), 0xFF7A3A, 7.0F, 22);
        sl.sendParticles(ParticleTypes.SONIC_BOOM, player.getX(), player.getY() + 1.2, player.getZ(), 1, 0, 0, 0, 0);
        boolean stun = com.pablo.tenseicraft.skills.FactionEffects.furyFinaleLevel(data) >= 2;
        float dmg = computeComboDamage(player, data, 18.0f);
        List<LivingEntity> targets = sl.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(6.0, 2.5, 6.0),
                e -> SpiritualSwordItem.isValidCombatTarget(player, e));
        for (LivingEntity target : targets) {
            target.hurt(player.damageSources().playerAttack(player), dmg);
            Vec3 away = target.position().subtract(player.position());
            Vec3 flat = new Vec3(away.x, 0.0, away.z);
            if (flat.lengthSqr() > 1.0E-4) target.setDeltaMovement(flat.normalize().scale(0.9).add(0.0, 0.35, 0.0));
            target.hurtMarked = true;
            if (stun) {
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 5, false, false, false));
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 50, 2, false, false, false));
                target.getPersistentData().putLong("RpgStaggerUntilTick", sl.getGameTime() + 50);
            }
        }
        player.swing(player.getUsedItemHand(), true);
        player.displayClientMessage(Component.translatable("tenseicraft.fury.combo.primal_roar"), true);
    }

    private static float computeComboDamage(ServerPlayer player, PlayerRpgData data, float base) {
        int fort = com.pablo.tenseicraft.data.AdaptiveDamage.offense(data, player, StatType.FORTITUDE);
        int spi = com.pablo.tenseicraft.data.AdaptiveDamage.offense(data, player, StatType.SPIRIT);
        return base + (fort * 0.65f) + (spi * 0.45f);
    }

    /**
     * COMBO 1: Golpe Sísmico (Click Izq -> Click Izq -> Click Der en el suelo).
     */
    private static void performSeismicSlam(ServerPlayer player, PlayerRpgData data) {
        ServerLevel sl = player.serverLevel();
        Vec3 look = player.getLookAngle();
        Vec3 flatLook = new Vec3(look.x, 0.0, look.z).normalize();
        Vec3 center = player.position().add(flatLook.scale(2.2));

        BlockPos groundPos = BlockPos.containing(center.x, player.getY() - 0.5, center.z);
        BlockState groundState = sl.getBlockState(groundPos);
        if (groundState.isAir()) groundState = Blocks.STONE.defaultBlockState();

        // Efectos destructivos visuales (bloques/polvo volando, ondas expansivas, sonido pesado)
        sl.playSound(null, center.x, center.y, center.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.1f, 0.85f);
        sl.playSound(null, center.x, center.y, center.z, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.7f, 0.65f);
        sl.playSound(null, center.x, center.y, center.z, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 0.45f, 1.25f);

        sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, groundState), center.x, center.y + 0.2, center.z, 28, 1.8, 0.3, 1.8, 0.20);
        com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendShockwave(sl, center.x, center.y + 0.15D, center.z, 0xFFF2AA, 6.2F, 20);

        float dmg = computeComboDamage(player, data, 16.0f);
        AABB area = new AABB(center.x - 5.5, center.y - 2.0, center.z - 5.5, center.x + 5.5, center.y + 3.5, center.z + 5.5);
        List<LivingEntity> targets = sl.getEntitiesOfClass(LivingEntity.class, area, e -> SpiritualSwordItem.isValidCombatTarget(player, e));
        for (LivingEntity target : targets) {
            target.hurt(player.damageSources().playerAttack(player), dmg);
            Vec3 away = target.position().subtract(center);
            Vec3 flat = new Vec3(away.x, 0.0, away.z);
            if (flat.lengthSqr() < 1.0E-4) flat = flatLook;
            target.setDeltaMovement(flat.normalize().scale(1.1).add(0.0, 0.6, 0.0));
            target.hurtMarked = true;
        }

        player.swing(player.getUsedItemHand(), true);
        player.displayClientMessage(Component.translatable("tenseicraft.fury.combo.seismic_slam"), true);
    }

    /**
     * COMBO 2 (Inicio): Caída Destructiva (Saltar / En el aire + Click Der).
     */
    private static void performAerialDropStart(ServerPlayer player) {
        ServerLevel sl = player.serverLevel();
        Vec3 look = player.getLookAngle().normalize();
        Vec3 dive = new Vec3(look.x * 1.1, -1.45, look.z * 1.1);
        player.setDeltaMovement(dive);
        player.hurtMarked = true;
        player.fallDistance = 0.0F;

        AERIAL_DROP_START_TICK.put(player.getUUID(), player.level().getGameTime());

        sl.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.TRIDENT_RIPTIDE_3.value(), SoundSource.PLAYERS, 1.0f, 0.9f);
        sl.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.5, player.getZ(), 20, 0.4, 0.4, 0.4, 0.12);
        player.swing(player.getUsedItemHand(), true);
    }

    /**
     * COMBO 2 (Impacto al aterrizar): Explosión meteórica visual sin romper bloques.
     */
    private static void triggerAerialDropImpact(ServerPlayer player, PlayerRpgData data) {
        ServerLevel sl = player.serverLevel();
        double cx = player.getX();
        double cy = player.getY();
        double cz = player.getZ();

        BlockPos groundPos = BlockPos.containing(cx, cy - 0.5, cz);
        BlockState groundState = sl.getBlockState(groundPos);
        if (groundState.isAir()) groundState = Blocks.STONE.defaultBlockState();

        sl.playSound(null, cx, cy, cz, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.35f, 0.75f);
        sl.playSound(null, cx, cy, cz, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.65f, 1.2f);
        sl.playSound(null, cx, cy, cz, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 0.55f, 1.15f);

        sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, groundState), cx, cy + 0.25, cz, 36, 2.2, 0.5, 2.2, 0.25);
        com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendShockwave(sl, cx, cy + 0.15D, cz, 0xFFF2AA, 7.6F, 24);
        com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendPillar(sl, cx, cy + 0.05D, cz, 0xFFE680, 2.2F, 26);

        float dmg = computeComboDamage(player, data, 22.0f);
        AABB area = new AABB(cx - 6.5, cy - 2.0, cz - 6.5, cx + 6.5, cy + 4.0, cz + 6.5);
        List<LivingEntity> targets = sl.getEntitiesOfClass(LivingEntity.class, area, e -> SpiritualSwordItem.isValidCombatTarget(player, e));
        for (LivingEntity target : targets) {
            target.hurt(player.damageSources().playerAttack(player), dmg);
            Vec3 away = target.position().subtract(cx, cy, cz);
            Vec3 flat = new Vec3(away.x, 0.0, away.z);
            if (flat.lengthSqr() < 1.0E-4) flat = new Vec3(1.0, 0.0, 0.0);
            target.setDeltaMovement(flat.normalize().scale(1.35).add(0.0, 0.78, 0.0));
            target.hurtMarked = true;
        }

        player.displayClientMessage(Component.translatable("tenseicraft.fury.combo.aerial_drop"), true);
    }

    /**
     * COMBO 3: Tajo Ascendente (Shift + Click Der).
     */
    private static void performAscendingSlash(ServerPlayer player, PlayerRpgData data) {
        ServerLevel sl = player.serverLevel();
        Vec3 look = player.getLookAngle();
        Vec3 flatLook = new Vec3(look.x, 0.0, look.z).normalize();
        Vec3 strikeCenter = player.position().add(flatLook.scale(2.3)).add(0.0, 1.0, 0.0);

        sl.playSound(null, strikeCenter.x, strikeCenter.y, strikeCenter.z, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.2f, 0.85f);
        sl.playSound(null, strikeCenter.x, strikeCenter.y, strikeCenter.z, SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 1.0f, 1.25f);

        // Tajo ascendente 3D limpio + impulso direccional
        sl.sendParticles(ParticleTypes.END_ROD, strikeCenter.x, strikeCenter.y + 0.6, strikeCenter.z, 8, 0.35, 0.5, 0.35, 0.05);
        com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendSlash(
                sl, player.getX(), player.getY() + 1.1D, player.getZ(),
                player.getYRot(), -35.0F, 75.0F, 0xFFF2AA, 2.8F, 13);
        com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendDashBurst(
                sl, player.getX(), player.getY() + 0.9D, player.getZ(),
                player.getYRot(), -45.0F, 0xFFF2AA, 1.45F, 12);

        float dmg = computeComboDamage(player, data, 14.0f);
        AABB area = new AABB(strikeCenter.x - 3.5, player.getY() - 1.0, strikeCenter.z - 3.5,
                strikeCenter.x + 3.5, player.getY() + 4.5, strikeCenter.z + 3.5);
        List<LivingEntity> targets = sl.getEntitiesOfClass(LivingEntity.class, area, e -> SpiritualSwordItem.isValidCombatTarget(player, e));
        for (LivingEntity target : targets) {
            target.hurt(player.damageSources().playerAttack(player), dmg);
            target.setDeltaMovement(flatLook.scale(0.35).add(0.0, 0.98, 0.0));
            target.hurtMarked = true;
        }

        // Impulsar al jugador hacia arriba para encadenar con Caída Destructiva
        player.setDeltaMovement(flatLook.scale(0.35).add(0.0, 0.78, 0.0));
        player.hurtMarked = true;
        player.fallDistance = 0.0F;
        player.swing(player.getUsedItemHand(), true);
        player.displayClientMessage(Component.translatable("tenseicraft.fury.combo.ascending_slash"), true);
    }

    private static <T extends ParticleOptions> void spawnShockwaveRing(
            ServerLevel sl, double cx, double cy, double cz, double radius, int points, T particle) {
        for (int i = 0; i < points; i++) {
            double ang = (Math.PI * 2.0 * i) / points;
            double x = cx + Math.cos(ang) * radius;
            double z = cz + Math.sin(ang) * radius;
            sl.sendParticles(particle, x, cy, z, 1, 0.08, 0.05, 0.08, 0.04);
        }
    }
}
