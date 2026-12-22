# UHCCore (Spigot / Paper 1.21.11, Java 21)

## Build
    mvn clean package
The jar is created at `target/UHCCore-1.0.0.jar`. Copy it to the server's `plugins/` folder.
(With the included GitHub Actions workflow it is built automatically when you upload the files.)

## Languages
`plugins/UHCCore/lang/en.yml` (English) and `es.yml` (Español) are created on first start.
Choose one with `language: en` / `language: es` in `config.yml`, then `/uhc reload`.
Messages and titles are edited in the language file. Scoreboard colors/title are in `config.yml` (scoreboard section).
To add a language, copy `en.yml` to `lang/<code>.yml`, translate it and set `language: <code>`.

## Player commands
- `/team create|invite|accept|leave|list|info|kick|rename|color` (alias `/t`) · `/t i` = quick info of your team · `/team info` lists the teams, click one to see its members
- `/team rename <name>` (30 s cooldown) · `/team kick <player>` · `/team color` (opens a color menu) — leader only
- `/tl` — coordinates of your teammates · `/lb [kills|kdr]` — leaderboards
- Invitations arrive with an **[ACCEPT]** button in chat: click it to join.
- `/tc <message>` sends a message to your team only. `/tc` alone toggles team chat mode.

## Admin commands (OP)
- `/uhc start` — spread everyone, freeze, count down and start the game
- `/uhc stop` — stop the game
- `/uhc pvp on` enables PvP · `/uhc pvp off` disables it
- `/uhc tprandom` — random teleport for everyone
- `/uhc scenario <cutclean|timebomb> [on|off]` (a death chest always appears; TimeBomb makes it explode)
- `/uhc border start <minutes>` · `/uhc border speed <minutes>` — when the border starts moving / how fast it closes
- `/uhc border size <blocks> [seconds]` · `/uhc border center <x> <z>` (`~` = your position) · `/uhc border reset` (back to the start)
- `/uhc regen <on|off>` — natural regeneration
- `/uhc reset kills` · `/uhc reset teams`
- `/uhc reload` — reload config.yml and the language files
- `/uhc version` — plugin version

## Other features
- **Combat log** (`combat-log` in config.yml): 30 seconds in combat; logging out kills you. Optional **1v1 mode** (disabled by default): while in combat you can only fight your opponent.
- **Death marker**: a double chest with the loot and the head on a nether brick fence over bedrock.
- **Team name in chat** (`chat-team-prefix`, enabled by default).

## Version history
- 1.3.0 — border commands (size, center, reset), combat log (+ optional 1v1 mode), team name in chat, team rename/kick/color/info, /tl, leaderboards, tab with hearts and ping, head on a fence, disconnect countdown, default team size 2
- 1.2.0 — language files (en/es), scoreboard colors, team above the head and in the tab list, death lightning, death chest
- 1.1.0 — /uhc start, timers, golden head, CutClean, TimeBomb, team chat, reconnect
- 1.0.0 — first version
