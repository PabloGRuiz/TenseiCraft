package com.pablo.tenseicraft.magic;

import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.items.SpiritualSwordItem.BladeElement;
import com.pablo.tenseicraft.magic.court.CourtSpells;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import com.pablo.tenseicraft.init.ModParticles;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.util.Utils;
import io.redspace.ironsspellbooks.network.EquipmentChangedPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Afinidad del Grimorio (0..1000): progresión escalonada del Grimorio Personal de los Magos de la Corte.
 * <ul>
 *   <li>0: 1 hechizo inicial del elemento; +1 hechizo cada 100 puntos hasta 8 (700).</li>
 *   <li>300: Zona de Maná (Mana Zone).</li>
 *   <li>900: Mana Zone evoluciona a High Mana Zone (Escudo Mágico Protector).</li>
 *   <li>1000: Ultimate del Grimorio (Juicio Supremo del Grimorio).</li>
 * </ul>
 * Se gana lanzando hechizos con el Grimorio (anti-spam por cooldown, proporcional al coste de maná)
 * y derrotando enemigos con magia.
 */
public final class GrimoireAffinity {

    public static final int MAX = PlayerRpgData.GRIMOIRE_AFFINITY_MAX;

    /** Tope de Afinidad de este jugador (2000 en el camino Antimagia). */
    public static int maxFor(PlayerRpgData data) {
        return data != null ? data.getGrimoireAffinityMax() : MAX;
    }
    public static final int SPELL_STEP = 100;
    public static final int TRACK_SIZE = 8;
    public static final int MANA_ZONE = 300;
    public static final int HIGH_MANA_ZONE = 900;
    public static final int ULTIMATE = 1000;

    /**
     * Maná gastado desde el grimorio por cada punto de afinidad. Al medir por maná (y no por
     * lanzamiento) un hechizo primario caro y con mucho enfriamiento progresa igual de rápido
     * que uno barato que se lanza seguido: lo que cuenta es la magia realmente usada.
     */
    public static final float MANA_PER_POINT = 70.0F;
    /** Cada cuánto se otorga afinidad por combatir con el grimorio invocado (20 s). */
    public static final int COMBAT_PULSE_TICKS = 400;
    /** Ventana tras el último golpe dado o recibido en la que se sigue "en combate". */
    public static final int COMBAT_WINDOW_TICKS = 120;
    public static final int COMBAT_PULSE_GAIN = 1;

    /**
     * Tope máximo de afinidad alcanzable según el Rango de Aventurero actual:
     * evita llevar el grimorio al 100% y desbloquear la Ultimate en Rango D.
     */
    public static int maxForRank(PlayerRpgData data) {
        if (data == null) return MAX;
        if (data.hasSpecialGrimoire() && !data.isAntiMagicMage()) {
            // Grimorios especiales (Tomper / Rana): la misma escalera, pero un rango antes que la Corte
            int rankIdx = data.getRank() != null ? data.getRank().getIndex() : 0;
            int cap = switch (rankIdx) {
                case 0 -> 200;    // Rango F
                case 1 -> 400;    // Rango E
                case 2 -> 700;    // Rango D
                case 3 -> 900;    // Rango C
                default -> MAX;   // Rango B en adelante
            };
            return Math.min(maxFor(data), cap);
        }
        return courtCapForRank(data);
    }

    /** Tope de la escalera de la Corte: la pista elemental de la Corte nunca se adelanta a esto. */
    public static int courtCapForRank(PlayerRpgData data) {
        if (data == null) return MAX;
        int absMax = maxFor(data);
        int rankIdx = data.getRank() != null ? data.getRank().getIndex() : 0;
        int cap = switch (rankIdx) {
            case 0, 1 -> 200; // Rango F / E
            case 2 -> 400;    // Rango D (hasta Mana Zone en 300 + 5 hechizos)
            case 3 -> 700;    // Rango C (los 8 hechizos elementales completos)
            case 4 -> 900;    // Rango B (High Mana Zone en 900)
            default -> absMax; // Rango A / S (Ultimate en 1000)
        };
        return Math.min(absMax, cap);
    }

