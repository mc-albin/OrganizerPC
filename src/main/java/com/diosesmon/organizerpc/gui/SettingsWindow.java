package com.diosesmon.organizerpc.gui;

import com.diosesmon.organizerpc.OrganizerPCClient;
import com.diosesmon.organizerpc.core.OrganizerConfig;
import com.diosesmon.organizerpc.core.SortMode;
import net.minecraft.client.MinecraftClient;

/**
 * Ajustes: una ventana aparte en el centro (oscurece lo demás), con pestañas arriba,
 * botones «Opción: Sí/No» y «Listo» abajo. Funciona también con el organizador oculto.
 */
final class SettingsWindow {
    static final int TAB_GENERAL = 0, TAB_MARKS = 1, TAB_BOXES = 2, TAB_SIZES = 3, TAB_THEME = 4, TAB_BREED = 5;
    private static final String[] TABS = {"General", "Marcas", "Cajas", "Tamaños", "Tema"};
    /** Breeders contados para la pestaña Crianza (se recuentan cada segundo, no en cada fotograma). */
    private static int breederCount = -1;
    private static long breederCountAt;

    private SettingsWindow() {
    }

    static void close() {
        PanelState.settingsOpen = false;
        OrganizerPCClient.saveConfig();
    }

    private static void save() {
        OrganizerPCClient.saveConfig();
    }

    /** Botón ancho «Texto: Sí/No» (verde encendido). Devuelve true al pulsarlo. */
    private static boolean toggle(Ui ui, int x, int y, int w, String label, boolean on, String... tip) {
        boolean clicked = ui.toggleButton(x, y, w, 16, label + ": " + (on ? "Sí" : "No"), on);
        ui.tooltip(x, y, w, 16, tip);
        return clicked;
    }

    static void layout(OrganizerPanel p, Ui ui) {
        ui.rect(0, 0, p.vw, p.vh, 0x99000000);
        int[] w = p.win(PanelState.Win.SETTINGS);
        int x = w[0], y = w[1], W = w[2], H = w[3];
        ui.panel(x, y, W, H);
        boolean breed = PanelState.breedOnly;
        ui.icon(breed ? Icons.PAIR : Icons.SETTINGS, x + 8, y + 7, 12);
        ui.text(x + 23, y + 9, breed ? "Crianza" : "Ajustes", Ui.TEXT);

        if (ui.button(x + W - 18, y + 5, 13, 13, "", Ui.Style.GHOST)) {
            close();
            return;
        }
        ui.cross(x + W - 15, y + 8, 7, Ui.TEXT_DIM);
        ui.tooltip(x + W - 18, y + 5, 13, 13, "Cerrar (Esc)");
        if (breed) {
            // Botón Crianza (junto a AFK): solo sus opciones, sin pestañas
            ui.rect(x + 6, y + 21, W - 12, 1, 0x26FFFFFF);
            breeding(p, ui, x + 10, y + 27, W - 20);
            if (ui.button(x + 10, y + H - 22, W - 20, 16, "Listo", Ui.Style.LIGHT)) close();
            return;
        }
        updateRow(ui, x + 70, y + 4, x + W - 22);
        if (PanelState.settingsTab >= TABS.length) PanelState.settingsTab = 0;

        // Pestañas en su propia fila, todas del mismo ancho (antes tapaban el título).
        int n = TABS.length, gap = 3, ty = y + 23;
        int tw = (W - 14 - (n - 1) * gap) / n;
        for (int i = 0; i < n; i++) {
            int tx = x + 7 + i * (tw + gap);
            int w2 = i == n - 1 ? x + W - 7 - tx : tw;
            if (ui.button(tx, ty, w2, 16, TABS[i], PanelState.settingsTab == i ? Ui.Style.SELECTED : Ui.Style.NORMAL)) {
                PanelState.settingsTab = i;
                if (i == TAB_THEME) p.syncHexFields();
                p.unfocusFields();
            }
        }
        ui.rect(x + 6, ty + 20, W - 12, 1, 0x26FFFFFF);

        int lx = x + 10, iw = W - 20, r = ty + 26;
        switch (PanelState.settingsTab) {
            case TAB_MARKS -> marks(p, ui, lx, r, iw);
            case TAB_BOXES -> boxes(p, ui, lx, r, iw);
            case TAB_SIZES -> sizes(p, ui, lx, r, iw);
            case TAB_THEME -> theme(p, ui, lx, r, iw);
            default -> general(p, ui, lx, r, iw);
        }

        int half = (iw - 4) / 2;
        if (ui.button(lx, y + H - 22, half, 16, "Listo", Ui.Style.LIGHT)) close();
        updateButton(ui, lx + half + 4, y + H - 22, iw - half - 4);
    }

