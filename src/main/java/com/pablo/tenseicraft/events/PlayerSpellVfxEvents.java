package com.pablo.tenseicraft.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.init.ModParticles;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.magic.GrimoireElementHelper;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import io.redspace.ironsspellbooks.api.events.SpellPreCastEvent;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.SchoolType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/**
 * Emite VFX 3D emisivos globales cada vez que un jugador lanza cualquier hechizo
 * de Iron's Spells, Grimorio de la Corte o Espada Espiritual:
 * - Círculo mágico giratorio bajo los pies (visible en 3ª persona y para aliados).
 * - Sello rúnico vertical frente a la mirada (visible directamente en 1ª persona).
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class PlayerSpellVfxEvents {

    private PlayerSpellVfxEvents() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlayerSpellPreCast(SpellPreCastEvent event) {
        if (event.isCanceled()) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!(player.level() instanceof ServerLevel sl)) return;

        int rgb = resolveSpellColorRgb(player, event.getSpellId());

        // 1. Círculo mágico giratorio a los pies del jugador
        SpawnVfx3dPayload.sendMagicCircle(
                sl,
                player.getX(),
                player.getY() + 0.08D,
                player.getZ(),
                player.getYRot(),
                0.0F,
                rgb,
                2.0F,
                26
        );

        // 2. Sello de conjuro vertical flotando frente a los ojos (visible en 1ª persona)
        SpawnVfx3dPayload.sendCastSeal(
                sl,
                player.getX(),
                player.getEyeY() - 0.12D,
                player.getZ(),
                player.getYRot(),
                player.getXRot(),
                rgb,
                0.95F,
                22
        );
    }

    public static int resolveSpellColorRgb(ServerPlayer player, String spellId) {
        AbstractSpell spell = spellId != null ? SpellRegistry.getSpell(spellId) : null;
        if (spell != null && spell.getSchoolType() != null) {
            SchoolType school = spell.getSchoolType();
            String path = school.getId() != null ? school.getId().getPath() : "";
            switch (path) {
                case "fire": return 0xFF5511;
                case "ice": return 0x66EEFF;
                case "lightning": return 0xFFEE33;
                case "holy": return 0xFFF2AA;
                case "ender": return 0xBB44FF;
                case "blood": return 0xDD1133;
                case "evocation": return 0x55FFBB;
                case "nature": return 0x44EE66;
                case "eldritch": return 0x6622AA;
                default: break;
            }
        }
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        SpiritualSwordItem.BladeElement element = GrimoireElementHelper.resolvePlayerElement(player, data);
        return ModParticles.getElementColorRgb(element);
    }
}
