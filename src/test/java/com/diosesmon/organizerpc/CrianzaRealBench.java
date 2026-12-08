package com.diosesmon.organizerpc;

import com.diosesmon.organizerpc.crianza.Breeder;
import com.diosesmon.organizerpc.crianza.CriaCfg;
import com.diosesmon.organizerpc.crianza.Crianzas;
import com.diosesmon.organizerpc.crianza.Especies;
import com.diosesmon.organizerpc.crianza.PlanCria;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Reproduce una crianza real con breeders.txt y organizerpc-crianza.json (rutas por propiedades del sistema). */
@Disabled("Solo a mano, con datos reales")
class CrianzaRealBench {
    static final String[] S = {"PS", "ATQ", "DEF", "ATE", "DFE", "VEL"};

    static List<Breeder> leer(Path f) throws Exception {
        List<Breeder> out = new ArrayList<>();
        Set<String> vistos = new HashSet<>();
        for (String ln : Files.readAllLines(f, StandardCharsets.UTF_8)) {
            if (ln.startsWith("#") || ln.isBlank()) continue;
            String[] c = ln.split("\\|");
            if (c.length < 8) continue;
            String id = c[6].trim();
            if (!vistos.add(id)) continue;
            char g = c[2].trim().startsWith("Macho") ? 'M' : c[2].trim().startsWith("Hembra") ? 'F' : 'X';
            List<String> eg = new ArrayList<>();
            for (String e : c[3].split(",")) if (!e.isBlank()) eg.add(e.trim());
            String[] v = c[4].trim().split("\\s+");
            int[] iv = new int[6];
            for (int i = 0; i < 6; i++) iv[i] = Integer.parseInt(v[i]);
            String t = c[7].trim();
            if (t.charAt(0) == 'B' && com.diosesmon.organizerpc.core.UltraRare.is(Integer.parseInt(c[0].trim()))) t = "U" + t.substring(1);
            out.add(new Breeder(id, Integer.parseInt(c[0].trim()), c[1].trim(), g, eg, iv, c[5].trim(), t.charAt(0), t.length() > 1 ? t.charAt(1) : (char) 0));
        }
        return out;
    }

    static void dump(Crianzas z, PlanCria p) {
        for (PlanCria.Nodo n : p.nodos) {
            String u = p.asig.get(n.id);
            Breeder b = z.breeder(u);
            StringBuilder s = new StringBuilder();
            for (int x : n.set) s.append(S[x]).append(' ');
            System.out.println("  " + n.id + " p" + n.padre + " h" + n.hijos + " [" + s.toString().trim() + "]" + (n.sp ? " sp" : "") + " | "
                    + (b != null ? b.n() + " " + b.g() + " " + java.util.Arrays.toString(b.iv()) : u != null ? "(fuera) " + u.substring(0, 8) : "-")
                    + (p.hecho.contains(n.id) ? " HECHO" : "") + (p.criando.containsKey(n.id) ? " CRIANDO" : "") + (p.faltan.contains(n.id) ? " FALTA" : ""));
        }
    }

    @Test
    void litten() throws Exception {
        Especies.load();
        Crianzas.sincrono = true;
        String inst = System.getProperty("inst", "D:/MINECRAFT/Instances/Instances/Diosesmon Oficial - Lite");
        List<Breeder> stock = leer(Path.of(inst, "organizerpc", "breeders.txt"));
        Set<String> ids = new HashSet<>();
        for (Breeder b : stock) ids.add(b.id());
        JsonObject j = JsonParser.parseString(Files.readString(Path.of(inst, "config", "organizerpc-crianza.json"))).getAsJsonObject();
        Gson g = new Gson();
        Crianzas z = new Crianzas();
        for (JsonElement e : j.getAsJsonArray("slots")) {
            CriaCfg c = g.fromJson(e, CriaCfg.class);
            c.normalize();
            z.slots.add(c);
        }
        for (var e : j.getAsJsonObject("planes").entrySet()) {
            PlanCria p = g.fromJson(e.getValue(), PlanCria.class);
            p.normalize();
            z.planes.put(e.getKey(), p);
        }
        String litten = null;
        for (CriaCfg c : z.slots) if (c.spName.equals("Litten")) litten = c.id;
        z.slot = litten;
        z.setStock(stock, ids);
        z.seguirPlanes(false);
        PlanCria p = z.planAqui();
        System.out.println("ANTES (tras seguir):");
        dump(z, p);
        System.out.println("OPCIONES:");
        for (Crianzas.Opcion o : z.opcionesPC(p))
            System.out.println("  " + o.b().n() + " " + o.b().g() + " set" + o.set() + " nodo " + o.nodo() + " ahorra " + o.cruces() + " pierde " + o.pierde() + " tramo " + o.tramo() + " faltan- " + o.faltan());
        z.crearPlan(true);
        System.out.println("ELEGIR OTRA VEZ:");
        dump(z, z.planAqui());
    }

