# Crianza dentro de OrganizerPC (1.3.0)

## Por qué

Hoy la crianza con la PC depende de la página de la wiki y de WikiDiosesmonViewer. El jugador quiere planificar
y seguir la crianza dentro del mod, con la misma lógica de la página pero hecha para el mod: más rápida en armar
la cadena y en reconocer lo que nace.

## Qué se construye

1. **Motor de crianza en Java** (`core/crianza`), copia fiel de la página (`motor.js`, `crianza-pc.js`, partes de
   `configurador.js`, `datos.js`, `safari-rec.js`, `stock-pc.js`):
   - regla del servidor: la cría hereda los IV que los dos padres tienen iguales más el IV del brazal de cada uno;
   - `planPC` (mejor ruta con los Pokémon reales), `buildChain`, `candidato`/`asignar`, `repartirPorPrioridad`,
     `seguirPlanes`, opciones (Pokémon con más IV), números C1, C2…;
   - datos de especies y del Safari empaquetados en el jar desde los mismos archivos que usa la página
     (`pokedex/datos.js`, `datos-extra.js`, `datos/safari.js`), así el resultado es el mismo.
   - Optimizado: IV como máscara de bits, memo por subconjunto, cálculo fuera del hilo de dibujo.
2. **Planificar crianza**: ventana fija en el centro (no se arrastra), con los pasos de la página:
   Tu Pokémon → Tipo de crianza → Estadísticas → Tu hembra → Resultado (Resumen, Parejas, Cadena).
   Poco texto e íconos; explicaciones en tooltips de varias líneas.
3. **Pasos a seguir**: ventanita con la pareja que toca, se activa o no.
4. **Mover paneles**: modo edición para arrastrar la barra de arriba, el panel derecho y los Pasos, con cuadrícula,
   imán a bordes y Shift para mover libre. Se guarda en la config.
5. La página deja de usarse: se quita la lectura de `parejas.json`; queda solo «Descargar .txt».

## Arreglos pedidos

- **Caja bloqueada**: un Pokémon movido a una caja bloqueada, marcado No usar o en una pareja manual no se
  vuelve a tomar. Si estaba en un cruce sin empezar, su lugar queda libre y se rellena con otro. Moverlo a una caja
  bloqueada no cuenta como que se fue a criar (el mod ve toda la PC, no solo el stock).
- **Evento shiny**: opción «Seguir con shiny». Si una cría nace shiny: Sí = sigue la crianza con ella; No = se guarda
  y hay que criar otra. Antes se quedaba trabada en «Evoluciona la cría». También vale para shinies del stock.
  Lo mismo con crías castradas o de otro tamaño: nunca traban el paso, se avisa y se cría otra.
- **Misma rama al elegir otra vez**: «Elegir otra vez» y «Buscar los que faltan» mantienen la forma de la cadena
  y los Pokémon ya puestos si siguen siendo igual de buenos. Los cruces criando o hechos nunca se pierden.
- **Sin sexo con sin sexo** (Golett con Bronzong): no se da por hecho cuál va de hembra. La cría puede salir de
  cualquiera de los dos. Si el paso es de tu línea y sale la otra especie, se avisa, la cría queda libre y ese paso
  se vuelve a armar; fuera de la línea, la cría vale si cruza con su pareja siguiente.

## Fuera de alcance

- Sincronizar el avance con la cuenta de Discord.
- Cambios en la página o en WikiDiosesmonViewer.
- Modos de la página sin PC (stock manual, «Ya tengo breeders»).

## Entrega

Versión 1.3.0. Se compila, se instala en la carpeta de mods cuando el juego está cerrado y no se publica hasta
que el usuario lo diga.
