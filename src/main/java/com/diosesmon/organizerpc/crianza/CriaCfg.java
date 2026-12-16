package com.diosesmon.organizerpc.crianza;

import java.util.ArrayList;
import java.util.List;

/** Lo que eliges en «Planificar crianza» para una crianza (lo mismo que guarda la página en crianza:cfg). */
public final class CriaCfg {
    /** De dónde viene tu Pokémon cuando la cadena usa otro: un bebé, un evolucionado o el par Nidoran/Volbeat. */
    public static final class From {
        /** «evo» evolucionado; «» bebé. */
        public String t = "";
        public int id;
        public String n = "";
        public String how = "";
        /** Sexo que debe tener la cría final para evolucionar ('M', 'F' o vacío). */
        public String g = "";
        /** Par macho/hembra (Nidoran, Volbeat/Illumise). */
        public boolean tw;
    }

    public String id = "a";
    public String spName = "";
    public int spId;
    public From spFrom;
    public int n = 3;
    /** Espacio Raro: Velocidad y el ataque que no usas van en 0. */
    public boolean rare;
    /** Espacio Raro: el ataque que usas (Stats.ATQ o Stats.ATQE); -1 sin elegir. */
    public int atkUsed = -1;
    /** Valor de cada estadística: 31, 0 o null si no va. */
    public Integer[] val = new Integer[6];
    public List<Integer> ord = new ArrayList<>(List.of(0, 1, 2, 3, 4, 5));
    /** IV de tu hembra: spStat es el último; spMas los demás. -1 sin marcar. */
    public int spStat = -1;
    public List<Integer> spMas = new ArrayList<>();
    /** Hembra elegida a mano (UUID), «*» IV a mano, null automática. */
    public String hembraFija;
    /** Paso del asistente (0 Pokémon … 4 Resultado) y hasta dónde llegaste. */
    public int step;
    public int reach;
    /** Color que eligió el jugador para sus parejas («#RRGGBB»); vacío = el de su puesto. */
    public String color = "";
    /** Solo Pokémon de un grupo huevo de tu Pokémon (sin puentes por otros grupos). */
    public boolean soloGrupo;

    /** Estadísticas elegidas en orden: los IV de tu hembra van al final (su IV principal, el último). */
    public List<Integer> picked() {
        List<Integer> p = new ArrayList<>();
        for (int s : ord) if (val[s] != null) p.add(s);
        if (spStat < 0 || !p.contains(spStat)) return p;
        List<Integer> out = new ArrayList<>();
        for (int s : p) if (spMas.contains(s)) out.add(s);
        for (int s : p) if (s != spStat && !out.contains(s)) out.add(s);
        out.add(spStat);
        return out;
    }

    public List<Integer> spSet() {
        List<Integer> out = new ArrayList<>();
        if (spStat < 0) return out;
        out.addAll(spMas);
        out.add(spStat);
        return out;
    }

    public String sn() {
        return spName.isBlank() ? "tu Pokémon" : spName.trim();
    }

    /** Ajusta lo que quedó fuera de lugar (como render() de la página al principio). */
    public void normalize() {
        if (val == null || val.length != 6) val = new Integer[6];
        if (ord == null || ord.size() != 6) ord = new ArrayList<>(List.of(0, 1, 2, 3, 4, 5));
        if (spMas == null) spMas = new ArrayList<>();
        if (color == null) color = "";
        if (spStat >= 0 && val[spStat] == null) spStat = -1;
        if (spStat < 0) spMas.clear();
        else spMas.removeIf(s -> s == spStat || val[s] == null);
        while (spStat >= 0 && spMas.size() > Math.max(0, n - 2)) spMas.remove(spMas.size() - 1);
        if (rare) {
            if (val[Stats.VEL] != null && val[Stats.VEL] == 31) val[Stats.VEL] = 0;
            if (atkUsed >= 0) {
                int un = atkUsed == Stats.ATQ ? Stats.ATQE : Stats.ATQ;
                if (val[un] != null && val[un] == 31) val[un] = 0;
            }
        }
    }

    public CriaCfg copyEmpty(String newId) {
        CriaCfg c = new CriaCfg();
        c.id = newId;
        return c;
    }
}
