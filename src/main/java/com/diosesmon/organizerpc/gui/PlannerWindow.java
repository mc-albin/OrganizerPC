package com.diosesmon.organizerpc.gui;

import com.diosesmon.organizerpc.OrganizerPCClient;
import com.diosesmon.organizerpc.cobblemon.CrianzaMod;
import com.diosesmon.organizerpc.core.StatKey;
import com.diosesmon.organizerpc.crianza.Breeder;
import com.diosesmon.organizerpc.crianza.CriaCfg;
import com.diosesmon.organizerpc.crianza.Crianzas;
import com.diosesmon.organizerpc.crianza.Especies;
import com.diosesmon.organizerpc.crianza.Motor;
import com.diosesmon.organizerpc.crianza.PlanCria;
import com.diosesmon.organizerpc.crianza.Stats;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Planificar crianza: ventana fija en el centro con los pasos de la página de la wiki
 * (Tu Pokémon, Tipo de crianza, Estadísticas, Tu hembra, Resultado) y las parejas de tu PC.
 * Poco texto: lo explicado va en los tooltips.
 */
final class PlannerWindow {
    /** El paso 1 (tipo de crianza) va dentro de Estadísticas: no sale en la lista. */
    static final String[] STEPS = {"Tu Pokémon", "Tipo de crianza", "Estadísticas", "Tu hembra", "Resultado"};
    private static final int ROW = 16;
    /** Pestaña del resultado: 0 Resumen, 1 Parejas, 2 Cadena. */
    static int tab;
    /** Sitios para el recorrido de novedades: pestañas de crianzas y «Solo su grupo huevo». */
    static int[] rTabs, rGrupo;
    /** Buscando Pokémon (paso 1) aunque ya haya uno elegido. */
    static boolean picking;
    /** «Quitar parejas» / «Quitar crianza» pulsado una vez: pide confirmar. */
    private static long armedDel, armedSlot;
    /** Crianza que pediste borrar con su X: sale «¿Borrar esta crianza?». */
    private static String borrar;
    /** Pestaña de crianza que se arrastra para cambiar su orden (su prioridad), y desde dónde. */
    private static String arrastra;
    private static int arrastraX;
    private static boolean arrastro;

    private PlannerWindow() {
    }

    static Crianzas cz() {
        return CrianzaMod.cz();
    }

    static void open() {
        PanelState.plannerOpen = true;
        PanelState.settingsOpen = false;
        CriaCfg c = cz().cfg();
        picking = c.spName.isBlank();
        CrianzaMod.refresh();
    }

    static void close(OrganizerPanel p) {
        PanelState.plannerOpen = false;
        p.unfocusFields();
        CrianzaMod.save();
    }

    static int[] rect(OrganizerPanel p) {
        int w = Math.min(p.vw - 8, 470), h = Math.min(p.vh - 8, 300);
        return new int[]{(p.vw - w) / 2, (p.vh - h) / 2, w, h};
    }

    static int statColor(int s) {
        return Icons.statColor(StatKey.values()[s]);
    }

    // ------------------------------------------------------------------ asistente

    /** Mensaje de la especie: bloq = no se puede criar; info = se puede, con un aviso. {tipo, título, texto…}. */
    static String[] spBlock(int id, String name) {
        if (id == 0) return null;
        String n = name == null || name.isBlank() ? "Este Pokémon" : name;
        if (id == 132) return new String[]{"bloq", "No se puede criar", "Ditto no se puede criar: no se puede", "fabricar un Ditto con IV como breeder."};
        if (id == 490) return new String[]{"bloq", "No se puede criar", "De los huevos de Manaphy solo sale Phione,", "que no sirve para una cadena 6x31."};
        if (id == 489) return new String[]{"bloq", "No se puede criar", "Phione solo nace de los huevos de Manaphy", "y no sirve para una cadena 6x31."};
        if (Especies.LEGENDARIO.contains(id)) return new String[]{"bloq", "No se puede criar", n + " es legendario o mítico,", "y esos no se pueden criar."};
        if (Especies.SIN_GENERO.contains(id)) {
            List<String> g = Especies.EGG_SG.get(id);
            if (g == null) return new String[]{"bloq", "No se puede criar", n + " no se puede criar:", "su grupo huevo es Desconocido."};
            return new String[]{"info", "Sin género", n + " no tiene género, pero en DiosesMon", "se cría con un macho de su grupo huevo: " + String.join(" o ", g) + ".",
                    "Ponlo siempre en la casilla de hembra."};
        }
        if (Especies.SOLO_MACHO.contains(id)) return new String[]{"bloq", "No se puede criar", n + " solo existe como macho y un macho", "nunca pone el huevo."};
        Especies.Twin t = Especies.TWIN_F.get(id);
        if (t != null) return new String[]{"info", "Solo hembras", t.f() + " solo existe como hembra y es la que cría.",
                "Sus huevos salen " + t.f() + " o " + t.m() + " a partes iguales.", "El macho puede ser cualquiera del grupo " + t.g() + "."};
        if (Especies.SOLO_HEMBRA.contains(id)) return Especies.BLOQUEAR_SOLO_HEMBRA
                ? new String[]{"bloq", "No se puede criar", n + " solo existe como hembra", "y en este servidor no se puede criar."}
                : new String[]{"info", "Solo hembras", n + " solo existe como hembra: toda tu línea sale hembra.",
                "El macho de cada cruce tiene que ser de otra especie de su grupo huevo."};
        return null;
    }

    static boolean blocked(CriaCfg c) {
        String[] b = spBlock(c.spId, c.spName);
        return c.spName.isBlank() || (b != null && b[0].equals("bloq"));
    }

    static boolean stepOK(CriaCfg c, int i) {
        return switch (i) {
            case 0 -> !blocked(c);
            case 2 -> c.picked().size() >= 2;
            case 3 -> c.spStat >= 0;
            default -> true;
        };
    }

    static boolean canGo(CriaCfg c, int i) {
        if (i == 0) return true;
        if (blocked(c) || i > c.reach) return false;
        for (int k = 0; k < i; k++) if (!stepOK(c, k)) return false;
        return true;
    }

    static void goStep(CriaCfg c, int i) {
        // El tipo de crianza ya va con las estadísticas: adelante salta a Estadísticas, atrás a Tu Pokémon
        if (i == 1) i = c.step >= 2 ? 0 : 2;
        c.step = Math.max(0, Math.min(STEPS.length - 1, i));
        c.reach = Math.max(c.reach, c.step);
        if (c.step == 4) CrianzaMod.refresh();
    }

    static String summary(CriaCfg c, int i) {
        return switch (i) {
            case 0 -> c.spName.isBlank() ? "Sin elegir" : c.sn() + (c.spId != 0 ? " #" + c.spId : "");
            case 1 -> (c.rare ? "Espacio Raro" : "Normal") + " · " + c.n + " IV";
            case 2 -> {
                List<String> l = new ArrayList<>();
                for (int s : c.picked()) l.add(c.val[s] + " " + Stats.ABR[s]);
                yield l.isEmpty() ? "Sin elegir" : (c.rare ? "Raro · " : "") + String.join(" · ", l);
            }
            case 3 -> {
                if (c.spStat < 0) yield "Elige el IV de tu hembra";
                List<String> l = new ArrayList<>();
                for (int s : c.spSet()) l.add(Stats.ABR[s]);
                yield (c.spSet().size() > 1 ? c.spSet().size() + "x " : "") + String.join("+", l);
            }
            default -> {
                PlanCria p = cz().planAqui();
                if (p == null) yield "Sin parejas";
                int h = 0, t = 0;
                for (PlanCria.Nodo n : cz().crucesPlan(p)) {
                    t++;
                    if (p.hecho.contains(n.id)) h++;
                }
                yield p.fin != null ? "Terminada" : h + " de " + t + " pasos";
            }
        };
    }

    /** Estadísticas que convienen según las stats base (statsSugeridas de la página). */
    static List<Integer> statsSugeridas(int dex, int n) {
        List<Integer> all = List.of(0, 1, 2, 3, 4, 5);
        int[] b = Especies.stats(dex);
        if (n >= 6) return all;
        if (b == null) return all.subList(0, n);
        int atq = b[1] >= b[3] ? Stats.ATQ : Stats.ATQE, def = b[2] >= b[4] ? Stats.DEF : Stats.DEFE;
        List<Integer> orden = List.of(Stats.PS, atq, Stats.VEL, def, def == Stats.DEF ? Stats.DEFE : Stats.DEF);
        return orden.subList(0, n);
    }

    // ------------------------------------------------------------------ dibujo

    static void layout(OrganizerPanel p, Ui ui) {
        if (borrar != null && cz().cfg(borrar) == null) borrar = null;
        if (borrar == null) {
            layoutBody(p, ui);
            return;
        }
        // Con la pregunta abierta, solo ella responde a los clics
        if (!ui.drawing()) {
            confirmarBorrar(p, ui);
            ui.consume();
            layoutBody(p, ui);
            return;
        }
        layoutBody(p, ui);
        confirmarBorrar(p, ui);
    }

    private static void confirmarBorrar(OrganizerPanel p, Ui ui) {
        Crianzas z = cz();
        CriaCfg c = z.cfg(borrar);
        if (c == null) return;
        int[] r = rect(p);
        int w = 190, h = 62, x = r[0] + (r[2] - w) / 2, y = r[1] + (r[3] - h) / 2;
        if (ui.drawing()) ui.rect(r[0], r[1], r[2], r[3], 0x88000000);
        ui.panel(x, y, w, h);
        String n = c.spName.isBlank() ? "Nueva" : c.sn();
        ui.fit(x + 8, y + 7, w - 16, "¿Borrar la crianza de " + n + "?", Ui.TEXT, false);
        ui.smallFit(x + 8, y + 20, w - 16, "Se van sus parejas, marcas y avance. Tus Pokémon no se tocan.", Ui.TEXT_DIM);
        int bw = (w - 20) / 2, by = y + h - ROW - 7;
        if (ui.button(x + 8, by, bw, ROW, "Cancelar", Ui.Style.NORMAL)) borrar = null;
        if (ui.button(x + w - 8 - bw, by, bw, ROW, "Borrar", Ui.Style.DANGER)) {
            borrar = null;
            z.terminar(c);
            picking = z.cfg().spName.isBlank();
            CrianzaMod.save();
            CrianzaMod.refresh();
        }
    }

