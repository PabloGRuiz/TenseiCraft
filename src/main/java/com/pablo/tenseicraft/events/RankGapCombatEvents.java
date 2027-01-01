package com.pablo.tenseicraft.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.superform.SuperForm;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Escalado de daño PvE por diferencia de Rango (nunca aplica en PvP entre jugadores):
 * - Si el enemigo supera al jugador por 1 rango: pega ×1.5 y recibe ÷1.5 de daño.
 * - Si supera por 2 rangos: pega ×2.0 y recibe ÷2.0 de daño.
 * - Si supera por 3+ rangos:
 *     * Si el jugador es menor a Rango A: 0 de daño al enemigo (inmune) y el enemigo pega ×(1 + 0.5*diff).
 *     * Si el jugador es Rango A: ya no existe el bloqueo de 0 daño; solo suma +50% por cada rango extra.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class RankGapCombatEvents {

    private static final Map<UUID, Long> LAST_IMMUNE_WARN = new HashMap<>();

    private RankGapCombatEvents() {}

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onLivingDamagePre(LivingDamageEvent.Pre event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;

        Entity attacker = event.getSource().getEntity();
        if (!(attacker instanceof LivingEntity livingAttacker)) return;

        // Nunca aplica entre jugadores (PvP limpio)
        if (victim instanceof Player && livingAttacker instanceof Player) {
            return;
        }

        // Caso 1: Jugador ataca a una criatura/enemigo
        if (livingAttacker instanceof ServerPlayer player && !(victim instanceof Player)) {
            PlayerRpgData rpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (rpg == null) return;

            int playerRank = SuperForm.effectiveRankIndex(rpg); // 0=F .. 5=A, 6 en Forma Super
            int enemyRank = ThreatLevel.determineThreatLevel(victim).ordinal(); // 0=F .. 9=Génesis
            int diff = enemyRank - playerRank;
            if (diff <= 0) return;

            if (diff >= 3 && playerRank < AdventurerRank.A.getIndex()) {
                event.setNewDamage(0.0F);
                long now = player.serverLevel().getGameTime();
                Long last = LAST_IMMUNE_WARN.get(player.getUUID());
                if (last == null || now - last >= 40L) {
                    LAST_IMMUNE_WARN.put(player.getUUID(), now);
                    player.serverLevel().playSound(null, victim.blockPosition(),
                            SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.75F, 1.35F);
                    player.displayClientMessage(
                            Component.translatable("tenseicraft.combat.rank_gap_immune",
                                    ThreatLevel.determineThreatLevel(victim).getShortBadge())
                                    .withStyle(ChatFormatting.RED),
                            true);
                }
                return;
            }

            float divisor = 1.0F + 0.5F * diff; // diff 1 -> 1.5, diff 2 -> 2.0, diff 3 (en A) -> 2.5...
            event.setNewDamage(event.getNewDamage() / divisor);
            return;
        }

        // Caso 2: Criatura/enemigo ataca a un jugador
        if (victim instanceof ServerPlayer player && !(livingAttacker instanceof Player)) {
            PlayerRpgData rpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (rpg == null) return;

            int playerRank = SuperForm.effectiveRankIndex(rpg);
            int enemyRank = ThreatLevel.determineThreatLevel(livingAttacker).ordinal();
            int diff = enemyRank - playerRank;
            if (diff <= 0) return;

            float mult = 1.0F + 0.5F * diff; // diff 1 -> 1.5x, diff 2 -> 2.0x, diff 3 -> 2.5x...
            event.setNewDamage(event.getNewDamage() * mult);
        }
    }
}
