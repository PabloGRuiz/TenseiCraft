package com.pablo.tenseicraft.magic;

import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.init.ModParticles;
import com.pablo.tenseicraft.items.CourtGrimoireItem;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.items.SpiritualSwordItem.BladeElement;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.magic.court.AbstractCourtSpell;
import com.pablo.tenseicraft.magic.court.CourtSpells;
import com.pablo.tenseicraft.magic.spiritual.SpiritualSpells;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.network.SpawnLodestoneVfxPayload;
import io.redspace.ironsspellbooks.api.registry.SchoolRegistry;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.ISpellContainer;
import io.redspace.ironsspellbooks.api.spells.ISpellContainerMutable;
import io.redspace.ironsspellbooks.api.spells.SchoolType;
import io.redspace.ironsspellbooks.api.util.Utils;
import io.redspace.ironsspellbooks.network.EquipmentChangedPacket;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Enlace central entre los 8 Elementos Espirituales de TenseiCraft y las escuelas / hechizos nativos de
 * Iron's Spells 'n Spellbooks para el Grimorio Personal estilo Black Clover.
 */
public final class GrimoireElementHelper {

    public static final String TAG_GRIMOIRE_OWNER_NAME = "GrimoireOwnerName";
    public static final String TAG_GRIMOIRE_OWNER_UUID = "GrimoireOwnerUUID";
    public static final String TAG_GRIMOIRE_ELEMENT = "GrimoireElement";
    /** Ranuras del Grimorio Personal: 8 de la pista elemental + Mana Zone + Ultimate + Llave del Umbral + 2 libres (inscripción). */
    public static final int GRIMOIRE_SLOTS = 13;

    private GrimoireElementHelper() {}

    /**
     * Resuelve el elemento espiritual actual del jugador (desde PlayerRpgData o su Espada Espiritual vinculada).
     */
    public static BladeElement resolvePlayerElement(Player player, PlayerRpgData data) {
        if (data != null) {
            BladeElement stored = BladeElement.byId(data.getSoulBladeElement());
            if (stored != null && stored != BladeElement.NONE) {
                return stored;
            }
        }
        if (player != null) {
            for (ItemStack stack : player.getInventory().items) {
                if (stack.getItem() instanceof SpiritualSwordItem && SpiritualSwordItem.isSoulBound(stack)) {
                    BladeElement swordElem = SpiritualSwordItem.getBladeElement(stack);
                    if (swordElem != BladeElement.NONE) {
                        if (data != null) {
                            data.setSoulBladeElement(swordElem.getId());
                        }
                        return swordElem;
                    }
                }
            }
            ItemStack offhand = player.getOffhandItem();
            if (offhand.getItem() instanceof SpiritualSwordItem && SpiritualSwordItem.isSoulBound(offhand)) {
                BladeElement swordElem = SpiritualSwordItem.getBladeElement(offhand);
                if (swordElem != BladeElement.NONE) {
                    if (data != null) {
                        data.setSoulBladeElement(swordElem.getId());
                    }
                    return swordElem;
                }
            }
        }
        return BladeElement.NONE;
    }

    /**
     * Garantiza que el jugador posea un Elemento Espiritual activo; si aún no despertó su espada,
     * sortea uno de los 8 elementos activos y lo persiste para que su futura espada herede ese mismo elemento.
     */
    public static BladeElement ensurePlayerElement(Player player, PlayerRpgData data) {
        BladeElement existing = resolvePlayerElement(player, data);
        if (existing != BladeElement.NONE) {
            return existing;
        }
        BladeElement[] pool = BladeElement.ACTIVE_ELEMENTS;
        BladeElement rolled = pool[player.getRandom().nextInt(pool.length)];
        if (data != null) {
            data.setSoulBladeElement(rolled.getId());
        }
        return rolled;
    }

    /**
     * Indica si una escuela mágica de Iron's Spells pertenece al elemento espiritual del jugador.
     */
    public static boolean isSchoolAllowed(BladeElement element, SchoolType school) {
        if (element == null || element == BladeElement.NONE || school == null) {
            return false;
        }
        return switch (element) {
            case IGNIS -> school == SchoolRegistry.FIRE.get();
            case FULGUR -> school == SchoolRegistry.LIGHTNING.get();
            case GLACIES -> school == SchoolRegistry.ICE.get();
            case UMBRA -> school == SchoolRegistry.ENDER.get() || school == SchoolRegistry.ELDRITCH.get();
            case LUX -> school == SchoolRegistry.HOLY.get();
            case NATURA -> school == SchoolRegistry.NATURE.get();
            case SANGUIS -> school == SchoolRegistry.BLOOD.get();
            case ARCANA -> school == SchoolRegistry.EVOCATION.get();
            default -> false;
        };
    }

