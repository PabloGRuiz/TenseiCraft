package com.pablo.tenseicraft.quests;

import com.pablo.tenseicraft.court.CourtProgress;
import com.pablo.tenseicraft.data.CourtMagePath;
import com.pablo.tenseicraft.data.ExtraElement;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.magic.SpecialGrimoireHelper;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.world.arena.PatronArenaManager;
import com.pablo.tenseicraft.world.arena.PatronArenaManager.Patron;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

/**
 * "Ganarse el favor" de un Patrono de magia temprana (Croaky o Tomper): una sola misión con tres pasos, como las
 * principales.
 * <ol>
 *     <li>Traerle lo que pide (Croaky: Polvo del Vacío; Tomper: hierro y lana para sus agujas e hilos).</li>
 *     <li>Superar su prueba de combate contra su invocación gigante, en su arena ({@link PatronArenaManager}).</li>
 *     <li>Volver a hablarle para recibir su poder.</li>
 * </ol>
 * Solo se puede recibir el poder de uno de los dos (un grimorio único por alma). El elemento propio del jugador sigue
 * dormido hasta entrar a la Corte; y quien estaba destinado a la Antimagia pierde ese destino.
 */
public final class PatronFavorQuests {

    public static final String Q_CROAKY = "shadow_frog_favor";
    public static final String Q_TOMPER = "tomper_favor";

    /** Progreso = pasos cumplidos (el Diario lista los pasos de "tenseicraft.quest.<id>.stepN"). */
    public static final int P_GATHER = 0;
    public static final int P_TRIAL = 1;
    public static final int P_RETURN = 3;
    public static final int STEPS = 3;

    public static final int CROAKY_DUST = 20;
    public static final int TOMPER_IRON = 12;
    public static final int TOMPER_WOOL = 16;

    /** Estado para el marcador sobre la cabeza y los botones del diálogo. */
    public static final int STATE_OFFER = 0;
    public static final int STATE_GATHER = 1;
    public static final int STATE_GATHER_READY = 2;
    public static final int STATE_TRIAL = 3;
    public static final int STATE_RETURN = 4;
    public static final int STATE_DONE = 5;
    public static final int STATE_BLOCKED = 6;

    private PatronFavorQuests() {}

    public static String questId(Patron patron) {
        return patron == Patron.CROAKY ? Q_CROAKY : Q_TOMPER;
    }

    public static String path(Patron patron) {
        return patron == Patron.CROAKY ? SpecialGrimoireHelper.PATH_FROG : SpecialGrimoireHelper.PATH_TOMPER;
    }

    public static boolean isPatronQuest(@Nullable String questId) {
        return Q_CROAKY.equals(questId) || Q_TOMPER.equals(questId);
    }

    // =====================================================================
    // Estado (servidor y cliente: solo datos sincronizados + inventario)
    // =====================================================================

    public static int state(@Nullable Player player, Patron patron, @Nullable PlayerRpgData rpg, @Nullable PlayerQuestData q) {
        if (player == null || q == null) return STATE_OFFER;
        String path = rpg != null && rpg.hasSpecialGrimoire() ? rpg.getSpecialGrimoirePath() : "";
        if (path(patron).equals(path)) return STATE_DONE;
        String id = questId(patron);
        if (q.isQuestClaimed(id)) return STATE_DONE;
        if (!path.isEmpty() || (rpg != null && rpg.hasCourtGrimoire())) return STATE_BLOCKED;
        if (!q.isQuestActive(id)) return STATE_OFFER;
        int progress = q.getProgress(id);
        if (progress >= P_RETURN) return STATE_RETURN;
        if (progress >= P_TRIAL) return STATE_TRIAL;
        return hasMaterials(player, patron) ? STATE_GATHER_READY : STATE_GATHER;
    }

    private static final Predicate<ItemStack> WOOL = s -> s.is(ItemTags.WOOL);

    public static boolean hasMaterials(Player player, Patron patron) {
        if (patron == Patron.CROAKY) {
            return player.getInventory().countItem(ModItems.VOID_DUST.get()) >= CROAKY_DUST;
        }
        return count(player, s -> s.is(Items.IRON_INGOT)) >= TOMPER_IRON && count(player, WOOL) >= TOMPER_WOOL;
    }

    // =====================================================================
    // Interacción (botón principal del diálogo). Devuelve la línea que dice el Patrono.
    // =====================================================================

