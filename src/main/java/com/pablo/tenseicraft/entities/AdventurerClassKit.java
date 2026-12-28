package com.pablo.tenseicraft.entities;

import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.entities.ai.CompanionTactics;
import com.pablo.tenseicraft.init.ModParticles;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.items.SpiritualSwordItem.BladeElement;
import com.pablo.tenseicraft.magic.AntiMagic;
import com.pablo.tenseicraft.magic.spiritual.SpiritualSpells;
import com.pablo.tenseicraft.mobs.BossScalingHandler;
import com.pablo.tenseicraft.network.SpawnLodestoneVfxPayload;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import com.pablo.tenseicraft.reforge.ReforgeManager;
import com.pablo.tenseicraft.reforge.ReforgeUpgrades;
import com.pablo.tenseicraft.skills.SendaEffects;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import io.redspace.ironsspellbooks.capabilities.magic.TargetEntityCastData;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/**
 * Equipo, estadísticas y habilidades de cada {@link AdventurerClass}.
 * <ul>
 *   <li>Guerrero (F/E): espada o arco básicos.</li>
 *   <li>Tanque: hacha o espada con escudo; desde D todo su equipo viene reforjado a su rango. Provoca siempre.</li>
 *   <li>Mago (D+): grimorio de la Corte y hechizos de Iron's Spells de su elemento.</li>
 *   <li>Espada Espiritual (D+): espada espiritual y técnicas de los Segadores.</li>
 *   <li>Sanador (D+): grimorio con Bendición de Vida, Curar, Fortificar, Prisa, Nube de Regeneración y Círculo Curativo.</li>
 * </ul>
 */
public final class AdventurerClassKit {

    private AdventurerClassKit() {}

    // =====================================================================================
    // Equipo
    // =====================================================================================

