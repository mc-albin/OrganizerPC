package com.diosesmon.organizerpc.cobblemon;

import com.cobblemon.mod.common.client.CobblemonClient;
import com.cobblemon.mod.common.client.storage.ClientBox;
import com.cobblemon.mod.common.client.storage.ClientPC;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.diosesmon.organizerpc.OrganizerPCClient;
import com.diosesmon.organizerpc.core.Breeders;
import com.diosesmon.organizerpc.core.EggGroupKey;
import com.diosesmon.organizerpc.core.PokemonInfo;
import com.diosesmon.organizerpc.core.WikiPairs;
import com.diosesmon.organizerpc.crianza.Breeder;
import com.diosesmon.organizerpc.crianza.CriaCfg;
import com.diosesmon.organizerpc.crianza.Crianzas;
import com.diosesmon.organizerpc.crianza.Especies;
import com.diosesmon.organizerpc.crianza.PlanCria;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * La crianza dentro del mod: guarda tus crianzas (config/organizerpc-crianza.json), arma el stock con tu PC y tu equipo,
 * sigue lo que nace y da las marcas C1, C2… a la PC. Sin la página ni WikiDiosesmonViewer.
 */
public final class CrianzaMod {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Crianzas cz;
    private static WikiPairs pairs = WikiPairs.EMPTY;
    private static String pairsJson = "";
    private static ClientPC lastPc;
    private static long partySig;
    private static int ticks;
    private static boolean dirty;

    private CrianzaMod() {
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("organizerpc-crianza.json");
    }

    public static synchronized Crianzas cz() {
        if (cz == null) load();
        return cz;
    }

    private static final class Saved {
        List<CriaCfg> slots = new ArrayList<>();
        String slot = "a";
        Map<String, PlanCria> planes = new LinkedHashMap<>();
        /** Desde cuándo está cada Pokémon (null en guardados viejos). */
        Map<String, Long> desde;
        /** Huevos vistos, solo para confirmar crías (null en guardados viejos). */
        Map<String, com.diosesmon.organizerpc.crianza.Huevo> huevos;
    }