    public static String onInteract(ServerPlayer p, Patron patron) {
        PlayerQuestData q = p.getData(ModAttachments.PLAYER_QUEST_DATA);
        PlayerRpgData d = p.getData(ModAttachments.PLAYER_RPG_DATA);
        if (q == null || d == null) return line(patron, "idle.0");
        migrateLegacy(p, patron, q, d);
        String id = questId(patron);

        switch (state(p, patron, d, q)) {
            case STATE_DONE -> {
                // Misión hecha pero sin poder (por ejemplo, tras un error): se concede ahora
                if (!path(patron).equals(SpecialGrimoireHelper.getChosenPath(p))) {
                    grantPower(p, patron, d);
                    return line(patron, "reward");
                }
                return line(patron, "idle." + p.getRandom().nextInt(3));
            }
            case STATE_BLOCKED -> {
                return line(patron, "blocked");
            }
            case STATE_OFFER -> {
                if (q.acceptQuest(id)) {
                    q.setPinnedQuestId(id);
                    Quest quest = QuestRegistry.getQuest(id);
                    if (quest != null) {
                        p.displayClientMessage(Component.translatable("tenseicraft.patron.accepted", quest.getTitle())
                                .withStyle(ChatFormatting.LIGHT_PURPLE), true);
                        ModNetworking.sendQuestToast(p, quest.titleKey(), "", false);
                    }
                    ModNetworking.syncQuestsToPlayer(p);
                }
                return line(patron, "offer");
            }
            case STATE_GATHER -> {
                return missingLine(p, patron);
            }
            case STATE_GATHER_READY -> {
                if (patron == Patron.CROAKY) {
                    consume(p, s -> s.is(ModItems.VOID_DUST.get()), CROAKY_DUST);
                } else {
                    consume(p, s -> s.is(Items.IRON_INGOT), TOMPER_IRON);
                    consume(p, WOOL, TOMPER_WOOL);
                }
                q.setProgress(id, P_TRIAL);
                ModNetworking.syncQuestsToPlayer(p);
                ModNetworking.sendQuestToast(p, "tenseicraft.quest." + id + ".title", "1/" + STEPS, false);
                p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7F, 1.35F);
                return line(patron, "gathered");
            }
            case STATE_TRIAL -> {
                return line(patron, "trial_ask");
            }
            case STATE_RETURN -> {
                q.setProgress(id, P_RETURN);
                q.failQuest(id);
                q.markClaimed(id);
                Quest quest = QuestRegistry.getQuest(id);
                if (quest != null) {
                    if (quest.rewardXp() > 0) {
                        p.giveExperiencePoints(quest.rewardXp());
                        if (d.hasDivineBlessingUnlocked()) d.addRpgXp(p, Math.max(40, quest.rewardXp() / 3));
                    }
                    ModNetworking.sendQuestToast(p, quest.titleKey(), "", true);
                }
                p.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.4F, 1.2F);
                ModNetworking.syncQuestsToPlayer(p);
                grantPower(p, patron, d);
                return line(patron, "reward");
            }
            default -> {
                return line(patron, "idle.0");
            }
        }
    }

    /** Lo que dice el Patrono al abrir su diálogo, sin cambiar nada. */
    public static String defaultLine(ServerPlayer p, Patron patron, int state) {
        return switch (state) {
            case STATE_OFFER -> line(patron, "intro");
            case STATE_GATHER -> missingLine(p, patron);
            case STATE_GATHER_READY -> line(patron, "gather_ready");
            case STATE_TRIAL -> line(patron, "trial_ask");
            case STATE_RETURN -> line(patron, "trial_won");
            case STATE_BLOCKED -> line(patron, "blocked");
            default -> line(patron, "idle." + p.getRandom().nextInt(3));
        };
    }

    private static String missingLine(ServerPlayer p, Patron patron) {
        return patron == Patron.CROAKY
                ? com.pablo.tenseicraft.network.OpenNpcDialoguePayload.encodeText(key(patron, "missing"),
                Math.max(0, CROAKY_DUST - p.getInventory().countItem(ModItems.VOID_DUST.get())))
                : com.pablo.tenseicraft.network.OpenNpcDialoguePayload.encodeText(key(patron, "missing"),
                Math.max(0, TOMPER_IRON - count(p, s -> s.is(Items.IRON_INGOT))),
                Math.max(0, TOMPER_WOOL - count(p, WOOL)));
    }

    /** Botón "Comenzar la prueba": lleva al jugador a la arena del Patrono. */
    public static boolean startTrial(ServerPlayer p, Patron patron) {
        PlayerQuestData q = p.getData(ModAttachments.PLAYER_QUEST_DATA);
        PlayerRpgData d = p.getData(ModAttachments.PLAYER_RPG_DATA);
        if (state(p, patron, d, q) != STATE_TRIAL) return false;
        return PatronArenaManager.enter(p, patron);
    }

    /** La invocación gigante cayó: queda volver con el Patrono. */
    public static void onTrialWon(ServerPlayer p, Patron patron) {
        PlayerQuestData q = p.getData(ModAttachments.PLAYER_QUEST_DATA);
        String id = questId(patron);
        if (q == null || !q.isQuestActive(id)) return;
        q.setProgress(id, P_RETURN);
        ModNetworking.syncQuestsToPlayer(p);
        ModNetworking.sendQuestToast(p, "tenseicraft.quest." + id + ".title", "2/" + STEPS, false);
    }

    // =====================================================================
    // El poder del Patrono
    // =====================================================================

    private static void grantPower(ServerPlayer p, Patron patron, PlayerRpgData d) {
        if (patron == Patron.CROAKY) {
            d.unlockExtraElement(ExtraElement.SHADOW);
            SpecialGrimoireHelper.bindPersonalGrimoire(p, SpecialGrimoireHelper.PATH_FROG);
            com.pablo.tenseicraft.skills.WorldVoice.announce(p, "habilidad_desbloqueada",
                    Component.translatable("tenseicraft.voz.extra_element_shadow"));
            p.serverLevel().sendParticles(ParticleTypes.SQUID_INK, p.getX(), p.getY() + 1.0D, p.getZ(), 40, 0.6D, 0.8D, 0.6D, 0.05D);
            p.serverLevel().sendParticles(ParticleTypes.REVERSE_PORTAL, p.getX(), p.getY() + 1.0D, p.getZ(), 40, 0.6D, 0.8D, 0.6D, 0.1D);
            p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.0F, 0.6F);
        } else {
            p.getPersistentData().putInt(SpecialGrimoireHelper.TAG_TOMPER_STAGE, 3);
            SpecialGrimoireHelper.bindPersonalGrimoire(p, SpecialGrimoireHelper.PATH_TOMPER);
            ItemStack needle = new ItemStack(ModItems.TOMPER_NEEDLE.get());
            if (!p.getInventory().add(needle)) p.drop(needle, false);
            p.serverLevel().sendParticles(ParticleTypes.CHERRY_LEAVES, p.getX(), p.getY() + 1.2D, p.getZ(), 30, 0.6D, 0.5D, 0.6D, 0.05D);
            p.serverLevel().sendParticles(ParticleTypes.HEART, p.getX(), p.getY() + 1.4D, p.getZ(), 8, 0.4D, 0.3D, 0.4D, 0.02D);
            p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 1.2F);
        }
        sealAntiMagicDestiny(p, d);
        ModNetworking.syncToPlayer(p);
        com.pablo.tenseicraft.skills.SendaSpells.scheduleWheelRefresh(p, 5);
    }

    /**
     * Quien recibe la magia de un Patrono ya no puede ser un mago sin magia: si su destino era la Antimagia
     * (y aún no recibió ese grimorio), queda como alma noble.
     */
    public static void sealAntiMagicDestiny(ServerPlayer p, PlayerRpgData d) {
        if (d.hasCourtGrimoire()) return;
        if (d.getCourtPath() == CourtMagePath.ANTIMAGIC) {
            d.setCourtPath(CourtMagePath.NOBLE);
        }
        PlayerQuestData q = p.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (q != null && q.isQuestActive(CourtProgress.Q_ERIKA_TRIAL)) {
            q.failQuest(CourtProgress.Q_ERIKA_TRIAL);
            ModNetworking.syncQuestsToPlayer(p);
        }
    }

    // =====================================================================
    // Partidas anteriores (cadena de encargos antigua)
    // =====================================================================

    private static void migrateLegacy(ServerPlayer p, Patron patron, PlayerQuestData q, PlayerRpgData d) {
        if (patron != Patron.CROAKY) return;
        boolean changed = false;
        for (String old : ShadowFrogQuests.LEGACY_CHAIN) {
            if (q.isQuestActive(old)) {
                q.failQuest(old);
                changed = true;
            }
        }
        // Quien ya completó la cadena vieja y tiene la Sombra cuenta como hecho
        if (d.hasExtraElement(ExtraElement.SHADOW) && !q.isQuestClaimed(Q_CROAKY)
                && SpecialGrimoireHelper.PATH_FROG.equals(SpecialGrimoireHelper.getChosenPath(p))) {
            q.markClaimed(Q_CROAKY);
            changed = true;
        }
        if (changed) ModNetworking.syncQuestsToPlayer(p);
    }

    // =====================================================================
    // Utilidades
    // =====================================================================

    private static String key(Patron patron, String suffix) {
        return "tenseicraft.patron." + patron.id() + "." + suffix;
    }

    /** Clave de la línea: el cliente la traduce al abrir el diálogo. */
    public static String line(Patron patron, String suffix) {
        return key(patron, suffix);
    }

    private static int count(Player player, Predicate<ItemStack> predicate) {
        int total = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!stack.isEmpty() && predicate.test(stack)) total += stack.getCount();
        }
        return total;
    }

    private static void consume(ServerPlayer player, Predicate<ItemStack> predicate, int count) {
        int remaining = count;
        for (int i = 0; i < player.getInventory().getContainerSize() && remaining > 0; i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!stack.isEmpty() && predicate.test(stack)) {
                int take = Math.min(remaining, stack.getCount());
                stack.shrink(take);
                remaining -= take;
            }
        }
    }
}