    public static void equip(AdventurerNpcEntity adv, RandomSource random) {
        AdventurerRank rank = adv.getRank();
        AdventurerClass cls = adv.getAdventurerClass();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.getType() == EquipmentSlot.Type.HAND || slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR) {
                adv.setItemSlot(slot, ItemStack.EMPTY);
            }
        }
        switch (cls) {
            case TANK -> equipTank(adv, rank, random);
            case MAGE, HEALER -> equipCaster(adv, rank, random, cls);
            case SPIRIT_BLADE -> equipSpiritBlade(adv, rank, random);
            default -> equipWarrior(adv, rank, random);
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            adv.setDropChance(slot, 0.04F);
        }
        if (cls == AdventurerClass.SPIRIT_BLADE || cls.usesGrimoire()) {
            adv.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
            adv.setDropChance(EquipmentSlot.OFFHAND, 0.0F);
        }
        adv.spellPool = null;
        adv.applyRankAttributes(rank);
        adv.reassessWeaponGoal();
    }

    private static void equipWarrior(AdventurerNpcEntity adv, AdventurerRank rank, RandomSource random) {
        boolean e = rank == AdventurerRank.E;
        if (random.nextFloat() < 0.35F) {
            adv.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(e && random.nextBoolean() ? Items.CROSSBOW : Items.BOW));
        } else {
            adv.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(e ? Items.IRON_SWORD
                    : random.nextBoolean() ? Items.STONE_SWORD : Items.WOODEN_SWORD));
        }
        if (e) {
            adv.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CHAINMAIL_HELMET));
            adv.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.CHAINMAIL_CHESTPLATE));
            adv.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.LEATHER_BOOTS));
        } else {
            if (random.nextBoolean()) adv.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
            adv.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.LEATHER_BOOTS));
        }
    }

    private static void equipTank(AdventurerNpcEntity adv, AdventurerRank rank, RandomSource random) {
        boolean axe = random.nextFloat() < 0.6F;
        Item weapon;
        Item head;
        Item chest;
        Item legs;
        Item feet;
        switch (rank) {
            case A -> {
                weapon = axe ? Items.NETHERITE_AXE : Items.NETHERITE_SWORD;
                head = Items.NETHERITE_HELMET; chest = Items.NETHERITE_CHESTPLATE;
                legs = Items.NETHERITE_LEGGINGS; feet = Items.NETHERITE_BOOTS;
            }
            case B -> {
                weapon = axe ? Items.DIAMOND_AXE : Items.DIAMOND_SWORD;
                head = Items.DIAMOND_HELMET; chest = Items.DIAMOND_CHESTPLATE;
                legs = Items.DIAMOND_LEGGINGS; feet = Items.DIAMOND_BOOTS;
            }
            case C -> {
                weapon = axe ? Items.DIAMOND_AXE : Items.IRON_SWORD;
                head = Items.IRON_HELMET; chest = Items.DIAMOND_CHESTPLATE;
                legs = Items.IRON_LEGGINGS; feet = Items.IRON_BOOTS;
            }
            case D -> {
                weapon = axe ? Items.IRON_AXE : Items.IRON_SWORD;
                head = Items.IRON_HELMET; chest = Items.IRON_CHESTPLATE;
                legs = Items.IRON_LEGGINGS; feet = Items.IRON_BOOTS;
            }
            case E -> {
                weapon = axe ? Items.IRON_AXE : Items.STONE_AXE;
                head = Items.CHAINMAIL_HELMET; chest = Items.IRON_CHESTPLATE;
                legs = Items.CHAINMAIL_LEGGINGS; feet = Items.CHAINMAIL_BOOTS;
            }
            default -> {
                weapon = axe ? Items.STONE_AXE : Items.WOODEN_AXE;
                head = Items.LEATHER_HELMET; chest = Items.LEATHER_CHESTPLATE;
                legs = Items.LEATHER_LEGGINGS; feet = Items.LEATHER_BOOTS;
            }
        }
        boolean reforged = AdventurerClass.isFactionRank(rank);
        adv.setItemSlot(EquipmentSlot.MAINHAND, tankPiece(weapon, rank, reforged, ReforgeUpgrades.Upgrade.RANDOM, random));
        adv.setItemSlot(EquipmentSlot.OFFHAND, tankPiece(Items.SHIELD, rank, reforged, ReforgeUpgrades.Upgrade.ARMOR, random));
        adv.setItemSlot(EquipmentSlot.HEAD, tankPiece(head, rank, reforged, ReforgeUpgrades.Upgrade.MAX_HEALTH, random));
        adv.setItemSlot(EquipmentSlot.CHEST, tankPiece(chest, rank, reforged, ReforgeUpgrades.Upgrade.MAX_HEALTH, random));
        adv.setItemSlot(EquipmentSlot.LEGS, tankPiece(legs, rank, reforged, ReforgeUpgrades.Upgrade.ARMOR, random));
        adv.setItemSlot(EquipmentSlot.FEET, tankPiece(feet, rank, reforged, ReforgeUpgrades.Upgrade.ARMOR, random));
    }

    /** Pieza convencional de Minecraft; desde rango D, reforjada por Megu hasta el rango del aventurero. */
    private static ItemStack tankPiece(Item item, AdventurerRank rank, boolean reforged,
                                       ReforgeUpgrades.Upgrade focus, RandomSource random) {
        ItemStack stack = new ItemStack(item);
        if (!reforged || !ReforgeManager.canReforge(stack)) return stack;
        int steps = rank.getIndex() + 1; // D = F→E→D
        for (int i = 0; i < steps; i++) {
            if (ReforgeManager.applySuccessfulReforge(stack, random, focus).isEmpty()) break;
        }
        return stack;
    }

    private static void equipCaster(AdventurerNpcEntity adv, AdventurerRank rank, RandomSource random, AdventurerClass cls) {
        BladeElement element = cls == AdventurerClass.HEALER
                ? (random.nextFloat() < 0.65F ? BladeElement.LUX : BladeElement.NATURA)
                : NpcSpellCasterHelper.pickRandomElement(random);
        adv.setGrimoireElement(element);
        adv.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(ModItems.COURT_GRIMOIRE.get()));
        if (random.nextFloat() < 0.7F) {
            ItemStack hat = NpcSpellCasterHelper.pickWizardHatForElement(element, random, false);
            if (!hat.isEmpty()) adv.setItemSlot(EquipmentSlot.HEAD, hat);
        }
        boolean high = rank.getIndex() >= AdventurerRank.B.getIndex();
        adv.setItemSlot(EquipmentSlot.CHEST, new ItemStack(high ? Items.CHAINMAIL_CHESTPLATE : Items.LEATHER_CHESTPLATE));
        adv.setItemSlot(EquipmentSlot.FEET, new ItemStack(high ? Items.IRON_BOOTS : Items.LEATHER_BOOTS));
    }

    private static void equipSpiritBlade(AdventurerNpcEntity adv, AdventurerRank rank, RandomSource random) {
        BladeElement element = NpcSpellCasterHelper.pickRandomElement(random);
        adv.setGrimoireElement(element);
        boolean awakened = rank.getIndex() >= AdventurerRank.B.getIndex();
        String name = adv.hasCustomName() ? adv.getCustomName().getString() : "Aventurero";
        adv.setItemSlot(EquipmentSlot.MAINHAND, NpcSpellCasterHelper.createSpiritualSwordStack(element, random, awakened, name));
        switch (rank) {
            case A -> {
                adv.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
                adv.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
                adv.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
                adv.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
            }
            case B -> {
                adv.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
                adv.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
                adv.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
            }
            case C -> {
                adv.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
                adv.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.CHAINMAIL_LEGGINGS));
                adv.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
            }
            default -> {
                adv.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.CHAINMAIL_CHESTPLATE));
                adv.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.LEATHER_BOOTS));
            }
        }
    }

    // =====================================================================================
    // Estadísticas
    // =====================================================================================

    /** Multiplicadores de vida, daño cuerpo a cuerpo y armadura de la clase. */
    public static double[] classMultipliers(AdventurerClass cls, AdventurerRank rank) {
        boolean faction = AdventurerClass.isFactionRank(rank);
        return switch (cls) {
            case TANK -> faction ? new double[]{1.7, 0.9, 1.3} : new double[]{1.4, 0.85, 1.2};
            case MAGE -> new double[]{0.8, 0.7, 0.7};
            case HEALER -> new double[]{0.85, 0.6, 0.8};
            case SPIRIT_BLADE -> new double[]{1.0, 1.1, 0.9};
            default -> new double[]{1.0, 1.0, 1.0};
        };
    }

    /** Vida, armadura y daño extra que suma el equipo reforjado que lleva puesto (los mobs no lo leen solos). */
    public static double[] reforgeBonus(AdventurerNpcEntity adv) {
        double hp = 0, armor = 0, dmg = 0;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.getType() != EquipmentSlot.Type.HAND && slot.getType() != EquipmentSlot.Type.HUMANOID_ARMOR) continue;
            ItemStack s = adv.getItemBySlot(slot);
            if (s.isEmpty() || ReforgeManager.getReforgeRankOrdinal(s) < 0) continue;
            hp += ReforgeManager.getStat(s, ReforgeManager.TAG_HP);
            armor += ReforgeManager.getStat(s, ReforgeManager.TAG_ARMOR);
            if (slot == EquipmentSlot.MAINHAND) dmg += ReforgeManager.getStat(s, ReforgeManager.TAG_DMG);
        }
        return new double[]{hp, armor, dmg};
    }

    /** Daño recibido: los tanques aguantan un 15 % (F/E) o un 25 % (D+) menos. */
    public static float incomingDamageMultiplier(AdventurerNpcEntity adv) {
        if (adv.getAdventurerClass() != AdventurerClass.TANK) return 1.0F;
        return AdventurerClass.isFactionRank(adv.getRank()) ? 0.75F : 0.85F;
    }

    // =====================================================================================
    // Habilidades (se llama cada tick en el servidor)
    // =====================================================================================

    public static void tickAbilities(AdventurerNpcEntity adv, ServerLevel sl) {
        if (adv.tauntCooldown > 0) adv.tauntCooldown--;
        if (adv.abilityCooldown > 0) adv.abilityCooldown--;
        if (adv.supportCooldown > 0) adv.supportCooldown--;
        if (adv.buffCooldown > 0) adv.buffCooldown--;
        if (!adv.isAlive() || adv.tickCount % 5 != 0) return;

        ServerPlayer owner = CompanionTactics.ownerOf(adv);
        boolean passive = owner != null && (CompanionTactics.orderOf(owner) == CompanionTactics.Order.PASSIVE
                || CompanionTactics.isRegrouping(adv));

        switch (adv.getAdventurerClass()) {
            case TANK -> {
                if (!passive) tickTaunt(adv, sl);
            }
            case MAGE -> {
                if (!passive) tickMage(adv, sl);
            }
            case SPIRIT_BLADE -> {
                if (!passive) tickSpiritBlade(adv, sl);
            }
            case HEALER -> tickHealer(adv, sl, passive);
            default -> { }
        }
    }

    // ------------------------------------------------------------------ Provocar (todos los tanques)

    private static void tickTaunt(AdventurerNpcEntity adv, ServerLevel sl) {
        if (adv.tauntCooldown > 0) return;
        int r = adv.getRank().getIndex();
        double radius = 6.0D + r;
        boolean inCombat = adv.getTarget() != null && adv.getTarget().isAlive();
        List<Mob> victims = new ArrayList<>();
        int threatsToAllies = 0;
        for (Mob m : sl.getEntitiesOfClass(Mob.class, adv.getBoundingBox().inflate(radius, 4.0D, radius),
                m -> m.isAlive() && m != adv && !adv.isAlliedTo(m))) {
            LivingEntity victim = m.getTarget();
            if (victim == adv) continue;
            boolean hitsAlly = victim != null && victim.isAlive() && adv.isAlliedTo(victim);
            boolean hostile = m instanceof Enemy || hitsAlly || m == adv.getTarget();
            if (!hostile) continue;
            if (hitsAlly) threatsToAllies++;
            if (hitsAlly || m == adv.getTarget() || inCombat) victims.add(m);
        }
        if (victims.isEmpty() || (threatsToAllies == 0 && !inCombat)) return;

        long now = sl.getGameTime();
        for (Mob m : victims) {
            int ticks = BossScalingHandler.isBoss(m) ? 40 + r * 10 : 80 + r * 20;
            m.getPersistentData().putUUID(SendaEffects.TAG_TAUNT_BY, adv.getUUID());
            m.getPersistentData().putLong(SendaEffects.TAG_TAUNT_UNTIL, now + ticks);
            m.setTarget(adv);
            sl.sendParticles(ParticleTypes.ANGRY_VILLAGER, m.getX(), m.getEyeY() + 0.3, m.getZ(), 2, 0.2, 0.1, 0.2, 0.0);
        }
        if (adv.getTarget() == null) adv.setTarget(victims.get(0));
        adv.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, r >= AdventurerRank.B.getIndex() ? 1 : 0, false, true));
        SpawnLodestoneVfxPayload.send(sl, SpawnLodestoneVfxPayload.TYPE_RING_BURST,
                adv.getX(), adv.getY() + 0.2, adv.getZ(), 0.0, 1.0, 0.0, 0xE53935, 1.2F + r * 0.15F, 12);
        sl.playSound(null, adv.getX(), adv.getY(), adv.getZ(), SoundEvents.RAVAGER_ROAR, SoundSource.NEUTRAL, 0.55F, 1.45F);
        adv.swing(InteractionHand.OFF_HAND, true);
        CompanionTactics.bark(adv, "taunt", false);
        adv.tauntCooldown = 240 - r * 24; // F 12 s … A 6 s
    }

    // ------------------------------------------------------------------ Mago

    private static void tickMage(AdventurerNpcEntity adv, ServerLevel sl) {
        LivingEntity target = adv.getTarget();
        if (adv.abilityCooldown > 0 || !hasGrimoire(adv) || !validTarget(adv, target)) return;
        if (adv.distanceToSqr(target) > 22.0D * 22.0D || !adv.hasLineOfSight(target)) return;
        List<AbstractSpell> pool = spellPool(adv);
        if (pool.isEmpty()) return;
        int r = adv.getRank().getIndex();
        AbstractSpell spell = pool.get(adv.getRandom().nextInt(pool.size()));
        int level = clampLevel(spell, r - 1 + adv.getRandom().nextInt(2)); // D 1-2 … A 4-5
        NpcSpellCasterHelper.castSpellAtTarget(sl, adv, target, spell, level, adv.getGrimoireElement(), 4.0F + r * 1.8F);
        adv.setLastAttackGameTime(sl.getGameTime());
        adv.abilityCooldown = 90 - r * 8 + adv.getRandom().nextInt(20); // D 66-85 … A 42-61
    }

    /** Hechizos del mago según el elemento de su grimorio: D 2, C 3, B 4, A 5. */
    private static List<AbstractSpell> spellPool(AdventurerNpcEntity adv) {
        if (adv.spellPool == null || adv.spellPool.isEmpty()) {
            int count = Math.max(2, adv.getRank().getIndex());
            adv.spellPool = NpcSpellCasterHelper.buildSpellPoolForElement(adv.getGrimoireElement(), adv.getRandom(), count);
        }
        return adv.spellPool;
    }

    // ------------------------------------------------------------------ Espada Espiritual

    private static void tickSpiritBlade(AdventurerNpcEntity adv, ServerLevel sl) {
        LivingEntity target = adv.getTarget();
        if (adv.abilityCooldown > 0 || !validTarget(adv, target) || AntiMagic.isSilenced(adv)) return;
        if (!(adv.getMainHandItem().getItem() instanceof SpiritualSwordItem)) return;
        double distSq = adv.distanceToSqr(target);
        if (distSq < 2.0D * 2.0D || distSq > 9.0D * 9.0D || !adv.hasLineOfSight(target)) return;

        int r = adv.getRank().getIndex();
        List<AbstractSpell> techniques = new ArrayList<>();
        techniques.add(SpiritualSpells.SPIRITUAL_SLASH.get());
        if (r >= AdventurerRank.C.getIndex()) techniques.add(SpiritualSpells.FLASH_IAIDO.get());
        if (r >= AdventurerRank.B.getIndex()) techniques.add(SpiritualSpells.CELESTIAL_PIERCER.get());
        if (r >= AdventurerRank.A.getIndex()) techniques.add(SpiritualSpells.BLADE_TEMPEST.get());
        AbstractSpell spell = techniques.get(adv.getRandom().nextInt(techniques.size()));

        NpcSpellCasterHelper.aimAt(adv, target);
        adv.swing(InteractionHand.MAIN_HAND, true);
        boolean ok = cast(sl, adv, spell, clampLevel(spell, r - 1), null);
        if (!ok) {
            NpcSpellCasterHelper.fireElementalBeamFallback(sl, adv, target, adv.getGrimoireElement(), 4.0F + r * 2.0F);
        }
        CompanionTactics.bark(adv, "technique", false);
        adv.setLastAttackGameTime(sl.getGameTime());
        adv.abilityCooldown = 150 - r * 15 + adv.getRandom().nextInt(30); // D 105 … A 60 ticks
    }

    // ------------------------------------------------------------------ Sanador / Apoyo

    private static void tickHealer(AdventurerNpcEntity adv, ServerLevel sl, boolean passive) {
        if (!hasGrimoire(adv) || AntiMagic.isSilenced(adv)) return;
        int r = adv.getRank().getIndex();
        List<LivingEntity> allies = alliesAround(adv, 14.0D);
        boolean combat = (adv.getTarget() != null && adv.getTarget().isAlive()) || anyAllyInCombat(allies);

        // 1. Curación: al aliado más herido (el dueño primero si está igual de mal)
        if (adv.supportCooldown <= 0) {
            LivingEntity worst = null;
            float worstPct = combat ? 0.75F : 0.6F;
            for (LivingEntity a : allies) {
                float pct = a.getHealth() / Math.max(1.0F, a.getMaxHealth());
                if (a == adv.getHiringPlayer()) pct -= 0.05F;
                if (pct < worstPct) {
                    worstPct = pct;
                    worst = a;
                }
            }
            if (worst != null) {
                AbstractSpell spell;
                if (worst == adv) {
                    spell = r >= AdventurerRank.B.getIndex() ? SpellRegistry.GREATER_HEAL_SPELL.get() : SpellRegistry.HEAL_SPELL.get();
                } else {
                    spell = SpellRegistry.BLESSING_OF_LIFE_SPELL.get();
                }
                NpcSpellCasterHelper.aimAt(adv, worst);
                float before = worst.getHealth();
                boolean ok = cast(sl, adv, spell, clampLevel(spell, r), worst);
                if (!ok || worst.getHealth() <= before) {
                    worst.heal(4.0F + r * 2.5F); // respaldo si el hechizo no llegó
                }
                castFx(sl, adv, worst);
                CompanionTactics.bark(adv, "heal", false);
                adv.supportCooldown = 110 - r * 12; // D 74 … A 50 ticks
                return;
            }
        }

        // 2. Apoyo en combate: rota entre los hechizos que conoce por rango
        if (combat && adv.buffCooldown <= 0) {
            List<AbstractSpell> buffs = new ArrayList<>();
            buffs.add(SpellRegistry.FORTIFY_SPELL.get());
            if (r >= AdventurerRank.C.getIndex()) buffs.add(SpellRegistry.HASTE_SPELL.get());
            if (r >= AdventurerRank.B.getIndex()) buffs.add(SpellRegistry.CLOUD_OF_REGENERATION_SPELL.get());
            if (r >= AdventurerRank.A.getIndex()) buffs.add(SpellRegistry.HEALING_CIRCLE_SPELL.get());
            AbstractSpell spell = buffs.get(Math.floorMod(adv.buffIndex++, buffs.size()));
            LivingEntity focus = pickBuffTarget(adv, allies);
            NpcSpellCasterHelper.aimAt(adv, focus);
            cast(sl, adv, spell, clampLevel(spell, r), focus);
            castFx(sl, adv, focus);
            CompanionTactics.bark(adv, "buff", false);
            adv.buffCooldown = 380 - r * 30; // D 290 … A 230 ticks
            return;
        }

        // 3. Sin nadie que curar: ataca con el hechizo básico de su elemento
        LivingEntity target = adv.getTarget();
        if (!passive && adv.abilityCooldown <= 0 && validTarget(adv, target)
                && adv.distanceToSqr(target) <= 20.0D * 20.0D && adv.hasLineOfSight(target)) {
            AbstractSpell spell = com.pablo.tenseicraft.magic.GrimoireElementHelper.getStarterSpell(adv.getGrimoireElement());
            NpcSpellCasterHelper.castSpellAtTarget(sl, adv, target, spell, clampLevel(spell, r - 1),
                    adv.getGrimoireElement(), 3.0F + r * 1.2F);
            adv.setLastAttackGameTime(sl.getGameTime());
            adv.abilityCooldown = 100 - r * 6;
        }
    }

    /** Fortificar y Nube se lanzan alrededor del sanador; Prisa y el Círculo, sobre el tanque o el dueño. */
    private static LivingEntity pickBuffTarget(AdventurerNpcEntity adv, List<LivingEntity> allies) {
        for (LivingEntity a : allies) {
            if (a instanceof AdventurerNpcEntity o && o != adv && o.getAdventurerClass() == AdventurerClass.TANK) return a;
        }
        Player owner = adv.getHiringPlayer();
        if (owner != null && allies.contains(owner)) return owner;
        for (LivingEntity a : allies) {
            if (a != adv && a instanceof Mob m && m.getTarget() != null) return a;
        }
        return adv;
    }

    private static List<LivingEntity> alliesAround(AdventurerNpcEntity adv, double radius) {
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity e : adv.level().getEntitiesOfClass(LivingEntity.class, adv.getBoundingBox().inflate(radius, 6.0D, radius),
                e -> e.isAlive() && !(e instanceof ArmorStand) && !(e instanceof Enemy)
                        && (e == adv || adv.isAlliedTo(e)) && !(e instanceof Player p && p.isSpectator()))) {
            out.add(e);
        }
        return out;
    }

    private static boolean anyAllyInCombat(List<LivingEntity> allies) {
        for (LivingEntity a : allies) {
            if (a instanceof Mob m && m.getTarget() != null && m.getTarget().isAlive()) return true;
            if (a.getLastHurtByMob() != null && a.tickCount - a.getLastHurtByMobTimestamp() < 100) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ utilidades

    private static boolean hasGrimoire(AdventurerNpcEntity adv) {
        return adv.getOffhandItem().is(ModItems.COURT_GRIMOIRE.get());
    }

    private static boolean validTarget(AdventurerNpcEntity adv, @Nullable LivingEntity target) {
        return target != null && target.isAlive() && !adv.isAlliedTo(target);
    }

    private static int clampLevel(AbstractSpell spell, int level) {
        if (spell == null) return Math.max(1, level);
        return Math.max(spell.getMinLevel(), Math.min(spell.getMaxLevel(), Math.max(1, level)));
    }

    /**
     * Lanza un hechizo de Iron's Spells como mob. Con {@code target}, el hechizo lo recibe como objetivo
     * (Bendición de Vida, Prisa, Círculo Curativo).
     */
    private static boolean cast(ServerLevel sl, LivingEntity caster, AbstractSpell spell, int level, @Nullable LivingEntity target) {
        if (spell == null) return false;
        try {
            MagicData data = new MagicData(true);
            data.setMana(500.0F);
            if (target != null) data.setAdditionalCastData(new TargetEntityCastData(target));
            spell.onCast(sl, level, caster, CastSource.MOB, data);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void castFx(ServerLevel sl, AdventurerNpcEntity adv, LivingEntity to) {
        int rgb = ModParticles.getElementColorRgb(adv.getGrimoireElement());
        adv.swing(InteractionHand.OFF_HAND, true);
        SpawnVfx3dPayload.sendMagicCircle(sl, adv.getX(), adv.getY() + 0.08D, adv.getZ(), adv.getYRot(), 0.0F, rgb, 1.6F, 24);
        if (to != adv) {
            Vec3 a = adv.getEyePosition();
            Vec3 b = to.position().add(0.0, to.getBbHeight() * 0.6, 0.0);
            SpawnLodestoneVfxPayload.send(sl, SpawnLodestoneVfxPayload.TYPE_BEAM_TRAIL, a.x, a.y, a.z, b.x, b.y, b.z, 0x7CFF9E, 0.7F, 12);
        }
        sl.sendParticles(ParticleTypes.HEART, to.getX(), to.getY() + to.getBbHeight() + 0.2, to.getZ(), 3, 0.3, 0.2, 0.3, 0.02);
        sl.playSound(null, adv.getX(), adv.getY(), adv.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 1.0F, 1.3F);
    }

    // =====================================================================================
    // Movimiento de los lanzadores (mago y sanador)
    // =====================================================================================

    /** Mantiene la distancia con el objetivo y se mueve de lado; el sanador contratado no se aleja de su dueño. */
    public static final class CasterGoal extends Goal {
        private final AdventurerNpcEntity adv;
        private int strafeDir = 1;
        private int strafeTimer = 0;

        public CasterGoal(AdventurerNpcEntity adv) {
            this.adv = adv;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = adv.getTarget();
            return t != null && t.isAlive();
        }

        @Override
        public void stop() {
            adv.getNavigation().stop();
        }

        @Override
        public void tick() {
            LivingEntity target = adv.getTarget();
            if (target == null) return;
            adv.getLookControl().setLookAt(target, 30.0F, 30.0F);
            double distSq = adv.distanceToSqr(target);
            boolean healer = adv.getAdventurerClass() == AdventurerClass.HEALER;
            Player owner = adv.getHiringPlayer();

            if (++strafeTimer >= 35) {
                strafeTimer = 0;
                if (adv.getRandom().nextFloat() < 0.45F) strafeDir = -strafeDir;
            }

            if (healer && owner != null && adv.distanceToSqr(owner) > 9.0D * 9.0D) {
                adv.getNavigation().moveTo(owner, 1.2D);
            } else if (distSq < (healer ? 64.0D : 42.0D)) {
                Vec3 away = adv.position().subtract(target.position()).normalize().scale(5.0D);
                adv.getNavigation().moveTo(adv.getX() + away.x, adv.getY(), adv.getZ() + away.z, 1.2D);
            } else if (distSq > 225.0D || !adv.hasLineOfSight(target)) {
                adv.getNavigation().moveTo(target, 1.1D);
            } else {
                adv.getNavigation().stop();
                adv.getMoveControl().strafe(0.0F, strafeDir * 0.45F);
            }
        }
    }

    /** {@code true} si el grimorio flotante debe acompañar a este aventurero. */
    public static boolean showsFloatingGrimoire(AdventurerNpcEntity adv) {
        return adv.getAdventurerClass().usesGrimoire() && hasGrimoire(adv);
    }

    /** Busca el grimorio flotante del aventurero y lo invoca si falta. */
    public static void ensureFloatingGrimoire(AdventurerNpcEntity adv, ServerLevel sl) {
        if (!showsFloatingGrimoire(adv)) return;
        AABB search = adv.getBoundingBox().inflate(5.0D);
        if (sl.getEntitiesOfClass(GrimoireEntity.class, search, g -> adv.getUUID().equals(g.getOwnerUUID())).isEmpty()) {
            sl.addFreshEntity(new GrimoireEntity(sl, adv, adv.getGrimoireElement()));
        }
    }
}
