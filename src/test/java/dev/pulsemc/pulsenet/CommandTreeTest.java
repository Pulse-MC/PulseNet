package dev.pulsemc.pulsenet;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.tree.CommandNode;
import dev.pulsemc.pulsenet.config.ConfigManager;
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
      // onInitialize doesn't run under JUnit, and the config command is built from the config values
      if(PulseNet.CONFIG == null){
         PulseNet.CONFIG = new ConfigManager(PulseNet.MOD_ID, "pulsenet", "pulse.properties", PulseNet.CONFIG_SETTINGS);
      }
   }

   private static CommandDispatcher<CommandSourceStack> registered(){
      CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
      PulseNetCommands.register(dispatcher, null, Commands.CommandSelection.DEDICATED);
      return dispatcher;
   }

   @Test
   void registersEverySubcommandAndTheConfigCommand(){
      CommandNode<CommandSourceStack> pulse = registered().getRoot().getChild("pulse");
      assertNotNull(pulse);
      for(String sub : new String[]{"reload", "netstats", "packetNames", "probe", "config"}){
         assertNotNull(pulse.getChild(sub), "/pulse " + sub + " is missing");
      }
      assertFalse(pulse.getChild("config").getChildren().isEmpty(), "/pulse config has no settings");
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
