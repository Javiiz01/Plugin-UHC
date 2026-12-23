# NeoUHC

Un **plugin completo de modo de juego UHC (Ultra Hardcore)** para Spigot / Paper **1.21.11** (Java 21).
Equipos, scoreboard en vivo con temporizadores, borde que se cierra, combat log, cabezas doradas, escenarios y más.
Todo es configurable y está traducido (English / Español).

> English: ver [README.md](README.md)

## Características

- **Equipos** con líder, invitaciones (clic para aceptar), renombrar, expulsar, menú de colores, chat de equipo y coordenadas compartidas.
- **Flujo de partida**: `/uhc start` reparte a todos, los congela, cuenta atrás y empieza. Temporizador de PvP, borde que se cierra y detección del ganador.
- **Scoreboard en vivo** (kills, equipo, compañeros, tiempos, vivos y equipos vivos, borde) totalmente personalizable.
- **Tabulador** con `[equipo] Nick vida` y vida bajo el nombre; equipo sobre la cabeza y en el chat.
- **Marcador de muerte**: rayo (solo visual), cofre doble con el botín y la cabeza sobre una valla del Nether con bedrock; la cabeza conserva la skin.
- **Escenarios**: CutClean y TimeBomb (el cofre de muerte explota tras una cuenta atrás, con holograma).
- **Cabeza dorada**: 8 lingotes de oro alrededor de una cabeza de jugador → manzana dorada especial con regeneración extra (10 s de espera entre usos).
- **Sin regeneración natural** durante la partida (se cambia con `/uhc regen`).
- **Combat log** (30 s) con cuenta atrás para volver, y un **modo 1v1** opcional (sin terceros).
- **Sistema de reconexión**: quien se desconecta tiene una cuenta atrás para volver; si no, queda eliminado y su botín queda en un cofre.
- **Comandos del borde**: tamaño, centro, volver al borde inicial, cuándo empieza y velocidad (en segundos o minutos).
- **Clasificaciones** de kills y KDR.
- **Drops de hojas**: manzanas y manzanas doradas extra.
- **Idiomas**: `en` y `es` incluidos, y puedes añadir los tuyos.

## Requisitos

- Spigot o Paper **1.21.11**
- **Java 21**

## Instalación

1. Pon `NeoUHC-<versión>.jar` en la carpeta `plugins/` (quita cualquier jar antiguo de `UHCCore`).
2. Arranca el servidor. Se crea `plugins/NeoUHC/` con `config.yml` y `lang/en.yml`, `lang/es.yml`.
3. Elige el idioma con `language: en` o `es` en `config.yml` y usa `/uhc reload`.

> Tras actualizar el plugin, borra una vez `config.yml` y la carpeta `lang/` para que se regeneren con las opciones nuevas.

## Inicio rápido

```
/team create Dragones         (cada líder)
/team invite Steve            (Steve pulsa [ACEPTAR] en el chat)
/uhc scenario cutclean on     (opcional)
/uhc start                    (reparte, congela, cuenta atrás y ¡GO!)
```

El PvP se activa solo (20 min por defecto) y el borde empieza a cerrarse más tarde (45 min por defecto).
Usa `/uhc border speed 30s` para que se cierre más rápido, o `/uhc pvp on|off` para controlar el PvP a mano.

## Comandos

### Jugadores
| Comando | Descripción |
|---|---|
| `/team create <nombre>` | Crea un equipo (eres el líder) |
| `/team invite <jugador>` | Invita a un jugador (líder). Le llega un botón **[ACEPTAR]** clicable |
| `/team accept [equipo]` | Acepta una invitación (válida 60 s) |
| `/team leave` | Sales de tu equipo |
| `/team kick <jugador>` | Expulsa a un miembro (líder) |
| `/team rename <nombre>` | Cambia el nombre del equipo (líder, 30 s de espera) |
| `/team color` | Abre el menú para elegir el color del equipo (líder) |
| `/team list` | Lista de equipos |
| `/team info [equipo]` | Lista los equipos — clic en uno para ver sus miembros — o muestra un equipo |
| `/t i` | Info rápida de tu propio equipo |
| `/tc [mensaje]` | Chat de equipo. Sin mensaje activa o desactiva el modo chat de equipo |
| `/tl` | Comparte tus coordenadas con tu equipo |
| `/lb [kills\|kdr]` | Clasificación (alias `/leaderboard`, `/top`) |