    /**
     * Devuelve el hechizo inicial débil (nivel 1) nativo de Iron's Spells para Rango D según el elemento.
     */
    public static AbstractSpell getStarterSpell(BladeElement element) {
        if (element == null || element == BladeElement.NONE) {
            return SpellRegistry.FIREBOLT_SPELL.get();
        }
        return switch (element) {
            case IGNIS -> SpellRegistry.FIREBOLT_SPELL.get();
            case FULGUR -> SpellRegistry.ELECTROCUTE_SPELL.get();
            case GLACIES -> SpellRegistry.ICICLE_SPELL.get();
            case UMBRA -> SpellRegistry.MAGIC_MISSILE_SPELL.get();
            case LUX -> SpellRegistry.GUIDING_BOLT_SPELL.get();
            case NATURA -> SpellRegistry.POISON_ARROW_SPELL.get();
            case SANGUIS -> SpellRegistry.BLOOD_NEEDLES_SPELL.get();
            case ARCANA -> SpellRegistry.FIRECRACKER_SPELL.get();
            default -> SpellRegistry.FIREBOLT_SPELL.get();
        };
    }

    /**
     * Conjunto de hechizos nativos de nivel intermedio (Rango C) por cada elemento espiritual.
     */
    public static List<AbstractSpell> getRankCSpellPool(BladeElement element) {
        if (element == null || element == BladeElement.NONE) {
            element = BladeElement.IGNIS;
        }
        return switch (element) {
            case IGNIS -> List.of(
                    SpellRegistry.FIRE_ARROW_SPELL.get(),
                    SpellRegistry.BURNING_DASH_SPELL.get(),
                    SpellRegistry.FLAMING_STRIKE_SPELL.get(),
                    SpellRegistry.FIRE_BREATH_SPELL.get()
            );
            case FULGUR -> List.of(
                    SpellRegistry.LIGHTNING_BOLT_SPELL.get(),
                    SpellRegistry.VOLT_STRIKE_SPELL.get(),
                    SpellRegistry.CHARGE_SPELL.get(),
                    SpellRegistry.BALL_LIGHTNING_SPELL.get()
            );
            case GLACIES -> List.of(
                    SpellRegistry.RAY_OF_FROST_SPELL.get(),
                    SpellRegistry.FROST_STEP_SPELL.get(),
                    SpellRegistry.CONE_OF_COLD_SPELL.get(),
                    SpellRegistry.ICE_SPIKES_SPELL.get()
            );
            case UMBRA -> List.of(
                    SpellRegistry.MAGIC_ARROW_SPELL.get(),
                    SpellRegistry.TELEPORT_SPELL.get(),
                    SpellRegistry.SHADOW_SLASH.get(),
                    SpellRegistry.EVASION_SPELL.get()
            );
            case LUX -> List.of(
                    SpellRegistry.HEAL_SPELL.get(),
                    SpellRegistry.FORTIFY_SPELL.get(),
                    SpellRegistry.HASTE_SPELL.get(),
                    SpellRegistry.DIVINE_SMITE_SPELL.get()
            );
            case NATURA -> List.of(
                    SpellRegistry.OAKSKIN_SPELL.get(),
                    SpellRegistry.ROOT_SPELL.get(),
                    SpellRegistry.ACID_ORB_SPELL.get(),
                    SpellRegistry.POISON_SPLASH_SPELL.get()
            );
            case SANGUIS -> List.of(
                    SpellRegistry.BLOOD_SLASH_SPELL.get(),
                    SpellRegistry.BLOOD_STEP_SPELL.get(),
                    SpellRegistry.DEVOUR_SPELL.get(),
                    SpellRegistry.RAY_OF_SIPHONING_SPELL.get()
            );
            case ARCANA -> List.of(
                    SpellRegistry.FANG_STRIKE_SPELL.get(),
                    SpellRegistry.SHIELD_SPELL.get(),
                    SpellRegistry.GUST_SPELL.get(),
                    SpellRegistry.ARROW_VOLLEY_SPELL.get()
            );
            default -> List.of(SpellRegistry.FIRE_ARROW_SPELL.get());
        };
    }

