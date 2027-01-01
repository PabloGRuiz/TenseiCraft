package com.pablo.tenseicraft;

import com.mojang.logging.LogUtils;
import com.pablo.tenseicraft.compat.irons.IronsSpellsCompat;
import com.pablo.tenseicraft.config.RpgClientConfig;
import com.pablo.tenseicraft.config.RpgServerConfig;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.entities.AdventurerNpcEntity;
import com.pablo.tenseicraft.entities.AliceBossEntity;
import com.pablo.tenseicraft.entities.AliceNpcEntity;
import com.pablo.tenseicraft.entities.BanditEntity;
import com.pablo.tenseicraft.entities.BrambiEntity;
import com.pablo.tenseicraft.entities.ChubbyEntity;
import com.pablo.tenseicraft.entities.CinnamorollEntity;
import com.pablo.tenseicraft.entities.ColossalVoidbornEntity;
import com.pablo.tenseicraft.entities.CourtMageEntity;
import com.pablo.tenseicraft.entities.CultistBossEntity;
import com.pablo.tenseicraft.entities.ElderWizardNpcEntity;
import com.pablo.tenseicraft.entities.GuildMasterNpcEntity;
import com.pablo.tenseicraft.entities.HornedVoidbornEntity;
import com.pablo.tenseicraft.entities.HornlessVoidbornEntity;
import com.pablo.tenseicraft.entities.MeguNpcEntity;
import com.pablo.tenseicraft.entities.MiraiCaptainNpcEntity;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.entities.OutlawEntity;
import com.pablo.tenseicraft.entities.PelotitaEntity;
import com.pablo.tenseicraft.entities.RedfoxBossEntity;
import com.pablo.tenseicraft.entities.RedfoxEntity;
import com.pablo.tenseicraft.entities.ReimuBossEntity;
import com.pablo.tenseicraft.entities.ReimuNpcEntity;
import com.pablo.tenseicraft.entities.RogueMageEntity;
import com.pablo.tenseicraft.entities.ShadowCloneEntity;
import com.pablo.tenseicraft.entities.SpiritualReaperEntity;
import com.pablo.tenseicraft.entities.StarryEntity;
import com.pablo.tenseicraft.entities.SwordSpiritEntity;
import com.pablo.tenseicraft.entities.TownswomanNpcEntity;
import com.pablo.tenseicraft.entities.TrueHeroLeoEntity;
import com.pablo.tenseicraft.entities.UndeadAdventurerBossEntity;
import com.pablo.tenseicraft.entities.VoidbornEntity;
import com.pablo.tenseicraft.entities.VoidbornExecutorEntity;
import com.pablo.tenseicraft.entities.VoidbornLeechEntity;
import com.pablo.tenseicraft.entities.VoidbornStalkerEntity;
import com.pablo.tenseicraft.entities.WindMasterBossEntity;
import com.pablo.tenseicraft.entities.WindMasterNpcEntity;
import com.pablo.tenseicraft.entities.WorldTravelerNpcEntity;
import com.pablo.tenseicraft.init.ModBlockEntities;
import com.pablo.tenseicraft.init.ModBlocks;
import com.pablo.tenseicraft.init.ModMobEffects;
import com.pablo.tenseicraft.init.ModParticles;
import com.pablo.tenseicraft.init.ModSounds;
import com.pablo.tenseicraft.items.ModArmorMaterials;
import com.pablo.tenseicraft.items.ModCreativeTabs;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.magic.court.CourtSpells;
import com.pablo.tenseicraft.magic.spiritual.SpiritualAttributes;
import com.pablo.tenseicraft.magic.spiritual.SpiritualSchool;
import com.pablo.tenseicraft.magic.spiritual.SpiritualSpells;
import com.pablo.tenseicraft.mixin.RangedAttributeAccessor;
import com.pablo.tenseicraft.world.city.ModStructures;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import org.slf4j.Logger;

@Mod(TenseiCraftMod.MOD_ID)
public class TenseiCraftMod {
    public static final String MOD_ID = "tenseicraft";
    public static final Logger LOGGER = LogUtils.getLogger();

