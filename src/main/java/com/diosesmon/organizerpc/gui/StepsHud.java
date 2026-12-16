package com.diosesmon.organizerpc.gui;

import com.cobblemon.mod.common.client.CobblemonClient;
import com.cobblemon.mod.common.client.gui.pc.PCGUI;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.diosesmon.organizerpc.OrganizerPCClient;
import com.diosesmon.organizerpc.cobblemon.CrianzaMod;
import com.diosesmon.organizerpc.crianza.CriaCfg;
import com.diosesmon.organizerpc.crianza.Crianzas;
import com.diosesmon.organizerpc.crianza.PlanCria;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pasos a seguir, mientras juegas: solo las parejas que llevas en el equipo, de cualquier crianza; sin ninguna,
 * no sale nada. Cada pareja dice qué brazal lleva cada Pokémon, el sexo que debe salir y los IV de la cría.
 * También sale encima de otras pantallas, como la guardería, y dentro de la PC (también solo las del equipo, más pequeña
 * y abajo a la derecha). Su X la oculta solo donde la cierras: en la PC o fuera. En la PC, cerrada, deja una pestaña
 * para volver a abrirla; Ajustes, Tamaños, también la vuelve a encender.
 * Sitio y tamaño: Ajustes, General, Mover paneles.
 */
public final class StepsHud {
    static final int W = 200;
    private static final int HEAD = 16, CARD = 30, NOTE = 9, GAP = 3;

    private static Datos cache;
    private static long cacheAt;
    private static boolean cacheEnPc;
    /** Dónde se dibujó por última vez (pantalla escalada): x, y, ancho, alto, y la escala. */
    private static float[] last;
    /** La última ficha se dibujó dentro de la PC. */
    private static boolean lastEnPc;
    /** Pestaña para volver a abrir la ficha en la PC (pantalla escalada): x, y, ancho, alto. */
    private static float[] tab;

    private StepsHud() {
    }

    /** Lo que se enseña de una pareja. */
    private record Par(Crianzas.Activa a, List<String> notas) {
    }

    private record Grupo(PlanCria pl, CriaCfg c, int hechos, int total, List<Par> pares) {
    }

    private record Datos(Crianzas z, List<Grupo> grupos) {
    }

    private static Set<String> party() {
        Set<String> s = new HashSet<>();
        try {
            for (Pokemon p : CobblemonClient.INSTANCE.getStorage().getParty().getSlots()) if (p != null) s.add(p.getUuid().toString());
        } catch (Throwable ignored) {
        }
        return s;
    }

    private static boolean enEquipo(PlanCria pl, PlanCria.Nodo c, Set<String> eq) {
        for (int h : c.hijos) {
            String u = pl.asig.get(h);
            if (u != null && eq.contains(u)) return true;
        }
        return false;
    }

    private static List<String> notas(Crianzas z, PlanCria pl, Crianzas.Activa a) {
        List<String> notas = new ArrayList<>();
        if (a.st().equals("shiny")) notas.add("Salió shiny: decide en Planificar crianza");
        if (a.st().equals("evolucionar")) notas.add("Evoluciona la cría antes de criar");
        if (a.st().equals("espera")) notas.add("Espera la cría del paso anterior");
        if (pl.malSexo.contains(a.c().id)) notas.add("La que nació no es del sexo pedido: cría otra");
        if (pl.malCria.containsKey(a.c().id)) notas.add(pl.malCria.get(a.c().id));
        for (int i = 0; i < 2; i++) {
            String u = pl.asig.get(a.c().hijos.get(i));
            if (u != null && pl.cambio.contains(u)) {
                PlanCria.Info inf = pl.info.get(u);
                notas.add("Ponle " + (z.generoDe(pl, u, i, a.c()) == 'M' ? "macho" : "hembra") + " a " + (inf == null ? "?" : inf.n));
            }
        }
        return notas;
    }

    /** todas: para la vista previa de Mover paneles (sin mirar el equipo, como mucho 2). */
    private static Datos datos(boolean todas) {
        return datos(todas, false);
    }

