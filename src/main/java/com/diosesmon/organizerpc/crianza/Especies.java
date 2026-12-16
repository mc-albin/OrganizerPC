package com.diosesmon.organizerpc.crianza;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Datos de especies para la crianza, los mismos que usa la página de la wiki
 * ({@code assets/organizerpc/crianza}: especies.tsv, safari.tsv y reglas.json, generados con tools/gen-crianza-datos.js).
 * Así el mod arma exactamente las mismas cadenas que la página.
 */
public final class Especies {
    /** Una especie: número, nombre, grupos huevo, de quién evoluciona (0 = nadie), ratio de captura y sexo (-1 sin sexo, n/8 hembra). */
    public record Sp(int i, String n, List<String> e, int v, int cr, int gr, int[] s, boolean lock) {
    }

    /** Una evolución de un bebé: número, nombre y cómo evoluciona. */
    public record BabyEvo(int id, String n, String how) {
    }

    public record Twin(String m, String f, String g) {
    }

    private static final Map<Integer, Sp> PDX = new HashMap<>();
    private static final Map<Integer, Boolean> SAFARI = new HashMap<>();
    public static final Map<Integer, String> BABY_NAME = new HashMap<>();
    public static final Map<Integer, List<BabyEvo>> BABY = new HashMap<>();
    /** Evolucionado → [de quién, cómo]. Solo trae el texto de las generaciones 1 a 4, como la página. */
    private static final Map<Integer, String> EVO_HOW = new HashMap<>();
    public static final Map<Integer, Character> EVOG = new HashMap<>();
    public static final Set<Integer> SOLO_MACHO = new HashSet<>(), SOLO_HEMBRA = new HashSet<>(), SIN_GENERO = new HashSet<>(), LEGENDARIO = new HashSet<>();
    public static final Map<Integer, Integer> TWIN = new HashMap<>();
    public static final Map<Integer, Twin> TWIN_F = new HashMap<>();
    public static final Map<Integer, List<String>> EGG_SG = new HashMap<>();
    public static final Map<String, String> EGG_BREEDER = new HashMap<>();
    public static boolean BLOQUEAR_SOLO_HEMBRA;
    /** Botones rápidos: f físico, s especial, a los 6. */
    public static final Map<Character, int[]> QUICK = new HashMap<>();
    public static final List<String> HUEVOS = List.of("Monstruo", "Agua 1", "Agua 2", "Agua 3", "Bicho", "Volador", "Campo", "Hada",
            "Planta", "Humanoide", "Mineral", "Amorfo", "Dragón", "Ditto");

    /**
     * Formas de Alola hasta la 7.ª generación: cada una va con su propio número (10000 + Pokédex) para que el motor la
     * críe aparte de la normal. [especie, de quién evoluciona]: Ninetales de Alola sale de Vulpix de Alola; Raichu,
     * Exeggutor y Marowak de Alola salen de la especie normal al evolucionar, como en la página.
     */
    public static final int ALOLA = 10000;
    private static final int[][] FORMAS_ALOLA = {{19, 0}, {20, ALOLA + 19}, {26, 25}, {27, 0}, {28, ALOLA + 27}, {37, 0}, {38, ALOLA + 37},
            {50, 0}, {51, ALOLA + 50}, {52, 0}, {53, ALOLA + 52}, {74, 0}, {75, ALOLA + 74}, {76, ALOLA + 75}, {88, 0}, {89, ALOLA + 88},
            {103, 102}, {105, 104}};

    private static final Map<Integer, List<Integer>> LINEA = new HashMap<>();
    private static final Map<Integer, Set<Integer>> FAM = new HashMap<>();
    private static final Map<Integer, Integer> SAFARI_COST = new HashMap<>();
    private static boolean loaded;

    private Especies() {
    }

