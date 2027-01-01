package com.pablo.tenseicraft.client;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.model.BrambiModel;
import com.pablo.tenseicraft.client.model.ChubbyModel;
import com.pablo.tenseicraft.client.model.CinnamorollModel;
import com.pablo.tenseicraft.client.model.ColossalVoidbornModel;
import com.pablo.tenseicraft.client.model.EnergyAttackModel;
import com.pablo.tenseicraft.client.model.GrimoireModel;
import com.pablo.tenseicraft.client.model.HornedVoidbornModel;
import com.pablo.tenseicraft.client.model.HornlessVoidbornModel;
import com.pablo.tenseicraft.client.model.HumoModel;
import com.pablo.tenseicraft.client.model.MagicKnightMantleModel;
import com.pablo.tenseicraft.client.model.PelotitaModel;
import com.pablo.tenseicraft.client.model.RedfoxModel;
import com.pablo.tenseicraft.client.model.StarryModel;
import com.pablo.tenseicraft.client.model.VoidbornLeechModel;
import com.pablo.tenseicraft.client.model.VoidbornModel;
import com.pablo.tenseicraft.client.model.VoidbornStalkerModel;
import com.pablo.tenseicraft.client.particle.ElementalOrbParticle;
import com.pablo.tenseicraft.client.renderer.AdventurerNpcRenderer;
import com.pablo.tenseicraft.client.renderer.AliceBossRenderer;
import com.pablo.tenseicraft.client.renderer.AliceNpcRenderer;
import com.pablo.tenseicraft.client.renderer.BanditRenderer;
import com.pablo.tenseicraft.client.renderer.BrambiRenderer;
import com.pablo.tenseicraft.client.renderer.ChubbyRenderer;
import com.pablo.tenseicraft.client.renderer.CinnamorollRenderer;
import com.pablo.tenseicraft.client.renderer.ColossalVoidbornRenderer;
import com.pablo.tenseicraft.client.renderer.CultistBossRenderer;
import com.pablo.tenseicraft.client.renderer.ElderWizardNpcRenderer;
import com.pablo.tenseicraft.client.renderer.EnergyAttackRenderer;
import com.pablo.tenseicraft.client.renderer.GrimoireRenderer;
import com.pablo.tenseicraft.client.renderer.GuildMasterNpcRenderer;
import com.pablo.tenseicraft.client.renderer.HornedVoidbornRenderer;
import com.pablo.tenseicraft.client.renderer.HornlessVoidbornRenderer;
import com.pablo.tenseicraft.client.renderer.HumoPlayerLayer;
import com.pablo.tenseicraft.client.renderer.MeguNpcRenderer;
import com.pablo.tenseicraft.client.renderer.MiraiCaptainNpcRenderer;
import com.pablo.tenseicraft.client.renderer.PelotitaRenderer;
import com.pablo.tenseicraft.client.renderer.RecycledHumanoidRenderer;
import com.pablo.tenseicraft.client.renderer.RedfoxBossRenderer;
import com.pablo.tenseicraft.client.renderer.RedfoxRenderer;
import com.pablo.tenseicraft.client.renderer.ReimuBossRenderer;
import com.pablo.tenseicraft.client.renderer.ReimuNpcRenderer;
import com.pablo.tenseicraft.client.renderer.RogueMageRenderer;
import com.pablo.tenseicraft.client.renderer.ShadowCloneRenderer;
import com.pablo.tenseicraft.client.renderer.SpiritualBeamRenderer;
import com.pablo.tenseicraft.client.renderer.StarryRenderer;
import com.pablo.tenseicraft.client.renderer.SwordSpiritRenderer;
import com.pablo.tenseicraft.client.renderer.TownswomanNpcRenderer;
import com.pablo.tenseicraft.client.renderer.TrueHeroLeoRenderer;
import com.pablo.tenseicraft.client.renderer.UndeadAdventurerBossRenderer;
import com.pablo.tenseicraft.client.renderer.VoidbornLeechRenderer;
import com.pablo.tenseicraft.client.renderer.VoidbornRenderer;
import com.pablo.tenseicraft.client.renderer.VoidbornStalkerRenderer;
import com.pablo.tenseicraft.client.renderer.WantedPosterBlockEntityRenderer;
import com.pablo.tenseicraft.client.renderer.WindMasterBossRenderer;
import com.pablo.tenseicraft.client.renderer.WindMasterNpcRenderer;
import com.pablo.tenseicraft.client.renderer.WorldTravelerNpcRenderer;
import com.pablo.tenseicraft.entities.CourtMageEntity;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.entities.OutlawEntity;
import com.pablo.tenseicraft.entities.SpiritualReaperEntity;
import com.pablo.tenseicraft.init.ModBlockEntities;
import com.pablo.tenseicraft.init.ModBlocks;
import com.pablo.tenseicraft.init.ModParticles;
import com.pablo.tenseicraft.items.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID, value = Dist.CLIENT)
public class ClientEntityEvents {

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            ItemProperties.register(
                    ModItems.SPIRITUAL_SWORD.get(),
                    ResourceLocation.withDefaultNamespace("blocking"),
                    (stack, level, entity,
                            seed) -> entity != null && entity.isUsingItem() && entity.getUseItem() == stack ? 1.0F
                                    : 0.0F);

