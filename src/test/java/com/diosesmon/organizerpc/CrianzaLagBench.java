package com.diosesmon.organizerpc;

import com.diosesmon.organizerpc.crianza.Breeder;
import com.diosesmon.organizerpc.crianza.CriaCfg;
import com.diosesmon.organizerpc.crianza.Crianzas;
import com.diosesmon.organizerpc.crianza.Especies;
import com.diosesmon.organizerpc.crianza.PlanCria;
import com.diosesmon.organizerpc.crianza.Stats;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.Supplier;

/** Mide lo que el planificador hace en cada cuadro con varias crianzas de 6 IV y una PC llena. */


class CrianzaLagBench {
    private static int next;

    @BeforeAll
    static void datos() throws Exception {
        Especies.load();
        Crianzas.sincrono = false;
    }

    private static Breeder b(int dex, char g, int[] iv) {
        String id = String.format("%08x-0000-4000-8000-%012d", 0x10000000 + ++next * 7919, next);
        return new Breeder(id, dex, Especies.name(dex), g, Especies.huevosDe(dex), iv, "Caja 1", 'B', (char) 0);
    }

    private static CriaCfg slot(Crianzas z, String id, int dex) {
        z.slot = id;
        CriaCfg c = z.cfg();
        c.spId = dex;
        c.spName = Especies.name(dex);
        c.val = new Integer[]{31, 31, 31, 31, 31, 31};
        c.n = 6;
        c.spStat = Stats.VEL;
        c.spMas = new ArrayList<>();
        return c;
    }

    private static long t(String what, int reps, Runnable r) {
        long t0 = System.nanoTime();
        for (int i = 0; i < reps; i++) r.run();
        long us = (System.nanoTime() - t0) / 1000 / reps;
        System.out.println("BENCH " + what + ": " + us + " us");
        return us;
    }

    @Test
    void lag() {
        Random rnd = new Random(7);
        int[] dexes = {54, 56, 58, 359, 725, 704, 183, 184, 220, 361, 86, 87, 131, 341, 318, 129, 349, 270, 271, 708};
        List<Breeder> stock = new ArrayList<>();
        stock.add(b(725, 'F', new int[]{15, 15, 15, 15, 15, 31}));
        stock.add(b(704, 'F', new int[]{15, 15, 15, 15, 15, 31}));
        for (int k = 0; k < 400; k++) {
            int[] iv = {15, 15, 15, 15, 15, 15};
            int n = 1 + (rnd.nextInt(10) < 7 ? 0 : rnd.nextInt(3));
            for (int j = 0; j < n; j++) iv[rnd.nextInt(6)] = 31;
            stock.add(b(dexes[rnd.nextInt(dexes.length)], rnd.nextBoolean() ? 'M' : 'F', iv));
        }
        Set<String> ids = new HashSet<>();
        for (Breeder x : stock) ids.add(x.id());
        Crianzas z = new Crianzas();
        z.setStock(stock, ids);
        slot(z, "a", 725);
        t("crearPlan a", 1, () -> z.crearPlan(false));
        slot(z, "b", 704);
        t("crearPlan b", 1, () -> z.crearPlan(false));
        slot(z, "c", 58);
        t("crearPlan c", 1, () -> z.crearPlan(false));
        for (String s : List.of("a", "b", "c")) {
            z.slot = s;
            PlanCria p = z.planAqui();
            System.out.println("slot " + s + " plan " + (p != null) + " fijo " + (z.planFijo() != null));
            t(s + " frame hembraAuto", 50, z::hembraAuto);
            t(s + " frame sincronizarPlan", 50, z::sincronizarPlan);
            t(s + " frame planPC", 50, z::planPC);
            t(s + " frame arbol", 50, z::arbol);
            t(s + " frame faltanRuta", 50, z::faltanRuta);
            if (p != null) {
                t(s + " frame crucesPlan", 50, () -> z.crucesPlan(p));
                t(s + " frame numerosPlan", 50, () -> z.numerosPlan(p));
                t(s + " frame faltanPlan", 50, () -> z.faltanPlan(p));
                t(s + " opcionesPC primera", 1, () -> z.opcionesPC(p));
                t(s + " frame opcionesPC", 50, () -> z.opcionesPC(p));
            }
        }
        z.slot = "a";
        t("elegir otra vez a", 1, () -> z.crearPlan(true));
        t("buscar faltantes a", 1, z::rellenarPlan);
        t("parejasJson", 5, z::parejasJson);
        t("setStock+seguirPlanes", 5, () -> {
            z.setStock(stock, ids);
            z.seguirPlanes(false);
        });
        Supplier<Long> sw = () -> t("cambiar crianza + frame", 1, () -> {
            z.slot = z.slot.equals("a") ? "b" : "a";
            z.hembraAuto();
            z.sincronizarPlan();
            z.arbol();
            z.faltanRuta();
            PlanCria p = z.planAqui();
            if (p != null) z.opcionesPC(p);
        });
        for (int i = 0; i < 4; i++) sw.get();
        z.setStock(stock, ids);
        z.seguirPlanes(false);
        for (int i = 0; i < 4; i++) sw.get();
    }
}
