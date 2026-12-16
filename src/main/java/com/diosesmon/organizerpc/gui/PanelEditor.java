package com.diosesmon.organizerpc.gui;

import com.diosesmon.organizerpc.OrganizerPCClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Mover paneles: la barra de arriba y Pasos a seguir se arrastran sobre una cuadrícula y cambian de tamaño
 * con su tirador. Van libres; con Shift se pegan a la cuadrícula, a los bordes de la pantalla, a la PC y al otro panel.
 * La PC de Cobblemon, el panel derecho y las ventanas no se mueven.
 */
final class PanelEditor {
    static final String TOP = "top", SIDE = "side", STEPS = "steps", STEPS_PC = "stepsPc";
    private static final int GRID = 8, SNAP = 5, HANDLE = 7;
    static boolean active;
    private static String drag;
    /** true: se está cambiando el tamaño, no moviendo. */
    private static boolean resize;
    /** Arrastrando el tirador de la esquina de la barra de arriba: su escala. */
    private static boolean scaling;
    private static int grabX, grabY;
    /** Guías de imán que se ven mientras arrastras (-1 = ninguna). */
    private static int guideX = -1, guideY = -1;

    private PanelEditor() {
    }

    private record Box(String id, String name, int[] r) {
    }

    static void open() {
        active = true;
        drag = null;
        PanelState.plannerOpen = false;
        PanelState.status("Arrastra los paneles o su tirador. Shift: se pega a la cuadrícula. Esc o Listo para terminar.", Ui.TEXT_DIM);
    }

    static void close() {
        active = false;
        drag = null;
        OrganizerPCClient.saveConfig();
    }

    static int[] offset(String id) {
        int[] o = OrganizerPCClient.config().panelOffsets.get(id);
        return o == null || o.length < 2 ? new int[]{0, 0} : o;
    }

    private static List<Box> boxes(OrganizerPanel p) {
        List<Box> l = new ArrayList<>();
        l.add(new Box(TOP, "Barra de arriba", p.topRect()));
        l.add(new Box(STEPS, "Pasos fuera", stepsRect(p)));
        l.add(new Box(STEPS_PC, "Pasos en la PC", StepsHud.editorRect(p, true)));
        return l;
    }

    /** Rectángulo de Pasos a seguir con el tamaño que tendrá mientras juegas. */
    static int[] stepsRect(OrganizerPanel p) {
        return StepsHud.editorRect(p);
    }

    private static int[] pcRect(OrganizerPanel p) {
        return new int[]{p.pcLeft, p.pcTop, p.pcRight - p.pcLeft, p.pcBottom() - p.pcTop};
    }

    /** Tirador de tamaño: a la derecha en la barra (ancho) y en la esquina en los pasos (escala). */
    private static int[] handle(Box b) {
        int[] r = b.r();
        if (b.id().equals(TOP)) return new int[]{r[0] + r[2] - HANDLE / 2 - 1, r[1] + r[3] / 2 - HANDLE, HANDLE, HANDLE * 2};
        return new int[]{r[0] + r[2] - HANDLE, r[1] + r[3] - HANDLE, HANDLE, HANDLE};
    }

    /** Tirador de la esquina de la barra de arriba: más grande o más pequeña, a tu gusto. */
    private static int[] corner(Box b) {
        int[] r = b.r();
        return new int[]{r[0] + r[2] - HANDLE, r[1] + r[3] - HANDLE, HANDLE, HANDLE};
    }

    /** Imán en un eje: devuelve la posición pegada y la línea de la guía (o -1). */
    private static int[] snap(int v, int size, int max, List<int[]> others, boolean xAxis) {
        List<Integer> lines = new ArrayList<>(List.of(0, max));
        for (int[] o : others) {
            int a = xAxis ? o[0] : o[1], s = xAxis ? o[2] : o[3];
            lines.add(a);
            lines.add(a + s);
            lines.add(a + s / 2);
        }
        int best = v, bestD = SNAP + 1, guide = -1;
        for (int ln : lines) {
            int d1 = Math.abs(v - ln), d2 = Math.abs(v + size - ln);
            if (d1 < bestD) {
                bestD = d1;
                best = ln;
                guide = ln;
            }
            if (d2 < bestD) {
                bestD = d2;
                best = ln - size;
                guide = ln;
            }
        }
        if (guide >= 0) return new int[]{best, guide};
        return new int[]{Math.round(v / (float) GRID) * GRID, -1};
    }

