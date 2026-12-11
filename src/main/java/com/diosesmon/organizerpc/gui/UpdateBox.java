package com.diosesmon.organizerpc.gui;

import com.diosesmon.organizerpc.update.Updater;
import net.minecraft.client.MinecraftClient;

import java.util.ArrayList;
import java.util.List;

/**
 * Botón de actualización a la izquierda de la foto del creador: solo una flecha. Un clic descarga la versión nueva;
 * al terminar, la flecha pasa a un recuadro con un visto y sale una tarjetita con lo que trae la actualización.
 * Solo se ve cuando hay una versión nueva (o ya descargada).
 */
final class UpdateBox {
    /** Lado en píxeles de pantalla, igual que la foto del creador. */
    private static final int PX = 34;
    /** Ancho de la tarjeta en unidades del organizador. */
    private static final int CARD_W = 180;
    private static boolean cardOpen, readySeen;

    private UpdateBox() {
    }

    private static boolean shown() {
        Updater.State st = Updater.state();
        return st == Updater.State.AVAILABLE || st == Updater.State.DOWNLOADING || st == Updater.State.READY
                || st == Updater.State.ERROR && !Updater.latestVersion().isEmpty();
    }

    /** {x, y, lado} del botón en unidades del organizador, o null si no hay sitio. */
    static int[] rect(OrganizerPanel p) {
        if (!shown() || !CreatorBox.visible(p)) return null;
        int[] c = CreatorBox.rect(p);
        int x = c[0] - c[2] - Math.max(1, Math.round(3F / gsk(p)));
        if (x < 1) return null;
        return new int[]{x, c[1], c[2], c[3]};
    }

    private static float gsk(OrganizerPanel p) {
        return (float) (MinecraftClient.getInstance().getWindow().getScaleFactor() * p.k);
    }

    /** Tarjeta: debajo del botón, alineada a su borde derecho y dentro de la pantalla. */
    private static int[] cardRect(OrganizerPanel p, Ui ui, int[] b) {
        int w = Math.min(CARD_W, p.vw - 6);
        List<String> lines = notes();
        int h = 32;
        for (String l : lines) h += ui.wrappedHeight(w - 20, l) + 2;
        if (!lines.isEmpty()) h += 12;
        int x = Math.max(3, Math.min(p.vw - w - 3, b[0] + b[2] - w));
        int y = b[1] + b[3] + 3;
        if (y + h > p.vh - 3) y = Math.max(3, p.vh - h - 3);
        return new int[]{x, y, w, h};
    }

    /** Novedades en puntos cortos (sin marcas de Markdown), como mucho 6. */
    private static List<String> notes() {
        List<String> out = new ArrayList<>();
        String n = Updater.notes();
        if (n == null) return out;
        for (String l : n.split("\\r?\\n")) {
            String t = l.trim().replaceFirst("^[#*\\-•\\s]+", "").replace("**", "").trim();
            if (t.isEmpty()) continue;
            out.add(t);
            if (out.size() >= 6) break;
        }
        return out;
    }

    static boolean in(OrganizerPanel p, double mx, double my) {
        int[] b = rect(p);
        if (b == null) return false;
        if (mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + b[3]) return true;
        if (!cardOpen) return false;
        int[] c = cardRect(p, new Ui(Ui.Mode.CLICK, null, 0, 0), b);
        return mx >= c[0] && mx < c[0] + c[2] && my >= c[1] && my < c[1] + c[3];
    }

    static void layout(OrganizerPanel p, Ui ui) {
        int[] b = rect(p);
        if (b == null) {
            cardOpen = false;
            return;
        }
        Updater.State st = Updater.state();
        // Al terminar la descarga la tarjeta sale sola una vez, con el visto y las novedades
        if (st == Updater.State.READY && !readySeen) {
            readySeen = true;
            cardOpen = true;
        }
        boolean hov = ui.hover(b[0], b[1], b[2], b[3]);
        if (ui.drawing()) draw(p, ui, b, st, hov);
        if (ui.area(b[0], b[1], b[2], b[3])) {
            if (st == Updater.State.AVAILABLE || st == Updater.State.ERROR) Updater.downloadAsync();
            else if (st == Updater.State.READY) cardOpen = !cardOpen;
        }
        if (cardOpen || hov) {
            card(p, ui, b, st);
        }
    }

