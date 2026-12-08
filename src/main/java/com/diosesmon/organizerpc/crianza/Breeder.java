package com.diosesmon.organizerpc.crianza;

import java.util.List;

/**
 * Un Pokémon del stock de la PC (lo mismo que una línea de breeders.txt para la página).
 *
 * @param id    UUID en texto
 * @param g     'M' macho, 'F' hembra, 'X' sin sexo, '?' desconocido
 * @param eg    grupos huevo (nombres de la wiki)
 * @param iv    los 6 IV
 * @param lugar «Caja 3 #12» o «Equipo #2»
 * @param t     'B' breeder, 'U' muy raro apagado (solo hembra de tu línea), 'S' solo para seguir la crianza
 * @param why   por qué no es breeder: 'h' shiny, 'c' castrado, 't' tamaño; 0 si es por otra cosa o sí lo es
 */
public record Breeder(String id, int dex, String n, char g, List<String> eg, int[] iv, String lugar, char t, char why) {
    public Breeder(String id, int dex, String n, char g, List<String> eg, int[] iv, String lugar, char t) {
        this(id, dex, n, g, eg, iv, lugar, t, (char) 0);
    }

    /** IV buenos de verdad: cuántos de los 6 están en 31 o en 0. */
    public int ivTotales() {
        int c = 0;
        for (int v : iv) if (v == 31 || v == 0) c++;
        return c;
    }

    public int count31() {
        int c = 0;
        for (int v : iv) if (v == 31) c++;
        return c;
    }
}