    /**
     * Botón de actualizaciones al lado de «Listo»: buscar a mano, ver si hay versión nueva, descargarla.
     * Además el mod revisa solo cada 30 minutos mientras juegas.
     */
    private static void updateButton(Ui ui, int x, int y, int w) {
        var st = com.diosesmon.organizerpc.update.Updater.state();
        String latest = com.diosesmon.organizerpc.update.Updater.latestVersion();
        long manual = com.diosesmon.organizerpc.update.Updater.manualAt();
        boolean justChecked = manual > 0 && System.currentTimeMillis() - manual < 6000L;
        boolean failed = com.diosesmon.organizerpc.update.Updater.lastCheckFailed();
        String label;
        Ui.Style style = Ui.Style.NORMAL;
        switch (st) {
            case CHECKING -> label = "↻ Buscando…";
            case AVAILABLE -> { label = "⬇ v" + latest; style = Ui.Style.WARN; }
            case DOWNLOADING -> label = "⬇ …";
            case READY -> { label = "✔ Reinicia"; style = Ui.Style.PRIMARY; }
            case ERROR -> { label = latest.isEmpty() ? "↻ Buscar" : "↻ Reintentar"; style = Ui.Style.DANGER; }
            case DISABLED -> label = "—";
            default -> label = justChecked ? (failed ? "✖ Sin red" : "✔ Al día") : "↻ Buscar";
        }
        if (ui.button(x, y, w, 16, label, style)) {
            if (st == com.diosesmon.organizerpc.update.Updater.State.AVAILABLE
                    || st == com.diosesmon.organizerpc.update.Updater.State.ERROR && !latest.isEmpty()) {
                com.diosesmon.organizerpc.update.Updater.downloadAsync();
            } else {
                com.diosesmon.organizerpc.update.Updater.checkNow();
            }
        }
        String cur = "v" + com.diosesmon.organizerpc.update.Updater.currentVersion();
        ui.tooltip(x, y, w, 16, switch (st) {
            case AVAILABLE -> new String[]{"Actualizaciones · " + cur, "", "Hay una versión nueva: v" + latest + ".", "Click: descargarla. Se instala al cerrar el juego."};
            case READY -> new String[]{"Actualizaciones · " + cur, "", "v" + latest + " descargada.", "Reinicia el juego para usarla."};
            case DOWNLOADING -> new String[]{"Actualizaciones · " + cur, "", "Descargando v" + latest + "…"};
            case ERROR -> new String[]{"Actualizaciones · " + cur, "", com.diosesmon.organizerpc.update.Updater.error(), "Click: reintentar."};
            case DISABLED -> new String[]{"Actualizaciones · " + cur, "", "Desactivadas en esta copia del mod."};
            default -> new String[]{"Actualizaciones · " + cur, "", justChecked && failed ? "No se pudo llegar a GitHub." : "Click: buscar ahora.",
                    "Además se revisa sola cada 30 minutos."};
        });
    }

    /** Versión y actualización desde GitHub, en la cabecera (entre el título y la X). */
    private static void updateRow(Ui ui, int left, int y, int right) {
        var st = com.diosesmon.organizerpc.update.Updater.state();
        String cur = "v" + com.diosesmon.organizerpc.update.Updater.currentVersion();
        String latest = com.diosesmon.organizerpc.update.Updater.latestVersion();
        switch (st) {
            case AVAILABLE, ERROR -> {
                String label = "Actualizar a v" + latest;
                int bw = ui.width(label) + 14;
                int bx = right - bw;
                if (ui.button(bx, y, bw, 15, label, st == com.diosesmon.organizerpc.update.Updater.State.ERROR ? Ui.Style.DANGER : Ui.Style.WARN)) {
                    com.diosesmon.organizerpc.update.Updater.downloadAsync();
                }
                ui.tooltip(bx, y, bw, 15, st == com.diosesmon.organizerpc.update.Updater.State.ERROR
                        ? new String[]{com.diosesmon.organizerpc.update.Updater.error(), "Click para reintentar."}
                        : new String[]{"Tienes " + cur + ". Se descarga ahora", "y se instala al cerrar el juego.", "",
                        "Las novedades salen junto a", "la foto del creador."});
                ui.textRight(bx - 5, y + 4, cur, Ui.TEXT_DIM);
            }
            case DOWNLOADING -> ui.textRight(right, y + 4, "Descargando v" + latest, Ui.GOLD);
            case READY -> {
                String t = "v" + latest + " lista: se instala al cerrar el juego";
                ui.fit(left, y + 4, right - left, t, Ui.GREEN, false);
            }
            default -> ui.textRight(right, y + 4, cur, Ui.TEXT_DIM);
        }
    }

    // ------------------------------------------------------------------ pestañas

