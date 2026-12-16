package com.diosesmon.organizerpc.gui;

import com.diosesmon.organizerpc.OrganizerPCClient;
import com.diosesmon.organizerpc.cobblemon.CrianzaMod;
import com.diosesmon.organizerpc.crianza.CriaCfg;
import com.diosesmon.organizerpc.crianza.Crianzas;
import com.diosesmon.organizerpc.crianza.Especies;
import com.diosesmon.organizerpc.crianza.Stats;
import com.diosesmon.organizerpc.update.Updater;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * Novedades tras actualizar (como en ChatUtilities): primero una ventana con el dibujo del mod que pregunta
 * si quieres ver lo nuevo y después un recorrido que abre cada sitio nuevo y lo enmarca. Lo de crianza se enseña
 * con una crianza de ejemplo que se crea al empezar y se borra al terminar. Sale una vez por versión.
 */
final class NewsTour {
    /**
     * frame: qué se enmarca ("planner", "tabs", "grupo", "grid", "settings", "breed") o null en el centro.
     * open: qué se abre al llegar al paso ("planner", "settings:N" con la pestaña N, "pc").
     */
    private record Step(String open, String frame, String title, String text) {
    }

    private static final List<Step> STEPS = List.of(
            new Step("planner", "planner", "Una crianza de ejemplo",
                    "Esta crianza de Vulpix de Alola es solo para enseñarte lo nuevo. Se borra sola al terminar el recorrido."),
            new Step("planner", "planner", "Formas de Alola",
                    "Ahora puedes criar las formas de Alola hasta la 7.ª generación, como Vulpix, Meowth o Grimer de Alola. "
                            + "Nunca se mezclan con la forma normal."),
            new Step("planner", "grupo", "Solo su grupo huevo",
                    "Con Sí, la crianza solo usa Pokémon que comparten un grupo huevo con el tuyo, sin puentes. Con No, cualquiera que sirva."),
            new Step("planner", "tabs", "Ordena tus crianzas",
                    "Arrastra las pestañas de arriba para cambiar el orden. La de la izquierda tiene prioridad al repartir tus breeders."),
            new Step("planner", "planner", "Elegir otra vez cuida tus Pokémon",
                    "Un Pokémon nunca va en un paso donde pierda dos o más 31: un 4x31 no va como 2x31. Y la cadena usa los 0 lo menos posible."),
            new Step("planner", "planner", "Sexos al nacer",
                    "Al buscar un Pokémon ves si nace solo macho, solo hembra o qué tanto de cada uno. En Parejas, qué tan fácil sale el sexo pedido."),
            new Step("pc", "grid", "El sexo en la PC",
                    "Junto a la marca L1, L2 de cada Pokémon de una pareja sale el sexo que debe tener al criar, sin pasar el ratón."),
            new Step("pc", null, "Pasos a seguir",
                    "En la PC solo salen las parejas que llevas en el equipo, primero la que llevas entera, abajo a la derecha. "
                            + "Su X la cierra solo en la PC; la pestaña Pasos a seguir la vuelve a abrir."),
            new Step("settings:" + SettingsWindow.TAB_BOXES, null, "Mover todas las crianzas",
                    "En Ajustes, Cajas, con Todas, eliges cajas para llevar todas tus crianzas juntas, en orden. Pueden ser cajas de otra crianza, "
                            + "nunca de una categoría, de captura o bloqueada."),
            new Step("settings:" + SettingsWindow.TAB_SIZES, null, "Letra de 1 en 1",
                    "En Ajustes, Tamaños, la barra de la letra ahora va de 1 % en 1 %."),
            new Step("pc", null, "Crianza lista",
                    "Cuando nace tu Pokémon final sale un cartel con confeti y la crianza se borra sola."),
            new Step("pc", null, "¡Eso es todo!",
                    "Disfruta lo nuevo. Si algo no te queda claro, pasa el ratón por encima de los botones."));

    private static final Identifier ICON = Identifier.of("organizerpc", "icon.png");
    private static final int BOX_W = 220;
    static final String DEMO = "demo-novedades";
    /** -1 la pregunta; 0..n-1 un paso del recorrido. */
    private static int step = -1;
    private static boolean closed;
    /** La crianza que tenías abierta antes del ejemplo. */
    private static String antes;
    private static int abierto = -2;

