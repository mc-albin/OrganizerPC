package com.diosesmon.organizerpc.update;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class InstallerTest {
    /** The jar is rewritten inside the same file: same file id, new content, shorter or longer. */
    @Test
    void escribeDentroDelMismoArchivo(@TempDir Path dir) throws Exception {
        Path jar = dir.resolve("OrganizerPC.jar");
        Files.write(jar, new byte[5000]);
        Object id = Files.readAttributes(jar, java.nio.file.attribute.BasicFileAttributes.class).fileKey();
        byte[] corto = "nuevo".getBytes();
        Installer.overwrite(jar, corto);
        assertArrayEquals(corto, Files.readAllBytes(jar));
        byte[] largo = new byte[9000];
        largo[8999] = 7;
        Installer.overwrite(jar, largo);
        assertArrayEquals(largo, Files.readAllBytes(jar));
        assertEquals(id, Files.readAttributes(jar, java.nio.file.attribute.BasicFileAttributes.class).fileKey());
    }

    /** Si el launcher borra el jar justo después de instalar, se vuelve a poner. */
    @Test
    void siDesapareceSeVuelveAPoner(@TempDir Path dir) throws Exception {
        Path jar = dir.resolve("OrganizerPC.jar");
        byte[] data = "jar nuevo".getBytes();
        Files.write(jar, data);
        long antes = Installer.VIGILAR_MS;
        Installer.VIGILAR_MS = 2500;
        try {
            Thread t = new Thread(() -> {
                try {
                    Thread.sleep(700);
                    Files.delete(jar);
                } catch (Exception ignored) {
                }
            });
            t.start();
            Installer.vigilar(jar, data, dir.resolve("instalar.log"));
            t.join();
        } finally {
            Installer.VIGILAR_MS = antes;
        }
        assertArrayEquals(data, Files.readAllBytes(jar));
        org.junit.jupiter.api.Assertions.assertTrue(Files.readString(dir.resolve("instalar.log")).contains("volvió a poner"));
    }
}
