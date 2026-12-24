package com.pablo.tenseicraft.magic.reactions;

import com.pablo.tenseicraft.entities.GrimoireBearer;
import com.pablo.tenseicraft.entities.MagicSpellProjectileEntity;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.items.SpiritualSwordItem.BladeElement;
import com.pablo.tenseicraft.items.spirit.GnomesBastionItem;
import com.pablo.tenseicraft.items.spirit.IfritsEdgeItem;
import com.pablo.tenseicraft.items.spirit.SylphsFangItem;
import com.pablo.tenseicraft.items.spirit.UndinesGraceItem;
import com.pablo.tenseicraft.magic.court.AbstractCourtSpell;
import com.pablo.tenseicraft.magic.spiritual.SpiritualSchool;
import com.pablo.tenseicraft.network.CombatFeedbackPayload;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.SchoolType;
import io.redspace.ironsspellbooks.damage.SpellDamageSource;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Reacciones Elementales: un golpe elemental deja una marca de 6 s en la víctima; si un segundo elemento
 * compatible la alcanza antes de que caduque, la marca se consume y detona una reacción táctica.
 */
public final class ElementalReactionManager {

    public enum Element { FIRE, WIND, WATER, ICE, LIGHTNING, EARTH, LIGHT, SHADOW }

    public enum Reaction {
        FIRE_VORTEX("fire_vortex", 0xFF6622),
        OVERLOAD("overload", 0x55DDFF),
        THERMAL_SHOCK("thermal_shock", 0xFF99CC),
        VAPORIZE("vaporize", 0xCCEEFF),
        CRYSTALLIZE("crystallize", 0xEEBB44),
        ECLIPSE("eclipse", 0xCC55FF);

        private final String id;
        private final int color;

        Reaction(String id, int color) {
            this.id = id;
            this.color = color;
        }

        public String translationKey() {
            return "tenseicraft.reaction." + id;
        }

        /** Nombre corto sin códigos de color, para el texto flotante 3D. */
        public String shortKey() {
            return translationKey() + ".short";
        }

        public int color() {
            return color;
        }
    }

    public static final int MARK_TICKS = 120;
    public static final int REACTION_COOLDOWN_TICKS = 20;

    private static final String TAG_MARK = "RpgElementalMark";
    private static final String TAG_MARK_UNTIL = "RpgElementalMarkUntil";
    private static final String TAG_COOLDOWN_UNTIL = "RpgElementalReactionCooldown";

    private static final double VORTEX_RADIUS = 5.0D;
    private static final double CHAIN_RADIUS = 6.0D;
    private static final int CHAIN_TARGETS = 3;

    /** El daño en área de una reacción no marca ni detona otras reacciones. Solo se usa en el hilo del servidor. */
    private static boolean reacting = false;

    private ElementalReactionManager() {}

    // =========================================================================
    // Entrada
    // =========================================================================

    /**
     * Procesa un golpe elemental ya mitigado: detona la reacción si la marca previa es compatible, o marca a la víctima.
     *
     * @return daño extra que debe sumarse al golpe (0 si no hubo reacción o no amplifica)
     */
    public static float onElementalHit(LivingEntity victim, @Nullable LivingEntity attacker,
                                       @Nullable Element element, float damage) {
        if (reacting || element == null || damage <= 0.0F || !(victim.level() instanceof ServerLevel level)) return 0.0F;

        CompoundTag tag = victim.getPersistentData();
        long now = level.getGameTime();
        if (now >= tag.getLong(TAG_COOLDOWN_UNTIL)) {
            Element mark = getMark(victim, now);
            Reaction reaction = (mark == null) ? null : find(mark, element);
            if (reaction != null) {
                tag.remove(TAG_MARK);
                tag.remove(TAG_MARK_UNTIL);
                CombatFeedbackPayload.sendEntityMark(level, victim.getId(), "", 0);
                tag.putLong(TAG_COOLDOWN_UNTIL, now + REACTION_COOLDOWN_TICKS);
                reacting = true;
                try {
                    return detonate(level, victim, attacker, reaction, damage);
                } finally {
                    reacting = false;
                }
            }
        }
        tag.putString(TAG_MARK, element.name());
        tag.putLong(TAG_MARK_UNTIL, now + MARK_TICKS);
        CombatFeedbackPayload.sendEntityMark(level, victim.getId(), element.name().toLowerCase(Locale.ROOT), MARK_TICKS);
        return 0.0F;
    }

    @Nullable
    private static Element getMark(LivingEntity entity, long now) {
        CompoundTag tag = entity.getPersistentData();
        if (now >= tag.getLong(TAG_MARK_UNTIL)) return null;
        String name = tag.getString(TAG_MARK);
        for (Element element : Element.values()) {
            if (element.name().equals(name)) return element;
        }
        return null;
    }

