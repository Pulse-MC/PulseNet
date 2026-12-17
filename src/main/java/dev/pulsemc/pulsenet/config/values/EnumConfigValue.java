package dev.pulsemc.pulsenet.config.values;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import dev.pulsemc.pulsenet.config.ConfigValue;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.util.StringRepresentable;
import org.jetbrains.annotations.NotNull;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;

import java.util.*;
import java.util.concurrent.CompletableFuture;

public class EnumConfigValue<K extends Enum<K> & StringRepresentable> extends ConfigValue<K> {
   protected final K defaultValue;
   private final Class<K> typeClass;
   
   public EnumConfigValue(@NotNull String name, K defaultValue, Class<K> typeClass){
      super(name, defaultValue);
      this.defaultValue = defaultValue;
      this.typeClass = typeClass;
   }
   
   @Override
   public K getFromString(String value){
      K parsed = parseEnum(value, typeClass);
      return parsed != null ? parsed : this.defaultValue;
   }
   
   @Override
   public ArgumentType<String> getArgumentType(){
      return StringArgument.string();
   }
   
   @Override
   public K parseArgumentValue(CommandContext<CommandSourceStack> ctx){
      String parsedString = StringArgument.getString(ctx, name);
      return K.valueOf(this.typeClass,parsedString);
   }
   
   public CompletableFuture<Suggestions> getSuggestions(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder){
      return getEnumSuggestions(context,builder,typeClass);
   }
   
   @Override
   public String getValueString(){
      return String.valueOf(this.value != null ? this.value : this.defaultValue);
   }
   
   public static <K extends Enum<K> & StringRepresentable> CompletableFuture<Suggestions> getEnumSuggestions(CommandContext<?> context, SuggestionsBuilder builder, Class<K> enumClass){
      Set<String> options = new HashSet<>();
      for(K k : EnumSet.allOf(enumClass)){
         options.add(k.getSerializedName());
      }
      String start = builder.getRemaining().toLowerCase(Locale.ROOT);
      options.stream().filter(s -> s.toLowerCase(Locale.ROOT).startsWith(start)).forEach(builder::suggest);
      return builder.buildFuture();
   }
   
   public static <K extends Enum<K> & StringRepresentable> K parseEnum(String string, Class<K> enumClass){
      Optional<K> opt = EnumSet.allOf(enumClass).stream().filter(en -> en.getSerializedName().equalsIgnoreCase(string)).findFirst();
      return opt.orElse(null);
   }
}
