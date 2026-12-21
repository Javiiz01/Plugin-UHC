package me.uhccore;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Carga los textos desde plugins/UHCCore/lang/<codigo>.yml (con respaldo al archivo incluido en el jar). */
public final class Lang {

    private static final List<String> BUNDLED = List.of("en", "es");

    private final UHCPlugin plugin;
    private YamlConfiguration active = new YamlConfiguration();
    private YamlConfiguration fallback = new YamlConfiguration();

    public Lang(UHCPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        for (String code : BUNDLED) {
            File f = new File(plugin.getDataFolder(), "lang/" + code + ".yml");
            if (!f.exists()) {
                plugin.saveResource("lang/" + code + ".yml", false);
            }
        }
        String code = plugin.getConfig().getString("language", "en").toLowerCase();
        File file = new File(plugin.getDataFolder(), "lang/" + code + ".yml");
        if (!file.exists()) {
            plugin.getLogger().warning("Language file lang/" + code + ".yml not found, using English.");
            code = "en";
            file = new File(plugin.getDataFolder(), "lang/en.yml");
        }
        active = YamlConfiguration.loadConfiguration(file);
        fallback = loadBundled("en");
        // Si al archivo del servidor le faltan claves (version vieja), se usan las del jar.
        YamlConfiguration bundled = loadBundled(code);
        active.setDefaults(bundled.getKeys(true).isEmpty() ? fallback : bundled);
    }

    private YamlConfiguration loadBundled(String code) {
        InputStream in = plugin.getResource("lang/" + code + ".yml");
        if (in == null) {
            return new YamlConfiguration();
        }
        return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
    }

    private static String fill(String text, String[] kv) {
        String s = text;
        for (int i = 0; i + 1 < kv.length; i += 2) {
            s = s.replace("{" + kv[i] + "}", kv[i + 1]);
        }
        return s;
    }

    /** Texto con reemplazos: get("clave", "player", "Steve", "n", "3") sustituye {player} y {n}. */
    public String get(String key, String... kv) {
        String s = active.getString(key);
        if (s == null) {
            s = fallback.getString(key);
        }
        if (s == null) {
            return key;
        }
        return fill(s, kv);
    }

    public List<String> list(String key, String... kv) {
        List<String> raw = active.getStringList(key);
        if (raw.isEmpty()) {
            raw = fallback.getStringList(key);
        }
        List<String> out = new ArrayList<>();
        for (String line : raw) {
            out.add(fill(line, kv));
        }
        return out;
    }
}
