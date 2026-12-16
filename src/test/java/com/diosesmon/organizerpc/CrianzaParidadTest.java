package com.diosesmon.organizerpc;

import com.diosesmon.organizerpc.crianza.Breeder;
import com.diosesmon.organizerpc.crianza.CriaCfg;
import com.diosesmon.organizerpc.crianza.Crianzas;
import com.diosesmon.organizerpc.crianza.Especies;
import com.diosesmon.organizerpc.crianza.PlanCria;
import com.diosesmon.organizerpc.crianza.Stats;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * El motor del mod da lo mismo que la página: tools/paridad.js corre el código de la página con un stock real
 * y guarda lo que elige (paridad.json); aquí se corre el motor de Java con el mismo stock y se compara.
 */
class CrianzaParidadTest {
    private static final Set<Integer> NORMALES_U = Set.of(349, 350);
    private static final Set<Integer> RAROS_U = Set.of(137, 138, 139, 140, 141, 142, 233, 265, 266, 267, 268, 269, 300, 301, 316, 317, 335, 336,
            345, 346, 347, 348, 351, 408, 409, 410, 411, 434, 435, 474, 489, 490, 535, 536, 537, 564, 565, 566, 567, 624, 625, 629, 630, 674, 675,
            694, 695, 696, 697, 698, 699, 722, 723, 724, 725, 726, 727, 728, 729, 730, 736, 737, 738, 765, 766, 782, 783, 784, 880, 881, 882, 883,
            885, 886, 887, 983, 996, 997, 998);

    /** Lee breeders.txt igual que leerTxtPC de la página. */
    static List<Breeder> leer(String texto) {
        List<Breeder> out = new ArrayList<>();
        for (String l : texto.split("\n")) {
            String t = l.trim();
            if (t.isEmpty() || t.startsWith("#")) continue;
            String[] c = t.split("\\|");
            for (int i = 0; i < c.length; i++) c[i] = c[i].trim();
            if (c.length < 7) continue;
            String[] ivs = c[4].split("\\s+");
            if (ivs.length != 6) continue;
            int[] iv = new int[6];
            for (int i = 0; i < 6; i++) iv[i] = Integer.parseInt(ivs[i]);
            char t0 = c.length > 7 && !c[7].isEmpty() ? Character.toUpperCase(c[7].charAt(0)) : 'B';
            int dex = Integer.parseInt(c[0]);
            char tipo = t0 == 'U' && NORMALES_U.contains(dex) ? 'B' : t0 == 'B' && RAROS_U.contains(dex) ? 'U' : t0 == 'S' || t0 == 'U' ? t0 : 'B';
            String gs = c[2].toLowerCase();
            char g = gs.startsWith("macho") ? 'M' : gs.startsWith("hembra") ? 'F' : gs.startsWith("sin") ? 'X' : 0;
            if (g == 0 && tipo != 'S') continue;
            List<String> eg = new ArrayList<>();
            for (String x : c[3].split(",")) if (Especies.HUEVOS.contains(x.trim())) eg.add(x.trim());
            if (eg.isEmpty() && tipo != 'S') continue;
            out.add(new Breeder(c[6], dex, c[1], g == 0 ? '?' : g, List.copyOf(eg), iv, c[5], tipo));
        }
        return out;
    }

    private static String res(String n) throws Exception {
        try (var in = CrianzaParidadTest.class.getResourceAsStream("/crianza/" + n)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String xy(JsonElement e) {
        if (e.isJsonPrimitive()) return e.getAsString();
        JsonArray a = e.getAsJsonArray();
        return Stats.index(a.get(0).getAsString()) + "," + Stats.index(a.get(1).getAsString());
    }

    private static Map<String, String> mapa(JsonElement e, boolean plan) {
        Map<String, String> m = new TreeMap<>();
        if (e == null || e.isJsonNull()) return m;
        for (var en : e.getAsJsonObject().entrySet()) m.put(en.getKey(), plan ? xy(en.getValue()) : en.getValue().getAsString());
        return m;
    }

    @Test
    void mismoResultadoQueLaPagina() throws Exception {
        Especies.load();
        List<Breeder> stock = leer(res("breeders.txt"));
        JsonArray casos = JsonParser.parseReader(new InputStreamReader(
                CrianzaParidadTest.class.getResourceAsStream("/crianza/paridad.json"), StandardCharsets.UTF_8)).getAsJsonArray();
        assertTrue(casos.size() > 10);
        int ok = 0;
        List<String> fallos = new ArrayList<>();
        // La página no tiene la guía de tu hembra
        Crianzas.guiaActiva = false;
        Crianzas.comoPagina = true;
        long t0 = System.nanoTime();
        for (JsonElement ce : casos) {
            JsonObject caso = ce.getAsJsonObject();
            Crianzas cz = new Crianzas();
            cz.setStock(stock, new HashSet<>());
            CriaCfg c = cz.cfg();
            c.spId = caso.get("dex").getAsInt();
            c.spName = Especies.name(c.spId);
            for (var en : caso.getAsJsonObject("val").entrySet()) c.val[Stats.index(en.getKey())] = en.getValue().getAsInt();
            c.n = caso.getAsJsonObject("val").size();
            c.spStat = Stats.index(caso.get("spStat").getAsString());
            c.spMas = new ArrayList<>();
            for (JsonElement x : caso.getAsJsonArray("spMas")) c.spMas.add(Stats.index(x.getAsString()));
            var pp = cz.planPC();
            String q = "#" + c.spId + " " + caso.getAsJsonObject("val").keySet();
            Map<String, String> plan = new TreeMap<>(pp.plan()), picks = new TreeMap<>(pp.picks());
            if (!plan.equals(mapa(caso.get("plan"), true))) fallos.add(q + " forma " + plan + " ≠ " + mapa(caso.get("plan"), true));
            else if (!picks.equals(mapa(caso.get("picks"), false))) fallos.add(q + " elegidos " + picks + " ≠ " + mapa(caso.get("picks"), false));
            else {
                cz.crearPlan(false);
                PlanCria p = cz.planAqui();
                Map<String, String> asig = new TreeMap<>();
                if (p != null) for (var en : p.asig.entrySet()) asig.put(cz.caminoDe(p, en.getKey()), en.getValue());
                Set<String> cambio = p == null ? Set.of() : new TreeSet<>(p.cambio);
                Set<String> cambioJs = new TreeSet<>();
                for (JsonElement x : caso.getAsJsonArray("cambio")) cambioJs.add(x.getAsString());
                if (!asig.equals(mapa(caso.get("asig"), false))) fallos.add(q + " parejas " + asig + " ≠ " + mapa(caso.get("asig"), false));
                else if (!cambio.equals(cambioJs)) fallos.add(q + " cambios " + cambio + " ≠ " + cambioJs);
                else ok++;
            }
        }
        long ms = (System.nanoTime() - t0) / 1_000_000;
        System.out.println("Paridad: " + ok + "/" + casos.size() + " en " + ms + " ms");
        Crianzas.guiaActiva = true;
        Crianzas.comoPagina = false;
        assertEquals(List.of(), fallos);
    }
}
