package com.pablo.tenseicraft.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.StatType;
import com.pablo.tenseicraft.init.ModParticles;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.magic.spiritual.spells.BladeTempestSpell;
import com.pablo.tenseicraft.magic.spiritual.spells.CrimsonBreathDanceSpell;
import com.pablo.tenseicraft.magic.spiritual.spells.MirrorStanceSpell;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.List;

/**
 * Maneja los estados activos de las nuevas habilidades de Espada Espiritual (v1.4):
 * - Danza del Aliento Carmesí (tajos 3D extra en cada golpe melee)
 * - Postura del Espejo Espiritual (reducción de daño 60% + contraataque 3D)
 * - Tempestad de Hojas Espirituales (pulsos cortantes 3D + destrucción de proyectiles hostiles)
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class SpiritualSwordAbilityEvents {

    private SpiritualSwordAbilityEvents() {}

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ServerLevel sl = player.serverLevel();
        long now = sl.getGameTime();

        long tempestUntil = player.getPersistentData().getLong(BladeTempestSpell.TAG_UNTIL);
        if (tempestUntil > now && player.tickCount % 12 == 0) {
            int spellLevel = Math.max(1, player.getPersistentData().getInt(BladeTempestSpell.TAG_LEVEL));
            ItemStack held = player.getMainHandItem();
            if (!(held.getItem() instanceof SpiritualSwordItem)) held = player.getOffhandItem();
            SpiritualSwordItem.BladeElement element = (held.getItem() instanceof SpiritualSwordItem)
                    ? SpiritualSwordItem.getBladeElement(held)
                    : SpiritualSwordItem.BladeElement.NONE;
            int rgb = ModParticles.getElementColorRgb(element);

            int spirit = 0;
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null) spirit = com.pablo.tenseicraft.data.AdaptiveDamage.offense(data, player, StatType.SPIRIT);
            float pulseDmg = 5.5F + (spellLevel * 1.8F) + (spirit * 0.14F);

            float yaw = (player.tickCount * 28.0F) % 360.0F;
            SpawnVfx3dPayload.sendSlash(sl, player.getX(), player.getY() + 1.05D, player.getZ(),
                    yaw, 0.0F, 24.0F, rgb, 3.3F, 11);
            SpawnVfx3dPayload.sendShockwave(sl, player.getX(), player.getY() + 0.15D, player.getZ(), rgb, 4.8F, 12);

            AABB area = player.getBoundingBox().inflate(4.8, 2.5, 4.8);
            List<LivingEntity> targets = sl.getEntitiesOfClass(LivingEntity.class, area,
                    e -> SpiritualSwordItem.isValidCombatTarget(player, e));
            for (LivingEntity target : targets) {
                target.hurt(sl.damageSources().indirectMagic(player, player), pulseDmg);
                SpawnVfx3dPayload.sendImpactCross(sl, target.getX(), target.getY() + target.getBbHeight() * 0.55D, target.getZ(),
                        yaw, 24.0F, rgb, 1.45F, 9);
            }

            // Destruir proyectiles hostiles que intenten atravesar el torbellino
            List<Projectile> projectiles = sl.getEntitiesOfClass(Projectile.class, area,
                    p -> p.isAlive() && p.getOwner() != player);
            for (Projectile proj : projectiles) {
                proj.discard();
            }
        }
    }

    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer defender)) return;
        ServerLevel sl = defender.serverLevel();
        long now = sl.getGameTime();

        long mirrorUntil = defender.getPersistentData().getLong(MirrorStanceSpell.TAG_UNTIL);
        if (mirrorUntil <= now) return;

        // Reducir 60% del daño recibido durante la Postura del Espejo
        event.setAmount(event.getAmount() * 0.40F);

        ItemStack held = defender.getMainHandItem();
        if (!(held.getItem() instanceof SpiritualSwordItem)) held = defender.getOffhandItem();
        SpiritualSwordItem.BladeElement element = (held.getItem() instanceof SpiritualSwordItem)
                ? SpiritualSwordItem.getBladeElement(held)
                : SpiritualSwordItem.BladeElement.NONE;
        int rgb = (element == SpiritualSwordItem.BladeElement.NONE) ? 0x66EEFF : ModParticles.getElementColorRgb(element);

        SpawnVfx3dPayload.sendShockwave(sl, defender.getX(), defender.getY() + 0.25D, defender.getZ(), rgb, 4.5F, 16);
        sl.playSound(null, defender.blockPosition(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1.1F, 1.55F);

        if (event.getSource().getEntity() instanceof LivingEntity attacker
                && SpiritualSwordItem.isValidCombatTarget(defender, attacker)
                && defender.distanceToSqr(attacker) <= 49.0D) {
            int spellLevel = Math.max(1, defender.getPersistentData().getInt(MirrorStanceSpell.TAG_LEVEL));
            int spirit = 0;
            PlayerRpgData data = defender.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null) spirit = com.pablo.tenseicraft.data.AdaptiveDamage.offense(data, defender, StatType.SPIRIT);
            float counterDmg = 8.0F + (spellLevel * 2.5F) + (spirit * 0.25F);

            attacker.hurt(sl.damageSources().indirectMagic(defender, defender), counterDmg);
            Vec3 away = attacker.position().subtract(defender.position());
            Vec3 flat = new Vec3(away.x, 0.0, away.z);
            if (flat.lengthSqr() > 1.0E-4) {
                attacker.setDeltaMovement(flat.normalize().scale(0.85).add(0.0, 0.35, 0.0));
                attacker.hurtMarked = true;
            }
            SpawnVfx3dPayload.sendSlash(sl, defender.getX(), defender.getY() + 1.1D, defender.getZ(),
                    defender.getYRot(), 0.0F, -36.0F, rgb, 2.8F, 12);
            SpawnVfx3dPayload.sendImpactCross(sl, attacker.getX(), attacker.getY() + attacker.getBbHeight() * 0.55D, attacker.getZ(),
                    defender.getYRot(), -36.0F, rgb, 1.9F, 12);
        }
    }

    @SubscribeEvent
    public static void onMeleeHitCrimsonBreath(LivingDamageEvent.Post event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer attacker)) return;
        if (event.getSource().getDirectEntity() != attacker) return;
        if (!(attacker.getMainHandItem().getItem() instanceof SpiritualSwordItem)) return;

        ServerLevel sl = attacker.serverLevel();
        long now = sl.getGameTime();
        long breathUntil = attacker.getPersistentData().getLong(CrimsonBreathDanceSpell.TAG_UNTIL);
        if (breathUntil <= now) return;

        LivingEntity target = event.getEntity();
        if (!SpiritualSwordItem.isValidCombatTarget(attacker, target)) return;

        SpiritualSwordItem.BladeElement element = SpiritualSwordItem.getBladeElement(attacker.getMainHandItem());
        int rgb = (element == SpiritualSwordItem.BladeElement.NONE) ? 0xFF3B2F : ModParticles.getElementColorRgb(element);
        float extraDmg = Math.max(2.0F, event.getNewDamage() * 0.30F);

        // Tajo 3D extra de Danza del Aliento Carmesí en pequeño cono
        float roll = (attacker.tickCount % 2 == 0) ? 42.0F : -42.0F;
        SpawnVfx3dPayload.sendSlash(sl, attacker.getX(), attacker.getY() + 1.15D, attacker.getZ(),
                attacker.getYRot(), attacker.getXRot() * 0.5F, roll, rgb, 2.75F, 12);

        AABB cone = target.getBoundingBox().inflate(2.2, 1.2, 2.2);
        for (LivingEntity extra : sl.getEntitiesOfClass(LivingEntity.class, cone,
                e -> e != target && SpiritualSwordItem.isValidCombatTarget(attacker, e))) {
            extra.hurt(sl.damageSources().indirectMagic(attacker, attacker), extraDmg);
            SpawnVfx3dPayload.sendImpactCross(sl, extra.getX(), extra.getY() + extra.getBbHeight() * 0.55D, extra.getZ(),
                    attacker.getYRot(), roll, rgb, 1.35F, 9);
        }
    }
}
