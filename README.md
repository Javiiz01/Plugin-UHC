# UHCCore (Spigot / Paper 1.21.11, Java 21)

## Compilar
    mvn clean package
El jar queda en `target/UHCCore-1.0.0.jar`. Copialo a la carpeta `plugins/` del servidor.
(Con el flujo de GitHub Actions incluido se compila solo al subir los archivos.)

## Comandos de jugador
- `/team create <nombre>` · `/team invite <jugador>` · `/team accept` · `/team leave` · `/team list` (alias `/t`)
- La invitacion llega con un boton **[ACEPTAR]** en el chat: se acepta con un clic.
- `/tc <mensaje>` envia un mensaje solo a tu equipo. `/tc` sin mensaje activa/desactiva el chat de equipo.

## Comandos de administrador (OP)
- `/uhc start` — reparte a todos, los congela, cuenta atras y empieza la partida
- `/uhc stop` — detiene la partida
- `/uhc pvp on` activa el PvP · `/uhc pvp off` lo desactiva
- `/uhc tprandom` — teletransporte aleatorio de todos
- `/uhc scenario <cutclean|timebomb> [on|off]`
- `/uhc reset` — reinicia kills y equipos
- `/uhc reload` — recarga config.yml

Todo (scoreboard, tiempos, sonidos, escenarios, cabeza dorada...) se configura en `plugins/UHCCore/config.yml`.
