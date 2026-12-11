package com.diosesmon.organizerpc.gui;

import com.cobblemon.mod.common.pokemon.Pokemon;
import com.diosesmon.organizerpc.OrganizerPCClient;
import com.diosesmon.organizerpc.cobblemon.SpeciesTraits;
import com.diosesmon.organizerpc.core.Category;
import com.diosesmon.organizerpc.core.MarkBorder;
import com.diosesmon.organizerpc.core.OrganizerConfig;
import com.diosesmon.organizerpc.core.UltraRare;
import net.minecraft.client.gui.DrawContext;

/**
 * Bordes visuales en las casillas de la PC: legendarios (borde dorado con estrella), shinys (borde arcoíris que
 * se mueve) y muy raros (borde morado). Se eligen en la ventanita del botón de bordes, junto a la barra de cajas.
 */
final class Borders {
    static final int GOLD = 0xFFFFC83D, PURPLE = 0xFFB57BFF;

    private Borders() {
    }

    static boolean any(OrganizerConfig c) {
        if (c.borderLegend || c.borderShiny || c.borderUltra) return true;
        for (MarkBorder mb : c.markBorders) if (mb.on && !mb.members.isEmpty()) return true;
        return false;
    }

    /** Borde propio en marcado: tocar Pokémon los pone o los quita. null = ninguno. */
    static String picking;
    /** Borde al que se le cambia el nombre con el campo de abajo. null = el campo crea uno nuevo. */
    static String renaming;
    private static String armedDelete;
    private static long armedAt;

    static MarkBorder find(OrganizerConfig c, String id) {
        if (id == null) return null;
        for (MarkBorder mb : c.markBorders) if (mb.id.equals(id)) return mb;
        return null;
    }

    /** Pone o quita un Pokémon del borde en marcado. */
    static void toggle(OrganizerConfig c, java.util.UUID u) {
        MarkBorder mb = find(c, picking);
        if (mb == null) {
            picking = null;
            return;
        }
        if (!mb.members.remove(u)) mb.members.add(u);
        Ui.click();
        OrganizerPCClient.saveConfig();
    }

    /** Fila de arriba mientras marcas Pokémon para un borde propio. */
    static void row(OrganizerPanel p, Ui ui, int x, int y, int w) {
        MarkBorder mb = find(p.cfg(), picking);
        if (mb == null) {
            picking = null;
            return;
        }
        ui.roundBorder(x, y + 3, 11, 11, mb.color);
        ui.roundBorder(x + 1, y + 4, 9, 9, Ui.alpha(mb.color, 0x80));
        int n = mb.members.size();
        ui.textTrim(x + 15, y + 5, w - 80, "Toca tus Pokémon para " + mb.name + " · " + n + " Pokémon", Ui.TEXT);
        if (ui.button(x + w - 60, y, 60, 18, "Listo", Ui.Style.PRIMARY)) picking = null;
        ui.tooltip(x + w - 60, y, 60, 18, "Terminar de marcar.");
    }

