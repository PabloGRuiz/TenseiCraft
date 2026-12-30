package com.pablo.tenseicraft.entities;

/**
 * Lo que necesita el modelo del Osito de Peluche para animarse: lo comparten el osito compañero
 * ({@link TomperBearEntity}) y el Teddy Bear gigante de la prueba de Tomper ({@link GiantTeddyBearEntity}).
 */
public interface TeddyAnimated {

    boolean isFlailing();

    boolean isBuffing();

    int getPunchTicks();

    int getPunchHand();

    /** Sentado descansando (solo el osito compañero). */
    default boolean isTeddySitting() {
        return false;
    }
}
