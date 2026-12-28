package com.pablo.tenseicraft.magic;

import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.network.ModNetworking;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.util.Utils;
import io.redspace.ironsspellbooks.network.EquipmentChangedPacket;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * Mejorador de Hechizos nativos de Iron's Spells 'n Spellbooks usando Polvo Arcano
 * ({@code irons_spellbooks:arcane_essence}), con canalización progresiva estilo God of War.
 */
public final class SpellUpgradeHelper {

    private static final ResourceLocation ARCANE_ESSENCE_ID =
            ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "arcane_essence");

    private SpellUpgradeHelper() {}

    /** Devuelve el ítem Polvo Arcano / Esencia Arcana de Iron's Spells 'n Spellbooks. */
    public static Item getArcaneEssenceItem() {
        Item item = BuiltInRegistries.ITEM.get(ARCANE_ESSENCE_ID);
        return item == Items.AIR ? Items.AMETHYST_SHARD : item;
    }

    /** Solo hechizos nativos de Iron's Spells 'n Spellbooks que tengan niveles superiores a 1. */
    public static boolean isUpgradeableIsbSpell(AbstractSpell spell) {
        if (spell == null) return false;
        String id = spell.getSpellId();
        return id != null && id.startsWith("irons_spellbooks:") && spell.getMaxLevel() > 1;
    }

    /**
     * Polvo Arcano total para llevar un hechizo de nivel 1 a su máximo, según su rareza base en Iron's.
     * Así un hechizo de 3 niveles y uno de 10 cuestan lo mismo en total: el de 10 solo tiene más escalones.
     */
    public static int getTotalEssenceToMax(AbstractSpell spell) {
        int rarity = 0;
        try {
            rarity = spell.getRarity(Math.max(1, spell.getMinLevel())).ordinal();
        } catch (RuntimeException ignored) {
            // config de rareza aún no cargada: se trata como común
        }
        return switch (rarity) {
            case 0 -> 60;    // Común
            case 1 -> 100;   // Poco común
            case 2 -> 150;   // Raro
            case 3 -> 220;   // Épico
            default -> 300;  // Legendario
        };
    }

    /**
     * Coste de Polvo Arcano para subir del nivel actual al siguiente. Curva creciente: el total del hechizo
     * se reparte en proporción 1, 2, 3... entre sus escalones (los primeros baratos, los últimos caros).
     * Ej. hechizo Raro de 10 niveles (150): 3, 7, 10, 13, 17, 20, 23, 27, 30.
     */
    public static int getEssenceCostForNextLevel(AbstractSpell spell, int currentLevel) {
        if (spell == null) return 1;
        int steps = Math.max(1, spell.getMaxLevel() - 1);
        int step = Math.max(1, Math.min(steps, currentLevel));
        int weightSum = steps * (steps + 1) / 2;
        return Math.max(3, Math.round(getTotalEssenceToMax(spell) * step / (float) weightSum));
    }

    /** Lista de hechizos nativos de ISB desbloqueados en el Grimorio del jugador. */
    public static List<AbstractSpell> collectUpgradeableSpells(Player player, PlayerRpgData data) {
        List<AbstractSpell> out = new ArrayList<>();
        if (player == null || data == null || !data.hasCourtGrimoire() || data.isAntiMagicMage()) {
            return out;
        }
        SpiritualSwordItem.BladeElement elem = GrimoireElementHelper.resolvePlayerElement(player, data);
        for (AbstractSpell sp : GrimoireElementHelper.collectAllUnlockedGrimoireSpells(data, elem)) {
            if (isUpgradeableIsbSpell(sp) && !out.contains(sp)) {
                out.add(sp);
            }
        }
        return out;
    }

    /** Cuenta cuánto Polvo Arcano tiene el jugador en su inventario principal y mano secundaria. */
    public static int countArcaneEssence(Player player) {
        if (player == null) return 0;
        Item essence = getArcaneEssenceItem();
        int total = 0;
        for (ItemStack s : player.getInventory().items) {
            if (s.is(essence)) total += s.getCount();
        }
        for (ItemStack s : player.getInventory().offhand) {
            if (s.is(essence)) total += s.getCount();
        }
        return total;
    }

    private static boolean consumeOneEssence(ServerPlayer player) {
        if (player.getAbilities().instabuild) return true;
        Item essence = getArcaneEssenceItem();
        for (ItemStack s : player.getInventory().items) {
            if (s.is(essence) && !s.isEmpty()) {
                s.shrink(1);
                player.getInventory().setChanged();
                return true;
            }
        }
        for (ItemStack s : player.getInventory().offhand) {
            if (s.is(essence) && !s.isEmpty()) {
                s.shrink(1);
                player.getInventory().setChanged();
                return true;
            }
        }
        return false;
    }

    /**
     * Canaliza 1 unidad de Polvo Arcano hacia el hechizo indicado.
     * Al completar la barra, sube el nivel del hechizo en el Grimorio y actualiza el libro equipado.
     *
     * @return true si el hechizo subió de nivel en este pulso.
     */
    public static boolean channelOneEssence(ServerPlayer player, PlayerRpgData data, String spellId) {
        if (player == null || data == null || spellId == null || spellId.isEmpty()) return false;
        if (!data.hasCourtGrimoire() || data.isAntiMagicMage()) return false;

        AbstractSpell spell = SpellRegistry.getSpell(spellId);
        if (!isUpgradeableIsbSpell(spell)) return false;

        if (!data.getUnlockedGrimoireSpells().containsKey(spellId)) return false;
        int currentLevel = Math.max(1, data.getUnlockedGrimoireSpells().getOrDefault(spellId, 1));
        int maxLevel = spell.getMaxLevel();
        if (currentLevel >= maxLevel) return false;

        if (!consumeOneEssence(player)) return false;

        int cost = getEssenceCostForNextLevel(spell, currentLevel);
        int progress = data.getSpellUpgradeProgress(spellId) + 1;
        ServerLevel sl = player.serverLevel();

        if (progress >= cost) {
            data.setSpellUpgradeProgress(spellId, 0);
            int newLevel = Math.min(maxLevel, currentLevel + 1);
            data.unlockGrimoireSpell(spellId, newLevel);

            if (data.isGrimoireSummoned()) {
                ItemStack rebuilt = GrimoireElementHelper.buildGrimoireStack(player, data);
                Utils.setPlayerSpellbookStack(player, rebuilt);
                PacketDistributor.sendToPlayer(player, new EquipmentChangedPacket());
            }

            sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.85F, 1.25F);
            sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.9F, 1.35F);
            sl.sendParticles(ParticleTypes.ENCHANT,
                    player.getX(), player.getY() + 1.1, player.getZ(), 24, 0.45, 0.55, 0.45, 0.12);
            sl.sendParticles(ParticleTypes.END_ROD,
                    player.getX(), player.getY() + 1.1, player.getZ(), 12, 0.35, 0.45, 0.35, 0.05);

            ModNetworking.syncToPlayer(player);
            return true;
        } else {
            data.setSpellUpgradeProgress(spellId, progress);
            float pct = (float) progress / (float) cost;
            float pitch = 0.72F + pct * 1.15F;
            sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.42F, pitch);
            ModNetworking.syncToPlayer(player);
            return false;
        }
    }
}
