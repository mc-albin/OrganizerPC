package com.diosesmon.organizerpc.core;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Borde propio con nombre (por ejemplo «Equipo 1»): los Pokémon que marques llevan un borde de su color en la PC.
 * Sirve para saber de un vistazo qué Pokémon son de cada equipo.
 */
public final class MarkBorder {
    public String id;
    public String name;
    public int color;
    /** Se ve en la PC (No = guardado pero oculto). */
    public boolean on = true;
    public final Set<UUID> members = new LinkedHashSet<>();

    public MarkBorder(String id, String name, int color) {
        this.id = id;
        this.name = name;
        this.color = color;
    }
}
