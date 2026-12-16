package com.diosesmon.organizerpc;

import com.cobblemon.mod.common.client.gui.pc.PCGUI;
import com.diosesmon.organizerpc.afk.AfkTracker;
import com.diosesmon.organizerpc.cobblemon.MoveExecutor;
import com.diosesmon.organizerpc.config.ConfigStore;
import com.diosesmon.organizerpc.core.OrganizerConfig;
import com.diosesmon.organizerpc.gui.PcScreenHook;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class OrganizerPCClient implements ClientModInitializer {
    public static final String MOD_ID = "organizerpc";
    public static final Logger LOGGER = LoggerFactory.getLogger("OrganizerPC");

    private static OrganizerConfig config;

    public static OrganizerConfig config() {
        return config;
    }

    /** Avisa en el log si algo tardó más de 15 ms (para encontrar tirones). */
    public static void lento(String que, long t0) {
        long ms = (System.nanoTime() - t0) / 1_000_000;
        if (ms >= 15) LOGGER.info("[Organizador] lento: {} tardó {} ms", que, ms);
    }

    public static void saveConfig() {
        ConfigStore.save(config);
    }

    private static int dexOf(String id) {
        try {
            var s = com.cobblemon.mod.common.api.pokemon.PokemonSpecies.getByIdentifier(net.minecraft.util.Identifier.of(id));
            return s == null ? Integer.MAX_VALUE : s.getNationalPokedexNumber();
        } catch (Exception e) {
            return Integer.MAX_VALUE;
        }
    }

    /** Pantallas que ya dibujan Pasos a seguir (al cambiar el tamaño de la ventana no se engancha dos veces). */
    @Override
    public void onInitializeClient() {
        config = ConfigStore.load();
        com.diosesmon.organizerpc.update.Updater.checkAsync();
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(
                c -> com.diosesmon.organizerpc.update.Updater.applyOnExit());
        // Se engancha a la PC original de Cobblemon cada vez que se inicializa (abrir o redimensionar).
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            // La X de Pasos a seguir la oculta. Va antes que el organizador: la ficha está encima de todo y su click gana
            net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.allowMouseClick(screen).register(
                    (s, mx, my, b) -> b != 0 || com.diosesmon.organizerpc.gui.StepsHud.click(mx, my));
            if (screen instanceof PCGUI gui) PcScreenHook.attach(gui);
            // Pasos a seguir también encima de otras pantallas (la guardería, el chat…). Fabric borra los eventos de la
            // pantalla cada vez que se reinicia (al volver de la PC a la guardería), así que se registra en cada init.
            ScreenEvents.afterRender(screen).register((s, ctx, mx, my, d) -> com.diosesmon.organizerpc.gui.StepsHud.renderScreen(s, ctx));
        });
        ClientTickEvents.END_CLIENT_TICK.register(MoveExecutor::tick);
        // Busca actualizaciones otra vez cada 30 minutos mientras juegas
        ClientTickEvents.END_CLIENT_TICK.register(c -> com.diosesmon.organizerpc.update.Updater.tick());
        // Crianza del mod: vigila el equipo (crías que nacen) aunque la PC esté cerrada.
        ClientTickEvents.END_CLIENT_TICK.register(com.diosesmon.organizerpc.cobblemon.CrianzaMod::tick);
        // Huevos: /hatch N por cada huevo del equipo (solo con permiso de /hatch en el servidor)
        ClientTickEvents.END_CLIENT_TICK.register(com.diosesmon.organizerpc.cobblemon.Hatch::tick);
        // Contador anónimo (un número al azar y la versión, una vez por sesión; se apaga en Ajustes)
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.JOIN.register(
                (h, sender, c) -> com.diosesmon.organizerpc.update.Counter.onJoin());
        com.diosesmon.organizerpc.core.OrganizerConfig.crianzaViva = id -> com.diosesmon.organizerpc.cobblemon.CrianzaMod.cz().cfg(id) != null;
        net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback.EVENT.register((ctx, tick) -> com.diosesmon.organizerpc.gui.StepsHud.renderHud(ctx));
        AfkTracker.register();
        net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.registerKeyBinding(com.diosesmon.organizerpc.gui.Pairs.KEY);
        // Living dex: familia evolutiva en orden de Pokédex (de los JSON de especies de Cobblemon).
        java.util.Map<String, java.util.List<String>> famCache = new java.util.concurrent.ConcurrentHashMap<>();
        com.diosesmon.organizerpc.core.LivingDex.families = id -> famCache.computeIfAbsent(id, k -> {
            java.util.List<String> fam = new java.util.ArrayList<>(com.diosesmon.organizerpc.cobblemon.EggGroupData.family(k));
            fam.sort(java.util.Comparator.comparingInt(OrganizerPCClient::dexOf).thenComparing(s -> s));
            return java.util.List.copyOf(fam);
        });
        com.diosesmon.organizerpc.cobblemon.EggGroupData.preloadAsync();
        LOGGER.info("OrganizerPC listo ({} categorías)", config.categories.size());
    }
}
