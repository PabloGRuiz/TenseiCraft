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
 * Gestiona los grimorios únicos tempranos (Carrete de Tomper y Estrella de Croaky):
 * <ul>
 *     <li>Permiten usar magia antes de entrar a la Corte, pero solo la de su Patrono: el elemento propio sigue
 *     dormido hasta que la Corte lo despierta (Rango D y examen con Erika).</li>
 *     <li>Uno por alma: elegir uno cierra el otro y el Grimorio de la Corte (se entra a la Corte con el propio).</li>
 * </ul>
 */
public final class SpecialGrimoireHelper {

    public static final String TAG_SPECIAL_GRIMOIRE = "tenseicraft_special_grimoire";
    public static final String PATH_NONE = "";
    public static final String PATH_TOMPER = "tomper";
    public static final String PATH_FROG = "shadow_frog";
    public static final int SPECIAL_SLOTS = 12;

    private SpecialGrimoireHelper() {}

    /** Etapa de los encargos de Tomper (1..3), guardada por TomperNpcEntity. */
    public static final String TAG_TOMPER_STAGE = "tenseicraft_tomper_stage";
    /** Páginas del grimorio especial ya anunciadas (ids separados por comas). */
    public static final String TAG_SPECIAL_ANNOUNCED = "tenseicraft_special_pages";
    /** Datos del libro para su tooltip: afinidad actual y próxima página. */
    public static final String TAG_BOOK_AFFINITY = "SpecialAffinity";
    public static final String TAG_BOOK_AFFINITY_CAP = "SpecialAffinityCap";
    public static final String TAG_BOOK_NEXT_AT = "SpecialNextAt";
    public static final String TAG_BOOK_NEXT_SPELL = "SpecialNextSpell";