    /**
     * Antiguo hito de Rango C (desbloqueo inmediato). Desde la v1.4 los hechizos se desbloquean por
     * Afinidad del Grimorio ({@link GrimoireAffinity}); se mantiene por compatibilidad y solo procesa hitos.
     *
     * @return siempre null (ya no se otorga un hechizo por rango)
     */
    public static AbstractSpell tryGrantRankCSpell(ServerPlayer player, PlayerRpgData data) {
        if (player == null || data == null || !data.hasCourtGrimoire()) return null;
        GrimoireAffinity.processMilestones(player, data);
        return null;
    }

    // =========================================================================
    // HECHIZOS EXCLUSIVOS DE LA CORTE (curativo elemental + ofensivo único)
    // =========================================================================

    public static boolean isCourtExclusiveSpell(AbstractSpell spell) {
        return spell instanceof AbstractCourtSpell;
    }

    /**
     * Inscribe en los datos los hechizos que ya corresponden por Afinidad del Grimorio (pista elemental
     * de 8 hechizos, que incluye el curativo y el ofensivo único de la Corte). Idempotente.
     */
    public static List<AbstractSpell> syncCourtSpells(PlayerRpgData data, BladeElement element) {
        return GrimoireAffinity.syncTrackUnlocks(data, element);
    }

    /** Comprobación periódica (GrimoireEvents): aplica y anuncia los hitos de Afinidad pendientes. */
    public static boolean tryGrantCourtSpells(ServerPlayer player, PlayerRpgData data) {
        return GrimoireAffinity.processMilestones(player, data);
    }

    /**
     * Indica si un hechizo universal del Grimorio (ej. Zona de Maná) ignora la restricción elemental.
     */
    public static boolean isUniversalGrimoireSpell(AbstractSpell spell) {
        return spell != null && isUniversalGrimoireSpellId(spell.getSpellId());
    }

    public static boolean isUniversalGrimoireSpellId(String spellId) {
        if (spellId == null || spellId.isEmpty()) {
            return false;
        }
        AbstractSpell manaZone = SpiritualSpells.MANA_ZONE.get();
        if (manaZone != null && manaZone.getSpellId().equals(spellId)) return true;
        return GrimoireAffinity.isUltimateSpellId(spellId) || isThresholdKeySpellId(spellId)
                || isSupernovaSpellId(spellId);
    }

    /** Supernova de Astralis: recompensa de Vesperion, solo para quien la ganó. */
    public static boolean isSupernovaSpellId(String spellId) {
        return CourtSpells.SUPERNOVA_OF_ASTRALIS.get().getSpellId().equals(spellId);
    }

    public static boolean isThresholdKeySpellId(String spellId) {
        return CourtSpells.THRESHOLD_KEY.get().getSpellId().equals(spellId);
    }

    public static boolean isManaZoneSpellId(String spellId) {
        if (spellId == null || spellId.isEmpty()) return false;
        AbstractSpell manaZone = SpiritualSpells.MANA_ZONE.get();
        return manaZone != null && manaZone.getSpellId().equals(spellId);
    }

