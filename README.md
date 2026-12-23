# NeoUHC

A complete **UHC (Ultra Hardcore) game mode plugin** for Spigot / Paper **1.21.11** (Java 21).
Teams, a live scoreboard with timers, a shrinking border, combat log, golden heads, scenarios and more —
everything is configurable and translated (English / Español).

> Español: see [README.es.md](README.es.md)

## Features

- **Teams** with leader, invitations (click to accept), rename, kick, color menu, team chat and shared coordinates.
- **Game flow**: `/uhc start` spreads everyone, freezes them, counts down and starts. Automatic PvP timer, shrinking border, winner detection.
- **Live scoreboard** (kills, team, teammates, timers, alive players/teams, border) fully customizable.
- **Tab list** with `[team] Nick health` and health under the player name; team name above the head and in the chat.
- **Death marker**: lightning (visual only), a double chest with the loot and the head on a nether brick fence over bedrock; the head keeps the player's skin.
- **Scenarios**: CutClean and TimeBomb (the death chest explodes after a countdown, with a hologram).
- **Golden Head**: 8 gold ingots around a player head → a special golden apple with extra regeneration (10 s cooldown between uses).
- **Natural regeneration off** during games (toggle with `/uhc regen`).
- **Combat log** (30 s) with a reconnect countdown, plus an optional **1v1 mode** (no third parties).
- **Reconnect system**: disconnected players get a countdown to come back; if they don't, they are eliminated and their loot stays in a chest.
- **Border commands**: size, center, reset to the starting border, start time and speed (in seconds or minutes).
- **Leaderboards** for kills and KDR.
- **Leaves drops**: extra apples and golden apples.
- **Languages**: `en` and `es` included, add your own.

## Requirements

- Spigot or Paper **1.21.11**
- **Java 21**

## Installation

1. Put `NeoUHC-<version>.jar` in your server's `plugins/` folder (remove any old `UHCCore` jar).
2. Start the server. `plugins/NeoUHC/` is created with `config.yml` and `lang/en.yml`, `lang/es.yml`.
3. Pick the language with `language: en` or `es` in `config.yml`, then `/uhc reload`.

> After updating the plugin, delete `config.yml` and the `lang/` folder once so they are regenerated with the new options.

## Quick start

```
/team create Dragons          (each player/leader)
/team invite Steve            (Steve clicks [ACCEPT] in the chat)
/uhc scenario cutclean on     (optional)
/uhc start                    (spread, freeze, countdown, GO!)
```

PvP turns on automatically (default 20 min) and the border starts closing later (default 45 min).
Use `/uhc border speed 30s` to make it close faster, or `/uhc pvp on|off` to control PvP by hand.

## Commands

### Players
| Command | Description |
|---|---|
| `/team create <name>` | Create a team (you become the leader) |
| `/team invite <player>` | Invite a player (leader). They get a clickable **[ACCEPT]** |
| `/team accept [team]` | Accept an invitation (valid 60 s) |
| `/team leave` | Leave your team |
| `/team kick <player>` | Kick a member (leader) |
| `/team rename <name>` | Rename the team (leader, 30 s cooldown) |
| `/team color` | Open the color menu to choose the team color (leader) |
| `/team list` | List the teams |
| `/team info [team]` | List the teams — click one to see its members — or show a team |
| `/t i` | Quick info of your own team |
| `/tc [message]` | Team chat. Without a message it toggles team-chat mode |
| `/tl` | Share your coordinates with your team |
| `/lb [kills\|kdr]` | Leaderboard (aliases `/leaderboard`, `/top`) |

Aliases: `/t` = `/team`, `/teamchat` = `/tc`, `/teamloc` = `/tl`.

### Administrators (permission `uhc.admin`, OP by default)
| Command | Description |
|---|---|
| `/uhc start` / `/uhc stop` | Start (spread + freeze + countdown) or stop the game |
| `/uhc pvp <on\|off>` | Enable / disable PvP (with sound and title) |
| `/uhc tprandom` | Random teleport for everyone (teammates land together) |
| `/uhc regen <on\|off>` | Enable / disable natural regeneration |
| `/uhc scenario <cutclean\|timebomb> [on\|off]` | Toggle a scenario |
| `/uhc border start <time>` | When the border starts moving (in game: from now; `0` = now) |
| `/uhc border speed <time>` | Time the border takes to reach its final size (speeds it up if already moving) |
| `/uhc border size <blocks> [seconds]` | Set the border size, optionally gradually |
| `/uhc border center <x> <z>` | Set the border center (`~` = your position) |
| `/uhc border reset` | Restore the border to how it was when the game started |
| `/uhc reset kills` / `/uhc reset teams` | Reset kills (and deaths) / reset teams |
| `/uhc reload` | Reload `config.yml` and the language files |
| `/uhc version` | Show the plugin version |

**Time format** (`<time>`): `30s` = 30 seconds, `2m` = 2 minutes, `1.5m`, `1h`. A number alone means minutes.

## How a game works

