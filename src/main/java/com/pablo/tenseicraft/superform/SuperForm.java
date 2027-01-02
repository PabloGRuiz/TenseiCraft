package com.pablo.tenseicraft.superform;

import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.divine.DivinePowers;
import com.pablo.tenseicraft.events.ModAttributesHandler;
import com.pablo.tenseicraft.events.PrimordialFuryEvents;
import com.pablo.tenseicraft.magic.AntiMagic;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import com.pablo.tenseicraft.network.SyncHaloPayload;
import com.pablo.tenseicraft.network.SyncSuperEnergyPayload;
import com.pablo.tenseicraft.skills.SkillTree;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Forma Super (Cap. 3): la iluminación humana alcanzada con ayuda del dios patrón. Mientras dura, Fortaleza, Destreza,
 * Espíritu y Daño valen ×5 (la Suerte no cambia), el jugador cuenta como rango Hazard (el "rango S", que no existe en los
 * papeles del Gremio) y dispone de dos técnicas sagradas.
 * <p>
 * No se acumula con ninguna otra mejora: al activarse apaga Resonancia, Furia, Forma Negra, Zona de Maná y Forma de
 * Avatar, y ninguna puede encenderse hasta que termine. Gasta una energía propia que solo se carga peleando.
 */
public final class SuperForm {

    public static final int STAT_MULTIPLIER = 5;
    /** La Destreza que mueve velocidad, esquive, salto y crítico solo sube esto. */
    public static final double MOBILITY_MULTIPLIER = 1.3D;
    public static final double ATTACK_SPEED_MULTIPLIER = 1.4D;

    public static final float MAX_ENERGY = 100.0F;
    public static final float MIN_ENERGY_TO_ACTIVATE = 25.0F;
    /** Barra llena = 60 segundos. */
    public static final float DRAIN_PER_TICK = MAX_ENERGY / (60.0F * 20.0F);
    private static final int EXHAUSTION_TICKS = 10 * 20;

    public static final int GOLD = 0xFFD24A;

    private SuperForm() {}

    public static boolean isActive(Player player) {
        PlayerRpgData data = player == null ? null : player.getData(ModAttachments.PLAYER_RPG_DATA);
        return data != null && data.isSuperFormActive();
    }

    /** Índice de rango para la brecha PvE: el del jugador, o Hazard mientras dura la forma. */
    public static int effectiveRankIndex(PlayerRpgData data) {
        int rank = data.getRank().getIndex();
        return data.isSuperFormActive() ? Math.max(rank, ThreatLevel.HAZARD.ordinal()) : rank;
    }

    /** Avisa y devuelve true si otra transformación no puede encenderse porque la Forma Super está activa. */
    public static boolean blocksOtherForms(Player player) {
        if (!isActive(player)) return false;
        player.displayClientMessage(Component.translatable("tenseicraft.super.blocks_others")
                .withStyle(ChatFormatting.GOLD), true);
        return true;
    }

    /** Concede la forma para siempre. Devuelve true si es nueva para este jugador. */
    public static boolean unlock(ServerPlayer player) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data.isSuperFormUnlocked()) return false;
        data.setSuperFormUnlocked(true);
        ModNetworking.syncToPlayer(player);
        return true;
    }

    /** Tecla de la forma: la enciende o la apaga (guardando la energía que quede). */
    public static void toggle(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator()) return;
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (!data.isSuperFormUnlocked()) return;
        if (data.isSuperFormActive()) {
            deactivate(player, false);
            return;
        }
        if (data.getSuperEnergy() < MIN_ENERGY_TO_ACTIVATE) {
            player.displayClientMessage(Component.translatable("tenseicraft.super.low_energy",
                    Math.round(data.getSuperEnergy()), Math.round(MIN_ENERGY_TO_ACTIVATE))
                    .withStyle(ChatFormatting.GRAY), true);
            player.playNotifySound(SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.6F, 1.3F);
            return;
        }
        activate(player);
    }

    public static void activate(ServerPlayer player) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data.isSuperFormActive()) return;
        float ratio = healthRatio(player);

        endOtherForms(player, data);
        data.setSuperFormActive(true);
        refresh(player, ratio);

        ServerLevel level = player.serverLevel();
        double x = player.getX(), y = player.getY(), z = player.getZ();
        sendHalo(player, 40);
        SpawnVfx3dPayload.sendPillar(level, x, y + 0.05D, z, GOLD, 2.4F, 40);
        SpawnVfx3dPayload.sendShockwave(level, x, y + 0.15D, z, GOLD, 7.0F, 24);
        level.sendParticles(ParticleTypes.END_ROD, x, y + 1.0D, z, 40, 0.6D, 0.9D, 0.6D, 0.15D);
        level.playSound(null, x, y, z, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.2F, 1.3F);
        level.playSound(null, x, y, z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.5F, 1.6F);
        player.displayClientMessage(Component.translatable("tenseicraft.super.on")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), true);
    }

    public static void deactivate(ServerPlayer player, boolean exhausted) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (!data.isSuperFormActive()) return;
        float ratio = healthRatio(player);
        data.setSuperFormActive(false);
        refresh(player, ratio);
        sendHalo(player, 0);

        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.BEACON_DEACTIVATE,
                SoundSource.PLAYERS, 0.9F, 1.2F);
        if (exhausted) {
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, EXHAUSTION_TICKS, 0, false, false, true));
            player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, EXHAUSTION_TICKS, 0, false, false, true));
        }
        player.displayClientMessage(Component.translatable(exhausted
                ? "tenseicraft.super.exhausted" : "tenseicraft.super.off").withStyle(ChatFormatting.GRAY), true);
    }

    /** Recalcula atributos manteniendo el porcentaje de vida, y actualiza datos y rueda del cliente. */
    private static void refresh(ServerPlayer player, float healthRatio) {
        ModAttributesHandler.updatePlayerAttributes(player);
        if (player.isAlive()) {
            player.setHealth(Math.max(1.0F, Math.min(1.0F, healthRatio) * player.getMaxHealth()));
        }
        ModNetworking.syncToPlayer(player);
        ModNetworking.syncMana(player);
        SkillTree.refreshSpellWheel(player);
    }

    private static float healthRatio(ServerPlayer player) {
        return player.getMaxHealth() <= 0.0F ? 1.0F : player.getHealth() / player.getMaxHealth();
    }

    private static void endOtherForms(ServerPlayer player, PlayerRpgData data) {
        data.activateSpiritualResonance(0L, 0, 0);
        data.clearManaZone();
        PrimordialFuryEvents.endFury(player, data);
        if (AntiMagic.isInBlackForm(player)) AntiMagic.endBlackForm(player);
        DivinePowers.endAvatarForm(player);
    }

    public static void addEnergy(ServerPlayer player, float amount) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (!data.isSuperFormUnlocked() || data.isSuperFormActive() || data.getSuperEnergy() >= MAX_ENERGY) return;
        data.setSuperEnergy(data.getSuperEnergy() + amount);
        syncEnergy(player, data);
    }

    public static void syncEnergy(ServerPlayer player, PlayerRpgData data) {
        PacketDistributor.sendToPlayer(player, new SyncSuperEnergyPayload(data.getSuperEnergy()));
    }

    /** Halo y aura dorados sobre una entidad (jugador en Forma Super o Humano Iluminado). 0 ticks = apagar. */
    public static void sendHalo(LivingEntity entity, int ticks) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity, new SyncHaloPayload(entity.getId(), ticks));
    }
}