    static Crianzas cargar(String slotSp) throws Exception {
        Especies.load();
        Crianzas.sincrono = true;
        String inst = System.getProperty("inst", "D:/MINECRAFT/Instances/Instances/Diosesmon Oficial - Lite");
        List<Breeder> stock = leer(Path.of(inst, "organizerpc", "breeders.txt"));
        Set<String> ids = new HashSet<>();
        for (Breeder b : stock) ids.add(b.id());
        JsonObject j = JsonParser.parseString(Files.readString(Path.of(inst, "config", "organizerpc-crianza.json"))).getAsJsonObject();
        Gson g = new Gson();
        Crianzas z = new Crianzas();
        for (JsonElement e : j.getAsJsonArray("slots")) {
            CriaCfg c = g.fromJson(e, CriaCfg.class);
            c.normalize();
            z.slots.add(c);
        }
        for (var e : j.getAsJsonObject("planes").entrySet()) {
            PlanCria p = g.fromJson(e.getValue(), PlanCria.class);
            p.normalize();
            z.planes.put(e.getKey(), p);
        }
        for (CriaCfg c : z.slots) if (c.id.equals(slotSp)) z.slot = c.id;
        z.setStock(stock, ids);
        z.seguirPlanes(false);
        return z;
    }

    static String resumen(Crianzas z, PlanCria p) {
        if (p == null) return "sin plan";
        int cr = 0, falta = 0;
        StringBuilder mal = new StringBuilder();
        for (PlanCria.Nodo n : p.nodos) {
            if (!n.hijos.isEmpty() && !p.hecho.contains(n.id)) cr++;
            if (n.hijos.isEmpty() && !p.asig.containsKey(n.id)) falta++;
            Breeder b = z.breeder(p.asig.get(n.id));
            if (b == null || n.sp || !n.hijos.isEmpty()) continue;
            if (b.t() != 'B') mal.append(" ").append(b.n()).append(" tipo ").append(b.t()).append(" en ").append(n.id);
            int ut = 0;
            for (int i = 0; i < 6; i++) if (z.cfg().picked().contains(i) && b.iv()[i] == z.cfg().val[i]) ut++;
            if (ut > n.set.size() + 1) mal.append(" ").append(b.n()).append(" ").append(ut).append("x en paso de ").append(n.set.size()).append(" nodo ").append(n.id);
        }
        return "cruces " + cr + " faltan " + falta + (mal.length() > 0 ? " MAL:" + mal : "");
    }

    @Test
    void todas() throws Exception {
        List<String> ids = new ArrayList<>();
        for (CriaCfg c : cargar(null).slots) ids.add(c.id);
        for (String id : ids) {
            Crianzas z = cargar(id);
            System.out.println("== " + z.cfg().spName + " ahora: " + resumen(z, z.planAqui()));
            z.rellenarPlan();
            System.out.println("   buscar faltantes: " + resumen(z, z.planAqui()));
            z = cargar(id);
            z.crearPlan(true);
            System.out.println("   elegir otra vez: " + resumen(z, z.planAqui()));
        }
    }
}
