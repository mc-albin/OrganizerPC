package com.diosesmon.organizerpc.crianza;

/** Las 6 estadísticas en el orden de la página: PS, Ataque, Defensa, Ataque Especial, Defensa Especial, Velocidad. */
public final class Stats {
    public static final int N = 6;
    public static final String[] NAME = {"PS", "Ataque", "Defensa", "Ataque Especial", "Defensa Especial", "Velocidad"};
    public static final String[] ABR = {"PS", "ATQ", "DEF", "ATQ.E", "DEF.E", "VEL"};
    public static final int PS = 0, ATQ = 1, DEF = 2, ATQE = 3, DEFE = 4, VEL = 5;

    private Stats() {
    }

    public static int index(String name) {
        for (int i = 0; i < N; i++) if (NAME[i].equals(name)) return i;
        return -1;
    }
}
