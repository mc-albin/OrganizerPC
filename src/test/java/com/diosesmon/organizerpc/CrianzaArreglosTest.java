package com.diosesmon.organizerpc;

import com.diosesmon.organizerpc.crianza.Huevo;
import com.diosesmon.organizerpc.crianza.Breeder;
import com.diosesmon.organizerpc.crianza.CriaCfg;
import com.diosesmon.organizerpc.crianza.Crianzas;
import com.diosesmon.organizerpc.crianza.Especies;
import com.diosesmon.organizerpc.crianza.PlanCria;
import com.diosesmon.organizerpc.crianza.Stats;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Los arreglos de la 1.3.0 sobre el seguimiento de la crianza (caja bloqueada, shiny, misma rama, dos sin sexo). */
class CrianzaArreglosTest {
    private static int next;

    @BeforeAll
    static void datos() throws Exception {
        Especies.load();
        Crianzas.sincrono = true;
    }

    private static int[] iv(int... treintaYUno) {
        int[] v = {15, 15, 15, 15, 15, 15};
        for (int s : treintaYUno) v[s] = 31;
        return v;
    }

    private static Breeder b(int dex, char g, int[] iv) {
        return b(dex, g, iv, 'B', (char) 0);
    }

    private static Breeder b(int dex, char g, int[] iv, char t, char why) {
        // Ids distintos desde el principio: el seguimiento recuerda los vistos por sus 8 primeros caracteres
        String id = String.format("%08x-0000-4000-8000-%012d", 0x10000000 + ++next * 7919, next);
        return new Breeder(id, dex, Especies.name(dex), g, Especies.huevosDe(dex), iv, "Caja 1", t, why);
    }

    /** Crianza de 2 IV (PS y Ataque) con la hembra de la línea trayendo el Ataque. */
    private static Crianzas crianza(int dex, List<Breeder> stock) {
        Crianzas z = new Crianzas();
        z.setStock(stock, ids(stock));
        CriaCfg c = z.cfg();
        c.spId = dex;
        c.spName = Especies.name(dex);
        c.val = new Integer[6];
        c.val[Stats.PS] = 31;
        c.val[Stats.ATQ] = 31;
        c.n = 2;
        c.spStat = Stats.ATQ;
        c.spMas = new ArrayList<>();
        return z;
    }

    private static Set<String> ids(List<Breeder> l) {
        Set<String> s = new HashSet<>();
        for (Breeder x : l) s.add(x.id());
        return s;
    }

    private static PlanCria.Nodo raiz(PlanCria p) {
        return p.raiz();
    }

    @Test
    void cajaBloqueadaNoSeVuelveATomar() {
        Breeder hembra = b(58, 'F', iv(Stats.ATQ)), m1 = b(58, 'M', iv(Stats.PS)), m2 = b(58, 'M', iv(Stats.PS));
        List<Breeder> stock = new ArrayList<>(List.of(hembra, m1, m2));
        Crianzas z = crianza(58, stock);
        z.crearPlan(false);
        PlanCria p = z.planAqui();
        assertNotNull(p);
        String usado = p.asig.containsValue(m1.id()) ? m1.id() : m2.id();
        assertTrue(p.asig.containsValue(usado));
        // Lo pasas a una caja bloqueada: sigue en la PC pero ya no está en el stock
        List<Breeder> sin = new ArrayList<>(stock);
        sin.removeIf(x -> x.id().equals(usado));
        z.setStock(sin, ids(stock));
        assertTrue(z.seguirPlanes(false));
        assertFalse(p.asig.containsValue(usado), "el de la caja bloqueada se suelta");
        assertTrue(p.criando.isEmpty(), "no está criando: sigue en tu PC");
        z.rellenarPlan();
        p = z.planAqui();
        assertFalse(p.asig.containsValue(usado), "no se vuelve a tomar");
        String otro = usado.equals(m1.id()) ? m2.id() : m1.id();
        assertTrue(p.asig.containsValue(otro), "toma el otro macho");
    }

