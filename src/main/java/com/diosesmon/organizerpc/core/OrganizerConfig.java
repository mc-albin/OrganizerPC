package com.diosesmon.organizerpc.core;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/** Configuración persistente del usuario. */
public final class OrganizerConfig {
    public enum UnsortedMode { KEEP, MOVE_TO_BOX }

    public final List<Category> categories = new ArrayList<>();
    /** Cajas bloqueadas: el organizador no saca ni mete Pokémon en ellas. */
    public final TreeSet<Integer> lockedBoxes = new TreeSet<>();
    /** Cajas de captura: sus Pokémon se reparten en las categorías y nunca reciben Pokémon. */
    public final TreeSet<Integer> captureBoxes = new TreeSet<>();
    public UnsortedMode unsortedMode = UnsortedMode.KEEP;
    public int unsortedBox = 0;
    public boolean showIvBadges = true;
    public boolean highlightCategory = true;
    public boolean tutorialDone = false;
    /** Versión cuyas novedades ya viste (o saltaste). */
    public String seenNews = "";
    /** Comando que envía el botón AFK (sin la barra). */
    public String afkCommand = "afk";
    /** Organizador oculto (solo queda un botón pequeño en la PC). */
    public boolean hidden = false;
    /** Con el organizador oculto, seguir mostrando las marcas de IVs en la caja. */
    public boolean ivMarksWhenHidden = false;
    /** Ventanita con el grupo huevo del Pokémon bajo el ratón (también con el organizador oculto). */
    public boolean eggGroupHover = true;
    /** Sacar de las cajas de una categoría a los Pokémon que no la cumplen. */
    public boolean evictStrays = true;
    /** Al organizar, colocar los Pokémon seguidos (sin huecos) en las cajas de categoría y de captura. */
    public boolean compact = true;
    /** Tamaño de los puntos de IVs en cada Pokémon: 0 pequeño, 1 mediano, 2 grande. */
    public int ivMarkSize = 0;
    /** Tamaño de letra del organizador: 0 Normal, 1 Grande, 2 Muy grande. */
    public int textSize = 0;
    /** Tamaño de letra elegido con la barra de Ajustes, Tamaños (1 = normal). 0 = usar textSize de antes. */
    public float textScale = 0F;
    /** Número al azar de esta instalación para el contador (no es tu nick ni tu UUID). */
    public String installId = "";
    /** Orden de las cajas de captura (se aplica con «Capturas» y al mover hacia ellas). */
    public SortMode captureSort = SortMode.NONE;
    public SortMode captureSort2 = SortMode.NONE;
    /** Tema: color base de los paneles y color de acento (ARGB). Por defecto, gris de la PC con turquesa. */
    public int themeBase = 0xFF4E545A;
    public int themeAccent = 0xFF3DC2CC;
    /** Tamaño de la interfaz: 0 automático, 1-4 píxeles por unidad (como la escala de GUI). */
    public int uiSize = 0;
    /** Marcas de IVs en el equipo que se ve en pantalla fuera de la PC. */
    public boolean ivMarksParty = true;
    /** Panel derecho (Categorías / Mover) plegado: queda solo una pestañita en el borde. */
    public boolean sidePanelCollapsed = false;
    /** Parejas de crianza marcadas a mano (P1, P2…): solo ayuda visual. */
    public final List<BreedingPair> pairs = new ArrayList<>();
    /** Pokémon marcados «No usar en la página»: nunca salen en los breeders para la wiki. */
    public final java.util.Set<java.util.UUID> noWiki = new java.util.LinkedHashSet<>();
    /** Contar a los Ditto como breeders para la wiki (por defecto no). */
    public boolean breedDitto = false;
    /** No dar a la wiki como breeders las especies muy raras (iniciales, fósiles…): no se quieren gastar en crianza. */
    public boolean breedNoUltra = true;
    /** Marca roja en los Pokémon castrados por la guardería del servidor. */
    public boolean castratedMark = true;
    /** Colores de las estadísticas para daltónicos: Defensa y Defensa Especial, PS y Ataque bien distintos. */
    public boolean colorBlind = false;
    /** Cajas bloqueadas con borde y tono rojo (No = solo el candado). */
    public boolean lockTint = true;
    /** Bordes visuales en la PC: legendarios (dorado), shinys (arcoíris) y muy raros (morado). */
    public boolean borderLegend = false, borderShiny = false, borderUltra = false;
    /** Cajas de crianza (hasta 2): ahí van las parejas de la wiki; organizar y ordenar no las tocan. */
    public final List<Integer> breedBoxes = new ArrayList<>();
    /** Bordes propios con nombre (Equipo 1, Equipo 2…): los Pokémon marcados llevan un borde de su color. */
    public final List<MarkBorder> markBorders = new ArrayList<>();
    /** Cajas de cada crianza de la wiki (por su id): cada crianza puede ir a sus propias cajas. */
    public final java.util.Map<String, List<Integer>> breedBoxesBy = new java.util.LinkedHashMap<>();
    /** Crianza elegida para mover a las cajas («» = todas, a las cajas de crianza generales). */
    public String breedSel = "";
    /** Seguir con shiny: en eventos shiny, los shinys (y las crías que nacen shiny) sirven para criar. */
    public boolean breedShiny = false;
    /** Ventanita «Pasos a seguir» con la pareja que toca. */
    public boolean stepsHud = true;
    /** «Pasos a seguir» también fuera de la PC. */
    public boolean stepsHudOutside = true;
    /** Paneles movidos a mano (Mover paneles): nombre → {dx, dy} desde su sitio de siempre, en unidades del organizador. */
    public final java.util.Map<String, int[]> panelOffsets = new java.util.LinkedHashMap<>();
    /** «Pasos a seguir» fuera de la PC: posición en fracción de la pantalla (x, y); negativo = esquina de siempre. */
    public float stepsX = -1F, stepsY = -1F;
    /** Tamaño de Pasos a seguir (1 = normal). */
    public float stepsScale = 1F;
    /** «Pasos a seguir» en la PC: posición en fracción de la pantalla; negativo = abajo a la derecha. */
    public float stepsPcX = -1F, stepsPcY = -1F;
    /** Tamaño de Pasos a seguir en la PC (1 = normal). */
    public float stepsPcScale = 1F;
    /** Ancho de la barra de arriba elegido en Mover paneles (0 = el de siempre). */
    public int topWidth = 0;
    /** Escala propia de la barra de arriba elegida en Mover paneles con el tirador de la esquina (1 = normal). */
    public float topScale = 1F;