    private static void general(OrganizerPanel p, Ui ui, int lx, int r, int iw) {
        OrganizerConfig c = p.cfg();
        int hw = (iw - 4) / 2;
        ui.small(lx, r, "Pokémon que no cumplen ninguna categoría", Ui.TEXT_DIM);
        r += 9;
        boolean keep = c.unsortedMode == OrganizerConfig.UnsortedMode.KEEP;
        if (ui.toggleButton(lx, r, hw, 16, "Se quedan donde están", keep)) {
            c.unsortedMode = OrganizerConfig.UnsortedMode.KEEP;
            save();
        }
        ui.tooltip(lx, r, hw, 16, "No se mueven (salvo que ocupen la caja de una categoría).");
        int bw = iw - hw - 4 - 46;
        if (ui.toggleButton(lx + hw + 4, r, bw, 16, "Van a la caja " + (c.unsortedBox + 1), !keep)) {
            c.unsortedMode = OrganizerConfig.UnsortedMode.MOVE_TO_BOX;
            save();
        }
        ui.tooltip(lx + hw + 4, r, bw, 16, "Todos los que no cumplen ninguna categoría", "van a esta caja. Cámbiala con − y +.");
        int px = lx + iw - 44;
        if (ui.button(px, r, 21, 16, "−", Ui.Style.NORMAL)) {
            c.unsortedBox = Math.max(0, c.unsortedBox - 1);
            save();
        }
        if (ui.button(px + 23, r, 21, 16, "+", Ui.Style.NORMAL)) {
            c.unsortedBox = Math.min(Math.max(0, p.boxCount() - 1), c.unsortedBox + 1);
            save();
        }
        r += 21;
        if (toggle(ui, lx, r, hw, "Sacar a los que no cumplen", c.evictStrays,
                "Sí: un Pokémon que está en la caja de una", "categoría sin cumplirla sale a una caja libre.", "No: se queda donde está.")) {
            c.evictStrays = !c.evictStrays;
            save();
        }
        if (toggle(ui, lx + hw + 4, r, iw - hw - 4, "Juntar sin huecos", c.compact,
                "Coloca los Pokémon seguidos en las cajas de", "categoría y completa las cajas de captura.")) {
            c.compact = !c.compact;
            save();
        }
        r += 25;
        ui.small(lx, r, "Orden de las cajas de captura", Ui.TEXT_DIM);
        r += 9;
        SortMode[] cs = {c.captureSort, c.captureSort2};
        SortPicker.compact(ui, lx, r, iw, cs, "Sin orden");
        if (cs[0] != c.captureSort || cs[1] != c.captureSort2) {
            c.captureSort = cs[0];
            c.captureSort2 = cs[1];
            save();
        }
        ui.tooltip(lx, r - 9, iw, 8, "Se aplica al pulsar Capturas y al", "mover Pokémon hacia las cajas de captura.");
        r += 22;
        int tw = (iw - 8) / 3;
        if (ui.button(lx, r, tw, 16, "Tutorial", Icons.BOOK, Ui.Style.NORMAL)) {
            close();
            Guide.open();
            if (OrganizerPCClient.config().hidden) {
                OrganizerPCClient.config().hidden = false; // el tutorial necesita ver el organizador
                save();
            }
        }
        ui.tooltip(lx, r, tw, 16, "§eTutorial", "§7Te enseña a usar el organizador paso a paso.");
        if (ui.button(lx + tw + 4, r, tw, 16, "Novedades", Icons.BOOK, Ui.Style.NORMAL)) {
            close();
            NewsTour.open();
        }
        ui.tooltip(lx + tw + 4, r, tw, 16, "§eNovedades", "§7Vuelve a ver lo nuevo de la versión " + com.diosesmon.organizerpc.update.Updater.currentVersion() + ".");
        int mx2 = lx + 2 * (tw + 4);
        if (ui.button(mx2, r, lx + iw - mx2, 16, "Mover paneles", Icons.MOVE, Ui.Style.NORMAL)) {
            close();
            PanelEditor.open();
        }
        ui.tooltip(mx2, r, lx + iw - mx2, 16, "§eMover paneles", "§7Coloca la barra de arriba y Pasos a seguir", "§7donde quieras y cambia su tamaño.", "",
                "§7Lo que pongas aquí vale dentro y fuera de la PC.", "§7Con §fShift§7 se pegan a la cuadrícula.");
    }