    public static String getChosenPath(Player player) {
        if (player == null) return PATH_NONE;
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data != null && data.hasSpecialGrimoire()) return data.getSpecialGrimoirePath();
        // Migración: antes solo se guardaba en los datos persistentes (que el cliente no ve)
        String legacy = player.getPersistentData().getString(TAG_SPECIAL_GRIMOIRE);
        if (!legacy.isEmpty() && data != null && !player.level().isClientSide()) {
            data.setSpecialGrimoirePath(legacy);
        }
        return legacy;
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
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null) data.setSpecialGrimoirePath(path);
        }
    }

    /**
     * Comprueba si el jugador tiene bloqueado elegir un grimorio alternativo específico
     * (por tener ya el Grimorio de la Corte/Gremio o el otro grimorio alternativo).
     */
    public static boolean isBlockedFrom(Player player, PlayerRpgData rpgData, String desiredPath) {
        String current = getChosenPath(player);
        // Quien entró a la Corte con su grimorio de la Corte ya no puede atar otro
        if (rpgData != null && rpgData.hasCourtGrimoire() && current.isEmpty()) {
            return true;
        }
        return !current.isEmpty() && !current.equals(desiredPath);
    }

    public static int getTomperStage(Player player) {
        return player == null ? 0 : Math.max(1, Math.min(3, player.getPersistentData().getInt(TAG_TOMPER_STAGE)));
    }

    /**
     * Grimorio personal de un portador especial (tecla [X]): la magia de su NPC, su elemento innato
     * y, si ya entró a la Corte, los hechizos que la Corte le fue concediendo. Siempre el mismo libro.
     */
    public static ItemStack buildPersonalGrimoire(ServerPlayer player, PlayerRpgData rpgData) {
        BladeElement element = GrimoireElementHelper.ensurePlayerElement(player, rpgData);
        boolean tomper = hasTomperGrimoire(player);
        ItemStack stack = new ItemStack(tomper ? ModItems.TOMPER_GRIMOIRE.get() : ModItems.FROG_GRIMOIRE.get());
        writeOwnerAndElement(stack, player, element);
        writeProgress(stack, player, rpgData);

        List<AbstractSpell> spells = new ArrayList<>(specialSpells(player));
        appendInnateElementSpells(spells, rpgData, element);
        int slots = Math.max(SPECIAL_SLOTS, Math.min(15, spells.size()));
        ISpellContainerMutable mutable = ISpellContainer.create(slots, true, true).mutableCopy();
        int idx = 0;
        for (AbstractSpell spell : spells) {
            if (idx >= slots) break;
            if (spell == null) continue;
            int lvl = rpgData != null ? rpgData.getUnlockedGrimoireSpells().getOrDefault(spell.getSpellId(), 1) : 1;
            mutable.addSpellAtIndex(spell, Math.max(1, lvl), idx++, true);
        }
        ISpellContainer.set(stack, mutable.toImmutable());
        return stack;
    }

    // =========================================================================
    // Progresión: Afinidad del Grimorio + Rango (un escalón antes que la magia de la Corte)
    // =========================================================================

    /** Página del grimorio especial: hechizo, afinidad necesaria y (solo Tomper) encargo completado. */
    public record SpecialStep(java.util.function.Supplier<AbstractSpell> spell, int affinity, int tomperStage) {}

    public static final List<SpecialStep> TOMPER_TRACK = List.of(
            new SpecialStep(TomperSpells.THREAD_MEND, 0, 0),
            new SpecialStep(TomperSpells.SEWING_NEEDLES, 100, 0),
            new SpecialStep(TomperSpells.SILK_AEGIS, 200, 0),
            new SpecialStep(TomperSpells.SUMMON_TOMPER_BEAR, 400, 0),
            new SpecialStep(TomperSpells.THOUSAND_NEEDLE_STORM, 900, 0));

    public static final List<SpecialStep> FROG_TRACK = List.of(
            new SpecialStep(ShadowSummonSpells.SHADOW_PACK, 0, 0),
            new SpecialStep(ShadowSummonSpells.SHADOW_SWARM, 300, 0),
            new SpecialStep(ShadowSummonSpells.SHADOW_SENTINEL, 600, 0),
            new SpecialStep(ShadowSummonSpells.SHADOW_TOAD, 900, 0));

    public static List<SpecialStep> trackFor(String path) {
        if (PATH_TOMPER.equals(path)) return TOMPER_TRACK;
        if (PATH_FROG.equals(path)) return FROG_TRACK;
        return List.of();
    }

    /** Afinidad que pide una página de la Rana (para el filtro de las invocaciones sombrías). -1 si no es suya. */
    public static int frogAffinityFor(String spellId) {
        for (SpecialStep step : FROG_TRACK) {
            if (step.spell().get().getSpellId().equals(spellId)) return step.affinity();
        }
        return -1;
    }

    private static boolean stepUnlocked(SpecialStep step, int affinity, int tomperStage) {
        return affinity >= step.affinity() && (step.tomperStage() <= 0 || tomperStage >= step.tomperStage());
    }

    /** Hechizos propios del camino especial ya desbloqueados (sin el elemento innato). */
    public static List<AbstractSpell> specialSpells(Player player) {
        List<AbstractSpell> spells = new ArrayList<>();
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        int affinity = data != null ? data.getGrimoireAffinity() : 0;
        String path = getChosenPath(player);
        int stage = PATH_TOMPER.equals(path) ? getTomperStage(player) : 0;
        for (SpecialStep step : trackFor(path)) {
            if (stepUnlocked(step, affinity, stage)) spells.add(step.spell().get());
        }
        return spells;
    }

    /** Próxima página por desbloquear, o null si ya están todas. */
    @org.jetbrains.annotations.Nullable
    public static SpecialStep nextStep(Player player) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        int affinity = data != null ? data.getGrimoireAffinity() : 0;
        String path = getChosenPath(player);
        int stage = PATH_TOMPER.equals(path) ? getTomperStage(player) : 0;
        for (SpecialStep step : trackFor(path)) {
            if (!stepUnlocked(step, affinity, stage)) return step;
        }
        return null;
    }

    /**
     * Anuncia las páginas nuevas del grimorio especial (afinidad o encargo de Tomper) y rehace el libro.
     * Idempotente: recuerda qué páginas ya se anunciaron.
     *
     * @return true si hubo alguna página nueva
     */
    public static boolean processSpecialMilestones(ServerPlayer player, PlayerRpgData data) {
        if (player == null || data == null || data.isAntiMagicMage() || !hasSpecialGrimoire(player)) return false;
        CompoundTag pd = player.getPersistentData();
        boolean first = !pd.contains(TAG_SPECIAL_ANNOUNCED);
        Set<String> announced = new LinkedHashSet<>();
        for (String id : pd.getString(TAG_SPECIAL_ANNOUNCED).split(",")) {
            if (!id.isBlank()) announced.add(id);
        }
        List<AbstractSpell> fresh = new ArrayList<>();
        for (AbstractSpell spell : specialSpells(player)) {
            if (announced.add(spell.getSpellId())) fresh.add(spell);
        }
        if (fresh.isEmpty()) {
            if (first) pd.putString(TAG_SPECIAL_ANNOUNCED, "");
            return false;
        }
        pd.putString(TAG_SPECIAL_ANNOUNCED, String.join(",", announced));

        if (data.isGrimoireSummoned()) {
            io.redspace.ironsspellbooks.api.util.Utils.setPlayerSpellbookStack(player, buildPersonalGrimoire(player, data));
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,
                    new io.redspace.ironsspellbooks.network.EquipmentChangedPacket());
        }
        com.pablo.tenseicraft.network.ModNetworking.syncToPlayer(player);
        if (first) return true; // primera vez (o jugador anterior a la progresión): sin fanfarria

        var sl = player.serverLevel();
        sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                net.minecraft.sounds.SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, net.minecraft.sounds.SoundSource.PLAYERS, 0.9F, 1.15F);
        sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                net.minecraft.sounds.SoundEvents.BOOK_PAGE_TURN, net.minecraft.sounds.SoundSource.PLAYERS, 1.1F, 1.1F);
        sl.sendParticles(hasFrogGrimoire(player) ? net.minecraft.core.particles.ParticleTypes.REVERSE_PORTAL
                        : net.minecraft.core.particles.ParticleTypes.END_ROD,
                player.getX(), player.getY() + 1.2D, player.getZ(), 30, 0.5D, 0.7D, 0.5D, 0.05D);
        String bookKey = hasFrogGrimoire(player) ? "item.tenseicraft.frog_grimoire" : "item.tenseicraft.tomper_grimoire";
        for (AbstractSpell spell : fresh) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("tenseicraft.grimoire.special.page_unlocked",
                    net.minecraft.network.chat.Component.translatable(spell.getComponentId())
                            .withStyle(net.minecraft.ChatFormatting.AQUA, net.minecraft.ChatFormatting.BOLD),
                    net.minecraft.network.chat.Component.translatable(bookKey)));
            com.pablo.tenseicraft.network.ModNetworking.sendQuestToast(player, spell.getComponentId(),
                    "tenseicraft.grimoire.affinity.toast", true);
        }
        return true;
    }

    /** Cuántos hechizos debería tener el grimorio personal especial (para detectar que hay que rehacerlo). */
    public static int expectedPersonalSpellCount(ServerPlayer player, PlayerRpgData rpgData) {
        BladeElement element = GrimoireElementHelper.resolvePlayerElement(player, rpgData);
        List<AbstractSpell> spells = new ArrayList<>(specialSpells(player));
        appendInnateElementSpells(spells, rpgData, element);
        return Math.min(Math.max(SPECIAL_SLOTS, Math.min(15, spells.size())), spells.size());
    }

    /**
     * Ata el grimorio especial al jugador como grimorio personal (sin objeto en el inventario):
     * se invoca y guarda con [X]. Si ya estaba invocado, se rehace con los hechizos nuevos.
     */
    public static void bindPersonalGrimoire(ServerPlayer player, String path) {
        setChosenPath(player, path);
        removeStraySpecialGrimoires(player);
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data != null) {
            if (data.isGrimoireSummoned()) {
                io.redspace.ironsspellbooks.api.util.Utils.setPlayerSpellbookStack(player, buildPersonalGrimoire(player, data));
                net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,
                        new io.redspace.ironsspellbooks.network.EquipmentChangedPacket());
            }
        }
        com.pablo.tenseicraft.network.ModNetworking.syncToPlayer(player);
        player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("tenseicraft.grimoire.special_bound")
                .withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE));
        if (data != null) {
            processSpecialMilestones(player, data);
            SpecialStep next = nextStep(player);
            if (next != null) {
                boolean needsStage = data.getGrimoireAffinity() >= next.affinity();
                player.sendSystemMessage(net.minecraft.network.chat.Component.translatable(needsStage
                                ? "tenseicraft.grimoire.special.next_page_stage" : "tenseicraft.grimoire.special.next_page",
                        net.minecraft.network.chat.Component.translatable(next.spell().get().getComponentId())
                                .withStyle(net.minecraft.ChatFormatting.AQUA),
                        next.affinity(), data.getGrimoireAffinity()).withStyle(net.minecraft.ChatFormatting.GRAY));
            }
        }
    }

    /** Los grimorios especiales ya no son objetos sueltos: se quitan del inventario si aparecen. */
    public static void removeStraySpecialGrimoires(ServerPlayer player) {
        var items = player.getInventory().items;
        for (int i = 0; i < items.size(); i++) {
            if (isSpecialGrimoireStack(items.get(i))) items.set(i, ItemStack.EMPTY);
        }
        if (isSpecialGrimoireStack(player.getOffhandItem())) {
            player.getInventory().offhand.set(0, ItemStack.EMPTY);
        }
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
        // Ahora es un grimorio personal: se ata al jugador y se invoca con [X]
        player.getPersistentData().putInt(TAG_TOMPER_STAGE, Math.max(stage, player.getPersistentData().getInt(TAG_TOMPER_STAGE)));
        bindPersonalGrimoire(player, PATH_TOMPER);
    }

    /** Antiguo reparto como objeto físico (ya no se usa). */
    @Deprecated
    public static void giveTomperGrimoireItem(ServerPlayer player, int stage) {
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

    /** Afinidad y próxima página en los datos del libro (para el tooltip en el cliente). */
    private static void writeProgress(ItemStack stack, ServerPlayer player, PlayerRpgData rpgData) {
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = cd != null ? cd.copyTag() : new CompoundTag();
        tag.putInt(TAG_BOOK_AFFINITY, rpgData != null ? rpgData.getGrimoireAffinity() : 0);
        tag.putInt(TAG_BOOK_AFFINITY_CAP, rpgData != null ? GrimoireAffinity.maxForRank(rpgData) : 0);
        SpecialStep next = nextStep(player);
        if (next != null) {
            tag.putInt(TAG_BOOK_NEXT_AT, next.affinity());
            tag.putString(TAG_BOOK_NEXT_SPELL, next.spell().get().getComponentId());
        }
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    /** Tooltip común de los grimorios especiales: afinidad y próxima página. */
    public static void appendProgressTooltip(ItemStack stack, List<net.minecraft.network.chat.Component> tooltip) {
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        if (cd == null) return;
        CompoundTag tag = cd.copyTag();
        if (!tag.contains(TAG_BOOK_AFFINITY)) return;
        int affinity = tag.getInt(TAG_BOOK_AFFINITY);
        int cap = tag.getInt(TAG_BOOK_AFFINITY_CAP);
        boolean hasNext = tag.contains(TAG_BOOK_NEXT_SPELL);
        int nextAt = tag.getInt(TAG_BOOK_NEXT_AT);
        String nextSpell = tag.getString(TAG_BOOK_NEXT_SPELL);
        // Los datos del libro son una foto de cuando se armó: si lo mira su dueño, usamos sus datos sincronizados
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            Player local = ClientAccess.localPlayer();
            String owner = tag.getString(GrimoireElementHelper.TAG_GRIMOIRE_OWNER_UUID);
            PlayerRpgData data = local != null ? local.getData(ModAttachments.PLAYER_RPG_DATA) : null;
            if (data != null && data.hasSpecialGrimoire()
                    && (owner.isEmpty() || owner.equals(local.getUUID().toString()))) {
                affinity = data.getGrimoireAffinity();
                cap = GrimoireAffinity.maxForRank(data);
                SpecialStep next = nextStep(local);
                hasNext = next != null;
                if (next != null) {
                    nextAt = next.affinity();
                    nextSpell = next.spell().get().getComponentId();
                }
            }
        }
        tooltip.add(net.minecraft.network.chat.Component.translatable("item.tenseicraft.court_grimoire.affinity",
                affinity, cap)
                .withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE));
        if (hasNext) {
            tooltip.add(net.minecraft.network.chat.Component.translatable("item.tenseicraft.court_grimoire.next_milestone",
                    nextAt,
                    net.minecraft.network.chat.Component.translatable(nextSpell))
                    .withStyle(net.minecraft.ChatFormatting.GRAY));
        } else {
            tooltip.add(net.minecraft.network.chat.Component.translatable("item.tenseicraft.special_grimoire.all_pages")
                    .withStyle(net.minecraft.ChatFormatting.GOLD));
        }
    }

    /**
     * El elemento propio del portador sigue dormido hasta que entra a la Corte: antes, el grimorio especial solo
     * trae la magia de su Patrono. Al unirse, la Corte despierta el elemento e inscribe su pista en el mismo libro.
     */
    private static void appendInnateElementSpells(List<AbstractSpell> out, PlayerRpgData rpgData, BladeElement element) {
        if (rpgData == null || !rpgData.hasCourtGrimoire()) return;
        Set<String> seen = new LinkedHashSet<>();
        for (AbstractSpell sp : out) {
            seen.add(sp.getSpellId());
        }
        AbstractSpell starter = GrimoireElementHelper.getStarterSpell(element);
        if (starter != null && seen.add(starter.getSpellId())) {
            out.add(starter);
        }
        for (AbstractSpell sp : GrimoireElementHelper.collectGrimoireSpells(rpgData, element)) {
            if (sp != null && seen.add(sp.getSpellId())) {
                out.add(sp);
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

    /** Acceso aislado a clases de cliente (solo se carga si dist == CLIENT). */
    private static final class ClientAccess {
        private static Player localPlayer() {
            return net.minecraft.client.Minecraft.getInstance().player;
        }
    }
}
