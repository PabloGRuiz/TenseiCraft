package com.pablo.tenseicraft.skills;

import com.pablo.tenseicraft.data.MasteryPerk;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.network.SkillUnlockedPayload;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;

/**
 * Reglas del árbol de habilidades: niveles, puntos, mejoras, hazañas y reinicio.
 *
 * <p>Puntos ganados = (nivel RPG − 1) + 3 por rango ascendido + 1 por facción a la que perteneces.</p>
 */
public final class SkillTree {

    public static final int POINTS_PER_RANK = 3;
    public static final int RESPEC_BASE_COST = 300;
    public static final int RESPEC_COST_PER_POINT = 25;

    private SkillTree() {}

    // ------------------------------------------------------------------ niveles

    /** Nivel real almacenado del nodo (ignora si el jugador lo desactivó temporalmente). */
    public static int rawLevel(@Nullable PlayerRpgData data, SkillNode node) {
        if (data == null) return 0;
        if (node.isMastery()) {
            MasteryPerk perk = node.getMasteryPerk();
            return perk == null ? 0 : data.getMasteryRank(perk);
        }
        int stored = data.getSkillTree().getLevel(node.getId());
        if (stored == 0 && node.grantsFreeLevel() && isUnlocked(data, node)) return 1;
        return stored;
    }

    /** Nivel efectivo del nodo en combate/HUD: devuelve 0 si el jugador desactivó esta habilidad pasiva. */
    public static int level(@Nullable PlayerRpgData data, SkillNode node) {
        if (data == null) return 0;
        if (isToggleablePassive(node) && data.getSkillTree().isDisabled(node.getId())) return 0;
        return rawLevel(data, node);
    }

    /** Indica si un nodo del árbol puede activarse/desactivarse manualmente (todas las habilidades no-hechizo). */
    public static boolean isToggleablePassive(@Nullable SkillNode node) {
        if (node == null) return false;
        // Las activas/finales de Senda ya se gestionan en el Selector de Poderes Activos
        return node.getKind() != SkillNode.Kind.ACTIVE && node.getKind() != SkillNode.Kind.FINAL;
    }

    public static boolean isDisabled(@Nullable PlayerRpgData data, @Nullable SkillNode node) {
        return data != null && node != null && isToggleablePassive(node)
                && data.getSkillTree().isDisabled(node.getId());
    }