    /** Crianza de 3 IV: un cruce intermedio cuyos padres se van a la guardería y del que nace la cría dada. */
    private static Crianzas criando(boolean shinyCria, boolean seguirShiny, Breeder[] out, PlanCria.Nodo[] cruce) {
        List<Breeder> stock = new ArrayList<>();
        for (int s : new int[]{Stats.PS, Stats.ATQ, Stats.DEF})
            for (char g : new char[]{'M', 'F'}) {
                for (int k = 0; k < 3; k++) stock.add(b(58, g, iv(s)));
            }
        Crianzas z = crianza(58, stock);
        z.cfg().val[Stats.DEF] = 31;
        z.cfg().n = 3;
        z.cfg().spStat = Stats.DEF;
        z.crearPlan(false);
        PlanCria p = z.planAqui();
        assertNotNull(p);
        PlanCria.Nodo c = null;
        for (PlanCria.Nodo n : z.crucesPlan(p)) {
            if (n.padre == null) continue;
            boolean hojas = true;
            for (int h : n.hijos) if (!p.nodo(h).hijos.isEmpty() || !p.asig.containsKey(h)) hojas = false;
            if (hojas) c = n;
        }
        assertNotNull(c, "hay un cruce intermedio listo");
        cruce[0] = c;
        // Sus dos padres se van a la guardería
        Set<String> fuera = new HashSet<>();
        for (int h : c.hijos) fuera.add(p.asig.get(h));
        List<Breeder> quedan = new ArrayList<>(stock);
        quedan.removeIf(x -> fuera.contains(x.id()));
        z.setStock(quedan, ids(quedan));
        z.seguirPlanes(seguirShiny);
        assertTrue(p.criando.containsKey(c.id));
        int[] v = iv();
        for (int s : c.set) v[s] = 31;
        char g = z.sexoLugarDe(p, c);
        Breeder cria = shinyCria ? b(58, g, v, 'S', 'h') : b(58, g, v);
        out[0] = cria;
        quedan.add(cria);
        z.setStock(quedan, ids(quedan));
        z.seguirPlanes(seguirShiny);
        return z;
    }

    @Test
    void criaShinyConSeguirShinyApagado() {
        Breeder[] c = new Breeder[1];
        PlanCria.Nodo[] k = new PlanCria.Nodo[1];
        Crianzas z = criando(true, false, c, k);
        PlanCria p = z.planAqui();
        assertFalse(p.hecho.contains(k[0].id), "una cría shiny no cuenta sola");
        assertEquals(c[0].id(), p.shiny.get(k[0].id), "espera que decidas");
        assertEquals("shiny", z.estadoCruce(p, k[0]));
        assertFalse(z.seguirPlanes(false), "no cambia nada hasta que decides");
        // Repetir: el paso vuelve a estar por criar con Pokémon nuevos de tu PC
        z.repetirShiny(k[0].id);
        assertFalse(p.shiny.containsKey(k[0].id));
        assertFalse(p.criando.containsKey(k[0].id));
        for (int h : k[0].hijos) assertNotNull(p.asig.get(h), "toma otros padres de tu PC");
        assertFalse(p.asig.containsValue(c[0].id()));
    }

    @Test
    void criaShinyUsarla() {
        Breeder[] c = new Breeder[1];
        PlanCria.Nodo[] k = new PlanCria.Nodo[1];
        Crianzas z = criando(true, false, c, k);
        z.usarShiny(k[0].id);
        PlanCria p = z.planAqui();
        assertTrue(p.hecho.contains(k[0].id));
        assertEquals(c[0].id(), p.asig.get(k[0].id));
    }

    @Test
    void criaShinyConSeguirShinyEncendido() {
        Breeder[] c = new Breeder[1];
        PlanCria.Nodo[] k = new PlanCria.Nodo[1];
        Crianzas z = criando(true, true, c, k);
        PlanCria p = z.planAqui();
        assertTrue(p.hecho.contains(k[0].id), "con Seguir con shiny la cría shiny vale");
        assertEquals(c[0].id(), p.asig.get(k[0].id));
        assertFalse(p.evo.contains(k[0].id));
    }

    @Test
    void criaNormalCuenta() {
        Breeder[] c = new Breeder[1];
        PlanCria.Nodo[] k = new PlanCria.Nodo[1];
        Crianzas z = criando(false, false, c, k);
        assertTrue(z.planAqui().hecho.contains(k[0].id));
    }

    /** Un cruce hecho que perdió su cría (otra crianza se la llevó antes del bloqueo): Buscar faltantes se la devuelve. */
    @Test
    void buscarFaltantesDevuelveLaCriaPerdida() {
        Breeder[] c = new Breeder[1];
        PlanCria.Nodo[] k = new PlanCria.Nodo[1];
        Crianzas z = criando(false, false, c, k);
        PlanCria p = z.planAqui();
        assertEquals(c[0].id(), p.asig.get(k[0].id));
        p.asig.remove(k[0].id);
        p.faltan.add(k[0].id);
        z.rellenarPlan();
        assertEquals(c[0].id(), p.asig.get(k[0].id), "vuelve la cría");
        assertTrue(p.hecho.contains(k[0].id));
        assertFalse(p.faltan.contains(k[0].id));
    }

