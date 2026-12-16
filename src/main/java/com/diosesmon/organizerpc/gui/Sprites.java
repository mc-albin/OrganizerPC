package com.diosesmon.organizerpc.gui;

import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.item.PokemonItem;
import com.cobblemon.mod.common.pokemon.Species;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.Map;

/** Dibujos de Cobblemon para la crianza: el Pokémon de cada especie y los brazales (objetos de poder). */
final class Sprites {
    private static final Map<Integer, ItemStack> POKE = new HashMap<>();
    /** Brazal de cada estadística: Pesa, Brazal, Cinto, Lente, Banda y Franja Recia. */
    private static final String[] BRAZAL = {"power_weight", "power_bracer", "power_belt", "power_lens", "power_band", "power_anklet"};
    private static final ItemStack[] BRAZAL_ITEM = new ItemStack[6];

    private Sprites() {
    }

    /** El Pokémon de esa especie (vacío si Cobblemon no la conoce). */
    static ItemStack pokemon(int dex) {
        if (dex <= 0) return ItemStack.EMPTY;
        return POKE.computeIfAbsent(dex, d -> {
            try {
                Species s = PokemonSpecies.getByPokedexNumber(com.diosesmon.organizerpc.crianza.Especies.pokedex(d), "cobblemon");
                if (s == null) return ItemStack.EMPTY;
                // Formas de Alola: el mismo Pokémon con su aspecto
                if (com.diosesmon.organizerpc.crianza.Especies.alola(d)) return PokemonItem.Companion.from(s, java.util.Set.of("alolan"), 1, null);
                return PokemonItem.Companion.from(s);
            } catch (Throwable e) {
                return ItemStack.EMPTY;
            }
        });
    }

    static void pokemon(Ui ui, int dex, int x, int y, int size) {
        ItemStack st = pokemon(dex);
        if (!st.isEmpty()) ui.icon(st, x, y, size);
    }

    static ItemStack brazal(int stat) {
        if (stat < 0 || stat > 5) return ItemStack.EMPTY;
        if (BRAZAL_ITEM[stat] == null) {
            Item it = Registries.ITEM.get(Identifier.of("cobblemon", BRAZAL[stat]));
            BRAZAL_ITEM[stat] = new ItemStack(it == Items.AIR ? Items.LEATHER : it);
        }
        return BRAZAL_ITEM[stat];
    }

    static void brazal(Ui ui, int stat, int x, int y, int size) {
        ui.icon(brazal(stat), x, y, size);
    }
}