    private static void marks(OrganizerPanel p, Ui ui, int lx, int r, int iw) {
        OrganizerConfig c = p.cfg();
        if (toggle(ui, lx, r, iw, "Marcas de IVs en cada Pokémon", c.showIvBadges,
                "Relleno = IV en 31, hueco = IV en 0 (color de la stat).", "El número es cuántos 31 tiene.")) {
            c.showIvBadges = !c.showIvBadges;
            save();
        }
        r += 20;
        if (toggle(ui, lx, r, iw, "Marcas de IVs con el organizador oculto", c.ivMarksWhenHidden,
                "Sigue mostrando las marcas aunque", "el organizador esté oculto.")) {
            c.ivMarksWhenHidden = !c.ivMarksWhenHidden;
            save();
        }
        r += 20;
        if (toggle(ui, lx, r, iw, "Marcas de IVs en tu equipo", c.ivMarksParty,
                "En el equipo de la pantalla, en la pantalla de datos", "y debajo del nombre de tus Pokémon sacados.")) {
            c.ivMarksParty = !c.ivMarksParty;
            save();
        }
        r += 20;
        if (toggle(ui, lx, r, iw, "Colores para daltónicos", c.colorBlind,
                "Otra paleta para las estadísticas:", "Defensa blanca y Defensa Especial amarilla,", "PS verde azulado y Ataque bermellón.")) {
            c.colorBlind = !c.colorBlind;
            save();
        }
        r += 20;
        if (toggle(ui, lx, r, iw, "Marca de castrados", c.castratedMark,
                "Señal roja abajo a la izquierda en los", "Pokémon castrados: ya no pueden criar.", "Búscalos con castrado.")) {
            c.castratedMark = !c.castratedMark;
            save();
        }
        r += 20;
        if (toggle(ui, lx, r, iw, "Grupo huevo al pasar el ratón", c.eggGroupHover,
                "Ventanita con el grupo huevo del", "Pokémon que tienes debajo del ratón.")) {
            c.eggGroupHover = !c.eggGroupHover;
            save();
        }
        r += 20;
        if (toggle(ui, lx, r, iw, "Resaltar al editar una categoría", c.highlightCategory,
                "Borde de color en los Pokémon que cumplen", "la categoría que estás editando.")) {
            c.highlightCategory = !c.highlightCategory;
            save();
        }
        r += 24;
        ui.small(lx, r, "Los botones de IVs y grupo huevo también están", Ui.TEXT_DIM);
        ui.small(lx, r + 8, "junto a la barra de cajas (y encima de la PC si está oculto).", Ui.TEXT_DIM);
    }

    private static void boxes(OrganizerPanel p, Ui ui, int lx, int r, int iw) {
        OrganizerConfig c = p.cfg();
        int hw = (iw - 4) / 2;
        if (ui.button(lx, r, iw, 16, "Nombrar cajas como su categoría", Icons.BRUSH, Ui.Style.NORMAL)) {
            close();
            p.askRenameBoxes();
        }
        ui.tooltip(lx, r, iw, 16, "Cada caja de una categoría pasa a llamarse", "como ella (p. ej. 6x31). No mueve Pokémon.");
        r += 21;
        if (ui.button(lx, r, hw, 16, "Desbloquear todas (" + c.lockedBoxes.size() + ")", Ui.Style.NORMAL)) {
            c.lockedBoxes.clear();
            save();
        }
        ui.tooltip(lx, r, hw, 16, "Quita el candado de todas las cajas.");
        if (ui.button(lx + hw + 4, r, iw - hw - 4, 16, "Quitar captura (" + c.captureBoxes.size() + ")", Ui.Style.NORMAL)) {
            c.captureBoxes.clear();
            save();
        }
        ui.tooltip(lx + hw + 4, r, iw - hw - 4, 16, "Quita la marca de captura de todas las cajas.");
        r += 24;
        r += ui.wrapped(lx, r, iw, "Para bloquear o marcar cajas de captura una a una, usa el candado y la Poké Ball junto a la barra de cajas.", Ui.TEXT_DIM) + 6;
        ui.rect(lx, r, iw, 1, 0x26FFFFFF);
        r += 6;
        ui.text(lx, r, "Cajas de crianza", Ui.TEXT);
        ui.tooltip(lx, r - 2, iw, 12, "Cajas donde van las parejas de cada crianza.", "",
                "Ninguna se elige sola: tú eliges las tuyas.", "Una caja de crianza no puede ser de captura,", "y organizar y ordenar no la tocan.");
        r += 14;
        breedBoxes(p, ui, lx, r, iw, true);
    }

