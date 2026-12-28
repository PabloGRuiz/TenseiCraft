package com.pablo.tenseicraft.skills;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.magic.court.AbstractCourtSpell;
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
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Habilidades activas de las Sendas como hechizos de Iron's: aparecen en la rueda de hechizos (sin grimorio),
 * gastan maná y tienen enfriamiento. El nivel del hechizo es el nivel del nodo en el árbol (I a III).
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class SendaSpells {

    public static final DeferredRegister<AbstractSpell> SPELLS =
            DeferredRegister.create(SpellRegistry.SPELL_REGISTRY_KEY, TenseiCraftMod.MOD_ID);

    private static final String SLOT = "tenseicraft_senda";
    private static final List<SkillNode> ACTIVES = new ArrayList<>();
    private static final java.util.Map<SkillNode, DeferredHolder<AbstractSpell, ? extends AbstractSpell>> BY_NODE =
            new java.util.EnumMap<>(SkillNode.class);

    // ----- Sanador
    public static final DeferredHolder<AbstractSpell, AbstractSpell> HEALING_TOUCH = reg(SkillNode.HEALING_TOUCH, HealingTouch::new);
    public static final DeferredHolder<AbstractSpell, AbstractSpell> PURIFY = reg(SkillNode.PURIFY, Purify::new);
    public static final DeferredHolder<AbstractSpell, AbstractSpell> REGEN_AURA = reg(SkillNode.REGEN_AURA, RegenAura::new);
    public static final DeferredHolder<AbstractSpell, AbstractSpell> LIGHT_SHIELD = reg(SkillNode.LIGHT_SHIELD, LightShield::new);
    // ----- Guerrero
    public static final DeferredHolder<AbstractSpell, AbstractSpell> SHADOW_VEIL = reg(SkillNode.SHADOW_VEIL, ShadowVeil::new);
    public static final DeferredHolder<AbstractSpell, AbstractSpell> EXECUTIONER = reg(SkillNode.EXECUTIONER, Executioner::new);
    public static final DeferredHolder<AbstractSpell, AbstractSpell> WHIRLWIND = reg(SkillNode.WHIRLWIND, Whirlwind::new);
    public static final DeferredHolder<AbstractSpell, AbstractSpell> CHARGE = reg(SkillNode.CHARGE, Charge::new);
    // ----- Guardián
    public static final DeferredHolder<AbstractSpell, AbstractSpell> TAUNT = reg(SkillNode.TAUNT, Taunt::new);
    public static final DeferredHolder<AbstractSpell, AbstractSpell> SHIELD_WALL = reg(SkillNode.SHIELD_WALL, ShieldWall::new);
    public static final DeferredHolder<AbstractSpell, AbstractSpell> INTERCEPT = reg(SkillNode.INTERCEPT, Intercept::new);
    public static final DeferredHolder<AbstractSpell, AbstractSpell> BASTION = reg(SkillNode.BASTION, Bastion::new);
    // ----- Habilidad Única: Soberano del Abismo (Depredador del Vacío en rango A)
    public static final DeferredHolder<AbstractSpell, AbstractSpell> ABYSS_SOVEREIGN =
            SPELLS.register("unique_abyss_sovereign", AbyssSovereign::new);

    private SendaSpells() {}

    private static DeferredHolder<AbstractSpell, AbstractSpell> reg(SkillNode node, Supplier<AbstractSpell> factory) {
        DeferredHolder<AbstractSpell, AbstractSpell> h = SPELLS.register("senda_" + node.getId(), factory);
        ACTIVES.add(node);
        BY_NODE.put(node, h);
        return h;
    }

    // ----- refresco diferido de la rueda (tras reaparecer, cambiar de dimensión o entrar)
    private static final java.util.Map<java.util.UUID, Long> PENDING_REFRESH = new java.util.concurrent.ConcurrentHashMap<>();

    /** Vuelve a sincronizar los datos y a armar la rueda dentro de unos ticks. */
    public static void scheduleWheelRefresh(ServerPlayer p, int delayTicks) {
        PENDING_REFRESH.put(p.getUUID(), p.server.getTickCount() + (long) delayTicks);
    }

    @SubscribeEvent
    public static void onServerTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        if (PENDING_REFRESH.isEmpty()) return;
        long t = event.getServer().getTickCount();
        PENDING_REFRESH.entrySet().removeIf(e -> {
            if (e.getValue() > t) return false;
            ServerPlayer p = event.getServer().getPlayerList().getPlayer(e.getKey());
            if (p != null) {
                com.pablo.tenseicraft.network.ModNetworking.syncToPlayer(p);
                SkillTree.refreshSpellWheel(p);
            }
            return true;
        });
    }

    /** Devuelve todas las activas desbloqueadas de Senda y Habilidad Única (sin filtrar, para el selector). */
    public static List<AbstractSpell> collectAllUnlockedSendaAndUniqueSpells(PlayerRpgData d) {
        List<AbstractSpell> list = new ArrayList<>();
        if (d == null) return list;
        if (SkillTree.unique(d) == UniqueSkill.VOID_PREDATOR && d.getRank().getIndex() >= UniqueSkill.TIER_AWAKENED) {
            list.add(ABYSS_SOVEREIGN.get());
        }
        Senda s = SkillTree.senda(d);
        if (s != null) {
            for (SkillNode node : ACTIVES) {
                if (node.getSenda() != s) continue;
                if (SkillTree.level(d, node) > 0) {
                    list.add(BY_NODE.get(node).get());
                }
            }
        }
        return list;
    }

    /** Mete en la rueda de Iron's las activas de la Senda que el jugador ya tiene (respetando el selector de poderes). */
    @SubscribeEvent
    public static void onSelection(SpellSelectionManager.SpellSelectionEvent event) {
        Player p = event.getEntity();
        PlayerRpgData d = p.getData(ModAttachments.PLAYER_RPG_DATA);
        int idx = 0;
        if (SkillTree.unique(d) == UniqueSkill.VOID_PREDATOR && d.getRank().getIndex() >= UniqueSkill.TIER_AWAKENED) {
            AbstractSpell abyss = ABYSS_SOVEREIGN.get();
            if (!d.isWheelSpellDisabled(abyss.getSpellId())) {
                event.addSelectionOption(new SpellData(abyss, 1), SLOT, idx++);
            }
        }
        Senda s = SkillTree.senda(d);
        if (s == null) return;
        for (SkillNode node : ACTIVES) {
            if (node.getSenda() != s) continue;
            int lv = SkillTree.level(d, node);
            if (lv <= 0) continue;
            AbstractSpell spell = BY_NODE.get(node).get();
            if (!d.isWheelSpellDisabled(spell.getSpellId())) {
                event.addSelectionOption(new SpellData(spell, lv), SLOT, idx++);
            }
        }
    }

    // ================================================================== base

    /** Base de una activa de Senda. */
    public abstract static class SendaSpell extends AbstractSpell {
        protected final SkillNode node;
        private final ResourceLocation id;
        private final DefaultConfig config;

        protected SendaSpell(SkillNode node, ResourceLocation school, int mana, double cooldownSeconds) {
            this.node = node;
            this.id = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "senda_" + node.getId());
            this.config = new DefaultConfig()
                    .setMinRarity(SpellRarity.COMMON)
                    .setSchoolResource(school)
                    .setMaxLevel(3)
                    .setCooldownSeconds(cooldownSeconds)
                    .build();
            this.baseManaCost = mana;
            this.manaCostPerLevel = 0;
            this.baseSpellPower = 1;
            this.spellPowerPerLevel = 0;
            this.castTime = 0;
        }

        @Override public ResourceLocation getSpellResource() { return id; }
        @Override public DefaultConfig getDefaultConfig() { return config; }
        @Override public CastType getCastType() { return CastType.INSTANT; }
        @Override public boolean allowLooting() { return false; }
        @Override public boolean allowCrafting() { return false; }

        @Override
        public boolean checkPreCastConditions(Level level, int spellLevel, LivingEntity entity, MagicData magicData) {
            if (entity instanceof ServerPlayer p && !canCast(p, spellLevel)) return false;
            return super.checkPreCastConditions(level, spellLevel, entity, magicData);
        }

        /** Comprobación previa en servidor (sin gastar maná). */
        protected boolean canCast(ServerPlayer p, int lv) {
            return true;
        }

        @Override
        public void onCast(Level level, int spellLevel, LivingEntity caster, CastSource source, MagicData magicData) {
            if (caster instanceof ServerPlayer p) cast(p, Math.max(1, Math.min(3, spellLevel)));
            super.onCast(level, spellLevel, caster, source, magicData);
        }

        protected abstract void cast(ServerPlayer p, int lv);

        @Override
        public List<MutableComponent> getUniqueInfo(int spellLevel, LivingEntity caster) {
            return List.of(Component.translatable(node.key("lvl" + Math.max(1, Math.min(3, spellLevel))))
                    .withStyle(ChatFormatting.GRAY));
        }

        protected static void fail(ServerPlayer p, String key) {
            p.displayClientMessage(Component.translatable("tenseicraft.senda.fail." + key).withStyle(ChatFormatting.RED), true);
        }

        protected static void sound(ServerPlayer p, net.minecraft.sounds.SoundEvent s, float pitch) {
            p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), s, SoundSource.PLAYERS, 1.0F, pitch);
        }

        @Nullable
        protected static LivingEntity enemyInSight(ServerPlayer p, float range) {
            HitResult hit = AbstractCourtSpell.raycast(p.level(), p, range);
            if (hit instanceof EntityHitResult ehr && ehr.getEntity() instanceof LivingEntity le
                    && AbstractCourtSpell.canHarm(p, le)) return le;
            return null;
        }
    }

    // ================================================================== Sanador

    static final class HealingTouch extends SendaSpell {
        HealingTouch() { super(SkillNode.HEALING_TOUCH, SchoolRegistry.HOLY_RESOURCE, 25, 8); }

        @Override
        protected void cast(ServerPlayer p, int lv) {
            LivingEntity t = SendaEffects.supportTarget(p, 16, true);
            if (t == null) return;
            SendaEffects.heal(p, t, 3.0F + 3.0F * lv);
            sound(p, SoundEvents.AMETHYST_BLOCK_CHIME, 1.4F);
            p.serverLevel().sendParticles(ParticleTypes.HAPPY_VILLAGER, t.getX(), t.getY() + 1, t.getZ(), 12, 0.4, 0.5, 0.4, 0.0);
        }
    }

    static final class Purify extends SendaSpell {
        Purify() { super(SkillNode.PURIFY, SchoolRegistry.HOLY_RESOURCE, 30, 15); }

        private static void cleanse(LivingEntity e) {
            e.getActiveEffects().stream()
                    .filter(i -> i.getEffect().value().getCategory() == MobEffectCategory.HARMFUL)
                    .map(MobEffectInstance::getEffect).toList()
                    .forEach(e::removeEffect);
            e.clearFire();
        }

        @Override
        protected void cast(ServerPlayer p, int lv) {
            LivingEntity t = SendaEffects.supportTarget(p, 16, true);
            if (t == null) return;
            cleanse(t);
            if (lv >= 2) SendaEffects.heal(p, t, 3.0F);
            if (lv >= 3) {
                for (LivingEntity e : p.serverLevel().getEntitiesOfClass(LivingEntity.class, t.getBoundingBox().inflate(4),
                        e -> AbstractCourtSpell.isFriendly(p, e))) cleanse(e);
            }
            sound(p, SoundEvents.BREWING_STAND_BREW, 1.5F);
            p.serverLevel().sendParticles(ParticleTypes.END_ROD, t.getX(), t.getY() + 1, t.getZ(), 16, 0.4, 0.6, 0.4, 0.02);
        }
    }

    static final class RegenAura extends SendaSpell {
        RegenAura() { super(SkillNode.REGEN_AURA, SchoolRegistry.HOLY_RESOURCE, 40, 40); }

        @Override
        protected void cast(ServerPlayer p, int lv) {
            int ticks = lv == 2 ? 280 : 200;
            int amp = lv >= 3 ? 1 : 0;
            for (LivingEntity e : p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(6),
                    e -> AbstractCourtSpell.isFriendly(p, e))) {
                e.addEffect(new MobEffectInstance(MobEffects.REGENERATION, ticks, amp));
            }
            sound(p, SoundEvents.BEACON_ACTIVATE, 1.6F);
            p.serverLevel().sendParticles(ParticleTypes.COMPOSTER, p.getX(), p.getY() + 0.3, p.getZ(), 40, 3.0, 0.2, 3.0, 0.0);
        }
    }

    static final class LightShield extends SendaSpell {
        LightShield() { super(SkillNode.LIGHT_SHIELD, SchoolRegistry.HOLY_RESOURCE, 35, 30); }

        @Override
        protected void cast(ServerPlayer p, int lv) {
            LivingEntity t = SendaEffects.supportTarget(p, 16, true);
            if (t == null) return;
            t.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 300, lv - 1));
            sound(p, SoundEvents.ARMOR_EQUIP_GOLD.value(), 1.2F);
            p.serverLevel().sendParticles(ParticleTypes.WAX_ON, t.getX(), t.getY() + 1, t.getZ(), 20, 0.4, 0.6, 0.4, 0.0);
        }
    }

    // ================================================================== Guerrero

    static final class ShadowVeil extends SendaSpell {
        ShadowVeil() { super(SkillNode.SHADOW_VEIL, SchoolRegistry.ENDER_RESOURCE, 30, 30); }

        @Override
        protected void cast(ServerPlayer p, int lv) {
            int ticks = 40 + 40 * lv;
            p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, ticks, 0, false, false, true));
            p.getPersistentData().putLong(SendaEffects.TAG_VEIL_UNTIL, p.level().getGameTime() + ticks);
            SendaEffects.dropAggro(p, 32);
            sound(p, SoundEvents.ILLUSIONER_MIRROR_MOVE, 0.8F);
            p.serverLevel().sendParticles(ParticleTypes.LARGE_SMOKE, p.getX(), p.getY() + 1, p.getZ(), 24, 0.4, 0.6, 0.4, 0.02);
        }
    }

    static final class Executioner extends SendaSpell {
        Executioner() { super(SkillNode.EXECUTIONER, SchoolRegistry.ENDER_RESOURCE, 20, 10); }

        @Override
        protected void cast(ServerPlayer p, int lv) {
            p.getPersistentData().putLong(SendaEffects.TAG_EXEC_UNTIL, p.level().getGameTime() + 100);
            p.getPersistentData().putInt(SendaEffects.TAG_EXEC_LVL, lv);
            sound(p, SoundEvents.AXE_SCRAPE, 0.6F);
            p.displayClientMessage(Component.translatable("tenseicraft.senda.executioner_ready").withStyle(ChatFormatting.DARK_RED), true);
        }
    }

    static final class Whirlwind extends SendaSpell {
        Whirlwind() { super(SkillNode.WHIRLWIND, SchoolRegistry.ENDER_RESOURCE, 35, 12); }

        @Override
        protected void cast(ServerPlayer p, int lv) {
            double base = p.getAttributeValue(Attributes.ATTACK_DAMAGE);
            float dmg = (float) (base * (0.6 + 0.2 * lv));
            ServerLevel sl = p.serverLevel();
            for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(3),
                    e -> AbstractCourtSpell.canHarm(p, e) && e.distanceToSqr(p) <= 9)) {
                e.hurt(p.damageSources().playerAttack(p), dmg);
                Vec3 push = e.position().subtract(p.position()).multiply(1, 0, 1).normalize();
                e.knockback(0.6, -push.x, -push.z);
            }
            sound(p, SoundEvents.PLAYER_ATTACK_SWEEP, 0.8F);
            for (int i = 0; i < 8; i++) {
                double a = Math.PI * 2 * i / 8;
                sl.sendParticles(ParticleTypes.SWEEP_ATTACK, p.getX() + Math.cos(a) * 2, p.getY() + 1, p.getZ() + Math.sin(a) * 2, 1, 0, 0, 0, 0);
            }
        }
    }

    static final class Charge extends SendaSpell {
        Charge() { super(SkillNode.CHARGE, SchoolRegistry.ENDER_RESOURCE, 30, 15); }

        @Override
        protected boolean canCast(ServerPlayer p, int lv) {
            if (enemyInSight(p, 14) != null) return true;
            fail(p, "no_enemy");
            return false;
        }

        @Override
        protected void cast(ServerPlayer p, int lv) {
            LivingEntity t = enemyInSight(p, 14);
            if (t == null) return;
            Vec3 dir = t.position().subtract(p.position());
            double dist = dir.length();
            Vec3 stop = p.position().add(dir.normalize().scale(Math.max(0, dist - 1.4)));
            p.teleportTo(stop.x, Math.max(p.getY(), stop.y), stop.z);
            int stun = 10 + 10 * lv;
            t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, stun, 6, false, false, true));
            t.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, stun, 2, false, false, true));
            if (t instanceof Mob m) m.getNavigation().stop();
            t.hurt(p.damageSources().playerAttack(p), 4.0F);
            sound(p, SoundEvents.RAVAGER_ROAR, 1.4F);
            p.serverLevel().sendParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + 0.5, p.getZ(), 20, 0.5, 0.3, 0.5, 0.05);
        }
    }

    // ================================================================== Guardián

    static final class Taunt extends SendaSpell {
        Taunt() { super(SkillNode.TAUNT, SchoolRegistry.EVOCATION_RESOURCE, 20, 15); }

        @Override
        protected void cast(ServerPlayer p, int lv) {
            double radius = 6 + 2 * lv;
            int n = 0;
            for (Mob m : p.serverLevel().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(radius),
                    m -> AbstractCourtSpell.canHarm(p, m) && m.distanceToSqr(p) <= radius * radius)) {
                boolean boss = m.getType().is(Tags.EntityTypes.BOSSES);
                SendaEffects.taunt(p, m, boss ? 60 : 120);
                n++;
            }
            sound(p, SoundEvents.RAVAGER_ROAR, 0.9F);
            p.serverLevel().sendParticles(ParticleTypes.ANGRY_VILLAGER, p.getX(), p.getY() + 2, p.getZ(), 6, 0.4, 0.2, 0.4, 0.0);
            p.displayClientMessage(Component.translatable("tenseicraft.senda.taunt_count", n).withStyle(ChatFormatting.GOLD), true);
        }
    }

    static final class ShieldWall extends SendaSpell {
        ShieldWall() { super(SkillNode.SHIELD_WALL, SchoolRegistry.EVOCATION_RESOURCE, 25, 20); }

        @Override
        protected void cast(ServerPlayer p, int lv) {
            p.getPersistentData().putLong(SendaEffects.TAG_WALL_UNTIL, p.level().getGameTime() + 60 + 20L * lv);
            sound(p, SoundEvents.SHIELD_BLOCK, 0.7F);
            p.serverLevel().sendParticles(ParticleTypes.ENCHANTED_HIT, p.getX(), p.getY() + 1, p.getZ(), 20, 0.5, 0.6, 0.5, 0.1);
        }
    }

    static final class Intercept extends SendaSpell {
        Intercept() { super(SkillNode.INTERCEPT, SchoolRegistry.EVOCATION_RESOURCE, 30, 25); }

        @Override
        protected boolean canCast(ServerPlayer p, int lv) {
            if (SendaEffects.supportTarget(p, 16, false) != null) return true;
            fail(p, "no_ally");
            return false;
        }

        @Override
        protected void cast(ServerPlayer p, int lv) {
            LivingEntity ally = SendaEffects.supportTarget(p, 16, false);
            if (ally == null) return;
            Vec3 dir = ally.position().subtract(p.position());
            Vec3 stop = p.position().add(dir.normalize().scale(Math.max(0, dir.length() - 1.2)));
            p.teleportTo(stop.x, Math.max(p.getY(), stop.y), stop.z);
            SendaEffects.intercept(p, ally, 0.2F + 0.1F * lv, 120);
            sound(p, SoundEvents.ARMOR_EQUIP_IRON.value(), 0.8F);
            p.serverLevel().sendParticles(ParticleTypes.CRIT, ally.getX(), ally.getY() + 1, ally.getZ(), 16, 0.4, 0.5, 0.4, 0.1);
        }
    }

    static final class Bastion extends SendaSpell {
        Bastion() { super(SkillNode.BASTION, SchoolRegistry.EVOCATION_RESOURCE, 35, 40); }

        @Override
        protected void cast(ServerPlayer p, int lv) {
            int ticks = 100;
            p.getPersistentData().putLong(SendaEffects.TAG_BASTION_UNTIL, p.level().getGameTime() + ticks);
            p.getPersistentData().putFloat(SendaEffects.TAG_BASTION_PCT, 0.4F + 0.1F * lv);
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 9, false, false, true));
            sound(p, SoundEvents.ANVIL_LAND, 0.6F);
            p.serverLevel().sendParticles(ParticleTypes.EXPLOSION, p.getX(), p.getY() + 0.1, p.getZ(), 1, 0, 0, 0, 0);
        }
    }

    /** Soberano del Abismo: 20 s de transformación (fuerza, velocidad, resistencia y +30% de daño). */
    static final class AbyssSovereign extends AbstractSpell {
        private final ResourceLocation id = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "unique_abyss_sovereign");
        private final DefaultConfig config = new DefaultConfig()
                .setMinRarity(SpellRarity.LEGENDARY)
                .setSchoolResource(SchoolRegistry.ENDER_RESOURCE)
                .setMaxLevel(1)
                .setCooldownSeconds(300)
                .build();

        AbyssSovereign() {
            this.baseManaCost = 80;
            this.manaCostPerLevel = 0;
            this.baseSpellPower = 1;
            this.spellPowerPerLevel = 0;
            this.castTime = 0;
        }

        @Override public ResourceLocation getSpellResource() { return id; }
        @Override public DefaultConfig getDefaultConfig() { return config; }
        @Override public CastType getCastType() { return CastType.INSTANT; }
        @Override public boolean allowLooting() { return false; }
        @Override public boolean allowCrafting() { return false; }

        @Override
        public boolean checkPreCastConditions(Level level, int spellLevel, LivingEntity entity, MagicData magicData) {
            if (entity instanceof ServerPlayer p) {
                PlayerRpgData d = p.getData(ModAttachments.PLAYER_RPG_DATA);
                if (SkillTree.unique(d) != UniqueSkill.VOID_PREDATOR || d.getRank().getIndex() < UniqueSkill.TIER_AWAKENED) return false;
            }
            return super.checkPreCastConditions(level, spellLevel, entity, magicData);
        }

        @Override
        public void onCast(Level level, int spellLevel, LivingEntity caster, CastSource source, MagicData magicData) {
            if (caster instanceof ServerPlayer p) UniqueEffects.startSovereign(p);
            super.onCast(level, spellLevel, caster, source, magicData);
        }

        @Override
        public List<MutableComponent> getUniqueInfo(int spellLevel, LivingEntity caster) {
            return List.of(Component.translatable("spell.tenseicraft.unique_abyss_sovereign.info").withStyle(ChatFormatting.GRAY));
        }
    }
}