    public TenseiCraftMod(IEventBus modEventBus, ModContainer modContainer) {
        LOGGER.info("Inicializando TenseiCraft Mod para Minecraft 1.21.1 en NeoForge...");

        // Register Config
        modContainer.registerConfig(ModConfig.Type.CLIENT, RpgClientConfig.SPEC);
        modContainer.registerConfig(ModConfig.Type.SERVER, RpgServerConfig.SPEC);

        // Register Blocks, Items & Creative Tab
        ModBlocks.BLOCKS.register(modEventBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modEventBus);
        ModMobEffects.MOB_EFFECTS.register(modEventBus);
        ModSounds.SOUND_EVENTS.register(modEventBus);
        ModParticles.PARTICLE_TYPES.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModArmorMaterials.ARMOR_MATERIALS.register(modEventBus);
        ModCreativeTabs.CREATIVE_MODE_TABS.register(modEventBus);

        // Register Entities
        ModEntities.ENTITIES.register(modEventBus);

        // Register Custom Worldgen Structures (Super Ciudades)
        ModStructures.register(modEventBus);
        com.pablo.tenseicraft.world.altair.ModAltairWorldgen.register(modEventBus);

        // Register Attachment Types
        ModAttachments.ATTACHMENT_TYPES.register(modEventBus);

        // Register Spiritual Magic School & Attributes (Iron's Spells Integration)
        SpiritualAttributes.ATTRIBUTES.register(modEventBus);
        SpiritualSchool.SCHOOLS.register(modEventBus);
        SpiritualSpells.SPELLS.register(modEventBus);
        CourtSpells.SPELLS.register(modEventBus);
        com.pablo.tenseicraft.skills.SendaSpells.SPELLS.register(modEventBus);
        com.pablo.tenseicraft.superform.SuperFormSpells.SPELLS.register(modEventBus);
        com.pablo.tenseicraft.magic.shadow.ShadowSummonSpells.SPELLS.register(modEventBus);
        com.pablo.tenseicraft.magic.tomper.TomperSpells.SPELLS.register(modEventBus);
        modEventBus.addListener(SpiritualAttributes::modifyEntityAttributes);

        // Register Common Setup (eleva el límite vanilla 1024 de MAX_HEALTH)
        modEventBus.addListener(this::commonSetup);

        // Register Entity Attributes
        modEventBus.addListener(this::registerEntityAttributes);

        // Register Spawn Placements
        modEventBus.addListener(this::registerSpawnPlacements);

        // Soft Integrations
        IronsSpellsCompat.init();
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(TenseiCraftMod::raiseMaxHealthAttributeCap);
    }

    private static final double MAX_HEALTH_CAP = 1_000_000.0D;

    /**
     * Minecraft vanilla fija el máximo de {@link Attributes#MAX_HEALTH} en 1024.0, lo cual recorta silenciosamente
     * la vida de jefes como Reimu (5000 HP). Lo elevamos en cliente y servidor mediante {@link RangedAttributeAccessor}.
     */
    private static void raiseMaxHealthAttributeCap() {
        if (Attributes.MAX_HEALTH.value() instanceof RangedAttribute ranged && ranged.getMaxValue() < MAX_HEALTH_CAP) {
            double oldMax = ranged.getMaxValue();
            ((RangedAttributeAccessor) ranged).tenseicraft$setMaxValue(MAX_HEALTH_CAP);
            LOGGER.info("TenseiCraft: tope de Attributes.MAX_HEALTH elevado de {} a {}", oldMax, ranged.getMaxValue());
        }
    }