1. `/uhc start` resets kills, heals and feeds everyone, teleports everyone (teams together), freezes them and counts down.
2. **GO!** — PvP is off until `game.pvp-enable-*`. The scoreboard shows the game time and the timers.
3. The border starts shrinking at `border.shrink-start-*` down to `border.final-size`, taking `border.shrink-duration-*`.
4. Dead players become spectators (`game.spectator-on-death`) and leave a death marker.
5. When only one team (or player) is left, the winner is announced.

**Disconnects**: a player who leaves during a game has `game.reconnect-*` (5 min) to return. If they were in combat the countdown
is `combat-log.reconnect-seconds` (60 s) and the chat warns that they will die. This works even outside a game.
If the time runs out their loot is left in a chest and, when they come back, their inventory is cleared (so nothing is duplicated).

## Configuration

Everything is in `plugins/NeoUHC/config.yml` (commented). The most useful options:

| Option | Default | What it does |
|---|---|---|
| `language` | `en` | Language file (`en`, `es`, or your own) |
| `max-team-size` | `2` | Players per team |
| `friendly-fire` | `false` | Teammates can hurt each other |
| `game.pvp-enable-minutes/seconds` | `20` / `0` | Time until PvP turns on |
| `game.spectator-on-death` | `true` | Dead players become spectators |
| `game.disable-natural-regen` | `true` | No natural regeneration during games |
| `border.shrink-start-minutes/seconds` | `45` / `0` | When the border starts closing |
| `border.shrink-duration-minutes/seconds` | `30` / `0` | How long it takes to close |
| `border.final-size` | `100` | Final border diameter |
| `scenarios.cutclean` / `scenarios.timebomb` | `true` / `true` | Scenarios |
| `timebomb.seconds` | `30` | Seconds before the death chest explodes |
| `death-lightning` / `death-pike` | `true` | Lightning and head-on-a-fence marker |
| `combat-log.enabled` / `.seconds` | `true` / `30` | Combat log |
| `combat-log.kill-on-quit` | `false` | `true` = logging out in combat kills instantly; `false` = countdown to return |
| `combat-log.one-vs-one.enabled` | `false` | While in combat you can only fight your opponent |
| `chat-team-prefix` | `true` | Team name in the chat |
| `nametag.enabled` | `true` | Team above the head and in the tab list |
| `tab.enabled` / `tab.hearts-below-name` | `true` | Health in the tab list / under the name |
| `team.rename-cooldown-seconds` | `30` | Rename cooldown |
| `golden-head.*` | — | Recipe on/off, cooldown, regeneration level/duration |
| `drops.*` | — | Extra apples from leaves |
| `sounds.*` | — | Sound names (use `none` to mute) |

### Scoreboard and texts

- **Colors and title**: `config.yml` → `scoreboard.colors` and `scoreboard.title`.
- **Lines**: write your own in `config.yml` → `scoreboard.lines` (leave `[]` to use the language file's lines).
- **Messages**: `plugins/NeoUHC/lang/<language>.yml`. Use `&` color codes.

Scoreboard placeholders: `%player% %kills% %team% %team_members% %pvp% %pvp_timer% %time% %border_timer% %alive% %alive_teams%
%border_radius% %border_min_x% %border_max_x% %border_min_z% %border_max_z% %border_center_x% %border_center_z% %border_distance% %online%`
and color tokens `%c_label% %c_value% %c_team% %c_on% %c_off% %c_muted% ...` (see the comments in the files).

### Add a language
Copy `lang/en.yml` to `lang/<code>.yml`, translate it, set `language: <code>` and run `/uhc reload`.

## Building

```
mvn clean package
```
The jar is created at `target/NeoUHC-<version>.jar` (the version comes from `pom.xml` and is also used by `plugin.yml`).
The included GitHub Actions workflow (`.github/workflows/build.yml`) builds it automatically when you push.

## Troubleshooting

- **A command does nothing / my config is missing options**: delete `config.yml` and `lang/` once after updating so they are regenerated.
- **Team not showing in the tab list**: another tab plugin (e.g. TAB) may be overriding the tab list; disable its tab-list management.
- **I can't drop items**: dead players are spectators (`game.spectator-on-death`) and spectators cannot drop items. If the console
  shows *"Dropping an item was cancelled ... by ANOTHER plugin"*, a different plugin is blocking it.
- **Old `UHCCore` folder**: the plugin was renamed; the data folder is now `plugins/NeoUHC`.

## Version history

- **1.4.0** — Renamed to **NeoUHC**. `/tl` shares your coordinates with the team. Team prefix and health number in the tab list.
  TimeBomb enabled by default. Border times accept seconds (`30s`). Combat-log disconnect countdown works outside games too.
- **1.3.0** — Border commands (size, center, reset), combat log and 1v1 mode, team name in chat, team rename/kick/color/info,
  leaderboards, tab with health, head on a fence, reconnect countdown, default team size 2.
- **1.2.0** — Language files (en/es), scoreboard colors, team above the head, death lightning, death chest.
- **1.1.0** — `/uhc start`, timers, golden head, CutClean, TimeBomb, team chat, reconnect.
- **1.0.0** — First version.