    public static boolean togglePassive(ServerPlayer player, SkillNode node) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || !isToggleablePassive(node) || rawLevel(data, node) <= 0) return false;
        boolean nowDisabled = data.getSkillTree().toggleDisabled(node.getId());
        com.pablo.tenseicraft.events.ModAttributesHandler.updatePlayerAttributes(player);
        ModNetworking.syncToPlayer(player);
        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.5F, nowDisabled ? 0.8F : 1.25F);
        return true;
    }

    public static int level(@Nullable Player player, SkillNode node) {
        return player == null ? 0 : level(player.getData(ModAttachments.PLAYER_RPG_DATA), node);
    }

    public static boolean isUnlocked(PlayerRpgData data, SkillNode node) {
        return switch (node) {
            case DASH -> data.hasSkill("agility_dash");
            case DOUBLE_JUMP -> data.hasSkill("agility_double_jump");
            case PERCEPTION -> data.hasSkill("enhanced_perception");
            default -> {
                if (node.getUnlock() == SkillNode.Unlock.FACTION) {
                    yield node.getFactionTech() != null && node.getFactionTech().has(data);
                }
                if (node.getUnlock() == SkillNode.Unlock.RANK) {
                    yield node.getSenda() != null && node.getSenda() == senda(data)
                            && data.getRank().getIndex() >= node.rankRequiredFor(1);
                }
                yield node.getUnlock() == SkillNode.Unlock.INNATE || node.isMastery()
                        || data.getSkillTree().isUnlockedFlag(node.getId());
            }
        };
    }

    // ------------------------------------------------------------------ Senda y Habilidad Única

    @Nullable
    public static Senda senda(@Nullable PlayerRpgData data) {
        return data == null ? null : Senda.byId(data.getSkillTree().getSenda());
    }

    @Nullable
    public static UniqueSkill unique(@Nullable PlayerRpgData data) {
        return data == null ? null : UniqueSkill.byId(data.getSkillTree().getUnique());
    }

    public static boolean hasSenda(@Nullable Player player, Senda s) {
        return player != null && senda(player.getData(ModAttachments.PLAYER_RPG_DATA)) == s;
    }

    /** Puntos invertidos en la Senda (la activa inicial no cuenta su nivel I gratis). */
    public static int sendaPoints(PlayerRpgData data) {
        int spent = 0;
        for (SkillNode node : SkillNode.values()) {
            if (node.getSenda() == null || node.getSenda() != senda(data)) continue;
            int lv = rawLevel(data, node);
            int free = node.grantsFreeLevel() && isUnlocked(data, node) ? 1 : 0;
            for (int l = free + 1; l <= lv; l++) spent += SkillNode.costOf(l);
        }
        return spent;
    }

    /** Desventaja de la Senda: 5% de base y +5% por cada 8 puntos invertidos, hasta 20%. */
    public static double drawback(PlayerRpgData data) {
        if (senda(data) == null) return 0;
        return Math.min(0.20, 0.05 + 0.05 * (sendaPoints(data) / 8));
    }

    /** Elige la Senda (una sola vez). Regala el nivel I de su activa inicial. */
    public static boolean chooseSenda(ServerPlayer player, Senda chosen) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || !data.getSkillTree().isAwakened() || !data.hasMetWorldTraveler()
                || senda(data) != null) return false;
        data.getSkillTree().setSenda(chosen.getId());
        ModNetworking.syncToPlayer(player);
        refreshSpellWheel(player);
        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.9F, 1.1F);
        WorldVoice.announce(player, chosen.getVoiceId(), Component.translatable("tenseicraft.voz." + chosen.getVoiceId()));
        player.sendSystemMessage(Component.translatable("tenseicraft.senda.chosen_chat", chosen.getName()));
        return true;
    }

    /** Pide a Iron's que vuelva a armar la rueda de hechizos (para mostrar las activas de la Senda). */
    public static void refreshSpellWheel(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new io.redspace.ironsspellbooks.network.EquipmentChangedPacket());
    }

    /** Sortea una Habilidad Única si aún no tiene. */
    public static UniqueSkill assignUnique(ServerPlayer player, PlayerRpgData data) {
        UniqueSkill current = unique(data);
        if (current != null) return current;
        UniqueSkill[] all = UniqueSkill.values();
        UniqueSkill picked = all[player.getRandom().nextInt(all.length)];
        data.getSkillTree().setUnique(picked.getId());
        return picked;
    }

    /** Precio de la próxima Ofrenda a los dioses: 500, 1500 y luego 4000 Tenc. */
    public static int offeringCost(PlayerRpgData data) {
        int n = data.getSkillTree().getOfferings();
        return n <= 0 ? 500 : n == 1 ? 1500 : 4000;
    }

    /** Elige la rama de rango C de la Habilidad Única ("a" o "b"). Solo si no tiene una ya. */
    public static boolean chooseUniqueBranch(ServerPlayer player, String ab) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        UniqueSkill u = unique(data);
        if (u == null || (!"a".equals(ab) && !"b".equals(ab))) return false;
        if (data.getRank().getIndex() < UniqueSkill.TIER_BRANCH || !data.getSkillTree().getUniqueBranch().isEmpty()) return false;
        data.getSkillTree().setUniqueBranch(ab);
        ModNetworking.syncToPlayer(player);
        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.9F, 1.3F);
        WorldVoice.announce(player, u.branchVoice(ab), Component.translatable("tenseicraft.voz." + u.branchVoice(ab)));
        player.sendSystemMessage(Component.translatable("tenseicraft.unique.branch.chosen_chat", u.branchName(ab), u.branchDesc(ab)));
        return true;
    }

    /**
     * Ofrenda a los dioses: paga Tenc y la Voz del Mundo sortea otra Habilidad Única (nunca la misma).
     * La nueva llega al rango actual; solo se pierde la rama de rango C, que se vuelve a elegir.
     */
    public static boolean makeOffering(ServerPlayer player) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        UniqueSkill current = unique(data);
        if (data == null || current == null || !data.getSkillTree().isAwakened()) return false;
        int cost = offeringCost(data);
        if (data.getTencsBalance() < cost) {
            WorldVoice.announce(player, "ofrenda_insuficiente", Component.translatable("tenseicraft.voz.ofrenda_insuficiente"));
            player.sendSystemMessage(Component.translatable("tenseicraft.unique.offering.not_enough", cost, data.getTencsBalance()));
            return false;
        }
        data.addTencsBalance(-cost);
        java.util.List<UniqueSkill> others = new java.util.ArrayList<>(java.util.List.of(UniqueSkill.values()));
        others.remove(current);
        UniqueSkill picked = others.get(player.getRandom().nextInt(others.size()));
        SkillTreeData tree = data.getSkillTree();
        tree.setUnique(picked.getId());
        tree.setUniqueBranch("");
        tree.setOfferings(tree.getOfferings() + 1);
        ModNetworking.syncToPlayer(player);
        refreshSpellWheel(player);

        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0F, 0.8F);
        WorldVoice.announce(player, "ofrenda_aceptada", Component.translatable("tenseicraft.voz.ofrenda_aceptada"));
        WorldVoice.announceLater(player, 90, picked.getOfferingVoice(),
                Component.translatable("tenseicraft.voz." + picked.getOfferingVoice()));
        // Si tiene un dios patrón, es ese dios quien responde
        com.pablo.tenseicraft.data.GreekGod god = data.getPatronGod();
        if (god != null) {
            player.sendSystemMessage(god.getChatPrefix().copy()
                    .append(Component.translatable("tenseicraft.unique.offering.god_reply", picked.getName())));
        }
        player.sendSystemMessage(Component.translatable("tenseicraft.unique.offering.done_chat", cost, picked.getName()));
        if (data.getRank().getIndex() >= UniqueSkill.TIER_BRANCH) {
            player.sendSystemMessage(Component.translatable("tenseicraft.unique.branch.choose_chat"));
        }
        return true;
    }

    /** Tras un ascenso de rango: la Voz del Mundo anuncia la evolución de la Habilidad Única. */
    public static void onAscended(ServerPlayer player, int delay) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        UniqueSkill u = unique(data);
        if (u == null) return;
        int tier = Math.min(UniqueSkill.TIER_AWAKENED, data.getRank().getIndex());
        if (tier <= 0) return;
        refreshSpellWheel(player);
        if (tier >= UniqueSkill.TIER_AWAKENED) {
            WorldVoice.announceLater(player, delay, "despertar_inicio", Component.translatable("tenseicraft.voz.despertar_inicio"));
            WorldVoice.announceLater(player, delay + 100, u.getAwakenVoice(),
                    Component.translatable("tenseicraft.voz." + u.getAwakenVoice()));
            player.sendSystemMessage(Component.translatable("tenseicraft.unique.awakened_chat",
                    u.getAwakenedName(), Component.translatable(u.key("tier5"))));
            return;
        }
        WorldVoice.announceLater(player, delay, "evolucion_inicio", Component.translatable("tenseicraft.voz.evolucion_inicio"));
        WorldVoice.announceLater(player, delay + 80, "evolucion_completa", Component.translatable("tenseicraft.voz.evolucion_completa"));
        player.sendSystemMessage(Component.translatable("tenseicraft.unique.evolved_chat", u.getName(),
                Component.translatable(u.key("tier" + tier))));
        if (tier == UniqueSkill.TIER_BRANCH && data.getSkillTree().getUniqueBranch().isEmpty()) {
            player.sendSystemMessage(Component.translatable("tenseicraft.unique.branch.choose_chat"));
        }
    }

    // ------------------------------------------------------------------ puntos

    public static int factionMilestones(PlayerRpgData data) {
        int n = 0;
        if (data.isGuildRegistered()) n++;
        if (data.isReaperOfficial()) n++;
        if (data.hasCourtGrimoire()) n++;
        if (data.isMiraiRecruited()) n++;
        return n;
    }

    public static int earnedPoints(PlayerRpgData data) {
        return Math.max(0, data.getRpgLevel() - 1) + POINTS_PER_RANK * data.getRank().getIndex() + factionMilestones(data)
                + data.getSkillTree().getBonusPoints();
    }

    public static int spentPoints(PlayerRpgData data) {
        int spent = 0;
        for (SkillNode node : SkillNode.values()) {
            if (node.isMastery()) continue;
            int lv = rawLevel(data, node);
            int free = node.grantsFreeLevel() && isUnlocked(data, node) ? 1 : 0;
            for (int l = free + 1; l <= lv; l++) spent += SkillNode.costOf(l);
        }
        return spent;
    }

    public static int availablePoints(PlayerRpgData data) {
        return earnedPoints(data) - spentPoints(data);
    }

    public static int respecCost(PlayerRpgData data) {
        if (data.getSkillTree().getRespecCount() == 0) return 0;
        return RESPEC_BASE_COST + RESPEC_COST_PER_POINT * spentPoints(data);
    }

    // ------------------------------------------------------------------ mejoras

    /** {@code null} si se puede mejorar; si no, el sufijo de la clave del motivo (tenseicraft.skilltree.reason.*). */
    @Nullable
    public static String blockReason(PlayerRpgData data, SkillNode node) {
        if (!data.getSkillTree().isAwakened()) return "not_awakened";
        int lv = rawLevel(data, node);
        if (lv >= node.getMaxLevel()) return "maxed";
        if (node.isMastery()) {
            return data.getMasteryPoints() < 1 ? "no_mastery_points" : null;
        }
        if (node.getUnlock() == SkillNode.Unlock.RANK) {
            if (node.getSenda() != senda(data)) return "no_senda";
            if (data.getRank().getIndex() < node.rankRequiredFor(1)) return "rank";
        }
        if (!isUnlocked(data, node)) return "locked";
        SkillNode req = node.getRequiredNode();
        if (req != null && rawLevel(data, req) < node.getRequiredLevel()) return "requires";
        if (data.getRank().getIndex() < node.rankRequiredFor(lv + 1)) return "rank";
        if (availablePoints(data) < SkillNode.costOf(lv + 1)) return "points";
        return null;
    }

    public static boolean upgrade(ServerPlayer player, SkillNode node) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || blockReason(data, node) != null) return false;
        int next = rawLevel(data, node) + 1;
        if (node.isMastery()) {
            MasteryPerk perk = node.getMasteryPerk();
            if (perk == null || !data.spendMasteryPoint(perk)) return false;
        } else {
            data.getSkillTree().setLevel(node.getId(), next);
        }
        com.pablo.tenseicraft.events.ModAttributesHandler.updatePlayerAttributes(player);
        ModNetworking.syncToPlayer(player);
        if (node.getSenda() != null) {
            refreshSpellWheel(player);
            if (node.getKind() == SkillNode.Kind.FINAL) {
                WorldVoice.announce(player, "senda_final", Component.translatable("tenseicraft.voz.senda_final"));
            }
        }
        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.8F, 1.2F + next * 0.08F);
        return true;
    }

    /** Devuelve todos los puntos (no toca desbloqueos, hazañas ni Maestría). El cobro en Tenc lo hace quien llama. */
    public static void respec(ServerPlayer player) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null) return;
        SkillTreeData tree = data.getSkillTree();
        for (SkillNode node : SkillNode.values()) {
            if (!node.isMastery()) tree.setLevel(node.getId(), 0);
        }
        tree.setRespecCount(tree.getRespecCount() + 1);
        com.pablo.tenseicraft.events.ModAttributesHandler.updatePlayerAttributes(player);
        ModNetworking.syncToPlayer(player);
        refreshSpellWheel(player);
    }

    // ------------------------------------------------------------------ despertar

    /**
     * Al terminar la cinemática de bienvenida: la Voz del Mundo detecta al ser de otro mundo, analiza su alma,
     * revela su Habilidad Única y abre el árbol de habilidades. Jake luego explica qué significa todo esto.
     */
    public static void awaken(ServerPlayer player) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || data.getSkillTree().isAwakened()) return;
        data.getSkillTree().setAwakened(true);
        UniqueSkill u = assignUnique(player, data);
        ModNetworking.syncToPlayer(player);
        WorldVoice.announceLater(player, 30, "ser_otro_mundo_detectado",
                Component.translatable("tenseicraft.voz.ser_otro_mundo_detectado"));
        WorldVoice.announceLater(player, 120, "analizando_alma",
                Component.translatable("tenseicraft.voz.analizando_alma"));
        WorldVoice.announceLater(player, 220, u.getRevealVoice(),
                Component.translatable("tenseicraft.voz." + u.getRevealVoice()));
        WorldVoice.announceLater(player, 330, "arbol_desbloqueado",
                Component.translatable("tenseicraft.voz.arbol_desbloqueado"));
        player.sendSystemMessage(Component.translatable("tenseicraft.skilltree.awakened_chat",
                u.getName(), availablePoints(data)));
    }

    // ------------------------------------------------------------------ hazañas y desbloqueos

    public static void addDeed(ServerPlayer player, String key, int amount) {
        if (amount <= 0) return;
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null) return;
        SkillTreeData tree = data.getSkillTree();
        tree.setDeed(key, tree.getDeed(key) + amount);
        checkDeeds(player, data, key);
    }

    /** Para récords (como la racha más larga): guarda el máximo. */
    public static void recordDeed(ServerPlayer player, String key, int value) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null) return;
        SkillTreeData tree = data.getSkillTree();
        if (value <= tree.getDeed(key)) return;
        tree.setDeed(key, value);
        checkDeeds(player, data, key);
    }

    /** Fija un contador tomado de otra fuente (estadísticas de Minecraft). */
    public static void setDeed(ServerPlayer player, String key, int value) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || value == data.getSkillTree().getDeed(key)) return;
        data.getSkillTree().setDeed(key, value);
        checkDeeds(player, data, key);
    }

    private static void checkDeeds(ServerPlayer player, PlayerRpgData data, String key) {
        for (SkillNode node : SkillNode.values()) {
            if (key.equals(node.getDeedKey()) && !isUnlocked(data, node)
                    && data.getSkillTree().getDeed(key) >= node.getDeedTarget()) {
                unlock(player, node);
            }
        }
    }

    /** Desbloquea un nodo (hazaña o NPC): su nivel I queda gratis. */
    public static boolean unlock(ServerPlayer player, SkillNode node) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || isUnlocked(data, node)) return false;
        data.getSkillTree().addUnlockedFlag(node.getId());
        com.pablo.tenseicraft.events.ModAttributesHandler.updatePlayerAttributes(player);
        ModNetworking.syncToPlayer(player);
        WorldVoice.announce(player, "habilidad_desbloqueada",
                Component.translatable("tenseicraft.skilltree.voice_unlocked", node.getName()));
        return true;
    }
}
