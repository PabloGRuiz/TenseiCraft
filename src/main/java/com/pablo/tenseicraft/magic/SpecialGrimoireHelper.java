package com.pablo.tenseicraft.magic;

import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.items.SpiritualSwordItem.BladeElement;
import com.pablo.tenseicraft.magic.shadow.ShadowSummonSpells;
import com.pablo.tenseicraft.magic.tomper.TomperSpells;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.ISpellContainer;
import io.redspace.ironsspellbooks.api.spells.ISpellContainerMutable;
import io.redspace.ironsspellbooks.api.spells.SpellData;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import top.theillusivec4.curios.api.CuriosApi;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Gestiona los grimorios alternativos tempranos (Carrete de Tomper y Estrella de la Ranita):
 * <ul>
 *     <li>Permiten usar magia antes del Grimorio del Gremio/Corte.</li>
 *     <li>Incluyen la magia exclusiva de su NPC + los hechizos del Elemento Espiritual innato del jugador.</li>
 *     <li>Elegir uno bloquea definitivamente el Grimorio de la Corte/Gremio y el otro grimorio alternativo.</li>
 * </ul>
 */
public final class SpecialGrimoireHelper {

    public static final String TAG_SPECIAL_GRIMOIRE = "tenseicraft_special_grimoire";
    public static final String PATH_NONE = "";
    public static final String PATH_TOMPER = "tomper";
    public static final String PATH_FROG = "shadow_frog";
    public static final int SPECIAL_SLOTS = 12;

    private SpecialGrimoireHelper() {}

    public static String getChosenPath(Player player) {
        if (player == null) return PATH_NONE;
        return player.getPersistentData().getString(TAG_SPECIAL_GRIMOIRE);
    }

    public static boolean hasSpecialGrimoire(Player player) {
        return !getChosenPath(player).isEmpty();
    }

    public static boolean hasTomperGrimoire(Player player) {
        return PATH_TOMPER.equals(getChosenPath(player));
    }

    public static boolean hasFrogGrimoire(Player player) {
        return PATH_FROG.equals(getChosenPath(player));
    }

    public static void setChosenPath(Player player, String path) {
        if (player != null) {
            player.getPersistentData().putString(TAG_SPECIAL_GRIMOIRE, path != null ? path : PATH_NONE);
        }
    }

    /**
     * Comprueba si el jugador tiene bloqueado elegir un grimorio alternativo específico
     * (por tener ya el Grimorio de la Corte/Gremio o el otro grimorio alternativo).
     */
    public static boolean isBlockedFrom(Player player, PlayerRpgData rpgData, String desiredPath) {
        if (rpgData != null && rpgData.hasCourtGrimoire()) {
            return true;
        }
        String current = getChosenPath(player);
        return !current.isEmpty() && !current.equals(desiredPath);
    }

    /** Comprueba si el jugador tiene equipado o en mano un grimorio alternativo (Tomper o Rana). */
    public static boolean isWearingSpecialGrimoire(Player player) {
        if (player == null) return false;
        if (isSpecialGrimoireStack(player.getMainHandItem()) || isSpecialGrimoireStack(player.getOffhandItem())) {
            return true;
        }
        final boolean[] found = {false};
        CuriosApi.getCuriosInventory(player).ifPresent(inv ->
                inv.getStacksHandler("spellbook").ifPresent(handler -> {
                    for (int i = 0; i < handler.getSlots(); i++) {
                        if (isSpecialGrimoireStack(handler.getStacks().getStackInSlot(i))) {
                            found[0] = true;
                            return;
                        }
                    }
                })
        );
        return found[0];
    }

    public static boolean isSpecialGrimoireStack(ItemStack stack) {
        return stack != null && !stack.isEmpty()
                && (stack.is(ModItems.TOMPER_GRIMOIRE.get()) || stack.is(ModItems.FROG_GRIMOIRE.get()));
    }

    /** Construye el Grimorio del Carrete Vital de Tomper con los hechizos de Tomper + elemento innato del jugador. */
    public static ItemStack buildTomperGrimoire(ServerPlayer player, int stage) {
        PlayerRpgData rpgData = player.getData(ModAttachments.PLAYER_RPG_DATA);
        BladeElement element = GrimoireElementHelper.ensurePlayerElement(player, rpgData);

        ItemStack stack = new ItemStack(ModItems.TOMPER_GRIMOIRE.get());
        writeOwnerAndElement(stack, player, element);

        List<AbstractSpell> spells = new ArrayList<>();
        if (stage >= 1) spells.add(TomperSpells.THREAD_MEND.get());
        if (stage >= 2) spells.add(TomperSpells.SILK_AEGIS.get());
        if (stage >= 3) spells.add(TomperSpells.SUMMON_TOMPER_BEAR.get());
        appendInnateElementSpells(spells, rpgData, element);

        fillContainer(stack, spells);
        return stack;
    }

