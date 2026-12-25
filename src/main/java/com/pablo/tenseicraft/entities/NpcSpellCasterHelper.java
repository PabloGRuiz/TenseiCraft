package com.pablo.tenseicraft.entities;

import com.pablo.tenseicraft.init.ModParticles;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.items.SpiritualSwordItem.BladeElement;
import com.pablo.tenseicraft.items.SpiritualSwordItem.BladeStyle;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.magic.GrimoireElementHelper;
import com.pablo.tenseicraft.network.SpawnLodestoneVfxPayload;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

/**
 * Utilidades compartidas para Magos de la Corte, Segadores Espirituales y Forajidos:
 * - Selección aleatoria de Elemento Espiritual, sombreros de mago de ISB y pools de hechizos.
 * - Creación de Espadas Espirituales (selladas o despertadas con Primera Liberación).
 * - Lanzamiento seguro de hechizos de ISB con partículas elementales y respaldo de proyectil.
 */
public final class NpcSpellCasterHelper {

    private static final String[] GENERAL_ISB_HATS = {
            "wizard_hat",
            "wandering_magician_helmet",
            "archevoker_helmet",
            "pyromancer_helmet",
            "cryomancer_helmet",
            "electromancer_helmet",
            "priest_helmet",
            "cultist_helmet",
            "plagued_helmet"
    };

    private static final String[] OUTLAW_DARK_HATS = {
            "netherite_mage_helmet",
            "shadowwalker_helmet",
            "cultist_helmet",
            "pyromancer_helmet",
            "cryomancer_helmet",
            "archevoker_helmet"
    };

    private NpcSpellCasterHelper() {}

    public static BladeElement pickRandomElement(RandomSource rand) {
        BladeElement[] pool = BladeElement.ACTIVE_ELEMENTS;
        return pool[rand.nextInt(pool.length)];
    }