    private NewsTour() {
    }

    /** Una vez por versión, y nunca encima del tutorial de la primera vez. */
    static boolean showing() {
        var c = OrganizerPCClient.config();
        return !closed && c.tutorialDone && PanelState.tutorialStep < 0 && !Updater.currentVersion().equals(c.seenNews);
    }

    /** Botón Novedades de Ajustes: el recorrido otra vez, desde la pregunta. */
    static void open() {
        closed = false;
        step = -1;
        abierto = -2;
        OrganizerPCClient.config().seenNews = "";
    }

    static void finish() {
        closed = true;
        step = -1;
        abierto = -2;
        quitarDemo();
        PanelState.plannerOpen = false;
        PanelState.settingsOpen = false;
        OrganizerPCClient.config().seenNews = Updater.currentVersion();
        OrganizerPCClient.saveConfig();
    }

    // ------------------------------------------------------------------ crianza de ejemplo

    private static void ponerDemo() {
        Crianzas z = CrianzaMod.cz();
        if (z.cfg(DEMO) != null) {
            z.slot = DEMO;
            return;
        }
        antes = z.slot;
        CriaCfg c = new CriaCfg();
        c.id = DEMO;
        c.spId = Especies.deAlola(37);
        c.spName = Especies.name(c.spId);
        c.val = new Integer[6];
        c.val[Stats.PS] = 31;
        c.val[Stats.DEF] = 31;
        c.val[Stats.VEL] = 31;
        c.n = 3;
        c.spStat = Stats.VEL;
        c.spMas = new ArrayList<>();
        c.step = 4;
        c.reach = 4;
        c.normalize();
        // Si ya tienes 8, el ejemplo no entra: se enseña con la tuya
        if (z.slots.size() >= Crianzas.MAX_SLOTS) return;
        z.slots.add(c);
        z.slot = DEMO;
        PlannerWindow.picking = false;
        PlannerWindow.tab = 0;
    }

    private static void quitarDemo() {
        Crianzas z = CrianzaMod.cz();
        CriaCfg c = z.cfg(DEMO);
        if (c == null) return;
        z.planes.remove(DEMO);
        z.slots.remove(c);
        if (z.slots.isEmpty()) {
            CriaCfg n = new CriaCfg();
            n.id = "a";
            z.slots.add(n);
        }
        z.slot = antes != null && z.cfg(antes) != null ? antes : z.slots.get(0).id;
        PlannerWindow.picking = z.cfg().spName.isBlank();
        CrianzaMod.save();
    }

    /** Al llegar a un paso: abre lo que enseña. */
    private static void abrir(Step s) {
        if (abierto == step) return;
        abierto = step;
        String o = s.open();
        if (o.equals("planner")) {
            ponerDemo();
            PanelState.settingsOpen = false;
            PanelState.plannerOpen = true;
            PlannerWindow.picking = false;
        } else if (o.startsWith("settings:")) {
            PanelState.plannerOpen = false;
            PanelState.settingsOpen = true;
            PanelState.breedOnly = false;
            PanelState.settingsTab = Integer.parseInt(o.substring(9));
        } else {
            PanelState.plannerOpen = false;
            PanelState.settingsOpen = false;
        }
    }

    private static int[] target(OrganizerPanel p, Step s) {
        if (s.frame() == null) return null;
        int[] r = switch (s.frame()) {
            case "planner" -> PlannerWindow.rect(p);
            case "tabs" -> PlannerWindow.rTabs;
            case "grupo" -> PlannerWindow.rGrupo;
            case "grid" -> p.gridRect();
            case "breed" -> p.rBreed;
            default -> p.rSettings;
        };
        return r == null || r[2] <= 0 ? null : r;
    }

    static void layout(OrganizerPanel p, Ui ui) {
        if (step < 0) ask(p, ui);
        else walk(p, ui);
        ui.consume();
    }

