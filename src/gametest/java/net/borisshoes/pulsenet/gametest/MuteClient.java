package net.borisshoes.pulsenet.gametest;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.OptionInstance;
import net.minecraft.sounds.SoundSource;

/**
 * Keeps the test client silent. The test framework only turns the music off, which leaves button
 * clicks, hits and block sounds at full volume every time a test runs.
 * <p>
 * The volume is put back to zero every tick rather than once, because the framework restores its
 * own default options between tests.
 */
public class MuteClient implements ClientModInitializer {
   
   @Override
   public void onInitializeClient(){
      ClientTickEvents.END_CLIENT_TICK.register(client -> {
         OptionInstance<Double> master = client.options.getSoundSourceOptionInstance(SoundSource.MASTER);
         if(master.get() != 0.0){
            master.set(0.0);
         }
      });
   }
}
