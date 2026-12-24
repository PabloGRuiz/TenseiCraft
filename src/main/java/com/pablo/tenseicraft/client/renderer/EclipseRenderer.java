package com.pablo.tenseicraft.client.renderer;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.entities.EclipseBossEntity;
import com.pablo.tenseicraft.entities.EclipseCultistEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;

import java.util.function.Function;

/** Miembros de la Orden del Eclipse: modelo de jugador clásico con su skin según el rango en la secta. */
public class EclipseRenderer<T extends Mob> extends HumanoidMobRenderer<T, PlayerModel<T>> {

    private static final ResourceLocation ACOLYTE = tex("eclipse_acolyte");
    private static final ResourceLocation SORCERER = tex("eclipse_sorcerer");
    private static final ResourceLocation NOCTIS = tex("eclipse_commander_noctis");
    private static final ResourceLocation VESPERION = tex("eclipse_high_priest_vesperion");

    private final Function<T, ResourceLocation> texture;

    private EclipseRenderer(EntityRendererProvider.Context context, Function<T, ResourceLocation> texture) {
        super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
        this.texture = texture;
        this.addLayer(new HumanoidArmorLayer<>(
                this,
                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),
                context.getModelManager()));
    }

    private static ResourceLocation tex(String name) {
        return ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "textures/entity/npc/" + name + ".png");
    }

    public static EclipseRenderer<EclipseCultistEntity> cultist(EntityRendererProvider.Context context) {
        return new EclipseRenderer<>(context, e -> e.isSorcerer() ? SORCERER : ACOLYTE);
    }

    public static EclipseRenderer<EclipseBossEntity> noctis(EntityRendererProvider.Context context) {
        return new EclipseRenderer<>(context, e -> NOCTIS);
    }

    public static EclipseRenderer<EclipseBossEntity> vesperion(EntityRendererProvider.Context context) {
        return new EclipseRenderer<>(context, e -> VESPERION);
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return texture.apply(entity);
    }
}
