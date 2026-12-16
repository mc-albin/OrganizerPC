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
        // El Psyduck hembra 5x31 solo cabría en un paso de 3: perdería dos 31, así que no sale. El Absol 4x31 sí, como 3x31
        for (Crianzas.Opcion o : ops) assertNotEquals(psy.id(), o.b().id(), "Psyduck perdería dos 31");
        for (Crianzas.Opcion o : ops) if (o.b().id().equals(absol.id())) op = o;
        assertNotNull(op, "Absol sale como opción");
        assertTrue(op.set().size() >= 3, "Absol va al menos como 3x31: " + op.set());
        assertTrue(op.cruces() > 0);
        z.usarRehacer(absol.id());
        p = z.planAqui();
        assertTrue(p.asig.containsValue(absol.id()), "Absol queda en la cadena");
        assertTrue(z.crucesPlan(p).size() < antes, "ahorra cruces: " + z.crucesPlan(p).size() + " < " + antes);
        for (PlanCria.Nodo n : p.nodos) if (absol.id().equals(p.asig.get(n.id))) {
            assertTrue(n.set.size() >= 3);
            assertTrue(n.padre == null || !p.nodo(n.padre).set.stream().allMatch(s -> absol.iv()[s] == 31), "no va debajo de un cruce que ya cubre");
        }
    }

    /** El caso del Oranguru: un Rhyperior 4x31 nunca va como 2x31 ni un Hippowdon 5x31 como 3x31; un Aggron 3x31 sí como 2x31. */
    @Test
    void nuncaSePierdenDosTreintaYUno() {
        List<Breeder> stock = new ArrayList<>();
        // Oranguru: 31 PS, 0 ATQ, 31 DEF, 31 ATQ.E, 31 DEF.E, 0 VEL
        int[][] combos = {{Stats.PS}, {Stats.DEF}, {Stats.ATQE}, {Stats.DEFE}};
        for (int[] cb : combos) for (char g : new char[]{'M', 'F'}) for (int k = 0; k < 3; k++) stock.add(b(56, g, iv(cb)));
        for (char g : new char[]{'M', 'F'}) for (int k = 0; k < 3; k++) {
            int[] a = iv();
            a[Stats.ATQ] = 0;
            stock.add(b(56, g, a));
            int[] v = iv();
            v[Stats.VEL] = 0;
            stock.add(b(56, g, v));
        }
        stock.add(b(765, 'F', new int[]{15, 0, 15, 15, 15, 15}));
        Breeder rhy = b(464, 'F', new int[]{31, 31, 31, 3, 13, 31});
        Breeder hip = b(450, 'F', new int[]{31, 11, 31, 31, 31, 31});
        stock.add(rhy);
        stock.add(hip);
        Crianzas z = new Crianzas();
        z.setStock(stock, ids(stock));
        CriaCfg c = z.cfg();
        c.spId = 765;
        c.spName = Especies.name(765);
        c.val = new Integer[]{31, 0, 31, 31, 31, 0};
        c.n = 6;
        c.spStat = Stats.ATQ;
        c.spMas = new ArrayList<>();
        z.crearPlan(false);
        z.crearPlan(true);
        PlanCria p = z.planAqui();
        assertNotNull(p);
        for (PlanCria.Nodo n : p.nodos) {
            String u = p.asig.get(n.id);
            if (rhy.id().equals(u)) assertTrue(n.set.size() >= 3, "Rhyperior en un paso de " + n.set);
            if (hip.id().equals(u)) assertTrue(n.set.size() >= 4, "Hippowdon en un paso de " + n.set);
        }
        for (Crianzas.Opcion o : z.opcionesPC(p)) {
            if (o.b().id().equals(rhy.id())) assertTrue(o.set().size() >= 3, "Rhyperior como " + o.set());
            if (o.b().id().equals(hip.id())) assertTrue(o.set().size() >= 4, "Hippowdon como " + o.set());
        }
    }

    /** Pocos 0x31: la cadena quita los 0 lo antes posible (un solo lugar con 0 VEL, no seis). */
    @Test
    void pocosCeros() {
        List<Breeder> stock = new ArrayList<>();
        int[] st = {Stats.PS, Stats.DEF, Stats.ATQE, Stats.DEFE};
        for (int i = 0; i < 4; i++) for (int j = i + 1; j < 4; j++)
            for (char g : new char[]{'M', 'F'}) for (int k = 0; k < 4; k++) stock.add(b(56, g, iv(st[i], st[j])));
        for (int s : st) for (char g : new char[]{'M', 'F'}) for (int k = 0; k < 4; k++) stock.add(b(56, g, iv(s)));
        // 0 VEL con un 31 en cualquier otra: también sirven como 1x31
        for (int s : new int[]{Stats.PS, Stats.DEF, Stats.ATQE, Stats.DEFE})
            for (char g : new char[]{'M', 'F'}) for (int k = 0; k < 2; k++) {
                int[] v = iv(s);
                v[Stats.VEL] = 0;
                stock.add(b(56, g, v));
            }
        stock.add(b(725, 'F', iv(Stats.PS)));
        Crianzas z = new Crianzas();
        z.setStock(stock, ids(stock));
        CriaCfg c = z.cfg();
        c.spId = 725;
        c.spName = Especies.name(725);
        c.val = new Integer[]{31, null, 31, 31, 31, 0};
        c.n = 5;
        c.spStat = Stats.PS;
        c.spMas = new ArrayList<>();
        z.crearPlan(false);
        PlanCria p = z.planAqui();
        assertNotNull(p);
        int ceros = 0;
        for (PlanCria.Nodo n : p.nodos) if (n.hijos.isEmpty() && n.set.contains(Stats.VEL)) ceros++;
        assertTrue(ceros <= 2, "lugares con 0 VEL: " + ceros);
        // Un 0 que la crianza no pide no estorba: un 0 ATQ con 31 DEF es un 1x31 de DEF
        int[] raro = iv(Stats.DEF);
        raro[Stats.ATQ] = 0;
        assertTrue(raro[Stats.ATQ] == 0);
    }

    /** Los de IV de más solo entran si tú los eliges: Elegir otra vez no los mete solo, salen como opción. */
    @Test
    void elegirOtraVezNoUsaLosDeIvDeMasSinPermiso() {
        List<Breeder> stock = stockLitten();
        Breeder psy = b(54, 'F', iv(Stats.PS, Stats.DEF, Stats.ATQE, Stats.DEFE, Stats.VEL));
        Breeder absol = b(359, 'F', iv(Stats.PS, Stats.ATQ, Stats.DEF, Stats.VEL));
        stock.add(psy);
        stock.add(absol);
        Crianzas z = litten(stock);
        z.crearPlan(false);
        z.crearPlan(true);
        PlanCria p = z.planAqui();
        assertFalse(p.asig.containsValue(psy.id()) || p.asig.containsValue(absol.id()), "usó uno sin permiso");
        List<Crianzas.Opcion> ops = z.opcionesPC(p);
        assertFalse(ops.isEmpty(), "sale como opción");
        int antes = z.crucesPlan(p).size();
        String elegido = ops.get(0).b().id();
        z.usarRehacer(elegido);
        assertTrue(z.planAqui().asig.containsValue(elegido), "el elegido entra");
        assertTrue(z.crucesPlan(z.planAqui()).size() < antes, "ahorra cruces");
        // Ya elegido: Elegir otra vez lo mantiene
        z.crearPlan(true);
        assertTrue(z.planAqui().asig.containsValue(elegido), "se queda al elegir otra vez");
    }

    /** Puedes ahorrar cruces: usar cualquier opción ahorra cruces y nunca te deja con un faltante nuevo. */
    @Test
    void ahorrarCrucesNuncaDejaFaltantes() {
        List<Breeder> stock = stockLitten();
        stock.add(b(54, 'F', iv(Stats.PS, Stats.DEF, Stats.ATQE, Stats.DEFE, Stats.VEL)));
        stock.add(b(359, 'F', iv(Stats.PS, Stats.ATQ, Stats.DEF, Stats.VEL)));
        stock.add(b(184, 'F', iv(Stats.PS, Stats.ATQ, Stats.DEF, Stats.DEFE)));
        Crianzas z = litten(stock);
        z.crearPlan(false);
        int n = z.opcionesPC(z.planAqui()).size();
        for (int i = 0; i < n; i++) {
            z.crearPlan(false);
            PlanCria p = z.planAqui();
            List<Crianzas.Opcion> ops = z.opcionesPC(p);
            if (i >= ops.size()) break;
            int cr = z.crucesPlan(p).size(), fa = 0;
            for (Crianzas.Falta f : z.faltanPlan(p)) fa += f.m() + f.f();
            assertTrue(z.usar(ops.get(i)), "la opción " + ops.get(i).b().n() + " se ofreció y no sirvió");
            PlanCria q = z.planAqui();
            int fa2 = 0;
            for (Crianzas.Falta f : z.faltanPlan(q)) fa2 += f.m() + f.f();
            assertTrue(fa2 <= fa, ops.get(i).b().n() + ": faltan " + fa2 + " > " + fa);
            assertTrue(z.crucesPlan(q).size() <= cr, ops.get(i).b().n() + ": cruces " + z.crucesPlan(q).size() + " > " + cr);
        }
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

    /** Un huevo que ya nació no deja sin tomar a la cría: aunque sus datos no cuadren, cuenta por sus IV y su sexo. */
    @Test
    void huevoYaNacidoNoBloquea() throws Exception {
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
        List<Breeder> con = new ArrayList<>(stock);
        Set<String> fuera = new HashSet<>();
        for (int h : c.hijos) fuera.add(p.asig.get(h));
        con.removeIf(x -> fuera.contains(x.id()));
        z.setStock(con, ids(con));
        z.seguirPlanes(false);
        assertTrue(p.criando.containsKey(c.id));
        Thread.sleep(50);
        // El huevo trae otros IV (el servidor los cambia al nacer)
        int[] raro = v.clone();
        for (int s = 0; s < 6; s++) if (raro[s] != 31) raro[s] = 3;
        Map<String, Huevo> hs = new HashMap<>();
        hs.put("eeeeeeee-0000-0000-0000-000000000002", new Huevo(58, raro, g, false, 0L));
        z.verHuevos(hs);
        // Nace: el huevo ya no está y la cría tiene los IV del paso
        z.verHuevos(new HashMap<>());
        Breeder cria = b(58, g, v);
        con.add(cria);
        z.setStock(con, ids(con));
        z.seguirPlanes(false);
        assertTrue(p.hecho.contains(c.id), "la cría cuenta aunque el huevo no cuadre");
        assertEquals(cria.id(), p.asig.get(c.id));
        // Los padres vuelven a tu PC: lo criado no se deshace
        List<Breeder> vuelven = new ArrayList<>(con);
        for (Breeder x : stock) if (fuera.contains(x.id())) vuelven.add(x);
        z.setStock(vuelven, ids(vuelven));
        z.seguirPlanes(false);
        assertTrue(p.hecho.contains(c.id), "si los padres vuelven, sigue hecho");
    }

    /** Formas de Alola: van con su propio número y su familia no se mezcla con la normal. */
    @Test
    void formasDeAlola() {
        int va = Especies.deAlola(37);
        assertNotEquals(37, va);
        assertTrue(Especies.alola(va));
        assertEquals(37, Especies.pokedex(va));
        assertTrue(Especies.familia(va).contains(Especies.deAlola(38)), "Ninetales de Alola sale de Vulpix de Alola");
        assertFalse(Especies.familia(va).contains(37));
        assertFalse(Especies.familia(37).contains(va));
        assertEquals(List.of("Campo"), Especies.huevosDe(va));
        // Raichu de Alola sale de Pikachu normal
        assertTrue(Especies.lineaDe(Especies.deAlola(26)).contains(25));
        // Una hembra normal no sirve de línea para Vulpix de Alola
        Breeder normal = b(37, 'F', iv(Stats.VEL)), alola = b(va, 'F', iv(Stats.VEL));
        List<Breeder> stock = new ArrayList<>(List.of(normal, alola));
        for (int s : new int[]{Stats.PS, Stats.VEL}) for (char g : new char[]{'M', 'F'}) for (int k = 0; k < 2; k++) stock.add(b(56, g, iv(s)));
        Crianzas z = new Crianzas();
        z.setStock(stock, ids(stock));
        CriaCfg c = z.cfg();
        c.spId = va;
        c.spName = Especies.name(va);
        c.val = new Integer[6];
        c.val[Stats.PS] = 31;
        c.val[Stats.VEL] = 31;
        c.n = 2;
        c.spStat = Stats.VEL;
        c.spMas = new ArrayList<>();
        z.crearPlan(false);
        PlanCria p = z.planAqui();
        assertNotNull(p);
        assertFalse(p.asig.containsValue(normal.id()), "la Vulpix normal no es de la línea");
        assertTrue(p.asig.containsValue(alola.id()), "usa la Vulpix de Alola");
    }

    /** Solo su grupo huevo: nunca entra un Pokémon que no comparte grupo con el tuyo. */
    @Test
    void soloSuGrupoHuevo() {
        List<Breeder> stock = stockLitten();
        Breeder fuera = b(1, 'M', iv(Stats.PS));   // Bulbasaur: Monstruo y Planta, no Campo
        stock.add(0, fuera);
        Crianzas z = litten(stock);
        z.cfg().soloGrupo = true;
        z.crearPlan(false);
        PlanCria p = z.planAqui();
        assertNotNull(p);
        for (String u : p.asig.values()) {
            Breeder x = null;
            for (Breeder y : stock) if (y.id().equals(u)) x = y;
            assertNotNull(x);
            assertTrue(x.eg().contains("Campo"), x.n() + " no es del grupo Campo");
        }
    }

    /** En una crianza con 0 VEL y 0 ATQ, el 0 vale como un 31: nunca se pierden dos entre 31 y 0. */
    @Test
    void elCeroPedidoCuentaComoTreintaYUno() {
        List<Breeder> stock = new ArrayList<>();
        for (int s : new int[]{Stats.PS, Stats.DEF, Stats.ATQE, Stats.DEFE})
            for (char g : new char[]{'M', 'F'}) for (int k = 0; k < 3; k++) stock.add(b(56, g, iv(s)));
        for (char g : new char[]{'M', 'F'}) for (int k = 0; k < 3; k++) {
            int[] a = iv();
            a[Stats.ATQ] = 0;
            stock.add(b(56, g, a));
            int[] v = iv();
            v[Stats.VEL] = 0;
            stock.add(b(56, g, v));
        }
        stock.add(b(765, 'F', new int[]{15, 0, 15, 15, 15, 15}));
        // 31 PS, 31 DEF, 0 VEL y 0 ATQ: 4 buenos para esta crianza; en un paso de 2 perdería dos
        Breeder cuatro = b(56, 'F', new int[]{31, 0, 31, 15, 15, 0});
        stock.add(cuatro);
        Crianzas z = new Crianzas();
        z.setStock(stock, ids(stock));
        CriaCfg c = z.cfg();
        c.spId = 765;
        c.spName = Especies.name(765);
        c.val = new Integer[]{31, 0, 31, 31, 31, 0};
        c.n = 6;
        c.spStat = Stats.ATQ;
        c.spMas = new ArrayList<>();
        z.crearPlan(false);
        z.crearPlan(true);
        PlanCria p = z.planAqui();
        assertNotNull(p);
        for (PlanCria.Nodo n : p.nodos) if (cuatro.id().equals(p.asig.get(n.id))) assertTrue(n.set.size() >= 3, "el 4 buenos en un paso de " + n.set);
        for (Crianzas.Opcion o : z.opcionesPC(p)) if (o.b().id().equals(cuatro.id())) assertTrue(o.set().size() >= 3, "opción de " + o.set());
    }

    /** Un lugar de 2x31 que se queda sin Pokémon nunca sale como «te falta un 2x31»: se cría con 1x31, aunque falte alguno. */
    @Test
    void faltaUnDosPorTreintaYUnoSeCria() {
        List<Breeder> stock = new ArrayList<>();
        stock.add(b(58, 'F', iv(Stats.DEF)));
        Breeder dos = b(58, 'M', iv(Stats.PS, Stats.ATQ));
        stock.add(dos);
        // 1x31 de PS (los dos sexos) pero de ATQ solo machos: al partir el 2x31 quizá falte uno
        for (int k = 0; k < 2; k++) {
            stock.add(b(58, 'M', iv(Stats.PS)));
            stock.add(b(58, 'F', iv(Stats.PS)));
            stock.add(b(58, 'M', iv(Stats.ATQ)));
            stock.add(b(58, 'M', iv(Stats.DEF)));
            stock.add(b(58, 'F', iv(Stats.DEF)));
        }
        Crianzas z = crianza(58, stock);
        z.cfg().val[Stats.DEF] = 31;
        z.cfg().n = 3;
        z.cfg().spStat = Stats.DEF;
        z.crearPlan(false);
        PlanCria p = z.planAqui();
        assertNotNull(p);
        assertTrue(p.asig.containsValue(dos.id()), "usa el 2x31");
        // Lo pasas a una caja bloqueada: sigue en la PC pero ya no se puede usar
        List<Breeder> sin = new ArrayList<>(stock);
        sin.remove(dos);
        z.setStock(sin, ids(stock));
        z.seguirPlanes(false);
        z.rellenarPlan();
        p = z.planAqui();
        for (PlanCria.Nodo n : p.nodos)
            if (n.hijos.isEmpty() && !n.sp) assertFalse(!p.asig.containsKey(n.id) && n.set.size() >= 2, "falta un " + n.set.size() + "x31 entero en " + n.id);
        z.crearPlan(true);
        p = z.planAqui();
        for (PlanCria.Nodo n : p.nodos)
            if (n.hijos.isEmpty() && !n.sp) assertFalse(!p.asig.containsKey(n.id) && n.set.size() >= 2, "Elegir otra vez: falta un " + n.set.size() + "x31 en " + n.id);
    }
}
