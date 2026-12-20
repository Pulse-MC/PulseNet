package dev.pulsemc.pulsenet.callbacks;

import dev.pulsemc.pulsenet.bench.BenchRunner;
import net.minecraft.server.level.ServerLevel;

public class WorldTickCallback {
   
   // Bench sends from inside the overworld's tick, where vanilla holds flushes back and BorisLib's world timers run
   public static void onWorldTick(ServerLevel level){
      if(level == level.getServer().overworld()){
         BenchRunner.tick(level.getServer());
      }
   }
}
