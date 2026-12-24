package com.pablo.tenseicraft.items;

import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.magic.AntiMagic;
import com.pablo.tenseicraft.magic.AntiMagicBlade;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.world.level.Level;
import net.neoforged.fml.loading.FMLEnvironment;

import java.util.List;

/**
 * Espadas Antimagia ({@link AntiMagicBlade}: la pesada "Matademonios" y la veloz "Rasgavelos"): armas del camino Antimagia de la Corte (alma Irregular con
 * menos de 10 de Espíritu). Aparece al invocar el Grimorio sin hechizos con [X] y desaparece al guardarlo.
 * <ul>
 *   <li>Siempre: corta proyectiles mágicos al blandirla, disipa los efectos beneficiosos y el maná del objetivo,
 *       daño extra contra criaturas mágicas y resistencia a la magia.</li>
 *   <li>Clic derecho: cubrirse (-40% de daño frontal; parry perfecto con efecto propio de cada hoja ante la magia).</li>
 *   <li>Rueda de hechizos: las técnicas de la hoja empuñada ({@link com.pablo.tenseicraft.magic.AntiMagicAbility}).</li>
 *   <li>Afinidad 600: Guardia Antimagia (más resistencia y radio de corte) y tercera técnica.</li>
 *   <li>Afinidad 1000: Forma Negra (x2 durante 10 s, +10 s por cada 100 hasta 2000).</li>
 * </ul>
 * La lógica de combate vive en {@link AntiMagic}.
 */
public class AntiMagicSwordItem extends SwordItem {

    private final AntiMagicBlade blade;

    public AntiMagicSwordItem(AntiMagicBlade blade, int attackDamage, float attackSpeed) {
        super(Tiers.NETHERITE, new Properties()
                .rarity(Rarity.EPIC)
                .fireResistant()
                .stacksTo(1)
                .component(DataComponents.UNBREAKABLE, new Unbreakable(false))
                .attributes(SwordItem.createAttributes(Tiers.NETHERITE, attackDamage, attackSpeed)));
        this.blade = blade;
    }

    public AntiMagicBlade getBlade() {
        return blade;
    }

    /** No cabe en sacos ni cajas de shulker: solo existe mientras el grimorio está abierto. */
    @Override
    public boolean canFitInsideContainerItems() {
        return false;
    }

    @Override
    public boolean isDamageable(ItemStack stack) {
        return false;
    }

    @Override
    public boolean onDroppedByPlayer(ItemStack stack, Player player) {
        return false;
    }

    @Override
    public boolean onEntitySwing(ItemStack stack, LivingEntity entity, InteractionHand hand) {
        if (!entity.level().isClientSide() && entity instanceof ServerPlayer player) {
            AntiMagic.onSwing(player);
        }
        return false;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BLOCK;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    /** Clic derecho: cubrirse con la espada (el bloqueo y el parry viven en {@link AntiMagic#onDefend}). */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(getDescriptionId() + ".desc1").withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable(getDescriptionId() + ".desc2").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.tenseicraft.antimagic_sword.passive").withStyle(ChatFormatting.WHITE));
        tooltip.add(Component.translatable("item.tenseicraft.antimagic_sword.switch").withStyle(ChatFormatting.DARK_AQUA));
        tooltip.add(Component.translatable("item.tenseicraft.antimagic_sword.block").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.tenseicraft.antimagic_sword.parry." + blade.getId()).withStyle(ChatFormatting.GRAY));
        int affinity = FMLEnvironment.dist.isClient() ? ClientAccess.localAffinity() : -1;
        if (affinity >= 0) {
            tooltip.add(Component.translatable("item.tenseicraft.antimagic_sword.affinity", affinity,
                    com.pablo.tenseicraft.data.PlayerRpgData.ANTIMAGIC_AFFINITY_MAX).withStyle(ChatFormatting.DARK_PURPLE));
        }
        tooltip.add(Component.translatable("item.tenseicraft.antimagic_sword.wheel").withStyle(ChatFormatting.DARK_AQUA));
        for (com.pablo.tenseicraft.magic.AntiMagicAbility ability : com.pablo.tenseicraft.magic.AntiMagicAbility.values()) {
            if (ability.getBlade() == blade) {
                addAbilityLine(tooltip, affinity, ability.getRequiredAffinity(), "spell.tenseicraft." + ability.getId());
            }
        }
        addAbilityLine(tooltip, affinity, AntiMagic.WARD_AFFINITY, "item.tenseicraft.antimagic_sword.ward");
        addAbilityLine(tooltip, affinity, AntiMagic.BLACK_FORM_AFFINITY, "item.tenseicraft.antimagic_sword.black_form");
        tooltip.add(Component.translatable("item.tenseicraft.antimagic_sword.bound").withStyle(ChatFormatting.DARK_GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }

    private static void addAbilityLine(List<Component> tooltip, int affinity, int required, String key) {
        boolean unlocked = affinity >= required;
        tooltip.add(Component.literal(unlocked ? "✔ " : "✖ ")
                .append(Component.translatable(key))
                .append(unlocked ? Component.empty() : Component.literal(" (" + required + ")"))
                .withStyle(unlocked ? ChatFormatting.GRAY : ChatFormatting.DARK_GRAY));
    }

    /** Acceso aislado a clases de cliente (solo se carga si dist == CLIENT). */
    private static final class ClientAccess {
        private static int localAffinity() {
            net.minecraft.client.player.LocalPlayer player = net.minecraft.client.Minecraft.getInstance().player;
            if (player == null) return -1;
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            return data != null && data.isAntiMagicMage() ? data.getGrimoireAffinity() : -1;
        }
    }
}