    /** Maná acumulado que todavía no llegó a un punto completo (fracciones entre lanzamientos). */
    private static final Map<UUID, Float> MANA_POOL = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_COMBAT_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_CAP_WARN_TICK = new ConcurrentHashMap<>();

    private GrimoireAffinity() {}

    // =========================================================================
    // Pista de hechizos del elemento
    // =========================================================================

    /** 8º hechizo nativo de Iron's para completar la pista de cada elemento. */
    public static AbstractSpell getMasterySpell(BladeElement element) {
        if (element == null) return null;
        return switch (element) {
            case IGNIS -> SpellRegistry.MAGMA_BOMB_SPELL.get();
            case FULGUR -> SpellRegistry.CHAIN_LIGHTNING_SPELL.get();
            case GLACIES -> SpellRegistry.ICE_BLOCK_SPELL.get();
            case UMBRA -> SpellRegistry.DRAGON_BREATH_SPELL.get();
            case LUX -> SpellRegistry.WISP_SPELL.get();
            case NATURA -> SpellRegistry.BLIGHT_SPELL.get();
            case SANGUIS -> SpellRegistry.WITHER_SKULL_SPELL.get();
            case ARCANA -> SpellRegistry.CHAIN_CREEPER_SPELL.get();
            default -> null;
        };
    }

    /**
     * Orden de desbloqueo (índice i se obtiene con i*100 de afinidad):
     * inicial, C1, C2, curativo de la Corte (300), C3, C4, maestría (600), ofensivo único de la Corte (700).
     */
    public static List<AbstractSpell> getTrack(BladeElement element) {
        List<AbstractSpell> track = new ArrayList<>(TRACK_SIZE);
        if (element == null || element == BladeElement.NONE) return track;
        List<AbstractSpell> pool = GrimoireElementHelper.getRankCSpellPool(element);
        track.add(GrimoireElementHelper.getStarterSpell(element));
        track.add(poolAt(pool, 0));
        track.add(poolAt(pool, 1));
        track.add(CourtSpells.getHealSpell(element));
        track.add(poolAt(pool, 2));
        track.add(poolAt(pool, 3));
        track.add(getMasterySpell(element));
        track.add(CourtSpells.getSignatureSpell(element));
        track.removeIf(s -> s == null);
        return track;
    }

    private static AbstractSpell poolAt(List<AbstractSpell> pool, int idx) {
        return idx < pool.size() ? pool.get(idx) : null;
    }

    /** Cuántos hechizos de la pista corresponden a una afinidad dada (1..8). */
    public static int unlockedTrackCount(int affinity) {
        return Math.min(TRACK_SIZE, 1 + Math.max(0, affinity) / SPELL_STEP);
    }

    public static boolean isHighManaZone(PlayerRpgData data) {
        return data != null && data.getGrimoireAffinity() >= HIGH_MANA_ZONE;
    }

    public static boolean hasUltimate(PlayerRpgData data) {
        return data != null && data.getGrimoireAffinity() >= ULTIMATE;
    }

    public static AbstractSpell getUltimateSpell() {
        return CourtSpells.GRIMOIRE_SUPREME_JUDGEMENT.get();
    }

    public static boolean isUltimateSpellId(String spellId) {
        if (spellId == null || spellId.isEmpty()) return false;
        AbstractSpell ult = getUltimateSpell();
        return ult != null && ult.getSpellId().equals(spellId);
    }

    // =========================================================================
    // Hitos (tooltip)
    // =========================================================================

    /** Próximo umbral de afinidad que desbloquea algo, o -1 si ya está todo. */
    public static int nextMilestone(int affinity) {
        int[] thresholds = {100, 200, 300, 400, 500, 600, 700, HIGH_MANA_ZONE, ULTIMATE};
        for (int t : thresholds) {
            if (affinity < t) return t;
        }
        return -1;
    }

