package com.diosesmon.organizerpc.gui;

import com.diosesmon.organizerpc.OrganizerPCClient;
import com.diosesmon.organizerpc.update.Updater;
import net.minecraft.util.Identifier;

import java.util.List;

/**
 * Novedades tras actualizar (como en ChatUtilities): primero una ventana con el dibujo del mod que pregunta
 * si quieres ver lo nuevo y después un recorrido que enmarca cada sitio nuevo. Sale una vez por versión.
 */
final class NewsTour {
    /** frame: "breed" botón de crianza, "settings" botón de ajustes, null en el centro. */
    private record Step(String frame, String title, String text) {
    }

    private static final List<Step> STEPS = List.of(
            new Step(null, "Buscar por movimiento",
                    "Escribe un movimiento en Buscar, como pulso, o mov:pulso dragon. Se marcan los que lo tienen puesto "
                            + "o guardado en Cambiar Movimientos."),
            new Step("breed", "Tipo y estadísticas juntos",
                    "En Planificar crianza el tipo de crianza y las estadísticas son un solo paso. "
                            + "El número de IV sale de las que marcas. Cada crianza tiene una X para borrarla."),
            new Step(null, "Pasos a seguir",
                    "Ahora sale también dentro de la PC y puede ser más pequeña. Su X la oculta. "
                            + "Se vuelve a encender en Ajustes, Tamaños."),
            new Step("settings", "Tamaño de letra",
                    "En Ajustes, Tamaños arrastras la barra de la letra y ves debajo cómo queda. Lo que no cabe se encoge para caber."),
            new Step(null, "Eclosionar con un clic",
                    "El botón del nido junto a AFK eclosiona todos los huevos de tu equipo con un solo clic."),
            new Step(null, "Crías más seguras",
                    "Un Pokémon que ya tenías nunca cuenta como cría. Solo cuenta uno que llegó después de que sus padres "
                            + "se fueron a la guardería."),
            new Step(null, "Tus propios bordes",
                    "En Bordes, Mis bordes creas bordes con nombre, como Equipo 1. Pulsa Marcar y toca tus Pokémon para ponérselo."),
            new Step("settings", "Cajas de crianza",
                    "Ninguna caja se elige sola: en Ajustes, Cajas eliges las de cada crianza. En la barra de cajas "
                            + "llevan una franja del color de su crianza, y una caja de crianza no puede ser de captura."),
            new Step(null, "¡Eso es todo!",
                    "Disfruta lo nuevo. Si algo no te queda claro, pasa el ratón por encima de los botones."));

    private static final Identifier ICON = Identifier.of("organizerpc", "icon.png");
    private static final int BOX_W = 220;
    /** -1 la pregunta; 0..n-1 un paso del recorrido. */
    private static int step = -1;
    private static boolean closed;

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
        OrganizerPCClient.config().seenNews = "";
    }

    static void finish() {
        closed = true;
        step = -1;
        OrganizerPCClient.config().seenNews = Updater.currentVersion();
        OrganizerPCClient.saveConfig();
    }

    private static int[] target(OrganizerPanel p, Step s) {
        if (s.frame() == null) return null;
        int[] r = s.frame().equals("breed") ? p.rBreed : p.rSettings;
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
        int[] r = target(p, s);
        int dim = 0xA8000000;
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
        if (r == null) {
            bx = (p.vw - BOX_W) / 2;
            by = (p.vh - h) / 2;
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
