package com.diosesmon.organizerpc.crianza;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Parejas elegidas de tu PC para una crianza, con su avance (lo mismo que la página guarda en crianza:pcplan).
 * La cadena queda fija aunque tu stock cambie: {@link #fijo} guarda su forma.
 */
public final class PlanCria {
    /** Un lugar de la cadena: sus IV, su padre, sus dos hijos (A macho, B hembra), si es tu línea y su sexo. */
    public static final class Nodo {
        public int id;
        public List<Integer> set = new ArrayList<>();
        public Integer padre;
        public List<Integer> hijos = new ArrayList<>();
        public boolean sp;
        public String g;
        /**
         * Pasos de la guía, para sacar tu hembra de la línea sin tener una: en un cruce, «G» (macho de campo con el IV
         * y tu hembra sin IV) o «D» (tu macho de la línea con un Ditto); en un lugar, «ditto» (cualquier Ditto sin 31,
         * no hace falta tenerlo) o «macho» (tu macho de la línea).
         */
        public String guia;
    }

    /** Lo que se sabe de un Pokémon usado: especie, nombre, sexo y, si nació en la crianza, sus IV. */
    public static final class Info {
        public int dex;
        public String n = "";
        public char g = '?';
        public int[] iv;

        public Info() {
        }

        public Info(int dex, String n, char g, int[] iv) {
            this.dex = dex;
            this.n = n;
            this.g = g;
            this.iv = iv;
        }
    }

    public int v = Crianzas.PLAN_V;
    public String id = "";
    public String nombre = "";
    public int dex;
    public String color = "#FF6FB5";
    public String creado = "";
    public String clave = "";
    /** Valor de cada estadística de la cadena (índice → 31 o 0). */
    public Map<Integer, Integer> val = new LinkedHashMap<>();
    public List<Nodo> nodos = new ArrayList<>();
    /** Lugar → Pokémon (UUID). */
    public Map<Integer, String> asig = new HashMap<>();
    public Map<String, Info> info = new HashMap<>();
    /** Sexo que va cada Pokémon en su lugar ('M'/'F'). */
    public Map<String, String> genero = new HashMap<>();
    /** Pokémon a los que hay que pagarles el cambio de sexo. */
    public Set<String> cambio = new LinkedHashSet<>();
    public Set<Integer> faltan = new LinkedHashSet<>();
    public Set<Integer> hecho = new LinkedHashSet<>();
    /** Cruces cuya cría nació con los padres ya en la guardería: nunca se deshacen aunque los padres vuelvan. */
    public Set<Integer> conf = new LinkedHashSet<>();
    /** Cruce → desde cuándo se está criando. */
    public Map<Integer, String> criando = new HashMap<>();
    public Set<Integer> evo = new LinkedHashSet<>();
    public Set<Integer> malSexo = new LinkedHashSet<>();
    /** Cruce → por qué la cría que nació no sirve (shiny, castrada, otro tamaño u otra especie). */
    public Map<Integer, String> malCria = new HashMap<>();
    /** Cruce → cría shiny que nació en él y espera que decidas: usarla o repetir el paso. */
    public Map<Integer, String> shiny = new HashMap<>();
    /** Pokémon que ya estaban (primeros 8 caracteres del UUID). */
    public Set<String> vistos = new LinkedHashSet<>();
    public String fin;
    /** Forma de la cadena: camino (r, rA, rB…) → «x,y» (IV que se quitan) o «M»/«F» (un Pokémon tuyo). */
    public Map<String, String> fijo = new LinkedHashMap<>();

    public Nodo nodo(Integer id) {
        if (id == null) return null;
        for (Nodo n : nodos) if (n.id == id) return n;
        return null;
    }

    public boolean esDitto(Integer id) {
        Nodo n = nodo(id);
        return n != null && "ditto".equals(n.guia);
    }

    /** Un lugar de la guía (su cruce es G o D). */
    public boolean enGuia(Integer id) {
        Nodo n = nodo(id);
        Nodo pd = n == null ? null : nodo(n.padre);
        return pd != null && pd.guia != null;
    }

    public Nodo raiz() {
        for (Nodo n : nodos) if (n.padre == null) return n;
        return null;
    }

    public int val(int s) {
        Integer x = val.get(s);
        return x == null ? 31 : x;
    }

    /** Arregla lo que Gson deja en null al leer un guardado viejo. */
    public void normalize() {
        if (val == null) val = new LinkedHashMap<>();
        if (nodos == null) nodos = new ArrayList<>();
        if (asig == null) asig = new HashMap<>();
        if (info == null) info = new HashMap<>();
        if (genero == null) genero = new HashMap<>();
        if (cambio == null) cambio = new LinkedHashSet<>();
        if (faltan == null) faltan = new LinkedHashSet<>();
        if (hecho == null) hecho = new LinkedHashSet<>();
        if (conf == null) conf = new LinkedHashSet<>();
        if (criando == null) criando = new HashMap<>();
        if (evo == null) evo = new LinkedHashSet<>();
        if (malSexo == null) malSexo = new LinkedHashSet<>();
        if (malCria == null) malCria = new HashMap<>();
        if (shiny == null) shiny = new HashMap<>();
        if (vistos == null) vistos = new LinkedHashSet<>();
        if (fijo == null) fijo = new LinkedHashMap<>();
        for (Nodo n : nodos) {
            if (n.set == null) n.set = new ArrayList<>();
            if (n.hijos == null) n.hijos = new ArrayList<>();
        }
    }
}
