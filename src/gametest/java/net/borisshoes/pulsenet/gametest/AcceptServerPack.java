package net.borisshoes.pulsenet.gametest;

import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;

import java.lang.reflect.Field;

/**
 * BorisLib brings Polymer's resource pack hosting with it and marks the pack as required, so the
 * client stops on a "use this pack?" screen that the test framework does not answer. This answers
 * "yes" for it.
 */
public class AcceptServerPack implements ClientModInitializer {
   
   @Override
   public void onInitializeClient(){
      ClientTickEvents.END_CLIENT_TICK.register(client -> {
         Screen screen = client.gui.screen();
         if(screen instanceof ConfirmScreen confirm && screen.getClass().getSimpleName().equals("PackConfirmScreen")){
            try{
               Field callback = ConfirmScreen.class.getDeclaredField("callback");
               callback.setAccessible(true);
               ((BooleanConsumer) callback.get(confirm)).accept(true);
            }catch(ReflectiveOperationException e){
               throw new IllegalStateException("could not answer the resource pack prompt", e);
            }
         }
      });
   }
}
