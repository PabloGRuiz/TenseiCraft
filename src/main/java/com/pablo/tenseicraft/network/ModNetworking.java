package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.quests.PlayerQuestData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public class ModNetworking {

    private static final String PROTOCOL_VERSION = "4";

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        // Versión del protocolo: incrementar al añadir/quitar paquetes para que cliente y servidor desfasados no conecten.
        final PayloadRegistrar registrar = event.registrar(PROTOCOL_VERSION);

        // ===== Servidor -> Cliente =====
        // RPG Data
        registrar.playToClient(SyncRpgDataPayload.TYPE, SyncRpgDataPayload.STREAM_CODEC, SyncRpgDataPayload::handle);
        // Manto Celestial (efecto visual del Hagoromo)
        registrar.playToClient(SyncEntitySmokePayload.TYPE, SyncEntitySmokePayload.STREAM_CODEC, SyncEntitySmokePayload::handle);
        // Quest Data Sync
        registrar.playToClient(SyncQuestDataPayload.TYPE, SyncQuestDataPayload.STREAM_CODEC, SyncQuestDataPayload::handle);
        // Quest HUD Toast
        registrar.playToClient(QuestToastPayload.TYPE, QuestToastPayload.STREAM_CODEC, QuestToastPayload::handle);
        // Skill Unlocked (Tensura Voice of the World Announcement)
        registrar.playToClient(SkillUnlockedPayload.TYPE, SkillUnlockedPayload.STREAM_CODEC, SkillUnlockedPayload::handle);
        // Open NPC Dialogue
        registrar.playToClient(OpenNpcDialoguePayload.TYPE, OpenNpcDialoguePayload.STREAM_CODEC, OpenNpcDialoguePayload::handle);
        // Faction Vendor Shop (Court Mages & Spiritual Reapers)
        registrar.playToClient(OpenFactionShopPayload.TYPE, OpenFactionShopPayload.STREAM_CODEC, OpenFactionShopPayload::handle);
        // Ranking de Aventureros del Gremio
        registrar.playToClient(OpenGuildRankingPayload.TYPE, OpenGuildRankingPayload.STREAM_CODEC, OpenGuildRankingPayload::handle);
        // Sync Mana
        registrar.playToClient(SyncManaPayload.TYPE, SyncManaPayload.STREAM_CODEC, SyncManaPayload::handle);
        // Sync Party
        registrar.playToClient(SyncPartyPayload.TYPE, SyncPartyPayload.STREAM_CODEC, SyncPartyPayload::handle);
        // Open Party Screen
        registrar.playToClient(OpenPartyScreenPayload.TYPE, OpenPartyScreenPayload.STREAM_CODEC, OpenPartyScreenPayload::handle);
        // Open Owner-Bound Adventurer Card
        registrar.playToClient(OpenAdventurerCardPayload.TYPE, OpenAdventurerCardPayload.STREAM_CODEC, OpenAdventurerCardPayload::handle);
        // Sync Entity Ki Aura
        registrar.playToClient(SyncEntityAuraPayload.TYPE, SyncEntityAuraPayload.STREAM_CODEC, SyncEntityAuraPayload::handle);
        // Sync Oppressive Cylindrical Aura
        registrar.playToClient(SyncOppressiveAuraPayload.TYPE, SyncOppressiveAuraPayload.STREAM_CODEC, SyncOppressiveAuraPayload::handle);
        // Sync Court Mages Spherical Mana Zone
        registrar.playToClient(SyncManaZonePayload.TYPE, SyncManaZonePayload.STREAM_CODEC, SyncManaZonePayload::handle);
        // Spawn Lodestone VFX Bursts & Trails
        registrar.playToClient(SpawnLodestoneVfxPayload.TYPE, SpawnLodestoneVfxPayload.STREAM_CODEC, SpawnLodestoneVfxPayload::handle);
        // Spawn 3D Emissive Geometric VFX (Slash Arcs, Magic Circles, Shockwaves, Pillars, Dash Bursts)
        registrar.playToClient(SpawnVfx3dPayload.TYPE, SpawnVfx3dPayload.STREAM_CODEC, SpawnVfx3dPayload::handle);
        // Game Feel: sacudida de cámara, destello de pantalla, texto flotante 3D y glifos de marca elemental
        registrar.playToClient(CombatFeedbackPayload.TYPE, CombatFeedbackPayload.STREAM_CODEC, CombatFeedbackPayload::handle);

        // Zonas de Invasión del Vacío (mapa grande + minimapa)
        registrar.playToClient(SyncVoidInvasionsPayload.TYPE, SyncVoidInvasionsPayload.STREAM_CODEC, SyncVoidInvasionsPayload::handle);
        // Beam Clash: State Sync
        registrar.playToClient(SyncBeamClashPayload.TYPE, SyncBeamClashPayload.STREAM_CODEC, SyncBeamClashPayload::handle);
        // Beam Clash: Resolution & Explosion
        registrar.playToClient(EndBeamClashPayload.TYPE, EndBeamClashPayload.STREAM_CODEC, EndBeamClashPayload::handle);
        // RPG XP Gain Notification
        registrar.playToClient(SyncXpGainPayload.TYPE, SyncXpGainPayload.STREAM_CODEC, SyncXpGainPayload::handle);
        // Spiritual Resonance Cinematic
        registrar.playToClient(StartSpiritualResonanceCinematicPayload.TYPE, StartSpiritualResonanceCinematicPayload.STREAM_CODEC, StartSpiritualResonanceCinematicPayload::handle);
        // Astral Plane God Audience Cinematic
        registrar.playToClient(StartAstralCinematicPayload.TYPE, StartAstralCinematicPayload.STREAM_CODEC, StartAstralCinematicPayload::handle);
        // Diálogo cinemático de los dioses en el Espacio Astral (abrir / terminado)
        registrar.playToClient(OpenAstralDialoguePayload.TYPE, OpenAstralDialoguePayload.STREAM_CODEC, OpenAstralDialoguePayload::handle);
        registrar.playToServer(AstralDialogueDonePayload.TYPE, AstralDialogueDonePayload.STREAM_CODEC, AstralDialogueDonePayload::handle);
        // Reforge System (Open UI, Execute Roll, Return Roulette Result)
        registrar.playToClient(OpenReforgeScreenPayload.TYPE, OpenReforgeScreenPayload.STREAM_CODEC, OpenReforgeScreenPayload::handle);
        registrar.playToClient(ReforgeResultPayload.TYPE, ReforgeResultPayload.STREAM_CODEC, ReforgeResultPayload::handle);
        // Spiritual Sword Naming UI & Bind
        registrar.playToClient(OpenSwordNamingScreenPayload.TYPE, OpenSwordNamingScreenPayload.STREAM_CODEC, OpenSwordNamingScreenPayload::handle);
        // Delta ligero de Reputación, Recompensa y Bolsa de Tencs
        registrar.playToClient(SyncReputationBountyPayload.TYPE, SyncReputationBountyPayload.STREAM_CODEC, SyncReputationBountyPayload::handle);

        // ===== Cliente -> Servidor =====
        // Quest Action
        registrar.playToServer(QuestActionPayload.TYPE, QuestActionPayload.STREAM_CODEC, QuestActionPayload::handle);
        // Cast Spell
        registrar.playToServer(CastSpellPayload.TYPE, CastSpellPayload.STREAM_CODEC, CastSpellPayload::handle);
        registrar.playToServer(AntiMagicAbilityPayload.TYPE, AntiMagicAbilityPayload.STREAM_CODEC, AntiMagicAbilityPayload::handle);
        registrar.playToServer(NpcTalkPayload.TYPE, NpcTalkPayload.STREAM_CODEC, NpcTalkPayload::handle);
        registrar.playToClient(NpcBarkPayload.TYPE, NpcBarkPayload.STREAM_CODEC, NpcBarkPayload::handle);
        registrar.playToServer(SkillTreeActionPayload.TYPE, SkillTreeActionPayload.STREAM_CODEC, SkillTreeActionPayload::handle);
        registrar.playToServer(HealTargetPayload.TYPE, HealTargetPayload.STREAM_CODEC, HealTargetPayload::handle);
        registrar.playToServer(CompanionOrderPayload.TYPE, CompanionOrderPayload.STREAM_CODEC, CompanionOrderPayload::handle);
        registrar.playToClient(CombatBarkPayload.TYPE, CombatBarkPayload.STREAM_CODEC, CombatBarkPayload::handle);
        registrar.playToClient(DangerWarningPayload.TYPE, DangerWarningPayload.STREAM_CODEC, DangerWarningPayload::handle);
        registrar.playToClient(IntroCinematicPayload.TYPE, IntroCinematicPayload.STREAM_CODEC, IntroCinematicPayload::handle);
        registrar.playToServer(IntroFinishedPayload.TYPE, IntroFinishedPayload.STREAM_CODEC, IntroFinishedPayload::handle);
        registrar.playToClient(WorldVoiceLinePayload.TYPE, WorldVoiceLinePayload.STREAM_CODEC, WorldVoiceLinePayload::handle);
        registrar.playToClient(DemonVoiceLinePayload.TYPE, DemonVoiceLinePayload.STREAM_CODEC, DemonVoiceLinePayload::handle);
        registrar.playToClient(BulletTimePayload.TYPE, BulletTimePayload.STREAM_CODEC, BulletTimePayload::handle);
        // Forma Super y Humanos Iluminados
        registrar.playToServer(ToggleSuperFormPayload.TYPE, ToggleSuperFormPayload.STREAM_CODEC, ToggleSuperFormPayload::handle);
        registrar.playToClient(SyncSuperEnergyPayload.TYPE, SyncSuperEnergyPayload.STREAM_CODEC, SyncSuperEnergyPayload::handle);
        registrar.playToClient(DefeatScenePayload.TYPE, DefeatScenePayload.STREAM_CODEC, DefeatScenePayload::handle);
        registrar.playToServer(DefeatSceneVotePayload.TYPE, DefeatSceneVotePayload.STREAM_CODEC, DefeatSceneVotePayload::handle);
        registrar.playToClient(SyncHaloPayload.TYPE, SyncHaloPayload.STREAM_CODEC, SyncHaloPayload::handle);
        // Perform Dash
        registrar.playToServer(PerformDashPayload.TYPE, PerformDashPayload.STREAM_CODEC, PerformDashPayload::handle);
        // Perform Double Jump
        registrar.playToServer(PerformDoubleJumpPayload.TYPE, PerformDoubleJumpPayload.STREAM_CODEC, PerformDoubleJumpPayload::handle);
        // NPC Dialogue Action
        registrar.playToServer(NpcDialogueActionPayload.TYPE, NpcDialogueActionPayload.STREAM_CODEC, NpcDialogueActionPayload::handle);
        // Buy Spiritual Skill from Alice
        registrar.playToServer(BuySpiritualSkillPayload.TYPE, BuySpiritualSkillPayload.STREAM_CODEC, BuySpiritualSkillPayload::handle);
        registrar.playToServer(BuyFactionItemPayload.TYPE, BuyFactionItemPayload.STREAM_CODEC, BuyFactionItemPayload::handle);
        // Basic Magic Bolt (Crouch + Empty Hands + Right Click)
        registrar.playToServer(CastBasicMagicPayload.TYPE, CastBasicMagicPayload.STREAM_CODEC, CastBasicMagicPayload::handle);
        // Party Action
        registrar.playToServer(PartyActionPayload.TYPE, PartyActionPayload.STREAM_CODEC, PartyActionPayload::handle);
        // Toggle Sword Release / Summon Spirit
        registrar.playToServer(ToggleSwordReleasePayload.TYPE, ToggleSwordReleasePayload.STREAM_CODEC, ToggleSwordReleasePayload::handle);
        // Rename Companion
        registrar.playToServer(RenameCompanionPayload.TYPE, RenameCompanionPayload.STREAM_CODEC, RenameCompanionPayload::handle);
        // Beam Clash: Left Click Spam
        registrar.playToServer(BeamClickSpamPayload.TYPE, BeamClickSpamPayload.STREAM_CODEC, BeamClickSpamPayload::handle);
        // Power Control Settings
        registrar.playToServer(UpdatePowerControlPayload.TYPE, UpdatePowerControlPayload.STREAM_CODEC, UpdatePowerControlPayload::handle);
        // Summon Guardian (Client -> Server, Tecla C)
        registrar.playToServer(SummonGuardianPayload.TYPE, SummonGuardianPayload.STREAM_CODEC, SummonGuardianPayload::handle);
        // Summon Personal Grimoire (Client -> Server, Tecla X)
        registrar.playToServer(SummonGrimoirePayload.TYPE, SummonGrimoirePayload.STREAM_CODEC, SummonGrimoirePayload::handle);
        registrar.playToServer(PerformReforgePayload.TYPE, PerformReforgePayload.STREAM_CODEC, PerformReforgePayload::handle);
        // Reparar equipo con Megu / Yunque Mágico pagando Tencs
        registrar.playToServer(RepairReforgedItemPayload.TYPE, RepairReforgedItemPayload.STREAM_CODEC, RepairReforgedItemPayload::handle);
        registrar.playToServer(NameSpiritualSwordPayload.TYPE, NameSpiritualSwordPayload.STREAM_CODEC, NameSpiritualSwordPayload::handle);
        // Furia Primordial Combos
        registrar.playToServer(PrimordialFuryComboPayload.TYPE, PrimordialFuryComboPayload.STREAM_CODEC, PrimordialFuryComboPayload::handle);
        // Acciones de Bolsa Virtual de Tencs
        registrar.playToServer(WalletActionPayload.TYPE, WalletActionPayload.STREAM_CODEC, WalletActionPayload::handle);
        // Computadora de Base (monitoreo 10 bloques a la redonda)
        registrar.playToClient(OpenBaseComputerPayload.TYPE, OpenBaseComputerPayload.STREAM_CODEC, OpenBaseComputerPayload::handle);
        registrar.playToServer(RefreshBaseComputerPayload.TYPE, RefreshBaseComputerPayload.STREAM_CODEC, RefreshBaseComputerPayload::handle);
        // Audiencia Divina interactiva (Acto 3 -> Capítulo 2)
        registrar.playToClient(OpenDivineAbyssTalkPayload.TYPE, OpenDivineAbyssTalkPayload.STREAM_CODEC, OpenDivineAbyssTalkPayload::handle);
        registrar.playToServer(FinishDivineAbyssTalkPayload.TYPE, FinishDivineAbyssTalkPayload.STREAM_CODEC, FinishDivineAbyssTalkPayload::handle);
    }

    public static void openPartyScreen(ServerPlayer player) {
        if (player != null) {
            PacketDistributor.sendToPlayer(player, new OpenPartyScreenPayload());
        }
    }

    public static void sendPartyAction(int action, String targetData) {
        PacketDistributor.sendToServer(new PartyActionPayload(action, targetData != null ? targetData : ""));
    }

    public static void syncMana(ServerPlayer player) {
        if (player == null) return;
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data != null) {
            float current = data.getCurrentMana(player);
            float max = data.getMaxMana(player);
            PacketDistributor.sendToPlayer(player, new SyncManaPayload(current, max));
        }
    }

    public static void sendNpcDialogueAction(int entityId, int actionType) {
        PacketDistributor.sendToServer(new NpcDialogueActionPayload(entityId, actionType));
    }

    public static void sendCastSpell(String spellId) {
        PacketDistributor.sendToServer(new CastSpellPayload(spellId));
    }

    public static void sendBuySpiritualSkill(String skillId) {
        PacketDistributor.sendToServer(new BuySpiritualSkillPayload(skillId));
    }

    public static void syncToPlayer(ServerPlayer player) {
        if (player == null) return;
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data != null) {
            CompoundTag tag = data.serializeNBT(player.registryAccess());
            PacketDistributor.sendToPlayer(player, new SyncRpgDataPayload(tag));
        }
    }

    /**
     * Envía solo el delta de Reputación y Recompensa sin serializar todo el NBT de PlayerRpgData.
     */
    public static void syncReputationAndBounty(ServerPlayer player) {
        if (player == null) return;
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data != null) {
            PacketDistributor.sendToPlayer(player,
                    new SyncReputationBountyPayload(
                            data.getReputationScore(),
                            data.getBounty(),
                            data.getLastLeoHuntTick(),
                            data.getTencsBalance()));
        }
    }

    public static void syncQuestsToPlayer(ServerPlayer player) {
        if (player == null) return;
        PlayerQuestData data = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (data != null) {
            CompoundTag tag = data.serializeNBT(player.registryAccess());
            PacketDistributor.sendToPlayer(player, new SyncQuestDataPayload(tag));
        }
    }

    public static void sendQuestToast(ServerPlayer player, String title, String progress, boolean isCompleted) {
        if (player == null) return;
        PacketDistributor.sendToPlayer(player, new QuestToastPayload(title, progress, isCompleted));
    }

    public static void sendSkillUnlocked(ServerPlayer player, String skillId, String skillName, String skillCategory, String description) {
        if (player == null) return;
        PacketDistributor.sendToPlayer(player, new SkillUnlockedPayload(skillId, skillName, skillCategory, description));
    }

    public static void sendXpGain(ServerPlayer player, int gainedAmount, int currentXp, int maxXp, int currentLevel, boolean atCap) {
        if (player == null) return;
        PacketDistributor.sendToPlayer(player, new SyncXpGainPayload(gainedAmount, currentXp, maxXp, currentLevel, atCap));
    }
}