    @Test
    void elegirOtraVezMantieneLaRama() {
        Breeder hembra = b(58, 'F', iv(Stats.ATQ)), m1 = b(58, 'M', iv(Stats.PS));
        List<Breeder> stock = new ArrayList<>(List.of(hembra, m1, b(59, 'M', iv(Stats.DEF)), b(228, 'M', iv(Stats.VEL))));
        Crianzas z = crianza(58, stock);
        z.crearPlan(false);
        Map<String, String> antes = porCamino(z);
        // Aparece otro macho igual de bueno: la rama no cambia
        stock.add(b(58, 'M', iv(Stats.PS)));
        z.setStock(stock, ids(stock));
        z.crearPlan(true);
        assertEquals(antes, porCamino(z));
    }

    private static Map<String, String> porCamino(Crianzas z) {
        PlanCria p = z.planAqui();
        Map<String, String> m = new HashMap<>();
        for (var e : p.asig.entrySet()) m.put(z.caminoDe(p, e.getKey()), e.getValue());
        return m;
    }

    @Test
    void dosSinSexoConLaHembraAlReves() {
        // Golett con un Bronzong: si el Bronzong va en la casilla de hembra sale Bronzor, no Golett
        Breeder golett = b(622, 'X', iv(Stats.ATQ)), bronzong = b(437, 'X', iv(Stats.PS));
        List<Breeder> stock = new ArrayList<>(List.of(golett, bronzong));
        Crianzas z = crianza(622, stock);
        z.crearPlan(false);
        PlanCria p = z.planAqui();
        assertNotNull(p);
        assertTrue(p.asig.containsValue(golett.id()) && p.asig.containsValue(bronzong.id()), "usa los dos sin sexo");
        z.setStock(List.of(), Set.of());
        z.seguirPlanes(false);
        assertTrue(p.criando.containsKey(raiz(p).id));
        Breeder bronzor = b(436, 'X', iv(Stats.PS, Stats.ATQ));
        z.setStock(List.of(bronzor), Set.of(bronzor.id()));
        z.seguirPlanes(false);
        p = z.planAqui();
        assertNull(p.fin, "Bronzor no es tu Golett: no termina");
        assertTrue(p.malCria.containsKey(raiz(p).id), "avisa que salió otra especie");
        assertFalse(p.criando.containsKey(raiz(p).id), "los padres se perdieron: el paso se repite");
        assertFalse(p.asig.containsValue(golett.id()));
    }

    @Test
    void buscarFaltantesNuncaCambiaElSexo() {
        Breeder hembra = b(58, 'F', iv(Stats.ATQ));
        List<Breeder> stock = new ArrayList<>(List.of(hembra));
        Crianzas z = crianza(58, stock);
        z.crearPlan(false);
        PlanCria p = z.planAqui();
        assertNotNull(p);
        assertEquals(1, p.asig.size(), "falta el macho con PS");
        // Solo consigues una hembra con PS: a un Pokémon nunca se le cambia el sexo, el lugar sigue vacío
        Breeder otra = b(58, 'F', iv(Stats.PS));
        stock.add(otra);
        z.setStock(stock, ids(stock));
        z.rellenarPlan();
        assertFalse(p.asig.containsValue(otra.id()));
        assertTrue(p.cambio.isEmpty());
    }

    /** Litten 5 IV con un Psyduck de 4 IV útiles y un Absol de 4: las opciones rearman la cadena y los ponen en pasos grandes. */
    private static Crianzas litten(List<Breeder> stock) {
        Crianzas z = new Crianzas();
        z.setStock(stock, ids(stock));
        CriaCfg c = z.cfg();
        c.spId = 725;
        c.spName = Especies.name(725);
        c.val = new Integer[6];
        for (int s : new int[]{Stats.PS, Stats.ATQ, Stats.DEF, Stats.DEFE, Stats.VEL}) c.val[s] = 31;
        c.n = 5;
        c.spStat = Stats.VEL;
        c.spMas = new ArrayList<>();
        return z;
    }

    private static List<Breeder> stockLitten() {
        List<Breeder> l = new ArrayList<>();
        l.add(b(725, 'F', iv(Stats.VEL)));
        for (int s : new int[]{Stats.PS, Stats.ATQ, Stats.DEF, Stats.DEFE, Stats.VEL})
            for (int k = 0; k < 4; k++) {
                l.add(b(56, 'M', iv(s)));
                l.add(b(56, 'F', iv(s)));
            }
        return l;
    }

