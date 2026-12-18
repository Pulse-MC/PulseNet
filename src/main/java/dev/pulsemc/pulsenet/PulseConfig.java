package dev.pulsemc.pulsenet;

import com.mojang.serialization.Lifecycle;
import dev.pulsemc.pulsenet.feature.Features;
import net.borisshoes.borislib.config.ConfigManager;
import net.borisshoes.borislib.config.ConfigSetting;
import net.borisshoes.borislib.config.IConfigSetting;
import net.borisshoes.borislib.config.values.BooleanConfigValue;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

/**
 * PulseNet's settings, stored in {@code config/pulse.properties} by BorisLib's config system.
 */
public final class PulseConfig {

   public static final String FILE_NAME = "pulse.properties";

   public static final Registry<IConfigSetting<?>> SETTINGS = new MappedRegistry<>(
         ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath(PulseNet.MOD_ID, "config_settings")), Lifecycle.stable());

   /** Read when a player connects, so a change applies to connections made after it. */
   public static final IConfigSetting<?> PROBE_ENABLED = register(new ConfigSetting<>(
         new BooleanConfigValue("probeEnabled", true)));

   private static ConfigManager manager;

   private PulseConfig(){
   }

   public static IConfigSetting<?> register(IConfigSetting<?> setting){
      Registry.register(SETTINGS, Identifier.fromNamespaceAndPath(PulseNet.MOD_ID, setting.getId()), setting);
      return setting;
   }

   /** Reads the file on first use. Every setting has to be registered before then. */
   public static synchronized ConfigManager get(){
      if(manager == null){
         Features.bootstrap();
         manager = new ConfigManager(PulseNet.MOD_ID, "PulseNet", FILE_NAME, SETTINGS);
      }
      return manager;
   }
}
