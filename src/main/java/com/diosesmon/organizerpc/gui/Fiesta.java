package com.diosesmon.organizerpc.gui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

import java.util.Random;

/**
 * Crianza terminada: un cartel en el centro con tu Pokémon y confeti durante unos segundos. Sale encima del juego y
 * de cualquier pantalla. La crianza ya se borró sola: el cartel es el aviso.
 */
public final class Fiesta {
    private static final long MS = 4200;
    private static final int[] COLORES = {0xFFFF6FB5, 0xFF3DD6E0, 0xFFFFC857, 0xFF4CD07D, 0xFFB07CFF, 0xFFFF9F43, 0xFF5AA9FF};
    private static String nombre;
    private static int dex;
    private static long desde;
    private static long semilla;

    private Fiesta() {
    }

    public static void start(String n, int d) {
        nombre = n == null || n.isBlank() ? "Tu crianza" : n;
        dex = d;
        desde = System.currentTimeMillis();
        semilla = desde;
        try {
            MinecraftClient.getInstance().getSoundManager().play(net.minecraft.client.sound.PositionedSoundInstance.master(
                    net.minecraft.sound.SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0F));
        } catch (Exception ignored) {
            // Sin sonido no pasa nada
        }
    }

    public static void render(DrawContext ctx) {
        if (nombre == null) return;
        long t = System.currentTimeMillis() - desde;
        if (t > MS) {
            nombre = null;
            return;
        }
        try {
            Ui.syncTheme();
            int vw = ctx.getScaledWindowWidth(), vh = ctx.getScaledWindowHeight();
            var m = ctx.getMatrices();
            m.push();
            m.translate(0, 0, 500);
            // Confeti que cae
            Random r = new Random(semilla);
            float f = t / (float) MS;
            for (int i = 0; i < 70; i++) {
                float x0 = r.nextFloat() * vw, vel = 0.5F + r.nextFloat(), fase = r.nextFloat() * 6.28F;
                int col = COLORES[r.nextInt(COLORES.length)];
                float y = -10 + (t / 1000F) * 60 * vel + r.nextFloat() * 40 - 40;
                float x = x0 + (float) Math.sin(fase + t / 300.0) * 6;
                if (y > vh) continue;
                int a = f > 0.8F ? Math.round(255 * (1 - f) / 0.2F) : 255;
                int sz = 2 + (i % 2);
                ctx.fill(Math.round(x), Math.round(y), Math.round(x) + sz, Math.round(y) + sz, Ui.alpha(col, Math.max(0, Math.min(255, a))));
            }
            // El cartel entra un poco desde arriba y se va al final
            float in = Math.min(1F, t / 250F), out = t > MS - 400 ? (MS - t) / 400F : 1F;
            int w = 180, h = 46, x = (vw - w) / 2, y = Math.round(vh * 0.22F - (1 - in) * 20);
            m.push();
            float sc = 0.9F + 0.1F * in;
            m.translate(x + w / 2F, y + h / 2F, 0);
            m.scale(sc * out + (1 - out) * 0.8F, sc * out + (1 - out) * 0.8F, 1F);
            m.translate(-w / 2F, -h / 2F, 0);
            Ui ui = new Ui(Ui.Mode.DRAW, ctx, -9999, -9999);
            ui.panel(0, 0, w, h);
            ui.rect(0, 0, w, 2, Ui.GOLD);
            float bote = (float) Math.abs(Math.sin(t / 180.0)) * 3;
            m.push();
            m.translate(0, -bote, 0);
            Sprites.pokemon(ui, dex, 8, 9, 28);
            m.pop();
            ui.text(42, 10, "¡Crianza lista!", Ui.GOLD);
            ui.fit(42, 24, w - 48, nombre + " ya nació.", Ui.TEXT, false);
            m.pop();
            m.pop();
        } catch (Exception ignored) {
            // Nunca romper la pantalla por el cartel
            nombre = null;
        }
    }
}
