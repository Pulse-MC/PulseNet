package net.borisshoes.pulsenet;

import net.borisshoes.borislib.config.ConfigManager;
import net.borisshoes.pulsenet.callbacks.CommandRegisterCallback;
import net.borisshoes.pulsenet.callbacks.ServerStartedCallback;
import net.borisshoes.pulsenet.callbacks.ServerStartingCallback;
import net.borisshoes.pulsenet.callbacks.ServerStoppingCallback;
import net.borisshoes.pulsenet.callbacks.TickCallback;
import net.borisshoes.pulsenet.callbacks.WorldTickCallback;
import net.borisshoes.pulsenet.feature.Feature;
import net.borisshoes.pulsenet.feature.Features;
import net.borisshoes.pulsenet.network.probe.PacketSources;
import net.borisshoes.pulsenet.network.protocol.PulseProtocol;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.resources.Identifier;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jspecify.annotations.Nullable;

public class PulseNet implements ModInitializer {
   
   private static final Logger LOGGER = LogManager.getLogger("PulseNet");
   public static final String MOD_ID = "pulsenet";
   // On for Gradle runs, which the tests and bench tools are. A released jar needs -Dpulsenet.dev=true
   public static final boolean DEV_MODE = FabricLoader.getInstance().isDevelopmentEnvironment() || Boolean.getBoolean("pulsenet.dev");
   public static final ConfigManager CONFIG = new ConfigManager(MOD_ID, "PulseNet", PulseConfig.CONFIG_NAME, PulseConfig.CONFIG_SETTINGS);
   
   @Override
   public void onInitialize(){
      PacketSources.setLookup(PulseNet::modOfClassFile);
      PulseProtocol.register();
      
      CommandRegistrationCallback.EVENT.register(CommandRegisterCallback::registerCommands);
      ServerLifecycleEvents.SERVER_STARTING.register(ServerStartingCallback::serverStarting);
      ServerLifecycleEvents.SERVER_STARTED.register(ServerStartedCallback::serverStarted);
      ServerLifecycleEvents.SERVER_STOPPING.register(ServerStoppingCallback::serverStopping);
      ServerTickEvents.START_SERVER_TICK.register(TickCallback::onStartTick);
      ServerTickEvents.END_SERVER_TICK.register(TickCallback::onTick);
      ServerTickEvents.END_LEVEL_TICK.register(WorldTickCallback::onWorldTick);
      
      for(Feature feature : Features.all()){
         Feature.State state = feature.state();
         if(state.givesWayTo() != null){
            log(0, feature.id() + " is off because " + state.givesWayTo() + " is installed");
         }
      }
      log(0, "Giving your server networking stack a Pulse!");
   }
   
   public static Identifier pulseId(String id){
      return Identifier.fromNamespaceAndPath(MOD_ID, id);
   }
   
   public static @Nullable String modOfClassFile(String path){
      String file = path + ".class";
      for(ModContainer mod : FabricLoader.getInstance().getAllMods()){
         String id = mod.getMetadata().getId();
         if(id.equals("java") || id.equals("minecraft")) continue;
         if(mod.findPath(file).isPresent()) return id;
      }
      return null;
   }
   
   /**
    * Uses built in logger to log a message
    *
    * @param level 0 - Info | 1 - Warn | 2 - Error | 3 - Fatal | Else - Debug
    * @param msg   The {@code String} to be printed.
    */
   public static void log(int level, String msg){
      switch(level){
         case 0 -> LOGGER.info(msg);
         case 1 -> LOGGER.warn(msg);
         case 2 -> LOGGER.error(msg);
         case 3 -> LOGGER.fatal(msg);
         default -> LOGGER.debug(msg);
      }
   }
}
