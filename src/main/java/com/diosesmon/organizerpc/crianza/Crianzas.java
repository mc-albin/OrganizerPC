package com.diosesmon.organizerpc.crianza;

import com.diosesmon.organizerpc.crianza.Motor.TNode;
import com.diosesmon.organizerpc.crianza.PlanCria.Info;
import com.diosesmon.organizerpc.crianza.PlanCria.Nodo;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Crianzas con parejas de tu PC: la lógica de crianza-pc.js de la página, hecha para el mod.
 * <ol>
 *   <li>{@link #planPC()}: la mejor cadena con tus Pokémon de verdad (de arriba abajo, cada Pokémon una sola vez).</li>
 *   <li>{@link #crearPlan(boolean)}: cada lugar recibe un Pokémon concreto; la cadena queda fija.</li>
 *   <li>{@link #seguirPlanes()}: con cada cambio de la PC, qué se está criando, qué nació y qué sigue.</li>
 * </ol>
 * Independiente de Minecraft: el mod le pasa el stock ({@link #setStock}).
 */
public final class Crianzas {
    public static final int PLAN_V = 3;
    public static final int MAX_SLOTS = 8;
    public static final String[] COLORES = {"#FF6FB5", "#3DD6E0", "#FFC857", "#4CD07D", "#B07CFF", "#FF9F43", "#5AA9FF", "#FF5C5C",
            "#2EC4B6", "#E9A6FF"};
    /** Cada brazal y cada cambio de sexo cuestan 500 en el servidor. */
    public static final int PRECIO = 500;

    public final List<CriaCfg> slots = new ArrayList<>();
    public String slot = "a";
    public final Map<String, PlanCria> planes = new LinkedHashMap<>();

    // Stock de la PC (no se guarda)
    private List<Breeder> stock = null;
    private final Map<String, Breeder> porId = new HashMap<>();
    /** Todos los Pokémon que existen: equipo y TODAS las cajas, también las bloqueadas. */
    private Set<String> presentes = new HashSet<>();
    private int stockVer;
    /**
     * Desde cuándo está cada Pokémon (8 primeros caracteres del UUID → milisegundos), en tu PC o tu equipo.
     * Una cría solo cuenta si apareció después de que sus padres se fueron a la guardería.
     */
    public final Map<String, Long> desde = new HashMap<>();
    /** false hasta la primera lectura: los que ya tenías cuentan como de siempre (0). */
    public boolean desdeIniciado;
    /**
     * Huevos de la guardería vistos (8 primeros caracteres del UUID del huevo → lo que trae). Solo para confirmar
     * que una cría es la buena: especie, IVs y sexo forzado. Nunca se muestra.
     */
    public final Map<String, Huevo> huevos = new HashMap<>();
    /** Huevos que siguen sin nacer en tu equipo o tu PC (en la última lectura). */
    private final Set<String> huevosAhora = new HashSet<>();
    /** Un huevo visto hace más de esto ya no se usa para confirmar. */
    static final long HUEVO_MS = 3L * 24 * 3600 * 1000;
    /** Avisa cuando termina una crianza (nombre). */
    public Consumer<String> onTerminada = n -> {
    };

    // ------------------------------------------------------------------ crianzas (slots)

    public CriaCfg cfg() {
        for (CriaCfg c : slots) if (c.id.equals(slot)) return c;
        CriaCfg c = new CriaCfg();
        c.id = slot;
        slots.add(0, c);
        return c;
    }

    public CriaCfg cfg(String id) {
        for (CriaCfg c : slots) if (c.id.equals(id)) return c;
        return null;
    }

    private int prioridad(String id) {
        for (int i = 0; i < slots.size(); i++) if (slots.get(i).id.equals(id)) return i;
        return 1_000_000_000;
    }

    // ------------------------------------------------------------------ stock

    public void setStock(List<Breeder> lista, Set<String> todos) {
        stock = List.copyOf(lista);
        porId.clear();
        for (Breeder b : stock) porId.put(b.id(), b);
        presentes = new HashSet<>(todos);
        for (Breeder b : stock) presentes.add(b.id());
        long ahora = desdeIniciado ? System.currentTimeMillis() : 0L;
        for (String id : presentes) desde.putIfAbsent(corto(id), ahora);
        desdeIniciado = true;
        stockVer++;
    }

    /** Huevos que hay ahora en tu equipo o tu PC. Los que nacieron se guardan hasta que su cría se use. */
    public void verHuevos(Map<String, Huevo> ahora) {
        long t = System.currentTimeMillis();
        huevosAhora.clear();
        for (String k : ahora.keySet()) huevosAhora.add(corto(k));
        for (var e : ahora.entrySet()) {
            Huevo h = e.getValue();
            if (h == null || h.iv == null || h.iv.length != 6) continue;
            if (!huevos.containsKey(corto(e.getKey()))) {
                h.visto = t;
                huevos.put(corto(e.getKey()), h);
            }
        }
        huevos.values().removeIf(h -> t - h.visto > HUEVO_MS);
    }

    /**
     * ¿Cuadra la cría con un huevo de esa familia visto desde que los padres se fueron a la guardería?
     * Sin huevos vistos de esa familia no se puede confirmar y vale. Con huevos vistos, tiene que salir de uno.
     */
    private String huevoDe(PlanCria p, Nodo c, Set<Integer> fam, Breeder x) {
        long desdeCria;
        try {
            desdeCria = Instant.parse(p.criando.get(c.id)).toEpochMilli() - 10L * 60 * 1000;
        } catch (Exception e) {
            return "";
        }
        boolean hay = false;
        for (var e : huevos.entrySet()) {
            Huevo h = e.getValue();
            if (h.visto < desdeCria || !fam.contains(h.dex)) continue;
            hay = true;
            if (h.encaja(x)) return e.getKey();
        }
        return hay ? null : "";
    }

    /**
     * ¿Queda sin nacer un huevo de esa familia puesto después de que los padres se fueron? Entonces la cría es la de
     * ese huevo y hay que esperarla. Si ya nacieron todos, la cría se confirma por sus IV y su sexo (como antes):
     * los datos del huevo nunca dejan sin tomar a la cría de verdad.
     */
    private boolean huevoPendiente(PlanCria p, Nodo c, Set<Integer> fam) {
        long desdeCria;
        try {
            desdeCria = Instant.parse(p.criando.get(c.id)).toEpochMilli() - 10L * 60 * 1000;
        } catch (Exception e) {
            return false;
        }
        for (var e : huevos.entrySet()) {
            Huevo h = e.getValue();
            if (h.visto >= desdeCria && fam.contains(h.dex) && huevosAhora.contains(e.getKey())) return true;
        }
        return false;
    }

    public boolean pcActivo() {
        return stock != null;
    }

    public List<Breeder> stock() {
        return stock == null ? List.of() : stock;
    }

    public Breeder breeder(String id) {
        return id == null ? null : porId.get(id);
    }

    public boolean presente(String id) {
        return id != null && presentes.contains(id);
    }

    public int stockVersion() {
        return stockVer;
    }

    private List<Breeder> pcLinea() {
        List<Breeder> out = new ArrayList<>();
        for (Breeder b : stock()) if (b.t() == 'B' || b.t() == 'U') out.add(b);
        return out;
    }

    public List<Breeder> pcBreeders() {
        List<Breeder> out = new ArrayList<>();
        for (Breeder b : stock()) if (b.t() == 'B') out.add(b);
        return out;
    }

    // ------------------------------------------------------------------ grupos huevo

    public List<String> grpSp() {
        int id = cfg().spId;
        return id != 0 ? Especies.huevosDe(id) : List.of();
    }

    public boolean cruza(List<String> eg) {
        List<String> g = grpSp();
        if (eg == null || eg.isEmpty() || g.isEmpty() || eg.contains("Ditto")) return true;
        for (String x : eg) if (g.contains(x)) return true;
        return false;
    }

    /** «Solo su grupo huevo»: con la opción puesta, solo Pokémon que comparten un grupo huevo con tu Pokémon. */
    private boolean grupoOk(Breeder b) {
        CriaCfg c = cfg();
        return c == null || !c.soloGrupo || sirveGrupo(b, grpSp());
    }

    static boolean sirveGrupo(Breeder b, List<String> gs) {
        if (gs.isEmpty()) return true;
        for (String g : b.eg()) if (gs.contains(g) || g.equals("Ditto")) return true;
        return false;
    }

    static List<String> egDe(Breeder b) {
        if (b == null) return List.of();
        return !b.eg().isEmpty() ? b.eg() : b.dex() != 0 ? Especies.huevosDe(b.dex()) : List.of();
    }

    static List<String> egDe(Info i) {
        return i == null || i.dex == 0 ? List.of() : Especies.huevosDe(i.dex);
    }

    static boolean compartenEg(List<String> a, List<String> b) {
        if (a == null || b == null || a.isEmpty() || b.isEmpty() || a.contains("Ditto") || b.contains("Ditto")) return true;
        for (String x : a) if (b.contains(x)) return true;
        return false;
    }

    private List<String> egInfo(String u) {
        Breeder b = porId.get(u);
        return b != null ? egDe(b) : null;
    }

    /** Grupos huevo de lo que sale de un lugar: su Pokémon o, si es un cruce, la especie de su madre. null = todavía no se sabe. */
    private List<String> egNodo(PlanCria p, int id) {
        Nodo n = p.nodo(id);
        if (n == null) return null;
        String u = p.asig.get(id);
        if (u != null) {
            List<String> eg = egInfo(u);
            if (eg == null) eg = egDe(p.info.get(u));
            return eg.isEmpty() ? null : eg;
        }
        if (n.sp) return Especies.huevosDe(p.dex);
        if (n.hijos.isEmpty()) return null;
        List<String> m = egNodo(p, n.hijos.get(1));
        return m != null && m.contains("Ditto") ? egNodo(p, n.hijos.get(0)) : m;
    }

    /** Con quién tiene que cruzar un lugar: su pareja y, si es la madre, también la pareja de su cría. */
    private List<List<String>> reqsLugar(PlanCria p, int id) {
        List<List<String>> out = new ArrayList<>();
        Nodo cur = p.nodo(id);
        while (cur != null && cur.padre != null) {
            Nodo pd = p.nodo(cur.padre);
            if (pd == null) break;
            int sib = pd.hijos.get(0) == cur.id ? pd.hijos.get(1) : pd.hijos.get(0);
            List<String> eg = egNodo(p, sib);
            if (eg != null) out.add(eg);
            if (pd.hijos.get(1) != cur.id) break;
            cur = pd;
        }
        return out;
    }

    private List<String> gruposPlan(PlanCria p) {
        return p.dex != 0 ? Especies.huevosDe(p.dex) : List.of();
    }

    private boolean encaja(PlanCria p, int id, Breeder b) {
        for (List<String> eg : reqsLugar(p, id)) if (!compartenEg(egDe(b), eg)) return false;
        return true;
    }

    private boolean encajaCria(PlanCria p, int id, Breeder b) {
        List<List<String>> r = reqsLugar(p, id);
        if (r.isEmpty()) r = List.of(gruposPlan(p));
        for (List<String> eg : r) if (!compartenEg(egDe(b), eg)) return false;
        return true;
    }

    // ------------------------------------------------------------------ planes vigentes y prioridad

    public boolean planVigente(String id, PlanCria p) {
        if (p == null) return false;
        CriaCfg c = cfg(id);
        return c != null && c.spId == p.dex;
    }

    public List<PlanCria> planesVigentes() {
        List<PlanCria> out = new ArrayList<>();
        for (var e : planes.entrySet()) if (planVigente(e.getKey(), e.getValue())) out.add(e.getValue());
        return out;
    }

    public PlanCria planAqui() {
        PlanCria p = planes.get(slot);
        return planVigente(slot, p) ? p : null;
    }

    private static Set<String> enCurso(PlanCria p) {
        Set<String> s = new HashSet<>();
        for (Nodo n : p.nodos) {
            String u = p.asig.get(n.id);
            if (u == null) continue;
            // Lo que se está criando, y las crías que ya salieron de un cruce hecho: son de esta crianza
            if (n.padre != null && (p.criando.containsKey(n.padre) || p.hecho.contains(n.padre))) s.add(u);
            else if (p.hecho.contains(n.id)) s.add(u);
        }
        return s;
    }

    /** La hembra elegida a mano por otra crianza; si las dos eligieron la misma, se la queda la de más arriba. */
    private boolean hembraDeOtra(CriaCfg c) {
        if (c.id.equals(slot) || c.hembraFija == null || "*".equals(c.hembraFija)) return false;
        CriaCfg yo = cfg();
        return !(yo != null && c.hembraFija.equals(yo.hembraFija) && slots.indexOf(yo) < slots.indexOf(c));
    }

    /** Sin armar el conjunto entero: se llama en cada candidata del armado. */
    private boolean usadoEnOtra(String id) {
        for (var e : planes.entrySet())
            if (!e.getKey().equals(slot) && e.getValue().asig.containsValue(id) && planVigente(e.getKey(), e.getValue())) return true;
        for (CriaCfg c : slots) if (hembraDeOtra(c) && c.hembraFija.equals(id)) return true;
        return false;
    }

    /** La guía de tu hembra (la página no la tiene: la prueba de paridad la apaga). */
    public static boolean guiaActiva = true;
    /**
     * Solo para la prueba de paridad: el motor tal cual la página, sin las reglas propias del mod (un 0 que no se pide
     * no cuenta como IV bueno, y la cadena quita los 0 lo antes posible).
     */
    public static boolean comoPagina;

    /** Pokémon que ya usan las otras crianzas: quedan bloqueados, ninguna otra crianza los toma. */
    private Set<String> usadosOtras() {
        Set<String> s = new HashSet<>();
        for (var e : planes.entrySet()) {
            if (e.getKey().equals(slot) || !planVigente(e.getKey(), e.getValue())) continue;
            s.addAll(e.getValue().asig.values());
        }
        // La hembra que eligió a mano otra crianza también es suya, aunque todavía no tenga parejas
        for (CriaCfg c : slots) if (hembraDeOtra(c)) s.add(c.hembraFija);
        return s;
    }

    /**
     * Un Pokémon puesto en dos crianzas (de antes del bloqueo): se queda en la que lo está criando o lo crió;
     * si no, en la de más prioridad. La otra lo suelta.
     */
    public boolean repartirPorPrioridad() {
        Set<String> tomados = new HashSet<>();
        boolean cambio = false;
        List<Map.Entry<String, PlanCria>> l = new ArrayList<>();
        for (var e : planes.entrySet()) if (planVigente(e.getKey(), e.getValue())) l.add(e);
        l.sort((a, b) -> Integer.compare(prioridad(a.getKey()), prioridad(b.getKey())));
        Map<String, PlanCria> duenio = new HashMap<>();
        for (var e : l) for (String u : enCurso(e.getValue())) duenio.putIfAbsent(u, e.getValue());
        for (var e : l) {
            PlanCria p = e.getValue();
            Set<String> vivo = enCurso(p);
            for (Nodo n : p.nodos) {
                String u = p.asig.get(n.id);
                PlanCria d = u == null ? null : duenio.get(u);
                if (u != null && (tomados.contains(u) || (d != null && d != p)) && !vivo.contains(u)) {
                    p.asig.remove(n.id);
                    p.faltan.add(n.id);
                    cambio = true;
                }
            }
            tomados.addAll(p.asig.values());
        }
        return cambio;
    }

    // ------------------------------------------------------------------ tu hembra

    public Set<Integer> familiaSp() {
        return Especies.familia(cfg().spId);
    }

    public String hembraFija() {
        String id = cfg().hembraFija;
        // Si otra crianza ya la usa, esta vuelve a la automática
        return id != null && porId.containsKey(id) && !usadoEnOtra(id) ? id : null;
    }

    public boolean hembraManual() {
        return cfg().spId != 0 && "*".equals(cfg().hembraFija);
    }

    /** Una hembra posible de tu línea y los IV de esta cadena que trae. */
    public record Hembra(Breeder b, List<Integer> set, boolean guia) {
        public Hembra(Breeder b, List<Integer> set) {
            this(b, set, false);
        }
    }

    /** Hembras de tu PC que pueden ser tu hembra: de la familia, hembra o sin sexo, sin tener ya todos los IV. */
    public List<Hembra> hembrasPC() {
        CriaCfg c = cfg();
        if (!pcActivo() || c.spId == 0) return List.of();
        Set<Integer> fam = familiaSp();
        List<Integer> ps = c.picked();
        List<Hembra> out = new ArrayList<>();
        Set<String> otras = usadosOtras();
        for (Breeder b : pcLinea()) {
            if (otras.contains(b.id())) continue;
            if (!fam.contains(b.dex()) || b.g() == 'M' || Especies.lineaUnSexo(b.dex()) || !sirveGrupo(b, grpSp())) continue;
            List<Integer> S = new ArrayList<>();
            for (int s : ps) if (b.iv()[s] == c.val[s]) S.add(s);
            if (S.size() >= ps.size()) continue;
            out.add(new Hembra(b, S));
        }
        out.sort((a, b) -> b.set().size() - a.set().size());
        return out;
    }

    public Hembra hembraPC() {
        List<Hembra> l = hembrasPC();
        String f = hembraFija();
        if (f != null) for (Hembra h : l) if (h.b().id().equals(f)) return h;
        return l.isEmpty() ? null : l.get(0);
    }

    // ------------------------------------------------------------------ reglas de cada lugar

    /** Papeles: A macho de cualquier especie; BM/BF madre cuya cría debe salir macho/hembra; L tu línea. */
    private boolean sirveRol(Breeder b, String rol) {
        if (Especies.lineaUnSexo(b.dex())) return false;
        if (b.t() == 'U' && !rol.equals("L")) return false;
        if (rol.equals("A")) return b.g() == 'M' || b.g() == 'X';
        if (b.g() != 'F' && b.g() != 'X') return false;
        if (rol.equals("L")) {
            String f = hembraFija();
            if (!familiaSp().contains(b.dex()) || !sirveGrupo(b, grpSp()) || (f != null && !b.id().equals(f))) return false;
            if (hembraManual()) {
                CriaCfg c = cfg();
                for (int s : c.spSet()) if (b.iv()[s] != c.val[s]) return false;
            }
            return true;
        }
        if (!Especies.criaPuede(b.dex(), rol.equals("BM") ? 'M' : 'F')) return false;
        return !Especies.bebeDe(b.dex());
    }

    /**
     * Sirve en la guía de tu hembra: breeder, muy raro, o fuera solo por no traer IV buenos (no shiny, castrado ni de
     * otro tamaño), con sexo conocido.
     */
    static boolean guiaOk(Breeder b) {
        boolean tipo = b.t() == 'B' || b.t() == 'U' || (b.t() == 'S' && b.why() == 0);
        return tipo && b.g() != '?' && !Especies.lineaUnSexo(b.dex());
    }

    private static int prefSexo(Breeder b, String rol) {
        if (b.g() != 'X') return 0;
        return rol.equals("A") ? 1 : rol.equals("BM") || rol.equals("BF") ? -1 : 0;
    }

    private static String madreDeRol(String rol) {
        return rol.equals("L") || rol.equals("R") ? "L" : rol.equals("A") ? "BM" : "BF";
    }

    // ------------------------------------------------------------------ planPC: la mejor ruta con tus Pokémon

    /** Resultado: la forma de la cadena, quién va en cada camino, tu hembra y la nota [faltan, cruces, IV de más]. */
    public record PlanRes(Map<String, String> plan, Map<String, String> picks, Hembra hembra, boolean hembraFalta, int[] c) {
    }

    private static final class X {
        Breeder b;
        List<String> eg;
        int m, n, tot, sf, ix;
        /** Pokémon con IV de más que puede ocupar un paso de su tamaño o de uno menos (opciones y «Elegir otra vez»). */
        boolean extra;
    }

    private static final class R {
        int[] c;
        String pl;
        String id;
        List<Integer> usados = List.of();
        Hembra hembra;
        boolean hembraSet;
        List<String> eg;
        R A, B;
    }

    /** Rutas ya armadas (una por crianza y forma de tus IV): cambiar de crianza no vuelve a armarla. */
    private final Map<String, PlanRes> planCache = new LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, PlanRes> e) {
            return size() > 12;
        }
    };
    private int planCacheVer = -1;

    public boolean planPCActivo() {
        return pcActivo() && planFijo() == null;
    }

    public PlanRes planPC() {
        return planPC(null);
    }

    /**
     * La mejor ruta con tus Pokémon. forma: si no es null, cada camino que trae se arma igual (la cadena que ya tenías);
     * así «Elegir otra vez» puede comparar la forma de antes con la nueva.
     */
    public PlanRes planPC(Map<String, String> forma) {
        return planPC(forma, null);
    }

    /**
     * extras: Pokémon tuyos con IV de más que también pueden ir en un paso con todos sus IV útiles o con uno menos
     * (aunque haya que pagar el cambio de sexo). Sin extras es la ruta de la página tal cual.
     */
    public PlanRes planPC(Map<String, String> forma, Set<String> extras) {
        boolean conExtras = extras != null && !extras.isEmpty();
        CriaCfg cfg = cfg();
        List<Integer> ps = new ArrayList<>();
        List<Integer> pk = cfg.picked();
        for (int s = 0; s < 6; s++) if (pk.contains(s)) ps.add(s);
        Set<String> usadosO = usadosOtras();
        boolean man = hembraManual();
        List<String> us = new ArrayList<>(usadosO);
        Collections.sort(us);
        StringBuilder vals = new StringBuilder();
        for (int s : ps) vals.append(cfg.val[s]).append(',');
        String k = slot + "|" + ps + "|" + vals + "|" + cfg.spId + "|" + us + "|" + hembraFija() + "|" + (man ? cfg.spSet().toString() : "0")
                + "|" + (forma == null ? "" : forma.toString()) + "|" + cfg.soloGrupo;
        if (planCacheVer != stockVer) {
            planCache.clear();
            planCacheVer = stockVer;
        }
        if (forma == null && !conExtras) {
            PlanRes hit = planCache.get(k);
            if (hit != null) return hit;
        }

        Set<Integer> fam = familiaSp();
        int spMask = 0;
        for (int s : cfg.spSet()) if (ps.contains(s)) spMask |= 1 << ps.indexOf(s);
        int todo = (1 << ps.size()) - 1;
        List<X> libres = new ArrayList<>();
        for (Breeder b : stock()) {
            if (usadosO.contains(b.id()) || !grupoOk(b)) continue;
            if (!(b.t() == 'B' || (b.t() == 'U' && fam.contains(b.dex()) && b.g() != 'M'))) continue;
            X x = new X();
            x.b = b;
            x.eg = egDe(b);
            for (int i = 0; i < ps.size(); i++) {
                int s = ps.get(i);
                if (b.iv()[s] == cfg.val[s]) {
                    x.m |= 1 << i;
                    x.n++;
                }
            }
            x.tot = totDe(b, cfg);
            x.sf = Especies.costoSafari(b.dex());
            boolean linea = fam.contains(b.dex()) && b.g() != 'M';
            if (conExtras && !linea && extras.contains(b.id()) && b.t() == 'B' && x.n >= 2) {
                x.extra = true;
                libres.add(x);
            } else if (x.m != 0 && (x.tot == x.n || linea)) libres.add(x);
        }
        // Solo los grupos que se pueden alcanzar desde el de tu Pokémon con puentes
        {
            Set<String> al = new LinkedHashSet<>(grpSp());
            boolean mas = true;
            while (mas) {
                mas = false;
                for (X x : libres) {
                    boolean toca = false;
                    for (String g : x.eg) if (al.contains(g)) toca = true;
                    if (toca) for (String g : x.eg) if (al.add(g)) mas = true;
                }
            }
            if (!al.isEmpty()) {
                List<X> f = new ArrayList<>();
                for (X x : libres) {
                    boolean ok = x.eg.contains("Ditto");
                    for (String g : x.eg) if (al.contains(g)) ok = true;
                    if (ok) f.add(x);
                }
                libres = f;
            }
        }
        final List<X> L = libres;
        for (int i = 0; i < L.size(); i++) L.get(i).ix = i;
        Map<Integer, List<X>> porM = new HashMap<>();
        List<X> ex = new ArrayList<>();
        for (X x : L) {
            if (x.extra) ex.add(x);
            else porM.computeIfAbsent(x.m, q -> new ArrayList<>()).add(x);
        }
        Map<String, List<X>> cand = new HashMap<>();
        Map<String, R> memo = new HashMap<>();
        List<String> egLinea = grpSp();
        Planner pl = new Planner(ps, L, porM, cand, memo, egLinea, man, spMask, forma, ex);
        if (guiaActiva && hembraFija() == null) {
            // La guía: si no tienes tu hembra con ese IV, sale de tus Litten (o lo que críes) que no traen nada
            List<Breeder> gf = new ArrayList<>(), gm = new ArrayList<>();
            for (Breeder b : stock()) {
                if (usadosO.contains(b.id()) || !guiaOk(b)) continue;
                if (b.dex() == 132 && b.count31() == 0 && (pl.ditto == null || b.ivTotales() < pl.ditto.ivTotales())) pl.ditto = b;
                if (!fam.contains(b.dex()) || !sirveGrupo(b, grpSp())) continue;
                int ut = 0;
                for (int s : ps) if (b.iv()[s] == cfg.val[s]) ut++;
                if (b.g() == 'F' && ut == 0) gf.add(b);
                else if (b.g() == 'M') gm.add(b);
            }
            gf.sort(Comparator.comparingInt(Breeder::ivTotales));
            gm.sort(Comparator.comparingInt(Breeder::ivTotales));
            pl.guiaF = gf;
            pl.guiaM = gm;
        }
        R res = pl.armar(todo, "R", List.of(), null, "r");
        Map<String, String> planX = new LinkedHashMap<>(), picks = new LinkedHashMap<>();
        aplanar(res, "r", planX, picks);
        PlanRes out = new PlanRes(planX, picks, res.hembra, res.hembraSet && res.hembra != null && res.hembra.b() == null, res.c);
        if (forma == null && !conExtras) planCache.put(k, out);
        return out;
    }

    /**
     * IV buenos de verdad para esta crianza: sus 31 y sus 0 solo donde la crianza pide 0. Un 0 en una stat que no se
     * pide en 0 no vale nada aquí: un 0 ATQ con 31 DEF va como 1x31 de DEF, no como si trajera IV de más.
     */
    private static int totDe(Breeder b, CriaCfg cfg) {
        if (comoPagina) return b.ivTotales();
        int c = 0;
        List<Integer> pk = cfg.picked();
        for (int s = 0; s < 6; s++) {
            int v = b.iv()[s];
            if (v == 31 || (v == 0 && pk.contains(s) && cfg.val[s] != null && cfg.val[s] == 0)) c++;
        }
        return c;
    }

    private static int maskDe(List<Integer> set, List<Integer> ps) {
        int m = 0;
        for (int s : set) if (ps.contains(s)) m |= 1 << ps.indexOf(s);
        return m;
    }

    /** IV de cada lugar del tramo armado (como los reparte armar: A pierde la stat i, B la j). */
    private static void mascaras(R n, String cam, int m, List<Integer> ps, Map<String, Integer> out) {
        out.put(cam, m);
        if (n.A == null || n.pl == null || !n.pl.contains(",")) return;
        String[] xy = n.pl.split(",");
        int i = ps.indexOf(Integer.parseInt(xy[0])), j = ps.indexOf(Integer.parseInt(xy[1]));
        mascaras(n.B, cam + "B", m & ~(1 << j), ps, out);
        mascaras(n.A, cam + "A", m & ~(1 << i), ps, out);
    }

    private static void aplanar(R n, String cam, Map<String, String> plan, Map<String, String> picks) {
        if (n.pl != null) plan.put(cam, n.pl);
        if (n.id != null) picks.put(cam, n.id);
        if (n.B != null) aplanar(n.B, cam + "B", plan, picks);
        if (n.A != null) aplanar(n.A, cam + "A", plan, picks);
    }

    private static int bits(int m) {
        return Integer.bitCount(m);
    }

    /**
     * a es mejor que b: menos faltan, después menos cruces, después menos lugares con un 0 (los 0x31 hacen falta pocos:
     * la cadena quita el 0 lo antes posible), después menos IV de más.
     */
    private static boolean mejorQue(int[] a, int[] b) {
        if (b == null) return true;
        if (a[0] != b[0]) return a[0] < b[0];
        if (a[1] != b[1]) return a[1] < b[1];
        int a3 = a.length > 3 ? a[3] : 0, b3 = b.length > 3 ? b[3] : 0;
        if (a3 != b3) return a3 < b3;
        return a[2] < b[2];
    }

    /** La búsqueda de planPC (armar/quien) con su memo. */
    private final class Planner {
        final List<Integer> ps;
        final List<X> L;
        final Map<Integer, List<X>> porM;
        final Map<String, List<X>> cand;
        final Map<String, R> memo;
        final List<String> egLinea;
        final boolean man;
        final int spMask;
        final Map<String, String> forma;
        final List<X> extras;
        /** Para la guía de tu hembra: tus hembras de la línea sin IV, tus machos de la línea y un Ditto sin 31 (si hay). */
        List<Breeder> guiaF = List.of(), guiaM = List.of();
        Breeder ditto;

        Planner(List<Integer> ps, List<X> L, Map<Integer, List<X>> porM, Map<String, List<X>> cand, Map<String, R> memo,
                List<String> egLinea, boolean man, int spMask, Map<String, String> forma, List<X> extras) {
            this.extras = extras;
            this.ps = ps;
            this.L = L;
            this.porM = porM;
            this.cand = cand;
            this.memo = memo;
            this.egLinea = egLinea;
            this.man = man;
            this.spMask = spMask;
            this.forma = forma;
        }

        List<Integer> aStats(int m) {
            List<Integer> out = new ArrayList<>();
            for (int i = 0; i < ps.size(); i++) if ((m & (1 << i)) != 0) out.add(ps.get(i));
            return out;
        }

        /** El mejor Pokémon libre que ya tiene los IV m para ese papel. */
        X quien(int m, String rol, List<Integer> usados, List<String> con) {
            String ck = m + "|" + rol + "|" + (con == null ? "" : String.join(",", con));
            List<X> l = cand.get(ck);
            if (l == null) {
                List<long[]> sc = new ArrayList<>();
                List<X> base = porM.getOrDefault(m, List.of());
                for (X x : base) {
                    if (!(rol.equals("L") || x.tot == x.n) || !sirveRol(x.b, rol) || (con != null && !compartenEg(x.eg, con))) continue;
                    long nota = (long) (x.n - bits(m)) * 100 + (rol.equals("L") ? 0 : x.sf * 4L) + prefSexo(x.b, rol) * 2L + (cruza(x.eg) ? 0 : 1);
                    sc.add(new long[]{nota, x.ix});
                }
                sc.sort((a, b) -> a[0] != b[0] ? Long.compare(a[0], b[0]) : Long.compare(a[1], b[1]));
                l = new ArrayList<>();
                for (long[] a : sc) l.add(L.get((int) a[1]));
                cand.put(ck, l);
            }
            for (X x : l) if (!usados.contains(x.ix)) return x;
            // Un Pokémon con IV de más: en un paso con todos sus IV útiles o con uno menos
            X mejor = null;
            for (X x : extras) {
                if (usados.contains(x.ix) || !sirveExtra(x, m, rol, con)) continue;
                if (mejor == null || bits(x.m) - bits(m) < bits(mejor.m) - bits(m)) mejor = x;
            }
            return mejor;
        }

        /** IV en 0 que pide este lugar. */
        int ceros(int m) {
            if (comoPagina) return 0;
            int k = 0;
            for (int i = 0; i < ps.size(); i++) if ((m & (1 << i)) != 0 && cfg().val[ps.get(i)] == 0) k++;
            return k;
        }

        boolean sirveExtra(X x, int m, String rol, List<String> con) {
            if (rol.equals("R") || rol.equals("L") || bits(m) < 2 || (m & ~x.m) != 0 || bits(m) < bits(x.m) - 1) return false;
            // Con todos sus 31 o uno menos: nunca se gastan dos o más 31 (un 4x31 nunca va como 2x31)
            if (pierde31(x.b.iv(), aStats(m), s -> cfg().picked().contains(s) && cfg().val[s] != null ? cfg().val[s] : -1) > 1) return false;
            if (con != null && !compartenEg(x.eg, con)) return false;
            Breeder b = x.b;
            if (Especies.lineaUnSexo(b.dex()) || b.t() != 'B') return false;
            // Nunca se le cambia el sexo a un Pokémon: solo se elige el de la cría
            if (rol.equals("A")) return b.g() == 'M' || b.g() == 'X';
            if (!(b.g() == 'F' || b.g() == 'X')) return false;
            return Especies.criaPuede(b.dex(), rol.equals("BM") ? 'M' : 'F') && !Especies.bebeDe(b.dex());
        }

        /** usados más el Pokémon de esa hoja: así el armado busca otro para ese lugar. */
        List<Integer> sin(List<Integer> usados, R hoja) {
            List<Integer> u = new ArrayList<>(usados);
            u.addAll(hoja.usados);
            return u;
        }

        /** Un Pokémon con IV de más que ya trae todos los IV del cruce de arriba no va como su padre (mejor ponerlo arriba). */
        boolean extraCubre(R r, int m) {
            if (r == null || r.A != null || r.usados.size() != 1) return false;
            X x = L.get(r.usados.get(0));
            return x.extra && (x.m & m) == m;
        }

        R hoja(X q, int extra, String pl, String rol, int m) {
            R r = new R();
            r.c = new int[]{0, 0, extra, ceros(m)};
            r.pl = pl;
            r.id = q.b.id();
            r.usados = List.of(q.ix);
            if (rol.equals("L")) {
                r.hembra = new Hembra(q.b, aStats(m));
                r.hembraSet = true;
            }
            r.eg = q.eg;
            return r;
        }

        R falta(String pl, String rol, int m) {
            R r = new R();
            r.c = new int[]{1, 0, 0, ceros(m)};
            r.pl = pl;
            if (rol.equals("L")) {
                r.hembra = new Hembra(null, aStats(m));
                r.hembraSet = true;
                r.eg = egLinea;
            }
            return r;
        }

        R lugarGuia(Breeder b) {
            R r = new R();
            r.c = new int[]{0, 0, 0, 0};
            r.id = b == null ? null : b.id();
            r.eg = b == null ? List.of("Ditto") : egDe(b);
            return r;
        }

        /** Tu macho de la línea con un Ditto sin 31: sale tu hembra con los IV que él trae (con su brazal). */
        R cruceDitto(Breeder macho, int m) {
            R r = new R();
            r.c = new int[]{0, 1, 0, 0};
            r.pl = "D";
            r.A = lugarGuia(macho);
            r.B = lugarGuia(ditto);
            r.eg = egLinea;
            return r;
        }

        /**
         * La guía de tu hembra de un IV cuando no la tienes. En orden: tu hembra sin IV con un macho de campo que lo trae;
         * tu macho con ese IV y un Ditto sin 31; o tu macho sin nada con un Ditto (sale tu hembra sin IV) y después el de campo.
         * Con una forma ya fija se arma la misma que estaba. null si no se puede.
         */
        R guia(int m, List<Integer> usados, String cam) {
            if (bits(m) != 1) return null;
            String fz = forma == null ? null : forma.get(cam), fzB = forma == null ? null : forma.get(cam + "B");
            if (forma != null && fz == null) return null;
            int s = ps.get(Integer.numberOfTrailingZeros(m));
            R best = null;
            Breeder conIv = null, sinNada = null;
            for (Breeder b : guiaM) {
                if (b.iv()[s] == cfg().val[s] && conIv == null) conIv = b;
                if (sinNada == null) sinNada = b;
            }
            boolean g = fz == null || fz.equals("G");
            X campo = g ? quien(m, "A", usados, egLinea) : null;
            R A = campo == null ? null : hoja(campo, campo.n - bits(m), null, "A", m);
            // 1. Tu hembra sin IV y el macho de campo
            if (A != null && !guiaF.isEmpty() && (fz == null || fzB == null)) {
                R r = new R();
                r.c = new int[]{A.c[0], A.c[1] + 1, A.c[2], A.c[3]};
                r.pl = "G";
                r.A = A;
                r.B = lugarGuia(guiaF.get(0));
                r.usados = A.usados;
                r.hembra = new Hembra(guiaF.get(0), aStats(m), true);
                best = r;
            }
            // 2. Tu macho con el IV y un Ditto
            if (conIv != null && (fz == null || fz.equals("D"))) {
                R r = cruceDitto(conIv, m);
                r.hembra = new Hembra(conIv, aStats(m), true);
                if (best == null || mejorQue(r.c, best.c)) best = r;
            }
            // 3. Tu macho sin nada con un Ditto, y su cría con el de campo
            if (A != null && sinNada != null && (fz == null || "D".equals(fzB))) {
                R r = new R();
                r.c = new int[]{A.c[0], A.c[1] + 2, A.c[2], A.c[3]};
                r.pl = "G";
                r.A = A;
                r.B = cruceDitto(sinNada, 0);
                r.usados = A.usados;
                r.hembra = new Hembra(sinNada, aStats(m), true);
                if (best == null || mejorQue(r.c, best.c)) best = r;
            }
            if (best != null) {
                best.hembraSet = true;
                best.eg = egLinea;
            }
            return best;
        }

        R armar(int m, String rol, List<Integer> usados, List<String> con, String cam) {
            StringBuilder key = new StringBuilder().append(rol).append(m).append('|').append(con == null ? "" : String.join(",", con)).append('|');
            List<Integer> f = new ArrayList<>();
            for (int i : usados) if ((L.get(i).m & ~m) == 0 || L.get(i).extra) f.add(i);
            Collections.sort(f);
            for (int i = 0; i < f.size(); i++) key.append(i > 0 ? "," : "").append(f.get(i));
            String fz = forma == null ? null : forma.get(cam);
            if (forma != null) key.append('|').append(cam);
            String ks = key.toString();
            R best = memo.get(ks);
            if (best != null || memo.containsKey(ks)) return best;
            String pl = bits(m) > 1 ? (rol.equals("A") ? "M" : "F") : null;
            if (rol.equals("L") && ("G".equals(fz) || "D".equals(fz))) {
                best = guia(m, usados, cam);
                if (best == null) best = falta(pl, rol, m);
                memo.put(ks, best);
                return best;
            }
            if (rol.equals("L") && man && spMask != 0) {
                if ((m & spMask) != spMask) {
                    best = new R();
                    best.c = new int[]{99, 0, 0, 0};
                    best.eg = egLinea;
                    memo.put(ks, best);
                    return best;
                }
                if (m == spMask) {
                    X q = quien(m, rol, usados, con);
                    best = q != null ? hoja(q, 0, pl, rol, m) : falta(pl, rol, m);
                    if (q == null) {
                        R g = guia(m, usados, cam);
                        if (g != null && mejorQue(g.c, best.c)) best = g;
                    }
                    memo.put(ks, best);
                    return best;
                }
            }
            boolean forzadoHoja = fz != null && (fz.equals("M") || fz.equals("F"));
            if (!rol.equals("R") && (fz == null || forzadoHoja)) {
                X q = quien(m, rol, usados, con);
                if (q != null) {
                    best = hoja(q, q.n - bits(m), pl, rol, m);
                    memo.put(ks, best);
                    return best;
                }
                if (bits(m) == 1 || forzadoHoja) {
                    best = falta(pl, rol, m);
                    if (rol.equals("L") && !forzadoHoja) {
                        R g = guia(m, usados, cam);
                        if (g != null && mejorQue(g.c, best.c)) best = g;
                    }
                    memo.put(ks, best);
                    return best;
                }
            }
            String rb = madreDeRol(rol);
            int fx = -1, fy = -1;
            if (fz != null && !forzadoHoja) {
                String[] xy = fz.split(",");
                fx = ps.indexOf(Integer.parseInt(xy[0]));
                fy = ps.indexOf(Integer.parseInt(xy[1]));
            }
            for (int i = 0; i < ps.size(); i++) {
                for (int j = 0; j < ps.size(); j++) {
                    int x = 1 << i, y = 1 << j;
                    if (i == j || (m & x) == 0 || (m & y) == 0) continue;
                    if (fx >= 0 && (i != fx || j != fy)) continue;
                    R B0 = armar(m & ~y, rb, usados, con, cam + "B");
                    if (extraCubre(B0, m)) B0 = armar(m & ~y, rb, sin(usados, B0), con, cam + "B");
                    // Si esa rama se quedó un Pokémon con IV de más, también se prueba sin él: quizá sirve más en la otra
                    R B1 = null;
                    if (!extras.isEmpty()) {
                        boolean tomo = false;
                        for (int k : B0.usados) if (L.get(k).extra) tomo = true;
                        if (tomo) {
                            List<Integer> sinEx = new ArrayList<>(usados);
                            for (X e : extras) if (!sinEx.contains(e.ix)) sinEx.add(e.ix);
                            B1 = armar(m & ~y, rb, sinEx, con, cam + "B");
                        }
                    }
                    for (R B : B1 == null ? List.of(B0) : List.of(B0, B1)) {
                        if (best != null && !mejorQue(new int[]{B.c[0], B.c[1] + 1, B.c[2], B.c[3]}, best.c)) continue;
                        List<Integer> uA = usados;
                        if (!B.usados.isEmpty()) {
                            uA = new ArrayList<>(usados);
                            uA.addAll(B.usados);
                        }
                        List<String> conA = B.eg != null ? (B.eg.contains("Ditto") ? con : B.eg) : con;
                        R A = armar(m & ~x, "A", uA, conA, cam + "A");
                        if (extraCubre(A, m)) A = armar(m & ~x, "A", sin(uA, A), conA, cam + "A");
                        int[] c = {A.c[0] + B.c[0], A.c[1] + B.c[1] + 1, A.c[2] + B.c[2], A.c[3] + B.c[3]};
                        if (!mejorQue(c, best == null ? null : best.c)) continue;
                        R r = new R();
                        r.c = c;
                        r.pl = ps.get(i) + "," + ps.get(j);
                        r.A = A;
                        r.B = B;
                        List<Integer> u = new ArrayList<>(B.usados);
                        u.addAll(A.usados);
                        r.usados = u;
                        r.hembra = B.hembraSet ? B.hembra : A.hembra;
                        r.hembraSet = B.hembraSet || A.hembraSet;
                        r.eg = B.eg != null && B.eg.contains("Ditto") ? A.eg : B.eg;
                        best = r;
                    }
                }
            }
            memo.put(ks, best);
            return best;
        }
    }

    // ------------------------------------------------------------------ cadena y clave

    public String claveCadena() {
        CriaCfg c = cfg();
        List<Integer> p = c.picked();
        StringBuilder sb = new StringBuilder().append(c.spId).append('|').append(p).append('|');
        for (int s : p) sb.append(c.val[s]).append(',');
        return sb.append('|').append(c.spSet()).toString();
    }

    public PlanCria planFijo() {
        PlanCria p = planAqui();
        return p != null && p.dex == cfg().spId && p.clave.equals(claveCadena()) && pcActivo() ? p : null;
    }

    /** La cadena que se ve: la fija de tus parejas o la que arma planPC. */
    public TNode arbol() {
        CriaCfg c = cfg();
        List<Integer> ps = c.picked();
        if (ps.size() < 2) return null;
        PlanCria f = planFijo();
        Map<String, String> plan = f != null ? f.fijo : planPCActivo() && c.spId != 0 && ps.size() == c.n ? planPC().plan() : null;
        return Motor.buildChain(ps, plan);
    }

    /** Hembra elegida por la ruta: sus IV pasan a ser los de tu hembra (como hembraAuto de la página). */
    public void hembraAuto() {
        CriaCfg c = cfg();
        if (!planPCActivo() || c.spId == 0 || c.picked().size() != c.n || c.n < 2 || hembraManual()) return;
        Hembra hb = planPC().hembra();
        if (hb == null || hb.b() == null || hb.set().isEmpty() || hb.set().size() >= c.n) return;
        List<Integer> sel = new ArrayList<>(hb.set());
        sel.sort((a, b) -> c.ord.indexOf(a) - c.ord.indexOf(b));
        int nuevo = sel.get(sel.size() - 1);
        List<Integer> mas = new ArrayList<>(sel.subList(0, sel.size() - 1));
        if (c.spStat == nuevo && c.spMas.equals(mas)) return;
        c.spStat = nuevo;
        c.spMas = mas;
    }

    /** Cambiaste tu hembra o tus IV sin empezar a criar: las parejas se eligen otra vez solas. */
    public boolean sincronizarPlan() {
        CriaCfg c = cfg();
        PlanCria p = planAqui();
        if (p == null || p.dex != c.spId || !pcActivo() || c.picked().size() != c.n || c.n < 2 || c.spStat < 0 || p.clave.equals(claveCadena()))
            return false;
        if (!p.hecho.isEmpty() || !p.criando.isEmpty()) return false;
        crearPlan(false);
        return true;
    }

    // ------------------------------------------------------------------ elegir los Pokémon

    /** Un lugar que necesita un Pokémon tuyo. */
    private record Lugar(int id, List<Integer> set, char g, boolean linea, char hijoG, String guia, boolean enGuia) {
    }

    private char sexoLugar(PlanCria p, Nodo n) {
        if (n.sp) return 'F';
        Nodo pd = p.nodo(n.padre);
        if (pd == null) return 'F';
        return pd.hijos.get(0) == n.id ? 'M' : 'F';
    }

    private Lugar lugarDe(PlanCria p, Nodo n) {
        Nodo pd = p.nodo(n.padre);
        char hijoG = pd != null && pd.padre != null ? sexoLugar(p, pd) : 0;
        return new Lugar(n.id, n.set, sexoLugar(p, n), n.sp, hijoG, n.guia, p.enGuia(n.id));
    }

    private List<Lugar> lugares(PlanCria p, boolean soloVacios) {
        List<Lugar> out = new ArrayList<>();
        for (Nodo n : p.nodos) {
            if (n.padre == null || !n.hijos.isEmpty()) continue;
            if (soloVacios && p.asig.containsKey(n.id)) continue;
            Nodo pd = p.nodo(n.padre);
            char hijoG = pd != null && pd.padre != null ? sexoLugar(p, pd) : 0;
            out.add(new Lugar(n.id, n.set, sexoLugar(p, n), n.sp, hijoG, n.guia, p.enGuia(n.id)));
        }
        return out;
    }

    /** ¿Sirve este Pokémon en este lugar? (los filtros de candidato de la página, sin la nota) */
    private boolean sirveLugar(Lugar l, Breeder b, PlanCria p) {
        return sirveLugar(l, b, p, false);
    }

    /** otroSexo ya no cambia nada: a un Pokémon nunca se le cambia el sexo, solo se elige el de la cría. */
    private boolean sirveLugar(Lugar l, Breeder b, PlanCria p, boolean otroSexo) {
        CriaCfg c = cfg();
        // La guía de tu hembra: un Ditto sin ningún 31, o tu macho de la línea (con el IV del paso si lo pide)
        if ("ditto".equals(l.guia())) return b.dex() == 132 && b.count31() == 0 && guiaOk(b);
        if ("macho".equals(l.guia())) {
            if (!guiaOk(b) || b.g() != 'M' || !familiaSp().contains(b.dex()) || !sirveGrupo(b, grpSp())) return false;
            for (int s : l.set()) if (b.iv()[s] != c.val[s]) return false;
            return true;
        }
        boolean tipo = b.t() == 'B' || (b.t() == 'U' && l.linea()) || (l.enGuia() && l.linea() && guiaOk(b));
        if (!tipo || Especies.lineaUnSexo(b.dex()) || !grupoOk(b)) return false;
        if (l.linea() && !cruza(egDe(b))) return false;
        if (!l.linea() && l.g() == 'F' && !Especies.criaPuede(b.dex(), l.hijoG())) return false;
        if (!l.linea() && p != null && !encaja(p, l.id(), b)) return false;
        for (int s : l.set()) if (b.iv()[s] != c.val[s]) return false;
        int extra = totDe(b, c) - l.set().size();
        if (!l.linea() && extra > 0) return false;
        if (l.linea()) {
            int k = 0;
            for (int s : c.picked()) if (b.iv()[s] == c.val[s]) k++;
            if (k != l.set().size()) return false;
            if (!familiaSp().contains(b.dex())) return false;
            String f = hembraFija();
            if (f != null && !b.id().equals(f)) return false;
        } else if (l.g() == 'F' && Especies.bebeDe(b.dex())) return false;
        // Nunca se le cambia el sexo a un Pokémon: solo se elige el de la cría
        return b.g() == 'X' || b.g() == l.g();
    }

    /** Se le puede cambiar el sexo pagando: tiene sexo y su especie existe de los dos sexos. */
    private static boolean cambiable(Breeder b) {
        return (b.g() == 'M' || b.g() == 'F') && !Especies.SOLO_MACHO.contains(b.dex()) && !Especies.SOLO_HEMBRA.contains(b.dex())
                && !Especies.lineaUnSexo(b.dex());
    }

    /** El mejor Pokémon libre para un lugar. */
    private Breeder candidato(Lugar l, List<Breeder> libres, PlanCria p) {
        return candidato(l, libres, p, false);
    }

    private Breeder candidato(Lugar l, List<Breeder> libres, PlanCria p, boolean otroSexo) {
        Breeder mejor = null;
        int nota = Integer.MAX_VALUE;
        for (Breeder b : libres) {
            if (!sirveLugar(l, b, p, otroSexo)) continue;
            int extra = b.ivTotales() - l.set().size();
            int n = 1000 * Math.max(0, extra) + (l.linea() ? 0 : Especies.costoSafari(b.dex()) * 20) + (cruza(egDe(b)) ? 0 : 5);
            if (b.g() == 'X' && !l.linea()) n += l.g() == 'M' ? 2 : -2;
            if (b.g() != 'X' && b.g() != l.g()) n += 500;   // con el otro sexo: sirve pagando el cambio, solo si no hay otro
            if (n < nota) {
                nota = n;
                mejor = b;
            }
        }
        return mejor;
    }

    private void ponerLugar(PlanCria p, Breeder b, char g) {
        p.info.put(b.id(), new Info(b.dex(), b.n(), b.g(), null));
        p.genero.put(b.id(), String.valueOf(g));
        if (b.g() != 'X' && b.g() != g) p.cambio.add(b.id());
        else p.cambio.remove(b.id());
    }

    private void asignar(PlanCria p) {
        Set<String> ocupados = usadosOtras();
        ocupados.addAll(p.asig.values());
        List<Breeder> libres = new ArrayList<>();
        for (Breeder b : stock()) if (!ocupados.contains(b.id())) libres.add(b);
        for (Lugar l : lugares(p, false)) {
            if (p.asig.containsKey(l.id()) && !p.faltan.contains(l.id())) continue;
            Breeder b = candidato(l, libres, p);
            if (b == null) continue;
            p.asig.put(l.id(), b.id());
            p.faltan.remove(l.id());
            ponerLugar(p, b, l.g());
            libres.remove(b);
        }
    }

    /**
     * «Elegir parejas de mi PC». otraVez: «Elegir otra vez» con parejas ya elegidas: se mantiene la forma de la cadena
     * si es igual de buena que la nueva (y siempre si ya empezaste a criar), y los Pokémon que ya estaban puestos.
     */
    public void crearPlan(boolean otraVez) {
        crearPlan(otraVez, null);
    }

    /** usar: un Pokémon con IV de más que tiene que ir en la cadena (una opción que la rearma). */
    private void crearPlan(boolean otraVez, String usar) {
        crearPlan(otraVez, usar, null, null);
    }

    /** forzado: la cadena ya decidida (un tramo rearmado), con lo ya criado conservado por camino. */
    private void crearPlan(boolean otraVez, String usar, PlanRes forzado, Set<String> extrasF) {
        CriaCfg c = cfg();
        if (!pcActivo() || c.spStat < 0) return;
        PlanCria viejo = planes.get(slot);
        if (viejo != null && (!planVigente(slot, viejo) || viejo.fijo.isEmpty())) viejo = null;
        planes.remove(slot);
        List<Integer> ps = c.picked();
        PlanRes base = planPC();
        Set<String> extras = new HashSet<>();
        if (usar != null) {
            extras.add(usar);
            base = planPC(null, extras);
        } else if (otraVez) {
            // Tus Pokémon con IV de más solo entran si tú los elegiste (ya están en la cadena); los demás
            // salen en Puedes ahorrar cruces para que decidas
            if (viejo != null) for (String u : viejo.asig.values()) if (porId.containsKey(u)) {
                Breeder b = porId.get(u);
                int n = 0;
                for (int s : c.picked()) if (b.iv()[s] == c.val[s]) n++;
                if (n >= 2 && b.t() == 'B' && !(familiaSp().contains(b.dex()) && b.g() != 'M')) extras.add(u);
            }
            if (!extras.isEmpty()) {
                PlanRes ex = planPC(null, extras);
                if (ex.c()[0] < base.c()[0] || (ex.c()[0] == base.c()[0] && ex.c()[1] < base.c()[1])) base = ex;
            }
        }
        if (forzado != null) {
            base = forzado;
            extras.addAll(extrasF);
        }
        Map<String, String> forma = base.plan();
        Map<String, String> picks = base.picks();
        boolean progreso = viejo != null && (!viejo.hecho.isEmpty() || !viejo.criando.isEmpty());
        if ((otraVez || usar != null || forzado != null) && viejo != null && viejo.clave.equals(claveCadena())) {
            // La mejor cadena con tu PC de ahora; la de antes solo si la nueva perdería algo que ya criaste
            // (con una opción elegida por ti, la nueva va igual)
            if (forzado == null && usar == null && progreso && !conservaAvance(viejo, Motor.buildChain(ps, forma))) {
                forma = viejo.fijo;
                picks = planPC(viejo.fijo).picks();
            }
        } else {
            viejo = null;
            progreso = false;
        }
        TNode root = Motor.buildChain(ps, forma);
        PlanCria p = new PlanCria();
        p.id = slot;
        p.nombre = c.sn();
        p.dex = c.spId;
        int idx = Math.max(0, prioridad(slot));
        p.color = c.color != null && !c.color.isEmpty() ? colorDe(c) : COLORES[idx % COLORES.length];
        p.creado = Instant.now().toString();
        p.clave = claveCadena();
        for (int s : ps) p.val.put(s, c.val[s]);
        Map<Integer, String> cam = Motor.caminos(root);
        for (TNode n : Motor.nodesOf(root)) {
            Nodo x = new Nodo();
            x.id = n.id;
            x.set = new ArrayList<>(n.set);
            x.padre = n.parent == null ? null : n.parent.id;
            for (TNode k : n.kids) x.hijos.add(k.id);
            x.sp = n.sp;
            x.g = n.parent != null ? String.valueOf(Motor.sexoLugar(n)) : null;
            x.guia = switch (n.guia) {
                case 'G' -> "G";
                case 'D' -> "D";
                case 'd' -> "ditto";
                case 'm' -> "macho";
                default -> null;
            };
            p.nodos.add(x);
        }
        for (Breeder b : stock()) p.vistos.add(corto(b.id()));
        p.fijo = new LinkedHashMap<>(forma);
        // Lo que ya estaba: avance por camino y los Pokémon puestos en cruces que no empezaron
        Map<String, Integer> viejoPorCam = new HashMap<>();
        if (viejo != null) for (Nodo n : viejo.nodos) viejoPorCam.put(caminoDe(viejo, n.id), n.id);
        Set<String> ocupados = usadosOtras();
        List<Breeder> libres = new ArrayList<>();
        for (Breeder b : stock()) if (!ocupados.contains(b.id())) libres.add(b);
        if (viejo != null && progreso) {
            for (Nodo n : p.nodos) {
                Integer o = viejoPorCam.get(cam.get(n.id));
                if (o == null) continue;
                Nodo on = viejo.nodo(o);
                if (on == null || !on.set.equals(n.set)) continue;
                if (viejo.hecho.contains(o)) p.hecho.add(n.id);
                if (viejo.conf.contains(o)) p.conf.add(n.id);
                if (viejo.criando.containsKey(o)) p.criando.put(n.id, viejo.criando.get(o));
                if (viejo.evo.contains(o)) p.evo.add(n.id);
                if (viejo.malSexo.contains(o)) p.malSexo.add(n.id);
                if (viejo.malCria.containsKey(o)) p.malCria.put(n.id, viejo.malCria.get(o));
                String u = viejo.asig.get(o);
                boolean empezado = viejo.hecho.contains(o) || (on.padre != null && (viejo.hecho.contains(on.padre) || viejo.criando.containsKey(on.padre)));
                if (u != null && empezado) {
                    p.asig.put(n.id, u);
                    Info i = viejo.info.get(u);
                    if (i != null) p.info.put(u, i);
                    if (viejo.genero.containsKey(u)) p.genero.put(u, viejo.genero.get(u));
                    if (viejo.cambio.contains(u)) p.cambio.add(u);
                    Breeder b = porId.get(u);
                    if (b != null) libres.remove(b);
                }
            }
            p.vistos.addAll(viejo.vistos);
        }
        // Primero tus Pokémon con IV de más que la cadena puso en su sitio
        for (Lugar l : lugares(p, true)) {
            String id = picks.get(cam.get(l.id()));
            Breeder b = id == null || !extras.contains(id) ? null : porId.get(id);
            if (b == null || !libres.contains(b)) continue;
            p.asig.put(l.id(), b.id());
            ponerLugar(p, b, l.g());
            libres.remove(b);
        }
        // Los que eligió el armado de la cadena (o los de antes, si siguen sirviendo en ese mismo lugar)
        for (Lugar l : lugares(p, true)) {
            String c1 = cam.get(l.id());
            List<String> prefer = new ArrayList<>();
            if (viejo != null) {
                Integer o = viejoPorCam.get(c1);
                Nodo on = o == null ? null : viejo.nodo(o);
                if (on != null && on.set.equals(l.set()) && viejo.asig.get(o) != null) prefer.add(viejo.asig.get(o));
            }
            if (picks.get(c1) != null) prefer.add(picks.get(c1));
            for (String id : prefer) {
                Breeder b = porId.get(id);
                if (b == null || !libres.contains(b) || (viejo != null && !extras.contains(id) && !sirveLugar(l, b, p))) continue;
                p.asig.put(l.id(), b.id());
                ponerLugar(p, b, l.g());
                libres.remove(b);
                break;
            }
        }
        planes.put(slot, p);
        asignar(p);
        if (otraVez) {
            // Tramos que se arman con menos cruces (tus crías sin usar): la menor cantidad de crías. Los de IV de más
            // que no elegiste no entran: salen como opción en Puedes ahorrar cruces
            for (int k = 0; k < 4 && forzado == null; k++) {
                PlanCria q = planes.get(slot);
                Tramo mejor = null;
                if (q != null) for (Nodo n : q.nodos) {
                    if (!vale(q, n)) continue;
                    Tramo t = tramo(q, n, false);
                    if (t != null && t.gana() && (mejor == null || t.ahorra() > mejor.ahorra())) mejor = t;
                }
                if (mejor == null) break;
                aplicarTramo(q, mejor);
            }
            // Lugares de 2 o más IV que se quedaron sin Pokémon (la forma vieja los tenía): se rearman con cruces
            if (forzado == null) armarFaltantes();
        }
        repartirPorPrioridad();
    }

    // ------------------------------------------------------------------ rearmar un tramo de la cadena

    /** Un tramo rearmado: el cruce (o lugar) n con otra forma, los cruces y faltantes de ahora y de después. */
    private record Tramo(int nodo, R r, int crucesAhora, int faltanAhora, int crucesNuevos, int faltanNuevos, int pierde) {
        int ahorra() {
            return crucesAhora - crucesNuevos;
        }

        /** Menos cruces sin más faltantes, o los mismos cruces con menos faltantes. */
        boolean gana() {
            return faltanNuevos <= faltanAhora && (ahorra() > 0 || (ahorra() == 0 && faltanNuevos < faltanAhora));
        }
    }

    /** Papel de un lugar en la cadena: A macho, BM/BF madre cuya cría debe salir macho/hembra, L tu línea, R la raíz. */
    private String rolDe(PlanCria p, Nodo n) {
        if (n.padre == null) return "R";
        Nodo pd = p.nodo(n.padre);
        if (pd == null) return "R";
        return pd.hijos.get(0) == n.id ? "A" : madreDeRol(rolDe(p, pd));
    }

    /** Grupos huevo de lo que sale de ese lugar (la especie la da la madre; con Ditto, el otro). */
    private List<String> egNodo(PlanCria p, Nodo n) {
        if (n == null) return null;
        if (n.hijos.isEmpty()) {
            String u = p.asig.get(n.id);
            Breeder b = u == null ? null : porId.get(u);
            if (b != null) return egDe(b);
            Info i = u == null ? null : p.info.get(u);
            return i == null ? null : egDe(i);
        }
        List<String> eb = egNodo(p, p.nodo(n.hijos.get(1)));
        return eb != null && eb.contains("Ditto") ? egNodo(p, p.nodo(n.hijos.get(0))) : eb;
    }

    /** Con qué grupos huevo tiene que cruzar lo que salga de ese lugar (como en armar). */
    private List<String> conDe(PlanCria p, Nodo n) {
        if (n.padre == null) return null;
        Nodo pd = p.nodo(n.padre);
        if (pd == null) return null;
        if (pd.hijos.get(0) == n.id) {
            List<String> eb = egNodo(p, p.nodo(pd.hijos.get(1)));
            return eb == null || eb.contains("Ditto") ? conDe(p, pd) : eb;
        }
        return conDe(p, pd);
    }

    /**
     * Vuelve a armar el tramo bajo n con lo que tienes ahora: tus Pokémon libres, las crías de ese tramo que todavía no se
     * usaron y los de IV de más (con todos sus IV útiles o uno menos). null si no se puede tocar (ya empezó, es tu línea…).
     */
    private Tramo tramo(PlanCria p, Nodo n) {
        return tramo(p, n, true);
    }

    /** libre: también los de IV de más que no elegiste (para mostrarlos como opción); si no, solo los que ya van en la cadena. */
    private Tramo tramo(PlanCria p, Nodo n, boolean libre) {
        if (p == null || n == null || n.padre == null || n.sp || n.set.size() < 2 || p.hecho.contains(n.id) || p.criando.containsKey(n.id))
            return null;
        if (n.hijos.isEmpty() && p.asig.containsKey(n.id)) return null;
        Nodo pd = p.nodo(n.padre);
        if (pd == null || p.hecho.contains(pd.id) || p.criando.containsKey(pd.id)) return null;
        List<Nodo> sub = subarbol(p, n.id);
        Set<Integer> enSub = new HashSet<>();
        for (Nodo x : sub) {
            if (p.criando.containsKey(x.id) || p.shiny.containsKey(x.id)) return null;
            enSub.add(x.id);
        }
        // Lo de ahora: cruces sin hacer y lugares vacíos del tramo
        int crA = 0, faA = 0;
        for (Nodo x : sub) {
            if (!x.hijos.isEmpty()) {
                if (!p.hecho.contains(x.id) && !hechoArriba(p, x, enSub)) crA++;
            } else if (!p.asig.containsKey(x.id) && !hechoArriba(p, x, enSub)) faA++;
        }
        // Quién puede entrar: libres y los del propio tramo
        Set<String> fuera = new HashSet<>(usadosOtras());
        for (var e : p.asig.entrySet()) if (!enSub.contains(e.getKey())) fuera.add(e.getValue());
        fuera.addAll(p.shiny.values());
        CriaCfg cfg = cfg();
        List<Integer> ps = new ArrayList<>();
        List<Integer> pk = cfg.picked();
        for (int s = 0; s < 6; s++) if (pk.contains(s)) ps.add(s);
        Set<Integer> fam = familiaSp();
        List<X> L = new ArrayList<>();
        for (Breeder b : stock()) {
            if (fuera.contains(b.id()) || b.t() != 'B' || !grupoOk(b)) continue;
            X x = new X();
            x.b = b;
            x.eg = egDe(b);
            for (int i = 0; i < ps.size(); i++) if (b.iv()[ps.get(i)] == cfg.val[ps.get(i)]) {
                x.m |= 1 << i;
                x.n++;
            }
            x.tot = totDe(b, cfg);
            x.sf = Especies.costoSafari(b.dex());
            boolean linea = fam.contains(b.dex()) && b.g() != 'M';
            boolean elegido = libre || p.asig.containsValue(b.id());
            if (!linea && x.n >= 2 && elegido) {
                x.extra = true;
                L.add(x);
            } else if (x.m != 0 && x.tot == x.n) L.add(x);
        }
        for (int i = 0; i < L.size(); i++) L.get(i).ix = i;
        Map<Integer, List<X>> porM = new HashMap<>();
        List<X> ex = new ArrayList<>();
        for (X x : L) {
            if (x.extra) ex.add(x);
            else porM.computeIfAbsent(x.m, q -> new ArrayList<>()).add(x);
        }
        int m = 0;
        for (int s : n.set) if (ps.contains(s)) m |= 1 << ps.indexOf(s);
        Planner pl = new Planner(ps, L, porM, new HashMap<>(), new HashMap<>(), grpSp(), false, 0, null, ex);
        R r = pl.armar(m, rolDe(p, n), List.of(), conDe(p, n), "r");
        if (r == null) return null;
        // Cruces ya hechos del tramo cuya cría no vuelve a usarse
        Set<String> usa = new HashSet<>();
        for (int i : r.usados) usa.add(L.get(i).b.id());
        int pierde = 0;
        for (Nodo x : sub) {
            if (x.hijos.isEmpty() || !p.hecho.contains(x.id) || hechoArriba(p, x, enSub)) continue;
            if (!usa.contains(p.asig.get(x.id))) pierde++;
        }
        return new Tramo(n.id, r, crA, faA, r.c[1], r.c[0], pierde);
    }

    /**
     * Solo vale la pena rearmar un tramo con algo que la ruta entera no ve: una cría ya hecha dentro que se puede
     * aprovechar o un lugar vacío. Sin eso, Elegir otra vez ya probó lo mismo con la cadena entera (y es más rápido).
     */
    private boolean vale(PlanCria p, Nodo n) {
        if (n.hijos.isEmpty()) return false;
        for (Nodo x : subarbol(p, n.id)) {
            if (x.id == n.id) continue;
            if (!x.hijos.isEmpty() && p.hecho.contains(x.id)) return true;
            if (x.hijos.isEmpty() && !p.asig.containsKey(x.id)) return true;
        }
        return false;
    }

    /** ¿Hay encima, dentro del tramo, un cruce ya hecho? (entonces esto ya no hace falta) */
    private boolean hechoArriba(PlanCria p, Nodo x, Set<Integer> enSub) {
        Nodo up = x.padre == null ? null : p.nodo(x.padre);
        while (up != null && enSub.contains(up.id)) {
            if (p.hecho.contains(up.id)) return true;
            up = up.padre == null ? null : p.nodo(up.padre);
        }
        return false;
    }

    private void aplicarTramo(PlanCria p, Tramo t) {
        String cam = caminoDe(p, t.nodo());
        Map<String, String> forma = new LinkedHashMap<>(p.fijo);
        forma.keySet().removeIf(k -> k.startsWith(cam));
        Map<String, String> plan = new LinkedHashMap<>(), picks = new LinkedHashMap<>();
        aplanar(t.r(), cam, plan, picks);
        forma.putAll(plan);
        crearPlan(false, null, new PlanRes(forma, picks, null, false, new int[]{0, 0, 0, 0}), new HashSet<>(picks.values()));
    }

    /** Usar la opción de rearmar ese tramo. */
    public void usarTramo(int nodo) {
        PlanCria p = planAqui();
        if (p == null) return;
        Tramo t = tramo(p, p.nodo(nodo));
        if (t != null && (t.gana() || t.ahorra() >= 0)) aplicarTramo(p, t);
    }

    /** Lugares de 2 IV o más que nadie de tu PC llena: se arma el cruce que lo da, si sale sin faltantes. */
    private void armarFaltantes() {
        for (int k = 0; k < 8; k++) {
            PlanCria p = planAqui();
            if (p == null) return;
            Tramo hecho = null;
            for (Nodo n : p.nodos) {
                if (!n.hijos.isEmpty() || p.asig.containsKey(n.id) || n.set.size() < 2) continue;
                // Un lugar de 2 o más IV sin Pokémon nunca se queda así: se cría con cruces de tu PC; lo que siga
                // faltando sale por separado (1x31 sueltos, fáciles de atrapar)
                Tramo t = tramo(p, n, false);
                if (t != null) {
                    hecho = t;
                    break;
                }
            }
            if (hecho == null) return;
            aplicarTramo(p, hecho);
        }
    }

    /** ¿La cadena nueva tiene, en el mismo camino y con los mismos IV, cada paso que ya estaba hecho o criándose? */
    private boolean conservaAvance(PlanCria viejo, TNode nueva) {
        Map<Integer, String> cam = Motor.caminos(nueva);
        Map<String, List<Integer>> porCam = new HashMap<>();
        for (TNode n : Motor.nodesOf(nueva)) porCam.put(cam.get(n.id), n.set);
        for (Nodo n : viejo.nodos) {
            if (!viejo.hecho.contains(n.id) && !viejo.criando.containsKey(n.id)) continue;
            List<Integer> s = porCam.get(caminoDe(viejo, n.id));
            if (s == null || !new HashSet<>(s).equals(new HashSet<>(n.set))) return false;
        }
        return true;
    }

    /** «Buscar los que faltan»: lugares vacíos o cuyo Pokémon ya no está (sin tocar lo que se cría o está hecho). */
    public void rellenarPlan() {
        PlanCria p = planAqui();
        if (p == null || !pcActivo()) return;
        repartirPorPrioridad();
        rellenar(p);
        repartirPorPrioridad();
        armarFaltantes();
    }

    /** Pone Pokémon de tu PC en los lugares vacíos de un plan (sin tocar lo que usan las otras crianzas). */
    private void rellenar(PlanCria p) {
        Set<String> ocupados = new HashSet<>();
        for (PlanCria x : planesVigentes()) ocupados.addAll(x.asig.values());
        for (String u : p.shiny.values()) ocupados.add(u);
        // Cruce hecho que se quedó sin su cría (otra crianza se la llevó): vuelve la suya si sigue en tu PC;
        // si ya no está, el cruce vuelve a estar por criar
        for (Nodo n : p.nodos) {
            if (n.hijos.isEmpty() || n.padre == null || !p.hecho.contains(n.id) || p.asig.containsKey(n.id)) continue;
            p.faltan.remove(n.id);
            char g = sexoLugar(p, n);
            String vuelve = null;
            for (String u : p.info.keySet()) {
                Breeder b = porId.get(u);
                if (b == null || p.asig.containsValue(u) || p.shiny.containsValue(u) || !ivsDe(p, n.set, b) || !(b.g() == 'X' || b.g() == g)) continue;
                boolean libre = true;
                for (var e : planes.entrySet()) {
                    PlanCria x = e.getValue();
                    if (x != p && planVigente(e.getKey(), x) && enCurso(x).contains(u)) libre = false;
                }
                if (!libre) continue;
                vuelve = u;
                break;
            }
            if (vuelve != null) {
                // Si otra crianza la tenía puesta sin empezar, la suelta
                for (var e : planes.entrySet()) {
                    PlanCria x = e.getValue();
                    if (x == p) continue;
                    for (var it = x.asig.entrySet().iterator(); it.hasNext(); ) {
                        var a = it.next();
                        if (!a.getValue().equals(vuelve)) continue;
                        it.remove();
                        Nodo xn = x.nodo(a.getKey());
                        if (xn != null && xn.hijos.isEmpty()) x.faltan.add(a.getKey());
                    }
                }
                p.asig.put(n.id, vuelve);
                ocupados.add(vuelve);
            } else p.hecho.remove(n.id);
        }
        for (Nodo n : p.nodos) {
            if (n.padre == null || !n.hijos.isEmpty()) continue;
            String u = p.asig.get(n.id);
            if (u == null || p.criando.containsKey(n.padre) || p.hecho.contains(n.padre)) continue;
            // Se fue de tu stock, o estaba puesto con el otro sexo (de antes): el lugar queda libre
            if (!porId.containsKey(u) || (!n.sp && p.cambio.contains(u))) {
                p.asig.remove(n.id);
                p.faltan.add(n.id);
                p.cambio.remove(u);
                ocupados.remove(u);
            }
        }
        // Marcas de cambio de sexo viejas de Pokémon que ya no están en la crianza
        p.cambio.retainAll(p.asig.values());
        List<Breeder> libres = new ArrayList<>();
        for (Breeder b : stock()) if (!ocupados.contains(b.id())) libres.add(b);
        for (Lugar l : lugares(p, true)) {
            Breeder b = candidato(l, libres, p, true);
            if (b == null) continue;
            p.asig.put(l.id(), b.id());
            p.faltan.remove(l.id());
            ponerLugar(p, b, l.g());
            libres.remove(b);
        }
    }

    public void quitarPlan() {
        planes.remove(slot);
    }

    // ------------------------------------------------------------------ parejas del plan

    /** ¿Llegó este Pokémon después de que los padres de ese cruce se fueran a la guardería? */
    private boolean llegoDespues(PlanCria p, Nodo c, String id) {
        String t = p.criando.get(c.id);
        if (t == null) return false;
        long desdeCria;
        try {
            desdeCria = Instant.parse(t).toEpochMilli();
        } catch (Exception e) {
            return true;
        }
        Long d = desde.get(corto(id));
        // Misma lectura en que se fueron los padres (el huevo nació con la PC cerrada): cuenta
        return d != null && d >= desdeCria - 2000;
    }

    public static String corto(String id) {
        return id.length() > 8 ? id.substring(0, 8) : id;
    }

    public List<Nodo> crucesPlan(PlanCria p) {
        List<Nodo> out = new ArrayList<>();
        Nodo r = p.raiz();
        if (r != null) cruces(p, r, out);
        return out;
    }

    private void cruces(PlanCria p, Nodo n, List<Nodo> out) {
        for (int h : n.hijos) {
            Nodo k = p.nodo(h);
            if (k != null) cruces(p, k, out);
        }
        if (!n.hijos.isEmpty()) out.add(n);
    }

    /** hecho, espera, evolucionar, criando, lista, incompleta. */
    public String estadoCruce(PlanCria p, Nodo c) {
        if (p.hecho.contains(c.id)) return "hecho";
        if (p.shiny.containsKey(c.id)) return "shiny";
        String a = p.asig.get(c.hijos.get(0)), b = p.asig.get(c.hijos.get(1));
        boolean dittoLibre = b == null && p.esDitto(c.hijos.get(1));
        if (a == null || (b == null && !dittoLibre)) return "espera";
        for (int h : c.hijos) if (p.evo.contains(h)) return "evolucionar";
        if (p.criando.containsKey(c.id)) return "criando";
        boolean ea = porId.containsKey(a), eb = dittoLibre || porId.containsKey(b);
        return ea && eb ? "lista" : ea || eb ? "incompleta" : "criando";
    }

    public Map<Integer, Integer> numerosPlan(PlanCria p) {
        Map<Integer, Integer> m = new HashMap<>();
        int i = 0;
        for (Nodo c : crucesPlan(p)) if (!p.hecho.contains(c.id)) m.put(c.id, ++i);
        return m;
    }

    /** Un cruce que se puede hacer ya o está en marcha. */
    public record Activa(Nodo c, String st, int n) {
    }

    public List<Activa> parejasActivas(PlanCria p) {
        Map<Integer, Integer> num = numerosPlan(p);
        List<Activa> out = new ArrayList<>();
        for (Nodo c : crucesPlan(p)) {
            String st = estadoCruce(p, c);
            if (!st.equals("hecho") && !st.equals("espera")) out.add(new Activa(c, st, num.getOrDefault(c.id, 0)));
        }
        return out;
    }

    /** Brazal de cada padre: el IV del cruce que su pareja no trae. */
    public int brazalDe(PlanCria p, Nodo c, int idx) {
        Nodo a = p.nodo(c.hijos.get(0)), b = p.nodo(c.hijos.get(1));
        if (a == null || b == null) return -1;
        Nodo otro = idx == 0 ? b : a, este = idx == 0 ? a : b;
        for (int s : c.set) if (!otro.set.contains(s)) return s;
        return este.set.isEmpty() ? -1 : este.set.get(0);
    }

    public String ivTxt(PlanCria p, int s) {
        return s < 0 ? "" : p.val(s) + " " + Stats.ABR[s];
    }

    public String abrSet(PlanCria p, List<Integer> set) {
        if (set.isEmpty()) return "sin IV";
        List<String> l = new ArrayList<>();
        for (int s : set) l.add(ivTxt(p, s));
        return String.join(" + ", l);
    }

    public char sexoLugarDe(PlanCria p, Nodo n) {
        return sexoLugar(p, n);
    }

    public char generoDe(PlanCria p, String u, int idx, Nodo c) {
        String g = u == null ? null : p.genero.get(u);
        return g != null ? g.charAt(0) : sexoLugar(p, p.nodo(c.hijos.get(idx)));
    }

    /** La madre de un cruce: la que va en el lugar de hembra; si ese lugar espera una cría, la madre de esa cría. */
    private Info madreCruce(PlanCria p, Nodo c) {
        int i = -1;
        for (int k = 0; k < c.hijos.size(); k++) {
            Nodo n = p.nodo(c.hijos.get(k));
            if (n != null && sexoLugar(p, n) == 'F') {
                i = k;
                break;
            }
        }
        if (i < 0) i = 1;
        Nodo n = p.nodo(c.hijos.get(i));
        String u = p.asig.get(c.hijos.get(i));
        Info m = u == null ? null : p.info.get(u);
        if (m != null && m.dex != 0 && m.dex != 132) return m;
        if (m == null && n != null && !n.hijos.isEmpty()) return madreCruce(p, n);
        String uo = p.asig.get(c.hijos.get(1 - i));
        Info o = uo == null ? null : p.info.get(uo);
        return o != null && o.dex != 0 && o.dex != 132 ? o : null;
    }

    /** El Pokémon que nace de un cruce (la especie base de la madre); 0 si todavía no se sabe. */
    public int especieCria(PlanCria p, Nodo c) {
        Info m = madreCruce(p, c);
        return m == null || m.dex == 0 ? 0 : Especies.baseDe(m.dex);
    }

    /** Color de una crianza: el que elegiste o el de su puesto. */
    public String colorDe(CriaCfg c) {
        if (c != null && c.color != null && c.color.startsWith("#") && c.color.length() == 7) return c.color;
        int i = c == null ? 0 : Math.max(0, prioridad(c.id));
        return COLORES[i % COLORES.length];
    }

    /** Cambia el color de la crianza y de sus parejas. */
    public void ponerColor(CriaCfg c, String color) {
        c.color = color;
        PlanCria p = planes.get(c.id);
        if (p != null) p.color = colorDe(c);
    }

    /** Quita la crianza entera: sus parejas, su avance y lo elegido. Tus Pokémon no se tocan. */
    public void terminar(CriaCfg c) {
        planes.remove(c.id);
        slots.remove(c);
        if (slots.isEmpty()) {
            CriaCfg n = new CriaCfg();
            n.id = "a";
            slots.add(n);
        }
        slot = slots.get(0).id;
    }

    private Info padreInfo(PlanCria p, Nodo c, int idx) {
        String u = p.asig.get(c.hijos.get(idx));
        if (u == null) {
            Nodo n = p.nodo(c.hijos.get(idx));
            return n != null && !n.hijos.isEmpty() ? madreCruce(p, n) : null;
        }
        return p.info.get(u);
    }

    /** Los dos padres sin sexo (Golett con Bronzong): la cría puede salir de cualquiera de los dos, según cuál pusiste de hembra. */
    private boolean dosSinSexo(PlanCria p, Nodo c) {
        Info a = padreInfo(p, c, 0), b = padreInfo(p, c, 1);
        return a != null && b != null && a.g == 'X' && b.g == 'X';
    }

    /** Especies que pueden salir de un cruce: la familia de la madre (o de cualquiera de los dos si ninguno tiene sexo). */
    private Set<Integer> famPadres(PlanCria p, Nodo c) {
        Info m = madreCruce(p, c);
        if (m == null) return null;
        if (!dosSinSexo(p, c)) return Especies.familia(m.dex);
        Set<Integer> s = new HashSet<>(Especies.familia(m.dex));
        for (int k = 0; k < 2; k++) {
            Info o = padreInfo(p, c, k);
            if (o != null && o.dex != 0 && o.dex != 132) s.addAll(Especies.familia(o.dex));
        }
        return s;
    }

    public boolean criaSinSexo(PlanCria p, Nodo c) {
        Info m = madreCruce(p, c);
        return m != null && Especies.grDe(Especies.baseDe(m.dex)) == -1;
    }

    /** Sexo que debe tener la cría: 'M', 'F' o 0 (tu Pokémon final, o cría sin sexo). */
    private char sexoCria(PlanCria p, Nodo c) {
        return c.padre == null || criaSinSexo(p, c) ? 0 : sexoLugar(p, c);
    }

    private boolean ivExactos(PlanCria p, Nodo c, Breeder x) {
        int pide = 0;
        for (int s : c.set) if (p.val(s) == 31) pide++;
        return x.count31() == pide;
    }

    private boolean ivDelPaso(PlanCria p, Nodo c, Breeder x) {
        for (int s : c.set) if (x.iv()[s] != p.val(s)) return false;
        return true;
    }

    // ------------------------------------------------------------------ seguimiento

    /**
     * Con cada cambio de la PC: los dos padres se fueron = criando; aparece un Pokémon nuevo con los IV del paso = hecho
     * y la cría pasa a la siguiente pareja. Devuelve true si algo cambió.
     *
     * @param seguirShiny «Seguir con shiny»: una cría shiny sigue la crianza (si no, se guarda y ese paso se vuelve a armar)
     */
    public boolean seguirPlanes(boolean seguirShiny) {
        if (!pcActivo()) return false;
        Set<String> todos = new HashSet<>();
        for (PlanCria p : planesVigentes()) todos.addAll(p.asig.values());
        boolean cambio = false;
        PlanCria terminada = null;
        for (PlanCria p : planesVigentes()) {
            List<Nodo> cruces = crucesPlan(p);
            // Reparación: cría tomada antes que no es de la familia de los padres (si el cruce siguiente no empezó)
            for (Nodo c : cruces) {
                if (!p.hecho.contains(c.id)) continue;
                String u = p.asig.get(c.id);
                Info i = u == null ? null : p.info.get(u);
                if (i == null) continue;
                Set<Integer> fp = famPadres(p, c);
                if (fp == null || fp.contains(i.dex)) continue;
                Nodo pd = p.nodo(c.padre);
                if (pd != null && (p.hecho.contains(pd.id) || p.criando.containsKey(pd.id))) continue;
                todos.remove(u);
                p.asig.remove(c.id);
                p.hecho.remove(c.id);
                p.conf.remove(c.id);
                p.evo.remove(c.id);
                p.criando.put(c.id, Instant.now().toString());
                if (c.padre == null) p.fin = null;
                cambio = true;
            }
            // Reparación: paso marcado hecho con un Pokémon con IV de más mientras los dos padres seguían en tu PC
            for (Nodo c : cruces) {
                if (!p.hecho.contains(c.id)) continue;
                String u = p.asig.get(c.id);
                Breeder x = porId.get(u);
                if (x == null || ivExactos(p, c, x) || p.conf.contains(c.id)) continue;
                String a = p.asig.get(c.hijos.get(0)), b = p.asig.get(c.hijos.get(1));
                if (a == null || b == null || !porId.containsKey(a) || !porId.containsKey(b)) continue;
                Nodo pd = p.nodo(c.padre);
                if (pd != null && (p.hecho.contains(pd.id) || p.criando.containsKey(pd.id))) continue;
                todos.remove(u);
                p.asig.remove(c.id);
                p.hecho.remove(c.id);
                p.conf.remove(c.id);
                p.evo.remove(c.id);
                if (c.padre == null) p.fin = null;
                cambio = true;
            }
            // Reparación: paso marcado hecho mientras los dos padres siguen en tu PC (tomó un Pokémon que ya tenías)
            for (Nodo c : cruces) {
                if (!p.hecho.contains(c.id) || c.hijos.size() < 2 || p.conf.contains(c.id)) continue;
                String u = p.asig.get(c.id);
                String a = p.asig.get(c.hijos.get(0)), b = p.asig.get(c.hijos.get(1));
                if (u == null || a == null || b == null || !porId.containsKey(a) || !porId.containsKey(b)) continue;
                Nodo pd = p.nodo(c.padre);
                if (pd != null && (p.hecho.contains(pd.id) || p.criando.containsKey(pd.id))) continue;
                todos.remove(u);
                p.asig.remove(c.id);
                p.hecho.remove(c.id);
                p.conf.remove(c.id);
                p.evo.remove(c.id);
                if (c.padre == null) p.fin = null;
                cambio = true;
            }
            // Reparación: cría tomada con el sexo equivocado
            for (Nodo c : cruces) {
                if (!p.hecho.contains(c.id)) continue;
                String u = p.asig.get(c.id);
                Info i = u == null ? null : p.info.get(u);
                char hg = sexoCria(p, c);
                if (i == null || hg == 0 || i.g == hg || i.g == 'X') continue;
                Nodo pd = p.nodo(c.padre);
                if (pd != null && (p.hecho.contains(pd.id) || p.criando.containsKey(pd.id))) continue;
                todos.remove(u);
                p.asig.remove(c.id);
                p.hecho.remove(c.id);
                p.conf.remove(c.id);
                p.evo.remove(c.id);
                p.criando.put(c.id, Instant.now().toString());
                p.malSexo.add(c.id);
                cambio = true;
            }
            if (p.fin != null) continue;
            // Breeders que ya no sirven en su lugar (cruce sin empezar): muy raro, No usar, otro grupo huevo,
            // o que ya no están en tu stock aunque sigan en la PC (caja bloqueada, pareja a mano): el lugar queda libre
            for (Nodo n : p.nodos) {
                if (n.padre == null || !n.hijos.isEmpty()) continue;
                String u = p.asig.get(n.id);
                if (u == null || p.hecho.contains(n.padre) || p.criando.containsKey(n.padre)) continue;
                Breeder b = porId.get(u);
                if (b == null) {
                    if (!presentes.contains(u)) continue;   // se fue de verdad: lo decide el cruce (criando)
                    p.asig.remove(n.id);
                    p.faltan.add(n.id);
                    todos.remove(u);
                    cambio = true;
                    continue;
                }
                // En la guía de tu hembra valen los que no traen nada (Ditto, tu macho, tu hembra sin IV)
                if (n.guia != null || (n.sp && p.enGuia(n.id))) {
                    if (sirveLugar(lugarDe(p, n), b, p)) continue;
                    p.asig.remove(n.id);
                    p.faltan.add(n.id);
                    todos.remove(u);
                    cambio = true;
                    continue;
                }
                // Con más de un IV útil de sobra se gastaría de más en este paso (opción vieja): el lugar queda libre
                boolean deMas = !n.sp && (utiles(p, b) > n.set.size() + 1 || pierde31(p, n.set, b) > 1);
                if (!deMas && b.t() != 'S' && !(b.t() == 'U' && !n.sp) && (n.sp || encaja(p, n.id, b))) continue;
                p.asig.remove(n.id);
                p.faltan.add(n.id);
                todos.remove(u);
                cambio = true;
            }
            // Crías que evolucionaron: el mismo Pokémon ahora sirve de breeder
            for (Integer id : new ArrayList<>(p.evo)) {
                String u = p.asig.get(id);
                Breeder b = porId.get(u);
                if (b != null && b.t() != 'S' && encajaCria(p, id, b)) {
                    cambio = true;
                    if (listo(p, id, b)) terminada = p;
                    continue;
                }
                Info inf = u == null ? null : p.info.get(u);
                int[] iv = b != null ? b.iv() : inf != null ? inf.iv : null;
                int dex = b != null ? b.dex() : inf != null ? inf.dex : 0;
                if (iv == null || dex == 0) continue;
                Set<Integer> fam = Especies.familia(dex);
                Breeder otro = null;
                for (Breeder x : stock()) {
                    if (x.id().equals(u) || todos.contains(x.id()) || x.t() == 'S' || !fam.contains(x.dex()) || !encajaCria(p, id, x)) continue;
                    if (java.util.Arrays.equals(x.iv(), iv)) {
                        otro = x;
                        break;
                    }
                }
                if (otro == null) continue;
                todos.remove(u);
                todos.add(otro.id());
                p.asig.put(id, otro.id());
                cambio = true;
                if (listo(p, id, otro)) terminada = p;
            }
            for (Nodo c : cruces) {
                if (p.hecho.contains(c.id) || p.shiny.containsKey(c.id)) continue;
                String a = p.asig.get(c.hijos.get(0)), b = p.asig.get(c.hijos.get(1));
                // Cualquier Ditto sin 31 que no está en tu PC: cuenta como ya en la guardería
                if (b == null && p.esDitto(c.hijos.get(1))) b = "";
                if (a == null || b == null) continue;
                boolean evoH = false;
                for (int h : c.hijos) if (p.evo.contains(h)) evoH = true;
                if (evoH) continue;
                // Se fueron de verdad (no están en ninguna caja, tampoco en las bloqueadas): criando
                if (!presentes.contains(a) && !presentes.contains(b) && !p.criando.containsKey(c.id)) {
                    p.criando.put(c.id, Instant.now().toString());
                    cambio = true;
                }
                Set<Integer> fam = famPadres(p, c);
                if (fam == null) continue;
                char hg = sexoCria(p, c);
                Breeder cria = null, malaX = null;
                String mala = null;
                for (int pasada = 0; pasada < 3 && cria == null; pasada++) {
                    if (pasada == 2 && !p.criando.containsKey(c.id)) break;
                    // Una cría sin IV se parece a cualquiera: solo cuenta con los padres ya en la guardería
                    if (c.set.isEmpty() && !p.criando.containsKey(c.id)) break;
                    // Solo los que llegaron después de que los padres se fueron: nunca uno que ya tenías
                    if (!p.criando.containsKey(c.id)) break;
                    for (Breeder x : stock()) {
                        if (todos.contains(x.id()) || !fam.contains(x.dex()) || !(hg == 0 || x.g() == hg || x.g() == 'X') || !ivDelPaso(p, c, x)) continue;
                        if (!llegoDespues(p, c, x.id())) continue;
                        // Con los datos del huevo: la cría tiene que salir de un huevo de esta familia (especie, IVs, sexo)
                        if (huevoDe(p, c, fam, x) == null && huevoPendiente(p, c, fam)) continue;
                        boolean nuevo = !p.vistos.contains(corto(x.id()));
                        boolean es = (pasada == 0 && nuevo && ivExactos(p, c, x)) || (pasada == 1 && ivExactos(p, c, x)) || (pasada == 2 && nuevo);
                        if (!es) continue;
                        // La cría no sirve para seguir: shiny (con «Seguir con shiny» apagado), castrada, de otro tamaño, o
                        // de otra especie en tu línea (dos sin sexo con la hembra al revés). Se guarda con un aviso y el
                        // mismo cruce sigue: los padres siguen en la guardería y la próxima cría buena es la que cuenta
                        String m = malaCria(p, c, x, seguirShiny);
                        if (m != null) {
                            if (nuevo && mala == null) {
                                mala = m;
                                malaX = x;
                            }
                            continue;
                        }
                        // Una cría igual sirve a otra crianza cuya pareja fue antes a la guardería: es de esa
                        if (otraAntes(p, c, x)) continue;
                        cria = x;
                        break;
                    }
                }
                if (cria == null && mala != null) {
                    // Los padres se perdieron al criar: un shiny espera que decidas; lo demás se repite con Pokémon nuevos
                    p.vistos.add(corto(malaX.id()));
                    if (malaX.why() == 'h') p.shiny.put(c.id, malaX.id());
                    else {
                        p.malCria.put(c.id, mala);
                        rearmar(p, c, todos);
                        rellenar(p);
                        todos.addAll(p.asig.values());
                    }
                    cambio = true;
                    continue;
                }
                if (cria == null) {
                    // Nació con los IV del paso pero del otro sexo: hay que criar otra
                    if (hg != 0 && !p.malSexo.contains(c.id)) {
                        for (Breeder x : stock()) {
                            if (p.vistos.contains(corto(x.id())) || todos.contains(x.id()) || !llegoDespues(p, c, x.id())) continue;
                            if (fam.contains(x.dex()) && !(x.g() == hg || x.g() == 'X') && ivDelPaso(p, c, x)) {
                                p.malSexo.add(c.id);
                                cambio = true;
                                break;
                            }
                        }
                    }
                    continue;
                }
                p.malSexo.remove(c.id);
                p.malCria.remove(c.id);
                String usado = huevoDe(p, c, fam, cria);
                if (usado != null && !usado.isEmpty()) huevos.remove(usado);
                p.asig.put(c.id, cria.id());
                p.hecho.add(c.id);
                p.conf.add(c.id);
                p.criando.remove(c.id);
                todos.add(cria.id());
                p.info.put(cria.id(), new Info(cria.dex(), cria.n(), cria.g(), cria.iv()));
                boolean shinyOk = cria.why() == 'h' && seguirShiny;
                // En la guía tu hembra sin IV (o con uno) no es breeder por eso, pero sirve tal cual
                boolean guiaCria = (c.guia != null || p.enGuia(c.id)) && guiaOk(cria);
                if (guiaCria) {
                    if (c.padre == null) p.fin = Instant.now().toString();
                } else if (cria.t() == 'S' && !shinyOk ? c.padre != null : !encajaCria(p, c.id, cria)) p.evo.add(c.id);
                else if (c.padre == null) {
                    p.fin = Instant.now().toString();
                    terminada = p;
                }
                cambio = true;
            }
            for (Breeder x : stock()) p.vistos.add(corto(x.id()));
        }
        if (terminada != null) onTerminada.accept(terminada.nombre);
        return cambio;
    }

    /** ¿Esta cría sirve tal cual para ese cruce? (familia de los padres, sexo pedido e IV exactos del paso) */
    private boolean criaSirve(PlanCria p, Nodo c, Breeder x) {
        Set<Integer> fam = famPadres(p, c);
        if (fam == null || !fam.contains(x.dex())) return false;
        char hg = sexoCria(p, c);
        return (hg == 0 || x.g() == hg || x.g() == 'X') && ivExactos(p, c, x);
    }

    private static Instant cuando(PlanCria p, int id) {
        try {
            String t = p.criando.get(id);
            return t == null ? null : Instant.parse(t);
        } catch (Exception e) {
            return null;
        }
    }

    /** Otra crianza espera una cría igual y su pareja salió de tu PC antes que la de este cruce. */
    private boolean otraAntes(PlanCria p, Nodo c, Breeder x) {
        Instant yo = cuando(p, c.id);
        for (PlanCria q : planesVigentes()) {
            if (q == p || q.fin != null) continue;
            for (Nodo d : crucesPlan(q)) {
                if (q.hecho.contains(d.id) || q.shiny.containsKey(d.id)) continue;
                Instant ella = cuando(q, d.id);
                if (ella == null || (yo != null && !ella.isBefore(yo))) continue;
                if (criaSirve(q, d, x)) return true;
            }
        }
        return false;
    }

    /** Una cría que tomó otra crianza y también sirve a este cruce que está criando. */
    public record CriaAjena(String slot, String nombre, int nodo, String uid) {
    }

    public CriaAjena criaDeOtra(PlanCria p, Nodo c) {
        if (p == null || c == null || p.hecho.contains(c.id) || !p.criando.containsKey(c.id)) return null;
        for (var e : planes.entrySet()) {
            PlanCria q = e.getValue();
            if (q == p || !planVigente(e.getKey(), q)) continue;
            for (Nodo d : crucesPlan(q)) {
                if (!q.hecho.contains(d.id)) continue;
                Nodo qd = q.nodo(d.padre);
                if (qd == null || q.hecho.contains(qd.id) || q.criando.containsKey(qd.id)) continue;   // ya la usó
                String u = q.asig.get(d.id);
                Breeder x = u == null ? null : porId.get(u);
                if (x != null && criaSirve(p, c, x)) return new CriaAjena(e.getKey(), q.nombre, d.id, u);
            }
        }
        return null;
    }

    /** La cría es de esta crianza: pasa aquí y la otra vuelve a esperar la suya. */
    public void tomarCria(PlanCria p, Nodo c, CriaAjena a) {
        PlanCria q = planes.get(a.slot());
        Breeder x = porId.get(a.uid());
        if (p == null || q == null || x == null || !a.uid().equals(q.asig.get(a.nodo()))) return;
        q.asig.remove(a.nodo());
        q.hecho.remove(a.nodo());
        q.evo.remove(a.nodo());
        q.criando.put(a.nodo(), Instant.now().toString());
        p.asig.put(c.id, x.id());
        p.hecho.add(c.id);
        p.criando.remove(c.id);
        p.malSexo.remove(c.id);
        p.malCria.remove(c.id);
        p.info.put(x.id(), new Info(x.dex(), x.n(), x.g(), x.iv()));
        if (!encajaCria(p, c.id, x)) p.evo.add(c.id);
        else if (c.padre == null) p.fin = Instant.now().toString();
    }

    private boolean listo(PlanCria p, int id, Breeder b) {
        p.evo.remove(id);
        p.info.put(b.id(), new Info(b.dex(), b.n(), b.g(), b.iv()));
        Nodo n = p.nodo(id);
        if (n != null && n.padre == null) {
            p.fin = Instant.now().toString();
            return true;
        }
        return false;
    }

    /**
     * El cruce c no dio una cría que sirva y sus padres se perdieron: c y lo que había debajo vuelven a estar por criar.
     * Los Pokémon que siguen en tu PC se quedan en su lugar; los que se gastaron dejan su lugar en «Falta».
     */
    private void rearmar(PlanCria p, Nodo c, Set<String> todos) {
        p.criando.remove(c.id);
        p.hecho.remove(c.id);
        p.conf.remove(c.id);
        p.evo.remove(c.id);
        for (Nodo n : subarbol(p, c.id)) {
            if (n.id == c.id) continue;
            p.hecho.remove(n.id);
            p.criando.remove(n.id);
            p.evo.remove(n.id);
            String u = p.asig.get(n.id);
            if (u != null && !porId.containsKey(u)) {
                p.asig.remove(n.id);
                todos.remove(u);
                if (n.hijos.isEmpty()) p.faltan.add(n.id);
            }
        }
    }

    /** Salió shiny en ese cruce y decides usarlo: la cadena sigue con él. */
    public void usarShiny(int cruce) {
        PlanCria p = planAqui();
        if (p == null || !p.shiny.containsKey(cruce)) return;
        String u = p.shiny.remove(cruce);
        Nodo c = p.nodo(cruce);
        Breeder x = porId.get(u);
        if (c == null || x == null) return;
        p.malCria.remove(c.id);
        p.malSexo.remove(c.id);
        p.asig.put(c.id, u);
        p.hecho.add(c.id);
        p.criando.remove(c.id);
        p.info.put(u, new Info(x.dex(), x.n(), x.g(), x.iv()));
        if (!encajaCria(p, c.id, x)) p.evo.add(c.id);
        else if (c.padre == null) {
            p.fin = Instant.now().toString();
            onTerminada.accept(p.nombre);
        }
    }

    /** Salió shiny en ese cruce y prefieres guardarlo: el paso se repite con Pokémon nuevos de tu PC. */
    public void repetirShiny(int cruce) {
        PlanCria p = planAqui();
        if (p == null || !p.shiny.containsKey(cruce)) return;
        p.shiny.remove(cruce);
        Nodo c = p.nodo(cruce);
        if (c == null) return;
        p.malCria.remove(c.id);
        rearmar(p, c, new HashSet<>());
        rellenar(p);
    }

    /** Por qué esta cría no sirve para seguir la cadena (null si sirve). */
    private String malaCria(PlanCria p, Nodo c, Breeder x, boolean seguirShiny) {
        if (c.padre != null && x.t() == 'S') {
            if (x.why() == 'h' && !seguirShiny) return "Salió shiny";
            if (x.why() == 'c') return "Salió castrada y no puede criar: se repite este paso";
            if (x.why() == 't') return "Salió de otro tamaño y no puede criar: se repite este paso";
        }
        if (c.sp && dosSinSexo(p, c) && !Especies.familia(p.dex).contains(x.dex()))
            return "Salió " + x.n() + ", no tu línea: se repite este paso. Pon a " + p.nombre + " en la casilla de hembra";
        return null;
    }

    // ------------------------------------------------------------------ opciones (Pokémon con más IV)

    public String caminoDe(PlanCria p, int id) {
        Nodo n = p.nodo(id);
        StringBuilder cam = new StringBuilder();
        while (n != null && n.padre != null) {
            Nodo pd = p.nodo(n.padre);
            cam.insert(0, pd.hijos.get(0) == n.id ? 'A' : 'B');
            n = pd;
        }
        return "r" + cam;
    }

    public List<Nodo> subarbol(PlanCria p, int id) {
        List<Nodo> out = new ArrayList<>();
        sub(p, id, out);
        return out;
    }

    private void sub(PlanCria p, int id, List<Nodo> out) {
        Nodo n = p.nodo(id);
        if (n == null) return;
        out.add(n);
        for (int h : n.hijos) sub(p, h, out);
    }

    /**
     * Un Pokémon tuyo con más IV de los que pide un paso, que te ahorra cruces.
     *
     * @param set    los IV del paso que ocuparía
     * @param nodo   el paso de tu cadena que ocupa; null si la cadena se rearma a su alrededor
     * @param g      el sexo con que va (si no es el suyo, se paga el cambio)
     * @param cruces cruces que te ahorras
     * @param faltan lugares vacíos de menos
     * @param pierde cruces ya hechos o criándose que dejan de hacer falta
     */
    public record Opcion(Breeder b, List<Integer> set, Integer nodo, char g, int cruces, int faltan, int pierde, Integer tramo) {
        public Opcion(Breeder b, List<Integer> set, Integer nodo, char g, int cruces, int faltan, int pierde) {
            this(b, set, nodo, g, cruces, faltan, pierde, null);
        }

        public boolean rehace() {
            return nodo == null;
        }
    }

    private record OpRes(String slot, String key, List<Opcion> val) {
    }

    /** Las opciones que rearman la cadena se calculan aparte (tardan segundos): el juego no se congela. */
    private static final java.util.concurrent.ExecutorService OPCIONES = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "OrganizerPC opciones de crianza");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });
    private static final com.google.gson.Gson COPIA = new com.google.gson.Gson();
    /** Pruebas: calcula en el momento. */
    public static boolean sincrono;
    private volatile OpRes opRes;
    private volatile String opPend;

    /** Opciones de tu crianza: en un paso que ya existe o rearmando la cadena (con todos sus IV o uno menos). */
    public List<Opcion> opcionesPC(PlanCria p) {
        if (!pcActivo() || p == null) return List.of();
        List<Opcion> nodo = opcionesNodo(p);
        if (p != planAqui() || p.fin != null || !p.clave.equals(claveCadena())) return nodo;
        String k = slot + "|" + stockVer + "|" + p.nodos.size() + "|" + p.asig + "|" + p.hecho + "|" + p.criando.keySet() + "|" + p.fijo + "|" + usadosOtras();
        OpRes r = opRes;
        if (r != null && k.equals(r.key())) return r.val();
        if (sincrono) {
            List<Opcion> v = calcOpciones(p, nodo);
            opRes = new OpRes(slot, k, v);
            return v;
        }
        // Una a la vez sobre una copia de tus crianzas; mientras tanto se ven las de antes (o las de un paso)
        if (opPend == null) {
            Crianzas cp = copia();
            String s = slot;
            opPend = k;
            OPCIONES.execute(() -> {
                try {
                    PlanCria q = cp.planes.get(s);
                    opRes = new OpRes(s, k, cp.calcOpciones(q, cp.opcionesNodo(q)));
                } catch (Throwable e) {
                    opRes = new OpRes(s, k, List.of());
                } finally {
                    opPend = null;
                }
            });
        }
        return r != null && r.slot().equals(slot) ? r.val() : nodo;
    }

    private volatile PlanCria elegido;
    private volatile String elegidoSlot;
    private volatile boolean eligiendo;

    public boolean eligiendo() {
        return eligiendo;
    }

    /** Elegir otra vez en otro hilo (tarda un par de segundos con muchos Pokémon): el juego no se congela. */
    public void elegirOtraVez() {
        if (eligiendo) return;
        if (sincrono) {
            crearPlan(true);
            return;
        }
        Crianzas cp = copia();
        String s = slot;
        eligiendo = true;
        OPCIONES.execute(() -> {
            try {
                cp.crearPlan(true);
                elegidoSlot = s;
                elegido = cp.planes.get(s);
            } catch (Throwable e) {
                elegido = null;
            } finally {
                eligiendo = false;
            }
        });
    }

    /** En el hilo del juego: pone la cadena que se eligió aparte. true si cambió algo. */
    public boolean recogerEleccion() {
        PlanCria e = elegido;
        if (e == null) return false;
        elegido = null;
        if (!e.clave.equals(planes.containsKey(elegidoSlot) ? planes.get(elegidoSlot).clave : e.clave)) return false;
        planes.put(elegidoSlot, e);
        repartirPorPrioridad();
        return true;
    }

    /** Copia de tus crianzas y tu PC para calcular en otro hilo sin tocar las de verdad. */
    private Crianzas copia() {
        Crianzas c = new Crianzas();
        for (CriaCfg x : slots) {
            CriaCfg y = COPIA.fromJson(COPIA.toJson(x), CriaCfg.class);
            y.normalize();
            c.slots.add(y);
        }
        for (var e : planes.entrySet()) {
            PlanCria y = COPIA.fromJson(COPIA.toJson(e.getValue()), PlanCria.class);
            y.normalize();
            c.planes.put(e.getKey(), y);
        }
        c.slot = slot;
        c.stock = stock;
        c.porId.putAll(porId);
        c.presentes = new HashSet<>(presentes);
        c.desde.putAll(desde);
        c.desdeIniciado = desdeIniciado;
        c.huevos.putAll(huevos);
        c.stockVer = stockVer;
        return c;
    }

    private List<Opcion> calcOpciones(PlanCria p, List<Opcion> nodo) {
        Map<String, Opcion> mejor = new LinkedHashMap<>();
        for (Opcion o : nodo) mejor.put(o.b().id(), o);
        int ahora = 0;
        for (Nodo c : crucesPlan(p)) if (!p.hecho.contains(c.id)) ahora++;
        int faltaAhora = 0;
        for (Lugar l : lugares(p, false)) if (!p.asig.containsKey(l.id())) faltaAhora++;
        List<Integer> ps = cfg().picked();
        for (String id : extrasLibres(p)) {
            PlanRes r = planPC(null, Set.of(id));
            String cam = null;
            for (var e : r.picks().entrySet()) if (e.getValue().equals(id)) cam = e.getKey();
            if (cam == null) continue;
            TNode root = Motor.buildChain(ps, r.plan());
            Map<Integer, String> cams = Motor.caminos(root);
            TNode donde = null;
            int nuevos = 0, guarda = 0;
            Map<String, Nodo> viejoPorCam = new HashMap<>();
            for (Nodo n : p.nodos) viejoPorCam.put(caminoDe(p, n.id), n);
            for (TNode n : Motor.nodesOf(root)) {
                if (cam.equals(cams.get(n.id))) donde = n;
                if (n.kids.isEmpty()) continue;
                Nodo o = viejoPorCam.get(cams.get(n.id));
                if (o != null && p.hecho.contains(o.id) && new HashSet<>(o.set).equals(new HashSet<>(n.set))) guarda++;
                else nuevos++;
            }
            if (donde == null) continue;
            int ahorra = ahora - nuevos, menos = faltaAhora - r.c()[0];
            if (ahorra <= 0 && !(ahorra == 0 && menos > 0)) continue;
            Opcion prev = mejor.get(id);
            if (prev != null && prev.cruces() >= ahorra) continue;
            int pierde = 0;
            for (Nodo c : crucesPlan(p)) if ((p.hecho.contains(c.id) || p.criando.containsKey(c.id))) pierde++;
            pierde -= guarda;
            for (Nodo c : crucesPlan(p)) if (p.criando.containsKey(c.id)) {
                for (TNode n : Motor.nodesOf(root)) if (caminoDe(p, c.id).equals(cams.get(n.id)) && new HashSet<>(c.set).equals(new HashSet<>(n.set))) pierde--;
            }
            mejor.put(id, new Opcion(porId.get(id), new ArrayList<>(donde.set), null, Motor.sexoLugar(donde), ahorra, Math.max(0, menos), Math.max(0, pierde)));
        }
        // Tramos que se rearman con menos cruces: la opción lleva al Pokémon con más IV de los que entran
        for (Nodo n : p.nodos) {
            if (n.hijos.isEmpty() || !vale(p, n)) continue;
            Tramo t = tramo(p, n);
            if (t == null || !t.gana()) continue;
            Map<String, String> plan = new LinkedHashMap<>(), picks = new LinkedHashMap<>();
            String cam0 = caminoDe(p, n.id);
            aplanar(t.r(), cam0, plan, picks);
            Map<String, Integer> masc = new HashMap<>();
            mascaras(t.r(), cam0, maskDe(n.set, ps), ps, masc);
            Breeder clave = null;
            int sobra = -1;
            String camClave = null;
            for (var e : picks.entrySet()) {
                Breeder b = porId.get(e.getValue());
                if (b == null) continue;
                int sb = utiles(p, b) - Integer.bitCount(masc.getOrDefault(e.getKey(), 0));
                if (sb > sobra) {
                    sobra = sb;
                    clave = b;
                    camClave = e.getKey();
                }
            }
            if (clave == null) continue;
            List<Integer> set = new ArrayList<>();
            int mk = masc.getOrDefault(camClave, 0);
            for (int i = 0; i < ps.size(); i++) if ((mk & (1 << i)) != 0) set.add(ps.get(i));
            char g = camClave.endsWith("A") ? 'M' : 'F';
            Opcion prev = mejor.get(clave.id());
            if (prev != null && prev.cruces() >= t.ahorra()) continue;
            mejor.put(clave.id(), new Opcion(clave, set, null, g, t.ahorra(), Math.max(0, t.faltanAhora() - t.faltanNuevos()), t.pierde(), n.id));
        }
        // Cada opción se prueba de verdad sobre una copia: solo sale si ahorra cruces y no te deja sin nadie en otro lugar
        int[] antes = medida(p);
        List<Opcion> out = new ArrayList<>();
        for (Opcion o : mejor.values()) {
            if (o.nodo() != null && o.tramo() == null) {
                out.add(o);
                continue;
            }
            Crianzas cp = copia();
            cp.aplicar(o);
            PlanCria q = cp.planAqui();
            if (q == null) continue;
            int[] luego = cp.medida(q);
            if (luego[1] > antes[1] || luego[0] >= antes[0] && !(luego[0] == antes[0] && luego[1] < antes[1])) continue;
            out.add(new Opcion(o.b(), o.set(), o.nodo(), o.g(), antes[0] - luego[0], antes[1] - luego[1], o.pierde(), o.tramo()));
        }
        out.sort((a, b) -> b.cruces() - a.cruces());
        return out;
    }

    /** {cruces sin hacer, Pokémon que te faltan} del plan. */
    private int[] medida(PlanCria p) {
        int cr = 0, fa = 0;
        for (Nodo c : crucesPlan(p)) if (!p.hecho.contains(c.id)) cr++;
        for (Falta f : faltanPlan(p)) fa += f.m() + f.f();
        return new int[]{cr, fa};
    }

    private void aplicar(Opcion o) {
        if (o.tramo() != null) usarTramo(o.tramo());
        else if (o.rehace()) usarRehacer(o.b().id());
        else usarOpcion(o.nodo(), o.b().id());
    }

    /**
     * Usar una opción de Puedes ahorrar cruces. Si al usarla te faltaría alguien más o no ahorra cruces, la cadena
     * se queda como estaba y devuelve false.
     */
    public boolean usar(Opcion o) {
        PlanCria p = planAqui();
        if (p == null) return false;
        String s = slot;
        PlanCria antes = COPIA.fromJson(COPIA.toJson(p), PlanCria.class);
        antes.normalize();
        int[] m0 = medida(p);
        aplicar(o);
        PlanCria q = planes.get(s);
        int[] m1 = q == null ? new int[]{Integer.MAX_VALUE, Integer.MAX_VALUE} : medida(q);
        if (m1[1] > m0[1] || (m1[0] >= m0[0] && !(m1[0] == m0[0] && m1[1] < m0[1]))) {
            planes.put(s, antes);
            repartirPorPrioridad();
            return false;
        }
        return true;
    }

    /** Tus Pokémon libres con IV de más que sirven para esta crianza (al menos 2 de sus IV). */
    private List<String> extrasLibres(PlanCria p) {
        Set<String> usados = new HashSet<>(usadosOtras());
        if (p != null) usados.addAll(p.asig.values());
        CriaCfg c = cfg();
        List<String> out = new ArrayList<>();
        for (Breeder b : pcBreeders()) {
            if (usados.contains(b.id()) || b.t() != 'B' || Especies.lineaUnSexo(b.dex()) || !grupoOk(b)) continue;
            int n = 0;
            for (int s : c.picked()) if (b.iv()[s] == c.val[s]) n++;
            if (n >= 2 && !(familiaSp().contains(b.dex()) && b.g() != 'M')) out.add(b.id());
        }
        return out;
    }

    /** Usar una opción que rearma la cadena: la mejor cadena con ese Pokémon dentro. */
    public void usarRehacer(String uid) {
        crearPlan(true, uid);
    }

    private List<Opcion> opcionesNodo(PlanCria p) {
        Set<String> usados = new HashSet<>();
        for (PlanCria x : planesVigentes()) usados.addAll(x.asig.values());
        List<Breeder> libres = new ArrayList<>();
        for (Breeder b : pcBreeders()) if (!usados.contains(b.id()) && !Especies.lineaUnSexo(b.dex()) && grupoOk(b)) libres.add(b);
        List<Opcion> out = new ArrayList<>();
        Set<String> tomados = new HashSet<>();
        Set<Integer> tapados = new HashSet<>();
        for (Nodo n : p.nodos) {
            if (n.padre == null || p.asig.containsKey(n.id) || tapados.contains(n.id)) continue;
            if (n.guia != null || p.enGuia(n.id)) continue;
            List<Nodo> sub = subarbol(p, n.id);
            boolean empezado = false;
            for (Nodo x : sub) if (p.hecho.contains(x.id) || p.criando.containsKey(x.id)) empezado = true;
            if (empezado) continue;
            char g = sexoLugar(p, n);
            Nodo pd = p.nodo(n.padre);
            char hijoG = pd != null && pd.padre != null ? sexoLugar(p, pd) : 0;
            String rol = n.sp ? "L" : g == 'M' ? "A" : (hijoG == 'M' ? "BM" : "BF");
            Breeder mejor = null;
            int mejorExtra = 0;
            for (Breeder b : libres) {
                if (tomados.contains(b.id()) || !ivsDe(p, n.set, b) || !sirveRol(b, rol) || !encaja(p, n.id, b)) continue;
                int extra = b.ivTotales() - n.set.size();
                // Solo en un paso con todos sus IV útiles o con uno menos: nunca se gasta un 5x31 en un paso de 3
                if (extra <= 0 || utiles(p, b) > n.set.size() + 1 || pierde31(p, n.set, b) > 1) continue;
                if (mejor == null || extra < mejorExtra) {
                    mejor = b;
                    mejorExtra = extra;
                }
            }
            if (mejor == null) continue;
            tomados.add(mejor.id());
            for (Nodo x : sub) if (x.id != n.id) tapados.add(x.id);
            int cr = 0, fa = 0;
            for (Nodo x : sub) {
                if (!x.hijos.isEmpty()) cr++;
                else if (!p.asig.containsKey(x.id)) fa++;
            }
            out.add(new Opcion(mejor, new ArrayList<>(n.set), n.id, g, cr, fa, 0));
        }
        return out;
    }

    /**
     * Cuántos IV buenos de este Pokémon se pierden en un paso con esos IV: sus 31 que el paso no lleva en 31, y sus 0
     * que la crianza pide en 0 y el paso no lleva. Un 5x31 en un paso de 4 pierde uno; un Rhyperior 4x31 en un paso de 2
     * pierde dos y no se usa solo. Un 0 VEL en una crianza con 0 VEL vale como un 31; si la crianza no pide 0, no vale nada.
     * val: lo que pide la crianza en esa stat (-1 si no la pide).
     */
    static int pierde31(int[] iv, java.util.Collection<Integer> set, java.util.function.IntUnaryOperator val) {
        int k = 0;
        for (int s = 0; s < 6; s++) {
            if (iv[s] == 31 && !(set.contains(s) && val.applyAsInt(s) == 31)) k++;
            else if (iv[s] == 0 && val.applyAsInt(s) == 0 && !set.contains(s)) k++;
        }
        return k;
    }

    private static int pierde31(PlanCria p, List<Integer> set, Breeder b) {
        return pierde31(b.iv(), set, s -> p.val.containsKey(s) ? p.val(s) : -1);
    }

    /** IV de este Pokémon que sirven a la crianza (los que eliges, con su valor). */
    private static int utiles(PlanCria p, Breeder b) {
        int k = 0;
        for (int s : p.val.keySet()) if (b.iv()[s] == p.val(s)) k++;
        return k;
    }

    private static boolean ivsDe(PlanCria p, List<Integer> set, Breeder b) {
        for (int s : set) if (b.iv()[s] != p.val(s)) return false;
        return true;
    }

    /** Usar la opción: ese paso pasa a ser tu Pokémon y lo que había debajo deja de criarse. */
    public void usarOpcion(int nodeId, String uid) {
        PlanCria p = planAqui();
        if (p == null) return;
        Nodo n = p.nodo(nodeId);
        Breeder b = porId.get(uid);
        if (n == null || b == null) return;
        String cam = caminoDe(p, nodeId);
        Set<Integer> quitar = new HashSet<>();
        for (Nodo x : subarbol(p, nodeId)) {
            if (x.id == nodeId) continue;
            quitar.add(x.id);
            p.asig.remove(x.id);
            p.faltan.remove(x.id);
            p.hecho.remove(x.id);
            p.criando.remove(x.id);
            p.evo.remove(x.id);
        }
        p.nodos.removeIf(x -> quitar.contains(x.id));
        n.hijos = new ArrayList<>();
        p.asig.put(n.id, b.id());
        ponerLugar(p, b, sexoLugar(p, n));
        p.fijo.keySet().removeIf(k -> k.length() > cam.length() && k.startsWith(cam));
        if (n.set.size() > 1) p.fijo.put(cam, String.valueOf(sexoLugar(p, n)));
        else p.fijo.remove(cam);
    }

    // ------------------------------------------------------------------ lo que falta y el precio

    /** Lo que falta conseguir: IV del lugar, si es la hembra de tu línea, y cuántos machos y hembras. */
    public record Falta(List<Integer> set, boolean sp, int m, int f) {
    }

    public List<Falta> faltanPlan(PlanCria p) {
        Map<String, int[]> g = new LinkedHashMap<>();
        Map<String, Nodo> rep = new LinkedHashMap<>();
        for (Nodo n : p.nodos) {
            if (n.padre == null || !n.hijos.isEmpty() || p.asig.containsKey(n.id) || p.hecho.contains(n.padre) || p.criando.containsKey(n.padre)) continue;
            if ("ditto".equals(n.guia)) continue;
            String k = (n.sp ? "L" : "") + n.set;
            int[] c = g.computeIfAbsent(k, q -> new int[2]);
            rep.putIfAbsent(k, n);
            c[sexoLugar(p, n) == 'M' ? 0 : 1]++;
        }
        List<Falta> out = new ArrayList<>();
        for (var e : g.entrySet()) {
            Nodo n = rep.get(e.getKey());
            out.add(new Falta(n.set, n.sp, e.getValue()[0], e.getValue()[1]));
        }
        return out;
    }

    /** Antes de elegir parejas: lo que falta según la ruta de planPC (lugares sin Pokémon tuyo). */
    public List<Falta> faltanRuta() {
        TNode root = arbol();
        if (root == null || !planPCActivo()) return List.of();
        Map<String, String> picks = planPC().picks();
        Map<Integer, String> cam = Motor.caminos(root);
        Map<String, int[]> g = new LinkedHashMap<>();
        Map<String, TNode> rep = new LinkedHashMap<>();
        for (TNode n : Motor.nodesOf(root)) {
            if (n.parent == null || !n.kids.isEmpty() || picks.containsKey(cam.get(n.id))) continue;
            String k = (n.sp ? "L" : "") + n.set;
            int[] c = g.computeIfAbsent(k, q -> new int[2]);
            rep.putIfAbsent(k, n);
            c[Motor.sexoLugar(n) == 'M' ? 0 : 1]++;
        }
        List<Falta> out = new ArrayList<>();
        for (var e : g.entrySet()) {
            TNode n = rep.get(e.getKey());
            out.add(new Falta(n.set, n.sp, e.getValue()[0], e.getValue()[1]));
        }
        return out;
    }

    /** Precio de la cadena: 2 brazales por cruce y el sexo elegido de cada cría intermedia. {cruces, brazales, géneros, total}. */
    public static int[] precio(int cruces) {
        int b = 2 * cruces, g = Math.max(0, cruces - 1);
        return new int[]{cruces, b, g, (b + g) * PRECIO};
    }

    // ------------------------------------------------------------------ marcas para la PC (mismo formato que parejas.json)

    private String gTxt(char g) {
        return g == 'M' ? "macho" : "hembra";
    }

    private String salgaTxt(PlanCria p, Nodo c) {
        return criaSinSexo(p, c) ? "sin sexo, sirve de macho o hembra" : "que salga " + gTxt(sexoLugar(p, c));
    }

    private String ini(PlanCria p) {
        return (p.nombre == null || p.nombre.isEmpty() ? "C" : p.nombre.substring(0, 1)).toUpperCase(java.util.Locale.ROOT);
    }

    public List<String> criaNotas(PlanCria p, Nodo c, Map<Integer, Integer> num) {
        List<String> out = new ArrayList<>();
        Nodo pd = p.nodo(c.padre);
        if (pd == null) {
            out.add("Su cría: tu Pokémon final, " + abrSet(p, c.set));
            return out;
        }
        if (p.esDitto(c.hijos.get(1)) && p.asig.get(c.hijos.get(1)) == null) out.add("Con cualquier Ditto sin ningún 31");
        out.add("Su cría: " + abrSet(p, c.set) + ", " + salgaTxt(p, c));
        out.add("Después cría en " + ini(p) + num.getOrDefault(pd.id, 0));
        if (p.malSexo.contains(c.id)) out.add("La que nació no es " + gTxt(sexoLugar(p, c)) + ": cría otra");
        if (p.malCria.containsKey(c.id)) out.add(p.malCria.get(c.id));
        return out;
    }

    private void criaMod(JsonObject o, PlanCria p, Nodo c, Map<Integer, Integer> num) {
        Nodo pd = p.nodo(c.padre);
        o.addProperty("hg", pd == null ? "" : criaSinSexo(p, c) ? "X" : String.valueOf(sexoLugar(p, c)));
        o.addProperty("sig", pd == null ? "" : ini(p) + num.getOrDefault(pd.id, 0));
    }

    private static JsonArray arr(List<String> l) {
        JsonArray a = new JsonArray();
        for (String s : l) a.add(s);
        return a;
    }

    /** Todas las crianzas con parejas, en el formato que entiende {@code WikiPairs.parse}. */
    public JsonObject parejasJson() {
        JsonObject root = new JsonObject();
        root.addProperty("v", 1);
        JsonArray cs = new JsonArray();
        for (PlanCria p : planesVigentes()) {
            if (p.fin != null) continue;
            JsonObject cr = new JsonObject();
            cr.addProperty("id", p.id);
            cr.addProperty("nombre", p.nombre);
            cr.addProperty("color", p.color);
            Map<Integer, Integer> num = numerosPlan(p);
            JsonArray pares = new JsonArray(), reservados = new JsonArray(), opciones = new JsonArray();
            for (Activa a : parejasActivas(p)) {
                Nodo c = a.c();
                String ua = p.asig.get(c.hijos.get(0)), ub = p.asig.get(c.hijos.get(1));
                JsonObject o = new JsonObject();
                o.addProperty("n", a.n());
                o.addProperty("a", ua);
                o.addProperty("b", ub);
                o.addProperty("estado", a.st());
                o.addProperty("ga", String.valueOf(generoDe(p, ua, 0, c)));
                o.addProperty("gb", String.valueOf(generoDe(p, ub, 1, c)));
                o.addProperty("ca", p.cambio.contains(ua));
                o.addProperty("cb", p.cambio.contains(ub));
                o.addProperty("xa", p.info.containsKey(ua) && p.info.get(ua).g == 'X');
                o.addProperty("xb", p.info.containsKey(ub) && p.info.get(ub).g == 'X');
                o.addProperty("bra", ivTxt(p, brazalDe(p, c, 0)));
                o.addProperty("brb", ivTxt(p, brazalDe(p, c, 1)));
                o.add("notas", arr(criaNotas(p, c, num)));
                criaMod(o, p, c, num);
                pares.add(o);
            }
            for (Nodo c : crucesPlan(p)) {
                if (!estadoCruce(p, c).equals("espera")) continue;
                for (int i = 0; i < 2; i++) {
                    String u = p.asig.get(c.hijos.get(i));
                    if (u == null) continue;
                    Nodo otro = p.nodo(c.hijos.get(1 - i));
                    char og = sexoLugar(p, otro);
                    boolean cria = !otro.hijos.isEmpty();
                    List<String> notas = new ArrayList<>();
                    String nOtro = num.containsKey(otro.id) ? ini(p) + num.get(otro.id) : "su paso";
                    if (cria) {
                        notas.add("Cría con la cría de " + (num.containsKey(otro.id) ? nOtro : "su paso, ya nacida"));
                        notas.add("Esa cría: " + abrSet(p, otro.set) + ", " + salgaTxt(p, otro));
                    } else {
                        notas.add("Falta su pareja en tu PC:");
                        notas.add((og == 'M' ? "un macho" : "una hembra") + " con " + abrSet(p, otro.set));
                    }
                    notas.addAll(criaNotas(p, c, num));
                    JsonObject o = new JsonObject();
                    o.addProperty("u", u);
                    o.addProperty("n", num.getOrDefault(c.id, 0));
                    o.addProperty("g", String.valueOf(generoDe(p, u, i, c)));
                    o.addProperty("x", p.info.containsKey(u) && p.info.get(u).g == 'X');
                    o.addProperty("br", ivTxt(p, brazalDe(p, c, i)));
                    o.addProperty("estado", cria ? "reservado" : "falta");
                    o.add("notas", arr(notas));
                    criaMod(o, p, c, num);
                    o.addProperty("con", cria ? "la cría de " + nOtro : gTxt(og) + " con " + abrSet(p, otro.set));
                    reservados.add(o);
                }
            }
            // Solo las opciones en pasos que ya existen: las que rearman la cadena son caras y aquí no hacen falta
            for (Opcion op : opcionesNodo(p)) {
                JsonObject o = new JsonObject();
                o.addProperty("u", op.b().id());
                o.addProperty("paso", abrSet(p, op.set()));
                opciones.add(o);
            }
            cr.add("pares", pares);
            cr.add("reservados", reservados);
            cr.add("opciones", opciones);
            cs.add(cr);
        }
        root.add("crianzas", cs);
        return root;
    }
}