    public static synchronized void load() {
        if (loaded) return;
        loaded = true;
        for (String l : lines("especies.tsv")) {
            String[] c = l.split("\t", -1);
            if (c.length < 8) continue;
            int i = Integer.parseInt(c[0]);
            List<String> e = c[2].isEmpty() ? List.of() : List.of(c[2].split(","));
            int[] s = new int[6];
            if (!c[6].isEmpty()) {
                String[] p = c[6].split(",");
                for (int k = 0; k < Math.min(6, p.length); k++) s[k] = Integer.parseInt(p[k].trim());
            }
            PDX.put(i, new Sp(i, c[1], e, Integer.parseInt(c[3]), Integer.parseInt(c[4]), Integer.parseInt(c[5]), s, "1".equals(c[7])));
        }
        for (int[] a : FORMAS_ALOLA) {
            Sp b = PDX.get(a[0]);
            if (b != null) PDX.put(ALOLA + a[0], new Sp(ALOLA + a[0], b.n() + " de Alola", b.e(), a[1], b.cr(), b.gr(), b.s(), b.lock()));
        }
        for (String l : lines("safari.tsv")) {
            String[] c = l.split("\t");
            if (c.length >= 2) SAFARI.put(Integer.parseInt(c[0]), "1".equals(c[1]));
        }
        try (InputStream in = Especies.class.getResourceAsStream("/assets/organizerpc/crianza/reglas.json")) {
            if (in == null) return;
            JsonObject r = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (var en : r.getAsJsonObject("BABY").entrySet()) {
                JsonArray a = en.getValue().getAsJsonArray();
                int id = Integer.parseInt(en.getKey());
                BABY_NAME.put(id, a.get(0).getAsString());
                List<BabyEvo> evs = new ArrayList<>();
                for (JsonElement x : a.get(1).getAsJsonArray()) {
                    JsonArray t = x.getAsJsonArray();
                    evs.add(new BabyEvo(t.get(0).getAsInt(), t.get(1).getAsString(), t.get(2).getAsString()));
                }
                BABY.put(id, evs);
            }
            for (var en : r.getAsJsonObject("EVO").entrySet())
                EVO_HOW.put(Integer.parseInt(en.getKey()), en.getValue().getAsJsonArray().get(1).getAsString());
            for (var en : r.getAsJsonObject("EVOG").entrySet()) EVOG.put(Integer.parseInt(en.getKey()), en.getValue().getAsString().charAt(0));
            ints(r, "SOLO_MACHO", SOLO_MACHO);
            ints(r, "SOLO_HEMBRA", SOLO_HEMBRA);
            ints(r, "SIN_GENERO", SIN_GENERO);
            ints(r, "LEGENDARIO", LEGENDARIO);
            for (var en : r.getAsJsonObject("TWIN").entrySet()) TWIN.put(Integer.parseInt(en.getKey()), en.getValue().getAsInt());
            for (var en : r.getAsJsonObject("TWIN_F").entrySet()) {
                JsonObject t = en.getValue().getAsJsonObject();
                TWIN_F.put(Integer.parseInt(en.getKey()), new Twin(t.get("m").getAsString(), t.get("f").getAsString(), t.get("g").getAsString()));
            }
            for (var en : r.getAsJsonObject("EGG_SG").entrySet()) {
                List<String> g = new ArrayList<>();
                for (JsonElement x : en.getValue().getAsJsonArray()) g.add(x.getAsString());
                EGG_SG.put(Integer.parseInt(en.getKey()), List.copyOf(g));
            }
            for (var en : r.getAsJsonObject("EGG_BREEDER").entrySet()) EGG_BREEDER.put(en.getKey(), en.getValue().getAsString());
            BLOQUEAR_SOLO_HEMBRA = r.has("BLOQUEAR_SOLO_HEMBRA") && r.get("BLOQUEAR_SOLO_HEMBRA").getAsBoolean();
            for (var en : r.getAsJsonObject("QUICK").entrySet()) {
                JsonArray a = en.getValue().getAsJsonArray();
                int[] q = new int[a.size()];
                for (int k = 0; k < q.length; k++) q[k] = Stats.index(a.get(k).getAsString());
                QUICK.put(en.getKey().charAt(0), q);
            }
        } catch (Exception e) {
            throw new IllegalStateException("No se pudieron leer las reglas de crianza", e);
        }
    }

