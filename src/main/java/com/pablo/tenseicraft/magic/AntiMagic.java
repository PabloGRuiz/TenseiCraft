package com.pablo.tenseicraft.magic;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.items.AntiMagicSwordItem;
import com.pablo.tenseicraft.magic.court.AbstractCourtSpell;
import com.pablo.tenseicraft.mobs.VoidInvasionManager;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import com.pablo.tenseicraft.world.dimension.AbyssPortalBlock;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.magic.MagicHelper;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import io.redspace.ironsspellbooks.damage.SpellDamageSource;
import com.pablo.tenseicraft.network.CombatFeedbackPayload;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.DecoratedPotBlock;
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
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Camino Antimagia de los Magos de la Corte (alma Irregular con menos de 10 de Espíritu al unirse).
 * Su Grimorio no contiene magia: al invocarlo con [X] aparece una espada, y cada una de sus páginas
 * ({@link AntiMagicBlade}) saca una hoja distinta. Solo puede haber una fuera.
 * La Afinidad del Grimorio se reutiliza como "Afinidad Antimagia" y se gana venciendo con la espada.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class AntiMagic {

    public static final int SLASH_AFFINITY = 300;
    public static final int WARD_AFFINITY = 600;
    public static final int BLACK_FORM_AFFINITY = 1000;
    public static final int VOID_CUT_AFFINITY = 1000;

    public static final int VOID_CUT_COOLDOWN_TICKS = 600;
    /** Enfriamiento de la Forma Negra una vez agotada (se suma a su duración). */
    public static final int BLACK_FORM_COOLDOWN_TICKS = 1800;
    private static final int NULLIFY_GAIN_COOLDOWN_TICKS = 60;

    /** Bloqueo con la espada: daño frontal reducido un 40%; parry perfecto en los primeros 6 ticks. */
    private static final float BLOCK_REDUCTION = 0.40F;
    private static final int PARRY_WINDOW_TICKS = 6;
    private static final String TAG_BLOCK_START = "TenseiAntiMagicBlockStart";
    /** Silencio (Quiebraeclipse): ni magia ni técnicas hasta este tick. */
    public static final String TAG_SILENCED_UNTIL = "TenseiSilencedUntil";

    /** Fin de la Forma Negra (gameTime) por jugador. */
    private static final Map<UUID, Long> BLACK_FORM_UNTIL = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_NULLIFY_GAIN = new ConcurrentHashMap<>();
    /** Magia absorbida por la Rasgavelos: bonus del siguiente golpe y hasta cuándo dura. */
    private static final Map<UUID, Float> ABSORBED_BONUS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> ABSORBED_UNTIL = new ConcurrentHashMap<>();
    /** Magos de Iron's silenciados: se les corta el lanzamiento mientras dure. */
    private static final List<AbstractSpellCastingMob> SILENCED_CASTERS = new ArrayList<>();

    private static final net.minecraft.resources.ResourceLocation BLACK_FORM_MODIFIER =
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "antimagic_black_form");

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

    /**
     * Tajo Antimagia (técnica de la rueda, Afinidad 300) / Corte del Vacío (durante la Forma Negra).
     * El alcance, daño y enfriamiento dependen de la hoja. Las comprobaciones las hace {@link AntiMagicAbilities}.
     */
    public static boolean antiMagicSlash(ServerPlayer player, PlayerRpgData data, AntiMagicBlade blade) {
        if (data == null || blade == null) return false;
        boolean voidCut = data.getGrimoireAffinity() >= VOID_CUT_AFFINITY && isInBlackForm(player);
        ServerLevel level = player.serverLevel();
        double range = (voidCut ? 16.0 : 8.0) * blade.techniqueRange;
        double width = voidCut ? 2.6 : 1.6;
        float baseDamage = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        float damage = baseDamage * (voidCut ? 2.0F : 1.2F) * blade.techniqueDamage;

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
            // El daño cuerpo a cuerpo de la espada ya aplica Afinidad, bonus contra lo mágico y despojo
            target.invulnerableTime = 0;
            target.hurt(player.damageSources().playerAttack(player), damage);
        }

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                voidCut ? SoundEvents.WITHER_BREAK_BLOCK : SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS,
                voidCut ? 1.0F : 1.2F, voidCut ? 0.5F : 0.6F);
        if (voidCut) {
            player.displayClientMessage(Component.translatable("tenseicraft.antimagic.void_cut")
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.BOLD), true);
        }
        return true;
    }

    /** Duración de la Forma Negra: 10 s a 1000 de Afinidad y +10 s por cada 100 más (110 s a 2000). */
    public static int blackFormDurationTicks(int affinity) {
        int extraHundreds = Math.max(0, Math.min(PlayerRpgData.ANTIMAGIC_AFFINITY_MAX, affinity) - BLACK_FORM_AFFINITY) / 100;
        return (10 + extraHundreds * 10) * 20;
    }

    /**
     * Forma Negra (Afinidad 1000, técnica de la rueda): x2 a las estadísticas RPG, al daño, a la velocidad de ataque,
     * a la de movimiento y a la armadura. El Tajo pasa a ser el Corte del Vacío mientras dura.
     */
    public static boolean activateBlackForm(ServerPlayer player, PlayerRpgData data) {
        if (data == null || data.getGrimoireAffinity() < BLACK_FORM_AFFINITY) return false;
        if (com.pablo.tenseicraft.superform.SuperForm.blocksOtherForms(player)) return false;
        long now = player.serverLevel().getGameTime();
        int duration = com.pablo.tenseicraft.skills.FactionEffects.blackFormDurationTicks(data);
        BLACK_FORM_UNTIL.put(player.getUUID(), now + duration);
        data.setAntiMagicBlackFormUntilTick(now + duration);
        applyBlackFormModifiers(player, data);
        ModNetworking.syncToPlayer(player);

        ServerLevel level = player.serverLevel();
        SpawnVfx3dPayload.sendSpellNullify(level, player.getX(), player.getY() + 1.0, player.getZ(), 2.2F, 24);
        SpawnVfx3dPayload.sendShockwave(level, player.getX(), player.getY() + 0.1, player.getZ(), 0x111111, 5.0F, 22);
        SpawnVfx3dPayload.sendPillar(level, player.getX(), player.getY(), player.getZ(), 0x111114, 1.4F, 30);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.WARDEN_ROAR, SoundSource.PLAYERS, 0.8F, 1.3F);
        player.displayClientMessage(Component.translatable("tenseicraft.antimagic.black_form_on", duration / 20)
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.BOLD), true);
        return true;
    }

    private static void applyBlackFormModifiers(ServerPlayer player, PlayerRpgData data) {
        double bonus = com.pablo.tenseicraft.skills.FactionEffects.blackFormMultiplier(data) - 1.0; // ×2 de base, hasta ×2,5 con el nodo Poder
        for (var attr : List.of(Attributes.ATTACK_DAMAGE, Attributes.ATTACK_SPEED, Attributes.MOVEMENT_SPEED, Attributes.ARMOR)) {
            var inst = player.getAttribute(attr);
            if (inst != null) {
                inst.addOrUpdateTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                        BLACK_FORM_MODIFIER, bonus, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
        }
    }

    public static void endBlackForm(ServerPlayer player) {
        BLACK_FORM_UNTIL.remove(player.getUUID());
        for (var attr : List.of(Attributes.ATTACK_DAMAGE, Attributes.ATTACK_SPEED, Attributes.MOVEMENT_SPEED, Attributes.ARMOR)) {
            var inst = player.getAttribute(attr);
            if (inst != null) inst.removeModifier(BLACK_FORM_MODIFIER);
        }
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data != null && data.getAntiMagicBlackFormUntilTick() > 0) {
            data.setAntiMagicBlackFormUntilTick(0L);
            ModNetworking.syncToPlayer(player);
        }
        player.displayClientMessage(Component.translatable("tenseicraft.antimagic.black_form_off")
                .withStyle(ChatFormatting.GRAY), true);
    }

    // =========================================================================
    // Silencio y aturdimiento
    // =========================================================================

    public static boolean isSilenced(LivingEntity entity) {
        return entity != null && entity.getPersistentData().getLong(TAG_SILENCED_UNTIL) > entity.level().getGameTime();
    }

    /** Silencia: no puede lanzar magia ni técnicas durante {@code ticks}. Corta el hechizo que estuviera cargando. */
    public static void silence(LivingEntity target, int ticks) {
        if (!(target.level() instanceof ServerLevel level)) return;
        long until = level.getGameTime() + ticks;
        target.getPersistentData().putLong(TAG_SILENCED_UNTIL, Math.max(until, target.getPersistentData().getLong(TAG_SILENCED_UNTIL)));
        if (target instanceof AbstractSpellCastingMob caster) {
            if (caster.isCasting()) caster.cancelCast();
            if (!SILENCED_CASTERS.contains(caster)) SILENCED_CASTERS.add(caster);
        }
        if (target instanceof ServerPlayer victim) {
            victim.displayClientMessage(Component.translatable("tenseicraft.antimagic.silenced_self")
                    .withStyle(ChatFormatting.DARK_GRAY), true);
        }
        SpawnVfx3dPayload.sendSpellNullify(level, target.getX(), target.getY() + target.getBbHeight() + 0.3, target.getZ(), 0.8F, 20);
        level.sendParticles(ParticleTypes.SMOKE, target.getX(), target.getY() + target.getBbHeight(), target.getZ(),
                10, 0.3, 0.2, 0.3, 0.01);
        CombatFeedbackPayload.sendFloatingText(level, target.getX(), target.getY() + target.getBbHeight() + 0.6, target.getZ(),
                Component.translatable("tenseicraft.antimagic.silenced").getString(), 0x9A9AA8, 1.1F);
    }

    /** Aturde: lo deja quieto y sin fuerza (mismo estado que el Parry). */
    public static void stun(LivingEntity target, int ticks) {
        long now = target.level().getGameTime();
        target.getPersistentData().putLong("RpgStaggerUntilTick",
                Math.max(now + ticks, target.getPersistentData().getLong("RpgStaggerUntilTick")));
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 4, false, false, false));
        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, ticks, 1, false, false, false));
        target.setDeltaMovement(0, target.getDeltaMovement().y, 0);
        target.hurtMarked = true;
    }

    @SubscribeEvent
    public static void onServerTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        if (SILENCED_CASTERS.isEmpty()) return;
        SILENCED_CASTERS.removeIf(mob -> {
            if (!mob.isAlive() || mob.isRemoved() || !isSilenced(mob)) return true;
            if (mob.isCasting()) mob.cancelCast();
            return false;
        });
    }

    /** Anula los proyectiles mágicos ajenos alrededor de un punto (Corte Eclipse). */
    public static int nullifyAround(ServerPlayer player, Vec3 center, double radius) {
        return nullifyProjectiles(player, center, player.getLookAngle(), radius, -1.0);
    }

    /** Disipa los efectos beneficiosos y el maná del objetivo. */
    public static void stripMagic(ServerPlayer attacker, LivingEntity target) {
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
                AntiMagicBlade held = AntiMagicBlade.of(attacker.getMainHandItem());
                if (isMagicalTarget(victim)) {
                    mult *= held != null ? held.magicalTargetBonus() : 1.5F;
                    if (held == AntiMagicBlade.BREAKER) {
                        SpawnVfx3dPayload.sendSpellNullify(attacker.serverLevel(), victim.getX(), victim.getY() + 1.0,
                                victim.getZ(), 0.9F, 10);
                    }
                }
                Long absorbedUntil = ABSORBED_UNTIL.remove(attacker.getUUID());
                Float absorbed = ABSORBED_BONUS.remove(attacker.getUUID());
                if (absorbedUntil != null && absorbed != null && absorbedUntil > attacker.serverLevel().getGameTime()) {
                    mult *= 1.0F + absorbed;
                    SpawnVfx3dPayload.sendImpactCross(attacker.serverLevel(), victim.getX(), victim.getY() + victim.getBbHeight() * 0.6,
                            victim.getZ(), attacker.getYRot(), 30.0F, 0x7FD8FF, 1.1F, 12);
                    attacker.serverLevel().playSound(null, victim.getX(), victim.getY(), victim.getZ(),
                            SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 1.0F, 1.2F);
                }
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

    /** Marca el instante en que se alza la espada, para la ventana del parry perfecto. */
    @SubscribeEvent
    public static void onUseStart(net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Start event) {
        if (event.getEntity() instanceof ServerPlayer player && isSword(event.getItem())) {
            player.getPersistentData().putLong(TAG_BLOCK_START, player.level().getGameTime());
        }
    }

    /**
     * Defensa del portador, antes que el resto del combate: invulnerabilidad de las técnicas, bloqueo (-40%) y
     * parry perfecto. Ante magia, cada hoja responde distinto: la Matademonios la devuelve, la Rasgavelos la absorbe
     * para su siguiente golpe y la Quiebraeclipse la anula y silencia a quien la lanzó.
     */
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.HIGH)
    public static void onDefend(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        DamageSource source = event.getSource();
        long now = player.serverLevel().getGameTime();
        boolean bypass = source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
        if (!bypass && AntiMagicAbilities.isInvulnerable(player, now)) {
            event.setCanceled(true);
            return;
        }
        if (source.is(DamageTypeTags.IS_FALL) && AntiMagicAbilities.ignoresFall(player, now)) {
            event.setCanceled(true);
            return;
        }
        if (bypass || !player.isUsingItem() || !isSword(player.getUseItem())) return;
        PlayerRpgData data = antiMagicData(player);
        if (data == null) return;

        Entity attacker = source.getEntity();
        Entity direct = source.getDirectEntity();
        Entity from = direct != null ? direct : attacker;
        if (from == null || from == player) return; // caídas, fuego, ahogo...: no se bloquean
        Vec3 to = from.position().subtract(player.position());
        if (to.lengthSqr() > 0.01 && player.getLookAngle().dot(to.normalize()) <= -0.1) return; // por la espalda

        AntiMagicBlade blade = AntiMagicBlade.of(player.getUseItem());
        boolean magic = source instanceof SpellDamageSource || source.is(Tags.DamageTypes.IS_MAGIC)
                || (direct != null && isMagicalProjectile(direct));
        long start = player.getPersistentData().getLong(TAG_BLOCK_START);
        ServerLevel level = player.serverLevel();

        if (start > 0 && now - start <= PARRY_WINDOW_TICKS) {
            event.setCanceled(true);
            com.pablo.tenseicraft.events.CombatEvents.performPerfectParry(player, data, attacker, now);
            if (magic && blade != null) {
                magicParry(player, blade, attacker, direct, event.getAmount());
            }
            return;
        }

        event.setAmount(event.getAmount() * (1.0F - BLOCK_REDUCTION));
        level.playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.9F, 0.8F);
        level.sendParticles(ParticleTypes.CRIT, player.getX(), player.getY() + 1.0, player.getZ(), 6, 0.2, 0.2, 0.2, 0.05);
    }

    private static void magicParry(ServerPlayer player, AntiMagicBlade blade, Entity attacker, Entity direct, float amount) {
        ServerLevel level = player.serverLevel();
        if (direct instanceof Projectile proj && proj.isAlive() && direct != attacker) {
            SpawnVfx3dPayload.sendSpellNullify(level, proj.getX(), proj.getY(), proj.getZ(), 0.9F, 12);
            proj.discard();
        }
        switch (blade) {
            case HEAVY -> {
                // Repeler: la magia vuelve a quien la lanzó
                if (attacker instanceof LivingEntity caster && caster.isAlive() && caster.distanceToSqr(player) <= 48 * 48) {
                    Vec3 a = player.getEyePosition();
                    Vec3 b = caster.getBoundingBox().getCenter();
                    double len = a.distanceTo(b);
                    Vec3 dir = b.subtract(a).normalize();
                    for (double d = 1.0; d < len; d += Math.max(1.5, len / 8.0)) {
                        Vec3 p = a.add(dir.scale(d));
                        SpawnVfx3dPayload.sendAntiMagicSlash(level, p.x, p.y, p.z, player.getYRot(), player.getXRot(), 0.9F, 10);
                    }
                    caster.invulnerableTime = 0;
                    caster.hurt(player.damageSources().indirectMagic(player, player), amount);
                    SpawnVfx3dPayload.sendSpellNullify(level, b.x, b.y, b.z, 1.1F, 14);
                }
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.7F, 1.6F);
                player.displayClientMessage(Component.translatable("tenseicraft.antimagic.parry.reflect")
                        .withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD), true);
            }
            case SWIFT -> {
                // Absorber: el siguiente golpe en 5 s sale reforzado
                float bonus = Math.min(0.5F, 0.2F + amount * 0.015F);
                ABSORBED_BONUS.put(player.getUUID(), bonus);
                ABSORBED_UNTIL.put(player.getUUID(), level.getGameTime() + 100);
                SpawnVfx3dPayload.sendSpellNullify(level, player.getX(), player.getY() + 1.0, player.getZ(), 1.0F, 14);
                level.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.0, player.getZ(), 14, 0.4, 0.5, 0.4, 0.05);
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0F, 1.4F);
                player.displayClientMessage(Component.translatable("tenseicraft.antimagic.parry.absorb", Math.round(bonus * 100))
                        .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), true);
            }
            case BREAKER -> {
                // Anular y silenciar: el hechizo se rompe y su lanzador queda mudo y aturdido 3 s
                if (attacker instanceof LivingEntity caster && caster.isAlive()) {
                    silence(caster, 60);
                    stun(caster, 60);
                    SpawnVfx3dPayload.sendImpactCross(level, caster.getX(), caster.getY() + caster.getBbHeight() * 0.6,
                            caster.getZ(), player.getYRot(), 45.0F, 0xD9A441, 1.3F, 14);
                }
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.0F, 0.5F);
                player.displayClientMessage(Component.translatable("tenseicraft.antimagic.parry.nullify")
                        .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), true);
            }
        }
    }

    @SubscribeEvent
    public static void onKill(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide() || !(victim instanceof Enemy)) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer player) || !isHoldingSword(player)) return;
        PlayerRpgData data = antiMagicData(player);
        if (data == null || data.getGrimoireAffinity() >= GrimoireAffinity.maxFor(data)) return;
        boolean boss = victim.getType().is(Tags.EntityTypes.BOSSES);
        int gain = boss ? 40 : Math.max(3, Math.min(12, Math.round(victim.getMaxHealth() / 8.0F)));
        if (isMagicalTarget(victim)) gain = Math.round(gain * 1.5F);
        GrimoireAffinity.grant(player, data, gain);
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.tickCount % 5 != 0) return;
        // Rasgavelos corta el velo entre mundos: enciende el marco con solo acercarla
        if (player.tickCount % 10 == 0 && AntiMagicBlade.of(player.getMainHandItem()) == AntiMagicBlade.SWIFT
                && antiMagicData(player) != null) {
            AbyssPortalBlock.igniteNear(player, 4);
        }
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

    /** Las espadas del grimorio nunca caen al morir: vuelven al invocarlo. */
    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        event.getDrops().removeIf(ie -> isSword(ie.getItem()));
    }

    @SubscribeEvent
    public static void onToss(ItemTossEvent event) {
        if (isSword(event.getEntity().getItem())) {
            event.setCanceled(true);
        }
    }

    /** Ninguna espada del grimorio existe suelta en el mundo, venga de donde venga. */
    @SubscribeEvent
    public static void onItemEntityJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof ItemEntity ie && isSword(ie.getItem())) {
            event.setCanceled(true);
        }
    }

    /** Al cerrar un cofre no puede quedar una copia dentro. */
    @SubscribeEvent
    public static void onContainerClose(PlayerContainerEvent.Close event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            purgeContainer(player, event.getContainer());
        }
    }

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (isSword(event.getItemStack()) && canStoreItems(event.getTarget())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
        }
    }

    @SubscribeEvent
    public static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        if (isSword(event.getItemStack()) && canStoreItems(event.getTarget())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
        }
    }

    private static boolean canStoreItems(Entity target) {
        return target instanceof ItemFrame || target instanceof ArmorStand || target instanceof Allay;
    }

    @SubscribeEvent
    public static void onUseOnBlock(PlayerInteractEvent.RightClickBlock event) {
        if (isSword(event.getItemStack())
                && event.getLevel().getBlockState(event.getPos()).getBlock() instanceof DecoratedPotBlock) {
            event.setUseBlock(TriState.FALSE);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        BLACK_FORM_UNTIL.remove(id);
        LAST_NULLIFY_GAIN.remove(id);
        ABSORBED_BONUS.remove(id);
        ABSORBED_UNTIL.remove(id);
        PlayerRpgData data = event.getEntity().getData(ModAttachments.PLAYER_RPG_DATA);
        if (data != null) data.setAntiMagicBlackFormUntilTick(0L);
    }

    // =========================================================================
    // Vínculo Grimorio ↔ Espada
    // =========================================================================

    public static boolean isSword(ItemStack stack) {
        return stack.getItem() instanceof AntiMagicSwordItem;
    }

    /**
     * Deja al jugador con una única espada: la que tiene elegida. Si llevaba otra, la sustituye en la misma
     * ranura; si no llevaba ninguna, la entrega en la mano. Retira cualquier copia de más.
     */
    public static void ensureBlade(ServerPlayer player) {
        PlayerRpgData data = antiMagicData(player);
        if (data == null || !player.isAlive()) return;
        Item wanted = AntiMagicBlade.active(data).getItem();
        purgeContainer(player, player.containerMenu);

        Inventory inv = player.getInventory();
        int keep = -1;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (isSword(st) && (keep < 0 || (st.is(wanted) && !inv.getItem(keep).is(wanted)))) keep = i;
        }
        ItemStack carried = player.containerMenu.getCarried();
        if (keep < 0 && isSword(carried)) {
            // La está moviendo con el cursor: no se le da otra
            if (!carried.is(wanted)) player.containerMenu.setCarried(new ItemStack(wanted));
            return;
        }
        if (isSword(carried)) player.containerMenu.setCarried(ItemStack.EMPTY);
        if (keep < 0) {
            giveToHand(player, new ItemStack(wanted));
            return;
        }
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (i != keep && isSword(inv.getItem(i))) inv.setItem(i, ItemStack.EMPTY);
        }
        if (!inv.getItem(keep).is(wanted)) inv.setItem(keep, new ItemStack(wanted));
    }

    /** Entrega la espada en la mano principal (moviendo lo que hubiera ahí al inventario). */
    private static void giveToHand(ServerPlayer player, ItemStack sword) {
        ItemStack inHand = player.getMainHandItem();
        if (inHand.isEmpty()) {
            player.setItemInHand(InteractionHand.MAIN_HAND, sword);
        } else if (!player.getInventory().add(sword)) {
            ItemStack displaced = inHand.copy();
            player.setItemInHand(InteractionHand.MAIN_HAND, sword);
            if (!player.getInventory().add(displaced)) {
                player.drop(displaced, false);
            }
        }
    }

    /** "Hechizo" del Grimorio Antimagia: guarda la espada actual y saca {@code blade} en la mano. */
    public static void drawBlade(ServerPlayer player, AntiMagicBlade blade, CastSource castSource) {
        PlayerRpgData data = antiMagicData(player);
        if (data == null || !data.isGrimoireSummoned() || !blade.isUnlocked(data)) return;
        data.setActiveAntiMagicBlade(blade.getId());
        ensureBlade(player);

        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (i != inv.selected && isSword(inv.getItem(i))) {
                ItemStack sword = inv.getItem(i);
                inv.setItem(i, inv.getItem(inv.selected));
                inv.setItem(inv.selected, sword);
                break;
            }
        }
        // Todas las páginas comparten enfriamiento: no se puede alternar sin parar entre espadas
        for (AntiMagicBlade other : AntiMagicBlade.values()) {
            if (other != blade) MagicHelper.MAGIC_MANAGER.addCooldown(player, other.getSpell(), castSource);
        }
        // La rueda muestra las técnicas de la hoja nueva
        io.redspace.ironsspellbooks.api.util.Utils.setPlayerSpellbookStack(player,
                GrimoireElementHelper.buildGrimoireStack(player, data));
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,
                new io.redspace.ironsspellbooks.network.EquipmentChangedPacket());
        ModNetworking.syncToPlayer(player);

        com.pablo.tenseicraft.court.CourtProgress.tryPassInitiation(player);

        ServerLevel level = player.serverLevel();
        SpawnVfx3dPayload.sendSpellNullify(level, player.getX(), player.getY() + 1.0, player.getZ(), 1.1F, 16);
        level.playSound(null, player.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.5F,
                blade == AntiMagicBlade.SWIFT ? 1.5F : blade == AntiMagicBlade.BREAKER ? 0.8F : 0.5F);
        player.displayClientMessage(Component.translatable("tenseicraft.antimagic.drawn",
                new ItemStack(blade.getItem()).getHoverName()).withStyle(ChatFormatting.GRAY), true);
    }

    /**
     * Agachado + [X]: saca la siguiente espada desbloqueada del grimorio (mismo efecto que su página).
     * Devuelve false si no hay otra espada a la que cambiar, para que la tecla guarde el grimorio como siempre.
     */
    public static boolean cycleBlade(ServerPlayer player) {
        PlayerRpgData data = antiMagicData(player);
        if (data == null || !data.isGrimoireSummoned()) return false;
        List<AntiMagicBlade> unlocked = new ArrayList<>();
        for (AntiMagicBlade b : AntiMagicBlade.values()) {
            if (b.isUnlocked(data)) unlocked.add(b);
        }
        if (unlocked.size() < 2) return false;
        AntiMagicBlade current = AntiMagicBlade.active(data);
        AntiMagicBlade held = AntiMagicBlade.of(player.getMainHandItem());
        if (held != null) current = held;
        AntiMagicBlade next = unlocked.get((Math.max(0, unlocked.indexOf(current)) + 1) % unlocked.size());
        MagicData magic = MagicData.getPlayerMagicData(player);
        if (magic.getPlayerCooldowns().isOnCooldown(next.getSpell())) {
            player.displayClientMessage(Component.translatable("tenseicraft.antimagic.draw.cooldown")
                    .withStyle(ChatFormatting.DARK_GRAY), true);
            return true;
        }
        drawBlade(player, next, CastSource.SPELLBOOK);
        MagicHelper.MAGIC_MANAGER.addCooldown(player, next.getSpell(), CastSource.SPELLBOOK);
        return true;
    }

    /** Retira toda espada del grimorio que el jugador lleve encima o tenga en el contenedor abierto. */
    public static void removeSwords(ServerPlayer player) {
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (isSword(inv.getItem(i))) inv.setItem(i, ItemStack.EMPTY);
        }
        if (isSword(player.containerMenu.getCarried())) player.containerMenu.setCarried(ItemStack.EMPTY);
        purgeContainer(player, player.containerMenu);
        if (isInBlackForm(player)) {
            endBlackForm(player);
        }
    }

    private static void purgeContainer(ServerPlayer player, AbstractContainerMenu menu) {
        if (menu == player.inventoryMenu) return;
        for (Slot slot : menu.slots) {
            if (slot.container != player.getInventory() && isSword(slot.getItem())) slot.set(ItemStack.EMPTY);
        }
    }
}
