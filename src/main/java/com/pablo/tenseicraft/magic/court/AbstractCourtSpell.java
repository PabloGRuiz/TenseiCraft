package com.pablo.tenseicraft.magic.court;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.StatType;
import com.pablo.tenseicraft.events.ReputationEvents;
import com.pablo.tenseicraft.init.ModParticles;
import com.pablo.tenseicraft.items.SpiritualSwordItem.BladeElement;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import com.pablo.tenseicraft.party.PartyManager;
import io.redspace.ironsspellbooks.api.config.DefaultConfig;
import io.redspace.ironsspellbooks.api.registry.SchoolRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.CastType;
import io.redspace.ironsspellbooks.api.spells.SpellRarity;
import io.redspace.ironsspellbooks.api.util.Utils;
import io.redspace.ironsspellbooks.damage.DamageSources;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Locale;

/**
 * Base común de los hechizos exclusivos de los Magos de la Corte.
 * <p>
 * Cada hechizo pertenece a la escuela de Iron's Spells que corresponde a su Elemento Espiritual
 * (ver {@code GrimoireElementHelper#isSchoolAllowed}), así el Grimorio Personal solo lo muestra
 * al mago de ese elemento y hereda el Poder Mágico de esa escuela (ej. Fire Spell Power para IGNIS).
 */
public abstract class AbstractCourtSpell extends AbstractSpell {

    /** Peso del atributo RPG Espíritu en el poder final (equivalente al de los hechizos espirituales). */
    protected static final double SPIRIT_SCALING = 0.35D;

    protected final BladeElement element;
    private final ResourceLocation spellId;
    private final DefaultConfig defaultConfig;