    @Test
    void laHembraDeUnaCrianzaNoSaleEnOtra() {
        List<Breeder> stock = stockLitten();
        Breeder ps = b(725, 'F', iv(Stats.PS)), def = b(725, 'F', iv(Stats.DEF));
        stock.add(ps);
        stock.add(def);
        Crianzas z = litten(stock);
        String uno = z.slot;
        z.cfg().hembraFija = ps.id();
        Integer[] val = z.cfg().val.clone();
        z.slot = "otra";
        CriaCfg c = z.cfg();
        z.slots.remove(c);
        z.slots.add(c);
        c.spId = 725;
        c.spName = Especies.name(725);
        c.val = val;
        c.n = 5;
        c.spStat = Stats.VEL;
        c.spMas = new ArrayList<>();
        c.hembraFija = ps.id();
        for (Crianzas.Hembra h : z.hembrasPC()) assertNotEquals(ps.id(), h.b().id(), "la de la otra crianza no se ofrece");
        assertNull(z.hembraFija(), "la misma hembra elegida en dos: la segunda vuelve a automática");
        Crianzas.PlanRes pr = z.planPC();
        assertNotEquals(ps.id(), pr.hembra() == null || pr.hembra().b() == null ? null : pr.hembra().b().id());
        z.slot = uno;
        assertEquals(ps.id(), z.hembraFija(), "la primera se la queda");
    }

    // ------------------------------------------------------------------ guía de tu hembra

    /** Litten de PS y Ataque sin ninguna Litten hembra con esos IV: solo Mankeys de campo y lo que se pasa. */
    private static Crianzas guia(List<Breeder> extra) {
        List<Breeder> stock = new ArrayList<>();
        for (int s : new int[]{Stats.PS, Stats.ATQ})
            for (char g : new char[]{'M', 'F'})
                for (int k = 0; k < 3; k++) stock.add(b(56, g, iv(s)));
        stock.addAll(extra);
        Crianzas z = crianza(725, stock);
        z.crearPlan(false);
        assertNotNull(z.planAqui());
        return z;
    }

    private static PlanCria.Nodo conGuia(PlanCria p, String g) {
        for (PlanCria.Nodo n : p.nodos) if (g.equals(n.guia)) return n;
        return null;
    }

    private static int[] sinNada() {
        return new int[]{10, 12, 14, 16, 18, 20};
    }

    @Test
    void guiaConTuHembraSinIv() {
        Breeder f = b(725, 'F', sinNada(), 'S', (char) 0);
        Crianzas z = guia(List.of(f));
        PlanCria p = z.planAqui();
        PlanCria.Nodo g = conGuia(p, "G");
        assertNotNull(g, "arma la guía con tu hembra sin IV");
        assertNull(conGuia(p, "D"));
        assertEquals(f.id(), p.asig.get(g.hijos.get(1)), "tu hembra sin IV va de madre");
        assertNotNull(p.asig.get(g.hijos.get(0)), "un macho de campo con el IV");
        assertTrue(z.faltanPlan(p).isEmpty(), "no falta nada");
        assertEquals(g.set.get(0), z.brazalDe(p, g, 0), "el macho lleva el brazal del IV");
        assertEquals(-1, z.brazalDe(p, g, 1));
    }

    @Test
    void guiaConTuMachoConIv() {
        Breeder m = b(725, 'M', iv(Stats.ATQ), 'U', (char) 0);
        Crianzas z = guia(List.of(m));
        PlanCria p = z.planAqui();
        PlanCria.Nodo d = conGuia(p, "D");
        assertNotNull(d, "tu macho con el IV y un Ditto");
        assertNull(conGuia(p, "G"));
        assertTrue(d.sp, "su cría es tu hembra");
        assertEquals(m.id(), p.asig.get(d.hijos.get(0)));
        assertTrue(p.esDitto(d.hijos.get(1)));
        assertNull(p.asig.get(d.hijos.get(1)), "sin Ditto en tu PC, cualquiera sirve");
        assertTrue(z.faltanPlan(p).isEmpty());
        assertEquals("lista", z.estadoCruce(p, d));
    }

