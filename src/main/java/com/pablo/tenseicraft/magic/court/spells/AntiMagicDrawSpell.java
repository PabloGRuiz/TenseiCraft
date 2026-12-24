package com.pablo.tenseicraft.magic.court.spells;

import com.pablo.tenseicraft.items.SpiritualSwordItem.BladeElement;
import com.pablo.tenseicraft.magic.AntiMagic;
import com.pablo.tenseicraft.magic.AntiMagicBlade;
import com.pablo.tenseicraft.magic.court.AbstractCourtSpell;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Optional;

/**
 * Página del Grimorio Antimagia: no es magia, saca una de sus espadas y guarda la que estuviera fuera.
 * Sin coste de maná; el enfriamiento es el mismo para todas las páginas (ver {@link AntiMagic#drawBlade}).
 */
public class AntiMagicDrawSpell extends AbstractCourtSpell {

    public static final int COOLDOWN_SECONDS = 8;

    private final AntiMagicBlade blade;

    public AntiMagicDrawSpell(String id, AntiMagicBlade blade) {
        super(id, BladeElement.ARCANA, COOLDOWN_SECONDS);
        this.blade = blade;
        this.baseManaCost = 0;
        this.manaCostPerLevel = 0;
        this.baseSpellPower = 0;
        this.spellPowerPerLevel = 0;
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
    public Optional<SoundEvent> getCastStartSound() {
        return Optional.of(SoundEvents.BOOK_PAGE_TURN);
    }

    @Override
    public void onCast(Level level, int spellLevel, LivingEntity caster, CastSource castSource, MagicData playerMagicData) {
        if (caster instanceof ServerPlayer player) {
            AntiMagic.drawBlade(player, blade, castSource);
        }
        super.onCast(level, spellLevel, caster, castSource, playerMagicData);
    }

    @Override
    public List<MutableComponent> getUniqueInfo(int spellLevel, LivingEntity caster) {
        return List.of(
                Component.translatable("tenseicraft.antimagic.draw.info").withStyle(ChatFormatting.GRAY),
                Component.translatable("tenseicraft.antimagic.draw.shared").withStyle(ChatFormatting.DARK_GRAY)
        );
    }
}
