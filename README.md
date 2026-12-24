# NeoUHC 1.5.0

UHC plugin for Minecraft 1.21 (Spigot/Paper, Java 21): teams, scoreboard, timers, combat log, scenarios, spectator, tracker, and match saving.

## Installation

1. Stop the server.
2. In `plugins/`.
3. Copy `NeoUHC-1.5.0.jar` and start the server.

If you already had NeoUHC, your `config.yml` is preserved: new options use their default values, though they will not appear written in the file. To see them, rename `plugins/NeoUHC/config.yml`, restart, and copy your changes into the new file. For Spanish, use `language: es`.

## Admin commands (`uhc.admin`)

| Command | What it does |
| --- | --- |
| `/uhc party start` | Distributes, freezes, counts down, and starts |
| `/uhc party stop` | Stops the match |
| `/uhc party reset` | Resets match, timers, kills, PvP, border, and scoreboard (keeps teams) |
| `/uhc check` | Shows what is missing before starting |
| `/uhc resume` | Continues a saved match |
| `/uhc teams random [size]` | Forms random teams with players who do not have a team |
| `/uhc pvp <on\|off>` | Enables or disables PvP |
| `/uhc pvp time <time>` | Changes when PvP activates (`30s`, `10m`, `1h`; a plain number is minutes). During a match, it counts from now |
| `/uhc tprandom` | Random teleport, each team in a different spot |
| `/uhc scenario <cutclean\|timebomb> [on\|off]` | Enables or disables scenarios (see below) |
| `/uhc border ...` | Controls the border |
| `/uhc regen <on\|off>` | Natural regeneration |
| `/uhc reset <kills\|teams>` | Resets kills or teams |
| `/uhc reload` / `/uhc version` | Reloads the configuration / shows the version |

## What is `/uhc scenario`?

**Scenarios** are special rules that change how the match is played. This command toggles them on or off without restarting the server.

| Scenario | Effect |
| --- | --- |
| `cutclean` | Ores drop already smelted (iron, gold, copper, ancient debris) and animals drop cooked food |
| `timebomb` | The chest left behind when a player dies explodes after a countdown (30 s by default) |

* `/uhc scenario` shows which ones are active.
* `/uhc scenario cutclean` toggles it (turns it off if active, and vice versa).
* `/uhc scenario timebomb off` turns it off. The change lasts until `/uhc reload` or a restart; to make it permanent, edit `scenarios` in `config.yml`.

## Player commands

| Command | What it does |
| --- | --- |
| `/team create <name>` | Creates a team (3 to 16 characters) |
| `/team invite <player>`, `/team accept` | Invite and accept |
| `/team leave` | Leave (the leader cannot: use `disband`) |
| `/team disband` | Disbands the team (leader only) |
| `/team leader <player>` | Transfers leadership (leader only) |
| `/team kick`, `rename`, `color`, `list`, `info` | Team management |
| `/tc`, `/tl` | Team chat and coordinates |
| `/leaderboard kills` | Top kills |
| `/spectate` (`/spec`) | Spectator menu: warp to living players and view their teams |

While a match is in progress, you cannot leave, disband, or kick from a team.

## Mechanics

* **Initial protection:** 30 s with no damage after the countdown (`game.protection-seconds`).
* **Combat log:** killing someone keeps your combat timer.
* **Tracker:** player head + compass in the crafting table. Right-clicking shows the nearest enemy in your dimension: coordinates, distance, height, and an arrow pointing where to go based on where you are facing (30 s cooldown).
* **Anti-camping:** if a team does not leave a 30-block radius for 5 minutes (with PvP active), their location is announced. Warns 1 minute beforehand.
* **Victory:** only surviving members of the winning team receive fireworks (they deal no damage).
* **Automatic teams:** with `teams.auto-on-start: true`, teams are formed on start.

## Save and resume

The match is saved every 5 seconds to `plugins/NeoUHC/saved-game.yml`. After a shutdown, use `/uhc resume`. Players who haven't returned have the normal reconnect window. TimeBomb countdowns and combat log are not recovered. Starting another match, `party stop`, or `party reset` deletes the save.

## Scoreboard

Everything is edited in `config.yml`, under the `scoreboard` section: enable/hide, refresh rate, title, lines, texts, and colors. Placeholders are listed in the same file. Applies with `/uhc reload`.

## Build

`mvn package` (Java 21). The code in `src/` was reconstructed from the 1.4.0 `.jar`, so it does not preserve the original comments.

## Changelog

### 1.5.0

**Added**

* `/uhc pvp time`, `/uhc check`, `/uhc resume`, and `/uhc teams random`.
* `/uhc party start|stop|reset` (replaces `/uhc start` and `/uhc stop`).
* `/team disband` and `/team leader`; warning when disbanding a team.
* Spectator menu (`/spec`), tracker, initial protection, and anti-camping.
* Automatic teams on start (optional).
* Match saving.
* Fireworks for surviving winners.

**Changed**

* Leaders can no longer use `/team leave`.
* Teams locked during a match.
* Team names must be at least 3 characters.
* Random TP separates teams from one another (`tp-min-team-distance`).
* `/leaderboard kills` shows kills only; KDR and `/leaderboard kdr` were removed.
* Customizable scoreboard in `config.yml`.
* New tracker message with direction, arrow, distance, and height.
* Leaderboard opens only with `/leaderboard` (no `/leaderboards`, `/lb`, or `/top`).

**Fixed**

* `/uhc party reset` clears the scoreboard left stuck after a match ends.
* Killing a player no longer clears your combat log.
* Combat log and pending reconnections are cleared when a match ends.
* Removed old UHCCore files inside the `.jar`.

### 1.4.0

* Base version.
