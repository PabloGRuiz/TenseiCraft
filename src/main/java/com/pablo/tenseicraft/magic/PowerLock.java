package com.pablo.tenseicraft.magic;

import com.pablo.tenseicraft.data.CourtMagePath;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.SoulDensity;
import com.pablo.tenseicraft.data.StatType;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;

/**
 * Alma Irregular con poco Espíritu: su densidad ahoga cualquier poder que intente canalizar.
 * Solo le responden la Antimagia (que anula, no canaliza) y la Furia Primordial (que nace del alma densa).
 * El umbral es el mismo que decide el camino Antimagia de la Corte.
 */
public final class PowerLock {

    private PowerLock() {}

    public static boolean isLocked(Player player) {
        if (player == null || player.isCreative()) return false;
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || data.getSoulDensity() != SoulDensity.IRREGULAR) return false;
        return data.getTotalStatPoints(player, StatType.SPIRIT) < CourtMagePath.ANTIMAGIC_SPIRIT_THRESHOLD;
    }

    public static void deny(Player player) {
        player.displayClientMessage(Component.translatable("tenseicraft.power.irregular_locked",
                CourtMagePath.ANTIMAGIC_SPIRIT_THRESHOLD).withStyle(ChatFormatting.DARK_RED), true);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.6F, 0.7F);
    }
}
