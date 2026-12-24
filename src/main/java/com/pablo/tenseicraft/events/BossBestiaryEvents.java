package com.pablo.tenseicraft.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.BossBestiary;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.economy.TencEconomyHelper;
import com.pablo.tenseicraft.items.WantedPosterItem;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.party.PartyManager;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Registra en el Bestiario cada jefe vencido y paga el bono de primera victoria. Lo llama
 * {@link MobTencRewardEvents#reward}, que cubre tanto LivingDeathEvent como los jefes que no mueren de forma normal.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class BossBestiaryEvents {

    /** Los aliados a esta distancia del jefe también cuentan como participantes. */
    private static final double CREDIT_RANGE = 96.0D;
    /** Sin un responsable claro (fuego, caída...), cuenta cualquier jugador a esta distancia. */
    private static final double FALLBACK_RANGE = 48.0D;

    private BossBestiaryEvents() {}

    public static void recordDefeat(LivingEntity victim, DamageSource source) {
        if (!(victim.level() instanceof ServerLevel level)) return;
        BossBestiary entry = BossBestiary.of(victim);
        if (entry == null) return;

        for (ServerPlayer player : participants(level, victim, source)) {
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data == null || !data.markBossDefeated(entry.getId())) continue;

            long bonus = entry.getFirstDefeatTencs();
            TencEconomyHelper.deposit(player, bonus);
            player.sendSystemMessage(Component.translatable("tenseicraft.bestiary.first_defeat",
                    entry.getName(), WantedPosterItem.formatTencs(bonus)));
            player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.8F, 1.2F);
            ModNetworking.syncToPlayer(player);
        }
    }

    private static Set<ServerPlayer> participants(ServerLevel level, LivingEntity victim, DamageSource source) {
        Set<ServerPlayer> result = new LinkedHashSet<>();
        ServerPlayer killer = MobTencRewardEvents.responsiblePlayer(victim, source);
        if (killer != null) {
            result.add(killer);
            for (ServerPlayer member : PartyManager.getOnlinePartyMembers(killer)) {
                if (member.level() == level && member.distanceToSqr(victim) <= CREDIT_RANGE * CREDIT_RANGE) {
                    result.add(member);
                }
            }
            return result;
        }
        for (ServerPlayer player : level.players()) {
            if (!player.isSpectator() && player.distanceToSqr(victim) <= FALLBACK_RANGE * FALLBACK_RANGE) {
                result.add(player);
            }
        }
        return result;
    }

    /**
     * Partidas anteriores al Bestiario: marca sin bono los jefes que ya constaban como vencidos,
     * sobre todo las pruebas de Alice y Redfox, que no se pueden repetir.
     */
    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null) return;

        boolean changed = false;
        if (data.isAliceCombatTrialCompleted()) changed |= data.markBossDefeated(BossBestiary.ALICE.getId());
        if (data.isRedfoxCombatTrialCompleted()) changed |= data.markBossDefeated(BossBestiary.REDFOX.getId());
        if (player.getPersistentData().getBoolean("DefeatedReimuBoss")) {
            changed |= data.markBossDefeated(BossBestiary.REIMU.getId());
        }
        if (player.getPersistentData().getBoolean(UndeadAdventurerSpawnEvents.DEFEATED_BOSS_KEY)) {
            changed |= data.markBossDefeated(BossBestiary.UNDEAD_ADVENTURER.getId());
        }
        if (changed) {
            ModNetworking.syncToPlayer(player);
        }
    }
}
