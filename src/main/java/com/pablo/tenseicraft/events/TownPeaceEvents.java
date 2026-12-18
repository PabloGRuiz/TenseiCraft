package com.pablo.tenseicraft.events;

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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * Paz entre los habitantes de la ciudad: segadores, magos de la corte, aventureros y NPCs de servicio
 * ya no se hieren entre sí con hechizos de área ni se enzarzan en represalias en cadena, y sus ataques
 * de área tampoco alcanzan a jugadores que no son su objetivo.
 *
 * Excepción: si la víctima está atacando a un jugador (examinador de rango, rival divino, guardia que
 * persigue a un Enemigo Público...), sí puede ser atacada, para que los compañeros contratados ayuden.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class TownPeaceEvents {

    private TownPeaceEvents() {}

    public static boolean isTownFolk(Entity e) {
        return e instanceof SpiritualReaperEntity
                || e instanceof CourtMageEntity
                || e instanceof MiraiCaptainNpcEntity
                || e instanceof AdventurerNpcEntity
                || e instanceof TownswomanNpcEntity
                || e instanceof GuildMasterNpcEntity
                || e instanceof AliceNpcEntity
                || e instanceof MeguNpcEntity
                || e instanceof ElderWizardNpcEntity
                || e instanceof RedfoxEntity
                || e instanceof WorldTravelerNpcEntity
                || e instanceof WindMasterNpcEntity
                || e instanceof ReimuNpcEntity
                || e instanceof AbstractVillager
                || e instanceof IronGolem;
    }

    /** ¿Está este NPC atacando activamente a un jugador? (entonces es un oponente legítimo) */
    private static boolean isHostileToPlayers(Entity e) {
        return e instanceof Mob mob && mob.getTarget() instanceof Player;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;
        Entity attacker = event.getSource().getEntity();
        if (attacker == null || attacker == victim || !isTownFolk(attacker)) return;

        if (victim instanceof Player) {
            // Fuego amigo: solo hiere a un jugador el NPC que lo tiene como objetivo
            if (!(attacker instanceof Mob mob) || mob.getTarget() != victim) {
                event.setCanceled(true);
            }
            return;
        }
        if (isTownFolk(victim) && !isHostileToPlayers(victim)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        LivingEntity self = event.getEntity();
        if (self.level().isClientSide() || !isTownFolk(self)) return;
        LivingEntity next = event.getNewAboutToBeSetTarget();
        if (next == null || next == self) return;
        if (isTownFolk(next) && !isHostileToPlayers(next)) {
            event.setCanceled(true);
        }
    }
}