    @Test
    void guiaConTuMachoSinNadaYSuSeguimiento() {
        Breeder m = b(725, 'M', sinNada(), 'S', (char) 0);
        Breeder dittoBueno = b(132, 'X', iv(Stats.ATQ), 'S', (char) 0), dittoNada = b(132, 'X', sinNada(), 'S', (char) 0);
        List<Breeder> extra = List.of(m, dittoBueno, dittoNada);
        Crianzas z = guia(extra);
        PlanCria p = z.planAqui();
        PlanCria.Nodo g = conGuia(p, "G"), d = conGuia(p, "D");
        assertNotNull(g);
        assertNotNull(d);
        assertEquals(d.id, (int) g.hijos.get(1), "la cría de tu macho con el Ditto va de madre");
        assertEquals(m.id(), p.asig.get(d.hijos.get(0)));
        assertEquals(dittoNada.id(), p.asig.get(d.hijos.get(1)), "solo el Ditto sin 31");
        assertFalse(p.asig.containsValue(dittoBueno.id()), "el Ditto con 31 nunca");
        assertTrue(z.faltanPlan(p).isEmpty());
        // Tu macho y el Ditto se van a la guardería
        List<Breeder> stock = new ArrayList<>(z.stock());
        stock.removeIf(x -> x.id().equals(m.id()) || x.id().equals(dittoNada.id()));
        z.setStock(stock, ids(stock));
        z.seguirPlanes(false);
        assertTrue(p.criando.containsKey(d.id));
        // Nace tu hembra sin IV
        Breeder h = b(725, 'F', sinNada(), 'S', (char) 0);
        stock.add(h);
        z.setStock(stock, ids(stock));
        z.seguirPlanes(false);
        assertTrue(p.hecho.contains(d.id), "la cría sin IV cuenta");
        assertFalse(p.evo.contains(d.id), "no hay que evolucionarla");
        assertEquals(h.id(), p.asig.get(d.id));
        assertEquals("lista", z.estadoCruce(p, g));
        // Ella y el de campo se van; nace tu hembra con el IV
        String campo = p.asig.get(g.hijos.get(0));
        stock.removeIf(x -> x.id().equals(campo) || x.id().equals(h.id()));
        z.setStock(stock, ids(stock));
        z.seguirPlanes(false);
        assertTrue(p.criando.containsKey(g.id));
        int[] v = sinNada();
        v[g.set.get(0)] = 31;
        Breeder h1 = b(725, 'F', v, 'U', (char) 0);
        stock.add(h1);
        z.setStock(stock, ids(stock));
        z.seguirPlanes(false);
        assertTrue(p.hecho.contains(g.id), "tu hembra con el IV");
        assertFalse(p.evo.contains(g.id));
        // Nada de la guía se suelta
        z.seguirPlanes(false);
        assertEquals(h1.id(), p.asig.get(g.id));
    }

    @Test
    void conTuHembraNoHayGuia() {
        Breeder f = b(725, 'F', iv(Stats.ATQ), 'U', (char) 0), m = b(725, 'M', sinNada(), 'S', (char) 0);
        Crianzas z = guia(List.of(f, m));
        PlanCria p = z.planAqui();
        assertNull(conGuia(p, "G"));
        assertNull(conGuia(p, "D"));
        assertTrue(p.asig.containsValue(f.id()));
        assertFalse(p.asig.containsValue(m.id()));
    }

    @Test
    void opcionConIvDeMasRearmaLaCadena() {
        List<Breeder> stock = stockLitten();
        Breeder psy = b(54, 'F', iv(Stats.PS, Stats.DEF, Stats.ATQE, Stats.DEFE, Stats.VEL));
        Breeder absol = b(359, 'F', iv(Stats.PS, Stats.ATQ, Stats.DEF, Stats.VEL));
        stock.add(psy);
        stock.add(absol);
        Crianzas z = litten(stock);
        z.crearPlan(false);
        PlanCria p = z.planAqui();
        assertNotNull(p);
        int antes = z.crucesPlan(p).size();
        List<Crianzas.Opcion> ops = z.opcionesPC(p);
        Crianzas.Opcion op = null;
        for (Crianzas.Opcion o : ops) if (o.b().id().equals(psy.id())) op = o;
        assertNotNull(op, "Psyduck sale como opción");
        assertTrue(op.set().size() >= 3, "Psyduck va al menos como 3x31: " + op.set());
        assertTrue(op.cruces() > 0);
        z.usarRehacer(psy.id());
        p = z.planAqui();
        assertTrue(p.asig.containsValue(psy.id()), "Psyduck queda en la cadena");
        assertTrue(z.crucesPlan(p).size() < antes, "ahorra cruces: " + z.crucesPlan(p).size() + " < " + antes);
        for (PlanCria.Nodo n : p.nodos) if (psy.id().equals(p.asig.get(n.id))) {
            assertTrue(n.set.size() >= 3);
            assertTrue(n.padre == null || !p.nodo(n.padre).set.stream().allMatch(s -> psy.iv()[s] == 31), "no va debajo de un cruce que ya cubre");
        }
    }

