# NeoUHC

UHC plugin for Minecraft 1.21 (Spigot / Paper, Java 21). Teams, scoreboard, timers, combat log,
scenarios, spectator menu and game saving.

Spanish version: [README.es.md](README.es.md)

## Installation

1. Stop the server.
2. Remove the old NeoUHC jar from `plugins/`.
3. Add `NeoUHC-1.5.1.jar` and start the server.

Your `config.yml` is kept when you update. New options work with their default values; to see them in the
file, rename your config, restart and copy your changes over.

## Commands

### Players

| Command | Description |
|---|---|
| `/uhc help` | Commands you can use |
| `/uhc version` | Plugin and server version |
| `/team create <name>` | Create a team (3 to 16 characters) |
| `/team invite <player>`, `/team accept` | Invite and join |
| `/team leave` | Leave your team (leaders use `disband`) |
| `/team disband` | Disband the team (leader) |
| `/team leader <player>` | Pass the leadership (leader) |
| `/team kick`, `rename`, `color` | Manage your team (leader) |
| `/team list`, `/team info` | See the teams |
| `/tc`, `/tl` | Team chat and coordinates |
| `/leaderboard kills` (`/lb`) | Kill ranking |
| `/spectate` (`/spec`) | Teleport to alive players (spectators) |

Teams are locked while a game is running.

### Admins (`uhc.admin`, OP by default)

| Command | Description |
|---|---|
| `/uhc party start` | Spread the teams and start the game |
| `/uhc party stop` | Stop the game |
| `/uhc party reset` | Reset game, timers, kills, border and scoreboard (teams are kept) |
| `/uhc check` | What is missing before starting |
| `/uhc resume` | Continue a saved game |
| `/uhc teams random [size]` | Put players without a team into random teams |
| `/uhc pvp <on\|off>` | Turn PvP on or off |
| `/uhc pvp time <time>` | When PvP turns on |
| `/uhc regen <on\|off>` | Turn natural regeneration on or off |
| `/uhc regen time <time>` | When natural regeneration turns off |
| `/uhc border <start\|speed\|size\|center\|reset>` | Border control |
| `/uhc scenario <name> [on\|off]` | Scenarios |
| `/uhc tprandom` | Random teleport by teams |
| `/uhc reset <kills\|teams>` | Clear kills or teams |
| `/uhc reload` | Reload the configuration |

Times are written as `30s`, `10m` or `1h`. A number alone means minutes. During a game they count from
the moment you run the command.

## Scenarios

Scenarios are extra rules for the game. `/uhc scenario` shows which ones are on.

| Scenario | Effect |
|---|---|
| `cutclean` | Ores drop already smelted and animals drop cooked food |
| `timebomb` | The death chest explodes after 30 seconds |

`/uhc scenario cutclean` toggles it; add `on` or `off` to set it. The change lasts until a reload or restart.
To keep it, edit `scenarios` in `config.yml`.

## Features

- **Natural regeneration timer:** turns off 10 minutes after the start. The scoreboard counts down and a
  title warns everyone. Set it with `game.regen-disable-minutes` / `seconds` or `/uhc regen time`.
- **Initial protection:** 30 seconds without damage.
- **Tracker:** craft a player head with a compass. Right click shows the closest enemy.
- **Anti-camping:** a team that stays within 30 blocks for 5 minutes (with PvP on) is revealed.
- **Victory:** the surviving members of the winning team get fireworks.
- **Automatic teams:** set `teams.auto-on-start: true`.
- **Saving:** the game is saved every 5 seconds. After a restart use `/uhc resume`. TimeBomb countdowns and
  combat log are not restored.

## Scoreboard

Edit the `scoreboard` section of `config.yml`: title, refresh rate, colors, lines and texts. The available
placeholders are listed in the file. `%regen_timer%` shows the regeneration countdown.

## Building

`mvn package` with Java 21.

## Version history

### 1.5.1
- Added `/uhc help`, available to every player.
- Added the natural regeneration timer, its on-screen warning and `/uhc regen time`.
- `/lb` is back.
- New console, join and `/uhc version` messages showing the plugin and server versions.
- Fixed the custom border and PvP texts in `scoreboard.texts`.
- README in English and Spanish.

### 1.5.0
- `/uhc party start|stop|reset`, `/uhc check`, `/uhc resume`, `/uhc teams random` and `/uhc pvp time`.
- `/team disband` and `/team leader`. Leaders can no longer use `/team leave`.
- Teams locked during a game; names need at least 3 characters.
- Spectator menu, tracker, initial protection, anti-camping, game saving and victory fireworks.
- Teams are kept apart in the random teleport.
- The ranking shows kills only.
- Configurable scoreboard.
- Fixed the scoreboard staying stuck after a game and killers losing their combat timer.

### 1.0.0
- Base version.