    private static void ask(OrganizerPanel p, Ui ui) {
        ui.rect(0, 0, p.vw, p.vh, 0xB0000000);
        int w = 240, h = 150, x = (p.vw - w) / 2, y = (p.vh - h) / 2;
        ui.box(x, y, w, h, Ui.alpha(Ui.BG, 0xF6), Ui.THEME);
        int f = 60, fx = x + (w - f) / 2, fy = y + 10;
        ui.box(fx, fy, f, f, 0x70000000, Ui.alpha(Ui.THEME, 0x99));
        if (ui.drawing()) ui.ctx.drawTexture(ICON, fx + 6, fy + 6, 48, 48, 0, 0, 256, 256, 256, 256);
        ui.textCenter(x + w / 2, fy + f + 9, "¡OrganizerPC se actualizó!", Ui.THEME);
        ui.textCenter(x + w / 2, fy + f + 22, "Versión " + Updater.currentVersion() + " · ¿Quieres ver lo nuevo?", Ui.TEXT);
        if (ui.button(x + w / 2 - 88, y + h - 24, 84, 16, "Ahora no", Ui.Style.NORMAL)) finish();
        else if (ui.button(x + w / 2 + 4, y + h - 24, 84, 16, "Sí, muéstrame", Ui.Style.PRIMARY)) step = 0;
    }

    private static void walk(OrganizerPanel p, Ui ui) {
        Step s = STEPS.get(step);
        abrir(s);
        int[] r = target(p, s);
        // Con una ventana abierta se ve entera, un poco apagada; si no, se oscurece todo menos lo enmarcado
        int dim = s.open().equals("pc") ? 0xA8000000 : 0x50000000;
        if (r == null) ui.rect(0, 0, p.vw, p.vh, dim);
        else {
            int pd = 3, x0 = r[0] - pd, y0 = r[1] - pd, x1 = r[0] + r[2] + pd, y1 = r[1] + r[3] + pd;
            ui.rect(0, 0, p.vw, y0, dim);
            ui.rect(0, y1, p.vw, p.vh - y1, dim);
            ui.rect(0, y0, x0, y1 - y0, dim);
            ui.rect(x1, y0, p.vw - x1, y1 - y0, dim);
            long t = System.currentTimeMillis() % 1200;
            int a = 0x90 + (int) (0x6F * Math.abs(600 - t) / 600);
            ui.roundBorder(x0, y0, x1 - x0, y1 - y0, Ui.alpha(Ui.THEME, a));
        }
        int th = ui.wrappedHeight(BOX_W - 16, s.text());
        int h = 30 + th + 26, bx, by;
        boolean grande = r != null && r[3] > p.vh / 2;
        if (r == null || grande) {
            // Encima de una ventana: abajo del todo para no taparla
            bx = (p.vw - BOX_W) / 2;
            by = r == null && s.open().equals("pc") ? (p.vh - h) / 2 : p.vh - h - 4;
        } else if (r[1] + r[3] + 10 + h <= p.vh) {
            bx = r[0] + r[2] / 2 - BOX_W / 2;
            by = r[1] + r[3] + 10;
        } else {
            bx = r[0] + r[2] / 2 - BOX_W / 2;
            by = r[1] - 10 - h;
        }
        bx = Math.max(4, Math.min(bx, p.vw - BOX_W - 4));
        by = Math.max(4, Math.min(by, p.vh - h - 4));
        ui.box(bx, by, BOX_W, h, Ui.alpha(Ui.BG, 0xF6), Ui.THEME);
        ui.text(bx + 8, by + 6, "Novedades " + Updater.currentVersion() + " · " + (step + 1) + "/" + STEPS.size(), Ui.TEXT_DIM);
        ui.text(bx + 8, by + 17, s.title(), Ui.THEME);
        ui.wrapped(bx + 8, by + 30, BOX_W - 16, s.text(), Ui.TEXT);
        boolean last = step == STEPS.size() - 1;
        int ry = by + h - 20;
        if (ui.button(bx + BOX_W - 74, ry, 66, 14, last ? "Terminar" : "Siguiente", Ui.Style.PRIMARY)) {
            if (last) finish();
            else step++;
            return;
        }
        if (step > 0 && ui.button(bx + BOX_W - 128, ry, 50, 14, "Atrás", Ui.Style.NORMAL)) {
            step--;
            return;
        }
        if (!last && ui.button(bx + 8, ry, 50, 14, "Saltar", Ui.Style.NORMAL)) finish();
    }
}
