package com.pablo.tenseicraft.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.items.spirit.GnomesBastionItem;
import com.pablo.tenseicraft.items.spirit.IfritsEdgeItem;
import com.pablo.tenseicraft.items.spirit.SylphsFangItem;
import com.pablo.tenseicraft.items.spirit.UndinesGraceItem;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Pasivas y limpieza de bloques temporales para las 4 Espadas Únicas de Espíritus (Sprint A).
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class SpiritWeaponEvents {

    private record DimPos(ResourceKey<Level> dim, BlockPos pos) {}

    private static final Map<DimPos, Long> TEMP_WALL_BLOCKS = new ConcurrentHashMap<>();

    private SpiritWeaponEvents() {}

    public static void registerTemporaryWallBlock(ServerLevel level, BlockPos pos, long expireTick) {
        TEMP_WALL_BLOCKS.put(new DimPos(level.dimension(), pos.immutable()), expireTick);
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel sl) || TEMP_WALL_BLOCKS.isEmpty()) return;
        long now = sl.getGameTime();
        if (now % 10L != 0L) return;

        ResourceKey<Level> dim = sl.dimension();
        Iterator<Map.Entry<DimPos, Long>> it = TEMP_WALL_BLOCKS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<DimPos, Long> entry = it.next();
            if (entry.getKey().dim().equals(dim) && now >= entry.getValue()) {
                BlockPos pos = entry.getKey().pos();
                if (sl.isLoaded(pos) && sl.getBlockState(pos).is(Blocks.DEEPSLATE_BRICKS)) {
                    sl.removeBlock(pos, false);
                }
                it.remove();
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.tickCount % 20 != 0) return;

        ItemStack main = player.getMainHandItem();
        if (main.getItem() instanceof IfritsEdgeItem) {
            player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 45, 0, true, false, false));
        } else if (main.getItem() instanceof UndinesGraceItem) {
            player.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 45, 0, true, false, false));
            if (player.isInWater()) {
                player.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, 45, 0, true, false, false));
                player.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 45, 1, true, false, false));
            }
        }
    }

    @SubscribeEvent
    public static void onFall(LivingFallEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.getMainHandItem().getItem() instanceof SylphsFangItem) {
            // Pasiva Brisa Ligera: reduce 65% el daño por caída
            event.setDamageMultiplier(event.getDamageMultiplier() * 0.35F);
        }
    }

    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        // 1. Inmunidad a fuego/lava con Hoja de Ifrit
        if (event.getEntity() instanceof ServerPlayer defender
                && defender.getMainHandItem().getItem() instanceof IfritsEdgeItem
                && event.getSource().is(DamageTypeTags.IS_FIRE)) {
            event.setCanceled(true);
            return;
        }

        // 2. Pasiva Cuerpo de Basalto (Quebrantadora de Gnome): hasta +35% de daño cuanto más quieto esté el jugador
        if (event.getSource().getEntity() instanceof ServerPlayer attacker
                && event.getSource().getDirectEntity() == attacker
                && attacker.getMainHandItem().getItem() instanceof GnomesBastionItem) {
            double horizSpeed = attacker.getDeltaMovement().horizontalDistance();
            if (attacker.onGround() && horizSpeed < 0.08D) {
                // Totalmente firme: +35% daño
                event.setAmount(event.getAmount() * 1.35F);
            } else if (attacker.onGround() && horizSpeed < 0.18D) {
                // Semi-firme: +18% daño
                event.setAmount(event.getAmount() * 1.18F);
            }
        }
    }
}
