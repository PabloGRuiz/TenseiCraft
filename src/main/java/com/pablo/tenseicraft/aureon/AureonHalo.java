package com.pablo.tenseicraft.aureon;

import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.items.SpiritualSwordItem.BladeElement;
import com.pablo.tenseicraft.magic.AntiMagicBlade;
import com.pablo.tenseicraft.magic.GrimoireElementHelper;
import com.pablo.tenseicraft.superform.SuperForm;
import io.redspace.ironsspellbooks.damage.SpellDamageSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Halo de un Humano Iluminado: mientras brilla absorbe casi todo el daño. Se rompe con paradas perfectas, con golpes
 * (los de sombra y Vacío le hacen el doble) o resistiendo hasta que se agota. Al romperse aturde a su portador.
 */
public final class AureonHalo {

    public static final float MAX = 100.0F;
    /** Tres paradas perfectas lo rompen. */
    public static final float PARRY_DAMAGE = 34.0F;
    /** Parte del daño que llega al portador con el Halo encendido. */
    public static final float DAMAGE_TAKEN = 0.20F;
    public static final float SHADOW_MULTIPLIER = 2.0F;
    public static final int STUN_TICKS = 6 * 20;
    /** Sin que nadie lo golpee, se agota en 45 segundos. */
    private static final float DECAY_PER_TICK = MAX / (45.0F * 20.0F);

    private float integrity;

    public boolean isLit() {
        return integrity > 0.0F;
    }

    public float getIntegrity() {
        return integrity;
    }

    public void light(float amount) {
        integrity = Mth.clamp(integrity + amount, 0.0F, MAX);
    }

    public void extinguish() {
        integrity = 0.0F;
    }

    /** Devuelve true si este tick lo apagó. */
    boolean decay() {
        return damage(DECAY_PER_TICK);
    }

    /** Devuelve true si este daño lo rompió. */
    boolean damage(float amount) {
        if (!isLit()) return false;
        integrity = Math.max(0.0F, integrity - amount);
        return !isLit();
    }

    /** Daño que pierde el Halo por un golpe: proporcional a la vida de su portador. */
    static float fromHit(DamageSource source, float damage, float ownerMaxHealth) {
        float loss = damage / Math.max(1.0F, ownerMaxHealth) * MAX;
        return isPiercing(source) ? loss * SHADOW_MULTIPLIER : loss;
    }

    /** Sombra, Vacío o Antimagia (o la propia luz de la Forma Super): lo que el Halo no soporta. */
    public static boolean isPiercing(DamageSource source) {
        if (source instanceof SpellDamageSource spell && spell.spell() != null
                && GrimoireElementHelper.isSchoolAllowed(BladeElement.UMBRA, spell.spell().getSchoolType())) {
            return true;
        }
        if (!(source.getEntity() instanceof Player player)) return false;
        if (SuperForm.isActive(player)) return true;
        ItemStack weapon = player.getMainHandItem();
        if (AntiMagicBlade.of(weapon) != null) return true;
        if (weapon.getItem() instanceof SpiritualSwordItem
                && SpiritualSwordItem.getBladeElement(weapon) == BladeElement.UMBRA) return true;
        return wearsVoidsteelSet(player);
    }

    private static boolean wearsVoidsteelSet(Player player) {
        return player.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.VOIDSTEEL_HELMET.get())
                && player.getItemBySlot(EquipmentSlot.CHEST).is(ModItems.VOIDSTEEL_CHESTPLATE.get())
                && player.getItemBySlot(EquipmentSlot.LEGS).is(ModItems.VOIDSTEEL_LEGGINGS.get())
                && player.getItemBySlot(EquipmentSlot.FEET).is(ModItems.VOIDSTEEL_BOOTS.get());
    }
}
