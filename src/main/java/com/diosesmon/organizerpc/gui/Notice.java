package com.diosesmon.organizerpc.gui;

/**
 * Cartel centrado con un aviso y el botón Entendido. Para lo que no puede pasar desapercibido, como Organizar PC
 * o Capturas sin nada que hacer: la línea de estado solo se ve con el panel derecho abierto.
 */
final class Notice {
    private static String title, text;
    private static int color;

    private Notice() {
    }

    static void show(String t, String body, int col) {
        title = t;
        text = body;
        color = col;
        PanelState.status(body, col);
    }

    static boolean showing() {
        return title != null;
    }

    static void close() {
        title = null;
        text = null;
    }

    static void layout(OrganizerPanel p, Ui ui) {
        if (title == null) return;
        if (ui.drawing()) ui.rect(0, 0, p.vw, p.vh, 0x88000000);
        int w = 230;
        int th = ui.wrappedHeight(w - 20, text);
        int h = 52 + th;
        int x = (p.vw - w) / 2, y = (p.vh - h) / 2;
        ui.panel(x, y, w, h);
        ui.round(x + 9, y + 9, 6, 6, color);
        ui.fit(x + 20, y + 8, w - 28, title, Ui.TEXT, false);
        ui.wrapped(x + 10, y + 22, w - 20, text, Ui.TEXT_DIM);
        if (ui.button(x + (w - 90) / 2, y + h - 24, 90, 16, "Entendido", Ui.Style.PRIMARY)) close();
        ui.consume();
    }
}
