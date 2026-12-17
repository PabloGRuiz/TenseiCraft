package com.pablo.tenseicraft.magic;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.items.AntiMagicSwordItem;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.magic.court.AbstractCourtSpell;
import com.pablo.tenseicraft.mobs.VoidInvasionManager;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.damage.SpellDamageSource;
import io.redspace.ironsspellbooks.entity.mobs.abstract_spell_casting_mob.AbstractSpellCastingMob;
import io.redspace.ironsspellbooks.entity.spells.AbstractMagicProjectile;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Camino Antimagia de los Magos de la Corte (alma Irregular con menos de 10 de Espíritu al unirse).
 * Su Grimorio no contiene hechizos: al invocarlo con [X] aparece la Espada Antimagia.
 * La Afinidad del Grimorio se reutiliza como "Afinidad Antimagia" y se gana venciendo con la espada.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class AntiMagic {

    public static final int SLASH_AFFINITY = 300;
    public static final int WARD_AFFINITY = 600;
    public static final int BLACK_FORM_AFFINITY = 900;
    public static final int VOID_CUT_AFFINITY = 1000;

    private static final int SLASH_COOLDOWN_TICKS = 120;
    private static final int VOID_CUT_COOLDOWN_TICKS = 600;
    private static final int BLACK_FORM_DURATION_TICKS = 400;
    private static final int BLACK_FORM_COOLDOWN_TICKS = 1800;
    private static final int NULLIFY_GAIN_COOLDOWN_TICKS = 60;

    /** Fin de la Forma Oscura (gameTime) por jugador. */
    private static final Map<UUID, Long> BLACK_FORM_UNTIL = new ConcurrentHashMap<>();
    /** Fin del enfriamiento de la Forma Oscura (gameTime) por jugador. */
    private static final Map<UUID, Long> BLACK_FORM_READY_AT = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_NULLIFY_GAIN = new ConcurrentHashMap<>();

    private AntiMagic() {}

    // =========================================================================
    // Consultas
    // =========================================================================

    public static PlayerRpgData antiMagicData(ServerPlayer player) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        return (data != null && data.isAntiMagicMage() && data.hasCourtGrimoire()) ? data : null;
    }

    public static boolean isHoldingSword(LivingEntity entity) {
        return entity.getMainHandItem().getItem() instanceof AntiMagicSwordItem;
    }

    public static boolean isInBlackForm(ServerPlayer player) {
        Long until = BLACK_FORM_UNTIL.get(player.getUUID());
        return until != null && until > player.serverLevel().getGameTime();
    }

    /** Resistencia mágica del portador (fracción del daño mágico anulado). */
    public static float magicResistance(PlayerRpgData data, boolean blackForm) {
        if (blackForm) return 0.70F;
        return data.getGrimoireAffinity() >= WARD_AFFINITY ? 0.55F : 0.35F;
    }

    /** Multiplicador de daño de la espada según la Afinidad Antimagia (hasta +75% a 1000). */
    public static float affinityDamageMultiplier(PlayerRpgData data) {
        return 1.0F + 0.75F * Math.min(1.0F, data.getGrimoireAffinity() / (float) GrimoireAffinity.MAX);
    }

    /** Criaturas "mágicas": Voidborn, magos de Iron's y cualquier entidad con efectos mágicos activos. */
    public static boolean isMagicalTarget(LivingEntity target) {
        return VoidInvasionManager.isAnyVoidborn(target)
                || target instanceof AbstractSpellCastingMob
                || target.getType().is(Tags.EntityTypes.BOSSES);
    }

    private static boolean isMagicalProjectile(Entity e) {
        return e instanceof AbstractMagicProjectile
                || e instanceof AbstractHurtingProjectile
                || e instanceof ShulkerBullet;
    }

    // =========================================================================
    // Habilidades activas (desde AntiMagicSwordItem)
    // =========================================================================

    /** Al blandir: corta los proyectiles mágicos en un cono frente al portador. */
    public static void onSwing(ServerPlayer player) {
        PlayerRpgData data = antiMagicData(player);
        if (data == null) return;
        double radius = data.getGrimoireAffinity() >= WARD_AFFINITY ? 5.0 : 3.5;
        int cut = nullifyProjectiles(player, player.getEyePosition(), player.getLookAngle(), radius, 0.25);
        if (cut > 0) {
            rewardNullify(player, data);
        }
    }

    /** Destruye proyectiles mágicos ajenos dentro de un cono. Devuelve cuántos anuló. */
    private static int nullifyProjectiles(ServerPlayer player, Vec3 origin, Vec3 dir, double radius, double minDot) {
        ServerLevel level = player.serverLevel();
        AABB box = new AABB(origin, origin).inflate(radius);
        int count = 0;
        for (Projectile proj : level.getEntitiesOfClass(Projectile.class, box,
                p -> p.isAlive() && isMagicalProjectile(p) && p.getOwner() != player)) {
            Vec3 to = proj.position().subtract(origin);
            if (to.lengthSqr() > 0.01 && to.normalize().dot(dir) < minDot) continue;
            SpawnVfx3dPayload.sendSpellNullify(level, proj.getX(), proj.getY(), proj.getZ(), 0.9F, 14);
            level.sendParticles(ParticleTypes.SMOKE, proj.getX(), proj.getY(), proj.getZ(), 8, 0.15, 0.15, 0.15, 0.02);
            proj.discard();
            count++;
        }
        if (count > 0) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.9F, 0.6F);
        }
        return count;
    }

    /** Tajo Antimagia (Afinidad 300) / Corte del Vacío Negro (1000, durante la Forma Oscura). */
    public static boolean tryAntiMagicSlash(ServerPlayer player) {
        PlayerRpgData data = antiMagicData(player);
        if (data == null) return false;
        if (data.getGrimoireAffinity() < SLASH_AFFINITY) {
            player.displayClientMessage(Component.translatable("tenseicraft.antimagic.slash_locked", SLASH_AFFINITY)
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        ItemStack held = player.getMainHandItem();
        if (player.getCooldowns().isOnCooldown(held.getItem())) return false;

        boolean voidCut = data.getGrimoireAffinity() >= VOID_CUT_AFFINITY && isInBlackForm(player);
        ServerLevel level = player.serverLevel();
        double range = voidCut ? 16.0 : 8.0;
        double width = voidCut ? 2.6 : 1.6;
        float baseDamage = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        float damage = baseDamage * (voidCut ? 3.0F : 1.2F) * affinityDamageMultiplier(data);

        Vec3 origin = player.getEyePosition().subtract(0, 0.3, 0);
        Vec3 dir = player.getLookAngle();
        List<LivingEntity> hit = new ArrayList<>();
        for (double d = 1.0; d <= range; d += 1.0) {
            Vec3 p = origin.add(dir.scale(d));
            AABB box = new AABB(p, p).inflate(width);
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box,
                    e -> AbstractCourtSpell.canHarm(player, e))) {
                if (!hit.contains(e)) hit.add(e);
            }
            nullifyProjectiles(player, p, dir, width + 0.5, -1.0);
            if (((int) d) % (voidCut ? 3 : 2) == 0) {
                SpawnVfx3dPayload.sendAntiMagicSlash(level, p.x, p.y, p.z, player.getYRot(), player.getXRot(),
                        voidCut ? 2.6F : 1.4F, voidCut ? 20 : 12);
            }
        }
        for (LivingEntity target : hit) {
            float dealt = isMagicalTarget(target) ? damage * 1.5F : damage;
            if (target.hurt(player.damageSources().playerAttack(player), dealt)) {
                stripMagic(player, target);
            }
        }

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                voidCut ? SoundEvents.WITHER_BREAK_BLOCK : SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS,
                voidCut ? 1.0F : 1.2F, voidCut ? 0.5F : 0.6F);
        player.getCooldowns().addCooldown(held.getItem(), voidCut ? VOID_CUT_COOLDOWN_TICKS : SLASH_COOLDOWN_TICKS);
        if (voidCut) {
            player.displayClientMessage(Component.translatable("tenseicraft.antimagic.void_cut")
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.BOLD), true);
        }
        return true;
    }

    /** Forma Oscura (Afinidad 900): agachado + clic derecho. */
    public static boolean tryToggleBlackForm(ServerPlayer player) {
        PlayerRpgData data = antiMagicData(player);
        if (data == null) return false;
        if (data.getGrimoireAffinity() < BLACK_FORM_AFFINITY) {
            player.displayClientMessage(Component.translatable("tenseicraft.antimagic.black_form_locked", BLACK_FORM_AFFINITY)
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        long now = player.serverLevel().getGameTime();
        if (isInBlackForm(player)) {
            endBlackForm(player);
            return true;
        }
        Long readyAt = BLACK_FORM_READY_AT.get(player.getUUID());
        if (readyAt != null && readyAt > now) {
            player.displayClientMessage(Component.translatable("tenseicraft.antimagic.black_form_cooldown",
                    (readyAt - now) / 20 + 1).withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        BLACK_FORM_UNTIL.put(player.getUUID(), now + BLACK_FORM_DURATION_TICKS);
        BLACK_FORM_READY_AT.put(player.getUUID(), now + BLACK_FORM_DURATION_TICKS + BLACK_FORM_COOLDOWN_TICKS);
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, BLACK_FORM_DURATION_TICKS, 1, false, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, BLACK_FORM_DURATION_TICKS, 1, false, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.JUMP, BLACK_FORM_DURATION_TICKS, 1, false, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, BLACK_FORM_DURATION_TICKS, 0, false, false, true));

        ServerLevel level = player.serverLevel();
        SpawnVfx3dPayload.sendSpellNullify(level, player.getX(), player.getY() + 1.0, player.getZ(), 2.2F, 24);
        SpawnVfx3dPayload.sendShockwave(level, player.getX(), player.getY() + 0.1, player.getZ(), 0x111111, 5.0F, 22);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.WARDEN_ROAR, SoundSource.PLAYERS, 0.8F, 1.3F);
        player.displayClientMessage(Component.translatable("tenseicraft.antimagic.black_form_on")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.BOLD), true);
        return true;
    }

    private static void endBlackForm(ServerPlayer player) {
        BLACK_FORM_UNTIL.remove(player.getUUID());
        player.removeEffect(MobEffects.DAMAGE_BOOST);
        player.removeEffect(MobEffects.MOVEMENT_SPEED);
        player.removeEffect(MobEffects.JUMP);
        player.displayClientMessage(Component.translatable("tenseicraft.antimagic.black_form_off")
                .withStyle(ChatFormatting.GRAY), true);
    }

    /** Disipa los efectos beneficiosos y el maná del objetivo. */
    private static void stripMagic(ServerPlayer attacker, LivingEntity target) {
        boolean stripped = false;
        for (MobEffectInstance inst : new ArrayList<>(target.getActiveEffects())) {
            if (inst.getEffect().value().getCategory() == MobEffectCategory.BENEFICIAL) {
                target.removeEffect(inst.getEffect());
                stripped = true;
            }
        }
        if (target instanceof ServerPlayer victim) {
            MagicData md = MagicData.getPlayerMagicData(victim);
            if (md != null && md.getMana() > 0) {
                md.setMana(md.getMana() * 0.75F);
                stripped = true;
            }
            PlayerRpgData vData = victim.getData(ModAttachments.PLAYER_RPG_DATA);
            if (vData != null && vData.isManaZoneActive(victim.serverLevel().getGameTime())) {
                vData.clearManaZone();
                stripped = true;
            }
        }
        if (stripped) {
            ServerLevel level = attacker.serverLevel();
            SpawnVfx3dPayload.sendSpellNullify(level, target.getX(), target.getY() + target.getBbHeight() * 0.6,
                    target.getZ(), 1.0F, 14);
            level.playSound(null, target.getX(), target.getY(), target.getZ(),
                    SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.PLAYERS, 0.9F, 0.5F);
        }
    }

    private static void rewardNullify(ServerPlayer player, PlayerRpgData data) {
        long now = player.serverLevel().getGameTime();
        Long last = LAST_NULLIFY_GAIN.get(player.getUUID());
        if (last != null && now - last < NULLIFY_GAIN_COOLDOWN_TICKS) return;
        LAST_NULLIFY_GAIN.put(player.getUUID(), now);
        GrimoireAffinity.grant(player, data, 2);
    }

    // =========================================================================
    // Eventos
    // =========================================================================

    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;

        // Atacante con la Espada Antimagia (golpe cuerpo a cuerpo directo)
        if (event.getSource().getDirectEntity() instanceof ServerPlayer attacker
                && event.getSource().getEntity() == attacker && isHoldingSword(attacker)) {
            PlayerRpgData data = antiMagicData(attacker);
            if (data != null) {
                float mult = affinityDamageMultiplier(data);
                if (isMagicalTarget(victim)) mult *= 1.5F;
                if (isInBlackForm(attacker)) mult *= 1.4F;
                event.setAmount(event.getAmount() * mult);
                stripMagic(attacker, victim);
            }
        }

        // Portador Antimagia recibiendo daño mágico
        if (victim instanceof ServerPlayer player && isHoldingSword(player)) {
            PlayerRpgData data = antiMagicData(player);
            boolean magic = event.getSource() instanceof SpellDamageSource
                    || event.getSource().is(Tags.DamageTypes.IS_MAGIC);
            if (data != null && magic) {
                float resist = magicResistance(data, isInBlackForm(player));
                event.setAmount(event.getAmount() * (1.0F - resist));
                SpawnVfx3dPayload.sendSpellNullify(player.serverLevel(), player.getX(), player.getY() + 1.0,
                        player.getZ(), 0.8F, 10);
                rewardNullify(player, data);
            }
        }
    }

    @SubscribeEvent
    public static void onKill(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide() || !(victim instanceof Enemy)) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer player) || !isHoldingSword(player)) return;
        PlayerRpgData data = antiMagicData(player);
        if (data == null || data.getGrimoireAffinity() >= GrimoireAffinity.MAX) return;
        boolean boss = victim.getType().is(Tags.EntityTypes.BOSSES);
        int gain = boss ? 40 : Math.max(3, Math.min(12, Math.round(victim.getMaxHealth() / 8.0F)));
        if (isMagicalTarget(victim)) gain = Math.round(gain * 1.5F);
        GrimoireAffinity.grant(player, data, gain);
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.tickCount % 5 != 0) return;
        Long until = BLACK_FORM_UNTIL.get(player.getUUID());
        if (until == null) return;
        if (until <= player.serverLevel().getGameTime() || !player.isAlive()) {
            endBlackForm(player);
            return;
        }
        ServerLevel level = player.serverLevel();
        level.sendParticles(ParticleTypes.LARGE_SMOKE, player.getX(), player.getY() + 1.0, player.getZ(),
                4, 0.35, 0.6, 0.35, 0.01);
        level.sendParticles(ParticleTypes.SQUID_INK, player.getX(), player.getY() + 1.6, player.getZ(),
                2, 0.25, 0.2, 0.25, 0.01);
    }

    /** La Espada Antimagia nunca cae al morir: vuelve al invocar el Grimorio. */
    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer)) return;
        event.getDrops().removeIf(ie -> ie.getItem().is(ModItems.ANTIMAGIC_SWORD.get()));
    }

    @SubscribeEvent
    public static void onToss(ItemTossEvent event) {
        ItemEntity ie = event.getEntity();
        if (ie.getItem().is(ModItems.ANTIMAGIC_SWORD.get())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        BLACK_FORM_UNTIL.remove(id);
        BLACK_FORM_READY_AT.remove(id);
        LAST_NULLIFY_GAIN.remove(id);
    }

    // =========================================================================
    // Vínculo Grimorio ↔ Espada
    // =========================================================================

    public static boolean hasSword(ServerPlayer player) {
        for (ItemStack st : player.getInventory().items) {
            if (st.is(ModItems.ANTIMAGIC_SWORD.get())) return true;
        }
        return player.getOffhandItem().is(ModItems.ANTIMAGIC_SWORD.get());
    }

    /** Entrega la espada en la mano principal (moviendo lo que hubiera ahí al inventario). */
    public static void giveSword(ServerPlayer player) {
        if (hasSword(player)) return;
        ItemStack sword = new ItemStack(ModItems.ANTIMAGIC_SWORD.get());
        ItemStack inHand = player.getMainHandItem();
        if (inHand.isEmpty()) {
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, sword);
        } else if (!player.getInventory().add(sword)) {
            ItemStack displaced = inHand.copy();
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, sword);
            if (!player.getInventory().add(displaced)) {
                player.drop(displaced, false);
            }
        }
    }

    public static void removeSwords(ServerPlayer player) {
        for (int i = 0; i < player.getInventory().items.size(); i++) {
            if (player.getInventory().items.get(i).is(ModItems.ANTIMAGIC_SWORD.get())) {
                player.getInventory().items.set(i, ItemStack.EMPTY);
            }
        }
        if (player.getOffhandItem().is(ModItems.ANTIMAGIC_SWORD.get())) {
            player.getInventory().offhand.set(0, ItemStack.EMPTY);
        }
        if (isInBlackForm(player)) {
            endBlackForm(player);
        }
    }
}