    /** Descripción del próximo hito (para el tooltip del Grimorio). */
    public static MutableComponent describeMilestone(int threshold, BladeElement element) {
        MutableComponent extra = null;
        if (threshold == HIGH_MANA_ZONE) {
            return Component.translatable("tenseicraft.grimoire.affinity.milestone.high_mana_zone");
        }
        if (threshold == ULTIMATE) {
            return Component.translatable("tenseicraft.grimoire.affinity.milestone.ultimate");
        }
        if (threshold <= (TRACK_SIZE - 1) * SPELL_STEP) {
            List<AbstractSpell> track = getTrack(element);
            int idx = threshold / SPELL_STEP;
            if (idx < track.size()) {
                extra = Component.translatable("tenseicraft.grimoire.affinity.milestone.spell",
                        Component.translatable(track.get(idx).getComponentId()));
            }
        }
        if (threshold == MANA_ZONE) {
            MutableComponent mz = Component.translatable("tenseicraft.grimoire.affinity.milestone.mana_zone");
            return extra != null ? extra.append(Component.literal(" + ")).append(mz) : mz;
        }
        return extra != null ? extra : Component.translatable("tenseicraft.grimoire.affinity.milestone.unknown");
    }

    // =========================================================================
    // Migración de jugadores existentes
    // =========================================================================

    /**
     * Jugadores que ya tenían Grimorio antes de la Afinidad: se les asigna una afinidad mínima acorde a
     * lo que ya habían desbloqueado (100 por hechizo de la pista, 300 si tenían Mana Zone) sin quitarles nada.
     */
    public static void migrateIfNeeded(ServerPlayer player, PlayerRpgData data) {
        if (data == null || data.isGrimoireAffinityMigrated()) return;
        data.setGrimoireAffinityMigrated(true);
        if (!data.hasCourtGrimoire()) return;

        BladeElement element = GrimoireElementHelper.ensurePlayerElement(player, data);
        int owned = 0;
        for (AbstractSpell spell : getTrack(element)) {
            if (data.getUnlockedGrimoireSpells().containsKey(spell.getSpellId())) {
                owned++;
            }
        }
        int floor = Math.max(0, owned - 1) * SPELL_STEP;
        if (data.hasManaZoneUnlocked()) {
            floor = Math.max(floor, MANA_ZONE);
        }
        floor = Math.min(floor, (TRACK_SIZE - 1) * SPELL_STEP);
        if (floor > data.getGrimoireAffinity()) {
            data.setGrimoireAffinity(floor);
        }
        // No re-anunciar hitos que el jugador ya tenía
        data.setGrimoireAffinityAnnouncedTier(data.getGrimoireAffinity() / SPELL_STEP);
    }

    // =========================================================================
    // Desbloqueos
    // =========================================================================

    /** Inscribe en los datos los hechizos de la pista que ya corresponden. Idempotente. */
    public static List<AbstractSpell> syncTrackUnlocks(PlayerRpgData data, BladeElement element) {
        List<AbstractSpell> learned = new ArrayList<>();
        if (data == null || element == null || element == BladeElement.NONE) return learned;
        if (data.isAntiMagicMage()) return learned; // el Grimorio Antimagia no tiene hechizos
        List<AbstractSpell> track = getTrack(element);
        // Fuera de la Corte no hay pista elemental (los grimorios especiales solo traen el hechizo inicial)
        if (!data.hasCourtGrimoire()) return learned;
        int effective = Math.min(data.getGrimoireAffinity(), courtCapForRank(data));
        int count = Math.min(track.size(), unlockedTrackCount(effective));
        for (int i = 0; i < count; i++) {
            AbstractSpell spell = track.get(i);
            if (!data.getUnlockedGrimoireSpells().containsKey(spell.getSpellId())) {
                data.unlockGrimoireSpell(spell.getSpellId(), 1);
                learned.add(spell);
            }
        }
        if (effective >= ULTIMATE) {
            AbstractSpell ult = getUltimateSpell();
            if (ult != null && !data.getUnlockedGrimoireSpells().containsKey(ult.getSpellId())) {
                data.unlockGrimoireSpell(ult.getSpellId(), 1);
                learned.add(ult);
            }
        }
        return learned;
    }

    // =========================================================================
    // Ganancia de afinidad
    // =========================================================================