    private static void load() {
        cz = new Crianzas();
        cz.onTerminada = n -> PanelBridge.status("¡" + n + " terminado! Nació la cría final de tu crianza.");
        try {
            Especies.load();
        } catch (Exception e) {
            OrganizerPCClient.LOGGER.warn("No se pudieron leer los datos de crianza", e);
        }
        Path f = file();
        if (!Files.isRegularFile(f)) return;
        try {
            Saved s = GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), new TypeToken<Saved>() {
            }.getType());
            if (s == null) return;
            // La crianza de ejemplo de las novedades nunca se queda (si se cerró el juego a medio recorrido)
            if (s.slots != null) for (CriaCfg c : s.slots) if (c != null && c.id != null && !c.id.equals("demo-novedades")) {
                c.normalize();
                cz.slots.add(c);
            }
            cz.slot = s.slot == null ? "a" : s.slot;
            if (s.desde != null) {
                cz.desde.putAll(s.desde);
                cz.desdeIniciado = true;
            }
            if (s.huevos != null) s.huevos.forEach((k, v) -> {
                if (k != null && v != null && v.iv != null && v.iv.length == 6) cz.huevos.put(k, v);
            });
            if (cz.slots.isEmpty()) {
                CriaCfg n = new CriaCfg();
                n.id = "a";
                cz.slots.add(n);
            }
            if (cz.cfg(cz.slot) == null) cz.slot = cz.slots.get(0).id;
            if (s.planes != null) for (var e : s.planes.entrySet()) if (e.getValue() != null && !e.getKey().equals("demo-novedades")) {
                e.getValue().normalize();
                cz.planes.put(e.getKey(), e.getValue());
            }
        } catch (Exception e) {
            OrganizerPCClient.LOGGER.warn("No se pudo leer organizerpc-crianza.json", e);
        }
    }

    public static synchronized void save() {
        if (cz == null) return;
        Saved s = new Saved();
        s.slots = cz.slots;
        s.slot = cz.slot;
        s.planes = cz.planes;
        s.desde = cz.desde;
        s.huevos = cz.huevos;
        try {
            Path f = file();
            Files.createDirectories(f.getParent());
            Path tmp = f.resolveSibling("organizerpc-crianza.json.tmp");
            Files.writeString(tmp, GSON.toJson(s), StandardCharsets.UTF_8);
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (Exception e) {
            OrganizerPCClient.LOGGER.warn("No se pudo guardar organizerpc-crianza.json", e);
        }
        updatePairs();
    }

    /** Marcas C1, C2… de todas las crianzas con parejas (mismo formato que antes daba la wiki). */
    public static WikiPairs pairs() {
        cz();
        return pairs;
    }

    private static void updatePairs() {
        try {
            JsonObject o = cz.parejasJson();
            String s = o.toString();
            if (s.equals(pairsJson)) return;
            pairsJson = s;
            pairs = WikiPairs.parse(s);
        } catch (Exception e) {
            OrganizerPCClient.LOGGER.warn("No se pudieron armar las parejas de crianza", e);
        }
    }

    // ------------------------------------------------------------------ stock

    private static char gender(int g) {
        return switch (g) {
            case PokemonInfo.MALE -> 'M';
            case PokemonInfo.FEMALE -> 'F';
            case PokemonInfo.GENDERLESS -> 'X';
            default -> '?';
        };
    }

    /** Lee la PC (y el equipo): el stock para la crianza y todos los que existen, también en cajas bloqueadas. */
    public static synchronized void onPc(ClientPC pc) {
        if (pc != null) lastPc = pc;
        refresh();
    }

    public static synchronized void refresh() {
        EggLog.check(lastPc);
        Crianzas c = cz();
        List<Breeder> lista = new ArrayList<>();
        Set<String> todos = new HashSet<>();
        try {
            for (Breeders.Entry e : BreederExport.collectAll(lastPc)) {
                List<String> eg = new ArrayList<>();
                for (EggGroupKey k : EggGroupKey.values()) if (e.eggGroups().contains(k) && Especies.HUEVOS.contains(k.label)) eg.add(k.label);
                String t = e.type();
                // Las formas de Alola van aparte: Vulpix de Alola cría Vulpix de Alola
                boolean alola = e.species().endsWith("(Alola)") && Especies.deAlola(e.dex()) != e.dex();
                int dex = alola ? Especies.deAlola(e.dex()) : e.dex();
                lista.add(new Breeder(e.id().toString(), dex, alola ? Especies.name(dex) : e.species(), gender(e.gender()), List.copyOf(eg), e.ivs().clone(), e.place(),
                        t.charAt(0), e.why()));
            }
            for (Pokemon p : CobblemonClient.INSTANCE.getStorage().getParty().getSlots()) if (p != null) todos.add(p.getUuid().toString());
            if (lastPc != null) for (ClientBox b : lastPc.getBoxes()) for (Pokemon p : b.getSlots()) if (p != null) todos.add(p.getUuid().toString());
        } catch (Exception e) {
            OrganizerPCClient.LOGGER.warn("No se pudo leer el stock para la crianza", e);
            return;
        }
        // Sin haber abierto la PC en esta sesión solo se conoce el equipo: no se sigue nada (los padres «desaparecerían»)
        if (lastPc == null) return;
        long t0 = System.nanoTime();
        int antes = c.huevos.size();
        c.verHuevos(EggLog.eggs(lastPc));
        if (c.huevos.size() != antes) dirty = true;
        c.setStock(lista, todos);
        boolean cambio = c.seguirPlanes(OrganizerPCClient.config().breedShiny);
        // Crianza terminada: cartel con confeti y se borra sola (sus pasos y su pestaña)
        for (com.diosesmon.organizerpc.crianza.CriaCfg s : new ArrayList<>(c.slots)) {
            PlanCria pl = c.planes.get(s.id);
            if (pl == null || pl.fin == null) continue;
            com.diosesmon.organizerpc.gui.Fiesta.start(pl.nombre, pl.dex);
            c.terminar(s);
            cambio = true;
        }
        OrganizerPCClient.lento("seguir las crianzas", t0);
        t0 = System.nanoTime();
        if (cambio || dirty) {
            dirty = false;
            save();
        } else updatePairs();
        OrganizerPCClient.lento("guardar las crianzas", t0);
    }

    public static boolean pcKnown() {
        return lastPc != null;
    }

    public static ClientPC lastPc() {
        return lastPc;
    }

    /** Algo cambió (marca No usar, pareja, opción): la próxima lectura guarda. */
    public static void markDirty() {
        dirty = true;
    }

    /** Vigila el equipo aunque la PC esté cerrada: huevos que nacen y Pokémon que salen. */
    public static void tick(MinecraftClient mc) {
        if (++ticks % 40 != 0 || mc.player == null || lastPc == null) return;
        long sig = partySignature();
        if (sig != partySig) {
            partySig = sig;
            refresh();
        }
    }

    private static long partySignature() {
        long sig = 7;
        try {
            for (Pokemon p : CobblemonClient.INSTANCE.getStorage().getParty().getSlots()) {
                sig = sig * 31 + (p == null ? 0 : p.getUuid().hashCode() * 17L + p.getSpecies().getResourceIdentifier().hashCode());
            }
        } catch (Exception e) {
            return partySig;
        }
        return sig;
    }

    /** Avisos en la barra del organizador sin depender de la interfaz. */
    public static final class PanelBridge {
        public static java.util.function.Consumer<String> sink = s -> {
        };

        private PanelBridge() {
        }

        static void status(String s) {
            sink.accept(s);
        }
    }

    /** Copia de una config para hacer una crianza nueva. */
    public static String newSlotId() {
        return Long.toString(System.currentTimeMillis(), 36);
    }

    static JsonObject parse(String s) {
        return JsonParser.parseString(s).getAsJsonObject();
    }
}
