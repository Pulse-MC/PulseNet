package net.borisshoes.pulsenet;

import com.mojang.serialization.Lifecycle;
import net.borisshoes.borislib.config.ConfigManager;
import net.borisshoes.borislib.config.ConfigSetting;
import net.borisshoes.borislib.config.ConfigValue;
import net.borisshoes.borislib.config.IConfigSetting;
import net.borisshoes.borislib.config.values.BooleanConfigValue;
import net.borisshoes.borislib.config.values.IntConfigValue;
import net.borisshoes.borislib.config.values.ListConfigValue;
import net.borisshoes.borislib.config.values.StringConfigValue;
import net.borisshoes.pulsenet.feature.Feature;
import net.borisshoes.pulsenet.feature.Features;
import net.borisshoes.pulsenet.feature.Preset;
import net.borisshoes.pulsenet.network.MobVelocity;
import net.borisshoes.pulsenet.network.NetworkThreads;
import net.borisshoes.pulsenet.network.ParticleGate;
import net.borisshoes.pulsenet.network.probe.PacketSources;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

import java.util.ArrayList;
import java.util.List;

import static net.borisshoes.pulsenet.PulseNet.MOD_ID;

public class PulseConfig {
   
   public static final String CONFIG_NAME = "pulse.properties";
   
   public static final Registry<IConfigSetting<?>> CONFIG_SETTINGS = new MappedRegistry<>(ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath(MOD_ID, "config_settings")), Lifecycle.stable());
   
   // Read when a player connects
   public static final IConfigSetting<?> PROBE_ENABLED = registerConfigSetting(new ConfigSetting<>(
         new BooleanConfigValue("probeEnabled", true)));
   
   public static final IConfigSetting<?> BACKLOG_SHED_KILOBYTES = registerConfigSetting(new ConfigSetting<>(
         new IntConfigValue("backlogShedKilobytes", 256, new IntConfigValue.IntLimits(16, 1024 * 1024)).setOnSet(ParticleGate::setShedThresholdKilobytes)));
   
   public static final IConfigSetting<?> PROBE_SOURCES = registerConfigSetting(new ConfigSetting<>(
         new BooleanConfigValue("probeSources", false).setOnSet(PacketSources::setEnabled)));
   
   public static final IConfigSetting<?> PROBE_SOURCE_SAMPLES = registerConfigSetting(new ConfigSetting<>(
         new IntConfigValue("probeSourceSamples", PacketSources.DEFAULT_SAMPLES_PER_SECOND, new IntConfigValue.IntLimits(1, 100000)).setOnSet(PacketSources::setSamplesPerSecond)));
   
   public static final IConfigSetting<?> MOB_VELOCITY_THRESHOLD = registerConfigSetting(new ConfigSetting<>(
         new IntConfigValue("mobVelocityThreshold", MobVelocity.DEFAULT_THRESHOLD_THOUSANDTHS, new IntConfigValue.IntLimits(1, 1000)).setOnSet(MobVelocity::setThresholdThousandths)));
   
   public static final IConfigSetting<?> MOB_VELOCITY_INTERVAL = registerConfigSetting(new ConfigSetting<>(
         new IntConfigValue("mobVelocityInterval", MobVelocity.DEFAULT_INTERVAL_TICKS, new IntConfigValue.IntLimits(1, 200)).setOnSet(MobVelocity::setInterval)));
   
   public static final IConfigSetting<?> MOB_VELOCITY_ALSO = registerConfigSetting(new ConfigSetting<>(
         new ListConfigValue<>("thinMobVelocityAlso", List.<String>of(), new StringConfigValue("entityType", "")).setOnSet(MobVelocity::setAlsoThinned)));
   
   public static final IConfigSetting<?> NETWORK_THREADS = registerConfigSetting(new ConfigSetting<>(
         new IntConfigValue("networkThreads", 0, new IntConfigValue.IntLimits(0, 256)).setOnSet(NetworkThreads::setAsked)));
   
   // Feature settings must be in the registry before PulseNet.CONFIG reads the file
   static{
      Features.bootstrap();
   }
   
   public static IConfigSetting<?> registerConfigSetting(IConfigSetting<?> setting){
      Registry.register(CONFIG_SETTINGS, Identifier.fromNamespaceAndPath(MOD_ID, setting.getId()), setting);
      return setting;
   }
   
   public record PresetChange(Feature feature, Feature.Mode before, Feature.Mode after) {
   }
   
   public static List<PresetChange> load(Preset preset){
      return load(preset, true);
   }
   
   @SuppressWarnings({"rawtypes", "unchecked"})
   public static synchronized List<PresetChange> load(Preset preset, boolean save){
      ConfigManager config = PulseNet.CONFIG;
      List<PresetChange> changes = new ArrayList<>();
      for(Feature feature : Features.all()){
         Feature.Mode before = feature.mode();
         Feature.Mode after = preset.modeFor(feature);
         // A feature on "on" stays on "on": the preset is about what runs
         if((before == Feature.Mode.OFF) == (after == Feature.Mode.OFF)) continue;
         for(ConfigValue value : config.values){
            if(value.getName().equals(feature.id())){
               value.setValue(after);
            }
         }
         changes.add(new PresetChange(feature, before, after));
      }
      if(save && !changes.isEmpty()){
         config.save();
      }
      return changes;
   }
}