    /** Dentro y fuera de la PC: solo las parejas con un Pokémon en tu equipo; primero las que llevas enteras. */
    private static Datos datos(boolean todas, boolean enPc) {
        if (!CrianzaMod.pcKnown()) return null;
        Crianzas z = CrianzaMod.cz();
        Set<String> eq = todas ? Set.of() : party();
        List<Grupo> grupos = new ArrayList<>();
        List<Integer> peso = new ArrayList<>();
        int n = 0, max = todas ? 2 : 6;
        for (PlanCria pl : z.planesVigentes()) {
            if (pl.fin != null) continue;
            int h = 0, t = 0;
            for (PlanCria.Nodo c : z.crucesPlan(pl)) {
                t++;
                if (pl.hecho.contains(c.id)) h++;
            }
            Map<Integer, Integer> num = z.numerosPlan(pl);
            List<Crianzas.Activa> act = new ArrayList<>();
            for (PlanCria.Nodo c : z.crucesPlan(pl)) if (pl.shiny.containsKey(c.id)) act.add(new Crianzas.Activa(c, "shiny", num.getOrDefault(c.id, 0)));
            act.addAll(z.parejasActivas(pl));
            // También las que esperan una cría: llevas uno de los dos en el equipo y quieres saber qué le toca
            for (PlanCria.Nodo c : z.crucesPlan(pl))
                if (z.estadoCruce(pl, c).equals("espera")) act.add(new Crianzas.Activa(c, "espera", num.getOrDefault(c.id, 0)));
            List<Par> pares = new ArrayList<>();
            for (Crianzas.Activa a : act) {
                // Las que ya están criando no se enseñan
                if (a.st().equals("criando")) continue;
                if (!todas && !enEquipo(pl, a.c(), eq)) continue;
                pares.add(new Par(a, notas(z, pl, a)));
            }
            // La pareja que llevas entera en el equipo va primero: es la que vas a dejar en la guardería
            pares.sort((x, y) -> enteros(pl, y.a().c(), eq) - enteros(pl, x.a().c(), eq));
            int w = 0;
            for (Par p : pares) w = Math.max(w, enteros(pl, p.a().c(), eq));
            if (!pares.isEmpty()) {
                // Con el orden ya puesto, cada grupo entra en su sitio (más arriba cuanto más llevas)
                int at = 0;
                while (at < peso.size() && peso.get(at) >= w) at++;
                grupos.add(at, new Grupo(pl, z.cfg(pl.id), h, t, pares));
                peso.add(at, w);
            }
        }
        // Como mucho 6 parejas en total (2 en la vista previa)
        List<Grupo> out = new ArrayList<>();
        for (Grupo g : grupos) {
            if (n >= max) break;
            List<Par> ps = g.pares().subList(0, Math.min(g.pares().size(), max - n));
            n += ps.size();
            out.add(new Grupo(g.pl(), g.c(), g.hechos(), g.total(), new ArrayList<>(ps)));
        }
        return out.isEmpty() ? null : new Datos(z, out);
    }

    /** Cuántos de los dos padres llevas en el equipo. */
    private static int enteros(PlanCria pl, PlanCria.Nodo c, Set<String> eq) {
        int k = 0;
        for (int h : c.hijos) {
            String u = pl.asig.get(h);
            if (u != null && eq.contains(u)) k++;
        }
        return k;
    }

    private static int alto(Datos d) {
        if (d == null) return 0;
        int h = 2;
        for (Grupo g : d.grupos()) {
            h += HEAD + 2;
            for (Par p : g.pares()) h += CARD + p.notas().size() * NOTE + GAP;
        }
        return h + 1;
    }

    /** Con la GUI en x3 o x4 la ficha sale proporcionalmente más pequeña (en x4 ocupaba media pantalla). */
    static float guiFactor() {
        try {
            double g = MinecraftClient.getInstance().getWindow().getScaleFactor();
            return g <= 2.5 ? 1F : (float) (2.5 / g);
        } catch (Exception e) {
            return 1F;
        }
    }

    /** Tamaño elegido en Mover paneles (30 % a 160 %). */
    static float userScale() {
        float s = OrganizerPCClient.config().stepsScale;
        return s < 0.3F || s > 2F ? 1F : s;
    }

