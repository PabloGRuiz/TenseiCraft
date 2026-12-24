package com.pablo.tenseicraft.magic.court.spells;

import com.pablo.tenseicraft.items.SpiritualSwordItem.BladeElement;
import com.pablo.tenseicraft.magic.AntiMagicAbilities;
import com.pablo.tenseicraft.magic.AntiMagicAbility;
import com.pablo.tenseicraft.magic.court.AbstractCourtSpell;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Página del Grimorio Antimagia que representa una técnica de espada ({@link AntiMagicAbility}).
 * No es magia: sin maná. La tecla de lanzamiento de Iron's se intercepta en el cliente y llega por
 * {@code AntiMagicAbilityPayload}; si aun así Iron's la lanzara, se redirige al mismo código.
 */
public class AntiMagicAbilitySpell extends AbstractCourtSpell {

    private final AntiMagicAbility ability;

    public AntiMagicAbilitySpell(AntiMagicAbility ability) {
        super(ability.getId(), BladeElement.ARCANA, ability.getCooldownSeconds());
        this.ability = ability;
        this.baseManaCost = 0;
        this.manaCostPerLevel = 0;
        this.baseSpellPower = 0;
        this.spellPowerPerLevel = 0;
    }

    public AntiMagicAbility getAbility() {
        return ability;
    }

    @Override
    public boolean allowLooting() {
        return false;
    }

    @Override
    public boolean allowCrafting() {
        return false;
    }

    @Override
    public void onCast(Level level, int spellLevel, LivingEntity caster, CastSource castSource, MagicData playerMagicData) {
        if (caster instanceof ServerPlayer player) {
            AntiMagicAbilities.tryCast(player, ability);
        }
        super.onCast(level, spellLevel, caster, castSource, playerMagicData);
    }

    @Override
    public List<MutableComponent> getUniqueInfo(int spellLevel, LivingEntity caster) {
        return List.of(
                Component.translatable("spell.tenseicraft." + ability.getId() + ".info").withStyle(ChatFormatting.GRAY),
                Component.translatable("tenseicraft.antimagic.ability.not_magic").withStyle(ChatFormatting.DARK_GRAY)
        );
    }
}
