package me.neouhc;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import org.bukkit.configuration.file.YamlConfiguration;

/** The file (plugins/NeoUHC/saved-game.yml) that lets a game continue with /uhc resume. */
public final class GameStore {
   private final NeoUHC plugin;

   public GameStore(NeoUHC plugin) {
      this.plugin = plugin;
   }

   private File file() {
      return new File(this.plugin.getDataFolder(), "saved-game.yml");
   }

   public boolean exists() {
      return this.file().isFile();
   }

   public YamlConfiguration read() {
      return this.exists() ? YamlConfiguration.loadConfiguration(this.file()) : null;
   }

   public void write(YamlConfiguration data) {
      File temp = new File(this.plugin.getDataFolder(), "saved-game.tmp");

      try {
         // Written apart and then moved, so a crash never leaves half a file
         data.save(temp);
         Files.move(temp.toPath(), this.file().toPath(), StandardCopyOption.REPLACE_EXISTING);
      } catch (IOException ex) {
         this.plugin.getLogger().warning("Could not save the game: " + ex.getMessage());
      }
   }

   public void delete() {
      if (this.exists() && !this.file().delete()) {
         this.plugin.getLogger().warning("Could not delete saved-game.yml");
      }
   }
}