    static float scale() {
        return userScale() * guiFactor();
    }

    /** Tamaño elegido en Mover paneles para la de la PC (30 % a 160 %). */
    static float pcUserScale() {
        float s = OrganizerPCClient.config().stepsPcScale;
        return s < 0.3F || s > 2F ? 1F : s;
    }

    /** En la PC, más pequeña: con la GUI en x3 o x4 tapaba la PC. */
    static float pcBase() {
        try {
            double g = MinecraftClient.getInstance().getWindow().getScaleFactor();
            return (float) ((g <= 2 ? 1 : 2 / g) * 0.85);
        } catch (Exception e) {
            return 0.85F;
        }
    }

    static float pcScale() {
        return pcBase() * pcUserScale();
    }

    /** Dónde va en la PC: donde la pusiste o abajo a la derecha. */
    private static int[] rectPc(int vw, int vh, int w, int h) {
        var cfg = OrganizerPCClient.config();
        int x = cfg.stepsPcX >= 0 ? Math.round(cfg.stepsPcX * vw) : vw - w - 3;
        int y = cfg.stepsPcY >= 0 ? Math.round(cfg.stepsPcY * vh) : vh - h - 3;
        x = Math.max(0, Math.min(vw - w, x));
        y = Math.max(0, Math.min(vh - Math.max(h, 12), y));
        return new int[]{x, y, w, h};
    }

    /** Dónde va en una pantalla de vw x vh, con ancho w y alto h ya escalados. */
    private static int[] rect(int vw, int vh, int w, int h) {
        var cfg = OrganizerPCClient.config();
        int x = cfg.stepsX >= 0 ? Math.round(cfg.stepsX * vw) : vw - w - 4;
        int y = cfg.stepsY >= 0 ? Math.round(cfg.stepsY * vh) : vh / 4;
        x = Math.max(0, Math.min(vw - w, x));
        y = Math.max(0, Math.min(vh - Math.max(h, 12), y));
        return new int[]{x, y, w, h};
    }

    // ------------------------------------------------------------------ Mover paneles

    /** Rectángulo en la PC (coordenadas virtuales del organizador) con el mismo tamaño que tendrá en el juego. */
    static int[] editorRect(OrganizerPanel p) {
        return editorRect(p, false);
    }

    /** enPc: la de la PC, con su tamaño y su sitio. */
    static int[] editorRect(OrganizerPanel p, boolean enPc) {
        float f = (enPc ? pcScale() : scale()) / p.k;
        Datos d = datos(true);
        int h = d == null ? 60 : alto(d);
        int w = Math.round(W * f), hh = Math.round(h * f);
        return enPc ? rectPc(p.vw, p.vh, w, hh) : rect(p.vw, p.vh, w, hh);
    }

    /** Vista previa en Mover paneles: tus parejas de verdad o una ficha de ejemplo. */
    static void drawEditor(Ui ui, OrganizerPanel p, boolean enPc) {
        Datos d = datos(true);
        int[] r = editorRect(p, enPc);
        float f = (enPc ? pcScale() : scale()) / p.k;
        var m = ui.ctx.getMatrices();
        m.push();
        m.translate(r[0], r[1], 0);
        m.scale(f, f, 1F);
        try {
            if (d != null) drawAt(ui, d, 0, 0);
            else {
                ui.panel(0, 0, W, 60);
                ui.text(6, 6, "Pasos a seguir", Ui.TEXT);
                ui.wrapped(6, 20, W - 12, "Aquí salen las parejas que llevas en el equipo mientras juegas.", Ui.TEXT_DIM);
            }
        } finally {
            m.pop();
        }
    }

    // ------------------------------------------------------------------ dibujo

