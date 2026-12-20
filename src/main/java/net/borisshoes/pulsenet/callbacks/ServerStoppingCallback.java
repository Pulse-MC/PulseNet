package net.borisshoes.pulsenet.callbacks;

import net.borisshoes.pulsenet.bench.BenchRunner;
import net.minecraft.server.MinecraftServer;

public class ServerStoppingCallback {
   
   public static void serverStopping(MinecraftServer server){
      BenchRunner.stop();
   }
}