    /**
     * Enseña al jugador el hechizo único Zona de Maná (Mana Zone) de los Magos de la Corte.
     */
    public static boolean grantManaZone(ServerPlayer player, PlayerRpgData data) {
        if (player == null || data == null || data.hasManaZoneUnlocked()) {
            return false;
        }
        // Desde la v1.4 la Zona de Maná se despierta con 300 de Afinidad del Grimorio (el camino Antimagia no la aprende)
        if (data.isAntiMagicMage() || data.getGrimoireAffinity() < GrimoireAffinity.MANA_ZONE) {
            return false;
        }

        AbstractSpell manaZone = SpiritualSpells.MANA_ZONE.get();
        if (manaZone == null) {
            return false;
        }

        data.setManaZoneUnlocked(true);
        data.unlockGrimoireSpell(manaZone.getSpellId(), 1);

        if (data.isGrimoireSummoned()) {
            ItemStack rebuilt = buildGrimoireStack(player, data);
            Utils.setPlayerSpellbookStack(player, rebuilt);
            PacketDistributor.sendToPlayer(player, new EquipmentChangedPacket());
        }
        ModNetworking.syncToPlayer(player);

        ServerLevel sl = player.serverLevel();
        sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.15F);
        sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1.1F, 1.25F);
        sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.1F, 1.15F);
        sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING,
                player.getX(), player.getY() + 1.1, player.getZ(), 28, 0.45, 0.6, 0.45, 0.12);
        sl.sendParticles(ParticleTypes.ENCHANT,
                player.getX(), player.getY() + 1.2, player.getZ(), 35, 0.5, 0.6, 0.5, 0.12);
        sl.sendParticles(ParticleTypes.END_ROD,
                player.getX(), player.getY() + 1.1, player.getZ(), 18, 0.45, 0.5, 0.45, 0.06);

        player.sendSystemMessage(Component.translatable("tenseicraft.elder_wizard.mana_zone.header"));
        player.sendSystemMessage(Component.translatable("tenseicraft.elder_wizard.mana_zone.speech"));
        player.sendSystemMessage(Component.translatable("tenseicraft.elder_wizard.mana_zone.hint"));

        ModNetworking.sendQuestToast(player, "spell.tenseicraft.mana_zone", "tenseicraft.elder_wizard.mana_zone.toast", true);
        return true;
    }

    /**
     * Lista ordenada de TODOS los hechizos desbloqueados del Grimorio (sin filtrar por el selector
     * de poderes activos), útil para mostrarlos en el selector y permitir reactivarlos.
     */
    public static List<AbstractSpell> collectAllUnlockedGrimoireSpells(PlayerRpgData data, BladeElement element) {
        List<AbstractSpell> result = new ArrayList<>();
        if (data != null && data.isAntiMagicMage()) {
            return com.pablo.tenseicraft.magic.AntiMagicAbility.unlockedSpells(data, AntiMagicBlade.active(data));
        }
        AbstractSpell starter = getStarterSpell(element);
        if (data == null) {
            if (starter != null) result.add(starter);
            return result;
        }
        if (starter != null) {
            data.unlockGrimoireSpell(starter.getSpellId(), 1);
        }
        AbstractSpell manaZone = SpiritualSpells.MANA_ZONE.get();
        if (data.hasManaZoneUnlocked() && manaZone != null) {
            data.unlockGrimoireSpell(manaZone.getSpellId(), 1);
        }
        syncCourtSpells(data, element);

        Map<String, Integer> unlocked = data.getUnlockedGrimoireSpells();
        for (AbstractSpell spell : GrimoireAffinity.getTrack(element)) {
            if (unlocked.containsKey(spell.getSpellId()) && !result.contains(spell)) result.add(spell);
        }
        if (manaZone != null && unlocked.containsKey(manaZone.getSpellId()) && !result.contains(manaZone)) {
            result.add(manaZone);
        }
        AbstractSpell ult = GrimoireAffinity.getUltimateSpell();
        if (ult != null && GrimoireAffinity.hasUltimate(data) && unlocked.containsKey(ult.getSpellId()) && !result.contains(ult)) {
            result.add(ult);
        }
        AbstractSpell key = CourtSpells.THRESHOLD_KEY.get();
        if (unlocked.containsKey(key.getSpellId()) && !result.contains(key)) {
            result.add(key);
        }
        AbstractSpell nova = CourtSpells.SUPERNOVA_OF_ASTRALIS.get();
        if (unlocked.containsKey(nova.getSpellId()) && !result.contains(nova)) {
            result.add(nova);
        }
        for (String id : unlocked.keySet()) {
            if (result.size() >= GRIMOIRE_SLOTS) break;
            AbstractSpell sp = SpellRegistry.getSpell(id);
            if (sp == null || result.contains(sp)) continue;
            if (GrimoireAffinity.isUltimateSpellId(id)) continue;
            if (isSchoolAllowed(element, sp.getSchoolType()) || isUniversalGrimoireSpell(sp)) {
                result.add(sp);
            }
        }
        // El hechizo inicial siempre en la primera ranura
        if (starter != null) {
            result.remove(starter);
            result.add(0, starter);
        }
        return result.size() > GRIMOIRE_SLOTS ? new ArrayList<>(result.subList(0, GRIMOIRE_SLOTS)) : result;
    }

    /**
     * Lista ordenada de hechizos activos que el Grimorio muestra en la rueda (filtrando los ocultados
     * por el jugador en el selector de poderes activos).
     */
    public static List<AbstractSpell> collectGrimoireSpells(PlayerRpgData data, BladeElement element) {
        List<AbstractSpell> all = collectAllUnlockedGrimoireSpells(data, element);
        if (data == null || data.getDisabledWheelSpells().isEmpty()) {
            return all;
        }
        List<AbstractSpell> active = new ArrayList<>();
        for (AbstractSpell sp : all) {
            if (!data.isWheelSpellDisabled(sp.getSpellId())) {
                active.add(sp);
            }
        }
        return active;
    }

    /**
     * Cuenta cuántos hechizos válidos para el elemento actual tiene desbloqueados el jugador en su Grimorio.
     */
    public static int countExpectedGrimoireSpells(PlayerRpgData data, BladeElement element) {
        if (data == null) return 0;
        return collectGrimoireSpells(data, element).size();
    }

    /**
     * Construye o reconstruye la instancia de {@link CourtGrimoireItem} del jugador
     * con los hechizos que le corresponden por Afinidad y los inscritos de su elemento actual.
     */
    public static ItemStack buildGrimoireStack(ServerPlayer player, PlayerRpgData data) {
        // Portadores de un grimorio especial (Tomper / Rana): siguen usando ese libro, también dentro de la Corte
        if (data != null && !data.isAntiMagicMage()
                && !SpecialGrimoireHelper.getChosenPath(player).isEmpty()) {
            return SpecialGrimoireHelper.buildPersonalGrimoire(player, data);
        }
        BladeElement element = ensurePlayerElement(player, data);
        if (data != null) {
            GrimoireAffinity.migrateIfNeeded(player, data);
        }
        List<AbstractSpell> spells = collectGrimoireSpells(data, element);

        ItemStack stack = new ItemStack(ModItems.COURT_GRIMOIRE.get());
        CompoundTag tag = new CompoundTag();
        tag.putString(TAG_GRIMOIRE_OWNER_NAME, player.getScoreboardName());
        tag.putString(TAG_GRIMOIRE_OWNER_UUID, player.getUUID().toString());
        tag.putString(TAG_GRIMOIRE_ELEMENT, element.getId());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));

        ISpellContainer container = ISpellContainer.create(GRIMOIRE_SLOTS, true, true);
        ISpellContainerMutable mutable = container.mutableCopy();

        int slotIdx = 0;
        for (AbstractSpell spell : spells) {
            if (slotIdx >= GRIMOIRE_SLOTS) break;
            int lvl = (data != null) ? data.getUnlockedGrimoireSpells().getOrDefault(spell.getSpellId(), 1) : 1;
            mutable.addSpellAtIndex(spell, Math.max(1, lvl), slotIdx++, true);
        }

        ISpellContainer.set(stack, mutable.toImmutable());
        return stack;
    }

    /** ¿Es uno de los libros que hacen de grimorio personal (Corte, Tomper o Rana)? */
    public static boolean isPersonalGrimoireStack(ItemStack stack) {
        return stack != null && !stack.isEmpty()
                && (stack.is(ModItems.COURT_GRIMOIRE.get()) || SpecialGrimoireHelper.isSpecialGrimoireStack(stack));
    }

    /** El libro que le corresponde invocar a este jugador. */
    public static boolean isExpectedGrimoireItem(ServerPlayer player, PlayerRpgData data, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (data != null && !data.isAntiMagicMage()) {
            if (SpecialGrimoireHelper.hasTomperGrimoire(player)) return stack.is(ModItems.TOMPER_GRIMOIRE.get());
            if (SpecialGrimoireHelper.hasFrogGrimoire(player)) return stack.is(ModItems.FROG_GRIMOIRE.get());
        }
        return stack.is(ModItems.COURT_GRIMOIRE.get());
    }

    public static void equipPersonalGrimoire(ServerPlayer player, PlayerRpgData data) {
        if (player == null || data == null) return;
        ItemStack built = buildGrimoireStack(player, data);
        top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).ifPresent(inv -> {
            inv.getStacksHandler("spellbook").ifPresent(handler -> {
                if (handler.getSlots() > 0) {
                    handler.getStacks().setStackInSlot(0, built);
                }
            });
        });
        PacketDistributor.sendToPlayer(player, new EquipmentChangedPacket());
    }

    public static void spawnElementParticles(ServerLevel level, double x, double y, double z, BladeElement element) {
        int rgb = ModParticles.getElementColorRgb(element);
        SpawnLodestoneVfxPayload.send(
                level, SpawnLodestoneVfxPayload.TYPE_VORTEX_SWIRL,
                x, y, z, 0.0, 1.0, 0.0, rgb, 0.65F, 10);
    }
}