    private static void ints(JsonObject r, String k, Set<Integer> out) {
        for (JsonElement x : r.getAsJsonArray(k)) out.add(x.getAsInt());
    }

    private static List<String> lines(String name) {
        List<String> out = new ArrayList<>();
        try (InputStream in = Especies.class.getResourceAsStream("/assets/organizerpc/crianza/" + name)) {
            if (in == null) return out;
            BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String l; (l = br.readLine()) != null; ) if (!l.isBlank() && !l.startsWith("#")) out.add(l);
        } catch (Exception ignored) {
            // Sin datos: la crianza no tendrá especies.
        }
        return out;
    }

    /** ¿Es una forma de Alola? */
    public static boolean alola(int dex) {
        return dex > ALOLA;
    }

    /** Número de la Pokédex de verdad (sin la forma). */
    public static int pokedex(int dex) {
        return dex > ALOLA ? dex - ALOLA : dex;
    }

    /** El número de la forma de Alola de esa especie (o el mismo si no tiene). */
    public static int deAlola(int dex) {
        load();
        return PDX.containsKey(ALOLA + dex) ? ALOLA + dex : dex;
    }

    public static Sp sp(int dex) {
        load();
        return PDX.get(dex);
    }

    public static String name(int dex) {
        Sp s = sp(dex);
        if (s != null) return s.n();
        String b = BABY_NAME.get(dex);
        return b != null ? b : "#" + dex;
    }

    public static List<Sp> all() {
        load();
        List<Sp> l = new ArrayList<>(PDX.values());
        l.sort((a, b) -> a.i() - b.i());
        return l;
    }

    /** Grupos huevo para criar (sin Desconocido ni Ditto); los sin género criables usan los de la regla del servidor. */
    public static List<String> huevosDe(int id) {
        load();
        List<String> base = EGG_SG.containsKey(id) ? EGG_SG.get(id) : PDX.containsKey(id) ? PDX.get(id).e() : List.of();
        List<String> out = new ArrayList<>();
        for (String g : base) if (!g.equals("Desconocido") && !g.equals("Ditto")) out.add(g);
        return out;
    }

    /** Él y sus preevoluciones: [id, de quién evoluciona, …]. */
    public static synchronized List<Integer> lineaDe(int id) {
        load();
        List<Integer> c = LINEA.get(id);
        if (c != null) return c;
        List<Integer> l = new ArrayList<>();
        int x = id;
        while (x != 0 && PDX.containsKey(x) && !l.contains(x)) {
            l.add(x);
            x = PDX.get(x).v();
        }
        LINEA.put(id, Collections.unmodifiableList(l));
        return LINEA.get(id);
    }

    /** Toda la familia evolutiva (misma forma base). */
    public static synchronized Set<Integer> familia(int dex) {
        load();
        Set<Integer> c = FAM.get(dex);
        if (c != null) return c;
        List<Integer> l = lineaDe(dex);
        Integer base = l.isEmpty() ? dex : l.get(l.size() - 1);
        Set<Integer> fam = new LinkedHashSet<>();
        fam.add(dex);
        for (int k : PDX.keySet()) {
            List<Integer> lk = lineaDe(k);
            if (!lk.isEmpty() && lk.get(lk.size() - 1).equals(base)) fam.add(k);
        }
        FAM.put(dex, Collections.unmodifiableSet(fam));
        return FAM.get(dex);
    }

    public static boolean conBebe(int id) {
        for (int x : lineaDe(id)) if (PDX.get(x).e().contains("Desconocido")) return true;
        return false;
    }

    public static int grDe(int dex) {
        Sp s = sp(dex);
        return s != null ? s.gr() : 4;
    }

    public static int baseDe(int dex) {
        if (sp(dex) == null) return dex;
        List<Integer> l = lineaDe(dex);
        return l.get(l.size() - 1);
    }

    /** Cómo nacen: «Solo macho», «Solo hembra», «Sin sexo» o «♂ 87 % · ♀ 13 %». */
    public static String sexos(int dex) {
        Sp s = sp(dex);
        if (s == null) return "";
        int g = s.gr();
        if (g < 0) return "Sin sexo";
        if (g == 0) return "Solo macho";
        if (g == 8) return "Solo hembra";
        int f = Math.round(g * 100F / 8F);
        return "♂ " + (100 - f) + " % · ♀ " + f + " %";
    }

    /** Probabilidad en % de que nazca de ese sexo ('M' o 'F'); -1 si no tiene sexo. */
    public static int pctSexo(int dex, char g) {
        Sp s = sp(dex);
        if (s == null || s.gr() < 0) return -1;
        int f = Math.round(s.gr() * 100F / 8F);
        return g == 'F' ? f : 100 - f;
    }

    /** Línea entera de un solo sexo (Flabébé, Tauros, Miltank…). */
    public static boolean lineaUnSexo(int dex) {
        int g = grDe(baseDe(dex));
        return g == 0 || g == 8;
    }

    /** ¿Esta madre puede dar la cría con el sexo que necesita? hijoG: 'M', 'F' o 0 si da igual. */
    public static boolean criaPuede(int dex, char hijoG) {
        if (hijoG == 0) return true;
        int g = grDe(baseDe(dex));
        return hijoG == 'M' ? g != 8 : g != 0;
    }

    public static boolean bebeDe(int dex) {
        return sp(dex) != null && conBebe(dex);
    }

    /**
     * Lo que cuesta reponer un breeder: 0 sale en el Safari y se atrapa fácil, 1 captura media, 2 difícil o solo en zona rara,
     * 3 no sale en el Safari. Cuenta su línea.
     */
    public static synchronized int costoSafari(int dex) {
        load();
        if (SAFARI.isEmpty()) return 0;
        Integer c = SAFARI_COST.get(dex);
        if (c != null) return c;
        int mejor = 3;
        for (int x : sp(dex) != null ? lineaDe(dex) : List.of(dex)) {
            Boolean comun = SAFARI.get(x);
            Sp p = PDX.get(x);
            if (comun == null || p == null) continue;
            int cr = p.cr(), v = comun ? (cr >= 150 ? 0 : cr >= 75 ? 1 : 2) : 2;
            if (v < mejor) mejor = v;
        }
        SAFARI_COST.put(dex, mejor);
        return mejor;
    }

    /** Cómo evoluciona (solo generaciones 1 a 4). */
    public static String evoHow(int id) {
        load();
        return EVO_HOW.getOrDefault(id, "");
    }

    /** Etapa base criable de un evolucionado: {bid, pasos [id…]}; null si ya es la base o viene de un bebé. */
    public static int[] evoOf(int id) {
        load();
        List<Integer> steps = new ArrayList<>();
        int c = id;
        while (sp(c) != null && sp(c).v() != 0 && !BABY.containsKey(sp(c).v()) && steps.size() < 6) {
            steps.add(0, c);
            c = sp(c).v();
        }
        if (steps.isEmpty()) return null;
        int[] out = new int[steps.size() + 1];
        out[0] = c;
        for (int k = 0; k < steps.size(); k++) out[k + 1] = steps.get(k);
        return out;
    }

    /** «Eevee → Vaporeon, Piedra Agua». */
    public static String evoPath(int[] o) {
        StringBuilder sb = new StringBuilder(name(o[0]));
        for (int k = 1; k < o.length; k++) {
            sb.append(" → ").append(name(o[k]));
            String h = evoHow(o[k]);
            if (!h.isEmpty()) sb.append(", ").append(h);
        }
        return sb.toString();
    }

    public static String norm(String s) {
        return Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }

    /** Stats base de la especie (para sugerir qué IV criar). */
    public static int[] stats(int dex) {
        Sp s = sp(dex);
        return s == null ? null : s.s();
    }
}
