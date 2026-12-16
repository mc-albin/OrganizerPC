package com.diosesmon.organizerpc.cobblemon;

import com.cobblemon.mod.common.client.CobblemonClient;
import com.cobblemon.mod.common.client.storage.ClientBox;
import com.cobblemon.mod.common.client.storage.ClientPC;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.diosesmon.organizerpc.OrganizerPCClient;
import com.diosesmon.organizerpc.core.PokemonInfo;
import com.google.gson.JsonObject;
import net.minecraft.client.MinecraftClient;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Depuración de los huevos de la guardería (especie {@value PokemonInfo#EGG_SPECIES}): escribe en latest.log
 * todo lo que trae cada huevo la primera vez que se ve, y qué pasa al nacer (si el Pokémon conserva el UUID
 * del huevo o llega uno nuevo). Busca «[Organizador] huevo» en el log.
 */
public final class EggLog {
    /** Huevos vistos: UUID → dónde estaba. */
    private static final Map<UUID, String> huevos = new HashMap<>();
    private static final Set<UUID> conocidos = new HashSet<>();
    private static boolean primera = true;

    private EggLog() {
    }

    static boolean isEgg(Pokemon p) {
        try {
            return p.getSpecies().getResourceIdentifier().toString().contains("daycare_egg");
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Huevos del equipo y la PC con lo que traen (UUID del huevo → datos de daycareEggData).
     * Solo para confirmar crías: no se muestra en ningún sitio.
     */
    static Map<String, com.diosesmon.organizerpc.crianza.Huevo> eggs(ClientPC pc) {
        Map<String, com.diosesmon.organizerpc.crianza.Huevo> out = new HashMap<>();
        try {
            java.util.List<Pokemon> all = new java.util.ArrayList<>();
            for (Pokemon p : CobblemonClient.INSTANCE.getStorage().getParty().getSlots()) if (p != null) all.add(p);
            if (pc != null) for (ClientBox b : pc.getBoxes()) for (Pokemon p : b.getSlots()) if (p != null) all.add(p);
            for (Pokemon p : all) {
                if (!isEgg(p)) continue;
                var h = parse(p.getPersistentData().getString("daycareEggData"));
                if (h != null) out.put(p.getUuid().toString(), h);
            }
        } catch (Exception e) {
            OrganizerPCClient.LOGGER.warn("[Organizador] huevo: no se pudieron leer los datos", e);
        }
        return out;
    }

    private static final String[] IV_KEYS = {"hp", "attack", "defense", "specialAttack", "specialDefense", "speed"};

    /** daycareEggData del huevo → especie (Pokédex), IVs y sexo forzado. null si no se entiende. */
    static com.diosesmon.organizerpc.crianza.Huevo parse(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            JsonObject o = com.google.gson.JsonParser.parseString(s).getAsJsonObject();
            var sp = com.cobblemon.mod.common.api.pokemon.PokemonSpecies.INSTANCE
                    .getByIdentifier(net.minecraft.util.Identifier.of(o.get("species").getAsString()));
            if (sp == null) return null;
            JsonObject iv = o.getAsJsonObject("ivs");
            int[] ivs = new int[6];
            for (int i = 0; i < 6; i++) ivs[i] = iv.get(IV_KEYS[i]).getAsInt();
            char g = 0;
            if (o.has("forcedGender") && !o.get("forcedGender").isJsonNull()) {
                String fg = o.get("forcedGender").getAsString();
                g = "FEMALE".equalsIgnoreCase(fg) ? 'F' : "MALE".equalsIgnoreCase(fg) ? 'M' : "GENDERLESS".equalsIgnoreCase(fg) ? 'X' : 0;
            }
            boolean shiny = o.has("shiny") && o.get("shiny").getAsBoolean();
            int dex = sp.getNationalPokedexNumber();
            // Huevo de una forma de Alola: su cría va con el número de esa forma
            if (o.has("regionalAspect") && !o.get("regionalAspect").isJsonNull()
                    && o.get("regionalAspect").getAsString().toLowerCase(java.util.Locale.ROOT).contains("alola"))
                dex = com.diosesmon.organizerpc.crianza.Especies.deAlola(dex);
            return new com.diosesmon.organizerpc.crianza.Huevo(dex, ivs, g, shiny, 0L);
        } catch (Exception e) {
            return null;
        }
    }

    /** Con cada lectura del equipo y de la PC. */
    static void check(ClientPC pc) {
        try {
            Map<UUID, Pokemon> ahora = new HashMap<>();
            Map<UUID, String> lugar = new HashMap<>();
            var party = CobblemonClient.INSTANCE.getStorage().getParty().getSlots();
            for (int i = 0; i < party.size(); i++) {
                Pokemon p = party.get(i);
                if (p == null) continue;
                ahora.put(p.getUuid(), p);
                lugar.put(p.getUuid(), "Equipo #" + (i + 1));
            }
            if (pc != null) {
                var boxes = pc.getBoxes();
                for (int b = 0; b < boxes.size(); b++) {
                    ClientBox box = boxes.get(b);
                    var slots = box.getSlots();
                    for (int s = 0; s < slots.size(); s++) {
                        Pokemon p = slots.get(s);
                        if (p == null) continue;
                        ahora.put(p.getUuid(), p);
                        lugar.put(p.getUuid(), "Caja " + (b + 1) + " #" + (s + 1));
                    }
                }
            }
            // Huevos nuevos
            for (var e : ahora.entrySet()) {
                if (!isEgg(e.getValue()) || huevos.containsKey(e.getKey())) continue;
                huevos.put(e.getKey(), lugar.get(e.getKey()));
                dump("huevo visto en " + lugar.get(e.getKey()), e.getValue());
            }
            // Huevos que nacieron o se fueron
            boolean nacio = false;
            for (var it = huevos.entrySet().iterator(); it.hasNext(); ) {
                var e = it.next();
                Pokemon p = ahora.get(e.getKey());
                if (p != null && isEgg(p)) continue;
                if (p != null) {
                    dump("huevo nació CON EL MISMO UUID en " + lugar.get(e.getKey()), p);
                    nacio = true;
                } else {
                    OrganizerPCClient.LOGGER.info("[Organizador] huevo {} ya no está (estaba en {})", e.getKey(), e.getValue());
                    nacio = true;
                }
                it.remove();
            }
            // Pokémon nuevos en la misma lectura en que se fue un huevo: posible cría con UUID nuevo
            if (nacio && !primera) {
                for (var e : ahora.entrySet()) {
                    if (conocidos.contains(e.getKey()) || isEgg(e.getValue())) continue;
                    dump("Pokémon nuevo al irse el huevo, en " + lugar.get(e.getKey()), e.getValue());
                }
            }
            conocidos.addAll(ahora.keySet());
            if (pc != null) primera = false;
        } catch (Exception e) {
            OrganizerPCClient.LOGGER.warn("[Organizador] huevo: no se pudo revisar", e);
        }
    }

    private static void dump(String que, Pokemon p) {
        StringBuilder sb = new StringBuilder();
        sb.append("[Organizador] ").append(que).append('\n');
        try {
            sb.append("  uuid=").append(p.getUuid()).append(" especie=").append(p.getSpecies().getResourceIdentifier())
                    .append(" forma=").append(p.getForm().getName()).append(" nivel=").append(p.getLevel())
                    .append(" sexo=").append(p.getGender()).append(" shiny=").append(p.getShiny()).append('\n');
            sb.append("  aspects=").append(p.getAspects()).append('\n');
            sb.append("  ivs=").append(java.util.Arrays.toString(PcReader.info(p).ivs())).append('\n');
            sb.append("  persistentData=").append(p.getPersistentData()).append('\n');
        } catch (Exception e) {
            sb.append("  (error leyendo campos: ").append(e).append(")\n");
        }
        try {
            var mc = MinecraftClient.getInstance();
            if (mc.world != null) {
                JsonObject j = p.saveToJSON(mc.world.getRegistryManager(), new JsonObject());
                sb.append("  json=").append(j);
            }
        } catch (Throwable e) {
            sb.append("  (json no disponible: ").append(e).append(")");
        }
        OrganizerPCClient.LOGGER.info(sb.toString());
    }
}
