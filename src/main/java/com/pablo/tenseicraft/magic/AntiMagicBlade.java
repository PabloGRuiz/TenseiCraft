package com.pablo.tenseicraft.magic;

import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.items.AntiMagicSwordItem;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.magic.court.CourtSpells;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Espadas que guarda el Grimorio Antimagia. Cada una ocupa una página: lanzar su "hechizo" la saca del
 * libro y guarda la anterior (solo puede haber una fuera). No cuestan maná y comparten enfriamiento.
 */
public enum AntiMagicBlade {
    /** Matademonios: la hoja pesada que emerge al recibir el grimorio. */
    HEAVY("heavy", 1.0F, 1.0F, 1.0F),
    /** Rasgavelos: corta y veloz, recompensa de la brecha de Ciudad Vega. Enciende el Portal del Abismo. */
    SWIFT("swift", 0.65F, 0.65F, 0.5F),
    /** Quiebraeclipse: la hoja que arrebataste a Vesperion. La más fuerte: castiga aún más a las criaturas mágicas. */
    BREAKER("breaker", 1.25F, 1.4F, 0.9F);

    /** Multiplicador de los golpes de esta hoja contra criaturas mágicas. */
    public float magicalTargetBonus() {
        return this == BREAKER ? 1.9F : 1.5F;
    }

    private final String id;
    /** Multiplicadores de las técnicas (Tajo Antimagia y Corte del Vacío) respecto de la hoja pesada. */
    public final float techniqueRange;
    public final float techniqueDamage;
    public final float techniqueCooldown;

    AntiMagicBlade(String id, float techniqueRange, float techniqueDamage, float techniqueCooldown) {
        this.id = id;
        this.techniqueRange = techniqueRange;
        this.techniqueDamage = techniqueDamage;
        this.techniqueCooldown = techniqueCooldown;
    }

    public String getId() {
        return id;
    }

    public Item getItem() {
        return switch (this) {
            case SWIFT -> ModItems.ANTIMAGIC_SWIFT_SWORD.get();
            case BREAKER -> ModItems.ECLIPSE_BREAKER.get();
            default -> ModItems.ANTIMAGIC_SWORD.get();
        };
    }

    public AbstractSpell getSpell() {
        return switch (this) {
            case SWIFT -> CourtSpells.DRAW_VEILRENDER.get();
            case BREAKER -> CourtSpells.DRAW_ECLIPSE_BREAKER.get();
            default -> CourtSpells.DRAW_DEMON_SLAYER.get();
        };
    }

    /** La pesada viene con el grimorio; las demás se ganan y quedan inscritas en él. */
    public boolean isUnlocked(PlayerRpgData data) {
        return data != null && data.isAntiMagicMage() && data.hasCourtGrimoire()
                && (this == HEAVY || data.getUnlockedGrimoireSpells().containsKey(getSpell().getSpellId()));
    }

    public static AntiMagicBlade byId(String id) {
        for (AntiMagicBlade blade : values()) {
            if (blade.id.equals(id)) return blade;
        }
        return HEAVY;
    }

    /** Espada que el jugador tiene elegida ahora mismo. */
    public static AntiMagicBlade active(PlayerRpgData data) {
        AntiMagicBlade blade = byId(data.getActiveAntiMagicBlade());
        return blade.isUnlocked(data) ? blade : HEAVY;
    }

    @Nullable
    public static AntiMagicBlade bySpellId(String spellId) {
        for (AntiMagicBlade blade : values()) {
            if (blade.getSpell().getSpellId().equals(spellId)) return blade;
        }
        return null;
    }

    @Nullable
    public static AntiMagicBlade of(ItemStack stack) {
        return stack.getItem() instanceof AntiMagicSwordItem sword ? sword.getBlade() : null;
    }

    /** Páginas del Grimorio Antimagia, en orden. */
    public static List<AbstractSpell> unlockedSpells(PlayerRpgData data) {
        List<AbstractSpell> result = new ArrayList<>();
        for (AntiMagicBlade blade : values()) {
            if (blade.isUnlocked(data)) result.add(blade.getSpell());
        }
        return result;
    }
}
