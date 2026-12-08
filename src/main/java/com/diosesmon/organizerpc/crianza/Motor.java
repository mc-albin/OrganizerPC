package com.diosesmon.organizerpc.crianza;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Motor de crianza (motor.js de la página). Regla del servidor:
 * hijo = (IV que AMBOS padres tienen con el mismo valor) + (IV del brazal del padre A) + (IV del brazal del padre B).
 * Para fabricar S: padre A = S sin x (brazal de y), padre B = S sin y (brazal de x). En cada cruce A = macho, B = hembra.
 */
public final class Motor {
    /** Un lugar del árbol. */
    public static final class TNode {
        public int id;
        public List<Integer> set;
        public int brazal = -1;
        public char gender;
        public TNode parent;
        public final List<TNode> kids = new ArrayList<>();
        public boolean own, stockOwn, sp;
        public char ownG;
        public int viaA = -1, viaB = -1;
        public List<Integer> keep = new ArrayList<>();
        /** Guía de tu hembra: 'G' o 'D' en un cruce, 'd' Ditto y 'm' tu macho de la línea en un lugar (ver PlanCria.Nodo.guia). */
        public char guia;
    }

    private Motor() {
    }

    /**
     * Arma la cadena. plan: camino (r, rA, rB…) → «x,y» (qué dos IV se quitan) o «M»/«F» (ahí va un Pokémon tuyo).
     * Sin plan en un lugar se quitan los dos últimos del orden.
     */
    public static TNode buildChain(List<Integer> set, Map<String, String> plan) {
        int[] id = {0};
        TNode r = build(set, "r", plan, id);
        TNode n = r;
        r.sp = true;
        // En un cruce con Ditto la línea sigue por el macho, que no es tu hembra: ahí se corta
        while (!n.kids.isEmpty() && n.guia != 'D') {
            n = n.kids.get(1);
            n.sp = true;
        }
        return r;
    }

    private static TNode build(List<Integer> S, String cam, Map<String, String> plan, int[] id) {
        TNode n = new TNode();
        n.id = id[0]++;
        n.set = S;
        String g = plan == null ? null : plan.get(cam);
        if ("G".equals(g) || "D".equals(g)) return guia(n, g.charAt(0), cam, plan, id);
        if (S.isEmpty()) return n;
        if (S.size() == 1) {
            n.brazal = S.get(0);
            return n;
        }
        String p = plan == null ? null : plan.get(cam);
        if ("M".equals(p) || "F".equals(p)) {
            n.own = true;
            n.ownG = p.charAt(0);
            n.stockOwn = true;
            return n;
        }
        int x, y;
        if (p != null) {
            String[] xy = p.split(",");
            x = Integer.parseInt(xy[0]);
            y = Integer.parseInt(xy[1]);
        } else {
            x = S.get(S.size() - 1);
            y = S.get(S.size() - 2);
        }
        List<Integer> sa = new ArrayList<>(), sb = new ArrayList<>(), keep = new ArrayList<>();
        for (int s : S) {
            if (s != x) sa.add(s);
            if (s != y) sb.add(s);
            if (s != x && s != y) keep.add(s);
        }
        TNode A = build(sa, cam + "A", plan, id);
        A.brazal = y;
        TNode B = build(sb, cam + "B", plan, id);
        B.brazal = x;
        A.gender = 'M';
        B.gender = 'F';
        A.parent = n;
        B.parent = n;
        n.kids.add(A);
        n.kids.add(B);
        n.keep = keep;
        n.viaA = y;
        n.viaB = x;
        return n;
    }

    /**
     * La guía de tu hembra. G: macho de campo con el IV (A, brazal) y tu hembra sin IV (B, que puede salir de un D).
     * D: tu macho de la línea (A, con el IV si lo hay) y un Ditto sin 31 (B); la cría es de la especie del macho.
     */
    private static TNode guia(TNode n, char tipo, String cam, Map<String, String> plan, int[] id) {
        n.guia = tipo;
        TNode A = new TNode();
        A.id = id[0]++;
        A.set = new ArrayList<>(n.set);
        A.brazal = n.set.isEmpty() ? -1 : n.set.get(0);
        if (tipo == 'D') A.guia = 'm';
        TNode B;
        if (tipo == 'G') B = build(new ArrayList<>(), cam + "B", plan, id);
        else {
            B = new TNode();
            B.id = id[0]++;
            B.set = new ArrayList<>();
            B.guia = 'd';
        }
        B.brazal = -1;
        A.gender = 'M';
        B.gender = 'F';
        A.parent = n;
        B.parent = n;
        n.kids.add(A);
        n.kids.add(B);
        n.viaA = A.brazal;
        return n;
    }

    public static List<TNode> nodesOf(TNode n) {
        List<TNode> out = new ArrayList<>();
        nodesOf(n, out);
        return out;
    }

    private static void nodesOf(TNode n, List<TNode> out) {
        out.add(n);
        for (TNode k : n.kids) nodesOf(k, out);
    }

    /** Cruces de abajo arriba. */
    public static List<TNode> crossesOf(TNode n) {
        List<TNode> out = new ArrayList<>();
        crossesOf(n, out);
        return out;
    }

    private static void crossesOf(TNode n, List<TNode> out) {
        for (TNode k : n.kids) crossesOf(k, out);
        if (!n.kids.isEmpty()) out.add(n);
    }

    /** Camino de cada lugar (r, rA, rB…), por id. */
    public static Map<Integer, String> caminos(TNode root) {
        Map<Integer, String> out = new java.util.HashMap<>();
        caminos(root, "r", out);
        return out;
    }

    private static void caminos(TNode n, String cam, Map<Integer, String> out) {
        out.put(n.id, cam);
        for (int i = 0; i < n.kids.size(); i++) caminos(n.kids.get(i), cam + (i == 0 ? "A" : "B"), out);
    }

    /** Sexo de un lugar en el árbol: tu línea siempre hembra; en cada cruce el primero macho y el segundo hembra. */
    public static char sexoLugar(TNode n) {
        if (n.sp) return 'F';
        if (n.parent == null) return 'F';
        return n.parent.kids.get(0) == n ? 'M' : 'F';
    }
}
