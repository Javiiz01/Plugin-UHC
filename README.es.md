# NeoUHC 1.5.0

Plugin UHC para Minecraft 1.21 (Spigot/Paper, Java 21): equipos, scoreboard, temporizadores,
combat log, escenarios, espectador, rastreador y guardado de partidas.

## Instalación

1. Apaga el servidor.
2. En `plugins/`, borra el `.jar` anterior (y cualquier `UHCCore*.jar` o carpeta `plugins/UHCCore` que quede).
3. Copia `NeoUHC-1.5.0.jar` y enciende el servidor.

Si ya tenías NeoUHC, tu `config.yml` se conserva: las opciones nuevas funcionan con sus valores por
defecto, pero no aparecen escritas en el archivo. Para verlas, renombra `plugins/NeoUHC/config.yml`,
reinicia y copia tus cambios al archivo nuevo. Para español usa `language: es`.

## Comandos de administración (`uhc.admin`)

| Comando | Qué hace |
|---|---|
| `/uhc party start` | Reparte, congela, cuenta atrás y empieza |
| `/uhc party stop` | Detiene la partida |
| `/uhc party reset` | Reinicia partida, temporizadores, kills, PvP, borde y scoreboard (mantiene los equipos) |
| `/uhc check` | Muestra qué falta antes de empezar |
| `/uhc resume` | Continúa una partida guardada |
| `/uhc teams random [tamaño]` | Arma equipos al azar con quienes no tienen equipo |
| `/uhc pvp <on\|off>` | Activa o desactiva el PvP |
| `/uhc pvp time <tiempo>` | Cambia cuándo se activa el PvP (`30s`, `10m`, `1h`; un número solo son minutos). En partida cuenta desde ahora |
| `/uhc tprandom` | Teletransporte aleatorio, cada equipo en un lugar distinto |
| `/uhc scenario <cutclean\|timebomb> [on\|off]` | Activa o desactiva escenarios (ver abajo) |
| `/uhc border ...` | Controla el borde |
| `/uhc regen <on\|off>` | Regeneración natural |
| `/uhc reset <kills\|teams>` | Reinicia kills o equipos |
| `/uhc reload` / `/uhc version` | Recarga la configuración / muestra la versión |

## ¿Qué es `/uhc scenario`?

Los **escenarios** son reglas especiales que cambian cómo se juega la partida. Este comando los
enciende o apaga sin reiniciar el servidor.

| Escenario | Efecto |
|---|---|
| `cutclean` | Los minerales salen ya fundidos (hierro, oro, cobre, escombros ancestrales) y los animales sueltan la comida cocida |
| `timebomb` | El cofre que queda al morir un jugador explota tras una cuenta atrás (30 s por defecto) |

- `/uhc scenario` muestra cuáles están activos.
- `/uhc scenario cutclean` lo cambia (si estaba activo lo apaga, y al revés).
- `/uhc scenario timebomb off` lo apaga. El cambio dura hasta `/uhc reload` o un reinicio;
  para dejarlo fijo edita `scenarios` en `config.yml`.

## Comandos de jugadores

| Comando | Qué hace |
|---|---|
| `/team create <nombre>` | Crea un equipo (3 a 16 caracteres) |
| `/team invite <jugador>`, `/team accept` | Invitar y aceptar |
| `/team leave` | Salir (el líder no puede: usa `disband`) |
| `/team disband` | Disuelve el equipo (solo líder) |
| `/team leader <jugador>` | Pasa el liderazgo (solo líder) |
| `/team kick`, `rename`, `color`, `list`, `info` | Gestión del equipo |
| `/tc`, `/tl` | Chat de equipo y coordenadas |
| `/leaderboard kills` | Top de kills |
| `/spectate` (`/spec`) | Menú para espectadores: ir a los vivos y ver sus equipos |

Con la partida en curso no se puede salir, disolver ni expulsar de un equipo.

## Mecánicas

- **Protección inicial:** 30 s sin daño tras la cuenta atrás (`game.protection-seconds`).
- **Combat log:** al matar a alguien conservas tu tiempo en combate.
- **Rastreador:** cabeza de jugador + brújula en la mesa de crafteo. Clic derecho muestra al
  enemigo más cercano en tu dimensión: coordenadas, distancia, altura y una flecha que indica hacia
  dónde ir según hacia dónde miras (espera de 30 s).
- **Anti-camping:** si un equipo no sale de un radio de 30 bloques durante 5 minutos (con PvP activo),
  se anuncia su ubicación. Avisa 1 minuto antes.
- **Victoria:** solo los integrantes del equipo ganador que sigan vivos reciben fuegos artificiales
  (no hacen daño).
- **Equipos automáticos:** con `teams.auto-on-start: true` se arman al empezar.

## Guardar y reanudar

La partida se guarda cada 5 segundos en `plugins/NeoUHC/saved-game.yml`. Tras un cierre, usa
`/uhc resume`. Quien no haya vuelto tiene el tiempo normal de reconexión. No se recuperan las cuentas
atrás de TimeBomb ni el combat log. Empezar otra partida, `party stop` o `party reset` borran el guardado.

## Scoreboard

Todo se edita en `config.yml`, sección `scoreboard`: activar/ocultar, velocidad de refresco, título,
líneas, textos y colores. Los placeholders están listados en el mismo archivo. Aplica con `/uhc reload`.

## Compilar

`mvn package` (Java 21). El código de `src/` se reconstruyó a partir del `.jar` 1.4.0, por lo que no
conserva los comentarios originales.

## Historial de versiones

### 1.5.0
**Nuevo**
- `/uhc pvp time`, `/uhc check`, `/uhc resume` y `/uhc teams random`.
- `/uhc party start|stop|reset` (reemplaza a `/uhc start` y `/uhc stop`).
- `/team disband` y `/team leader`; aviso al disolver un equipo.
- Menú de espectador (`/spec`), rastreador, protección inicial y anti-camping.
- Equipos automáticos al empezar (opcional).
- Guardado de la partida.
- Fuegos artificiales para los ganadores que sigan vivos.

**Cambios**
- El líder ya no puede usar `/team leave`.
- Equipos bloqueados durante la partida.
- Nombres de equipo de al menos 3 caracteres.
- El TP aleatorio separa a los equipos entre sí (`tp-min-team-distance`).
- `/leaderboard kills` muestra solo las kills; se eliminaron el KDR y `/leaderboard kdr`.
- Scoreboard personalizable desde `config.yml`.
- Nuevo mensaje del rastreador, con dirección, flecha, distancia y altura.
- El ranking se abre solo con `/leaderboard` (sin `/leaderboards`, `/lb` ni `/top`).

**Correcciones**
- `/uhc party reset` limpia la scoreboard que quedaba pegada al terminar.
- Matar a un jugador ya no quita tu combat log.
- Al terminar la partida se limpian el combat log y las reconexiones pendientes.
- Eliminados los archivos antiguos de UHCCore dentro del `.jar`.

### 1.4.0
- Versión base.