    private static void drawAt(Ui ui, Datos d, int x, int y) {
        int h = alto(d);
        Crianzas z = d.z();
        ui.panel(x, y, W, h);
        int ry = y + 2;
        for (Grupo g : d.grupos()) {
            PlanCria pl = g.pl();
            int col = PlannerWindow.parse(pl.color);
            ui.round(x + 2, ry, W - 4, HEAD, Ui.mix(Ui.SECTION, col, 0.18F));
            ui.rect(x + 2, ry + 2, 2, HEAD - 4, col);
            Sprites.pokemon(ui, g.c() == null ? pl.dex : g.c().spId, x + 6, ry + 1, 14);
            ui.fit(x + 22, ry + 4, W - 90, pl.nombre, Ui.TEXT, false);
            boolean primero = g == d.grupos().get(0);
            ui.textRight(x + W - (primero ? 17 : 6), ry + 4, g.hechos() + " de " + g.total() + " pasos", Ui.TEXT_DIM);
            if (primero) ui.cross(x + W - 12, ry + 5, 6, Ui.TEXT_DIM);
            ry += HEAD + 2;
            Map<Integer, Integer> num = z.numerosPlan(pl);
            String ini = PlannerWindow.initial(pl);
            for (Par p : g.pares()) ry = tarjeta(ui, z, pl, p, num, ini, x + 3, ry, W - 6, col);
        }
    }

    /** Una pareja: brazal Pokémon 1 + Pokémon 2 brazal; debajo el sexo que debe salir y los IV de la cría. */
    private static int tarjeta(Ui ui, Crianzas z, PlanCria pl, Par p, Map<Integer, Integer> num, String ini, int x, int y, int w, int col) {
        Crianzas.Activa a = p.a();
        int h = CARD + p.notas().size() * NOTE;
        ui.box(x, y, w, h, Ui.SECTION, Ui.LINE);
        ui.rect(x + 1, y + 2, 2, h - 4, PlannerWindow.estadoCol(a.st()));
        int bw = PlannerWindow.badge(ui, x + 5, y + 3, pl, ini + a.n());
        // Fila 1: los dos padres
        int ax = x + 8 + bw, area = x + w - 3 - ax, mid = ax + area / 2;
        ui.textCenter(mid + 1, y + 4, "+", Ui.TEXT_DIM);
        padre(ui, z, pl, a.c(), 0, num, ax, mid - 5, y + 2, false);
        padre(ui, z, pl, a.c(), 1, num, mid + 6, x + w - 3, y + 2, true);
        // Fila 2: el sexo que debe salir y los IV de la cría; si con tu tamaño de letra no cabe, se encoge para no salirse
        int ry = y + 17;
        PlanCria.Nodo pd = pl.nodo(a.c().padre);
        String lab;
        int labCol;
        boolean chico;
        if (pd == null) {
            lab = "Sale tu Pokémon final";
            labCol = Ui.GOLD;
            chico = true;
        } else if (z.criaSinSexo(pl, a.c())) {
            lab = "Sale sin sexo";
            labCol = Ui.TEXT_DIM;
            chico = true;
        } else {
            boolean m = z.sexoLugarDe(pl, a.c()) == 'M';
            lab = m ? "♂ Sale macho" : "♀ Sale hembra";
            labCol = m ? PlannerWindow.MALE : PlannerWindow.FEMALE;
            chico = false;
        }
        int lw = (chico ? ui.smallWidth(lab) : ui.width(lab)) + 4;
        int cwid = 0;
        for (int s : a.c().set) cwid += ui.smallWidth(pl.val(s) + " " + com.diosesmon.organizerpc.crianza.Stats.ABR[s]) + 8;
        int need = lw + Math.max(0, cwid - 2), avail = w - 11;
        float f = need > avail ? avail / (float) need : 1F;
        ui.limpiarColor();
        var mt = ui.ctx.getMatrices();
        mt.push();
        mt.translate(x + 8, ry + (1 - f) * 5, 0);
        mt.scale(f, f, 1F);
        if (chico) ui.small(0, 2, lab, labCol);
        else ui.text(0, 1, lab, labCol);
        PlannerWindow.chips(ui, lw, 0, a.c().set, pl, null);
        mt.pop();
        ry += 12;
        for (String n : p.notas()) {
            ui.smallFit(x + 8, ry, w - 12, n, Ui.GOLD);
            ry += NOTE;
        }
        return y + h + GAP;
    }

