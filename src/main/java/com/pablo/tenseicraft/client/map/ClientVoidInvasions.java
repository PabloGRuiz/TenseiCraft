package com.pablo.tenseicraft.client.map;

import com.pablo.tenseicraft.network.SyncVoidInvasionsPayload;
import com.pablo.tenseicraft.ui.UiCategory;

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

    /** Color de zona en la familia DANGER (rojo brillante si está activa, rojo más oscuro si espera llegada). */
    public static int zoneColorRgb(SyncVoidInvasionsPayload.Entry e) {
        int dangerRgb = UiCategory.DANGER.color & 0xFFFFFF;
        return e.isActive() ? dangerRgb : 0xB82838;
    }
}
