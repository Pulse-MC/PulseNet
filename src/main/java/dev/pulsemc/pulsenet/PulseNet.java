package dev.pulsemc.pulsenet;

import dev.pulsemc.pulsenet.feature.Feature;
import dev.pulsemc.pulsenet.feature.Features;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class PulseNet implements ModInitializer {

   public static final String MOD_ID = "pulsenet";
   public static final Logger LOGGER = LogManager.getLogger(MOD_ID);

   @Override
   public void onInitialize(){
      PulseConfig.get();
      CommandRegistrationCallback.EVENT.register(PulseNetCommands::register);

      for(Feature feature : Features.all()){
         Feature.State state = feature.state();
         if(state.givesWayTo() != null){
            LOGGER.info("{} is off because {} is installed", feature.id(), state.givesWayTo());
         }
      }
      LOGGER.info("Giving your server networking stack a Pulse!");
   }
}