    private void registerEntityAttributes(EntityAttributeCreationEvent event) {
        event.put(ModEntities.ADVENTURER_NPC.get(), AdventurerNpcEntity.createAttributes().build());
        event.put(ModEntities.TOWNSWOMAN_NPC.get(), TownswomanNpcEntity.createAttributes().build());
        event.put(ModEntities.BANDIT.get(), BanditEntity.createAttributes().build());
        event.put(ModEntities.UNDEAD_ADVENTURER.get(), UndeadAdventurerBossEntity.createAttributes().build());
        event.put(ModEntities.WIND_MASTER.get(), WindMasterBossEntity.createAttributes().build());
        event.put(ModEntities.WIND_MASTER_NPC.get(), WindMasterNpcEntity.createAttributes().build());
        event.put(ModEntities.GUILD_MASTER.get(), GuildMasterNpcEntity.createAttributes().build());
        event.put(ModEntities.ALICE.get(), AliceNpcEntity.createAttributes().build());
        event.put(ModEntities.SWORD_SPIRIT.get(), SwordSpiritEntity.createAttributes().build());
        event.put(ModEntities.CULTIST.get(), CultistBossEntity.createAttributes().build());
        event.put(ModEntities.PELOTITA.get(), PelotitaEntity.createAttributes().build());
        event.put(ModEntities.VOIDBORN.get(), VoidbornEntity.createAttributes().build());
        event.put(ModEntities.VOIDBORN_EXECUTOR.get(), VoidbornExecutorEntity.createAttributes().build());
        event.put(ModEntities.HORNLESS_VOIDBORN.get(), HornlessVoidbornEntity.createAttributes().build());
        event.put(ModEntities.HORNED_VOIDBORN.get(), HornedVoidbornEntity.createAttributes().build());
        event.put(ModEntities.COLOSSAL_VOIDBORN.get(), ColossalVoidbornEntity.createAttributes().build());
        event.put(ModEntities.STARRY.get(), StarryEntity.createAttributes().build());
        event.put(ModEntities.BRAMBI.get(), BrambiEntity.createAttributes().build());
        event.put(ModEntities.CHUBBY.get(), ChubbyEntity.createAttributes().build());
        event.put(ModEntities.REDFOX.get(), RedfoxEntity.createAttributes().build());
        event.put(ModEntities.MEGU.get(), MeguNpcEntity.createAttributes().build());
        event.put(ModEntities.ELDER_WIZARD.get(), ElderWizardNpcEntity.createAttributes().build());
        event.put(ModEntities.REIMU_BOSS.get(), ReimuBossEntity.createAttributes().build());
        event.put(ModEntities.REIMU_NPC.get(), ReimuNpcEntity.createAttributes().build());
        event.put(ModEntities.CINNAMOROLL.get(), CinnamorollEntity.createAttributes().build());
        event.put(ModEntities.VOIDBORN_LEECH.get(), VoidbornLeechEntity.createAttributes().build());
        event.put(ModEntities.VOIDBORN_STALKER.get(), VoidbornStalkerEntity.createAttributes().build());
        event.put(ModEntities.COURT_MAGE.get(), CourtMageEntity.createAttributes().build());
        event.put(ModEntities.SPIRITUAL_REAPER.get(), SpiritualReaperEntity.createAttributes().build());
        event.put(ModEntities.OUTLAW.get(), OutlawEntity.createAttributes().build());
        event.put(ModEntities.TRUE_HERO_LEO.get(), TrueHeroLeoEntity.createAttributes().build());
        event.put(ModEntities.WORLD_TRAVELER.get(), WorldTravelerNpcEntity.createAttributes().build());
        event.put(ModEntities.SHADOW_CLONE.get(), ShadowCloneEntity.createAttributes().build());
        event.put(ModEntities.ALICE_BOSS.get(), AliceBossEntity.createAttributes().build());
        event.put(ModEntities.REDFOX_BOSS.get(), RedfoxBossEntity.createAttributes().build());
        event.put(ModEntities.MIRAI_CAPTAIN.get(), MiraiCaptainNpcEntity.createAttributes().build());
        event.put(ModEntities.ROGUE_MAGE.get(), RogueMageEntity.createAttributes().build());
        event.put(ModEntities.ERIKA.get(), com.pablo.tenseicraft.entities.ErikaEntity.createAttributes().build());
        event.put(ModEntities.ECLIPSE_CULTIST.get(), com.pablo.tenseicraft.entities.EclipseCultistEntity.createAttributes().build());
        event.put(ModEntities.NOCTIS.get(), com.pablo.tenseicraft.entities.EclipseBossEntity.createAttributes().build());
        event.put(ModEntities.VESPERION.get(), com.pablo.tenseicraft.entities.EclipseBossEntity.createAttributes().build());
        event.put(ModEntities.AUREON_WARRIOR.get(), com.pablo.tenseicraft.aureon.AureonWarriorEntity.createAttributes().build());
        event.put(ModEntities.DIEGO.get(), com.pablo.tenseicraft.aureon.DiegoEntity.createAttributes().build());
        event.put(ModEntities.KING_NOVA.get(), com.pablo.tenseicraft.entities.KingNovaEntity.createAttributes().build());
        event.put(ModEntities.CULTIST_LEADER.get(), com.pablo.tenseicraft.entities.CultistLeaderEntity.createAttributes().build());
        event.put(ModEntities.SHADOW_FROG_NPC.get(), com.pablo.tenseicraft.entities.ShadowFrogNpcEntity.createAttributes().build());
        event.put(ModEntities.SPIRITUAL_BUTTERFLY.get(), com.pablo.tenseicraft.entities.SpiritualButterflyEntity.createAttributes().build());
        event.put(ModEntities.SHADOW_FROG_BOSS.get(), com.pablo.tenseicraft.entities.ShadowFrogBossEntity.createAttributes().build());
        event.put(ModEntities.SHADOW_SUMMON.get(), com.pablo.tenseicraft.entities.ShadowSummonEntity.createAttributes().build());
        event.put(ModEntities.ALCHEMIST.get(), com.pablo.tenseicraft.entities.AlchemistNpcEntity.createAttributes().build());
        event.put(ModEntities.TOMPER.get(), com.pablo.tenseicraft.entities.TomperNpcEntity.createAttributes().build());
        event.put(ModEntities.TOMPER_BEAR.get(), com.pablo.tenseicraft.entities.TomperBearEntity.createAttributes().build());
        event.put(ModEntities.GIANT_TEDDY_BEAR.get(), com.pablo.tenseicraft.entities.GiantTeddyBearEntity.createAttributes().build());
    }