    @Nullable
    private static Reaction find(Element a, Element b) {
        if (isPair(a, b, Element.FIRE, Element.WIND)) return Reaction.FIRE_VORTEX;
        if (isPair(a, b, Element.WATER, Element.LIGHTNING)
                || isPair(a, b, Element.ICE, Element.LIGHTNING)) return Reaction.OVERLOAD;
        if (isPair(a, b, Element.FIRE, Element.ICE)) return Reaction.THERMAL_SHOCK;
        if (isPair(a, b, Element.FIRE, Element.WATER)) return Reaction.VAPORIZE;
        if (isPair(a, b, Element.LIGHT, Element.SHADOW)) return Reaction.ECLIPSE;
        if ((a == Element.EARTH && isCrystallizable(b))
                || (b == Element.EARTH && isCrystallizable(a))) return Reaction.CRYSTALLIZE;
        return null;
    }

    private static boolean isPair(Element a, Element b, Element x, Element y) {
        return (a == x && b == y) || (a == y && b == x);
    }

    private static boolean isCrystallizable(Element e) {
        return e == Element.FIRE || e == Element.WATER || e == Element.ICE || e == Element.LIGHTNING;
    }

    // =========================================================================
    // Detonación
    // =========================================================================

    private static float detonate(ServerLevel level, LivingEntity victim, @Nullable LivingEntity attacker,
                                  Reaction reaction, float damage) {
        double x = victim.getX();
        double y = victim.getY() + victim.getBbHeight() * 0.5D;
        double z = victim.getZ();
        float bonus = 0.0F;

        switch (reaction) {
            case FIRE_VORTEX -> {
                float area = clamp(damage * 0.50F, 4.0F, 40.0F);
                bonus = clamp(damage * 0.25F, 2.0F, 30.0F);
                victim.igniteForSeconds(5.0F);
                for (LivingEntity other : enemiesNear(level, victim, attacker, VORTEX_RADIUS)) {
                    reactionHurt(level, attacker, other, area);
                    other.igniteForSeconds(5.0F);
                }
                SpawnVfx3dPayload.sendReactionVortex(level, x, victim.getY(), z, 0xFF6622, 4.5F, 24);
                play(level, victim, SoundEvents.FIRECHARGE_USE, 0.8F);
            }
            case OVERLOAD -> {
                float chain = clamp(damage * 0.45F, 3.0F, 35.0F);
                victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 3));
                enemiesNear(level, victim, attacker, CHAIN_RADIUS).stream()
                        .sorted(Comparator.comparingDouble(victim::distanceToSqr))
                        .limit(CHAIN_TARGETS)
                        .forEach(other -> {
                            reactionHurt(level, attacker, other, chain);
                            other.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 3));
                            SpawnVfx3dPayload.sendReactionBurst(level, other.getX(),
                                    other.getY() + other.getBbHeight() * 0.5D, other.getZ(), 0x55DDFF, 1.6F, 14);
                        });
                SpawnVfx3dPayload.sendReactionBurst(level, x, y, z, 0x55DDFF, 3.8F, 20);
                play(level, victim, SoundEvents.LIGHTNING_BOLT_IMPACT, 1.4F);
            }
            case THERMAL_SHOCK -> {
                bonus = Math.min(damage * 0.45F, 60.0F);
                SpawnVfx3dPayload.sendReactionBurst(level, x, y, z, 0xFF99CC, 3.5F, 20);
                play(level, victim, SoundEvents.GENERIC_EXPLODE.value(), 1.3F);
            }
            case VAPORIZE -> {
                bonus = Math.min(damage * 0.35F, 50.0F);
                victim.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0));
                victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1));
                SpawnVfx3dPayload.sendReactionBurst(level, x, y, z, 0xCCEEFF, 3.2F, 18);
                play(level, victim, SoundEvents.FIRE_EXTINGUISH, 0.9F);
            }
            case CRYSTALLIZE -> {
                if (attacker != null) {
                    attacker.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 120, 1));
                }
                SpawnVfx3dPayload.sendReactionBurst(level, x, y, z, 0xEEBB44, 2.5F, 18);
                play(level, victim, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0F);
            }
            case ECLIPSE -> {
                // Se suma al daño ya mitigado, así que atraviesa armadura y resistencias
                bonus = clamp(damage * 0.40F, 4.0F, 50.0F);
                victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 0));
                SpawnVfx3dPayload.sendReactionBurst(level, x, y, z, 0xCC55FF, 4.0F, 22);
                play(level, victim, SoundEvents.WARDEN_SONIC_BOOM, 1.5F);
            }
        }

        // El texto se resuelve en el servidor: en un mundo de un jugador sale en el idioma del cliente,
        // en un servidor dedicado en inglés (el contrato del paquete solo admite texto plano)
        CombatFeedbackPayload.sendFloatingText(level, x, victim.getY() + victim.getBbHeight() + 0.4D, z,
                Component.translatable(reaction.shortKey()).getString(), reaction.color(), 1.5F);
        if (attacker instanceof ServerPlayer player) {
            player.displayClientMessage(Component.translatable(reaction.translationKey()), true);
            CombatFeedbackPayload.sendCameraShake(player, 0.55F, 10);
            CombatFeedbackPayload.sendScreenFlash(player, reaction.color(), 0.32F, 10);
        }
        return bonus;
    }

    private static List<LivingEntity> enemiesNear(ServerLevel level, LivingEntity center,
                                                  @Nullable LivingEntity attacker, double radius) {
        return level.getEntitiesOfClass(LivingEntity.class, center.getBoundingBox().inflate(radius),
                e -> e != center && e.isAlive() && e.distanceToSqr(center) <= radius * radius
                        && canReach(attacker, center, e));
    }

    private static boolean canReach(@Nullable LivingEntity attacker, LivingEntity center, LivingEntity other) {
        // Sin atacante conocido solo se propaga entre monstruos
        if (attacker == null) return center instanceof Enemy && other instanceof Enemy;
        if (attacker instanceof Enemy && other instanceof Enemy) return false;
        return AbstractCourtSpell.canHarm(attacker, other);
    }

    private static void reactionHurt(ServerLevel level, @Nullable LivingEntity attacker, LivingEntity target, float amount) {
        DamageSource source = (attacker != null)
                ? level.damageSources().indirectMagic(attacker, attacker)
                : level.damageSources().magic();
        // No gasta la invulnerabilidad del objetivo: el hechizo en área que detonó la reacción aún puede golpearlo
        int invulnerable = target.invulnerableTime;
        target.invulnerableTime = 0;
        target.hurt(source, amount);
        target.invulnerableTime = invulnerable;
    }

    private static void play(ServerLevel level, LivingEntity at, SoundEvent sound, float pitch) {
        level.playSound(null, at.getX(), at.getY(), at.getZ(), sound, SoundSource.PLAYERS, 1.0F, pitch);
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    // =========================================================================
    // Elemento de cada fuente de daño
    // =========================================================================

    @Nullable
    public static Element resolveElement(DamageSource source) {
        LivingEntity attacker = source.getEntity() instanceof LivingEntity living ? living : null;

        if (source instanceof SpellDamageSource spellSource) {
            return fromSpell(spellSource.spell(), attacker);
        }
        if (source.getDirectEntity() instanceof MagicSpellProjectileEntity orb) {
            return orb.getSpellType() == MagicSpellProjectileEntity.SpellType.ELEMENTAL_BALL
                    ? fromBlade(BladeElement.byId(orb.getElementName())) : null;
        }
        // Golpes cuerpo a cuerpo y técnicas cuyo origen directo es el propio atacante
        if (attacker == null || source.getDirectEntity() != attacker || source.is(DamageTypes.THORNS)) return null;
        Element weapon = fromWeapon(attacker.getMainHandItem());
        if (weapon != null || !source.is(DamageTypes.INDIRECT_MAGIC)) return weapon;
        Element offhand = fromWeapon(attacker.getOffhandItem());
        if (offhand != null) return offhand;
        return attacker instanceof GrimoireBearer mage ? fromBlade(mage.getGrimoireElement()) : null;
    }

    @Nullable
    private static Element fromSpell(@Nullable AbstractSpell spell, @Nullable LivingEntity caster) {
        if (spell == null) return null;
        if (spell instanceof AbstractCourtSpell court) return fromBlade(court.getElement());
        if ("gust".equals(spell.getSpellResource().getPath())) return Element.WIND;
        SchoolType school = spell.getSchoolType();
        if (school == null) return null;
        if (SpiritualSchool.SPIRITUAL_RESOURCE.equals(school.getId())) {
            if (caster == null) return null;
            Element main = fromWeapon(caster.getMainHandItem());
            return main != null ? main : fromWeapon(caster.getOffhandItem());
        }
        return switch (school.getId().getPath().toLowerCase(Locale.ROOT)) {
            case "fire" -> Element.FIRE;
            case "ice" -> Element.ICE;
            case "lightning" -> Element.LIGHTNING;
            case "holy" -> Element.LIGHT;
            case "ender", "eldritch" -> Element.SHADOW;
            case "nature", "earth", "geo" -> Element.EARTH;
            // Escuelas de complementos de Iron's Spells
            case "water", "aqua", "hydro" -> Element.WATER;
            case "wind", "air", "aero" -> Element.WIND;
            default -> null;
        };
    }

    @Nullable
    private static Element fromWeapon(ItemStack stack) {
        Item item = stack.getItem();
        if (item instanceof SylphsFangItem) return Element.WIND;
        if (item instanceof IfritsEdgeItem) return Element.FIRE;
        if (item instanceof UndinesGraceItem) return Element.WATER;
        if (item instanceof GnomesBastionItem) return Element.EARTH;
        return item instanceof SpiritualSwordItem ? fromBlade(SpiritualSwordItem.getBladeElement(stack)) : null;
    }

    @Nullable
    private static Element fromBlade(@Nullable BladeElement element) {
        if (element == null) return null;
        return switch (element) {
            case IGNIS -> Element.FIRE;
            case FULGUR -> Element.LIGHTNING;
            case GLACIES -> Element.ICE;
            case UMBRA -> Element.SHADOW;
            case LUX -> Element.LIGHT;
            case NATURA -> Element.EARTH;
            default -> null; // Sangre y Arcano no participan en reacciones
        };
    }
}
