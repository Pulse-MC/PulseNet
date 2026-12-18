package dev.pulsemc.pulsenet.feature;

import net.borisshoes.borislib.config.ConfigSetting;
import net.borisshoes.borislib.config.IConfigSetting;
import net.borisshoes.borislib.config.values.EnumConfigValue;
import net.minecraft.util.StringRepresentable;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

/**
 * One optimisation that can be switched on its own and that steps aside for other mods.
 * <p>
 * PulseNet may do something another mod already does, but must never get in that mod's way. Each
 * feature therefore names the mods it gives way to. In {@link Mode#AUTO} it turns itself off while
 * one of them is loaded.
 */
public final class Feature {

   public enum Mode implements StringRepresentable {
      /** On, unless a mod this feature gives way to is loaded. */
      AUTO,
      /** On even next to a mod it would normally give way to. */
      ON,
      OFF;

      @Override
      public @NotNull String getSerializedName(){
         return name().toLowerCase(Locale.ROOT);
      }
   }

   /** Whether the feature runs, and the loaded mod it stepped aside for if that is why it doesn't. */
   public record State(boolean active, @Nullable String givesWayTo) {
   }

   private final String id;
   private final List<String> givesWayTo;
   private final Predicate<String> modLoaded;
   private final IConfigSetting<?> setting;
   private volatile Mode mode;
   private volatile State state;

   Feature(String id, Mode defaultMode, List<String> givesWayTo, Predicate<String> modLoaded){
      this.id = id;
      this.givesWayTo = List.copyOf(givesWayTo);
      this.modLoaded = modLoaded;
      // The config system sets every value when it reads the file and when a command changes one,
      // so this callback is the only place the state needs working out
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

   /** Safe to call for every packet. */
   public boolean isActive(){
      return state.active();
   }

   public State state(){
      return state;
   }

   public Mode mode(){
      return mode;
   }

   /** Also the name of the feature's setting. */
   public String id(){
      return id;
   }

   public List<String> givesWayTo(){
      return givesWayTo;
   }

   IConfigSetting<?> setting(){
      return setting;
   }
}