    @Test
    void elegirOtraVezUsaLosDeIvDeMas() {
        List<Breeder> stock = stockLitten();
        Breeder psy = b(54, 'F', iv(Stats.PS, Stats.DEF, Stats.ATQE, Stats.DEFE, Stats.VEL));
        Breeder absol = b(359, 'F', iv(Stats.PS, Stats.ATQ, Stats.DEF, Stats.VEL));
        stock.add(psy);
        stock.add(absol);
        Crianzas z = litten(stock);
        z.crearPlan(false);
        int antes = z.crucesPlan(z.planAqui()).size();
        z.crearPlan(true);
        PlanCria p = z.planAqui();
        int despues = z.crucesPlan(p).size();
        assertTrue(despues < antes, despues + " < " + antes);
        assertTrue(p.asig.containsValue(psy.id()) || p.asig.containsValue(absol.id()));
    }

    /** Hembras con IV de más (como un Azumarill): nunca van de macho, ni en las opciones ni al usarlas. */
    @Test
    void opcionesNuncaCambianElSexo() {
        List<Breeder> stock = stockLitten();
        Breeder azu = b(184, 'F', iv(Stats.PS, Stats.ATQ, Stats.DEF, Stats.DEFE));
        Breeder psy = b(54, 'F', iv(Stats.PS, Stats.DEF, Stats.ATQE, Stats.DEFE, Stats.VEL));
        stock.add(azu);
        stock.add(psy);
        Crianzas z = litten(stock);
        z.crearPlan(false);
        for (Crianzas.Opcion o : z.opcionesPC(z.planAqui()))
            assertTrue(o.b().g() == 'X' || o.b().g() == o.g(), o.b().n() + " va como " + o.g());
        for (Breeder x : List.of(azu, psy)) {
            z.usarRehacer(x.id());
            sinCambioDeSexo(z.planAqui());
        }
        z.crearPlan(true);
        sinCambioDeSexo(z.planAqui());
    }

    /** Un Pokémon con muchos IV útiles nunca va en un paso de 2 o más IV menos (se gastaría al criar). */
    @Test
    void opcionesNuncaGastanIvDeMas() {
        List<Breeder> stock = stockLitten();
        Breeder psy = b(54, 'F', iv(Stats.PS, Stats.DEF, Stats.ATQE, Stats.DEFE, Stats.VEL));
        stock.add(psy);
        Crianzas z = litten(stock);
        z.crearPlan(false);
        PlanCria p = z.planAqui();
        for (Crianzas.Opcion o : z.opcionesPC(p)) {
            int ut = 0;
            for (int s : p.val.keySet()) if (o.b().iv()[s] == p.val(s)) ut++;
            assertTrue(ut <= o.set().size() + 1, o.b().n() + " con " + ut + " útiles iría en un paso de " + o.set().size());
        }
    }

    /** Litten de 6 IV con la hembra de su línea trayendo VEL. */
    private static Crianzas litten6(List<Breeder> stock) {
        Crianzas z = new Crianzas();
        z.setStock(stock, ids(stock));
        CriaCfg c = z.cfg();
        c.spId = 725;
        c.spName = Especies.name(725);
        c.val = new Integer[]{31, 31, 31, 31, 31, 31};
        c.n = 6;
        c.spStat = Stats.VEL;
        c.spMas = new ArrayList<>();
        return z;
    }

    private static List<Breeder> stockLitten6() {
        List<Breeder> l = new ArrayList<>();
        l.add(b(725, 'F', iv(Stats.VEL)));
        for (int s = 0; s < 6; s++)
            for (int k = 0; k < 4; k++) {
                l.add(b(56, 'M', iv(s)));
                l.add(b(56, 'F', iv(s)));
            }
        return l;
    }