    /** Un padre en [x1, x2]: a la izquierda brazal, dibujo y nombre; a la derecha al revés. */
    private static void padre(Ui ui, Crianzas z, PlanCria pl, PlanCria.Nodo c, int idx, Map<Integer, Integer> num, int x1, int x2, int y, boolean der) {
        String u = pl.asig.get(c.hijos.get(idx));
        PlanCria.Nodo hijo = pl.nodo(c.hijos.get(idx));
        char g = u != null ? z.generoDe(pl, u, idx, c) : z.sexoLugarDe(pl, hijo);
        int br = z.brazalDe(pl, c, idx);
        PlanCria.Info inf = u == null ? null : pl.info.get(u);
        String n;
        int col = Ui.TEXT;
        if (inf != null) n = inf.n;
        else if (hijo != null && !hijo.hijos.isEmpty()) {
            n = "Cría " + PlannerWindow.initial(pl) + num.getOrDefault(hijo.id, 0);
            col = Ui.TEXT_DIM;
        } else {
            n = "Falta";
            col = Ui.GOLD;
        }
        int sexCol = g == 'M' ? PlannerWindow.MALE : g == 'F' ? PlannerWindow.FEMALE : Ui.TEXT_DIM;
        String sx = g == 'M' ? "♂" : g == 'F' ? "♀" : "○";
        int sw = ui.width(sx) + 2;
        int fixed = (br >= 0 ? 12 : 0) + (inf != null ? 13 : 0) + sw;
        int nw = Math.min(ui.width(n), Math.max(10, x2 - x1 - fixed));
        if (!der) {
            int px = x1;
            if (br >= 0) {
                Sprites.brazal(ui, br, px, y, 11);
                px += 12;
            }
            if (inf != null) {
                Sprites.pokemon(ui, inf.dex, px, y - 1, 12);
                px += 13;
            }
            ui.fit(px, y + 2, nw, n, col, false);
            ui.text(px + nw + 1, y + 2, sx, sexCol);
        } else {
            int px = x2;
            if (br >= 0) {
                px -= 11;
                Sprites.brazal(ui, br, px, y, 11);
                px -= 1;
            }
            if (inf != null) {
                px -= 12;
                Sprites.pokemon(ui, inf.dex, px, y - 1, 12);
                px -= 1;
            }
            ui.fit(px - nw, y + 2, nw, n, col, false);
            ui.text(px - nw - sw, y + 2, sx, sexCol);
        }
    }

    // ------------------------------------------------------------------ en el juego

    /** stepsHud: en la PC; stepsHudOutside: fuera. Cada X apaga solo la suya. */
    private static boolean on(boolean enPc) {
        var cfg = OrganizerPCClient.config();
        return enPc ? cfg.stepsHud : cfg.stepsHudOutside;
    }

    private static void drawOutside(DrawContext ctx, boolean enPc) {
        MinecraftClient mc = MinecraftClient.getInstance();
        last = null;
        tab = null;
        if (mc.options.hudHidden || mc.player == null) return;
        if (!on(enPc)) {
            if (enPc) drawTab(ctx, false);
            return;
        }
        try {
            // Se recalcula 4 veces por segundo, no en cada frame
            long now = System.currentTimeMillis();
            if (now - cacheAt > 250 || cacheEnPc != enPc) {
                long t0 = System.nanoTime();
                cache = datos(false, enPc);
                cacheAt = now;
                cacheEnPc = enPc;
                OrganizerPCClient.lento("pasos a seguir", t0);
            }
            Datos d = cache;
            if (d == null) {
                // Encendida pero sin parejas en el equipo: en la PC se nota con una pestaña
                if (enPc) drawTab(ctx, true);
                return;
            }
            Ui.syncTheme();
            float s = enPc ? pcScale() : scale();
            int vw = ctx.getScaledWindowWidth(), vh = ctx.getScaledWindowHeight();
            int w = Math.round(W * s), hh = Math.round(alto(d) * s);
            // En la PC abajo a la derecha, lejos de la PC y del panel; fuera donde la pusiste
            int[] r = enPc ? rectPc(vw, vh, w, hh) : rect(vw, vh, w, hh);
            var m = ctx.getMatrices();
            m.push();
            m.translate(r[0], r[1], 400);
            m.scale(s, s, 1F);
            drawAt(new Ui(Ui.Mode.DRAW, ctx, -9999, -9999), d, 0, 0);
            m.pop();
            last = new float[]{r[0], r[1], r[2], r[3], s};
            lastEnPc = enPc;
        } catch (Exception e) {
            // Nunca romper el HUD por la crianza
        }
    }

