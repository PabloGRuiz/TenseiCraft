package com.pablo.tenseicraft.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.entities.GrimoireEntity;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.init.ModParticles;
import com.pablo.tenseicraft.magic.AntiMagic;
import com.pablo.tenseicraft.magic.GrimoireAffinity;
import com.pablo.tenseicraft.magic.GrimoireElementHelper;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.network.SummonGrimoirePayload;
import io.redspace.ironsspellbooks.api.events.SpellOnCastEvent;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import io.redspace.ironsspellbooks.api.spells.ISpellContainer;
import io.redspace.ironsspellbooks.api.util.Utils;
import io.redspace.ironsspellbooks.item.SpellBook;
import io.redspace.ironsspellbooks.damage.SpellDamageSource;
import io.redspace.ironsspellbooks.network.EquipmentChangedPacket;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/**
 * Sincroniza el ciclo de vida del Grimorio Personal flotante y expulsa cualquier grimorio común
 * de Iron's Spells o del Segador de las ranuras activas de Curios (incluso en mundos previos).
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public class GrimoireEvents {

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.level().isClientSide() || player.tickCount % 20 != 0) return;

        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null) return;

        // Afinidad del Grimorio: migración de jugadores previos + hitos pendientes (hechizos, Mana Zone, High Mana Zone, Ultimate)
        if (data.hasPersonalGrimoire()) {
            // Corte y grimorios especiales: hitos pendientes (pista elemental, Mana Zone, páginas de Tomper / Rana)
            GrimoireAffinity.processMilestones(player, data);
            GrimoireAffinity.tickCombat(player, data);
        }

        // Grimorio especial (Tomper / Rana): migrar el camino a los datos sincronizados
        com.pablo.tenseicraft.magic.SpecialGrimoireHelper.getChosenPath(player);

        // Limpiar cualquier grimorio personal suelto en inventario/mano (no es un objeto común)
        SummonGrimoirePayload.removeStrayGrimoires(player);

        ItemStack equippedBook = Utils.getPlayerSpellbookStack(player);
        if (equippedBook == null) {
            equippedBook = ItemStack.EMPTY;
        }
        // Bloquear/expulsar grimorios comunes o el antiguo Grimorio del Segador ya equipados
        if (!equippedBook.isEmpty() && !GrimoireElementHelper.isPersonalGrimoireStack(equippedBook) && equippedBook.getItem() instanceof SpellBook) {
            ItemStack ejected = equippedBook.copy();
            Utils.setPlayerSpellbookStack(player, ItemStack.EMPTY);
            if (!player.getInventory().add(ejected)) {
                player.drop(ejected, false);
            }
            PacketDistributor.sendToPlayer(player, new EquipmentChangedPacket());
            player.displayClientMessage(Component.translatable("tenseicraft.grimoire.common_sealed"), true);
            equippedBook = ItemStack.EMPTY;
        }

        // Camino Antimagia: sus espadas (una a la vez) existen solo mientras el Grimorio está invocado
        if (data.isAntiMagicMage()) {
            if (data.hasCourtGrimoire() && data.isGrimoireSummoned()) {
                AntiMagic.ensureBlade(player);
            } else {
                AntiMagic.removeSwords(player);
            }
        } else if (!player.isCreative()) {
            AntiMagic.removeSwords(player); // nadie más puede quedarse con una espada del grimorio
        }

        if (!data.hasPersonalGrimoire() || !data.isGrimoireSummoned()) {
            if (GrimoireElementHelper.isPersonalGrimoireStack(equippedBook)) {
                if (data.isGrimoireSummoned()) {
                    data.setGrimoireSummoned(false);
                }
                Utils.setPlayerSpellbookStack(player, ItemStack.EMPTY);
                PacketDistributor.sendToPlayer(player, new EquipmentChangedPacket());
            }
            return;
        }

        // Si el Grimorio está invocado: asegurar entidad flotante + hechizos sincronizados con el elemento actual
        ServerLevel level = player.serverLevel();
        SpiritualSwordItem.BladeElement element = GrimoireElementHelper.ensurePlayerElement(player, data);

        boolean special = !data.isAntiMagicMage() && data.hasSpecialGrimoire();
        boolean needsRebuild = !GrimoireElementHelper.isExpectedGrimoireItem(player, data, equippedBook);
        if (!needsRebuild && special) {
            ISpellContainer container = ISpellContainer.get(equippedBook);
            var customData = equippedBook.get(DataComponents.CUSTOM_DATA);
            String bookElem = (customData != null)
                    ? customData.copyTag().getString(GrimoireElementHelper.TAG_GRIMOIRE_ELEMENT)
                    : "";
            needsRebuild = !element.getId().equals(bookElem) || container == null
                    || container.getActiveSpellCount()
                    != com.pablo.tenseicraft.magic.SpecialGrimoireHelper.expectedPersonalSpellCount(player, data);
        } else if (!needsRebuild) {
            var customData = equippedBook.get(DataComponents.CUSTOM_DATA);
            String bookElem = (customData != null)
                    ? customData.copyTag().getString(GrimoireElementHelper.TAG_GRIMOIRE_ELEMENT)
                    : "";
            if (!element.getId().equals(bookElem)) {
                needsRebuild = true;
            } else {
                ISpellContainer container = ISpellContainer.get(equippedBook);
                var starter = data.isAntiMagicMage()
                        ? GrimoireElementHelper.collectGrimoireSpells(data, element).stream().findFirst().orElse(null)
                        : GrimoireElementHelper.getStarterSpell(element);
                int expectedCount = GrimoireElementHelper.countExpectedGrimoireSpells(data, element);
                if (container == null
                        || (starter != null && container.getIndexForSpell(starter) < 0)
                        || container.getActiveSpellCount() != expectedCount) {
                    needsRebuild = true;
                }
            }
        }

        if (needsRebuild) {
            ItemStack rebuilt = GrimoireElementHelper.buildGrimoireStack(player, data);
            Utils.setPlayerSpellbookStack(player, rebuilt);
            PacketDistributor.sendToPlayer(player, new EquipmentChangedPacket());
            ModNetworking.syncToPlayer(player);
        }

        List<GrimoireEntity> activeEntities = level.getEntitiesOfClass(
                GrimoireEntity.class,
                player.getBoundingBox().inflate(48.0),
                g -> g.isAlive() && player.getUUID().equals(g.getOwnerUUID())
        );
        if (activeEntities.isEmpty()) {
            GrimoireEntity entity = new GrimoireEntity(level, player, element);
            level.addFreshEntity(entity);
        } else if (activeEntities.size() > 1) {
            for (int i = 1; i < activeEntities.size(); i++) {
                activeEntities.get(i).discard();
            }
        }
    }

    // =========================================================================
    // AFINIDAD DEL GRIMORIO
    // =========================================================================

    /** +Afinidad según el maná realmente gastado al lanzar desde el Grimorio Personal invocado. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onSpellCast(SpellOnCastEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (event.getCastSource() != CastSource.SPELLBOOK) return;
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || !data.hasPersonalGrimoire() || !data.isGrimoireSummoned()) return;
        ItemStack book = Utils.getPlayerSpellbookStack(player);
        if (!GrimoireElementHelper.isPersonalGrimoireStack(book)) return;
        // Coste real: el grimorio invocado cobra x2 y las almas densas pagan su recargo de maná
        float spent = event.getManaCost() * 2.0F * (data.isDenseSoul() ? data.getSkillManaCostMultiplier() : 1.0F);
        GrimoireAffinity.onGrimoireCast(player, data, spent);
    }

    /** +Afinidad al derrotar a un enemigo con daño mágico. */
    @SubscribeEvent
    public static void onMagicKill(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide() || !(victim instanceof Enemy)) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || !data.hasPersonalGrimoire()) return;
        boolean boss = victim.getType().is(Tags.EntityTypes.BOSSES);
        if (event.getSource() instanceof SpellDamageSource) {
            GrimoireAffinity.onMagicKill(player, data, victim.getMaxHealth(), boss);
        } else if (data.isGrimoireSummoned() && !data.isAntiMagicMage()) {
            // Combatir con el libro invocado también cuenta, aunque el golpe final no sea mágico (poco: el grimorio crece con magia)
            GrimoireAffinity.onSwordKillWithGrimoire(player, data, victim.getMaxHealth(), boss);
        }
    }

    /** Marca al jugador "en combate" cuando golpea o recibe un golpe de un enemigo (afinidad por combate). */
    @SubscribeEvent
    public static void onCombatHit(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;
        if (event.getSource().getEntity() instanceof ServerPlayer attacker && victim instanceof Enemy) {
            GrimoireAffinity.markCombat(attacker);
        } else if (victim instanceof ServerPlayer hurtPlayer && event.getSource().getEntity() instanceof Enemy) {
            GrimoireAffinity.markCombat(hurtPlayer);
        }
    }

    /**
     * High Mana Zone (Afinidad >= 900): mientras la Zona de Maná está activa, el mago queda envuelto
     * en un Escudo Mágico Protector (Resistencia II + absorción periódica + aura visual).
     */
    @SubscribeEvent
    public static void onHighManaZoneTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.tickCount % 10 != 0) return;
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || !GrimoireAffinity.isHighManaZone(data)) return;
        ServerLevel level = player.serverLevel();
        if (!data.isManaZoneActive(level.getGameTime())) return;
        applyHighManaZoneShield(player, data, false);
    }

    /**
     * Presión de Maná Noble: el mago de Linaje Noble con el Manto Noble puesto debilita y ralentiza a los
     * enemigos de menor rango de amenaza que él a su alrededor (6 bloques), con un aura dorada periódica.
     */
    @SubscribeEvent
    public static void onNoblePressureTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.tickCount % 40 != 0) return;
        if (!(player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).getItem()
                instanceof com.pablo.tenseicraft.items.NobleMagicKnightMantleItem)) return;
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || !data.isNobleMage()) return;

        ServerLevel level = player.serverLevel();
        int playerRank = data.getRank().getIndex();
        boolean affected = false;
        for (LivingEntity mob : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(6.0),
                e -> e instanceof Enemy && e.isAlive())) {
            if (com.pablo.tenseicraft.mobs.MobRankHandler.getThreatLevel(mob).ordinal() >= playerRank) continue;
            mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 0, true, true));
            mob.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0, true, true));
            affected = true;
        }
        if (affected || player.tickCount % 160 == 0) {
            SpiritualSwordItem.BladeElement element = GrimoireElementHelper.resolvePlayerElement(player, data);
            SpawnVfx3dPayload.sendNobleAura(level, player.getX(), player.getY() + 0.05, player.getZ(),
                    ModParticles.getElementColorRgb(element), affected ? 1.2F : 0.8F, 30);
        }
    }

    /** Aplica (o refresca) el Escudo Mágico Protector de la High Mana Zone. */
    public static void applyHighManaZoneShield(ServerPlayer player, PlayerRpgData data, boolean onActivation) {
        ServerLevel level = player.serverLevel();
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 40, 1, true, false, true));
        if (onActivation || (player.tickCount % 120 == 0 && !player.hasEffect(MobEffects.ABSORPTION))) {
            player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 240, 2, true, false, true));
        }

        SpiritualSwordItem.BladeElement element = GrimoireElementHelper.resolvePlayerElement(player, data);
        int rgb = ModParticles.getElementColorRgb(element);
        double t = player.tickCount * 0.15;
        for (int i = 0; i < 10; i++) {
            double a = t + Math.PI * 2.0 * i / 10.0;
            double y = player.getY() + 0.2 + (i % 5) * 0.4;
            level.sendParticles(ParticleTypes.END_ROD,
                    player.getX() + Math.cos(a) * 0.85, y, player.getZ() + Math.sin(a) * 0.85,
                    1, 0.0, 0.0, 0.0, 0.0);
        }
        level.sendParticles(ParticleTypes.ENCHANT, player.getX(), player.getY() + 1.0, player.getZ(),
                6, 0.4, 0.6, 0.4, 0.4);
        if (onActivation || player.tickCount % 40 == 0) {
            SpawnVfx3dPayload.sendHealAura(level, player.getX(), player.getY() + 0.05, player.getZ(), rgb, 0.9F, 24);
        }
    }

    @SubscribeEvent
    public static void onPlayerDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data != null && data.isGrimoireSummoned()) {
            data.setGrimoireSummoned(false);
            SummonGrimoirePayload.discardPlayerGrimoires(player.serverLevel(), player);
            Utils.setPlayerSpellbookStack(player, ItemStack.EMPTY);
            PacketDistributor.sendToPlayer(player, new EquipmentChangedPacket());
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        SummonGrimoirePayload.discardPlayerGrimoires(player.serverLevel(), player);
        GrimoireAffinity.forgetPlayer(player.getUUID());
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        resyncOnJoinOrDim(player);
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        resyncOnJoinOrDim(player);
    }

    private static void resyncOnJoinOrDim(ServerPlayer player) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || !data.hasPersonalGrimoire() || !data.isGrimoireSummoned()) return;

        ServerLevel level = player.serverLevel();
        SummonGrimoirePayload.discardPlayerGrimoires(level, player);
        SpiritualSwordItem.BladeElement element = GrimoireElementHelper.ensurePlayerElement(player, data);
        Utils.setPlayerSpellbookStack(player, GrimoireElementHelper.buildGrimoireStack(player, data));
        PacketDistributor.sendToPlayer(player, new EquipmentChangedPacket());

        GrimoireEntity entity = new GrimoireEntity(level, player, element);
        level.addFreshEntity(entity);
    }

    @SubscribeEvent
    public static void onItemToss(ItemTossEvent event) {
        if (GrimoireElementHelper.isPersonalGrimoireStack(event.getEntity().getItem())) {
            event.setCanceled(true);
            if (event.getPlayer() instanceof ServerPlayer player) {
                SummonGrimoirePayload.removeStrayGrimoires(player);
            }
        }
    }
}
