package com.diosesmon.organizerpc.cobblemon;

import com.cobblemon.mod.common.client.CobblemonClient;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.diosesmon.organizerpc.OrganizerPCClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Abrir todos los huevos del equipo con el /hatch del servidor, con un solo clic. No registra un /hatch propio (taparía
 * el del servidor) y solo funciona si el servidor te deja usar /hatch (el cliente recibe la lista de comandos que puedes usar).
 * <p>
 * Al nacer un huevo el servidor reacomoda el equipo, así que las posiciones no se calculan de antemano: se manda
 * «/hatch N» para el primer huevo, se espera a que ese huevo desaparezca del equipo y se vuelve a mirar dónde está el siguiente.
 */
public final class Hatch {
    /** Esperando respuesta del servidor para este huevo. */
    private static UUID enCurso;
    /** Huevos del equipo justo antes de mandar el último /hatch. */
    private static Set<UUID> antes;
    private static long enviadoAt, hastaAt;
    /** Huevos que el servidor no abrió (no se insiste con ellos en esta tanda). */
    private static final Set<UUID> fallidos = new HashSet<>();
    private static boolean activo;
    private static final long ESPERA_MS = 4000, PAUSA_MS = 800, TANDA_MS = 60000;

    private Hatch() {
    }

    /** ¿El servidor te deja usar /hatch? */
    public static boolean available() {
        try {
            var nh = MinecraftClient.getInstance().getNetworkHandler();
            return nh != null && nh.getCommandDispatcher().getRoot().getChild("hatch") != null;
        } catch (Exception e) {
            return false;
        }
    }

    /** Cuántos huevos llevas en el equipo. */
    public static int eggsInParty() {
        int n = 0;
        try {
            for (Pokemon p : CobblemonClient.INSTANCE.getStorage().getParty().getSlots()) if (p != null && EggLog.isEgg(p)) n++;
        } catch (Exception ignored) {
        }
        return n;
    }

    /** ¿Está abriendo huevos ahora? */
    public static boolean running() {
        return activo;
    }

    /** Empieza a abrir todos los huevos del equipo. Devuelve cuántos hay. */
    public static int hatchAll() {
        if (!available() || activo) return 0;
        int n = eggsInParty();
        if (n == 0) return 0;
        activo = true;
        enCurso = null;
        antes = null;
        fallidos.clear();
        hastaAt = System.currentTimeMillis() + TANDA_MS;
        return n;
    }

    /** Equipo actual: posición (desde 1) del primer huevo que falta abrir, o -1. */
    private static int siguiente(UUID[] out) {
        try {
            var slots = CobblemonClient.INSTANCE.getStorage().getParty().getSlots();
            for (int i = 0; i < slots.size(); i++) {
                Pokemon p = slots.get(i);
                if (p == null || !EggLog.isEgg(p) || fallidos.contains(p.getUuid())) continue;
                out[0] = p.getUuid();
                return i + 1;
            }
        } catch (Exception ignored) {
        }
        return -1;
    }

    /** Huevos que hay ahora en el equipo. */
    private static Set<UUID> huevos() {
        Set<UUID> out = new HashSet<>();
        try {
            for (Pokemon p : CobblemonClient.INSTANCE.getStorage().getParty().getSlots()) if (p != null && EggLog.isEgg(p)) out.add(p.getUuid());
        } catch (Exception ignored) {
        }
        return out;
    }

    /**
     * Cada tick: un huevo cada vez, mirando el equipo de nuevo después de cada uno. Cuenta como abierto cualquier huevo que
     * desaparezca (el servidor puede abrir otro distinto del que se pidió), así la tanda no se corta a la mitad.
     */
    public static void tick(MinecraftClient mc) {
        if (!activo) return;
        if (mc.player == null || mc.getNetworkHandler() == null) {
            activo = false;
            return;
        }
        long now = System.currentTimeMillis();
        if (antes != null) {
            Set<UUID> ahora = huevos();
            boolean abrio = false;
            for (UUID u : antes) if (!ahora.contains(u)) abrio = true;
            if (!abrio) {
                if (now - enviadoAt < ESPERA_MS) return;
                // El servidor no abrió nada a tiempo: ese huevo se deja y se sigue con el resto
                if (enCurso != null) fallidos.add(enCurso);
            }
            antes = null;
            enCurso = null;
            enviadoAt = now;
            return;
        }
        if (now - enviadoAt < PAUSA_MS) return;   // un respiro para que llegue el equipo reacomodado
        UUID[] u = new UUID[1];
        int pos = siguiente(u);
        if (pos < 0 || now > hastaAt) {
            activo = false;
            return;
        }
        enCurso = u[0];
        antes = huevos();
        enviadoAt = now;
        try {
            mc.getNetworkHandler().sendChatCommand("hatch " + pos);
            OrganizerPCClient.LOGGER.info("[Organizador] /hatch {}", pos);
        } catch (Exception e) {
            activo = false;
            mc.player.sendMessage(Text.literal("§cNo se pudo abrir el huevo " + pos), false);
        }
    }
}
