package com.diosesmon.organizerpc.gui;

import com.cobblemon.mod.common.client.gui.pc.BoxStorageSlot;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.diosesmon.organizerpc.OrganizerPCClient;
import com.diosesmon.organizerpc.cobblemon.PcReader;
import com.diosesmon.organizerpc.core.EggGroupKey;
import net.minecraft.client.gui.DrawContext;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Ventanita con el grupo huevo del Pokémon que está bajo el ratón en la caja de la PC.
 * Se dibuja en coordenadas reales, a la derecha del ratón (la izquierda de la PC es de otro mod).
 */
final class EggHover {
    private static UUID cachedUuid;
    private static Set<EggGroupKey> cachedGroups = Set.of();

    private EggHover() {
    }

    /** {@code rmx}/{@code rmy}: ratón real. Se dibuja con la escala del organizador (ya aplicada). */
    static void render(OrganizerPanel p, DrawContext ctx, int rmx, int rmy) {
        BoxStorageSlot slot = p.slotAt(rmx, rmy);
        int mx = p.vx(rmx), my = p.vy(rmy);
        Pokemon mon = slot == null ? null : slot.getPokemon();
        if (slot == null) {
            // También en tu equipo (a la izquierda de la PC)
            int size = com.cobblemon.mod.common.client.gui.pc.StorageSlot.SIZE;
            for (var ps : p.partySlots()) {
                if (rmx >= ps.getX() && rmx < ps.getX() + size && rmy >= ps.getY() && rmy < ps.getY() + size) mon = ps.getPokemon();
            }
        }
        if (mon == null) return;
        var wm = com.diosesmon.organizerpc.cobblemon.CrianzaMod.pairs().markOf(mon.getUuid());
        boolean eggs = OrganizerPCClient.config().eggGroupHover;
        if (!eggs && wm == null) return;
        if (!mon.getUuid().equals(cachedUuid)) {
            cachedUuid = mon.getUuid();
            try {
                cachedGroups = PcReader.info(mon).eggGroups();
            } catch (Exception e) {
                cachedGroups = Set.of();
            }
        }

        Ui ui = new Ui(Ui.Mode.DRAW, ctx, mx, my);
        List<String> names = new ArrayList<>();
        if (eggs) {
            for (EggGroupKey g : cachedGroups) names.add(g.label);
            if (names.isEmpty()) names.add("Desconocido");
            if (PcReader.info(mon).castrated()) names.add("Castrado");
            // Con qué probabilidad nace de cada sexo
            String sx = com.diosesmon.organizerpc.crianza.Especies.sexos(mon.getSpecies().getNationalPokedexNumber());
            if (!sx.isEmpty()) names.add(sx.startsWith("♂") ? "Género " + sx : sx);
        }
        // Crianza de la wiki: a qué crianza y pareja va, qué paso y si cambia de género.
        List<String> wiki = new ArrayList<>();
        List<Integer> wcol = new ArrayList<>();
        if (wm != null && !wm.option() && (!wm.childGender().isBlank() || !wm.next().isBlank() || !wm.with().isBlank())) {
            // Corto: el cruce, qué debe salir la cría, con quién y el brazal
            wiki.add(wm.label() + " · " + wm.crianza());
            wcol.add(wm.color());
            if (wm.childFinal()) {
                wiki.add("Cría: tu " + wm.crianza() + " final");
                wcol.add(Ui.GOLD);
            } else {
                // X: la madre es sin sexo y su cría también; sirve de macho o de hembra sin pagar sexo
                boolean f = "F".equals(wm.childGender()), x = "X".equals(wm.childGender());
                wiki.add("Cría " + (x ? "SIN SEXO" : f ? "HEMBRA" : "MACHO") + (wm.next().isBlank() ? "" : " → " + wm.next()));
                wcol.add(x ? 0xFFB07CFF : f ? 0xFFFF77B4 : 0xFF5DADEC);
            }
            // Nació con el sexo equivocado: la wiki no la toma y pide criar otra
            for (String n : wm.notes()) {
                if (n.startsWith("La que nació")) {
                    wiki.add(n);
                    wcol.add(0xFFFF6B6B);
                }
            }
            if (wm.partner() != null) {
                wiki.add("Con " + Pairs.name(p, wm.partner()));
                wcol.add(Ui.TEXT);
            } else if (!wm.with().isBlank()) {
                boolean falta = "falta".equals(wm.state());
                wiki.add((falta ? "Falta " : "Con ") + wm.with());
                wcol.add(falta ? 0xFFFF6B6B : Ui.TEXT);
            }
            if (wm.genderless()) {
                // A un sin sexo no se le pone sexo: va en ese lugar tal cual, sin pagar
                wiki.add("Sin sexo · va de " + (wm.female() ? "hembra" : "macho"));
                wcol.add(wm.female() ? 0xFFFF77B4 : 0xFF5DADEC);
            }
            if (!wm.brazal().isBlank()) {
                wiki.add("Brazal " + wm.brazal());
                wcol.add(Ui.TEXT_DIM);
            }
            if ("criando".equals(wm.state()) || "evolucionar".equals(wm.state())) {
                wiki.add(wm.stateLabel());
                wcol.add(Ui.TEXT_DIM);
            }
        } else if (wm != null) {
            // Lo que hay que hacer: con quién se cría, qué sexo ponerle y qué IV pasa con su brazal (31 o 0)
            if (wm.option()) {
                wiki.add(wm.crianza() + " · opción");
                if (!wm.brazal().isBlank()) wiki.add("Puede reemplazar el paso " + wm.brazal());
                wiki.add("Úsalo en Planificar crianza, Parejas");
            } else {
            wiki.add(wm.crianza() + " · " + (wm.pair() > 0 ? wm.label() : "espera una cría"));
            if (wm.partner() != null) wiki.add("Cría con: " + Pairs.name(p, wm.partner()));
            // Macho con hembra siempre: un sin sexo va en cualquiera de los dos lugares, sin ponerle sexo ni pagar
            wiki.add(wm.genderless() ? "Sin sexo · va de " + (wm.female() ? "hembra" : "macho") : "Va como " + (wm.female() ? "hembra" : "macho"));
            if (!wm.brazal().isBlank()) wiki.add("Brazal: pasa " + wm.brazal());
            wiki.addAll(wm.notes());   // con qué cría se junta, qué sale y a dónde va
            if (wm.pair() > 0) wiki.add("Estado: " + wm.stateLabel());
            }
        }
        String title = eggs ? "Grupo huevo" : "Crianza";
        int w = ui.smallWidth(title);
        for (String n : names) w = Math.max(w, ui.width(n) + 10);
        for (String n : wiki) w = Math.max(w, ui.width(n) + 10);
        w += 10;
        int h = 4 + 8 + names.size() * 10 + (wiki.isEmpty() ? 0 : wiki.size() * 10 + (eggs ? 4 : 0)) + 3;

        int x = mx + 10, y = my - h - 4;
        int sw = p.vw, sh = p.vh;
        if (x + w > sw - 2) x = mx - w - 4;
        if (y < 2) y = my + 12;
        y = Math.min(y, sh - h - 2);

        ctx.getMatrices().push();
        ctx.getMatrices().translate(0, 0, 600);
        ui.panel(x, y, w, h);
        ui.small(x + 5, y + 4, title, Ui.TEXT_DIM);
        int ty = y + 12;
        for (String n : names) {
            ui.round(x + 5, ty + 2, 4, 4, Ui.GOLD);
            ui.text(x + 12, ty, n, Ui.TEXT);
            ty += 10;
        }
        if (!wiki.isEmpty() && eggs) ty += 4;
        for (int i = 0; i < wiki.size(); i++) {
            ui.round(x + 5, ty + 2, 4, 4, wm.color());
            ui.text(x + 12, ty, wiki.get(i), i < wcol.size() ? wcol.get(i) : i == 0 ? wm.color() : Ui.TEXT);
            ty += 10;
        }
        ctx.getMatrices().pop();
    }
}
