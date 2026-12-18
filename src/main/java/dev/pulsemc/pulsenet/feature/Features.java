package dev.pulsemc.pulsenet.feature;

import dev.pulsemc.pulsenet.PulseConfig;
import net.fabricmc.loader.api.FabricLoader;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Every {@link Feature} PulseNet has. Declare each one as a constant in this class, so that its
 * setting exists before the config file is read. A feature's setting also needs its
 * {@code command.pulsenet.<snake_case_id>.comment} and {@code .getter_setter} lang entries.
 */
public final class Features {

   private static final List<Feature> ALL = new ArrayList<>();

   // No feature is registered yet. The first one planned is lazy packet submission, which gives way to "vmp".

   private Features(){
   }

   /**
    * @param id         camelCase, also used as the setting's name in pulse.properties
    * @param givesWayTo ids of mods that already do this
    */
   private static Feature register(String id, Feature.Mode defaultMode, String... givesWayTo){
      Feature feature = new Feature(id, defaultMode, List.of(givesWayTo), FabricLoader.getInstance()::isModLoaded);
      PulseConfig.register(feature.setting());
      ALL.add(feature);
      return feature;
   }

   /** Loads this class, and with it every feature's setting. */
   public static void bootstrap(){
   }

   public static List<Feature> all(){
      return Collections.unmodifiableList(ALL);
   }
}
