package me.neouhc;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.configuration.file.YamlConfiguration;

public final class Lang {
   private static final List<String> BUNDLED = List.of("en", "es");
   private final NeoUHC plugin;
   private YamlConfiguration active = new YamlConfiguration();
   private YamlConfiguration fallback = new YamlConfiguration();

   public Lang(NeoUHC plugin) {
      this.plugin = plugin;
      this.reload();
   }

   public void reload() {
      for (String code : BUNDLED) {
         File f = new File(this.plugin.getDataFolder(), "lang/" + code + ".yml");
         if (!f.exists()) {
            this.plugin.saveResource("lang/" + code + ".yml", false);
         }
      }

      String code = this.plugin.getConfig().getString("language", "en").toLowerCase();
      File file = new File(this.plugin.getDataFolder(), "lang/" + code + ".yml");
      if (!file.exists()) {
         this.plugin.getLogger().warning("Language file lang/" + code + ".yml not found, using English.");
         code = "en";
         file = new File(this.plugin.getDataFolder(), "lang/en.yml");
      }

      this.active = YamlConfiguration.loadConfiguration(file);
      this.fallback = this.loadBundled("en");
      YamlConfiguration bundled = this.loadBundled(code);
      this.active.setDefaults(bundled.getKeys(true).isEmpty() ? this.fallback : bundled);
   }

   private YamlConfiguration loadBundled(String code) {
      InputStream in = this.plugin.getResource("lang/" + code + ".yml");
      return in == null ? new YamlConfiguration() : YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
   }

   private static String fill(String text, String[] kv) {
      String s = text;

      for (int i = 0; i + 1 < kv.length; i += 2) {
         s = s.replace("{" + kv[i] + "}", kv[i + 1]);
      }

      return s;
   }

   public String get(String key, String... kv) {
      String s = this.active.getString(key);
      if (s == null) {
         s = this.fallback.getString(key);
      }

      return s == null ? key : fill(s, kv);
   }

   public List<String> list(String key, String... kv) {
      List<String> raw = this.active.getStringList(key);
      if (raw.isEmpty()) {
         raw = this.fallback.getStringList(key);
      }

      List<String> out = new ArrayList<>();

      for (String line : raw) {
         out.add(fill(line, kv));
      }

      return out;
   }
}