    private void registerSpawnPlacements(RegisterSpawnPlacementsEvent event) {
        // NPCs civiles y aventureros (comparten las reglas de aparición de los aldeanos)
        registerGroundSpawn(event, ModEntities.TOWNSWOMAN_NPC.get(), TownswomanNpcEntity::checkTownswomanSpawnRules);
        registerGroundSpawn(event, ModEntities.ADVENTURER_NPC.get(), TownswomanNpcEntity::checkTownswomanSpawnRules);
        registerGroundSpawn(event, ModEntities.REDFOX.get(), TownswomanNpcEntity::checkTownswomanSpawnRules);
        registerGroundSpawn(event, ModEntities.MEGU.get(), TownswomanNpcEntity::checkTownswomanSpawnRules);
        registerGroundSpawn(event, ModEntities.ELDER_WIZARD.get(), TownswomanNpcEntity::checkTownswomanSpawnRules);

        // Facciones y forajidos
        registerGroundSpawn(event, ModEntities.COURT_MAGE.get(), CourtMageEntity::checkCourtMageSpawnRules);
        registerGroundSpawn(event, ModEntities.SPIRITUAL_REAPER.get(), SpiritualReaperEntity::checkReaperSpawnRules);
        registerGroundSpawn(event, ModEntities.OUTLAW.get(), OutlawEntity::checkOutlawSpawnRules);
        registerGroundSpawn(event, ModEntities.BANDIT.get(), BanditEntity::checkBanditSpawnRules);

        // Voidborn
        registerGroundSpawn(event, ModEntities.VOIDBORN.get(), VoidbornEntity::checkVoidbornSpawnRules);
        registerGroundSpawn(event, ModEntities.VOIDBORN_EXECUTOR.get(), VoidbornEntity::checkVoidbornSpawnRules);
        registerGroundSpawn(event, ModEntities.HORNLESS_VOIDBORN.get(), VoidbornEntity::checkVoidbornSpawnRules);
        registerGroundSpawn(event, ModEntities.HORNED_VOIDBORN.get(), VoidbornEntity::checkVoidbornSpawnRules);
        registerGroundSpawn(event, ModEntities.COLOSSAL_VOIDBORN.get(), VoidbornEntity::checkVoidbornSpawnRules);
        registerGroundSpawn(event, ModEntities.VOIDBORN_LEECH.get(), VoidbornLeechEntity::checkLeechSpawnRules);

        // Guardianes espirituales (criaturas pacíficas)
        registerGroundSpawn(event, ModEntities.STARRY.get(), Animal::checkAnimalSpawnRules);
        registerGroundSpawn(event, ModEntities.BRAMBI.get(), Animal::checkAnimalSpawnRules);
        registerGroundSpawn(event, ModEntities.CHUBBY.get(), Animal::checkAnimalSpawnRules);
    }

    /** Todas las entidades del mod aparecen sobre el suelo e ignoran las hojas al buscar la superficie. */
    private static <T extends Entity> void registerGroundSpawn(RegisterSpawnPlacementsEvent event, EntityType<T> type,
                                                               SpawnPlacements.SpawnPredicate<T> predicate) {
        event.register(type, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                predicate, RegisterSpawnPlacementsEvent.Operation.REPLACE);
    }
}