    /**
     * El caso del Psyduck: 5x31 sin ATQ y una cría ya hecha con DEF, DFE y ATQ. Lo mejor es cruzarlos directo
     * (el Psyduck como 4x31), no gastar el Psyduck como 3x31 para criar otro 4x31.
     */
    @Test
    void tramoUsaElDeIvDeMasDirecto() {
        List<Breeder> stock = stockLitten6();
        Crianzas z = litten6(stock);
        z.crearPlan(false);
        PlanCria p = z.planAqui();
        assertNotNull(p);
        // Una cría hecha de 3 IV con ATQ, en un cruce de 3 que lleve ATQ, DEF y DFE
        PlanCria.Nodo tres = null;
        for (PlanCria.Nodo n : p.nodos)
            if (!n.hijos.isEmpty() && !n.sp && n.set.size() == 3 && n.set.contains(Stats.ATQ) && tres == null) tres = n;
        assertNotNull(tres, "la cadena tiene un cruce de 3 con ATQ");
        char g = z.sexoLugarDe(p, tres);
        int[] civ = iv();
        for (int s : tres.set) civ[s] = 31;
        Breeder cria = b(56, g, civ);
        Breeder psy = b(54, 'F', iv(Stats.PS, Stats.DEF, Stats.ATQE, Stats.DEFE, Stats.VEL));   // todo menos ATQ
        stock.add(cria);
        stock.add(psy);
        z.setStock(stock, ids(stock));
        for (PlanCria.Nodo x : z.subarbol(p, tres.id)) if (!x.hijos.isEmpty()) p.hecho.add(x.id);
        p.asig.put(tres.id, cria.id());
        int antes = 0;
        for (PlanCria.Nodo c : z.crucesPlan(p)) if (!p.hecho.contains(c.id)) antes++;
        Crianzas.Opcion op = null;
        for (Crianzas.Opcion o : z.opcionesPC(p)) if (o.b().id().equals(psy.id())) op = o;
        assertNotNull(op, "sale la opción del Psyduck");
        assertTrue(op.set().size() >= 4, "Psyduck va como 4x31 o más: " + op.set());
        if (op.tramo() != null) z.usarTramo(op.tramo());
        else z.usarRehacer(psy.id());
        PlanCria q = z.planAqui();
        int despues = 0;
        for (PlanCria.Nodo c : z.crucesPlan(q)) if (!q.hecho.contains(c.id)) despues++;
        assertTrue(despues < antes, "menos cruces: " + despues + " < " + antes);
        for (PlanCria.Nodo n : q.nodos) if (psy.id().equals(q.asig.get(n.id))) assertTrue(n.set.size() >= 4, "Psyduck en un paso de " + n.set.size());
        assertTrue(q.asig.containsValue(cria.id()), "usa la cría ya hecha");
        sinCambioDeSexo(q);
    }

    private static void sinCambioDeSexo(PlanCria p) {
        assertTrue(p.cambio.isEmpty(), "nadie cambia de sexo: " + p.cambio);
        for (var e : p.asig.entrySet()) {
            String g = p.genero.get(e.getValue());
            var inf = p.info.get(e.getValue());
            if (g != null && inf != null && inf.g != 'X') assertEquals(String.valueOf(inf.g), g, "lugar " + e.getKey());
        }
    }

    @Test
    void opcionesRapidas() {
        List<Breeder> stock = stockLitten();
        int[][] combos = {{Stats.PS, Stats.DEF}, {Stats.ATQ, Stats.VEL}, {Stats.DEF, Stats.DEFE}, {Stats.PS, Stats.VEL, Stats.ATQ}, {Stats.DEFE, Stats.VEL, Stats.DEF}};
        for (int k = 0; k < 40; k++) stock.add(b(56, k % 2 == 0 ? 'M' : 'F', iv(combos[k % combos.length])));
        Crianzas z = litten(stock);
        z.crearPlan(false);
        long t0 = System.nanoTime();
        List<Crianzas.Opcion> ops = z.opcionesPC(z.planAqui());
        long ms = (System.nanoTime() - t0) / 1_000_000;
        t0 = System.nanoTime();
        z.crearPlan(true);
        assertTrue(ms < 3000);
    }

