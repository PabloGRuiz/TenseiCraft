package com.pablo.tenseicraft.client;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.magic.AntiMagicAbility;
import com.pablo.tenseicraft.network.AntiMagicAbilityPayload;
import io.redspace.ironsspellbooks.api.magic.SpellSelectionManager;
import io.redspace.ironsspellbooks.api.spells.SpellData;
import io.redspace.ironsspellbooks.player.ClientMagicData;
import io.redspace.ironsspellbooks.player.ExtendedKeyMapping;
import io.redspace.ironsspellbooks.player.KeyMappings;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/**
 * Técnicas de las espadas Antimagia desde la rueda de hechizos: si la página elegida es una técnica, la pulsación de
 * la tecla de lanzamiento de Iron's (o de su atajo rápido) se consume aquí, antes que Iron's la procese en el
 * mismo tick, y se envía como {@link AntiMagicAbilityPayload}. El resto de hechizos siguen su camino normal.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID, value = Dist.CLIENT)
public final class AntiMagicCastInput {

    private AntiMagicCastInput() {}

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        SpellSelectionManager ssm = ClientMagicData.getSpellSelectionManager();
        if (ssm == null || ssm.getSpellCount() <= 0) return;

        AntiMagicAbility selected = abilityOf(ssm.getSelectedSpellData());
        if (selected != null && KeyMappings.SPELLBOOK_CAST_ACTIVE_KEYMAP.consume()) {
            PacketDistributor.sendToServer(new AntiMagicAbilityPayload(selected.getId()));
        }

        List<ExtendedKeyMapping> quick = KeyMappings.QUICK_CAST_MAPPINGS;
        int count = Math.min(quick.size(), ssm.getSpellCount());
        for (int i = 0; i < count; i++) {
            SpellSelectionManager.SelectionOption option = ssm.getSpellSlot(i);
            AntiMagicAbility ability = option != null ? abilityOf(option.spellData) : null;
            if (ability != null && quick.get(i).consume()) {
                PacketDistributor.sendToServer(new AntiMagicAbilityPayload(ability.getId()));
            }
        }
    }

    private static AntiMagicAbility abilityOf(SpellData data) {
        if (data == null || data == SpellData.EMPTY || data.getSpell() == null) return null;
        return AntiMagicAbility.bySpellId(data.getSpell().getSpellId());
    }
}