    /** Construye el Grimorio Estelar de la Rana con las invocaciones sombrías + elemento innato del jugador. */
    public static ItemStack buildFrogGrimoire(ServerPlayer player) {
        PlayerRpgData rpgData = player.getData(ModAttachments.PLAYER_RPG_DATA);
        BladeElement element = GrimoireElementHelper.ensurePlayerElement(player, rpgData);

        ItemStack stack = new ItemStack(ModItems.FROG_GRIMOIRE.get());
        writeOwnerAndElement(stack, player, element);

        List<AbstractSpell> spells = new ArrayList<>();
        spells.add(ShadowSummonSpells.SHADOW_PACK.get());
        spells.add(ShadowSummonSpells.SHADOW_SWARM.get());
        spells.add(ShadowSummonSpells.SHADOW_SENTINEL.get());
        spells.add(ShadowSummonSpells.SHADOW_TOAD.get());
        appendInnateElementSpells(spells, rpgData, element);

        fillContainer(stack, spells);
        return stack;
    }

    /** Versión genérica para la pestaña creativa (sin jugador). */
    public static ItemStack createCreativeFrogGrimoire() {
        ItemStack stack = new ItemStack(ModItems.FROG_GRIMOIRE.get());
        List<AbstractSpell> spells = List.of(
                ShadowSummonSpells.SHADOW_PACK.get(),
                ShadowSummonSpells.SHADOW_SWARM.get(),
                ShadowSummonSpells.SHADOW_SENTINEL.get(),
                ShadowSummonSpells.SHADOW_TOAD.get()
        );
        fillContainer(stack, spells);
        return stack;
    }

    /** Actualiza el Grimorio de Tomper que ya tiene el jugador (en inventario o Curios), o entrega uno nuevo. */
    public static void updateOrGiveTomperGrimoire(ServerPlayer player, int stage) {
        ItemStack rebuilt = buildTomperGrimoire(player, stage);
        final boolean[] replaced = {false};

        CuriosApi.getCuriosInventory(player).ifPresent(inv ->
                inv.getStacksHandler("spellbook").ifPresent(handler -> {
                    for (int i = 0; i < handler.getSlots(); i++) {
                        if (handler.getStacks().getStackInSlot(i).is(ModItems.TOMPER_GRIMOIRE.get())) {
                            handler.getStacks().setStackInSlot(i, rebuilt);
                            replaced[0] = true;
                            return;
                        }
                    }
                })
        );
        if (replaced[0]) return;

        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (player.getInventory().getItem(i).is(ModItems.TOMPER_GRIMOIRE.get())) {
                player.getInventory().setItem(i, rebuilt);
                return;
            }
        }
        if (!player.getInventory().add(rebuilt)) {
            player.drop(rebuilt, false);
        }
    }

    private static void writeOwnerAndElement(ItemStack stack, ServerPlayer player, BladeElement element) {
        CompoundTag tag = new CompoundTag();
        tag.putString(GrimoireElementHelper.TAG_GRIMOIRE_OWNER_NAME, player.getScoreboardName());
        tag.putString(GrimoireElementHelper.TAG_GRIMOIRE_OWNER_UUID, player.getUUID().toString());
        tag.putString(GrimoireElementHelper.TAG_GRIMOIRE_ELEMENT, element.getId());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    private static void appendInnateElementSpells(List<AbstractSpell> out, PlayerRpgData rpgData, BladeElement element) {
        Set<String> seen = new LinkedHashSet<>();
        for (AbstractSpell sp : out) {
            seen.add(sp.getSpellId());
        }
        AbstractSpell starter = GrimoireElementHelper.getStarterSpell(element);
        if (starter != null && seen.add(starter.getSpellId())) {
            out.add(starter);
        }
        if (rpgData != null) {
            for (AbstractSpell sp : GrimoireElementHelper.collectGrimoireSpells(rpgData, element)) {
                if (sp != null && seen.add(sp.getSpellId())) {
                    out.add(sp);
                }
            }
        }
    }

    private static void fillContainer(ItemStack stack, List<AbstractSpell> spells) {
        ISpellContainerMutable mutable = ISpellContainer.create(SPECIAL_SLOTS, true, true).mutableCopy();
        int idx = 0;
        for (AbstractSpell spell : spells) {
            if (idx >= SPECIAL_SLOTS) break;
            if (spell != null) {
                mutable.addSpellAtIndex(spell, 1, idx++, false);
            }
        }
        ISpellContainer.set(stack, mutable.toImmutable());
    }
}