    /**
     * Ventana Crianza (botón junto a AFK): breeders para la wiki arriba y, abajo, qué crianza mover y a qué cajas.
     * Poco texto en la ventana: lo explicado va en los tooltips, en varias líneas.
     */
    private static void breeding(OrganizerPanel p, Ui ui, int lx, int r, int iw) {
        OrganizerConfig c = p.cfg();
        long now = System.currentTimeMillis();
        if (breederCount < 0 || now - breederCountAt > 1000) {
            try {
                breederCount = com.diosesmon.organizerpc.cobblemon.BreederExport.collect(p.pc()).size();
            } catch (Exception e) {
                breederCount = 0;
            }
            breederCountAt = now;
        }
        ui.text(lx, r, "Breeders para criar", Ui.TEXT);
        String cnt = breederCount + " Pokémon";
        ui.textRight(lx + iw, r, cnt, Ui.THEME);
        ui.tooltip(lx, r - 2, iw, 12,
                "Pokémon que el planificador puede usar:",
                "de 1 a 5 IVs en 31 o algún IV en 0,",
                "y con grupo huevo.",
                "",
                "No cuentan los de cajas bloqueadas,",
                "los marcados No usar ni los muy raros",
                "si los tienes apagados.");
        r += 14;

        int hw = (iw - 4) / 2;
        if (toggle(ui, lx, r, hw, "Incluir Ditto", c.breedDitto,
                "Sí: los Ditto también salen como breeders.",
                "No: nunca se usan para criar.")) {
            c.breedDitto = !c.breedDitto;
            breedersChanged();
        }
        if (toggle(ui, lx + hw + 4, r, iw - hw - 4, "Usar muy raros", !c.breedNoUltra,
                "Muy raros: tienen alguna aparición Muy raro",
                "en la Pokédex: iniciales, fósiles,",
                "Larvitar, Gible, Eevee, Dratini…",
                "",
                "No: nunca se usan para criar.",
                "Sí: los puede elegir como cualquier otro.")) {
            c.breedNoUltra = !c.breedNoUltra;
            breedersChanged();
        }
        r += 20;

        if (ui.button(lx, r, hw, 16, "Marcar No usar", Ui.Style.NORMAL)) {
            close();
            PanelState.pairMode = true;
            PanelState.stripMode = PanelState.StripMode.NAVIGATE;
            Pairs.selected();
            PanelState.status("Elige No usar arriba y haz click en los Pokémon que no quieres usar para criar.", Ui.TEXT_DIM);
        }
        ui.tooltip(lx, r, hw, 16,
                "Marca Pokémon que nunca se usan para criar.",
                "Se cierra esta ventana: elige No usar arriba",
                "y haz click en cada Pokémon.");
        boolean any = !c.noWiki.isEmpty();
        if (ui.button(lx + hw + 4, r, iw - hw - 4, 16, any ? "Quitar No usar: " + c.noWiki.size() : "Sin marcas No usar",
                any ? Ui.Style.NORMAL : Ui.Style.GHOST) && any) {
            c.noWiki.clear();
            breedersChanged();
            PanelState.status("Ya no hay Pokémon marcados No usar.", Ui.TEXT_DIM);
        }
        ui.tooltip(lx + hw + 4, r, iw - hw - 4, 16, any ? "Quita la marca No usar de todos." : "Ningún Pokémon está marcado No usar.");
        r += 20;

        if (ui.button(lx, r, hw, 16, "Descargar .txt", Ui.Style.PRIMARY)) {
            try {
                int n = com.diosesmon.organizerpc.cobblemon.BreederExport.write(p.pc());
                com.diosesmon.organizerpc.cobblemon.BreederExport.openFolder();
                PanelState.status("breeders.txt listo, " + n + " Pokémon.", Ui.GREEN);
            } catch (Exception e) {
                PanelState.status("No se pudo guardar breeders.txt: " + e.getMessage(), Ui.BAD);
            }
        }
        ui.tooltip(lx, r, hw, 16,
                "Guarda breeders.txt en la carpeta",
                "organizerpc del juego y la abre.",
                "",
                "Sirve para compartir tu stock", "o subirlo a la página de la wiki.");
        if (toggle(ui, lx + hw + 4, r, iw - hw - 4, "Seguir con shiny", c.breedShiny,
                "Para eventos shiny.", "",
                "Sí: los shinys sirven para criar y una cría",
                "que nace shiny sigue la crianza.",
                "No: un shiny nunca se gasta. Si una cría",
                "nace shiny se guarda y ese paso se repite.")) {
            c.breedShiny = !c.breedShiny;
            breedersChanged();
            com.diosesmon.organizerpc.cobblemon.CrianzaMod.refresh();
        }
        r += 22;

        ui.rect(lx, r, iw, 1, 0x26FFFFFF);
        r += 6;
        ui.wrapped(lx, r, iw, "Las cajas de crianza y Mover las parejas ahora están en Planificar crianza, pestaña Cajas.", Ui.TEXT_DIM);
    }

    private static void breedersChanged() {
        save();
        com.diosesmon.organizerpc.cobblemon.BreederExport.markDirty();
        breederCount = -1;
    }

