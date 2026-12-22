package me.neouhc;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class UHCCommand implements TabExecutor {

    private static final List<String> SUBCOMMANDS =
            List.of("start", "stop", "pvp", "tprandom", "scenario", "border", "regen", "reset", "reload", "version");
    private static final List<String> SCENARIOS = List.of("cutclean", "timebomb");
    private static final List<String> RESETS = List.of("kills", "teams");

    private final NeoUHC plugin;

    public UHCCommand(NeoUHC plugin) {
        this.plugin = plugin;
    }

    private World worldFor(CommandSender sender) {
        return sender instanceof Player p ? p.getWorld() : Bukkit.getWorlds().get(0);
    }

    private void help(CommandSender sender) {
        for (String line : plugin.lang().list("uhc.help")) {
            sender.sendMessage(NeoUHC.color(line));
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length == 0) {
            help(sender);
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "start" -> {
                String error = plugin.game().start(worldFor(sender));
                if (error != null) {
                    plugin.send(sender, error);
                }
            }
            case "stop" -> {
                plugin.game().stop();
                plugin.msg(sender, "uhc.stopped");
                plugin.scoreboard().updateAll();
            }
            case "pvp" -> {
                if (args.length < 2) {
                    String state = plugin.tr(plugin.isPvp() ? "uhc.pvp-state-on" : "uhc.pvp-state-off");
                    plugin.msg(sender, "uhc.pvp-status", "state", state);
                } else if (args[1].equalsIgnoreCase("on")) {
                    plugin.announcePvp(true);
                } else if (args[1].equalsIgnoreCase("off")) {
                    plugin.announcePvp(false);
                } else {
                    plugin.msg(sender, "uhc.pvp-usage");
                }
            }
            case "tprandom" -> {
                int count = plugin.game().teleportAll(worldFor(sender));
                if (count < 0) {
                    plugin.msg(sender, "uhc.tp-overworld");
                } else {
                    plugin.msg(sender, "uhc.tp-done", "count", String.valueOf(count));
                }
            }
            case "scenario" -> scenario(sender, args);
            case "border" -> border(sender, args);
            case "regen" -> regen(sender, args);
            case "reset" -> reset(sender, args);
            case "version" -> plugin.msg(sender, "uhc.version", "version", plugin.version(),
                    "minecraft", plugin.getServer().getBukkitVersion());
            case "reload" -> {
                plugin.reloadAll();
                plugin.msg(sender, "general.reloaded");
            }
            default -> help(sender);
        }
        return true;
    }

    private static String num(double value) {
        return value == Math.floor(value) ? String.valueOf((long) value) : String.valueOf(value);
    }

    /** Parsea una coordenada; con ~ es relativa a la posicion del jugador. null si no es valida. */
    private static Double coord(String arg, double base, boolean relativeAllowed) {
        try {
            if (arg.startsWith("~")) {
                if (!relativeAllowed) {
                    return null;
                }
                String rest = arg.substring(1);
                return base + (rest.isEmpty() ? 0 : Double.parseDouble(rest.replace(',', '.')));
            }
            return Double.parseDouble(arg.replace(',', '.'));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /** /uhc border [start|speed <min>] [size <bloques> [segundos]] [center <x> <z>] [reset] */
    private void border(CommandSender sender, String[] args) {
        World world = worldFor(sender);
        if (args.length == 1) {
            FileConfiguration c = plugin.getConfig();
            plugin.msg(sender, "uhc.border-status",
                    "start", GameManager.human(plugin.game().cfgSeconds("border.shrink-start", 45)),
                    "speed", GameManager.human(plugin.game().cfgSeconds("border.shrink-duration", 30)),
                    "size", num(c.getDouble("border.final-size", 100)));
            return;
        }
        String sub = args[1].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "reset" -> {
                if (plugin.game().resetBorder(world)) {
                    plugin.broadcast(plugin.tr("uhc.border-reset"));
                } else {
                    plugin.msg(sender, "uhc.border-no-start");
                }
            }
            case "center" -> borderCenter(sender, world, args);
            case "size" -> borderSize(sender, world, args);
            case "start", "speed" -> borderMinutes(sender, sub, args);
            default -> plugin.msg(sender, "uhc.border-usage");
        }
        plugin.scoreboard().updateAll();
    }

    private void borderCenter(CommandSender sender, World world, String[] args) {
        if (args.length < 4) {
            plugin.msg(sender, "uhc.border-center-usage");
            return;
        }
        Location base = sender instanceof Player p ? p.getLocation() : null;
        Double x = coord(args[2], base == null ? 0 : base.getX(), base != null);
        Double z = coord(args[3], base == null ? 0 : base.getZ(), base != null);
        if (x == null || z == null || Math.abs(x) > 29999984 || Math.abs(z) > 29999984) {
            plugin.msg(sender, "uhc.border-invalid-coords");
            return;
        }
        world.getWorldBorder().setCenter(x, z);
        plugin.msg(sender, "uhc.border-center-set", "x", num(x), "z", num(z));
    }

    private void borderSize(CommandSender sender, World world, String[] args) {
        if (args.length < 3) {
            plugin.msg(sender, "uhc.border-size-usage");
            return;
        }
        double size;
        long seconds = 0;
        try {
            size = Double.parseDouble(args[2].replace(',', '.'));
            if (args.length >= 4) {
                seconds = Long.parseLong(args[3]);
            }
        } catch (NumberFormatException ex) {
            plugin.msg(sender, "uhc.border-size-usage");
            return;
        }
        if (Double.isNaN(size) || size < 1 || size > 59999968 || seconds < 0) {
            plugin.msg(sender, "uhc.border-invalid-size");
            return;
        }
        if (seconds > 0) {
            world.getWorldBorder().setSize(size, seconds);
            plugin.msg(sender, "uhc.border-size-moving", "size", num(size), "seconds", String.valueOf(seconds));
        } else {
            world.getWorldBorder().setSize(size);
            plugin.msg(sender, "uhc.border-size-set", "size", num(size));
        }
    }

    /**
     * Interpreta un tiempo: "30s" = 30 segundos, "2m" = 2 minutos, "1.5m", "1h"; un numero solo son minutos.
     * Devuelve los segundos, o null si no es valido.
     */
    private static Double parseSeconds(String arg) {
        String a = arg.trim().toLowerCase(Locale.ROOT).replace(',', '.');
        double multiplier = 60;
        if (a.endsWith("s")) {
            multiplier = 1;
            a = a.substring(0, a.length() - 1);
        } else if (a.endsWith("m")) {
            a = a.substring(0, a.length() - 1);
        } else if (a.endsWith("h")) {
            multiplier = 3600;
            a = a.substring(0, a.length() - 1);
        }
        try {
            double value = Double.parseDouble(a) * multiplier;
            return Double.isNaN(value) || Double.isInfinite(value) ? null : value;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private void borderMinutes(CommandSender sender, String sub, String[] args) {
        GameManager game = plugin.game();
        if (args.length < 3) {
            plugin.msg(sender, "uhc.border-usage");
            return;
        }
        Double parsed = parseSeconds(args[2]);
        if (parsed == null) {
            plugin.msg(sender, "uhc.border-invalid");
            return;
        }
        long seconds = Math.round(parsed);
        if (sub.equals("start")) {
            if (seconds < 0) {
                plugin.msg(sender, "uhc.border-invalid");
            } else if (game.hasBorderStarted()) {
                plugin.msg(sender, "uhc.border-already-moving");
            } else {
                boolean running = game.setBorderStart(seconds);
                plugin.msg(sender, running ? "uhc.border-start-running" : "uhc.border-start-idle",
                        "time", GameManager.human(seconds));
            }
        } else {
            if (seconds < 1) {
                plugin.msg(sender, "uhc.border-invalid");
            } else {
                boolean moving = game.setBorderSpeed(seconds);
                plugin.msg(sender, moving ? "uhc.border-speed-running" : "uhc.border-speed-idle",
                        "time", GameManager.human(seconds));
            }
        }
    }

    /** /uhc regen <on|off> : activa o desactiva la regeneracion natural. */
    private void regen(CommandSender sender, String[] args) {
        if (args.length < 2) {
            plugin.msg(sender, "uhc.regen-status", "state",
                    plugin.tr(plugin.naturalRegenAllowed() ? "general.enabled" : "general.disabled"));
            return;
        }
        if (args[1].equalsIgnoreCase("on")) {
            plugin.setRegenOverride(true);
            plugin.broadcast(plugin.tr("uhc.regen-on"));
        } else if (args[1].equalsIgnoreCase("off")) {
            plugin.setRegenOverride(false);
            plugin.broadcast(plugin.tr("uhc.regen-off"));
        } else {
            plugin.msg(sender, "uhc.regen-usage");
        }
    }

    private void reset(CommandSender sender, String[] args) {
        String what = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "";
        switch (what) {
            case "kills" -> {
                plugin.resetKills();
                plugin.msg(sender, "uhc.reset-kills");
            }
            case "teams" -> {
                plugin.resetTeams();
                plugin.msg(sender, "uhc.reset-teams");
            }
            default -> {
                plugin.msg(sender, "uhc.reset-usage");
                return;
            }
        }
        plugin.scoreboard().updateAll();
    }

    private void scenario(CommandSender sender, String[] args) {
        if (args.length < 2 || !SCENARIOS.contains(args[1].toLowerCase(Locale.ROOT))) {
            plugin.msg(sender, "uhc.scenario-status",
                    "cutclean", state("cutclean"), "timebomb", state("timebomb"));
            return;
        }
        String name = args[1].toLowerCase(Locale.ROOT);
        boolean value;
        if (args.length >= 3 && args[2].equalsIgnoreCase("on")) {
            value = true;
        } else if (args.length >= 3 && args[2].equalsIgnoreCase("off")) {
            value = false;
        } else {
            value = !plugin.getConfig().getBoolean("scenarios." + name, false);
        }
        plugin.getConfig().set("scenarios." + name, value);
        plugin.broadcast(plugin.tr("uhc.scenario-changed", "name", name,
                "state", plugin.tr(value ? "general.enabled" : "general.disabled")));
    }

    private String state(String name) {
        return plugin.tr(plugin.getConfig().getBoolean("scenarios." + name, false)
                ? "general.enabled" : "general.disabled");
    }

    private static List<String> filter(List<String> options, String prefix) {
        List<String> out = new ArrayList<>();
        for (String o : options) {
            if (o.startsWith(prefix.toLowerCase(Locale.ROOT))) {
                out.add(o);
            }
        }
        return out;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (args.length == 1) {
            return filter(SUBCOMMANDS, args[0]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("pvp")) {
            return filter(List.of("on", "off"), args[1]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("border")) {
            return filter(List.of("start", "speed", "size", "center", "reset"), args[1]);
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("border")
                && (args[1].equalsIgnoreCase("start") || args[1].equalsIgnoreCase("speed"))) {
            return filter(List.of("30s", "1m", "5m", "10m"), args[2]);
        }
        if ((args.length == 3 || args.length == 4) && args[0].equalsIgnoreCase("border")
                && args[1].equalsIgnoreCase("center")) {
            return List.of("~");
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("regen")) {
            return filter(List.of("on", "off"), args[1]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("scenario")) {
            return filter(SCENARIOS, args[1]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("reset")) {
            return filter(RESETS, args[1]);
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("scenario")) {
            return filter(List.of("on", "off"), args[2]);
        }
        return List.of();
    }
}