    /** Ganancia por lanzar un hechizo con el Grimorio: proporcional al coste de maná, con cooldown anti-spam. */
    public static void onGrimoireCast(ServerPlayer player, PlayerRpgData data, float manaSpent) {
        if (player == null || data == null || !data.hasPersonalGrimoire()) return;
        if (data.getGrimoireAffinity() >= maxFor(data) || manaSpent <= 0.0F) return;
        float pool = MANA_POOL.getOrDefault(player.getUUID(), 0.0F) + manaSpent;
        int gain = (int) (pool / MANA_PER_POINT);
        MANA_POOL.put(player.getUUID(), pool - gain * MANA_PER_POINT);
        if (gain > 0) {
            grant(player, data, gain);
        }
    }

    /** Registra que el jugador dio o recibió un golpe en combate (para la ganancia por combate). */
    public static void markCombat(ServerPlayer player) {
        LAST_COMBAT_TICK.put(player.getUUID(), player.serverLevel().getGameTime());
    }

    /** Pulso periódico: combatir con el grimorio invocado también lo hace crecer. */
    public static void tickCombat(ServerPlayer player, PlayerRpgData data) {
        if (player.tickCount % COMBAT_PULSE_TICKS != 0) return;
        long now = player.serverLevel().getGameTime();
        if (data == null || !data.hasPersonalGrimoire() || !data.isGrimoireSummoned()) return;
        if (data.getGrimoireAffinity() >= maxFor(data)) return;
        Long last = LAST_COMBAT_TICK.get(player.getUUID());
        if (last == null || now - last > COMBAT_WINDOW_TICKS) return;
        grant(player, data, COMBAT_PULSE_GAIN);
    }

    /** Ganancia por derrotar a un enemigo con magia (más por enemigos resistentes y jefes). */
    public static void onMagicKill(ServerPlayer player, PlayerRpgData data, float victimMaxHealth, boolean boss) {
        if (player == null || data == null || !data.hasPersonalGrimoire()) return;
        if (data.getGrimoireAffinity() >= maxFor(data)) return;
        int gain = boss ? 18 : Math.max(1, Math.min(4, Math.round(victimMaxHealth / 45.0F)));
        grant(player, data, gain);
    }

    /**
     * Golpe final no mágico (espada) con el grimorio invocado: cuenta, pero mucho menos que la magia.
     * El grimorio crece con la magia; la espada solo lo acompaña.
     */
    public static void onSwordKillWithGrimoire(ServerPlayer player, PlayerRpgData data, float victimMaxHealth, boolean boss) {
        if (player == null || data == null || !data.hasPersonalGrimoire()) return;
        if (data.getGrimoireAffinity() >= maxFor(data)) return;
        int gain = boss ? 4 : (victimMaxHealth >= 80.0F ? 1 : 0);
        if (gain > 0) {
            grant(player, data, gain);
        }
    }

    public static void forgetPlayer(UUID uuid) {
        MANA_POOL.remove(uuid);
        LAST_COMBAT_TICK.remove(uuid);
        LAST_CAP_WARN_TICK.remove(uuid);
    }

    /** Suma afinidad respetando el tope del rango actual y procesa hitos alcanzados. */
    public static void grant(ServerPlayer player, PlayerRpgData data, int amount) {
        if (player == null || data == null || amount <= 0) return;
        int current = data.getGrimoireAffinity();
        int rankCap = maxForRank(data);
        if (current >= rankCap) {
            if (current < maxFor(data)) {
                long now = player.serverLevel().getGameTime();
                long lastWarn = LAST_CAP_WARN_TICK.getOrDefault(player.getUUID(), -9999L);
                if (now - lastWarn >= 200L) {
                    LAST_CAP_WARN_TICK.put(player.getUUID(), now);
                    player.displayClientMessage(Component.translatable(
                            "tenseicraft.grimoire.affinity.rank_capped",
                            data.getRank().getName(), rankCap).withStyle(ChatFormatting.GOLD), true);
                }
            }
            return;
        }
        int allowed = Math.min(amount, rankCap - current);
        int added = data.addGrimoireAffinity(allowed);
        if (added <= 0) return;
        boolean milestone = processMilestones(player, data);
        if (!milestone) {
            player.displayClientMessage(Component.translatable("tenseicraft.grimoire.affinity.gain",
                    added, data.getGrimoireAffinity(), maxFor(data)).withStyle(ChatFormatting.LIGHT_PURPLE), true);
            ModNetworking.syncToPlayer(player);
        }
    }

