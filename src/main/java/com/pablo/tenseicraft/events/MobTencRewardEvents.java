package com.pablo.tenseicraft.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.economy.TencEconomyHelper;
import com.pablo.tenseicraft.entities.AdventurerNpcEntity;
import com.pablo.tenseicraft.entities.RogueMageEntity;
import com.pablo.tenseicraft.entities.TrueHeroLeoEntity;
import com.pablo.tenseicraft.items.WantedPosterItem;
import com.pablo.tenseicraft.mobs.BossScalingHandler;
import com.pablo.tenseicraft.mobs.IrregularMobHandler;
import com.pablo.tenseicraft.mobs.RareMobHandler;
import com.pablo.tenseicraft.party.PartyManager;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Tencs directos a la bolsa por derrotar Jefes y monstruos Raros o Irregulares, repartidos entre el grupo. */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class MobTencRewardEvents {

    private MobTencRewardEvents() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        reward(event.getEntity(), event.getSource());
    }

    /** Público para los jefes que no mueren de forma normal (Kaelen se vuelve NPC sin lanzar LivingDeathEvent). */
    public static void reward(LivingEntity victim, DamageSource source) {
        if (victim.level().isClientSide()) return;
        BossBestiaryEvents.recordDefeat(victim, source);

        long amount;
        String key;
        if (victim instanceof TrueHeroLeoEntity) {
            return; // Ya suelta 100 Tencs Reales
        } else if (victim instanceof RogueMageEntity || BossScalingHandler.isNamedBoss(victim)) {
            amount = bossTencs(ThreatLevel.determineThreatLevel(victim));
            key = "tenseicraft.tenc_reward.boss";
        } else if (RareMobHandler.isRare(victim)) {
            amount = rareTencs(ThreatLevel.determineThreatLevel(victim));
            key = "tenseicraft.tenc_reward.rare";
        } else if (IrregularMobHandler.isIrregular(victim)) {
            amount = Math.round(rareTencs(ThreatLevel.determineThreatLevel(victim)) * 0.6D);
            key = "tenseicraft.tenc_reward.irregular";
        } else {
            return;
        }

        ServerPlayer killer = responsiblePlayer(victim, source);
        if (killer == null) return;

        List<ServerPlayer> members = PartyManager.getOnlinePartyMembers(killer);
        int share = CombatEvents.getPartyXpShare((int) amount, members.size());
        for (ServerPlayer member : members) {
            TencEconomyHelper.deposit(member, share);
            member.sendSystemMessage(Component.translatable(key, WantedPosterItem.formatTencs(share), victim.getDisplayName()));
        }
    }

    @Nullable
    public static ServerPlayer responsiblePlayer(LivingEntity victim, DamageSource source) {
        Entity killer = source.getEntity();
        if (killer instanceof ServerPlayer player) return player;
        Player credited = null;
        if (killer instanceof AdventurerNpcEntity adventurer && adventurer.isHired()) {
            credited = adventurer.getHiringPlayer();
        } else if (victim.getLastHurtByMob() instanceof Player player) {
            credited = player;
        }
        return credited instanceof ServerPlayer player ? player : null;
    }

    private static long bossTencs(ThreatLevel threat) {
        return switch (threat) {
            case F, E -> 40L;
            case D -> 80L;
            case C -> 130L;
            case B -> 220L;
            case A -> 350L;
            case HAZARD -> 500L;
            case CALAMITY -> 750L;
            case DISASTER -> 1000L;
            case GRAND_DISASTER -> 1400L;
            case CATASTROPHE -> 2000L;
            case GENESIS -> 3000L;
        };
    }

    private static long rareTencs(ThreatLevel threat) {
        return switch (threat) {
            case F, E -> 12L;
            case D -> 20L;
            case C -> 35L;
            case B -> 60L;
            case A -> 100L;
            case HAZARD -> 160L;
            default -> 240L;
        };
    }
}
