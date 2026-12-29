package com.pablo.tenseicraft.compat.jade;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.entities.AdventurerNpcEntity;
import com.pablo.tenseicraft.entities.BanditEntity;
import com.pablo.tenseicraft.entities.CourtMageEntity;
import com.pablo.tenseicraft.entities.GuildMasterNpcEntity;
import com.pablo.tenseicraft.entities.MeguNpcEntity;
import com.pablo.tenseicraft.entities.ReimuNpcEntity;
import com.pablo.tenseicraft.entities.SpiritualReaperEntity;
import com.pablo.tenseicraft.mobs.BossScalingHandler;
import com.pablo.tenseicraft.mobs.IrregularMobHandler;
import com.pablo.tenseicraft.mobs.RareMobHandler;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IEntityComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

public enum MobRankJadeProvider implements IEntityComponentProvider {
    INSTANCE;

    private static final ResourceLocation UID =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "mob_rank");

    @Override
    public void appendTooltip(ITooltip tooltip, EntityAccessor accessor, IPluginConfig config) {
        Entity entity = accessor.getEntity();
        if (!(entity instanceof LivingEntity living) || entity instanceof Player) {
            return;
        }

        if (living instanceof Monster || living instanceof Enemy
                || living instanceof BanditEntity
                || BossScalingHandler.isBoss(living)) {
            ThreatLevel threat = ThreatLevel.determineThreatLevel(living);
            if (RareMobHandler.isRare(living)) {
                tooltip.add(Component.translatable("tenseicraft.jade.threat_level_rare", threat.getBadge()));
            } else if (IrregularMobHandler.isIrregular(living)) {
                tooltip.add(Component.translatable("tenseicraft.jade.threat_level_irregular", threat.getBadge()));
            } else {
                tooltip.add(Component.translatable("tenseicraft.jade.threat_level", threat.getBadge()));
            }
        } else if (living instanceof AdventurerNpcEntity adventurer) {
            tooltip.add(Component.translatable("tenseicraft.jade.guild_rank", adventurer.getRank().getBadge()));
            if (adventurer.getGuildTier() > 0) {
                tooltip.add(Component.translatable("tenseicraft.jade.guild_mineral",
                        com.pablo.tenseicraft.guild.GuildMineralTier.title(adventurer.getGuildTier())));
            }
            var cls = adventurer.getAdventurerClass();
            if (cls.needsFactionRank()) {
                tooltip.add(Component.translatable("tenseicraft.jade.adventurer_class_element", cls.displayName(),
                        Component.translatable(adventurer.getGrimoireElement().getTranslationKey())));
            } else {
                tooltip.add(Component.translatable("tenseicraft.jade.adventurer_class", cls.displayName()));
            }
            if (adventurer.isGateGuard()) {
                tooltip.add(Component.translatable("tenseicraft.jade.gate_guard"));
            }
        } else if (living instanceof CourtMageEntity mage) {
            tooltip.add(Component.translatable("tenseicraft.jade.court_mage",
                    Component.translatable(mage.getGrimoireElement().getTranslationKey())));
        } else if (living instanceof SpiritualReaperEntity reaper) {
            tooltip.add(Component.translatable("tenseicraft.jade.spiritual_reaper",
                    Component.translatable(reaper.getSwordElement().getTranslationKey())));
        } else if (living instanceof GuildMasterNpcEntity) {
            tooltip.add(Component.translatable("tenseicraft.jade.guild_master"));
        } else if (living instanceof MeguNpcEntity) {
            tooltip.add(Component.translatable("tenseicraft.jade.megu_role"));
        } else if (living instanceof ReimuNpcEntity) {
            tooltip.add(Component.translatable("tenseicraft.jade.reimu_role"));
        }
    }

    @Override
    public ResourceLocation getUid() {
        return UID;
    }
}