    protected AbstractCourtSpell(String id, BladeElement element, double cooldownSeconds) {
        this.element = element;
        this.spellId = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, id);
        this.defaultConfig = new DefaultConfig()
                .setMinRarity(SpellRarity.COMMON)
                .setSchoolResource(schoolFor(element))
                .setMaxLevel(10)
                .setCooldownSeconds(cooldownSeconds)
                .build();
        this.castTime = 0;
    }

    /** Escuela de Iron's Spells asociada a cada Elemento Espiritual (espejo de isSchoolAllowed). */
    public static ResourceLocation schoolFor(BladeElement element) {
        return switch (element) {
            case IGNIS -> SchoolRegistry.FIRE_RESOURCE;
            case FULGUR -> SchoolRegistry.LIGHTNING_RESOURCE;
            case GLACIES -> SchoolRegistry.ICE_RESOURCE;
            case UMBRA -> SchoolRegistry.ENDER_RESOURCE;
            case LUX -> SchoolRegistry.HOLY_RESOURCE;
            case NATURA -> SchoolRegistry.NATURE_RESOURCE;
            case SANGUIS -> SchoolRegistry.BLOOD_RESOURCE;
            default -> SchoolRegistry.EVOCATION_RESOURCE;
        };
    }

    public BladeElement getElement() {
        return element;
    }

    @Override
    public ResourceLocation getSpellResource() {
        return spellId;
    }

    @Override
    public DefaultConfig getDefaultConfig() {
        return defaultConfig;
    }

    @Override
    public CastType getCastType() {
        return CastType.INSTANT;
    }

    protected int color() {
        return ModParticles.getElementColorRgb(element);
    }

    // ---------------------------------------------------------------------
    // Escalado
    // ---------------------------------------------------------------------

    /** Poder del hechizo (escuela + nivel) más la contribución del atributo Espíritu del jugador. */
    protected float scaledPower(int spellLevel, LivingEntity caster) {
        return scaledPower(spellLevel, caster, SPIRIT_SCALING);
    }

    protected float scaledPower(int spellLevel, LivingEntity caster, double spiritWeight) {
        return scaledPower(spellLevel, caster, spiritWeight, true);
    }

    /** @param offensive true para daño (cuenta el stat de Daño); false para curaciones, que solo miran el Espíritu */
    protected float scaledPower(int spellLevel, LivingEntity caster, double spiritWeight, boolean offensive) {
        float power = getSpellPower(spellLevel, caster);
        if (caster instanceof Player player) {
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null) {
                power += (float) ((offensive
                        ? com.pablo.tenseicraft.data.AdaptiveDamage.offense(data, player, StatType.SPIRIT)
                        : data.getTotalStatPoints(player, StatType.SPIRIT)) * spiritWeight);
            }
        }
        return power;
    }

    protected static String fmt(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    protected MutableComponent chantLine(String chant) {
        return Component.translatable("ui.tenseicraft.technique_chant", chant);
    }

    protected MutableComponent tierLine() {
        return Component.translatable("ui.tenseicraft.tier_info",
                Component.translatable("ui.tenseicraft.tier.court_mage", Component.translatable(element.getTranslationKey())));
    }

    // ---------------------------------------------------------------------
    // Aliados / enemigos
    // ---------------------------------------------------------------------

    /** Aliado válido para hechizos de soporte: jugadores, miembros de party, mascotas y NPCs amistosos. */
    public static boolean isFriendly(LivingEntity caster, Entity other) {
        if (!(other instanceof LivingEntity living) || !living.isAlive()) return false;
        if (other == caster) return true;
        return other instanceof Player
                || PartyManager.isAllied(caster, other)
                || caster.isAlliedTo(other)
                || ReputationEvents.isFriendlyCivilianOrNpc(living);
    }

    /** Objetivo válido para daño: nunca el propio mago, aliados, NPCs amistosos ni soportes de armadura. */
    public static boolean canHarm(LivingEntity caster, Entity other) {
        if (!(other instanceof LivingEntity living) || !living.isAlive() || other == caster) return false;
        if (other instanceof ArmorStand) return false;
        if (living instanceof Player p && (p.isCreative() || p.isSpectator())) return false;
        return !PartyManager.isAllied(caster, other)
                && !caster.isAlliedTo(other)
                && !ReputationEvents.isFriendlyCivilianOrNpc(living);
    }

    protected static List<LivingEntity> enemiesAround(Level level, LivingEntity caster, Vec3 center, double radius) {
        AABB box = new AABB(center, center).inflate(radius);
        double r2 = radius * radius;
        return level.getEntitiesOfClass(LivingEntity.class, box,
                e -> canHarm(caster, e) && e.position().distanceToSqr(center) <= r2);
    }

    protected boolean hurt(LivingEntity target, float amount, LivingEntity caster) {
        return DamageSources.applyDamage(target, amount, getDamageSource(caster));
    }

    // ---------------------------------------------------------------------
    // Apuntado
    // ---------------------------------------------------------------------

    /** Raycast desde los ojos del mago (entidades y bloques) hasta {@code range} bloques. */
    public static HitResult raycast(Level level, LivingEntity caster, float range) {
        Vec3 start = caster.getEyePosition();
        Vec3 end = start.add(caster.getLookAngle().scale(range));
        return Utils.raycastForEntity(level, caster, start, end, true, 0.35F, Utils::canHitWithRaycast);
    }

    /** Punto de impacto bajo la mira (entidad o bloque), o el punto máximo del alcance si no hay nada. */
    protected static Vec3 aimPoint(Level level, LivingEntity caster, float range) {
        HitResult hit = raycast(level, caster, range);
        if (hit != null && hit.getType() != HitResult.Type.MISS) {
            return hit.getLocation();
        }
        return caster.getEyePosition().add(caster.getLookAngle().scale(range));
    }

    // ---------------------------------------------------------------------
    // VFX compartidos (motor SpawnVfx3dPayload; Antigravity puede enriquecerlos)
    // ---------------------------------------------------------------------

    /** Círculo mágico rotatorio bajo los pies + sello vertical en 1ª persona, común a todo casteo de la Corte. */
    protected void castCircle(ServerLevel level, LivingEntity caster, float scale) {
        int rgb = color();
        SpawnVfx3dPayload.sendMagicCircle(level, caster.getX(), caster.getY() + 0.08D, caster.getZ(),
                caster.getYRot(), 0.0F, rgb, Math.max(1.8F, scale * 1.25F), 26);
        SpawnVfx3dPayload.sendCastSeal(level, caster.getX(), caster.getEyeY() - 0.12D, caster.getZ(),
                caster.getYRot(), caster.getXRot(), rgb, Math.max(0.95F, scale * 0.72F), 22);
    }
}
