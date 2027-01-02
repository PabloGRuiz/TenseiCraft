package com.pablo.tenseicraft.data;

import com.pablo.tenseicraft.compat.irons.IronsSpellsCompat;
import com.pablo.tenseicraft.config.RpgServerConfig;
import com.pablo.tenseicraft.events.ModAttributesHandler;
import com.pablo.tenseicraft.items.AncientRingItem;
import com.pablo.tenseicraft.items.ExperienceAmuletItem;
import com.pablo.tenseicraft.items.GuildMedalItem;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.items.WarriorRingItem;
import com.pablo.tenseicraft.items.WindBeltItem;
import com.pablo.tenseicraft.magic.SpiritualTechnique;
import com.pablo.tenseicraft.network.ModNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.INBTSerializable;
import top.theillusivec4.curios.api.CuriosApi;

import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class PlayerRpgData implements INBTSerializable<CompoundTag> {
    private final Set<String> unlockedSkills = new HashSet<>();
    // Bestiario de Jefes: ids de BossBestiary vencidos al menos una vez (no se borra al reiniciar progreso)
    private final Set<String> defeatedBossIds = new java.util.LinkedHashSet<>();
    private int lastNotifiedMilestone = 0;
    private int rankIndex = 0; // Default to 0 (Rank F) once registered
    private boolean isGuildRegistered = false;
    private boolean hasReceivedAdventurerCard = false;

    // Allocated attribute points from RPG Level progression (allocated 1 by 1)
    private int currentLifeFortitude = 0;
    private int currentLifeDexterity = 0;
    private int currentLifeSpirit = 0;
    private int currentLifeLuck = 0;
    private int currentLifeDamage = 0;

    // Base/Permanent attributes (rolled 1..10 at birth, standard baseline = 5)
    private int permanentFortitude = 5;
    private int permanentDexterity = 5;
    private int permanentSpirit = 5;
    private int permanentLuck = 5;
    private int permanentDamage = 5;
    /** Reinicio gratis de puntos para las partidas anteriores al stat de Daño; se gasta una sola vez. */
    private boolean freeStatReset = false;
    private boolean birthStatsRolled = false;

    // Divine Blessing (Falna) & Independent RPG Level Progression
    public static final int DIVINE_AFFINITY_TIER1 = 100;
    public static final int DIVINE_AFFINITY_TIER2 = 200;
    /** Sprint 4: a 300 se desbloquea la Prueba de la Reliquia y a 500 la Prueba del Avatar. */
    public static final int DIVINE_AFFINITY_RELIC = 300;
    public static final int MAX_DIVINE_AFFINITY = 500;
    /** 0 = sin pruebas, 1 = Reliquia obtenida, 2 = Avatar del dios. */
    private int divineTrialStage = 0;
    private long divinePrayerDay = -1L;
    private net.minecraft.nbt.CompoundTag divineOffering = new net.minecraft.nbt.CompoundTag();
    public static final int MAX_FACTION_STANDING = 500;
    private boolean divineBlessingUnlocked = false;
    private String patronGodId = "";
    private int divineAffinity = 0;
    private int guildFactionStanding = 0;
    private int reaperFactionStanding = 0;
    private int courtFactionStanding = 0;
    private boolean hasSpawnedAtCapital = false;
    private boolean hasMetWorldTraveler = false;
    private int rpgLevel = 1;
    private int rpgXp = 0;

    // Channel Magic skill progression & temporary spirit surge
    private int channelMagicUses = 0;
    private long spiritSurgeUntilTick = 0;
    private int spiritSurgeBonus = 0;

    // Dragon Ball Ki Aura State & Sense
    private long auraVisibleUntilTick = 0;
    private long auraSenseUntilTick = 0;
    private long oppressiveAuraUntilTick = 0;

    // Resonancia Espiritual (Modo Supremo a 200 de Afinidad)
    private long spiritualResonanceUntilTick = 0;
    private long spiritualResonanceCinematicUntilTick = 0;

    // Forma Primordial (Cinemática de activación en almas Alta/Irregular)
    private long primordialCinematicUntilTick = 0;

    // Guardián Espiritual Vinculado (Obtenido al ascender a Rango B: "starry", "chubby", "brambi")
    public static final int MAX_GUARDIAN_VITAL_ENERGY = 100;
    private String chosenGuardian = "";
    private UUID summonedGuardianUuid = null;
    private int guardianVitalEnergy = 0;

    // 360 Dash / Dodge State
    private long lastDashTick = -10000L;
    // Dash III (árbol de habilidades): segunda carga; guarda el dash anterior
    private long prevDashTick = -10000L;
    private final com.pablo.tenseicraft.skills.SkillTreeData skillTree = new com.pablo.tenseicraft.skills.SkillTreeData();
    private long dashIFrameUntilTick = -100;

    // Bonus pending points granted via commands / rewards
    private int bonusPendingPoints = 0;

    // Double Jump State
    private boolean canDoubleJumpAirborne = true;
    private long lastDoubleJumpTick = -100;
    private int jumpCount = 0;

    // Power Control & Suppression System
    private float powerOutputRatio = 1.0f; // 0.01f a 1.0f (1% a 100%)
    private float moveSpeedRatio = 1.0f;   // 0.10f a 1.0f (10% a 100%)
    private float attackSpeedRatio = 1.0f; // 0.10f a 1.0f (10% a 100%)
    private float jumpHeightRatio = 1.0f;  // 0.00f a 1.0f (0% a 100%)

    // Current Mana (starts initialized to maxMana)
    private float currentMana = -1.0f;

    // Reputation & Morality System (-100 to +100, starts at 0 = Neutral)
    private int reputationScore = 0;
    private long bounty = 0L;
    private long lastLeoHuntTick = 0L;
    // Bolsa virtual de Tencs (puede ser negativa si se cobra una recompensa mayor al saldo)
    private long tencsBalance = 0L;
    private long lastPatrolTick = 0L;

    // First Kill & God of War Trial State
    private boolean hasKilledFirstMonster = false;
    private boolean warTrialCompleted = false;

    // Alice / Spiritual Reapers Quest State
    private boolean aliceCombatTrialCompleted = false;
    private boolean redfoxCombatTrialCompleted = false;
    private boolean reaperEmblemUnlocked = false;
    private boolean miraiRecruited = false;
    private boolean miraiSubLieutenant = false;
    private boolean courtMantleAwarded = false;
    private int voidInvasionsCleared = 0;
    private int pendingInvasionReports = 0;
    private int pendingInvasionLevelSum = 0;
    private boolean aliceQuestActive = false;
    private int aliceDMonstersKilled = 0;
    private boolean aliceQuestCompleted = false;
    private boolean receivedSpiritualSword = false;
    /** Superó a Redfox: es Segador oficial (tener la espada ya no basta). */
    private boolean reaperOfficial = false;
    /** Ya intentó llamar a su espada por su nombre. */
    private boolean swordNameSpoken = false;
    private boolean firstReleaseUnlocked = false;

    // Espada Espiritual Única por Partida (se genera aleatoriamente una sola vez por mundo/partida)
    private boolean soulBladeRolled = false;
    private String soulBladeStyle = "";
    private String soulBladeElement = "";
    private String soulBladeRelease = "";
    private String soulBladeResonance = "";
    private int soulBladeVariant = 0;

    // Transformación / Manto Celestial (Hagoromo divino estilo Gear 5)
    private boolean celestialMantleActive = false;
    private long celestialMantleUntilTick = 0L;

    // Mana suppression while First Release is active
    private float lastReleasedManaCap = -1.0f;

    // Bandit Nemesis / Revenge System
    private int banditsKilledToday = 0;
    private int banditsKilledYesterday = 0;
    private long lastAmbushCheckDay = -1L;
    private boolean pendingAmbushToday = false;

    // Cooldown de Técnicas Espirituales (spellId -> gameTick en que termina el enfriamiento)
    private final Map<String, Long> skillCooldownUntilTick = new HashMap<>();
    private final Map<String, Integer> skillCooldownTotalTicks = new HashMap<>();

    // Nombre de ubicación actual (Reino / Aldea)
    private String currentLocationName = "";

    // Megu (Artesana de Reforjas) & Yunque Mágico
    private int meguReforgeCount = 0;
    private boolean meguAnvilUnlocked = false;

    // Densidad del Alma (atributo oculto): techo de stats y desvío a Furia Primordial en almas densas
    private boolean soulDensityRolled = false;
    private String soulDensityId = SoulDensity.MINOR.getId();
    private int soulDensityStatCap = 42;

    // Furia Primordial / Destino Celestial (Manto Celestial en almas de densidad Alta o Irregular)
    private boolean primordialDestiny = false;
    private boolean swordRejectionTriggered = false;
    private boolean aliceSentToRedfox = false;
    private boolean primordialFuryTabUnlocked = false;
    private boolean primordialFuryTrained = false;
    private float primordialFuryCharge = 0.0f; // 0.0f a 100.0f
    private boolean primordialFuryActive = false;
    // Forma Super (Cap. 3): la lógica vive en superform.SuperForm
    private boolean superFormUnlocked = false;
    private boolean superFormActive = false;
    private float superEnergy = 0.0f; // 0 a 100

    // Grimorio Personal estilo Black Clover (Hechiceros de la Corte)
    private boolean hasCourtGrimoire = false;
    /** Grimorio especial temprano ("tomper" / "shadow_frog"; vacío = ninguno). Ver SpecialGrimoireHelper. */
    private String specialGrimoirePath = "";
    private boolean grimoireSummoned = false;
    private boolean grimoireRankCSpellClaimed = false;
    // Examen de Ascenso del Gremio: índice del rango más alto cuyo examen fue aprobado (0 = ninguno)
    private int guildExamClearedRank = 0;
    private final Map<String, Integer> unlockedGrimoireSpells = new LinkedHashMap<>();
    // Progreso parcial de Polvo Arcano (estilo God of War) invertido en mejorar cada hechizo ISB
    private final Map<String, Integer> spellUpgradeProgress = new LinkedHashMap<>();
    // Afinidad del Grimorio (0..1000): desbloqueo escalonado de hechizos, Mana Zone, High Mana Zone y Ultimate
    public static final int GRIMOIRE_AFFINITY_MAX = 1000;
    /** El camino Antimagia sigue creciendo tras los 1000: cada 100 alarga la Forma Negra (hasta 2000). */
    /** Tope de afinidad de la Antimagia: 1000 (la duración de la Forma Negra ahora sale de la pestaña Facción). */
    public static final int ANTIMAGIC_AFFINITY_MAX = 1000;
    private int grimoireAffinity = 0;
    private boolean grimoireAffinityMigrated = false;
    private int grimoireAffinityAnnouncedTier = 0;
    // Camino del Mago de la Corte (fijado al iniciar la iniciación)
    private CourtMagePath courtPath = CourtMagePath.NONE;
    // Camino Antimagia: espada del grimorio elegida (ver AntiMagicBlade)
    private String activeAntiMagicBlade = "";
    // Selector de poderes activos: IDs de hechizos ocultados voluntariamente de la rueda
    private final Set<String> disabledWheelSpells = new HashSet<>();
    // Elementos Extras ganados jugando (Sombra...), adicionales al elemento de nacimiento
    private final Set<ExtraElement> extraElements = java.util.EnumSet.noneOf(ExtraElement.class);
    // Forma Negra (Antimagia): x2 a las estadísticas RPG hasta este tick (no se guarda en disco)
    private long antiMagicBlackFormUntilTick = 0L;

    // Mana Zone (Zona de Maná exclusiva de los Magos de la Corte)
    private boolean manaZoneUnlocked = false;
    private boolean cultistBossDefeated = false;
    private long manaZoneUntilTick = 0L;
    private float manaZoneRadius = 10.0F;

    // Maestría: la XP que sobra en el tope de nivel genera puntos para ventajas menores (ver MasteryPerk)
    private int masteryXp = 0;
    // Dominio (post nivel 90): arranca en 100% y sube 1 punto por cada "nivel" de XP; cada punto sobre 100 = +1% de poder
    public static final int DOMINION_BASE = 100;
    private long dominionXp = 0L;
    private int dominion = DOMINION_BASE;
    private int masteryPoints = 0;
    private final Map<MasteryPerk, Integer> masteryRanks = new EnumMap<>(MasteryPerk.class);

    public PlayerRpgData() {
    }

    public boolean hasKilledFirstMonster() {
        return hasKilledFirstMonster;
    }

    public void setHasKilledFirstMonster(boolean hasKilled) {
        this.hasKilledFirstMonster = hasKilled;
    }

    public boolean isWarTrialCompleted() {
        return warTrialCompleted;
    }

    public void setWarTrialCompleted(boolean completed) {
        this.warTrialCompleted = completed;
    }

    public boolean isAliceCombatTrialCompleted() {
        return aliceCombatTrialCompleted;
    }

    public void setAliceCombatTrialCompleted(boolean completed) {
        this.aliceCombatTrialCompleted = completed;
    }

    public boolean isRedfoxCombatTrialCompleted() {
        return redfoxCombatTrialCompleted;
    }

    public void setRedfoxCombatTrialCompleted(boolean completed) {
        this.redfoxCombatTrialCompleted = completed;
    }

    public boolean isReaperEmblemUnlocked() {
        return reaperEmblemUnlocked;
    }

    public void setReaperEmblemUnlocked(boolean unlocked) {
        this.reaperEmblemUnlocked = unlocked;
    }

    public boolean isMiraiRecruited() {
        return miraiRecruited;
    }

    public void setMiraiRecruited(boolean recruited) {
        this.miraiRecruited = recruited;
    }

    public boolean isMiraiSubLieutenant() {
        return miraiSubLieutenant;
    }

    public void setMiraiSubLieutenant(boolean subLieutenant) {
        this.miraiSubLieutenant = subLieutenant;
    }

    public boolean isCourtMantleAwarded() {
        return courtMantleAwarded;
    }

    public void setCourtMantleAwarded(boolean awarded) {
        this.courtMantleAwarded = awarded;
    }

    public int getVoidInvasionsCleared() {
        return voidInvasionsCleared;
    }

    public void recordVoidInvasionVictory(int invasionLevel) {
        int safeLvl = Math.max(1, Math.min(10, invasionLevel));
        this.voidInvasionsCleared++;
        this.pendingInvasionReports++;
        this.pendingInvasionLevelSum += safeLvl;
    }

    public int getPendingInvasionReports() {
        return pendingInvasionReports;
    }

    public int getPendingInvasionLevelSum() {
        return pendingInvasionLevelSum;
    }

    public void clearPendingInvasionReports() {
        this.pendingInvasionReports = 0;
        this.pendingInvasionLevelSum = 0;
    }

    public boolean isAliceQuestActive() {
        return aliceQuestActive;
    }

    public void setAliceQuestActive(boolean active) {
        this.aliceQuestActive = active;
    }

    public int getAliceDMonstersKilled() {
        return aliceDMonstersKilled;
    }

    public void setAliceDMonstersKilled(int killed) {
        this.aliceDMonstersKilled = killed;
    }

    public boolean isAliceQuestCompleted() {
        return aliceQuestCompleted;
    }

    public void setAliceQuestCompleted(boolean completed) {
        this.aliceQuestCompleted = completed;
    }

    public boolean hasReceivedSpiritualSword() {
        return receivedSpiritualSword;
    }

    public void setReceivedSpiritualSword(boolean received) {
        this.receivedSpiritualSword = received;
    }

    public boolean isReaperOfficial() {
        return reaperOfficial;
    }

    public void setReaperOfficial(boolean official) {
        this.reaperOfficial = official;
    }

    public boolean isSwordNameSpoken() {
        return swordNameSpoken;
    }

    public void setSwordNameSpoken(boolean spoken) {
        this.swordNameSpoken = spoken;
    }

    public boolean isFirstReleaseUnlocked() {
        return firstReleaseUnlocked;
    }

    public void setFirstReleaseUnlocked(boolean unlocked) {
        this.firstReleaseUnlocked = unlocked;
    }

    public boolean hasRolledSoulBlade() {
        return soulBladeRolled;
    }

    public void setSoulBladeTraits(String style, String element, String release, String resonance) {
        setSoulBladeTraits(style, element, release, resonance, 0);
    }

    public void setSoulBladeTraits(String style, String element, String release, String resonance, int variant) {
        this.soulBladeRolled = true;
        this.soulBladeStyle = style != null ? style : "";
        this.soulBladeElement = element != null ? element : "";
        this.soulBladeRelease = release != null ? release : "";
        this.soulBladeResonance = resonance != null ? resonance : "";
        this.soulBladeVariant = Math.max(0, variant % 2);
    }

    public void resetSoulBladeTraits() {
        this.soulBladeRolled = false;
        this.soulBladeStyle = "";
        this.soulBladeElement = "";
        this.soulBladeRelease = "";
        this.soulBladeResonance = "";
        this.soulBladeVariant = 0;
    }

    public int getSoulBladeVariant() {
        return soulBladeVariant;
    }

    public void setSoulBladeVariant(int soulBladeVariant) {
        this.soulBladeVariant = Math.max(0, soulBladeVariant % 2);
    }

    public String getSoulBladeStyle() {
        return soulBladeStyle;
    }

    public void setSoulBladeStyle(String soulBladeStyle) {
        this.soulBladeStyle = soulBladeStyle != null ? soulBladeStyle : "";
    }

    public String getSoulBladeElement() {
        return soulBladeElement;
    }

    public void setSoulBladeElement(String soulBladeElement) {
        this.soulBladeElement = soulBladeElement != null ? soulBladeElement : "";
    }

    public String getSoulBladeRelease() {
        return soulBladeRelease;
    }

    public void setSoulBladeRelease(String soulBladeRelease) {
        this.soulBladeRelease = soulBladeRelease != null ? soulBladeRelease : "";
    }

    public String getSoulBladeResonance() {
        return soulBladeResonance;
    }

    public void setSoulBladeResonance(String soulBladeResonance) {
        this.soulBladeResonance = soulBladeResonance != null ? soulBladeResonance : "";
    }

    public int getReputationScore() {
        return reputationScore;
    }

    public void setReputationScore(int score) {
        this.reputationScore = Math.max(-100, Math.min(100, score));
    }

    public int addReputation(int delta) {
        int oldScore = this.reputationScore;
        this.reputationScore = Math.max(-100, Math.min(100, this.reputationScore + delta));
        return this.reputationScore - oldScore;
    }

    public ReputationTier getReputationTier() {
        return ReputationTier.fromScore(this.reputationScore);
    }

    public boolean isCriminal() {
        return reputationScore < 0;
    }

    public long getBounty() {
        return Math.max(0L, bounty);
    }

    public void setBounty(long amount) {
        this.bounty = Math.max(0L, amount);
    }

    public long addBounty(long delta) {
        long old = this.bounty;
        this.bounty = Math.max(0L, this.bounty + delta);
        return this.bounty - old;
    }

    public long getLastLeoHuntTick() {
        return lastLeoHuntTick;
    }

    public void setLastLeoHuntTick(long tick) {
        this.lastLeoHuntTick = Math.max(0L, tick);
    }

    public long getTencsBalance() {
        return tencsBalance;
    }

    public void setTencsBalance(long balance) {
        this.tencsBalance = balance;
    }

    public long addTencsBalance(long delta) {
        this.tencsBalance += delta;
        return this.tencsBalance;
    }

    public long getLastPatrolTick() {
        return lastPatrolTick;
    }

    public void setLastPatrolTick(long tick) {
        this.lastPatrolTick = Math.max(0L, tick);
    }

    public boolean isDashing(long currentTick) {
        return currentTick < dashIFrameUntilTick;
    }

    public void triggerDash(long currentTick, int iFrameTicks) {
        this.dashIFrameUntilTick = currentTick + iFrameTicks;
        this.prevDashTick = this.lastDashTick;
        this.lastDashTick = currentTick;
    }

    /** Alarga la invulnerabilidad del dash sin contar como un dash nuevo. */
    public void extendDashIFrames(long untilTick) {
        this.dashIFrameUntilTick = Math.max(this.dashIFrameUntilTick, untilTick);
    }

    public com.pablo.tenseicraft.skills.SkillTreeData getSkillTree() {
        return skillTree;
    }

    /** Cargas del dash: 2 con Dash III. */
    public int getDashCharges() {
        return com.pablo.tenseicraft.skills.SkillTree.level(this, com.pablo.tenseicraft.skills.SkillNode.DASH) >= 3 ? 2 : 1;
    }

    /** Tick contra el que se mide el enfriamiento: con 2 cargas, el dash anterior al último. */
    private long dashCooldownReferenceTick() {
        return getDashCharges() >= 2 ? prevDashTick : lastDashTick;
    }

    public static final int BASE_DASH_COOLDOWN_TICKS = 200; // 10 segundos por defecto
    public static final int MIN_DASH_COOLDOWN_TICKS = 20;   // 1 segundo mínimo (~70 puntos en Destreza)
    public static final float DASH_MANA_COST = 20.0f; // Consume 20 PM al dashear

    public long getLastDashTick() {
        return lastDashTick;
    }

    public int getDashCooldownTicks(Player player) {
        int dexterity = (player != null) ? getMobilityDexterity(player) : 0;
        // Base 200 ticks (10s), reducido linealmente hasta un mínimo de 20 ticks (1s) al llegar a ~70 puntos de Destreza
        int reduction = (int) Math.round(Math.max(0, dexterity) * (180.0 / 70.0));
        int baseCd = Math.max(MIN_DASH_COOLDOWN_TICKS, BASE_DASH_COOLDOWN_TICKS - reduction);
        if (this.hasDivineGodBlessingUnlocked() && getPatronGod() == GreekGod.HERMES) {
            int tier = GreekGod.getBlessingTier(getRank());
            double mult = tier == 1 ? 0.80 : (tier == 2 ? 0.70 : 0.65);
            baseCd = Math.max(MIN_DASH_COOLDOWN_TICKS, (int) Math.round(baseCd * mult));
        }
        if (player != null && WindBeltItem.isEquipped(player)) {
            baseCd = Math.max(MIN_DASH_COOLDOWN_TICKS,
                    (int) Math.round(baseCd * WindBeltItem.DASH_COOLDOWN_MULTIPLIER));
        }
        // Pulsera del Viento (Kaelen): −15% de enfriamiento del esquive
        if (player != null && com.pablo.tenseicraft.items.accessory.TenseiAccessoryItem.isEquipped(player,
                com.pablo.tenseicraft.items.ModItems.WIND_BRACELET.get())) {
            baseCd = Math.max(MIN_DASH_COOLDOWN_TICKS, (int) Math.round(baseCd * 0.85));
        }
        if (com.pablo.tenseicraft.skills.SkillTree.level(this, com.pablo.tenseicraft.skills.SkillNode.DASH) >= 2) {
            baseCd = Math.max(MIN_DASH_COOLDOWN_TICKS, (int) Math.round(baseCd * 0.80));
        }
        return baseCd;
    }

    public long getDashCooldownRemainingTicks(long currentTick, Player player) {
        long ref = dashCooldownReferenceTick();
        if (ref < 0) {
            return 0L;
        }
        long until = ref + getDashCooldownTicks(player);
        return Math.max(0L, until - currentTick);
    }

    /** Reduce el cooldown restante del dash multiplicándolo por {@code factor} (0.5 = a la mitad). */
    public void scaleDashCooldown(long currentTick, Player player, double factor) {
        long remaining = getDashCooldownRemainingTicks(currentTick, player);
        if (remaining <= 0L) return;
        long cut = remaining - Math.round(remaining * Math.max(0.0D, Math.min(1.0D, factor)));
        if (getDashCharges() >= 2) {
            this.prevDashTick -= cut;
        } else {
            this.lastDashTick -= cut;
        }
    }

    public boolean canDash(long currentTick, Player player) {
        long ref = dashCooldownReferenceTick();
        return hasSkill("agility_dash")
                && (ref < 0 || (currentTick - ref) >= getDashCooldownTicks(player))
                && (player == null || getCurrentMana(player) >= DASH_MANA_COST || isFreeAirDash(player));
    }

    /** Paso de viento II: el dash en el aire no gasta maná. */
    public boolean isFreeAirDash(Player player) {
        return player != null && !player.onGround()
                && com.pablo.tenseicraft.skills.SkillTree.level(this, com.pablo.tenseicraft.skills.SkillNode.WIND_STEP) >= 2;
    }

    public int getJumpCount() {
        return jumpCount;
    }

    public void setJumpCount(int count) {
        this.jumpCount = Math.max(0, count);
    }

    public boolean incrementJumpCount(Player player) {
        this.jumpCount++;
        if (this.jumpCount >= 100 && !hasSkill("agility_double_jump")) {
            unlockedSkills.add("agility_double_jump");
            return true;
        }
        return false;
    }

    public boolean canDoubleJumpAirborne() {
        return hasSkill("agility_double_jump") && canDoubleJumpAirborne;
    }

    public void setCanDoubleJumpAirborne(boolean can) {
        this.canDoubleJumpAirborne = can;
    }

    public long getLastDoubleJumpTick() {
        return lastDoubleJumpTick;
    }

    public void triggerDoubleJump(long currentTick) {
        this.canDoubleJumpAirborne = false;
        this.lastDoubleJumpTick = currentTick;
    }

    public float getMaxMana(Player player) {
        if (player != null && IronsSpellsCompat.isLoaded()) {
            float ironsMax = IronsSpellsCompat.getIronsMaxMana(player);
            if (ironsMax > 0.0f) {
                return ironsMax;
            }
        }
        int tier = getChannelMagicTier();
        int spirit = (player != null) ? getTotalStatPoints(player, StatType.SPIRIT) : 5;
        // Standard baseline at 5 Spirit (tier 1) = 100.0 MP. +/- 10 MP per Spirit point relative to 5, +25 MP per extra channel tier
        float base = Math.max(20.0f, 100.0f + ((spirit - 5) * 10.0f) + ((tier - 1) * 25.0f));
        return base * (1.0f + (float) getMasteryBonus(MasteryPerk.MANA));
    }

    public float getCurrentMana(Player player) {
        if (player != null && IronsSpellsCompat.isLoaded()) {
            float ironsMana = IronsSpellsCompat.getIronsMana(player);
            if (ironsMana >= 0.0f) {
                this.currentMana = ironsMana;
                return ironsMana;
            }
        }
        if (currentMana < 0.0f) {
            currentMana = getMaxMana(player);
        }
        return Math.min(currentMana, getMaxMana(player));
    }

    public void setCurrentMana(float mana) {
        this.currentMana = Math.max(0.0f, mana);
    }

    public void setCurrentMana(Player player, float mana) {
        this.currentMana = Math.max(0.0f, mana);
        if (player != null && IronsSpellsCompat.isLoaded()) {
            IronsSpellsCompat.setIronsMana(player, this.currentMana);
        }
    }

    /** Restaura maná (acotado al máximo) y lo refleja en Iron's Spells. Usado por VoidApple / BladeSanctuary. */
    public void addMana(Player player, float amount) {
        if (amount <= 0.0f) return;
        float max = getMaxMana(player);
        setCurrentMana(player, Math.min(max, getCurrentMana(player) + amount));
    }

    public boolean consumeMana(Player player, float amount) {
        if (this.grimoireSummoned && amount > 0.0f) {
            amount *= 2.0f;
        }
        if (player != null && IronsSpellsCompat.isLoaded()) {
            boolean consumed = IronsSpellsCompat.consumeIronsMana(player, amount);
            if (consumed) {
                this.currentMana = IronsSpellsCompat.getIronsMana(player);
                return true;
            }
            return false;
        }
        float current = getCurrentMana(player);
        if (current >= amount) {
            this.currentMana = current - amount;
            return true;
        }
        return false;
    }

    public void regenerateMana(Player player, float amount) {
        if (player != null && isHoldingReleasedSpiritualSword(player)) {
            // Con la Primera Liberación activa, el espíritu está en trance: el maná NO se regenera pasivamente
            return;
        }
        if (player != null && IronsSpellsCompat.isLoaded()) {
            // Iron's Spells gestiona su propia regeneración continua vía AttributeRegistry.MANA_REGEN
            return;
        }
        float max = getMaxMana(player);
        float current = getCurrentMana(player);
        this.currentMana = Math.min(max, current + amount);
    }

    public boolean isSkillOnCooldown(String skillId, long currentTick) {
        Long until = skillCooldownUntilTick.get(skillId);
        return until != null && currentTick < until;
    }

    public long getSkillCooldownRemainingTicks(String skillId, long currentTick) {
        Long until = skillCooldownUntilTick.get(skillId);
        if (until == null) return 0;
        return Math.max(0, until - currentTick);
    }

    public int getSkillCooldownTotalTicks(String skillId) {
        return skillCooldownTotalTicks.getOrDefault(skillId, 100);
    }

    public Map<String, Long> getSkillCooldownUntilMap() {
        return Collections.unmodifiableMap(skillCooldownUntilTick);
    }

    /**
     * Reduce cooldown ticks proportionally with player Dexterity (-1.2% per point, max -60% at 50 Dex).
     */
    public int getGenericCooldownTicks(Player player, int baseTicks) {
        int dex = (player != null) ? getMobilityDexterity(player) : 0;
        float cdr = Math.min(0.60f, Math.max(0, dex) * 0.012f);
        return Math.max(Math.min(baseTicks, 20), Math.round(baseTicks * (1.0f - cdr)));
    }

    public int getTechniqueCooldownTicks(Player player, SpiritualTechnique tech) {
        return getGenericCooldownTicks(player, tech.getCooldownTicks());
    }

    public void setSkillCooldown(String skillId, long currentTick, int cooldownTicks) {
        skillCooldownUntilTick.put(skillId, currentTick + cooldownTicks);
        skillCooldownTotalTicks.put(skillId, Math.max(1, cooldownTicks));
    }

    public float getLastReleasedManaCap() {
        return lastReleasedManaCap;
    }

    public void setLastReleasedManaCap(float cap) {
        this.lastReleasedManaCap = cap;
    }

    public int getBanditsKilledToday() {
        return banditsKilledToday;
    }

    public void incrementBanditsKilledToday() {
        this.banditsKilledToday++;
    }

    public int getBanditsKilledYesterday() {
        return banditsKilledYesterday;
    }

    public void setBanditsKilledYesterday(int count) {
        this.banditsKilledYesterday = count;
    }

    public long getLastAmbushCheckDay() {
        return lastAmbushCheckDay;
    }

    public void setLastAmbushCheckDay(long day) {
        this.lastAmbushCheckDay = day;
    }

    public boolean isPendingAmbushToday() {
        return pendingAmbushToday;
    }

    public void setPendingAmbushToday(boolean pending) {
        this.pendingAmbushToday = pending;
    }

    public void advanceBanditDay(long newDay) {
        this.banditsKilledYesterday = this.banditsKilledToday;
        this.banditsKilledToday = 0;
        this.lastAmbushCheckDay = newDay;
    }

    public int getChannelMagicUses() {
        return channelMagicUses;
    }

    public void setChannelMagicUses(int uses) {
        this.channelMagicUses = Math.max(0, uses);
    }

    public int getChannelMagicTier() {
        if (channelMagicUses >= 100) return 5;
        if (channelMagicUses >= 65) return 4;
        if (channelMagicUses >= 35) return 3;
        if (channelMagicUses >= 15) return 2;
        return 1;
    }

    public boolean incrementChannelMagicUses() {
        int oldTier = getChannelMagicTier();
        this.channelMagicUses++;
        int newTier = getChannelMagicTier();
        return newTier > oldTier;
    }

    public void activateSpiritSurge(long currentTick, int durationTicks, int bonus) {
        this.spiritSurgeUntilTick = currentTick + durationTicks;
        this.spiritSurgeBonus = bonus;
    }

    public boolean isSpiritSurgeActive(long currentTick) {
        return currentTick < spiritSurgeUntilTick;
    }

    public int getActiveSpiritSurgeBonus(long currentTick) {
        return isSpiritSurgeActive(currentTick) ? spiritSurgeBonus : 0;
    }

    public void activateAura(long currentTick, int durationTicks) {
        this.auraVisibleUntilTick = currentTick + durationTicks;
        this.auraSenseUntilTick = currentTick + durationTicks;
    }

    public boolean isAuraVisible(long currentTick) {
        return currentTick < auraVisibleUntilTick;
    }

    public boolean hasAuraSenseActive(long currentTick) {
        return currentTick < auraSenseUntilTick;
    }

    public long getAuraVisibleUntilTick() {
        return auraVisibleUntilTick;
    }

    public long getAuraSenseUntilTick() {
        return auraSenseUntilTick;
    }

    public void activateOppressiveAura(long currentTick, int durationTicks) {
        this.oppressiveAuraUntilTick = currentTick + durationTicks;
    }

    public boolean isOppressiveAuraActive(long currentTick) {
        return currentTick < oppressiveAuraUntilTick;
    }

    public long getOppressiveAuraUntilTick() {
        return oppressiveAuraUntilTick;
    }

    public boolean hasManaZoneUnlocked() {
        return manaZoneUnlocked;
    }

    public void setManaZoneUnlocked(boolean unlocked) {
        this.manaZoneUnlocked = unlocked;
    }

    /** Durable record of a Cultist Boss kill (persistentData is not copied on death). Used by Main Story Chapter 7. */
    public boolean hasDefeatedCultistBoss() {
        return cultistBossDefeated;
    }

    public void setCultistBossDefeated(boolean defeated) {
        this.cultistBossDefeated = defeated;
    }

    public void activateManaZone(long currentTick, int durationTicks, float radius) {
        this.manaZoneUntilTick = currentTick + durationTicks;
        this.manaZoneRadius = radius;
    }

    public void clearManaZone() {
        this.manaZoneUntilTick = 0L;
    }

    public boolean isManaZoneActive(long currentTick) {
        return currentTick < this.manaZoneUntilTick;
    }

    public long getManaZoneUntilTick() {
        return manaZoneUntilTick;
    }

    public float getManaZoneRadius() {
        return manaZoneRadius;
    }

    public boolean isCelestialMantleActive(long currentTick) {
        return celestialMantleActive || (currentTick > 0 && currentTick < celestialMantleUntilTick);
    }

    public boolean isCelestialMantleActive() {
        return celestialMantleActive;
    }

    public void setCelestialMantleActive(boolean active) {
        this.celestialMantleActive = active;
    }

    public void activateCelestialMantle(long currentTick, int durationTicks) {
        this.celestialMantleUntilTick = currentTick + durationTicks;
    }

    public long getCelestialMantleUntilTick() {
        return celestialMantleUntilTick;
    }

    // === Densidad del Alma (Atributo Oculto) & Furia Primordial ===
    public SoulDensity getSoulDensity() {
        SoulDensity parsed = SoulDensity.fromId(this.soulDensityId);
        return (parsed != null) ? parsed : SoulDensity.MINOR;
    }

    public int getSoulDensityStatCap() {
        SoulDensity density = getSoulDensity();
        // Guardados antiguos de almas Irregulares tenían Integer.MAX_VALUE: cae fuera de rango y se normaliza aquí.
        if (this.soulDensityStatCap < density.getMinCap() || this.soulDensityStatCap > density.getMaxCap()) {
            return density.getMinCap();
        }
        return this.soulDensityStatCap;
    }

    public boolean isDenseSoul() {
        return getSoulDensity().isDenseSoul();
    }

    public float getSkillManaCostMultiplier() {
        float base = getSoulDensity().getManaCostMultiplier();
        // Linaje Noble: el sobrecoste de maná se reduce a la mitad con la afinidad (el gran caudal lo compensa el Manto Noble)
        return base - (base - 1.0f) * 0.5f * getNobleDensityRelief();
    }

    public float getTechniqueFailChance() {
        return getSoulDensity().getFailChance() * (1.0f - getNobleDensityRelief());
    }

    public float getTechniqueEffectivenessMultiplier() {
        float base = getSoulDensity().getEffectivenessMultiplier();
        return base + (1.0f - base) * getNobleDensityRelief();
    }

    public boolean rollSoulDensityIfNeeded(RandomSource random) {
        if (this.soulDensityRolled) {
            return false;
        }
        setSoulDensity(SoulDensity.rollRandom(random), random);
        return true;
    }

    public void setSoulDensity(SoulDensity density, RandomSource random) {
        SoulDensity target = (density != null) ? density : SoulDensity.MINOR;
        this.soulDensityRolled = true;
        this.soulDensityId = target.getId();
        this.soulDensityStatCap = target.rollStatCap(random);
        this.primordialDestiny = target.isDenseSoul();
    }

    public boolean hasPrimordialDestiny() {
        return isDenseSoul();
    }

    public void setPrimordialDestiny(boolean primordialDestiny) {
        this.primordialDestiny = primordialDestiny;
    }

    public boolean isSwordRejectionTriggered() {
        return swordRejectionTriggered;
    }

    public void setSwordRejectionTriggered(boolean triggered) {
        this.swordRejectionTriggered = triggered;
    }

    public boolean isAliceSentToRedfox() {
        return aliceSentToRedfox;
    }

    public void setAliceSentToRedfox(boolean sent) {
        this.aliceSentToRedfox = sent;
    }

    public boolean isPrimordialFuryTabUnlocked() {
        return primordialFuryTabUnlocked;
    }

    public void setPrimordialFuryTabUnlocked(boolean unlocked) {
        this.primordialFuryTabUnlocked = unlocked;
    }

    public boolean isPrimordialFuryTrained() {
        return primordialFuryTrained;
    }

    public void setPrimordialFuryTrained(boolean trained) {
        this.primordialFuryTrained = trained;
    }

    public float getPrimordialFuryCharge() {
        return primordialFuryCharge;
    }

    public void setPrimordialFuryCharge(float charge) {
        this.primordialFuryCharge = Math.max(0.0f, Math.min(100.0f, charge));
    }

    public void addPrimordialFuryCharge(float delta) {
        setPrimordialFuryCharge(this.primordialFuryCharge + delta);
    }

    public boolean isPrimordialFuryActive() {
        return primordialFuryActive;
    }

    public void setPrimordialFuryActive(boolean active) {
        this.primordialFuryActive = active;
    }

    public boolean isSuperFormUnlocked() {
        return superFormUnlocked;
    }

    public void setSuperFormUnlocked(boolean unlocked) {
        this.superFormUnlocked = unlocked;
    }

    public boolean isSuperFormActive() {
        return superFormActive;
    }

    public void setSuperFormActive(boolean active) {
        this.superFormActive = active;
    }

    public float getSuperEnergy() {
        return superEnergy;
    }

    public void setSuperEnergy(float energy) {
        this.superEnergy = Math.max(0.0f, Math.min(com.pablo.tenseicraft.superform.SuperForm.MAX_ENERGY, energy));
    }

    public void activateSpiritualResonance(long currentTick, int durationTicks, int cinematicTicks) {
        this.spiritualResonanceUntilTick = currentTick + durationTicks;
        this.spiritualResonanceCinematicUntilTick = currentTick + cinematicTicks;
        this.auraVisibleUntilTick = currentTick + durationTicks;
        this.oppressiveAuraUntilTick = currentTick + cinematicTicks;
    }

    public boolean isSpiritualResonanceActive(long currentTick) {
        return currentTick < spiritualResonanceUntilTick;
    }

    public boolean isSpiritualResonanceCinematicActive(long currentTick) {
        return currentTick < spiritualResonanceCinematicUntilTick;
    }

    public long getSpiritualResonanceUntilTick() {
        return spiritualResonanceUntilTick;
    }

    public long getSpiritualResonanceCinematicUntilTick() {
        return spiritualResonanceCinematicUntilTick;
    }

    public void activatePrimordialCinematic(long currentTick, int cinematicTicks) {
        this.primordialCinematicUntilTick = currentTick + cinematicTicks;
        this.auraVisibleUntilTick = Math.max(this.auraVisibleUntilTick, currentTick + 525L);
        this.oppressiveAuraUntilTick = Math.max(this.oppressiveAuraUntilTick, currentTick + cinematicTicks);
    }

    public boolean isPrimordialCinematicActive(long currentTick) {
        return currentTick < primordialCinematicUntilTick;
    }

    public long getPrimordialCinematicUntilTick() {
        return primordialCinematicUntilTick;
    }

    public String getChosenGuardian() {
        return chosenGuardian != null ? chosenGuardian : "";
    }

    public void setChosenGuardian(String guardian) {
        this.chosenGuardian = (guardian != null) ? guardian.toLowerCase(Locale.ROOT).trim() : "";
    }

    public boolean hasChosenGuardian() {
        return chosenGuardian != null && !chosenGuardian.isEmpty();
    }

    public UUID getSummonedGuardianUuid() {
        return summonedGuardianUuid;
    }

    public void setSummonedGuardianUuid(UUID uuid) {
        this.summonedGuardianUuid = uuid;
    }

    public int getGuardianVitalEnergy() {
        return guardianVitalEnergy;
    }

    public void setGuardianVitalEnergy(int vitalEnergy) {
        this.guardianVitalEnergy = Math.max(0, vitalEnergy);
    }

    public void addGuardianVitalEnergy(int amount) {
        if (amount > 0) {
            this.guardianVitalEnergy += amount;
        }
    }

    /**
     * Calcula la estadística de Aura (Poder del Alma):
     * Promedio equilibrado de todas las estadísticas activas del jugador.
     * Cuanto más fuerte es el jugador, más imponente y grande es su aura.
     */
    public float getAuraStat(Player player) {
        if (player == null) return 1.0f;
        int fort = getTotalStatPoints(player, StatType.FORTITUDE);
        int dex = getTotalStatPoints(player, StatType.DEXTERITY);
        int spirit = getTotalStatPoints(player, StatType.SPIRIT);
        int luck = getTotalStatPoints(player, StatType.LUCK);
        // El Daño suma lo que tenga por encima del valor base, para no cambiar la escala de las auras existentes
        int damage = getTotalStatPoints(player, StatType.DAMAGE) - 5;
        float rawAura = Math.max(1.0f, (fort + dex + spirit + luck + damage) / 4.0f);
        return Math.max(1.0f, rawAura * powerOutputRatio);
    }

    public float getPowerOutputRatio() {
        return powerOutputRatio;
    }

    public void setPowerOutputRatio(float ratio) {
        this.powerOutputRatio = Math.max(0.01f, Math.min(1.0f, ratio));
    }

    public float getMoveSpeedRatio() {
        return moveSpeedRatio;
    }

    public void setMoveSpeedRatio(float ratio) {
        this.moveSpeedRatio = Math.max(0.10f, Math.min(1.0f, ratio));
    }

    public float getAttackSpeedRatio() {
        return attackSpeedRatio;
    }

    public void setAttackSpeedRatio(float ratio) {
        this.attackSpeedRatio = Math.max(0.10f, Math.min(1.0f, ratio));
    }

    public float getJumpHeightRatio() {
        return jumpHeightRatio;
    }

    public void setJumpHeightRatio(float ratio) {
        this.jumpHeightRatio = Math.max(0.00f, Math.min(1.0f, ratio));
    }

    public void setPowerControl(float power, float speed, float attack, float jump) {
        setPowerOutputRatio(power);
        setMoveSpeedRatio(speed);
        setAttackSpeedRatio(attack);
        setJumpHeightRatio(jump);
    }

    public Set<String> getUnlockedSkills() {
        return Collections.unmodifiableSet(unlockedSkills);
    }

    public boolean hasSkill(String skillId) {
        return unlockedSkills.contains(skillId);
    }

    public boolean unlockSkill(String skillId) {
        return unlockedSkills.add(skillId);
    }

    public boolean hasDefeatedBoss(String bossId) {
        return defeatedBossIds.contains(bossId);
    }

    /** @return true si es la primera vez que se registra este jefe */
    public boolean markBossDefeated(String bossId) {
        return defeatedBossIds.add(bossId);
    }

    public Set<String> getDefeatedBossIds() {
        return Collections.unmodifiableSet(defeatedBossIds);
    }

    public int getLastNotifiedMilestone() {
        return lastNotifiedMilestone;
    }

    public void setLastNotifiedMilestone(int milestone) {
        this.lastNotifiedMilestone = Math.max(this.lastNotifiedMilestone, milestone);
    }

    public AdventurerRank getRank() {
        return AdventurerRank.fromIndex(rankIndex);
    }

    public void setRank(AdventurerRank rank) {
        this.rankIndex = rank.getIndex();
    }

    public boolean isGuildRegistered() {
        return isGuildRegistered;
    }

    public void setGuildRegistered(boolean registered) {
        this.isGuildRegistered = registered;
    }

    public boolean hasReceivedAdventurerCard() {
        return hasReceivedAdventurerCard;
    }

    public void setReceivedAdventurerCard(boolean received) {
        this.hasReceivedAdventurerCard = received;
    }

    public int getPermanentPoints(StatType statType) {
        return switch (statType) {
            case FORTITUDE -> permanentFortitude;
            case DEXTERITY -> permanentDexterity;
            case SPIRIT -> permanentSpirit;
            case LUCK -> permanentLuck;
            case DAMAGE -> permanentDamage;
        };
    }

    public void addPermanentPoints(StatType statType, int points) {
        switch (statType) {
            case FORTITUDE -> permanentFortitude += points;
            case DEXTERITY -> permanentDexterity += points;
            case SPIRIT -> permanentSpirit += points;
            case LUCK -> permanentLuck += points;
            case DAMAGE -> permanentDamage += points;
        }
    }

    public void setPermanentPoints(StatType statType, int points) {
        switch (statType) {
            case FORTITUDE -> permanentFortitude = Math.max(0, points);
            case DEXTERITY -> permanentDexterity = Math.max(0, points);
            case SPIRIT -> permanentSpirit = Math.max(0, points);
            case LUCK -> permanentLuck = Math.max(0, points);
            case DAMAGE -> permanentDamage = Math.max(0, points);
        }
    }

    public int getBonusPendingPoints() {
        return bonusPendingPoints;
    }

    public void addBonusPendingPoints(int points) {
        this.bonusPendingPoints += points;
    }

    public void setBonusPendingPoints(int points) {
        this.bonusPendingPoints = Math.max(0, points);
    }

    public boolean hasRolledBirthStats() {
        return birthStatsRolled;
    }

    public void setBirthStatsRolled(boolean rolled) {
        this.birthStatsRolled = rolled;
    }

    /**
     * Rolls innate base stats between 1 and 10 when the player first spawns in the world.
     * Standard player baseline is 5 in all stats.
     */
    public boolean rollBirthStatsIfNeeded(RandomSource random) {
        if (this.birthStatsRolled) {
            return false;
        }
        this.birthStatsRolled = true;
        this.permanentFortitude = 1 + random.nextInt(10);
        this.permanentDexterity = 1 + random.nextInt(10);
        this.permanentSpirit = 1 + random.nextInt(10);
        this.permanentLuck = 1 + random.nextInt(10);
        this.permanentDamage = 1 + random.nextInt(10);
        rollSoulDensityIfNeeded(random);
        return true;
    }

    public boolean hasDivineBlessingUnlocked() {
        return divineBlessingUnlocked;
    }

    public void setDivineBlessingUnlocked(boolean unlocked) {
        this.divineBlessingUnlocked = unlocked;
    }

    public String getPatronGodId() {
        return patronGodId != null ? patronGodId : "";
    }

    public void setPatronGodId(String godId) {
        this.patronGodId = godId != null ? godId : "";
    }

    public GreekGod getPatronGod() {
        return GreekGod.fromId(this.patronGodId);
    }

    public int getDivineAffinity() {
        return Math.max(0, Math.min(MAX_DIVINE_AFFINITY, divineAffinity));
    }

    public void setDivineAffinity(int value) {
        this.divineAffinity = Math.max(0, Math.min(MAX_DIVINE_AFFINITY, value));
    }

    public int addDivineAffinity(int delta) {
        int adjusted = delta > 0 ? Math.max(1, Math.round(delta * 0.5f)) : delta;
        setDivineAffinity(this.divineAffinity + adjusted);
        return this.divineAffinity;
    }

    public boolean hasHeraldDoublePoints() {
        return this.divineBlessingUnlocked && this.divineAffinity >= DIVINE_AFFINITY_TIER1;
    }

    public boolean hasDivineGodBlessingUnlocked() {
        return this.divineBlessingUnlocked && this.divineAffinity >= DIVINE_AFFINITY_TIER2;
    }

    // ---- Sprint 4: Reliquias, Avatar, rezos y ofrendas
    public int getDivineTrialStage() {
        return divineTrialStage;
    }

    public void setDivineTrialStage(int stage) {
        this.divineTrialStage = Math.max(0, Math.min(2, stage));
    }

    public boolean hasDivineRelic() {
        return divineBlessingUnlocked && divineTrialStage >= 1;
    }

    public boolean isDivineAvatar() {
        return divineBlessingUnlocked && divineTrialStage >= 2;
    }

    /** Avatar despierto: Avatar del dios y nivel máximo. Desbloquea la Forma de Avatar. */
    public boolean isAvatarAwakened() {
        return isDivineAvatar() && getRpgLevel() >= MAX_RPG_LEVEL;
    }

    /** Prueba divina pendiente: 1 = Reliquia, 2 = Avatar, 0 = ninguna. */
    public int getPendingDivineTrial() {
        if (!divineBlessingUnlocked || getPatronGod() == null) return 0;
        int aff = getDivineAffinity();
        if (divineTrialStage < 1 && aff >= DIVINE_AFFINITY_RELIC) return 1;
        if (divineTrialStage == 1 && aff >= MAX_DIVINE_AFFINITY) return 2;
        return 0;
    }

    public long getDivinePrayerDay() {
        return divinePrayerDay;
    }

    public void setDivinePrayerDay(long day) {
        this.divinePrayerDay = day;
    }

    public net.minecraft.nbt.CompoundTag getDivineOffering() {
        return divineOffering;
    }

    public void setDivineOffering(net.minecraft.nbt.CompoundTag tag) {
        this.divineOffering = tag == null ? new net.minecraft.nbt.CompoundTag() : tag;
    }

    public boolean hasDivineOffering() {
        return divineOffering != null && !divineOffering.isEmpty();
    }

    public int getFactionStanding(FactionType faction) {
        if (faction == null) return 0;
        return switch (faction) {
            case ADVENTURERS_GUILD -> Math.max(0, Math.min(FactionType.ADVENTURERS_GUILD.getMaxStanding(), guildFactionStanding));
            case SPIRITUAL_REAPERS -> Math.max(0, Math.min(FactionType.SPIRITUAL_REAPERS.getMaxStanding(), reaperFactionStanding));
            case COURT_MAGES -> Math.max(0, Math.min(FactionType.COURT_MAGES.getMaxStanding(), courtFactionStanding));
            case HERALDS_OF_GODS -> getDivineAffinity();
        };
    }

    public void setFactionStanding(FactionType faction, int value) {
        if (faction == null) return;
        switch (faction) {
            case ADVENTURERS_GUILD -> this.guildFactionStanding = Math.max(0, Math.min(FactionType.ADVENTURERS_GUILD.getMaxStanding(), value));
            case SPIRITUAL_REAPERS -> this.reaperFactionStanding = Math.max(0, Math.min(FactionType.SPIRITUAL_REAPERS.getMaxStanding(), value));
            case COURT_MAGES -> this.courtFactionStanding = Math.max(0, Math.min(FactionType.COURT_MAGES.getMaxStanding(), value));
            case HERALDS_OF_GODS -> setDivineAffinity(value);
        }
    }

    public int addFactionStanding(FactionType faction, int delta) {
        if (faction == null) return 0;
        setFactionStanding(faction, getFactionStanding(faction) + delta);
        return getFactionStanding(faction);
    }

    public boolean hasSpawnedAtCapital() {
        return hasSpawnedAtCapital;
    }

    public void setHasSpawnedAtCapital(boolean spawned) {
        this.hasSpawnedAtCapital = spawned;
    }

    public boolean hasMetWorldTraveler() {
        return hasMetWorldTraveler;
    }

    public void setHasMetWorldTraveler(boolean met) {
        this.hasMetWorldTraveler = met;
    }

    public int getRpgLevel() {
        return Math.max(1, rpgLevel);
    }

    public void setRpgLevel(int level) {
        this.rpgLevel = Math.max(1, Math.min(MAX_RPG_LEVEL, level));
    }

    public int getRpgXp() {
        return Math.max(0, rpgXp);
    }

    public void setRpgXp(int xp) {
        this.rpgXp = Math.max(0, xp);
    }

    public int getXpForNextLevel(int level) {
        int lvl = Math.max(1, level);
        return 80 + ((lvl - 1) * 35) + ((lvl - 1) * (lvl - 1) * 3);
    }

    public int getXpForNextLevel() {
        return getXpForNextLevel(getRpgLevel());
    }

    public int getCurrentMilestoneCap() {
        return getRank().getRequiredAscensionLevel();
    }

    public boolean isAtMilestoneCap() {
        return !getRank().isMaxRank() && getRpgLevel() >= getCurrentMilestoneCap();
    }

    /** Nivel RPG absoluto: a partir del 90 el nivel se congela y la XP alimenta el Dominio. */
    public static final int MAX_RPG_LEVEL = 90;

    /**
     * El nivel no puede subir más: tope de ascensión del rango actual, o nivel máximo absoluto.
     * Mientras tanto, la XP ganada se convierte en Maestría en vez de perderse.
     */
    public boolean isLevelCapped() {
        return isAtMilestoneCap() || getRpgLevel() >= MAX_RPG_LEVEL;
    }

    private int getLevelCap() {
        return getRank().isMaxRank() ? MAX_RPG_LEVEL : Math.min(MAX_RPG_LEVEL, getCurrentMilestoneCap());
    }

    /**
     * Grants independent RPG XP if the player has unlocked their Divine Blessing in the Astral Plane.
     * La XP que no cabe (por estar en el tope de nivel) se desvía a Maestría.
     */
    public boolean addRpgXp(ServerPlayer player, int baseAmount) {
        if (baseAmount <= 0 || !this.divineBlessingUnlocked) {
            return false;
        }

        int spirit = (player != null) ? getTotalStatPoints(player, StatType.SPIRIT) : 5;
        double spiritMult = 1.0 + (Math.max(0, spirit - 5) * 0.02);
        if (this.hasDivineGodBlessingUnlocked() && getPatronGod() == GreekGod.ATHENA) {
            int tier = GreekGod.getBlessingTier(getRank());
            double athenaMult = tier == 1 ? 1.15 : (tier == 2 ? 1.20 : 1.25);
            spiritMult *= athenaMult;
        }
        int amount = Math.max(1, (int) Math.round(baseAmount * spiritMult * RpgServerConfig.getRpgXpMultiplier()));
        return applyRpgXp(player, amount);
    }

    /**
     * Otorga exactamente la XP que falta para el siguiente nivel RPG (sin multiplicadores).
     * En el tope de rango o en el nivel 90 esa XP se convierte en Maestría o Dominio, igual que cualquier XP.
     * Usado por la Butter Cookie.
     */
    public boolean grantOneRpgLevel(ServerPlayer player) {
        if (!this.divineBlessingUnlocked) return false;
        int amount = (this.rpgLevel >= getLevelCap())
                ? getXpForNextLevel(Math.min(this.rpgLevel, MAX_RPG_LEVEL))
                : Math.max(1, getXpForNextLevel(this.rpgLevel) - getRpgXp());
        applyRpgXp(player, amount);
        return true;
    }

    /** Suma XP RPG ya calculada (sin multiplicadores), con subida de nivel y desvío a Maestría/Dominio. */
    private boolean applyRpgXp(ServerPlayer player, int amount) {
        int cap = getLevelCap();
        int overflow = 0;
        boolean leveledUp = false;

        if (this.rpgLevel >= cap) {
            overflow = amount;
            this.rpgXp = 0;
        } else {
            this.rpgXp += amount;
            while (this.rpgXp >= getXpForNextLevel(this.rpgLevel)) {
                this.rpgXp -= getXpForNextLevel(this.rpgLevel);
                this.rpgLevel++;
                leveledUp = true;
                if (this.rpgLevel >= cap) {
                    overflow = this.rpgXp;
                    this.rpgXp = 0;
                    break;
                }
            }
        }

        boolean atAbsoluteCap = this.rpgLevel >= MAX_RPG_LEVEL;
        if (atAbsoluteCap && overflow > 0) {
            int dominionGained = addDominionXp(overflow);
            if (player != null) {
                notifyDominionGain(player, overflow, dominionGained);
            }
        } else {
            int masteryPointsGained = (overflow > 0) ? addMasteryXp(overflow) : 0;
            if (player != null && overflow > 0) {
                notifyMasteryGain(player, overflow, masteryPointsGained);
            }
        }

        if (player != null) {
            if (leveledUp) {
                int pending = getPendingPointsCount();
                player.sendSystemMessage(Component.translatable(
                        "tenseicraft.rpg_level.up", this.rpgLevel, pending));
                player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.9f, 1.2f);

                if (isAtMilestoneCap()) {
                    GreekGod god = getPatronGod();
                    Component godComp = (god != null)
                            ? god.getDisplayNameComponent()
                            : Component.translatable("tenseicraft.god.fallback");
                    player.sendSystemMessage(Component.translatable("tenseicraft.milestone.cap_reached.title", cap)
                            .withStyle(ChatFormatting.BOLD));
                    player.sendSystemMessage(Component.translatable("tenseicraft.milestone.cap_reached.desc"));
                    player.sendSystemMessage(Component.translatable("tenseicraft.milestone.cap_reached.sleep", godComp));
                    player.sendSystemMessage(Component.translatable("tenseicraft.milestone.cap_reached.mastery"));
                    player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0f, 1.0f);
                }
                if (this.rpgLevel >= MAX_RPG_LEVEL) {
                    player.sendSystemMessage(Component.translatable("tenseicraft.dominion.unlocked.title")
                            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
                    player.sendSystemMessage(Component.translatable("tenseicraft.dominion.unlocked.desc", DOMINION_BASE));
                    player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0f, 0.8f);
                }

                ModAttributesHandler.updatePlayerAttributes(player);
            }
            ModNetworking.syncToPlayer(player);
            ModNetworking.sendXpGain(
                    player,
                    amount,
                    this.rpgXp,
                    getXpForNextLevel(this.rpgLevel),
                    this.rpgLevel,
                    isLevelCapped()
            );
        }
        return leveledUp;
    }

    private static final int LEGACY_POINTS_PER_MILESTONE = 3;

    public int getTotalEarnedPoints() {
        if (!this.divineBlessingUnlocked) {
            return this.bonusPendingPoints;
        }
        int levels = Math.max(0, this.rpgLevel - 1);
        // Bendición del Dios: +1 punto extra cada 2 niveles (+50% en vez de x2 para no romper el powerscaling)
        int earned = hasHeraldDoublePoints() ? (levels + (levels / 2)) : levels;
        return earned + this.bonusPendingPoints;
    }

    public int getAllocatedPointsCount() {
        return currentLifeFortitude + currentLifeDexterity + currentLifeSpirit + currentLifeLuck + currentLifeDamage;
    }

    public int getPendingPointsCount() {
        return Math.max(0, getTotalEarnedPoints() - getAllocatedPointsCount());
    }

    public boolean allocatePoint(StatType statType) {
        if (getPendingPointsCount() < 1) {
            return false;
        }
        switch (statType) {
            case FORTITUDE -> currentLifeFortitude++;
            case DEXTERITY -> currentLifeDexterity++;
            case SPIRIT -> currentLifeSpirit++;
            case LUCK -> currentLifeLuck++;
            case DAMAGE -> currentLifeDamage++;
        }
        return true;
    }

    public int getLifePoints(StatType statType) {
        return switch (statType) {
            case FORTITUDE -> currentLifeFortitude;
            case DEXTERITY -> currentLifeDexterity;
            case SPIRIT -> currentLifeSpirit;
            case LUCK -> currentLifeLuck;
            case DAMAGE -> currentLifeDamage;
        };
    }

    public void setLifePoints(StatType statType, int points) {
        switch (statType) {
            case FORTITUDE -> currentLifeFortitude = Math.max(0, points);
            case DEXTERITY -> currentLifeDexterity = Math.max(0, points);
            case SPIRIT -> currentLifeSpirit = Math.max(0, points);
            case LUCK -> currentLifeLuck = Math.max(0, points);
            case DAMAGE -> currentLifeDamage = Math.max(0, points);
        }
    }

    public void resetAllocatedPoints() {
        this.currentLifeFortitude = 0;
        this.currentLifeDexterity = 0;
        this.currentLifeSpirit = 0;
        this.currentLifeLuck = 0;
        this.currentLifeDamage = 0;
    }

    public boolean hasFreeStatReset() {
        return freeStatReset;
    }

    /** Gasta el reinicio gratis y devuelve todos los puntos asignados. @return false si no había reinicio */
    public boolean consumeFreeStatReset() {
        if (!freeStatReset) return false;
        freeStatReset = false;
        resetAllocatedPoints();
        return true;
    }

    public int getCuriosBonus(Player player, StatType statType) {
        if (player == null) return 0;
        int bonus = 0;
        var curiosOpt = CuriosApi.getCuriosInventory(player);
        if (curiosOpt.isPresent()) {
            var inv = curiosOpt.get();
            if (statType == StatType.FORTITUDE) {
                var ringOpt = inv.findFirstCurio(s -> s.getItem() instanceof WarriorRingItem);
                if (ringOpt.isPresent()) {
                    bonus += WarriorRingItem.getFortitudeBonus(ringOpt.get().stack());
                }
            } else if (statType == StatType.SPIRIT) {
                var amuletOpt = inv.findFirstCurio(s -> s.getItem() instanceof ExperienceAmuletItem);
                if (amuletOpt.isPresent()) {
                    bonus += ExperienceAmuletItem.getSpiritBonus(amuletOpt.get().stack());
                }
            } else if (statType == StatType.DEXTERITY || statType == StatType.LUCK) {
                var ancientOpt = inv.findFirstCurio(s -> s.getItem() instanceof AncientRingItem);
                if (ancientOpt.isPresent()) {
                    bonus += AncientRingItem.getDexterityAndLuckBonus(ancientOpt.get().stack());
                }
            }

            // Medallas Jerárquicas del Gremio de Aventureros (Esmeralda+: +10 Suerte; Netherita: +5 a todos excepto Suerte)
            int medalTier = GuildMedalItem.getEquippedMedalTier(player);
            if (medalTier >= 5 && statType == StatType.LUCK) {
                bonus += 10;
            }
            if (medalTier >= 7 && statType != StatType.LUCK) {
                bonus += 5;
            }
        }
        return bonus;
    }

    /**
     * Límite máximo efectivo de puntos por atributo: aplica +10% por nivel de Medalla del Gremio equipada
     * (hasta +70% con Medalla de Netherita: ej. 100 -> 170).
     */
    public int getEffectiveStatCap(Player player) {
        int baseCap = getSoulDensityStatCap();
        int medalTier = GuildMedalItem.getEquippedMedalTier(player);
        if (medalTier <= 0) {
            return baseCap;
        }
        return (int) Math.round(baseCap * (1.0D + medalTier * 0.10D));
    }

    /** Puntos base de un atributo (innatos + asignados), sin accesorios, buffs temporales ni techo de densidad. */
    public int getBaseStatPoints(StatType statType) {
        return getPermanentPoints(statType) + getLifePoints(statType);
    }

    /** Estadística con su techo blando y sin ninguna transformación ni mejora temporal. */
    private int getPlainStatPoints(Player player, StatType statType) {
        int raw = getPermanentPoints(statType) + getLifePoints(statType) + getCuriosBonus(player, statType);
        return applySoftCap(raw, getEffectiveStatCap(player));
    }

    /**
     * Destreza para lo que no debe dispararse con la Forma Super (velocidad, esquive, salto, crítico, enfriamientos y
     * multiplicadores que se aplican encima del daño). Sin la forma es la Destreza total de siempre.
     */
    public int getMobilityDexterity(Player player) {
        return getMobilityStat(player, StatType.DEXTERITY);
    }

    /** Daño para los multiplicadores que se aplican encima del daño (ver {@link #getMobilityDexterity}). */
    public int getMobilityDamage(Player player) {
        return getMobilityStat(player, StatType.DAMAGE);
    }

    private int getMobilityStat(Player player, StatType statType) {
        return superFormActive
                ? (int) Math.round(getPlainStatPoints(player, statType)
                        * com.pablo.tenseicraft.superform.SuperForm.MOBILITY_MULTIPLIER)
                : getTotalStatPoints(player, statType);
    }

    public int getTotalStatPoints(Player player, StatType statType) {
        if (superFormActive) {
            // Forma Super: ×5 y ninguna otra mejora se acumula. La Suerte no cambia (afecta a la reforja y al botín).
            int plain = getPlainStatPoints(player, statType);
            return statType == StatType.LUCK ? plain : plain * com.pablo.tenseicraft.superform.SuperForm.STAT_MULTIPLIER;
        }
        int total = getPermanentPoints(statType) + getLifePoints(statType) + getCuriosBonus(player, statType);
        if (statType == StatType.SPIRIT && player != null && player.level() != null) {
            total += getActiveSpiritSurgeBonus(player.level().getGameTime());
        }
        // 1) Techo blando de la Densidad del Alma: por encima del tope, cada punto rinde la mitad.
        total = applySoftCap(total, getEffectiveStatCap(player));
        // 2) Las transformaciones multiplican el valor ya limitado, con escalado contenido para mantener combate táctico.
        if (isDenseSoul()) {
            // Almas Densas (Alta / Irregular): NO reciben Primera Liberación ni Resonancia,
            // sino x1.75 al desatar la Furia Primordial.
            if (this.primordialFuryActive) {
                total = (int) Math.round(total * 1.75);
            }
        } else {
            boolean resonanceActive = player != null && player.level() != null
                    && isSpiritualResonanceActive(player.level().getGameTime());
            if (resonanceActive) {
                // Resonancia Espiritual: reemplaza a Primera Liberación (NO se apilan) con x1.55
                total = (int) Math.round(total * 1.55);
            } else {
                if (player != null && isHoldingReleasedSpiritualSword(player)) {
                    // Primera Liberación (pasiva en mano): +18% (+2 base) a estadísticas RPG
                    total = (int) Math.round(total * 1.18) + 2;
                }
                if (player != null && player.level() != null && spiritualResonanceUntilTick > 0) {
                    // Eco (Facción): al terminar la Resonancia conservas +15% durante 10 s (II: 20 s)
                    long since = player.level().getGameTime() - spiritualResonanceUntilTick;
                    if (since >= 0 && since < com.pablo.tenseicraft.skills.FactionEffects.resonanceEchoTicks(this)) {
                        total = (int) Math.round(total * 1.15);
                    }
                }
            }
        }
        // Forma Negra (Antimagia): x1.45 a x1.75 según el nodo Poder
        if (player != null && player.level() != null && isAntiMagicBlackFormActive(player.level().getGameTime())) {
            total = (int) Math.round(total * com.pablo.tenseicraft.skills.FactionEffects.blackFormMultiplier(this));
        }
        return total;
    }

    /** Techo blando: los puntos por encima de {@code cap} cuentan la mitad (redondeando hacia abajo). */
    public static int applySoftCap(int raw, int cap) {
        return raw <= cap ? raw : cap + (raw - cap) / 2;
    }

    public static boolean isHoldingReleasedSpiritualSword(Player player) {
        if (player == null) return false;
        PlayerRpgData rpgData = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (rpgData != null && rpgData.isDenseSoul()) {
            return false;
        }
        ItemStack main = player.getMainHandItem();
        if (main.getItem() instanceof SpiritualSwordItem && SpiritualSwordItem.isFirstRelease(main)) {
            return true;
        }
        ItemStack off = player.getOffhandItem();
        return off.getItem() instanceof SpiritualSwordItem && SpiritualSwordItem.isFirstRelease(off);
    }

    /** Daño físico plano por atributos; 0 con todo en 5. Ver {@link AdaptiveDamage}. */
    public double getPhysicalRelationDamageBonus(Player player) {
        return AdaptiveDamage.physicalBonus(this, player);
    }

    /** Bono de daño a distancia (flechas, ballestas, tridentes, agujas...); 0 con todo en 5. Ver {@link AdaptiveDamage}. */
    public double getRangedDamageBonus(Player player) {
        return AdaptiveDamage.rangedBonus(this, player);
    }

    /** Bono de Poder Mágico (Iron's Spells + técnicas espirituales); 0 con todo en 5. Ver {@link AdaptiveDamage}. */
    public double getMagicRelationSpellPowerBonus(Player player) {
        return AdaptiveDamage.magicBonus(this, player);
    }

    /**
     * Reducción de tiempo de lanzamiento de hechizos (ISB) aportada por la Destreza.
     */
    public double getDexterityCastTimeReduction(Player player) {
        int rawDex = (player != null) ? getMobilityDexterity(player) : 5;
        double dDelta = (rawDex * powerOutputRatio) - 5.0;
        return Math.min(0.45, Math.max(0.0, dDelta * 0.006));
    }

    /**
     * Reducción de enfriamiento de hechizos (ISB) aportada por la Destreza.
     */
    public double getDexterityCooldownReduction(Player player) {
        int rawDex = (player != null) ? getMobilityDexterity(player) : 5;
        double dDelta = (rawDex * powerOutputRatio) - 5.0;
        return Math.min(0.35, Math.max(0.0, dDelta * 0.005));
    }

    /** Daño extra de las espadas espirituales según Espíritu y Daño. Ver {@link AdaptiveDamage}. */
    public double getSpiritualSwordSpiritBonus(Player player) {
        return AdaptiveDamage.spiritualSwordBonus(this, player);
    }

    /**
     * Calculates player's RPG Critical Strike Chance percentage.
     * Standard baseline at Luck = 5 and Dexterity = 5 is 5.0%.
     */
    public double getCritChance(Player player) {
        int luck = (player != null) ? getTotalStatPoints(player, StatType.LUCK) : 5;
        int dex = (player != null) ? getMobilityDexterity(player) : 5;
        double chance = 5.0 + ((luck - 5) * 2.0) + (Math.max(0, dex - 5) * 0.5);
        if (this.hasDivineGodBlessingUnlocked() && getPatronGod() == GreekGod.ARTEMIS) {
            int tier = GreekGod.getBlessingTier(getRank());
            chance += (tier == 1 ? 8.0 : (tier == 2 ? 12.0 : 15.0));
        }
        chance += getMasteryBonus(MasteryPerk.CRIT) * 100.0;
        return Math.max(1.0, chance);
    }

    // ==========================================
    // MAESTRÍA (XP sobrante en el tope de nivel)
    // ==========================================

    public int getMasteryXp() {
        return masteryXp;
    }

    public int getMasteryPoints() {
        return masteryPoints;
    }

    public int getMasteryRank(MasteryPerk perk) {
        return masteryRanks.getOrDefault(perk, 0);
    }

    /** Bono fraccional de la ventaja (0.01 por rango: 0.15 = +15 %). */
    public double getMasteryBonus(MasteryPerk perk) {
        return getMasteryRank(perk) * 0.01;
    }

    /** Puntos ya invertidos más los pendientes de invertir. */
    private int getMasteryPointsOwned() {
        int spent = 0;
        for (int rank : masteryRanks.values()) {
            spent += rank;
        }
        return spent + masteryPoints;
    }

    /** Ya no se pueden obtener más puntos: todas las ventajas llenas (o cubiertas por puntos sin gastar). */
    public boolean isMasteryComplete() {
        return getMasteryPointsOwned() >= MasteryPerk.maxTotalPoints();
    }

    /**
     * Acumula XP de Maestría y la convierte en puntos.
     * @return puntos de Maestría obtenidos con esta XP.
     */
    public int addMasteryXp(int xp) {
        if (xp <= 0 || isMasteryComplete()) {
            return 0;
        }
        this.masteryXp += xp;
        int gained = 0;
        while (this.masteryXp >= MasteryPerk.XP_PER_POINT && !isMasteryComplete()) {
            this.masteryXp -= MasteryPerk.XP_PER_POINT;
            this.masteryPoints++;
            gained++;
        }
        if (isMasteryComplete()) {
            this.masteryXp = 0;
        }
        return gained;
    }

    /** Invierte un punto de Maestría en la ventaja indicada. */
    public boolean spendMasteryPoint(MasteryPerk perk) {
        int rank = getMasteryRank(perk);
        if (this.masteryPoints < 1 || rank >= MasteryPerk.MAX_RANK) {
            return false;
        }
        this.masteryPoints--;
        this.masteryRanks.put(perk, rank + 1);
        return true;
    }

    /** Admin: otorga puntos de Maestría directamente (respetando el máximo total). */
    public int grantMasteryPoints(int points) {
        int granted = Math.max(0, Math.min(points, MasteryPerk.maxTotalPoints() - getMasteryPointsOwned()));
        this.masteryPoints += granted;
        return granted;
    }

    // =========================================================================
    // DOMINIO (post nivel 90, infinito)
    // =========================================================================

    /** Dominio actual en % (arranca en 100). */
    public int getDominion() {
        return Math.max(DOMINION_BASE, dominion);
    }

    public void setDominion(int value) {
        this.dominion = Math.max(DOMINION_BASE, value);
    }

    public long getDominionXp() {
        return Math.max(0L, dominionXp);
    }

    /** XP necesaria por punto de Dominio: lo que costaría subir del nivel 90 al 91. */
    public int getXpPerDominionPoint() {
        return getXpForNextLevel(MAX_RPG_LEVEL);
    }

    /** Bono multiplicativo de Dominio (0.01 por punto sobre 100). */
    public double getDominionBonus() {
        return (getDominion() - DOMINION_BASE) * 0.01;
    }

    public boolean isDominionUnlocked() {
        return getRpgLevel() >= MAX_RPG_LEVEL;
    }

    /** Suma XP de Dominio y devuelve cuántos puntos se ganaron. */
    public int addDominionXp(long xp) {
        if (xp <= 0) return 0;
        this.dominionXp += xp;
        int per = Math.max(1, getXpPerDominionPoint());
        int gained = 0;
        while (this.dominionXp >= per) {
            this.dominionXp -= per;
            this.dominion = getDominion() + 1;
            gained++;
        }
        return gained;
    }

    private void notifyDominionGain(ServerPlayer player, int xp, int gained) {
        player.displayClientMessage(Component.translatable("tenseicraft.dominion.xp_gain",
                xp, this.dominionXp, getXpPerDominionPoint()), true);
        if (gained > 0) {
            player.sendSystemMessage(Component.translatable("tenseicraft.dominion.point_gained", getDominion())
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.9f, 0.7f);
            ModAttributesHandler.updatePlayerAttributes(player);
        }
    }

    private void notifyMasteryGain(ServerPlayer player, int xp, int pointsGained) {
        if (isMasteryComplete() && pointsGained == 0) {
            return;
        }
        player.displayClientMessage(Component.translatable("tenseicraft.mastery.xp_gain",
                xp, this.masteryXp, MasteryPerk.XP_PER_POINT), true);
        if (pointsGained > 0) {
            player.sendSystemMessage(Component.translatable("tenseicraft.mastery.point_gained", pointsGained, this.masteryPoints)
                    .withStyle(ChatFormatting.GOLD));
            player.sendSystemMessage(buildMasteryChoiceLine());
            player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8f, 1.6f);
        }
    }

    /** Línea de chat con un botón clicable por cada ventaja que aún puede subir. */
    public Component buildMasteryChoiceLine() {
        MutableComponent line = Component.translatable("tenseicraft.mastery.choose_prefix");
        for (MasteryPerk perk : MasteryPerk.values()) {
            int rank = getMasteryRank(perk);
            MutableComponent button = Component.literal(" [")
                    .append(perk.getDisplayName())
                    .append(" " + rank + "/" + MasteryPerk.MAX_RANK + "]");
            if (rank < MasteryPerk.MAX_RANK) {
                button = button.withStyle(style -> style
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/tenseicraft mastery " + perk.getId()))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, perk.getDescription())));
            } else {
                button = button.withStyle(ChatFormatting.DARK_GRAY);
            }
            line.append(button);
        }
        return line;
    }

    /**
     * Calculates RPG Critical Strike Damage Multiplier.
     * Standard Crit (<= 100% chance): 1.5x (150% damage)
     * Super-Crit (> 100% chance): 1.5x + ((critChance - 100.0) * 0.015)
     */
    public double getCritDamageMultiplier(double critChance) {
        if (critChance <= 100.0) {
            return 1.5;
        }
        return 1.5 + ((critChance - 100.0) * 0.015);
    }

    /**
     * Performs Divine Ascension in the Astral Plane:
     * 1. Preserves all innate and allocated stats (never resets player progress).
     * 2. Grants +2 bonus attribute points as a divine gift.
     * 3. Increases Adventurer Rank and unlocks the next level milestone cap.
     */
    public boolean performAscension() {
        AdventurerRank currentRank = getRank();
        if (currentRank.isMaxRank()) {
            return false;
        }

        this.bonusPendingPoints += 2;
        setRank(currentRank.getNextRank());
        return true;
    }

    public void resetProgress() {
        this.unlockedSkills.clear();
        this.skillTree.reset();
        this.lastNotifiedMilestone = 0;
        this.rankIndex = 0;
        this.guildExamClearedRank = 0;
        this.isGuildRegistered = false;
        this.hasReceivedAdventurerCard = false;
        this.currentLifeFortitude = 0;
        this.currentLifeDexterity = 0;
        this.currentLifeSpirit = 0;
        this.currentLifeLuck = 0;
        this.currentLifeDamage = 0;
        this.permanentFortitude = 5;
        this.permanentDexterity = 5;
        this.permanentSpirit = 5;
        this.permanentLuck = 5;
        this.permanentDamage = 5;
        this.freeStatReset = false;
        this.birthStatsRolled = false;
        this.divineBlessingUnlocked = false;
        this.patronGodId = "";
        this.divineAffinity = 0;
        this.divineTrialStage = 0;
        this.divinePrayerDay = -1L;
        this.divineOffering = new net.minecraft.nbt.CompoundTag();
        this.guildFactionStanding = 0;
        this.reaperFactionStanding = 0;
        this.courtFactionStanding = 0;
        this.rpgLevel = 1;
        this.rpgXp = 0;
        this.masteryXp = 0;
        this.masteryPoints = 0;
        this.masteryRanks.clear();
        this.channelMagicUses = 0;
        this.spiritSurgeUntilTick = 0;
        this.spiritSurgeBonus = 0;
        this.bonusPendingPoints = 0;
        this.currentMana = -1.0f;
        this.hasKilledFirstMonster = false;
        this.warTrialCompleted = false;
        this.soulDensityRolled = false;
        this.soulDensityId = SoulDensity.MINOR.getId();
        this.soulDensityStatCap = 42;
        this.primordialDestiny = false;
        this.swordRejectionTriggered = false;
        this.aliceSentToRedfox = false;
        this.primordialFuryTabUnlocked = false;
        this.primordialFuryTrained = false;
        this.primordialFuryCharge = 0.0f;
        this.primordialFuryActive = false;
        this.superFormUnlocked = false;
        this.superFormActive = false;
        this.superEnergy = 0.0f;
    }

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("JumpCount", jumpCount);
        tag.putLong("LastDashTick", lastDashTick);
        tag.putLong("PrevDashTick", prevDashTick);
        tag.putInt("LastNotifiedMilestone", lastNotifiedMilestone);
        tag.putInt("RankIndex", rankIndex);
        tag.putBoolean("IsGuildRegistered", isGuildRegistered);
        tag.putBoolean("HasReceivedAdventurerCard", hasReceivedAdventurerCard);
        tag.putInt("CurrentLifeFortitude", currentLifeFortitude);
        tag.putInt("CurrentLifeDexterity", currentLifeDexterity);
        tag.putInt("CurrentLifeSpirit", currentLifeSpirit);
        tag.putInt("CurrentLifeLuck", currentLifeLuck);
        tag.putInt("CurrentLifeDamage", currentLifeDamage);
        tag.putInt("PermFortitude", permanentFortitude);
        tag.putInt("PermDexterity", permanentDexterity);
        tag.putInt("PermSpirit", permanentSpirit);
        tag.putInt("PermLuck", permanentLuck);
        tag.putInt("PermDamage", permanentDamage);
        tag.putBoolean("FreeStatReset", freeStatReset);
        tag.putBoolean("BirthStatsRolled", birthStatsRolled);
        tag.putBoolean("DivineBlessingUnlocked", divineBlessingUnlocked);
        tag.putString("PatronGodId", getPatronGodId());
        tag.putInt("DivineAffinity", getDivineAffinity());
        tag.putInt("DivineTrialStage", this.divineTrialStage);
        tag.putLong("DivinePrayerDay", this.divinePrayerDay);
        tag.put("DivineOffering", this.divineOffering == null ? new net.minecraft.nbt.CompoundTag() : this.divineOffering.copy());
        tag.putInt("GuildFactionStanding", getFactionStanding(FactionType.ADVENTURERS_GUILD));
        tag.putInt("ReaperFactionStanding", getFactionStanding(FactionType.SPIRITUAL_REAPERS));
        tag.putInt("CourtFactionStanding", getFactionStanding(FactionType.COURT_MAGES));
        tag.putBoolean("HasSpawnedAtCapital", hasSpawnedAtCapital);
        tag.putBoolean("HasMetWorldTraveler", hasMetWorldTraveler);
        tag.putInt("RpgLevel", rpgLevel);
        tag.putInt("RpgXp", rpgXp);
        tag.putInt("MasteryXp", masteryXp);
        tag.putLong("DominionXp", dominionXp);
        tag.putInt("Dominion", getDominion());
        tag.putInt("MasteryPoints", masteryPoints);
        CompoundTag masteryTag = new CompoundTag();
        masteryRanks.forEach((perk, rank) -> masteryTag.putInt(perk.getId(), rank));
        tag.put("MasteryRanks", masteryTag);
        tag.putInt("ChannelMagicUses", channelMagicUses);
        tag.putLong("AuraVisibleUntilTick", auraVisibleUntilTick);
        tag.putLong("AuraSenseUntilTick", auraSenseUntilTick);
        tag.putLong("OppressiveAuraUntilTick", oppressiveAuraUntilTick);
        tag.putLong("SpiritualResonanceUntilTick", spiritualResonanceUntilTick);
        tag.putLong("SpiritualResonanceCinematicUntilTick", spiritualResonanceCinematicUntilTick);
        tag.putLong("PrimordialCinematicUntilTick", primordialCinematicUntilTick);
        tag.putString("ChosenGuardian", getChosenGuardian());
        if (summonedGuardianUuid != null) {
            tag.putUUID("SummonedGuardianUuid", summonedGuardianUuid);
        }
        tag.putInt("GuardianVitalEnergy", this.guardianVitalEnergy);
        tag.putFloat("CurrentMana", currentMana);
        tag.putFloat("PowerOutputRatio", powerOutputRatio);
        tag.putFloat("MoveSpeedRatio", moveSpeedRatio);
        tag.putFloat("AttackSpeedRatio", attackSpeedRatio);
        tag.putFloat("JumpHeightRatio", jumpHeightRatio);
        tag.putInt("ReputationScore", reputationScore);
        tag.putLong("Bounty", bounty);
        tag.putLong("LastLeoHuntTick", lastLeoHuntTick);
        tag.putLong("TencsBalance", tencsBalance);
        tag.putLong("LastPatrolTick", lastPatrolTick);
        tag.putInt("BonusPendingPoints", bonusPendingPoints);
        tag.putBoolean("HasKilledFirstMonster", hasKilledFirstMonster);
        tag.putBoolean("WarTrialCompleted", warTrialCompleted);
        tag.putBoolean("AliceCombatTrialCompleted", aliceCombatTrialCompleted);
        tag.putBoolean("RedfoxCombatTrialCompleted", redfoxCombatTrialCompleted);
        tag.putBoolean("ReaperEmblemUnlocked", reaperEmblemUnlocked);
        tag.putBoolean("MiraiRecruited", miraiRecruited);
        tag.putBoolean("MiraiSubLieutenant", miraiSubLieutenant);
        tag.putBoolean("CourtMantleAwarded", courtMantleAwarded);
        tag.putInt("VoidInvasionsCleared", voidInvasionsCleared);
        tag.putInt("PendingInvasionReports", pendingInvasionReports);
        tag.putInt("PendingInvasionLevelSum", pendingInvasionLevelSum);
        tag.putBoolean("AliceQuestActive", aliceQuestActive);
        tag.putInt("AliceDMonstersKilled", aliceDMonstersKilled);
        tag.putBoolean("AliceQuestCompleted", aliceQuestCompleted);
        tag.putBoolean("ReceivedSpiritualSword", receivedSpiritualSword);
        tag.putBoolean("ReaperOfficial", reaperOfficial);
        tag.putBoolean("SwordNameSpoken", swordNameSpoken);
        tag.putBoolean("FirstReleaseUnlocked", firstReleaseUnlocked);
        tag.putBoolean("SoulBladeRolled", soulBladeRolled);
        tag.putString("SoulBladeStyle", soulBladeStyle);
        tag.putString("SoulBladeElement", soulBladeElement);
        tag.putString("SoulBladeRelease", soulBladeRelease);
        tag.putString("SoulBladeResonance", soulBladeResonance);
        tag.putInt("SoulBladeVariant", soulBladeVariant);
        tag.putInt("BanditsKilledToday", banditsKilledToday);
        tag.putInt("BanditsKilledYesterday", banditsKilledYesterday);
        tag.putLong("LastAmbushCheckDay", lastAmbushCheckDay);
        tag.putBoolean("PendingAmbushToday", pendingAmbushToday);
        tag.putBoolean("CelestialMantleActive", this.celestialMantleActive);
        tag.putLong("CelestialMantleUntilTick", this.celestialMantleUntilTick);
        tag.putInt("MeguReforgeCount", this.meguReforgeCount);
        tag.putBoolean("MeguAnvilUnlocked", this.meguAnvilUnlocked);
        tag.putBoolean("SoulDensityRolled", this.soulDensityRolled);
        tag.putString("SoulDensityId", getSoulDensity().getId());
        tag.putInt("SoulDensityStatCap", getSoulDensityStatCap());
        tag.putBoolean("PrimordialDestiny", isDenseSoul());
        tag.putBoolean("SwordRejectionTriggered", this.swordRejectionTriggered);
        tag.putBoolean("AliceSentToRedfox", this.aliceSentToRedfox);
        tag.putBoolean("PrimordialFuryTabUnlocked", this.primordialFuryTabUnlocked);
        tag.putBoolean("PrimordialFuryTrained", this.primordialFuryTrained);
        tag.putFloat("PrimordialFuryCharge", this.primordialFuryCharge);
        tag.putBoolean("PrimordialFuryActive", this.primordialFuryActive);
        tag.putBoolean("SuperFormUnlocked", this.superFormUnlocked);
        tag.putBoolean("SuperFormActive", this.superFormActive);
        tag.putFloat("SuperEnergy", this.superEnergy);
        tag.putBoolean("HasCourtGrimoire", this.hasCourtGrimoire);
        tag.putString("SpecialGrimoirePath", this.specialGrimoirePath);
        tag.putBoolean("GrimoireSummoned", this.grimoireSummoned);
        tag.putBoolean("GrimoireRankCSpellClaimed", this.grimoireRankCSpellClaimed);
        tag.putInt("GuildExamClearedRank", this.guildExamClearedRank);
        tag.putInt("GrimoireAffinity", this.grimoireAffinity);
        tag.putBoolean("GrimoireAffinityMigrated", this.grimoireAffinityMigrated);
        tag.putInt("GrimoireAffinityAnnouncedTier", this.grimoireAffinityAnnouncedTier);
        tag.putString("CourtMagePath", this.courtPath.getId());
        tag.putString("ActiveAntiMagicBlade", this.activeAntiMagicBlade);
        tag.putLong("AntiMagicBlackFormUntil", this.antiMagicBlackFormUntilTick);
        tag.putBoolean("ManaZoneUnlocked", this.manaZoneUnlocked);
        tag.putBoolean("CultistBossDefeated", this.cultistBossDefeated);
        tag.putLong("ManaZoneUntilTick", this.manaZoneUntilTick);
        tag.putFloat("ManaZoneRadius", this.manaZoneRadius);

        ListTag disabledSpellsList = new ListTag();
        for (String disabledId : this.disabledWheelSpells) {
            disabledSpellsList.add(StringTag.valueOf(disabledId));
        }
        tag.put("DisabledWheelSpells", disabledSpellsList);

        ListTag extraElementList = new ListTag();
        for (ExtraElement extra : this.extraElements) {
            extraElementList.add(StringTag.valueOf(extra.getId()));
        }
        tag.put("ExtraElements", extraElementList);

        ListTag grimoireList = new ListTag();
        for (Map.Entry<String, Integer> entry : unlockedGrimoireSpells.entrySet()) {
            CompoundTag gTag = new CompoundTag();
            gTag.putString("Id", entry.getKey());
            gTag.putInt("Level", entry.getValue());
            grimoireList.add(gTag);
        }
        tag.put("UnlockedGrimoireSpells", grimoireList);

        ListTag upgradeProgList = new ListTag();
        for (Map.Entry<String, Integer> entry : spellUpgradeProgress.entrySet()) {
            if (entry.getValue() != null && entry.getValue() > 0) {
                CompoundTag uTag = new CompoundTag();
                uTag.putString("Id", entry.getKey());
                uTag.putInt("Progress", entry.getValue());
                upgradeProgList.add(uTag);
            }
        }
        tag.put("SpellUpgradeProgress", upgradeProgList);

        ListTag skillList = new ListTag();
        for (String skill : unlockedSkills) {
            CompoundTag sTag = new CompoundTag();
            sTag.putString("Id", skill);
            skillList.add(sTag);
        }
        tag.put("Skills", skillList);

        ListTag bossList = new ListTag();
        for (String bossId : defeatedBossIds) {
            bossList.add(StringTag.valueOf(bossId));
        }
        tag.put("DefeatedBossIds", bossList);

        ListTag cooldownList = new ListTag();
        for (Map.Entry<String, Long> entry : skillCooldownUntilTick.entrySet()) {
            CompoundTag cTag = new CompoundTag();
            cTag.putString("Id", entry.getKey());
            cTag.putLong("UntilTick", entry.getValue());
            cTag.putInt("TotalTicks", skillCooldownTotalTicks.getOrDefault(entry.getKey(), 100));
            cooldownList.add(cTag);
        }
        tag.put("SkillCooldowns", cooldownList);
        tag.putString("CurrentLocationName", getCurrentLocationName());
        tag.put("SkillTree", skillTree.save());

        return tag;
    }

    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag tag) {
        unlockedSkills.clear();
        skillCooldownUntilTick.clear();
        skillCooldownTotalTicks.clear();

        if (tag.contains("JumpCount", Tag.TAG_INT)) {
            this.jumpCount = tag.getInt("JumpCount");
        }
        if (tag.contains("PrevDashTick", Tag.TAG_LONG)) {
            this.prevDashTick = tag.getLong("PrevDashTick");
        }
        this.skillTree.load(tag.getCompound("SkillTree"));
        if (tag.contains("LastDashTick", Tag.TAG_LONG)) {
            this.lastDashTick = tag.getLong("LastDashTick");
        }

        if (tag.contains("LastNotifiedMilestone", Tag.TAG_INT)) {
            this.lastNotifiedMilestone = tag.getInt("LastNotifiedMilestone");
        }
        if (tag.contains("RankIndex", Tag.TAG_INT)) {
            this.rankIndex = tag.getInt("RankIndex");
        }
        if (tag.contains("IsGuildRegistered", Tag.TAG_BYTE)) {
            this.isGuildRegistered = tag.getBoolean("IsGuildRegistered");
        }
        if (tag.contains("HasReceivedAdventurerCard", Tag.TAG_BYTE)) {
            this.hasReceivedAdventurerCard = tag.getBoolean("HasReceivedAdventurerCard");
        }
        if (tag.contains("ChannelMagicUses", Tag.TAG_INT)) {
            this.channelMagicUses = tag.getInt("ChannelMagicUses");
        }
        if (tag.contains("AuraVisibleUntilTick", Tag.TAG_LONG)) {
            this.auraVisibleUntilTick = tag.getLong("AuraVisibleUntilTick");
        }
        if (tag.contains("AuraSenseUntilTick", Tag.TAG_LONG)) {
            this.auraSenseUntilTick = tag.getLong("AuraSenseUntilTick");
        }
        if (tag.contains("OppressiveAuraUntilTick", Tag.TAG_LONG)) {
            this.oppressiveAuraUntilTick = tag.getLong("OppressiveAuraUntilTick");
        }
        if (tag.contains("SpiritualResonanceUntilTick", Tag.TAG_LONG)) {
            this.spiritualResonanceUntilTick = tag.getLong("SpiritualResonanceUntilTick");
        }
        if (tag.contains("SpiritualResonanceCinematicUntilTick", Tag.TAG_LONG)) {
            this.spiritualResonanceCinematicUntilTick = tag.getLong("SpiritualResonanceCinematicUntilTick");
        }
        if (tag.contains("PrimordialCinematicUntilTick", Tag.TAG_LONG)) {
            this.primordialCinematicUntilTick = tag.getLong("PrimordialCinematicUntilTick");
        }
        if (tag.contains("ChosenGuardian", Tag.TAG_STRING)) {
            this.chosenGuardian = tag.getString("ChosenGuardian");
        }
        if (tag.contains("SummonedGuardianUuid")) {
            this.summonedGuardianUuid = tag.getUUID("SummonedGuardianUuid");
        }
        if (tag.contains("GuardianVitalEnergy")) {
            this.guardianVitalEnergy = Math.max(0, tag.getInt("GuardianVitalEnergy"));
        }
        if (tag.contains("CurrentMana", Tag.TAG_FLOAT)) {
            this.currentMana = tag.getFloat("CurrentMana");
        }
        if (tag.contains("PowerOutputRatio", Tag.TAG_FLOAT)) {
            this.powerOutputRatio = tag.getFloat("PowerOutputRatio");
        }
        if (tag.contains("MoveSpeedRatio", Tag.TAG_FLOAT)) {
            this.moveSpeedRatio = tag.getFloat("MoveSpeedRatio");
        }
        if (tag.contains("AttackSpeedRatio", Tag.TAG_FLOAT)) {
            this.attackSpeedRatio = tag.getFloat("AttackSpeedRatio");
        }
        if (tag.contains("JumpHeightRatio", Tag.TAG_FLOAT)) {
            this.jumpHeightRatio = tag.getFloat("JumpHeightRatio");
        }
        if (tag.contains("ReputationScore", Tag.TAG_INT)) {
            this.reputationScore = tag.getInt("ReputationScore");
        }
        if (tag.contains("Bounty", Tag.TAG_LONG)) {
            this.bounty = Math.max(0L, tag.getLong("Bounty"));
        }
        if (tag.contains("LastLeoHuntTick", Tag.TAG_LONG)) {
            this.lastLeoHuntTick = Math.max(0L, tag.getLong("LastLeoHuntTick"));
        }
        if (tag.contains("TencsBalance", Tag.TAG_LONG)) {
            this.tencsBalance = tag.getLong("TencsBalance");
        }
        if (tag.contains("LastPatrolTick", Tag.TAG_LONG)) {
            this.lastPatrolTick = Math.max(0L, tag.getLong("LastPatrolTick"));
        }
        if (tag.contains("BonusPendingPoints", Tag.TAG_INT)) {
            this.bonusPendingPoints = tag.getInt("BonusPendingPoints");
        }
        if (tag.contains("HasKilledFirstMonster", Tag.TAG_BYTE)) {
            this.hasKilledFirstMonster = tag.getBoolean("HasKilledFirstMonster");
        }
        if (tag.contains("WarTrialCompleted", Tag.TAG_BYTE)) {
            this.warTrialCompleted = tag.getBoolean("WarTrialCompleted");
        }
        if (tag.contains("AliceCombatTrialCompleted", Tag.TAG_BYTE)) {
            this.aliceCombatTrialCompleted = tag.getBoolean("AliceCombatTrialCompleted");
        }
        if (tag.contains("RedfoxCombatTrialCompleted", Tag.TAG_BYTE)) {
            this.redfoxCombatTrialCompleted = tag.getBoolean("RedfoxCombatTrialCompleted");
        }
        if (tag.contains("ReaperEmblemUnlocked", Tag.TAG_BYTE)) {
            this.reaperEmblemUnlocked = tag.getBoolean("ReaperEmblemUnlocked");
        }
        if (tag.contains("MiraiRecruited", Tag.TAG_BYTE)) {
            this.miraiRecruited = tag.getBoolean("MiraiRecruited");
        }
        if (tag.contains("MiraiSubLieutenant", Tag.TAG_BYTE)) {
            this.miraiSubLieutenant = tag.getBoolean("MiraiSubLieutenant");
        }
        if (tag.contains("CourtMantleAwarded", Tag.TAG_BYTE)) {
            this.courtMantleAwarded = tag.getBoolean("CourtMantleAwarded");
        }
        if (tag.contains("VoidInvasionsCleared", Tag.TAG_INT)) {
            this.voidInvasionsCleared = tag.getInt("VoidInvasionsCleared");
        }
        if (tag.contains("PendingInvasionReports", Tag.TAG_INT)) {
            this.pendingInvasionReports = tag.getInt("PendingInvasionReports");
        }
        if (tag.contains("PendingInvasionLevelSum", Tag.TAG_INT)) {
            this.pendingInvasionLevelSum = tag.getInt("PendingInvasionLevelSum");
        }
        if (tag.contains("AliceQuestActive", Tag.TAG_BYTE)) {
            this.aliceQuestActive = tag.getBoolean("AliceQuestActive");
        }
        if (tag.contains("AliceDMonstersKilled", Tag.TAG_INT)) {
            this.aliceDMonstersKilled = tag.getInt("AliceDMonstersKilled");
        }
        if (tag.contains("AliceQuestCompleted", Tag.TAG_BYTE)) {
            this.aliceQuestCompleted = tag.getBoolean("AliceQuestCompleted");
        }
        if (tag.contains("ReceivedSpiritualSword", Tag.TAG_BYTE)) {
            this.receivedSpiritualSword = tag.getBoolean("ReceivedSpiritualSword");
        }
        // Partidas anteriores: la espada solo se recibía tras vencer a Redfox, así que su dueño ya es oficial
        this.reaperOfficial = tag.contains("ReaperOfficial", Tag.TAG_BYTE)
                ? tag.getBoolean("ReaperOfficial") : this.receivedSpiritualSword;
        this.swordNameSpoken = tag.contains("SwordNameSpoken", Tag.TAG_BYTE)
                ? tag.getBoolean("SwordNameSpoken") : this.reaperOfficial;
        if (tag.contains("FirstReleaseUnlocked", Tag.TAG_BYTE)) {
            this.firstReleaseUnlocked = tag.getBoolean("FirstReleaseUnlocked");
        }
        if (tag.contains("SoulBladeRolled", Tag.TAG_BYTE)) {
            this.soulBladeRolled = tag.getBoolean("SoulBladeRolled");
        }
        if (tag.contains("SoulBladeStyle", Tag.TAG_STRING)) {
            this.soulBladeStyle = tag.getString("SoulBladeStyle");
        }
        if (tag.contains("SoulBladeElement", Tag.TAG_STRING)) {
            this.soulBladeElement = tag.getString("SoulBladeElement");
        }
        if (tag.contains("SoulBladeRelease", Tag.TAG_STRING)) {
            this.soulBladeRelease = tag.getString("SoulBladeRelease");
        }
        if (tag.contains("SoulBladeResonance", Tag.TAG_STRING)) {
            this.soulBladeResonance = tag.getString("SoulBladeResonance");
        }
        if (tag.contains("SoulBladeVariant", Tag.TAG_INT)) {
            this.soulBladeVariant = tag.getInt("SoulBladeVariant");
        }
        if (tag.contains("BanditsKilledToday", Tag.TAG_INT)) {
            this.banditsKilledToday = tag.getInt("BanditsKilledToday");
        }
        if (tag.contains("BanditsKilledYesterday", Tag.TAG_INT)) {
            this.banditsKilledYesterday = tag.getInt("BanditsKilledYesterday");
        }
        if (tag.contains("LastAmbushCheckDay", Tag.TAG_LONG)) {
            this.lastAmbushCheckDay = tag.getLong("LastAmbushCheckDay");
        }
        if (tag.contains("PendingAmbushToday", Tag.TAG_BYTE)) {
            this.pendingAmbushToday = tag.getBoolean("PendingAmbushToday");
        }
        if (tag.contains("CelestialMantleActive", Tag.TAG_BYTE)) {
            this.celestialMantleActive = tag.getBoolean("CelestialMantleActive");
        } else if (tag.contains("DivineSmokeActive", Tag.TAG_BYTE)) {
            this.celestialMantleActive = tag.getBoolean("DivineSmokeActive");
        }
        if (tag.contains("CelestialMantleUntilTick", Tag.TAG_LONG)) {
            this.celestialMantleUntilTick = tag.getLong("CelestialMantleUntilTick");
        } else if (tag.contains("DivineSmokeUntilTick", Tag.TAG_LONG)) {
            this.celestialMantleUntilTick = tag.getLong("DivineSmokeUntilTick");
        }
        if (tag.contains("MeguReforgeCount", Tag.TAG_INT)) {
            this.meguReforgeCount = Math.max(0, tag.getInt("MeguReforgeCount"));
        }
        if (tag.contains("MeguAnvilUnlocked", Tag.TAG_BYTE)) {
            this.meguAnvilUnlocked = tag.getBoolean("MeguAnvilUnlocked");
        }
        if (tag.contains("SoulDensityRolled", Tag.TAG_BYTE)) {
            this.soulDensityRolled = tag.getBoolean("SoulDensityRolled");
        }
        if (tag.contains("SoulDensityId", Tag.TAG_STRING)) {
            SoulDensity parsed = SoulDensity.fromId(tag.getString("SoulDensityId"));
            this.soulDensityId = (parsed != null) ? parsed.getId() : SoulDensity.MINOR.getId();
        }
        if (tag.contains("SoulDensityStatCap", Tag.TAG_INT)) {
            this.soulDensityStatCap = tag.getInt("SoulDensityStatCap");
        }
        this.primordialDestiny = getSoulDensity().isDenseSoul();
        if (tag.contains("SwordRejectionTriggered", Tag.TAG_BYTE)) {
            this.swordRejectionTriggered = tag.getBoolean("SwordRejectionTriggered");
        }
        if (tag.contains("AliceSentToRedfox", Tag.TAG_BYTE)) {
            this.aliceSentToRedfox = tag.getBoolean("AliceSentToRedfox");
        }
        if (tag.contains("PrimordialFuryTabUnlocked", Tag.TAG_BYTE)) {
            this.primordialFuryTabUnlocked = tag.getBoolean("PrimordialFuryTabUnlocked");
        }
        if (tag.contains("PrimordialFuryTrained", Tag.TAG_BYTE)) {
            this.primordialFuryTrained = tag.getBoolean("PrimordialFuryTrained");
        }
        if (tag.contains("PrimordialFuryCharge", Tag.TAG_FLOAT)) {
            this.primordialFuryCharge = Math.max(0.0f, Math.min(100.0f, tag.getFloat("PrimordialFuryCharge")));
        }
        if (tag.contains("PrimordialFuryActive", Tag.TAG_BYTE)) {
            this.primordialFuryActive = tag.getBoolean("PrimordialFuryActive");
        }
        if (tag.contains("CurrentLifeFortitude", Tag.TAG_INT)) {
            this.currentLifeFortitude = tag.getInt("CurrentLifeFortitude");
            this.currentLifeDexterity = tag.getInt("CurrentLifeDexterity");
            this.currentLifeSpirit = tag.getInt("CurrentLifeSpirit");
            if (tag.contains("CurrentLifeLuck", Tag.TAG_INT)) {
                this.currentLifeLuck = tag.getInt("CurrentLifeLuck");
            }
        }
        if (tag.contains("PermFortitude", Tag.TAG_INT)) {
            this.permanentFortitude = tag.getInt("PermFortitude");
        }
        if (tag.contains("PermDexterity", Tag.TAG_INT)) {
            this.permanentDexterity = tag.getInt("PermDexterity");
        }
        if (tag.contains("PermSpirit", Tag.TAG_INT)) {
            this.permanentSpirit = tag.getInt("PermSpirit");
        }
        if (tag.contains("PermLuck", Tag.TAG_INT)) {
            this.permanentLuck = tag.getInt("PermLuck");
        }
        this.currentLifeDamage = Math.max(0, tag.getInt("CurrentLifeDamage"));
        if (tag.contains("PermDamage", Tag.TAG_INT)) {
            this.permanentDamage = tag.getInt("PermDamage");
            this.freeStatReset = tag.getBoolean("FreeStatReset");
        } else {
            // Partida anterior al stat de Daño: empieza en el valor base y puede recolocar sus puntos una vez
            this.permanentDamage = 5;
            this.freeStatReset = getAllocatedPointsCount() > 0;
        }
        if (tag.contains("BirthStatsRolled", Tag.TAG_BYTE)) {
            this.birthStatsRolled = tag.getBoolean("BirthStatsRolled");
        }
        if (tag.contains("DivineBlessingUnlocked", Tag.TAG_BYTE)) {
            this.divineBlessingUnlocked = tag.getBoolean("DivineBlessingUnlocked");
        }
        if (tag.contains("PatronGodId", Tag.TAG_STRING)) {
            this.patronGodId = tag.getString("PatronGodId");
        }
        if (tag.contains("DivineAffinity", Tag.TAG_INT)) {
            this.divineAffinity = Math.max(0, Math.min(MAX_DIVINE_AFFINITY, tag.getInt("DivineAffinity")));
        } else {
            this.divineAffinity = 0;
        }
        this.divineTrialStage = tag.contains("DivineTrialStage", Tag.TAG_INT) ? Math.max(0, Math.min(2, tag.getInt("DivineTrialStage"))) : 0;
        this.divinePrayerDay = tag.contains("DivinePrayerDay", Tag.TAG_LONG) ? tag.getLong("DivinePrayerDay") : -1L;
        this.divineOffering = tag.contains("DivineOffering", Tag.TAG_COMPOUND) ? tag.getCompound("DivineOffering").copy() : new net.minecraft.nbt.CompoundTag();
        this.guildFactionStanding = tag.contains("GuildFactionStanding", Tag.TAG_INT)
                ? Math.max(0, Math.min(MAX_FACTION_STANDING, tag.getInt("GuildFactionStanding"))) : 0;
        this.reaperFactionStanding = tag.contains("ReaperFactionStanding", Tag.TAG_INT)
                ? Math.max(0, Math.min(MAX_FACTION_STANDING, tag.getInt("ReaperFactionStanding"))) : 0;
        this.courtFactionStanding = tag.contains("CourtFactionStanding", Tag.TAG_INT)
                ? Math.max(0, Math.min(MAX_FACTION_STANDING, tag.getInt("CourtFactionStanding"))) : 0;
        this.hasSpawnedAtCapital = tag.getBoolean("HasSpawnedAtCapital");
        this.hasMetWorldTraveler = tag.getBoolean("HasMetWorldTraveler");
        if (tag.contains("RpgLevel", Tag.TAG_INT)) {
            this.rpgLevel = Math.max(1, tag.getInt("RpgLevel"));
        }
        this.masteryXp = Math.max(0, tag.getInt("MasteryXp"));
        this.dominionXp = Math.max(0L, tag.getLong("DominionXp"));
        this.dominion = tag.contains("Dominion") ? Math.max(DOMINION_BASE, tag.getInt("Dominion")) : DOMINION_BASE;
        this.masteryPoints = Math.max(0, tag.getInt("MasteryPoints"));
        this.masteryRanks.clear();
        CompoundTag masteryTag = tag.getCompound("MasteryRanks");
        for (MasteryPerk perk : MasteryPerk.values()) {
            int rank = Math.min(MasteryPerk.MAX_RANK, Math.max(0, masteryTag.getInt(perk.getId())));
            if (rank > 0) {
                this.masteryRanks.put(perk, rank);
            }
        }
        if (tag.contains("RpgXp", Tag.TAG_INT)) {
            this.rpgXp = Math.max(0, tag.getInt("RpgXp"));
        }

        // Migración de partidas antiguas: el viejo sistema de "hitos" asignaba 3 puntos por hito elegido.
        // Solo aplica a guardados previos a los puntos de vida (sin "CurrentLifeFortitude"). Ya no se vuelve a escribir.
        if (tag.contains("Milestones", Tag.TAG_LIST) && !tag.contains("CurrentLifeFortitude")) {
            ListTag list = tag.getList("Milestones", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag entryTag = list.getCompound(i);
                StatType statType = StatType.fromString(entryTag.getString("Stat"));
                if (statType != null && entryTag.getInt("Milestone") > 0) {
                    setLifePoints(statType, getLifePoints(statType) + LEGACY_POINTS_PER_MILESTONE);
                }
            }
        }

        if (tag.contains("Skills", Tag.TAG_LIST)) {
            ListTag skillList = tag.getList("Skills", Tag.TAG_COMPOUND);
            for (int i = 0; i < skillList.size(); i++) {
                CompoundTag sTag = skillList.getCompound(i);
                String id = sTag.getString("Id");
                if (!id.isEmpty()) {
                    unlockedSkills.add(id);
                }
            }
        }

        defeatedBossIds.clear();
        ListTag bossList = tag.getList("DefeatedBossIds", Tag.TAG_STRING);
        for (int i = 0; i < bossList.size(); i++) {
            String bossId = bossList.getString(i);
            if (!bossId.isEmpty()) {
                defeatedBossIds.add(bossId);
            }
        }

        if (tag.contains("SkillCooldowns", Tag.TAG_LIST)) {
            ListTag cdList = tag.getList("SkillCooldowns", Tag.TAG_COMPOUND);
            for (int i = 0; i < cdList.size(); i++) {
                CompoundTag cTag = cdList.getCompound(i);
                String id = cTag.getString("Id");
                if (!id.isEmpty()) {
                    skillCooldownUntilTick.put(id, cTag.getLong("UntilTick"));
                    skillCooldownTotalTicks.put(id, Math.max(1, cTag.getInt("TotalTicks")));
                }
            }
        }

        if (tag.contains("CurrentLocationName", Tag.TAG_STRING)) {
            this.currentLocationName = tag.getString("CurrentLocationName");
        }
        if (tag.contains("HasCourtGrimoire", Tag.TAG_BYTE)) {
            this.hasCourtGrimoire = tag.getBoolean("HasCourtGrimoire");
        }
        this.specialGrimoirePath = tag.getString("SpecialGrimoirePath");
        if (tag.contains("GrimoireSummoned", Tag.TAG_BYTE)) {
            this.grimoireSummoned = tag.getBoolean("GrimoireSummoned");
        }
        if (tag.contains("GrimoireRankCSpellClaimed", Tag.TAG_BYTE)) {
            this.grimoireRankCSpellClaimed = tag.getBoolean("GrimoireRankCSpellClaimed");
        }
        this.guildExamClearedRank = tag.contains("GuildExamClearedRank", Tag.TAG_INT)
                ? tag.getInt("GuildExamClearedRank") : 0;
        if (tag.contains("ManaZoneUnlocked", Tag.TAG_BYTE)) {
            this.manaZoneUnlocked = tag.getBoolean("ManaZoneUnlocked");
        }
        if (tag.contains("GrimoireAffinity", Tag.TAG_INT)) {
            int rawAffinity = tag.getInt("GrimoireAffinity");
            // Migración 1.0.7: la afinidad por encima de 1000 (antes llegaba a 2000) se devuelve en puntos de habilidad
            if (rawAffinity > ANTIMAGIC_AFFINITY_MAX && this.skillTree.addUnlockedFlag("antimagic_affinity_refund")) {
                int refund = Math.min(10, (rawAffinity - ANTIMAGIC_AFFINITY_MAX) / 100);
                this.skillTree.setBonusPoints(this.skillTree.getBonusPoints() + refund);
            }
            this.grimoireAffinity = Math.max(0, Math.min(ANTIMAGIC_AFFINITY_MAX, rawAffinity));
        }
        if (tag.contains("GrimoireAffinityMigrated", Tag.TAG_BYTE)) {
            this.grimoireAffinityMigrated = tag.getBoolean("GrimoireAffinityMigrated");
        }
        if (tag.contains("GrimoireAffinityAnnouncedTier", Tag.TAG_INT)) {
            this.grimoireAffinityAnnouncedTier = tag.getInt("GrimoireAffinityAnnouncedTier");
        }
        this.courtPath = CourtMagePath.byId(tag.getString("CourtMagePath"));
        this.activeAntiMagicBlade = tag.getString("ActiveAntiMagicBlade");
        this.antiMagicBlackFormUntilTick = tag.getLong("AntiMagicBlackFormUntil");
        this.superFormUnlocked = tag.getBoolean("SuperFormUnlocked");
        this.superFormActive = tag.getBoolean("SuperFormActive");
        setSuperEnergy(tag.getFloat("SuperEnergy"));
        if (tag.contains("CultistBossDefeated", Tag.TAG_BYTE)) {
            this.cultistBossDefeated = tag.getBoolean("CultistBossDefeated");
        }
        if (tag.contains("ManaZoneUntilTick", Tag.TAG_LONG)) {
            this.manaZoneUntilTick = tag.getLong("ManaZoneUntilTick");
        }
        if (tag.contains("ManaZoneRadius", Tag.TAG_FLOAT)) {
            this.manaZoneRadius = tag.getFloat("ManaZoneRadius");
        }
        this.disabledWheelSpells.clear();
        if (tag.contains("DisabledWheelSpells", Tag.TAG_LIST)) {
            ListTag dList = tag.getList("DisabledWheelSpells", Tag.TAG_STRING);
            for (int i = 0; i < dList.size(); i++) {
                String s = dList.getString(i);
                if (s != null && !s.isEmpty()) this.disabledWheelSpells.add(s);
            }
        }
        this.extraElements.clear();
        if (tag.contains("ExtraElements", Tag.TAG_LIST)) {
            ListTag eList = tag.getList("ExtraElements", Tag.TAG_STRING);
            for (int i = 0; i < eList.size(); i++) {
                ExtraElement extra = ExtraElement.byId(eList.getString(i));
                if (extra != null) this.extraElements.add(extra);
            }
        }
        this.unlockedGrimoireSpells.clear();
        if (tag.contains("UnlockedGrimoireSpells", Tag.TAG_LIST)) {
            ListTag grimoireList = tag.getList("UnlockedGrimoireSpells", Tag.TAG_COMPOUND);
            for (int i = 0; i < grimoireList.size(); i++) {
                CompoundTag gTag = grimoireList.getCompound(i);
                String id = gTag.getString("Id");
                int lvl = Math.max(1, gTag.getInt("Level"));
                if (!id.isEmpty()) {
                    this.unlockedGrimoireSpells.put(id, lvl);
                }
            }
        }

        this.spellUpgradeProgress.clear();
        if (tag.contains("SpellUpgradeProgress", Tag.TAG_LIST)) {
            ListTag upgradeProgList = tag.getList("SpellUpgradeProgress", Tag.TAG_COMPOUND);
            for (int i = 0; i < upgradeProgList.size(); i++) {
                CompoundTag uTag = upgradeProgList.getCompound(i);
                String id = uTag.getString("Id");
                int prog = Math.max(0, uTag.getInt("Progress"));
                if (!id.isEmpty() && prog > 0) {
                    this.spellUpgradeProgress.put(id, prog);
                }
            }
        }
    }

    public boolean hasCourtGrimoire() {
        return hasCourtGrimoire;
    }

    public void setHasCourtGrimoire(boolean hasCourtGrimoire) {
        this.hasCourtGrimoire = hasCourtGrimoire;
    }

    public String getSpecialGrimoirePath() {
        return specialGrimoirePath != null ? specialGrimoirePath : "";
    }

    public void setSpecialGrimoirePath(String path) {
        this.specialGrimoirePath = path != null ? path : "";
    }

    /** Tiene un grimorio especial (Tomper / Rana) como grimorio personal. */
    public boolean hasSpecialGrimoire() {
        return !getSpecialGrimoirePath().isEmpty();
    }

    /** Tiene algún grimorio personal invocable con [X] (Corte o especial). */
    public boolean hasPersonalGrimoire() {
        return hasCourtGrimoire || hasSpecialGrimoire();
    }

    public boolean isGrimoireSummoned() {
        return grimoireSummoned;
    }

    public void setGrimoireSummoned(boolean grimoireSummoned) {
        this.grimoireSummoned = grimoireSummoned;
    }

    /** Índice del rango más alto cuyo Examen de Ascenso del Gremio ya fue aprobado. */
    public int getGuildExamClearedRank() {
        return guildExamClearedRank;
    }

    public void setGuildExamClearedRank(int rankIdx) {
        this.guildExamClearedRank = Math.max(0, Math.min(AdventurerRank.A.getIndex(), rankIdx));
    }

    /** ¿Ya aprobó el examen que certifica el siguiente rango? */
    public boolean hasPassedRankExam() {
        if (getRank().isMaxRank()) return true;
        return guildExamClearedRank >= getRank().getIndex() + 1;
    }

    /** Llegó al tope de su rango pero el Gremio todavía no lo certificó: debe rendir el examen. */
    public boolean needsGuildExam() {
        return isAtMilestoneCap() && !hasPassedRankExam();
    }

    public boolean isGrimoireRankCSpellClaimed() {
        return grimoireRankCSpellClaimed;
    }

    public void setGrimoireRankCSpellClaimed(boolean grimoireRankCSpellClaimed) {
        this.grimoireRankCSpellClaimed = grimoireRankCSpellClaimed;
    }

    public CourtMagePath getCourtPath() {
        return courtPath != null ? courtPath : CourtMagePath.NONE;
    }

    public void setCourtPath(CourtMagePath path) {
        this.courtPath = path != null ? path : CourtMagePath.NONE;
    }

    public boolean isAntiMagicMage() {
        return getCourtPath() == CourtMagePath.ANTIMAGIC;
    }

    public boolean isNobleMage() {
        return getCourtPath() == CourtMagePath.NOBLE;
    }

    /**
     * Alivio de la penalización de densidad para el Linaje Noble: 0 sin alivio, 1 alivio total.
     * Crece con la Afinidad del Grimorio y es completo a 500.
     */
    public float getNobleDensityRelief() {
        if (!isNobleMage() || !hasCourtGrimoire) return 0.0f;
        return Math.min(1.0f, getGrimoireAffinity() / 500.0f);
    }

    public int getGrimoireAffinity() {
        return grimoireAffinity;
    }

    public void setGrimoireAffinity(int affinity) {
        this.grimoireAffinity = Math.max(0, Math.min(getGrimoireAffinityMax(), affinity));
    }

    /** Tope de Afinidad del Grimorio: 1000, o 2000 en el camino Antimagia. */
    public int getGrimoireAffinityMax() {
        return isAntiMagicMage() ? ANTIMAGIC_AFFINITY_MAX : GRIMOIRE_AFFINITY_MAX;
    }

    public long getAntiMagicBlackFormUntilTick() {
        return antiMagicBlackFormUntilTick;
    }

    public void setAntiMagicBlackFormUntilTick(long tick) {
        this.antiMagicBlackFormUntilTick = Math.max(0L, tick);
    }

    public boolean isAntiMagicBlackFormActive(long currentTick) {
        return currentTick < antiMagicBlackFormUntilTick;
    }

    /** Suma afinidad (acotada a 0..getGrimoireAffinityMax()) y devuelve cuánto subió realmente. */
    public int addGrimoireAffinity(int amount) {
        int before = this.grimoireAffinity;
        setGrimoireAffinity(before + amount);
        return this.grimoireAffinity - before;
    }

    public boolean isGrimoireAffinityMigrated() {
        return grimoireAffinityMigrated;
    }

    public boolean isWheelSpellDisabled(String spellId) {
        return spellId != null && this.disabledWheelSpells.contains(spellId);
    }

    public void toggleWheelSpell(String spellId) {
        if (spellId == null || spellId.isEmpty()) return;
        if (!this.disabledWheelSpells.remove(spellId)) {
            this.disabledWheelSpells.add(spellId);
        }
    }

    public void clearDisabledWheelSpells() {
        this.disabledWheelSpells.clear();
    }

    public Set<String> getDisabledWheelSpells() {
        return java.util.Collections.unmodifiableSet(this.disabledWheelSpells);
    }

    // ----- Elementos Extras

    public boolean hasExtraElement(ExtraElement element) {
        return element != null && this.extraElements.contains(element);
    }

    /** Concede un Elemento Extra. Devuelve true si es nuevo (para anunciarlo una sola vez). */
    public boolean unlockExtraElement(ExtraElement element) {
        return element != null && this.extraElements.add(element);
    }

    public void removeExtraElement(ExtraElement element) {
        if (element != null) this.extraElements.remove(element);
    }

    public Set<ExtraElement> getExtraElements() {
        return java.util.Collections.unmodifiableSet(this.extraElements);
    }

    public void setGrimoireAffinityMigrated(boolean migrated) {
        this.grimoireAffinityMigrated = migrated;
    }

    /** Último hito de afinidad (en centenas, 0..20) ya anunciado al jugador. */
    public int getGrimoireAffinityAnnouncedTier() {
        return grimoireAffinityAnnouncedTier;
    }

    public void setGrimoireAffinityAnnouncedTier(int tier) {
        this.grimoireAffinityAnnouncedTier = Math.max(0, Math.min(ANTIMAGIC_AFFINITY_MAX / 100, tier));
    }

    public String getActiveAntiMagicBlade() {
        return activeAntiMagicBlade;
    }

    public void setActiveAntiMagicBlade(String bladeId) {
        this.activeAntiMagicBlade = bladeId == null ? "" : bladeId;
    }

    public Map<String, Integer> getUnlockedGrimoireSpells() {
        return Collections.unmodifiableMap(unlockedGrimoireSpells);
    }

    public void unlockGrimoireSpell(String spellId, int level) {
        if (spellId == null || spellId.isEmpty()) return;
        int clamped = Math.max(1, level);
        this.unlockedGrimoireSpells.merge(spellId, clamped, Math::max);
    }

    public void clearGrimoireSpells() {
        this.unlockedGrimoireSpells.clear();
        this.spellUpgradeProgress.clear();
        this.activeAntiMagicBlade = "";
    }

    public int getSpellUpgradeProgress(String spellId) {
        if (spellId == null || spellId.isEmpty()) return 0;
        return this.spellUpgradeProgress.getOrDefault(spellId, 0);
    }

    public void setSpellUpgradeProgress(String spellId, int progress) {
        if (spellId == null || spellId.isEmpty()) return;
        if (progress <= 0) {
            this.spellUpgradeProgress.remove(spellId);
        } else {
            this.spellUpgradeProgress.put(spellId, progress);
        }
    }

    public String getCurrentLocationName() {
        return (this.currentLocationName != null) ? this.currentLocationName : "";
    }

    public void setCurrentLocationName(String location) {
        this.currentLocationName = (location != null) ? location : "";
    }

    public int getMeguReforgeCount() {
        return meguReforgeCount;
    }

    public void setMeguReforgeCount(int count) {
        this.meguReforgeCount = Math.max(0, count);
    }

    public boolean isMeguAnvilUnlocked() {
        return meguAnvilUnlocked;
    }

    public void setMeguAnvilUnlocked(boolean unlocked) {
        this.meguAnvilUnlocked = unlocked;
    }
}