Alias: `/t` = `/team`, `/teamchat` = `/tc`, `/teamloc` = `/tl`.

### Administradores (permiso `uhc.admin`, OP por defecto)
| Comando | Descripción |
|---|---|
| `/uhc start` / `/uhc stop` | Empieza (reparte + congela + cuenta atrás) o detiene la partida |
| `/uhc pvp <on\|off>` | Activa / desactiva el PvP (con sonido y título) |
| `/uhc tprandom` | Teletransporte aleatorio de todos (los compañeros caen juntos) |
| `/uhc regen <on\|off>` | Activa / desactiva la regeneración natural |
| `/uhc scenario <cutclean\|timebomb> [on\|off]` | Activa o desactiva un escenario |
| `/uhc border start <tiempo>` | Cuándo empieza a moverse el borde (en partida: desde ahora; `0` = ya) |
| `/uhc border speed <tiempo>` | Tiempo que tarda el borde en llegar al tamaño final (lo acelera si ya se mueve) |
| `/uhc border size <bloques> [segundos]` | Cambia el tamaño del borde, opcionalmente poco a poco |
| `/uhc border center <x> <z>` | Cambia el centro del borde (`~` = tu posición) |
| `/uhc border reset` | Devuelve el borde a como estaba al empezar la partida |
| `/uhc reset kills` / `/uhc reset teams` | Reinicia las kills (y muertes) / reinicia los equipos |
| `/uhc reload` | Recarga `config.yml` y los idiomas |
| `/uhc version` | Muestra la versión del plugin |

**Formato de tiempo** (`<tiempo>`): `30s` = 30 segundos, `2m` = 2 minutos, `1.5m`, `1h`. Un número solo son minutos.

## Cómo es una partida

1. `/uhc start` reinicia las kills, cura y alimenta a todos, los teletransporta (equipos juntos), los congela y cuenta atrás.
2. **¡GO!** — el PvP está desactivado hasta `game.pvp-enable-*`. La scoreboard muestra el tiempo de partida y los temporizadores.
3. El borde empieza a cerrarse en `border.shrink-start-*` hasta `border.final-size`, tardando `border.shrink-duration-*`.
4. Los muertos pasan a espectador (`game.spectator-on-death`) y dejan un marcador de muerte.
5. Cuando solo queda un equipo (o jugador), se anuncia al ganador.

**Desconexiones**: quien sale durante la partida tiene `game.reconnect-*` (5 min) para volver. Si estaba en combate, la cuenta atrás
es `combat-log.reconnect-seconds` (60 s) y el chat avisa de que morirá. Esto funciona también fuera de una partida.
Si se acaba el tiempo, su botín queda en un cofre y, al volver, se le vacía el inventario (así no se duplica nada).

## Configuración

Todo está en `plugins/NeoUHC/config.yml` (comentado). Las opciones más útiles:

| Opción | Por defecto | Qué hace |
|---|---|---|
| `language` | `en` | Archivo de idioma (`en`, `es` o el tuyo) |
| `max-team-size` | `2` | Jugadores por equipo |
| `friendly-fire` | `false` | Los compañeros pueden hacerse daño |
| `game.pvp-enable-minutes/seconds` | `20` / `0` | Tiempo hasta que se activa el PvP |
| `game.spectator-on-death` | `true` | Los muertos pasan a espectador |
| `game.disable-natural-regen` | `true` | Sin regeneración natural durante la partida |
| `border.shrink-start-minutes/seconds` | `45` / `0` | Cuándo empieza a cerrarse el borde |
| `border.shrink-duration-minutes/seconds` | `30` / `0` | Cuánto tarda en cerrarse |
| `border.final-size` | `100` | Diámetro final del borde |
| `scenarios.cutclean` / `scenarios.timebomb` | `true` / `true` | Escenarios |
| `timebomb.seconds` | `30` | Segundos hasta que explota el cofre de muerte |
| `death-lightning` / `death-pike` | `true` | Rayo y cabeza sobre una valla |
| `combat-log.enabled` / `.seconds` | `true` / `30` | Combat log |
| `combat-log.kill-on-quit` | `false` | `true` = desconectarse en combate mata al instante; `false` = cuenta atrás para volver |
| `combat-log.one-vs-one.enabled` | `false` | En combate solo puedes pelear con tu rival |
| `chat-team-prefix` | `true` | Nombre del equipo en el chat |
| `nametag.enabled` | `true` | Equipo sobre la cabeza y en el tabulador |
| `tab.enabled` / `tab.hearts-below-name` | `true` | Vida en el tabulador / bajo el nombre |
| `team.rename-cooldown-seconds` | `30` | Espera entre cambios de nombre |
| `golden-head.*` | — | Receta, espera y regeneración |
| `drops.*` | — | Manzanas extra de las hojas |
| `sounds.*` | — | Nombres de sonidos (`none` para silenciar) |

### Scoreboard y textos

- **Colores y título**: `config.yml` → `scoreboard.colors` y `scoreboard.title`.
- **Líneas**: escribe las tuyas en `config.yml` → `scoreboard.lines` (déjalo en `[]` para usar las del idioma).
- **Mensajes**: `plugins/NeoUHC/lang/<idioma>.yml`. Usa códigos de color con `&`.

Placeholders de la scoreboard: `%player% %kills% %team% %team_members% %pvp% %pvp_timer% %time% %border_timer% %alive% %alive_teams%
%border_radius% %border_min_x% %border_max_x% %border_min_z% %border_max_z% %border_center_x% %border_center_z% %border_distance% %online%`
y los colores `%c_label% %c_value% %c_team% %c_on% %c_off% %c_muted% ...` (mira los comentarios de los archivos).

### Añadir un idioma
Copia `lang/en.yml` a `lang/<código>.yml`, tradúcelo, pon `language: <código>` y usa `/uhc reload`.

## Compilar

```
mvn clean package
```
El jar se crea en `target/NeoUHC-<versión>.jar` (la versión sale del `pom.xml` y también se usa en `plugin.yml`).
El flujo de GitHub Actions incluido (`.github/workflows/build.yml`) lo compila solo al subir los archivos.

## Problemas frecuentes

- **Falta alguna opción en mi config**: borra una vez `config.yml` y `lang/` tras actualizar, para que se regeneren.
- **El equipo no sale en el tabulador**: otro plugin de tab (por ejemplo TAB) puede estar sobrescribiéndolo; desactiva su gestión del tabulador.
- **No puedo soltar items**: los muertos son espectadores (`game.spectator-on-death`) y un espectador no puede soltar items. Si la consola
  muestra *"Dropping an item was cancelled ... by ANOTHER plugin"*, otro plugin lo está bloqueando.
- **Carpeta antigua `UHCCore`**: el plugin se renombró; la carpeta de datos ahora es `plugins/NeoUHC`.

## Historial de versiones

- **1.4.0** — Renombrado a **NeoUHC**. `/tl` comparte tus coordenadas con el equipo. Equipo y número de vida en el tabulador.
  TimeBomb activado por defecto. Los tiempos del borde aceptan segundos (`30s`). La cuenta atrás por desconexión en combate funciona también fuera de partida.
- **1.3.0** — Comandos del borde (size, center, reset), combat log y modo 1v1, equipo en el chat, rename/kick/color/info de equipos,
  clasificaciones, tab con vida, cabeza sobre valla, cuenta atrás de reconexión, equipos de 2 por defecto.
- **1.2.0** — Archivos de idioma (en/es), colores de la scoreboard, equipo sobre la cabeza, rayo al morir, cofre de muerte.
- **1.1.0** — `/uhc start`, temporizadores, cabeza dorada, CutClean, TimeBomb, chat de equipo, reconexión.
- **1.0.0** — Primera versión.