    /** Cajas de una crianza («» = las generales). Se crea vacía la primera vez. */
    public List<Integer> boxesFor(String crianzaId) {
        if (crianzaId == null || crianzaId.isEmpty()) return breedBoxes;
        return breedBoxesBy.computeIfAbsent(crianzaId, k -> new ArrayList<>());
    }

    /** ¿Sigue existiendo esa crianza? Las cajas de crianzas borradas ya no se apartan. La pone el cliente. */
    public static java.util.function.Predicate<String> crianzaViva = id -> true;

    /** Bloqueadas más las de crianza: lo que organizar y ordenar no deben tocar. */
    public java.util.Set<Integer> lockedOrBreed() {
        java.util.Set<Integer> s = new TreeSet<>(lockedBoxes);
        s.addAll(breedSet());
        return s;
    }

    /** Cajas de crianza de las crianzas que siguen vivas. Sin cajas generales: cada crianza elige las suyas. */
    public java.util.Set<Integer> breedSet() {
        java.util.Set<Integer> s = new TreeSet<>(breedBoxes);
        for (var e : breedBoxesBy.entrySet()) if (crianzaViva.test(e.getKey())) s.addAll(e.getValue());
        return s;
    }

    /** Crianza dueña de una caja, o null. */
    public String breedOwner(int box) {
        for (var e : breedBoxesBy.entrySet()) if (crianzaViva.test(e.getKey()) && e.getValue().contains(box)) return e.getKey();
        return null;
    }

    /** Una caja de captura nunca es de crianza: se quita la marca de captura de las cajas de crianza. */
    public boolean fixCaptureOverlap() {
        return captureBoxes.removeAll(breedSet());
    }

    /** Caja de crianza (no bloqueada): organizar y ordenar no la tocan. */
    public boolean breedBox(int box) {
        return !lockedBoxes.contains(box) && lockedOrBreed().contains(box);
    }

    /** Pareja a la que pertenece un Pokémon, o null. */
    public BreedingPair pairOf(java.util.UUID uuid) {
        if (uuid == null) return null;
        for (BreedingPair p : pairs) if (p.members.contains(uuid)) return p;
        return null;
    }
}
