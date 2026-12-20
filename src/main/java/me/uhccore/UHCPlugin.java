package me.uhccore;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class UHCPlugin extends JavaPlugin {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();
    private static final String PREFIX = "&6[UHC] &r";

    private final Map<UUID, Integer> kills = new HashMap<>();
    private TeamManager teams;
    private UHCScoreboard scoreboard;
    private boolean pvp;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        teams = new TeamManager(this);
        setPvp(getConfig().getBoolean("pvp-default", false));
        scoreboard = new UHCScoreboard(this);

        getServer().getPluginManager().registerEvents(new GameListener(this), this);

        UHCCommand uhcCmd = new UHCCommand(this);
        PluginCommand uhc = getCommand("uhc");
        if (uhc != null) {
            uhc.setExecutor(uhcCmd);
            uhc.setTabCompleter(uhcCmd);
        }
        TeamCommand teamCmd = new TeamCommand(this);
        PluginCommand team = getCommand("team");
        if (team != null) {
            team.setExecutor(teamCmd);
            team.setTabCompleter(teamCmd);
        }

        scoreboard.start();
    }

    @Override
    public void onDisable() {
        if (scoreboard != null) {
            scoreboard.stop();
        }
    }

    public static Component color(String text) {
        return LEGACY.deserialize(text);
    }

    public void send(CommandSender sender, String text) {
        sender.sendMessage(color(PREFIX + text));
    }

    public TeamManager teams() {
        return teams;
    }

    public UHCScoreboard scoreboard() {
        return scoreboard;
    }

    public boolean isPvp() {
        return pvp;
    }

    public void setPvp(boolean enabled) {
        this.pvp = enabled;
        for (World world : Bukkit.getWorlds()) {
            world.setPVP(enabled);
        }
    }

    public int getKills(UUID id) {
        return kills.getOrDefault(id, 0);
    }

    public void addKill(UUID id) {
        kills.merge(id, 1, Integer::sum);
    }

    public void resetAll() {
        kills.clear();
        teams.clear();
    }
}