    public static ItemStack pickWizardHatForElement(BladeElement element, RandomSource rand, boolean darkOutlawBias) {
        String id;
        if (darkOutlawBias) {
            if (rand.nextFloat() < 0.55F && element != null) {
                id = switch (element) {
                    case IGNIS -> "pyromancer_helmet";
                    case GLACIES -> "cryomancer_helmet";
                    case UMBRA, SANGUIS -> "cultist_helmet";
                    default -> OUTLAW_DARK_HATS[rand.nextInt(OUTLAW_DARK_HATS.length)];
                };
            } else {
                id = OUTLAW_DARK_HATS[rand.nextInt(OUTLAW_DARK_HATS.length)];
            }
        } else if (rand.nextFloat() < 0.65F && element != null) {
            id = switch (element) {
                case IGNIS -> "pyromancer_helmet";
                case GLACIES -> "cryomancer_helmet";
                case FULGUR -> "electromancer_helmet";
                case UMBRA, SANGUIS -> "cultist_helmet";
                case ARCANA -> "archevoker_helmet";
                case NATURA -> "plagued_helmet";
                case LUX -> "priest_helmet";
                default -> "wizard_hat";
            };
        } else {
            id = GENERAL_ISB_HATS[rand.nextInt(GENERAL_ISB_HATS.length)];
        }

        Optional<Item> resolved = BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath("irons_spellbooks", id));
        if (resolved.isPresent()) {
            return new ItemStack(resolved.get());
        }
        Optional<Item> fallback = BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "wizard_hat"));
        return fallback.map(ItemStack::new).orElse(ItemStack.EMPTY);
    }

    public static List<AbstractSpell> buildSpellPoolForElement(BladeElement element, RandomSource rand, int maxCount) {
        List<AbstractSpell> result = new ArrayList<>();
        AbstractSpell starter = GrimoireElementHelper.getStarterSpell(element);
        if (starter != null) {
            result.add(starter);
        }
        List<AbstractSpell> cPool = new ArrayList<>(GrimoireElementHelper.getRankCSpellPool(element));
        Collections.shuffle(cPool, new Random(rand.nextLong()));
        for (AbstractSpell sp : cPool) {
            if (result.size() >= maxCount) break;
            if (sp != null && !result.contains(sp)) {
                result.add(sp);
            }
        }
        return result;
    }

    public static ItemStack createSpiritualSwordStack(BladeElement element, RandomSource rand, boolean awakenedFirstRelease, String ownerName) {
        ItemStack stack = new ItemStack(ModItems.SPIRITUAL_SWORD.get());
        BladeStyle style = BladeStyle.values()[rand.nextInt(BladeStyle.values().length)];
        BladeElement safeElem = (element != null && element != BladeElement.NONE) ? element : BladeElement.IGNIS;

        CompoundTag tag = new CompoundTag();
        tag.putBoolean(SpiritualSwordItem.TAG_INITIALIZED, true);
        tag.putBoolean(SpiritualSwordItem.TAG_SOUL_BOUND, true);
        tag.putString(SpiritualSwordItem.TAG_OWNER_NAME, ownerName != null ? ownerName : "Unknown");
        tag.putString(SpiritualSwordItem.TAG_OWNER_UUID, UUID.randomUUID().toString());
        tag.putString(SpiritualSwordItem.TAG_STYLE, style.getId());
        tag.putString(SpiritualSwordItem.TAG_ELEMENT, safeElem.getId());
        tag.putInt(SpiritualSwordItem.TAG_STYLE_VARIANT, rand.nextInt(2));
        if (awakenedFirstRelease) {
            tag.putInt(SpiritualSwordItem.TAG_AFFINITY, 160 + rand.nextInt(41));
            tag.putBoolean(SpiritualSwordItem.TAG_FIRST_RELEASE_UNLOCKED, true);
            tag.putBoolean(SpiritualSwordItem.TAG_FIRST_RELEASE, true);
        } else {
            tag.putInt(SpiritualSwordItem.TAG_AFFINITY, 40 + rand.nextInt(45));
            tag.putBoolean(SpiritualSwordItem.TAG_FIRST_RELEASE_UNLOCKED, false);
            tag.putBoolean(SpiritualSwordItem.TAG_FIRST_RELEASE, false);
        }
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        SpiritualSwordItem.setFirstRelease(stack, awakenedFirstRelease);
        return stack;
    }

    public static void aimAt(LivingEntity caster, LivingEntity target) {
        aimAt(caster, target.position().add(0.0, target.getBbHeight() * 0.55, 0.0));
    }

    public static void aimAt(LivingEntity caster, Vec3 point) {
        double dx = point.x - caster.getX();
        double dy = point.y - (caster.getY() + caster.getEyeHeight());
        double dz = point.z - caster.getZ();
        double horiz = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F;
        float pitch = (float) (-(Mth.atan2(dy, horiz) * (180.0 / Math.PI)));
        caster.setYRot(yaw);
        caster.setYHeadRot(yaw);
        caster.yBodyRot = yaw;
        caster.setXRot(pitch);
    }

    /**
     * Intenta lanzar el hechizo nativo de Iron's Spells hacia el objetivo; si algún hechizo requiere estado interno
     * de jugador o falla por alcance/raycast, dispara un rayo elemental directo para garantizar que el combate funcione.
     */
    public static void castSpellAtTarget(ServerLevel level, LivingEntity caster, LivingEntity target,
                                         AbstractSpell spell, int spellLevel, BladeElement element, float fallbackDamage) {
        castSpellAtTarget(level, caster, target, spell, spellLevel, element, fallbackDamage, null);
    }

    /**
     * @param markedSpot suelo marcado por un telegraph: el hechizo apunta ahí y el rayo de respaldo solo hiere si el
     *                   objetivo sigue encima. Con null sigue al objetivo, como siempre.
     */
    public static void castSpellAtTarget(ServerLevel level, LivingEntity caster, LivingEntity target,
                                         AbstractSpell spell, int spellLevel, BladeElement element, float fallbackDamage,
                                         @org.jetbrains.annotations.Nullable Vec3 markedSpot) {
        if (level == null || caster == null || target == null || !target.isAlive()) return;
        if (com.pablo.tenseicraft.magic.AntiMagic.isSilenced(caster)) return; // Sentencia / parry de la Quiebraeclipse
        BladeElement safeElem = (element != null && element != BladeElement.NONE) ? element : BladeElement.ARCANA;
        if (markedSpot != null) {
            aimAt(caster, markedSpot.add(0.0, target.getBbHeight() * 0.55, 0.0));
        } else {
            aimAt(caster, target);
        }
        caster.swing(InteractionHand.OFF_HAND, true);

        boolean castSucceeded = false;
        if (spell != null) {
            try {
                MagicData magicData = new MagicData(true);
                magicData.setMana(500.0F);
                spell.onCast(level, Math.max(1, spellLevel), caster, CastSource.MOB, magicData);
                castSucceeded = true;
            } catch (Throwable ignored) {
                castSucceeded = false;
            }
        }

        int rgb = ModParticles.getElementColorRgb(safeElem);
        com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendMagicCircle(
                level, caster.getX(), caster.getY() + 0.08D, caster.getZ(),
                caster.getYRot(), 0.0F, rgb, 1.85F, 28);
        com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendCastSeal(
                level, caster.getX(), caster.getEyeY() - 0.12D, caster.getZ(),
                caster.getYRot(), 0.0F, rgb, 1.05F, 26);
        SpawnLodestoneVfxPayload.send(
                level, SpawnLodestoneVfxPayload.TYPE_RING_BURST,
                caster.getX(), caster.getY() + 1.25, caster.getZ(),
                0.0, 1.0, 0.0, rgb, 1.0F, 10);
        level.playSound(null, caster.getX(), caster.getY(), caster.getZ(),
                SoundEvents.EVOKER_CAST_SPELL, SoundSource.HOSTILE, 0.85F, 1.15F);

        if (!castSucceeded && markedSpot != null
                && !com.pablo.tenseicraft.entities.ai.TelegraphedAttack.isInside(target, markedSpot, 1.6D)) {
            // Esquivado: el rayo cae en el punto marcado sin herir
            Vec3 eye = caster.getEyePosition();
            SpawnLodestoneVfxPayload.send(level, SpawnLodestoneVfxPayload.TYPE_BEAM_TRAIL,
                    eye.x, eye.y, eye.z, markedSpot.x, markedSpot.y + 0.2, markedSpot.z, rgb, 0.9F, 14);
        } else if (!castSucceeded && caster.hasLineOfSight(target) && caster.distanceToSqr(target) <= 576.0D) {
            fireElementalBeamFallback(level, caster, target, safeElem, fallbackDamage);
        }
    }

    public static void fireElementalBeamFallback(ServerLevel level, LivingEntity caster, LivingEntity target,
                                                 BladeElement element, float damage) {
        Vec3 start = caster.getEyePosition();
        Vec3 end = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
        int rgb = ModParticles.getElementColorRgb(element);
        SpawnLodestoneVfxPayload.send(
                level, SpawnLodestoneVfxPayload.TYPE_BEAM_TRAIL,
                start.x, start.y, start.z, end.x, end.y, end.z, rgb, 0.9F, 14);
        target.hurt(caster.damageSources().indirectMagic(caster, caster), damage);
        applyElementalHitEffect(level, caster, target, element, 1);
    }

    public static void applyElementalHitEffect(ServerLevel level, LivingEntity attacker, LivingEntity target,
                                             BladeElement element, int potency) {
        if (element == null || target == null || !target.isAlive()) return;
        int rgb = ModParticles.getElementColorRgb(element);
        SpawnLodestoneVfxPayload.send(
                level, SpawnLodestoneVfxPayload.TYPE_VORTEX_SWIRL,
                target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(),
                0.0, 1.0, 0.0, rgb, 0.85F + potency * 0.2F, 8 + potency * 4);

        switch (element) {
            case IGNIS -> target.igniteForSeconds(3 + potency * 2);
            case GLACIES -> target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60 + potency * 30, Math.min(2, potency)));
            case FULGUR -> {
                if (potency >= 2 && level.getRandom().nextFloat() < 0.35F) {
                    LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
                    if (bolt != null) {
                        bolt.moveTo(target.getX(), target.getY(), target.getZ());
                        bolt.setVisualOnly(false);
                        level.addFreshEntity(bolt);
                    }
                } else {
                    target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 50, 0));
                }
            }
            case UMBRA -> target.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0));
            case NATURA -> target.addEffect(new MobEffectInstance(MobEffects.POISON, 70 + potency * 20, 0));
            case SANGUIS -> {
                target.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 0));
                attacker.heal(1.5F * potency);
            }
            case LUX -> target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 80, 0));
            case ARCANA -> target.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 16 + potency * 6, 0));
            default -> {}
        }
    }
}
