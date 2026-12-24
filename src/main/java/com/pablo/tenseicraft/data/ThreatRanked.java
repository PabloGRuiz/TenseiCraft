package com.pablo.tenseicraft.data;

/**
 * Entidad de TenseiCraft que declara su propio Rango de Amenaza.
 *
 * Es la única fuente de verdad para ese mob: el nombre, la barra de jefe, Jade, el botín y la XP leen este valor.
 * El método tiene que dar el mismo resultado en cliente y servidor, así que solo debe usar datos sincronizados
 * (entityData o attachments).
 */
public interface ThreatRanked {
    ThreatLevel getThreatRank();
}
