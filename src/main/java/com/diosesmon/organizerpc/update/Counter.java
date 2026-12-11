package com.diosesmon.organizerpc.update;

import com.diosesmon.organizerpc.OrganizerPCClient;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;

/**
 * Contador de jugadores: al entrar a un mundo manda, una vez por sesión, un número al azar de esta instalación, tu nick
 * de Minecraft y la versión del mod. No manda tu UUID ni nada de tu PC.
 * Si no hay red, no pasa nada: el juego no se entera.
 */
public final class Counter {
    private static final String URL = "https://ialbin73.com/api/organizerpc/ping";
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private static boolean sent;

    private Counter() {
    }

    /** Al conectarse a un mundo o servidor. */
    public static void onJoin() {
        var cfg = OrganizerPCClient.config();
        if (sent || cfg == null) return;
        sent = true;
        if (cfg.installId == null || !cfg.installId.matches("[0-9a-f]{32}")) {
            cfg.installId = UUID.randomUUID().toString().replace("-", "");
            OrganizerPCClient.saveConfig();
        }
        String nick = "";
        try {
            nick = net.minecraft.client.MinecraftClient.getInstance().getSession().getUsername().replaceAll("[^A-Za-z0-9_.-]", "");
        } catch (Exception ignored) {
        }
        if (nick.isEmpty() || nick.length() > 16) return;
        String body = "{\"id\":\"" + cfg.installId + "\",\"n\":\"" + nick + "\",\"v\":\"" + Updater.currentVersion().replaceAll("[^0-9A-Za-z.+-]", "") + "\"}";
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(URL)).timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/json").header("User-Agent", "OrganizerPC")
                    .POST(HttpRequest.BodyPublishers.ofString(body)).build();
            HTTP.sendAsync(req, HttpResponse.BodyHandlers.discarding()).exceptionally(e -> null);
        } catch (Exception ignored) {
        }
    }
}