    /** En el HUD del juego, sin ninguna pantalla abierta. */
    public static void renderHud(DrawContext ctx) {
        if (MinecraftClient.getInstance().currentScreen != null) return;
        drawOutside(ctx, false);
        Fiesta.render(ctx);
    }

    /** Encima de otras pantallas (la guardería, el chat, el inventario, la PC…), menos el menú de pausa. */
    public static void renderScreen(Screen s, DrawContext ctx) {
        if (s instanceof GameMenuScreen) return;
        Fiesta.render(ctx);
        // En la PC, no encima de Mover paneles (ahí ya sale su vista previa)
        if (s instanceof PCGUI && PanelEditor.active) return;
        drawOutside(ctx, s instanceof PCGUI);
    }

    /** Cerrada en la PC: una pestaña pequeña abajo a la derecha (solo si llevas parejas en el equipo). */
    private static void drawTab(DrawContext ctx, boolean vacia) {
        long now = System.currentTimeMillis();
        if (!vacia && (now - cacheAt > 250 || !cacheEnPc)) {
            cache = datos(false, true);
            cacheAt = now;
            cacheEnPc = true;
        }
        if (!vacia && cache == null) return;
        Ui.syncTheme();
        float s = pcScale();
        Ui ui = new Ui(Ui.Mode.DRAW, ctx, -9999, -9999);
        String txt = vacia ? "Pasos a seguir · sin parejas en tu equipo" : "Pasos a seguir";
        int tw = ui.width(txt) + (vacia ? 12 : 22), th = 14;
        int vw = ctx.getScaledWindowWidth(), vh = ctx.getScaledWindowHeight();
        // En la esquina de abajo a la derecha de donde va la ficha
        Datos dd = cache;
        int[] fr = rectPc(vw, vh, Math.round(W * s), Math.round((dd == null ? 60 : alto(dd)) * s));
        float x = Math.max(0, fr[0] + fr[2] - tw * s), y = Math.max(0, Math.min(vh - th * s, fr[1] + fr[3] - th * s));
        var m = ctx.getMatrices();
        m.push();
        m.translate(x, y, 400);
        m.scale(s, s, 1F);
        ui.panel(0, 0, tw, th);
        ui.text(6, 3, txt, Ui.TEXT_DIM);
        if (!vacia) ui.text(tw - 12, 3, "▲", Ui.THEME);
        m.pop();
        if (!vacia) tab = new float[]{x, y, tw * s, th * s};
    }

    /** Click en una pantalla: la X de la ficha la oculta (solo ahí: PC o fuera); la pestaña la abre. Devuelve false si se usó el click. */
    public static boolean click(double mx, double my) {
        float[] t = tab;
        if (t != null && mx >= t[0] && mx <= t[0] + t[2] && my >= t[1] && my <= t[1] + t[3]) {
            OrganizerPCClient.config().stepsHud = true;
            OrganizerPCClient.saveConfig();
            tab = null;
            Ui.click();
            return false;
        }
        float[] l = last;
        if (l == null) return true;
        float s = l[4];
        // X arriba a la derecha (en coordenadas de la ficha: W-14..W-3, 2..14)
        float x1 = l[0] + (W - 14) * s, x2 = l[0] + (W - 3) * s, y1 = l[1] + 2 * s, y2 = l[1] + 15 * s;
        if (mx < x1 || mx > x2 || my < y1 || my > y2) return true;
        var cfg = OrganizerPCClient.config();
        if (lastEnPc) cfg.stepsHud = false;
        else cfg.stepsHudOutside = false;
        OrganizerPCClient.saveConfig();
        last = null;
        Ui.click();
        return false;
    }
}
