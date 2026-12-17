package com.pablo.tenseicraft.client.map;

import com.pablo.tenseicraft.network.SyncVoidInvasionsPayload;

import java.util.List;

/**
 * Copia en el cliente de las Invasiones del Vacío de la dimensión actual (sincronizada por
 * {@link SyncVoidInvasionsPayload}). Se vacía al desconectarse (ver {@link WorldMapCache}).
 */
public final class ClientVoidInvasions {

    private static volatile List<SyncVoidInvasionsPayload.Entry> entries = List.of();

    private ClientVoidInvasions() {}

    public static void set(List<SyncVoidInvasionsPayload.Entry> list) {
        entries = (list == null) ? List.of() : List.copyOf(list);
    }

    public static List<SyncVoidInvasionsPayload.Entry> get() {
        return entries;
    }

    public static boolean isEmpty() {
        return entries.isEmpty();
    }

    public static void clear() {
        entries = List.of();
    }

    /** Color de zona: carmesí si está activa (atacando), púrpura si espera la llegada del jugador. */
    public static int zoneColorRgb(SyncVoidInvasionsPayload.Entry e) {
        return e.isActive() ? 0xE0163C : 0x9B30FF;
    }
}
