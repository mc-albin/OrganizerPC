package com.diosesmon.organizerpc.crianza;

/**
 * Huevo de la guardería visto en tu equipo o tu PC: lo que traerá la cría al nacer (especie, IVs, sexo forzado, shiny).
 * Solo sirve para confirmar que la cría que llega es la de ese huevo. Nunca se muestra en el mod.
 */
public final class Huevo {
    /** Número de la Pokédex de la cría. */
    public int dex;
    /** IVs en el orden PS, ATQ, DEF, ATQ.E, DEF.E, VEL. */
    public int[] iv;
    /** Sexo forzado: 'M', 'F' o 0 si nace al azar. */
    public char g;
    public boolean shiny;
    /** Cuándo se vio por primera vez (ms). */
    public long visto;

    public Huevo() {
    }

    public Huevo(int dex, int[] iv, char g, boolean shiny, long visto) {
        this.dex = dex;
        this.iv = iv;
        this.g = g;
        this.shiny = shiny;
        this.visto = visto;
    }

    /** ¿Esta cría salió de este huevo? */
    public boolean encaja(Breeder x) {
        if (x.dex() != dex || iv == null || x.iv() == null || iv.length != 6) return false;
        for (int i = 0; i < 6; i++) if (x.iv()[i] != iv[i]) return false;
        return g == 0 || x.g() == g;
    }
}
