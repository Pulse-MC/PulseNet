package net.borisshoes.pulsenet.feature;

import org.jspecify.annotations.Nullable;

import java.util.List;

public enum Preset {
   ALL_DISABLED("allDisabled"),
   MINIMAL_IMPACT("minimalImpact"),
   MAX_PERFORMANCE("maxPerformance");
   
   private final String id;
   
   Preset(String id){
      this.id = id;
   }
   
   public String id(){
      return id;
   }
   
   // Auto, not on, so a feature still steps aside for a mod that does the same job
   public Feature.Mode modeFor(Feature feature){
      boolean runs = switch(this){
         case ALL_DISABLED -> false;
         case MINIMAL_IMPACT -> feature.impact() == Feature.Impact.INVISIBLE;
         case MAX_PERFORMANCE -> true;
      };
      return runs ? Feature.Mode.AUTO : Feature.Mode.OFF;
   }
   
   public static Preset of(Feature feature){
      return feature.impact() == Feature.Impact.INVISIBLE ? MINIMAL_IMPACT : MAX_PERFORMANCE;
   }
   
   public boolean matches(List<Feature> features){
      for(Feature feature : features){
         if((feature.mode() == Feature.Mode.OFF) != (modeFor(feature) == Feature.Mode.OFF)) return false;
      }
      return true;
   }
   
   public static @Nullable Preset current(List<Feature> features){
      for(Preset preset : values()){
         if(preset.matches(features)) return preset;
      }
      return null;
   }
   
   public static @Nullable Preset byId(String id){
      for(Preset preset : values()){
         if(preset.id.equalsIgnoreCase(id)) return preset;
      }
      return null;
   }
}
