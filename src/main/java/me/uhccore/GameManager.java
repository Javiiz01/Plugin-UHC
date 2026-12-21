package me.uhccore;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Controla la partida: cuenta atras, temporizadores, borde, vivos, desconexiones y ganador. */
public final class GameManager {

    public enum State { IDLE, STARTING, RUNNING, ENDED }

    private static final Set<Material> UNSAFE = Set.of(
            Material.MAGMA_BLOCK, Material.CACTUS, Material.FIRE, Material.SOUL_FIRE,
            Material.CAMPFIRE, Material.SOUL_CAMPFIRE, Material.POWDER_SNOW,
            Material.SWEET_BERRY_BUSH, Material.POINTED_DRIPSTONE);

    private final UHCPlugin plugin;
    private State state = State.IDLE;
    private World world;
    private final Set<UUID> alive = new LinkedHashSet<>();
    private final Map<UUID, Long> disconnectedAt = new HashMap<>();
    private final Map<UUID, Location> deathSpots = new HashMap<>();
    /** Jugadores que estan de espectador porque murieron (para volver a meterlos en la siguiente partida). */
    private final Set<UUID> deadSpectators = new HashSet<>();
    private BukkitTask task;

    private long elapsed;
    private long pvpAt;
    private long shrinkAt;
    private long shrinkDuration;
    private int countdownLeft;
    private boolean pvpAuto;
    private boolean shrinkStarted;
    private boolean shrinkDone;
    private boolean autoEnd;

    public GameManager(UHCPlugin plugin) {
        this.plugin = plugin;
    }

    // ---------------------------------------------------------------- consultas

    public State state() {
        return state;
    }

    public boolean isActive() {
        return state == State.STARTING || state == State.RUNNING;
    }

    public boolean isFrozen(UUID id) {
        return state == State.STARTING && alive.contains(id);
    }

    public boolean isStarting() {
        return state == State.STARTING;
    }

    private String teamKey(UUID id) {
        TeamManager.UHCTeam t = plugin.teams().getTeam(id);
        return t != null ? "t:" + t.name().toLowerCase() : "p:" + id;
    }

