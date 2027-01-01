package com.pablo.tenseicraft.superform;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.magic.spiritual.SpiritualAttributes;
import com.pablo.tenseicraft.magic.court.AbstractCourtSpell;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import io.redspace.ironsspellbooks.api.config.DefaultConfig;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.magic.SpellSelectionManager;
import io.redspace.ironsspellbooks.api.registry.SchoolRegistry;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import io.redspace.ironsspellbooks.api.spells.CastType;
import io.redspace.ironsspellbooks.api.spells.SpellData;
import io.redspace.ironsspellbooks.api.spells.SpellRarity;
import io.redspace.ironsspellbooks.damage.DamageSources;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Técnicas sagradas de la Forma Super: solo aparecen en la rueda de hechizos (y solo responden) mientras dura.
 * Su daño sale del mejor de los dos poderes del jugador, el físico o el mágico, para que sirvan a cualquier clase.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class SuperFormSpells {

    public static final DeferredRegister<AbstractSpell> SPELLS =
            DeferredRegister.create(SpellRegistry.SPELL_REGISTRY_KEY, TenseiCraftMod.MOD_ID);

    private static final String PREFIX = "super_";
    private static final String SLOT = "tenseicraft_super";

    public static final DeferredHolder<AbstractSpell, AbstractSpell> LIGHT_LANCE =
            SPELLS.register(PREFIX + "light_lance", LightLance::new);
    public static final DeferredHolder<AbstractSpell, AbstractSpell> HOLY_JUDGEMENT =
            SPELLS.register(PREFIX + "holy_judgement", HolyJudgement::new);

    /** Juicios marcados en el suelo que todavía no cayeron. */
    private record PendingJudgement(ServerLevel level, ServerPlayer caster, Vec3 center, float damage, long strikeAt) {}
    private static final List<PendingJudgement> PENDING = new ArrayList<>();

    private SuperFormSpells() {}

    public static boolean isSuperSpellId(String spellId) {
        return spellId != null && spellId.startsWith(TenseiCraftMod.MOD_ID + ":" + PREFIX);
    }

    @SubscribeEvent
    public static void onSelection(SpellSelectionManager.SpellSelectionEvent event) {
        if (!SuperForm.isActive(event.getEntity())) return;
        event.addSelectionOption(new SpellData(LIGHT_LANCE.get(), 1), SLOT, 0);
        event.addSelectionOption(new SpellData(HOLY_JUDGEMENT.get(), 1), SLOT, 1);
    }

    /** Poder base: el mayor entre el golpe físico y el poder espiritual. */
    private static float basePower(LivingEntity caster) {
        double physical = caster.getAttributeValue(Attributes.ATTACK_DAMAGE);
        var spiritual = caster.getAttribute(SpiritualAttributes.SPIRITUAL_SPELL_POWER);
        return (float) Math.max(physical, spiritual == null ? 0.0D : spiritual.getValue() * 8.0D);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (PENDING.isEmpty()) return;
        List<PendingJudgement> due = new ArrayList<>();
        PENDING.removeIf(p -> {
            if (p.level().getGameTime() < p.strikeAt()) return false;
            due.add(p);
            return true;
        });
        for (PendingJudgement p : due) HolyJudgement.strike(p);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        PENDING.clear();
    }

    // ================================================================== base

    private abstract static class SuperSpell extends AbstractSpell {
        private final ResourceLocation id;
        private final DefaultConfig config;
        private final String name;

        SuperSpell(String name, int mana, double cooldownSeconds) {
            this.name = name;
            this.id = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, PREFIX + name);
            this.config = new DefaultConfig().setMinRarity(SpellRarity.LEGENDARY)
                    .setSchoolResource(SchoolRegistry.HOLY_RESOURCE).setMaxLevel(1)
                    .setCooldownSeconds(cooldownSeconds).build();
            this.baseManaCost = mana;
            this.manaCostPerLevel = 0;
            this.baseSpellPower = 1;
            this.spellPowerPerLevel = 0;
            this.castTime = 0;
        }

        abstract float damage(LivingEntity caster);

        abstract void cast(ServerLevel level, ServerPlayer player);

        @Override public ResourceLocation getSpellResource() { return id; }
        @Override public DefaultConfig getDefaultConfig() { return config; }
        @Override public CastType getCastType() { return CastType.INSTANT; }
        @Override public boolean allowLooting() { return false; }
        @Override public boolean allowCrafting() { return false; }

        @Override
        public boolean checkPreCastConditions(Level level, int spellLevel, LivingEntity entity, MagicData magicData) {
            return entity instanceof Player p && SuperForm.isActive(p)
                    && super.checkPreCastConditions(level, spellLevel, entity, magicData);
        }

        @Override
        public void onCast(Level level, int spellLevel, LivingEntity caster, CastSource source, MagicData magicData) {
            if (caster instanceof ServerPlayer p) cast(p.serverLevel(), p);
            super.onCast(level, spellLevel, caster, source, magicData);
        }

        @Override
        public List<MutableComponent> getUniqueInfo(int spellLevel, LivingEntity caster) {
            List<MutableComponent> info = new ArrayList<>();
            if (caster != null) {
                info.add(Component.translatable("ui.tenseicraft.spell_info.damage",
                        String.format(Locale.ROOT, "%.1f", damage(caster))));
            }
            info.add(Component.translatable("tenseicraft.super.spell." + name + ".effect").withStyle(ChatFormatting.GOLD));
            return info;
        }
    }

    // ================================================================== Lanza de Luz

    /** Atraviesa en línea recta a todos los enemigos hasta el primer muro. */
    private static final class LightLance extends SuperSpell {
        private static final double RANGE = 18.0D;
        private static final double WIDTH = 1.4D;

        LightLance() { super("light_lance", 30, 8.0D); }

        @Override float damage(LivingEntity caster) { return basePower(caster) * 1.5F; }

        @Override
        void cast(ServerLevel level, ServerPlayer p) {
            Vec3 from = p.getEyePosition();
            Vec3 dir = p.getLookAngle();
            HitResult wall = level.clip(new ClipContext(from, from.add(dir.scale(RANGE)),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            double length = wall.getLocation().distanceTo(from);
            Vec3 to = from.add(dir.scale(length));
            for (double d = 0.8D; d < length; d += 0.45D) {
                Vec3 at = from.add(dir.scale(d));
                level.sendParticles(ParticleTypes.END_ROD, at.x, at.y - 0.25D, at.z, 2, 0.06D, 0.06D, 0.06D, 0.01D);
            }
            SpawnVfx3dPayload.sendCastSeal(level, p.getX(), p.getEyeY() - 0.12D, p.getZ(), p.getYRot(), p.getXRot(),
                    SuperForm.GOLD, 1.2F, 18);
            SpawnVfx3dPayload.sendImpactCross(level, to.x, to.y, to.z, p.getYRot(), p.getXRot(), SuperForm.GOLD, 1.8F, 16);
            level.playSound(null, p.blockPosition(), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.PLAYERS, 0.8F, 1.7F);

            float dmg = damage(p);
            for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(WIDTH + 1.0D),
                    e -> AbstractCourtSpell.canHarm(p, e))) {
                if (target.getBoundingBox().inflate(WIDTH * 0.5D).clip(from, to).isEmpty()
                        && !target.getBoundingBox().inflate(WIDTH * 0.5D).contains(from)) continue;
                DamageSources.applyDamage(target, dmg, getDamageSource(p));
            }
        }
    }

    // ================================================================== Juicio Sagrado

    /** Marca un círculo donde apunta el jugador; un segundo después cae una columna de luz. */
    private static final class HolyJudgement extends SuperSpell {
        private static final float RANGE = 20.0F;
        private static final double RADIUS = 5.0D;
        private static final int DELAY = 20;

        HolyJudgement() { super("holy_judgement", 60, 20.0D); }

        @Override float damage(LivingEntity caster) { return basePower(caster) * 2.2F; }

        @Override
        void cast(ServerLevel level, ServerPlayer p) {
            HitResult hit = AbstractCourtSpell.raycast(level, p, RANGE);
            Vec3 aim = hit.getLocation();
            // Baja hasta el suelo para que la marca no quede en el aire
            HitResult ground = level.clip(new ClipContext(aim.add(0, 0.5D, 0), aim.subtract(0, 16.0D, 0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            Vec3 c = ground.getType() == HitResult.Type.MISS ? aim : ground.getLocation();
            SpawnVfx3dPayload.sendMagicCircle(level, c.x, c.y + 0.06D, c.z, 0.0F, 90.0F, SuperForm.GOLD, (float) RADIUS, DELAY + 8);
            level.playSound(null, c.x, c.y, c.z, SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.2F, 1.5F);
            PENDING.add(new PendingJudgement(level, p, c, damage(p), level.getGameTime() + DELAY));
        }

        static void strike(PendingJudgement j) {
            ServerPlayer p = j.caster();
            if (p.hasDisconnected() || p.serverLevel() != j.level()) return;
            ServerLevel level = j.level();
            Vec3 c = j.center();
            SpawnVfx3dPayload.sendPillar(level, c.x, c.y, c.z, SuperForm.GOLD, 3.2F, 30);
            SpawnVfx3dPayload.sendShockwave(level, c.x, c.y + 0.2D, c.z, SuperForm.GOLD, (float) RADIUS * 1.2F, 20);
            level.sendParticles(ParticleTypes.END_ROD, c.x, c.y + 1.0D, c.z, 60, RADIUS * 0.4D, 1.0D, RADIUS * 0.4D, 0.12D);
            level.playSound(null, c.x, c.y, c.z, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 1.2F, 1.4F);
            for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
                    new AABB(c, c).inflate(RADIUS, 4.0D, RADIUS), e -> AbstractCourtSpell.canHarm(p, e))) {
                double dx = target.getX() - c.x, dz = target.getZ() - c.z;
                if (dx * dx + dz * dz > RADIUS * RADIUS) continue;
                if (DamageSources.applyDamage(target, j.damage(), HOLY_JUDGEMENT.get().getDamageSource(p))) {
                    target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 100, 0));
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1));
                }
            }
        }
    }
}
