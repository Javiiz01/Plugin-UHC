# UHCCore (Spigot / Paper 1.21.11, Java 21)

## Build
    mvn clean package
The jar is created at `target/UHCCore-1.0.0.jar`. Copy it to the server's `plugins/` folder.
(With the included GitHub Actions workflow it is built automatically when you upload the files.)

## Languages
`plugins/UHCCore/lang/en.yml` (English) and `es.yml` (Español) are created on first start.
Choose one with `language: en` / `language: es` in `config.yml`, then `/uhc reload`.
Messages, titles and the whole scoreboard (lines, colors) are edited in the language file.
To add a language, copy `en.yml` to `lang/<code>.yml`, translate it and set `language: <code>`.

## Player commands
- `/team create <name>` · `/team invite <player>` · `/team accept` · `/team leave` · `/team list` · `/team info [team]` (alias `/t`)
- Invitations arrive with an **[ACCEPT]** button in chat: click it to join.
- `/tc <message>` sends a message to your team only. `/tc` alone toggles team chat mode.

## Admin commands (OP)
- `/uhc start` — spread everyone, freeze, count down and start the game
- `/uhc stop` — stop the game
- `/uhc pvp on` enables PvP · `/uhc pvp off` disables it
- `/uhc tprandom` — random teleport for everyone
- `/uhc scenario <cutclean|timebomb> [on|off]`
- `/uhc reset` (everything) · `/uhc reset kills` · `/uhc reset teams` · `/uhc reset all`
- `/uhc reload` — reload config.yml and the language files