    /**
     * Aplica todos los desbloqueos que corresponden a la afinidad actual y anuncia los nuevos.
     *
     * @return true si hubo algún hito nuevo (ya sincronizado con el cliente)
     */
    public static boolean processMilestones(ServerPlayer player, PlayerRpgData data) {
        if (player == null || data == null) return false;
        // Páginas del grimorio especial (Tomper / Rana), dentro o fuera de la Corte
        boolean specialPages = !data.isAntiMagicMage() && data.hasSpecialGrimoire()
                && SpecialGrimoireHelper.processSpecialMilestones(player, data);
        if (!data.hasCourtGrimoire()) return specialPages;
        return processCourtMilestones(player, data) || specialPages;
    }

    private static boolean processCourtMilestones(ServerPlayer player, PlayerRpgData data) {
        migrateIfNeeded(player, data);
        if (data.isAntiMagicMage()) {
            return processAntiMagicMilestones(player, data);
        }

        BladeElement element = GrimoireElementHelper.ensurePlayerElement(player, data);
        // La pista de la Corte nunca se adelanta a su escalera de rango (los especiales llegan con ventaja)
        int affinity = Math.min(data.getGrimoireAffinity(), courtCapForRank(data));
        List<AbstractSpell> learned = syncTrackUnlocks(data, element);

        boolean manaZoneGranted = false;
        if (affinity >= MANA_ZONE && !data.hasManaZoneUnlocked()) {
            manaZoneGranted = GrimoireElementHelper.grantManaZone(player, data);
        }

        int tier = Math.min(10, affinity / SPELL_STEP);
        boolean highReached = false;
        if (tier > data.getGrimoireAffinityAnnouncedTier()) {
            highReached = data.getGrimoireAffinityAnnouncedTier() < HIGH_MANA_ZONE / SPELL_STEP
                    && affinity >= HIGH_MANA_ZONE;
            data.setGrimoireAffinityAnnouncedTier(tier);
        }

        if (learned.isEmpty() && !manaZoneGranted && !highReached) {
            return false;
        }

        if (data.isGrimoireSummoned()) {
            ItemStack rebuilt = GrimoireElementHelper.buildGrimoireStack(player, data);
            Utils.setPlayerSpellbookStack(player, rebuilt);
            PacketDistributor.sendToPlayer(player, new EquipmentChangedPacket());
        }
        ModNetworking.syncToPlayer(player);

        ServerLevel sl = player.serverLevel();
        Component elemComp = Component.translatable(element.getTranslationKey()).withStyle(element.getColor());
        if (!learned.isEmpty()) {
            sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.9F, 1.15F);
            sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.1F, 1.1F);
            GrimoireElementHelper.spawnElementParticles(sl, player.getX(), player.getY() + 1.2, player.getZ(), element);