            // Registrar modelo 3D en la cadera para el Grimorio Espiritual en Curios
            top.theillusivec4.curios.api.client.CuriosRendererRegistry.register(
                    ModItems.SPIRITUAL_SPELLBOOK.get(),
                    io.redspace.ironsspellbooks.render.SpellBookCurioRenderer::new);

            // Capa de renderizado translúcida para el Portal del Abismo
            ItemBlockRenderTypes.setRenderLayer(
                    ModBlocks.ABYSS_PORTAL.get(),
                    RenderType.translucent());

            // Capa de renderizado cutout para el cultivo de la Flor de la Vida
            ItemBlockRenderTypes.setRenderLayer(
                    ModBlocks.LIFE_FLOWER_CROP.get(),
                    RenderType.cutout());
        });
    }

    @SubscribeEvent
    public static void registerLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(PelotitaModel.LAYER_LOCATION,
                PelotitaModel::createBodyLayer);
        event.registerLayerDefinition(VoidbornModel.LAYER_LOCATION,
                VoidbornModel::createBodyLayer);
        event.registerLayerDefinition(HornlessVoidbornModel.LAYER_LOCATION,
                HornlessVoidbornModel::createBodyLayer);
        event.registerLayerDefinition(HornedVoidbornModel.LAYER_LOCATION,
                HornedVoidbornModel::createBodyLayer);
        event.registerLayerDefinition(ColossalVoidbornModel.LAYER_LOCATION,
                ColossalVoidbornModel::createBodyLayer);
        event.registerLayerDefinition(StarryModel.LAYER_LOCATION,
                StarryModel::createBodyLayer);
        event.registerLayerDefinition(BrambiModel.LAYER_LOCATION,
                BrambiModel::createBodyLayer);
        event.registerLayerDefinition(ChubbyModel.LAYER_LOCATION,
                ChubbyModel::createBodyLayer);
        event.registerLayerDefinition(RedfoxModel.LAYER_LOCATION,
                RedfoxModel::createBodyLayer);
        event.registerLayerDefinition(HumoModel.LAYER_LOCATION,
                HumoModel::createBodyLayer);
        event.registerLayerDefinition(EnergyAttackModel.LAYER_LOCATION,
                EnergyAttackModel::createBodyLayer);
        event.registerLayerDefinition(CinnamorollModel.LAYER_LOCATION,
                CinnamorollModel::createBodyLayer);
        event.registerLayerDefinition(VoidbornLeechModel.LAYER_LOCATION,
                VoidbornLeechModel::createBodyLayer);
        event.registerLayerDefinition(VoidbornStalkerModel.LAYER_LOCATION,
                VoidbornStalkerModel::createBodyLayer);
        event.registerLayerDefinition(GrimoireModel.LAYER_LOCATION,
                GrimoireModel::createBodyLayer);
        event.registerLayerDefinition(MagicKnightMantleModel.LAYER_LOCATION,
                MagicKnightMantleModel::createBodyLayer);
        event.registerLayerDefinition(com.pablo.tenseicraft.client.model.SpiritualButterflyModel.LAYER_LOCATION,
                com.pablo.tenseicraft.client.model.SpiritualButterflyModel::createBodyLayer);
        event.registerLayerDefinition(com.pablo.tenseicraft.client.model.ShadowFrogModel.LAYER_LOCATION,
                com.pablo.tenseicraft.client.model.ShadowFrogModel::createBodyLayer);
        event.registerLayerDefinition(com.pablo.tenseicraft.client.model.TomperModel.LAYER_LOCATION,
                com.pablo.tenseicraft.client.model.TomperModel::createBodyLayer);
        event.registerLayerDefinition(com.pablo.tenseicraft.client.model.TomperBearModel.LAYER_LOCATION,
                com.pablo.tenseicraft.client.model.TomperBearModel::createBodyLayer);
        event.registerLayerDefinition(com.pablo.tenseicraft.client.model.TomperRabbitModel.LAYER_LOCATION,
                com.pablo.tenseicraft.client.model.TomperRabbitModel::createBodyLayer);
        event.registerLayerDefinition(com.pablo.tenseicraft.client.model.TomperCatModel.LAYER_LOCATION,
                com.pablo.tenseicraft.client.model.TomperCatModel::createBodyLayer);
        event.registerLayerDefinition(com.pablo.tenseicraft.client.model.TomperFrogModel.LAYER_LOCATION,
                com.pablo.tenseicraft.client.model.TomperFrogModel::createBodyLayer);
    }

    private static MagicKnightMantleModel mantleArmorModel = null;

    @SubscribeEvent
    public static void registerClientExtensions(RegisterClientExtensionsEvent event) {
        event.registerItem(new IClientItemExtensions() {
            @Override
            public HumanoidModel<?> getHumanoidArmorModel(
                    LivingEntity livingEntity,
                    ItemStack itemStack,
                    EquipmentSlot equipmentSlot,
                    HumanoidModel<?> original) {
                if (equipmentSlot != EquipmentSlot.CHEST) {
                    return original;
                }
                if (mantleArmorModel == null) {
                    mantleArmorModel = new MagicKnightMantleModel(
                            Minecraft.getInstance().getEntityModels().bakeLayer(
                                    MagicKnightMantleModel.LAYER_LOCATION
                            )
                    );
                }
                mantleArmorModel.setAllVisible(false);
                mantleArmorModel.body.visible = true;
                mantleArmorModel.rightArm.visible = true;
                mantleArmorModel.leftArm.visible = true;
                mantleArmorModel.updateBillow(livingEntity);
                return mantleArmorModel;
            }
        }, ModItems.MAGIC_KNIGHT_MANTLE.get(), ModItems.NOBLE_MAGIC_KNIGHT_MANTLE.get());
    }

    @SubscribeEvent
    public static void registerParticleProviders(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(
                ModParticles.ELEMENTAL_ORB.get(),
                ElementalOrbParticle.Provider::new
        );
    }

    @SubscribeEvent
    public static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model skin : event.getSkins()) {
            PlayerRenderer renderer = event.getSkin(skin);
            if (renderer != null) {
                renderer.addLayer(new HumoPlayerLayer(renderer, event.getEntityModels()));
            }
        }
    }

    @SubscribeEvent
    public static void registerItemDecorations(RegisterItemDecorationsEvent event) {
        for (Item item : BuiltInRegistries.ITEM) {
            event.register(item, ReforgeItemDecorator.INSTANCE);
        }
    }

    @SubscribeEvent
    public static void registerEntityRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.ADVENTURER_NPC.get(), AdventurerNpcRenderer::new);
        event.registerEntityRenderer(ModEntities.GATE.get(), com.pablo.tenseicraft.client.renderer.GateRenderer::new);
        event.registerEntityRenderer(ModEntities.TOWNSWOMAN_NPC.get(), TownswomanNpcRenderer::new);
        event.registerEntityRenderer(ModEntities.BANDIT.get(), BanditRenderer::new);
        event.registerEntityRenderer(ModEntities.UNDEAD_ADVENTURER.get(),
                UndeadAdventurerBossRenderer::new);
        event.registerEntityRenderer(ModEntities.WIND_MASTER.get(),
                WindMasterBossRenderer::new);
        event.registerEntityRenderer(ModEntities.WIND_MASTER_NPC.get(),
                WindMasterNpcRenderer::new);
        event.registerEntityRenderer(ModEntities.GUILD_MASTER.get(),
                GuildMasterNpcRenderer::new);
        event.registerEntityRenderer(ModEntities.ALICE.get(),
                AliceNpcRenderer::new);
        event.registerEntityRenderer(ModEntities.SWORD_SPIRIT.get(),
                SwordSpiritRenderer::new);
        event.registerEntityRenderer(ModEntities.CULTIST.get(),
                CultistBossRenderer::new);
        event.registerEntityRenderer(ModEntities.PELOTITA.get(),
                PelotitaRenderer::new);
        event.registerEntityRenderer(ModEntities.VOIDBORN.get(), VoidbornRenderer::new);
        event.registerEntityRenderer(ModEntities.VOIDBORN_EXECUTOR.get(), VoidbornRenderer::new);
        event.registerEntityRenderer(ModEntities.HORNLESS_VOIDBORN.get(),
                HornlessVoidbornRenderer::new);
        event.registerEntityRenderer(ModEntities.HORNED_VOIDBORN.get(),
                HornedVoidbornRenderer::new);
        event.registerEntityRenderer(ModEntities.COLOSSAL_VOIDBORN.get(),
                ColossalVoidbornRenderer::new);
        event.registerEntityRenderer(ModEntities.STARRY.get(),
                StarryRenderer::new);
        event.registerEntityRenderer(ModEntities.BRAMBI.get(),
                BrambiRenderer::new);
        event.registerEntityRenderer(ModEntities.CHUBBY.get(),
                ChubbyRenderer::new);
        event.registerEntityRenderer(ModEntities.REDFOX.get(),
                RedfoxRenderer::new);
        event.registerEntityRenderer(ModEntities.MEGU.get(),
                MeguNpcRenderer::new);
        event.registerEntityRenderer(ModEntities.ALCHEMIST.get(),
                com.pablo.tenseicraft.client.renderer.AlchemistNpcRenderer::new);
        event.registerEntityRenderer(ModEntities.ELDER_WIZARD.get(),
                ElderWizardNpcRenderer::new);
        event.registerEntityRenderer(ModEntities.GRIMOIRE.get(),
                GrimoireRenderer::new);
        event.registerEntityRenderer(ModEntities.ENERGY_ATTACK.get(),
                EnergyAttackRenderer::new);
        event.registerEntityRenderer(ModEntities.REIMU_BOSS.get(),
                ReimuBossRenderer::new);
        event.registerEntityRenderer(ModEntities.REIMU_NPC.get(),
                ReimuNpcRenderer::new);
        event.registerEntityRenderer(ModEntities.CINNAMOROLL.get(),
                CinnamorollRenderer::new);
        event.registerEntityRenderer(ModEntities.VOIDBORN_LEECH.get(),
                VoidbornLeechRenderer::new);
        event.registerEntityRenderer(ModEntities.VOIDBORN_STALKER.get(),
                VoidbornStalkerRenderer::new);
        event.registerEntityRenderer(ModEntities.COURT_MAGE.get(),
                ctx -> new RecycledHumanoidRenderer<>(
                        ctx, CourtMageEntity::getSkinVariant));
        event.registerEntityRenderer(ModEntities.SPIRITUAL_REAPER.get(),
                ctx -> new RecycledHumanoidRenderer<>(
                        ctx, SpiritualReaperEntity::getSkinVariant));
        event.registerEntityRenderer(ModEntities.OUTLAW.get(),
                ctx -> new RecycledHumanoidRenderer<>(
                        ctx, OutlawEntity::getSkinVariant));
        event.registerEntityRenderer(ModEntities.TRUE_HERO_LEO.get(),
                TrueHeroLeoRenderer::new);
        event.registerEntityRenderer(ModEntities.WORLD_TRAVELER.get(),
                WorldTravelerNpcRenderer::new);
        event.registerEntityRenderer(ModEntities.SHADOW_CLONE.get(),
                ShadowCloneRenderer::new);
        event.registerEntityRenderer(ModEntities.ALICE_BOSS.get(),
                AliceBossRenderer::new);
        event.registerEntityRenderer(ModEntities.REDFOX_BOSS.get(),
                RedfoxBossRenderer::new);
        event.registerEntityRenderer(ModEntities.MIRAI_CAPTAIN.get(),
                MiraiCaptainNpcRenderer::new);
        event.registerEntityRenderer(ModEntities.ROGUE_MAGE.get(),
                RogueMageRenderer::new);
        event.registerEntityRenderer(ModEntities.ERIKA.get(),
                com.pablo.tenseicraft.client.renderer.ErikaRenderer::new);
        event.registerEntityRenderer(ModEntities.ECLIPSE_CULTIST.get(),
                com.pablo.tenseicraft.client.renderer.EclipseRenderer::cultist);
        event.registerEntityRenderer(ModEntities.NOCTIS.get(),
                com.pablo.tenseicraft.client.renderer.EclipseRenderer::noctis);
        event.registerEntityRenderer(ModEntities.VESPERION.get(),
                com.pablo.tenseicraft.client.renderer.EclipseRenderer::vesperion);
        event.registerBlockEntityRenderer(ModBlockEntities.WANTED_POSTER.get(),
                WantedPosterBlockEntityRenderer::new);
        event.registerEntityRenderer(ModEntities.HOLLOW_ROCK.get(),
                (ctx) -> new ThrownItemRenderer<>(ctx, 2.2f, false));
        event.registerEntityRenderer(ModEntities.SPIRITUAL_BEAM.get(),
                SpiritualBeamRenderer::new);
        event.registerEntityRenderer(ModEntities.MAGIC_FIREBALL.get(),
                (ctx) -> new ThrownItemRenderer<>(ctx, 1.4f, true));
        event.registerEntityRenderer(ModEntities.MAGIC_SPELL_PROJECTILE.get(),
                (ctx) -> new ThrownItemRenderer<>(ctx, 1.4f, true));
        event.registerEntityRenderer(ModEntities.THROWN_HIGH_EXPERIENCE_BOTTLE.get(),
                ThrownItemRenderer::new);
        event.registerEntityRenderer(ModEntities.SPIRITUAL_BUTTERFLY.get(),
                com.pablo.tenseicraft.client.renderer.SpiritualButterflyRenderer::new);
        event.registerEntityRenderer(ModEntities.SHADOW_FROG_NPC.get(),
                com.pablo.tenseicraft.client.renderer.ShadowFrogNpcRenderer::new);
        event.registerEntityRenderer(ModEntities.SHADOW_FROG_BOSS.get(),
                com.pablo.tenseicraft.client.renderer.ShadowFrogBossRenderer::new);
        event.registerEntityRenderer(ModEntities.SHADOW_SUMMON.get(),
                com.pablo.tenseicraft.client.renderer.ShadowSummonRenderer::new);
        event.registerEntityRenderer(ModEntities.AUREON_WARRIOR.get(),
                com.pablo.tenseicraft.client.renderer.AureonRenderer::new);
        event.registerEntityRenderer(ModEntities.DIEGO.get(),
                com.pablo.tenseicraft.client.renderer.AureonRenderer::new);
        event.registerEntityRenderer(ModEntities.KING_NOVA.get(),
                com.pablo.tenseicraft.client.renderer.KingNovaRenderer::new);
        event.registerEntityRenderer(ModEntities.CULTIST_LEADER.get(),
                com.pablo.tenseicraft.client.renderer.CultistLeaderRenderer::new);
        event.registerEntityRenderer(ModEntities.TOMPER.get(),
                com.pablo.tenseicraft.client.renderer.TomperNpcRenderer::new);
        event.registerEntityRenderer(ModEntities.TOMPER_BEAR.get(),
                com.pablo.tenseicraft.client.renderer.TomperBearRenderer::new);
        event.registerEntityRenderer(ModEntities.GIANT_TEDDY_BEAR.get(),
                com.pablo.tenseicraft.client.renderer.GiantTeddyBearRenderer::new);
        event.registerEntityRenderer(ModEntities.THROWN_NEEDLE.get(),
                com.pablo.tenseicraft.client.renderer.ThrownNeedleRenderer::new);
    }
}
