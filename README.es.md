# Fahare Extend

[English](README.md) · **Español**

[![Build](https://github.com/edux2/Fahare_Extend/actions/workflows/build.yml/badge.svg?branch=main)](https://github.com/edux2/Fahare_Extend/actions/workflows/build.yml)

Plugin para servidores Paper de Minecraft: Java Edition. Cuando alguien muere en hardcore, la partida se acaba para
todos y empieza otra en un mundo nuevo, **sin reiniciar el servidor**.

Es una ampliación de [Fahare](https://github.com/qixils/Fahare) (**Fa**st **Ha**rdcore **Re**set), de qixils.

## Qué hace

1. Un jugador muere: cae un rayo que no hace daño, suena un trueno para todos y aparece «Nombre ha muerto».
2. A los 5 segundos se generan un Overworld, un Nether y un End nuevos, los tres con la misma semilla aleatoria.
3. Todos vuelven a empezar de cero: sin inventario, cofre de ender, experiencia ni logros.

También guarda copias de las partidas anteriores, a las que puedes volver, permite jugar con varias vidas y recuerda el
estado de la partida si se apaga el servidor.

## Compatibilidad

| Paper             | Estado                                        |
|-------------------|-----------------------------------------------|
| 26.4.1            | Probado (Paper aún publica esta versión como beta) |
| 26.3, 26.2, 26.1.2 | Probado                                      |
| 1.21.11           | Probado                                       |
| 1.21.10 o anterior | No compatible                                |

El mismo `.jar` sirve para todas. Los jugadores no tienen que instalar nada. No funciona en Fabric, Forge ni NeoForge.

## Instalación

> [!WARNING]
> Úsalo en un servidor nuevo. La partida se juega en un Overworld propio del plugin, así que el que ya tuvieras deja de
> usarse, y el Nether y el End del servidor se sustituyen en el primer reinicio de la partida.

1. Descarga el `.jar` de la [última versión](https://github.com/edux2/Fahare_Extend/releases/latest).
2. Cópialo en la carpeta `plugins` del servidor. Si tenías otra versión de Fahare, bórrala.
3. En `server.properties`, pon `difficulty=hard` para tener corazones de hardcore y deja `level-seed` vacío para que cada
   mundo sea distinto.
4. Arranca el servidor.

**Aternos** solo instala plugins de su propia biblioteca, así que no admite este `.jar`.

## Configuración

Está en `plugins/Fahare/config.yml`. Los cambios se aplican al reiniciar el servidor.

| Opción                              | Por defecto                   | Para qué sirve                                                                                          |
|-------------------------------------|-------------------------------|---------------------------------------------------------------------------------------------------------|
| `backup`                            | `true`                        | Guarda los mundos y los jugadores en `fahare-backups`. Si se desactiva, se borran para siempre.         |
| `max-backups`                       | `5`                           | Cuántas copias conservar. Las más antiguas se borran. Con `0`, o si falta la opción, se guardan todas. |
| `auto-reset`                        | `true`                        | Reinicia la partida automáticamente. Si se desactiva, solo se reinicia con `/fahare reset`.             |
| `any-death`                         | `true`                        | Basta con que muera un jugador. Si se desactiva, tienen que morir todos los conectados.                 |
| `lives`                             | `1`                           | Vidas de cada jugador. Con más de una no se muestran los corazones de hardcore.                         |
| `difficulty`                        | `""`                          | `peaceful`, `easy`, `normal` o `hard`. Vacía, se usa la de `server.properties`.                         |
| `abandoned-run-seconds`             | `60`                          | Si el último vivo se desconecta, cuánto esperarlo antes de reiniciar. Con `-1` se espera siempre.       |
| `death-effects.lightning`           | `true`                        | Rayo en el lugar de la muerte. Es solo visual.                                                          |
| `death-effects.sound`               | `true`                        | Trueno para todos los jugadores.                                                                        |
| `death-effects.title`               | `auto`                        | Texto grande. `auto` usa el idioma de cada jugador (inglés, español o árabe). También puedes escribir el tuyo, con `{player}` y colores de [MiniMessage](https://docs.papermc.io/adventure/minimessage/format/). Vacío (`""`), se oculta. |
| `death-effects.subtitle`            | `auto`                        | Texto pequeño, solo si esa muerte acaba la partida. Funciona igual que el título. |
| `death-effects.reset-delay-seconds` | `5`                           | Segundos entre la muerte y el reinicio.                                                                 |

## Comandos

| Comando                   | Permiso          | Qué hace                                        |
|---------------------------|------------------|-------------------------------------------------|
| `/fahare reset`           | `fahare.reset`   | Empieza una partida nueva ahora.                |
| `/fahare restore <copia>` | `fahare.restore` | Vuelve a una partida anterior. Mira más abajo. |

Por defecto, los dos son solo para operadores.

## Restaurar una partida

Si una partida acabó por culpa de un bug, puedes volver a ella con `/fahare restore 2026-12-31-1`. Las copias se llaman
como su fecha más un número, y el comando sugiere las que existen.

- Los tres mundos vuelven tal como estaban al reiniciarse.
- Los jugadores recuperan inventario, cofre de ender, experiencia, efectos y logros, y siguen donde estaban.
- Los eliminados recuperan una vida, con lo que llevaban al morir, en su cama o en el punto de aparición.
- La partida que estabas jugando pasa a tener su propia copia, y la restaurada se gasta. Si `backup` está desactivado,
  la partida que estabas jugando se borra.
- Quien no esté conectado recibe sus cosas al entrar.

Si no se puede crear una copia, por ejemplo porque el disco está lleno, los mundos no se reinician y la partida sigue:
quien hubiera muerto recupera una vida, con sus cosas.

Las copias hechas antes de la versión 2.1.0 solo recuperan los mundos. Una copia puede no servir en otra versión de
Minecraft.

## Limitaciones conocidas

- El servidor se congela unos segundos mientras genera los mundos. Cuanto más lento sea, más tarda.
- Las estadísticas y las recetas desbloqueadas no se reinician, así que tampoco están en las copias.

## Desarrollo

- **`core`**: las reglas del juego (vidas, fin de la partida, pasos del reinicio, semillas, copias y estado guardado). No
  depende de Minecraft. Lo que necesita de un servidor está descrito en las interfaces de `core.port`.
- **`paper`**: implementa esas interfaces usando solo la API pública de Paper, sin código específico de cada versión.

Para llevarlo a otra plataforma, como Fabric, habría que añadir un módulo junto a `paper`.

```sh
./gradlew build            # tests, comprobación con todas las versiones y .jar en paper/build/libs
./gradlew :paper:runServer # servidor de pruebas
```

Para añadir una versión de Minecraft, incluye primero su API en `paperChecked`, dentro de `gradle.properties`.

Los cambios de cada versión están en [CHANGELOG.md](CHANGELOG.md).

## Licencia

[MIT](LICENSE). Fahare fue creado por [qixils](https://github.com/qixils).