    /** Mientras arrastras: mueve el panel o cambia su tamaño con el ratón. */
    static void update(OrganizerPanel p, int mx, int my) {
        if (drag == null) return;
        long win = MinecraftClient.getInstance().getWindow().getHandle();
        if (GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_LEFT) != GLFW.GLFW_PRESS) {
            drag = null;
            guideX = guideY = -1;
            OrganizerPCClient.saveConfig();
            return;
        }
        Box me = null;
        List<int[]> others = new ArrayList<>();
        others.add(pcRect(p));
        for (Box b : boxes(p)) {
            if (b.id().equals(drag)) me = b;
            else others.add(b.r());
        }
        if (me == null) return;
        var cfg = OrganizerPCClient.config();
        // Libre a tu gusto; con Shift se pega a la cuadrícula y a los bordes
        boolean free = !Screen.hasShiftDown();
        guideX = guideY = -1;
        if (scaling) {
            // Crece desde abajo al centro: el borde derecho marca la escala
            float half = p.tbW / 2F;
            float t = (mx - p.tax()) / half;
            if (!free) t = Math.round(t * 20F) / 20F;
            cfg.topScale = Math.max(0.5F, Math.min(2.5F, t));
            return;
        }
        if (resize) {
            int[] r = me.r();
            if (drag.equals(TOP)) {
                int w = Math.round((mx - r[0]) / p.ts());
                if (!free) w = Math.round(w / (float) GRID) * GRID;
                cfg.topWidth = Math.max(OrganizerPanel.TOP_MIN_W, Math.min(p.vw - 4, w));
                guideX = mx;
            } else if (drag.equals(STEPS_PC)) {
                float s = (mx - r[0]) * p.k / StepsHud.W / StepsHud.pcBase();
                if (!free) s = Math.round(s * 20F) / 20F;
                cfg.stepsPcScale = Math.max(0.3F, Math.min(1.6F, s));
            } else {
                float s = (mx - r[0]) * p.k / StepsHud.W / StepsHud.guiFactor();
                if (!free) s = Math.round(s * 20F) / 20F;
                cfg.stepsScale = Math.max(0.3F, Math.min(1.6F, s));
            }
            return;
        }
        int w = me.r()[2], h = me.r()[3];
        int x = mx - grabX, y = my - grabY;
        if (!free) {
            int[] sx = snap(x, w, p.vw, others, true), sy = snap(y, h, p.vh, others, false);
            x = sx[0];
            y = sy[0];
            guideX = sx[1];
            guideY = sy[1];
        }
        x = Math.max(0, Math.min(p.vw - w, x));
        y = Math.max(0, Math.min(p.vh - Math.min(h, 40), y));
        if (drag.equals(STEPS)) {
            cfg.stepsX = x / (float) p.vw;
            cfg.stepsY = y / (float) p.vh;
        } else if (drag.equals(STEPS_PC)) {
            cfg.stepsPcX = x / (float) p.vw;
            cfg.stepsPcY = y / (float) p.vh;
        } else {
            int[] o = offset(drag);
            cfg.panelOffsets.put(drag, new int[]{o[0] + x - me.r()[0], o[1] + y - me.r()[1]});
        }
    }

    private static int[] bar(OrganizerPanel p) {
        int w = 220, h = 38;
        int[] pc = pcRect(p);
        return new int[]{pc[0] + pc[2] / 2 - w / 2, pc[1] + pc[3] / 2 - h / 2, w, h};
    }

    static void layout(OrganizerPanel p, Ui ui) {
        if (ui.drawing()) {
            ui.rect(0, 0, p.vw, p.vh, 0x66000000);
            // Cuadrícula para colocar los paneles
            for (int gx = 0; gx < p.vw; gx += GRID) ui.rect(gx, 0, 1, p.vh, gx % (GRID * 4) == 0 ? 0x24FFFFFF : 0x10FFFFFF);
            for (int gy = 0; gy < p.vh; gy += GRID) ui.rect(0, gy, p.vw, 1, gy % (GRID * 4) == 0 ? 0x24FFFFFF : 0x10FFFFFF);
        }
        for (Box b : boxes(p)) {
            int[] r = b.r(), hd = handle(b);
            boolean on = b.id().equals(drag), hov = ui.hover(r[0], r[1], r[2], r[3]);
            if (ui.drawing()) {
                if (b.id().equals(STEPS)) StepsHud.drawEditor(ui, p, false);
                if (b.id().equals(STEPS_PC)) StepsHud.drawEditor(ui, p, true);
                ui.rect(r[0], r[1], r[2], r[3], Ui.alpha(Ui.THEME, on ? 0x40 : hov ? 0x28 : 0x14));
                ui.border(r[0], r[1], r[2], r[3], on || hov ? Ui.THEME : Ui.alpha(Ui.THEME, 0xB0));
                String t = b.name() + (b.id().equals(STEPS) ? " · " + Math.round(StepsHud.userScale() * 100) + "%"
                        : b.id().equals(STEPS_PC) ? " · " + Math.round(StepsHud.pcUserScale() * 100) + "%"
                        : " · " + Math.round(p.ts() * 100) + "%");
                int tw = ui.width(t) + 10;
                int cx = r[0] + r[2] / 2;
                int cy = r[1] + Math.min(r[3] / 2 - 6, 20);
                ui.box(cx - tw / 2, cy, tw, 13, Ui.BG, Ui.THEME);
                ui.textCenter(cx + 1, cy + 3, t, Ui.TEXT);
                boolean hh = ui.hover(hd[0], hd[1], hd[2], hd[3]) || (on && resize);
                ui.rect(hd[0], hd[1], hd[2], hd[3], hh ? Ui.GOLD : Ui.THEME);
                ui.border(hd[0], hd[1], hd[2], hd[3], 0xFF000000);
            }
            ui.tooltip(hd[0], hd[1], hd[2], hd[3], b.id().equals(TOP) ? "§eAncho" : "§eCambiar tamaño",
                    b.id().equals(TOP) ? "§7Arrastra para hacer la barra más ancha o estrecha." : "§7Arrastra para hacer los pasos más grandes o pequeños.");
            if (b.id().equals(TOP)) {
                int[] cr = corner(b);
                if (ui.drawing()) {
                    boolean ch = ui.hover(cr[0], cr[1], cr[2], cr[3]) || (on && scaling);
                    ui.rect(cr[0], cr[1], cr[2], cr[3], ch ? Ui.GOLD : Ui.THEME);
                    ui.border(cr[0], cr[1], cr[2], cr[3], 0xFF000000);
                }
                ui.tooltip(cr[0], cr[1], cr[2], cr[3], "§eCambiar tamaño", "§7Arrastra para hacer la barra", "§7más grande o más pequeña.");
            }
        }
        if (ui.drawing()) {
            if (guideX >= 0) ui.rect(guideX, 0, 1, p.vh, Ui.alpha(Ui.GOLD, 0xC0));
            if (guideY >= 0) ui.rect(0, guideY, p.vw, 1, Ui.alpha(Ui.GOLD, 0xC0));
        }
        int[] b = bar(p);
        ui.panel(b[0], b[1], b[2], b[3]);
        ui.text(b[0] + 6, b[1] + 5, "Mover paneles", Ui.TEXT);
        ui.tooltip(b[0], b[1], b[2], 14, "§eMover paneles", "§7Arrastra cada panel donde quieras;", "§7con su tirador cambias el tamaño.", "§7Va libre, donde quieras.", "§7Con §fShift§7 se pega a la cuadrícula y a los bordes.");
        int bw = (b[2] - 16) / 2;
        if (ui.button(b[0] + 6, b[1] + 18, bw, 15, "Restablecer", Ui.Style.NORMAL)) {
            var cfg = OrganizerPCClient.config();
            cfg.panelOffsets.clear();
            cfg.stepsX = cfg.stepsY = -1F;
            cfg.stepsScale = 1F;
            cfg.stepsPcX = cfg.stepsPcY = -1F;
            cfg.stepsPcScale = 1F;
            cfg.topWidth = 0;
            cfg.topScale = 1F;
            OrganizerPCClient.saveConfig();
            return;
        }
        ui.tooltip(b[0] + 6, b[1] + 18, bw, 15, "§eRestablecer", "§7Vuelve todo a su sitio y tamaño de siempre.");
        if (ui.button(b[0] + 10 + bw, b[1] + 18, bw, 15, "Listo", Ui.Style.PRIMARY)) {
            close();
            return;
        }
        // Empezar a arrastrar: primero los tiradores, después los paneles (los pasos van encima)
        if (!ui.drawing() && !ui.consumed()) {
            List<Box> l = boxes(p);
            scaling = false;
            for (int i = l.size() - 1; i >= 0 && drag == null; i--) {
                if (!l.get(i).id().equals(TOP)) continue;
                int[] cr = corner(l.get(i));
                if (ui.hover(cr[0], cr[1], cr[2], cr[3])) {
                    drag = TOP;
                    scaling = true;
                    resize = false;
                }
            }
            for (int i = l.size() - 1; i >= 0 && drag == null; i--) {
                int[] hd = handle(l.get(i));
                if (ui.hover(hd[0], hd[1], hd[2], hd[3])) {
                    drag = l.get(i).id();
                    resize = true;
                }
            }
            for (int i = l.size() - 1; i >= 0 && drag == null; i--) {
                int[] r = l.get(i).r();
                if (ui.hover(r[0], r[1], r[2], r[3])) {
                    drag = l.get(i).id();
                    resize = false;
                    scaling = false;
                    grabX = ui.mx() - r[0];
                    grabY = ui.my() - r[1];
                }
            }
        }
    }
}
