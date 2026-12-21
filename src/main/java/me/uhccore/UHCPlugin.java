package me.uhccore;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class UHCPlugin extends JavaPlugin {

    private final Map<UUID, Integer> kills = new HashMap<>();
    private Lang lang;
    private TeamManager teams;
    private UHCScoreboard scoreboard;
    private GameManager game;
    private TimeBomb timeBomb;
    private NamespacedKey goldenHeadKey;
    private boolean pvp;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        lang = new Lang(this);
        goldenHeadKey = new NamespacedKey(this, "golden_head");
        teams = new TeamManager(this);
        setPvp(getConfig().getBoolean("pvp-default", false));
        game = new GameManager(this);
        timeBomb = new TimeBomb(this);
        scoreboard = new UHCScoreboard(this);
        registerGoldenHeadRecipe();

        getServer().getPluginManager().registerEvents(new GameListener(this), this);
        getServer().getPluginManager().registerEvents(new ScenarioListener(this), this);

        TeamCommand teamCommand = new TeamCommand(this);
        bind("uhc", new UHCCommand(this));
        bind("team", teamCommand);
        bind("tc", teamCommand);

        scoreboard.start();
    }

    @Override
    public void onDisable() {
        if (scoreboard != null) {
            scoreboard.stop();
        }
        if (game != null) {
            game.shutdown();
        }
        if (timeBomb != null) {
            timeBomb.shutdown();
        }
        if (goldenHeadKey != null) {
            Bukkit.removeRecipe(goldenHeadKey);
        }
    }

    private void bind(String name, TabExecutor handler) {
        PluginCommand command = getCommand(name);
        if (command != null) {
            command.setExecutor(handler);
            command.setTabCompleter(handler);
        }
    }

    /** Recarga config.yml y el idioma. */
    public void reloadAll() {
        reloadConfig();
        lang.reload();
        scoreboard.updateAll();
    }

    // ---------------------------------------------------------------- textos

    public static String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text);
    }

    public Lang lang() {
        return lang;
    }

    /** Texto del archivo de idioma (sin color aplicado). */
    public String tr(String key, String... kv) {
        return lang.get(key, kv);
    }

    /** Envia un texto con el prefijo del plugin. */
    public void send(CommandSender sender, String text) {
        sender.sendMessage(color(lang.get("prefix") + text));
    }

    /** Envia un mensaje del archivo de idioma. */
    public void msg(CommandSender sender, String key, String... kv) {
        send(sender, lang.get(key, kv));
    }

    public void broadcast(String text) {
        Bukkit.broadcastMessage(color(lang.get("prefix") + text));
    }

    /** Reproduce para todos el sonido configurado en sounds.<key>. */
    public void playSound(String key) {
        String name = getConfig().getString("sounds." + key, "");
        if (name == null || name.isBlank() || name.equalsIgnoreCase("none")) {
            return;
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.playSound(p.getLocation(), name, 1.0f, 1.0f);
        }
    }

    public void broadcastTitle(String title, String subtitle) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.sendTitle(color(title), color(subtitle), 5, 50, 10);
        }
    }

    // ---------------------------------------------------------------- estado

    public TeamManager teams() {
        return teams;
    }

    public UHCScoreboard scoreboard() {
        return scoreboard;
    }

    public GameManager game() {
        return game;
    }

    public TimeBomb timeBomb() {
        return timeBomb;
    }

    public NamespacedKey goldenHeadKey() {
        return goldenHeadKey;
    }

    public boolean isPvp() {
        return pvp;
    }

    /** Cambia el PvP en silencio. */
    public void setPvp(boolean enabled) {
        this.pvp = enabled;
        for (World world : Bukkit.getWorlds()) {
            world.setPVP(enabled);
        }
    }

    /** Cambia el PvP avisando a todos (mensaje, titulo y sonido). */
    public void announcePvp(boolean enabled) {
        setPvp(enabled);
        if (enabled) {
            broadcast(tr("pvp.enabled-chat"));
            broadcastTitle(tr("pvp.enabled-title"), tr("pvp.enabled-subtitle"));
        } else {
            broadcast(tr("pvp.disabled-chat"));
            broadcastTitle(tr("pvp.disabled-title"), tr("pvp.disabled-subtitle"));
        }
        playSound(enabled ? "pvp-enabled" : "pvp-disabled");
        scoreboard.updateAll();
    }

    public int getKills(UUID id) {
        return kills.getOrDefault(id, 0);
    }

    public void addKill(UUID id) {
        kills.merge(id, 1, Integer::sum);
    }

    public void resetKills() {
        kills.clear();
    }

    public void resetTeams() {
        teams.clear();
    }

    // ---------------------------------------------------------------- cabeza dorada

    public ItemStack createGoldenHead() {
        ItemStack item = new ItemStack(Material.GOLDEN_APPLE);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(color(tr("golden-head.name")));
        meta.setLore(List.of(color(tr("golden-head.lore"))));
        meta.getPersistentDataContainer().set(goldenHeadKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    private void registerGoldenHeadRecipe() {
        if (!getConfig().getBoolean("golden-head.enabled", true)) {
            return;
        }
        ShapedRecipe recipe = new ShapedRecipe(goldenHeadKey, createGoldenHead());
        recipe.shape("GGG", "GHG", "GGG");
        recipe.setIngredient('G', Material.GOLD_INGOT);
        recipe.setIngredient('H', Material.PLAYER_HEAD);
        Bukkit.addRecipe(recipe);
    }
}