    /** Borde de una casilla (coordenadas reales de la PC). */
    static void slot(Ui ui, DrawContext ctx, int x, int y, int size, Pokemon mon, OrganizerConfig c) {
        boolean shiny = c.borderShiny && mon.getShiny();
        boolean legend = c.borderLegend && SpeciesTraits.legendary(mon);
        boolean ultra = c.borderUltra && !legend && UltraRare.is(mon.getSpecies().getNationalPokedexNumber());
        // Bordes propios: uno dentro de otro si el Pokémon está en varios, con un puntito de su color abajo
        int k = 0;
        for (MarkBorder mb : c.markBorders) {
            if (!mb.on || !mb.members.contains(mon.getUuid())) continue;
            int in = k * 2;
            ui.roundBorder(x + in, y + in, size - 2 * in, size - 2 * in, mb.color);
            ui.roundBorder(x + in + 1, y + in + 1, size - 2 * in - 2, size - 2 * in - 2, Ui.alpha(mb.color, 0x70));
            ctx.fill(x + 2 + k * 4, y + size - 5, x + 5 + k * 4, y + size - 2, mb.color);
            if (++k >= 4) break;
        }
        if (shiny) rainbow(ctx, x, y, size);
        int in = shiny ? 2 : 0;
        if (legend) {
            ui.roundBorder(x + in, y + in, size - 2 * in, size - 2 * in, GOLD);
            ui.roundBorder(x + in + 1, y + in + 1, size - 2 * in - 2, size - 2 * in - 2, Ui.alpha(GOLD, 0x80));
            star(ctx, x + size - 9, y + 1, GOLD);
        } else if (ultra) {
            ui.roundBorder(x + in, y + in, size - 2 * in, size - 2 * in, PURPLE);
            ui.roundBorder(x + in + 1, y + in + 1, size - 2 * in - 2, size - 2 * in - 2, Ui.alpha(PURPLE, 0x70));
            ctx.fill(x + size - 5, y + 2, x + size - 3, y + 4, PURPLE);
        }
    }

    /** Borde de 2 píxeles que cambia de color a lo largo y se va moviendo (efecto tornasol). */
    static void rainbow(DrawContext ctx, int x, int y, int size) {
        float t = (System.currentTimeMillis() % 3000L) / 3000F;
        int n = (size - 1) * 4;
        for (int i = 0; i < n; i += 2) {
            int px, py;
            if (i < size - 1) { px = x + i; py = y; }
            else if (i < 2 * (size - 1)) { px = x + size - 1; py = y + i - (size - 1); }
            else if (i < 3 * (size - 1)) { px = x + size - 1 - (i - 2 * (size - 1)); py = y + size - 1; }
            else { px = x; py = y + size - 1 - (i - 3 * (size - 1)); }
            int col = 0xFF000000 | java.awt.Color.HSBtoRGB((i / (float) n + t) % 1F, 0.75F, 1F);
            // 2x2 hacia dentro: el borde se ve grueso y sigue el contorno
            int ix = px == x ? px : px >= x + size - 1 ? px - 1 : px;
            int iy = py == y ? py : py >= y + size - 1 ? py - 1 : py;
            ctx.fill(ix, iy, ix + 2, iy + 2, col);
        }
    }

    /** Estrellita en la esquina (con sombra para que se lea sobre cualquier Pokémon). */
    static void star(DrawContext ctx, int x, int y, int color) {
        var tr = net.minecraft.client.MinecraftClient.getInstance().textRenderer;
        ctx.getMatrices().push();
        ctx.getMatrices().translate(x, y, 0);
        ctx.getMatrices().scale(0.85F, 0.85F, 1F);
        ctx.drawText(tr, "★", 0, 0, color, true);
        ctx.getMatrices().pop();
    }

    // ------------------------------------------------------------------ ventanita

    static final int POP_W = 200;

    static int popH(OrganizerConfig c) {
        return 83 + 18 + c.markBorders.size() * 19 + 24;
    }

    static int[] popupRect(OrganizerPanel p) {
        int[] b = p.rPairs == null ? new int[]{p.tbX + 5, p.stripY, 16, 16} : p.rPairs;
        int h = popH(p.cfg());
        int x = Math.max(2, Math.min(p.vw - POP_W - 2, b[0]));
        int y = b[1] + b[3] + 3;
        if (y + h > p.vh - 2) y = Math.max(2, p.vh - h - 2);
        return new int[]{x, y, POP_W, h};
    }

