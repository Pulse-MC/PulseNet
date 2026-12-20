package dev.pulsemc.pulsenet;

import dev.pulsemc.pulsenet.callbacks.CommandRegisterCallback;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.tree.CommandNode;
import dev.pulsemc.pulsenet.bench.BenchRunner;
import net.minecraft.SharedConstants;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.ParseBox;
import net.minecraft.commands.SuggestionBox;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;
import static org.junit.jupiter.api.Assertions.*;

class CommandTreeTest {

   @BeforeAll
   static void bootstrap(){
      SharedConstants.tryDetectVersion();
      Bootstrap.bootStrap();
      // The config command is built from the config values, so the file has to be read first
      java.util.Objects.requireNonNull(PulseNet.CONFIG);
   }

   private static CommandDispatcher<CommandSourceStack> registered(){
      CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
      CommandRegisterCallback.registerCommands(dispatcher, null, Commands.CommandSelection.DEDICATED);
      return dispatcher;
   }

   @Test
   void registersEverySubcommandAndTheConfigCommand(){
      CommandNode<CommandSourceStack> pulse = registered().getRoot().getChild("pulse");
      assertNotNull(pulse);
      for(String sub : new String[]{"reload", "features", "preset", "bench", "probe", "config"}){
         assertNotNull(pulse.getChild(sub), "/pulse " + sub + " is missing");
      }
      for(String preset : new String[]{"allDisabled", "minimalImpact", "maxPerformance"}){
         assertNotNull(pulse.getChild("preset").getChild(preset), "/pulse preset " + preset + " is missing");
      }
      assertFalse(pulse.getChild("config").getChildren().isEmpty(), "/pulse config has no settings");
      for(String scenario : BenchRunner.scenarios().keySet()){
         assertNotNull(pulse.getChild("bench").getChild(scenario), "/pulse bench " + scenario + " is missing");
         assertNotNull(pulse.getChild("bench").getChild(scenario).getChild("crowd"), "/pulse bench " + scenario + " crowd is missing");
      }
   }

   @Test
   void commandTreeConvertsLikeAtServerStartup(){
      // The Commands constructor runs both conversions when the server starts, and they throw for Brigadier
      // argument types, plain requirement lambdas and suggestion providers that cannot be serialized
      CommandDispatcher<CommandSourceStack> dispatcher = registered();
      assertDoesNotThrow(() -> SuggestionBox.fromFullTree(dispatcher));
      assertDoesNotThrow(() -> ParseBox.fromFullTree(dispatcher));
   }

   @Test
   void pre264CommandPartsFailAtRegistration(){
      // Why registering the commands above is a real check: Fabric API refuses Brigadier argument types and plain
      // requirement lambdas as soon as they are added, so a missed one makes register throw
      assertThrows(UnsupportedOperationException.class, () -> argument("count", IntegerArgumentType.integer()));
      assertThrows(UnsupportedOperationException.class, () -> literal("legacy").requires(source -> true));
   }
}
