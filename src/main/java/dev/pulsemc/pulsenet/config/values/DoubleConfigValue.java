package dev.pulsemc.pulsenet.config.values;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import dev.pulsemc.pulsenet.config.ConfigValue;
import net.minecraft.commands.CommandSourceStack;
import org.jetbrains.annotations.NotNull;
import net.minecraft.commands.arguments.DoubleArgument;
import net.minecraft.commands.suggestions.SuggestionContext;

import java.util.concurrent.CompletableFuture;

public class DoubleConfigValue extends ConfigValue<Double> {
   protected final double defaultValue;
   private final DoubleLimits limits;
   
   public DoubleConfigValue(@NotNull String name, Double defaultValue, DoubleLimits limits){
      super(name, defaultValue);
      this.defaultValue = defaultValue;
      this.limits = limits;
   }
   
   public DoubleConfigValue(@NotNull String name, Double defaultValue){
      this(name, defaultValue, new DoubleLimits());
   }
   
   @Override
   public Double getFromString(String value){
      return Math.clamp(Double.parseDouble(value), limits.min, limits.max);
   }
   
   @Override
   public ArgumentType<Double> getArgumentType(){
      return DoubleArgument.doubleArg(limits.min, limits.max);
   }
   
   @Override
   public Double parseArgumentValue(CommandContext<CommandSourceStack> ctx){
      return DoubleArgument.getDouble(ctx, name);
   }
   
   public CompletableFuture<Suggestions> getSuggestions(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder){
      return builder.buildFuture();
   }
   
   @Override
   public String getValueString(){
      return String.valueOf(this.value != null ? this.value : this.defaultValue);
   }
   
   public static class DoubleLimits {
      double min = Double.MIN_VALUE, max = Double.MAX_VALUE;
      
      public DoubleLimits(){}
      
      public DoubleLimits(double min){
         this.min = min;
      }
      
      public DoubleLimits(double min, double max){
         this.min = min;
         this.max = max;
      }
   }
}