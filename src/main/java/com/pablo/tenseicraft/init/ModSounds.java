package com.pablo.tenseicraft.init;

import com.pablo.tenseicraft.TenseiCraftMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(Registries.SOUND_EVENT, TenseiCraftMod.MOD_ID);

    public static final DeferredHolder<SoundEvent, SoundEvent> REIMU_BOSS_MUSIC =
            SOUND_EVENTS.register("music.reimu_boss", () ->
                    SoundEvent.createVariableRangeEvent(
                            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "music.reimu_boss")));

    /** Destello místico al aparecer cada frase de la cinemática. */
    public static final DeferredHolder<SoundEvent, SoundEvent> INTRO_TEXT = register("ui.intro_text");

    /** Música de la cinemática inicial ("Awakening Realm"). */
    public static final DeferredHolder<SoundEvent, SoundEvent> INTRO_MUSIC = register("music.intro_awakening");

    /** Tema de los duelos contra Erika ("Blade of Nobility"), recortado para sonar en bucle. */
    public static final DeferredHolder<SoundEvent, SoundEvent> ERIKA_DUEL_MUSIC = register("music.erika_duel");
    public static final DeferredHolder<SoundEvent, SoundEvent> KAELEN_DUEL_MUSIC = register("music.kaelen_duel");
    public static final DeferredHolder<SoundEvent, SoundEvent> KAELEN_TEMPEST_INTRO = register("music.kaelen_tempest_intro");
    public static final DeferredHolder<SoundEvent, SoundEvent> KAELEN_TEMPEST_MUSIC = register("music.kaelen_tempest");

    /** Pruebas de los Patronos ("Giant Toy Awakening" y "Shadow Toad"), recortadas a compases enteros para el bucle. */
    public static final DeferredHolder<SoundEvent, SoundEvent> GIANT_TEDDY_MUSIC = register("music.giant_teddy");
    public static final DeferredHolder<SoundEvent, SoundEvent> SHADOW_FROG_MUSIC = register("music.shadow_frog");

    /** Sonidos únicos de peluche del Osito de Tomper. */
    public static final DeferredHolder<SoundEvent, SoundEvent> TOMPER_BEAR_AMBIENT = register("entity.tomper_bear.ambient");
    public static final DeferredHolder<SoundEvent, SoundEvent> TOMPER_BEAR_HURT = register("entity.tomper_bear.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> TOMPER_BEAR_CHEER = register("entity.tomper_bear.cheer");

    private static DeferredHolder<SoundEvent, SoundEvent> register(String name) {
        return SOUND_EVENTS.register(name, () -> SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, name)));
    }
}
