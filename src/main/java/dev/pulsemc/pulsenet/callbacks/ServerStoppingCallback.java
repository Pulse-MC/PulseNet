package dev.pulsemc.pulsenet.callbacks;

import dev.pulsemc.pulsenet.bench.BenchRunner;
import net.minecraft.server.MinecraftServer;

public class ServerStoppingCallback {
   
   public static void serverStopping(MinecraftServer server){
      BenchRunner.stop();
   }
}