            player.sendSystemMessage(Component.translatable("tenseicraft.grimoire.affinity.header",
                    affinity, MAX));
            AbstractSpell ult = getUltimateSpell();
            for (AbstractSpell spell : learned) {
                Component spellComp = Component.translatable(spell.getComponentId()).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD);
                if (spell == ult) {
                    announceUltimate(player, sl, element);
                } else {
                    player.sendSystemMessage(Component.translatable("tenseicraft.grimoire.affinity.spell_unlocked", spellComp, elemComp));
                    ModNetworking.sendQuestToast(player, spell.getComponentId(), "tenseicraft.grimoire.affinity.toast", true);
                }
            }
        }

        if (highReached) {
            announceHighManaZone(player, sl, element);
        }
        return true;
    }

    /** Hitos del camino Antimagia: Tajo (300), Guardia (600), Forma Oscura (900), Corte del Vacío Negro (1000). */
    private static boolean processAntiMagicMilestones(ServerPlayer player, PlayerRpgData data) {
        int affinity = data.getGrimoireAffinity();
        int tier = Math.min(PlayerRpgData.ANTIMAGIC_AFFINITY_MAX / SPELL_STEP, affinity / SPELL_STEP);
        int prevTier = data.getGrimoireAffinityAnnouncedTier();
        if (tier <= prevTier) return false;
        data.setGrimoireAffinityAnnouncedTier(tier);
        ModNetworking.syncToPlayer(player);

        int[] thresholds = {AntiMagic.SLASH_AFFINITY, AntiMagic.WARD_AFFINITY, AntiMagic.BLACK_FORM_AFFINITY};
        String[] keys = {"slash", "ward", "black_form"};
        boolean announced = false;
        for (int i = 0; i < thresholds.length; i++) {
            int t = thresholds[i];
            if (prevTier * SPELL_STEP < t && affinity >= t) {
                // El demonio del grimorio anuncia cada poder nuevo; el aviso con el nombre queda en el toast
                GrimoireDemon.onPowerUnlocked(player, keys[i]);
                ModNetworking.sendQuestToast(player, "item.tenseicraft.antimagic_sword." + keys[i],
                        "tenseicraft.antimagic.affinity.toast", true);
                announced = true;
            }
        }
        // Más allá de los 1000: cada centena alarga la Forma Negra
        if (!announced && affinity > AntiMagic.BLACK_FORM_AFFINITY && prevTier * SPELL_STEP >= AntiMagic.BLACK_FORM_AFFINITY) {
            GrimoireDemon.title(player, Component.translatable("tenseicraft.antimagic.affinity.black_form_longer",
                    affinity, maxFor(data), AntiMagic.blackFormDurationTicks(affinity) / 20));
            announced = true;
        }
        if (announced && data.isGrimoireSummoned()) {
            ItemStack rebuilt = GrimoireElementHelper.buildGrimoireStack(player, data);
            Utils.setPlayerSpellbookStack(player, rebuilt);
            PacketDistributor.sendToPlayer(player, new EquipmentChangedPacket());
        }
        if (announced) {
            ServerLevel sl = player.serverLevel();
            sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.WITHER_SKELETON_AMBIENT, SoundSource.PLAYERS, 0.8F, 0.6F);
            sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.9F, 0.8F);
            SpawnVfx3dPayload.sendSpellNullify(sl, player.getX(), player.getY() + 1.0, player.getZ(), 1.8F, 24);
        }
        return announced;
    }

    private static void announceHighManaZone(ServerPlayer player, ServerLevel sl, BladeElement element) {
        int rgb = ModParticles.getElementColorRgb(element);
        sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.2F, 0.9F);
        sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.7F, 1.3F);
        SpawnVfx3dPayload.sendPillar(sl, player.getX(), player.getY(), player.getZ(), rgb, 1.6F, 40);
        SpawnVfx3dPayload.sendShockwave(sl, player.getX(), player.getY() + 0.1, player.getZ(), rgb, 5.0F, 26);
        sl.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.2, player.getZ(), 40, 0.6, 0.8, 0.6, 0.08);

        player.sendSystemMessage(Component.translatable("tenseicraft.grimoire.affinity.high_mana_zone.header"));
        player.sendSystemMessage(Component.translatable("tenseicraft.grimoire.affinity.high_mana_zone.body"));
        ModNetworking.sendQuestToast(player, "tenseicraft.spell.high_mana_zone.name", "tenseicraft.grimoire.affinity.toast", true);
    }

    private static void announceUltimate(ServerPlayer player, ServerLevel sl, BladeElement element) {
        int rgb = ModParticles.getElementColorRgb(element);
        sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 0.6F, 1.4F);
        sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 0.9F);
        SpawnVfx3dPayload.sendDomainDome(sl, player.getX(), player.getY() + 0.05, player.getZ(), rgb, 6.0F, 50);
        SpawnVfx3dPayload.sendPillar(sl, player.getX(), player.getY(), player.getZ(), rgb, 2.2F, 50);
        sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, player.getX(), player.getY() + 1.1, player.getZ(), 50, 0.6, 0.8, 0.6, 0.2);

        AbstractSpell ult = getUltimateSpell();
        Component name = Component.translatable(ult.getComponentId()).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        player.sendSystemMessage(Component.translatable("tenseicraft.grimoire.affinity.ultimate.header"));
        player.sendSystemMessage(Component.translatable("tenseicraft.grimoire.affinity.ultimate.body", name));
        ModNetworking.sendQuestToast(player, ult.getComponentId(), "tenseicraft.grimoire.affinity.toast", true);
    }
}