    public int aliveCount() {
        if (state != State.IDLE) {
            return alive.size();
        }
        int n = 0;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getGameMode() != GameMode.SPECTATOR) {
                n++;
            }
        }
        return n;
    }

    /** Equipos reales (creados con /team) que tienen algun miembro vivo. Los jugadores sin equipo no cuentan. */
    public int aliveTeamCount() {
        Set<String> keys = new HashSet<>();
        if (state != State.IDLE) {
            for (UUID id : alive) {
                TeamManager.UHCTeam t = plugin.teams().getTeam(id);
                if (t != null) {
                    keys.add(t.name().toLowerCase());
                }
            }
        } else {
            for (Player p : Bukkit.getOnlinePlayers()) {
                TeamManager.UHCTeam t = plugin.teams().getTeam(p.getUniqueId());
                if (p.getGameMode() != GameMode.SPECTATOR && t != null) {
                    keys.add(t.name().toLowerCase());
                }
            }
        }
        return keys.size();
    }

    /** Grupos vivos para decidir el ganador: cada equipo cuenta uno y cada jugador sin equipo cuenta uno. */
    private int aliveGroupCount() {
        Set<String> keys = new HashSet<>();
        for (UUID id : alive) {
            keys.add(teamKey(id));
        }
        return keys.size();
    }

    private static String fmt(long seconds) {
        long s = Math.max(0, seconds);
        long h = s / 3600;
        long m = (s % 3600) / 60;
        long sec = s % 60;
        return h > 0 ? String.format("%d:%02d:%02d", h, m, sec) : String.format("%02d:%02d", m, sec);
    }

    public String timeText() {
        return (state == State.RUNNING || state == State.ENDED) ? fmt(elapsed) : "--:--";
    }

    public String pvpTimerText() {
        if (plugin.isPvp()) {
            return plugin.tr("scoreboard.pvp-timer-active");
        }
        if (state == State.RUNNING && !pvpAuto) {
            return fmt(pvpAt - elapsed);
        }
        return "--:--";
    }

    /** true mientras la cuenta atras automatica del PvP sigue corriendo. */
    public boolean pvpCountdownActive() {
        return state == State.RUNNING && !pvpAuto;
    }

    public String pvpRemainingText() {
        return fmt(pvpAt - elapsed);
    }

    public String borderTimerText() {
        if (state != State.RUNNING) {
            return "--:--";
        }
        if (!shrinkStarted) {
            return fmt(shrinkAt - elapsed);
        }
        if (!shrinkDone) {
            return plugin.tr("scoreboard.border-shrinking");
        }
        return plugin.tr("scoreboard.border-finished");
    }

    // ---------------------------------------------------------------- inicio / fin

    /** Devuelve null si empezo bien, o un mensaje de error. */
    public String start(World w) {
        if (isActive()) {
            return plugin.tr("game.already-running");
        }
        if (w.getEnvironment() != World.Environment.NORMAL) {
            return plugin.tr("game.need-overworld");
        }
        FileConfiguration cfg = plugin.getConfig();
        world = w;

        double initialBorder = cfg.getDouble("game.initial-border-size", 0);
        if (initialBorder > 0) {
            w.getWorldBorder().setSize(initialBorder);
        }

        plugin.resetKills();
        alive.clear();
        disconnectedAt.clear();
        deathSpots.clear();
        for (Player p : Bukkit.getOnlinePlayers()) {
            // Los que estaban de espectador por haber muerto vuelven a jugar.
            boolean wasDead = deadSpectators.remove(p.getUniqueId());
            if (p.getGameMode() == GameMode.SPECTATOR && !wasDead) {
                continue;
            }
            alive.add(p.getUniqueId());
            preparePlayer(p, cfg.getBoolean("game.clear-inventory-on-start", false));
        }
        if (alive.isEmpty()) {
            return plugin.tr("game.no-players");
        }

        teleportAll(w);
        plugin.setPvp(false);

        autoEnd = aliveGroupCount() >= 2;
        pvpAt = (long) (cfg.getDouble("game.pvp-enable-minutes", 20) * 60);
        shrinkAt = (long) (cfg.getDouble("border.shrink-start-minutes", 45) * 60);
        shrinkDuration = Math.max(1, (long) (cfg.getDouble("border.shrink-duration-minutes", 30) * 60));
        pvpAuto = false;
        shrinkStarted = false;
        shrinkDone = false;
        elapsed = 0;
        countdownLeft = Math.max(1, cfg.getInt("game.start-countdown", 10));
        state = State.STARTING;

        if (task != null) {
            task.cancel();
        }
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
        plugin.broadcast(plugin.tr("game.starting", "seconds", String.valueOf(countdownLeft)));
        plugin.scoreboard().updateAll();
        return null;
    }

    private void preparePlayer(Player p, boolean clearInventory) {
        p.setGameMode(GameMode.SURVIVAL);
        p.setHealth(20.0);
        p.setFoodLevel(20);
        p.setSaturation(20f);
        p.setFireTicks(0);
        p.setLevel(0);
        p.setExp(0f);
        for (PotionEffect effect : p.getActivePotionEffects()) {
            p.removePotionEffect(effect.getType());
        }
        if (clearInventory) {
            p.getInventory().clear();
            p.getInventory().setArmorContents(new ItemStack[4]);
            p.getInventory().setItemInOffHand(new ItemStack(Material.AIR));
        }
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        if (world != null && shrinkStarted && !shrinkDone) {
            WorldBorder border = world.getWorldBorder();
            border.setSize(border.getSize());
        }
        state = State.IDLE;
        alive.clear();
        disconnectedAt.clear();
        deathSpots.clear();
    }

    public void shutdown() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    private void tick() {
        if (state == State.STARTING) {
            if (countdownLeft > 0) {
                for (Player p : Bukkit.getOnlinePlayers()) {
                    p.sendTitle(UHCPlugin.color(plugin.tr("game.countdown", "number", String.valueOf(countdownLeft))), "", 0, 25, 5);
                }
                plugin.playSound("countdown");
                countdownLeft--;
                return;
            }
            state = State.RUNNING;
            elapsed = 0;
            plugin.broadcastTitle(plugin.tr("game.go-title"), plugin.tr("game.go-subtitle"));
            plugin.broadcast(plugin.tr("game.started", "time", fmt(pvpAt)));
            plugin.playSound("start");
            plugin.scoreboard().updateAll();
            return;
        }
        if (state != State.RUNNING) {
            return;
        }
        elapsed++;
        if (!pvpAuto && elapsed >= pvpAt) {
            pvpAuto = true;
            plugin.announcePvp(true);
        }
        if (!shrinkStarted && elapsed >= shrinkAt) {
            startShrink();
        }
        if (shrinkStarted && !shrinkDone && elapsed >= shrinkAt + shrinkDuration) {
            shrinkDone = true;
        }
        checkDisconnects();
        checkWin();
    }

    private void startShrink() {
        shrinkStarted = true;
        FileConfiguration cfg = plugin.getConfig();
        double finalSize = Math.max(1, cfg.getDouble("border.final-size", 100));
        world.getWorldBorder().setSize(finalSize, shrinkDuration);
        plugin.broadcastTitle(plugin.tr("game.border-title"), plugin.tr("game.border-subtitle"));
        plugin.broadcast(plugin.tr("game.border-broadcast", "size", String.valueOf(Math.round(finalSize)),
                "time", fmt(shrinkDuration)));
        plugin.playSound("border-shrink");
    }

    // ---------------------------------------------------------------- muertes, desconexiones y ganador

    public void onDeath(Player p) {
        deathSpots.put(p.getUniqueId(), p.getLocation());
        if (state != State.RUNNING) {
            return;
        }
        if (alive.remove(p.getUniqueId())) {
            disconnectedAt.remove(p.getUniqueId());
            Bukkit.getScheduler().runTask(plugin, this::checkWin);
        }
    }

    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        // Funciona siempre (haya partida o no): al morir pasas a espectador si esta activado en la config.
        if (!plugin.getConfig().getBoolean("game.spectator-on-death", true)) {
            return;
        }
        Location spot = deathSpots.get(p.getUniqueId());
        if (spot != null && spot.getWorld() != null && spot.getY() > spot.getWorld().getMinHeight()) {
            e.setRespawnLocation(spot);
        }
        deadSpectators.add(p.getUniqueId());
        Bukkit.getScheduler().runTask(plugin, () -> p.setGameMode(GameMode.SPECTATOR));
    }

    public void onQuit(Player p) {
        if (state == State.RUNNING && alive.contains(p.getUniqueId())) {
            disconnectedAt.put(p.getUniqueId(), elapsed);
        }
    }

    public void onJoin(Player p) {
        if (!isActive()) {
            return;
        }
        UUID id = p.getUniqueId();
        if (alive.contains(id)) {
            disconnectedAt.remove(id);
            return;
        }
        if (p.hasPermission("uhc.admin")) {
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            p.setGameMode(GameMode.SPECTATOR);
            plugin.msg(p, "game.spectator-join");
        });
    }

    private void checkDisconnects() {
        long limit = (long) (plugin.getConfig().getDouble("game.reconnect-minutes", 5) * 60);
        for (Map.Entry<UUID, Long> en : new ArrayList<>(disconnectedAt.entrySet())) {
            if (elapsed - en.getValue() >= limit) {
                UUID id = en.getKey();
                alive.remove(id);
                disconnectedAt.remove(id);
                String name = Bukkit.getOfflinePlayer(id).getName();
                plugin.broadcast(plugin.tr("game.eliminated-disconnect",
                        "player", name != null ? name : plugin.tr("game.unknown-player")));
            }
        }
    }

    private void checkWin() {
        if (state != State.RUNNING || !autoEnd) {
            return;
        }
        Set<String> teamsAlive = new HashSet<>();
        for (UUID id : alive) {
            teamsAlive.add(teamKey(id));
        }
        if (teamsAlive.size() > 1) {
            return;
        }
        endGame();
    }

    private void endGame() {
        state = State.ENDED;
        if (task != null) {
            task.cancel();
            task = null;
        }
        if (alive.isEmpty()) {
            plugin.broadcast(plugin.tr("game.no-winners-chat"));
            plugin.broadcastTitle(plugin.tr("game.no-winners-title"), "");
        } else {
            UUID first = alive.iterator().next();
            TeamManager.UHCTeam team = plugin.teams().getTeam(first);
            List<String> names = new ArrayList<>();
            for (UUID id : alive) {
                String n = Bukkit.getOfflinePlayer(id).getName();
                if (n != null) {
                    names.add(n);
                }
            }
            String who = team != null ? plugin.tr("game.team-winner", "team", team.name())
                    : (names.isEmpty() ? "???" : names.get(0));
            plugin.broadcast(plugin.tr("game.victory-chat", "winner", who, "players", String.join(", ", names)));
            plugin.broadcastTitle(plugin.tr("game.victory-title"), plugin.tr("game.victory-subtitle", "winner", who));
        }
        plugin.playSound("start");
        plugin.scoreboard().updateAll();
    }

    // ---------------------------------------------------------------- teletransporte aleatorio

    /** Reparte a todos por el mapa (los companeros de equipo caen juntos). -1 si el mundo no es el overworld. */
    public int teleportAll(World w) {
        if (w.getEnvironment() != World.Environment.NORMAL) {
            return -1;
        }
        Map<String, Location> spots = new HashMap<>();
        int count = 0;
        for (Player target : Bukkit.getOnlinePlayers()) {
            if (target.getGameMode() == GameMode.SPECTATOR) {
                continue;
            }
            String key = teamKey(target.getUniqueId());
            Location spot = spots.computeIfAbsent(key, k -> randomLocation(w));
            Location dest = spot.clone();
            dest.setYaw(target.getLocation().getYaw());
            dest.setPitch(target.getLocation().getPitch());
            target.teleport(dest);
            count++;
        }
        return count;
    }

    private Location randomLocation(World w) {
        WorldBorder border = w.getWorldBorder();
        Location c = border.getCenter();
        double margin = plugin.getConfig().getDouble("tp-border-margin", 10);
        double half = Math.max(1, border.getSize() / 2.0 - margin);
        ThreadLocalRandom r = ThreadLocalRandom.current();

        for (int i = 0; i < 50; i++) {
            int x = (int) Math.floor(c.getX() + r.nextDouble(-half, half));
            int z = (int) Math.floor(c.getZ() + r.nextDouble(-half, half));
            int y = w.getHighestBlockYAt(x, z);
            Block ground = w.getBlockAt(x, y, z);
            if (ground.isLiquid() || Tag.LEAVES.isTagged(ground.getType())
                    || UNSAFE.contains(ground.getType())) {
                continue;
            }
            Location dest = new Location(w, x + 0.5, y + 1, z + 0.5);
            if (!border.isInside(dest)) {
                continue;
            }
            return dest;
        }
        int y = w.getHighestBlockYAt(c.getBlockX(), c.getBlockZ());
        return new Location(w, c.getX(), y + 1, c.getZ());
    }
}