    /** Flecha (o visto) en píxeles de pantalla, como la foto del creador. */
    private static void draw(OrganizerPanel p, Ui ui, int[] b, Updater.State st, boolean hov) {
        float g = gsk(p);
        var m = ui.ctx.getMatrices();
        m.push();
        m.scale(1F / g, 1F / g, 1F);
        m.translate(b[0] * g, b[1] * g, 0F);
        var c = ui.ctx;
        boolean ready = st == Updater.State.READY, err = st == Updater.State.ERROR;
        int accent = ready ? Ui.GREEN : err ? Ui.RED : Ui.GOLD;
        int border = hov ? Ui.BORDER_HOVER : Ui.alpha(accent, 0xC0);
        c.fill(1, 0, PX - 1, PX, border);
        c.fill(0, 1, PX, PX - 1, border);
        c.fill(1, 1, PX - 1, PX - 1, Ui.mix(Ui.BG | 0xFF000000, accent, hov ? 0.30F : 0.18F));
        c.fill(2, 2, PX - 2, 3, Ui.alpha(0xFFFFFFFF, 0x18));
        int col = 0xFFFFFFFF;
        if (ready) {
            // Visto
            for (int i = 0; i < 6; i++) c.fill(9 + i, 16 + i, 12 + i, 19 + i, col);
            for (int i = 0; i < 11; i++) c.fill(15 + i, 21 - i, 18 + i, 24 - i, col);
        } else {
            // Flecha hacia abajo; descargando, baja y sube un poco
            int dy = st == Updater.State.DOWNLOADING ? (int) ((System.currentTimeMillis() / 120) % 5) - 2 : 0;
            c.fill(15, 7 + dy, 19, 18 + dy, col);
            for (int i = 0; i < 7; i++) c.fill(10 + i, 15 + i + dy, 24 - i, 16 + i + dy, col);
            c.fill(9, 25, 25, 27, Ui.alpha(col, 0xB0));
        }
        // Punto que avisa de que hay algo nuevo
        if (st == Updater.State.AVAILABLE && (System.currentTimeMillis() / 600) % 2 == 0) {
            c.fill(PX - 8, 3, PX - 3, 8, Ui.GOLD);
        }
        m.pop();
    }

    private static void card(OrganizerPanel p, Ui ui, int[] b, Updater.State st) {
        int[] r = cardRect(p, ui, b);
        int x = r[0], y = r[1], w = r[2], h = r[3];
        String v = "v" + Updater.latestVersion();
        ui.panel(x, y, w, h);
        boolean ready = st == Updater.State.READY;
        int accent = ready ? Ui.GREEN : st == Updater.State.ERROR ? Ui.RED : Ui.GOLD;
        ui.rect(x + 1, y + 1, w - 2, 2, accent);
        String title = switch (st) {
            case READY -> v + " descargada";
            case DOWNLOADING -> "Descargando " + v;
            case ERROR -> "No se pudo descargar";
            default -> "Nueva versión " + v;
        };
        ui.fit(x + 8, y + 7, w - 26, title, Ui.TEXT, false);
        if (cardOpen) {
            if (ui.button(x + w - 16, y + 5, 12, 12, "", Ui.Style.GHOST)) cardOpen = false;
            ui.cross(x + w - 13, y + 8, 6, Ui.TEXT_DIM);
        }
        String sub = switch (st) {
            case READY -> "Se instala al cerrar el juego.";
            case DOWNLOADING -> "Un momento…";
            case ERROR -> "Pulsa la flecha para intentarlo otra vez.";
            default -> "Pulsa la flecha para descargarla.";
        };
        ui.smallFit(x + 8, y + 19, w - 16, sub, ready ? Ui.GREEN : Ui.TEXT_DIM);
        List<String> lines = notes();
        int ty = y + 31;
        if (!lines.isEmpty()) {
            ui.rect(x + 6, ty - 2, w - 12, 1, 0x26FFFFFF);
            ui.small(x + 8, ty + 2, "Novedades", Ui.TEXT_DIM);
            ty += 12;
            for (String l : lines) {
                ui.round(x + 9, ty + 3, 3, 3, accent);
                ty += ui.wrapped(x + 16, ty, w - 20, l, Ui.TEXT) + 2;
            }
        }
        if (!ui.drawing()) ui.consume();
    }
}