    static boolean inPopup(OrganizerPanel p, double mx, double my) {
        if (!PanelState.bordersOpen) return false;
        int[] r = popupRect(p);
        return mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3];
    }

    static void popup(OrganizerPanel p, Ui ui) {
        OrganizerConfig c = p.cfg();
        int[] r = popupRect(p);
        int x = r[0], y = r[1], w = r[2], h = r[3];
        ui.panel(x, y, w, h);
        ui.icon(Icons.BORDERS, x + 5, y + 4, 11);
        ui.text(x + 19, y + 6, "Bordes", Ui.TEXT);
        if (ui.button(x + w - 16, y + 4, 12, 12, "", Ui.Style.GHOST)) PanelState.bordersOpen = false;
        ui.cross(x + w - 13, y + 7, 6, Ui.TEXT_DIM);
        ui.rect(x + 4, y + 18, w - 8, 1, 0x26FFFFFF);
        int lx = x + 6, iw = w - 12, ry = y + 23;
        if (row(ui, lx, ry, iw, "Legendarios", c.borderLegend, GOLD, "Borde dorado con estrella.", "Legendarios y míticos.")) c.borderLegend = !c.borderLegend;
        ry += 20;
        if (row(ui, lx, ry, iw, "Shinys", c.borderShiny, 0, "Borde arcoíris que se mueve.")) c.borderShiny = !c.borderShiny;
        ry += 20;
        if (row(ui, lx, ry, iw, "Muy raros", c.borderUltra, PURPLE, "Borde morado: tienen alguna aparición", "Muy raro: iniciales, fósiles, Larvitar…")) c.borderUltra = !c.borderUltra;
        ry += 22;
        ui.rect(x + 4, ry - 3, w - 8, 1, 0x26FFFFFF);
        ui.text(lx, ry + 2, "Mis bordes", Ui.TEXT);
        ui.tooltip(lx, ry, iw, 12, "Bordes con el nombre que quieras,", "por ejemplo Equipo 1 y Equipo 2.", "",
                "Crea uno abajo, pulsa Marcar", "y toca tus Pokémon en la PC.");
        ry += 15;
        long now = System.currentTimeMillis();
        for (MarkBorder mb : new java.util.ArrayList<>(c.markBorders)) {
            // Color: cada clic pasa al siguiente
            if (ui.drawing()) {
                ui.roundBorder(lx, ry, 16, 16, mb.color);
                ui.roundBorder(lx + 1, ry + 1, 14, 14, Ui.alpha(mb.color, 0x80));
            }
            if (ui.area(lx, ry, 16, 16)) {
                int i = 0;
                for (int j = 0; j < Category.PALETTE.length; j++) if (Category.PALETTE[j] == mb.color) i = j + 1;
                mb.color = Category.PALETTE[i % Category.PALETTE.length];
                OrganizerPCClient.saveConfig();
            }
            ui.tooltip(lx, ry, 16, 16, "Cambiar color");
            int bx = lx + iw - 14, mw = 44;
            int tw = iw - 20 - 14 - 3 - mw - 3 - 14 - 3;
            if (ui.toggleButton(lx + 20, ry, tw, 16, mb.name + ": " + (mb.on ? "Sí" : "No"), mb.on)) {
                mb.on = !mb.on;
                OrganizerPCClient.saveConfig();
            }
            ui.tooltip(lx + 20, ry, tw, 16, mb.name, mb.members.size() + " Pokémon marcados.", "", "Sí: se ve el borde en la PC.", "No: se guarda pero no se ve.");
            int ex = lx + 20 + tw + 3;
            boolean ren = mb.id.equals(renaming);
            if (ui.button(ex, ry, 14, 16, "✎", ren ? Ui.Style.SELECTED : Ui.Style.NORMAL)) {
                renaming = ren ? null : mb.id;
                p.borderField.setText(ren ? "" : mb.name);
                if (!ren) p.focusField(p.borderField);
            }
            ui.tooltip(ex, ry, 14, 16, "Cambiar el nombre", "Escríbelo abajo y pulsa Guardar.");
            ex += 17;
            if (ui.button(ex, ry, mw, 16, "Marcar", Ui.Style.NORMAL)) {
                picking = mb.id;
                PanelState.bordersOpen = false;
            }
            ui.tooltip(ex, ry, mw, 16, "Se cierra esta ventana:", "toca tus Pokémon en la PC", "para ponerles o quitarles este borde.");
            boolean armed = mb.id.equals(armedDelete) && now - armedAt < 3000;
            if (ui.button(bx, ry, 14, 16, "", armed ? Ui.Style.DANGER : Ui.Style.GHOST)) {
                if (armed) {
                    c.markBorders.remove(mb);
                    armedDelete = null;
                    if (mb.id.equals(renaming)) renaming = null;
                    OrganizerPCClient.saveConfig();
                } else {
                    armedDelete = mb.id;
                    armedAt = now;
                }
            }
            ui.cross(bx + 4, ry + 5, 6, armed ? Ui.TEXT_ON : Ui.TEXT_DIM);
            ui.tooltip(bx, ry, 14, 16, armed ? "Pulsa otra vez para borrarlo." : "Borrar este borde", "Tus Pokémon no se tocan.");
            ry += 19;
        }
        // Nombre: crea un borde nuevo o cambia el nombre del elegido con el lápiz
        int bw = 52, fw = iw - bw - 3;
        ui.box(lx, ry, fw, 16, Ui.FIELD, p.borderField.isFocused() ? Ui.THEME : Ui.BORDER);
        p.borderField.setX(lx + 5);
        p.borderField.setY(ry + 4);
        p.borderField.setWidth(fw - 10);
        p.borderShown = true;
        if (p.borderField.getText().isEmpty() && !p.borderField.isFocused()) ui.fit(lx + 5, ry + 4, fw - 10, "Nombre del borde", Ui.TEXT_DIM, false);
        if (!ui.drawing() && ui.hover(lx, ry, fw, 16)) {
            p.focusField(p.borderField);
            ui.consume();
        }
        MarkBorder ren = find(c, renaming);
        if (ren == null) renaming = null;
        if (ui.button(lx + fw + 3, ry, bw, 16, ren != null ? "Guardar" : "Crear", Ui.Style.PRIMARY)) save(p);
        ui.tooltip(lx + fw + 3, ry, bw, 16, ren != null ? "Guarda el nombre nuevo." : "Crea un borde con este nombre.");
        ui.tooltip(lx, ry, fw, 16, "Nombre del borde", "Por ejemplo Equipo 1 o Equipo 2.");
    }

    /** Crear un borde o guardar el nombre nuevo (botón o Enter en el campo). */
    static void save(OrganizerPanel p) {
        OrganizerConfig c = p.cfg();
        String name = p.borderField.getText().trim();
        MarkBorder ren = find(c, renaming);
        if (ren != null) {
            if (!name.isEmpty()) ren.name = name;
            renaming = null;
        } else {
            if (name.isEmpty()) name = "Equipo " + (c.markBorders.size() + 1);
            int col = Category.PALETTE[(c.markBorders.size() * 5 + 10) % Category.PALETTE.length];
            c.markBorders.add(new MarkBorder(java.util.UUID.randomUUID().toString(), name, col));
        }
        p.borderField.setText("");
        p.unfocusFields();
        OrganizerPCClient.saveConfig();
    }

    private static boolean row(Ui ui, int x, int y, int w, String label, boolean on, int color, String... tip) {
        boolean clicked = ui.toggleButton(x + 20, y, w - 20, 16, label + ": " + (on ? "Sí" : "No"), on);
        ui.tooltip(x, y, w, 16, tip);
        // Muestra del borde
        if (ui.drawing()) {
            if (color == 0) {
                rainbow(ui.ctx, x, y, 16);
            } else {
                ui.roundBorder(x, y, 16, 16, color);
                ui.roundBorder(x + 1, y + 1, 14, 14, Ui.alpha(color, 0x80));
            }
        }
        if (clicked) OrganizerPCClient.saveConfig();
        return clicked;
    }
}
