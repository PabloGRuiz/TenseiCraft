package com.pablo.tenseicraft.client.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.client.gui.IntroCinematicScreen;
import com.pablo.tenseicraft.entities.ErikaEntity;
import com.pablo.tenseicraft.entities.GiantTeddyBearEntity;
import com.pablo.tenseicraft.entities.ShadowFrogBossEntity;
import com.pablo.tenseicraft.entities.WindMasterBossEntity;
import com.pablo.tenseicraft.init.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import javax.annotation.Nullable;

/**
 * Música propia del mod: el tema de la cinemática inicial y los de los duelos contra Erika, Kaelen y las invocaciones
 * de los Patronos (la sombra de Croaky y el Teddy Bear gigante de Tomper).
 * Mientras suena alguna, la música ambiental de Minecraft se calla.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID, value = Dist.CLIENT)
public final class TenseiMusicClient {

    /** Volumen bajo la voz de la intro y durante el despertar del alma, que también tiene voz. */
    private static final float INTRO_UNDER_VOICE = 0.9F;
    private static final float INTRO_AFTER = 0.9F;

    @Nullable private static Track intro;
    /** Tema de la intro en bucle y más bajo, de fondo para los diálogos de los dioses en el Espacio Astral. */
    @Nullable private static Track astral;
    private static final float ASTRAL_VOLUME = 0.6F;
    @Nullable private static Track erika;
    @Nullable private static Track kaelen;
    /** 0 = sin duelo, 1 = primer duelo, 2 = revancha (intro), 3 = revancha (bucle). */
    private static int kaelenStage;
    /** Jefe especial cercano (pruebas de los Patronos). */
    @Nullable private static Track boss;
    @Nullable private static SoundEvent bossTheme;

    private TenseiMusicClient() {
    }

    /** La llama la pantalla de la cinemática al abrirse. */
    public static void startIntro() {
        Minecraft mc = Minecraft.getInstance();
        if (intro != null) intro.fadeOut(0.05F);
        intro = new Track(ModSounds.INTRO_MUSIC.get(), false, INTRO_UNDER_VOICE, 0.08F);
        mc.getSoundManager().play(intro);
    }

    /**
     * La llama la cinemática al cerrarse. Si terminó sola, la canción sigue hasta su final natural
     * (acompaña el despertar del alma); si el jugador la saltó con ESC, se apaga con un fundido.
     */
    public static void introClosed(boolean skipped) {
        if (intro == null) return;
        if (skipped) intro.fadeOut(0.03F);
        else intro.target = INTRO_AFTER;
    }

    /** La llama {@code AstralDialogueScreen} al abrirse. */
    public static void startAstralTheme() {
        if (playing(astral)) {
            astral.fading = false; // se reabrió un diálogo mientras se apagaba el anterior
            return;
        }
        if (playing(intro)) intro.fadeOut(0.05F);
        astral = new Track(ModSounds.INTRO_MUSIC.get(), true, ASTRAL_VOLUME, 0.03F);
        Minecraft.getInstance().getSoundManager().play(astral);
    }

    /** La llama {@code AstralDialogueScreen} al cerrarse: fundido de salida suave. */
    public static void stopAstralTheme() {
        if (astral != null) astral.fadeOut(0.03F);
    }

    private static boolean playing(@Nullable Track t) {
        return t != null && !t.isStopped() && Minecraft.getInstance().getSoundManager().isActive(t);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            if (intro != null && !(mc.screen instanceof IntroCinematicScreen)) {
                mc.getSoundManager().stop(intro);
                intro = null;
            }
            if (astral != null) {
                mc.getSoundManager().stop(astral);
                astral = null;
            }
            if (erika != null) {
                mc.getSoundManager().stop(erika);
                erika = null;
            }
            if (kaelen != null) {
                mc.getSoundManager().stop(kaelen);
                kaelen = null;
            }
            kaelenStage = 0;
            if (boss != null) {
                mc.getSoundManager().stop(boss);
                boss = null;
            }
            bossTheme = null;
            return;
        }

        // Duelo contra Erika: desde que corta el paso hasta que termina el combate
        int myId = mc.player.getId();
        boolean dueling = mc.player.isAlive() && !mc.level.getEntitiesOfClass(ErikaEntity.class,
                mc.player.getBoundingBox().inflate(64.0D),
                e -> e.isAlive() && e.isDueling() && e.getDuelTargetEntityId() == myId).isEmpty();
        if (dueling) {
            if (!playing(erika)) {
                erika = new Track(ModSounds.ERIKA_DUEL_MUSIC.get(), true, 1.0F, 0.04F);
                mc.getSoundManager().play(erika);
            } else if (erika.fading) {
                // Volvió a empezar un duelo mientras se apagaba el anterior
                erika.fading = false;
            }
            if (playing(intro)) intro.fadeOut(0.05F);
        } else if (erika != null) {
            if (playing(erika)) erika.fadeOut(0.02F);
            else erika = null;
        }
        tickKaelen(mc);
        tickBoss(mc);
        if (intro != null && !playing(intro)) intro = null;
        if (astral != null && !playing(astral)) astral = null;

        if (playing(intro) || playing(astral) || playing(erika) || playing(kaelen) || playing(boss)) mc.getMusicManager().stopPlaying();
    }

    /**
     * Duelo contra Kaelen: suena mientras su forma de combate siga en pie cerca.
     * La revancha empoderada toca una intro una sola vez y después su bucle.
     */
    private static void tickKaelen(Minecraft mc) {
        WindMasterBossEntity boss = null;
        if (mc.player.isAlive()) {
            for (WindMasterBossEntity e : mc.level.getEntitiesOfClass(WindMasterBossEntity.class,
                    mc.player.getBoundingBox().inflate(48.0D), e -> e.isAlive())) {
                boss = e;
                break;
            }
        }
        if (boss == null) {
            if (kaelen != null) {
                if (playing(kaelen)) kaelen.fadeOut(0.02F);
                else kaelen = null;
            }
            kaelenStage = 0;
            return;
        }
        int wanted = boss.isEmpowered() ? 2 : 1;
        if (kaelenStage == 3 && wanted == 2) wanted = 3;
        if (wanted != kaelenStage || !playing(kaelen)) {
            if (kaelenStage == 2 && wanted == 2 && kaelen != null && !playing(kaelen)) {
                wanted = 3; // terminó la intro: entra el bucle sin fundido
            }
            if (wanted != kaelenStage || !playing(kaelen)) {
                if (kaelen != null && playing(kaelen)) kaelen.fadeOut(0.05F);
                kaelen = switch (wanted) {
                    case 1 -> new Track(ModSounds.KAELEN_DUEL_MUSIC.get(), true, 1.0F, 0.04F);
                    case 2 -> new Track(ModSounds.KAELEN_TEMPEST_INTRO.get(), false, 1.0F, 0.04F);
                    default -> new Track(ModSounds.KAELEN_TEMPEST_MUSIC.get(), true, 1.0F, 1.0F);
                };
                kaelenStage = wanted;
                mc.getSoundManager().play(kaelen);
            }
        } else if (kaelen.fading) {
            kaelen.fading = false;
        }
        if (playing(intro)) intro.fadeOut(0.05F);
        if (playing(erika)) erika.fadeOut(0.05F);
    }

    /** Tema del jefe vivo más relevante cerca del jugador, o null. */
    @Nullable
    private static SoundEvent nearbyBossTheme(Minecraft mc) {
        if (!mc.player.isAlive()) return null;
        AABB area = mc.player.getBoundingBox().inflate(64.0D);
        if (!mc.level.getEntitiesOfClass(GiantTeddyBearEntity.class, area, LivingEntity::isAlive).isEmpty()) {
            return ModSounds.GIANT_TEDDY_MUSIC.get();
        }
        if (!mc.level.getEntitiesOfClass(ShadowFrogBossEntity.class, area, LivingEntity::isAlive).isEmpty()) {
            return ModSounds.SHADOW_FROG_MUSIC.get();
        }
        return null;
    }

    private static void tickBoss(Minecraft mc) {
        SoundEvent wanted = nearbyBossTheme(mc);
        if (wanted == null) {
            if (boss != null) {
                if (playing(boss)) boss.fadeOut(0.02F);
                else boss = null;
            }
            bossTheme = null;
            return;
        }
        if (wanted != bossTheme || !playing(boss)) {
            if (playing(boss)) boss.fadeOut(0.05F);
            boss = new Track(wanted, true, 1.0F, 0.04F);
            bossTheme = wanted;
            mc.getSoundManager().play(boss);
        }
        if (playing(intro)) intro.fadeOut(0.05F);
    }

    /** Pista sin posición en el canal de Música, con fundidos de entrada y salida. */
    private static final class Track extends AbstractTickableSoundInstance {
        float target;
        private final float fadeInStep;
        private float fadeOutStep = 0.03F;
        boolean fading;

        Track(SoundEvent sound, boolean loop, float target, float fadeInStep) {
            super(sound, SoundSource.MUSIC, SoundInstance.createUnseededRandom());
            this.looping = loop;
            this.delay = 0;
            this.volume = 0.01F;
            this.target = target;
            this.fadeInStep = fadeInStep;
            this.attenuation = Attenuation.NONE;
            this.relative = true;
        }

        void fadeOut(float step) {
            fading = true;
            fadeOutStep = step;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            if (fading) {
                volume -= fadeOutStep;
                if (volume <= 0.0F) {
                    volume = 0.0F;
                    stop();
                }
                return;
            }
            if (volume < target) volume = Math.min(target, volume + fadeInStep);
            else if (volume > target) volume = Math.max(target, volume - 0.02F);
        }
    }
}
