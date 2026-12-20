# UHCCore (Spigot o Paper 1.21.11, Java 21)

## Compilar
    mvn clean package
El jar queda en `target/UHCCore-1.0.0.jar`. Copialo a la carpeta `plugins/` de tu servidor Spigot o Paper 1.21.11.

## Comandos
- `/team crear <nombre>` · `/team invitar <jugador>` · `/team aceptar` · `/team salir` · `/team lista`  (alias `/equipo`)
- `/uhc pvp <on|off>` — activa/desactiva el PvP (OP)
- `/uhc tprandom` — teletransporta a todos dentro del borde; los de un mismo equipo caen juntos (OP)
- `/uhc reset` — reinicia kills y equipos (OP)
- `/uhc reload` — recarga config.yml, incluida la scoreboard (OP)

## Scoreboard
Kills, equipo, estado del PvP, radio y centro del worldBorder, y distancia al borde.

## Config (`plugins/UHCCore/config.yml`)
Titulo, PvP inicial, friendly-fire, tamano maximo de equipo, margen del tp random y probabilidades extra de manzanas.