    private static void layoutBody(OrganizerPanel p, Ui ui) {
        Crianzas z = cz();
        CriaCfg c = z.cfg();
        c.normalize();
        // Guardados de antes: el paso 1 (tipo de crianza) ahora es parte de Estadísticas
        if (c.step == 1) {
            c.step = 2;
            c.reach = Math.max(c.reach, 2);
        }
        if (ui.drawing()) {
            z.hembraAuto();
            if (z.sincronizarPlan()) CrianzaMod.save();
            if (z.recogerEleccion()) CrianzaMod.save();
        }
        ui.rect(0, 0, p.vw, p.vh, 0x99000000);
        int[] r = rect(p);
        int x = r[0], y = r[1], W = r[2], H = r[3];
        ui.panel(x, y, W, H);
        ui.icon(Icons.PAIR, x + 7, y + 6, 12);
        ui.text(x + 22, y + 8, "Planificar crianza", Ui.TEXT);
        if (ui.button(x + W - 18, y + 4, 13, 13, "", Ui.Style.GHOST)) {
            close(p);
            return;
        }
        ui.cross(x + W - 15, y + 7, 7, Ui.TEXT_DIM);
        tip(ui, x + W - 18, y + 4, 13, 13, "Cerrar", "También con la tecla §fEsc§7.");
        if (ui.button(x + W - 34, y + 4, 14, 13, "", Icons.SETTINGS, Ui.Style.GHOST)) {
            PanelState.settingsOpen = true;
            PanelState.breedOnly = true;
            return;
        }
        tip(ui, x + W - 34, y + 4, 14, 13, "Ajustes de crianza", "Qué Pokémon puede usar el planificador:", "§fDitto§7, §fmuy raros§7, marcas §fNo usar§7 y el .txt.");
        slotChips(p, ui, x + 125, y + 4, W - 125 - 40);
        ui.rect(x + 5, y + 20, W - 10, 1, 0x26FFFFFF);

        // Pasos a la izquierda
        int lx = x + 6, ly = y + 25, lw = 104;
        for (int i = 0; i < STEPS.length; i++) {
            if (i == 1) continue;
            int num = i == 0 ? 0 : i - 1, ry = ly + num * 30;
            boolean on = c.step == i, go = canGo(c, i), ok = i < 4 && stepOK(c, i) && i < c.reach;
            if (on) ui.box(lx, ry, lw, 27, Ui.SEL_BG, Ui.SEL_BORDER);
            else if (go && ui.hover(lx, ry, lw, 27)) ui.box(lx, ry, lw, 27, Ui.BTN_HOVER, Ui.BORDER_HOVER);
            ui.round(lx + 3, ry + 4, 12, 12, ok ? Ui.GREEN : on ? Ui.THEME : Ui.LINE);
            ui.textCenter(lx + 9 + 1, ry + 6, ok ? "✓" : String.valueOf(num + 1), ok || on ? Ui.TEXT_ON : Ui.TEXT_DIM);
            ui.fit(lx + 19, ry + 3, lw - 22, STEPS[i], go ? Ui.TEXT : Ui.TEXT_DIM, false);
            ui.smallFit(lx + 19, ry + 15, lw - 22, summary(c, i), Ui.TEXT_DIM);
            if (go && !on && ui.area(lx, ry, lw, 27)) {
                if (i == 0) picking = c.spName.isBlank();
                goStep(c, i);
            }
        }
        ui.rect(x + lw + 9, y + 24, 1, H - 30, 0x26FFFFFF);

        int cx = x + lw + 15, cy = y + 26, cw = W - lw - 21, ch = H - 32;
        if (c.step == 4 && !canGo(c, 4)) c.step = 0;
        switch (c.step) {
            case 0 -> stepPokemon(p, ui, c, cx, cy, cw, ch);
            case 1, 2 -> stepStats(ui, c, cx, cy, cw, ch);
            case 3 -> stepHembra(ui, c, cx, cy, cw, ch);
            default -> stepResultado(p, ui, c, cx, cy, cw, ch);
        }
    }