    /**
     * Qué crianza mover (todas o una) y sus cajas. Las cajas se eligen tocándolas en la barra de cajas,
     * como al crear una categoría. Cada crianza recuerda las suyas.
     */
    static int breedBoxes(OrganizerPanel p, Ui ui, int lx, int r, int iw, boolean fromSettings) {
        OrganizerConfig c = p.cfg();
        var wp = com.diosesmon.organizerpc.cobblemon.CrianzaMod.pairs();
        String sel = p.breedSel();
        java.util.List<com.diosesmon.organizerpc.core.WikiPairs.Crianza> cs = wp.crianzas();
        String name = "Todas";
        int col = Ui.TEXT;
        for (var cr : cs) if (cr.id().equals(sel)) { name = cr.name(); col = cr.color(); }
        int x0 = lx + 52, w = lx + iw - x0;

        // Crianza: < nombre >
        ui.small(lx, r + 5, "Crianza", Ui.TEXT_DIM);
        ui.box(x0, r, w, 16, Ui.BTN, Ui.BORDER);
        if (!sel.isEmpty()) ui.round(x0 + 20, r + 5, 6, 6, col);
        ui.fit(x0 + (sel.isEmpty() ? 20 : 30), r + 4, w - 40 - (sel.isEmpty() ? 0 : 10), name, col, false);
        int k = -1;
        for (int i = 0; i < cs.size(); i++) if (cs.get(i).id().equals(sel)) k = i;
        int dir = 0;
        if (ui.button(x0, r, 16, 16, "<", Ui.Style.NORMAL)) dir = -1;
        if (ui.button(x0 + w - 16, r, 16, 16, ">", Ui.Style.NORMAL)) dir = 1;
        if (dir != 0) {
            int m = cs.size() + 1, nk = Math.floorMod(k + 1 + dir, m) - 1;   // -1 = todas
            c.breedSel = nk < 0 ? "" : cs.get(nk).id();
            save();
            sel = p.breedSel();
        }
        ui.tooltip(x0 + 16, r, w - 32, 16, sel.isEmpty()
                ? new String[]{"Todas tus crianzas.", "", "Con cajas elegidas aquí van todas juntas,", "en orden de prioridad, aunque sean",
                "cajas de otra crianza.", "Sin cajas aquí, cada una va a las suyas.", "", "Con < y > eliges una sola."}
                : new String[]{"Crianza " + name + ".", "", "Tiene sus propias cajas: así no se",
                "mezcla con tus otras crianzas.", "", "Con < y > cambias de crianza."});
        r += 20;

        // Cajas: fichas de las elegidas + «Elegir cajas» (se tocan en la barra de cajas)
        // Sin cajas generales: con Todas se ven las de cada crianza, y cada crianza elige las suyas (al empezar, Ninguna).
        java.util.List<Integer> shown = new java.util.ArrayList<>();
        java.util.List<Integer> colors = new java.util.ArrayList<>();
        // Todas: las cajas para todas las crianzas juntas (pueden ser cajas de una crianza)
        if (sel.isEmpty()) for (int b : c.breedBoxes) { shown.add(b); colors.add(Ui.THEME); }
        if (!sel.isEmpty()) for (var cr : cs) {
            if (!sel.isEmpty() && !cr.id().equals(sel)) continue;
            java.util.List<Integer> own = c.breedBoxesBy.get(cr.id());
            if (own == null) continue;
            for (int b : own) if (!shown.contains(b)) { shown.add(b); colors.add(cr.color()); }
        }
        ui.small(lx, r + 5, "Cajas", Ui.TEXT_DIM);
        int pickW = 78, bx = x0, limit = lx + iw - pickW - 4;
        if (shown.isEmpty()) {
            ui.text(bx, r + 4, "Ninguna", Ui.GOLD);
        } else {
            for (int i = 0; i < shown.size(); i++) {
                String t = String.valueOf(shown.get(i) + 1);
                int cw = Math.max(18, ui.width(t) + 10);
                if (bx + cw > limit) {
                    ui.text(bx, r + 4, "+" + (shown.size() - i), Ui.TEXT_DIM);
                    break;
                }
                ui.box(bx, r, cw, 16, Ui.alpha(colors.get(i), 0x50), colors.get(i));
                ui.textCenter(bx + cw / 2 + 1, r + 4, t, Ui.TEXT);
                bx += cw + 3;
            }
        }
        ui.tooltip(x0, r, limit - x0, 16, shown.isEmpty()
                ? (sel.isEmpty()
                ? new String[]{"Sin cajas para todas las crianzas.", "", "Pulsa Elegir cajas: van todas juntas,", "en orden, una pareja por fila.", "",
                "O elige una crianza con < y >", "para darle sus propias cajas."}
                : new String[]{"Todavía no hay cajas para esta crianza.", "", "Pulsa Elegir cajas y tócalas", "en la barra de cajas."})
                : new String[]{"Aquí van las parejas,", "una pareja por fila, en orden.", "",
                "Organizar, ordenar y capturas", "no tocan estas cajas."});
        int px = lx + iw - pickW;
        boolean canPick = true;
        if (ui.button(px, r, pickW, 16, "Elegir cajas", Icons.BOX, canPick ? Ui.Style.NORMAL : Ui.Style.GHOST) && canPick) {
            java.util.List<Integer> boxes = c.boxesFor(sel);
            PanelState.breedPick = sel;
            PanelState.breedBackToSettings = fromSettings;
            PanelState.stripMode = PanelState.StripMode.BREED;
            PanelState.settingsOpen = false;
            if (!boxes.isEmpty()) p.goToBox(boxes.get(0));
        }
        ui.tooltip(px, r, pickW, 16, canPick
                ? new String[]{"Se cierra esta ventana:", "toca las cajas en la barra de cajas,", "como al crear una categoría.", "", "Listo para volver aquí."}
                : new String[]{"Primero elige una crianza con < y >."});
        r += 20;

        int n = wp.memberCount(sel);
        boolean can = !p.breedGroups().isEmpty() && n > 0;
        String label = n == 0 ? "Todavía no hay parejas elegidas"
                : (sel.isEmpty() ? "Mover todas las crianzas: " : "Mover esta crianza: ") + n + " Pokémon";
        if (ui.button(lx, r, iw, 18, label, can ? Ui.Style.PRIMARY : Ui.Style.GHOST) && can) p.startBreedMove();
        ui.tooltip(lx, r, iw, 18, n == 0
                ? new String[]{"Elige tus parejas en Planificar crianza:", "Resultado y Elegir parejas de mi PC.", "", "Después vuelve aquí para moverlas."}
                : !can ? new String[]{"Primero elige sus cajas", "con Elegir cajas."}
                : new String[]{"Lleva las parejas a sus cajas:", "una pareja por fila, macho a la izquierda", "y hembra a la derecha, en orden C1, C2…", "",
                "Antes ves la vista previa y confirmas."});
        return r + 22;
    }

