package me.neouhc;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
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

    private final NeoUHC plugin;
    private State state = State.IDLE;
    private World world;
    private final Set<UUID> alive = new LinkedHashSet<>();
    /** Jugadores desconectados durante la partida (con tiempo para volver). */
    private final Map<UUID, Away> away = new HashMap<>();
    /** Eliminados mientras estaban desconectados: al volver se les vacia el inventario (el botin ya esta en un cofre). */
    private final Set<UUID> eliminatedAway = new HashSet<>();

    private static final class Away {
        final long sinceMs;
        final long limit;
        final Location loc;
        final List<ItemStack> loot;
        final boolean combat;
        final Set<Long> announced = new HashSet<>();

        Away(long sinceMs, long limit, Location loc, List<ItemStack> loot, boolean combat) {
            this.sinceMs = sinceMs;
            this.limit = limit;
            this.loc = loc;
            this.loot = loot;
            this.combat = combat;
        }
    }
    private final Map<UUID, Location> deathSpots = new HashMap<>();
    /** Jugadores que estan de espectador porque murieron (para volver a meterlos en la siguiente partida). */
    private final Set<UUID> deadSpectators = new HashSet<>();
    private BukkitTask task;
    private BukkitTask awayTask;

    private long elapsed;
    private long pvpAt;
    private long shrinkAt;
    private long shrinkDuration;
    private long shrinkEndAt;
    private int countdownLeft;
    private boolean pvpAuto;
    private boolean shrinkStarted;
    private boolean shrinkDone;
    private boolean autoEnd;

    /** Borde de cada mundo (centro x, centro z, tamano) tal y como estaba al empezar. */
    private final Map<UUID, double[]> startBorders = new HashMap<>();

    /** Segundos de una opcion de tiempo: <base>-minutes * 60 + <base>-seconds (por ejemplo border.shrink-start). */
    public long cfgSeconds(String base, double defaultMinutes) {
        FileConfiguration c = plugin.getConfig();
        return (long) (c.getDouble(base + "-minutes", defaultMinutes) * 60) + c.getLong(base + "-seconds", 0);
    }

    /** Texto corto de una duracion: "30 s", "2 min", "2 min 30 s". */
    public static String human(long seconds) {
        long s = Math.max(0, seconds);
        long m = s / 60;
        long r = s % 60;
        if (m == 0) {
            return r + " s";
        }
        return r == 0 ? m + " min" : m + " min " + r + " s";
    }

    public GameManager(NeoUHC plugin) {
        this.plugin = plugin;
        for (World w : Bukkit.getWorlds()) {
            snapshotBorder(w);
        }
    }

    private void snapshotBorder(World w) {
        WorldBorder b = w.getWorldBorder();
        startBorders.put(w.getUID(), new double[]{b.getCenter().getX(), b.getCenter().getZ(), b.getSize()});
    }

    /** Devuelve el borde del mundo a como estaba al inicio. false si no hay datos guardados. */
    public boolean resetBorder(World w) {
        double[] saved = startBorders.get(w.getUID());
        if (saved == null) {
            return false;
        }
        WorldBorder b = w.getWorldBorder();
        b.setCenter(saved[0], saved[1]);
        b.setSize(saved[2]);
        if (state == State.RUNNING && w.equals(world)) {
            // El borde vuelve a empezar su cuenta atras desde ahora.
            shrinkStarted = false;
            shrinkDone = false;
            shrinkAt = elapsed + cfgSeconds("border.shrink-start", 45);
        }
        return true;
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
        snapshotBorder(w);

        plugin.resetKills();
        plugin.setRegenOverride(null);
        alive.clear();
        away.clear();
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
        pvpAt = cfgSeconds("game.pvp-enable", 20);
        shrinkAt = cfgSeconds("border.shrink-start", 45);
        shrinkDuration = Math.max(1, cfgSeconds("border.shrink-duration", 30));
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
        away.clear();
        deathSpots.clear();
    }

    public void shutdown() {
        if (awayTask != null) {
            awayTask.cancel();
            awayTask = null;
        }
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    private void tick() {
        if (state == State.STARTING) {
            if (countdownLeft > 0) {
                for (Player p : Bukkit.getOnlinePlayers()) {
                    p.sendTitle(NeoUHC.color(plugin.tr("game.countdown", "number", String.valueOf(countdownLeft))), "", 0, 25, 5);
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
        if (shrinkStarted && !shrinkDone && elapsed >= shrinkEndAt) {
            shrinkDone = true;
        }
        checkWin();
    }

    private void startShrink() {
        shrinkStarted = true;
        shrinkEndAt = elapsed + shrinkDuration;
        FileConfiguration cfg = plugin.getConfig();
        double finalSize = Math.max(1, cfg.getDouble("border.final-size", 100));
        world.getWorldBorder().setSize(finalSize, shrinkDuration);
        plugin.broadcastTitle(plugin.tr("game.border-title"), plugin.tr("game.border-subtitle"));
        plugin.broadcast(plugin.tr("game.border-broadcast", "size", String.valueOf(Math.round(finalSize)),
                "time", fmt(shrinkDuration)));
        plugin.playSound("border-shrink");
    }

    // ---------------------------------------------------------------- borde

    /** true mientras el borde se esta moviendo. */
    public boolean isBorderMoving() {
        return state == State.RUNNING && shrinkStarted && !shrinkDone;
    }

    /** true si el borde ya empezo a moverse en la partida actual (aunque haya terminado). */
    public boolean hasBorderStarted() {
        return state == State.RUNNING && shrinkStarted;
    }

    /**
     * Segundos que tarda el borde en llegar al tamano final. Si ya se esta moviendo, se acelera
     * (o frena) en ese momento y llegara al tamano final dentro de esos minutos.
     * Devuelve true si se aplico sobre un borde en movimiento.
     */
    public boolean setBorderSpeed(long seconds) {
        shrinkDuration = Math.max(1, seconds);
        plugin.getConfig().set("border.shrink-duration-minutes", shrinkDuration / 60.0);
        plugin.getConfig().set("border.shrink-duration-seconds", 0);
        if (isBorderMoving() && world != null) {
            double finalSize = Math.max(1, plugin.getConfig().getDouble("border.final-size", 100));
            world.getWorldBorder().setSize(finalSize, shrinkDuration);
            shrinkEndAt = elapsed + shrinkDuration;
            plugin.broadcast(plugin.tr("game.border-speedup", "size", String.valueOf(Math.round(finalSize)),
                    "time", human(shrinkDuration)));
            plugin.playSound("border-shrink");
            return true;
        }
        return false;
    }

    /**
     * Cuando empieza a moverse el borde. En partida: dentro de esos segundos desde ahora
     * (0 = ya). Fuera de partida: esos segundos despues de empezar. Devuelve true si se aplico
     * sobre una partida en curso.
     */
    public boolean setBorderStart(long seconds) {
        long secs = Math.max(0, seconds);
        if (state == State.RUNNING) {
            shrinkAt = elapsed + secs;
            if (shrinkAt <= elapsed && !shrinkStarted) {
                startShrink();
            }
            return true;
        }
        if (state == State.STARTING) {
            shrinkAt = secs;
        }
        plugin.getConfig().set("border.shrink-start-minutes", secs / 60.0);
        plugin.getConfig().set("border.shrink-start-seconds", 0);
        return false;
    }

    // ---------------------------------------------------------------- muertes, desconexiones y ganador

    public void onDeath(Player p) {
        deathSpots.put(p.getUniqueId(), p.getLocation());
        if (state != State.RUNNING) {
            return;
        }
        if (alive.remove(p.getUniqueId())) {
            away.remove(p.getUniqueId());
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

    private List<ItemStack> snapshot(Player p) {
        List<ItemStack> items = new ArrayList<>();
        for (ItemStack it : p.getInventory().getContents()) {
            if (it != null && !it.getType().isAir()) {
                items.add(it.clone());
            }
        }
        return items;
    }

    /** Tarea permanente (1 vez por segundo) que controla a los jugadores desconectados. */
    public void startAwayTask() {
        awayTask = Bukkit.getScheduler().runTaskTimer(plugin, this::awayTick, 20L, 20L);
    }

    /**
     * Un jugador se desconecta. Si hay partida en curso, o estaba en combate, empieza su cuenta atras
     * para volver (funciona aunque no haya partida): si no vuelve a tiempo muere/queda eliminado.
     */
    public void onQuit(Player p, boolean combat, String opponent) {
        UUID id = p.getUniqueId();
        boolean inGame = state == State.RUNNING && alive.contains(id);
        if ((!inGame && !combat) || away.containsKey(id)) {
            return;
        }
        FileConfiguration cfg = plugin.getConfig();
        long limit = combat
                ? Math.max(0, cfg.getLong("combat-log.reconnect-seconds", 60))
                : Math.max(0, cfgSeconds("game.reconnect", 5));
        away.put(id, new Away(System.currentTimeMillis(), limit, p.getLocation().clone(), snapshot(p), combat));
        if (combat) {
            plugin.broadcast(plugin.tr("game.away-combat", "player", p.getName(),
                    "opponent", opponent != null ? opponent : "?", "time", fmt(limit)));
        } else {
            plugin.broadcast(plugin.tr("game.away", "player", p.getName(), "time", fmt(limit)));
        }
    }

    public void onJoin(Player p) {
        UUID id = p.getUniqueId();
        boolean wasEliminated = eliminatedAway.remove(id);
        if (wasEliminated) {
            // Su botin ya esta en un cofre: se vacia el inventario para no duplicarlo.
            p.getInventory().clear();
            p.getInventory().setArmorContents(new ItemStack[4]);
            p.getInventory().setItemInOffHand(new ItemStack(Material.AIR));
            p.setLevel(0);
            p.setExp(0f);
            if (!isActive() && plugin.getConfig().getBoolean("game.spectator-on-death", true)) {
                deadSpectators.add(id);
                Bukkit.getScheduler().runTask(plugin, () -> p.setGameMode(GameMode.SPECTATOR));
            }
        }
        if (away.remove(id) != null) {
            plugin.broadcast(plugin.tr("game.reconnected", "player", p.getName()));
        }
        if (!isActive() || alive.contains(id)) {
            return;
        }
        if (!wasEliminated && p.hasPermission("uhc.admin")) {
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            p.setGameMode(GameMode.SPECTATOR);
            plugin.msg(p, "game.spectator-join");
        });
    }

    private void awayTick() {
        if (away.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        boolean eliminated = false;
        for (Map.Entry<UUID, Away> en : new ArrayList<>(away.entrySet())) {
            Away a = en.getValue();
            long remaining = a.limit - (now - a.sinceMs) / 1000;
            if (remaining <= 0) {
                eliminateAway(en.getKey(), a);
                eliminated = true;
                continue;
            }
            for (long mark : new long[]{60, 30, 10}) {
                if (remaining <= mark && mark < a.limit && a.announced.add(mark)) {
                    String name = Bukkit.getOfflinePlayer(en.getKey()).getName();
                    plugin.broadcast(plugin.tr(a.combat ? "game.away-countdown-combat" : "game.away-countdown",
                            "player", name != null ? name : "?", "time", fmt(remaining)));
                    break;
                }
            }
        }
        if (eliminated) {
            checkWin();
        }
    }

    /** Se acabo el tiempo para volver: muere/queda eliminado y su botin se deja en un cofre. */
    private void eliminateAway(UUID id, Away a) {
        alive.remove(id);
        away.remove(id);
        eliminatedAway.add(id);
        OfflinePlayer op = Bukkit.getOfflinePlayer(id);
        String name = op.getName() != null ? op.getName() : plugin.tr("game.unknown-player");
        plugin.broadcast(plugin.tr(a.combat ? "game.away-died" : "game.eliminated-disconnect", "player", name));
        plugin.addDeath(id);
        if (a.loc != null && a.loc.getWorld() != null) {
            org.bukkit.profile.PlayerProfile profile = op.getPlayerProfile();
            ItemStack head = plugin.createHead(name, profile);
            plugin.timeBomb().spawn(name, a.loc, a.loot, head, profile,
                    plugin.getConfig().getBoolean("scenarios.timebomb", true));
            if (plugin.getConfig().getBoolean("death-lightning", true)) {
                a.loc.getWorld().strikeLightningEffect(a.loc);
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
