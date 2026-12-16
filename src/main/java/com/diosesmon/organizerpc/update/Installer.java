package com.diosesmon.organizerpc.update;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Installs a verified update after the game has closed. It runs in its own small JVM started
 * with javaw, which has no console, so no window ever appears. It waits for the game process to
 * end, then writes the downloaded jar inside the installed one (same file, so launchers that watch
 * the mods folder do not take it for an uninstall), retrying for a minute while the file is still locked. It uses only the JDK, so it runs from a plain copy of the mod jar.
 * Arguments: game pid, downloaded jar, installed jar, log file.
 */
public final class Installer {
    private Installer() {
    }

    public static void main(String[] args) throws InterruptedException {
        long pid = Long.parseLong(args[0]);
        Path from = Path.of(args[1]);
        Path to = Path.of(args[2]);
        Path log = Path.of(args[3]);
        ProcessHandle.of(pid).ifPresent(h -> h.onExit().join());
        String err = "";
        for (int i = 0; i < 60; i++) {
            if (!Files.isRegularFile(from)) {
                // Another helper already installed it.
                return;
            }
            try {
                byte[] nuevo = Files.readAllBytes(from);
                byte[] viejo = Files.readAllBytes(to);
                // Written inside the same file, never deleted or renamed: launchers that watch the mods folder
                // (CurseForge) took the old delete-and-rename for an uninstall and later removed the mod.
                try {
                    overwrite(to, nuevo);
                } catch (IOException e) {
                    // Never leave a half-written jar: the game would not start
                    overwrite(to, viejo);
                    throw e;
                }
                write(log, "instalado en " + to + " (" + nuevo.length + " bytes)");
                vigilar(to, nuevo, log);
                Files.deleteIfExists(from);
                return;
            } catch (IOException e) {
                err = e.toString();
                Thread.sleep(1000);
            }
        }
        write(log, "no se pudo instalar: " + err);
    }

    /**
     * For a few minutes after installing, the jar must stay in the mods folder: a launcher that took the change
     * for an uninstall could remove it (it happened with CurseForge). If it disappears, it is written again.
     * Only a missing file is restored, never one that exists (the game may be reading it).
     */
    static void vigilar(Path to, byte[] data, Path log) throws InterruptedException {
        long fin = System.currentTimeMillis() + VIGILAR_MS;
        while (System.currentTimeMillis() < fin) {
            Thread.sleep(500);
            if (Files.exists(to)) continue;
            try {
                Files.write(to, data);
                write(log, "el archivo desapareció y se volvió a poner");
            } catch (IOException e) {
                write(log, "el archivo desapareció y no se pudo volver a poner: " + e);
            }
        }
    }

    static long VIGILAR_MS = 3 * 60 * 1000;

    /** Replaces the content of the file in place (same file, same name). */
    static void overwrite(Path to, byte[] data) throws IOException {
        try (var ch = java.nio.channels.FileChannel.open(to, java.nio.file.StandardOpenOption.WRITE)) {
            var buf = java.nio.ByteBuffer.wrap(data);
            while (buf.hasRemaining()) ch.write(buf);
            ch.truncate(data.length);
            ch.force(true);
        }
    }

    private static void write(Path log, String line) {
        try {
            String when = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
            Files.writeString(log, when + " " + line + System.lineSeparator(), StandardCharsets.UTF_8,
                    java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
        } catch (IOException ignored) {
            // Nothing else to report to.
        }
    }
}