    /** Un Pokémon igual a la cría que ya tenías no cuenta: ni con los padres en tu PC ni después de que se van. */
    @Test
    void criaQueYaTeniasNoCuenta() throws Exception {
        List<Breeder> stock = new ArrayList<>();
        for (int s : new int[]{Stats.PS, Stats.ATQ, Stats.DEF})
            for (char g : new char[]{'M', 'F'}) for (int k = 0; k < 3; k++) stock.add(b(58, g, iv(s)));
        Crianzas z = crianza(58, stock);
        z.cfg().val[Stats.DEF] = 31;
        z.cfg().n = 3;
        z.cfg().spStat = Stats.DEF;
        z.crearPlan(false);
        PlanCria p = z.planAqui();
        PlanCria.Nodo c = null;
        for (PlanCria.Nodo n : z.crucesPlan(p)) {
            if (n.padre == null) continue;
            boolean hojas = true;
            for (int h : n.hijos) if (!p.nodo(h).hijos.isEmpty() || !p.asig.containsKey(h)) hojas = false;
            if (hojas) c = n;
        }
        assertNotNull(c);
        int[] v = iv();
        for (int s : c.set) v[s] = 31;
        char g = z.sexoLugarDe(p, c);
        // Ya tenías uno igual: con los padres en tu PC no es la cría
        Breeder viejo = b(58, g, v);
        List<Breeder> con = new ArrayList<>(stock);
        con.add(viejo);
        z.setStock(con, ids(con));
        z.seguirPlanes(false);
        assertFalse(p.hecho.contains(c.id), "los padres siguen en tu PC");
        Thread.sleep(2100);
        // Los padres se van: el que ya tenías tampoco es la cría
        Set<String> fuera = new HashSet<>();
        for (int h : c.hijos) fuera.add(p.asig.get(h));
        con.removeIf(x -> fuera.contains(x.id()));
        z.setStock(con, ids(con));
        z.seguirPlanes(false);
        assertTrue(p.criando.containsKey(c.id));
        assertFalse(p.hecho.contains(c.id), "el que ya tenías no cuenta");
        // Nace la cría de verdad
        Breeder cria = b(58, g, v);
        con.add(cria);
        z.setStock(con, ids(con));
        z.seguirPlanes(false);
        assertTrue(p.hecho.contains(c.id));
        assertEquals(cria.id(), p.asig.get(c.id));
    }

    /** Con el huevo visto, solo cuenta la cría que sale de él: misma especie, IVs y sexo forzado. */
    @Test
    void criaConfirmadaConElHuevo() throws Exception {
        List<Breeder> stock = new ArrayList<>();
        for (int s : new int[]{Stats.PS, Stats.ATQ, Stats.DEF})
            for (char g : new char[]{'M', 'F'}) for (int k = 0; k < 3; k++) stock.add(b(58, g, iv(s)));
        Crianzas z = crianza(58, stock);
        z.cfg().val[Stats.DEF] = 31;
        z.cfg().n = 3;
        z.cfg().spStat = Stats.DEF;
        z.crearPlan(false);
        PlanCria p = z.planAqui();
        PlanCria.Nodo c = null;
        for (PlanCria.Nodo n : z.crucesPlan(p)) {
            if (n.padre == null) continue;
            boolean hojas = true;
            for (int h : n.hijos) if (!p.nodo(h).hijos.isEmpty() || !p.asig.containsKey(h)) hojas = false;
            if (hojas) c = n;
        }
        assertNotNull(c);
        int[] v = iv();
        for (int s : c.set) v[s] = 31;
        char g = z.sexoLugarDe(p, c);
        int otra = -1;
        for (int s = 0; s < 6 && otra < 0; s++) if (v[s] != 31) otra = s;
        int[] delHuevo = v.clone();
        delHuevo[otra] = 17;
        // Los padres se van a la guardería
        List<Breeder> con = new ArrayList<>(stock);
        z.setStock(con, ids(con));
        Set<String> fuera = new HashSet<>();
        for (int h : c.hijos) fuera.add(p.asig.get(h));
        con.removeIf(x -> fuera.contains(x.id()));
        z.setStock(con, ids(con));
        z.seguirPlanes(false);
        assertTrue(p.criando.containsKey(c.id));
        Thread.sleep(50);
        // Aparece el huevo
        Map<String, Huevo> hs = new HashMap<>();
        hs.put("eeeeeeee-0000-0000-0000-000000000001", new Huevo(58, delHuevo.clone(), g, false, 0L));
        z.verHuevos(hs);
        // Llega uno con los IV del paso que no salió de ese huevo: no cuenta
        Breeder otro = b(58, g, v);
        con.add(otro);
        z.setStock(con, ids(con));
        z.seguirPlanes(false);
        assertFalse(p.hecho.contains(c.id), "no salió del huevo");
        // Nace la cría del huevo
        Breeder cria = b(58, g, delHuevo);
        con.add(cria);
        z.setStock(con, ids(con));
        z.seguirPlanes(false);
        assertTrue(p.hecho.contains(c.id));
        assertEquals(cria.id(), p.asig.get(c.id));
        assertTrue(z.huevos.isEmpty(), "el huevo ya se usó");
    }
}