    /** Crianzas guardadas (hasta 8) y + para una nueva. Se arrastran para cambiar su orden: la de la izquierda va primero. */
    private static void slotChips(OrganizerPanel p, Ui ui, int x, int y, int w) {
        Crianzas z = cz();
        z.cfg();
        int bx = x;
        rTabs = new int[]{x, y, Math.min(w, z.slots.size() * 81), 13};
        List<int[]> sitios = new ArrayList<>();
        if (arrastra != null && ui.drawing()) {
            long win = net.minecraft.client.MinecraftClient.getInstance().getWindow().getHandle();
            boolean down = org.lwjgl.glfw.GLFW.glfwGetMouseButton(win, org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
            if (Math.abs(ui.mx() - arrastraX) > 4) arrastro = true;
            if (!down) {
                if (arrastro) soltar(z, x, ui.mx(), ui);
                arrastra = null;
                arrastro = false;
            }
        }
        for (int i = 0; i < z.slots.size(); i++) {
            CriaCfg s = z.slots.get(i);
            String n = s.spName.isBlank() ? "Nueva" : s.sn();
            int cw = Math.min(79, ui.width(n) + 25);
            if (bx + cw > x + w - 18) break;
            int col = parse(z.colorDe(s));
            boolean on = s.id.equals(z.slot);
            sitios.add(new int[]{bx, cw});
            boolean lleva = arrastro && s.id.equals(arrastra);
            ui.box(bx, y, cw, 13, lleva ? Ui.alpha(col, 0x40) : on ? Ui.mix(Ui.BTN, col, 0.35F) : ui.hover(bx, y, cw, 13) ? Ui.BTN_HOVER : Ui.BTN, on ? col : Ui.BORDER);
            ui.round(bx + 3, y + 4, 5, 5, col);
            ui.smallFit(bx + 10, y + 3, cw - 21, n, on ? Ui.TEXT_ON : Ui.TEXT_DIM);
            // X: borrar esta crianza (pregunta antes)
            int xx = bx + cw - 10;
            boolean xh = ui.hover(xx, y + 1, 9, 11);
            if (xh && ui.drawing()) ui.rect(xx, y + 1, 9, 11, 0x40FF5C5C);
            ui.cross(xx + 2, y + 3, 5, xh ? Ui.BAD : Ui.TEXT_DIM);
            if (ui.area(xx, y + 1, 9, 11)) borrar = s.id;
            PlanCria pl = z.planes.get(s.id);
            if (!arrastro) tip(ui, bx, y, cw, 13, n, pl == null ? "Sin parejas de tu PC." : pl.fin != null ? "§aTerminada." : "Con parejas de tu PC.",
                    "", "Las de más a la izquierda tienen prioridad", "al repartir tus breeders.", "", "§fArrastra§7 para cambiar el orden.");
            // Empezar a arrastrar (sin soltar el botón)
            if (!ui.drawing() && arrastra == null && ui.hover(bx, y, cw - 11, 13)) {
                arrastra = s.id;
                arrastraX = ui.mx();
                arrastro = false;
            }
            tip(ui, xx, y + 1, 9, 11, "Borrar crianza", "Te pregunta antes.");
            if (!on && ui.area(bx, y, cw, 13)) {
                z.slot = s.id;
                picking = s.spName.isBlank();
                CrianzaMod.save();
                CrianzaMod.refresh();
            }
            bx += cw + 2;
        }
        // Dónde caería la que arrastras
        if (arrastro && ui.drawing() && !sitios.isEmpty()) {
            int k = destino(sitios, ui.mx());
            int lx = k < sitios.size() ? sitios.get(k)[0] - 2 : sitios.get(sitios.size() - 1)[0] + sitios.get(sitios.size() - 1)[1];
            ui.rect(lx, y - 1, 2, 15, Ui.THEME);
        }
        if (z.slots.size() < Crianzas.MAX_SLOTS && bx + 14 <= x + w) {
            if (ui.button(bx, y, 14, 13, "+", Ui.Style.NORMAL)) {
                CriaCfg n = new CriaCfg();
                n.id = CrianzaMod.newSlotId();
                z.slots.add(n);
                z.slot = n.id;
                picking = true;
                CrianzaMod.save();
            }
            tip(ui, bx, y, 14, 13, "Nueva crianza", "Puedes tener hasta §f" + Crianzas.MAX_SLOTS + "§7 a la vez.");
        }
    }

    /** Hueco entre pestañas más cercano al ratón (0 = antes de la primera). */
    private static int destino(List<int[]> sitios, int mx) {
        for (int i = 0; i < sitios.size(); i++) if (mx < sitios.get(i)[0] + sitios.get(i)[1] / 2) return i;
        return sitios.size();
    }

    /** Suelta la pestaña: cambia el orden de las crianzas y vuelve a repartir tus breeders por prioridad. */
    private static void soltar(Crianzas z, int x, int mx, Ui ui) {
        int from = -1;
        for (int i = 0; i < z.slots.size(); i++) if (z.slots.get(i).id.equals(arrastra)) from = i;
        if (from < 0) return;
        // Las mismas medidas que al dibujar
        List<int[]> sitios = new ArrayList<>();
        int bx = x;
        for (CriaCfg s : z.slots) {
            int cw = Math.min(79, ui.width(s.spName.isBlank() ? "Nueva" : s.sn()) + 25);
            sitios.add(new int[]{bx, cw});
            bx += cw + 2;
        }
        int to = destino(sitios, mx);
        if (to > from) to--;
        if (to == from) return;
        CriaCfg c = z.slots.remove(from);
        z.slots.add(to, c);
        z.repartirPorPrioridad();
        Ui.click();
        CrianzaMod.save();
        CrianzaMod.refresh();
    }

    static int parse(String hex) {
        try {
            return 0xFF000000 | Integer.parseInt(hex.substring(1), 16);
        } catch (Exception e) {
            return Ui.THEME;
        }
    }

    private static int nav(Ui ui, CriaCfg c, int x, int y, int w, boolean next) {
        int by = y;
        if (c.step > 0 && ui.button(x, by, 60, ROW, "Atrás", Ui.Style.NORMAL)) goStep(c, c.step - 1);
        if (next) {
            boolean ok = stepOK(c, c.step) && canGo(c, c.step + 1) || (stepOK(c, c.step) && c.step + 1 <= c.reach + 1 && !blocked(c));
            if (ui.button(x + w - 80, by, 80, ROW, c.step == 3 ? "Ver resultado" : "Siguiente", ok ? Ui.Style.PRIMARY : Ui.Style.GHOST) && ok) {
                c.reach = Math.max(c.reach, c.step + 1);
                goStep(c, c.step + 1);
            }
        }
        return by;
    }

    // ------------------------------------------------------------------ 1. Tu Pokémon

    private record Hit(int id, String n, CriaCfg.From from) {
    }

    private static List<Hit> buscar(String q0) {
        String q = Especies.norm(q0.trim());
        List<Hit> out = new ArrayList<>();
        if (q.isEmpty()) return out;
        String qid = q.replaceFirst("^0+", "");
        java.util.Set<String> seen = new java.util.HashSet<>();
        java.util.function.BiConsumer<Hit, String> add = (h, key) -> {
            if (out.size() < 12 && seen.add(key)) out.add(h);
        };
        for (Especies.Sp s : Especies.all()) {
            if (!(Especies.norm(s.n()).contains(q) || String.valueOf(s.i()).equals(qid))) continue;
            if (Especies.BABY.containsKey(s.i())) {
                for (Especies.BabyEvo e : Especies.BABY.get(s.i())) {
                    CriaCfg.From f = new CriaCfg.From();
                    f.n = s.n();
                    f.how = e.how();
                    add.accept(new Hit(e.id(), Especies.name(e.id()), f), String.valueOf(e.id()));
                }
                continue;
            }
            int[] eo = Especies.evoOf(s.i());
            int bid = eo != null ? eo[0] : s.i();
            if (Especies.TWIN.containsKey(bid)) {
                int tid = Especies.TWIN.get(bid);
                CriaCfg.From f = new CriaCfg.From();
                f.t = "evo";
                f.id = s.i();
                f.n = s.n();
                f.how = eo != null ? Especies.evoPath(eo) : "";
                f.tw = true;
                add.accept(new Hit(tid, Especies.name(tid), f), "e" + s.i());
            } else if (eo != null) {
                CriaCfg.From f = new CriaCfg.From();
                f.t = "evo";
                f.id = s.i();
                f.n = s.n();
                f.how = Especies.evoPath(eo);
                Character g = Especies.EVOG.get(s.i());
                f.g = g == null ? "" : String.valueOf(g);
                add.accept(new Hit(eo[0], Especies.name(eo[0]), f), "e" + s.i());
            } else add.accept(new Hit(s.i(), s.n(), null), String.valueOf(s.i()));
        }
        return out;
    }

    private static void stepPokemon(OrganizerPanel p, Ui ui, CriaCfg c, int x, int y, int w, int h) {
        Crianzas z = cz();
        if (c.spName.isBlank()) picking = true;
        if (!picking) {
            ui.box(x, y, w, 30, Ui.SECTION, Ui.BORDER);
            Sprites.pokemon(ui, c.spFrom != null && "evo".equals(c.spFrom.t) ? c.spFrom.id : c.spId, x + 3, y + 3, 24);
            x += 26;
            w -= 26;
            ui.text(x + 7, y + 5, c.sn(), Ui.TEXT);
            String sub = c.spFrom != null && "evo".equals(c.spFrom.t) ? "Para tener " + c.spFrom.n + " · #" + c.spId : "#" + c.spId;
            ui.small(x + 7, y + 18, sub, Ui.TEXT_DIM);
            if (ui.button(x + w - 64, y + 7, 58, ROW, "Cambiar", Ui.Style.NORMAL)) {
                picking = true;
                p.pkField.setText("");
                p.focusField(p.pkField);
            }
            x -= 26;
            w += 26;
            int ty = y + 36;
            List<String> notes = notas(c);
            for (String n : notes) ty += ui.wrapped(x + 2, ty, w - 4, n, Ui.TEXT_DIM) + 3;
            String[] b = spBlock(c.spId, c.spName);
            if (b != null) {
                int col = b[0].equals("bloq") ? Ui.BAD : Ui.GOLD;
                ui.text(x + 2, ty, b[1], col);
                ty += 11;
                for (int k = 2; k < b.length; k++) ty += ui.wrapped(x + 2, ty, w - 4, b[k], Ui.TEXT_DIM);
                ty += 4;
            }
            List<String> eg = Especies.huevosDe(c.spId);
            if (!eg.isEmpty()) {
                ui.text(x + 2, ty, "Grupo huevo: " + String.join(" y ", eg), Ui.TEXT);
                tip(ui, x + 2, ty - 2, w - 4, 11, "Grupo huevo", "Para los machos sirve cualquier Pokémon", eg.size() > 1 ? "de estos grupos." : "de este grupo.");
                ty += 13;
            }
            // Quitar esta crianza (pide confirmar)
            int by = y + h - ROW;
            boolean armed = System.currentTimeMillis() - armedSlot < 3000;
            if (z.slots.size() > 1 || !c.spName.isBlank()) {
                if (ui.button(x, by, 110, ROW, armed ? "Sí, terminarla" : "Terminar crianza", armed ? Ui.Style.DANGER : Ui.Style.NORMAL)) {
                    if (!armed) armedSlot = System.currentTimeMillis();
                    else {
                        armedSlot = 0;
                        z.terminar(c);
                        picking = z.cfg().spName.isBlank();
                        CrianzaMod.save();
                        return;
                    }
                }
                tip(ui, x, by, 110, ROW, "Terminar crianza", "Quita esta crianza de la lista:", "sus parejas, sus marcas y su avance.", "§aTus Pokémon no se tocan.");
            }
            nav(ui, c, x, by, w, true);
            return;
        }
        // Buscador
        ui.text(x, y + 1, "¿Qué Pokémon quieres criar?", Ui.TEXT);
        int fy = y + 13;
        ui.box(x, fy, w, 16, Ui.FIELD, p.pkField.isFocused() ? Ui.THEME : Ui.BORDER);
        p.pkField.setX((int) (x + 5));
        p.pkField.setY(fy + 4);
        p.pkField.setWidth(w - 10);
        if (p.pkField.getText().isEmpty() && !p.pkField.isFocused()) ui.text(x + 5, fy + 4, "Nombre o número de Pokédex", Ui.TEXT_DIM);
        p.pkShown = true;
        if (!ui.drawing() && ui.hover(x, fy, w, 16)) {
            p.focusField(p.pkField);
            ui.consume();
        }
        List<Hit> hits = buscar(p.pkField.getText());
        int gy = fy + 21, cols = 2, bw = (w - 3) / cols;
        if (p.pkField.getText().isBlank()) ui.wrapped(x, gy, w, "Escribe el nombre o el número del Pokédex.", Ui.TEXT_DIM);
        else if (hits.isEmpty()) ui.text(x, gy, "No encontré ese Pokémon.", Ui.GOLD);
        for (int i = 0; i < hits.size(); i++) {
            Hit ht = hits.get(i);
            int bx = x + (i % cols) * (bw + 3), by = gy + (i / cols) * 24;
            if (by + 22 > y + h - ROW - 4) break;
            String[] bl = spBlock(ht.id(), ht.n());
            boolean evo = ht.from() != null && "evo".equals(ht.from().t);
            String title = evo ? ht.from().n : ht.n();
            String sub = evo ? "se cría como " + ht.n() : ht.from() != null ? "evolución de " + ht.from().n : "#" + Especies.pokedex(ht.id());
            String sx = Especies.sexos(ht.id());
            if (!sx.isEmpty()) sub += " · " + sx;
            boolean hov = ui.hover(bx, by, bw, 22);
            ui.box(bx, by, bw, 22, hov ? Ui.BTN_HOVER : Ui.BTN, hov ? Ui.BORDER_HOVER : Ui.BORDER);
            Sprites.pokemon(ui, evo ? ht.from().id : ht.id(), bx + 2, by + 1, 20);
            ui.fit(bx + 25, by + 3, bw - 29, title, bl != null && bl[0].equals("bloq") ? Ui.TEXT_DIM : Ui.TEXT, false);
            ui.smallFit(bx + 25, by + 13, bw - 29, bl != null ? sub + " · " + (bl[0].equals("bloq") ? "No se puede criar" : bl[1]) : sub,
                    bl != null && bl[0].equals("bloq") ? Ui.BAD : Ui.TEXT_DIM);
            if (ui.area(bx, by, bw, 22)) {
                c.spId = ht.id();
                c.spName = ht.n();
                c.spFrom = ht.from();
                c.spStat = -1;
                c.spMas.clear();
                c.hembraFija = null;
                picking = false;
                p.unfocusFields();
                if (!blocked(c)) {
                    if (c.picked().isEmpty() && !c.rare) {
                        c.n = Math.max(2, Math.min(6, c.n));
                        for (int s : statsSugeridas(c.spId, c.n)) c.val[s] = 31;
                    }
                    c.reach = Math.max(c.reach, 2);
                    goStep(c, 2);
                }
                CrianzaMod.save();
            }
        }
        if (!c.spName.isBlank() && ui.button(x, y + h - ROW, 70, ROW, "Volver", Ui.Style.NORMAL)) {
            picking = false;
            p.unfocusFields();
        }
    }

    /** Lo que conviene saber de tu Pokémon: bebé, evolucionado, par Nidoran (pkNoteHTML de la página). */
    static List<String> notas(CriaCfg c) {
        List<String> out = new ArrayList<>();
        CriaCfg.From f = c.spFrom;
        if (f == null) return out;
        if (f.tw && Especies.TWIN_F.containsKey(c.spId)) {
            Especies.Twin t = Especies.TWIN_F.get(c.spId);
            out.add(f.n + " solo existe como macho y no pone huevos: tu cadena usa a " + c.spName + ". En el último cruce la cría tiene que salir "
                    + t.m() + "; si sale " + t.f() + ", repites ese cruce.");
            if (!f.how.isBlank()) out.add("Cómo evoluciona: " + f.how + ".");
        } else if ("evo".equals(f.t)) {
            out.add("Los huevos nacen como la forma base: tu cadena usa a " + c.spName + " y al final la evolucionas a " + f.n + ".");
            if (!f.how.isBlank()) out.add("Cómo evoluciona: " + f.how + ".");
            if (!f.g.isBlank()) out.add("Para que evolucione a " + f.n + " la cría final tiene que ser " + ("M".equals(f.g) ? "macho" : "hembra") + ".");
        } else {
            out.add(f.n + " es un bebé y no se puede criar: tu cadena usa a " + c.spName + ", su evolución.");
            if (!f.how.isBlank()) out.add("Cómo evoluciona: " + f.how + ".");
        }
        return out;
    }

    // ------------------------------------------------------------------ 2. Tipo de crianza y estadísticas

    /** Atajos: nombre, explicación y qué estadísticas pone en 31. */
    private static final String[][] ATAJOS = {{"f", "Atacante físico", "Todo en 31 menos el Ataque Especial, que no usa."},
            {"s", "Atacante especial", "Todo en 31 menos el Ataque, que no usa."}, {"a", "Perfecto", "Las seis estadísticas en 31."}};

    /** Tipo de crianza arriba (Normal o Espacio Raro) y las seis estadísticas: el número de IV sale de las que marcas. */
    private static void stepStats(Ui ui, CriaCfg c, int x, int y, int w, int h) {
        List<Integer> pk = c.picked();
        if (pk.size() >= 2) c.n = pk.size();
        int hw = (w - 4) / 2, ry = y;
        if (ui.button(x, ry, hw, ROW, "Normal", c.rare ? Ui.Style.NORMAL : Ui.Style.SELECTED)) c.rare = false;
        tip(ui, x, ry, hw, ROW, "Normal", "En cada estadística eliges §a31§7, perfecto,", "o §c0§7, el mínimo. El 0 se cría igual que el 31.");
        if (ui.button(x + hw + 4, ry, w - hw - 4, ROW, "Espacio Raro", c.rare ? Ui.Style.SELECTED : Ui.Style.NORMAL)) {
            c.rare = true;
            c.val[Stats.VEL] = 0;
            if (c.atkUsed >= 0) c.val[c.atkUsed == Stats.ATQ ? Stats.ATQE : Stats.ATQ] = 0;
        }
        tip(ui, x + hw + 4, ry, w - hw - 4, ROW, "Espacio Raro", sc(Stats.VEL) + "Velocidad§7 y el ataque que no usas van en §c0§7.", "", "Los Pokémon de los mundos de exploración", "suelen salir con IV muy bajos: uno con 0",
                "en Velocidad sirve directo como breeder.");
        ry += ROW + 4;
        if (c.rare) {
            ui.small(x, ry + 5, "Ataque que usas", Ui.TEXT_DIM);
            int bx = x + 80, bw2 = (w - 84) / 2;
            for (int k = 0; k < 2; k++) {
                int a = k == 0 ? Stats.ATQ : Stats.ATQE;
                if (ui.button(bx + k * (bw2 + 4), ry, bw2, ROW, k == 0 ? "Físico" : "Especial", c.atkUsed == a ? Ui.Style.SELECTED : Ui.Style.NORMAL)) {
                    if (c.atkUsed >= 0) {
                        int un = c.atkUsed == Stats.ATQ ? Stats.ATQE : Stats.ATQ;
                        c.val[un] = null;
                        if (c.val[c.atkUsed] != null && c.val[c.atkUsed] == 31) c.val[c.atkUsed] = null;
                    }
                    int un = a == Stats.ATQ ? Stats.ATQE : Stats.ATQ;
                    c.val[Stats.VEL] = 0;
                    c.val[un] = 0;
                    c.val[a] = 31;
                    c.val[Stats.PS] = 31;
                    c.val[Stats.DEF] = 31;
                    c.val[Stats.DEFE] = 31;
                    c.atkUsed = a;
                }
            }
            ry += ROW + 4;
        }
        pk = c.picked();
        ui.smallFit(x, ry + 1, w - 60, "Libre si no importa, 31 perfecta, 0 al mínimo.", Ui.TEXT_DIM);
        ui.textRight(x + w, ry, pk.size() < 2 ? "Elige al menos 2" : pk.size() + " IV", pk.size() >= 2 ? Ui.GREEN : Ui.GOLD);
        ry += 11;
        for (int s = 0; s < 6; s++) {
            Integer v = c.val[s];
            int col = statColor(s);
            ui.box(x, ry, w, 16, v != null ? Ui.mix(Ui.SECTION, col, 0.16F) : Ui.SECTION, v != null ? col : Ui.BORDER);
            ui.rect(x + 1, ry + 1, 3, 14, col);
            ui.text(x + 9, ry + 4, Stats.NAME[s], v != null ? Ui.TEXT : Ui.TEXT_DIM);
            int bw = 34, bx = x + w - 3 * (bw + 2) - 1;
            boolean solo0 = c.rare && (s == Stats.VEL || (c.atkUsed >= 0 && s == (c.atkUsed == Stats.ATQ ? Stats.ATQE : Stats.ATQ)));
            String[] lab = {"Libre", "31", "0"};
            Integer[] vs = {null, 31, 0};
            for (int k = 0; k < 3; k++) {
                boolean dis = k == 1 && solo0;
                boolean on = (v == null && vs[k] == null) || (v != null && v.equals(vs[k]));
                if (ui.button(bx + k * (bw + 2), ry + 1, bw, 14, lab[k], on ? Ui.Style.SELECTED : dis ? Ui.Style.GHOST : Ui.Style.NORMAL) && !dis) c.val[s] = vs[k];
                if (dis) tip(ui, bx + k * (bw + 2), ry + 1, bw, 14, "En Espacio Raro va en 0", "Velocidad y el ataque que no usas van en 0.");
            }
            ry += 17;
        }
        if (!c.rare) {
            ry += 3;
            ui.small(x, ry, "Atajos: ponen todo de una vez", Ui.TEXT_DIM);
            ry += 9;
            int bw = (w - 8) / 3, bh = Math.min(30, y + h - ROW - 4 - ry);
            for (int k = 0; k < 3 && bh >= 14; k++) {
                int[] qs = Especies.QUICK.get(ATAJOS[k][0].charAt(0));
                if (qs == null) continue;
                int bx = x + k * (bw + 4);
                boolean hov = ui.hover(bx, ry, bw, bh);
                ui.box(bx, ry, bw, bh, hov ? Ui.BTN_HOVER : Ui.BTN, hov ? Ui.BORDER_HOVER : Ui.BORDER);
                ui.fit(bx + 5, ry + 4, bw - 10, ATAJOS[k][1] + " · " + qs.length + " IV", Ui.TEXT, false);
                if (bh >= 28) {
                    int dx = bx + 5;
                    for (int s = 0; s < 6; s++) {
                        boolean on = false;
                        for (int q : qs) if (q == s) on = true;
                        ui.round(dx, ry + 17, 9, 9, on ? statColor(s) : Ui.alpha(statColor(s), 0x40));
                        dx += 11;
                    }
                }
                List<String> t = new ArrayList<>();
                t.add("§e" + ATAJOS[k][1]);
                t.add("§7" + ATAJOS[k][2]);
                t.add("");
                for (int q : qs) t.add(sc(q) + "31 " + Stats.NAME[q]);
                ui.tooltipLines(bx, ry, bw, bh, t);
                if (ui.area(bx, ry, bw, bh)) {
                    c.val = new Integer[6];
                    for (int s : qs) c.val[s] = 31;
                    c.n = qs.length;
                    c.atkUsed = -1;
                }
            }
        }
        nav(ui, c, x, y + h - ROW, w, true);
    }

    // ------------------------------------------------------------------ 4. Tu hembra

    private static void stepHembra(Ui ui, CriaCfg c, int x, int y, int w, int h) {
        Crianzas z = cz();
        List<Integer> ps = c.picked();
        boolean rdy = ps.size() == c.n && c.n > 1;
        ui.text(x, y + 1, "Tu hembra de " + c.sn(), Ui.TEXT);
        tip(ui, x, y - 1, w, 11, "Tu hembra", "Los IV que ya trae tu hembra de la línea.", "Esa parte de la cadena ya no se cría.", "",
                "Con tu PC, la elige la mejor ruta: puedes", "cambiarla abajo o marcar los IV a mano.");
        int ry = y + 14;
        if (!rdy) {
            ui.text(x, ry, "Elige primero tus IV.", Ui.GOLD);
            nav(ui, c, x, y + h - ROW, w, false);
            return;
        }
        List<Integer> sel = c.spSet();
        int lim = Math.max(1, c.n - 1), bw = Math.min(56, (w - 4 * 5) / 6), bx = x;
        for (int s = 0; s < 6; s++) {
            if (!ps.contains(s)) continue;
            boolean on = sel.contains(s), dis = !on && sel.size() >= lim;
            if (ui.chip(bx, ry, bw, ROW, c.val[s] + " " + Stats.ABR[s], on, statColor(s)) && !dis) {
                List<Integer> nsel = new ArrayList<>(sel);
                if (on) nsel.remove(Integer.valueOf(s));
                else nsel.add(s);
                nsel.sort((a, b) -> c.ord.indexOf(a) - c.ord.indexOf(b));
                c.spStat = nsel.isEmpty() ? -1 : nsel.get(nsel.size() - 1);
                c.spMas = nsel.isEmpty() ? new ArrayList<>() : new ArrayList<>(nsel.subList(0, nsel.size() - 1));
                if (c.spId != 0) c.hembraFija = "*";
            }
            if (dis) tip(ui, bx, ry, bw, ROW, "No puede traerlos todos", "Con todos los IV ya sería tu objetivo.");
            bx += bw + 4;
        }
        ry += 22;
        if (!z.pcActivo()) {
            ry += ui.wrapped(x, ry, w, "Abre la PC una vez para que el mod vea tus Pokémon.", Ui.GOLD) + 4;
        } else if (z.planPCActivo()) {
            Crianzas.PlanRes pr = z.planPC();
            Crianzas.Hembra hb = pr.hembra();
            if (hb != null) {
                String txt = ivs(c, hb.set());
                if (hb.b() != null && hb.guia()) {
                    Breeder gb = hb.b();
                    int st = hb.set().isEmpty() ? -1 : hb.set().get(0);
                    String t;
                    if (gb.g() != 'M') t = "Tu hembra sale de tu " + gb.n() + " sin IV, " + gb.lugar() + ", con un macho de campo con " + txt + ".";
                    else if (st >= 0 && gb.iv()[st] == c.val[st]) t = "Tu hembra sale de tu " + gb.n() + " macho, " + gb.lugar() + ", con un Ditto sin 31.";
                    else t = "Tu hembra sale de tu " + gb.n() + " macho, " + gb.lugar() + ": primero con un Ditto sin 31 y su cría con un macho de campo con " + txt + ".";
                    ry += ui.wrapped(x, ry, w, t, Ui.TEXT) + 4;
                    tip(ui, x, ry - 14, w, 12, "Guía de tu hembra", "No tienes tu hembra con ese IV:", "se cría de tus Pokémon de la línea que no traen nada.",
                            "El Ditto puede ser cualquiera sin ningún 31.");
                } else if (hb.b() != null) {
                    ry += ui.wrapped(x, ry, w, "Elegida de tu PC: " + hb.b().n() + ", " + hb.b().lugar() + ", con " + txt + ".", Ui.TEXT) + 4;
                } else {
                    ry += ui.wrapped(x, ry, w, "No tienes ninguna hembra de su familia con " + txt + ": consíguela.", Ui.GOLD) + 4;
                }
            }
        } else if (z.planFijo() != null) {
            ry += ui.wrapped(x, ry, w, "Ya elegiste parejas: tu hembra es la de la cadena.", Ui.TEXT_DIM) + 4;
        }
        // Elegir cuál de tus hembras usar
        List<Crianzas.Hembra> l = z.hembrasPC();
        String f = z.hembraFija();
        boolean man = z.hembraManual();
        if (z.planFijo() == null && (l.size() >= 2 || f != null || man)) {
            ui.small(x, ry, "Elige tu hembra", Ui.TEXT_DIM);
            ry += 10;
            int k = 0;
            for (Crianzas.Hembra hm : l) {
                if (ry + ROW > y + h - ROW - 22 || k >= 6) break;
                String t = hm.b().n() + " · " + hm.b().lugar() + " · " + (hm.set().isEmpty() ? "sin IV" : abr(hm.set()));
                if (ui.button(x, ry, w, 14, t, hm.b().id().equals(f) ? Ui.Style.SELECTED : Ui.Style.NORMAL)) {
                    c.hembraFija = hm.b().id();
                    if (!hm.set().isEmpty()) {
                        List<Integer> s2 = new ArrayList<>(hm.set());
                        s2.sort((a, b) -> c.ord.indexOf(a) - c.ord.indexOf(b));
                        c.spStat = s2.get(s2.size() - 1);
                        c.spMas = new ArrayList<>(s2.subList(0, s2.size() - 1));
                    }
                }
                ry += 15;
                k++;
            }
            int hw = (w - 4) / 2;
            if (man) {
                ui.button(x, ry, hw, 14, "IV a mano", Ui.Style.SELECTED);
                tip(ui, x, ry, hw, 14, "IV a mano", "Usas los IV que marcaste arriba,", "aunque no tengas esa hembra en tu PC.");
            }
            if (ui.button(x + (man ? hw + 4 : 0), ry, man ? w - hw - 4 : w, 14, "Automática", f == null && !man ? Ui.Style.SELECTED : Ui.Style.NORMAL)) {
                c.hembraFija = null;
            }
            tip(ui, x + (man ? hw + 4 : 0), ry, man ? w - hw - 4 : w, 14, "Automática", "La elige la mejor ruta con tu PC.");
        }
        nav(ui, c, x, y + h - ROW, w, true);
    }

    static String ivs(CriaCfg c, List<Integer> set) {
        List<String> l = new ArrayList<>();
        for (int s : set) l.add(c.val[s] + " " + Stats.ABR[s]);
        return String.join(" + ", l);
    }

    static String abr(List<Integer> set) {
        List<String> l = new ArrayList<>();
        for (int s : set) l.add(Stats.ABR[s]);
        return String.join(" + ", l);
    }

    // ------------------------------------------------------------------ 5. Resultado

    /** Colores de cada estadística en los tooltips (códigos de Minecraft). */
    /** Código de color exacto de cada estadística (el de su chip y su brazal), para tooltips. */
    static String sc(int s) {
        return Ui.hex(statColor(s));
    }
    static final int MALE = 0xFF5AA9FF, FEMALE = 0xFFF783AC;

    /** Tooltip con título amarillo y colores con códigos §. */
    static void tip(Ui ui, int x, int y, int w, int h, String title, String... lines) {
        String[] all = new String[lines.length + 1];
        all[0] = "§e" + title;
        for (int i = 0; i < lines.length; i++) all[i + 1] = lines[i].isEmpty() || lines[i].startsWith("§") ? lines[i] : "§7" + lines[i];
        ui.tooltip(x, y, w, h, all);
    }

    static String ivTip(PlanCria pl, CriaCfg c, int s) {
        int v = pl != null ? pl.val(s) : c == null || c.val[s] == null ? 31 : c.val[s];
        return sc(s) + v + " " + Stats.ABR[s] + "§7";
    }

    /** Fichas de IV de colores; devuelve el x donde terminan. */
    static int chips(Ui ui, int x, int y, List<Integer> set, PlanCria pl, CriaCfg c) {
        int bx = x;
        for (int s : set) {
            int v = pl != null ? pl.val(s) : c == null || c.val[s] == null ? 31 : c.val[s];
            String t = v + " " + Stats.ABR[s];
            int cw = ui.smallWidth(t) + 6, col = statColor(s);
            ui.box(bx, y, cw, 10, Ui.mix(Ui.SECTION, col, 0.32F), col);
            ui.small(bx + 3, y + 2, t, Ui.TEXT_ON);
            bx += cw + 2;
        }
        return bx;
    }

    static void sexo(Ui ui, int x, int y, char g) {
        if (g == 'X') ui.text(x, y, "○", Ui.TEXT_DIM);
        else ui.text(x, y, g == 'M' ? "♂" : "♀", g == 'M' ? MALE : FEMALE);
    }

    private static void stepResultado(OrganizerPanel p, Ui ui, CriaCfg c, int x, int y, int w, int h) {
        Crianzas z = cz();
        PlanCria pl = z.planAqui();
        String[] tabs = {"Resumen", "Parejas", "Cadena", "Cajas"};
        int tw = (w - 12) / 4;
        for (int i = 0; i < tabs.length; i++) {
            boolean dis = (i == 1 || i == 3) && pl == null;
            if (ui.button(x + i * (tw + 4), y, tw, 15, tabs[i], tab == i ? Ui.Style.SELECTED : dis ? Ui.Style.GHOST : Ui.Style.NORMAL) && !dis) {
                tab = i;
                if (i == 3 && !z.slot.equals(OrganizerPCClient.config().breedSel)) {
                    OrganizerPCClient.config().breedSel = z.slot;
                    OrganizerPCClient.saveConfig();
                }
            }
            if (dis) tip(ui, x + i * (tw + 4), y, tw, 15, "Todavía sin parejas", "Primero pulsa §aElegir parejas de mi PC§7 en Resumen.");
        }
        if (pl == null && (tab == 1 || tab == 3)) tab = 0;
        int cy = y + 20, chh = h - 20;
        switch (tab) {
            case 1 -> parejas(p, ui, c, pl, x, cy, w, chh);
            case 2 -> cadena(p, ui, c, pl, x, cy, w, chh);
            case 3 -> cajas(p, ui, x, cy, w);
            default -> resumen(ui, c, pl, x, cy, w, chh);
        }
    }

    /** Mover las parejas a sus cajas: el planificador se esconde mientras eliges cajas o ves la vista previa. */
    private static void cajas(OrganizerPanel p, Ui ui, int x, int y, int w) {
        int hh = ui.wrapped(x, y, w, "Lleva las parejas a sus cajas de crianza, una pareja por fila. Mientras eliges cajas o ves la vista previa esta ventana se esconde, y vuelve al terminar.", Ui.TEXT_DIM);
        SettingsWindow.breedBoxes(p, ui, x, y + hh + 6, w, false);
    }

    private static void resumen(Ui ui, CriaCfg c, PlanCria pl, int x, int y, int w, int h) {
        Crianzas z = cz();
        Sprites.pokemon(ui, c.spFrom != null && "evo".equals(c.spFrom.t) ? c.spFrom.id : c.spId, x, y - 1, 20);
        ui.fit(x + 24, y, w - 24 - 96, c.sn() + (c.spFrom != null && "evo".equals(c.spFrom.t) ? " para " + c.spFrom.n : "") + " · " + c.n + " IV", Ui.TEXT, false);
        chips(ui, x + 24, y + 11, c.picked(), pl, c);
        // Terminar la crianza y color de sus parejas
        boolean armedT = System.currentTimeMillis() - armedSlot < 3000;
        int tbw = 90, tbx = x + w - tbw;
        if (ui.button(tbx, y - 2, tbw, 13, armedT ? "Sí, terminarla" : "Terminar crianza", armedT ? Ui.Style.DANGER : Ui.Style.NORMAL)) {
            if (!armedT) armedSlot = System.currentTimeMillis();
            else {
                armedSlot = 0;
                z.terminar(c);
                picking = z.cfg().spName.isBlank();
                CrianzaMod.save();
                return;
            }
        }
        tip(ui, tbx, y - 2, tbw, 13, "Terminar crianza", "Quita esta crianza de la lista:", "sus parejas, sus marcas y su avance.", "§aTus Pokémon no se tocan.", "", "Pulsa dos veces para confirmar.");
        String cur = z.colorDe(c);
        for (int i = 0; i < Crianzas.COLORES.length; i++) {
            int sx = tbx + i * 9, sy = y + 13;
            int col = parse(Crianzas.COLORES[i]);
            boolean on = Crianzas.COLORES[i].equalsIgnoreCase(cur);
            if (on) ui.rect(sx - 1, sy - 1, 9, 9, Ui.TEXT);
            ui.rect(sx, sy, 7, 7, col);
            if (ui.area(sx - 1, sy - 1, 9, 9)) {
                z.ponerColor(c, Crianzas.COLORES[i]);
                CrianzaMod.save();
            }
        }
        tip(ui, tbx - 1, y + 12, Crianzas.COLORES.length * 9 + 1, 9, "Color de las parejas", "Así se marcan sus parejas en la PC", "y en Pasos a seguir.");
        int ry = y + 27;
        Motor.TNode root = z.arbol();
        int cruces = 0;
        if (pl != null) cruces = z.crucesPlan(pl).size();
        else if (root != null) cruces = Motor.crossesOf(root).size();
        int[] pr = Crianzas.precio(cruces);
        ui.box(x, ry, w, 26, Ui.SECTION, Ui.BORDER);
        int q = (w - 8) / 3;
        stat(ui, x + 4, ry + 3, q, String.valueOf(pr[0]), "Cruces");
        stat(ui, x + 4 + q, ry + 3, q, String.valueOf(pr[1]), "Brazales");
        stat(ui, x + 4 + 2 * q, ry + 3, q, String.format("%,d", pr[3]).replace(',', '.'), "Precio");
        tip(ui, x, ry, w, 26, "Lo que cuesta", "§f" + pr[0] + "§7 cruces, cada uno con dos brazales.", "Cada brazal y cada sexo elegido cuestan §6" + Crianzas.PRECIO + "§7.",
                "§f" + pr[1] + "§7 brazales y §f" + pr[2] + "§7 crías con su sexo elegido.");
        ry += 31;
        if (!z.pcActivo()) {
            ry += ui.wrapped(x, ry, w, "Abre la PC una vez para que el mod vea tus breeders.", Ui.GOLD) + 4;
        } else {
            List<Crianzas.Falta> f = pl != null ? z.faltanPlan(pl) : z.faltanRuta();
            int tot = 0;
            for (Crianzas.Falta x2 : f) tot += x2.m() + x2.f();
            if (tot == 0) {
                ui.text(x, ry, "Te alcanza con lo que tienes", Ui.GREEN);
                ry += 13;
            } else {
                ui.text(x, ry, "Te faltan " + tot + " breeder" + (tot > 1 ? "s" : ""), Ui.GOLD);
                tip(ui, x, ry - 2, w, 11, "Lugares sin Pokémon de tu PC", "Consíguelos y pulsa §aBuscar faltantes§7.", "§9♂§7 machos y §d♀§7 hembras que hacen falta.");
                ry += 12;
                int fx = x;
                for (Crianzas.Falta x2 : f) {
                    int cw = 4;
                    for (int s : x2.set()) cw += ui.smallWidth((pl != null ? pl.val(s) : 31) + " " + Stats.ABR[s]) + 8;
                    String sx = (x2.m() > 0 ? "♂" + x2.m() : "") + (x2.m() > 0 && x2.f() > 0 ? " " : "") + (x2.f() > 0 ? "♀" + x2.f() : "");
                    cw += ui.width(sx) + 4 + (x2.sp() ? ui.smallWidth("tu línea") + 6 : 0);
                    if (fx + cw > x + w) {
                        fx = x;
                        ry += 14;
                    }
                    if (ry > y + h - 66) break;
                    ui.box(fx, ry, cw, 12, Ui.SECTION, Ui.alpha(Ui.GOLD, 0x90));
                    int ex = chips(ui, fx + 2, ry + 1, x2.set(), pl, c);
                    if (x2.sp()) {
                        ui.small(ex + 1, ry + 3, "tu línea", Ui.GOLD);
                        ex += ui.smallWidth("tu línea") + 6;
                    }
                    ui.text(ex + 1, ry + 2, sx, x2.m() > 0 && x2.f() == 0 ? MALE : x2.f() > 0 && x2.m() == 0 ? FEMALE : Ui.TEXT);
                    fx += cw + 3;
                }
                ry += 16;
            }
            if (pl != null) {
                int no = z.opcionesPC(pl).size();
                if (no > 0 && ry + 14 < y + h - 44) {
                    if (ui.button(x, ry, w, 14, "Tienes " + no + (no > 1 ? " Pokémon que ahorran cruces" : " Pokémon que ahorra cruces"), Ui.Style.WARN)) tab = 1;
                    tip(ui, x, ry, w, 14, "Puedes ahorrar", "Tienes Pokémon con más IV de los que pide", "un paso: usarlos te ahorra criarlo.", "", "Están arriba del todo en §fParejas§7.");
                }
            }
        }
        int by = y + h - 3 * ROW - 8;
        int hw = (w - 4) / 2;
        if (pl == null) {
            boolean can = z.pcActivo() && c.spStat >= 0 && c.picked().size() == c.n;
            if (ui.button(x, by, w, ROW, "Elegir parejas de mi PC", can ? Ui.Style.PRIMARY : Ui.Style.GHOST) && can) {
                z.crearPlan(false);
                CrianzaMod.save();
                tab = 1;
            }
            tip(ui, x, by, w, ROW, "Elegir parejas de mi PC", "Cada lugar de la cadena recibe un Pokémon", "de tu PC. Salen marcados §dL1§7, §dL2§7… en la PC",
                    "y la cadena queda fija aunque cambie tu stock.");
        } else {
            int h2 = 0, t = 0;
            for (PlanCria.Nodo n : z.crucesPlan(pl)) {
                t++;
                if (pl.hecho.contains(n.id)) h2++;
            }
            boolean viejo = pl.dex == c.spId && !pl.clave.equals(z.claveCadena());
            String st = viejo ? "Cambiaste tu hembra o tus IV: elige otra vez" : pl.fin != null ? "Crianza terminada" : h2 + " de " + t + " pasos hechos";
            ui.text(x, by - 12, st, viejo ? Ui.GOLD : pl.fin != null ? Ui.GREEN : Ui.TEXT);
            int bw3 = (w - 8) / 3;
            if (ui.button(x, by, bw3, ROW, "Buscar faltantes", Ui.Style.NORMAL)) {
                z.rellenarPlan();
                CrianzaMod.save();
            }
            tip(ui, x, by, bw3, ROW, "Buscar faltantes", "Busca Pokémon de tu PC para los lugares", "vacíos y sigue con la misma cadena.",
                    "Lo que ya criaste no se toca.");
            if (ui.button(x + bw3 + 4, by, bw3, ROW, z.eligiendo() ? "Buscando…" : "Elegir otra vez", Ui.Style.NORMAL) && !z.eligiendo()) {
                z.elegirOtraVez();
                PanelState.status("Buscando la cadena con menos crías…", Ui.TEXT_DIM);
            }
            tip(ui, x + bw3 + 4, by, bw3, ROW, "Elegir otra vez", "Arma la mejor cadena con tu PC de ahora.", "Usa tus Pokémon con más IV si te ahorran",
                    "cruces: un §f2x31§7 en vez de criarlo con dos §f1x31§7.", "", "§aNunca se pierde lo que ya criaste.");
            boolean armed = System.currentTimeMillis() - armedDel < 3000;
            int dx = x + 2 * (bw3 + 4);
            if (ui.button(dx, by, w - 2 * (bw3 + 4), ROW, armed ? "Sí, quitar" : "Quitar parejas", armed ? Ui.Style.DANGER : Ui.Style.NORMAL)) {
                if (!armed) armedDel = System.currentTimeMillis();
                else {
                    armedDel = 0;
                    z.quitarPlan();
                    CrianzaMod.save();
                }
            }
            tip(ui, dx, by, w - 2 * (bw3 + 4), ROW, "Quitar parejas", "Borra las parejas y su avance.", "§aTus Pokémon no se tocan.");
        }
        by += ROW + 4;
        var cfg = OrganizerPCClient.config();
        if (ui.toggleButton(x, by, hw, ROW, "Seguir con shiny: " + (cfg.breedShiny ? "Sí" : "No"), cfg.breedShiny)) {
            cfg.breedShiny = !cfg.breedShiny;
            OrganizerPCClient.saveConfig();
            com.diosesmon.organizerpc.cobblemon.BreederExport.markDirty();
            CrianzaMod.refresh();
        }
        tip(ui, x, by, hw, ROW, "Seguir con shiny", "Para eventos shiny.", "", "§aSí§7: los shinys sirven para criar y una cría", "que nace shiny sigue la cadena sola.", "",
                "§cNo§7: un shiny nunca se usa sin preguntarte.", "Si una cría nace shiny, en §fParejas§7 eliges", "§fUsarlo§7 o §fRepetir paso§7 con Pokémon nuevos.");
        int pw = (w - hw - 8) / 2, px = x + hw + 4;
        if (ui.toggleButton(px, by, pw, ROW, "Pasos en PC: " + (cfg.stepsHud ? "Sí" : "No"), cfg.stepsHud)) {
            cfg.stepsHud = !cfg.stepsHud;
            OrganizerPCClient.saveConfig();
        }
        tip(ui, px, by, pw, ROW, "Pasos a seguir en la PC", "La ficha abajo a la derecha de la PC", "con las parejas que llevas en el equipo.",
                "Sin parejas en el equipo no sale nada.", "", "No cambia la de fuera de la PC.");
        if (ui.toggleButton(px + pw + 4, by, w - hw - 8 - pw, ROW, "Fuera: " + (cfg.stepsHudOutside ? "Sí" : "No"), cfg.stepsHudOutside)) {
            cfg.stepsHudOutside = !cfg.stepsHudOutside;
            OrganizerPCClient.saveConfig();
        }
        tip(ui, px + pw + 4, by, w - hw - 8 - pw, ROW, "Pasos a seguir fuera", "Mientras juegas, una ficha con las parejas", "que llevas en el equipo: el brazal de cada uno,",
                "el sexo que debe salir y los IV de la cría.", "Sin parejas en el equipo no sale nada.", "", "Para moverla o cambiar su tamaño:", "§fAjustes§7, §fGeneral§7, §fMover paneles§7.");
        by += ROW + 4;
        String grupos = String.join(", ", z.grpSp());
        rGrupo = new int[]{x, by, w, ROW};
        if (ui.toggleButton(x, by, w, ROW, "Solo su grupo huevo: " + (c.soloGrupo ? "Sí" : "No"), c.soloGrupo)) {
            c.soloGrupo = !c.soloGrupo;
            CrianzaMod.save();
        }
        tip(ui, x, by, w, ROW, "Solo su grupo huevo", grupos.isEmpty() ? "Elige antes tu Pokémon." : "Grupo de " + c.sn() + ": §f" + grupos,
                "", "§aSí§7: solo Pokémon de ese grupo,", "sin puentes por otros grupos.", "", "§cNo§7: cualquiera que sirva.",
                "", "Cuenta al elegir parejas o al", "pulsar §fElegir otra vez§7.");
    }

    private static void stat(Ui ui, int x, int y, int w, String big, String label) {
        ui.textCenter(x + w / 2, y + 1, big, Ui.TEXT);
        ui.textCenter(x + w / 2, y + 11, label, Ui.TEXT_DIM);
    }

    static String abrVal(CriaCfg c, PlanCria pl, List<Integer> set) {
        List<String> l = new ArrayList<>();
        for (int s : set) l.add((pl != null ? pl.val(s) : c == null || c.val[s] == null ? 31 : c.val[s]) + " " + Stats.ABR[s]);
        return String.join(" + ", l);
    }

    static String estadoTxt(String st) {
        return switch (st) {
            case "lista" -> "Lista para criar";
            case "criando" -> "Criando";
            case "incompleta" -> "Falta su pareja";
            case "evolucionar" -> "Evoluciona la cría";
            case "espera" -> "Espera una cría";
            case "falta" -> "Falta en tu PC";
            case "shiny" -> "Salió shiny";
            default -> "Hecha";
        };
    }

    static int estadoCol(String st) {
        return switch (st) {
            case "lista" -> Ui.GREEN;
            case "criando" -> Ui.CYAN;
            case "shiny" -> Ui.PINK;
            case "evolucionar", "incompleta", "falta" -> Ui.GOLD;
            default -> Ui.TEXT_DIM;
        };
    }

    static String initial(PlanCria pl) {
        return (pl.nombre == null || pl.nombre.isEmpty() ? "C" : pl.nombre.substring(0, 1)).toUpperCase(java.util.Locale.ROOT);
    }

    static int badge(Ui ui, int x, int y, PlanCria pl, String t) {
        int bw = Math.max(18, ui.width(t) + 6);
        ui.round(x, y, bw, 11, parse(pl.color));
        ui.textCenter(x + bw / 2 + 1, y + 2, t, Ui.TEXT_ON);
        return bw;
    }

    /** Parejas: primero lo que te ahorra cruces y después cada pareja en orden. */
    private static void parejas(OrganizerPanel p, Ui ui, CriaCfg c, PlanCria pl, int x, int y, int w, int h) {
        Crianzas z = cz();
        Map<Integer, Integer> num = z.numerosPlan(pl);
        List<PlanCria.Nodo> cruces = z.crucesPlan(pl);
        int top = p.listBegin(ui, "planner.parejas", x, y, w, h);
        int ry = top, cw = w - 6;
        String ini = initial(pl);
        List<Crianzas.Opcion> ops = z.opcionesPC(pl);
        if (!ops.isEmpty()) {
            ui.text(x, ry + 1, "Puedes ahorrar cruces", Ui.ORANGE);
            tip(ui, x, ry, cw, 11, "Puedes ahorrar cruces", "Tienes Pokémon con más IV de los que pide", "un paso. Cada uno puede ir en un paso con",
                    "todos sus IV útiles o con uno menos.", "", "§fUsar§7 lo pone en la cadena y ya no hace", "falta criar ese paso.");
            ry += 13;
            for (Crianzas.Opcion o : ops) {
                ui.box(x, ry, cw, 30, Ui.mix(Ui.SECTION, Ui.ORANGE, 0.08F), Ui.alpha(Ui.ORANGE, 0xB0));
                Sprites.pokemon(ui, o.b().dex(), x + 4, ry + 4, 20);
                String n = o.b().n();
                ui.text(x + 28, ry + 4, n, Ui.TEXT);
                sexo(ui, x + 30 + ui.width(n), ry + 4, o.b().g());
                ui.smallFit(x + 40 + ui.width(n), ry + 5, cw - 100 - ui.width(n), o.b().lugar(), Ui.TEXT_DIM);
                List<Integer> buenos = new ArrayList<>();
                for (int s = 0; s < 6; s++) if (o.b().iv()[s] == 31 || o.b().iv()[s] == 0) buenos.add(s);
                int ex = chipsIv(ui, x + 28, ry + 16, buenos, o.b().iv(), o.set());
                Integer paso = o.nodo() == null ? null : num.get(o.nodo());
                boolean cambia = o.b().g() != 'X' && o.b().g() != o.g();
                String ah = "va como " + o.set().size() + "x31" + (paso != null ? " en " + ini + paso : "")
                        + (o.cruces() > 0 ? " · ahorra " + o.cruces() + (o.cruces() > 1 ? " cruces" : " cruce") : "")
                        + (o.faltan() > 0 ? " · " + o.faltan() + " faltante" + (o.faltan() > 1 ? "s" : "") + " menos" : "");
                ui.smallFit(ex + 3, ry + 18, x + cw - 52 - ex, ah, Ui.GREEN);
                if (ui.button(x + cw - 46, ry + 8, 42, 14, "Usar", Ui.Style.PRIMARY)) {
                    if (z.usar(o)) CrianzaMod.save();
                    else PanelState.status("Esa opción ya no ahorra cruces sin que te falte otro: no se usó.", Ui.ORANGE);
                }
                List<String> tl = new ArrayList<>();
                tl.add("Ocupa el paso de " + abrVal(c, pl, o.set()) + ".");
                tl.add(o.rehace() ? "La cadena se rearma a su alrededor." : "Lo que había debajo ya no se cría.");
                if (cambia) tl.add("§6Ponle " + (o.g() == 'M' ? "macho" : "hembra") + ": paga el cambio, " + Crianzas.PRECIO + ".");
                if (o.pierde() > 0) tl.add("§c" + o.pierde() + (o.pierde() > 1 ? " cruces ya empezados dejan" : " cruce ya empezado deja") + " de hacer falta.");
                tl.add("");
                tl.add("Las fichas con solo borde son IV que no usa.");
                tip(ui, x + cw - 46, ry + 8, 42, 14, "Usar " + n, tl.toArray(new String[0]));
                ry += 33;
            }
            ry += 4;
        }
        for (PlanCria.Nodo cr : cruces) {
            if (pl.hecho.contains(cr.id)) continue;
            String st = z.estadoCruce(pl, cr);
            if (st.equals("espera")) for (int hh : cr.hijos) {
                PlanCria.Nodo k = pl.nodo(hh);
                if (k != null && k.hijos.isEmpty() && !pl.asig.containsKey(hh)) st = "falta";
            }
            List<String> notas = new ArrayList<>();
            if (pl.malSexo.contains(cr.id)) notas.add("La que nació no es " + (z.sexoLugarDe(pl, cr) == 'M' ? "macho" : "hembra") + ": cría otra");
            if (pl.malCria.containsKey(cr.id)) notas.add(pl.malCria.get(cr.id));
            for (int i = 0; i < 2; i++) {
                String u = pl.asig.get(cr.hijos.get(i));
                if (u != null && pl.cambio.contains(u)) {
                    PlanCria.Info inf = pl.info.get(u);
                    notas.add("Ponle " + (z.generoDe(pl, u, i, cr) == 'M' ? "macho" : "hembra") + " a " + (inf == null ? "?" : inf.n) + ": paga el cambio");
                }
            }
            boolean shiny = st.equals("shiny");
            Crianzas.CriaAjena ajena = st.equals("criando") ? z.criaDeOtra(pl, cr) : null;
            int cardH = 62 + notas.size() * 10 + (shiny ? 20 : 0) + (ajena != null ? 20 : 0);
            ui.box(x, ry, cw, cardH, Ui.SECTION, Ui.mix(Ui.BORDER, estadoCol(st), 0.55F));
            ui.rect(x + 1, ry + 1, 2, cardH - 2, estadoCol(st));
            int bw0 = badge(ui, x + 6, ry + 4, pl, ini + num.getOrDefault(cr.id, 0));
            ui.text(x + 10 + bw0, ry + 6, estadoTxt(st), estadoCol(st));
            PlanCria.Nodo pd = pl.nodo(cr.padre);
            String va = pd == null ? "Tu Pokémon final" : "Después a " + ini + num.getOrDefault(pd.id, 0);
            ui.textRight(x + cw - 6, ry + 6, va, pd == null ? Ui.GOLD : Ui.TEXT_DIM);
            for (int i = 0; i < 2; i++) padre(ui, z, pl, cr, i, num, x + 6, ry + 20 + i * 14, cw - 12);
            int ny = ry + 49;
            ui.small(x + 6, ny + 2, "Cría", Ui.TEXT_DIM);
            int ex = chips(ui, x + 26, ny, cr.set, pl, null);
            if (pd != null) {
                if (z.criaSinSexo(pl, cr)) ui.small(ex + 3, ny + 2, "sin sexo", Ui.TEXT_DIM);
                else {
                    char g = z.sexoLugarDe(pl, cr);
                    String t = g == 'M' ? "♂ que salga macho" : "♀ que salga hembra";
                    ui.text(ex + 3, ny + 1, t, g == 'M' ? MALE : FEMALE);
                    int pc = Especies.pctSexo(z.especieCria(pl, cr), g);
                    if (pc >= 0) ui.small(ex + 6 + ui.width(t), ny + 2, pc + " %", Ui.TEXT_DIM);
                }
            }
            ny += 13;
            for (String n : notas) {
                ui.smallFit(x + 6, ny, cw - 12, n, Ui.GOLD);
                ny += 10;
            }
            if (ajena != null) {
                if (ui.button(x + 6, ny, cw - 12, 15, "La cría de " + ajena.nombre() + " es de esta crianza", Ui.Style.NORMAL)) {
                    z.tomarCria(pl, cr, ajena);
                    CrianzaMod.save();
                }
                tip(ui, x + 6, ny, cw - 12, 15, "Pasar la cría aquí", "Nació una cría igual y se la quedó " + ajena.nombre() + ",",
                        "porque su pareja fue antes a la guardería.", "", "Si en realidad es de esta crianza, pásala aquí.",
                        ajena.nombre() + " vuelve a esperar la suya.");
                ny += 20;
            }
            if (shiny) {
                int bw = (cw - 16) / 2;
                if (ui.button(x + 6, ny, bw, 15, "Usarlo", Ui.Style.PRIMARY)) {
                    z.usarShiny(cr.id);
                    CrianzaMod.save();
                }
                tip(ui, x + 6, ny, bw, 15, "Usar el shiny", "La cadena sigue con él.", "§cSe gastará al criar.");
                if (ui.button(x + 10 + bw, ny, bw, 15, "Repetir paso", Ui.Style.NORMAL)) {
                    z.repetirShiny(cr.id);
                    CrianzaMod.save();
                }
                tip(ui, x + 10 + bw, ny, bw, 15, "Guardar el shiny", "Este paso se vuelve a criar: el mod", "elige otros padres de tu PC.", "§aEl shiny se queda para ti.");
            }
            ry += cardH + 4;
        }
        int hechas = 0;
        for (PlanCria.Nodo cr : cruces) if (pl.hecho.contains(cr.id)) hechas++;
        if (hechas > 0) {
            ui.text(x, ry + 2, "Hechas: " + hechas, Ui.TEXT_DIM);
            ry += 14;
        }
        p.listEnd(ui, "planner.parejas", x, y, w, h, ry - top);
    }

    /** Fichas con todos los IV buenos de un Pokémon; los que pide el paso, llenos; los de más, solo con borde. */
    private static int chipsIv(Ui ui, int x, int y, List<Integer> set, int[] iv, List<Integer> pide) {
        int bx = x;
        for (int s : set) {
            String t = iv[s] + " " + Stats.ABR[s];
            int cw = ui.smallWidth(t) + 6, col = statColor(s);
            boolean paso = pide.contains(s);
            ui.box(bx, y, cw, 10, paso ? Ui.mix(Ui.SECTION, col, 0.32F) : Ui.SECTION, paso ? col : Ui.alpha(col, 0x90));
            ui.small(bx + 3, y + 2, t, paso ? Ui.TEXT_ON : col);
            bx += cw + 2;
        }
        return bx;
    }

    /** Un Pokémon de una pareja: su dibujo, sexo, nombre, dónde está y su brazal (con el objeto). */
    private static void padre(Ui ui, Crianzas z, PlanCria pl, PlanCria.Nodo cr, int idx, Map<Integer, Integer> num, int x, int y, int w) {
        String u = pl.asig.get(cr.hijos.get(idx));
        PlanCria.Nodo hijo = pl.nodo(cr.hijos.get(idx));
        char g = u != null ? z.generoDe(pl, u, idx, cr) : z.sexoLugarDe(pl, hijo);
        int br = z.brazalDe(pl, cr, idx);
        int bw = 0;
        if (br >= 0) {
            String bt = z.ivTxt(pl, br);
            bw = ui.smallWidth(bt) + 16;
            Sprites.brazal(ui, br, x + w - bw, y, 12);
            ui.small(x + w - bw + 14, y + 3, bt, statColor(br));
            tip(ui, x + w - bw, y, bw, 12, "Brazal", "Pónselo a este Pokémon: pasa " + ivTip(pl, null, br) + ".");
        }
        if (u == null && pl.esDitto(cr.hijos.get(idx))) {
            sexo(ui, x, y + 2, 'X');
            Sprites.pokemon(ui, 132, x + 9, y - 1, 13);
            ui.text(x + 24, y + 2, "Ditto", Ui.TEXT);
            ui.smallFit(x + 28 + ui.width("Ditto"), y + 3, w - bw - 32 - ui.width("Ditto"), "cualquiera sin ningún 31", Ui.TEXT_DIM);
            return;
        }
        sexo(ui, x, y + 2, g);
        if (u == null) {
            boolean cria = hijo != null && !hijo.hijos.isEmpty();
            if (cria) ui.smallFit(x + 10, y + 3, w - bw - 14, "La cría de " + initial(pl) + num.getOrDefault(hijo.id, 0) + ", " + abrVal(null, pl, hijo.set), Ui.TEXT_DIM);
            else ui.smallFit(x + 10, y + 3, w - bw - 14, "Falta en tu PC: " + (g == 'M' ? "un macho" : "una hembra") + " con "
                    + abrVal(null, pl, hijo == null ? List.of() : hijo.set), Ui.GOLD);
            return;
        }
        PlanCria.Info i = pl.info.get(u);
        Breeder b = z.breeder(u);
        String lugar = b != null ? b.lugar() : pl.evo.contains(cr.hijos.get(idx)) ? "Evoluciónalo" : z.presente(u) ? "En caja bloqueada" : "En la guardería";
        Sprites.pokemon(ui, i == null ? 0 : i.dex, x + 9, y - 1, 13);
        String n = i == null ? "?" : i.n;
        ui.text(x + 24, y + 2, n, Ui.TEXT);
        ui.smallFit(x + 28 + ui.width(n), y + 3, w - bw - 32 - ui.width(n), lugar + (i != null && i.g == 'X' ? " · sin sexo" : ""), Ui.TEXT_DIM);
    }

    // ------------------------------------------------------------------ cadena en árbol (como la página)

    /** Un paso del árbol ya listo para dibujar. */
    private static final class VN {
        List<Integer> set = List.of();
        final List<VN> kids = new ArrayList<>();
        boolean root, leaf, hecho, falta, own, criando;
        int dex, brazal = -1;
        char g;
        String badge, name, lugar;
        // Posición en el lienzo (sin zoom)
        int x, y, w, h;
    }

    private static final int GAP = 10, PIL = 20;
    /** Zoom y desplazamiento del lienzo; zoom < 0 = ajustar solo. */
    private static float zoom = -1F;
    private static float panX, panY;
    private static String treeKey = "";
    private static boolean panning;
    private static double grabX, grabY;
    /** Lienzo de este frame: {x, y, w, h} (para la rueda). */
    private static int[] canvas;

    private static VN vnPlan(Crianzas z, CriaCfg c, PlanCria pl, PlanCria.Nodo n, Map<Integer, Integer> num) {
        VN v = new VN();
        v.set = n.set;
        v.root = n.padre == null;
        v.leaf = n.hijos.isEmpty();
        v.hecho = pl.hecho.contains(n.id);
        v.criando = pl.criando.containsKey(n.id);
        String u = pl.asig.get(n.id);
        PlanCria.Nodo pd = pl.nodo(n.padre);
        if (pd != null) v.brazal = z.brazalDe(pl, pd, pd.hijos.get(0) == n.id ? 0 : 1);
        if (!v.root) v.g = u != null && pl.genero.containsKey(u) ? pl.genero.get(u).charAt(0) : z.sexoLugarDe(pl, n);
        if (u != null) {
            PlanCria.Info i = pl.info.get(u);
            Breeder b = z.breeder(u);
            v.dex = i == null ? 0 : i.dex;
            v.name = i == null ? "?" : i.n;
            v.lugar = b != null ? b.lugar() : v.hecho ? "" : z.presente(u) ? "En caja bloqueada" : "En la guardería";
            v.own = v.leaf && n.set.size() > 1;
        } else if ("ditto".equals(n.guia)) {
            v.dex = 132;
            v.name = "Ditto";
            v.lugar = "Cualquiera sin ningún 31";
            v.g = 0;
        } else if (v.leaf) {
            v.falta = true;
        }
        if (v.root) v.dex = c.spFrom != null && "evo".equals(c.spFrom.t) ? c.spFrom.id : c.spId;
        else if (!v.leaf) {
            v.dex = n.sp ? c.spId : z.especieCria(pl, n);
            Integer k = num.get(n.id);
            v.badge = v.hecho ? "✓" : initial(pl) + (k == null ? "" : k);
        }
        for (int h : n.hijos) {
            PlanCria.Nodo k = pl.nodo(h);
            if (k != null) v.kids.add(vnPlan(z, c, pl, k, num));
        }
        return v;
    }

    private static VN vnArbol(Crianzas z, CriaCfg c, Motor.TNode n, Map<Integer, String> cam, Map<String, String> picks) {
        VN v = new VN();
        v.set = n.set;
        v.root = n.parent == null;
        v.leaf = n.kids.isEmpty();
        if (!v.root) {
            v.g = Motor.sexoLugar(n);
            v.brazal = n.brazal;
        }
        Breeder b = z.breeder(picks.get(cam.get(n.id)));
        if (b != null) {
            v.dex = b.dex();
            v.name = b.n();
            v.lugar = b.lugar();
            v.own = v.leaf && n.set.size() > 1;
        } else if (n.guia == 'd') {
            v.dex = 132;
            v.name = "Ditto";
            v.lugar = "Cualquiera sin ningún 31";
            v.g = 0;
        } else if (v.leaf) v.falta = true;
        if (v.root) v.dex = c.spFrom != null && "evo".equals(c.spFrom.t) ? c.spFrom.id : c.spId;
        else if (!v.leaf && n.sp) v.dex = c.spId;
        for (Motor.TNode k : n.kids) v.kids.add(vnArbol(z, c, k, cam, picks));
        return v;
    }

    /** Ancho de las fichas de IV del árbol. */
    private static int chipsW(Ui ui, List<Integer> set, PlanCria pl, CriaCfg c) {
        int w = 0;
        for (int s : set) w += ui.smallWidth(ivVal(pl, c, s) + " " + Stats.ABR[s]) + 7;
        return Math.max(0, w - 2);
    }

    private static int ivVal(PlanCria pl, CriaCfg c, int s) {
        return pl != null ? pl.val(s) : c == null || c.val[s] == null ? 31 : c.val[s];
    }

    private static void medir(Ui ui, VN v, PlanCria pl, CriaCfg c) {
        if (v.root) {
            String t = rootTitle(c, v);
            v.w = 34 + Math.max(ui.width(t) + 10, chipsW(ui, v.set, pl, c)) + 8;
            v.h = 32;
        } else if (v.leaf) {
            v.w = 3 + 16 + 2 + (v.brazal >= 0 ? 13 : 0) + (v.g != 0 ? 11 : 0) + 3 + (v.own ? chipsW(ui, v.set, pl, c) + 3 : 0);
            v.h = PIL;
        } else {
            int bw = Math.max(16, ui.width(v.badge) + 6);
            v.w = 3 + 16 + 2 + (v.brazal >= 0 ? 13 : 0) + bw + 3 + chipsW(ui, v.set, pl, c) + 3 + (v.g != 0 ? 11 : 0) + 3;
            v.h = PIL;
        }
        for (VN k : v.kids) medir(ui, k, pl, c);
    }

    private static String rootTitle(CriaCfg c, VN v) {
        return c.sn() + " · objetivo · " + v.set.size() + " IV";
    }

    /** Coloca el subárbol: el paso a la derecha y sus padres a la izquierda. Devuelve el alto que ocupa. */
    private static int colocar(VN v, int right, int top) {
        v.x = right - v.w;
        if (v.kids.isEmpty()) {
            v.y = top;
            return v.h;
        }
        int ky = top, kr = v.x - 2 * GAP;
        for (VN k : v.kids) ky += colocar(k, kr, ky) + 3;
        int alto = ky - 3 - top;
        VN a = v.kids.get(0), b = v.kids.get(v.kids.size() - 1);
        int mid = (a.y + a.h / 2 + b.y + b.h / 2) / 2;
        v.y = mid - v.h / 2;
        if (v.y < top) {
            int d = top - v.y;
            mover(v, 0, d);
            alto += d;
        }
        return Math.max(alto, v.y + v.h - top);
    }

    private static void mover(VN v, int dx, int dy) {
        v.x += dx;
        v.y += dy;
        for (VN k : v.kids) mover(k, dx, dy);
    }

    private static int[] limites(VN v, int[] b) {
        b[0] = Math.min(b[0], v.x);
        b[1] = Math.min(b[1], v.y);
        b[2] = Math.max(b[2], v.x + v.w);
        b[3] = Math.max(b[3], v.y + v.h);
        for (VN k : v.kids) limites(k, b);
        return b;
    }

    /** Píldora con esquinas de radio 4 (borde y relleno opacos). */
    private static void pill(Ui ui, int x, int y, int w, int h, int fill, int border) {
        pillFill(ui, x, y, w, h, border);
        pillFill(ui, x + 1, y + 1, w - 2, h - 2, fill);
    }

    private static void pillFill(Ui ui, int x, int y, int w, int h, int col) {
        int[] in = {3, 1, 1};
        for (int i = 0; i < 3; i++) {
            ui.rect(x + in[i], y + i, w - 2 * in[i], 1, col);
            ui.rect(x + in[i], y + h - 1 - i, w - 2 * in[i], 1, col);
        }
        ui.rect(x, y + 3, w, h - 6, col);
    }

    /** Fichas como las de la página: llenas del color de la estadística; las de 0, solo con borde. */
    private static int chipsTree(Ui ui, int x, int y, List<Integer> set, PlanCria pl, CriaCfg c) {
        int bx = x;
        for (int s : set) {
            int v = ivVal(pl, c, s);
            String t = v + " " + Stats.ABR[s];
            int cw = ui.smallWidth(t) + 5, col = statColor(s);
            if (v == 0) {
                ui.roundBorder(bx, y, cw, 10, col);
                ui.small(bx + 3, y + 2, t, Ui.TEXT);
            } else {
                ui.round(bx, y, cw, 10, col);
                ui.small(bx + 3, y + 2, t, 0xFF14151A);
            }
            bx += cw + 2;
        }
        return bx;
    }

    private static void sexoPill(Ui ui, int x, int y, char g) {
        int col = g == 'M' ? MALE : g == 'F' ? FEMALE : Ui.TEXT_DIM;
        ui.roundBorder(x, y, 10, 10, col);
        if (g == 'X') ui.small(x + 3, y + 2, "○", col);
        else ui.text(x + 2, y + 1, g == 'M' ? "♂" : "♀", col);
    }

    private static void lineasTree(Ui ui, VN v) {
        if (v.kids.isEmpty()) return;
        int col = 0x55FFFFFF;
        int bx = v.x - GAP, cy = v.y + v.h / 2;
        ui.rect(bx, cy, GAP, 1, col);
        int y1 = Integer.MAX_VALUE, y2 = Integer.MIN_VALUE;
        for (VN k : v.kids) {
            int ky = k.y + k.h / 2;
            ui.rect(k.x + k.w, ky, bx - k.x - k.w, 1, col);
            y1 = Math.min(y1, ky);
            y2 = Math.max(y2, ky);
            lineasTree(ui, k);
        }
        if (v.kids.size() > 1) ui.rect(bx, y1, 1, y2 - y1 + 1, col);
    }

    private static void nodos(Ui ui, VN v, PlanCria pl, CriaCfg c) {
        int fondo = Ui.SECTION, borde = Ui.LINE;
        if (v.root) {
            fondo = Ui.mix(Ui.BG, 0xFF000000, 0.45F);
            borde = Ui.GOLD;
        } else if (v.hecho) {
            fondo = Ui.mix(Ui.SECTION, Ui.GREEN, 0.14F);
            borde = Ui.alpha(Ui.GREEN, 0xD0);
        } else if (v.falta) borde = Ui.alpha(Ui.GOLD, 0xC0);
        else if (v.leaf) {
            fondo = Ui.mix(Ui.SECTION, Ui.GREEN, v.own ? 0.16F : 0.08F);
            borde = Ui.alpha(Ui.GREEN, v.own ? 0xE0 : 0x90);
        } else if (v.criando) borde = Ui.alpha(Ui.CYAN, 0xD0);
        fondo |= 0xFF000000;
        pill(ui, v.x, v.y, v.w, v.h, fondo, borde | 0xFF000000);
        int tx = v.x + 3, cy = v.y + v.h / 2;
        if (v.root) {
            if (v.dex > 0) Sprites.pokemon(ui, v.dex, v.x + 4, v.y + 3, 26);
            else ui.text(v.x + 14, cy - 4, "?", Ui.TEXT_DIM);
            tx = v.x + 34;
            ui.text(tx, v.y + 5, "★", Ui.GOLD);
            ui.text(tx + 10, v.y + 5, rootTitle(c, v), Ui.TEXT);
            chipsTree(ui, tx, v.y + 18, v.set, pl, c);
            if (pl != null && pl.fin != null) ui.small(v.x + v.w - 40, v.y + 3, "terminada", Ui.GREEN);
        } else {
            if (v.dex > 0) Sprites.pokemon(ui, v.dex, tx, cy - 8, 16);
            else {
                ui.round(tx + 1, cy - 7, 14, 14, Ui.mix(Ui.SECTION, 0xFF000000, 0.3F));
                ui.textCenter(tx + 8 + 1, cy - 3, "?", Ui.TEXT_DIM);
            }
            tx += 18;
            if (v.brazal >= 0) {
                Sprites.brazal(ui, v.brazal, tx, cy - 6, 12);
                tx += 13;
            }
            if (!v.leaf) {
                int bw = Math.max(16, ui.width(v.badge) + 6);
                ui.round(tx, cy - 5, bw, 11, v.hecho ? Ui.GREEN : parse(pl != null ? pl.color : cz().colorDe(c)));
                ui.textCenter(tx + bw / 2 + 1, cy - 3, v.badge, Ui.TEXT_ON);
                tx += bw + 3;
                tx = chipsTree(ui, tx, cy - 5, v.set, pl, c) + 1;
            } else if (v.own) tx = chipsTree(ui, tx, cy - 5, v.set, pl, c) + 1;
            if (v.g != 0) sexoPill(ui, tx, cy - 5, v.g);
        }
        if (ui.drawing() && ui.hover(v.x, v.y, v.w, v.h)) {
            List<String> l = new ArrayList<>();
            String title;
            if (v.root) title = c.sn() + " · tu objetivo";
            else if (v.leaf) title = v.falta ? "Falta en tu PC" : v.name;
            else title = "Cría " + v.badge + (v.dex > 0 ? " · " + Especies.name(v.dex) : "");
            l.add("IV: " + ivLine(v.set, pl, c));
            if (v.lugar != null && v.lugar.startsWith("Cualquiera")) l.add("§f" + v.lugar + "§7: no hace falta que lo tengas");
            else if (v.lugar != null && !v.lugar.isEmpty()) l.add("Está en §f" + v.lugar);
            if (v.falta) l.add("§6Consigue " + (v.g == 'M' ? "un macho" : "una hembra") + " con estos IV");
            if (v.brazal >= 0) l.add("Brazal: pasa " + ivTip(pl, c, v.brazal));
            if (v.g == 'M') l.add("Va de §9♂ macho");
            else if (v.g == 'F') l.add("Va de §d♀ hembra");
            if (v.hecho) l.add("§aHecho");
            else if (v.criando) l.add("§bCriando");
            if (v.own) l.add("§aYa lo tienes: no hace falta criarlo");
            tip(ui, v.x, v.y, v.w, v.h, title, l.toArray(new String[0]));
        }
        for (VN k : v.kids) nodos(ui, k, pl, c);
    }

    private static String ivLine(List<Integer> set, PlanCria pl, CriaCfg c) {
        if (set.isEmpty()) return "sin IV";
        List<String> l = new ArrayList<>();
        for (int s : set) l.add(ivTip(pl, c, s));
        return String.join("§7, ", l);
    }

    /** La cadena como en la página: tu Pokémon a la derecha y los padres hacia la izquierda; arrastra y usa la rueda. */
    private static void cadena(OrganizerPanel p, Ui ui, CriaCfg c, PlanCria pl, int x, int y, int w, int h) {
        Crianzas z = cz();
        VN root;
        String key;
        if (pl != null) {
            PlanCria.Nodo r = pl.raiz();
            if (r == null) return;
            root = vnPlan(z, c, pl, r, z.numerosPlan(pl));
            key = pl.id + "|" + pl.nodos.size() + "|" + pl.fijo;
        } else {
            Motor.TNode t = z.arbol();
            if (t == null) {
                ui.text(x, y, "Elige tus estadísticas.", Ui.TEXT_DIM);
                return;
            }
            Map<String, String> picks = z.planPCActivo() ? z.planPC().picks() : Map.of();
            root = vnArbol(z, c, t, Motor.caminos(t), picks);
            key = c.id + "|" + c.picked() + "|" + picks.size();
        }
        medir(ui, root, pl, c);
        colocar(root, 0, 0);
        int[] b = limites(root, new int[]{Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE});
        mover(root, -b[0], -b[1]);
        int tw = b[2] - b[0], th = b[3] - b[1];
        canvas = new int[]{x, y, w, h};
        if (!key.equals(treeKey) || zoom < 0) {
            treeKey = key;
            zoom = Math.max(0.35F, Math.min(1F, Math.min((w - 16) / (float) tw, (h - 16) / (float) th)));
            panX = (w - tw * zoom) / 2F;
            panY = (h - th * zoom) / 2F;
        }
        // Arrastre del lienzo
        if (ui.drawing() && panning) {
            long win = net.minecraft.client.MinecraftClient.getInstance().getWindow().getHandle();
            if (org.lwjgl.glfw.GLFW.glfwGetMouseButton(win, org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT) != org.lwjgl.glfw.GLFW.GLFW_PRESS) panning = false;
            else {
                panX = (float) (ui.mx() - grabX);
                panY = (float) (ui.my() - grabY);
            }
        }
        panX = Math.max(-tw * zoom + 30, Math.min(w - 30, panX));
        panY = Math.max(-th * zoom + 30, Math.min(h - 30, panY));
        if (ui.drawing()) {
            ui.box(x, y, w, h, Ui.mix(Ui.SECTION, 0xFF000000, 0.25F), Ui.BORDER);
            ui.beginClip(x + 1, y + 1, w - 2, h - 2);
            int ox = Math.floorMod((int) panX, 11), oy = Math.floorMod((int) panY, 11);
            for (int gx = x + ox; gx < x + w; gx += 11)
                for (int gy = y + oy; gy < y + h; gy += 11) ui.rect(gx, gy, 1, 1, 0x1CFFFFFF);
            var m = ui.ctx.getMatrices();
            m.push();
            m.translate(x + panX, y + panY, 0);
            m.scale(zoom, zoom, 1F);
            float old = Ui.scale;
            Ui.scale = old * zoom;
            Ui t = new Ui(Ui.Mode.DRAW, ui.ctx, (int) Math.floor((ui.mx() - x - panX) / zoom), (int) Math.floor((ui.my() - y - panY) / zoom));
            t.limit((int) Math.floor(-panX / zoom), (int) Math.floor(-panY / zoom), (int) Math.ceil(w / zoom), (int) Math.ceil(h / zoom));
            lineasTree(t, root);
            nodos(t, root, pl, c);
            Ui.scale = old;
            m.pop();
            ui.endClip();
            if (t.tooltip() != null) ui.tooltipText(x, y, w, h, t.tooltip());
            ui.smallFit(x + 5, y + h - 9, w - 90, "Arrastra para moverla · rueda para acercar", Ui.TEXT_DIM);
        }
        // Botones de zoom
        int bx = x + w - 60, by = y + 4;
        if (ui.button(bx, by, 14, 13, "−", Ui.Style.NORMAL)) zoomAt(x + w / 2, y + h / 2, -1);
        if (ui.button(bx + 16, by, 14, 13, "+", Ui.Style.NORMAL)) zoomAt(x + w / 2, y + h / 2, 1);
        if (ui.button(bx + 32, by, 24, 13, "Ver", Ui.Style.NORMAL)) zoom = -1F;
        tip(ui, bx + 32, by, 24, 13, "Ver toda", "Ajusta la cadena entera a la ventana.");
        if (!ui.drawing() && !ui.consumed() && ui.hover(x, y, w, h)) {
            panning = true;
            grabX = ui.mx() - panX;
            grabY = ui.my() - panY;
            ui.consume();
        }
    }

    /** Rueda sobre la cadena: acerca o aleja hacia el ratón. */
    static boolean zoomAt(double mx, double my, double amount) {
        int[] r = canvas;
        if (r == null || zoom <= 0 || cz().cfg().step != 4 || tab != 2) return false;
        if (mx < r[0] || mx >= r[0] + r[2] || my < r[1] || my >= r[1] + r[3]) return false;
        float tx = (float) ((mx - r[0] - panX) / zoom), ty = (float) ((my - r[1] - panY) / zoom);
        float nz = Math.max(0.3F, Math.min(2F, zoom * (amount > 0 ? 1.15F : 1 / 1.15F)));
        panX = (float) (mx - r[0] - tx * nz);
        panY = (float) (my - r[1] - ty * nz);
        zoom = nz;
        return true;
    }
}
