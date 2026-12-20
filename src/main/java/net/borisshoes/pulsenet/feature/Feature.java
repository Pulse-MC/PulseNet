package net.borisshoes.pulsenet.feature;

import net.borisshoes.borislib.config.ConfigSetting;
import net.borisshoes.borislib.config.IConfigSetting;
import net.borisshoes.borislib.config.values.EnumConfigValue;
import net.minecraft.util.StringRepresentable;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

public class Feature {
   
   public enum Mode implements StringRepresentable {
      AUTO,
      ON,
      OFF;
      
      @Override
      public @NotNull String getSerializedName(){
         return name().toLowerCase(Locale.ROOT);
      }
   }
   
   public enum Impact {
      INVISIBLE,
      SLIGHT
   }
   
   public record State(boolean active, @Nullable String givesWayTo, @Nullable String needs) {
      public State(boolean active, @Nullable String givesWayTo){
         this(active, givesWayTo, null);
      }
   }
   
   private final String id;
   private final List<String> givesWayTo;
   private final Predicate<String> modLoaded;
   private final @Nullable Feature needs;
   private final Impact impact;
   private final IConfigSetting<?> setting;
   private volatile Mode mode;
   private volatile State state;
   
   Feature(String id, Mode defaultMode, List<String> givesWayTo, Predicate<String> modLoaded){
      this(id, defaultMode, givesWayTo, modLoaded, null);
   }
   
   Feature(String id, Mode defaultMode, List<String> givesWayTo, Predicate<String> modLoaded, @Nullable Feature needs){
      this(id, defaultMode, givesWayTo, modLoaded, needs, Impact.INVISIBLE);
   }
   
   Feature(String id, Mode defaultMode, List<String> givesWayTo, Predicate<String> modLoaded, @Nullable Feature needs, Impact impact){
      this.id = id;
      this.impact = impact;
      this.givesWayTo = List.copyOf(givesWayTo);
      this.modLoaded = modLoaded;
      this.needs = needs;
      this.setting = new ConfigSetting<>(new EnumConfigValue<>(id, defaultMode, Mode.class).setOnSet(this::apply));
      apply(defaultMode);
   }
   
   static State resolve(Mode mode, List<String> givesWayTo, Predicate<String> modLoaded){
      if(mode == Mode.OFF) return new State(false, null);
      if(mode == Mode.ON) return new State(true, null);
      for(String modId : givesWayTo){
         if(modLoaded.test(modId)) return new State(false, modId);
      }
      return new State(true, null);
   }
   
   private void apply(Mode mode){
      this.mode = mode;
      this.state = resolve(mode, givesWayTo, modLoaded);
   }
   
   // Safe to call for every packet
   public boolean isActive(){
      return state.active() && !lacksWhatItNeeds();
   }
   
   public State state(){
      State own = state;
      if(own.active() && lacksWhatItNeeds()){
         return new State(false, null, needs.id());
      }
      return own;
   }
   
   public boolean isInEffect(){
      State current = state();
      return current.active() || current.givesWayTo() != null;
   }
   
   private boolean lacksWhatItNeeds(){
      return needs != null && mode == Mode.AUTO && !needs.isInEffect();
   }
   
   public Mode mode(){
      return mode;
   }
   
   public String id(){
      return id;
   }
   
   public Impact impact(){
      return impact;
   }
   
   public List<String> givesWayTo(){
      return givesWayTo;
   }
   
   public IConfigSetting<?> setting(){
      return setting;
   }
}
