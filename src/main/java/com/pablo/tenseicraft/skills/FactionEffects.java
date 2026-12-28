package com.pablo.tenseicraft.skills;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.magic.spiritual.SpiritualSpells;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.party.PartyManager;
import io.redspace.ironsspellbooks.api.events.SpellCooldownAddedEvent;
import io.redspace.ironsspellbooks.api.events.SpellDamageEvent;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import javax.annotation.Nullable;

/**
 * Valores de los nodos de la pestaña Facción y los efectos que no viven dentro de la propia técnica.
 * Sin puntos invertidos, cada técnica funciona exactamente como antes.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class FactionEffects {

    private FactionEffects() {}

    private static int lv(@Nullable PlayerRpgData d, SkillNode node) {
        return d == null ? 0 : SkillTree.level(d, node);
    }

    // ================================================================== Resonancia Espiritual

    private static final int[] RES_DURATION_S = {30, 35, 42, 50};
    private static final int[] RES_COOLDOWN_S = {200, 180, 160, 140};
    private static final int[] RES_ECHO_S = {0, 10, 20};

    public static int resonanceDurationTicks(@Nullable PlayerRpgData d) {
        return RES_DURATION_S[lv(d, SkillNode.RES_DURATION)] * 20;
    }

    /** Eco: al terminar la Resonancia conservas +25% de stats durante 10 s (II: 20 s). */
    public static int resonanceEchoTicks(@Nullable PlayerRpgData d) {
        return RES_ECHO_S[lv(d, SkillNode.RES_ECHO)] * 20;
    }

    // ================================================================== Mana Zone

    public static float manaZoneExtraRadius(@Nullable PlayerRpgData d) {
        return 2.0F * lv(d, SkillNode.MZ_EXPANSION);
    }

    /** Poder mágico extra dentro de la zona: +50% de base, +60/70/80% con Potencia. */
    public static double manaZonePower(@Nullable PlayerRpgData d) {
        int l = lv(d, SkillNode.MZ_POWER);
        return l == 0 ? 0.50 : 0.50 + 0.10 * l;
    }

    // ================================================================== Forma Negra

    private static final int[] BF_DURATION_S = {10, 40, 70, 110};
    private static final double[] BF_POWER = {1.45, 1.55, 1.65, 1.75};

    public static int blackFormDurationTicks(@Nullable PlayerRpgData d) {
        return BF_DURATION_S[lv(d, SkillNode.BF_DURATION)] * 20;
    }

    /** Multiplicador de la Forma Negra (×2 de base). */
    public static double blackFormMultiplier(@Nullable PlayerRpgData d) {
        return BF_POWER[lv(d, SkillNode.BF_POWER)];
    }

    /** Silencio de los tajos: +1 s (II: +2 s y alcanza a los enemigos cercanos). */
    public static int silenceBonusTicks(@Nullable PlayerRpgData d) {
        return 20 * lv(d, SkillNode.BF_SILENCE);
    }

    public static boolean silenceSpreads(@Nullable PlayerRpgData d) {
        return lv(d, SkillNode.BF_SILENCE) >= 2;
    }

    // ================================================================== Furia Primordial

    private static final int[] PF_DURATION_S = {0, 27, 32, 38};

    public static float furyChargeMultiplier(@Nullable PlayerRpgData d) {
        return 1.0F + 0.25F * lv(d, SkillNode.PF_CHARGE);
    }

    /** Descarga por tick: la base dura ~22,7 s; Duración la estira a 27/32/38 s. */
    public static float furyDrainPerTick(@Nullable PlayerRpgData d, float baseDrain) {
        int l = lv(d, SkillNode.PF_DURATION);
        return l == 0 ? baseDrain : 100.0F / (PF_DURATION_S[l] * 20.0F);
    }

    /** Combo final: I desbloquea el Rugido Primordial (agacharse + clic); II además aturde. */
    public static int furyFinaleLevel(@Nullable PlayerRpgData d) {
        return lv(d, SkillNode.PF_FINALE);
    }

    // ================================================================== eventos

    /** Enfriamiento de la Resonancia: 200 s de base, 180/160/140 s con el nodo (respeta la reducción de Iron's). */
    @SubscribeEvent
    public static void onCooldown(SpellCooldownAddedEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        if (!event.getSpell().getSpellId().equals(SpiritualSpells.SPIRITUAL_RESONANCE.get().getSpellId())) return;
        int l = lv(p.getData(ModAttachments.PLAYER_RPG_DATA), SkillNode.RES_COOLDOWN);
        if (l == 0) return;
        event.setEffectiveCooldown(Math.round(event.getEffectiveCooldown() * RES_COOLDOWN_S[l] / (float) RES_COOLDOWN_S[0]));
    }

    /** Dominio II: los enemigos dentro de tu Mana Zone reciben +10% de daño mágico. */
    @SubscribeEvent
    public static void onSpellDamage(SpellDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel sl)) return;
        long t = sl.getGameTime();
        for (ServerPlayer owner : sl.players()) {
            PlayerRpgData d = owner.getData(ModAttachments.PLAYER_RPG_DATA);
            if (d == null || !d.isManaZoneActive(t) || lv(d, SkillNode.MZ_DOMINION) < 2) continue;
            if (victim == owner || PartyManager.isAllied(owner, victim)) continue;
            float r = d.getManaZoneRadius();
            if (owner.distanceToSqr(victim) <= r * r) {
                event.setAmount(event.getAmount() * 1.10F);
                return;
            }
        }
    }

    /** Dominio I: tus aliados dentro de la Mana Zone regeneran maná (3 por segundo). */
    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer owner) || owner.tickCount % 20 != 0) return;
        PlayerRpgData d = owner.getData(ModAttachments.PLAYER_RPG_DATA);
        if (d == null || lv(d, SkillNode.MZ_DOMINION) < 1 || !d.isManaZoneActive(owner.level().getGameTime())) return;
        float r = d.getManaZoneRadius();
        for (LivingEntity ally : PartyManager.getAllies(owner, r)) {
            if (ally == owner || !(ally instanceof Player ap) || !(ap instanceof ServerPlayer sp)) continue;
            PlayerRpgData ad = sp.getData(ModAttachments.PLAYER_RPG_DATA);
            if (ad == null) continue;
            ad.regenerateMana(sp, 3.0F);
            ModNetworking.syncMana(sp);
            owner.serverLevel().sendParticles(ParticleTypes.ENCHANT, sp.getX(), sp.getY() + 1.2, sp.getZ(), 3, 0.3, 0.4, 0.3, 0.2);
        }
    }
}