    /** Arrastrando la barra del tamaño de letra. */
    private static boolean textDrag;

    /** Tamaño de letra con una barra deslizable y un texto de muestra debajo. Devuelve la fila siguiente. */
    private static int textSlider(Ui ui, OrganizerConfig c, int lx, int r, int iw) {
        float v = Ui.textScale;
        ui.text(lx, r, "Tamaño de letra", Ui.TEXT);
        ui.textRight(lx + iw, r, Math.round(v * 100) + "%", Ui.THEME);
        r += 13;
        int tx = lx + 4, tw = iw - 8, ty = r + 6;
        // Arrastrar: se lee el botón del ratón en cada fotograma
        long win = MinecraftClient.getInstance().getWindow().getHandle();
        boolean down = org.lwjgl.glfw.GLFW.glfwGetMouseButton(win, org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
        if (!ui.drawing() && ui.hover(lx, r, iw, 14)) {
            textDrag = true;
            ui.consume();
        }
        if (textDrag && ui.drawing()) {
            if (!down) {
                textDrag = false;
                save();
            } else {
                float f = Math.max(0F, Math.min(1F, (ui.mx() - tx) / (float) tw));
                float nv = Ui.TEXT_MIN + f * (Ui.TEXT_MAX - Ui.TEXT_MIN);
                // De 1 % en 1 %
                nv = Math.round(nv * 100F) / 100F;
                if (nv != c.textScale) {
                    c.textScale = nv;
                    Ui.textScale = nv;
                    v = nv;
                }
            }
        }
        float f = (v - Ui.TEXT_MIN) / (Ui.TEXT_MAX - Ui.TEXT_MIN);
        int kx = tx + Math.round(f * tw);
        if (ui.drawing()) {
            ui.round(tx, ty - 2, tw, 4, Ui.alpha(0xFFFFFFFF, 0x22));
            ui.round(tx, ty - 2, Math.max(4, kx - tx), 4, Ui.THEME);
            // Marca del tamaño normal
            int nx = tx + Math.round((1F - Ui.TEXT_MIN) / (Ui.TEXT_MAX - Ui.TEXT_MIN) * tw);
            ui.rect(nx, ty - 4, 1, 8, Ui.alpha(0xFFFFFFFF, 0x60));
            boolean hov = textDrag || ui.hover(lx, r, iw, 14);
            ui.round(kx - 4, ty - 5, 9, 10, hov ? 0xFFFFFFFF : 0xFFDDE1E6);
            ui.roundBorder(kx - 4, ty - 5, 9, 10, Ui.THEME);
        }
        ui.tooltip(lx, r, iw, 14, "§eTamaño de letra", "§7Arrastra: a la izquierda más pequeña,", "§7a la derecha más grande.",
                "§7La rayita es el tamaño normal.", "", "§7Si algo no cabe, se encoge para caber.");
        r += 16;
        // Texto de muestra con el tamaño elegido
        ui.box(lx, r, iw, 18, Ui.FIELD, Ui.BORDER);
        ui.textCenter(lx + iw / 2 + 1, r + 5, "Así se ve: Organizar PC", Ui.TEXT);
        return r + 24;
    }

    private static void sizes(OrganizerPanel p, Ui ui, int lx, int r, int iw) {
        OrganizerConfig c = p.cfg();
        double gs = MinecraftClient.getInstance().getWindow().getScaleFactor();
        int maxE = Math.max(1, (int) Math.floor(gs));
        int now = Math.max(1, Math.round((float) (p.k * gs)));
        ui.text(lx, r, "Tamaño del organizador", Ui.TEXT);
        ui.textRight(lx + iw, r, "Ahora x" + now + " · juego x" + (int) gs, Ui.TEXT_DIM);
        r += 12;
        String[] labels = {"Auto", "x1", "x2", "x3", "x4"};
        int cw = (iw - 4 * 3) / 5;
        for (int i = 0; i < 5; i++) {
            int bx = lx + i * (cw + 3);
            int bwid = i == 4 ? iw - 4 * (cw + 3) : cw;
            boolean possible = i == 0 || i <= maxE;
            if (ui.toggleButton(bx, r, bwid, 16, labels[i], c.uiSize == i) && possible) {
                c.uiSize = i;
                save();
            }
            if (!possible) ui.round(bx + 1, r + 1, bwid - 2, 14, 0x90000000);
            ui.tooltip(bx, r, bwid, 16, i == 0 ? new String[]{"Lo más grande que quepa alrededor de la PC,", "nunca más pequeño que x2."}
                    : possible ? new String[]{"Cada píxel del organizador ocupa " + i + " píxeles."}
                    : new String[]{"Tu escala de GUI es x" + maxE + ": no se puede más grande."});
        }
        r += 21;
        r += ui.wrapped(lx, r, iw, "Si no cabe alrededor de la PC (escala x3 o x4), la barra se pega arriba y el panel tapa un poco la parte del equipo.", Ui.TEXT_DIM) + 6;

        ui.text(lx, r, "Marcas de IVs", Ui.TEXT);
        r += 12;
        String[] sizes = {"Pequeño", "Mediano", "Grande"};
        int sw = (iw - 2 * 3) / 3;
        for (int i = 0; i < 3; i++) {
            int bx = lx + i * (sw + 3);
            if (ui.toggleButton(bx, r, i == 2 ? iw - 2 * (sw + 3) : sw, 16, sizes[i], c.ivMarkSize == i)) {
                c.ivMarkSize = i;
                save();
            }
        }
        r += 22;
        r = textSlider(ui, c, lx, r, iw);
        // Las dos en una fila: así caben encima de Listo
        int hw = (iw - 4) / 2;
        if (toggle(ui, lx, r, hw, "Pasos en la PC", c.stepsHud,
                "§ePasos a seguir en la PC", "§7La ficha con las parejas que llevas", "§7en el equipo, abajo a la derecha.", "",
                "§7Su X la oculta solo en la PC.")) {
            c.stepsHud = !c.stepsHud;
            save();
        }
        if (toggle(ui, lx + hw + 4, r, iw - hw - 4, "Pasos fuera", c.stepsHudOutside,
                "§ePasos a seguir fuera de la PC", "§7La ficha mientras juegas, con las parejas", "§7que llevas en el equipo.", "",
                "§7Su X la oculta solo fuera.", "§7Sitio y tamaño: General, Mover paneles.")) {
            c.stepsHudOutside = !c.stepsHudOutside;
            save();
        }
    }

    private static void theme(OrganizerPanel p, Ui ui, int lx, int r, int iw) {
        OrganizerConfig c = p.cfg();
        ui.small(lx, r, "Temas", Ui.TEXT_DIM);
        r += 9;
        int cols = 3, pw = (iw - (cols - 1) * 3) / cols;
        for (int i = 0; i < Ui.PRESETS.length; i++) {
            Ui.Preset pr = Ui.PRESETS[i];
            int bx = lx + (i % cols) * (pw + 3), by = r + (i / cols) * 19;
            boolean sel = (c.themeBase | 0xFF000000) == pr.base() && (c.themeAccent | 0xFF000000) == pr.accent();
            boolean hov = ui.hover(bx, by, pw, 16);
            ui.box(bx, by, pw, 16, pr.base(), sel ? 0xFFFFFFFF : hov ? pr.accent() : Ui.shade(pr.base(), -0.5F));
            ui.round(bx + 4, by + 4, 8, 8, pr.accent());
            ui.text(bx + 16, by + 4, pr.name(), Ui.luminance(pr.base()) > 0.55F ? 0xFF15181C : 0xFFF2F3F5);
            if (ui.area(bx, by, pw, 16)) {
                c.themeBase = pr.base();
                c.themeAccent = pr.accent();
                Ui.syncTheme();
                p.syncHexFields();
                save();
            }
        }
        r += ((Ui.PRESETS.length + cols - 1) / cols) * 19 + 6;

        r = hexRow(p, ui, lx, r, iw, "Color de fondo", p.hexBaseField, c.themeBase);
        r = hexRow(p, ui, lx, r, iw, "Color de acento", p.hexAccentField, c.themeAccent);
        ui.small(lx, r + 1, "Escribe el color en hexadecimal, por ejemplo #4E545A.", Ui.TEXT_DIM);
        r += 12;
        if (ui.button(lx, r, iw, 16, "Restablecer (tema PC)", Ui.Style.NORMAL)) {
            c.themeBase = Ui.PRESETS[0].base();
            c.themeAccent = Ui.PRESETS[0].accent();
            Ui.syncTheme();
            p.syncHexFields();
            save();
        }
    }

    /** Fila «Nombre [#RRGGBB] ■»: el texto lo pinta el campo de Minecraft. */
    private static int hexRow(OrganizerPanel p, Ui ui, int lx, int r, int iw, String label, net.minecraft.client.gui.widget.TextFieldWidget f, int color) {
        ui.text(lx, r + 4, label, Ui.TEXT);
        int fx = lx + iw - 110, fw = 80;
        boolean bad = com.diosesmon.organizerpc.config.ConfigStore.hex(f.getText()) == null;
        ui.box(fx, r, fw, 16, Ui.FIELD, f.isFocused() ? Ui.THEME : bad ? Ui.RED : Ui.BORDER);
        f.setX(fx + 5);
        f.setY(r + 4);
        f.setWidth(fw - 10);
        ui.box(lx + iw - 24, r, 24, 16, color | 0xFF000000, 0xFFFFFFFF);
        ui.tooltip(fx, r, fw, 16, "Click y escribe un color: #RRGGBB");
        return r + 20;
    }
}
